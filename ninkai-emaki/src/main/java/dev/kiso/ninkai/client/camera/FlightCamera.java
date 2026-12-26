package dev.kiso.ninkai.client.camera;

import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.client.fx.wind.Wires;
import dev.kiso.ninkai.client.input.move.MoveEngine;
import dev.kiso.ninkai.mobility.wire.WireRules;
import dev.kiso.ninkai.ninja.MoveState;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 飛ぶ時の画面。体を吊る糸の向きへ、ばねで傾く。速さで画角が開き、三人称では体から引く。
 * 数字はすべて「いまの速さ」と「糸の向き」だけから決まるので、振られる限り止まらずに動き続ける。
 */
public final class FlightCamera {
    /** 傾きの上限（度） */
    static final double FIRST = 14, THIRD = 32;

    private static double roll, rollV, rush, fly, coil;
    /** 横への瞬身の傾き。硬めのばねで一気に倒れ、戻りに一度だけ行き過ぎる */
    private static double side, sideV;
    /** 壁を蹴って折り返した時の傾き。次に蹴るまで、ゆっくり戻る */
    private static double kick;
    private static int kickTick;

    private FlightCamera() {}

    static void clear() {
        roll = rollV = rush = fly = coil = kick = side = sideV = 0;
    }

    static void advance(double dt, @Nullable LocalPlayer p, float partial) {
        if (p == null) {
            clear();
            return;
        }
        MoveState m = MoveEngine.state();
        boolean swing = m == MoveState.SWING, air = m == MoveState.WIRE_AIR, open = m == MoveState.DIVE || m == MoveState.FLOW_AIR || m == MoveState.GLIDE;
        Vec3 v = MoveEngine.motionO().lerp(MoveEngine.motion(), partial);
        double speed = v.length();
        boolean carried = !NinjaStatus.of(p).ninjaMode || p.getAbilities().flying || p.isFallFlying() || p.isPassenger() || p.isSpectator();
        double go = carried ? 0 : (swing || air || open || m == MoveState.DASH ? speed : v.horizontalDistance()) * 20, sway = carried ? 0 : MoveEngine.dashSway(p);
        go *= 1 - 0.55 * Math.min(1, Math.abs(sway)); // 横へ走る間は、奥へ吸い込まれる広がりを抑える
        rush += (go - rush) * CameraClock.approach(go > rush ? 10 : 7, dt);
        coil += ((m == MoveState.LEAP_CHARGE ? MoveEngine.jumpCharge() : 0) - coil) * CameraClock.approach(m == MoveState.LEAP_CHARGE ? 8 : 16, dt);
        double far = swing || air ? 0.45 + 0.55 * Mth.clamp((speed - 0.4) / 1.0, 0, 1) : m == MoveState.DIVE || m == MoveState.GLIDE ? 0.6 : open ? 0.5 * Mth.clamp((speed - 0.7) / 0.6, 0, 1) : 0;
        fly += (far - fly) * CameraClock.approach(swing || air ? 3.2 : 4.5, dt);

        double want = 0;
        Wires w = Wires.peek(p);
        if (swing && w != null) {
            Vec3 a = w.anchor(partial);
            if (a != null) {
                Vec3 r = a.subtract(p.getPosition(partial).add(0, WireRules.GRIP, 0));
                float yaw = p.getViewYRot(partial);
                Vec3 right = Vec3.directionFromRotation(0, yaw + 90), ahead = Vec3.directionFromRotation(0, yaw);
                double x = r.x * right.x + r.z * right.z, y = Math.max(r.y, 0) + Math.abs(r.x * ahead.x + r.z * ahead.z) * 0.25 + 2;
                // 弧の底ほど強く吊られる
                double load = w.bow() ? 0 : w.zip() ? 0.5 : 0.72 + 0.38 * Mth.clamp(speed / 1.1, 0, 1);
                want = Math.toDegrees(Math.atan2(x, y)) * 1.35 * load;
                // 真上近くに掛かっても、持つ手の側へは少し傾く
                if (!w.bow()) want += (w.left() ? -5 : 5) * load;
            }
        }
        kick *= Math.exp(-dt * (m == MoveState.FLOW_AIR ? 1.6 : 7));
        // 向きが急に変わる時も、曲がる内側へ少し
        if (swing || air || open || m == MoveState.SLIDE) {
            Vec3 o = MoveEngine.motionO(), n = MoveEngine.motion();
            double turn = o.x * n.z - o.z * n.x, len = Math.max(0.05, o.horizontalDistance() * n.horizontalDistance());
            want += Mth.clamp(turn / len, -0.35, 0.35) * 26 * Mth.clamp(speed, 0, 1);
            if (m == MoveState.FLOW_AIR && Math.abs(turn) > 0.12 && Math.abs(turn / len) > 0.4 && p.tickCount - kickTick > 3) {
                kick = Math.copySign(17, turn);
                kickTick = p.tickCount;
            }
        }
        want += kick;
        double lean = 10.5;
        if (Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
            want *= 0.44;
            lean = 7.5;
        }
        want = Mth.clamp(want, -THIRD, THIRD);
        int n = Math.max(1, (int) Math.ceil(dt / 0.008));
        double h = dt / n, w0 = swing ? 8.2 : 9.5, z = swing ? 0.72 : 0.86;
        for (int i = 0; i < n; i++) {
            rollV += (w0 * w0 * (want - roll) - 2 * z * w0 * rollV) * h;
            roll += rollV * h;
            sideV += (15 * 15 * (sway * lean - side) - 2 * 0.52 * 15 * sideV) * h;
            side += sideV * h;
        }
    }

    /** 傾き（度） */
    static double roll() {
        return roll + side;
    }

    /** 三人称で引く割合 0..1 */
    static double away() {
        return fly;
    }

    /** 画角の広がり（最大 +22%） */
    static double wide() {
        return 0.22 * (1 - Math.exp(-Math.max(0, rush / 20 - 0.22) * 2.3)) - 0.08 * coil;
    }

    /** なめらかにした速さ（ブロック/秒） */
    public static double rush() {
        return rush;
    }

    public static double seconds() {
        return CameraClock.seconds();
    }
}
