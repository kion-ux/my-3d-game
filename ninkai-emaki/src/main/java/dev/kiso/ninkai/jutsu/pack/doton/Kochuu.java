package dev.kiso.ninkai.jutsu.pack.doton;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.melee.Melee;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.Mobility;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * 土遁・壺中: 炎の縁をもつ土の壺が口を向け、敵を細く引き伸ばして吸い込み、蓋をする。
 * 術者はそれを抱えて三度振り、照準の先へ放る。割れた陶片は、しばらく棘として残る。
 */
public final class Kochuu extends Jutsu {
    /** 壺が立つ / 吸いはじめる / 体が呑まれだす / 蓋が閉まる / 抱え上げる / 投げる / 飛ぶ長さ / 割れる */
    public static final int DERU = 7, SUU = 8, TORU = 11, NOMU = 21, KAKAE = 31, NAGE = 63, TOBU = 12, WARERU = NAGE + TOBU;
    /** 振り下ろす時 */
    public static final int[] FURU = {41, 48, 55};
    /** 術者から壺まで / 吸う遠さ / 陶片の残る広さと長さ */
    public static final double MAE = 1.9, TOOSA = 8.5;
    public static final float TOGE = 2.4F;
    public static final int NOKORU = 76;

    public Kochuu(Properties p) {
        super(p);
    }

    private static final class Tubo {
        final List<LivingEntity> naka = new ArrayList<>();
        final Vec3 at, f;
        Vec3 saki;
        boolean wareta;

        Tubo(Vec3 at, Vec3 f) {
            this.at = at;
            this.f = f;
            saki = at;
        }
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity prey = ctx.target(TOOSA + 2, 24F);
        Vec3 me = ctx.caster.position(), d = prey == null ? ctx.forward() : prey.position().subtract(me).multiply(1, 0, 1), f = d.lengthSqr() < 0.04 ? ctx.forward() : d.normalize();
        Tubo k = new Tubo(ctx.groundOr(me.add(f.scale(MAE)).add(0, 0.6, 0), 1, 4), f);
        ctx.soundAt(k.at, "doton.kochuu.deru", 1.2F, 1F);
        ctx.fx("hajime", k.at).entity(ctx.caster).dir(f).range(80).send();
        ctx.detached(1, 1, WARERU, i -> maitoki(ctx, k, i + 1));
    }

    private static void maitoki(JutsuContext ctx, Tubo k, int t) {
        if (k.wareta) return;
        LivingEntity me = ctx.caster;
        if (!me.isAlive() || me.level() != ctx.level) {
            waru(ctx, k, k.naka.isEmpty() ? k.at : k.naka.get(0).position());
            return;
        }
        if (t == SUU) ctx.soundAt(k.at, "doton.kochuu.suu", 1.6F, 1F);
        if (t >= SUU && t < NOMU - 3) for (LivingEntity e : mae(ctx, k)) if (!k.naka.contains(e)) hiku(k, e, 0.16);
        if (t == TORU) toru(ctx, k);
        if (t > TORU) fukumu(ctx, k);
        if (t == NOMU) {
            ctx.soundAt(k.at, "doton.kochuu.futa", 1.4F, 1F);
            for (LivingEntity e : k.naka) Mobility.blink(e, k.at.add(0, 0.05, 0), e.getYRot(), 0, 0);
        }
        if (t == NOMU + 3 || t == NOMU + 7) ctx.soundAt(k.at, "doton.kochuu.gata", k.naka.isEmpty() ? 0.4F : 1.1F, 0.95F + ctx.random.nextFloat() * 0.1F);
        if (t == KAKAE) {
            ctx.sound("doton.kochuu.kakaeru", 1, 1);
            for (LivingEntity e : k.naka) Mobility.blink(e, me.position().add(ctx.forward().scale(0.9)), e.getYRot(), 0, 0);
        }
        for (int i = 0; i < FURU.length; i++) if (t == FURU[i]) {
            ctx.sound("doton.kochuu.furu", 1.2F, 1 + 0.05F * i);
            for (LivingEntity e : k.naka) Hit.of(ctx).share(0.13F).knockback(0).silent().noCombo().unblockable().apply(e);
        }
        if (t == NAGE) {
            Vec3 s = ctx.aimGround(14), g = s.subtract(me.position()).multiply(1, 0, 1);
            k.saki = g.length() < 3 ? ctx.groundOr(me.position().add(ctx.forward().scale(3.2)).add(0, 1, 0), 1, 6) : s;
            ctx.sound("doton.kochuu.nageru", 1, 1);
            ctx.fx("nage", me.position()).entity(me).target(k.saki).range(96).send();
        }
        if (t == WARERU) waru(ctx, k, k.saki);
    }

    /** 壺の口が向いた扇の中の者 */
    private static List<LivingEntity> mae(JutsuContext ctx, Tubo k) {
        return ctx.enemiesInCone(k.at.add(0, 1, 0).subtract(k.f), k.f, TOOSA + 1, 34);
    }

    private static void hiku(Tubo k, LivingEntity e, double v) {
        Vec3 g = k.at.add(k.f.scale(1.2)).subtract(e.position()).multiply(1, 0, 1);
        if (g.lengthSqr() < 1) return;
        g = g.normalize().scale(Boss.is(e) ? v * 0.3 : v);
        e.setDeltaMovement(e.getDeltaMovement().scale(0.6).add(g.x, 0.02, g.z));
        e.hurtMarked = true;
    }

    /** 近い者から二人まで。口より大きな者とぬしは、引かれるだけ */
    private static void toru(JutsuContext ctx, Tubo k) {
        List<LivingEntity> l = new ArrayList<>(mae(ctx, k));
        l.sort(Comparator.comparingDouble(e -> e.distanceToSqr(k.at)));
        for (LivingEntity e : l) {
            Hit.Result r = Hit.of(ctx).share(0.12F).from(k.at).knockback(0).silent().noCombo().unblockable().apply(e);
            if (!r.landed() || !e.isAlive() || k.naka.size() >= 2 || Boss.is(e) || e.getBbWidth() > 1.5F || e.getBbHeight() > 2.9F || e.isPassenger() || e.isVehicle()) continue;
            k.naka.add(e);
            e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, WARERU - TORU, 0, false, false), ctx.caster);
            NkEffects.apply(e, NkEffects.SEALED, WARERU - TORU, ctx.caster);
        }
        float[] id = new float[k.naka.size()];
        for (int i = 0; i < id.length; i++) id[i] = k.naka.get(i).getId();
        if (id.length > 0) ctx.fx("nomu", k.at).entity(ctx.caster).params(id).range(80).send();
    }

    /** 壺の中。姿は無く、動けない */
    private static void fukumu(JutsuContext ctx, Tubo k) {
        k.naka.removeIf(e -> e.isRemoved() || !e.isAlive() || e.level() != ctx.level);
        for (LivingEntity e : k.naka) {
            e.setInvisible(true);
            e.setDeltaMovement(Vec3.ZERO);
            e.fallDistance = 0;
            e.clearFire();
            CombatState.hitstun(e, 4);
            Melee.bar(e, 3);
            if (e instanceof Mob m) {
                m.getNavigation().stop();
                m.setTarget(null);
            }
        }
    }

    /** 割れる。術が途中で終わっても必ず通り、壺に人を残さない */
    private static void waru(JutsuContext ctx, Tubo k, Vec3 p) {
        k.wareta = true;
        Vec3 g = ctx.groundOr(p.add(0, 0.6, 0), 0.6, 5);
        ctx.soundAt(g, "doton.kochuu.wareru", 1.8F, 1F);
        ctx.fx("ware", g).entity(ctx.caster).dir(k.f).range(96).send();
        for (LivingEntity e : k.naka) {
            if (e.isRemoved()) continue;
            e.setInvisible(e.hasEffect(MobEffects.INVISIBILITY));
            if (!e.isAlive()) continue;
            Mobility.blink(e, g.add(0, 0.1, 0), e.getYRot(), 0, 0);
            Mobility.noFall(e, 40);
            Hit.of(ctx).share(0.42F).dir(k.f).knockback(0.35).launch(0.36).heavy().unblockable().effect(NkEffects.CONFUSION, 90).effect(NkEffects.STAGGER, 18).apply(e);
        }
        for (LivingEntity e : ctx.enemies(g.add(0, 0.8, 0), 2.2)) if (!k.naka.contains(e)) Hit.of(ctx).share(0.34F).from(g).knockback(0.5).launch(0.2).apply(e);
        JutsuZone.make(ctx, "doton/kochuu/toge").cylinder(TOGE, 1.3F).delay(12).every(12).life(NOKORU).fade(12).onHit((z, e) -> {
            Hit.of(ctx).share(0.055F).knockback(0).silent().noCombo().apply(e);
            e.setDeltaMovement(e.getDeltaMovement().multiply(0.4, 1, 0.4));
        }).place(g);
    }
}
