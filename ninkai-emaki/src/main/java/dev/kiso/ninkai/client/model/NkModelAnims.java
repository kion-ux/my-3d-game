package dev.kiso.ninkai.client.model;

import dev.kiso.ninkai.anim.AnimPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

/** サーバーからのアニメ指示（{@link dev.kiso.ninkai.anim.NkAnim}）を自作モデルの実体へ渡す。 */
public final class NkModelAnims {
    private NkModelAnims() {}

    /** @return 自作モデルの実体だったので処理した。false なら人型アニメ側が扱う */
    public static boolean handle(AnimPayload p) {
        Minecraft mc = Minecraft.getInstance();
        Entity e = mc.level == null ? null : mc.level.getEntity(p.entityId());
        if (e == null) return false;
        NkEntityRenderer<Entity> r = NkEntityRenderer.of(e);
        if (r == null) return false;
        NkAnimator a = r.instance(e).animator;
        var id = p.anim().getNamespace().equals("ninkai") ? a.resolve(p.anim().getPath()) : p.anim();
        if (p.stop()) a.stop(id);
        else a.play(id, p.speed());
        return true;
    }
}
