package dev.kiso.ninkai.client.combat;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.combat.melee.KikenAura;
import dev.kiso.ninkai.client.combat.melee.MeleeTrails;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuEntities;
import dev.kiso.ninkai.combat.entity.JutsuWave;
import dev.kiso.ninkai.combat.net.WaveRowsPayload;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 戦闘のクライアント側 */
public final class CombatClient {
    private CombatClient() {}

    public static void init(IEventBus modBus, ModContainer container) {
        modBus.addListener(CombatClient::renderers);
        modBus.addListener(CombatClient::layers);
        modBus.addListener(RegisterGuiLayersEvent.class, e -> e.registerBelowAll(NkId.of("combat_screen"), ScreenFx::render));
        // 他の担当の登録がすべて済んでから、空いているIDだけを埋める
        modBus.addListener(EventPriority.LOWEST, FMLLoadCompleteEvent.class, e -> e.enqueueWork(CoreFx::fill));

        dev.kiso.ninkai.client.combat.melee.Emono.register();
        IEventBus bus = NeoForge.EVENT_BUS;
        dev.kiso.ninkai.client.combat.clash.ClashClient.init(modBus, bus);
        bus.addListener(CombatClient::tick);
        bus.addListener(CombatClient::render);
        bus.addListener(CombatClient::input);
        bus.addListener(RenderLivingEvent.Pre.class, CombatClient::shake);
        bus.addListener(ClientPlayerNetworkEvent.LoggingOut.class, e -> clear());
        bus.addListener(ClientPlayerNetworkEvent.Clone.class, e -> CombatControl.reset());
    }

    private static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        // 術の実体は形を持たない。見た目はすべて FX（EntityFx）が描く
        e.registerEntityRenderer(JutsuEntities.PROJECTILE.get(), NoopRenderer::new);
        e.registerEntityRenderer(JutsuEntities.ZONE.get(), NoopRenderer::new);
        e.registerEntityRenderer(JutsuEntities.WAVE.get(), NoopRenderer::new);
        e.registerEntityRenderer(JutsuEntities.BEAM.get(), NoopRenderer::new);
        e.registerEntityRenderer(JutsuEntities.SERPENT.get(), NoopRenderer::new);
        e.registerEntityRenderer(JutsuEntities.ANCHOR.get(), NoopRenderer::new);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void layers(EntityRenderersEvent.AddLayers e) {
        for (EntityType<?> type : e.getEntityTypes()) {
            if (e.getRenderer((EntityType) type) instanceof LivingEntityRenderer r) {
                r.addLayer(new FrostLayer(r));
                r.addLayer(new SumiLayer(r));
            }
        }
        for (PlayerSkin.Model skin : e.getSkins()) {
            if (e.<net.minecraft.client.renderer.entity.EntityRenderer<Player>>getSkin(skin) instanceof LivingEntityRenderer r) {
                r.addLayer(new FrostLayer(r));
                r.addLayer(new SumiLayer(r));
            }
        }
    }

    private static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || mc.isPaused()) return;
        CombatControl.tick(mc.player);
        DebrisRenderer.tick(level);
        RiseRenderer.tick(level);
        IceShards.tick();
        MeleeArcs.tick();
        MeleeTrails.tick();
        KikenAura.tick(level);
        StatusFx.tick(level);
        ScreenFx.tick(mc.player);
    }

    private static void clear() {
        DebrisRenderer.clear();
        RiseRenderer.clear();
        IceShards.clear();
        MeleeArcs.clear();
        MeleeTrails.clear();
        KikenAura.clear();
        ScreenFx.clear();
        CombatControl.reset();
    }

    private static void render(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        boolean solid = e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES, glow = e.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES;
        if (!solid && !glow) return;
        PoseStack pose = e.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Vec3 cam = e.getCamera().getPosition();
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(true);
        if (solid) {
            DebrisRenderer.render(pose, buffers, cam, partial);
            RiseRenderer.render(pose, buffers, cam, partial);
            // 氷は中の相手より後に描く必要があるので、ここまでの分を先に流す
            buffers.endBatch();
            IceRenderer.render(pose, buffers, cam, partial);
            IceShards.render(pose, buffers, cam, partial);
            buffers.endBatch();
        } else {
            StatusFx.renderArcs(pose, buffers, cam, partial);
            MeleeArcs.render(pose, buffers, cam, partial);
            buffers.endBatch(CombatRenderTypes.GLOW);
        }
    }

    private static void shake(RenderLivingEvent.Pre<?, ?> e) {
        Vec3 s = HitStopClient.shake(e.getEntity(), e.getPartialTick());
        // この変位は dispatcher が pose を戻すまで（影や名札まで）効く
        if (s != Vec3.ZERO) e.getPoseStack().translate(s.x, s.y, s.z);
    }

    /** 幻惑: 進む向きがゆっくり揺らぐ */
    private static void input(MovementInputUpdateEvent e) {
        Player p = e.getEntity();
        if (p instanceof LocalPlayer me) {
            float k = MeleeTrails.stride(me);
            e.getInput().forwardImpulse *= k;
            e.getInput().leftImpulse *= k;
            if (e.getInput().forwardImpulse > 0 && MeleeTrails.crowding(me)) e.getInput().forwardImpulse = 0;
        }
        if (!CombatState.has(p, NkEffects.CONFUSION)) return;
        Input in = e.getInput();
        if (in.forwardImpulse == 0 && in.leftImpulse == 0) return;
        float a = Mth.sin(p.tickCount * 0.045F) * 1.5F + Mth.sin(p.tickCount * 0.11F) * 0.5F;
        float f = in.forwardImpulse, l = in.leftImpulse, c = Mth.cos(a), s = Mth.sin(a);
        in.forwardImpulse = f * c - l * s;
        in.leftImpulse = f * s + l * c;
    }

    public static void waveRows(WaveRowsPayload p) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(p.entityId()) instanceof JutsuWave w) w.receive(p);
    }
}
