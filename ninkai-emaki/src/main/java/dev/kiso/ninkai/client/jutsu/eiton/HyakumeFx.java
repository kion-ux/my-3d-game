package dev.kiso.ninkai.client.jutsu.eiton;

import static dev.kiso.ninkai.jutsu.pack.eiton.Hyakume.*;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * 百目の見た目。
 * 題: 古い紙の色に褪せた世界へ墨がにじみ、その墨に百の目が開く。
 * 目は三枚重ね（白目・瞳・墨のまぶた）。瞳は毎フレーム、いちばん近い敵の方へ寄る。
 */
final class HyakumeFx {
    /** 褪せた紙の空に、墨の雲 / 目を閉じた真の闇 */
    private static final SkyTone KAMI = SkyTone.of(0x9C8B6C, 0xC4B088, 0xE8D8AE).cloud(0.78F, 0x231D2A, 0xD9C59A).swirl(0.35F).glow(0xF6E8C0, 0.25F).land(0xDCCBA0, 0.62F, 0.18F).dim(0.30F);
    private static final SkyTone YAMI = SkyTone.of(0x020104, 0x030206, 0x06040A).cloud(0.20F, 0x010103, 0x0A0812).glow(0, 0F).land(0x4A3A50, 0.9F, 0.04F).dim(0.90F);
    private static final dev.kiso.ninkai.client.fx.stage.Kage MABATAKI = dev.kiso.ninkai.client.fx.stage.Kage.of(0xEBDDB8, 0x08060E, 0xC8381E, 2).then(0x0A0710, 0xEBDDB8, 0xFFFFFF, 1);
    static final FxRamp SUMI = FxRamp.stops(0F, 0x05040A, 0.18F, 0x0E0A16, 0.34F, 0x2B2138, 0.50F, 0x9A4A3E, 0.66F, 0xD9C6A4, 0.84F, 0xF3E9CF, 1F, 0xFFFBEE);
    /** 瞳: 朱・黄土・緑青・藍・灰 */
    private static final FxRamp[] IRO = {hitomi(0x5A1408, 0xD8481C, 0xFFB060), hitomi(0x4E380A, 0xCC9826, 0xFFE28A), hitomi(0x0A3A3C, 0x3AA088, 0xB4F0D0), hitomi(0x101E58, 0x3C66C8, 0xB0D0FF), hitomi(0x2C2A34, 0x8C8898, 0xE6E2EC)};
    private static final FxRamp SHIZUKU = FxRamp.stops(0F, 0x040308, 0.5F, 0x0B0814, 0.8F, 0x241B36, 1F, 0x6A5488);
    /** 目が針を放った時刻（見ひらいて戻す） */
    private static final float[] UTSU = new float[KAZU];

    private HyakumeFx() {}

    private static FxRamp hitomi(int a, int b, int c) {
        return FxRamp.stops(0F, 0x050409, 0.14F, 0x0E0A12, 0.34F, a, 0.62F, b, 0.86F, c, 1F, 0xFFFFFF);
    }

    static void register() {
        FxRegistry.register("eiton/hyakume/yami", HyakumeFx::yami);
        FxRegistry.register("eiton/hyakume/hari", HyakumeFx::hari);
        FxRegistry.register("eiton/hyakume/oome", HyakumeFx::oome);
    }

    static float hash(int n) {
        return Mth.frac(Mth.sin(n * 12.9898F) * 43758.547F);
    }

    static Vec3 chi(FxContext c, Vec3 p, double y) {
        HitResult h = c.level.clip(new ClipContext(new Vec3(p.x, y + 3, p.z), new Vec3(p.x, y - 9, p.z), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, CollisionContext.empty()));
        return new Vec3(p.x, h.getType() == HitResult.Type.MISS ? y : h.getLocation().y, p.z);
    }

    private static Vec3 cam() {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
    }

    private static boolean ikiteru(FxContext c) {
        return c.entity() != null && c.entity().isAlive() && !c.entity().isRemoved();
    }

    // ------------------------------------------------------------ 目ひとつ

    /** 三枚重ねの目 */
    private static final class Me {
        final FxStyle shiro, hitomi, futa;

        Me(boolean oo) {
            String n = oo ? "hyakume_ookii_" : "hyakume_";
            shiro = FxStyle.sprite(n + "shiro").ramp(SUMI).glow(0.10F).bloom(0.08F).lit(0).soft(0);
            hitomi = FxStyle.sprite(n + "hitomi").ramp(IRO[0]).glow(0.35F).bloom(0.25F).lit(0).soft(0);
            futa = FxStyle.sprite(n + "futa").ramp(SUMI).glow(0).bloom(0).lit(0).soft(0);
        }

        /** 宙の目。カメラを向き、瞳だけが miru を追う */
        void chuu(FxDraw d, Vec3 p, float s, int i, float hiraki, float rot, Vec3 miru) {
            int f = Math.round(Mth.clamp(hiraki, 0, 1.15F) * 6);
            if (f > 0) {
                Vec3 v = miru.subtract(p).normalize();
                double x = Mth.clamp(v.dot(d.right()) * 1.25, -1, 1) * 0.30, y = Mth.clamp(v.dot(d.up()) * 1.25, -1, 1) * 0.13;
                d.billboard(shiro.bias(0), p, s * 0.80F, rot);
                d.billboard(hitomi.ramp(IRO[(int) (hash(i + 71) * 4.99F)]).frame((int) (hash(i + 5) * 5.99F)).bias(0.03F), p.add(d.right().scale(x * s)).add(d.up().scale((y - 0.01) * s)), s * 0.40F, 0);
            }
            d.billboard(futa.frame(Math.min(7, f)).bias(0.06F), p, s, rot);
        }

        /** 地に開いた目 */
        void ji(FxDraw d, Vec3 p, float s, int i, float hiraki, float yaw, Vec3 miru) {
            int f = Math.round(Mth.clamp(hiraki, 0, 1.15F) * 6);
            if (f > 0) {
                Vec3 v = miru.subtract(p).multiply(1, 0, 1);
                v = v.lengthSqr() < 0.01 ? Vec3.ZERO : v.normalize().scale(Math.min(1, v.length() * 0.4) * 0.17 * s);
                d.decal(shiro.bias(0), p, s * 0.80F, yaw, 1.4F);
                d.decal(hitomi.ramp(IRO[(int) (hash(i + 71) * 4.99F)]).frame((int) (hash(i + 5) * 5.99F)).bias(0.03F), p.add(v), s * 0.40F, yaw, 1.4F);
            }
            d.decal(futa.frame(Math.min(7, f)).bias(0.06F), p, s, yaw, 1.4F);
        }
    }

    /** 開き具合。ばらばらに瞬く */
    private static float hiraki(int i, float now, float open) {
        float in = CoreCurve.back((now - open) / 4.5F), out = CoreCurve.smooth((now - TOJIRU - 5 * hash(i + 3)) / 3.5F), per = 46 + 50 * hash(i + 11), ph = (now + 90 * hash(i + 23)) % per;
        float blink = now < open + 9 ? 1 : ph < 2 ? 1 - ph / 2 : ph < 5 ? (ph - 2) / 3 : 1, fire = 0.16F * CoreCurve.clamp(1 - (FxEngine.ticks() - UTSU[i]) / 7F);
        return in <= 0 ? 0 : Math.min(in, 1.05F) * blink * (1 - out) * (0.84F + 0.16F * hash(i + 31)) + fire * (1 - out);
    }

    // ------------------------------------------------------------ 闇と百の目

    private static void yami(FxContext c) {
        if (!(c.entity() instanceof LivingEntity me)) return;
        Vec3 at = c.target, f0 = at.subtract(c.pos).multiply(1, 0, 1), f = f0.lengthSqr() < 1 ? c.dir.multiply(1, 0, 1).normalize() : f0.normalize(), r = new Vec3(-f.z, 0, f.x);
        Vec3 te = f.scale(-1);
        java.util.Arrays.fill(UTSU, -99);
        Stage.sky(at, 90, KAMI, 14, TOJIRU - 14, 6);
        nijimu(c, at);
        List<LivingEntity> teki = new ArrayList<>();
        c.every(OWARI, i -> {
            if (i % 4 != 0) return;
            teki.clear();
            teki.addAll(c.level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(HANKEI + 2, 7, HANKEI + 2), e -> e != me && e.isAlive() && !e.isInvisible()));
            teki.sort(Comparator.comparingDouble(e -> e.distanceToSqr(at)));
        });
        Vec3[] ground = new Vec3[KAZU];
        Me m = new Me(false);
        // 特別な二つ。はじめに開く
        Vec3 saki = at.add(f.scale(4.6)).add(r.scale(-1.7)).add(0, 3.5, 0), tsugi = at.add(f.scale(3.4)).add(r.scale(3.4)).add(0, 1.7, 0);
        c.draw(HITOTSU - 4, TOJIRU + 12 - HITOTSU + 4, (d, t, age) -> {
            float now = age + HITOTSU - 4;
            if (!ikiteru(c)) return;
            Vec3 miru = teki.isEmpty() ? me.getEyePosition(d.partial()) : null;
            for (int i = 0; i < KAZU; i++) {
                float open = i == 1 ? HITOTSU : i == 2 ? FUTATSU : HYAKU + 4.5F * hash(i + 41), here = CoreCurve.clamp((now - open + 5) / 5), gone = CoreCurve.smooth((now - TOJIRU - 5) / 6);
                if (here <= 0 || gone >= 1) continue;
                Vec3 q = me(i, now, te), p = i == 1 ? saki.lerp(at.add(0, 2.4, 0), 1 - yoru(now)) : i == 2 ? tsugi.lerp(at.add(0, 1.4, 0), 1 - yoru(now)) : at.add(q);
                Vec3 mi = miru;
                if (mi == null) {
                    LivingEntity e = teki.get(0);
                    double best = 1e9;
                    for (LivingEntity o : teki) {
                        double k = o.distanceToSqr(p);
                        if (k < best) {
                            best = k;
                            e = o;
                        }
                    }
                    mi = e.getPosition(d.partial()).add(0, e.getBbHeight() * 0.7, 0);
                }
                float s = (i == 1 ? 1.9F : i == 2 ? 1.35F : 0.42F + 0.95F * hash(i + 53) * hash(i + 53) + 0.22F * hash(i + 7)) * (0.35F + 0.65F * CoreCurve.back(here)) * (1 - 0.5F * gone), h = hiraki(i, now, open);
                // 目の前をふさぐ目は、身を縮めてよける
                if (i % 3 != 0) s *= 0.25F + 0.75F * CoreCurve.smooth((float) (p.distanceTo(cam()) - 2.5) / 4.5F);
                if (i % 3 == 0) {
                    if (ground[i] == null || (int) age % 10 == i % 10) ground[i] = chi(c, p, at.y);
                    m.ji(d, new Vec3(p.x, ground[i].y, p.z), s * 1.25F, i, h, 360 * hash(i + 61), mi);
                } else m.chuu(d, p, s, i, h, 26 * (hash(i + 67) - 0.5F), mi);
            }
        });
        c.after(HITOTSU, () -> NkSounds.play(c.level, saki, "eiton.hyakume.hitotsu", 2.2F, 0.9F));
        c.after(FUTATSU, () -> NkSounds.play(c.level, tsugi, "eiton.hyakume.hitotsu", 2.2F, 1.12F));
        c.after(HYAKU, () -> {
            NkSounds.play(c.level, at.add(0, 2, 0), "eiton.hyakume.hyaku", 3.5F, 1F);
            FxScreen.shake(0.30F, 8, at, 34);
        });
        NkSounds.play(c.level, c.pos, "eiton.hyakume.nijimu", 2.4F, 1F);
        // 見張りの間、鼓動のように低く鳴る。目が寄るほど速い
        for (int t = MIHARU; t < TOJIRU - 4; ) {
            float u = (t - MIHARU) / (float) (TOJIRU - MIHARU);
            c.after(t, () -> {
                if (ikiteru(c)) NkSounds.play(c.level, at, "eiton.hyakume.kodou", 1.4F + u, 0.92F + 0.25F * u);
            });
            t += Math.round(Mth.lerp(u, 24, 11));
        }
        c.after(TOJIRU - 1, () -> {
            if (!ikiteru(c)) return;
            NkSounds.play(c.level, at, "eiton.hyakume.tojiru", 3F, 1F);
            Stage.sky(at, 90, YAMI, 9, MATATAKI - TOJIRU - 4, 20);
        });
        if (c.mine()) {
            Stage.quiet(MIHARU + 20);
            c.after(TOJIRU - 10, () -> Stage.quiet(OWARI - TOJIRU + 8));
        }
        cutsHajime(me, at, f, r);
        c.after(TOJIRU - 10, () -> {
            if (ikiteru(c)) cutsTojiru(me, at, f, r);
        });
    }

    /** 墨がにじむ: 地に広がる墨だまりと、水に落とした墨のように昇る筋 */
    private static void nijimu(FxContext c, Vec3 at) {
        FxStyle ike = FxStyle.sprite("ink_blot").ramp(SHIZUKU).glow(0).bloom(0).lit(0), kemuri = FxStyle.sprite("ink_cloud").ramp(SHIZUKU).glow(0).bloom(0).lit(0).soft(1.2F);
        c.draw(MATATAKI + 6, (d, t, age) -> {
            float gone = !ikiteru(c) ? 1 : CoreCurve.smooth((age - MATATAKI + 4) / 10);
            if (gone >= 1) return;
            for (int k = 0; k < 7; k++) {
                double a = k * 2.39996, rr = k == 0 ? 0 : 7.2;
                float in = CoreCurve.out((age - k * 1.6F) / 26F);
                if (in > 0) d.decal(ike.heat(0.7F).alpha(0.88F).erode(Math.max(0.62F * (1 - in), gone)), at.add(Math.cos(a) * rr, 0, Math.sin(a) * rr), (k == 0 ? 8.6F : 6.0F) * (0.35F + 0.65F * in), k * 57, 4);
            }
        });
        // 立ちのぼる墨の筋。目の後ろに闇の幕を作る
        for (int i = 2; i < TOJIRU - 10; i += i < HYAKU ? 1 : 4) {
            c.after(i, () -> {
                if (!ikiteru(c)) return;
                c.emit("ink_cloud").ramp(SHIZUKU).glow(0).lit(0).at(at.add(0, 0.6, 0)).ring((float) HANKEI * 0.82F, 0.45F).upward(10).speed(0.05F, 0.15F).turbulence(0.012F, 0.35F).drag(0.985F).life(34, 60).size(1.4F, 3.2F).sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 1.25F)).alpha(0.80F, Curve.of(0, 0, 0.2F, 1, 0.7F, 0.8F, 1, 0)).erode(Curve.of(0, 0.1F, 0.5F, 0.2F, 1, 0.95F)).burst(3);
            });
        }
    }

    // ------------------------------------------------------------ 涙の針

    private static void hari(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        int i = Mth.clamp((int) c.param(0, 1), 0, KAZU - 1);
        float t0 = c.param(1, MIHARU);
        UTSU[i] = FxEngine.ticks();
        Vec3 from = c.pos.add(me(i, t0, c.dir)).add(0, -0.25, 0);
        FxStyle sumi = FxStyle.tile("flow", "noise").uvA(1.5F, 1).ramp(SHIZUKU).heat(0.6F).glow(0).bloom(0).lit(0).soft(0).edge(0.02F, 0.10F), fuchi = FxStyle.strip().ramp(SUMI).heat(0.9F).glow(0.35F).bloom(0.3F).soft(0);
        Vec3 ofs = new Vec3(c.rand(-0.15F, 0.15F), e.getBbHeight() * c.rand(0.45F, 0.75F), c.rand(-0.15F, 0.15F));
        NkSounds.play(c.level, from, "eiton.hyakume.hari", 1.4F, 0.9F + 0.2F * c.random.nextFloat());
        c.draw(16, (d, t, age) -> {
            Vec3 to = e.getPosition(d.partial()).add(ofs), v = to.subtract(from).normalize();
            float u = CoreCurve.clamp(age / 3F), sag = CoreCurve.smooth((age - 6) / 9);
            if (sag >= 1) return;
            double len = Math.min(2.6, from.distanceTo(to) * 0.6);
            Vec3 a = from.lerp(to.add(v.scale(0.25)), u * u), b = a.subtract(v.scale(len * (1 - 0.4 * sag))).add(0, -0.5 * sag, 0);
            FxPath p = new FxPath(), q = new FxPath();
            for (int n = 0; n <= 6; n++) {
                float w = n / 6F, wd = 0.15F * Mth.sin(Mth.PI * Math.min(1, 0.12F + w * 0.88F)) * (1 - 0.75F * w * w * w);
                Vec3 z = b.lerp(a, w).add(0, -0.18 * sag * Math.sin(w * Math.PI), 0);
                p.add(z, wd);
                q.add(z, wd * 1.35F);
            }
            d.ribbon(fuchi.alpha(0.55F * (1 - sag)).bias(-0.02F), q);
            d.ribbon(sumi.erode(sag), p);
        });
        c.after(3, () -> {
            Vec3 to = e.position().add(ofs);
            c.emit("ink_splash_" + (1 + i % 5)).ramp(SHIZUKU).heat(0.8F).glow(0).lit(0).at(to).speed(0, 0.02F).life(7, 10).size(0.7F, 1.1F).rotation(0, 360).core().burst(1);
            c.emit("ink_drip").ramp(SHIZUKU).glow(0).lit(0).at(to).dir(to.subtract(from), 42).speed(0.10F, 0.30F).gravity(0.04F).life(10, 20).size(0.08F, 0.20F).streak(1.6F).alpha(Curve.HOLD_FADE).burst(8);
        });
    }

    // ------------------------------------------------------------ 大目

    private static void oome(FxContext c) {
        Vec3 p = c.pos, f = c.dir.multiply(1, 0, 1).normalize(), r = new Vec3(-f.z, 0, f.x);
        Me m = new Me(true);
        int uchi = MATATAKI - OOME;
        Entity mine = c.entity();
        c.draw(34, (d, t, age) -> {
            float in = CoreCurve.clamp(age / 6), shut = CoreCurve.in(CoreCurve.clamp((age - uchi + 3) / 3)), gone = CoreCurve.smooth((age - uchi - 1) / 9);
            if (gone >= 1) return;
            float open = Math.min(CoreCurve.back((age - 2) / 6F), 1.08F) * (1 - shut);
            // はじめは真後ろ。瞬きで、前の者へかぶさる
            Vec3 e = p.add(f.scale(3.6 - 3.4 * shut)).add(0, 2.9 - 0.9 * shut, 0);
            float s = 5.6F * (0.55F + 0.45F * CoreCurve.out(in)) * (1 + 0.10F * shut);
            int k = Math.min(7, Math.round(Math.max(0, open) * 6));
            d.at(e).face(f.scale(-1));
            if (k > 0) {
                maru(d, m.shiro.erode(0).bias(-0.4F), s * 0.80F, 0, 0, 1, s);
                // 瞳はゆっくり下の者を見下ろし、見つけると細くなる
                float yo = -0.13F * CoreCurve.smooth((age - 7) / 5), xo = 0.16F * (1 - CoreCurve.smooth((age - 6) / 4)) * Mth.sin(age * 0.9F);
                maru(d, m.hitomi.ramp(IRO[0]).bias(-0.2F), s * 0.42F, xo * s, yo * s, 1, s);
            }
            maru(d, m.futa.frame(k).erode(Math.max(1 - in, gone)).bias(0), s, 0, 0, 1, s);
            float li = open * (1 - gone);
            d.light(e.subtract(f.scale(1.5)), 11, 0xFFB890, 2.2F * li);
        });
        Stage.shine(() -> p.add(f.scale(4)).add(0, 3.4, 0), 20, 0xFFC8A0, 0.8F, 4, uchi - 4, 4);
        NkSounds.play(c.level, p.add(f.scale(3)), "eiton.hyakume.oome", 4F, 1F);
        c.after(uchi - 3, () -> NkSounds.play(c.level, p, "eiton.hyakume.mabataki", 4F, 1F));
        if (c.mine()) {
            c.after(uchi - 6, () -> Stage.hush(3));
            c.after(uchi - 4, () -> Sakuga.hold(3, 0.06F));
            c.after(uchi, () -> Stage.kage(MABATAKI, () -> p.add(0, 1.6, 0)));
        }
        c.after(uchi, () -> {
            FxScreen.shake(0.75F, 12, p, 44);
            for (int i = 1; i <= 5; i++) {
                c.emit("ink_splash_" + i).ramp(SHIZUKU).heat(0.7F).glow(0).lit(0).at(p.add(0, 1.4, 0)).sphere(2.6F).outward().speed(0.10F, 0.35F).drag(0.86F).life(12, 22).size(1.4F, 3.0F).rotation(0, 360).erode(Curve.of(0, 0, 0.5F, 0.1F, 1, 1)).burst(4);
            }
            c.emit("ink_drip").ramp(SHIZUKU).glow(0).lit(0).at(p.add(0, 2, 0)).sphere(2.4F).upward(60).speed(0.2F, 0.7F).gravity(0.05F).life(16, 32).size(0.14F, 0.42F).streak(1.5F).alpha(Curve.HOLD_FADE).burst(40);
            FxStyle ato = FxStyle.sprite("ink_blot").ramp(SHIZUKU).heat(0.7F).glow(0).bloom(0).lit(0);
            c.draw(46, (d, t, age) -> d.decal(ato.alpha(0.9F).erode(CoreCurve.smooth((t - 0.4F) / 0.6F)), p, 5.2F * CoreCurve.out(age / 5), 33, 3));
        });
        if (mine instanceof LivingEntity me) {
            CutList l = CutList.of(me, JutsuRank.A);
            // 敵の正面、低い所から。真後ろに目が開く
            l.cut(uchi + 3).from(CutList.at(p.subtract(f.scale(6.4)).add(r.scale(1.5)).add(0, 0.7, 0))).to(CutList.at(p.subtract(f.scale(5.0)).add(r.scale(0.9)).add(0, 0.8, 0))).look(CutList.at(p.add(0, 2.1, 0))).lookTo(CutList.at(p.add(0, 2.3, 0))).roll(5, 0).fov(0.10F, 0.02F).free();
            l.cut(17).from(CutList.at(p.subtract(f.scale(8.5)).add(r.scale(-5)).add(0, 3.4, 0))).to(CutList.at(p.subtract(f.scale(10)).add(r.scale(-6)).add(0, 4.2, 0))).look(CutList.at(p.add(0, 1.2, 0))).fov(0.06F, 0.12F).free();
            l.out(8);
            l.gaze(2, 6, () -> p.add(0, 2.4, 0), 0.85F).gaze(uchi, 3, () -> p.add(0, 1.4, 0), 0.8F, 2, 0.5F).gaze(uchi + 8, 10, null, 0);
            l.play();
        }
    }

    /** 丸くふくらんだ面に貼る。(cx, cy) は面の中のずれ、s は半分の幅、big は眼球の大きさ */
    private static void maru(FxDraw d, FxStyle st, float s, float cx, float cy, float open, float big) {
        d.cloth(st, 10, 10, (u, v, n) -> {
            float x = cx + (u * 2 - 1) * s, y = cy + (1 - v * 2) * s, q = (x * x + y * y * 1.8F) / (big * big);
            n.set(-x, y, big * 0.30F * (1 - Math.min(1.4F, q)));
        });
    }

    // ------------------------------------------------------------ カット割り

    private static void cutsHajime(LivingEntity e, Vec3 at, Vec3 f, Vec3 r) {
        CutList l = CutList.of(e, JutsuRank.A);
        int lr = l.side(at, 4, 1, 5);
        // 一: 顔の前で組んだ腕が、ほどける
        l.cut(16).from(l.me(0.7, 1.15, 2.7)).to(l.me(0.4, 1.4, 1.9)).look(l.me(0, 1.5, 0)).roll(-6, 0).fov(0.02F, -0.08F);
        // 二: 敵の肩越し。背後の墨に、一つ、二つ、いっせいに百
        l.cut(20).from(l.aim(at, lr * 2.0, 0.8, 5.2)).to(l.aim(at, lr * 1.3, 1.0, 6.4)).look(CutList.at(at.add(0, 2.3, 0))).lookTo(CutList.at(at.add(0, 2.7, 0))).roll(4, -2).fov(0.02F, 0.22F).free().wipe(Sakuga.Wipe.SUMI, 7, 0x0B0814);
        // 三: 高い所から。すべての瞳が、ひとりを追う
        l.cut(26).from(l.aim(at, -lr * 10, 9.5, 13)).to(l.aim(at, -lr * 5, 12.5, 11.5)).look(CutList.at(at.add(0, 1.0, 0))).fov(0.06F, 0.0F).free().wipe(Sakuga.Wipe.YABURE, 7, 0xE8D8AE);
        l.out(10);
        l.gaze(8, 6, () -> at.add(f.scale(3)).add(0, 3.0, 0), 0.8F, 2, 0).gaze(26, 3, () -> at.add(0, 2.2, 0), 0.85F, 0, 0.35F).gaze(44, 10, null, 0);
        l.play();
    }

    private static void cutsTojiru(LivingEntity e, Vec3 at, Vec3 f, Vec3 r) {
        CutList l = CutList.of(e, JutsuRank.A);
        // 術者が掌で自分の目を閉じる。横顔の向こうに、こちらを見返す百の目
        l.cut(13).from(l.me(1.95, 1.62, -0.75)).to(l.me(1.6, 1.62, -0.45)).look(l.me(0.10, 1.86, 1.05)).roll(4, 1).fov(0.10F, 0.04F);
        // 囲まれた者の足元から。四方の目が、ばらばらに閉じて闇になる
        l.cut(OOME - TOJIRU - 3).from(CutList.at(at.subtract(f.scale(3.4)).add(r.scale(1.6)).add(0, 0.5, 0))).to(CutList.at(at.subtract(f.scale(3.0)).add(r.scale(1.2)).add(0, 0.45, 0))).look(CutList.at(at.add(f.scale(2)).add(0, 3.0, 0))).roll(-5, -2).fov(0.18F, 0.24F).free();
        l.play();
    }
}
