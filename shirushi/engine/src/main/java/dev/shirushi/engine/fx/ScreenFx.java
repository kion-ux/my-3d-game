package dev.shirushi.engine.fx;

import dev.shirushi.engine.math.MathX;
import dev.shirushi.engine.math.Noise;
import org.joml.Vector3d;
import org.joml.Vector3f;

/** 画面全体の演出。揺れ・閃光・放射ブラー・色収差・衝撃コマ・集中線・心眼。 */
public final class ScreenFx {
    public enum Impact {
        /** 白い紙に黒い墨。 */ PAPER,
        /** 黒地に白い線。 */ INK,
        /** 朱一色と墨。 */ VERMILION
    }

    /** 設定で下げられる倍率。 */
    public float shakeScale = 1f, flashScale = 1f;
    /** 点滅軽減。衝撃コマと強い閃光を穏やかな周辺減光へ置き換える。 */
    public boolean reduceFlashing;

    private float trauma, time;
    private float flash, flashDur; private final Vector3f flashColor = new Vector3f(1);
    private float blur, blurDur, blurPeak; final Vector3d focus = new Vector3d(); boolean hasFocus;
    private float chroma, chromaDur, chromaPeak;
    private float impact, impactDur; private Impact impactMode = Impact.PAPER; private float impactSeed;
    private float lines, linesDur, linesPeak; private final Vector3f linesColor = new Vector3f(1);
    private float vig, vigDur, vigPeak; private final Vector3f vigColor = new Vector3f();
    /** 心眼。0..1。外から毎フレーム設定する。 */
    public float ink;
    /** 持続する色抜き 0..1（外から設定）。 */
    public float desaturate;

    /** 揺れを足す。0.2=小突き 0.5=爆発 0.9=大技。at が遠いほど弱い。 */
    public void shake(float amount) { trauma = Math.min(1f, trauma + amount * shakeScale); }

    public void shakeAt(float amount, double distance, float range) {
        float k = 1f - MathX.sat((float) distance / range);
        shake(amount * k * k);
    }

    public void flash(int rgb, float strength, float dur) {
        strength *= flashScale * (reduceFlashing ? 0.25f : 1f);
        if (strength > flashNow()) { flash = strength; flashDur = dur; flashAge = 0; flashColor.set(MathX.rgb(rgb)); }
    }
    private float flashAge, blurAge, chromaAge, impactAge, linesAge, vigAge;

    private float flashNow() { return flashDur <= 0 ? 0 : flash * sq(1 - MathX.sat(flashAge / flashDur)); }

    /** 世界座標 at を中心に放射状にぼかす。 */
    public void radialBlur(Vector3d at, float strength, float dur) { blurPeak = strength; blurDur = dur; blurAge = 0; focus.set(at); hasFocus = true; }

    public void chroma(float strength, float dur) { chromaPeak = strength; chromaDur = dur; chromaAge = 0; }

    /** 白黒二値の衝撃コマ。0.05〜0.12秒。奥義や会心にだけ使う。 */
    public void impact(Impact mode, float dur, Vector3d at) {
        if (reduceFlashing) { vignette(0x000000, 0.45f, 0.35f); return; }
        impactMode = mode; impactDur = dur; impactAge = 0; impactSeed = (impactSeed + 1.37f) % 97f; focus.set(at); hasFocus = true;
    }

    public void speedLines(int rgb, float strength, float dur, Vector3d at) {
        linesPeak = strength; linesDur = dur; linesAge = 0; linesColor.set(MathX.rgb(rgb));
        if (at != null) { focus.set(at); hasFocus = true; } else hasFocus = false;
    }

    public void vignette(int rgb, float strength, float dur) { vigPeak = strength; vigDur = dur; vigAge = 0; vigColor.set(MathX.rgb(rgb)); }

    public void update(float dt) {
        time += dt;
        trauma = Math.max(0, trauma - dt * 1.35f);
        flashAge += dt; blurAge += dt; chromaAge += dt; impactAge += dt; linesAge += dt; vigAge += dt;
        blur = tail(blurPeak, blurAge, blurDur);
        chroma = tail(chromaPeak, chromaAge, chromaDur);
        lines = tail(linesPeak, linesAge, linesDur);
        vig = vigDur <= 0 ? 0 : vigPeak * MathX.envelope(vigAge, vigDur * 0.15f, vigDur * 0.25f, vigDur * 0.6f);
        impact = impactDur > 0 && impactAge < impactDur ? 1f : 0f;
    }

    private static float tail(float peak, float age, float dur) { return dur <= 0 || age >= dur ? 0 : peak * sq(1 - age / dur); }

    private static float sq(float v) { return v * v; }

    /** カメラの揺れ。xyz=回転[rad]（ピッチ・ヨー・ロール）。 */
    public Vector3f shakeRotation(Vector3f out) {
        float s = trauma * trauma * 0.075f, t = time * 24f;
        return out.set(Noise.perlin(t, 1.3f, 0) * s, Noise.perlin(t, 9.1f, 4) * s, Noise.perlin(t, 5.7f, 8) * s * 1.4f);
    }

    /** カメラの揺れ。位置[ブロック]。 */
    public Vector3f shakeOffset(Vector3f out) {
        float s = trauma * trauma * 0.32f, t = time * 21f;
        return out.set(Noise.perlin(t, 21.3f, 2) * s, Noise.perlin(t, 29.1f, 6) * s, Noise.perlin(t, 37.7f, 3) * s);
    }

    public boolean active() {
        return flashNow() > 0.002f || blur > 0.002f || chroma > 0.002f || impact > 0 || lines > 0.002f || vig > 0.002f || ink > 0.002f || desaturate > 0.002f;
    }

    float flashAmount() { return flashNow(); }
    Vector3f flashColor() { return flashColor; }
    float blurAmount() { return blur; }
    float chromaAmount() { return chroma; }
    float impactAmount() { return impact; }
    int impactModeIndex() { return impactMode.ordinal(); }
    float impactSeed() { return impactSeed; }
    float linesAmount() { return lines; }
    Vector3f linesColor() { return linesColor; }
    float vignetteAmount() { return vig; }
    Vector3f vignetteColor() { return vigColor; }
    float time() { return time; }

    public void reset() { trauma = flash = blurDur = chromaDur = impactDur = linesDur = vigDur = 0; ink = desaturate = 0; }
}
