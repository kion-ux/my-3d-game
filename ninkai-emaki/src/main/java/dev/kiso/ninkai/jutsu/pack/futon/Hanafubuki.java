package dev.kiso.ninkai.jutsu.pack.futon;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuEntity;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;

/**
 * 風遁・花吹雪: 桜の花びらに包まれて2秒のあいだ姿を消し、花びらの奔流となって敵を切り裂く。
 * 隠れている間に左クリック（追撃）で、好きな時に早く放てる。
 */
public final class Hanafubuki extends Jutsu {
    /** 花に隠れていられる長さ */
    public static final int HIDE = 40;
    private static final double NOTICE = 2.2;
    /** いま咲いている花の渦（サーバー側だけ） */
    private static final List<JutsuZone> VEILS = new ArrayList<>();

    public Hanafubuki(Properties p) {
        super(p);
        NeoForge.EVENT_BUS.addListener(LivingChangeTargetEvent.class, Hanafubuki::blind);
    }

    private static final class Veil {
        @Nullable JutsuZone zone;
        boolean open;
    }

    @Override
    public FollowUp followUp() {
        return new FollowUp("jutsu.ninkai.futon.hanafubuki.follow", 8, HIDE - 10, Hanafubuki::release);
    }

    @Override
    public void execute(JutsuContext ctx) {
        Veil v = ctx.data(Veil.class, Veil::new);
        VEILS.removeIf(JutsuEntity::isRemoved);
        v.zone = JutsuZone.make(ctx, "futon/hanafubuki/veil").cylinder(2.5F, 3.2F).grow(0.4F, 6).life(HIDE + 4).fade(56).attach(ctx.caster).every(9).onTick(Hanafubuki::veil)
            .onHit((z, t) -> {
                z.hit().share(0.08F).slash().knockback(0.25).hitstop(0).apply(t);
                ctx.soundAt(Targets.center(t), "futon.hanafubuki.cut", 0.6F, 1.1F);
            }).place();
        VEILS.add(v.zone);
        ctx.sound("futon.hanafubuki.veil", 1.1F, 1F);
        ctx.later(3, () -> Terrain.by(ctx).clearPlants(ctx.caster.position(), 1.6));
        ctx.later(HIDE, () -> release(ctx));
    }

    private static void veil(JutsuZone z) {
        if (z.age() < 4 || z.age() % 4 != 0) return;
        LivingEntity who = z.owner();
        if (who == null) return;
        for (Mob m : who.level().getEntitiesOfClass(Mob.class, who.getBoundingBox().inflate(24), m -> m.getTarget() == who)) {
            if (!hidden(m, who)) continue;
            m.setTarget(null);
            m.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
            m.setAggressive(false);
        }
    }

    private static boolean hidden(LivingEntity seer, LivingEntity t) {
        for (JutsuZone z : VEILS) if (!z.isRemoved() && !z.ending() && z.age() > 3 && z.owner() == t) return seer.distanceTo(t) > NOTICE * (Boss.is(seer) ? 2.5 : 1);
        return false;
    }

    private static void blind(LivingChangeTargetEvent e) {
        if (VEILS.isEmpty() || e.getEntity().level().isClientSide) return;
        LivingEntity t = e.getNewAboutToBeSetTarget();
        if (t != null && hidden(e.getEntity(), t)) e.setNewAboutToBeSetTarget(null);
    }

    /** 渦が五弁の花となって開き、花芯から奔流が走る */
    private static void release(JutsuContext ctx) {
        Veil v = ctx.data(Veil.class);
        if (v == null || v.open || v.zone == null) return;
        v.open = true;
        ctx.closeFollowUp();
        v.zone.finish();
        ctx.anim("cast_double_palm");
        ctx.sound("futon.hanafubuki.launch", 1.3F, 1F);
        ctx.later(3, () -> {
            Vec3 from = ctx.hands();
            JutsuProjectile.make(ctx, "futon/hanafubuki/stream").from(from).speed(1.25F).radius(1.15F).pierce(12).homing(3.5F, 9).range(24).life(17).fade(70)
                .onHitEntity((p, t) -> tear(ctx, p, t)).onImpact(p -> ctx.soundAt(p.position(), "futon.hanafubuki.scatter", 1.1F, 1F)).burstOnExpire().shoot();
        });
    }

    /** 先頭が触れてから、続く花びらが次々に切り、最後に花となって弾ける */
    private static void tear(JutsuContext ctx, JutsuProjectile p, LivingEntity t) {
        Vec3 way = p.getDeltaMovement().normalize();
        p.hit().share(0.30F).slash().dir(way).knockback(0.35).launch(0.12).hitstun(8).apply(t);
        ctx.soundAt(Targets.center(t), "futon.hanafubuki.cut", 1F, 1F);
        ctx.every(3, 2, i -> {
            if (t.isAlive() && i > 0) Hit.of(ctx).via(p).share(0.12F).slash().hitstop(0).dir(way).knockback(0.15).apply(t);
        });
        ctx.later(6, () -> {
            if (!t.isAlive()) return;
            Vec3 at = Targets.center(t);
            ctx.fx("bloom", at).dir(way).scale(Math.max(0.8F, t.getBbHeight() / 1.9F)).send();
            ctx.soundAt(at, "futon.hanafubuki.bloom", 1F, 1F);
            Hit.of(ctx).via(p).share(0.34F).dir(way).knockback(0.9).launch(0.34).apply(t);
        });
    }
}
