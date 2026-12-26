package dev.kiso.ninkai.client.jutsu.saton;

import static dev.kiso.ninkai.jutsu.pack.saton.Jikai.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 砂遁・磁界の見た目 */
final class JikaiFx {
    private static final FxRamp SUNA = SunaNami.SUNA, KURO = KuroganeFx.SATETSU, TETSU = KuroganeFx.TETSU;
    private static final FxRamp BAN = FxRamp.stops(0F, 0x100B0C, 0.22F, 0x2C2020, 0.42F, 0x5C4632, 0.62F, 0xA8854E, 0.80F, 0xE4C684, 1F, 0xFFF4D2);
    /** 盤の半径 */
    private static final float BANKEI = 3.3F;

    private JikaiFx() {}

    static void register() {
        FxRegistry.registerEntity("saton/jikai/ban", (JutsuZone z) -> new Ban(z));
        FxRegistry.registerEntity("saton/jikai/tama", (JutsuProjectile p) -> new Tama(p));
        FxRegistry.register("saton/jikai/gyaku", JikaiFx::gyaku);
        FxRegistry.register("saton/jikai/tsuku", JikaiFx::tsuku);
        FxRegistry.register("saton/jikai/kuttsuku", JikaiFx::kuttsuku);
        FxRegistry.register("saton/jikai/hanatsu", JikaiFx::hanatsu);
        FxRegistry.register("saton/jikai/kiku", JikaiFx::kiku);
    }

    private static FxStyle tama() {
        return FxStyle.tile("noise").uvA(4, 3).calm(0.8F).ramp(TETSU).glow(0).bloom(0).lit(0.9F).soft(0).solid(true);
    }

    /** 棘を波打たせる鉄の塊。磁石に吸われた砂鉄は、こういう棘の玉になる */
    private static void togedama(FxDraw d, FxStyle s, Vec3 at, float r, float toge, float t, float er) {
        d.at(at).cloth(s.erode(er), 46, 26, (u, v, o) -> {
            float a = u * Mth.TWO_PI, b = (v - 0.5F) * Mth.PI, cb = Mth.cos(b);
            // 段ごとに半つずれた棘の列。根もとが太く、先が鋭い
            float dan = v * 7, i = Mth.floor(dan), n = Math.max(3, Math.round(11 * Mth.cos(((i + 0.5F) / 7 - 0.5F) * Mth.PI))), x = Math.abs(((a / Mth.TWO_PI * n + (i % 2) * 0.5F + t * 0.006F * (i % 2 == 0 ? 1 : -1) * 7) % 1 + 1) % 1 - 0.5F) * 2, y = Math.abs(dan - i - 0.5F) * 2, k = Math.max(0, 1 - (float) Math.sqrt(x * x + y * y));
            float nami = 0.75F + 0.45F * Mth.sin(t * 0.42F + i * 1.3F + a * 2), h = r * (0.72F + toge * nami * k * k);
            o.set(h * cb * Mth.cos(a), h * Mth.sin(b), h * cb * Mth.sin(a));
            o.heat = 0.16F + 0.34F * k + 0.62F * k * k * k + 0.14F * Mth.sin(b);
        });
    }

    // ------------------------------------------------------------ 方位盤・針・力の筋

    private static final class Ban extends BodyFx<JutsuZone> {
        private final FxModel waku = new FxModel("jutsu/jikai_ban"), hari = new FxModel("jutsu/jikai_hari");
        private final FxStyle wakuS = waku.plain().lit(1).glow(0).bloom(0), hariS = hari.plain().lit(1).glow(0).bloom(0), men = FxStyle.sprite("jikai_ban").ramp(BAN).glow(0).bloom(0).lit(1).soft(0).solid(true), suji = FxStyle.tile("satetsu").ramp(KURO).glow(0).bloom(0).lit(0.95F).soft(0).edgeSoft(0.10F), tama = tama(),
            nagare = FxStyle.tile("satetsu_u").ramp(KURO).heat(0.9F).glow(0).bloom(0).lit(0.9F).soft(0);
        private final FxGround g;
        private final FxPath michi = new FxPath();
        private final float[] kuse = new float[8];
        private float muki, mukiO, hayasa = 34, omosa = 1, omosaO = 1, gyaku, gyakuO;

        Ban(JutsuZone z) {
            super(z);
            g = FxGround.around(c.level, z.position(), HAN + 1);
            LivingEntity who = z.owner() instanceof LivingEntity l ? l : null;
            muki = mukiO = who == null ? 0 : -who.getYRot() + 120;
            for (int i = 0; i < kuse.length; i++) kuse[i] = c.rand(-1, 1);
            LoopSound.follow(z, "saton.jikai.unari", 1.4F, () -> !z.ending()).fade(8, 14).pitch(() -> 0.85F + 0.035F * omosa).swell(() -> 0.55F + 0.04F * omosa);
            FxScreen.shake(0.3F, 8, z.position(), 18);
            c.emit("sand_grain").ramp(SUNA).matte().heat(1.4F).at(z.position()).ring(BANKEI, 0.2F).upward(40).speed(0.10F, 0.28F).gravity(0.026F).life(12, 26).size(0.03F, 0.10F).pickFrame().after(3).burst(70);
            c.emit("smoke_sand").ramp(SUNA).matte().at(z.position().add(0, 0.2, 0)).ring(BANKEI, 0.3F).upward(80).speed(0.04F, 0.10F).drag(0.88F).life(16, 30).size(0.6F, 1.3F).alpha(0.55F, Curve.HOLD_FADE).after(3).burst(9);
        }

        @Override
        protected void update() {
            boolean rev = e.fxParam() >= 50;
            omosaO = omosa;
            omosa = Mth.lerp(0.25F, omosa, e.fxParam() % 100);
            gyakuO = gyaku;
            gyaku = Mth.lerp(0.3F, gyaku, rev ? 1 : 0);
            // 針: 北を探すばね。止まらずに、いつも小さく震える
            mukiO = muki;
            float to = rev ? 180 : 0, d = Mth.wrapDegrees(to - muki);
            hayasa = hayasa * 0.88F + d * 0.055F + c.rand(-1, 1) * (1.6F + 0.18F * omosa);
            muki += hayasa;
            LivingEntity who = e.owner() instanceof LivingEntity l ? l : null;
            if (who == null || e.ending()) return;
            // 筋の端から、砂鉄が立ち上がって塊へ
            Vec3 k = katamari(who, 1);
            if (age > 6 && age % 2 == 0) {
                float a = c.rand(0, 6.28F), r = c.rand(3.5F, HAN);
                Vec3 p = e.position().add(Mth.cos(a) * r, 0, Mth.sin(a) * r);
                p = new Vec3(p.x, g.height(p.x, p.z) + 0.1, p.z);
                Vec3 v = rev ? p.subtract(e.position()).normalize() : k.subtract(p).normalize();
                c.emit("sand_grain").ramp(KURO).matte().heat(1.2F).at(p).sphere(0.3F).dir(v, 12).speed(0.25F, 0.55F).drag(1.02F).life(9, 16).size(0.03F, 0.07F).streak(1.6F).pickFrame().burst(4);
            }
        }

        @Override
        public void render(FxDraw d, float partial) {
            float t = Math.max(0, age - 1 + partial), fade = e.fade(partial), ha = Mth.rotLerp(partial, mukiO, muki), gy = Mth.lerp(partial, gyakuO, gyaku), om = Mth.lerp(partial, omosaO, omosa);
            Vec3 at = e.at(partial);
            // 盤: 土の下から、少し傾いてせり上がり、水平に据わる
            float up = CoreCurve.back(t / 7F), er = CoreCurve.smooth(fade * 1.25F - 0.1F), sink = 0.6F * CoreCurve.in(fade), katamuki = 9 * (1 - CoreCurve.smooth(t / 9F)), hiraku = CoreCurve.out(t / 6F);
            float y = 0.16F - 0.9F * (1 - up) - sink;
            // 文字は術者のほうを頭にして、北が -z（世界の北）を指す
            d.at(at.x, at.y + y, at.z).rotX(katamuki).scale(0.35F + 0.65F * hiraku);
            waku.draw(d, 1, wakuS.erode(er));
            d.push().move(0, 0.035, 0).rotX(-90).quad(men.erode(er).heat(1), BANKEI * 0.94F, BANKEI * 0.94F).pop();
            // 針
            float haY = 0.42F + 0.03F * Mth.sin(t * 0.7F);
            d.at(at.x, at.y + y + haY, at.z).rotY(180 - ha).rotZ(1.6F * Mth.sin(t * 1.7F)).scale(CoreCurve.back((t - 4) / 6F));
            if (t > 4) hari.draw(d, 1, hariS.erode(er));
            // 力の筋: 両極を結ぶ弧。針と一緒に、遅れて回る
            float tatsu = CoreCurve.out((t - 6) / 12F);
            if (tatsu > 0.02F) {
                for (int s = -1; s <= 1; s += 2) for (int i = 0; i < 7; i++) {
                    int si = s, n = i;
                    float len = 2.6F + 1.35F * i + 0.10F * i * i, okure = ha + (hayasa * -0.5F) * (0.4F + 0.12F * i) + 1.1F * kuse[i] * Mth.sin(t * 0.13F + i);
                    float haba = 0.15F + 0.045F * i, chi = CoreCurve.smooth(tatsu * 1.5F - 0.07F * i);
                    if (chi < 0.02F) continue;
                    float sa = Mth.sin(okure * Mth.DEG_TO_RAD), co = Mth.cos(okure * Mth.DEG_TO_RAD);
                    d.at(at).cloth(suji.uvA(1, len * 1.5F).scrollA(0, (gy > 0.5F ? 0.022F : -0.022F)), 3, 40, (u, v, o) -> {
                        // 双極子の力線 r = L sin²θ
                        float th = Mth.lerp(v, 0.26F, Mth.PI - 0.26F), st = Mth.sin(th), r = len * st * st * (0.96F + 0.06F * Mth.sin(t * 0.5F + n + v * 9));
                        float dr = 2 * len * st * Mth.cos(th), tx = dr * st + r * Mth.cos(th), tz = dr * Mth.cos(th) - r * st, tl = (float) Math.sqrt(tx * tx + tz * tz) + 1e-4F, w = (u - 0.5F) * 2 * haba * (0.45F + 0.75F * st);
                        float lx = si * (r * st - tz / tl * w), lz = -(r * Mth.cos(th) + tx / tl * w), px = lx * co - lz * sa, pz = lx * sa + lz * co, rr = Mth.sqrt(px * px + pz * pz);
                        // 筋は畝になって立つ。撥ねる時は逆立つ
                        float hh = (1 - Math.abs(u - 0.5F) * 2) * (0.10F + 0.02F * n) * (1 + 1.6F * gy * (0.6F + 0.4F * Mth.sin(t * 1.9F + v * 22)));
                        float yy = rr < BANKEI ? y + 0.06F : (float) (g.height(at.x + px, at.z + pz) - at.y) + 0.025F;
                        o.set(px, yy + hh, pz);
                        o.heat = 0.62F + 0.45F * (1 - Math.abs(u - 0.5F) * 2) + 0.12F * Mth.sin(v * 30 - t * 0.6F);
                        o.erode = Mth.clamp(1 - chi + er + 0.55F * CoreCurve.smooth((0.10F - Math.min(v, 1 - v)) / 0.10F), 0, 1);
                    });
                }
            }
            if (!(e.owner() instanceof LivingEntity who)) return;
            // 塊と、そこへ立ちのぼる砂鉄の筋
            Vec3 k = katamari(who, partial);
            float born = CoreCurve.back((t - 8) / 7F), r = (0.24F + 0.052F * om) * Math.max(0, born), kie = e.ending() ? 1 : 0;
            if (r > 0.02F && kie == 0) {
                togedama(d, tama, k, r, 0.55F + 0.35F * gy, t, 0);
                for (int i = 0; i < 5; i++) {
                    michi.clear();
                    float a0 = i * 1.257F + t * 0.035F + kuse[i], rr = 5.2F + 1.8F * kuse[(i + 3) % 8];
                    for (int j = 0; j <= 14; j++) {
                        float q = j / 14F, a = a0 + 1.5F * q, hh = rr * (1 - CoreCurve.smooth(q));
                        Vec3 b = at.add(Mth.cos(a) * hh, 0, Mth.sin(a) * hh);
                        double yy = Mth.lerp(CoreCurve.in(q), g.height(b.x, b.z) + 0.05, k.y);
                        Vec3 p = new Vec3(Mth.lerp(q * q, b.x, k.x), yy + 0.5 * Mth.sin(q * Mth.PI), Mth.lerp(q * q, b.z, k.z));
                        michi.add(p.x, p.y, p.z, (0.05F + 0.13F * q) * (1 - 0.6F * gy), (0.15F + 0.85F * q) * (1 - 0.7F * gy) * Math.min(1, born));
                    }
                    d.ribbon(nagare.uvA(4, 1).scrollA(-0.09F, 0), michi);
                }
            }
        }
    }

    // ------------------------------------------------------------ 撥ねる・まとわりつく

    /** 針がひっくり返り、砂鉄の輪が逆立って外へ走る */
    private static void gyaku(FxContext c) {
        FxGround g = FxGround.around(c.level, c.pos, HAN + 1);
        FxStyle s = FxStyle.tile("satetsu").uvA(26, 1).ramp(KURO).heat(1.1F).glow(0).bloom(0).lit(0.9F).soft(0);
        for (int j = 0; j < 2; j++) {
            float okure = j * 2.5F;
            c.draw(Math.round(okure), 13, (d, t, age) -> {
                float r = 1.2F + (HAN - 1.5F) * CoreCurve.out((age + 0.5F) / 12F), h = (0.95F - 0.35F * t) * (1 - 0.5F * CoreCurve.in(t));
                d.at(c.pos).cloth(s, 72, 4, (u, v, o) -> {
                    float a = u * Mth.TWO_PI, tg = 0.6F + 0.4F * Math.abs(Mth.sin(a * 36)), rr = r + 0.75F * v * h;
                    double px = Mth.cos(a) * rr, pz = Mth.sin(a) * rr;
                    o.set((float) px, (float) (g.height(c.pos.x + px, c.pos.z + pz) - c.pos.y + 0.03 + h * v * tg), (float) pz);
                    o.heat = 0.55F + 0.7F * v;
                    o.erode = Mth.clamp(CoreCurve.smooth((age - 5) / 8F) + 0.35F * v, 0, 1);
                });
            });
        }
        c.emit("sand_grain").ramp(KURO).matte().heat(1.2F).at(c.pos.add(0, 0.2, 0)).ring(1.6F, 0.5F).outward().speed(0.35F, 0.85F).drag(0.93F).life(10, 20).size(0.03F, 0.08F).streak(2F).pickFrame().burst(70);
        FxScreen.shake(0.25F, 6, c.pos, 14);
    }

    /** 砂鉄が体にまとわりつき、塊へ向けて棘を立てる */
    private static void tsuku(FxContext c) {
        boolean rev = c.param(0, 0) > 0.5F;
        Vec3 to = c.target.subtract(c.pos).normalize().scale(rev ? -1 : 1);
        c.emit("sand_grain").ramp(KURO).matte().heat(1.1F).at(c.pos).box(0.35F, 0.7F, 0.35F).dir(to, 24).speed(0.12F, 0.42F).life(8, 16).size(0.03F, 0.08F).streak(1.6F).pickFrame().burst(c.param(1, 0) > 0.5F ? 26 : 14);
    }

    private static void kuttsuku(FxContext c) {
        c.emit("sand_grain").ramp(TETSU).glow(0.35F).heat(1.5F).at(c.pos).sphere(0.4F).outward().speed(0.08F, 0.26F).gravity(0.012F).life(6, 12).size(0.02F, 0.06F).streak(1.4F).pickFrame().burst(14);
    }

    // ------------------------------------------------------------ 撃ち出す

    /** 塊が縮んでから、輪を押し広げて飛び出す */
    private static void hanatsu(FxContext c) {
        if (!(c.entity() instanceof LivingEntity who)) return;
        float k = c.param(0, 0.5F), r = 0.29F + 0.57F * k;
        FxStyle s = tama();
        c.draw(HANATSU, (d, t, age) -> {
            float q = 1 - 0.38F * Mth.sin(Math.min(1, age / 4F) * Mth.PI * 0.62F);
            Vec3 f = Vec3.directionFromRotation(0, who.getYRot());
            togedama(d, s, katamari(who, age - (int) age).subtract(f.scale(0.9 * CoreCurve.smooth(age / 4F))), r * q, 0.9F, age * 3, 0);
        });
        c.after(HANATSU, () -> {
            Vec3 at = katamari(who, 1), f = who.getLookAngle();
            FxScreen.shake(0.4F, 7, at, 16);
            FxStyle wa = FxStyle.tile("satetsu").uvA(18, 1).ramp(KURO).heat(1.1F).glow(0).bloom(0).lit(0.9F).soft(0);
            c.draw(9, (d, t, age) -> d.at(at.add(f.scale(0.4 + 0.12 * age))).standOn(f).ring(wa.erode(0.1F + 0.9F * t), (0.3F + 1.5F * CoreCurve.out(t)) * (0.5F + 0.6F * k), (0.7F + 2.0F * CoreCurve.out(t)) * (0.5F + 0.6F * k)));
            c.emit("sand_grain").ramp(KURO).matte().heat(1.2F).at(at).sphere(0.4F).dir(f, 34).speed(0.4F, 1.1F).drag(0.92F).life(8, 18).size(0.03F, 0.08F).streak(2.2F).pickFrame().burst(44);
        });
    }

    private static final class Tama extends BodyFx<JutsuProjectile> {
        private final FxStyle s = tama(), o = FxStyle.tile("satetsu_u").uvA(3, 1).scrollA(0.12F, 0).ramp(KURO).glow(0).bloom(0).lit(0.9F).soft(0);
        private final FxPath path = new FxPath();
        private final java.util.ArrayDeque<Vec3> ato = new java.util.ArrayDeque<>();

        Tama(JutsuProjectile p) {
            super(p);
        }

        @Override
        protected void update() {
            ato.addFirst(e.position());
            if (ato.size() > 9) ato.pollLast();
            c.emit("sand_grain").ramp(KURO).matte().heat(1.1F).at(e.position()).sphere(0.4F).dir(e.getDeltaMovement().normalize().scale(-1), 30).speed(0.02F, 0.12F).gravity(0.012F).life(10, 22).size(0.03F, 0.09F).pickFrame().burst(7);
        }

        @Override
        public void render(FxDraw d, float partial) {
            float r = 0.29F + 0.57F * e.fxScale(), t = age - 1 + partial;
            Vec3 at = e.at(partial), v = e.getDeltaMovement().normalize(), side = new Vec3(-v.z, 0, v.x).normalize();
            togedama(d, s, at, r, 0.85F, t * 3, 0);
            for (int j = 0; j < 4; j++) {
                float a = j * Mth.HALF_PI + t * 0.5F;
                path.clear();
                path.add(at, 0.02F);
                int i = 0;
                for (Vec3 p : ato) {
                    float q = i++ / 9F;
                    Vec3 w = p.add(side.scale(Mth.cos(a - i * 0.55F) * r * 0.6)).add(0, Mth.sin(a - i * 0.55F) * r * 0.6, 0);
                    path.add(w.x, w.y, w.z, r * 0.30F * (1 - q), 1 - q);
                }
                if (ato.size() > 2) d.ribbon(o, path);
            }
        }
    }

    // ------------------------------------------------------------ 鉄の菊

    /** 当たった所から棘が放射に突き出して菊に咲き、冷えて砂鉄に崩れる */
    private static void kiku(FxContext c) {
        float k = c.scale, R = 1.5F + 2.6F * k;
        Vec3 at = c.pos;
        FxGround g = FxGround.around(c.level, at, R + 2);
        double yuka = g.height(at.x, at.z);
        boolean chi = at.y - yuka < 1.6;
        Vec3 m = chi ? new Vec3(at.x, yuka + 0.05, at.z) : at;
        FxStyle s = FxStyle.tile("noise").uvA(2, 3).calm(0.8F).ramp(TETSU).glow(0).bloom(0).lit(0.95F).soft(0).solid(true);
        FxScreen.shake(0.4F + 0.5F * k, 12, at, 30);
        // 三重の花びら: 外は低く長く、内は高く短い
        c.draw(36, (d, t, age) -> {
            float kuzu = CoreCurve.smooth((age - 14) / 20F);
            for (int w = 0; w < 3; w++) {
                int n = 16 - 4 * w;
                float okure = w * 0.7F, deru = CoreCurve.back((age + 1.2F - okure) / 3.2F), hh = 14 + 26 * w, len = R * (1 - 0.20F * w) * deru;
                if (deru <= 0) continue;
                for (int i = 0; i < n; i++) {
                    float a = (i + 0.5F * w) * 360F / n + 7 * w, l = len * (0.82F + 0.18F * Mth.sin(i * 12.9F + w * 4)), wd = (0.105F + 0.11F * k) * (1 - 0.12F * w);
                    float ka = hh + 5 * Mth.sin(i * 7.7F);
                    d.at(m).rotY(a).rotX(90 - ka).lathe(s.erode(Mth.clamp(kuzu * 1.2F - 0.02F * (i % 5), 0, 1)), 5, 6, (u, v, o) -> o.set(wd * (1 - v) * (0.75F + 0.9F * v * (1 - v) * 2) + 0.004F, l * v, 1, 0.24F + 0.18F * Mth.sin(u * Mth.TWO_PI + 0.9F) + 0.70F * v * v));
                }
            }
        });
        c.decal(FxStyle.sprite("rock_crack_1").ramp(KURO).matte().heat(0.4F).alpha(0.9F), m, R * 0.75F, c.rand(0, 360), 90);
        c.emit("sand_grain").ramp(KURO).matte().heat(1.2F).at(m.add(0, 0.3, 0)).sphere(0.5F).upward(75).speed(0.18F, 0.70F * (0.6F + k)).gravity(0.026F).life(14, 32).size(0.03F, 0.11F).streak(1.4F).pickFrame().burst(Math.round(60 + 90 * k));
        c.emit("smoke_soft").ramp(KURO).matte().at(m.add(0, 0.3, 0)).sphere(0.6F).upward(80).speed(0.05F, 0.16F).drag(0.87F).life(18, 34).size(0.7F, 1.6F * (0.6F + 0.5F * k)).alpha(0.40F, Curve.HOLD_FADE).burst(6);
        // 崩れる砂鉄
        c.every(32, t -> {
            if (t < 14 || t % 2 != 0) return;
            float a = c.rand(0, 6.28F), r = R * c.rand(0.2F, 0.9F);
            c.emit("sand_grain").ramp(KURO).matte().heat(1.1F).at(m.add(Mth.cos(a) * r, 0.25 + 0.5 * (1 - r / R), Mth.sin(a) * r)).sphere(0.35F).upward(180).speed(0, 0.03F).gravity(0.022F).life(8, 18).size(0.03F, 0.08F).pickFrame().burst(16);
        });
    }
}
