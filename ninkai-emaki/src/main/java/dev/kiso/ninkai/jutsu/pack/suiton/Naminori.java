package dev.kiso.ninkai.jutsu.pack.suiton;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Flood;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mixin.input.ServerFlyingAccess;
import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 水遁・波乗り: 足元に湧かせた波に乗って滑る。段差を越え、水の上ではさらに速い。跳ぶと波ごと跳ねる。
 * 触れた敵は押し流され、通った跡はしばらく水浸しになる（雷の導火線になる）。
 * 体の動きは操作する側で計算する（client/jutsu/suiton/NaminoriRide）。ここは当たりと後始末だけを受け持つ。
 */
public final class Naminori extends Jutsu {
    /** 波の高さ。乗り手の足はこの高さに浮く */
    public static final float HEIGHT = 1.5F;

    public Naminori(Properties p) {
        super(p);
    }

    private static final class Ride {
        @Nullable JutsuZone wave;
        Vec3 last = Vec3.ZERO, trail = Vec3.ZERO;
        final Map<Integer, Long> hit = new HashMap<>();
    }

    @Override
    public boolean canCast(JutsuContext ctx) {
        return !ctx.caster.isPassenger() || ctx.fail(Component.translatable("jutsu.ninkai.suiton.naminori.mounted"));
    }

    @Override
    public void toggleOn(JutsuContext ctx) {
        Ride r = ctx.data(Ride.class, Ride::new);
        r.last = r.trail = ctx.caster.position();
        r.wave = JutsuZone.make(ctx, "suiton/naminori/wave").cylinder(1.6F, 2.4F).life(1_000_000).fade(16).attach(ctx.caster).place();
        ctx.sound("suiton.naminori.rise", 1.2F, 1F);
        ctx.later(9, () -> NkAnim.play(ctx.caster, "naminori"));
    }

    @Override
    public void toggleTick(JutsuContext ctx) {
        Ride r = ctx.data(Ride.class);
        LivingEntity who = ctx.caster;
        if (r == null || r.wave == null || r.wave.isRemoved() || who.isPassenger() || who.isFallFlying()) {
            ctx.endToggle();
            return;
        }
        who.resetFallDistance();
        if (who instanceof ServerPlayer p) ((ServerFlyingAccess) p.connection).ninkai$aboveGroundTicks(0);
        Vec3 at = who.position(), step = at.subtract(r.last);
        r.last = at;
        double speed = step.horizontalDistance();
        if (speed > 3) return; // 瞬身などで跳んだ
        Vec3 way = speed > 0.02 ? new Vec3(step.x / speed, 0, step.z / speed) : Vec3.ZERO;
        if (speed > 0.16) {
            long now = ctx.level.getGameTime();
            for (LivingEntity t : ctx.enemies(at.add(way.scale(0.9)).subtract(0, 0.5, 0), 2.0)) {
                if (r.hit.getOrDefault(t.getId(), 0L) > now) continue;
                r.hit.put(t.getId(), now + 14);
                // 進む先へ押し流しつつ、左右へ掻き分ける
                Vec3 side = new Vec3(-way.z, 0, way.x), off = t.position().subtract(at);
                Vec3 push = way.add(side.scale(Math.signum(off.dot(side)) * 0.45)).normalize();
                Hit.of(ctx).share(0.5F).dir(push).knockback(0.7 + speed).launch(0.32).apply(t);
                ctx.fx("bump", Targets.center(t)).dir(push).scale(0.9F).send();
                ctx.soundAt(Targets.center(t), "suiton.suidan.splash", 1.1F, 0.85F);
            }
        }
        // 跡が水浸しになる。水の上には残さない
        if (at.distanceToSqr(r.trail) > 9) {
            r.trail = at;
            Vec3 g = ctx.ground(at, 0.5, 4);
            if (g != null && ctx.level.getFluidState(net.minecraft.core.BlockPos.containing(g.add(0, 0.5, 0))).isEmpty()) Flood.soak(ctx, g, 1.9F, 0.05F, 70);
        }
    }

    @Override
    public void toggleOff(JutsuContext ctx) {
        Ride r = ctx.data(Ride.class);
        if (r == null || r.wave == null) return;
        r.wave.finish();
        NkAnim.stop(ctx.caster, "naminori");
        ctx.sound("suiton.naminori.fall", 1.1F, 1F);
        dev.kiso.ninkai.mobility.Mobility.noFall(ctx.caster, 40);
    }
}
