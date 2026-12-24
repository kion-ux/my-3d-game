package dev.kiso.ninkai.client.jutsu.futon;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 風遁・花吹雪の見た目。
 * 題: 一輪の桜。何百枚もの花びらが、蕾 → 五弁の花 → 花筏の奔流 → 相手の体で咲く花、と同じ花を形を変えて描く。
 * 流れ: 地面から花びらが寄り集まる(0〜7) → 鱗のように重なった蕾の渦に姿が消える(〜40) → 五弁の大輪に開く(3) → 花芯から奔流が走る(17) → 切られた相手から花が咲く → 花びらが舞い落ち、地に敷く(60)
 * 見せ場: 三人称=術者の前で開く人より大きな桜と、そこから伸びる花の川。一人称=視界の縁を流れる花びらが正面で花の形に開き、中心から的へ抜けていく
 */
final class HanafubukiFx {
    /** 花を運ぶ風: 桜鼠 → 淡い桃 → 白 */
    private static final FxRamp KASUMI = FxRamp.stops(0F, 0x8C5A72, 0.24F, 0xC78DA4, 0.46F, 0xEBC3CE, 0.68F, 0xFBE9EA, 0.86F, 0xFFFAF7, 1F, 0xFFFFFF);
    private static final Set<Entity> HIDDEN = Collections.newSetFromMap(new WeakHashMap<>());

    private HanafubukiFx() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(RenderLivingEvent.Pre.class, HanafubukiFx::hide);
        FxRegistry.registerEntity("futon/hanafubuki/veil", (JutsuZone e) -> new Veil(e));
        FxRegistry.registerEntity("futon/hanafubuki/stream", (JutsuProjectile e) -> new Stream(e));
        FxRegistry.register("futon/hanafubuki/bloom", HanafubukiFx::bloom);
    }

    @SuppressWarnings("rawtypes")
    private static void hide(RenderLivingEvent.Pre e) {
        if (!HIDDEN.isEmpty() && HIDDEN.contains(e.getEntity())) e.setCanceled(true);
    }

    /** 花びらを敷き詰めた流れる面 */
    private static FxStyle field(float u, float v, float su, float sv) {
        return FxStyle.tile("hana").uvA(u, v).scrollA(su, sv).calm(0.10F).ramp(Hanabira.SAKURA).glow(0).bloom(0).lit(0.55F).soft(0.1F).edgeSoft(0.04F);
    }

    /** 蕾の輪郭。すぼまった足元、低い腹、尖った頂 */
    private static float bud(float h) {
        return 1.52F * (float) Math.pow(Mth.sin(Mth.PI * Mth.clamp(0.13F + 0.86F * (float) Math.pow(h, 0.72), 0, 1)), 0.95);
    }

    /** 捻れて重なる五枚の花弁の稜 */
    private static float lobe(float an, float h, float a) {
        float s = Mth.cos(2.5F * (an - a * 0.44F) + h * 3.6F);
        return 0.84F + 0.28F * (float) Math.pow(Math.abs(s), 0.6);
    }

    // ------------------------------------------------------------ 蕾の渦

    private static final class Veil extends BodyFx<JutsuZone> {
        private static final float TALL = 3.3F, FLY = 3.4F;
        private final Hanabira hana = new Hanabira(640, "hanabira", Hanabira.SAKURA, e.seed());
        private final FxStyle inner = field(3, 2.2F, -0.050F, 0.016F), outer = field(4, 2.6F, -0.034F, 0.010F), band = Kaze.brush(KASUMI, 1.1F, 0.6F, 0.07F).edge(0.30F, 0.16F).heat(1.15F);
        private final float[] xy = new float[2];
        private FxGround ground;
        private Vec3 base, look = new Vec3(0, 0, 1);
        private int open = -1;

        Veil(JutsuZone e) {
            super(e);
            LoopSound.follow(e, "futon.hanafubuki.loop", 0.9F, () -> !e.ending()).fade(5, 6);
        }

        private Entity host() {
            Entity h = e.host();
            return h != null ? h : e.owner();
        }

        @Override
        protected void update() {
            Vec3 at = e.position();
            Entity h = host();
            if (h != null && (open < 0 || age - open < 4)) {
                look = h.getLookAngle();
                look = new Vec3(look.x, Mth.clamp(look.y, -0.6, 0.6), look.z).normalize();
            }
            if (e.ending() && open < 0) {
                open = age;
                base = at;
                ground = FxGround.around(c.level, at, 7);
                if (h != null) HIDDEN.remove(h);
                burst(at);
            }
            if (open >= 0) return;
            if (h != null && age >= 5) HIDDEN.add(h);
            if (age == 0) {
                Kaze.parted(c, at, 1.9F, 46);
                Kaze.dust(c, c.dustRamp(at), 0.7F).alpha(0.45F, Curve.HOLD_FADE).at(at.add(0, 0.2, 0)).ring(1.4F, 0.5F).tangent().speed(0.08F, 0.18F).burst(5);
            }
            if (age % 2 == 0) c.emit("petal_" + (1 + age / 2 % 4)).ramp(Hanabira.SAKURA).matte().at(at.add(0, 0.5, 0)).ring(2.0F, 0.6F).orbit(Kaze.UP, -13).lift(0.05F).speed(0.02F, 0.08F).life(16, 30).size(0.07F, 0.12F).tumble().randomStart().burst(2);
        }

        private void burst(Vec3 at) {
            Vec3 mid = at.add(0, 1.4, 0);
            c.draw(9, (d, t, age) -> d.warpRing(mid.add(look.scale(1.2)), 3.4F, t, 0.22F, 1.0F * (1 - t)));
            Kaze.parted(c, at, 2.4F, 50);
            for (int i = 1; i <= 4; i++) c.emit("petal_" + i).ramp(Hanabira.SAKURA).matte().at(mid).sphere(1.4F).outward().speed(0.10F, 0.34F).drag(0.90F).gravity(0.006F).turbulence(0.010F, 0.6F).life(30, 56).size(0.07F, 0.13F).tumble().randomStart().burst(6);
            FxScreen.shake(0.20F, 7, at, 12);
            if (c.mine()) {
                FxScreen.speedLines(0.35F, 8, 0xFFE4EA);
                FxScreen.radialBlur(0.14F, 6);
            }
        }

        @Override
        public void end() {
            Entity h = host();
            if (h != null) HIDDEN.remove(h);
        }

        @Override
        public void render(FxDraw d, float partial) {
            float a = age + partial, te = open < 0 ? -1 : a - open;
            Vec3 at = open < 0 ? e.at(partial) : base;
            Entity h = host();
            boolean fp = h != null && FxAnchor.firstPerson(h);
            float come = CoreCurve.out((a - 1) / 8F), gone = te < 0 ? 0 : CoreCurve.clamp(te / 4F);
            if (gone < 1) {
                if (!fp) {
                    // 花びらの隙間を埋める二枚の面。逆向きに流れて厚みを作る
                    for (int k = 0; k < 2; k++) {
                        float kk = 0.74F + 0.16F * k, blow = 1 + 0.9F * CoreCurve.out(gone);
                        d.at(at).lathe((k == 0 ? inner : outer).heat(k == 0 ? 0.62F : 0.86F).erode(Math.max(1 - come, gone) * 0.96F), 30, 12, (u, v, o) -> {
                            o.set(bud(v) * kk * blow * lobe(u * Mth.TWO_PI, v, a), 0.06F + TALL * v * come, 1, 0.72F + 0.42F * v);
                            o.du = -0.8F * v;
                        });
                    }
                }
                for (int i = 0; i < 6; i++) {
                    int k = i;
                    float c0 = Mth.frac(a * (0.017F + 0.004F * (i % 3)) + i * 0.618F) * 1.3F - 0.15F, off = fp ? 1.55F : 1.16F + 0.12F * (i % 3), w = fp ? 0.05F : 0.10F + 0.05F * (i % 2);
                    d.at(at).cloth(band.erode(Math.max(1 - come, gone)), 30, 3, (u, v, o) -> {
                        float tip = Mth.sin(Mth.PI * Mth.clamp(0.04F + u * 0.92F, 0, 1)), y = c0 + (u - 0.5F) * 0.42F + (v - 0.5F) * w * tip, an = -(k * 2.399F - u * 3.9F - a * 0.45F), r = bud(Mth.clamp(y, 0, 1)) * off + 0.1F;
                        o.set(Mth.sin(an) * r, TALL * y, Mth.cos(an) * r);
                        o.erode = y < 0.02F || y > 1.02F ? 1 : 0;
                        o.heat = 0.72F + 0.42F * tip;
                    });
                }
            }
            petals(d.at(at), at, a, te, fp, h, partial);
            d.light(at.add(0, 1.5, 0), 6, 0xFFB8CC, 0.45F * come * (te < 0 ? 1 : Math.max(0, 1 - te / 14F)));
        }

        /** 蕾・花・舞い落ちる花びらを同じ一群で描く */
        private void petals(FxDraw d, Vec3 at, float a, float te, boolean fp, Entity h, float partial) {
            Vec3 dir = look, right = Kaze.UP.cross(dir).normalize(), up = dir.cross(right), eye = fp ? h.getEyePosition(partial).subtract(at) : Vec3.ZERO, view = fp ? h.getViewVector(partial) : dir;
            float t0 = te < 0 ? a : open;
            hana.begin();
            for (int i = 0; i < hana.n; i++) {
                float b = hana.b[i], q = hana.c[i], s = hana.e[i], ang = hana.a[i] * Mth.TWO_PI;
                boolean loose = i % 5 == 0;
                // 蕾: 上へ昇りながら回る
                float k = CoreCurve.smooth((t0 - b * 4) / 6F), hh = Mth.frac(s + t0 * (0.010F + 0.004F * q)), r = bud(hh) * (0.90F + 0.22F * q) * (loose ? 1.45F : 1), y = 0.05F + TALL * hh, spin = t0 * (0.40F + 0.12F * b) * (loose ? 0.8F : 1);
                r = Mth.lerp(k, 3.2F + 2.2F * q, r);
                y = Mth.lerp(k, 0.04F, y);
                if (fp) r = Math.max(r * 1.25F, 1.5F);
                float an = ang + spin;
                if (loose && !fp) {
                    // 裾を引く二筋の花の帯。地面から巻き込まれていく
                    float w = Mth.frac(s * 3 + t0 * 0.022F), arm = (i / 5 % 2) * Mth.PI;
                    r = Mth.lerp(k, r, 1.2F + 2.3F * (1 - w) * (1 - w) + 0.35F * (q - 0.5F));
                    y = Mth.lerp(k, y, 0.10F + 1.9F * w * w + 0.35F * b);
                    an = Mth.rotLerp(k, an * Mth.RAD_TO_DEG, (arm + t0 * 0.34F + w * 2.6F + 0.5F * (b - 0.5F)) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
                    hh = 0.12F + 0.76F * w;
                } else r *= Mth.lerp(k, 1, lobe(an, hh, t0));
                float sn = Mth.sin(an), cs = Mth.cos(an), px = sn * r, py = y, pz = cs * r;
                float lx = cs, ly = 0.45F, lz = -sn, ux = sn, uy = 0.25F, uz = cs, roll = 0.55F * Mth.sin(t0 * 0.5F + i) + (loose ? t0 * 0.35F : 0), len = (0.150F + 0.085F * b) * CoreCurve.out((t0 - b * 4) / 3F), shade = 0.70F + 0.30F * q - 0.16F * (1 - hh);
                float edge = Math.min(1, Math.min(hh, 1 - hh) * 9);
                len *= Mth.lerp(k, 1, edge);
                if (te >= 0) {
                    if (loose || i % 11 == 0) {
                        // 渦がほどけて舞い落ち、地に敷く
                        float fly = 1.0F * (1 - (float) Math.exp(-te * 0.13F)) * (1 + 1.8F * q), sway = 0.22F * Mth.sin(te * 0.21F + i) * CoreCurve.clamp(te / 8F), fall = 0.050F * te * CoreCurve.clamp(te / 14F) * (0.7F + 0.6F * b);
                        px += sn * fly + cs * (0.9F * (1 - (float) Math.exp(-te * 0.18F)) + sway);
                        pz += cs * fly - sn * (0.9F * (1 - (float) Math.exp(-te * 0.18F)) + sway);
                        py = py + 0.5F * (1 - (float) Math.exp(-te * 0.2F)) - fall;
                        float g = (float) (ground.height(at.x + px, at.z + pz) - at.y) + 0.03F;
                        float lay = CoreCurve.clamp((g + 0.25F - py) / 0.25F);
                        py = Math.max(py, g);
                        roll += te * (0.18F + 0.12F * b) * (1 - lay);
                        ly = Mth.lerp(lay, 0.45F * Mth.cos(te * 0.17F + i), 0);
                        ux *= 1 - lay;
                        uz *= 1 - lay;
                        uy = Mth.lerp(lay, uy, 1);
                        if (lay > 0.99F) roll = 0.3F * (b - 0.5F);
                        len *= 1 - CoreCurve.smooth((te - 34 - 14 * b) / 9F);
                    } else {
                        // 五弁の花に開き、花芯から奔流に吸い込まれて飛ぶ
                        float ax = Hanabira.flower(hana.a[i], b, q, xy) + te * 0.05F, big = (fp ? 3.0F : 2.35F) * CoreCurve.back(te / 3.2F), fx = xy[0] * Mth.cos(te * 0.05F) + xy[1] * Mth.sin(te * 0.05F), fy = xy[1] * Mth.cos(te * 0.05F) - xy[0] * Mth.sin(te * 0.05F), rho = Mth.sqrt(fx * fx + fy * fy);
                        float go = Math.max(0, te - FLY - rho * 3.2F), draw = CoreCurve.smooth(go / 6F), fwd = 1.15F + 0.75F * rho * rho * (1 - draw) + 0.35F * go + 0.085F * go * go, tw = go * 0.30F;
                        float rad = big * Mth.lerp(draw, 1, 0.30F), gx = (fx * Mth.cos(tw) + fy * Mth.sin(tw)) * rad, gy = (fy * Mth.cos(tw) - fx * Mth.sin(tw)) * rad, m = CoreCurve.out(te / 2.4F);
                        float ox = (float) (right.x * gx + up.x * gy + dir.x * fwd), oy = 1.45F + (float) (right.y * gx + up.y * gy + dir.y * fwd), oz = (float) (right.z * gx + up.z * gy + dir.z * fwd);
                        px = Mth.lerp(m, px, ox);
                        py = Mth.lerp(m, py, oy);
                        pz = Mth.lerp(m, pz, oz);
                        float ls = Mth.sin(ax) * (1 - draw), lc = Mth.cos(ax) * (1 - draw), lf = 0.35F + 1.4F * draw;
                        lx = Mth.lerp(m, lx, (float) (right.x * ls + up.x * lc + dir.x * lf));
                        ly = Mth.lerp(m, ly, (float) (right.y * ls + up.y * lc + dir.y * lf));
                        lz = Mth.lerp(m, lz, (float) (right.z * ls + up.z * lc + dir.z * lf));
                        ux = Mth.lerp(m, ux, (float) -dir.x);
                        uy = Mth.lerp(m, uy, (float) -dir.y);
                        uz = Mth.lerp(m, uz, (float) -dir.z);
                        roll = Mth.lerp(m, roll, 0.35F * (s - 0.5F) + go * 0.4F);
                        shade = Mth.lerp(m, shade, 0.62F + 0.38F * CoreCurve.clamp(rho * 1.3F) - 0.10F * s);
                        len = (0.19F + 0.07F * s) * (1 - CoreCurve.smooth((go - 6) / 5F));
                        if (fp && rho < 0.42F) len = 0;
                    }
                }
                if (fp && te < 0) {
                    // 自分の視界の真ん中は空けておく
                    double ex = px - eye.x, ey = py - eye.y, ez = pz - eye.z, dd = (ex * view.x + ey * view.y + ez * view.z) / Math.sqrt(ex * ex + ey * ey + ez * ez + 1.0E-6);
                    len *= 1 - 0.85F * CoreCurve.smooth((float) (dd - 0.72) / 0.18F);
                }
                hana.put(i, px, py, pz, lx, ly, lz, ux, uy, uz, roll, len, len * 0.80F, 0.22F, shade);
            }
            hana.draw(d);
        }
    }

    // ------------------------------------------------------------ 花の奔流

    private static final class Stream extends BodyFx<JutsuProjectile> {
        private static final float LAG = 8.5F;
        private final Hanabira hana = new Hanabira(560, "hanabira", Hanabira.SAKURA, e.seed());
        private final FxStyle core = field(1.4F, 1, -0.13F, 0.02F).edge(0.16F, 0).edgeSoft(0.10F).heat(0.80F), band = Kaze.brush(KASUMI, 1.3F, 0.7F, -0.12F).edge(0.22F, 0.16F).heat(1.15F);
        private final List<Vec3> way = new ArrayList<>();
        private int stop = -1;
        private boolean wall;
        private FxGround ground;

        Stream(JutsuProjectile e) {
            super(e);
            LoopSound.follow(e, "futon.hanafubuki.stream", 1.3F, () -> !e.ending()).fade(1, 8);
            way.add(e.position());
        }

        @Override
        protected void update() {
            if (stop >= 0) return;
            Vec3 at = e.position();
            way.add(at);
            if (e.ending()) {
                stop = way.size() - 1;
                Vec3 f = dir(stop - 1);
                wall = !c.level.getBlockState(BlockPos.containing(at.add(f.scale(1.0)))).isAir() || !c.level.getBlockState(BlockPos.containing(at.add(f.scale(0.4)))).isAir();
                ground = FxGround.around(c.level, at, 9);
                c.draw(8, (d, t, age) -> d.warpRing(at, 2.8F, t, 0.22F, 0.9F * (1 - t)));
                for (int i = 1; i <= 4; i++) c.emit("petal_" + i).ramp(Hanabira.SAKURA).matte().at(at).sphere(0.6F).outward().speed(0.14F, 0.40F).drag(0.88F).gravity(0.008F).turbulence(0.010F, 0.6F).life(28, 52).size(0.07F, 0.13F).tumble().randomStart().burst(6);
                return;
            }
            // 地をかすめる時は草がなびき、塵が立つ
            if (age % 2 == 0) {
                double y = Targets.groundY(c.level, at.x, at.y, at.z, 1, 3);
                if (!Double.isNaN(y)) {
                    Vec3 g = new Vec3(at.x, y, at.z);
                    Kaze.dust(c, c.dustRamp(g), 0.55F).alpha(0.35F, Curve.HOLD_FADE).at(g.add(0, 0.2, 0)).ring(0.5F, 0.5F).dir(dir(way.size() - 1), 40).speed(0.1F, 0.3F).burst(2);
                }
            }
        }

        private Vec3 at(float t) {
            t = Mth.clamp(t, 0, way.size() - 1.001F);
            int i = (int) t;
            return way.get(i).lerp(way.get(Math.min(i + 1, way.size() - 1)), t - i);
        }

        private Vec3 dir(float t) {
            Vec3 v = at(t + 0.5F).subtract(at(t - 0.5F));
            return v.lengthSqr() < 1.0E-6 ? (e.getDeltaMovement().lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : e.getDeltaMovement().normalize()) : v.normalize();
        }

        /** 川の太さ。頭は細く、すぐ後ろが一番太い */
        private static float wide(float lag) {
            return 0.10F + 1.02F * CoreCurve.out(lag / 2.4F) * (1 - 0.30F * CoreCurve.smooth((lag - 3) / 6F));
        }

        @Override
        public void render(FxDraw d, float partial) {
            float now = age + partial;
            Vec3 org = way.get(0), end = way.get(way.size() - 1);
            float dead = stop < 0 ? 0 : CoreCurve.clamp((now - stop) / LAG);
            // 芯: 花びらで編んだ管と、巻きつく霞の筋
            float from = Math.max(0, now - LAG * 0.95F), to = Math.min(now, stop < 0 ? now : stop);
            if (to - from > 0.3F) {
                Vec3[] p = new Vec3[19], r = new Vec3[19], u = new Vec3[19];
                float[] lag = new float[19];
                for (int i = 0; i <= 18; i++) {
                    float t = Mth.lerp(i / 18F, from, to);
                    Vec3 f = dir(t);
                    p[i] = at(t).subtract(org);
                    r[i] = Math.abs(f.y) > 0.97 ? new Vec3(1, 0, 0) : Kaze.UP.cross(f).normalize();
                    u[i] = f.cross(r[i]);
                    lag[i] = now - t;
                }
                d.at(org).cloth(core.erode(0.08F + 0.92F * dead), 18, 12, (q, v, o) -> {
                    int i = Math.min(18, Math.round(q * 18));
                    float an = v * Mth.TWO_PI + lag[i] * 0.4F - now * 0.5F, w = wide(lag[i]) * 0.62F * (1 + 0.12F * Mth.sin(v * 3 * Mth.TWO_PI + lag[i] * 2));
                    set(o, p[i], r[i], u[i], Mth.cos(an) * w, Mth.sin(an) * w);
                    o.heat = 0.80F + 0.25F * Mth.sin(an);
                });
                for (int k = 0; k < 4; k++) {
                    float ph = k * Mth.HALF_PI + 0.4F, thin = 0.09F + 0.05F * (k % 2);
                    d.at(org).cloth(band.erode(0.06F + 0.94F * dead), 18, 2, (q, v, o) -> {
                        int i = Math.min(18, Math.round(q * 18));
                        float an = ph + lag[i] * 0.62F - now * 0.55F + (v - 0.5F) * 0.55F, w = wide(lag[i]) * (1.12F + thin) + 0.05F;
                        set(o, p[i], r[i], u[i], Mth.cos(an) * w, Mth.sin(an) * w);
                        o.heat = 0.75F + 0.4F * q;
                    });
                }
            }
            hana.begin();
            for (int i = 0; i < hana.n; i++) {
                float b = hana.b[i], q = hana.c[i], s = hana.e[i], lag = LAG * (float) Math.pow(b, 1.15), t = now - lag;
                if (t < -0.2F) continue;
                boolean loose = i % 6 == 0;
                float prof = wide(lag) * (0.62F + 0.50F * q) * (loose ? 1.5F : 1), an = hana.a[i] * Mth.TWO_PI + lag * 0.62F - now * 0.55F, len = (0.155F + 0.085F * s) * CoreCurve.out((t + 0.2F) / 1.5F), shade = 0.70F + 0.30F * q;
                float on = stop < 0 ? t : Math.min(t, stop), sig = t - on;
                Vec3 f = dir(on), r = Math.abs(f.y) > 0.97 ? new Vec3(1, 0, 0) : Kaze.UP.cross(f).normalize(), u = f.cross(r), p = at(on).subtract(org);
                float ca = Mth.cos(an), sa = Mth.sin(an), sway = 0.16F * Mth.sin(on * 0.9F + lag);
                float px = (float) (p.x + r.x * (ca * prof + sway) + u.x * sa * prof), py = (float) (p.y + r.y * (ca * prof + sway) + u.y * sa * prof), pz = (float) (p.z + r.z * (ca * prof + sway) + u.z * sa * prof);
                float rx = (float) (r.x * ca + u.x * sa), ry = (float) (r.y * ca + u.y * sa), rz = (float) (r.z * ca + u.z * sa), tx = (float) (r.x * sa - u.x * ca), ty = (float) (r.y * sa - u.y * ca), tz = (float) (r.z * sa - u.z * ca);
                float lx = (float) f.x + tx * 0.7F, ly = (float) f.y + ty * 0.7F, lz = (float) f.z + tz * 0.7F, roll = 0.6F * Mth.sin(now * 0.6F + i) + (loose ? now * 0.5F : 0);
                float ux = rx, uy = ry, uz = rz;
                if (sig > 0) {
                    // 行き着いた花びらから順に、弾けて舞い、地に敷く
                    float go = (1 - (float) Math.exp(-sig * 0.17F)) / 0.17F, out = (0.10F + 0.26F * q) * go, fw = (wall ? -0.10F - 0.16F * s : 0.14F + 0.26F * s) * go, sw = 0.30F * Mth.sin(sig * 0.19F + i * 1.7F) * CoreCurve.clamp(sig / 10F);
                    px += rx * out + (float) f.x * fw + (float) r.x * sw;
                    py += ry * out * 0.8F + (float) f.y * fw + 0.06F * go - 0.050F * sig * CoreCurve.clamp(sig / 16F) * (0.7F + 0.6F * s);
                    pz += rz * out + (float) f.z * fw + (float) r.z * sw;
                    float g = (float) (ground.height(org.x + px, org.z + pz) - org.y) + 0.03F, lay = CoreCurve.clamp((g + 0.25F - py) / 0.25F);
                    py = Math.max(py, g);
                    roll += sig * (0.20F + 0.14F * s) * (1 - lay);
                    ly = Mth.lerp(lay, ly + Mth.cos(sig * 0.16F + i), 0);
                    ux *= 1 - lay;
                    uz *= 1 - lay;
                    uy = Mth.lerp(lay, uy, 1);
                    if (lay > 0.99F) roll = 0.3F * (s - 0.5F);
                    len *= 1 - CoreCurve.smooth((sig - 38 - 14 * q) / 9F);
                }
                hana.put(i, px, py, pz, lx, ly, lz, ux, uy, uz, roll, len, len * 0.80F, 0.22F, shade);
            }
            hana.draw(d.at(org));
            if (stop < 0) d.light(at(now), 5, 0xFFB8CC, 0.5F);
            else if (now - stop < 14) d.light(end, 6, 0xFFB8CC, 0.6F * (1 - (now - stop) / 14F));
        }

        private static void set(FxDraw.Node o, Vec3 p, Vec3 r, Vec3 u, float x, float y) {
            o.set((float) (p.x + r.x * x + u.x * y), (float) (p.y + r.y * x + u.y * y), (float) (p.z + r.z * x + u.z * y));
        }
    }

    // ------------------------------------------------------------ 相手の体で咲く花

    private static void bloom(FxContext c) {
        Vec3 dir = c.dir.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : c.dir.normalize(), right = Math.abs(dir.y) > 0.95 ? new Vec3(1, 0, 0) : Kaze.UP.cross(dir).normalize(), up = dir.cross(right), at = c.pos;
        Hanabira hana = new Hanabira(300, "hanabira", Hanabira.SAKURA, c.random.nextInt(9999));
        float size = 2.15F * c.scale, yaw = c.rand(-0.3F, 0.3F);
        float[] xy = new float[2];
        FxGround g = c.ground(5);
        c.draw(60, (d, t, age) -> {
            float big = size * CoreCurve.back((age + 0.6F) / 3F), let = Math.max(0, age - 7);
            hana.begin();
            for (int i = 0; i < hana.n; i++) {
                float b = hana.b[i], q = hana.c[i], s = hana.e[i], ax = Hanabira.flower(hana.a[i], b, q, xy) + yaw, turn = yaw + age * 0.02F, cs = Mth.cos(turn), sn = Mth.sin(turn), x = xy[0] * cs + xy[1] * sn, y = xy[1] * cs - xy[0] * sn, rho = Mth.sqrt(x * x + y * y);
                float go = Math.max(0, let - rho * 3 - 3 * s), fly = (1 - (float) Math.exp(-go * 0.15F)) / 0.15F, sway = 0.26F * Mth.sin(go * 0.2F + i) * CoreCurve.clamp(go / 8F), k = big + (0.05F + 0.13F * s) * fly, z = -0.55F * rho * rho * big + 0.10F * fly * (s - 0.3F);
                float px = (float) (right.x * (x * k + sway) + up.x * y * k + dir.x * z), py = (float) (up.y * y * k + dir.y * z) + 0.045F * fly - 0.048F * go * CoreCurve.clamp(go / 14F), pz = (float) (right.z * (x * k + sway) + up.z * y * k + dir.z * z);
                float gy = (float) (g.height(at.x + px, at.z + pz) - at.y) + 0.03F, lay = go > 0 ? CoreCurve.clamp((gy + 0.25F - py) / 0.25F) : 0;
                if (go > 0) py = Math.max(py, gy);
                float ls = Mth.sin(ax + age * 0.02F), lc = Mth.cos(ax + age * 0.02F), lf = -0.7F * rho, live = CoreCurve.clamp(go / 6F);
                float lx = (float) (right.x * ls + up.x * lc + dir.x * lf), ly = Mth.lerp(lay, (float) (up.y * lc + dir.y * lf) + live * Mth.cos(go * 0.17F + i), 0), lz = (float) (right.z * ls + up.z * lc + dir.z * lf);
                float roll = lay > 0.99F ? 0.2F : 0.30F * (s - 0.5F) + go * (0.18F + 0.12F * q), len = (0.165F + 0.06F * s) * c.scale * CoreCurve.out((age + 0.5F) / 2F) * (1 - CoreCurve.smooth((age - 40 - 10 * q) / 9F));
                hana.put(i, px, py, pz, lx, ly, lz, (float) -dir.x * (1 - lay), Mth.lerp(lay, (float) -dir.y, 1), (float) -dir.z * (1 - lay), roll, len, len * 0.80F, 0.22F, 0.55F + 0.45F * CoreCurve.clamp(rho * 1.4F) - 0.08F * q);
            }
            hana.draw(d.at(at));
        });
        // 花芯のしべと、花を開かせる風の輪
        FxStyle stem = Kaze.brush(FxRamp.stops(0F, 0xB84A62, 0.35F, 0xF0A070, 0.7F, 0xFFE7A8, 1F, 0xFFFBE0), 1, 0.5F, 0).edge(0.02F, 0.2F).heat(1.1F).glow(0.12F), ring = Kaze.ring(KASUMI, 5, 0.10F);
        c.draw(13, (d, t, age) -> {
            d.at(at).face(dir.scale(-1));
            for (int i = 0; i < 14; i++) {
                float an = i * Mth.TWO_PI / 14 + yaw, l = size * (0.24F + 0.07F * (i % 3)) * CoreCurve.back((age + 0.5F) / 3F);
                d.push().rotZ(an * Mth.RAD_TO_DEG).cloth(stem.erode(CoreCurve.smooth((t - 0.4F) / 0.6F)), 6, 2, (u, v, o) -> o.set((v - 0.5F) * (0.018F + (u > 0.8F ? 0.035F : 0)) * size, u * l, 0.12F * size + 0.34F * u * l)).pop();
            }
            Kaze.torus(d.at(at).standOn(dir), ring.erode(0.20F + 0.80F * CoreCurve.smooth(t)), size * (0.5F + 0.95F * CoreCurve.out(t)), 0.10F * size * (1 - 0.6F * t), 36, 0.14F, age);
        });
        c.draw(7, (d, t, age) -> d.warpRing(at, 2.4F * c.scale, t, 0.22F, 0.9F * (1 - t)));
        c.light(5, 0xFFB8CC, 0.9F, 12);
        FxScreen.shake(0.14F, 5, at, 10);
    }
}
