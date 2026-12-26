package dev.kiso.ninkai.jutsu.pack.saton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * 砂遁・流砂。
 * 題: 蟻地獄。地面がすり鉢になって回り、底で大顎が待つ。
 * 流れ: 片手で地を突く → 的の足もとに渦の筋が走る → 地面が本当に沈んですり鉢になる(3〜14) → 登る者は砂ごと滑り落ちる → 底から大顎が四度噛みつく(22, 36, 50, 64)。間には顎で砂をすくって浴びせる → 渦が止まり、薄羽蜉蝣が一匹、羽を光らせて飛び立つ(84)。
 * 見せ場: 三人称は、斜面を滑る敵の下で顎が開く一枚。終わりの、静かな羽の光。一人称は足もとから先がごっそり沈む所。
 */
public final class Ryuusa extends Jutsu {
    public static final float HANKEI = 5F;
    /** 掘れる深さと、砂の面の底の深さ */
    public static final double HORU = 3.6, SOKO = 2.15;
    public static final int LIFE = 82;
    /** 噛む / 砂を浴びせる */
    public static final int[] KAMU = {22, 36, 50, 64}, NAGE = {29, 43, 57};
    /** 顎の届く半径 */
    private static final double AGO = 1.75;

    public Ryuusa(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity prey = ctx.target(20, 9);
        Vec3 at = prey != null ? ctx.ground(prey.position(), 0.6, 4) : null;
        if (at == null) at = ctx.aimGround(20);
        if (at == null || ctx.level.getFluidState(BlockPos.containing(at.add(0, 0.3, 0))).isSource()) {
            ctx.fizzle(Component.translatable("jutsu.ninkai.saton.ryuusa.nashi"));
            return;
        }
        Vec3 core = at, from = ctx.groundOr(ctx.caster.position().add(ctx.forward().scale(0.8)).add(0, 0.4, 0), 1, 2);
        int run = Mth.clamp((int) (from.distanceTo(at) / 2.8), 2, 6);
        ctx.fx("hashiru", from).entity(ctx.caster).target(at).params(run).send();
        ctx.later(run, () -> {
            Terrain.by(ctx).strength(1.5F).noRim().debris(0, 0).lasting(LIFE + 34).spreadSpeed(0.5).crater(core, HANKEI + 0.5, HORU);
            JutsuZone.make(ctx, "saton/ryuusa/suribachi").cylinder(HANKEI, 3).life(LIFE).fade(30).onTick(z -> nagareru(ctx, z)).onEnd(z -> ctx.fx("kagerou", z.position()).dir(ctx.forward()).range(64).send()).place(core.add(0, 0.02, 0));
        });
    }

    private static void nagareru(JutsuContext ctx, JutsuZone z) {
        int age = z.age();
        Vec3 c = z.position();
        for (int i = 0; i < KAMU.length; i++) if (age == KAMU[i]) {
            boolean last = i == KAMU.length - 1;
            for (LivingEntity t : ctx.enemies(c.add(0, -1, 0), 3.4)) if (t.position().subtract(c).horizontalDistance() < AGO + t.getBbWidth() * 0.5) {
                z.hit().share(last ? 0.34F : 0.20F).from(c.add(0, -2, 0)).knockback(0).launch(last ? 0.62 : 0.30).hitstop(last ? 4 : 2).stagger(last ? 24 : 12).apply(t);
            }
        }
        for (int n : NAGE) if (age == n) {
            // 底から遠い者へ、砂をすくって浴びせる。浴びた者はまた滑る
            for (LivingEntity t : ctx.enemies(c, HANKEI + 1)) {
                if (t.position().subtract(c).horizontalDistance() < AGO) continue;
                z.hit().share(0.05F).from(c).knockback(0).pull(c, 0.45).hitstop(0).silent().effect(NkEffects.STAGGER, 10).apply(t);
            }
        }
        if (age < 4) return;
        for (LivingEntity t : ctx.enemies(c, HANKEI + 0.6)) {
            double x = t.getX() - c.x, zz = t.getZ() - c.z, d = Math.sqrt(x * x + zz * zz), dy = t.getY() - c.y;
            if (d > HANKEI || dy > 0.9 || dy < -4.2 || t.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) >= 1) continue;
            if (t instanceof Player && age % 2 != 0) continue;
            d = Math.max(0.15, d);
            // 縁ほど強く落とし、底では回すだけ。跳ねて出ることも、砂が崩して許さない
            double in = d < 0.7 ? 0 : 0.075 + 0.075 * d / HANKEI, spin = 0.05 + 0.07 * Math.min(1, d / 2.5), up = t.getDeltaMovement().y;
            t.setDeltaMovement(-x / d * in - zz / d * spin, up > 0.34 ? up : Math.min(up, 0.1) - (t.onGround() ? 0 : 0.05), -zz / d * in + x / d * spin);
            t.fallDistance = 0;
            t.hurtMarked = true;
        }
    }
}
