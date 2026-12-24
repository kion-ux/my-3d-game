package dev.kiso.ninkai.client.jutsu;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;

/** 各系統の演出レシピを登録する入口。中身は系統ごとの {@code client.jutsu.<系統>} に置く。 */
public final class JutsuFxClient {
    private JutsuFxClient() {}

    public static void init(IEventBus modBus, ModContainer container) {
        dev.kiso.ninkai.client.jutsu.katon.KatonFx.init();
        dev.kiso.ninkai.client.jutsu.futon.FutonFx.init();
        dev.kiso.ninkai.client.jutsu.raiton.RaitonFx.init();
        dev.kiso.ninkai.client.jutsu.doton.DotonFx.init();
        dev.kiso.ninkai.client.jutsu.suiton.SuitonFx.init();
        dev.kiso.ninkai.client.jutsu.kuchiyose.KuchiyoseFx.init();
        dev.kiso.ninkai.client.jutsu.mokuton.MokutonFx.init();
        dev.kiso.ninkai.client.jutsu.taijutsu.TaijutsuFx.init();
        dev.kiso.ninkai.client.jutsu.eiton.EitonFx.init();
        dev.kiso.ninkai.client.jutsu.hyoton.HyotonFx.init();
        dev.kiso.ninkai.client.jutsu.saton.SatonFx.init();
        dev.kiso.ninkai.client.jutsu.fuuin.FuuinFx.init();
        dev.kiso.ninkai.client.jutsu.yoton.YotonFx.init();
        dev.kiso.ninkai.client.jutsu.ninpo.NinpoFx.init();
        dev.kiso.ninkai.client.jutsu.doujutsu.DoujutsuFx.init();
        dev.kiso.ninkai.client.jutsu.hiden.HidenPackFx.register();
    }
}
