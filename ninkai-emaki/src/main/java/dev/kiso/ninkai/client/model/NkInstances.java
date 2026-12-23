package dev.kiso.ninkai.client.model;

import com.google.common.collect.MapMaker;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceLocation;

/** 持ち主（実体・ブロックエンティティ・ItemStack など） → モデル1体。持ち主が消えれば一緒に消える。 */
public final class NkInstances {
    // 実体の equals は番号の一致なので、必ず同一性で引く表を使う
    private static final Map<Object, NkModelInstance> MAP = new MapMaker().weakKeys().makeMap();
    private static int age;

    private NkInstances() {}

    /** 持ち主のモデルを得る。無いか、モデルIDが変わっていれば作って setup を呼ぶ */
    public static NkModelInstance of(Object owner, ResourceLocation model, Consumer<NkModelInstance> setup) {
        NkModelInstance m = MAP.get(owner);
        if (m == null || !m.id().equals(model)) {
            m = new NkModelInstance(model);
            setup.accept(m);
            MAP.put(owner, m);
        }
        return m;
    }

    public static void forget(Object owner) {
        MAP.remove(owner);
    }

    static void clear() {
        MAP.clear();
    }

    /** 描かれていない実体のクリップも進める（画面外の足音や掛け声のため） */
    static void tick() {
        double now = NkClock.now();
        boolean sweep = ++age % 200 == 0;
        long old = System.currentTimeMillis() - 60_000L;
        for (NkModelInstance m : MAP.values()) {
            if (m.animator.busy() && !m.fresh(1)) m.tickTo(now);
        }
        if (sweep) MAP.values().removeIf(m -> m.lastUse() < old);
    }
}
