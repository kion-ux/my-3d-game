package dev.kiso.ninkai.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

/**
 * 体に付ける物（防具・籠手・額当て・背負い物）。nk モデルの骨を、同じ名前の体の骨へ重ねて描く。
 * プレイヤー・NPC・防具立て・人型モブのどれでも同じ登録で出る。
 * <pre>{@code
 * NkWearables.item(NkItems.HEADBAND, EquipmentSlot.HEAD, "wear/headband");
 * NkWearables.provide((e, out) -> { if (hasBackpack(e)) out.add("wear/backpack", m -> m.tint("cloth", 0x24386A)); });
 * }</pre>
 * 骨の名前の末尾が {@code _slim} / {@code _wide} の骨は、細腕 / 太腕の体の時だけ描く。
 */
public final class NkWearables {
    @FunctionalInterface
    public interface Provider {
        void collect(LivingEntity entity, Collector out);
    }

    @FunctionalInterface
    public interface Collector {
        /** @param style 毎フレーム呼ばれる見た目の調整（色・表示部品） */
        void add(String model, Consumer<NkModelInstance> style);

        default void add(String model) {
            add(model, m -> { });
        }
    }

    /** 体の側の骨: 骨の局所(px) → モデル座標(px)。無ければ false */
    @FunctionalInterface
    interface Body {
        boolean bone(NkModel.Bone wearableBone, Matrix4f out);
    }

    private record Key(ResourceLocation model, int nth) {}

    private static final class Worn {
        final Map<Key, NkModelInstance> parts = new HashMap<>();
    }

    private static final List<Provider> PROVIDERS = new CopyOnWriteArrayList<>();
    private static final Map<Object, Worn> WORN = new com.google.common.collect.MapMaker().weakKeys().makeMap();
    private static final List<ResourceLocation> MODELS = new ArrayList<>();
    private static final List<Consumer<NkModelInstance>> STYLES = new ArrayList<>();
    private static final Collector COLLECTOR = (model, style) -> {
        MODELS.add(NkId.of(model));
        STYLES.add(style);
    };

    private NkWearables() {}

    public static void provide(Provider provider) {
        PROVIDERS.add(provider);
    }

    /** その部位に着けている間、モデルを重ねる */
    public static void item(Supplier<? extends Item> item, EquipmentSlot slot, String model) {
        item(item, slot, model, (stack, m) -> { });
    }

    public static void item(Supplier<? extends Item> item, EquipmentSlot slot, String model, java.util.function.BiConsumer<ItemStack, NkModelInstance> style) {
        provide((e, out) -> {
            ItemStack s = e.getItemBySlot(slot);
            if (s.is(item.get())) out.add(model, m -> style.accept(s, m));
        });
    }

    static void clear() {
        WORN.clear();
        dev.kiso.ninkai.client.cloth.Cloths.clear();
    }

    /** 自作モデルの体に重ねる */
    static void renderOn(LivingEntity e, NkModelInstance body, PoseStack pose, Matrix4f root, MultiBufferSource buffers, int light, int overlay) {
        render(e, (b, out) -> body.matrix(b.name, out), false, pose.last().pose(), root, buffers, light, overlay, NkDraw.Visibility.NORMAL, body.dissolve);
    }

    /** @param root モデル座標(px) → pose の空間 */
    static void render(LivingEntity e, Body body, boolean slim, Matrix4f pose, Matrix4f root, MultiBufferSource buffers, int light, int overlay, NkDraw.Visibility vis, float dissolve) {
        parts(e, body, slim, pose, root, buffers, light, overlay, vis, dissolve);
        dev.kiso.ninkai.client.cloth.Cloths.render(e, (name, out) -> {
            NkModel.Bone b = BODY.get(name);
            return b != null && body.bone(b, out);
        }, pose, root, buffers, light, overlay, vis, dissolve);
        if (vis == NkDraw.Visibility.NORMAL && body.bone(BODY.get("head"), HEAD)) for (OnFace f : FACES) f.render(e, pose.mul(root, new Matrix4f()).mul(HEAD), buffers, light, dissolve);
    }

    /** 顔に着ける、nk モデルでない物（化身の面） */
    @FunctionalInterface
    public interface OnFace {
        /** @param head 頭の骨の座標(px、y が上、-z が顔の前) → 描く空間 */
        void render(LivingEntity e, Matrix4f head, MultiBufferSource buffers, int light, float dissolve);
    }

    public static final List<OnFace> FACES = new CopyOnWriteArrayList<>();
    private static final Matrix4f HEAD = new Matrix4f();

    /** 体の骨を名前だけで尋ねるための、骨組みだけの骨（布の物理が使う） */
    private static final Map<String, NkModel.Bone> BODY = new HashMap<>();

    static {
        for (int i = 0; i < dev.kiso.ninkai.client.anim.rig.Rig.COUNT; i++) {
            String name = dev.kiso.ninkai.client.anim.rig.Rig.NAMES[i];
            BODY.put(name, new NkModel.Bone(name, i, -1, dev.kiso.ninkai.client.anim.rig.Rig.pivot(i, false), new float[3], new float[3], null, new org.joml.Vector3f()));
        }
    }

    private static void parts(LivingEntity e, Body body, boolean slim, Matrix4f pose, Matrix4f root, MultiBufferSource buffers, int light, int overlay, NkDraw.Visibility vis, float dissolve) {
        MODELS.clear();
        STYLES.clear();
        for (Provider p : PROVIDERS) p.collect(e, COLLECTOR);
        if (MODELS.isEmpty()) return;
        Worn worn = WORN.computeIfAbsent(e, k -> new Worn());
        Matrix4f full = pose.mul(root, new Matrix4f()), bone = new Matrix4f();
        double now = NkClock.now();
        boolean springs = ModelConfig.springs(full.m30() * full.m30() + full.m31() * full.m31() + full.m32() * full.m32());
        for (int i = 0; i < MODELS.size(); i++) {
            int nth = 0;
            for (int j = 0; j < i; j++) if (MODELS.get(j).equals(MODELS.get(i))) nth++;
            NkModelInstance m = worn.parts.computeIfAbsent(new Key(MODELS.get(i), nth), k -> new NkModelInstance(k.model()));
            NkModel model = m.model();
            if (model == null) continue;
            if (m.entity() == null) m.entity(e);
            STYLES.get(i).accept(m);
            for (NkModel.Bone b : model.bones) {
                m.external(b.index, body.bone(b, bone) ? bone : null);
                if (b.name.endsWith("_slim")) m.visible(b.name, slim);
                else if (b.name.endsWith("_wide")) m.visible(b.name, !slim);
            }
            m.dissolve = dissolve;
            m.springsEnabled = springs;
            m.updateFrom(now, full, 0.8F);
            NkDraw.model(m, pose, root, buffers, light, overlay, vis);
        }
    }

    @Nullable
    static NkModelInstance worn(LivingEntity e, String model) {
        Worn w = WORN.get(e);
        return w == null ? null : w.parts.get(new Key(NkId.of(model), 0));
    }
}
