package dev.kiso.ninkai.combat.melee;

import dev.kiso.ninkai.combat.Hit;
import java.util.List;
import net.minecraft.world.entity.LivingEntity;

/** 型の固有の働き。サーバーで呼ばれる。必要な物だけ書けばよい */
public interface MeleeHooks {
    MeleeHooks NONE = new MeleeHooks() {};

    /** 動き出し */
    default void onStart(MeleeSwing s) {}

    /** 溜めている間、毎tick（サーバー）。ticks=溜めに入ってから */
    default void onCharge(LivingEntity who, int ticks) {}

    /** 当たる瞬間（当たり判定の前。空振りでも呼ぶ） */
    default void onStrike(MeleeSwing s) {}

    /** 相手1体ごと、与える直前。状態異常や飛ばす向きをここで足す */
    default void prepare(MeleeSwing s, LivingEntity target, Hit hit) {}

    /** 相手1体に当たった（防がれた時は呼ばない） */
    default void onHit(MeleeSwing s, LivingEntity target, Hit.Result result) {}

    /** この手が当たり終えた。struck は当たった相手（空なら空振り） */
    default void afterStrike(MeleeSwing s, List<LivingEntity> struck) {}

    /** 次の手へ移った・構えが解けた・打ち切られた（cut） */
    default void onEnd(MeleeSwing s, boolean cut) {}
}
