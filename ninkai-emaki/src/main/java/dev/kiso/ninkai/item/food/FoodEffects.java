package dev.kiso.ninkai.item.food;

import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.core.NkAttributes;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 食べ物と丸薬の効き目 */
public final class FoodEffects {
    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, Ninkai.MOD_ID);
    /** 気の巡り: チャクラの戻りが早い（1段ごとに+60%） */
    public static final DeferredHolder<MobEffect, MobEffect> KI_FLOW = EFFECTS.register("ki_flow", () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0x7BC043) {}
        .addAttributeModifier(NkAttributes.CHAKRA_REGEN, NkId.of("ki_flow_regen"), 0.6, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));

    /** 食べ終えた時の効き目 */
    @FunctionalInterface
    public interface Action {
        void run(ItemStack stack, LivingEntity who);
    }

    private FoodEffects() {}

    private static void give(LivingEntity who, net.minecraft.core.Holder<MobEffect> effect, int seconds, int level) {
        who.addEffect(new MobEffectInstance(effect, seconds * 20, level, false, true, true));
    }

    private static void chakra(LivingEntity who, float n) {
        if (who instanceof Player p) NinjaLogic.addChakra(p, n);
    }

    private static void stamina(LivingEntity who, float n) {
        if (who instanceof Player p) NinjaLogic.addStamina(p, n);
    }

    /** 腹持ちがよい。山道でも息が切れない */
    public static void onigiri(ItemStack s, LivingEntity who) {
        stamina(who, 30F);
    }

    /** 足取りが軽くなる */
    public static void dango(ItemStack s, LivingEntity who) {
        give(who, MobEffects.MOVEMENT_SPEED, 25, 0);
        stamina(who, 25F);
    }

    /** 早食いは忍の基本。体がよく動く */
    public static void soba(ItemStack s, LivingEntity who) {
        give(who, MobEffects.MOVEMENT_SPEED, 60, 0);
        give(who, MobEffects.DIG_SPEED, 60, 0);
        who.setTicksFrozen(0);
    }

    public static void manjuu(ItemStack s, LivingEntity who) {
        chakra(who, 15F);
    }

    /** 歯ごたえで気合いが入る */
    public static void senbei(ItemStack s, LivingEntity who) {
        stamina(who, 40F);
        give(who, MobEffects.DAMAGE_RESISTANCE, 8, 0);
    }

    /** 芯から温まる。凍えも凍結も解ける */
    public static void oden(ItemStack s, LivingEntity who) {
        who.removeEffect(NkEffects.CHILL);
        who.removeEffect(NkEffects.FROZEN);
        who.setTicksFrozen(-600);
        give(who, MobEffects.REGENERATION, 6, 0);
    }

    public static void sakuramochi(ItemStack s, LivingEntity who) {
        chakra(who, 10F);
        give(who, KI_FLOW, 30, 0);
    }

    /** 気が鎮まり、惑わしが醒める */
    public static void matcha(ItemStack s, LivingEntity who) {
        who.removeEffect(NkEffects.CONFUSION);
        who.removeEffect(NkEffects.TERROR);
        who.removeEffect(MobEffects.CONFUSION);
        give(who, KI_FLOW, 60, 1);
    }

    public static void amazake(ItemStack s, LivingEntity who) {
        chakra(who, 20F);
        who.setTicksFrozen(0);
        give(who, MobEffects.REGENERATION, 5, 0);
        give(who, KI_FLOW, 20, 0);
    }

    /** 練り固めた兵糧。噛めば気が満ちる */
    public static void hyourougan(ItemStack s, LivingEntity who) {
        chakra(who, 60F);
        Fx.on(who, "item/ki_up").send();
        NkSounds.play(who, "item.ki_up", 0.9F, 1F);
    }
}
