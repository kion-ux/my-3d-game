package dev.kiso.ninkai.client.gui.kit;

/** 動きの小道具。時間は秒、値は 0..1 が基本。 */
public final class Motion {
    private Motion() {}

    /** フレームレートに依存しない追従。rate が大きいほど速い（10=約0.1秒で6割） */
    public static float approach(float now, float target, float dt, float rate) {
        float v = now + (target - now) * (1F - (float) Math.exp(-rate * dt));
        return Math.abs(target - v) < 1.0E-3F ? target : v;
    }

    /** 一定の速さで近づく */
    public static float toward(float now, float target, float step) {
        return now < target ? Math.min(target, now + step) : Math.max(target, now - step);
    }

    public static float clamp(float t) {
        return t < 0F ? 0F : Math.min(t, 1F);
    }

    /** t が [a,b] を通る間に 0→1 */
    public static float span(float t, float a, float b) {
        return clamp((t - a) / (b - a));
    }

    public static float smooth(float t) {
        t = clamp(t);
        return t * t * (3F - 2F * t);
    }

    public static float outCubic(float t) {
        t = 1F - clamp(t);
        return 1F - t * t * t;
    }

    public static float outExpo(float t) {
        t = clamp(t);
        return t >= 1F ? 1F : 1F - (float) Math.pow(2, -10 * t);
    }

    public static float inCubic(float t) {
        t = clamp(t);
        return t * t * t;
    }

    /** 行き過ぎて戻る */
    public static float outBack(float t) {
        t = clamp(t) - 1F;
        return 1F + 2.4F * t * t * t + 1.4F * t * t;
    }

    /** 捺印: 大きい所から落ちてきて、わずかに沈んで止まる。戻り値は大きさの倍率 */
    public static float stamp(float t) {
        if (t >= 1F) return 1F;
        if (t < 0.45F) return 1.9F - 1.02F * inCubic(t / 0.45F);
        return 1F - 0.12F * (float) Math.cos((t - 0.45F) / 0.55F * Math.PI / 2);
    }

    /** 減衰する揺れ -1..1 */
    public static float shake(float seconds, float length) {
        if (seconds < 0F || seconds >= length) return 0F;
        return (float) Math.sin(seconds * 62F) * (1F - seconds / length);
    }

    /** 0..1 を行き来する。period 秒で1往復 */
    public static float pulse(float seconds, float period) {
        return 0.5F + 0.5F * (float) Math.sin(seconds / period * Math.PI * 2);
    }
}
