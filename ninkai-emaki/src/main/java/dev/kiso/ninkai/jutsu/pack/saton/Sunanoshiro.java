package dev.kiso.ninkai.jutsu.pack.saton;

import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * 砂遁・砂の小城。
 * 題: 子どもの砂遊びと、本気の籠城。小ささと勇ましさの落差。
 * 流れ: 桶を伏せて、ぽんと抜く → 門から指ほどの兵が三十人、わらわらと出て並ぶ → 弓の斉射、足首への突撃、縄で転ばせて万歳 → 波が来て、城も兵も平らに戻る。
 * 見せ場: 大きな敵が、ちいさな縄でころりと転ぶ所。
 *
 * 時刻は城が抜けてからの tick。見た目（SunanoshiroFx）も同じ数を読む。
 */
public final class Sunanoshiro extends Jutsu {
    /** 放ってから桶を抜くまで / 門が開く / 城の寿命 / 崩れる長さ / 兵の数 */
    public static final int NUKU = 14, MON = 12, NAGASA = 400, KUZURE = 44, HEI = 30;
    /** 一巡り / 弓を放つまで / 足首に着く / 縄を引く */
    public static final int MEGURI = 80, HANATSU = 9, TSUKU = 22, HIKU = 30;
    public static final double HANI = 10;

    private static final class S {
        int hei = HEI;
        long tataita;
    }

    public Sunanoshiro(Properties p) {
        super(p);
    }

    /** 向き（0..359）と残りの兵を1つの数にまとめる */
    private static float param(float yaw, int hei) {
        return Math.floorMod(Math.round(yaw), 360) + 360 * hei;
    }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 f = ctx.forward(), at = ctx.groundOr(ctx.caster.position().add(f.scale(3.0)).add(0, 0.6, 0), 1, 3);
        float yaw = (float) (Mth.atan2(f.z, f.x) * Mth.RAD_TO_DEG) - 90F;
        ctx.fxOn("oke").pos(at).dir(f).range(48).send();
        ctx.later(NUKU, () -> {
            S s = new S();
            JutsuZone.make(ctx, "saton/sunanoshiro/shiro").cylinder(1.0F, 2.0F).param(param(yaw, HEI)).life(NAGASA).fade(KUZURE).every(0).filter(t -> false)
                .onTick(z -> shiro(z, s, yaw)).place(at);
        });
    }

    private static void shiro(JutsuZone z, S s, float yaw) {
        if (z.ending()) return;
        LivingEntity nushi = z.owner();
        int t = z.age();
        if (t % 8 == 0 && t > MON) hikitsukeru(z, s, yaw, nushi);
        if (nushi == null || s.hei <= 0) return;
        int k = t - 52;
        if (k < 0 || t > NAGASA - 46 || k % (MEGURI / 2) != 0) return;
        LivingEntity teki = null;
        double best = HANI;
        for (LivingEntity e : z.serverLevel().getEntitiesOfClass(LivingEntity.class, z.getBoundingBox().inflate(HANI, 4, HANI), e -> e.isAlive() && Allies.canHarm(nushi, e))) {
            double d = e.position().distanceTo(z.position());
            if (d < best) {
                best = d;
                teki = e;
            }
        }
        if (teki == null) return;
        LivingEntity e = teki;
        int kai = k / (MEGURI / 2);
        if (kai % 2 == 0) yumi(z, s, e);
        else if (kai % 4 == 1) nawa(z, e);
        else totsugeki(z, e);
    }

    private static boolean todoku(JutsuZone z, LivingEntity e) {
        return e.isAlive() && !z.isRemoved() && !z.ending() && e.position().distanceTo(z.position()) < HANI + 3;
    }

    private static void later(JutsuZone z, int ticks, Runnable r) {
        dev.kiso.ninkai.combat.Later.run(z.serverLevel(), ticks, r);
    }

    private static void yumi(JutsuZone z, S s, LivingEntity e) {
        Fx.on(e, "saton/sunanoshiro/yumi").params(z.getId()).range(64).send();
        later(z, HANATSU + 6, () -> {
            if (todoku(z, e)) z.hit().share(0.09F).from(z.position().add(0, 0.5, 0)).knockback(0.05).noCombo().hitstop(0).plain().apply(e);
        });
    }

    /** 足首へ寄ってたかって、つつく */
    private static void totsugeki(JutsuZone z, LivingEntity e) {
        Fx.on(e, "saton/sunanoshiro/totsugeki").params(z.getId()).range(64).send();
        for (int i = 0; i < 3; i++) {
            later(z, TSUKU + 6 * i, () -> {
                if (todoku(z, e)) z.hit().share(0.07F).from(e.position()).knockback(0).noCombo().hitstop(0).plain().effect(MobEffects.MOVEMENT_SLOWDOWN, 30, 2).apply(e);
            });
        }
    }

    /** 足もとに縄を張って、せえので引く */
    private static void nawa(JutsuZone z, LivingEntity e) {
        Fx.on(e, "saton/sunanoshiro/nawa").params(z.getId()).range(64).send();
        later(z, HIKU, () -> {
            if (todoku(z, e)) z.hit().share(0.20F).from(z.position()).knockback(0).launch(0.24).noCombo().stagger(22).effect(NkEffects.BOUND, 22).apply(e);
        });
    }

    /** 城の兵がいる限り、敵は城へ向かう。城を叩けば兵が減り、いなくなれば崩れる */
    private static void hikitsukeru(JutsuZone z, S s, float yaw, LivingEntity nushi) {
        Vec3 at = z.position();
        List<LivingEntity> near = z.serverLevel().getEntitiesOfClass(LivingEntity.class, z.getBoundingBox().inflate(14, 5, 14), e -> e.isAlive() && nushi != null && Allies.canHarm(nushi, e));
        for (LivingEntity e : near) {
            boolean yoru = false;
            if (e instanceof Mob m && m.getMaxHealth() < 100 && (m.getTarget() == null || m.getTarget() == nushi)) {
                m.setTarget(null);
                m.getNavigation().moveTo(at.x, at.y, at.z, 1.1);
                m.getLookControl().setLookAt(at.x, at.y + 1.2, at.z);
                yoru = true;
            }
            double gap = Math.hypot(e.getX() - at.x, e.getZ() - at.z) - e.getBbWidth() * 0.5;
            boolean furu = e instanceof Player && e.swinging && e.getLookAngle().dot(at.add(0, 1.2, 0).subtract(e.getEyePosition()).normalize()) > 0.75;
            if (gap > 1.9 || !yoru && !furu || e.hasEffect(NkEffects.BOUND) || e.hasEffect(NkEffects.STAGGER) || z.level().getGameTime() - s.tataita < 16) continue;
            s.tataita = z.level().getGameTime();
            if (yoru) e.swing(InteractionHand.MAIN_HAND, true);
            s.hei = Math.max(0, s.hei - 3);
            z.setParam(param(yaw, s.hei));
            Fx.at(z.serverLevel(), "saton/sunanoshiro/tataku", at).dir(e.position().subtract(at).multiply(1, 0, 1).normalize()).params(z.getId()).range(48).send();
            if (s.hei == 0) z.finish();
        }
    }
}
