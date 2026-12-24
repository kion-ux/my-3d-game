package dev.kiso.ninkai.jutsu.pack.futon;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mixin.input.ServerFlyingAccess;
import dev.kiso.ninkai.mobility.Mobility;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 風遁・風乗り: 風袋に風を孕ませて舞い上がり、見た方へ滑空する。
 * 下を向けば速くなり、上を向けばその速さで昇る。袋には三息ぶんの風が入っていて、跳ぶ操作で一息ずつ吹き出して昇る。
 * 火や溶岩の上では熱に持ち上げられる。しゃがむと袋を畳んで急降下し、着地の風で周りを押しのける。
 * 体の動きは操作する側で計算する（client/jutsu/futon/KazenoriRide）。ここは風の当たりと後始末だけを受け持つ。
 */
public final class Kazenori extends Jutsu {
    /** 袋に入る風の数 */
    public static final int BREATHS = 3;
    /** 舞い上がりの初速 */
    public static final double RISE = 1.22;
    /** 舞い上がるまでの溜め（tick） */
    public static final int CROUCH = 3;

    public Kazenori(Properties p) {
        super(p);
    }

    private static final class Flight {
        @Nullable JutsuZone bag;
        Vec3 last = Vec3.ZERO;
        double vy, fastest;
        float yaw;
        int breaths = BREATHS, puff, lean = 9;
        boolean landed;
    }

    @Override
    public boolean canCast(JutsuContext ctx) {
        if (ctx.caster.isPassenger()) return ctx.fail(Component.translatable("jutsu.ninkai.futon.kazenori.mounted"));
        return !ctx.caster.isInWater() || ctx.fail(Component.translatable("jutsu.ninkai.futon.kazenori.wet"));
    }

    @Override
    public void toggleOn(JutsuContext ctx) {
        Flight f = ctx.data(Flight.class, Flight::new);
        f.last = ctx.caster.position();
        f.yaw = ctx.caster.getYRot();
        f.bag = JutsuZone.make(ctx, "futon/kazenori/bag").cylinder(1, 2).param(BREATHS).life(1_000_000).fade(14).attach(ctx.caster).place();
        Mobility.noFall(ctx.caster, 60);
        ctx.later(CROUCH, () -> {
            Vec3 at = ctx.groundOr(ctx.caster.position(), 1, 3);
            ctx.fxOn("rise").pos(at).dir(ctx.forward()).scale(1).send();
            ctx.sound("futon.kazenori.rise", 1.1F, 1F);
            shove(ctx, at, 3.0, 0.35F, 0.75, 0.42);
        });
        ctx.later(7, () -> lean(ctx, f, 0));
    }

    /** 足元から噴く風が周りの敵を押しのけ、軽い物を飛ばす */
    private static void shove(JutsuContext ctx, Vec3 at, double r, float share, double push, double up) {
        for (LivingEntity t : ctx.enemies(at, r)) Hit.of(ctx).share(share).from(at).knockback(push).launch(up).apply(t);
        Terrain.by(ctx).debris(5, 0.25F).clearPlants(at, r * 0.6);
    }

    @Override
    public void toggleTick(JutsuContext ctx) {
        Flight f = ctx.data(Flight.class);
        LivingEntity who = ctx.caster;
        if (f == null || f.bag == null || f.bag.isRemoved() || who.isPassenger() || who.isFallFlying() || who.isInWater() || who.isInLava()) {
            ctx.endToggle();
            return;
        }
        who.resetFallDistance();
        if (who instanceof ServerPlayer p) ((ServerFlyingAccess) p.connection).ninkai$aboveGroundTicks(0);
        Vec3 at = who.position(), step = at.subtract(f.last);
        f.last = at;
        if (step.lengthSqr() > 16) { // 瞬身などで跳んだ
            f.vy = 0;
            return;
        }
        if (f.puff > 0) f.puff--;
        // 一息吹いた: 急に昇り始めたので分かる
        if (ctx.tick > 14 && f.puff == 0 && f.breaths > 0 && step.y - f.vy > 0.26 && step.y > 0.30) {
            f.puff = 9;
            f.bag.setParam(--f.breaths);
            ctx.fxOn("puff").pos(at).dir(step.normalize()).send();
            ctx.sound("futon.kazenori.puff", 1F, 0.94F + 0.09F * f.breaths);
            for (LivingEntity t : ctx.enemies(at.subtract(0, 2, 0), 2.6)) Hit.of(ctx).share(0.25F).push(new Vec3(0, -0.4, 0)).knockback(0.5).apply(t);
        }
        f.vy = step.y;
        f.fastest = Math.max(f.fastest * 0.9, -step.y);
        float turn = Mth.wrapDegrees(who.getYRot() - f.yaw);
        f.yaw = who.getYRot();
        if (ctx.tick > 8 && ctx.tick % 4 == 0) lean(ctx, f, turn > 2.2F ? 1 : turn < -2.2F ? -1 : 0);
        if (ctx.tick > 12 && who.onGround()) {
            f.landed = true;
            ctx.endToggle();
        }
    }

    /** 曲がる方へ体を傾ける */
    private static void lean(JutsuContext ctx, Flight f, int to) {
        if (f.lean == to || f.bag == null || f.bag.ending()) return;
        f.lean = to;
        NkAnim.play(ctx.caster, name(to));
    }

    private static String name(int lean) {
        return lean == 0 ? "kazenori" : lean > 0 ? "kazenori_r" : "kazenori_l";
    }

    @Override
    public void toggleOff(JutsuContext ctx) {
        Flight f = ctx.data(Flight.class);
        if (f == null || f.bag == null) return;
        f.bag.finish();
        for (int i = -1; i <= 1; i++) NkAnim.stop(ctx.caster, name(i));
        Mobility.noFall(ctx.caster, 60);
        if (ctx.aborted()) return;
        Vec3 at = ctx.ground(ctx.caster.position(), 0.5, 1.5);
        if (f.landed && at != null) {
            float hard = Mth.clamp((float) (f.fastest - 0.25) / 0.8F, 0, 1);
            ctx.fxOn("land").pos(at).scale(0.75F + 0.75F * hard).params(hard).send();
            ctx.soundAt(at, "futon.kazenori.land", 0.8F + 0.5F * hard, 1.08F - 0.16F * hard);
            if (hard > 0.35F) shove(ctx, at, 2.6 + 1.6 * hard, 0.35F + 0.45F * hard, 0.6 + 0.7 * hard, 0.32 + 0.2 * hard);
        } else {
            ctx.fx("fold", Targets.center(ctx.caster)).send();
            ctx.sound("futon.kazenori.fold", 0.8F, 1F);
        }
    }
}
