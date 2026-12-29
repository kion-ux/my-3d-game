package dev.kiso.ninkai.item.keshin;

import dev.kiso.ninkai.keshin.Keshin;
import dev.kiso.ninkai.keshin.KeshinLogic;
import dev.kiso.ninkai.keshin.KeshinState;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** 化身の面。持っていると化身の気が溜まり、満ちた時に使うと、その化身を覚えて顕現する。覚えた後は顔に着けられる */
public class OmoteItem extends Item implements Equipable {
    public final Keshin kind;

    public OmoteItem(Keshin kind, Properties p) {
        super(p);
        this.kind = kind;
    }

    /** 化身の面を持っているか、着けているか */
    public static boolean carried(Player p) {
        if (p.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof OmoteItem) return true;
        for (ItemStack s : p.getInventory().items) if (s.getItem() instanceof OmoteItem) return true;
        return p.getOffhandItem().getItem() instanceof OmoteItem;
    }

    /** その面を顔に着けているか、左手に持っているか */
    public static boolean worn(Player p, Keshin k) {
        return p.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof OmoteItem a && a.kind == k || p.getOffhandItem().getItem() instanceof OmoteItem b && b.kind == k;
    }

    @Override
    public EquipmentSlot getEquipmentSlot() {
        return EquipmentSlot.HEAD;
    }

    @Override
    public boolean canEquip(ItemStack stack, EquipmentSlot slot, LivingEntity entity) {
        return slot == EquipmentSlot.HEAD;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        KeshinState s = KeshinState.of(player);
        if (s.knows(kind)) return swapWithEquipmentSlot(this, level, player, hand);
        if (level.isClientSide) return InteractionResultHolder.success(stack);
        if (!s.full() && !player.isCreative()) {
            player.displayClientMessage(Component.translatable("message.ninkai.keshin.not_yet", (int) (s.ki() * 100)), true);
            NkSounds.play(player, "keshin.mada", 0.7F, 1F);
            return InteractionResultHolder.consume(stack);
        }
        // 初めて心を通わせる時は、必ず見せ場をすべて見る
        KeshinLogic.learn(player, kind);
        KeshinLogic.begin(player, kind, KeshinLogic.OPEN_FULL);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.ninkai.omote.of", kind.display()).withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("item.ninkai.omote.how").withStyle(ChatFormatting.GRAY));
    }
}
