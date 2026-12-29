package dev.kiso.ninkai.client.yasha;

import dev.kiso.ninkai.client.entity.NpcRenderer.Mood;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.client.model.NkWearables;
import dev.kiso.ninkai.entity.yasha.Yasha;
import com.mojang.blaze3d.vertex.PoseStack;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.MultiBufferSource;
import org.joml.Matrix4f;

/** 夜叉ひとりの「描き方」。立つ・歩く・表情・手の物の見え方だけを決める。舞台は {@link Butai} */
public abstract class Kao {
    /** 立ち姿 */
    protected abstract String idle(Yasha y);

    /** 戦っている間の構え */
    protected abstract String guard(Yasha y);

    /** いま {@link #guard} で立つか */
    protected boolean guards(Yasha y) {
        return y.scene() == Yasha.Scene.FIGHT;
    }

    /** 歩み */
    protected abstract String walk(Yasha y);

    /** 歩みの一周で進む距離（ブロック） */
    protected abstract float stride();

    /** 表情。null なら、まばたきなどは任せる */
    @Nullable
    protected Mood mood(Yasha y) {
        return null;
    }

    /** 体に重ねる物（鞘など） */
    protected void wear(Yasha y, NkWearables.Collector out) {}

    protected void animate(Yasha y, NkModelInstance m, float partial) {}

    /** 体を描くか。水に映った姿だけを見せる時など */
    protected boolean mieru(Yasha y) {
        return true;
    }

    /** 体を描いた後に重ねる物。root=模型の px → pose */
    protected void kasaneru(Yasha y, NkModelInstance m, PoseStack pose, Matrix4f root, MultiBufferSource buffers, int light) {}

    /** この夜叉の舞台を立てる */
    protected abstract Butai stage(Yasha y);
}
