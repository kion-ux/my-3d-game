package dev.kiso.ninkai.client.yasha.kurine;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.yasha.Ame;
import dev.kiso.ninkai.entity.yasha.kurine.Butaiita;
import dev.kiso.ninkai.entity.yasha.kurine.KuriWaza;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.Arrays;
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
 * 繰音の芝居小屋。檜の床、どんでん返しの書割、提灯の列、燭台、定式幕。絵だけで、世界の地面には触らない。
 * <p>奈落の穴は、穴の中の壁と灯りを「目から見て床の面に映る所」へ写し取って描く。だから本物の地面に穴を空けずに底が見え、
 * 手前に立つ者にはきちんと隠れる（{@link #naka}）。
 */
public final class Hinoki {
    private static final ResourceLocation E = NkId.of("textures/yasha/butai.png");
    /** 床は一辺九枚。一枚は奈落の板と同じ幅で、目も揃っている */
    private static final int KAZU = 9, MASU = KAZU * 3;
    private static final float HABA = (float) Butaiita.HABA;
    public static final float HIRO = KAZU * HABA / 2;
    /** 床の厚み・書割までの奥行き・書割の幅と高さと裾の高さ・幕の高さ */
    private static final float TEN = 0.06F, OKU = HIRO + 1.1F, WARI = 24.3F, TAKE = 6.07F, SUSO = 0.55F, MAKUTAKE = 6.9F;
    private static final int WARI_N = 9;
    /** 奈落の深さ */
    private static final float FUKASA = 5.2F;

    /** 走ってくる幕。dir へ from から to まで、gap を中心に提灯の切れ目 */
    private record Hashiru(Vec3 at, Vec3 dir, float gap, int born, int machi, float from, float to, int kage) {}

    private record Nami(float x, float z, int born, float k) {}

    private static final float[] TAKASA = new float[MASU * MASU], TONE = {0.9F, 0.7F, 0.5F}, TONE_TO = TONE.clone();
    /** 板ごと: 震え始め・落ちる・戻る、の時刻。無ければ -1 */
    private static final int[] FURUE = new int[KAZU * KAZU], OCHI = new int[KAZU * KAZU], MODORI = new int[KAZU * KAZU];
    private static final List<Hashiru> MAKU = new ArrayList<>();
    private static final List<Nami> NAMI = new ArrayList<>();
    /** 頂点ごとの床の明るさ。tick に一度だけ計る */
    private static final float[] AKARI = new float[(MASU + 1) * (MASU + 1) * 3];
    private static final float[] LAMP = new float[16];
    @Nullable private static Vec3 home;
    @Nullable private static ClientLevel level;
    private static float live, liveO, to, tojiO = 1, toji = 1, tojiTo = 1, tojiV, candle, candleTo, kurai = 1, kuraiTo = 1;
    private static int age, fx, fz, e = 0, eO = 0, eAt = -100, lamps;
    private static boolean ready;

    private Hinoki() {}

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

    /** at を舞台の真ん中に、front の向きを客席にして床を敷く */
    static void open(Vec3 at, Vec3 front) {
        if (home == null || home.distanceToSqr(at) > 1) {
            clear();
            home = at;
            level = Minecraft.getInstance().level;
            if (Math.abs(front.x) > Math.abs(front.z)) fx = front.x > 0 ? 1 : -1;
            else fz = front.z >= 0 ? 1 : -1;
            hakaru();
        }
        to = 1;
    }

    static boolean standing() {
        return home != null && to > 0;
    }

    static void shut() {
        to = 0;
        candleTo = 0;
        lamps = 0;
    }

    static void clear() {
        home = null;
        level = null;
        fx = fz = 0;
        live = liveO = to = 0;
        toji = tojiO = tojiTo = 1;
        candle = candleTo = 0;
        kurai = kuraiTo = 1;
        e = eO = 0;
        eAt = -100;
        lamps = 0;
        Arrays.fill(LAMP, 0);
        Arrays.fill(FURUE, -1);
        Arrays.fill(OCHI, -1);
        Arrays.fill(MODORI, -1);
        MAKU.clear();
        NAMI.clear();
        tone(0.9F, 0.7F, 0.5F);
        System.arraycopy(TONE_TO, 0, TONE, 0, 3);
    }

    /** 床と書割に当たる、もとの光の色 */
    static void tone(float r, float g, float b) {
        TONE_TO[0] = r;
        TONE_TO[1] = g;
        TONE_TO[2] = b;
    }

    /** 灯っている提灯の数 0..16。客席の側から奥へ順に入る */
    static void lamps(int n) {
        lamps = n;
    }

    /** 書割の足元の燭台 */
    static void candles(boolean on) {
        candleTo = on ? 1 : 0;
    }

    /** 書割の幕。0=開ききっている 1=閉じている。ticks かけて動く */
    static void maku(float k, int ticks) {
        tojiTo = k;
        tojiV = Math.abs(k - toji) / Math.max(1, ticks);
    }

    /** 書割を n 枚目の絵へ、端から順にひっくり返す */
    static void kaki(int n) {
        if (e == n) return;
        eO = e;
        e = n;
        eAt = age;
    }

    /** 重い物が落ちた。板がまわりへ跳ねる */
    static void bata(Vec3 at, float k) {
        if (home == null) return;
        if (NAMI.size() > 12) NAMI.removeFirst();
        NAMI.add(new Nami((float) (at.x - home.x), (float) (at.z - home.z), age, k));
    }

    /** 奈落。center のまわり五枚四方のうち mask の板が、shirusi tick 震えてから落ち、aku tick 開いている */
    static void naraku(Vec3 center, int mask, int shirusi, int aku) {
        if (home == null) return;
        for (int i = 0; i < Butaiita.N * Butaiita.N; i++) if (Butaiita.open(mask, i)) {
            int p = panel(Butaiita.middle(center, i));
            if (p < 0) continue;
            FURUE[p] = age;
            OCHI[p] = age + shirusi;
            MODORI[p] = age + shirusi + aku;
        }
    }

    /** 走る幕を一枚。wait tick で上から下り、その後は {@link KuriWaza#MAKU_HAYASA} で進む */
    static void hashiru(Vec3 at, Vec3 dir, float gap, int wait, float from, float to) {
        MAKU.add(new Hashiru(at, dir, gap, age, wait, from, to, MAKU.size() + age));
    }

    static void hashiruClear() {
        MAKU.clear();
    }

    /** 舞台の上の場所。right=客席から見て左（役者の右） back=奥へ */
    static Vec3 at(double right, double up, double back) {
        return home == null ? Vec3.ZERO : home.add(-fz * right - fx * back, up, fx * right - fz * back);
    }

    /** その場所の床の面の高さ（世界の高さ） */
    static double top(Vec3 p) {
        return p.y + TEN * live;
    }

    private static int panel(Vec3 p) {
        int x = Mth.floor((p.x - home.x) / HABA + KAZU / 2.0), z = Mth.floor((p.z - home.z) / HABA + KAZU / 2.0);
        return x < 0 || z < 0 || x >= KAZU || z >= KAZU ? -1 : z * KAZU + x;
    }

    /** 床の高さを計る。段差のある所では、一ますずつ高さを合わせる */
    private static void hakaru() {
        ClientLevel l = level;
        for (int z = 0; z < MASU; z++) for (int x = 0; x < MASU; x++) {
            int bx = Mth.floor(home.x + x + 0.5 - HIRO), bz = Mth.floor(home.z + z + 0.5 - HIRO), y = l == null ? 0 : Ame.top(l, bx, bz);
            BlockPos p = new BlockPos(bx, y - 1, bz);
            boolean ok = l != null && Math.abs(y - home.y) <= 2.2 && l.getBlockState(p).getFluidState().isEmpty() && l.getBlockState(p).isCollisionShapeFullBlock(l, p);
            TAKASA[z * MASU + x] = ok ? (float) (y - home.y) : Float.NaN;
        }
    }

    // ------------------------------------------------------------ 進む

    static void tick() {
        if (home == null) return;
        age++;
        liveO = live;
        live += Mth.clamp(to - live, -0.028F, 0.040F);
        tojiO = toji;
        toji += Mth.clamp(tojiTo - toji, -tojiV, tojiV);
        candle += Mth.clamp(candleTo - candle, -0.04F, 0.05F);
        for (int i = 0; i < 3; i++) TONE[i] += (TONE_TO[i] - TONE[i]) * 0.06F;
        for (int i = 0; i < 16; i++) LAMP[i] += Mth.clamp((i < lamps ? 1 : 0) - LAMP[i], -0.06F, 0.16F);
        NAMI.removeIf(n -> age - n.born > 40);
        MAKU.removeIf(m -> age - m.born - m.machi > (m.to - m.from) / KuriWaza.MAKU_HAYASA + 14);
        for (int i = 0; i < OCHI.length; i++) if (MODORI[i] >= 0 && age > MODORI[i] + 16) FURUE[i] = OCHI[i] = MODORI[i] = -1;
        akari();
        if (to <= 0 && live <= 0.001F) clear();
    }

    private static Vec3 lampAt(int i) {
        // 偶数=右の列 奇数=左の列。手前から奥へ八つずつ
        double s = (i % 2 == 0 ? 1 : -1) * (HIRO + 0.5), d = -HIRO + 1.7 + i / 2 * 3.42;
        return new Vec3(-fz * s - fx * d, 4.35, fx * s - fz * d);
    }

    /** 床の頂点ごとの光。提灯・燭台・走る幕の切れ目 */
    private static void akari() {
        float fl = 0.96F + 0.04F * Mth.sin(age * 0.7F) * Mth.sin(age * 0.23F);
        float[] lx = new float[18], lz = new float[18], lp = new float[18];
        int n = 0;
        for (int i = 0; i < 16; i++) if (LAMP[i] > 0.01F) {
            Vec3 v = lampAt(i);
            lx[n] = (float) v.x;
            lz[n] = (float) v.z;
            lp[n++] = 1.15F * LAMP[i];
        }
        for (Hashiru m : MAKU) if (n < 18) {
            Vec3 v = m.at.subtract(home).add(m.dir.scale(where(m, age))).add(-m.dir.z * m.gap, 0, m.dir.x * m.gap);
            lx[n] = (float) v.x;
            lz[n] = (float) v.z;
            lp[n++] = 2.6F * Math.min(1, (age - m.born) / 12F);
        }
        for (int z = 0; z <= MASU; z++) for (int x = 0; x <= MASU; x++) {
            float px = x - HIRO, pz = z - HIRO, k = 0;
            for (int i = 0; i < n; i++) {
                float dx = px - lx[i], dz = pz - lz[i];
                k += lp[i] / (2.2F + 0.34F * (dx * dx + dz * dz));
            }
            // 燭台は、奥の縁に一列
            float back = OKU + (px * fx + pz * fz);
            k += candle * 0.95F / (1 + 0.16F * back * back);
            k *= fl;
            int i = (z * (MASU + 1) + x) * 3;
            // 端ほど、少しだけ暗い
            float rim = 1 - 0.22F * Mth.clamp((Math.max(Math.abs(px), Math.abs(pz)) - 8) / 6, 0, 1);
            AKARI[i] = TONE[0] * rim + k * 1.15F;
            AKARI[i + 1] = TONE[1] * rim + k * 0.72F;
            AKARI[i + 2] = TONE[2] * rim + k * 0.36F;
        }
    }

    private static float where(Hashiru m, float t) {
        return m.from + Math.max(0, t - m.born - m.machi) * (float) KuriWaza.MAKU_HAYASA;
    }

    /** 板の揺れ。震えと、重い物の波 */
    private static float yure(int p, float x, float z, float t) {
        float h = 0;
        for (int i = 0; i < NAMI.size(); i++) {
            Nami n = NAMI.get(i);
            float d = Mth.sqrt((x - n.x) * (x - n.x) + (z - n.z) * (z - n.z)), q = t - n.born - d * 0.55F;
            if (q <= 0 || q > 14) continue;
            h += n.k * 0.24F * Mth.sin(q * 0.62F) * (float) Math.exp(-q * 0.24F - d * 0.16F);
        }
        if (FURUE[p] >= 0 && t < OCHI[p]) h += 0.040F * Mth.clamp((t - FURUE[p]) / (OCHI[p] - FURUE[p]), 0.25F, 1) * Mth.sin(t * 2.9F + p * 1.7F);
        return Math.max(0, h);
    }

    /** 板の開き 0..1 */
    private static float aki(int p, float t) {
        if (OCHI[p] < 0 || t < OCHI[p]) return 0;
        if (t < MODORI[p]) return CoreCurve.out(Math.min(1, (t - OCHI[p]) / 4F));
        float q = Math.min(1, (t - MODORI[p]) / 9F);
        return 1 - q * q * (3 - 2 * q);
    }

    // ------------------------------------------------------------ 描く

    private static float ox, oy, oz;
    private static BufferBuilder b;

    private static int rgb(float r, float g, float bl) {
        return 0xFF000000 | Mth.clamp((int) (r * 255), 0, 255) << 16 | Mth.clamp((int) (g * 255), 0, 255) << 8 | Mth.clamp((int) (bl * 255), 0, 255);
    }

    private static int rgba(int rgb, float a) {
        return Mth.clamp((int) (a * 255), 0, 255) << 24 | rgb & 0xFFFFFF;
    }

    /** home からの場所 */
    private static void v(double x, double y, double z, float u, float v, int c) {
        b.addVertex((float) (ox + x), (float) (oy + y), (float) (oz + z)).setUv(u / 512F, v / 512F).setColor(c);
    }

    /** 舞台の場所: s=役者の右 y=上 d=奥 */
    private static void s(double s, double y, double d, float u, float v, int c) {
        v(-fz * s - fx * d, y, fx * s - fz * d, u, v, c);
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
        if (k <= 0.004F || c.distanceTo(home) > 100) return;
        ox = (float) (home.x - c.x);
        oy = (float) (home.y - c.y);
        oz = (float) (home.z - c.z);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, E);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        begin();
        yuka(k, t);
        float up = Mth.clamp(k * 1.6F - 0.6F, 0, 1);
        up = up * up * (3 - 2 * up);
        if (up > 0) {
            kakiwari(up, t);
            chouchin(up, t);
            if (Mth.lerp(pt, tojiO, toji) > 0.001F) joushiki(up, Mth.lerp(pt, tojiO, toji), t);
        }
        for (Hashiru m : MAKU) hashiru(m, t);
        end();
        // 透ける物は後から。奥行きは書かない
        RenderSystem.depthMask(false);
        begin();
        hikari(t);
        kasa(up, t);
        for (Hashiru m : MAKU) hashiruAkari(m, t);
        end();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    // ------------------------------------------------------------ 床

    private static void yuka(float k, float t) {
        for (int pz = 0; pz < KAZU; pz++) for (int px = 0; px < KAZU; px++) {
            int p = pz * KAZU + px;
            float x0 = px * HABA - HIRO, z0 = pz * HABA - HIRO, mx = x0 + HABA / 2, mz = z0 + HABA / 2;
            float up = Mth.clamp((k * (HIRO * 1.42F + 3) - Mth.sqrt(mx * mx + mz * mz)) / 2.4F, 0, 1);
            if (up <= 0) continue;
            int tex = (px * 7 + pz * 5 + px * pz) % 3;
            float shade = 0.90F + 0.05F * ((px * 13 + pz * 29) % 5), open = aki(p, t);
            if (open > 0.001F) {
                ana(p, x0, z0, tex, shade, open);
                continue;
            }
            float sink = TEN - 0.30F * (1 - up) * (1 - up) + yure(p, mx, mz, t), warn = FURUE[p] >= 0 && t < OCHI[p] ? Mth.clamp((t - FURUE[p]) / (OCHI[p] - FURUE[p]), 0, 1) : 0;
            float red = warn > 0 ? 0.30F + 0.35F * warn * (0.5F + 0.5F * Mth.sin(t * 1.1F)) : 0;
            for (int j = 0; j < 3; j++) for (int i = 0; i < 3; i++) masu(px * 3 + i, pz * 3 + j, x0 + i, z0 + j, tex * 96 + i * 32, j * 32, sink, shade, red);
            if (warn > 0) waku(x0, z0, sink + ue(px, pz) + 0.006F, 0.10F, rgb(1.6F * (0.6F + 0.4F * warn), 0.34F + 0.3F * warn, 0.10F));
        }
    }

    /** その板でいちばん高い所 */
    private static float ue(int px, int pz) {
        float h = -9;
        for (int j = 0; j < 3; j++) for (int i = 0; i < 3; i++) {
            float q = TAKASA[(pz * 3 + j) * MASU + px * 3 + i];
            if (q > h) h = q;
        }
        return h < -8 ? 0 : h;
    }

    private static void masu(int cx, int cz, float x, float z, float u, float w, float lift, float shade, float red) {
        float h = TAKASA[cz * MASU + cx];
        if (Float.isNaN(h)) return;
        float y = h + lift;
        v(x, y, z, u, w, light(cx, cz, shade, red));
        v(x + 1, y, z, u + 32, w, light(cx + 1, cz, shade, red));
        v(x + 1, y, z + 1, u + 32, w + 32, light(cx + 1, cz + 1, shade, red));
        v(x, y, z + 1, u, w + 32, light(cx, cz + 1, shade, red));
        // 隣が低ければ、黒漆の縁を見せる
        for (int e = 0; e < 4; e++) {
            int nx = cx + (e == 0 ? 1 : e == 1 ? -1 : 0), nz = cz + (e == 2 ? 1 : e == 3 ? -1 : 0);
            float q = nx < 0 || nz < 0 || nx >= MASU || nz >= MASU ? Float.NaN : TAKASA[nz * MASU + nx], low = Float.isNaN(q) ? h - 0.35F : q + TEN;
            if (low > y - 0.02F) continue;
            float ax = x + (e == 0 ? 1 : 0), az = z + (e == 2 ? 1 : 0), bx = ax + (e >= 2 ? 1 : 0), bz = az + (e < 2 ? 1 : 0);
            int c = light(cx, cz, 0.8F, 0), d = light(cx, cz, 0.3F, 0);
            v(ax, y, az, 289, 65, c);
            v(bx, y, bz, 319, 65, c);
            v(bx, low, bz, 319, 65 + Math.min(30, (y - low) * 30), d);
            v(ax, low, az, 289, 65 + Math.min(30, (y - low) * 30), d);
        }
    }

    private static int light(int x, int z, float shade, float red) {
        int i = (z * (MASU + 1) + x) * 3;
        return rgb(AKARI[i] * shade * (1 + red * 0.6F), AKARI[i + 1] * shade * (1 - red), AKARI[i + 2] * shade * (1 - red));
    }

    /** 板のまわりの細い縁 */
    private static void waku(float x, float z, float y, float w, int c) {
        float[][] q = {{x, z, x + HABA, z + w}, {x, z + HABA - w, x + HABA, z + HABA}, {x, z + w, x + w, z + HABA - w}, {x + HABA - w, z + w, x + HABA, z + HABA - w}};
        for (float[] r : q) {
            v(r[0], y, r[1], 386, 98, c);
            v(r[2], y, r[1], 398, 98, c);
            v(r[2], y, r[3], 398, 110, c);
            v(r[0], y, r[3], 386, 110, c);
        }
    }

    // ---- 奈落の中

    private static final float[][] PO = new float[12][4], PI = new float[12][4];

    /** 穴。壁・底の赤い灯り・両開きの蓋 */
    private static void ana(int p, float x0, float z0, int tex, float shade, float open) {
        int px = p % KAZU, pz = p / KAZU;
        float y = ue(px, pz) + TEN + 0.004F;
        // 目が床より下なら、中は見えない
        if (oy + y > -0.06F) return;
        float x1 = x0 + HABA, z1 = z0 + HABA, cx = -ox, cz = -oz;
        int lay = 0;
        // 底
        kabe(x0, z0, x1, z1, y, lay++, new float[] {x0, y - FUKASA, z0, HABA, 0, 0, 0, 0, HABA}, 3, 3, 386, 98, 12, 12, 1.30F, 0.20F, 0.10F, 1.3F, 0.20F, 0.10F);
        if (cx > x0) kabe(x0, z0, x1, z1, y, lay, new float[] {x0, y, z0, 0, 0, HABA, 0, -FUKASA, 0}, 3, 4, 288, 0, 96, 64, 0.95F, 0.80F, 0.66F, 1.5F, 0.60F, 0.42F);
        if (cx < x1) kabe(x0, z0, x1, z1, y, lay, new float[] {x1, y, z0, 0, 0, HABA, 0, -FUKASA, 0}, 3, 4, 288, 0, 96, 64, 0.95F, 0.80F, 0.66F, 1.5F, 0.60F, 0.42F);
        if (cz > z0) kabe(x0, z0, x1, z1, y, lay, new float[] {x0, y, z0, HABA, 0, 0, 0, -FUKASA, 0}, 3, 4, 288, 0, 96, 64, 0.80F, 0.68F, 0.56F, 1.4F, 0.56F, 0.40F);
        if (cz < z1) kabe(x0, z0, x1, z1, y, lay, new float[] {x0, y, z1, HABA, 0, 0, 0, -FUKASA, 0}, 3, 4, 288, 0, 96, 64, 0.80F, 0.68F, 0.56F, 1.4F, 0.56F, 0.40F);
        lay++;
        float a = open * 1.50F, c = Mth.cos(a) * HABA / 2, s = -Mth.sin(a) * HABA / 2, k = shade * (1 - 0.45F * open);
        int i = ((pz * 3 + 1) * (MASU + 1) + px * 3 + 1) * 3;
        float r = AKARI[i] * k, g = AKARI[i + 1] * k, bl = AKARI[i + 2] * k;
        kabe(x0, z0, x1, z1, y, lay, new float[] {x0, y, z0, c, s, 0, 0, 0, HABA}, 3, 4, tex * 96, 0, 48, 96, r, g, bl, r, g, bl);
        kabe(x0, z0, x1, z1, y, lay, new float[] {x1, y, z0, -c, s, 0, 0, 0, HABA}, 3, 4, tex * 96 + 96, 0, -48, 96, r, g, bl, r, g, bl);
        waku(x0 - 0.05F, z0 - 0.05F, y + 0.012F, 0.09F, rgb(0.42F * TONE[0], 0.34F * TONE[1], 0.34F * TONE[2]));
    }

    /**
     * 穴の中の一枚 q=(角 xyz, 横 xyz, 縦 xyz) を、目から見て床の面に重なる所へ写し、穴の口で切り抜いて描く。
     * 上の色 r0.. から下の色 r1.. へ移る
     */
    private static void kabe(float x0, float z0, float x1, float z1, float y, int lay, float[] q, int nu, int nv, float u, float w, float du, float dw, float r0, float g0, float b0, float r1, float g1, float b1) {
        float plane = oy + y;
        for (int j = 0; j < nv; j++) for (int i = 0; i < nu; i++) {
            int n = 4;
            for (int e = 0; e < 4; e++) {
                float a = (i + (e == 1 || e == 2 ? 1 : 0)) / (float) nu, c = (j + (e >= 2 ? 1 : 0)) / (float) nv;
                float px = ox + q[0] + q[3] * a + q[6] * c, py = oy + q[1] + q[4] * a + q[7] * c, pz = oz + q[2] + q[5] * a + q[8] * c, m = plane / Math.min(plane, py);
                PI[e][0] = px * m - ox;
                PI[e][1] = pz * m - oz;
                PI[e][2] = a;
                PI[e][3] = c;
            }
            for (int side = 0; side < 4 && n > 2; side++) {
                int m = 0;
                for (int e = 0; e < n; e++) {
                    float[] s = PI[e], t = PI[(e + 1) % n];
                    float ds = far(s, side, x0, z0, x1, z1), dt = far(t, side, x0, z0, x1, z1);
                    if (ds >= 0) System.arraycopy(s, 0, PO[m++], 0, 4);
                    if (ds >= 0 != dt >= 0) {
                        float k = ds / (ds - dt);
                        for (int o = 0; o < 4; o++) PO[m][o] = s[o] + (t[o] - s[o]) * k;
                        m++;
                    }
                }
                n = m;
                for (int e = 0; e < n; e++) System.arraycopy(PO[e], 0, PI[e], 0, 4);
            }
            for (int e = 1; e + 1 < n; e += 2) for (int o : new int[] {0, e, e + 1, Math.min(e + 2, n - 1)}) {
                float[] s = PI[o];
                v(s[0], y + 0.0025F * lay, s[1], u + 0.5F * Math.signum(du) + (du - Math.signum(du)) * s[2], w + 0.5F + (dw - 1) * s[3], rgb(Mth.lerp(s[3], r0, r1), Mth.lerp(s[3], g0, g1), Mth.lerp(s[3], b0, b1)));
            }
        }
    }

    private static float far(float[] p, int side, float x0, float z0, float x1, float z1) {
        return side == 0 ? p[0] - x0 : side == 1 ? x1 - p[0] : side == 2 ? p[1] - z0 : z1 - p[1];
    }

    /** 震えている板と、開いた穴から立つ赤い光 */
    private static void hikari(float t) {
        for (int p = 0; p < OCHI.length; p++) if (FURUE[p] >= 0) {
            float warn = t < OCHI[p] ? Mth.clamp((t - FURUE[p]) / (OCHI[p] - FURUE[p]), 0, 1) : aki(p, t), open = t < OCHI[p] ? 0 : aki(p, t), h = 0.55F + 0.75F * warn + 1.7F * open;
            if (warn <= 0) continue;
            float x0 = p % KAZU * HABA - HIRO, z0 = p / KAZU * HABA - HIRO, y = ue(p % KAZU, p / KAZU) + TEN;
            int c = rgba(0xFF5A28, (0.30F + 0.42F * warn) * (0.8F + 0.2F * Mth.sin(t * 1.3F + p))), d = rgba(0xFF5A28, 0);
            for (int e = 0; e < 4; e++) {
                float ax = x0 + (e == 1 ? HABA : 0), az = z0 + (e == 3 ? HABA : 0), bx = ax + (e >= 2 ? HABA : 0), bz = az + (e < 2 ? HABA : 0);
                v(ax, y + h, az, 402, 97, d);
                v(bx, y + h, bz, 414, 97, d);
                v(bx, y, bz, 414, 158, c);
                v(ax, y, az, 402, 158, c);
            }
        }
    }

    // ------------------------------------------------------------ 書割と灯り

    private static final float[] IRO = new float[3];

    /** 立っている物に当たる光 */
    private static int kabeiro(float k, float low) {
        for (int i = 0; i < 3; i++) IRO[i] = (0.34F + 0.62F * TONE[i]) * kurai;
        float c = candle * low * 0.55F;
        return rgb((IRO[0] + c) * k, (IRO[1] + c * 0.66F) * k, (IRO[2] + c * 0.34F) * k);
    }

    private static void kakiwari(float up, float t) {
        float base = -7.2F * (1 - up), w = WARI / WARI_N, mid = base + SUSO + TAKE / 2, h = TAKE / 2;
        int top = kabeiro(0.90F, 0.25F), low = kabeiro(1, 1), wood = kabeiro(0.55F, 0.4F);
        for (int i = 0; i < WARI_N; i++) {
            float q = Mth.clamp((t - eAt - i * 3) / 13F, 0, 1), an = q * q * (3 - 2 * q) * Mth.PI, co = Mth.cos(an), si = Mth.sin(an), sc = (WARI_N / 2 - i) * w;
            boolean back = co < 0;
            int pic = q >= 1 || back ? e : eO;
            // 見物から見て左が絵の左。役者の右は、見物の左
            float u0 = 384F * i / WARI_N, u1 = 384F * (i + 1) / WARI_N, v0 = 224 + 96 * pic, v1 = v0 + 96, sg = back ? -1 : 1;
            float l = sc + w / 2 - 0.02F, r = sc - w / 2 + 0.02F, d = OKU - 0.07F * Math.abs(co);
            s(l, mid + h * co * sg, d + h * si * sg, u0, v0, top);
            s(r, mid + h * co * sg, d + h * si * sg, u1, v0, top);
            s(r, mid - h * co * sg, d - h * si * sg, u1, v1, low);
            s(l, mid - h * co * sg, d - h * si * sg, u0, v1, low);
            // 裏の板
            float o = OKU + 0.07F * Math.abs(co);
            s(l, mid + h * co, o + h * si, 353, 65, wood);
            s(r, mid + h * co, o + h * si, 383, 65, wood);
            s(r, mid - h * co, o - h * si, 383, 95, wood);
            s(l, mid - h * co, o - h * si, 353, 95, wood);
        }
        int kuro = kabeiro(1, 0.3F), kin = kabeiro(1.15F, 0.5F);
        // 裾の黒漆と、金の縁
        hako(-WARI / 2 - 0.5F, base, OKU - 0.45F, WARI / 2 + 0.5F, base + SUSO - 0.12F, OKU + 0.40F, 289, 65, 30, kuro);
        hako(-WARI / 2 - 0.5F, base + SUSO - 0.12F, OKU - 0.48F, WARI / 2 + 0.5F, base + SUSO, OKU + 0.43F, 321, 65, 30, kin);
        // 両の柱と、上の梁
        for (int g = -1; g <= 1; g += 2) hako(g * (WARI / 2 + 0.30F) - 0.22F, base, OKU - 0.22F, g * (WARI / 2 + 0.30F) + 0.22F, base + SUSO + TAKE + 0.95F, OKU + 0.22F, 289, 65, 30, kuro);
        hako(-WARI / 2 - 0.9F, base + SUSO + TAKE + 0.28F, OKU - 0.30F, WARI / 2 + 0.9F, base + SUSO + TAKE + 0.72F, OKU + 0.30F, 289, 65, 30, kuro);
        hako(-WARI / 2 - 1.1F, base + SUSO + TAKE + 0.72F, OKU - 0.36F, WARI / 2 + 1.1F, base + SUSO + TAKE + 0.86F, OKU + 0.36F, 321, 65, 30, kin);
        // 燭台。黒い足に、紙の灯り
        for (int i = 0; i < 9; i++) {
            float sc = (i - 4) * 2.75F, d = OKU - 1.05F, y = base * 1.0F, f = candle * (0.92F + 0.08F * Mth.sin(t * 0.8F + i * 2.1F));
            hako(sc - 0.20F, y, d - 0.20F, sc + 0.20F, y + 0.10F, d + 0.20F, 289, 65, 30, kuro);
            hako(sc - 0.04F, y + 0.10F, d - 0.04F, sc + 0.04F, y + 0.66F, d + 0.04F, 321, 65, 30, kin);
            int c = rgb(Mth.lerp(f, IRO[0] * 0.5F, 1.1F), Mth.lerp(f, IRO[1] * 0.4F, 1.05F), Mth.lerp(f, IRO[2] * 0.35F, 1));
            for (int e = 0; e < 4; e++) {
                float a = e * Mth.HALF_PI, ca = Mth.cos(a), sa = Mth.sin(a), r0 = 0.13F, r1 = 0.21F, y0 = y + 0.66F, y1 = y + 1.22F;
                s(sc + ca * r1 - sa * r1, y1, d + sa * r1 + ca * r1, 97, 161, c);
                s(sc + ca * r1 + sa * r1, y1, d + sa * r1 - ca * r1, 127, 161, c);
                s(sc + ca * r0 + sa * r0, y0, d + sa * r0 - ca * r0, 122, 223, c);
                s(sc + ca * r0 - sa * r0, y0, d + sa * r0 + ca * r0, 102, 223, c);
            }
        }
    }

    /** 舞台の向きの箱 (s0,y0,d0)-(s1,y1,d1)。模様は一片 */
    private static void hako(float s0, float y0, float d0, float s1, float y1, float d1, float u, float w, float n, int c) {
        int dim = 0xFF000000 | (int) ((c >> 16 & 255) * 0.62F) << 16 | (int) ((c >> 8 & 255) * 0.62F) << 8 | (int) ((c & 255) * 0.66F);
        s(s0, y1, d0, u, w, c);
        s(s1, y1, d0, u + n, w, c);
        s(s1, y0, d0, u + n, w + n, c);
        s(s0, y0, d0, u, w + n, c);
        s(s0, y1, d1, u, w, dim);
        s(s1, y1, d1, u + n, w, dim);
        s(s1, y0, d1, u + n, w + n, dim);
        s(s0, y0, d1, u, w + n, dim);
        for (float q : new float[] {s0, s1}) {
            s(q, y1, d0, u, w, dim);
            s(q, y1, d1, u + n, w, dim);
            s(q, y0, d1, u + n, w + n, dim);
            s(q, y0, d0, u, w + n, dim);
        }
        s(s0, y1, d0, u, w, c);
        s(s1, y1, d0, u + n, w, c);
        s(s1, y1, d1, u + n, w + n / 3, c);
        s(s0, y1, d1, u, w + n / 3, c);
    }

    /** 両の列の提灯。柱と竹に吊られて、風に揺れる */
    private static void chouchin(float up, float t) {
        float base = -6.5F * (1 - up), r = HIRO + 0.5F;
        int kuro = kabeiro(1, 0.2F), take = kabeiro(1, 0.3F);
        for (int g = -1; g <= 1; g += 2) {
            for (int i = 0; i < 4; i++) {
                float d = -HIRO + 0.3F + i * 8.65F;
                hako(g * r - 0.10F, base, d - 0.10F, g * r + 0.10F, base + 5.7F, d + 0.10F, 289, 65, 30, kuro);
                hako(g * r - 0.13F, base + 5.7F, d - 0.13F, g * r + 0.13F, base + 5.86F, d + 0.13F, 321, 65, 30, take);
            }
            for (int i = 0; i < 9; i++) {
                float d = -HIRO + 0.3F + i * 2.883F;
                s(g * r, base + 5.55F, d, 384, 64, take);
                s(g * r, base + 5.55F, d + 2.883F, 511, 64, take);
                s(g * r, base + 5.35F, d + 2.883F, 511, 76, take);
                s(g * r, base + 5.35F, d, 384, 76, take);
            }
        }
        for (int i = 0; i < 16; i++) {
            Vec3 c = lampAt(i);
            float lit = LAMP[i] * (0.94F + 0.06F * Mth.sin(t * 0.9F + i * 1.9F));
            hitotsu(c.x, base + c.y, c.z, 0.36F, 1.02F, 0.10F * Mth.sin(t * 0.05F + i * 0.8F), 5.4F - 4.35F, lit);
        }
    }

    /** 提灯ひとつ。x,y,z=胴の真ん中 r=太さ h=高さ sway=揺れ cord=吊り紐の長さ */
    private static void hitotsu(double x, double y, double z, float r, float h, float sway, float cord, float lit) {
        float u0 = lit > 0.5F ? 384 : 432;
        int c = lit > 0.5F ? rgb(0.55F + 0.55F * lit, 0.5F + 0.55F * lit, 0.45F + 0.5F * lit) : kabeiro(0.8F, 0);
        int n = 10, m = 6;
        double px = x, pz = z;
        for (int j = 0; j < m; j++) for (int i = 0; i < n; i++) {
            float[] q = new float[8];
            for (int e = 0; e < 4; e++) {
                int a = i + (e == 1 || e == 2 ? 1 : 0);
                float w = (j + (e >= 2 ? 1 : 0)) / (float) m, vv = w * 2 - 1, rr = Math.max(0.42F, Mth.sqrt(Math.max(0, 1 - (float) Math.pow(Math.abs(vv), 3.4)))) * r;
                float an = Mth.TWO_PI * a / n, sw = sway * (cord + h * w);
                v(px + Mth.cos(an) * rr + sw, y + h * (0.5F - w), pz + Mth.sin(an) * rr + sw * 0.6F, u0 + 6 + 36F * (a % (n / 2) == 0 && (e == 1 || e == 2) ? 1 : a % (n / 2) / (n / 2F)), 2 + 60 * w, c);
            }
        }
        // 吊り紐
        int k = kabeiro(0.5F, 0);
        float w = 0.018F;
        v(px - w, y + h / 2 + cord - 0.5F, pz, 290, 80, k);
        v(px + w, y + h / 2 + cord - 0.5F, pz, 292, 80, k);
        v(px + w + sway * cord, y + h / 2, pz + sway * cord * 0.6F, 292, 90, k);
        v(px - w + sway * cord, y + h / 2, pz + sway * cord * 0.6F, 290, 90, k);
    }

    /** いつも目の方を向く、灯りの暈 */
    private static void kasaAt(double x, double y, double z, float r, int rgb, float a) {
        if (a <= 0.004F) return;
        double dx = -(ox + x), dy = -(oy + y), dz = -(oz + z), l = Math.sqrt(dx * dx + dz * dz), n = Math.sqrt(l * l + dy * dy);
        if (n < 0.5) return;
        double rx = l < 1e-4 ? 1 : dz / l, rz = l < 1e-4 ? 0 : -dx / l, ux = -dx * dy / (l * n + 1e-6), uy = l / n, uz = -dz * dy / (l * n + 1e-6);
        // 物の芯に食い込まないよう、少し目の方へ
        double k = Math.min(0.5, n * 0.3) / n;
        x += dx * k;
        y += dy * k;
        z += dz * k;
        int c = rgba(rgb, a);
        v(x - rx * r + ux * r, y + uy * r, z - rz * r + uz * r, 417, 97, c);
        v(x + rx * r + ux * r, y + uy * r, z + rz * r + uz * r, 479, 97, c);
        v(x + rx * r - ux * r, y - uy * r, z + rz * r - uz * r, 479, 159, c);
        v(x - rx * r - ux * r, y - uy * r, z - rz * r - uz * r, 417, 159, c);
    }

    private static void kasa(float up, float t) {
        if (up < 0.9F) return;
        for (int i = 0; i < 16; i++) {
            Vec3 c = lampAt(i);
            kasaAt(c.x, c.y, c.z, 1.7F, 0xFFB45C, 0.42F * LAMP[i] * (0.92F + 0.08F * Mth.sin(t * 0.9F + i * 1.9F)));
        }
        for (int i = 0; i < 9; i++) {
            double sc = (i - 4) * 2.75, d = OKU - 1.05;
            kasaAt(-fz * sc - fx * d, 0.95, fx * sc - fz * d, 1.1F, 0xFFB45C, 0.44F * candle * (0.9F + 0.1F * Mth.sin(t * 0.8F + i * 2.1F)));
        }
    }

    // ------------------------------------------------------------ 幕

    /** 書割の前の定式幕。役者の左の端へ、ひだを寄せながら開く */
    private static void joushiki(float up, float k, float t) {
        int n = 96, m = 5;
        float base = -7.2F * (1 - up), right = WARI / 2 + 0.05F, w = (WARI + 0.1F) * (0.085F + 0.915F * k), amp = 0.07F + 0.30F * (1 - k), d = OKU - 0.62F, h = MAKUTAKE - 0.2F;
        boolean run = Math.abs(toji - tojiO) > 1e-4F;
        for (int i = 0; i < n; i++) for (int j = 0; j < m; j++) {
            float u = i % 12 * 8;
            for (int e = 0; e < 4; e++) {
                int a = i + (e == 1 || e == 2 ? 1 : 0);
                float q = (j + (e >= 2 ? 1 : 0)) / (float) m, x = a / (float) n;
                // 引かれている間は、裾が遅れてついてくる
                float lag = run ? 0.55F * q * q * (tojiTo < toji ? 1 : -1) * (1 - x) : 0;
                float f = Mth.sin(a * Mth.TWO_PI / 6 + 0.4F), dd = d - amp * f - 0.05F * q * Mth.sin(a * 0.35F + t * 0.07F);
                int c = kabeiro(0.92F + 0.16F * f, 0.15F + 0.85F * q);
                s(right - w * (1 - x) + lag, base + 0.10F + h * (1 - q), dd, u + (a > i ? 8 : 0), 97 + 126 * q, c);
            }
        }
        // 吊っている竹
        for (int i = 0; i < 8; i++) {
            float a = -WARI / 2 + i * WARI / 8;
            int c = kabeiro(0.9F, 0.2F);
            s(a, base + h + 0.22F, d - 0.02F, 384, 64, c);
            s(a + WARI / 8, base + h + 0.22F, d - 0.02F, 511, 64, c);
            s(a + WARI / 8, base + h - 0.12F, d - 0.02F, 511, 88, c);
            s(a, base + h - 0.12F, d - 0.02F, 384, 88, c);
        }
    }

    /** 走る幕の一点。b=横 q=上からの割合。out=(x,y,z) */
    private static void nuno(Hashiru m, float t, float lat, float q, float off, double[] out) {
        float a = t - m.born, drop = CoreCurve.out(Mth.clamp((a - 2) / Math.max(1, m.machi - 6F), 0, 1)), go = Mth.clamp((a - m.machi) / 6F, 0, 1), x = where(m, t);
        float bill = go * (0.95F * q * q + 0.22F * q * Mth.sin(lat * 1.15F + t * 0.42F)) + 0.10F * q * Mth.sin(lat * 2.1F - t * 0.21F), f = 0.13F * Mth.sin(lat * Mth.TWO_PI / 1.0F);
        double along = x - bill + f + off, y = MAKUTAKE - (MAKUTAKE - 0.10F) * q * drop + 0.10F * go * q * Mth.sin(lat * 0.9F + t * 0.5F);
        out[0] = m.at.x - home.x + m.dir.x * along - m.dir.z * lat;
        out[1] = m.at.y - home.y + Math.max(0.05, y);
        out[2] = m.at.z - home.z + m.dir.z * along + m.dir.x * lat;
    }

    private static float kieru(Hashiru m, float t) {
        // 走り終えた幕は、上へ巻き上がって消える
        return Mth.clamp((t - m.born - m.machi - (m.to - m.from) / (float) KuriWaza.MAKU_HAYASA) / 12F, 0, 1);
    }

    private static void hashiru(Hashiru m, float t) {
        float gone = kieru(m, t);
        if (gone >= 1) return;
        double[] o = new double[3];
        float half = (float) KuriWaza.MAKU_HABA, suki = (float) KuriWaza.MAKU_SUKI, step = 0.5F;
        int rows = 7;
        float len = 1 - gone;
        for (int g = 0; g < 2; g++) {
            float a = g == 0 ? -half : m.gap + suki, z = g == 0 ? m.gap - suki : half;
            int n = Math.max(1, Mth.ceil((z - a) / step));
            for (int i = 0; i < n; i++) for (int j = 0; j < rows; j++) for (int e = 0; e < 4; e++) {
                float lat = Math.min(z, a + (i + (e == 1 || e == 2 ? 1 : 0)) * step), q = (j + (e >= 2 ? 1 : 0)) / (float) rows * len;
                nuno(m, t, lat, q, 0, o);
                float f = Mth.sin(lat * Mth.TWO_PI), near = Math.max(0, 1 - Math.abs(lat - m.gap) / 7F), k = (0.92F + 0.18F * f) * kurai;
                int c = rgb(k * (0.42F + 0.55F * TONE[0] + 0.75F * near), k * (0.42F + 0.55F * TONE[1] + 0.48F * near), k * (0.42F + 0.55F * TONE[2] + 0.22F * near));
                // 三色は一枚ずつ同じ所にある。横は 1m で一色
                float u = Mth.positiveModulo(a + i * step + 60, 3) * 32 + (e == 1 || e == 2 ? step * 32 - 0.3F : 0.3F);
                v(o[0], o[1], o[2], u, 97 + 126 * (j + (e >= 2 ? 1 : 0)) / (float) rows, c);
            }
        }
        // 竹の桟
        double[] p = new double[3];
        for (int i = 0; i < 10; i++) {
            float a = -half + i * half / 5, z = a + half / 5;
            nuno(m, t, a, 0, 0, o);
            nuno(m, t, z, 0, 0, p);
            int c = rgb(0.9F * TONE[0] + 0.25F, 0.9F * TONE[1] + 0.25F, 0.9F * TONE[2] + 0.2F);
            v(o[0], o[1] + 0.22, o[2], 384, 64, c);
            v(p[0], p[1] + 0.22, p[2], 511, 64, c);
            v(p[0], p[1] - 0.14, p[2], 511, 88, c);
            v(o[0], o[1] - 0.14, o[2], 384, 88, c);
        }
        // 切れ目の両脇に、提灯を縦に三つずつ
        float lit = Mth.clamp((t - m.born - 4) / 8F, 0, 1);
        for (int g = -1; g <= 1; g += 2) for (int j = 0; j < 3; j++) {
            nuno(m, t, m.gap + g * (suki - 0.05F), 0.18F + 0.27F * j, 0, o);
            if (gone < 0.4F) hitotsu(o[0], o[1], o[2], 0.24F, 0.70F, 0.05F * Mth.sin(t * 0.3F + j), 0.55F, 0.51F + 0.49F * lit);
        }
    }

    /** 幕に映る傀儡の影と、切れ目の灯り */
    private static void hashiruAkari(Hashiru m, float t) {
        float gone = kieru(m, t), in = Mth.clamp((t - m.born - m.machi + 4) / 10F, 0, 1) * (1 - gone);
        double[] o = new double[3];
        float suki = (float) KuriWaza.MAKU_SUKI;
        for (int j = 0; j < 3; j++) for (int g = -1; g <= 1; g += 2) {
            nuno(m, t, m.gap + g * suki, 0.18F + 0.27F * j, 0, o);
            kasaAt(o[0], o[1], o[2], 1.35F, 0xFFB860, 0.5F * (1 - gone) * Mth.clamp((t - m.born - 4) / 8F, 0, 1));
        }
        if (in <= 0) return;
        for (int i = 0; i < 6; i++) {
            // 影は、幕の上を横へ歩いていく
            float mid = Mth.positiveModulo(i * 5.67F + (t - m.born) * (i % 2 == 0 ? 0.085F : -0.065F) + m.kage % 7, 34) - 17, w = 2.1F + 0.5F * (i % 3), h = 0.30F + 0.055F * (i % 3), hop = 0.02F * Math.abs(Mth.sin(t * 0.32F + i));
            if (Math.abs(mid - m.gap) < suki + w / 2 + 0.3F || Math.abs(mid) > 17 - w / 2) continue;
            int pic = (i + m.kage) % 6;
            boolean flip = i % 2 == 1;
            for (float off : new float[] {0.05F, -0.05F}) for (int x = 0; x < 5; x++) for (int y = 0; y < 5; y++) for (int e = 0; e < 4; e++) {
                float a = (x + (e == 1 || e == 2 ? 1 : 0)) / 5F, q = (y + (e >= 2 ? 1 : 0)) / 5F;
                nuno(m, t, mid + (a - 0.5F) * w, 0.96F - h * 1.5F * (1 - q) - hop, off, o);
                v(o[0], o[1], o[2], 96 + 48 * pic + 0.5F + 47 * (flip ? 1 - a : a), 96.5F + 63 * q, rgba(0x0A0508, 0.62F * in));
            }
        }
    }
}
