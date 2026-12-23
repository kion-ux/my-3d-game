package dev.kiso.ninkai.jutsu.pack.suiton;

import dev.kiso.ninkai.combat.Flood;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.world.phys.Vec3;

/** 水遁・水弾: 三つ続けて吹く水玉。当たった所に小さな水たまりが残り、重ねて撃つほど雷の通り道が広がる。 */
public final class Suidan extends Jutsu {
    public Suidan(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        shot(ctx, 0);
        ctx.later(4, () -> shot(ctx, 1));
        ctx.later(8, () -> shot(ctx, 2));
    }

    /** 三つ続けて吹く。一つごとに狙い直すので、振りながら撃てば散らせる。最後の一つは大きい */
    private static void shot(JutsuContext ctx, int i) {
        boolean last = i == 2;
        float size = last ? 1.3F : 0.95F;
        Vec3 mouth = ctx.mouth(), dir = ctx.aimFrom(mouth, 40);
        ctx.fxOn("spit").pos(mouth).dir(dir).scale(last ? 1.2F : 0.9F).send();
        ctx.sound("suiton.suidan.shot", 0.9F, (last ? 0.88F : 1.02F + 0.06F * i) + ctx.random.nextFloat() * 0.06F);
        // 当たった面の向き。王冠がその面から立つ
        Vec3[] face = {null};
        JutsuProjectile.make(ctx, "suiton/suidan/ball").from(mouth.add(dir.scale(0.45))).direction(dir).speed(1.35F).gravity(0.008F).radius(0.32F * size).scale(size).life(46).hitsWater()
            .onHitEntity((p, t) -> p.hit().share(last ? 0.44F : 0.28F).knockback(last ? 0.45 : 0.10).launch(last ? 0.10 : 0).apply(t))
            .onHitBlock((p, h) -> face[0] = Vec3.atLowerCornerOf(h.getDirection().getNormal()))
            .onImpact(p -> splash(ctx, p, face[0], size)).shoot();
    }

    private static void splash(JutsuContext ctx, JutsuProjectile p, Vec3 face, float size) {
        Vec3 at = p.position(), n = face != null ? face : p.velocity().normalize().scale(-1).add(0, 0.75, 0).normalize();
        Fx.at(p.serverLevel(), "suiton/suidan/splash", at.add(n.scale(0.05))).dir(n).scale(face == null ? size : 0.8F * size).send();
        ctx.soundAt(at, "suiton.suidan.splash", 1F, 0.95F + ctx.random.nextFloat() * 0.15F);
        Vec3 g = ctx.ground(at.add(n.scale(0.3)), 0.5, 2.6);
        if (g != null) Flood.soak(ctx, g, 1.35F, 0.04F, 130);
    }
}
