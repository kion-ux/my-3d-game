package dev.kiso.ninkai.client.yasha;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.kiso.ninkai.client.fx.FxShared;
import dev.kiso.ninkai.client.fx.gl.FxShader;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;

/**
 * 果たし合いの地面。草の上に雨が薄く張り、空と立つ者を逆さに映す。岸には芒が生えて場を囲む。
 * 絵だけで、世界の地面には触らない。水は {@link Ame} の降り方に合わせて輪を広げ、止まり、逆さに縮む。
 */
public final class Mizukagami {
    private static final ResourceLocation SUSUKI = NkId.of("textures/yasha/susuki.png");
    private static final int R = 16, CLUMPS = 460;

    private record Kusa(float x, float y, float z, float yaw, float tall, float wide, float phase, int kind, float shade) {}

    private static final List<Kusa> GRASS = new ArrayList<>();
    /** 升ごとの地面の高さ。使わない升は NaN */
    private static final float[] TOP = new float[(R * 2 + 1) * (R * 2 + 1)];
    @Nullable private static FxShader shader;
    @Nullable private static TextureTarget mirror;
    @Nullable private static Vec3 home;
    private static float live, liveO, to, tone, toneO, toneTo, calm, calmO, calmTo;
    /** 映す空の色: 水平線・天頂・星 */
    private static final float[] SKY = {0.47F, 0.60F, 0.70F, 0.085F, 0.135F, 0.20F, 0}, SKY_TO = SKY.clone(), YORU = SKY.clone();
    private static Vec3 wave = Vec3.ZERO;
    private static int waveAge = 1000, age;
    private static float wavePower;
    private static boolean drawing;

    /** 水の上に立つ物。水面の内と外で、二度描かれる */
    public interface Tatsu {
        void draw(Vec3 cam, float pt, boolean flipped);
    }

    private static final List<Tatsu> STAND = new ArrayList<>();

    public static void stand(Tatsu t) {
        if (!STAND.contains(t)) STAND.add(t);
    }

    public static void unstand(Tatsu t) {
        STAND.remove(t);
    }

    private Mizukagami() {}

    static void init(IEventBus modBus) {
        modBus.addListener(RegisterClientReloadListenersEvent.class, e -> e.registerReloadListener((ResourceManagerReloadListener) rm -> {
            if (shader != null) shader.delete();
            shader = FxShader.load(rm, "yasha_kagami", "yasha_kagami");
        }));
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, e -> {
            if (home == null || drawing) return;
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS) water(e);
            else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
                Vec3 c = e.getCamera().getPosition();
                float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
                grass(c, pt, false);
                for (Tatsu t : List.copyOf(STAND)) t.draw(c, pt, false);
            }
        });
    }

    /** ここを場にする。水がにじみ出し、芒が伸びる */
    public static void open(Vec3 at) {
        if (home == null || home.distanceToSqr(at) > 1) {
            home = at;
            live = liveO = 0;
            survey(true);
        }
        to = 1;
        toneTo = 1;
    }

    /** 雨が上がった後の、暗く静かな水 */
    public static void calm() {
        toneTo = 0;
    }

    /** 波ひとつない鏡にする */
    public static void still(boolean on) {
        calmTo = on ? 1 : 0;
    }

    /** 空の色が変わったら、水も変える。stars=映る星の数 0..1 */
    public static void sky(int horizon, int zenith, float stars) {
        for (int i = 0; i < 3; i++) {
            SKY_TO[i] = (horizon >> 16 - 8 * i & 255) / 255F;
            SKY_TO[3 + i] = (zenith >> 16 - 8 * i & 255) / 255F;
        }
        SKY_TO[6] = stars;
    }

    public static void shut() {
        to = 0;
    }

    /** 映った姿を描いている間か */
    public static boolean mirroring() {
        return drawing;
    }

    /** 水面を走る輪 */
    public static void ripple(Vec3 at, float power) {
        wave = at;
        waveAge = 0;
        wavePower = power;
    }

    static void clear() {
        home = null;
        System.arraycopy(YORU, 0, SKY, 0, 7);
        System.arraycopy(YORU, 0, SKY_TO, 0, 7);
        live = liveO = to = tone = toneO = toneTo = calm = calmO = calmTo = 0;
        GRASS.clear();
        STAND.clear();
    }

    static void tick() {
        if (home == null) return;
        liveO = live;
        toneO = tone;
        calmO = calm;
        calm += Mth.clamp(calmTo - calm, -0.12F, 0.03F);
        live += Mth.clamp(to - live, -0.035F, 0.032F);
        tone += Mth.clamp(toneTo - tone, -0.02F, 0.05F);
        waveAge++;
        for (int i = 0; i < 7; i++) SKY[i] += (SKY_TO[i] - SKY[i]) * 0.045F;
        if (++age % 40 == 0) survey(false);
        if (to <= 0 && live <= 0.001F) clear();
    }

    /** 地面の形を写し取る。段差の大きい所・水の上・屋根の下には張らない */
    private static void survey(boolean plant) {
        ClientLevel l = Minecraft.getInstance().level;
        if (l == null || home == null) return;
        int hx = Mth.floor(home.x), hz = Mth.floor(home.z);
        for (int z = -R; z <= R; z++) for (int x = -R; x <= R; x++) TOP[x + R + (z + R) * (R * 2 + 1)] = ground(l, hx + x, hz + z, 2.2);
        if (!plant) return;
        GRASS.clear();
        RandomSource r = RandomSource.create(BlockPos.containing(home).asLong());
        for (int i = 0; i < CLUMPS; i++) {
            // 岸に沿って群れる。ところどころ途切れて、向こうが見える
            double a = r.nextDouble() * Mth.TWO_PI, bunch = Math.sin(a * 5 + 1.3) * 0.5 + Math.sin(a * 11 + 4) * 0.5;
            if (r.nextFloat() > 0.72 + 0.5 * bunch) continue;
            double d = 12.6 + 8.4 * Math.pow(r.nextDouble(), 1.25) + 0.9 * Math.sin(a * 7);
            double x = home.x + Math.cos(a) * d, z = home.z + Math.sin(a) * d;
            float y = ground(l, Mth.floor(x), Mth.floor(z), 6);
            if (Float.isNaN(y)) continue;
            GRASS.add(new Kusa((float) (x - home.x), (float) (y - home.y), (float) (z - home.z), r.nextFloat() * Mth.PI, 1.25F + 1.05F * r.nextFloat(), 0.95F + 0.5F * r.nextFloat(), r.nextFloat() * 6.28F, r.nextInt(2), 0.78F + 0.3F * r.nextFloat()));
        }
    }

    private static float ground(ClientLevel l, int x, int z, double range) {
        int y = Ame.top(l, x, z);
        BlockPos p = new BlockPos(x, y - 1, z);
        var s = l.getBlockState(p);
        if (Math.abs(y - home.y) > range || !s.getFluidState().isEmpty() || !s.isCollisionShapeFullBlock(l, p)) return Float.NaN;
        return y;
    }

    // ------------------------------------------------------------ 水

    private static void water(RenderLevelStageEvent e) {
        if (shader == null || Ame.weight() <= 0 && live <= 0) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 c = e.getCamera().getPosition();
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false), k = Mth.lerp(pt, liveO, live);
        if (k <= 0.003F || c.distanceTo(home) > 90) return;
        boolean reflect = !FxShared.shaderPack() && c.y > home.y + 0.05 && c.distanceTo(home) < 48;
        if (reflect) reflect(e, c, pt);

        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        int hx = Mth.floor(home.x), hz = Mth.floor(home.z), w = R * 2 + 1;
        for (int z = 0; z < w; z++) for (int x = 0; x < w; x++) {
            float y = TOP[x + z * w];
            if (Float.isNaN(y)) continue;
            float wx = hx + x - R, wz = hz + z - R;
            float a0 = shore(wx, wz, k), a1 = shore(wx, wz + 1, k), a2 = shore(wx + 1, wz + 1, k), a3 = shore(wx + 1, wz, k);
            if (a0 + a1 + a2 + a3 <= 0.02F) continue;
            float px = (float) (wx - c.x), py = (float) (y + 0.012 - c.y), pz = (float) (wz - c.z), u = wx - hx, v = wz - hz;
            b.addVertex(px, py, pz).setUv(u, v).setColor(1, 1, 1, a0);
            b.addVertex(px, py, pz + 1).setUv(u, v + 1).setColor(1, 1, 1, a1);
            b.addVertex(px + 1, py, pz + 1).setUv(u + 1, v + 1).setColor(1, 1, 1, a2);
            b.addVertex(px + 1, py, pz).setUv(u + 1, v).setColor(1, 1, 1, a3);
        }
        MeshData d = b.build();
        if (d == null) return;
        RenderTarget main = mc.getMainRenderTarget();
        main.bindWrite(true);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11C.GL_LEQUAL);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GL11C.GL_SRC_ALPHA, GL11C.GL_ONE_MINUS_SRC_ALPHA, 0, 1);
        shader.use();
        GlStateManager._activeTexture(GL13C.GL_TEXTURE0);
        GlStateManager._bindTexture(reflect && mirror != null ? mirror.getColorTextureId() : 0);
        float day = Mth.lerp(pt, toneO, tone), wv = (waveAge + pt) * 0.75F;
        shader.set("Mirror", 0).set("ViewProj", new Matrix4f(e.getProjectionMatrix()).mul(e.getModelViewMatrix())).set("ScreenSize", (float) main.width, (float) main.height)
            .set("Flow", (float) (Ame.flow(pt) % 4096), Mth.clamp(Ame.weight(), 0, 1), (age + pt) / 20F, reflect ? 1F : 0F)
            .set("Calm", 1 - Mth.lerp(pt, calmO, calm)).set("Horizon", Mth.lerp(day, 0.115F, SKY[0]), Mth.lerp(day, 0.190F, SKY[1]), Mth.lerp(day, 0.300F, SKY[2])).set("Zenith", Mth.lerp(day, 0.022F, SKY[3]), Mth.lerp(day, 0.042F, SKY[4]), Mth.lerp(day, 0.100F, SKY[5])).set("Stars", Mth.lerp(day, 0.8F, SKY[6]))
            .set("Wave", (float) (wave.x - hx), (float) (wave.z - hz), wv, wavePower * Mth.clamp(1 - wv / 17F, 0, 1));
        BufferUploader.draw(d);
        FxShared.restore();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
    }

    /** 岸までの近さ。1=場の中 0=岸の外 */
    private static float shore(float x, float z, float k) {
        double dx = x - home.x, dz = z - home.z;
        return Mth.clamp((float) ((14.2 * Mth.sqrt(k) - Math.sqrt(dx * dx + dz * dz)) / 5.0), 0, 1);
    }

    /** 水面の下から見上げた姿を、別の紙へ描く */
    private static void reflect(RenderLevelStageEvent e, Vec3 c, float pt) {
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        int w = Math.max(1, main.width / 2), h = Math.max(1, main.height / 2);
        if (mirror == null || mirror.width != w || mirror.height != h) {
            if (mirror != null) mirror.destroyBuffers();
            mirror = new TextureTarget(w, h, true, Minecraft.ON_OSX);
            mirror.setFilterMode(GL11C.GL_LINEAR);
            mirror.setClearColor(0, 0, 0, 0);
        }
        mirror.clear(Minecraft.ON_OSX);
        mirror.bindWrite(true);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        buffers.endBatch();
        EntityRenderDispatcher d = mc.getEntityRenderDispatcher();
        var stack = RenderSystem.getModelViewStack();
        // この段では、視点の向きはまだ行列に入っていない
        stack.pushMatrix().mul(e.getModelViewMatrix()).translate(0, (float) (2 * (home.y - c.y)), 0).scale(1, -1, 1);
        RenderSystem.applyModelViewMatrix();
        GL11C.glFrontFace(GL11C.GL_CW);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        boolean boxes = d.shouldRenderHitBoxes();
        d.setRenderHitBoxes(false);
        d.setRenderShadow(false);
        drawing = true;
        dev.kiso.ninkai.client.model.NkDraw.eye((float) (2 * (home.y - c.y)));
        try {
            grass(c, pt, true);
            for (Tatsu t : List.copyOf(STAND)) t.draw(c, pt, true);
            Hokuto.mirror(pt);
            for (Entity x : mc.level.entitiesForRendering()) {
                boolean who = x instanceof Yasha y && y.scene() != Yasha.Scene.BURN || x instanceof AbstractClientPlayer p && !p.isSpectator() && !(x == mc.player && mc.options.getCameraType().isFirstPerson() && !e.getCamera().isDetached());
                if (!who || x.distanceToSqr(home) > 400 || x.isInvisible()) continue;
                Vec3 at = x.getPosition(pt).subtract(c);
                d.render(x, at.x, at.y, at.z, x.getViewYRot(pt), pt, new PoseStack(), buffers, LightTexture.pack(4, 11));
            }
            buffers.endBatch();
        } finally {
            drawing = false;
            dev.kiso.ninkai.client.model.NkDraw.eye(0);
            d.setRenderShadow(true);
            d.setRenderHitBoxes(boxes);
            GL11C.glFrontFace(GL11C.GL_CCW);
            stack.popMatrix();
            RenderSystem.applyModelViewMatrix();
            main.bindWrite(true);
        }
    }

    // ------------------------------------------------------------ 芒

    private static void grass(Vec3 c, float pt, boolean flipped) {
        float k = Mth.lerp(pt, liveO, live);
        if (GRASS.isEmpty() || k <= 0.01F || c.distanceTo(home) > 80) return;
        float day = Mth.lerp(pt, toneO, tone), t = age + pt, gust = 0.55F + 0.45F * Mth.sin(t * 0.021F), sw = waveAge + pt;
        Yasha y = null;
        for (Entity x : Minecraft.getInstance().level.entitiesForRendering()) if (x instanceof Yasha q) y = q;
        Vec3 who = y == null || y.scene() == Yasha.Scene.BURN ? null : y.getPosition(pt);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, SUSUKI);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (Kusa g : GRASS) {
            double wx = home.x + g.x, wz = home.z + g.z;
            float px = (float) (wx - c.x), py = (float) (home.y + g.y - c.y), pz = (float) (wz - c.z);
            // 目の前の株は、視界をふさがない
            float near = px * px + pz * pz;
            if (!flipped && near < 7.5F) continue;
            float up = grow(Mth.clamp(k * 2.2F - 0.6F - 0.09F * g.phase, 0, 1));
            if (up <= 0.02F) continue;
            float bx = (0.20F + 0.10F * Mth.sin(t * 0.06F + g.phase + g.x * 0.25F)) * gust * g.tall, bz = 0.09F * Mth.sin(t * 0.047F + g.phase * 1.7F + g.z * 0.3F) * g.tall;
            // 夜叉が通れば分かれ、一刀が走れば伏せる
            if (who != null) {
                double dx = wx - who.x, dz = wz - who.z, d = Math.sqrt(dx * dx + dz * dz);
                if (d < 2.2) {
                    float push = (float) ((2.2 - d) / 2.2) * 1.1F;
                    bx += (float) (dx / Math.max(d, 0.1)) * push;
                    bz += (float) (dz / Math.max(d, 0.1)) * push;
                }
            }
            double vx = wx - wave.x, vz = wz - wave.z, vd = Math.max(0.5, Math.sqrt(vx * vx + vz * vz));
            float hit = (float) (sw - vd / 0.75);
            if (hit > 0 && hit < 46) {
                float push = wavePower * 0.9F * (float) (Math.exp(-hit / 11F) * Math.min(1, hit / 1.5F));
                bx += (float) (vx / vd) * push;
                bz += (float) (vz / vd) * push;
            }
            float tall = g.tall * up * (1 - 0.25F * Mth.clamp(bx * bx + bz * bz, 0, 1)), lit = g.shade * Mth.lerp(day, 0.62F, 0.92F);
            int root = rgb(0.20F * lit, 0.27F * lit, 0.27F * lit), tip = rgb(0.92F * lit, 1.02F * lit, 1.08F * lit);
            for (int q = 0; q < 2; q++) {
                float a = g.yaw + q * 1.45F, sx = Mth.cos(a) * g.wide / 2, sz = Mth.sin(a) * g.wide / 2, u0 = g.kind * 0.5F, u1 = u0 + 0.5F;
                // 二節。根はまっすぐ、先だけがしなう
                float mx = bx * 0.32F, mz = bz * 0.32F, mid = tall * 0.55F;
                int half = rgb(0.50F * lit, 0.58F * lit, 0.58F * lit);
                strip(b, px, py, pz, sx, sz, 0, 0, 0, mx, mz, mid, u0, u1, 1, 0.45F, root, half);
                strip(b, px, py, pz, sx, sz, mx, mz, mid, bx, bz, tall, u0, u1, 0.45F, 0, half, tip);
            }
        }
        MeshData d = b.build();
        if (d != null) BufferUploader.drawWithShader(d);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void strip(BufferBuilder b, float x, float y, float z, float sx, float sz, float ax, float az, float ah, float bx, float bz, float bh, float u0, float u1, float v0, float v1, int c0, int c1) {
        b.addVertex(x + ax - sx, y + ah, z + az - sz).setUv(u0, v0).setColor(c0);
        b.addVertex(x + ax + sx, y + ah, z + az + sz).setUv(u1, v0).setColor(c0);
        b.addVertex(x + bx + sx, y + bh, z + bz + sz).setUv(u1, v1).setColor(c1);
        b.addVertex(x + bx - sx, y + bh, z + bz - sz).setUv(u0, v1).setColor(c1);
    }

    private static int rgb(float r, float g, float b) {
        return 0xFF000000 | (int) (Mth.clamp(r, 0, 1) * 255) << 16 | (int) (Mth.clamp(g, 0, 1) * 255) << 8 | (int) (Mth.clamp(b, 0, 1) * 255);
    }

    /** 伸びはじめが速く、伸びきる手前でゆっくり */
    private static float grow(float t) {
        float q = 1 - t;
        return 1 - q * q * q;
    }
}
