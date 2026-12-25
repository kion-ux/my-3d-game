package dev.kiso.ninkai.client.entity.look;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.client.model.NkModelAssembler;
import dev.kiso.ninkai.entity.look.NpcLook;
import dev.kiso.ninkai.entity.look.Slot;
import dev.kiso.ninkai.util.NkId;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;

/**
 * 部品の形と「色を入れる前の絵」、顔の判子、柄、色の階段（{@code assets/ninkai/nk_people}）。書き出し側は tools/nk/content/people.py。
 * 絵の1画素は R=明るさ G=色の番号（1..24=人ごとの枠、32..=固定色、255=下の明るさに足す）B=柄の座標 A=織り目の微差。
 */
final class LookArt {
    static final int FACE = 16, DELTA = 255;
    static final String[] MOODS = {"normal", "blink", "angry", "hurt"};

    /** 部品1つの絵と形 */
    static final class Piece {
        final NkModelAssembler.Part shape;
        final int w, h;
        /** 上位から A B G R の順の 32bit（NativeImage の並びのまま） */
        final int[] pixels;

        Piece(NkModelAssembler.Part shape, int w, int h, int[] pixels) {
            this.shape = shape;
            this.w = w;
            this.h = h;
            this.pixels = pixels;
        }
    }

    record Info(Set<String> covers, List<Predicate<String>> drop, int w, int h, Map<String, int[]> face) {}

    private record Stamp(String[] rows, int y) {}

    private final ResourceManager resources;
    final Map<String, Info> parts = new HashMap<>();
    private final Map<String, Piece> loaded = new ConcurrentHashMap<>();
    private final Set<String> bad = ConcurrentHashMap.newKeySet();
    /** 番号 → 11段の色（0..1 の RGB を並べた33個）。1色だけの物は長さ3 */
    private final float[][] fixed = new float[256][];
    private final Map<String, boolean[]> patterns = new HashMap<>();
    private final int[][] legend = new int[128][];
    private final Map<String, Stamp> eyes = new HashMap<>(), blink = new HashMap<>();
    private final Map<String, String[]> brows = new HashMap<>(), angryBrow = new HashMap<>(), mouths = new HashMap<>(), marks = new HashMap<>();
    private final Set<String> tall = new HashSet<>();
    private Stamp hurt;
    private String[] angryMouth, hurtMouth;

    LookArt(ResourceManager resources) {
        this.resources = resources;
        JsonObject ramps = json("ramps.json"), pat = json("patterns.json"), f = json("faces.json");
        int i = 0;
        for (Map.Entry<String, JsonElement> e : ramps.getAsJsonObject("slots").entrySet()) {
            Slot[] all = Slot.values();
            if (i >= all.length || !all[i].key().equals(e.getKey())) throw new IllegalStateException("色の枠の並びが Slot と違う: " + e.getKey());
            i++;
        }
        for (Map.Entry<String, JsonElement> e : ramps.getAsJsonObject("fixed").entrySet()) {
            JsonArray a = e.getValue().getAsJsonArray();
            int id = Integer.parseInt(e.getKey());
            fixed[id] = a.size() == 1 ? rgb(hex(a.get(0))) : Shades.table(hex(a.get(0)), hex(a.get(1)), hex(a.get(2)));
        }
        for (Map.Entry<String, JsonElement> e : pat.entrySet()) {
            boolean[] on = new boolean[256];
            String[] rows = rows(e.getValue());
            for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) on[x << 4 | y] = rows[y].charAt(x) == '#';
            patterns.put(e.getKey(), on);
        }
        for (Map.Entry<String, JsonElement> e : json("parts.json").entrySet()) {
            JsonObject o = e.getValue().getAsJsonObject();
            Set<String> covers = new HashSet<>();
            for (JsonElement c : o.getAsJsonArray("covers")) covers.add(c.getAsString());
            List<Predicate<String>> drop = new ArrayList<>();
            if (o.has("drop")) for (JsonElement d : o.getAsJsonArray("drop")) drop.add(glob(d.getAsString()));
            Map<String, int[]> face = new HashMap<>();
            if (o.has("face")) o.getAsJsonObject("face").entrySet().forEach(x -> {
                JsonArray a = x.getValue().getAsJsonArray();
                face.put(x.getKey(), new int[] {a.get(0).getAsInt(), a.get(1).getAsInt()});
            });
            JsonArray size = o.getAsJsonArray("size");
            parts.put(e.getKey(), new Info(covers, drop, size.get(0).getAsInt(), size.get(1).getAsInt(), face));
        }
        for (Map.Entry<String, JsonElement> e : f.getAsJsonObject("legend").entrySet()) {
            JsonArray a = e.getValue().getAsJsonArray();
            legend[e.getKey().charAt(0)] = new int[] {a.get(0).getAsInt(), a.get(1).getAsInt()};
        }
        stamps(f, "eyes", eyes);
        stamps(f, "blink", blink);
        hurt = stamp(f.getAsJsonObject("hurt"));
        plain(f, "brows", brows);
        plain(f, "angry_brow", angryBrow);
        plain(f, "mouths", mouths);
        plain(f, "marks", marks);
        angryMouth = rows(f.get("angry_mouth"));
        hurtMouth = rows(f.get("hurt_mouth"));
        for (JsonElement t : f.getAsJsonArray("tall")) tall.add(t.getAsString());
    }

    /** {@code * ? [abc] [!abc]} の使える名前合わせ */
    private static Predicate<String> glob(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '*') b.append(".*");
            else if (c == '?') b.append('.');
            else if (c == '[') {
                int e = s.indexOf(']', i);
                String in = s.substring(i + 1, e);
                b.append('[').append(in.startsWith("!") ? "^" + in.substring(1) : in).append(']');
                i = e;
            } else b.append(java.util.regex.Pattern.quote(String.valueOf(c)));
        }
        return java.util.regex.Pattern.compile(b.toString()).asMatchPredicate();
    }

    private static int hex(JsonElement e) {
        return Integer.parseInt(e.getAsString(), 16);
    }

    private static float[] rgb(int c) {
        return new float[] {(c >> 16 & 255) / 255F, (c >> 8 & 255) / 255F, (c & 255) / 255F};
    }

    private static String[] rows(JsonElement e) {
        JsonArray a = e.getAsJsonArray();
        String[] r = new String[a.size()];
        for (int i = 0; i < r.length; i++) r[i] = a.get(i).getAsString();
        return r;
    }

    private static Stamp stamp(JsonObject o) {
        return new Stamp(rows(o.get("rows")), o.get("y").getAsInt());
    }

    private static void stamps(JsonObject f, String key, Map<String, Stamp> out) {
        f.getAsJsonObject(key).entrySet().forEach(e -> out.put(e.getKey(), stamp(e.getValue().getAsJsonObject())));
    }

    private static void plain(JsonObject f, String key, Map<String, String[]> out) {
        f.getAsJsonObject(key).entrySet().forEach(e -> out.put(e.getKey(), rows(e.getValue())));
    }

    private JsonObject json(String file) {
        ResourceLocation id = NkId.of("nk_people/" + file);
        try (Reader r = resources.openAsReader(id)) {
            return new Gson().fromJson(r, JsonObject.class);
        } catch (IOException e) {
            throw new IllegalStateException(id + " を読めません", e);
        }
    }

    /** @return 読めない部品は null（警告は1回） */
    @Nullable
    Piece piece(String name) {
        Piece p = loaded.get(name);
        if (p != null || bad.contains(name)) return p;
        try {
            ResourceLocation id = NkId.of("nk_people/parts/" + name);
            NkModelAssembler.Part shape = NkModelAssembler.part(id, json("parts/" + name + ".json"));
            try (InputStream in = resources.open(id.withSuffix(".png")); NativeImage image = NativeImage.read(NativeImage.Format.RGBA, in)) {
                p = new Piece(shape, image.getWidth(), image.getHeight(), image.getPixelsRGBA());
            }
            loaded.put(name, p);
            return p;
        } catch (IOException | RuntimeException e) {
            bad.add(name);
            LogUtils.getLogger().error("ninkai: 人の部品を読めません {}", name, e);
            return null;
        }
    }

    // ---------------------------------------------------------------- 顔

    /** 顔の判子を押した絵（元は変えない） */
    int[] face(Piece head, Info info, NpcLook.Face face) {
        int[] px = head.pixels.clone();
        for (String mood : MOODS) {
            int[] at = info.face.get(mood);
            if (at != null) stampFace(px, head.w, at[0], at[1], face, mood);
        }
        return px;
    }

    private void stampFace(int[] px, int w, int x0, int y0, NpcLook.Face face, String mood) {
        for (String m : face.marks()) if (marks.containsKey(m)) put(px, w, x0, y0, marks.get(m), 0, 0, false);
        int wide = face.wide(), rise = face.rise();
        boolean blinking = mood.equals("blink"), angry = mood.equals("angry"), pain = mood.equals("hurt");
        Stamp open = eyes.getOrDefault(face.eye(), eyes.get("brave"));
        Stamp eye = blinking ? blink.getOrDefault(face.eye(), blink.get("*")) : pain ? hurt : open;
        put(px, w, x0, y0, eye.rows, 2 - wide, eye.y + rise, false);
        put(px, w, x0, y0, eye.rows, 9 + wide, eye.y + rise, true);
        String[] brow = angry || pain ? angryBrow.getOrDefault(face.brow(), angryBrow.get("*")) : brows.getOrDefault(face.brow(), brows.get("flat"));
        int lash = 0;
        while (lash < open.rows.length - 1 && open.rows[lash].indexOf('K') < 0) lash++;
        int by = rise + open.y + lash - 1 - brow.length + ((angry || pain) && !tall.contains(face.eye()) ? 1 : 0);
        put(px, w, x0, y0, brow, 1 - wide, by, false);
        put(px, w, x0, y0, brow, 9 + wide, by, true);
        String[] mouth = angry ? angryMouth : pain ? hurtMouth : mouths.getOrDefault(face.mouth(), mouths.get("line"));
        put(px, w, x0, y0, mouth, 8 - (width(mouth) + 1) / 2, pain ? 12 : 13, false);
    }

    private static int width(String[] rows) {
        int w = 0;
        for (String r : rows) w = Math.max(w, r.length());
        return w;
    }

    private void put(int[] px, int w, int x0, int y0, String[] rows, int ox, int oy, boolean flip) {
        int width = width(rows);
        for (int j = 0; j < rows.length; j++) {
            for (int i = 0; i < rows[j].length(); i++) {
                char ch = rows[j].charAt(i);
                if (ch == '.') continue;
                int x = ox + (flip ? width - 1 - i : i), y = oy + j;
                if (x < 0 || y < 0 || x >= FACE || y >= FACE) continue;
                int[] l = ch < 128 ? legend[ch] : null;
                if (l == null) continue;
                int k = (y0 + y) * w + x0 + x;
                if (l[0] == DELTA) px[k] = px[k] & 0xFFFFFF00 | Mth.clamp((px[k] & 255) + l[1], 0, 255);
                else px[k] = 128 << 24 | l[0] << 8 | l[1];
            }
        }
    }

    // ---------------------------------------------------------------- 色

    /** 1人ぶんの色。枠ごとの階段を先に作っておき、画素は表を引くだけにする */
    final class Paint {
        private final float[][] ramps = fixed.clone();
        private final boolean[][] on = new boolean[Slot.values().length + 1][];
        private final float[][] over = new float[Slot.values().length + 1][];

        Paint(NpcLook look) {
            for (Slot s : Slot.values()) {
                int i = s.ordinal() + 1;
                ramps[i] = Shades.of(look.color(s));
                NpcLook.Pattern p = look.patterns.get(s);
                if (p == null) continue;
                on[i] = patterns.get(p.name());
                over[i] = p.color() < 0 ? null : Shades.of(p.color());
            }
        }

        /** @return NativeImage の並び(ABGR)。塗らない所は 0 */
        int pixel(int v) {
            int id = v >> 8 & 255;
            float[] ramp = ramps[id];
            if (id == 0 || ramp == null) return 0;
            if (ramp.length == 3) return pack(ramp, 0, 1F);
            float t = (v & 255) / 255F;
            if (id < on.length && on[id] != null && on[id][v >> 16 & 255]) {
                if (over[id] != null) ramp = over[id];
                else t = Math.min(1F, t + 0.15F);
            }
            return pack(ramp, Mth.clamp((int) (t * Shades.STEPS + 0.5F), 0, Shades.STEPS) * 3, 1F + ((v >>> 24) - 128) * 0.0016F);
        }

        private static int pack(float[] c, int o, float k) {
            return 0xFF000000 | channel(c[o + 2] * k) << 16 | channel(c[o + 1] * k) << 8 | channel(c[o] * k);
        }

        private static int channel(float v) {
            return Mth.clamp(Math.round(v * 255F), 0, 255);
        }
    }
}
