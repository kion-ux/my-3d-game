package dev.kiso.ninkai.client.anim;

import dev.kiso.ninkai.anim.AnimPayload;

/** アニメ再生パケットの受け口。人型(プレイヤー/NPC)なら人型アニメータへ、自作モブならモデルエンジンへ振り分ける。 */
public final class AnimDispatch {
    private AnimDispatch() {}

    public static void handle(AnimPayload p) {
    }
}
