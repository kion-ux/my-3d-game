package dev.kiso.ninkai.client.hud;

import dev.kiso.ninkai.client.camera.CutMode;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.gui.kit.Ink;
import dev.kiso.ninkai.client.gui.kit.InkFont;
import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.gui.kit.KitDraw;
import dev.kiso.ninkai.client.gui.kit.Motion;
import dev.kiso.ninkai.client.input.MoveClientConfig;
import dev.kiso.ninkai.jutsu.Jutsu;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;

/**
 * 大題字。S級を放った瞬間、術名が一文字ずつ画面へ叩きつけられ、はじけて散る。
 * 目元のカットインの下に重なり、最初のカットへまたいで散る。ほかの表示が消えている間にも出る。
 */
public final class Daiji {
    /** 1文字ごとの間と、全部そろってからの保ち（秒） */
    private static final float STEP = 0.085F, HOLD = 0.55F, OUT = 0.24F;
    @Nullable private static Jutsu last;
    /** 出ている題字の色。null なら何も出ていない */
    @Nullable private static Sakuga.Iro iro;
    @Nullable private static dev.kiso.ninkai.jutsu.JutsuRank rank;
    private static long lastAt;
    private static String[] chars = {};
    private static String yomi = "";
    private static float age;
    private static int landed;

    private Daiji() {}

    public static void show(Jutsu j) {
        if (!HudConfig.CALLOUT.get() || MoveClientConfig.CUTS.get() == CutMode.OFF) return;
        last = j;
        lastAt = net.minecraft.Util.getMillis();
        HudText.View v = HudText.view(j);
        show(v.name, v.yomi == null ? "" : v.yomi, Sakuga.Iro.of(j), j.rank());
    }

    /** 題字の大きさ。S級と名乗りは 1 */
    private static float big = 1;

    /** 大きさを変えた題字（A級の技の名乗りなど）。続けて出す {@link #show} の大きさは 1 に戻る */
    public static void show(String name, String reading, Sakuga.Iro color, @Nullable dev.kiso.ninkai.jutsu.JutsuRank seal, float size) {
        show(name, reading, color, seal);
        big = size;
    }

    /** 術でない物（化身など）の名乗り。rank は無ければ null */
    public static void show(String name, String reading, Sakuga.Iro color, @Nullable dev.kiso.ninkai.jutsu.JutsuRank seal) {
        big = 1;
        if (!HudConfig.CALLOUT.get() || MoveClientConfig.CUTS.get() == CutMode.OFF) return;
        iro = color;
        rank = seal;
        chars = name.codePoints().mapToObj(Character::toString).toArray(String[]::new);
        yomi = reading;
        age = -0.05F;
        landed = 0;
        dev.kiso.ninkai.client.fx.stage.Stage.quiet(26);
    }

    /** 大題字が出ている術か（右端の術名は出さない） */
    static boolean covers(@Nullable Jutsu j) {
        return j != null && last == j && net.minecraft.Util.getMillis() - lastAt < 12_000;
    }

    /** 中黒は細く詰める */
    private static float adv(String c) {
        return "・".equals(c) ? 0.46F : 1.02F;
    }

    /** 印の小窓の角に、いま結んだ印の字を大きく捺す */
    private static void sign(net.minecraft.client.gui.GuiGraphics g) {
        String k = Sakuga.komaKanji();
        if (k == null || !Hud.ready()) return;
        Ink ink = Hud.on(g);
        float t = Sakuga.komaAge(Hud.partial) / 20F, s = HudConfig.calm() ? 1F : Motion.stamp(t / 0.14F), size = Hud.h * 0.17F, x = Hud.w - Hud.h * (Sakuga.komaX() + 0.115F), y = Hud.h * (Sakuga.komaY() + 0.205F), a = Math.min(1F, t / 0.04F);
        ink.center(Hud.art.blot, x, y, size * 1.25F * s, size * 1.25F * s, Kit.alpha(Kit.SHU, 0.94F * a));
        ink.outline(Kit.alpha(0xFF0C0A10, 0.9F), size * 0.035F);
        ink.textCenter(InkFont.FUDE, k, x, y, size * 0.92F * s, Kit.alpha(Kit.WASHI, a));
        ink.flush();
        ink.plain();
    }

    static void render(net.minecraft.client.gui.GuiGraphics g) {
        sign(g);
        if (iro == null || !Hud.ready()) return;
        age += Hud.dt;
        int n = Math.max(1, chars.length);
        float units = 0;
        for (String c : chars) units += adv(c);
        float step = Math.min(STEP, 0.52F / n), done = n * step, end = done + HOLD;
        if (age > end + OUT) {
            iro = null;
            return;
        }
        if (age < 0) return;
        g.pose().pushPose();
        g.pose().translate(0F, 0F, 450F);
        Ink ink = Hud.on(g);
        boolean calm = HudConfig.calm();
        Sakuga.Iro s = iro;
        float out = Motion.span(age, end, end + OUT), size = Math.min(Hud.h * 0.25F, Hud.w * 0.84F / units) * big, cx = Hud.w / 2F, cy = Hud.h * 0.765F;
        int main = Kit.rgb(s.main()), dark = Kit.mix(Kit.SUMI, Kit.rgb(s.dark()), 0.5F);
        float w = units * size, left = -w / 2F, in = Motion.outCubic(age / Math.max(0.1F, done));
        // 後ろに、題字を追いかけて走る太い墨と、系統の色の細い一筆
        ink.alpha(HudConfig.opacity() * (1F - out));
        ink.reveal(0F, calm ? 1F : in, 40).center(Hud.art.splashWide, cx, cy + size * 0.04F, w + size * 1.9F, (w + size * 1.9F) * Hud.art.splashWide.h() / Hud.art.splashWide.w(), Kit.alpha(dark, 0.80F));
        ink.reveal(0F, calm ? 1F : in, 24).center(Hud.art.fat, cx, cy + size * 0.05F, w + size * 1.1F, size * 1.22F, Kit.alpha(dark, 0.86F));
        ink.reveal(0F, calm ? 1F : Motion.outCubic((age - done * 0.6F) / 0.3F), 20).center(Hud.art.line, cx, cy + size * 0.70F, w + size * 0.9F, size * 0.13F, Kit.alpha(main, 0.95F));
        ink.reveal(1F);
        for (int i = 0; i < n; i++) {
            float t = age - i * step, own = adv(chars[i]) * size, x = cx + left + own / 2F;
            left += own;
            if (t <= 0) break;
            float hit = Motion.clamp(t / 0.075F);
            if (hit >= 1F && landed <= i) {
                landed = i + 1;
                Sakuga.sound("sakuga.daiji", 0.94F + 0.035F * i);
                FxScreen.shake(i == n - 1 ? 0.55F : 0.24F, i == n - 1 ? 7 : 3);
            }
            // 着いた瞬間のしぶき
            float ring = Motion.clamp((t - 0.07F) / 0.26F);
            if (!calm && ring > 0F && ring < 1F) {
                for (int k = 0; k < 6; k++) {
                    float a = k * 1.047F + i * 1.7F, r = size * (0.42F + 0.55F * Motion.outCubic(ring)), b = size * 0.13F * (1F - ring);
                    ink.center(Hud.art.blot, x + (float) Math.cos(a) * r, cy + (float) Math.sin(a) * r * 0.9F, b, b, Kit.alpha(k % 2 == 0 ? main : dark, 0.95F));
                }
            }
            float scale = calm ? 1F : hit < 1F ? Mth.lerp(hit * hit, 2.7F, 0.93F) : 0.93F + 0.07F * Motion.clamp((t - 0.075F) / 0.06F);
            float fly = calm ? 0F : out * out;
            int at = i;
            float push = (at - (n - 1) / 2F) / n * Hud.w * 0.55F * fly, lift = (at % 2 == 0 ? -1F : 1F) * Hud.h * 0.35F * fly, alpha = Math.min(1F, hit * 1.6F), spin = (calm ? 0F : (1F - hit) * -9F) + (at % 2 == 0 ? -24F : 24F) * fly;
            float cw = ink.width(InkFont.FUDE, chars[i], size);
            Ink.GlyphMotion m = (j, c, q) -> {
                q.scale = scale;
                q.alpha = alpha;
                q.rot = spin;
                q.dx = push;
                q.dy = lift;
            };
            ink.outline(Kit.alpha(Kit.rgb(s.main()), 0.95F), Math.max(1.4F, size * 0.075F));
            ink.glyphs(InkFont.FUDE, chars[i], x - cw / 2F, cy, size, Kit.alpha(0xFF0C0A10, 0.9F), m);
            ink.outline(Kit.alpha(0xFF0C0A10, 0.96F), Math.max(0.9F, size * 0.032F));
            ink.glyphs(InkFont.FUDE, chars[i], x - cw / 2F, cy, size, Kit.WASHI, m);
        }
        float sa = Motion.span(age, done, done + 0.1F);
        if (sa > 0F) {
            float sub = Math.max(7F, size * 0.13F);
            ink.outline(Kit.alpha(0xFF0C0A10, 0.9F), 0.8F);
            ink.textCenter(InkFont.MIDASHI, yomi, cx, cy + size * 0.90F, sub, Kit.alpha(Kit.WASHI, sa));
            ink.flush();
            if (rank != null) KitDraw.rank(ink, rank, cx + w / 2F + size * 0.20F, cy - size * 0.52F, size * 0.34F * (calm ? 1F : Motion.stamp((age - done) / 0.18F)), sa);
        }
        ink.flush();
        ink.plain();
        g.pose().popPose();
    }
}
