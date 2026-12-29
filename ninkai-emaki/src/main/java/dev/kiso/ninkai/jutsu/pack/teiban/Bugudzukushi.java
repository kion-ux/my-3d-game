package dev.kiso.ninkai.jutsu.pack.teiban;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 口寄せ・武具尽くし。頭の上へ放った巻物が体のまわりに渦を巻き、墨で書かれた武具の名が、本物になって並ぶ。
 * 二十本が降り注いで地面に刺さり、しばらく残る。近づいて抜けば、その武具の大技を一度だけ放てる（三本まで）。
 */
public final class Bugudzukushi extends Jutsu {
    /** 数と、種類 0=刀 1=槍 2=斧 3=鎌 4=薙刀 5=大太刀 */
    public static final int KAZU = 20, SHU = 6;
    /** 巻物を放る / 字が武具になりはじめる / 切っ先がそろって敵を向く / 放つ / 飛ぶ長さ / 残る / 紙へ帰る */
    public static final int NAGERU = 3, JI = 8, SOROU = 22, HANATU = 28, TOBU = 8, SASARI = HANATU + TOBU + 16, NOKORU = 170, KAERU = 16;
    /** 抜いて、当たるまで / 抜ける近さ / 抜ける数 */
    public static final int ATE = 9, NUKU = 3;
    public static final double CHIKAI = 3.8;

    private static final class Bugu {
        Vec3 mato;
        int seed, nuita;
        long moto;
        boolean owari;
    }

    public Bugudzukushi(Properties p) {
        super(p);
    }

    /** i 本目が放たれる時 / 刺さる時 */
    public static int hanatu(int i) {
        return HANATU + i * 4 / 5;
    }

    public static int sasaru(int i) {
        return hanatu(i) + TOBU;
    }

    private static double hash(int seed, int i) {
        double x = Math.sin(seed * 12.9898 + i * 78.233) * 43758.5453;
        return x - Math.floor(x);
    }

    /** 的から見た、i 本目の刺さる場所。はじめの六本は的のすぐそば */
    public static Vec3 basho(int seed, int i) {
        double r = i % 3 == 0 ? 0.35 + 0.55 * hash(seed, i) : 1.1 + 2.7 * Math.sqrt(hash(seed, i + 40)), a = i * 2.39996 + hash(seed, i + 80) * 0.9;
        return new Vec3(Math.cos(a) * r, 0, Math.sin(a) * r);
    }

    @Override
    public void execute(JutsuContext ctx) {
        Bugu b = ctx.data(Bugu.class, Bugu::new);
        b.seed = ctx.random.nextInt(1000);
        LivingEntity prey = ctx.target(24, 20);
        b.mato = prey != null ? ctx.groundOr(prey.position().add(0, 0.5, 0), 0.5, 8) : ctx.aimGround(16);
        b.moto = ctx.level.getGameTime();
        ctx.fx("maki", ctx.caster.position()).entity(ctx.caster).target(b.mato).params(b.seed).range(96).send();
        ctx.sound("kuchiyose.bugudzukushi.nageru", 1.2F, 1);
        ctx.later(JI, () -> ctx.sound("kuchiyose.bugudzukushi.naru", 1.2F, 1));
        ctx.later(SOROU, () -> ctx.sound("kuchiyose.bugudzukushi.sorou", 1.3F, 1));
        ctx.later(HANATU - 3, () -> {
            // 放つ間際に、もう一度ねらう
            if (prey != null && prey.isAlive() && prey.distanceTo(ctx.caster) < 30) b.mato = ctx.groundOr(prey.position().add(prey.getDeltaMovement().multiply(4, 0, 4)).add(0, 0.5, 0), 0.5, 8);
            ctx.fx("nerau", b.mato).entity(ctx.caster).range(96).send();
        });
        for (int i = 0; i < KAZU; i++) {
            int n = i;
            if (i % 2 == 0) ctx.later(hanatu(i), () -> ctx.sound("kuchiyose.bugudzukushi.hanatu", 0.9F, 0.94F + 0.12F * ctx.random.nextFloat()));
            ctx.later(sasaru(i), () -> sasaru(ctx, b, n));
        }
        ctx.later(NOKORU, () -> {
            b.owari = true;
            ctx.closeFollowUp();
            ctx.sound("kuchiyose.bugudzukushi.kaeru", 1, 1);
        });
        ctx.openFollowUp(SASARI - 4, NOKORU - SASARI - 4);
    }

    private static void sasaru(JutsuContext ctx, Bugu b, int i) {
        Vec3 p = ctx.groundOr(b.mato.add(basho(b.seed, i)).add(0, 1.5, 0), 1.5, 5);
        ctx.soundAt(p, "kuchiyose.bugudzukushi.sasaru", 1.1F, 0.92F + 0.16F * ctx.random.nextFloat());
        for (LivingEntity e : ctx.enemies(p.add(0, 0.7, 0), 1.25)) Hit.of(ctx).share(0.13F).from(p.add(0, 3, 0)).knockback(0.08).noCombo().apply(e);
    }

    @Override
    public FollowUp followUp() {
        return new FollowUp("jutsu.ninkai.kuchiyose.bugudzukushi.follow", SASARI - 4, NOKORU - SASARI - 4, Bugudzukushi::nuku);
    }

    /** いちばん近い武具を抜いて、その武具の大技を放つ */
    private static void nuku(JutsuContext ctx) {
        Bugu b = ctx.data(Bugu.class);
        if (b == null || b.owari || !ctx.caster.isAlive()) return;
        int left = (int) (NOKORU - 6 - (ctx.level.getGameTime() - b.moto)), no = -1;
        if (left <= 0 || Integer.bitCount(b.nuita) >= NUKU) return;
        double near = CHIKAI;
        for (int i = 0; i < KAZU; i++) {
            double d = b.mato.add(basho(b.seed, i)).subtract(ctx.caster.position()).horizontalDistance();
            if ((b.nuita >> i & 1) == 0 && d < near) {
                near = d;
                no = i;
            }
        }
        if (no < 0) { // 届かない。受付だけ残す
            ctx.openFollowUp(4, left);
            return;
        }
        b.nuita |= 1 << no;
        int shu = no % SHU;
        ctx.anim(shu == 1 ? "jutsu_bugu_tuki" : shu == 2 ? "jutsu_bugu_uti" : "jutsu_bugu_yoko");
        ctx.sound("kuchiyose.bugudzukushi.nuku", 1, 1);
        ctx.fx("nuku", ctx.caster.position()).entity(ctx.caster).dir(ctx.forward()).params(no).range(80).send();
        ctx.later(ATE, () -> waza(ctx, shu));
        if (Integer.bitCount(b.nuita) < NUKU && left > 24) ctx.openFollowUp(14, left - 14);
    }

    private static void waza(JutsuContext ctx, int shu) {
        LivingEntity me = ctx.caster;
        if (!me.isAlive()) return;
        Vec3 f = ctx.forward(), o = me.position().add(0, 1, 0);
        ctx.sound("kuchiyose.bugudzukushi." + (shu == 1 ? "tuki" : shu == 2 ? "uti" : "yoko"), 1.3F, shu == 5 ? 0.86F : shu == 3 ? 1.1F : 1);
        switch (shu) {
            case 1 -> ctx.enemiesInCone(o.subtract(f), f, 9.5, 11).forEach(e -> Hit.of(ctx).share(0.40F).dir(f).knockback(1.1).heavy().effect(NkEffects.STAGGER, 12).apply(e));
            case 2 -> {
                Vec3 at = ctx.groundOr(me.position().add(f.scale(2.4)).add(0, 1, 0), 1, 4);
                ctx.enemies(at.add(0, 0.8, 0), 3.4).forEach(e -> Hit.of(ctx).share(0.40F).from(at).knockback(0.3).launch(0.55).heavy().effect(NkEffects.STAGGER, 16).apply(e));
            }
            case 3 -> ctx.enemiesInCone(o, f, 7.5, 58).forEach(e -> {
                Hit.of(ctx).share(0.28F).dir(f.scale(-1)).knockback(0).apply(e);
                Vec3 g = me.position().add(f.scale(1.8)).subtract(e.position()).multiply(1, 0, 1);
                double v = Mth.clamp(g.length() * 0.24, 0, 1.4) * (Boss.is(e) ? 0.2 : 1);
                if (g.lengthSqr() > 0.2) e.setDeltaMovement(g.normalize().scale(v).add(0, 0.22, 0));
                e.hurtMarked = true;
            });
            case 4 -> ctx.enemies(o, 4.8).forEach(e -> Hit.of(ctx).share(0.34F).from(me.position()).knockback(0.9).launch(0.2).apply(e));
            default -> ctx.enemiesInCone(o.subtract(f.scale(0.6)), f, shu == 5 ? 7 : 5.2, 72).forEach(e -> Hit.of(ctx).share(shu == 5 ? 0.42F : 0.34F).dir(f).knockback(0.7).heavy().apply(e));
        }
    }
}
