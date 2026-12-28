package dev.kiso.ninkai.client.yasha.daishou;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.camera.CutMode;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.hud.Daiji;
import dev.kiso.ninkai.client.input.MoveClientConfig;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.School;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;

/** 大鐘坊の奥義の名乗りとカット割り。目元、題字、それから本人の画面でカットが流れる */
final class DaiOugi {
    static final Sakuga.Iro IRO = new Sakuga.Iro(0xB8782A, 0xFFE8B8, 0x1C1008);

    @FunctionalInterface
    interface Cuts {
        void direct(DaiButai b, CutList l, int ticks);
    }

    private static final Map<String, Cuts> ALL = new HashMap<>();

    private DaiOugi() {}

    static void register(String key, Cuts c) {
        ALL.put(key, c);
    }

    static void show(DaiButai b, String key, JutsuRank rank, int ticks) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || !b.mine() || MoveClientConfig.CUTS.get() == CutMode.OFF) return;
        boolean s = rank == JutsuRank.S;
        FxContext c = b.fx(b.who.position(), DaiButai.UE);
        if (!key.endsWith(".ato")) {
            if (MoveClientConfig.CUTIN.get()) Sakuga.cutin(b.who, s ? Sakuga.Men.KAIGAN : Sakuga.Men.OBI, School.DOTON);
            String name = "yasha.ninkai.daishoubou.waza." + key;
            c.after(s ? 9 : 5, () -> Daiji.show(I18n.get(name), I18n.get(name + ".yomi"), IRO, rank));
        }
        Cuts cuts = ALL.get(key);
        if (cuts == null || !MoveClientConfig.CUTS.get().allows(rank)) return;
        CutList l = CutList.of(p, rank);
        cuts.direct(b, l, ticks);
        l.play();
    }
}
