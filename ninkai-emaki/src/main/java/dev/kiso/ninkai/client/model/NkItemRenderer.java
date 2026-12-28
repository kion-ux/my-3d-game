package dev.kiso.ninkai.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import org.joml.Matrix4f;

/**
 * アイテムを nk モデルの本物の3Dで描く。アイテム側は普通の2Dアイコンの {@code models/item/<id>.json} を用意し、クライアント初期化で1行登録するだけ。
 * <pre>{@code
 * NkItemRenderer.register(NkItems.KUNAI, "item/kunai");
 * NkItemRenderer.register(NkItems.OOUGI, "item/oougi", (stack, holder, ctx, m) -> m.animator.play(open(holder) ? "oougi/open" : "oougi/closed"));
 * }</pre>
 * 持ち方は {@link NkItemDisplay}。既定では GUI だけ2Dアイコン、ほかは3Dになる。
 */
public final class NkItemRenderer extends BlockEntityWithoutLevelRenderer {
    @FunctionalInterface
    public interface State {
        /** 毎フレーム。@param holder 持ち主（地面・GUI・額縁では null のことがある） */
        void apply(ItemStack stack, @Nullable LivingEntity holder, ItemDisplayContext context, NkModelInstance m);
    }

    /** その時々で模型の変わる品（笈の七つ道具）。null を返せば、何も描かない */
    @FunctionalInterface
    public interface Sugata {
        @Nullable
        ResourceLocation pick(ItemStack stack, @Nullable LivingEntity holder, ItemDisplayContext context);
    }

    private record Entry(Supplier<? extends Item> item, ResourceLocation model, @Nullable State state, @Nullable Sugata sugata) {}

    private static final List<Entry> ENTRIES = new ArrayList<>();
    /** いま renderStatic に渡されている持ち主。{@code ItemRendererMixin} が書く */
    @Nullable private static LivingEntity holder;
    private static boolean eye;

    private final Entry entry;
    /** 揺れもクリップも無い物は1体を全員で使い回す */
    @Nullable private NkModelInstance shared;
    private final Matrix4f root = new Matrix4f(), full = new Matrix4f();

    private NkItemRenderer(Entry entry) {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
        this.entry = entry;
    }

    public static void register(Supplier<? extends Item> item, String model) {
        register(item, model, null);
    }

    public static void register(Supplier<? extends Item> item, String model, @Nullable State state) {
        ENTRIES.add(new Entry(item, NkId.of(model), state, null));
    }

    /** @param model 置いてある時の模型（アイコンの有無もこれで決まる） @param sugata 描くたびに、どの模型かを選ぶ */
    public static void register(Supplier<? extends Item> item, String model, Sugata sugata, @Nullable State state) {
        ENTRIES.add(new Entry(item, NkId.of(model), state, sugata));
    }

    /** 一人称の手の物を、三人称の置き方のまま描く間だけ true（{@code HeldView}）。揺れと worldPos が世界の位置で働く */
    public static void eye(boolean on) {
        eye = on;
    }

    /** いま一人称の手の物を描いているか */
    public static boolean eye() {
        return eye;
    }

    public static void holder(@Nullable LivingEntity e) {
        holder = e;
    }

    static void extensions(RegisterClientExtensionsEvent event) {
        for (Entry e : ENTRIES) {
            event.registerItem(new IClientItemExtensions() {
                private NkItemRenderer renderer;

                @Override
                public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                    if (renderer == null) renderer = new NkItemRenderer(e);
                    return renderer;
                }
            }, e.item.get());
        }
    }

    /** 2Dアイコンのモデルを包み、置き場所ごとに2D/3Dを切り替える */
    static void wrapModels(ModelEvent.ModifyBakingResult event) {
        for (Entry e : ENTRIES) {
            ModelResourceLocation key = ModelResourceLocation.inventory(BuiltInRegistries.ITEM.getKey(e.item.get()));
            BakedModel flat = event.getModels().get(key);
            if (flat != null) event.getModels().put(key, new Baked(flat, e.model));
        }
    }

    private static final class Baked extends BakedModelWrapper<BakedModel> {
        private final ResourceLocation model;

        Baked(BakedModel flat, ResourceLocation model) {
            super(flat);
            this.model = model;
        }

        @Override
        public BakedModel applyTransform(ItemDisplayContext ctx, PoseStack pose, boolean left) {
            // モデルが読めていない時は2Dの絵に戻す（見えない道具になるより良い）
            if (!originalModel.isCustomRenderer() && (NkModelLibrary.display(model).isFlat(ctx) || !NkModelLibrary.has(model))) return originalModel.applyTransform(ctx, pose, left);
            return this;
        }

        @Override
        public boolean isCustomRenderer() {
            return true;
        }

        @Override
        public boolean isGui3d() {
            return !NkModelLibrary.display(model).isFlat(ItemDisplayContext.GUI);
        }

        @Override
        public boolean usesBlockLight() {
            return isGui3d();
        }

        @Override
        public ItemTransforms getTransforms() {
            return ItemTransforms.NO_TRANSFORMS;
        }
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        ResourceLocation id = entry.sugata == null ? entry.model : entry.sugata.pick(stack, holder, ctx);
        NkModel model = id == null ? null : NkModelLibrary.get(id);
        if (model == null) return;
        NkItemDisplay display = NkModelLibrary.display(id);
        NkModelInstance m = instance(id, stack, model, display, ctx);
        if (entry.state != null) entry.state.apply(stack, holder, ctx, m);
        pose.pushPose();
        pose.translate(0.5F, 0.5F, 0.5F); // ItemRenderer が引いた分を戻す
        display.matrix(ctx, model, root);
        // 一人称の手はワールド描画の後に描かれるが、PoseStack は同じくカメラ基準・ワールド軸
        pose.last().pose().mul(root, full);
        boolean near = eye || ctx.firstPerson();
        if (near) NkClock.beginWorld();
        m.updateFrom(NkClock.now(), full, near ? 0.5F : 1F);
        MultiBufferSource target = stack.hasFoil() ? type -> type.toString().contains("cutout") ? ItemRenderer.getFoilBufferDirect(buffers, type, false, true) : buffers.getBuffer(type) : buffers;
        NkDraw.model(m, pose.last().pose(), root, target, light, overlay, NkDraw.Visibility.NORMAL);
        if (near) NkClock.endWorld();
        pose.popPose();
    }

    /** 手に持っている物は、中身(データ)が書き換わって ItemStack が入れ替わっても同じ1体を使い続ける。揺れが途切れない */
    private final java.util.Map<LivingEntity, NkModelInstance[]> held = new java.util.WeakHashMap<>();

    private NkModelInstance instance(ResourceLocation id, ItemStack stack, NkModel model, NkItemDisplay display, ItemDisplayContext ctx) {
        if (entry.sugata == null && entry.state == null && model.simBones.length == 0 && display.clip.isEmpty()) {
            if (shared == null) shared = new NkModelInstance(entry.model);
            return shared;
        }
        java.util.function.Consumer<NkModelInstance> setup = m -> {
            if (!display.clip.isEmpty()) m.animator.locomotion().idle(m.animator.resolve(display.clip).toString());
        };
        int hand = ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND ? 0 : ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND ? 1 : -1;
        if (hand < 0 || holder == null || model.simBones.length == 0 || holder.isUsingItem()) return NkInstances.of(stack, id, setup);
        NkModelInstance[] h = held.computeIfAbsent(holder, k -> new NkModelInstance[2]);
        if (h[hand] == null || !h[hand].id().equals(id)) setup.accept(h[hand] = new NkModelInstance(id));
        return h[hand];
    }

    @Override
    public void onResourceManagerReload(net.minecraft.server.packs.resources.ResourceManager manager) {}
}
