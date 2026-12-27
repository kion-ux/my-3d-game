package dev.kiso.ninkai.client.yasha;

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

    /** その夜叉の舞台。見えていなければ null */
    @javax.annotation.Nullable
    public static Butai butai(@javax.annotation.Nullable net.minecraft.world.entity.Entity who) {
        return who == null ? null : STAGES.get(who.getId());
    }

    private YashaClient() {}

    public static void init(IEventBus modBus, ModContainer container) {
        // 一人につき一行
        FACES.put(Hoshi.DONROU, new ShinoKao());

        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, e -> e.registerEntityRenderer(YashaInit.YASHA.get(), YashaRenderer::new));
        NkWearables.provide((e, out) -> {
            if (e instanceof Yasha y && face(y) != null) face(y).wear(y, out);
        });
        NkClipEvents.register("shino", ShinoKao::event);
        YashaNet.heard = m -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null && mc.level.getEntity(m.who()) instanceof Yasha y) Serifu.say(y, m.key());
        };
        var bus = NeoForge.EVENT_BUS;
        Ame.init(modBus);
        Hokuto.init();
        Mizukagami.init(modBus);
        Kyoku.init();
        Serifu.init();
        bus.addListener(ClientTickEvent.Post.class, e -> tick(Minecraft.getInstance()));
        bus.addListener(ClientPlayerNetworkEvent.LoggingOut.class, e -> clear());
        // 登場の間は動けない。X か左シフトで飛ばせる
        bus.addListener(MovementInputUpdateEvent.class, e -> {
            if (!watching()) return;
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

    /** 自分がいま登場を見ているか */
    public static boolean watching() {
        for (Butai b : STAGES.values()) if (b.scene == Yasha.Scene.ARRIVAL && b.mine()) return true;
        return false;
    }

    @Nullable
    public static Butai stage(Entity y) {
        return STAGES.get(y.getId());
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
        Kyoku.clear();
        Serifu.clear();
    }
}
