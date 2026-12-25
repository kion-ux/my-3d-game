package dev.kiso.ninkai.client.cloth;

import dev.kiso.ninkai.util.NkId;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

/** いっしょに着る布の一組（外套なら左右2枚）。画像は1枚にまとめる */
public final class ClothOutfit {
    /** 毎こま、点の「なりたい形」を決める。翼のように開く布だけが使う */
    @FunctionalInterface
    public interface Shaper {
        void shape(LivingEntity e, ClothState s, float dt);
    }

    /** 毎こまの見た目。null を返すと、その要素は既定のまま */
    public interface Look {
        /** 布の画像 */
        ResourceLocation texture(LivingEntity e);

        /** 光る縁の画像。無ければ null */
        @Nullable
        default ResourceLocation glow(LivingEntity e) {
            return null;
        }

        /** 縁の光の強さ 0..1 */
        default float glowing(LivingEntity e, ClothState s) {
            return 1F;
        }

        /** 縁の光の画像の脈（v に沿って強弱が流れる）速さ。0=一定 */
        default float pulse() {
            return 0F;
        }
    }

    public final String name;
    final List<ClothSheet> sheets;
    final Look look;
    @Nullable final Shaper shaper;
    /** 縁の厚みを画素の形で描くための、元になる画像（形はどの染めも同じ） */
    final ResourceLocation shape;

    public ClothOutfit(String name, ResourceLocation shape, Look look, @Nullable Shaper shaper, ClothSheet... sheets) {
        this.name = name;
        this.shape = shape;
        this.look = look;
        this.shaper = shaper;
        this.sheets = List.of(sheets);
    }

    /** 1枚目と2枚目の内の縁を、上から何段目まで縫い合わせるか。その下は重なり過ぎないだけで、別々に揺れる。0=縫わない */
    int seam;

    public ClothOutfit seam(int rows) {
        seam = rows;
        return this;
    }

    /** 体からどれだけ浮かせるか(px)。ほかの布の上に重ねる物は大きくする */
    float over = 1.1F;

    public ClothOutfit over(float px) {
        over = px;
        return this;
    }

    /** 画像1枚だけの、決まった見た目の布。{@code texture} は {@code nk/wear/tasuki} のように書く */
    public static ClothOutfit plain(String name, String texture, ClothSheet... sheets) {
        ResourceLocation t = NkId.of("textures/" + texture + ".png");
        return new ClothOutfit(name, t, e -> t, null, sheets);
    }
}
