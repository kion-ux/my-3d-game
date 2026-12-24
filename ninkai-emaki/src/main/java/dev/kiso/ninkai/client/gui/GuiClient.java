package dev.kiso.ninkai.client.gui;

import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.input.InputHooks;
import dev.kiso.ninkai.jutsu.School;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 画面(GUI) */
public final class GuiClient {
    private GuiClient() {}

    public static void init(IEventBus modBus, ModContainer container) {
        Kit.init(modBus);
        InputHooks.onList(() -> Minecraft.getInstance().setScreen(new JutsuScrollScreen()));
        InputHooks.onBook(() -> Minecraft.getInstance().setScreen(new BookScreen()));
        // 画面を開いている間はHUDを引っ込める（ぼけたHUDが札の後ろに透けるため）
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RenderGuiEvent.Pre.class, e -> {
            if (Minecraft.getInstance().screen instanceof NkScreen) e.setCanceled(true);
        });
    }

    /** 感応紙に二つの系統が浮かんだ（サーバーからの知らせ） */
    public static void affinity(School a, School b) {
        Minecraft.getInstance().setScreen(new AffinityScreen(a, b));
    }
}
