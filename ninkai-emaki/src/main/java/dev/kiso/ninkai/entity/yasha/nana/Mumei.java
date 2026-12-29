package dev.kiso.ninkai.entity.yasha.nana;

import dev.kiso.ninkai.combat.Defense;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Later;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.melee.MeleeHooks;
import dev.kiso.ninkai.combat.melee.MeleeMove;
import dev.kiso.ninkai.combat.melee.MeleeSwing;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/** 忍刀「名無し」。溜めれば、足元の水鏡に沈み、睨んだ相手の足元から斬り上がる（水面渡り） */
public final class Mumei implements MeleeHooks {
    /** 水鏡が開くまでの溜め・沈んでいる長さ・届く先・斬り上がりの広さ */
    public static final int TAMERU = 9, SHIZUMU = 7;
    public static final double SAKI = 15, HIRO = 2.6;
    private static final Map<LivingEntity, Integer> TAME = new WeakHashMap<>();

    @Override
    public void onCharge(LivingEntity who, int ticks) {
        TAME.put(who, ticks);
        if (ticks != TAMERU) return;
        Fx.on(who, "yasha/nana/mumei_hiraku").range(48).send();
        NkSounds.play(who, "yasha.nana.tomaru", 0.7F, 1.2F);
    }

    /** 沈んだ先に、出られる所。相手が居れば背の側、居なければ見ている方 */
    @Nullable
    private static Vec3 saki(MeleeSwing s, @Nullable LivingEntity t) {
        Vec3 f = Vec3.directionFromRotation(0, s.who.getYRot());
        Vec3[] ko = t == null ? new Vec3[] {s.who.position().add(f.scale(7)), s.who.position().add(f.scale(4.5)), s.who.position().add(f.scale(2.5))}
            : new Vec3[] {t.position().subtract(Vec3.directionFromRotation(0, t.getYRot()).scale(1.3)), t.position().subtract(f.scale(1.3)), t.position().add(f.scale(1.3))};
        for (Vec3 p : ko) {
            double y = Targets.groundY(s.level, p.x, p.y + 1, p.z, 4, 6);
            Vec3 at = new Vec3(p.x, y, p.z);
            if (Math.abs(y - s.who.getY()) < 7 && s.level.noCollision(s.who, s.who.getBoundingBox().move(at.subtract(s.who.position())))) return at;
        }
        return null;
    }

    @Override
    public void onStart(MeleeSwing s) {
        if (s.move.kind != MeleeMove.Kind.CHARGED) return;
        Integer c = TAME.remove(s.who);
        LivingEntity who = s.who;
        LivingEntity t = Targets.inView(who, SAKI, 34);
        Vec3 at = c == null || c < TAMERU ? null : saki(s, t);
        if (at == null) return;
        s.data = Boolean.TRUE;
        Fx.on(who, "yasha/nana/mumei").pos(who.position()).target(at).params(SHIZUMU, (float) HIRO).range(72).send();
        NkSounds.play(who, "yasha.nana.shizumu", 0.8F, 1.15F);
        Defense.add(who, "mumei", SHIZUMU + 6, (me, source, amount) -> Defense.BLOCK);
        float base = (float) who.getAttributeValue(Attributes.ATTACK_DAMAGE);
        Later.run(s.level, SHIZUMU, () -> {
            if (!who.isAlive()) return;
            who.teleportTo(at.x, at.y, at.z);
            who.setDeltaMovement(0, 0.72, 0);
            who.hurtMarked = true;
            who.fallDistance = 0;
            NkSounds.play(who, "yasha.nana.kiriage", 0.9F, 1.1F);
            Set<LivingEntity> hit = new HashSet<>();
            for (LivingEntity e : Targets.cylinder(who, s.level, at.add(0, -0.5, 0), HIRO, 4.5)) if (hit.add(e))
                Hit.by(who).weapon(s.weapon).damage(base * (e == t ? 2.6F : 1.6F)).from(at).style(Hit.Style.SLASH).guardBreak(2).knockback(0.1).launch(0.85).hitstop(4).apply(e);
        });
    }
}
