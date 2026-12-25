package dev.kiso.ninkai.client.fx.wind;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.kiso.ninkai.client.camera.FlightCamera;
import dev.kiso.ninkai.client.input.MoveClientConfig;
import dev.kiso.ninkai.client.input.move.MoveEngine;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 速さの線。画面の縁から、飛んでいく先の一点へ向かう不揃いな白い筋。規則正しい放射にならないよう、
 * 1本ごとに角度・太さ・長さ・寿命が違い、縁に近いほど太い。
 */
public final class WindLines {
    private static final int MAX = 118;
    /** 手の層の視野角（バニラの固定値） */
    private static final double HAND_TAN = Math.tan(Math.toRadians(35));
    private static float worldTan = 0.7F, power;
    private static float cx, cy;
    private static double last;
    private static int quiet;
    private static final Vector3f V = new Vector3f();

    private WindLines() {}

    /** 世界の描画に使った射影を控える（一人称の糸と、消える点の位置に使う） */
    public static void projection(Matrix4f p) {
        if (p.m11() > 0.05F) worldTan = 1F / p.m11();
    }

    /** 世界の座標を手の層で同じ画面位置に見せる、横と縦の倍率 */
    static double handScale() {
        return HAND_TAN / worldTan;
    }

    static void cut() {
        power = 0F;
        quiet = 6;
    }

    public static void tick() {
        if (quiet > 0) quiet--;
    }

    /** 手を描いた後、GUI の前に毎フレーム */
    public static void render(float partial) {
        Minecraft mc = Minecraft.getInstance();
        float option = MoveClientConfig.SPEED_LINES.get().floatValue();
        float want = option <= 0F || quiet > 0 || mc.player == null || mc.getCameraEntity() != mc.player || mc.options.getCameraType().isMirrored() ? 0F
            : Mth.clamp((float) ((FlightCamera.rush() - 14) / 11) * (1F + 0.25F * WindStreaks.open()), 0F, 1.25F);
        double now = FlightCamera.seconds();
        float dt = (float) Mth.clamp(now - last, 0, 0.1);
        last = now;
        power += (want - power) * (1F - (float) Math.exp(-dt * (want > power ? 7F : 9F)));
        if (power < 0.01F) return;

        Vec3 v = MoveEngine.motionO().lerp(MoveEngine.motion(), partial);
        float w = mc.getWindow().getWidth(), h = mc.getWindow().getHeight(), aspect = w / h;
        if (v.lengthSqr() > 1.0E-4) {
            mc.gameRenderer.getMainCamera().rotation().transformInverse(V.set((float) v.x, (float) v.y, (float) v.z)).normalize();
            // 進む先が画面の外なら、縁の手前で止める。後ろ向きに飛ぶ時は遠ざかる点が消える点になる
            float z = Math.max(0.25F, Math.abs(V.z)), s = V.z > 0 ? -1F : 1F;
            float x = Mth.clamp(s * V.x / z / worldTan / aspect, -0.55F, 0.55F), y = Mth.clamp(s * V.y / z / worldTan, -0.6F, 0.6F), k = 1F - (float) Math.exp(-dt * 9);
            cx += (x - cx) * k;
            cy += (y - cy) * k;
        }
        draw(w, h, (float) (now * 20), option);
    }

    private static float hash(int a, int b) {
        int n = a * 374761393 + b * 668265263;
        n = (n ^ n >>> 13) * 1274126177;
        return ((n ^ n >>> 16) & 0xFFFF) / 65535F;
    }

    private static void draw(float w, float h, float t, float option) {
        float ox = (cx * 0.5F + 0.5F) * w, oy = (0.5F - cy * 0.5F) * h, unit = h / 720F;
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        int count = Math.min(MAX, Math.round(26 + power * (MAX - 40)));
        for (int i = 0; i < count; i++) {
            float period = 3.2F + 4.2F * hash(i, 7), clock = t / period + hash(i, 3) * 9;
            int turn = (int) clock;
            float u = clock - turn;
            float r0 = hash(i, turn * 5 + 11), r1 = hash(i, turn * 5 + 12), r2 = hash(i, turn * 5 + 13), r3 = hash(i, turn * 5 + 14);
            if (r3 > 0.45F + power * 0.5F) continue; // 休む筋。まばらと密が入れ替わる
            float ang = (i + r0 * 2.6F) / count * Mth.TWO_PI, dx = Mth.cos(ang), dy = Mth.sin(ang);
            // 縁までの距離
            float ex = dx > 0 ? (w - ox) / dx : dx < 0 ? -ox / dx : 1.0E9F, ey = dy > 0 ? (h - oy) / dy : dy < 0 ? -oy / dy : 1.0E9F, edge = Math.min(ex, ey);
            float len = (0.07F + 0.30F * r1 * r1 * r1 + 0.12F * power * r2) * (0.75F + 0.35F * power);
            // 奥から縁へ流れ去る
            float inner = edge * (1F - len * (1.15F - 0.75F * u)), outer = edge * 1.06F;
            float thick = unit * (1.1F + 8.5F * r2 * r2 * r2 * (0.5F + 0.7F * power)) * (0.55F + 0.45F * Mth.sin(u * Mth.PI));
            float a = option * Mth.clamp(power * 1.5F + 0.12F, 0F, 1F) * (0.55F + 0.45F * r1) * Mth.sin(Mth.PI * Mth.clamp(u * 0.92F + 0.08F, 0F, 1F));
            blade(b, ox + 1.5F * unit, oy + 1.5F * unit, dx, dy, inner, outer, thick * 1.12F, 0x20, 0x22, 0x28, a * 0.22F);
            blade(b, ox, oy, dx, dy, inner, outer, thick, 0xFB, 0xFA, 0xF4, a);
        }
        MeshData mesh = b.build();
        if (mesh == null) return;
        Matrix4f proj = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting sort = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, w, h, 0, -10, 10), VertexSorting.ORTHOGRAPHIC_Z);
        RenderSystem.getModelViewStack().pushMatrix().identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        BufferUploader.drawWithShader(mesh);
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.defaultBlendFunc();
        RenderSystem.getModelViewStack().popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(proj, sort);
    }

    /** 内側が尖り、縁で太い刃。先ほど透けて、画の真ん中を邪魔しない */
    private static void blade(BufferBuilder b, float ox, float oy, float dx, float dy, float inner, float outer, float thick, int r, int g, int bl, float a) {
        float mid = Mth.lerp(0.55F, inner, outer), nx = -dy, ny = dx;
        int a0 = 0, a1 = (int) (a * 200), a2 = (int) (a * 255);
        float m = thick * 0.42F, o = thick;
        v(b, ox + dx * inner, oy + dy * inner, r, g, bl, a0);
        v(b, ox + dx * mid + nx * m, oy + dy * mid + ny * m, r, g, bl, a1);
        v(b, ox + dx * mid - nx * m, oy + dy * mid - ny * m, r, g, bl, a1);
        v(b, ox + dx * mid + nx * m, oy + dy * mid + ny * m, r, g, bl, a1);
        v(b, ox + dx * outer + nx * o, oy + dy * outer + ny * o, r, g, bl, a2);
        v(b, ox + dx * mid - nx * m, oy + dy * mid - ny * m, r, g, bl, a1);
        v(b, ox + dx * mid - nx * m, oy + dy * mid - ny * m, r, g, bl, a1);
        v(b, ox + dx * outer + nx * o, oy + dy * outer + ny * o, r, g, bl, a2);
        v(b, ox + dx * outer - nx * o, oy + dy * outer - ny * o, r, g, bl, a2);
    }

    private static void v(BufferBuilder b, float x, float y, int r, int g, int bl, int a) {
        b.addVertex(x, y, 0F).setColor(r, g, bl, a);
    }
}
