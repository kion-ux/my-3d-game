package dev.kiso.ninkai.jutsu;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;

/** 印の列 ⇔ 術の対応表（両サイド）。手動結印の判定と、HUD の「この先に続く術」の候補表示に使う。 */
public final class SignIndex {
    @Nullable private static volatile Map<List<HandSign>, Jutsu> bySigns;

    private SignIndex() {}

    private static Map<List<HandSign>, Jutsu> index() {
        Map<List<HandSign>, Jutsu> m = bySigns;
        if (m == null) {
            m = new HashMap<>();
            for (Jutsu j : NkJutsu.REGISTRY) {
                if (!j.signs().isEmpty()) m.putIfAbsent(j.signs(), j);
            }
            bySigns = m;
        }
        return m;
    }

    /** 列が完全に一致する術（習得の有無は問わない） */
    @Nullable
    public static Jutsu find(List<HandSign> signs) {
        return signs.isEmpty() ? null : index().get(signs);
    }

    /** 列が完全に一致する、習得済みの術 */
    @Nullable
    public static Jutsu find(Collection<ResourceLocation> learned, List<HandSign> signs) {
        Jutsu j = find(signs);
        return j != null && learned.contains(j.id()) ? j : null;
    }

    /** ここまでの列から始まる習得済みの術。短い列（すぐ出せる術）から並ぶ */
    public static List<Jutsu> candidates(Collection<ResourceLocation> learned, List<HandSign> prefix) {
        List<Jutsu> out = new ArrayList<>();
        for (ResourceLocation id : learned) {
            Jutsu j = NkJutsu.REGISTRY.get(id);
            if (j != null && j.signs().size() >= prefix.size() && !j.signs().isEmpty() && j.signs().subList(0, prefix.size()).equals(prefix)) out.add(j);
        }
        out.sort((a, b) -> a.signs().size() != b.signs().size() ? a.signs().size() - b.signs().size() : a.school().compareTo(b.school()));
        return out;
    }
}
