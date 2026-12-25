package dev.kiso.ninkai.client.jutsu.hiden.hiryuu;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Bakuen;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Sky;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.JutsuRank;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import static dev.kiso.ninkai.jutsu.hiden.hiryuu.HiryuuTenshou.*;

/**
 * 緋龍流の奥義・緋龍天昇の場面。時刻はすべて放ってからの tick で、サーバーの {@code HiryuuTenshou} と同じ定数を読む（docs/MOTION.md 五）。
 * 頭上で回す槍 → 影絵 → 横一文字と炎の筋 → 天へ投げる → 天の火の輪 → 雲を割る龍 → 顎の前の珠 → 放つ → 背で受ける爆炎 → 落ちて来る槍。
 */
final class TenshouFx {
    /** 緋と金の空 */
    static final SkyTone HI_SORA = SkyTone.of(0x4A0A16, 0xA81E20, 0xF88A34).cloud(0.60F, 0x5A0E1A, 0xF0843C).swirl(0.75F).glow(0xFFE6A8, 0.80F).streak(0xE8502A, 0.60F).land(0xFFA060, 0.55F, 0.26F).dim(0.36F);
    /** 龍の後ろで割れる、白金の天。龍はこの光を背にする */
    static final SkyTone TEN = SkyTone.of(0x8A1A22, 0xE85A30, 0xFFC878).cloud(0.50F, 0x9A2224, 0xFFD48A).swirl(0.45F).glow(0xFFF4D4, 1.35F).streak(0xFFB05A, 0.62F).land(0xFFB070, 0.55F, 0.30F).dim(0.30F);
    /** 珠を練る間の、深い紅の天 */
    static final SkyTone KUREN = SkyTone.of(0x3A0812, 0xA41C1E, 0xF07A30).cloud(0.56F, 0x4A0C18, 0xE06A34).swirl(0.55F).glow(0xFFC890, 0.72F).streak(0xE24624, 0.60F).land(0xFF9458, 0.55F, 0.26F).dim(0.36F);
    private static final Kage HAJIME = Kage.of(0xC2200F, 0x140407, 0xFFE9B0, 1).flip(1).then(0xC2200F, 0x140407, 0xFFE9B0, 1), HANATE = Kage.of(0xFFF3D8, 0x1A0508, 0xE0301A, 2).then(0xB01C12, 0x120306, 0xFFF0C0, 2);
    private static final FxRamp KUMO = FxRamp.stops(0F, 0x14060C, 0.18F, 0x3A0C16, 0.36F, 0x7A1C1E, 0.54F, 0xC24A26, 0.72F, 0xF09A44, 0.88F, 0xFFDC98, 1F, 0xFFF8E4);
    private static final int GOLD = 0xFFB860, FIRE = 0xFF7A30;

    private TenshouFx() {}

    static void register() {
        FxRegistry.register("hiden/hiryuu_tenshou/call", TenshouFx::call);
        FxRegistry.register("hiden/hiryuu_tenshou/baku", TenshouFx::baku);
        FxRegistry.register("hiden/hiryuu_tenshou/ren", TenshouFx::ren);
        FxRegistry.register("hiden/hiryuu_tenshou/hand", c -> HiryuusouFx.back(c.entity()));
    }

    private static float hash(int n) {
        return Mth.frac(Mth.sin(n * 12.9898F) * 43758.547F);
    }

    /** at から to の向きへ、壁に当たるまでの距離（最大 max）。葉は数えない */
    static double room(FxContext c, Vec3 at, Vec3 to, double max) {
        HitResult r = c.level.clip(new ClipContext(at, at.add(to.scale(max)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
        return r.getType() == HitResult.Type.MISS || c.level.getBlockState(BlockPos.containing(r.getLocation().add(to.scale(0.1)))).is(BlockTags.LEAVES) ? max : r.getLocation().distanceTo(at);
    }

    /** 場面の寸法。屋根の下では、天井に収まるように全部が縮む */
    private static final class Ba {
        /** jaw=龍の顎の前 side=顎から見た術者の側（真横） */
        final Vec3 me, f, r, at, sky, hole, head, aim, jaw, side;
        final Vec3[] path;
        final float k, s;

        Ba(FxContext c) {
            me = c.pos;
            at = c.target;
            s = c.scale;
            Vec3 w = at.subtract(me).multiply(1, 0, 1);
            f = w.lengthSqr() < 1 ? c.dir.multiply(1, 0, 1).normalize() : w.normalize();
            r = new Vec3(-f.z, 0, f.x);
            double up = room(c, me.add(0, 1.8, 0), new Vec3(0, 1, 0), 46);
            k = (float) Mth.clamp((up - 1) / 40, 0.17, 1);
            sky = p(0, 25, 8);
            hole = p(-4, 40, -20);
            head = p(11.5, 11, 12.5);
            aim = at.add(0, 1.5 * s, 0).subtract(head).normalize();
            Vec3 a = aim.scale(k), n = aim.cross(new Vec3(0, 1, 0)).normalize();
            side = n.dot(head.subtract(me)) > 0 ? n.scale(-1) : n;
            jaw = head.add(aim.scale(5.5 * k));
            // 雲の穴 → 術者の頭上 → 右手の奥で回り込み → 的を向いて止まる
            path = new Vec3[]{p(-9, 52, -40), hole, p(-1, 22, -7), p(4, 17, 8), p(13, 20, 21), p(23, 21, 17), head.subtract(a.scale(17)).add(r.scale(6 * k)).add(0, 4 * k, 0), head.subtract(a.scale(8)), head, head.add(a.scale(3))};
        }

        /** 術者から見た右・上・前（ブロック）。屋根の下では縮む */
        Vec3 p(double right, double up, double fwd) {
            return me.add(r.scale(right * k)).add(0, 1.2 + up * k, 0).add(f.scale(fwd * k));
        }

        /** 0..1 を、点を通るなめらかな道の場所へ（長さで割り振る） */
        Vec3 along(float u) {
            int n = path.length - 3;
            double[] len = new double[n + 1];
            for (int i = 0; i < n; i++) len[i + 1] = len[i] + path[i + 1].distanceTo(path[i + 2]);
            double x = Mth.clamp(u, 0, 1) * len[n];
            int i = 0;
            while (i < n - 1 && x > len[i + 1]) i++;
            double t = (x - len[i]) / (len[i + 1] - len[i]), t2 = t * t, t3 = t2 * t;
            Vec3 a = path[i], b = path[i + 1], g = path[i + 2], h = path[i + 3];
            return b.scale(2).add(g.subtract(a).scale(t)).add(a.scale(2).subtract(b.scale(5)).add(g.scale(4)).subtract(h).scale(t2)).add(b.scale(3).subtract(a).subtract(g.scale(3)).add(h).scale(t3)).scale(0.5);
        }
    }

    private static void call(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        Ba b = new Ba(c);
        HiryuusouFx.leave(e, THROW, NUKU);
        if (c.mine()) {
            Stage.quiet(END - 10);
            c.after(14, () -> Stage.kage(HAJIME, () -> e.position().add(0, 2.2, 0)));
            c.after(HANATSU - 4, () -> Stage.hush(4));
            c.after(HANATSU, () -> Stage.kage(HANATE, () -> b.jaw));
        }
        // 空は三つ: 緋の夕空 → 雲が割れて白金の天（龍は光を背にする） → 珠が育つほど深い紅へ沈む
        Vec3 front = b.sky.add(b.f.scale(60)).add(0, 10, 0), over = b.p(-1, 60, 6), behind = b.jaw.subtract(b.side.scale(90)).add(b.aim.scale(-26)).add(0, 30, 0), far = b.at.add(b.f.scale(70)).add(0, 16, 0);
        float[] now = new float[1];
        c.draw(0, YOIN, (d, t, age) -> now[0] = age);
        Stage.sky(b.me, 170, HI_SORA, 10, HIKARI - 13, 12).glowAt(() -> now[0] < WA ? front : b.p(0, 70, 16));
        c.after(HIKARI - 1, () -> Stage.sky(b.me, 170, TEN, 5, TAMA - HIKARI + 1, 16).glowAt(() -> over.lerp(behind, CoreCurve.smooth((now[0] - RYUU - 8) / 16))));
        c.after(TAMA, () -> Stage.sky(b.me, 170, KUREN, 14, YOIN - TAMA - 18, 46).glowAt(() -> now[0] > BAKU - 0.5F ? far : behind));
        HirinFx.spin(c, 14, 1.15F);
        gather(c, b);
        streams(c, b);
        wheel(c, b);
        clouds(c, b);
        dragon(c, b);
        pearls(c, b);
        shot(c, b);
        fall(c, b, e);
        // 照り返し: 天の輪 → 龍の後ろの金の空
        Stage.shine(() -> b.sky, 70, GOLD, 0.55F, 8, HIKARI - 8, 10);
        c.after(HIKARI + 2, () -> {
            Stage.shine(() -> b.p(4, 30, 70), 140, GOLD, 0.62F, 5, HANATSU - HIKARI, 24);
            Stage.bloom(c, () -> b.hole, 120, 0xFFE0A0, 0.4F, 3, 12, 14);
        });
        if (e instanceof LivingEntity l) cuts(l, c, b);
    }

    // ------------------------------------------------------------ 地上: 回す・構える

    /** 回る槍へ、地面から火の粉と砂が巻き上がる */
    private static void gather(FxContext c, Ba b) {
        c.emit("fire_ember").ramp(HiryuusouFx.HONO).glow(1).bloom(0.9F).at(b.me.add(0, 0.3, 0)).ring(2.4F, 1.4F).tangent().speed(0.10F, 0.22F).lift(0.10F).orbit(7).drag(0.97F).life(12, 24).size(0.05F, 0.14F).sizeCurve(Curve.SHRINK).rotation(0, 360).rate(3.4F, 24);
        c.emit("dust_kick").ramp(c.dustRamp(b.me)).matte().at(b.me.add(0, 0.12, 0)).ring(1.3F, 0.5F).tangent().speed(0.10F, 0.2F).orbit(6).drag(0.92F).life(9, 18).size(0.3F, 0.6F).after(3).rate(1.2F, 10);
    }

    /** 横一文字の間: 緋と金の太い筋が、背の向こうを横へ流れ続ける */
    private static void streams(FxContext c, Ba b) {
        FxStyle red = FxStyle.tile("fude", "noise").uvA(0.8F, 0.7F).scrollA(-0.05F, 0).uvB(1, 1).scrollB(-0.03F, 0).calm(0.12F).ramp(HiryuusouFx.HONO).glow(0.10F).bloom(0.4F).edge(0.22F, 0.36F).edgeSoft(0.10F).soft(0.4F), gold = red.copy().ramp(HiryuusouFx.KIN).glow(0.45F).bloom(0.8F);
        int n = 13, seed = c.raw.seed() & 1023;
        c.draw(15, 17, (d, t, age) -> {
            for (int i = 0; i < n; i++) {
                float h = hash(seed + i * 7), q = hash(seed + i * 11 + 3), v = hash(seed + i * 5 + 9), u = (age - i * 0.45F) / 12.5F;
                if (u <= 0 || u >= 1) continue;
                double dep = 2.4 + 7 * h, y = 0.3 + 5.2 * q * (0.5 + 0.09 * dep), len = 3.4 + 5 * v, x = -9 - len * 0.5 + (18 + len) * u;
                float w = (0.22F + 0.75F * v * v) * (0.8F + 0.06F * (float) dep), er = Math.max(CoreCurve.smooth((age - 9.5F) / 2.5F), Math.max(CoreCurve.clamp(1 - u * 5), CoreCurve.clamp(u * 3 - 2)));
                Vec3 m = b.me.add(b.f.scale(dep)).add(b.r.scale(x)).add(0, y + 0.25 * Math.sin(x * 0.5 + i), 0), a = m.subtract(b.r.scale(len / 2)).add(0, 0.35 * (h - 0.5), 0), z = m.add(b.r.scale(len / 2));
                d.beam((i % 3 == 0 ? gold : red).heat(0.55F + 0.65F * q).erode(er), a, z, i % 3 == 0 ? w * 0.42F : w);
            }
            d.light(b.me.add(b.f.scale(2)).add(0, 1.6, 0), 9, FIRE, 1.6F * Mth.sin(Mth.clamp(t, 0, 1) * Mth.PI));
        });
        c.emit(FxStyle.spark()).ramp(HiryuusouFx.HONO).glow(1).bloom(1).at(b.me.add(b.f.scale(3)).subtract(b.r.scale(6)).add(0, 1.8, 0)).box(2, 2, 3).dir(b.r, 8).speed(0.5F, 1.1F).drag(0.98F).life(9, 16).size(0.03F, 0.07F).streak(2.4F).after(15).rate(5, 11);
    }

    // ------------------------------------------------------------ 天: 回る槍と三重の輪

    private static void wheel(FxContext c, Ba b) {
        FxModel spear = new FxModel("item/hiryuusou");
        FxStyle fire = FxStyle.tile("flame", "noise").uvA(2.2F, 0.9F).scrollA(-0.035F, 0.02F).uvB(3.4F, 1.2F).scrollB(-0.05F, 0.03F).warp(0.30F).ramp(HiryuusouFx.HONO).glow(0.20F).bloom(0.6F).edge(0.16F, 0.22F).edgeSoft(0.12F).soft(0), brush = FxStyle.tile("fude", "noise").uvA(1.6F, 0.6F).scrollA(-0.02F, 0).uvB(2, 1).calm(0.1F).ramp(HiryuusouFx.KIN).glow(0.45F).bloom(0.8F).edge(0.20F, 0.34F).edgeSoft(0.12F).soft(0),
            halo = FxStyle.glow().ramp(HiryuusouFx.HONO).bloom(0.8F).soft(0), white = FxStyle.glow().ramp(HiryuusouFx.KIN).heat(1.4F).bloom(1.2F).soft(0), rays = FxStyle.spokes(18, 0.10F, 0.85F).ramp(HiryuusouFx.KIN).glow(1).bloom(0.9F).soft(0);
        Vec3 from = b.me.add(0, 3, 0);
        float k = Math.max(0.42F, b.k);
        c.draw(THROW - 1, RYUU + 6 - THROW, (d, t, age) -> {
            float up = CoreCurve.out(age / 9), open = CoreCurve.smooth((age - 5) / 17), shut = CoreCurve.smooth((age - (HIKARI - THROW)) / 4), gone = CoreCurve.smooth((age - (RYUU - THROW)) / 5);
            Vec3 p = from.lerp(b.sky, up);
            float turn = age * age * 1.5F + age * 16, size = k * (1 + 2.0F * up);
            Vec3 dir = age < 5 ? b.sky.subtract(from).normalize() : new Vec3(Math.cos(Math.toRadians(turn)), 0.10, Math.sin(Math.toRadians(turn)));
            if (gone < 1 && shut < 0.95F) HiryuusouFx.spear(d, spear, p, dir, size, 0.35F + 0.65F * shut);
            float in = 1 - 0.92F * shut;
            for (int i = 0; i < 3; i++) {
                float lag = CoreCurve.smooth((age - 4 - i * 3.2F) / 13), r = k * (4 + (i == 0 ? 0 : i == 1 ? 2.4F : 5) * open) * lag * in, w = k * (1.0F + 0.55F * i) * (0.4F + 0.6F * lag) * (0.5F + 0.5F * in);
                if (lag <= 0 || gone >= 1) continue;
                float sp = turn * (0.52F - 0.12F * i) + i * 77, tilt = (i - 1) * 9 + 6 * Mth.sin(age * 0.15F + i);
                d.push().at(p.add(0, k * (0.5 - 0.9 * i) * lag, 0)).rotX(tilt).rotZ(tilt * 0.6F).rotY(-sp);
                // 欠けた月が追い合う。明るい縁を内へ、炎の舌を外へ
                for (int m = 0; m < 2 + (i == 2 ? 1 : 0); m++) {
                    int parts = 2 + (i == 2 ? 1 : 0);
                    float a0 = m * 360F / parts, span = 360F / parts * (0.80F + 0.10F * hash(i * 5 + m));
                    d.slash(fire.heat(1.05F - 0.10F * i + 0.5F * shut).erode(0.06F + 0.94F * gone), r - w * 0.35F, r + w, a0, a0 + span);
                    d.slash(brush.heat(1.1F + 0.4F * shut).erode(gone), r - w * 0.42F, r - w * 0.02F, a0 + 8, a0 + span * 0.92F);
                }
                d.pop();
            }
            float core = CoreCurve.smooth((age - 8) / 16) * 0.8F + 2.6F * shut * (1 - gone);
            d.billboard(halo.alpha(0.42F * CoreCurve.clamp(core)).heat(0.8F), p, k * (5 + 5 * core), 0);
            d.billboard(white.alpha(CoreCurve.clamp(core)), p, k * (0.7F + 2.1F * core), 0);
            if (shut > 0) d.billboard(rays.turn(age * 0.02F).alpha(shut * (1 - gone)).heat(1.2F), p, k * 26 * shut, age * 2);
            d.light(p, 40 * k, GOLD, 1.5F + 4 * shut);
        });
        // 輪からこぼれる火の粉が、雪のように降りて来る
        c.emit("fire_ember").ramp(HiryuusouFx.HONO).glow(1).bloom(0.9F).at(b.sky).ring(7 * k, 5 * k).tangent().speed(0.05F, 0.28F).gravity(0.004F).turbulence(0.012F, 0.5F).drag(0.97F).life(24, 56).size(0.10F, 0.30F).sizeCurve(Curve.SHRINK).rotation(0, 360).after(WA + 6).rate(4.2F, 20);
        c.emit(FxStyle.spark()).ramp(HiryuusouFx.HONO).glow(1).bloom(1).at(b.sky).ring(6 * k, 3 * k).tangent().speed(0.3F * k, 0.9F * k).drag(0.95F).life(10, 22).size(0.06F, 0.14F).streak(2.2F).after(WA + 4).rate(5, 18);
        c.after(HIKARI + 1, () -> FxScreen.flash(0xFFF2D0, 0.42F * FxScreen.near(b.sky, 90), 5));
        c.after(HIKARI, () -> c.emit(FxStyle.spark()).ramp(HiryuusouFx.KIN).glow(1).bloom(1.2F).at(b.sky).sphere(1).outward().speed(0.5F * k, 1.7F * k).drag(0.92F).life(10, 22).size(0.08F, 0.2F).streak(2.4F).core().burst(46));
    }

    // ------------------------------------------------------------ 雲

    /** 龍が抜けて来る雲の裂け目。破れた霞が円く弾け、縁だけ金に光る */
    private static void clouds(FxContext c, Ba b) {
        FxStyle mist = FxStyle.sprite("mist_loop").ramp(KUMO).glow(0).bloom(0).lit(0).soft(3);
        int n = 54, seed = c.raw.seed() & 1023;
        c.draw(HIKARI - 6, 92, (d, t, age) -> {
            float in = CoreCurve.smooth(age / 8), burst = CoreCurve.out((age - 7) / 16), gone = CoreCurve.smooth((age - 52) / 40);
            for (int i = 0; i < n; i++) {
                float w = hash(seed + i * 3), q = hash(seed + i * 5 + 1), v = hash(seed + i * 7 + 2), an = i * 2.39996F + age * 0.004F;
                float rad = b.k * ((2 + 13 * v) * (0.55F + 0.45F * in) + 9 * burst * (0.5F + 0.5F * w)), big = b.k * (1.4F + 4.6F * q * q) * (0.6F + 0.5F * burst) * in;
                Vec3 p = b.hole.add(Math.sin(an) * rad, b.k * (3 * (w - 0.5F) + 2.5F * burst * q), Math.cos(an) * rad);
                float bright = 0.20F + 0.30F * w + 0.55F * CoreCurve.clamp(1 - rad / (b.k * 13)) + 0.35F * (float) Math.exp(-Math.abs(age - 8) * 0.25F), er = Math.max(CoreCurve.clamp(1 - in * 1.2F), CoreCurve.clamp(gone * 1.6F - 0.6F * q));
                d.billboard(mist.frame((age * 0.4F + w * 32) % 32).heat(bright * 1.1F + 0.38F).alpha(0.8F * (1 - er)), p, big * 1.9F, w * 360 + age * 0.4F);
            }
        });
        c.emit(FxStyle.spark()).ramp(HiryuusouFx.KIN).glow(1).bloom(1).at(b.hole).sphere(4 * b.k).dir(b.p(0, 18, 4).subtract(b.hole), 34).speed(0.6F * b.k, 1.9F * b.k).drag(0.95F).life(14, 30).size(0.08F, 0.2F).streak(2.2F).core().after(RYUU - 1).burst(50);
    }

    // ------------------------------------------------------------ 龍

    private static void dragon(FxContext c, Ba b) {
        RyuuFx ryuu = new RyuuFx(70 * b.k, 2.35F * b.k);
        Vec3 first = b.along(0);
        ryuu.body.start(first, b.along(0.02F).subtract(first).normalize());
        boolean[] said = new boolean[1];
        FxStyle eye = FxStyle.flare().ramp(HiryuusouFx.KIN).glow(1).bloom(1.2F).soft(0).bias(0.6F), glow = FxStyle.glow().ramp(HiryuusouFx.HONO).glow(1).bloom(0.9F).soft(0).bias(0.4F);
        Vec3 rise = b.f.scale(0.35).add(b.r.scale(0.8)).add(0, 1.3, 0).normalize();
        float[] far = new float[1];
        c.draw(RYUU - 2, YOIN + 12 - RYUU, (d, t, age0) -> {
            float age = age0 + RYUU - 2;
            if (!said[0] && age >= TAMA - 4.4F) {
                said[0] = true;
                ryuu.head.play("hiryuu/tama");
            }
            // 雲から一息に駆け下り、回り込んで、的を見据えて止まる。放った後は、尾から火の粉にほどけながら右の天へ駆け昇る
            float u = CoreCurve.clamp((age - RYUU + 2) / (TAMA - RYUU + 6));
            Vec3 p = b.along(1 - (1 - u) * (1 - u) * (1 - 0.25F * u));
            float drift = Math.max(0, age - TAMA) * 0.035F * b.k, out = Math.max(0, age - BAKU + 1);
            p = p.add(b.aim.scale(drift));
            far[0] = out * out * 0.085F * b.k + out * 0.35F * b.k;
            p = p.add(b.aim.scale(Math.min(far[0], 6 * b.k) * 0.5)).add(rise.scale(Math.max(0, far[0] - 2 * b.k)));
            float charge = CoreCurve.smooth((age - TAMA) / 20) * (age < HANATSU ? 1 : 0), shot = age >= HANATSU ? (float) Math.exp(-(age - HANATSU) * 0.22F) : 0;
            float dark = 0.62F + 0.30F * CoreCurve.smooth((age - RYUU - 14) / 20);
            float lee = CoreCurve.smooth((age - BAKU) / 3);
            ryuu.heat((dark + 0.20F * charge + 0.65F * shot) * (1 - 0.52F * lee), (0.30F + 0.35F * charge + 0.35F * shot) * (1 - 0.6F * lee));
            ryuu.body.follow(p, d.time()).dying(CoreCurve.smooth((age - BAKU + 1) / 10)).draw(d);
            if (age > BAKU + 5) return;
            for (String n : new String[]{"eye_r", "eye_l"}) {
                Vec3 q = ryuu.head.at(n);
                if (q == null) continue;
                float tw = 0.8F + 0.2F * Mth.sin(age * 1.7F);
                d.billboard(glow.alpha(0.55F), q, b.k * 1.3F, 0);
                d.billboard(eye.alpha(0.6F + 0.4F * charge), q, b.k * (1.5F + 1.2F * charge + 2 * shot) * tw, 12);
            }
            Vec3 throat = ryuu.head.at("throat"), mouth = ryuu.head.at("mouth");
            if (throat != null && charge + shot > 0) {
                d.billboard(glow.alpha(CoreCurve.clamp(charge + shot)), throat, b.k * (1.2F + 1.6F * charge), 0);
                d.light(mouth, 16 * b.k, FIRE, 1 + 4 * (charge + shot));
            }
            MOUTH.put(c, mouth);
        });
        // 胴からこぼれる火の粉
        c.after(RYUU + 4, () -> c.every(BAKU + 8 - RYUU, i -> {
            if (i % 2 != 0 && i < BAKU - RYUU) return;
            float at = c.rand(0, Math.max(1, ryuu.body.shown()));
            Vec3 q = ryuu.body.at(at);
            if (q == null) return;
            c.emit("fire_ember").ramp(HiryuusouFx.HONO).glow(1).bloom(0.9F).at(q).sphere(ryuu.body.radiusAt(at) * 1.1F, 1).outward().speed(0.03F, 0.14F).gravity(0.004F).turbulence(0.014F, 0.5F).drag(0.96F).life(20, 46).size(0.08F, 0.26F).sizeCurve(Curve.SHRINK).rotation(0, 360).burst(i < BAKU - RYUU ? 5 : 26);
        }));
    }

    /** 龍の口の場所。描いた直後の物を、珠と光が読む */
    private static final java.util.Map<FxContext, Vec3> MOUTH = new java.util.WeakHashMap<>();

    private static Vec3 mouth(FxContext c, Ba b) {
        Vec3 m = MOUTH.get(c);
        return (m == null ? b.head.add(b.aim.scale(6 * b.k)) : m).add(b.aim.scale(2.4 * b.k));
    }

    // ------------------------------------------------------------ 溜め: 紅の珠と白い珠

    private static void pearls(FxContext c, Ba b) {
        int n = 62, seed = c.raw.seed() & 1023, len = HANATSU - TAMA;
        FxRamp red = FxRamp.stops(0F, 0x2A0208, 0.35F, 0x9A0C16, 0.62F, 0xE8241C, 0.85F, 0xFF8A4A, 1F, 0xFFF0D0), white = FxRamp.stops(0F, 0xE0501C, 0.35F, 0xFFB050, 0.65F, 0xFFF0C8, 1F, 0xFFFFFF);
        FxStyle bead = FxStyle.disc().ramp(red).glow(0.15F).bloom(0.5F).soft(0), spot = FxStyle.glow().ramp(red).heat(1.6F).glow(1).bloom(0.6F).soft(0), ball = FxStyle.disc().ramp(white).glow(0.9F).bloom(1.3F).soft(0), halo = FxStyle.glow().ramp(HiryuusouFx.HONO).glow(1).bloom(1).soft(0), rays = FxStyle.spokes(22, 0.22F, 0.9F).ramp(HiryuusouFx.KIN).glow(1).bloom(0.8F).soft(0), ring = FxStyle.brushRing(0.86F, 0.07F).ramp(HiryuusouFx.HONO).glow(0.6F).bloom(0.8F).soft(0),
            tail = FxStyle.strip().ramp(red).heat(0.9F).bloom(0.7F).soft(0);
        c.draw(TAMA - 2, len + 3, (d, t, age) -> {
            Vec3 m = mouth(c, b);
            float full = CoreCurve.smooth((age - 5) / 13), tight = CoreCurve.smooth((age - (len - 5)) / 6), size = b.k * (0.25F + 2.35F * full) * (1 - 0.66F * tight), beat = 1 + 0.05F * Mth.sin(age * 2.6F);
            for (int i = 0; i < n; i++) {
                float born = 1 + (len - 9) * i / n, u = (age - born) / (6.5F + 3 * hash(seed + i)), v = hash(seed + i * 3 + 1), w = hash(seed + i * 5 + 2);
                if (u <= 0 || u >= 1) continue;
                float left = (1 - u) * (1 - 0.35F * u), an = i * 2.39996F + u * 1.7F * (i % 2 == 0 ? 1 : -1), el = (v - 0.5F) * 2.4F, far = b.k * (6 + 9 * w) * left;
                Vec3 dir = new Vec3(Math.cos(an) * Math.cos(el), Math.sin(el), Math.sin(an) * Math.cos(el)), p = m.add(dir.scale(far)), back = m.add(dir.scale(far + b.k * 1.6 * u));
                float s = b.k * (0.16F + 0.24F * v) * CoreCurve.smooth(u * 5) * (0.55F + 0.45F * left);
                d.beam(tail.alpha(0.6F), p, back, s * 0.5F);
                d.billboard(bead.heat(0.52F + 0.2F * w), p, s, 0);
                d.billboard(spot, p.add(d.right().scale(-s * 0.3)).add(d.up().scale(s * 0.3)), s * 0.7F, 0);
            }
            if (size <= 0) return;
            d.billboard(halo.alpha(0.5F + 0.3F * full).heat(0.9F), m, size * 3.4F + b.k * 1.2F, 0);
            d.billboard(rays.turn(age * 0.03F).alpha(0.7F * full), m, size * 3.6F * beat, age * 3);
            for (int i = 0; i < 2; i++) {
                float q = (age * 0.11F + i * 0.5F) % 1;
                d.billboard(ring.brush(1, i * 0.4F).alpha(full * q * (1 - tight)), m, b.k * (7.5F * (1 - q) + 1.5F), i * 90 + age * 5);
            }
            d.billboard(ball.heat(0.82F + 0.5F * tight), m, size * beat, 0);
            d.warpLens(m, size * 2.6F, 0.10F * full);
            d.light(m, 26 * b.k, GOLD, 1 + 4 * full);
        });
        c.after(TAMA + 1, () -> Bakuen.suu(c, () -> mouth(c, b), 13 * b.k, len - 4, Bakuen.KAEN));
    }

    /** 白い珠が一直線に的を射る */
    private static void shot(FxContext c, Ba b) {
        FxStyle core = FxStyle.strip().ramp(HiryuusouFx.KIN).heat(1.8F).glow(1).bloom(1.4F).soft(0), sheath = FxStyle.tile("flame", "flow").uvA(3, 1).scrollA(-0.20F, 0).uvB(4, 1).scrollB(-0.14F, 0).ramp(HiryuusouFx.HONO).glow(0.5F).bloom(0.9F).edge(0.06F, 0.36F).edgeSoft(0.14F).soft(0), ball = FxStyle.glow().ramp(HiryuusouFx.KIN).heat(1.5F).glow(1).bloom(1.4F).soft(0), ring = FxStyle.ring(0.84F, 0.10F).ramp(HiryuusouFx.HONO).glow(0.8F).bloom(1).soft(0);
        Vec3[] from = new Vec3[1];
        c.draw(HANATSU, 11, (d, t, age) -> {
            if (from[0] == null) from[0] = mouth(c, b);
            Vec3 z = b.at.add(0, 0.8, 0), m = from[0];
            float u = CoreCurve.clamp((age + 0.5F) / 3.6F), fade = CoreCurve.smooth((age - 3) / 8);
            Vec3 tip = m.lerp(z, u), end = m.lerp(z, 0.75F * fade);
            d.beam(sheath.heat(1.1F - 0.5F * fade).erode(fade), end, tip, b.k * 1.5F * (1 - 0.6F * fade));
            d.beam(core.alpha(1 - fade), end, tip, b.k * 0.62F * (1 - fade));
            if (u < 1) d.billboard(ball, tip, b.k * 3.2F, 0);
            for (int i = 0; i < 3; i++) {
                float q = CoreCurve.clamp((age - i * 0.9F) / 6);
                if (q > 0 && q < 1) d.push().at(m.lerp(z, 0.05 + 0.14 * i)).face(b.aim).quad(ring.alpha((1 - q) * 0.9F), b.k * (1.5F + 5 * CoreCurve.out(q)), b.k * (1.5F + 5 * CoreCurve.out(q))).pop();
            }
            d.light(tip, 30 * b.k, GOLD, 5 * (1 - fade));
        });
        c.after(HANATSU, () -> {
            FxScreen.shake(0.6F, 8, b.head, 70);
            HiryuusouFx.sparks(c, mouth(c, b), b.aim, 40, 3.2F * b.k);
        });
    }

    // ------------------------------------------------------------ 爆発

    private static void baku(FxContext c) {
        float r = 14 * c.scale;
        Vec3 at = c.pos, f = c.dir;
        Bakuen.saku(c, at.add(0, r * 0.03, 0), r, Bakuen.KAEN, false); // 殻の裾が目の高さに浮かないように、地面へ沈める
        FxScreen.shake(1.3F, 22, at, 90);
        FxScreen.chroma(0.6F * FxScreen.near(at, 60), 6);
        Stage.shine(() -> at.add(0, r * 0.7, 0), 90, 0xFF9A48, 1.0F, 1, 34, 28);
        Stage.bloom(c, () -> at.add(0, r * 0.5, 0), 110, 0xFFD890, 0.6F, 1, 8, 20);
        HirinFx.ring(c, at.add(0, 0.1, 0), r * 1.5F, 18, 2.2F, 2);
        gust(c, at, r);
        tears(c, at, r, 22);
        HirinFx.smolder(c, at.add(0, 0.05, 0), r * 0.92F, 14, 84);
        scales(c, at, r);
        // 焼け跡から昇り続ける熱
        c.emit("fire_ember").ramp(HiryuusouFx.HONO).glow(1).bloom(0.9F).at(at.add(0, 1, 0)).ring(r * 0.55F, r * 0.45F).upward(24).speed(0.08F, 0.34F).gravity(-0.003F).turbulence(0.016F, 0.5F).drag(0.97F).life(36, 90).size(0.08F, 0.30F).sizeCurve(Curve.SHRINK).rotation(0, 360).after(6).rate(3.4F, 50);
        c.decal(FxStyle.brushRing(0.70F, 0.42F).brush(1, 0.3F).ramp(FxRamp.stops(0F, 0x080405, 1F, 0x2A0E0A)).glow(0).bloom(0).alpha(0.8F), at, r * 1.15F, c.rand(0, 360), 200);
    }

    private static void ren(FxContext c) {
        float r = 6.6F * c.scale;
        Bakuen.saku(c, c.pos.add(0, r * 0.06, 0), r, Bakuen.KAEN, false);
        tears(c, c.pos, r, 9);
        FxScreen.shake(0.6F, 12, c.pos, 60);
        Stage.shine(() -> c.pos.add(0, r * 0.7, 0), 60, 0xFF8A3C, 0.6F, 1, 8, 14);
        HirinFx.ring(c, c.pos.add(0, 0.1, 0), r * 1.35F, 13, 1.4F, 1);
    }

    private static final FxRamp YOKUN = FxRamp.stops(0F, 0x2A1018, 0.30F, 0x54202A, 0.55F, 0x963A2C, 0.78F, 0xE07038, 1F, 0xFFD088);

    /** 余韻の煙: 柱を作らず、左右へ千切れて流れる長い筋。下の縁だけ火の色が残る */
    private static void tears(FxContext c, Vec3 at, float r, int n) {
        FxStyle s = FxStyle.tile("smoke", "noise").uvA(1.3F, 0.55F).scrollA(-0.012F, 0.004F).uvB(1.7F, 0.9F).scrollB(-0.02F, 0.006F).warp(0.45F).ramp(YOKUN).glow(0.08F).bloom(0.3F).edge(0.32F, 0.46F).edgeSoft(0.55F).soft(1.5F);
        // 地をなめて左右へ逃げる、ぼろぼろの煙
        for (int k = -1; k <= 1; k += 2) c.emit("smoke_trail").ramp(YOKUN).glow(0.06F).bloom(0.2F).lit(0.2F).soft(1.4F).at(at.add(0, r * 0.30, 0).add(new Vec3(-c.dir.z, 0, c.dir.x).scale(k * r * 0.3))).box(r * 0.35F, r * 0.26F, r * 0.35F).dir(new Vec3(-c.dir.z, 0.16 * k, c.dir.x).scale(k), 13).speed(r * 0.030F, r * 0.085F).drag(0.945F).gravity(-0.0012F).turbulence(0.010F, 0.35F).life(34, 78).size(r * 0.13F, r * 0.30F).sizeCurve(Curve.of(0, 0.5F, 0.3F, 1, 1, 1.5F)).heat(Curve.of(0, 1.05F, 0.2F, 0.72F, 0.5F, 0.42F, 1, 0.22F)).erode(Curve.of(0, 0.10F, 0.4F, 0.26F, 1, 1)).alpha(0.9F, Curve.HOLD_FADE).rotation(-50, 50).after(7).burst(n);
        Vec3 f = c.dir, side = new Vec3(-f.z, 0, f.x);
        int seed = c.raw.seed() & 1023;
        c.draw(9, 74, (d, t, age) -> {
            for (int i = 0; i < n; i++) {
                float h = hash(seed + i * 3), q = hash(seed + i * 5 + 1), w = hash(seed + i * 7 + 2), u = (age - 9 * w) / (38 + 26 * q);
                if (u <= 0 || u >= 1) continue;
                int lr = i % 2 == 0 ? 1 : -1;
                double go = r * (0.15 + 0.55 * h + (0.9 + 0.8 * q) * CoreCurve.out(u)), len = r * (0.35 + 0.75 * w) * (0.5 + 0.9 * u), y = r * (0.12 + 0.85 * q * (0.6 + 0.4 * h)) + r * 0.22 * u, dep = r * (h - 0.4) * 1.2;
                FxPath p = new FxPath();
                for (int j = 0; j <= 9; j++) {
                    double k = j / 9.0, x = go - len * k;
                    p.add(at.add(side.scale(x * lr)).add(f.scale(dep + 0.10 * r * Math.sin(k * 3 + i))).add(0, y - r * 0.16 * k * k * (1 - u) + 0.05 * r * Math.sin(k * 5 + age * 0.07 + i * 1.7), 0), r * (0.05F + 0.09F * w) * (0.55F + 0.9F * u) * (0.35F + Mth.sin((float) k * Mth.PI) * 0.9F));
                }
                d.ribbon(s.heat(1.05F - 0.70F * CoreCurve.out(u * 1.2F)).erode(0.12F + 0.88F * CoreCurve.smooth((u - 0.25F) / 0.75F)).alpha(CoreCurve.smooth(u * 9)), p);
            }
        });
    }

    /** 龍の鱗が火の粉になって、ゆっくり舞い降りる */
    private static void scales(FxContext c, Vec3 at, float r) {
        Vec3 up = at.add(0, r * 0.95, 0).subtract(c.dir.scale(r * 0.5));
        c.emit("fire_ember").ramp(HiryuusouFx.HONO).glow(1).bloom(0.8F).at(up).box(r * 1.5F, r * 0.35F, r * 1.2F).upward(180).speed(0.01F, 0.08F).gravity(0.0075F).turbulence(0.018F, 0.4F).drag(0.955F).life(46, 96).size(0.10F, 0.27F).alpha(Curve.HOLD_FADE).rotation(0, 360).after(8).rate(4.5F, 42);
        c.emit("fire_ember").ramp(HiryuusouFx.KIN).glow(1).bloom(1).at(up).box(r * 1.4F, r * 0.3F, r * 1.1F).upward(180).speed(0.01F, 0.06F).gravity(0.0055F).turbulence(0.016F, 0.4F).drag(0.96F).life(50, 100).size(0.05F, 0.13F).alpha(Curve.HOLD_FADE).rotation(0, 360).after(14).rate(3F, 40);
    }

    /** 術者へ届く爆風: 砂と火の粉と草の切れ端が、足もとを走り抜ける */
    private static void gust(FxContext c, Vec3 at, float r) {
        Vec3 back = c.dir.scale(-1);
        for (int i = 0; i < 3; i++) {
            c.emit(FxStyle.spark()).ramp(HiryuusouFx.HONO).glow(1).bloom(1).at(at.add(back.scale(r * 0.8)).add(0, 2, 0)).box(9, 2, 2).dir(back, 14).speed(0.6F, 1.5F).gravity(0.004F).drag(0.965F).life(16, 34).size(0.03F, 0.09F).streak(2.2F).after(4 + i * 8).burst(26);
            c.emit("dust_kick").ramp(c.dustRamp(at.add(back.scale(r)))).matte().at(at.add(back.scale(r * 0.8)).add(0, 0.4, 0)).box(9, 0.3F, 1.5F).dir(back, 16).speed(0.4F, 1.0F).drag(0.95F).life(14, 28).size(0.5F, 1.2F).erode(Curve.of(0, 0, 0.4F, 0.15F, 1, 1)).after(3 + i * 9).burst(10);
        }
    }

    // ------------------------------------------------------------ 余韻: 落ちて来る槍

    private static void fall(FxContext c, Ba b, Entity e) {
        FxModel spear = new FxModel("item/hiryuusou");
        Vec3 fwd = c.dir.multiply(1, 0, 1).normalize(), right = new Vec3(-fwd.z, 0, fwd.x), down = new Vec3(0.02, -1, 0.03).normalize();
        double u16 = 0.9375 / 16;
        c.draw(OCHI - 8, NUKU + 1 - OCHI + 8, (d, t, age) -> {
            if (!(e instanceof LivingEntity l) || !HiryuusouFx.away(l)) return;
            Vec3 at = e.getPosition(d.partial());
            // 抜く手の高さに柄が来る（player/hiryuu_tenshou の 177）。一人称では右手の前
            Vec3 grip;
            if (HiryuusouFx.eye(c)) {
                Vec3 look = l.getViewVector(d.partial()).multiply(1, 0, 1).normalize(), side = new Vec3(-look.z, 0, look.x);
                grip = at.add(0, 1.62 - 6.4 / 16, 0).add(look.scale(13.0 / 16)).add(side.scale(9.8 / 16));
            } else grip = at.add(right.scale(-12.0 * u16)).add(0, 26 * u16, 0).add(fwd.scale(1.6 * u16));
            float u = CoreCurve.clamp(age / 8), left = 1 - u;
            float shake = age > 8 ? (float) (Math.exp(-(age - 8) * 0.30) * Math.sin((age - 8) * 2.2) * 0.09) : 0;
            HiryuusouFx.spear(d, spear, grip.add(0, left * 22 * b.k, 0).add(fwd.scale(left * 1.2)), down.add(right.scale(shake)).normalize(), 0.9375F, 0.5F * left);
            if (u < 1) d.light(grip.add(0, left * 22 * b.k, 0), 6, GOLD, 1.4F);
        });
        c.after(OCHI, () -> {
            if (!(e instanceof LivingEntity l) || !HiryuusouFx.away(l)) return;
            Vec3 p = HiryuusouFx.eye(c) ? e.position().add(l.getForward().scale(0.8)) : e.position().add(right.scale(-12 * u16));
            c.emit("dust_kick").ramp(c.dustRamp(p)).matte().at(p.add(0, 0.1, 0)).ring(0.2F, 0.2F).outward().speed(0.05F, 0.16F).drag(0.86F).life(10, 20).size(0.2F, 0.45F).burst(7);
            HiryuusouFx.sparks(c, p.add(0, 0.2, 0), new Vec3(0, 1, 0), 14, 0.8F);
            c.debris(p.add(0, 0.1, 0), new Vec3(0, 1, 0), 0.6F, 0.22F, 7, 0.08F);
            FxScreen.shake(0.22F, 5, p, 10);
        });
        // 金の粒が降る
        c.after(YOIN - 8, () -> {
            Stage.shine(() -> b.at.add(0, 6, 0), 46, 0xFFA050, 0.55F, 8, 26, 26);
            c.emit("fire_ember").ramp(HiryuusouFx.KIN).glow(1).bloom(1).at(b.me.add(0, 5, 0)).box(9, 4, 9).upward(180).speed(0.01F, 0.04F).gravity(0.0014F).turbulence(0.008F, 0.5F).drag(0.98F).life(50, 110).size(0.03F, 0.09F).alpha(Curve.BELL).rotation(0, 360).burst(70);
        });
    }

    // ------------------------------------------------------------ カット割り

    private static void cuts(LivingEntity e, FxContext c, Ba b) {
        CutList l = CutList.of(e, JutsuRank.S);
        float k = b.k;
        // 合図: 正面の低い所。頭上の槍と空
        l.cut(17).from(l.me(1.9, 0.35, 4.3)).to(l.me(0.9, 0.25, 3.5)).look(l.me(0, 2.0, 0)).lookTo(l.me(0, 1.75, 0)).roll(-5, 1).fov(0.04F, -0.06F);
        // 開く: 真後ろ。横一文字の槍と、流れる炎の筋
        l.cut(9).from(l.me(0, 1.45, -4.6)).to(l.me(0, 1.35, -3.9)).look(l.me(0, 1.5, 4)).fov(-0.04F, -0.10F).ease(CutList::linear);
        // 投げる: 斜め後ろの足もとから。反った体と、天へ抜ける槍
        l.cut(5).from(l.me(2.5, 0.35, -3.3)).to(l.me(2.2, 0.25, -3.6)).look(l.me(0.1, 1.7, 0.3)).lookTo(l.me(0.2, 3.3, 0.9)).roll(5, -3).fov(0.06F, 0.24F);
        // 天: 三重の輪
        l.cut(RYUU - WA - 1).from(CutList.at(b.p(1.6, 14.5, 1.5))).to(CutList.at(b.p(-2, 8.5, -1.5))).look(CutList.at(b.sky.add(0, -1 * k, 0))).lookTo(CutList.at(b.sky)).roll(-10, 8).fov(0.0F, 0.06F).ease(CutList::linear).free();
        // 主役: 術者の後ろから見上げる。胴と後ろ脚が頭上を渡り、頭は右から
        l.cut(TAMA - RYUU).from(l.me(-1.0, 0.45, -3.4)).to(l.me(-1.5, 0.40, -4.4)).look(CutList.at(b.p(-1, 19, 1))).lookTo(CutList.at(b.p(8, 10, 12))).roll(-3, 3).fov(0.26F, 0.22F).ease(CutList::inOut);
        // 溜め: 横顔
        Vec3 side = b.side, jaw = b.jaw;
        l.cut(HANATSU + 2 - TAMA).from(CutList.at(jaw.add(side.scale(19 * k)).add(b.aim.scale(5 * k)).add(0, -2.5 * k, 0))).to(CutList.at(jaw.add(side.scale(13.5 * k)).add(b.aim.scale(7 * k)).add(0, -3.4 * k, 0))).look(CutList.at(jaw.add(0, 1.2 * k, 0))).lookTo(CutList.at(jaw.add(b.aim.scale(1.5 * k)).add(0, 0.4 * k, 0))).roll(5, -3).fov(0.02F, -0.10F).ease(CutList::linear).free();
        // 放つ: 的の背中ごしに、射て来る龍を仰ぐ
        l.cut(BAKU - HANATSU - 2).from(l.aim(b.at, -4.5 * b.s, 0.8, -6.5 * b.s)).to(l.aim(b.at, -5 * b.s, 0.7, -7.2 * b.s)).look(CutList.at(b.at.add(0, 2, 0).lerp(b.head, 0.42))).fov(0.20F, 0.26F).roll(-6, -4).free();
        // 爆発: 背を向けた術者の正面。爆炎を背に、腕を組む
        l.cut(YOIN - BAKU).from(l.me(0.9, 0.55, -3.0)).to(l.me(-0.5, 0.75, -4.5)).look(l.me(0, 1.75, 0.6)).lookTo(l.me(0, 2.2, 2)).roll(-4, 1).fov(0.18F, 0.06F).ease(CutList::linear);
        l.out(18);
        // 一人称: 槍の輪を仰ぐ → 天の輪 → 頭上を渡る龍を追う → 顎の前の珠 → 的 → 爆風 → 傍らの槍
        l.gaze(2, 8, () -> b.p(0, 9, 10), 0.55F).gaze(15, 3, () -> b.p(0, 3, 14), 0.5F).gaze(27, 6, () -> b.sky, 0.90F, -3, 0).gaze(RYUU, 5, () -> b.p(-0.5, 21, 2), 0.88F, 3, 0).gaze(RYUU + 9, 18, () -> b.head, 0.92F, -4, 0)
            .gaze(TAMA + 4, 16, () -> b.head.add(b.aim.scale(8 * k)), 0.92F, 0, -0.2F).gaze(HANATSU, 3, () -> b.at.add(0, 3 * b.s, 0), 0.85F).gaze(BAKU, 4, () -> b.at.add(0, 6 * b.s, 0), 0.7F, 4, 1.4F).gaze(BAKU + 22, 16, () -> b.at.add(0, 5 * b.s, 0), 0.4F).gaze(YOIN, 14, null, 0);
        l.play();
    }
}
