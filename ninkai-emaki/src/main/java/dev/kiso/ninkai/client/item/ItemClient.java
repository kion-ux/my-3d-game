package dev.kiso.ninkai.client.item;

import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** アイテムの描画設定 */
public final class ItemClient {
    private ItemClient() {}

    public static void init(IEventBus modBus, ModContainer container) {
        MakimonoLook.register(modBus);
        // NkItemRenderer が3Dの模型で包んだ後に、その上から絵柄の切り替えを被せる
        modBus.addListener(EventPriority.LOWEST, ModelEvent.ModifyBakingResult.class, MakimonoLook::wrap);
        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, NkTooltips::add);
    }
}
