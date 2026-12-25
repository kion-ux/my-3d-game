package dev.kiso.ninkai.client.jutsu.suiton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.pack.suiton.Uzushio;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * 題: 海峡の渦潮。三つ巴の紋のように、三本の大波が互いの背を追って漏斗へ落ちていく。
 * 流れ: 掌から水脈が走る(0-6) → 大地がねじれて渦が開く(9) → 三つ巴の波が回り、土くれも敵も回る(100) → 縁が縮み、底へ息を呑む(8) → 三つ編みの水柱になって噴き上がる(4) → 傘に開いて落ち、雨と水浸しが残る
 * 見せ場: 三人称は斜め上から、白い爪の波頭が三本そろって黒い芯へ巻き込む一枚。一人称は目の前の地面が落ち窪み、向こう岸の波頭が左右へ走る一枚。
 */
final class UzushioFx {
    private static final Vec3 UP = Mizu.UP;
    private static final int ARMS = 3;
    /** 腕の布のうち、波の前の壁に使う割合（12段の1段） */
    private static final float WALL = 1 / 12F;
    /** 深い海の色。底ほど黒い */
    private static final FxRamp FUKAMI = FxRamp.stops(0F, 0x030817, 0.14F, 0x071A3E, 0.32F, 0x123F7E, 0.50F, 0x2A78AE, 0.68F, 0x72BCD0, 0.84F, 0xDDF0EA, 1F, 0xFFFDF4);

    private UzushioFx() {}

    static void register() {
        FxRegistry.register("suiton/uzushio/vein", UzushioFx::vein);
        FxRegistry.registerEntity("suiton/uzushio/whirl", (JutsuZone e) -> new Whirl(e));
        FxRegistry.register("suiton/uzushio/erupt", UzushioFx::erupt);
    }

    // ------------------------------------------------------------ 水脈

    /** 掌の下から三筋の水が地を割って走り、よじれながら狙いへ集まる */
    private static void vein(FxContext c) {
        int run = Math.max(2, (int) c.param(0, 4));
        Vec3 from = c.pos, to = c.target, d0 = to.subtract(from);
        float len = (float) d0.horizontalDistance();
        Vec3 way = len < 0.1F ? c.dir : new Vec3(d0.x / len, 0, d0.z / len), side = new Vec3(-way.z, 0, way.x);
        FxGround g = FxGround.around(c.level, from.add(d0.scale(0.5)), len * 0.5F + 2);
        Mizu.crown(c, from, UP, 0.72F, 3, false);
        FxStyle water = Mizu.lines(len * 0.16F, 0.5F, -0.10F, 0).edge(0.02F, 0.18F), lip = Mizu.claws(Math.max(2, len * 0.42F), -0.03F);
        c.draw(run + 16, (d, t, age) -> {
            float head = CoreCurve.clamp((age + 0.6F) / run), er = CoreCurve.smooth((age - run - 1) / 13F);
            for (int k = 0; k < ARMS; k++) {
                float ph = k * Mth.TWO_PI / ARMS;
                FxDraw.Cloth path = (u, v, o) -> {
                    float s = u * head, w = 1.15F * Mth.sin(Mth.PI * CoreCurve.clamp(s * 0.92F + 0.05F)), off = w * Mth.sin(s * len * 0.62F + ph) + (v - 0.5F) * (0.30F + 0.34F * s);
                    double x = way.x * len * s + side.x * off, z = way.z * len * s + side.z * off;
                    float swell = (0.16F + 0.30F * (float) Math.exp(-Math.pow((s - head) * len / 2.2F, 2))) * (1 - 0.8F * er);
                    o.set((float) x, (float) (g.height(from.x + x, from.z + z) - from.y) + 0.05F + swell * Mth.sin(Mth.PI * v), (float) z);
                    o.heat = 0.8F + 0.4F * v;
                    // 先端は鋭く、通り過ぎた所から千切れていく
                    o.erode = CoreCurve.clamp(er * 1.15F + 0.25F * (1 - s) * er);
                };
                d.at(from).cloth(water, 40, 4, path);
                d.at(from).cloth(lip, 40, 3, (u, v, o) -> {
                    path.at(u, 0.9F, o);
                    o.x += (float) side.x * 0.34F * v;
                    o.z += (float) side.z * 0.34F * v;
                    o.y += 0.30F * v - 0.26F * v * v;
                    o.heat = 1;
                });
            }
        });
        for (int i = 0; i < run; i++) {
            Vec3 p = from.add(d0.scale((i + 0.7) / run));
            Vec3 q = new Vec3(p.x, g.height(p.x, p.z) + 0.1, p.z);
            c.after(i, () -> {
                Mizu.drops(c, 0.05F).at(q).sphere(0.7F).dir(way.add(0, 1.3, 0), 30).speed(0.12F, 0.30F).burst(14);
                c.debris(q, UP, 0.6F, 0.24F, 4, 0.12F);
                Mizu.wet(c, q, UP, 1.0F, 130);
            });
        }
        FxScreen.shake(0.22F, run + 3, from, 12);
    }

    // ------------------------------------------------------------ 渦

    private static final class Whirl extends BodyFx<JutsuZone> {
        private static final float R = Uzushio.RADIUS;
        private final Vec3 at;
        private final FxStyle deep = Mizu.lines(2.0F, 0.9F, 0.012F, 0.004F).ramp(FUKAMI).alpha(0.97F).calm(0.38F).lit(0.35F).soft(0.10F);
        private final FxStyle foam = Mizu.lines(3.1F, 2.0F, 0.021F, -0.006F).lit(0.3F).soft(0.06F);
        private final FxStyle crest = Mizu.claws(8, 0.012F), crest2 = Mizu.claws(6, 0.020F).heat(0.86F), rim = Mizu.claws(15, 0.010F).lit(0.35F);
        private final FxStyle damp = FxStyle.glow().ramp(Mizu.NURE).glow(0).bloom(0).lit(1);
        private final FxStyle hole = FxStyle.tile("nami", "noise").uvA(3, 1.2F).scrollA(0.05F, 0.02F).uvB(2, 1).scrollB(0.06F, 0.03F).warp(0.1F).ramp(FUKAMI).glow(0).bloom(0).lit(0.2F).edgeSoft(0.05F);
        private final FxStyle clod;
        /** 掘れる前の地面（縁はここに載る）と、いまの地面 */
        private final FxGround bank;
        private FxGround ground;
        /** 波の高さ。術者の目からは低くして、呑まれていく相手を隠さない */
        private float tall = 1.15F;
        private float a, open, gulp, er, turn;
        private int gulpAt = -1;

        Whirl(JutsuZone e) {
            super(e);
            at = e.position();
            bank = ground = FxGround.around(c.level, at, R + 2);
            clod = FxStyle.block(Blocks.DIRT.defaultBlockState(), e.blockPosition()).lit(1).glow(0).bloom(0);
            LoopSound.follow(e, "suiton.uzushio.loop", 1.7F, () -> !e.ending()).fade(6, 5).pitch(() -> gulpAt < 0 ? 1 : 1.25);
        }

        @Override
        protected void update() {
            if (age < 24 || age % 20 == 0) ground = FxGround.around(c.level, at, R + 2);
            if (gulpAt < 0 && e.fxParam() > 0) {
                gulpAt = age;
                FxScreen.shake(0.35F, 9, at, 20);
                // 息を呑む: 周りの水が一斉に芯へ走る
                Mizu.drops(c, 0.06F).at(at.add(0, 0.9, 0)).ring(R * 0.95F, 0.6F).inward().speed(0.45F, 0.75F).lift(0.05F).gravity(0.02F).life(8, 13).streak(1.1F).burst(46);
            }
            if (e.ending()) return;
            if (age == 0) {
                FxScreen.shake(0.5F, 12, at, 22);
                c.draw(12, (d, t, age) -> d.warpRing(at.add(0, 0.8, 0), 9, t, 0.18F, 0.9F * (1 - t)));
                c.debris(at.add(0, 0.6, 0), UP, 1.0F, 0.42F, 22, 0.22F);
                Mizu.drops(c, 0.08F).at(at.add(0, 0.4, 0)).ring(2.0F, 1.2F).tangent().speed(0.25F, 0.5F).lift(0.26F).burst(50);
                c.emit("smoke_poof").ramp(c.dustRamp(at)).matte().soft(0.5F).alpha(0.7F, Curve.PUFF).at(at.add(0, 0.2, 0)).ring(6.2F, 0.8F).outward().speed(0.10F, 0.22F).drag(0.86F).life(10, 17).size(0.4F, 0.9F).rotation(-60, 60).burst(9);
            }
            float g = gulpAt < 0 ? 0 : 1;
            // 波頭から飛ぶしぶきが、渦と同じ向きへ流れる
            for (int k = 0; k < ARMS; k++) {
                float an = angle(age, k) + c.rand(0, 1.6F), q = c.rand(0.45F, 0.86F);
                Vec3 p = point(an, q).add(0, 0.55, 0), run = new Vec3(-Mth.cos(an), 0.45, Mth.sin(an));
                Mizu.drops(c, 0.055F).at(p).sphere(0.35F).dir(run, 24).speed(0.16F, 0.34F).burst(3);
                if (age % 3 == k) Mizu.beads(c, 0.06F).at(p).sphere(0.4F).dir(run, 30).speed(0.14F, 0.26F).burst(2);
            }
            // 芯から立つ水煙と、縁を回る飛沫
            if (age % 4 == 0) Mizu.haze(c, 1.15F).at(at.add(0, -0.3, 0)).ring(0.9F, 0.5F).upward(20).speed(0.05F, 0.11F).orbit(UP, 6).burst(1);
            if (age % 2 == 0) Mizu.drops(c, 0.045F).at(at.add(0, 0.25, 0)).ring(R * 0.97F, 0.3F).orbit(UP, 3.4F).speed(0.02F, 0.08F).lift(0.14F).life(12, 20).burst(4);
            // 呑まれて回る草と小石
            if (g == 0 && age % 3 == 0) c.emit("rock_pebble").ramp(c.dustRamp(at)).matte().at(at.add(0, 0.7, 0)).ring(R * 0.80F, 0.8F).orbit(UP, 5.4F).attract(() -> at.add(0, -1.8, 0), 0.007F, 0.7F).life(36, 56).size(0.07F, 0.15F).playSpeed().randomStart().burst(1);
            if (age % 8 == 0) FxScreen.shake(0.12F, 9, at, 15);
        }

        /** 波頭 k の外の端の向き */
        private static float angle(float a, int k) {
            return -a * 0.105F - 0.010F * a * Math.min(1, a / 20F) + k * Mth.TWO_PI / ARMS;
        }

        private Vec3 point(float an, float q) {
            return at.add(Mth.sin(an) * q * R, Uzushio.surface(q, 1, 0), Mth.cos(an) * q * R);
        }

        /** 腕の上の一点。u=縁→芯、v=波頭(0)→次の波頭の足元(1) */
        private void arm(FxDraw.Node o, int k, float u, float v, float lift) {
            float q = (float) Math.pow(1 - u, 1.25) * 0.985F + 0.015F, an = turn + k * Mth.TWO_PI / ARMS + u * 4.0F + Math.max(0, (v - WALL) / (1 - WALL)) * Mth.TWO_PI / ARMS;
            float wide = R * open * (1 - 0.20F * gulp), r = q * wide, x = Mth.sin(an) * r, z = Mth.cos(an) * r;
            // 最初の一段は波の前の壁。次の波の足元から波頭まで立ち上がり、下が透けない
            boolean front = v <= 0;
            v = Math.max(0, (v - WALL) / (1 - WALL));
            // 波頭は切り立ち、背はなだらかに次の波の足元へ下る
            float body = Mth.sin(Mth.PI * (float) Math.pow(Mth.clamp((q - 0.05F) / 0.95F, 0, 1), 0.72)), back = (float) Math.pow(1 - v, 2.2), h = tall * body * (front ? -0.10F : back) + 0.07F * Mth.sin(u * 19 + v * 7 - a * 0.4F) * body;
            float y = Uzushio.surface(q, open, gulp) + h * open * (1 - 0.6F * er) - 1.4F * er * (1 - q);
            float g = (float) (ground.height(at.x + x, at.z + z) - at.y);
            if (q > 0.80F) y = Mth.lerp((q - 0.80F) / 0.20F, y, (float) (bank.height(at.x + x, at.z + z) - at.y) + 0.10F + h * 0.4F);
            o.set(x, Math.max(y, g + 0.07F) + lift, z);
            // 芯ほど暗く、波頭ほど明るい
            o.heat = (0.42F + 0.62F * CoreCurve.smooth(q * 1.25F)) * (front ? 0.55F : 0.66F + 0.74F * back);
        }

        @Override
        public void render(FxDraw d, float partial) {
            a = age + partial;
            tall = FxAnchor.firstPerson(e.getOwner()) ? 0.62F : 1.15F;
            er = e.fade(partial);
            open = CoreCurve.back((a + 1) / Uzushio.OPEN);
            gulp = gulpAt < 0 ? 0 : CoreCurve.in((a - gulpAt) / Uzushio.GULP);
            turn = angle(a, 0) - 2.2F * (1 - CoreCurve.out(a / 14F)) - 1.5F * gulp;
            float gone = CoreCurve.smooth(er * 1.25F), pop = Math.min(1, a / 5F);
            d.decal(damp.alpha(0.62F * pop * (1 - 0.6F * er)), at, R * 1.35F * Math.min(1, open), 0, 3.2F);
            // 裾: 地面へ寄せては返す泡の爪。外へ向いて回る
            float wide = R * open * (1 - 0.20F * gulp);
            for (int k = 1; k >= 0; k--) d.groundRing(rim.erode(CoreCurve.clamp(0.10F + 0.22F * k + 0.90F * gone)), at, wide * (0.955F + 0.03F * k), wide * (1.09F + 0.10F * k + 0.03F * Mth.sin(a * 0.22F + k * 2)), 0.10F + 0.10F * (1 - k), bank);
            for (int k = 0; k < ARMS; k++) {
                int n = k;
                d.at(at).cloth(deep.erode(gone), 44, 12, (u, v, o) -> arm(o, n, u, v, 0));
                // 泡の筋。波頭の近くは密、背では千切れる
                d.at(at).cloth(foam.erode(0), 44, 12, (u, v, o) -> {
                    arm(o, n, u, v, 0.03F);
                    o.erode = Mth.lerp(gone, Mth.clamp(0.46F + 0.40F * CoreCurve.smooth(v * 1.6F) - 0.18F * CoreCurve.smooth((u - 0.55F) * 3), 0, 0.93F), 1);
                    o.heat = 1.12F;
                });
            }
            // 波頭の爪: 立つ爪と、前の波へかぶさる爪
            for (int k = 0; k < ARMS; k++) {
                for (int i = 1; i >= 0; i--) {
                    int n = k;
                    boolean hang = i == 0;
                    d.at(at).cloth((hang ? crest : crest2).erode(gone), 46, 5, (u, v, o) -> {
                        arm(o, n, u * 0.90F, WALL, 0);
                        float r = Mth.sqrt(o.x * o.x + o.z * o.z) + 1e-3F, q = r / (R * open), w = (hang ? 1.35F : 1.10F) * tall / 1.15F * open * Mth.sin(Mth.PI * Mth.clamp(q * 0.88F + 0.06F, 0, 1)) * (0.86F + 0.14F * Mth.sin(u * 31 - a * 0.35F + (hang ? 0 : 2)));
                        // 前 = 回る向き（角度の減る側）と、少し内側
                        float fx = -o.z / r - 0.35F * o.x / r, fz = o.x / r - 0.35F * o.z / r;
                        float out = hang ? w * (0.95F * v - 0.10F * v * v) : w * (0.05F + 0.75F * v * v), up = hang ? w * (0.50F * v - 1.15F * v * v) + 0.05F : w * (0.95F * v - 0.42F * v * v) - 0.04F;
                        o.x += fx * out;
                        o.z += fz * out;
                        o.y += up;
                        o.heat = 1;
                    });
                }
            }
            // 底の抜けた芯
            float core = 0.10F * R * open * (1 - 0.35F * gulp);
            d.at(at).rotY(-a * 16).lathe(hole.erode(gone), 28, 5, (u, v, o) -> o.set(core * (1.45F - 1.1F * v) * (1 + 0.10F * Mth.sin(u * 3 * Mth.TWO_PI)), Uzushio.surface(0.10F, open, gulp) + 0.12F - 1.1F * v, 1, 0.42F - 0.38F * v));
            if (open > 0.3F && er < 0.5F) d.at(at.add(0, 0.35, 0)).orbitShards(clod, 7, R * 0.62F * open * (1 - 0.5F * gulp), 0.19F, -6.5F - 8 * gulp, 0.35F, e.seed());
            d.warpHeat(at.add(0, 0.6, 0), R * 0.7F, 0.18F * (1 - er));
        }
    }

    // ------------------------------------------------------------ 噴潮

    private static final float TALL = 13F;

    /** 三つ編みにねじれた水柱が渦の芯から突き上がり、傘に開いて落ちる */
    private static void erupt(FxContext c) {
        Vec3 at = c.pos;
        FxGround g = FxGround.around(c.level, at, 11);
        float yaw = c.rand(0, 6.28F);
        FxStyle rope = Mizu.lines(2.6F, 0.9F, -0.075F, 0).ramp(FUKAMI).alpha(0.97F).lit(0.35F), vein = Mizu.lines(3.4F, 1.5F, -0.11F, 0.01F).lit(0.3F), edge = Mizu.claws(7, -0.045F), top = Mizu.claws(9, 0.008F), top2 = Mizu.claws(7, -0.012F).heat(0.86F), wave = Mizu.claws(16, 0.006F).lit(0.35F), back = Mizu.lines(0.8F, 9, -0.05F, 0).lit(0.4F).edgeSoft(0);
        c.draw(34, (d, t, age) -> {
            float up = CoreCurve.back((age + 0.8F) / 5.5F), fall = CoreCurve.in((age - 13) / 15F), h = TALL * up * (1 - 0.92F * fall), er = CoreCurve.smooth((age - 17) / 15F), spin = yaw - age * 0.34F, bulge = 1 + 0.7F * fall;
            for (int k = 0; k < ARMS; k++) {
                float a0 = spin + k * Mth.TWO_PI / ARMS;
                // u=高さ v=編み目をまたぐ向き。真ん中が膨らみ、合わせ目が沈む
                FxDraw.Cloth strand = (u, v, o) -> {
                    float s = v * 2 - 1, y = u * h, w = girth(u) * bulge * (1 + 0.05F * Mth.sin(u * 21 - age * 0.9F)), an = a0 - u * 5.2F + s * 1.30F, r = w * (0.70F + 0.42F * (1 - s * s));
                    o.set(Mth.sin(an) * r, y - 1.2F, Mth.cos(an) * r);
                    o.heat = (0.62F + 0.62F * u) * (0.62F + 0.55F * (1 - s * s));
                };
                d.at(at).cloth(rope.erode(er), 30, 8, strand);
                d.at(at).cloth(vein, 30, 8, (u, v, o) -> {
                    strand.at(u, v, o);
                    o.x *= 1.02F;
                    o.z *= 1.02F;
                    o.heat = 1.15F;
                    o.erode = Mth.lerp(er, 0.66F - 0.34F * u, 1);
                });
                // 編み目の縁から外へ千切れる泡の爪
                d.at(at).cloth(edge.erode(er), 34, 4, (u, v, o) -> {
                    float w = girth(u) * bulge, an = a0 - u * 5.2F - 0.95F - 0.55F * v, r = w * (0.98F + 0.60F * v), y = u * h;
                    o.set(Mth.sin(an) * r, y - 1.2F + w * (0.55F * v - 0.45F * v * v), Mth.cos(an) * r);
                });
            }
            // 頂の傘。伸び切ってから外へ折れ、爪を垂らして落ちる
            float bloom = CoreCurve.out((age - 2) / 9F), droop = CoreCurve.in((age - 7) / 16F);
            for (int k = 2; k >= 0; k--) {
                float q = 1 - 0.24F * k, spread = (1.6F + 3.6F * bloom + 1.4F * fall) * q, rise = (1.9F * up + 0.5F * k) * (1 - droop), wob = k * 2.1F;
                d.at(at.add(0, h - 1.6, 0)).lathe((k == 1 ? top2 : top).erode(CoreCurve.clamp(0.03F + 0.97F * er)), 44, 8, (u, v, o) -> {
                    float lump = 1 + 0.13F * Mth.sin(u * 4 * Mth.TWO_PI + wob) + 0.07F * Mth.sin(u * 9 * Mth.TWO_PI - wob);
                    o.set(girth(1) * 0.9F * q + spread * v * lump, rise * (1.5F * v - 0.9F * v * v) * lump - droop * 5.0F * v * v, 1, 1);
                    o.du = 0.10F * v;
                });
            }
            // 足元を走る輪の波
            float run = 2.5F + 7.0F * CoreCurve.out((age - 0.5F) / 16F), low = 1 - CoreCurve.out(age / 20F), e2 = CoreCurve.smooth((age - 6) / 12F);
            if (age < 19) {
                // 筋は裾から波頭へ、回る向きに傾いて駆け上がる
                d.at(at).cloth(back.erode(e2), 6, 56, (u, v, o) -> {
                    float r = run - 2.0F * (1 - u), an = v * Mth.TWO_PI - 0.22F * u;
                    o.set(Mth.sin(an) * r, gy(g, at, an, r) + 1.35F * low * u * u + 0.05F, Mth.cos(an) * r);
                    o.heat = 0.62F + 0.6F * u;
                });
                d.at(at).lathe(wave.erode(e2), 48, 5, (u, v, o) -> {
                    float r = run + 1.1F * v * (0.4F + low), an = u * Mth.TWO_PI;
                    o.set(r, gy(g, at, an, r) + low * (1.35F + 0.75F * v - 1.75F * v * v) + 0.05F, 1, 1);
                });
            }
        });
        Mizu.crown(c, at, UP, 3.4F, 9, false);
        // 吹き上がる飛沫 → 傘から落ちる雨
        Mizu.drops(c, 0.11F).at(at).sphere(1.4F).dir(UP, 13).speed(0.75F, 1.35F).life(26, 44).burst(60);
        Mizu.beads(c, 0.13F).at(at).sphere(1.2F).dir(UP, 20).speed(0.6F, 1.05F).life(26, 44).burst(26);
        c.debris(at.add(0, 0.5, 0), UP, 0.45F, 0.85F, 20, 0.24F);
        Mizu.haze(c, 2.0F).at(at.add(0, 0.8, 0)).ring(2.2F, 0.6F).outward().speed(0.10F, 0.26F).lift(0.05F).burst(8);
        c.after(9, () -> Mizu.haze(c, 1.8F).at(at.add(0, TALL * 0.8, 0)).ring(2.4F, 0.9F).outward().speed(0.05F, 0.14F).burst(6));
        c.after(12, () -> Mizu.drops(c, 0.07F).at(at.add(0, TALL * 0.8, 0)).ring(3.0F, 2.6F).outward().speed(0.02F, 0.12F).life(40, 60).streak(0.9F).rate(4, 30));
        for (int i = 0; i < 12; i++) {
            float an = c.rand(0, 6.28F), r = c.rand(1.5F, 6.8F);
            Vec3 p = new Vec3(at.x + Mth.sin(an) * r, 0, at.z + Mth.cos(an) * r);
            Mizu.ripple(c, new Vec3(p.x, g.height(p.x, p.z) + 0.06, p.z), c.rand(0.6F, 1.3F), 24 + i * 3, 18);
        }
        // 落ちてきた水がもう一度跳ねる
        c.after(23, () -> {
            Mizu.crown(c, at, UP, 2.6F, 8, false);
            FxScreen.shake(0.3F, 8, at, 20);
        });
        c.draw(9, (d, t, age) -> d.warpRing(at.add(0, 2, 0), 11, t, 0.2F, 1.5F * (1 - t)));
        FxScreen.shake(0.75F, 14, at, 26);
        if (FxScreen.near(at, 16) > 0.35F) FxScreen.speedLines(0.35F, 6, 0xDDF0F6);
    }

    private static float gy(FxGround g, Vec3 at, float an, float r) {
        return (float) Mth.clamp(g.height(at.x + Mth.sin(an) * r, at.z + Mth.cos(an) * r) - at.y, -3, 3);
    }

    /** 柱の太さ。根元が広く、腰が締まり、頂でまた開く */
    private static float girth(float u) {
        return 1.25F + 1.35F * (float) Math.pow(1 - u, 3) + 0.75F * (float) Math.pow(u, 4);
    }
}
