package dev.kiso.ninkai.world.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import dev.kiso.ninkai.util.NkId;

/**
 * 建物1棟の情報。設計図の書き出し(tools/build)が .nbt と一緒に作る: data/&lt;名前空間&gt;/ninkai/building/&lt;場所&gt;.json
 *
 * <p>雛形の正面は南(+z)。{@code ground} は床の段(y=0)が雛形の何段目か。{@code lot} は敷地(軒の出を除いた、地面を均す範囲)。
 */
public record Building(ResourceLocation template, Vec3i size, int ground, Rect lot, int door, Foundation foundation, List<String> roles,
                       List<BlockPos> ropes, Map<String, List<Basho.Point>> points, boolean soft, int variants) {
    public static final ResourceKey<Registry<Building>> REGISTRY = ResourceKey.createRegistryKey(NkId.of("building"));

    /** 足元の納め方 */
    public enum Foundation implements StringRepresentable {
        /** 地面を敷地の高さに均し、段差は石垣で受ける */
        PAD("pad"),
        /** 地形を残し、雛形の最下段の柱を地面まで伸ばす(懸造・高床・水上) */
        STILT("stilt"),
        /** 地形を変えず、そのまま置く(小物・木) */
        NONE("none");

        public static final Codec<Foundation> CODEC = StringRepresentable.fromEnum(Foundation::values);
        private final String id;

        Foundation(String id) { this.id = id; }

        @Override
        public String getSerializedName() { return id; }
    }

    public static final Codec<Building> CODEC = RecordCodecBuilder.create(i -> i.group(
        ResourceLocation.CODEC.fieldOf("template").forGetter(Building::template),
        Vec3i.CODEC.fieldOf("size").forGetter(Building::size),
        Codec.INT.fieldOf("ground").forGetter(Building::ground),
        Rect.CODEC.fieldOf("lot").forGetter(Building::lot),
        Codec.INT.fieldOf("door").forGetter(Building::door),
        Foundation.CODEC.optionalFieldOf("foundation", Foundation.PAD).forGetter(Building::foundation),
        Codec.STRING.listOf().optionalFieldOf("roles", List.of()).forGetter(Building::roles),
        BlockPos.CODEC.listOf().optionalFieldOf("ropes", List.of()).forGetter(Building::ropes),
        Basho.POINTS.optionalFieldOf("points", Map.of()).forGetter(Building::points),
        Codec.BOOL.optionalFieldOf("soft", false).forGetter(Building::soft),
        Codec.INT.optionalFieldOf("variants", 1).forGetter(Building::variants)
    ).apply(i, Building::new));

    /** 敷地の外へ張り出す軒の幅(東西の大きい方) */
    public int sideOverhang() {
        return Math.max(lot.x0(), size.getX() - 1 - lot.x1());
    }
}
