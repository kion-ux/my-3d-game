package dev.kiso.ninkai.world.chikei;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.levelgen.DensityFunction;

/** 大地の骨組みから、ひとつの量だけを取り出す密度関数 {@code ninkai:chikei}。ワールドの種が決まった時に {@link Land} が入る。 */
public record LandPart(Part part, NoiseHolder shift, NoiseHolder cont, NoiseHolder ero, NoiseHolder river, @Nullable Land land) implements DensityFunction.SimpleFunction {
    public static final MapCodec<LandPart> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
        Part.CODEC.fieldOf("part").forGetter(LandPart::part),
        NoiseHolder.CODEC.fieldOf("shift").forGetter(LandPart::shift),
        NoiseHolder.CODEC.fieldOf("continentalness").forGetter(LandPart::cont),
        NoiseHolder.CODEC.fieldOf("erosion").forGetter(LandPart::ero),
        NoiseHolder.CODEC.fieldOf("ridge").forGetter(LandPart::river)
    ).apply(i, (p, a, b, c, d) -> new LandPart(p, a, b, c, d, null)));
    static final KeyDispatchDataCodec<LandPart> KEY = KeyDispatchDataCodec.of(CODEC);

    public enum Part implements StringRepresentable {
        /** 岩の深さ（谷を彫る前。洞窟の付き方に使う） */
        ROCK(-4, 4),
        /** 地面からの深さ（谷底も数える。バイオームに使う） */
        DEPTH(-4, 4),
        /** なめらかさ */
        FACTOR(0, 10),
        /** 立体の揺らぎの強さ */
        ROUGH(0, 1),
        /** おおよその地表。地下水と土の付く範囲を決める */
        SKIN(-64, 64),
        CONTINENTS(-2, 2),
        EROSION(-2, 2),
        RIDGES(-2, 2),
        /** 山でのしめり気の足し前 */
        MOIST(0, 1),
        /** 山でのしめり気の上限（暗い森の大きなきのこを、崖に生やさない） */
        DAMP(0, 2),
        /** 山での暖かさの上限 */
        COOL(0, 2);

        static final Codec<Part> CODEC = StringRepresentable.fromEnum(Part::values);
        final double min, max;

        Part(double min, double max) {
            this.min = min;
            this.max = max;
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    @Override
    public double compute(FunctionContext c) {
        return land == null ? 0 : land.part(part, c.blockX(), c.blockY(), c.blockZ());
    }

    @Override
    public DensityFunction mapAll(Visitor v) {
        if (land != null) return v.apply(this);
        NoiseHolder a = v.visitNoise(shift), b = v.visitNoise(cont), c = v.visitNoise(ero), d = v.visitNoise(river);
        return v.apply(new LandPart(part, a, b, c, d, Land.of(a, b, c, d)));
    }

    @Override
    public double minValue() {
        return part.min;
    }

    @Override
    public double maxValue() {
        return part.max;
    }

    @Override
    public KeyDispatchDataCodec<? extends DensityFunction> codec() {
        return KEY;
    }
}
