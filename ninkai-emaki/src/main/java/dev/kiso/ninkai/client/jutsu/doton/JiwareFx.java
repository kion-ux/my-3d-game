package dev.kiso.ninkai.client.jutsu.doton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.pack.doton.Jiware;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 題: 大地の裂け目。乾いた田の面のように折れ線で割れ、草のついた土の板が両の縁で跳ね上がる。底には地の火が赤く沈む。
 * 流れ: 髪の毛ほどの罅が先を走る(0〜8) → 一間遅れて口が開き、板が跳ね、行き過ぎて止まる → 赤い底が息づき、縁から土くれが落ち続ける(〜46) → 震え → 2tickで閉じ、板どうしが噛んで背骨のように立つ(48) → 土の幕が両側へ倒れ、合わせ目の火が消え、板が崩れて沈む(〜150)。
 * 見せ場: 一人称は足もとから敵へ一直線に開く赤い口。三人称は、閉じた瞬間に立ち並ぶ土の背鰭と、吐き出されて宙を舞う敵。
 */
final class JiwareFx {
    /** 地の底の火。暗い赤から先へは滅多に行かない */
    private static final FxRamp SOKO = FxRamp.stops(0F, 0x080203, 0.24F, 0x2A0706, 0.46F, 0x6E140A, 0.66F, 0xB8320E, 0.82F, 0xF0761E, 0.94F, 0xFFC158, 1F, 0xFFF0C0);
    private static final Map<Integer, Rift> OPEN = new HashMap<>();
    private static final float SPEED = (float) Jiware.SPEED;

    private JiwareFx() {}

    static void register() {
        FxRegistry.register("doton/jiware/sakeru", c -> new Rift(c).begin());
        FxRegistry.register("doton/jiware/tojiru", c -> {
            Rift r = OPEN.remove((int) c.param(0, 0));
            if (r != null) r.shut();
        });
    }

    private static final class Rift {
        private final FxContext c;
        private final int seed, n;
        private final float half, depth;
        private final List<Vec3> path;
        private final Vec3[] side;
        /** 掘られなかった所（保護された地面など）は、地に黒い裂け目を描く */
        private final boolean[] flat;
        private final FxStyle turf, soil, rock, floor, haze, seam, black;
        private final FxRamp dust;
        private final float yawMain;
        private float shutAt = Float.MAX_VALUE;
        private FxNode node;

        Rift(FxContext c) {
            this.c = c;
            seed = (int) c.param(0, 1);
            half = c.param(1, 1.5F);
            depth = c.param(2, 4);
            path = Jiware.path(c.level, c.pos, c.target, seed);
            n = path.size();
            side = new Vec3[n];
            flat = new boolean[n];
            for (int i = 0; i < n; i++) {
                Vec3 t = path.get(Math.min(i + 1, n - 1)).subtract(path.get(Math.max(i - 1, 0))).multiply(1, 0, 1).normalize();
                side[i] = new Vec3(-t.z, 0, t.x);
            }
            Vec3 on = c.pos.add(0, 0.2, 0);
            turf = MoguriFx.turf(c, on);
            soil = RockMesh.skin(RockMesh.soil(c, on), c.pos);
            rock = RockMesh.skin(IwayariFx.stone(c, on), c.pos).tint(0xC8B8A8);
            dust = RockMesh.dust(c, on);
            floor = FxStyle.tile("flame", "noise").uvA(3.2F, 0.9F).scrollA(0.004F, 0).uvB(2.3F, 0.7F).scrollB(-0.006F, 0.003F).warp(0.5F).calm(0.35F).ramp(SOKO).glow(0.55F).bloom(0.75F).lit(0).edge(0.02F, 0.22F).edgeSoft(0.30F).soft(0);
            haze = FxStyle.tile("smoke", "noise").uvA(2.6F, 0.8F).scrollA(0.002F, -0.010F).uvB(3.8F, 1.2F).scrollB(-0.003F, -0.016F).warp(0.4F).calm(0.6F).ramp(SOKO).glow(0.35F).bloom(0.3F).lit(0).edge(0.06F, 0).edgeSoft(0.5F).soft(0.5F);
            seam = FxStyle.tile("crack", "noise").uvA(5, 0.8F).uvB(3, 1).ramp(SOKO).heat(1.4F).glow(0.8F).bloom(0.9F).lit(0).edge(0.02F, 0.3F).soft(0);
            black = FxStyle.tile("noise").uvA(4, 1).calm(0.8F).ramp(FxRamp.INK).glow(0).bloom(0).lit(1).edge(0.03F, 0.26F).edgeSoft(0.04F).soft(0);
            yawMain = (float) Math.toDegrees(Math.atan2(c.target.x - c.pos.x, c.target.z - c.pos.z));
        }

        private float h(int i, int k) {
            return RockMesh.hash(seed + i * 37 + k * 101);
        }

        void begin() {
            if (n < 3) return;
            OPEN.values().removeIf(r -> r.node == null || !r.node.alive());
            OPEN.put(seed, this);
            float limit = c.param(3, 66);
            boolean big = half > 1;
            node = c.draw((int) limit + 110, (d, t, age) -> {
                if (age > limit && shutAt > age) shut(); // 知らせが届かなくても、いつかは閉じる
                draw(d, age);
            });
            if (big) {
                slam();
                FxScreen.shake(0.42F, 10, c.pos, 20);
            }
            // 裂け目の先頭: 土が線に沿って低く噴き、縁から土くれが跳ねる
            for (int i = 0; i < n; i++) {
                int k = i;
                c.after(1 + (int) (i / SPEED), () -> burst(k, big));
            }
            c.after(9 + (int) (n / SPEED), () -> { for (int i = 0; i < n; i++) flat[i] = c.level.getBlockState(BlockPos.containing(path.get(i).subtract(0, 0.6, 0))).isSolidRender(c.level, BlockPos.containing(path.get(i).subtract(0, 0.6, 0))); });
            // 開いている間、縁が崩れ落ちつづける
            c.every((int) limit, a -> {
                if (a > shutAt || a < 6 || c.random.nextFloat() > (big ? 0.55F : 0.18F)) return;
                int i = 1 + c.random.nextInt(Math.max(1, n - 2));
                float s = c.random.nextBoolean() ? 1 : -1;
                Vec3 at = path.get(i).add(side[i].scale(s * half * Jiware.taper(i / (n - 1.0)))).add(0, 0.05, 0);
                c.emit("rock_pebble").ramp(dust).matte().at(at).sphere(0.25F).dir(side[i].scale(-s).add(0, 0.3, 0), 30).speed(0.03F, 0.08F).gravity(0.045F).life(12, 20).size(0.05F, 0.12F).playSpeed().randomStart().burst(4);
                c.emit("smoke_poof_small").ramp(dust).matte().soft(0.4F).at(at.subtract(0, 0.2, 0)).sphere(0.2F).dir(new Vec3(0, -1, 0), 30).speed(0.03F, 0.07F).drag(0.92F).life(12, 20).size(0.18F, 0.34F).rotation(-40, 40).burst(1);
            });
        }

        /** 掌を打った所。二本の掌の間から罅が走り出す */
        private void slam() {
            FxStyle wave = FxStyle.tile("smoke", "noise").uvA(7, 1).uvB(5, 1).scrollA(0, -0.02F).ramp(dust).matte().edge(0, 0.48F).edgeSoft(0.24F).soft(0.4F);
            var g = c.ground(4);
            c.draw(11, (d, t, age) -> {
                float k = 0.4F + 2.2F * CoreCurve.out(t);
                d.groundRing(wave.erode(0.1F + 0.9F * t * t), c.pos, k * 0.6F, k, 0.30F * (1 - t) + 0.05F, g);
            });
            c.decal(FxStyle.sprite("rock_crack_3").ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.85F).frame(11.9F), c.pos, 1.5F, yawMain, 130);
        }

        private void burst(int i, boolean big) {
            Vec3 p = path.get(i), f = new Vec3(side[i].z, 0, -side[i].x);
            for (int s = -1; s <= 1; s += 2) {
                Vec3 at = p.add(side[i].scale(s * half * 0.7)).add(0, 0.15, 0), out = side[i].scale(s * 0.7).add(0, 0.9, 0).add(f.scale(0.25)).normalize();
                if (big && (i + (s > 0 ? 1 : 0)) % 2 == 0) c.emit("smoke_billow").ramp(dust).matte().soft(0.6F).at(at).sphere(0.3F).dir(out, 16).speed(0.16F, 0.30F).drag(0.83F).life(14, 24).size(0.42F, 0.85F).sizeCurve(Curve.of(0, 0.4F, 0.35F, 1, 1, 1.25F)).erode(Curve.of(0, 0, 0.45F, 0.15F, 1, 1)).rotation(-40, 40).burst(1);
                if (big || i % 2 == 0) FxDebris.burst(c.level, RockMesh.soil(c, p.add(0, 0.2, 0)), at, out, 0.5F, big ? 0.34F : 0.22F, 1, big ? 0.22F : 0.14F, c.random);
            }
            c.emit("rock_pebble").ramp(dust).matte().at(p.add(0, 0.2, 0)).ring(half * 0.8F, 0.3F).upward(34).speed(0.16F, big ? 0.42F : 0.26F).gravity(0.045F).drag(0.98F).bounce(0.35F).life(18, 32).size(0.04F, 0.10F).playSpeed().randomStart().burst(big ? 5 : 2);
            if (big && i % 4 == 0) FxScreen.shake(0.26F, 5, p, 16);
        }

        void shut() {
            if (node == null || shutAt < Float.MAX_VALUE) return;
            shutAt = node.age;
            boolean big = half > 1;
            c.after(Jiware.SNAP, () -> bite(big));
        }

        /** 噛み合った瞬間 */
        private void bite(boolean big) {
            Vec3 mid = path.get(n / 2);
            // 合わせ目に沿って立つ土の幕。左右へ巻いて倒れる
            for (int s = -1; s <= 1; s += 2) {
                int sg = s;
                float tall = big ? 3.0F : 1.3F, z = c.rand(0, 6);
                FxStyle veil = FxStyle.tile("smoke", "noise").uvA(n * 0.22F, 0.8F).scrollA(0.002F * s, 0.03F).uvB(n * 0.33F, 1.2F).scrollB(-0.003F, 0.045F).warp(0.45F).calm(0.62F).ramp(dust).matte().edge(0.04F, 0).edgeSoft(0.30F).soft(0.8F);
                c.draw(big ? 26 : 16, (d, t, age) -> {
                    float up = CoreCurve.out(age / 7F), gone = CoreCurve.smooth((t - 0.22F) / 0.78F);
                    d.at(path.getFirst()).cloth(veil.erode(0.10F + 0.90F * gone), (n - 1) * 2, 7, (u, v, o) -> {
                        float q = u * (n - 1);
                        int i = Math.min((int) q, n - 2);
                        Vec3 p = path.get(i).lerp(path.get(i + 1), q - i).subtract(path.getFirst()), w = side[i].lerp(side[i + 1], q - i);
                        float lump = 0.62F + 0.30F * Mth.sin(q * 1.9F + z) + 0.24F * Mth.sin(q * 4.3F - z * 2 + v * 2), hh = tall * lump * up * (float) Jiware.taper(u), out = sg * (0.12F + v * v * tall * 0.55F * up + 0.9F * CoreCurve.out(t) * v) * (0.8F + 0.4F * lump);
                        float drop = v * v * hh * 0.5F * CoreCurve.smooth(t * 1.4F);
                        o.set((float) (p.x + w.x * out), (float) p.y - 0.05F + hh * v - drop, (float) (p.z + w.z * out));
                        o.heat = 0.55F + 0.38F * v * (0.6F + lump * 0.5F);
                        o.erode = 0.55F * CoreCurve.smooth((v - 0.5F) / 0.5F);
                    });
                });
            }
            for (int i = 0; i < n; i++) {
                Vec3 p = path.get(i).add(0, 0.3, 0);
                float k = (float) Jiware.taper(i / (n - 1.0));
                if (big && i % 2 == 0) for (int s = -1; s <= 1; s += 2) c.emit("smoke_billow").ramp(dust).matte().soft(0.8F).at(p).sphere(0.4F).dir(side[i].scale(s).add(0, 0.35, 0), 18).speed(0.14F, 0.34F).drag(0.85F).life(20, 38).size(0.5F * k, 1.15F * k).sizeCurve(Curve.of(0, 0.35F, 0.35F, 1, 1, 1.35F)).erode(Curve.of(0, 0, 0.4F, 0.18F, 1, 1)).rotation(-40, 40).burst(1);
                FxDebris.burst(c.level, RockMesh.soil(c, p), p, new Vec3(0, 1, 0), 0.75F, big ? 0.62F : 0.34F, big ? 2 : 1, big ? 0.26F : 0.15F, c.random);
                c.emit("rock_pebble").ramp(dust).matte().at(p).sphere(0.4F).upward(30).speed(0.25F, big ? 0.75F : 0.4F).gravity(0.045F).drag(0.98F).bounce(0.4F).life(20, 40).size(0.05F, 0.12F).playSpeed().randomStart().burst(big ? 4 : 2);
                if (big) c.emit(FxStyle.spark()).ramp(SOKO).heat(1.25F).glow(1).bloom(0.9F).at(p).sphere(0.3F).upward(38).speed(0.2F, 0.55F).gravity(0.03F).drag(0.95F).life(8, 18).size(0.02F, 0.05F).sizeCurve(Curve.SHRINK).streak(1.3F).burst(2);
            }
            c.draw(34, (d, t, age) -> strip(d, seam.erode(0.05F + 0.95F * CoreCurve.smooth(t)).heat(1.5F - 1.1F * t), 0.10F, (big ? 0.34F : 0.2F) * (1 - 0.4F * t), 1));
            if (!big) return;
            c.light(9, 0xFF8A3A, 1.6F, 6);
            c.draw(9, (d, t, age) -> d.warpRing(mid.add(0, 1, 0), 9, t, 0.18F, 1.1F * (1 - t)));
            FxScreen.shake(0.85F, 14, mid, 26);
            if (FxScreen.near(mid, 24) > 0.45F) FxScreen.impact(1, false);
            c.after(4, () -> FxScreen.shake(0.3F, 18, mid, 24));
        }

        /** 道筋に沿う平たい帯。y=地面からの高さ w=幅の半分 */
        private void strip(FxDraw d, FxStyle s, float y, float w, float k) {
            d.at(path.getFirst()).cloth(s, (n - 1) * 2, 2, (u, v, o) -> {
                float q = u * (n - 1);
                int i = Math.min((int) q, n - 2);
                Vec3 p = path.get(i).lerp(path.get(i + 1), q - i).subtract(path.getFirst()), e = side[i].lerp(side[i + 1], q - i);
                float out = (v - 0.5F) * 2 * w * (float) Jiware.taper(u) * k * (0.75F + 0.35F * Mth.sin(q * 2.7F + seed));
                o.set((float) (p.x + e.x * out), (float) p.y + y, (float) (p.z + e.z * out));
            });
        }

        // ------------------------------------------------------------ 裂け目そのもの

        /** i の所の、開きの割合。罅だけの時は小さな値、閉じれば 0 */
        private float gape(float i, float age) {
            float a = age - i / SPEED - 1;
            if (a <= -2) return 0;
            float k = a < 0 ? 0.07F * (a + 2) / 2 : a < 3.4F ? 0.07F + 1.05F * CoreCurve.out(a / 3.4F) : 1.12F - 0.12F * CoreCurve.smooth((a - 3.4F) / 4);
            if (age > shutAt) k *= Math.max(0, 1 - (float) Math.pow((age - shutAt) / (Jiware.SNAP + 0.4F), 2));
            else if (a > 30) k += 0.015F * Mth.sin(age * 5 + i) * CoreCurve.clamp((a - 30) / 10);
            return k;
        }

        private void draw(FxDraw d, float age) {
            float closed = age - shutAt - Jiware.SNAP;
            Vec3 o = path.getFirst();
            if (closed < 0) {
                walls(d, age, o);
                float beat = 0.86F + 0.14F * Mth.sin(age * 0.23F + seed) + 0.05F * Mth.sin(age * 0.71F);
                float in = CoreCurve.smooth((age - 3) / 8);
                d.at(o).cloth(floor.heat(1.30F * beat * in), (n - 1) * 2, 3, (u, v, q) -> {
                    float s = u * (n - 1);
                    int i = Math.min((int) s, n - 2);
                    Vec3 p = path.get(i).lerp(path.get(i + 1), s - i).subtract(o), e = side[i].lerp(side[i + 1], s - i);
                    float w = half * 0.80F * gape(s, age) * (float) Jiware.taper(u), x = (v - 0.5F) * 2;
                    q.set((float) (p.x + e.x * x * w), (float) p.y - depth * (float) Math.min(1, Math.min(u, 1 - u) * 6 + 0.35F) * 0.92F + 0.35F * x * x, (float) (p.z + e.z * x * w));
                    q.heat = 1.05F - 0.5F * Math.abs(x) + 0.25F * Mth.sin(s * 1.3F + age * 0.06F);
                });
                // 赤い照り返しが、裂け目の中ほどまで立つ
                d.at(o).cloth(haze.heat(0.95F * beat * in).alpha(0.80F), (n - 1) * 2, 4, (u, v, q) -> {
                    float s = u * (n - 1);
                    int i = Math.min((int) s, n - 2);
                    Vec3 p = path.get(i).lerp(path.get(i + 1), s - i).subtract(o), e = side[i].lerp(side[i + 1], s - i);
                    float w = 0.25F * half * Mth.sin(s * 1.7F + v * 2 + age * 0.05F) * gape(s, age);
                    q.set((float) (p.x + e.x * w), (float) p.y - depth * 0.9F + v * depth * 0.72F, (float) (p.z + e.z * w));
                    q.heat = 1.0F - 0.6F * v;
                    q.erode = 0.15F + 0.8F * v * v;
                });
                if (half > 1) for (int k = 0; k < 3; k++) {
                    int i = Math.min(n - 1, 2 + k * (n - 2) / 3);
                    if (gape(i, age) > 0.5F) d.light(path.get(i).subtract(0, depth * 0.55, 0), 7.5F, 0xF05A1C, 1.6F * beat);
                }
                boolean any = false;
                for (boolean f : flat) any |= f;
                if (any) {
                    strip(d, black, 0.05F, half * 0.9F, gape(n * 0.5F, age));
                    strip(d, seam.heat(0.9F * beat).erode(0.15F), 0.07F, half * 0.5F, gape(n * 0.5F, age));
                }
            }
            plates(d, age, closed);
        }

        /** 壁: 縁の草地 → 土 → 石。折れ面ごとに出入りがあり、深いほど闇に沈む */
        private void walls(FxDraw d, float age, Vec3 o) {
            float[] ys = {0.02F, 0.10F, -1.15F, -2.4F, -4.1F}, us = {1.25F, 0, -0.10F, -0.34F, -0.66F}, sh = {1F, 0.92F, 0.66F, 0.42F, 0.22F};
            for (int layer = 0; layer < 4; layer++) {
                float[] v = new float[(n - 1) * 2 * 24];
                int at = 0;
                for (int s = -1; s <= 1; s += 2) for (int i = 0; i < n - 1; i++) {
                    float[][] q = new float[4][];
                    for (int k = 0; k < 4; k++) {
                        int j = i + (k == 1 || k == 2 ? 1 : 0), l = layer + (k >= 2 ? 1 : 0);
                        float t = (float) Jiware.taper(j / (n - 1.0)), g = gape(j, age), w = half * t * g, rag = (h(j * 2 + (s > 0 ? 1 : 0), l) - 0.5F);
                        float u = l == 0 ? w + us[0] * t * Math.min(1, g * 1.4F) + rag * 0.5F * g : w * (1 + us[l]) + rag * (l == 1 ? 0.30F : 0.42F) * g * t;
                        float y = l == 0 ? ys[0] : ys[l] * (l == 1 ? g * (1 + 1.2F * h(j, 9)) : depth / 4F * Math.min(1, t + 0.1F));
                        Vec3 p = path.get(j).subtract(o);
                        q[k] = new float[] {(float) (p.x + side[j].x * s * Math.max(u, 0)), (float) p.y + y, (float) (p.z + side[j].z * s * Math.max(u, 0)), k == 0 || k == 3 ? 0 : 1, k < 2 ? 0 : 1, sh[l] * (0.86F + 0.28F * h(j + l * 5, 3))};
                    }
                    // 表が裂け目の内（縁では上）を向く順に並べる
                    for (int k = 0; k < 4; k++) System.arraycopy(q[s > 0 ? k : 3 - k], 0, v, at + k * 6, 6);
                    at += 24;
                }
                d.at(o).litFrom(path.get(n / 2).add(0, 1.2, 0)).mesh(layer == 0 ? turf : layer == 1 ? soil : rock, v);
            }
        }

        /** 縁で跳ね上がる土の板。閉じると噛み合って立ち、背鰭のように並ぶ */
        private void plates(FxDraw d, float age, float closed) {
            FxStyle[] skin = skins();
            int m = Math.max(3, Math.round(n * 0.78F));
            for (int k = 0; k < m * 2; k++) {
                int s = k % 2 == 0 ? 1 : -1;
                float t = (k / 2 + 0.5F + (h(k, 11) - 0.5F) * 0.5F) / m, q = t * (n - 1), tp = (float) Jiware.taper(t);
                int i = Math.min((int) q, n - 2);
                float g = gape(q, age), own = age - q / SPEED - 1;
                if (own <= 0) continue;
                Vec3 p = path.get(i).lerp(path.get(i + 1), q - i), w = side[i].lerp(side[i + 1], q - i).scale(s);
                float big = (half > 1 ? 0.80F : 0.46F) * (0.62F + 0.38F * tp) * (0.78F + 0.5F * h(k, 12)), rise = own < 3 ? 1.35F * CoreCurve.out(own / 3) : 1.35F - 0.35F * CoreCurve.smooth((own - 3) / 4);
                float tilt = (9 + 19 * h(k, 13)) * rise, up = 0, gone = 0, meet = 0;
                if (age > shutAt) {
                    float a = age - shutAt, z = CoreCurve.out(a / (Jiware.SNAP + 1.2F)), fall = CoreCurve.in((closed - 42 - 26 * h(k, 14)) / 16);
                    tilt = Mth.lerp(z, tilt, 58 + 24 * h(k, 15) - (closed > 0 ? 5 * CoreCurve.smooth(closed / 5) : 0)) + 22 * fall;
                    up = 0.30F * z + (closed > 0 && closed < 5 ? 0.35F * Mth.sin(closed / 5 * Mth.PI) : 0);
                    // 蝶番ごと内へ寄せ、左右の縁を合わせ目の真上で噛ませる
                    meet = z * big * 1.32F * (1 - Mth.cos(tilt * Mth.DEG_TO_RAD)) * (1 - fall);
                    gone = fall;
                    if (gone >= 1) continue;
                }
                double off = half * tp * g + 0.02 + 0.10 * h(k, 16) - meet;
                // 割れ目の側の辺が持ち上がる。蝶番は板の奥
                d.at(p.add(w.scale(off)).add(0, 0.02 + up - gone * 1.5, 0)).litFrom(p.add(w.scale(off + 0.4)).add(0, 1.3, 0)).face(w).rotY((h(k, 17) - 0.5F) * 26).scale(big, big * 1.15F, big)
                    .move(0, 0, 1.15).rotX(tilt).rotZ((h(k, 18) - 0.5F) * 16 * rise).move(0, 0, -1.15);
                Iwakumi.of("hen_" + (1 + k % 3)).draw(d, skin, 0, false);
            }
        }

        private FxStyle[] skin;

        private FxStyle[] skins() {
            return skin == null ? skin = Iwakumi.skins(c, c.pos) : skin;
        }
    }
}
