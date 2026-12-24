package dev.kiso.ninkai.client.jutsu.futon;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.jutsu.pack.futon.Kamaitachi;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 風遁・鎌鼬の見た目。
 * 題: 言い伝えの三匹の鼬。一匹目が転ばせ、二匹目が斬り、三匹目が薬を塗るので、傷は後から開く。
 * 流れ: 腕の一振りごとに一匹(2・5・9) → 三日月の刃を抱えて駆け、的へ寄っていく → 刈られた草葉が舞う → 三匹とも当たると12tick 後に傷が一度に開き、三匹が三方へ逃げる
 * 見せ場: 横・斜め・縦に傾いた三つの三日月と、その内側を走る翡翠色の鼬
 */
final class KamaitachiFx {
    /** 翡翠: 墨を含んだ深緑 → 翡翠 → 白磁 */
    static final FxRamp JADE = FxRamp.stops(0F, 0x06201F, 0.18F, 0x0F4A45, 0.38F, 0x1F8F7C, 0.58F, 0x5CCBAA, 0.78F, 0xC2F2DC, 0.92F, 0xF6FFF8, 1F, 0xFFFFFF);
    /** 毛並み。影を青墨で締めて、昼の草原でも沈まないようにする */
    private static final FxRamp FUR = FxRamp.stops(0F, 0x07181C, 0.20F, 0x123F42, 0.42F, 0x2F9A86, 0.60F, 0x86DCC0, 0.78F, 0xE4FAEE, 1F, 0xFFFFFF);
    private static final int KEEP = 9;

    private KamaitachiFx() {}

    static void register() {
        FxRegistry.register("futon/kamaitachi/swing", KamaitachiFx::swing);
        FxRegistry.registerEntity("futon/kamaitachi/blade", (JutsuProjectile e) -> new Blade(e));
        FxRegistry.register("futon/kamaitachi/cut", KamaitachiFx::cut);
        FxRegistry.register("futon/kamaitachi/scar", KamaitachiFx::scar);
        FxRegistry.register("futon/kamaitachi/wound", KamaitachiFx::wound);
    }

    private static FxStyle edge(float heat) {
        return FxStyle.tile("fude", "noise").uvA(1.0F, 0.9F).scrollA(-0.10F, 0).uvB(1.4F, 1).scrollB(-0.14F, 0).calm(0.55F).ramp(JADE).heat(heat).glow(0.08F).bloom(0.22F).edge(0.03F, 0).edgeSoft(0.08F).soft(0);
    }

    /** 薄い刃の芯。白い縁だけが光る */
    private static FxStyle rim() {
        return FxStyle.strip().ramp(JADE).heat(1.15F).glow(0.45F).bloom(0.5F).warp(0.12F).soft(0);
    }

    private static FxModel weasel(String clip, float speed) {
        return new FxModel("jutsu/kamaitachi").play(clip, speed);
    }

    private static FxStyle fur(FxModel m) {
        return m.skin(FUR).flow("fude", 0.45F).uvB(0.8F, 0.8F).scrollB(0, -0.06F).glow(0.10F).bloom(0.22F);
    }

    /** 腕の振りに沿って走る筆の弧 */
    private static void swing(FxContext c) {
        float tilt = c.param(0, 0), way = c.param(1, 1);
        boolean fp = c.entity() != null && FxAnchor.firstPerson(c.entity());
        Vec3 f = c.dir.normalize(), o = fp ? c.pos.add(f.scale(0.5)).add(0, -0.35, 0) : c.pos;
        float r = fp ? 1.25F : 1.35F;
        FxStyle arc = edge(1.0F), thin = rim();
        c.draw(7, (d, t, age) -> {
            float head = -86 + 172 * CoreCurve.out((age + 0.8F) / 2.4F), tail = -96 + 172 * CoreCurve.smooth((age - 0.6F) / 5F), er = CoreCurve.smooth((t - 0.35F) / 0.65F);
            if (head - tail < 4) return;
            d.at(o).face(f).rotZ(tilt).slash(arc.erode(0.10F + 0.90F * er), r * 0.80F, r, tail * way, head * way);
            d.at(o).face(f).rotZ(tilt).slash(thin.alpha(1 - t), r * 0.97F, r * 1.02F, tail * way, head * way);
        });
    }

    private static final class Blade extends BodyFx<JutsuProjectile> {
        private final FxModel itachi = weasel("kakeru", 1.6F);
        private final FxStyle fur = fur(itachi), back = edge(0.62F).uvA(1.3F, 1.4F).erode(0.42F).alpha(0.85F).edge(0.06F, 0.30F), blade = edge(1.0F), rim = rim();
        private final FxStyle line = Kaze.brush(JADE, 0.7F, 0.5F, 0.06F).heat(1.25F).edge(0.30F, 0.10F), hair = FxStyle.strip().ramp(JADE).heat(0.9F).glow(0.25F).bloom(0.2F).soft(0);
        private final Vec3[][] trail = new Vec3[4][KEEP];
        private final FxPath path = new FxPath();
        private final float tilt = Kamaitachi.TILT[Mth.clamp(Math.round(e.fxParam()), 0, 2)];
        private int count;

        Blade(JutsuProjectile e) {
            super(e);
        }

        private float size(float t) {
            return 1.12F * (0.22F + 0.78F * CoreCurve.back((t + 0.5F) / 5F));
        }

        private float roll(float t) {
            return tilt + 7 * Mth.sin(t * 0.7F);
        }

        /** 刃に沿った向き（傾きを含む右） */
        private static Vec3 span(Vec3 f, float roll) {
            Vec3 r = Math.abs(f.y) > 0.98 ? new Vec3(1, 0, 0) : new Vec3(-f.z, 0, f.x).normalize(), u = r.cross(f);
            float a = roll * Mth.DEG_TO_RAD;
            return r.scale(Mth.cos(a)).add(u.scale(Mth.sin(a)));
        }

        @Override
        protected void update() {
            Vec3 at = e.position(), f = e.velocity().lengthSqr() < 1.0E-6 ? c.dir : e.velocity().normalize();
            float s = size(age);
            Vec3 w = span(f, -roll(age));
            for (int k = 0; k < 4; k++) {
                System.arraycopy(trail[k], 0, trail[k], 1, KEEP - 1);
                float q = k == 0 ? -0.97F : k == 1 ? 0.97F : k == 2 ? -0.42F : 0.36F;
                trail[k][0] = at.add(w.scale(q * s)).add(f.scale(s * (k < 2 ? 0.10 : -0.9)));
            }
            count = Math.min(KEEP, count + 1);
            // 刈られた草の穂先が、刃の通った後から舞い上がる
            Vec3 low = w.y < 0 ? w : w.scale(-1), tip = at.add(low.scale(s * 0.9));
            double y = Targets.groundY(c.level, tip.x, tip.y, tip.z, 1, 2);
            if (!Double.isNaN(y) && tip.y - y < 1.1) {
                Vec3 g = new Vec3(tip.x, y + 0.08, tip.z);
                FxRamp gr = Kaze.leafy(c, g);
                c.emit("leaf_2").ramp(gr).matte().at(g).line(g.subtract(f.scale(1.2)), 0.25F).upward(34).speed(0.10F, 0.26F).inherit(f.scale(0.10)).gravity(0.016F).drag(0.92F).turbulence(0.006F, 0.6F).life(18, 34).size(0.05F, 0.10F).tumble().randomStart().slide().burst(4);
                c.emit("dust_kick").ramp(c.dustRamp(g)).matte().at(g.add(0, 0.1, 0)).ring(0.2F, 0.6F).upward(24).speed(0.02F, 0.07F).inherit(f.scale(0.12)).drag(0.88F).life(9, 16).size(0.14F, 0.26F).burst(1);
            }
        }

        @Override
        public void render(FxDraw d, float partial) {
            float a = age + partial, s = size(a), roll = roll(a);
            Vec3 at = e.at(partial), f = e.heading(partial), cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            float near = Mth.clamp((float) at.distanceTo(cam) / 3.4F, 0.30F, 1);
            s *= near;
            for (int k = 0; k < 4; k++) if (count > 2) ribbon(d, k, a, partial, near);
            // 背後の空気の筋 → 刃 → 白い縁
            d.at(at).face(f).rotZ(roll).slash(back, s * 0.34F, s * 0.98F, -112, 112);
            d.at(at).face(f).rotZ(roll).slash(blade.heat(1.0F), s * 0.72F, s, -98, 98);
            d.at(at).face(f).rotZ(roll).slash(blade.heat(1.0F), s * 0.72F, s, 98, -98);
            d.at(at).face(f).rotZ(roll).slash(rim, s * 0.955F, s * 1.03F, -92, 92);
            d.at(at).face(f).rotZ(roll).slash(rim, s * 0.955F, s * 1.03F, 92, -92);
            itachi.draw(d.at(at.subtract(f.scale(s * 0.52))).face(f).rotZ(roll), 0.72F * s, fur);
        }

        private void ribbon(FxDraw d, int k, float a, float partial, float near) {
            Vec3[] h = trail[k];
            path.clear();
            boolean tip = k < 2;
            for (int i = count - 1; i >= 0; i--) {
                Vec3 p = i + 1 < count ? h[i].lerp(h[i + 1], 1 - partial) : h[i];
                float q = i / (float) KEEP;
                path.add(p.x, p.y + 0.05 * q * Mth.sin(a * 0.5F + i + k), p.z, (tip ? 0.035F : 0.085F) * near * (1 - q) + 0.004F, 1 - q);
            }
            d.ribbon(tip ? hair : line, path);
        }
    }

    // ------------------------------------------------------------ 当たり

    /** 体を抜ける一太刀。三日月が鋭く伸びて、毛羽立って消える */
    private static void cut(FxContext c) {
        float tilt = c.param(0, 0), s = c.scale;
        Vec3 f = c.dir.normalize(), at = c.pos;
        FxStyle arc = edge(1.1F), thin = rim();
        c.draw(9, (d, t, age) -> {
            float k = s * (0.95F + 0.55F * CoreCurve.out(t)), er = CoreCurve.smooth((t - 0.2F) / 0.8F);
            d.at(at.subtract(f.scale(0.75 * s)).add(f.scale(0.5 * t))).face(f).rotZ(tilt).slash(arc.erode(0.04F + 0.96F * er), k * 0.80F, k, -84, 84);
            d.at(at.subtract(f.scale(0.75 * s)).add(f.scale(0.5 * t))).face(f).rotZ(tilt).slash(thin.alpha(1 - er), k * 0.97F, k * 1.03F, -80, 80);
        });
        c.emit("wind_streak").ramp(JADE).heat(1.3F).glow(0.15F).at(at).sphere(0.3F).dir(f, 24).speed(0.3F, 0.65F).drag(0.85F).life(6, 11).size(0.28F, 0.5F).alpha(0.9F, Curve.FADE).burst(5);
        c.emit("feather").ramp(FUR).matte().at(at).sphere(0.35F).dir(f, 60).speed(0.05F, 0.18F).lift(0.04F).gravity(0.006F).drag(0.90F).turbulence(0.010F, 0.6F).life(16, 30).size(0.05F, 0.10F).tumble().randomStart().burst(5);
        FxScreen.shake(0.08F, 4, at, 8);
    }

    /** 壁や地面に残る切り傷 */
    private static void scar(FxContext c) {
        float tilt = c.param(0, 0);
        Vec3 f = c.dir.normalize();
        BlockHitResult h = c.level.clip(new ClipContext(c.pos.subtract(f.scale(0.8)), c.pos.add(f.scale(1.2)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
        Vec3 at = h.getType() == HitResult.Type.MISS ? c.pos : h.getLocation(), n = h.getType() == HitResult.Type.MISS ? Kaze.UP : Vec3.atLowerCornerOf(h.getDirection().getNormal());
        boolean wall = Math.abs(n.y) < 0.5;
        float yaw = wall ? -tilt : (float) Mth.atan2(f.x, f.z) * Mth.RAD_TO_DEG + 90;
        c.decal(FxStyle.sprite("slash_thrust").frame(2).ramp(FxRamp.INK).glow(0).bloom(0).lit(0.7F).alpha(0.9F), at, n, 1.25F, yaw, 160);
        c.decal(FxStyle.sprite("slash_thrust").frame(2).ramp(JADE).heat(1.2F).glow(0.5F).bloom(0.4F), at, n, 1.15F, yaw, 9);
        c.debris(at.add(n.scale(0.1)), n.add(0, 0.5, 0), 0.7F, 0.22F, 5, 0.10F);
        Kaze.dust(c, c.dustRamp(at), 0.24F).at(at.add(n.scale(0.15))).sphere(0.3F).dir(n, 40).speed(0.05F, 0.14F).burst(4);
        c.emit("wind_streak").ramp(JADE).heat(1.2F).glow(0.1F).at(at).sphere(0.2F).dir(n, 60).speed(0.2F, 0.45F).drag(0.84F).life(6, 10).size(0.22F, 0.4F).alpha(0.9F, Curve.FADE).burst(5);
    }

    /** 薬が切れて、三つの傷が一度に開く。三匹は三方へ跳ねて風にほどける */
    private static void wound(FxContext c) {
        Entity e = c.entity();
        float s = c.scale;
        Vec3 f = c.dir.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : c.dir.normalize();
        FxStyle slit = FxStyle.strip().ramp(FxRamp.stops(0F, 0x0A2A28, 0.35F, 0x2FA88C, 0.6F, 0xB8FFE4, 1F, 0xFFFFFF)).heat(1.2F).glow(0.5F).bloom(0.8F).soft(0).bias(0.6F), veil = edge(0.9F).edge(0.10F, 0.35F);
        c.draw(15, (d, t, age) -> {
            Vec3 at = e != null && e.isAlive() ? Targets.center(e) : c.pos;
            for (int i = 0; i < 3; i++) {
                float q = age - i * 1.2F;
                if (q < 0) continue;
                float open = CoreCurve.out(q / 2F), gone = CoreCurve.smooth((q - 3) / 8F);
                Vec3 w = Blade.span(f, -Kamaitachi.TILT[i]).scale(s * 1.45 * open);
                d.beam(slit.alpha(1 - gone).erode(gone), at.subtract(w), at.add(w), 0.10F * s * (1 - 0.7F * gone));
                d.at(at.subtract(f.scale(s))).face(f).rotZ(Kamaitachi.TILT[i]).slash(veil.erode(0.15F + 0.85F * CoreCurve.smooth(q / 9F)), s * (0.7F + 0.5F * open), s * (1.0F + 0.9F * open), -70, 70);
            }
        });
        for (int i = 0; i < 3; i++) {
            FxModel m = weasel("kiru", 1);
            FxStyle fur = fur(m);
            float yaw = c.rand(-20, 20) + i * 120 + 60;
            Vec3 way = new Vec3(Mth.sin(yaw * Mth.DEG_TO_RAD), 0.34, Mth.cos(yaw * Mth.DEG_TO_RAD)).normalize();
            c.draw(i, 13, (d, t, age) -> {
                Vec3 from = e != null && e.isAlive() ? Targets.center(e) : c.pos, at = from.add(way.scale(s * (0.4 + 2.3 * CoreCurve.out(t)))).add(0, -1.1 * t * t, 0);
                m.draw(d.at(at).face(way.add(0, -0.9 * t, 0).normalize()).rotZ(yaw), 0.55F * s * CoreCurve.back((age + 1) / 4F), fur.erode(CoreCurve.smooth((t - 0.45F) / 0.55F)));
            });
        }
        for (int i = 1; i <= 4; i++) c.emit("leaf_" + i).ramp(JADE).matte().at(c.pos).sphere(0.4F).outward().speed(0.15F, 0.40F).gravity(0.010F).drag(0.90F).turbulence(0.010F, 0.5F).life(20, 40).size(0.06F, 0.12F).tumble().randomStart().burst(5);
        c.draw(7, (d, t, age) -> d.warpRing(c.pos, 3.2F * s, t, 0.22F, 0.9F * (1 - t)));
        FxScreen.shake(0.18F, 7, c.pos, 12);
    }
}
