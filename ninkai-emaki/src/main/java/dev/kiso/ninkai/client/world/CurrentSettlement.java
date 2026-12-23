package dev.kiso.ninkai.client.world;

import dev.kiso.ninkai.world.SettlementPayload;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import javax.annotation.Nullable;

/** クライアント側の「今いる集落」。HUD の題字やBGMはここを見る/ {@link #listen} する */
public final class CurrentSettlement {
    private static SettlementPayload now = SettlementPayload.NONE;
    private static final List<Consumer<SettlementPayload>> LISTENERS = new CopyOnWriteArrayList<>();

    private CurrentSettlement() {}

    @Nullable
    public static SettlementPayload get() { return now.present() ? now : null; }

    /** 出入りのたびに呼ばれる(出た時は present()=false) */
    public static void listen(Consumer<SettlementPayload> l) { LISTENERS.add(l); }

    public static void set(SettlementPayload p) {
        now = p;
        LISTENERS.forEach(l -> l.accept(p));
    }
}
