package dev.kiso.ninkai.entity.look;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.util.NkId;
import it.unimi.dsi.fastutil.HashCommon;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.ProfilerFiller;
import org.slf4j.Logger;

/**
 * 役ごとの装いの決まり（{@code data/ninkai/ninkai/npc_look/<役>.json}）から、種1つで一人を組む。サーバー側の仕事で、結果の {@link NpcLook} だけが同期される。
 * 書き方は docs/api/people.md。同じ役・里・種なら必ず同じ人になる。
 */
public final class NpcLooks extends SimpleJsonResourceReloadListener {
    public static final NpcLooks INSTANCE = new NpcLooks();
    private static final Logger LOG = LogUtils.getLogger();
    private static final ResourceLocation SETS = NkId.of("_sets");

    private volatile Map<ResourceLocation, JsonObject> files = Map.of();
    private final Set<String> warned = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private NpcLooks() {
        super(new Gson(), "ninkai/npc_look");
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> read, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, JsonObject> m = new java.util.HashMap<>();
        read.forEach((id, e) -> {
            if (e.isJsonObject()) m.put(id, e.getAsJsonObject());
            else LOG.error("ninkai: 装いの形式が違います npc_look/{}.json", id.getPath());
        });
        files = Map.copyOf(m);
        warned.clear();
        LOG.info("ninkai: 装いの決まり {}個", files.size());
    }

    /** よその世界につないだ客の側には、装いの決まりは配られない。無ければ、jar の中の物をそのまま使う */
    public static void orBuiltIn() {
        if (!INSTANCE.files.isEmpty()) return;
        Map<ResourceLocation, JsonObject> m = new java.util.HashMap<>();
        java.nio.file.Path dir = net.neoforged.fml.ModList.get().getModFileById(dev.kiso.ninkai.Ninkai.MOD_ID).getFile().findResource("data", dev.kiso.ninkai.Ninkai.MOD_ID, "ninkai", "npc_look");
        try (var l = java.nio.file.Files.list(dir)) {
            for (java.nio.file.Path p : (Iterable<java.nio.file.Path>) l::iterator) {
                String n = p.getFileName().toString();
                if (!n.endsWith(".json")) continue;
                try (var r = java.nio.file.Files.newBufferedReader(p)) {
                    m.put(NkId.of(n.substring(0, n.length() - 5)), GsonHelper.parse(r));
                }
            }
            INSTANCE.files = Map.copyOf(m);
        } catch (java.io.IOException | RuntimeException e) {
            LOG.error("ninkai: jar の中の装いを読めません", e);
        }
    }

    /** 役として使える名前（{@code _} で始まる部品用の物と、着る物の束 {@code wear_} は除く） */
    public static Set<String> roles() {
        Set<String> out = new TreeSet<>();
        for (ResourceLocation id : INSTANCE.files.keySet()) if (!id.getPath().startsWith("_") && !id.getPath().startsWith("wear_")) out.add(id.getPath());
        return out;
    }

    /**
     * @param role    役（{@code "satobito"} {@code "kokujou_kage"} …。docs/WORLD.md の id と同じ）
     * @param village 里（{@code "homura"} …）。その里の色・柄・被り物になる。null なら種で決まる
     * @param seed    人の種。実体の UUID の下位などを渡す
     */
    public static NpcLook compose(String role, @Nullable String village, long seed) {
        try {
            return new Tailor(role, village, seed).make();
        } catch (RuntimeException e) {
            if (INSTANCE.warned.add(role)) LOG.error("ninkai: 装いを組めません {} — {}", role, e.getMessage());
            return NpcLook.EMPTY;
        }
    }

    /** 1人を組む間だけの作業場 */
    private static final class Tailor {
        private final Map<ResourceLocation, JsonObject> files = INSTANCE.files;
        private final JsonObject sets, theme;
        private final RandomSource random;
        private final String role;
        private final JsonObject j;

        Tailor(String role, @Nullable String village, long seed) {
            this.random = RandomSource.create(HashCommon.mix(seed) ^ role.hashCode() * 0x9E3779B97F4A7C15L);
            this.sets = files.getOrDefault(SETS, new JsonObject());
            JsonObject villages = GsonHelper.getAsJsonObject(sets, "villages", new JsonObject());
            String v = village != null && villages.has(village) ? village : null;
            if (v == null && !villages.isEmpty()) {
                List<String> all = new ArrayList<>(villages.keySet());
                v = all.get(random.nextInt(all.size()));
            }
            this.theme = v == null ? new JsonObject() : villages.getAsJsonObject(v);
            this.role = v != null && files.containsKey(NkId.of(role + "_" + v)) ? role + "_" + v : role;
            this.j = resolve(this.role, 0);
        }

        NpcLook make() {
            NpcLook.Builder b = NpcLook.builder();
            b.build(NpcLook.Build.valueOf(pick(j, "build", "normal").toUpperCase(Locale.ROOT)));
            b.who(NpcLook.Who.valueOf(GsonHelper.getAsString(j, "who", "man").toUpperCase(Locale.ROOT)));
            b.height(range("height", 1F)).stoop(range("stoop", 0F));
            Map<String, String> colors = new java.util.LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> e : object("colors").entrySet()) colors.put(e.getKey(), choose(e.getValue()));
            for (String k : colors.keySet()) {
                Slot s = Slot.of(k);
                if (s == null) throw new IllegalArgumentException("色の枠がありません: " + k);
                b.color(s, color(colors, k));
            }
            for (Map.Entry<String, JsonElement> e : object("patterns").entrySet()) {
                String p = choose(e.getValue());
                Slot s = Slot.of(e.getKey());
                if (s == null || p.isEmpty() || p.equals("none")) continue;
                int c = p.indexOf(':');
                String name = c < 0 ? p : p.substring(0, c), by = c < 0 ? null : p.substring(c + 1);
                known(LookNames.PATTERNS, name);
                b.pattern(s, name, by == null ? -1 : by.startsWith("@") ? color(colors, by.substring(1)) : Integer.parseInt(by, 16));
            }
            if (j.has("parts")) {
                List<String> parts = new ArrayList<>();
                for (JsonElement e : j.getAsJsonArray("parts")) {
                    for (String p : choose(e).split("\\+")) {
                        if (p.isEmpty() || p.equals("none")) continue;
                        known(LookNames.PARTS, p);
                        parts.add(p);
                    }
                }
                b.part(tidy(parts).toArray(String[]::new));
            }
            JsonObject face = object("face");
            if (face.has("eye")) b.eye(known(LookNames.EYES, choose(face.get("eye"))));
            if (face.has("brow")) b.brow(known(LookNames.BROWS, choose(face.get("brow"))));
            if (face.has("mouth")) b.mouth(known(LookNames.MOUTHS, choose(face.get("mouth"))));
            if (face.has("place")) {
                String[] at = choose(face.get("place")).split(",");
                b.place(Integer.parseInt(at[0]), Integer.parseInt(at[1]));
            }
            if (face.has("marks")) {
                for (JsonElement e : face.getAsJsonArray("marks")) for (String m : choose(e).split("\\+")) if (!m.equals("none")) b.mark(known(LookNames.MARKS, m));
            }
            return b.make();
        }

        /** 被り物と面は後から選ばれた1つだけ。天蓋の下に面や襟巻は着けない */
        private static List<String> tidy(List<String> parts) {
            for (String g : new String[] {"head/", "mask/"}) {
                String last = null;
                for (String p : parts) if (p.startsWith(g)) last = p;
                String keep = last;
                parts.removeIf(p -> p.startsWith(g) && !p.equals(keep));
            }
            if (parts.contains("head/tengai")) parts.removeIf(p -> p.startsWith("mask/") || p.startsWith("neck/"));
            return parts;
        }

        private String known(LookNames table, String name) {
            if (!table.has(name) && INSTANCE.warned.add(role + ":" + name)) LOG.warn("ninkai: 装い {} の {} は部品表にありません", role, name);
            return name;
        }

        private JsonObject object(String key) {
            return j.has(key) ? j.getAsJsonObject(key) : new JsonObject();
        }

        private float range(String key, float fallback) {
            if (!j.has(key)) return fallback;
            JsonArray a = j.getAsJsonArray(key);
            float lo = a.get(0).getAsFloat(), hi = a.get(1).getAsFloat();
            return lo + (hi - lo) * random.nextFloat();
        }

        private String pick(JsonObject o, String key, String fallback) {
            return o.has(key) ? choose(o.get(key)) : fallback;
        }

        /** {@code @枠} をたどって色にする */
        private static int color(Map<String, String> colors, String key) {
            String v = colors.get(key);
            for (int hop = 0; v != null && v.startsWith("@") && hop < 6; hop++) {
                key = v.substring(1);
                v = colors.get(key);
            }
            if (v == null) {
                Slot s = Slot.of(key);
                if (s == null) throw new IllegalArgumentException("色の枠がありません: " + key);
                return s.fallback;
            }
            return Integer.parseInt(v.startsWith("#") ? v.substring(1) : v, 16);
        }

        // ---- 候補から1つ選ぶ。"名前*重み"、"$束"

        private record Option(String value, float weight) {}

        private String choose(JsonElement e) {
            List<Option> all = new ArrayList<>();
            expand(e, 1F, all, 0);
            float total = 0F;
            for (Option o : all) total += o.weight;
            float r = random.nextFloat() * total;
            for (Option o : all) {
                r -= o.weight;
                if (r < 0F) return o.value;
            }
            return all.isEmpty() ? "none" : all.getLast().value;
        }

        private void expand(JsonElement e, float scale, List<Option> out, int depth) {
            if (depth > 8) throw new IllegalArgumentException("束が自分自身を呼んでいる");
            if (e instanceof JsonPrimitive) {
                JsonArray one = new JsonArray();
                one.add(e);
                e = one;
            }
            for (JsonElement x : e.getAsJsonArray()) {
                String s = x.getAsString();
                float w = 1F;
                int star = s.lastIndexOf('*');
                if (star > 0) {
                    w = Float.parseFloat(s.substring(star + 1));
                    s = s.substring(0, star);
                }
                if (!s.startsWith("$")) {
                    out.add(new Option(s, w * scale));
                    continue;
                }
                String name = s.substring(1);
                JsonElement set = theme.has(name) ? theme.get(name) : sets.get(name);
                if (set == null) throw new IllegalArgumentException("束がありません: " + s);
                List<Option> sub = new ArrayList<>();
                expand(set, 1F, sub, depth + 1);
                float total = 0F;
                for (Option o : sub) total += o.weight;
                for (Option o : sub) out.add(new Option(o.value, o.weight / total * w * scale));
            }
        }

        // ---- include と variants をほどいて1つにする

        private JsonObject resolve(String name, int depth) {
            if (depth > 8) throw new IllegalArgumentException("include が深すぎる: " + name);
            JsonObject src = files.get(NkId.of(name));
            if (src == null) throw new IllegalArgumentException("npc_look/" + name + ".json がありません");
            JsonObject out = merge(includes(src, depth), src);
            if (!out.has("variants")) return out;
            JsonArray vs = out.getAsJsonArray("variants");
            out.remove("variants");
            float total = 0F;
            for (JsonElement v : vs) total += GsonHelper.getAsFloat(v.getAsJsonObject(), "w", 1F);
            float r = random.nextFloat() * total;
            JsonObject chosen = vs.get(vs.size() - 1).getAsJsonObject();
            for (JsonElement v : vs) {
                r -= GsonHelper.getAsFloat(v.getAsJsonObject(), "w", 1F);
                if (r < 0F) {
                    chosen = v.getAsJsonObject();
                    break;
                }
            }
            JsonObject inc = includes(chosen, depth);
            return merge(GsonHelper.getAsBoolean(chosen, "under", false) ? merge(inc, out) : merge(out, inc), chosen);
        }

        private JsonObject includes(JsonObject o, int depth) {
            JsonObject base = new JsonObject();
            if (o.has("include")) for (JsonElement i : o.getAsJsonArray("include")) base = merge(base, resolve(i.getAsString(), depth + 1));
            return base;
        }

        /** 後の物が勝つ。colors・patterns・face は中身ごと、parts は後ろへ足す（{@code "replace": true} なら入れ替え） */
        private static JsonObject merge(JsonObject a, JsonObject b) {
            JsonObject out = new JsonObject();
            a.entrySet().forEach(e -> out.add(e.getKey(), e.getValue()));
            for (Map.Entry<String, JsonElement> e : b.entrySet()) {
                String k = e.getKey();
                switch (k) {
                    case "include", "w", "under", "name", "replace" -> { }
                    case "colors", "patterns", "face" -> {
                        JsonObject m = new JsonObject();
                        if (out.has(k)) out.getAsJsonObject(k).entrySet().forEach(x -> m.add(x.getKey(), x.getValue()));
                        e.getValue().getAsJsonObject().entrySet().forEach(x -> m.add(x.getKey(), x.getValue()));
                        out.add(k, m);
                    }
                    case "parts" -> {
                        JsonArray m = new JsonArray();
                        if (out.has(k) && !GsonHelper.getAsBoolean(b, "replace", false)) m.addAll(out.getAsJsonArray(k));
                        m.addAll(e.getValue().getAsJsonArray());
                        out.add(k, m);
                    }
                    default -> out.add(k, e.getValue());
                }
            }
            return out;
        }
    }
}
