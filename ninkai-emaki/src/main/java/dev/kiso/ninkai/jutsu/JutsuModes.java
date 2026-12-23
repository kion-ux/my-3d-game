package dev.kiso.ninkai.jutsu;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;

/** 術装モードの定義を引く（両サイド）。{@code jutsu.mode()} が毎回 new しても、ここでは1術1個に揃える。 */
public final class JutsuModes {
    private static final Map<Jutsu, Optional<JutsuMode>> MODES = new ConcurrentHashMap<>();
    @Nullable private static volatile Map<ResourceLocation, Jutsu> byId;

    private JutsuModes() {}

    @Nullable
    public static JutsuMode of(Jutsu j) {
        return MODES.computeIfAbsent(j, k -> Optional.ofNullable(k.mode())).orElse(null);
    }

    /** {@code NinjaStatus.mode} の値から、それを開く術 */
    @Nullable
    public static Jutsu jutsuOf(ResourceLocation modeId) {
        Map<ResourceLocation, Jutsu> m = byId;
        if (m == null) {
            m = new HashMap<>();
            for (Jutsu j : NkJutsu.REGISTRY) {
                JutsuMode mode = j.castType() == CastType.MODE ? of(j) : null;
                if (mode != null) m.put(mode.id(), j);
            }
            byId = m;
        }
        return m.get(modeId);
    }

    /** {@code NinjaStatus.mode} の値からモードの定義 */
    @Nullable
    public static JutsuMode byId(@Nullable ResourceLocation modeId) {
        Jutsu j = modeId == null ? null : jutsuOf(modeId);
        return j == null ? null : of(j);
    }
}
