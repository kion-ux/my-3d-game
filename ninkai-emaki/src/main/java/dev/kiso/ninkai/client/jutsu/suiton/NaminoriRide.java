package dev.kiso.ninkai.client.jutsu.suiton;

import dev.kiso.ninkai.client.input.move.MoveEngine;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.jutsu.pack.suiton.Naminori;
import dev.kiso.ninkai.mobility.Mobility;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 波乗りの操作。向きを変えると波が流れてから付いてくる、重みのある滑り。 */
final class NaminoriRide {
    private static final ResourceLocation ID = NkId.of("suiton/naminori");
    private static final double LAND = 0.56, WATER = 0.84;
    /** 足が水面から浮く高さ。飛沫の上に立つので波の高さより少し低い */
    private static final double HOVER = Naminori.HEIGHT - 0.2;
    private static double vx, vz, vy;
    private static boolean riding, jumpHeld;
    private static int hop;

    private NaminoriRide() {}

    static void init() {
        var before = MoveEngine.carried;
        MoveEngine.carried = q -> before.test(q) || active(q);
        NeoForge.EVENT_BUS.addListener(MovementInputUpdateEvent.class, NaminoriRide::input);
    }

    static boolean active(Player p) {
        return NinjaStatus.of(p).toggled(ID) && p.isAlive() && !p.isPassenger() && !p.isSpectator() && !p.getAbilities().flying && !p.isFallFlying() && Mobility.canAct(p);
    }

    private static void input(MovementInputUpdateEvent e) {
        if (!(e.getEntity() instanceof LocalPlayer p) || !p.isLocalPlayer()) return;
        if (!active(p)) {
            riding = false;
            return;
        }
        Input in = e.getInput();
        Vec3 v = p.getDeltaMovement();
        if (!riding) {
            riding = true;
            vx = v.x * 1.6;
            vz = v.z * 1.6;
            vy = Math.max(v.y, 0.12);
            hop = 0;
            jumpHeld = in.jumping;
        } else if (p.horizontalCollision) {
            // 壁に当たった分だけ勢いを失う
            vx = Math.abs(v.x) < 1.0E-4 ? 0 : vx;
            vz = Math.abs(v.z) < 1.0E-4 ? 0 : vz;
        }
        Level l = p.level();
        double x = p.getX(), y = p.getY(), z = p.getZ(), here = Targets.groundY(l, x, y - 0.1, z, 2, 7), top = here;
        // 進む先の段差を見て、先に持ち上がる
        for (int i = 1; i <= 3; i++) {
            double g = Targets.groundY(l, x + vx * i * 1.7, y - 0.1, z + vz * i * 1.7, 2, 4);
            if (!Double.isNaN(g) && (Double.isNaN(top) || g > top) && (Double.isNaN(here) || g - here < 2.6)) top = g;
        }
        boolean water = !Double.isNaN(here) && !l.getFluidState(BlockPos.containing(x, here - 0.2, z)).isEmpty();
        float yaw = p.getYRot() * Mth.DEG_TO_RAD, s = Mth.sin(yaw), c = Mth.cos(yaw), fwd = Mth.clamp(in.forwardImpulse, -0.45F, 1), side = in.leftImpulse * 0.75F;
        double max = (water ? WATER : LAND) * Mobility.agility(p), wx = (side * c - fwd * s) * max, wz = (fwd * c + side * s) * max, len = Math.hypot(wx, wz);
        if (len > max) {
            wx *= max / len;
            wz *= max / len;
        }
        double grip = in.shiftKeyDown ? 0.30 : len < 0.01 ? 0.045 : 0.11;
        if (in.shiftKeyDown) wx = wz = 0;
        vx = Mth.lerp(grip, vx, wx);
        vz = Mth.lerp(grip, vz, wz);
        double height = Double.isNaN(top) ? 99 : y - top;
        if (hop > 0) hop--;
        if (in.jumping && !jumpHeld && height < HOVER + 0.7) {
            vy = 0.86;
            hop = 9;
        }
        jumpHeld = in.jumping;
        if (hop > 0 || height > HOVER + 1.6) vy = Math.max(vy - 0.075, -0.9);
        else vy = Mth.lerp(0.45, vy, Mth.clamp((HOVER - height) * 0.42, -0.55, 0.62));
        p.setDeltaMovement(vx, vy, vz);
        p.resetFallDistance();
        p.setSprinting(false);
        in.forwardImpulse = in.leftImpulse = 0;
        in.jumping = in.shiftKeyDown = false;
    }
}
