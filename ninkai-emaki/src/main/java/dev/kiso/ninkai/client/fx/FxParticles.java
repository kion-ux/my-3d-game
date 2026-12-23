package dev.kiso.ninkai.client.fx;

import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3f;

/** 粒子の置き場。配列ごとに値を持つ（構造体の配列にしない）ので、数千個でも割り当てなしで回せる。 */
final class FxParticles {
    private static final int CAP = 6400;
    private final double[] x = new double[CAP], y = new double[CAP], z = new double[CAP];
    private final double[] ox = new double[CAP], oy = new double[CAP], oz = new double[CAP];
    private final float[] vx = new float[CAP], vy = new float[CAP], vz = new float[CAP];
    private final float[] age = new float[CAP], life = new float[CAP], size = new float[CAP], rot = new float[CAP], spin = new float[CAP], seed = new float[CAP];
    private final int[] tint = new int[CAP];
    private final byte[] light = new byte[CAP], state = new byte[CAP]; // state: 1=視点座標 2=着地済み
    private final FxEmitter[] kind = new FxEmitter[CAP];
    private final Trail[] trail = new Trail[CAP];
    private int n;
    private int stamp;
    private final BlockPos.MutableBlockPos bp = new BlockPos.MutableBlockPos();
    private final Vector3f t0 = new Vector3f();
    private final FxPath path = new FxPath();
    int drawn;

    private static final class Trail {
        final float[] p;
        // 世界座標のままでは float の精度が足りないので、生まれた場所からの相対で持つ
        final double bx, by, bz;
        int len;

        Trail(int cap, double bx, double by, double bz) {
            p = new float[cap * 3];
            this.bx = bx;
            this.by = by;
            this.bz = bz;
        }
    }

    int size() {
        return n;
    }

    void clear() {
        Arrays.fill(kind, 0, n, null);
        Arrays.fill(trail, 0, n, null);
        n = 0;
    }

    /** 距離と混み具合で間引く。主役(core)の粒は残す */
    int allowance(FxEmitter e, int want, FxPose at) {
        int budget = FxQuality.particleBudget();
        if (n >= budget) return e.core ? Math.min(want, Math.min(CAP - n, 64)) : 0;
        if (e.core || want <= 0) return Math.min(want, CAP - n);
        float k = switch (FxQuality.current()) {
            case LOW -> 0.4F;
            case MEDIUM -> 0.7F;
            case HIGH -> 1F;
        };
        if (!at.view) {
            Vec3 c = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            double d = c.distanceToSqr(at.x, at.y, at.z);
            if (d > 96 * 96) return 0;
            if (d > 48 * 48) return 0; // 遠くは芯だけ
            if (d > 24 * 24) k *= 0.6F;
        }
        if (n > budget * 0.7F) k *= 0.5F;
        float f = want * k;
        int i = (int) f;
        return Math.min(i + (e.rnd.nextFloat() < f - i ? 1 : 0), CAP - n);
    }

    void spawn(FxEmitter e, double px, double py, double pz, float dx, float dy, float dz, float startAge, boolean view) {
        if (n >= CAP) return;
        int i = n++;
        // 生まれた時刻のぶんだけ先へ進めておく。連続して出る粒がtickごとの塊に見えない
        x[i] = ox[i] = px + dx * startAge;
        y[i] = oy[i] = py + dy * startAge;
        z[i] = oz[i] = pz + dz * startAge;
        vx[i] = dx;
        vy[i] = dy;
        vz[i] = dz;
        age[i] = startAge;
        life[i] = Math.max(1, e.life0 + (e.life1 - e.life0) * e.rnd.nextFloat());
        size[i] = e.size0 + (e.size1 - e.size0) * e.rnd.nextFloat();
        rot[i] = e.rot0 + (e.rot1 - e.rot0) * e.rnd.nextFloat();
        spin[i] = (e.spin0 + (e.spin1 - e.spin0) * e.rnd.nextFloat()) * (e.spin0 < 0 || e.rnd.nextBoolean() ? 1 : -1);
        seed[i] = e.rnd.nextFloat();
        tint[i] = e.tints[e.rnd.nextInt(e.tints.length)];
        state[i] = (byte) (view ? 1 : 0);
        kind[i] = e;
        light[i] = (byte) (e.style.lit > 0 ? view ? FxDraw.lightAt(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition())
            : e.local ? FxDraw.lightAt(e.pose.x, e.pose.y, e.pose.z) : FxDraw.lightAt(px, py, pz) : 0xFF);
        trail[i] = null;
        if (e.trail != null) {
            Trail t = trail[i] = new Trail(e.trailLength + 1, x[i], y[i], z[i]);
            push(t, i);
        }
    }

    private void push(Trail t, int i) {
        int cap = t.p.length / 3;
        System.arraycopy(t.p, 0, t.p, 3, (cap - 1) * 3);
        t.p[0] = (float) (x[i] - t.bx);
        t.p[1] = (float) (y[i] - t.by);
        t.p[2] = (float) (z[i] - t.bz);
        t.len = Math.min(cap, t.len + 1);
    }

    void tick(ClientLevel level) {
        long now = FxEngine.ticks();
        for (int i = 0; i < n; i++) {
            FxEmitter e = kind[i];
            age[i]++;
            ox[i] = x[i];
            oy[i] = y[i];
            oz[i] = z[i];
            if (age[i] >= life[i]) {
                if (e.onDeath != null) e.onDeath.emitAt(x[i], y[i], z[i], (state[i] & 1) != 0, e.onDeathCount);
                remove(i--);
                continue;
            }
            rot[i] += spin[i];
            if ((state[i] & 2) == 0) {
                move(level, i, e, now);
                if (kind[i] != e) { // move の中で消えた
                    i--;
                    continue;
                }
            } else {
                spin[i] = 0;
            }
            if (trail[i] != null) push(trail[i], i);
            if (e.style.lit > 0 && !e.local && ((int) age[i] & 7) == 0 && (state[i] & 1) == 0) light[i] = (byte) FxDraw.lightAt(x[i], y[i], z[i]);
        }
    }

    private void move(ClientLevel level, int i, FxEmitter e, long now) {
        float ax = vx[i], ay = vy[i] - e.gravity, az = vz[i];
        if (e.turb != 0) {
            // 発散の小さい擬似カール雑音。位相を粒ごとに少しずらす
            double f = e.turbScale, t = now * 0.05 + seed[i] * 1.5;
            double px = x[i] * f, py = y[i] * f, pz = z[i] * f;
            ax += e.turb * (float) (Math.sin(py * 2.1 + t * 1.3) + Math.cos(pz * 1.7 - t));
            ay += e.turb * (float) (Math.sin(pz * 1.9 + t) + Math.cos(px * 2.3 + t * 0.7));
            az += e.turb * (float) (Math.sin(px * 1.8 - t * 1.1) + Math.cos(py * 2.0 + t));
        }
        if (e.attractor != null) {
            Vec3 g = e.attractor.get();
            double dx = g.x - x[i], dy = g.y - y[i], dz = g.z - z[i], d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d < e.attractKill) {
                age[i] = life[i];
            } else {
                float k = (float) (e.attract / Math.max(d, 0.2));
                ax += dx * k;
                ay += dy * k;
                az += dz * k;
            }
        }
        ax *= e.drag;
        ay *= e.drag;
        az *= e.drag;
        if (e.orbit != 0) {
            double cx = e.local ? 0 : e.pose.x, cy = e.local ? 0 : e.pose.y, cz = e.local ? 0 : e.pose.z;
            Vec3 k = e.orbitAxis;
            double rx = x[i] - cx, ry = y[i] - cy, rz = z[i] - cz, c = Math.cos(e.orbit), s = Math.sin(e.orbit), dot = (rx * k.x + ry * k.y + rz * k.z) * (1 - c);
            x[i] = cx + rx * c + (k.y * rz - k.z * ry) * s + k.x * dot;
            y[i] = cy + ry * c + (k.z * rx - k.x * rz) * s + k.y * dot;
            z[i] = cz + rz * c + (k.x * ry - k.y * rx) * s + k.z * dot;
        }
        vx[i] = ax;
        vy[i] = ay;
        vz[i] = az;
        if (e.hit == FxEmitter.Hit.NONE || e.local || (state[i] & 1) != 0) {
            x[i] += ax;
            y[i] += ay;
            z[i] += az;
            return;
        }
        boolean h = false;
        y[i] += ay;
        if (solid(level, x[i], y[i], z[i])) {
            y[i] = oy[i];
            h = true;
            boolean down = ay < 0;
            switch (e.hit) {
                case BOUNCE -> {
                    vy[i] = -ay * e.restitution;
                    vx[i] *= 0.7F;
                    vz[i] *= 0.7F;
                    if (down && Math.abs(vy[i]) < 0.04F) vy[i] = 0;
                }
                default -> vy[i] = 0;
            }
            if (down) y[i] = floorOf(level, x[i], oy[i] + ay, z[i], oy[i]);
        }
        x[i] += ax;
        z[i] += az;
        if (solid(level, x[i], y[i] + 0.02, z[i])) {
            x[i] = ox[i];
            z[i] = oz[i];
            h = true;
            float k = e.hit == FxEmitter.Hit.BOUNCE ? -e.restitution : 0;
            vx[i] *= k;
            vz[i] *= k;
        }
        if (h) {
            if (e.onHit != null) e.onHit.emitAt(x[i], y[i] + 0.03, z[i], false, e.onHitCount);
            if (e.hit == FxEmitter.Hit.STICK) state[i] |= 2;
            else if (e.hit == FxEmitter.Hit.DIE) age[i] = life[i];
        }
    }

    private boolean solid(ClientLevel level, double px, double py, double pz) {
        BlockState s = level.getBlockState(bp.set(px, py, pz));
        if (s.isAir()) return false;
        VoxelShape v = s.getCollisionShape(level, bp);
        if (v.isEmpty()) return false;
        if (s.isCollisionShapeFullBlock(level, bp)) return true;
        double fx = px - bp.getX(), fy = py - bp.getY(), fz = pz - bp.getZ();
        for (net.minecraft.world.phys.AABB b : v.toAabbs()) {
            if (b.contains(fx, fy, fz)) return true;
        }
        return false;
    }

    private double floorOf(ClientLevel level, double px, double py, double pz, double fallback) {
        BlockState s = level.getBlockState(bp.set(px, py, pz));
        VoxelShape v = s.getCollisionShape(level, bp);
        return v.isEmpty() ? fallback : Math.min(fallback, bp.getY() + v.max(net.minecraft.core.Direction.Axis.Y) + 0.01);
    }

    private void remove(int i) {
        int l = --n;
        x[i] = x[l]; y[i] = y[l]; z[i] = z[l];
        ox[i] = ox[l]; oy[i] = oy[l]; oz[i] = oz[l];
        vx[i] = vx[l]; vy[i] = vy[l]; vz[i] = vz[l];
        age[i] = age[l]; life[i] = life[l]; size[i] = size[l]; rot[i] = rot[l]; spin[i] = spin[l]; seed[i] = seed[l];
        tint[i] = tint[l]; light[i] = light[l]; state[i] = state[l];
        kind[i] = kind[l]; trail[i] = trail[l];
        kind[l] = null;
        trail[l] = null;
    }

    void render(FxDraw world, FxDraw hand, float partial) {
        stamp++;
        drawn = 0;
        FxEmitter bound = null;
        FxDraw boundTo = null;
        boolean fp = Minecraft.getInstance().options.getCameraType().isFirstPerson();
        for (int i = 0; i < n; i++) {
            FxEmitter e = kind[i];
            float a = Math.max(0, age[i] - 1 + partial), t = a / life[i];
            if (t >= 1) continue;
            double px = Mth.lerp(partial, ox[i], x[i]), py = Mth.lerp(partial, oy[i], y[i]), pz = Mth.lerp(partial, oz[i], z[i]);
            FxDraw d = world;
            if (e.local) {
                if (!e.resolveForDraw(partial, stamp)) continue;
                d = e.drawPose.view ? hand : world;
                px += e.drawPose.x;
                py += e.drawPose.y;
                pz += e.drawPose.z;
            } else if ((state[i] & 1) != 0) {
                d = hand;
            }
            if (d == hand && !fp) continue;
            float cx = (float) (px - d.camX), cy = (float) (py - d.camY), cz = (float) (pz - d.camZ);
            float s = size[i] * Curve.sample(e.size, t);
            float alpha = Curve.sample(e.alpha, t);
            if (trail[i] != null) drawTrail(d, e, i, alpha, px, py, pz);
            if (s <= 0.0005F || alpha <= 0.003F) continue;
            // 目の前に来た大きな煙や炎は薄くする。視界を丸ごと塞がない
            if (d == world && s > 0.12F) {
                float near = (Mth.sqrt(cx * cx + cy * cy + cz * cz) - s * 0.7F - 0.25F) / (s * 1.8F + 0.35F);
                if (near <= 0.01F) continue;
                if (near < 1) alpha *= near;
            }
            if (cx * d.fwd.x + cy * d.fwd.y + cz * d.fwd.z < -s * 2) continue; // カメラの後ろ
            if (bound != e || boundTo != d || trail[i] != null) {
                d.particleStyle(e.style);
                bound = e;
                boundTo = d;
            }
            float heat = e.heat == null ? e.baseHeat() : Curve.sample(e.heat, t) * e.baseHeat();
            float er = e.erode == null ? 0 : Curve.sample(e.erode, t);
            float frame = 0;
            FxSprite sp = e.style.sprite;
            if (sp != null && sp.ready) {
                float start = e.randomStart ? seed[i] * sp.frames : 0;
                frame = switch (e.play) {
                    case 1 -> start + a * sp.fps / 20F;
                    case 2 -> (int) (seed[i] * sp.frames);
                    default -> start + Math.min(t, 0.9999F) * sp.frames;
                };
            }
            float r = (rot[i] - spin[i] * (1 - partial)) * Mth.DEG_TO_RAD;
            Vector3f R = d.right, U = d.up;
            switch (e.face) {
                case CAMERA -> {
                    float c = Mth.cos(r) * s, k = Mth.sin(r) * s;
                    d.particle(cx, cy, cz, R.x * c + U.x * k, R.y * c + U.y * k, R.z * c + U.z * k, U.x * c - R.x * k, U.y * c - R.y * k, U.z * c - R.z * k,
                        frame, tint[i], alpha, heat, er, light[i] & 255);
                }
                case STREAK -> {
                    float sx = vx[i], sy = vy[i], sz = vz[i], sp2 = Mth.sqrt(sx * sx + sy * sy + sz * sz);
                    if (sp2 < 1e-4F) {
                        sx = U.x;
                        sy = U.y;
                        sz = U.z;
                    } else {
                        sx /= sp2;
                        sy /= sp2;
                        sz /= sp2;
                    }
                    float len = s * (1 + sp2 * e.streak * 10);
                    float wx = sy * cz - sz * cy, wy = sz * cx - sx * cz, wz = sx * cy - sy * cx;
                    float il = s * Mth.invSqrt(wx * wx + wy * wy + wz * wz + 1e-9F);
                    // 頭が粒の位置に来るよう半分だけ後ろへ
                    d.particle(cx - sx * len * 0.6F, cy - sy * len * 0.6F, cz - sz * len * 0.6F, wx * il, wy * il, wz * il, sx * len, sy * len, sz * len,
                        frame, tint[i], alpha, heat, er, light[i] & 255);
                }
                case FLAT -> {
                    float c = Mth.cos(r) * s, k = Mth.sin(r) * s;
                    d.particle(cx, cy, cz, c, 0, k, -k, 0, c, frame, tint[i], alpha, heat, er, light[i] & 255);
                }
                default -> {
                    // 自分の軸のまわりを裏返りながら舞う
                    float w = seed[i] * 6.28F, c = Mth.cos(r), k = Mth.sin(r);
                    t0.set(Mth.sin(w), 0.35F, Mth.cos(w)).normalize();
                    float bx = -t0.z, bz = t0.x, bl = s * Mth.invSqrt(bx * bx + bz * bz);
                    bx *= bl;
                    bz *= bl;
                    float qx = t0.y * bz, qy = t0.z * bx - t0.x * bz, qz = -t0.y * bx;
                    d.particle(cx, cy, cz, t0.x * s, t0.y * s, t0.z * s, bx * c + qx * k, qy * k, bz * c + qz * k, frame, tint[i], alpha, heat, er, light[i] & 255);
                }
            }
            drawn++;
        }
    }

    private void drawTrail(FxDraw d, FxEmitter e, int i, float alpha, double px, double py, double pz) {
        Trail t = trail[i];
        if (t.len < 2) return;
        path.clear();
        path.add(px, py, pz, e.trailWidth * size[i] / Math.max(e.size1, 1e-4F), 1);
        double bx = t.bx + (e.local ? e.drawPose.x : 0), by = t.by + (e.local ? e.drawPose.y : 0), bz = t.bz + (e.local ? e.drawPose.z : 0);
        for (int k = 1; k < t.len; k++) {
            float f = 1F - k / (float) t.len;
            path.add(t.p[k * 3] + bx, t.p[k * 3 + 1] + by, t.p[k * 3 + 2] + bz, e.trailWidth * size[i] / Math.max(e.size1, 1e-4F) * f, f);
        }
        float keep = e.trail.alpha;
        e.trail.alpha = keep * alpha;
        d.ribbon(e.trail, path);
        e.trail.alpha = keep;
    }
}
