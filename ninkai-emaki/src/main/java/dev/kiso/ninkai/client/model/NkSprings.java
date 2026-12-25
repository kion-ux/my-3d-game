package dev.kiso.ninkai.client.model;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 揺れ骨。骨の先端をワールド空間の質点とみなし、1/3 tick(60Hz) 固定の刻みで積分する。描画の速さが変わっても結果が変わらず、
 * 端数は直前2歩の「局所の曲がり」を補間して埋めるので、低い処理落ちでも高いリフレッシュレートでも震えない。
 *
 * <ul>
 * <li>stiff … 束縛/アニメの姿勢へ戻る強さ。0.25 で約13tick周期、1 で約6tick周期</li>
 * <li>damp … 1tick後に残る速度の割合</li>
 * <li>grav … 重力。<b>束縛姿勢の形は「重力込みで釣り合った形」とみなす</b>ので、立っているだけでは形が崩れず、体が傾いた・逆さになった時に垂れる</li>
 * <li>drag … 体の移動・回転からどれだけ取り残されるか。0=体に付いて来る(慣性なし) / 1=完全に置いて行かれる</li>
 * <li>air … 薄い布の空気の抵抗。1tick で失う速度の割合。0=使わない / 0.5 で走ると後ろへ流れる</li>
 * <li>limit … 骨の局所軸ごとの曲がりの上限(度)</li>
 * </ul>
 */
final class NkSprings {
    private static final double STEP = 1.0 / 3.0;
    private static final int MAX_STEPS = 24;
    private static final float K = 0.9F;

    private final NkModel model;
    private final int[] sim;
    /** 骨番号 → sim 内の番号。-1=固定側 */
    private final int[] slot;
    private double simTime = Double.NaN, frameTime;
    private float stepFraction;

    // sim 番号ごとの状態
    private final double[] tail, prev, pivot;
    private final Quaternionf[] rest, sprung, delta, deltaPrev;
    /** 束縛姿勢での「下」を骨の局所で表したもの */
    private final Vector3f[] bindDown;
    /** 鎖の何番目か。根元の揺れが先へ行くほど共振で膨らむのを、深さに応じた減衰で抑える */
    private final int[] depth;
    // 固定側の親の、前のフレームでのワールド姿勢
    private final double[] anchor;
    private final Quaternionf[] anchorQ;
    private boolean fresh = true;

    private final Quaternionf q = new Quaternionf(), qp = new Quaternionf(), local = new Quaternionf();
    private final Vector3f v = new Vector3f(), t = new Vector3f(), d = new Vector3f(), g = new Vector3f(), wind = new Vector3f();
    private final double[] now3 = new double[3];
    private final double[] capsule;

    NkSprings(NkModel model) {
        this.model = model;
        this.sim = model.simBones;
        int n = sim.length;
        slot = new int[model.bones.length];
        java.util.Arrays.fill(slot, -1);
        for (int i = 0; i < n; i++) slot[sim[i]] = i;
        tail = new double[n * 3];
        prev = new double[n * 3];
        pivot = new double[n * 3];
        anchor = new double[n * 3];
        rest = quaternions(n);
        sprung = quaternions(n);
        delta = quaternions(n);
        deltaPrev = quaternions(n);
        anchorQ = quaternions(n);
        bindDown = new Vector3f[n];
        depth = new int[n];
        capsule = new double[model.colliders.size() * 7];
        for (int i = 0; i < n; i++) {
            int up = model.bones[sim[i]].parent;
            depth[i] = up >= 0 && slot[up] >= 0 ? depth[slot[up]] + 1 : 0;
            q.identity();
            for (int b = sim[i]; b >= 0; b = model.bones[b].parent) {
                NkModel.Bone bone = model.bones[b];
                NkModel.euler(bone.rx, bone.ry, bone.rz, qp).mul(q, q);
            }
            bindDown[i] = q.conjugate().transform(new Vector3f(0, -1, 0));
        }
    }

    private static Quaternionf[] quaternions(int n) {
        Quaternionf[] a = new Quaternionf[n];
        for (int i = 0; i < n; i++) a[i] = new Quaternionf();
        return a;
    }

    void relax() {
        fresh = true;
        for (int i = 0; i < sim.length; i++) {
            delta[i].identity();
            deltaPrev[i].identity();
        }
    }

    /** 計算済みの曲がりを局所姿勢に足す */
    void apply(NkModelInstance m) {
        for (int i = 0; i < sim.length; i++) {
            if (model.bones[sim[i]].dyn == null) continue;
            deltaPrev[i].slerp(delta[i], stepFraction, q);
            m.rot[sim[i]].mul(q);
        }
    }

    void simulate(NkModelInstance m, double time, Vec3 origin, Quaternionf rootQ, float scale, float windPower) {
        if (Double.isNaN(simTime) || time < frameTime || time - frameTime > 30) fresh = true;
        double gap = time - frameTime;
        if (fresh) {
            simTime = time;
            frameTime = time;
            stepFraction = 1F;
        }
        double steps = Math.floor((time - simTime) / STEP + 1e-6);
        if (steps > MAX_STEPS) { // 大きく固まった後は、遅れを捨てて最後の分だけ解く
            simTime = time - MAX_STEPS * STEP;
            steps = MAX_STEPS;
        }
        colliders(m, origin, rootQ, scale);
        windAt(time, origin, windPower);
        if (fresh) {
            step(m, origin, rootQ, scale, 1F, true);
            fresh = false;
        } else {
            for (int s = 0; s < (int) steps; s++) {
                simTime += STEP;
                float a = gap <= 0 ? 1F : (float) Mth.clamp((simTime - frameTime) / gap, 0, 1);
                step(m, origin, rootQ, scale, a, false);
            }
            stepFraction = (float) Mth.clamp((time - simTime) / STEP, 0, 1);
        }
        // 次のフレームのために固定側を覚える
        for (int i = 0; i < sim.length; i++) {
            int parent = model.bones[sim[i]].parent;
            if (parent >= 0 && slot[parent] >= 0) continue;
            anchorNow(m, parent, origin, rootQ, scale, now3, qp);
            System.arraycopy(now3, 0, anchor, i * 3, 3);
            anchorQ[i].set(qp);
        }
        frameTime = time;
    }

    private void anchorNow(NkModelInstance m, int parent, Vec3 origin, Quaternionf rootQ, float scale, double[] out, Quaternionf outQ) {
        if (parent < 0) {
            out[0] = origin.x;
            out[1] = origin.y;
            out[2] = origin.z;
            outQ.set(rootQ);
            return;
        }
        m.globalPoint(parent, 0, 0, 0, v);
        rootQ.transform(v.mul(scale));
        out[0] = origin.x + v.x;
        out[1] = origin.y + v.y;
        out[2] = origin.z + v.z;
        m.globalRotation(parent, outQ);
        rootQ.mul(outQ, outQ);
    }

    private void step(NkModelInstance m, Vec3 origin, Quaternionf rootQ, float scale, float alpha, boolean reset) {
        for (int i = 0; i < sim.length; i++) {
            NkModel.Bone b = model.bones[sim[i]];
            int o = i * 3, ps = b.parent < 0 ? -1 : slot[b.parent];
            double px, py, pz;
            if (ps >= 0) {
                px = pivot[ps * 3];
                py = pivot[ps * 3 + 1];
                pz = pivot[ps * 3 + 2];
                qp.set(sprung[ps]);
            } else {
                anchorNow(m, b.parent, origin, rootQ, scale, now3, qp);
                if (reset) {
                    System.arraycopy(now3, 0, anchor, o, 3);
                    anchorQ[i].set(qp);
                }
                px = Mth.lerp(alpha, anchor[o], now3[0]);
                py = Mth.lerp(alpha, anchor[o + 1], now3[1]);
                pz = Mth.lerp(alpha, anchor[o + 2], now3[2]);
                anchorQ[i].slerp(qp, alpha, qp);
            }
            float s = scale * parentScale(m, b.parent);
            v.set(b.ox + m.pos[b.index].x, b.oy + m.pos[b.index].y, b.oz + m.pos[b.index].z).mul(s);
            qp.transform(v);
            px += v.x;
            py += v.y;
            pz += v.z;
            qp.mul(m.rot[b.index], q); // q = 揺れが無い時の向き
            if (b.dyn == null) {
                sprung[i].set(q);
                pivot[o] = px;
                pivot[o + 1] = py;
                pivot[o + 2] = pz;
                continue;
            }
            float len = b.tailLength * s;
            q.transform(t.set(b.tx, b.ty, b.tz)); // 休んでいる時の先端の向き
            boolean jump = !reset && sq(px - pivot[o], py - pivot[o + 1], pz - pivot[o + 2]) > 64 * Math.max(1F, s * s * 256);
            if (reset || jump) {
                tail[o] = prev[o] = px + t.x * len;
                tail[o + 1] = prev[o + 1] = py + t.y * len;
                tail[o + 2] = prev[o + 2] = pz + t.z * len;
                sprung[i].set(q);
                delta[i].identity();
                deltaPrev[i].identity();
            } else {
                NkModel.Dyn dyn = b.dyn;
                // 体と一緒に動く分（drag が小さいほど付いて来る）
                rest[i].conjugate(local);
                q.mul(local, local); // 前の歩からの体の回転
                carry(tail, o, px, py, pz, 1F - dyn.drag());
                // v は運んだ後の「完全に付いて行った場合」との差。置いて行かれた分の相対速度になる
                double fx = px + v.x - tail[o], fy = py + v.y - tail[o + 1], fz = pz + v.z - tail[o + 2];
                carry(prev, o, px, py, pz, 1F - dyn.drag());
                float h2 = (float) (STEP * STEP) * K, keep = (float) Math.pow(Mth.clamp(dyn.damp(), 0F, 1F), STEP);
                double x = tail[o] - px, y = tail[o + 1] - py, z = tail[o + 2] - pz;
                double ux = (tail[o] - prev[o]) * keep, uy = (tail[o + 1] - prev[o + 1]) * keep, uz = (tail[o + 2] - prev[o + 2]) * keep;
                float k = Math.max(dyn.stiff(), 0.01F) * h2, gr = dyn.grav() * h2 * len, wi = dyn.wind() * h2 * len;
                q.transform(g.set(bindDown[i])).negate().add(0, -1, 0); // 束縛姿勢と今の「下」の差
                // 減衰比の下限。尾や髪(硬さが主)は歩調と共振しやすいので強く、鎖や提灯(重さが主)は振り子として揺らす。先の節ほど強く
                float st = Math.max(dyn.stiff(), 0.01F), omega = (float) Math.sqrt(K * (st + dyn.grav()));
                float zeta = Math.min(0.80F, 0.10F + 0.75F * st / (st + dyn.grav()) + 0.09F * depth[i]) - (float) (-Math.log(Mth.clamp(dyn.damp(), 0.01F, 1F)) / (2F * omega));
                float air = dyn.air();
                if (air > 0F) { // 薄い布: 体ではなく空気に止められる。速いほど後ろへ真っすぐ流れ、横へ暴れない
                    zeta *= 0.25F;
                    float e = 1F - (float) Math.pow(1F - Math.min(air, 0.95F), STEP);
                    ux -= ux * e;
                    uy -= uy * e;
                    uz -= uz * e;
                    double sx = px - pivot[o], sz = pz - pivot[o + 2], run = Math.sqrt(sx * sx + sz * sz);
                    if (run > 0.02) { // 流れる布の上を、根元から先へ波が走る
                        double w = Math.min(run, 0.4) * 0.16 * Math.min(1, 0.3 + 0.25 * depth[i]) * len, a = simTime * 1.25 - depth[i] * 0.95 + b.index;
                        ux += -sz / run * Math.sin(a) * w;
                        uz += sx / run * Math.sin(a) * w;
                        uy += Math.sin(a * 0.83 + 1.1) * w * 0.8;
                    }
                }
                if (zeta > 0F) {
                    float e = 1F - (float) Math.exp(-2F * zeta * omega * STEP);
                    ux += (fx - ux) * e;
                    uy += (fy - uy) * e;
                    uz += (fz - uz) * e;
                }
                prev[o] = tail[o];
                prev[o + 1] = tail[o + 1];
                prev[o + 2] = tail[o + 2];
                x += ux + (t.x * len - x) * k + g.x * gr + wind.x * wi;
                y += uy + (t.y * len - y) * k + g.y * gr + wind.y * wi;
                z += uz + (t.z * len - z) * k + g.z * gr + wind.z * wi;
                if (dyn.collide() && capsule.length > 0) {
                    d.set((float) x, (float) y, (float) z);
                    collide(d, px, py, pz, b.index, len);
                    x = d.x;
                    y = d.y;
                    z = d.z;
                }
                d.set((float) x, (float) y, (float) z);
                if (d.lengthSquared() < 1e-12F) d.set(t);
                d.normalize();
                // 骨の局所での曲がりに直し、軸ごとの上限をかける
                q.conjugate(local).transform(d);
                deltaPrev[i].set(delta[i]);
                limited(b, d, delta[i]);
                q.mul(delta[i], sprung[i]);
                sprung[i].transform(d.set(b.tx, b.ty, b.tz));
                tail[o] = px + d.x * len;
                tail[o + 1] = py + d.y * len;
                tail[o + 2] = pz + d.z * len;
            }
            rest[i].set(q);
            pivot[o] = px;
            pivot[o + 1] = py;
            pivot[o + 2] = pz;
        }
    }

    /** 点を「前の歩の骨と一緒に動いた場所」へ割合 f だけ運ぶ。local = 体の回転 */
    private void carry(double[] a, int o, double px, double py, double pz, float f) {
        v.set((float) (a[o] - pivot[o]), (float) (a[o + 1] - pivot[o + 1]), (float) (a[o + 2] - pivot[o + 2]));
        local.transform(v);
        a[o] += (px + v.x - a[o]) * f;
        a[o + 1] += (py + v.y - a[o + 1]) * f;
        a[o + 2] += (pz + v.z - a[o + 2]) * f;
    }

    /** 先端の向き(局所)を、休んだ向きからの回転に直して軸ごとに頭打ちにする。端では柔らかく止める */
    private static void limited(NkModel.Bone b, Vector3f to, Quaternionf out) {
        float cx = b.ty * to.z - b.tz * to.y, cy = b.tz * to.x - b.tx * to.z, cz = b.tx * to.y - b.ty * to.x;
        float sin = (float) Math.sqrt(cx * cx + cy * cy + cz * cz), cos = b.tx * to.x + b.ty * to.y + b.tz * to.z;
        float angle = (float) Math.atan2(sin, cos);
        if (angle < 1e-5F) {
            out.identity();
            return;
        }
        if (sin < 1e-5F) { // 真逆を向いた。どちらへ倒してもよい
            cx = 1F;
            cy = cz = 0F;
            sin = 1F;
        }
        float k = angle / sin;
        float x = soft(cx * k, b.dyn.limitX()), y = soft(cy * k, b.dyn.limitY()), z = soft(cz * k, b.dyn.limitZ());
        float a = (float) Math.sqrt(x * x + y * y + z * z);
        if (a < 1e-6F) out.identity();
        else out.fromAxisAngleRad(x / a, y / a, z / a, a);
    }

    private static float soft(float rad, float limitDeg) {
        float l = limitDeg * Mth.DEG_TO_RAD, a = Math.abs(rad);
        if (l <= 0F) return 0F;
        float knee = l * 0.7F;
        if (a <= knee) return rad;
        float over = (a - knee) / (l - knee);
        return Math.copySign(knee + (l - knee) * (over / (1F + over)) * 1F, rad);
    }

    private float parentScale(NkModelInstance m, int parent) {
        if (parent < 0) return 1F;
        int o = parent * 12;
        float[] a = m.global;
        return (float) Math.sqrt(a[o] * a[o] + a[o + 1] * a[o + 1] + a[o + 2] * a[o + 2]);
    }

    private void colliders(NkModelInstance m, Vec3 origin, Quaternionf rootQ, float scale) {
        for (int c = 0; c < model.colliders.size(); c++) {
            NkModel.Collider k = model.colliders.get(c);
            for (int e = 0; e < 2; e++) {
                Vector3f p = e == 0 ? k.a() : k.b();
                m.globalPoint(k.bone(), p.x, p.y, p.z, v);
                rootQ.transform(v.mul(scale));
                capsule[c * 7 + e * 3] = origin.x + v.x;
                capsule[c * 7 + e * 3 + 1] = origin.y + v.y;
                capsule[c * 7 + e * 3 + 2] = origin.z + v.z;
            }
            capsule[c * 7 + 6] = k.radius() * scale;
        }
    }

    /** 先端(支点からの相対)をカプセルの外へ押し出す */
    private void collide(Vector3f p, double px, double py, double pz, int self, float len) {
        for (int c = 0; c < model.colliders.size(); c++) {
            if (model.colliders.get(c).bone() == self) continue;
            int o = c * 7;
            double ax = capsule[o] - px, ay = capsule[o + 1] - py, az = capsule[o + 2] - pz;
            double bx = capsule[o + 3] - capsule[o], by = capsule[o + 4] - capsule[o + 1], bz = capsule[o + 5] - capsule[o + 2];
            double l2 = bx * bx + by * by + bz * bz;
            double u = l2 < 1e-9 ? 0 : Mth.clamp(((p.x - ax) * bx + (p.y - ay) * by + (p.z - az) * bz) / l2, 0, 1);
            double cx = p.x - ax - bx * u, cy = p.y - ay - by * u, cz = p.z - az - bz * u;
            double dist = Math.sqrt(cx * cx + cy * cy + cz * cz), r = capsule[o + 6];
            if (dist >= r || dist < 1e-6) continue;
            double push = (r - dist) / dist;
            p.add((float) (cx * push), (float) (cy * push), (float) (cz * push));
        }
    }

    /** ゆっくり向きを変えるそよ風と、時々の突風。場所でも位相がずれるので、並んだ提灯が揃って揺れない */
    private void windAt(double time, Vec3 at, float power) {
        double p = at.x * 0.35 + at.z * 0.27, a = time * 0.004 + Math.sin(time * 0.0017) * 1.3;
        double gust = 0.05 + 0.035 * Math.sin(time * 0.11 + p) + 0.025 * Math.sin(time * 0.29 + p * 1.7) + 0.20 * Math.pow(Math.max(0, Math.sin(time * 0.021 + p * 0.4)), 6);
        float s = (float) gust * power;
        wind.set((float) Math.cos(a) * s, (float) Math.sin(time * 0.17 + p) * s * 0.15F, (float) Math.sin(a) * s);
    }

    private static double sq(double x, double y, double z) {
        return x * x + y * y + z * z;
    }
}
