package dev.kiso.ninkai.item.food;

import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.entity.projectile.ProjectileUtil;

/** 塗り薬・気付け薬・包帯。自分に使うほか、向き合った仲間にも手当てできる */
public final class MedicineItem extends Item {
    public enum Kind {
        /** 傷に塗り込む。ゆっくり大きく癒える */
        SALVE(24, "item.salve"),
        /** 鼻へ近づけて目を覚まさせる。悪い状態をすべて払う */
        SMELLING(14, "item.smelling"),
        /** 巻いて血を止める。すぐ効くが量は少ない */
        BANDAGE(36, "item.bandage");

        final int ticks;
        final String sound;

        Kind(int ticks, String sound) {
            this.ticks = ticks;
            this.sound = sound;
        }
    }

    private static final double REACH = 3.2;
    public final Kind kind;

    public MedicineItem(Properties p, Kind kind) {
        super(p);
        this.kind = kind;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!needs(patient(player)) && !player.hasInfiniteMaterials()) return InteractionResultHolder.fail(stack);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (!Allies.canHelp(player, target) || !needs(target)) return InteractionResult.PASS;
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    /** 手当ての相手。目の前の仲間、いなければ自分 */
    private static LivingEntity patient(LivingEntity who) {
        HitResult hit = ProjectileUtil.getHitResultOnViewVector(who, e -> e instanceof LivingEntity l && l.isAlive() && Allies.canHelp(who, l), REACH);
        return hit instanceof EntityHitResult e && e.getEntity() instanceof LivingEntity l ? l : who;
    }

    private boolean needs(LivingEntity who) {
        return switch (kind) {
            case SALVE -> who.getHealth() < who.getMaxHealth();
            case BANDAGE -> who.getHealth() < who.getMaxHealth() || who.hasEffect(NkEffects.BLEED);
            case SMELLING -> who.getActiveEffects().stream().anyMatch(e -> e.getEffect().value().getCategory() == MobEffectCategory.HARMFUL);
        };
    }

    @Override
    public void onUseTick(Level level, LivingEntity who, ItemStack stack, int left) {
        int used = kind.ticks - left;
        if (!level.isClientSide && used % (kind == Kind.BANDAGE ? 9 : 12) == 2) NkSounds.play(who, kind.sound, 0.7F, 0.95F + used * 0.006F);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity who) {
        if (!level.isClientSide) {
            LivingEntity to = patient(who);
            treat(to);
            Fx.on(to, "item/heal").params(kind.ordinal()).send();
        }
        if (who instanceof Player p) p.getCooldowns().addCooldown(this, 30);
        stack.consume(1, who);
        return stack;
    }

    private void treat(LivingEntity to) {
        switch (kind) {
            case SALVE -> {
                to.heal(2F);
                to.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 1, false, false, true));
                to.removeEffect(NkEffects.SCORCH);
            }
            case BANDAGE -> {
                to.heal(4F);
                to.removeEffect(NkEffects.BLEED);
            }
            case SMELLING -> {
                for (MobEffectInstance e : new ArrayList<>(to.getActiveEffects())) {
                    if (e.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) to.removeEffect(e.getEffect());
                }
            }
        }
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity who) {
        return kind.ticks;
    }

    /** 薬と包帯は塗る・巻く手つき（人型の動きは client が付ける） */
    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }
}
