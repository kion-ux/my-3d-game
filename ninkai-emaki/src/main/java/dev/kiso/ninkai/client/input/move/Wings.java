package dev.kiso.ninkai.client.input.move;

import dev.kiso.ninkai.client.camera.CameraKick;
import dev.kiso.ninkai.item.gaitou.Gaitou;
import dev.kiso.ninkai.mobility.WallProbe;
import dev.kiso.ninkai.ninja.MoveState;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 外套の翼（docs/MOTION.md 3-2「滑空」）。空中で Space を長押しすると開き、離すと勢いのまま放れる。
 * 下を向けば速さを溜め、上を向けばその速さを高さに換える。勢いは次の動き（急降下・糸・滑り込み）へそのまま渡る。
 */
final class Wings {
    /** これだけ押し続けたら開く */
    private static final int HOLD = 4;
    private static final double TOP = 1.45, CRUISE = 0.56;

    private static int held;
    /** 宙に出てから押し直したか。地面から跳んだ指のままでは、高い所からしか開かない */
    private static boolean fresh;
    private static boolean open;
    private static double yawRate;

    private Wings() {}

    static void reset() {
        held = 0;
        fresh = open = false;
        yawRate = 0;
    }

    static void timers(LocalPlayer p, boolean jump) {
        if (!jump) {
            held = 0;
            fresh = false;
            return;
        }
        if (held++ == 0) fresh = !p.onGround();
        if (p.onGround()) fresh = false;
    }

    /** 速く落ちている時に押せば、空中跳躍を挟まずその場で開く。落ちた勢いがそのまま前への速さになる */
    static boolean snap(LocalPlayer p, Vec3 v) {
        if (open || p.onGround() || v.y > -0.7 || !Gaitou.worn(p) || WallProbe.groundBelow(p, p.getBoundingBox(), 7) < 2.2) return false;
        held = HOLD;
        fresh = true;
        return true;
    }

    /** この tick、翼で飛ぶか */
    static boolean wants(LocalPlayer p, Vec3 v) {
        if (held < HOLD || MoveEngine.sneakHeld || !Gaitou.worn(p)) return false;
        if (open) return true; // 開いている間は、昇っても閉じない
        if (v.y > 0.08) return false;
        double room = WallProbe.groundBelow(p, p.getBoundingBox(), 7);
        return fresh ? room > 1.3 : room > 5.5;
    }

    static boolean open() {
        return open;
    }

    /** 閉じる。速さは残す */
    static void fold(LocalPlayer p) {
        if (!open) return;
        open = false;
        yawRate = 0;
    }

    static Vec3 step(LocalPlayer p, Vec3 v) {
        Vec3 h = new Vec3(v.x, 0, v.z);
        double s = h.length();
        if (!open) {
            open = true;
            yawRate = 0;
            // 落ちてきた速さの一部は、開いた瞬間に前へ流れる
            s = Math.min(TOP, Math.max(s, 0.30) + Math.max(0, -v.y - 0.2) * 0.42);
            CameraKick.add(v.y < -0.8 ? -4F : -2F, 0F, 0F);
        }
        MoveEngine.momentum = true;
        MoveEngine.setState(MoveState.GLIDE);

        // ---- 舵: 向いた方へ。横のキーで、さらに 35° 切り込む
        Vec3 look = p.getLookAngle();
        Vec3 aim = Vec3.directionFromRotation(0, p.getYRot());
        Vec3 wish = MoveEngine.wish;
        if (wish != Vec3.ZERO) {
            double side = aim.x * wish.z - aim.z * wish.x;
            aim = MoveEngine.turn(aim, side > 0 ? new Vec3(-aim.z, 0, aim.x) : new Vec3(aim.z, 0, -aim.x), 35 * Math.abs(side));
        }
        Vec3 dir = s > 0.05 ? h.normalize() : aim;
        double off = Math.toDegrees(Math.atan2(dir.x * aim.z - dir.z * aim.x, dir.x * aim.x + dir.z * aim.z));
        double limit = Mth.clamp(5.6 - s * 1.9, 2.8, 5.0);
        // 翼は急には回らない。曲がり始めと終わりに、体の傾く間がある
        yawRate = Mth.lerp(0.24, yawRate, Mth.clamp(off * 0.20, -limit, limit));
        double a = yawRate * Mth.DEG_TO_RAD, c = Math.cos(a), n = Math.sin(a);
        dir = new Vec3(dir.x * c - dir.z * n, 0, dir.x * n + dir.z * c);

        // ---- 高さと速さのやりとり
        double up = Mth.clamp(look.y + 0.05, -0.85, 0.62);
        double stall = Math.max(0, 0.40 - s);
        s += -up * 0.030 - 0.0026 * (s / 0.7) * (s / 0.7) - Math.abs(yawRate) * 0.0009;
        if (s < CRUISE && up <= 0.16) s += (CRUISE - s) * 0.03;
        s = Mth.clamp(s, 0.18, TOP);
        double y = up * s * 0.92 - 0.072 - stall * 0.55 - Math.abs(yawRate) * 0.006;
        double rate = v.y < y ? 0.20 : 0.12; // 落ちてきた勢いは、翼がすばやく受け止める
        return new Vec3(dir.x * s, Mth.lerp(rate, v.y, y), dir.z * s);
    }
}
