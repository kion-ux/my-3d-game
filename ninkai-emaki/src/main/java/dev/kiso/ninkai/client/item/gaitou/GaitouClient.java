package dev.kiso.ninkai.client.item.gaitou;

import dev.kiso.ninkai.client.cloth.Cloths;
import dev.kiso.ninkai.client.model.NkWearables;
import dev.kiso.ninkai.item.gaitou.Gaitou;
import dev.kiso.ninkai.item.gaitou.GaitouColor;
import dev.kiso.ninkai.item.gaitou.GaitouItem;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;

/** 宵闇の外套の、見た目・音・画面 */
public final class GaitouClient {
    private GaitouClient() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(FMLClientSetupEvent.class, e -> e.enqueueWork(() ->
            ItemProperties.register(Gaitou.ITEM.get(), NkId.of("gaitou_color"), (stack, level, holder, seed) -> GaitouItem.color(stack).ordinal() / 10F)));
        GaitouSlot.init();
        ViewWing.init();
        dev.kiso.ninkai.client.cloth.Nuno.init();
        Cloths.provide((e, out) -> {
            if (Gaitou.worn(e)) out.accept(GaitouCloth.OUTFIT);
        });
        // 襟と肩当て。染めごとの画像に替える
        ResourceLocation[] skins = new ResourceLocation[GaitouColor.values().length];
        for (GaitouColor c : GaitouColor.values()) skins[c.ordinal()] = NkId.of("textures/nk/wear/gaitou_eri_" + c.id + ".png");
        NkWearables.provide((e, out) -> {
            if (Gaitou.worn(e)) out.add("wear/gaitou_eri", m -> m.texture = skins[Gaitou.color(e).ordinal()]);
        });
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.isPaused()) return;
            for (AbstractClientPlayer p : mc.level.players()) if (Gaitou.worn(p)) Glide.tick(p);
        });
        // バニラや他MODのマントは、外套を羽織っている人の分だけ隠す（毎こま元に戻る）
        NeoForge.EVENT_BUS.addListener(RenderPlayerEvent.Pre.class, e -> {
            if (Gaitou.worn(e.getEntity())) hideCape(e.getRenderer().getModel(), false);
        });
        NeoForge.EVENT_BUS.addListener(RenderPlayerEvent.Post.class, e -> {
            if (Gaitou.worn(e.getEntity())) hideCape(e.getRenderer().getModel(), true);
        });
        NeoForge.EVENT_BUS.addListener(LevelEvent.Unload.class, e -> {
            if (e.getLevel().isClientSide()) Glide.clear();
        });
    }

    private static void hideCape(net.minecraft.client.model.PlayerModel<?> m, boolean show) {
        ((dev.kiso.ninkai.mixin.anim.PlayerModelAccess) m).ninkai$cloak().visible = show;
    }
}
