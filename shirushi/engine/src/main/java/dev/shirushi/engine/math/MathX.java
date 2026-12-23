package dev.shirushi.engine.math;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/** よく使う小さな数式。 */
public final class MathX {
    public static final float PI = (float) Math.PI;
    public static final float TAU = PI * 2f;
    public static final float DEG = PI / 180f;

    private MathX() {}

    public static float clamp(float v, float lo, float hi) { return v < lo ? lo : Math.min(v, hi); }

    public static float sat(float v) { return v < 0f ? 0f : Math.min(v, 1f); }

    public static float lerp(float a, float b, float t) { return a + (b - a) * t; }

    public static double lerp(double a, double b, double t) { return a + (b - a) * t; }

    /** 値 v が a..b のどこにあるかを 0..1 で返す（範囲外は丸める）。 */
    public static float phase(float v, float a, float b) { return a == b ? (v >= b ? 1f : 0f) : sat((v - a) / (b - a)); }

    public static float smooth(float t) { t = sat(t); return t * t * (3f - 2f * t); }

    public static float smoothstep(float a, float b, float v) { return smooth(phase(v, a, b)); }

    /** 立ち上がり→保持→立ち下がりの台形。in/out は秒。 */
    public static float envelope(float t, float in, float hold, float out) {
        if (t < 0f) return 0f;
        if (t < in) return smooth(t / in);
        t -= in;
        if (t < hold) return 1f;
        t -= hold;
        return t < out ? 1f - smooth(t / out) : 0f;
    }

    /** フレームレートに依存しない指数追従。rate が大きいほど速い。 */
    public static float damp(float from, float to, float rate, float dt) {
        return to + (from - to) * (float) Math.exp(-rate * dt);
    }

    public static float wrapRad(float a) {
        a = (a + PI) % TAU;
        if (a < 0f) a += TAU;
        return a - PI;
    }

    public static float sin(float a) { return (float) Math.sin(a); }

    public static float cos(float a) { return (float) Math.cos(a); }

    /** dir に垂直な二軸を作る（粒子の円錐放出や管の断面に使う）。 */
    public static void basis(Vector3f dir, Vector3f outU, Vector3f outV) {
        if (Math.abs(dir.y) < 0.95f) outU.set(0, 1, 0).cross(dir).normalize();
        else outU.set(1, 0, 0).cross(dir).normalize();
        outV.set(dir).cross(outU).normalize();
    }

    /** +Z を dir に向ける回転（上は極力 +Y）。 */
    public static Quaternionf lookZ(Vector3f dir, Quaternionf out) {
        float yaw = (float) Math.atan2(dir.x, dir.z);
        float pitch = (float) Math.atan2(-dir.y, Math.sqrt(dir.x * dir.x + dir.z * dir.z));
        return out.rotationYXZ(yaw, pitch, 0f);
    }

    /** #RRGGBB または 0xRRGGBB を 0..1 の成分へ。 */
    public static Vector3f rgb(int hex) {
        return new Vector3f(((hex >> 16) & 255) / 255f, ((hex >> 8) & 255) / 255f, (hex & 255) / 255f);
    }
}
