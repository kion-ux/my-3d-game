package dev.kiso.ninkai.jutsu.pack.raiton;

import dev.kiso.ninkai.combat.Flood;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuAnchor;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 雷遁・雷針: 指に挟んだ雷の針を3本ずつ、右手・左手と2度投げる。刺さるほど足が鈍り、3本目で糸が締まって体が固まる。
 * 地に刺さった針は2秒残り、張った糸に触れた者を痺れさせる。
 */
public final class Raishin extends Jutsu {
    private static final int STAY = 40;

    public Raishin(Properties p) {
        super(p);
    }

    /** 1回の術の針: 誰に何本刺さったか、どこに残っているか */
    private static final class Needles {
        final Map<Integer, Integer> count = new HashMap<>();
        final List<JutsuAnchor> stuck = new ArrayList<>();
    }

    @Override
    public void execute(JutsuContext ctx) {
        ctx.anim("raishin_throw");
        ctx.fxOn("hold").params(1, 3).send();
        ctx.later(3, () -> volley(ctx, true));
        ctx.later(6, () -> ctx.fxOn("hold").params(0, 4).send());
        ctx.later(10, () -> volley(ctx, false));
    }

    private static void volley(JutsuContext ctx, boolean right) {
        Needles n = ctx.data(Needles.class, Needles::new);
        Vec3 hand = ctx.hand(right), aim = Targets.aimPoint(ctx.caster, 30), to = aim.subtract(hand).normalize(), side = ctx.right(), up = side.cross(to).normalize();
        ctx.sound("raiton.raishin.throw", 1F, right ? 1F : 1.12F);
        for (int k = -1; k <= 1; k++) {
            // 1投目は▽、2投目は△に散る。的の所での開きは距離によらず一定
            Vec3 off = side.scale(k * 0.34).add(up.scale((k == 0 ? -0.36 : 0.24) * (right ? 1 : -1)));
            JutsuProjectile.make(ctx, "raiton/raishin/needle").from(hand.add(side.scale(k * 0.14))).aim(aim.add(off)).speed(2F).radius(0.30F).life(18).param(k)
                .onHitEntity((p, t) -> pierce(ctx, n, p, t))
                .onHitBlock((p, h) -> plant(ctx, n, p, h.getLocation()))
                .shoot();
        }
    }

    private static void pierce(JutsuContext ctx, Needles n, JutsuProjectile p, LivingEntity t) {
        Vec3 at = p.position(), back = p.velocity().normalize().scale(-1);
        ctx.fx("prick", at).dir(back).send();
        ctx.soundAt(at, "raiton.raishin.stick", 0.9F, 0.95F + ctx.random.nextFloat() * 0.15F);
        int had = n.count.getOrDefault(t.getId(), 0);
        if (!p.hit().share(0.17F).knockback(0.10).hitstun(4).effect(MobEffects.MOVEMENT_SLOWDOWN, 50, Math.min(3, had)).silent().apply(t).landed()) return;
        n.count.put(t.getId(), had + 1);
        float height = (float) Mth.clamp((at.y - t.getY()) / t.getBbHeight(), 0.25, 0.85);
        n.stuck.add(JutsuAnchor.make(ctx, "raiton/raishin/stuck").facing(back).life(STAY).fade(8).param(p.fxParam()).onTick(a -> discharge(ctx, n, a)).stick(t, height));
        if (had + 1 == 3) {
            // 糸が締まる
            ctx.fxOn(t, "sew").target(t).send();
            ctx.soundAt(at, "raiton.raishin.sew", 1F, 1F);
            Hit.of(ctx).share(0.16F).knockback(0).hitstun(10).effect(NkEffects.PARALYSIS, 45).apply(t);
        }
        wet(ctx, t.position());
    }

    private static void plant(JutsuContext ctx, Needles n, JutsuProjectile p, Vec3 at) {
        Vec3 back = p.velocity().normalize().scale(-1);
        ctx.fx("prick", at).dir(back).params(1).send();
        ctx.soundAt(at, "raiton.raishin.stick", 0.7F, 0.85F + ctx.random.nextFloat() * 0.1F);
        n.stuck.add(JutsuAnchor.make(ctx, "raiton/raishin/stuck").facing(back).life(STAY).fade(8).onTick(a -> discharge(ctx, n, a)).place(at));
        wet(ctx, at);
    }

    /** 刺さった針と、隣の針へ張った糸の放電 */
    private static void discharge(JutsuContext ctx, Needles n, JutsuAnchor a) {
        if (a.ending() || a.age() % 5 != 4) return;
        if (a.age() % 20 == 9) ctx.soundAt(a.position(), "raiton.spark", 0.25F, 1.5F);
        for (LivingEntity t : ctx.enemies(a.position(), 0.8)) shock(ctx, a, t);
        for (JutsuAnchor b : n.stuck) {
            if (b == a || b.isRemoved() || b.ending() || b.getId() < a.getId() || b.distanceToSqr(a) > 14) continue;
            for (LivingEntity t : Targets.capsule(ctx.caster, ctx.level, a.position(), b.position(), 0.25)) shock(ctx, a, t);
        }
    }

    private static void shock(JutsuContext ctx, JutsuAnchor a, LivingEntity t) {
        a.hit().share(0.05F).knockback(0).effect(NkEffects.PARALYSIS, 12).silent().every("raishin", 10).apply(t);
    }

    /** 濡れた所へ刺されば水を伝う */
    private static void wet(JutsuContext ctx, Vec3 at) {
        for (LivingEntity t : Flood.conduct(ctx, at, 1.5, 7)) Hit.of(ctx).share(0.08F).effect(NkEffects.PARALYSIS, 15).every("raishin.wet", 6).apply(t);
    }
}
