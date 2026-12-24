package dev.kiso.ninkai.client.combat.melee;

import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.melee.MeleeStyle;
import dev.kiso.ninkai.combat.melee.MeleeStyles;
import dev.kiso.ninkai.ninja.NinjaStatus;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;

/**
 * 懐。書や巻物のような得物でない物を持ったまま素手で戦う間は、手に描かない（しまった扱い）。
 * 使い始めれば（右クリック）すぐ手に戻り、打ち合いが途切れて5秒たっても戻る。
 */
public final class Bosom {
    private static final int KEEP = 100;
    private static final Map<LivingEntity, Long> LAST = new WeakHashMap<>();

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

    /** この手の物を描かずにおくか */
    public static boolean hides(LivingEntity who, ItemStack stack) {
        if (stack.isEmpty() || !(who instanceof Player) || who.isUsingItem() || stack.getItem() instanceof ShieldItem || !NinjaStatus.of(who).ninjaMode) return false;
        MeleeStyle main = MeleeStyles.of(who.getMainHandItem());
        return !main.armed && !MeleeStyles.of(stack).armed && fighting(who);
    }

    /** 拳が空いているか */
    static boolean bare(LivingEntity who) {
        ItemStack s = who.getMainHandItem();
        return !who.isUsingItem() && (s.isEmpty() || hides(who, s));
    }
}
