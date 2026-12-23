package dev.kiso.ninkai.client.anim.hand;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.client.anim.rig.HandRig;
import dev.kiso.ninkai.util.NkId;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 指まで動く忍の手（{@code tools/anim/gen_hand.py} の出力）。頂点は骨の局所座標で持ち、描くたびに {@link HandRig} の行列で動かす。
 * 左手は右手の鏡像。
 */
public final class HandMesh implements ResourceManagerReloadListener {
    public static final HandMesh FIRST_PERSON = new HandMesh("hand_fp"), THIRD_PERSON = new HandMesh("hand_tp");
    private static final int STRIDE = 11;
    /** 材質番号。この3つだけ持ち主のスキンの色で染める */
    private static final int SKIN = 0, SLEEVE = 3, NAIL = 4;

    private record Mesh(ResourceLocation texture, float scale, HandRig.Bone[] bones, float[] verts, int[] quads) {}

    private final String name;
    @Nullable private Mesh mesh;
    private Matrix4f[] palette = {};
    private Matrix3f[] normals = {};
    private float[] world = {};

    private HandMesh(String name) {
        this.name = name;
    }

    @Override
    public void onResourceManagerReload(ResourceManager manager) {
        ResourceLocation at = NkId.of("nk_hands/" + name + ".json");
        try (Reader r = manager.openAsReader(at)) {
            JsonObject o = JsonParser.parseReader(r).getAsJsonObject();
            List<HandRig.Bone> bones = new ArrayList<>();
            for (var b : o.getAsJsonArray("bones")) bones.add(HandRig.Bone.parse(b.getAsString()));
            JsonArray vs = o.getAsJsonArray("verts"), qs = o.getAsJsonArray("quads");
            float[] v = new float[vs.size()];
            for (int i = 0; i < v.length; i++) v[i] = vs.get(i).getAsFloat();
            int[] q = new int[qs.size()];
            for (int i = 0; i < q.length; i++) q[i] = qs.get(i).getAsInt();
            mesh = new Mesh(NkId.of(o.get("texture").getAsString()), o.get("scale").getAsFloat(), bones.toArray(HandRig.Bone[]::new), v, q);
            palette = new Matrix4f[bones.size()];
            normals = new Matrix3f[bones.size()];
            for (int i = 0; i < palette.length; i++) {
                palette[i] = new Matrix4f();
                normals[i] = new Matrix3f();
            }
            world = new float[v.length / STRIDE * 6];
        } catch (IOException | RuntimeException e) {
            mesh = null; // 手が描けなくても遊べるようにする。原因は記録に残す
            LogUtils.getLogger().error("ninkai: 手の模型 {} を読めません", at, e);
        }
    }

    public boolean ready() {
        return mesh != null;
    }

    /**
     * @param pose   手首を原点とし、手の局所座標(px)がそのまま使える姿勢
     * @param shape  指の形(20)
     * @param armRot 手首から見た前腕の向き（左手でもそのままの値。鏡像は中で扱う）
     * @param tone   肌・袖・爪に掛ける色
     */
    public void draw(PoseStack pose, MultiBufferSource buffers, float[] shape, Quaternionf armRot, boolean left, SkinTone tone, int light) {
        Mesh m = mesh;
        if (m == null) return;
        Quaternionf arm = left ? new Quaternionf(armRot.x, -armRot.y, -armRot.z, armRot.w) : armRot;
        HandRig.palette(m.bones, shape, arm, palette);
        for (int i = 0; i < palette.length; i++) palette[i].get3x3(normals[i]);

        float sx = left ? -m.scale : m.scale;
        Vector3f t = new Vector3f();
        float[] v = m.verts;
        for (int i = 0, o = 0; i < v.length; i += STRIDE, o += 6) {
            int b = (int) v[i];
            palette[b].transformPosition(v[i + 1], v[i + 2], v[i + 3], t);
            world[o] = t.x * sx;
            world[o + 1] = t.y * m.scale;
            world[o + 2] = t.z * m.scale;
            normals[b].transform(t.set(v[i + 6], v[i + 7], v[i + 8])).normalize();
            world[o + 3] = left ? -t.x : t.x;
            world[o + 4] = t.y;
            world[o + 5] = t.z;
        }

        VertexConsumer out = buffers.getBuffer(RenderType.entityCutout(m.texture));
        PoseStack.Pose p = pose.last();
        int[] q = m.quads;
        for (int i = 0; i < q.length; i += 4) {
            for (int k = 0; k < 4; k++) {
                int n = q[i + (left ? 3 - k : k)], a = n * STRIDE, o = n * 6;
                float ao = v[a + 9];
                int c = switch ((int) v[a + 10]) {
                    case SKIN -> tone.skin();
                    case SLEEVE -> tone.sleeve();
                    case NAIL -> tone.nail();
                    default -> 0xFFFFFF;
                };
                out.addVertex(p, world[o], world[o + 1], world[o + 2]).setColor((c >> 16 & 255) / 255F * ao, (c >> 8 & 255) / 255F * ao, (c & 255) / 255F * ao, 1F)
                    .setUv(v[a + 4], v[a + 5]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, world[o + 3], world[o + 4], world[o + 5]);
            }
        }
    }
}
