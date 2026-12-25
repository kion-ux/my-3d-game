package dev.kiso.ninkai.client.jutsu.hiden;

import dev.kiso.ninkai.client.jutsu.hiden.hiryuu.HiryuusouFx;
import dev.kiso.ninkai.client.jutsu.hiden.sumi.OofudeFx;
import dev.kiso.ninkai.client.jutsu.hiden.sumi.EnsouBokuryuuFx;
import dev.kiso.ninkai.client.jutsu.hiden.sumi.SumiNoAmeFx;
import dev.kiso.ninkai.client.jutsu.hiden.sumi.SumiToraFx;
import dev.kiso.ninkai.item.NkTabs;
import dev.kiso.ninkai.jutsu.hiden.Hiden;
import dev.kiso.ninkai.mixin.input.CreativeTabsAccess;
import dev.kiso.ninkai.ninja.NinjaData;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 秘伝の見た目の登録と、秘伝を知った時にだけ現れる物の切り替え */
public final class HidenPackFx {
    private static boolean known;

    private HidenPackFx() {}

    public static void register() {
        NkTabs.secrets = () -> known;
        OofudeFx.register();
        SumiToraFx.register();
        HiryuusouFx.register();
        EnsouBokuryuuFx.register();
        SumiNoAmeFx.register();
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> {
            Player p = Minecraft.getInstance().player;
            if (p == null || p.tickCount % 10 != 0) return;
            boolean now = Hiden.knows(NinjaData.of(p));
            if (now == known) return;
            known = now;
            CreativeTabsAccess.ninkai$forget(null); // 次に開いた時、秘伝の巻物を並べる（または引っ込める）
        });
    }
}
