package dev.kiso.ninkai.client.keshin;

import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.model.NkWearables;
import dev.kiso.ninkai.item.keshin.OmoteItem;
import dev.kiso.ninkai.keshin.KeshinState;
import dev.kiso.ninkai.keshin.KeshinState.Phase;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.function.Consumer;
import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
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
import org.joml.Matrix4f;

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
        FxRegistry.register("keshin/osame", c -> with(c, h -> h.osame(c)));
        NkWearables.FACES.add(KeshinClient::face);
        FxRegistry.register("keshin/tate", c -> with(c, h -> h.shield(c)));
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
        // 舞い納めた後の、荒い息
        long now = mc.level.getGameTime();
        if (now % 22 == 0) for (var who : mc.level.players()) {
            KeshinState s = KeshinState.get(who);
            if (s != null && now < s.breathUntil() - 8 && who.isAlive()) NkSounds.play(who, "keshin.iki", 0.6F, 0.96F + 0.08F * who.getRandom().nextFloat());
        }
    }

    private static void with(FxContext c, Consumer<Hashira> f) {
        Odori o = c.entity() instanceof LivingEntity e ? of(e) : null;
        if (o != null) f.accept(o.nari);
    }

    /** 顔に着けた面。化身の面と同じ彫りを、顔の大きさで */
    private static void face(LivingEntity e, Matrix4f head, MultiBufferSource buffers, int light, float dissolve) {
        if (!(e.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof OmoteItem o) || dissolve >= 1) return;
        Nui.Fude f = Nui.fude(buffers, o.kind, Nui.MASK, light);
        f.burn = dissolve;
        f.inner = 0.03F;
        Omote.of(o.kind).draw(f, head.translate(0, 3.9F, -3.9F, new Matrix4f()).rotateY(Mth.PI).scale(4.25F, 3.9F, 4.6F), 1);
    }

    /** その者の踊り手。いなければ null */
    @Nullable
    static Odori of(@Nullable Entity e) {
        return e == null ? null : STAGE.get(e.getId());
    }
}
