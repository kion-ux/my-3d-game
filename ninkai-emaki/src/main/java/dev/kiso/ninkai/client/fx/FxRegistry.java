package dev.kiso.ninkai.client.fx;

import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.util.NkId;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

/** エフェクトID → 演出レシピ。各術パックの client 側クラスが登録する。 */
public final class FxRegistry {
    @FunctionalInterface
    public interface Recipe {
        void play(FxContext ctx);
    }

    private static final Logger LOG = LogUtils.getLogger();
    private static final Map<ResourceLocation, Recipe> RECIPES = new HashMap<>();
    private static final Map<ResourceLocation, EntityFx<?>> ENTITY_FX = new HashMap<>();
    private static final Set<ResourceLocation> WARNED = new HashSet<>();

    private FxRegistry() {}

    public static void register(String id, Recipe recipe) {
        if (RECIPES.put(NkId.of(id), recipe) != null) throw new IllegalStateException("FX重複登録: " + id);
    }

    /** {@link dev.kiso.ninkai.fx.FxBound#fxKind()} に対応する追従エフェクトを登録する */
    public static void registerEntity(String kind, EntityFx<?> fx) {
        if (ENTITY_FX.put(NkId.of(kind), fx) != null) throw new IllegalStateException("EntityFx重複登録: " + kind);
    }

    @Nullable
    public static EntityFx<?> entity(ResourceLocation kind) {
        EntityFx<?> fx = ENTITY_FX.get(kind);
        if (fx == null && WARNED.add(kind)) LOG.warn("ninkai: 未登録の EntityFx {}", kind);
        return fx;
    }

    public static void handle(FxPayload p) {
        Recipe recipe = RECIPES.get(p.id());
        if (recipe == null) {
            if (WARNED.add(p.id())) LOG.warn("ninkai: 未登録の FX {}", p.id());
            return;
        }
        dev.kiso.ninkai.client.combat.melee.Bosom.technique(p);
        try {
            recipe.play(new FxContext(p));
        } catch (RuntimeException e) {
            if (WARNED.add(p.id())) LOG.error("ninkai: FX {} の再生に失敗", p.id(), e);
        }
    }

    public static Set<ResourceLocation> ids() {
        return RECIPES.keySet();
    }

    public static Set<ResourceLocation> entityKinds() {
        return ENTITY_FX.keySet();
    }
}
