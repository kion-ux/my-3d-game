package dev.kiso.ninkai.item.hiden;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.item.NkComponents;
import dev.kiso.ninkai.item.NkItems;
import dev.kiso.ninkai.jutsu.hiden.HidenStyle;
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/**
 * 大筆。穂に墨（0〜100）を含ませて戦う。
 * <ul>
 * <li>墨を足す: 右クリックを押し続けて墨（またはイカスミ）を含ませる +50。チャクラを練る間は、気が墨になって少しずつ満ちる</li>
 * <li>水に浸すと墨が流れ出て、白い穂に戻る</li>
 * </ul>
 */
public final class OofudeItem extends Item {
    public static final int MAX = 100;
    /** 墨ひとつ分 */
    public static final int LOAD = 50;
    private static final int SOAK = 26;

    public OofudeItem(Properties p) {
        super(p);
    }

    public static int ink(ItemStack s) {
        return s.getOrDefault(NkComponents.INK, 0);
    }

    public static void ink(ItemStack s, int v) {
        v = Mth.clamp(v, 0, MAX);
        if (v == 0) s.remove(NkComponents.INK);
        else if (v != ink(s)) s.set(NkComponents.INK, v);
    }

    public static ItemStack full(Item i) {
        ItemStack s = new ItemStack(i);
        ink(s, MAX);
        return s;
    }

    /** 手にしている大筆から墨を使う。足りなければある分だけ使い、使えた割合を返す。得物の無い者（NPC）は 1 */
    public static float spend(LivingEntity who, int amount) {
        ItemStack s = who.getMainHandItem();
        if (!(s.getItem() instanceof OofudeItem) || who.hasInfiniteMaterials()) return 1F;
        int have = ink(s), use = Math.min(have, amount);
        ink(s, have - use);
        return amount <= 0 ? 1F : use / (float) amount;
    }

    private static ItemStack source(Player p) {
        for (ItemStack s : p.getInventory().items) if (s.is(NkItems.SUMI.get()) || s.is(Items.INK_SAC)) return s;
        ItemStack o = p.getOffhandItem();
        return o.is(NkItems.SUMI.get()) || o.is(Items.INK_SAC) ? o : ItemStack.EMPTY;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack s = p.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND || ink(s) >= MAX || p.isInWater()) return InteractionResultHolder.pass(s);
        if (!p.hasInfiniteMaterials() && source(p).isEmpty()) {
            if (!level.isClientSide) p.displayClientMessage(Component.translatable("item.ninkai.oofude.no_ink"), true);
            return InteractionResultHolder.fail(s);
        }
        p.startUsingItem(hand);
        if (!level.isClientSide) NkAnim.play(p, "fude_fukumu");
        return InteractionResultHolder.consume(s);
    }

    @Override
    public void onUseTick(Level level, LivingEntity who, ItemStack stack, int left) {
        if (level instanceof ServerLevel sl && left == 14) {
            NkSounds.play(who, "hiden.oofude.dip", 0.9F, 1F);
            Fx.on(who, "hiden/oofude/dip").send();
        }
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity who, int left) {
        if (!level.isClientSide) NkAnim.stop(who, "fude_fukumu");
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity who) {
        if (level.isClientSide || !(who instanceof Player p)) return stack;
        if (!p.hasInfiniteMaterials()) {
            ItemStack src = source(p);
            if (src.isEmpty()) return stack;
            src.shrink(1);
        }
        ink(stack, ink(stack) + LOAD);
        return stack;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity who) {
        return SOAK;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity who, int slot, boolean selected) {
        if (level.isClientSide || !selected || !(who instanceof LivingEntity e)) return;
        int now = ink(stack);
        if (e.isInWater()) {
            if (now <= 0) return;
            if (now % 12 < 3) Fx.on(e, "hiden/oofude/wash").params(now / 100F).send();
            if (now == MAX || now % 48 < 3) NkSounds.play(e, "hiden.oofude.wash", 0.7F, 1F);
            ink(stack, now - 3);
        } else if (now < MAX && NinjaStatus.of(e).move == MoveState.CHAKRA_CHARGE) {
            ink(stack, now + 1);
            if (now + 1 == MAX) NkSounds.play(e, "hiden.oofude.dip", 0.7F, 1.15F);
        }
    }

    // ------------------------------------------------------------ 表示

    /** 墨の量が変わるたびに、手を下ろして持ち直さない */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack before, ItemStack now, boolean slotChanged) {
        return slotChanged || !ItemStack.isSameItem(before, now);
    }

    @Override
    public boolean shouldCauseBlockBreakReset(ItemStack before, ItemStack now) {
        return !ItemStack.isSameItem(before, now);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return ink(stack) < MAX;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13F * ink(stack) / MAX);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0x9C94B4;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> out, TooltipFlag flag) {
        out.add(HidenStyle.SUMIZOME.displayName().withColor(0xE07A5C));
        out.add(Component.translatable("item.ninkai.oofude.ink", ink(stack)).withStyle(ChatFormatting.GRAY));
        out.add(Component.translatable("item.ninkai.oofude.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
