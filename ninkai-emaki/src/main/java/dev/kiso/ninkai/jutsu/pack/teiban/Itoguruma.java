package dev.kiso.ninkai.jutsu.pack.teiban;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.WorldLeftovers;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * 体術・糸車。
 * 題: 十本の指から引いた気の糸で、自分のまわりに糸車を一台、張り上げる。
 * 上下二つの輪のあいだへ糸が斜めに掛かり、真ん中がくびれた筒になって回る。触れた矢も刃も、止まらずに、回る向きへ流されていく。
 * 三回転ごとに糸は藍に染まり（四段）、放すと、巻かれた糸が一気にほどけて鞭の輪になる。よく染まった糸ほど遠くまで薙ぐ。
 */
public final class Itoguruma extends Jutsu {
    /** 一回転 / 張り上がるまで / 染まる段の数 */
    public static final int MAWARI = 6, HARU = 5, DAN = 4;
    /** 輪の半径・下の輪と上の輪の高さ */
    public static final float R = 2.15F, SITA = 0.42F, UE = 1.78F;
    /** 回る向き。上から見て時計回り */
    public static final int MUKI = -1;
    /** 放した時の、見た目へ渡す印 */
    public static final int HANASI = 10;

    private static final class Wa {
        final JutsuContext ctx;
        @Nullable JutsuZone e;
        int t;

        Wa(JutsuContext ctx) {
            this.ctx = ctx;
        }

        int dan() {
            return Math.min(DAN - 1, Math.max(0, t - HARU) / (MAWARI * 3));
        }
    }

    private static final Map<LivingEntity, Wa> MAWASU = WorldLeftovers.track(new WeakHashMap<>());

    public Itoguruma(Properties p) {
        super(p);
        NeoForge.EVENT_BUS.addListener(Itoguruma::ukeru);
    }

    /** 放した時に薙ぐ半径 */
    public static double haba(int dan) {
        return 3.6 + 0.7 * dan;
    }

    /** そこで糸に触れた物が流される向き */
    public static Vec3 nagare(Vec3 kara) {
        Vec3 r = kara.multiply(1, 0, 1);
        r = r.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : r.normalize();
        return new Vec3(r.z * MUKI, 0, -r.x * MUKI);
    }

    @Override
    public void channelStart(JutsuContext ctx) {
        Wa w = ctx.data(Wa.class, () -> new Wa(ctx));
        MAWASU.put(ctx.caster, w);
        w.e = JutsuZone.make(ctx, "taijutsu/itoguruma/wa").cylinder(R, UE).attach(ctx.caster).filter(t -> false).life(maxChannelTicks() + 60).fade(4).place();
        ctx.sound("taijutsu.itoguruma.haru", 1.1F, 1);
    }

    @Override
    public void channelTick(JutsuContext ctx) {
        Wa w = ctx.data(Wa.class);
        if (w == null || w.e == null) return;
        int mae = w.dan();
        w.t++;
        if (w.t < HARU) return;
        int dan = w.dan();
        if (dan != mae) {
            w.e.setParam(dan);
            ctx.sound("taijutsu.itoguruma.somaru", 1, 0.88F + 0.12F * dan);
        }
        if (w.t % MAWARI == 0) ctx.sound("taijutsu.itoguruma.mawaru", 0.8F, 0.92F + 0.05F * dan);
        LivingEntity me = ctx.caster;
        nagasu(ctx, me);
        if (w.t % 4 != 0) return;
        for (LivingEntity e : ctx.enemies(me.position().add(0, 1, 0), R + 0.45)) {
            Vec3 d = e.position().subtract(me.position()), n = nagare(d);
            // 当てた向きは、押し流す向き。糸は斬らずに弾く
            if (!Hit.of(ctx).share(0.055F + 0.012F * dan).from(e.position().subtract(n)).dir(n).knockback(0.42).launch(0.06).noCombo().apply(e).landed()) continue;
            haneru(ctx, e.position().add(0, e.getBbHeight() * 0.55, 0), n, 0.8F);
        }
    }

    private static void haneru(JutsuContext ctx, Vec3 at, Vec3 n, float ooki) {
        ctx.fx("hajiku", at).entity(ctx.caster).dir(n).scale(ooki).range(64).send();
        ctx.soundAt(at, "taijutsu.itoguruma.hajiku", 0.9F * ooki, 0.94F + 0.12F * ctx.random.nextFloat());
    }

    /** 飛んで来る物を、回る向きへ流す */
    private static void nagasu(JutsuContext ctx, LivingEntity me) {
        Vec3 c = me.position().add(0, 1, 0);
        for (Entity o : ctx.level.getEntities(me, me.getBoundingBox().inflate(R + 2.5, 1.2, R + 2.5), o -> o instanceof Projectile || o instanceof JutsuProjectile)) {
            Vec3 v = o.getDeltaMovement(), d = o.position().subtract(c), f = d.multiply(1, 0, 1);
            double haya = v.length(), haba = 0;
            if (haya < 0.05 || v.dot(d) > 0) continue;
            if (o instanceof JutsuProjectile j) {
                if (j.owner() == me || j.owner() != null && !ctx.isEnemy(j.owner())) continue;
                haba = Math.min(1.5, j.radius());
            } else if (o instanceof FishingHook || ((Projectile) o).getOwner() == me) continue;
            // この tick で輪に入るか
            if (f.length() > R + 0.2 + haba + haya || d.y < -1.6 - haba || d.y > 1.7 + haba) continue;
            Vec3 r = f.lengthSqr() < 1.0E-4 ? me.getLookAngle().multiply(1, 0, 1).normalize() : f.normalize(), n = nagare(r), iku = n.scale(haya).add(r.scale(haya * 0.38)).add(0, Math.max(0.02, -v.y * 0.4), 0);
            Vec3 at = c.add(r.scale(R)).add(0, Math.max(-0.5, Math.min(0.8, d.y)), 0);
            if (o instanceof JutsuProjectile j) j.deflect(me, iku);
            else {
                o.setPos(at.x + r.x * 0.2, at.y, at.z + r.z * 0.2);
                o.setDeltaMovement(iku);
                o.hurtMarked = true;
                ((Projectile) o).setOwner(me);
            }
            haneru(ctx, at, n, 1.15F);
        }
    }

    /** 近くからの打撃は、糸に腕を取られて流れる */
    private static void ukeru(LivingIncomingDamageEvent e) {
        if (MAWASU.isEmpty() || e.getAmount() <= 0 || e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        Wa w = MAWASU.get(e.getEntity());
        if (w == null || w.t < HARU || !(e.getSource().getDirectEntity() instanceof LivingEntity foe) || foe == e.getEntity()) return;
        LivingEntity me = w.ctx.caster;
        if (foe.distanceToSqr(me) > 5.5 * 5.5) return;
        e.setAmount(e.getAmount() * 0.2F);
        Vec3 n = nagare(foe.position().subtract(me.position()));
        foe.push(n.x * 0.55, 0.12, n.z * 0.55);
        foe.hurtMarked = true;
        NkEffects.apply(foe, NkEffects.STAGGER, 12, me);
        haneru(w.ctx, foe.position().add(0, foe.getBbHeight() * 0.6, 0).lerp(me.position().add(0, 1, 0), 0.4), n, 1.3F);
    }

    // ------------------------------------------------------------ ほどく

    @Override
    public void channelEnd(JutsuContext ctx) {
        Wa w = ctx.data(Wa.class);
        if (w == null) return;
        LivingEntity me = ctx.caster;
        MAWASU.remove(me, w);
        if (w.e == null || w.e.isRemoved()) return;
        if (ctx.aborted() || !me.isAlive() || w.t < HARU) {
            w.e.finish();
            return;
        }
        int dan = w.dan();
        w.e.setParam(HANASI + dan);
        w.e.setLife(w.e.age() + 24);
        ctx.anim("tai_itoguruma_hodoku");
        ctx.sound("taijutsu.itoguruma.hodoku", 1.3F, 1.05F - 0.05F * dan);
        double haba = haba(dan);
        ctx.later(3, () -> {
            for (LivingEntity e : ctx.enemies(me.position().add(0, 1, 0), haba)) {
                Vec3 d = e.position().subtract(me.position()).multiply(1, 0, 1), r = d.lengthSqr() < 1.0E-4 ? ctx.forward() : d.normalize(), n = r.scale(0.8).add(nagare(d).scale(0.6)).normalize();
                Hit.of(ctx).share(0.32F + 0.13F * dan).from(me.position()).dir(n).knockback(1.0 + 0.14 * dan).launch(0.24).hitstop(dan > 1 ? 3 : 2).apply(e);
            }
        });
    }
}
