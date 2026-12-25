package dev.kiso.ninkai.world.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.kiso.ninkai.util.NkId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

/**
 * 集落の定義。data/&lt;名前空間&gt;/ninkai/settlement/&lt;id&gt;.json。書き方は docs/api/world.md。
 * 里・町・村・陣屋・名所はすべてこの1つの書式で表す({@link Layout#type}で町並み/単体を切り替える)。
 */
public record Settlement(Info info, Terrain terrain, Layout layout, Map<String, States> materials, List<Lot> lots, List<Scatter> scatter,
                         Optional<Perimeter> perimeter, Optional<Ropes> ropes, Map<String, List<Swap>> swaps, List<Cover> cover) {
    public static final ResourceKey<Registry<Settlement>> REGISTRY = ResourceKey.createRegistryKey(NkId.of("settlement"));

    /**
     * @param kind  hidden_village / town / village / camp / fort / poi / boss。HUD や任務が種類で引く
     * @param names 名前の言語キー。複数なら場所の乱数で1つ選ぶ
     * @param guard 地形破壊からの保護(術で壊れても必ず元へ戻す範囲か)
     */
    public record Info(String kind, List<String> names, Optional<String> village, boolean guard) {
        static final Codec<Info> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("kind").forGetter(Info::kind),
            Codec.withAlternative(Codec.STRING.listOf(), Codec.STRING.xmap(List::of, List::getFirst)).fieldOf("name").forGetter(Info::names),
            Codec.STRING.optionalFieldOf("village").forGetter(Info::village),
            Codec.BOOL.optionalFieldOf("guard", true).forGetter(Info::guard)
        ).apply(i, Info::new));
    }

    /**
     * @param radius    半径(最大112)
     * @param search    中心をずらして良い場所を探す幅
     * @param maxRelief 予定地の高低差の上限。超える場所には作らない
     * @param maxWater  予定地に占める水面の割合の上限
     * @param maxCut    敷地を掘り下げてよい段数
     * @param maxFill   敷地を盛ってよい段数(石垣の高さ)
     * @param blend     外側の自然な地形へなじませる幅
     */
    public record Terrain(int radius, int search, int maxRelief, float maxWater, int maxCut, int maxFill, int blend) {
        static final Codec<Terrain> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(4, 112).fieldOf("radius").forGetter(Terrain::radius),
            Codec.intRange(0, 32).optionalFieldOf("search", 16).forGetter(Terrain::search),
            Codec.INT.optionalFieldOf("max_relief", 40).forGetter(Terrain::maxRelief),
            Codec.FLOAT.optionalFieldOf("max_water", 0.2F).forGetter(Terrain::maxWater),
            Codec.INT.optionalFieldOf("max_cut", 5).forGetter(Terrain::maxCut),
            Codec.INT.optionalFieldOf("max_fill", 6).forGetter(Terrain::maxFill),
            Codec.INT.optionalFieldOf("blend", 12).forGetter(Terrain::blend)
        ).apply(i, Terrain::new));
    }

    /** 町並みの骨格。type: "town"=大通りと横丁 / "single"=1棟+参道+周りの小屋 */
    public record Layout(String type, Street main, Street side, IRange block, boolean lanes, Optional<Plaza> plaza, Optional<Approach> approach, List<Satellite> satellites) {
        static final Codec<Layout> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("type").forGetter(Layout::type),
            Street.CODEC.optionalFieldOf("main", Street.DEFAULT).forGetter(Layout::main),
            Street.CODEC.optionalFieldOf("side", Street.DEFAULT).forGetter(Layout::side),
            IRange.CODEC.optionalFieldOf("block", new IRange(26, 34)).forGetter(Layout::block),
            Codec.BOOL.optionalFieldOf("lanes", true).forGetter(Layout::lanes),
            Plaza.CODEC.optionalFieldOf("plaza").forGetter(Layout::plaza),
            Approach.CODEC.optionalFieldOf("approach").forGetter(Layout::approach),
            Satellite.CODEC.listOf().optionalFieldOf("satellites", List.of()).forGetter(Layout::satellites)
        ).apply(i, Layout::new));
    }

    /**
     * 通り。before/after は中心から門側/奥側の長さ(横丁は after だけ使う)。
     * bands は中央から外へ向かう舗装 [{"w":1.5,"mat":"paving"},{"w":9,"mat":"street"}]。w は中心線からの幅の合計。
     */
    public record Street(int width, IRange before, IRange after, int minRun, List<Band> bands) {
        static final Street DEFAULT = new Street(4, new IRange(0, 0), new IRange(28, 44), 4, List.of());
        static final Codec<Street> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(1, 15).fieldOf("width").forGetter(Street::width),
            IRange.CODEC.optionalFieldOf("before", new IRange(0, 0)).forGetter(Street::before),
            IRange.CODEC.optionalFieldOf("after", new IRange(28, 44)).forGetter(Street::after),
            Codec.INT.optionalFieldOf("min_run", 6).forGetter(Street::minRun),
            Band.CODEC.listOf().optionalFieldOf("bands", List.of()).forGetter(Street::bands)
        ).apply(i, Street::new));
    }

    public record Band(float w, String mat) {
        static final Codec<Band> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.FLOAT.fieldOf("w").forGetter(Band::w), Codec.STRING.fieldOf("mat").forGetter(Band::mat)).apply(i, Band::new));
    }

    /** 広場。center は中央に置く建物(井戸・大樹・舞台)から1つ選ぶ */
    public record Plaza(int width, int length, List<ResourceLocation> center, String mat) {
        static final Codec<Plaza> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("width").forGetter(Plaza::width),
            Codec.INT.fieldOf("length").forGetter(Plaza::length),
            ResourceLocation.CODEC.listOf().optionalFieldOf("center", List.of()).forGetter(Plaza::center),
            Codec.STRING.optionalFieldOf("mat", "plaza").forGetter(Plaza::mat)).apply(i, Plaza::new));
    }

    /** 参道(単体用)。along は両脇に every ごとに置く物、over は道をまたいで置く物(鳥居) */
    public record Approach(int width, IRange length, String mat, List<ResourceLocation> along, int every, List<ResourceLocation> over, int overEvery) {
        static final Codec<Approach> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("width").forGetter(Approach::width),
            IRange.CODEC.fieldOf("length").forGetter(Approach::length),
            Codec.STRING.optionalFieldOf("mat", "paving").forGetter(Approach::mat),
            ResourceLocation.CODEC.listOf().optionalFieldOf("along", List.of()).forGetter(Approach::along),
            Codec.INT.optionalFieldOf("every", 7).forGetter(Approach::every),
            ResourceLocation.CODEC.listOf().optionalFieldOf("over", List.of()).forGetter(Approach::over),
            Codec.INT.optionalFieldOf("over_every", 9).forGetter(Approach::overEvery)).apply(i, Approach::new));
    }

    /** 中心の周りに配る建物(野営の天幕など)。face: center=中心を向く / out=外を向く */
    public record Satellite(List<ResourceLocation> buildings, IRange count, IRange distance, String face, List<String> swap) {
        static final Codec<Satellite> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.listOf().fieldOf("buildings").forGetter(Satellite::buildings),
            IRange.CODEC.fieldOf("count").forGetter(Satellite::count),
            IRange.CODEC.fieldOf("distance").forGetter(Satellite::distance),
            Codec.STRING.optionalFieldOf("face", "center").forGetter(Satellite::face),
            Codec.STRING.listOf().optionalFieldOf("swap", List.of()).forGetter(Satellite::swap)).apply(i, Satellite::new));
    }

    /**
     * 区画に建てる物。
     *
     * @param zone     置ける場所: gate(大通りの入口) terminus(大通りの突き当たり) plaza main side lane end(横丁の突き当たり) outskirts(外周の空き地)
     * @param required 必ず建てる数。先に、場所の優先順で割り当てる
     * @param max      上限
     * @param weight   残りの区画を埋める時の重み(0=必須分だけ)
     * @param swap     色替えの組の名前({@link Settlement#swaps})
     */
    public record Lot(List<ResourceLocation> buildings, List<String> zone, int required, int max, int weight, List<String> swap, boolean mirror) {
        static final Codec<Lot> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.withAlternative(ResourceLocation.CODEC.listOf(), ResourceLocation.CODEC.xmap(List::of, List::getFirst)).fieldOf("building").forGetter(Lot::buildings),
            Codec.STRING.listOf().optionalFieldOf("zone", List.of("main", "side", "lane")).forGetter(Lot::zone),
            Codec.INT.optionalFieldOf("required", 0).forGetter(Lot::required),
            Codec.INT.optionalFieldOf("max", 99).forGetter(Lot::max),
            Codec.INT.optionalFieldOf("weight", 0).forGetter(Lot::weight),
            Codec.STRING.listOf().optionalFieldOf("swap", List.of()).forGetter(Lot::swap),
            Codec.BOOL.optionalFieldOf("mirror", true).forGetter(Lot::mirror)
        ).apply(i, Lot::new));
    }

    /**
     * 小物・木を散らす。
     *
     * @param where  street(通りの端・家の前) plaza green(敷地の間の緑地) belt(外周の内外) water(水際)
     * @param space  建物や他の小物から空ける幅
     * @param every  street だけ: 通りに沿って、この間隔で左右交互に並べる(辻行灯など)。0 なら散らす。count は上限になる
     */
    public record Scatter(List<ResourceLocation> buildings, String where, IRange count, int space, List<String> swap, int every) {
        static final Codec<Scatter> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.listOf().fieldOf("buildings").forGetter(Scatter::buildings),
            Codec.STRING.fieldOf("where").forGetter(Scatter::where),
            IRange.CODEC.optionalFieldOf("count", new IRange(999, 999)).forGetter(Scatter::count),
            Codec.INT.optionalFieldOf("space", 1).forGetter(Scatter::space),
            Codec.STRING.listOf().optionalFieldOf("swap", List.of()).forGetter(Scatter::swap),
            Codec.intRange(0, 64).optionalFieldOf("every", 0).forGetter(Scatter::every)
        ).apply(i, Scatter::new));
    }

    /** 外周の塀。slice は幅1の断面の雛形(正面=外)。post は every ごと、corner は角。gate は横丁が抜ける所に置く */
    public record Perimeter(ResourceLocation slice, Optional<ResourceLocation> post, int every, Optional<ResourceLocation> corner, int margin, float coverage) {
        static final Codec<Perimeter> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("slice").forGetter(Perimeter::slice),
            ResourceLocation.CODEC.optionalFieldOf("post").forGetter(Perimeter::post),
            Codec.INT.optionalFieldOf("every", 4).forGetter(Perimeter::every),
            ResourceLocation.CODEC.optionalFieldOf("corner").forGetter(Perimeter::corner),
            Codec.INT.optionalFieldOf("margin", 5).forGetter(Perimeter::margin),
            Codec.FLOAT.optionalFieldOf("coverage", 1.0F).forGetter(Perimeter::coverage)).apply(i, Perimeter::new));
    }

    /** 通りに渡す提灯の綱。styles は ninkai:hikizuna の飾り(chouchin_aka など)。every=通り沿いの間隔 */
    public record Ropes(List<String> styles, int every, int maxLength, List<String> streets) {
        static final Codec<Ropes> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.listOf().fieldOf("styles").forGetter(Ropes::styles),
            Codec.INT.optionalFieldOf("every", 9).forGetter(Ropes::every),
            Codec.INT.optionalFieldOf("max_length", 22).forGetter(Ropes::maxLength),
            Codec.STRING.listOf().optionalFieldOf("streets", List.of("main")).forGetter(Ropes::streets)).apply(i, Ropes::new));
    }

    /** 色替え。map はブロックIDの一部の置き換え {"kawara_aka":"kawara_ao"}(状態の値は引き継ぐ) */
    public record Swap(int weight, Map<String, String> map) {
        static final Codec<Swap> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("weight", 1).forGetter(Swap::weight),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("map", Map.of()).forGetter(Swap::map)).apply(i, Swap::new));
    }

    /** 緑地に生やす草花。p=1マスあたりの確率、patch=群れの大きさ(0で一様) */
    public record Cover(States plant, float p, float patch) {
        static final Codec<Cover> CODEC = RecordCodecBuilder.create(i -> i.group(
            States.CODEC.fieldOf("plant").forGetter(Cover::plant),
            Codec.FLOAT.fieldOf("p").forGetter(Cover::p),
            Codec.FLOAT.optionalFieldOf("patch", 0F).forGetter(Cover::patch)).apply(i, Cover::new));
    }

    public static final Codec<Settlement> CODEC = RecordCodecBuilder.create(i -> i.group(
        Info.CODEC.fieldOf("info").forGetter(Settlement::info),
        Terrain.CODEC.fieldOf("terrain").forGetter(Settlement::terrain),
        Layout.CODEC.fieldOf("layout").forGetter(Settlement::layout),
        Codec.unboundedMap(Codec.STRING, States.CODEC).optionalFieldOf("materials", Map.of()).forGetter(Settlement::materials),
        Lot.CODEC.listOf().optionalFieldOf("lots", List.of()).forGetter(Settlement::lots),
        Scatter.CODEC.listOf().optionalFieldOf("scatter", List.of()).forGetter(Settlement::scatter),
        Perimeter.CODEC.optionalFieldOf("perimeter").forGetter(Settlement::perimeter),
        Ropes.CODEC.optionalFieldOf("ropes").forGetter(Settlement::ropes),
        Codec.unboundedMap(Codec.STRING, Swap.CODEC.listOf()).optionalFieldOf("swaps", Map.of()).forGetter(Settlement::swaps),
        Cover.CODEC.listOf().optionalFieldOf("cover", List.of()).forGetter(Settlement::cover)
    ).apply(i, Settlement::new));
}
