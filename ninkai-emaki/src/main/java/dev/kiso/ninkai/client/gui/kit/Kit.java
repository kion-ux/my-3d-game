package dev.kiso.ninkai.client.gui.kit;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.util.NkId;
import java.io.IOException;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.GsonHelper;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

/**
 * UIキットの土台: 絵の一覧・シェーダー・色。使い方は docs/api/hud.md。
 * 絵は {@code tools/ui/build_gui.py} が描いて {@code textures/gui/kit.png / kit.json} にまとめる。
 */
public final class Kit {
    public static final ResourceLocation ATLAS = NkId.of("textures/gui/kit.png");
    private static final ResourceLocation INDEX = NkId.of("textures/gui/kit.json");

    /** 位置・色・UV・(進み, 種類)・(補助2つ) */
    static final VertexFormat FORMAT = VertexFormat.builder()
        .add("Position", VertexFormatElement.POSITION)
        .add("Color", VertexFormatElement.COLOR)
        .add("UV0", VertexFormatElement.UV0)
        .add("UV1", VertexFormatElement.UV1)
        .add("UV2", VertexFormatElement.UV2)
        .build();

    // 基本色（docs/ART.md）。0xAARRGGBB
    public static final int SUMI = 0xFF17151C;
    public static final int SUMI_LIGHT = 0xFF4A4652;
    public static final int WASHI = 0xFFF3EAD6;
    public static final int WASHI_DIM = 0xFFC9BC9E;
    public static final int SHU = 0xFFC23A2C;
    public static final int SHU_BRIGHT = 0xFFE8705A;
    public static final int KIN = 0xFFD9AF57;
    public static final int KIN_BRIGHT = 0xFFF2D88A;
    public static final int AI = 0xFF24386A;
    public static final int CHAKRA = 0xFF45A6E8;
    public static final int STAMINA = 0xFF9BC46A;

    private static final Map<String, Sprite> SPRITES = new HashMap<>();
    private static final Sprite[] SCHOOL = new Sprite[School.values().length];
    private static final Sprite[] FRAME = new Sprite[School.values().length];
    private static final Sprite[] RANK = new Sprite[JutsuRank.values().length];
    static ShaderInstance shapes;
    static ShaderInstance text;
    static float noiseU, noiseV, noiseW, noiseH;
    private static int epoch;

    private Kit() {}

    /** GuiClient から1度だけ呼ぶ */
    public static void init(IEventBus modBus) {
        modBus.addListener((RegisterShadersEvent e) -> {
            try {
                e.registerShader(new ShaderInstance(e.getResourceProvider(), NkId.of("gui/ink"), FORMAT), s -> shapes = s);
                e.registerShader(new ShaderInstance(e.getResourceProvider(), NkId.of("gui/ink_text"), FORMAT), s -> text = s);
            } catch (IOException ex) {
                throw new IllegalStateException("UIのシェーダーを読めない", ex);
            }
        });
        modBus.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener((ResourceManagerReloadListener) Kit::reload));
    }

    private static void reload(ResourceManager manager) {
        epoch++;
        SPRITES.clear();
        try (Reader r = manager.openAsReader(INDEX)) {
            JsonObject root = GsonHelper.parse(r);
            float size = GsonHelper.getAsFloat(root, "size");
            for (var en : GsonHelper.getAsJsonObject(root, "sprites").entrySet()) {
                JsonObject o = en.getValue().getAsJsonObject();
                float x = o.get("x").getAsFloat(), y = o.get("y").getAsFloat(), w = o.get("w").getAsFloat(), h = o.get("h").getAsFloat();
                JsonArray s = o.has("s") ? o.getAsJsonArray("s") : null;
                SPRITES.put(en.getKey(), new Sprite(x / size, y / size, (x + w) / size, (y + h) / size, w / 4F, h / 4F, o.get("c").getAsInt() == 0,
                    s == null ? 0 : s.get(0).getAsFloat(), s == null ? 0 : s.get(1).getAsFloat(), s == null ? 0 : s.get(2).getAsFloat(),
                    s == null ? 0 : s.get(3).getAsFloat()));
            }
        } catch (IOException | RuntimeException ex) {
            Ninkai.LOG.error("UIの絵の一覧を読めない: {}", INDEX, ex);
        }
        Sprite n = sprite("noise");
        // 端の画素を避けて、敷き詰めの継ぎ目が見えないようにする
        noiseU = n.u0() + 2F / 2048F;
        noiseV = n.v0() + 2F / 2048F;
        noiseW = n.u1() - n.u0() - 4F / 2048F;
        noiseH = n.v1() - n.v0() - 4F / 2048F;
        for (School s : School.values()) {
            SCHOOL[s.ordinal()] = sprite("school_" + s.getSerializedName());
            FRAME[s.ordinal()] = sprite("frame_" + s.getSerializedName());
        }
        for (JutsuRank r : JutsuRank.values()) RANK[r.ordinal()] = sprite("rank_" + r.getSerializedName());
        MipTexture.forgetIcons();
        Minecraft.getInstance().getTextureManager().register(ATLAS, new MipTexture(ATLAS));
        InkText.clear();
    }

    /** 資源や言語を読み直すたびに増える番号。文字列やレイアウトを覚えておく側はこれで作り直しを判断する */
    public static int epoch() {
        return epoch;
    }

    /** 名前で絵を引く。毎フレーム呼ばず、{@link #epoch()} が変わった時に引き直して持っておくこと */
    public static Sprite sprite(String name) {
        Sprite s = SPRITES.get(name);
        return s == null ? Sprite.MISSING : s;
    }

    public static Sprite school(School s) {
        return SCHOOL[s.ordinal()] == null ? Sprite.MISSING : SCHOOL[s.ordinal()];
    }

    /** 系統の飾り枠。輪郭が系統ごとに違うので、色が見分けにくい人にも分かる */
    public static Sprite frame(School s) {
        return FRAME[s.ordinal()] == null ? Sprite.MISSING : FRAME[s.ordinal()];
    }

    public static Sprite rank(JutsuRank r) {
        return RANK[r.ordinal()] == null ? Sprite.MISSING : RANK[r.ordinal()];
    }

    // ------------------------------------------------------------ 色

    public static int rgb(int rgb) {
        return 0xFF000000 | rgb;
    }

    public static int alpha(int argb, float a) {
        int v = Math.round((argb >>> 24) * Math.min(1F, Math.max(0F, a)));
        return v << 24 | argb & 0xFFFFFF;
    }

    public static int mix(int a, int b, float t) {
        float s = Math.min(1F, Math.max(0F, t));
        int r = 0;
        for (int sh = 0; sh < 32; sh += 8) {
            int p = a >>> sh & 255, q = b >>> sh & 255;
            r |= Math.round(p + (q - p) * s) << sh;
        }
        return r;
    }

    /** 暗い地の上で文字に使う系統色。沈んだ色は明るい側へ寄せて読めるようにする */
    public static int schoolText(School s) {
        return mix(rgb(s.main), rgb(s.bright), 0.38F);
    }
}
