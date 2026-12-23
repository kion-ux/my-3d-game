package dev.kiso.ninkai.client.fx.core;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 当たり・受け */
final class HitFx {
    private static final FxRamp STEEL = FxRamp.stops(0F, 0x27324A, 0.35F, 0x6E8FC4, 0.65F, 0xCFE4FF, 1F, 0xFFFFFF);

    private HitFx() {}

    static void register() {
        FxRegistry.register("core/hit_light", HitFx::light);
        FxRegistry.register("core/hit_heavy", HitFx::heavy);
        FxRegistry.register("core/hit_slash", HitFx::slash);
        FxRegistry.register("core/palm_ring", HitFx::palm);
        FxRegistry.register("core/guard", HitFx::guard);
        FxRegistry.register("core/guard_break", HitFx::guardBreak);
        FxRegistry.register("core/parry", HitFx::parry);
        FxRegistry.register("core/resist", HitFx::resist);
        FxRegistry.register("core/slam", HitFx::slam);
        FxRegistry.register("core/shatter", HitFx::shatter);
        FxRegistry.register("core/ice_break", HitFx::shatter);
        FxRegistry.register("core/conduct", HitFx::conduct);
    }

    /** 打点の星。1コマ目が最も大きく、すぐ痩せる */
    private static void star(FxContext c, FxRamp ramp, float size, int life) {
        FxStyle star = FxStyle.sprite("blast_flash").ramp(ramp).glow(0.75F).bloom(0.9F).soft(0).bias(0.5F);
        float rot = c.rand(0, 360);
        c.draw(life, (d, t, age) -> d.billboard(star.frameAt(0.12F + t * 0.88F), c.pos, size * (0.82F + 0.3F * CoreFx.out(t)), rot + t * 12));
    }

    /** 殴った向きに直交して開く衝撃の輪 */
    private static void shock(FxContext c, FxRamp ramp, float from, float to, int delay, int life, float push) {
        FxStyle ring = FxStyle.ring(0.86F, 0.13F).ramp(ramp).heat(1.1F).bloom(0.5F).soft(0);
        c.draw(delay, life, (d, t, age) -> {
            float r = from + (to - from) * CoreFx.out(t);
            ring.a(0.86F, 0.13F * (1 - t * 0.75F)).alpha(1 - t * t);
            d.at(c.pos.add(c.dir.scale(push * CoreFx.out(t)))).face(c.dir).quad(ring, r, r);
        });
    }

    private static void sparks(FxContext c, FxRamp ramp, int n, float speed, float spread, float size) {
        c.emit(FxStyle.spark()).ramp(ramp).glow(1).bloom(1).dir(c.dir.add(0, 0.25, 0), spread).speed(speed * 0.35F, speed).gravity(0.035F).drag(0.93F).bounce(0.45F)
            .life(7, 16).size(size * 0.6F, size).sizeCurve(Curve.SHRINK).alpha(Curve.ONE).streak(1.1F).burst(n);
    }

    private static void light(FxContext c) {
        FxRamp ramp = c.ramp(FxRamp.SPARK);
        float s = c.scale;
        star(c, ramp, 0.62F * s, 5);
        shock(c, ramp, 0.12F * s, 0.72F * s, 0, 5, 0.12F);
        sparks(c, ramp, 9, 0.42F, 55, 0.05F * s);
        c.emit("smoke_poof_small").ramp(FxRamp.SMOKE).matte().dir(c.dir, 70).speed(0.03F, 0.10F).drag(0.85F).life(7, 11).size(0.12F * s, 0.22F * s).alpha(0.8F, Curve.HOLD_FADE).burst(3);
        c.light(3.2F * s, ramp.at(0.6F), 1.1F, 5);
    }

    private static void heavy(FxContext c) {
        FxRamp ramp = c.ramp(FxRamp.SPARK);
        float s = c.scale;
        star(c, ramp, 1.15F * s, 7);
        // 芯の後ろに一瞬だけ太い光条
        FxStyle rays = FxStyle.spokes(17, 0.18F, 0.65F).ramp(ramp).heat(1.2F).bloom(0.6F).soft(0).bias(0.3F);
        float turn = c.rand(0, 5);
        c.draw(4, (d, t, age) -> d.billboard(rays.turn(turn).alpha(1 - t), c.pos, s * (1.5F + 0.6F * CoreFx.out(t)), 0));
        shock(c, ramp, 0.2F * s, 1.35F * s, 0, 7, 0.35F);
        shock(c, FxRamp.WHITE, 0.1F * s, 0.9F * s, 2, 6, 0.9F);
        sparks(c, ramp, 22, 0.75F, 48, 0.07F * s);
        // 抜けた衝撃が背中側へ煙を引く
        c.emit("smoke_poof_b").ramp(FxRamp.SMOKE).matte().dir(c.dir, 34).speed(0.10F, 0.42F).drag(0.80F).life(10, 17).size(0.22F * s, 0.42F * s).rotation(0, 360).burst(8);
        c.emit("rock_pebble").ramp(FxRamp.GREY).matte().dir(c.dir.add(0, 0.4, 0), 60).speed(0.1F, 0.3F).gravity(0.045F).bounce(0.4F).life(14, 24).size(0.03F, 0.06F).burst(5);
        c.draw(6, (d, t, age) -> d.warpRing(c.pos, 2.2F * s, t * 0.9F, 0.22F, 1.1F * (1 - t)));
        c.light(5.5F * s, ramp.at(0.6F), 2.2F, 7);
        FxScreen.shake(0.28F * Math.min(1.5F, s), 6, c.pos, 14);
    }

    /** 掌底が空気を打ち抜いた印。当たらなくても出るので、火花は無く風だけ */
    private static void palm(FxContext c) {
        float s = c.scale;
        FxStyle ring = FxStyle.sprite("wind_ring").ramp(FxRamp.WIND).glow(0.4F).bloom(0.25F).lit(0.45F);
        for (int i = 0; i < 2; i++) {
            float size = (i == 0 ? 1.05F : 0.6F) * s, reach = i == 0 ? 0.5F : 1.5F;
            c.draw(i * 2, 8, (d, t, age) -> {
                float k = CoreFx.out(t);
                d.at(c.pos.add(c.dir.scale(0.15 + reach * k))).face(c.dir).quad(ring.frameAt(t), size * (0.35F + 0.75F * k), size * (0.35F + 0.75F * k));
            });
        }
        c.emit("smoke_poof_small").ramp(FxRamp.SMOKE).matte().dir(c.dir, 24).speed(0.12F, 0.4F).drag(0.8F).life(7, 12).size(0.1F * s, 0.2F * s).alpha(0.6F, Curve.HOLD_FADE).burst(5);
        c.draw(6, (d, t, age) -> d.warpRing(c.pos.add(c.dir.scale(0.3)), 1.1F * s, t, 0.25F, 0.6F * (1 - t)));
    }

    /** dir=刃が走った向き。無ければ params[0]=傾き(度) */
    private static void slash(FxContext c) {
        FxRamp ramp = c.ramp(FxRamp.WHITE);
        float s = c.scale;
        Vec3 view = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(c.pos).normalize();
        double roll = Math.toRadians(c.param(0, c.rand(-50, 50)));
        // 視線に正対する面の中で傾ける。どこから見ても「線」が読める
        Vec3 right = CoreFx.side(view), up = right.cross(view).scale(-1);
        Vec3 along = right.scale(Math.cos(roll)).add(up.scale(Math.sin(roll)));
        if (raked(c.dir, view)) along = c.dir;
        Vec3 way = along.normalize();
        FxStyle edge = FxStyle.strip().ramp(ramp).heat(1.25F).bloom(1.1F).soft(0).bias(0.6F);
        FxStyle thin = edge.copy().heat(0.8F).bloom(0.4F);
        FxPath path = new FxPath();
        c.draw(7, (d, t, age) -> {
            float run = CoreFx.out(age / 2.2F), tail = CoreFx.smooth((age - 1.6F) / 5F);
            cut(path, c.pos, way, -1.55F * s + 3.1F * s * tail, -1.55F * s + 3.1F * s * run, 0.17F * s * (1 - t * 0.7F));
            d.ribbon(edge, path);
            cut(path, c.pos.add(up.scale(0.13 * s)).subtract(way.scale(0.2 * s)), way, -1.2F * s + 2.3F * s * tail, -1.2F * s + 2.3F * s * run, 0.05F * s * (1 - t));
            d.ribbon(thin, path);
        });
        FxStyle flash = FxStyle.flare().ramp(ramp).bloom(1).soft(0).bias(0.7F);
        float rot = (float) Math.toDegrees(roll);
        c.draw(4, (d, t, age) -> d.billboard(flash.alpha(1 - t), c.pos, 0.95F * s * (1 - 0.4F * t), rot));
        c.emit(FxStyle.spark()).ramp(ramp == FxRamp.WHITE ? FxRamp.SPARK : ramp).glow(1).bloom(1).dir(way, 24).speed(0.2F, 0.75F).gravity(0.03F).drag(0.9F).bounce(0.4F)
            .life(6, 13).size(0.03F * s, 0.055F * s).sizeCurve(Curve.SHRINK).alpha(Curve.ONE).streak(1.3F).burst(12);
        c.light(3.5F * s, ramp.at(0.7F), 1.2F, 4);
    }

    private static boolean raked(Vec3 dir, Vec3 view) {
        return Math.abs(dir.dot(view)) < 0.6;
    }

    /** 中央が太く両端が針のように細い線 */
    private static void cut(FxPath p, Vec3 mid, Vec3 way, float from, float to, float w) {
        p.clear();
        if (to - from < 0.02F) return;
        for (int i = 0; i <= 12; i++) {
            float k = i / 12F, x = from + (to - from) * k;
            Vec3 v = mid.add(way.scale(x));
            p.add(v.x, v.y, v.z, w * (float) Math.pow(Math.sin(Math.PI * Mth.clamp(k, 0.02F, 0.98F)), 0.8), 1);
        }
    }

    private static void guard(FxContext c) {
        float s = c.scale * (0.85F + 0.05F * Math.min(8, c.param(0, 3)));
        star(c, STEEL, 0.5F * s, 4);
        // 腕の前で割れる薄い壁。受けた向きに直交した弧
        FxStyle shell = FxStyle.tile("noise", "noise").uvA(5, 1).uvB(3, 1).ramp(STEEL).heat(1.5F).glow(1).bloom(0.5F).edge(0, 0.45F).soft(0);
        c.draw(7, (d, t, age) -> {
            float r = s * (0.35F + 0.55F * CoreFx.out(t));
            d.at(c.pos).face(c.dir).rotX(90).ring(shell.erode(0.15F + 0.85F * t), r * 0.72F, r);
        });
        c.emit(FxStyle.spark()).ramp(STEEL).glow(1).bloom(0.8F).dir(c.dir.scale(1).add(0, 0.3, 0), 80).speed(0.12F, 0.4F).gravity(0.03F).drag(0.9F).bounce(0.4F)
            .life(5, 11).size(0.035F).sizeCurve(Curve.SHRINK).streak(1).burst(8);
        c.emit("smoke_poof_small").ramp(FxRamp.SMOKE).matte().dir(c.dir, 80).speed(0.04F, 0.12F).drag(0.82F).life(7, 11).size(0.12F, 0.2F).alpha(0.7F, Curve.HOLD_FADE).burst(3);
        c.light(2.6F, 0xBFD8FF, 0.8F, 4);
    }

    private static void guardBreak(FxContext c) {
        float s = c.scale;
        guard(c);
        shock(c, FxRamp.SPARK, 0.2F * s, 1.6F * s, 1, 9, 0);
        // 砕けた気が板になって散る
        c.emit("ice_shard").ramp(STEEL).glow(0.6F).bloom(0.6F).sphere(0.3F).speed(0.12F, 0.42F).gravity(0.04F).drag(0.95F).bounce(0.3F).life(12, 22).size(0.07F, 0.16F).spin(-20, 20).playSpeed()
            .randomStart().burst(14);
        if (c.mine()) FxScreen.chroma(0.6F, 8);
        FxScreen.shake(0.35F, 8, c.pos, 10);
    }

    /** 見切り。気持ちよさの芯なので、普通の受けとは段違いに派手に */
    private static void parry(FxContext c) {
        float s = c.scale;
        FxRamp ramp = FxRamp.stops(0F, 0x8A2A08, 0.3F, 0xFF9A3A, 0.6F, 0xFFE08A, 0.82F, 0xFFFBE6, 1F, 0xFFFFFF);
        FxStyle flare = FxStyle.flare().ramp(ramp).heat(1.3F).bloom(1.4F).soft(0).bias(0.8F);
        float rot = c.rand(-18, 18);
        c.draw(7, (d, t, age) -> {
            float k = age < 1.2F ? age / 1.2F : 1 - (age - 1.2F) / 5.8F;
            d.billboard(flare.alpha(k), c.pos, s * (0.9F + 1.5F * k), rot);
            d.billboard(flare.alpha(k * 0.7F), c.pos, s * (0.4F + 0.8F * k), rot + 45);
        });
        star(c, ramp, 0.8F * s, 6);
        FxStyle rays = FxStyle.spokes(26, 0.25F, 0.8F).ramp(ramp).bloom(0.7F).soft(0);
        c.draw(6, (d, t, age) -> d.billboard(rays.turn(rot).alpha((1 - t) * 0.9F), c.pos, s * (1.0F + 1.3F * CoreFx.out(t)), 0));
        shock(c, ramp, 0.2F * s, 1.5F * s, 0, 8, 0);
        shock(c, FxRamp.WHITE, 0.2F * s, 2.3F * s, 1, 9, 0);
        // 火花の扇: 太い尾を引いて跳ねる
        c.emit(FxStyle.spark()).ramp(ramp).glow(1).bloom(1.2F).dir(c.dir.add(0, 0.35, 0), 65).speed(0.25F, 0.85F).gravity(0.04F).drag(0.93F).bounce(0.5F).life(10, 24)
            .size(0.05F * s, 0.085F * s).sizeCurve(Curve.SHRINK).alpha(Curve.ONE).streak(1.2F).burst(34);
        c.emit(FxStyle.glow()).ramp(ramp).glow(1).bloom(1).sphere(0.2F).speed(0.02F, 0.12F).gravity(0.004F).drag(0.92F).turbulence(0.004F, 1).life(18, 34).size(0.02F, 0.035F).burst(16);
        c.draw(8, (d, t, age) -> d.warpRing(c.pos, 3F * s, t * 0.95F, 0.18F, 1.3F * (1 - t)));
        c.light(8 * s, 0xFFD08A, 3.2F, 9);
        if (c.mine()) {
            FxScreen.chroma(0.7F, 6);
            FxScreen.radialBlur(0.35F, 5);
        }
        FxScreen.shake(0.3F, 5, c.pos, 10);
    }

    /** 効かなかった。小さな灰色の筆の払い */
    private static void resist(FxContext c) {
        Vec3 at = c.pos.add(0, c.entity() == null ? 1 : c.entity().getBbHeight() * 0.6, 0);
        FxStyle ring = FxStyle.brushRing(0.72F, 0.16F).soft(0).bias(0.6F);
        float start = c.rand(0, 1);
        c.draw(14, (d, t, age) -> d.billboard(ring.brush(CoreFx.out(t * 3), start).alpha(1 - CoreFx.smooth(t * 2 - 1)), at, 0.55F + 0.15F * t, 0));
        c.emit("smoke_poof_small").ramp(FxRamp.INK).matte().at(at).sphere(0.4F, 1).speed(0.02F, 0.06F).drag(0.9F).life(8, 14).size(0.08F, 0.14F).burst(5);
    }

    /** 叩きつけ。scale=半径 */
    private static void slam(FxContext c) {
        float r = Math.max(1.2F, c.scale);
        WorldFx.quake(c, r, 0.8F);
        star(c.with(c.pos.add(0, 0.3, 0), c.dir, 1), c.ramp(FxRamp.SPARK), 0.6F * r, 6);
        c.light(3 * r, 0xFFD8A0, 1.6F, 7);
        FxScreen.shake(0.45F, 8, c.pos, 8 + r * 5);
    }

    /** 氷像が砕ける */
    private static void shatter(FxContext c) {
        float s = c.scale;
        FxStyle burst = FxStyle.sprite("ice_shatter").ramp(FxRamp.FROST).glow(0.35F).bloom(0.5F).bias(0.4F);
        c.draw(14, (d, t, age) -> d.billboard(burst.frameAt(t), c.pos, s * (1.0F + 0.6F * CoreFx.out(t)), 0));
        star(c, FxRamp.FROST, 0.9F * s, 5);
        shock(c, FxRamp.FROST, 0.2F, 1.5F * s, 0, 7, 0.1F);
        c.emit("ice_shard").ramp(FxRamp.FROST).glow(0.3F).lit(0.5F).bloom(0.4F).sphere(0.4F * s).speed(0.12F, 0.45F).lift(0.08F).gravity(0.045F).drag(0.96F).bounce(0.35F).life(18, 40)
            .size(0.06F * s, 0.17F * s).playSpeed().randomStart().spin(-14, 14).burst(26);
        c.emit("smoke_loop").ramp(FxRamp.FROST).matte().sphere(0.6F * s).speed(0.03F, 0.09F).drag(0.9F).gravity(0.002F).life(18, 34).size(0.35F * s, 0.7F * s).alpha(0.4F, Curve.PUFF).burst(7);
        c.emit("ice_dust").ramp(FxRamp.FROST).glow(0.8F).sphere(0.7F * s).speed(0.02F, 0.12F).gravity(0.004F).drag(0.94F).life(24, 50).size(0.03F, 0.07F).playSpeed().randomStart().burst(20);
        c.light(4 * s, 0xBFEFFF, 1.4F, 8);
    }

    /** 濡れた相手から相手へ走る雷 */
    private static void conduct(FxContext c) {
        FxRamp ramp = c.ramp(FxRamp.school(dev.kiso.ninkai.jutsu.School.RAITON));
        FxStyle bolt = FxStyle.strip().ramp(ramp).bloom(1.2F).soft(0);
        int seed = c.random.nextInt(1000);
        c.draw(9, (d, t, age) -> {
            d.bolt(bolt.alpha(1 - t * t), c.pos, c.target, 0.05F * c.scale, 0.16F, 3, seed + (int) (age / 2));
            d.bolt(bolt.alpha(0.6F * (1 - t)), c.pos, c.target, 0.02F * c.scale, 0.3F, 2, seed + 50 + (int) (age / 1.5F));
        });
        FxStyle hit = FxStyle.sprite("bolt_spark").ramp(ramp).glow(0.8F).bloom(1).soft(0).bias(0.5F);
        c.draw(8, (d, t, age) -> d.billboard(hit.frameAt(t), c.target, 0.7F, seed));
        c.light(4, 0x9FB0FF, 1.8F, 6);
        c.light(dev.kiso.ninkai.client.fx.FxAnchor.at(c.target), 4, 0x9FB0FF, 1.8F, 7);
    }

    /** 拳・刃の軌跡。params = [当たるtick, 型, 手の番号(1始まり), 種別] */
    private static void swing(FxContext c) {
        if (c.entity() == null) return;
        int hit = Math.max(0, Math.round(c.param(0, 3)) - 2), step = Math.max(1, Math.round(c.param(2, 1))), kind = Math.round(c.param(3, 0));
        boolean fist = Math.round(c.param(1, 0)) == 0;
        // 手ごとに傾きと回る向きを変える。0=左右 90=縦
        float[] tilt = {-18, 162, 62, 205};
        float roll = kind == 1 ? 110 : kind == 2 ? 80 : tilt[(step - 1) % tilt.length];
        float inner = fist ? 0.55F : 0.9F, outer = fist ? 1.15F : 2.1F, span = fist ? 85 : 165;
        FxStyle arc = FxStyle.tile("slash", "noise").uvA(1, 1).uvB(3, 1).ramp(c.ramp(fist ? FxRamp.WHITE : FxRamp.stops(0F, 0x4A5A78, 0.4F, 0xA8C4E8, 0.75F, 0xF2FAFF, 1F, 0xFFFFFF)))
            .heat(fist ? 0.9F : 1.35F).glow(fist ? 0.5F : 0.8F).bloom(fist ? 0.2F : 0.7F).edge(0.05F, 0).edgeSoft(0.25F);
        c.draw(hit, 7, (d, t, age) -> {
            var e = c.entity();
            if (e == null) return;
            Vec3 at = e.getPosition(d.partial()).add(0, e.getBbHeight() * (kind == 2 ? 0.65 : 0.72), 0);
            Vec3 look = e.getViewVector(d.partial());
            float head = -span * 0.5F + span * CoreFx.out(age / 2.6F), tail = -span * 0.5F + span * CoreFx.smooth((age - 1.4F) / 5.6F);
            if (head - tail < 1) return;
            arc.erode(0.05F + CoreFx.smooth((t - 0.35F) / 0.65F) * 0.9F).alpha(fist ? 0.6F : 0.95F);
            d.at(at.add(look.scale(0.15))).face(look).rotZ(roll).slash(arc, inner, outer, tail, head);
        });
    }
}
