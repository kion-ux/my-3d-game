package dev.kiso.ninkai.client.jutsu.suiton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.FxSurface;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 水浸し（Flood）。どの水遁が残しても同じ見え方をする。
 * 題: 地を這う薄い水。流れ: 縁が指のように伸びて広がる → 泡の筋が漂い、歩く者から波紋が出る → 低い所に水たまりを残して乾く
 */
final class FloodFx extends BodyFx<JutsuZone> implements FxSurface {
    private final float full, cell;
    private final int n;
    private final double x0, z0;
    private final float[] y, patch, dist;
    private final FxStyle water = FxStyle.tile("water", "noise").uvA(0.23F, 0.23F).scrollA(0.004F, 0.0025F).uvB(0.11F, 0.13F).scrollB(-0.003F, 0.002F).warp(0.45F).calm(0.35F).ramp(Mizu.AI).heat(0.92F).glow(0).bloom(0).refract().alpha(0.46F).lit(0.45F).edgeSoft(0.22F).soft(0.05F);
    private final FxStyle foam = FxStyle.tile("nami", "foam").uvA(0.16F, 0.30F).scrollA(0.004F, 0.001F).uvB(0.30F, 0.30F).scrollB(-0.003F, 0.004F).warp(0.5F).calm(0.45F).ramp(Mizu.AI).heat(1.32F).alpha(0.8F).glow(0).bloom(0).lit(0.45F).edgeSoft(0.30F).soft(0.04F);
    private final FxStyle damp = FxStyle.glow().ramp(Mizu.NURE).glow(0).bloom(0).lit(1);
    private float r, depth, fill, a;

    FloodFx(JutsuZone e) {
        super(e);
        // 生まれた時の半径は育つ途中なので、いちばん広がった時の升目を先に用意する
        full = Math.max(1, e.radius()) / 0.3F;
        float real = Math.min(full, 24);
        cell = real < 3 ? 0.2F : real < 8 ? 0.5F : 1F;
        n = Mth.clamp(Mth.ceil((real + 1) / cell) * 2 + 1, 5, 53);
        Vec3 at = e.position();
        x0 = Math.floor(at.x) + 0.5 - (n - 1) / 2 * cell;
        z0 = Math.floor(at.z) + 0.5 - (n - 1) / 2 * cell;
        y = new float[n * n];
        patch = new float[n * n];
        dist = new float[n * n];
        FxGround g = FxGround.around(c.level, at, real + 2);
        float s = (e.seed() & 1023) * 0.37F;
        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                double x = x(i, j), z = z(i, j), top = -1.0E9;
                for (int k = 0; k < 4; k++) {
                    double h = g.height(Math.floor(x + (k % 2 - 0.5) * cell * 0.9) + 0.5, Math.floor(z + (k / 2 - 0.5) * cell * 0.9) + 0.5);
                    top = Math.max(top, h);
                }
                int q = j * n + i;
                y[q] = (float) (top - at.y);
                dist[q] = (float) Math.sqrt((x - at.x) * (x - at.x) + (z - at.z) * (z - at.z));
                float px = (float) x + s, pz = (float) z - s;
                patch[q] = 0.5F + 0.22F * Mth.sin(px * 0.9F + 1.3F * Mth.sin(pz * 0.7F)) + 0.18F * Mth.sin(pz * 1.3F + 1.1F * Mth.sin(px * 1.1F + 2)) + 0.12F * Mth.sin(px * 2.9F - pz * 2.3F);
            }
        }
    }

    @Override public int cols() { return n; }
    @Override public int rows() { return n; }
    @Override public double originX() { return x0; }
    @Override public double originZ() { return z0; }
    @Override public float cell() { return cell; }

    @Override
    public double height(int i, int j, float partial) {
        int q = j * n + i;
        if (dist[q] > r + 1.2F) return Double.NaN;
        float lift = depth * (0.35F + 0.65F * depth(i, j, partial)) * fill, swell = Math.min(0.05F, depth * 0.35F) * Mth.sin((float) x(i, j) * 1.3F + a * 0.12F) * Mth.sin((float) z(i, j) * 1.1F - a * 0.09F);
        return e.getY() + y[q] + 0.025 + Math.max(0, lift + swell);
    }

    /** 縁は斑に沿って指のように出入りし、乾く時は高い斑から先に消えて水たまりが残る */
    @Override
    public float depth(int i, int j, float partial) {
        int q = j * n + i;
        float edge = (r * (0.80F + 0.36F * (patch[q] - 0.5F)) + 0.25F - dist[q]) / Math.max(0.35F, cell * 1.6F), dry = (patch[q] - 0.95F * (1 - fill) + 0.05F) * 4.5F;
        return Mth.clamp(Math.min(edge, dry), 0, 1);
    }

    @Override
    public float foam(int i, int j, float partial) {
        float d = depth(i, j, partial);
        if (d <= 0) return 0;
        float x = (float) x(i, j), z = (float) z(i, j), band = Mth.sin(x * 0.55F + z * 0.85F + 1.6F * Mth.sin(z * 0.45F - a * 0.018F) + a * 0.045F), shore = 1 - Math.abs(d * 2 - 1);
        return Mth.clamp(0.44F * Math.max(0, band * 2.2F - 1.1F) * d + 0.30F * shore, 0, 0.58F);
    }

    @Override
    protected void update() {
        if (e.ending() || e.fxParam() < 0) return;
        float rr = e.radius(1);
        // 風で立つ小さな波紋と、歩く者の足元の波紋
        if (c.random.nextFloat() < Math.min(0.5F, rr * rr * 0.012F)) spot(Mth.sqrt(c.random.nextFloat()) * rr * 0.75F, c.rand(0, 6.28F));
        if (age % 4 == 0) {
            for (Entity t : c.level.getEntitiesOfClass(LivingEntity.class, new AABB(e.position(), e.position()).inflate(rr, 2, rr))) {
                if (t.getDeltaMovement().horizontalDistanceSqr() < 0.0012 && t.distanceToSqr(t.xo, t.getY(), t.zo) < 0.0012 || t.distanceToSqr(e.position()) > rr * rr) continue;
                Vec3 p = t.position().add(0, 0.05 + Math.max(0, e.height(1) - 0.6), 0);
                ring(p, 0.55F);
                Mizu.drops(c, 0.03F).at(p).ring(0.2F, 0.3F).upward(35).speed(0.06F, 0.16F).life(8, 14).burst(4);
            }
        }
    }

    private void spot(float d, float an) {
        double x = e.getX() + Mth.sin(an) * d, z = e.getZ() + Mth.cos(an) * d;
        int i = Mth.clamp((int) Math.round((x - x0) / cell), 0, n - 1), j = Mth.clamp((int) Math.round((z - z0) / cell), 0, n - 1);
        if (depth(i, j, 1) > 0.8F) ring(new Vec3(x, height(i, j, 1) + 0.02, z), c.rand(0.25F, 0.5F));
    }

    private void ring(Vec3 p, float size) {
        c.emit("water_ripple").ramp(Mizu.SHIZUKU).glow(0.03F).bloom(0).lit(0.5F).at(p).flat().speed(0, 0).life(18, 24).size(size).sizeCurve(Curve.constant(1)).alpha(0.75F, Curve.HOLD_FADE).burst(1);
    }

    @Override
    public void render(FxDraw d, float partial) {
        if (e.fxParam() < 0) return; // 大技の海が自分で描く。雷を伝える範囲だけを持つ
        a = age + partial;
        // 広がりきるまでは縁の足が速く、終わりは水かさが減っていく
        r = e.radius(partial);
        depth = Math.max(0.02F, e.height(partial) - 0.6F);
        float left = e.life() - e.age(partial);
        fill = 1 - CoreCurve.smooth(e.fade(partial));
        if (!e.ending() && left < 40) fill = Math.min(fill, 1);
        d.decal(damp.alpha(0.55F * Math.min(1, a / 8F) * (1 - 0.8F * CoreCurve.smooth(e.fade(partial) * 1.4F - 0.4F))), e.at(partial), r * 1.12F, 0, 1.6F);
        d.surface(water, foam, this);
    }
}
