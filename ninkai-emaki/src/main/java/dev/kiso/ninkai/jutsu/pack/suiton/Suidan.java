package dev.kiso.ninkai.jutsu.pack.suiton;

import dev.kiso.ninkai.combat.Flood;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.world.phys.Vec3;

/** 水遁・水弾: 連射できる水玉。当たった所に小さな水たまりが残り、重ねて撃つほど雷の通り道が広がる。 */
public final class Suidan extends Jutsu {
    public Suidan(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 mouth = ctx.mouth(), dir = ctx.aimFrom(mouth, 40);
        ctx.fxOn("spit").pos(mouth).dir(dir).send();
        ctx.sound("suiton.suidan.shot", 1F, 0.95F + ctx.random.nextFloat() * 0.12F);
        // 当たった面の向き。王冠がその面から立つ
        Vec3[] face = {null};
        ctx.later(1, () -> JutsuProjectile.make(ctx, "suiton/suidan/ball").from(mouth.add(dir.scale(0.45))).direction(dir).speed(1.35F).gravity(0.008F).radius(0.32F).life(46).hitsWater()
            .onHitEntity((p, t) -> p.hit().share(1F).knockback(0.35).launch(0.06).apply(t))
            .onHitBlock((p, h) -> face[0] = Vec3.atLowerCornerOf(h.getDirection().getNormal()))
            .onImpact(p -> splash(ctx, p, face[0])).shoot());
    }

    private static void splash(JutsuContext ctx, JutsuProjectile p, Vec3 face) {
        Vec3 at = p.position(), n = face != null ? face : p.velocity().normalize().scale(-1).add(0, 0.75, 0).normalize();
        Fx.at(p.serverLevel(), "suiton/suidan/splash", at.add(n.scale(0.05))).dir(n).scale(face == null ? 1.15F : 0.95F).send();
        ctx.soundAt(at, "suiton.suidan.splash", 1F, 0.95F + ctx.random.nextFloat() * 0.15F);
        Vec3 g = ctx.ground(at.add(n.scale(0.3)), 0.5, 2.6);
        if (g != null) Flood.soak(ctx, g, 1.35F, 0.04F, 130);
    }
}
