package dev.kiso.ninkai.entity;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.slf4j.Logger;

/** {@code data/<名前空間>/ninkai/npc/*.json} の読み込み */
public final class ShinobiProfiles extends SimpleJsonResourceReloadListener {
    private static final Logger LOG = LogUtils.getLogger();
    private static volatile Map<ResourceLocation, ShinobiProfile> all = Map.of();
    private static final Map<ResourceLocation, ShinobiProfile> PACKED = new java.util.concurrent.ConcurrentHashMap<>();

    ShinobiProfiles() {
        super(new Gson(), "ninkai/npc");
    }

    public static ShinobiProfile get(ResourceLocation id) {
        ShinobiProfile p = all.get(id);
        return p != null ? p : PACKED.computeIfAbsent(id, ShinobiProfiles::packed);
    }

    /** 専用サーバーへ繋いだクライアントはデータを持たない。声と体つきが分かれば足りるので、jar の中の初めの値を使う */
    private static ShinobiProfile packed(ResourceLocation id) {
        try (var in = ShinobiProfiles.class.getResourceAsStream("/data/" + id.getNamespace() + "/ninkai/npc/" + id.getPath() + ".json")) {
            if (in == null) return ShinobiProfile.FALLBACK;
            JsonElement json = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
            return ShinobiProfile.CODEC.parse(JsonOps.INSTANCE, json).result().orElse(ShinobiProfile.FALLBACK);
        } catch (java.io.IOException | com.google.gson.JsonParseException e) {
            return ShinobiProfile.FALLBACK;
        }
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, ShinobiProfile> out = new HashMap<>();
        files.forEach((id, json) -> ShinobiProfile.CODEC.parse(JsonOps.INSTANCE, json).resultOrPartial(e -> LOG.error("npc/{}: {}", id, e)).ifPresent(p -> out.put(id, p)));
        all = Map.copyOf(out);
    }
}
