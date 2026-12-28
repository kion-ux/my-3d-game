package dev.kiso.ninkai.client;

import java.util.function.BiConsumer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;

/**
 * クライアント初期化の一覧。各分野は自分の行のクラスだけを編集する（このファイルは統合担当だけが触る）。
 */
enum ClientBootstrap {
    CORE((bus, c) -> dev.kiso.ninkai.client.core.CoreClient.init(bus, c)),
    OTO((bus, c) -> bus.addListener(net.neoforged.neoforge.event.AddPackFindersEvent.class, e -> dev.kiso.ninkai.client.sound.OtoPack.add(e, c))),
    COMBAT((bus, c) -> dev.kiso.ninkai.client.combat.CombatClient.init(bus, c)),
    INPUT((bus, c) -> dev.kiso.ninkai.client.input.InputClient.init(bus, c)),
    CAMERA((bus, c) -> dev.kiso.ninkai.client.camera.CameraClient.init(bus, c)),
    MODEL((bus, c) -> dev.kiso.ninkai.client.model.ModelClient.init(bus, c)),
    ANIM((bus, c) -> dev.kiso.ninkai.client.anim.AnimClient.init(bus, c)),
    FX((bus, c) -> dev.kiso.ninkai.client.fx.FxClient.init(bus, c)),
    BLOCK((bus, c) -> dev.kiso.ninkai.client.block.BlockClient.init(bus, c)),
    ITEM((bus, c) -> dev.kiso.ninkai.client.item.ItemClient.init(bus, c)),
    ENTITY((bus, c) -> dev.kiso.ninkai.client.entity.EntityClient.init(bus, c)),
    HUD((bus, c) -> dev.kiso.ninkai.client.hud.HudClient.init(bus, c)),
    GUI((bus, c) -> dev.kiso.ninkai.client.gui.GuiClient.init(bus, c)),
    JUTSU((bus, c) -> dev.kiso.ninkai.client.jutsu.JutsuFxClient.init(bus, c)),
    KESHIN((bus, c) -> dev.kiso.ninkai.client.keshin.KeshinClient.init(bus, c)),
    WORLD((bus, c) -> dev.kiso.ninkai.client.world.WorldClient.init(bus, c)),
    MISE((bus, c) -> dev.kiso.ninkai.client.mise.MiseClient.init(bus, c)),
    YASHA((bus, c) -> dev.kiso.ninkai.client.yasha.YashaClient.init(bus, c));

    final BiConsumer<IEventBus, ModContainer> init;

    ClientBootstrap(BiConsumer<IEventBus, ModContainer> init) {
        this.init = init;
    }
}
