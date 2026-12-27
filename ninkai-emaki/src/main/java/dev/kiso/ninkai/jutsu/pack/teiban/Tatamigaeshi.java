package dev.kiso.ninkai.jutsu.pack.teiban;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 忍法・畳返し: 床を叩くと、手前から順に畳が三段六枚、奥の辺を軸に「ばたん」と立つ。
 * 乗っていた者は跳ね上がり、立った畳は通り抜けられず、上に乗れて、飛び道具を刺して止める。もう一度叩くと、奥から順に敵の側へ倒れて下敷きにする。
 *
 * <p>壁に向かって叩くと、畳は壁から棚になって斜めに突き出し、六段の階段になる。もう一度叩くと、上から順に外れて落ちる。
 * 宙で叩けば、一段目が足の下に出る。
 */
public final class Tatamigaeshi extends Jutsu {
    /** 畳の幅と長さ（ブロック）、段の数 */
    public static final double HABA = 1.5, NAGA = 3.0;
    public static final int DAN = 3;
    /** 叩く / 一段目が立ち始める / 段ごとの間 / 立ちきるまで / 立っている長さ */
    public static final int TATAKU = 4, TATSU = 6, AIDA = 4, OKIRU = 4, NOKORU = 170;
    /** もう一度叩いてから: 倒れ始め / 段の間 / 倒れきるまで */
    public static final int OSU = 4, OSU_AIDA = 2, TAORERU = 5;

    /** 壁の階段: 段の数、段ごとの高さと横のずれ、板の厚み、落ち始めるまでの間 */
    public static final int KAI = 6, KAI_AIDA = 2;
    public static final double KAI_TAKASA = 1.0, KAI_YOKO = 1.35, ATUSA = 0.24;

    private static final class Tatami {
        Vec3 f, side;
        /** 壁の段（板の付け根の真ん中、上の面）。床の時は null */
        java.util.List<Vec3> kai;
        final java.util.List<java.util.List<Ashiba>> hako = new java.util.ArrayList<>();
        /** 段ごとの軸（奥の辺）の中央 */
        final Vec3[] jiku = new Vec3[DAN];
        final double[] soko = new double[DAN];
        final Set<Integer> uketa = new HashSet<>();
        int t, osu = -1, sasari;
        boolean owari;
    }

    /** 人ごとの、いま立っている畳。次を出したら前のは片づける（見えない壁を残さない） */
    private static final java.util.Map<LivingEntity, Tatami> IMA = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private static void katazuke(Tatami n) {
        n.owari = true;
        n.hako.forEach(l -> l.forEach(Entity::discard));
        n.hako.clear();
    }

    public Tatamigaeshi(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        Tatami n = ctx.data(Tatami.class, Tatami::new);
        Tatami mae0 = IMA.put(ctx.caster, n);
        if (mae0 != null && mae0 != n) katazuke(mae0);
        n.f = ctx.forward();
        n.side = new Vec3(-n.f.z, 0, n.f.x);
        if (kabe(ctx, n)) return;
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
            ctx.detached(TATSU + i * AIDA + OKIRU, 1, 1, x -> {
                if (n.osu < 0 && !n.owari) n.hako.add(Ashiba.kabe(ctx.level, n.jiku[k], n.side, HABA * 2, NAGA, ATUSA, NOKORU - TATSU - k * AIDA - OKIRU));
            });
        }
        ctx.detached(TATSU, 1, NOKORU - TATSU, x -> {
            n.t = TATSU + x;
            if (n.osu < 0 && !n.owari) tate(ctx, n);
        });
        ctx.openFollowUp(TATSU + DAN * AIDA + 2, NOKORU - 30);
    }

    /** 目の前が壁なら、壁から階段を出す。壁でなければ false */
    private static boolean kabe(JutsuContext ctx, Tatami n) {
        Vec3 eye = ctx.eye(), me = ctx.caster.position();
        BlockHitResult h = clip(ctx, eye, eye.add(ctx.look().scale(3.6)));
        if (h.getType() == HitResult.Type.MISS || h.getDirection().getAxis().isVertical()) return false;
        Vec3 w = Vec3.atLowerCornerOf(h.getDirection().getNormal()), yoko = new Vec3(w.z, 0, -w.x);
        // 見ている側へ昇る。まっすぐ向いていれば右へ
        if (yoko.dot(ctx.look()) < -0.12) yoko = yoko.scale(-1);
        // 段差や塀の低い所は床として扱う
        Vec3 ue = new Vec3(h.getLocation().x, me.y + 2.4, h.getLocation().z).add(w.scale(0.6));
        if (clip(ctx, ue, ue.add(w.scale(-1.2))).getType() == HitResult.Type.MISS) return false;
        boolean sora = !ctx.caster.onGround() && ctx.ground(me, 0.2, 1.3) == null;
        Vec3 moto = new Vec3(h.getLocation().x, 0, h.getLocation().z);
        moto = moto.add(yoko.scale(me.subtract(moto).dot(yoko) + (sora ? 0.1 : KAI_YOKO)));
        n.kai = new java.util.ArrayList<>();
        float[] v = new float[1 + KAI * 3];
        for (int i = 0; i < KAI; i++) {
            Vec3 p = moto.add(yoko.scale(KAI_YOKO * i)).add(0, me.y + (sora ? -0.15 : KAI_TAKASA) + KAI_TAKASA * i, 0);
            // 壁が続いていて、板の出る所が空いている間だけ
            BlockHitResult b = clip(ctx, p.add(w.scale(1.6)), p.add(w.scale(-0.6)));
            if (b.getType() == HitResult.Type.MISS || b.getDirection().getAxis().isVertical() || p.distanceToSqr(b.getLocation()) > 0.36) break;
            p = new Vec3(b.getLocation().x, p.y, b.getLocation().z);
            n.kai.add(p);
            v[1 + i * 3] = (float) (p.x - me.x);
            v[2 + i * 3] = (float) (p.y - me.y);
            v[3 + i * 3] = (float) (p.z - me.z);
        }
        if (n.kai.isEmpty()) {
            n.kai = null;
            return false;
        }
        v[0] = n.kai.size();
        n.f = w;
        n.side = yoko;
        NkAnim.play(ctx.caster, "jutsu_tatamigaeshi_kabe");
        ctx.fx("kaidan", me).entity(ctx.caster).dir(w).params(v).range(72).send();
        ctx.later(TATAKU, () -> ctx.soundAt(h.getLocation(), "ninpo.tatamigaeshi.tataku", 1.1F, 1.08F));
        for (int i = 0; i < n.kai.size(); i++) {
            Vec3 p = n.kai.get(i), c = p.add(w.scale(NAGA / 2));
            int k = i, at = TATSU + i * KAI_AIDA;
            ctx.later(at, () -> {
                // 板に弾かれる: 壁の前にいた敵は、外へ跳ね飛ぶ
                for (LivingEntity e : ctx.enemies(c.add(0, -0.4, 0), 1.7)) if (n.uketa.add(e.getId())) Hit.of(ctx).share(0.5F).from(p).dir(w).knockback(0.9).launch(0.6).hitstun(12).heavy().flare(0.6).apply(e);
            });
            ctx.later(at + OKIRU - 1, () -> ctx.soundAt(c, "ninpo.tatamigaeshi.tatsu", 1F, 0.94F + 0.045F * k));
            ctx.detached(at + OKIRU - 1, 1, 1, x -> {
                boolean wx = Math.abs(w.x) > 0.5;
                if (n.osu < 0 && !n.owari) n.hako.add(java.util.List.of(Ashiba.oku(ctx.level, c.add(0, -ATUSA, 0), wx ? NAGA : HABA, ATUSA, wx ? HABA : NAGA, NOKORU - at - OKIRU)));
            });
        }
        ctx.detached(TATSU, 1, NOKORU - TATSU, x -> n.t = TATSU + x);
        ctx.openFollowUp(TATSU + KAI * KAI_AIDA + 2, NOKORU - 30);
        return true;
    }

    private static BlockHitResult clip(JutsuContext ctx, Vec3 a, Vec3 b) {
        return ctx.level.clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ctx.caster));
    }

    /** 壁の段が上から順に外れて、下にいる者へ落ちる */
    private static void otosu(JutsuContext ctx, Tatami n) {
        int m = n.kai.size();
        float[] v = new float[m];
        for (int i = 0; i < m; i++) {
            Vec3 p = n.kai.get(i), c = p.add(n.f.scale(NAGA / 2)), g = ctx.groundOr(c.add(0, -0.3, 0), 0.2, 14);
            double h = Math.max(0, p.y - g.y);
            int hajime = OSU + (m - 1 - i) * KAI_AIDA, at = hajime + otiru(h);
            v[i] = (float) h;
            ctx.later(hajime, () -> ctx.soundAt(p, "ninpo.tatamigaeshi.tataku", 0.6F, 1.3F));
            ctx.later(at, () -> {
                ctx.soundAt(g, "ninpo.tatamigaeshi.taoreru", 1F, 1.05F);
                for (LivingEntity e : ctx.enemies(g.add(0, 0.8, 0), 2.2)) Hit.of(ctx).share(0.6F).from(c).dir(n.f).knockback(0.1).push(new Vec3(0, -0.4, 0)).stagger(30).heavy().guardBreak(1.6F).apply(e);
            });
        }
        ctx.fx("otosu", ctx.caster.position()).entity(ctx.caster).params(v).range(72).send();
    }

    /** 高さ h から落ちるのにかかる tick */
    public static int otiru(double h) {
        return Math.max(2, (int) Math.ceil(Math.sqrt(h / 0.05)));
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

    /** 立っている畳: 飛び道具を受け止める（人の通り抜けは {@link Ashiba} が止める） */
    private static void tate(JutsuContext ctx, Tatami n) {
        for (int k = 0; k < DAN; k++) {
            if (n.t < TATSU + k * AIDA + OKIRU) continue;
            Vec3 o = n.jiku[k];
            AABB area = new AABB(o, o.add(0, NAGA, 0)).inflate(HABA + 3.2, 0.2, HABA + 3.2);
            for (Entity e : ctx.level.getEntities(ctx.caster, area, x -> x instanceof Projectile || x instanceof JutsuProjectile)) {
                Vec3 c = e.getBoundingBox().getCenter(), v = e.getDeltaMovement(), d = c.subtract(o);
                double at = d.dot(n.f), go = v.dot(n.f), yoko = d.dot(n.side);
                if (Math.abs(yoko) > HABA + 0.1 || d.y < -0.2 || d.y > NAGA + 0.1) continue;
                // 敵の側から来た物だけを受ける。次の tick で突き抜けるなら、いま刺さる
                if (go >= -0.02 || at < -0.4 || at + go > 0.15 || !n.uketa.add(e.getId())) continue;
                boolean jutsu = e instanceof JutsuProjectile;
                if (e instanceof JutsuProjectile j ? j.owner() == ctx.caster || j.owner() != null && !ctx.isEnemy(j.owner()) || j.radius() > 0.9F : ((Projectile) e).getOwner() != null && !ctx.isEnemy(((Projectile) e).getOwner())) continue;
                double s = go == 0 ? 0 : Math.min(1, Math.max(0, at / -go));
                Vec3 p = c.add(v.scale(s));
                if (e instanceof JutsuProjectile j) j.detonate();
                else {
                    if (n.sasari++ < 24) ctx.fx("sasaru", p).entity(ctx.caster).target(e).dir(v.normalize()).params(k).range(64).send();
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
        ctx.detached(OSU, 1, 1, x -> katazuke(n));
        if (n.kai != null) {
            ctx.later(OSU - 1, () -> ctx.soundAt(ctx.caster.position(), "ninpo.tatamigaeshi.tataku", 1.1F, 0.9F));
            otosu(ctx, n);
            return;
        }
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
