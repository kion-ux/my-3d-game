package dev.kiso.ninkai.client.jutsu.katon;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import java.util.ArrayDeque;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 火遁・火花散らしの見た目。
 * 題: 線香花火。指先の火玉から松葉が弾け、先が枝分かれしながら扇に散る。
 * 流れ: 0t 火玉がふくらむ → 1〜6t 大きな松葉の扇が開く → 12本の火の線が跳ねながら小さな松葉を吹く → 弾けて散る → 13t 指先の火玉がぽとりと落ちる。
 * 見せ場: 三人称=手から胸の高さに開く枝分かれの扇。一人称=右手の指先から画面の左右へ走る金の枝。
 */
final class HibanaFx {
    private HibanaFx() {}

    static void register() {
        FxRegistry.register("katon/hibana/flick", HibanaFx::flick);
        FxRegistry.registerEntity("katon/hibana/spark", (JutsuProjectile e) -> new Spark(e));
        FxRegistry.register("katon/hibana/pop", HibanaFx::pop);
    }

    private static FxStyle line() {
        return FxStyle.strip().ramp(Homura.SPARKS).heat(1.0F).bloom(0.7F).soft(0).bias(0.02F);
    }

    /** 線の下に敷く焦げた朱。昼の空や草の上でも枝の形が読める */
    private static FxStyle under() {
        return FxStyle.strip().ramp(Homura.SPARKS).heat(0.42F).glow(0.12F).bloom(0.25F).soft(0);
    }

    private static void flick(FxContext c) {
        Entity e = c.entity();
        boolean fp = e != null && FxAnchor.firstPerson(e);
        FxAnchor hand = c.bone("hand_r");
        FxPose p = new FxPose();
        FxStyle needle = line(), thick = line().bloom(0.9F), under = under();
        FxStyle ball = FxStyle.sprite("fire_ball_small").ramp(Homura.SPARKS).glow(0.6F).bloom(1F).soft(0).front(), halo = FxStyle.glow().ramp(Homura.SPARKS).heat(0.7F).bloom(0.5F).soft(0).front();
        FxStyle flower = FxStyle.sprite("matsuba").ramp(Homura.SPARKS).heat(0.78F).glow(0.4F).bloom(0.7F).soft(0);
        int seed = c.random.nextInt(9999);
        Vec3 from = c.pos.add(c.dir.scale(fp ? 0.35 : 0.15));
        c.draw(15, (d, t, age) -> {
            // 指先の火玉。弾いた瞬間にしぼみ、あとは余熱で震える
            if (hand.resolve(d.partial(), p)) {
                FxDraw o = d.anchor(p);
                float s = (fp ? 0.055F : 0.13F) * (age < 1.5F ? 0.6F + age * 0.5F : 0.85F + 0.12F * Mth.sin(age * 4)) * (1 - 0.3F * t);
                Vec3 at = p.pos().add(p.forward().scale(fp ? 0.10 : 0.16));
                o.billboard(halo.alpha(0.8F * (1 - t)), at, s * 4.2F, 0);
                o.billboard(ball.frame((age * 1.4F) % 16), at, s * 1.5F, 0);
            }
            // 扇に開く大きな松葉。二拍に分けて弾ける
            Homura.needles(d, under, thick, from, c.dir, 58, 26, 13, 3.9F, 0.034F, age / 13F, seed);
            Homura.needles(d, under, needle, from, c.dir, 84, 44, 11, 2.3F, 0.024F, (age - 2.2F) / 11F, seed + 7);
            if (age < 5) d.billboard(flower.frameAt(0.05F + age / 8F), from.add(c.dir.scale(0.25)), fp ? 0.34F : 0.62F, seed % 360);
            d.light(from.add(c.dir.scale(1.2)), 6.5F, 0xFF8A34, 1.5F * (1 - t));
        });
        c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.9F).at(from).dir(c.dir, 30).speed(0.35F, 0.95F).drag(0.90F).gravity(0.02F).bounce(0.4F).life(9, 20).size(0.022F, 0.045F).sizeCurve(Curve.SHRINK).streak(1.3F).core().burst(16);
        // 硝煙が細く流れる
        c.emit("smoke_steam").ramp(FxRamp.SMOKE).matte().at(from).dir(c.dir, 34).speed(0.05F, 0.16F).drag(0.88F).gravity(-0.003F).life(16, 26).size(0.10F, 0.22F).sizeCurve(Curve.of(0, 0.4F, 1, 1.5F)).alpha(0.5F, Curve.PUFF).after(3).burst(4);
        c.after(9, () -> drop(c, hand, p, fp));
    }

    /** 線香花火の終わり: 赤い火玉が指先から離れて、地面でじゅっと消える */
    private static void drop(FxContext c, FxAnchor hand, FxPose p, boolean fp) {
        Vec3 at = !fp && hand.resolve(1F, p) && !p.view ? p.pos() : c.pos.add(c.dir.scale(0.3));
        double g = Targets.groundY(c.level, at.x, at.y, at.z, 0, 5);
        if (Double.isNaN(g)) return;
        float fall = (float) Math.sqrt(2 * (at.y - g) / 0.045);
        FxStyle ball = FxStyle.sprite("fire_ball_small").ramp(Homura.SPARKS).heat(0.85F).glow(0.5F).bloom(0.9F).soft(0), tail = line().heat(0.8F);
        c.draw(Math.max(2, Mth.ceil(fall)), (d, t, age) -> {
            Vec3 q = at.subtract(0, 0.0225 * age * age, 0);
            d.billboard(ball.frame((age * 1.4F) % 16), q, 0.085F, 0);
            d.beam(tail, q.add(0, Math.min(0.35, 0.05 * age), 0), q, 0.014F);
        });
        Vec3 foot = new Vec3(at.x, g + 0.03, at.z);
        c.after(Mth.ceil(fall), () -> {
            scorch(c, foot, 0.22F);
            c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.8F).at(foot).upward(65).speed(0.06F, 0.18F).gravity(0.02F).bounce(0.3F).life(6, 12).size(0.016F, 0.03F).sizeCurve(Curve.SHRINK).streak(1.2F).burst(7);
            c.emit("smoke_steam").ramp(FxRamp.SMOKE).matte().at(foot).upward(10).speed(0.02F, 0.05F).life(14, 22).size(0.07F, 0.13F).sizeCurve(Curve.of(0, 0.4F, 1, 1.5F)).alpha(0.55F, Curve.PUFF).burst(2);
        });
    }

    private static void scorch(FxContext c, Vec3 at, float size) {
        c.decal(FxStyle.sprite("ink_blot").ramp(Homura.SOOT).glow(0).bloom(0).lit(0.7F).alpha(0.8F).frameAt(c.rand(0.4F, 1)), at, size, c.rand(0, 360), 110);
        c.decal(FxStyle.tile("crack", "noise").uvA(0.6F, 0.6F).ramp(Homura.SPARKS).heat(0.85F).glow(1).bloom(0.5F).alpha(0.8F).erode(0.35F), at, size * 0.8F, c.rand(0, 360), 14);
    }

    // ------------------------------------------------------------ 跳ねる火花

    private static final class Spark extends BodyFx<JutsuProjectile> {
        private final FxStyle tail = line(), head = FxStyle.glow().ramp(Homura.SPARKS).heat(1.1F).bloom(0.7F).soft(0), needle = line(), under = under();
        private final ArrayDeque<Vec3> trail = new ArrayDeque<>();
        private final FxPath path = new FxPath();
        private final int beat = Math.round(e.fxParam());
        private Vec3 before = Vec3.ZERO;

        Spark(JutsuProjectile e) {
            super(e);
        }

        @Override
        protected void update() {
            Vec3 v = e.velocity(), at = e.position();
            trail.addLast(at);
            if (trail.size() > 7) trail.removeFirst();
            // 飛びながら小さな松葉を吹く
            if ((age + beat) % 3 == 1) matsuba(at, v.scale(0.35), 0.55F + 0.30F * c.random.nextFloat(), 6, 10);
            if (before.y < -0.02 && v.y > 0.02) {
                scorch(c, at.subtract(0, 0.1, 0), 0.26F);
                matsuba(at, Vec3.ZERO, 0.95F, 8, 10);
                c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.8F).at(at).upward(60).speed(0.08F, 0.26F).gravity(0.025F).life(6, 13).size(0.018F, 0.035F).sizeCurve(Curve.SHRINK).streak(1.2F).burst(4);
            }
            before = v;
        }

        private void matsuba(Vec3 at, Vec3 drift, float len, int n, int life) {
            int seed = c.random.nextInt(99999);
            FxStyle s = needle.copy(), u = under.copy();
            c.draw(life, (d, t, a) -> Homura.needles(d, u, s, at.add(drift.scale(a)), null, 0, 0, n, len, 0.017F, 0.04F + 0.96F * t, seed));
        }

        @Override
        public void render(FxDraw d, float partial) {
            Vec3 now = e.at(partial);
            path.clear();
            int n = trail.size(), i = 0;
            for (Vec3 q : trail) {
                float k = (i++ + 1F) / (n + 1);
                path.add(q.x, q.y, q.z, 0.050F * k, k);
            }
            path.add(now.x, now.y, now.z, 0.046F, 1);
            d.ribbon(tail, path);
            float f = 0.8F + 0.3F * Mth.sin((age + partial) * 5 + beat * 2);
            d.billboard(head, now, 0.16F * f, 0);
        }
    }

    // ------------------------------------------------------------ 散り際

    private static void pop(FxContext c) {
        int seed = c.random.nextInt(9999);
        FxStyle flower = FxStyle.sprite("matsuba").ramp(Homura.SPARKS).heat(0.85F).glow(0.4F).bloom(0.7F).soft(0), needle = line(), under = under();
        float turn = c.rand(0, 360), size = c.rand(0.75F, 1.05F);
        boolean lit = c.random.nextInt(3) == 0;
        c.draw(11, (d, t, age) -> {
            d.billboard(flower.frameAt(0.1F + 0.9F * t), c.pos, size * (0.85F + 0.25F * CoreCurve.out(t)), turn);
            Homura.needles(d, under, needle, c.pos, null, 0, 0, 8, 1.15F, 0.022F, 0.05F + 0.95F * t, seed);
            if (lit) d.light(c.pos, 3.5F, 0xFF9A3C, 1.6F * (1 - t));
        });
        c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.9F).at(c.pos).outward().speed(0.12F, 0.34F).gravity(0.022F).drag(0.95F).bounce(0.4F).life(9, 18).size(0.018F, 0.04F).sizeCurve(Curve.SHRINK).streak(1.2F).burst(6);
        double g = Targets.groundY(c.level, c.pos.x, c.pos.y, c.pos.z, 1, 1);
        if (!Double.isNaN(g) && c.pos.y - g < 0.6) scorch(c, new Vec3(c.pos.x, g, c.pos.z), 0.34F);
        c.emit("smoke_poof_small").ramp(FxRamp.SMOKE).matte().soft(0.3F).at(c.pos).outward().speed(0.01F, 0.05F).gravity(-0.003F).life(12, 20).size(0.10F, 0.18F).alpha(0.45F, Curve.PUFF).after(3).burst(1);
    }
}
