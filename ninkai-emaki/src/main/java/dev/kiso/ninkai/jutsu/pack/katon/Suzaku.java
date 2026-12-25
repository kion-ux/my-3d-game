package dev.kiso.ninkai.jutsu.pack.katon;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.CastManager;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 火遁・朱雀天翔: 背から羽化した炎の神鳥が頭上を渡り、天から獲物へ落ちる。
 * 急降下に入るまでは獲物を追い、入ってからは動かない（走れば直撃は避けられるが、十字に走る炎の翼が逃げ道を塞ぐ）。
 * 術者は燃え残りの羽を浴びて3秒だけ傷が癒える。火遁でただ一つ、癒やしのある術。
 */
public final class Suzaku extends Jutsu {
    /** 頭上を渡る / 天で翼を張る / 急降下に入る / 落ちる（tick）。見た目もこの値を使う */
    public static final int PASS = 27, APEX = 38, DIVE = 43, HIT = 48;
    /** 十字の腕の長さと、炎が先へ届くまでのtick */
    public static final float ARM = 11F;
    public static final int RUN = 6;
    private static final double REACH = 28, CORE = 4.6, SKY = 22;

    public Suzaku(Properties p) {
        super(p);
    }

    /** 頭の上の空き（ブロック）。洞窟では鳥が小さく低く飛ぶ */
    public static double headroom(Level level, Vec3 from, double max) {
        HitResult h = level.clip(new ClipContext(from, from.add(0, max, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
        return h.getType() == HitResult.Type.MISS ? max : h.getLocation().y - from.y;
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity prey = ctx.target(REACH, 14);
        Vec3 at = prey != null ? ctx.groundOr(prey.position(), 1, 12) : ctx.aimGround(REACH);
        double room = Math.min(headroom(ctx.level, ctx.eye(), SKY), headroom(ctx.level, at.add(0, 1, 0), SKY));
        CutGuard.offer(ctx, HIT + 10);
        ctx.sound("katon.suzaku.unfold", 1.6F, 1F);
        // 天を指したまま見送り、落とす時に腕を振り下ろす
        ctx.later(13, () -> pose(ctx, "suzaku_miokuri"));
        ctx.later(DIVE - 4, () -> pose(ctx, "cast_sweep_down"));
        ctx.later(PASS - 9, () -> ctx.sound("katon.suzaku.pass", 2.2F, 1F));
        JutsuZone.make(ctx, "katon/suzaku/bird").cylinder(3, 4).param((float) room).life(HIT + 20).fade(10).onTick(z -> fly(ctx, z, prey)).place(at);
    }

    private static void pose(JutsuContext ctx, String clip) {
        if (ctx.caster.isAlive() && !CastManager.isBusy(ctx.caster) && !ctx.caster.swinging) ctx.anim(clip);
    }

    private static void fly(JutsuContext ctx, JutsuZone z, LivingEntity prey) {
        if (!ctx.caster.isAlive() || ctx.caster.isRemoved() || ctx.caster.level() != z.level()) {
            z.finish();
            return;
        }
        Vec3 v = Vec3.ZERO;
        if (z.age() < DIVE && prey != null && prey.isAlive() && prey.level() == z.level() && prey.distanceToSqr(ctx.caster) < 44 * 44) {
            Vec3 want = ctx.groundOr(prey.position(), 1, 12).subtract(z.position());
            if (want.lengthSqr() > 0.02) v = want.length() > 0.7 ? want.normalize().scale(0.7) : want;
        }
        if (v.distanceToSqr(z.velocity()) > 1e-4) z.setVelocity(v);
        if (z.age() == APEX) ctx.soundAt(ctx.eye().lerp(z.position(), 0.5).add(0, 4, 0), "katon.suzaku.cry", 2.4F, 1F);
        if (z.age() == HIT) {
            strike(ctx, z.position());
            z.finish();
        }
    }

    /** 着弾点から外へ。術者の側へは飛ばさず、技の進む向きへ寄せる */
    static Vec3 away(Vec3 at, Vec3 t, Vec3 fwd) {
        Vec3 d = t.subtract(at).multiply(1, 0, 1);
        d = d.lengthSqr() < 0.04 ? fwd : d.normalize();
        double back = d.dot(fwd);
        if (back < 0) d = d.subtract(fwd.scale(back));
        return d.add(fwd.scale(0.6)).normalize();
    }

    private static void strike(JutsuContext ctx, Vec3 at) {
        Vec3 f = at.subtract(ctx.caster.position()).multiply(1, 0, 1);
        Vec3 fwd = f.lengthSqr() < 0.5 ? ctx.forward() : f.normalize(), side = new Vec3(-fwd.z, 0, fwd.x), eye = at.add(0, 1, 0);
        // 術者へ向かう腕は、足元の手前で止める
        float back = (float) Mth.clamp(Math.sqrt(f.lengthSqr()) - 2.8, 0, ARM);
        ctx.fx("fall", at).params(back).dir(fwd).scale((float) Mth.clamp(headroom(ctx.level, eye, SKY) / SKY, 0.3, 1)).range(160).send();
        ctx.soundAt(at, "katon.suzaku.fall", 3F, 1F);
        Set<Integer> done = new HashSet<>();
        for (LivingEntity t : ctx.enemies(eye, CORE)) {
            if (!Targets.lineOfSight(ctx.level, eye, t)) continue;
            done.add(t.getId());
            Hit.of(ctx).share(0.95F).from(at).dir(away(at, t.position(), fwd)).knockback(1.2).launch(0.72).fire(140).heavy().apply(t);
        }
        // 十字に走る炎の翼。先端が届いた順に当たる
        Vec3[] ways = {fwd, fwd.scale(-1), side, side.scale(-1)};
        ctx.every(RUN, 1, i -> {
            double a = i == 0 ? 0 : 2 + (ARM - 2) * i / RUN, b = 2 + (ARM - 2) * (i + 1.0) / RUN;
            for (Vec3 w : ways) {
                if (w == ways[1] && b > back) continue;
                Vec3 tip = ctx.groundOr(at.add(w.scale(b)).add(0, 1, 0), 2, 5), root = ctx.groundOr(at.add(w.scale(a)).add(0, 1, 0), 2, 5);
                if (!Targets.clear(ctx.level, eye.add(0, 1, 0), tip.add(0, 1.6, 0), ctx.caster)) continue;
                for (LivingEntity t : Targets.capsule(ctx.caster, ctx.level, root.add(0, 0.9, 0), tip.add(0, 0.9, 0), 1.3)) {
                    if (done.add(t.getId())) Hit.of(ctx).share(0.5F).from(at).dir(w).knockback(0.8).launch(0.4).fire(100).apply(t);
                }
                Terrain g = Terrain.by(ctx);
                g.clearPlants(tip, 1.4);
                g.surface(tip, 1.2, Terrain.SCORCHED);
                if (ctx.level.getFluidState(net.minecraft.core.BlockPos.containing(tip.x, tip.y - 0.1, tip.z)).isEmpty()) g.ignite(tip, 1.2, 0.30F);
            }
        });
        // 破片は fall の絵が出す（共通の土煙は、立ち上がる朱雀を隠すので使わない）
        Terrain.by(ctx).lining(Terrain.SCORCHED).debris(0, 0).crater(at, 3.0, 1.5);
        // 燃え残りの羽が術者に降る
        ctx.later(8, () -> {
            ctx.caster.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 2, false, false, true));
            ctx.fxOn("mercy").send();
            ctx.sound("katon.suzaku.mercy", 1F, 1F);
        });
    }
}
