package dev.kiso.ninkai.client.fx;

import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.fx.FxBound;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;

/** {@link FxBound} 実体と {@link EntityFx} の結び付け。現れたら作り、消えたら {@code end()} を必ず1回呼ぶ。 */
final class EntityFxRuntime {
    private static final Logger LOG = LogUtils.getLogger();
    private static final Map<Entity, EntityFx.Instance> LIVE = new HashMap<>();
    private static final List<Entity> WAITING = new ArrayList<>();
    private static boolean broken;

    private EntityFxRuntime() {}

    static void joined(Entity e) {
        if (e instanceof FxBound) WAITING.add(e);
    }

    static void clear() {
        LIVE.clear();
        WAITING.clear();
    }

    static int size() {
        return LIVE.size();
    }

    @SuppressWarnings("unchecked")
    static void tick(ClientLevel level) {
        // 種類の同期データは出現パケットの直後に届くため、次のtickで作る
        for (Entity e : WAITING) {
            if (e.isRemoved() || e.level() != level || LIVE.containsKey(e)) continue;
            EntityFx<?> fx = FxRegistry.entity(((FxBound) e).fxKind());
            if (fx == null) continue;
            try {
                LIVE.put(e, ((EntityFx<Entity>) fx).create(e));
            } catch (RuntimeException ex) {
                LOG.error("ninkai: EntityFx {} を作れません", ((FxBound) e).fxKind(), ex);
            }
        }
        WAITING.clear();
        for (Iterator<Map.Entry<Entity, EntityFx.Instance>> it = LIVE.entrySet().iterator(); it.hasNext();) {
            Map.Entry<Entity, EntityFx.Instance> en = it.next();
            boolean gone = en.getKey().isRemoved();
            try {
                if (gone) en.getValue().end();
                else en.getValue().tick();
            } catch (RuntimeException ex) {
                LOG.error("ninkai: EntityFx {} を止めました", ((FxBound) en.getKey()).fxKind(), ex);
                gone = true;
            }
            if (gone) it.remove();
        }
    }

    static void render(FxDraw d, float partial) {
        for (Map.Entry<Entity, EntityFx.Instance> en : LIVE.entrySet()) {
            if (en.getKey().isRemoved()) continue;
            try {
                en.getValue().render(d, partial);
            } catch (RuntimeException ex) {
                if (!broken) LOG.error("ninkai: EntityFx {} の描画に失敗", ((FxBound) en.getKey()).fxKind(), ex);
                broken = true;
            }
        }
    }
}
