package dev.kiso.ninkai.client.keshin;

import dev.kiso.ninkai.client.input.JutsuSelection;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.keshin.KeshinNet;
import dev.kiso.ninkai.keshin.KeshinState;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/** 化身の操作（InputController から） */
public final class KeshinControl {
    private KeshinControl() {}

    /** 面を着ける・舞納める */
    public static void key(LocalPlayer p) {
        Jutsu j = JutsuSelection.selected();
        PacketDistributor.sendToServer(new KeshinNet.Ask(KeshinConfig.OPENING.get().ticks, j == null ? -1 : j.school().ordinal()));
    }

    /** 左クリック。まとっている間は踊り手が舞う。引き受けたら true */
    public static boolean attack(LocalPlayer p) {
        if (!KeshinState.worn(p)) return false;
        if (KeshinState.out(p)) PacketDistributor.sendToServer(new KeshinNet.Ask(0, -1));
        return true;
    }
}
