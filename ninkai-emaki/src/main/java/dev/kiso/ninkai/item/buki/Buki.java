package dev.kiso.ninkai.item.buki;

import dev.kiso.ninkai.combat.melee.Melee;
import dev.kiso.ninkai.combat.melee.MeleeStyle;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;

/**
 * 刀と武器。忍モードの左クリックは {@link MeleeStyle}（連撃・空中・走り込み・溜め）、忍モードの外では右クリックの長押しで、
 * その武器だけの一手を溜めて放つ。忍モードでは左クリックの長押しが同じ一手になる（右クリックは術）。
 */
public class Buki extends SwordItem {
    /** 手にしていない時に差しておく所。1か所に一つだけ見える */
    public enum Place { HIP, WAIST, SIDE, OBI, BACK }

    /** 抜く・納める音の種類 */
    public enum Draw {
        BLADE("buki.draw_blade", "buki.sheath_blade"), HEAVY("buki.draw_heavy", "buki.sheath_heavy"), POLE("buki.draw_pole", "buki.sheath_pole"),
        CHAIN("buki.draw_chain", "buki.sheath_chain"), CLAW("buki.draw_claw", "buki.sheath_claw"), FAN("buki.draw_fan", "buki.sheath_fan");

        final String sound, sheath;

        Draw(String sound, String sheath) {
            this.sound = sound;
            this.sheath = sheath;
        }
    }

    public final Place place;
    public final Draw draw;
    /** 抜いた後に、空の鞘が体に残る */
    public final boolean scabbard;
    private final boolean sweeps;
    private final Supplier<MeleeStyle> style;

    public Buki(Tier tier, Properties p, Supplier<MeleeStyle> style, Place place, Draw draw, boolean scabbard, boolean sweeps) {
        super(tier, p);
        this.style = style;
        this.place = place;
        this.draw = draw;
        this.scabbard = scabbard;
        this.sweeps = sweeps;
    }

    public MeleeStyle style() {
        return style.get();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack s = p.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND || Melee.busy(p)) return InteractionResultHolder.pass(s);
        // 反対の手に盾や食べ物があれば、そちらを使わせる
        if (!p.getOffhandItem().isEmpty() && p.getOffhandItem().getUseAnimation() != UseAnim.NONE) return InteractionResultHolder.pass(s);
        p.startUsingItem(hand);
        Melee.hold(p, true);
        return InteractionResultHolder.consume(s);
    }

    @Override
    public void onUseTick(Level level, LivingEntity who, ItemStack stack, int left) {
        // 溜めきって自分から放った後は、手を下ろす
        if (!level.isClientSide && getUseDuration(stack, who) - left > 4 && Melee.charging(who) < 0 && !Melee.holding(who)) who.stopUsingItem();
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity who, int left) {
        Melee.hold(who, false);
    }

    @Override
    public void onStopUsing(ItemStack stack, LivingEntity who, int count) {
        Melee.hold(who, false);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity who) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public boolean canPerformAction(ItemStack stack, ItemAbility action) {
        return (sweeps || action != ItemAbilities.SWORD_SWEEP) && super.canPerformAction(stack, action);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> out, TooltipFlag flag) {
        out.add(Component.translatable(getDescriptionId() + ".lore").withStyle(ChatFormatting.GRAY));
        out.add(Component.translatable("item.ninkai.buki.waza", Component.translatable(getDescriptionId() + ".waza").withStyle(ChatFormatting.GOLD)).withStyle(ChatFormatting.DARK_GRAY));
    }
}
