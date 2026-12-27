package dev.kiso.ninkai.jutsu.pack.teiban;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 忍法・鼠算「千人分身」: 拍子木の一打ごとに、体が横へずれて倍になる（1→2→4→8→16→32）。屋根や木の上にも立つ。
 * 号令で全員が駆け、一人ずつ打っては算盤の玉に変わって、頭上の大算盤へ収まる。玉がそろった所へ本物が降り、ご破算。
 * 立っている間の左クリックで、狙った分身と本物が入れ替わる。
 */
public final class Nezumizan extends Jutsu {
    /** 分身の数。算盤の玉と同じ */
    public static final int KAZU = 31;
    /** 倍になる拍 / 号令 / 最初の一打 / 本物が算盤の上に現れる / 締め / 終わり */
    public static final int[] BAI = {6, 13, 19, 24, 28};
    public static final int KAKARE = 38, UCHI = 46, NOBORU = 71, SHIME = 80, OWARI = 116;

    /** 一人ぶんの当たりの時刻 */
    public static float utsu(int i) {
        return UCHI + (i - 1) * 0.8F;
    }

    /** 分身 i が、誰から割れて出るか（0=本物）と、何拍目か */
    public static int oya(int i) {
        return i - Integer.highestOneBit(i);
    }

    public static int haku(int i) {
        return 31 - Integer.numberOfLeadingZeros(i);
    }

    /** 横のずれ x z を1つの数に畳む（FX に送れる数は64個まで）。±16 ブロック、1/64 刻み */
    private static float tatamu(double x, double z) {
        return Mth.clamp((int) Math.round((x + 16) * 64), 0, 2047) * 2048 + Mth.clamp((int) Math.round((z + 16) * 64), 0, 2047);
    }

    /** {@link #tatamu} をひらく */
    public static Vec3 hiraku(float v, float y) {
        int n = Math.round(v);
        return new Vec3(n / 2048 / 64.0 - 16, y, n % 2048 / 64.0 - 16);
    }

    private static final class Nami {
        Vec3 moto, mato;
        final Vec3[] basho = new Vec3[KAZU + 1];
        final boolean[] utta = new boolean[KAZU + 1];
        List<LivingEntity> teki = new ArrayList<>();
        int t;
        boolean kakare;
    }

    public Nezumizan(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity me = ctx.caster;
        CutGuard.offer(ctx, SHIME + 8);
        Nami n = ctx.data(Nami.class, Nami::new);
        n.moto = me.position();
        LivingEntity foe = ctx.target(26);
        n.mato = foe != null ? foe.position() : ctx.aimGround(16);
        Vec3 fwd = flat(n.mato.subtract(n.moto), ctx.forward());
        narabu(ctx, n, fwd);
        float[] v = new float[KAZU * 2];
        for (int i = 1; i <= KAZU; i++) {
            Vec3 d = n.basho[i].subtract(n.moto);
            v[i * 2 - 2] = tatamu(d.x, d.z);
            v[i * 2 - 1] = (float) d.y;
        }
        ctx.fxOn("fueru").pos(n.moto).dir(fwd).target(n.mato).params(v).range(96).send();
        for (int k = 0; k < BAI.length; k++) {
            int kk = k;
            ctx.later(BAI[k], () -> {
                ctx.soundAt(me.position().add(0, 1, 0), "ninpo.nezumizan.hyoushigi", 1.3F, 0.86F + 0.09F * kk);
                ctx.soundAt(me.position().add(0, 3, 0), "ninpo.nezumizan.tama", 0.9F, 0.9F + 0.1F * kk);
                // 割れて出る勢いで、まとわりつく敵を押し離す
                if (kk < 3) for (LivingEntity e : ctx.enemies(me.position(), 2.2 + kk)) Hit.of(ctx).damage(0).from(me.position()).knockback(0.7).launch(0.12).silent().apply(e);
            });
        }
        ctx.every(OWARI, t -> tick(ctx, n, t));
        ctx.openFollowUp(BAI[1], KAKARE + 6 - BAI[1]);
    }

    private void tick(JutsuContext ctx, Nami n, int t) {
        n.t = t;
        LivingEntity me = ctx.caster;
        if (t < KAKARE && t > 4) { // 目指す相手を追いつづける
            LivingEntity foe = ctx.target(28);
            if (foe != null) n.mato = foe.position();
        }
        if (t == KAKARE) kakare(ctx, n);
        if (t >= UCHI) for (int i = 1; i <= KAZU; i++) if (!n.utta[i] && t >= utsu(i)) utsu(ctx, n, i);
        if (t == NOBORU) noboru(ctx, n);
        if (t > NOBORU && t < SHIME) me.fallDistance = 0;
        if (t == SHIME) shime(ctx, n);
    }

    // ------------------------------------------------------------ 並ぶ

    /** 倍になるたび、輪が広がる。高い所を好んで立つ */
    private static void narabu(JutsuContext ctx, Nami n, Vec3 fwd) {
        Vec3 side = new Vec3(-fwd.z, 0, fwd.x);
        double[] wa = {1.7, 2.8, 4.2, 6.0, 8.6};
        for (int i = 1; i <= KAZU; i++) {
            int k = haku(i), order = i - (1 << k), count = 1 << k;
            Vec3 best = null;
            double score = -1.0E9;
            for (int trial = 0; trial < (k < 2 ? 4 : 9); trial++) {
                double a = k == 0 ? (trial % 2 == 0 ? 90 : -90) + trial * 9 : 360.0 * (order + 0.5) / count + (k * 41) + (ctx.random.nextDouble() - 0.5) * (120.0 / count + 30), r = wa[k] * (0.85 + 0.35 * ctx.random.nextDouble());
                double c = Math.cos(a * Mth.DEG_TO_RAD), s = Math.sin(a * Mth.DEG_TO_RAD);
                if (c > 0.4) r *= 0.62; // 正面は空けて、敵の見える道を残す
                Vec3 p = n.moto.add(fwd.scale(c * r)).add(side.scale(s * r)), g = ctx.ground(p.add(0, 0.2, 0), k >= 2 ? 9 : 1.4, 5);
                if (g == null || !aku(ctx, g)) continue;
                double near = 9;
                for (int j = 0; j < i; j++) near = Math.min(near, (j == 0 ? n.moto : n.basho[j]).distanceTo(g));
                double sc = Math.min(near, 1.8) * 2 + Math.max(0, g.y - n.moto.y) * 0.8 - Math.max(0, n.moto.y - g.y) * 0.3 + ctx.random.nextDouble() * 0.5;
                if (sc > score) {
                    score = sc;
                    best = g;
                }
            }
            n.basho[i] = best != null ? best : i == 1 ? n.moto : n.basho[oya(i) == 0 ? 1 : oya(i)];
        }
    }

    private static boolean aku(JutsuContext ctx, Vec3 g) {
        return ctx.level.noBlockCollision(ctx.caster, new AABB(g.x - 0.28, g.y + 0.05, g.z - 0.28, g.x + 0.28, g.y + 1.8, g.z + 0.28));
    }

    // ------------------------------------------------------------ 入れ替わる

    @Override
    public FollowUp followUp() {
        return new FollowUp("jutsu.ninkai.ninpo.nezumizan.follow", BAI[1], KAKARE + 6 - BAI[1], ctx -> irekae(ctx, ctx.data(Nami.class, Nami::new)));
    }

    /** 視線に一番近い分身と、本物が入れ替わる */
    private static void irekae(JutsuContext ctx, Nami n) {
        LivingEntity me = ctx.caster;
        if (n.moto == null || n.kakare) return;
        Vec3 eye = ctx.eye(), look = ctx.look();
        int pick = -1;
        double best = -2;
        for (int i = 1; i <= KAZU; i++) {
            if (n.t < BAI[haku(i)] + 3 || n.basho[i].distanceToSqr(me.position()) < 1) continue;
            double dot = n.basho[i].add(0, 1, 0).subtract(eye).normalize().dot(look);
            if (dot > best) {
                best = dot;
                pick = i;
            }
        }
        if (pick < 0) return;
        Vec3 was = me.position(), to = n.basho[pick];
        n.basho[pick] = was;
        ctx.fxOn("irekae").pos(was).target(to).params(pick).send();
        utsuru(me, to, me.getYRot(), me.getXRot());
        CutGuard.moved(ctx);
        ctx.soundAt(to, "ninpo.nezumizan.irekae", 1F, 1F);
        if (n.t < KAKARE) ctx.openFollowUp(3, Math.max(4, KAKARE + 4 - n.t));
    }

    private static void utsuru(LivingEntity me, Vec3 to, float yaw, float pitch) {
        me.stopRiding();
        me.setDeltaMovement(Vec3.ZERO);
        me.fallDistance = 0;
        if (me instanceof ServerPlayer p) p.connection.teleport(to.x, to.y, to.z, yaw, pitch);
        else {
            me.moveTo(to.x, to.y, to.z, yaw, pitch);
            me.setYHeadRot(yaw);
            me.setYBodyRot(yaw);
        }
        me.hurtMarked = true;
    }

    // ------------------------------------------------------------ 駆ける・打つ

    private static void kakare(JutsuContext ctx, Nami n) {
        n.kakare = true;
        ctx.closeFollowUp();
        n.teki = new ArrayList<>(ctx.enemies(n.mato, 7));
        if (n.teki.size() > 8) n.teki = n.teki.subList(0, 8);
        float[] ids = new float[KAZU];
        for (int i = 1; i <= KAZU; i++) ids[i - 1] = n.teki.isEmpty() ? -1 : aite(n, i).getId();
        ctx.fxOn("kakare").pos(ctx.caster.position()).target(n.mato).params(ids).range(96).send();
        ctx.sound("ninpo.nezumizan.kakare", 1.4F, 1F);
    }

    /** 分身 i の相手。中心の一体へ半分、あとは順に割り振る */
    private static LivingEntity aite(Nami n, int i) {
        return i % 2 == 1 ? n.teki.get(0) : n.teki.get(i / 2 % n.teki.size());
    }

    private static void utsu(JutsuContext ctx, Nami n, int i) {
        n.utta[i] = true;
        LivingEntity e = n.teki.isEmpty() ? null : aite(n, i);
        if (e != null && (!e.isAlive() || e.level() != ctx.level)) e = ikiteru(n);
        Vec3 at = e == null ? n.mato.add(0, 1, 0) : Targets.center(e);
        ctx.soundAt(at, "ninpo.nezumizan.tama", 0.8F, 0.8F + 0.025F * i);
        if (e == null) return;
        n.mato = e == n.teki.get(0) ? e.position() : n.mato;
        double a = i * 137.5 * Mth.DEG_TO_RAD;
        Hit.of(ctx).share(1.15F / KAZU * (i % 2 == 1 ? 1 : 1.25F)).from(at.add(Math.cos(a) * 1.4, 0, Math.sin(a) * 1.4)).knockback(0.05).launch(i % 6 == 0 ? 0.16 : 0.03).hitstun(9).hitstop(0).style(Hit.Style.LIGHT).flare(0.45).apply(e);
    }

    @Nullable
    private static LivingEntity ikiteru(Nami n) {
        for (LivingEntity e : n.teki) if (e.isAlive()) return e;
        return null;
    }

    // ------------------------------------------------------------ ご破算

    private static void noboru(JutsuContext ctx, Nami n) {
        LivingEntity me = ctx.caster, e = ikiteru(n);
        if (e != null) n.mato = e.position();
        Vec3 g = ctx.groundOr(n.mato, 1.5, 6), back = flat(me.position().subtract(g), ctx.forward().scale(-1));
        // 天井の低い所では、届く高さから
        double up = 0;
        Vec3 p = g.add(back.scale(0.8));
        for (double h = 6.6; h >= 1; h -= 0.5) {
            Vec3 q = p.add(0, h, 0);
            if (ctx.level.noBlockCollision(me, me.getDimensions(me.getPose()).makeBoundingBox(q)) && Targets.clear(ctx.level, g.add(0, 1, 0), q.add(0, 1, 0), me)) {
                up = h;
                break;
            }
        }
        if (up == 0) p = me.position();
        float yaw = (float) (Mth.atan2(back.x, -back.z) * Mth.RAD_TO_DEG);
        ctx.fxOn("noboru").pos(me.position()).target(g).params((float) up).send();
        // 見下ろすのは絵の側の目線に任せる。首そのものを下げると、終わった後も足もとを見たままになる
        utsuru(me, p.add(0, up, 0), yaw, 8);
        CutGuard.moved(ctx);
        me.setDeltaMovement(0, 0.10, 0);
        NkAnim.play(me, "jutsu_nezumizan_shime");
        if (up > 0) ctx.later(3, () -> {
            me.setDeltaMovement(0, -up0(me, g) / 5.2, 0);
            me.hurtMarked = true;
        });
    }

    private static double up0(LivingEntity me, Vec3 g) {
        return Math.max(0, me.getY() - g.y);
    }

    private static void shime(JutsuContext ctx, Nami n) {
        LivingEntity me = ctx.caster;
        Vec3 g = ctx.groundOr(n.mato, 1.5, 6);
        me.fallDistance = 0;
        if (me.getY() - g.y > 1.2 && me.position().subtract(g).horizontalDistance() < 2.5) utsuru(me, new Vec3(me.getX(), g.y + 0.02, me.getZ()), me.getYRot(), 20);
        me.setDeltaMovement(Vec3.ZERO);
        ctx.fx("gohasan", g).entity(me).params(n.teki.size()).range(96).send();
        ctx.soundAt(g.add(0, 1, 0), "ninpo.nezumizan.gohasan", 1.8F, 1F);
        for (LivingEntity e : ctx.enemies(g.add(0, 0.8, 0), 5.2)) {
            boolean naka = e == ikiteru(n) || e.distanceToSqr(g) < 4;
            Hit.of(ctx).share(naka ? 0.55F : 0.32F).from(g).knockback(naka ? 0.7 : 1.5).launch(naka ? 0.35 : 0.6).stagger(naka ? 30 : 14).heavy().apply(e);
        }
        Terrain.by(ctx).debris(18, 0.5F).crater(g, 2.2, 1);
    }

    private static Vec3 flat(Vec3 d, Vec3 or) {
        Vec3 f = d.multiply(1, 0, 1);
        return f.lengthSqr() < 1.0E-4 ? or : f.normalize();
    }
}
