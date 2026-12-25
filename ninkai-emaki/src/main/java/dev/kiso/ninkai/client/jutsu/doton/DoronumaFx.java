package dev.kiso.ninkai.client.jutsu.doton;

import dev.kiso.ninkai.client.combat.melee.Bosom;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.pack.doton.Doronuma;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 土遁・泥沼の見た目。
 * 題: 三つ巴の泥の渦と、その底で口を開けて待つ大鯰。
 * 流れ: 掌の下から濡れた泥の筋が標的へ走る(2〜7) → 地面が抜け落ち、一段低い所で泥が三つ巴に巻く(10) → 縁の芝がめくれ、崩れては滑り込む。敵は膝・腰・胸と沈み、もがく腕だけが残る。その後ろに大鯰がぬっと頭をもたげ、8秒間呑み続ける → 大口で跳ね、泥の王冠と一緒に吐き出す。
 * 火が触れると、外から内へ一息に素焼きへ変わり、渦も鯰も固まって、最後に砕け散る。
 * 見せ場: 胸まで沈んで腕を伸ばす敵の後ろで、鯰が大口を開けて伸び上がる1枚。
 */
final class DoronumaFx {
    /** 濡れた泥。暗い溝 → 茶 → 濡れた照り */
    private static final FxRamp MUD = FxRamp.stops(0F, 0x140D08, 0.22F, 0x2C1D12, 0.44F, 0x4E3623, 0.64F, 0x775538, 0.82F, 0xA98660, 0.93F, 0xDCC6A2, 1F, 0xFFF6E4);
    /** 素焼き */
    private static final FxRamp CLAY = FxRamp.stops(0F, 0x3A2118, 0.25F, 0x6E4130, 0.5F, 0x9A6048, 0.75F, 0xBE866A, 1F, 0xE6C4A8);
    private static final FxRamp HEAT = FxRamp.stops(0F, 0x2A0602, 0.3F, 0xA32408, 0.55F, 0xFF6A1C, 0.8F, 0xFFC060, 1F, 0xFFF6D8);
    private static final Vec3 UP = new Vec3(0, 1, 0);

    /** 焼き固まった鯰の場所と向き。沼の芯 → (x, z, 向き) */
    private static final java.util.Map<Vec3, Vec3> BAKED = new java.util.HashMap<>();

    private DoronumaFx() {}

    static void register() {
        FxRegistry.register("doton/doronuma/call", DoronumaFx::call);
        FxRegistry.registerEntity("doton/doronuma/mire", (JutsuZone e) -> new Mire(e));
        FxRegistry.register("doton/doronuma/spit", DoronumaFx::spit);
        FxRegistry.register("doton/doronuma/bake", DoronumaFx::bake);
        FxRegistry.register("doton/doronuma/clay", DoronumaFx::clay);
        FxRegistry.register("doton/doronuma/shatter", DoronumaFx::shatter);
    }

    private static FxStyle mud() {
        return FxStyle.tile("smoke", "noise").ramp(MUD).calm(0.70F).matte().glow(0).bloom(0).lit(1).soft(0);
    }

    /** 泥のしぶき。重く丸い滴 */
    private static void splat(FxContext c, Vec3 at, float power, int n) {
        c.emit("lava_blob").ramp(MUD).heat(0.85F).matte().at(at).sphere(0.18F).upward(34).speed(0.10F * power, 0.30F * power).gravity(0.045F).drag(0.98F).life(12, 26).size(0.05F, 0.13F).sizeCurve(Curve.of(0, 1, 0.7F, 0.9F, 1, 0.3F)).dieOnHit().burst(n);
    }

    // ------------------------------------------------------------ 泥が走る

    private static void call(FxContext c) {
        if (c.entity() instanceof LivingEntity who) Bosom.keep(who, Doronuma.LIFE + 20); // 沼を見せる間、書を手に戻さない
        Vec3 way = c.target.subtract(c.pos), f = way.normalize(), side = new Vec3(-f.z, 0, f.x);
        int run = (int) c.param(0, 4), n = Math.max(4, (int) (way.length() / 0.75));
        // 掌の下から標的へ、泥がのたくりながら走る。ひと続きの濡れた帯
        FxGround g = FxGround.around(c.level, c.pos.add(way.scale(0.5)), (float) way.length() * 0.5F + 2);
        FxStyle wet = mud().uvA(Math.max(2, n * 0.5F), 1).uvB(Math.max(2, n * 0.35F), 1).scrollA(-0.04F, 0).edge(0.02F, 0.30F).edgeSoft(0.04F);
        float seed = c.raw.seed() % 97;
        c.draw(64, (d, t, age) -> {
            float head = Mth.clamp((age + 0.7F) / Math.max(1, run), 0.02F, 1), gone = CoreCurve.smooth((t - 0.5F) / 0.5F);
            d.at(c.pos).litFrom(c.pos.add(0, 1, 0)).cloth(wet.erode(gone), n * 3, 6, (u, v, o) -> {
                float k = u * head, w = (0.52F - 0.20F * k + 0.16F * Mth.sin(k * 23 + seed)) * Math.min(1, (1 - u) * 5 + 0.15F), s = (v - 0.5F) * 2, sway = 0.45F * Mth.sin(k * 11 + seed) * (1 - k * 0.5F) * Math.min(1, k * 6);
                double x = way.x * k + side.x * (sway + s * w), z = way.z * k + side.z * (sway + s * w);
                float front = age < run + 2 ? 0.30F * (float) Math.exp(-(1 - u) * (1 - u) * 90) : 0;
                o.set((float) x, (float) (g.height(c.pos.x + x, c.pos.z + z) - c.pos.y) + 0.03F + (0.10F + front) * (1 - s * s) * (1 - gone), (float) z);
                o.heat = 0.62F + 0.30F * (1 - s * s) + 0.14F * Mth.sin(k * 40 - age * 0.5F);
            });
        });
        for (int i = 0; i <= n; i++) {
            float k = i / (float) n;
            Vec3 p = c.pos.add(way.scale(k)).add(side.scale(0.45 * Mth.sin(k * 11 + seed) * (1 - k * 0.5)));
            Vec3 q = new Vec3(p.x, g.height(p.x, p.z), p.z);
            c.after(Math.round(0.5F + run * k), () -> {
                splat(c, q.add(0, 0.15, 0), 1.1F, 3);
                bubble(c, q, c.rand(0.12F, 0.24F), 8);
            });
        }
        c.emit("lava_splash").ramp(MUD).heat(0.8F).matte().at(c.pos.add(0, 0.25, 0)).speed(0, 0).life(8, 10).size(0.55F, 0.7F).burst(1);
        splat(c, c.pos.add(0, 0.15, 0), 1.0F, 9);
        FxScreen.shake(0.16F, 5, c.pos, 8);
    }

    /** ゆっくり膨れ、薄く張りつめて、弾ける泥の泡 */
    private static void bubble(FxContext c, Vec3 p, float r, int life) {
        FxStyle s = mud().uvA(2, 1).uvB(1, 1).heat(1.15F), shine = FxStyle.disc().ramp(MUD).heat(1.4F).glow(0.1F).bloom(0).lit(1).edgeSoft(0.5F).soft(0);
        int seed = c.random.nextInt(1000);
        c.draw(life + 7, (d, t, age) -> {
            if (age < life) {
                float q = age / life, k = CoreCurve.smooth(q) * (1 + 0.05F * Mth.sin(age * 1.3F)), tall = 0.55F + 0.55F * q; // 低く広く → 丸く高く
                d.at(p.x, p.y - r * 0.18, p.z).litFrom(p.add(0, 1, 0)).lathe(s, 14, 6, (u, v, o) -> o.set(r * k * Mth.cos(v * 1.5F) * (1.15F - 0.15F * q), r * tall * k * Mth.sin(v * 1.5F), 1, 0.34F + 0.42F * v + 0.18F * q));
                d.at(p.x, p.y - r * 0.18, p.z).push().rotY(seed).rotX(-48).move(0, 0, 0).rotX(0).move(0, r * tall * k * 0.93, 0).rotX(-90).quad(shine.alpha(0.8F), r * 0.26F * k, r * 0.15F * k).pop();
            } else { // 弾けて、縁が花弁のように裂けて落ちる
                float k = (age - life) / 7F, h = r * 1.1F * (1 - k * k);
                d.at(p).litFrom(p.add(0, 1, 0)).lathe(s.erode(0.5F * k), 18, 3, (u, v, o) -> o.set(r * (0.85F + 0.7F * k) + r * 0.45F * v * k, h * v * (0.55F + 0.45F * Mth.sin(u * Mth.TWO_PI * 6 + seed)), 1, 0.5F + 0.35F * v));
            }
        });
        if (r > 0.2F) c.after(life, () -> splat(c, p.add(0, r * 0.6, 0), 0.9F, 5));
    }

    // ------------------------------------------------------------ 渦

    private static final class Mire extends BodyFx<JutsuZone> {
        private static final int GRID = 14, FLAPS = 22;
        private final Vec3 at = e.position();
        private final float[] floor = new float[(GRID + 1) * (GRID + 1)];
        private final FxStyle body = mud().solid(true).uvA(7, 1.6F).uvB(5, 1.1F).scrollB(0, 0.012F), glint = FxStyle.tile("water", "noise").uvA(6, 1.2F).uvB(9, 2F).ramp(FxRamp.stops(0F, 0x6E5036, 0.5F, 0x9A7A54, 1F, 0xC8AC84)).calm(0.5F).glow(0).bloom(0).lit(1).soft(0);
        private final FxStyle clay = FxStyle.tile("noise", "crack").uvA(6, 3).uvB(7, 2.4F).ramp(CLAY).solid(true).calm(0.45F).glow(0).bloom(0).lit(1).soft(0), split = FxStyle.tile("crack", "noise").uvA(7, 2.4F).uvB(4, 1).ramp(FxRamp.stops(0F, 0x160A06, 0.5F, 0x24100A, 1F, 0x3A1C12)).glow(0).bloom(0).lit(1).soft(0), seam = FxStyle.tile("crack", "noise").uvA(7, 2.4F).uvB(4, 1).ramp(HEAT).heat(1.2F).glow(0.8F).bloom(0.6F).soft(0);
        private final FxStyle skin = RockMesh.skin(Blocks.TUFF.defaultBlockState(), at).tint(0x9C8A66), belly = RockMesh.skin(Blocks.SMOOTH_SANDSTONE.defaultBlockState(), at).tint(0xE8CFA6), gum = RockMesh.skin(Blocks.PINK_TERRACOTTA.defaultBlockState(), at).tint(0xD08878),
            eye = RockMesh.skin(Blocks.YELLOW_TERRACOTTA.defaultBlockState(), at).tint(0xFFE2A0), baked = RockMesh.skin(Blocks.TERRACOTTA.defaultBlockState(), at), bakedPale = RockMesh.skin(Blocks.WHITE_TERRACOTTA.defaultBlockState(), at);
        private final FxStyle whisker = mud().uvA(1, 3).uvB(1, 2).heat(0.8F);
        private final FxPath path = new FxPath();
        /** 焼けた時刻。負ならまだ泥 */
        private float fired = -1;
        private float a, r, spin;
        private float yaw, yawO;
        /** はじめの地面の高さ（ならした物）。泥の面はこれより一段低い */
        private final float[] calm = new float[(GRID + 1) * (GRID + 1)];
        /** 掘れない地面（石畳・床）。泥は沈まず、面の上を薄く流れる */
        private boolean hard;
        /** 縁ごとの、穴の口までの遠さ */
        private final float[] brink = new float[FLAPS];
        private final FxStyle[] turf = new FxStyle[FLAPS];
        private FxStyle soil;
        /** 鯰の居場所（芯から見て、術者と反対の側）。砕ける時の絵も同じ場所を使う */
        private Vec3 lair = new Vec3(0, 0, 2.3);
        private Entity prey;

        Mire(JutsuZone e) {
            super(e);
            LoopSound.follow(e, "doton.doronuma.loop", 1.5F, () -> !e.ending() && fired < 0).fade(8, 12);
            measure();
            for (int j = 0; j <= GRID; j++) for (int i = 0; i <= GRID; i++) {
                float sum = 0, n = 0;
                for (int b = -1; b <= 1; b++) for (int k = -1; k <= 1; k++) {
                    float f = floor[Mth.clamp(j + b, 0, GRID) * (GRID + 1) + Mth.clamp(i + k, 0, GRID)];
                    if (f < -3) continue;
                    sum += f;
                    n++;
                }
                calm[j * (GRID + 1) + i] = n == 0 ? 0 : Mth.clamp(sum / n, -2, 2);
            }
            soil = RockMesh.skin(RockMesh.soil(c, at.add(0, 0.2, 0)), at);
            for (int k = 0; k < FLAPS; k++) {
                float an = k * Mth.TWO_PI / FLAPS;
                turf[k] = MoguriFx.turf(c, at.add(Mth.sin(an) * 5.0, 0.2, Mth.cos(an) * 5.0));
            }
            hard = firm();
            yaw = yawO = c.rand(0, 360);
            if (e.owner() != null) { // はじめは術者の方を向く
                Vec3 d = e.owner().position().subtract(at);
                yaw = yawO = (float) Math.toDegrees(Math.atan2(d.x, d.z)) + 14;
                double l = Math.max(0.1, d.horizontalDistance());
                lair = new Vec3(-d.x / l * 3.0 + d.z / l * 0.6, 0, -d.z / l * 3.0 - d.x / l * 0.6);
            }
        }

        /** 升目の角ごとに、まわり4マスの地面のうち高い方を取る。面が地面に潜らない */
        private void measure() {
            float[] col = new float[(GRID + 2) * (GRID + 2)];
            for (int j = 0; j < GRID + 2; j++) for (int i = 0; i < GRID + 2; i++) {
                double y = Targets.groundY(c.level, Mth.floor(at.x) + i - GRID / 2 - 1 + 0.5, at.y + 0.2, Mth.floor(at.z) + j - GRID / 2 - 1 + 0.5, 2, 4);
                col[j * (GRID + 2) + i] = Double.isNaN(y) ? -9 : (float) (y - at.y);
            }
            for (int j = 0; j <= GRID; j++) for (int i = 0; i <= GRID; i++) {
                int q = j * (GRID + 2) + i;
                floor[j * (GRID + 1) + i] = Math.max(Math.max(col[q], col[q + 1]), Math.max(col[q + GRID + 2], col[q + GRID + 3]));
            }
        }

        /** 掘れない地面か。穴が開く前に、足元の材質で見当を付ける */
        private boolean firm() {
            int n = 0;
            for (int i = 0; i < 12; i++) {
                double x = at.x + Mth.sin(i * 2.4F) * i * 0.33, z = at.z + Mth.cos(i * 2.4F) * i * 0.33;
                BlockState s = FxDebris.below(c.level, new Vec3(x, at.y + 0.2, z));
                if (s != null && s.getBlock().getExplosionResistance() > 1.5F) n++;
            }
            return n > 6;
        }

        /** 穴が掘れたか、口がどこにあるかを見る */
        private void survey() {
            int dug = 0, all = 0;
            for (int j = 3; j <= GRID - 3; j++) for (int i = 3; i <= GRID - 3; i++) {
                all++;
                if (floor[j * (GRID + 1) + i] < calm[j * (GRID + 1) + i] - 0.6F) dug++;
            }
            if (age >= 14) hard = dug < all * 0.3F;
            for (int k = 0; k < FLAPS; k++) {
                float an = k * Mth.TWO_PI / FLAPS, q = 2.2F;
                if (!hard) while (q < 5.6F && floor(Mth.sin(an) * q, Mth.cos(an) * q) < calm(Mth.sin(an) * q, Mth.cos(an) * q) - 0.5F) q += 0.1F;
                brink[k] = hard ? 4.8F : q;
            }
        }

        private float calm(float x, float z) {
            return grid(calm, x, z);
        }

        private float floor(float x, float z) {
            return grid(floor, x, z);
        }

        private float grid(float[] floor, float x, float z) {
            float u = Mth.clamp((float) (at.x + x - Mth.floor(at.x)) + GRID / 2F, 0, GRID - 0.001F), v = Mth.clamp((float) (at.z + z - Mth.floor(at.z)) + GRID / 2F, 0, GRID - 0.001F);
            int i = (int) u, j = (int) v, q = j * (GRID + 1) + i;
            u -= i;
            v -= j;
            return Mth.lerp(v, Mth.lerp(u, floor[q], floor[q + 1]), Mth.lerp(u, floor[q + GRID + 1], floor[q + GRID + 2]));
        }

        /** 渦の芯のくぼみ */
        private float bowl(float q) {
            return -0.34F * CoreCurve.smooth(a / 16F) * CoreCurve.smooth(1 - q / 3.4F);
        }

        /** 泥の面の高さ（渦の畝を除く）。終わる時は底へ引いていく */
        private float level(float x, float z) {
            float q = Mth.sqrt(x * x + z * z), sink = e.ending() && fired < 0 ? 1.1F * CoreCurve.in(e.fade(0)) : 0;
            return hard ? floor(x, z) + 0.05F : calm(x, z) - (float) Doronuma.LEVEL + bowl(q) - sink;
        }

        /** 三本の巴の畝。0..1 */
        private float phase(float an, float q) {
            return 3 * an + 6.2F * (float) Math.log(q + 0.55F) + spin;
        }

        @Override
        protected void update() {
            if (age % 3 == 0 || age < 16) measure();
            if (age <= 14 || age % 20 == 0) survey();
            if (fired < 0 && e.fxParam() > 0) {
                fired = Math.max(0, age - 1);
                BAKED.put(at, new Vec3(lair.x, yaw, lair.z));
            }
            yawO = yaw;
            if (e.ending() || fired >= 0) return;
            float rr = e.radius(1);
            // いちばん近い獲物へゆっくり顔を向ける
            if (age % 10 == 0) {
                prey = null;
                double best = 30;
                for (Entity t : c.level.getEntities((Entity) null, e.getBoundingBox().inflate(1), t -> t instanceof net.minecraft.world.entity.LivingEntity && t != e.owner() && t.isAlive())) {
                    double q = t.position().distanceToSqr(at);
                    if (q < best) {
                        best = q;
                        prey = t;
                    }
                }
            }
            if (prey != null && age > 16) yaw += Mth.clamp(Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(prey.getX() - at.x - lair.x, prey.getZ() - at.z - lair.z)) - yaw) * 0.06F, -2.6F, 2.6F);
            else yaw += 0.5F * Mth.sin(age * 0.05F);
            if (age < 10) {
                for (int i = 0; i < 4; i++) {
                    float an = c.rand(0, Mth.TWO_PI);
                    splat(c, at.add(Mth.sin(an) * rr * 0.92, 0.2, Mth.cos(an) * rr * 0.92), 0.9F, 2);
                }
                if (age % 3 == 0) c.emit("smoke_billow").ramp(MUD).heat(0.8F).matte().soft(0.6F).at(at.add(0, 0.25, 0)).ring(rr * 0.95F, 0.3F).outward().speed(0.04F, 0.12F).drag(0.86F).life(14, 24).size(0.3F, 0.65F).erode(Curve.of(0, 0, 0.4F, 0.15F, 1, 1)).rotation(-50, 50).burst(1);
                return;
            }
            // 縁の芝が崩れ落ちる。時々まとまって
            if (age % 6 == 0) {
                int k = c.random.nextInt(FLAPS);
                float an = k * Mth.TWO_PI / FLAPS, q = brink[k] - 0.35F, x = Mth.sin(an) * q, z = Mth.cos(an) * q;
                splat(c, at.add(x, level(x, z) + 0.15, z), 0.8F, 4);
                c.debris(at.add(x, level(x, z) + 0.4, z), new Vec3(-Mth.sin(an), 0.6, -Mth.cos(an)), 0.4F, 0.10F, 2, 0.12F);
            }
            if (age % 5 == 0) { // 泡
                float an = c.rand(0, Mth.TWO_PI), q = c.rand(1.3F, 3.9F);
                a = age;
                float x = Mth.sin(an) * q, z = Mth.cos(an) * q;
                boolean big = age % 15 == 0;
                bubble(c, at.add(x, level(x, z) + 0.10, z), big ? c.rand(0.42F, 0.66F) : c.rand(0.12F, 0.26F), big ? 20 : 11);
            }
            int g = gulp();
            if (g == 0) { // ばくりと閉じた
                Vec3 m = at.add(lair).add(0, level((float) lair.x, (float) lair.z) + 1.3, 0);
                splat(c, m, 1.5F, 14);
                c.emit("lava_splash").ramp(MUD).heat(0.85F).matte().at(m.add(0, 0.2, 0)).speed(0, 0).life(9, 11).size(1.0F, 1.2F).burst(1);
                FxScreen.shake(0.16F, 5, at, 11);
            }
        }

        /** 口を閉じる拍子。0 で閉じる */
        private int gulp() {
            return age < 30 ? -99 : (age - 44) % 38;
        }

        /** 口の開き（度） */
        private float jaw(float t) {
            if (t < 30) return 40 * CoreCurve.back((t - 13) / 7F);
            float k = Mth.positiveModulo(t - 44, 38);
            if (k > 26) return Mth.lerp(CoreCurve.smooth((k - 26) / 9F), 36, 72) * (k > 36 ? 1 - CoreCurve.in((k - 36) / 2F) : 1);
            return 36 * CoreCurve.smooth((k - 3) / 9F) + 3 * Mth.sin(t * 0.25F);
        }

        @Override
        public void render(FxDraw d, float partial) {
            float now = age + partial;
            a = fired >= 0 ? Math.min(now, fired + 1) : now;
            float since = fired >= 0 ? now - fired : -1, end = e.ending() ? e.fade(partial) : 0;
            r = (hard ? 4.9F : 6.7F) * (e.ending() ? 1 : Math.min(1, CoreCurve.out((now + 1) / 9F)));
            spin = a * 0.105F;
            if (fired >= 0 && e.ending()) return; // 砕けた
            float ero = fired < 0 ? CoreCurve.smooth((end - 0.15F) / 0.85F) : 0;
            float cook = since < 0 ? 0 : since; // 外から内へ焼けていく
            // 面: 極座標の布。u=角 v=芯→縁
            FxDraw.Cloth shape = (u, v, o) -> {
                float an = u * Mth.TWO_PI, q = 0.25F + (r - 0.25F) * (float) Math.pow(v, 0.85), edge = q / Math.max(0.3F, r), wob = 1 + 0.055F * Mth.sin(an * 3 + 1.3F) + 0.04F * Mth.sin(an * 7 - 0.6F);
                q *= Mth.lerp(edge, 1, wob);
                float x = Mth.sin(an) * q, z = Mth.cos(an) * q, ph = phase(an, q), crest = 0.5F + 0.5F * Mth.sin(ph), slope = Mth.cos(ph);
                float amp = (hard ? 0.12F : 0.21F) * Mth.sin(Mth.PI * Mth.clamp(edge * 1.04F, 0, 1)) * (0.6F + 0.4F * edge), lift = crest * crest * amp;
                float y = level(x, z) + lift * (1 - end);
                if (hard && v > 0.99F) y -= 0.10F;
                o.set(x, y, z);
                o.heat = 0.58F + 0.66F * (crest * crest - 0.36F) + 0.24F * slope + 0.10F * (edge - 0.5F);
                o.erode = hard ? Math.max(0, (edge - 0.90F) * 6) : 0;
            };
            d.at(at).litFrom(at.add(0, 1.2, 0));
            if (cook <= 0) {
                d.cloth(body.erode(ero), 60, 15, shape);
                // 濡れた照り: 畝の背だけに細く
                d.at(at.add(0, 0.012, 0)).litFrom(at.add(0, 1.2, 0)).cloth(glint, 60, 15, (u, v, o) -> {
                    shape.at(u, v, o);
                    float q = Mth.sqrt(o.x * o.x + o.z * o.z), ph = phase(u * Mth.TWO_PI, q), top = Mth.sin(ph + 0.55F);
                    o.erode = Mth.clamp(1.0F - 0.62F * CoreCurve.smooth((top - 0.72F) / 0.28F) * Mth.sin(Mth.PI * Mth.clamp(q / r, 0, 1)) + ero, 0, 1);
                    o.heat = 0.62F;
                });
            } else {
                float front = 1 - CoreCurve.smooth(cook / 7F); // 焼け際の位置（縁1→芯0）
                d.cloth(clay, 60, 15, shape);
                if (cook < 24) d.at(at.add(0, 0.015, 0)).litFrom(at.add(0, 1.2, 0)).cloth(seam, 60, 15, (u, v, o) -> {
                    shape.at(u, v, o);
                    float q = Mth.sqrt(o.x * o.x + o.z * o.z) / r, hot = Mth.clamp(1 - (q - front) * 1.4F, 0, 1) * (q > front ? 1 : 0) * (1 - CoreCurve.smooth(cook / 24F));
                    o.erode = Mth.clamp(1.02F - 0.80F * hot, 0, 1);
                    o.heat = 0.9F * hot + 0.2F;
                });
                if (cook > 6) d.at(at.add(0, 0.010, 0)).litFrom(at.add(0, 1.2, 0)).cloth(split.erode(1 - 0.31F * CoreCurve.smooth((cook - 6) / 16F)), 60, 15, (u, v, o) -> {
                    shape.at(u, v, o);
                    o.heat = 0.5F;
                });
                d.light(at.add(0, 0.8, 0), 7, 0xFF8438, 1.3F * (1 - CoreCurve.smooth(cook / 30F)));
            }
            brink(d, now, end);
            fish(d, partial, end, cook > 4);
        }

        /** 縁: めくれ上がった芝と、垂れて裂け、泥へ滑り込んでいく土の板 */
        private void brink(FxDraw d, float now, float end) {
            float in = CoreCurve.back((now - 5) / 5F) * (fired >= 0 ? 1 : 1 - CoreCurve.in((end - 0.3F) / 0.7F));
            if (in < 0.03F) return;
            for (int i = 0; i < FLAPS; i++) {
                float h = RockMesh.hash(e.seed() + i * 13), h2 = RockMesh.hash(e.seed() + i * 29 + 5), an = (i + 0.5F * (h - 0.5F)) * 360F / FLAPS, s = Mth.sin(an * Mth.DEG_TO_RAD), k = Mth.cos(an * Mth.DEG_TO_RAD), q = brink[i];
                float x = s * q, z = k * q, y = hard ? floor(x, z) : Math.max(calm(x, z), floor(s * (q + 0.3F), k * (q + 0.3F)));
                Vec3 sky = at.add(x, y + 1.2, z);
                RockMesh m = RockMesh.of("ita_" + (1 + i % 3));
                // 外へめくれた芝
                float cx = s * (q + 0.22F), cz = k * (q + 0.22F);
                d.at(at.add(cx, y - 0.16, cz)).litFrom(sky).rotY(an + 24 * (h2 - 0.5F)).rotX(30 + 34 * h).scale(0.95F + 0.35F * h2, (0.30F + 0.26F * h) * in, 0.70F);
                m.draw(d, i % 3 == 1 ? soil : turf[i]);
                if (hard) continue;
                // 内へ垂れる板。順に裂けて滑り落ち、また次が割れる
                float period = 62 + 40 * h, w = fired >= 0 ? 0.35F : Mth.frac((now - 8) / period + h2), slip = CoreCurve.in((w - 0.52F) / 0.36F), back = CoreCurve.smooth((w - 0.90F) / 0.10F);
                if (now < 8) w = slip = back = 0;
                float tip = 74 + 26 * CoreCurve.smooth(w / 0.5F) + 46 * slip, out = q + 0.30F - 0.75F * slip, sunk = 0.95F * slip;
                if (back > 0) { // 次の板が土から押し出されてくる
                    tip = 72;
                    out = q + 0.30F + 0.9F * (1 - back);
                    sunk = 0;
                }
                d.at(at.add(s * out, y - 0.12 - sunk, k * out)).litFrom(sky).rotY(an + 180 + 30 * (h - 0.5F)).rotX(tip).rotZ(14 * (h2 - 0.5F) + 20 * slip * (h - 0.5F)).scale(1.05F + 0.4F * h, (0.62F + 0.30F * h2) * in, 0.75F);
                m.draw(d, soil);
                d.move(0, 0.02, -0.12).scale(0.92F, 0.94F, 0.7F);
                m.draw(d, turf[i], 0);
            }
        }

        /** 大鯰 */
        private void fish(FxDraw d, float partial, float end, boolean hard) {
            float up = CoreCurve.back((a - 11) / 8F);
            if (e.ending()) up = 1 + 0.55F * CoreCurve.out(end * 24 / 4F) - 2.4F * CoreCurve.in((end * 24 - 4) / 12F); // 跳ねて、沈む
            if (a < 11 || up < -0.6F) return;
            float open = e.ending() ? end * 24 < 3 ? 70 : 70 * (1 - CoreCurve.out((end * 24 - 3) / 3F)) : jaw(a), y = Mth.rotLerp(fired >= 0 ? 1 : partial, yawO, yaw) + 5 * Mth.sin(a * 0.06F), size = 1.08F;
            float lx = (float) lair.x, lz = (float) lair.z, lunge = e.ending() ? CoreCurve.out(end * 24 / 5F) * 1.5F : 0;
            Vec3 p = at.add(lx * (1 - lunge * 0.4), level(0, 0) * (hard ? 1 : 0) + (hard ? 0 : calm(lx, lz) - Doronuma.LEVEL) - 1.35 + 1.62 * up + 0.07 * Mth.sin(a * 0.11F), lz * (1 - lunge * 0.4));
            float tilt = 13 + 4 * Mth.sin(a * 0.08F) + (e.ending() ? 24 : 0);
            FxStyle top = hard ? baked : skin, pale = hard ? bakedPale : belly, in = hard ? baked : gum;
            for (int k = 0; k < 2; k++) {
                d.at(p).litFrom(at.add(0, 1.4, 0)).rotY(y).rotX(-tilt).scale(size).rotX(k == 0 ? -open * 0.62F : open * 0.30F);
                RockMesh m = RockMesh.of(k == 0 ? "namazu_ue" : "namazu_sita");
                for (int i = 0; i < m.size(); i++) if (k == 0 && (i == 3 || i == 4)) { // 目は大きく誇張する
                    float[] o = m.center(i);
                    d.push().move(o[0], o[1] + 0.10, o[2]).scale(1.55F).move(-o[0], -o[1], -o[2]);
                    m.draw(d, hard ? pale : eye, i);
                    d.pop();
                } else m.draw(d, i == 1 ? pale : i == 2 ? in : top, i);
            }
            whiskers(d, p, y, tilt, open, size, hard);
            // 反対側で泥を打つ尾びれ
            float flap = Mth.sin(a * 0.055F), rise = CoreCurve.smooth((a - 18) / 8F) * (0.55F + 0.45F * flap) * (e.ending() ? 1 - CoreCurve.smooth(end * 2) : 1), an = (float) Math.atan2(lair.x, lair.z) + 1.15F, q = 3.5F;
            if (rise > 0.05F) {
                float x = Mth.sin(an) * q, z = Mth.cos(an) * q;
                d.at(at.add(x, level(x, z) - 1.15 + 1.40 * rise, z)).litFrom(at.add(0, 1.4, 0)).rotY(y + 80 + 16 * Mth.sin(a * 0.16F)).rotX(14 * Mth.sin(a * 0.16F + 1)).scale(0.95F);
                RockMesh.of("namazu_o").draw(d, top);
            }
        }

        /** 口の端から伸びる長い髭。泥の上を探るようにうねる */
        private void whiskers(FxDraw d, Vec3 p, float yaw, float tilt, float open, float size, boolean hard) {
            FxStyle s = hard ? clay.copy().uvA(1, 2) : whisker;
            float cy = Mth.cos(yaw * Mth.DEG_TO_RAD), sy = Mth.sin(yaw * Mth.DEG_TO_RAD), ct = Mth.cos(tilt * Mth.DEG_TO_RAD), st = Mth.sin(tilt * Mth.DEG_TO_RAD);
            for (int i = 0; i < 4; i++) {
                int side = i % 2 == 0 ? 1 : -1;
                boolean big = i < 2;
                Vec3[] pt = new Vec3[6];
                float len = big ? 3.6F : 1.5F, base = big ? 1.55F : 0.8F, fwd = big ? 1.1F : 1.9F;
                // 頭の座標(x, 前) → 世界
                double x0 = side * base * size, f0 = fwd * size, up0 = big ? 0.12 : -0.35;
                for (int k = 0; k < 6; k++) {
                    float t = k / 5F, wave = Mth.sin(a * 0.10F - t * 3.4F + i * 1.9F);
                    double lx = x0 + side * len * t * (big ? 0.86 : 0.35) + 0.25 * wave * t, lf = f0 + len * t * (big ? 0.42 : 0.45) + 0.45 * wave * t;
                    double ly = up0 + f0 * st + (big ? 0.95F * Mth.sin(Mth.PI * Math.min(1, t * 1.15F)) - 0.9F * t : -0.9F * t) + 0.22 * Mth.cos(a * 0.12F + t * 4 + i) * t;
                    double wx = lx * cy + lf * ct * sy, wz = -lx * sy + lf * ct * cy;
                    // 泥の面より下へは行かない
                    double top = level((float) (wx + p.x - at.x), (float) (wz + p.z - at.z)) + 0.20 + (at.y - p.y);
                    pt[k] = p.add(wx, k > 1 ? Math.max(ly, top) : ly, wz);
                }
                float w = big ? 0.105F : 0.065F;
                spline(pt, 4, w);
                d.tube(s, path, 6);
            }
        }

        private void spline(Vec3[] p, int per, float w) {
            path.clear();
            int n = (p.length - 1) * per;
            for (int i = 0; i <= n; i++) {
                float t = i / (float) per;
                int k = Math.min((int) t, p.length - 2);
                float u = t - k;
                Vec3 v0 = p[Math.max(0, k - 1)], v1 = p[k], v2 = p[k + 1], v3 = p[Math.min(p.length - 1, k + 2)];
                Vec3 q = v1.scale(2).add(v2.subtract(v0).scale(u)).add(v0.scale(2).subtract(v1.scale(5)).add(v2.scale(4)).subtract(v3).scale(u * u)).add(v1.scale(3).subtract(v0).subtract(v2.scale(3)).add(v3).scale(u * u * u)).scale(0.5);
                path.add(q, w * (1 - 0.82F * i / n));
            }
        }
    }

    // ------------------------------------------------------------ 吐き出す

    private static void spit(FxContext c) {
        FxGround g = c.ground(7);
        FxStyle wall = mud().uvA(8, 1.1F).uvB(5, 0.8F).scrollA(0, -0.03F).edge(0, 0.10F).edgeSoft(0.06F);
        int seed = c.raw.seed();
        Vec3 at = c.pos.subtract(0, 0.5, 0);
        // 泥の王冠: 縁に雫の付いた幕が開いて崩れ落ちる
        c.draw(19, (d, t, age) -> {
            float o = CoreCurve.out(age / 7F), fall = CoreCurve.in((age - 5) / 14F);
            for (int k = 0; k < 2; k++) {
                float r0 = 1.5F + 1.0F * k, tall = (3.3F - 1.3F * k) * o * (1 - 0.85F * fall);
                int row = k;
                d.at(at).litFrom(at.add(0, 2, 0)).lathe(wall.erode(0.05F + 0.95F * CoreCurve.smooth((t - 0.45F) / 0.55F)), 44, 8, (u, v, n) -> {
                    float spike = 0.62F + 0.38F * (float) Math.pow(0.5F + 0.5F * Mth.sin(u * Mth.TWO_PI * (9 + 2 * row) + seed), 2.2);
                    n.set(r0 * (0.55F + 0.45F * o) + (1.0F + 1.2F * fall) * v * v * o, tall * v * spike, 1, 0.34F + 0.42F * v);
                });
            }
        });
        FxStyle ring = mud().uvA(12, 1).uvB(7, 1).edge(0, 0.40F).edgeSoft(0.1F);
        c.draw(16, (d, t, age) -> {
            float k = 1.6F + 4.6F * CoreCurve.out(t);
            d.groundRing(ring.heat(1.1F).erode(0.05F + 0.95F * t * t), c.pos, k * 0.74F, k, 0.7F * (1 - t) + 0.05F, g);
            if (age < 8) d.warpRing(c.pos.add(0, 1, 0), 6, age / 8F, 0.2F, 0.9F * (1 - age / 8F));
        });
        for (int i = 0; i < 3; i++) splat(c, c.pos.add(0, 0.5 + 0.5 * i, 0), 2.2F, 12);
        c.emit("lava_splash").ramp(MUD).heat(0.9F).matte().at(c.pos.add(0, 1.4, 0)).sphere(1.2F).outward().speed(0.10F, 0.2F).life(10, 14).size(0.9F, 1.4F).burst(4);
        // 飛び散った泥が地面に残る
        FxStyle pool = FxStyle.sprite("shadow_pool").ramp(MUD).heat(0.6F).glow(0).bloom(0).lit(1);
        c.after(9, () -> {
            for (int i = 0; i < 9; i++) {
                float an = i * 40 + c.rand(-15, 15), q = c.rand(3.6F, 6.2F), size = c.rand(0.35F, 0.8F), y = c.rand(0, 360);
                Vec3 p = c.pos.add(Mth.sin(an * Mth.DEG_TO_RAD) * q, 0, Mth.cos(an * Mth.DEG_TO_RAD) * q), s = new Vec3(p.x, g.height(p.x, p.z), p.z);
                c.draw(70, (d, t, age) -> d.decal(pool.frameAt(0.5F).erode(CoreCurve.smooth((t - 0.5F) / 0.5F)), s, size * CoreCurve.back(age / 3F), y, 1.0F));
            }
        });
        FxScreen.shake(0.45F, 10, c.pos, 15);
    }

    // ------------------------------------------------------------ 焼き固まる

    private static void bake(FxContext c) {
        FxGround g = c.ground(c.scale + 1.5F);
        FxStyle flame = FxStyle.tile("flame", "noise").uvA(12, 1).uvB(8, 1).scrollA(0, -0.05F).ramp(HEAT).calm(0.3F).glow(0.45F).bloom(0.6F).edge(0, 0.42F).edgeSoft(0.12F).soft(0.4F);
        // 縁から芯へ駆け込む焼け際
        c.draw(9, (d, t, age) -> {
            float k = Math.max(0.5F, c.scale * (1.04F - CoreCurve.smooth(t)));
            d.groundRing(flame.erode(0.12F + 0.5F * t), c.pos, k * 0.86F, k * 1.08F, 1.0F, g);
        });
        c.emit("smoke_steam").ramp(FxRamp.stops(0F, 0x8A7C70, 0.5F, 0xD8CEC2, 1F, 0xFFFFFF)).matte().soft(0.6F).at(c.pos.add(0, 0.2, 0)).ring(c.scale * 0.55F, c.scale * 0.45F).upward(16).speed(0.05F, 0.16F).drag(0.95F).life(26, 50).size(0.5F, 1.2F).sizeCurve(Curve.of(0, 0.4F, 0.5F, 1, 1, 1.5F)).erode(Curve.of(0, 0.1F, 0.4F, 0.3F, 1, 1)).alpha(0.8F, Curve.HOLD_FADE).rotation(-40, 40).burst(16);
        c.emit("fire_ember").ramp(HEAT).glow(1).bloom(0.8F).at(c.pos.add(0, 0.2, 0)).ring(c.scale * 0.6F, c.scale * 0.35F).upward(30).speed(0.06F, 0.18F).turbulence(0.01F, 0.6F).life(16, 34).size(0.03F, 0.07F).burst(22);
        c.light(9, 0xFF8A3C, 2.2F, 14);
        FxScreen.shake(0.34F, 8, c.pos, 14);
    }

    /** 捕まった者を胸まで包む素焼きの殻 */
    private static void clay(FxContext c) {
        Entity t = c.entity();
        if (t == null) return;
        int stay = (int) c.param(0, Doronuma.BAKED), fall = 26, seed = c.raw.seed();
        float deep = c.param(1, 0), w = Math.max(0.55F, t.getBbWidth() * 1.05F), h = Mth.clamp(t.getBbHeight() * 0.74F - deep, 0.45F, 1.6F); // 沈んだ分は地の面の下。見えている胸だけを包む
        FxStyle shell = RockMesh.skin(Blocks.TERRACOTTA.defaultBlockState(), t.position()), hot = FxStyle.tile("crack", "noise").uvA(1.2F, 1.2F).ramp(HEAT).heat(1.2F).glow(0.8F).bloom(0.6F).soft(0);
        RockMesh m = RockMesh.of("kara");
        Vec3[] last = {t.position()};
        c.draw(stay + fall, (d, k, age) -> {
            if (t.isAlive() && age < stay) last[0] = t.getPosition(d.partial());
            Vec3 p = last[0];
            float up = CoreCurve.back((age + 0.5F) / 4F);
            d.at(p.add(0, deep * 0.94, 0)).litFrom(p.add(0, deep + 1.4, 0)).rotY(seed % 360).scale(w, h * up, w);
            if (age < stay) {
                m.draw(d, shell);
                float glow = 1 - CoreCurve.smooth(age / 26F);
                if (glow > 0.04F) {
                    d.scale(1.02F);
                    m.draw(d, hot.erode(1 - 0.75F * glow));
                }
            } else m.shatter(d, shell, age - stay, fall, Vec3.ZERO, 0.13F, new Vec3(0, -1, 0), seed);
        });
    }

    /** 素焼きの沼が割れて跳ね上がる */
    private static void shatter(FxContext c) {
        FxGround g = c.ground(c.scale + 2);
        FxRamp dust = FxRamp.from(0xB9795A);
        FxStyle tile = RockMesh.skin(Blocks.TERRACOTTA.defaultBlockState(), c.pos), pale = RockMesh.skin(Blocks.WHITE_TERRACOTTA.defaultBlockState(), c.pos);
        int seed = c.raw.seed(), life = 34;
        Vec3 lair = new Vec3(0, 0, 2.3);
        for (var i = BAKED.entrySet().iterator(); i.hasNext(); ) {
            var q = i.next();
            if (q.getKey().distanceToSqr(c.pos) > 1) continue;
            lair = q.getValue();
            i.remove();
        }
        if (BAKED.size() > 8) BAKED.clear();
        shatter(c, g, lair, tile, pale, dust, seed, life);
    }

    private static void shatter(FxContext c, FxGround g, Vec3 lair, FxStyle tile, FxStyle pale, FxRamp dust, int seed, int life) {
        RockMesh head = RockMesh.of("namazu_ue"), jaw = RockMesh.of("namazu_sita");
        c.draw(life, (d, t, age) -> {
            // 鯰の頭も部品ごとに砕ける
            d.at(c.pos.add(lair.x, 0.35, lair.z)).litFrom(c.pos.add(0, 1.5, 0)).rotY((float) lair.y).rotX(-14).scale(1.08F);
            head.shatter(d, tile, age, life, new Vec3(0, 0.14, 0), 0.14F, new Vec3(0, -1, 0), seed);
            jaw.shatter(d, pale, age, life, new Vec3(0, 0.10, 0), 0.12F, new Vec3(0, -1, 0), seed + 9);
            // 面だった板
            for (int i = 0; i < 30; i++) {
                float h1 = RockMesh.hash(seed + i * 7), h2 = RockMesh.hash(seed + i * 11 + 2), h3 = RockMesh.hash(seed + i * 17 + 4), an = i * 137.5F * Mth.DEG_TO_RAD, q = c.scale * 0.95F * Mth.sqrt((i + 0.5F) / 30F), delay = q * 0.45F, a = age - delay;
                if (a < 0) a = 0;
                float slow = (1 - (float) Math.pow(0.93, a)) / 0.07F, y = (0.20F + 0.18F * h1) * slow - 0.026F * a * a, keep = 1 - CoreCurve.smooth((t - 0.6F) / 0.4F);
                if (keep <= 0) continue;
                double x = c.pos.x + Mth.sin(an) * (q + 0.05F * slow), z = c.pos.z + Mth.cos(an) * (q + 0.05F * slow);
                d.at(x, Math.max(g.height(x, z) + 0.05, c.pos.y - 0.2 + y), z).litFrom(new Vec3(x, c.pos.y + 1.5, z)).rotY(i * 77).rotX(90 + (h2 - 0.5F) * 30 * slow).rotZ((h3 - 0.5F) * 22 * slow).scale((0.75F + 0.5F * h3) * keep).move(0, -0.5, 0);
                RockMesh.of("ita_" + (1 + i % 3)).draw(d, i % 4 == 0 ? pale : tile);
            }
        });
        FxStyle wave = FxStyle.tile("smoke", "noise").uvA(12, 1).uvB(8, 1).scrollA(0, -0.02F).ramp(dust).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.5F);
        c.draw(16, (d, t, age) -> {
            float k = 1.5F + (c.scale + 0.8F) * CoreCurve.out(t);
            d.groundRing(wave.erode(0.12F + 0.88F * t).alpha(0.9F), c.pos, k * 0.68F, k, 0.7F * (1 - t) + 0.06F, g);
            if (age < 8) d.warpRing(c.pos.add(0, 1, 0), 7, age / 8F, 0.2F, 1.2F * (1 - age / 8F));
        });
        c.emit("smoke_billow").ramp(dust).matte().soft(0.6F).at(c.pos.add(0, 0.3, 0)).ring(c.scale * 0.5F, c.scale * 0.4F).upward(50).speed(0.06F, 0.18F).drag(0.87F).life(20, 38).size(0.5F, 1.2F).sizeCurve(Curve.of(0, 0.45F, 0.4F, 1, 1, 1.25F)).erode(Curve.of(0, 0, 0.45F, 0.15F, 1, 1)).rotation(-50, 50).burst(11);
        FxDebris.burst(c.level, Blocks.TERRACOTTA.defaultBlockState(), c.pos.add(0, 0.4, 0), UP, 1.2F, 0.45F, 16, 0.18F, c.random);
        FxScreen.shake(0.55F, 11, c.pos, 16);
    }
}
