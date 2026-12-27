package dev.kiso.ninkai.client.fx.stage;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.client.fx.FxShared;
import dev.kiso.ninkai.client.fx.gl.FxShader;
import dev.kiso.ninkai.client.model.BoneSources;
import dev.kiso.ninkai.jutsu.School;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;
import org.slf4j.Logger;

/** {@link Sakuga} の描画。手の後・画面演出の前に、描き方 → カットイン → 場面転換と止め絵 の順で重ねる。失敗したら作画だけを止める */
public final class SakugaGl {
    private static final Logger LOG = LogUtils.getLogger();
    @Nullable private static FxShader face, wipe, look, koma;
    private static TextureTarget last, kept, offscreen, world, hand;
    private static boolean broken, worldReady, drawing;
    private static double clock;

    private SakugaGl() {}

    static void reload(ResourceManager rm) {
        for (FxShader s : new FxShader[] {face, wipe, look, koma}) if (s != null) s.delete();
        face = FxShader.load(rm, "fx_screen", "sakuga_men");
        wipe = FxShader.load(rm, "fx_screen", "sakuga_wipe");
        look = FxShader.load(rm, "fx_screen", "sakuga_look");
        koma = FxShader.load(rm, "fx_screen", "sakuga_koma");
        broken = false;
    }

    /** カットインの人物を描いている最中か（名札を出さない） */
    static boolean drawing() {
        return drawing;
    }

    /** 世界を描き終えた所で、奥行きを控える（輪郭線に使う。手を描く前に消されるため） */
    static void afterLevel() {
        worldReady = false;
        if (broken || Sakuga.look == null || look == null) return;
        world = fit(world, true);
        blit(main(), world, GL11C.GL_DEPTH_BUFFER_BIT);
        worldReady = true;
    }

    static void afterHand(float partial) {
        if (broken || !Sakuga.active() || !FxShared.ready()) return;
        clock += Minecraft.getInstance().getTimer().getRealtimeDeltaTicks() / 20.0;
        try {
            if (Sakuga.grab) {
                Sakuga.grab = false;
                if (last != null) {
                    // 控え始めた、その同じ瞬間に止める時は、いまの一枚を使う
                    kept = fit(kept, false);
                    blit(Sakuga.stale ? main() : last, kept, GL11C.GL_COLOR_BUFFER_BIT);
                } else {
                    Sakuga.wipe = null;
                    Sakuga.holdTicks = 0;
                }
            }
            if (Sakuga.look != null && look != null && worldReady && !FxShared.shaderPack()) look(partial);
            if (Sakuga.koma > 0 && koma != null) koma(partial);
            if (Sakuga.who != null && face != null) face(Sakuga.who, partial);
            if (wipe != null && kept != null && (Sakuga.wipe != null || Sakuga.holdTicks > 0)) wipe(partial);
            if (Sakuga.armed()) {
                last = fit(last, false);
                blit(main(), last, GL11C.GL_COLOR_BUFFER_BIT);
                Sakuga.stale = false;
            }
        } catch (RuntimeException ex) {
            LOG.error("ninkai: 作画の描画で問題が起きたため、作画だけを止めます", ex);
            broken = true;
            Sakuga.clear();
        } finally {
            main().bindWrite(true);
            FxShared.restore();
        }
    }

    // ------------------------------------------------------------ 描き方

    private static void look(float partial) {
        last = fit(last, false);
        blit(main(), last, GL11C.GL_COLOR_BUFFER_BIT);
        // 一人称の手は世界の奥行きに居ない。手の上に、向こう側の輪郭が透けないようにする
        boolean held = Minecraft.getInstance().options.getCameraType().isFirstPerson();
        if (held) {
            hand = fit(hand, true);
            blit(main(), hand, GL11C.GL_DEPTH_BUFFER_BIT);
        }
        main().bindWrite(true);
        StageGl.flat();
        GlStateManager._disableBlend();
        GlStateManager._colorMask(true, true, true, false);
        look.use();
        StageGl.tiles(look);
        StageGl.bind(3, world.getDepthTextureId());
        StageGl.bind(4, last.getColorTextureId());
        StageGl.bind(5, held ? hand.getDepthTextureId() : 0);
        size(look).set("Hand", 5).set("Held", held ? 1F : 0F).set("Depth", 3).set("SceneColor", 4).set("Mode", (float) Sakuga.look.ordinal()).set("NearFar", 0.05F, Minecraft.getInstance().gameRenderer.getDepthFar());
        rgb(look, "Ink", Sakuga.lookInk, Sakuga.lookWeight(partial));
        rgb(look, "Light", Sakuga.lookLight, (float) Math.floor(clock * 12) * 0.137F % 1F);
        StageGl.triangle();
        GlStateManager._colorMask(true, true, true, true);
    }

    // ------------------------------------------------------------ 目元

    private static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    private static void face(LivingEntity e, float partial) {
        float a = Sakuga.menAge + partial, n = Sakuga.men.ticks;
        boolean big = Sakuga.men == Sakuga.Men.KAIGAN;
        float drift = a / n;
        // 頭の骨の正面。やや下・やや横から、目の高さを狙う
        Vec3 feet = e.getPosition(partial), eyes = BoneSources.pos(e, "head", partial, 0, 3.5F, -4.2F).subtract(feet), f = BoneSources.dir(e, "head", partial, 0, 0, -1), u = BoneSources.dir(e, "head", partial, 0, 1, 0);
        double side = big ? Mth.lerp(ease(drift), 0.34, 0.10) : Mth.lerp(ease(drift), -0.36, -0.22), dist = big ? Mth.lerp(ease(drift), 1.5, 1.24) : Mth.lerp(ease(drift), 1.75, 1.6);
        Vec3 r = f.cross(u).normalize(), cam = eyes.add(f.scale(dist)).add(r.scale(side * dist)).add(u.scale(-0.10 * dist));
        double jolt = big && !FxShared.photosensitive() ? Math.exp(-Math.pow((a - 9.2) / 1.6, 2)) * 0.012 * Math.sin(a * 9) : 0;
        Vec3 at = eyes.add(u.scale((big ? 0.022 : 0.012) + jolt));
        RenderTarget m = main();
        float aspect = m.width / (float) m.height;
        Matrix4f proj = new Matrix4f().setPerspective((big ? 26F : 30F) * Mth.DEG_TO_RAD, aspect, 0.05F, 48F), view = new Matrix4f().lookAt(v(cam), v(at), v(u));
        offscreen = fit(offscreen, true);
        offscreen.setClearColor(0, 0, 0, 0);
        offscreen.clear(Minecraft.ON_OSX);
        offscreen.bindWrite(true);
        draw(e, partial, proj, view, key(f, r, u, big));

        float[] uv = new float[4];
        for (int i = 0; i < 2; i++) {
            Vec3 p = BoneSources.pos(e, "head", partial, i == 0 ? -2F : 2F, 3.5F, -4.1F).subtract(feet);
            Vector4f q = new Matrix4f(proj).mul(view).transform(new Vector4f(v(p), 1));
            uv[i * 2] = q.x / q.w * 0.5F + 0.5F;
            uv[i * 2 + 1] = q.y / q.w * 0.5F + 0.5F;
        }
        if (uv[0] > uv[2]) uv = new float[] {uv[2], uv[3], uv[0], uv[1]};
        float cx = 0.5F, cy, half, tilt, reveal, exit, dim, white, full;
        if (big) {
            cy = Mth.lerp((float) Math.pow(Mth.clamp((a - 20) / 5, 0, 1), 2), 0.61F, 0.5F);
            tilt = 0.055F * (1 - ease((a - 20) / 5));
            float slit = 0.006F + 0.016F * ease(a / 4), open = ease((a - 5) / 5), burst = (float) Math.pow(Mth.clamp((a - 20) / 5, 0, 1), 2);
            half = slit + 0.185F * open + 0.02F * drift + burst * 0.75F;
            reveal = ease(a / 4);
            exit = 0;
            full = burst;
            white = Math.max(Math.max(0, 1 - Math.abs(a - 5.5F) / 1.8F) * 0.7F, Mth.clamp((a - 23.2F) / 2F, 0, 1)) * (FxShared.photosensitive() ? 0.25F : 1);
            dim = 0.72F * ease(a / 4);
        } else {
            cy = 0.60F;
            tilt = 0.14F;
            half = 0.155F * Math.min(1.12F, ease(a / 3.2F) * 1.12F) * (1 - 0.107F * ease((a - 3) / 3)) * (1 - ease((a - n + 4) / 4));
            reveal = ease(a / 3.5F);
            exit = Mth.clamp((a - n + 4) / 4, 0, 1);
            full = 0;
            white = Math.max(0, 1 - a / 2.2F) * (FxShared.photosensitive() ? 0.2F : 0.9F);
            dim = 0.30F * Math.min(reveal, 1 - exit);
        }
        float hit = big ? 9.5F : 5F, glint = Math.max(0, 1 - Math.abs(a - hit) / (a < hit ? 1.6F : 7F));

        m.bindWrite(true);
        StageGl.flat();
        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11C.GL_SRC_ALPHA, GL11C.GL_ONE_MINUS_SRC_ALPHA, 0, 1);
        face.use();
        StageGl.tiles(face);
        StageGl.bind(3, offscreen.getColorTextureId());
        size(face).set("Face", 3).set("Band", cx, cy, half, tilt).set("Move", reveal, exit, big ? 0.02F * drift : -0.06F + 0.05F * drift, dim)
            .set("Eyes", uv).set("Lid", big ? ease((a - 8.2F) / 1.6F) : 1, motif(Sakuga.school)).set("Glint", big ? Math.max(glint, 0.42F * ease((a - 9) / 2)) : glint, (float) (clock % 600), big ? 1.0F : 0.86F, full);
        rgb(face, "Main", Sakuga.iro.main(), 1);
        rgb(face, "Bright", Sakuga.iro.bright(), white);
        rgb(face, "Dark", Sakuga.iro.dark(), big ? 1 : 0);
        StageGl.triangle();
    }

    /** 帯の後ろを走る柄 */
    private static float motif(School s) {
        return switch (s) {
            case KATON, YOTON, DOUJUTSU -> 1;
            case RAITON, FUUIN -> 2;
            case SUITON, HYOTON -> 3;
            case DOTON, EITON, SATON, MOKUTON, KUCHIYOSE, HIDEN -> 4;
            default -> 0;
        };
    }

    // ------------------------------------------------------------ 印の小窓

    /** 手元を狙う向き。右への角度, 上への角度, 距離, 手から胸への寄せ, 画角 */
    private static final float[][] KOMA = {{20, -14, 1.75F, 0.22F, 46}, {-56, 4, 1.80F, 0.30F, 46}, {34, 36, 1.85F, 0.30F, 46}, {-24, -26, 1.95F, 0.50F, 48}, {64, 10, 1.75F, 0.28F, 46}};

    private static void koma(float partial) {
        LivingEntity e = Minecraft.getInstance().player;
        if (e == null) return;
        float[] k = KOMA[Math.floorMod(Sakuga.komaIndex * 2 + Sakuga.komaSerial, KOMA.length)];
        float a = Sakuga.komaAge + partial, in = Sakuga.koma >= 1 ? 1 : Mth.clamp((Sakuga.koma + (Sakuga.komaOut ? -partial : partial) * 0.34F), 0, 1);
        Vec3 feet = e.getPosition(partial), hands = BoneSources.pos(e, "hand_r", partial, 0, 0, 0).lerp(BoneSources.pos(e, "hand_l", partial, 0, 0, 0), 0.5).subtract(feet), head = BoneSources.pos(e, "head", partial, 0, 2, 0).subtract(feet);
        Vec3 at = hands.lerp(head, k[3]);
        float yaw = (Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot) + 180 + k[0]) * Mth.DEG_TO_RAD, up = k[1] * Mth.DEG_TO_RAD, far = k[2] * (1.06F - 0.10F * Math.min(1, a / 5));
        // 体の正面に回り込んだ点から見る
        Vec3 dir = new Vec3(Mth.sin(yaw) * Mth.cos(up), Mth.sin(up), -Mth.cos(yaw) * Mth.cos(up)), cam = at.add(dir.scale(far));
        RenderTarget m = main();
        float aspect = m.width / (float) m.height;
        offscreen = fit(offscreen, true);
        offscreen.setClearColor(0, 0, 0, 0);
        offscreen.clear(Minecraft.ON_OSX);
        offscreen.bindWrite(true);
        Vec3 r = dir.cross(new Vec3(0, 1, 0)).normalize();
        draw(e, partial, new Matrix4f().setPerspective(k[4] * Mth.DEG_TO_RAD, aspect, 0.05F, 48F), new Matrix4f().lookAt(v(cam), v(at), new Vector3f(0, 1, 0)), v(dir.scale(0.6).add(0, 0.6, 0).add(r.scale(0.6)).normalize()));
        m.bindWrite(true);
        StageGl.flat();
        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11C.GL_SRC_ALPHA, GL11C.GL_ONE_MINUS_SRC_ALPHA, 0, 1);
        koma.use();
        StageGl.tiles(koma);
        StageGl.bind(3, offscreen.getColorTextureId());
        float pop = 1 + 0.10F * (float) Math.exp(-a * 0.9F), slide = 1 - ease(in), flash = Sakuga.komaIndex >= 0 && a < 3 ? (1 - a / 3) * (FxShared.photosensitive() ? 0.15F : 0.8F) : 0;
        size(koma).set("Face", 3).set("Band", 1 - Sakuga.KOMA_X / aspect + slide * 0.35F, Sakuga.KOMA_Y, 0.135F * pop, 0.265F * pop).set("Move", 0.16F, 1, (float) (clock % 600), 0.80F * pop);
        Sakuga.Iro s = Sakuga.komaIro;
        rgb(koma, "Main", s.main(), 1);
        rgb(koma, "Bright", s.bright(), flash);
        rgb(koma, "Dark", s.dark(), Mth.frac(Sakuga.komaIndex * 0.37F));
        StageGl.triangle();
    }

    /** 斜め上からの強い光。セル画のように、光と影をはっきり分ける */
    private static Vector3f key(Vec3 f, Vec3 r, Vec3 u, boolean big) {
        return v(f.scale(0.55).add(u.scale(0.55)).add(r.scale(big ? 0.75 : -0.75)).normalize());
    }

    private static void draw(LivingEntity e, float partial, Matrix4f proj, Matrix4f view, Vector3f light) {
        Minecraft mc = Minecraft.getInstance();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        buffers.endBatch();
        EntityRenderDispatcher d = mc.getEntityRenderDispatcher();
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(proj, VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.getModelViewStack().pushMatrix().set(view);
        RenderSystem.applyModelViewMatrix();
        GlStateManager._enableDepthTest();
        GlStateManager._depthFunc(GL11C.GL_LEQUAL);
        GlStateManager._depthMask(true);
        GlStateManager._colorMask(true, true, true, true);
        FogRenderer.setupNoFog();
        RenderSystem.setShaderLights(light, light);
        boolean boxes = d.shouldRenderHitBoxes(), fp = mc.options.getCameraType().isFirstPerson();
        d.setRenderHitBoxes(false);
        d.setRenderShadow(false);
        drawing = true;
        try {
            d.render(e, 0, 0, 0, Mth.rotLerp(partial, e.yRotO, e.getYRot()), partial, new PoseStack(), buffers, LightTexture.FULL_BRIGHT);
            buffers.endBatch();
        } finally {
            drawing = false;
            d.setRenderShadow(true);
            d.setRenderHitBoxes(boxes);
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            com.mojang.blaze3d.platform.Lighting.setupLevel();
        }
    }

    // ------------------------------------------------------------ 場面転換と止め絵

    private static void wipe(float partial) {
        main().bindWrite(true);
        StageGl.flat();
        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11C.GL_SRC_ALPHA, GL11C.GL_ONE_MINUS_SRC_ALPHA, 0, 1);
        wipe.use();
        StageGl.tiles(wipe);
        StageGl.bind(3, kept.getColorTextureId());
        boolean w = Sakuga.wipe != null;
        float t = w ? (Sakuga.wipeAge + partial) / Sakuga.wipeTicks : (Sakuga.holdAge + partial) / Sakuga.holdTicks;
        size(wipe).set("Prev", 3).set("Kind", w ? (float) Sakuga.wipe.ordinal() : 9F).set("Time", Mth.clamp(t, 0, 1), Sakuga.seed, w ? 0 : Sakuga.holdZoom, w ? 0 : Sakuga.holdAge + partial);
        rgb(wipe, "Tint", w ? Sakuga.wipeRgb : 0xFFFFFF, 1);
        StageGl.triangle();
    }

    // ------------------------------------------------------------ 共通

    private static RenderTarget main() {
        return Minecraft.getInstance().getMainRenderTarget();
    }

    private static Vector3f v(Vec3 p) {
        return new Vector3f((float) p.x, (float) p.y, (float) p.z);
    }

    private static FxShader size(FxShader s) {
        return s.set("ScreenSize", (float) main().width, (float) main().height);
    }

    private static void rgb(FxShader s, String n, int c, float a) {
        s.set(n, (c >> 16 & 255) / 255F, (c >> 8 & 255) / 255F, (c & 255) / 255F, a);
    }

    private static TextureTarget fit(@Nullable TextureTarget t, boolean depth) {
        RenderTarget m = main();
        if (t != null && t.width == m.width && t.height == m.height && t.isStencilEnabled() == (depth && m.isStencilEnabled())) return t;
        if (t != null) t.destroyBuffers();
        t = new TextureTarget(m.width, m.height, depth, Minecraft.ON_OSX);
        if (depth && m.isStencilEnabled()) t.enableStencil();
        t.setFilterMode(GL11C.GL_LINEAR);
        return t;
    }

    private static void blit(RenderTarget from, RenderTarget to, int what) {
        GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, from.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, to.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, from.width, from.height, 0, 0, to.width, to.height, what, GL11C.GL_NEAREST);
        main().bindWrite(true);
    }
}
