package dev.kiso.ninkai.jutsu.pack.futon;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 風遁・風鞠: 足の甲で上げた風の鞠を蹴り込む。敵や壁で跳ねて高く戻ってくるので、受付の間に使うと蹴り直せる。
 * 二度目は回し蹴り、三度目は宙返りの蹴り落とし。三度目は着いた所の空気が一瞬へこみ、輪になって爆ぜる。
 */
public final class Kazamari extends Jutsu {
    /** 蹴る瞬間（動きの始まりから）: 初め・回し蹴り・宙返り */
    public static final int[] KERU = {9, 6, 9};
    /** へこんでから爆ぜるまで / 戻ってくるまでの長さ */
    public static final int HEKOMU = 3, MODORU = 27;
    private static final float[] HAYASA = {1.55F, 1.95F, 2.5F}, WARI = {0.30F, 0.40F, 0.72F}, FUTOSA = {0.42F, 0.54F, 0.70F};
    private static final String[] KOE = {"ari", "yaa", "ou"};
    /** 足の上 / 飛んでいる / 戻る / 蹴られるのを待つ / 転がって終わる / 爆ぜる */
    private static final int NOSERU = 0, TOBU = 1, KAERU = 2, MATSU = 3, OCHIRU = 4, HAJIKE = 5;

    public Kazamari(Properties p) {
        super(p);
    }

    private static final class Mari {
        JutsuProjectile p;
        int dan, phase, t;
        Vec3 from, aim, way;
        double reach;
        boolean want;
        @Nullable LivingEntity foe;
    }

    @Override
    public FollowUp followUp() {
        return new FollowUp("jutsu.ninkai.futon.kazamari.follow", KERU[0] + 2, 70, ctx -> ctx.data(Mari.class, Mari::new).want = true);
    }

    @Override
    public void execute(JutsuContext ctx) {
        Mari m = ctx.data(Mari.class, Mari::new);
        m.foe = ctx.target(22, 24);
        Vec3 at = ashi(ctx, 0);
        m.p = JutsuProjectile.make(ctx, "futon/kazamari/mari").from(at).direction(new Vec3(0, 1, 0)).speed(0.2F).radius(0.01F).scale(FUTOSA[0]).param(0).ghost().filter(e -> false).life(420).fade(12).pierce(99).onTick(p -> ugoku(ctx, m)).shoot();
        ctx.fxOn("noseru").pos(ctx.groundOr(ctx.caster.position(), 1, 3)).dir(ctx.forward()).send();
        ctx.sound("futon.kazamari.noseru", 1.1F, 1F);
    }

    /** 蹴る足の来る所 */
    private static Vec3 ashi(JutsuContext ctx, int dan) {
        Vec3 f = ctx.forward();
        return ctx.caster.position().add(f.scale(dan == 0 ? 0.75 : dan == 1 ? 1.25 : 0.85)).add(0, dan == 0 ? 0.62 : dan == 1 ? 1.15 : 1.75, 0);
    }

    private void ugoku(JutsuContext ctx, Mari m) {
        JutsuProjectile p = m.p;
        LivingEntity who = ctx.caster;
        Vec3 at = p.position();
        m.t++;
        if (!who.isAlive() && m.phase != TOBU && m.phase != HAJIKE) {
            p.finish();
            return;
        }
        switch (m.phase) {
            case NOSERU -> {
                // 甲に乗せて、ふわりと胸まで。落ちてきた所を蹴る
                double u = Mth.clamp(m.t / (double) KERU[0], 0, 1);
                Vec3 to = ashi(ctx, 0).add(0, -0.45 * (1 - u) + 1.05 * Math.sin(u * Math.PI), 0);
                p.setVelocity(to.subtract(at));
                if (m.t >= KERU[0]) keru(ctx, m, 0);
            }
            case TOBU -> tobu(ctx, m, at);
            case KAERU -> {
                int kick = KERU[Math.min(2, m.dan + 1)];
                double u = m.t / (double) MODORU;
                Vec3 home = ashi(ctx, m.dan + 1), q = m.from.lerp(home, u);
                double top = 5.2 + 0.18 * m.from.distanceTo(home);
                p.setVelocity(new Vec3(q.x, q.y + top * 4 * u * (1 - u), q.z).subtract(at));
                if (m.want && m.dan < 2 && MODORU - m.t <= kick) kamaeru(ctx, m, kick);
                else if (m.t >= MODORU) {
                    m.phase = OCHIRU;
                    m.t = 0;
                    ctx.closeFollowUp();
                }
            }
            case MATSU -> {
                // 蹴り足へ吸い寄せられるように落ちてくる
                int left = KERU[m.dan] - m.t;
                Vec3 to = ashi(ctx, m.dan);
                double u = 1 - Math.max(0, left) / (double) KERU[m.dan];
                p.setVelocity(at.lerp(to, left <= 0 ? 1 : 1.0 / (left + 1)).add(0, left > 1 ? 0.10 * (1 - u) : 0, 0).subtract(at));
                if (left <= 0) keru(ctx, m, m.dan);
            }
            case OCHIRU -> {
                // 誰も蹴らなければ、弾んで転がって、ほどける
                Vec3 v = p.velocity();
                double g = Targets.groundY(ctx.level, at.x, at.y + 0.3, at.z, 1, 8);
                Vec3 n = new Vec3(v.x * 0.94, v.y - 0.055, v.z * 0.94);
                if (!Double.isNaN(g) && at.y + n.y < g + p.fxScale()) {
                    n = new Vec3(n.x * 0.7, Math.abs(n.y) * 0.58, n.z * 0.7);
                    if (n.y > 0.10) ctx.soundAt(at, "futon.kazamari.hazumu", (float) Math.min(1, 0.4 + n.y), 1.1F);
                    Fx.on(p, "futon/kazamari/hazumu").params((float) n.y).send();
                }
                p.setVelocity(n);
                if (m.t > 40) p.finish();
            }
            default -> p.setVelocity(Vec3.ZERO);
        }
    }

    /** 戻ってきた鞠へ、体が先に動き出す */
    private void kamaeru(JutsuContext ctx, Mari m, int kick) {
        m.want = false;
        m.dan++;
        m.phase = MATSU;
        m.t = 0;
        LivingEntity w = ctx.caster;
        NkAnim.play(w, m.dan == 1 ? "kazamari_mawashi" : "kazamari_chuugaeri", 1F);
        ctx.fxOn("kamae").pos(ctx.groundOr(w.position(), 1, 3)).dir(ctx.forward()).params(m.dan).send();
        ctx.sound("futon.kazamari.furi", 1.1F, m.dan == 1 ? 1.1F : 0.92F);
        if (m.dan == 2) {
            // 宙返り。体ごと鞠の高さへ
            w.setDeltaMovement(w.getDeltaMovement().multiply(0.3, 0, 0.3).add(0, 0.66, 0));
            w.hurtMarked = true;
            for (int i = 1; i < 30; i++) ctx.later(i, () -> w.fallDistance = 0);
        }
    }

    private void keru(JutsuContext ctx, Mari m, int dan) {
        JutsuProjectile p = m.p;
        Vec3 at = ashi(ctx, dan);
        p.setPos(at);
        m.dan = dan;
        p.setParam(dan);
        p.setScale(FUTOSA[dan]);
        LivingEntity seen = ctx.target(24, 26);
        if (seen != null) m.foe = seen;
        else if (m.foe != null && (!m.foe.isAlive() || m.foe.distanceTo(ctx.caster) > 26)) m.foe = null;
        Vec3 to = m.foe != null ? Targets.center(m.foe) : dan == 2 ? orElse(ctx.aimGround(14), ctx.aim(14)) : ctx.aim(18);
        m.way = to.subtract(at).normalize();
        m.phase = TOBU;
        m.t = 0;
        m.from = at;
        m.reach = m.foe != null ? at.distanceTo(to) + 5 : 20;
        p.setVelocity(m.way.scale(HAYASA[dan]));
        ctx.fxOn("keri").pos(at).dir(m.way).params(dan).range(90).send();
        ctx.soundAt(at, "futon.kazamari.keri", 1.8F + 0.5F * dan, 1.08F - 0.12F * dan);
        ctx.sound("futon.kazamari." + KOE[dan], 1.3F, 1F);
        if (dan == 1) ctx.openFollowUp(3, 76);
    }

    private static Vec3 orElse(@Nullable Vec3 a, Vec3 b) {
        return a == null ? b : a;
    }

    private void tobu(JutsuContext ctx, Mari m, Vec3 at) {
        JutsuProjectile p = m.p;
        float speed = HAYASA[m.dan], r = p.fxScale();
        if (m.foe != null && m.foe.isAlive()) {
            Vec3 to = Targets.center(m.foe).subtract(at);
            if (to.dot(m.way) > 0) m.way = JutsuProjectile.turn(m.way, to, 14).normalize();
        }
        Vec3 step = m.way.scale(speed), end = at.add(step);
        BlockHitResult wall = ctx.level.clip(new ClipContext(at, end.add(m.way.scale(r)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        boolean blocked = wall.getType() != HitResult.Type.MISS;
        if (blocked) end = wall.getLocation().subtract(m.way.scale(r));
        LivingEntity got = null;
        double best = 9;
        for (LivingEntity e : ctx.enemies(at.lerp(end, 0.5), step.length() + 2)) {
            double k = Targets.sweep(e.getBoundingBox(), at, end, r + 0.25);
            if (k < 0 || k >= best) continue;
            best = k;
            got = e;
        }
        if (got != null) end = at.lerp(end, best);
        p.setVelocity(end.subtract(at));
        boolean far = m.from.distanceTo(end) > m.reach;
        if (got == null && !blocked && !far && m.t < 26) return;
        if (m.dan == 2) {
            hajikeru(ctx, m, end, blocked ? Vec3.atLowerCornerOf(wall.getDirection().getNormal()) : new Vec3(0, 1, 0));
            return;
        }
        if (got != null) {
            Hit.of(ctx).share(WARI[m.dan]).heavy().from(at).dir(m.way).knockback(m.dan == 0 ? 0.35 : 0.7).launch(m.dan == 0 ? 0.12 : 0.24).hitstop(m.dan == 0 ? 2 : 3).hitstun(8 + 4 * m.dan).stagger(10).plain().apply(got);
            m.foe = got;
        }
        if (got != null || blocked) {
            ctx.fx("ate", end).dir(m.way).params(m.dan).range(90).send();
            ctx.soundAt(end, "futon.kazamari.ate", 2F, 1.05F - 0.1F * m.dan);
            Fx.on(p, "futon/kazamari/hazumu").params(0.8F).send();
        }
        m.phase = KAERU;
        m.t = 0;
        m.from = end;
    }

    /** 三度目。まず周りの空気ごと、一点へへこむ */
    private void hajikeru(JutsuContext ctx, Mari m, Vec3 at, Vec3 n) {
        m.phase = HAJIKE;
        m.t = 0;
        ctx.closeFollowUp();
        Vec3 g = ctx.groundOr(at, 0.6, 2.4);
        ctx.fx("hajike", at).dir(m.way).target(g).range(110).send();
        ctx.soundAt(at, "futon.kazamari.hajike", 3.4F, 1F);
        for (LivingEntity e : ctx.enemies(at, 4.2)) {
            if (Boss.is(e)) continue;
            e.setDeltaMovement(at.subtract(Targets.center(e)).scale(0.22));
            e.hurtMarked = true;
        }
        ctx.later(HEKOMU, () -> {
            Terrain.by(ctx).strength(2.5F).debris(12, 0.6F).crater(g, 2.2, 0.9);
            for (LivingEntity e : ctx.enemies(at, 4.2)) {
                Vec3 out = e.position().subtract(at).multiply(1, 0, 1);
                Hit.of(ctx).share(WARI[2]).heavy().from(at).dir(out.lengthSqr() < 0.05 ? m.way.multiply(1, 0, 1).normalize() : out.normalize()).knockback(1.3).launch(0.42).hitstop(5).hitstun(18).stagger(18).plain().apply(e);
            }
            m.p.discard();
        });
    }
}
