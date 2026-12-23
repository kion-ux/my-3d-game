package dev.kiso.ninkai.item.loot;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.kiso.ninkai.item.scroll.JutsuScrolls;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.ninja.NinjaData;
import java.util.List;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

/**
 * 宝箱や落とし物の巻物に術を書き込む {@code ninkai:random_jutsu}。
 * <pre>{"function": "ninkai:random_jutsu", "schools": ["katon"], "min": "e", "max": "b", "by_level": true, "torn": 0.4}</pre>
 * {@code torn} はその割合で、同じ等級の破れた巻物に替わる確率。
 */
public final class RandomJutsuFunction extends LootItemConditionalFunction {
    private static final Codec<JutsuRank> RANK = StringRepresentable.fromEnum(JutsuRank::values);
    public static final MapCodec<RandomJutsuFunction> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(i.group(
        School.CODEC.listOf().optionalFieldOf("schools", List.of()).forGetter(f -> f.schools),
        RANK.optionalFieldOf("min", JutsuRank.E).forGetter(f -> f.min),
        RANK.optionalFieldOf("max", JutsuRank.S).forGetter(f -> f.max),
        Codec.BOOL.optionalFieldOf("by_level", true).forGetter(f -> f.byLevel),
        Codec.floatRange(0F, 1F).optionalFieldOf("torn", 0F).forGetter(f -> f.torn))).apply(i, RandomJutsuFunction::new));

    private final List<School> schools;
    private final JutsuRank min, max;
    private final boolean byLevel;
    private final float torn;

    private RandomJutsuFunction(List<LootItemCondition> conditions, List<School> schools, JutsuRank min, JutsuRank max, boolean byLevel, float torn) {
        super(conditions);
        this.schools = schools;
        this.min = min;
        this.max = max;
        this.byLevel = byLevel;
        this.torn = torn;
    }

    @Override
    public LootItemFunctionType<RandomJutsuFunction> getType() {
        return NkLoot.RANDOM_JUTSU.get();
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext ctx) {
        int level = byLevel ? level(ctx) : 0;
        ItemStack scroll = JutsuScrolls.random(ctx.getRandom(), schools, min, max, level);
        var jutsu = JutsuScrolls.jutsu(scroll);
        if (jutsu != null && torn > 0F && ctx.getRandom().nextFloat() < torn) return JutsuScrolls.torn(jutsu.rank(), 1);
        scroll.setCount(1);
        return scroll;
    }

    /** 開けた人・倒した人の忍レベル */
    private static int level(LootContext ctx) {
        Entity e = ctx.getParamOrNull(LootContextParams.LAST_DAMAGE_PLAYER);
        if (e == null) e = ctx.getParamOrNull(LootContextParams.THIS_ENTITY);
        return e instanceof Player p ? NinjaData.of(p).level : 0;
    }
}
