package dev.kiso.ninkai.core.event;

import dev.kiso.ninkai.jutsu.Jutsu;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.Event;

/**
 * 術の実効値を計算するたびに両サイドで飛ぶ。仙気功・薬・地形などの一時的な補正はここで掛け算する。
 * 結果がずれないよう、<b>両サイドで同じ判定になる情報</b>（NinjaStatus・属性・状態異常）だけを見ること。
 */
public final class JutsuStatsEvent extends Event {
    public final LivingEntity caster;
    public final Jutsu jutsu;
    public final boolean manual;
    /** 威力倍率 */
    public float power;
    /** 発動時の消費チャクラ */
    public float cost;
    /** クールダウン(tick) */
    public float cooldown;
    /** 1印あたりのtick */
    public float ticksPerSign;
    /** 印を一つも結ばずに放つ（化身と同じ系統の術） */
    public boolean signless;
    /** 毎秒の維持消費 */
    public float upkeep;

    public JutsuStatsEvent(LivingEntity caster, Jutsu jutsu, boolean manual, float power, float cost, float cooldown, float ticksPerSign, float upkeep) {
        this.caster = caster;
        this.jutsu = jutsu;
        this.manual = manual;
        this.power = power;
        this.cost = cost;
        this.cooldown = cooldown;
        this.ticksPerSign = ticksPerSign;
        this.upkeep = upkeep;
    }
}
