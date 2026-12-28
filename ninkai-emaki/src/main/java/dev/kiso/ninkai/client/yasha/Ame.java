package dev.kiso.ninkai.client.yasha;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.entity.yasha.shino.Ito;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 篠突の雨。バニラの雨と違い、一粒ずつが場所を持つので、宙に止めることも、昇らせることも、斬ることもできる。
 * 1 = 降る 0 = 止まる -1 = 昇る。舞台は {@link #rain} と {@link #rate} だけを呼べばよい。
 */
public final class Ame {
    private static final ResourceLocation DROP = NkId.of("textures/yasha/shizuku.png"), VEIL = NkId.of("textures/yasha/tobari.png");
    private static final int NEAR = 3600, FAR = 2600, N = NEAR + FAR;
    private static final float W0 = 15, H0 = 10, W1 = 40, H1 = 18, SPEED = 0.92F;
    private static final float[] HX = new float[N], HY = new float[N], HZ = new float[N], HS = new float[N];
    private static final int GRID = 64;
    private static final int[] TOP = new int[GRID * GRID];
    private static final long[] TOP_AT = new long[GRID * GRID];
    private static final List<float[]> SPLASH = new ArrayList<>();
    /** 途切れた高さ・経過・長さ */
    private static final List<double[]> GAPS = new ArrayList<>();
    private static final List<Suji> LINES = new ArrayList<>();
    /** 濃さ・速さと、その目標。fall=これまでに落ちた距離 */
    private static float amount, amountO, amountTo, rate = 1, rateO = 1, rateTo = 1, ease = 0.2F;
    private static double fall, fallO;
    private static float flash, flashO;
    private static LoopSound loop;
    private static float vanilla = -1;

    /** 雨の中の斬り筋。粒が筋の上に並んで光り、cut になると二つに割れて落ちる */
    private static final class Suji {
        final Ito ito;
        final int life;
        int age;
        final float[] u, v, s;

        Suji(Ito ito, int life, int n, RandomSource r) {
            this.ito = ito;
            this.life = life;
            u = new float[n];
            v = new float[n];
            s = new float[n];
            for (int i = 0; i < n; i++) {
                u[i] = (float) ((r.nextFloat() * 2 - 1) * ito.half());
                v[i] = r.nextFloat() * (0.4F + 0.6F * r.nextFloat()) * 3.4F + 0.05F;
                s[i] = r.nextFloat();
            }
        }
    }

    static {
        RandomSource r = RandomSource.create(77);
        for (int i = 0; i < N; i++) {
            HX[i] = r.nextFloat();
            HY[i] = r.nextFloat();
            HZ[i] = r.nextFloat();
            HS[i] = r.nextFloat();
        }
        Arrays.fill(TOP_AT, Long.MIN_VALUE);
    }

    private Ame() {}

    static void init(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, e -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER) render(e);
        });
    }

    /** 雨の濃さ 0..1 */
    public static void rain(float to) {
        amountTo = to;
    }

    /** 降る速さ。ticks で移る */
    public static void rate(float to, int ticks) {
        rateTo = to;
        ease = 1F / Math.max(1, ticks);
    }

    public static float rate() {
        return rate;
    }

    static float weight() {
        return amount;
    }

    /** 降った長さ。止まれば止まり、逆さに降れば戻る */
    static double flow(float pt) {
        return Mth.lerp(pt, fallO, fall);
    }

    /** 粒が一斉に光る */
    public static void flash(float k) {
        flash = Math.max(flash, k);
    }

    /** 筋を引く。life tick 後に斬れる */
    public static void line(Ito ito, int life, int drops) {
        LINES.add(new Suji(ito, life, drops, RandomSource.create(ito.hashCode())));
    }

    /** 高さ y の所だけ、雨が斬られて途切れる。life tick で閉じる */
    public static void gap(double y, int life) {
        GAPS.add(new double[] {y, 0, life});
    }

    static void clear() {
        GAPS.clear();
        amount = amountO = amountTo = 0;
        rate = rateO = rateTo = 1;
        SPLASH.clear();
        LINES.clear();
        loop = null;
        vanilla = -1;
    }

    static void tick(Minecraft mc) {
        ClientLevel l = mc.level;
        amountO = amount;
        rateO = rate;
        fallO = fall;
        flashO = flash;
        amount += Mth.clamp(amountTo - amount, -0.03F, 0.05F);
        rate = Math.abs(rateTo - rate) <= ease ? rateTo : rate + Math.signum(rateTo - rate) * ease;
        fall += rate * SPEED;
        flash *= 0.72F;
        GAPS.removeIf(g -> ++g[1] > g[2] + 6);
        LINES.removeIf(s -> ++s.age > s.life + 24);
        if (amount <= 0.001F) {
            SPLASH.clear();
            if (vanilla >= 0 && l != null) l.setRainLevel(vanilla);
            vanilla = -1;
            return;
        }
        // バニラの雨とは重ねない
        if (vanilla < 0) vanilla = l.getRainLevel(1);
        if (l.getRainLevel(1) > 0) l.setRainLevel(0);
        if (loop == null || loop.isStopped()) loop = LoopSound.follow(mc.player, "yasha.shino.ame", 0.9F, () -> amount > 0.01F).swell(() -> amount * Math.min(1, Math.abs(rate) * 1.1F)).pitch(() -> 0.7F + 0.3F * Mth.clamp(rate, 0, 1.4F)).fade(20, 30);
        Vec3 c = mc.gameRenderer.getMainCamera().getPosition();
        RandomSource r = l.random;
        float go = Math.abs(rate);
        for (Iterator<float[]> it = SPLASH.iterator(); it.hasNext();) {
            float[] s = it.next();
            s[3] += go;
            if (s[3] > 7) it.remove();
        }
        if (go > 0.15F) for (int i = 0; i < 48 * amount * go; i++) {
            double x = c.x + (r.nextGaussian()) * 6.5, z = c.z + (r.nextGaussian()) * 6.5;
            int y = top(l, Mth.floor(x), Mth.floor(z));
            if (Math.abs(y - c.y) < 12) SPLASH.add(new float[] {(float) (x - Math.floor(c.x)), y + 0.02F, (float) (z - Math.floor(c.z)), 0, r.nextFloat(), (float) Math.floor(c.x), (float) Math.floor(c.z)});
        }
    }

    public static int top(ClientLevel l, int x, int z) {
        int i = (x & GRID - 1) + (z & GRID - 1) * GRID;
        long key = (long) x << 32 ^ z & 0xFFFFFFFFL ^ (l.getGameTime() / 40) << 58;
        if (TOP_AT[i] != key) {
            TOP_AT[i] = key;
            TOP[i] = l.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        }
        return TOP[i];
    }

    private static double wrap(double v, double w) {
        return v - Math.floor(v / w) * w;
    }

    private static void render(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || amount <= 0.001F && LINES.isEmpty()) return;
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false), k = Mth.lerp(pt, amountO, amount), v = Mth.lerp(pt, rateO, rate), lit = Mth.lerp(pt, flashO, flash);
        double down = Mth.lerp(pt, fallO, fall);
        Camera cam = e.getCamera();
        Vec3 c = cam.getPosition();
        var left = cam.getLeftVector();
        float rx = -left.x(), rz = -left.z(), n = Mth.sqrt(rx * rx + rz * rz);
        rx /= n;
        rz /= n;
        var up = cam.getUpVector();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        // 視点の向きは、この段ではもう行列に入っている
        veil(k, v, (float) wrap(down, 1024), c);
        RenderSystem.setShaderTexture(0, DROP);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        float speed = Math.abs(v), still = Mth.clamp(1 - speed * 2.2F, 0, 1), lean = 0.05F * speed;
        boolean rising = v < 0;
        for (int i = 0; i < N * k; i++) {
            boolean near = i < NEAR;
            float w = near ? W0 : W1, h = near ? H0 : H1, own = 0.85F + 0.3F * HS[i];
            double y = c.y - h * 0.42 + wrap(HY[i] * h - down * own - c.y + h * 0.42, h);
            double x = wrap(HX[i] * w - c.x + w / 2, w) - w / 2, z = wrap(HZ[i] * w - c.z + w / 2, w) - w / 2, yy = y - c.y;
            double d = Math.sqrt(x * x + yy * yy + z * z);
            if (d < 0.45 || !near && d < W0 / 2 - 1.5) continue;
            double over = y - top(mc.level, Mth.floor(x + c.x), Mth.floor(z + c.z));
            if (over < 0) continue;
            float glint = 0;
            boolean hole = false;
            for (double[] q : GAPS) {
                double t = q[1] + pt, wide = 0.34 * Mth.clamp((t - 0.1 * d) / 3, 0, 1) * Mth.clamp((q[2] + 6 - t) / 5, 0, 1), off = Math.abs(y - q[0]);
                hole |= off < wide;
                if (off < wide + 0.16) glint = 0.6F;
            }
            if (hole) continue;
            // 昇る雨は、水から離れるまでは丸い粒。高くなるほど筋に伸びる
            float round = rising ? Math.max(still, Mth.clamp(1.15F - (float) over / (1.2F + 1.6F * HS[i]), 0, 1)) : still;
            float edge = (float) Mth.clamp((w / 2 - Math.max(Math.abs(x), Math.abs(z))) / (w * 0.15), 0, 1) * (float) Mth.clamp((d - 0.45) / 0.8, 0, 1);
            float a = edge * Mth.lerp(round, near ? 0.46F : 0.36F, 1F);
            int g = shade(Mth.lerp(round, 0.72F, 1.02F) + 0.5F * lit + glint + 0.12F * HS[i]);
            float size = (0.020F + 0.018F * HS[i] * HS[i]) * (near ? 1 : 1.5F) * (1 + 0.55F * round);
            drop(b, x, yy, z, rx, rz, up, size, speed * (near ? 0.85F : 1.3F), round, lean, a, g, rising);
        }
        for (Suji s : LINES) line(b, s, s.age + pt, c, rx, rz, up);
        flush(b);
        splashes(pt, v, k, c);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static int shade(float v) {
        int r = (int) (Mth.clamp(v * 0.92F, 0, 1) * 255), g = (int) (Mth.clamp(v * 0.98F, 0, 1) * 255), b = (int) (Mth.clamp(v * 1.04F, 0, 1) * 255);
        return r << 16 | g << 8 | b;
    }

    /** 一粒。降っていれば筋、止まれば雫。途中では、筋が縮みながら丸くなる */
    private static void drop(BufferBuilder b, double x, double y, double z, float rx, float rz, org.joml.Vector3f up, float size, float len, float still, float lean, float a, int rgb, boolean rising) {
        int al = (int) (Mth.clamp(a, 0, 1) * 255) << 24;
        if (still < 0.55F) {
            float w = size * 0.62F, h = Math.max(size * 1.4F, len * 0.5F), k = 1 - still * 0.6F;
            // 明るい先は、いつも進む方にある
            float t = rising ? -1 : 1;
            quad(b, x, y, z, rx * w, 0, rz * w, lean * h * 2 * t, h * t, lean * h * t, 0.5F, 1, al & 0xFF000000 | rgb, k);
        }
        if (still > 0.25F) {
            float s = size * (1.05F + 0.25F * (1 - still)), k = Mth.clamp((still - 0.25F) / 0.4F, 0, 1);
            quad(b, x, y, z, rx * s, 0, rz * s, up.x() * s, up.y() * s * 1.12F, up.z() * s, 0, 0.5F, al & 0xFF000000 | rgb, k);
        }
    }

    private static void quad(BufferBuilder b, double x, double y, double z, float ax, float ay, float az, float bx, float by, float bz, float u0, float u1, int argb, float k) {
        int c = (int) ((argb >>> 24) * k) << 24 | argb & 0xFFFFFF;
        float px = (float) x, py = (float) y, pz = (float) z;
        b.addVertex(px - ax + bx, py - ay + by, pz - az + bz).setUv(u0, 0).setColor(c);
        b.addVertex(px + ax + bx, py + ay + by, pz + az + bz).setUv(u1, 0).setColor(c);
        b.addVertex(px + ax - bx, py + ay - by, pz + az - bz).setUv(u1, 1).setColor(c);
        b.addVertex(px - ax - bx, py - ay - by, pz - az - bz).setUv(u0, 1).setColor(c);
    }

    /** 筋に並んだ粒。だんだん光が強まり、斬れた瞬間に白く割れて、散り落ちる */
    private static void line(BufferBuilder b, Suji s, float t, Vec3 c, float rx, float rz, org.joml.Vector3f up) {
        Ito i = s.ito;
        float cut = t - s.life, open = Mth.clamp(t / 10F, 0, 1);
        for (int q = 0; q < s.u.length; q++) {
            float in = Mth.clamp((open * 1.3F * (float) i.half() - Math.abs(s.u[q])) / 2F, 0, 1);
            if (in <= 0) continue;
            float side = (s.v[q] - 1.2F) * i.tilt() * 0.35F, x = (float) (i.at().x + i.dir().x * s.u[q] - i.dir().z * side - c.x), y = (float) (i.at().y + s.v[q] - c.y), z = (float) (i.at().z + i.dir().z * s.u[q] + i.dir().x * side - c.z);
            float dist = Mth.sqrt(x * x + y * y + z * z), a = in * Mth.clamp((dist - 1.0F) / 0.8F, 0, 1), size = 0.034F + 0.030F * s.s[q];
            float beat = 0.72F + 0.28F * Mth.sin(t * 0.5F - Math.abs(s.u[q]) * 0.6F);
            if (cut < 0) {
                float w = Mth.clamp((cut + 12) / 12F, 0, 1);
                quad(b, x, y, z, rx * size, 0, rz * size, up.x() * size, up.y() * size, up.z() * size, 0, 0.5F, (int) (a * (0.7F + 0.3F * beat) * 255) << 24 | shade(1 + 0.4F * beat + w), 1);
            } else {
                float off = 0.04F + 0.05F * Math.min(cut, 6), drop = 0.028F * cut * cut, gone = Mth.clamp(1 - cut / 16F, 0, 1);
                int g = (int) (a * gone * 255) << 24 | shade(1.6F - 0.05F * cut);
                for (int h = -1; h <= 1; h += 2) quad(b, x - i.dir().z * off * h, y - drop * (0.7F + 0.6F * s.s[q]), z + i.dir().x * off * h, rx * size * 0.6F, 0, rz * size * 0.6F, up.x() * size, up.y() * size * (1 + 0.5F * cut * 0.3F), up.z() * size, 0, 0.5F, g, 1);
            }
        }
    }

    /** 遠くの雨の帳。止まると薄れる */
    private static void veil(float k, float v, float down, Vec3 c) {
        RenderSystem.setShaderTexture(0, VEIL);
        RenderSystem.texParameter(3553, 10242, 10497);
        RenderSystem.texParameter(3553, 10243, 10497);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        float a = k * (0.10F + 0.32F * Math.min(1, Math.abs(v)));
        for (int ring = 0; ring < 3; ring++) {
            float r = 11 + ring * 8, h = 12 + ring * 4, turn = ring * 0.4F;
            int n = 10, col = (int) (a * (1 - 0.18F * ring) * 255) << 24 | 0xA9C0CE;
            for (int i = 0; i < n; i++) {
                float p = turn + i * Mth.TWO_PI / n, q = turn + (i + 1) * Mth.TWO_PI / n, x0 = Mth.cos(p) * r, z0 = Mth.sin(p) * r, x1 = Mth.cos(q) * r, z1 = Mth.sin(q) * r;
                float s = down * (0.9F + 0.08F * ring) / 9F, u0 = i * 1.3F + ring * 0.37F, u1 = u0 + 1.3F, v0 = -s - (float) c.y / 9F, v1 = v0 + 2 * h / 9F;
                b.addVertex(x0, h, z0).setUv(u0, v0).setColor(col);
                b.addVertex(x1, h, z1).setUv(u1, v0).setColor(col);
                b.addVertex(x1, -h, z1).setUv(u1, v1).setColor(col);
                b.addVertex(x0, -h, z0).setUv(u0, v1).setColor(col);
            }
        }
        flush(b);
    }

    /** 地に弾ける雨。輪と、小さな冠 */
    private static void splashes(float pt, float v, float k, Vec3 c) {
        if (SPLASH.isEmpty()) return;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (float[] s : SPLASH) {
            float t = (s[3] + pt * Math.abs(v)) / 7F;
            if (t >= 1) continue;
            // 逆さなら、輪がすぼんで粒が飛び立つ
            if (v < 0) t = 1 - t;
            float x = (float) (s[0] + s[5] - c.x), y = (float) (s[1] - c.y), z = (float) (s[2] + s[6] - c.z), r = 0.02F + (0.05F + 0.07F * s[4]) * Mth.sqrt(t), w = 0.006F + 0.010F * (1 - t);
            float close = Mth.clamp(Mth.sqrt(x * x + y * y + z * z) - 0.6F, 0, 1);
            int col = (int) ((1 - t) * 0.50F * close * 255) << 24 | 0xBCD4E0;
            for (int i = 0; i < 10; i++) {
                float p = i * Mth.PI / 5, q = p + Mth.PI / 5, cp = Mth.cos(p), sp = Mth.sin(p), cq = Mth.cos(q), sq = Mth.sin(q);
                b.addVertex(x + cp * r, y, z + sp * r).setColor(col);
                b.addVertex(x + cq * r, y, z + sq * r).setColor(col);
                b.addVertex(x + cq * (r + w), y, z + sq * (r + w)).setColor(col);
                b.addVertex(x + cp * (r + w), y, z + sp * (r + w)).setColor(col);
            }
            for (int i = 0; i < 3; i++) {
                float p = s[4] * 9 + i * 2.1F, d = 0.02F + 0.12F * t, h = 0.42F * t - 0.46F * t * t, q = 0.0055F;
                float px = x + Mth.cos(p) * d, py = y + h, pz = z + Mth.sin(p) * d;
                b.addVertex(px - q, py - q, pz).setColor(col);
                b.addVertex(px + q, py - q, pz).setColor(col);
                b.addVertex(px + q, py + q * 2, pz).setColor(col);
                b.addVertex(px - q, py + q * 2, pz).setColor(col);
            }
        }
        flush(b);
    }

    private static void flush(BufferBuilder b) {
        MeshData d = b.build();
        if (d != null) BufferUploader.drawWithShader(d);
    }
}
