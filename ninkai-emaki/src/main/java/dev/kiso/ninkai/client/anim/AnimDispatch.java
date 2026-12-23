package dev.kiso.ninkai.client.anim;

import dev.kiso.ninkai.anim.AnimPayload;
import dev.kiso.ninkai.client.anim.human.HumanAnimator;
import dev.kiso.ninkai.client.model.NkModelAnims;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/** アニメ再生パケットの受け口。人型(プレイヤー/NPC)なら人型アニメータへ、自作モブならモデルエンジンへ振り分ける。 */
public final class AnimDispatch {
    private AnimDispatch() {}

    public static void handle(AnimPayload p) {
        if (NkModelAnims.handle(p)) return;
        Minecraft mc = Minecraft.getInstance();
        Entity e = mc.level == null ? null : mc.level.getEntity(p.entityId());
        if (!(e instanceof LivingEntity who)) return;
        if (p.stop()) HumanAnimator.of(who).stop(p.anim());
        else HumanAnimator.of(who).play(who, p.anim(), p.speed());
    }
}
