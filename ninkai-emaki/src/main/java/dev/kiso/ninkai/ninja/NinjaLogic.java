package dev.kiso.ninkai.ninja;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * 忍データを変更する唯一の入口（サーバー側）。他分野は {@link NinjaData} のフィールドを直接書き換えず、必ずここを通す。
 * 本体はコア担当が実装する（補正・同期・レベルアップ演出）。
 */
public final class NinjaLogic {
    private NinjaLogic() {}

    /** 足りなければ何もせず false。プレイヤー以外（NPC等）は常に true */
    public static boolean spendChakra(LivingEntity who, float amount) {
        if (!(who instanceof Player p) || p.isCreative()) return true;
        NinjaData d = NinjaData.of(p);
        if (d.chakra < amount) return false;
        d.chakra -= amount;
        return true;
    }

    public static boolean spendStamina(LivingEntity who, float amount) {
        if (!(who instanceof Player p) || p.isCreative()) return true;
        NinjaData d = NinjaData.of(p);
        if (d.stamina < amount) return false;
        d.stamina -= amount;
        return true;
    }

    public static void addExp(ServerPlayer player, int amount) {}

    /** {@link NinjaData} を本人へ同期 */
    public static void sync(ServerPlayer player) {}

    /** {@link NinjaStatus} を周囲（本人を含む）へ同期。フィールドを変えたら呼ぶ */
    public static void syncStatus(Entity entity) {}
}
