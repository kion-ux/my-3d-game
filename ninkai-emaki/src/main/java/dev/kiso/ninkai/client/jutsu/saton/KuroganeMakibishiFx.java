package dev.kiso.ninkai.client.jutsu.saton;

import static dev.kiso.ninkai.jutsu.pack.saton.KuroganeMakibishi.*;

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
import dev.kiso.ninkai.combat.entity.JutsuZone;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** 砂遁・黒鉄の撒菱雨の見た目 */
final class KuroganeMakibishiFx {
    private static final FxRamp KURO = KuroganeFx.SATETSU, TETSU = KuroganeFx.TETSU, AKA = KuroganeFx.AKA;
    private static final float OOKISA = 1.25F;

    private KuroganeMakibishiFx() {}

    static void register() {
        FxRegistry.register("saton/kurogane_makibishi/iru", KuroganeMakibishiFx::iru);
        FxRegistry.registerEntity("saton/kurogane_makibishi/umi", (JutsuZone z) -> new Umi(z));
        FxRegistry.register("saton/kurogane_makibishi/fumu", KuroganeMakibishiFx::fumu);
    }

    // ------------------------------------------------------------ 渦・鋳上がり・落下

    private static void iru(FxContext c) {
        Vec3 at = c.pos;
        float ue = c.param(0, (float) TAKASA);
        FxGround g = FxGround.around(c.level, at, 7);
        FxStyle uzu = FxStyle.tile("satetsu_u").uvA(5, 2).scrollA(-0.06F, 0.01F).ramp(KURO).glow(0).bloom(0).lit(0.9F).soft(0), uzu2 = FxStyle.tile("flow", "satetsu_u").uvA(3, 1).scrollA(-0.045F, 0).uvB(6, 2).scrollB(-0.09F, 0).ramp(KURO).heat(0.8F).glow(0).bloom(0).lit(0.85F).soft(0), nobori = FxStyle.tile("satetsu_u").uvA(3, 1).scrollA(-0.10F, 0).ramp(KURO).glow(0).bloom(0).lit(0.9F).soft(0);
        // 落ちる所の影。地面に四つの棘の形で濃くなる
        FxStyle kage = FxStyle.disc().ramp(KURO).heat(0.05F).glow(0).bloom(0).lit(0);
        c.draw(SASARU, (d, t, age) -> {
            float k = CoreCurve.smooth(age / SASARU);
            d.groundRing(kage.alpha(0.18F + 0.42F * k), at, 0, 1.6F + 1.3F * (1 - k), 0.03F, g);
        });
        // 渦。上は広く、芯へすぼむ。芯が抜けると、ほどけて下へ引きずられる
        c.draw(HANARERU + 9, (d, t, age) -> {
            float hiraku = CoreCurve.out((age + 1) / 8F), chi = CoreCurve.smooth((age - HANARERU + 1) / 9F), y = ue + 0.6F - 1.6F * chi;
            for (int j = 0; j < 2; j++) {
                float s = j == 0 ? 1 : 0.72F, w = age * (j == 0 ? 0.30F : -0.38F), tall = j == 0 ? 2.6F : 3.6F;
                d.at(at.x, at.y + y, at.z).lathe((j == 0 ? uzu : uzu2), 36, 9, (u, v, o) -> {
                    float a = u * Mth.TWO_PI, r = (3.5F - 2.35F * (float) Math.pow(v, 0.7)) * s * hiraku * (1 - 0.35F * CoreCurve.smooth((age - IRU) / 10F) * v) * (1 + 0.09F * Mth.sin(a * 3 + w * 2 + v * 5));
                    o.set(r, 1.0F * (1 - v) - tall * v * v * hiraku + 0.22F * Mth.sin(a * 2 + w), 1, 0.75F + 0.35F * Mth.sin(a * 3 + w * 2 + v * 6));
                    o.erode = Mth.clamp(1 - hiraku + chi + 0.55F * CoreCurve.smooth((0.22F - v) / 0.22F) + 0.35F * CoreCurve.smooth((v - 0.8F) / 0.2F), 0, 1);
                });
            }
        });
        // 地から昇る砂鉄の筋
        FxPath p = new FxPath();
        float a0 = c.rand(0, 6.28F);
        c.draw(HANARERU + 2, (d, t, age) -> {
            for (int i = 0; i < 6; i++) {
                float at0 = a0 + i * 1.047F, head = CoreCurve.out((age - 0.5F * i + 1) / 10F), tail = CoreCurve.smooth((age - 7 - 0.4F * i) / 11F);
                if (head <= tail) continue;
                p.clear();
                for (int j = 0; j <= 14; j++) {
                    float q = Mth.lerp(j / 14F, tail, head), a = at0 + 2.6F * q + age * 0.05F, r = Mth.lerp(CoreCurve.smooth(q), 5.4F, 1.9F);
                    double x = at.x + Mth.cos(a) * r, z = at.z + Mth.sin(a) * r;
                    p.add(x, Mth.lerp(q * q * (1.6F - 0.6F * q), g.height(x, z), at.y + ue), z, 0.22F * Mth.sin((j + 0.6F) / 15.2F * Mth.PI) + 0.02F, 1);
                }
                d.ribbon(nobori, p);
            }
        });
        // 大撒菱
        FxModel m = new FxModel("jutsu/oomakibishi");
        FxStyle hada = m.plain().lit(1).glow(0).bloom(0), netsu = m.skin(AKA).glow(0.9F).bloom(0.7F).lit(0).edge(0.6F, 0.4F);
        c.draw(SASARU, (d, t, age) -> {
            if (age < IRU) return;
            float born = CoreCurve.smooth((age - IRU) / 9F), hie = CoreCurve.smooth((age - IRU - 8) / (SASARU - IRU - 7F));
            place(d, at, age, ue);
            d.light(at.add(0, 0.5 + ue * ochiru(age), 0), 9, 0xFF8A3A, 1.4F * born * (1 - 0.7F * hie));
            m.draw(d, OOKISA * (0.55F + 0.45F * born), hada.erode(1 - born), netsu.erode(Mth.clamp(1 - born * 1.4F + 0.80F * hie, 0, 1)).heat(1.25F - 0.5F * hie));
        });
        c.every(SASARU, t -> {
            Vec3 k = at.add(0, ue * ochiru(t) + 0.8 * ochiru(t), 0);
            if (t < HANARERU) {
                float a = c.rand(0, 6.28F), r = c.rand(2.2F, 3.8F);
                c.emit("sand_grain").ramp(KURO).matte().heat(1.2F).at(at.add(Mth.cos(a) * r, ue + 0.4, Mth.sin(a) * r)).sphere(0.4F).dir(new Vec3(-Mth.sin(a), 0.1, Mth.cos(a)), 14).speed(0.25F, 0.5F).drag(0.93F).life(8, 16).size(0.03F, 0.08F).streak(1.6F).pickFrame().burst(6);
                if (t >= IRU) c.emit("sand_grain").ramp(AKA).glow(1).heat(1.3F).at(k).sphere(0.9F).outward().speed(0.05F, 0.20F).gravity(0.012F).life(8, 18).size(0.02F, 0.06F).pickFrame().burst(5);
            } else {
                c.emit("sand_grain").ramp(AKA).glow(0.9F).heat(1.2F).at(k).sphere(1.0F).upward(30).speed(0.02F, 0.10F).gravity(-0.002F).life(8, 18).size(0.02F, 0.05F).pickFrame().burst(4);
                c.emit("sand_grain").ramp(KURO).matte().at(k).sphere(1.0F).upward(40).speed(0, 0.06F).life(10, 20).size(0.03F, 0.08F).pickFrame().burst(5);
            }
        });
    }

    /** 落ちる撒菱の姿勢。ゆっくり回りながら、最後は一本の棘が真下を向く */
    private static void place(FxDraw d, Vec3 at, float age, float ue) {
        double q = ochiru(age);
        float mawaru = (float) q;
        d.at(at.x, at.y + 0.55 + (ue + 0.3) * q, at.z).rotY(age * 5.5F).rotX(180 + 150 * mawaru).rotZ(64 * mawaru);
    }

    // ------------------------------------------------------------ 割れて、撒菱の海

    private static final class Umi extends BodyFx<JutsuZone> {
        private static final int KAZU = 150;
        private final FxModel ko = new FxModel("jutsu/komakibishi"), oo = new FxModel("jutsu/oomakibishi");
        private final FxStyle hada = ko.plain().lit(1).glow(0).bloom(0), ooS = oo.plain().lit(1).glow(0).bloom(0), aka = oo.skin(AKA).glow(0.9F).bloom(0.8F).lit(0);
        private final float[] x = new float[KAZU], z = new float[KAZU], yaw = new float[KAZU], size = new float[KAZU], toki = new float[KAZU], mawaru = new float[KAZU], y = new float[KAZU];
        private final boolean night;

        Umi(JutsuZone e) {
            super(e);
            FxGround g = FxGround.around(c.level, e.position(), HAN + 1.5F);
            RandomSource r = RandomSource.create(e.getId() * 7919L);
            for (int i = 0; i < KAZU; i++) {
                float a = i * 2.39996F + r.nextFloat() * 0.5F, q = Mth.sqrt((i + 0.6F) / KAZU) * HAN * (0.94F + 0.1F * r.nextFloat());
                x[i] = Mth.cos(a) * q;
                z[i] = Mth.sin(a) * q;
                yaw[i] = r.nextFloat() * 360;
                size[i] = 1.02F + 0.75F * r.nextFloat() * r.nextFloat() + (i % 13 == 0 ? 0.6F : 0);
                toki[i] = 2.5F + 7.5F * q / HAN * (0.8F + 0.3F * r.nextFloat());
                mawaru[i] = 200 + 500 * r.nextFloat();
                y[i] = (float) (g.height(e.getX() + x[i], e.getZ() + z[i]) - e.getY());
            }
            night = !c.level.isDay();
            Vec3 at = e.position();
            FxScreen.shake(0.8F, 14, at, 34);
            c.decal(FxStyle.sprite("rock_crack_2").ramp(KURO).matte().heat(0.35F).alpha(0.95F), at, 2.6F, c.rand(0, 360), NOKORU);
            FxStyle wa = FxStyle.tile("satetsu").uvA(30, 1).ramp(KURO).heat(1.1F).glow(0).bloom(0).lit(0.9F).soft(0);
            c.draw(11, (d, t, age) -> d.groundRing(wa.erode(0.05F + 0.95F * t), at, 0.6F + 5.0F * CoreCurve.out(t), 1.6F + 5.6F * CoreCurve.out(t), 0.35F * (1 - t), g));
            // 叩きつけられた砂鉄が、ぎざぎざの冠になって立ち、外へ倒れる
            FxStyle kan = FxStyle.tile("satetsu", "satetsu_u").uvA(9, 2).ramp(KURO).glow(0).bloom(0).lit(0.9F).soft(0).solid(true);
            c.draw(13, (d, t, age) -> {
                float run = CoreCurve.out((age + 1) / 7F), oti = CoreCurve.smooth((age - 3) / 9F);
                d.at(at).lathe(kan, 48, 7, (u, v, o) -> {
                    float a = u * Mth.TWO_PI, hz = 0.62F + 0.38F * Math.abs(Mth.sin(a * 6.5F)) * (0.6F + 0.4F * Mth.sin(a * 3 + 1));
                    o.set(0.7F + 2.1F * run + (0.5F + 1.7F * run) * v * v * (1 + 0.5F * oti), (0.25F + 2.7F * run * hz * v) * (1 - oti), 1, 0.55F + 0.75F * v);
                    o.erode = Mth.clamp(0.95F * oti + 0.5F * CoreCurve.smooth((v - 0.7F) / 0.3F), 0, 1);
                });
            });
            FxStyle hi = FxStyle.glow().ramp(AKA).heat(1.3F);
            c.draw(4, (d, t, age) -> d.at(at.add(0, 0.8, 0)).billboard(hi.alpha(1 - t), 3.4F + 1.2F * t, 0));
            c.emit("sand_grain").ramp(AKA).glow(1).heat(1.4F).at(at.add(0, 0.5, 0)).sphere(0.6F).upward(70).speed(0.2F, 0.75F).gravity(0.03F).life(10, 26).size(0.02F, 0.07F).streak(1.8F).pickFrame().burst(70);
            c.emit("sand_grain").ramp(KURO).matte().heat(1.2F).at(at.add(0, 0.4, 0)).sphere(0.6F).upward(80).speed(0.2F, 0.80F).gravity(0.03F).life(12, 28).size(0.04F, 0.12F).streak(1.3F).pickFrame().burst(80);
            c.emit("smoke_soft").ramp(KURO).matte().at(at.add(0, 0.4, 0)).sphere(0.8F).outward().speed(0.10F, 0.26F).drag(0.86F).life(16, 30).size(1.0F, 2.2F).alpha(0.38F, Curve.HOLD_FADE).burst(8);
        }

        @Override
        protected void update() {
            // 棘の先だけが、月（昼は日）を受けて光る
            if (age > 12 && !e.ending() && age % (night ? 2 : 4) == 0) {
                int i = c.random.nextInt(KAZU);
                c.emit("sand_grain").ramp(TETSU).glow(1).heat(2).at(e.position().add(x[i], y[i] + 0.36 * size[i], z[i])).speed(0, 0).life(4, 7).size(0.05F, 0.10F).alpha(Curve.BELL).burst(1);
            }
        }

        @Override
        public void render(FxDraw d, float partial) {
            float t = age - 1 + partial, fade = e.fade(partial);
            Vec3 at = e.position();
            // 割れる大撒菱: 四つの棘が、それぞれ開いて倒れ、崩れる
            if (t < 7) {
                float q = CoreCurve.out(t / 6F);
                for (int i = 0; i < 4; i++) {
                    float a = i * 90 + 30;
                    d.at(at).rotY(a).move(0, 0.5F + 0.9F * q - 1.0F * q * q, 1.3F * q).rotX(180 + 55 * q);
                    oo.draw(d, OOKISA * (1 - 0.55F * q), ooS.erode(0.12F + 0.85F * q), aka.erode(0.45F + 0.55F * q));
                }
            }
            for (int i = 0; i < KAZU; i++) {
                float q = Mth.clamp(t / toki[i], 0, 1), b = Mth.clamp((t - toki[i]) / 3.5F, 0, 1), hop = 0.30F * size[i] * Mth.sin(b * Mth.PI), sink = CoreCurve.in(Mth.clamp(fade * 1.6F - 0.6F * (i % 7) / 7F, 0, 1));
                if (sink >= 1) continue;
                double px = at.x + x[i] * (0.90F * q + 0.10F * CoreCurve.out(b)), pz = at.z + z[i] * (0.90F * q + 0.10F * CoreCurve.out(b));
                float hy = (1 - q) * 0.6F + y[i] * q + (0.8F + 0.30F * toki[i]) * 4 * q * (1 - q) + hop + 0.095F * size[i] - 0.36F * sink * size[i], spin = (1 - q) * mawaru[i] * 2 + (1 - b) * 60 * (q < 1 ? 1 : 1 - b);
                d.at(px, at.y + hy, pz).rotY(yaw[i]).rotX(spin).scale(size[i]);
                ko.draw(d, 1, hada);
            }
        }
    }

    private static void fumu(FxContext c) {
        c.emit("sand_grain").ramp(TETSU).glow(0.5F).heat(1.7F).at(c.pos.add(0, 0.1, 0)).ring(0.3F, 0.1F).upward(40).speed(0.10F, 0.28F).gravity(0.028F).life(7, 14).size(0.02F, 0.06F).streak(1.4F).pickFrame().burst(12);
    }
}
