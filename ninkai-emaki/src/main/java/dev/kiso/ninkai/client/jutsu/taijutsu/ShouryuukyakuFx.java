package dev.kiso.ninkai.client.jutsu.taijutsu;

import static dev.kiso.ninkai.client.jutsu.taijutsu.Sumi.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxSerpent;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 体術・昇竜脚の見た目。
 * 題: 水墨の昇り龍。蹴りの軌跡に墨の龍が巻き昇り、頂で吼えて墨に還る。
 * 流れ: 足元に墨の渦(0〜4) → 蹴りと同時に龍が螺旋で昇る(4〜20) → 空中の追撃、筆の弧(〜50) → かかと落としの朱の縦一線、昇った龍が返って相手ごと地へ潜る → 地割れと土の輪。
 * 見せ場: 蹴り上げた脚と相手を軸に、墨の龍が天へ巻き付いて昇る1枚。一人称では龍が視界の両端を回って昇る。
 */
final class ShouryuukyakuFx {
    /** 墨の濃淡から紙の白へ。龍の鱗 */
    private static final FxRamp RYUU = FxRamp.stops(0F, 0x0B0A10, 0.25F, 0x1D1C25, 0.45F, 0x3E3B47, 0.62F, 0x7F7980, 0.8F, 0xD2C7B2, 0.93F, 0xFBF1DA, 1F, 0xFFFBF0);

    private ShouryuukyakuFx() {}

    static void register() {
        FxRegistry.register("taijutsu/shouryuukyaku/coil", ShouryuukyakuFx::coil);
        FxRegistry.register("taijutsu/shouryuukyaku/rise", ShouryuukyakuFx::rise);
        FxRegistry.register("taijutsu/shouryuukyaku/air_swing", ShouryuukyakuFx::airSwing);
        FxRegistry.register("taijutsu/shouryuukyaku/air_hit", ShouryuukyakuFx::airHit);
        FxRegistry.register("taijutsu/shouryuukyaku/heel_swing", ShouryuukyakuFx::heelSwing);
        FxRegistry.register("taijutsu/shouryuukyaku/spike", ShouryuukyakuFx::spike);
        FxRegistry.register("taijutsu/shouryuukyaku/crash", ShouryuukyakuFx::crash);
        FxRegistry.register("taijutsu/shouryuukyaku/touch", c -> kickDust(c, c.pos, UP, 0.9F, 6));
    }

    private static float yaw(Vec3 d) {
        return (float) (Mth.atan2(d.x, d.z) * Mth.RAD_TO_DEG);
    }

    /** 墨の胴に、朱の鬣 */
    private static FxSerpent ryuu(FxModel head, float length, float radius) {
        FxModel tail = new FxModel("jutsu/suiryuu_o").play("sway"), fore = new FxModel("jutsu/suiryuu_ashi").play("drift"), hind = new FxModel("jutsu/suiryuu_ashi").play("drift", 0.9F);
        FxStyle web = FxSerpent.skin("jutsu/suiryuu_hire", HAGUKI).flow("fude", 0.35F).uvB(0.8F, 0.6F).heat(1.7F).glow(0).bloom(0).lit(0.3F);
        FxStyle mane = brush(SHUZUMI).uvA(0.5F, 0.8F).scrollA(0.03F, 0).heat(1.5F);
        return new FxSerpent(length, radius).girth(FxSerpent.DRAGON).back(sumi(FxSerpent.skin("jutsu/suiryuu_se", RYUU))).belly(FxSerpent.skin("jutsu/suiryuu_hara", RYUU).heat(1.6F).glow(0).bloom(0).lit(0.35F))
            .fin(new FxSerpent.Fin(web).height(radius * 1.7F).range(0F, 0.96F).rake(0.8F).flutter(0.18F, 1.8F, 0.3F).tile(radius * 4.4F))
            .fin(new FxSerpent.Fin(mane).height(radius * 2.0F).range(0F, 0.55F).rake(1.7F).flutter(0.35F, 2.4F, 0.4F).heat(0.9F, 0.35F).fray(1F))
            .head(head, sumi(head.skin(RYUU)).heat(1.2F)).tail(tail, 1.1F, sumi(tail.skin(HAGUKI)).heat(1.5F))
            .attach(fore, 0.22F, 0F, 1.05F, sumi(fore.skin(RYUU))).attach(hind, 0.60F, 0F, 1F, sumi(hind.skin(RYUU)));
    }

    private static FxStyle sumi(FxStyle s) {
        return s.flow("fude", 0.45F).uvB(0.8F, 0.6F).scrollB(0.002F, 0.015F).glow(0).bloom(0).lit(0.35F);
    }

    /** 沈む。足元へ墨と塵が巻き込まれる */
    private static void coil(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        // 三つの墨の尾が、足元へ巻き込まれる
        FxStyle tail = brush(SHUZUMI).soft(0.15F);
        c.draw(9, (d, t, age) -> {
            Vec3 p = e.getPosition(d.partial());
            float in = CoreCurve.smooth(age / 4.5F), gone = CoreCurve.in((age - 4) / 5F), r = 1.75F - 0.85F * in;
            for (int i = 0; i < 3; i++) {
                d.at(p.x, p.y + 0.05, p.z).rotY(-(i * 120 + age * age * 5));
                crescent(d, tail, r, 0.42F, -110, 0, Math.min(1, age / 2F), gone);
            }
        });
        c.emit("smoke_poof_b").ramp(c.dustRamp(e.position())).matte().soft(0.4F).at(e.position().add(0, 0.12, 0)).ring(1.35F, 0.2F).inward().speed(0.10F, 0.2F).orbit(11).drag(0.95F).life(7, 11).size(0.14F, 0.28F).rotation(-50, 50).burst(9);
    }

    /** 蹴り上げ。params=[当たったか] */
    private static void rise(FxContext c) {
        Entity e = c.entity(), foe = c.targetEntity();
        if (e == null) return;
        boolean hit = c.param(0, 1) > 0.5F, own = FxAnchor.firstPerson(e);
        Vec3 o = c.pos, side = new Vec3(-c.dir.z, 0, c.dir.x);
        float yaw = yaw(c.dir);

        // 龍: 地面から相手のまわりを巻き昇る。止まっている間はゆっくり、明けた瞬間に一気に
        FxModel head = new FxModel("jutsu/suiryuu").play("roar");
        FxSerpent ryuu = ryuu(head, own ? 7.5F : 7.4F, own ? 0.30F : 0.29F).start(o.subtract(0, 0.4, 0), new Vec3(side.x, 0.5, side.z)).swim(0.10F, 3F, 0.25F);
        Vec3 axis = foe == null ? e.position().add(c.dir.scale(0.6)) : foe.position().lerp(e.position(), own ? 0.8 : 0.45);
        float r0 = own ? 2.3F : 1.35F, top = hit ? 8.6F : 5.2F;
        int life = 34;
        c.draw(life, (d, t, age) -> {
            float k = age < 4 ? 0.16F * age / 4 : 0.16F + 0.84F * CoreCurve.out((age - 4) / 15F), a = 0.4F + k * (own ? 7.4F : 9.2F);
            float r = r0 * (1 - 0.45F * k * k) + (age > 19 ? (age - 19) * 0.05F : 0);
            Vec3 p = axis.add(c.dir.scale(Mth.cos(a) * r)).add(side.scale(Mth.sin(a) * r)).add(0, -0.3 + top * k + (age > 19 ? (age - 19) * 0.09 : 0), 0);
            ryuu.follow(p, d.time()).dying(CoreCurve.smooth((age - 16) / 17F)).draw(d);
        });
        // 墨に還る
        c.every(16, i -> {
            if (i < 1) return;
            Vec3 at = ryuu.at(ryuu.shown() * c.rand(0.55F, 1F));
            c.with(at, c.dir, 1).emit("ink_drip").ramp(INK).matte().lit(0.3F).sphere(0.2F).speed(0.01F, 0.07F).gravity(0.012F).drag(0.94F).turbulence(0.02F, 0.6F).life(14, 28).size(0.05F, 0.14F).sizeCurve(Curve.SHRINK).rotation(0, 360).pickFrame().burst(3);
        });

        // 蹴りの弧: 足元から天へ
        FxStyle ink = brush(SHUZUMI);
        int[] clock = {0};
        c.every(16, i -> { if (!held(e)) clock[0]++; });
        c.draw(16, (d, t, age) -> {
            float a = Math.min(clock[0] + (held(e) ? 0 : d.partial()), age), h = CoreCurve.out((age + 1F) / 2F), gone = CoreCurve.smooth((a - 1) / 6F);
            if (gone >= 1) return;
            d.at(e.getPosition(d.partial()).add(0, own ? 0.9 : 1.15, 0)).rotY(yaw).rotZ(own ? 54 : 90);
            crescent(d, ink, own ? 1.9F : 2.25F, own ? 0.35F : 0.62F, 105, -88, h, gone);
        });
        // 昇る線
        FxStyle line = FxStyle.sprite("ink_trail").ramp(INK).glow(0).bloom(0).soft(0).lit(0.2F);
        int n = 9;
        float[] ox = new float[n], oz = new float[n], len = new float[n], sp = new float[n];
        for (int i = 0; i < n; i++) {
            float a = i * 0.7F + c.rand(-0.2F, 0.2F), r = c.rand(own ? 1.5F : 0.5F, own ? 2.6F : 1.3F);
            ox[i] = Mth.cos(a) * r;
            oz[i] = Mth.sin(a) * r;
            len[i] = c.rand(0.9F, 2.2F);
            sp[i] = c.rand(3.2F, 6F);
        }
        c.draw(hit ? 4 : 0, 11, (d, t, age) -> {
            for (int i = 0; i < n; i++) {
                Vec3 p = axis.add(ox[i], 0.2 + sp[i] * CoreCurve.out(t), oz[i]);
                d.beam(line.erode(CoreCurve.in(t)), p, p.subtract(0, len[i] * (1 - 0.4F * t), 0), 0.04F);
            }
        });

        Vec3 at = foe == null ? o.add(0, 1.2, 0) : foe.position().add(0, foe.getBbHeight() * 0.55, 0);
        if (hit) flash(c, at, UP, 1.05F, true);
        ring(c, 0, at, UP, 0.2F, 1.5F, 0.8F, 9, 0.95F);
        ring(c, 5, at.add(0, 1.2, 0), UP, 0.2F, 1.0F, 2.2F, 9, 0.8F);
        // 地面: 踏み抜いた跡と土の輪
        FxRamp dust = c.dustRamp(o);
        FxGround g = c.ground(5);
        FxStyle wave = FxStyle.tile("smoke", "noise").uvA(9, 1).uvB(5, 1).scrollA(0, -0.02F).ramp(dust).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.4F);
        c.draw(14, (d, t, age) -> {
            float k = 0.4F + 2.7F * CoreCurve.out(t);
            d.groundRing(wave.erode(0.08F + 0.92F * t).alpha(0.95F), o, k * 0.6F, k, 0.7F * (1 - t) + 0.05F, g);
        });
        FxStyle crack = FxStyle.sprite("rock_crack_1").ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.9F).frame(11.9F);
        c.decal(crack, e.position(), 1.25F, c.rand(0, 360), 110);
        c.emit("smoke_poof_b").ramp(dust).matte().soft(0.4F).at(o.add(0, 0.15, 0)).ring(0.5F, 0.4F).upward(20).speed(0.10F, 0.40F).drag(0.85F).life(16, 32).size(0.26F, 0.62F)
            .sizeCurve(Curve.of(0, 0.4F, 0.35F, 1, 1, 1.3F)).erode(Curve.of(0, 0, 0.5F, 0.15F, 1, 1)).rotation(-50, 50).burst(12);
        c.debris(o.add(0, 0.1, 0), UP, 0.5F, 0.30F, 7, 0.11F);
        FxScreen.shake(0.45F, 9, o, 16);
    }

    /** 空中の一打の弧。params=[何打目 1..3] */
    private static void airSwing(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        int n = (int) c.param(0, 1);
        boolean own = FxAnchor.firstPerson(e);
        float yaw = yaw(c.dir);
        // 当たりは 5tick 目。その 2tick 前から筆が走る
        if (n == 2) {
            // 突き込む踵: 弧ではなく、脚の後ろへ流れる束
            FxStyle line = FxStyle.sprite("ink_trail").ramp(INK).glow(0).bloom(0).soft(0).lit(0.2F), red = line.copy().ramp(SHU).heat(3);
            Vec3 side = new Vec3(-c.dir.z, 0, c.dir.x);
            float turn = c.rand(0, 6), off = own ? 0.75F : 0.14F;
            c.draw(3, 9, (d, t, age) -> {
                Vec3 heel = e.getPosition(d.partial()).add(0, 1.0, 0).add(c.dir.scale(1.35));
                for (int i = 0; i < 8; i++) {
                    float a = turn + i * 0.8F, r = off + 0.10F * (i % 3);
                    Vec3 p = heel.add(side.scale(Mth.cos(a) * r)).add(0, Mth.sin(a) * r, 0);
                    d.beam((i % 3 == 0 ? red : line).erode(CoreCurve.in((age - 2) / 7)), p, p.subtract(c.dir.scale((1.2 + 0.4 * (i % 3)) * CoreCurve.out(age / 2))), 0.05F);
                }
            });
            return;
        }
        FxStyle ink = brush(SHUZUMI);
        boolean knee = n > 2;
        c.draw(14, (d, t, age) -> {
            float h = CoreCurve.out((age - 3F) / 2F), gone = CoreCurve.smooth((age - 6) / 7F);
            if (h <= 0) return;
            d.at(e.getPosition(d.partial()).add(0, own ? 1.15 : knee ? 1.0 : 1.3, 0)).rotY(yaw).rotZ(knee ? own ? 66 : 90 : 52);
            crescent(d, ink, knee ? 1.35F : 1.65F, own ? 0.24F : 0.52F, knee ? 70 : 130, knee ? -80 : -30, h, gone);
        });
    }

    private static void airHit(FxContext c) {
        boolean knee = c.param(0, 1) > 2.5F;
        Vec3 way = knee ? UP : c.dir;
        flash(c, c.pos, way, knee ? 0.95F : 0.7F, knee);
        ring(c, 0, c.pos, way, 0.12F, knee ? 1.25F : 0.95F, 0.5F, 7, 0.95F);
        FxScreen.shake(0.12F, 4, c.pos, 12);
    }

    /** かかと落とし: 天から地への朱の縦一線 */
    private static void heelSwing(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        boolean own = FxAnchor.firstPerson(e);
        float yaw = yaw(c.dir);
        FxStyle ink = brush(SHUZUMI);
        int[] clock = {0};
        c.every(30, i -> { if (!held(e)) clock[0]++; });
        c.draw(30, (d, t, age) -> {
            float a = Math.min(clock[0] + (held(e) ? 0 : d.partial()), age), h = CoreCurve.out((a - 3.2F) / 2F), gone = CoreCurve.smooth((a - 6.5F) / 6F);
            if (h <= 0 || gone >= 1) return;
            d.at(e.getPosition(d.partial()).add(0, 1.0, 0)).rotY(yaw).rotZ(own ? 126 : 90);
            crescent(d, ink, own ? 2.0F : 2.4F, own ? 0.4F : 0.85F, -150, 62, h, gone);
        });
    }

    /** 踵が当たった所から、墨の柱が地面へ走る。params=[当たったか] */
    private static void spike(FxContext c) {
        Vec3 down = UP.scale(-1);
        if (c.param(0, 1) > 0.5F) flash(c, c.pos, down, 1.3F, true);
        ring(c, 0, c.pos, down, 0.2F, 1.6F, 1.2F, 9, 0.95F);
        ring(c, 3, c.pos.subtract(0, 1, 0), down, 0.15F, 1.1F, 2.6F, 9, 0.8F);
        FxStyle line = FxStyle.sprite("ink_trail").ramp(INK).glow(0).bloom(0).soft(0).lit(0.2F), red = line.copy().ramp(SHU).heat(4);
        Entity e = c.entity();
        c.draw(5, 12, (d, t, age) -> {
            Vec3 p = (e == null ? c.pos : e.getPosition(d.partial()));
            for (int i = 0; i < 7; i++) {
                float a = i * 0.9F, r = 0.35F + 0.12F * (i % 3);
                Vec3 q = p.add(Mth.cos(a) * r, 0.3, Mth.sin(a) * r);
                d.beam((i % 3 == 0 ? red : line).erode(CoreCurve.in(t)), q, q.add(0, (1.4 + 0.6 * (i % 3)) * CoreCurve.out(age / 3), 0), 0.05F);
            }
        });
        FxScreen.shake(0.35F, 7, c.pos, 14);
        if (c.param(0, 1) > 0.5F && c.targetEntity() != null) plunge(c, c.targetEntity());
    }

    /** 昇った龍が返ってくる。落ちる相手に巻きついて、頭から地へ潜る */
    private static void plunge(FxContext c, Entity foe) {
        FxModel head = new FxModel("jutsu/suiryuu").play("roar");
        Vec3 side = new Vec3(-c.dir.z, 0, c.dir.x), top = c.pos.add(c.dir.scale(1.5)).add(0, 2.4, 0);
        FxSerpent ryuu = ryuu(head, 6.4F, 0.27F).start(top, new Vec3(side.x, -0.6, side.z)).swim(0.08F, 3F, 0.3F);
        Vec3[] last = {foe.position()};
        float[] down = {-1};
        c.draw(30, (d, t, age) -> {
            if (!foe.isRemoved()) last[0] = foe.getPosition(d.partial());
            if (down[0] < 0 && age > 4 && (foe.onGround() || foe.isInWater() || age > 16)) down[0] = age;
            float k = CoreCurve.smooth(age / 3.2F), a = 1.1F + age * 0.62F, r = 1.7F - 0.75F * k, sink = down[0] < 0 ? 0 : (age - down[0]) * 0.55F;
            Vec3 p = last[0].add(c.dir.scale(Mth.cos(a) * r)).add(side.scale(Mth.sin(a) * r)).add(0, Mth.lerp(k, top.y - last[0].y, 0.5) - sink, 0);
            ryuu.follow(p, d.time()).dying(CoreCurve.smooth((age - 13) / 15F)).draw(d);
        });
        c.every(22, i -> {
            if (i < 3) return;
            c.with(ryuu.at(ryuu.shown() * c.rand(0.4F, 1F)), c.dir, 1).emit("ink_drip").ramp(INK).matte().lit(0.3F).sphere(0.2F).speed(0.01F, 0.08F).gravity(0.015F).drag(0.94F).life(12, 24).size(0.05F, 0.14F).sizeCurve(Curve.SHRINK).rotation(0, 360).pickFrame().burst(2);
        });
    }

    /** 着地。地が円く割れる */
    private static void crash(FxContext c) {
        float s = c.scale;
        Vec3 o = c.pos;
        FxRamp dust = c.dustRamp(o);
        FxGround g = c.ground(7);
        FxStyle wave = FxStyle.tile("smoke", "noise").uvA(12, 1).uvB(7, 1).scrollA(0, -0.02F).ramp(dust).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.5F);
        c.draw(18, (d, t, age) -> {
            float k = (0.6F + 4.0F * CoreCurve.out(t)) * s;
            d.groundRing(wave.erode(0.08F + 0.92F * t).alpha(0.95F), o, k * 0.64F, k, 0.95F * (1 - t) + 0.06F, g);
        });
        FxStyle crack = FxStyle.sprite("rock_crack_2").ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.95F), crack2 = FxStyle.sprite("rock_crack_3").ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.85F);
        FxStyle splat = FxStyle.sprite("ink_splash_4").ramp(INK).glow(0).bloom(0).lit(1).alpha(0.8F);
        float yaw = c.rand(0, 360);
        c.draw(150, (d, t, age) -> {
            float gone = CoreCurve.smooth((t - 0.75F) / 0.25F), k = Math.min(1, 0.55F + age / 3F) * s;
            d.decal(splat.frameAt(Math.min(0.97F, age / 4F)).erode(Math.min(1, t * 1.6F)), o, 1.7F * k, yaw + 30, 1.6F);
            d.decal(crack.frameAt(Math.min(0.99F, age / 3F)).erode(gone), o, 2.9F * k, yaw, 1.8F);
            d.decal(crack2.frameAt(Math.min(0.99F, age / 5F)).erode(gone), o, 1.9F * k, yaw + 90, 1.8F);
        });
        flash(c, o.add(0, 0.6, 0).add(c.dir.multiply(1.4, 0, 1.4)), UP, 0.95F * s, true);
        ring(c, 0, o.add(0, 0.5, 0), UP, 0.3F, 2.1F * s, 1.4F, 10, 0.9F);
        c.emit("smoke_billow").ramp(dust).matte().soft(0.8F).at(o.add(0, 0.2, 0)).ring(0.9F * s, 0.5F).upward(42).speed(0.10F, 0.34F).drag(0.86F).life(24, 46).size(0.5F * s, 1.05F * s)
            .sizeCurve(Curve.of(0, 0.4F, 0.35F, 1, 1, 1.3F)).erode(Curve.of(0, 0, 0.45F, 0.15F, 1, 1)).rotation(-50, 50).burst(10);
        c.emit("rock_pebble").ramp(dust).matte().at(o.add(0, 0.2, 0)).ring(0.8F * s, 0.4F).upward(36).speed(0.2F, 0.5F).gravity(0.045F).drag(0.98F).bounce(0.4F).life(18, 38).size(0.04F, 0.1F).playSpeed().randomStart().burst(16);
        c.debris(o.add(0, 0.2, 0), UP, 0.8F, 0.36F, 9, 0.16F);
        c.draw(7, (d, t, age) -> d.warpRing(o.add(0, 0.7, 0), 5 * s, t, 0.2F, 1.0F * (1 - t)));
        FxScreen.shake(0.6F * s, 11, o, 18);
        if (FxScreen.near(o, 10) > 0.5F) FxScreen.impact(1, false);
    }
}
