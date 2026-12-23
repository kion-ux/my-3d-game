package dev.kiso.ninkai.item.food;

import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;

/** 食べ物・飲み物・丸薬。満腹度は Item.Properties、忍としての効き目は {@link FoodEffects} */
public final class NinjaFoodItem extends Item {
    private final FoodEffects.Action effect;
    @Nullable private Supplier<? extends ItemLike> leaves;
    private boolean drink;
    private int ticks = 32, cooldown, bites = 1;

    public NinjaFoodItem(Properties p, FoodEffects.Action effect) {
        super(p);
        this.effect = effect;
    }

    /** 食べ終えて残る器や串 */
    public NinjaFoodItem leaves(Supplier<? extends ItemLike> item) { this.leaves = item; return this; }
    public NinjaFoodItem drink() { this.drink = true; return this; }
    public NinjaFoodItem ticks(int t) { this.ticks = t; return this; }
    public NinjaFoodItem cooldown(int t) { this.cooldown = t; return this; }
    /** 何口で食べ終わるか（模型が一口ごとに減る） */
    public NinjaFoodItem bites(int n) { this.bites = n; return this; }

    /** いま何口食べたか */
    public int bitten(LivingEntity who) {
        int used = who.getTicksUsingItem();
        return Math.min(bites, used * (bites + 1) / Math.max(1, ticks));
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity who) {
        ItemStack one = stack.copyWithCount(1);
        ItemStack left = super.finishUsingItem(stack, level, who);
        if (!level.isClientSide) effect.run(one, who);
        if (cooldown > 0 && who instanceof Player p) p.getCooldowns().addCooldown(this, cooldown);
        if (leaves == null || who.hasInfiniteMaterials()) return left;
        ItemStack rest = new ItemStack(leaves.get());
        if (left.isEmpty()) return rest;
        if (who instanceof Player p && !level.isClientSide && !p.getInventory().add(rest)) p.drop(rest, false);
        return left;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity who) {
        return ticks;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return drink ? UseAnim.DRINK : UseAnim.EAT;
    }

    @Override
    public SoundEvent getEatingSound() {
        return drink ? SoundEvents.GENERIC_DRINK : SoundEvents.GENERIC_EAT;
    }

    @Override
    public SoundEvent getDrinkingSound() {
        return SoundEvents.GENERIC_DRINK;
    }
}
