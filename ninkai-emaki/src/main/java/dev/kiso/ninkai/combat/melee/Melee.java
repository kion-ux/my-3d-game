package dev.kiso.ninkai.combat.melee;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.CombatConfig;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.Guard;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.HitStop;
import dev.kiso.ninkai.combat.Later;
import dev.kiso.ninkai.combat.clash.Kimete;
import dev.kiso.ninkai.combat.clash.Midare;
import dev.kiso.ninkai.combat.NkDamage;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.ninja.Aim;
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.ninja.NinjaStat;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 体術と武器の連撃（サーバー側の状態機械）。プレイヤーもNPCも {@link #press} を呼ぶだけで、
 * 状況（地上/空中/走り込み/しゃがみ）と持ち物から次の1手が決まる。
 *
 * <pre>
 * 地上: 4連撃（最後は吹き飛ばし）      しゃがみ+攻撃: 打ち上げ → そのまま攻撃で追いかけて空中3連
 * 走り込み: 飛び蹴り/抜き打ち            空中でしゃがみ+攻撃、または空中3手目: 叩き落とし
 * </pre>
 */
public final class Melee {
    private static final Map<LivingEntity, Melee> ACTIVE = new WeakHashMap<>();
    /** 打ち上げが当たってから、跳んで追いかけられる時間 */
    private static final int FOLLOW_WINDOW = 18;

    private final LivingEntity who;
    @Nullable private Move move;
    private WeaponSet set = WeaponSet.FISTS;
    private int t;
    private int hitAt, chainAt, endAt;
    private int step, airStep;
    /** 連撃が途切れるまでの残り */
    private int memory;
    private boolean buffered, bufferedSneak;
    private boolean tired;
    @Nullable private LivingEntity focus;
    @Nullable private LivingEntity launched;
    private int followWindow;

    private Melee(LivingEntity who) {
        this.who = who;
    }

    // ------------------------------------------------------------ 入力

    /**
     * 攻撃ボタン。動作の途中なら1回分だけ予約する。
     * @param sneak しゃがみ（打ち上げ・叩き落とし）
     */
    public static void press(LivingEntity who, boolean sneak) {
        if (!(who.level() instanceof ServerLevel) || !who.isAlive() || who.isSpectator() || CombatState.incapacitated(who)) return;
        if (Midare.attackLocked(who) || Kimete.begin(who)) return;
        Melee m = ACTIVE.computeIfAbsent(who, Melee::new);
        if (m.move != null && m.t < m.chainAt) {
            // 予約は受付の少し前からだけ。連打で古い入力が残らないようにする
            if (m.chainAt - m.t <= 8) {
                m.buffered = true;
                m.bufferedSneak = sneak;
            }
            return;
        }
        m.begin(sneak);
    }

    /** 攻撃動作の最中か（移動・詠唱の可否判定用） */
    public static boolean busy(LivingEntity who) {
        Melee m = ACTIVE.get(who);
        return m != null && m.move != null && m.t < m.chainAt;
    }

    /** いま何手目か（1始まり）。攻撃していなければ 0 */
    public static int step(LivingEntity who) {
        Melee m = ACTIVE.get(who);
        return m == null || m.move == null ? 0 : m.move.kind() == Move.Kind.AIR || m.move.kind() == Move.Kind.SLAM ? m.airStep : m.step;
    }

    /** 瞬身や術の発動で動作を打ち切る */
    public static void cancel(LivingEntity who) {
        Melee m = ACTIVE.remove(who);
        if (m != null && m.move != null) NkAnim.stop(who, m.move.anim());
    }

    public static void tick(ServerLevel level) {
        if (ACTIVE.isEmpty()) return;
        List<Melee> run = null;
        for (var it = ACTIVE.values().iterator(); it.hasNext(); ) {
            Melee m = it.next();
            if (m.who.level() != level) {
                if (m.who.isRemoved()) it.remove();
                continue;
            }
            if (m.who.isRemoved() || !m.who.isAlive() || m.move == null && --m.memory <= 0 && m.followWindow <= 0) {
                it.remove();
                continue;
            }
            if (run == null) run = new ArrayList<>();
            run.add(m);
        }
        if (run != null) for (Melee m : run) m.update();
    }

    // ------------------------------------------------------------ 状態機械

    private void begin(boolean sneak) {
        Guard.lower(who);
        ItemStack held = who.getMainHandItem();
        WeaponSet now = WeaponSet.of(held);
        if (now != set) step = 0;
        set = now;
        boolean airborne = !who.onGround() && !who.isInWater() && Double.isNaN(Targets.groundY(who.level(), who.getX(), who.getY(), who.getZ(), 0, 1));
        boolean chase = followWindow > 0 && launched != null && launched.isAlive() && launched.distanceToSqr(who) < 100;
        MoveState ms = NinjaStatus.of(who).move;

        Move next;
        if (airborne || chase) {
            if (sneak && !chase) next = Move.AIR[2];
            else next = Move.AIR[airStep % 3];
            airStep = next == Move.AIR[2] ? 0 : airStep + 1;
            step = 0;
        } else if (sneak) {
            next = Move.LAUNCHER;
            step = airStep = 0;
        } else if (step == 0 && (who.isSprinting() || ms == MoveState.NINJA_RUN || ms == MoveState.WATER_RUN)) {
            next = Move.sprint(set);
            step = 1;
            airStep = 0;
        } else {
            Move[] chain = Move.ground(set);
            next = chain[step % chain.length];
            step = (step + 1) % chain.length;
            airStep = 0;
        }
        start(next, chase);
    }

    private void start(Move next, boolean chase) {
        move = next;
        t = 0;
        buffered = false;
        followWindow = 0;
        tired = !NinjaLogic.spendStamina(who, next.stamina());

        // 武器の攻撃速度を反映する（剣1.6が基準）。疲れていると遅い
        double rate = set == WeaponSet.FISTS || !(who instanceof Player) ? 1 : Mth.clamp(who.getAttributeValue(Attributes.ATTACK_SPEED) / 1.6, 0.75, 1.3);
        if (who instanceof Player && set == WeaponSet.HEAVY) rate = Mth.clamp(who.getAttributeValue(Attributes.ATTACK_SPEED), 0.8, 1.3);
        if (tired) rate *= 0.8;
        double want = next.hit() / rate;
        float natural = AnimTiming.hit(next.anim(), next.hit());
        float speed = (float) Mth.clamp(natural / want, 0.6, 2.0);
        hitAt = Math.max(1, Math.round(natural / speed));
        chainAt = hitAt + Math.max(2, (int) Math.round((next.chain() - next.hit()) / rate));
        endAt = hitAt + (int) Math.round((next.end() - next.hit()) / rate);
        NkAnim.play(who, next.anim(), speed);

        focus = chase ? launched : pick(next);
        lunge(next, chase);
        boolean heavy = next.style() == Hit.Style.HEAVY || next.stamina() >= 5;
        String whoosh = set == WeaponSet.FISTS || next.kind() == Move.Kind.LAUNCH || next.kind() == Move.Kind.SLAM ? heavy ? "taijutsu.whoosh_heavy" : "taijutsu.whoosh_light"
            : "taijutsu.whoosh_blade";
        Later.run((ServerLevel) who.level(), Math.max(0, hitAt - 2), () -> {
            if (move == next && !CombatState.incapacitated(who)) NkSounds.play(who.level(), who.getEyePosition(), whoosh, 0.7F, 1F, 0.08F);
        });
        // 刃や拳の軌跡: params = [当たるtick, 型, 手の番号(1始まり), 種別(Move.Kind)]
        Fx.on(who, "core/melee_swing").dir(aim()).params(hitAt, set.ordinal(), next.kind() == Move.Kind.NORMAL ? step == 0 ? 4 : step : airStep, next.kind().ordinal())
            .range(48).send();
    }

    /** 主目標: 固定中の相手 → 直前まで殴っていた相手 → 照準に近い相手 */
    @Nullable
    private LivingEntity pick(Move m) {
        double range = Math.max(m.track(), m.reach());
        LivingEntity seen = Targets.inView(who, range, 60);
        if (focus != null && focus != seen && Allies.canHarm(who, focus) && Aim.lockedTarget(who) < 0) {
            double d = Math.sqrt(focus.getBoundingBox().distanceToSqr(who.getEyePosition()));
            // 群れの中で標的がころころ変わらないよう、まだ正面にいるなら優先する
            if (d <= range * 0.75 && Targets.angleTo(who.getEyePosition(), aim(), focus.getBoundingBox()) < 45) return focus;
        }
        return seen;
    }

    private Vec3 aim() {
        return Aim.direction(who, 24);
    }

    private void lunge(Move m, boolean chase) {
        Vec3 look = aim();
        Vec3 flat = new Vec3(look.x, 0, look.z);
        flat = flat.lengthSqr() < 1.0E-4 ? Vec3.directionFromRotation(0, who.getYRot()) : flat.normalize();
        Vec3 v = who.getDeltaMovement();
        if (focus != null) {
            AABB bb = focus.getBoundingBox();
            Vec3 to = new Vec3(Mth.clamp(who.getX(), bb.minX, bb.maxX) - who.getX(), 0, Mth.clamp(who.getZ(), bb.minZ, bb.maxZ) - who.getZ());
            double gap = to.length() - who.getBbWidth() * 0.5 - 0.75;
            Vec3 d = to.lengthSqr() < 0.01 ? flat : to.normalize();
            face(d);
            if (who.onGround() && !chase) {
                // 地面の摩擦で毎tick 0.546 倍に落ちるので、進む総量はおよそ 2.2 倍になる
                double k = tired ? 0 : Mth.clamp(gap / 2.2, 0, m.kind() == Move.Kind.SPRINT ? 1.6 : 1.15);
                HitStop.set(who, d.scale(k).add(0, v.y, 0));
            } else {
                double ticks = Math.max(2, hitAt);
                double up = Mth.clamp((bb.minY + bb.getYsize() * 0.3 - who.getY()) / ticks + 0.08 * ticks * 0.45, -0.7, 1.1);
                HitStop.set(who, d.scale(Mth.clamp(gap / (ticks * 0.9), -0.1, 1.2)).add(0, m.kind() == Move.Kind.SLAM && !chase ? Math.max(up, 0.18) : up, 0));
                who.fallDistance = 0;
            }
        } else if (who.onGround()) {
            HitStop.set(who, flat.scale(tired ? 0 : m.lunge()).add(0, v.y, 0));
        } else {
            HitStop.set(who, v.multiply(0.6, 0, 0.6).add(flat.scale(m.lunge())).add(0, Math.max(v.y * 0.4, 0.12), 0));
        }
    }

    private void face(Vec3 d) {
        if (who instanceof Mob) {
            float yaw = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG);
            who.setYRot(yaw);
            who.setYHeadRot(yaw);
            who.setYBodyRot(yaw);
        }
    }

    private void update() {
        if (followWindow > 0) followWindow--;
        if (move == null) return;
        if (CombatState.incapacitated(who)) {
            move = null;
            memory = 0;
            step = airStep = 0;
            return;
        }
        // 自分がヒットストップ中は時計も止まる
        CombatState s = CombatState.get(who);
        if (s != null && s.hitstopUntil > who.level().getGameTime()) return;
        t++;
        if (t == hitAt) strike();
        if (t >= chainAt && buffered) {
            boolean sneak = bufferedSneak;
            begin(sneak);
        } else if (t >= endAt) {
            move = null;
            memory = 10;
        }
    }

    // ------------------------------------------------------------ 当たり

    private float base(@Nullable LivingEntity target) {
        double atk = who.getAttribute(Attributes.ATTACK_DAMAGE) == null ? 3 : who.getAttributeValue(Attributes.ATTACK_DAMAGE);
        double b = who instanceof Player && (set == WeaponSet.FISTS || move.kind() == Move.Kind.LAUNCH) ? 2.2 + Math.min(atk, 6) : atk;
        if (who instanceof Player p) {
            NinjaData d = NinjaData.of(p);
            b *= 1 + d.stats[NinjaStat.TAI.ordinal()] * 0.02 + (d.level - 1) * 0.006;
        }
        return (float) (b * move.power() * CombatConfig.taijutsu() * (tired ? 0.6 : 1));
    }

    private void strike() {
        ServerLevel level = (ServerLevel) who.level();
        Move m = move;
        Vec3 look = aim();
        Vec3 dir = focus != null && focus.isAlive() ? Targets.center(focus).subtract(who.getEyePosition()).normalize() : look;
        Vec3 origin = who.position().add(0, who.getBbHeight() * 0.7, 0);
        List<LivingEntity> near = Targets.cone(who, origin, dir, m.reach() + who.getBbWidth() * 0.3, m.arc());
        LivingEntity main = near.contains(focus) ? focus : near.isEmpty() ? null : near.get(0);
        ItemStack weapon = who.getMainHandItem();
        boolean armed = set != WeaponSet.FISTS && m.kind() != Move.Kind.LAUNCH;
        boolean landed = false;
        for (LivingEntity target : near) {
            if (target != main && m.crowd() <= 0) continue;
            if (who instanceof Player p && !net.neoforged.neoforge.common.CommonHooks.onPlayerAttackTarget(p, target)) continue;
            float amount = base(target) * (target == main ? 1 : m.crowd());
            Hit h = Hit.by(who).damage(amount).from(who.position()).dir(new Vec3(dir.x, 0, dir.z)).style(m.style());
            if (armed) {
                DamageSource plain = who instanceof Player p ? who.damageSources().playerAttack(p) : who.damageSources().mobAttack(who);
                h.type(NkDamage.WEAPON).weapon(weapon).color(0xF4F7FF)
                    .damage(EnchantmentHelper.modifyDamage(level, weapon, target, plain, amount));
            } else {
                h.school(School.TAIJUTSU);
            }
            h.knockback(m.knockback()).launch(m.launch()).sound(armed ? "taijutsu.hit_blade" : m.style() == Hit.Style.HEAVY ? "taijutsu.hit_heavy" : "taijutsu.hit_light");
            boolean finisher = m.knockback() >= 0.6 && m.kind() != Move.Kind.LAUNCH;
            if (!finisher) h.hitstun(Math.max(6, chainAt - hitAt + 4));
            if (m.style() == Hit.Style.HEAVY) h.guardBreak(1.6F);
            if (set == WeaponSet.KUNAI && finisher) h.effect(NkEffects.BLEED, 100);
            if (m.kind() == Move.Kind.SLAM) h.push(new Vec3(0, -1.5, 0)).hitstop(5);
            if (m.kind() == Move.Kind.SPRINT && target == main) h.stagger(12);
            Hit.Result r = h.apply(target);
            if (!r.landed()) continue;
            landed = true;
            if (armed) {
                DamageSource plain = who instanceof Player p ? who.damageSources().playerAttack(p) : who.damageSources().mobAttack(who);
                EnchantmentHelper.doPostAttackEffects(level, target, plain);
                if (who instanceof Player p && weapon.hurtEnemy(target, p)) weapon.postHurtEnemy(target, p);
            }
            if (target == main) confirm(level, m, target);
        }
        if (landed) {
            HitStop.apply(level, m.style() == Hit.Style.HEAVY ? 4 : m.style() == Hit.Style.SLASH ? 2 : 1, who);
            if (who instanceof Player p) p.causeFoodExhaustion(0.08F);
        }
        if (m.kind() == Move.Kind.SLAM && !landed) crash(level, who, 1.6);
    }

    private void confirm(ServerLevel level, Move m, LivingEntity target) {
        focus = target;
        switch (m.kind()) {
            case LAUNCH -> {
                launched = target;
                followWindow = FOLLOW_WINDOW;
                memory = FOLLOW_WINDOW;
            }
            case AIR -> {
                // 当てるたびに自分も少し浮いて、相手と一緒に空中に残る
                HitStop.set(who, new Vec3(who.getDeltaMovement().x * 0.3, 0.34, who.getDeltaMovement().z * 0.3));
                who.fallDistance = 0;
                launched = target;
                followWindow = FOLLOW_WINDOW;
            }
            case SLAM -> {
                HitStop.set(who, new Vec3(0, 0.25, 0));
                who.fallDistance = 0;
                Later.repeat(level, 6, i -> {
                    if (target.isRemoved() || i > 30) return false;
                    if (!target.onGround() && !target.isInWater()) return true;
                    crash(level, target, 2.4);
                    return false;
                });
            }
            default -> { }
        }
    }

    /** 叩き落とした所に小さな衝撃波を起こす */
    private void crash(ServerLevel level, LivingEntity at, double radius) {
        Vec3 p = at.position();
        if (at == who) {
            // 空振りの叩き落としは、自分が着地した時に
            HitStop.set(who, new Vec3(who.getDeltaMovement().x * 0.5, -1.3, who.getDeltaMovement().z * 0.5));
            Later.repeat(level, 1, i -> {
                who.fallDistance = 0;
                if (!who.isAlive() || i > 40) return false;
                if (!who.onGround()) return true;
                impact(level, who, radius);
                return false;
            });
            return;
        }
        impact(level, at, radius);
        if (at.isAlive()) NkEffects.apply(at, NkEffects.STAGGER, 24, who);
        at.fallDistance = 0;
        Terrain.by(level, who).noRim().debris(14, 0.35F).lasting(400).crater(p, 1.6, 1.0);
    }

    private void impact(ServerLevel level, LivingEntity center, double radius) {
        Vec3 p = center.position();
        Fx.at(level, "core/slam", p).dir(new Vec3(0, 1, 0)).scale((float) radius).send();
        NkSounds.play(level, p, "taijutsu.hit_heavy", 1F, 0.8F);
        for (LivingEntity t : Targets.sphere(who, level, p, radius + 0.8)) {
            if (t != center) Hit.by(who).school(School.TAIJUTSU).damage(2F).from(p).knockback(0.6).launch(0.3).silent().apply(t);
        }
    }
}
