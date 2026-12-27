package dev.kiso.ninkai.jutsu.pack.mokuton;

import dev.kiso.ninkai.combat.Guard;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 木遁・蔓縛り: 足もとから五本の朝顔の蔓。節ごとに伸びて巻きつき、2.5秒のあいだ力を吸い上げる。吸うほどにつぼみが膨らみ、満ちると花が開いて枯れる。
 */
public final class Tsurushibari extends Jutsu {
    /** 芽が出てから巻きつくまで / 縛る長さ / 吸う間隔 */
    public static final int MAKU = 5, SHIBARU = 50, SUU = 10;

    public Tsurushibari(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity prey = ctx.target(18, 14);
        Vec3 at = prey != null ? ctx.groundOr(prey.position().add(0, 0.5, 0), 1, 6) : ctx.aimGround(16);
        ctx.later(2, () -> ctx.anim("tsuruhiki"));
        ctx.fx("kizashi", at).range(64).send();
        ctx.soundAt(at, "mokuton.tsurushibari.nobiru", 1.3F, 1F);
        ctx.later(MAKU, () -> {
            LivingEntity who = prey != null && prey.isAlive() && prey.position().multiply(1, 0, 1).distanceTo(at.multiply(1, 0, 1)) < 2.4 && prey.getY() - at.y < 5 ? prey : ctx.enemies(at.add(0, 0.8, 0), 1.9).stream().findFirst().orElse(null);
            if (who == null) {
                ctx.fx("kara", at).range(64).send();
                return;
            }
            shibaru(ctx, who, at);
        });
    }

    private static void shibaru(JutsuContext ctx, LivingEntity e, Vec3 at) {
        if (Hit.of(ctx).share(0.24F).from(at).knockback(0).push(new Vec3(0, e.onGround() ? 0 : -0.7, 0)).hitstop(1).apply(e).guard() == Guard.Result.PARRIED) return;
        NkEffects.apply(e, NkEffects.BOUND, SHIBARU, ctx.caster);
        ctx.fxOn(e, "shibaru").target(at).range(64).send();
        ctx.soundAt(e.position(), "mokuton.tsurushibari.shimeru", 1.4F, 1F);
        ctx.every(4, SUU, i -> {
            if (i == 0 || !e.isAlive() || e.level() != ctx.level) return;
            suu(ctx, e, i);
        });
        ctx.later(SUU * 4, () -> {
            if (e.isAlive() && e.level() == ctx.level) suu(ctx, e, 4);
        });
        ctx.later(SHIBARU, () -> ctx.soundAt(e.position(), "mokuton.tsurushibari.kareru", 1.1F, 1F));
    }

    /** ひと吸い。蔓が締まり、つぼみが膨らむ */
    private static void suu(JutsuContext ctx, LivingEntity e, int n) {
        Hit.Result r = Hit.of(ctx).share(0.19F).from(e.position()).knockback(0).silent().hitstop(0).apply(e);
        if (r.landed()) ctx.caster.heal(r.dealt() * 0.5F);
        ctx.soundAt(e.position(), "mokuton.tsurushibari.suu", 0.9F, 0.9F + 0.08F * n);
    }
}
