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

    /** 一人称の腕と脚にも描く物。模型の名の頭で選ぶ */
    private static final List<String> IN_VIEW = new CopyOnWriteArrayList<>();
    private static final Map<Object, Worn> VIEW = new com.google.common.collect.MapMaker().weakKeys().makeMap();
    private static final Map<NkModel, boolean[][]> LIMBS = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /**
     * 名の頭が prefix の模型を、一人称で見える腕と脚にも描く（素手・地図・忍モードの両腕、滑り込みの脚）。
     * 映るのは arm_ forearm_ hand_（脚は leg_ shin_ foot_）の骨とその子だけ。名の頭が {@code sode} の骨は、視界をふさぐ肩の物として外す。
     * 細腕の人では、腕の骨を太腕の寸法から締める。
     */
    public static void inView(String prefix) {
        IN_VIEW.add(prefix);
    }

    private static final Map<String, Float> SNUG = new java.util.concurrent.ConcurrentHashMap<>();

    /** 袖の大きな羽織り物を、一人称の腕でだけ細く短くする（視界をふさがないように）。k=腕の芯からの太さの倍率 */
    public static void snugInView(String prefix, float k) {
        SNUG.put(prefix, k);
    }

    private static void snug(ResourceLocation model, NkModel.Bone b, Matrix4f out) {
        if (SNUG.isEmpty()) return;
        for (Map.Entry<String, Float> s : SNUG.entrySet()) {
            if (!model.getPath().startsWith(s.getKey())) continue;
            boolean arm = b.name.startsWith("arm_");
            if (!arm && !b.name.startsWith("forearm_")) return;
            float k = s.getValue(), core = arm ? b.name.endsWith("_l") ? -1F : 1F : 0F;
            out.translate(core, 0F, 0F).scale(k, arm ? 1F : 0.5F + 0.5F * k, k).translate(-core, 0F, 0F);
            return;
        }
    }

    private static boolean inView(ResourceLocation model) {
        for (String s : IN_VIEW) if (model.getPath().startsWith(s)) return true;
        return false;
    }

    private static final String[][] LIMB = {{"arm_r", "forearm_r", "hand_r"}, {"arm_l", "forearm_l", "hand_l"}, {"leg_r", "shin_r", "foot_r"}, {"leg_l", "shin_l", "foot_l"}};

    /** 骨ごとに、その手足に付いているか */
    private static boolean[] limb(NkModel model, int which) {
        return LIMBS.computeIfAbsent(model, m -> {
            boolean[][] all = new boolean[LIMB.length][m.bones.length];
            for (int i = 0; i < LIMB.length; i++) {
                List<String> names = List.of(LIMB[i]);
                for (NkModel.Bone b : m.bones) all[i][b.index] = !b.name.startsWith("sode") && (names.contains(b.name) || b.parent >= 0 && all[i][b.parent]);
            }
            return all;
        })[which];
    }

    /** 太腕(4px)で作った腕の物を、細腕(3px)に合わせて締める。胴の側の面(X=±4)を動かさない。骨の支点は体の側が細腕の値で答える */
    private static void slim(NkModel.Bone b, Matrix4f out) {
        boolean arm = b.name.startsWith("arm_");
        if (!arm && !b.name.startsWith("forearm_") && !b.name.startsWith("hand_")) return;
        float side = b.name.endsWith("_l") ? -1F : 1F, in = side * (arm ? -1F : -1.5F);
        out.translate(in, arm ? 0.5F : 0F, 0F).scale(0.82F, 1F, 1F).translate(b.px - side * 4F, 0F, 0F);
    }

    /**
     * 一人称の手足1本に、着ている物を重ねる。
     *
     * @param which 0=右腕 1=左腕 2=右脚 3=左脚 @param body 骨の局所(px) → 束縛姿勢のモデル座標(px) @param root モデル座標(px) → pose の空間
     */
    public static void view(LivingEntity e, int which, java.util.function.BiPredicate<String, Matrix4f> body, boolean slim, Matrix4f pose, Matrix4f root, MultiBufferSource buffers, int light) {
        MODELS.clear();
        STYLES.clear();
        for (Provider p : PROVIDERS) p.collect(e, COLLECTOR);
        if (MODELS.isEmpty()) return;
        Worn worn = VIEW.computeIfAbsent(e, k -> new Worn());
        Matrix4f full = pose.mul(root, new Matrix4f()), bone = new Matrix4f();
        double now = NkClock.now();
        for (int i = 0; i < MODELS.size(); i++) {
            if (!inView(MODELS.get(i))) continue;
            NkModelInstance m = worn.parts.computeIfAbsent(new Key(MODELS.get(i), which), k -> new NkModelInstance(k.model()));
            NkModel model = m.model();
            if (model == null) continue;
            if (m.entity() == null) m.entity(e);
            STYLES.get(i).accept(m);
            boolean[] show = limb(model, which);
            for (NkModel.Bone b : model.bones) {
                boolean on = show[b.index] && !(b.name.endsWith("_slim") && !slim) && !(b.name.endsWith("_wide") && slim);
                m.hidden[b.index] = !on; // 親(胴)を隠しても、腕と脚は残す
                boolean mine = on && body.test(b.name, bone);
                if (mine && slim) slim(b, bone);
                if (mine) snug(MODELS.get(i), b, bone);
                m.external(b.index, mine ? bone : null);
            }
            m.dissolve = 0F;
            m.springsEnabled = false;
            m.updateFrom(now, full, 0F);
            NkDraw.model(m, pose, root, buffers, light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, NkDraw.Visibility.NORMAL);
        }
    }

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
        VIEW.clear();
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
            boolean fit = slim && inView(MODELS.get(i));
            for (NkModel.Bone b : model.bones) {
                boolean on = body.bone(b, bone);
                if (on && fit) slim(b, bone);
                m.external(b.index, on ? bone : null);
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
