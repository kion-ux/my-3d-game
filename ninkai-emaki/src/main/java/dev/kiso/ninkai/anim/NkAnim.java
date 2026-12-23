package dev.kiso.ninkai.anim;

import dev.kiso.ninkai.util.NkId;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * サーバー → クライアントのアニメ再生指示。プレイヤーにも自作モブにも使える。
 * プレイヤー/人型NPCの全身アニメは {@code assets/ninkai/nk_anims/player/<name>.json}。
 */
public final class NkAnim {
    private NkAnim() {}

    public static void play(Entity entity, String anim) {
        play(entity, anim, 1F);
    }

    /** @param anim "player/cast_palm" のような nk_anims 以下のパス。人型は "cast_palm" と略せる */
    public static void play(Entity entity, String anim, float speed) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, new AnimPayload(entity.getId(), NkId.of(anim), speed, false));
    }

    public static void stop(Entity entity, String anim) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, new AnimPayload(entity.getId(), NkId.of(anim), 1F, true));
    }
}
