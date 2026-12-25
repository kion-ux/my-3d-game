package dev.kiso.ninkai.jutsu.hiden.hiryuu;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 緋龍流・緋輪: 頭上で槍を回し、体ごと沈んで地を払う。緋の炎の輪が三重に、内から外へ広がって群れを押し返す。 */
public final class Hirin extends Jutsu {
    /** 地を払う tick（player/hiryuu_hirin の hit）。輪はここから {@link #GAP} tick おきに三つ */
    public static final int SWEEP = 12, GAP = 4, RINGS = 3, SPREAD = 9;

    public Hirin(Properties p) {
        super(p);
    }

    /** n 番目の輪の、開ききった半径 */
    public static float reach(int n) {
        return 5.2F + 2.2F * n;
    }

    @Override
    public void execute(JutsuContext ctx) {
        ctx.fxOn("spin").range(96).send();
        ctx.later(SWEEP, () -> {
            Vec3 at = ctx.groundOr(ctx.caster.position(), 1, 3);
            ctx.fx("open", at).dir(ctx.forward()).range(96).send();
            ctx.soundAt(at, "hiden.hirin.open", 1.8F, 1F);
            Terrain.by(ctx).clearPlants(at, 7);
            Terrain.by(ctx).ignite(at, 7, 0.06F);
            for (int n = 0; n < RINGS; n++) {
                float far = reach(n);
                Set<LivingEntity> met = new HashSet<>();
                // 輪の縁が通り過ぎた相手を、輪ひとつにつき一度だけ焼く
                ctx.detached(n * GAP + 1, 1, SPREAD, i -> {
                    double r = far * Math.sqrt((i + 1.0) / SPREAD);
                    for (LivingEntity t : ctx.enemies(at.add(0, 0.8, 0), r)) {
                        if (Math.abs(t.getY() - at.y) > 3 || !met.add(t)) continue;
                        Hit.of(ctx).share(0.34F).from(at).fire(60).knockback(0.55).launch(0.16).apply(t);
                    }
                });
            }
        });
    }
}
