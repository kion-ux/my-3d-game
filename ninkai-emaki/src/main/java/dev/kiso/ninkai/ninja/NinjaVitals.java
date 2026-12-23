package dev.kiso.ninkai.ninja;

import dev.kiso.ninkai.core.CoreRules;
import dev.kiso.ninkai.core.NkAttributes;
import dev.kiso.ninkai.jutsu.CastState;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuMath;
import dev.kiso.ninkai.jutsu.JutsuModes;
import dev.kiso.ninkai.jutsu.NkJutsu;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/**
 * チャクラとスタミナの自然増減。サーバーと本人のクライアントが <b>同じ式</b> を毎tick計算するので、
 * パケットが20tickに1回でもゲージは滑らかに動く。
 */
public final class NinjaVitals {
    /** 術でチャクラを使った後、自然回復が止まるtick */
    static final int CHAKRA_DELAY = 20;
    /** スタミナを使った後、回復が始まるまでのtick */
    static final int STAMINA_DELAY = 20;
    private static final float STAMINA_PER_TICK = 1.25F;

    private NinjaVitals() {}

    /** 自然回復の毎tick量（練っていない時） */
    public static float chakraRegen(Player p, NinjaData d) {
        float perSecond = 1.2F + d.maxChakra() * 0.008F + d.stat(NinjaStat.KI) * 0.12F;
        return perSecond / 20F * (float) NkAttributes.value(p, NkAttributes.CHAKRA_REGEN, 1.0) * CoreRules.of(p.level()).chakraRegen();
    }

    /** 練っている間の毎tick量。1秒かけて立ち上がり、最大で毎秒12% */
    public static float kneadRegen(Player p, NinjaData d) {
        float ramp = Math.min(1F, d.kneadTicks / 20F);
        return d.maxChakra() * 0.006F * (0.25F + 0.75F * ramp) * CoreRules.of(p.level()).chakraRegen();
    }

    static void tick(Player p, NinjaData d) {
        d.bonusMaxChakra = (float) NkAttributes.value(p, NkAttributes.MAX_CHAKRA, 0.0);
        float max = d.maxChakra(), maxStamina = d.maxStamina();
        boolean kneading = NinjaStatus.of(p).move == MoveState.CHAKRA_CHARGE;
        d.kneadTicks = kneading ? d.kneadTicks + 1 : 0;
        if (kneading) {
            d.chakraDelay = 0;
            d.chakra += kneadRegen(p, d) + chakraRegen(p, d);
        } else if (d.chakraDelay > 0) {
            d.chakraDelay--;
        } else {
            d.chakra += chakraRegen(p, d);
        }
        d.chakra = Math.min(max, d.chakra);
        if (d.staminaDelay > 0) d.staminaDelay--;
        else d.stamina += STAMINA_PER_TICK;
        d.stamina = Math.min(maxStamina, d.stamina);
    }

    /** 本人のクライアントでの予測。維持消費も差し引く（サーバーでは CastManager が引く） */
    public static void clientTick(Player p) {
        NinjaData d = NinjaData.of(p);
        tick(p, d);
        if (!p.isCreative()) {
            float use = upkeepPerTick(p);
            if (use > 0F) d.chakra = Math.max(0F, d.chakra - use);
        }
    }

    /** いま続いている持続・切替・術装の維持消費の合計（毎tick） */
    public static float upkeepPerTick(Player p) {
        NinjaStatus st = NinjaStatus.of(p);
        CastState cast = CastState.of(p);
        float sum = 0F;
        if (cast.phase == CastState.Phase.CHANNEL && cast.jutsu != null) sum += JutsuMath.upkeepPerTick(p, cast.jutsu);
        for (ResourceLocation id : st.toggles) {
            Jutsu j = NkJutsu.REGISTRY.get(id);
            if (j != null) sum += JutsuMath.upkeepPerTick(p, j);
        }
        if (st.mode != null) {
            Jutsu j = JutsuModes.jutsuOf(st.mode);
            if (j != null) sum += JutsuMath.upkeepPerTick(p, j);
        }
        return sum;
    }

    /** サーバーの値をクライアントの予測へ反映する。わずかなずれは半分ずつ寄せてゲージを跳ねさせない */
    public static void reconcile(Player p, float chakra, float stamina, int chakraDelay, int staminaDelay) {
        NinjaData d = NinjaData.of(p);
        d.chakra = Math.abs(chakra - d.chakra) < 2F ? (chakra + d.chakra) * 0.5F : chakra;
        d.stamina = Math.abs(stamina - d.stamina) < 2F ? (stamina + d.stamina) * 0.5F : stamina;
        d.chakraDelay = chakraDelay;
        d.staminaDelay = staminaDelay;
    }
}
