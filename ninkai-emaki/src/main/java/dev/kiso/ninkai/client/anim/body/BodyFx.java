package dev.kiso.ninkai.client.anim.body;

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

/** 踏ん張った足が土を削る: 足の後ろに残る溝、めくれた土くれ、低く前へ流れる土煙 */
final class BodyFx {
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
        if (ground.isAir()) return;
        boolean soft = ground.getSoundType() == net.minecraft.world.level.block.SoundType.GRASS || ground.is(net.minecraft.tags.BlockTags.DIRT) || ground.is(net.minecraft.tags.BlockTags.SAND);
        FxRamp dust = c.dustRamp(c.pos);
        double[] end = {c.pos.x, c.pos.y, c.pos.z};
        boolean[] done = {false};
        int id = s.scrapeId;
        // 溝: 足の通った所だけ黒く沈む。硬い床では浅い擦り跡
        FxStyle groove = FxStyle.sprite("shadow_pool").ramp(SOIL).glow(0).bloom(0).lit(1).alpha(soft ? 0.95F : 0.5F);
        float wide = soft ? 0.13F : 0.09F, wob = c.rand(-3F, 3F);
        c.draw(soft ? 110 : 60, (d, t, age) -> {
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
                if (done[0] || !s.scraping || !s.footKnown) return;
                Vec3 at = new Vec3(s.footX[foot], c.pos.y + 0.04, s.footZ[foot]);
                float k = c.scale * (1F - step * 0.09F);
                c.emit("smoke_poof_small").ramp(dust).matte().at(at.add(c.dir.scale(0.08)).add(0, 0.05, 0)).dir(c.dir.add(0, 0.28, 0), 26).speed(0.06F, 0.2F * k).drag(0.8F).lift(0.006F).life(9, 18)
                    .size(0.12F * k, 0.27F * k).rotation(-40, 40).burst(3);
                c.emit("rock_pebble").ramp(dust).matte().at(at).dir(c.dir.add(0, 0.8, 0), 30).speed(0.1F, 0.24F).gravity(0.045F).bounce(0.35F).life(9, 17).size(0.02F, 0.045F).playSpeed().randomStart().burst(2);
                if (step % 2 == 0) FxDebris.burst((ClientLevel) c.level, ground, at.add(0, 0.05, 0), c.dir.add(0, 0.9, 0).normalize(), 0.45F, 0.16F * k, soft ? 2 : 1, 0.07F, c.random);
            });
        }
    }
}
