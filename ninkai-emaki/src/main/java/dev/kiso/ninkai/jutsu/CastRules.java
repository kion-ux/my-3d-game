package dev.kiso.ninkai.jutsu;

import dev.kiso.ninkai.core.CoreRules;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.util.NkId;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * 発動できるかの確認。クライアントの予測とサーバーの本番が同じコードを通る。
 * 順番は固定: 習得 → 封術・行動不能 → チャクラ → クールダウン（→ サーバーだけ: イベント、術ごとの条件）。
 */
public final class CastRules {
    private static final ResourceLocation SEALED = NkId.of("sealed");
    /** この状態異常の間は印を結べず、結んでいる最中なら崩れる */
    private static final List<ResourceLocation> STUNS = List.of(NkId.of("frozen"), NkId.of("slumber"), NkId.of("stagger"));
    /** 通信のずれで「明けた直後に押したのに弾かれた」が起きないための猶予 */
    private static final int COOLDOWN_GRACE = 3;

    private CastRules() {}

    @Nullable
    public static CastFail check(Player p, Jutsu j, boolean manual) {
        NinjaData d = NinjaData.of(p);
        if (!d.knows(j.id())) return CastFail.of(CastFail.Reason.NOT_LEARNED, j);
        if (j.style() != null && !j.style().wields(p)) return CastFail.weapon(j);
        CastFail body = checkBody(p, j);
        if (body != null) return body;
        CastFail chakra = checkChakra(p, j, JutsuMath.compute(p, j, manual).cost);
        if (chakra != null) return chakra;
        int left = d.cooldownLeft(j.id(), p.level().getGameTime());
        if (left > (p.level().isClientSide ? 0 : COOLDOWN_GRACE) && !(p.isCreative() && CoreRules.of(p.level()).creativeNoCooldown())) {
            return CastFail.cooldown(j, left);
        }
        return null;
    }

    /** 封術と行動不能（NPC にも使う） */
    @Nullable
    public static CastFail checkBody(LivingEntity who, @Nullable Jutsu j) {
        if (who.getActiveEffectsMap().isEmpty()) return null;
        // 封術でも体術は使える（気の流れでなく体そのものの技だから）
        if ((j == null || j.school() != School.TAIJUTSU && !j.school().blade()) && has(who, SEALED)) return CastFail.of(CastFail.Reason.SEALED, j);
        return stunned(who) ? CastFail.of(CastFail.Reason.STUNNED, j) : null;
    }

    public static boolean stunned(LivingEntity who) {
        if (who.getActiveEffectsMap().isEmpty()) return false;
        for (ResourceLocation id : STUNS) {
            if (has(who, id)) return true;
        }
        return false;
    }

    @Nullable
    static CastFail checkChakra(Player p, Jutsu j, float cost) {
        float have = NinjaData.of(p).chakra;
        return p.isCreative() || have + 0.5F >= cost ? null : CastFail.chakra(j, cost, have);
    }

    private static boolean has(LivingEntity who, ResourceLocation effect) {
        return BuiltInRegistries.MOB_EFFECT.getHolder(effect).map(who::hasEffect).orElse(false);
    }
}
