package dev.kiso.ninkai.client.yasha;

import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.client.renderer.item.ItemProperties;
import dev.kiso.ninkai.util.NkId;
import dev.kiso.ninkai.entity.yasha.YashaItems;
import dev.kiso.ninkai.entity.yasha.HatashijouItem;
import dev.kiso.ninkai.client.hud.NinkaiHud;
import dev.kiso.ninkai.client.camera.CameraCinematic;
import dev.kiso.ninkai.client.model.NkClipEvents;
import dev.kiso.ninkai.client.model.NkWearables;
import dev.kiso.ninkai.client.yasha.shino.ShinoKao;
import dev.kiso.ninkai.entity.yasha.Hoshi;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.YashaInit;
import dev.kiso.ninkai.entity.yasha.YashaNet;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** 七忍夜叉のクライアント側。見えている夜叉ごとに舞台を立て、去れば畳む */
public final class YashaClient {
    private static final Map<Hoshi, Kao> FACES = new EnumMap<>(Hoshi.class);
    private static final Map<Integer, Butai> STAGES = new HashMap<>();

    private YashaClient() {}

    public static void init(IEventBus modBus, ModContainer container) {
        // 一人につき一行
        FACES.put(Hoshi.DONROU, new ShinoKao());
        FACES.put(Hoshi.KOMON, new dev.kiso.ninkai.client.yasha.daishou.DaiKao(modBus));
        FACES.put(Hoshi.ROKUSON, new dev.kiso.ninkai.client.yasha.kurine.KuriKao(modBus));
        FACES.put(Hoshi.MONGOKU, new dev.kiso.ninkai.client.yasha.kenkai.KenKao(modBus));
        FACES.put(Hoshi.RENTEI, new dev.kiso.ninkai.client.yasha.tamao.TamaKao(modBus));
        FACES.put(Hoshi.MUGOKU, new dev.kiso.ninkai.client.yasha.tetsu.TetsuKao(modBus));
        FACES.put(Hoshi.HAGUN, new dev.kiso.ninkai.client.yasha.nana.NanaKao(modBus));

        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, e -> e.registerEntityRenderer(YashaInit.YASHA.get(), YashaRenderer::new));
        NkWearables.provide((e, out) -> {
            if (e instanceof Yasha y && face(y) != null) face(y).wear(y, out);
        });
        NkClipEvents.register("shino", ShinoKao::event);
        NkClipEvents.register("dai", dev.kiso.ninkai.client.yasha.daishou.DaiKao::event);
        NkClipEvents.register("ken", dev.kiso.ninkai.client.yasha.kenkai.KenKao::event);
        NkClipEvents.register("tama", dev.kiso.ninkai.client.yasha.tamao.TamaKao::event);
        NkClipEvents.register("tetsu", dev.kiso.ninkai.client.yasha.tetsu.TetsuKao::event);
        NkClipEvents.register("nana", dev.kiso.ninkai.client.yasha.nana.NanaKao::event);
        YashaNet.heard = m -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null && mc.level.getEntity(m.who()) instanceof Yasha y) Serifu.say(y, m.key());
        };
        YashaNet.named = m -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null && mc.level.getEntity(m.who()) instanceof Yasha y) YashaOugi.show(y, m.key(), dev.kiso.ninkai.jutsu.JutsuRank.values()[m.rank()], m.ticks());
        };
        var bus = NeoForge.EVENT_BUS;
        Ame.init(modBus);
        Hokuto.init();
        Mizukagami.init(modBus);
        Kyoku.init();
        HoshiObi.init(modBus);
        YashaNet.lit = m -> Hokuto.lit(m.lit());
        YashaNet.victory = m -> {
            Hoshi h = Hoshi.at(m.star());
            NinkaiHud.notice(NinkaiHud.Seal.TITLE, Component.translatable(m.first() ? "hoshi.ninkai.tomoru" : "hoshi.ninkai.futatabi", h.title()), Component.translatable("hoshi.ninkai.kazu", Integer.bitCount(Hokuto.mine()), Hoshi.ALL.length));
            if (m.first() && Hokuto.mine() == Hoshi.FULL) NinkaiHud.notice(NinkaiHud.Seal.TITLE, Component.translatable("hoshi.ninkai.hokuto"), Component.translatable("hoshi.ninkai.hokushin"));
        };
        HatashijouItem.viewer = Hokuto::mine;
        modBus.addListener(FMLClientSetupEvent.class, e -> e.enqueueWork(() -> ItemProperties.register(YashaItems.HATASHIJOU.get(), NkId.of("hoshi"), (stack, level, holder, seed) -> {
            Hoshi h = HatashijouItem.star(stack);
            return h == null ? 0 : (h.ordinal() + 1) / 10F;
        })));
        Serifu.init();
        bus.addListener(ClientTickEvent.Post.class, e -> tick(Minecraft.getInstance()));
        bus.addListener(ClientPlayerNetworkEvent.LoggingOut.class, e -> {
            clear();
            Hokuto.lit(0);
        });
        // 登場の間は動けない。X か左シフトで飛ばせる
        bus.addListener(MovementInputUpdateEvent.class, e -> {
            if (!watching() && !bound() && !YashaOugi.holding()) return;
            e.getInput().forwardImpulse = e.getInput().leftImpulse = 0;
            e.getInput().jumping = e.getInput().shiftKeyDown = false;
        });
        bus.addListener(InputEvent.Key.class, e -> {
            if (e.getAction() == GLFW.GLFW_PRESS && (e.getKey() == GLFW.GLFW_KEY_X || e.getKey() == GLFW.GLFW_KEY_LEFT_SHIFT) && Minecraft.getInstance().screen == null && watching()) {
                CameraCinematic.skip();
                PacketDistributor.sendToServer(new YashaNet.Skip());
            }
        });
    }

    @Nullable
    static Kao face(Yasha y) {
        return FACES.get(y.star());
    }

    /** 自分の足が、舞台に止められているか */
    private static boolean bound() {
        for (Butai b : STAGES.values()) if (b.binds()) return true;
        return false;
    }

    /** 自分がいま登場を見ているか */
    public static boolean watching() {
        for (Butai b : STAGES.values()) if (b.scene == Yasha.Scene.ARRIVAL && b.mine()) return true;
        return false;
    }

    /** その夜叉の舞台。見えていなければ null */
    @Nullable
    public static Butai stage(@Nullable Entity y) {
        return y == null ? null : STAGES.get(y.getId());
    }

    /** 自分が居合わせている舞台 */
    @Nullable
    static Butai nearest() {
        for (Butai b : STAGES.values()) if (b.alive() && b.mine()) return b;
        return null;
    }

    private static void tick(Minecraft mc) {
        if (mc.level == null) {
            clear();
            return;
        }
        if (mc.isPaused()) return;
        STAGES.values().removeIf(b -> {
            if (b.alive() && b.who.level() == mc.level) return false;
            b.end();
            return true;
        });
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof Yasha y && !STAGES.containsKey(y.getId())) {
                Kao f = face(y);
                if (f != null) STAGES.put(y.getId(), f.stage(y));
            }
        }
        STAGES.values().forEach(Butai::step);
        Ame.tick(mc);
        Hokuto.tick();
        Mizukagami.tick();
    }

    private static void clear() {
        STAGES.values().forEach(Butai::end);
        STAGES.clear();
        Ame.clear();
        Hokuto.clear();
        Mizukagami.clear();
        dev.kiso.ninkai.client.yasha.nana.NanaKao.clear();
        Kyoku.clear();
        HoshiObi.clear();
        Serifu.clear();
        YashaOugi.clear();
    }
}
