package dev.kiso.ninkai.jutsu.pack.taijutsu;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.HitStop;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.CameraCue;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 体術・百裂掌: 押しているあいだ、墨の残像の腕が何十本も現れて掌を打ち込む。打った所には墨の手形が宙に残り、相手はその場に縫い止められて少しずつ浮く。
 * 放すと（または五十打つと）両の掌で締める。残った手形がいっせいに相手を突き抜け、衝撃の輪が背中の側へ抜ける。
 */
public final class Hyakuretsushou extends Jutsu {
    /** 締めの掌が当たる（放してから）。tai_hyakuretsu の動きと同じ */
    public static final int SIME = 4;
    private static final double TODOKU = 2.7;

    public Hyakuretsushou(Properties p) {
        super(p);
    }

    private static final class Te {
        LivingEntity mato;
        Vec3 dir, moto;
        int t, kazu;
    }

    @Override
    public void channelStart(JutsuContext ctx) {
        Te y = ctx.data(Te.class, Te::new);
        y.mato = ctx.target(4.6, 48);
        y.dir = Karada.toward(ctx.caster, y.mato, ctx.forward());
        Karada.face(ctx.caster, y.dir);
        if (y.mato != null) {
            y.moto = y.mato.position();
            double gap = Karada.gap(ctx.caster, y.mato) - 0.75;
            if (gap > 0.1) Karada.slide(ctx, y.dir, Math.min(gap, 2.6), 1.5);
        }
        ctx.fxOn("hajimeru").dir(y.dir).range(64).send();
        ctx.sound("taijutsu.hyakuretsushou.iki", 1, 1);
    }

    @Override
    public void channelTick(JutsuContext ctx) {
        Te y = ctx.data(Te.class);
        if (y == null) return;
        LivingEntity me = ctx.caster;
        y.t++;
        // 向きは見ている方へゆっくり付いていく
        Vec3 f = Karada.toward(me, y.mato != null && y.mato.isAlive() ? y.mato : null, ctx.forward());
        y.dir = Karada.flat(y.dir.lerp(f, 0.35), f);
        Karada.face(me, y.dir);
        if (y.t < 2) return;
        boolean migi = y.t / 2 % 2 == 0;
        if (y.t % 2 == 1) {
            List<LivingEntity> near = Karada.front(me, y.dir, TODOKU, 50, y.mato);
            if (y.mato == null || !y.mato.isAlive() || !near.contains(y.mato)) {
                y.mato = near.isEmpty() ? null : near.getFirst();
                y.moto = y.mato == null ? null : y.mato.position();
            }
            y.kazu++;
            for (LivingEntity e : near) {
                Hit h = Hit.of(ctx).share(e == y.mato ? 0.036F : 0.024F).from(me.position()).dir(y.dir).knockback(0).silent().hitstop(0).hitstun(9).flare(0.35);
                h.apply(e);
            }
            LivingEntity e = y.mato;
            Vec3 at = e == null ? me.position().add(0, me.getBbHeight() * 0.62, 0).add(y.dir.scale(1.7)) : Targets.center(e).subtract(y.dir.scale(e.getBbWidth() * 0.5));
            ctx.fx("utu", at).entity(me).dir(y.dir).params(y.kazu, e == null ? -1 : e.getId(), migi ? 1 : -1, e == null ? 1 : Mth.clamp(e.getBbHeight() * 0.5F, 0.6F, 2)).range(48).send();
            ctx.soundAt(at, e == null ? "taijutsu.whoosh_light" : "taijutsu.hyakuretsushou.utu", e == null ? 0.6F : 0.85F, 0.92F + 0.006F * y.kazu + 0.06F * ctx.random.nextFloat());
        }
        // 宙に縫い止める。少しずつ浮く
        LivingEntity e = y.mato;
        if (e != null && y.moto != null && !Boss.is(e) && e.getBbWidth() < 2.2F && !e.isRemoved()) {
            Vec3 want = me.position().add(y.dir.scale(1.05 + me.getBbWidth() * 0.5 + e.getBbWidth() * 0.5));
            Vec3 to = new Vec3(want.x - e.getX(), y.moto.y + Math.min(0.75, y.t * 0.017) - e.getY(), want.z - e.getZ());
            if (to.lengthSqr() < 9) HitStop.set(e, to.scale(0.45));
            e.fallDistance = 0;
        }
    }

    @Override
    public void channelEnd(JutsuContext ctx) {
        Te y = ctx.data(Te.class);
        if (y == null || !ctx.caster.isAlive()) return;
        ctx.anim("tai_hyakuretsu");
        ctx.fxOn("tameru").dir(y.dir).range(64).send();
        ctx.sound("taijutsu.whoosh_heavy", 1, 0.9F);
        ctx.detached(SIME, 1, 1, i -> simeru(ctx, y));
    }

    private static void simeru(JutsuContext ctx, Te y) {
        LivingEntity me = ctx.caster;
        if (!me.isAlive()) return;
        float k = Mth.clamp(y.kazu / 24F, 0.25F, 1);
        List<LivingEntity> near = Karada.front(me, y.dir, TODOKU + 0.4, 55, y.mato);
        boolean landed = false;
        for (LivingEntity e : near) {
            boolean omoi = Boss.is(e) || e.getBbWidth() > 2.2F;
            Hit h = Hit.of(ctx).share((e == y.mato ? 0.30F + 0.55F * k : 0.4F * k)).from(me.position()).dir(y.dir).heavy().hitstop(3 + Math.round(3 * k)).guardBreak(1.6F).flare(1.1);
            if (omoi) h.knockback(0.8).stagger(18);
            else h.knockback(0).push(y.dir.scale(0.9 + 1.25 * k).add(0, 0.30, 0)).hitstun(16);
            landed |= h.apply(e).landed();
        }
        LivingEntity e = near.isEmpty() ? null : near.getFirst();
        Vec3 at = e == null ? me.position().add(0, me.getBbHeight() * 0.62, 0).add(y.dir.scale(1.6)) : Targets.center(e);
        ctx.fx("sime", at).entity(me).dir(y.dir).params(k, landed ? 1 : 0).range(80).send();
        ctx.soundAt(at, "taijutsu.hyakuretsushou.sime", 1.5F, 1.10F - 0.16F * k);
        if (landed) HitStop.apply(ctx.level, 3 + Math.round(3 * k), me);
        if (ctx.player() != null) CameraCue.kick(ctx.player(), -2.6F * k, 0.8F, -1.4F);
        // 輪は背中の側へ抜けて、後ろの者も押す
        for (LivingEntity o : Targets.cone(me, at, y.dir, 3 + 4.5 * k, 28)) {
            if (near.contains(o) || !ctx.isEnemy(o)) continue;
            Hit.of(ctx).share(0.34F * k).from(at).dir(y.dir).knockback(1.2 * k).launch(0.24).hitstop(2).apply(o);
        }
    }
}
