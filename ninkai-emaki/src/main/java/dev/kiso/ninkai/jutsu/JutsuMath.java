package dev.kiso.ninkai.jutsu;

import dev.kiso.ninkai.core.CoreRules;
import dev.kiso.ninkai.core.NkAttributes;
import dev.kiso.ninkai.core.event.JutsuStatsEvent;
import dev.kiso.ninkai.ninja.Mastery;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaStat;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;

/** 術の実効値の計算。<b>両サイドで同じ結果</b>になるので、HUD の消費量表示にもそのまま使える。 */
public final class JutsuMath {
    /** 1印あたりの基本tick */
    public static final float BASE_SIGN_TICKS = 5F;
    /** これより速くは結べない（人の目で印が見分けられる限界） */
    public static final float MIN_SIGN_TICKS = 2.2F;

    private JutsuMath() {}

    /** 威力に効く能力値: 体術・剣術=体、瞳術=幻、その他=忍 */
    public static NinjaStat powerStat(School school) {
        return switch (school) {
            case TAIJUTSU, KENJUTSU -> NinjaStat.TAI;
            case DOUJUTSU -> NinjaStat.GEN;
            default -> NinjaStat.NIN;
        };
    }

    public static JutsuStatsEvent compute(LivingEntity who, Jutsu j, boolean manual) {
        CoreRules r = CoreRules.of(who.level());
        float power = r.power() * (float) NkAttributes.value(who, NkAttributes.JUTSU_POWER, 1.0);
        float cost = j.chakraCost() * r.chakraCost();
        float costScale = (float) NkAttributes.value(who, NkAttributes.CHAKRA_COST, 1.0);
        float speed = r.signSpeed() * (float) NkAttributes.value(who, NkAttributes.SIGN_SPEED, 1.0);
        if (who instanceof Player p) {
            NinjaData d = NinjaData.of(p);
            int stage = d.masteryStage(j.id()).ordinal();
            power *= (1F + 0.012F * d.stat(powerStat(j.school()))) * (1F + 0.04F * stage);
            costScale *= 1F - 0.05F * stage;
            speed *= (1F + 0.012F * d.stat(NinjaStat.IN)) * (1F + 0.08F * stage);
            if (d.affinity == j.school()) {
                power *= 1.1F;
                costScale *= 0.9F;
            }
        }
        cost *= costScale;
        if (manual) {
            power *= r.manualPower();
            cost *= r.manualCost();
        }
        JutsuStatsEvent e = new JutsuStatsEvent(who, j, manual, power, cost, j.cooldownTicks() * r.cooldown(),
            BASE_SIGN_TICKS / speed, j.upkeepPerSecond() * r.chakraCost() * costScale);
        NeoForge.EVENT_BUS.post(e);
        e.ticksPerSign = e.signless ? 0.01F : dev.kiso.ninkai.item.souzou.Charms.signTicks(who, j, Math.max(MIN_SIGN_TICKS, e.ticksPerSign));
        e.cost = Math.max(0F, e.cost);
        e.upkeep = Math.max(0F, e.upkeep);
        return e;
    }

    /** いま発動した場合の消費チャクラ（HUD 用） */
    public static float cost(LivingEntity who, Jutsu j) {
        return compute(who, j, false).cost;
    }

    public static float upkeepPerTick(LivingEntity who, Jutsu j) {
        return j.upkeepPerSecond() <= 0F ? 0F : compute(who, j, false).upkeep / 20F;
    }

    public static Mastery mastery(LivingEntity who, Jutsu j) {
        // NPC は中伝相当で揃える。皆伝の豪華な見た目はプレイヤーの到達点に取っておく
        return who instanceof Player p ? NinjaData.of(p).masteryStage(j.id()) : Mastery.CHUUDEN;
    }
}
