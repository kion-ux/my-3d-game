package dev.kiso.ninkai.client.input;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.hiden.Hiden;
import dev.kiso.ninkai.ninja.NinjaData;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLPaths;

/**
 * どの系統のどの術を選んでいるか（クライアントだけが持つ状態）。HUD と入力が共有する。
 * 並び順・非表示・最後に選んだ術は {@code config/ninkai/jutsu_ring.json} に残る。
 */
public final class JutsuSelection {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static final List<School> ALL_SCHOOLS = List.of(School.values());
    private static School school = School.KATON;
    /** 系統ごとに最後に選んだ術。いま使えなくなっていても覚えておき、習得し直したら戻る */
    private static final Map<School, ResourceLocation> CHOSEN = new EnumMap<>(School.class);
    /** 利用者が決めた並び。ここに無い術は登録順で後ろに付く */
    private static final Map<School, List<ResourceLocation>> ORDER = new EnumMap<>(School.class);
    private static final Set<ResourceLocation> HIDDEN = new HashSet<>();
    @Nullable private static ResourceLocation previous;

    private static final Map<School, List<Jutsu>> CACHE = new EnumMap<>(School.class);
    private static int cacheTick = -1;
    private static int saveIn = -1;
    private static boolean loaded;
    /** 自動で選んだ時刻。続けて届く次の術（最初の術と連牙）で上書きしない */
    private static int autoTick = -1;

    private JutsuSelection() {}

    // ------------------------------------------------------------ 読む

    public static School school() {
        load();
        return school.secret() && !schools().contains(school) ? School.KATON : school;
    }

    /** 並べて見せる系統。秘伝は、秘伝の術を一つでも知るまで入らない（いつも末尾） */
    public static List<School> schools() {
        LocalPlayer p = Minecraft.getInstance().player;
        return p != null && Hiden.knows(NinjaData.of(p)) ? ALL_SCHOOLS : School.OPEN;
    }

    /** 系統キーで順送りになる術（習得済みで、利用者が隠していないもの）。利用者の並び順 */
    public static List<Jutsu> ring(School s) {
        load();
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return List.of();
        if (cacheTick != p.tickCount) {
            CACHE.clear();
            cacheTick = p.tickCount;
        }
        return CACHE.computeIfAbsent(s, k -> all(k).stream().filter(j -> !HIDDEN.contains(j.id()) && NinjaData.of(p).knows(j.id())).toList());
    }

    /** 系統の全ての術を利用者の並び順で返す（未習得・非表示も含む。並べ替え画面用） */
    public static List<Jutsu> all(School s) {
        load();
        List<Jutsu> list = new ArrayList<>(NkJutsu.bySchool(s));
        List<ResourceLocation> order = ORDER.get(s);
        if (order != null) {
            list.sort((a, b) -> Integer.compare(rank(order, a.id()), rank(order, b.id()))); // 安定ソートなので、未指定同士は登録順のまま
        }
        return list;
    }

    private static int rank(List<ResourceLocation> order, ResourceLocation id) {
        int i = order.indexOf(id);
        return i < 0 ? Integer.MAX_VALUE : i;
    }

    @Nullable
    public static Jutsu selected(School s) {
        List<Jutsu> ring = ring(s);
        if (ring.isEmpty()) return null;
        ResourceLocation id = CHOSEN.get(s);
        for (Jutsu j : ring) if (j.id().equals(id)) return j;
        return ring.get(0);
    }

    @Nullable
    public static Jutsu selected() {
        return selected(school());
    }

    /** Z で戻る先。忘れた・隠した術なら null */
    @Nullable
    public static Jutsu previous() {
        load();
        Jutsu j = previous == null ? null : NkJutsu.REGISTRY.get(previous);
        return j != null && ring(j.school()).contains(j) ? j : null;
    }

    public static boolean hidden(Jutsu j) {
        load();
        return HIDDEN.contains(j.id());
    }

    // ------------------------------------------------------------ 選ぶ

    public static void select(Jutsu j) {
        Jutsu now = selected();
        if (now != null && now != j) previous = now.id();
        school = j.school();
        CHOSEN.put(school, j.id());
        changed();
    }

    /** 系統キー: 別の系統なら切り替え、同じ系統なら次の術へ */
    public static void press(School s) {
        List<Jutsu> ring = ring(s);
        if (ring.isEmpty()) {
            if (s.secret() && !schools().contains(s)) return;
            school = s;
            changed();
            return;
        }
        Jutsu now = selected(s); // ring が空でないので null にならない
        select(s != school ? now : ring.get((ring.indexOf(now) + 1) % ring.size()));
    }

    /** 直前の術と入れ替える */
    public static void swapPrevious() {
        Jutsu p = previous();
        if (p != null) select(p);
    }

    /** 術を覚えた時、選んでいる系統が空なら覚えた術へ移る（最初の術が R と右クリックだけで出せるように） */
    static void learned(Jutsu j) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || autoTick >= 0 && Math.abs(p.tickCount - autoTick) < 40 || !ring(school()).isEmpty()) return;
        autoTick = p.tickCount;
        select(j);
    }

    // ------------------------------------------------------------ 並べ替え

    public static void setHidden(Jutsu j, boolean hide) {
        load();
        if (hide ? HIDDEN.add(j.id()) : HIDDEN.remove(j.id())) {
            CACHE.clear();
            changed();
        }
    }

    /** 系統の中での位置を変える。index は {@link #all} の中の番号 */
    public static void move(Jutsu j, int index) {
        List<ResourceLocation> ids = new ArrayList<>(all(j.school()).stream().map(Jutsu::id).toList());
        ids.remove(j.id());
        ids.add(Math.max(0, Math.min(ids.size(), index)), j.id());
        ORDER.put(j.school(), ids);
        CACHE.clear();
        changed();
    }

    public static void resetOrder(School s) {
        ORDER.remove(s);
        NkJutsu.bySchool(s).forEach(j -> HIDDEN.remove(j.id()));
        CACHE.clear();
        changed();
    }

    // ------------------------------------------------------------ 保存

    private static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("ninkai/jutsu_ring.json");
    }

    private static void changed() {
        saveIn = 60; // 連打で毎回書かないよう、落ち着いてから保存する
    }

    static void tick() {
        if (saveIn > 0 && --saveIn == 0) save();
    }

    static void flush() {
        if (saveIn > 0) {
            saveIn = -1;
            save();
        }
    }

    private static void load() {
        if (loaded) return;
        loaded = true;
        try {
            if (!Files.exists(file())) return;
            JsonObject o = GSON.fromJson(Files.readString(file()), JsonObject.class);
            if (o == null) return;
            for (School s : School.values()) {
                String key = s.getSerializedName();
                if (o.has("school") && key.equals(o.get("school").getAsString())) school = s;
                if (!o.has(key)) continue;
                JsonObject e = o.getAsJsonObject(key);
                if (e.has("selected")) id(e.get("selected")).ifPresent(v -> CHOSEN.put(s, v));
                if (e.has("order")) {
                    List<ResourceLocation> ids = new ArrayList<>();
                    e.getAsJsonArray("order").forEach(v -> id(v).ifPresent(ids::add));
                    ORDER.put(s, ids);
                }
                if (e.has("hidden")) e.getAsJsonArray("hidden").forEach(v -> id(v).ifPresent(HIDDEN::add));
            }
        } catch (IOException | RuntimeException e) {
            Ninkai.LOG.warn("ninkai: 術の並び順を読めないため既定に戻します: {}", e.toString());
        }
    }

    private static java.util.Optional<ResourceLocation> id(JsonElement e) {
        return java.util.Optional.ofNullable(ResourceLocation.tryParse(e.getAsString()));
    }

    private static void save() {
        JsonObject o = new JsonObject();
        o.addProperty("school", school.getSerializedName());
        for (School s : School.values()) {
            JsonObject e = new JsonObject();
            if (CHOSEN.containsKey(s)) e.addProperty("selected", CHOSEN.get(s).toString());
            if (ORDER.containsKey(s)) {
                JsonArray a = new JsonArray();
                ORDER.get(s).forEach(v -> a.add(v.toString()));
                e.add("order", a);
            }
            JsonArray h = new JsonArray();
            HIDDEN.stream().filter(v -> v.getPath().startsWith(s.getSerializedName() + "/")).sorted().forEach(v -> h.add(v.toString()));
            if (!h.isEmpty()) e.add("hidden", h);
            if (e.size() > 0) o.add(s.getSerializedName(), e);
        }
        try {
            Files.createDirectories(file().getParent());
            Path tmp = file().resolveSibling("jutsu_ring.json.tmp");
            Files.writeString(tmp, GSON.toJson(o));
            Files.move(tmp, file(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Ninkai.LOG.warn("ninkai: 術の並び順を保存できません: {}", e.toString());
        }
    }
}
