package dev.kiso.ninkai.world.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * 地下の拠点(巣・巻物庫)。地上の入口 → 階段の坑 → 部屋を通路でつなぐ。
 * 部屋の雛形は南(正面)の中央に入口があり、残りの3面の中央も通路でつながれる(開口は通路側が掘る)。
 *
 * @param entrance 地上に置く入口の建物。床の中央(敷地の中心)から階段が降りる
 * @param rooms    途中の部屋(重み付きではなく、順に使い切ってから繰り返す)
 * @param finale   一番奥の部屋
 */
public record Underground(Settlement.Info info, List<ResourceLocation> entrance, List<ResourceLocation> rooms, List<ResourceLocation> finale,
                          IRange count, IRange depth, int cell, Tunnel tunnel, Map<String, States> materials) {
    public static final net.minecraft.resources.ResourceKey<net.minecraft.core.Registry<Underground>> REGISTRY =
        net.minecraft.resources.ResourceKey.createRegistryKey(dev.kiso.ninkai.util.NkId.of("underground"));

    /** rough=true なら洞穴のように荒く掘る。light は灯りの間隔(0でなし) */
    public record Tunnel(int width, int height, boolean rough, int light) {
        static final Codec<Tunnel> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("width", 3).forGetter(Tunnel::width),
            Codec.INT.optionalFieldOf("height", 4).forGetter(Tunnel::height),
            Codec.BOOL.optionalFieldOf("rough", false).forGetter(Tunnel::rough),
            Codec.INT.optionalFieldOf("light", 7).forGetter(Tunnel::light)).apply(i, Tunnel::new));
    }

    public static final Codec<Underground> CODEC = RecordCodecBuilder.create(i -> i.group(
        Settlement.Info.CODEC.fieldOf("info").forGetter(Underground::info),
        ResourceLocation.CODEC.listOf().optionalFieldOf("entrance", List.of()).forGetter(Underground::entrance),
        ResourceLocation.CODEC.listOf().fieldOf("rooms").forGetter(Underground::rooms),
        ResourceLocation.CODEC.listOf().fieldOf("finale").forGetter(Underground::finale),
        IRange.CODEC.fieldOf("count").forGetter(Underground::count),
        IRange.CODEC.fieldOf("depth").forGetter(Underground::depth),
        Codec.INT.optionalFieldOf("cell", 24).forGetter(Underground::cell),
        Tunnel.CODEC.optionalFieldOf("tunnel", new Tunnel(3, 4, false, 7)).forGetter(Underground::tunnel),
        Codec.unboundedMap(Codec.STRING, States.CODEC).optionalFieldOf("materials", Map.of()).forGetter(Underground::materials)
    ).apply(i, Underground::new));
}
