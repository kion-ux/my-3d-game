package dev.kiso.ninkai.client.mise;

import dev.kiso.ninkai.client.model.NkItemRenderer;
import dev.kiso.ninkai.util.NkId;
import dev.kiso.ninkai.mise.MiseInit;
import dev.kiso.ninkai.mise.MiseNet;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** 店の、見える側: 商人の姿・吹き出し・勘定台の画面 */
public final class MiseClient {
    private MiseClient() {}

    public static void init(IEventBus modBus, ModContainer container) {
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, e -> e.registerEntityRenderer(MiseInit.SHOUNIN.get(), KeeperRenderer::new));
        NkItemRenderer.register(MiseInit.KUJI_MAKIMONO, "item/kuji_makimono");
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, Bubbles::render);
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, e -> {
            Bubbles.clear();
            PurseHud.clear();
        });
        modBus.addListener(RegisterGuiLayersEvent.class, e -> e.registerAbove(VanillaGuiLayers.HOTBAR, NkId.of("mise_purse"), PurseHud::render));
        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, e -> {
            int left = e.getItemStack().getOrDefault(MiseInit.TOGI.get(), 0);
            if (left > 0) e.getToolTip().add(Component.translatable("mise.tooltip.togi", left).withStyle(ChatFormatting.AQUA));
        });
    }

    public static void open(MiseNet.Open p) {
        Minecraft.getInstance().setScreen(new ShopScreen(p));
    }

    public static void state(MiseNet.State p) {
        if (Minecraft.getInstance().screen instanceof ShopScreen s && s.entity() == p.entity()) s.state(p);
    }

    public static void game(MiseNet.Game p) {
        if (Minecraft.getInstance().screen instanceof ShopScreen s) s.game(p);
    }

    public static void done(MiseNet.Done p) {
        if (Minecraft.getInstance().screen instanceof ShopScreen s) s.done(p);
    }

    /** 試し・撮影用: 開いている店の画面を動かす。1語目は tab|pick|buy|more|page|haggle|rumour|win|miss */
    public static void demo(String[] a) {
        if (a[0].equals("fukidashi")) Bubbles.filming = true;
        if (Minecraft.getInstance().screen instanceof ShopScreen s) s.demo(a[0], a.length > 1 ? Integer.parseInt(a[1]) : 0);
    }
}
