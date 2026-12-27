package dev.kiso.ninkai.client.jutsu;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;

/** 各系統の演出レシピを登録する入口。中身は系統ごとの {@code client.jutsu.<系統>} に置く。 */
public final class JutsuFxClient {
    private JutsuFxClient() {}

    public static void init(IEventBus modBus, ModContainer container) {
        dev.kiso.ninkai.client.jutsu.katon.KatonFx.init();
        System.out.println("[ramp-probe] KatonFx full=" + (dev.kiso.ninkai.client.fx.FxRamp.stops(0F, 1, 1F, 0x030201) == dev.kiso.ninkai.client.fx.FxRamp.SMOKE)); // TEMP
        dev.kiso.ninkai.client.jutsu.futon.FutonFx.init();
        System.out.println("[ramp-probe] FutonFx full=" + (dev.kiso.ninkai.client.fx.FxRamp.stops(0F, 2, 1F, 0x030202) == dev.kiso.ninkai.client.fx.FxRamp.SMOKE)); // TEMP
        dev.kiso.ninkai.client.jutsu.raiton.RaitonFx.init();
        System.out.println("[ramp-probe] RaitonFx full=" + (dev.kiso.ninkai.client.fx.FxRamp.stops(0F, 3, 1F, 0x030203) == dev.kiso.ninkai.client.fx.FxRamp.SMOKE)); // TEMP
        dev.kiso.ninkai.client.jutsu.doton.DotonFx.init();
        System.out.println("[ramp-probe] DotonFx full=" + (dev.kiso.ninkai.client.fx.FxRamp.stops(0F, 4, 1F, 0x030204) == dev.kiso.ninkai.client.fx.FxRamp.SMOKE)); // TEMP
        dev.kiso.ninkai.client.jutsu.suiton.SuitonFx.init();
        System.out.println("[ramp-probe] SuitonFx full=" + (dev.kiso.ninkai.client.fx.FxRamp.stops(0F, 5, 1F, 0x030205) == dev.kiso.ninkai.client.fx.FxRamp.SMOKE)); // TEMP
        dev.kiso.ninkai.client.jutsu.kuchiyose.KuchiyoseFx.init();
        System.out.println("[ramp-probe] KuchiyoseFx full=" + (dev.kiso.ninkai.client.fx.FxRamp.stops(0F, 6, 1F, 0x030206) == dev.kiso.ninkai.client.fx.FxRamp.SMOKE)); // TEMP
        dev.kiso.ninkai.client.jutsu.mokuton.MokutonFx.init();
        System.out.println("[ramp-probe] MokutonFx full=" + (dev.kiso.ninkai.client.fx.FxRamp.stops(0F, 7, 1F, 0x030207) == dev.kiso.ninkai.client.fx.FxRamp.SMOKE)); // TEMP
        dev.kiso.ninkai.client.jutsu.taijutsu.TaijutsuFx.init();
        System.out.println("[ramp-probe] TaijutsuFx full=" + (dev.kiso.ninkai.client.fx.FxRamp.stops(0F, 8, 1F, 0x030208) == dev.kiso.ninkai.client.fx.FxRamp.SMOKE)); // TEMP
        dev.kiso.ninkai.client.jutsu.eiton.EitonFx.init();
        System.out.println("[ramp-probe] EitonFx full=" + (dev.kiso.ninkai.client.fx.FxRamp.stops(0F, 9, 1F, 0x030209) == dev.kiso.ninkai.client.fx.FxRamp.SMOKE)); // TEMP
        dev.kiso.ninkai.client.jutsu.hyoton.HyotonFx.init();
        System.out.println("[ramp-probe] HyotonFx full=" + (dev.kiso.ninkai.client.fx.FxRamp.stops(0F, 10, 1F, 0x03020A) == dev.kiso.ninkai.client.fx.FxRamp.SMOKE)); // TEMP
        dev.kiso.ninkai.client.jutsu.saton.SatonFx.init();
        System.out.println("[ramp-probe] SatonFx full=" + (dev.kiso.ninkai.client.fx.FxRamp.stops(0F, 11, 1F, 0x03020B) == dev.kiso.ninkai.client.fx.FxRamp.SMOKE)); // TEMP
        dev.kiso.ninkai.client.jutsu.fuuin.FuuinFx.init();
        System.out.println("[ramp-probe] FuuinFx full=" + (dev.kiso.ninkai.client.fx.FxRamp.stops(0F, 12, 1F, 0x03020C) == dev.kiso.ninkai.client.fx.FxRamp.SMOKE)); // TEMP
        dev.kiso.ninkai.client.jutsu.yoton.YotonFx.init();
        System.out.println("[ramp-probe] YotonFx full=" + (dev.kiso.ninkai.client.fx.FxRamp.stops(0F, 13, 1F, 0x03020D) == dev.kiso.ninkai.client.fx.FxRamp.SMOKE)); // TEMP
        dev.kiso.ninkai.client.jutsu.ninpo.NinpoFx.init();
        System.out.println("[ramp-probe] NinpoFx full=" + (dev.kiso.ninkai.client.fx.FxRamp.stops(0F, 14, 1F, 0x03020E) == dev.kiso.ninkai.client.fx.FxRamp.SMOKE)); // TEMP
        dev.kiso.ninkai.client.jutsu.doujutsu.DoujutsuFx.init();
        System.out.println("[ramp-probe] DoujutsuFx full=" + (dev.kiso.ninkai.client.fx.FxRamp.stops(0F, 15, 1F, 0x03020F) == dev.kiso.ninkai.client.fx.FxRamp.SMOKE)); // TEMP
        dev.kiso.ninkai.client.jutsu.hiden.HidenPackFx.register();
        System.out.println("[ramp-probe] HidenPackFx full=" + (dev.kiso.ninkai.client.fx.FxRamp.stops(0F, 16, 1F, 0x030210) == dev.kiso.ninkai.client.fx.FxRamp.SMOKE)); // TEMP
    }
}
