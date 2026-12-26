package dev.kiso.ninkai.client.model;

import dev.kiso.ninkai.client.fx.FxConfig;
import dev.kiso.ninkai.client.combat.SumiLayer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.kiso.ninkai.client.anim.clip.ClipLibrary;
import dev.kiso.ninkai.util.NkId;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * 自作モデルの実体レンダラ。モブでも弾でも、これを継いで {@link #setup} に動きを書けばよい。
 * <pre>{@code
 * public final class FoxRenderer extends NkEntityRenderer<NinFox> {
 *     public FoxRenderer(EntityRendererProvider.Context c) { super(c, "beast/fox", 0.5F); }
 *     protected void setup(NinFox e, NkModelInstance m) {
 *         m.animator.locomotion().idle("fox/idle").walk("fox/walk", 1.4F, 0.1F).run("fox/run", 3.2F, 0.3F);
 *     }
 * }
 * }</pre>
 * 被弾の赤み・影・名札・首縄・透明化・発光の輪郭・乗り降り・手持ち・死亡の溶解は土台が面倒を見る。
 * クリップ {@code <モデル>/hurt}（mask:add 推奨） {@code attack} {@code death} があれば自動で使う。
 */
public class NkEntityRenderer<T extends Entity> extends EntityRenderer<T> {
    protected final ResourceLocation defaultModel;
    /** 倒れた後に溶けて消えるか */
    protected boolean dissolveOnDeath = true;
    protected NkModelInstance.Dissolve deathStyle = NkModelInstance.Dissolve.INK;
    /** 0より大きければ、現れてからこの tick をかけて実体化する */
    protected float appearTicks;
    protected NkModelInstance.Dissolve appearStyle = NkModelInstance.Dissolve.SMOKE;
    /** モデル全体の倍率 */
    protected float modelScale = 1F;
    private final Matrix4f root = new Matrix4f(), bone = new Matrix4f();

    public NkEntityRenderer(EntityRendererProvider.Context context, String model, float shadowRadius) {
        super(context);
        this.defaultModel = NkId.of(model);
        this.shadowRadius = shadowRadius;
    }

    // ---------------------------------------------------------------- 継承先が書くところ

    /** 個体ごとに違うモデルを使う時に上書きする */
    protected ResourceLocation modelId(T entity) {
        return defaultModel;
    }

    /** モデルが作られた時に1回だけ。移動アニメ・首振り・手続きの登録 */
    protected void setup(T entity, NkModelInstance m) {}

    /** 毎フレーム、姿勢を作る前。色・表示する部品・状態アニメの切り替え */
    protected void animate(T entity, NkModelInstance m, float partial) {}

    /** 描いた後に付け足すもの。pose は実体の足元、root は「モデル座標px → pose」 */
    protected void renderExtra(T entity, NkModelInstance m, float partial, PoseStack pose, Matrix4f root, MultiBufferSource buffers, int light) {}

    /** 体の向き(度)。弾などで向きを変えたい時に上書きする */
    protected float bodyYaw(T entity, float partial) {
        if (!(entity instanceof LivingEntity l)) return entity.getViewYRot(partial);
        float body = Mth.rotLerp(partial, l.yBodyRotO, l.yBodyRot);
        if (l.isPassenger() && l.getVehicle() instanceof LivingEntity v && v.shouldRiderSit()) {
            float head = Mth.rotLerp(partial, l.yHeadRotO, l.yHeadRot);
            body = Mth.rotLerp(partial, v.yBodyRotO, v.yBodyRot);
            body = head - Mth.clamp(Mth.wrapDegrees(head - body), -85F, 85F);
        }
        return body;
    }

    /** 上下の傾き(度、+=上)。既定は弾などの非生物だけ見た方向に傾ける */
    protected float bodyPitch(T entity, float partial) {
        return entity instanceof LivingEntity ? 0F : -entity.getViewXRot(partial);
    }

    /** モデル座標(px) → 実体の足元基準(ブロック)。変形・傾きを足したければ上書きして super の後に掛ける */
    protected void root(T entity, NkModelInstance m, float partial, Matrix4f out) {
        float scale = modelScale, yaw = bodyYaw(entity, partial);
        LivingEntity l = entity instanceof LivingEntity living ? living : null;
        if (l != null) scale *= l.getScale() * (l.isBaby() ? 0.5F : 1F);
        out.identity();
        if (l != null && l.hasPose(Pose.SLEEPING)) {
            Direction bed = l.getBedOrientation();
            if (bed != null) {
                float back = l.getEyeHeight(Pose.STANDING) - 0.1F;
                out.translate(-bed.getStepX() * back, 0F, -bed.getStepZ() * back);
                yaw = 90F - bed.toYRot();
            }
            out.scale(scale).rotate(Axis.YP.rotationDegrees(yaw)).rotate(Axis.ZP.rotationDegrees(90F)).rotate(Axis.YP.rotationDegrees(270F)).scale(1F / 16F);
            return;
        }
        if (l != null && l.isFullyFrozen()) yaw += (float) (Math.cos(l.tickCount * 3.25) * Math.PI * 0.4);
        out.scale(scale).rotate(Axis.YP.rotationDegrees(180F - yaw));
        float pitch = bodyPitch(entity, partial);
        if (pitch != 0F) out.translate(0F, entity.getBbHeight() * 0.5F / scale, 0F).rotate(Axis.XP.rotationDegrees(pitch)).translate(0F, -entity.getBbHeight() * 0.5F / scale, 0F);
        if (l != null && l.deathTime > 0 && !ClipLibrary.has(m.animator.resolve("death")) && !NkHumanoidPose.falls(m, l)) {
            float f = Math.min(1F, Mth.sqrt((l.deathTime + partial - 1F) / 20F * 1.6F));
            out.rotate(Axis.ZP.rotationDegrees(f * 90F));
        }
        if (l != null && LivingEntityRenderer.isEntityUpsideDown(l)) {
            out.translate(0F, (l.getBbHeight() + 0.1F) / scale, 0F).rotate(Axis.ZP.rotationDegrees(180F));
        }
        out.scale(1F / 16F);
    }

    // ---------------------------------------------------------------- 土台

    /** 実体のモデル。描画の外からでも使える（まだ描かれていなければ作る） */
    public final NkModelInstance instance(T entity) {
        return NkInstances.of(entity, modelId(entity), m -> {
            m.entity(entity);
            setup(entity, m);
        });
    }

    /** 今のフレームの姿勢まで進める。骨の位置だけ欲しい時にも呼ばれる */
    final NkModelInstance prepare(T entity, float partial, boolean inWorld) {
        NkModelInstance m = instance(entity);
        if (m.fresh(0) || !inWorld && m.fresh(2)) return m;
        double now = NkClock.now();
        float yaw = bodyYaw(entity, partial);
        m.motion.sample(entity, yaw, partial, m.sinceSample(now));
        if (entity instanceof LivingEntity l) react(l, m);
        lifecycle(entity, m, partial);
        animate(entity, m, partial);
        root(entity, m, partial, root);
        double d = entityRenderDispatcher.camera == null ? 0 : entityRenderDispatcher.distanceToSqr(entity);
        double near = springRange(entity);
        m.springsEnabled = ModelConfig.springs(d) && d < near * near;
        Vec3 at = entity.getPosition(partial).add(getRenderOffset(entity, partial));
        m.update(now, inWorld ? at : null, root, wind(entity));
        return m;
    }

    /** 被弾・攻撃・死亡のクリップを、起きた瞬間に1回だけ流す */
    private void react(LivingEntity l, NkModelInstance m) {
        if (l.hurtTime > 0 && m.lastHurt < l.hurtTime && l.deathTime == 0) auto(m, "hurt");
        m.lastHurt = l.hurtTime;
        float attack = m.motion.attack;
        if (attack > 0F && m.lastAttack <= 0F && !m.animator.busy()) auto(m, "attack");
        m.lastAttack = attack;
        if (l.deathTime > 0 && !m.dead) auto(m, "death");
        m.dead = l.deathTime > 0;
    }

    private static void auto(NkModelInstance m, String clip) {
        ResourceLocation id = m.animator.resolve(clip);
        if (ClipLibrary.has(id)) m.animator.play(id, 1F);
    }

    private void lifecycle(T entity, NkModelInstance m, float partial) {
        float gone = 0F;
        if (dissolveOnDeath && entity instanceof LivingEntity l && l.deathTime > 0) {
            gone = Mth.clamp(NkHumanoidPose.falls(m, l) ? (l.deathTime + partial - 13F) / 6.5F : (l.deathTime + partial - 9F) / 10F, 0F, 1F);
            m.dissolveStyle = deathStyle;
        } else if (appearTicks > 0F && entity.tickCount + partial < appearTicks + 1F) {
            gone = 1F - Mth.clamp((entity.tickCount + partial) / appearTicks, 0F, 1F);
            m.dissolveStyle = appearStyle;
        }
        if (gone > 0F || m.autoDissolve) m.dissolve = gone;
        m.autoDissolve = gone > 0F;
    }

    /** 髪や布の揺れを計算する距離(ブロック)の上限。設定の距離より遠くへは伸びない。大勢出る者は短くする */
    protected double springRange(T entity) {
        return Double.MAX_VALUE;
    }

    private static float wind(Entity e) {
        if (e.isInWater()) return 0.25F;
        boolean open = e.level().canSeeSky(e.blockPosition().above());
        return open ? 1F + e.level().getRainLevel(1F) * 0.8F + e.level().getThunderLevel(1F) : 0.15F;
    }

    @Override
    public void render(T entity, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        NkModelInstance m = prepare(entity, partial, NkClock.inWorld());
        if (m.model() != null) {
            root(entity, m, partial, root);
            Minecraft mc = Minecraft.getInstance();
            NkDraw.Visibility vis = !entity.isInvisible() ? NkDraw.Visibility.NORMAL
                : mc.player != null && !entity.isInvisibleTo(mc.player) ? NkDraw.Visibility.GHOST
                : mc.shouldEntityAppearGlowing(entity) ? NkDraw.Visibility.OUTLINE : NkDraw.Visibility.HIDDEN;
            int overlay = entity instanceof LivingEntity l ? hurtOverlay(l, partial, whiteOverlay(entity, partial)) : OverlayTexture.NO_OVERLAY;
            int color = m.color;
            if (entity instanceof LivingEntity l) m.color = hurtTint(l, partial, color);
            NkDraw.model(m, pose.last().pose(), root, buffers, light, overlay, vis);
            m.color = color;
            if (entity instanceof LivingEntity l) {
                int soak = vis == NkDraw.Visibility.NORMAL ? SumiLayer.stage(l) : 0;
                if (soak > 0) NkDraw.coat(m, pose.last().pose(), root, SumiLayer.coat(buffers, l, partial, soak), light);
                if (m.dissolve < 0.5F) heldItems(l, m, pose, root, buffers, light);
                if (vis == NkDraw.Visibility.NORMAL) NkWearables.renderOn(l, m, pose, root, buffers, light, overlay);
            }
            renderExtra(entity, m, partial, pose, new Matrix4f(root), buffers, light);
            if (entityRenderDispatcher.shouldRenderHitBoxes() && !entity.isInvisible()) NkModelDebug.bones(m, pose, root, buffers);
        }
        super.render(entity, yaw, partial, pose, buffers, light);
    }

    /** 当たった瞬間だけ白く光る。赤い塗りつぶしをやめ、連続技の一発ずつが見えるようにする */
    private static int hurtOverlay(LivingEntity l, float partial, float white) {
        float flash = l.hurtTime > 0 && l.deathTime == 0 ? Mth.clamp((l.hurtTime - partial - 6.5F) / 2.5F, 0F, 1F) : 0F;
        if (FxConfig.photosensitive()) flash *= 0.3F;
        return OverlayTexture.pack(OverlayTexture.u(Math.max(white, flash)), OverlayTexture.v(false));
    }

    /** 白い光のあとに残り、すっと引いていく薄い朱 */
    private static int hurtTint(LivingEntity l, float partial, int color) {
        float k = l.deathTime > 0 ? 0.7F : Mth.clamp((l.hurtTime - partial) / 8F, 0F, 1F);
        if (k <= 0F) return color;
        int g = (int) ((color >> 8 & 255) * (1F - 0.42F * k)), b = (int) ((color & 255) * (1F - 0.48F * k));
        return color & 0xFFFF0000 | g << 8 | b;
    }

    /** 1 に近いほど白く光る（自爆の予兆など） */
    protected float whiteOverlay(T entity, float partial) {
        return 0F;
    }

    private void heldItems(LivingEntity l, NkModelInstance m, PoseStack pose, Matrix4f root, MultiBufferSource buffers, int light) {
        for (HumanoidArm arm : HumanoidArm.values()) {
            if (!m.matrix(arm == HumanoidArm.RIGHT ? "item_r" : "item_l", bone)) continue;
            NkHeldItems.render(l, NkHeldItems.inHand(l, arm), arm, pose, root.mul(bone, bone), buffers, light);
        }
    }

    @Override
    public boolean shouldRender(T entity, Frustum frustum, double x, double y, double z) {
        if (super.shouldRender(entity, frustum, x, y, z)) return true;
        if (!entity.shouldRender(x, y, z)) return false;
        NkModel model = NkModelLibrary.get(modelId(entity));
        if (model == null) return false;
        // 尾や翼は当たり判定からはみ出す。アニメで伸びる分も少し見込む
        double r = model.radius() / 16F * modelScale * (entity instanceof LivingEntity l ? l.getScale() : 1F) * 1.15;
        return frustum.isVisible(new AABB(entity.getX() - r, entity.getY() - r, entity.getZ() - r, entity.getX() + r, entity.getY() + r, entity.getZ() + r));
    }

    @Override
    protected boolean shouldShowName(T entity) {
        if (!(entity instanceof LivingEntity)) return super.shouldShowName(entity);
        Minecraft mc = Minecraft.getInstance();
        float range = entity.isDiscrete() ? 32F : 64F;
        return entityRenderDispatcher.distanceToSqr(entity) < range * range && super.shouldShowName(entity) && Minecraft.renderNames() && entity != mc.getCameraEntity()
            && mc.player != null && !entity.isInvisibleTo(mc.player) && !entity.isVehicle();
    }

    @Override
    protected float getShadowRadius(T entity) {
        float s = super.getShadowRadius(entity) * modelScale;
        if (entity instanceof LivingEntity l) s *= l.getScale() * (l.isBaby() ? 0.5F : 1F);
        NkModelInstance m = instance(entity);
        return s * (1F - Math.min(1F, m.dissolve)) * ((m.color >>> 24) / 255F);
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        NkModel m = NkModelLibrary.get(modelId(entity));
        return m == null ? net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getLocation() : m.texture;
    }

    // ---------------------------------------------------------------- 骨の問い合わせ

    @Nullable
    @SuppressWarnings("unchecked")
    static <E extends Entity> NkEntityRenderer<E> of(E entity) {
        return Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity) instanceof NkEntityRenderer<?> r ? (NkEntityRenderer<E>) r : null;
    }

    static final BoneSource SOURCE = new BoneSource() {
        @Override
        public boolean bone(Entity entity, String bone, float partial, Matrix4f out) {
            NkEntityRenderer<Entity> r = of(entity);
            return r != null && r.prepare(entity, partial, true).matrix(bone, out);
        }

        @Override
        public void root(Entity entity, float partial, Matrix4f out) {
            NkEntityRenderer<Entity> r = of(entity);
            if (r != null) r.root(entity, r.instance(entity), partial, out);
        }
    };
}
