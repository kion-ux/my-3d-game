package dev.kiso.ninkai.client.anim.clip;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.jutsu.HandSign;
import dev.kiso.ninkai.util.NkId;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.slf4j.Logger;

/** {@code nk_anims} 以下を全部読み込む。F3+T で再読み込みできる。 */
public final class ClipLibrary extends SimpleJsonResourceReloadListener {
    public static final ClipLibrary INSTANCE = new ClipLibrary();
    private static final Logger LOG = LogUtils.getLogger();

    private volatile Map<ResourceLocation, Clip> clips = Map.of();
    private volatile Map<String, HandShape> shapes = Map.of();
    private volatile Map<HandSign, SignPose> signs = Map.of();
    private final Set<String> warned = new HashSet<>();

    private ClipLibrary() {
        super(new Gson(), "nk_anims");
    }

    /** @param path "player/cast_palm" のような nk_anims 以下のパス。無ければ null（警告は1回だけ） */
    @Nullable
    public static Clip get(String path) {
        return get(NkId.of(path));
    }

    @Nullable
    public static Clip get(ResourceLocation id) {
        Clip c = INSTANCE.clips.get(id);
        if (c == null && INSTANCE.warned.add(id.toString())) LOG.warn("ninkai: アニメがありません {}", id);
        return c;
    }

    public static boolean has(ResourceLocation id) {
        return INSTANCE.clips.containsKey(id);
    }

    public static HandShape shape(String name) {
        HandShape s = INSTANCE.shapes.get(name);
        if (s == null) {
            if (INSTANCE.warned.add("hand:" + name)) LOG.warn("ninkai: 指の形がありません {}", name);
            return HandShape.RELAXED;
        }
        return s;
    }

    @Nullable
    public static SignPose sign(HandSign sign) {
        return INSTANCE.signs.get(sign);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, Clip> newClips = new HashMap<>();
        Map<String, HandShape> newShapes = new HashMap<>();
        Map<HandSign, SignPose> newSigns = new EnumMap<>(HandSign.class);
        files.forEach((id, json) -> {
            try {
                JsonObject o = json.getAsJsonObject();
                if (id.getPath().equals("hands")) {
                    o.entrySet().forEach(e -> newShapes.put(e.getKey(), HandShape.parse(e.getValue().getAsJsonObject())));
                } else if (id.getPath().equals("signs")) {
                    for (HandSign s : HandSign.values()) {
                        if (o.has(s.getSerializedName())) newSigns.put(s, SignPose.parse(o.getAsJsonObject(s.getSerializedName())));
                    }
                } else {
                    newClips.put(id, Clip.parse(id, o));
                }
            } catch (RuntimeException e) {
                LOG.error("ninkai: アニメの読み込みに失敗 {}: {}", id, e.toString());
            }
        });
        clips = Map.copyOf(newClips);
        shapes = Map.copyOf(newShapes);
        signs = Map.copyOf(newSigns);
        warned.clear();
        LOG.info("ninkai: アニメ {}本 / 指の形 {} / 印 {}", clips.size(), shapes.size(), signs.size());
    }
}
