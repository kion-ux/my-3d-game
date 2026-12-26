package dev.kiso.ninkai.client.item;

import dev.kiso.ninkai.client.input.MoveClientConfig;
import net.minecraft.world.item.ProjectileItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.EnderpearlItem;
import net.minecraft.world.item.EnderEyeItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ArrowItem;
import dev.kiso.ninkai.client.input.InputHooks;
import dev.kiso.ninkai.client.item.tool.ToolClient;
import dev.kiso.ninkai.item.book.BookItem;
import dev.kiso.ninkai.item.book.CoinItem;
import dev.kiso.ninkai.item.food.MedicineItem;
import dev.kiso.ninkai.item.food.NinjaFoodItem;
import dev.kiso.ninkai.item.scroll.MakimonoItem;
import dev.kiso.ninkai.item.scroll.TornMakimonoItem;
import dev.kiso.ninkai.item.tool.ToolHooks;
import dev.kiso.ninkai.item.tool.ToolItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** アイテムの描画・操作・効果の結び付け */
public final class ItemClient {
    private ItemClient() {}

    public static void init(IEventBus modBus, ModContainer container) {
        ItemLooks.register();
        dev.kiso.ninkai.client.item.buki.BukiClient.register();
        MakimonoLook.register(modBus);
        // NkItemRenderer が3Dの模型で包んだ後に、その上から絵柄の切り替えを被せる
        modBus.addListener(EventPriority.LOWEST, ModelEvent.ModifyBakingResult.class, MakimonoLook::wrap);
        dev.kiso.ninkai.client.model.NkClipEvents.register("release", (e, pos, arg) -> {}); // 手を離れる目安。物はサーバーが放つ
        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, NkTooltips::add);
        // 土台(FirstPerson)が腕を描いた後に、手の中の物を足す
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, RenderHandEvent.class, HeldView::hand);
        NeoForge.EVENT_BUS.addListener(RenderPlayerEvent.Post.class, OpenScroll::player);
        ToolHooks.onThrown(HeldView::thrown);
        ToolHooks.onBook(p -> InputHooks.openBook());
        InputHooks.useItemWhen(p -> uses(p.getMainHandItem()) || uses(p.getOffhandItem()) || MoveClientConfig.ITEM_FIRST.get() && ordinary(p.getMainHandItem()));
        ToolClient.init(modBus);
        ItemFx.register();
        dev.kiso.ninkai.client.item.souzou.SouzouClient.init(modBus);
        dev.kiso.ninkai.client.item.gaitou.GaitouClient.init(modBus);
        dev.kiso.ninkai.client.item.soubi.SoubiClient.init(modBus);
    }

    /** 利き手に持っている間は、術より先に使う方が自然なふつうの道具。刀や積む物を持っている時は術が出る */
    private static boolean ordinary(ItemStack s) {
        return switch (s.getUseAnimation()) {
            case EAT, DRINK, BOW, CROSSBOW, SPEAR, SPYGLASS, TOOT_HORN, BRUSH -> true;
            default -> s.getItem() instanceof ProjectileItem && !(s.getItem() instanceof ArrowItem) || s.getItem() instanceof EnderpearlItem || s.getItem() instanceof EnderEyeItem
                || s.getItem() instanceof FishingRodItem || s.getItem() instanceof BucketItem;
        };
    }

    /** 忍モードでも右クリックで使う物 */
    private static boolean uses(ItemStack s) {
        return s.getItem() instanceof ToolItem || s.getItem() instanceof MakimonoItem || s.getItem() instanceof TornMakimonoItem || s.getItem() instanceof MedicineItem
            || s.getItem() instanceof NinjaFoodItem || s.getItem() instanceof BookItem || s.getItem() instanceof dev.kiso.ninkai.item.gaitou.GaitouItem || s.getItem() instanceof CoinItem;
    }
}
