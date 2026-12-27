package dev.kiso.ninkai.client.fx.stage;

import com.mojang.blaze3d.platform.NativeImage;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxShared;
import dev.kiso.ninkai.client.fx.FxStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;

/**
 * 奥義の舞台装置。レシピ（{@code FxRegistry} の中）から呼べば、術が見えている人みんなの画面に掛かる。
 * 空・霧・雲・地面の光は、いくつ重なっても混ざり、離れるほど薄くなり、必ず元へ戻る。
 *
 * <pre>
 * Sky sky = Stage.sky(c.pos, 90, ARASHI, 8, 60, 60).glowAt(top);   // 空を塗り替える
 * Stage.shine(() -> ball, 30, 0xFFB050, 1.6F, 2, 20, 20);          // 体の片側と輪郭を術の色に
 * Stage.bloom(at, 60, 0xFFD890, 1F, 1, 6, 14);                     // 明るい所がにじむ
 * if (c.mine()) Stage.kage(AKA, at);                              // 影絵
 * if (c.mine()) Stage.hush(4);                                    // 音が消える
 * if (c.mine()) Stage.quiet(40);                                  // 名札・術の札・照準が消える
 * </pre>
 */
public final class Stage {
    private static final List<Sky> SKIES = new ArrayList<>();
    static final List<Glow> SHINES = new ArrayList<>();
    private static final List<Glow> BLOOMS = new ArrayList<>();
    private static final float[] TONE = new float[SkyTone.N];
    private static float skyWeight;
    private static Vec3 skyGlow = new Vec3(0, 1, 0);
    @Nullable private static ClientLevel level;
    @Nullable private static Kage kage;
    @Nullable private static Supplier<Vec3> kageFocus;
    private static int kageAge, hush, hushTotal, quiet;
    private static boolean hushed;
    private static long time;

    private Stage() {}

    // ------------------------------------------------------------ 使う側

    /**
     * 空を塗り替える。
     * @param reach これより遠い人には掛からない（35 % 内側から薄れ始める）
     * @param in 入り 6〜16 tick @param hold 負なら {@link Sky#end} まで @param out 戻り。60 tick が標準
     */
    public static Sky sky(Vec3 center, float reach, SkyTone tone, int in, int hold, int out) {
        Sky s = new Sky(center, reach, tone, in, hold, out);
        SKIES.add(s);
        if (SKIES.size() > 6) SKIES.getFirst().end();
        return s;
    }

    /** 体の照り返し。光の側の面が染まり、輪郭が光り、反対側が沈む。術の模型にも掛かる。power 0.6=焚き火 1.5=大技 3=爆発 */
    public static Glow shine(Supplier<Vec3> at, float reach, int rgb, float power, int in, int hold, int out) {
        Glow g = new Glow(at, reach, rgb, power, in, hold, out);
        SHINES.add(g);
        return g;
    }

    /** 光の溢れ。画面の明るい所がにじみ、術そのものの光のにじみも強まる。power 0.4=溜め 1=爆発 */
    public static Glow bloom(FxContext c, Supplier<Vec3> at, float reach, int rgb, float power, int in, int hold, int out) {
        Glow g = new Glow(at, reach, rgb, power, in, hold, out);
        BLOOMS.add(g);
        // 画面の処理が使えない時の代わり
        FxStyle veil = FxStyle.glow().ramp(FxRamp.from(rgb)).heat(0.9F).glow(1).bloom(0).soft(0);
        if (hold >= 0) c.draw(in + hold + out, (d, t, age) -> {
            if (!FxShared.bloom()) d.billboard(veil.alpha(0.55F * g.level(d.partial()) * Math.min(1, g.power)), at.get(), reach * 0.22F, 0);
        });
        return g;
    }

    /** 影絵。術者本人だけに出すこと（c.mine() で囲む）。focus=筋の集まる点 */
    public static void kage(Kage k, Supplier<Vec3> focus) {
        if (FxShared.photosensitive() || FxShared.shaderPack()) return;
        kage = k;
        kageFocus = focus;
        kageAge = 0;
    }

    /** 音がいったん消える（爆発の直前）。4 tick が標準 */
    public static void hush(int ticks) {
        hush = hushTotal = ticks;
    }

    /** 見せ場の間、術者本人の画面から名札・術の札・目盛り・照準を消す。{@link dev.kiso.ninkai.client.camera.CutList} の A級・S級は自分で呼ぶ。ticks を過ぎれば必ず戻る */
    public static void quiet(int ticks) {
        quiet = Math.max(quiet, ticks);
    }

    /** 見せ場をやめて、画面の表示をすぐ戻す */
    public static void loud() {
        quiet = 0;
    }

    public static boolean isQuiet() {
        return quiet > 0;
    }

    /** 今この場所の空がどれだけ塗り替わっているか 0..1 */
    public static float skyWeight() {
        return skyWeight;
    }

    // ------------------------------------------------------------ 内部

    public static void init() {
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> tick());
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, RenderLevelStageEvent.class, e -> StageGl.stage(e, true));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, RenderLevelStageEvent.class, e -> StageGl.stage(e, false));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, ViewportEvent.ComputeFogColor.class, e -> {
            mix((float) e.getPartialTick(), e.getCamera().getPosition());
            float w = skyWeight * 0.94F;
            if (w <= 0.002F || e.getCamera().getFluidInCamera() != FogType.NONE) return;
            e.setRed(Mth.lerp(w, e.getRed(), TONE[6]));
            e.setGreen(Mth.lerp(w, e.getGreen(), TONE[7]));
            e.setBlue(Mth.lerp(w, e.getBlue(), TONE[8]));
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ViewportEvent.ComputeFov.class, e -> {
            if (e.usedConfiguredFov()) StageGl.fov(e.getFOV());
        });
        NeoForge.EVENT_BUS.addListener(RenderNameTagEvent.class, e -> {
            if (quiet > 0 || SakugaGl.drawing()) e.setCanRender(TriState.FALSE);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, ViewportEvent.RenderFog.class, e -> {
            float h = TONE[31] * skyWeight;
            if (h <= 0.01F || e.getCamera().getFluidInCamera() != FogType.NONE) return;
            e.setNearPlaneDistance(e.getNearPlaneDistance() * (1 - 0.8F * h));
            e.setFarPlaneDistance(e.getFarPlaneDistance() * (1 - 0.55F * h));
            e.setCanceled(true);
        });
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != level) {
            level = mc.level;
            SKIES.clear();
            SHINES.clear();
            BLOOMS.clear();
            kage = null;
            hush = quiet = 0;
            Sakuga.clear();
        }
        sound(mc);
        if (level == null || mc.isPaused() || !level.tickRateManager().runsNormally()) return;
        time++;
        if (quiet > 0) quiet--;
        Sakuga.tick();
        SKIES.removeIf(Env::tick);
        SHINES.removeIf(Env::tick);
        BLOOMS.removeIf(Env::tick);
        if (kage != null && ++kageAge >= kage.length()) kage = null;
    }

    private static void sound(Minecraft mc) {
        if (hush > 0) {
            float t = hush-- / (float) hushTotal;
            hushed = true;
            mc.getSoundManager().updateSourceVolume(SoundSource.MASTER, mc.options.getSoundSourceVolume(SoundSource.MASTER) * (t > 0.99F ? 0.35F : 0.04F));
        } else if (hushed) {
            hushed = false;
            mc.getSoundManager().updateSourceVolume(SoundSource.MASTER, mc.options.getSoundSourceVolume(SoundSource.MASTER));
        }
    }

    /** このフレームの空を混ぜ合わせる */
    private static void mix(float partial, Vec3 cam) {
        float sum = 0;
        java.util.Arrays.fill(TONE, 0);
        Vec3 g = Vec3.ZERO;
        for (Sky s : SKIES) {
            float w = s.weight(cam, partial);
            if (w <= 0.001F) continue;
            sum += w;
            for (int i = 0; i < TONE.length; i++) TONE[i] += s.tone.v[i] * w;
            Vec3 at = s.glow == null ? null : s.glow.get();
            g = g.add((at == null ? new Vec3(0, 1, 0) : at.subtract(cam).normalize()).scale(w));
        }
        if (sum > 0) for (int i = 0; i < TONE.length; i++) TONE[i] /= sum;
        // 空から空へ移る間に、元の空（月や夕日）が透けないようにする
        skyWeight = Math.min(1, sum);
        skyGlow = g.lengthSqr() < 1e-6 ? new Vec3(0, 1, 0) : g.normalize();
    }

    static float[] tone() {
        return TONE;
    }

    static Vec3 skyGlow() {
        return skyGlow;
    }

    static float seconds(float partial) {
        return (time % 72000 + partial) / 20F;
    }

    /** 雲の色（Mixin から） */
    public static Vec3 cloudColor(Vec3 was) {
        float w = skyWeight;
        if (w <= 0.002F) return was;
        return was.lerp(new Vec3(Mth.lerp(0.4, TONE[15], TONE[18]), Mth.lerp(0.4, TONE[16], TONE[19]), Mth.lerp(0.4, TONE[17], TONE[20])), w * 0.92);
    }

    /** 塗った空の前では、バニラの四角い雲を出さない（Mixin から） */
    public static boolean hidesClouds() {
        return skyWeight > 0.5F && !FxShared.shaderPack();
    }

    /** 明るさの表（横=灯り 縦=空の明るさ、16×16）を、空の光で染める（Mixin から） */
    public static void light(NativeImage table) {
        if (skyWeight <= 0.002F) return;
        float r = TONE[21], g = TONE[22], b = TONE[23], n = Math.max(0.35F, r * 0.3F + g * 0.55F + b * 0.15F);
        for (int sky = 0; sky < 16; sky++) {
            float open = sky / 15F, fill = TONE[30] * open;
            for (int block = 0; block < 16; block++) {
                int c = table.getPixelRGBA(block, sky); // 0xAABBGGRR
                float x = (c & 255) / 255F, y = (c >> 8 & 255) / 255F, z = (c >> 16 & 255) / 255F;
                float lum = Math.max(x * 0.3F + y * 0.55F + z * 0.15F, fill) / n * 0.92F * (1 - TONE[32] * (1 - block / 20F));
                // 屋根の下や地下でも、わずかに色が回る。松明の明かりは松明の色を残す
                float k = skyWeight * TONE[29] * (0.25F + 0.75F * open) * (1 - 0.5F * block / 15F), f = fill * skyWeight * 0.5F;
                table.setPixelRGBA(block, sky, 0xFF000000 | byteOf(Mth.lerp(k, x, r * lum), r * f) | byteOf(Mth.lerp(k, y, g * lum), g * f) << 8 | byteOf(Mth.lerp(k, z, b * lum), b * f) << 16);
            }
        }
    }

    private static int byteOf(float v, float least) {
        return (int) (Mth.clamp(Math.max(v, least), 0, 1) * 255);
    }

    /** 術そのもののにじみの倍率（FxPipeline から） */
    public static float bloomGain() {
        return 1 + 1.3F * bloomLevel(1);
    }

    /** 遠い大物が霧に消えないよう、術の層だけ霧を遠ざける倍率（FxPipeline から） */
    public static float fogStretch() {
        return 1 + 3 * skyWeight;
    }

    static int bloomColor = 0xFFFFFF;

    static float bloomLevel(float partial) {
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        float best = 0;
        for (Glow g : BLOOMS) {
            float v = g.level(partial) * g.power * near(g, cam);
            if (v > best) {
                best = v;
                bloomColor = g.rgb;
            }
        }
        return Math.min(best, FxShared.photosensitive() ? 0.35F : 1.5F);
    }

    static float near(Glow g, Vec3 cam) {
        return (float) Mth.clamp((1 - cam.distanceTo(g.at.get()) / g.reach) / 0.4, 0, 1);
    }

    @Nullable
    static Kage.Koma koma() {
        if (kage == null) return null;
        int a = kageAge;
        for (Kage.Koma k : kage.komas) {
            if (a < k.ticks()) return k;
            a -= k.ticks();
        }
        return null;
    }

    static boolean kagePending() {
        return kage != null;
    }

    static int kageSeed() {
        return kageAge;
    }

    /** 点の画面上の位置（0..1）。後ろにあれば画面の外へ */
    static float[] project(@Nullable Vec3 p, Camera cam, double fov, float aspect) {
        if (p == null) return new float[] {0.5F, 0.5F};
        Vec3 d = p.subtract(cam.getPosition());
        double z = d.dot(new Vec3(cam.getLookVector())), x = -d.dot(new Vec3(cam.getLeftVector())), y = d.dot(new Vec3(cam.getUpVector()));
        double t = Math.tan(Math.toRadians(fov) / 2), n = Math.max(0.3, Math.abs(z));
        return new float[] {(float) Mth.clamp(0.5 + x / (n * t * aspect) / 2, -1, 2), (float) Mth.clamp(0.5 + (z < 0 ? -1 : 1) * y / (n * t) / 2, -1, 2)};
    }

    @Nullable
    static Vec3 kageFocus() {
        return kageFocus == null ? null : kageFocus.get();
    }
}
