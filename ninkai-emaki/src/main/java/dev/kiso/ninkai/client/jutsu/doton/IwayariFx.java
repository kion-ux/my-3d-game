package dev.kiso.ninkai.client.jutsu.doton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** 土遁・岩槍の見た目。槍はその場のブロックの石で作る */
final class IwayariFx {
    private IwayariFx() {}

    static void register() {
        FxRegistry.register("doton/iwayari/slam", IwayariFx::slam);
        FxRegistry.register("doton/iwayari/spear", IwayariFx::spear);
    }

    /** 土や草は中の岩が突き出す。雪原は氷、砂は砂岩、ネザーはその石 */
    static BlockState stone(FxContext c, Vec3 at) {
        BlockState s = FxDebris.below(c.level, at);
        if (s == null || s.is(BlockTags.DIRT)) return Blocks.STONE.defaultBlockState();
        if (s.is(BlockTags.SNOW) || s.is(BlockTags.ICE)) return Blocks.PACKED_ICE.defaultBlockState();
        if (s.is(Blocks.RED_SAND)) return Blocks.RED_SANDSTONE.defaultBlockState();
        if (s.is(BlockTags.SAND)) return Blocks.SANDSTONE.defaultBlockState();
        return s.isCollisionShapeFullBlock(c.level, BlockPos.containing(at)) && s.requiresCorrectToolForDrops() ? s : Blocks.STONE.defaultBlockState();
    }

    /** 掌を打ちつけた所: ひびと土煙 */
    private static void slam(FxContext c) {
        FxRamp dust = c.dustRamp(c.pos);
        FxGround g = c.ground(4);
        FxStyle wave = FxStyle.tile("smoke", "noise").uvA(8, 1).uvB(5, 1).scrollA(0, -0.02F).ramp(dust).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.4F);
        c.draw(12, (d, t, age) -> {
            float k = 0.3F + 2.6F * CoreCurve.out(t);
            d.groundRing(wave.erode(t * t).alpha(0.95F), c.pos, k * 0.6F, k, 0.42F * (1 - t) + 0.05F, g);
        });
        FxStyle crack = FxStyle.sprite("rock_crack_2").ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.9F);
        float yaw = c.rand(0, 360);
        c.draw(110, (d, t, age) -> d.decal(crack.frameAt(Math.min(0.99F, age / 4F)).erode(CoreCurve.smooth((t - 0.7F) / 0.3F)), c.pos, 1.7F, yaw, 1.4F));
        FxStyle glow = FxStyle.tile("crack", "noise").uvA(1.3F, 1.3F).ramp(FxRamp.GOLD).heat(1.4F).glow(1).bloom(0.9F);
        c.draw(14, (d, t, age) -> d.decal(glow.erode(0.15F + 0.85F * t), c.pos, 1.5F * CoreCurve.out(age / 4F), yaw, 1.2F));
        c.emit("smoke_poof_b").ramp(dust).matte().soft(0.4F).at(c.pos.add(0, 0.2, 0)).ring(0.4F, 0.3F).speed(0.10F, 0.24F).lift(0.03F).drag(0.82F).life(12, 22).size(0.24F, 0.5F).rotation(-50, 50).burst(11);
        c.emit("rock_pebble").ramp(dust).matte().at(c.pos.add(0, 0.1, 0)).ring(0.5F, 0.4F).upward(38).speed(0.16F, 0.36F).gravity(0.045F).drag(0.98F).bounce(0.4F).life(18, 34).size(0.04F, 0.10F).playSpeed()
            .randomStart().burst(16);
        c.light(6, 0xE8B060, 1.6F, 9);
        FxScreen.shake(0.38F, 9, c.pos, 14);
    }

    /** 槍1本。scale=高さ dir=傾き params=[根元の半径, 残る時間] */
    private static void spear(FxContext c) {
        float h = c.scale, r = c.param(0, 0.35F);
        int stay = Math.round(c.param(1, 70)), life = stay + 8;
        BlockState state = stone(c, c.pos);
        FxStyle rock = FxStyle.block(state, BlockPos.containing(c.pos)).lit(1).glow(0).bloom(0);
        FxRamp dust = c.dustRamp(c.pos);
        Vec3 base = c.pos.subtract(0, 0.25, 0);
        float yaw = c.rand(0, 360), twin = c.rand(0.45F, 0.65F), side = c.rand(-70, 70), lx = (float) c.dir.x / (float) Math.max(0.3, c.dir.y), lz = (float) c.dir.z / (float) Math.max(0.3, c.dir.y);
        int sides = 5 + c.random.nextInt(2);
        // 一気に突き出て少し沈み、最後は砕けて消える
        c.draw(life, (d, t, age) -> {
            float up = age < 2.2F ? 1.12F * CoreCurve.out(age / 2.2F) : 1.12F - 0.12F * CoreCurve.smooth((age - 2.2F) / 3F), sink = CoreCurve.in((age - stay) / 8F);
            float k = up * (1 - sink);
            if (k <= 0.02F) return;
            float a = (float) Math.toRadians(yaw), hh = h * k;
            d.at(base).spike(rock, r * (0.8F + 0.2F * k), hh, sides, lx * hh, lz * hh);
            // 根元に寄り添う小さな槍
            double ox = Math.cos(a) * r * 0.95, oz = Math.sin(a) * r * 0.95;
            d.at(base.add(ox, 0, oz)).spike(rock, r * 0.62F, hh * twin, sides, lx * hh * twin + (float) ox * 0.9F * k, lz * hh * twin + (float) oz * 0.9F * k);
            d.at(base.add(-oz * 0.9, 0, ox * 0.9)).spike(rock, r * 0.45F, hh * twin * 0.6F, 4, lx * hh * 0.3F - (float) oz * k, lz * hh * 0.3F + (float) ox * k);
        });
        c.emit("smoke_poof_b").ramp(dust).matte().soft(0.4F).at(c.pos.add(0, 0.15, 0)).ring(r, 0.2F).upward(55).speed(0.06F, 0.22F).drag(0.82F).life(12, 24).size(0.2F + r * 0.5F, 0.45F + r * 0.7F).rotation(-40, 40).burst(4);
        c.emit("rock_pebble").ramp(FxRamp.from(state.getMapColor(c.level, BlockPos.containing(c.pos)).col)).matte().at(c.pos.add(0, 0.2, 0)).ring(r, 0.2F).upward(34).speed(0.18F, 0.30F + h * 0.07F).gravity(0.045F)
            .drag(0.98F).bounce(0.42F).life(18, 36).size(0.035F, 0.09F).playSpeed().randomStart().burst(6);
        c.debris(c.pos.add(0, 0.25, 0), c.dir, 0.5F, 0.24F + h * 0.05F, 2, 0.16F);
        FxStyle crack = FxStyle.sprite("rock_crack_" + (1 + c.random.nextInt(3))).ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.85F).frame(11.9F);
        c.decal(crack, c.pos, r * 3.2F, yaw, life + 50);
        // 引っ込む時は粉々に
        c.after(stay + 2, () -> {
            Vec3 mid = c.pos.add(0, h * 0.3, 0);
            c.emit("smoke_poof_b").ramp(dust).matte().soft(0.4F).at(mid).sphere(r).speed(0.03F, 0.12F).drag(0.84F).life(12, 22).size(0.22F, 0.5F).burst(3);
            c.emit("rock_chip_1").ramp(dust).matte().at(mid).sphere(r).upward(70).speed(0.05F, 0.2F).gravity(0.045F).bounce(0.35F).life(18, 32).size(0.05F, 0.12F).playSpeed().randomStart().burst(5);
        });
        FxScreen.shake(0.10F + h * 0.03F, 5, c.pos, 12);
    }
}
