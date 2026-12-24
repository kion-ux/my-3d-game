package dev.kiso.ninkai.client.gui;

import dev.kiso.ninkai.client.gui.kit.Ink;
import dev.kiso.ninkai.client.gui.kit.InkFont;
import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.gui.kit.KitDraw;
import dev.kiso.ninkai.client.gui.kit.KitSprites;
import dev.kiso.ninkai.client.gui.kit.Motion;
import dev.kiso.ninkai.client.gui.kit.UiSounds;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.net.AffinityNet;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * 感応紙。夜の山水に二枚の紙が浮かび、それぞれの質に応えて燃え、濡れ、裂け、割れ、皺む。
 * 一度目に押すと筆の輪で囲み、もう一度押すと印を捺して決まる（取り返しのつかない選択なので二度聞く）。
 */
final class AffinityScreen extends NkScreen {
    private static final KeyMapping NONE = new KeyMapping("key.ninkai.none", GLFW.GLFW_KEY_UNKNOWN, "key.categories.ninkai");
    private static final int FRAMES = 12;
    /** 紙が応え始めるまでと、応え切るまでの秒数 */
    private static final float REACT_AT = 0.55F, REACT = 1.5F;

    private final List<School> two;
    private final float[] lift = new float[2];
    private int picked = -1;
    private float pickedAge;
    private boolean decided;
    private float decidedAge;

    AffinityScreen(School a, School b) {
        super(Component.translatable("gui.ninkai.kannou"), NONE);
        two = List.of(a, b);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        Ink ink = Ink.on(g).alpha(Motion.clamp(time / 0.35F));
        float s = Math.max(width / 1024F, height / 576F), w = 1024F * s, h = 576F * s;
        float px = (mouseX / (float) width - 0.5F) * -8F;
        Art.draw(ink, "backdrop", (width - w * 1.03F) / 2F + px, (height - h * 1.03F) / 2F, w * 1.03F, h * 1.03F, 0xFFFFFFFF);
        Art.tile(ink, "mist", 0F, height * 0.30F, width, height * 0.62F, w, time * 6F, 0F, 1F, 0x70FFFFFF);
        Art.shade(ink, 0F, 0F, width, height * 0.35F, 0xA0080810, 0x00080810);
        Art.shade(ink, 0F, height * 0.62F, width, height * 0.38F, 0x00080810, 0xC8080810);
        ink.flush();
    }

    @Override
    protected void paint(Ink ink) {
        pickedAge += dt;
        if (decided) decidedAge += dt;
        String title = Lang.of(decided ? "gui.ninkai.kannou.decided" : "gui.ninkai.kannou.title");
        float in = Motion.span(time, 0.15F, 0.65F), size = ink.fit(InkFont.FUDE, title, Math.min(24F, vh * 0.085F), vw - 40F), ty = Math.max(17F, vh * 0.085F);
        ink.reveal(in).center(KitSprites.get().smudge, vw / 2F, ty, ink.width(InkFont.FUDE, title, size) + 70F, size * 2F, Kit.alpha(Kit.SUMI, 0.55F * in));
        ink.brush(in, 0.18F);
        ink.textCenter(InkFont.FUDE, title, vw / 2F, ty, size, Kit.alpha(Kit.WASHI, in));
        ink.plain();

        float ph = Math.min(250F, vh - ty - 88F), pw = ph * 192F / 264F, gap = Math.min(vw * 0.44F, pw * 1.75F);
        for (int i = 0; i < 2; i++) sheet(ink, i, vw / 2F + (i == 0 ? -gap : gap) / 2F, ty + 20F + ph / 2F, pw, ph, gap);
        if (!decided) {
            String hint = Lang.of(picked < 0 ? "gui.ninkai.kannou.hint" : "gui.ninkai.kannou.again");
            ink.textCenter(InkFont.MIDASHI, hint, vw / 2F, vh - 9F, ink.fit(InkFont.MIDASHI, hint, 8F, vw - 16F), Kit.alpha(picked < 0 ? Kit.WASHI_DIM : Kit.KIN_BRIGHT, Motion.span(time, 1.2F, 1.6F)));
        } else if (decidedAge > 1.5F) {
            onClose();
        }
    }

    private void sheet(Ink ink, int i, float cx, float cy, float w, float h, float gap) {
        School s = two.get(i);
        KitSprites k = KitSprites.get();
        float in = Motion.outCubic(Motion.span(time, 0.08F + i * 0.10F, 0.50F + i * 0.10F));
        float t = Motion.clamp((time - REACT_AT - i * 0.18F) / REACT);
        boolean ready = t >= 0.75F && !decided, mine = picked == i;
        float hot = zone("paper/" + i, cx - gap / 2F + 2F, cy - h / 2F - 6F, gap - 4F, h + 66F, ready ? () -> pick(i) : null);
        lift[i] = Motion.approach(lift[i], decided ? mine ? 1F : -1F : Math.max(hot, mine ? 0.8F : 0F), dt, 9F);
        float up = lift[i], fade = in * (up < 0F ? 1F + up * 0.82F : 1F);
        cy += (1F - in) * 26F + (float) Math.sin(time * 1.3F + i * 2.1F) * 1.6F - Math.max(0F, up) * 4F;
        float z = 1F + Math.max(0F, up) * 0.04F + (decided && mine ? 0.03F : 0F);
        w *= z;
        h *= z;

        int glow = Kit.mix(Kit.rgb(s.main), Kit.rgb(s.bright), 0.3F);
        ink.center(k.glow, cx, cy, w * 2.1F, h * 1.7F, Kit.alpha(glow, (0.10F * t + 0.22F * Math.max(0F, up)) * fade));
        float f = t * (FRAMES - 1);
        if (t >= 1F && (s == School.KATON || s == School.RAITON)) f = FRAMES - 1.5F + 0.5F * (float) Math.sin(time * 5F); // 燃えさしと火花は瞬き続ける
        int a = Math.min(FRAMES - 1, (int) f), b = Math.min(FRAMES - 1, a + 1);
        frame(ink, s, a, cx, cy, w, h, fade);
        if (b != a) frame(ink, s, b, cx, cy, w, h, fade * (f - a));
        sparks(ink, s, cx, cy, w, h, t, fade);

        // 浮かび上がる系統の字
        float word = Motion.smooth(Motion.span(t, 0.50F, 0.95F));
        if (word > 0F) {
            float ks = h * 0.40F;
            ink.brush(word, 0.22F);
            ink.outline(Kit.alpha(0xFFF7EEDA, 0.75F * word * fade), 1.4F);
            ink.textCenter(InkFont.FUDE, s.kanji, cx, cy - h * 0.02F, ks, Kit.alpha(Kit.mix(0xFF1E1A22, Kit.rgb(s.dark), 0.45F), fade * word));
            ink.plain();
        }
        if (mine) {
            float r = Motion.outCubic(pickedAge / 0.35F), d = w * 1.22F;
            ink.reveal(r).center(k.enso, cx, cy - h * 0.02F, d, d, Kit.alpha(Kit.SHU_BRIGHT, 0.92F * fade));
        }
        if (decided && mine) {
            float st = Motion.clamp(decidedAge / 0.26F), d = h * 0.25F * Motion.stamp(st), sx = cx + w * 0.27F, sy = cy + h * 0.29F;
            ink.flush();
            if (st >= 0.45F) ink.reveal(Motion.outCubic((decidedAge - 0.12F) / 0.3F)).center(k.splash1, sx, sy, h * 0.52F, h * 0.52F, Kit.alpha(Kit.SHU, 0.35F * (1F - Motion.span(decidedAge, 0.4F, 1.3F))));
            ink.center(k.seal, sx, sy, d, d, Kit.alpha(Kit.SHU, Math.min(1F, st * 3F)));
            ink.textCenter(InkFont.FUDE, "忍", sx, sy, d * 0.72F, Kit.alpha(0xFFFBF1DC, Math.min(1F, st * 3F)));
        }

        // ---- 名と気質
        float text = word * fade, y = cy + h / 2F + 11F;
        String name = Lang.school(s);
        float ns = 14F;
        float nw = ink.width(InkFont.FUDE, name, ns);
        ink.outline(0xC0100E16, 0.8F);
        ink.textCenter(InkFont.FUDE, name, cx, y, ns, Kit.alpha(Kit.mix(Kit.schoolText(s), 0xFFFFFFFF, 0.25F), text));
        ink.plain();
        float line = Math.max(Motion.smooth(hot), mine ? 1F : 0F);
        ink.reveal(line).center(k.line, cx, y + 9.5F, nw + 26F, 4F, Kit.alpha(Kit.SHU_BRIGHT, text));
        List<Flow.Line> lines = Flow.wrap(ink, Lang.of("gui.ninkai.kannou." + s.getSerializedName()), Math.min(gap - 12F, 170F));
        y += 20F;
        for (Flow.Line l : lines) {
            l.draw(ink, cx - l.width() / 2F, y, Kit.WASHI, text);
            y += Flow.LINE;
        }
    }

    private static void frame(Ink ink, School s, int n, float cx, float cy, float w, float h, float a) {
        float u = n % 6 / 6F, v = n / 6 / 2F, eu = 0.5F / 1152F, ev = 0.5F / 528F;
        Art.draw(ink, "paper/" + s.getSerializedName(), cx - w / 2F, cy - h / 2F, w, h, u + eu, v + ev, u + 1F / 6F - eu, v + 0.5F - ev, Kit.alpha(0xFFFFFFFF, a));
    }

    /** 舞い上がる火の粉、落ちる滴、流れる紙片、土くれ、火花。すべて時間だけで決まる */
    private void sparks(Ink ink, School s, float cx, float cy, float w, float h, float t, float a) {
        KitSprites k = KitSprites.get();
        float force = Motion.span(t, 0.05F, 0.35F) * (1F - 0.45F * Motion.span(time, 3F, 5F));
        if (force <= 0F) return;
        for (int i = 0; i < 16; i++) {
            float r1 = rand(i * 7 + 1), r2 = rand(i * 7 + 2), r3 = rand(i * 7 + 3), life = 1.1F + r3 * 1.2F, p = (time / life + r2) % 1F;
            float x = cx + (r1 - 0.5F) * w, y = cy, size = 1.6F + r3 * 2.4F, fade = Math.min(1F, p * 6F) * (1F - p) * force * a;
            switch (s) {
                case KATON -> {
                    y += h * (0.25F - p * 0.95F);
                    x += (float) Math.sin(p * 7F + i) * 6F;
                    ink.center(k.dot, x, y, size, size, Kit.alpha(Kit.mix(0xFFFFD36B, 0xFFE0401A, p), fade * 1.4F));
                }
                case SUITON -> {
                    y += h * (0.46F + p * p * 0.5F);
                    ink.center(k.dot, x, y, size * 0.8F, size * 1.7F, Kit.alpha(0xFF9FD4EE, fade));
                }
                case FUTON -> {
                    x += (p - 0.3F) * w * 1.1F;
                    y += h * (r2 - 0.5F) + (float) Math.sin(p * 6F + i) * 7F;
                    ink.rotated(k.flake[i % 3], x, y, size * 2.2F, size * 2.2F, p * 400F + i * 40F, Kit.alpha(0xFFF3EAD4, fade));
                }
                case RAITON -> {
                    if (((int) (time * 16F) + i) % 5 != 0) continue;
                    y += h * (r2 - 0.5F);
                    ink.rotated(k.tick, x, y, size * 4F, size * 1.6F, r3 * 360F, Kit.alpha(0xFFDDE4FF, force * a));
                }
                default -> {
                    y += h * (0.28F + p * p * 0.55F);
                    ink.rotated(k.flake[i % 3], x, y, size * 1.7F, size * 1.7F, p * 200F, Kit.alpha(0xFFA57B4C, fade * 1.3F));
                }
            }
        }
    }

    private static float rand(int n) {
        n = n * 374761393 + 668265263;
        n = (n ^ n >>> 13) * 1274126177;
        return ((n ^ n >>> 16) & 0xFFFF) / 65536F;
    }

    private void pick(int i) {
        if (decided) return;
        if (picked != i) {
            picked = i;
            pickedAge = 0F;
            UiSounds.CLICK.play();
            return;
        }
        decided = true;
        UiSounds.STAMP.play(0.85F);
        PacketDistributor.sendToServer(new AffinityNet.Choose(two.get(i)));
    }

    @Override
    protected boolean pressed(int key, int scan) {
        boolean ready = time > REACT_AT + REACT;
        switch (key) {
            case GLFW.GLFW_KEY_LEFT -> aim(0, ready);
            case GLFW.GLFW_KEY_RIGHT -> aim(1, ready);
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE -> {
                if (ready && picked >= 0) pick(picked);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private void aim(int i, boolean ready) {
        if (ready && picked != i) pick(i);
    }
}
