package dev.kiso.ninkai.combat;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.clash.Defend;
import dev.kiso.ninkai.combat.clash.ExchangeBrain;
import dev.kiso.ninkai.combat.clash.Midare;
import dev.kiso.ninkai.combat.clash.Nagashi;
import dev.kiso.ninkai.combat.melee.Melee;
import dev.kiso.ninkai.combat.melee.MeleeStyles;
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
 * 受けと弾き（サーバー側）。押した直後の4tick（対人は3）は弾き、押している間は受ける。受けるほど「乱れ」（{@link Midare}）が溜まる。
 * プレイヤーにもNPCにも同じ規則で使える: {@code Guard.set(npc, true)}。間のある打ち合いをさせるなら {@code clash.ExchangeBrain}。
 */
public final class Guard {
    public enum Result {
        NONE,
        /** 受けた。ダメージは25%だけ通る */
        BLOCKED,
        /** 弾いた。ダメージは無く、相手の得物が跳ね返る */
        PARRIED,
        /** 受けきれずに構えが崩れた */
        BROKEN;

        public boolean stops() {
            return this == BLOCKED || this == PARRIED;
        }
    }

    /** 弾きが間に合う長さ */
    public static final int PARRY_WINDOW = Defend.WINDOW;
    /** 受けた時に通る割合 */
    static final float THROUGH = 0.25F;
    private static final double FRONT = Math.cos(Math.toRadians(75));
    private static final Map<ServerLevel, List<LivingEntity>> ACTIVE = WorldLeftovers.track(new WeakHashMap<>());

    private Guard() {}

    public static void set(LivingEntity who, boolean on) {
        if (!(who.level() instanceof ServerLevel level)) return;
        CombatState s = CombatState.of(who);
        s.guardWish = s.guardAgain = false;
        if (on == s.guarding) return;
        int now = who.tickCount;
        boolean blade = MeleeStyles.of(who).armed;
        if (on) {
            if (CombatState.incapacitated(who) || who.isSpectator() || !who.isAlive()) return;
            s.guarding = true;
            s.guardSince = now;
            s.guardWindow = Defend.press(who);
            if (who instanceof Player p) p.setSprinting(false);
            s.guardClip = clip(who, blade);
            NkAnim.play(who, s.guardClip);
            NkSounds.play(who, blade ? "hajiki.kamae" : "taijutsu.guard_raise", 0.4F, 1F);
            List<LivingEntity> list = ACTIVE.computeIfAbsent(level, k -> new ArrayList<>());
            if (!list.contains(who)) list.add(who);
        } else {
            s.guarding = false;
            s.guardReleased = now;
            NkAnim.stop(who, s.guardClip);
        }
        CombatState.sync(who);
    }

    /** 受けの姿。刀は構えごと */
    private static String clip(LivingEntity who, boolean blade) {
        dev.kiso.ninkai.combat.melee.MeleeStyle style = MeleeStyles.of(who);
        dev.kiso.ninkai.combat.melee.Kamae k = dev.kiso.ninkai.combat.melee.Kamae.now(who, style);
        return k.fits(style) ? k.guard : blade ? "guard_yaiba" : "guard";
    }

    /** 動作の途中で押された。終わりしだい構える（離せば取り消し） */
    static void wish(LivingEntity who) {
        if (!(who.level() instanceof ServerLevel level)) return;
        CombatState.of(who).guardWish = true;
        List<LivingEntity> list = ACTIVE.computeIfAbsent(level, k -> new ArrayList<>());
        if (!list.contains(who)) list.add(who);
    }

    static void unwish(LivingEntity who) {
        CombatState s = CombatState.get(who);
        if (s != null) s.guardWish = false;
    }

    /** 攻めに出るので構えを捨てる。弾きの受付も閉じる */
    public static void lower(LivingEntity who) {
        CombatState s = CombatState.get(who);
        if (s == null) return;
        if (s.guarding) {
            set(who, false);
            // 押したままなら、斬り終えてまた構える（弾きの受付は開かない）
            if (who instanceof Player && who.level() instanceof ServerLevel) {
                wish(who);
                s.guardAgain = true;
            }
        }
        s.guardWindow = 0;
    }

    /** 弾きが成立する瞬間か。すぐに離しても、受付の間は弾ける */
    public static boolean parrying(LivingEntity who) {
        CombatState s = CombatState.get(who);
        return s != null && who.tickCount - s.guardSince < s.guardWindow && !CombatState.incapacitated(who);
    }

    static void tick(ServerLevel level) {
        List<LivingEntity> list = ACTIVE.get(level);
        if (list == null || list.isEmpty()) return;
        for (int i = list.size() - 1; i >= 0; i--) {
            LivingEntity who = list.get(i);
            CombatState s = CombatState.get(who);
            if (s == null || !s.guarding && !s.guardWish || who.isRemoved()) {
                list.remove(i);
            } else if (!who.isAlive() || CombatState.incapacitated(who)) {
                if (s.guarding) set(who, false);
            } else if (s.guardWish && !Melee.busy(who)) {
                boolean again = s.guardAgain;
                set(who, true);
                if (again) s.guardWindow = 0;
            }
        }
    }

    static Result intercept(LivingEntity who, DamageSource source, float amount) {
        CombatState s = CombatState.get(who);
        boolean holding = s != null && s.guarding, pressed = parrying(who);
        if (!holding && !pressed && ExchangeBrain.get(who) == null || who.level().isClientSide) return Result.NONE;
        NkDamage.Source nk = source instanceof NkDamage.Source n ? n : null;
        if (nk == null ? source.is(DamageTypeTags.BYPASSES_SHIELD) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) : nk.unblockable) return Result.NONE;
        Vec3 from = source.getSourcePosition();
        if (from == null || source.getEntity() == null && source.getDirectEntity() == null) return Result.NONE;
        Vec3 to = new Vec3(from.x - who.getX(), 0, from.z - who.getZ()), look = Vec3.directionFromRotation(0, who.getYRot());
        to = to.lengthSqr() > 0.01 ? to.normalize() : look;
        if (to.dot(look) < FRONT) return Result.NONE;
        Vec3 spot = who.position().add(0, who.getBbHeight() * 0.65, 0).add(to.scale(who.getBbWidth() * 0.5 + 0.35));
        if (holding && !pressed && Nagashi.turn((ServerLevel) who.level(), who, source, to, Defend.strong(nk))) {
            Nagashi.ready(who, 4);
            if (nk != null) nk.guard = Result.PARRIED;
            return Result.PARRIED;
        }
        Result r = Defend.judge(who, source, amount, pressed, s == null ? 99 : who.tickCount - s.guardSince, holding, nk == null ? 1F : nk.guardDamage, Defend.strong(nk), to, spot);
        if (r.stops() && who instanceof Player) Nagashi.ready(who, r == Result.PARRIED ? 4 : 0);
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
