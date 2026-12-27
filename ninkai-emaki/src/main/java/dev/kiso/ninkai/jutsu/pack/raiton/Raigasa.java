package dev.kiso.ninkai.jutsu.pack.raiton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.WorldLeftovers;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.jutsu.School;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * 雷遁・雷受け傘: 油紙の番傘を開いて肩の前で回す。前から来た攻めは紙の上を雫のように滑り、骨の先に光の玉となって溜まる（八つまで）。
 * 放すと傘を強く回し、玉をいっせいに弾き飛ばして返す。雨の日は玉が勝手に増え、雷雨ではさらに速い。
 */
public final class Raigasa extends Jutsu {
    /** 傘が開ききる / 放してから玉が飛ぶ / 傘をたたむ */
    public static final int HIRAKU = 4, HANATSU = 4, TATAMU = 19, MAX = 8;
    /** 放した印。fxParam = 玉の数 + これ */
    public static final int HANASHITA = 100;
    private static final Map<LivingEntity, Kasa> SASU = WorldLeftovers.track(new WeakHashMap<>());

    public Raigasa(Properties p) {
        super(p);
        NeoForge.EVENT_BUS.addListener(Raigasa::ukeru);
    }

    private static final class Kasa {
        final JutsuContext ctx;
        @Nullable JutsuZone e;
        int t, tama, last = -9;

        Kasa(JutsuContext ctx) {
            this.ctx = ctx;
        }

        /** 攻めが紙を滑り、玉になる */
        void tamaru(int n, @Nullable Vec3 at) {
            if (at != null && t - last >= 2) {
                last = t;
                ctx.fxOn("uke").pos(at).dir(ctx.look()).scale(n > 1 ? 1.5F : 1).send();
                ctx.soundAt(at, "raiton.raigasa.uke", 1.1F, 0.95F + 0.1F * ctx.random.nextFloat());
            }
            if (tama >= MAX || e == null) return;
            tama = Math.min(MAX, tama + n);
            e.setParam(tama);
            ctx.sound("raiton.raigasa.tamaru", 0.7F, 0.84F + 0.06F * tama);
        }
    }

    @Override
    public void channelStart(JutsuContext ctx) {
        Kasa k = ctx.data(Kasa.class, () -> new Kasa(ctx));
        SASU.put(ctx.caster, k);
        k.e = JutsuZone.make(ctx, "raiton/raigasa/kasa").cylinder(1.4F, 2.2F).attach(ctx.caster).filter(t -> false).life(maxChannelTicks() + 80).fade(5).place();
        ctx.sound("raiton.raigasa.hiraku", 1.2F, 1F);
    }

    @Override
    public void channelTick(JutsuContext ctx) {
        Kasa k = ctx.data(Kasa.class);
        if (k == null || k.t++ < HIRAKU) return;
        // 回る紙は、放っておいても静かに雷を溜める。雨の下では雫が、雷雨では空そのものが足してくれる
        BlockPos up = BlockPos.containing(ctx.caster.getEyePosition().add(0, 1, 0));
        int every = !ctx.level.isRainingAt(up) ? 18 : ctx.level.isThundering() ? 5 : 9;
        if (k.t % every == 0) k.tamaru(1, null);
        tomeru(ctx, k);
    }

    /** 前から飛んで来る物を、紙の上へ滑らせる */
    private static void tomeru(JutsuContext ctx, Kasa k) {
        Vec3 look = ctx.look(), c = ctx.eye().add(look.scale(0.9));
        for (Entity o : ctx.level.getEntities(ctx.caster, ctx.caster.getBoundingBox().inflate(4.5), o -> o instanceof Projectile || o instanceof JutsuProjectile)) {
            Vec3 v = o.getDeltaMovement();
            if (v.lengthSqr() < 0.02 || v.dot(look) > 0) continue;
            boolean rai = false;
            if (o instanceof JutsuProjectile j) {
                rai = j.school() == School.RAITON;
                if (j.owner() == ctx.caster || j.owner() == null || !ctx.isEnemy(j.owner()) || j.radius() > (rai ? 3 : 1.2F)) continue;
            } else if (((Projectile) o).getOwner() == ctx.caster) continue;
            // この tick のうちに傘の面を越えるか
            double now = o.position().subtract(c).dot(look), next = now + v.dot(look);
            Vec3 at = o.position().add(v.scale(Mth.clamp(now / Math.max(0.01, now - next), 0, 1)));
            if (now < -0.8 || next > 0.6 || at.distanceTo(c) > 1.9) continue;
            if (o instanceof JutsuProjectile j) j.finish();
            else o.discard();
            k.tamaru(rai ? 2 : 1, at);
        }
    }

    /** 前からの打撃と、空から落ちる雷を受け流す */
    private static void ukeru(LivingIncomingDamageEvent e) {
        if (SASU.isEmpty() || e.getAmount() <= 0) return;
        Kasa k = SASU.get(e.getEntity());
        if (k == null || k.t < HIRAKU || e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        LivingEntity me = k.ctx.caster;
        boolean sora = e.getSource().is(DamageTypeTags.IS_LIGHTNING);
        Vec3 from = e.getSource().getSourcePosition(), eye = me.getEyePosition();
        if (!sora) {
            if (from == null) return;
            Vec3 to = from.subtract(eye).multiply(1, 0, 1);
            if (to.lengthSqr() > 0.01 && to.normalize().dot(me.getLookAngle().multiply(1, 0, 1).normalize()) < 0.2) return;
        }
        e.setAmount(e.getAmount() * (sora ? 0.1F : 0.3F));
        k.tamaru(sora ? 4 : 1, sora ? eye.add(0, 1.1, 0) : eye.add(me.getLookAngle().scale(1.2)));
    }

    @Override
    public void channelEnd(JutsuContext ctx) {
        Kasa k = ctx.data(Kasa.class);
        if (k == null) return;
        SASU.remove(ctx.caster, k);
        JutsuZone e = k.e;
        if (e == null || e.isRemoved()) return;
        if (ctx.aborted() || !ctx.caster.isAlive()) {
            e.finish();
            return;
        }
        int n = Math.max(2, k.tama);
        e.setParam(HANASHITA + n);
        e.setLife(e.age() + TATAMU + 12);
        ctx.anim("jutsu_raigasa");
        ctx.sound("raiton.raigasa.hanatsu", 1.4F, 1F);
        ctx.later(HANATSU, () -> hanatsu(ctx, n));
        ctx.later(TATAMU, () -> ctx.sound("raiton.raigasa.tojiru", 1.2F, 1F));
    }

    /** 骨の先が鋸のように回って前を払い、玉が渦を描いて飛び出す */
    private static void hanatsu(JutsuContext ctx, int n) {
        Vec3 look = ctx.look(), eye = ctx.eye().add(0, -0.4, 0), right = look.cross(new Vec3(0, 1, 0));
        right = right.lengthSqr() < 1.0E-3 ? new Vec3(1, 0, 0) : right.normalize();
        Vec3 up = right.cross(look);
        ctx.fxOn("hanatsu").pos(eye.add(look.scale(1.1))).dir(look).params(n).send();
        for (LivingEntity t : ctx.enemiesInCone(eye, look, 3.0, 75)) Hit.of(ctx).share(0.22F).from(ctx.caster.position()).knockback(1.0).launch(0.25).hitstop(2).effect(NkEffects.PARALYSIS, 16).apply(t);
        List<LivingEntity> foes = ctx.enemiesInCone(eye, look, 20, 55);
        foes.sort((a, b) -> Double.compare(a.distanceToSqr(eye), b.distanceToSqr(eye)));
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * (i + 0.25) / n;
            Vec3 out = right.scale(Math.cos(a)).add(up.scale(Math.sin(a))), turn = right.scale(-Math.sin(a)).add(up.scale(Math.cos(a)));
            JutsuProjectile.make(ctx, "raiton/raigasa/tama").from(eye.add(look.scale(1.0)).add(out.scale(0.95))).direction(look.add(out.scale(0.34)).add(turn.scale(0.42)))
                .speed(1.05F).radius(0.36F).life(30).homing(9, 18).homingDelay(3).target(foes.isEmpty() ? null : foes.get(i % foes.size())).param(i)
                .onHitEntity((p, t) -> p.hit().share(0.11F).knockback(0.18).launch(0.05).effect(NkEffects.PARALYSIS, 14).apply(t))
                .onImpact(p -> {
                    ctx.fx("hajike", p.position()).dir(p.getDeltaMovement()).send();
                    ctx.soundAt(p.position(), "raiton.raigasa.hajike", 0.9F, 0.92F + 0.16F * ctx.random.nextFloat());
                }).shoot();
        }
    }
}
