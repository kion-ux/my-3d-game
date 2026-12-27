package dev.kiso.ninkai.client.jutsu.teiban;

import dev.kiso.ninkai.client.input.move.MoveEngine;
import dev.kiso.ninkai.jutsu.pack.teiban.Daidara;
import javax.annotation.Nullable;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.common.NeoForge;

/** だいだら法師の操作と、三人称の目。前へ押すたびに、一歩（7ブロック）だけ進む。歩き出したら止まれない。 */
public final class DaidaraAruki {
    private static int fumi = -1, ho, matu;
    private static Vec3 way = Vec3.ZERO;
    private static boolean kyojin, hooked;

    private DaidaraAruki() {}

    static void init() {
        NeoForge.EVENT_BUS.addListener(MovementInputUpdateEvent.class, DaidaraAruki::input);
    }

    static boolean active(Player p) {
        return DaidaraFx.ookisa(p, 0) > 1.05F && p.isAlive() && !p.isPassenger() && !p.isSpectator();
    }

    /** 掌や投げの間は歩けない */
    static void isogashii(Entity e, int ticks) {
        if (e == Minecraft.getInstance().player) matu = ticks + 1;
    }

    private static void input(MovementInputUpdateEvent e) {
        if (!(e.getEntity() instanceof LocalPlayer p) || !p.isLocalPlayer()) return;
        if (!hooked) {
            hooked = true;
            var before = MoveEngine.carried;
            MoveEngine.carried = q -> before.test(q) || active(q);
        }
        if (!active(p)) {
            kyojin = false;
            return;
        }
        if (!kyojin) {
            kyojin = true;
            fumi = -1;
            ho = matu = 0;
        }
        Input in = e.getInput();
        float mae = in.forwardImpulse, yoko = in.leftImpulse;
        in.forwardImpulse = in.leftImpulse = 0;
        in.jumping = in.shiftKeyDown = false;
        p.setSprinting(false);
        if (matu > 0) matu--;
        if (fumi < 0 && matu == 0 && ho < Daidara.HO && mae > 0.1F && DaidaraFx.arukeru(p)) {
            fumi = 0;
            ho++;
            way = Vec3.directionFromRotation(0, p.getYRot() - Mth.clamp(yoko, -1, 1) * 32);
        }
        Vec3 v = Vec3.ZERO;
        if (fumi >= 0) {
            v = way.scale(Daidara.HOHABA * (Daidara.susumi(fumi + 1) - Daidara.susumi(fumi)));
            if (++fumi > Daidara.ASI) fumi = -1;
        }
        p.setDeltaMovement(v.x, p.onGround() ? -0.08 : Math.max(-1.4, p.getDeltaMovement().y - 0.10), v.z);
    }

    /** 三人称の目を、巨人の全身が入る所まで引く。{@code eye} は今の目の位置。巨人でなければ null */
    @Nullable
    public static Vec3 place(LocalPlayer p, float partial, boolean mirrored) {
        float s = DaidaraFx.ookisa(p, partial);
        CameraType k = Minecraft.getInstance().options.getCameraType();
        if (s <= 1.02F || k.isFirstPerson()) return null;
        float q = (s - 1) / (Daidara.OO - 1);
        Vec3 look = p.getViewVector(partial).scale(mirrored ? -1 : 1), side = new Vec3(-look.z, 0, look.x);
        if (side.lengthSqr() > 1.0E-6) side = side.normalize();
        Vec3 at = p.getPosition(partial).add(0, 1.55 * s, 0).subtract(look.scale(4 + 25 * q)).add(side.scale(0.6 + 5.4 * q)).add(0, 1.5 * q, 0);
        double soko = p.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(at.x), Mth.floor(at.z)) + 1.2;
        return at.y < soko ? new Vec3(at.x, soko, at.z) : at;
    }
}
