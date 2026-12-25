package dev.kiso.ninkai.combat;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 実体やワールドを鍵にした覚え書きを、サーバーが止まった時にまとめて空にする。
 * 値の側から鍵へ辿れる覚え書きは WeakHashMap でも消えず、一人用で入り直すたびに前のワールドが丸ごと残ってしまう。
 */
public final class WorldLeftovers {
    private static final List<Map<?, ?>> MAPS = new CopyOnWriteArrayList<>();

    private WorldLeftovers() {}

    /** この覚え書きも片付けの対象にする */
    public static <K, V> Map<K, V> track(Map<K, V> map) {
        MAPS.add(map);
        return map;
    }

    static void init(IEventBus bus) {
        bus.addListener(ServerStoppedEvent.class, e -> MAPS.forEach(Map::clear));
    }
}
