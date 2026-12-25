package dev.kiso.ninkai.client.item.souzou;

import dev.kiso.ninkai.client.input.JutsuSelection;
import dev.kiso.ninkai.client.input.NinjaKeys;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.model.NkItemRenderer;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.item.souzou.CharmItem;
import dev.kiso.ninkai.item.souzou.GreatScrollItem;
import dev.kiso.ninkai.item.souzou.SouzouItems;
import dev.kiso.ninkai.item.souzou.SouzouNet;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import dev.kiso.ninkai.mixin.input.KeyMappingAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/** 創造専用の秘具の見た目と、儀を飛ばす操作 */
public final class SouzouClient {
    private static final Map<NkModelInstance, float[]> STATE = new WeakHashMap<>();
    private static boolean shift, asked;

    private SouzouClient() {}

    public static void init(IEventBus modBus) {
        KeikoView.init(modBus);
        modBus.addListener(RegisterClientReloadListenersEvent.class, e -> e.registerReloadListener((ResourceManagerReloadListener) r -> NamePaper.forget()));
        SoraFx.init();
        GreatScrollItem.selected = JutsuSelection::school;
        GreatScrollFx.register();
        CharmFx.register();
        NkItemRenderer.register(SouzouItems.EMAKI, "item/banjutsu_no_emaki", SouzouClient::emaki);
        NkItemRenderer.register(SouzouItems.INROU, "item/shoukaku_no_inrou", SouzouClient::inrou);
        NkItemRenderer.register(SouzouItems.MAGATAMA, "item/mujin_no_magatama", SouzouClient::magatama);
        NkItemRenderer.register(SouzouItems.YUBINUKI, "item/sokuin_no_yubinuki", SouzouClient::yubinuki);
        NkItemRenderer.register(SouzouItems.KEIKOBA, "item/keikoba_no_maki");
        NkItemRenderer.register(SouzouItems.SUNADOKEI, "item/kokuten_no_sunadokei", (stack, holder, ctx, m) -> SoraFx.glass(m, inHand(ctx) ? holder : null, STATE));
        NkItemRenderer.register(SouzouItems.SUZU, "item/kassatsu_no_suzu");
        NkItemRenderer.register(SouzouItems.FUE, "item/tekiyose_no_fue", (stack, holder, ctx, m) -> SoraFx.whistle(m, dev.kiso.ninkai.item.souzou.FueItem.choice(stack), STATE));
        NkItemRenderer.register(SouzouItems.HAKE, "item/hakushi_gaeri");
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, RenderHandEvent.class, GreatScrollView::view);
        NeoForge.EVENT_BUS.addListener(RenderPlayerEvent.Post.class, GreatScrollView::player);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> tick());
    }

    /** X かスニークで、儀の残りを飛ばす */
    private static void tick() {
        NamePaper.sweep();
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        boolean now = mc.options.keyShift.isDown();
        if (p == null || !GreatScrollFx.running(p)) asked = false;
        else if (!asked && (now && !shift || ((KeyMappingAccess) (Object) NinjaKeys.CANCEL).ninkai$raw())) {
            asked = true;
            PacketDistributor.sendToServer(new SouzouNet.Skip());
        }
        shift = now;
    }

    private static boolean inHand(ItemDisplayContext ctx) {
        return ctx.firstPerson() || ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
    }

    private static float clock() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : (mc.level.getGameTime() % 72000) + mc.getTimer().getGameTimeDeltaPartialTick(true);
    }

    private static void emaki(ItemStack stack, @Nullable LivingEntity holder, ItemDisplayContext ctx, NkModelInstance m) {
        GreatScrollView.run(m, 1.6F);
        m.visible("root", holder == null || !inHand(ctx) || !GreatScrollFx.away(holder) && !GreatScrollView.raised(holder));
    }

    /** 段が開く: v0=隙間(px) */
    private static void inrou(ItemStack stack, @Nullable LivingEntity holder, ItemDisplayContext ctx, NkModelInstance m) {
        float[] v = STATE.computeIfAbsent(m, k -> {
            float[] a = new float[2];
            k.animator.add((mm, motion, time, dt) -> {
                for (int i = 1; i <= 5; i++) mm.offset(mm.bone("dan_" + i), 0F, (3 - i) * a[0], 0F);
                mm.scale(mm.bone("hikari"), 1F, 1F + a[0] * 0.38F, 1F);
            });
            return a;
        });
        Long at = holder == null || !inHand(ctx) ? null : CharmFx.CLICK.get(holder);
        float t = at == null || holder.level() == null ? 99 : (holder.level().getGameTime() - at) + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        v[0] = t > 9 || t < 0 ? 0 : 0.85F * (t < 1.4F ? CoreCurve.out(t / 1.4F) : 1 - CoreCurve.smooth((t - 1.4F) / 7F));
        m.visible("hikari", v[0] > 0.02F);
    }

    private static void magatama(ItemStack stack, @Nullable LivingEntity holder, ItemDisplayContext ctx, NkModelInstance m) {
        float[] v = STATE.computeIfAbsent(m, k -> {
            float[] a = new float[2];
            k.animator.add((mm, motion, time, dt) -> {
                a[1] += (a[0] - a[1]) * Math.min(1F, (float) dt * 7F);
                float t = clock();
                // 灯っている間は、紐を引いてわずかに浮く
                mm.offset(mm.bone("tama"), 0F, a[1] * (1.1F + 0.55F * Mth.sin(t * 0.11F)), 0F);
                mm.rotate(mm.bone("tama"), 0F, a[1] * 14F * Mth.sin(t * 0.05F), a[1] * 3F * Mth.sin(t * 0.08F));
            });
            return a;
        });
        boolean on = CharmItem.on(stack);
        v[0] = on ? 1 : 0;
        m.visible("hi", on);
        m.visible("yami", !on);
        m.glow = on ? 0.72F + 0.28F * Mth.sin(clock() * 0.11F) : 0;
    }

    private static void yubinuki(ItemStack stack, @Nullable LivingEntity holder, ItemDisplayContext ctx, NkModelInstance m) {
        STATE.computeIfAbsent(m, k -> {
            k.animator.add((mm, motion, time, dt) -> {
                float t = clock();
                mm.rotate(mm.bone("in"), 0F, t * 3.2F % 360F, 0F);
                mm.offset(mm.bone("in"), 0F, 0.35F * Mth.sin(t * 0.13F), 0F);
            });
            return new float[1];
        });
        m.visible("in", CharmItem.on(stack));
        m.glow = 1F;
    }
}
