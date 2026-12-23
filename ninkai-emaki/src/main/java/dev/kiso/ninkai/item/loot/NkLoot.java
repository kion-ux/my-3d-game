package dev.kiso.ninkai.item.loot;

import dev.kiso.ninkai.Ninkai;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 戦利品表で使える忍界の関数 */
public final class NkLoot {
    public static final DeferredRegister<LootItemFunctionType<?>> FUNCTIONS = DeferredRegister.create(Registries.LOOT_FUNCTION_TYPE, Ninkai.MOD_ID);
    public static final DeferredHolder<LootItemFunctionType<?>, LootItemFunctionType<RandomJutsuFunction>> RANDOM_JUTSU =
        FUNCTIONS.register("random_jutsu", () -> new LootItemFunctionType<>(RandomJutsuFunction.CODEC));

    private NkLoot() {}
}
