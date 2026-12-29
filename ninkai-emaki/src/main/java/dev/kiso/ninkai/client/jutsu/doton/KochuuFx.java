package dev.kiso.ninkai.client.jutsu.doton;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxCapture;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.JutsuRank;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static dev.kiso.ninkai.jutsu.pack.doton.Kochuu.*;

/**
 * 題: 大きな古い壺が、人を一人、丸呑みにする。
 * 流れ: 捏ねる手に合わせて土が立ち、壺になる(〜7) → 口を敵へ向け、風ごと吸う(8)。体は頭から糸のように細く伸びて入っていく(11〜20) → 蓋(21)。
 *   中から持ち上がる蓋、のぞく小さな顔、はみ出す手(24〜30) → 抱えて三度振る(41・48・55) → 放られた壺は宙で元の大きさへ戻り、割れて目を回した敵が転げ出る(75)。
 * 見せ場: 飴のように伸びる体。押さえこまれる蓋の下の、小さな顔。
 */
final class KochuuFx {
    private static final Map<Integer, Tubo> IMA = new HashMap<>();
    private static final FxRamp TUTI = FxRamp.stops(0F, 0x3A1710, 0.3F, 0x7A3B24, 0.6F, 0xB8734E, 0.85F, 0xDFAE84, 1F, 0xF6DEC0);
    private static final FxRamp KAZE = FxRamp.stops(0F, 0x6A5040, 0.4F, 0xA88A6C, 0.75F, 0xDCC8A6, 1F, 0xFFF8E4);
    private static final FxRamp YAMI = FxRamp.stops(0F, 0x050203, 0.5F, 0x160A08, 0.85F, 0x3A1A10, 1F, 0x6A3420);
    /** 抱えている間の大きさ / 口の高さ / 壺の芯の高さ */
    private static final float KAKO = 0.46F, KUTI = 1.80F, SIN = 0.95F;

    private KochuuFx() {}

    static void register() {
        FxRegistry.register("doton/kochuu/hajime", c -> {
            if (!(c.entity() instanceof LivingEntity e)) return;
            Tubo was = IMA.get(e.getId());
            if (was != null) was.kill();
            Tubo t = new Tubo(c, e);
            IMA.put(e.getId(), t);
            FxEngine.add(t);
        });
        FxRegistry.register("doton/kochuu/nomu", c -> {
            Tubo t = c.entity() == null ? null : IMA.get(c.entity().getId());
            if (t != null) t.nomu(c);
        });
        FxRegistry.register("doton/kochuu/nage", c -> {
            Tubo t = c.entity() == null ? null : IMA.get(c.entity().getId());
            if (t != null) t.saki = c.target;
        });
        FxRegistry.register("doton/kochuu/ware", KochuuFx::ware);
        FxRegistry.registerEntity("doton/kochuu/toge", (JutsuZone e) -> new Toge(e));
    }

    private static FxStyle[] hada() {
        FxStyle[] s = ShishiodoshiFx.niwa();
        s[Iwakumi.SHU] = s[Iwakumi.KUTI] = ShishiodoshiFx.hada("tubo");
        s[Iwakumi.NAWA] = ShishiodoshiFx.hada("himo");
        return s;
    }

    /** 隠れている者の今の形も採る */
    private static FxCapture sugata(Entity e, float partial) {
        boolean k = e.isInvisible();
        if (k) e.setInvisible(false);
        FxCapture c = FxCapture.entity(e, partial);
        if (k) e.setInvisible(true);
        return c;
    }

    /** 呑まれた一人 */
    private record Hito(LivingEntity e, Vec3 moto, int t0) {}

    // ------------------------------------------------------------ 壺

    private static final class Tubo extends FxNode {
        final FxContext c;
        final LivingEntity me;
        final Vec3 at, f, w;
        final float yaw;
        final Iwakumi kumi = Iwakumi.of("tsubo"), futa = Iwakumi.of("futa");
        final FxStyle[] skin = hada();
        final FxStyle yami = FxStyle.tile("smoke", "noise").uvA(1.4F, 1.4F).scrollA(0.02F, 0.03F).uvB(1, 1).scrollB(-0.02F, 0.02F).ramp(YAMI).heat(0.8F).glow(0).bloom(0).lit(0.3F).soft(0),
            kaze = FxStyle.tile("wind", "noise").uvA(3, 1.6F).scrollA(0.03F, 0.11F).uvB(2, 1).scrollB(0.02F, 0.08F).calm(0.2F).ramp(KAZE).glow(0.05F).bloom(0).lit(0.7F).edge(0, 0.35F).edgeSoft(0.3F).soft(0.5F);
        final List<Hito> hito = new ArrayList<>();
        final FxCapture nobi = new FxCapture();
        final FxPose te = new FxPose();
        final FxRamp dust;
        Vec3 saki;
        int t;

        Tubo(FxContext c, LivingEntity me) {
            super(WARERU + 6);
            this.c = c;
            this.me = me;
            at = c.pos;
            f = c.dir;
            w = new Vec3(f.z, 0, -f.x);
            yaw = (float) Math.toDegrees(Math.atan2(f.x, f.z));
            dust = RockMesh.dust(c, at.add(0, 0.2, 0));
            FxDebris.burst(c.level, RockMesh.soil(c, at), at.add(0, 0.2, 0), new Vec3(0, 1, 0), 0.9F, 0.24F, 12, 0.20F, c.random);
            c.emit("dust_kick").ramp(dust).matte().soft(0.5F).at(at.add(0, 0.1, 0)).ring(0.9F, 0.3F).outward().speed(0.05F, 0.15F).drag(0.87F).life(10, 18).size(0.32F, 0.65F).rate(4, 7);
            if (c.mine()) {
                CutList l = CutList.of(me, JutsuRank.C);
                l.gaze(1, 6, () -> at.add(0, 1.3, 0), 0.5F).gaze(SUU, 6, () -> at.add(f.scale(3)).add(0, 1.4, 0), 0.5F).gaze(NOMU - 2, 4, () -> at.add(0, 1.5, 0), 0.75F, 2, 0).gaze(KAKAE - 2, 8, null, 0);
                l.play();
            }
        }

        void nomu(FxContext c) {
            for (int i = 0; i < 4; i++) {
                float id = c.param(i, -1);
                if (id >= 0 && c.level.getEntity((int) id) instanceof LivingEntity e) hito.add(new Hito(e, e.position(), t));
            }
        }

        /** 両手の間。骨が無ければ胸の前 */
        private Vec3 te(float p) {
            Vec3 a = null;
            for (String b : new String[] {"hand_r", "hand_l"}) {
                if (!FxAnchor.bone(me, b).resolve(p, te) || te.view) {
                    a = null;
                    break;
                }
                a = a == null ? te.pos() : a.add(te.pos()).scale(0.5);
            }
            float y = Mth.rotLerp(p, me.yBodyRotO, me.yBodyRot) * Mth.DEG_TO_RAD;
            Vec3 m = new Vec3(-Mth.sin(y), 0, Mth.cos(y));
            return a != null ? a.add(m.scale(0.10)) : me.getPosition(p).add(m.scale(0.62)).add(0, 1.05, 0);
        }

        // 壺の置き方。芯の場所・大きさ・傾き
        private Vec3 sin = Vec3.ZERO;
        private float oo, kata, yoko;

        private void oku(float a, float p) {
            float deru = CoreCurve.back(CoreCurve.clamp(a / DERU));
            oo = 1;
            // 口を向けて、おじぎをし、呑んだら起き上がる
            kata = 72 * CoreCurve.back(CoreCurve.clamp((a - SUU + 2) / 4F)) * (1 - CoreCurve.smooth((a - NOMU + 3.5F) / 3.5F));
            yoko = 0;
            sin = at.add(0, SIN - 2.7 * (1 - deru), 0);
            if (a >= SUU && a < NOMU) yoko = 1.6F * Mth.sin(a * 2.4F);
            if (a >= NOMU && a < KAKAE + 1) {
                float ab = hito.isEmpty() ? 0.25F : 1, g = a - NOMU;
                yoko = ab * (9 * Mth.sin(a * 1.9F) + 4 * Mth.sin(a * 3.3F)) * CoreCurve.clamp(g / 2F);
                sin = sin.add(w.scale(0.05 * ab * Mth.sin(a * 2.7F))).add(0, -0.10 * Math.exp(-g * 0.6F) + 0.10 * ab * Math.abs(Mth.sin(a * 1.45F)), 0);
            }
            if (a >= KAKAE) {
                float k = CoreCurve.smooth((a - KAKAE) / 5F);
                oo = Mth.lerp(k, 1, KAKO);
                sin = sin.lerp(te(p), k).add(0, 0.35 * Mth.sin(k * Mth.PI), 0);
                yoko = yoko * (1 - k) + k * 5 * Mth.sin(a * 1.7F);
                for (int q : FURU) if (a > q - 4 && a < q + 5) {
                    float z = a - q;
                    kata = (z < 0 ? -26 * CoreCurve.smooth((z + 4) / 3F) * (1 - CoreCurve.clamp((z + 1))) : 30 * (float) Math.exp(-z * 0.7F));
                    yoko += 14 * (float) Math.exp(-Math.abs(z) * 0.5F) * Mth.sin(a * 3.6F);
                }
            }
            if (a >= NAGE && saki != null) {
                float k = CoreCurve.clamp((a - NAGE) / TOBU);
                Vec3 z = saki.add(0, SIN * 0.7, 0);
                sin = te(p).lerp(z, k).add(0, (1.2 + 0.10 * z.distanceTo(sin)) * 4 * k * (1 - k), 0);
                oo = Mth.lerp(CoreCurve.smooth(k * 1.3F), KAKO, 1);
                kata = 46 * (a - NAGE);
                yoko = 0;
            }
        }

        private FxDraw waku(FxDraw d) {
            return d.at(sin).litFrom(sin.add(w.scale(2)).add(0, 3.5, 0)).rotY(yaw).rotX(kata).rotZ(yoko).scale(oo).move(0, -SIN, 0);
        }

        /** 壺の口の真ん中（傾き込み） */
        private Vec3 kuti(double over) {
            double r = Math.toRadians(kata), h = (KUTI - SIN + over) * oo;
            return sin.add(f.scale(Math.sin(r) * h)).add(0, Math.cos(r) * h, 0);
        }

        @Override
        protected void tick() {
            t++;
            if (me.isRemoved()) {
                kill();
                return;
            }
            oku(t, 1);
            Vec3 k = kuti(0);
            if (t >= SUU && t < NOMU - 1) {
                // 砂も葉も、渦を巻いて口へ
                for (int i = 0; i < 3; i++) {
                    Vec3 p = k.add(f.scale(c.rand(2.5F, 7.5F))).add(w.scale(c.rand(-2.6F, 2.6F))).add(0, c.rand(-0.9F, 1.8F), 0);
                    c.emit(i == 0 ? "leaf_" + (1 + t % 4) : "sand_grain").ramp(i == 0 ? KAZE : dust).matte().at(p).sphere(0.5F).dir(k.subtract(p), 14).speed(0.20F, 0.40F).attract(() -> kuti(-0.2), 0.10F, 0.45F).turbulence(0.02F, 0.8F).life(12, 20).size(i == 0 ? 0.12F : 0.04F, i == 0 ? 0.20F : 0.09F).playSpeed().randomStart().rotation(0, 360).burst(i == 0 ? 1 : 7);
                }
                c.emit("dust_kick").ramp(dust).matte().soft(0.5F).at(at.add(f.scale(c.rand(2, 5))).add(w.scale(c.rand(-1.4F, 1.4F))).add(0, 0.1, 0)).dir(f.scale(-1).add(0, 0.12, 0), 12).speed(0.16F, 0.30F).drag(0.95F).life(8, 14).size(0.3F, 0.55F).sizeCurve(Curve.of(0, 1, 1, 0.3F)).alpha(0.7F, Curve.BELL).burst(2);
                if (t % 4 == 0) FxScreen.shake(0.10F, 5, at, 14);
            }
            if (t == NOMU) {
                FxScreen.shake(0.34F, 7, at, 20);
                c.emit("dust_kick").ramp(TUTI).matte().soft(0.4F).at(at.add(0, KUTI, 0)).ring(0.9F, 0.1F).outward().speed(0.06F, 0.16F).drag(0.85F).life(8, 14).size(0.2F, 0.4F).burst(12);
            }
            if (t > NOMU + 1 && t < KAKAE && t % 3 == 0) c.emit("dust_kick").ramp(dust).matte().soft(0.4F).at(at.add(0, 0.08, 0)).ring(0.5F, 0.2F).outward().speed(0.03F, 0.09F).drag(0.87F).life(7, 12).size(0.18F, 0.34F).burst(3);
            for (int q : FURU) if (t == q) {
                FxScreen.shake(0.22F, 6, me.position(), 14);
                c.emit("dust_kick").ramp(TUTI).matte().soft(0.3F).at(sin.add(0, 0.4, 0)).sphere(0.2F).dir(new Vec3(0, 1, 0), 46).speed(0.05F, 0.14F).drag(0.86F).life(8, 14).size(0.12F, 0.26F).burst(5);
                FxStyle wa = FxStyle.brushRing(0.86F, 0.035F).ramp(KAZE).glow(0.05F).bloom(0).lit(0.8F).soft(0.2F).alpha(0.8F);
                c.draw(6, (d, u, a) -> d.billboard(wa.brush(0.30F, 0.10F + 0.02F * q).erode(0.05F + 0.95F * u), sin, 0.62F + 0.25F * u, 0).billboard(wa.brush(0.30F, 0.60F + 0.02F * q).erode(0.05F + 0.95F * u), sin, 0.62F + 0.25F * u, 0));
            }
            if (t > NAGE && t < WARERU) c.emit("dust_kick").ramp(TUTI).matte().soft(0.4F).at(sin).sphere(0.3F).speed(0.01F, 0.04F).drag(0.9F).life(8, 14).size(0.16F, 0.32F).burst(2);
        }

        // -------------------------------------------------------- 描く

        @Override
        protected void render(FxDraw d, float age) {
            float p = d.partial(), a = t + p - 1;
            if (a < 0.2F || a > WARERU + 1) return;
            oku(a, p);
            waku(d);
            kumi.draw(d, skin);
            if (a < NAGE) d.push().move(0, 1.46, 0).cloth(yami, 10, 10, (u, v, n) -> {
                float x = u * 2 - 1, z = v * 2 - 1, xx = x * Mth.sqrt(1 - z * z * 0.5F), zz = z * Mth.sqrt(1 - x * x * 0.5F), r = Mth.sqrt(xx * xx + zz * zz);
                n.set(xx * 0.56F, -0.30F * (1 - r * r), zz * 0.56F);
                n.heat = 0.4F + 0.8F * r;
            }).pop();
            futa(d, a);
            float s = CoreCurve.clamp((a - SUU) / 3F) * (1 - CoreCurve.clamp((a - NOMU + 4) / 3F));
            if (s > 0.02F) suu(d, a, s);
            for (Hito h : hito) nobiru(d, h, a, p);
            if (a > NOMU + 2 && a < KAKAE && !hito.isEmpty()) nozoku(d, a, p);
        }

        /** 蓋の浮き。中から二度、押し上げられる */
        private float uki(float a) {
            float g = 0;
            for (int q : new int[] {NOMU + 3, NOMU + 7}) if (a > q - 1 && a < q + 3) g = Math.max(g, Mth.sin((a - q + 1) / 4F * Mth.PI));
            return hito.isEmpty() ? 0 : g;
        }

        private void futa(FxDraw d, float a) {
            if (a < NOMU - 5) return;
            float k = CoreCurve.clamp((a - NOMU + 5) / 5F), oti = CoreCurve.in(CoreCurve.clamp((a - NOMU + 1.6F) / 1.6F)), u = uki(a);
            Vec3 o = at.add(0, KUTI + 2.3 * (1 - oti) - 0.9 * (1 - CoreCurve.out(k * 1.6F)), 0);
            if (a < NOMU) d.at(o).litFrom(o.add(w.scale(2)).add(0, 3, 0)).rotY(yaw + 200 * (1 - k)).rotX(16 * (1 - oti)).scale(CoreCurve.back(k * 1.5F));
            else waku(d).move(0, KUTI + 0.46 * u, -0.30 * u).rotX(-27 * u).rotZ(6 * u * Mth.sin(a));
            futa.draw(d, skin);
        }

        /** 口から開く、風の漏斗 */
        private void suu(FxDraw d, float a, float s) {
            Vec3 k = kuti(-0.15);
            for (int i = 0; i < 2; i++) {
                int q = i;
                d.at(k).face(f.add(0, -0.06, 0)).rotX(90).rotY(a * (17 - 7 * i)).lathe(kaze.alpha((0.62F - 0.22F * i) * s).erode(0.30F + 0.5F * (1 - s)), 26, 9, (u, v, o) -> {
                    float r = 0.50F + (1.9F + 0.8F * q) * v * v + 0.10F * Mth.sin(u * Mth.TWO_PI * 3 + v * 9);
                    o.set(r, v * (6.4F + q), (1 - v) * Math.min(1, v * 6), 1.1F - 0.4F * v);
                });
            }
        }

        /** 飴のように伸びて入っていく体。頭が先に着き、足は後から */
        private void nobiru(FxDraw d, Hito h, float a, float p) {
            float k = (a - h.t0) / (NOMU - 1.5F - h.t0);
            if (k < 0 || k >= 1 || h.e.isRemoved()) return;
            FxCapture g = sugata(h.e, p);
            if (g.isEmpty()) return;
            Vec3 o = h.moto, m = kuti(-0.25).subtract(o);
            float tall = h.e.getBbHeight();
            float[] v = g.faces();
            nobi.model((ps, buf) -> {
                for (int i = 0; i + 7 < v.length; i += 8) {
                    float y = v[i + 1] / tall, s = Mth.clamp(k * 2.15F - (1 - y) * 1.1F, 0, 1), e = s * s * (3 - 2 * s), hoso = 1 - 0.90F * e, mage = 4 * e * (1 - e);
                    float nami = 0.16F * mage * Mth.sin(e * 9 - a * 1.6F);
                    double x = v[i] * hoso + m.x * e + w.x * nami, yy = v[i + 1] * (1 - e) + m.y * e + 0.35 * mage, z = v[i + 2] * hoso + m.z * e + w.z * nami;
                    nobi.addVertex((float) x, (float) yy, (float) z).setUv(v[i + 3], v[i + 4]).setNormal(v[i + 5], v[i + 6], v[i + 7]);
                }
            });
            d.at(o).captured(FxStyle.texture(g.texture).lit(1).glow(0).bloom(0).soft(0).solid(true), nobi);
        }

        /** 蓋の下からのぞく、小さな顔 */
        private void nozoku(FxDraw d, float a, float p) {
            float u = uki(a);
            if (u < 0.05F) return;
            for (int i = 0; i < hito.size(); i++) {
                LivingEntity e = hito.get(i).e;
                if (e.isRemoved()) continue;
                FxCapture g = sugata(e, p);
                float s = 0.46F, tall = e.getBbHeight();
                waku(d).move((i - (hito.size() - 1) * 0.5) * 0.6, 1.62 + 0.74 * u - tall * s, 0.42).scale(s, s * (0.85F + 0.25F * u), s).rotY(Mth.rotLerp(p, e.yBodyRotO, e.yBodyRot) + 10 * Mth.sin(a * 2.2F));
                d.captured(FxStyle.texture(g.texture).lit(1).glow(0).bloom(0).soft(0).solid(true), g);
            }
        }
    }

    // ------------------------------------------------------------ 割れる

    private static void ware(FxContext c) {
        Tubo t = c.entity() == null ? null : IMA.remove(c.entity().getId());
        float oo = t == null || t.t >= NAGE ? 1 : t.oo;
        if (t != null) t.kill();
        Vec3 at = c.pos;
        FxRamp dust = RockMesh.dust(c, at.add(0, 0.2, 0));
        Iwakumi k = Iwakumi.of("tsubo"), futa = Iwakumi.of("futa");
        FxStyle[] skin = hada();
        float yaw = (float) Math.toDegrees(Math.atan2(c.dir.x, c.dir.z));
        c.draw(30, (d, u, a) -> {
            d.at(at).litFrom(at.add(0, 4, 0)).rotY(yaw).scale(oo);
            k.shatter(d, skin, a, 30, new Vec3(0, 0.05, 0.05), 0.13F, 0.020F, 7);
            float s = 1 - CoreCurve.clamp((a - 18) / 12F);
            d.at(at.add(c.dir.scale(0.16 * a)).add(0, Math.max(0.12, 1.4 + 0.24 * a - 0.024 * a * a), 0)).litFrom(at.add(0, 4, 0)).rotY(yaw + 9 * a).rotX(a < 20 ? 31 * a : 0).scale(oo * s);
            if (s > 0.01F) futa.draw(d, skin);
        });
        FxScreen.shake(0.60F, 10, at, 28);
        c.emit("dust_kick").ramp(TUTI).matte().soft(0.5F).at(at.add(0, 0.6, 0)).sphere(0.7F).outward().speed(0.10F, 0.30F).drag(0.85F).life(12, 24).size(0.4F, 0.9F).burst(20);
        c.emit("dust_kick").ramp(dust).matte().soft(0.5F).at(at.add(0, 0.12, 0)).ring(0.9F, 0.3F).outward().speed(0.12F, 0.30F).drag(0.86F).life(10, 20).size(0.35F, 0.75F).burst(14);
        FxDebris.burst(c.level, Blocks.TERRACOTTA.defaultBlockState(), at.add(0, 0.8, 0), new Vec3(0, 1, 0), 1.1F, 0.40F, 26, 0.15F, c.random);
        FxStyle wa = FxStyle.brushRing(0.88F, 0.035F).ramp(KAZE).glow(0.05F).bloom(0).lit(0.8F).soft(0.2F).alpha(0.75F);
        c.draw(9, (d, u, a) -> d.at(at.add(0, 0.08, 0)).floor(wa.brush(1, 0.2F).erode(0.06F + 0.94F * u), 0.8F + 2.6F * CoreCurve.out(u), 0.8F + 2.6F * CoreCurve.out(u)));
        c.draw(6, (d, u, a) -> d.warpRing(at.add(0, 0.8, 0), 4.5F, u, 0.2F, 0.6F * (1 - u)));
    }

    // ------------------------------------------------------------ 陶片の棘

    private static final class Toge extends BodyFx<JutsuZone> {
        private static final int KAZU = 15;
        private final Iwakumi kumi = Iwakumi.of("tsubo");
        private final FxStyle[] skin = hada();
        private final Vec3[] p = new Vec3[KAZU];

        Toge(JutsuZone e) {
            super(e);
        }

        @Override
        protected void update() {
            if (p[0] != null) return;
            for (int i = 0; i < KAZU; i++) {
                float a = i * 2.39996F + c.rand(-0.3F, 0.3F), r = TOGE * 0.95F * Mth.sqrt((i + 0.6F) / KAZU);
                Vec3 q = e.position().add(Mth.cos(a) * r, 0, Mth.sin(a) * r);
                p[i] = new Vec3(q.x, Iwakumi.ground(c.level, q.add(0, 0.6, 0), q.y), q.z);
            }
        }

        @Override
        public void render(FxDraw d, float partial) {
            if (p[0] == null) return;
            float t = e.age(partial), sizumu = e.fade(partial);
            for (int i = 0; i < KAZU; i++) {
                float h = RockMesh.hash(i * 13 + 5), u = CoreCurve.back(CoreCurve.clamp((t - 6 - 0.4F * i) / 4F));
                if (u <= 0) continue;
                int g = i % kumi.size();
                float[] m = kumi.heart[g];
                d.at(p[i].add(0, 0.16 * u - 0.45 * (1 - u) - 0.6 * sizumu, 0)).litFrom(e.position().add(1.5, 3, 1)).rotY(h * 360).rotX(28 + 34 * RockMesh.hash(i * 7)).rotZ(40 * (h - 0.5F)).scale(0.62F + 0.3F * h).move(-m[0], -m[1], -m[2]);
                kumi.draw(d, skin, g, true);
            }
        }
    }
}
