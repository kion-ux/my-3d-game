package dev.kiso.ninkai.client.keshin;

import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.keshin.KeshinState;
import dev.kiso.ninkai.keshin.KeshinState.Phase;
import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 化身のクライアント側。まとっている者を見つけて、踊り手を立てる */
public final class KeshinClient {
    private static final Map<Integer, Odori> STAGE = new HashMap<>();

    private KeshinClient() {}

    public static void init(IEventBus modBus, ModContainer container) {
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.CLIENT, KeshinConfig.SPEC, "ninkai/keshin-client.toml");
        modBus.addListener(RegisterShadersEvent.class, Nui::register);
        modBus.addListener(RegisterClientReloadListenersEvent.class, e -> e.registerReloadListener((ResourceManagerReloadListener) r -> {
            Omote.reload();
            Uchi.reload(r);
        }));
        Uchi.init();
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RenderHandEvent.class, e -> {
            if (Minecraft.getInstance().player != null && KeshinCamera.hidesHands(Minecraft.getInstance().player)) e.setCanceled(true);
        });
        // 面の内から見ている間は、自分の体で目をふさがない
        NeoForge.EVENT_BUS.addListener(RenderPlayerEvent.Pre.class, e -> {
            Odori o = of(e.getEntity());
            if (o != null && o.hidesBody()) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, e -> {
            STAGE.clear();
            KeshinCamera.clear();
            Uchi.show = null;
        });
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Pre.class, e -> tick(Minecraft.getInstance()));
    }

    private static void tick(Minecraft mc) {
        if (mc.level == null) {
            STAGE.clear();
            return;
        }
        if (mc.isPaused()) return;
        STAGE.values().removeIf(o -> !o.alive() || o.fallAge >= 0);
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity who)) continue;
            KeshinState s = KeshinState.get(who);
            if (s == null || s.phase() == Phase.NONE) continue;
            Odori o = STAGE.get(who.getId());
            if (o != null && o.who == who && o.kind == s.kind() || s.phase() == Phase.MAI && o == null) continue;
            STAGE.put(who.getId(), FxEngine.add(new Odori(who, s)));
        }
    }

    /** その者の踊り手。いなければ null */
    @Nullable
    static Odori of(@Nullable Entity e) {
        return e == null ? null : STAGE.get(e.getId());
    }
}
