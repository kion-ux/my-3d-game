package dev.kiso.ninkai.client.cloth;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import javax.annotation.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import dev.kiso.ninkai.client.model.NkRenderTypes;

/**
 * 一人称の画面の中だけで揺れる布（腕に付いた翼や袖）。座標は視点（右 +X・上 +Y・手前 +Z、px）。
 * 体の当たりは持たず、{@link #pin} で上の段を、{@link #goal} でなりたい形を毎こま渡す。
 */
public final class ViewCloth {
    private static final float PX = 1F / 16F;
    private final ClothSheet sheet;
    private final ClothGrid g;
    private final ClothMesh mesh;
    private final ClothBody air = new ClothBody();
    private float left;
    private boolean fresh = true;

    public ViewCloth(ClothSheet sheet) {
        this.sheet = sheet;
        g = sheet.grid();
        mesh = new ClothMesh(sheet, g);
        mesh.unit = PX;
        for (int c = 0; c < g.cols; c++) g.len[c] = sheet.length[c] / (g.rows - 1) * PX;
        for (int r = 0; r < g.rows; r++) {
            float t = r / (float) (g.rows - 1);
            g.wide[r] = sheet.wide(t) * PX;
            g.hang[r] = sheet.hang(t) * PX;
        }
    }

    /** しばらく描かなかった後は、なりたい形から始める */
    public void reset() {
        fresh = true;
    }

    public void pin(int c, Vector3f px) {
        int i = c * 3;
        g.pinO[i] = g.pin[i];
        g.pinO[i + 1] = g.pin[i + 1];
        g.pinO[i + 2] = g.pin[i + 2];
        g.pin[i] = px.x * PX;
        g.pin[i + 1] = px.y * PX;
        g.pin[i + 2] = px.z * PX;
    }

    public void goal(int c, int row, Vector3f px, float pull) {
        int i = g.at(c, row);
        g.goal[i] = px.x * PX;
        g.goal[i + 1] = px.y * PX;
        g.goal[i + 2] = px.z * PX;
        g.pull[row * g.cols + c] = pull;
    }

    /** 風(ブロック/秒)を受けて dt 秒進める */
    public void step(float dt, float x, float y, float z) {
        air.airX = x;
        air.airY = y;
        air.airZ = z;
        if (fresh || dt <= 0F || dt > 0.5F) {
            if (!fresh && dt <= 0F) return;
            System.arraycopy(g.pin, 0, g.pinO, 0, g.pin.length);
            System.arraycopy(g.goal, 0, g.p, 0, g.p.length);
            System.arraycopy(g.pin, 0, g.p, 0, g.pin.length);
            System.arraycopy(g.p, 0, g.o, 0, g.p.length);
            fresh = false;
            left = 0F;
        }
        left += Math.min(dt, 0.1F);
        int n = Math.min(13, (int) (left / ClothGrid.STEP));
        left = Mth.clamp(left - n * ClothGrid.STEP, 0F, ClothGrid.STEP);
        for (int i = 1; i <= n; i++) g.step(air, i / (float) n);
        g.present(left);
        mesh.stale();
    }

    /** @param view 視点(px) → 描く所 */
    public void draw(Matrix4f view, MultiBufferSource buffers, ResourceLocation tex, @Nullable ResourceLocation glow, float glowing, float beat, int light) {
        Matrix4f m = view.scale(16F, new Matrix4f());
        mesh.build(0);
        float[] rim = ClothArt.rim(tex, sheet);
        put(m, buffers.getBuffer(RenderType.entityCutout(tex)), rim, 0xFFFFFFFF, light, -1F);
        if (glow != null && glowing > 0.02F)
            put(m, buffers.getBuffer(NkRenderTypes.glow(glow, false)), rim, (int) (Math.min(1F, glowing) * 255F) << 24 | 0xFFFFFF, LightTexture.FULL_BRIGHT, beat);
    }

    private void put(Matrix4f m, VertexConsumer out, float[] rim, int color, int light, float beat) {
        ClothMesh.eye(null);
        mesh.draw(m, out, color, light, OverlayTexture.NO_OVERLAY, beat, 0F);
        mesh.rim(m, out, rim, color, light, OverlayTexture.NO_OVERLAY, beat);
    }
}
