package dev.kiso.ninkai.combat.effect;

import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.NkDamage;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaStat;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 忍術の状態異常。付ける時は必ず {@link #apply}（または {@code Hit.effect}）を通す。
 * 拘束系の半減・ボス耐性・濡れとの相乗がここで処理される。
 */
public final class NkEffects {
    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, Ninkai.MOD_ID);
    private static final List<DeferredHolder<MobEffect, MobEffect>> ORDER = new ArrayList<>();

    /** 濡れ: 火が消える。雷が伝わり、凍えが2倍速く溜まる */
    public static final DeferredHolder<MobEffect, MobEffect> WET = add("wet", () -> new NkEffect(0x3AA0F0, NkEffects::tickWet));
    /** 痺れ: 遅くなり、時々体が固まる */
    public static final DeferredHolder<MobEffect, MobEffect> PARALYSIS = add("paralysis", () -> new NkEffect(0x7C8CFF, NkEffects::tickParalysis)
        .addAttributeModifier(Attributes.MOVEMENT_SPEED, NkId.of("effect.paralysis"), -0.35, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    /** 凍え: 1段ごとに遅くなり、5段目で凍結する。付与は {@link #chill} */
    public static final DeferredHolder<MobEffect, MobEffect> CHILL = add("chill", () -> new NkEffect(0x7FD8F5, NkEffects::tickChill)
        .addAttributeModifier(Attributes.MOVEMENT_SPEED, NkId.of("effect.chill"), -0.13, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
        .addAttributeModifier(Attributes.ATTACK_SPEED, NkId.of("effect.chill"), -0.10, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    /** 凍結: 完全に止まる。体術・土で砕けて追加ダメージ */
    public static final DeferredHolder<MobEffect, MobEffect> FROZEN = add("frozen", () -> new NkEffect(0xBDEFFF, NkEffects::tickHeld));
    /** 拘束: 足が動かない（手は使える） */
    public static final DeferredHolder<MobEffect, MobEffect> BOUND = add("bound", () -> new NkEffect(0x7BC043, NkEffects::tickHeld));
    /** 出血: 動くほど傷が開く */
    public static final DeferredHolder<MobEffect, MobEffect> BLEED = add("bleed", () -> new NkEffect(0xB0201C, NkEffects::tickBleed));
    /** 熱傷: じわじわ焼け、回復が半分になる。水に入ると消える */
    public static final DeferredHolder<MobEffect, MobEffect> SCORCH = add("scorch", () -> new NkEffect(0xFF7A1A, NkEffects::tickScorch));
    /** 封術: 術が使えない（モブは飛び道具の術を封じられる） */
    public static final DeferredHolder<MobEffect, MobEffect> SEALED = add("sealed", () -> new NkEffect(0xD8433B, null));
    /** 幻惑: 敵味方の区別がつかない */
    public static final DeferredHolder<MobEffect, MobEffect> CONFUSION = add("confusion", () -> new NkEffect(0xD04A9A, NkEffects::tickConfusion));
    /** 恐慌: 術者から逃げ惑う */
    public static final DeferredHolder<MobEffect, MobEffect> TERROR = add("terror", () -> new NkEffect(0x4A0F3E, NkEffects::tickTerror)
        .addAttributeModifier(Attributes.ATTACK_DAMAGE, NkId.of("effect.terror"), -0.4, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    /** 眠り: 動けない。攻撃されると目が覚める（その一撃は1.5倍） */
    public static final DeferredHolder<MobEffect, MobEffect> SLUMBER = add("slumber", () -> new NkEffect(0x6E7BC8, NkEffects::tickHeld));
    /** 崩し: 体勢が崩れて短く動けず、受けるダメージが15%増える */
    public static final DeferredHolder<MobEffect, MobEffect> STAGGER = add("stagger", () -> new NkEffect(0xF2D88A, NkEffects::tickHeld));
    /** 疲労: 攻撃と足が鈍り、チャクラとスタミナの戻りが遅い */
    public static final DeferredHolder<MobEffect, MobEffect> EXHAUST = add("exhaust", () -> new NkEffect(0x7A6A58, null)
        .addAttributeModifier(Attributes.MOVEMENT_SPEED, NkId.of("effect.exhaust"), -0.12, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
        .addAttributeModifier(Attributes.ATTACK_DAMAGE, NkId.of("effect.exhaust"), -0.2, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    /** 墨染み: 墨の雨に濡れて足が鈍る。大筆の一打で弾ける（{@code jutsu/hiden/sumi/SumiShimi}） */
    public static final DeferredHolder<MobEffect, MobEffect> SUMIZOMI = add("sumizomi", () -> new NkEffect(0x24222C, null)
        .addAttributeModifier(Attributes.MOVEMENT_SPEED, NkId.of("effect.sumizomi"), -0.20, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

    public static final int FROZEN_BIT = bit(FROZEN);
    /** 足が止まる状態のビット */
    public static final int HOLD_BITS = bit(FROZEN) | bit(BOUND) | bit(SLUMBER) | bit(STAGGER);
    /** 攻撃・道具・術が使えない状態のビット */
    public static final int DISABLE_BITS = bit(FROZEN) | bit(SLUMBER) | bit(STAGGER);

    private static final int CC_HOLD = 0, CC_MIND = 1, CC_SHOCK = 2;
    /** これだけ間が空けば半減が消える */
    private static final int CC_MEMORY = 260;

    private NkEffects() {}

    private static DeferredHolder<MobEffect, MobEffect> add(String name, Supplier<MobEffect> factory) {
        DeferredHolder<MobEffect, MobEffect> h = EFFECTS.register(name, factory);
        ORDER.add(h);
        return h;
    }

    /** {@link CombatState#effectBits} での位置。自作の状態異常でなければ 0 */
    public static int bit(Holder<MobEffect> effect) {
        for (int i = 0; i < ORDER.size(); i++) {
            DeferredHolder<MobEffect, MobEffect> h = ORDER.get(i);
            if (h == effect || effect.unwrapKey().filter(k -> k == h.getKey()).isPresent()) return 1 << i;
        }
        return 0;
    }

    public static List<DeferredHolder<MobEffect, MobEffect>> all() {
        return ORDER;
    }

    /** 両サイドで使える判定（クライアントでは同期された {@link CombatState} を見る） */
    public static boolean has(LivingEntity e, Holder<MobEffect> effect) {
        return e.level().isClientSide ? CombatState.has(e, effect) : e.hasEffect(effect);
    }

    /** 術を封じられているか（詠唱の可否判定用） */
    public static boolean canCast(LivingEntity e) {
        return !has(e, SEALED) && !CombatState.incapacitated(e);
    }

    // ------------------------------------------------------------ 付与

    public static boolean apply(LivingEntity target, Holder<MobEffect> effect, int ticks, @Nullable Entity source) {
        return apply(target, effect, ticks, 0, source);
    }

    /**
     * @param ticks 基準の持続時間。拘束系は連続すると半減し、ボスには1/4になる
     * @return 効いたか
     */
    public static boolean apply(LivingEntity target, Holder<MobEffect> effect, int ticks, int amplifier, @Nullable Entity source) {
        if (target.level().isClientSide || !target.isAlive() || ticks <= 0) return false;
        int bit = bit(effect);
        if (bit == bit(CHILL)) return chill(target, amplifier + 1, ticks, source);
        int cat = category(bit);
        if (cat >= 0) {
            ticks = diminish(target, effect, cat, ticks);
            if (ticks <= 0) {
                if (target.level() instanceof ServerLevel sl && CombatState.rehit(target, "resist_fx", 20)) Fx.on(target, "core/resist").send();
                return false;
            }
        }
        if (bit == bit(FROZEN)) {
            if (target.getType().is(net.minecraft.tags.EntityTypeTags.FREEZE_IMMUNE_ENTITY_TYPES)) ticks /= 2;
            target.clearFire();
            target.removeEffect(CHILL);
            target.removeEffect(SCORCH);
        }
        if (bit == bit(WET)) {
            target.clearFire();
            target.removeEffect(SCORCH);
        }
        if (bit == bit(SCORCH) && target.fireImmune()) return false;
        if (bit == bit(CONFUSION) || bit == bit(TERROR)) CombatState.of(target).mindSource = source == null ? -1 : Allies.root(source).getId();
        return target.addEffect(new MobEffectInstance(effect, ticks, amplifier, false, false, true), source);
    }

    /** 凍えを stacks 段重ねる。5段に達すると凍結に変わる。濡れていると2倍 */
    public static boolean chill(LivingEntity target, int stacks, int ticks, @Nullable Entity source) {
        if (target.level().isClientSide || !target.isAlive() || target.hasEffect(FROZEN)) return false;
        if (isWet(target)) stacks *= 2;
        target.clearFire();
        MobEffectInstance now = target.getEffect(CHILL);
        int level = (now == null ? 0 : now.getAmplifier() + 1) + stacks;
        if (level >= 5) {
            if (apply(target, FROZEN, 70, 0, source)) return true;
            level = 4;
        }
        return target.addEffect(new MobEffectInstance(CHILL, ticks, level - 1, false, false, true), source);
    }

    /** 濡れているか（状態異常のほか、水中・雨も含む） */
    public static boolean isWet(LivingEntity e) {
        return has(e, WET) || e.isInWaterRainOrBubble();
    }

    private static int category(int bit) {
        if (bit == bit(FROZEN) || bit == bit(BOUND) || bit == bit(SLUMBER)) return CC_HOLD;
        if (bit == bit(CONFUSION) || bit == bit(TERROR)) return CC_MIND;
        if (bit == bit(PARALYSIS) || bit == bit(STAGGER)) return CC_SHOCK;
        return -1;
    }

    /** 同じ系統の行動阻害を続けるほど短くなる。掛かり続けている間の更新は1回と数え、長すぎる拘束は打ち切る */
    private static int diminish(LivingEntity target, Holder<MobEffect> effect, int cat, int ticks) {
        CombatState s = CombatState.of(target);
        long now = target.level().getGameTime();
        boolean player = target instanceof Player;
        if (now - s.ccLast[cat] > CC_MEMORY) s.ccCount[cat] = 0;
        boolean active = s.ccLast[cat] > now && target.hasEffect(effect);
        float factor;
        if (active) {
            // 重ね掛け: いまの1回の延長とみなす。合計で8秒（プレイヤーは4秒）を超えない
            if (now - s.ccSince[cat] > (player ? 80 : 160)) return 0;
            factor = (float) Math.pow(0.5, Math.max(0, s.ccCount[cat] - 1));
        } else {
            factor = (float) Math.pow(0.5, s.ccCount[cat]);
            if (factor < 0.2F) return 0;
            s.ccCount[cat]++;
            s.ccSince[cat] = now;
        }
        if (Boss.is(target)) factor *= 0.25F;
        if (player) {
            factor *= 0.7F;
            if (cat == CC_MIND) factor *= Math.max(0.4F, 1F - NinjaData.of((Player) target).stats[NinjaStat.GEN.ordinal()] * 0.02F);
        }
        int t = Math.max(1, Math.round(ticks * factor));
        s.ccLast[cat] = Math.max(s.ccLast[cat], now + t);
        return t;
    }

    // ------------------------------------------------------------ 毎tick（サーバー側）

    private static void tickWet(LivingEntity e, int amp) {
        if (e.isOnFire()) e.clearFire();
        if (e.level().dimensionType().ultraWarm() && e.tickCount % 10 == 0) shorten(e, WET, 20);
    }

    private static void tickParalysis(LivingEntity e, int amp) {
        if (e.getRandom().nextInt(Math.max(8, 22 - amp * 5)) == 0) CombatState.hitstun(e, 7);
    }

    private static void tickChill(LivingEntity e, int amp) {
        if (e.isOnFire()) e.removeEffect(CHILL);
    }

    private static void tickHeld(LivingEntity e, int amp) {
        if (e instanceof Mob mob) {
            mob.getNavigation().stop();
            // クリーパーは tick() 側で膨らむので、AIを止めるだけでは爆発してしまう
            if (mob instanceof Creeper c) c.setSwellDir(-1);
        }
        if (!e.onGround() && !e.isNoGravity()) return;
        Vec3 v = e.getDeltaMovement();
        e.setDeltaMovement(v.x * 0.5, v.y, v.z * 0.5);
    }

    private static void tickBleed(LivingEntity e, int amp) {
        double moved = Math.sqrt(e.distanceToSqr(e.xo, e.yo, e.zo));
        int period = e instanceof Mob m && !m.getNavigation().isDone() || moved > 0.08 || e.isSprinting() ? 14 : 30;
        if (e.tickCount % period == 0) {
            e.hurt(NkDamage.source(e.level(), NkDamage.BLEED, null, credit(e), e.position()), 1F + amp);
        }
    }

    private static void tickScorch(LivingEntity e, int amp) {
        if (e.isInWaterRainOrBubble()) {
            e.removeEffect(SCORCH);
        } else if (e.tickCount % 20 == 0) {
            e.hurt(NkDamage.source(e.level(), NkDamage.SCORCH, null, credit(e), e.position()), 1F + amp);
        }
    }

    /** 継続ダメージで倒した時の手柄 */
    @Nullable
    private static LivingEntity credit(LivingEntity e) {
        return e.getKillCredit();
    }

    private static void tickConfusion(LivingEntity e, int amp) {
        if (!(e instanceof Mob mob) || e.tickCount % 12 != 0) return;
        LivingEntity now = mob.getTarget();
        int source = CombatState.of(e).mindSource;
        if (now != null && now.isAlive() && now.getId() != source && now.distanceToSqr(mob) < 256) return;
        LivingEntity prey = Targets.nearest(mob.level(), mob.position(), 14, t -> t != mob && t.getId() != source && t.isAlive()
            && !(t instanceof Player p && (p.isCreative() || p.isSpectator())) && mob.hasLineOfSight(t));
        if (prey != null) {
            mob.setTarget(prey);
            mob.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, prey);
        }
    }

    private static void tickTerror(LivingEntity e, int amp) {
        if (!(e instanceof Mob mob)) return;
        if (mob.getTarget() != null) mob.setTarget(null);
        if (e.tickCount % 8 != 0) return;
        mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
        Entity from = e.level().getEntity(CombatState.of(e).mindSource);
        Vec3 away = from == null ? new Vec3(e.getRandom().nextGaussian(), 0, e.getRandom().nextGaussian()) : e.position().subtract(from.position());
        away = new Vec3(away.x, 0, away.z).normalize().yRot((e.getRandom().nextFloat() - 0.5F) * 1.2F).scale(9);
        Vec3 to = e.position().add(away);
        double y = Targets.groundY(e.level(), to.x, e.getY(), to.z, 5, 8);
        if (!Double.isNaN(y)) mob.getNavigation().moveTo(to.x, y, to.z, 1.35);
    }

    /** 残り時間を縮める。0になれば解除 */
    public static void shorten(LivingEntity e, Holder<MobEffect> effect, int ticks) {
        MobEffectInstance i = e.getEffect(effect);
        if (i == null) return;
        int left = i.getDuration() - ticks;
        int amp = i.getAmplifier();
        if (left <= 0) {
            e.removeEffect(effect);
            return;
        }
        EffectEvents.quiet = true; // 掛け直しの途中なので、解除の演出を出さない
        try {
            e.removeEffect(effect);
            e.addEffect(new MobEffectInstance(effect, left, amp, false, false, true));
        } finally {
            EffectEvents.quiet = false;
        }
    }
}
