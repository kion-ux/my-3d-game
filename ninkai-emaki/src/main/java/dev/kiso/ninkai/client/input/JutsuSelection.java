package dev.kiso.ninkai.client.input;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.ninja.NinjaData;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;

/** どの系統のどの術を選んでいるか（クライアントだけが持つ状態）。HUD と入力が共有する。実装は入力担当が育てる。 */
public final class JutsuSelection {
    private static School school = School.KATON;
    private static final Map<School, Jutsu> CHOSEN = new EnumMap<>(School.class);
    @Nullable private static Jutsu previous;

    private JutsuSelection() {}

    public static School school() {
        return school;
    }

    /** 系統キーで順送りになる術（習得済みで、利用者が隠していないもの） */
    public static List<Jutsu> ring(School s) {
        NinjaData data = NinjaData.of(Minecraft.getInstance().player);
        return NkJutsu.bySchool(s).stream().filter(j -> data.knows(j.id())).toList();
    }

    @Nullable
    public static Jutsu selected(School s) {
        List<Jutsu> ring = ring(s);
        Jutsu j = CHOSEN.get(s);
        return j != null && ring.contains(j) ? j : ring.isEmpty() ? null : ring.get(0);
    }

    @Nullable
    public static Jutsu selected() {
        return selected(school);
    }

    @Nullable
    public static Jutsu previous() {
        return previous;
    }

    public static void select(Jutsu j) {
        Jutsu now = selected();
        if (now != null && now != j) previous = now;
        school = j.school();
        CHOSEN.put(school, j);
    }

    /** 系統キー: 別の系統なら切り替え、同じ系統なら次の術へ */
    public static void press(School s) {
        List<Jutsu> ring = ring(s);
        if (ring.isEmpty()) {
            school = s;
            return;
        }
        Jutsu now = selected(s);
        select(s != school || now == null ? now : ring.get((ring.indexOf(now) + 1) % ring.size()));
    }
}
