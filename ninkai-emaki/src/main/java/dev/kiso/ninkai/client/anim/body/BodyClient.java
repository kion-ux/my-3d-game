package dev.kiso.ninkai.client.anim.body;

import net.minecraft.client.Minecraft;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;

/** 体の物理の登録 */
public final class BodyClient {
    private BodyClient() {}

    public static void init(ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, BodyConfig.SPEC, "ninkai/body-client.toml");
        BodyFx.register();
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null && !mc.isPaused() && mc.level.tickRateManager().runsNormally()) BodyState.tickAll();
        });
        NeoForge.EVENT_BUS.addListener(LevelEvent.Unload.class, e -> {
            if (e.getLevel().isClientSide()) BodyState.clear();
        });
    }
}
