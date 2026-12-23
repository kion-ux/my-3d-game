package dev.kiso.ninkai.jutsu.pack.katon;

import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 火遁・紅蓮大玉: 溜めるほど大きな火球を吐く。通った地面を焦がし、着弾で火柱と衝撃の輪を上げる。 */
public final class GurenOhdama extends Jutsu {
    public GurenOhdama(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        float r = ctx.byCharge(0.9F, 2.7F);
        Vec3 mouth = ctx.mouth();
        Vec3 dir = ctx.aimFrom(mouth, 48);
        ctx.fxOn("breath").pos(mouth).dir(dir).scale(r).send();
        ctx.sound("katon.guren_ohdama.breath", 1.2F, 1.1F - 0.25F * ctx.charge);
        // 吐いた息が膨らんで玉になってから飛び出す
        ctx.later(3, () -> JutsuProjectile.make(ctx, "katon/guren_ohdama/ball").from(mouth.add(dir.scale(0.8 + r * 0.8))).speed(ctx.byCharge(1.15F, 0.85F)).radius(r * 0.9F).life(60).scale(r)
            .onHitEntity((p, t) -> p.hit().share(0.5F).knockback(0.8).fire(80).heavy().apply(t))
            .onImpact(p -> burst(ctx, p)).burstOnExpire().shoot());
    }

    private static void burst(JutsuContext ctx, JutsuProjectile p) {
        Vec3 at = p.position();
        float r = p.fxScale();
        Fx.at(p.serverLevel(), "katon/guren_ohdama/burst", at).dir(p.velocity().lengthSqr() < 1.0E-4 ? ctx.look() : p.velocity().normalize()).scale(r).range(128).send();
        ctx.soundAt(at, "katon.guren_ohdama.burst", 2.5F, 1.1F - 0.1F * r);
        for (LivingEntity t : ctx.enemies(at, r * 2.3)) p.hit().share(0.75F).from(at).knockback(0.7 + r * 0.25).launch(0.3 + r * 0.06).fire(100).heavy().apply(t);
        Vec3 ground = ctx.ground(at, 1, r + 1.5);
        if (ground == null) return;
        if (r > 1.2F) Terrain.by(ctx).lining(Terrain.SCORCHED).debris(Mth.ceil(r * 7), 0.5F + r * 0.1F).crater(ground, r * 1.15, r * 0.55);
        Terrain.by(ctx).ignite(ground, r * 2, 0.18F);
    }
}
