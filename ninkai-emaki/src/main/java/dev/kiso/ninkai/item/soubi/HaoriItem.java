package dev.kiso.ninkai.item.soubi;

import dev.kiso.ninkai.item.gaitou.Gaitou;
import dev.kiso.ninkai.jutsu.School;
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

/** 属性の羽織。右クリックで背の枠へ。防具立てや胴の枠にも掛けられる */
public final class HaoriItem extends Item implements Equipable, Gaitou.BackWear {
    public final String element;
    public final School school;

    HaoriItem(String element, Properties p) {
        super(p);
        this.element = element;
        this.school = Haori.school(element);
    }

    @Override
    public EquipmentSlot getEquipmentSlot() {
        return EquipmentSlot.CHEST;
    }

    @Override
    public Holder<SoundEvent> getEquipSound() {
        return Holder.direct(NkSounds.of("soubi.kiru.nuno"));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer p)) return InteractionResultHolder.success(held);
        ItemStack before = Gaitou.stack(p);
        if (ItemStack.matches(before, held)) return InteractionResultHolder.pass(held);
        Gaitou.wear(p, held.copyWithCount(1));
        ItemStack rest = held.copy();
        rest.shrink(1);
        if (before.isEmpty()) return InteractionResultHolder.success(rest);
        if (rest.isEmpty()) return InteractionResultHolder.success(before);
        if (!p.getInventory().add(before)) p.drop(before, false);
        return InteractionResultHolder.success(rest);
    }
}
