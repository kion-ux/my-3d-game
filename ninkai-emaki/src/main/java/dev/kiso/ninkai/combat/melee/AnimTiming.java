package dev.kiso.ninkai.combat.melee;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.kiso.ninkai.Ninkai;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * アニメの JSON から "hit" イベントの時刻を読む。jar に入っている資産なので専用サーバーでも読める。
 * アニメ担当が長さを変えても、当たりの瞬間と絵がずれないようにするため。
 */
public final class AnimTiming {
    private static final Map<String, Float> HITS = new ConcurrentHashMap<>();

    private AnimTiming() {}

    /** "hit" の時刻（tick）。書かれていなければ fallback */
    public static float hit(String anim, float fallback) {
        float v = HITS.computeIfAbsent(anim, AnimTiming::read);
        return v <= 0 ? fallback : v;
    }

    private static float read(String anim) {
        try (InputStream in = Ninkai.class.getResourceAsStream("/assets/ninkai/nk_anims/player/" + anim + ".json")) {
            if (in == null) return -1F;
            JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            if (!o.has("events")) return -1F;
            for (JsonElement e : o.getAsJsonArray("events")) {
                if (e.getAsJsonArray().get(1).getAsString().equals("hit")) return e.getAsJsonArray().get(0).getAsFloat();
            }
        } catch (IOException | RuntimeException e) {
            Ninkai.LOG.warn("ninkai: アニメ {} の当たり時刻を読めない", anim, e);
        }
        return -1F;
    }
}
