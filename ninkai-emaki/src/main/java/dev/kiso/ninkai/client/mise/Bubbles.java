package dev.kiso.ninkai.client.mise;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.kiso.ninkai.client.gui.kit.InkFont;
import dev.kiso.ninkai.mise.MiseNet;
import dev.kiso.ninkai.mise.Say;
import dev.kiso.ninkai.mise.Shounin;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/** 商人と里の人の言葉。頭の横に和紙の札が開き、筆の速さで字が出る。店の画面を開いている間は、画面の中の札に出す */
public final class Bubbles {
    private static final RenderType PAPER = RenderType.entityCutoutNoCull(NkId.of("textures/gui/mise/fukidashi.png"));
    private static final float LIFE = 4.4F;

    private record Bubble(List<FormattedCharSequence> lines, int width, int chars, long at) {}

    private static final Map<Integer, Bubble> ALL = new HashMap<>();

    private Bubbles() {}

    /** 台詞を選ぶ。その商いの言い回しが無ければ共通の物 */
    static String line(Shounin who, Say say, int pick) {
        for (String base : new String[] {"mise.say." + who.trade().id + "." + say.id + ".", "mise.say.any." + say.id + "."}) {
            int n = 0;
            while (n < 12 && I18n.exists(base + n)) n++;
            if (n > 0) return I18n.get(base + Math.floorMod(pick, n));
        }
        return "";
    }

    public static void say(MiseNet.Talk t) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getEntity(t.entity()) instanceof Shounin who)) return;
        String text = line(who, Say.at(t.say()), t.pick());
        if (text.isEmpty()) return;
        if (mc.screen instanceof ShopScreen s && s.entity() == t.entity()) {
            s.say(text);
            return;
        }
        show(who, text);
    }

    /** 誰かの頭の横に札を開く。前の札は差し替える */
    public static void show(Entity who, String text) {
        Minecraft mc = Minecraft.getInstance();
        Style style = Style.EMPTY.withFont(InkFont.MIDASHI.id);
        List<FormattedCharSequence> lines = new ArrayList<>();
        for (String l : wrap(mc.font, text, style, 116)) lines.add(FormattedCharSequence.forward(l, style));
        int w = 0;
        for (FormattedCharSequence l : lines) w = Math.max(w, mc.font.width(l));
        ALL.put(who.getId(), new Bubble(lines, w, text.length(), System.nanoTime()));
        if (mc.player != null && mc.player.distanceToSqr(who) < 12 * 12) Zeni.play("mise.koe", 0.25F, 0.9F + (who.getId() * 37 % 30) / 100F);
    }

    /** 句読点が行の頭へ来ないように折る。英文は語の切れ目で */
    private static List<String> wrap(Font font, String text, Style style, int max) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            line.append(c);
            if (font.width(FormattedText.of(line.toString(), style)) <= max || "、。，．！？…」』）,.!?;:'".indexOf(c) >= 0) continue;
            int cut = line.length() - 1, space = line.lastIndexOf(" ");
            if (c < 0x2E80 && space > 0) cut = space;
            else while (cut > 1 && "、。，．！？…」』）".indexOf(line.charAt(cut)) >= 0) cut--;
            out.add(line.substring(0, cut).strip());
            line.delete(0, cut);
        }
        if (!line.toString().isBlank()) out.add(line.toString().strip());
        return out;
    }

    static void clear() {
        ALL.clear();
    }

    /** 計器を消して撮る間も、吹き出しだけは残す */
    static boolean filming;

    static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || ALL.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.options.hideGui && !filming) return;
        Camera cam = e.getCamera();
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        long now = System.nanoTime();
        for (Iterator<Map.Entry<Integer, Bubble>> it = ALL.entrySet().iterator(); it.hasNext(); ) {
            var q = it.next();
            Bubble b = q.getValue();
            float age = (now - b.at) / 1e9F;
            Entity who = mc.level.getEntity(q.getKey());
            if (age > LIFE || who == null || who.isInvisible()) {
                it.remove();
                continue;
            }
            Vec3 at = who.getPosition(partial).subtract(cam.getPosition());
            double d = at.length();
            if (d > 28) continue;
            float in = Mth.clamp(age / 0.16F, 0F, 1F), back = Mth.clamp((LIFE - age) / 0.25F, 0F, 1F), k = 1F + 0.12F * Mth.sin(in * Mth.PI);
            float s = 0.0145F * Mth.clamp((float) d / 5F, 0.8F, 2.4F) * k;
            PoseStack pose = e.getPoseStack();
            pose.pushPose();
            pose.translate(at.x, at.y + who.getBbHeight() + 0.30, at.z);
            pose.mulPose(cam.rotation());
            pose.scale(s * in * back, -s * back, s);
            float w = b.width + 16F, h = b.lines.size() * 11F + 11F;
            pose.translate(6F, -h, 0F);
            Matrix4f m = pose.last().pose();
            paper(buffers.getBuffer(PAPER), pose.last(), -w * 0.22F, 0F, w, h);
            int left = 1 + (int) (age * 24F);
            float y = 6F;
            for (FormattedCharSequence l : b.lines) {
                int from = left;
                int[] n = {0};
                FormattedCharSequence cut = sink -> l.accept((i, style, c) -> n[0]++ >= from || sink.accept(i, style, c));
                pose.pushPose();
                pose.translate(0F, 0F, 0.6F);
                mc.font.drawInBatch(cut, -w * 0.22F + 8F, y, 0xFF2A2226, false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
                pose.popPose();
                int[] len = {0};
                l.accept((i, style, c) -> {
                    len[0]++;
                    return true;
                });
                left -= len[0];
                y += 11F;
            }
            pose.popPose();
        }
        buffers.endBatch();
    }

    /** 9分割の札と、口元へ向いた角 */
    private static void paper(VertexConsumer v, PoseStack.Pose p, float x, float y, float w, float h) {
        float[] xs = {x, x + 8F, x + w - 8F, x + w}, ys = {y, y + 8F, y + h - 8F, y + h}, us = {0F, 0.25F, 0.75F, 1F}, vs = {0F, 0.2F, 0.6F, 0.8F};
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) quad(v, p, xs[i], ys[j], xs[i + 1], ys[j + 1], us[i], vs[j], us[i + 1], vs[j + 1], 0F);
        quad(v, p, x + w * 0.18F, y + h - 1.6F, x + w * 0.18F + 10F, y + h + 6.4F, 0F, 0.8F, 0.3125F, 1F, 0.05F);
    }

    private static void quad(VertexConsumer v, PoseStack.Pose p, float x0, float y0, float x1, float y1, float u0, float v0, float u1, float v1, float z) {
        int light = LightTexture.pack(15, 15);
        v.addVertex(p, x0, y0, z).setColor(-1).setUv(u0, v0).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0F, 1F, 0F);
        v.addVertex(p, x0, y1, z).setColor(-1).setUv(u0, v1).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0F, 1F, 0F);
        v.addVertex(p, x1, y1, z).setColor(-1).setUv(u1, v1).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0F, 1F, 0F);
        v.addVertex(p, x1, y0, z).setColor(-1).setUv(u1, v0).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0F, 1F, 0F);
    }

    static Component text(String key) {
        return Component.translatable(key);
    }
}
