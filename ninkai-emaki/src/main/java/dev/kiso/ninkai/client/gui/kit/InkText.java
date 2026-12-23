package dev.kiso.ninkai.client.gui.kit;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;

/**
 * 組んだ1行の文字。バニラのフォント描画を1度だけ「写し取って」四角形の並びとして覚え、以後は使い回す。
 * これで毎フレームの組版と生成物が無くなり、1字ずつ動かす演出（書き順の滲み・捺し）もできる。
 */
public final class InkText {
    static final int STRIDE = 12;
    private static final int LIMIT = 768;
    private static final Map<InkFont, Map<String, InkText>[]> CACHE = new java.util.EnumMap<>(InkFont.class);
    private static final Matrix4f IDENTITY = new Matrix4f();
    private static final Capture CAPTURE = new Capture();

    /** 1字ぶん: 左上xy 左下xy 右下xy 右上xy、u0 v0 u1 v1 */
    float[] quads = new float[STRIDE * 8];
    int[] color = new int[8];
    RenderType[] page = new RenderType[8];
    int count;
    /** フォント単位での幅 */
    float width;

    private InkText() {}

    static void clear() {
        CACHE.clear();
        SMOOTH.clear();
    }

    private static final Map<RenderType, Boolean> SMOOTH = new java.util.IdentityHashMap<>();

    /** 輪郭フォントの頁か（赤1色の画像）。名前を調べるので覚えておく */
    static boolean smooth(RenderType page) {
        Boolean b = SMOOTH.get(page);
        if (b == null) {
            b = page.toString().contains("intensity");
            SMOOTH.put(page, b);
        }
        return b;
    }

    @SuppressWarnings("unchecked")
    static InkText of(InkFont font, int variant, String s) {
        Map<String, InkText>[] byVariant = CACHE.get(font);
        if (byVariant == null) {
            byVariant = new Map[4];
            CACHE.put(font, byVariant);
        }
        Map<String, InkText> map = byVariant[variant];
        if (map == null) {
            map = byVariant[variant] = new LinkedHashMap<>(64, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, InkText> e) {
                    return size() > LIMIT;
                }
            };
        }
        InkText t = map.get(s);
        if (t == null) {
            t = capture(Component.literal(s).withStyle(Style.EMPTY.withFont(font.font(variant))).getVisualOrderText());
            map.put(s, t);
        }
        return t;
    }

    /** 書式つきの行（ツールチップなど）。呼び出し側で覚えておくこと */
    public static InkText of(FormattedCharSequence line) {
        return capture(line);
    }

    public static InkText of(Component line) {
        return capture(line.getVisualOrderText());
    }

    private static InkText capture(FormattedCharSequence seq) {
        Font font = Minecraft.getInstance().font;
        InkText t = new InkText();
        CAPTURE.out = t;
        font.drawInBatch(seq, 0F, 0F, 0xFFFFFFFF, false, IDENTITY, CAPTURE, Font.DisplayMode.NORMAL, 0, 0);
        t.width = font.getSplitter().stringWidth(seq);
        CAPTURE.out = null;
        CAPTURE.type = null;
        return t;
    }

    private void grow() {
        if (count == color.length) {
            quads = Arrays.copyOf(quads, quads.length * 2);
            color = Arrays.copyOf(color, count * 2);
            page = Arrays.copyOf(page, count * 2);
        }
    }

    /** 幅 max（GUI単位）で折り返す。結果は覚えておくこと */
    public static List<InkText> wrap(Component text, float max) {
        List<InkText> out = new ArrayList<>();
        for (FormattedCharSequence line : Minecraft.getInstance().font.split(text, Math.max(1, (int) max))) out.add(of(line));
        return out;
    }

    public float width() {
        return width;
    }

    private static final class Capture implements MultiBufferSource, VertexConsumer {
        InkText out;
        RenderType type;
        private int vertex;

        @Override
        public VertexConsumer getBuffer(RenderType t) {
            type = t;
            vertex = 0;
            return this;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            if (vertex == 0) {
                out.grow();
                out.page[out.count] = type;
            }
            int o = out.count * STRIDE + vertex * 2;
            out.quads[o] = x;
            out.quads[o + 1] = y;
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            out.color[out.count] = a << 24 | r << 16 | g << 8 | b;
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            int o = out.count * STRIDE;
            if (vertex == 0) {
                out.quads[o + 8] = u;
                out.quads[o + 9] = v;
            } else if (vertex == 2) {
                out.quads[o + 10] = u;
                out.quads[o + 11] = v;
            }
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            if (++vertex == 4) {
                vertex = 0;
                out.count++;
            }
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    }
}
