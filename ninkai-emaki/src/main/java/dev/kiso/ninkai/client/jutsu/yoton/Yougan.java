package dev.kiso.ninkai.client.jutsu.yoton;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.util.NkId;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 熔遁の素材。火ではなく、重い岩の汁: 黒い殻が主役で、光は割れ目と、たったいま千切れた所にだけある。
 * 色は 青みの墨 → 灰をかぶった岩 → 暗い紅 → 朱 → 橙 → 淡い黄。熱を上げると、殻まで溶けて明るくなる。
 */
final class Yougan {
    /** 殻と熔岩。0.46 から上が灼けた色 */
    static final FxRamp KARA = FxRamp.stops(0F, 0x08070B, 0.14F, 0x1B1820, 0.28F, 0x423C40, 0.42F, 0x7E746E, 0.50F, 0x5A2018, 0.60F, 0xA01C08, 0.72F, 0xE04C10, 0.85F, 0xFFA83C, 1F, 0xFFF2C8);
    /** 溶けた流れ。岩の灰色を挟まず、墨からすぐ紅へ */
    static final FxRamp MITSU = FxRamp.stops(0F, 0x0A070A, 0.16F, 0x1E1416, 0.30F, 0x3E1412, 0.44F, 0x86160A, 0.58F, 0xCC3208, 0.72F, 0xF26A16, 0.86F, 0xFFB648, 1F, 0xFFF6D2);
    /** 噴煙と灰。上の端だけ、下の火を映す */
    static final FxRamp KEMURI = FxRamp.stops(0F, 0x09070A, 0.20F, 0x171317, 0.42F, 0x2C2528, 0.62F, 0x4A4040, 0.80F, 0x776962, 1F, 0xAE9C8E);
    /** 噴煙の腹: 火に炙られた側 */
    static final FxRamp HARA = FxRamp.stops(0F, 0x0C080B, 0.22F, 0x281517, 0.42F, 0x5C1E14, 0.60F, 0xA83412, 0.78F, 0xE86C20, 0.92F, 0xFFB45A, 1F, 0xFFE4A8);
    static final FxRamp HAI = FxRamp.stops(0F, 0x3A373C, 0.4F, 0x6E6A6C, 0.75F, 0xA09A98, 1F, 0xCBC4BE);
    static final FxRamp HINOKO = FxRamp.stops(0F, 0x3A0806, 0.3F, 0xB42408, 0.6F, 0xFF7A20, 0.85F, 0xFFC468, 1F, 0xFFF4D0);
    static final FxRamp YUGE = FxRamp.stops(0F, 0x6E7478, 0.5F, 0xB4B8BA, 1F, 0xF2F2EE);
    static final int GLOW = 0xFF6A28;

    private Yougan() {}

    static float hash(int n) {
        return Mth.frac(Mth.sin(n * 12.9898F) * 43758.547F);
    }

    // ------------------------------------------------------------ 素材

    /** 冷えかけた殻（彫刻の表） */
    static FxStyle hada() {
        return FxStyle.tile("you_hada").ramp(KARA).glow(0.42F).bloom(0.55F).lit(0.92F).soft(0).solid(true);
    }

    /** 殻の割れ口 */
    static FxStyle kuti() {
        return FxStyle.tile("you_kuti").ramp(KARA).glow(0.45F).bloom(0.7F).lit(0.55F).soft(0).solid(true);
    }

    /** 溶けて流れる熔岩。u が流れの向き */
    static FxStyle nagare(float u, float v, float speed) {
        return FxStyle.tile("you_nagare", "noise").uvA(u, v).scrollA(speed, 0).uvB(u * 1.3F, v * 0.8F).scrollB(speed * 0.72F, 0.002F).warp(0.10F).calm(0.10F).ramp(MITSU).glow(0.35F).bloom(0.7F).lit(0.12F).soft(0);
    }

    static FxStyle spark() {
        return FxStyle.spark().ramp(HINOKO).glow(1).bloom(0.8F);
    }

    // ------------------------------------------------------------ 彫刻

    /** 板に分かれた岩（tools/fx/yoton.py で彫る）。[板][0 表 1 割れ口 2 内壁] */
    static final class Hori {
        final float[][] heart;
        final float[][][] faces;
        /** 川の寝床の高さ（山だけ） */
        final float[] kawa;

        Hori(float[][] heart, float[][][] faces, float[] kawa) {
            this.heart = heart;
            this.faces = faces;
            this.kawa = kawa;
        }

        int size() {
            return heart.length;
        }

        void draw(FxDraw d, FxStyle top, FxStyle side, int i) {
            float[][] f = faces[i];
            if (f[0] != null) d.mesh(top, f[0]);
            if (f[1] != null) d.mesh(side, f[1]);
        }

        void draw(FxDraw d, FxStyle top, FxStyle side) {
            for (int i = 0; i < heart.length; i++) draw(d, top, side, i);
        }
    }

    private static final Map<String, Hori> CACHE = new HashMap<>();

    static Hori hori(String name) {
        return CACHE.computeIfAbsent(name, Yougan::load);
    }

    private static Hori load(String name) {
        try (Reader r = Minecraft.getInstance().getResourceManager().openAsReader(NkId.of("fx_mesh/yoton/" + name + ".json"))) {
            JsonObject o = JsonParser.parseReader(r).getAsJsonObject();
            JsonArray g = o.getAsJsonArray("groups"), p = o.getAsJsonArray("parts");
            float[][] heart = new float[g.size()][3];
            for (int i = 0; i < heart.length; i++) for (int k = 0; k < 3; k++) heart[i][k] = g.get(i).getAsJsonArray().get(k).getAsFloat();
            float[][][] faces = new float[heart.length][3][];
            for (int i = 0; i < p.size(); i++) {
                JsonObject q = p.get(i).getAsJsonObject();
                JsonArray v = q.getAsJsonArray("v");
                float[] f = new float[v.size()];
                for (int k = 0; k < f.length; k++) f[k] = v.get(k).getAsInt() / (k % 6 < 3 ? 256F : k % 6 < 5 ? 1000F : 255F);
                faces[q.get("g").getAsInt()][q.get("m").getAsInt()] = f;
            }
            JsonArray w = o.getAsJsonArray("kawa");
            float[] kawa = new float[w == null ? 0 : w.size()];
            for (int i = 0; i < kawa.length; i++) kawa[i] = w.get(i).getAsFloat();
            return new Hori(heart, faces, kawa);
        } catch (Exception e) {
            Ninkai.LOG.error("熔岩の彫刻 {} が読めない", name, e);
            return new Hori(new float[0][], new float[0][][], new float[0]);
        }
    }

    // ------------------------------------------------------------ 弾

    /** 熔岩の塊。灼けた芯を、割れて浮いた殻の板が包む。open=殻の開き 0..1 heat=熱さ */
    static void dama(FxDraw d, FxStyle top, FxStyle side, FxStyle core, Hori h, float size, float open, float time) {
        d.push().scale(size);
        d.sphere(core, 0.86F);
        for (int i = 0; i < h.size(); i++) {
            float[] c = h.heart[i];
            float o = open * (0.7F + 0.6F * hash(i * 7 + 3)) * (1 + 0.25F * Mth.sin(time * 0.5F + i * 2));
            d.push().move(c[0] * o, c[1] * o, c[2] * o).rotX(o * 26 * (hash(i * 5) - 0.5F)).rotZ(o * 26 * (hash(i * 9) - 0.5F));
            h.draw(d, top, side, i);
            d.pop();
        }
        d.pop();
    }

    /** 餅のように伸びて千切れる糸。k=伸び 0..1（1 で切れる） */
    static void ito(FxDraw d, FxStyle s, FxPath p, Vec3 a, Vec3 b, float w, float k, float sag) {
        if (k >= 1) return;
        p.clear();
        float thin = 1 - k * 0.92F;
        for (int i = 0; i <= 8; i++) {
            float u = i / 8F, neck = 1 - (float) Math.pow(Math.abs(u * 2 - 1), 1.6);
            Vec3 q = a.lerp(b, u).add(0, -sag * neck * k, 0);
            p.add(q.x, q.y, q.z, w * Mth.lerp(neck, 1, thin * thin), 1);
        }
        d.ribbon(s, p);
    }

    /** 口や火口から噴く熔岩の筋。重く弧を描き、尾が千切れる。@param speed 1tick に進む長さ @param w 筋の太さ */
    static void funsui(FxDraw d, FxStyle s, Vec3 at, Vec3 dir, float t, float power, int n, float speed, float w, int seed) {
        if (power <= 0.02F) return;
        Vec3 a = Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0), x = dir.cross(a).normalize(), y = x.cross(dir);
        FxPath p = new FxPath();
        for (int i = 0; i < n; i++) {
            float h1 = hash(i * 7 + seed), h2 = hash(i * 11 + seed), h3 = hash(i * 17 + seed), span = 13 + 11 * h1, k = (t + i * 7.7F) / span;
            int turn = (int) k;
            float q = (k - turn) * span;
            if (t - q < 0) continue;
            float an = (hash(i * 5 + turn * 13 + seed) + i * 0.618F) * Mth.TWO_PI, open = 0.10F + 0.34F * h3, v = speed * (0.6F + 0.6F * h2) * (0.6F + 0.4F * power), tail = Math.min(q, 3.5F + 4 * h1);
            Vec3 go = dir.add(x.scale(Mth.cos(an) * open)).add(y.scale(Mth.sin(an) * open)).scale(v);
            p.clear();
            for (int j = 0; j <= 6; j++) {
                float u = j / 6F, z = q - tail * (1 - u);
                p.add(at.x + go.x * z, at.y + go.y * z - 0.020 * z * z, at.z + go.z * z, w * (0.16F + 0.30F * h3) * (0.30F + 1.0F * u), 1);
            }
            float age = q / span;
            d.ribbon(s.heat(1.7F - 1.0F * age).scrollA(0, 0).erode(CoreCurve.smooth((age - 0.65F) / 0.35F)), p);
        }
    }

    /** 重い火の柱。根は淡く、先は千切れて暗い紅 */
    static void hibashira(FxDraw d, FxStyle s, Vec3 at, Vec3 dir, float len, float r, float t) {
        Vec3 a = Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0), x = dir.cross(a).normalize(), y = x.cross(dir);
        for (int k = 0; k < 2; k++) {
            float in = k == 0 ? 1 : 0.55F, tall = k == 0 ? len : len * 1.15F, burn = k == 0 ? 0.85F : 1.15F;
            d.at(at).cloth(s.heat(1).erode(0), 10, 12, (u, v, n) -> {
                float an = v * Mth.TWO_PI, rough = 1 + 0.18F * Mth.sin(an * 3 + t * 0.5F - u * 6) + 0.12F * Mth.sin(an * 5 - t * 0.7F - u * 9), q = r * in * rough * (0.65F + 1.05F * u - 0.25F * u * u), h = u * tall;
                n.set((float) (dir.x * h + x.x * Mth.sin(an) * q + y.x * Mth.cos(an) * q), (float) (dir.y * h + x.y * Mth.sin(an) * q + y.y * Mth.cos(an) * q), (float) (dir.z * h + x.z * Mth.sin(an) * q + y.z * Mth.cos(an) * q));
                n.heat = (1.7F - 1.0F * u) * burn;
                n.erode = CoreCurve.clamp((u - 0.42F) * 1.75F + 0.16F * Mth.sin(an * 4 + t * 0.7F));
            });
        }
    }

    /** from から to まで見通せる割合 0..1（撮る側を選ぶため） */
    static double open(net.minecraft.world.level.Level level, Vec3 from, Vec3 to) {
        net.minecraft.world.phys.BlockHitResult h = level.clip(new net.minecraft.world.level.ClipContext(from, to, net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
        return h.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? 1 : h.getLocation().distanceTo(from) / Math.max(0.1, to.distanceTo(from));
    }

    // ------------------------------------------------------------ 飛沫・灰・陽炎

    /** 重い飛沫の冠。縁が指のように伸び、先が丸く千切れて落ちる */
    static void kanmuri(FxContext c, Vec3 at, float r, float high, int n, int life) {
        FxStyle s = nagare(1.2F, 1, -0.05F), bead = FxStyle.sprite("lava_blob").ramp(MITSU).glow(0.35F).bloom(0.7F).lit(0.1F).soft(0.1F);
        float turn = c.rand(0, 6.28F);
        FxPath p = new FxPath();
        c.draw(life, (d, t, age) -> {
            float cool = 1.25F - 0.75F * t;
            for (int i = 0; i < n; i++) {
                float h1 = hash(i * 7 + 1), h2 = hash(i * 11 + 5), h3 = hash(i * 17 + 9), a = turn + (i + 0.6F * h1) / n * Mth.TWO_PI, vy = high * (0.17F + 0.12F * h2), vr = r * (0.05F + 0.07F * h3), g = 0.040F + 0.010F * h2;
                float late = Math.max(0, age - 1.5F * h3);
                p.clear();
                float tail = Math.min(late, 4.2F + 4 * h1);
                Vec3 tip = null;
                boolean low = true;
                for (int k = 0; k <= 7; k++) {
                    float u = k / 7F, q = late - tail * (1 - u), y = vy * q - g * q * q, rr = r * 0.30F + vr * q;
                    if (y > -0.6F) low = false;
                    tip = at.add(Mth.sin(a) * rr, Math.max(-0.3F, y), Mth.cos(a) * rr);
                    p.add(tip.x, tip.y, tip.z, r * (0.05F + 0.07F * h2) * (0.35F + 0.9F * u) * (1 - 0.5F * t), 1);
                }
                if (low) continue;
                d.ribbon(s.heat(cool * (0.9F + 0.25F * h1)).erode(CoreCurve.smooth((t - 0.72F) / 0.28F)), p);
                d.billboard(bead.frame((age * 0.6F + i * 3) % 24).heat(cool * 0.95F).erode(CoreCurve.smooth((t - 0.75F) / 0.25F)), tip, r * (0.10F + 0.11F * h2), i * 40);
            }
        });
    }

    /** 塗りの火の粉。落ちて冷える */
    static void hinoko(FxContext c, Vec3 at, float r, float power, int n) {
        c.emit(spark()).at(at).sphere(r).upward(55).speed(power * 0.4F, power).gravity(0.022F).drag(0.97F).life(16, 38).size(0.03F, 0.08F).sizeCurve(Curve.SHRINK).streak(1.3F).bounce(0.3F).burst(n);
    }

    /** 灰の雪。平たい片が、ひらひらと落ちる */
    static void hai(FxContext c, Vec3 at, float wide, float high, int n) {
        c.emit("hai").ramp(HAI).matte().lit(0.7F).at(at).box(wide, high, wide).dir(new Vec3(0.25, -1, 0.12), 25).speed(0.03F, 0.075F).turbulence(0.010F, 0.35F).drag(0.985F).life(60, 120).size(0.035F, 0.10F).tumble().randomStart().alpha(Curve.HOLD_FADE).burst(n);
    }

    /** 掘り返された土と石 */
    static void tuti(FxContext c, Vec3 at, float r, float power, int n, float size) {
        FxDebris.burst(c.level, at.add(0, 0.4, 0), new Vec3(0, 1, 0), 0.8F, power, n, size, c.random);
        c.emit("rock_pebble").ramp(KEMURI).matte().at(at).ring(r, r * 0.4F).outward().lift(0.24F).speed(power * 0.2F, power * 0.8F).gravity(0.045F).bounce(0.35F).life(22, 44).size(0.06F, 0.2F).playSpeed().randomStart().burst(n);
    }

    /** 低く這って広がる土煙 */
    static void doen(FxContext c, Vec3 at, float r, float speed, int n, FxRamp ramp) {
        c.emit("smoke_billow").ramp(ramp).matte().soft(1).at(at.add(0, 0.4, 0)).ring(r, r * 0.15F).outward().lift(0.02F).speed(speed * 0.5F, speed).drag(0.88F).life(24, 46).size(r * 0.10F + 0.5F, r * 0.18F + 0.9F).sizeCurve(Curve.of(0, 0.35F, 0.35F, 1, 1, 1.35F)).erode(Curve.of(0, 0, 0.35F, 0.15F, 1, 1)).rotation(-40, 40).burst(n);
    }

    /** 熔岩だまり。皺の寄った丸い面が膨らみ、縁から黒く冷える */
    static void damari(FxContext c, Vec3 at, float r, int life, FxGround ground) {
        FxStyle skin = FxStyle.tile("you_hada", "noise").uvA(1, 1).uvB(1, 1).warp(0.05F).calm(0).ramp(KARA).glow(0.42F).bloom(0.6F).lit(0.5F).soft(0).solid(true);
        int seed = c.raw.seed() & 1023;
        c.draw(life, (d, t, age) -> {
            float born = CoreCurve.out(age / 7), cool = CoreCurve.smooth((t - 0.15F) / 0.6F), gone = CoreCurve.smooth((t - 0.80F) / 0.20F);
            Vec3 o = at;
            d.at(o).litFrom(o.add(0, 1, 0)).cloth(skin.uvA(r * 0.32F, r * 0.32F).uvB(1.3F, 1.3F).erode(gone), 12, 12, (u, v, q) -> {
                float x = u * 2 - 1, z = v * 2 - 1;
                // 四角い格子を丸へ
                float xx = x * Mth.sqrt(1 - z * z * 0.5F), zz = z * Mth.sqrt(1 - x * x * 0.5F), rr = Mth.sqrt(xx * xx + zz * zz), a = (float) Mth.atan2(zz, xx);
                float wob = 1 + 0.16F * Mth.sin(a * 3 + seed) + 0.10F * Mth.sin(a * 5 + seed * 2), R = r * wob * born;
                double wx = o.x + xx * R, wz = o.z + zz * R;
                float g = ground == null ? 0 : (float) (ground.height(wx, wz) - o.y), dome = Mth.sqrt(Math.max(0, 1 - rr * rr)) * r * 0.13F + 0.03F * Mth.sin(rr * 9 - age * 0.16F * (1 - cool)) * (1 - rr);
                q.set(xx * R, g + 0.02F + dome, zz * R);
                q.heat = Mth.lerp(cool, 2.6F - 1.5F * rr, 0.72F) * (0.94F + 0.10F * Mth.sin(age * 0.2F + rr * 5));
                q.erode = CoreCurve.smooth((rr - 0.90F) / 0.10F);
            });
            if (age % 1 < 1) d.light(o.add(0, 0.6, 0), r * 2.6F, GLOW, 1.5F * born * (1 - cool));
        });
    }
}
