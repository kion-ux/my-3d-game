package dev.kiso.ninkai.client.jutsu.futon;

import static dev.kiso.ninkai.jutsu.pack.futon.Kazamari.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxShared;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.gl.FxShader;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 風遁・風鞠の見た目。
 * 題: 蹴鞠。鹿革のかわりに風を巻き、白い綴じ糸だけで形を保つ鞠。
 * 流れ: 足の甲でふわり → 蹴る（一: 縦の払い、二: 水平の大輪、三: 頭上からの車輪）→ 敵で潰れて跳ね、弧を描いて戻る → 三度目は着弾で空気がへこみ、太い輪になって爆ぜ、革の花びらが降る
 * 見せ場: 当たるたびに平たく潰れて跳ね返る鞠と、最後の輪が草を円く薙ぐところ
 */
final class KazamariFx {
    private static final Map<Integer, Mari> IMA = new HashMap<>();
    /** 綴じ糸と革の色 */
    private static final FxRamp KAWA = FxRamp.stops(0F, 0x3A3024, 0.28F, 0x8C7A62, 0.55F, 0xD6C6AC, 0.80F, 0xF6EEDD, 1F, 0xFFFDF6);
    /** 蹴りの払い。背が墨、刃先が生成り */
    private static final FxRamp KERI = FxRamp.stops(0F, 0x24323C, 0.24F, 0x52707C, 0.48F, 0x9FBFC2, 0.74F, 0xEAF0E6, 1F, 0xFFFFFA);
    private static final FxRamp KAGE = FxRamp.stops(0F, 0x0E1418, 0.5F, 0x161E22, 0.8F, 0x1C262A, 1F, 0x222C30);
    private static final KazeGl.Mesh TAMA = new KazeGl.Mesh(false);

    private KazamariFx() {}

    static void register() {
        FxRegistry.register("futon/kazamari/noseru", KazamariFx::noseru);
        FxRegistry.registerEntity("futon/kazamari/mari", (JutsuProjectile e) -> new Mari(e));
        FxRegistry.register("futon/kazamari/kamae", KazamariFx::kamae);
        FxRegistry.register("futon/kazamari/keri", KazamariFx::keri);
        FxRegistry.register("futon/kazamari/hazumu", c -> {
            Mari m = c.entity() == null ? null : IMA.get(c.entity().getId());
            if (m != null) m.tsubureru(c.param(0, 0.5F));
        });
        FxRegistry.register("futon/kazamari/ate", KazamariFx::ate);
        FxRegistry.register("futon/kazamari/hajike", KazamariFx::hajike);
    }

    /** 足の甲へ、まわりの風が巻き取られて鞠になる */
    private static void noseru(FxContext c) {
        Vec3 foot = c.pos.add(c.dir.scale(0.75)).add(0, 0.35, 0);
        FxStyle s = Kaze.brush(KAWA, 1.1F, 1, -0.10F);
        c.draw(9, (d, t, age) -> {
            for (int i = 0; i < 3; i++) {
                FxPath p = new FxPath();
                for (int k = 0; k <= 14; k++) {
                    float u = k / 14F, r = 1.5F * (1 - CoreCurve.in(Math.min(1, t * 0.9F + u * 0.5F))), an = i * 2.09F + u * 2.2F + age * 0.25F;
                    p.add(foot.add(Mth.sin(an) * r, 0.25 * u - 0.25 + 0.25 * r, Mth.cos(an) * r), 0.09F * Mth.sin(Mth.PI * Math.min(1, u + 0.04F)));
                }
                d.ribbon(s.erode(0.2F + 0.8F * CoreCurve.smooth((t - 0.55F) / 0.45F)), p);
            }
        });
        c.emit("leaf_2").ramp(Kaze.leafy(c, c.pos)).matte().at(foot.subtract(0, 0.3, 0)).ring(0.9F, 0.4F).upward(40).speed(0.04F, 0.12F).drag(0.92F).life(14, 24).size(0.05F, 0.09F).tumble().randomStart().burst(6);
    }

    /** 軸足のひねり / 踏み切り */
    private static void kamae(FxContext c) {
        FxRamp dust = c.dustRamp(c.pos);
        if (c.param(0, 1) < 1.5F) {
            FxStyle s = Kaze.brush(dust, 1.4F, 1, 0.05F).matte();
            c.draw(12, (d, t, age) -> Kaze.crescent(d.at(c.pos.add(0, 0.07, 0)).face(c.dir), s.erode(0.25F + 0.75F * CoreCurve.smooth((t - 0.3F) / 0.7F)), 0.9F + 0.3F * t, 0.45F, -200, -200 + 260 * CoreCurve.out(age / 5F)));
            Kaze.dust(c, dust, 0.5F).at(c.pos.add(0, 0.12, 0)).ring(0.5F, 0.2F).outward().speed(0.08F, 0.16F).burst(5);
        } else {
            Kaze.parted(c, c.pos, 1.3F, 34);
            Kaze.dust(c, dust, 0.7F).at(c.pos.add(0, 0.15, 0)).ring(0.4F, 0.3F).outward().speed(0.12F, 0.24F).lift(0.02F).burst(8);
        }
    }

    private static void keri(FxContext c) {
        int dan = Math.round(c.param(0, 0));
        Vec3 f = c.dir, flat = new Vec3(f.x, 0, f.z).normalize();
        FxStyle s = Kaze.brush(KERI, 2.2F, 1, 0.04F).edge(0.02F, 0.14F).heat(1.15F);
        c.draw(dan == 1 ? 12 : 10, (d, t, age) -> {
            float go = CoreCurve.out((age + 0.9F) / 3F), er = 0.06F + 0.94F * CoreCurve.smooth((t - 0.30F) / 0.70F);
            s.erode(er);
            if (dan == 0) Kaze.crescent(d.at(c.pos.subtract(flat.scale(0.85)).add(0, 0.55, 0)).face(flat).rotZ(90), s, 1.25F + 0.15F * t, 0.52F, -95, -95 + 150 * go);
            else if (dan == 1) {
                Kaze.crescent(d.at(c.pos.subtract(flat.scale(1.25))).face(flat).rotZ(-10), s, 1.85F + 0.35F * t, 0.42F, -250, -250 + 305 * go);
                Kaze.crescent(d.at(c.pos.subtract(flat.scale(1.25)).add(0, 0.24, 0)).face(flat).rotZ(-14), s, 1.45F + 0.2F * t, 0.30F, -230, -230 + 260 * go);
            } else Kaze.crescent(d.at(c.pos.subtract(flat.scale(0.70)).add(0, -0.35, 0)).face(flat).rotZ(90), s, 1.75F + 0.3F * t, 0.50F, 235, 235 - 275 * go);
        });
        FxStyle ring = Kaze.ring(KAWA, 4, 0.14F);
        float k = 1 + 0.35F * dan;
        // 蹴り抜いた向きへ、空気の輪が二つ残る
        c.draw(9, (d, t, age) -> {
            float open = CoreCurve.out(t), er = 0.10F + 0.90F * CoreCurve.smooth((t - 0.2F) / 0.8F);
            for (int i = 0; i < 1 + Math.min(1, dan); i++) Kaze.torus(d.at(c.pos.add(f.scale(0.3 + i * 1.5 * open))).standOn(f), ring.erode(er), k * (0.30F + (0.62F - 0.20F * i) * open), k * 0.12F * (1 - 0.6F * t), 26, 0.22F, age + i * 4);
        });
        c.draw(7, (d, t, age) -> d.warpRing(c.pos, 2.6F * k, t, 0.3F, 0.7F * (1 - t)));
        c.emit("wind_streak").ramp(Kaze.AIR).glow(0.06F).at(c.pos).sphere(0.25F).dir(f, 16).speed(0.35F, 0.75F).drag(0.84F).life(6, 11).size(0.26F, 0.5F).alpha(0.9F, Curve.FADE).burst(5 + 3 * dan);
        FxScreen.shake(0.08F + 0.06F * dan, 4, c.pos, 7);
    }

    /** 敵や壁で跳ねる。墨の放射が短く開く */
    private static void ate(FxContext c) {
        int dan = Math.round(c.param(0, 0));
        float k = 1 + 0.3F * dan;
        Vec3 f = c.dir, x = f.cross(Math.abs(f.y) > 0.9 ? new Vec3(1, 0, 0) : Kaze.UP).normalize(), y = x.cross(f);
        FxStyle s = Kaze.brush(KERI, 0.9F, 1, 0).edge(0.05F, 0.2F).bias(0.4F);
        int n = 9;
        float[] an = new float[n], len = new float[n];
        for (int i = 0; i < n; i++) {
            an[i] = (i + c.rand(-0.3F, 0.3F)) / n * Mth.TWO_PI;
            len[i] = c.rand(0.75F, 1.4F) * k;
        }
        c.draw(9, (d, t, age) -> {
            float go = CoreCurve.out((age + 0.8F) / 3.5F);
            for (int i = 0; i < n; i++) {
                FxPath p = new FxPath();
                for (int j = 0; j <= 7; j++) {
                    float u = j / 7F, r = 0.30F * k + len[i] * go * (0.25F * t + u * (1 - 0.25F * t)), a = an[i] + 0.35F * u;
                    p.add(c.pos.add(x.scale(Mth.sin(a) * r)).add(y.scale(Mth.cos(a) * r)).subtract(f.scale(0.35 * u * go)), 0.16F * k * (float) Math.pow(1 - u, 0.8) * (0.4F + 0.6F * Math.min(1, u * 5)));
                }
                d.ribbon(s.erode(0.05F + 0.95F * CoreCurve.smooth((t - 0.35F) / 0.65F)), p);
            }
        });
        c.draw(7, (d, t, age) -> d.warpRing(c.pos, 3F * k, t, 0.28F, 0.9F * (1 - t)));
        Kaze.dust(c, c.dustRamp(c.pos), 0.4F * k).at(c.pos).sphere(0.3F).dir(f.scale(-1).add(0, 0.4, 0), 70).speed(0.08F, 0.2F).burst(4);
        FxScreen.shake(0.10F + 0.05F * dan, 5, c.pos, 9);
    }

    /** 三度目: へこみ → 静けさ → 輪 */
    private static void hajike(FxContext c) {
        Vec3 at = c.pos, g = c.target == null ? at : c.target;
        FxStyle hiku = Kaze.brush(Kaze.AIR, 1, 1, -0.2F);
        c.draw(HEKOMU + 1, (d, t, age) -> {
            for (int i = 0; i < 12; i++) {
                FxPath p = new FxPath();
                float a0 = i * 2.4F, up = Mth.sin(i * 1.7F) * 0.8F + 0.2F;
                for (int j = 0; j <= 10; j++) {
                    float u = j / 10F, r = 4.2F * (1 - 0.92F * CoreCurve.smooth(t * 0.75F + 0.45F * u)), a = a0 + u * 0.9F;
                    p.add(at.add(Mth.sin(a) * r, Math.max(g.y - at.y + 0.1, up * r * 0.5), Mth.cos(a) * r), 0.10F * Mth.sin(Mth.PI * (0.05F + 0.9F * u)));
                }
                d.ribbon(hiku.erode(0.25F), p);
            }
            d.warpLens(at, 5.2F * (1 - 0.55F * t), 1.1F * t);
        });
        c.after(HEKOMU, () -> {
            FxStyle wa = Kaze.ring(KERI, 9, 0.16F), suna = FxStyle.tile("smoke", "noise").uvA(12, 1).uvB(8, 1).scrollA(0.01F, 0.10F).ramp(c.dustRamp(g)).matte().edgeSoft(0.18F).soft(0.5F);
            // 太い輪が、内から外へ巻きながら地を走る
            c.draw(20, (d, t, age) -> {
                float open = CoreCurve.out(t), er = CoreCurve.smooth((t - 0.32F) / 0.68F);
                Kaze.torus(d.at(g.add(0, 0.55 + 0.5 * t, 0)), wa.erode(0.05F + 0.95F * er), 0.7F + 4.0F * open, 0.85F - 0.45F * open, 60, 0.12F, age);
                Kaze.torus(d.at(g.add(0, 0.30, 0)), suna.erode(0.22F + 0.78F * er), 0.4F + 4.3F * open, 0.62F - 0.15F * open, 48, 0.22F, age * 0.7F + 3);
            });
            c.draw(10, (d, t, age) -> d.warpRing(at, 9F, t, 0.22F, 1.3F * (1 - t)));
            // 真上へ抜ける細い輪がひとつ
            FxStyle hoso = Kaze.ring(KAWA, 5, 0.14F);
            c.draw(16, (d, t, age) -> Kaze.torus(d.at(g.add(0, 0.8 + 4.2 * CoreCurve.out(t), 0)), hoso.erode(0.10F + 0.90F * CoreCurve.smooth((t - 0.3F) / 0.7F)), 0.55F + 0.75F * t, 0.24F * (1 - 0.6F * t), 28, 0.18F, age));
            // 革の花びらと、ほどけた綴じ糸
            c.emit("petal_2").ramp(KAWA).lit(1).glow(0.02F).at(at).sphere(0.5F).upward(60).speed(0.20F, 0.55F).drag(0.92F).gravity(0.010F).turbulence(0.02F, 0.35F).life(34, 64).size(0.13F, 0.26F).tumble().randomStart().alpha(Curve.HOLD_FADE).burst(26);
            Kaze.parted(c, g, 4.3F, 70);
            Kaze.dust(c, c.dustRamp(g), 1.0F).at(g.add(0, 0.3, 0)).ring(1.2F, 0.6F).outward().speed(0.22F, 0.42F).lift(0.03F).burst(12);
            c.debris(g.add(0, 0.3, 0), Kaze.UP, 0.8F, 0.34F, 10, 0.16F);
            FxScreen.shake(0.34F, 9, at, 16);
        });
    }

    private static final class Mari extends BodyFx<JutsuProjectile> implements KazeGl.Scene {
        private final List<Vec3> ato = new ArrayList<>();
        private List<Vec3> mae = List.of();
        private Vec3 maeWay = Vec3.ZERO, maeAxis = Vec3.ZERO, go = Vec3.ZERO;
        private int kire = -100, made;
        private float machi;
        private final FxStyle o1 = Kaze.brush(KERI, 1.0F, 1, -0.10F), kage = FxStyle.disc().ramp(KAGE).matte().alpha(0.42F);
        private float size, was, turn, wasTurn, push;
        private int hit = -100;
        private Vec3 axis = new Vec3(1, 0, 0), way = new Vec3(0, 1, 0);

        Mari(JutsuProjectile e) {
            super(e);
            IMA.put(e.getId(), this);
            if (KazeGl.usable()) KazeGl.add(this);
        }

        void tsubureru(float power) {
            // 知らせは絵の鞠より1〜2tick早く着く。跳ね返るのを見てから潰す
            machi = Mth.clamp(power, 0.2F, 1);
            made = age + 3;
        }

        /** 向きが急に変わった。そこまでの撚りを置いていく */
        private void kiru() {
            mae = new ArrayList<>(ato);
            maeWay = way;
            maeAxis = axis;
            kire = age;
            Vec3 last = ato.get(ato.size() - 1);
            ato.clear();
            ato.add(last);
        }

        @Override
        protected void update() {
            was = size;
            size += (e.fxScale() - size) * 0.45F;
            Vec3 v = e.velocity(), step = ato.isEmpty() ? Vec3.ZERO : e.position().subtract(ato.get(ato.size() - 1));
            boolean kaesu = go.lengthSqr() > 0.02 && step.lengthSqr() > 0.01 && step.normalize().dot(go.normalize()) < 0.35;
            if (kaesu && ato.size() > 2) kiru();
            if (machi > 0 && (kaesu || age >= made)) {
                hit = age;
                push = machi;
                machi = 0;
            }
            go = step;
            ato.add(e.position());
            if (ato.size() > 12) ato.remove(0);
            wasTurn = turn;
            turn += 0.10F + 0.55F * (float) v.length();
            if (v.lengthSqr() > 0.01) {
                way = v.normalize();
                Vec3 r = Kaze.UP.cross(way);
                if (r.lengthSqr() > 0.01) axis = r.normalize();
            }
        }

        @Override
        public void render(FxDraw d, float partial) {
            Vec3 at = e.at(partial);
            float v = (float) e.velocity().length(), r = Mth.lerp(partial, was, size);
            // 落ちる場所の影。蹴り直す人のための目印
            double g = Targets.groundY(c.level, at.x, at.y, at.z, 1, 14);
            if (!Double.isNaN(g) && at.y - g > 0.8) d.decal(kage, new Vec3(at.x, g, at.z), r * (0.8F + 0.10F * (float) (at.y - g)), 0, 0.8F);
            if (v >= 0.25F) yori(d, ato, at, r, way, axis, v > 1.2F, 0);
            // 跳ね返る前の撚りは、折れ曲がらずにその場でほどける
            float b = age + partial - kire;
            if (b >= 0 && b < 7 && mae.size() > 2) yori(d, mae, mae.get(mae.size() - 1), r * (1 + 0.06F * b), maeWay, maeAxis, true, b / 7);
        }

        /** 鞠の回りにほどけて残る、三本の撚り */
        private void yori(FxDraw d, List<Vec3> l, Vec3 at, float r, Vec3 f, Vec3 x, boolean hayai, float toke) {
            if (l.size() < 3) return;
            Vec3 y = f.cross(x);
            int n = Math.min(l.size() - 1, hayai ? 7 : 10);
            for (int k = 0; k < 3; k++) {
                FxPath p = new FxPath();
                for (int i = 0; i <= n; i++) {
                    float u = i / (float) n, a = turn * 0.5F + k * 2.09F - u * (hayai ? 5F : 2.4F), q = r * (0.95F - 0.45F * u);
                    Vec3 b = i == 0 ? at : l.get(l.size() - i);
                    p.add(b.add(x.scale(Mth.sin(a) * q)).add(y.scale(Mth.cos(a) * q)), r * (hayai ? 0.42F : 0.20F) * (float) Math.pow(1 - u, 0.8) * Math.min(1, u * 6 + 0.1F));
                }
                d.ribbon(o1.erode(Mth.lerp(toke, 0.12F + 0.25F * k / 3F, 1)), p);
            }
        }

        @Override
        public boolean draw(KazeGl.Frame fr) {
            if (e.isRemoved()) {
                IMA.remove(e.getId(), this);
                return false;
            }
            FxShader g = KazeGl.shader("futon_mari", "futon_mari");
            if (g == null) return true;
            if (TAMA.n == 0) for (int i = 0; i < 40; i++) for (int k = 0; k < 24; k++) for (int q = 0; q < 4; q++) {
                float a = (i + (q == 1 || q == 2 ? 1 : 0)) * Mth.TWO_PI / 40, b = ((k + (q >= 2 ? 1 : 0)) / 24F - 0.5F) * Mth.PI;
                TAMA.vertex(Mth.cos(a) * Mth.cos(b), Mth.sin(b), Mth.sin(a) * Mth.cos(b), 0, 1, 0, 0, 0, 0, 0);
            }
            if (TAMA.quads() > 0 && !ready) {
                TAMA.upload(true);
                ready = true;
            }
            float partial = fr.partial, b = age + partial - hit, v = (float) e.velocity().length(), r = Mth.lerp(partial, was, size);
            Vec3 at = e.at(partial), cam = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            r *= Mth.clamp((float) at.distanceTo(cam) / 2.4F, 0.35F, 1) * CoreCurve.back((age + partial) / 5F);
            // 当たると平たく潰れ、弾んで縦に伸び、揺れて戻る。速く飛ぶ間は細長い
            float w = b < 0 || b > 14 ? 0 : push * 0.52F * Mth.cos(b * 0.95F) * (float) Math.exp(-b * 0.28F);
            float along = Math.max(0.3F, 1 - w + 0.13F * Math.min(2, v)), side = 1 / Mth.sqrt(along);
            Vector3f f = new Vector3f((float) way.x, (float) way.y, (float) way.z);
            org.joml.Quaternionf q = new org.joml.Quaternionf().rotationTo(new Vector3f(0, 0, 1), f);
            Matrix4f m = new Matrix4f().rotate(q).scale(side * r, side * r, along * r).rotate(new org.joml.Quaternionf(q).invert()).rotate(Mth.lerp(partial, wasTurn, turn), (float) axis.x, (float) axis.y, (float) axis.z).rotateZ(0.35F);
            int l = LevelRenderer.getLightColor(c.level, BlockPos.containing(at.add(0, 0.3, 0)));
            fr.use(g, at);
            g.set("Muki", m).set("LightOne", (float) (l >> 4 & 15), (float) (l >> 20 & 15)).set("SunDir", 0.42F, 0.80F, 0.43F).set("Kaze", age + partial, e.ending() ? 1 - e.fade(partial) : 0, (float) FxShared.tileLayer("fude"), (float) FxShared.tileLayer("noise"));
            TAMA.draw();
            return true;
        }

        private static boolean ready;
    }
}
