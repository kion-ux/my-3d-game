package dev.kiso.ninkai.item;

import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.item.tool.WireAnchor;
import java.util.List;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ByIdMap;
import net.minecraft.util.StringRepresentable;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** アイテムに書き込むデータ部品 */
public final class NkComponents {
    public static final DeferredRegister.DataComponents TYPES = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Ninkai.MOD_ID);

    /** 巻物に記された術。術の登録が後で消えても巻物は壊れない（ID のまま持つ） */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ResourceLocation>> JUTSU =
        TYPES.registerComponentType("jutsu", b -> b.persistent(ResourceLocation.CODEC).networkSynchronized(ResourceLocation.STREAM_CODEC));
    /** 破れた巻物の等級 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<JutsuRank>> RANK =
        TYPES.registerComponentType("rank", b -> b.persistent(StringRepresentable.fromEnum(JutsuRank::values))
            .networkSynchronized(ByteBufCodecs.idMapper(ByIdMap.continuous(JutsuRank::ordinal, JutsuRank.values(), ByIdMap.OutOfBoundsStrategy.ZERO), JutsuRank::ordinal)));
    /** 感応紙に浮かんだ系統の候補（2つ） */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<List<School>>> CANDIDATES =
        TYPES.registerComponentType("candidates", b -> b.persistent(School.CODEC.listOf(1, 4)).networkSynchronized(School.STREAM_CODEC.apply(ByteBufCodecs.list(4))));
    /** 鋼糸の片端を結んだ場所 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<WireAnchor>> WIRE =
        TYPES.registerComponentType("wire", b -> b.persistent(WireAnchor.CODEC).networkSynchronized(WireAnchor.STREAM_CODEC));

    /** 大筆が含んでいる墨 0〜100 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> INK =
        TYPES.registerComponentType("ink", b -> b.persistent(com.mojang.serialization.Codec.intRange(0, 100)).networkSynchronized(ByteBufCodecs.VAR_INT));

    /** 創造の秘具（勾玉・指貫）が灯っているか */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> LIT =
        TYPES.registerComponentType("lit", b -> b.persistent(com.mojang.serialization.Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));

    /** 敵寄せの笛で呼ぶ相手と人数 0〜5 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> CALL =
        TYPES.registerComponentType("call", b -> b.persistent(com.mojang.serialization.Codec.intRange(0, 15)).networkSynchronized(ByteBufCodecs.VAR_INT));

    /** 外套の染め */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<dev.kiso.ninkai.item.gaitou.GaitouColor>> GAITOU_COLOR =
        TYPES.registerComponentType("gaitou_color", b -> b.persistent(StringRepresentable.fromEnum(dev.kiso.ninkai.item.gaitou.GaitouColor::values))
            .networkSynchronized(ByteBufCodecs.VAR_INT.map(dev.kiso.ninkai.item.gaitou.GaitouColor::at, dev.kiso.ninkai.item.gaitou.GaitouColor::ordinal)));

    private NkComponents() {}
}
