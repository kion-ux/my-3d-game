package dev.kiso.ninkai.item.scroll;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/** 破れた巻物。同じ等級を何枚か継げば、その等級の巻物が一本よみがえる。上の等級ほど切れ端は多く要る */
public final class TornMakimonoItem extends Item {
    private static final int[] NEEDED = {3, 3, 3, 4, 6, 8};
    /** 継ぎ終わるまで */
    public static final int JOIN = 32;

    public TornMakimonoItem(Properties p) {
        super(p);
    }

    /** 一本に継ぐのに要る枚数 */
    public static int needed(JutsuRank rank) {
        return NEEDED[rank.ordinal()];
    }

    @Override
    public Component getName(ItemStack stack) {
        JutsuRank r = JutsuScrolls.rank(stack);
        return Component.translatable("item.ninkai.yabure_makimono.of", Component.translatable("rank.ninkai." + r.getSerializedName())).withColor(r.color);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack stack = p.getItemInHand(hand);
        int need = needed(JutsuScrolls.rank(stack));
        if (stack.getCount() < need) {
            if (!level.isClientSide) p.displayClientMessage(Component.translatable("message.ninkai.scroll.torn", need - stack.getCount()), true);
            return InteractionResultHolder.fail(stack);
        }
        p.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity who, ItemStack stack, int left) {
        if (level.isClientSide) return;
        int t = JOIN - left;
        if (t == 1) NkAnim.play(who, "join_scroll");
        if (t == 6 || t == 14 || t == 22) NkSounds.play(who, "item.scroll_letter", 0.8F, 0.8F + t * 0.012F);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity who, int left) {
        if (!level.isClientSide) NkAnim.stop(who, "join_scroll");
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity who) {
        JutsuRank r = JutsuScrolls.rank(stack);
        if (!(level instanceof ServerLevel server) || !(who instanceof Player p) || stack.getCount() < needed(r)) return stack;
        ItemStack made = JutsuScrolls.random(level.random, null, r, r, 0);
        stack.consume(needed(r), p);
        Fx.on(p, "item/scroll/join").params(r.ordinal()).send();
        NkSounds.play(server, p.position().add(0, 1.2, 0), "item.scroll_join", 1F, 1F);
        if (stack.isEmpty()) return made;
        if (!p.getInventory().add(made)) p.drop(made, false);
        return stack;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity who) {
        return JOIN;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }
}
