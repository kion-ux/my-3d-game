package dev.kiso.ninkai.client.gui;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.util.NkId;
import java.io.IOException;
import java.io.Reader;
import java.text.Normalizer;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;

/** 術の検索。いまの言語に関わらず、漢字・仮名・ローマ字・英名のどれでも引ける。 */
final class Finder {
    private static final Map<Jutsu, String> TEXT = new IdentityHashMap<>();
    private static int epoch = -1;
    private static JsonObject ja = new JsonObject(), en = new JsonObject();

    private Finder() {}

    /** 空白で区切った語をすべて含むか */
    static boolean match(Jutsu j, String query) {
        if (epoch != Kit.epoch()) {
            epoch = Kit.epoch();
            TEXT.clear();
            ja = load("ja_jp");
            en = load("en_us");
        }
        String text = TEXT.computeIfAbsent(j, Finder::text);
        for (String w : fold(query).split("\\s+")) if (!text.contains(w)) return false;
        return true;
    }

    private static String text(Jutsu j) {
        StringBuilder b = new StringBuilder();
        String key = j.langKey(), school = "school.ninkai." + j.school().getSerializedName(), id = j.id().getPath();
        for (JsonObject o : new JsonObject[] {ja, en}) for (String k : new String[] {key, key + ".yomi", school}) if (o.has(k)) b.append(o.get(k).getAsString()).append('\n');
        b.append(Lang.view(j).name).append('\n').append(id.replace('/', '\n').replace('_', ' ')).append('\n').append(id.replace("_", ""));
        return fold(b.toString());
    }

    /** 全角と半角、大文字と小文字、片仮名と平仮名の違いを無くす */
    private static String fold(String s) {
        StringBuilder b = new StringBuilder(Normalizer.normalize(s, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).strip());
        for (int i = 0; i < b.length(); i++) if (b.charAt(i) >= 'ァ' && b.charAt(i) <= 'ヶ') b.setCharAt(i, (char) (b.charAt(i) - 0x60));
        return b.toString();
    }

    private static JsonObject load(String lang) {
        var file = Minecraft.getInstance().getResourceManager().getResource(NkId.of("lang/" + lang + ".json"));
        if (file.isEmpty()) return new JsonObject();
        try (Reader r = file.get().openAsReader()) {
            return JsonParser.parseReader(r).getAsJsonObject();
        } catch (IOException | RuntimeException e) {
            return new JsonObject();
        }
    }
}
