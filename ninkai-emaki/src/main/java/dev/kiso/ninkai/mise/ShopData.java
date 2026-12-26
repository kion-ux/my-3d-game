package dev.kiso.ninkai.mise;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.item.NkItems;
import dev.kiso.ninkai.item.scroll.JutsuScrolls;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 商いひとつぶんの品書き {@code data/ninkai/mise/<商い>.json}。
 * <pre>{@code
 * {
 *   "goods":  [ {"item": "ninkai:kunai", "n": 8, "price": 32, "stock": 6, "shelf": "tool"}, {"scrolls": {"min": "e", "max": "c"}, "stock": 2} ],
 *   "daily":  [ {"pick": 3, "from": [ … "w": 2 ]}, {"pick": 1, "rare": true, "chance": 0.6, "from": [ … ]} ],
 *   "scroll_price": {"e": 30, …}, "torn_price": {"e": 6, …},
 *   "buys":   [ {"item": "ninkai:youkai_no_akashi", "price": 60}, {"tag": "minecraft:wool", "price": 1} ],
 *   "used": 0.3, "cash": 900, "services": ["togi", "naoshi"], "rumour": 20
 * }
 * }</pre>
 * まだ無い品（ほかの担当がこれから足す物）の行は、黙って飛ばす。術は台帳を読むので、新しい術の巻物は自動で並ぶ。
 */
public final class ShopData {
    /** 品書きの1行。item か scrolls のどちらか */
    private record Good(String key, ItemStack stack, JutsuRank min, JutsuRank max, int price, int stock, String shelf, float weight) {
        /** 客の持ってきた s と同じ品か。薬のように中身で別物になる品は、中身まで比べる */
        boolean same(ItemStack s) {
            return !scrolls() && stack.is(s.getItem()) && (stack.isComponentsPatchEmpty() || stack.isDamageableItem() || ItemStack.isSameItemSameComponents(stack, s));
        }

        boolean scrolls() {
            return min != null;
        }
    }

    private record Group(int pick, boolean rare, float chance, List<Good> from) {}

    private record Buy(Item item, TagKey<Item> tag, int price) {}

    public static final ShopData NONE = new ShopData();
    private static volatile Map<Trade, ShopData> all = Map.of();
    /** 読み直すたびに増える。店は番号が変わったら棚を並べ直す */
    private static volatile int epoch;

    private final List<Good> goods = new ArrayList<>();
    private final List<Group> daily = new ArrayList<>();
    private final List<Buy> buys = new ArrayList<>();
    private final EnumMap<JutsuRank, Integer> scrollPrice = new EnumMap<>(JutsuRank.class), tornPrice = new EnumMap<>(JutsuRank.class);
    /** 自分の売る品を引き取る時の割合。0 なら引き取らない */
    private float used;
    public int cash = 600;
    public boolean togi, naoshi;
    /** 噂の値。0 なら噂を売らない */
    public int rumour;

    private ShopData() {}

    public static ShopData of(Trade t) {
        return all.getOrDefault(t, NONE);
    }

    public static int epoch() {
        return epoch;
    }

    // ------------------------------------------------------------ 棚を並べる

    /** その日の棚。seed が同じなら同じ品になる */
    public List<Offer> offers(long seed) {
        Map<String, Offer> out = new LinkedHashMap<>();
        RandomSource r = RandomSource.create(seed);
        r.nextLong();
        List<Offer> rare = new ArrayList<>(), fresh = new ArrayList<>();
        for (Group g : daily) {
            boolean come = r.nextFloat() < g.chance;
            List<Offer> pool = new ArrayList<>();
            List<Float> weight = new ArrayList<>();
            for (Good x : g.from) {
                List<Offer> of = expand(x, g.rare ? Offer.RARE : Offer.DAILY);
                for (Offer o : of) {
                    pool.add(o);
                    weight.add(x.weight / of.size());
                }
            }
            for (int i = 0; i < g.pick && !pool.isEmpty(); i++) {
                float total = 0F;
                for (float w : weight) total += w;
                float at = r.nextFloat() * total;
                int k = 0;
                while (k < pool.size() - 1 && (at -= weight.get(k)) > 0F) k++;
                Offer o = pool.remove(k);
                weight.remove(k);
                if (come) (g.rare ? rare : fresh).add(o);
            }
        }
        for (Offer o : rare) out.putIfAbsent(o.key(), o);
        for (Offer o : fresh) out.putIfAbsent(o.key(), o);
        for (Good x : goods) for (Offer o : expand(x, 0)) out.putIfAbsent(o.key(), o);
        return List.copyOf(out.values());
    }

    private List<Offer> expand(Good x, int mark) {
        if (!x.scrolls()) return List.of(new Offer(x.key, x.stack, x.price, x.stock, x.shelf, mark));
        List<Offer> out = new ArrayList<>();
        List<Jutsu> of = new ArrayList<>(JutsuScrolls.pool(null, x.min, x.max));
        of.sort(java.util.Comparator.<Jutsu>comparingInt(j -> j.school().ordinal()).thenComparing(Jutsu::rank));
        for (Jutsu j : of) {
            int p = scrollPrice.getOrDefault(j.rank(), 0);
            if (p > 0 && real(j)) out.add(new Offer("s/" + j.id(), JutsuScrolls.of(j), p, x.stock, x.shelf.isEmpty() ? j.school().getSerializedName() : x.shelf, mark));
        }
        return out;
    }

    /** 開発用の試し撃ちの術は並べない */
    private static boolean real(Jutsu j) {
        return !j.id().getPath().contains("test/") && !j.id().getPath().startsWith("dev");
    }

    // ------------------------------------------------------------ 引き取り

    /** 1つを引き取る値。引き取らない物は 0 */
    public int buyPrice(ItemStack s) {
        if (s.isEmpty() || s.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME) && s.isDamageableItem() && s.isEnchanted()) return 0;
        for (Buy b : buys) if (b.item != null ? s.is(b.item) : s.is(b.tag)) return worn(b.price, s);
        if (s.is(NkItems.YABURE_MAKIMONO.get())) return tornPrice.getOrDefault(JutsuScrolls.rank(s), 0);
        if (used <= 0F) return 0;
        Jutsu j = JutsuScrolls.jutsu(s);
        if (s.is(NkItems.JUTSU_MAKIMONO.get())) {
            if (j == null || scrollPrice.isEmpty()) return 0;
            // S級に値札は無い。引き取る時だけは A級の3倍で受ける
            int p = j.rank() == JutsuRank.S ? scrollPrice.getOrDefault(JutsuRank.A, 0) * 3 : scrollPrice.getOrDefault(j.rank(), 0);
            return Math.round(p * used);
        }
        for (Good g : goods) if (g.same(s)) return worn(g.price * used / g.stack.getCount(), s);
        for (Group d : daily) for (Good g : d.from) if (g.same(s)) return worn(g.price * used / g.stack.getCount(), s);
        return 0;
    }

    /** 傷んだ物は安い */
    private static int worn(float price, ItemStack s) {
        if (!s.isDamageableItem()) return Mth.floor(price);
        float left = 1F - s.getDamageValue() / (float) Math.max(1, s.getMaxDamage());
        return Mth.floor(price * (0.35F + 0.65F * left));
    }

    // ------------------------------------------------------------ 読み込み

    static final class Loader extends SimpleJsonResourceReloadListener {
        private final HolderLookup.Provider lookup;

        Loader(HolderLookup.Provider lookup) {
            super(new Gson(), "mise");
            this.lookup = lookup;
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
            Map<Trade, ShopData> out = new HashMap<>();
            for (Trade t : Trade.values()) {
                JsonElement e = files.get(ResourceLocation.fromNamespaceAndPath(Ninkai.MOD_ID, t.id));
                if (e == null) continue;
                try {
                    out.put(t, read(e.getAsJsonObject(), lookup));
                } catch (RuntimeException x) {
                    Ninkai.LOG.error("mise/{}: {}", t.id, x.toString());
                }
            }
            all = Map.copyOf(out);
            epoch++;
        }
    }

    private static ShopData read(JsonObject o, HolderLookup.Provider lookup) {
        ShopData d = new ShopData();
        ranks(o, "scroll_price", d.scrollPrice);
        ranks(o, "torn_price", d.tornPrice);
        goods(GsonHelper.getAsJsonArray(o, "goods", new JsonArray()), lookup, d.goods);
        for (JsonElement e : GsonHelper.getAsJsonArray(o, "daily", new JsonArray())) {
            JsonObject g = e.getAsJsonObject();
            List<Good> from = new ArrayList<>();
            goods(GsonHelper.getAsJsonArray(g, "from"), lookup, from);
            if (!from.isEmpty()) d.daily.add(new Group(GsonHelper.getAsInt(g, "pick", 1), GsonHelper.getAsBoolean(g, "rare", false), GsonHelper.getAsFloat(g, "chance", 1F), from));
        }
        for (JsonElement e : GsonHelper.getAsJsonArray(o, "buys", new JsonArray())) {
            JsonObject b = e.getAsJsonObject();
            int price = GsonHelper.getAsInt(b, "price");
            if (b.has("tag")) d.buys.add(new Buy(null, TagKey.create(Registries.ITEM, ResourceLocation.parse(GsonHelper.getAsString(b, "tag"))), price));
            else {
                Item i = item(GsonHelper.getAsString(b, "item"));
                if (i != null) d.buys.add(new Buy(i, null, price));
            }
        }
        d.used = GsonHelper.getAsFloat(o, "used", 0F);
        d.cash = GsonHelper.getAsInt(o, "cash", 600);
        d.rumour = GsonHelper.getAsInt(o, "rumour", 0);
        for (JsonElement e : GsonHelper.getAsJsonArray(o, "services", new JsonArray())) {
            d.togi |= e.getAsString().equals("togi");
            d.naoshi |= e.getAsString().equals("naoshi");
        }
        return d;
    }

    private static void ranks(JsonObject o, String key, Map<JutsuRank, Integer> to) {
        if (!o.has(key)) return;
        JsonObject r = o.getAsJsonObject(key);
        for (JutsuRank k : JutsuRank.values()) if (r.has(k.getSerializedName())) to.put(k, r.get(k.getSerializedName()).getAsInt());
    }

    private static JutsuRank rank(JsonObject o, String key, JutsuRank or) {
        return o.has(key) ? JutsuRank.valueOf(o.get(key).getAsString().toUpperCase(Locale.ROOT)) : or;
    }

    private static Item item(String id) {
        ResourceLocation r = ResourceLocation.tryParse(id);
        Item i = r == null ? Items.AIR : BuiltInRegistries.ITEM.get(r);
        return i == Items.AIR ? null : i;
    }

    private static void goods(JsonArray a, HolderLookup.Provider lookup, List<Good> to) {
        for (JsonElement e : a) {
            JsonObject g = e.getAsJsonObject();
            int price = GsonHelper.getAsInt(g, "price", 0), stock = GsonHelper.getAsInt(g, "stock", -1);
            float w = GsonHelper.getAsFloat(g, "w", 1F);
            String shelf = GsonHelper.getAsString(g, "shelf", "");
            if (g.has("scrolls")) {
                JsonObject s = g.getAsJsonObject("scrolls");
                to.add(new Good("", ItemStack.EMPTY, rank(s, "min", JutsuRank.E), rank(s, "max", JutsuRank.C), 0, stock, shelf, w));
                continue;
            }
            Item i = item(GsonHelper.getAsString(g, "item"));
            if (i == null) continue; // まだ入荷の無い品
            ItemStack s = new ItemStack(i, Math.max(1, GsonHelper.getAsInt(g, "n", 1)));
            if (g.has("components")) {
                JsonObject full = new JsonObject();
                full.addProperty("id", BuiltInRegistries.ITEM.getKey(i).toString());
                full.addProperty("count", s.getCount());
                full.add("components", g.get("components"));
                var parsed = ItemStack.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, lookup), full).result();
                if (parsed.isEmpty()) continue;
                s = parsed.get();
            }
            // 読み直しても変わらない名。売れた数はこの名で覚える
            String key = "i/" + BuiltInRegistries.ITEM.getKey(i) + "x" + s.getCount() + (g.has("components") ? "#" + Integer.toHexString(g.get("components").toString().hashCode()) : "");
            if (price > 0) to.add(new Good(key, s, null, null, price, stock, shelf, w));
        }
    }
}
