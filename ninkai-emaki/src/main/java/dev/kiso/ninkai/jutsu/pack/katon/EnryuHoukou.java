package dev.kiso.ninkai.jutsu.pack.katon;

import dev.kiso.ninkai.combat.Hands;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.CastManager;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 火遁・炎龍咆哮: 背後から立ち上がった炎龍が吼えるたびに、龍の頭をした炎が左右へ弧を描いて飛び、獲物に噛みつく（最大6頭）。
 * 吼え切ると炎龍は口に火を集め、最後の1頭として自分から飛び込む。早く離せば頭の数は減るが、締めはその場で撃てる。
 */
public final class EnryuHoukou extends Jutsu {
    public static final int FIRST = 14, EVERY = 8, HEADS = 6, GATHER = 14;
    /** 立ち上がった龍が、天を仰いで最初に吼える時 */
    public static final int ROAR = 8;
    /** loom の param: 0..6=吼えた回数 / 100=溜めている */
    public static final int GATHERING = 100;
    private static final double REACH = 32;

    private static final class Dragon {
        JutsuZone loom;
        int ticks, shots;
    }

    public EnryuHoukou(Properties p) {
        super(p);
    }

    /** 炎龍の口の場所。術者の頭上、少し前。天井が低ければ下がる（見た目と同じ計算） */
    public static Vec3 maw(LivingEntity who, float partial) {
        Vec3 eye = who.getEyePosition(partial), look = who.getViewVector(partial), f = new Vec3(look.x, 0, look.z);
        f = f.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, who.getYRot()) : f.normalize();
        double up = Mth.clamp(Suzaku.headroom(who.level(), eye, 7) - 2.4, 0.9, 4.0);
        return eye.add(f.scale(3.4)).add(0, up, 0);
    }

    private static Vec3 muzzle(JutsuContext ctx) {
        Vec3 m = maw(ctx.caster, 1);
        return Targets.clear(ctx.level, ctx.eye(), m, ctx.caster) ? m : Hands.MOUTH.of(ctx.caster);
    }

    @Override
    public void channelStart(JutsuContext ctx) {
        Dragon d = ctx.data(Dragon.class, Dragon::new);
        d.loom = JutsuZone.make(ctx, "katon/enryu_houkou/loom").attach(ctx.caster).cylinder(1, 1).life(maxChannelTicks() + GATHER + 30).fade(16).place();
        ctx.sound("katon.enryu_houkou.rise", 2.2F, 1F);
    }

    @Override
    public void channelTick(JutsuContext ctx) {
        Dragon d = ctx.data(Dragon.class);
        if (d == null || d.loom == null || d.loom.isRemoved()) return;
        if (d.ticks == ROAR) ctx.soundAt(maw(ctx.caster, 1), "katon.enryu_houkou.bark", 2.6F, 0.78F);
        int t = d.ticks++ - FIRST;
        if (t < 0 || t % EVERY != 0 || d.shots >= HEADS) return;
        bark(ctx, d.shots++);
        d.loom.setParam(d.shots);
    }

    private static void bark(JutsuContext ctx, int i) {
        Vec3 from = muzzle(ctx), spot = ctx.aim(REACH), to = spot.subtract(from);
        LivingEntity prey = ctx.target(REACH, 16);
        Vec3 f = to.normalize(), side = new Vec3(-f.z, 0, f.x).normalize();
        // 左右交互に、近い的ほど小さく回り込む
        double wide = Math.toRadians((i % 2 == 0 ? 1 : -1) * (58 - 7 * (i / 2)) * Mth.clamp(to.length() / 13, 0.3, 1)), lift = 0.10 + 0.12 * (i % 3);
        Vec3 dir = f.scale(Math.cos(wide)).add(side.scale(Math.sin(wide))).add(0, lift, 0).normalize();
        JutsuProjectile.make(ctx, "katon/enryu_houkou/head").from(from).direction(dir).speed(1.15F).radius(0.65F).life(46).param(i).homing(13, 26).homingDelay(4).relentless().target(prey)
            .onTick(p -> {
                if ((prey == null || !prey.isAlive()) && p.age() >= 4 && p.position().distanceToSqr(spot) > 2) {
                    Vec3 v = p.velocity();
                    p.setVelocity(JutsuProjectile.turn(v.normalize(), spot.subtract(p.position()), 13).normalize().scale(v.length()));
                }
            })
            .onImpact(p -> {
                Vec3 at = p.position();
                ctx.fx("bite", at).dir(p.velocity()).range(96).send();
                ctx.soundAt(at, "katon.enryu_houkou.bite", 1.6F, 0.94F + 0.04F * (i % 4));
                for (LivingEntity t : ctx.enemies(at, 2.3)) {
                    if (Targets.lineOfSight(ctx.level, at, t)) Hit.of(ctx).via(p).share(0.11F).from(at).knockback(0.18).launch(0.08).fire(80).hitstop(2).hitstun(8).apply(t);
                }
                scorch(ctx, at, 1.7, 0.16F);
            }).burstOnExpire().shoot();
        ctx.soundAt(from, "katon.enryu_houkou.bark", 1.7F, 0.95F + 0.03F * (i % 4));
    }

    private static void scorch(JutsuContext ctx, Vec3 at, double r, float chance) {
        Vec3 g = ctx.ground(at, 0.6, 2.2);
        if (g == null || !ctx.level.getFluidState(net.minecraft.core.BlockPos.containing(g.x, g.y - 0.1, g.z)).isEmpty()) return;
        Terrain t = Terrain.by(ctx);
        t.clearPlants(g, r);
        t.surface(g, r, Terrain.SCORCHED);
        t.ignite(g, r, chance);
    }

    @Override
    public void channelEnd(JutsuContext ctx) {
        Dragon d = ctx.data(Dragon.class);
        if (d == null || d.loom == null || d.loom.isRemoved()) return;
        if (ctx.aborted() || !ctx.caster.isAlive() || d.shots < 2) {
            d.loom.finish();
            return;
        }
        d.loom.setParam(GATHERING);
        CutGuard.offer(ctx, GATHER + 36);
        ctx.sound("katon.enryu_houkou.gather", 2F, 1F);
        ctx.later(GATHER, () -> launch(ctx, d));
    }

    private static void launch(JutsuContext ctx, Dragon d) {
        if (d.loom.isRemoved()) return;
        Vec3 from = muzzle(ctx);
        LivingEntity prey = ctx.target(REACH, 16);
        ctx.anim("cast_breath_big");
        ctx.sound("katon.enryu_houkou.launch", 3F, 1F);
        JutsuProjectile.make(ctx, "katon/enryu_houkou/taiga").from(from).aim(ctx.aim(REACH)).speed(1.75F).radius(1.4F).life(30).fade(20).param(d.loom.getId()).homing(5, 30).homingDelay(1).target(prey)
            .onImpact(p -> {
                Vec3 at = p.position(), g = ctx.ground(at, 0.8, 3), o = g == null ? at : g;
                ctx.fx("fall", o).dir(p.velocity()).params(g == null ? 0 : 1).range(160).send();
                ctx.soundAt(at, "katon.enryu_houkou.fall", 3F, 1F);
                // 残心: 噛み砕くのを肩越しに見やり、腕を組む。もう次の動きに入っていれば出さない
                ctx.later(3, () -> {
                    if (!CastManager.isBusy(ctx.caster) && ctx.caster.onGround() && !ctx.caster.swinging) ctx.anim("enryu_zanshin");
                });
                Vec3 on = p.velocity().multiply(1, 0, 1), way = on.lengthSqr() < 1e-4 ? ctx.forward() : on.normalize();
                for (LivingEntity t : ctx.enemies(at, 5.4)) {
                    if (Targets.lineOfSight(ctx.level, at.add(0, 0.6, 0), t)) Hit.of(ctx).via(p).share(0.62F).from(at).dir(Suzaku.away(at, t.position(), way)).knockback(1.5).launch(0.68).fire(140).heavy().apply(t);
                }
                if (g == null) return;
                scorch(ctx, g, 4.6, 0.10F);
                Terrain.by(ctx).lining(Terrain.SCORCHED).debris(26, 0.8F).crater(g, 3.4, 1.8);
            }).burstOnExpire().shoot();
        d.loom.finish();
    }
}
