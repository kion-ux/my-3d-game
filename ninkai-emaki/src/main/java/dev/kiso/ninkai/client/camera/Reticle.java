package dev.kiso.ninkai.client.camera;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import dev.kiso.ninkai.ninja.Aim;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.util.NkId;
import javax.annotation.Nullable;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** 肩越しの間の照準（バニラは三人称で照準を描かない）と、照準固定の印。 */
public final class Reticle {
    private static final ResourceLocation RETICLE = NkId.of("textures/gui/aim/reticle.png");
    private static final ResourceLocation RING = NkId.of("textures/gui/aim/lock_ring.png");
    private static final ResourceLocation MARK = NkId.of("textures/gui/aim/lock_mark.png");
    private static final ResourceLocation BLOCKED = NkId.of("textures/gui/aim/blocked.png");

    private static final Matrix4f VIEW = new Matrix4f();
    private static Vec3 camera = Vec3.ZERO;
    private static float heat;

    private Reticle() {}

    static void register(IEventBus modBus) {
        modBus.addListener(RegisterGuiLayersEvent.class, e -> {
            e.registerAbove(VanillaGuiLayers.CROSSHAIR, NkId.of("reticle"), Reticle::reticle);
            e.registerBelow(VanillaGuiLayers.CROSSHAIR, NkId.of("lock_on"), Reticle::lock);
        });
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, e -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
                VIEW.set(e.getProjectionMatrix()).mul(e.getModelViewMatrix());
                camera = e.getCamera().getPosition();
            }
        });
    }

    /**
     * ワールド座標 → 画面座標（GUI単位）。{x, y, 1=画面の前 / 0=背後}。HUD の名札や印の位置合わせにも使える。
     */
    @Nullable
    public static float[] project(Vec3 world, GuiGraphics g) {
        Vector4f v = new Vector4f((float) (world.x - camera.x), (float) (world.y - camera.y), (float) (world.z - camera.z), 1F).mul(VIEW);
        if (Math.abs(v.w) < 1.0E-4F) return null;
        return new float[] {(v.x / v.w * 0.5F + 0.5F) * g.guiWidth(), (0.5F - v.y / v.w * 0.5F) * g.guiHeight(), v.w > 0 ? 1F : 0F};
    }

    private static void reticle(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.options.hideGui || !ShoulderCamera.active() || CameraCinematic.playing() || mc.getDebugOverlay().showDebugScreen()) return;
        boolean enemy = Aim.entity(p, 48, 0.1, e -> e instanceof LivingEntity) instanceof Enemy;
        heat += ((enemy ? 1 : 0) - heat) * 0.25F;
        int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
        RenderSystem.enableBlend();
        g.setColor(1F, Mth.lerp(heat, 1F, 0.42F), Mth.lerp(heat, 1F, 0.33F), 0.95F);
        g.blit(RETICLE, cx - 8, cy - 8, 16, 16, 0, 0, 32, 32, 32, 32);

        // 肩越しでは照準の先が見えていても、体の前の物に弾が当たることがある。その時だけ当たる場所を示す
        Vec3 aim = Aim.point(p, 40), chest = p.getEyePosition().add(0, -0.35, 0);
        HitResult hit = p.level().clip(new ClipContext(chest, aim, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (hit.getType() != HitResult.Type.MISS && hit.getLocation().distanceTo(aim) > 1.2 && aim.distanceTo(chest) > 2) {
            float[] s = project(hit.getLocation(), g);
            if (s != null && s[2] > 0) {
                g.setColor(1F, 0.55F, 0.45F, 0.9F);
                g.blit(BLOCKED, Math.round(s[0]) - 4, Math.round(s[1]) - 4, 8, 8, 0, 0, 16, 16, 16, 16);
            }
        }
        g.setColor(1F, 1F, 1F, 1F);
        RenderSystem.disableBlend();
    }

    private static void lock(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        LivingEntity t = LockOn.target();
        if (t == null || mc.player == null || mc.options.hideGui || !NinjaStatus.of(mc.player).ninjaMode || CameraCinematic.playing()) return;
        float partial = delta.getGameTimeDeltaPartialTick(true);
        float[] s = project(LockOn.center(t, partial), g);
        if (s == null || s[2] == 0) return;
        float in = (float) Mth.clamp(LockOn.age() / 0.22, 0, 1);
        float ease = 1 - (1 - in) * (1 - in) * (1 - in);
        // 遠いほど小さく。ただし読めなくなるほどには縮めない
        float far = (float) Mth.clamp(9.0 / Math.max(1, camera.distanceTo(t.position())), 0.55, 1.15) * (0.8F + t.getBbWidth() * 0.35F);
        float ring = Mth.lerp(ease, 2.6F, 1F) * far;
        RenderSystem.enableBlend();
        g.pose().pushPose();
        g.pose().translate(s[0], s[1], 0);
        g.pose().pushPose();
        g.pose().mulPose(Axis.ZP.rotationDegrees((float) (LockOn.age() * 38) + (1 - ease) * 140));
        g.pose().scale(ring, ring, 1);
        g.setColor(0.95F, 0.36F, 0.27F, 0.92F * ease);
        g.blit(RING, -16, -16, 32, 32, 0, 0, 64, 64, 64, 64);
        g.pose().popPose();
        float m = Mth.clamp(far, 0.7F, 1F);
        g.pose().scale(m, m, 1);
        g.setColor(1F, 0.93F, 0.80F, ease);
        g.blit(MARK, -8, -8, 16, 16, 0, 0, 32, 32, 32, 32);
        g.pose().popPose();
        g.setColor(1F, 1F, 1F, 1F);
        RenderSystem.disableBlend();
    }
}
