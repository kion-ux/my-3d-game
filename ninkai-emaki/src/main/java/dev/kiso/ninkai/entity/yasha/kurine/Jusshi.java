package dev.kiso.ninkai.entity.yasha.kurine;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.melee.MeleeHooks;
import dev.kiso.ninkai.combat.melee.MeleeMove;
import dev.kiso.ninkai.combat.melee.MeleeSwing;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/** 繰音の手甲「十指」: 溜めている間、見えている相手へ一人ずつ糸を掛けていく。放つと、掛けた全員をひとところへ手繰り寄せ、吊り上げる */
public final class Jusshi implements MeleeHooks {
    /** 一本掛けるごとの間・指の数だけ掛けられる・糸の届く先 */
    static final int AIDA = 6, YUBI = 5;
    static final double SAKI = 13;

    private static final Map<LivingEntity, List<LivingEntity>> NOW = new WeakHashMap<>();

    @Override
    public void onCharge(LivingEntity who, int ticks) {
        if (ticks == 0) NOW.put(who, new ArrayList<>());
        List<LivingEntity> l = NOW.computeIfAbsent(who, w -> new ArrayList<>());
        l.removeIf(t -> !t.isAlive() || t.distanceTo(who) > SAKI + 4);
        if (ticks < 5 || ticks % AIDA != 0 || l.size() >= YUBI) return;
        LivingEntity best = null;
        for (LivingEntity t : Targets.cone(who, who.getEyePosition(), who.getLookAngle(), SAKI, 38)) {
            if (l.contains(t) || !Targets.lineOfSight(who.level(), who.getEyePosition(), t)) continue;
            if (best == null || t.distanceToSqr(who) < best.distanceToSqr(who)) best = t;
        }
        if (best == null) return;
        l.add(best);
        Fx.on(who, "yasha/kuri/kakeru").target(best).params(l.size()).range(56).send();
        NkSounds.play(who, "yasha.kuri.yubi", 0.8F, 0.9F + 0.08F * l.size());
    }

    @Override
    public void onStart(MeleeSwing s) {
        List<LivingEntity> l = NOW.remove(s.who);
        if (s.move.kind != MeleeMove.Kind.CHARGED || l == null || l.isEmpty()) return;
        s.data = l;
        for (LivingEntity t : l) Fx.on(s.who, "yasha/kuri/taguru").target(t).params(s.hitAt).range(56).send();
    }

    @Override
    public void afterStrike(MeleeSwing s, List<LivingEntity> struck) {
        if (!(s.data instanceof List<?> l)) return;
        Vec3 f = Vec3.directionFromRotation(0, s.who.getYRot()), to = s.who.position().add(f.scale(2.4));
        float base = (float) s.who.getAttributeValue(Attributes.ATTACK_DAMAGE);
        for (Object o : l) {
            if (!(o instanceof LivingEntity t) || !t.isAlive()) continue;
            Vec3 d = to.subtract(t.position());
            // 重い相手ほど、手繰っても動かない（Hit が押しの強さを体の重さで割る）
            Hit.by(s.who).weapon(s.weapon).damage(base * (struck.contains(t) ? 0.8F : 1.6F)).from(s.who.position()).style(Hit.Style.SLASH).knockback(0).pull(to, Math.min(1.5, 0.35 + d.horizontalDistance() * 0.13)).launch(0.42).stagger(14).apply(t);
        }
        NkSounds.play(s.level, to, "yasha.kuri.hajiku", 1, 1);
    }
}
