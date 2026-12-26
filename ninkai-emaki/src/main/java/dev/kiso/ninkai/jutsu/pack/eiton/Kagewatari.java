package dev.kiso.ninkai.jutsu.pack.eiton;

import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.Mobility;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * 影遁・影渡り。
 * 題: 影は水面。沈んだ所と浮かぶ所が、一枚の水でつながっている。
 * 流れ: 足元の影へとぷんと沈む → 敵の背の影が波立つ → まず手が出て縁をつかみ、身を引き上げざまに一太刀。
 * 見せ場: 敵の背後の黒い水面から、腕だけが生えている一枚。
 */
public final class Kagewatari extends Jutsu {
    /** 沈み切る / 向こうの水面が開く / 渡る / 手が出る（体はまだ中） / 斬る / 立つ */
    public static final int SHIZUMU = 6, HIRAKU = 3, WATARU = 7, TE = 8, KIRU = 15, TATSU = 14;

    public Kagewatari(Properties p) {
        super(p);
    }

    @Override
    public boolean canCast(JutsuContext ctx) {
        return ctx.ground(ctx.caster.position(), 0.6, 2.2) != null;
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity who = ctx.caster, foe = ctx.target(24, 14);
        Vec3 from = ctx.groundOr(who.position(), 0.6, 3);
        ctx.fxOn("shizumu").pos(from).send();
        ctx.sound("eiton.kagewatari.shizumu", 1.1F, 1F);
        ctx.anim("kage_shizumu");
        Mobility.root(who, KIRU);
        Mobility.iframes(who, KIRU - 2);
        for (Mob m : ctx.level.getEntitiesOfClass(Mob.class, who.getBoundingBox().inflate(24), m -> m.getTarget() == who)) m.getNavigation().stop();
        Vec3[] to = new Vec3[1];
        ctx.later(HIRAKU, () -> {
            to[0] = foe != null && foe.isAlive() ? senaka(ctx, foe) : null;
            if (to[0] == null) to[0] = ctx.groundOr(ctx.aimGround(20), 1, 6);
            ctx.fx("ukabu", to[0]).entity(who).dir(muki(ctx, to[0], foe)).send();
            ctx.soundAt(to[0], "eiton.kagewatari.namidatsu", 1.2F, 1F);
        });
        ctx.later(WATARU, () -> {
            Vec3 look = muki(ctx, to[0], foe);
            float yaw = (float) (Mth.atan2(-look.x, look.z) * Mth.RAD_TO_DEG);
            if (!Mobility.blink(who, to[0].add(0, 0.02, 0), yaw, foe == null ? who.getXRot() : 8, 0)) {
                // 出る所が塞がれた。元の影から顔を出す
                Mobility.blink(who, from.add(0, 0.02, 0), who.getYRot(), who.getXRot(), 0);
                to[0] = from;
            }
            ctx.anim("kage_deru");
            ctx.soundAt(to[0], "eiton.kagewatari.ukabu", 1.3F, 1F);
            if (foe instanceof Mob m && m.getTarget() == who) m.setTarget(null);
        });
        ctx.later(KIRU, () -> {
            Vec3 f = ctx.forward(), at = who.position();
            ctx.fx("kiru", at.add(0, 1.0, 0)).entity(who).dir(f).send();
            ctx.sound("eiton.kagewatari.kiru", 1.1F, 1F);
            for (LivingEntity t : ctx.enemiesInCone(at.add(0, 0.9, 0), f, 3.4, 65)) {
                boolean ura = t == foe && Vec3.directionFromRotation(0, t.yBodyRot).dot(f) > 0.2;
                Hit.of(ctx).share(ura ? 1.15F : 0.8F).dir(f).slash().knockback(0.4).launch(0.2).apply(t);
                if (ura) CombatState.hitstun(t, 10);
            }
        });
    }

    private static Vec3 muki(JutsuContext ctx, Vec3 at, @Nullable LivingEntity foe) {
        Vec3 d = foe == null || !foe.isAlive() ? ctx.forward() : foe.position().subtract(at).multiply(1, 0, 1);
        return d.lengthSqr() < 1e-4 ? ctx.forward() : d.normalize();
    }

    /** 敵の背の影。塞がっていれば斜め後ろ、横の順 */
    @Nullable
    private static Vec3 senaka(JutsuContext ctx, LivingEntity t) {
        Vec3 back = Vec3.directionFromRotation(0, t.yBodyRot).scale(-1);
        double r = 1.7 + Math.max(0, t.getBbWidth() - 0.6) * 0.7;
        for (int a : new int[] {0, 30, -30, 60, -60, 95, -95, 140, -140}) {
            Vec3 p = ctx.ground(t.position().add(back.yRot(a * Mth.DEG_TO_RAD).scale(r)), 1.2, 3);
            if (p == null || !ctx.level.noCollision(ctx.caster, ctx.caster.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(p.add(0, 0.05, 0)))) continue;
            if (Targets.clear(ctx.level, p.add(0, 1.2, 0), Targets.center(t), t)) return p;
        }
        return null;
    }
}
