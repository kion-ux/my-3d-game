package dev.kiso.ninkai.jutsu.pack.teiban;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 封癒術・起爆札・千枚綴り。一枚が次の一枚を呼び、綴じ紐でつながった札の帯が空を走って敵を螺旋に巻く。鳴らすと下から上へ爆ぜる。
 *
 * <p>拍: 投げる 4、巻きつき始め 16、巻き終わり 42、札が立つ 44〜50、鳴らす 56、爆ぜる 58〜76、最後の一枚 86。
 */
public final class Senmaitsudzuri extends Jutsu {
    /** 絵に描く札の枚数と、一枚の長さ（ブロック） */
    public static final int MAISU = 50;
    public static final double NAGASA = 1.18, HANKEI = 1.9, TAKASA = 5.6;
    public static final int NAGERU = 4, MAKU = 16, MAKIOE = 42, TATU = 44, NARASU = 56, HAZERU = 58, UE = 76, PON = 88;

    private static final class Obi {
        Vec3 sin;
        final List<LivingEntity> toraeta = new ArrayList<>();
    }

    public Senmaitsudzuri(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity me = ctx.caster, foe = ctx.target(24);
        CutGuard.offer(ctx, UE + 10);
        Obi o = ctx.data(Obi.class, Obi::new);
        o.sin = ctx.groundOr(foe != null ? foe.position() : ctx.aimGround(16), 2, 8);
        var fx = ctx.fxOn("nageru").pos(me.position()).target(o.sin).params(foe == null ? -1 : foe.getId()).range(96);
        fx.send();
        ctx.sound("fuuin.senmaitsudzuri.nageru", 1, 1);
        ctx.later(NAGERU + 1, () -> ctx.sound("fuuin.senmaitsudzuri.hashiru", 1.4F, 1));
        ctx.later(MAKU, () -> maku(ctx, o, foe));
        ctx.later(TATU + 1, () -> ctx.soundAt(o.sin.add(0, 2.5, 0), "fuuin.senmaitsudzuri.tatu", 1.3F, 1));
        ctx.later(NARASU, () -> ctx.sound("fuuin.senmaitsudzuri.narasu", 1.5F, 1));
        ctx.later(HAZERU, () -> {
            ctx.fxOn("hazeru").pos(me.position()).target(o.sin).range(96).send();
            ctx.soundAt(o.sin.add(0, 2, 0), "fuuin.senmaitsudzuri.hazeru", 2.2F, 1);
        });
        for (int i = 0; i < 5; i++) {
            int n = i;
            ctx.later(HAZERU + i * 4, () -> dan(ctx, o, n));
        }
        ctx.later(UE, () -> itadaki(ctx, o));
        ctx.later(PON, () -> pon(ctx, o));
    }

    /** 巻きつく。追ってきた敵の足もとを芯に決め、内にいる敵を縛る */
    private static void maku(JutsuContext ctx, Obi o, LivingEntity foe) {
        if (foe != null && foe.isAlive() && foe.position().distanceToSqr(o.sin) < 100) o.sin = ctx.groundOr(foe.position(), 1, 8);
        ctx.fxOn("maku").pos(ctx.caster.position()).target(o.sin).range(96).send();
        ctx.soundAt(o.sin.add(0, 1.5, 0), "fuuin.senmaitsudzuri.maku", 1.5F, 1);
        for (LivingEntity e : ctx.enemies(o.sin.add(0, 1, 0), HANKEI + 0.7)) {
            if (o.toraeta.size() >= 6) break;
            o.toraeta.add(e);
            Hit.of(ctx).damage(0).from(o.sin).knockback(0).pull(o.sin, 0.35).silent().effect(NkEffects.BOUND, HAZERU - MAKU).apply(e);
        }
    }

    /** 一段ずつ爆ぜて、敵を持ち上げていく */
    private static void dan(JutsuContext ctx, Obi o, int n) {
        for (LivingEntity e : ctx.enemies(o.sin.add(0, 1.2 + n * 0.6, 0), HANKEI + 1.3)) {
            boolean naka = e.position().subtract(o.sin).horizontalDistance() < HANKEI + 0.4;
            var h = Hit.of(ctx).share(naka ? 0.11F : 0.06F).from(o.sin).knockback(naka ? 0 : 0.5).hitstop(0).noCombo();
            if (naka) h.launch(0.34).pull(o.sin, 0.12);
            h.apply(e);
        }
    }

    private static void itadaki(JutsuContext ctx, Obi o) {
        for (LivingEntity e : ctx.enemies(o.sin.add(0, 2.6, 0), 4.6)) {
            boolean naka = e.position().subtract(o.sin).horizontalDistance() < HANKEI + 0.8;
            Hit.of(ctx).share(naka ? 0.6F : 0.3F).from(o.sin).knockback(naka ? 0.6 : 1.2).launch(naka ? 0.62 : 0.4).fire(60).stagger(naka ? 30 : 12).heavy().apply(e);
        }
        Terrain.by(ctx).debris(14, 0.4F).crater(o.sin, 2.0, 1);
        ctx.later(8, () -> Terrain.by(ctx).ignite(o.sin, 3.4, 0.07F)); // 先に火をつけると、破片が火の色（白）になる
    }

    /** 遅れて一枚。落ちてくる敵の頭の上で */
    private static void pon(JutsuContext ctx, Obi o) {
        LivingEntity e = null;
        for (LivingEntity x : o.toraeta) if (x.isAlive() && !x.isRemoved()) {
            e = x;
            break;
        }
        Vec3 at = e != null ? e.position().add(0, e.getBbHeight() + 0.5, 0) : o.sin.add(0, 1.2, 0);
        var fx = ctx.fxOn("pon").pos(ctx.caster.position()).target(at);
        fx.range(96).send();
        ctx.soundAt(at, "fuuin.senmaitsudzuri.pon", 1.4F, 1);
        if (e != null) Hit.of(ctx).share(0.05F).from(at).knockback(0).hitstop(0).stagger(14).apply(e);
    }
}
