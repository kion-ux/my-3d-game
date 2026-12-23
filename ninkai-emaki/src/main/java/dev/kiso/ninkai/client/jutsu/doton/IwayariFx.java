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
import net.minecraft.util.Mth;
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

    /** 地の底で燃える黄土の光。岩の裂け目からのぞく */
    private static final FxRamp OCHRE = FxRamp.stops(0F, 0x1A0A02, 0.3F, 0x7A3A08, 0.55F, 0xE08A1E, 0.8F, 0xFFD36A, 1F, 0xFFF8DC);
    private static final Vec3 UP = new Vec3(0, 1, 0);

    /** 槍1本。scale=高さ dir=傾き params=[根元の半径, 残る時間] */
    private static void spear(FxContext c) {
        float h = c.scale, r = c.param(0, 0.35F);
        int stay = Math.round(c.param(1, 70)), life = stay + 9, seed = c.raw.seed();
        boolean great = h > 4.2F;
        BlockState state = stone(c, c.pos), soil = FxDebris.below(c.level, c.pos);
        BlockPos at = BlockPos.containing(c.pos);
        FxStyle rock = FxStyle.block(state, at).lit(1).glow(0).bloom(0);
        FxStyle earth = FxStyle.block(soil == null || soil.is(Blocks.GRASS_BLOCK) ? Blocks.DIRT.defaultBlockState() : soil, at).lit(1).glow(0).bloom(0);
        FxStyle vein = FxStyle.tile("crack", "noise").uvA(0.9F, 0.9F).uvB(0.6F, 0.6F).ramp(OCHRE).heat(1.05F).glow(0.75F).bloom(0.7F).soft(0);
        FxRamp dust = c.dustRamp(c.pos);
        Vec3 base = c.pos.subtract(0, 0.3, 0);
        float twin = c.rand(0.45F, 0.62F), turn = c.rand(0, 6.28F), lx = (float) c.dir.x / (float) Math.max(0.3, c.dir.y), lz = (float) c.dir.z / (float) Math.max(0.3, c.dir.y);
        int sides = 5 + c.random.nextInt(2);
        // 一気に突き出て行き過ぎ、わずかに沈んで止まる。最後は震えて崩れ落ちる
        c.draw(life, (d, t, age) -> {
            float up = age < 2.4F ? 1.14F * CoreCurve.out(age / 2.4F) : 1.14F - 0.14F * CoreCurve.smooth((age - 2.4F) / 3F), sink = CoreCurve.in((age - stay) / 9F);
            float k = up * (1 - sink), jolt = age > stay - 8 ? 0.02F * Mth.sin(age * 9 + seed) : 0, hh = h * k, hot = 1 - CoreCurve.smooth((age - 2) / 15F);
            if (k <= 0.02F) return;
            for (int layer = 0; layer < (hot > 0.02F ? 2 : 1); layer++) {
                FxStyle s = layer == 0 ? rock : vein.erode(1 - hot * 0.78F);
                float fat = layer == 0 ? 1 : 1.015F;
                d.at(base.add(jolt, 0, -jolt)).crag(s, r * 1.30F * (0.75F + 0.25F * k) * fat, hh * fat, sides, lx * hh, lz * hh, seed);
                // 根元に寄り添う小さな槍。外へ傾いて束になる
                for (int i = 0; i < 3; i++) {
                    float a = turn + i * 2.2F, q = twin * (1 - 0.22F * i), ox = Mth.cos(a) * r * 0.95F, oz = Mth.sin(a) * r * 0.95F;
                    d.at(base.add(ox + jolt, 0, oz)).crag(s, r * (0.74F - 0.12F * i) * fat, hh * q * fat, 5, lx * hh * q + ox * 0.85F * k, lz * hh * q + oz * 0.85F * k, seed + 31 * i + 7);
                }
            }
            // めくれ上がった土の板
            float lift = Math.min(1, up) * (1 - sink);
            for (int i = 0; i < 6; i++) {
                float a = turn + i * 1.047F + 0.3F, q = r * (0.75F + 0.35F * Mth.sin(seed + i * 2.7F));
                d.at(base.add(Mth.cos(a) * r * 1.35F, 0.12, Mth.sin(a) * r * 1.35F)).crag(earth, r * 0.42F, (0.42F + q) * lift, 4, Mth.cos(a) * q * 1.1F, Mth.sin(a) * q * 1.1F, seed + i * 13);
            }
            if (hot > 0.02F) d.light(c.pos.add(0, h * 0.35, 0), 3F + h * 0.8F, 0xFFA040, 0.36F * hot);
        });
        // 土煙: 槍に沿って吹き上がる分と、根元で這う分
        c.emit("smoke_poof_b").ramp(dust).matte().soft(0.4F).at(c.pos.add(0, 0.2, 0)).ring(r, 0.2F).upward(16).speed(0.12F, 0.16F + h * 0.09F).drag(0.84F).life(14, 26).size(0.26F + r * 0.5F, 0.5F + r * 0.8F).rotation(-40, 40).burst(great ? 9 : 4);
        c.emit("smoke_poof").ramp(dust).matte().soft(0.5F).at(c.pos.add(0, 0.15, 0)).ring(r * 1.4F, 0.3F).outward().speed(0.08F, 0.20F).drag(0.84F).life(16, 30).size(0.24F + r * 0.5F, 0.42F + r * 0.8F).rotation(-40, 40).burst(great ? 8 : 3);
        FxRamp chip = FxRamp.from(state.getMapColor(c.level, at).col);
        c.emit("rock_pebble").ramp(chip).matte().at(c.pos.add(0, 0.2, 0)).ring(r, 0.2F).upward(34).speed(0.18F, 0.30F + h * 0.07F).gravity(0.045F)
            .drag(0.98F).bounce(0.42F).life(18, 36).size(0.035F, 0.09F).playSpeed().randomStart().burst(7);
        c.emit(FxStyle.spark()).ramp(OCHRE).glow(1).bloom(1).at(c.pos.add(0, 0.2, 0)).ring(r, 0.3F).upward(30).speed(0.2F, 0.35F + h * 0.06F).gravity(0.03F).drag(0.95F).life(8, 16).size(0.02F, 0.045F).sizeCurve(Curve.SHRINK).streak(1.2F).burst(great ? 14 : 4);
        FxDebris.burst(c.level, state, c.pos.add(0, 0.3, 0), c.dir, 0.55F, 0.26F + h * 0.06F, great ? 9 : 2, 0.20F, c.random);
        c.debris(c.pos.add(0, 0.25, 0), c.dir, 0.7F, 0.24F + h * 0.05F, great ? 8 : 2, 0.20F);
        FxStyle crack = FxStyle.sprite("rock_crack_" + (1 + c.random.nextInt(3))).ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.85F).frame(11.9F);
        c.decal(crack, c.pos, r * 3.6F, c.rand(0, 360), life + 50);
        if (great) {
            FxGround g = c.ground(6);
            FxStyle wave = FxStyle.tile("smoke", "noise").uvA(12, 1).uvB(8, 1).scrollA(0, -0.02F).ramp(dust).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.5F);
            c.draw(16, (d, t, age) -> {
                float k = 0.6F + 4.6F * CoreCurve.out(t);
                d.groundRing(wave.erode(0.15F + 0.85F * t).alpha(0.85F), c.pos, k * 0.66F, k, 0.7F * (1 - t) + 0.08F, g);
            });
            c.draw(8, (d, t, age) -> d.warpRing(c.pos.add(0, 0.8, 0), 6, t, 0.2F, 1.0F * (1 - t)));
            if (FxScreen.near(c.pos, 22) > 0.5F) FxScreen.impact(1, false);
        }
        // 崩れる時: 岩が割れて塊になって落ち、砂煙だけが残る
        c.after(stay + 1, () -> {
            for (int i = 0; i < 3; i++) {
                double y = h * (0.15 + 0.25 * i);
                Vec3 mid = c.pos.add(lx * y * y / h, y, lz * y * y / h);
                FxDebris.burst(c.level, state, mid, UP, 1.4F, 0.10F, great ? 5 : 2, 0.30F, c.random);
                c.emit("smoke_poof_b").ramp(dust).matte().soft(0.4F).at(mid).sphere(r).speed(0.02F, 0.09F).drag(0.86F).gravity(0.002F).life(16, 30).size(0.3F, 0.4F + r).rotation(-40, 40).burst(2);
            }
            c.emit("rock_chip_1").ramp(chip).matte().at(c.pos.add(0, h * 0.4, 0)).sphere(r).upward(70).speed(0.05F, 0.2F).gravity(0.045F).bounce(0.35F).life(18, 32).size(0.05F, 0.12F).playSpeed().randomStart().burst(6);
        });
        FxScreen.shake(0.10F + h * 0.04F, great ? 10 : 5, c.pos, 14);
    }
}
