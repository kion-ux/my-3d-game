package dev.kiso.ninkai.combat;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/**
 * 被弾を横取りする術（空蝉・水鏡・砂盾・返し鏡・剛体など）のための登録口。バニラの攻撃にも術にも効く。
 * <pre>{@code
 * Defense.add(player, "utsusemi", 40, (who, src, amount) -> { swap(who); return Defense.EVADE; });
 * Defense.add(player, "goutai", 200, (who, src, amount) -> amount * 0.5F);
 * }</pre>
 */
public final class Defense {
    /** 完全に回避した。ノックバックも状態異常も受けず、この防御はその場で外れる */
    public static final float EVADE = -1F;
    /** 完全に防いだ。防御は残る */
    public static final float BLOCK = -2F;

    @FunctionalInterface
    public interface Interceptor {
        /** @return 受けるダメージ。{@link #EVADE} / {@link #BLOCK} も返せる */
        float intercept(LivingEntity who, DamageSource source, float amount);
    }

    record Entry(String id, long until, Interceptor body) {}

    private Defense() {}

    /** 同じ id は上書き。ticks が過ぎると自然に外れる */
    public static void add(LivingEntity who, String id, int ticks, Interceptor body) {
        CombatState s = CombatState.of(who);
        if (s.defenses == null) s.defenses = new ArrayList<>(2);
        s.defenses.removeIf(e -> e.id.equals(id));
        s.defenses.add(new Entry(id, who.level().getGameTime() + ticks, body));
    }

    public static void remove(LivingEntity who, String id) {
        CombatState s = CombatState.get(who);
        if (s != null && s.defenses != null) s.defenses.removeIf(e -> e.id.equals(id));
    }

    public static boolean active(LivingEntity who, String id) {
        CombatState s = CombatState.get(who);
        if (s == null || s.defenses == null) return false;
        long now = who.level().getGameTime();
        for (Entry e : s.defenses) if (e.id.equals(id) && e.until > now) return true;
        return false;
    }

    /** @return 残ったダメージ。負なら無効化された */
    static float apply(LivingEntity who, DamageSource source, float amount) {
        CombatState s = CombatState.get(who);
        if (s == null || s.defenses == null || s.defenses.isEmpty()) return amount;
        long now = who.level().getGameTime();
        s.defenses.removeIf(e -> e.until <= now);
        for (Entry e : List.copyOf(s.defenses)) {
            amount = e.body.intercept(who, source, amount);
            if (amount == EVADE) s.defenses.remove(e);
            if (amount < 0) return amount;
        }
        return amount;
    }
}
