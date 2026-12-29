package dev.kiso.ninkai.jutsu.pack.teiban;

import dev.kiso.ninkai.combat.WorldLeftovers;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.Mobility;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 忍法・縮地・標。
 * 題: 人が飛ぶのではない。道のほうが、屏風のように畳まれて足もとへ来る。
 * 標が無いか、しゃがんで使うと、足もとの先に石の道しるべを立てる（三つまで。四つめは一番古い物が抜ける）。
 * 立ったまま使うと、向いている先の標まで、土地が十二扇に折り畳まれ、省いた道のりを金の雲が隠す。畳んだ道をひと足でまたぐと、背後で道がもとの長さへ開く。
 * 標は、敵が近づくと鈴を鳴らして知らせる（遠くに居ても、耳もとで小さく鳴る）。
 */
public final class Shukuchi extends Jutsu {
    /** 畳み始め / 標が目の前に来る / またぐ / 開ききるまで（またいでから） */
    public static final int TATAMU = 2, KURU = 15, MATAGU = 19, HIRAKU = 16;
    /** 扇の数（六曲一双）・道の手前の余白・標の手前の土地 */
    public static final int SEN = 12;
    public static final double TEMAE = 1.0, SAKI = 1.7;
    private static final int KAZU = 3, NAGASA = 20 * 60 * 10;
    private static final double TODOKU = 64, SUZU = 9;

    private static final Map<LivingEntity, List<JutsuZone>> SHIRUBE = WorldLeftovers.track(new WeakHashMap<>());

    public Shukuchi(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity me = ctx.caster;
        List<JutsuZone> l = SHIRUBE.computeIfAbsent(me, k -> new ArrayList<>());
        l.removeIf(z -> z.isRemoved() || z.ending() || z.level() != me.level());
        JutsuZone z = me.isShiftKeyDown() ? null : erabu(me, l);
        if (z == null) tateru(ctx, l);
        else matagu(ctx, z);
    }

    /** 向いている先にいちばん近い標。3歩より手前の物と、読み込まれていない土地の物は選ばない */
    @Nullable
    private static JutsuZone erabu(LivingEntity me, List<JutsuZone> l) {
        JutsuZone best = null;
        double hi = -2;
        Vec3 look = me.getLookAngle().multiply(1, 0, 1).normalize();
        for (JutsuZone z : l) {
            Vec3 d = z.position().subtract(me.position()).multiply(1, 0, 1);
            double far = d.length();
            if (far < 3.5 || far > TODOKU || !me.level().isLoaded(z.blockPosition())) continue;
            double q = d.scale(1 / far).dot(look);
            if (q > hi) {
                hi = q;
                best = z;
            }
        }
        return best;
    }

    // ------------------------------------------------------------ 立てる

    private static void tateru(JutsuContext ctx, List<JutsuZone> l) {
        LivingEntity me = ctx.caster;
        Vec3 f = ctx.forward().multiply(1, 0, 1).normalize(), at = ctx.ground(me.position().add(f.scale(1.5)), 1.2, 3);
        if (at == null) at = ctx.ground(me.position(), 1, 3);
        if (at == null) {
            ctx.fizzle(Component.translatable("jutsu.ninkai.ninpo.shukuchi_shirube.semai"));
            return;
        }
        while (l.size() >= KAZU) l.removeFirst().finish();
        float yaw = (float) (Mth.atan2(-f.x, -f.z) * Mth.RAD_TO_DEG);
        long[] naru = {0};
        Vec3 p = at;
        l.add(JutsuZone.make(ctx, "ninpo/shukuchi_shirube/shirube").cylinder((float) SUZU, 4).life(NAGASA).fade(16).param(yaw).onTick(z -> {
            if (z.age() < 30 || z.age() % 10 != 0 || ctx.level.getGameTime() < naru[0] || z.inside().isEmpty()) return;
            naru[0] = ctx.level.getGameTime() + 70;
            ctx.fx("suzu", z.position()).entity(z).range(64).send();
            ctx.soundAt(z.position().add(0, 1, 0), "ninpo.shukuchi.suzu", 1.2F, 1);
            if (me.isAlive() && me.level() == ctx.level && me.distanceToSqr(z) > 18 * 18) ctx.soundAt(me.getEyePosition().add(z.position().subtract(me.position()).normalize().scale(3)), "ninpo.shukuchi.suzu", 0.22F, 1);
        }).place(p));
        ctx.fx("tatu", p).entity(me).dir(f).range(64).send();
        ctx.soundAt(p, "ninpo.shukuchi.tatu", 1.2F, 1);
    }

    // ------------------------------------------------------------ またぐ

    private static void matagu(JutsuContext ctx, JutsuZone z) {
        LivingEntity me = ctx.caster;
        Vec3 from = me.position(), g = z.position(), d = g.subtract(from).multiply(1, 0, 1), f = d.normalize(), s = new Vec3(-f.z, 0, f.x);
        // 着く所: 標の手前。ふさがっていれば脇、向こう側
        Vec3 to = null;
        for (double[] q : new double[][] {{-1.05, 0}, {-0.6, 0.9}, {-0.6, -0.9}, {0, 1.2}, {0, -1.2}, {1.1, 0}}) {
            Vec3 a = ctx.ground(g.add(f.scale(q[0])).add(s.scale(q[1])).add(0, 0.6, 0), 1.5, 2.5);
            if (a != null && ctx.level.noCollision(me, me.getDimensions(me.getPose()).makeBoundingBox(a.add(0, 0.02, 0)))) {
                to = a;
                break;
            }
        }
        if (to == null) {
            ctx.fizzle(Component.translatable("jutsu.ninkai.ninpo.shukuchi_shirube.fusagu"));
            return;
        }
        float yaw = (float) (-Mth.atan2(f.x, f.z) * Mth.RAD_TO_DEG);
        Vec3 r = g.subtract(from), tuku = to;
        Mobility.root(me, KURU);
        Mobility.noFall(me, 50);
        ctx.fx("tatamu", from).entity(me).target(z).dir(f).params((float) r.x, (float) r.y, (float) r.z).range(128).send();
        ctx.fx("tatamu_saki", g).entity(me).target(z).dir(f).params((float) r.x, (float) r.y, (float) r.z).range(64).send();
        ctx.sound("ninpo.shukuchi.tatamu", 1.3F, 1);
        if (r.lengthSqr() > 20 * 20) ctx.soundAt(g, "ninpo.shukuchi.tatamu", 0.9F, 0.96F);
        ctx.later(KURU - 1, () -> {
            ctx.anim("jutsu_matagu");
            ctx.sound("ninpo.shukuchi.matagu", 1.2F, 1);
        });
        ctx.detached(KURU, 1, 2, i -> {
            if (!me.isAlive() || me.level() != ctx.level) return;
            if (i == 0) {
                // ひと足。畳んだ道の上を越えていく
                Mobility.iframes(me, MATAGU - KURU + 4);
                Mobility.rush(me, f.scale(0.30), MATAGU - KURU, 0);
            }
        });
        ctx.later(MATAGU, () -> {
            if (!me.isAlive() || me.level() != ctx.level) return;
            Vec3 mae = tuku.subtract(f.scale(0.35));
            boolean naka = ctx.level.noCollision(me, me.getDimensions(me.getPose()).makeBoundingBox(mae.add(0, 0.02, 0)));
            if (!Mobility.blink(me, naka ? mae : tuku, yaw, me.getXRot() * 0.5F, 0)) return;
            if (naka) Mobility.rush(me, f.scale(0.175), 2, 0);
            ctx.soundAt(tuku, "ninpo.shukuchi.hiraku", 1.3F, 1);
            if (r.lengthSqr() > 20 * 20) ctx.soundAt(from, "ninpo.shukuchi.hiraku", 0.9F, 0.96F);
        });
    }
}
