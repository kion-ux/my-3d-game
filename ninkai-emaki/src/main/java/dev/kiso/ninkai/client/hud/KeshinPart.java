package dev.kiso.ninkai.client.hud;

import static dev.kiso.ninkai.client.hud.Hud.dt;
import static dev.kiso.ninkai.client.hud.Hud.ink;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.gui.kit.KitDraw;
import dev.kiso.ninkai.client.gui.kit.Motion;
import dev.kiso.ninkai.client.input.JutsuSelection;
import dev.kiso.ninkai.client.keshin.KeshinConfig;
import dev.kiso.ninkai.item.keshin.OmoteItem;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.keshin.Keshin;
import dev.kiso.ninkai.keshin.KeshinLogic;
import dev.kiso.ninkai.keshin.KeshinState;
import dev.kiso.ninkai.keshin.KeshinState.Phase;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * 化身の気。チャクラの帯の左に掛かる小さな面。白木に、額から顎へ漆が垂れるように色が乗っていく。
 * 満ちると目が灯り、時々「こん」と身じろぎする。まとっている間は、残りの時が色で分かる。
 */
final class KeshinPart {
    private static final float W = 19.2F, H = 23.2F;
    private static float ki = -1, full = 99, knock = 99, wait, show;

    private KeshinPart() {}

    /** @param x チャクラの帯の左端 @param y 帯の中心 */
    static void render(GuiGraphics g, float x, float y) {
        KeshinState s = KeshinState.get(Hud.player);
        boolean any = s != null && KeshinConfig.GAUGE.get() && (s.knowsAny() || s.phase() != Phase.NONE || s.ki() > 0 || OmoteItem.carried(Hud.player));
        show = Motion.toward(show, any ? 1 : 0, dt * 4);
        if (show <= 0 || s == null) {
            ki = -1;
            return;
        }
        long now = Hud.MC.level.getGameTime();
        Keshin k = kind(s);
        boolean out = s.phase() == Phase.OUT, on = s.phase() != Phase.NONE;
        float want = out ? Mth.clamp((s.until() - now - Hud.partial) / KeshinLogic.OUT_TICKS, 0, 1) : s.phase() == Phase.MAI ? 0 : s.ki();
        if (ki < 0) ki = want;
        boolean was = ki >= 0.995F;
        ki = Motion.approach(ki, want, dt, 9F);
        boolean ready = !on && s.full();
        if (ready && full > 90) {
            full = 0;
            knock();
        } else if (!ready) full = 99;
        if (ready) {
            full += dt;
            wait -= dt;
            if (wait <= 0) knock();
        }
        knock += dt;
        boolean calm = HudConfig.calm();
        // こん: 二度、小さく首を振って跳ねる
        float n = calm ? 0 : (float) Math.exp(-knock * 5.5F) * Mth.sin(Math.min(knock, 1.2F) * 21), hop = calm ? 0 : Math.max(0, Mth.sin(Mth.clamp(knock / 0.28F, 0, 1) * Mth.PI)) * 2.2F;
        float a = HudConfig.opacity() * Hud.mode * show, cx = x - 17.5F, cy = y - 4.6F - hop, pulse = calm ? 0.8F : 0.55F + 0.45F * Motion.pulse(Hud.now, 1.1F);
        if (full < 0.5F && !calm) {
            float q = full / 0.5F;
            ink.center(Hud.art.blot, cx, cy, 30 + 22 * q, 30 + 22 * q, Kit.alpha(0xFF000000 | color(k), 0.55F * (1 - q)));
        } else if (ready) ink.center(Hud.art.blot, cx, cy, 31, 31, Kit.alpha(0xFF000000 | color(k), 0.20F + 0.14F * pulse));
        ink.flush();
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(-5 + n * 13));
        float size = full < 0.3F && !calm ? Motion.stamp(full / 0.3F) : 1;
        g.pose().scale(size, size, 1);
        Matrix4f m = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        paint(m, NkId.of("textures/gui/keshin/" + k.id + "_shiro.png"), 1.02F, 0xFFFFFF, a);
        if (ki > 0.004F) paint(m, NkId.of("textures/gui/keshin/" + k.id + ".png"), ki >= 0.995F ? 1.4F : ki, 0xFFFFFF, a);
        if (ready || on) {
            RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA, com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
            paint(m, NkId.of("textures/gui/keshin/" + k.id + "_me.png"), 1.4F, color(k), a * (ready ? pulse : 0.8F));
            paint(m, NkId.of("textures/gui/keshin/" + k.id + "_me.png"), 1.4F, 0xFFF2C8, a * (ready ? pulse : 0.8F) * 0.6F);
            RenderSystem.defaultBlendFunc();
        }
        g.pose().popPose();
        ink.pose();
        if (ready || out) {
            Hud.outline();
            float kw = 9;
            KitDraw.binding(ink, "key.ninkai.keshin", ",", cx - W / 2 - kw - 1.5F, cy + 6, 8.5F, ready, ready ? 1 : 0.6F);
            ink.plain();
        }
        ink.flush();
        if (was && ki < 0.5F) wait = 0;
    }

    private static void knock() {
        knock = 0;
        wait = 4.2F + 1.6F * Hud.player.getRandom().nextFloat();
        NkSounds.play(Hud.player, "keshin.kon", full < 0.1F ? 0.75F : 0.30F, 1F);
    }

    /** どの面を見せるか: まとっている物 → 選んでいる術の系統 → 知っている物 → 持っている面 */
    private static Keshin kind(KeshinState s) {
        if (s.phase() != Phase.NONE) return s.kind();
        if (s.knows(Keshin.HOKUSHIN) && dev.kiso.ninkai.item.keshin.OmoteItem.worn(Hud.player, Keshin.HOKUSHIN)) return Keshin.HOKUSHIN;
        Jutsu j = JutsuSelection.selected();
        Keshin k = j == null ? null : Keshin.of(j.school());
        if (k != null && k.ready() && s.knows(k)) return k;
        for (Keshin q : Keshin.values()) if (s.knows(q)) return q;
        return k != null && k.ready() ? k : Keshin.HIOUGI;
    }

    private static int color(Keshin k) {
        return switch (k) {
            case HIOUGI -> 0xFF7A1E;
            case MIO -> 0x3FB4F0;
            case CHIHAYA -> 0xA8F0C8;
            case TOONARI -> 0xB08CFF;
            case IWATO -> 0xF0B050;
            case HOKUSHIN -> 0xB8CCFF;
        };
    }

    /** 上から fill の所まで、垂れた漆のような境目で塗る */
    private static void paint(Matrix4f m, ResourceLocation tex, float fill, int rgb, float a) {
        var t = Hud.MC.getTextureManager().getTexture(tex);
        t.setFilter(true, false);
        RenderSystem.setShaderTexture(0, tex);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_TEX_COLOR);
        int c = Mth.clamp((int) (a * 255), 0, 255) << 24 | rgb;
        int n = fill > 1 ? 1 : 24;
        for (int i = 0; i <= n; i++) {
            float u = i / (float) n, v = fill > 1 ? 1 : Mth.clamp(0.06F + 0.90F * fill + drip(u) * Math.min(1, Math.min(fill, 1 - fill) * 6), 0, 1);
            b.addVertex(m, (u - 0.5F) * W, -H / 2, 0).setUv(u, 0).setColor(c);
            b.addVertex(m, (u - 0.5F) * W, (v - 0.5F) * H, 0).setUv(u, v).setColor(c);
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    private static float drip(float u) {
        float d = 0;
        for (float[] q : new float[][] {{0.22F, 0.045F, 0.10F}, {0.40F, 0.035F, 0.17F}, {0.58F, 0.05F, 0.08F}, {0.73F, 0.035F, 0.14F}}) d += q[2] * (float) Math.exp(-Mth.square((u - q[0]) / q[1]));
        return d - 0.05F;
    }
}
