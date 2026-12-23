package dev.shirushi.engine.math;

/** 減衰ばね。揺れ・遅れ・跳ね返りの表現に使う。 */
public final class Spring {
    public float value, velocity, target;
    private final float omega, zeta;

    /** @param hz 固有振動数 @param damping 1で臨界減衰、小さいほど揺れる */
    public Spring(float hz, float damping) { this.omega = MathX.TAU * hz; this.zeta = damping; }

    public float step(float dt) {
        int n = Math.max(1, (int) Math.ceil(dt / 0.008f));
        float h = dt / n;
        for (int i = 0; i < n; i++) {
            velocity += (omega * omega * (target - value) - 2f * zeta * omega * velocity) * h;
            value += velocity * h;
        }
        return value;
    }

    public void snap(float v) { value = target = v; velocity = 0; }
}
