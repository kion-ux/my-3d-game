package dev.kiso.ninkai.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.kiso.ninkai.client.model.NkDraw;
import dev.kiso.ninkai.client.model.NkModelInstance;
import java.util.Arrays;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;

/**
 * ふつうのモデル描画を横取りして頂点だけを採る。採った形は {@link FxDraw#captured} で炎・水・影・氷の素材に着せ替えられる。
 * 残像（その瞬間の姿勢を固めた物）も、毎フレーム採り直す龍頭もこれで作る。
 */
public final class FxCapture implements MultiBufferSource, VertexConsumer {
    /** 1頂点 = x y z u v nx ny nz */
    float[] data = new float[4096];
    int size;
    private Predicate<String> accept = t -> true;
    private boolean open;
    public ResourceLocation texture;

    private static final VertexConsumer VOID = new VertexConsumer() {
        @Override public VertexConsumer addVertex(float x, float y, float z) { return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv(float u, float v) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
    };

    /** 実体の今の姿勢を採る。原点は足元 */
    public static FxCapture entity(Entity e, float partial) {
        FxCapture c = new FxCapture();
        EntityRenderer<? super Entity> r = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(e);
        c.texture = r.getTextureLocation(e);
        String want = c.texture.toString();
        c.accept = t -> t.contains(want);
        PoseStack ps = new PoseStack();
        r.render(e, net.minecraft.util.Mth.lerp(partial, e.yRotO, e.getYRot()), partial, ps, c, LightTexture.FULL_BRIGHT);
        c.finish();
        return c;
    }

    /** 任意のモデル描画を採り直す（毎フレーム使い回してよい） */
    public FxCapture model(BiConsumer<PoseStack, MultiBufferSource> body) {
        size = 0;
        body.accept(new PoseStack(), this);
        finish();
        return this;
    }

    /** 模型の今の姿勢を採り直す。@param pose モデル座標(px) → 描く側の局所座標 */
    public FxCapture shape(NkModelInstance m, Matrix4f pose) {
        size = 0;
        NkDraw.shape(m, pose, this);
        finish();
        return this;
    }

    /** 採った面の写し。1面=4頂点×8個（x y z u v nx ny nz）。砕く・盛る・測るなど、点そのものが要る術のために */
    public float[] faces() {
        return Arrays.copyOf(data, size);
    }

    public boolean isEmpty() {
        return size < 32;
    }

    @Override
    public VertexConsumer getBuffer(RenderType type) {
        finish();
        return type.mode() == com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS && accept.test(type.toString()) ? this : VOID;
    }

    private void finish() {
        if (open) size += 8;
        open = false;
        size -= size % 32; // 途中の四角形は捨てる
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        if (open) size += 8;
        open = true;
        if (size + 8 > data.length) data = Arrays.copyOf(data, data.length * 2);
        data[size] = x;
        data[size + 1] = y;
        data[size + 2] = z;
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        data[size + 3] = u;
        data[size + 4] = v;
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        data[size + 5] = x;
        data[size + 6] = y;
        data[size + 7] = z;
        return this;
    }

    @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
    @Override public VertexConsumer setUv1(int u, int v) { return this; }
    @Override public VertexConsumer setUv2(int u, int v) { return this; }
}
