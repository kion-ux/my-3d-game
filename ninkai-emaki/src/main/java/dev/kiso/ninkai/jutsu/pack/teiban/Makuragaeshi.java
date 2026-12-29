package dev.kiso.ninkai.jutsu.pack.teiban;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.melee.Melee;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.jutsu.pack.katon.Suzaku;
import dev.kiso.ninkai.mobility.Mobility;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * 瞳術・枕返し。目を合わせた者の足もとに大きな箱枕が立ち、いたずら小僧がそれを返す。
 * とたんにその者だけ天地が逆さになり、空に敷かれた畳へ「落ちて」いく。もう一度返すと、今度は本当の地面へ落ちる。
 */
public final class Makuragaeshi extends Jutsu {
    /** 枕が立つ / 返す / 空の畳に着く / もう一度返す / 地面に着く / 小僧が引っこんで終わる */
    public static final int MAKURA = 4, KAESU = 23, TENJO = 39, MODOSU = 46, OTIRU = 54, OWARI = 74;
    /** 枕の高さ / 空の畳までの隙間 / 巻きこむ広さ */
    public static final float TAKA = 1.6F, SORA = 7F, HIROSA = 1.9F;

    public Makuragaeshi(Properties p) {
        super(p);
    }

    /** 足の高さ。ten=空の畳の高さ、h=背丈。逆さに立つので、着いた時の足は畳から背丈だけ下。サーバーと下見で同じ式を使う */
    public static double takasa(double t, double ten, double h) {
        double ue = ten - h;
        if (t < MAKURA) return 0;
        if (t < KAESU) return TAKA * Math.min(1, (t - MAKURA) / 3) + 0.55 * Math.max(0, Math.sin(Math.min(1, (t - MAKURA) / 7) * Math.PI));
        if (t < TENJO) return Mth.lerp(Math.pow((t - KAESU) / (TENJO - KAESU), 1.8), TAKA, ue);
        if (t < MODOSU) return ue - 0.22 * Math.max(0, Math.sin((t - TENJO) / 5 * Math.PI)) * (t < TENJO + 5 ? 1 : 0);
        return ue * (1 - Math.pow(Mth.clamp((t - MODOSU) / (OTIRU - MODOSU), 0, 1), 1.9));
    }

    /** 体の傾き（度）。大物は逆立ちしかけて、よろめいて戻る */
    public static float sakasa(float t, boolean oomono) {
        if (t < KAESU || t > MODOSU + 6) return 0;
        if (oomono) return t < KAESU + 5 ? 62 * smooth((t - KAESU) / 5F) : 62 * (1 - smooth((t - KAESU - 9) / 8F));
        return t < MODOSU ? 180 * smooth((t - KAESU) / 6F) : 180 + 180 * smooth((t - MODOSU) / 6F);
    }

    private static float smooth(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    /** 浮かばない相手 */
    public static boolean oomono(LivingEntity e) {
        return Boss.is(e) || e.getBbWidth() > 1.7F || e.getBbHeight() > 3.2F;
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity prey = ctx.target(20, 16);
        Vec3 me = ctx.caster.position(), at = prey != null ? ctx.groundOr(prey.position().add(0, 0.5, 0), 0.5, 6) : ctx.aimGround(14);
        Vec3 d = at.subtract(me).multiply(1, 0, 1), f = d.lengthSqr() < 0.04 ? ctx.forward() : d.normalize();
        // 天井があれば、そこが空の畳
        double ten = Mth.clamp(Suzaku.headroom(ctx.level, at.add(0, 1, 0), 12) + 1, TAKA + 2.4, TAKA + SORA + 1.8);
        ctx.soundAt(ctx.eye(), "doujutsu.makuragaeshi.awaseru", 1, 1);
        var fx = ctx.fx("awaseru", ctx.eye()).entity(ctx.caster).range(64);
        if (prey != null) fx.target(prey);
        else fx.target(at.add(0, 1.2, 0));
        fx.send();
        List<LivingEntity> l = new ArrayList<>();
        ctx.detached(1, 1, OTIRU, i -> maitoki(ctx, at, f, prey, ten, l, i + 1));
    }

    private static void maitoki(JutsuContext ctx, Vec3 at, Vec3 f, LivingEntity prey, double ten, List<LivingEntity> l, int t) {
        if (t == MAKURA) {
            l.addAll(ctx.enemies(at.add(0, 0.8, 0), HIROSA));
            if (prey != null && prey.isAlive() && !l.contains(prey) && prey.distanceToSqr(at) < 9) l.add(prey);
            l.sort(Comparator.comparingDouble(e -> e == prey ? -1 : e.distanceToSqr(at)));
            while (l.size() > 3) l.removeLast();
            l.removeIf(e -> e.isPassenger() || e.isVehicle() || !Hit.of(ctx).share(0.08F).from(at).knockback(0).silent().noCombo().apply(e).landed());
            ctx.soundAt(at, "doujutsu.makuragaeshi.deru", 1.2F, 1);
            float[] p = new float[2 + l.size()];
            p[0] = (float) ten;
            for (int i = 0; i < l.size(); i++) p[2 + i] = l.get(i).getId() * (oomono(l.get(i)) ? -1 : 1);
            p[1] = l.size();
            ctx.fx("makura", at).entity(ctx.caster).dir(f).params(p).range(80).send();
        }
        if (t < MAKURA) return;
        if (t == KAESU - 8) ctx.soundAt(at.add(0, 1.5, 0), "doujutsu.makuragaeshi.warau", 1, 1);
        if (t == KAESU || t == MODOSU) ctx.soundAt(at.add(0, 0.8, 0), t == KAESU ? "doujutsu.makuragaeshi.kaesu" : "doujutsu.makuragaeshi.modosu", 1.6F, 1);
        if (t == KAESU + 14) ctx.soundAt(at.add(0, 1.5, 0), "doujutsu.makuragaeshi.kerakera", 1.1F, 1);
        l.removeIf(e -> e.isRemoved() || !e.isAlive() || e.level() != ctx.level);
        boolean kitu = false;
        for (LivingEntity e : l) {
            boolean oo = oomono(e);
            e.fallDistance = 0;
            CombatState.hitstun(e, 4);
            Melee.bar(e, 3);
            if (e instanceof Mob m) m.getNavigation().stop();
            if (oo) {
                if (t == KAESU) Hit.of(ctx).share(0.5F).knockback(0).unblockable().effect(NkEffects.STAGGER, 26).apply(e);
                continue;
            }
            double saki = at.y + takasa(Math.min(OTIRU, t + 1), ten, e.getBbHeight());
            Vec3 yoko = at.subtract(e.position()).multiply(0.10, 0, 0.10);
            e.setDeltaMovement(yoko.x, Mth.clamp(saki - e.getY(), -2.6, 1.6), yoko.z);
            e.hurtMarked = true;
            if (t == TENJO) {
                Hit.of(ctx).share(0.22F).knockback(0).unblockable().apply(e);
                kitu = true;
            }
            if (t == OTIRU) {
                Mobility.noFall(e, 30);
                Hit.of(ctx).share(0.70F).dir(new Vec3(0, -1, 0)).knockback(0).launch(0.30).heavy().unblockable().effect(NkEffects.STAGGER, 22).apply(e);
            }
        }
        if (kitu) ctx.soundAt(at.add(0, ten, 0), "doujutsu.makuragaeshi.ten", 1.4F, 1);
        if (t == OTIRU) {
            ctx.soundAt(at, l.isEmpty() ? "doujutsu.makuragaeshi.hikkomu" : "doujutsu.makuragaeshi.otiru", 1.5F, 1);
            for (LivingEntity e : ctx.enemies(at.add(0, 0.6, 0), 2.6)) if (!l.contains(e)) Hit.of(ctx).share(0.20F).from(at).knockback(0.5).launch(0.2).apply(e);
            ctx.later(OWARI - OTIRU - 8, () -> ctx.soundAt(at, "doujutsu.makuragaeshi.hikkomu", 1, 1));
        }
    }
}
