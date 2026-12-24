package dev.kiso.ninkai.jutsu;

import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.util.NkId;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.RegistryBuilder;

/** 忍術レジストリ {@code ninkai:jutsu}。各系統の術は {@code jutsu.pack.<School>Pack} で登録する。 */
public final class NkJutsu {
    public static final ResourceKey<Registry<Jutsu>> REGISTRY_KEY = ResourceKey.createRegistryKey(NkId.of("jutsu"));
    public static final DeferredRegister<Jutsu> JUTSU = DeferredRegister.create(REGISTRY_KEY, Ninkai.MOD_ID);
    public static final Registry<Jutsu> REGISTRY = JUTSU.makeRegistry(b -> b.sync(true));

    private NkJutsu() {}

    /** @param name 系統フォルダを除いた名前（例 "guren_ohdama"） */
    public static <T extends Jutsu> DeferredHolder<Jutsu, T> register(School school, String name, Supplier<T> factory) {
        return JUTSU.register(school.getSerializedName() + "/" + name, factory);
    }

    /** 系統の術を登録順で返す */
    public static List<Jutsu> bySchool(School school) {
        return REGISTRY.stream().filter(j -> j.school() == school).toList();
    }

    public static void init(IEventBus modBus) {
        dev.kiso.ninkai.jutsu.pack.KatonPack.init();
        dev.kiso.ninkai.jutsu.pack.FutonPack.init();
        dev.kiso.ninkai.jutsu.pack.RaitonPack.init();
        dev.kiso.ninkai.jutsu.pack.DotonPack.init();
        dev.kiso.ninkai.jutsu.pack.SuitonPack.init();
        dev.kiso.ninkai.jutsu.pack.KuchiyosePack.init();
        dev.kiso.ninkai.jutsu.pack.MokutonPack.init();
        dev.kiso.ninkai.jutsu.pack.TaijutsuPack.init();
        dev.kiso.ninkai.jutsu.pack.EitonPack.init();
        dev.kiso.ninkai.jutsu.pack.HyotonPack.init();
        dev.kiso.ninkai.jutsu.pack.SatonPack.init();
        dev.kiso.ninkai.jutsu.pack.FuuinPack.init();
        dev.kiso.ninkai.jutsu.pack.YotonPack.init();
        dev.kiso.ninkai.jutsu.pack.NinpoPack.init();
        dev.kiso.ninkai.jutsu.pack.DoujutsuPack.init();
        dev.kiso.ninkai.jutsu.pack.HidenPack.init();
        JUTSU.register(modBus);
    }
}
