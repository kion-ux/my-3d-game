package dev.kiso.ninkai.client.yasha;

import dev.kiso.ninkai.client.camera.CameraCinematic;
import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.camera.CutMode;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.hud.Daiji;
import dev.kiso.ninkai.client.input.MoveClientConfig;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.jutsu.JutsuRank;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;

/**
 * 夜叉のA級・S級の技の名乗り（{@code Shibai.ougi}）。目元のカットインと題字、続けてカット割り。
 * <p>カットは、その場で戦っている者それぞれの画面に、本人のカメラとして流れる。{@code X} で飛ばせ、設定「奥義のカット割り」に従う。
 * 一人称ではカットの代わりに視線（{@code gaze}）だけが動く。カットの間は足が止まり、傷も受けない（サーバーの {@code Kurai.shield}）。
 *
 * <pre>
 * YashaOugi.register("shinotsuki.ginchiku", (b, l, ticks) -> {
 *     l.cut(26).from(() -> b.at(1, 1.6, 2)).look(() -> b.at(0, 1.6, 0));   // 目元が開く間の下敷き
 *     l.cut(24).from(l.me(0, 0.5, -3)).look(() -> sora).wipe(Sakuga.Wipe.SUMI, 7);
 *     l.gaze(2, 10, () -> b.at(0, 1.6, 0), 0.8F).gaze(ticks - 8, 8, null, 0);
 * });
 * </pre>
 * 鍵は「夜叉の id . 技の鍵」。余韻は同じ鍵に {@code .ato} を付ける（目元と題字は出ない）。登録が無ければ目元と題字だけが出る。
 */
public final class YashaOugi {
    @FunctionalInterface
    public interface Cuts {
        /** @param ticks 誰も傷つかない間の長さ。カットの合計はこれを超えないこと */
        void direct(Butai b, CutList l, int ticks);
    }

    private static final Map<String, Cuts> ALL = new HashMap<>();
    private static long until;

    private YashaOugi() {}

    public static void register(String key, Cuts cuts) {
        ALL.put(key, cuts);
    }

    /** カットに足を止められているか */
    static boolean holding() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && mc.level.getGameTime() < until && CameraCinematic.cutting();
    }

    static void clear() {
        until = 0;
    }

    static void show(Yasha y, String key, JutsuRank rank, int ticks) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        Butai b = YashaClient.stage(y);
        if (b == null || p == null || y.role() == null || !b.mine() || MoveClientConfig.CUTS.get() == CutMode.OFF) return;
        String id = y.role().id;
        boolean ato = key.endsWith(".ato"), s = rank == JutsuRank.S;
        if (!ato) {
            if (MoveClientConfig.CUTIN.get()) Sakuga.cutin(y, s ? Sakuga.Men.KAIGAN : Sakuga.Men.OBI, b.iro());
            String name = "yasha.ninkai." + id + ".waza." + key;
            Runnable title = () -> Daiji.show(I18n.get(name), I18n.exists(name + ".yomi") ? I18n.get(name + ".yomi") : "", b.iro(), rank, s ? 1 : 0.62F);
            b.fx(y.position(), Butai.UP).after(s ? 9 : 5, title);
        }
        if (!MoveClientConfig.CUTS.get().allows(rank)) return;
        Cuts c = ALL.get(id + "." + key);
        if (c == null) return;
        CutList l = CutList.of(p, rank);
        c.direct(b, l, ticks);
        until = mc.level.getGameTime() + ticks;
        l.play();
    }
}
