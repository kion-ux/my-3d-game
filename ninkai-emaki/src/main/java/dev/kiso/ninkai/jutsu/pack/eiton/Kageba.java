package dev.kiso.ninkai.jutsu.pack.eiton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 影遁・影刃。
 * 題: 足元の影が鞘になる。黒い刀身が三たび、地の影から抜き放たれる。
 * 流れ: 影が地を這って敵の足元へ → 右から、左から、最後は正面に大太刀が斬り上がる → 刃は影へ納まる。
 * 見せ場: 三太刀目。身の丈の倍の黒い刀身が、紫の刃文を光らせて立ち上がる一枚。
 */
public final class Kageba extends Jutsu {
    /** 太刀と太刀の間 */
    public static final int[] MA = {0, 3, 8};
    private static final float[] WARI = {0.28F, 0.28F, 0.52F};
    /** 刀身の長さ */
    public static final float[] TAKE = {3.9F, 3.9F, 6.6F};

    public Kageba(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity foe = ctx.target(20, 14);
        Vec3 from = ctx.groundOr(ctx.caster.position(), 0.6, 4), at = ctx.groundOr(foe == null ? ctx.aimGround(12) : foe.position(), 0.6, 6);
        int hashiru = Mth.clamp((int) Math.ceil(at.distanceTo(from) / 2.6), 2, 7);
        ctx.fxOn("hashiru").pos(from).target(at).params(hashiru).send();
        ctx.sound("eiton.kageba.hashiru", 1.1F, 1F);
        Vec3[] last = {at};
        for (int i = 0; i < 3; i++) {
            int k = i;
            ctx.later(hashiru + MA[i], () -> {
                // 影は足から離れない。よけても三歩までは付いて行く
                if (foe != null && foe.isAlive() && foe.level() == ctx.level && foe.position().distanceTo(last[0]) < 3.2) last[0] = ctx.groundOr(foe.position(), 0.6, 4);
                Vec3 p = last[0];
                float yami = yami(ctx, p);
                float size = TAKE[k] * (0.9F + 0.2F * (yami - 0.8F) / 0.55F);
                ctx.fx("ha", p).dir(ctx.forward()).scale(size).params(k, yami).send();
                ctx.soundAt(p, k == 2 ? "eiton.kageba.oodachi" : "eiton.kageba.nuku", k == 2 ? 1.8F : 1.2F, 1F);
                ctx.later(1, () -> {
                    for (LivingEntity t : ctx.enemies(p.add(0, 0.6, 0), k == 2 ? 2.8 : 2.0)) Hit.of(ctx).share(WARI[k] * yami).from(p).slash().knockback(k == 2 ? 0.45 : 0.05).launch(k == 2 ? 0.62 : 0.10).apply(t);
                });
            });
        }
    }

    /** 闇ほど強い。日なたで 0.8 倍、真っ暗で 1.35 倍 */
    static float yami(JutsuContext ctx, Vec3 p) {
        int l = ctx.level.getMaxLocalRawBrightness(BlockPos.containing(p.add(0, 0.5, 0)));
        return 1.35F - 0.55F * Mth.clamp(l, 0, 15) / 15F;
    }
}
