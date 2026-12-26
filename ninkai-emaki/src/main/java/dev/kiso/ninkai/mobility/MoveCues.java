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

    /** 宙で瞬身した印（{@link MoveAction#DASH} の power に足す） */
    public static final int AIR = 10;
    /** 稲妻走り: 前の瞬身と35度以上違う向きなら、待たずに続けられる（向きの内積がこれ未満） */
    public static final double CHAIN_TURN = Math.cos(Math.toRadians(35));

    private MoveCues() {}

    public static Cue of(Entity who, MoveAction action, Vec3 dir, float power) {
        Vec3 feet = who.position();
        Vec3 body = feet.add(0, who.getBbHeight() * 0.5, 0);
        return switch (action) {
            case DASH -> {
                boolean air = power >= AIR;
                int link = Mth.clamp((int) power % AIR, 0, 2);
                float side = side(who.getYRot(), dir), a = Math.abs(side);
                String sound = air ? "move.dash_air" : a <= 67.5F ? "move.dash" : "move.dash_side";
                yield new Cue(air ? airClip(side) : groundClip(side), fx(who, "move/dash", body, dir, 1F + link * 0.16F, link, air ? 1F : 0F, side), sound, 0.8F + link * 0.08F, (a > 112.5F ? 0.92F : 1F) * STEP[link]);
            }
            case BRAKE -> {
                float side = side(who.getYRot(), dir);
                yield new Cue(Math.abs(side) <= 67.5F ? "dash_tome" : side > 0 ? "dash_tome_r" : "dash_tome_l", fx(who, "move/brake", feet, dir, power, side), "move.dash_brake", Mth.clamp(0.45F + power * 0.5F, 0.5F, 1F), 1.1F - power * 0.15F);
            }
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

    /** 稲妻走りで上がっていく音の高さ */
    private static final float[] STEP = {1F, 1.12F, 1.26F};

    private static List<FxPayload> fx(Entity who, String id, Vec3 pos, Vec3 dir, float scale, float... params) {
        return List.of(new FxPayload(NkId.of(id), pos, dir, Vec3.ZERO, scale, -1, who.getId(), -1, who.getRandom().nextInt(), params));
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

    /** 向き yaw から見た、進む方向（度。0=前、+=右、±180=後ろ） */
    public static float side(float yaw, Vec3 dir) {
        return Mth.wrapDegrees((float) (Mth.atan2(dir.z, dir.x) * Mth.RAD_TO_DEG) - 90F - yaw);
    }

    /** 地を蹴る瞬身の姿（8方向） */
    public static String groundClip(float side) {
        float a = Math.abs(side);
        String way = a <= 22.5F ? "f" : a >= 157.5F ? "b" : (a <= 67.5F ? "f" : a <= 112.5F ? "" : "b") + (side > 0 ? "r" : "l");
        return "dash_" + way;
    }

    /** 宙の瞬身の姿（前・後ろ・右・左） */
    private static String airClip(float side) {
        float a = Math.abs(side);
        return a <= 60F ? "dash_air_f" : a >= 140F ? "dash_air_b" : side > 0 ? "dash_air_r" : "dash_air_l";
    }
}
