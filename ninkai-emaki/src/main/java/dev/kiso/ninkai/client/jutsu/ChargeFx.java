package dev.kiso.ninkai.client.jutsu;

import dev.kiso.ninkai.client.core.CastWatch;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.jutsu.CastState;
import dev.kiso.ninkai.jutsu.HandSign;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 術ごとの「溜めている間」の演出。溜めに入ると始まり、放つ・崩れる・消えると必ず片付く。 */
public final class ChargeFx implements CastWatch {
    /** 溜め具合。描画のたびに 0..1 を読む */
    public static final class Level {
        private final LivingEntity who;

        Level(LivingEntity who) {
            this.who = who;
        }

        public float at(float partial) {
            CastState s = CastState.of(who);
            return s.phase == CastState.Phase.CHARGE ? s.charge() : 0F;
        }
    }

    /** nodes に入れた物は溜めの終わりに消される。寿命は -1（無期限）でよい */
    @FunctionalInterface
    public interface Recipe {
        void start(FxContext c, List<FxNode> nodes, Level level);
    }

    private static final Map<ResourceLocation, Recipe> RECIPES = new HashMap<>();
    private static final Map<Integer, List<FxNode>> LIVE = new HashMap<>();
    private static boolean watching;

    private ChargeFx() {}

    /** @param jutsu 術の id（{@code katon/guren_ohdama}） */
    public static void register(String jutsu, Recipe recipe) {
        if (!watching) CastWatch.register(new ChargeFx());
        watching = true;
        if (RECIPES.put(NkId.of(jutsu), recipe) != null) throw new IllegalStateException("溜めの演出が重複: " + jutsu);
    }

    /** この術は専用の溜めを持つか（共通の光の玉を出さない判断に使う） */
    public static boolean has(@Nullable Jutsu j) {
        return j != null && RECIPES.containsKey(j.id());
    }

    @Override
    public void sign(LivingEntity who, CastState state, HandSign sign, int index) {}

    @Override
    public void phase(LivingEntity who, CastState state, CastState.Phase before, CastState.Phase now, @Nullable Jutsu jutsu, boolean broken) {
        List<FxNode> old = LIVE.remove(who.getId());
        if (old != null) old.forEach(FxNode::kill);
        if (now != CastState.Phase.CHARGE || jutsu == null) return;
        Recipe r = RECIPES.get(jutsu.id());
        if (r == null) return;
        List<FxNode> nodes = new ArrayList<>();
        Vec3 at = who.position();
        r.start(new FxContext(new FxPayload(jutsu.id(), at, who.getLookAngle(), Vec3.ZERO, 1F, -1, who.getId(), -1, who.getRandom().nextInt(), new float[0])), nodes, new Level(who));
        LIVE.put(who.getId(), nodes);
    }
}
