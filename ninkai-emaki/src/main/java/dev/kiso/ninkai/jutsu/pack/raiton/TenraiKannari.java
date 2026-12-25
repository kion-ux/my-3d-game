package dev.kiso.ninkai.jutsu.pack.raiton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 雷遁・天雷神鳴: 掲げた両掌に雲から雷を集め、振り下ろすと細い雷が的を縛り、雲から立った雷神が桴を打ち下ろす。雷は地を這って広がる。 */
public final class TenraiKannari extends Jutsu {
    public TenraiKannari(Properties p) {
        super(p);
    }

    /** 雷神の桴が的を打つ tick。見た目（RaijinFx）と動き（raijin/call.json）も同じ数 */
    private static final int UCHI = 46;

    @Override
    public void execute(JutsuContext ctx) {
        // 照準の近くに敵がいれば、その足元へ。敵の頭越しに奥の地面を打たない
        LivingEntity foe = ctx.target(48, 7F);
        Vec3 at = foe == null ? ctx.aimGround(48) : ctx.groundOr(foe.position().add(0, 0.2, 0), 1, 24);
        float s = ctx.byCharge(0.7F, 1.35F);
        CutGuard.offer(ctx, 100);
        ctx.fxOn("call").dir(ctx.forward()).target(at).scale(s).params(ctx.byCharge(0F, 1F)).range(192).send();
        ctx.sound("raiton.tenrai_kannari.swing", 1.4F, 0.8F);
        // 掌が振り下ろされるのに合わせて、まず細い一筋が的を縛る
        ctx.later(4, () -> {
            ctx.fx("pin", at).scale(s).range(160).send();
            ctx.soundAt(at, "raiton.bolt", 3F, 0.8F);
            for (LivingEntity t : ctx.enemies(at.add(0, 1, 0), 4.5 * s)) Hit.of(ctx).share(0.4F).from(at).effect(NkEffects.PARALYSIS, UCHI + 10).apply(t);
        });
        ctx.later(13, () -> ctx.anim("cast_sky"));
        ctx.later(UCHI - 4, () -> ctx.anim("cast_sweep_down"));
        ctx.later(UCHI + 27, () -> ctx.anim("cast_seal_cross"));
        // 雷神はもう空に立っている。術者が倒れても、打ち下ろしは止まらない
        ctx.detached(UCHI, 1, 1, i -> strike(ctx, at, s));
    }

    private static void strike(JutsuContext ctx, Vec3 at, float s) {
        ctx.fx("strike", at).scale(s).range(192).send();
        ctx.soundAt(at, "raiton.tenrai_kannari.kannari", 5F, 0.9F);
        double r = 5.4 * s;
        for (LivingEntity t : ctx.enemies(at.add(0, 1, 0), r)) {
            Hit.of(ctx).share(0.68F).from(at).launch(0.8).knockback(1.2).heavy().effect(NkEffects.PARALYSIS, 40).apply(t);
        }
        Terrain.by(ctx).strength(6F).debris(30, 0.85F).crater(at, 3.6 * s, 2.1 * s);
        // 地を這う雷
        ctx.detached(6, 7, 3, i -> {
            for (LivingEntity t : ctx.enemies(at.add(0, 1, 0), r + 3 + i * 1.5)) Hit.of(ctx).share(0.10F).silent().effect(NkEffects.PARALYSIS, 30).apply(t);
        });
    }
}
