package dev.kiso.ninkai.client.yasha.nana;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.nana.Nana;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 水鏡。どこまでも浅い水が、星空と立つ者を逆さに映す。山も岸も無い。
 * <p>足音は輪になって広がり、映った星を崩す。足元には七つの習いの星が沈んでいて、見取られた癖から順に消える。
 * 絵だけで、世界の地面には触らない。
 */
final class Suikyou {
    static final float MEN = 0.016F;
    private static final float HATE = 150;
    private static final float[] WA_R = {0, 3, 6, 10, 15, 21, 29, 40, 56, 80, 112, HATE};
    private static final int KAKU = 48, WA = 32;

    /** 水の上に立つ物。面の上と、逆さの紙と、二度描かれる */
    interface Tatsu {
        /** @return まだ立っているか */
        boolean tick();

        void kaku(Vec3 cam, float pt, boolean sakasa);
    }

    private static final class Hamon {
        final float x, z, hayasa, power;
        final int life;
        int age;

        Hamon(float x, float z, float power, float hayasa, int life) {
            this.x = x;
            this.z = z;
            this.power = power;
            this.hayasa = hayasa;
            this.life = life;
        }

        float r(float p) {
            return 0.10F + (age + p) * hayasa;
        }

        float k(float p) {
            float u = (age + p) / life;
            return power * (1 - u) * (1 - u) * Math.min(1, (age + p) / 1.2F);
        }
    }

    private static final List<Hamon> HAMON = new ArrayList<>();
    private static final List<Tatsu> TATSU = new ArrayList<>();
    /** 映さない者（別の写し身が、代わりに映っている） */
    private static final Set<Integer> KAKUSU = new HashSet<>();
    /** 歩いている者の、最後に輪を立てた所。宙に居たか */
    private static final Map<Integer, double[]> ASHI = new HashMap<>();
    /** 空の色九つ・底三つ・輪の光四つ（今・行き先） */
    private static final float[] IRO = new float[16], IRO_TO = new float[16];
    @Nullable static Vec3 home;
    @Nullable private static ClientLevel level;
    private static float live, liveO, liveTo, yami, yamiO, yamiTo, nagi = 1, nagiTo = 1, narai, naraiO, naraiTo;
    private static float michiru = 0.02F;
    private static int age;
    private static boolean ready;
    /** 舞台の人の、いまの星。無ければ、星はみな眠っている */
    static Nana.Sugata sugata = Nana.Sugata.HAJIME;
    static boolean okiru;

    private Suikyou() {}

    static void init() {
        if (ready) return;
        ready = true;
        dev.kiso.ninkai.client.fx.FxContext.mizu = v -> aru() && Math.abs(v.y - home.y) < 4 && v.subtract(home).horizontalDistance() < HATE;
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> {
            Minecraft mc = Minecraft.getInstance();
            if (home == null || mc.isPaused()) return;
            if (mc.level != level) clear();
            else tick();
        });
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, e -> {
            if (home == null || Utsushie.egaku()) return;
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS) kaku(e);
            else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES && !TATSU.isEmpty()) {
                RenderSystem.getModelViewStack().pushMatrix().set(e.getModelViewMatrix());
                RenderSystem.applyModelViewMatrix();
                for (Tatsu t : List.copyOf(TATSU)) t.kaku(e.getCamera().getPosition(), e.getPartialTick().getGameTimeDeltaPartialTick(false), false);
                RenderSystem.getModelViewStack().popMatrix();
                RenderSystem.applyModelViewMatrix();
            }
        });
    }

    // ------------------------------------------------------------ 舞台から

    /** at を真ん中に、ticks かけて水が満ちる */
    static void michiru(Vec3 at, int ticks) {
        if (home != null && home.distanceToSqr(at) < 1) {
            liveTo = 1;
            return;
        }
        clear();
        home = at;
        level = Minecraft.getInstance().level;
        live = liveO = 0;
        liveTo = 1;
        michiru = 1F / Math.max(1, ticks);
        Hoshizora.hajime();
    }

    static void hiku(int ticks) {
        liveTo = 0;
        michiru = 1F / Math.max(1, ticks);
        Hoshizora.akarusaTo = 0;
        naraiTo = 0;
    }

    static boolean aru() {
        return home != null && live > 0.3F;
    }

    /** 水の面の高さ */
    static double men() {
        return home == null ? 0 : home.y + MEN;
    }

    /** 空と水の色。ue naka oki は {@code SkyTone.of} と同じ順 */
    static void iro(int ue, int naka, int oki, int fukasa, int hikari, float tsuyosa, boolean ima) {
        int[] c = {ue, naka, oki, fukasa, hikari};
        for (int i = 0; i < 5; i++) for (int k = 0; k < 3; k++) IRO_TO[i * 3 + k] = (c[i] >> 16 - 8 * k & 255) / 255F;
        IRO_TO[15] = tsuyosa;
        if (ima) System.arraycopy(IRO_TO, 0, IRO, 0, 16);
    }

    /** 星の無い闇。見えるのは輪だけ */
    static void yami(float to) {
        yamiTo = to;
    }

    /** さざ波の量。0 で、息も止まる */
    static void nagi(float to) {
        nagiTo = to;
    }

    /** 足元の、七つの習いの星 */
    static void narai(float to) {
        naraiTo = to;
    }

    /** 輪をひとつ */
    static void wa(Vec3 at, float power) {
        wa(at, power, 0.16F + 0.05F * power, Math.round(26 + 22 * Math.min(2, power)));
    }

    static void wa(Vec3 at, float power, float hayasa, int life) {
        if (home == null) return;
        if (HAMON.size() >= 64) HAMON.remove(0);
        HAMON.add(new Hamon((float) (at.x - home.x), (float) (at.z - home.z), power, hayasa, life));
    }

    static void tatsu(Tatsu t) {
        if (!TATSU.contains(t)) TATSU.add(t);
    }

    static void kakusu(Entity e, boolean on) {
        if (on) KAKUSU.add(e.getId());
        else KAKUSU.remove(e.getId());
    }

    static void clear() {
        home = null;
        level = null;
        HAMON.clear();
        TATSU.clear();
        KAKUSU.clear();
        ASHI.clear();
        Hikari.clear();
        live = liveO = liveTo = yami = yamiO = yamiTo = narai = naraiO = naraiTo = 0;
        nagi = nagiTo = 1;
        sugata = Nana.Sugata.HAJIME;
        okiru = false;
    }

    // ------------------------------------------------------------ 刻む

    private static void tick() {
        age++;
        Hoshizora.tick(sugata, okiru);
        liveO = live;
        yamiO = yami;
        naraiO = narai;
        live += Mth.clamp(liveTo - live, -michiru, michiru);
        yami += Mth.clamp(yamiTo - yami, -0.05F, 0.10F);
        nagi += (nagiTo - nagi) * 0.06F;
        narai += Mth.clamp(naraiTo - narai, -0.03F, 0.03F);
        for (int i = 0; i < 16; i++) IRO[i] += (IRO_TO[i] - IRO[i]) * 0.055F;
        HAMON.removeIf(h -> ++h.age >= h.life);
        for (Tatsu t : List.copyOf(TATSU)) if (!t.tick()) TATSU.remove(t);
        if (liveTo <= 0 && live <= 0.001F) {
            clear();
            return;
        }
        ashioto();
    }

    /** 立つ者の足音。動かなければ、水は鏡のまま */
    private static void ashioto() {
        for (Entity e : level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity l) || !(e instanceof Yasha || e instanceof Player) || e.position().distanceToSqr(home) > 900) continue;
            double[] a = ASHI.computeIfAbsent(e.getId(), k -> new double[] {e.getX(), e.getZ(), 0});
            boolean ue = e.getY() - home.y > 0.30;
            if (l.isInvisible()) {
                a[0] = e.getX();
                a[1] = e.getZ();
                a[2] = 0;
                continue;
            }
            if (ue) {
                a[2] = Math.max(a[2], e.getY() - home.y);
                continue;
            }
            if (a[2] > 0) {
                wa(e.position(), 0.55F + 0.35F * (float) Math.min(2, a[2]));
                a[2] = 0;
                a[0] = e.getX();
                a[1] = e.getZ();
                continue;
            }
            double d = Math.hypot(e.getX() - a[0], e.getZ() - a[1]);
            if (d < 1.15) continue;
            wa(e.position(), d > 3 ? 0.75F : 0.42F);
            a[0] = e.getX();
            a[1] = e.getZ();
        }
    }

    // ------------------------------------------------------------ 描く

    private static void kaku(RenderLevelStageEvent e) {
        Vec3 c = e.getCamera().getPosition();
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false), k = Mth.lerp(pt, liveO, live);
        if (k <= 0.002F || c.distanceTo(home) > 170) return;
        // 空の星
        RenderSystem.getModelViewStack().pushMatrix().set(e.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        sora(pt);
        boolean ue = c.y > home.y + MEN + 0.02;
        boolean utsuru = ue && Utsushie.utsuru();
        if (utsuru) Utsushie.utsusu(e, home.y + MEN, () -> sora(pt), x -> (x instanceof Yasha y ? y.scene() != Yasha.Scene.BURN : x instanceof Player) && !KAKUSU.contains(x.getId()) && x.distanceToSqr(home) < 1600, () -> {
            for (Tatsu t : List.copyOf(TATSU)) t.kaku(c, pt, true);
        });
        if (ue) {
            BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            float ox = (float) (home.x - c.x), oy = (float) (home.y + MEN - c.y), oz = (float) (home.z - c.z), saki = HATE * k * k * 1.1F;
            for (int i = 0; i + 1 < WA_R.length; i++) for (int q = 0; q < KAKU; q++) {
                float a0 = Mth.TWO_PI * q / KAKU, a1 = Mth.TWO_PI * (q + 1) / KAKU, r0 = WA_R[i], r1 = WA_R[i + 1];
                if (r0 > saki) continue;
                ten(b, ox, oy, oz, a0, r0, saki);
                ten(b, ox, oy, oz, a0, r1, saki);
                ten(b, ox, oy, oz, a1, r1, saki);
                ten(b, ox, oy, oz, a1, r0, saki);
            }
            MeshData d = b.build();
            if (d != null) {
                float y = Mth.lerp(pt, yamiO, yami);
                float[] w = new float[WA * 4];
                int n = 0;
                for (int i = HAMON.size() - 1; i >= 0 && n < WA; i--) {
                    Hamon h = HAMON.get(i);
                    w[n * 4] = h.x;
                    w[n * 4 + 1] = h.z;
                    w[n * 4 + 2] = h.r(pt);
                    w[n++ * 4 + 3] = h.k(pt);
                }
                Utsushie.mizu(e, d, utsuru, new float[] {(age + pt) / 20F, 0.96F, nagi, y}, IRO, w, n);
            }
            float s = Mth.lerp(pt, naraiO, narai) * k;
            if (s > 0.01F) narai(c, pt, s);
        }
        RenderSystem.getModelViewStack().popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static void ten(BufferBuilder b, float ox, float oy, float oz, float a, float r, float saki) {
        float x = Mth.cos(a) * r, z = Mth.sin(a) * r;
        b.addVertex(ox + x, oy, oz + z).setUv(x, z).setColor(1, 1, 1, Mth.clamp((saki - r) / Math.max(4, saki * 0.10F), 0, 1));
    }

    /** 光を足す板の支度 */
    static BufferBuilder hikari() {
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, Hoshizora.E);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE, GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
        return Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
    }

    static void owari(BufferBuilder b) {
        MeshData d = b.build();
        if (d != null) BufferUploader.drawWithShader(d);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static void sora(float pt) {
        BufferBuilder b = hikari();
        Hoshizora.kaku(b, pt);
        owari(b);
    }

    // ------------------------------------------------------------ 足元の北斗

    /** 真ん中へ寄せるための、柄の分のずれ */
    private static final double[] NAKA = {3.4, -0.45};

    /** i 番目の習いの星の場所 */
    static Vec3 naraiAt(int i) {
        double x = (Nana.HOKUTO[i][0] + NAKA[0]) * Nana.HABA, z = (Nana.HOKUTO[i][1] + NAKA[1]) * Nana.HABA;
        return home.add(x, MEN, -z);
    }

    private static void narai(Vec3 c, float pt, float k) {
        BufferBuilder b = hikari();
        float t = age + pt, y = 1 - 0.75F * Mth.lerp(pt, yamiO, yami);
        for (int i = 0; i < 7; i++) {
            int j = i == 6 ? -1 : i + 1;
            if (j > 0) suji(b, c, naraiAt(i), naraiAt(j), k * y * 0.34F * Math.min(Hoshizora.NANA[i], Hoshizora.NANA[j]));
        }
        suji(b, c, naraiAt(3), naraiAt(0), k * y * 0.34F * Math.min(Hoshizora.NANA[3], Hoshizora.NANA[0]));
        for (int i = 0; i < 7; i++) {
            Vec3 at = naraiAt(i);
            float v = Mth.lerp(pt, Hoshizora.NANAO[i], Hoshizora.NANA[i]), hi = Hoshizora.HI[i], fr = v < 0.5F ? 0.70F + 0.30F * Mth.sin(t * 0.9F + i) * Mth.sin(t * 0.37F) : 0.92F + 0.08F * Mth.sin(t * 0.07F + i);
            int rgb = Hoshizora.IRO[i];
            // 字は、見ている者の方を向く
            float yaw = (float) Math.atan2(c.x - at.x, c.z - at.z);
            float a = k * (0.20F + 0.80F * v) * fr;
            neru(b, c, at, 1.25F * (0.45F + 0.55F * v), 0, 256, 128, 128, rgb, k * v * fr);
            neru(b, c, at, 0.40F, 0, 0, 0, 64, 0xFFFFFF, k * v * fr);
            neru(b, c, at, 0.86F, 0, 0, 128, 128, v < 0.05F ? 0x5A6694 : rgb, a * 0.55F);
            Vec3 ji = at.add(-Mth.sin(yaw) * 1.28, 0.002, -Mth.cos(yaw) * 1.28);
            neru(b, c, ji, 0.62F, 0.88F, yaw, 64 * i, 64, 64, v < 0.05F ? 0x465078 : rgb, a * 0.85F);
            if (hi > 0.02F) neru(b, c, at, 0.8F + 2.4F * (1 - hi), 0, 0, 128, 128, rgb, k * hi);
            if (hi < -0.02F) neru(b, c, at, 2.6F * -hi, 0, 0, 128, 128, 0xA8B6F0, k * -hi);
        }
        owari(b);
    }

    private static void suji(BufferBuilder b, Vec3 c, Vec3 p, Vec3 q, float a) {
        if (a < 0.01F) return;
        Vec3 m = q.subtract(p), n = new Vec3(-m.z, 0, m.x).normalize().scale(0.075), s = p.add(m.normalize().scale(0.62)).subtract(c), e = q.subtract(m.normalize().scale(0.62)).subtract(c);
        int col = Hoshizora.rgba(0xBFD0FF, a);
        Hoshizora.v(b, s.add(n), 130, 33, col);
        Hoshizora.v(b, e.add(n), 254, 33, col);
        Hoshizora.v(b, e.subtract(n), 254, 63, col);
        Hoshizora.v(b, s.subtract(n), 130, 63, col);
    }

    /** 水の面に寝かせた板。yaw=字の上が向く先と逆（見る者の方が下） */
    static void neru(BufferBuilder b, Vec3 c, Vec3 at, float r, float yaw, int x, int y, int l, int rgb, float a) {
        neru(b, c, at, r, r, yaw, x, y, l, rgb, a);
    }

    /** haba=横の半分 oku=奥行きの半分 */
    static void neru(BufferBuilder b, Vec3 c, Vec3 at, float haba, float oku, float yaw, int x, int y, int l, int rgb, float a) {
        if (a < 0.008F) return;
        float px = (float) (at.x - c.x), py = (float) (at.y + 0.006 - c.y), pz = (float) (at.z - c.z), s = Mth.sin(yaw), o = Mth.cos(yaw), rx = o * haba, rz = -s * haba, fx = s * oku, fz = o * oku;
        int col = Hoshizora.rgba(rgb, a);
        // 右=(cos,-sin) 手前=(sin,cos)
        b.addVertex(px - rx - fx, py, pz - rz - fz).setUv((x + 0.5F) / 512F, (y + 0.5F) / 256F).setColor(col);
        b.addVertex(px + rx - fx, py, pz + rz - fz).setUv((x + l - 0.5F) / 512F, (y + 0.5F) / 256F).setColor(col);
        b.addVertex(px + rx + fx, py, pz + rz + fz).setUv((x + l - 0.5F) / 512F, (y + l - 0.5F) / 256F).setColor(col);
        b.addVertex(px - rx + fx, py, pz - rz + fz).setUv((x + 0.5F) / 512F, (y + l - 0.5F) / 256F).setColor(col);
    }
}
