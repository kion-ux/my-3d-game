package dev.kiso.ninkai.entity.look;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import io.netty.buffer.ByteBuf;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import net.minecraft.network.VarInt;
import net.minecraft.network.codec.ByteBufCodecs;

/**
 * jar に入っている部品と顔の名前の表。同じ版どうしなら並びが同じなので、送る時は番号1つで済む。
 * 表に無い名前（資源パックで足した物）は文字のまま送る。
 */
final class LookNames {
    private static final String DIR = "/assets/ninkai/nk_people/";
    static final LookNames PARTS, EYES, BROWS, MOUTHS, MARKS, PATTERNS;

    static {
        JsonObject faces = read("faces.json");
        PARTS = new LookNames(read("parts.json"));
        PATTERNS = new LookNames(read("patterns.json"));
        EYES = new LookNames(sub(faces, "eyes"));
        BROWS = new LookNames(sub(faces, "brows"));
        MOUTHS = new LookNames(sub(faces, "mouths"));
        MARKS = new LookNames(sub(faces, "marks"));
    }

    final List<String> names;
    private final Map<String, Integer> index = new HashMap<>();

    private LookNames(JsonObject o) {
        names = List.copyOf(new TreeSet<>(o.keySet()));
        for (int i = 0; i < names.size(); i++) index.put(names.get(i), i);
    }

    private static JsonObject sub(JsonObject o, String key) {
        return o.has(key) ? o.getAsJsonObject(key) : new JsonObject();
    }

    private static JsonObject read(String file) {
        try (InputStream in = LookNames.class.getResourceAsStream(DIR + file)) {
            if (in == null) throw new IOException("ファイルがありません");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException | RuntimeException e) {
            LogUtils.getLogger().error("ninkai: 人の部品表を読めません {}{}", DIR, file, e);
            return new JsonObject();
        }
    }

    boolean has(String name) {
        return index.containsKey(name);
    }

    void write(ByteBuf b, String name) {
        Integer i = index.get(name);
        VarInt.write(b, i == null ? 0 : i + 1);
        if (i == null) ByteBufCodecs.stringUtf8(64).encode(b, name);
    }

    String read(ByteBuf b) {
        int i = VarInt.read(b);
        if (i == 0) return ByteBufCodecs.stringUtf8(64).decode(b);
        return i <= names.size() ? names.get(i - 1) : "";
    }
}
