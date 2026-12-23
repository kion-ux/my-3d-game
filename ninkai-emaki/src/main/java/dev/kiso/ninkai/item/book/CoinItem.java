package dev.kiso.ninkai.item.book;

import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** 銭。使うと懐（所持金）に入る。しゃがんで使えば束ごと */
public final class CoinItem extends Item {
    private final int worth;

    public CoinItem(Properties p, int worth) {
        super(p);
        this.worth = worth;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack stack = p.getItemInHand(hand);
        if (p instanceof ServerPlayer sp) {
            int n = p.isSecondaryUseActive() ? stack.getCount() : 1;
            stack.shrink(n);
            NinjaLogic.addMon(sp, n * worth);
            p.displayClientMessage(Component.translatable("message.ninkai.mon.gain", n * worth, NinjaData.of(p).mon), true);
            NkSounds.play(p, "item.coin", worth > 1 || n > 1 ? 1F : 0.7F, worth > 1 ? 0.9F : 1.05F);
            p.getCooldowns().addCooldown(this, 3);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
