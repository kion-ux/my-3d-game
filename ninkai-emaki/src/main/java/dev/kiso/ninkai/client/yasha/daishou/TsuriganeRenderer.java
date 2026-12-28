package dev.kiso.ninkai.client.yasha.daishou;

import dev.kiso.ninkai.client.model.NkEntityRenderer;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.entity.yasha.daishou.Tsurigane;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/** 大鐘坊の鐘。何処にどう傾いているかは {@link Tsurigane#sugata} が毎フレーム決める */
final class TsuriganeRenderer extends NkEntityRenderer<Tsurigane> {
    static final float OOKISA = 1.44F;

    TsuriganeRenderer(EntityRendererProvider.Context c) {
        super(c, "yasha/tsurigane", 0);
    }

    @Override
    public boolean shouldRender(Tsurigane t, Frustum f, double x, double y, double z) {
        if (t.hidden() || t.owner() == null) return false;
        Vec3 c = t.sugata(0).at();
        return f.isVisible(new AABB(c, c).inflate(4.5));
    }

    @Override
    protected void root(Tsurigane t, NkModelInstance m, float partial, Matrix4f out) {
        Tsurigane.Sugata s = t.sugata(partial);
        Vec3 d = s.at().subtract(t.getPosition(partial));
        float yaw = t.owner() == null ? 0 : Mth.rotLerp(partial, t.owner().yBodyRotO, t.owner().yBodyRot);
        // 落ちてくる鐘は回らない。打ち下ろす鐘は、地に着くまでに向きが決まる
        if (t.mode() == Tsurigane.OCHIRU) yaw = 0;
        else if (t.mode() == Tsurigane.TATAKI) yaw = Mth.wrapDegrees(yaw) * (1 - Math.min(1, t.age(partial) / t.dur()));
        else if (t.mode() == Tsurigane.KOMA) yaw = mawari(t.level().getGameTime() + partial);
        else if (t.mode() == Tsurigane.TAORE) yaw = 40 * (float) Math.sqrt(t.age(partial));
        out.identity().translate((float) d.x, (float) d.y, (float) d.z).rotate(new Quaternionf().rotationTo(0, 1, 0, (float) s.up().x, (float) s.up().y, (float) s.up().z)).rotateY(-yaw * Mth.DEG_TO_RAD).scale(OOKISA / 16F);
    }

    /** 独楽の回り（度） */
    static float mawari(float time) {
        return Mth.wrapDegrees((time % 3600) * 53F);
    }

    @Override
    protected void animate(Tsurigane t, NkModelInstance m, float partial) {
        m.visible("hibi", t.hibi() > 0);
        m.glow = 0.6F + 0.25F * t.hibi();
    }

    /** 中に閉じ込められていれば、内側は暗い */
    @Override
    protected int getBlockLightLevel(Tsurigane t, BlockPos p) {
        return inside(t) ? 7 : super.getBlockLightLevel(t, p);
    }

    @Override
    protected int getSkyLightLevel(Tsurigane t, BlockPos p) {
        return inside(t) ? 1 : 15;
    }

    static boolean inside(Tsurigane t) {
        return t.victim() != null && t.victim() == Minecraft.getInstance().player;
    }

    @Override
    protected boolean shouldShowName(Tsurigane t) {
        return false;
    }
}
