package dev.kiso.ninkai.jutsu.pack.katon;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 火遁・火縄回し: 押している間、火のついた縄を両手で回す。光の輪は体の左右(0-) → 八の字(17-) → 前で交差(33-) と変わり、
 * 触れた敵を焼き、飛んでくる矢や小さな術を払う。放すと二本を続けて前へ打ち出し、当たった相手に巻きついて燃え上がる。
 */
public final class Hinawa extends Jutsu {
    /** 縄が袖から落ちきる / 八の字へ / 前の交差へ */
    public static final int OTO = 3, HACHI = 17, KOUSA = 33;
    private static final double REACH = 2.7;

    public Hinawa(Properties p) {
        super(p);
    }

    private static final class Wa {
        int ticks;
        final Set<Integer> haratta = new HashSet<>();
    }

    @Override
    public void channelStart(JutsuContext ctx) {
        ctx.data(Wa.class, Wa::new);
        ctx.fxOn("mawasu").range(64).send();
        ctx.sound("katon.hinawa.otosu", 1F, 1F);
    }

    @Override
    public void channelTick(JutsuContext ctx) {
        Wa w = ctx.data(Wa.class);
        if (w == null || ++w.ticks < OTO + 1) return;
        Vec3 c = ctx.center();
        if (w.ticks % 2 == 0) {
            for (LivingEntity e : ctx.enemies(c, REACH)) {
                Vec3 out = Targets.center(e).subtract(c).multiply(1, 0, 1);
                Hit.of(ctx).share(0.12F).from(c).dir(out.lengthSqr() < 1e-4 ? ctx.forward() : out.normalize()).knockback(0.16).fire(40).every("hinawa", 9).apply(e);
            }
        }
        for (Entity o : ctx.level.getEntities(ctx.caster, new AABB(c, c).inflate(REACH + 1.2), o -> o instanceof Projectile || o instanceof JutsuProjectile)) harau(ctx, w, o, c);
    }

    /** 輪が、入ってくる物を外へ弾く */
    private static void harau(JutsuContext ctx, Wa w, Entity o, Vec3 c) {
        Vec3 n = o.position().subtract(c), v = o.getDeltaMovement();
        if (n.lengthSqr() < 1e-4 || v.lengthSqr() < 0.01 || v.dot(n) > 0 || w.haratta.contains(o.getId())) return;
        // 次の一歩で届く物だけ
        if (Math.sqrt(n.lengthSqr()) - v.length() > REACH) return;
        n = n.normalize();
        Vec3 back = v.subtract(n.scale(2 * v.dot(n))).scale(0.75).add(0, 0.12, 0);
        if (o instanceof JutsuProjectile p) {
            LivingEntity who = p.owner();
            if (who == null || !ctx.isEnemy(who) || p.radius() >= 0.75F) return;
            p.deflect(ctx.caster, back);
        } else if (o instanceof Projectile p) {
            if (p.getOwner() == ctx.caster || p.onGround()) return;
            p.setDeltaMovement(back);
            p.setOwner(ctx.caster);
            p.hurtMarked = true;
        }
        w.haratta.add(o.getId());
        ctx.fx("haji", o.position()).dir(n).range(48).send();
        ctx.soundAt(o.position(), "katon.hinawa.haji", 1F, 0.95F + ctx.random.nextFloat() * 0.1F);
    }

    @Override
    public void channelEnd(JutsuContext ctx) {
        Wa w = ctx.data(Wa.class);
        boolean go = w != null && w.ticks > OTO + 2 && !ctx.aborted() && ctx.caster.isAlive();
        ctx.fxOn("hanasu").params(go ? 1 : 0).range(64).send();
        if (!go) return;
        LivingEntity t = ctx.target(14, 12);
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? 1 : -1;
            ctx.later(1 + 3 * i, () -> {
                if (!ctx.caster.isAlive()) return;
                Vec3 from = ctx.eye().add(ctx.right().scale(0.45 * side)).add(ctx.look().scale(0.7)).add(0, -0.35, 0);
                Vec3 to = t != null && t.isAlive() ? Targets.center(t) : ctx.eye().add(ctx.look().scale(13));
                ctx.sound("katon.hinawa.utsu", 1.2F, side > 0 ? 1F : 1.08F);
                JutsuProjectile.make(ctx, "katon/hinawa/nawa").from(from).direction(to.subtract(from).normalize()).speed(1.25F).radius(0.42F).life(11).param(side)
                    .onHitEntity((p, e) -> {
                        if (!Hit.of(ctx).share(0.30F).from(p.position()).dir(p.velocity().normalize()).knockback(0.25).fire(60).noCombo().apply(e).landed()) return;
                        ctx.fxOn(e, "maku").params(side).range(64).send();
                        ctx.soundAt(Targets.center(e), "katon.hinawa.maku", 1.1F, 1F);
                    }).shoot();
            });
        }
    }
}
