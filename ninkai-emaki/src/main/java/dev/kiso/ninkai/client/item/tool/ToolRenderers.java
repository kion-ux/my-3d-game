package dev.kiso.ninkai.client.item.tool;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.model.NkClock;
import dev.kiso.ninkai.client.model.NkDraw;
import dev.kiso.ninkai.client.model.NkEntityRenderer;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.combat.Hands;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.item.tool.Caltrops;
import dev.kiso.ninkai.item.tool.GrappleHook;
import dev.kiso.ninkai.item.tool.PaperBomb;
import dev.kiso.ninkai.item.tool.SteelWire;
import dev.kiso.ninkai.item.tool.Throwing;
import dev.kiso.ninkai.item.tool.ThrownTool;
import dev.kiso.ninkai.item.tool.ToolEntities;
import dev.kiso.ninkai.item.tool.Windmill;
import dev.kiso.ninkai.util.NkId;
import javax.annotation.Nullable;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** 投げた物・仕掛けた物の描画。模型の +Y が上、-Z が前 */
final class ToolRenderers {
    private static final float RAD = Mth.DEG_TO_RAD;

    private ToolRenderers() {}

    static void register(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(ToolEntities.THROWN.get(), Thrown::new);
        e.registerEntityRenderer(ToolEntities.WINDMILL.get(), Wheel::new);
        e.registerEntityRenderer(ToolEntities.PAPER_BOMB.get(), Tag::new);
        e.registerEntityRenderer(ToolEntities.CALTROPS.get(), Spikes::new);
        e.registerEntityRenderer(ToolEntities.GRAPPLE.get(), Hook::new);
        e.registerEntityRenderer(ToolEntities.WIRE.get(), Wire::new);
    }

    private static boolean firstPerson(@Nullable Entity e) {
        Minecraft mc = Minecraft.getInstance();
        return e != null && e == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
    }

    private static float bodyYaw(Entity e, float partial) {
        return e instanceof LivingEntity l ? Mth.rotLerp(partial, l.yBodyRotO, l.yBodyRot) : e.getViewYRot(partial);
    }

    // ------------------------------------------------------------ クナイ・手裏剣・千本

    private static final class Thrown extends NkEntityRenderer<ThrownTool> {
        private static final ResourceLocation KUNAI = NkId.of("item/kunai"), SHURIKEN = NkId.of("item/shuriken"), SENBON = NkId.of("item/senbon"), BAKUFU = NkId.of("item/bakufu_kunai");

        Thrown(EntityRendererProvider.Context c) {
            super(c, "item/kunai", 0F);
        }

        @Override
        protected ResourceLocation modelId(ThrownTool e) {
            return switch (e.kind()) {
                case KUNAI -> KUNAI;
                case SHURIKEN -> SHURIKEN;
                case SENBON -> SENBON;
                case BAKUFU_KUNAI -> BAKUFU;
            };
        }

        @Override
        protected void setup(ThrownTool e, NkModelInstance m) {
            m.visible("extra", false);
            if (e.kind() != ThrownTool.Kind.BAKUFU_KUNAI) return;
            m.animator.add((mm, motion, time, dt) -> {
                if (e.stuck()) return;
                for (int i = 1; i <= 4; i++) mm.rotate(mm.bone("fuda_" + i), Mth.sin((float) (time % 1000) * 1.9F - i * 0.9F) * 16F, 0, 0);
            });
        }

        @Override
        protected void animate(ThrownTool e, NkModelInstance m, float partial) {
            if (e.kind() != ThrownTool.Kind.BAKUFU_KUNAI) return;
            // 燃えて短くなる札: 端の節から消える
            float burnt = e.fuse() < 0 ? 0 : 1 - (e.fuse() - partial) / ThrownTool.KUNAI_FUSE;
            m.visible("fuda_4", burnt < 0.40F);
            m.visible("fuda_3", burnt < 0.75F);
        }

        @Override
        public boolean shouldRender(ThrownTool e, Frustum f, double x, double y, double z) {
            // 自分に刺さった物は、自分の目からは見えない
            return !firstPerson(e.host()) && super.shouldRender(e, f, x, y, z);
        }

        @Override
        public Vec3 getRenderOffset(ThrownTool e, float partial) {
            Entity h = e.host();
            return h == null ? Vec3.ZERO : e.hostedPos(h.getPosition(partial), ToolRenderers.bodyYaw(h, partial)).subtract(e.getPosition(partial));
        }

        @Override
        protected void root(ThrownTool e, NkModelInstance m, float partial, Matrix4f out) {
            float yaw = e.getViewYRot(partial), pitch = e.getViewXRot(partial), age = e.tickCount + partial, quiver = 0;
            Entity h = e.host();
            if (h != null) {
                Vec3 d = e.hostedDir(ToolRenderers.bodyYaw(h, partial));
                yaw = Throwing.yaw(d);
                pitch = Throwing.pitch(d);
            }
            float shake = e.shakeTime - partial;
            if (shake > 0) quiver = Mth.sin(shake * 2.9F) * shake * 1.3F;
            boolean flying = !e.stuck(), tumbling = flying && e.getDeltaMovement().lengthSqr() < 0.3;
            int id = e.getId();
            out.rotationY((yaw + 180F + quiver * 0.4F) * RAD).rotateX((pitch + quiver) * RAD);
            if (tumbling) out.rotateX(age * 44F * RAD);
            switch (e.kind()) {
                case SHURIKEN -> {
                    out.rotateZ(((id * 37) % 50 - 25) * RAD);
                    if (flying) out.rotateY(-age * 72F * RAD).scale(1F / 16F);
                    else out.scale(1F / 16F).translate(0, 0, 3.0F).rotateY((id * 53 % 90) * RAD);
                }
                case SENBON -> out.scale(1F / 16F).translate(0, 0, 10.4F - 3.4F);
                default -> {
                    out.rotateZ((flying ? age * 9F : (id * 41) % 70 - 35) * RAD).scale(1F / 16F);
                    if (!tumbling) out.translate(0, 0, 13F - 3.6F);
                }
            }
        }
    }

    // ------------------------------------------------------------ 大風車

    private static final class Wheel extends NkEntityRenderer<Windmill> {
        Wheel(EntityRendererProvider.Context c) {
            super(c, "item/oofuusha", 0.5F);
        }

        @Override
        protected void setup(Windmill e, NkModelInstance m) {
            m.animator.add((mm, motion, time, dt) -> {
                for (int i = 1; i <= 4; i++) mm.rotate(mm.bone("blade_" + i), 0, 90F * (i - 1), 0);
            });
        }

        @Override
        protected void root(Windmill e, NkModelInstance m, float partial, Matrix4f out) {
            Vec3 v = e.getDeltaMovement();
            // 曲がる側へ傾く
            out.rotationY((Throwing.yaw(v) + 180F) * RAD).rotateX(Mth.clamp(Throwing.pitch(v), -50, 50) * 0.7F * RAD).rotateZ(-14F * RAD).rotateY(-e.age(partial) * 52F * RAD).scale(1.15F / 16F);
        }
    }

    // ------------------------------------------------------------ 爆符

    private static final class Tag extends NkEntityRenderer<PaperBomb> {
        Tag(EntityRendererProvider.Context c) {
            super(c, "item/bakufu", 0F);
        }

        @Override
        protected void animate(PaperBomb e, NkModelInstance m, float partial) {
            float burnt = e.burnt(partial);
            m.dissolveStyle = NkModelInstance.Dissolve.EMBER;
            m.dissolveSweep = 1F;
            m.dissolve = burnt * 0.72F;
        }

        @Override
        public boolean shouldRender(PaperBomb e, Frustum f, double x, double y, double z) {
            return !firstPerson(e.host()) && super.shouldRender(e, f, x, y, z);
        }

        @Override
        public Vec3 getRenderOffset(PaperBomb e, float partial) {
            Entity h = e.host();
            return h == null ? Vec3.ZERO : e.hostedPos(h.getPosition(partial), ToolRenderers.bodyYaw(h, partial)).subtract(e.getPosition(partial));
        }

        @Override
        protected void root(PaperBomb e, NkModelInstance m, float partial, Matrix4f out) {
            float age = e.tickCount + partial;
            out.identity();
            if (!e.stuck()) {
                out.rotateY((e.getViewYRot(partial) + Mth.sin(age * 0.5F) * 40F) * RAD).rotateX(age * 27F * RAD).scale(1.05F / 16F);
                return;
            }
            Vec3 n = e.normal(partial);
            float late = Math.max(0, e.burnt(partial) - 0.55F) / 0.45F;
            out.rotateY(Throwing.yaw(n) * RAD).rotateX(-Throwing.pitch(n) * RAD);
            float roll = e.roll();
            if (Math.abs(n.y) > 0.9) roll = n.y > 0 ? 180F - e.roll() : e.roll();
            out.rotateZ(roll * RAD).scale((1.05F + 0.05F * late * Mth.sin(age * 2.6F)) / 16F);
        }
    }

    // ------------------------------------------------------------ 撒菱

    private static final class Spikes extends NkEntityRenderer<Caltrops> {
        private final Matrix4f one = new Matrix4f();

        Spikes(EntityRendererProvider.Context c) {
            super(c, "item/makibishi", 0F);
        }

        @Override
        protected void setup(Caltrops e, NkModelInstance m) {
            m.visible("extra", false);
        }

        @Override
        public void render(Caltrops e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            NkModelInstance m = instance(e);
            if (m.model() == null) return;
            m.update(NkClock.now(), null, one.identity(), 0);
            Vec3 at = e.getPosition(partial);
            float open = Mth.clamp((e.tickCount + partial) / 7F, 0.15F, 1F);
            for (int i = 0; i < e.left(); i++) {
                int h = Mth.murmurHash3Mixer(e.seed() + i * 7919);
                float a = i * 2.4F + (h & 255) / 255F, r = (0.18F + 0.92F * Mth.sqrt((i + 0.5F) / Caltrops.SPIKES)) * open;
                double x = Mth.cos(a) * r, z = Mth.sin(a) * r, y = 0;
                if (e.onGround()) {
                    double g = Targets.groundY(e.level(), at.x + x, at.y, at.z + z, 1, 2);
                    if (!Double.isNaN(g)) y = g - at.y;
                } else y = ((h >> 8 & 255) / 255F - 0.5F) * 0.5F;
                one.translation((float) x, (float) y, (float) z).rotateY((h >> 16 & 1023) * 0.006F);
                if (!e.onGround()) one.rotateX((e.tickCount + partial) * 0.8F + i);
                one.scale(1.05F / 16F);
                NkDraw.model(m, pose.last().pose(), one, buffers, light, OverlayTexture.NO_OVERLAY, NkDraw.Visibility.NORMAL);
            }
        }
    }

    // ------------------------------------------------------------ 鉤縄

    private static final class Hook extends NkEntityRenderer<GrappleHook> {
        private static final int BEADS = 22;

        Hook(EntityRendererProvider.Context c) {
            super(c, "item/kagi", 0F);
        }

        @Override
        public boolean shouldRender(GrappleHook e, Frustum f, double x, double y, double z) {
            return e.shouldRender(x, y, z); // 縄は画面の外の鉤からも伸びてくる
        }

        @Override
        protected void root(GrappleHook e, NkModelInstance m, float partial, Matrix4f out) {
            out.rotationY((e.getViewYRot(partial) + 180F) * RAD).rotateX(e.getViewXRot(partial) * RAD);
            if (e.state() == GrappleHook.State.FLYING) out.rotateZ((e.tickCount + partial) * 24F * RAD);
            out.scale(1.05F / 16F);
            if (e.state() == GrappleHook.State.HOOKED) out.translate(0, 0, 5.5F);
        }

        @Override
        protected void renderExtra(GrappleHook e, NkModelInstance m, float partial, PoseStack pose, Matrix4f root, MultiBufferSource buffers, int light) {
            LivingEntity who = e.owner();
            if (who == null) return;
            Vec3 at = e.getPosition(partial);
            Vector3f knot = root.transformPosition(new Vector3f(0, 0, 0.6F));
            Vec3 a = at.add(knot.x, knot.y, knot.z), b = grip(who, e.offhand(), partial);
            double len = a.distanceTo(b);
            float age = e.tickCount + partial;
            // 飛んでいる間はうねり、掛かれば張り、戻る時はたるむ
            double sag = switch (e.state()) {
                case FLYING -> 0.05;
                case HOOKED -> 0.02 + 0.10 * Math.exp(-age * 0.05);
                case PULLING -> 0;
                case RETURNING -> 0.16;
            } * len;
            double wave = e.state() == GrappleHook.State.FLYING ? 0.16 : e.state() == GrappleHook.State.RETURNING ? 0.10 : 0;
            Vec3 dir = b.subtract(a), side = dir.cross(new Vec3(0, 1, 0));
            side = side.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : side.normalize();
            Vec3[] pts = new Vec3[BEADS + 1];
            for (int i = 0; i <= BEADS; i++) {
                double t = i / (double) BEADS, k = 4 * t * (1 - t);
                pts[i] = a.add(dir.scale(t)).add(0, -sag * k + Math.cos(t * 17 - age * 1.3) * wave * k, 0).add(side.scale(Math.sin(t * 14 - age * 1.5) * wave * k));
            }
            Cord.draw(pose, buffers, e.level(), at, pts, 0.032F, Cord.ROPE, 1.35F);
        }

        /** 縄を握る手。自分の目からなら、画面の中の手の位置を奥行きに合わせて世界へ戻す */
        private static Vec3 grip(LivingEntity who, boolean offhand, float partial) {
            boolean right = (who.getMainArm() == HumanoidArm.RIGHT) != offhand;
            if (!firstPerson(who)) {
                boolean bone = FxAnchor.bone(who, right ? "item_r" : "item_l").resolve(partial, POSE) && !POSE.view;
                return bone ? POSE.pos() : (right ? Hands.RIGHT : Hands.LEFT).of(who, partial);
            }
            Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
            // 手は視野70度で描かれる。世界の視野との比で横と縦を直す
            float k = 1F / (Math.abs(RenderSystem.getProjectionMatrix().m11()) * (float) Math.tan(35 * RAD));
            Vector3f v = new Vector3f((right ? 0.50F : -0.50F) * k, -0.42F * k, -0.78F).rotate(cam.rotation());
            return cam.getPosition().add(v.x, v.y, v.z);
        }

        private static final FxPose POSE = new FxPose();
    }

    // ------------------------------------------------------------ 鋼糸

    private static final class Wire extends EntityRenderer<SteelWire> {
        Wire(EntityRendererProvider.Context c) {
            super(c);
        }

        @Override
        public boolean shouldRender(SteelWire e, Frustum f, double x, double y, double z) {
            return e.shouldRender(x, y, z) && f.isVisible(new AABB(e.position(), e.position().add(e.span())).inflate(0.3));
        }

        @Override
        public void render(SteelWire e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            Vec3 a = e.position(), d = e.span();
            float since = e.twang(partial);
            double shake = since < 30 ? 0.09 * Math.exp(-since * 0.16) * Math.sin(since * 3.7) : 0;
            Vec3 up = Math.abs(d.normalize().y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
            int n = 12;
            Vec3[] pts = new Vec3[n + 1];
            for (int i = 0; i <= n; i++) {
                double t = i / (double) n;
                pts[i] = a.add(d.scale(t)).add(up.scale(shake * Math.sin(Math.PI * t)));
            }
            Cord.draw(pose, buffers, e.level(), a, pts, 0.008F, Cord.WIRE, 1F);
            // 両端の結び目
            Vec3 t = d.normalize();
            for (Vec3 end : new Vec3[] {a.add(t.scale(0.05)), a.add(d).subtract(t.scale(0.05))}) {
                Cord.draw(pose, buffers, e.level(), a, new Vec3[] {end.subtract(t.scale(0.05)), end.subtract(t.scale(0.02)), end.add(t.scale(0.05))}, 0.030F, Cord.WIRE, 4F);
            }
        }

        @Override
        public ResourceLocation getTextureLocation(SteelWire e) {
            return Cord.WIRE;
        }
    }
}
