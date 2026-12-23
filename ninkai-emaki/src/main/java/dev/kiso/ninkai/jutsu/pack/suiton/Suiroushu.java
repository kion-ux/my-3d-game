package dev.kiso.ninkai.jutsu.pack.suiton;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Flood;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.HashSet;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 水遁・水牢珠: 狙った相手を水の珠に封じ、手をかざす間は吊るし続ける。視線を動かすと珠も付いてくるので、
 * 仲間の前へ運ぶ・他の敵にぶつける・高い所から落とす、ができる。離すと水が落ち、波が輪になって広がる。
 */
public final class Suiroushu extends Jutsu {
    public static final float RADIUS = 1.5F;
    private static final double REACH = 15;

    public Suiroushu(Properties p) {
        super(p);
    }

    private static final class Held {
        @Nullable LivingEntity who;
        @Nullable JutsuZone orb;
        Vec3 at = Vec3.ZERO;
        double far;
        float size = RADIUS;
        final Set<Integer> bumped = new HashSet<>();
    }

    @Override
    public boolean canCast(JutsuContext ctx) {
        return ctx.target(REACH, 20F) != null || ctx.fail(Component.translatable("jutsu.ninkai.suiton.suiroushu.none"));
    }

    @Override
    public void channelStart(JutsuContext ctx) {
        LivingEntity t = ctx.target(REACH + 3, 26F);
        if (t == null) {
            ctx.endChannel();
            return;
        }
        Held h = ctx.data(Held.class, Held::new);
        h.who = t;
        h.size = Mth.clamp(t.getBbHeight() * 0.62F + 0.35F, RADIUS, 3.2F);
        h.at = Targets.center(t);
        h.far = Mth.clamp(h.at.distanceTo(ctx.eye()), 3.5, REACH);
        h.orb = JutsuZone.make(ctx, "suiton/suiroushu/orb").sphere(h.size).scale(h.size).param(t.getId()).life(maxChannelTicks() + 20).fade(16).place(h.at);
        ctx.sound("suiton.suiroushu.cast", 1.1F, 1F);
        // 逃げ足を止めるのは水が足元から立った時から。当たりの頭はここでそろえる
        Hit.of(ctx).share(0.12F).from(h.at).knockback(0).effect(NkEffects.BOUND, 24).silent().apply(t);
    }

    @Override
    public void channelTick(JutsuContext ctx) {
        Held h = ctx.data(Held.class);
        if (h == null || h.who == null || h.orb == null || h.orb.isRemoved() || !h.who.isAlive() || h.who.level() != ctx.level || h.at.distanceTo(ctx.eye()) > REACH + 7) {
            ctx.endChannel();
            return;
        }
        LivingEntity t = h.who;
        boolean heavy = Boss.is(t);
        // 珠は視線の先へゆっくり寄っていく。壁や地面の手前で止まる
        Vec3 want = ctx.eye().add(ctx.look().scale(h.far));
        Vec3 g = ctx.ground(want.add(0, 1, 0), 3, 8);
        double floor = g == null ? -1.0E9 : g.y + h.size + 0.45;
        want = new Vec3(want.x, Math.max(want.y, floor), want.z);
        Vec3 step = want.subtract(h.at);
        double max = ctx.tick < 8 ? 0.10 : heavy ? 0.03 : 0.24;
        if (step.length() > max) step = step.normalize().scale(max);
        AABB core = AABB.ofSize(h.at.add(step), 0.9, Math.min(1.8, t.getBbHeight()), 0.9);
        if (ctx.level.noCollision(core)) h.at = h.at.add(step);
        else if (ctx.level.noCollision(core.move(-step.x, 0, -step.z))) h.at = h.at.add(0, step.y, 0);
        h.orb.setPos(h.at.x, h.at.y, h.at.z);
        hold(t, h.at, heavy);
        if (ctx.tick % 10 == 0) {
            Hit.of(ctx).share(0.10F).from(h.at).knockback(0).effect(NkEffects.BOUND, 16).silent().apply(t);
            t.setAirSupply(Math.max(0, t.getAirSupply() - 40));
        }
        if (ctx.tick > 8 && step.length() > 0.12) {
            // 運ばれる珠に触れた他の敵は弾き飛ばされる
            for (LivingEntity o : ctx.enemies(h.at, h.size + 0.2)) {
                if (o == t || !h.bumped.add(o.getId())) continue;
                Hit.of(ctx).share(0.4F).from(h.at).dir(step.normalize()).knockback(0.9).launch(0.3).apply(o);
                ctx.soundAt(Targets.center(o), "suiton.suidan.splash", 1F, 0.8F);
            }
        }
    }

    /** 珠の中心へ吊るし、ゆっくり回す */
    private static void hold(LivingEntity t, Vec3 at, boolean heavy) {
        Vec3 d = at.subtract(Targets.center(t));
        t.setDeltaMovement(d.scale(heavy ? 0.12 : 0.45).add(0, t.isNoGravity() || heavy ? 0 : 0.04, 0));
        t.hurtMarked = true;
        t.resetFallDistance();
        if (!(t instanceof net.minecraft.world.entity.player.Player) && !heavy) {
            float y = t.getYRot() + 4.5F;
            t.setYRot(y);
            t.setYBodyRot(y);
            t.setYHeadRot(y);
        }
    }

    @Override
    public void channelEnd(JutsuContext ctx) {
        Held h = ctx.data(Held.class);
        if (h == null || h.orb == null) return;
        h.orb.finish();
        Vec3 g = ctx.ground(h.at, 0.2, 9), at = g == null ? h.at.subtract(0, h.size, 0) : g;
        int fall = Mth.clamp(Mth.ceil(Math.sqrt(Math.max(0, h.at.y - h.size - at.y) / 0.045)), 2, 14);
        LivingEntity t = h.who;
        boolean aborted = ctx.aborted();
        if (t != null && t.isAlive()) t.removeEffect(NkEffects.BOUND);
        // 水が地に落ちた瞬間に、飛沫と波と当たりをそろえる
        ctx.detached(fall, 1, 1, i -> {
            Fx.at(ctx.level, "suiton/suiroushu/fall", at).scale(h.size).range(80).send();
            ctx.soundAt(at, "suiton.suiroushu.fall", 1.5F, 1F);
            if (g != null) Flood.soak(ctx, at, h.size * 2.4F, 0.10F, 200);
            if (aborted) return;
            for (LivingEntity o : ctx.enemies(at.add(0, 0.6, 0), h.size * 2.2)) {
                Hit.of(ctx).share(o == t ? 0.35F : 0.25F).from(at).knockback(o == t ? 0.2 : 0.8).launch(o == t ? 0 : 0.25).apply(o);
            }
        });
    }
}
