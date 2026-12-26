package dev.kiso.ninkai.item.soubi;

import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** 面と笠。右クリックで面の枠({@link Kaburi})へ着ける。頭の防具の枠・防具立て・モブの頭にも載る。面はしゃがんで右クリックで、頭の横へ上げ下げできる */
public final class KaburiItem extends Item implements Equipable {
    /** 被り方。面=顔に当てる 笠=頭の上を占める（兜は隠れる） 鉢=額に巻く */
    public enum Style {
        MEN, KASA, HACHI
    }

    public final Style style;

    public KaburiItem(Style style, Properties props) {
        super(props);
        this.style = style;
    }

    /** 頭の横へ上げてあるか */
    public static boolean side(ItemStack s) {
        return s.getOrDefault(SoubiItems.SIDE.get(), false);
    }

    /** 上げ下げする。面でなければ false */
    public static boolean flip(ItemStack s) {
        if (!(s.getItem() instanceof KaburiItem k) || k.style != Style.MEN) return false;
        if (side(s)) s.remove(SoubiItems.SIDE.get());
        else s.set(SoubiItems.SIDE.get(), true);
        return true;
    }

    @Override
    public EquipmentSlot getEquipmentSlot() {
        return EquipmentSlot.HEAD;
    }

    @Override
    public Holder<SoundEvent> getEquipSound() {
        return Holder.direct(NkSounds.of(sound()));
    }

    public String sound() {
        return style == Style.MEN ? "soubi.kiru.men" : style == Style.KASA ? "soubi.kiru.kasa" : "soubi.kiru.nuno";
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (player.isSecondaryUseActive() && style == Style.MEN) {
            if (!level.isClientSide) {
                flip(held);
                NkSounds.play(level, player.getEyePosition(), "soubi.men_ageru", 0.6F, 1F, 0.06F);
            }
            return InteractionResultHolder.sidedSuccess(held, level.isClientSide);
        }
        if (player instanceof ServerPlayer p) {
            ItemStack before = Kaburi.slot(p);
            if (ItemStack.matches(before, held)) return InteractionResultHolder.pass(held);
            Kaburi.wear(p, held.copyWithCount(1));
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
