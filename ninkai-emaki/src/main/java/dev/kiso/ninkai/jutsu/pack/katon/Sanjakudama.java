package dev.kiso.ninkai.jutsu.pack.katon;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.CastManager;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 大花火・三尺玉: 拍子木で夜を下ろし、敵の足元から大筒をせり上げて呑み込み、三尺玉にくくりつけて天へ打ち上げる。
 * 菊・牡丹・柳・蝶・正三尺玉の五輪が開くたび、敵は空で跳ね上げられ、最後は金の雨とともに落ちる。
 * 火遁でただ一つ、相手を空へ運んでから攻める術。地に残った者には火の雨が降り、運べない大物は打ち上げの火と雨だけを受ける。
 */
public final class Sanjakudama extends Jutsu {
    /** 拍子木の一打目と二打目 / 筒がせり上がる / 導火線に火 / 火が筒へ入る / 打ち上げ / 頂に着く（tick）。見た目もこの値を使う */
    public static final int KAN1 = 4, KAN2 = 10, SERI = 14, SERI_END = 27, HI = 31, IRU = 45, UCHI = 55, RISE = 23, TOP = UCHI + RISE;
    /** 花の数と、それぞれが開く時刻: 菊・牡丹・柳・蝶・三尺玉 */
    public static final int KIKU = 0, BOTAN = 1, YANAGI = 2, CHO = 3, SAN = 4;
    public static final int[] HANA = {82, 94, 106, 120, 146};
    /** 二発目からの玉が筒を出てから開くまで */
    public static final int NOBORI = 13, NOBORI_SAN = 21;
    /** 筒が崩れ始める / 全部終わる */
    public static final int CHIRU = 164, END = 214;
    /** 見得を切り始める */
    public static final int MIE = 168;
    /** 屋外で玉が昇る高さ、筒の外の半径・高さ、筒の中の玉の高さと半径（屋外での大きさ） */
    public static final double TALL = 46, TUTSU_R = 4.7, TUTSU_H = 15, TAMA_Y = 3.4, TAMA_R = 2.5;
    private static final double REACH = 32;

    public Sanjakudama(Properties p) {
        super(p);
    }

    /** 打ち上げから t tick の玉の中心。強く押し出されて伸び上がり、頂でふわりと止まる。わずかに螺旋を描く */
    public static Vec3 tama(Vec3 at, Vec3 fwd, double tall, double scale, double t) {
        double q = Mth.clamp(t / RISE, 0, 1), y0 = TAMA_Y * scale, y = y0 + (tall - y0) * (1 - Math.pow(1 - q, 2.3)), r = 0.9 * scale * Math.sin(Math.PI * Math.min(1, q * 1.15)), a = t * 0.42;
        if (t > RISE) y -= 0.006 * (t - RISE) * (t - RISE);
        return at.add(Math.cos(a) * r, y, Math.sin(a) * r);
    }

    /** 花の芯。i=花の番号 */
    public static Vec3 hana(int i, Vec3 at, Vec3 fwd, double tall) {
        double k = tall / TALL;
        Vec3 r = new Vec3(-fwd.z, 0, fwd.x);
        return switch (i) {
            case BOTAN -> at.add(r.scale(15 * k)).add(0, tall - 7 * k, 0).add(fwd.scale(2 * k));
            case YANAGI -> at.add(r.scale(-15 * k)).add(0, tall + 2 * k, 0).add(fwd.scale(5 * k));
            case CHO -> at.add(r.scale(3 * k)).add(0, tall - 5 * k, 0).add(fwd.scale(-1 * k));
            case SAN -> at.add(fwd.scale(9 * k)).add(0, tall + 9 * k, 0);
            default -> at.add(0, tall - 0.1, 0);
        };
    }

    private static final class Shot {
        final List<Karada> in = new ArrayList<>();
        Vec3 at, fwd;
        double tall, scale;
        boolean freed;
    }

    /** 玉にくくられた一人 */
    private static final class Karada {
        final LivingEntity e;
        final double a;
        Vec3 kick = Vec3.ZERO;
        boolean down;

        Karada(LivingEntity e, double a) {
            this.e = e;
            this.a = a;
        }
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity prey = ctx.target(REACH, 14);
        Vec3 want = prey != null ? ctx.groundOr(prey.position(), 1, 12) : ctx.aimGround(REACH), me = ctx.caster.position();
        Vec3 flat = want.subtract(me).multiply(1, 0, 1);
        Shot s = ctx.data(Shot.class, Shot::new);
        s.fwd = flat.lengthSqr() < 1 ? ctx.forward() : flat.normalize();
        // 筒が術者を巻き込まない所まで離す。近い相手は引き寄せて呑む
        double gap = Math.sqrt(flat.lengthSqr());
        Vec3 at = gap >= 11 ? want : ctx.groundOr(me.add(s.fwd.scale(11)).add(0, 1, 0), 3, 12);
        if (!Targets.clear(ctx.level, me.add(0, 1.6, 0), at.add(0, 1.6, 0), ctx.caster)) at = want;
        s.at = at;
        double room = Suzaku.headroom(ctx.level, at.add(0, 1, 0), 72) + 1;
        s.tall = Mth.clamp(room - 12, Math.max(4, room * 0.55), TALL);
        s.scale = Mth.clamp(room / 30, 0.22, 1);
        CutGuard.offer(ctx, END);
        Vec3 fuse = me.add(s.fwd.scale(1.15)).add(ctx.right().scale(0.35));
        ctx.fxOn("maku").pos(me).dir(s.fwd).target(at).scale((float) s.scale).params((float) s.tall).range(180).send();
        ctx.later(KAN1, () -> ctx.sound("katon.sanjakudama.ki", 1.6F, 1F));
        ctx.later(KAN1 + 1, () -> ctx.soundAt(ctx.eye().add(0, 6, 0), "katon.sanjakudama.maku", 2.5F, 1F));
        ctx.later(KAN2, () -> ctx.sound("katon.sanjakudama.ki", 1.8F, 1.06F));
        ctx.later(SERI - 1, () -> ctx.soundAt(s.at, "katon.sanjakudama.seri", 3F, 1F));
        ctx.later(HI - 5, () -> pose(ctx, "jutsu_sanjakudama_hi"));
        ctx.later(HI, () -> {
            ctx.fx("douka", ctx.groundOr(fuse.add(0, 1, 0), 1, 3)).dir(s.fwd).target(s.at.subtract(s.fwd.scale((TUTSU_R + 0.75) * s.scale))).scale((float) s.scale).range(120).send();
            ctx.sound("katon.sanjakudama.douka", 1.8F, 1F);
        });
        ctx.later(UCHI - 3, () -> pose(ctx, "jutsu_sanjakudama_uchi"));
        ctx.later(CHIRU, () -> ctx.soundAt(s.at.add(0, 5 * s.scale, 0), "katon.sanjakudama.chiru", 2.6F, 1F));
        // 金の雨を背に、見得。附け打ちの「バタ」「バッタリ」
        ctx.later(MIE, () -> pose(ctx, "jutsu_sanjakudama_mie"));
        ctx.later(MIE + 9, () -> ctx.sound("katon.sanjakudama.tsuke", 1.5F, 1F));
        ctx.later(MIE + 18, () -> ctx.sound("katon.sanjakudama.kimari", 1.8F, 1F));
        for (int i = BOTAN; i <= SAN; i++) {
            int n = i, up = i == SAN ? NOBORI_SAN : NOBORI;
            ctx.later(HANA[i] - up, () -> {
                ctx.fx("noboru", s.at.add(0, TUTSU_H * s.scale, 0)).dir(s.fwd).target(hana(n, s.at, s.fwd, s.tall)).scale((float) s.scale).params(up, n).range(200).send();
                ctx.soundAt(s.at.add(0, 8 * s.scale, 0), n == SAN ? "katon.sanjakudama.don" : "katon.sanjakudama.pon", n == SAN ? 4F : 2.4F, n == SAN ? 0.9F : 0.92F + 0.06F * n);
            });
        }
        JutsuZone.make(ctx, "katon/sanjakudama/tsutsu").cylinder((float) (TUTSU_R * s.scale), (float) (TUTSU_H * s.scale)).scale((float) s.scale).param((float) s.tall).life(END).fade(16).onTick(z -> {
            if (z.ending()) return;
            if (!ctx.caster.isAlive() || ctx.caster.isRemoved() || ctx.caster.level() != z.level()) {
                z.finish();
                return;
            }
            run(ctx, s, prey, z.age());
        }).place(at);
    }

    private static void pose(JutsuContext ctx, String clip) {
        if (ctx.caster.isAlive() && !CastManager.isBusy(ctx.caster) && !ctx.caster.swinging) ctx.anim(clip);
    }

    private static void run(JutsuContext ctx, Shot s, LivingEntity prey, int t) {
        if (t == SERI - 2) Terrain.by(ctx).clearPlants(s.at, 7 * s.scale);
        if (t >= SERI - 3 && t <= SERI + 6) swallow(ctx, s, prey, t);
        if (t == UCHI) launch(ctx, s);
        for (int i = 0; i < HANA.length; i++) if (t == HANA[i]) open(ctx, s, i);
        // 柳と三尺玉の火の雨
        boolean rain = t >= HANA[YANAGI] + 16 && t <= HANA[YANAGI] + 46 || t >= HANA[SAN] + 18 && t <= HANA[SAN] + 58;
        if (rain && t % 10 == 0) {
            for (LivingEntity e : ctx.enemies(s.at.add(0, 1, 0), 17 * Math.max(0.5, s.scale))) {
                if (held(s, e) == null) Hit.of(ctx).share(0.05F).from(e.position().add(0, 6, 0)).knockback(0).launch(0).fire(50).noCombo().every("sanjakudama_ame", 9).apply(e);
            }
        }
        for (Karada k : s.in) carry(ctx, s, k, t);
    }

    private static Karada held(Shot s, LivingEntity e) {
        for (Karada k : s.in) if (k.e == e) return k;
        return null;
    }

    /** 筒の口に入った敵を捕らえる。大物は運べない */
    private static void swallow(JutsuContext ctx, Shot s, LivingEntity prey, int t) {
        List<LivingEntity> near = new ArrayList<>(ctx.enemies(s.at.add(0, 1, 0), (TUTSU_R + 1.6) * s.scale + 0.4));
        if (prey != null && prey.isAlive() && prey.distanceToSqr(s.at) < 14 * 14 && !near.contains(prey)) near.add(prey);
        for (LivingEntity e : near) {
            if (s.in.size() >= 8 || held(s, e) != null || Boss.is(e) || e.getBbWidth() > 2.4F || e.isPassenger()) continue;
            s.in.add(new Karada(e, s.in.size() * 2.4 + 0.6));
        }
    }

    private static void launch(JutsuContext ctx, Shot s) {
        ctx.fx("uchiage", s.at).dir(s.fwd).scale((float) s.scale).params((float) s.tall).range(200).send();
        ctx.soundAt(s.at.add(0, 6 * s.scale, 0), "katon.sanjakudama.don", 5F, 1F);
        ctx.soundAt(s.at.add(0, 16 * s.scale, 0), "katon.sanjakudama.fue", 4F, 1F);
        for (LivingEntity e : ctx.enemies(s.at.add(0, 1, 0), 9 * s.scale)) {
            boolean in = held(s, e) != null;
            Hit h = Hit.of(ctx).share(in ? 0.15F : 0.40F).from(s.at).fire(80).unblockable();
            if (in) h.knockback(0).launch(0).silent().apply(e);
            else h.knockback(1.3).launch(0.55).heavy().apply(e);
        }
        Terrain.by(ctx).lining(Terrain.SCORCHED).debris(14, 0.7F).crater(s.at, 3.6 * s.scale, 1.4 * s.scale);
        ctx.later(3, () -> Terrain.by(ctx).surface(s.at, 8 * s.scale, Terrain.SCORCHED));
    }

    private static final float[] SHARE = {0.16F, 0.15F, 0.13F, 0.16F, 0.52F};

    private static void open(JutsuContext ctx, Shot s, int i) {
        Vec3 o = hana(i, s.at, s.fwd, s.tall);
        ctx.fx("hana", o).dir(s.fwd).target(s.at).scale((float) (s.tall / TALL)).params(i).range(260).send();
        for (Karada k : s.in) {
            if (!k.e.isAlive() || k.down) continue;
            Vec3 d = k.e.position().subtract(o), out = d.lengthSqr() < 0.01 ? new Vec3(0, 1, 0) : d.normalize();
            Hit h = Hit.of(ctx).share(SHARE[i]).from(o).knockback(0).launch(0).fire(60).unblockable();
            if (i == SAN) h.heavy().hitstop(5);
            h.apply(k.e);
            // 花が開くたび、押されて跳ね上がる。次の花まで宙に留まる
            k.kick = out.multiply(1, 0.4, 1).scale(3.2 * s.scale).add(0, 2.4 * s.scale, 0);
        }
    }

    /** 敵を筒の中で押さえ、玉と一緒に運び、花に跳ねさせ、最後に火の雨とともに落とす */
    private static void carry(JutsuContext ctx, Shot s, Karada k, int t) {
        LivingEntity e = k.e;
        if (k.down || !e.isAlive() || e.isRemoved() || e.level() != ctx.level) return;
        e.resetFallDistance();
        if (t > HANA[SAN] + 4) {
            Vec3 v = e.getDeltaMovement();
            if (e.onGround() || e.isInWater() || t >= END - 2) {
                k.down = true;
                if (t < END - 2) {
                    ctx.fx("ochiru", e.position()).dir(s.fwd).send();
                    ctx.soundAt(e.position(), "katon.sanjakudama.ochiru", 1.4F, 1F);
                    Hit.of(ctx).share(0.10F).from(e.position().add(0, 2, 0)).knockback(0.1).launch(0.28).stagger(24).unblockable().apply(e);
                }
                return;
            }
            move(e, new Vec3(v.x * 0.9, Math.max(v.y - 0.02, -1.0), v.z * 0.9));
            return;
        }
        if (t % 8 == 0) NkEffects.apply(e, NkEffects.STAGGER, 14, 0, ctx.caster);
        double r = (TAMA_R + 0.45) * s.scale + e.getBbWidth() * 0.3, spin = k.a + (t > UCHI ? (t - UCHI) * 0.05 : 0);
        Vec3 want;
        if (t < UCHI - 1) want = s.at.add(Math.cos(spin) * r, Math.min(1.9 * s.scale, Math.max(0, (t - SERI) * 0.2)), Math.sin(spin) * r);
        else {
            // 相手の姿は画面では3tickほど遅れて届くので、その分だけ先を行かせる
            double u = t - UCHI + 3;
            Vec3 c = u < RISE + 5 ? tama(s.at, s.fwd, s.tall, s.scale, u) : tama(s.at, s.fwd, s.tall, s.scale, RISE).add(0, -1.2 * Math.sin((t - TOP) * 0.12), 0);
            want = c.add(Math.cos(spin) * r, -0.9 * s.scale, Math.sin(spin) * r).add(k.kick);
            k.kick = k.kick.scale(0.90);
        }
        Vec3 d = want.subtract(e.position());
        if (d.length() > 5.5) d = d.normalize().scale(5.5);
        move(e, t < UCHI ? d.scale(0.45) : d.scale(0.8).add(0, 0.06, 0));
    }

    private static void move(LivingEntity e, Vec3 v) {
        e.setDeltaMovement(v);
        e.hurtMarked = true;
    }
}
