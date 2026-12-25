package dev.kiso.ninkai.client.jutsu.suiton;

import dev.kiso.ninkai.client.input.move.MoveEngine;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 術で生んだ海の水面に、術者が立って走る。水のブロックは無いので、足元の高さを海の演出から読んで体を持ち上げる。 */
final class Suimen {
    /** 術が生んだ水面 */
    interface Sea {
        /** その人が立てる水面の高さ。海の外や、術者でなければ NaN */
        double top(Player p);

        boolean gone();
    }

    private static final List<Sea> SEAS = new ArrayList<>();
    private static final double RUN = 0.36, SPRINT = 0.50;
    private static double vx, vz;
    private static boolean standing, jumpHeld;
    private static int hop;

    private Suimen() {}

    static void add(Sea s) {
        SEAS.removeIf(Sea::gone);
        SEAS.add(s);
    }

    static void init() {
        var before = MoveEngine.carried;
        MoveEngine.carried = q -> before.test(q) || on(q);
        NeoForge.EVENT_BUS.addListener(MovementInputUpdateEvent.class, Suimen::input);
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post.class, e -> {
            if (standing && hop <= 0 && e.getEntity() instanceof LocalPlayer p && p.isLocalPlayer()) p.setOnGround(true);
        });
    }

    private static double top(Player p) {
        double best = Double.NaN;
        for (int i = 0; i < SEAS.size(); i++) {
            Sea s = SEAS.get(i);
            if (s.gone()) continue;
            double t = s.top(p);
            if (!Double.isNaN(t) && (Double.isNaN(best) || t > best)) best = t;
        }
        return best;
    }

    static boolean on(Player p) {
        if (SEAS.isEmpty() || !p.isAlive() || p.isPassenger() || p.isSpectator() || p.getAbilities().flying || p.isFallFlying() || NaminoriRide.active(p)) return false;
        double t = top(p);
        return !Double.isNaN(t) && p.getY() < t + (standing ? 0.9 : 0.25) && p.getY() > t - 12;
    }

    private static void input(MovementInputUpdateEvent e) {
        if (!(e.getEntity() instanceof LocalPlayer p) || !p.isLocalPlayer()) return;
        if (!on(p)) {
            standing = false;
            return;
        }
        Input in = e.getInput();
        Vec3 v = p.getDeltaMovement();
        if (!standing) {
            standing = true;
            vx = v.x;
            vz = v.z;
            hop = 0;
            jumpHeld = in.jumping;
        } else if (p.horizontalCollision) {
            vx = Math.abs(v.x) < 1.0E-4 ? 0 : vx;
            vz = Math.abs(v.z) < 1.0E-4 ? 0 : vz;
        }
        float yaw = p.getYRot() * Mth.DEG_TO_RAD, s = Mth.sin(yaw), c = Mth.cos(yaw);
        double max = in.shiftKeyDown ? 0.12 : p.isSprinting() || in.forwardImpulse > 0.8 ? SPRINT : RUN, wx = in.leftImpulse * c - in.forwardImpulse * s, wz = in.forwardImpulse * c + in.leftImpulse * s, len = Math.hypot(wx, wz);
        if (len > 1) {
            wx /= len;
            wz /= len;
        }
        double grip = len < 0.01 ? 0.22 : 0.18;
        vx = Mth.lerp(grip, vx, wx * max);
        vz = Mth.lerp(grip, vz, wz * max);
        double off = top(p) - p.getY(), vy = Mth.clamp(off * (off > 1 ? 0.62 : 0.42), -0.7, 1.25);
        if (hop > 0) {
            hop--;
            vy = v.y;
        } else if (in.jumping && !jumpHeld && Math.abs(off) < 0.6) {
            vy = 0.52;
            hop = 9;
        }
        jumpHeld = in.jumping;
        p.setDeltaMovement(vx, vy, vz);
        p.resetFallDistance();
        in.forwardImpulse = in.leftImpulse = 0;
        in.jumping = false;
    }

    /** 術者本人か */
    static boolean mine(Entity owner, Player p) {
        return owner != null && owner.getId() == p.getId();
    }
}
