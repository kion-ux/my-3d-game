package dev.kiso.ninkai.mobility;

import dev.kiso.ninkai.anim.AnimPayload;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.util.NkId;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 一瞬の動きに付く演出（全身アニメ・エフェクト・音）の対応表。本人のクライアントは先読みですぐ再生し、
 * サーバーは本人以外へ同じものを配る。両者がずれないよう、ここだけに書く。
 */
public final class MoveCues {
    /** @param clip 再生するアニメ（null=なし） @param sound 音ID（null=なし） */
    public record Cue(@Nullable String clip, List<FxPayload> fx, @Nullable String sound, float volume, float pitch) {}

    private MoveCues() {}

    public static Cue of(Entity who, MoveAction action, Vec3 dir, float power) {
        Vec3 feet = who.position();
        Vec3 body = feet.add(0, who.getBbHeight() * 0.5, 0);
        return switch (action) {
            case DASH -> new Cue(dashClip(who.getYRot(), dir), fx(who, "move/dash", body, dir, 1F), "move.dash", 0.8F, 1F);
            case AIR_JUMP -> new Cue("air_jump", fx(who, "move/air_jump", feet, dir, 1F), "move.air_jump", 0.7F, 1F);
            case WALL_JUMP -> new Cue(kickClip(who.getYRot(), dir), fx(who, "move/wall_jump", feet, dir, 1F), "move.wall_jump", 0.8F, 1F);
            case CHARGE_JUMP -> new Cue(power > 0.3F ? "leap" : null, fx(who, "move/charge_jump", feet, dir, 0.6F + power), "move.charge_jump", 0.7F + power * 0.5F, 1.1F - power * 0.25F);
            case VAULT -> new Cue(power < 0F ? "vault_hand_l" : "vault_hand", fx(who, "move/vault", feet, dir, Math.abs(power)), "move.vault", 0.6F, 1F);
            case VAULT_CAT -> new Cue("vault_cat", fx(who, "move/vault", feet, dir, power), "move.vault", 0.7F, 0.9F);
            case VAULT_ROLL -> new Cue("vault_roll", fx(who, "move/vault", feet, dir, power), "move.vault", 0.6F, 0.82F);
            case SLIDE -> new Cue(null, fx(who, "move/slide", feet, dir, 0.6F + power), "move.slide", 0.8F, 0.92F + power * 0.12F);
            case DIVE -> new Cue(null, fx(who, "move/dive", body, dir, 1F), "move.dive", 0.8F, 1F);
            case LAND_ROLL -> new Cue("land_roll", fx(who, "move/land", feet, dir, landScale(power)), "move.land_roll", 0.8F, 1F);
            case LAND_HARD -> new Cue("land_hard", fx(who, "move/land", feet, dir, landScale(power) * 1.3F), "move.land_hard", 0.9F, 1F);
            case SPLASH -> new Cue(null, fx(who, "move/water_splash", feet, dir, power), "move.splash", Math.min(1F, 0.3F + power * 0.4F), 1F);
            case SUBSTITUTE -> new Cue("substitute", List.of(), "move.substitute", 1F, 1F);
        };
    }

    private static float landScale(float height) {
        return Mth.clamp(0.5F + height * 0.06F, 0.6F, 2F);
    }

    private static List<FxPayload> fx(Entity who, String id, Vec3 pos, Vec3 dir, float scale) {
        return List.of(new FxPayload(NkId.of(id), pos, dir, Vec3.ZERO, scale, -1, who.getId(), -1, who.getRandom().nextInt(), new float[0]));
    }

    public static AnimPayload anim(Entity who, String clip) {
        return new AnimPayload(who.getId(), NkId.of(clip), 1F, false);
    }

    /** 壁を蹴って飛ぶ向きから、三角跳びの姿（右へ・左へ・前へ・後ろへ）を選ぶ */
    static String kickClip(float yaw, Vec3 dir) {
        float d = Mth.wrapDegrees((float) (Mth.atan2(dir.z, dir.x) * Mth.RAD_TO_DEG) - 90F - yaw);
        if (Math.abs(d) <= 22F) return "tri_f";
        if (Math.abs(d) >= 138F) return "tri_b";
        return d > 0 ? "tri_r" : "tri_l";
    }

    /** 体の向き yaw に対する移動方向から、前後左右の瞬身アニメを選ぶ */
    public static String dashClip(float yaw, Vec3 dir) {
        float moveYaw = (float) (Mth.atan2(dir.z, dir.x) * Mth.RAD_TO_DEG) - 90F;
        float d = Mth.wrapDegrees(moveYaw - yaw);
        if (Math.abs(d) <= 50F) return "dash_f";
        if (Math.abs(d) >= 130F) return "dash_b";
        return d > 0 ? "dash_r" : "dash_l";
    }
}
