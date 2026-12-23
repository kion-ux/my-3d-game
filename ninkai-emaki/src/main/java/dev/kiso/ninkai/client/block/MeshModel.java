package dev.kiso.ninkai.client.block;

import com.google.gson.JsonArray;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.core.Direction;
import net.minecraft.util.GsonHelper;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * 箱に収まらないブロックの形（{@code "loader": "ninkai:mesh"}）。丸瓦・斜面・角を、任意の四角形の並びで書く。
 * 書くのは tools/art/model.py の Mesh。同じ JSON を下見描画(tools/art/pack.py)も読む。
 * 陰影は「面の向きの二乗平均」で頂点ごとに焼き込むので、バニラの6方向の明るさと揃いつつ丸みがなめらかに見える。
 */
public final class MeshModel implements IUnbakedGeometry<MeshModel> {
    /** 性質が同じ面のまとまり */
    record Group(String texture, float[][] quads, @Nullable float[][] normals, @Nullable Direction cull, @Nullable Direction when, @Nullable Direction dir, @Nullable Direction lit,
                 boolean skin, boolean ao, float tone, int glow) {}

    /** 回転まで済ませた面。絵を隣から借りる物(skin)は絵だけ後で決まる */
    record Face(float[] pos, float[] uv, int[] color, int[] normal, Direction dir, @Nullable Direction cull, @Nullable Direction lit, boolean ao, int glow) {}

    private final List<Group> groups;

    private MeshModel(List<Group> groups) { this.groups = groups; }

    @Override
    public BakedModel bake(IGeometryBakingContext ctx, ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, ModelState state, ItemOverrides overrides) {
        MeshBakedModel out = new MeshBakedModel(ctx, sprites.apply(ctx.getMaterial("particle")), overrides);
        Transformation t = state.getRotation();
        for (Group g : groups) {
            TextureAtlasSprite sprite = g.skin ? null : sprites.apply(ctx.getMaterial(g.texture));
            Direction when = g.when == null ? null : t.rotateTransform(g.when);
            for (int i = 0; i < g.quads.length; i++) {
                out.add(face(g, i, t), sprite, when);
            }
        }
        return out.freeze();
    }

    private static Face face(Group g, int i, Transformation t) {
        float[] q = g.quads[i], pos = new float[12], uv = new float[8], nr = new float[12];
        for (int v = 0; v < 4; v++) {
            Vector4f p = new Vector4f(q[v * 5] / 16F - 0.5F, q[v * 5 + 1] / 16F - 0.5F, q[v * 5 + 2] / 16F - 0.5F, 1F);
            t.transformPosition(p);
            pos[v * 3] = p.x + 0.5F;
            pos[v * 3 + 1] = p.y + 0.5F;
            pos[v * 3 + 2] = p.z + 0.5F;
            uv[v * 2] = q[v * 5 + 3] / 16F;
            uv[v * 2 + 1] = q[v * 5 + 4] / 16F;
        }
        if (g.normals != null) {
            for (int v = 0; v < 4; v++) {
                Vector3f n = new Vector3f(g.normals[i][v * 3], g.normals[i][v * 3 + 1], g.normals[i][v * 3 + 2]);
                t.transformNormal(n);
                put(nr, v, n);
            }
        } else {
            // 対角線の外積。三角形に潰れた四角でも向きが出る
            Vector3f a = new Vector3f(pos[6] - pos[0], pos[7] - pos[1], pos[8] - pos[2]), b = new Vector3f(pos[9] - pos[3], pos[10] - pos[4], pos[11] - pos[5]);
            a.cross(b).normalize();
            for (int v = 0; v < 4; v++) {
                put(nr, v, a);
            }
        }
        Vector3f mean = new Vector3f(nr[0] + nr[3] + nr[6] + nr[9], nr[1] + nr[4] + nr[7] + nr[10], nr[2] + nr[5] + nr[8] + nr[11]);
        Direction dir = g.dir != null ? t.rotateTransform(g.dir) : Direction.getNearest(mean.x, mean.y + 1.0E-4F, mean.z);
        int[] color = new int[4], normal = new int[4];
        for (int v = 0; v < 4; v++) {
            float x = nr[v * 3], y = nr[v * 3 + 1], z = nr[v * 3 + 2];
            int c = Math.min(255, Math.round((x * x * 0.6F + z * z * 0.8F + y * y * (y > 0 ? 1F : 0.5F)) * g.tone * 255F));
            color[v] = 0xFF000000 | c << 16 | c << 8 | c;
            normal[v] = Math.round(x * 127F) & 0xFF | (Math.round(y * 127F) & 0xFF) << 8 | (Math.round(z * 127F) & 0xFF) << 16;
        }
        if (g.skin) {
            for (int v = 0; v < 4; v++) {
                worldUv(dir, pos, uv, v);
            }
        }
        return new Face(pos, uv, color, normal, dir, g.cull == null ? null : t.rotateTransform(g.cull), g.lit == null ? null : t.rotateTransform(g.lit), g.ao, g.glow);
    }

    private static void put(float[] a, int v, Vector3f n) {
        n.normalize();
        a[v * 3] = n.x;
        a[v * 3 + 1] = n.y;
        a[v * 3 + 2] = n.z;
    }

    /** 位置どおりの既定 UV（バニラの立方体と同じ割り付け） */
    private static void worldUv(Direction d, float[] pos, float[] uv, int v) {
        float x = pos[v * 3], y = pos[v * 3 + 1], z = pos[v * 3 + 2];
        uv[v * 2] = switch (d) {
            case DOWN, UP, SOUTH -> x;
            case NORTH -> 1 - x;
            case WEST -> z;
            case EAST -> 1 - z;
        };
        uv[v * 2 + 1] = switch (d) {
            case DOWN -> 1 - z;
            case UP -> z;
            default -> 1 - y;
        };
    }

    /** {@code ninkai:mesh} の読み込み */
    public static final class Loader implements IGeometryLoader<MeshModel> {
        @Override
        public MeshModel read(JsonObject json, JsonDeserializationContext ctx) {
            List<Group> out = new ArrayList<>();
            for (var e : GsonHelper.getAsJsonArray(json, "groups")) {
                JsonObject g = e.getAsJsonObject();
                out.add(new Group(GsonHelper.getAsString(g, "texture", "#particle"), floats(g.getAsJsonArray("quads")),
                    g.has("normals") ? floats(g.getAsJsonArray("normals")) : null, dir(g, "cull"), dir(g, "when"), dir(g, "dir"), dir(g, "lit"),
                    GsonHelper.getAsBoolean(g, "skin", false), GsonHelper.getAsBoolean(g, "ao", true), GsonHelper.getAsFloat(g, "tone", 1F), GsonHelper.getAsInt(g, "glow", 0)));
            }
            return new MeshModel(List.copyOf(out));
        }

        @Nullable
        private static Direction dir(JsonObject g, String key) { return g.has(key) ? Direction.byName(g.get(key).getAsString()) : null; }

        private static float[][] floats(JsonArray a) {
            float[][] r = new float[a.size()][];
            for (int i = 0; i < r.length; i++) {
                JsonArray b = a.get(i).getAsJsonArray();
                r[i] = new float[b.size()];
                for (int j = 0; j < r[i].length; j++) {
                    r[i][j] = b.get(j).getAsFloat();
                }
            }
            return r;
        }
    }

    static <T> Map<Direction, List<T>> sides() {
        Map<Direction, List<T>> m = new EnumMap<>(Direction.class);
        for (Direction d : Direction.values()) {
            m.put(d, new ArrayList<>());
        }
        return m;
    }
}
