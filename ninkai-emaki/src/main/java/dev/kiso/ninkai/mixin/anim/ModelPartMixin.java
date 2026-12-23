package dev.kiso.ninkai.mixin.anim;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.kiso.ninkai.client.anim.human.Bendable;
import dev.kiso.ninkai.client.anim.human.PartBend;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 曲げが付いた部品だけ自前で描く。描画を差し替えるMOD(Sodium等)より先に判断するため優先度を下げてある。 */
@Mixin(value = ModelPart.class, priority = 700)
public abstract class ModelPartMixin implements Bendable {
    @Shadow public boolean visible;
    @Shadow public boolean skipDraw;
    @Shadow @Final private List<ModelPart.Cube> cubes;
    @Shadow @Final private Map<String, ModelPart> children;
    @Unique private PartBend ninkai$bend;
    @Unique private PartBend.Mesh ninkai$body, ninkai$view;

    @Shadow public abstract void translateAndRotate(PoseStack pose);

    @Override
    public PartBend ninkai$bend() {
        return ninkai$bend;
    }

    @Override
    public void ninkai$bend(PartBend bend) {
        ninkai$bend = bend;
    }

    @Override
    public PartBend.Mesh ninkai$mesh(int slot) {
        return slot == 0 ? ninkai$body : ninkai$view;
    }

    @Override
    public void ninkai$mesh(int slot, PartBend.Mesh mesh) {
        if (slot == 0) ninkai$body = mesh;
        else ninkai$view = mesh;
    }

    @Inject(method = "copyFrom", at = @At("TAIL"))
    private void ninkai$copyBend(ModelPart from, CallbackInfo ci) {
        ninkai$bend = ((Bendable) (Object) from).ninkai$bend();
    }

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V", at = @At("HEAD"), cancellable = true)
    private void ninkai$renderBent(PoseStack pose, VertexConsumer out, int light, int overlay, int color, CallbackInfo ci) {
        PartBend bend = ninkai$bend;
        if (bend == null) return;
        ci.cancel();
        if (!visible || cubes.isEmpty() && children.isEmpty()) return;
        pose.pushPose();
        translateAndRotate(pose);
        if (!skipDraw) bend.draw((ModelPart) (Object) this, cubes, pose.last(), out, light, overlay, color);
        for (ModelPart child : children.values()) child.render(pose, out, light, overlay, color);
        pose.popPose();
    }
}
