package dev.kiso.ninkai.combat;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

/**
 * 受けと弾き（サーバー側）。正面から来る攻撃を、押している間はスタミナで受け、押した直後の6tickは弾き返す。
 * プレイヤーにもNPCにも同じ規則で使える: {@code Guard.set(npc, true)}
 */
public final class Guard {
    public enum Result {
        NONE,
        /** 受けた。ダメージは2割だけ通る */
        BLOCKED,
        /** 弾いた。ダメージは無く、相手の体勢が崩れる */
        PARRIED,
        /** 受けきれずに崩された */
        BROKEN;

        public boolean stops() {
            return this == BLOCKED || this == PARRIED;
        }
    }

    public static final int PARRY_WINDOW = 6;
    private static final int PARRY_COOLDOWN = 9;
    private static final double FRONT = Math.cos(Math.toRadians(75));
    /** 構えを保つための毎秒のスタミナ */
    private static final float DRAIN_PER_SECOND = 5F;
    private static final Map<ServerLevel, List<LivingEntity>> ACTIVE = new WeakHashMap<>();

    private Guard() {}

    public static void set(LivingEntity who, boolean on) {
        if (!(who.level() instanceof ServerLevel level)) return;
        CombatState s = CombatState.of(who);
        if (on == s.guarding) return;
        int now = who.tickCount;
        if (on) {
            if (CombatState.incapacitated(who) || who.isSpectator() || !who.isAlive()) return;
            s.guarding = true;
            // 連打で弾き続けられないよう、離してすぐの構え直しは「受け」だけになる
            s.guardSince = now - s.guardReleased < PARRY_COOLDOWN ? now - PARRY_WINDOW - 1 : now;
            if (who instanceof Player p) p.setSprinting(false);
            NkAnim.play(who, "guard");
            NkSounds.play(who, "taijutsu.guard_raise", 0.5F, 1F);
            List<LivingEntity> list = ACTIVE.computeIfAbsent(level, k -> new ArrayList<>());
            if (!list.contains(who)) list.add(who);
        } else {
            s.guarding = false;
            s.guardReleased = now;
            NkAnim.stop(who, "guard");
        }
        CombatState.sync(who);
    }

    /** 弾きが成立する瞬間か */
    public static boolean parrying(LivingEntity who) {
        CombatState s = CombatState.get(who);
        return s != null && s.guarding && who.tickCount - s.guardSince < PARRY_WINDOW;
    }

    static void tick(ServerLevel level) {
        List<LivingEntity> list = ACTIVE.get(level);
        if (list == null || list.isEmpty()) return;
        for (int i = list.size() - 1; i >= 0; i--) {
            LivingEntity who = list.get(i);
            CombatState s = CombatState.get(who);
            if (s == null || !s.guarding || who.isRemoved()) {
                list.remove(i);
            } else if (!who.isAlive() || CombatState.incapacitated(who) || !spend(who, s, DRAIN_PER_SECOND / 20F)) {
                set(who, false);
            }
        }
    }

    /** NPCのスタミナは持っていないので、受けた量だけを別に数える */
    private static boolean spend(LivingEntity who, CombatState s, float amount) {
        if (who instanceof Player) return NinjaLogic.spendStamina(who, amount);
        long now = who.level().getGameTime();
        if (now % 20 == 0) s.guardStamina = Math.min(60F, s.guardStamina + 3F);
        if (s.guardStamina < amount) return false;
        s.guardStamina -= amount;
        return true;
    }

    static Result intercept(LivingEntity who, DamageSource source, float amount) {
        CombatState s = CombatState.get(who);
        if (s == null || !s.guarding || !(who.level() instanceof ServerLevel level)) return Result.NONE;
        NkDamage.Source nk = source instanceof NkDamage.Source n ? n : null;
        if (nk == null ? source.is(DamageTypeTags.BYPASSES_SHIELD) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) : nk.unblockable) return Result.NONE;
        Vec3 from = source.getSourcePosition();
        if (from == null || source.getEntity() == null && source.getDirectEntity() == null) return Result.NONE;
        Vec3 to = new Vec3(from.x - who.getX(), 0, from.z - who.getZ());
        Vec3 look = Vec3.directionFromRotation(0, who.getYRot());
        if (to.lengthSqr() > 0.01 && to.normalize().dot(look) < FRONT) return Result.NONE;

        Vec3 spot = who.position().add(0, who.getBbHeight() * 0.65, 0).add(to.lengthSqr() > 0.01 ? to.normalize().scale(who.getBbWidth() * 0.5 + 0.35) : look.scale(0.5));
        Entity direct = source.getDirectEntity();
        Result r;
        if (parrying(who)) {
            r = Result.PARRIED;
            NkAnim.play(who, "parry");
            Fx.at(level, "core/parry", spot).dir(to.lengthSqr() > 0.01 ? to.normalize() : look).entity(who).scale(1F).send();
            NkSounds.play(level, spot, "taijutsu.parry", 1F, 1F, 0.05F);
            NinjaLogic.spendStamina(who, -15F);
            s.guardSince = who.tickCount; // 続けざまの攻撃も弾けるように受付を延ばす
            if (direct instanceof dev.kiso.ninkai.combat.entity.JutsuProjectile || direct instanceof Projectile) {
                reflect(direct, who);
            } else if (source.getEntity() instanceof LivingEntity foe && direct == foe && foe.distanceToSqr(who) < 36) {
                NkEffects.apply(foe, NkEffects.STAGGER, 28, who);
                HitStop.apply(level, 5, foe, who);
                HitStop.launch(level, foe, foe.position().subtract(who.position()).multiply(1, 0, 1).normalize().scale(0.45).add(0, 0.15, 0), 5);
            }
        } else {
            float cost = (3F + amount * 1.6F) * (nk == null ? 1F : nk.guardDamage);
            if (spend(who, s, cost)) {
                r = Result.BLOCKED;
                Fx.at(level, "core/guard", spot).dir(to.lengthSqr() > 0.01 ? to.normalize() : look).entity(who).scale(1F).params(amount).send();
                NkSounds.play(level, spot, "taijutsu.guard", 0.9F, 1F, 0.08F);
                HitStop.apply(level, 2, who);
            } else {
                r = Result.BROKEN;
                set(who, false);
                NkEffects.apply(who, NkEffects.STAGGER, 30, source.getEntity());
                NkAnim.play(who, "stagger");
                Fx.at(level, "core/guard_break", spot).dir(look).entity(who).scale(1.2F).send();
                NkSounds.play(level, spot, "taijutsu.guard_break", 1F, 1F);
            }
        }
        if (nk != null) nk.guard = r;
        return r;
    }

    /** 飛び道具を by の狙う先へ打ち返す。バニラの矢や火の玉、術の弾のどちらにも使える */
    public static void reflect(Entity projectile, LivingEntity by) {
        Vec3 dir = dev.kiso.ninkai.ninja.Aim.direction(by, 48);
        double speed = Math.max(0.8, projectile.getDeltaMovement().length());
        if (projectile instanceof dev.kiso.ninkai.combat.entity.JutsuProjectile j) {
            j.deflect(by, dir.scale(speed));
        } else if (projectile instanceof Projectile p) {
            p.setOwner(by);
            p.setDeltaMovement(dir.scale(speed));
            p.hasImpulse = true;
            p.hurtMarked = true;
        }
    }
}
