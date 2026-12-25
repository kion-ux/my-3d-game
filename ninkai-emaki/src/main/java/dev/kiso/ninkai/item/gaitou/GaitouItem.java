package dev.kiso.ninkai.item.gaitou;

import dev.kiso.ninkai.item.NkComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** 宵闇の外套。右クリックで背に羽織る（防具の胴とは別の、背の枠に入る） */
public final class GaitouItem extends Item {
    public GaitouItem(Properties props) {
        super(props);
    }

    public static GaitouColor color(ItemStack stack) {
        return stack.getOrDefault(NkComponents.GAITOU_COLOR.get(), GaitouColor.YOIYAMI);
    }

    public ItemStack dyed(GaitouColor c) {
        ItemStack s = new ItemStack(this);
        if (c != GaitouColor.YOIYAMI) s.set(NkComponents.GAITOU_COLOR.get(), c);
        return s;
    }

    @Override
    public String getDescriptionId(ItemStack stack) {
        GaitouColor c = color(stack);
        return c == GaitouColor.YOIYAMI ? getDescriptionId() : getDescriptionId() + "." + c.id;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (player instanceof ServerPlayer p) {
            ItemStack before = Gaitou.stack(p);
            if (ItemStack.matches(before, held)) return InteractionResultHolder.pass(held);
            Gaitou.wear(p, held.copyWithCount(1));
            ItemStack rest = held.copy();
            rest.shrink(1);
            if (!before.isEmpty()) {
                if (rest.isEmpty()) return InteractionResultHolder.success(before);
                if (!p.getInventory().add(before)) p.drop(before, false);
            }
            return InteractionResultHolder.success(rest);
        }
        return InteractionResultHolder.success(held);
    }
}
