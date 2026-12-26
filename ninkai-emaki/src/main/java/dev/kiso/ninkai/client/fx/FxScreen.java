package dev.kiso.ninkai.client.fx;

import dev.kiso.ninkai.client.fx.gl.FxShader;
import java.util.Arrays;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 画面全体の演出。大技だけに使う（連射する術では使わない）。どれも「強さが時間で消える」命令で、重ねても強い方が勝つ。
 *
 * <pre>{@code
 * FxScreen.flash(0xFFFFFF, 0.5F, 6);
 * FxScreen.impact(2, false);
 * FxScreen.shake(0.6F, 12, pos);
 * FxScreen.Mode m = FxScreen.mode(FxScreen.Grade.SUNSET, 20, 200, 30);
 * }</pre>
 */
public final class FxScreen {
    /** 色調の型。続く演出（モード・幻術）用 */
    public enum Grade {
        /** 影, 光, 染める割合, 彩度, 明るさ, コントラスト, 墨絵 */
        MONO(0x0B0A10, 0xF6F0E2, 0.92F, 0F, 0F, 0.25F, 0F),
        SUMIE(0x141318, 0xE9DEC4, 0F, 0.2F, 0F, 0F, 1F),
        SUNSET(0x3A0F22, 0xFF9A4A, 0.55F, 0.7F, -0.03F, 0.08F, 0F),
        STORM(0x10152E, 0xB4C2EE, 0.46F, 0.50F, -0.03F, 0.10F, 0F),
        FROST(0x16304E, 0xEAF8FF, 0.55F, 0.35F, 0.02F, 0.03F, 0F),
        GENJUTSU(0x2A0626, 0xFF9AD0, 0.55F, 0.5F, -0.02F, 0.1F, 0F),
        HELL(0x120308, 0xE0452A, 0.80F, 0.15F, -0.04F, 0.18F, 0F),
        NIGHT_EYE(0x05020C, 0x9A86D8, 0.60F, 0.3F, -0.02F, 0.15F, 0F),
        HAWK_EYE(0x101A20, 0xE6F2E4, 0.45F, 0.25F, 0.02F, 0.12F, 0F),
        SAGE(0x1A2414, 0xFFF2C8, 0.30F, 0.85F, 0.02F, 0.03F, 0F);

        final int low, high;
        final float dye, sat, bright, contrast, paper;

        Grade(int low, int high, float dye, float sat, float bright, float contrast, float paper) {
            this.low = low;
            this.high = high;
            this.dye = dye;
            this.sat = sat;
            this.bright = bright;
            this.contrast = contrast;
            this.paper = paper;
        }
    }

    /** 続く色調の取っ手。{@link #end} で抜ける */
    public static final class Mode {
        final Grade grade;
        final int in, out;
        int age, hold;
        float level, last;
        /** 強さの倍率 */
        public float power = 1;
        /** 鮮やかな赤だけを染めずに残す割合（0 で普通の色調） */
        public float red;

        Mode(Grade g, int in, int hold, int out) {
            grade = g;
            this.in = Math.max(1, in);
            this.hold = hold;
            this.out = Math.max(1, out);
        }

        public void end() {
            hold = Math.min(hold < 0 ? Integer.MAX_VALUE : hold, age);
        }
    }

    /** 揺れの受け手（client.camera が登録する）。登録が無ければ自前で視線を揺らす */
    @FunctionalInterface
    public interface ShakeSink {
        void shake(float power, int ticks);
    }

    private static final int FLASH = 0, VIGNETTE = 1, IMPACT = 2, SPEED = 3, BLUR = 4, CHROMA = 5, FROST = 6, INK = 7, FLIP = 8, WAVE = 9, N = 10;
    private static ShakeSink sink;

    private final float[] value = new float[N], prev = new float[N], decay = new float[N], hold = new float[N];
    private int flashColor, vignetteColor, speedColor = 0xFFFFFF;
    private boolean impactInvert;
    private float impactSeed, impactRays = 0.7F;
    private float cx = 0.5F, cy = 0.5F;
    @Nullable private Mode mode, fading;
    float shakePower, shakePrev;
    private int shakeTicks, shakeTotal = 1;
    private float shakeBase;

    FxScreen() {}

    private static FxScreen i() {
        return FxEngine.SCREEN;
    }

    public static void shakeSink(ShakeSink s) {
        sink = s;
    }

    private void put(int k, float v, int holdTicks, int fadeTicks) {
        if (v >= value[k]) {
            value[k] = v;
            prev[k] = v;
            hold[k] = holdTicks;
            decay[k] = v / Math.max(1, fadeTicks);
        }
    }

    // ------------------------------------------------------------ 命令

    /** 一瞬の閃光 */
    public static void flash(int rgb, float power, int ticks) {
        if (FxConfig.photosensitive()) {
            power = Math.min(power, 0.18F);
            ticks = Math.max(ticks, 12);
        }
        FxScreen s = i();
        s.flashColor = rgb;
        s.put(FLASH, power, 0, ticks);
    }

    /** 墨と紙だけの白黒の一瞬。1〜3tick */
    public static void impact(int ticks, boolean invert) {
        if (FxConfig.photosensitive()) return;
        FxScreen s = i();
        s.impactInvert = invert;
        s.impactSeed = (s.impactSeed + 13.7F) % 97F;
        s.put(IMPACT, 1, ticks, 1);
    }

    /** 画面端から中心へ走る集中線 */
    public static void speedLines(float power, int ticks, int rgb) {
        FxScreen s = i();
        s.speedColor = rgb;
        s.put(SPEED, power, Math.max(0, ticks - 6), Math.min(6, ticks));
    }

    /** 中心から外へ流れるぼけ */
    public static void radialBlur(float power, int ticks) {
        i().put(BLUR, power, 0, ticks);
    }

    /** 色が分かれる衝撃 */
    public static void chroma(float power, int ticks) {
        i().put(CHROMA, power, 0, ticks);
    }

    public static void vignette(int rgb, float power, int holdTicks, int fadeTicks) {
        FxScreen s = i();
        s.vignetteColor = rgb;
        s.put(VIGNETTE, power, holdTicks, fadeTicks);
    }

    /** 画面端に付く霜 0..1 */
    public static void frost(float power, int holdTicks, int fadeTicks) {
        i().put(FROST, power, holdTicks, fadeTicks);
    }

    /** 画面端に飛んだ墨 0..1 */
    public static void ink(float power, int holdTicks, int fadeTicks) {
        i().put(INK, power, holdTicks, fadeTicks);
    }

    /** 水鏡のような上下反転 */
    public static void mirror(int ticks) {
        i().put(FLIP, 1, ticks, 5);
    }

    /** 視界のうねり（眩暈・幻術） */
    public static void wave(float power, int holdTicks, int fadeTicks) {
        i().put(WAVE, power, holdTicks, fadeTicks);
    }

    /** 続く色調に入る。hold が負なら {@link Mode#end} まで */
    public static Mode mode(Grade g, int in, int hold, int out) {
        FxScreen s = i();
        if (s.mode != null) s.fading = s.mode;
        return s.mode = new Mode(g, in, hold, out);
    }

    /** 画面の揺れ。power 0.2=小突く 1=大爆発。設定で弱められる */
    public static void shake(float power, int ticks) {
        power *= FxConfig.shake();
        if (power <= 0.01F) return;
        if (sink != null) {
            sink.shake(power, ticks);
            return;
        }
        FxScreen s = i();
        if (power >= s.shakePower) {
            s.shakeBase = s.shakePower = s.shakePrev = power;
            s.shakeTicks = s.shakeTotal = Math.max(1, ticks);
        }
    }

    /** 発生点から離れるほど弱まる揺れ。reach=届く距離 */
    public static void shake(float power, int ticks, Vec3 pos, float reach) {
        shake(power * near(pos, reach), ticks);
    }

    /** カメラから pos までの近さ 1..0 */
    public static float near(Vec3 pos, float reach) {
        double d = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(pos);
        float t = Mth.clamp(1F - (float) (d / reach), 0, 1);
        return t * t * (3 - 2 * t);
    }

    // ------------------------------------------------------------ 内部

    void clear() {
        Arrays.fill(value, 0);
        Arrays.fill(prev, 0);
        mode = fading = null;
        shakePower = shakePrev = 0;
    }

    void tick() {
        for (int k = 0; k < N; k++) {
            prev[k] = value[k];
            if (hold[k] > 0) hold[k]--;
            else value[k] = Math.max(0, value[k] - decay[k]);
        }
        mode = step(mode);
        fading = step(fading);
        if (fading != null) fading.end();
        shakePrev = shakePower;
        if (shakeTicks > 0) {
            shakeTicks--;
            float t = shakeTicks / (float) shakeTotal;
            shakePower = shakeBase * t * t;
        }
    }

    @Nullable
    private static Mode step(@Nullable Mode m) {
        if (m == null) return null;
        m.last = m.level;
        m.age++;
        boolean leaving = m.hold >= 0 && m.age > m.hold + m.in;
        m.level = Mth.clamp(m.level + (leaving ? -1F / m.out : 1F / m.in), 0, 1);
        return leaving && m.level <= 0 && m.last <= 0 ? null : m;
    }

    boolean active() {
        if (mode != null || fading != null) return true;
        for (int k = 0; k < N; k++) {
            if (value[k] > 0.002F || prev[k] > 0.002F) return true;
        }
        return false;
    }

    private float v(int k, float p) {
        return Mth.lerp(p, prev[k], value[k]);
    }

    private static void rgb(FxShader s, String n, int c, float a) {
        s.set(n, (c >> 16 & 255) / 255F, (c >> 8 & 255) / 255F, (c & 255) / 255F, a);
    }

    void upload(FxShader s, float p) {
        s.set("Time", (FxEngine.ticks() % 12000 + p) / 20F);
        rgb(s, "Flash", flashColor, Mth.clamp(v(FLASH, p), 0, 1));
        rgb(s, "Vignette", vignetteColor, v(VIGNETTE, p));
        float[] low = {0, 0, 0}, high = {0, 0, 0};
        float dye = 0, keep = 1, bright = 0, contrast = 0, paper = 0, red = 0, sum = 0;
        for (Mode m : new Mode[] {fading, mode}) {
            if (m == null) continue;
            float l = Mth.lerp(p, m.last, m.level) * m.power;
            l = l * l * (3 - 2 * l);
            for (int k = 0; k < 3; k++) {
                low[k] += (m.grade.low >> 16 - k * 8 & 255) / 255F * l;
                high[k] += (m.grade.high >> 16 - k * 8 & 255) / 255F * l;
            }
            sum += l;
            red = Math.max(red, m.red);
            dye = Math.max(dye, m.grade.dye * l);
            keep = Math.min(keep, 1 - (1 - m.grade.sat) * l);
            bright += m.grade.bright * l;
            contrast += m.grade.contrast * l;
            paper = Math.max(paper, m.grade.paper * l);
        }
        float n = sum > 0 ? 1 / sum : 0;
        s.set("GradeLow", low[0] * n, low[1] * n, low[2] * n, keep).set("GradeHigh", high[0] * n, high[1] * n, high[2] * n, dye)
            .set("Grade", bright, contrast, 0F, paper).set("GradeRed", red, 0F, 0F, 0F);
        s.set("Impact", value[IMPACT] > 0.5F ? 1 : 0, impactInvert ? 1 : 0, impactSeed, impactRays);
        s.set("Speed", v(SPEED, p), cx, cy, 70F);
        rgb(s, "SpeedColor", speedColor, 0.75F);
        s.set("Blur", v(BLUR, p), v(CHROMA, p), cx, cy);
        s.set("Edge", v(FROST, p), v(INK, p), v(FLIP, p), v(WAVE, p));
    }

    /** カメラ担当が受け手を登録していない時だけ使う自前の揺れ（度） */
    float shakeAngle(int axis, float p) {
        float power = Mth.lerp(p, shakePrev, shakePower);
        if (power <= 0.003F) return 0;
        double t = (FxEngine.ticks() + p) * 2.9 + axis * 40;
        return (float) (Math.sin(t) * 0.6 + Math.sin(t * 2.3 + 1.7) * 0.4) * power * 2.6F;
    }
}
