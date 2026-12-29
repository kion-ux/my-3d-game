package dev.kiso.ninkai.jutsu.pack.teiban;

import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.melee.Melee;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.jutsu.pack.katon.Suzaku;
import dev.kiso.ninkai.mobility.Mobility;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 瞳術・逆さ井戸。空に、下を向いた古い井戸が口を開ける。押している間、釣瓶が下りて、敵も矢も術の弾も汲み上げ、知らない月の映る水に呑む。
 * 放すと井戸があふれ、呑んだ物を水の柱ごと叩き落とす。
 */
public final class Sakasaido extends Jutsu {
    /** 井戸が組み上がる / 釣瓶が届くまで / 汲み上げる長さ / 放してからあふれるまで / 閉じるまで */
    public static final int KUMU = 13, KUDARU = 6, AGERU = 17, AFURE = 5, TOJI = 40;
    /** 口の高さ / 水面はその奥 / 釣瓶の届く広さ / 弾を吸う広さ */
    public static final float TAKA = 8.4F, MINAMO = 0.95F, HAN = 5.5F, SUU = 9;
    private static final int NIN = 4, TAMA = 14;

    private static final class Tsuri {
        final LivingEntity e;
        final Vec3 moto;
        final boolean oo;
        int t;
        boolean nonda;

        Tsuri(LivingEntity e, boolean oo) {
            this.e = e;
            this.oo = oo;
            moto = e.position();
        }
    }

    private static final class Ido {
        Vec3 at, kuti;
        JutsuZone z;
        final List<Tsuri> tsuri = new ArrayList<>();
        int kazu, tama;
        boolean owari;
    }

    public Sakasaido(Properties p) {
        super(p);
    }

    /** 釣られて t tick 目（釣瓶が届いてから）の高さの割合 */
    public static float agaru(float t) {
        float x = Mth.clamp(t / AGERU, 0, 1);
        return x * x * (1.9F - 0.9F * x);
    }

    @Override
    public void channelStart(JutsuContext ctx) {
        Ido d = ctx.data(Ido.class, Ido::new);
        LivingEntity prey = ctx.target(24, 18);
        d.at = prey != null ? ctx.groundOr(prey.position().add(0, 0.5, 0), 0.5, 8) : ctx.aimGround(16);
        float h = (float) Mth.clamp(Suzaku.headroom(ctx.level, d.at.add(0, 0.5, 0), 13) + 0.5 - 3.4, 5.4, TAKA);
        d.kuti = d.at.add(0, h, 0);
        d.z = JutsuZone.make(ctx, "doujutsu/sakasaido/ido").cylinder(HAN, h).param(0).life(maxChannelTicks() + 80).fade(TOJI).place(d.at);
        ctx.soundAt(d.kuti, "doujutsu.sakasaido.aku", 2.0F, 1);
    }

    @Override
    public void channelTick(JutsuContext ctx) {
        Ido d = ctx.data(Ido.class);
        if (d == null || d.z == null || d.z.isRemoved() || d.owari) {
            ctx.endChannel();
            return;
        }
        if (ctx.tick < KUMU) return;
        if (ctx.tick % 3 == 0) sagasu(ctx, d);
        for (Tsuri t : d.tsuri) kumiageru(ctx, d, t);
        d.tsuri.removeIf(t -> !t.nonda && (t.oo && t.t > KUDARU + AGERU || t.e.isRemoved() || !t.e.isAlive()));
        suu(ctx, d);
    }

    /** 釣瓶をひとつ下ろす */
    private static void sagasu(JutsuContext ctx, Ido d) {
        if (d.tsuri.size() >= NIN) return;
        for (LivingEntity e : ctx.enemies(d.at.add(0, 1.5, 0), HAN)) {
            if (e.isPassenger() || e.isVehicle() || d.tsuri.stream().anyMatch(t -> t.e == e)) continue;
            Tsuri t = new Tsuri(e, Makuragaeshi.oomono(e));
            d.tsuri.add(t);
            ctx.fx("tsurube", d.kuti).entity(ctx.caster).target(e).params(t.oo ? 1 : 0).range(96).send();
            ctx.soundAt(d.kuti, "doujutsu.sakasaido.tsurube", 1.2F, 0.94F + 0.12F * ctx.random.nextFloat());
            return;
        }
    }

    private static void kumiageru(JutsuContext ctx, Ido d, Tsuri t) {
        LivingEntity e = t.e;
        t.t++;
        if (e.isRemoved() || !e.isAlive()) return;
        if (t.nonda) {
            fukumu(d, e);
            if (t.t % 12 == 0) Hit.of(ctx).share(0.05F).knockback(0).silent().noCombo().unblockable().apply(e);
            return;
        }
        if (t.t < KUDARU) return;
        if (t.t == KUDARU) {
            Hit.of(ctx).share(0.12F).from(d.kuti).knockback(0).noCombo().effect(NkEffects.STAGGER, 10).apply(e);
            ctx.soundAt(e.position(), "doujutsu.sakasaido.karamu", 1, 1);
        }
        if (t.oo) { // 大きすぎて上がらない。綱に引かれてよろめく
            if (t.t % 6 == 0) Hit.of(ctx).share(0.06F).knockback(0).silent().noCombo().effect(NkEffects.STAGGER, 8).apply(e);
            return;
        }
        e.fallDistance = 0;
        CombatState.hitstun(e, 4);
        Melee.bar(e, 3);
        if (e instanceof Mob m) m.getNavigation().stop();
        float k = agaru(t.t - KUDARU + 1);
        Vec3 to = t.moto.lerp(new Vec3(d.kuti.x, d.kuti.y + MINAMO - 0.6, d.kuti.z), k), g = new Vec3(Mth.lerp(k * k, t.moto.x, d.kuti.x), to.y, Mth.lerp(k * k, t.moto.z, d.kuti.z)).subtract(e.position());
        e.setDeltaMovement(g.x * 0.7, Mth.clamp(g.y, -1, 1.4), g.z * 0.7);
        e.hurtMarked = true;
        if (t.t < KUDARU + AGERU) return;
        t.nonda = true;
        d.kazu++;
        d.z.setParam(d.kazu + d.tama);
        Hit.of(ctx).share(0.14F).knockback(0).silent().noCombo().unblockable().apply(e);
        fukumu(d, e);
        ctx.fx("nomu", d.kuti.add(0, MINAMO, 0)).entity(ctx.caster).target(e).params(1).range(96).send();
        ctx.soundAt(d.kuti, "doujutsu.sakasaido.nomu", 1.6F, 0.92F);
    }

    /** 水の中。姿は無く、動けない */
    private static void fukumu(Ido d, LivingEntity e) {
        e.setInvisible(true);
        e.setPos(d.kuti.x, d.kuti.y + 0.2, d.kuti.z);
        e.setDeltaMovement(Vec3.ZERO);
        e.hurtMarked = true;
        e.fallDistance = 0;
        e.clearFire();
        CombatState.hitstun(e, 4);
        Melee.bar(e, 3);
        if (e instanceof Mob m) {
            m.getNavigation().stop();
            m.setTarget(null);
        }
    }

    /** 飛んでくる物を、横から攫う */
    private static void suu(JutsuContext ctx, Ido d) {
        Vec3 c = d.kuti.subtract(0, 2.5, 0);
        for (Entity e : ctx.level.getEntities(ctx.caster, new AABB(c, c).inflate(SUU), e -> e instanceof Projectile || e instanceof JutsuProjectile)) {
            Entity nusi = e instanceof JutsuProjectile j ? j.getOwner() : ((Projectile) e).getOwner();
            if (nusi == ctx.caster || nusi != null && ctx.isAlly(nusi) || e.getDeltaMovement().lengthSqr() < 0.01 || d.tama >= TAMA) continue;
            Vec3 g = d.kuti.add(0, 0.6, 0).subtract(e.position());
            double l = g.length(), v = Math.max(0.7, e.getDeltaMovement().length());
            if (l < 1.7) {
                // 三叉槍は持ち主の持ち物。消さずに、勢いだけ奪って落とす
                if (e instanceof ThrownTrident) e.setDeltaMovement(0, -0.1, 0);
                else if (e instanceof JutsuProjectile j) j.finish();
                else e.discard();
                d.tama++;
                d.z.setParam(d.kazu + d.tama);
                ctx.fx("nomu", d.kuti.add(0, MINAMO, 0)).entity(ctx.caster).params(0).range(96).send();
                ctx.soundAt(d.kuti, "doujutsu.sakasaido.nomu", 0.9F, 1.35F);
                continue;
            }
            Vec3 w = e.getDeltaMovement().lerp(g.scale(v / l), l < 5 ? 0.6 : 0.3);
            if (e instanceof JutsuProjectile j) j.setVelocity(w);
            else e.setDeltaMovement(w);
            e.hurtMarked = true;
        }
    }

    @Override
    public void channelEnd(JutsuContext ctx) {
        Ido d = ctx.data(Ido.class);
        if (d == null || d.z == null || d.owari) return;
        d.owari = true;
        d.z.finish();
        if (ctx.aborted() || ctx.tick < KUMU) {
            for (Tsuri t : d.tsuri) hanasu(t);
            ctx.soundAt(d.kuti, "doujutsu.sakasaido.tojiru", 1.2F, 1);
            return;
        }
        ctx.anim("jutsu_ido");
        ctx.soundAt(d.kuti, "doujutsu.sakasaido.afure", 2.6F, 1);
        ctx.fx("afure", d.at).entity(ctx.caster).target(d.kuti).params(d.kazu + d.tama).range(112).send();
        ctx.detached(1, 1, AFURE + 4, i -> {
            if (i < AFURE) for (Tsuri t : d.tsuri) if (t.nonda && t.e.isAlive()) fukumu(d, t.e);
            if (i == AFURE) otosu(ctx, d);
            if (i > AFURE) for (Tsuri t : d.tsuri) if (t.nonda && t.e.isAlive() && t.e.getY() > d.at.y + 0.6) {
                t.e.setDeltaMovement(0, -2.4, 0);
                t.e.hurtMarked = true;
            }
            if (i == AFURE + 3) utu(ctx, d);
        });
        ctx.later(AFURE + 18, () -> ctx.soundAt(d.kuti, "doujutsu.sakasaido.tojiru", 1.2F, 1));
    }

    private static void hanasu(Tsuri t) {
        if (!t.nonda || t.e.isRemoved()) return;
        t.e.setInvisible(t.e.hasEffect(MobEffects.INVISIBILITY));
        Mobility.noFall(t.e, 60);
    }

    private static void otosu(JutsuContext ctx, Ido d) {
        for (Tsuri t : d.tsuri) {
            if (!t.nonda || t.e.isRemoved()) continue;
            hanasu(t);
            t.e.setDeltaMovement(0, -2.4, 0);
            t.e.hurtMarked = true;
        }
        // 呑んだ弾は、水をまとって撃ち返される
        List<LivingEntity> l = ctx.enemies(d.at.add(0, 1, 0), 13);
        for (int i = 0; i < d.tama; i++) {
            double a = i * 2.39996;
            Vec3 o = d.kuti.add(Math.cos(a) * 0.9, -0.2, Math.sin(a) * 0.9);
            LivingEntity e = l.isEmpty() ? null : l.get(i % l.size());
            Vec3 s = e != null ? e.position().add(0, e.getBbHeight() * 0.5, 0) : d.at.add(Math.cos(a) * (2 + i % 4), 0, Math.sin(a) * (2 + i % 4));
            JutsuProjectile.make(ctx, "doujutsu/sakasaido/tama").from(o).aim(s).speed(1.5F).radius(0.3F).range(24).life(24)
                .onHitEntity((p, t) -> Hit.of(ctx).share(0.10F).dir(p.getDeltaMovement().normalize()).knockback(0.1).noCombo().apply(t)).shoot();
        }
    }

    /** 柱が地を打つ */
    private static void utu(JutsuContext ctx, Ido d) {
        float masi = Math.min(0.40F, 0.08F * (d.kazu * 2 + d.tama));
        ctx.soundAt(d.at, "doujutsu.sakasaido.utu", 2.4F, 1);
        for (Tsuri t : d.tsuri) if (t.nonda && t.e.isAlive()) {
            t.e.fallDistance = 0;
            Hit.of(ctx).share(0.62F + masi).dir(new Vec3(0, -1, 0)).knockback(0).launch(0.35).heavy().unblockable().effect(NkEffects.STAGGER, 24).apply(t.e);
        }
        for (LivingEntity e : ctx.enemies(d.at.add(0, 1, 0), 4.6)) {
            if (d.tsuri.stream().anyMatch(t -> t.nonda && t.e == e)) continue;
            double r = e.position().subtract(d.at).horizontalDistance();
            Hit.of(ctx).share((r < 2.4 ? 0.60F : 0.36F) + masi).from(d.at).knockback(r < 2.4 ? 0.3 : 0.9).launch(0.3).heavy().effect(NkEffects.STAGGER, 14).apply(e);
        }
    }
}
