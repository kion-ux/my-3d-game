package dev.kiso.ninkai.client.gui;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;

/** 画面(GUI) */
public final class GuiClient {
    private GuiClient() {}

    public static void init(IEventBus modBus, ModContainer container) {
        dev.kiso.ninkai.client.gui.kit.Kit.init(modBus);
    }
}
