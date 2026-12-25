package dev.kiso.ninkai.client.jutsu.doton;

import dev.kiso.ninkai.client.input.move.MoveEngine;
import dev.kiso.ninkai.mobility.Mobility;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;
import net.neoforged.neoforge.event.entity.EntityEvent;

/** 土竜潜りの操作。潜っている間は向いた方へ走り続け、後ろの操作で止まる。土の重みで、向きは少し遅れて付いてくる。 */
final class MoguriRide {
    private static final double SPEED = 0.52;
    private static double speed;
    private static float heading;
    private static boolean riding, hooked;

    /** 潜っている間の本人の目の高さ（足元から）。地面の下から天井ごしに見上げる */
    static final double EYE = -0.75;
    private static boolean low;

    private MoguriRide() {}

    static void init() {
        NeoForge.EVENT_BUS.addListener(MovementInputUpdateEvent.class, MoguriRide::input);
        // 目を土の中へ下ろす。見た目だけなので、クライアントの自分にしか掛けない
        NeoForge.EVENT_BUS.addListener(EntityEvent.Size.class, e -> {
            if (low && e.getEntity() == Minecraft.getInstance().player) e.setNewSize(e.getNewSize().withEyeHeight((float) EYE));
        });
        NeoForge.EVENT_BUS.addListener(RenderHighlightEvent.Block.class, e -> {
            if (low) e.setCanceled(true); // 土の中から見える、狙ったブロックの枠を消す
        });
        NeoForge.EVENT_BUS.addListener(RenderBlockScreenEffectEvent.class, e -> {
            if (low && e.getPlayer() == Minecraft.getInstance().player) e.setCanceled(true);
        });
    }

    static boolean active(Player p) {
        return MoguriFx.buried(p) && p.isAlive() && !p.isPassenger() && !p.isSpectator();
    }

    private static void input(MovementInputUpdateEvent e) {
        if (!(e.getEntity() instanceof LocalPlayer p) || !p.isLocalPlayer()) return;
        if (!hooked) {
            hooked = true;
            var before = MoveEngine.carried;
            MoveEngine.carried = q -> before.test(q) || active(q);
        }
        boolean sink = active(p) && Minecraft.getInstance().options.getCameraType().isFirstPerson();
        if (sink != low) {
            low = sink;
            p.refreshDimensions();
        }
        if (!active(p)) {
            if (riding) p.setForcedPose(null);
            riding = false;
            return;
        }
        if (!riding) {
            riding = true;
            heading = p.getYRot();
            speed = 0.12;
            p.setForcedPose(Pose.SWIMMING);
        }
        Input in = e.getInput();
        double want = SPEED * Mth.lerp(0.5, 1, Mobility.agility(p)) * (in.forwardImpulse < -0.1F || in.shiftKeyDown ? 0 : in.forwardImpulse > 0.1F ? 1.12 : 1);
        speed = Mth.lerp(want < speed ? 0.28 : 0.16, speed, want);
        heading += Mth.clamp(Mth.wrapDegrees(p.getYRot() - in.leftImpulse * 40 - heading) * 0.34F, -16, 16);
        float h = heading * Mth.DEG_TO_RAD;
        double vy = p.onGround() ? -0.08 : Math.max(-1.2, p.getDeltaMovement().y - 0.10);
        p.setDeltaMovement(new Vec3(-Mth.sin(h) * speed, vy, Mth.cos(h) * speed));
        p.setSprinting(false);
        in.forwardImpulse = in.leftImpulse = 0;
        in.jumping = in.shiftKeyDown = false;
    }
}
