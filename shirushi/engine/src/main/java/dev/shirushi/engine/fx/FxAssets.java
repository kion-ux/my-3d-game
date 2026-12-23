package dev.shirushi.engine.fx;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.shirushi.engine.gl.GpuMesh;
import dev.shirushi.engine.gl.Shader;
import dev.shirushi.engine.gl.Tex;
import dev.shirushi.engine.mesh.MeshData;
import dev.shirushi.engine.res.ResourceSource;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/** シェーダ・テクスチャ・形状の置き場。初めて使うときに読み込んで使い回す。 */
public final class FxAssets implements AutoCloseable {
    /** 粒子シートの一枚分。uvは0..1。 */
    public record Sprite(String name, float u, float v, float w, float h, int cols, int rows, int frames) {}

    public final ResourceSource src;
    private final Map<String, Shader> shaders = new HashMap<>();
    private final Map<String, GpuMesh> meshes = new HashMap<>();
    private final Map<String, Tex> textures = new HashMap<>();
    private final Map<String, Sprite> sprites = new HashMap<>();
    private final Map<String, Float> ramps = new HashMap<>();
    private Tex noise, ramp, sprite;

    public FxAssets(ResourceSource src) {
        this.src = src;
        JsonObject s = JsonParser.parseString(src.text("textures/fx/sprites.json")).getAsJsonObject();
        float size = s.get("size").getAsFloat();
        for (var e : s.getAsJsonObject("sprites").entrySet()) {
            JsonObject o = e.getValue().getAsJsonObject();
            sprites.put(e.getKey(), new Sprite(e.getKey(), o.get("x").getAsFloat() / size, o.get("y").getAsFloat() / size,
                    o.get("w").getAsFloat() / size, o.get("h").getAsFloat() / size,
                    o.get("cols").getAsInt(), o.get("rows").getAsInt(), o.get("frames").getAsInt()));
        }
        JsonObject r = JsonParser.parseString(src.text("textures/fx/ramps.json")).getAsJsonObject();
        int rows = r.get("height").getAsInt();
        for (var e : r.getAsJsonObject("ramps").entrySet()) ramps.put(e.getKey(), (e.getValue().getAsInt() + 0.5f) / rows);
    }

    /** タイル可能なノイズ。R=雲 G=細胞 B=筋 A=細かい粒。 */
    public Tex noise() { return noise != null ? noise : (noise = Tex.load(src, "textures/fx/noise.png", true, true, true)); }

    public Tex rampTex() { return ramp != null ? ramp : (ramp = Tex.load(src, "textures/fx/ramps.png", true, false, false)); }

    public Tex spriteTex() { return sprite != null ? sprite : (sprite = Tex.load(src, "textures/fx/sprites.png", true, false, true)); }

    /** 色の階調表の行。シェーダの ramp(行, 熱) に渡す。 */
    public float ramp(String name) {
        Float f = ramps.get(name);
        if (f == null) throw new IllegalArgumentException("階調がありません: " + name + " / あるもの: " + ramps.keySet());
        return f;
    }

    public Sprite sprite(String name) {
        Sprite s = sprites.get(name);
        if (s == null) throw new IllegalArgumentException("粒子画像がありません: " + name + " / あるもの: " + sprites.keySet());
        return s;
    }

    public Shader shader(String vert, String frag) { return shaders.computeIfAbsent(vert + "|" + frag, k -> new Shader(src, vert, frag)); }

    /** 形状。同じ key なら最初の一回だけ作る。 */
    public GpuMesh mesh(String key, Supplier<MeshData> make) {
        GpuMesh m = meshes.get(key);
        if (m == null) { m = new GpuMesh(make.get()); meshes.put(key, m); }
        return m;
    }

    /** 任意のテクスチャ（assets/shirushi/ からの相対パス）。 */
    public Tex texture(String path, boolean linear, boolean repeat) {
        return textures.computeIfAbsent(path + linear + repeat, k -> Tex.load(src, path, linear, repeat, linear));
    }

    @Override public void close() {
        shaders.values().forEach(Shader::close);
        meshes.values().forEach(GpuMesh::close);
        textures.values().forEach(Tex::close);
        if (noise != null) noise.close();
        if (ramp != null) ramp.close();
        if (sprite != null) sprite.close();
        shaders.clear(); meshes.clear(); textures.clear();
        noise = ramp = sprite = null;
    }
}
