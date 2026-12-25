package dev.kiso.ninkai.item.souzou;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.item.book.FirstJoin;
import dev.kiso.ninkai.jutsu.CastManager;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** 白紙還しの刷毛。三秒塗り続けると、覚えたすべてが刷り消され、初めてこの世へ来た時の自分に還る */
public final class HakeItem extends SouzouItem {
    public static final int HOLD = 60;

    public HakeItem(Properties p) {
        super(p);
    }

    @Override
    protected boolean holds() {
        return true;
    }

    @Override
    protected void held(ServerPlayer p, ItemStack stack, int t) {
        if (t == 1) {
            NkAnim.play(p, "hake_nuru");
            Fx.on(p, "souzou/hake").params(HOLD).range(48).send();
            p.displayClientMessage(Component.translatable("message.ninkai.souzou.hake_warn").withColor(0xF08A6C), true);
        }
        if (t % 15 == 2 && t < HOLD) NkSounds.play(p, "souzou.hake_nuru", 0.9F, 0.9F + 0.1F * t / 15F);
        if (t < HOLD) return;
        p.stopUsingItem();
        NkAnim.stop(p, "hake_nuru");
        CastManager.cleanup(p, true);
        CastManager.exitMode(p);
        CastManager.allTogglesOff(p);
        NinjaLogic.restart(p);
        FirstJoin.welcome(p);
        NkAnim.play(p, "hake_owari");
        NkSounds.play(p, "souzou.hake_owari", 1F, 1F);
        Fx.on(p, "souzou/hakushi").range(64).send();
        p.displayClientMessage(Component.translatable("message.ninkai.souzou.hake_done"), true);
        p.getCooldowns().addCooldown(this, 30);
    }

    @Override
    protected void released(ServerPlayer p, ItemStack stack, int t) {
        if (t >= HOLD) return;
        NkAnim.stop(p, "hake_nuru");
        Fx.on(p, "souzou/hake_yameru").range(48).send();
        p.displayClientMessage(Component.translatable("message.ninkai.souzou.hake_stop"), true);
    }

    @Override
    protected int wait(Player p) {
        return 20;
    }
}
