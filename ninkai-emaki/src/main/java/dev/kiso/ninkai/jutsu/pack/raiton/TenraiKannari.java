package dev.kiso.ninkai.jutsu.pack.raiton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 雷遁・天雷神鳴: 掲げた両掌に雲から雷を集め、振り下ろすと照準の地へ極大の雷が落ちる。雷は地を這って広がる。 */
public final class TenraiKannari extends Jutsu {
    public TenraiKannari(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 at = ctx.aimGround(48);
        float s = ctx.byCharge(0.7F, 1.35F);
        ctx.fxOn("call").dir(ctx.forward()).scale(ctx.byCharge(0F, 1F)).send();
        ctx.sound("raiton.tenrai_kannari.swing", 1.4F, 0.8F);
        // 掌が振り下ろされるのに合わせて落とす
        ctx.later(4, () -> strike(ctx, at, s));
    }

    private static void strike(JutsuContext ctx, Vec3 at, float s) {
        ctx.fx("strike", at).scale(s).range(160).send();
        ctx.soundAt(at, "raiton.tenrai_kannari.strike", 4F, 0.8F);
        double r = 4.5 * s;
        for (LivingEntity t : ctx.enemies(at.add(0, 1, 0), r)) {
            Hit.of(ctx).share(1F).from(at).launch(0.7).knockback(1.1).heavy().effect(NkEffects.PARALYSIS, 60).apply(t);
        }
        Terrain.by(ctx).strength(6F).debris(26, 0.75F).crater(at, 3.4 * s, 2.0 * s);
        // 地を這う雷
        ctx.detached(6, 7, 3, i -> {
            for (LivingEntity t : ctx.enemies(at.add(0, 1, 0), r + 3 + i * 1.5)) Hit.of(ctx).share(0.12F).silent().effect(NkEffects.PARALYSIS, 30).apply(t);
        });
    }
}
