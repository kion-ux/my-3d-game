package dev.kiso.ninkai;

import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.core.NkAttachments;
import dev.kiso.ninkai.jutsu.NkJutsu;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

/** 忍界絵巻 -NINKAI EMAKI- 共通側の入口。各分野の初期化クラスを呼ぶだけに保つ。 */
@Mod(Ninkai.MOD_ID)
public final class Ninkai {
    public static final String MOD_ID = "ninkai";
    public static final Logger LOG = LogUtils.getLogger();

    public Ninkai(IEventBus modBus, ModContainer container) {
        NkAttachments.TYPES.register(modBus);
        dev.kiso.ninkai.fx.FxInit.init(modBus, container);
        dev.kiso.ninkai.core.CoreInit.init(modBus, container);
        dev.kiso.ninkai.combat.CombatInit.init(modBus, container);
        dev.kiso.ninkai.mobility.MobilityInit.init(modBus, container);
        dev.kiso.ninkai.sound.SoundInit.init(modBus, container);
        dev.kiso.ninkai.block.BlockInit.init(modBus, container);
        dev.kiso.ninkai.keshin.KeshinInit.init(modBus, container);
        dev.kiso.ninkai.item.ItemInit.init(modBus, container);
        dev.kiso.ninkai.net.AffinityNet.init(modBus);
        dev.kiso.ninkai.entity.EntityInit.init(modBus, container);
        dev.kiso.ninkai.entity.yasha.YashaInit.init(modBus, container);
        dev.kiso.ninkai.world.WorldInit.init(modBus, container);
        dev.kiso.ninkai.mise.MiseInit.init(modBus, container);
        dev.kiso.ninkai.sato.SatoInit.init(modBus);
        NkJutsu.init(modBus);
    }
}
