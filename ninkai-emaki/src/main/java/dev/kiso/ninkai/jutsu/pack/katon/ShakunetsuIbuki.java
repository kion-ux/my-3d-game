package dev.kiso.ninkai.jutsu.pack.katon;

import dev.kiso.ninkai.combat.Hands;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuBeam;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 火遁・灼熱の息吹: 口から吐き続ける炎。向きを変えると根元から順に付いてくる重さがあり、鞭のように薙げる。
 * 地をなめた所には火が残り、息を吐き切ると最後のひと吹きで押し返す。
 */
public final class ShakunetsuIbuki extends Jutsu {
    private static final double REACH = 9;
    private static final float SPREAD = 17;

    private static final class Breath {
        JutsuBeam jet;
        int ticks;
    }

    public ShakunetsuIbuki(Properties p) {
        super(p);
    }

    @Override
    public void channelStart(JutsuContext ctx) {
        Breath b = ctx.data(Breath.class, Breath::new);
        b.jet = JutsuBeam.make(ctx, "katon/shakunetsu_ibuki/jet").hand(Hands.MOUTH).length(REACH).extend(1.5).turn(6.5).radius(0.7F).pierce().every(5)
            .onHitBlock((j, hit) -> {
                Terrain t = Terrain.by(ctx);
                t.clearPlants(hit.getLocation(), 1.4);
                t.surface(hit.getLocation(), 1.2, Terrain.SCORCHED);
                t.ignite(hit.getLocation(), 1.4, 0.18F);
            }).life(maxChannelTicks() + 20).fade(9).start();
        ctx.sound("katon.shakunetsu_ibuki.start", 1.5F, 1F);
    }

    @Override
    public void channelTick(JutsuContext ctx) {
        Breath b = ctx.data(Breath.class);
        if (b == null || b.jet == null || b.jet.isRemoved()) return;
        b.ticks++;
        if (b.ticks < 3) return;
        Vec3 from = b.jet.position(), dir = b.jet.direction();
        double reach = Math.min(REACH, b.ticks * 1.5);
        if (b.ticks % 4 == 0) {
            for (LivingEntity t : Targets.cone(ctx.caster, from, dir, reach, SPREAD)) {
                Hit.of(ctx).via(b.jet).share(0.11F).from(from).dir(dir).knockback(0.10).fire(80).every("ibuki", 4).silent().apply(t);
            }
        }
        // 炎が触れた地面に火が残る
        if (b.ticks % 6 == 0) {
            double d = 2.5 + ctx.random.nextFloat() * (reach - 2.5);
            Vec3 p = from.add(dir.scale(Math.max(1.5, d))), g = ctx.ground(p, 0.6, 0.9 + d * 0.14);
            if (g != null && ctx.level.getFluidState(net.minecraft.core.BlockPos.containing(g.x, g.y - 0.1, g.z)).isEmpty()) {
                Terrain t = Terrain.by(ctx);
                t.clearPlants(g, 1.3);
                t.surface(g, 1.1, Terrain.SCORCHED);
                t.ignite(g, 1.1, 0.16F);
            }
        }
    }

    @Override
    public void channelEnd(JutsuContext ctx) {
        Breath b = ctx.data(Breath.class);
        if (b == null || b.jet == null) return;
        Vec3 from = ctx.mouth(), dir = b.jet.isRemoved() ? ctx.look() : b.jet.direction();
        b.jet.finish();
        if (ctx.aborted() || !ctx.caster.isAlive() || b.ticks < 30) return;
        // 吐き切り
        ctx.fxOn("gust").pos(from).dir(dir).send();
        ctx.sound("katon.shakunetsu_ibuki.gust", 1.7F, 1F);
        for (LivingEntity t : Targets.cone(ctx.caster, from, dir, REACH + 1, SPREAD + 6)) {
            Hit.of(ctx).share(0.45F).from(from).dir(dir).knockback(1.2).launch(0.3).fire(120).heavy().apply(t);
        }
    }
}
