package dev.kiso.ninkai.client.jutsu.katon;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.util.NkId;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;

/** 隕星の岩。板状に割れた面と灼けた継ぎ目を持つ、半径およそ1の彫刻（tools/fx/katon.py の insei で彫る。+Y が尾根、-Y が焼けた腹） */
final class InseiIwa {
    /** 墨 → 焦げ茶 → 灰をかぶった岩 → 赤熱 → 橙 → 金 → 白。0.55 から上は継ぎ目の色 */
    static final FxRamp HADA = FxRamp.stops(0F, 0x060509, 0.10F, 0x15111A, 0.22F, 0x2E2529, 0.34F, 0x55423C, 0.46F, 0x82614C, 0.53F, 0x8E3A20, 0.62F, 0xC63A10, 0.72F, 0xF26A16, 0.83F, 0xFFA63A, 0.92F, 0xFFDC7E, 1F, 0xFFF8DC);
    /** 大岩（約2,900面）と、遠くや小さな石に使う粗い岩（約300面） */
    static final String OO = "insei", KO = "insei_ko";
    private static final Map<String, float[]> CACHE = new HashMap<>();

    private InseiIwa() {}

    static FxStyle skin() {
        return FxStyle.ghost(NkId.of("textures/nk/jutsu/insei.png")).ramp(HADA).flow("noise", 0.22F).uvB(2, 2).scrollB(0.002F, 0.004F).glow(0.5F).bloom(0.45F).lit(0).soft(0).solid(true);
    }

    /** 置いた所を中心に、置いた向きで描く */
    static void draw(FxDraw d, FxStyle s, String which, float size) {
        d.push().scale(size).mesh(s, CACHE.computeIfAbsent(which, InseiIwa::load)).pop();
    }

    private static float[] load(String name) {
        try (Reader r = Minecraft.getInstance().getResourceManager().openAsReader(NkId.of("fx_mesh/katon/" + name + ".json"))) {
            JsonArray a = JsonParser.parseReader(r).getAsJsonArray();
            float[] f = new float[a.size()];
            for (int i = 0; i < f.length; i++) f[i] = a.get(i).getAsInt() / (i % 6 < 3 ? 1000F : i % 6 < 5 ? 10000F : 255F);
            return f;
        } catch (Exception e) {
            Ninkai.LOG.error("隕星の岩 {} が読めない", name, e);
            return new float[0];
        }
    }
}
