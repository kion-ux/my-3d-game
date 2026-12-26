package dev.kiso.ninkai.client.jutsu.hyoton;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.combat.FrostLayer;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.hyoton.Hyoubaku;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 氷瀑。
 * 題: 砕ける寸前で止まった海。
 * 流れ: 左・右・左と波が立ち、立った順に凍る(1〜22) → 大波が敵を掬って立つ(17〜29) → 裾から頂へ白く凍り、氷柱が伸びる(〜36) → 静止 → 罅(58) → 間 → 瀑布が崩れ落ちる(70) → 雪煙。
 * 見せ場: 張り出した氷の庇の真下から見上げる。氷の中に浮いた敵と、向こうに透ける小さな術者。
 */
final class HyoubakuFx {
    private static final int BIG = Hyoubaku.BIG, KOORU = Hyoubaku.KOORU, KUZURE = Hyoubaku.KUZURE;
    private static final SkyTone UMI = SkyTone.of(0x0C2A38, 0x2C6A7C, 0xA9D6DC).glow(0xE6FBFF, 0.30F).streak(0x8CC4CE, 0.12F).cloud(0.30F, 0x2F5F70, 0xCDEBEF).land(0xBFE0E8, 0.30F, 0.12F).dim(0.10F).haze(0.16F);

    private HyoubakuFx() {}

    static void register() {
        FxRegistry.register("hyoton/hyoubaku/call", HyoubakuFx::call);
    }

    static FxStyle mizu() {
        return FxStyle.tile("nami", "noise").uvA(0.8F, 0.8F).scrollA(0.004F, 0.045F).uvB(1.1F, 1.1F).scrollB(0.003F, 0.02F).warp(0.16F).calm(0.35F).ramp(Koori.ATSUI).heat(0.92F).glow(0).bloom(0).lit(0.15F).edgeSoft(0.10F).soft(0.05F).alpha(0.90F).refract().solid(true);
    }

    static FxStyle taki() {
        return Koori.hada().heat(1.28F).alpha(0.66F);
    }

    private static void call(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        float size = Math.max(0.3F, c.param(0, 1)), high = Hyoubaku.HEIGHT * size;
        int seed = c.raw.seed() & 1023;
        Vec3 f = c.dir.multiply(1, 0, 1).normalize(), right = new Vec3(-f.z, 0, f.x), big = c.target, from = HakuginSekaiFx.ground(c, e.position(), 0.6, 8);
        double reach = big.subtract(from).horizontalDistance();
        boolean one = c.mine() && FxAnchor.firstPerson(e);
        Vec3 sun = right.scale(0.35).add(f.scale(0.75)).add(0, 0.7, 0).normalize();
        Stage.sky(big, 70, UMI, 12, KUZURE - 6, 30).glowAt(big.add(f.scale(60)).add(0, 26, 0));
        Stage.shine(() -> big.add(0, high * 0.5, 0), 40, 0xBFF2F6, 0.45F, 10, KUZURE - 20, 20);
        if (c.mine()) c.after(4, () -> FxScreen.frost(0.25F, KUZURE - 10, 20));

        // 足元: 海が染み出し、霜の筋になって走る
        Koori.hana(c, from.add(f.scale(0.4)), 2.6F, 0, 7, 150);
        for (int i = 0; i < 9; i++) {
            double d = 1.5 + i * reach / 9;
            Koori.hana(c, HakuginSekaiFx.ground(c, from.add(f.scale(d)).add(right.scale((Koori.hash(seed + i) - 0.5) * 3)), 2, 5), 1.6F + 1.2F * Koori.hash(seed + i * 3), 2 + (int) (d * 0.8), 6, 140);
        }
        c.emit("smoke_billow").ramp(Koori.KEMURI).matte().glow(0).soft(1).at(from.add(f.scale(1)).add(0, 0.2, 0)).ring(0.9F, 0.5F).outward().speed(0.10F, 0.24F).lift(0.012F).drag(0.88F).life(14, 24).size(0.6F, 1.3F).sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 1.4F)).alpha(0.7F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.5F, 0.2F, 1, 1)).rotation(0, 360).burst(9);

        for (int i = 0; i < 3; i++) {
            float h = Hyoubaku.HEIGHT * Hyoubaku.HIGH[i] * size;
            Vec3 at = HakuginSekaiFx.ground(c, Hyoubaku.wave(from, f, reach, i, size), 3, 8), in = f.scale(0.72).add(right.scale(i % 2 == 0 ? 0.70 : -0.70)).normalize();
            nami(c, new Nami(1.75F + 0.12F * i, 13, seed + i * 77, 15), at, in, h, Hyoubaku.START[i], 7, 6, KUZURE + 1 - i * 3, seed + i, sun, false, one);
        }
        nami(c, new Nami(Hyoubaku.WIDTH / Hyoubaku.HEIGHT, 26, seed + 400, 46), big, f, high, BIG, 10, KOORU - BIG - 6, KUZURE, seed + 9, sun, true, one);
        // 呑まれた者は、白く塗り潰さず氷の奥に透かして見せる
        c.every(KUZURE + 6, i -> {
            if (i < BIG || i % 4 != 0) return;
            for (LivingEntity t : c.level.getEntitiesOfClass(LivingEntity.class, new AABB(big, big).inflate(high * 1.1, high, high * 1.1), t -> t != e && CombatState.has(t, NkEffects.FROZEN))) FrostLayer.clear(t, 12);
        });
        if (e instanceof LivingEntity who) cuts(c, who, from, big, f, right, high);
    }

    /** ひとつの波の一生: 立つ（行き過ぎて戻る） → 裾から凍る → 氷柱が伸びる → 割れて崩れる */
    private static void nami(FxContext c, Nami n, Vec3 at, Vec3 face, float size, int start, int rise, int freeze, int fall, int seed, Vec3 sun, boolean main, boolean one) {
        FxStyle mizu = mizu(), koori = taki(), yuki = Touba.yuki(), dark = FxStyle.strip().ramp(Koori.ATSUI).heat(0.25F).bloom(0).soft(0).glow(0).bias(0.05F), line = FxStyle.strip().ramp(Koori.SHIMO).heat(1.4F).bloom(1).soft(0).glow(0.75F).bias(0.08F);
        float[][] hibi = n.crack();
        FxPath path = new FxPath();
        Kudake[] ware = new Kudake[2];
        Vec3 side = new Vec3(face.z, 0, -face.x);
        int run = main ? 10 : 5;
        c.draw(start, fall - start + 74, (d, t, raw) -> {
            float age = raw, k = age / rise, now = age + start;
            if (now < fall) {
                float up = k < 1 ? CoreCurve.back(k) : 1 + 0.03F * (float) Math.exp(-(k - 1) * 4) * Mth.cos((k - 1) * 8), curl = CoreCurve.smooth((k - 0.35F) / 0.95F), ice = CoreCurve.clamp((age - rise + 1) / freeze), drip = CoreCurve.back((age - rise - freeze * 0.7F) / (main ? 9 : 6));
                float hot = 1.28F + 0.9F * (float) Math.exp(-Math.max(0, age - rise - freeze) * 0.35) * (ice >= 1 ? 1 : 0), cr = CoreCurve.clamp((now - fall + run + 2) / run);
                n.draw(d, at.add(0, -0.1, 0), face, size, up, curl, ice, drip, age, mizu, koori.heat(hot + 0.25F * cr), yuki, sun, 1.5F);
                if (cr > 0) {
                    trace(path, hibi, at, face, side, size, cr, (main ? 0.030F : 0.02F) * size);
                    d.ribbon(dark, path);
                    trace(path, hibi, at, face, side, size, cr, (main ? 0.014F : 0.01F) * size);
                    d.ribbon(line, path);
                    for (int i = 1; i < hibi.length - 1; i++) {
                        float a = cr * (hibi.length - 1) - i;
                        if (a <= 0) continue;
                        float l = size * (0.08F + 0.16F * Koori.hash(seed + i * 5)) * Math.min(1, a / 2.5F), sg = i % 2 == 0 ? 1 : -1;
                        Vec3 p = world(hibi[i], at, face, side, size), q = p.add(side.scale(sg * l)).add(0, (Koori.hash(seed + i * 9) - 0.6) * l, 0);
                        d.beam(line, p, q, 0.007F * size);
                    }
                    d.light(at.add(0, size * 0.5, 0).add(face.scale(size * 0.4)), size, 0xCFF4FF, 1.4F * cr);
                }
                return;
            }
            float gone = now - fall;
            if (ware[0] == null) {
                n.settle();
                Kudake.Push p = (x, y, z, i, o) -> {
                    float h = Koori.hash(seed + i * 3), q = Koori.hash(seed + i * 7), a = Koori.hash(seed + i * 11);
                    // 庇が先に折れて前へ落ち、腹の柱は膝から崩れる
                    o[0] = (h - 0.5F) * 0.020F + x * 0.012F;
                    o[1] = -0.002F + 0.010F * a;
                    o[2] = 0.006F + 0.026F * q * (0.4F + y);
                    o[3] = (main ? 9F : 4F) * (z > 0.2F ? 0.15F * h : 0.35F + 0.65F * (1 - y)) * (0.7F + 0.3F * a);
                    o[4] = 0.05F + 0.20F * q;
                };
                ware[0] = new Kudake(n.kata, main ? 0.10F : 0.16F, main ? 2600 : 700, seed, p);
                ware[1] = new Kudake(n.yuki, 0.12F, main ? 420 : 120, seed + 1, p);
                ware[0].gravity = ware[1].gravity = 0.040F / size;
                ware[0].floor = ware[1].floor = 0;
                fallen(c, at, face, side, size, main);
            }
            d.at(at.add(0, -0.1, 0)).face(face).scale(size);
            ware[1].draw(d, yuki.erode(CoreCurve.clamp((gone - 26) / 18)), gone, 0, 0, 1, 0, 0);
            ware[0].draw(d, koori.heat(1.4F).erode(CoreCurve.clamp((gone - 40) / 28)), gone, 1, (float) sun.x, (float) sun.y, (float) sun.z, 2.4F);
        });
        // 立つ時: 裾を割って噴く飛沫
        c.after(start, () -> {
            c.emit("smoke_poof").ramp(Koori.KEMURI).matte().glow(0).soft(1.5F).at(at.add(0, 0.2, 0)).box(size * 0.6F, 0.1F, size * 0.3F).dir(new Vec3(0, 1, 0), 34).speed(0.05F * size * 0.4F + 0.05F, 0.10F * size * 0.4F + 0.12F).drag(0.90F).life(14, 26).size(size * 0.10F + 0.2F, size * 0.20F + 0.35F).sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 1.5F)).alpha(0.75F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.5F, 0.25F, 1, 1)).rotation(0, 360).rate(main ? 5 : 3, main ? 7 : 4);
            FxScreen.shake(main ? 0.55F : 0.22F, main ? 12 : 6, at, 40);
        });
        // 頂から千切れる飛沫が、宙で凍って落ちる
        c.after(start + rise - 3, () -> c.emit("ice_shard").ramp(Koori.USUI).glow(0.3F).bloom(0.4F).lit(0).at(at.add(0, size * 0.95, 0).add(face.scale(size * 0.3))).box(size * 0.6F, size * 0.05F, size * 0.1F).dir(face.add(0, 0.6, 0), 40).speed(0.10F, 0.05F * size + 0.12F).gravity(0.030F).drag(0.98F).life(24, 40).size(0.05F, 0.12F + 0.012F * size).spin(-20, 20).rotation(0, 360).pickFrame().rate(main ? 7 : 3, 4));
        c.after(start + rise + freeze, () -> {
            if (main) {
                FxScreen.shake(0.25F, 6, at, 40);
                c.light(FxAnchor.at(at.add(0, size * 0.55, 0)), 22, 0xCFF4FF, 1.6F, 12);
            }
        });
        if (main) {
            // 静止のあいだ: 裾を這う冷気と、ゆっくり舞う粒
            c.emit("mist_loop").ramp(Koori.KEMURI).matte().glow(0).soft(1.2F).at(at.add(face.scale(size * 0.25)).add(0, 0.3, 0)).box(size * 0.6F, 0.15F, size * 0.25F).dir(face, 40).speed(0.02F, 0.05F).drag(0.96F).life(30, 50).size(1.2F, 2.4F).alpha(0.40F, Curve.of(0, 0, 0.25F, 1, 1, 0)).rotation(0, 360).randomStart().after(KOORU).rate(1.6F, KUZURE - KOORU);
            c.emit(FxStyle.flare()).ramp(Koori.SHIMO).glow(1).bloom(1).lit(0).at(at.add(face.scale(size * 0.45)).add(0, size * 0.45, 0)).box(size * 0.7F, size * 0.42F, size * 0.35F).upward(180).speed(0.002F, 0.014F).life(18, 40).size(0.03F, 0.08F).alpha(Curve.BELL).after(KOORU).rate(4, KUZURE - KOORU - 4);
        }
    }

    private static void fallen(FxContext c, Vec3 at, Vec3 face, Vec3 side, float size, boolean main) {
        Koori.kona(c, at.add(0, size * 0.55, 0).add(face.scale(size * 0.3)), new Vec3(0, 1, 0), size * 0.42F, main ? 46 : 14);
        c.after(main ? 6 : 3, () -> Koori.yukikemuri(c, at.add(face.scale(size * 0.30)), size * 0.45F, main ? 18 : 8, 0.03F * size + 0.12F));
        if (!main) return;
        FxScreen.shake(0.75F, 22, at, 50);
        c.after(12, () -> Koori.yukikemuri(c, at.add(face.scale(size * 0.5)), size * 0.38F, 16, 0.5F));
        c.emit("smoke_billow").ramp(Koori.KEMURI).matte().glow(0).soft(2).at(at.add(face.scale(size * 0.35)).add(0, 0.6, 0)).box(size * 0.7F, 0.4F, size * 0.15F).dir(face.add(0, 0.35, 0), 40).speed(0.12F, 0.42F).lift(0.012F).drag(0.91F).life(26, 46).size(1.6F, 3.4F).sizeCurve(Curve.of(0, 0.35F, 0.4F, 1, 1, 1.5F)).heat(Curve.of(0, 1.2F, 1, 0.9F)).alpha(0.75F, Curve.of(0, 0.8F, 0.6F, 0.8F, 1, 0)).erode(Curve.of(0, 0, 0.5F, 0.2F, 1, 1)).rotation(0, 360).after(7).rate(5, 6);
        c.emit(FxStyle.flare()).ramp(Koori.SHIMO).glow(1).bloom(1).lit(0).at(at.add(0, 3, 0)).box(size * 0.8F, 3, size * 0.6F).upward(180).speed(0.004F, 0.02F).gravity(0.0006F).life(30, 60).size(0.03F, 0.08F).alpha(Curve.BELL).after(18).rate(3, 16);
    }

    private static Vec3 world(float[] p, Vec3 at, Vec3 face, Vec3 side, float size) {
        return at.add(side.scale(p[0] * size)).add(face.scale(p[2] * size)).add(0, p[1] * size - 0.1, 0);
    }

    private static void trace(FxPath out, float[][] c, Vec3 at, Vec3 face, Vec3 side, float size, float progress, float width) {
        out.clear();
        float last = progress * (c.length - 1);
        for (int i = 0; i < c.length && i <= last + 1; i++) {
            Vec3 p = world(c[i], at, face, side, size);
            if (i > last) p = world(c[i - 1], at, face, side, size).lerp(p, last - (i - 1));
            out.add(p.x, p.y, p.z, width * (0.6F + 0.8F * Koori.hash(i * 7)), 1);
        }
    }

    private static void cuts(FxContext c, LivingEntity e, Vec3 from, Vec3 big, Vec3 f, Vec3 right, float high) {
        double reach = big.subtract(from).horizontalDistance();
        CutList l = CutList.of(e, JutsuRank.A);
        // 一: 立つ波と波のあいだを、低く走り抜ける
        l.cut(19).from(l.me(0.5, 0.75, -1.9)).to(CutList.at(from.add(f.scale(reach * 0.36)).add(right.scale(0.3)).add(0, 1.0, 0))).look(CutList.at(from.add(f.scale(reach * 0.5)).add(0, 1.4, 0))).lookTo(CutList.at(big.add(0, high * 0.45, 0))).fov(0.12F, 0.24F).roll(-5, 3).free();
        // 二: 氷の庇の真下から見上げる。中に浮いた敵、透けて小さく術者
        l.cut(30).from(CutList.at(big.add(f.scale(high * 0.95)).add(right.scale(high * 0.34)).add(0, 0.7, 0))).to(CutList.at(big.add(f.scale(high * 0.80)).add(right.scale(high * 0.16)).add(0, 0.9, 0))).look(CutList.at(big.add(0, high * 0.34, 0))).lookTo(CutList.at(big.add(f.scale(high * 0.12)).add(0, high * 0.52, 0))).fov(0.20F, 0.26F).roll(6, 1).free().wipe(Sakuga.Wipe.YABURE, 6, 0xDDF6FA);
        // 三: 術者の背の向こうで、罅が走り、崩れ落ちる
        l.cut(44).from(CutList.at(big.add(f.scale(high * 0.9)).add(right.scale(-high * 1.15)).add(0, high * 0.22, 0))).to(CutList.at(big.add(f.scale(high * 1.05)).add(right.scale(-high * 1.25)).add(0, high * 0.16, 0))).look(CutList.at(big.add(0, high * 0.50, 0))).lookTo(CutList.at(big.add(f.scale(high * 0.2)).add(0, high * 0.34, 0))).fov(0.10F, 0.16F).roll(-3, 0).free();
        l.out(9);
        l.gaze(1, 5, () -> Hyoubaku.wave(from, f, reach, 0, high / Hyoubaku.HEIGHT).add(0, 2, 0), 0.45F, -2, 0).gaze(8, 5, () -> Hyoubaku.wave(from, f, reach, 1, high / Hyoubaku.HEIGHT).add(0, 2.5, 0), 0.45F, 2, 0).gaze(BIG, 8, () -> big.add(0, high * 0.55, 0), 0.85F, 0, 0.35F).gaze(KUZURE - 13, 6, () -> big.add(0, high * 0.4, 0), 0.8F, -2, -0.2F).gaze(KUZURE + 1, 6, () -> big.add(0, high * 0.2, 0), 0.7F, 2, 0.5F).gaze(KUZURE + 22, 10, null, 0);
        l.play();
        if (!c.mine()) return;
        c.after(KUZURE - 4, () -> {
            Stage.hush(4);
            Sakuga.hold(3, 0.06F);
        });
    }
}
