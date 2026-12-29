package dev.kiso.ninkai.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** {@link NkModelInstance} を頂点に変えて流すところ。姿勢はすでに計算済みで、ここでは行列を掛けるだけ。描画スレッド専用。 */
public final class NkDraw {
    /** 誰にどう見えるか */
    public enum Visibility {
        /** 普通に見える */ NORMAL,
        /** 透明化しているが味方には薄く見える */ GHOST,
        /** 透明だが発光の輪郭だけ見える */ OUTLINE,
        HIDDEN
    }

    private static final Matrix4f BASE = new Matrix4f(), IDENTITY = new Matrix4f();
    private static final float[] M = new float[12], N = new float[9];
    private static float[] scratch = new float[3 * 256];
    /** 直近1フレームに流した頂点数（負荷表示用） */
    static long vertices;

    /** 水鏡の中を描く間、目は水の下にある。裏向きの面を省く時の、目の高さのずれ（ふだんは 0） */
    private static float eyeY;

    private NkDraw() {}

    /** 折り返した世界を描く間だけ、目の高さを y（カメラ基準）に移す。終わったら 0 に戻すこと */
    public static void eye(float y) {
        eyeY = y;
    }

    /** 一番簡単な呼び方。pose はモデル座標(px)の原点と向きに合わせ、{@code scale(1/16)} 済みにしておく */
    public static void model(NkModelInstance m, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        model(m, pose.last().pose(), IDENTITY, buffers, light, overlay, Visibility.NORMAL);
    }

    /** @param root モデル座標(px) → pose の空間 */
    public static void model(NkModelInstance m, Matrix4f pose, Matrix4f root, MultiBufferSource buffers, int light, int overlay, Visibility visibility) {
        NkModel model = m.model();
        if (model == null || visibility == Visibility.HIDDEN || m.dissolve >= 1F) return;
        pose.mul(root, BASE);
        ResourceLocation texture = m.texture != null ? m.texture : model.texture;
        float lod = lodSize(BASE);
        boolean cull = NkClock.inWorld() && !NkCompat.shaderPack();
        if (visibility == Visibility.OUTLINE) {
            pass(m, model, buffers.getBuffer(RenderType.outline(texture)), light, overlay, m.color, lod, false, Kind.ALL);
            return;
        }
        int color = m.color;
        if (visibility == Visibility.GHOST) color = color & 0xFFFFFF | Mth.clamp((color >>> 24) * 38 / 255, 27, 255) << 24;
        boolean dissolving = m.dissolve > 0.001F;
        if (dissolving && !NkRenderTypes.canDissolve()) {
            color = color & 0xFFFFFF | (int) ((color >>> 24) * (1F - m.dissolve)) << 24;
            dissolving = false;
        }
        int alpha = color >>> 24;
        if (dissolving) {
            pass(m, model, buffers.getBuffer(NkRenderTypes.dissolve(texture, m.dissolveStyle)), light, overlay, color, lod, cull, Kind.DISSOLVE);
        } else if (alpha < 255) {
            if (alpha < 4) return;
            pass(m, model, buffers.getBuffer(NkRenderTypes.depth(texture)), light, overlay, 0xFFFFFFFF, lod, cull, Kind.SOLID);
            pass(m, model, buffers.getBuffer(RenderType.entityTranslucentCull(texture)), light, overlay, color, lod, cull, Kind.ALL);
        } else {
            RenderType solid = RenderType.entityCutout(texture);
            VertexConsumer out = m.foil ? com.mojang.blaze3d.vertex.VertexMultiConsumer.create(new Glint(buffers.getBuffer(RenderType.entityGlintDirect())), buffers.getBuffer(solid)) : buffers.getBuffer(solid);
            pass(m, model, out, light, overlay, color, lod, cull, Kind.SOLID);
            if (model.hasTranslucent) pass(m, model, buffers.getBuffer(RenderType.entityTranslucentCull(texture)), light, overlay, color, lod, cull, Kind.TRANSLUCENT);
        }
        ResourceLocation glow = m.glowTexture != null ? m.glowTexture : model.glow;
        float strength = m.glow * alpha / 255F * (dissolving ? Math.max(0F, 1F - m.dissolve * 1.6F) : 1F);
        if (glow != null && strength > 0.02F) {
            int c = model.glowAdditive ? 0xFF000000 | gray(strength) : (int) (strength * 255F) << 24 | 0xFFFFFF;
            pass(m, model, buffers.getBuffer(NkRenderTypes.glow(glow, model.glowAdditive)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, c, lod, cull, Kind.GLOW);
        }
    }

    /** 付与の光。模型の絵は1面が小さいので、そのままの UV では光の筋が1面に収まらず、ほとんど見えない */
    private record Glint(VertexConsumer out) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            out.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            out.setUv(u * 7F, v * 7F);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    }

    /** 体の上へ、別の絵を1枚重ねる（垂れた墨など）。model の後に、同じ pose と root で呼ぶ */
    static void coat(NkModelInstance m, Matrix4f pose, Matrix4f root, VertexConsumer out, int light) {
        NkModel model = m.model();
        if (model == null || m.dissolve > 0.001F) return;
        pose.mul(root, BASE);
        pass(m, model, out, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF, lodSize(BASE), NkClock.inWorld() && !NkCompat.shaderPack(), Kind.SOLID);
    }

    /** 形だけを流す（炎や水の素材で塗り直す時）。裏向きの面も省かず、発光の重ね描きもしない */
    public static void shape(NkModelInstance m, Matrix4f pose, VertexConsumer out) {
        NkModel model = m.model();
        if (model == null) return;
        BASE.set(pose);
        pass(m, model, out, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, m.color, 0F, false, Kind.ALL);
    }

    private enum Kind { SOLID, TRANSLUCENT, ALL, GLOW, DISSOLVE }

    private static int gray(float v) {
        int i = Mth.clamp((int) (v * 255F), 0, 255);
        return i << 16 | i << 8 | i;
    }

    /** 画面上で約1画素に満たない箱の大きさ(px)。これより小さい箱は描かない */
    private static float lodSize(Matrix4f base) {
        if (!NkClock.inWorld() || NkCompat.shaderPack()) return 0F;
        float d = (float) Math.sqrt(base.m30() * base.m30() + base.m31() * base.m31() + base.m32() * base.m32());
        if (d < 12F) return 0F;
        Minecraft mc = Minecraft.getInstance();
        float perBlock = mc.getWindow().getHeight() * 0.5F / (float) Math.tan(Math.toRadians(mc.options.fov().get()) * 0.5) / d;
        float scale = (float) Math.cbrt(Math.abs(base.determinant3x3())); // 1px の大きさ(ブロック)
        return ModelConfig.lodPixels() / Math.max(perBlock * scale, 1e-6F);
    }

    private static void pass(NkModelInstance m, NkModel model, VertexConsumer out, int light, int overlay, int color, float lod, boolean cull, Kind kind) {
        float[] g = m.global;
        for (NkModel.Bone b : model.bones) {
            if (m.hidden[b.index]) continue;
            NkModel.Geo[] a = kind == Kind.TRANSLUCENT ? NkModel.NONE : b.solid, t = kind == Kind.SOLID ? NkModel.NONE : b.translucent;
            if (a.length == 0 && t.length == 0) continue;
            if (!matrices(g, b.index * 12)) continue; // 拡大0 = 隠した骨
            for (NkModel.Geo geo : a) geo(m, model, b, geo, out, light, overlay, color, lod, cull, kind);
            for (NkModel.Geo geo : t) geo(m, model, b, geo, out, light, overlay, color, lod, cull, kind);
        }
    }

    /** M = BASE × 骨、N = 法線用（余因子行列。拡大が軸ごとに違っても正しい向きになる） */
    private static boolean matrices(float[] g, int o) {
        Matrix4f r = BASE;
        for (int c = 0; c < 4; c++) {
            float x = g[o + c * 3], y = g[o + c * 3 + 1], z = g[o + c * 3 + 2];
            M[c * 3] = r.m00() * x + r.m10() * y + r.m20() * z;
            M[c * 3 + 1] = r.m01() * x + r.m11() * y + r.m21() * z;
            M[c * 3 + 2] = r.m02() * x + r.m12() * y + r.m22() * z;
        }
        M[9] += r.m30();
        M[10] += r.m31();
        M[11] += r.m32();
        N[0] = M[4] * M[8] - M[5] * M[7];
        N[1] = M[5] * M[6] - M[3] * M[8];
        N[2] = M[3] * M[7] - M[4] * M[6];
        N[3] = M[7] * M[2] - M[8] * M[1];
        N[4] = M[8] * M[0] - M[6] * M[2];
        N[5] = M[6] * M[1] - M[7] * M[0];
        N[6] = M[1] * M[5] - M[2] * M[4];
        N[7] = M[2] * M[3] - M[0] * M[5];
        N[8] = M[0] * M[4] - M[1] * M[3];
        float det = M[0] * N[0] + M[1] * N[1] + M[2] * N[2];
        if (Math.abs(det) < 1e-18F) return false;
        if (det < 0F) for (int i = 0; i < 9; i++) N[i] = -N[i];
        return true;
    }

    private static void geo(NkModelInstance m, NkModel model, NkModel.Bone b, NkModel.Geo geo, VertexConsumer out, int light, int overlay, int color, float lod, boolean cull,
                            Kind kind) {
        int quads = lod <= 0F ? geo.quads : geo.visible(lod);
        if (quads == 0) return;
        int verts = geo.vertsNeeded[quads - 1];
        if (scratch.length < verts * 3) scratch = new float[verts * 3 * 2];
        float[] s = scratch, v = geo.verts;
        float m0 = M[0], m1 = M[1], m2 = M[2], m3 = M[3], m4 = M[4], m5 = M[5], m6 = M[6], m7 = M[7], m8 = M[8], m9 = M[9], m10 = M[10], m11 = M[11];
        for (int i = 0, n = verts * 3; i < n; i += 3) {
            float x = v[i], y = v[i + 1], z = v[i + 2];
            s[i] = m0 * x + m3 * y + m6 * z + m9;
            s[i + 1] = m1 * x + m4 * y + m7 * z + m10;
            s[i + 2] = m2 * x + m5 * y + m8 * z + m11;
        }
        boolean flatLight = kind == Kind.GLOW, dissolve = kind == Kind.DISSOLVE;
        float upY = NkClock.inWorld() ? 1F : -1F; // 発光は平行光の影響を受けない向きの法線で流す（GUI では光が下から来る座標系）
        int[] index = geo.index, tints = m.tints;
        float[] uv = geo.uv, normals = geo.normals;
        float height = Math.max(model.max.y - model.min.y, 0.01F);
        for (int q = 0; q < quads; q++) {
            int a = index[q * 4] * 3, c = index[q * 4 + 1] * 3, d = index[q * 4 + 2] * 3, e = index[q * 4 + 3] * 3;
            float nx, ny, nz;
            if (!geo.smooth) {
                float x = normals[q * 3], y = normals[q * 3 + 1], z = normals[q * 3 + 2];
                nx = N[0] * x + N[3] * y + N[6] * z;
                ny = N[1] * x + N[4] * y + N[7] * z;
                nz = N[2] * x + N[5] * y + N[8] * z;
                float l = 1F / (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                nx *= l;
                ny *= l;
                nz *= l;
                // カメラは pose の原点付近にいる。明らかに裏を向いた面は流さない（画面の揺れの分だけ余裕を見る）
                if (cull && nx * s[a] + ny * (s[a + 1] - eyeY) + nz * s[a + 2] > 0.3F) continue;
            } else {
                nx = 0;
                ny = 1;
                nz = 0;
            }
            int argb = color;
            if (geo.tint[q] >= 0 && !flatLight) argb = multiply(color, tints[geo.tint[q]]);
            if (flatLight) {
                nx = 0;
                ny = upY;
                nz = 0;
            }
            for (int k = 0; k < 4; k++) {
                int p = k == 0 ? a : k == 1 ? c : k == 2 ? d : e;
                if (geo.smooth && !flatLight) {
                    int o = q * 12 + k * 3;
                    float x = normals[o], y = normals[o + 1], z = normals[o + 2];
                    nx = N[0] * x + N[3] * y + N[6] * z;
                    ny = N[1] * x + N[4] * y + N[7] * z;
                    nz = N[2] * x + N[5] * y + N[8] * z;
                    float l = 1F / (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                    nx *= l;
                    ny *= l;
                    nz *= l;
                }
                int ov = overlay;
                if (dissolve) {
                    float h = (v[p + 1] + b.py - model.min.y) / height, sweep = m.dissolveSweep, abs = Math.abs(sweep);
                    float th = m.dissolve * (1F + abs) - abs * (sweep >= 0F ? h : 1F - h);
                    argb = argb & 0xFFFFFF | Mth.clamp((int) (th * 255F), 0, 255) << 24;
                    ov = geo.cell[q * 8 + k * 2] & 0xFFFF | geo.cell[q * 8 + k * 2 + 1] << 16;
                }
                out.addVertex(s[p], s[p + 1], s[p + 2], argb, uv[q * 8 + k * 2], uv[q * 8 + k * 2 + 1], ov, light, nx, ny, nz);
            }
            vertices += 4;
        }
    }

    private static int multiply(int a, int b) {
        if (a == 0xFFFFFFFF) return b;
        int r = (a >> 16 & 255) * (b >> 16 & 255) / 255, g = (a >> 8 & 255) * (b >> 8 & 255) / 255, bl = (a & 255) * (b & 255) / 255;
        return (a >>> 24) * (b >>> 24) / 255 << 24 | r << 16 | g << 8 | bl;
    }
}
