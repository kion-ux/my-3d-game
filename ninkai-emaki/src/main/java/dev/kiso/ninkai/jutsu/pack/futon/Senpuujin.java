package dev.kiso.ninkai.jutsu.pack.futon;

import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 風遁・旋風陣: 高さ8の竜巻を放つ。ゆっくり進みながら敵や落ち物を巻き上げ、消える時に外へ弾ける。 */
public final class Senpuujin extends Jutsu {
    private static final float RADIUS = 2.6F, HEIGHT = 8F;

    public Senpuujin(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 fwd = ctx.forward(), at = ctx.groundOr(ctx.caster.position().add(fwd.scale(2.6)).add(0, 0.5, 0), 2, 5);
        ctx.fxOn("sweep").dir(fwd).send();
        ctx.sound("futon.senpuujin.cast", 1.2F, 1F);
        ctx.later(3, () -> JutsuZone.make(ctx, "futon/senpuujin/tornado").cylinder(RADIUS, HEIGHT).grow(0.35F, 14).life(100).fade(14).move(fwd.scale(0.15)).followGround().every(5)
            .onTick(z -> lift(z)).onHit((z, t) -> z.hit().share(0.10F).silent().apply(t)).onEnd(z -> end(ctx, z)).place(at));
    }

    /** 中の相手を螺旋に回しながら持ち上げる */
    private static void lift(JutsuZone z) {
        Vec3 c = z.position();
        for (LivingEntity t : z.inside()) spin(t, c, 0.42);
        for (ItemEntity i : z.level().getEntitiesOfClass(ItemEntity.class, new AABB(c, c).inflate(RADIUS + 1, HEIGHT * 0.5, RADIUS + 1).move(0, HEIGHT * 0.4, 0))) spin(i, c, 0.36);
        if (z.age() % 10 == 0) Terrain.by(z.ctx).clearPlants(c, RADIUS);
    }

    private static void spin(net.minecraft.world.entity.Entity t, Vec3 c, double speed) {
        double x = t.getX() - c.x, z = t.getZ() - c.z, r = Math.max(0.3, Math.sqrt(x * x + z * z)), h = t.getY() - c.y;
        // 回る向き＋半径1.5へ寄せる＋高さ5まで持ち上げる。竜巻自身の進みも足す
        double in = (1.5 - r) * 0.22;
        t.setDeltaMovement(new Vec3(-z / r * speed + x / r * in, h < 4.6 ? 0.24 : -0.02, x / r * speed + z / r * in));
        t.hurtMarked = true;
        t.resetFallDistance();
    }

    private static void end(JutsuContext ctx, JutsuZone z) {
        Vec3 c = z.position();
        Fx.at(z.serverLevel(), "futon/senpuujin/burst", c).scale(1).range(96).send();
        ctx.soundAt(c, "futon.senpuujin.burst", 1.6F, 1F);
        for (LivingEntity t : z.inside()) z.hit().share(0.6F).from(c).knockback(1.4).launch(0.3).heavy().apply(t);
    }
}
