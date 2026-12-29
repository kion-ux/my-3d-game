package dev.kiso.ninkai.jutsu.pack.taijutsu;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.HitStop;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.CameraCue;
import dev.kiso.ninkai.mobility.Mobility;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * 体術・天墜: 地を割って真上へ跳び、頂で夜空の端に踵を引っかけ、空ごと蹴り落とす。落ちながら狙いを動かせる。
 * 着いた所は円くへこみ、地の板がめくれ上がる。一拍おくれて空が降ってきて、まわりの敵を下敷きにする。
 */
public final class Tentsui extends Jutsu {
    /** 跳ぶ / 空に踵が届く / 落ちはじめる。体（tai_tentsui）と同じ数 */
    public static final int TOBU = 5, TODOKU = 20, OTIRU = 24;
    /** 着いてから、空の縁が地に着くまで / 空が消えはじめる / 消えきる */
    public static final int KABUSARU = 9, KIERU = 30, OWARI = 46;
    /** 空の広さ（半径）と、踵から上の余り */
    public static final float HIROSA = 8.5F, UE = 2.1F;
    private static final double HAYASA = 2.1, MAGARU = 0.16;

    public Tentsui(Properties p) {
        super(p);
    }

    private static final class Ten {
        int clock, otiru = -1;
        Vec3 dir, moto;
        boolean owari;
    }

    @Override
    public void execute(JutsuContext ctx) {
        Ten t = ctx.data(Ten.class, Ten::new);
        LivingEntity me = ctx.caster;
        t.moto = me.position();
        Mobility.root(me, TOBU);
        Mobility.noFall(me, 200);
        ctx.fxOn("kagamu").range(80).send();
        ctx.sound("taijutsu.tentsui.kagamu", 1, 1);
        ctx.every(110, i -> tick(ctx, t));
    }

    private void tick(JutsuContext ctx, Ten t) {
        LivingEntity me = ctx.caster;
        if (t.owari) return;
        if (!me.isAlive()) {
            t.owari = true;
            NkAnim.stop(me, "tai_tentsui_fall");
            return;
        }
        int k = ++t.clock;
        me.fallDistance = 0;
        if (k == TOBU) {
            Mobility.launch(me, new Vec3(0, 1.80, 0), 160);
            Vec3 g = ctx.ground(t.moto.add(0, 0.6, 0), 0.6, 2.5);
            if (g != null) Terrain.by(ctx).noRim().debris(8, 0.5F).crater(g, 1.5, 0.9);
            for (LivingEntity e : ctx.enemies(t.moto, 2.6)) Hit.of(ctx).share(0.2F).from(t.moto).knockback(0.7).launch(0.25).heavy().apply(e);
            ctx.fx("tobu", t.moto).entity(me).range(112).send();
            ctx.sound("taijutsu.tentsui.tobu", 1.3F, 1);
        }
        if (k <= TOBU + 2) return;
        if (t.otiru < 0) {
            // 天井に当たったら、そこから落ちる
            boolean ate = me.verticalCollision && !me.onGround();
            if (k < TODOKU && !ate && !me.onGround()) return;
            t.otiru = k + OTIRU - TODOKU;
            t.dir = new Vec3(0, -1, 0);
            Mobility.rush(me, new Vec3(0, 0.02, 0), OTIRU - TODOKU + 1, 0);
            ctx.fx("hikkakeru", me.position()).entity(me).range(144).send();
            ctx.sound("taijutsu.tentsui.hikkakeru", 1.6F, 1);
            return;
        }
        if (k < t.otiru) return;
        Vec3 p = me.position(), saki = nerai(ctx, p);
        Vec3 want = saki.subtract(p);
        want = want.y > -1.5 ? new Vec3(want.x, -1.5, want.z).normalize() : want.normalize();
        if (k == t.otiru) {
            t.dir = want;
            ctx.anim("tai_tentsui_fall");
            ctx.sound("taijutsu.tentsui.otiru", 1.6F, 1);
        }
        Vec3 step = want.subtract(t.dir);
        double l = step.length();
        t.dir = (l <= MAGARU ? want : t.dir.add(step.scale(MAGARU / l))).normalize();
        Karada.face(me, Karada.flat(t.dir, ctx.forward()));
        boolean tuita = k > t.otiru + 1 && (me.onGround() || me.isInWater() || ctx.ground(p.add(0, 0.3, 0), 0.1, 0.9) != null);
        if (tuita || k > t.otiru + 60) {
            t.owari = true;
            tuku(ctx, ctx.groundOr(p.add(0, 0.5, 0), 0.5, 3));
            return;
        }
        Mobility.rush(me, t.dir.scale(HAYASA), 3, 0.4F);
    }

    /** 落ちる先。相手がいれば相手、いなければ照準の下の地面 */
    private static Vec3 nerai(JutsuContext ctx, Vec3 p) {
        LivingEntity e = ctx.target(34, ctx.caster instanceof Mob ? 180 : 14);
        Vec3 to = e != null ? e.position() : ctx.aimGround(34);
        Vec3 h = to.subtract(p).multiply(1, 0, 1);
        double far = 17;
        return h.length() > far ? p.add(h.normalize().scale(far)).add(0, to.y - p.y, 0) : to;
    }

    private void tuku(JutsuContext ctx, Vec3 at) {
        LivingEntity me = ctx.caster;
        Mobility.rush(me, Vec3.ZERO, 2, 0);
        NkAnim.stop(me, "tai_tentsui_fall");
        ctx.anim("tai_tentsui_land");
        ctx.fx("tuku", at).entity(me).dir(Karada.flat(ctx.forward(), new Vec3(0, 0, 1))).range(144).send();
        ctx.soundAt(at, "taijutsu.tentsui.tuku", 1.8F, 1);
        boolean ata = false;
        for (LivingEntity e : ctx.enemies(at.add(0, 0.8, 0), 6.0)) {
            double d = e.position().subtract(at).horizontalDistance();
            boolean naka = d < 2.4;
            Vec3 out = Karada.toward(me, e, ctx.forward());
            ata |= Hit.of(ctx).share(naka ? 1.15F : (float) Mth.clampedLerp(0.85, 0.45, (d - 2.4) / 3.6)).from(at).dir(out).knockback(naka ? 0.1 : 1.0).launch(naka ? 0.1 : 0.5).hitstop(naka ? 5 : 2).guardBreak(2).heavy().flare(naka ? 1.2 : 0.7).apply(e).landed();
        }
        if (ata) HitStop.apply(ctx.level, 4, me);
        if (ctx.player() != null) CameraCue.kick(ctx.player(), 5.5F, 0, 1.5F);
        Terrain.by(ctx).debris(40, 0.8F).spreadSpeed(1.6).crater(at, 4.4, 2.6);
        // 空が降ってくる
        ctx.detached(KABUSARU - 3, 1, 1, i -> ctx.soundAt(at, "taijutsu.tentsui.sora", 1.6F, 1));
        ctx.detached(KABUSARU, 1, 1, i -> {
            for (LivingEntity e : ctx.enemies(at.add(0, 1, 0), HIROSA)) {
                if (Math.abs(e.getY() - at.y) > 5) continue;
                Hit h = Hit.of(ctx).share(0.30F).from(e.position().add(0, 3, 0)).knockback(0).push(new Vec3(0, -0.6, 0)).hitstop(1).hitstun(KIERU - KABUSARU);
                if (!Boss.is(e)) h.stagger(KIERU - KABUSARU + 6);
                h.apply(e);
            }
        });
    }
}
