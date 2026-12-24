package dev.kiso.ninkai.client.fx;

import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.util.NkId;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/**
 * 撮影台本（{@code call dev.kiso.ninkai.client.fx.FxDebug#メソッド 引数…}）から使う検証用の入口。
 * 座標は {@code ~} でプレイヤーからの相対。
 */
public final class FxDebug {
    private static final Logger LOG = LogUtils.getLogger();
    private static final Map<String, Prim> PRIMS = new LinkedHashMap<>();
    private static final int[] SEED = {1};

    @FunctionalInterface
    private interface Prim {
        void paint(FxDraw d, Vec3 p, float t, float age);
    }

    private FxDebug() {}

    private static double coord(String s, double base) {
        return s.startsWith("~") ? base + (s.length() > 1 ? Double.parseDouble(s.substring(1)) : 0) : Double.parseDouble(s);
    }

    private static Vec3 vec(String[] a, int i) {
        LocalPlayer p = Minecraft.getInstance().player;
        return new Vec3(coord(a[i], p.getX()), coord(a[i + 1], p.getY()), coord(a[i + 2], p.getZ()));
    }

    private static int color = -1;

    private static void send(String id, Vec3 pos, Vec3 dir, float scale, int entity, float[] params) {
        FxRegistry.handle(new FxPayload(NkId.of(id), pos, dir, pos.add(dir.scale(8)), scale, color, entity, -1, SEED[0]++ * 7919, params));
    }

    /** play ID x y z [倍率] [params…] : 向きはプレイヤーの視線 */
    public static void play(String[] a) {
        LocalPlayer p = Minecraft.getInstance().player;
        float[] params = new float[Math.max(0, a.length - 5)];
        for (int i = 0; i < params.length; i++) params[i] = Float.parseFloat(a[i + 5]);
        send(a[0], vec(a, 1), p.getLookAngle(), a.length > 4 ? Float.parseFloat(a[4]) : 1, -1, params);
    }

    /** playDir ID x y z dx dy dz [倍率] [params…] */
    public static void playDir(String[] a) {
        float[] params = new float[Math.max(0, a.length - 8)];
        for (int i = 0; i < params.length; i++) params[i] = Float.parseFloat(a[i + 8]);
        Vec3 d = new Vec3(Double.parseDouble(a[4]), Double.parseDouble(a[5]), Double.parseDouble(a[6]));
        send(a[0], vec(a, 1), d, a.length > 7 ? Float.parseFloat(a[7]) : 1, -1, params);
    }

    /** self ID [倍率] [params…] : 自分に付けて再生 */
    public static void self(String[] a) {
        LocalPlayer p = Minecraft.getInstance().player;
        float[] params = new float[Math.max(0, a.length - 2)];
        for (int i = 0; i < params.length; i++) params[i] = Float.parseFloat(a[i + 2]);
        send(a[0], p.position(), p.getLookAngle(), a.length > 1 ? Float.parseFloat(a[1]) : 1, p.getId(), params);
    }

    /** selfAs 系統 ID [倍率] [params…] : 系統色を付けて自分に */
    public static void selfAs(String[] a) {
        color = School.valueOf(a[0]).main;
        self(java.util.Arrays.copyOfRange(a, 1, a.length));
        color = -1;
    }

    /** prim 名前 x y z [tick] */
    public static void prim(String[] a) {
        if (PRIMS.isEmpty()) definePrims();
        Prim pr = PRIMS.get(a[0]);
        if (pr == null) throw new IllegalArgumentException("prim? " + PRIMS.keySet());
        Vec3 v = vec(a, 1);
        int life = a.length > 4 ? Integer.parseInt(a[4]) : 40;
        context(v).draw(life, (d, t, age) -> pr.paint(d, v, t, age));
    }

    /** sprite 名前 x y z 半分の大きさ tick [階段の系統 or ramp名] : 1周を tick に合わせて再生 */
    public static void sprite(String[] a) {
        Vec3 v = vec(a, 1);
        float size = Float.parseFloat(a[4]);
        FxStyle s = FxStyle.sprite(a[0]).ramp(a.length > 6 ? ramp(a[6]) : FxRamp.FIRE).glow(a.length > 7 ? Float.parseFloat(a[7]) : 0.5F);
        context(v).draw(Integer.parseInt(a[5]), (d, t, age) -> d.billboard(s.frameAt(t), v, size, 0));
    }

    /** model 模型 x y z 大きさ tick 色階段(plain=本来の絵) [クリップ] [模様] : 模型を術の素材で描く */
    public static void model(String[] a) {
        Vec3 v = vec(a, 1);
        float size = Float.parseFloat(a[4]);
        FxModel m = new FxModel(a[0]);
        FxStyle s = a[6].equals("plain") ? m.plain() : m.skin(ramp(a[6])).flow(a.length > 8 ? a[8] : "flame", 0.7F).uvB(1.3F, 0.9F).scrollB(0.01F, 0.05F).bloom(0.8F);
        if (a.length > 7) m.play(a[7]);
        context(v).draw(Integer.parseInt(a[5]), (d, t, age) -> m.draw(d.at(v), size, s.erode(Math.max(0, t * 4 - 3))));
    }

    /**
     * serpent 種類(enja/enryuu/suiryuu) x y z 全長 太さ tick 道(ground=地を這う8の字 / rear=鎌首をもたげて這う / sky=昇って回って降りる / hold=その場) 色階段 [頭のクリップ] : 長い体を動かして見る
     */
    public static void serpent(String[] a) {
        Vec3 v = vec(a, 1);
        float len = Float.parseFloat(a[4]), r = Float.parseFloat(a[5]);
        int life = Integer.parseInt(a[6]);
        String way = a[7];
        FxModel head = new FxModel("jutsu/" + a[0]);
        FxRamp ramp = a[8].equals("own") ? null : ramp(a[8]);
        FxSerpent s = switch (a[0]) {
            case "enja" -> FxBeasts.enja(head, len, r, ramp == null ? FxBeasts.ENJA : ramp);
            case "enryuu" -> FxBeasts.enryuu(head, len, r, ramp == null ? FxBeasts.ENJA : ramp);
            case "suiryuu" -> FxBeasts.suiryuu(head, len, r, ramp == null ? FxRamp.WATER : ramp);
            default -> throw new IllegalArgumentException(a[0]);
        };
        if (a.length > 9) head.play(a[9]);
        if (way.equals("rear")) s.rear(1F, r * 9F);
        context(v).draw(life, (d, t, age) -> s.follow(road(way, v, age * 0.42F, len, r), d.time()).dying(Math.max(0F, t * 5F - 4F)).draw(d));
    }

    /** 試し用の道。go=進んだ距離 */
    private static Vec3 road(String way, Vec3 o, float go, float len, float r) {
        float R = Math.max(3F, len * 0.30F);
        switch (way) {
            case "hold": return o.add(Math.min(0, go - len), 0, 0);
            case "sky": {
                float k = go / R, h = Math.min(len * 0.55F, go * 0.45F);
                float dive = Math.max(0, go - len * 1.5F);
                return o.add(Mth.sin(k) * R, r + h - dive * 0.7F, Mth.cos(k * 0.93F) * R);
            }
            default: {
                float k = go / R * 0.8F;
                return o.add(Mth.sin(k) * R * 1.3F, r * 0.85F, Mth.sin(k * 2F) * R * 0.62F);
            }
        }
    }

    private static FxRamp ramp(String n) {
        return switch (n) {
            case "smoke" -> FxRamp.SMOKE;
            case "dark" -> FxRamp.DARK_SMOKE;
            case "spark" -> FxRamp.SPARK;
            case "wind" -> FxRamp.WIND;
            case "ink" -> FxRamp.INK;
            case "gold" -> FxRamp.GOLD;
            case "white" -> FxRamp.WHITE;
            default -> FxRamp.school(School.valueOf(n.toUpperCase(Locale.ROOT)));
        };
    }

    private static FxContext context(Vec3 v) {
        return new FxContext(new FxPayload(NkId.of("debug"), v, new Vec3(0, 0, 1), v, 1, -1, -1, -1, SEED[0]++, new float[0]));
    }

    public static void quality(String[] a) {
        FxQuality.override(a[0].equals("config") ? null : FxQuality.valueOf(a[0].toUpperCase(Locale.ROOT)));
    }

    /** auto on|off : 重い時に自動で軽くする番人（撮影では普段は止めてある） */
    public static void auto(String[] a) {
        FxGovernor.enabled = a[0].equals("on");
        FxGovernor.reset();
    }

    public static void clear(String[] a) {
        FxEngine.clear();
    }

    /** screen 種類 値… : flash/impact/speed/blur/chroma/frost/ink/mirror/wave/shake/mode/vignette */
    public static void screen(String[] a) {
        float p = a.length > 1 && !a[0].equals("mode") ? Float.parseFloat(a[1]) : 1;
        int n = a.length > 2 ? Integer.parseInt(a[2]) : 20;
        switch (a[0]) {
            case "flash" -> FxScreen.flash(0xFFF4DC, p, n);
            case "impact" -> FxScreen.impact(n, p > 1);
            case "speed" -> FxScreen.speedLines(p, n, 0xFFFFFF);
            case "blur" -> FxScreen.radialBlur(p, n);
            case "chroma" -> FxScreen.chroma(p, n);
            case "frost" -> FxScreen.frost(p, n, 20);
            case "ink" -> FxScreen.ink(p, n, 20);
            case "mirror" -> FxScreen.mirror(n);
            case "wave" -> FxScreen.wave(p, n, 20);
            case "shake" -> FxScreen.shake(p, n);
            case "vignette" -> FxScreen.vignette(0x120208, p, n, 20);
            case "mode" -> FxScreen.mode(FxScreen.Grade.valueOf(a[1]), 6, n, 10);
            default -> throw new IllegalArgumentException(a[0]);
        }
    }

    public static void names(String[] a) {
        LOG.info("[NKDEV] sprites {}", FxTextures.names());
        LOG.info("[NKDEV] tiles {}", FxTextures.tileNames());
        LOG.info("[NKDEV] recipes {}", FxRegistry.ids());
    }

    /** 直前のフレームの負荷を記録する */
    public static void stats(String[] a) {
        LOG.info("[NKDEV] fx stats {}: particles={} nodes={} debris={} quads={}+{} warps={} lights={} draws={} collect={}ms draw={}ms fps={}",
            a.length > 0 ? a[0] : "", FxEngine.PARTICLES.size(), FxEngine.NODES.size(), FxDebris.size(), FxEngine.WORLD.quads.lastQuads, FxEngine.HAND.quads.lastQuads,
            FxEngine.WORLD.warps.size(), FxEngine.WORLD.lights.size(), FxPipeline.INSTANCE.draws,
            String.format(Locale.ROOT, "%.2f", FxEngine.collectNanos / 1e6), String.format(Locale.ROOT, "%.2f", FxEngine.drawNanos / 1e6), Minecraft.getInstance().getFps());
    }

    /** 直前のフレームの負荷: 粒子, 部品, 破片, 四角形, 歪み, 灯り, 描画回数, 集める ms, 描く ms */
    public static double[] load() {
        return new double[] {FxEngine.PARTICLES.size(), FxEngine.NODES.size(), FxDebris.size(), FxEngine.WORLD.quads.lastQuads + FxEngine.HAND.quads.lastQuads,
            FxEngine.WORLD.warps.size(), FxEngine.WORLD.lights.size(), FxPipeline.INSTANCE.draws, FxEngine.collectNanos / 1e6, FxEngine.drawNanos / 1e6};
    }

    /** stress 粒子数 : 上限いっぱいの粒子とメッシュ */
    public static void stress(String[] a) {
        FxContext c = context(vec(new String[] {"~", "~1", "~8"}, 0));
        int n = Integer.parseInt(a[0]);
        c.emit("smoke_loop").ramp(FxRamp.SMOKE).matte().sphere(4).speed(0.01F, 0.05F).turbulence(0.003F, 0.6F).life(80, 120).size(0.3F, 0.6F).core().burst(n / 2);
        c.emit(FxStyle.spark()).ramp(FxRamp.SPARK).sphere(3).speed(0.05F, 0.3F).gravity(0.01F).bounce(0.5F).streak(1).life(80, 120).size(0.05F).core().burst(n / 2);
        for (int i = 0; i < 4; i++) prim(new String[] {"tornado", "~" + (i * 5 - 8), "~", "~12", "100"});
    }

    private static final class Pool implements FxSurface {
        final Vec3 c;
        final float age;

        Pool(Vec3 c, float age) {
            this.c = c;
            this.age = age;
        }

        @Override public int cols() { return 29; }
        @Override public int rows() { return 29; }
        @Override public double originX() { return c.x - 7; }
        @Override public double originZ() { return c.z - 7; }
        @Override public float cell() { return 0.5F; }

        private double r(int i, int j) {
            double x = i * 0.5 - 7, z = j * 0.5 - 7;
            return Math.sqrt(x * x + z * z);
        }

        @Override
        public double height(int i, int j, float p) {
            double r = r(i, j), front = Math.min(5.6, age * 0.35);
            return r > 7 ? Double.NaN : c.y + 0.35 + Math.exp(-(r - front) * (r - front) * 1.2) * 1.3 * Math.max(0, 1 - age / 40) + 0.07 * Math.sin(r * 2.4 - age * 0.3) + 0.05 * Math.sin(i * 0.9 + age * 0.17);
        }

        @Override public float depth(int i, int j, float p) { return (float) Mth.clamp((Math.min(5.6, age * 0.35) + 0.8 - r(i, j)) * 1.2, 0, 1); }

        @Override
        public float foam(int i, int j, float p) {
            double r = r(i, j), front = Math.min(5.6, age * 0.35);
            return (float) Mth.clamp(1.1 - Math.abs(r - front) * 0.8, 0.12 * depth(i, j, p), 1) * depth(i, j, p);
        }
    }

    private static void definePrims() {
        BlockPos o = BlockPos.ZERO;
        FxStyle flame = FxStyle.tile("flame", "noise").uvA(3, 1).scrollA(0.004F, 0.045F).uvB(4, 1.6F).scrollB(-0.006F, 0.07F).warp(0.5F).ramp(FxRamp.FIRE).heat(1.5F).glow(0.85F).edge(0, 0.45F).bloom(0.9F);
        PRIMS.put("sphere", (d, p, t, age) -> {
            FxStyle shell = FxStyle.tile("flow", "noise").uvA(4, 2).scrollA(0.01F, 0.012F).uvB(5, 3).scrollB(-0.012F, 0.02F).ramp(FxRamp.school(School.FUTON)).glow(1).fresnel(0.8F, 0.35F).alpha(0.75F).heat(1.2F).bloom(0.7F).erode(t * t);
            FxStyle inner = shell.copy().fresnel(0.2F, 0.4F).alpha(0.4F).heat(1.7F).uvA(3, 2).scrollA(-0.03F, 0).ramp(FxRamp.school(School.RAITON));
            float r = 3F * Curve.POP.at(Math.min(1, t * 2));
            d.at(p.add(0, 2.5, 0)).sphere(inner, r * 0.72F).sphere(shell, r);
            d.light(p.add(0, 2.5, 0), 10, 0x5FE0C0, 2 * (1 - t));
        });
        PRIMS.put("pillar", (d, p, t, age) -> {
            float h = 6 * Curve.POP.at(Math.min(1, t * 3));
            d.at(p).cylinder(flame.erode(Math.max(0, t - 0.6F) * 2.5F), 0.9F, 1.5F, h).cylinder(flame, 0.5F, 0.8F, h * 0.9F);
            d.light(p.add(0, 2, 0), 9, 0xFF8030, 2.4F * (1 - t));
        });
        PRIMS.put("tornado", (d, p, t, age) -> {
            FxStyle w = FxStyle.tile("wind", "noise").uvA(3, 2).scrollA(-0.05F, 0.02F).uvB(4, 3).scrollB(-0.08F, 0.03F).ramp(FxRamp.WIND).glow(0.25F).lit(0.6F).alpha(0.75F).edge(0, 0.25F).erode(t > 0.8F ? (t - 0.8F) * 5 : 0.18F).bloom(0.1F);
            d.at(p).tornado(w, 0.5F, 2.6F, 7, 0.7F, 1.1F);
            d.tornado(w.copy().scrollA(0.04F, 0.03F).alpha(0.55F), 0.9F, 3.3F, 7.4F, 0.7F, -0.8F);
        });
        PRIMS.put("bolt", (d, p, t, age) -> {
            FxStyle b = FxStyle.strip().ramp(FxRamp.school(School.RAITON)).heat(1).bloom(1.2F).soft(0).alpha(1 - t * 0.5F);
            d.bolt(b, p.add(0, 9, 0), p, 0.10F, 0.13F, 7, (int) (age / 2) + 5);
            d.light(p.add(0, 1, 0), 12, 0xA8B8FF, 3 * ((int) (age / 2) % 2 == 0 ? 1 : 0.5F));
        });
        PRIMS.put("slash", (d, p, t, age) -> {
            FxStyle s = FxStyle.tile("slash", "noise").uvA(1, 1).uvB(2, 1).ramp(FxRamp.WIND).heat(1.8F).glow(1).edge(0.05F, 0.12F).erode(Math.max(0, t * 1.3F - 0.3F)).bloom(1F);
            float a = -100 + 230 * Curve.POP.at(Math.min(1, t * 1.8F));
            d.at(p.add(0, 1.3, 0)).rotZ(-25).slash(s, 1.2F, 2.6F, Math.max(-110, a - 150), a);
        });
        PRIMS.put("ring", (d, p, t, age) -> {
            float r = 0.5F + 5 * Curve.POP.at(t);
            FxStyle s = FxStyle.tile("noise", "noise").uvA(10, 1).uvB(7, 1).ramp(FxRamp.from(0xC9B28C)).matte().edge(0, 0.45F).erode(t * t).alpha(0.9F);
            d.at(p).wave(s, r, 1.2F, 1.1F * (1 - t));
            FxStyle g = FxStyle.tile("noise", "noise").uvA(12, 0.6F).uvB(9, 0.5F).ramp(FxRamp.WHITE).heat(1.6F).edge(0, 0.5F).erode(t).bloom(0.6F).glow(1);
            d.at(p.add(0, 0.06, 0)).ring(g, r * 0.8F, r * 1.15F);
        });
        PRIMS.put("dome", (d, p, t, age) -> d.at(p).dome(FxStyle.tile("noise", "noise").uvA(6, 2).scrollA(0.002F, 0.004F).ramp(FxRamp.school(School.EITON)).glow(0).fresnel(0.35F, 0.2F).alpha(0.92F).erode(t > 0.8F ? (t - 0.8F) * 5 : 0).bloom(0.2F), 3.4F, 3.1F));
        PRIMS.put("cone", (d, p, t, age) -> {
            d.at(p.add(0, 1.4, 0)).face(new Vec3(1, 0, 0)).cone(flame.erode(0), 0.15F, 1.4F, 6).cone(flame, 0.1F, 0.8F, 5);
            d.light(p.add(3, 1.2, 0), 7, 0xFF8030, 2);
        });
        PRIMS.put("tube", (d, p, t, age) -> {
            FxPath path = new FxPath();
            for (int i = 0; i <= 44; i++) {
                float k = i / 44F, a = k * 11 - age * 0.12F;
                path.add(p.x + Mth.sin(a) * (0.6 + k * 1.9), p.y + 0.4 + (1 - k) * 4, p.z + Mth.cos(a) * (0.6 + k * 1.9), 0.42F * (float) Math.pow(Math.sin(Math.PI * (0.08 + 0.92 * k)), 0.45), 1);
            }
            d.tube(FxStyle.tile("water", "noise").uvA(9, 2).scrollA(0.05F, 0).uvB(14, 3).scrollB(0.09F, 0.01F).ramp(FxRamp.WATER).heat(1.3F).glow(0.35F).refract().alpha(0.75F).fresnel(0.15F, 0.4F).bloom(0.35F).edge(0.03F, 0), path, 12);
        });
        PRIMS.put("spikes", (d, p, t, age) -> {
            FxStyle rock = FxStyle.block(Blocks.STONE.defaultBlockState(), o);
            for (int i = 0; i < 12; i++) {
                float a = i * 0.52F, h = FxDraw.hash(i + 3), up = Curve.POP.at(Mth.clamp((age - h * 6) / 5, 0, 1));
                d.at(p.add(Mth.sin(a) * (1 + h * 1.4), -0.1, Mth.cos(a) * (1 + h * 1.4))).spike(rock, 0.28F + 0.2F * h, (1.2F + 2F * h) * up, 5, Mth.sin(a) * 0.7F * up, Mth.cos(a) * 0.7F * up);
            }
        });
        PRIMS.put("ice", (d, p, t, age) -> {
            FxStyle ice = FxStyle.tile("noise", "noise").uvA(0.6F, 0.6F).uvB(1, 1).ramp(FxRamp.FROST).refract().heat(1.35F).glow(0.3F).alpha(0.55F).fresnel(0.12F, 0.3F).bloom(0.35F);
            for (int i = 0; i < 9; i++) {
                float a = i * 0.7F, h = FxDraw.hash(i + 9);
                d.at(p.add(Mth.sin(a) * h * 1.4, 0, Mth.cos(a) * h * 1.4)).spike(ice, 0.35F, 1.4F + 2.4F * (1 - h), 6, Mth.sin(a) * h, Mth.cos(a) * h);
            }
        });
        PRIMS.put("orbit", (d, p, t, age) -> d.at(p.add(0, 1.4, 0)).orbitShards(FxStyle.block(Blocks.COBBLED_DEEPSLATE.defaultBlockState(), o), 9, 1.7F, 0.45F, 5, 0.8F, 3));
        PRIMS.put("chain", (d, p, t, age) -> {
            FxStyle iron = FxStyle.tile("noise").uvA(0.4F, 0.4F).ramp(FxRamp.stops(0F, 0x15171C, 0.5F, 0x5C636E, 1F, 0xC9D2DD)).matte().soft(0);
            for (int i = 0; i < 4; i++) {
                float a = i * 1.571F + 0.4F;
                Vec3 e = p.add(Mth.sin(a) * 4, 0, Mth.cos(a) * 4);
                FxPath path = new FxPath();
                for (int k = 0; k <= 16; k++) {
                    float f = k / 16F;
                    Vec3 v = e.lerp(p.add(0, 1.6, 0), f);
                    path.add(v.x, v.y - Math.sin(f * Math.PI) * 0.35, v.z, 1, 1);
                }
                d.chain(iron, path, 0.42F);
            }
        });
        PRIMS.put("surface", (d, p, t, age) -> d.surface(
            FxStyle.tile("water", "noise").uvA(0.22F, 0.22F).scrollA(0.004F, 0.006F).uvB(0.35F, 0.35F).scrollB(-0.006F, 0.003F).ramp(FxRamp.WATER).heat(1.15F).glow(0.15F).refract().alpha(0.6F).fresnel(0.1F, 0.5F).bloom(0.15F).soft(0.25F),
            FxStyle.tile("foam", "noise").uvA(0.4F, 0.4F).scrollA(0.003F, 0.008F).uvB(0.9F, 0.9F).ramp(FxRamp.WHITE).glow(0.1F).lit(0.8F).bias(0.05F).soft(0.15F).edgeSoft(0.3F), new Pool(p, age)));
        PRIMS.put("decals", (d, p, t, age) -> {
            d.decal(FxStyle.sprite("rock_crack_1").ramp(FxRamp.INK).glow(0).alpha(0.9F), p, 1.6F, 20, 1.5F);
            d.decal(FxStyle.ring(0.8F, 0.16F).ramp(FxRamp.VERMILION).heat(1.4F).glow(1).warp(0.25F).brush(0, 0.1F), p.add(4, 0, 0), 1.6F, 0, 1.5F);
            d.decal(FxStyle.tile("noise").uvA(1.2F, 1.2F).ramp(FxRamp.FROST).matte().erode(0.15F).alpha(0.95F), p.add(-4, 0, 0), 1.8F, 0, 1.5F);
            d.decal(FxStyle.glow().glow(0).ramp(FxRamp.INK).alpha(0.8F), p.add(0, 0, 4), 1.6F, 0, 1.5F);
        });
        PRIMS.put("shapes", (d, p, t, age) -> {
            FxRamp r = FxRamp.school(School.RAITON);
            FxStyle[] all = {FxStyle.glow().ramp(r), FxStyle.disc().ramp(r), FxStyle.ring(0.75F, 0.2F).ramp(r), FxStyle.spokes(24, 0.25F, 0.6F).turn(age * 0.02F).ramp(r),
                FxStyle.flare().ramp(r), FxStyle.brushRing(0.7F, 0.16F).brush(Math.min(1, t * 2), 0.3F)};
            for (int i = 0; i < all.length; i++) d.billboard(all[i], p.add((i - 2.5) * 2.1, 1.4, 0), 1, 0);
        });
        PRIMS.put("warp", (d, p, t, age) -> {
            d.warpRing(p.add(0, 1.4, 0), 3.4F, t, 0.18F, 1 - t);
            d.warpHeat(p.add(5, 1.4, 0), 1.6F, 0.5F);
            d.warpLens(p.add(-5, 1.4, 0), 1.8F, 1F);
        });
    }
}
