package dev.kiso.ninkai.client.fx;

import dev.kiso.ninkai.client.model.NkClock;
import dev.kiso.ninkai.client.model.NkModelInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * nk_models の模型を、炎・水・雷・影・氷・砂の素材で描く。炎の龍頭、水の鯱、雷の獣、砂の手など「術でできた生き物や物」に使う。
 * 骨・クリップ・揺れ骨は、ふだんの模型と同じに動く。模型の絵は灰色で描いておく（明るい所ほど熱く、ほぼ白は芯として光る）。
 *
 * <pre>{@code
 * FxModel ryuu = new FxModel("jutsu/enryu");                       // 1体につき1つ。レシピの先頭で作り、使い回す
 * FxStyle fire = ryuu.skin(RAMP).flow("flame", 0.6F).uvB(1.2F, 0.8F).scrollB(0, -0.06F).bloom(0.7F);
 * ryuu.play("bite");
 * nodes.add(c.draw(-1, (d, t, age) -> ryuu.draw(d.at(pos).face(dir), 1.4F, fire.erode(gone))));
 * }</pre>
 */
public final class FxModel {
    /** 骨の角度を直接いじる・部品を隠す・locator を読む時はこれを使う */
    public final NkModelInstance body;
    private final FxCapture shape = new FxCapture();
    private final Matrix4f local = new Matrix4f(), world = new Matrix4f();
    private float wind = 0.35F;

    public FxModel(String path) {
        body = new NkModelInstance(path);
    }

    /** 揺れ骨の風の受け方（既定 0.35） */
    public FxModel wind(float v) {
        wind = v;
        return this;
    }

    public FxModel play(String clip) {
        body.animator.play(clip);
        return this;
    }

    public FxModel play(String clip, float speed) {
        body.animator.play(clip, speed);
        return this;
    }

    /** 模型の絵の濃淡を色階段で染める素材。流れ・欠け・光り方はこのあと重ねて指定する */
    public FxStyle skin(FxRamp ramp) {
        ResourceLocation t = body.texture != null ? body.texture : body.model() == null ? body.id() : body.model().texture;
        return FxStyle.ghost(t).ramp(ramp).glow(0.5F).solid(true);
    }

    /** 模型本来の絵のまま描く素材（岩・木・陶器・鉄など、固有の色を持つ物） */
    public FxStyle plain() {
        return FxStyle.texture(body.texture != null ? body.texture : body.model() == null ? body.id() : body.model().texture).solid(true);
    }

    /** d の局所座標（+Z が正面、原点は模型の原点）に描く。@param size 模型の 16px を何ブロックにするか。layers は奥から順に重ねる */
    public FxModel draw(FxDraw d, float size, FxStyle... layers) {
        local.rotationY(Mth.PI).scale(size / 16F);
        d.matrix().mul(local, world).setTranslation(0F, 0F, 0F);
        body.update(NkClock.now(), d.toWorld(0F, 0F, 0F), world, wind);
        shape.shape(body, local);
        for (FxStyle s : layers) d.captured(s, shape);
        return this;
    }

    /** 骨または locator の今の場所（ワールド座標）。まだ描いていなければ null。口から火を吐かせる、目に灯りを置くなどに使う */
    public Vec3 at(String boneOrLocator) {
        return body.worldPos(boneOrLocator);
    }
}
