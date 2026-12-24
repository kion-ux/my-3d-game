package dev.kiso.ninkai.item.book;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.item.NkComponents;
import dev.kiso.ninkai.item.tool.ToolItem;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** 感応紙。気を流すと二つの系統の色が滲み、片方を選ぶ */
public final class KannoushiItem extends ToolItem {
    public static final int SOAK = 44;
    /** 滲み終わってからも右クリックを押し続けている人と、最後に押されていた時刻（サーバー） */
    private static final java.util.Map<Player, Long> HELD = new java.util.WeakHashMap<>();

    public KannoushiItem(Properties p) {
        super(p);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack stack = p.getItemInHand(hand);
        School have = NinjaData.of(p).affinity;
        if (have != null) {
            if (!level.isClientSide) p.displayClientMessage(Component.translatable("message.ninkai.kannou.have", Component.translatable("school.ninkai." + have.getSerializedName())), true);
            return InteractionResultHolder.fail(stack);
        }
        List<School> c = stack.get(NkComponents.CANDIDATES);
        if (c != null && c.size() >= 2) {
            // 押し続けている間は4tickごとに呼ばれ続ける。一度離してから押し直すまで、片方を選んだことにしない
            Long last = level.isClientSide ? null : HELD.get(p);
            if (last != null && level.getGameTime() - last < 14) {
                HELD.put(p, level.getGameTime());
                return InteractionResultHolder.consume(stack);
            }
            if (p instanceof ServerPlayer sp) AffinityChoice.choose(sp, c.get(p.isSecondaryUseActive() ? 1 : 0));
            return InteractionResultHolder.consume(p.getItemInHand(hand));
        }
        p.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity who, ItemStack stack, int left) {
        if (level.isClientSide || SOAK - left != 1) return;
        NkAnim.play(who, "soak_paper");
        NkSounds.play(who, "item.kannou_soak", 1F, 1F);
        Fx.on(who, "item/kannou").send();
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity who, int left) {
        if (!level.isClientSide) NkAnim.stop(who, "soak_paper");
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity who) {
        if (who instanceof ServerPlayer p && NinjaData.of(p).affinity == null) {
            List<School> c = AffinityChoice.candidates(level.random);
            stack.set(NkComponents.CANDIDATES, c);
            AffinityChoice.ask(p, c);
            HELD.put(p, level.getGameTime());
            NkSounds.play(p, "item.scroll_letter", 1F, 1.2F);
        }
        return stack;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity who) {
        return SOAK;
    }
}
