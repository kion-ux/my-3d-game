package dev.kiso.ninkai.item.souzou;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.item.NkComponents;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/** 灯すと、持ち物のどこにあっても効き続ける品（無尽の勾玉・即印の指貫）。サバイバルに持ち込んでも働く。効き目は {@link Charms} */
public final class CharmItem extends SouzouItem {
    private final String path, anim;

    public CharmItem(Properties p, String path, String anim) {
        super(p);
        this.path = path;
        this.anim = anim;
    }

    public static boolean on(ItemStack s) {
        return s.getOrDefault(NkComponents.LIT, false);
    }

    @Override
    protected boolean everywhere() {
        return true;
    }

    @Override
    protected void fire(ServerPlayer p, ItemStack stack, InteractionHand hand, boolean sneak) {
        boolean on = !on(stack);
        stack.set(NkComponents.LIT, on);
        NkAnim.play(p, anim);
        NkSounds.play(p, "souzou." + path + (on ? "_tomosu" : "_kesu"), 1F, 1F);
        Fx.on(p, "souzou/" + path).params(on ? 1 : 0, hand == InteractionHand.MAIN_HAND ? 0 : 1).send();
        p.displayClientMessage(Component.translatable(getDescriptionId() + (on ? ".on" : ".off")), true);
    }
}
