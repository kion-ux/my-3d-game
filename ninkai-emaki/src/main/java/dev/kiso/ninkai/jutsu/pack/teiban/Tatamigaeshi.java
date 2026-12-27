package dev.kiso.ninkai.jutsu.pack.teiban;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.jutsu.projectile.JutsuProjectile;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 忍法・畳返し: 床を叩くと、手前から順に畳が三段六枚、奥の辺を軸に「ばたん」と立つ。
 * 乗っていた者は跳ね上がり、立った畳は飛び道具を刺して止める。もう一度叩くと、奥から順に敵の側へ倒れて下敷きにする。
 */
public final class Tatamigaeshi extends Jutsu {
    /** 畳の幅と長さ（ブロック）、段の数 */
    public static final double HABA = 1.5, NAGA = 3.0;
    public static final int DAN = 3;
    /** 叩く / 一段目が立ち始める / 段ごとの間 / 立ちきるまで / 立っている長さ */
    public static final int TATAKU = 4, TATSU = 6, AIDA = 4, OKIRU = 4, NOKORU = 170;
    /** もう一度叩いてから: 倒れ始め / 段の間 / 倒れきるまで */
    public static final int OSU = 4, OSU_AIDA = 2, TAORERU = 5;

    private static final class Tatami {
        Vec3 f, side;
        /** 段ごとの軸（奥の辺）の中央 */
        final Vec3[] jiku = new Vec3[DAN];
        final double[] soko = new double[DAN];
        final Set<Integer> uketa = new HashSet<>();
        int t, osu = -1, sasari;
        boolean owari;
    }

    public Tatamigaeshi(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        Tatami n = ctx.data(Tatami.class, Tatami::new);
        n.f = ctx.forward();
        n.side = new Vec3(-n.f.z, 0, n.f.x);
        Vec3 me = ctx.caster.position(), mae = ctx.groundOr(me.add(n.f.scale(0.8)), 1.2, 4);
        float[] v = new float[DAN * 2];
        for (int i = 0; i < DAN; i++) {
            Vec3 g = ctx.groundOr(me.add(n.f.scale(0.8 + NAGA * (i + 1))).add(0, mae.y - me.y, 0), 2.2, 4);
            if (Math.abs(g.y - mae.y) > 2.4) g = new Vec3(g.x, mae.y, g.z);
            n.jiku[i] = g;
            n.soko[i] = mae.y;
            v[i * 2] = (float) (mae.y - me.y);
            v[i * 2 + 1] = (float) (g.y - me.y);
            mae = g;
        }
        ctx.fx("tatsu", me).entity(ctx.caster).dir(n.f).params(v).range(72).send();
        ctx.later(TATAKU, () -> ctx.soundAt(me.add(n.f), "ninpo.tatamigaeshi.tataku", 1.1F, 1F));
        for (int i = 0; i < DAN; i++) {
            int k = i;
            ctx.later(TATSU + i * AIDA, () -> hane(ctx, n, k));
            ctx.later(TATSU + i * AIDA + OKIRU - 1, () -> ctx.soundAt(n.jiku[k], "ninpo.tatamigaeshi.tatsu", 1.1F, 1F - 0.05F * k));
        }
        ctx.detached(TATSU, 1, NOKORU - TATSU, x -> {
            n.t = TATSU + x;
            if (n.osu < 0 && !n.owari) tate(ctx, n);
        });
        ctx.openFollowUp(TATSU + DAN * AIDA + 2, NOKORU - 30);
    }

    /** k 段目の、寝ている畳の上にいる者を跳ね上げる */
    private static void hane(JutsuContext ctx, Tatami n, int k) {
        for (LivingEntity e : ctx.enemies(naka(n, k), 2.6)) {
            Vec3 d = e.position().subtract(n.jiku[k]);
            double ahead = d.dot(n.f), yoko = Math.abs(d.dot(n.side));
            if (ahead > 0.5 || ahead < -NAGA - 0.3 || yoko > HABA + e.getBbWidth() * 0.5 || d.y > 1.6 || d.y < -1.6) continue;
            Hit.of(ctx).share(0.5F).from(n.jiku[k].subtract(n.f.scale(NAGA))).dir(n.f).knockback(0.55).launch(0.74).hitstun(12).heavy().flare(0.6).apply(e);
        }
    }

    private static Vec3 naka(Tatami n, int k) {
        return n.jiku[k].subtract(n.f.scale(NAGA * 0.5));
    }

    /** 立っている畳: 飛び道具を受け止め、通り抜けようとする敵を押し戻す */
    private static void tate(JutsuContext ctx, Tatami n) {
        for (int k = 0; k < DAN; k++) {
            if (n.t < TATSU + k * AIDA + OKIRU) continue;
            Vec3 o = n.jiku[k];
            AABB area = new AABB(o, o.add(0, NAGA, 0)).inflate(HABA + 3.2, 0.2, HABA + 3.2);
            for (Entity e : ctx.level.getEntities(ctx.caster, area, x -> x instanceof Projectile || x instanceof JutsuProjectile || x instanceof LivingEntity)) {
                Vec3 c = e.getBoundingBox().getCenter(), v = e.getDeltaMovement(), d = c.subtract(o);
                double at = d.dot(n.f), go = v.dot(n.f), yoko = d.dot(n.side);
                if (Math.abs(yoko) > HABA + 0.1 || d.y < -0.2 || d.y > NAGA + 0.1) continue;
                if (e instanceof LivingEntity l) {
                    if (ctx.isEnemy(l) && Math.abs(at) < 0.35 + l.getBbWidth() * 0.5 && Math.abs(go) < 0.9) {
                        l.setDeltaMovement(l.getDeltaMovement().add(n.f.scale(at >= 0 ? 0.16 : -0.16)));
                        l.hurtMarked = l.hurtMarked || l instanceof net.minecraft.server.level.ServerPlayer;
                    }
                    continue;
                }
                // 敵の側から来た物だけを受ける。次の tick で突き抜けるなら、いま刺さる
                if (go >= -0.02 || at < -0.4 || at + go > 0.15 || !n.uketa.add(e.getId())) continue;
                boolean jutsu = e instanceof JutsuProjectile;
                if (e instanceof JutsuProjectile j ? j.owner() == ctx.caster || j.owner() != null && !ctx.isEnemy(j.owner()) || j.radius() > 0.9F : ((Projectile) e).getOwner() != null && !ctx.isEnemy(((Projectile) e).getOwner())) continue;
                double s = go == 0 ? 0 : Math.min(1, Math.max(0, at / -go));
                Vec3 p = c.add(v.scale(s));
                if (e instanceof JutsuProjectile j) j.detonate();
                else {
                    if (n.sasari++ < 24) ctx.fx("sasaru", p).entity(ctx.caster).targetEntity(e).dir(v.normalize()).params(k).range(64).send();
                    e.discard();
                }
                ctx.soundAt(p, jutsu ? "ninpo.tatamigaeshi.tatsu" : "ninpo.tatamigaeshi.sasaru", 1F, 1F);
            }
        }
    }

    @Override
    public FollowUp followUp() {
        return new FollowUp("jutsu.ninkai.ninpo.tatamigaeshi.follow", TATSU + DAN * AIDA + 2, NOKORU - 30, ctx -> taosu(ctx, ctx.data(Tatami.class, Tatami::new)));
    }

    /** もう一度叩く: 奥から順に、敵の側へ倒れる */
    private static void taosu(JutsuContext ctx, Tatami n) {
        if (n.f == null || n.osu >= 0) return;
        n.osu = n.t;
        NkAnim.play(ctx.caster, "jutsu_tatamigaeshi_osu");
        ctx.fx("taosu", ctx.caster.position()).entity(ctx.caster).range(72).send();
        ctx.later(OSU - 1, () -> ctx.soundAt(ctx.caster.position(), "ninpo.tatamigaeshi.tataku", 1.1F, 0.9F));
        for (int i = 0; i < DAN; i++) {
            int k = i, at = OSU + (DAN - 1 - i) * OSU_AIDA + TAORERU;
            ctx.later(at, () -> {
                Vec3 o = n.jiku[k], c = o.add(n.f.scale(NAGA * 0.5));
                ctx.soundAt(c, "ninpo.tatamigaeshi.taoreru", 1.2F, 0.96F + 0.05F * k);
                for (LivingEntity e : ctx.enemies(c.add(0, 0.8, 0), 3)) {
                    Vec3 d = e.position().subtract(o);
                    double ahead = d.dot(n.f);
                    if (ahead < -0.3 || ahead > NAGA + 0.3 || Math.abs(d.dot(n.side)) > HABA + e.getBbWidth() * 0.5 || d.y > 2.6 || d.y < -2) continue;
                    if (e.onGround() || d.y < 1.2) Hit.of(ctx).share(0.6F).from(o).dir(n.f).knockback(0.1).push(new Vec3(0, -0.4, 0)).stagger(30).heavy().guardBreak(1.6F).apply(e);
                    else Hit.of(ctx).share(0.6F).from(o).dir(n.f).knockback(0.2).push(new Vec3(0, -1.1, 0)).stagger(30).heavy().apply(e);
                }
            });
        }
        ctx.detached(OSU + 20, 1, 1, x -> n.owari = true);
    }
}
