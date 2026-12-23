package dev.shirushi.engine.math;

import org.joml.Vector3f;

/** 種から決まる高速乱数。サーバーとクライアント、撮影のたびに同じ絵になるようにする。 */
public final class Rand {
    private long s;

    public Rand(long seed) { this.s = mix(seed ^ 0x9E3779B97F4A7C15L); if (s == 0) s = 1; }

    private static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    public long nextLong() {
        s ^= s << 13; s ^= s >>> 7; s ^= s << 17;
        return s;
    }

    /** 0以上1未満。 */
    public float next() { return (nextLong() >>> 40) * 0x1.0p-24f; }

    public float range(float a, float b) { return a + (b - a) * next(); }

    /** -1..1 */
    public float sym() { return next() * 2f - 1f; }

    public int nextInt(int n) { return (int) ((nextLong() >>> 33) % n); }

    public boolean chance(float p) { return next() < p; }

    public float gauss() {
        float u = Math.max(1e-7f, next()), v = next();
        return (float) (Math.sqrt(-2 * Math.log(u)) * Math.cos(MathX.TAU * v));
    }

    public Vector3f onSphere(Vector3f out) {
        float z = sym(), a = next() * MathX.TAU, r = (float) Math.sqrt(Math.max(0, 1 - z * z));
        return out.set(r * MathX.cos(a), z, r * MathX.sin(a));
    }

    public Vector3f inSphere(Vector3f out) {
        float r = (float) Math.cbrt(next());
        return onSphere(out).mul(r);
    }

    /** dir を中心に半頂角 rad の円錐内の向き。 */
    public Vector3f inCone(Vector3f dir, float rad, Vector3f out) {
        float cosMin = MathX.cos(rad);
        float z = cosMin + (1f - cosMin) * next();
        float a = next() * MathX.TAU, r = (float) Math.sqrt(Math.max(0, 1 - z * z));
        Vector3f u = new Vector3f(), v = new Vector3f();
        MathX.basis(dir, u, v);
        float cu = r * MathX.cos(a), cv = r * MathX.sin(a);
        return out.set(dir.x * z + u.x * cu + v.x * cv, dir.y * z + u.y * cu + v.y * cv, dir.z * z + u.z * cu + v.z * cv);
    }

    /** 水平面の円周上（y=0）。 */
    public Vector3f onCircle(Vector3f out) {
        float a = next() * MathX.TAU;
        return out.set(MathX.cos(a), 0, MathX.sin(a));
    }
}
