package dev.kiso.ninkai.client.jutsu.doton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.pack.doton.Ganken;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 土遁・岩拳の見た目。
 * 題: 仁王の右腕。鋲の腕釧をはめ、筋の盛り上がった岩の拳。
 * 流れ: 地面が盛り上がり小石が跳ねる(2) → 土を割り、ねじれながら突き出て行き過ぎる(2) → 当たって拳から岩片が星形に散る → 震えてとどまる(10) → 腕釧から割れて勢いのまま砕け落ちる。
 * 見せ場: 自分の拳の延長に、倍の太さの岩の拳が相手へめり込んだ1枚。
 */
final class GankenFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final int BREAK = Ganken.STRIKE + 14, FALL = 30;

    private GankenFx() {}

    static void register() {
        FxRegistry.register("doton/ganken/arm", GankenFx::arm);
        FxRegistry.register("doton/ganken/impact", GankenFx::impact);
    }

    /** 拳の芯が根元からどれだけ進んだか。0→行き過ぎ→戻る */
    private static float thrust(float age, float reach) {
        float k = (age - 1.6F) / 2.4F;
        if (k <= 0) return 0.5F * CoreCurve.smooth(age / 1.6F);
        float hit = 0.5F + (reach + 0.35F - 0.5F) * CoreCurve.out(k);
        return hit - 0.35F * CoreCurve.smooth((age - 4.4F) / 5F);
    }

    private static void arm(FxContext c) {
        Vec3 dir = c.dir.normalize(), flat = new Vec3(dir.x, 0, dir.z).normalize();
        float reach = c.param(0, Ganken.REACH), size = c.scale;
        BlockState stone = IwayariFx.stone(c, c.pos.add(0, 0.6, 0));
        FxGround g = c.ground(5);
        Vec3 hole = new Vec3(c.pos.x, g.height(c.pos.x, c.pos.z), c.pos.z).add(flat.scale(0.35));
        FxStyle skin = RockMesh.skin(stone, hole), soil = RockMesh.skin(RockMesh.soil(c, hole.add(0, 0.2, 0)), hole);
        FxRamp dust = c.dustRamp(hole), chip = FxRamp.from(stone.getMapColor(c.level, BlockPos.containing(hole)).col);
        RockMesh fist = RockMesh.of("ganken");
        int seed = c.raw.seed();
        double level = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
        Vec3 down = new Vec3(0, -level, -dir.y);
        boolean fp = c.entity() != null && FxAnchor.firstPerson(c.entity());
        c.draw(BREAK + FALL, (d, t, age) -> {
            float go = thrust(age, reach), roll = -95 * (1 - CoreCurve.out((age - 1.2F) / 3.2F)), jolt = age > 4 && age < 9 ? 0.05F * (1 - (age - 4) / 5F) * Mth.sin(age * 9) : age > BREAK - 4 && age < BREAK ? 0.03F * Mth.sin(age * 11) : 0;
            d.at(c.pos.add(dir.scale(go))).face(dir).litFrom(hole.add(0, 1.3, 0)).move(jolt, -jolt, 0).rotZ(age < BREAK ? roll : 0).scale(size);
            if (age < BREAK) fist.draw(d, skin);
            else fist.shatter(d, skin, age - BREAK, FALL, new Vec3(0, 0, 0.05), 0.085F, down, seed);
            // 割れてめくれた地面。腕のまわりに花のように立つ
            float lift = CoreCurve.back((age - 0.6F) / 3.4F) * (1 - CoreCurve.in((age - BREAK - 8) / 12F));
            if (lift > 0.02F) for (int i = 0; i < 9; i++) {
                float h = RockMesh.hash(seed + i * 3), a = i * 40 + 22 * h;
                float ring = 0.92F + 0.22F * h;
                Vec3 p = hole.add(Mth.sin(a * Mth.DEG_TO_RAD) * ring, 0, Mth.cos(a * Mth.DEG_TO_RAD) * ring);
                d.at(p.x, g.height(p.x, p.z) - 0.10, p.z).litFrom(p.add(0, 0.9, 0)).rotY(a).rotX(56 - 26 * lift + 14 * h).scale(0.56F + 0.25F * h, (0.36F + 0.40F * h) * lift, 0.8F);
                RockMesh.of("ita_" + (1 + i % 3)).draw(d, soil);
            }
        });
        // 予兆: ひびが足元から拳の出口へ走る
        FxStyle crack = FxStyle.sprite("rock_crack_1").ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.9F);
        float yaw = c.rand(0, 360);
        c.draw(120, (d, t, age) -> d.decal(crack.frameAt(Math.min(0.99F, age / 3F)).erode(CoreCurve.smooth((t - 0.7F) / 0.3F)), hole, 2.7F, yaw, 1.8F));
        c.emit("rock_pebble").ramp(chip).matte().at(hole.add(0, 0.06, 0)).ring(0.9F, 0.6F).upward(14).speed(0.12F, 0.26F).gravity(0.045F).bounce(0.5F).life(14, 26).size(0.03F, 0.075F).playSpeed().randomStart().burst(12);
        // 突き破る
        c.after(2, () -> {
            FxStyle wave = FxStyle.tile("smoke", "noise").uvA(9, 1).uvB(6, 1).scrollA(0, -0.02F).ramp(dust).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.4F);
            c.draw(13, (d, t, age) -> {
                float k = 0.6F + 2.7F * CoreCurve.out(t);
                d.groundRing(wave.erode(0.1F + 0.9F * t).alpha(0.9F), hole, k * 0.64F, k, 0.5F * (1 - t) + 0.06F, g);
            });
            c.emit("smoke_billow").ramp(dust).matte().soft(0.6F).at(hole.add(0, 0.2, 0)).ring(1.15F, 0.2F).outward().speed(0.08F, 0.20F).lift(0.02F).drag(0.84F).life(14, 26).size(0.32F, 0.78F).sizeCurve(Curve.of(0, 0.45F, 0.4F, 1, 1, 1.25F)).erode(Curve.of(0, 0, 0.4F, 0.15F, 1, 1)).rotation(-50, 50).burst(fp ? 3 : 7);
            c.emit("rock_pebble").ramp(chip).matte().at(hole.add(0, 0.2, 0)).ring(0.6F, 0.3F).dir(dir, 34).speed(0.25F, 0.6F).gravity(0.045F).drag(0.98F).bounce(0.4F).life(18, 34).size(0.04F, 0.09F).playSpeed().randomStart().burst(12);
            c.debris(hole.add(0, 0.3, 0), dir, 0.7F, 0.38F, 7, 0.20F);
            // 腕を抜けていく土の輪。勢いの筋
            for (int i = 0; i < 2; i++) {
                float at = 1.5F + 1.3F * i;
                FxStyle ring = FxStyle.tile("smoke", "noise").uvA(5, 1).uvB(3, 1).scrollA(0.03F, 0).ramp(dust).matte().edge(0, 0.45F).edgeSoft(0.2F).soft(0.2F);
                c.draw(11, (d, t, age) -> {
                    float a = age - i0(at), k = CoreCurve.out(a / 8F);
                    if (a > 0) d.at(c.pos.add(dir.scale(at + 0.5 * k))).standOn(dir).wave(ring.erode(0.1F + 0.9F * CoreCurve.clamp(a / 9F)).alpha(0.85F), 0.9F + 0.9F * k, 0.5F, -0.35F);
                });
            }
            FxScreen.shake(0.28F, 6, hole, 12);
        });
        // こぼれる砂と、砕け落ちる時の土煙
        c.every(BREAK, age -> {
            if (age < 5) return;
            Vec3 p = c.pos.add(dir.scale(c.rand(1.0F, reach + 0.9F)));
            c.emit("sand_grain").ramp(dust).matte().at(p.add(0, -0.5, 0)).sphere(0.4F).speed(0, 0.02F).gravity(0.03F).life(12, 20).size(0.03F, 0.06F).burst(3);
        });
        c.after(BREAK, () -> {
            for (int i = fp ? 1 : 0; i < 4; i++) {
                Vec3 p = c.pos.add(dir.scale(0.7 + (reach + 0.3) * i / 3));
                c.emit("smoke_poof_b").ramp(dust).matte().soft(0.5F).at(p).sphere(0.45F).speed(0.02F, 0.09F).drag(0.87F).gravity(0.004F).life(16, 32).size(0.4F, 0.95F).erode(Curve.of(0, 0, 0.45F, 0.15F, 1, 1)).rotation(-40, 40).burst(fp ? 2 : 3);
                c.emit("rock_pebble").ramp(chip).matte().at(p).sphere(0.5F).upward(75).speed(0.06F, 0.22F).gravity(0.045F).bounce(0.4F).life(18, 34).size(0.04F, 0.09F).playSpeed().randomStart().burst(4);
            }
            c.after(8, () -> c.emit("smoke_poof").ramp(dust).matte().soft(0.6F).at(hole.add(flat.scale(1.4)).add(0, 0.15, 0)).ring(1.0F, 0.5F).outward().speed(0.05F, 0.13F).drag(0.86F).life(20, 36).size(0.4F, 0.8F).rotation(-40, 40).burst(6));
        });
    }

    private static float i0(float at) {
        return (at - 1.5F) * 0.9F;
    }

    // ------------------------------------------------------------ めり込む

    private static void impact(FxContext c) {
        Vec3 f = c.dir.normalize();
        float s = c.scale;
        int seed = c.raw.seed();
        BlockState stone = c.entity() == null ? IwayariFx.stone(c, c.pos) : IwayariFx.stone(c, c.entity().position());
        FxRamp dust = c.dustRamp(c.entity() == null ? c.pos : c.entity().position()), chip = FxRamp.from(stone.getMapColor(c.level, BlockPos.containing(c.pos)).col);
        // 石の粉の星。放射の筋は一度に開いて、すぐ千切れる
        FxStyle star = FxStyle.tile("smoke", "noise").uvA(1, 0.7F).uvB(0.8F, 0.5F).ramp(FxRamp.stops(0F, 0x4A3826, 0.32F, 0x9A7C56, 0.62F, 0xE0C896, 0.86F, 0xFFF2D0, 1F, 0xFFFDF4)).calm(0.72F).matte().glow(0).soft(0);
        c.draw(10, (d, t, age) -> {
            float open = CoreCurve.out(age / 2.2F);
            d.at(c.pos.add(f.scale(0.35))).standOn(f);
            for (int k = 0; k < 16; k++) {
                float l = s * (0.7F + 1.05F * RockMesh.hash(seed + k * 7)) * open;
                d.push().rotY(k * 22.5F + 12 * RockMesh.hash(seed + k)).move(0, 0, s * 0.95F * open).petal(star.heat(0.95F - 0.45F * t), l, l * 0.13F, 6 + 30 * RockMesh.hash(seed + k * 3), -14, 0.2F, 0.3F, CoreCurve.smooth((t - 0.15F) / 0.85F)).pop();
            }
            if (age < 7) d.warpRing(c.pos, 4.6F * s, age / 7F, 0.24F, 1.4F * (1 - age / 7F));
            d.light(c.pos, 4, 0xFFE0A8, 1.2F * (1 - t));
        });
        FxStyle wave = FxStyle.tile("smoke", "noise").uvA(7, 1).uvB(5, 1).scrollA(0.02F, 0).ramp(dust).matte().edge(0, 0.46F).edgeSoft(0.22F).soft(0.3F);
        c.draw(13, (d, t, age) -> {
            float k = CoreCurve.out(t);
            d.at(c.pos.add(f.scale(0.5 * k))).standOn(f).wave(wave.erode(0.08F + 0.92F * t).alpha(0.9F), s * (0.6F + 2.0F * k), s * 0.9F, s * 0.7F);
        });
        c.emit("smoke_billow").ramp(dust).matte().soft(0.4F).at(c.pos).sphere(0.4F * s).dir(f, 62).speed(0.12F, 0.42F).drag(0.84F).life(16, 30).size(0.4F * s, 0.95F * s).sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 1.25F)).erode(Curve.of(0, 0, 0.5F, 0.15F, 1, 1)).rotation(-50, 50).burst(8);
        c.emit("rock_pebble").ramp(chip).matte().at(c.pos).sphere(0.4F * s).dir(f, 60).speed(0.25F, 0.7F).gravity(0.04F).drag(0.98F).bounce(0.45F).life(20, 40).size(0.04F, 0.10F).playSpeed().randomStart().burst(18);
        dev.kiso.ninkai.client.fx.FxDebris.burst(c.level, stone, c.pos, f.add(0, 0.3, 0), 1.0F, 0.5F, 12, 0.24F, c.random);
        FxScreen.shake(0.55F, 9, c.pos, 14);
        if (c.mine()) FxScreen.radialBlur(0.35F, 6);
    }
}
