package dev.kiso.ninkai.client.jutsu.doton;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.util.NkId;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 岩の彫刻。形とくぼみの陰だけを持ち、肌はその場のブロックの絵を貼る（tools/nk/content/fx_doton.py で作る）。
 * 部品ごとに分かれているので、{@link #shatter} でそのまま岩片になって砕け散る。
 */
final class RockMesh {
    private static final Map<String, RockMesh> CACHE = new HashMap<>();

    private final float[][] parts;
    /** 掘り返した土の煙。草地や土の道では、白茶けた砂ではなく湿った土の色にする */
    static FxRamp dust(FxContext c, Vec3 at) {
        BlockState s = FxDebris.below(c.level, at);
        return s == null || s.is(net.minecraft.tags.BlockTags.DIRT) || s.is(Blocks.DIRT_PATH) || s.is(Blocks.MUD) ? SOIL : c.dustRamp(at);
    }

    private static final FxRamp SOIL = FxRamp.stops(0F, 0x24160C, 0.25F, 0x4E351F, 0.5F, 0x7E5C3A, 0.75F, 0x9A7850, 0.92F, 0xB69670, 1F, 0xCDB28A);

    /** 部品の重心 */
    private final float[][] center;

    private RockMesh(float[][] parts, float[][] center) {
        this.parts = parts;
        this.center = center;
    }

    static RockMesh of(String name) {
        return CACHE.computeIfAbsent(name, RockMesh::load);
    }

    private static RockMesh load(String name) {
        try (Reader r = Minecraft.getInstance().getResourceManager().openAsReader(NkId.of("fx_mesh/doton/" + name + ".json"))) {
            JsonArray a = JsonParser.parseReader(r).getAsJsonObject().getAsJsonArray("parts");
            float[][] parts = new float[a.size()][], center = new float[a.size()][3];
            for (int i = 0; i < parts.length; i++) {
                JsonObject o = a.get(i).getAsJsonObject();
                for (int k = 0; k < 3; k++) center[i][k] = o.getAsJsonArray("c").get(k).getAsInt() / 512F;
                JsonArray v = o.getAsJsonArray("v");
                float[] f = parts[i] = new float[v.size()];
                int n = 0;
                for (JsonElement q : v) f[n] = q.getAsInt() / (n++ % 6 < 3 ? 512F : 255F);
            }
            return new RockMesh(parts, center);
        } catch (Exception e) {
            Ninkai.LOG.error("岩の彫刻 {} が読めない", name, e);
            return new RockMesh(new float[0][], new float[0][]);
        }
    }

    /** その場のブロックの肌 */
    static FxStyle skin(BlockState s, Vec3 at) {
        return FxStyle.block(s, BlockPos.containing(at)).lit(1).glow(0).bloom(0).soft(0).solid(true);
    }

    /** 土の肌。草や道は中の土の色にする */
    static BlockState soil(FxContext c, Vec3 at) {
        BlockState s = FxDebris.below(c.level, at);
        if (s == null) return Blocks.DIRT.defaultBlockState();
        if (s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.DIRT_PATH) || s.is(Blocks.FARMLAND) || s.is(Blocks.PODZOL) || s.is(Blocks.MYCELIUM)) return Blocks.DIRT.defaultBlockState();
        return s.is(BlockTags.SNOW) ? Blocks.SNOW_BLOCK.defaultBlockState() : s;
    }

    int size() {
        return parts.length;
    }

    void draw(FxDraw d, FxStyle s) {
        for (float[] p : parts) d.mesh(s, p);
    }

    void draw(FxDraw d, FxStyle s, int part) {
        d.mesh(s, parts[part]);
    }

    /** 部品ごとに素材を塗り分ける。bits の立っている部品だけ other で描く */
    void draw(FxDraw d, FxStyle s, FxStyle other, int bits) {
        for (int i = 0; i < parts.length; i++) d.mesh((bits >> i & 1) != 0 ? other : s, parts[i]);
    }

    /** 部品の重心（模型の座標） */
    float[] center(int part) {
        return center[part];
    }

    /** ふつうのモデル描画の流れに乗せて描く（一人称の腕に付ける籠手など）。scale=模型の1を何にするか */
    void emit(com.mojang.blaze3d.vertex.PoseStack.Pose pose, com.mojang.blaze3d.vertex.VertexConsumer out, net.minecraft.client.renderer.texture.TextureAtlasSprite a, net.minecraft.client.renderer.texture.TextureAtlasSprite b, int bits, float scale, int light) {
        org.joml.Vector3f n = new org.joml.Vector3f(), w = new org.joml.Vector3f();
        for (int p = 0; p < parts.length; p++) {
            net.minecraft.client.renderer.texture.TextureAtlasSprite sp = (bits >> p & 1) != 0 ? b : a;
            float[] v = parts[p];
            for (int i = 0; i + 24 <= v.length; i += 24) {
                n.set(v[i + 12] - v[i], v[i + 13] - v[i + 1], v[i + 14] - v[i + 2]).cross(v[i + 18] - v[i + 6], v[i + 19] - v[i + 7], v[i + 20] - v[i + 8]).normalize();
                pose.normal().transform(w.set(n)).normalize();
                float sun = 0.74F + 0.30F * Math.max(-0.6F, w.y) + 0.10F * w.x * w.x;
                for (int k = i; k < i + 24; k += 6) {
                    int g = (int) (Mth.clamp(sun * v[k + 5], 0, 1) * 255);
                    out.addVertex(pose, v[k] * scale, v[k + 1] * scale, v[k + 2] * scale).setColor(g, g, g, 255).setUv(sp.getU(v[k + 3]), sp.getV(v[k + 4]))
                        .setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0, 1, 0);
                }
            }
        }
    }

    /**
     * 部品ごとに砕けて飛ぶ。d は模型の原点・向き・大きさまで決めた状態で渡す。
     * @param age 砕けてからの tick @param push 模型の座標での勢い（ブロック/tick） @param burst 中心から外への勢い @param floor 地面の高さ（模型の座標の up 方向ではなくワールドの重力で落とすため、down は模型の座標で表した真下）
     */
    void shatter(FxDraw d, FxStyle s, float age, float life, Vec3 push, float burst, Vec3 down, int seed) {
        shatter(d, s, s, 0, age, life, push, burst, down, seed);
    }

    /** bits の立っている部品だけ other で描く */
    void shatter(FxDraw d, FxStyle s, FxStyle other, int bits, float age, float life, Vec3 push, float burst, Vec3 down, int seed) {
        float keep = 1 - Mth.clamp((age - life * 0.55F) / (life * 0.45F), 0, 1);
        if (keep <= 0) return;
        float slow = (1 - (float) Math.pow(0.93, age)) / 0.07F, fall = 0.024F * age * age;
        for (int i = 0; i < parts.length; i++) {
            float[] c = center[i];
            float h1 = hash(seed + i * 17), h2 = hash(seed + i * 31 + 3), h3 = hash(seed + i * 47 + 5), l = Mth.sqrt(c[0] * c[0] + c[1] * c[1] + 0.04F);
            float vx = c[0] / l * burst * (0.6F + h1) + (float) push.x * (0.5F + h2), vy = c[1] / l * burst * (0.6F + h2) + (float) push.y * (0.5F + h3) + burst * 0.4F,
                vz = (h3 - 0.35F) * burst + (float) push.z * (0.3F + h1);
            d.push().move(c[0] + vx * slow + down.x * fall, c[1] + vy * slow + down.y * fall, c[2] + vz * slow + down.z * fall)
                .rotX((h1 - 0.5F) * 34 * slow).rotZ((h2 - 0.5F) * 30 * slow).scale(keep * (0.94F - 0.012F * Math.min(age, 20))).move(-c[0], -c[1], -c[2]).mesh((bits >> i & 1) != 0 ? other : s, parts[i]).pop();
        }
    }

    static float hash(int i) {
        int h = i * 374761393;
        h = (h ^ h >>> 13) * 1274126177;
        return (h >>> 8 & 0xFFFF) / 65535F;
    }
}
