package dev.kiso.ninkai.client.mise;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.math.Axis;
import dev.kiso.ninkai.client.gui.kit.Motion;
import dev.kiso.ninkai.client.model.NkClock;
import dev.kiso.ninkai.client.model.NkDraw;
import dev.kiso.ninkai.client.model.NkEntityRenderer;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.mise.Haggle;
import dev.kiso.ninkai.mise.MiseInit;
import dev.kiso.ninkai.mise.Shounin;
import dev.kiso.ninkai.mise.Trade;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;

/**
 * 店の画面の舞台。勘定台ごしに見た店の中を、本物の立体で組む: 奥の壁・棚・品・店主・算盤・銭。単位はブロック、客の目は +Z 側。
 * 座標は {@link #project} で画面へ、{@link #across} で画面から戻せるので、棚は窓の広さに合わせて詰まる。
 */
final class Stage {
    /** 勘定台の天板 / 棚の前縁 / 壁 */
    static final float TOP = 0.82F, SHELF_Z = -1.42F, WALL_Z = -1.86F, KEEPER_Z = -0.86F;
    private static final Matrix4f PX = new Matrix4f().scale(1F / 16F);

    /** 見る場所 */
    record Eye(float x, float y, float z, float yaw, float pitch, float fov) {
        Eye mix(Eye o, float t) {
            return new Eye(Mth.lerp(t, x, o.x), Mth.lerp(t, y, o.y), Mth.lerp(t, z, o.z), Mth.lerp(t, yaw, o.yaw), Mth.lerp(t, pitch, o.pitch), Mth.lerp(t, fov, o.fov));
        }
    }

    static final Eye SHELVES = new Eye(0F, 1.90F, 3.10F, 0F, -12F, 42F), CLOTH = new Eye(0F, 2.45F, 2.20F, 0F, -40F, 42F);

    @Nullable private static Shounin puppet;

    final Trade trade;
    private final Map<String, NkModelInstance> parts = new HashMap<>();
    /** いまの目 */
    Eye eye = SHELVES;
    private float aspect = 1.78F;
    private final Matrix4f view = new Matrix4f(), clip = new Matrix4f();
    /** 仮想の画面の大きさ */
    private float vw, vh;
    float keeperX = -1.4F, abacusX = -0.35F, trayX = 0.62F, clothX = 0.15F;
    /** 算盤と銭受けは手前、品を載せる裂は奥 */
    static final float ABACUS_Z = 0.74F, TRAY_Z = 0.78F, CLOTH_Z = 0.12F, NUNO_Z = -0.03F, ABACUS = 0.66F, TRAY = 0.74F;

    // ---- 算盤
    private static final int KETA = 11;
    private final float[][] bead = new float[KETA][5], want = new float[KETA][5];
    private long shown = -1;
    private float beadWait;
    /** 値切り中の珠の場所 0..1（負なら休み）、朱の間 */
    float slide = -1F, zone = 0.5F, zoneHalf = 0.1F;

    // ---- 銭
    private final List<Coin> coins = new ArrayList<>();
    private final RandomSource random = RandomSource.create();

    Stage(Trade trade, @Nullable Shounin of) {
        this.trade = trade;
        Minecraft mc = Minecraft.getInstance();
        Shounin p = new Shounin(MiseInit.SHOUNIN.get(), mc.level);
        if (of != null) p.copyOf(of);
        p.setId(-7341);
        if (mc.player != null) p.setPos(mc.player.getX(), mc.player.getY() - 400, mc.player.getZ());
        puppet = p;
    }

    void close() {
        puppet = null;
    }

    @Nullable
    static Shounin puppet() {
        return puppet;
    }

    /** 店主に仕草をさせる */
    void act(String clip) {
        if (puppet != null && Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(puppet) instanceof KeeperRenderer r) r.instance(puppet).animator.play("player/" + clip, 1F);
    }

    // ------------------------------------------------------------ 座標

    void frame(float vw, float vh) {
        this.vw = vw;
        this.vh = vh;
        aspect = vw / vh;
        view.identity().rotateX((float) Math.toRadians(-eye.pitch)).rotateY((float) Math.toRadians(-eye.yaw)).translate(-eye.x, -eye.y, -eye.z);
        clip.identity().perspective((float) Math.toRadians(eye.fov), aspect, 0.05F, 40F).mul(view);
    }

    /** 店の中の点 → 仮想の画面。z には奥行き */
    Vector3f project(float x, float y, float z) {
        Vector4f v = clip.transform(new Vector4f(x, y, z, 1F));
        return new Vector3f((v.x / v.w * 0.5F + 0.5F) * vw, (0.5F - v.y / v.w * 0.5F) * vh, v.w);
    }

    /** 目 e から見て、画面の横位置 sx（0..1）に重なる x。高さと奥行きは決まっているとする */
    float across(Eye e, float sx, float y, float z) {
        float p = (float) Math.toRadians(e.pitch), depth = (e.z - z) * Mth.cos(p) + (y - e.y) * Mth.sin(p);
        return e.x + (sx * 2F - 1F) * depth * (float) Math.tan(Math.toRadians(e.fov) / 2) * aspect;
    }

    /** 1ブロックが画面で何単位か */
    float scale(float x, float y, float z) {
        return vh / (2F * (float) Math.tan(Math.toRadians(eye.fov) / 2) * project(x, y, z).z);
    }

    // ------------------------------------------------------------ 描く

    NkModelInstance part(String name) {
        return parts.computeIfAbsent(name, n -> {
            NkModelInstance m = new NkModelInstance("mise/" + n);
            if (n.equals("soroban")) m.animator.add(this::beads);
            return m;
        });
    }

    /** 立体の層を描く。body が品を並べる */
    void render(net.minecraft.client.gui.GuiGraphics g, float partial, float time, float dt, float mouseX, float mouseY, float shelfFrom, float shelfTo, float[] boards, Consumer<Pen> body) {
        g.flush();
        Minecraft mc = Minecraft.getInstance();
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f().perspective((float) Math.toRadians(eye.fov), aspect, 0.05F, 40F), VertexSorting.DISTANCE_TO_ORIGIN);
        Matrix4fStack mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        RenderSystem.enableDepthTest();
        RenderSystem.setShaderLights(new Vector3f(-0.38F, 0.74F, 0.62F).normalize(), new Vector3f(0.75F, 0.30F, 0.45F).normalize());
        PoseStack pose = new PoseStack();
        pose.mulPose(Axis.XP.rotationDegrees(-eye.pitch));
        pose.mulPose(Axis.YP.rotationDegrees(-eye.yaw));
        pose.translate(-eye.x, -eye.y, -eye.z);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Pen pen = new Pen(pose, buffers);
        float flick = 0.5F + 0.3F * Mth.sin(time * 7.3F) * Mth.sin(time * 2.9F);

        pen.part("kabe", 0F, 0F, WALL_Z, 0F, 13);
        for (float y : boards) pen.part("tanaita", (shelfFrom + shelfTo) / 2F, y, WALL_Z, 0F, 14);
        if (boards.length > 0) {
            pen.part("hashira", shelfFrom, 0F, WALL_Z, 0F, 13);
            pen.part("hashira", shelfTo, 0F, WALL_Z, 0F, 13);
        }
        pen.part("mado", keeperX, 1.62F, WALL_Z + 0.02F, 0F, 14);
        pose.pushPose(); // 棚の一列目に掛からないよう、横だけ詰める
        pose.translate(keeperX, 0F, KEEPER_Z);
        pose.scale(0.76F, 1F, 1F);
        pen.model(part("kazari_" + trade.id), 13);
        pose.popPose();
        pen.part("dai", 0F, TOP, 0.05F, 0F, 14);
        pen.part("andon", keeperX - 0.66F, TOP, -0.10F, 12F, 15).glow = 0.85F + 0.15F * flick;
        buffers.endBatch();
        keeper(pen, partial, time, mouseX, mouseY);
        abacus(dt);
        pose.pushPose();
        pose.translate(abacusX, TOP + 0.11F, ABACUS_Z);
        pose.mulPose(Axis.YP.rotationDegrees(5F));
        pose.mulPose(Axis.XP.rotationDegrees(TILT));
        pose.scale(ABACUS, ABACUS, ABACUS);
        pen.model(part("soroban"), 15);
        pose.popPose();
        pose.pushPose();
        pose.translate(trayX, TOP, TRAY_Z);
        pose.mulPose(Axis.YP.rotationDegrees(-5F));
        pose.scale(TRAY, TRAY, TRAY);
        pen.model(part("bon"), 15);
        pose.popPose();
        body.accept(pen);
        coins(pen, dt);
        buffers.endBatch();

        mv.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.restoreProjectionMatrix();
        Lighting.setupFor3DItems();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
    }

    private void keeper(Pen pen, float partial, float time, float mouseX, float mouseY) {
        Shounin p = puppet;
        if (p == null) return;
        p.tickCount = (int) (time * 20F) + 31;
        // 台へ正面を向き、目は客の手元（指している所）を追う。モデルの正面は -Z なので 0 度が客の方
        Vector3f head = project(keeperX, 1.55F, KEEPER_Z);
        float yaw = Mth.clamp((mouseX - head.x) / vw * -58F, -34F, 34F), pitch = Mth.clamp((mouseY - head.y) / vh * 42F, -14F, 26F);
        float body = -9F;
        p.yBodyRot = p.yBodyRotO = body;
        p.setYRot(body);
        p.yRotO = body;
        p.yHeadRotO = p.yHeadRot = Mth.lerp(0.14F, p.yHeadRot, yaw);
        p.xRotO = p.getXRot();
        p.setXRot(Mth.lerp(0.14F, p.getXRot(), pitch));
        p.xRotO = p.getXRot();
        EntityRenderDispatcher d = Minecraft.getInstance().getEntityRenderDispatcher();
        d.setRenderShadow(false);
        d.render(p, keeperX, 0D, KEEPER_Z, 0F, partial, pen.pose, pen.buffers, LightTexture.pack(15, 0));
        d.setRenderShadow(true);
        pen.buffers.endBatch();
    }

    // ------------------------------------------------------------ 算盤

    /** 珠を置く。変わった珠だけが順に動いて鳴る */
    void sum(long value) {
        if (value == shown) return;
        shown = value;
        for (int i = KETA - 1; i >= 0; i--) {
            int d = (int) (value % 10);
            value /= 10;
            want[i][0] = d >= 5 ? 1F : 0F;
            for (int j = 1; j <= 4; j++) want[i][j] = d % 5 >= j ? 1F : 0F;
        }
    }

    private void abacus(float dt) {
        beadWait -= dt;
        for (int i = KETA - 1; i >= 0; i--) for (int j = 0; j < 5; j++) {
            float w = want[i][j], b = bead[i][j];
            if (w == b) continue;
            if (b == 0F || b == 1F) { // 動き出しは一つずつ
                if (beadWait > 0F) continue;
                beadWait = 0.026F;
                Zeni.play("mise.tama", 0.34F, 0.92F + 0.035F * (KETA - i) + random.nextFloat() * 0.06F);
            }
            bead[i][j] = Motion.toward(b, w, dt / 0.055F);
        }
    }

    private void beads(NkModelInstance m, Object motion, double time, float dt) {
        for (int i = 0; i < KETA; i++) for (int j = 0; j < 5; j++) {
            float b = bead[i][j];
            if (b != 0F) m.offset(m.bone("k" + i + "_" + (j == 0 ? 5 : j)), 0F, 0F, j == 0 ? 0.5F * b : -0.98F * b);
        }
        boolean on = slide >= 0F;
        int koma = m.bone("koma"), ma = m.bone("ma");
        m.scale(ma, on ? Math.max(0.01F, zoneHalf * 16.6F) : 0.001F, on ? 1F : 0.001F, on ? 1F : 0.001F);
        m.offset(ma, on ? (zone - 0.5F) * 16.6F : 0F, 0F, 0F);
        m.offset(koma, on ? (slide - 0.5F) * 16.6F : -8.4F, 0F, 0F);
    }

    private static final float TILT = 26F;

    /** 珠の弾ける所。火花の絵を置くため */
    Vector3f komaAt() {
        float c = Mth.cos((float) Math.toRadians(TILT)), s = Mth.sin((float) Math.toRadians(TILT));
        float ly = 1.35F / 16F * ABACUS, lz = -4.3F / 16F * ABACUS;
        return project(abacusX + ((slide < 0 ? 0F : slide) - 0.5F) * 16.6F / 16F * ABACUS, TOP + 0.11F + ly * c - lz * s, ABACUS_Z + ly * s + lz * c);
    }

    // ------------------------------------------------------------ 銭

    private static final float COIN = 0.80F, RIM = COIN / 16F;

    private final class Coin {
        final boolean string, toKeeper;
        final Vector3f from, land, rest;
        final float delay, fly, roll, spin, face;
        final boolean rolls;
        float age;
        boolean rang, settled;

        Coin(boolean string, boolean toKeeper, float delay, int n) {
            this.string = string;
            this.toKeeper = toKeeper;
            this.delay = delay;
            float rx = trayX + (random.nextFloat() - 0.5F) * (string ? 0.10F : 0.42F), rz = TRAY_Z + (random.nextFloat() - 0.5F) * (string ? 0.24F : 0.26F);
            rest = new Vector3f(rx, TOP + 0.028F + (string ? 0.04F + 0.075F * (n / 3) : 0.005F * (n % 7)), rz);
            from = toKeeper ? new Vector3f(trayX + 0.1F + random.nextFloat() * 0.2F, 1.36F, 2.3F) : new Vector3f(keeperX + 0.42F, 1.12F, -0.5F);
            rolls = !string && random.nextFloat() < 0.36F;
            float a = random.nextFloat() * Mth.TWO_PI;
            land = rolls ? new Vector3f(rx + Mth.cos(a) * 0.42F, TOP + RIM, Mth.clamp(rz + Mth.sin(a) * 0.40F, 0.20F, 1.35F)) : new Vector3f(rest);
            fly = 0.30F + random.nextFloat() * 0.10F;
            roll = rolls ? 0.55F + random.nextFloat() * 0.35F : 0F;
            spin = 300F + random.nextFloat() * 500F;
            face = random.nextFloat() * 360F;
        }

        void draw(Pen pen, float dt) {
            age += dt;
            float t = age - delay;
            if (t < 0F) return;
            PoseStack pose = pen.pose;
            Vector3f p = new Vector3f();
            float tilt, turn = face, wheel = 0F; // tilt 90=立つ 0=寝る
            if (t < fly) {
                float u = t / fly;
                from.lerp(land, u, p);
                p.y += 0.34F * 4F * u * (1F - u);
                tilt = 90F + spin * t;
            } else if (t < fly + roll) {
                ring(0.5F);
                float u = (t - fly) / roll, e = 1F - (1F - u) * (1F - u);
                land.lerp(rest, e, p);
                float side = Mth.sin(u * Mth.PI) * 0.10F;
                float dx = rest.x - land.x, dz = rest.z - land.z, len = Math.max(0.01F, Mth.sqrt(dx * dx + dz * dz));
                p.x += -dz / len * side;
                p.z += dx / len * side;
                p.y = TOP + RIM * 0.98F + 0.03F * Mth.clamp((u - 0.55F) * 6F, 0F, 1F);
                turn = (float) Math.toDegrees(Math.atan2(-dz, dx)) + 34F * Mth.cos(u * Mth.PI);
                wheel = -e * len / RIM * 57.3F;
                tilt = 90F - 14F * Mth.sin(u * 9F) * u;
            } else {
                ring(1F);
                float u = Mth.clamp((t - fly - roll) / 0.42F, 0F, 1F);
                p.set(rest);
                // 縁で回りながら倒れる
                float lean = string ? 0F : (1F - u) * (1F - u) * (rolls ? 74F : 34F);
                tilt = lean;
                turn += u * (rolls ? 900F : 420F) * (2F - u);
                p.y += Mth.sin((float) Math.toRadians(lean)) * RIM;
                if (string) p.y += Math.abs(Mth.sin(u * Mth.PI * 2F)) * 0.05F * (1F - u);
                settled = u >= 1F;
            }
            if (swept > 0F) {
                float e = Motion.smooth(Motion.clamp(swept / 0.42F));
                p.z = Mth.lerp(e, p.z, toKeeper ? -0.62F : 2.5F);
                p.x = Mth.lerp(e, p.x, toKeeper ? keeperX + 0.5F : p.x);
                p.y += 0.02F + (toKeeper ? 0F : 0.25F * e);
            }
            pose.pushPose();
            pose.translate(p.x, p.y, p.z);
            pose.mulPose(Axis.YP.rotationDegrees(turn));
            pose.scale(COIN, COIN, COIN);
            if (string) {
                if (t < fly) pose.mulPose(Axis.ZP.rotationDegrees(spin * 0.4F * (fly - t)));
                pen.model(part("sashi"), 15);
            } else {
                pose.mulPose(Axis.XP.rotationDegrees(tilt - 90F));
                pose.mulPose(Axis.ZP.rotationDegrees(wheel));
                pen.model(part("zeni"), 15);
            }
            pose.popPose();
        }

        private void ring(float hard) {
            if (rang && !(hard == 1F && rolls && !settled && age - delay - fly - roll < 0.02F)) return;
            if (!rang) Zeni.play(string ? "mise.sashi" : "mise.zeni", (string ? 0.7F : 0.42F) * hard + 0.1F, 0.88F + random.nextFloat() * 0.26F);
            rang = true;
        }
    }

    private float swept, idle;

    /** 銭を台へ。toKeeper=客が払う / false=店が払う */
    void pay(int amount, boolean toKeeper) {
        if (swept > 0F) {
            coins.clear();
            swept = 0F;
        }
        idle = 0F;
        int strings = Math.min(9, amount / 100), loose = Math.min(16, amount % 100 == 0 && strings == 0 ? 1 : amount % 100), n = 0;
        for (int i = 0; i < strings; i++) coins.add(new Coin(true, toKeeper, 0.09F * n++, i));
        for (int i = 0; i < loose; i++) coins.add(new Coin(false, toKeeper, 0.05F * n++, i));
        while (coins.size() > 90) coins.removeFirst();
    }

    private void coins(Pen pen, float dt) {
        if (coins.isEmpty()) return;
        boolean all = true;
        for (Coin c : coins) {
            c.draw(pen, dt);
            all &= c.settled;
        }
        if (!all) return;
        idle += dt;
        if (idle > 1.0F) {
            if (swept == 0F) Zeni.play("mise.zeni_harau", 0.6F, 1F);
            swept += dt;
            if (swept > 0.45F) {
                coins.clear();
                swept = 0F;
                idle = 0F;
            }
        }
    }

    // ------------------------------------------------------------ 筆

    /** 舞台へ物を置く手 */
    final class Pen {
        final PoseStack pose;
        final MultiBufferSource.BufferSource buffers;

        Pen(PoseStack pose, MultiBufferSource.BufferSource buffers) {
            this.pose = pose;
            this.buffers = buffers;
        }

        NkModelInstance part(String name, float x, float y, float z, float yaw, int light) {
            NkModelInstance m = Stage.this.part(name);
            pose.pushPose();
            pose.translate(x, y, z);
            if (yaw != 0F) pose.mulPose(Axis.YP.rotationDegrees(yaw));
            model(m, light);
            pose.popPose();
            return m;
        }

        void model(NkModelInstance m, int light) {
            m.update(NkClock.now(), null, PX, 0.25F);
            NkDraw.model(m, pose.last().pose(), PX, buffers, LightTexture.pack(light, 0), OverlayTexture.NO_OVERLAY, NkDraw.Visibility.NORMAL);
        }

        /** 品を1つ。size=大きさ(ブロック)、(x,y,z)=底の真ん中 */
        void item(ItemStack stack, float x, float y, float z, float size, float yaw, float pitch, int light) {
            pose.pushPose();
            pose.translate(x, y + size / 2F, z);
            if (pitch != 0F) pose.mulPose(Axis.XP.rotationDegrees(pitch));
            pose.mulPose(Axis.YP.rotationDegrees(180F + yaw));
            pose.scale(size, size, size);
            Minecraft mc = Minecraft.getInstance();
            mc.getItemRenderer().renderStatic(stack, ItemDisplayContext.FIXED, LightTexture.pack(light, 0), OverlayTexture.NO_OVERLAY, pose, buffers, mc.level, 0);
            pose.popPose();
        }
    }
}
