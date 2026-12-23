package dev.kiso.ninkai.jutsu.pack.raiton;

import dev.kiso.ninkai.combat.Flood;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuAnchor;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 雷遁・雷槍: 掌で雷の十文字槍を練り、目にも留まらぬ速さで投げる。並んだ敵をまとめて貫き、足もとへ雷を走らせる。
 * 突き立った槍はしばらく残り、砕ける時にもう一度放電する（そこから離れるか、敵を留めておくかの駆け引き）。
 */
public final class Raiyari extends Jutsu {
    private static final int STAND = 28;

    public Raiyari(Properties p) {
        super(p);
    }

    /** 1投ぶんの覚え書き */
    private static final class Throw {
        Vec3 first;
        boolean bent;
    }

    @Override
    public void execute(JutsuContext ctx) {
        float k = ctx.charge, size = ctx.byCharge(0.55F, 1F);
        ctx.fxOn("throw").pos(ctx.rightHand()).params(k).send();
        ctx.later(1, () -> {
            Vec3 hand = ctx.rightHand();
            Throw mark = new Throw();
            ctx.sound("raiton.raiyari.throw", 1.3F, 1.12F - 0.14F * k);
            JutsuProjectile.make(ctx, "raiton/raiyari/lance").from(hand).aim(Targets.aimPoint(ctx.caster, 48)).speed(4.6F).radius(0.35F + 0.25F * k).life(11).pierce(12).scale(size).param(k)
                .onHitEntity((p, t) -> pierce(ctx, mark, p, t))
                .onHitBlock((p, h) -> stick(ctx, mark, p, h))
                .shoot();
        });
    }

    private static void pierce(JutsuContext ctx, Throw mark, JutsuProjectile p, LivingEntity t) {
        Vec3 dir = p.velocity().normalize(), at = Targets.center(t);
        ctx.fx("pierce", at).dir(dir).target(t).scale(p.fxScale()).send();
        ctx.soundAt(at, "raiton.raiyari.pierce", 1.2F, 0.95F + ctx.random.nextFloat() * 0.1F);
        p.hit().share(ctx.byCharge(0.35F, 0.78F)).dir(dir).knockback(0.5 + 0.7 * p.fxScale()).launch(0.12).hitstun(10).hitstop(3).heavy().effect(NkEffects.PARALYSIS, 20).apply(t);
        if (mark.first != null || mark.bent) return;
        // 貫いた後は穂先が沈み、数ブロック先の地面へ突き立つ
        mark.bent = true;
        if (dir.y > -0.2) p.setVelocity(dir.add(0, -0.24, 0).normalize().scale(p.velocity().length()));
        // 最初に貫いた相手の足もとから雷が地へ抜ける
        Vec3 g = ctx.ground(t.position(), 1, 3);
        if (g == null) return;
        mark.first = g;
        discharge(ctx, g, new Vec3(0, 1, 0), "land", ctx.byCharge(2F, 4F), ctx.byCharge(0.18F, 0.42F));
    }

    private static void stick(JutsuContext ctx, Throw mark, JutsuProjectile p, BlockHitResult h) {
        Vec3 at = h.getLocation(), n = Vec3.atLowerCornerOf(h.getDirection().getNormal()), back = p.velocity().normalize().scale(-1);
        float r = ctx.byCharge(2F, 4F);
        if (mark.first == null || mark.first.distanceToSqr(at) > 9) discharge(ctx, at, n, "land", r, ctx.byCharge(0.18F, 0.42F));
        if (ctx.charge > 0.7F && n.y > 0.5) Terrain.by(ctx).lining(Terrain.SCORCHED).debris(5, 0.4F).crater(at.add(dirFlat(back).scale(-0.9)), 1.1, 0.6);
        // 地面には立つように、壁には真っすぐ刺さる
        if (n.y > 0.5) back = back.scale(0.55).add(n.scale(0.8)).normalize();
        Vec3 axis = back;
        JutsuAnchor.make(ctx, "raiton/raiyari/stuck").facing(axis).life(STAND).fade(4).scale(p.fxScale()).param(STAND).place(at);
        ctx.later(STAND, () -> discharge(ctx, at, axis, "shatter", r * 0.7F, ctx.byCharge(0.10F, 0.22F)));
    }

    private static Vec3 dirFlat(Vec3 v) {
        Vec3 f = v.multiply(1, 0, 1);
        return f.lengthSqr() < 1.0E-4 ? Vec3.ZERO : f.normalize();
    }

    /** 地を這う放電。濡れていれば水のつながりをどこまでも走る */
    private static void discharge(JutsuContext ctx, Vec3 at, Vec3 dir, String part, float r, float share) {
        Fx.at(ctx.level, "raiton/raiyari/" + part, at).dir(dir).scale(r).range(96).send();
        boolean last = part.equals("shatter");
        ctx.soundAt(at, last ? "raiton.raiyari.shatter" : "raiton.raiyari.land", last ? 1.1F : 1.8F, 0.95F + ctx.random.nextFloat() * 0.1F);
        for (LivingEntity t : ctx.enemies(at, r)) {
            if (t.getY() - at.y > 2.2) continue;
            Hit.of(ctx).share(share).from(at).knockback(0.25).launch(last ? 0.25 : 0.36).effect(NkEffects.PARALYSIS, 25).every("raiyari." + part, 4).apply(t);
        }
        for (LivingEntity t : Flood.conduct(ctx, at, r, r * 2.5)) Hit.of(ctx).share(share * 0.8F).effect(NkEffects.PARALYSIS, 30).every("raiyari." + part, 4).apply(t);
    }
}
