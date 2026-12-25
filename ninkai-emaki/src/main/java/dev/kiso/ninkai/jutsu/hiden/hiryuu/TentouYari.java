package dev.kiso.ninkai.jutsu.hiden.hiryuu;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 緋龍流・天投: 槍を天へ投げ放つ。緋の星になって的へ落ち、突き立った所から火柱が昇る。槍は火の尾を引いて手へ戻る。 */
public final class TentouYari extends Jutsu {
    /** 手を離れる / 落ち始める / 突き立つ / 抜けて戻り始める / 手に収まる（player/hiryuu_tentou と同じ） */
    public static final int THROW = 11, FALL = 23, LAND = 30, LEAVE = 41, BACK = 50;

    public TentouYari(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity foe = ctx.target(40, 8F);
        Vec3 at = foe == null ? ctx.aimGround(40) : ctx.groundOr(foe.position().add(0, 0.2, 0), 1, 24);
        ctx.fxOn("call").dir(ctx.forward()).target(at).range(160).send();
        ctx.later(THROW, () -> ctx.sound("hiden.tentou_yari.throw", 1.6F, 1F));
        ctx.detached(FALL - 8, 1, 1, i -> ctx.soundAt(at.add(0, 6, 0), "hiden.tentou_yari.fall", 2F, 1F));
        ctx.detached(LAND, 1, 1, i -> {
            ctx.fx("pillar", at).range(160).send();
            ctx.soundAt(at, "hiden.tentou_yari.pillar", 3F, 1F);
            for (LivingEntity t : ctx.enemies(at.add(0, 1, 0), 4.6)) Hit.of(ctx).share(0.70F).from(at).fire(100).launch(0.95).knockback(0.5).heavy().apply(t);
            Terrain.by(ctx).strength(6F).debris(20, 0.7F).lining(Terrain.SCORCHED).crater(at, 2.6, 1.3);
            Terrain.by(ctx).ignite(at, 5, 0.14F);
        });
        // 立ちのぼる火柱
        ctx.detached(LAND + 5, 5, 4, i -> {
            for (LivingEntity t : ctx.enemies(at.add(0, 1.5, 0), 3.2)) Hit.of(ctx).share(0.09F).from(at).fire(60).silent().apply(t);
        });
    }
}
