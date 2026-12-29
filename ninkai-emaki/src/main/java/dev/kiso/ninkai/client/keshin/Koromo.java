package dev.kiso.ninkai.client.keshin;

import dev.kiso.ninkai.client.keshin.Nui.Fude;
import dev.kiso.ninkai.client.keshin.Nui.Kire;
import dev.kiso.ninkai.keshin.Keshin;
import java.util.Arrays;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 化身の衣ひと揃い: 胴・大袖・裳・帯と結び・襟・面の紐。骨組みから「なりたい形」を作り、布に解かせ、縫い目の飾りを描く */
final class Koromo {
    static final int BC = 36, BR = 18, SC = 14, SR = 10, MC = 17, MR = 11, TC = 4, TR = 12, CR = 12;
    /** 胴の段: 腰からの高さ・横の半径・前後の半径・形を守る強さ */
    private static final float[][] BODY = {
        {2.66F, 0.62F, 0.54F, 1}, {2.48F, 0.78F, 0.63F, 1}, {2.18F, 1.12F, 0.68F, 1}, {1.84F, 1.33F, 0.76F, 0.92F}, {1.32F, 1.22F, 0.80F, 0.85F}, {0.80F, 1.06F, 0.77F, 0.9F}, {0.32F, 0.95F, 0.72F, 1}, {-0.16F, 0.95F, 0.74F, 1},
        {-0.66F, 1.10F, 0.92F, 0.62F}, {-1.20F, 1.27F, 1.10F, 0.45F}, {-1.75F, 1.42F, 1.26F, 0.33F}, {-2.30F, 1.56F, 1.42F, 0.26F}, {-2.82F, 1.70F, 1.57F, 0.21F}, {-3.30F, 1.85F, 1.74F, 0.18F},
        {-3.74F, 2.01F, 1.92F, 0.155F}, {-4.14F, 2.19F, 2.12F, 0.135F}, {-4.50F, 2.40F, 2.34F, 0.12F}, {-4.82F, 2.64F, 2.58F, 0.11F}};
    /** 袖は腕の線の途中で終わる。持ち物は、その先の宙に浮く */
    static final float CUFF = 0.86F;
    final Nuno body = new Nuno(BC, BR, true), mo = new Nuno(MC, MR, false);
    final Nuno[] sleeve = {new Nuno(SC, SR, true), new Nuno(SC, SR, true)}, tare = {new Nuno(TC, TR, false), new Nuno(TC, TR, false)}, cord = {new Nuno(2, CR, false), new Nuno(2, CR, false)};
    /** 自分がその面の内にいる。目の前で揺れる緒は描かない */
    boolean blind;
    private final Nuno[] all = {body, mo, sleeve[0], sleeve[1], tare[0], tare[1], cord[0], cord[1]};
    /** 裾が遅れて回るための、少し前までの体の向き */
    private final float[] yaws = new float[12];
    private boolean sewn;
    float floor;

    /** 飛び込んでくる途中の布の、ずれと回り。布きれごと */
    static final class Fly {
        float x, y, z, turn, tilt, size = 1, hold = 1;
        boolean still = true;
    }

    final Fly[] fly = new Fly[all.length];

    private final Hashira.Shitate cut;

    static Hashira.Shitate cut(Keshin k) {
        return switch (k) {
            case HIOUGI -> Hashira.PLAIN;
            case MIO -> new Hashira.Shitate(0.94F, 0.95F, 1.0F, 1.30F, 0.85F, 1.05F, 0.8F);
            case CHIHAYA -> new Hashira.Shitate(0.88F, 1.08F, 0.9F, 0.82F, 0.45F, 1.12F, 0);
            case TOONARI -> new Hashira.Shitate(0.80F, 0.62F, 0.9F, 0.75F, 0.9F, 0.86F, 0);
            case IWATO -> new Hashira.Shitate(1.26F, 0.90F, 1.5F, 0.80F, 1.5F, 1.06F, 1.25F);
            case HOKUSHIN -> new Hashira.Shitate(0.92F, 1.22F, 1.15F, 1.25F, 0.72F, 1.14F, 0);
        };
    }

    Koromo(Keshin kind) {
        cut = cut(kind);
        for (int i = 0; i < fly.length; i++) fly[i] = new Fly();
        body.gravity = 11;
        for (Nuno s : sleeve) {
            s.gravity = 15;
            s.swell = 5;
        }
        mo.gravity = 12;
        for (Nuno t : tare) {
            t.gravity = 14;
            t.drag = 1.2F;
        }
        for (Nuno c : cord) c.gravity = 16;
        for (Nuno n : all) n.gravity *= cut.heavy();
    }

    // ------------------------------------------------------------ なりたい形

    private final Vector3f v = new Vector3f(), w = new Vector3f(), o = new Vector3f();
    private final Quaternionf q = new Quaternionf();

    private float yawAt(float lag) {
        int i = Math.min(yaws.length - 2, (int) lag);
        return Mth.lerp(Math.min(1, lag - i), yaws[i], yaws[i + 1]);
    }

    private void goals(Hone h, float time) {
        body(h, time);
        for (int s = 0; s < 2; s++) sleeve(h, s);
        train(h, time);
        knot(h);
        cords(h);
        for (int i = 0; i < all.length; i++) if (!fly[i].still) fly(all[i], fly[i], h);
    }

    private void body(Hone h, float time) {
        for (int r = 0; r < BR; r++) {
            float[] b = BODY[r];
            float k = Math.max(0, (r - 8) / (BR - 9F)), w = r < 3 ? Mth.lerp(r / 3F, 1, cut.wide()) : cut.wide() * Mth.lerp(k, 1, cut.hem()), rx = b[1] * w, rz = b[2] * w, drop = b[0];
            if (r <= 5) q.set(h.chest);
            else if (r <= 7) q.set(h.hips);
            else q.rotationY(-yawAt((r - 7) * 0.42F) * Mth.DEG_TO_RAD);
            float spread = 1 + h.flare * (0.15F + 0.85F * k) * (r >= 8 ? 1 : 0), lift = Math.max(0, h.flare) * k * k * 1.5F;
            for (int c = 0; c < BC; c++) {
                float a = c * Mth.TWO_PI / BC, sa = Mth.sin(a), ca = Mth.cos(a);
                // 裾へ行くほど深い襞。ゆっくり回りながら息をする
                float fold = 1 + 0.115F * k * Mth.sin(a * 9 + 0.7F * Mth.sin(time * 0.02F) + r * 0.12F) + 0.05F * k * Mth.sin(a * 5 - time * 0.035F);
                float back = (float) Math.pow((1 - ca) / 2, 1.6) * k * k * 1.9F;
                v.set(sa * rx * spread * fold, 0, ca * rz * spread * fold - back);
                if (r <= 5) {
                    v.y = drop;
                    v.rotate(q).add(h.waist);
                } else if (r <= 7) {
                    v.y = drop;
                    v.rotate(q).add(h.waist);
                } else {
                    // 腰から下は真下へ吊られる
                    v.rotate(q).add(h.waist.x + (h.pelvis.x - h.waist.x) * 1.5F, h.waist.y + drop + lift, h.waist.z + (h.pelvis.z - h.waist.z) * 1.5F);
                }
                if (v.y < floor + 0.10F) v.y = floor + 0.10F;
                body.goal(c, r, v.x, v.y, v.z, b[3]);
            }
        }
    }

    private void sleeve(Hone h, int s) {
        Nuno n = sleeve[s];
        Vector3f a = new Vector3f(), b = new Vector3f(), dir = new Vector3f(), down = new Vector3f(), front = new Vector3f(), back = h.dir(0, 0, -1, new Vector3f());
        for (int r = 0; r < SR; r++) {
            float t = r / (SR - 1F), u = t * CUFF;
            h.arm(s, u, a);
            h.arm(s, Math.min(1, u + 0.05F), b);
            h.arm(s, Math.max(0, u - 0.05F), dir);
            dir.sub(b).negate().normalize();
            down.set(0, -1, 0).fma(0.30F, back);
            down.fma(-down.dot(dir) * 0.85F, dir).normalize();
            front.set(dir).cross(down).normalize();
            if (s == 0) front.negate();
            float e = t * t * (3 - 2 * t), drop = Mth.lerp(e, 1.35F, 3.75F * cut.drop()), thick = Mth.lerp(e, 0.46F, 0.40F * cut.cuff());
            for (int c = 0; c < SC; c++) {
                float p = c * Mth.TWO_PI / SC, low = (1 - Mth.cos(p)) / 2, side = Mth.sin(p);
                // 袖の底は角を丸く落とす
                float d = drop * low * (1 - 0.10F * low * smooth((t - 0.75F) / 0.25F));
                v.set(a).fma(d, down).fma(side * thick * (0.75F + 0.5F * low), front);
                float hold = low < 0.02F ? 1 : r == 0 ? 0.95F : r == 1 ? 0.6F : Mth.lerp(low, 0.34F, 0.055F) * (1 - 0.35F * t);
                n.goal(s == 1 ? c : (SC - c) % SC, r, v.x, v.y, v.z, hold);
            }
        }
    }

    /** 裳: 腰の後ろから、扇のように畳まれて長く引く */
    private void train(Hone h, float time) {
        for (int r = 0; r < MR; r++) {
            float t = r / (MR - 1F), len = t * 7.0F * cut.train();
            q.rotationY(-yawAt(0.4F + t * 7) * Mth.DEG_TO_RAD);
            for (int c = 0; c < MC; c++) {
                float s = c / (MC - 1F) * 2 - 1, a = Mth.PI + s * 1.25F, pleat = (c % 2 == 0 ? 1 : -1) * (0.045F + 0.10F * t);
                float fall = Math.min(len, 4.55F), rest = Math.max(0, len - 4.2F), k = fall / 4.55F, rad = Mth.lerp(k, 0.98F, 2.55F) * cut.wide() * (1 + Math.max(0, h.flare) * k * 0.8F) + pleat;
                v.set(Mth.sin(a) * rad * 1.02F, 0, Mth.cos(a) * rad * (0.92F + 0.12F * k) - k * k * 1.2F - rest * (0.75F + 0.25F * Mth.cos(s * 1.4F)));
                v.x *= 1 + rest * 0.16F;
                v.rotate(q).add(h.waist.x, h.waist.y - 0.42F - fall + Math.max(0, h.flare) * k * 1.0F, h.waist.z);
                float low = floor + 0.16F + 0.10F * Mth.sin(time * 0.05F + s * 3 + t * 5) + (pleat > 0 ? 0.08F : 0);
                if (v.y < low) v.y = low;
                mo.goal(c, r, v.x, v.y, v.z, r == 0 ? 1 : r == 1 ? 0.6F : Mth.lerp(t, 0.34F, 0.055F));
            }
        }
    }

    private void knot(Hone h) {
        for (int s = 0; s < 2; s++) {
            float e = s == 0 ? -1 : 1;
            for (int r = 0; r < TR; r++) {
                float t = r / (TR - 1F);
                for (int c = 0; c < TC; c++) {
                    float x = (c / (TC - 1F) - 0.5F) * (0.62F + 0.36F * t);
                    v.set(e * (0.34F + 1.05F * t) + x, -0.05F - 4.4F * t, -1.02F * cut.wide() - 1.25F * t);
                    v.rotate(h.hips).add(h.waist);
                    if (v.y < floor + 0.12F) v.y = floor + 0.12F;
                    tare[s].goal(c, r, v.x, v.y, v.z, r == 0 ? 1 : r == 1 ? 0.7F : 0.12F * (1 - t) + 0.03F);
                }
            }
        }
    }

    private void cords(Hone h) {
        for (int s = 0; s < 2; s++) {
            float e = s == 0 ? -1 : 1;
            v.set(e * 0.76F, 0.10F, 0.02F).rotate(h.head).add(h.mask);
            for (int r = 0; r < CR; r++) {
                float t = r / (CR - 1F);
                h.dir(e * 0.35F * t, -3.0F * t, -0.35F * t, o);
                float wide = t > 0.80F ? 0.17F : 0.075F;
                for (int c = 0; c < 2; c++) {
                    h.dir((c == 0 ? -1 : 1) * wide * 0.5F, 0, (c == 0 ? -1 : 1) * wide * 0.85F * e, w);
                    cord[s].goal(c, r, v.x + o.x + w.x, v.y + o.y, v.z + o.z + w.z, r == 0 ? 1 : 0.05F * (1 - t) + 0.01F);
                }
            }
        }
    }

    private void fly(Nuno n, Fly f, Hone h) {
        float cx = 0, cy = 0, cz = 0;
        for (int i = 0; i < n.size(); i++) {
            cx += n.gx[i];
            cy += n.gy[i];
            cz += n.gz[i];
        }
        cx /= n.size();
        cy /= n.size();
        cz /= n.size();
        q.rotationY(f.turn).rotateX(f.tilt);
        h.dir(f.x, f.y, f.z, o);
        for (int i = 0; i < n.size(); i++) {
            v.set(n.gx[i] - cx, n.gy[i] - cy, n.gz[i] - cz).mul(f.size).rotate(q);
            n.gx[i] = v.x + cx + o.x;
            n.gy[i] = v.y + cy + o.y;
            n.gz[i] = v.z + cz + o.z;
            n.hold[i] = Math.min(n.hold[i], Math.max(n.hold[i] * f.hold, 0.02F));
        }
    }

    // ------------------------------------------------------------ 毎tick

    void place(Hone h, float yaw, float time) {
        Arrays.fill(yaws, yaw);
        goals(h, time);
        if (!sewn) {
            for (Nuno n : all) n.sew(1.02F);
            sewn = true;
        }
        for (Nuno n : all) n.settle();
    }

    /** 縫い上がりの寸法だけを決める。立ち姿の骨組みで呼ぶ */
    void sew(Hone h, float yaw) {
        Arrays.fill(yaws, yaw);
        goals(h, 0);
        for (Nuno n : all) n.sew(1.02F);
        sewn = true;
    }

    /**
     * @param dx 足元の動き
     * @param falling 誰もいなくなった衣が、ただ落ちる
     */
    void tick(Hone h, float yaw, float dx, float dy, float dz, float wx, float wz, float time, boolean falling) {
        // 数字の巻き戻し（±360）で裾が一周しないように
        float turn = Mth.wrapDegrees(yaw - yaws[0]);
        if (Math.abs(yaw - yaws[0]) > 330) for (int i = 0; i < yaws.length; i++) yaws[i] += yaw - yaws[0] - turn;
        System.arraycopy(yaws, 0, yaws, 1, yaws.length - 1);
        yaws[0] = yaw;
        if (!falling) goals(h, time);
        for (Nuno n : all) {
            n.floor = floor + 0.04F;
            float keep = n == body ? 0.55F : n == mo ? 0.92F : 0.75F;
            n.tick(dx, dy, dz, keep, wx, wz, time, falling);
        }
        if (!falling) for (Nuno s : sleeve) s.avoid(h.waist.x, h.waist.z, 0.95F, h.waist.y + 1.4F, h.waist.y - 3.5F);
    }

    // ------------------------------------------------------------ 描く

    private final float[] bodyP = new float[BC * BR * 3], sleeveP = new float[SC * SR * 3], moP = new float[MC * MR * 3], tareP = new float[TC * TR * 3], cordP = new float[2 * CR * 3], strip = new float[40 * 3 * 3];

    /** 燃え広がりの模様。k=0 で無傷、1 で跡形もない。upper から先に消えるか、裾から消えるか */
    static Nui.Mura burning(float k, boolean fromHem) {
        if (k <= 0) return null;
        return (u, v) -> Mth.clamp(k * 1.9F - (fromHem ? 1 - v : v) * 0.9F, 0, 1);
    }

    /**
     * @param f 2つの tick の間 0..1
     * @param fineness 布の割りの細かさ（1〜3）
     * @param burn 布きれごとの焼け具合（{@link #all} の順。0=胴 1=裳 2,3=袖 4,5=垂れ 6,7=紐）
     */
    void draw(Fude c, Hone h, float f, int fineness, float ox, float oy, float oz, float[] burn, boolean fromHem) {
        body.pose(f, bodyP);
        if (burn[0] < 1) {
            Nui.Mura m = burning(burn[0], fromHem);
            Nui.sheet(c, Kire.BODY, bodyP, BC, BR, true, fineness, ox, oy, oz, new Nui.Mura() {
                @Override
                public float burn(float u, float v) {
                    return m == null ? 0 : m.burn(u, v);
                }

                @Override
                public float inner(float u, float v) {
                    // 襟元と裾ほど、中の力が透ける
                    return 0.45F + 0.55F * v + 0.35F * Math.max(0, 1 - v * 5);
                }
            });
            obi(c, ox, oy, oz, m);
            collar(c, ox, oy, oz, m);
            bow(c, h, ox, oy, oz, burn[0]);
        }
        if (burn[1] < 1) {
            mo.pose(f, moP);
            Nui.sheet(c, Kire.MO, moP, MC, MR, false, fineness, ox, oy, oz, burning(burn[1], fromHem));
        }
        for (int s = 0; s < 2; s++) {
            if (burn[2 + s] < 1) {
                sleeve[s].pose(f, sleeveP);
                float b = burn[2 + s];
                Nui.sheet(c, Kire.SLEEVE, sleeveP, SC, SR, true, fineness, ox, oy, oz, b <= 0 ? null : (u, v) -> Mth.clamp(b * 1.9F - (1 - v) * 0.9F, 0, 1));
            }
            if (burn[4 + s] < 1) {
                tare[s].pose(f, tareP);
                float b = burn[4 + s];
                c.burn = 0;
                Nui.sheet(c, Kire.TARE, tareP, TC, TR, false, fineness, ox, oy, oz, b <= 0 ? null : (u, v) -> Mth.clamp(b * 1.9F - (1 - v) * 0.9F, 0, 1));
            }
            if (burn[6 + s] < 1 && !blind) {
                cord[s].pose(f, cordP);
                c.burn = burn[6 + s];
                Nui.sheet(c, Kire.CORD, cordP, 2, CR, false, fineness, ox, oy, oz, null);
                c.burn = 0;
            }
        }
    }

    /** 今描いている胴の上の点。col 0..BC（ひと回り）、row 0..BR-1。out は法線の分だけ外へ出す */
    private void onBody(float col, float row, float out, Vector3f p) {
        int c = Mth.floor(col), r = Math.min(BR - 2, (int) row);
        float a = col - c, b = row - r;
        at(c, r, a, p);
        at(c, r + 1, a, w);
        p.lerp(w, b);
        at(c - 1, r, a, v);
        at(c + 1, r, a, o);
        o.sub(v);
        at(c, r + 1, a, w);
        at(c, Math.max(0, r - 1), a, v);
        w.sub(v);
        w.cross(o).normalize();
        p.fma(out, w);
    }

    private void at(int c, int r, float t, Vector3f p) {
        int a = (r * BC + Math.floorMod(c - 1, BC)) * 3, b = (r * BC + Math.floorMod(c, BC)) * 3, d = (r * BC + Math.floorMod(c + 1, BC)) * 3, e = (r * BC + Math.floorMod(c + 2, BC)) * 3;
        float t2 = t * t, t3 = t2 * t, w0 = -0.5F * t3 + t2 - 0.5F * t, w1 = 1.5F * t3 - 2.5F * t2 + 1, w2 = -1.5F * t3 + 2 * t2 + 0.5F * t, w3 = 0.5F * t3 - 0.5F * t2;
        p.set(bodyP[a] * w0 + bodyP[b] * w1 + bodyP[d] * w2 + bodyP[e] * w3, bodyP[a + 1] * w0 + bodyP[b + 1] * w1 + bodyP[d + 1] * w2 + bodyP[e + 1] * w3, bodyP[a + 2] * w0 + bodyP[b + 2] * w1 + bodyP[d + 2] * w2 + bodyP[e + 2] * w3);
    }

    private void obi(Fude c, float ox, float oy, float oz, Nui.Mura m) {
        Vector3f p = new Vector3f();
        float b = m == null ? 0 : m.burn(0, 0.4F);
        if (b >= 1) return;
        c.burn = b;
        for (int half = 0; half < 2; half++) {
            for (int r = 0; r < 4; r++) {
                for (int i = 0; i <= 18; i++) {
                    onBody(half * 18 + i, 5.75F + r * 0.62F, r == 0 || r == 3 ? 0.05F : 0.115F, p);
                    int k = (r * 19 + i) * 3;
                    if (k + 2 >= obiP.length) continue;
                    obiP[k] = p.x;
                    obiP[k + 1] = p.y;
                    obiP[k + 2] = p.z;
                }
            }
            Nui.sheet(c, Kire.OBI, obiP, 19, 4, false, 1, ox, oy, oz, null);
        }
        c.burn = 0;
    }

    private final float[] obiP = new float[19 * 4 * 3];
    /** 襟の通り道: 背の中央 → 肩 → 胸 → 帯。u は胴のひと回り、段は胴の段 */
    private static final float[][] ERI = {{0.50F, 0.0F}, {0.42F, 0.05F}, {0.34F, 0.35F}, {0.26F, 0.95F}, {0.185F, 1.75F}, {0.125F, 2.60F}, {0.080F, 3.50F}, {0.040F, 4.40F}, {0.0F, 5.30F}, {-0.035F, 6.10F}};

    private void collar(Fude c, float ox, float oy, float oz, Nui.Mura m) {
        float b = m == null ? 0 : m.burn(0, 0.1F);
        if (b >= 1) return;
        c.burn = b;
        Vector3f p = new Vector3f();
        for (int s = 0; s < 2; s++) {
            for (int i = 0; i < ERI.length; i++) {
                float u = s == 0 ? ERI[i][0] : 1 - ERI[i][0], wide = 0.030F + 0.030F * Math.min(1, i / 4F);
                for (int k = 0; k < 3; k++) {
                    // 襟は首の側が立ち、外の縁は体に沿う
                    float side = (k - 1) * wide * (s == 0 ? 1 : -1);
                    onBody((u + side) * BC, Math.max(0, ERI[i][1] + (k - 1) * 0.10F), (k == 1 ? 0.10F : 0.055F) + (s == 1 ? 0.045F : 0), p);
                    if (i < 3) p.y += (3 - i) * 0.05F * (k == 0 ? 1.4F : 0.8F);
                    int o = (i * 3 + (s == 0 ? k : 2 - k)) * 3;
                    strip[o] = p.x;
                    strip[o + 1] = p.y;
                    strip[o + 2] = p.z;
                }
            }
            sheetTurned(c, Kire.COLLAR, strip, 3, ERI.length, 3, ox, oy, oz, s == 1);
        }
        c.burn = 0;
    }

    /** 絵の横を布の縦へ使う帯（襟・結びの羽根）。flip で表裏を入れ替える */
    private void sheetTurned(Fude c, Kire k, float[] p, int cols, int rows, int fineness, float ox, float oy, float oz, boolean flip) {
        Nui.turned = flip ? 2 : 1;
        Nui.sheet(c, k, p, cols, rows, false, fineness, ox, oy, oz, null);
        Nui.turned = 0;
    }

    private final float[] wing = new float[3 * 13 * 3];

    /** 帯の結び: 蝶の羽根のような大きな輪を左右に、真ん中を結び目で締める */
    private void bow(Fude c, Hone h, float ox, float oy, float oz, float burn) {
        c.burn = Mth.clamp(burn * 1.6F - 0.3F, 0, 1);
        if (c.gone()) return;
        float big = cut.bow(), waist = cut.wide();
        q.set(h.hips);
        if (big > 0) for (int s = 0; s < 2; s++) {
            float e = s == 0 ? -1 : 1;
            for (int i = 0; i < 13; i++) {
                float t = i / 12F, out = Mth.sin(t * Mth.PI), loop = Mth.sin(t * Mth.TWO_PI);
                for (int k = 0; k < 3; k++) {
                    float y = (k - 1) * (0.26F + 0.34F * out);
                    v.set(e * (0.10F + 1.75F * out * big), 0.10F + 0.42F * out + y * (0.4F + 0.6F * big) + (k - 1) * 0.1F * out - 0.28F * out * out, -0.98F * waist - 0.34F * loop - 0.26F * out - Math.abs(k - 1) * -0.06F);
                    v.rotate(q).add(h.waist);
                    int o = (i * 3 + (s == 0 ? k : 2 - k)) * 3;
                    wing[o] = v.x;
                    wing[o + 1] = v.y;
                    wing[o + 2] = v.z;
                }
            }
            sheetTurned(c, Kire.KNOT, wing, 3, 13, 2, ox, oy, oz, false);
        }
        for (int i = 0; i < 7; i++) {
            float a = i / 6F * Mth.TWO_PI;
            for (int k = 0; k < 3; k++) {
                v.set((k - 1) * 0.24F, 0.08F + Mth.cos(a) * 0.40F, -1.02F * waist - Mth.sin(a) * (k == 1 ? 0.36F : 0.27F)).rotate(q).add(h.waist);
                int o = (i * 3 + 2 - k) * 3;
                wing[o] = v.x;
                wing[o + 1] = v.y;
                wing[o + 2] = v.z;
            }
        }
        Nui.sheet(c, Kire.COLLAR, wing, 3, 7, false, 2, ox, oy, oz, null);
        c.burn = 0;
    }

    /** 今描いている胴の裾の点（炎の置き場所）。u 0..1 */
    Vector3f hem(float u, Vector3f out) {
        at(Mth.floor(u * BC), BR - 1, 0, out);
        return out;
    }

    /** 袖口の中（炎の置き場所）。draw の後に、tick の終わりの姿から読む */
    void cuff(int s, float low, Vector3f out) {
        Nuno n = sleeve[s];
        int r = SR - 1, a = n.at(Math.round(low * SC / 2F), r), b = n.at((SC - Math.round(low * SC / 2F)) % SC, r);
        out.set((n.x[a] + n.x[b]) / 2, (n.y[a] + n.y[b]) / 2, (n.z[a] + n.z[b]) / 2);
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
