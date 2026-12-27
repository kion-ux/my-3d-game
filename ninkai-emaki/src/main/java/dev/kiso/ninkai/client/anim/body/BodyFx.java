package dev.kiso.ninkai.client.anim.body;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** 踏ん張った足が土を削る: 足の後ろに残る溝、めくれた土くれ、地面をはって流れる砂の筋 */
public final class BodyFx {
    private static final FxRamp SOIL = FxRamp.stops(0F, 0x2A1D13, 0.45F, 0x47331F, 1F, 0x6B5236);

    private BodyFx() {}

    static void register() {
        FxRegistry.register("body/furrow", BodyFx::furrow);
    }

    /** 片足ぶん。足が削り続けている間、1本の溝が伸びる */
    static void start(LivingEntity e, int foot, Vec3 at, Vec3 dir, float power) {
        FxRegistry.handle(new FxPayload(NkId.of("body/furrow"), at, dir, Vec3.ZERO, power, -1, e.getId(), -1, e.level().random.nextInt(), new float[] {foot}));
    }

    private static void furrow(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        BodyState s = BodyState.peek(e);
        if (s == null) return;
        int foot = (int) c.param(0, 0);
        BlockState ground = FxDebris.below(c.level, c.pos);
        if (ground == null || ground.isAir()) return;
        boolean soft = ground.getSoundType() == net.minecraft.world.level.block.SoundType.GRASS || ground.is(net.minecraft.tags.BlockTags.DIRT) || ground.is(net.minecraft.tags.BlockTags.SAND);
        double[] end = {c.pos.x, c.pos.y, c.pos.z};
        boolean[] done = {false};
        int id = s.scrapeId;
        // 溝: 足の通った所だけ黒く沈む。硬い床では浅い擦り跡
        FxStyle groove = FxStyle.sprite("shadow_pool").ramp(SOIL).glow(0).bloom(0).lit(1).alpha(soft ? 0.72F : 0.4F);
        float wide = soft ? 0.095F : 0.07F, wob = c.rand(-3F, 3F);
        c.draw(soft ? 80 : 50, (d, t, age) -> {
            if (!done[0]) {
                if (s.scrapeId != id || !s.scraping || age > 26) done[0] = true;
                else if (s.footKnown) {
                    end[0] = s.footX[foot];
                    end[2] = s.footZ[foot];
                }
            }
            double dx = end[0] - c.pos.x, dz = end[2] - c.pos.z;
            float len = (float) Math.sqrt(dx * dx + dz * dz);
            if (len < 0.22F) return;
            float thin = Math.min(1F, len / 0.5F);
            float yaw = (float) (Mth.atan2(dx, dz) * Mth.RAD_TO_DEG);
            d.decal(groove.frameAt(0.5F).erode(Mth.clamp((t - 0.6F) / 0.4F, 0F, 1F)), new Vec3((c.pos.x + end[0]) / 2, c.pos.y, (c.pos.z + end[2]) / 2), new Vec3(0, 1, 0), wide * thin, len / 2 + 0.05F, yaw + wob, 0.5F);
        });
        for (int i = 0; i < 7; i++) {
            int step = i;
            c.after(i, () -> {
                if (done[0] || !s.scraping || !s.footKnown || s.speed < 0.05F) return; // 止まった足からは出さない
                Vec3 at = new Vec3(s.footX[foot], c.pos.y + 0.04, s.footZ[foot]);
                float k = c.scale * (1F - step * 0.09F);
                if (step % 2 == 0) sand(c, at, c.dir, k);
                if (step % 2 == 0) FxDebris.burst((ClientLevel) c.level, ground, at.add(0, 0.05, 0), c.dir.add(0, 0.9, 0).normalize(), 0.45F, 0.16F * k, soft ? 2 : 1, 0.07F, c.random);
            });
        }
    }

    /** 足もとの砂の筋。地面に貼りついて dir へ流れ、7tick で消える。歩み・踏み込み・踏ん張りで共通に使う */
    public static void sand(FxContext c, Vec3 at, Vec3 dir, float k) {
        Vec3 flat = new Vec3(dir.x, 0, dir.z);
        if (flat.lengthSqr() < 1e-4) flat = new Vec3(0, 0, 1);
        Vec3 go = flat.normalize();
        FxRamp dust = c.dustRamp(at);
        float yaw = (float) (Mth.atan2(go.x, go.z) * Mth.RAD_TO_DEG) + 90F + c.rand(-9F, 9F), len = c.rand(0.42F, 0.58F) * k;
        FxStyle line = FxStyle.sprite("wind_streak").ramp(dust).matte().alpha(0.6F);
        c.draw(7, (d, t, age) -> d.decal(line.frameAt(0.15F + 0.8F * t), at.add(go.scale((0.1 + 0.55 * t * (2 - t)) * k)), new Vec3(0, 1, 0), len * (0.7F + 0.6F * t), 0.2F * k, yaw, 0.4F));
        c.emit("dust_kick").ramp(dust).matte().alpha(0.4F, Curve.of(0, 1, 0.4F, 0.8F, 1, 0)).at(at.add(0, 0.06, 0)).dir(go, 24).speed(0.08F, 0.17F * k).drag(0.8F).life(4, 7).size(0.17F * k, 0.25F * k).burst(2);
        c.emit("sand_grain").ramp(dust).matte().at(at.add(0, 0.03, 0)).dir(go.add(0, 0.22, 0), 26).speed(0.09F, 0.24F).gravity(0.03F).streak(1.6F).life(3, 7).size(0.05F, 0.09F).randomStart().burst(4);
    }
}
