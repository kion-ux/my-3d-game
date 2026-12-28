package dev.kiso.ninkai.client.combat.melee;

import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.melee.Kamae;
import dev.kiso.ninkai.combat.melee.MeleeStyle;
import dev.kiso.ninkai.combat.melee.MeleeStyles;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.ninja.NinjaStatus;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;

/**
 * 懐。書や巻物のような得物でない物を持ったまま素手で戦う間は、手に描かない（しまった扱い）。
 * 使い始めれば（右クリック）すぐ手に戻り、打ち合いが途切れて5秒たっても戻る。
 * 術の演出が続いている間も同じ（長い奥義は {@link #keep} で、終わるまでの長さを伝える）。
 */
public final class Bosom {
    private static final int KEEP = 100;
    private static final Set<String> SCHOOLS = Arrays.stream(School.values()).map(School::getSerializedName).collect(Collectors.toUnmodifiableSet());
    private static final Map<LivingEntity, Long> LAST = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> UNTIL = new WeakHashMap<>();

    private Bosom() {}

    /** 打った・受けた */
    static void touch(LivingEntity who) {
        LAST.put(who, who.level().getGameTime());
    }

    /** 打ち合いの最中か（受けの構えと、最後の一打から5秒を含む） */
    public static boolean fighting(LivingEntity who) {
        if (CombatState.guarding(who)) touch(who);
        Long t = LAST.get(who);
        return t != null && who.level().getGameTime() - t < KEEP;
    }

    /** 術の演出が続く間（tick）、得物でない物をしまっておく。短くは縮めない */
    public static void keep(LivingEntity who, int ticks) {
        UNTIL.merge(who, who.level().getGameTime() + ticks, Math::max);
    }

    /** 術の演出が届いた。使い手が忍なら、しばらくしまっておく（FxRegistry から） */
    public static void technique(FxPayload p) {
        String path = p.id().getPath();
        int i = path.indexOf('/');
        var level = Minecraft.getInstance().level;
        if (i > 0 && p.entityId() >= 0 && level != null && SCHOOLS.contains(path.substring(0, i)) && level.getEntity(p.entityId()) instanceof Player who) keep(who, KEEP);
    }

    private static boolean casting(LivingEntity who) {
        Long t = UNTIL.get(who);
        return t != null && who.level().getGameTime() < t;
    }

    private record Drawn(MeleeStyle style, long at) {}
    private static final Map<LivingEntity, Drawn> DRAWN = new WeakHashMap<>();
    private static final Map<LivingEntity, Kamae> KAMAE = new WeakHashMap<>();

    static void drawn(LivingEntity who, MeleeStyle style) {
        DRAWN.put(who, new Drawn(style, who.level().getGameTime()));
    }

    /** 得物を鞘に納めているか。サーバーの MeleeWatch と同じ時の数え方（納める型だけ） */
    public static boolean sheathed(LivingEntity who) {
        MeleeStyle style = MeleeStyles.of(who.getMainHandItem());
        if (style.sheath == null) return false;
        long now = who.level().getGameTime();
        Kamae k = CombatState.kamae(who), was = KAMAE.put(who, k);
        if (was != null && was != k) DRAWN.put(who, new Drawn(style, k == Kamae.IAI ? now - 33 : now)); // 構え替えで納める・抜く
        if (k == Kamae.JOUDAN || k == Kamae.WAKI) return false;
        int full = k == Kamae.IAI ? 60 : 74;
        Drawn d = DRAWN.get(who);
        if (d != null && d.style == style && now - d.at < full && CombatState.guarding(who)) DRAWN.put(who, new Drawn(style, now));
        return d == null || d.style != style || now - d.at >= full;
    }

    /** この手の物を描かずにおくか */
    public static boolean hides(LivingEntity who, ItemStack stack) {
        if (stack.isEmpty() || !(who instanceof Player) || who.isUsingItem() || stack.getItem() instanceof ShieldItem || !NinjaStatus.of(who).ninjaMode) return false;
        MeleeStyle main = MeleeStyles.of(who.getMainHandItem());
        return !main.armed && !MeleeStyles.of(stack).armed && (fighting(who) || casting(who));
    }

    /** 拳が空いているか */
    static boolean bare(LivingEntity who) {
        ItemStack s = who.getMainHandItem();
        return !who.isUsingItem() && (s.isEmpty() || hides(who, s));
    }
}
