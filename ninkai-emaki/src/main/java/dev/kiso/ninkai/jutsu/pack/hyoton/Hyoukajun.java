package dev.kiso.ninkai.jutsu.pack.hyoton;

import dev.kiso.ninkai.combat.Defense;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 氷遁・氷華盾: 両の掌の先に八重の氷の花が開き、前からの攻めを受け止める。受けきれなくなるか追撃で、花弁は破片となって前へ飛ぶ。 */
public final class Hyoukajun extends Jutsu {
    public static final int TAMOTSU = 110;
    private static final float KATASA = 24F;

    public Hyoukajun(Properties p) {
        super(p);
    }

    private static final class Hana {
        float left = KATASA;
        boolean gone;
    }

    @Override
    public FollowUp followUp() {
        return new FollowUp("jutsu.ninkai.hyoton.hyoukajun.follow", 9, TAMOTSU - 14, ctx -> chirasu(ctx, true));
    }

    @Override
    public void execute(JutsuContext ctx) {
        Hana h = ctx.data(Hana.class, Hana::new);
        LivingEntity me = ctx.caster;
        ctx.fxOn("saku").dir(ctx.forward()).params(TAMOTSU).range(80).send();
        ctx.sound("hyoton.hyoukajun.saku", 1.3F, 1F);
        Defense.add(me, "hyoukajun", TAMOTSU, (who, source, amount) -> {
            if (h.gone || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || source.is(DamageTypeTags.BYPASSES_SHIELD)) return amount;
            Vec3 from = source.getSourcePosition();
            if (from == null) return amount;
            Vec3 to = from.subtract(who.position()).multiply(1, 0, 1), face = Vec3.directionFromRotation(0, who.getYRot());
            // 花が覆うのは、向いている側だけ
            if (to.lengthSqr() > 0.04 && to.normalize().dot(face) < 0.25) return amount;
            h.left -= amount;
            ctx.fxOn("uke").dir(to.normalize()).params(Math.max(0, h.left / KATASA)).range(64).send();
            ctx.sound("hyoton.hyoukajun.uke", 1.2F, 1F + 0.25F * (1 - Math.max(0, h.left / KATASA)));
            if (h.left <= 0) ctx.later(0, () -> chirasu(ctx, true));
            return Defense.BLOCK;
        });
        ctx.later(TAMOTSU, () -> chirasu(ctx, false));
    }

    private static void chirasu(JutsuContext ctx, boolean fly) {
        Hana h = ctx.data(Hana.class, Hana::new);
        if (h.gone) return;
        h.gone = true;
        ctx.closeFollowUp();
        Defense.remove(ctx.caster, "hyoukajun");
        Vec3 dir = ctx.look(), eye = ctx.eye().subtract(0, 0.35, 0);
        ctx.fxOn("chiru").dir(dir).params(fly ? 1 : 0).range(80).send();
        ctx.sound("hyoton.hyoukajun.chiru", fly ? 1.8F : 0.9F, fly ? 1F : 1.15F);
        if (!fly) return;
        ctx.anim("cast_double_palm");
        // 花弁は三つの輪の順に届く
        for (int i = 0; i < 3; i++) {
            int k = i;
            ctx.later(1 + i * 3, () -> {
                for (LivingEntity t : ctx.enemiesInCone(eye, dir, 5 + 3 * k, 30))
                    Hit.of(ctx).share(0.40F).from(eye).dir(dir).knockback(0.25).chill(1).every("hyoukajun", 2).apply(t);
            });
        }
        for (LivingEntity t : ctx.enemiesInCone(eye, dir, 11, 30)) ctx.later(4, () -> ctx.soundAt(Targets.center(t), "hyoton.hit", 1F, 1F));
    }
}
