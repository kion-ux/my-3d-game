package dev.kiso.ninkai.entity.yasha.daishou;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Later;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.melee.MeleeHooks;
import dev.kiso.ninkai.combat.melee.MeleeMove;
import dev.kiso.ninkai.combat.melee.MeleeSwing;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 撞木の大槌「百八」。溜めている間、足の裏へ鼓動が伝わる。溜め打ちは地を鳴らし、輪が広がる。
 * 鼓動に合わせて放つと、鐘がもう一度応えて、二つ目の大きな輪が続く。
 */
public final class Hyakuhachi implements MeleeHooks {
    /** 鼓動の間 */
    static final int KODOU = 14;
    static final double WA = 5, FUTATSU = 8;

    private static final Map<LivingEntity, Integer> HELD = new WeakHashMap<>();

    @Override
    public void onCharge(LivingEntity who, int ticks) {
        HELD.put(who, ticks);
        if (ticks < 6 || ticks % KODOU != 0) return;
        Fx.on(who, "yasha/dai/kodou").pos(who.position()).range(40).send();
        NkSounds.play(who, "yasha.dai.kodou", 0.8F, 1);
    }

    @Override
    public void onStart(MeleeSwing s) {
        Integer t = HELD.remove(s.who);
        if (s.move.kind != MeleeMove.Kind.CHARGED || t == null) return;
        int off = Math.floorMod(t, KODOU);
        if (t >= KODOU - 3 && (off <= 4 || off >= KODOU - 3)) s.data = Boolean.TRUE;
    }

    @Override
    public void prepare(MeleeSwing s, LivingEntity target, Hit hit) {
        hit.guardBreak(s.move.isFinisher() ? 3F : 2F);
    }

    @Override
    public void afterStrike(MeleeSwing s, List<LivingEntity> struck) {
        if (s.move.kind != MeleeMove.Kind.CHARGED || !s.who.onGround()) return;
        Vec3 at = s.who.position().add(Vec3.directionFromRotation(0, s.who.getYRot()).scale(1.6));
        float base = (float) s.who.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        boolean two = s.data == Boolean.TRUE;
        wave(s, at, WA, base * 0.9F, false, struck);
        if (two) Later.run(s.level, 7, () -> {
            if (s.who.isAlive()) wave(s, at, FUTATSU, base * 1.3F, true, List.of());
        });
    }

    private static void wave(MeleeSwing s, Vec3 at, double r, float damage, boolean second, List<LivingEntity> struck) {
        Fx.on(s.who, "yasha/dai/hibiki").pos(at).params((float) r, second ? 1 : 0).range(72).send();
        NkSounds.play(s.level, at, second ? "yasha.dai.tsuku_ue" : "yasha.dai.tsuku", second ? 1 : 0.8F, second ? 0.9F : 1.1F, 0);
        for (LivingEntity t : Targets.cylinder(s.who, s.level, at.add(0, -1.5, 0), r, 4)) {
            if (struck.contains(t) || !t.onGround()) continue;
            Hit.by(s.who).weapon(s.weapon).damage(damage).from(at).style(Hit.Style.HEAVY).knockback(second ? 0.9 : 0.5).launch(second ? 0.5 : 0.36).apply(t);
        }
    }
}
