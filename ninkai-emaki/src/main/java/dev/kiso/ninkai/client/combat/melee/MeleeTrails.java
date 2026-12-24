package dev.kiso.ninkai.client.combat.melee;

import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.combat.CombatState;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.player.LocalPlayer;

/**
 * 型の id → 軌跡の描き方。登録の無い型は共通の軌跡になる。
 * <pre>{@code MeleeTrails.register("sumizome/fude", cut -> cut.draw(8, (d, age) -> …));}</pre>
 */
public final class MeleeTrails {
    private static final Map<String, MeleeTrail> ALL = new HashMap<>();
    private static final List<MeleeCut> LIVE = new ArrayList<>();
    private static MeleeTrail common = c -> {};

    private MeleeTrails() {}

    public static void register(String style, MeleeTrail trail) {
        ALL.put(style, trail);
    }

    /** 登録の無い型に使う軌跡 */
    public static void common(MeleeTrail trail) {
        common = trail;
    }

    /** 共通の軌跡。自分の絵に重ねたい時に */
    public static MeleeTrail common() {
        return common;
    }

    /** fx "core/melee_swing" の受け口 */
    public static void play(FxContext c) {
        MeleeCut cut = MeleeCut.of(c);
        if (cut == null) return;
        LIVE.removeIf(o -> o.who == cut.who && o.age > o.hit);
        LIVE.add(cut);
        Bosom.touch(cut.who);
        ALL.getOrDefault(cut.style.id, common).play(cut);
    }

    public static void tick() {
        for (MeleeCut c : LIVE) if (!CombatState.stiff(c.who)) c.age++;
        LIVE.removeIf(c -> c.age > c.hit + 24 || c.who.isRemoved());
    }

    public static void clear() {
        LIVE.clear();
    }

    /** いま振っている手。無ければ null */
    @Nullable
    public static MeleeCut of(net.minecraft.world.entity.Entity e) {
        for (int i = LIVE.size() - 1; i >= 0; i--) if (LIVE.get(i).who == e) return LIVE.get(i);
        return null;
    }

    /** 地に足を据えて打つ間、本人の歩みを抑える割合（1=そのまま） */
    public static float stride(LocalPlayer p) {
        MeleeCut c = of(p);
        if (c == null || !p.onGround() || c.move.kind == dev.kiso.ninkai.combat.melee.MeleeMove.Kind.SPRINT) return 1F;
        return c.age <= c.hit + 2 ? 0.3F : c.age <= c.hit + 5 ? 0.6F : 1F;
    }
}
