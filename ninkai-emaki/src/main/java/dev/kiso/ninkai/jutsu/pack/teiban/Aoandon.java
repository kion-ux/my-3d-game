package dev.kiso.ninkai.jutsu.pack.teiban;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 瞳術・青行灯: 見つめた敵のまわりに青い行灯が十、輪になって灯る。低い語りとともに一つずつ消え、そのたびに敵は冷え、影が一つ増える。
 * 最後の一つが消えると、闇の中から鬼女の大きな顔と手が出て、敵をさらう。途中で別の敵に近づくと、行灯は分かれてその敵にも憑く。
 */
public final class Aoandon extends Jutsu {
    /** 行灯の数 / 語りはじめ / 一話の長さ / 鬼女が出る / 口が閉じる（出てから）/ 引きずり込みおわる（出てから） */
    public static final int KAZU = 10, KATARU = 16, MA = 14, SARAU = KATARU + KAZU * MA + 4, TOJIRU = 31, OWARI = 56;
    /** 輪の半径 / 分かれて憑く近さ */
    public static final float WA = 2.7F, UTURU = 3.4F;
    private static final int HITO = 3;

    public Aoandon(Properties p) {
        super(p);
    }

    /** 大きな相手ほど、輪も鬼女も大きい */
    public static float ookisa(LivingEntity e) {
        return Mth.clamp(Math.max(e.getBbHeight() / 1.9F, e.getBbWidth() / 0.9F), 0.9F, 2.4F);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity e = ctx.target(28, 16);
        if (e == null) {
            ctx.fizzle(Component.translatable("jutsu.ninkai.doujutsu.aoandon.nashi"));
            return;
        }
        ctx.fx("mitsumeru", ctx.caster.getEyePosition()).entity(ctx.caster).target(e.getEyePosition()).range(48).send();
        tomosu(ctx, e, 0, new HashSet<>());
    }

    /** hajime 話目から憑く。残りの行灯だけが灯る */
    private static void tomosu(JutsuContext ctx, LivingEntity e, int hajime, Set<LivingEntity> tukareta) {
        tukareta.add(e);
        int susumi = hajime == 0 ? 0 : KATARU + hajime * MA - 8;
        ctx.fx("tomosu", e.position()).entity(e).target(ctx.caster.position()).params(hajime, ookisa(e)).range(80).send();
        ctx.soundAt(e.position(), "doujutsu.aoandon.tomosu", 1.1F, 1);
        ctx.detached(1, 1, SARAU + OWARI - susumi, i -> {
            int t = susumi + i + 1;
            if (i < 0 || !tukareta.contains(e)) return;
            if (e.isRemoved() || e.level() != ctx.level || !e.isAlive() && t < SARAU + TOJIRU) {
                tukareta.remove(e);
                ctx.fx("toku", e.position()).entity(e).range(80).send();
                return;
            }
            int k = t - KATARU;
            if (k >= 0 && k % MA == 0 && k / MA < KAZU) kieru(ctx, e, k / MA, tukareta);
            if (t == SARAU) {
                ctx.fx("kuru", e.position()).entity(e).target(ctx.caster.position()).range(96).send();
                ctx.soundAt(e.position(), "doujutsu.aoandon.kuru", 1.6F, 1);
                if (!Boss.is(e)) Hit.of(ctx).damage(0).knockback(0).silent().noCombo().hitstun(TOJIRU + 4).push(Vec3.ZERO).apply(e);
            }
            if (t == SARAU + TOJIRU) sarau(ctx, e);
        });
    }

    private static void kieru(JutsuContext ctx, LivingEntity e, int i, Set<LivingEntity> tukareta) {
        ctx.fx("kieru", e.position()).entity(e).params(i).range(80).send();
        ctx.soundAt(e.position(), "doujutsu.aoandon.kieru", 0.9F, 1.12F - 0.035F * i);
        if (i < KAZU - 1) ctx.soundAt(e.position(), "doujutsu.aoandon.katari", 0.8F, 1.06F - 0.02F * i);
        Hit.of(ctx).share(0.035F).from(e.position()).knockback(0).silent().noCombo().effect(MobEffects.MOVEMENT_SLOWDOWN, MA + 30, i / 3).apply(e);
        if (i < 1 || i > KAZU - 4 || tukareta.size() >= HITO) return;
        for (LivingEntity o : ctx.enemies(e.position().add(0, 0.8, 0), UTURU + e.getBbWidth() * 0.5)) {
            if (tukareta.contains(o)) continue;
            tomosu(ctx, o, i + 1, tukareta);
            return;
        }
    }

    private static void sarau(JutsuContext ctx, LivingEntity e) {
        ctx.fx("tojiru", e.position()).entity(e).range(96).send();
        ctx.soundAt(e.position(), "doujutsu.aoandon.tojiru", 1.7F, 1);
        Hit h = Hit.of(ctx).share(1.55F).from(e.position().add(0, 3, 0)).knockback(0).push(new Vec3(0, -0.4, 0)).unblockable().heavy().hitstop(5).flare(0.6);
        if (!Boss.is(e)) h.stagger(34).hitstun(22);
        h.apply(e);
    }
}
