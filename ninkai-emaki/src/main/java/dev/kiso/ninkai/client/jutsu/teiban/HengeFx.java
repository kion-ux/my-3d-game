package dev.kiso.ninkai.client.jutsu.teiban;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.model.NkClock;
import dev.kiso.ninkai.client.model.NkDraw;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.jutsu.pack.teiban.Henge;
import dev.kiso.ninkai.jutsu.pack.teiban.Sugata;
import dev.kiso.ninkai.util.NkId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

/**
 * 忍法・変化「狸の葉」の見た目。
 * 題: 柿の葉と狸。流れ: 葉を額へぺたり(4) → とんぼ(8〜12) → 狸の顔をした煙が「ぽん」(12) → 借り物の姿と、隠しきれない尾 → 解ける煙と、遅れて落ちる葉。
 * 見せ場: 煙に浮かぶ隈取りの目、置き物になって「ことこと」にじり寄る姿。
 */
public final class HengeFx {
    /** 和紙の白の煙 */
    private static final FxRamp SHIRO = FxRamp.stops(0F, 0x7F7768, 0.28F, 0xB7AE9B, 0.55F, 0xE2DAC6, 0.8F, 0xF7F1E3, 1F, 0xFFFDF6);
    /** 柿の葉: 焦げた縁 → 朱 → 柿色 → 日なたの黄 */
    static final FxRamp KAKI = FxRamp.stops(0F, 0x2E1608, 0.3F, 0x8A3A12, 0.55F, 0xCF6A20, 0.8F, 0xEE9E3C, 1F, 0xFBD98A);
    private static final Map<Integer, Kawari> KARI = new HashMap<>();

    private HengeFx() {}

    public static void register() {
        FxRegistry.register("ninpo/henge/happa", HengeFx::happa);
        FxRegistry.register("ninpo/henge/miushinau", HengeFx::miushinau);
        FxRegistry.register("ninpo/henge/bareta", HengeFx::bareta);
        FxRegistry.register("ninpo/henge/fuiuchi", HengeFx::fuiuchi);
        dev.kiso.ninkai.client.combat.melee.KikenAura.HIDDEN.add(who -> KARI.containsKey(who.getId()));
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut.class, e -> KARI.clear());
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RenderPlayerEvent.Pre.class, e -> {
            if (kakaeru(e.getEntity(), e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), e.getPartialTick())) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RenderLivingEvent.Pre.class, HengeFx::hito);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RenderHandEvent.class, e -> {
            if (Minecraft.getInstance().player != null && KARI.containsKey(Minecraft.getInstance().player.getId())) e.setCanceled(true);
        });
    }

    private static void hito(RenderLivingEvent.Pre<?, ?> e) {
        if (kakaeru(e.getEntity(), e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), e.getPartialTick())) e.setCanceled(true);
    }

    private static boolean kakaeru(LivingEntity who, PoseStack ps, MultiBufferSource buffers, int light, float partial) {
        Kawari k = KARI.isEmpty() ? null : KARI.get(who.getId());
        if (k == null || k.who != who) return false;
        k.egaku(ps, buffers, light, partial);
        return true;
    }

    // ------------------------------------------------------------ 姿の知らせ

    /** サーバーから: この実体の姿が替わった */
    public static void shirase(Sugata.Shirase p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getEntity(p.id()) instanceof LivingEntity who)) return;
        Sugata.Katachi was = Sugata.of(who);
        Sugata.set(who, p.katachi());
        Kawari old = KARI.remove(p.id());
        if (old != null) old.kill();
        if (p.katachi() != null) KARI.put(p.id(), FxEngine.add(new Kawari(who, p.katachi(), p.ima())));
        if (!p.ima()) return;
        Sugata.Katachi k = p.katachi() != null ? p.katachi() : was;
        float ow = who.getBbWidth(), oh = who.getBbHeight();
        FxContext c = new FxContext(new FxPayload(NkId.of("ninpo/henge/pon"), who.position(), who.getLookAngle(), Vec3.ZERO, 1, 0, who.getId(), -1, who.getRandom().nextInt(), new float[0]));
        pon(c, Math.max(ow, k == null ? 0.6F : k.w()), Math.max(oh, k == null ? 1 : k.h()), p.katachi() == null);
    }

    /** 借りた姿ひとつ。毎tick、本人の動きを写し取る */
    private static final class Kawari extends FxNode {
        final LivingEntity who;
        final Sugata.Katachi k;
        final boolean ima;
        final NkModelInstance shippo = new NkModelInstance("jutsu/tanuki_o"), happa = new NkModelInstance("jutsu/kaki_no_ha");
        @Nullable final NkModelInstance kama;
        @Nullable Entity kari;
        /** 歩いた長さ / 置き物が居ずまいを正した度合い / 尾の驚き */
        float aruki, arukiO, suwari, suwariO, odoroki, hayasa;

        Kawari(LivingEntity who, Sugata.Katachi k, boolean ima) {
            super(-1);
            this.who = who;
            this.k = k;
            this.ima = ima;
            kama = k.shurui() == Sugata.Shurui.KAMA ? new NkModelInstance("jutsu/chagama") : null;
            if (kama != null) kama.animator.add((m, motion, time, dt) -> { // 蓋がかたかた鳴り、時々ふっと浮く
                float f = Mth.clamp(hayasa * 10, 0, 1) + Math.max(0, Mth.sin(age * 0.083F) * 5 - 4);
                m.rotate(m.bone("futa"), 7 * f * Mth.sin(age * 2.1F), 0, 5 * f * Mth.sin(age * 2.7F));
                m.offset(m.bone("futa"), 0, 0.5F * f * Math.abs(Mth.sin(age * 1.9F)), 0);
            });
            if (k.type() != null) {
                kari = k.type().create(who.level());
                if (kari == null) return;
                kari.getEntityData().assignValues(k.data());
                kari.setId(-900000 - who.getId());
                kari.setSilent(true);
                if (kari instanceof LivingEntity l) for (var g : k.gear()) l.setItemSlot(g.getFirst(), g.getSecond());
                utsusu();
                kari.setOldPosAndRot();
            }
        }

        @Override
        protected void tick() {
            if (who.isRemoved() || Sugata.of(who) != k) {
                kill();
                KARI.remove(who.getId(), this);
                return;
            }
            double go = Math.sqrt(Mth.square(who.getX() - who.xo) + Mth.square(who.getZ() - who.zo));
            hayasa = (float) go;
            arukiO = aruki;
            aruki += (float) go;
            suwariO = suwari;
            suwari = go < 0.003 && who.onGround() ? Math.min(1, suwari + 0.1F) : Math.max(0, suwari - 0.34F);
            if (odoroki > 0) odoroki = Math.max(0, odoroki - 1F / 120);
            if (kari != null) utsusu();
        }

        private void utsusu() {
            kari.setOldPosAndRot();
            kari.setPos(who.position());
            kari.setYRot(who.getYRot());
            kari.setXRot(who.getXRot());
            kari.setOnGround(who.onGround());
            kari.setDeltaMovement(who.getDeltaMovement());
            kari.setPose(kari.getPose());
            kari.tickCount = who.tickCount;
            if (!(kari instanceof LivingEntity l)) return;
            l.yBodyRotO = l.yBodyRot;
            l.yBodyRot = who.yBodyRot;
            l.yHeadRotO = l.yHeadRot;
            l.yHeadRot = who.yHeadRot;
            l.walkAnimation.update(Math.min(1F, hayasa * 4F), 0.4F);
            l.hurtTime = who.hurtTime;
            l.hurtDuration = who.hurtDuration;
            if (l instanceof Mob m) m.setNoAi(false);
            if (l instanceof Chicken t) { // 羽ばたき
                t.oFlap = t.flap;
                t.oFlapSpeed = t.flapSpeed;
                t.flapSpeed = Mth.clamp(t.flapSpeed + (t.onGround() ? -1 : 4) * 0.3F, 0, 1);
                t.flap += (t.onGround() ? 0.4F : 1.8F);
            }
        }

        // ------------------------------------------------ 描く。原点は本人の足もと

        void egaku(PoseStack ps, MultiBufferSource buffers, int light, float partial) {
            float a = age + partial, body = Mth.rotLerp(partial, who.yBodyRotO, who.yBodyRot);
            // 化けた瞬間は、つぶれて、伸びて、収まる
            float t = ima ? Mth.clamp(a / 9F, 0, 1) : 1, y = t >= 1 ? 1 : 1 + 0.42F * Mth.sin(t * 13F) * (1 - t) * (1 - t) - 0.55F * (float) Math.pow(1 - t, 4);
            ps.pushPose();
            ps.scale(1 / Mth.sqrt(Math.max(y, 0.2F)), y, 1 / Mth.sqrt(Math.max(y, 0.2F)));
            float walk = Mth.lerp(partial, arukiO, aruki), sit = CoreCurve.smooth(Mth.lerp(partial, suwariO, suwari));
            Vec3 yori = Vec3.ZERO;
            if (kari != null) {
                @SuppressWarnings("unchecked") var r = (net.minecraft.client.renderer.entity.EntityRenderer<Entity>) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(kari);
                r.render(kari, Mth.rotLerp(partial, kari.yRotO, kari.getYRot()), partial, ps, buffers, light);
            } else {
                // 置き物は、角を立てて「ことこと」にじり寄る。止まれば、升目にぴたりと収まる
                float hop = Math.abs(Mth.sin(walk * 5.2F)) * (1 - sit), rock = Mth.sin(walk * 5.2F) * 11 * (1 - sit);
                if (k.shurui() == Sugata.Shurui.BLOCK && sit > 0) {
                    BlockPos p = who.blockPosition();
                    Vec3 here = who.getPosition(partial);
                    yori = new Vec3(p.getX() + 0.5 - here.x, 0, p.getZ() + 0.5 - here.z).scale(sit);
                }
                ps.pushPose();
                ps.translate(yori.x, hop * 0.07F, yori.z);
                float yaw = k.shurui() == Sugata.Shurui.BLOCK ? Mth.rotLerp(sit, 180 - body, Math.round((180 - body) / 90F) * 90F) : 180 - body;
                ps.mulPose(Axis.YP.rotationDegrees(yaw));
                ps.mulPose(Axis.ZP.rotationDegrees(rock));
                if (kama != null) moku(kama, ps, buffers, light, 0, 0, 0, 1F, 0, 0, 0);
                else block(ps, buffers, light);
                ps.popPose();
            }
            // 尻からのぞく狸の尾。歩けば揺れ、止まっていても時々ぴくりと動く
            float pyoko = CoreCurve.smooth(Mth.sin(a * 0.061F + who.getId()) * 4 - 3F), yure = Mth.sin(a * (0.16F + 0.5F * pyoko)) * (7 + 20 * pyoko + 60 * Math.min(hayasa, 0.25F));
            float ooki = Mth.clamp(k.h() * 0.52F, 0.42F, 1.15F) * (0.86F + 0.14F * pyoko) * (1 + 0.75F * CoreCurve.out(odoroki * 1.6F)), back = k.shurui() == Sugata.Shurui.IKIMONO ? k.w() * (k.h() < k.w() * 1.7F ? 0.68F : 0.24F) : k.w() * 0.44F;
            ps.pushPose();
            ps.translate(yori.x, 0, yori.z);
            ps.mulPose(Axis.YP.rotationDegrees(180 - body));
            moku(shippo, ps, buffers, light, 0, k.h() * (k.shurui() == Sugata.Shurui.IKIMONO ? k.h() < k.w() * 1.7F ? 0.50F : 0.40F : 0.20F), back, ooki, -14 + 40 * CoreCurve.smooth(odoroki * 3), yure, 0);
            // 頭の葉
            float head = k.shurui() == Sugata.Shurui.IKIMONO ? Mth.rotLerp(partial, who.yHeadRotO, who.yHeadRot) - body : 0;
            ps.mulPose(Axis.YP.rotationDegrees(-head));
            float mae = k.shurui() == Sugata.Shurui.IKIMONO && k.h() < k.w() * 1.7F ? -k.w() * 0.72F : 0;
            moku(happa, ps, buffers, light, 0.02F, k.h() * (mae < 0 ? 0.98F : 1F) + (kama != null ? 0.09F : 0) + (k.shurui() == Sugata.Shurui.IKIMONO ? 0.01F : 0), mae - 0.12F, 0.46F, 4 * Mth.sin(a * 0.11F), 24, 0);
            ps.popPose();
            ps.popPose();
        }

        private void block(PoseStack ps, MultiBufferSource buffers, int light) {
            BlockState s = k.block();
            ps.translate(-0.5, 0, -0.5);
            var br = Minecraft.getInstance().getBlockRenderer();
            if (s.getRenderShape() == RenderShape.MODEL) {
                BlockPos at = BlockPos.containing(who.getX(), who.getY() + 0.4, who.getZ());
                var model = br.getBlockModel(s);
                var data = net.neoforged.neoforge.client.model.data.ModelData.EMPTY;
                for (var type : model.getRenderTypes(s, RandomSource.create(42), data))
                    br.getModelRenderer().tesselateBlock(who.level(), model, s, at, ps, buffers.getBuffer(ItemBlockRenderTypes.getMovingBlockRenderType(s)), false, RandomSource.create(), 42L, OverlayTexture.NO_OVERLAY, data, type);
            } else br.renderSingleBlock(s, ps, buffers, light, OverlayTexture.NO_OVERLAY, net.neoforged.neoforge.client.model.data.ModelData.EMPTY, null);
        }

        private void moku(NkModelInstance m, PoseStack ps, MultiBufferSource buffers, int light, float x, float y, float z, float size, float rx, float ry, float rz) {
            if (m.model() == null) return;
            ps.pushPose();
            ps.translate(x, y, z);
            ps.mulPose(Axis.YP.rotationDegrees(ry));
            ps.mulPose(Axis.XP.rotationDegrees(rx));
            ps.mulPose(Axis.ZP.rotationDegrees(rz));
            ps.scale(size / 16F, size / 16F, size / 16F);
            Matrix4f pose = new Matrix4f(ps.last().pose());
            m.updateFrom(NkClock.now(), pose, 0.4F);
            NkDraw.model(m, ps, buffers, light, OverlayTexture.NO_OVERLAY);
            ps.popPose();
        }

        /** 本人の一人称: 額の葉の先が、視界の上の縁に垂れている */
        @Override
        protected void render(FxDraw d, float age) {
            if (!FxAnchor.firstPerson(who)) return;
            leafView(d, age, CoreCurve.back(Mth.clamp((age - 2) / 8, 0, 1)));
        }
    }

    private static final FxModel MIRU = new FxModel("jutsu/kaki_no_ha");

    private static void leafView(FxDraw d, float age, float in) {
        FxDraw o = d.anchor(new FxPose().set(true, 0, 0, -1).look(0, 0, -1));
        float yure = Mth.sin(age * 0.09F) * 3 + Mth.sin(age * 0.23F) * 1.2F;
        MIRU.draw(o.at(new Vec3(0.10, 0.62 - 0.12 * in, -0.66)).face(new Vec3(0, 0, 1)).rotX(-52 + yure).rotZ(yure), 0.56F, MIRU.plain().lit(0.8F).front());
    }

    // ------------------------------------------------------------ 葉を額へ

    private static void happa(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        FxModel ha = new FxModel("jutsu/kaki_no_ha");
        FxStyle s = ha.plain().lit(0.9F).front();
        FxAnchor te = c.bone("hand_r"), atama = c.bone("head");
        FxPose p = new FxPose(), q = new FxPose();
        c.draw(Henge.PON + 1, (d, t, age) -> {
            boolean fp = FxAnchor.firstPerson(e);
            if (age < 4 || fp && age < 5) { // 指にはさんだ葉
                if (!te.resolve(d.partial(), p)) return;
                FxDraw o = d.anchor(p);
                ha.draw(o.at(p.pos().add(p.forward().scale(fp ? 0.03 : 0.05))).face(p.forward()).rotZ(20).rotX(-20 + 30 * Mth.sin(age * 1.4F)), fp ? 0.50F : 0.62F, s);
            } else if (fp) leafView(d, age, CoreCurve.back((age - 5) / 5));
            else if (atama.resolve(d.partial(), q)) { // 額にぺたり。貼り付いた瞬間、先がしなる
                float shi = Mth.sin((age - 4) * 2.2F) * 26 * (float) Math.exp(-(age - 4) * 0.45F);
                ha.draw(d.at(q.pos()).face(q.forward()).move(0, 0.45, 0.24).rotX(68 + shi), 0.62F, s);
            }
        });
        // ぺたり: 額から散る朝露と、短い筆の線
        c.after(4, () -> {
            if (FxAnchor.firstPerson(e)) return;
            c.emit("water_droplet").ramp(FxRamp.WATER).glow(0.2F).at(atama).sphere(0.2F).outward().speed(0.05F, 0.12F).lift(0.05F).gravity(0.02F).life(8, 14).size(0.02F, 0.04F).burst(6);
            FxStyle ring = FxStyle.brushRing(0.8F, 0.14F).ramp(KAKI).glow(0.1F).lit(0.6F).front();
            c.draw(6, (d, t, age) -> {
                if (atama.resolve(d.partial(), q)) d.at(q.pos().add(q.forward().scale(0.42)).add(0, 0.28, 0)).face(q.forward()).quad(ring.brush(1, 0.1F).erode(0.2F + 0.8F * t), 0.22F + 0.35F * CoreCurve.out(t), 0.22F + 0.35F * CoreCurve.out(t));
            });
        });
    }

    // ------------------------------------------------------------ ぽん

    /** 狸の顔をした煙。@param toku 解ける時（葉が一枚、遅れて落ちる） */
    private static void pon(FxContext c, float w, float h, boolean toku) {
        Entity e = c.entity();
        boolean fp = e != null && FxAnchor.firstPerson(e);
        Vec3 foot = c.pos, mid = foot.add(0, h * 0.5, 0);
        float r = Mth.clamp(Math.max(w * 0.95F, h * 0.62F), 0.85F, 2.1F) * (toku ? 0.74F : 1.1F), mae = w * 0.75F + 0.35F; // mae: 姿の手前まで煙を出す
        if (!fp) {
            // 見ている人へ正面を向く: 頬のふくらんだ顔と、丸い耳が二つ
            FxStyle fluff = FxStyle.sprite("smoke_poof").ramp(SHIRO).matte().soft(0.2F);
            FxStyle me = FxStyle.sprite("ink_blot").ramp(FxRamp.stops(0F, 0x2A1E18, 0.6F, 0x4A382C, 1F, 0x7A6450)).glow(0).lit(0.7F).soft(0).bias(0.9F), hana = me.copy();
            float[][] lobe = {{0, 0, 1.0F, 0}, {-0.62F, -0.24F, 0.62F, 1}, {0.62F, -0.24F, 0.62F, 1}, {0, -0.52F, 0.72F, 0}, {-0.58F, 0.74F, 0.36F, 2}, {0.58F, 0.74F, 0.36F, 2}};
            float[] spin = new float[lobe.length];
            for (int i = 0; i < spin.length; i++) spin[i] = c.rand(-180, 180);
            c.draw(22, (d, t, age) -> {
                float open = CoreCurve.back(Mth.clamp(age / 3.2F, 0, 1)), loose = CoreCurve.smooth((age - 7) / 15F);
                Vec3 right = d.right(), up = d.up(), front = right.cross(up), kao = mid.add(front.scale(mae));
                for (int i = lobe.length - 1; i >= 0; i--) {
                    float[] l = lobe[i];
                    float far = 1 + 0.55F * loose, size = r * l[2] * (0.35F + 0.65F * open) * (1 + 0.35F * loose);
                    Vec3 at = kao.add(right.scale(l[0] * r * open * far)).add(up.scale((l[1] * open + 0.25F * loose) * r)).add(front.scale(l[3] == 2 ? -0.15 : 0));
                    fluff.frameAt(0.06F + 0.80F * t).heat(1.02F - 0.22F * loose - (l[3] == 0 && i == 3 ? 0.10F : 0)).erode(0.05F + 0.95F * CoreCurve.smooth((age - 5 - l[3]) / 15F));
                    d.billboard(fluff, at, size * 1.35F, spin[i]);
                }
                // 隈の濃い目もと。細い三日月に笑い、煙より先に千切れる
                float k = CoreCurve.out((age - 1) / 2F), gone = CoreCurve.smooth((age - 7) / 7F);
                if (k <= 0 || gone >= 1) return;
                float shut = age > 4 && age < 6.5F ? 0.35F : 1;
                me.frameAt(0.35F).erode(0.08F + 0.92F * gone);
                hana.frameAt(0.6F).erode(0.08F + 0.92F * gone);
                for (int s = -1; s <= 1; s += 2) {
                    Vec3 at = kao.add(right.scale(s * r * 0.36 * open)).add(up.scale(r * 0.10));
                    d.at(at).faceCamera().rotZ(s * -24).quad(me, r * 0.30F * k, r * 0.18F * k * shut);
                }
                d.billboard(hana, kao.add(up.scale(-r * 0.20)), r * 0.12F * k, 0);
            });
        } else FxScreen.flash(0xF4EEDF, 0.75F, 8);
        // 足もとへ低く広がる裾と、縁の薄い煙
        c.emit("smoke_billow").ramp(SHIRO).matte().soft(0.8F).at(foot.add(0, 0.12, 0)).ring(r * 0.4F, 0.4F).outward().speed(0.10F, 0.20F).drag(0.84F).life(16, 26).size(r * 0.30F, r * 0.62F).sizeCurve(Curve.of(0, 0.4F, 0.3F, 1, 1, 1.35F))
            .heat(Curve.of(0, 1.0F, 1, 0.75F)).erode(Curve.of(0, 0.05F, 0.4F, 0.25F, 1, 1)).rotation(-60, 60).burst(fp ? 5 : 9);
        c.emit("smoke_loop").ramp(SHIRO).matte().soft(1).at(mid).sphere(r * 0.6F).outward().speed(0.03F, 0.09F).lift(0.03F).drag(0.92F).life(22, 38).size(r * 0.35F, r * 0.7F).sizeCurve(Curve.of(0, 0.5F, 1, 1.4F)).erode(Curve.of(0, 0.35F, 0.4F, 0.5F, 1, 1)).alpha(0.55F, Curve.HOLD_FADE)
            .rotation(-180, 180).randomStart().after(4).burst(fp ? 2 : 5);
        // 柿の葉が弾けて舞う
        for (int i = 1; i <= 4; i++)
            c.emit("leaf_" + i).ramp(KAKI).matte().at(mid).sphere(r * 0.4F).outward().speed(0.10F, 0.26F).lift(0.10F).drag(0.90F).gravity(0.010F).turbulence(0.016F, 0.7F).life(34, 62).size(0.07F, 0.13F).tumble().pickFrame().erode(Curve.of(0, 0, 0.8F, 0, 1, 1)).burst(toku ? 2 : 3);
        FxStyle ring = FxStyle.brushRing(0.84F, 0.10F).ramp(SHIRO).matte();
        c.draw(9, (d, t, age) -> d.at(foot.add(0, 0.06, 0)).floor(ring.brush(1, 0.3F).erode(0.15F + 0.85F * t), r * (0.7F + 1.6F * CoreCurve.out(t)), r * (0.7F + 1.6F * CoreCurve.out(t))));
        if (toku) ochiba(c, foot, h);
    }

    /** 役目を終えた葉が、右へ左へ滑りながら落ち、地面で一度跳ねて枯れる */
    private static void ochiba(FxContext c, Vec3 foot, float h) {
        FxModel ha = new FxModel("jutsu/kaki_no_ha");
        FxStyle s = ha.plain().lit(1F);
        double y0 = foot.y + Math.max(h, 1.6F) + 0.7, yaw = c.rand(0, 360);
        double g = dev.kiso.ninkai.combat.Targets.groundY(c.level, foot.x, foot.y + 0.5, foot.z, 1, 6);
        double soko = Double.isNaN(g) ? foot.y - 3 : g;
        Vec3 dir = Vec3.directionFromRotation(0, (float) yaw);
        c.draw(6, 96, (d, t, age) -> {
            float fall = Mth.clamp(age / 58F, 0, 1);
            double sw = Math.sin(age * 0.17) * 0.55 * (1 - fall * 0.55), y = Mth.lerp(fall, y0, soko + 0.05) + (fall < 1 ? 0.14 * Math.cos(age * 0.34) * (1 - fall) : 0);
            float tilt = fall < 1 ? (float) Math.cos(age * 0.17) * 44 * (1 - fall * 0.4F) : 3;
            ha.draw(d.at(new Vec3(foot.x, y, foot.z).add(dir.scale(sw))).face(dir).rotX(tilt).rotY(age < 58 ? age * 3 : 174), 0.62F, s.erode(CoreCurve.smooth((age - 78) / 18F)));
        });
    }

    // ------------------------------------------------------------ 敵の側に見える物

    /** 獲物を見失った者の頭の上で、墨の渦がひと巻き書かれて「はて」と傾く */
    private static void miushinau(FxContext c) {
        if (!(c.targetEntity() instanceof LivingEntity e) && !(c.entity() instanceof LivingEntity)) return;
        LivingEntity who = c.targetEntity() instanceof LivingEntity x ? x : (LivingEntity) c.entity();
        FxStyle ink = FxStyle.sprite("ink_stroke_3").ramp(FxRamp.INK).glow(0).lit(0).bias(0.3F).edge(0.03F, 0.3F), kage = FxStyle.strip().ramp(SHIRO).glow(0).lit(0).bias(0.2F);
        FxPath a = new FxPath(), b = new FxPath();
        c.draw(34, (d, t, age) -> {
            float draw = CoreCurve.smooth(age / 10F), gone = CoreCurve.smooth((age - 24) / 10F), kashi = 16 * Mth.sin(age * 0.24F);
            Vec3 at = who.getPosition(d.partial()).add(0, who.getBbHeight() + 0.55, 0), right = d.right(), up = d.up();
            a.clear();
            b.clear();
            int n = 26;
            for (int i = 0; i <= n * draw; i++) {
                float u = i / (float) n, an = (u * 610 - 90 + kashi) * Mth.DEG_TO_RAD, rr = 0.30F * (1 - 0.86F * u);
                Vec3 p = at.add(right.scale(Mth.cos(an) * rr)).add(up.scale(Mth.sin(an) * rr));
                float ww = 0.052F * (0.5F + 0.7F * Mth.sin(u * 3.1F + 0.2F));
                a.add(p, ww);
                b.add(p, ww * 1.9F);
            }
            if (a.size() < 2) return;
            d.ribbon(kage.alpha(0.8F).erode(gone), b);
            d.ribbon(ink.erode(gone), a);
        });
    }

    /** 見破られた: 尾の毛が逆立つ */
    private static void bareta(FxContext c) {
        if (c.entity() == null) return;
        Kawari k = KARI.get(c.entity().getId());
        if (k != null) k.odoroki = 1;
        Vec3 back = c.entity().position().add(0, c.entity().getBbHeight() * 0.4, 0).subtract(Vec3.directionFromRotation(0, ((LivingEntity) c.entity()).yBodyRot).scale(c.entity().getBbWidth() * 0.7));
        FxStyle ke = FxStyle.sprite("ink_stroke_1").ramp(FxRamp.INK).glow(0).lit(0).bias(0.4F);
        c.draw(9, (d, t, age) -> {
            for (int i = 0; i < 7; i++) {
                float an = (i * 51.4F + 12) * Mth.DEG_TO_RAD, r0 = 0.42F + 0.35F * CoreCurve.out(t);
                Vec3 o = d.right().scale(Mth.cos(an)).add(d.up().scale(Mth.sin(an)));
                d.beam(ke.erode(0.1F + 0.9F * t * t), back.add(o.scale(r0)), back.add(o.scale(r0 + 0.34)), 0.05F);
            }
        });
        c.emit("feather").ramp(FxRamp.stops(0F, 0x2E221C, 0.5F, 0x8A5E38, 1F, 0xD0A46C)).matte().at(back).sphere(0.2F).outward().speed(0.04F, 0.12F).drag(0.9F).gravity(0.004F).life(18, 30).size(0.04F, 0.08F).tumble().burst(8);
    }

    /** 不意打ち: 葉に化けていた一太刀。大きな墨の弧を、柿の葉が追う */
    private static void fuiuchi(FxContext c) {
        Vec3 at = c.pos, dir = c.dir.multiply(1, 0, 1).lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : c.dir.multiply(1, 0, 1).normalize();
        FxStyle sumi = FxStyle.sprite("ink_stroke_4").ramp(FxRamp.stops(0F, 0x120C0A, 0.7F, 0x3A1C10, 1F, 0xC8601E)).glow(0).lit(0).bias(0.5F), shiro = FxStyle.tile("slash", "noise").uvA(1, 1).ramp(SHIRO).glow(0.35F).lit(0).edge(0.05F, 0.3F).bias(0.6F);
        float tilt = c.rand(-34, -20);
        c.draw(13, (d, t, age) -> {
            float go = CoreCurve.out(age / 3.5F), er = CoreCurve.smooth((age - 4) / 9);
            d.at(at.subtract(dir.scale(1.1))).face(dir).rotZ(tilt).slash(sumi.erode(0.05F + 0.95F * er), 1.2F, 2.5F, -96, -96 + 192 * go);
            d.at(at.subtract(dir.scale(1.1))).face(dir).rotZ(tilt).slash(shiro.erode(0.1F + 0.9F * CoreCurve.smooth((age - 2) / 7)), 1.6F, 2.1F, -90, -90 + 180 * go);
        });
        for (int i = 1; i <= 4; i++)
            c.emit("leaf_" + i).ramp(KAKI).matte().at(at).sphere(0.3F).dir(dir.add(0, 0.3, 0), 50).speed(0.18F, 0.42F).drag(0.88F).gravity(0.012F).turbulence(0.02F, 0.6F).life(24, 46).size(0.07F, 0.13F).tumble().pickFrame().erode(Curve.of(0, 0, 0.8F, 0, 1, 1)).burst(4);
        c.emit(FxStyle.spark()).ramp(KAKI).glow(0.8F).at(at).sphere(0.1F).dir(dir, 60).speed(0.3F, 0.7F).drag(0.84F).life(7, 13).size(0.03F, 0.05F).sizeCurve(Curve.SHRINK).streak(1.2F).burst(12);
        if (c.entity() != null) FxScreen.shake(0.22F, 6, at, 10);
    }
}
