package dev.kiso.ninkai.client.anim.body;

/** 減衰する1本のばね。時間は tick。固定の細かい刻みで進めるので、コマ数が違っても同じ動きになる */
final class Spring {
    private final float w, z;
    float x, v, to;

    /** @param hz 1秒あたりの揺れの回数 @param damping 1=揺れずに戻る */
    Spring(float hz, float damping) {
        this.w = hz * (float) Math.PI * 2F / 20F;
        this.z = damping;
    }

    void step(float h) {
        v += (-w * w * (x - to) - 2F * z * w * v) * h;
        x += v * h;
    }

    /** ちょうど peak まで振れるだけの勢いを足す */
    void hit(float peak) {
        double r = Math.sqrt(1 - Math.min(z, 0.99F) * Math.min(z, 0.99F));
        v += peak * w * (float) Math.exp(z / r * Math.acos(z));
    }

    void limit(float max) {
        if (Math.abs(x) > max) {
            x = Math.copySign(max, x);
            if (x * v > 0F) v *= 0.3F;
        }
    }

    /** 刻みの端数ぶん先を読んだ値 */
    float at(float rest) {
        return x + v * rest;
    }

    void reset() {
        x = to;
        v = 0F;
    }
}
