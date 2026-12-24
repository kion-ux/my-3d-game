package dev.kiso.ninkai.jutsu.pack.katon;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuAnchor;
import dev.kiso.ninkai.combat.entity.JutsuSerpent;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 火遁・炎蛇縛: 地に掌をつくと炎の大蛇が土を割って這い出し、獲物に巻きついて締め上げる。
 * 火遁で唯一の足止め。縛っている3秒の間は他の術を重ね放題で、最後の破裂は周りの敵も巻き込む。
 */
public final class EnjaBaku extends Jutsu {
    /** 巻きついてから破裂するまで */
    private static final int HOLD = 60;
    /** 締め上げる時刻。見た目の EnjaBakuFx と同じ値 */
    private static final int[] SQUEEZE = {20, 32, 44};

    public EnjaBaku(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 f = ctx.forward(), side = ctx.right().scale(0.45), hand = ctx.caster.position().add(side).add(f.scale(0.9)), at = ctx.groundOr(hand, 1.2, 2.5);
        ctx.later(2, () -> {
            ctx.fx("touch", at).dir(f).send();
            ctx.soundAt(at, "katon.enja_baku.cast", 1.4F, 1F);
        });
        ctx.later(4, () -> {
            LivingEntity t = ctx.target(20, 20);
            Vec3 start = ctx.groundOr(ctx.caster.position().add(side).add(f.scale(1.7)), 1.2, 2.5).add(0, 0.3, 0);
            JutsuSerpent.Builder b = JutsuSerpent.make(ctx, "katon/enja_baku/hebi").length(4).radius(0.55F).speed(0.62F).turn(17).hugGround(0.3).headOnly().every(0).life(46).fade(14).chase(t);
            if (t == null) b.waypoints(ctx.aimGround(16).add(0, 0.3, 0));
            b.onHit((s, e) -> seize(ctx, s, e)).start(start, f);
        });
    }

    private static void seize(JutsuContext ctx, JutsuSerpent snake, LivingEntity t) {
        if (snake.ending()) return;
        Hit.Result r = snake.hit().share(0.12F).knockback(0).fire(HOLD).hitstop(1).effect(NkEffects.BOUND, HOLD).apply(t);
        int id = snake.getId();
        if (!r.landed() || !t.isAlive()) {
            snake.finish();
            return;
        }
        ctx.soundAt(t.position(), "katon.enja_baku.coil", 1.5F, 1F);
        JutsuAnchor.make(ctx, "katon/enja_baku/coil").param(id).life(HOLD).fade(10)
            .onTick(a -> {
                if (!ctx.caster.isAlive() || ctx.caster.level() != a.level()) {
                    NkEffects.shorten(t, NkEffects.BOUND, 0);
                    a.finish();
                    return;
                }
                for (int i = 0; i < SQUEEZE.length; i++) {
                    if (a.age() != SQUEEZE[i]) continue;
                    a.hit().share(0.11F).knockback(0).fire(40).hitstop(2).apply(t);
                    ctx.soundAt(t.position(), "katon.enja_baku.squeeze", 1.2F, 0.94F + 0.07F * i);
                }
                if (a.age() == HOLD - 9) ctx.soundAt(t.position(), "katon.enja_baku.crush", 1.4F, 1F);
            })
            .onEnd(a -> crush(ctx, t)).stick(t, 0);
        snake.discard();
    }

    /** 締め切って破裂する */
    private static void crush(JutsuContext ctx, LivingEntity t) {
        if (!ctx.caster.isAlive()) return;
        Vec3 at = t.position();
        ctx.fx("burst", at).params(t.getBbWidth(), t.getBbHeight()).range(96).send();
        ctx.soundAt(at, "katon.enja_baku.burst", 2F, 1F);
        Hit.of(ctx).share(0.62F).from(at).knockback(0.5).launch(0.42).fire(100).heavy().apply(t);
        for (LivingEntity e : ctx.enemies(at, 3.2)) {
            if (e != t && Targets.lineOfSight(ctx.level, at.add(0, 1, 0), e)) Hit.of(ctx).share(0.35F).from(at).knockback(0.6).launch(0.2).fire(60).apply(e);
        }
        Terrain b = Terrain.by(ctx);
        b.clearPlants(at, 2.2);
        b.surface(at, 1.5, Terrain.SCORCHED);
        b.ignite(at, 2.2, 0.16F);
    }
}
