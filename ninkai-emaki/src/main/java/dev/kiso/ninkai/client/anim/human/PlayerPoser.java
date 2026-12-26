package dev.kiso.ninkai.client.anim.human;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.kiso.ninkai.client.anim.body.BodyLayer;
import dev.kiso.ninkai.client.anim.body.BodyMoves;
import dev.kiso.ninkai.client.anim.rig.Pose;
import dev.kiso.ninkai.client.anim.rig.Rig;
import dev.kiso.ninkai.mixin.anim.LivingEntityRendererInvoker;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 人型の姿勢({@link Pose})とバニラの {@link PlayerModel} の橋渡し。 */
public final class PlayerPoser {
    /** 描画に使った姿勢。描画していない人（自分の一人称など）は問い合わせ時に計算する */
    private static final class Cache {
        final Pose pose = new Pose();
        int frame = -1;
    }

    private static final WeakHashMap<AbstractClientPlayer, Cache> CACHE = new WeakHashMap<>();
    private static int frame;

    /** いま PlayerRenderer が描いている相手。模型は全員で共有しているので、この間だけ姿勢を書き込む */
    @Nullable private static AbstractClientPlayer drawing;
    @Nullable private static Pose current;

    private static final PartBend[] BENDS = {new PartBend(), new PartBend(), new PartBend(), new PartBend(), new PartBend()};
    private static final Pose DRAW = new Pose();
    /** 土台の姿勢での胸。背中の物を追従させる差分の計算に使う */
    private static final Quaternionf BASE_Q = new Quaternionf();
    private static final Vector3f BASE_P = new Vector3f();
    private static final PlayerModel<?>[] SCRATCH = new PlayerModel<?>[2];
    private static final Quaternionf Q = new Quaternionf();
    private static final Vector3f V = new Vector3f();
    private static final Matrix3f M3 = new Matrix3f();

    private PlayerPoser() {}

    public static void beginFrame() {
        frame++;
        drawing = null;
        current = null;
    }

    static void clear() {
        CACHE.clear();
    }

    /** リソースの読み直しで模型が作り直された */
    public static void modelsReloaded() {
        SCRATCH[0] = SCRATCH[1] = null;
    }

    public static void begin(AbstractClientPlayer p) {
        drawing = p;
        current = null;
    }

    public static void end() {
        drawing = null;
        current = null;
    }

    /** バニラの敵を描いている間の姿勢（手の物を付けるため） */
    static void mob(Pose p) {
        current = p;
    }

    /** いま描いている相手の姿勢。手を加えていなければ null */
    @Nullable
    public static Pose current() {
        return current;
    }

    @Nullable
    public static AbstractClientPlayer drawing() {
        return drawing;
    }

    // ------------------------------------------------------------ バニラ → 骨格

    private static void read(ModelPart p, int bone, Pose out) {
        out.wrot[bone].rotationZYX(p.zRot, -p.yRot, -p.xRot);
        out.wpos[bone].set(-p.x, 24F - p.y, p.z);
    }

    /** setupAnim 直後の模型から土台の姿勢を作る。何も重ねなければ寸分違わず元の姿に戻る */
    static void base(Parts m, boolean slim, Pose p) {
        p.reset();
        p.slim = slim;
        read(m.body(), Rig.CHEST, p);
        BASE_Q.set(p.wrot[Rig.CHEST]);
        // 胴の部品は上端(y=24)が原点。腰と胸の支点へ直す
        V.set(p.wpos[Rig.CHEST]);
        BASE_Q.transform(p.wpos[Rig.CHEST].set(0, -6, 0)).add(V);
        BASE_P.set(p.wpos[Rig.CHEST]);
        p.wrot[Rig.TORSO].set(BASE_Q);
        BASE_Q.transform(p.wpos[Rig.TORSO].set(0, -12, 0)).add(V);
        p.wrot[Rig.HIPS].identity();
        p.wpos[Rig.HIPS].set(p.wpos[Rig.TORSO]);
        p.wrot[Rig.ROOT].identity();
        p.wpos[Rig.ROOT].zero();
        read(m.head(), Rig.HEAD, p);
        p.look.set(p.wrot[Rig.HEAD]);
        p.wrot[Rig.HEAD].identity();
        read(m.rightArm(), Rig.ARM_R, p);
        read(m.leftArm(), Rig.ARM_L, p);
        read(m.rightLeg(), Rig.LEG_R, p);
        read(m.leftLeg(), Rig.LEG_L, p);
        straight(p, Rig.ARM_R, Rig.FOREARM_R);
        straight(p, Rig.FOREARM_R, Rig.HAND_R);
        straight(p, Rig.HAND_R, Rig.ITEM_R);
        straight(p, Rig.ARM_L, Rig.FOREARM_L);
        straight(p, Rig.FOREARM_L, Rig.HAND_L);
        straight(p, Rig.HAND_L, Rig.ITEM_L);
        straight(p, Rig.LEG_R, Rig.SHIN_R);
        straight(p, Rig.LEG_L, Rig.SHIN_L);
        straight(p, Rig.SHIN_R, Rig.FOOT_R);
        straight(p, Rig.SHIN_L, Rig.FOOT_L);
        p.localsFromWorld();
    }

    private static void straight(Pose p, int parent, int child) {
        float[] a = Rig.pivot(parent, p.slim), b = Rig.pivot(child, p.slim);
        p.wrot[child].set(p.wrot[parent]);
        p.wrot[parent].transform(p.wpos[child].set(b[0] - a[0], b[1] - a[1], b[2] - a[2])).add(p.wpos[parent]);
    }

    // ------------------------------------------------------------ 骨格 → バニラ

    static void write(ModelPart p, Quaternionf rot, Vector3f pos, Vector3f scl) {
        p.x = -pos.x;
        p.y = 24F - pos.y;
        p.z = pos.z;
        // R = Rz·Ry·Rx の角度へ。真横(±90°)でも破綻しないように行列から解く
        M3.rotation(Q.set(-rot.x, -rot.y, rot.z, rot.w));
        float s = Mth.clamp(-M3.m02, -1F, 1F);
        p.yRot = (float) Math.asin(s);
        if (Math.abs(s) < 0.9999F) {
            p.xRot = (float) Math.atan2(M3.m12, M3.m22);
            p.zRot = (float) Math.atan2(M3.m01, M3.m00);
        } else {
            p.xRot = (float) Math.atan2(-M3.m21, M3.m11);
            p.zRot = 0F;
        }
        p.xScale = scl.x;
        p.yScale = scl.y;
        p.zScale = scl.z;
    }

    private static PartBend bend(int i, Quaternionf rel) {
        PartBend b = BENDS[i];
        b.q.set(-rel.x, -rel.y, rel.z, rel.w);
        return b;
    }

    private static void vanilla(Quaternionf q, Quaternionf out) {
        out.set(-q.x, -q.y, q.z, q.w);
    }

    /** 隣の部品の向きへ part だけ寄せる。角度は limit 度まで */
    private static void near(Quaternionf rel, float part, float limit, Quaternionf out) {
        Pose.clamp(rel, limit / part);
        vanilla(new Quaternionf().slerp(rel, part), out);
    }

    static void apply(Parts m, Pose p) {
        write(m.head(), p.wrot[Rig.HEAD], p.wpos[Rig.HEAD], p.scl[Rig.HEAD]);
        Quaternionf chest = p.wrot[Rig.CHEST];
        write(m.body(), chest, chest.transform(V.set(0, 6, 0)).add(p.wpos[Rig.CHEST]), p.scl[Rig.CHEST]);
        write(m.rightArm(), p.wrot[Rig.ARM_R], p.wpos[Rig.ARM_R], p.scl[Rig.ARM_R]);
        write(m.leftArm(), p.wrot[Rig.ARM_L], p.wpos[Rig.ARM_L], p.scl[Rig.ARM_L]);
        write(m.rightLeg(), p.wrot[Rig.LEG_R], p.wpos[Rig.LEG_R], p.scl[Rig.LEG_R]);
        write(m.leftLeg(), p.wrot[Rig.LEG_L], p.wpos[Rig.LEG_L], p.scl[Rig.LEG_L]);

        BENDS[0].set(0F, 6F, 2.2F, 2.2F);
        Quaternionf rel = chest.conjugate(new Quaternionf()).mul(p.wrot[Rig.TORSO]);
        BENDS[0].ey = 12F;
        BENDS[0].eAbove = 3F;
        BENDS[0].eBelow = 0F;
        near(p.wrot[Rig.TORSO].conjugate(new Quaternionf()).mul(p.wrot[Rig.HIPS]), 1F, 60F, BENDS[0].eq);
        set(m.body(), bend(0, rel));
        for (int h = 0; h < 2; h++) {
            float side = h == 0 ? -1F : 1F; // バニラは本人の右が -X
            PartBend b = BENDS[1 + h].set(side * (p.slim ? 0.5F : 1F), p.slim ? 3.5F : 4F, 1.6F, 1.2F);
            b.y0 = p.slim ? -0.5F : 0F;
            b.upper = p.upper[h];
            b.lower = p.lower[h];
            set(h == 0 ? m.rightArm() : m.leftArm(), bend(1 + h, p.rot[h == 0 ? Rig.FOREARM_R : Rig.FOREARM_L]));
            int leg = h == 0 ? Rig.LEG_R : Rig.LEG_L;
            PartBend l = BENDS[3 + h].set(0F, 6F, 1.7F, 1.7F);
            l.upper = p.thigh[h];
            l.lower = p.shin[h];
            l.top = 2.6F;
            near(p.wrot[leg].conjugate(rel).mul(p.wrot[Rig.HIPS]), 0.62F, 62F, l.tq);
            l.ey = 10F;
            vanilla(p.rot[Rig.FOOT_R + h], l.eq);
            set(h == 0 ? m.rightLeg() : m.leftLeg(), bend(3 + h, p.rot[h == 0 ? Rig.SHIN_R : Rig.SHIN_L]));
        }
    }

    private static void set(ModelPart p, @Nullable PartBend b) {
        ((Bendable) (Object) p).ninkai$bend(b);
    }

    private static void overlays(PlayerModel<?> m) {
        m.hat.copyFrom(m.head);
        m.leftPants.copyFrom(m.leftLeg);
        m.rightPants.copyFrom(m.rightLeg);
        m.leftSleeve.copyFrom(m.leftArm);
        m.rightSleeve.copyFrom(m.rightArm);
        m.jacket.copyFrom(m.body);
    }

    /**
     * {@link PlayerModel#setupAnim} の最初に呼ばれる。バニラは頭と胴の X/Z など一部の値を毎回は入れ直さないので、
     * 前に描いた人の姿勢が残っていれば初期姿勢へ戻してから計算させる。
     */
    public static void beforeSetup(PlayerModel<?> m) {
        if (((Bendable) (Object) m.body).ninkai$bend() == null) return;
        for (ModelPart p : new ModelPart[] {m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg}) {
            set(p, null);
            p.resetPose();
        }
        overlays(m);
    }

    private static boolean dead(LivingEntity e, Pose p) {
        return BodyMoves.use(e, BodyMoves.Look.HITO, false).dying(e, p);
    }

    /** {@link PlayerModel#setupAnim} の最後に呼ばれる */
    public static void afterSetup(PlayerModel<?> m, LivingEntity e, boolean slim) {
        if (viewArm >= 0) {
            viewArm(m, slim);
            return;
        }
        if (e != drawing || !(e instanceof AbstractClientPlayer p) || p.isSpectator()) return;
        HumanAnimator a = HumanAnimator.peek(p);
        boolean on = a != null && a.active();
        if (p.deathTime > 0 && AnimWorld.inWorld() && BodyMoves.collapses(p)) {
            base(Parts.of(m), slim, DRAW);
            if (!dead(p, DRAW)) DRAW.solve();
            apply(Parts.of(m), DRAW);
            overlays(m);
            current = DRAW;
            return;
        }
        if (p.isSleeping() || p.deathTime > 0 || !on && !(AnimWorld.inWorld() && BodyLayer.wanted(p))) return;
        base(Parts.of(m), slim, DRAW);
        if (on) a.evaluate(p, DRAW, partial());
        else HumanAnimator.plain(p, DRAW, partial());
        apply(Parts.of(m), DRAW);
        overlays(m);
        current = DRAW;
        if (AnimWorld.inWorld()) {
            Cache c = CACHE.computeIfAbsent(p, k -> new Cache());
            c.pose.copy(DRAW);
            c.frame = frame;
        }
    }

    static float partial() {
        return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
    }

    // ------------------------------------------------------------ 部品に付く物

    /** 手に持つ物: 腕の部品の座標から、肘を曲げた先の拳の座標へ。腕は手首で曲がらないが、持ち物だけは拳を軸に振れる */
    public static void toHand(PoseStack pose, HumanoidArm arm) {
        Pose p = current;
        if (p == null) return;
        int a = arm == HumanoidArm.RIGHT ? Rig.ARM_R : Rig.ARM_L, fore = a + 1, hand = a + 2, item = a + 3;
        float[] pa = Rig.pivot(a, p.slim), ph = Rig.pivot(hand, p.slim), pi = Rig.pivot(item, p.slim);
        // 腕から見た拳: 回転 rel、束縛姿勢の拳の中心が d へ動く
        Quaternionf rel = p.wrot[a].conjugate(new Quaternionf()).mul(p.wrot[hand]);
        Vector3f d = p.wrot[fore].transform(new Vector3f(0F, pi[1] - ph[1], 0F)).add(p.wpos[hand]).sub(p.wpos[a]);
        p.wrot[a].transformInverse(d);
        pose.translate(-d.x / 16F, -d.y / 16F, d.z / 16F);
        pose.mulPose(Q.set(-rel.x, -rel.y, rel.z, rel.w));
        pose.translate((pi[0] - pa[0]) / 16F, (pi[1] - pa[1]) / 16F, arm == p.lead ? -p.slide / 16F : 0F);
        if (arm == p.lead && p.swell > 1.001F) {
            // 握りの所を動かさずに
            float gx = arm == HumanoidArm.RIGHT ? -1F / 16F : 1F / 16F;
            pose.translate(gx, 10F / 16F, 0F);
            pose.scale(p.swell, p.swell, p.swell);
            pose.translate(-gx, -10F / 16F, 0F);
        }
    }

    /** 背中・肩に付く物: 土台の姿勢から胸がどれだけ動いたか（バニラの模型空間, ブロック） */
    public static boolean chestDelta(PoseStack pose) {
        Pose p = current;
        if (p == null) return false;
        Quaternionf rel = p.wrot[Rig.CHEST].mul(BASE_Q.conjugate(new Quaternionf()), new Quaternionf());
        Vector3f a = p.wpos[Rig.CHEST];
        pose.translate(-a.x / 16F, (24F - a.y) / 16F, a.z / 16F);
        pose.mulPose(new Quaternionf(-rel.x, -rel.y, rel.z, rel.w));
        pose.translate(BASE_P.x / 16F, -(24F - BASE_P.y) / 16F, -BASE_P.z / 16F);
        return true;
    }

    // ------------------------------------------------------------ 一人称の腕

    private static final PartBend VIEW = new PartBend().set(0F, 0F, 0.02F, 0.02F);
    /** 腕の付け根の部品の位置と傾き（PlayerModel#setupAnim の既定値） */
    private static final float ARM_X = 5F, ARM_LEAN = 0.1F;
    private static int viewArm = -1;

    /**
     * 本人のバニラの腕を1本描く。素通しで {@link PlayerRenderer} の一人称用の描画を呼ぶので、
     * スキンの袖の表示も、腕の見た目を変えるMOD（RenderArmEvent）もそのまま効く。
     *
     * @param pose 原点=手首、-Y=腕の先（3px先）、+Y=肘。1=1px
     */
    public static void drawViewArm(AbstractClientPlayer p, int h, PoseStack pose, MultiBufferSource buffers, int light) {
        if (!(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(p) instanceof PlayerRenderer r)) return;
        boolean slim = p.getSkin().model() == PlayerSkin.Model.SLIM;
        pose.pushPose();
        intoPart(pose, h, slim);
        viewArm = h;
        try {
            if (h == 0) r.renderRightHand(pose, buffers, light, p);
            else r.renderLeftHand(pose, buffers, light, p);
        } finally {
            viewArm = -1;
            restore(r.getModel(), h);
        }
        pose.popPose();
    }

    /** 残像・光の重ね塗り用。色を掛けて腕と袖だけを描く。@param glow {@link PartBend#glow} */
    public static void drawViewArm(AbstractClientPlayer p, int h, PoseStack pose, VertexConsumer out, int light, int color, float glow) {
        if (!(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(p) instanceof PlayerRenderer r)) return;
        boolean slim = p.getSkin().model() == PlayerSkin.Model.SLIM;
        PlayerModel<AbstractClientPlayer> m = r.getModel();
        pose.pushPose();
        intoPart(pose, h, slim);
        viewArm = h;
        viewArm(m, slim);
        viewArm = -1;
        VIEW.glow = glow;
        ModelPart arm = h == 0 ? m.rightArm : m.leftArm, sleeve = h == 0 ? m.rightSleeve : m.leftSleeve;
        arm.render(pose, out, light, OverlayTexture.NO_OVERLAY, color);
        if (p.isModelPartShown(h == 0 ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE)) {
            sleeve.visible = true;
            sleeve.render(pose, out, light, OverlayTexture.NO_OVERLAY, color);
        }
        VIEW.glow = 0F;
        restore(m, h);
        pose.popPose();
    }

    private static final PartBend KNEE = new PartBend();

    /** 一人称に見える脚を1本描く。pose は股関節が原点(px, +Y上)で脚は -Y へ伸びる。@param knee 膝の曲げ @param foot 足首の反り（度） */
    public static void drawViewLeg(AbstractClientPlayer p, int h, PoseStack pose, MultiBufferSource buffers, int light, float knee, float foot) {
        if (!(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(p) instanceof PlayerRenderer r)) return;
        PlayerModel<AbstractClientPlayer> m = r.getModel();
        ModelPart leg = h == 0 ? m.rightLeg : m.leftLeg, pants = h == 0 ? m.rightPants : m.leftPants;
        KNEE.set(0F, 6F, 1.7F, 1.7F);
        KNEE.ey = 10F;
        vanilla(new Quaternionf().rotationX(-knee * Mth.DEG_TO_RAD), KNEE.q);
        vanilla(new Quaternionf().rotationX(foot * Mth.DEG_TO_RAD), KNEE.eq);
        pose.pushPose();
        pose.scale(-16F, -16F, 16F);
        VertexConsumer out = buffers.getBuffer(net.minecraft.client.renderer.RenderType.entityTranslucent(p.getSkin().texture()));
        leg.setPos(0F, 0F, 0F);
        leg.setRotation(0F, 0F, 0F);
        leg.xScale = leg.yScale = leg.zScale = 1F;
        leg.visible = true;
        set(leg, KNEE);
        pants.copyFrom(leg);
        leg.render(pose, out, light, OverlayTexture.NO_OVERLAY);
        if (p.isModelPartShown(h == 0 ? PlayerModelPart.RIGHT_PANTS_LEG : PlayerModelPart.LEFT_PANTS_LEG)) {
            pants.visible = true;
            pants.render(pose, out, light, OverlayTexture.NO_OVERLAY);
        }
        set(leg, null);
        leg.resetPose();
        pants.copyFrom(leg);
        viewArmor(p, net.minecraft.world.entity.EquipmentSlot.LEGS, h, pose, buffers, light);
        viewArmor(p, net.minecraft.world.entity.EquipmentSlot.FEET, h, pose, buffers, light);
        pose.popPose();
        dev.kiso.ninkai.client.model.NkViewLimbs.leg(p, h, pose, buffers, light, knee, foot);
    }

    @Nullable private static net.minecraft.client.model.HumanoidArmorModel<AbstractClientPlayer> innerArmor, outerArmor;

    /** 一人称に見える脚へ、着ている脚絆と靴を重ねる（曲がりは脚と同じ） */
    private static void viewArmor(AbstractClientPlayer p, net.minecraft.world.entity.EquipmentSlot slot, int h, PoseStack pose, MultiBufferSource buffers, int light) {
        net.minecraft.world.item.ItemStack stack = p.getItemBySlot(slot);
        if (!(stack.getItem() instanceof net.minecraft.world.item.ArmorItem item) || item.getEquipmentSlot() != slot) return;
        boolean inner = slot == net.minecraft.world.entity.EquipmentSlot.LEGS;
        if (innerArmor == null) {
            var models = Minecraft.getInstance().getEntityModels();
            innerArmor = new net.minecraft.client.model.HumanoidArmorModel<>(models.bakeLayer(net.minecraft.client.model.geom.ModelLayers.PLAYER_INNER_ARMOR));
            outerArmor = new net.minecraft.client.model.HumanoidArmorModel<>(models.bakeLayer(net.minecraft.client.model.geom.ModelLayers.PLAYER_OUTER_ARMOR));
        }
        var model = inner ? innerArmor : outerArmor;
        ModelPart leg = h == 0 ? model.rightLeg : model.leftLeg;
        leg.setPos(0F, 0F, 0F);
        leg.setRotation(0F, 0F, 0F);
        leg.visible = true;
        set(leg, KNEE);
        for (net.minecraft.world.item.ArmorMaterial.Layer layer : item.getMaterial().value().layers()) {
            int color = layer.dyeable() ? net.minecraft.world.item.component.DyedItemColor.getOrDefault(stack, 0xFFA06540) : -1;
            leg.render(pose, buffers.getBuffer(net.minecraft.client.renderer.RenderType.armorCutoutNoCull(layer.texture(inner))), light, OverlayTexture.NO_OVERLAY, color | 0xFF000000);
        }
        set(leg, null);
        leg.resetPose();
    }

    /** 三人称で、いま描いている人の両腕へ光を重ねる */
    static void glowArms(PlayerModel<AbstractClientPlayer> m, PoseStack pose, VertexConsumer out, int light, int color, float glow) {
        for (int h = 0; h < 2; h++) {
            BENDS[1 + h].glow = glow;
            (h == 0 ? m.rightArm : m.leftArm).render(pose, out, light, OverlayTexture.NO_OVERLAY, color);
            (h == 0 ? m.rightSleeve : m.leftSleeve).render(pose, out, light, OverlayTexture.NO_OVERLAY, color);
            BENDS[1 + h].glow = 0F;
        }
    }

    /** 手首が原点の座標(px, +Y上) → 部品を描く直前の座標。部品自身の位置と傾きは打ち消しておく */
    private static void intoPart(PoseStack pose, int h, boolean slim) {
        float side = h == 0 ? -1F : 1F; // バニラは本人の右が -X
        pose.scale(-1F, -1F, 1F);
        pose.translate(-side * (slim ? 0.5F : 1F), -7F, 0F);
        pose.mulPose(Q.rotationZ(side * ARM_LEAN));
        pose.translate(-side * ARM_X, slim ? -2.5F : -2F, 0F);
        pose.scale(16F, 16F, 16F); // 部品の描画は1px=1/16で進む
    }

    private static void viewArm(PlayerModel<?> m, boolean slim) {
        ModelPart p = viewArm == 0 ? m.rightArm : m.leftArm;
        float side = viewArm == 0 ? -1F : 1F;
        p.setPos(side * ARM_X, slim ? 2.5F : 2F, 0F);
        p.setRotation(0F, 0F, -side * ARM_LEAN);
        p.xScale = p.yScale = p.zScale = 1F;
        p.visible = true;
        VIEW.lift = 9F;
        set(p, VIEW);
        (viewArm == 0 ? m.rightSleeve : m.leftSleeve).copyFrom(p);
    }

    private static void restore(PlayerModel<?> m, int h) {
        ModelPart p = h == 0 ? m.rightArm : m.leftArm;
        set(p, null);
        p.resetPose();
        (h == 0 ? m.rightSleeve : m.leftSleeve).copyFrom(p);
    }

    // ------------------------------------------------------------ 描いていない時の問い合わせ

    /** このフレームの姿勢。まだ描かれていなければ、専用の模型で土台から計算する */
    public static Pose pose(AbstractClientPlayer p, float partial) {
        if (drawing == p && current != null) return current;
        Cache c = CACHE.computeIfAbsent(p, k -> new Cache());
        if (c.frame == frame) return c.pose;
        boolean slim = p.getSkin().model() == PlayerSkin.Model.SLIM;
        @SuppressWarnings("unchecked")
        PlayerModel<AbstractClientPlayer> m = (PlayerModel<AbstractClientPlayer>) SCRATCH[slim ? 1 : 0];
        if (m == null) SCRATCH[slim ? 1 : 0] = m = new PlayerModel<>(Minecraft.getInstance().getEntityModels().bakeLayer(slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), slim);
        m.attackTime = p.getAttackAnim(partial);
        m.riding = p.isPassenger() && p.getVehicle() != null && p.getVehicle().shouldRiderSit();
        m.young = false;
        m.crouching = p.isCrouching();
        float body = Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot), head = Mth.rotLerp(partial, p.yHeadRotO, p.yHeadRot);
        float speed = m.riding ? 0F : Math.min(1F, p.walkAnimation.speed(partial)), at = m.riding ? 0F : p.walkAnimation.position(partial);
        m.prepareMobModel(p, at, speed, partial);
        AbstractClientPlayer keep = drawing;
        drawing = null; // 専用の模型には書き込まない（下で自分で計算する）
        m.setupAnim(p, at, speed, p.tickCount + partial, Mth.wrapDegrees(head - body), Mth.lerp(partial, p.xRotO, p.getXRot()));
        drawing = keep;
        Quaternionf bq = new Quaternionf(BASE_Q);
        Vector3f bp = new Vector3f(BASE_P);
        base(Parts.of(m), slim, c.pose);
        BASE_Q.set(bq);
        BASE_P.set(bp);
        HumanAnimator a = HumanAnimator.peek(p);
        if (p.deathTime > 0 && BodyMoves.collapses(p) && dead(p, c.pose)) {
            c.frame = frame;
            return c.pose;
        }
        if (a != null && a.active()) a.evaluate(p, c.pose, partial);
        else if (BodyLayer.wanted(p) && !p.isSleeping() && p.deathTime <= 0) HumanAnimator.plain(p, c.pose, partial);
        else c.pose.solve();
        c.frame = frame;
        return c.pose;
    }

    /** モデル空間(px) → 足元(補間済み)を原点とするワールド軸(ブロック)。バニラの描画と同じ手順（しゃがみ・泳ぎ・滑空の回転込み） */
    public static void root(AbstractClientPlayer p, float partial, Matrix4f out) {
        if (!(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(p) instanceof PlayerRenderer r)) {
            out.rotationY((180F - Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot)) * Mth.DEG_TO_RAD).scale(0.9375F / 16F);
            return;
        }
        PoseStack s = new PoseStack();
        Vec3 off = r.getRenderOffset(p, partial);
        s.translate(off.x, off.y, off.z);
        float k = p.getScale();
        s.scale(k, k, k);
        ((LivingEntityRendererInvoker) r).ninkai$setupRotations(p, s, p.tickCount + partial, Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot), partial, k);
        s.scale(-0.9375F, -0.9375F, 0.9375F);
        s.translate(0F, -1.501F, 0F);
        out.set(s.last().pose()).mul(MODEL_SPACE);
    }

    /** モデル空間(px, +Y上) → バニラの模型空間(ブロック, +Y下) */
    public static final Matrix4f MODEL_SPACE = new Matrix4f().translation(0F, 1.5F, 0F).scale(-1F / 16F, -1F / 16F, 1F / 16F);
}
