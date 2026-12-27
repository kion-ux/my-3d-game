package dev.kiso.ninkai.client.jutsu.mokuton;

import dev.kiso.ninkai.client.input.move.MoveEngine;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.jutsu.pack.mokuton.Takageta;
import dev.kiso.ninkai.mobility.Mobility;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 高下駄で歩く操作。歯の長さだけ体を持ち上げ、段差は歯がまたぐ。跳ぶと、しなった歯が弾いて6ブロック上がる。 */
final class TakagetaAruki {
    private static final ResourceLocation ID = NkId.of("mokuton/takageta");
    private static final double HAYASA = 0.30, TOBU = 1.02, OMOSA = 0.085;
    private static double vx, vz, vy, wa;
    private static boolean on, jumpHeld, air;

    private TakagetaAruki() {}

    static void init() {
        var before = MoveEngine.carried;
        MoveEngine.carried = q -> before.test(q) || active(q);
        NeoForge.EVENT_BUS.addListener(MovementInputUpdateEvent.class, TakagetaAruki::input);
    }

    private static boolean active(Player p) {
        return NinjaStatus.of(p).toggled(ID) && p.isAlive() && !p.isPassenger() && !p.isSpectator() && !p.getAbilities().flying && !p.isFallFlying() && Mobility.canAct(p);
    }

    private static void input(MovementInputUpdateEvent e) {
        if (!(e.getEntity() instanceof LocalPlayer p) || !p.isLocalPlayer()) return;
        if (!active(p)) {
            on = false;
            return;
        }
        Input in = e.getInput();
        Vec3 v = p.getDeltaMovement();
        if (!on) {
            on = true;
            air = false;
            vx = v.x;
            vz = v.z;
            vy = 0;
            wa = 0;
            jumpHeld = in.jumping;
        } else {
            if (p.horizontalCollision) {
                vx = Math.abs(v.x) < 1.0E-4 ? 0 : vx;
                vz = Math.abs(v.z) < 1.0E-4 ? 0 : vz;
            }
            if (p.verticalCollision && vy > 0) vy = 0;
        }
        wa = Math.min(1, wa + 0.11);
        double x = p.getX(), y = p.getY(), z = p.getZ(), here = Targets.groundY(p.level(), x, y - 0.1, z, 2, 9), top = here;
        // 踏み出す先の段を見て、歯がまたげる高さなら先に体を上げる
        double ahead = Targets.groundY(p.level(), x + vx * 3.5, y - 0.1, z + vz * 3.5, 2, 5);
        if (!Double.isNaN(ahead) && (Double.isNaN(here) || ahead > here && ahead - here < 2.1)) top = ahead;
        float yaw = p.getYRot() * Mth.DEG_TO_RAD, s = Mth.sin(yaw), c = Mth.cos(yaw), fwd = Mth.clamp(in.forwardImpulse, -0.6F, 1), side = in.leftImpulse * 0.8F;
        double max = HAYASA * Mobility.agility(p), wx = (side * c - fwd * s) * max, wz = (fwd * c + side * s) * max, len = Math.hypot(wx, wz);
        if (len > max) {
            wx *= max / len;
            wz *= max / len;
        }
        double grip = air ? 0.09 : len < 0.01 ? 0.36 : 0.24;
        vx = Mth.lerp(grip, vx, wx);
        vz = Mth.lerp(grip, vz, wz);
        double high = Double.isNaN(top) ? 99 : y - top, taka = Takageta.TAKASA * nameraka(wa);
        if (!air && in.jumping && !jumpHeld && wa >= 1 && high < Takageta.TAKASA + 0.4) {
            vy = TOBU;
            air = true;
        } else if (air || high > Takageta.TAKASA + 1.3) {
            air = true;
            vy = Math.max(vy - OMOSA, -1.5);
            // 歯が地面に届いたら、沈みながら受け止める
            if (vy < 0 && high + vy < Takageta.TAKASA) {
                air = false;
                vy = Math.max(vy, -0.55);
            }
        } else vy = Mth.lerp(0.5, vy, Mth.clamp((taka - high) * 0.40, -0.45, 0.45));
        jumpHeld = in.jumping;
        p.setDeltaMovement(vx, vy, vz);
        p.resetFallDistance();
        p.setSprinting(false);
        in.forwardImpulse = in.leftImpulse = 0;
        in.jumping = in.shiftKeyDown = false;
    }

    private static double nameraka(double t) {
        return t * t * (3 - 2 * t);
    }
}
