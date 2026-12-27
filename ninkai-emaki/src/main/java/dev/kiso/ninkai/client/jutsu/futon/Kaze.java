package dev.kiso.ninkai.client.jutsu.futon;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEmitter;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.BiomeColors;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** 風遁で使い回す絵筆。風そのものは見えないので、曲がった景色・渦の輪・伏した草で見せる */
final class Kaze {
    static final Vec3 UP = new Vec3(0, 1, 0);
    /** 圧した空気の色。白くは塗らず、青みの灰から生成りへ */
    static final FxRamp AIR = FxRamp.stops(0F, 0x46555F, 0.26F, 0x7D9098, 0.50F, 0xB9C7C8, 0.74F, 0xE6ECE8, 0.90F, 0xFAFBF6, 1F, 0xFFFFFF);

    private Kaze() {}

    /** 筆の払い。u=走る向き */
    static FxStyle brush(FxRamp ramp, float u, float v, float flow) {
        return FxStyle.tile("fude", "noise").uvA(u, v).scrollA(flow, 0).uvB(u * 1.4F, v * 0.8F).scrollB(flow * 1.2F, 0).calm(0.30F).ramp(ramp).glow(0.04F).bloom(0.08F).lit(0.35F).edge(0.20F, 0.12F).edgeSoft(0.08F).soft(0.2F);
    }

    /** 空気の筋が内へ巻き込む輪（煙草の輪と同じ動き）。局所の XZ 面に寝る */
    static FxDraw torus(FxDraw d, FxStyle s, float ring, float tube, int segs, float wob, float a) {
        return d.lathe(s, segs, 7, (u, v, o) -> {
            float t = v * Mth.TWO_PI, k = tube * (1 + wob * Mth.sin(u * 5 * Mth.TWO_PI + a * 0.5F) + wob * 0.6F * Mth.sin(u * 3 * Mth.TWO_PI - a * 0.33F));
            o.set(ring + k * Mth.cos(t), k * Mth.sin(t), 1, 0.74F + 0.34F * Mth.sin(t + 0.6F));
        });
    }

    /**
     * 三日月。局所 XZ 面で +Z が背。両端が細り、内は墨の色、外の刃だけが白く冴える
     * @param r 背の半径 thick 一番厚い所の割合 fromDeg→toDeg 引いた向き（toDeg 側が後に描かれる）
     */
    static FxDraw crescent(FxDraw d, FxStyle s, float r, float thick, float fromDeg, float toDeg) {
        float mid = (fromDeg + toDeg) / 2, half = Math.max(1, Math.abs(toDeg - fromDeg) / 2);
        return d.cloth(s, 34, 5, (u, v, o) -> {
            float deg = fromDeg + (toDeg - fromDeg) * u, q = Mth.clamp(Math.abs(deg - mid) / half, 0, 1), w = thick * (float) Math.pow(1 - q * q, 0.8), k = r * (1 - w * (1 - v)), an = deg * Mth.DEG_TO_RAD;
            o.set(Mth.sin(an) * k, 0, Mth.cos(an) * k);
            o.heat = 0.50F + 1.05F * v * v * v;
            o.erode = 0.34F * (1 - v) * (1 - v) + 0.25F * q * q * q;
        });
    }

    /** 一筆の円相。局所 XY 面。draw 0→1 で書き進み、終わりは掠れて細る */
    static FxDraw enso(FxDraw d, FxStyle s, float r, float draw) {
        float span = 338 * Mth.clamp(draw, 0.02F, 1);
        return d.cloth(s, 48, 5, (u, v, o) -> {
            float w = r * (0.17F + 0.26F * (float) Math.pow(1 - u, 1.2)) * Mth.clamp(u * 14, 0.45F, 1), k = r * (1 + 0.035F * Mth.sin(u * 9)) + (v - 0.5F) * w, an = u * span * Mth.DEG_TO_RAD;
            o.set(Mth.sin(an) * k, Mth.cos(an) * k, 0);
            o.heat = 0.78F + 0.34F * v;
            o.erode = 0.40F * u * u * u;
        });
    }

    static FxStyle ring(FxRamp ramp, float around, float roll) {
        return FxStyle.tile("fude", "noise").uvA(around, 1).scrollA(0.02F, roll).uvB(around * 1.5F, 1).scrollB(-0.015F, roll * 1.3F).calm(0.35F).ramp(ramp).glow(0.05F).bloom(0.10F).lit(0.35F).edgeSoft(0.10F).soft(0.15F);
    }

    /** その場所の地面が草なら、草の色階段。違えば null */
    @Nullable
    static FxRamp grass(FxContext c, Vec3 at) {
        BlockState s = FxDebris.below(c.level, at.add(0, 0.2, 0));
        if (s == null || !s.is(Blocks.GRASS_BLOCK) && !s.is(Blocks.MOSS_BLOCK) && !s.is(Blocks.SHORT_GRASS)) return null;
        int rgb = s.is(Blocks.MOSS_BLOCK) ? 0x7A9A3C : BiomeColors.getAverageGrassColor(c.level, BlockPos.containing(at));
        return FxRamp.stops(0F, FxRamp.mix(rgb, 0x0C1A10, 0.78F), 0.4F, FxRamp.mix(rgb, 0x142A12, 0.40F), 0.76F, FxRamp.mix(rgb, 0x203A14, 0.12F), 1F, FxRamp.mix(rgb, 0xF4FFD0, 0.26F));
    }

    static FxRamp leafy(FxContext c, Vec3 at) {
        FxRamp g = grass(c, at);
        return g != null ? g : c.dustRamp(at);
    }

    static FxStyle kusa(FxRamp ramp, int kind) {
        return FxStyle.sprite("kusa").frame(kind & 3).ramp(ramp).matte().soft(0);
    }

    /**
     * 風に伏した草を1株。way=倒れる水平の向き、lie 0=立つ 1=べたりと寝る
     */
    static void tuft(FxDraw d, FxStyle s, Vec3 at, float wayX, float wayZ, float size, float lie) {
        float yaw = (float) Mth.atan2(wayX, wayZ) * Mth.RAD_TO_DEG + 90, h = size * Mth.lerp(lie, 1.35F, 0.34F), w = size * Mth.lerp(lie, 0.62F, 1.08F);
        for (int k = 0; k < 2; k++) d.at(at).rotY(yaw).rotX(k == 0 ? 34 : -34).move(-w * 0.94F, h * 0.62F, 0).quad(s, w, h);
    }

    /** 乾いた薄い土煙。大きく柔らかい塊を少しだけ */
    static FxEmitter dust(FxContext c, FxRamp ramp, float size) {
        return c.emit("smoke_poof").ramp(ramp).matte().soft(0.5F).drag(0.86F).life(14, 26).size(size * 0.7F, size * 1.25F).sizeCurve(Curve.of(0, 0.45F, 0.3F, 1, 1, 1.4F)).erode(Curve.of(0, 0.05F, 0.4F, 0.2F, 1, 1)).alpha(0.8F, Curve.HOLD_FADE).rotation(-70, 70);
    }

    /** 中心から外へ円く草が伏せ、しばらく風の形のまま残ってから起き直る。草地でなければ砂の輪だけになる */
    static void parted(FxContext c, Vec3 foot, float radius, int life) {
        FxGround g = c.ground(radius + 2);
        FxRamp dust = c.dustRamp(foot);
        FxStyle ring = FxStyle.tile("smoke", "noise").uvA(Math.round(Math.min(radius, 5) * 5), 1).uvB(Math.round(Math.min(radius, 5) * 3), 1).scrollA(0, -0.03F).ramp(dust).matte().edge(0, 0.48F).edgeSoft(0.22F).soft(0.4F);
        c.draw(15, (d, t, age) -> {
            float k = radius * (0.3F + 1.15F * CoreCurve.out(t));
            d.groundRing(ring.erode(0.25F + 0.75F * t).alpha(0.7F), foot, k * 0.66F, k, 0.34F * (1 - t) * Math.min(radius, 5) * (radius > 6 ? 0.6F : 1) + 0.05F, g);
        });
        int rows = Math.max(2, Math.round(radius * 1.5F));
        int total = 0;
        for (int i = 0; i < rows; i++) total += 9 + i * 8;
        float[] x = new float[total], z = new float[total], y = new float[total], s = new float[total], dl = new float[total];
        FxRamp[] ramps = new FxRamp[total];
        int n = 0;
        for (int i = 0; i < rows; i++) {
            float r = radius * (0.22F + 0.78F * i / (rows - 1F));
            int m = 9 + i * 8;
            for (int j = 0; j < m; j++) {
                float an = (j + c.rand(-0.3F, 0.3F)) / m * Mth.TWO_PI + i * 0.4F, q = r + c.rand(-0.12F, 0.12F);
                Vec3 p = foot.add(Mth.sin(an) * q, 0, Mth.cos(an) * q);
                double h = g.height(p.x, p.z);
                FxRamp gr = Math.abs(h - foot.y) > 1.6 ? null : grass(c, new Vec3(p.x, h, p.z));
                if (gr == null) continue;
                x[n] = (float) p.x;
                y[n] = (float) h;
                z[n] = (float) p.z;
                s[n] = c.rand(0.20F, 0.36F);
                dl[n] = q / radius * 2.2F;
                ramps[n++] = gr;
            }
        }
        if (n == 0) return;
        int count = n;
        FxStyle[] st = new FxStyle[count];
        for (int i = 0; i < count; i++) st[i] = kusa(ramps[i], i);
        c.draw(life, (d, t, age) -> {
            for (int i = 0; i < count; i++) {
                float q = age - dl[i];
                if (q < 0) continue;
                // 一気に寝て、弾んでから少しずつ起きる
                float lie = CoreCurve.back(q / 3F) - 0.28F * Mth.sin(q * 0.9F + i) * (float) Math.exp(-q * 0.16F) - 0.55F * CoreCurve.smooth((t - 0.45F) / 0.55F), er = CoreCurve.smooth((t - 0.72F) / 0.28F);
                float dx = x[i] - (float) foot.x, dz = z[i] - (float) foot.z, l = Mth.sqrt(dx * dx + dz * dz) + 1.0E-3F;
                tuft(d, st[i].erode(er), new Vec3(x[i], y[i], z[i]), dx / l, dz / l, s[i] * CoreCurve.out((q + 0.6F) / 2F), Mth.clamp(lie, 0, 1.12F));
            }
        });
    }

    /** 要から扇形に草がなびく。風の縁が通った順に伏せ、弾んでから起き直る */
    static void nabiki(FxContext c, Vec3 piv, Vec3 f, float wide, float from, float to, float speed, float start, int life) {
        FxGround g = c.ground(to + 2);
        Vec3 r = f.cross(UP).normalize();
        float half = wide * Mth.DEG_TO_RAD;
        record Blade(Vec3 at, float x, float z, float size, float delay, FxStyle style) {}
        List<Blade> all = new ArrayList<>();
        for (float q = from; q < to; q += 0.78F) {
            int m = Math.max(3, Math.round(2 * half * q / 0.80F));
            for (int j = 0; j <= m; j++) {
                float a = (j / (float) m * 2 - 1) * half + c.rand(-0.03F, 0.03F), k = q + c.rand(-0.25F, 0.25F);
                Vec3 out = f.scale(Mth.cos(a)).add(r.scale(Mth.sin(a))), p = piv.add(out.scale(k));
                double y = g.height(p.x, p.z);
                Vec3 on = new Vec3(p.x, y, p.z);
                FxRamp ramp = Math.abs(y - piv.y) > 3 ? null : grass(c, on);
                if (ramp != null) all.add(new Blade(on, (float) out.x, (float) out.z, c.rand(0.26F, 0.46F), Math.max(0, (k - start) / speed), kusa(ramp, j + all.size())));
            }
        }
        if (all.isEmpty()) return;
        c.draw(life, (d, t, age) -> {
            float er = CoreCurve.smooth((t - 0.70F) / 0.30F);
            for (int i = 0; i < all.size(); i++) {
                Blade b = all.get(i);
                float q = age - b.delay;
                if (q < 0) continue;
                float lie = CoreCurve.back(q / 3F) - 0.28F * Mth.sin(q * 0.9F + i) * (float) Math.exp(-q * 0.12F) - 0.55F * CoreCurve.smooth((t - 0.45F) / 0.55F);
                tuft(d, b.style.erode(er), b.at, b.x, b.z, b.size * CoreCurve.out((q + 0.6F) / 2F), Mth.clamp(lie, 0, 1.12F));
            }
        });
    }
}
