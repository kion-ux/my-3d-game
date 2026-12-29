package dev.kiso.ninkai.client.yasha;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.entity.NpcRenderer;
import dev.kiso.ninkai.client.model.NkLocomotion;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.entity.yasha.Migaru;
import dev.kiso.ninkai.entity.yasha.Yasha;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import org.joml.Matrix4f;

/** 夜叉の体。人ごとの違いは {@link Kao} に尋ねる */
final class YashaRenderer extends NpcRenderer<Yasha> {
    YashaRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public boolean shouldRender(Yasha y, Frustum frustum, double x, double yy, double z) {
        return y.scene() != Yasha.Scene.BURN && YashaClient.face(y) != null && super.shouldRender(y, frustum, x, yy, z);
    }

    @Override
    public void render(Yasha y, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        Kao f = YashaClient.face(y);
        if (f == null || f.mieru(y)) super.render(y, yaw, partial, pose, buffers, light);
    }

    @Override
    protected void renderExtra(Yasha y, NkModelInstance m, float partial, PoseStack pose, Matrix4f root, MultiBufferSource buffers, int light) {
        super.renderExtra(y, m, partial, pose, root, buffers, light);
        Kao f = YashaClient.face(y);
        if (f != null) f.kasaneru(y, m, pose, root, buffers, light);
    }

    @Override
    protected Mood mood(Yasha y, float partial) {
        Kao f = YashaClient.face(y);
        Mood m = f == null ? null : f.mood(y);
        return m == null ? super.mood(y, partial) : m;
    }

    @Override
    protected String runClip(Yasha y) {
        Kao f = YashaClient.face(y);
        return f == null ? super.runClip(y) : f.walk(y);
    }

    @Override
    protected void idle(Yasha y, NkLocomotion loco) {
        Kao f = YashaClient.face(y);
        if (f == null) return;
        loco.whenMoving(f.walk(y), f.stride(), s -> s.speed > 0.012F);
        loco.idle(f.guard(y), 0, s -> f.guards(y));
        loco.idle(f.idle(y), 0, null);
    }

    @Override
    protected void animate(Yasha y, NkModelInstance m, float partial) {
        super.animate(y, m, partial);
        Kao f = YashaClient.face(y);
        if (f != null) f.animate(y, m, partial);
        // 瞬歩: 消えて、別の所に現れる
        if (y.move() == Migaru.SHUNPO) {
            float t = y.moveAge() + partial, d = t < Migaru.KIE ? t / Migaru.KIE : 1 - (t - Migaru.KIE - 1.5F) / 4.5F;
            m.dissolve = Math.max(m.dissolve, Math.min(1, Math.max(0, d)));
        }
    }

    @Override
    protected boolean shouldShowName(Yasha y) {
        return false;
    }

    @Override
    protected double springRange(Yasha y) {
        return 48;
    }
}
