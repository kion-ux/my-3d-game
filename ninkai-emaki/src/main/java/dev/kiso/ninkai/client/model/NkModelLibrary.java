package dev.kiso.ninkai.client.model;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.util.NkId;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.slf4j.Logger;

/** {@code nk_models} 以下を全部読み込む。F3+T で再読み込みでき、表示中の実体も次のフレームから新しい形になる。 */
public final class NkModelLibrary extends SimpleJsonResourceReloadListener {
    public static final NkModelLibrary INSTANCE = new NkModelLibrary();
    private static final Logger LOG = LogUtils.getLogger();
    private static final String DISPLAY = ".display";

    private volatile Map<ResourceLocation, NkModel> models = Map.of();
    private volatile Map<ResourceLocation, NkItemDisplay> displays = Map.of();
    private volatile int generation;
    private final Set<ResourceLocation> warned = new HashSet<>();
    /** その場で組み立てるモデル（人ごとの姿など）の置き場。"置き場/" で始まる id はここへ聞く */
    private static final Map<String, Function<ResourceLocation, NkModel>> BUILT = new java.util.concurrent.ConcurrentHashMap<>();

    private NkModelLibrary() {
        super(new Gson(), "nk_models");
    }

    /** @param path "beast/fox" のような nk_models 以下のパス。無ければ null（警告は1回だけ） */
    @Nullable
    public static NkModel get(String path) {
        return get(NkId.of(path));
    }

    @Nullable
    public static NkModel get(ResourceLocation id) {
        NkModel m = INSTANCE.models.get(id);
        if (m == null) {
            Function<ResourceLocation, NkModel> built = built(id);
            if (built != null) return built.apply(id);
        }
        if (m == null && INSTANCE.generation > 0 && INSTANCE.warned.add(id)) LOG.warn("ninkai: モデルがありません {} (nk_models/{}.json)", id, id.getPath());
        return m;
    }

    /**
     * ファイルではなく、実行中に {@link NkModelAssembler} で組むモデルを足す。
     * @param root id の最初の階層（"people" なら {@code ninkai:people/…}）
     * @param find まだ出来ていなければ null を返してよい（出来た次のフレームから映る）
     */
    public static void built(String root, Function<ResourceLocation, NkModel> find) {
        BUILT.put(root, find);
    }

    @Nullable
    static Function<ResourceLocation, NkModel> built(ResourceLocation id) {
        int i = id.getPath().indexOf('/');
        return i < 0 ? null : BUILT.get(id.getPath().substring(0, i));
    }

    public static boolean has(ResourceLocation id) {
        return INSTANCE.models.containsKey(id);
    }

    public static Set<ResourceLocation> ids() {
        return new TreeSet<>(INSTANCE.models.keySet());
    }

    /** 持ち方の設定 {@code nk_models/<path>.display.json}。無ければ既定値 */
    public static NkItemDisplay display(ResourceLocation id) {
        return INSTANCE.displays.getOrDefault(id, NkItemDisplay.DEFAULT);
    }

    /** 再読み込みのたびに増える番号 */
    static int generation() {
        return INSTANCE.generation;
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, NkModel> newModels = new HashMap<>();
        Map<ResourceLocation, NkItemDisplay> newDisplays = new HashMap<>();
        int failed = 0;
        for (Map.Entry<ResourceLocation, JsonElement> e : files.entrySet()) {
            ResourceLocation id = e.getKey();
            try {
                JsonObject o = e.getValue().getAsJsonObject();
                if (id.getPath().endsWith(DISPLAY)) {
                    newDisplays.put(id.withPath(p -> p.substring(0, p.length() - DISPLAY.length())), NkItemDisplay.parse(o));
                    continue;
                }
                NkModel m = NkModelParser.parse(id, o);
                newModels.put(id, m);
                if (manager.getResource(m.texture).isEmpty()) LOG.warn("ninkai: モデル {} の絵がありません {}", id, m.texture);
                if (m.glow != null && manager.getResource(m.glow).isEmpty()) LOG.warn("ninkai: モデル {} の発光の絵がありません {}", id, m.glow);
            } catch (RuntimeException ex) {
                failed++;
                LOG.error("ninkai: モデルの読み込みに失敗 nk_models/{}.json — {}", id.getPath(), ex.getMessage());
            }
        }
        models = Map.copyOf(newModels);
        displays = Map.copyOf(newDisplays);
        generation++;
        warned.clear();
        LOG.info("ninkai: モデル {}個 / 持ち方 {}個 / 失敗 {}個", models.size(), displays.size(), failed);
    }
}
