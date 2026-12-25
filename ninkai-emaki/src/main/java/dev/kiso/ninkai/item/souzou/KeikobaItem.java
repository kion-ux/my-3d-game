package dev.kiso.ninkai.item.souzou;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/** 稽古場の巻。前の地面へ木人の稽古場を敷き、使うたびに次の並びへ替える。しゃがんで使えば片づける。並びは {@link Keikoba} */
public final class KeikobaItem extends SouzouItem {
    public KeikobaItem(Properties p) {
        super(p);
    }

    @Override
    protected int wait(net.minecraft.world.entity.player.Player p) {
        return 16;
    }

    @Override
    protected void fire(ServerPlayer p, ItemStack stack, InteractionHand hand, boolean sneak) {
        if (sneak) {
            boolean had = Keikoba.clear(p, true);
            NkAnim.play(p, "keikoba_tatamu");
            NkSounds.play(p, had ? "souzou.keiko_tatamu" : "item.scroll_refuse", 1F, 1F);
            p.displayClientMessage(Component.translatable(had ? "message.ninkai.souzou.keiko_clear" : "message.ninkai.souzou.keiko_none"), true);
            return;
        }
        Keikoba.Plan plan = Keikoba.lay(p);
        NkAnim.play(p, "keikoba_hirogeru");
        NkSounds.play(p, "souzou.keiko_hirogeru", 1F, 1F);
        p.displayClientMessage(Component.translatable("message.ninkai.souzou.keiko_" + plan.id), true);
    }
}
