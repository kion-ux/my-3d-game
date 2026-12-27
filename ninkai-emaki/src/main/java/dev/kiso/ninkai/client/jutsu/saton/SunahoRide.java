package dev.kiso.ninkai.client.jutsu.saton;

import dev.kiso.ninkai.client.input.move.MoveEngine;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.jutsu.pack.saton.Sunaho;
import dev.kiso.ninkai.mobility.Mobility;
import dev.kiso.ninkai.ninja.NinjaStatus;
import javax.annotation.Nullable;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 砂帆の舵。舟は自分の向きを持ち、進むほど帆がはらむ。曲がると少し流れ、坂では跳ねる。 */
final class SunahoRide {
    private static final double HAJIME = 0.40, NOBI = 0.44;
    private static double vx, vz, vy, nori, hayasa, noboru;
    private static float muki;
    private static boolean riding, jumpHeld, sora;
    @Nullable private static Vec3 ikari;
    private static double nawa;
    private static int ikariNokori, mawaru;

    private SunahoRide() {}

    static void init() {
        var before = MoveEngine.carried;
        MoveEngine.carried = q -> before.test(q) || active(q);
        NeoForge.EVENT_BUS.addListener(MovementInputUpdateEvent.class, SunahoRide::input);
    }

    static boolean active(Player p) {
        return Sunaho.MODE.equals(NinjaStatus.of(p).mode) && p.isAlive() && !p.isPassenger() && !p.isSpectator() && !p.getAbilities().flying && !p.isFallFlying() && !p.isInWater() && Mobility.canAct(p);
    }

    /** 舳先の向き（自分が乗っている時だけ） */
    static boolean noru(Player p) {
        return riding && p.isLocalPlayer();
    }

    static float muki() {
        return muki;
    }

    /** 錨が掛かった: しばらくこの点を軸に回る */
    static void kakaru(Vec3 at, Player p) {
        ikari = at;
        ikariNokori = Sunaho.KAKARU;
        Vec3 d = at.subtract(p.position());
        nawa = Math.max(3.2, d.horizontalDistance() * 0.92);
        Vec3 f = Vec3.directionFromRotation(0, muki);
        mawaru = f.x * d.z - f.z * d.x > 0 ? 1 : -1;
    }

    /** 突風の一押し */
    static void kaze() {
        nori = 1;
        hayasa = Math.max(hayasa, 0.5) + 0.62;
    }

    private static void input(MovementInputUpdateEvent e) {
        if (!(e.getEntity() instanceof LocalPlayer p) || !p.isLocalPlayer()) return;
        if (!active(p)) {
            riding = false;
            ikari = null;
            return;
        }
        Input in = e.getInput();
        Vec3 v = p.getDeltaMovement();
        if (!riding) {
            riding = true;
            muki = p.getYRot();
            vx = v.x;
            vz = v.z;
            vy = 0.14;
            hayasa = v.horizontalDistance();
            nori = noboru = 0;
            sora = false;
            jumpHeld = in.jumping;
            ikari = null;
        } else if (p.horizontalCollision) {
            vx = Math.abs(v.x) < 1.0E-4 ? 0 : vx;
            vz = Math.abs(v.z) < 1.0E-4 ? 0 : vz;
            hayasa = Math.min(hayasa, Math.hypot(vx, vz) + 0.05);
            nori *= 0.8;
        }
        Level l = p.level();
        double x = p.getX(), y = p.getY(), z = p.getZ(), here = Targets.groundY(l, x, y - 0.1, z, 2, 7), top = here;
        for (int i = 1; i <= 3; i++) {
            double g = Targets.groundY(l, x + vx * i * 1.6, y - 0.1, z + vz * i * 1.6, 2, 4);
            if (!Double.isNaN(g) && (Double.isNaN(top) || g > top) && (Double.isNaN(here) || g - here < 1.7)) top = g;
        }
        boolean suna = !Double.isNaN(here) && l.getBlockState(BlockPos.containing(x, here - 0.2, z)).is(BlockTags.SAND);
        // 舵: 見ている方へ舳先が付いてくる。左右の操作でさらに切れる
        float kiru = Mth.clamp(Mth.wrapDegrees(p.getYRot() - muki) * 0.16F, -6.2F, 6.2F) - 4.4F * in.leftImpulse;
        boolean tomeru = in.shiftKeyDown || in.forwardImpulse < 0, susumu = in.forwardImpulse > 0;
        double saidai = (HAJIME + NOBI * nori) * (suna ? 1.24 : 1) * Mobility.agility(p);
        if (ikariNokori > 0 && ikari != null) {
            // 錨の縄に引かれて弧を描く。速さは落ちず、むしろ乗る
            ikariNokori--;
            Vec3 d = new Vec3(x - ikari.x, 0, z - ikari.z);
            double r = Math.max(0.5, d.length());
            Vec3 n = d.scale(1 / r), wa = new Vec3(-n.z * mawaru, 0, n.x * mawaru);
            hayasa = Math.max(hayasa, 0.72);
            Vec3 go = wa.scale(hayasa).add(n.scale(Mth.clamp((nawa - r) * 0.35, -0.5, 0.1)));
            vx = Mth.lerp(0.55, vx, go.x);
            vz = Mth.lerp(0.55, vz, go.z);
            muki = Mth.rotLerp(0.5F, muki, (float) (Mth.atan2(-wa.x, wa.z) * Mth.RAD_TO_DEG));
            Vec3 look = p.getLookAngle();
            // 見ている方へ向いたら、縄を放して飛び出す
            if (ikariNokori < Sunaho.KAKARU - 6 && look.x * wa.x + look.z * wa.z > 0.94) ikariNokori = 0;
            if (ikariNokori == 0) {
                ikari = null;
                hayasa += 0.14;
                nori = Math.max(nori, 0.7);
            }
        } else {
            muki = Mth.wrapDegrees(muki + kiru * (float) Mth.clamp(0.35 + hayasa * 1.5, 0.35, 1) * (sora ? 0.4F : 1));
            nori = Mth.clamp(nori + (susumu ? 1 / 64.0 * (1 - Math.min(1, Math.abs(kiru) / 14)) : -0.03), 0, 1);
            double to = tomeru ? 0 : susumu ? saidai : 0;
            hayasa = Mth.lerp(tomeru ? 0.16 : to > hayasa ? 0.085 : 0.035, hayasa, to);
            Vec3 f = Vec3.directionFromRotation(0, muki);
            double grip = sora ? 0.05 : 0.20;
            vx = Mth.lerp(grip, vx, f.x * hayasa);
            vz = Mth.lerp(grip, vz, f.z * hayasa);
        }
        double height = Double.isNaN(top) ? 99 : y - top, kan = Sunaho.KANPAN;
        if (in.jumping && !jumpHeld && !sora && height < kan + 0.5) {
            vy = 0.60;
            sora = true;
        }
        jumpHeld = in.jumping;
        if (sora) {
            vy = Math.max(vy - 0.068, -1.0);
            if (vy < 0 && height < kan + 0.25) sora = false;
        } else if (height > kan + 0.55) {
            // 坂の頂で地面が離れた: 登っていた勢いのまま跳ねる
            sora = true;
            vy = Math.min(0.78, noboru * 1.15 + 0.10 * hayasa);
        } else vy = Mth.lerp(0.55, vy, Mth.clamp((kan - height) * 0.5, -0.5, 0.60));
        noboru = Mth.lerp(0.35, noboru, sora ? 0 : Math.max(0, vy));
        p.setDeltaMovement(vx, vy, vz);
        p.resetFallDistance();
        p.setSprinting(false);
        in.forwardImpulse = in.leftImpulse = 0;
        in.jumping = in.shiftKeyDown = false;
    }
}
