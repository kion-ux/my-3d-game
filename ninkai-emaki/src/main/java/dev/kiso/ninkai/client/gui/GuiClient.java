package dev.kiso.ninkai.client.gui;

import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.input.InputHooks;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;

/** 画面(GUI) */
public final class GuiClient {
    private GuiClient() {}

    public static void init(IEventBus modBus, ModContainer container) {
        Kit.init(modBus);
        InputHooks.onList(() -> Minecraft.getInstance().setScreen(new JutsuScrollScreen()));
    }
}
