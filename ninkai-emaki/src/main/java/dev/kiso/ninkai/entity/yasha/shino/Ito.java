package dev.kiso.ninkai.entity.yasha.shino;

import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * 止まった雨の中に引かれる斬り筋。種が同じなら、当てる側と見せる側で同じ線になる。
 * 筋は縦に立つ面で、中心 at のそばを yaw の向きに貫く。厚み {@link #WIDE} の内にいれば斬られる。
 */
public record Ito(Vec3 at, Vec3 dir, float tilt, double half) {
    /** 筋からこれより離れていれば当たらない（ブロック） */
    public static final double WIDE = 0.62;
    /** 筋の長さの半分 */
    public static final double LONG = 11;

    public Ito(Vec3 at, Vec3 dir, float tilt) {
        this(at, dir, tilt, LONG);
    }

    public static Ito[] draw(Vec3 center, int seed, int n) {
        RandomSource r = RandomSource.create(seed * 341873128712L + 7);
        Ito[] o = new Ito[n];
        double base = r.nextDouble() * Math.PI;
        for (int i = 0; i < n; i++) {
            // 一本目は必ず足元を通る。残りは扇のように向きをずらし、間に立てる隙間を残す
            double a = base + Math.PI * i / n + (r.nextDouble() - 0.5) * 0.3, off = i == 0 ? 0 : (r.nextBoolean() ? 1 : -1) * (0.5 + r.nextDouble() * 2.2);
            Vec3 d = new Vec3(Math.cos(a), 0, Math.sin(a));
            o[i] = new Ito(center.add(-d.z * off, 0, d.x * off), d, (float) ((r.nextDouble() - 0.5) * 0.9));
        }
        return o;
    }

    /** 足元 p がこの筋の上にあるか。wide=体の幅の半分 */
    public boolean crosses(Vec3 p, double wide) {
        Vec3 q = p.subtract(at);
        double along = q.x * dir.x + q.z * dir.z, side = Math.abs(q.x * dir.z - q.z * dir.x);
        return Math.abs(along) < half && side < WIDE + wide * 0.5;
    }
}
