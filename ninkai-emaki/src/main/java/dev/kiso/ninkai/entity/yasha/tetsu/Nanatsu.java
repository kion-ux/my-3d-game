package dev.kiso.ninkai.entity.yasha.tetsu;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Later;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.melee.MeleeHooks;
import dev.kiso.ninkai.combat.melee.MeleeMove;
import dev.kiso.ninkai.combat.melee.MeleeSwing;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 笈の「七つ道具」。一打ごとに、背から別の得物を抜く。
 * 薙刀で払い、鉞で割り、槍で突き、鎖で手繰り、刺股で押し、金砕棒で叩き潰す。溜めれば、千代の強弓を引く。
 */
public final class Nanatsu implements MeleeHooks {
    /** 溜めの段が上がる時・矢の大きさ・傷 */
    public static final int[] DAN = {7, 20, 36};
    public static final float[] FUTOSA = {0.5F, 0.75F, 1.1F}, KIZU = {1.3F, 2.0F, 3.0F};
    /** 矢の速さ（1 tick）と、飛ぶ間 */
    public static final double HAYASA = 4.4;
    public static final int TOBU = 11;

    private static final Map<LivingEntity, Integer> HELD = new WeakHashMap<>();
    private static final String[][] DORE = {
        {"yari_2", "yari_air2", "nagi_4"}, {"oomono_2", "oomono_slam", "oomono_1"}, {"yari_1", "yari_dash", "yari_f2"}, {"kusari_3", "kusari_air1", "kusari_2"}, {"yari_f1", "yari_age"}, {"oomono_3"}, {"nanatsu_tame", "nanatsu_tame_hold"}};

    /** 人の動きの名から、手にしている道具。どれでもなければ null */
    @Nullable
    public static Dougu by(String anim) {
        for (int i = 0; i < DORE.length; i++) for (String s : DORE[i]) if (s.equals(anim)) return Dougu.at(i);
        return null;
    }

    /** 道具の目印になる動きの名（見せる側が、流れている物を探す） */
    public static String[] ugoki(Dougu d) {
        return DORE[d.ordinal()];
    }

    @Override
    public void onCharge(LivingEntity who, int ticks) {
        if (ticks == 0) HELD.remove(who);
        if (ticks == 2) NkSounds.play(who, "yasha.tetsu.shiboru", 0.8F, 1.1F);
        for (int i = 0; i < DAN.length; i++) if (ticks == DAN[i]) {
            HELD.put(who, i);
            Fx.on(who, "yasha/tetsu/nana_tame").params(i).range(48).send();
            NkSounds.play(who, "yasha.tetsu.tsuru", 0.35F + 0.12F * i, 1.3F - 0.16F * i);
        }
    }

    @Override
    public void onStart(MeleeSwing s) {
        Integer d = HELD.remove(s.who);
        s.data = s.move.kind == MeleeMove.Kind.CHARGED ? (d == null ? 0 : d) : null;
        if (s.data == null) NkSounds.play(s.who, "yasha.tetsu.nuku", 0.35F, 1.2F);
    }

    @Override
    public void prepare(MeleeSwing s, LivingEntity target, Hit hit) {
        Dougu d = by(s.move.anim);
        if (d == null) return;
        Vec3 f = Vec3.directionFromRotation(0, s.who.getYRot());
        switch (d) {
            case MASAKARI -> hit.style(Hit.Style.HEAVY).guardBreak(1.8F);
            case YARI -> hit.effect(NkEffects.BLEED, 60);
            case KUSARI -> hit.sound("buki.hit_fundou").pull(s.who.position().add(f.scale(1.8)), 0.55).hitstun(8);
            case SASUMATA -> hit.style(Hit.Style.LIGHT).push(f.scale(0.9).add(0, 0.12, 0)).hitstun(8);
            case KANABOU -> hit.style(Hit.Style.HEAVY).sound("buki.hit_kanabou").guardBreak(3F);
            default -> { }
        }
    }

    @Override
    public void onStrike(MeleeSwing s) {
        if (!(s.data instanceof Integer d)) return;
        LivingEntity who = s.who;
        float base = (float) who.getAttributeValue(Attributes.ATTACK_DAMAGE);
        Vec3 f = who.getLookAngle(), from = who.getEyePosition().add(0, -0.2, 0).add(f.scale(0.8));
        double L = HAYASA * TOBU;
        BlockHitResult wall = s.level.clip(new ClipContext(from, from.add(f.scale(L)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who));
        double far = wall.getType() == HitResult.Type.MISS ? L : wall.getLocation().distanceTo(from);
        boolean kabe = far < L - 0.01;
        Fx.at(s.level, "yasha/tetsu/nana_ya", from).entity(who).dir(f).params(d, (float) far, kabe ? 1 : 0).range(96).send();
        NkSounds.play(who, "yasha.tetsu.hanatsu", 0.9F, 1.15F - 0.12F * d);
        if (!s.who.onGround()) who.push(-f.x * 0.25, 0.1, -f.z * 0.25);
        Set<LivingEntity> hit = new HashSet<>();
        Later.repeat(s.level, 0, i -> {
            if (!who.isAlive()) return false;
            double a = i * HAYASA, b = Math.min(far, a + HAYASA);
            if (a > far) return false;
            for (LivingEntity t : Targets.capsule(who, s.level, from.add(f.scale(a)), from.add(f.scale(b)), FUTOSA[d])) if (hit.add(t)) {
                Hit.by(who).weapon(s.weapon).damage(base * KIZU[d]).dir(f).style(Hit.Style.HEAVY).guardBreak(1.5F + d).knockback(0.5 + 0.35 * d).launch(0.12).apply(t);
                // 三段目は、壁まで連れてゆく
                if (d == 2 && t.isAlive() && t.getBbHeight() < 3) t.setDeltaMovement(f.scale(1.9).add(0, 0.1, 0));
                t.hurtMarked = true;
            }
            if (b < far) return true;
            if (kabe) {
                Vec3 at = from.add(f.scale(far));
                NkSounds.play(s.level, at, "yasha.tetsu.ita", 0.9F, 0.9F);
                if (d == 2) Later.run(s.level, 3, () -> {
                    for (LivingEntity t : hit) if (t.isAlive() && t.position().distanceToSqr(at) < 16) {
                        t.setDeltaMovement(Vec3.ZERO);
                        NkEffects.apply(t, NkEffects.BOUND, 50, who);
                    }
                });
            }
            return false;
        });
    }

    @Override
    public void afterStrike(MeleeSwing s, List<LivingEntity> struck) {
        Dougu d = by(s.move.anim);
        if (d == Dougu.KANABOU) Fx.on(s.who, "yasha/tetsu/nana_shime").pos(s.point(0.9)).range(48).send();
        else if (d == Dougu.KUSARI && !struck.isEmpty()) NkSounds.play(s.who, "yasha.tetsu.kusari_mawasu", 0.4F, 1.2F);
    }
}
