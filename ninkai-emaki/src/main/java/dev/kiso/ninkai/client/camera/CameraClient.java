package dev.kiso.ninkai.client.camera;

import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.input.MoveClientConfig;
import dev.kiso.ninkai.client.input.move.MoveEngine;
import dev.kiso.ninkai.jutsu.CastState;
import dev.kiso.ninkai.jutsu.JutsuMode;
import dev.kiso.ninkai.client.input.InputController;
import dev.kiso.ninkai.mobility.MobilityNet.CameraPayload;
import dev.kiso.ninkai.ninja.NinjaStatus;
import javax.annotation.Nullable;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 肩越し視点・ロックオン・画面揺れ・照準 */
public final class CameraClient {
    private static double frameDt;
    private static boolean modeView;

    private CameraClient() {}

    public static void init(IEventBus modBus, ModContainer container) {
        Reticle.register(modBus);
        CameraCinematic.init();
        ClearView.init();
        FxScreen.shakeSink(CameraShake::timed);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> tick(Minecraft.getInstance()));
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Pre.class, e -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.level == null) return;
            float partial = e.getPartialTick().getGameTimeDeltaPartialTick(true);
            frameDt = CameraClock.advance(partial);
            CameraShake.advance(frameDt);
            CameraKick.advance(frameDt);
            FlightCamera.advance(frameDt, mc.player, partial);
            CameraCinematic.advance(frameDt);
            if (mc.screen == null) LockOn.frame(mc.player, partial, frameDt);
        });
        // 他MODの角度変更の後に、揺れだけを足す
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, ViewportEvent.ComputeCameraAngles.class, CameraClient::angles);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeFov.class, e -> {
            if (!e.usedConfiguredFov()) return;
            CameraCinematic.Pose pose = CameraCinematic.pose();
            e.setFOV(e.getFOV() * CameraKick.fovScale() * (pose == null ? 1 : 1 + pose.fov() * pose.weight()) * (1 + CameraCinematic.fov()));
        });
        NeoForge.EVENT_BUS.addListener(ComputeFovModifierEvent.class, CameraClient::speedFov);
        NeoForge.EVENT_BUS.addListener(RenderPlayerEvent.Pre.class, e -> {
            // 狭い所でカメラが頭に埋まる時は、自分の体で視界を塞がない
            if (e.getEntity() == Minecraft.getInstance().player && ShoulderCamera.active() && !CameraCinematic.playing() && ShoulderCamera.bodyDistance() < 0.75) e.setCanceled(true);
        });
        // 段差を一気に上る時、自分の体も視点と同じだけならす
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, RenderPlayerEvent.Pre.class, e -> {
            if (e.getEntity() == Minecraft.getInstance().player) e.getPoseStack().translate(0, ShoulderCamera.stepOffset(e.getPartialTick()), 0);
        });
        NeoForge.EVENT_BUS.addListener(RenderPlayerEvent.Post.class, e -> {
            if (e.getEntity() == Minecraft.getInstance().player) e.getPoseStack().translate(0, -ShoulderCamera.stepOffset(e.getPartialTick()), 0);
        });
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, e -> {
            ShoulderCamera.clear();
            CameraShake.clear();
            CameraKick.clear();
            FlightCamera.clear();
            LeapCamera.clear();
            CameraCinematic.clear();
            LockOn.clear();
            ClientAim.reset();
        });
    }

    private static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null || mc.isPaused()) return;
        CameraClock.tick();
        ShoulderCamera.tick(mc);
        LockOn.tick(mc);
        JutsuMode mode = InputController.mode(mc.player);
        boolean third = mode != null && mode.prefersThirdPerson();
        if (third != modeView) {
            modeView = third;
            if (third) ShoulderCamera.requestThirdPerson();
            else ShoulderCamera.restoreFirstPerson();
        }
        for (AbstractClientPlayer p : mc.level.players()) faceAim(p);
    }

    /** 術を使っている間は、体ごと照準のほうを向く（三人称で見て、横や後ろへ術が飛び出さないように） */
    private static void faceAim(AbstractClientPlayer p) {
        CastState c = CastState.of(p);
        if (!c.active() || p.isPassenger()) return;
        float d = Mth.wrapDegrees(p.getYHeadRot() - p.yBodyRot);
        p.yBodyRot += d * 0.55F;
    }

    private static void angles(ViewportEvent.ComputeCameraAngles e) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || e.getCamera().getEntity() != p) return;
        CameraCinematic.eyes(e);
        e.setPitch(e.getPitch() + CameraShake.pitch() + CameraKick.get(0));
        e.setYaw(e.getYaw() + CameraShake.yaw() + CameraKick.get(1));
        e.setRoll(e.getRoll() + CameraShake.roll() + CameraKick.get(2) + ShoulderCamera.roll(frameDt, p));
    }

    /** バニラのダッシュによる急な視野変化を、実際の速さに応じたなめらかな変化に置き換える */
    private static void speedFov(ComputeFovModifierEvent e) {
        if (!(e.getPlayer() instanceof LocalPlayer p) || !NinjaStatus.of(p).ninjaMode || p.isUsingItem() || p.isScoping() || p.getAbilities().flying || p.isFallFlying()) return;
        float scale = Minecraft.getInstance().options.fovEffectScale().get().floatValue();
        e.setNewFovModifier((float) (1 + FlightCamera.wide() * scale * MoveClientConfig.SPEED_FOV.get()));
    }

    // ------------------------------------------------------------ CameraMixin から

    /** カメラの最終的な位置と向き。null の項目は変えない */
    public record Result(Vec3 pos, float yaw, float pitch, float roll, boolean turned, boolean detached) {}

    @Nullable
    public static Result place(Camera cam, Entity entity, double eyeHeight, Vec3 current, float partial) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (entity != p || p == null || p.isSleeping()) return null;
        boolean detached = cam.isDetached();
        boolean mirrored = Minecraft.getInstance().options.getCameraType().isMirrored();
        Vec3 eye = p.getPosition(partial).add(0, eyeHeight, 0);
        // 位置は揺れを含まない本来の視線で決める（揺れるたびに壁際で寄ったり離れたりしないように）
        Vec3 pos = mirrored ? current : ShoulderCamera.position(p, eye, current, p.getViewYRot(partial), p.getViewXRot(partial), partial, frameDt);
        double frame = frameDt;
        frameDt = 0; // 同じフレームで二度進めない
        Vec3 giant = mirrored ? null : dev.kiso.ninkai.client.keshin.KeshinCamera.place(p, eye, pos, partial, frame);
        if (giant == null) giant = dev.kiso.ninkai.client.jutsu.teiban.DaidaraAruki.place(p, partial, mirrored);
        if (giant != null) {
            pos = giant;
            detached = true;
        }
        if (!mirrored) ClientAim.measure(p, pos, eye, p.getViewYRot(partial), p.getViewXRot(partial), detached);
        double sx = CameraShake.shiftX(), sy = CameraShake.shiftY();
        if (sx != 0 || sy != 0) {
            Vec3 d = new Vec3(cam.getLeftVector()).scale(-sx).add(new Vec3(cam.getUpVector()).scale(sy));
            pos = pos.add(d.scale(ShoulderCamera.sweep(p, pos, d)));
        }

        Result cut = CameraCinematic.place(p, cam, pos, detached);
        if (cut != null) return cut;
        Result leap = CameraCinematic.pose() != null ? null : LeapCamera.place(p, cam, pos, partial, frame);
        if (leap != null) return leap;
        double push = CameraCinematic.push();
        if (Math.abs(push) > 1.0E-3) {
            Vec3 d = new Vec3(cam.getLookVector()).multiply(1, 0, 1).normalize().scale(-push);
            pos = pos.add(d.scale(ShoulderCamera.sweep(p, pos, d)));
        }
        CameraCinematic.Pose c = CameraCinematic.pose();
        if (c == null) return new Result(pos, 0, 0, 0, false, detached);
        double w = c.weight();
        float yaw = (float) (CameraCinematic.baseYaw() - c.yaw()), pitch = (float) c.pitch();
        Vec3 focus = p.getPosition(partial).add(0, p.getBbHeight() * 0.72 + c.height(), 0);
        Vec3 back = Vec3.directionFromRotation(pitch, yaw).scale(-c.distance());
        Vec3 shot = focus.add(back.scale(ShoulderCamera.sweep(p, focus, back)));
        float outYaw = cam.getYRot() + Mth.wrapDegrees(yaw - cam.getYRot()) * (float) w;
        float outPitch = Mth.lerp((float) w, cam.getXRot(), pitch);
        return new Result(pos.lerp(shot, w), outYaw, outPitch, cam.getRoll() * (float) (1 - w * 0.7), true, detached || w > 0.12);
    }

    public static void onCue(CameraPayload c) {
        switch (c.kind()) {
            case SHAKE -> CameraShake.at(c.pos(), c.a(), c.b());
            case KICK -> CameraKick.add(c.a(), c.b(), c.c());
            case FOV -> CameraKick.fov(c.a(), (int) c.b());
            case CINEMATIC -> {
                if (c.shot().isEmpty()) CameraCinematic.stop(); // 守りが破られた
                else CameraCinematic.play(c.shot());
            }
        }
    }
}
