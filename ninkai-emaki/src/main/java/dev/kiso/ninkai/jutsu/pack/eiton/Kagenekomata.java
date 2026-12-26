package dev.kiso.ninkai.jutsu.pack.eiton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * 影遁・影猫又。
 * 題: 影の中で六つの目が開く。
 * 流れ: 足もとの影に金の目が三対開く → 二股の尾の黒猫が三匹、伸びをしながら出てくる → 音もなく駆け、敵の肩へ跳び乗って引っ掻く → 手の物を咥えて術者の足もとへ運ぶ → 仕事が済めば傍で香箱を組み、喉を鳴らす → 影へ帰る。
 * 見せ場: 肩に乗って引っ掻く猫と、得意げに尾を立てて獲物を運んでくる姿。
 */
public final class Kagenekomata extends Jutsu {
    /** 見た目へ渡す様子 */
    public static final int OKIRU = 0, HASHIRU = 1, TOBU = 2, KAKU = 3, HAKOBU = 4, KUTSUROGU = 5, ARAU = 6;
    /** 目が開いてから猫が出るまで / 伸びの長さ / 居る長さ / 影へ帰る長さ */
    public static final int ME = 10, NOBI = 28, INOCHI = 250, KAERU = 16;
    /** 跳ぶ前に尻を振る長さ、宙にいる長さ */
    public static final int NERAU = 5, TOBI = 6;
    private static final double HAYASA = 0.62;
    /** 傍で待つ所（右、前） */
    private static final double[][] BASHO = {{-1.5, 1.1}, {1.5, 0.9}, {0.5, -1.7}};

    public Kagenekomata(Properties p) {
        super(p);
    }

    private static final class Neko {
        final int i;
        JutsuZone z;
        @Nullable LivingEntity emono;
        int you, t, toshi, shigoto, side = 1, mawari;
        double speed = 0.2;
        Vec3 dir = Vec3.ZERO, kara = Vec3.ZERO;
        ItemStack kuwaeta = ItemStack.EMPTY;

        Neko(int i) {
            this.i = i;
        }
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity who = ctx.caster;
        Vec3 f = ctx.forward(), r = new Vec3(-f.z, 0, f.x), at = ctx.groundOr(who.position(), 1, 4);
        ctx.fx("me", at).entity(who).dir(f).send();
        ctx.sound("eiton.kagenekomata.me", 1F, 1F);
        Neko[] mure = {new Neko(0), new Neko(1), new Neko(2)};
        for (Neko n : mure) {
            Vec3 p = ctx.groundOr(at.add(r.scale((n.i - 1) * 1.7)).add(f.scale(n.i == 1 ? 1.9 : 1.2)).add(0, 1, 0), 1, 4);
            n.dir = f.add(r.scale((n.i - 1) * 0.25)).normalize();
            ctx.later(ME + n.i * 3, () -> {
                n.z = JutsuZone.make(ctx, "eiton/kagenekomata/neko").cylinder(0.5F, 1F).life(INOCHI + 200).fade(KAERU).onTick(z -> ugoku(ctx, mure, n, z)).onEnd(z -> otosu(ctx, n, z.position())).place(p);
                n.z.setVelocity(n.dir.scale(0.004));
                if (n.i == 0) ctx.soundAt(p, "eiton.kagenekomata.okiru", 1F, 1F);
            });
        }
    }

    private static void hairu(JutsuContext ctx, Neko n, int you) {
        n.you = you;
        n.t = 0;
        n.z.setParam(you + 8F * (n.emono == null || you != KAKU ? 0 : n.emono.getId()));
        if (you == TOBU) ctx.soundAt(n.z.position(), "eiton.kagenekomata.tobu", 1F, 0.95F + 0.06F * n.i);
        if (you == KUTSUROGU) ctx.soundAt(n.z.position(), "eiton.kagenekomata.goro", 0.9F, 0.94F + 0.07F * n.i);
    }

    private static void ugoku(JutsuContext ctx, Neko[] mure, Neko n, JutsuZone z) {
        if (z.ending()) return;
        LivingEntity who = ctx.caster;
        if (!who.isAlive() || who.isRemoved() || who.level() != z.level() || n.toshi++ > INOCHI && n.you != KAKU && n.you != TOBU) {
            z.setVelocity(Vec3.ZERO);
            z.finish();
            return;
        }
        n.t++;
        Vec3 at = z.position();
        if (n.emono != null && (!n.emono.isAlive() || n.emono.level() != z.level() || n.emono.distanceToSqr(who) > 40 * 40)) n.emono = null;
        switch (n.you) {
            case OKIRU -> {
                z.setVelocity(n.dir.scale(0.004));
                if (n.t >= NOBI) kimeru(ctx, mure, n);
            }
            case HASHIRU -> {
                if (n.emono == null) {
                    kimeru(ctx, mure, n);
                    return;
                }
                Vec3 to = n.emono.position().subtract(at);
                double d = to.horizontalDistance() - n.emono.getBbWidth() * 0.5;
                if (d < 3.6 && Math.abs(to.y) < 4 && Targets.lineOfSight(ctx.level, at.add(0, 0.7, 0), n.emono)) {
                    n.kara = at;
                    n.dir = to.multiply(1, 0, 1).normalize();
                    hairu(ctx, n, TOBU);
                    z.setVelocity(n.dir.scale(0.01));
                    return;
                }
                n.speed += (HAYASA - n.speed) * 0.25;
                muku(n, to, 24);
                aruku(ctx, n, z, at, n.speed);
                if (n.t > 90) hairu(ctx, n, HAKOBU);
            }
            case TOBU -> tobu(ctx, mure, n, z, at);
            case KAKU -> kaku(ctx, mure, n, z, at);
            case HAKOBU -> hakobu(ctx, mure, n, z, at);
            default -> kutsurogu(ctx, mure, n, z, at);
        }
    }

    /** 次の獲物を探す。居なければ術者の傍へ戻る */
    private static void kimeru(JutsuContext ctx, Neko[] mure, Neko n) {
        n.emono = n.shigoto >= 2 || n.toshi > INOCHI - 30 ? null : sagasu(ctx, mure, n, n.shigoto == 0 ? 18 : 12);
        hairu(ctx, n, n.emono == null ? HAKOBU : HASHIRU);
    }

    @Nullable
    private static LivingEntity sagasu(JutsuContext ctx, Neko[] mure, Neko n, double han) {
        LivingEntity best = null, main = n.shigoto == 0 ? ctx.target(28, 24) : null;
        double min = Double.MAX_VALUE;
        List<LivingEntity> l = ctx.enemies(ctx.caster.position().add(0, 1, 0), han);
        if (main != null && !l.contains(main)) l = java.util.stream.Stream.concat(l.stream(), java.util.stream.Stream.of(main)).toList();
        for (LivingEntity t : l) {
            double d = t.distanceTo(ctx.caster) - (t == main ? 5 : 0);
            // 他の猫が狙っている相手は後回し
            for (Neko o : mure) if (o != n && o.emono == t && o.you != HAKOBU && o.you < KUTSUROGU) d += 9;
            if (d < min) {
                min = d;
                best = t;
            }
        }
        return best;
    }

    /** 肩の上 */
    private static Vec3 kata(LivingEntity t) {
        return t.position().add(0, t.getBbHeight() * 0.80 - 0.20, 0).subtract(Vec3.directionFromRotation(0, t.yBodyRot).scale(t.getBbWidth() * 0.45));
    }

    private static void tobu(JutsuContext ctx, Neko[] mure, Neko n, JutsuZone z, Vec3 at) {
        if (n.emono == null) {
            kimeru(ctx, mure, n);
            return;
        }
        int k = n.t - NERAU;
        if (k < 0) {
            n.kara = at;
            muku(n, n.emono.position().subtract(at), 40);
            z.setVelocity(n.dir.scale(0.005));
            return;
        }
        float u = (k + 1) / (float) TOBI;
        Vec3 to = kata(n.emono), v = to.subtract(n.kara);
        if (v.length() > 7) to = n.kara.add(v.normalize().scale(7));
        z.setVelocity(n.kara.lerp(to, u).add(0, 3.2 * u * (1 - u), 0).subtract(at));
        if (k < TOBI - 1) return;
        if (to.distanceTo(kata(n.emono)) < 1) hairu(ctx, n, KAKU);
        else hairu(ctx, n, HASHIRU);
    }

    /** 肩にしがみつき、左右の前足で四度。二度目で手の物を奪う */
    private static void kaku(JutsuContext ctx, Neko[] mure, Neko n, JutsuZone z, Vec3 at) {
        LivingEntity t = n.emono;
        if (t == null) {
            orosu(ctx, mure, n);
            return;
        }
        z.setVelocity(kata(t).subtract(at));
        n.dir = Vec3.directionFromRotation(0, t.yBodyRot);
        if (n.t % 5 == 2 && n.t < 20) {
            ctx.fxOn(t, "kaku").pos(t.position().add(0, t.getBbHeight() * 0.86, 0)).dir(n.dir).scale(Mth.clamp(t.getBbWidth() / 0.6F, 0.8F, 2F)).params(n.t / 5).send();
            ctx.soundAt(at, "eiton.kagenekomata.kaku", 1F, 1F);
            Hit.of(ctx).share(0.09F).from(at).knockback(0).hitstun(4).hitstop(1).apply(t);
            if (n.t == 7) ubau(ctx, n, t);
        }
        if (n.t >= 21) orosu(ctx, mure, n);
    }

    /** 手の物を咥える。敵から取った物は足もとに落とす。相手が人なら、奪うのは影だけで、しばらくその品を使えなくする */
    private static void ubau(JutsuContext ctx, Neko n, LivingEntity t) {
        ItemStack s = t.getItemInHand(InteractionHand.MAIN_HAND);
        if (s.isEmpty() || !n.kuwaeta.isEmpty()) return;
        if (t instanceof Player p) {
            p.getCooldowns().addCooldown(s.getItem(), 80);
        } else if (t instanceof Mob m) {
            n.kuwaeta = s.copy();
            m.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        } else return;
        ctx.fx("kuwaeru", t.position().add(0, 1, 0)).entity(n.z).params(Item.getId(s.getItem())).send();
        ctx.soundAt(t.position(), "eiton.kagenekomata.ubau", 1F, 1F);
    }

    private static void orosu(JutsuContext ctx, Neko[] mure, Neko n) {
        n.shigoto++;
        n.emono = null;
        n.speed = 0.3;
        if (n.kuwaeta.isEmpty()) kimeru(ctx, mure, n);
        else hairu(ctx, n, HAKOBU);
    }

    private static Vec3 basho(JutsuContext ctx, Neko n) {
        Vec3 f = Vec3.directionFromRotation(0, ctx.caster.getYRot()), r = new Vec3(-f.z, 0, f.x);
        return ctx.groundOr(ctx.caster.position().add(r.scale(BASHO[n.i][0])).add(f.scale(BASHO[n.i][1])).add(0, 1, 0), 1, 4);
    }

    private static void hakobu(JutsuContext ctx, Neko[] mure, Neko n, JutsuZone z, Vec3 at) {
        Vec3 to = basho(ctx, n).subtract(at);
        double d = to.horizontalDistance();
        if (d < 0.5 && Math.abs(to.y) < 1.5) {
            otosu(ctx, n, at);
            z.setVelocity(Vec3.ZERO);
            LivingEntity t = n.shigoto < 2 && n.toshi < INOCHI - 40 ? sagasu(ctx, mure, n, 12) : null;
            n.emono = t;
            n.speed = 0.2;
            hairu(ctx, n, t != null ? HASHIRU : n.i == 1 ? ARAU : KUTSUROGU);
            return;
        }
        double want = d > 7 ? HAYASA : Math.min(0.34, 0.10 + d * 0.10);
        n.speed += (want - n.speed) * 0.25;
        muku(n, to, d < 2 ? 60 : 24);
        aruku(ctx, n, z, at, Math.min(n.speed, d));
        if (n.t > 120) {
            otosu(ctx, n, at);
            z.finish();
        }
    }

    /** 咥えた物を術者の足もとへ落とす */
    private static void otosu(JutsuContext ctx, Neko n, Vec3 at) {
        if (n.kuwaeta.isEmpty()) return;
        ItemStack s = n.kuwaeta;
        n.kuwaeta = ItemStack.EMPTY;
        ItemEntity e = new ItemEntity(ctx.level, at.x, at.y + 0.3, at.z, s, 0, 0.12, 0);
        e.setDefaultPickUpDelay();
        ctx.level.addFreshEntity(e);
        if (n.z != null) ctx.fx("kuwaeru", at).entity(n.z).params(0).send();
        ctx.soundAt(at, "eiton.kagenekomata.otosu", 1F, 1F);
    }

    /** 傍で香箱を組む。喉の音がわずかに傷を癒やす */
    private static void kutsurogu(JutsuContext ctx, Neko[] mure, Neko n, JutsuZone z, Vec3 at) {
        z.setVelocity(n.dir.scale(0.0005));
        if (at.distanceTo(ctx.caster.position()) > 5) {
            hairu(ctx, n, HAKOBU);
            return;
        }
        if (n.t % 20 == 0) ctx.caster.heal(0.5F);
        if (n.shigoto < 2 && n.t % 10 == 5 && n.toshi < INOCHI - 40) {
            LivingEntity t = sagasu(ctx, mure, n, 9);
            if (t != null) {
                n.emono = t;
                hairu(ctx, n, HASHIRU);
            }
        }
    }

    // ------------------------------------------------------------ 足

    private static void muku(Neko n, Vec3 to, float max) {
        if (n.mawari > 0) {
            n.mawari--;
            return;
        }
        if (to.horizontalDistanceSqr() < 0.01) return;
        double now = Mth.atan2(n.dir.z, n.dir.x), want = Mth.atan2(to.z, to.x);
        float d = Mth.clamp(Mth.wrapDegrees((float) ((want - now) * Mth.RAD_TO_DEG)), -max, max) * Mth.DEG_TO_RAD;
        n.dir = new Vec3(Math.cos(now + d), 0, Math.sin(now + d));
    }

    /** 向いた方へ。登れない壁は左右へ回り込む */
    private static void aruku(JutsuContext ctx, Neko n, JutsuZone z, Vec3 at, double speed) {
        for (int i = 0; i < 9; i++) {
            float off = (i + 1) / 2 * 32 * (i % 2 == 1 ? n.side : -n.side);
            Vec3 d = i == 0 ? n.dir : n.dir.yRot(off * Mth.DEG_TO_RAD), next = ashiba(ctx, at, d, speed), saki = ashiba(ctx, at, d, speed + 0.6);
            if (next == null || saki == null && i < 8) continue;
            if (i > 0) {
                if (i % 2 == 0) n.side = -n.side;
                n.dir = d;
                n.mawari = 4;
            }
            double y = saki != null && saki.y > next.y + 0.3 ? Mth.lerp(0.5, next.y, saki.y) : next.y;
            z.setVelocity(new Vec3(next.x - at.x, Mth.clamp(y - at.y, -0.8, 0.8), next.z - at.z));
            return;
        }
        z.setVelocity(Vec3.ZERO);
        if (n.t > 20) z.finish();
    }

    /** 立てる所。猫なので四段の壁まで駆け上がる */
    @Nullable
    private static Vec3 ashiba(JutsuContext ctx, Vec3 at, Vec3 dir, double step) {
        Vec3 to = at.add(dir.scale(step));
        for (double up = 1.2; up < 5; up += 1) {
            Vec3 g = ctx.surface(to, up, 10);
            if (g != null && g.y < to.y + up - 0.05) return g;
        }
        return null;
    }
}
