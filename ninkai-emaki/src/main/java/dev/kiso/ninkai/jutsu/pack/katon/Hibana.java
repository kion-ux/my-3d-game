package dev.kiso.ninkai.jutsu.pack.katon;

import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 火遁・火花散らし: 線香花火の火花を扇に12発弾く。跳ねてから爆ぜる。近いほど多く当たる。 */
public final class Hibana extends Jutsu {
    private static final int SPARKS = 12;
    /** 1体に効く発数の上限。目の前で全部浴びせても基準の1.2倍まで */
    private static final int CAP = 8;

    private static final class Burns {
        final Map<Integer, Integer> hits = new HashMap<>();
    }

    public Hibana(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 hand = ctx.rightHand(), fwd = ctx.aimFrom(hand, 12), side = ctx.right(), up = side.cross(fwd).normalize();
        Burns burns = ctx.data(Burns.class, Burns::new);
        ctx.fxOn("flick").pos(hand).dir(fwd).send();
        ctx.sound("katon.hibana.cast", 0.9F, 0.95F + ctx.random.nextFloat() * 0.12F);
        for (int i = 0; i < SPARKS; i++) {
            float yaw = ((i + ctx.random.nextFloat()) / SPARKS - 0.5F) * 45 * Mth.DEG_TO_RAD, lift = (ctx.random.nextFloat() * 13 - 2.5F) * Mth.DEG_TO_RAD;
            Vec3 dir = fwd.add(side.scale(Math.tan(yaw))).add(up.scale(Math.tan(lift)));
            JutsuProjectile.make(ctx, "katon/hibana/spark").from(hand).direction(dir).speed(0.80F + ctx.random.nextFloat() * 0.40F).gravity(0.040F).drag(0.97F).radius(0.24F).bounce(2, 0.55F)
                .life(14 + ctx.random.nextInt(9)).param(i)
                .onHitEntity((p, t) -> {
                    if (burns.hits.merge(t.getId(), 1, Integer::sum) <= CAP) p.hit().share(0.15F).knockback(0.10).fire(40).apply(t);
                })
                .onImpact(p -> pop(ctx, p)).burstOnExpire().shoot();
        }
        ctx.later(13, () -> ctx.soundAt(ctx.rightHand(), "katon.hibana.drop", 0.35F, 1F));
    }

    private static void pop(JutsuContext ctx, JutsuProjectile p) {
        ctx.fx("pop", p.position()).dir(p.velocity()).range(48).send();
        ctx.soundAt(p.position(), "katon.hibana.pop", 0.55F, 0.9F + ctx.random.nextFloat() * 0.35F);
    }
}
