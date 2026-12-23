package dev.kiso.ninkai.jutsu;

import dev.kiso.ninkai.core.NkAttachments;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.world.entity.Entity;

/**
 * 「いま何の印を結び、どの段階か」。サーバーが正本を持ち、周囲のクライアントへ配信する。
 * アニメ・HUD・FX はこのオブジェクトを読むだけでよい（両サイドで {@link #of} が使える）。
 */
public final class CastState {
    public enum Phase {
        /** 何もしていない */
        NONE,
        /** 印を結んでいる最中 */
        SIGNS,
        /** 溜め中 */
        CHARGE,
        /** 持続中 */
        CHANNEL,
        /** 発動直後の余韻（全身アニメ再生中） */
        RELEASE
    }

    public Phase phase = Phase.NONE;
    /** 詠唱中の術。手動結印の途中でまだ確定していなければ null */
    @Nullable public Jutsu jutsu;
    /** 結ぶ印の列。手動結印では入力されるたびに伸びる */
    public List<HandSign> signs = List.of();
    /** 1つの印にかけるtick（自動結印） */
    public float ticksPerSign = 5F;
    /** 手動結印中か（この場合 signs の最後の要素が「いまの印」） */
    public boolean manual;
    /** この段階に入ってからの経過tick。両サイドで毎tick加算される */
    public int ticks;
    /** 詠唱ごとに増える番号。再生中アニメの取り違え防止に使う */
    public int serial;

    public static CastState of(Entity entity) {
        return entity.getData(NkAttachments.CAST);
    }

    public boolean active() {
        return phase != Phase.NONE;
    }

    /** 自動結印でいま結んでいる印の番号（0始まり）。手動なら最後の印。無ければ -1 */
    public int signIndex() {
        if (phase != Phase.SIGNS || signs.isEmpty()) return -1;
        return manual ? signs.size() - 1 : Math.min(signs.size() - 1, (int) (ticks / ticksPerSign));
    }

    /** 溜め率 0..1 */
    public float charge() {
        return phase == Phase.CHARGE && jutsu != null ? Math.min(1F, ticks / (float) Math.max(1, jutsu.maxChargeTicks())) : 0F;
    }

    public void clear() {
        phase = Phase.NONE;
        jutsu = null;
        signs = List.of();
        manual = false;
        ticks = 0;
    }
}
