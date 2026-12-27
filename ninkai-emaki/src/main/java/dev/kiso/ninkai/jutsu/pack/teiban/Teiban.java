package dev.kiso.ninkai.jutsu.pack.teiban;

import dev.kiso.ninkai.Ninkai;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** 定番の型の術が分け合う登録（付け札・通信）。両サイドで一度だけ呼ばれる */
public final class Teiban {
    static final DeferredRegister<AttachmentType<?>> FUDA = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Ninkai.MOD_ID);
    private static boolean sunda;

    private Teiban() {}

    /** 五つの系統のどれから先に呼ばれてもよい */
    public static void init() {
        if (sunda) return;
        sunda = true;
        IEventBus bus = ModLoadingContext.get().getActiveContainer().getEventBus();
        Sugata.init(bus);
        Ashiba.init(bus);
        FUDA.register(bus);
    }
}
