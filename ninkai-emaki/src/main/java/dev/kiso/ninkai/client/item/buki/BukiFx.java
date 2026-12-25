package dev.kiso.ninkai.client.item.buki;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** 武器の決め手の絵。白と墨の筆で、風と刃だけを描く */
final class BukiFx {
    private static final FxRamp SHIRO = FxRamp.stops(0F, 0x59636F, 0.35F, 0xB6C2CF, 0.7F, 0xF2F7FC, 1F, 0xFFFFFF), KAZE = FxRamp.stops(0F, 0x8C9A9A, 0.4F, 0xCBD8D4, 0.75F, 0xF4FAF6, 1F, 0xFFFFFF);

    private BukiFx() {}

    static void register() {
        FxRegistry.register("buki/issen", BukiFx::issen);
        FxRegistry.register("buki/mikazuki", BukiFx::mikazuki);
        FxRegistry.register("buki/engetsu", BukiFx::engetsu);
        FxRegistry.register("buki/kage", BukiFx::kage);
        FxRegistry.register("buki/taguri", c -> Kusari.caught(c.entity(), c.targetEntity(), Math.round(c.param(0, 9)) + 2));
        FxRegistry.register("buki/jibashiri", BukiFx::jibashiri);
        FxRegistry.register("buki/ooaogi", BukiFx::ooaogi);
    }

    private static boolean own(FxContext c) {
        Entity e = c.entity();
        return e != null && FxAnchor.firstPerson(e);
    }

    private static float out(float t) {
        float k = 1 - Mth.clamp(t, 0, 1);
        return 1 - k * k * k;
    }

    private static FxStyle brush(FxRamp r) {
        return FxStyle.tile("fude", "noise").uvA(1, 1).uvB(2, 1).calm(0.25F).ramp(r).glow(0.18F).bloom(0.25F).lit(0.2F).edge(0.05F, 0.10F).edgeSoft(0.12F).soft(0.1F);
    }

    /** 居合: 一拍遅れて、空に一筋の線が走り、細って消える */
    private static void issen(FxContext c) {
        Vec3 f = c.dir, side = f.cross(new Vec3(0, 1, 0)).normalize();
        float s = c.scale;
        boolean own = own(c);
        Vec3 mid = c.pos.add(f.scale(own ? 2.6 : 1.4)), a = mid.subtract(side.scale(s)).add(0, -0.30 * s * 0.4, 0), b = mid.add(side.scale(s)).add(0, 0.30 * s * 0.4, 0);
        FxStyle ink = FxStyle.strip().ramp(FxRamp.INK).glow(0).bloom(0).soft(0), line = FxStyle.strip().ramp(SHIRO).heat(1.6F).glow(0.6F).bloom(0.7F).soft(0).bias(0.05F);
        c.draw(2, 9, (d, t, age) -> {
            float run = out(age / 2.2F), thin = 1 - t * t;
            Vec3 e = a.lerp(b, run);
            d.beam(ink.alpha(0.8F * thin), a, e, 0.16F * thin + 0.01F);
            d.beam(line.alpha(thin), a, e, 0.055F * thin + 0.004F);
        });
    }

    /**
     * 刃の通った面: 両端が針の先になる弧。0度=正面、正=右手側。水平から lean だけ右上がりに傾ける
     * @param fat いちばん太い所の幅
     */
    private static void arc(FxDraw d, FxStyle s, Vec3 at, Vec3 f, double r, double fat, float from, float to, float lean) {
        double c = Math.cos(Math.toRadians(lean)), k = Math.sin(Math.toRadians(lean));
        d.at(at).cloth(s, 48, 3, (u, v, n) -> {
            double a = Math.toRadians(Mth.lerp(u, from, to)), q = r - (1 - v) * fat * Math.pow(Math.sin(Math.PI * Math.pow(Mth.clamp(u, 0.003, 0.997), 1.5)), 0.75);
            double z = Math.cos(a) * q, x = Math.sin(a) * q;
            n.set((float) (f.x * z - f.z * x * c), (float) (x * k), (float) (f.z * z + f.x * x * c));
            n.heat = 0.42F + 0.72F * v;
        });
    }

    private static final FxRamp AI = FxRamp.stops(0F, 0x0E1428, 0.6F, 0x18223E, 1F, 0x2A3A60);

    /** 刃の面。calm が高いほど紙のように詰まる */
    private static FxStyle sheet(FxRamp r, float calm) {
        return FxStyle.tile(calm > 0.8F ? "noise" : "wind", "noise").uvA(1.6F, 0.7F).uvB(2.6F, 1.0F).calm(calm).ramp(r).glow(0.30F).bloom(0.32F).lit(0.2F).edge(0.01F, 0.12F).edgeSoft(0.12F).soft(0.06F);
    }

    /** 藍墨で縁取った白い一刷毛と、内を追う細い風。昼の空の上でも読める */
    private static void sweep(FxDraw d, Vec3 at, Vec3 f, double r, double fat, float from, float to, float lean, float alpha, float gone) {
        FxStyle ink = sheet(AI, 0.92F).glow(0).bloom(0).edgeSoft(0.08F).bias(-0.05F), paper = sheet(SHIRO, 0.92F), wind = sheet(SHIRO, 0.6F);
        double thin = fat * (1 - 0.5 * gone), line = 0.045 + 0.10 * fat;
        arc(d, wind.alpha(0.45F * alpha * (1 - gone)).erode(gone), at, f, r - thin * 0.8, fat * 1.9, from + (to - from) * 0.06F, to, lean);
        arc(d, ink.alpha(0.85F * alpha * (1 - gone * gone)).erode(gone), at, f, r + line, thin + 2 * line, from, to, lean);
        arc(d, paper.alpha(alpha).erode(0.95F * gone), at, f, r, thin, from, to, lean);
        arc(d, ink.alpha(0.5F * alpha * (1 - gone)).erode(gone), at, f, r * 0.72, 0.07 * (1 - gone), from + (to - from) * 0.14F, to - (to - from) * 0.12F, lean);
    }

    /** 三日月: 前の半円に、白い弧が一息に開く。切っ先の届く所をそのまま示す */
    private static void mikazuki(FxContext c) {
        boolean own = own(c);
        float s = c.scale;
        Vec3 at = c.pos.add(0, own ? -0.75 : -0.15, 0);
        c.draw(11, (d, t, age) -> {
            float run = out(age / 3.4F), gone = Mth.clamp((t - 0.25F) / 0.75F, 0, 1);
            // 右から左へ薙ぐ。尾は抜けた側へ吸い込まれる
            sweep(d, at, c.dir, s * (0.76 + 0.10 * out(t)), 0.085 * s, 112 - 90 * gone * gone, 112 - 224 * run, -7, own ? 0.75F : 0.92F, gone);
        });
        grass(c, s * 0.8F, 14);
        FxScreen.shake(0.22F, 5, c.pos, 16);
    }

    /** 円月: ひと回りする白い弧と、巻き上がる草と塵 */
    private static void engetsu(FxContext c) {
        float s = c.scale, start = c.rand(-20, 20);
        boolean own = own(c);
        c.draw(10, (d, t, age) -> {
            float gone = Mth.clamp((t - 0.3F) / 0.7F, 0, 1), run = out(age / 4.2F);
            sweep(d, c.pos, c.dir, s * (0.78 + 0.10 * out(t)), 0.062 * s, start + 170 - 130 * gone * gone, start + 170 - 345 * run, 4, own ? 0.6F : 0.88F, gone);
        });
        // 刃の下を追って、土と草が点々と巻き上がる
        Vec3 floor = c.entity() == null ? c.pos : c.entity().position(), f = c.dir, r = new Vec3(-f.z, 0, f.x);
        for (int i = 0; i < 6; i++) {
            double a = Math.toRadians(start + 170 - 345 * (i + 0.5) / 6);
            Vec3 p = f.scale(Math.cos(a)).add(r.scale(Math.sin(a))), way = f.scale(Math.sin(a)).subtract(r.scale(Math.cos(a)));
            c.after(i / 2, () -> c.emit("dust_kick").ramp(c.dustRamp(floor)).matte().at(floor.add(p.scale(s * 0.72)).add(0, 0.12, 0)).sphere(0.25F).dir(way.add(0, 0.5, 0).normalize(), 24).speed(0.08F, 0.22F).drag(0.86F).life(9, 18).size(0.16F, 0.38F).alpha(0.6F, Curve.HOLD_FADE).rotation(0, 360).burst(3));
        }
        grass(c, s * 0.8F, 8);
    }

    /** 刈られて舞う草と、裂かれた風の筋 */
    private static void grass(FxContext c, float s, int n) {
        Vec3 p = c.entity() == null ? c.pos : c.entity().position();
        c.emit("wind_streak").ramp(KAZE).heat(1.2F).glow(0.1F).at(p.add(0, 0.9, 0)).ring(s * 0.75F, 0.8F).outward().speed(0.15F, 0.40F).drag(0.86F).life(6, 11).size(0.22F, 0.45F).alpha(0.7F, Curve.FADE).burst(n / 2);
        c.emit("dust_kick").ramp(c.dustRamp(p)).matte().at(p.add(0, 0.15, 0)).ring(s * 0.7F, 0.9F).outward().lift(0.03F).speed(0.04F, 0.14F).drag(0.88F).life(10, 20).size(0.14F, 0.34F).alpha(0.6F, Curve.HOLD_FADE).rotation(0, 360).burst(n);
    }

    /** 影抜き: その場に墨の影を残して、体だけが抜ける */
    private static void kage(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        for (int i = 0; i < 4; i++) {
            int k = i;
            c.after(1 + i * 2, () -> {
                if (!own(c)) c.ghost(e, FxContext.ghostStyle(FxRamp.INK, 0).alpha(0.75F - k * 0.08F), 11);
            });
        }
        c.emit("ink_cloud").ramp(FxRamp.INK).matte().at(c.pos.add(0, 0.4, 0)).sphere(0.45F).dir(c.dir.scale(-1), 50).speed(0.03F, 0.12F).drag(0.88F).life(12, 22).size(0.25F, 0.55F).alpha(own(c) ? 0.25F : 0.6F, Curve.HOLD_FADE).rotation(0, 360).burst(9);
    }

    /** 地走り: 足元の土と同じ色の岩が、斜めに突き上がって沈む */
    private static void jibashiri(FxContext c) {
        BlockPos b = BlockPos.containing(c.pos.x, c.pos.y - 0.4, c.pos.z);
        BlockState st = c.level.getBlockState(b);
        if (st.isAir()) return;
        boolean last = c.param(0, 0) > 0;
        FxStyle rock = FxStyle.block(st, b);
        float yaw = (float) Math.atan2(c.dir.x, c.dir.z);
        int n = last ? 7 : 3, seed = c.random.nextInt(9999);
        float s = c.scale;
        float[] q = new float[n * 4];
        for (int i = 0; i < n; i++) {
            float a = last ? i * Mth.TWO_PI / n : yaw + (i - 1) * 1.5F, r = last ? 0.62F * s : i == 1 ? 0.05F : 0.46F;
            q[i * 4] = Mth.sin(a) * r + c.rand(-0.1F, 0.1F);
            q[i * 4 + 1] = Mth.cos(a) * r + c.rand(-0.1F, 0.1F);
            q[i * 4 + 2] = c.rand(0.6F, 1F) * (i == 1 && !last ? 1.35F : 1) * s;
            q[i * 4 + 3] = c.rand(0, 1.4F);
        }
        Vec3 light = c.pos.add(0, 1.2, 0);
        c.draw(26, (d, t, age) -> {
            for (int i = 0; i < n; i++) {
                float x = age - q[i * 4 + 3], up = out(x / 2.4F), down = Mth.clamp((x - 14) / 9F, 0, 1), k = up * (1 - down * down);
                if (k <= 0.02F) continue;
                float h = q[i * 4 + 2] * 1.25F;
                d.at(c.pos.add(q[i * 4], -0.35 - (1 - k) * h, q[i * 4 + 1])).litFrom(light).crag(rock, 0.24F * s + 0.10F, h + 0.3F, 5, q[i * 4] * 0.7F + (float) c.dir.x * 0.25F, q[i * 4 + 1] * 0.7F + (float) c.dir.z * 0.25F, seed + i * 17);
            }
        });
        FxRamp dust = c.dustRamp(c.pos);
        FxStyle crack = FxStyle.sprite("jiware_1").ramp(FxRamp.stops(0F, 0x120D0A, 0.5F, 0x2E251D, 1F, 0x574A3C)).glow(0).bloom(0).lit(1).soft(0);
        c.decal(crack, c.pos.add(0, 0.05, 0), 1.25F * s, c.rand(0, 360), 90);
        c.debris(c.pos.add(0, 0.2, 0), new Vec3(c.dir.x * 0.4, 1, c.dir.z * 0.4), 34, last ? 0.40F : 0.26F, last ? 12 : 5, 0.10F);
        c.emit("smoke_billow").ramp(dust).matte().soft(0.6F).at(c.pos.add(0, 0.2, 0)).ring(0.35F * s, 0.6F).upward(40).speed(0.05F, 0.14F).drag(0.88F).life(12, 24).size(0.26F, 0.6F * s).alpha(0.4F, Curve.HOLD_FADE).rotation(0, 360).burst(last ? 10 : 4);
        FxScreen.shake(last ? 0.35F : 0.14F, last ? 8 : 4, c.pos, 14);
    }

    /** 大扇ぎ: 弧に開いた風の面が三枚、前へ走って薄れる */
    private static void ooaogi(FxContext c) {
        float reach = c.scale;
        boolean own = own(c);
        FxStyle sheet = FxStyle.tile("wind", "noise").uvA(2.4F, 1).scrollA(0.02F, -0.05F).uvB(3, 1.4F).scrollB(-0.01F, -0.04F).calm(0.35F).ramp(KAZE).glow(0.12F).bloom(0.15F).lit(0.3F).edge(0.10F, 0.30F).edgeSoft(0.30F).soft(0.4F), line = brush(SHIRO);
        for (int i = 0; i < 3; i++) {
            int k = i;
            float tilt = (i - 1) * 9;
            c.draw(i * 2, 13, (d, t, age) -> {
                float r = reach * (0.16F + 0.92F * out(t)), gone = Mth.clamp((t - 0.25F) / 0.75F, 0, 1), half = 34 + 10 * t;
                Vec3 at = c.pos.add(0, own ? -0.35 : 0, 0);
                d.at(at).face(c.dir).rotZ(tilt).slash(sheet.alpha(own ? 0.42F : 0.75F).erode(0.15F + 0.85F * gone), r * 0.45F, r, -half, half);
                d.at(at).face(c.dir).rotZ(tilt).slash(line.alpha(own ? 0.5F : 0.85F).heat(1.15F).erode(0.1F + 0.9F * gone), r * 0.94F, r * 1.02F, -half * (0.95F - k * 0.12F), half * (0.95F - k * 0.12F));
            });
        }
        c.draw(12, (d, t, age) -> d.warpRing(c.pos.add(c.dir.scale(reach * out(t) * 0.8)), 1.6F + 2.4F * t, 0.75F, 0.25F, 0.8F * (1 - t)));
        c.emit("wind_streak").ramp(KAZE).heat(1.3F).glow(0.1F).at(c.pos).sphere(0.5F).dir(c.dir, 30).speed(0.55F, 1.05F).drag(0.88F).life(7, 13).size(0.35F, 0.8F).alpha(own ? 0.5F : 0.85F, Curve.FADE).burst(16);
        c.emit("dust_kick").ramp(c.dustRamp(c.pos)).matte().at(c.pos.add(c.dir.x * 1.5, -1.1, c.dir.z * 1.5)).sphere(0.9F).dir(new Vec3(c.dir.x, 0.12, c.dir.z), 28).speed(0.25F, 0.6F).drag(0.88F).life(12, 24).size(0.2F, 0.5F).alpha(0.5F, Curve.HOLD_FADE).rotation(0, 360).burst(14);
    }
}
