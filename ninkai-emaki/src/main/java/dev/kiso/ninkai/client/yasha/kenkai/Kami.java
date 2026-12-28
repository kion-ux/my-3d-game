package dev.kiso.ninkai.client.yasha.kenkai;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.kiso.ninkai.client.yasha.Ame;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 硯海の紙の世界。地は一枚の紙、遠くは水墨の山。紙は三枚あり（白い和紙・墨に染まった紙・紺紙）、にじんで替わるか、頁のようにめくれて替わる。
 * 絵だけで、世界の地面には触らない。絵は {@code tools/yasha/ken_art.py} の一枚から取る。
 */
public final class Kami {
    private static final ResourceLocation E = NkId.of("textures/yasha/suiboku.png");
    /** 紙の種類 */
    static final int SHIRO = 0, SUMI = 1, KON = 2;
    /** 替わり方: にじむ・めくれる・はじめからそこにある */
    static final int NIJIMU = 0, MEKURU = 1, SUGU = 2;
    static final int R = 30;
    private static final int W = R * 2 + 1;
    private static final float TEN = 0.05F, HAYASA = 1.15F, MEKURI = 1.30F, MARUMI = 2.7F, TARE = 11;

    /** 一枚の紙。at から広がる（めくれる時は dir の向きへ） */
    private record Sou(int kind, Vec3 at, Vec3 dir, int how, int born) {}

    private record Ato(float x, float y, float z, float yaw, float size, int u, int v, int born, int life) {}

    /** 遠景の一枚。pic=絵の番号 */
    private record Yama(float yaw, float far, float low, float wide, float tall, int pic, int turn, boolean flip) {}

    private static final float[] TAKASA = new float[W * W], MURA = new float[(W + 1) * (W + 1)];
    private static final List<Sou> SOU = new ArrayList<>();
    private static final List<Ato> ATO = new ArrayList<>();
    private static final List<Yama> YAMA = new ArrayList<>();
    private static final float[] TONE = {1, 1, 1}, TONE_TO = {1, 1, 1};
    @Nullable private static Vec3 home;
    @Nullable private static ClientLevel level;
    private static Vec3 front = new Vec3(0, 0, 1);
    private static float fune, funeO, funeTo;
    private static int funeAt;
    private static float live, liveO, to, kei, keiO, keiTo, keiV, ten, tenO, tenTo, waO, wa, waTo;
    private static int age;
    /** 今の遠景が、どの紙のための物か（色と描き方）。替わる途中は、にじみが届いた所から替わる */
    private static int iro, iroO, iroAt = -200;
    private static boolean ready;

    private Kami() {}

    static void init() {
        if (ready) return;
        ready = true;
        clear();
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, ev -> {
            Minecraft mc = Minecraft.getInstance();
            if (home == null || mc.isPaused()) return;
            if (mc.level != level) clear();
            else tick();
        });
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, ev -> {
            if (home == null || ev.getStage() != RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS) return;
            RenderSystem.getModelViewStack().pushMatrix().set(ev.getModelViewMatrix());
            RenderSystem.applyModelViewMatrix();
            draw(ev.getCamera().getPosition(), ev.getPartialTick().getGameTimeDeltaPartialTick(false));
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
        });
    }

    // ------------------------------------------------------------ 舞台から

    /** at を真ん中に紙の世界を開く。front は、硯海から挑む者への向き */
    static void open(Vec3 at, Vec3 f) {
        if (home == null || home.distanceToSqr(at) > 1) {
            clear();
            home = at;
            level = Minecraft.getInstance().level;
            front = f.multiply(1, 0, 1).normalize();
            hakaru();
            egaku();
        }
        to = 1;
    }

    static boolean standing() {
        return home != null && to > 0;
    }

    static void shut() {
        to = 0;
        keiTo = tenTo = waTo = funeTo = 0;
        keiV = 0.03F;
    }

    static void clear() {
        home = null;
        level = null;
        live = liveO = to = kei = keiO = keiTo = ten = tenO = tenTo = wa = waO = waTo = fune = funeO = funeTo = 0;
        iro = iroO = 0;
        iroAt = -200;
        SOU.clear();
        ATO.clear();
        YAMA.clear();
        tone(1, 1, 1);
        System.arraycopy(TONE_TO, 0, TONE, 0, 3);
    }

    static void tone(float r, float g, float b) {
        TONE_TO[0] = r;
        TONE_TO[1] = g;
        TONE_TO[2] = b;
    }

    /** 紙を替える。at から how の仕方で */
    static void kami(int kind, Vec3 at, Vec3 dir, int how) {
        if (home == null || !SOU.isEmpty() && SOU.getLast().kind == kind && how != MEKURU) return;
        SOU.add(new Sou(kind, at, dir.multiply(1, 0, 1).normalize(), how, how == SUGU ? age - 200 : age));
        iroO = iro;
        iro = kind;
        iroAt = how == SUGU ? age - 200 : age;
    }

    static int kami() {
        return SOU.isEmpty() ? SHIRO : SOU.getLast().kind;
    }

    /** 遠景を描く（1）・消す（0）。ticks で描き終わる */
    static void kei(float k, int ticks) {
        keiTo = k;
        keiV = 1F / Math.max(1, ticks);
    }

    /** 天の印（落款の日・月・法輪） */
    static void ten(boolean on) {
        tenTo = on ? 1 : 0;
    }

    /** 遠い水の上に、小舟がひとつ。別れの後の、硯海の居場所 */
    static void fune(boolean on) {
        funeTo = on ? 1 : 0;
        if (on && fune <= 0) funeAt = age;
    }

    /** 小舟のある所 */
    static Vec3 funeAt() {
        if (home == null) return Vec3.ZERO;
        float yaw = (float) (Mth.atan2(-front.x, -front.z) * Mth.RAD_TO_DEG) - 24 + (age - funeAt) * 0.03F, r = yaw * Mth.DEG_TO_RAD;
        return home.add(Mth.sin(r) * 30, 0.7, Mth.cos(r) * 30);
    }

    /** 経文の行が、輪になって宙に掛かる */
    static void kyou(boolean on) {
        waTo = on ? 1 : 0;
    }

    /** 素足の墨の跡 */
    static void ashi(Vec3 p, float yaw, boolean right, int life) {
        ato(p, yaw, 0.40F, right ? 640 : 704, 896, life);
    }

    /** 墨の染み */
    static void shimi(Vec3 p, float size, float yaw, int life) {
        ato(p, yaw, size, 768 + 64 * (int) (Math.abs(yaw * 7) % 3), 896, life);
    }

    private static void ato(Vec3 p, float yaw, float size, int u, int v, int life) {
        if (home == null) return;
        if (ATO.size() > 90) ATO.removeFirst();
        ATO.add(new Ato((float) (p.x - home.x), (float) (top(p) - home.y), (float) (p.z - home.z), yaw, size, u, v, age, life));
    }

    /** その場所の、紙の面の高さ（世界の高さ） */
    static double top(Vec3 p) {
        if (home == null) return p.y;
        int x = Mth.floor(p.x) - Mth.floor(home.x) + R, z = Mth.floor(p.z) - Mth.floor(home.z) + R;
        float h = x < 0 || z < 0 || x >= W || z >= W ? Float.NaN : TAKASA[z * W + x];
        return Float.isNaN(h) ? p.y + TEN : home.y + h + TEN;
    }

    private static void hakaru() {
        ClientLevel l = level;
        int hx = Mth.floor(home.x), hz = Mth.floor(home.z);
        for (int z = 0; z < W; z++) for (int x = 0; x < W; x++) {
            int bx = hx + x - R, bz = hz + z - R, y = l == null ? 0 : Ame.top(l, bx, bz);
            BlockPos p = new BlockPos(bx, y - 1, bz);
            boolean ok = l != null && Math.abs(y - home.y) <= 4.2 && l.getBlockState(p).isCollisionShapeFullBlock(l, p);
            TAKASA[z * W + x] = ok ? (float) (y - home.y) : Float.NaN;
        }
        for (int z = 0; z <= W; z++) for (int x = 0; x <= W; x++) MURA[z * (W + 1) + x] = 0.5F * mura(x * 0.16F, z * 0.16F, 3) + 0.32F * mura(x * 0.41F, z * 0.41F, 17) + 0.18F * mura(x * 1.0F, z * 1.0F, 31);
    }

    private static float hash(int x, int z, int s) {
        return Mth.frac(Mth.sin(x * 12.9898F + z * 78.233F + s * 3.7F) * 43758.547F);
    }

    /** なめらかなむら 0..1 */
    private static float mura(float x, float z, int s) {
        int i = Mth.floor(x), j = Mth.floor(z);
        float a = x - i, b = z - j;
        a = a * a * (3 - 2 * a);
        b = b * b * (3 - 2 * b);
        return Mth.lerp(b, Mth.lerp(a, hash(i, j, s), hash(i + 1, j, s)), Mth.lerp(a, hash(i, j + 1, s), hash(i + 1, j + 1, s)));
    }

    /** 遠景の構え。挑む者の向こう正面（硯海の背）に滝の崖、左右に松の岩山と亭、奥に遠山を巡らす */
    private static void egaku() {
        float f = (float) (Mth.atan2(-front.x, -front.z) * Mth.RAD_TO_DEG);
        int[] far = {0, 7, 1, 2, 0, 7, 1, 2, 7, 1};
        for (int i = 0; i < 10; i++) YAMA.add(new Yama(f + 18 + 36 * i, 84 + 5 * (i % 3), -4, 66, 37 + 4 * (i % 2), far[i], (i * 7) % 10 * 2, i % 2 == 1));
        int[] mid = {2, 1, 7, 0, 2, 1, 7};
        for (int i = 0; i < 7; i++) YAMA.add(new Yama(f + 34 + 51.4F * i, 62 + 4 * (i % 2), -3.5F, 50, 28, mid[i], 10 + (i * 3) % 7 * 3, i % 3 == 0));
        YAMA.add(new Yama(f - 4, 46, -3, 50, 28, 3, 6, false));
        YAMA.add(new Yama(f + 62, 40, -2.5F, 38, 21.4F, 4, 14, false));
        YAMA.add(new Yama(f - 66, 42, -2.5F, 40, 22.5F, 6, 18, true));
        YAMA.add(new Yama(f + 122, 38, -2, 34, 19, 5, 22, false));
        YAMA.add(new Yama(f - 128, 38, -2, 34, 19, 5, 26, true));
        YAMA.add(new Yama(f + 180, 44, -3, 42, 23.6F, 4, 30, true));
        YAMA.sort((a, b) -> Float.compare(b.far, a.far));
    }

    // ------------------------------------------------------------ 進む

    static void tick() {
        if (home == null) return;
        age++;
        liveO = live;
        live += Mth.clamp(to - live, -0.024F, 0.10F);
        keiO = kei;
        kei += Mth.clamp(keiTo - kei, -keiV, keiV);
        tenO = ten;
        ten += Mth.clamp(tenTo - ten, -0.03F, 0.03F);
        funeO = fune;
        fune += Mth.clamp(funeTo - fune, -0.03F, 0.025F);
        waO = wa;
        wa += Mth.clamp(waTo - wa, -0.03F, 0.02F);
        for (int i = 0; i < 3; i++) TONE[i] += (TONE_TO[i] - TONE[i]) * 0.07F;
        ATO.removeIf(a -> age - a.born > a.life);
        while (SOU.size() > 1 && done(SOU.get(1))) SOU.removeFirst();
        if (to <= 0 && live <= 0.001F) clear();
    }

    private static boolean done(Sou s) {
        return s.how == SUGU || age - s.born > (s.how == MEKURU ? (R * 2 + 8) / MEKURI + 12 : (R * 1.5F + 14) / HAYASA);
    }

    /** その頂点に、この紙がどれだけ来ているか 0..1 */
    private static float kita(Sou s, float x, float z, float t, float n) {
        if (s.how == SUGU) return 1;
        float a = t - s.born, dx = (float) (x + home.x - s.at.x), dz = (float) (z + home.z - s.at.z);
        if (s.how == MEKURU) return Mth.clamp((sen(a) - (dx * (float) s.dir.x + dz * (float) s.dir.z)) / 0.6F, 0, 1);
        // にじみは、はじめ速く、むらになって走る
        float d = Mth.sqrt(dx * dx + dz * dz), f = a * HAYASA * (1.25F - 0.25F * Math.min(1, a / 30)) + 7.5F * (n - 0.5F) * Math.min(1, a / 8);
        return Mth.clamp((f - d) / 1.3F, 0, 1);
    }

    /** めくれの線 */
    private static float sen(float a) {
        return -R - 3 + a * MEKURI;
    }

    // ------------------------------------------------------------ 描く

    private static float ox, oy, oz;
    private static BufferBuilder b;

    private static int rgba(float r, float g, float bl, float a) {
        return Mth.clamp((int) (a * 255), 0, 255) << 24 | Mth.clamp((int) (r * 255), 0, 255) << 16 | Mth.clamp((int) (g * 255), 0, 255) << 8 | Mth.clamp((int) (bl * 255), 0, 255);
    }

    private static void v(double x, double y, double z, float u, float w, int c) {
        b.addVertex((float) (ox + x), (float) (oy + y), (float) (oz + z)).setUv(u / 1024F, w / 1024F).setColor(c);
    }

    private static void begin() {
        b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
    }

    private static void end() {
        MeshData m = b.build();
        if (m != null) BufferUploader.drawWithShader(m);
        b = null;
    }

    private static void draw(Vec3 c, float pt) {
        float k = Mth.lerp(pt, liveO, live), t = age + pt;
        if (k <= 0.004F || c.distanceTo(home) > 120) return;
        ox = (float) (home.x - c.x);
        oy = (float) (home.y - c.y);
        oz = (float) (home.z - c.z);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, E);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        // 遠くから順に。奥行きは書かない
        RenderSystem.depthMask(false);
        begin();
        tentai(Mth.lerp(pt, tenO, ten), t);
        float ke = Mth.lerp(pt, keiO, kei);
        kasumi(k, t);
        if (ke > 0.002F) for (Yama y : YAMA) yama(y, ke, t);
        if (ke > 0.002F) kumo(ke, t);
        float fu = Mth.lerp(pt, funeO, fune);
        if (fu > 0.002F) fune(fu, t);
        float q = Mth.lerp(pt, waO, wa);
        if (q > 0.003F) kyoumon(q, t);
        end();
        RenderSystem.depthMask(true);
        begin();
        for (int i = 0; i < SOU.size(); i++) yuka(SOU.get(i), i, k, t);
        end();
        RenderSystem.depthMask(false);
        begin();
        for (Ato a : ATO) ato(a, k, t);
        end();
        RenderSystem.depthMask(true);
        begin();
        for (Sou s : SOU) if (s.how == MEKURU) mekuri(s, k, t);
        end();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    // ---- 地の紙

    private static final float[] SHADE = {1, 0.86F, 0.80F, 0.92F, 0.76F};

    private static void yuka(Sou s, int i, float k, float t) {
        int hx = Mth.floor(home.x), hz = Mth.floor(home.z);
        float fx = (float) (hx - home.x), fz = (float) (hz - home.z), lift = TEN + 0.006F * i;
        for (int z = 0; z < W; z++) for (int x = 0; x < W; x++) {
            float h = TAKASA[z * W + x];
            if (Float.isNaN(h)) continue;
            float px = fx + x - R, pz = fz + z - R;
            int c0 = iro(s, x, z, px, pz, k, t), c1 = iro(s, x + 1, z, px + 1, pz, k, t), c2 = iro(s, x + 1, z + 1, px + 1, pz + 1, k, t), c3 = iro(s, x, z + 1, px, pz + 1, k, t);
            if (((c0 | c1 | c2 | c3) & 0xFF000000) == 0) continue;
            float u = 128 * s.kind + 32 * Math.floorMod(hx + x, 4), w = 32 * Math.floorMod(hz + z, 4), y = h + lift;
            v(px, y, pz, u, w, c0);
            v(px + 1, y, pz, u + 32, w, c1);
            v(px + 1, y, pz + 1, u + 32, w + 32, c2);
            v(px, y, pz + 1, u, w + 32, c3);
            // 段差は、折られた紙。角に墨の線を一本引く
            for (int e = 0; e < 4; e++) {
                int nx = x + (e == 0 ? 1 : e == 1 ? -1 : 0), nz = z + (e == 2 ? 1 : e == 3 ? -1 : 0);
                if (nx < 0 || nz < 0 || nx >= W || nz >= W) continue;
                float q = TAKASA[nz * W + nx], low = Float.isNaN(q) ? h - 1 : q;
                if (low > h - 0.05F) continue;
                float ax = px + (e == 0 ? 1.004F : e == 1 ? -0.004F : 0), az = pz + (e == 2 ? 1.004F : e == 3 ? -0.004F : 0), bx = ax + (e >= 2 ? 1 : 0), bz = az + (e < 2 ? 1 : 0);
                int ca = e == 0 ? c1 : e == 2 ? c3 : c0, cb = e == 0 ? c2 : e == 1 ? c3 : e == 2 ? c2 : c1, m = shade(ca, SHADE[e + 1]), n = shade(cb, SHADE[e + 1]);
                float d = Math.min(1, y - low) * 32;
                for (float yy = y; yy > low + 0.02F; yy -= 1) {
                    float l = Math.max(low, yy - 1);
                    v(ax, yy, az, u, w, m);
                    v(bx, yy, bz, u + 32, w, n);
                    v(bx, l, bz, u + 32, w + d, n);
                    v(ax, l, az, u, w + d, m);
                }
                float ix = e == 0 ? -0.07F : e == 1 ? 0.07F : 0, iz = e == 2 ? -0.07F : e == 3 ? 0.07F : 0;
                int f = s.kind == SHIRO ? shade(ca, 0.30F) : s.kind == SUMI ? shade(ca, 1.9F) : (ca & 0xFF000000) | 0xC89A3C;
                v(ax, y + 0.003F, az, 840, 120, f);
                v(bx, y + 0.003F, bz, 840, 120, f);
                v(bx + ix, y + 0.003F, bz + iz, 840, 120, f);
                v(ax + ix, y + 0.003F, az + iz, 840, 120, f);
            }
        }
    }

    private static int shade(int c, float k) {
        return c & 0xFF000000 | Math.min(255, (int) ((c >> 16 & 255) * k)) << 16 | Math.min(255, (int) ((c >> 8 & 255) * k)) << 8 | Math.min(255, (int) ((c & 255) * k));
    }

    /** 紙の一点の色と濃さ。にじみの際は墨が溜まって濃い */
    private static int iro(Sou s, int x, int z, float px, float pz, float k, float t) {
        float n = MURA[z * (W + 1) + x], d = Mth.sqrt(px * px + pz * pz), rim = Mth.clamp((R - 1.5F - d) / 6F + (n - 0.5F) * 1.4F, 0, 1), a = kita(s, px, pz, t, n);
        a *= rim * Mth.clamp(k * 2.4F - 1.4F * n * (1 - k), 0, 1);
        if (a <= 0.004F) return 0;
        float wash = s.kind == SHIRO ? 1.03F - 0.20F * n * Mth.clamp(d / 24, 0.25F, 1) : s.kind == SUMI ? 0.86F + 0.75F * n : 0.86F + 0.40F * n, e = s.how == NIJIMU ? 1 - 0.75F * (1 - a) * (s.kind == SUMI ? 1 : 0.35F) : 1;
        return rgba(TONE[0] * wash * e, TONE[1] * wash * e, TONE[2] * wash * e, a);
    }

    private static void ato(Ato a, float k, float t) {
        float q = t - a.born, al = k * Math.min(1, q / 3F) * Mth.clamp((a.life - q) / 40F, 0, 1), s = a.size, r = a.yaw * Mth.DEG_TO_RAD, si = Mth.sin(r) * s, co = Mth.cos(r) * s, y = a.y + 0.016F;
        int c = rgba(1, 1, 1, al * 0.9F);
        // 絵の上が爪先。+Z が yaw 0
        v(a.x + co + si * -1, y, a.z + si + co, a.u + 0.5F, a.v + 0.5F, c);
        v(a.x - co - si, y, a.z - si + co, a.u + 63.5F, a.v + 0.5F, c);
        v(a.x - co + si, y, a.z - si - co, a.u + 63.5F, a.v + 63.5F, c);
        v(a.x + co + si, y, a.z + si - co, a.u + 0.5F, a.v + 63.5F, c);
    }

    /** めくれていく頁。立ち上がって丸まり、頭の上を越えて前へ倒れる */
    private static void mekuri(Sou s, float k, float t) {
        float a = t - s.born, sen = sen(a);
        if (sen > R + 12) return;
        float dx = (float) s.dir.x, dz = (float) s.dir.z, bx = (float) (s.at.x - home.x), bz = (float) (s.at.z - home.z), r = MARUMI, arc = Mth.PI * r;
        int n = 26, m = 15;
        float fade = Mth.clamp((R + 10 - sen) / 10, 0, 1) * k;
        for (int i = 0; i < n; i++) for (int j = 0; j < m; j++) {
            float[][] q = new float[4][];
            for (int e = 0; e < 4; e++) {
                float w = ((i + (e == 1 || e == 2 ? 1 : 0)) / (float) n * 2 - 1) * (R - 2), l = (j + (e >= 2 ? 1 : 0)) / (float) m * (arc + TARE), x, y;
                float yure = 0.35F * Mth.sin(w * 0.35F + a * 0.35F) + 0.2F * Mth.sin(w * 0.9F - a * 0.2F);
                if (l < arc) {
                    x = sen - r * Mth.sin(l / r);
                    y = r * (1 - Mth.cos(l / r));
                } else {
                    x = sen + (l - arc);
                    y = 2 * r + (l - arc) * 0.10F - 0.016F * (l - arc) * (l - arc);
                }
                y += yure * Math.min(1, l / 4);
                float light = l < arc ? 0.62F + 0.38F * Mth.sin(l / r * 0.5F) : 0.98F - 0.03F * (l - arc);
                q[e] = new float[] {bx + dx * x - dz * w, y + TEN, bz + dz * x + dx * w, 384.5F + 32 * (i % 4) + (e == 1 || e == 2 ? 31 : 0), 0.5F + 32 * (j % 4) + (e >= 2 ? 31 : 0), light, fade * Mth.clamp((arc + TARE - l) / 1.2F + 0.2F, 0, 1) * Mth.clamp((R - 2 - Math.abs(w)) / 3, 0, 1)};
            }
            for (float[] p : q) v(p[0], p[1], p[2], p[3], p[4], rgba(TONE[0] * p[5], TONE[1] * p[5], TONE[2] * p[5], p[6]));
        }
    }

    // ---- 遠景

    /** その遠さまで、新しい墨が届いたか 0..1 */
    private static float todoku(float far, float t) {
        return Mth.clamp((t - iroAt - 16 - (far - 36) * 0.32F) / 16F, 0, 1);
    }

    private static final float[][] SEN = {{1, 1, 1}, {0.80F, 0.83F, 0.92F}, {1.0F, 0.80F, 0.40F}};

    private static void yama(Yama y, float ke, float t) {
        float g = todoku(y.far, t);
        if (g < 1) yama(y, ke, t, iroO, 1 - g);
        if (g > 0) yama(y, ke, t, iro, g);
    }

    /** 一枚。はじめは筆で引くように、左から右へ現れる */
    private static void yama(Yama y, float ke, float t, int kind, float a) {
        float p = Mth.clamp((ke * 60 - y.turn) / 24F, 0, 1);
        if (p <= 0 || a <= 0) return;
        float r = y.yaw * Mth.DEG_TO_RAD, sx = Mth.sin(r), sz = Mth.cos(r), cx = sx * y.far, cz = sz * y.far;
        int col = y.pic % 4 * 256, row = (kind == SHIRO ? 128 : 416) + y.pic / 4 * 144, n = 10;
        // 遠いほど淡い
        float th = kind == SHIRO ? Mth.clamp(1.25F - (y.far - 36) / 74F, 0.45F, 1) : Mth.clamp(1.15F - (y.far - 36) / 90F, 0.40F, 1);
        float[] c = SEN[kind];
        for (int i = 0; i < n; i++) {
            float u0 = i / (float) n, u1 = (i + 1F) / n, a0 = a * th * Mth.clamp((p * 1.5F - u0) / 0.4F, 0, 1), a1 = a * th * Mth.clamp((p * 1.5F - u1) / 0.4F, 0, 1);
            if (a0 <= 0) continue;
            float w0 = (u0 - 0.5F) * y.wide, w1 = (u1 - 0.5F) * y.wide, e0 = y.flip ? 1 - u0 : u0, e1 = y.flip ? 1 - u1 : u1;
            int k0 = rgba(c[0], c[1], c[2], a0), k1 = rgba(c[0], c[1], c[2], a1);
            v(cx + sz * w0, y.low + y.tall, cz - sx * w0, col + 0.5F + 255 * e0, row + 0.5F, k0);
            v(cx + sz * w1, y.low + y.tall, cz - sx * w1, col + 0.5F + 255 * e1, row + 0.5F, k1);
            v(cx + sz * w1, y.low, cz - sx * w1, col + 0.5F + 255 * e1, row + 143.5F, k1);
            v(cx + sz * w0, y.low, cz - sx * w0, col + 0.5F + 255 * e0, row + 143.5F, k0);
        }
    }

    /** 紙の縁の外を埋める霞の海。描かれていない所には、何も無い */
    private static final float[][] KASUMI = {{0.955F, 0.93F, 0.875F}, {0.045F, 0.045F, 0.065F}, {0.028F, 0.055F, 0.21F}};

    private static void kasumi(float k, float t) {
        float g = todoku(36, t);
        float[] a = KASUMI[iroO], z = KASUMI[iro], r = {R - 10, R - 5.5F, 46, 104}, y = {0.07F, 0.12F, 0.9F, 2.6F}, al = {0, 1, 1, 1};
        float cr = Mth.lerp(g, a[0], z[0]) * TONE[0], cg = Mth.lerp(g, a[1], z[1]) * TONE[1], cb = Mth.lerp(g, a[2], z[2]) * TONE[2];
        int n = 48;
        for (int i = 0; i < n; i++) {
            float p = i * Mth.TWO_PI / n, q = (i + 1) * Mth.TWO_PI / n;
            for (int j = 0; j < 3; j++) {
                int c = rgba(cr, cg, cb, al[j] * k), d = rgba(cr, cg, cb, al[j + 1] * k);
                float h0 = y[j] + 0.10F * j * Mth.sin(p * 5 + t * 0.012F), h1 = y[j] + 0.10F * j * Mth.sin(q * 5 + t * 0.012F), h2 = y[j + 1] + 0.10F * (j + 1) * Mth.sin(p * 5 + t * 0.012F), h3 = y[j + 1] + 0.10F * (j + 1) * Mth.sin(q * 5 + t * 0.012F);
                v(Mth.sin(p) * r[j], h0, Mth.cos(p) * r[j], 840, 120, c);
                v(Mth.sin(q) * r[j], h1, Mth.cos(q) * r[j], 840, 120, c);
                v(Mth.sin(q) * r[j + 1], h3, Mth.cos(q) * r[j + 1], 840, 120, d);
                v(Mth.sin(p) * r[j + 1], h2, Mth.cos(p) * r[j + 1], 840, 120, d);
            }
        }
    }

    private static final float[][] KUMO = {{0.97F, 0.95F, 0.90F, 0.95F}, {0.26F, 0.27F, 0.34F, 0.62F}, {0.72F, 0.56F, 0.26F, 0.42F}};

    /** すやり霞。山の裾と紙の縁を隠して、ゆっくり流れる */
    private static void kumo(float ke, float t) {
        float[] a = KUMO[iroO], z = KUMO[iro];
        float g = todoku(40, t), r = Mth.lerp(g, a[0], z[0]), gr = Mth.lerp(g, a[1], z[1]), bl = Mth.lerp(g, a[2], z[2]), al = Mth.lerp(g, a[3], z[3]);
        for (int i = 0; i < 22; i++) {
            float yaw = (i * 47.3F + t * (i % 2 == 0 ? 0.020F : -0.014F)) * Mth.DEG_TO_RAD, far = 33 + 9 * (i % 5), low = -2.6F + 2.4F * (i % 4) * (far > 45 ? 2.2F : 0.55F), w = 30 + 5 * (i % 3), h = 5.6F;
            float sx = Mth.sin(yaw), sz = Mth.cos(yaw), row = 704 + 96 * (i % 2);
            int c = rgba(r, gr, bl, al * Mth.clamp(ke * 3 - 0.08F * i, 0, 1) * (low > 1 ? 0.55F : 1));
            v(sx * far + sz * w / 2, low + h, sz * far - sx * w / 2, 512.5F, row + 0.5F, c);
            v(sx * far - sz * w / 2, low + h, sz * far + sx * w / 2, 1023.5F, row + 0.5F, c);
            v(sx * far - sz * w / 2, low, sz * far + sx * w / 2, 1023.5F, row + 95.5F, c);
            v(sx * far + sz * w / 2, low, sz * far - sx * w / 2, 512.5F, row + 95.5F, c);
        }
    }

    /** 天の印。白紙には朱の落款、墨には月、紺紙には金の法輪 */
    private static void tentai(float k, float t) {
        if (k <= 0.002F) return;
        float g = todoku(60, t);
        if (g < 1) tentai(iroO, k * (1 - g), t);
        if (g > 0) tentai(iro, k * g, t);
    }

    private static void tentai(int kind, float k, float t) {
        // 硯海の背の空。法輪は真後ろに大きく掛かる
        Vec3 f = front.scale(-1), r = new Vec3(-f.z, 0, f.x);
        double side = kind == SHIRO ? 0.42 : kind == SUMI ? -0.40 : 0, up = kind == KON ? 0.50 : 0.52;
        Vec3 d = f.add(r.scale(side)).add(0, up, 0).normalize(), c = d.scale(98), x = new Vec3(-d.z, 0, d.x).normalize(), y = x.cross(d);
        if (y.y < 0) y = y.scale(-1);
        double s = kind == SHIRO ? 8.6 : kind == SUMI ? 10 : 21;
        if (kind == KON) {
            double an = t * 0.004, co = Math.cos(an), si = Math.sin(an);
            Vec3 q = x.scale(co).add(y.scale(si));
            y = y.scale(co).subtract(x.scale(si));
            x = q;
        }
        x = x.scale(s);
        y = y.scale(s);
        float u = kind == SHIRO ? 512 : kind == SUMI ? 608 : 704, n = kind == KON ? 128 : 96;
        int col = kind == KON ? rgba(1, 0.80F, 0.36F, 0.92F * k) : rgba(1, 1, 1, k * (kind == SHIRO ? 0.92F : 1));
        // 目から見て裏返らないように、x は右へ
        v(c.x - x.x + y.x, c.y - x.y + y.y, c.z - x.z + y.z, u + 0.5F, 0.5F, col);
        v(c.x + x.x + y.x, c.y + x.y + y.y, c.z + x.z + y.z, u + n - 0.5F, 0.5F, col);
        v(c.x + x.x - y.x, c.y + x.y - y.y, c.z + x.z - y.z, u + n - 0.5F, n - 0.5F, col);
        v(c.x - x.x - y.x, c.y - x.y - y.y, c.z - x.z - y.z, u + 0.5F, n - 0.5F, col);
        if (kind == SHIRO) tsuru(k, t);
    }

    /** 鶴の列。落款の日の前を、ゆっくり渡っていく */
    private static void tsuru(float k, float t) {
        for (int i = 0; i < 7; i++) {
            float row = Math.abs(i - 3), an = (t * 0.0016F - row * 0.045F + (i > 3 ? 0.02F : 0)) % Mth.TWO_PI + (float) Mth.atan2(-front.x, -front.z) - 0.9F, far = 60 + 5 * i, y = 23 + 1.7F * i + 0.8F * Mth.sin(t * 0.03F + i);
            float sx = Mth.sin(an), sz = Mth.cos(an), beat = Mth.sin(t * 0.20F + i * 1.3F), s = 3.1F;
            int f = beat > 0.35F ? 0 : beat > -0.35F ? 1 : 2, c = rgba(1, 1, 1, k * 0.95F);
            float u = 832 + 64 * f, cx = sx * far, cz = sz * far;
            v(cx + sz * s, y + s, cz - sx * s, u + 0.5F, 0.5F, c);
            v(cx - sz * s, y + s, cz + sx * s, u + 63.5F, 0.5F, c);
            v(cx - sz * s, y - s, cz + sx * s, u + 63.5F, 63.5F, c);
            v(cx + sz * s, y - s, cz - sx * s, u + 0.5F, 63.5F, c);
        }
    }

    /** 小舟。舳先に、笠の人がひとり */
    private static void fune(float k, float t) {
        Vec3 p = funeAt().subtract(home), d = p.multiply(1, 0, 1).normalize();
        double w = 3.4, h = 2.55, y = p.y + 0.08 * Mth.sin(t * 0.05F), ro = 0.035 * Mth.sin(t * 0.037F);
        int c = rgba(1, 1, 1, k * 0.95F);
        v(p.x + d.z * w, y + h * 1.7 + ro * w, p.z - d.x * w, 832.5F, 64.5F, c);
        v(p.x - d.z * w, y + h * 1.7 - ro * w, p.z + d.x * w, 895.5F, 64.5F, c);
        v(p.x - d.z * w, y - h * 0.3 - ro * w, p.z + d.x * w, 895.5F, 111.5F, c);
        v(p.x + d.z * w, y - h * 0.3 + ro * w, p.z - d.x * w, 832.5F, 111.5F, c);
    }

    /** 金の経文。十六行が二重の輪になって、互い違いに巡る */
    private static void kyoumon(float q, float t) {
        for (int i = 0; i < 40; i++) {
            boolean in = i < 16;
            int n = in ? 16 : 24, j = in ? i : i - 16, g = (i * 5 + 3) % 16;
            float yaw = (j * 360F / n + t * (in ? 0.085F : -0.05F)) * Mth.DEG_TO_RAD, far = in ? 27 : 38, w = in ? 0.85F : 1.15F, h = w * 20, low = (in ? 5.5F : 3.5F) + 1.2F * Mth.sin(t * 0.017F + i * 1.9F);
            float sx = Mth.sin(yaw), sz = Mth.cos(yaw), cx = sx * far, cz = sz * far, a = q * (in ? 0.72F : 0.46F) * (0.82F + 0.18F * Mth.sin(t * 0.06F + i * 2.4F));
            // 上から順に、字が灯る
            float lit = Mth.clamp(q * 1.6F - 0.012F * i, 0, 1);
            int c = rgba(1, 0.82F, 0.40F, a), d = rgba(1, 0.72F, 0.28F, a * Mth.clamp(lit * 2 - 1, 0, 1));
            float u = 32 * g;
            v(cx + sz * w, low + h, cz - sx * w, u + 0.5F, 704.5F, c);
            v(cx - sz * w, low + h, cz + sx * w, u + 31.5F, 704.5F, c);
            v(cx - sz * w, low, cz + sx * w, u + 31.5F, 1023.5F, d);
            v(cx + sz * w, low, cz - sx * w, u + 0.5F, 1023.5F, d);
        }
    }
}
