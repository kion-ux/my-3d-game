package dev.kiso.ninkai.block;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;
import net.neoforged.neoforgespi.locating.IModFile;

/**
 * 建材の目録。jar の中の {@code ninkai_blocks/index.json} に並ぶファイルを読む。
 * 新しい一族は Java を触らず、tools/blocks に絵と形を足して build.py を走らせるだけで増やせる。
 */
final class BlockCatalog {
    private BlockCatalog() {}

    static Map<String, BlockSpec> load(IModFile file) {
        Map<String, BlockSpec> out = new LinkedHashMap<>();
        for (JsonElement name : read(file, "index.json").getAsJsonArray("files")) {
            for (Map.Entry<String, JsonElement> e : read(file, name.getAsString() + ".json").getAsJsonObject("blocks").entrySet()) {
                if (out.put(e.getKey(), new BlockSpec(e.getKey(), e.getValue().getAsJsonObject())) != null) {
                    throw new IllegalStateException("建材のIDが重複: " + e.getKey());
                }
            }
        }
        return out;
    }

    private static JsonObject read(IModFile file, String name) {
        try (Reader r = Files.newBufferedReader(file.findResource("ninkai_blocks", name), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(r).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException("建材の目録を読めない: " + name, e);
        }
    }
}
