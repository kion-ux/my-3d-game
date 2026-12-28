package dev.kiso.ninkai.client.yasha.tetsu;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.kiso.ninkai.entity.yasha.tetsu.Hashi;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 月の大橋。月夜の川に、誰もいないのに木が一本ずつ組み上がっていく橋。絵だけで、世界の地面には触らない。
 * <p>橋の下の川・石垣・橋脚・流し灯籠は、「目から見て足元の面に映る所」へ写し取って描く。だから本物の地面を掘らずに深さが見え、
 * 橋の上に立つ者にはきちんと隠れる（{@link #u}）。
 * <p>板は一枚ずつ別の物で、波に浮き、筋になって跳ね上がり、割れて飛び、しばらくすると戻ってきて、また橋になる。
 */
public final class Ohashi {
    static final ResourceLocation E = NkId.of("textures/yasha/ohashi.png"), KAWA = NkId.of("textures/yasha/kawa.png");
    private static final float HABA = (float) Hashi.HABA + 0.1F, NAGASA = (float) Hashi.NAGASA, ITA = 0.75F, ATSU = 0.10F, TEN = 0.10F;
    /** 川面の深さ・写す面の高さ・岸までの長さ */
    static final float KAWAZURA = 5.5F, MEN = 0.018F, KISHI = NAGASA + 1.2F;
    private static final int RETSU = Math.round(NAGASA * 2 / ITA), MAX = 7, N = RETSU * MAX, NASHI = Integer.MAX_VALUE;
    private static final float[][] KIRE = {{-HABA, -7.75F, -3.9F, 0, 3.9F, 7.75F, HABA}, {-HABA, -9.7F, -5.8F, -1.95F, 1.95F, 5.8F, 9.7F, HABA}};
    /** 親柱の並ぶ所（橋に沿って） */
    static final float[] OYA = {-NAGASA + 0.4F, -17, -5.7F, 5.7F, 17, NAGASA - 0.4F};

    private record Nami(float s, float d, int born, float k) {}

    /** 走る筋。板が跳ね上がりながら先へ */
    private record Suji(float s, float d, float fs, float fd, int born, float hayasa, float saki, float haba) {}

    /** 広がる板の壁 */
    private record Wa(float s, float d, int born, float r, float hayasa, float saki, float take) {}

    /** ひとときの光 */
    private record Pika(float s, float d, float k, int born, int life, float r, float g, float b) {}

    /** 板ごと: 来はじめる時・割れた時・戻ってくる時・割れ方（0=丸ごと 1=左が残る 2=右が残る） */
    private static final int[] KURU = new int[N], WARE = new int[N], MODORI = new int[N];
    private static final byte[] KATA = new byte[N];
    private static final List<Nami> NAMI = new ArrayList<>();
    private static final List<Suji> SUJI = new ArrayList<>();
    private static final List<Wa> WA = new ArrayList<>();
    private static final List<Pika> PIKA = new ArrayList<>();
    private static final float[] AKARI = new float[(RETSU + 1) * (MAX + 1) * 3];
    /** 月の光・水・霞の色（今・行き先） */
    private static final float[] TONE = new float[9], TONE_TO = new float[9];
    @Nullable static Vec3 home;
    @Nullable private static ClientLevel level;
    private static Vec3 j = new Vec3(0, 0, 1), m = new Vec3(1, 0, 0);
    private static int age, ana;
    private static boolean ready, kieru;
    private static float mizu, mizuO, mizuTo, tou, touO, touTo, toro, toroO, toroTo;
    /** 月の来る向き（世界）と、水に映る明るさ */
    private static Vec3 tsuki = new Vec3(0.7, 0.4, 0.6);
    private static float michi = 1, michiTo = 1;

    private Ohashi() {}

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

    /** at を橋の真ん中に、jiku の向きへ橋を架ける。ticks かけて、真ん中から両の岸へ組み上がる */
    static void kakeru(Vec3 at, Vec3 jiku, int ticks) {
        if (home != null && !kieru && home.distanceToSqr(at) < 1) return;
        clear();
        home = at;
        level = Minecraft.getInstance().level;
        j = jiku;
        m = Hashi.migi(jiku);
        for (int p = 0; p < N; p++) KURU[p] = age + 2 + Math.round((Math.abs(naka(p)) / NAGASA + 0.10F * hash(p)) * ticks);
        mizuTo = 1;
    }

    static boolean standing() {
        return home != null && !kieru;
    }

    /** 端から順に、木が夜へほどけていく */
    static void tojiru(int ticks) {
        if (home == null || kieru) return;
        kieru = true;
        for (int p = 0; p < N; p++) {
            WARE[p] = age + Math.round((1.1F - Math.abs(naka(p)) / NAGASA + 0.12F * hash(p + 5)) * ticks);
            MODORI[p] = NASHI;
            KATA[p] = 0;
        }
        mizuTo = 0;
        touTo = toroTo = 0;
    }

    static void clear() {
        home = null;
        level = null;
        kieru = false;
        ana = 0;
        Arrays.fill(KURU, NASHI);
        Arrays.fill(WARE, NASHI);
        Arrays.fill(MODORI, NASHI);
        NAMI.clear();
        SUJI.clear();
        WA.clear();
        PIKA.clear();
        mizu = mizuO = mizuTo = tou = touO = touTo = toro = toroO = toroTo = 0;
        michi = michiTo = 1;
        iro(0x9FB2DC, 0x0A1430, 0x36487A);
        System.arraycopy(TONE_TO, 0, TONE, 0, 9);
    }

    /** 月の光の色・水の色・地平の霞の色 */
    static void iro(int hikari, int mizu, int kasumi) {
        int[] c = {hikari, mizu, kasumi};
        for (int i = 0; i < 9; i++) TONE_TO[i] = (c[i / 3] >> 16 - 8 * (i % 3) & 255) / 255F;
    }

    /** 釣灯籠と、流し灯籠の灯り 0..1 */
    static void tomosu(float tsuri, float nagashi) {
        touTo = tsuri;
        toroTo = nagashi;
    }

    /** 月の向きと、水の月の道の濃さ */
    static void tsuki(Vec3 dir, float k) {
        tsuki = dir;
        michiTo = k;
    }

    /** 重い物が落ちた。板がまわりへ波打つ */
    static void nami(Vec3 at, float k) {
        if (home == null) return;
        if (NAMI.size() > 14) NAMI.removeFirst();
        NAMI.add(new Nami(s(at), d(at), age, k));
    }

    /** 板が筋になって跳ね上がって走る */
    static void suji(Vec3 at, Vec3 dir, float hayasa, float saki, float haba) {
        if (home == null) return;
        SUJI.add(new Suji(s(at), d(at), (float) dir.dot(m), (float) dir.dot(j), age, hayasa, saki, haba));
    }

    /** 板の壁が輪になって広がる */
    static void wa(Vec3 at, float r, float hayasa, float saki, float take) {
        if (home == null) return;
        WA.add(new Wa(s(at), d(at), age, r, hayasa, saki, take));
    }

    static void pika(Vec3 at, int rgb, float k, int life) {
        if (home != null) PIKA.add(new Pika(s(at), d(at), k, age, life, (rgb >> 16 & 255) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F));
    }

    /** at のまわり r の板が割れて飛ぶ。naru tick のあと、戻ってくる */
    static void waru(Vec3 at, float r, float chance, int naru) {
        if (home == null) return;
        float s0 = s(at), d0 = d(at);
        for (int p = 0; p < N; p++) {
            float ds = Math.max(0, Math.abs(yoko(p) - s0) - naga(p) / 2), dd = naka(p) - d0;
            if (aru(p) && ds * ds + dd * dd < r * r && hash(p * 31 + age) < chance) ware(p, naru, s0);
        }
    }

    private static void ware(int p, int naru, float s0) {
        if (kieru || WARE[p] != NASHI) return;
        WARE[p] = age;
        MODORI[p] = age + naru + (int) (40 * hash(p + age));
        KATA[p] = (byte) (hash(p * 7 + age) < 0.45F ? 0 : yoko(p) > s0 ? 2 : 1);
    }

    /** 線 at→at+dir*l に沿った板を抜く（大木を引き抜いた跡） */
    static void nuku(Vec3 at, Vec3 dir, float l, int naru) {
        for (float q = 0; q < l; q += 0.7F) waru(at.add(dir.scale(q)), 0.35F, 0.9F, naru);
    }

    /** その場所の、橋板の面の高さ */
    static double men(Vec3 p) {
        return home == null ? p.y : home.y + TEN;
    }

    static float s(Vec3 p) {
        return (float) ((p.x - home.x) * m.x + (p.z - home.z) * m.z);
    }

    static float d(Vec3 p) {
        return (float) ((p.x - home.x) * j.x + (p.z - home.z) * j.z);
    }

    /** 橋の上の場所。s=右 d=先 */
    static Vec3 at(double s, double y, double d) {
        return home == null ? Vec3.ZERO : home.add(m.scale(s)).add(j.scale(d)).add(0, y, 0);
    }

    static Vec3 jiku() {
        return j;
    }

    // ------------------------------------------------------------ 進む

    private static float hash(int i) {
        i = (i ^ 61) * 0x45D9F3B;
        i = (i ^ i >>> 15) * 0x45D9F3B;
        return ((i ^ i >>> 16) & 0xFFFF) / 65536F;
    }

    private static int cut(int row) {
        return KIRE[row & 1].length - 1;
    }

    private static float naka(int p) {
        return (p / MAX + 0.5F) * ITA - NAGASA;
    }

    private static float yoko(int p) {
        float[] k = KIRE[p / MAX & 1];
        int i = Math.min(p % MAX, k.length - 2);
        return (k[i] + k[i + 1]) / 2;
    }

    private static float naga(int p) {
        float[] k = KIRE[p / MAX & 1];
        int i = Math.min(p % MAX, k.length - 2);
        return k[i + 1] - k[i];
    }

    private static boolean aru(int p) {
        return p % MAX < cut(p / MAX) && age >= KURU[p] && WARE[p] == NASHI;
    }

    static void tick() {
        if (home == null) return;
        age++;
        mizuO = mizu;
        mizu += Mth.clamp(mizuTo - mizu, -0.02F, 0.03F);
        touO = tou;
        tou += Mth.clamp(touTo - tou, -0.03F, 0.025F);
        toroO = toro;
        toro += Mth.clamp(toroTo - toro, -0.02F, 0.012F);
        michi += (michiTo - michi) * 0.10F;
        for (int i = 0; i < 9; i++) TONE[i] += (TONE_TO[i] - TONE[i]) * 0.06F;
        NAMI.removeIf(n -> age - n.born > 44);
        WA.removeIf(w -> age - w.born > (w.saki - w.r) / w.hayasa + 14);
        PIKA.removeIf(q -> age - q.born > q.life);
        for (Suji q : SUJI) {
            float run = (age - q.born) * q.hayasa;
            if (run > q.saki) continue;
            // 筋の芯の板は、割れて残らない
            for (int p = 0; p < N; p++) {
                float ds = yoko(p) - q.s, dd = naka(p) - q.d, f = ds * q.fs + dd * q.fd, l = Math.abs(ds * -q.fd + dd * q.fs) - naga(p) * 0.5F * Math.abs(q.fd);
                if (f > run - q.hayasa && f <= run && l < q.haba * 0.4F && hash(p + q.born) < 0.34F) ware(p, 120, q.s + q.fs * f);
            }
        }
        SUJI.removeIf(q -> age - q.born > q.saki / q.hayasa + 14);
        ana = 0;
        for (int p = 0; p < N; p++) {
            if (WARE[p] == NASHI || kieru) continue;
            ana++;
            if (age >= MODORI[p]) {
                KURU[p] = age;
                WARE[p] = MODORI[p] = NASHI;
            }
        }
        akari();
        if (kieru && mizu <= 0.001F && age > lastWare() + 24) clear();
    }

    private static int lastWare() {
        int l = 0;
        for (int w : WARE) if (w != NASHI) l = Math.max(l, w);
        return l;
    }

    /** 板の頂点ごとの光。月・釣灯籠・ひとときの光 */
    private static void akari() {
        float fl = 0.95F + 0.05F * Mth.sin(age * 0.61F) * Mth.sin(age * 0.19F);
        for (int r = 0; r <= RETSU; r++) {
            float d = r * ITA - NAGASA;
            float[] k = KIRE[Math.min(r, RETSU - 1) & 1];
            for (int c = 0; c < k.length; c++) hikari(k[c], d, fl, (r * (MAX + 1) + c) * 3);
        }
    }

    private static final float[] L = new float[3];

    private static void hikari(float s, float d, float fl, int o) {
        float w = 0;
        if (tou > 0.01F) for (float q : OYA) for (int g = -1; g <= 1; g += 2) {
            float ds = s - g * (HABA - 0.6F), dd = d - q;
            w += tou * fl * 1.9F / (1.5F + 0.42F * (ds * ds + dd * dd));
        }
        // 月は、欄干の片側を少しだけ陰にする
        float rim = 1 - 0.12F * Mth.clamp((Math.abs(d) - 16) / 14, 0, 1);
        AKARI[o] = TONE[0] * rim + w * 1.25F;
        AKARI[o + 1] = TONE[1] * rim + w * 0.74F;
        AKARI[o + 2] = TONE[2] * rim + w * 0.34F;
        for (int i = 0; i < PIKA.size(); i++) {
            Pika p = PIKA.get(i);
            float ds = s - p.s, dd = d - p.d, u = (age - p.born) / (float) p.life, q = p.k * (1 - u) * (1 - u) / (1 + 0.16F * (ds * ds + dd * dd));
            AKARI[o] += p.r * q;
            AKARI[o + 1] += p.g * q;
            AKARI[o + 2] += p.b * q;
        }
    }

    /** 立つ物の面に当たる光。nm=月へどれだけ向いているか */
    private static int tatsu(float s, float y, float d, float nm, float k) {
        float w = 0;
        if (tou > 0.01F) for (float q : OYA) {
            float ds = Math.abs(s) - HABA + 0.6F, dd = d - q, dy = y - 1.7F;
            w += tou * 1.5F / (1.2F + 0.8F * (ds * ds + dd * dd + dy * dy));
        }
        float b = (0.42F + 0.72F * Math.max(0, nm)) * k;
        return rgb(TONE[0] * b + w * 1.25F * k, TONE[1] * b + w * 0.74F * k, TONE[2] * b + w * 0.34F * k);
    }

    // ------------------------------------------------------------ 描く

    private static float ox, oy, oz, ms, md, my;
    private static BufferBuilder b;

    private static int rgb(float r, float g, float bl) {
        return 0xFF000000 | Mth.clamp((int) (r * 255), 0, 255) << 16 | Mth.clamp((int) (g * 255), 0, 255) << 8 | Mth.clamp((int) (bl * 255), 0, 255);
    }

    private static int rgba(float r, float g, float bl, float a) {
        return Mth.clamp((int) (a * 255), 0, 255) << 24 | rgb(r, g, bl) & 0xFFFFFF;
    }

    /** 橋の場所 s=右 y=上 d=先 */
    private static void v(float s, float y, float d, float u, float w, int c) {
        b.addVertex((float) (ox + m.x * s + j.x * d), oy + y, (float) (oz + m.z * s + j.z * d)).setUv(u / 1024F, w / 512F).setColor(c);
    }

    private static float lay;

    /** 足元の面より下の場所を、目から見て面に重なる所へ写す。lay は重なりの順 */
    private static void u(float s, float y, float d, float u, float w, int c) {
        float px = (float) (ox + m.x * s + j.x * d), py = oy + y, pz = (float) (oz + m.z * s + j.z * d), men = oy + MEN + lay, k = py < men ? men / py : 1;
        b.addVertex(px * k, py < men ? men : py, pz * k).setUv(u / 1024F, w / 512F).setColor(c);
    }

    private static void begin() {
        b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
    }

    private static void end() {
        MeshData q = b.build();
        if (q != null) BufferUploader.drawWithShader(q);
        b = null;
    }

    private static void draw(Vec3 c, float pt) {
        float t = age + pt, z = Mth.lerp(pt, mizuO, mizu);
        if (c.distanceTo(home) > 170) return;
        ox = (float) (home.x - c.x);
        oy = (float) (home.y - c.y);
        oz = (float) (home.z - c.z);
        ms = (float) tsuki.dot(m);
        md = (float) tsuki.dot(j);
        my = (float) tsuki.y;
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, E);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        lay = 0;
        if (z > 0.004F) {
            RenderSystem.depthMask(false);
            begin();
            Tsuki.kaku(b, pt, Math.min(1, z * 1.4F));
            end();
        }
        boolean ue = oy + MEN < -0.08F;
        if (z > 0.004F && ue) kawa(t, z);
        if (ue) {
            RenderSystem.setShaderTexture(0, E);
            RenderSystem.depthMask(true);
            begin();
            shita(t, z);
            end();
        }
        RenderSystem.depthMask(true);
        begin();
        if (z > 0.004F) tooi(z);
        yuka(t);
        rankan(t);
        end();
        RenderSystem.depthMask(false);
        begin();
        kage(t, pt, z);
        end();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    // ------------------------------------------------------------ 川

    private static final float[] OBI = {-150, -112, -82, -60, -44, -32, -23, -16, -11, 0, 11, 16, 23, 32, 44, 60, 82, 112, 150};
    private static final int MASU = 14;

    /** 岸までの長さ。橋から離れるほど、川は広がる */
    private static float kishi(float s) {
        return KISHI + 1.15F * Math.max(0, Math.abs(s) - 13);
    }

    private static void kawa(float t, float z) {
        // 目の下の川面までの深さと、面からの高さの比
        float e = -(oy + MEN), k = (e + MEN + KAWAZURA) / e, es = eyeS(), ed = eyeD();
        RenderSystem.depthMask(true);
        begin();
        for (int i = 0; i + 1 < OBI.length; i++) for (int q = 0; q < MASU; q++) {
            float s0 = OBI[i], s1 = OBI[i + 1], a = q / (float) MASU * 2 - 1, c = (q + 1) / (float) MASU * 2 - 1;
            mizuiro(s0, a * kishi(s0), es, ed, k, z);
            mizuiro(s1, a * kishi(s1), es, ed, k, z);
            mizuiro(s1, c * kishi(s1), es, ed, k, z);
            mizuiro(s0, c * kishi(s0), es, ed, k, z);
        }
        end();
        RenderSystem.setShaderTexture(0, KAWA);
        RenderSystem.depthMask(false);
        begin();
        for (int l = 0; l < 2; l++) {
            float h = l == 0 ? 17 : 7.3F, us = t * (l == 0 ? 0.0022F : 0.0051F), ud = t * (l == 0 ? 0.0009F : -0.0016F);
            for (int i = 0; i + 1 < OBI.length; i++) for (int q = 0; q < MASU; q++) {
                float s0 = OBI[i], s1 = OBI[i + 1], a = q / (float) MASU * 2 - 1, c = (q + 1) / (float) MASU * 2 - 1;
                sazanami(s0, a * kishi(s0), es, ed, k, h, us, ud, l, z);
                sazanami(s1, a * kishi(s1), es, ed, k, h, us, ud, l, z);
                sazanami(s1, c * kishi(s1), es, ed, k, h, us, ud, l, z);
                sazanami(s0, c * kishi(s0), es, ed, k, h, us, ud, l, z);
            }
        }
        end();
        RenderSystem.setShaderTexture(0, E);
        begin();
        tsukimichi(t, es, ed, k, z);
        end();
    }

    private static float eyeS() {
        return (float) (-ox * m.x - oz * m.z);
    }

    private static float eyeD() {
        return (float) (-ox * j.x - oz * j.z);
    }

    /** 目から見て、月の方の水ほど明るい */
    private static float tsukiake(float s, float d, float es, float ed) {
        float x = s - es, y = d - ed, l = Mth.sqrt(x * x + y * y) + 0.01F, h = Mth.sqrt(ms * ms + md * md) + 0.001F, c = (x * ms + y * md) / (l * h);
        return c <= 0 ? 0 : (float) Math.pow(c, 9) * l / (l + 16);
    }

    private static void mizuiro(float s, float d, float es, float ed, float k, float z) {
        float x = s - es, y = d - ed, l = Mth.sqrt(x * x + y * y) * k, far = l / (l + 90), g = tsukiake(s, d, es, ed) * michi;
        float a = 0.30F + 0.70F * far;
        v(s, MEN, d, 592, 400, rgba(Mth.lerp(far, TONE[3], TONE[6] * 0.9F) + g * 0.34F * TONE[0], Mth.lerp(far, TONE[4], TONE[7] * 0.9F) + g * 0.36F * TONE[1], Mth.lerp(far, TONE[5], TONE[8] * 0.95F) + g * 0.36F * TONE[2], z * Math.max(a, 0.97F)));
    }

    private static void sazanami(float s, float d, float es, float ed, float k, float h, float us, float ud, int l, float z) {
        float qs = es + (s - es) * k, qd = ed + (d - ed) * k, r = Mth.sqrt((qs - es) * (qs - es) + (qd - ed) * (qd - ed)), g = tsukiake(s, d, es, ed) * michi, f = 1 / (1 + r * (l == 0 ? 0.010F : 0.030F));
        b.addVertex((float) (ox + m.x * s + j.x * d), oy + MEN + 0.0006F * (l + 1), (float) (oz + m.z * s + j.z * d)).setUv(qd / h + ud, qs / h + us)
            .setColor(rgba(TONE[0] * (0.40F + 0.8F * g), TONE[1] * (0.42F + 0.8F * g), TONE[2] * (0.50F + 0.7F * g), z * f * (0.16F + 0.62F * g)));
    }

    /** 水の上の、月の道。ひとつずつ瞬く、横に長いきらめき */
    private static void tsukimichi(float t, float es, float ed, float k, float z) {
        float h = Mth.sqrt(ms * ms + md * md);
        if (h < 0.05F || michi < 0.02F) return;
        float fs = ms / h, fd = md / h;
        for (int i = 0; i < 420; i++) {
            float life = 16 + 22 * hash(i), c = t / life + hash(i + 900), n = Mth.floor(c), q = c - n;
            int sd = i * 131 + (int) n * 7919;
            float r = 6.5F * (float) Math.pow(46, hash(sd)), g = (hash(sd + 1) + hash(sd + 2) + hash(sd + 3) - 1.5F) * 1.3F, w = g * (1.0F + 0.115F * r), ln = 0.30F + 0.030F * r, th = ln * 0.15F * (0.4F + r / (KAWAZURA + 1.6F));
            float qs = es + fs * r - fd * w, qd = ed + fd * r + fs * w, ps = es + (qs - es) / k, pd = ed + (qd - ed) / k;
            if (Math.abs(pd) > kishi(ps) - 0.1F || Math.abs(ps) > 148) continue;
            float a = z * michi * Mth.sin(q * Mth.PI) * (1 - 0.45F * Math.abs(g)), hs = ln / k, ht = th / k, u = 608, v = hash(sd + 4) < 0.5F ? 384 : 400;
            int col = rgba(0.72F + 0.5F * TONE[0], 0.74F + 0.4F * TONE[1], 0.70F + 0.3F * TONE[2], a);
            float y = MEN + 0.0030F;
            v(ps - fs * ht + -fd * -hs, y, pd - fd * ht + fs * -hs, u, v + 16, col);
            v(ps - fs * ht + -fd * hs, y, pd - fd * ht + fs * hs, u + 64, v + 16, col);
            v(ps + fs * ht + -fd * hs, y, pd + fd * ht + fs * hs, u + 64, v, col);
            v(ps + fs * ht + -fd * -hs, y, pd + fd * ht + fs * -hs, u, v, col);
        }
    }

    // ------------------------------------------------------------ 橋の下

    private static final float[] HASHIRA_D = {-25, -15, -5, 5, 15, 25}, HASHIRA_S = {-10.4F, -3.5F, 3.5F, 10.4F};

    private static void shita(float t, float z) {
        float es = eyeS(), ed = eyeD();
        lay = 0.006F;
        if (z > 0.004F) {
            ishigaki(es, ed, z);
            nagashi(t, es, ed, z);
        }
        // 橋脚は、遠い列から
        Integer[] o = {0, 1, 2, 3, 4, 5};
        Arrays.sort(o, (a, c) -> Float.compare(Math.abs(HASHIRA_D[c] - ed), Math.abs(HASHIRA_D[a] - ed)));
        for (int i : o) {
            float d = HASHIRA_D[i], up = kumi(d, 0, t);
            if (up <= 0) continue;
            float base = -KAWAZURA - 6 * (1 - up);
            lay += 0.0010F;
            Integer[] p = {0, 1, 2, 3};
            Arrays.sort(p, (a, c) -> Float.compare(Math.abs(HASHIRA_S[c] - es), Math.abs(HASHIRA_S[a] - es)));
            for (int q : p) {
                float s = HASHIRA_S[q];
                // 水に映る影
                hashiraShita(s, d, -KAWAZURA, -KAWAZURA - 3.2F, es, ed, 0.25F, 0.55F * z);
                hashiraShita(s, d, -0.4F, Math.max(base, -KAWAZURA), es, ed, 1, 1);
            }
            // 貫と、大桁
            yokogi(d, -2.7F, 0.30F, es, ed);
            yokogi(d, -0.55F, 0.42F, es, ed);
        }
        lay += 0.002F;
        // 橋の縁の大桁
        for (int g = -1; g <= 1; g += 2) for (int i = 0; i < 12; i++) {
            float d0 = -NAGASA + i * NAGASA / 6, d1 = d0 + NAGASA / 6;
            if (kumi((d0 + d1) / 2, 0.03F, t) <= 0.6F || (es - g * HABA) * g < 0) continue;
            float s = g * (HABA + 0.02F);
            int c = tatsu(s, 1, d0, g * ms, 0.62F), e = tatsu(s, 1, d0, g * ms, 0.26F);
            u(s, MEN, d0, 640, 1, c);
            u(s, MEN, d1, 768, 1, c);
            u(s, -0.85F, d1, 768, 63, e);
            u(s, -0.85F, d0, 640, 63, e);
        }
    }

    /** その列の板が揃って、木が来ているか 0..1 */
    private static float kumi(float d, float late, float t) {
        int r = Mth.clamp((int) ((d + NAGASA) / ITA), 0, RETSU - 1) * MAX + 2;
        if (KURU[r] == NASHI) return 0;
        float q = Mth.clamp((t - KURU[r] - late * 100 + 6) / 12F, 0, 1);
        if (kieru) q = Math.min(q, Mth.clamp((WARE[r] - t) / 10F + 1, 0, 1));
        return q * q * (3 - 2 * q);
    }

    private static void hashiraShita(float s, float d, float y0, float y1, float es, float ed, float k, float a) {
        float r = 0.42F, v0 = 64, v1 = 64 + Math.min(63, (y0 - y1) * 12);
        for (int f = 0; f < 4; f++) {
            float ns = f == 0 ? 1 : f == 1 ? -1 : 0, nd = f == 2 ? 1 : f == 3 ? -1 : 0;
            if ((es - s - ns * r) * ns + (ed - d - nd * r) * nd <= 0) continue;
            int c0 = tatsu(s, 1, d, ns * ms + nd * md, 0.55F * k), c1 = tatsu(s, 1, d, ns * ms + nd * md, 0.80F * k);
            c0 = c0 & 0xFFFFFF | (int) (a * 255) << 24;
            c1 = c1 & 0xFFFFFF | (int) (a * (k < 1 ? 0.1F : 1) * 255) << 24;
            float ps = -nd * r, pd = ns * r, w = 640 + 32 * f;
            u(s + ns * r - ps, y0, d + nd * r - pd, w, v0, c0);
            u(s + ns * r + ps, y0, d + nd * r + pd, w + 20, v0, c0);
            u(s + ns * r + ps, y1, d + nd * r + pd, w + 20, v1, c1);
            u(s + ns * r - ps, y1, d + nd * r - pd, w, v1, c1);
        }
    }

    private static void yokogi(float d, float y, float h, float es, float ed) {
        int g = ed > d ? 1 : -1;
        for (int i = 0; i < 4; i++) {
            float s0 = -HABA + i * HABA / 2, s1 = s0 + HABA / 2;
            int c = tatsu(s0, 1, d, g * md, 0.62F), e = tatsu(s0, 1, d, g * md, 0.34F);
            u(s0, y + h, d + g * 0.3F, 640, 2, c);
            u(s1, y + h, d + g * 0.3F, 768, 2, c);
            u(s1, y - h, d + g * 0.3F, 768, 30, e);
            u(s0, y - h, d + g * 0.3F, 640, 30, e);
        }
    }

    private static void ishigaki(float es, float ed, float z) {
        for (int g = -1; g <= 1; g += 2) for (int i = 0; i + 1 < OBI.length; i++) for (int q = 0; q < 2; q++) {
            float s0 = OBI[i], s1 = OBI[i + 1], d0 = g * kishi(s0), d1 = g * kishi(s1), y0 = -q * KAWAZURA / 2, y1 = y0 - KAWAZURA / 2, l = Math.min(255, Math.abs(s1 - s0) * 11);
            float n = 0.5F + 0.5F * -g * md;
            int a = kasumu(tatsu(99, 1, 99, n - 0.2F * q, 0.62F - 0.10F * q), s0, d0, es, ed, z), c = kasumu(tatsu(99, 1, 99, n - 0.2F * q, 0.62F - 0.10F * q), s1, d1, es, ed, z);
            u(s0, y0, d0, 256, 128 + 32 * q, a);
            u(s1, y0, d1, 256 + l, 128 + 32 * q, c);
            u(s1, y1, d1, 256 + l, 160 + 32 * q, c);
            u(s0, y1, d0, 256, 160 + 32 * q, a);
        }
        lay += 0.001F;
    }

    /** 遠いほど、地平の霞の色へ */
    private static int kasumu(int c, float s, float d, float es, float ed, float z) {
        float l = Mth.sqrt((s - es) * (s - es) + (d - ed) * (d - ed)), f = Mth.clamp(l / 190, 0, 0.75F);
        return rgba(Mth.lerp(f, (c >> 16 & 255) / 255F, TONE[6]), Mth.lerp(f, (c >> 8 & 255) / 255F, TONE[7]), Mth.lerp(f, (c & 255) / 255F, TONE[8]), z);
    }

    private static final int TORO = 64;
    private static final float[][] TO = new float[TORO][3];

    /** 流し灯籠。二の段から、上流の闇の方から次々に来る */
    private static void nagashi(float t, float es, float ed, float z) {
        float k = Mth.lerp(t - age, toroO, toro);
        if (k <= 0.004F) return;
        for (int i = 0; i < TORO; i++) {
            float w = 190, s = ((hash(i) * w + t * (0.030F + 0.014F * hash(i + 50))) % w) - w / 2, l = (hash(i + 100) * 2 - 1) * 0.86F;
            TO[i][0] = s;
            TO[i][1] = l * kishi(s) * 0.96F + 0.6F * Mth.sin(t * 0.013F + i * 2.1F);
            TO[i][2] = i;
        }
        Arrays.sort(TO, (a, c) -> Float.compare(kyori(c, es, ed), kyori(a, es, ed)));
        for (float[] q : TO) {
            int i = (int) q[2];
            float s = q[0], d = q[1], y = -KAWAZURA + 0.05F * Mth.sin(t * 0.07F + i), on = Mth.clamp(k * 1.5F - 0.5F * hash(i + 7), 0, 1) * Mth.clamp((95 - Math.abs(s)) / 10, 0, 1), fl = 0.90F + 0.10F * Mth.sin(t * 0.5F + i * 3);
            if (on <= 0.01F) continue;
            float r = Mth.sqrt(kyori(q, es, ed)) + 0.1F, fs = (s - es) / r, fd = (d - ed) / r, h = 0.34F, near = 1 / (1 + r * 0.004F);
            lay += 0.00004F;
            // 水に落ちる灯の筋と、暈
            int hi = rgba(1.5F, 0.72F, 0.28F, 0.44F * on * fl * z), no = rgba(1.5F, 0.62F, 0.22F, 0);
            float n = 0.20F, f = 1.6F + r * 0.10F;
            u(s - fd * -n, y, d + fs * -n, 612, 392, hi);
            u(s - fd * n, y, d + fs * n, 668, 392, hi);
            u(s - fd * n * 0.6F - fs * f, y - 0.001F, d + fs * n * 0.6F - fd * f, 668, 392, no);
            u(s - fd * -n * 0.6F - fs * f, y - 0.001F, d + fs * -n * 0.6F - fd * f, 612, 392, no);
            float a = i * 0.7F + t * 0.004F, ca = Mth.cos(a), sa = Mth.sin(a);
            for (int e = 0; e < 4; e++) {
                float ns = e == 0 ? ca : e == 1 ? -sa : e == 2 ? -ca : sa, nd = e == 0 ? sa : e == 1 ? ca : e == 2 ? -sa : -ca;
                if ((es - s) * ns + (ed - d) * nd <= 0.2F) continue;
                float cs = s + ns * h, cd = d + nd * h, ps = -nd * h, pd = ns * h;
                int c = rgba(1.10F * fl, 0.98F * fl * near + 0.04F, 0.86F * fl * near, on * z), g = rgba(0.30F, 0.22F, 0.20F, on * z);
                u(cs - ps, y + 0.86F, cd - pd, 896, 0, c);
                u(cs + ps, y + 0.86F, cd + pd, 960, 0, c);
                u(cs + ps, y + 0.14F, cd + pd, 960, 64, c);
                u(cs - ps, y + 0.14F, cd - pd, 896, 64, c);
                u(cs - ps * 1.3F, y + 0.14F, cd - pd * 1.3F, 960, 0, g);
                u(cs + ps * 1.3F, y + 0.14F, cd + pd * 1.3F, 1024, 0, g);
                u(cs + ps * 1.3F, y, cd + pd * 1.3F, 1024, 12, g);
                u(cs - ps * 1.3F, y, cd - pd * 1.3F, 960, 12, g);
            }
        }
    }

    private static float kyori(float[] q, float es, float ed) {
        return (q[0] - es) * (q[0] - es) + (q[1] - ed) * (q[1] - ed);
    }

    // ------------------------------------------------------------ 遠くの山と、岸の葦

    private static void tooi(float z) {
        for (int l = 0; l < 2; l++) {
            float r = l == 0 ? 128 : 108, h = l == 0 ? 30 : 17, y = -4 - 10 * (1 - z), f = l == 0 ? 0.62F : 0.34F;
            int n = 32;
            for (int i = 0; i < n; i++) {
                float a0 = i * Mth.TWO_PI / n + l, a1 = a0 + Mth.TWO_PI / n, u0 = 512 + (i % 8) * 64, v0 = l == 0 ? 288 : 192;
                float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1), g0 = Math.max(0, c0 * ms + s0 * md), g1 = Math.max(0, c1 * ms + s1 * md);
                v(c0 * r, y + h, s0 * r, u0, v0, yamairo(f, g0, 0));
                v(c1 * r, y + h, s1 * r, u0 + 64, v0, yamairo(f, g1, 0));
                v(c1 * r, y, s1 * r, u0 + 64, v0 + 95.5F, yamairo(f, g1, 1));
                v(c0 * r, y, s0 * r, u0, v0 + 95.5F, yamairo(f, g0, 1));
            }
        }
        // 岸の野。月の下で、霞へ溶けてゆく
        for (int g = -1; g <= 1; g += 2) for (int i = 0; i + 1 < OBI.length; i++) for (int q = 0; q < 4; q++) {
            float s0 = OBI[i], s1 = OBI[i + 1], a = NO[q], e = NO[q + 1];
            no(s0, g * (kishi(s0) + a), z);
            no(s1, g * (kishi(s1) + a), z);
            no(s1, g * (kishi(s1) + e), z);
            no(s0, g * (kishi(s0) + e), z);
        }
        // 岸の縁の葦
        for (int g = -1; g <= 1; g += 2) for (int i = 0; i + 1 < OBI.length; i++) {
            if (OBI[i] >= -11 && OBI[i] < 11) continue;
            int n = Math.max(1, Math.round((OBI[i + 1] - OBI[i]) / 9));
            for (int q = 0; q < n; q++) {
                float s0 = Mth.lerp(q / (float) n, OBI[i], OBI[i + 1]), s1 = Mth.lerp((q + 1) / (float) n, OBI[i], OBI[i + 1]);
                if (Math.min(Math.abs(s0), Math.abs(s1)) < 12) if (Math.abs(s0) < Math.abs(s1)) s0 = Math.signum(s1) * 12.4F;
                else s1 = Math.signum(s0) * 12.4F;
                float u0 = 512 + (Math.abs(i * 37 + q * 53 + g * 11) % 3) * 128, l = Math.min(255, Math.abs(s1 - s0) * 24), h = 2.5F * z;
                int c = tatsu(99, 1, 99, 0.2F, 0.8F), e = tatsu(99, 1, 99, 0, 0.5F);
                v(s0, h, g * (kishi(s0) + 0.3F), u0, 129, c);
                v(s1, h, g * (kishi(s1) + 0.3F), u0 + l, 129, c);
                v(s1, 0, g * (kishi(s1) + 0.3F), u0 + l, 191, e);
                v(s0, 0, g * (kishi(s0) + 0.3F), u0, 191, e);
            }
        }
    }

    private static final float[] NO = {0, 7, 20, 48, 118};

    private static void no(float s, float d, float z) {
        float l = Mth.sqrt(s * s + d * d), f = Mth.clamp((l - 30) / 85, 0, 1), k = 0.16F + 0.04F * Mth.sin(s * 0.7F + d * 0.31F);
        v(s, MEN - 0.004F, d, 592, 400, rgba(Mth.lerp(f, TONE[0] * k * 0.8F, TONE[6] * 1.5F), Mth.lerp(f, TONE[1] * k, TONE[7] * 1.4F), Mth.lerp(f, TONE[2] * k * 0.9F, TONE[8] * 1.25F), z));
    }

    /** 山の色。根元ほど霞に溶け、月の下はほのかに明るい */
    private static int yamairo(float f, float g, float low) {
        float q = Mth.clamp(f + 0.45F * low, 0, 1), k = 0.70F + 0.5F * g * g * g;
        return rgb(Mth.lerp(q, TONE[0] * 0.7F, TONE[6] * 1.9F) * k, Mth.lerp(q, TONE[1] * 0.7F, TONE[7] * 1.7F) * k, Mth.lerp(q, TONE[2] * 0.75F, TONE[8] * 1.45F) * k);
    }

    // ------------------------------------------------------------ 橋板

    /** 上がり・長い軸の傾き・短い軸の傾き・横回り・横へのずれ・先へのずれ・大きさ */
    private static final float[] Y = new float[7];

    private static void yure(int p, float s, float d, float t) {
        Arrays.fill(Y, 0);
        Y[6] = 1;
        for (int i = 0; i < NAMI.size(); i++) {
            Nami n = NAMI.get(i);
            float l = Mth.sqrt((s - n.s) * (s - n.s) + (d - n.d) * (d - n.d)), q = t - n.born - l * 0.50F;
            if (q <= 0 || q > 15) continue;
            float h = n.k * 0.30F * Mth.sin(q * 0.60F) * (float) Math.exp(-q * 0.22F - l * 0.13F);
            Y[0] += Math.max(0, h);
            Y[1] += h * 0.5F * Math.signum(d - n.d);
        }
        for (int i = 0; i < SUJI.size(); i++) {
            Suji n = SUJI.get(i);
            float ds = s - n.s, dd = d - n.d, f = ds * n.fs + dd * n.fd, l = Math.max(0, Math.abs(ds * -n.fd + dd * n.fs) - naga(p) * 0.45F * Math.abs(n.fd)), run = (t - n.born) * n.hayasa;
            if (f < -0.6F || f > n.saki || l > n.haba + 0.9F) continue;
            float q = (run - f) / n.hayasa;
            if (q <= 0 || q > 12) continue;
            float w = 1 - l / (n.haba + 0.9F), h = Mth.sin(q / 12 * Mth.PI) * w * (2.2F + 1.2F * hash(p));
            Y[0] += h;
            Y[1] += (hash(p + 3) - 0.3F) * 2.6F * Mth.sin(q / 12 * Mth.PI) * w;
            Y[2] += (hash(p + 4) - 0.5F) * 1.2F * Mth.sin(q / 12 * Mth.PI) * w;
        }
        for (int i = 0; i < WA.size(); i++) {
            Wa n = WA.get(i);
            float ds = s - n.s, dd = d - n.d, l = Mth.sqrt(ds * ds + dd * dd), r = n.r + (t - n.born) * n.hayasa, q = (r - l) / 1.7F;
            if (q < -0.5F || q > 1.5F || l < n.r - 0.4F || l > n.saki) continue;
            float w = Mth.sin((q + 0.5F) / 2 * Mth.PI) * Math.min(1, (n.saki - l) / 4);
            Y[0] += w * n.take * (0.85F + 0.3F * hash(p));
            Y[1] += w * 1.25F * dd / (l + 0.1F);
            Y[2] += w * 0.45F * ds / (l + 0.1F);
        }
    }

    private static final float[][] KADO = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
    private static final float[][] P = new float[8][3];

    private static void yuka(float t) {
        for (int r = 0; r < RETSU; r++) {
            float[] k = KIRE[r & 1];
            for (int c = 0; c + 1 < k.length; c++) {
                int p = r * MAX + c;
                if (t < KURU[p]) continue;
                float s = (k[c] + k[c + 1]) / 2, hs = (k[c + 1] - k[c]) / 2 - 0.015F, d = (r + 0.5F) * ITA - NAGASA, q = (t - KURU[p]) / 13F;
                int kata = 0;
                yure(p, s, d, t);
                if (q < 1) {
                    // 夜の中から、回りながら来て、はまる
                    float o = 1 - q, e = o * o * (1 + 1.2F * o), g = hash(p + 11) < 0.5F ? -1 : 1;
                    Y[0] += e * (4.5F + 3 * hash(p + 1)) - 0.4F * Mth.sin(q * Mth.PI) * o;
                    Y[1] += e * 3.4F * g;
                    Y[2] += e * (hash(p + 2) - 0.5F) * 2.2F;
                    Y[3] += e * (hash(p + 6) - 0.5F) * 3;
                    Y[4] += e * (hash(p + 8) - 0.5F) * 7;
                    Y[5] += e * (hash(p + 9) - 0.5F) * 7;
                    Y[6] = Math.min(1, q * 3.2F);
                } else if (q < 1.6F) Y[0] += 0.05F * Mth.sin((q - 1) / 0.6F * Mth.PI);
                if (t >= WARE[p]) {
                    float w = t - WARE[p];
                    if (KATA[p] != 0) {
                        kata = KATA[p];
                        // 残った半分は、先が少し垂れる
                        Y[2] += (kata == 1 ? 1 : -1) * 0.10F;
                        if (w < 20) tobu(p, s, hs, d, w, t, kata);
                    } else {
                        if (w > 26) continue;
                        toblift(p, w);
                    }
                }
                ita(p, s, hs, d, kata);
            }
        }
        ashiba(t);
    }

    private static void toblift(int p, float w) {
        Y[0] += w * (0.42F + 0.22F * hash(p + 21)) - 0.030F * w * w;
        Y[1] += w * (hash(p + 22) - 0.5F) * 0.70F;
        Y[2] += w * (hash(p + 23) - 0.5F) * 0.40F;
        Y[3] += w * (hash(p + 24) - 0.5F) * 0.30F;
        Y[4] += w * (hash(p + 25) - 0.5F) * 0.34F;
        Y[5] += w * (hash(p + 26) - 0.5F) * 0.34F;
        Y[6] = Mth.clamp((26 - w) / 8, 0, 1);
    }

    /** 折れて飛ぶ方の半分 */
    private static void tobu(int p, float s, float hs, float d, float w, float t, int kata) {
        float[] keep = Y.clone();
        toblift(p, w);
        ita(p, s, hs, d, 3 - kata);
        System.arraycopy(keep, 0, Y, 0, 7);
    }

    /** 板一枚。kata: 0=丸ごと 1=左の半分だけ 2=右の半分だけ */
    private static void ita(int p, float s, float hs, float d, int kata) {
        boolean ugoku = Y[0] != 0 || Y[1] != 0 || Y[2] != 0 || Y[3] != 0 || Y[6] != 1;
        float hd = (ITA / 2 - 0.012F) * Y[6], hh = ATSU * Y[6], h = hs * Y[6], y = TEN + Y[0];
        float ca = Mth.cos(Y[1]), sa = Mth.sin(Y[1]), cb = Mth.cos(Y[2]), sb = Mth.sin(Y[2]), cy = Mth.cos(Y[3]), sy = Mth.sin(Y[3]);
        for (int i = 0; i < 8; i++) {
            float x = KADO[i & 3][0] * h, z = KADO[i & 3][1] * hd, w = i < 4 ? 0 : -hh;
            if (ugoku) {
                float w1 = w * ca - z * sa, z1 = w * sa + z * ca, x1 = x * cb - w1 * sb, w2 = x * sb + w1 * cb;
                x = x1 * cy - z1 * sy;
                z = x1 * sy + z1 * cy;
                w = w2;
            }
            P[i][0] = s + Y[4] + x;
            P[i][1] = y + w;
            P[i][2] = d + Y[5] + z;
        }
        int tex = (int) (hash(p + 40) * 16), row = p / MAX, c = p % MAX, o = (row * (MAX + 1) + c) * 3;
        float u0, v0, l = Math.min(127, hs * 2 * 32.5F);
        if (kata != 0) {
            int e = (int) (hash(p + 41) * 8);
            u0 = 256 + 128 * (e % 2);
            v0 = 24 * (e / 2);
            l = 127;
        } else {
            u0 = 128 * (tex % 2);
            v0 = 24 * (tex / 2);
        }
        // 遠い板は、縮めた絵で。月明かりの木目がちらつかない
        float lx = (float) (ox + m.x * s + j.x * d), lz = (float) (oz + m.z * s + j.z * d), lod = 1;
        if (kata == 0 && lx * lx + lz * lz + oy * oy > 15 * 15) {
            lod = 0.25F;
            u0 = u0 * 0.25F;
            v0 = 448 + v0 * 0.25F;
            l *= 0.25F;
        }
        float shade = 0.84F + 0.26F * hash(p + 42), nm = ugoku ? 0.75F + 0.35F * (ca * cb) + 0.25F * (sa * md - sb * ms) : 1.06F;
        shade *= Math.max(0.35F, nm);
        // 上の面。高く上がった板ほど、月を受けて光る
        float bright = shade * (1 + Math.min(0.5F, Y[0] * 0.12F));
        int c0 = lit(o, bright), c1 = lit(o + 3, bright), c2 = c1, c3 = c0;
        boolean left = kata == 2;
        float ua = left ? u0 + l : u0 + 0.5F * lod, ub = left ? u0 + 0.5F : u0 + l;
        q(0, 1, 2, 3, ua, v0 + 0.3F * lod, ub, v0 + 23.7F * lod, c0, c1, c2, c3);
        if (!ugoku && ana == 0) return;
        int e0 = lit(o, shade * 0.50F), e1 = lit(o + 3, shade * 0.50F), k0 = lit(o, shade * 0.26F);
        q(0, 1, 5, 4, ua, v0 + 18 * lod, ub, v0 + 23.5F * lod, e0, e1, e1, e0);
        q(3, 2, 6, 7, ua, v0 + 18 * lod, ub, v0 + 23.5F * lod, e0, e1, e1, e0);
        if (kata != 2) q(0, 3, 7, 4, u0 + lod, v0 + 2 * lod, u0 + 5 * lod, v0 + 20 * lod, e0, e0, e0, e0);
        if (kata != 1) q(1, 2, 6, 5, u0 + lod, v0 + 2 * lod, u0 + 5 * lod, v0 + 20 * lod, e1, e1, e1, e1);
        if (ugoku) q(4, 5, 6, 7, ua, v0 + 0.3F * lod, ub, v0 + 23.7F * lod, k0, k0, k0, k0);
    }

    private static int lit(int o, float k) {
        return rgb(AKARI[o] * k, AKARI[o + 1] * k, AKARI[o + 2] * k);
    }

    private static void q(int a, int b0, int c, int d, float u0, float v0, float u1, float v1, int ca, int cb, int cc, int cd) {
        v(P[a][0], P[a][1], P[a][2], u0, v0, ca);
        v(P[b0][0], P[b0][1], P[b0][2], u1, v0, cb);
        v(P[c][0], P[c][1], P[c][2], u1, v1, cc);
        v(P[d][0], P[d][1], P[d][2], u0, v1, cd);
    }

    /** 欄干の外へ出た者の足元には、板がついて来る */
    private static void ashiba(float t) {
        if (level == null || kieru) return;
        for (Player e : level.players()) {
            float s = s(e.position()), d = d(e.position());
            if (Math.abs(s) < HABA && Math.abs(d) < NAGASA || Math.abs(d) > kishi(s) || Math.abs(s) > 60) continue;
            int r = Mth.floor((d + NAGASA) / ITA), c = Mth.floor(s / 2.4F);
            for (int i = -4; i <= 4; i++) for (int k = -1; k <= 1; k++) {
                float cd = (r + i + 0.5F) * ITA - NAGASA, cs = (c + k + 0.5F) * 2.4F, l = Mth.sqrt((cs - s) * (cs - s) * 0.5F + (cd - d) * (cd - d));
                if (Math.abs(cs) < HABA + 1.2F && Math.abs(cd) < NAGASA || l > 2.6F) continue;
                Arrays.fill(Y, 0);
                float up = Mth.clamp((2.6F - l) / 1.1F, 0, 1);
                Y[0] = -0.7F * (1 - up) * (1 - up) + 0.03F * Mth.sin(t * 0.2F + i * 2 + k);
                Y[6] = 0.3F + 0.7F * up;
                Y[1] = (1 - up) * 1.4F * Math.signum(cd - d);
                ita(Mth.clamp(r + i, 0, RETSU - 1) * MAX + 2, cs, 1.19F, cd, 0);
            }
        }
    }

    // ------------------------------------------------------------ 欄干

    private static void rankan(float t) {
        for (int g = -1; g <= 1; g += 2) {
            float s = g * (HABA - 0.05F);
            for (int i = 0; i < OYA.length; i++) {
                float up = kumi(OYA[i], 0.12F, t);
                if (up > 0) oyabashira(s, OYA[i], up, g, t);
                if (i + 1 == OYA.length) break;
                int n = 3;
                for (int k = 0; k < n; k++) {
                    float d0 = Mth.lerp(k / (float) n, OYA[i], OYA[i + 1]), d1 = Mth.lerp((k + 1) / (float) n, OYA[i], OYA[i + 1]), dm = (d0 + d1) / 2, w = kumi(dm, 0.16F, t);
                    if (w <= 0) continue;
                    float y = furue(s, dm, t) + 5 * (1 - w) * (1 - w), a = (1 - w) * 2 * g;
                    // 架木・平桁・地覆
                    keta(s, y + 1.26F, d0, d1, 0.13F, 0.11F, 256, 96, a, g);
                    keta(s, y + 0.80F, d0, d1, 0.09F, 0.09F, 384, 96, a, g);
                    keta(s, y + 0.24F, d0, d1, 0.13F, 0.13F, 384, 96, a, g);
                    if (k > 0) tsuka(s, y + 0.04F, d0, 0.16F, 1.40F, g);
                    for (int f = 1; f < 4; f++) tsuka(s, y + 0.30F, Mth.lerp(f / 4F, d0, d1), 0.075F, 0.46F, g);
                    tsuka(s, y + 0.86F, dm, 0.10F, 0.34F, g);
                }
            }
        }
    }

    /** 橋が鳴る時の、欄干の震え */
    private static float furue(float s, float d, float t) {
        float h = 0;
        for (int i = 0; i < NAMI.size(); i++) {
            Nami n = NAMI.get(i);
            float l = Mth.sqrt((s - n.s) * (s - n.s) + (d - n.d) * (d - n.d)), q = t - n.born - l * 0.5F;
            if (q > 0 && q < 15) h += n.k * 0.16F * Math.abs(Mth.sin(q * 0.9F)) * (float) Math.exp(-q * 0.25F - l * 0.13F);
        }
        return h;
    }

    /** 橋に沿った角材。横の面三つ */
    private static void keta(float s, float y, float d0, float d1, float w, float h, float u, float v, float a, int g) {
        float ca = Mth.cos(a) * 0.5F, sa = Mth.sin(a) * 0.5F, dm = (d0 + d1) / 2, l = d1 - d0, s0 = s - sa * l, s1 = s + sa * l, e0 = dm - ca * l, e1 = dm + ca * l;
        int ue = tatsu(s, y, dm, Math.max(0.25F, my) + 0.35F, 1), soto = tatsu(s, y, dm, g * ms, 0.86F), uchi = tatsu(s, y, dm, -g * ms, 0.86F), low = tatsu(s, y, dm, 0, 0.45F);
        men(s0 - w, y + h, e0, s0 + w, y + h, e0, s1 + w, y + h, e1, s1 - w, y + h, e1, u, v + 6, u + 128, v + 14, ue);
        men(s0 + g * w, y + h, e0, s1 + g * w, y + h, e1, s1 + g * w, y - h, e1, s0 + g * w, y - h, e0, u, v + 30, u + 128, v + 1, soto);
        men(s0 - g * w, y + h, e0, s1 - g * w, y + h, e1, s1 - g * w, y - h, e1, s0 - g * w, y - h, e0, u, v + 30, u + 128, v + 1, uchi);
        men(s0 - w, y - h, e0, s0 + w, y - h, e0, s1 + w, y - h, e1, s1 - w, y - h, e1, u, v + 26, u + 128, v + 31, low);
    }

    /** 上の面は (0,1) が u の向き。men は四隅と絵の角 */
    private static void men(float s0, float y0, float d0, float s1, float y1, float d1, float s2, float y2, float d2, float s3, float y3, float d3, float u0, float v0, float u1, float v1, int c) {
        boolean along = Math.abs(d1 - d0) > Math.abs(d3 - d0);
        v(s0, y0, d0, u0, v0, c);
        v(s1, y1, d1, along ? u1 : u0, along ? v0 : v1, c);
        v(s2, y2, d2, u1, v1, c);
        v(s3, y3, d3, along ? u0 : u1, along ? v1 : v0, c);
    }

    private static void tsuka(float s, float y, float d, float r, float h, int g) {
        hako(s, y, d, r, h, 512, 0, 32 * Math.min(1, r * 4), 96 * Math.min(1, h / 1.6F));
        int c = tatsu(s, y + h, d, Math.max(0.3F, my) + 0.3F, 0.95F);
        v(s - r, y + h, d - r, 516, 4, c);
        v(s + r, y + h, d - r, 528, 4, c);
        v(s + r, y + h, d + r, 528, 16, c);
        v(s - r, y + h, d + r, 516, 16, c);
    }

    private static void hako(float s, float y, float d, float r, float h, float u, float w, float du, float dw) {
        for (int f = 0; f < 4; f++) {
            float ns = f == 0 ? 1 : f == 1 ? -1 : 0, nd = f == 2 ? 1 : f == 3 ? -1 : 0, ps = -nd * r, pd = ns * r;
            int c = tatsu(s, y + h, d, ns * ms + nd * md, 0.95F), e = tatsu(s, y, d, ns * ms + nd * md, 0.80F);
            v(s + ns * r - ps, y + h, d + nd * r - pd, u, w, c);
            v(s + ns * r + ps, y + h, d + nd * r + pd, u + du, w, c);
            v(s + ns * r + ps, y, d + nd * r + pd, u + du, w + dw, e);
            v(s + ns * r - ps, y, d + nd * r - pd, u, w + dw, e);
        }
    }

    private static final float[][] GIBO = {{0.33F, 0}, {0.35F, 0.07F}, {0.25F, 0.13F}, {0.22F, 0.22F}, {0.36F, 0.34F}, {0.38F, 0.46F}, {0.31F, 0.60F}, {0.15F, 0.72F}, {0.05F, 0.80F}, {0, 0.88F}};

    /** 親柱と、擬宝珠。内の側に釣灯籠 */
    private static void oyabashira(float s, float d, float up, int g, float t) {
        float y = furue(s, d, t) - 3 * (1 - up), h = (float) Hashi.HASHIRA - 0.88F;
        hako(s, y, d, 0.33F, h, 544, 0, 32, 96);
        int n = 10;
        for (int i = 0; i < n; i++) {
            float a0 = i * Mth.TWO_PI / n, a1 = a0 + Mth.TWO_PI / n, c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1), am = (a0 + a1) / 2, nm = Mth.cos(am) * ms + Mth.sin(am) * md;
            for (int k = 0; k + 1 < GIBO.length; k++) {
                float[] p = GIBO[k], q = GIBO[k + 1];
                int c = tatsu(s, y + h, d, nm + 0.35F * k / GIBO.length, 1.12F + (nm > 0.75F && k > 2 && k < 6 ? 0.45F : 0));
                float u0 = 576 + 64F * i / n, u1 = 576 + 64F * (i + 1) / n, v0 = 63 - 62 * p[1] / 0.88F, v1 = 63 - 62 * q[1] / 0.88F;
                v(s + c0 * q[0], y + h + q[1], d + s0 * q[0], u0, v1, c);
                v(s + c1 * q[0], y + h + q[1], d + s1 * q[0], u1, v1, c);
                v(s + c1 * p[0], y + h + p[1], d + s1 * p[0], u1, v0, c);
                v(s + c0 * p[0], y + h + p[1], d + s0 * p[0], u0, v0, c);
            }
        }
        // 釣灯籠: 二枚を十字に
        float ls = s - g * 0.62F, sw = 0.05F * Mth.sin(t * 0.06F + d), ly = y + 1.42F, r = 0.26F, on = Mth.lerp(t - age, touO, tou);
        for (int e = 0; e < 2; e++) for (int l = 0; l < 2; l++) {
            if (l == 0 && on <= 0.01F) continue;
            float ps = e == 0 ? r : 0, pd = e == 0 ? 0 : r, u = l == 0 ? 768 : 832, o = l == 0 ? 0.004F : 0;
            int c = l == 0 ? rgba(1, 1, 1, on) : tatsu(ls, ly, d, 0.6F, 1);
            v(ls - ps + sw + pd * o, ly + 0.78F, d - pd + ps * o, u, 0, c);
            v(ls + ps + sw + pd * o, ly + 0.78F, d + pd + ps * o, u + 64, 0, c);
            v(ls + ps + pd * o, ly, d + pd + ps * o, u + 64, 96, c);
            v(ls - ps + pd * o, ly, d - pd + ps * o, u, 96, c);
        }
        // 灯籠を吊る腕木
        float ay = y + 2.20F;
        int c = tatsu(s, ay, d, 0.4F, 0.8F);
        v(s, ay + 0.06F, d - 0.05F, 646, 8, c);
        v(ls, ay + 0.06F, d - 0.05F, 690, 8, c);
        v(ls, ay - 0.06F, d - 0.05F, 690, 16, c);
        v(s, ay - 0.06F, d - 0.05F, 646, 16, c);
    }

    // ------------------------------------------------------------ 影

    /** 月が落とす影: 欄干と、橋の上の者。釣灯籠の暈 */
    private static void kage(float t, float pt, float z) {
        float y = TEN + 0.006F, l = Mth.clamp(1 / Math.max(0.22F, my / Math.max(0.05F, Mth.sqrt(ms * ms + md * md))), 0, 3.2F), h = Mth.sqrt(ms * ms + md * md) + 0.001F, fs = -ms / h, fd = -md / h, a = 0.40F * z * michi * (1 - 0.6F * tou);
        if (a > 0.02F) for (int g = -1; g <= 1; g += 2) {
            if (fs * g > -0.1F) continue;
            float s = g * (HABA - 0.2F);
            int c = rgba(0.01F, 0.015F, 0.05F, a), o = rgba(0.01F, 0.015F, 0.05F, a * 0.35F);
            // 笠木と桁の影の帯
            for (float[] q : new float[][] {{1.15F, 1.37F}, {0.71F, 0.89F}, {0.0F, 0.37F}}) for (int i = 0; i < 12; i++) {
                float d0 = -NAGASA + i * 5, d1 = d0 + 5;
                if (kumi((d0 + d1) / 2, 0.16F, t) < 0.99F) continue;
                v(s + fs * l * q[0], y, d0 + fd * l * q[0], 580, 388, c);
                v(s + fs * l * q[0], y, d1 + fd * l * q[0], 604, 388, c);
                v(s + fs * l * q[1], y, d1 + fd * l * q[1], 604, 412, c);
                v(s + fs * l * q[1], y, d0 + fd * l * q[1], 580, 412, c);
            }
            for (int i = 0; i < OYA.length; i++) {
                obikage(s, OYA[i], 0.33F, 2.5F, fs, fd, l, y, c, o);
                if (i + 1 < OYA.length) for (int k = 1; k < 3; k++) obikage(s, Mth.lerp(k / 3F, OYA[i], OYA[i + 1]), 0.16F, 1.4F, fs, fd, l, y, c, o);
            }
        }
        if (level != null) for (net.minecraft.world.entity.Entity e : level.entitiesForRendering()) if (e instanceof LivingEntity w && w.isAlive() && !w.isInvisible()) {
            Vec3 p = w.getPosition(pt);
            float s = s(p), d = d(p), up = (float) (p.y - home.y);
            if (Math.abs(s) > HABA || Math.abs(d) > NAGASA || up < -0.5F || up > 14) continue;
            float r = w.getBbWidth() * 0.62F, len = Math.min(3.4F, w.getBbHeight() * l * 0.8F), o = up * l, q = 0.62F * z / (1 + up * 0.35F);
            int c = rgba(0.01F, 0.015F, 0.05F, q);
            float cs = s + fs * (o + len * 0.42F), cd = d + fd * (o + len * 0.42F), hl = len * 0.62F + r;
            v(cs - fs * hl + fd * r * 1.3F, y + 0.004F, cd - fd * hl - fs * r * 1.3F, 512, 384, c);
            v(cs - fs * hl - fd * r * 1.3F, y + 0.004F, cd - fd * hl + fs * r * 1.3F, 512, 448, c);
            v(cs + fs * hl - fd * r * 1.3F, y + 0.004F, cd + fd * hl + fs * r * 1.3F, 576, 448, c);
            v(cs + fs * hl + fd * r * 1.3F, y + 0.004F, cd + fd * hl - fs * r * 1.3F, 576, 384, c);
        }
    }

    private static void obikage(float s, float d, float r, float h, float fs, float fd, float l, float y, int c, int o) {
        float ps = -fd * r, pd = fs * r, es = Mth.clamp(s + fs * l * h, -HABA, HABA), ed = d + fd * l * h;
        v(s - ps, y + 0.001F, d - pd, 580, 388, c);
        v(s + ps, y + 0.001F, d + pd, 604, 388, c);
        v(es + ps, y + 0.001F, ed + pd, 604, 412, o);
        v(es - ps, y + 0.001F, ed - pd, 580, 412, o);
    }
}
