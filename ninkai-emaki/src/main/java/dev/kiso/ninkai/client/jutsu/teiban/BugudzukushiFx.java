package dev.kiso.ninkai.client.jutsu.teiban;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.teiban.Bugudzukushi;
import dev.kiso.ninkai.util.NkId;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import static dev.kiso.ninkai.jutsu.pack.teiban.Bugudzukushi.*;

/**
 * 題: 書いてある名前が、そのまま本物になる。
 * 流れ: 放られた巻物が体のまわりを三重に巻いて立ちのぼる(〜12) → 背に光背のように「刀」「槍」「斧」…の字が開き、順にふくらんで武具になる(8〜20) →
 *   切っ先がいっせいに敵を向く(22〜26) → 弧を描いて降り注ぎ、地面に突き立つ(36〜) → 近づいて抜けば、墨の太刀筋で大技 → 字に戻って巻物へ帰る。
 * 見せ場: 背に並んだ二十本が、ざっと敵を向く一瞬。
 */
public final class BugudzukushiFx {
    private static final Map<Integer, Bugu> IMA = new HashMap<>();
    private static final FxRamp SUMI = FxRamp.stops(0F, 0x060508, 0.35F, 0x1C1820, 0.62F, 0x5A5460, 0.84F, 0xD8D2C8, 1F, 0xFFFBF0), KAMI = FxRamp.stops(0F, 0x6A5A40, 0.5F, 0xD2C19A, 1F, 0xFFFAEA),
        TIRI = FxRamp.stops(0F, 0x4A3C30, 0.4F, 0x8E7A62, 0.75F, 0xD0BC9A, 1F, 0xFFF6E0), KIN = FxRamp.stops(0F, 0x5A3408, 0.4F, 0xC88A24, 0.75F, 0xF8D878, 1F, 0xFFFBE4);
    private static final String[] NA = {"katana", "dougu_yari", "dougu_masakari", "kusarigama", "naginata", "oodachi"};
    /** 握りから先端まで（ブロック）と、大きさ、地面に埋まる深さ */
    private static final float[] SAKI = {1.15F, 2.56F, 1.39F, 0.66F, 2.10F, 1.74F}, TAOSU = {0, 0, -21, -58, 0, 0}, OO = {1.25F, 1.0F, 1.2F, 1.5F, 1.05F, 1.15F}, UME = {0.34F, 0.40F, 0.30F, 0.26F, 0.36F, 0.42F};
    private static final float OBI = 0.46F;

    private BugudzukushiFx() {}

    public static void register() {
        FxRegistry.register("kuchiyose/bugudzukushi/maki", c -> {
            if (!(c.entity() instanceof LivingEntity e)) return;
            Bugu was = IMA.remove(e.getId());
            if (was != null) was.kill();
            Bugu b = new Bugu(c, e);
            IMA.put(e.getId(), b);
            FxEngine.add(b);
        });
        FxRegistry.register("kuchiyose/bugudzukushi/nerau", c -> {
            Bugu b = c.entity() == null ? null : IMA.get(c.entity().getId());
            if (b != null) b.nerau(c.pos);
        });
        FxRegistry.register("kuchiyose/bugudzukushi/nuku", c -> {
            Bugu b = c.entity() == null ? null : IMA.get(c.entity().getId());
            if (b != null) b.nuku(c, Math.round(c.param(0, 0)));
        });
    }

    private static FxStyle e(String name) {
        return FxStyle.texture(NkId.of("textures/fx_mesh/bugu/" + name + ".png")).lit(1).glow(0).bloom(0).soft(0).solid(true);
    }

    private static float hash(int n) {
        float x = Mth.sin(n * 12.9898F) * 43758.547F;
        return x - Mth.floor(x);
    }

    private static final class Bugu extends FxNode {
        final FxContext c;
        final LivingEntity me;
        final int seed;
        final FxModel[] kata = new FxModel[SHU];
        final FxStyle[] hada = new FxStyle[SHU], ji = new FxStyle[SHU];
        final FxStyle obi = e("obi"), suji = FxStyle.tile("slash", "noise").uvA(1, 1).calm(0.4F).ramp(SUMI).heat(1.2F).glow(0.05F).bloom(0).lit(0.4F).edge(0, 0.3F).soft(0.2F),
            wa = FxStyle.brushRing(0.84F, 0.05F).ramp(SUMI).heat(0.5F).glow(0).bloom(0).lit(0.6F).soft(0.2F);
        final boolean jibun;
        final Vec3[] saki = new Vec3[KAZU], muki = new Vec3[KAZU], moto = new Vec3[KAZU], hajime = new Vec3[KAZU];
        final int[] nuita = new int[KAZU];
        final FxPath michi = new FxPath();
        Vec3 mato;
        int t, tooi = -1;

        Bugu(FxContext c, LivingEntity me) {
            super(-1);
            this.c = c;
            this.me = me;
            seed = Math.round(c.param(0, 0));
            mato = c.target;
            jibun = me == Minecraft.getInstance().player;
            for (int i = 0; i < SHU; i++) {
                kata[i] = new FxModel("item/" + NA[i]);
                hada[i] = kata[i].plain();
                ji[i] = e("ji_" + i);
            }
            java.util.Arrays.fill(nuita, -1);
            if (c.mine()) {
                CutList l = CutList.of(me, JutsuRank.B);
                l.cut(12).from(l.me(1.5, 1.0, 3.9)).to(l.me(0.9, 0.9, 4.4)).look(l.me(0, 1.9, 0));
                l.cut(12).from(l.me(-1.9, 2.5, -4.4)).to(l.me(-1.6, 2.2, -4.0)).look(l.me(0, 1.6, 6));
                l.gaze(SASARI - 4, 8, null, 0);
                l.play();
            }
        }

        void nerau(Vec3 p) {
            mato = p;
        }

        // -------------------------------------------------------- 置き場所

        private Vec3 mae(float p) {
            float y = Mth.rotLerp(p, me.yBodyRotO, me.yBodyRot) * Mth.DEG_TO_RAD;
            return new Vec3(-Mth.sin(y), 0, Mth.cos(y));
        }

        /** 背の光背に並ぶ場所。二重の扇 */
        private Vec3 narabi(int i, float a, float p, Vec3 f) {
            float th = Mth.lerp((i + 0.5F) / KAZU, -104, 104) * Mth.DEG_TO_RAD, r = i % 2 == 0 ? 1.95F : 2.95F;
            Vec3 w = new Vec3(-f.z, 0, f.x);
            return me.getPosition(p).add(0, 1.25 + r * Mth.cos(th) * 0.92 + 0.05 * Mth.sin(a * 0.35F + i), 0).add(w.scale(r * Mth.sin(th))).subtract(f.scale(0.75 + 0.15 * (i % 2)));
        }

        private Vec3 soto(int i, Vec3 f) {
            float th = Mth.lerp((i + 0.5F) / KAZU, -104, 104) * Mth.DEG_TO_RAD;
            return new Vec3(-f.z, 0, f.x).scale(Mth.sin(th)).add(0, Mth.cos(th), 0).add(f.scale(0.12)).normalize();
        }

        private static Vec3 magaru(Vec3 a, Vec3 m, Vec3 b, double k) {
            return a.scale((1 - k) * (1 - k)).add(m.scale(2 * k * (1 - k))).add(b.scale(k * k));
        }

        /** 刺さる点と、来る向きを決める */
        private void kimeru(int i) {
            Vec3 q = mato.add(basho(seed, i));
            double g = Targets.groundY(c.level, q.x, q.y + 1.5, q.z, 1.5, 5);
            saki[i] = new Vec3(q.x, Double.isNaN(g) ? q.y : g, q.z);
            hajime[i] = narabi(i, t, 1, mae(1));
            Vec3 d = saki[i].subtract(hajime[i]);
            moto[i] = hajime[i].lerp(saki[i], 0.52).add(0, 4.2 + 0.28 * d.horizontalDistance() + 1.4 * hash(i * 5 + seed), 0).add(new Vec3(-d.z, 0, d.x).normalize().scale((i % 2 * 2 - 1) * (0.6 + 1.8 * hash(i + seed))));
            muki[i] = saki[i].subtract(moto[i]).normalize();
        }

        // -------------------------------------------------------- 刻み

        @Override
        protected void tick() {
            t++;
            if (me.isRemoved() || t > NOKORU + KAERU + 4) {
                kill();
                IMA.remove(me.getId(), this);
                return;
            }
            if (t == NAGERU) c.emit("item_scrap").ramp(KAMI).matte().at(me.position().add(0, 1.4, 0)).sphere(0.3F).dir(new Vec3(0, 1, 0), 40).speed(0.10F, 0.26F).gravity(0.012F).drag(0.93F).turbulence(0.02F, 0.6F).life(18, 32).size(0.05F, 0.10F).playSpeed().randomStart().rotation(0, 360).burst(14);
            Vec3 f = mae(1);
            for (int i = 0; i < KAZU; i++) {
                int u = JI + i * 9 / 20;
                if (t == u + 5) {
                    Vec3 p = narabi(i, t, 1, f);
                    c.emit("ink_splash_" + (1 + t % 4)).ramp(SUMI).heat(0.3F).matte().at(p).sphere(0.35F).outward().speed(0.04F, 0.12F).drag(0.88F).life(8, 14).size(0.05F, 0.12F).playSpeed().randomStart().rotation(0, 360).burst(5);
                    c.emit(FxStyle.spark()).ramp(KIN).glow(0.6F).bloom(0.5F).at(p).sphere(0.3F).outward().speed(0.05F, 0.14F).drag(0.86F).life(5, 9).size(0.02F, 0.04F).burst(3);
                }
                if (t == hanatu(i)) kimeru(i);
                if (t == Bugudzukushi.sasaru(i) && saki[i] != null) sasatta(i);
            }
            if (t == SOROU + 3) FxScreen.shake(0.16F, 5, me.position(), 14);
            if (t == NOKORU) for (int i = 0; i < KAZU; i++) if (saki[i] != null && nuita[i] < 0) c.emit("ink_splash_" + (1 + t % 4)).ramp(SUMI).heat(0.3F).matte().at(saki[i].add(0, 0.6, 0)).sphere(0.4F).outward().lift(0.02F).speed(0.03F, 0.10F).drag(0.9F).life(10, 18).size(0.05F, 0.12F).playSpeed().randomStart().rotation(0, 360).burst(6);
            // 自分に、抜ける武具を教える
            tooi = -1;
            if (jibun && t > SASARI - 4 && t < NOKORU - 8) {
                double near = CHIKAI;
                int n = 0;
                for (int v : nuita) n += v >= 0 ? 1 : 0;
                for (int i = 0; i < KAZU && n < NUKU; i++) if (saki[i] != null && nuita[i] < 0) {
                    double d = saki[i].subtract(me.position()).horizontalDistance();
                    if (d < near) {
                        near = d;
                        tooi = i;
                    }
                }
            }
        }

        private void sasatta(int i) {
            Vec3 p = saki[i];
            c.emit("dust_kick").ramp(TIRI).matte().soft(0.5F).at(p.add(0, 0.1, 0)).ring(0.15F, 0.1F).outward().speed(0.05F, 0.14F).drag(0.86F).life(8, 15).size(0.2F, 0.42F).burst(4);
            BlockState b = FxDebris.below(c.level, p.add(0, 0.3, 0));
            if (b != null) FxDebris.burst(c.level, b, p.add(0, 0.1, 0), muki[i].scale(-0.4).add(0, 0.8, 0), 0.5F, 0.24F, 4, 0.10F, c.random);
            c.draw(6, (d, u, a) -> d.at(p.add(0, 0.05, 0)).floor(wa.brush(0.8F, hash(i)).erode(0.1F + 0.9F * u), 0.3F + 0.7F * CoreCurve.out(u), 0.3F + 0.7F * CoreCurve.out(u)));
            if (i % 4 == 0) FxScreen.shake(0.22F, 5, p, 18);
        }

        // -------------------------------------------------------- 描く

        /** 武具を、切っ先が dir を向くように置く。p=切っ先の場所 */
        private void bugu(FxDraw d, int i, Vec3 p, Vec3 dir, float hineri, float er) {
            int s = i % SHU;
            // 模型の先は、描くと +Z を向く。斧と鎌は刃が横へ出ているので、刃の先が前へ来るまで倒す
            d.at(p).litFrom(p.add(0, 3, 0)).face(dir).rotZ(hineri).move(0, 0, -SAKI[s] * OO[s]).rotX(TAOSU[s]);
            kata[s].draw(d, OO[s], hada[s].erode(er));
        }

        @Override
        protected void render(FxDraw d, float age) {
            float p = d.partial(), a = t + p - 1;
            Vec3 f = mae(p);
            boolean fp = FxAnchor.firstPerson(me);
            maki(d, a, p, f, fp);
            for (int i = 0; i < KAZU; i++) {
                float u = a - JI - i * 0.45F;
                if (u <= 0 || nuita[i] >= 0) continue;
                int s = i % SHU, h = hanatu(i);
                if (a < h || saki[i] == null) { // 字から武具へ、そして敵を向く
                    Vec3 q = narabi(i, a, p, f), so = soto(i, f);
                    float naru = CoreCurve.smooth((u - 3.2F) / 3F), k = CoreCurve.back(CoreCurve.clamp(u / 3F)), muku = CoreCurve.back(CoreCurve.clamp((a - SOROU - 0.06F * i) / 3.4F));
                    if (naru < 1) d.at(q).faceCamera().cloth(ji[s].erode(naru), 1, 1, (x, y, n) -> n.set((x - 0.5F) * 0.78F * k * (1 + 0.25F * naru), (0.5F - y) * 0.78F * k * (1 + 0.25F * naru), 0));
                    if (naru > 0) {
                        Vec3 to = mato.add(0, 0.6, 0).subtract(q).normalize(), dir = so.lerp(to, muku).normalize();
                        float osu = a > h - 2 ? 0.35F * CoreCurve.smooth((a - h + 2) / 2F) : 0;
                        bugu(d, i, q.add(dir.scale(SAKI[s] * OO[s] * 0.5 - osu)), dir, 0, 1 - naru);
                    }
                } else if (a < h + TOBU) { // 弧を描いて降る
                    float k = CoreCurve.clamp((a - h) / TOBU), kk = k * (0.55F + 0.45F * k);
                    Vec3 q = magaru(hajime[i], moto[i], saki[i], kk), dir = magaru(hajime[i], moto[i], saki[i], Math.min(1, kk + 0.02)).subtract(magaru(hajime[i], moto[i], saki[i], kk - 0.02)).normalize();
                    bugu(d, i, q, dir, i % 3 == 2 ? a * 50 : 0, 0);
                    michi.clear();
                    for (int j = 0; j <= 8; j++) michi.add(magaru(hajime[i], moto[i], saki[i], Math.max(0, kk - 0.34 * (1 - j / 8F))), 0.10F * j / 8F + 0.004F);
                    d.ribbon(suji.alpha(0.85F), michi);
                } else { // 刺さって残り、最後は字に戻る
                    float b = a - h - TOBU, yure = 9 * Mth.sin(b * 2.1F) * (float) Math.exp(-b * 0.32F), kaeru = CoreCurve.smooth((a - NOKORU - 0.25F * i) / 5F), tobu = CoreCurve.smooth((a - NOKORU - 4 - 0.25F * i) / 8F);
                    Vec3 dir = muki[i].add(-muki[i].z * yure * 0.015, 0, muki[i].x * yure * 0.015).normalize(), q = saki[i].add(dir.scale(UME[s]));
                    if (kaeru < 1) bugu(d, i, q, dir, 0, kaeru);
                    if (kaeru > 0 && tobu < 1) {
                        Vec3 z = saki[i].add(0, 0.8, 0).lerp(me.getPosition(p).add(0, 1.2, 0), tobu).add(0, 1.6 * tobu * (1 - tobu) * 4 * 0.5, 0);
                        float o = 0.7F * (1 - 0.8F * tobu);
                        d.at(z).faceCamera().cloth(ji[s].erode(1 - kaeru), 1, 1, (x, y, n) -> n.set((x - 0.5F) * o, (0.5F - y) * o, 0));
                    }
                    if (i == tooi) d.at(saki[i].add(0, 0.06, 0)).floor(wa.brush(1, 0.02F * a).erode(0.10F).alpha(0.75F + 0.25F * Mth.sin(a * 0.35F)), 0.62F, 0.62F);
                }
            }
        }

        /** 渦を巻く巻物。下から立ちのぼり、放ち終わると巻き戻る。一人称では目の高さをあける */
        private void maki(FxDraw d, float a, float p, Vec3 f, boolean fp) {
            float nobi = CoreCurve.smooth((a - NAGERU + 1) / 10F) * (1 - CoreCurve.smooth((a - SASARI + 12) / 9F));
            if (nobi <= 0.01F) return;
            Vec3 o = me.getPosition(p);
            float hiraki = fp ? 1.7F : 1, mawari = a * 0.13F;
            int n = 12;
            for (int j = 0; j < n; j++) {
                float s0 = j / (float) n;
                if (s0 >= nobi) break;
                if (fp && s0 > 0.22F && s0 < 0.72F) continue;
                d.at(o).litFrom(o.add(2, 5, 1)).cloth(obi, 2, 12, (u, v, q) -> {
                    float s = Math.min(nobi, s0 + v / n), an = s * 3.1F * Mth.TWO_PI - mawari, r = (1.05F + 0.55F * s * s + 0.05F * Mth.sin(s * 40 - a * 0.5F)) * hiraki, y = 0.10F + 3.5F * (float) Math.pow(s, 1.15) + 0.10F * Mth.sin(s * 23 + a * 0.3F);
                    float w = (u - 0.5F) * OBI, kata = 0.35F * Mth.sin(s * 17 + a * 0.2F);
                    q.set(Mth.cos(an) * (r + w * kata), y - w * (1 - 0.4F * Math.abs(kata)), Mth.sin(an) * (r + w * kata));
                });
            }
        }

        // -------------------------------------------------------- 抜いた武具の大技

        void nuku(FxContext n, int i) {
            if (i < 0 || i >= KAZU || saki[i] == null || nuita[i] >= 0) return;
            nuita[i] = t;
            int s = i % SHU;
            Vec3 f = n.dir.multiply(1, 0, 1).normalize(), kara = saki[i], w = new Vec3(-f.z, 0, f.x);
            sasatta(i);
            FxPose te = new FxPose();
            FxModel k = new FxModel("item/" + NA[s]);
            FxStyle h = k.plain();
            Vec3 dir = muki[i];
            n.draw(24, (d, u, a) -> {
                float er = CoreCurve.smooth((a - 17) / 6F);
                if (a < 2.5F) { // 手に吸いつくまで
                    float q = CoreCurve.smooth(a / 2.5F);
                    Vec3 z = kara.lerp(me.getPosition(d.partial()).add(0, 1.0, 0).add(f.scale(0.4)), q);
                    d.at(z).litFrom(z.add(0, 3, 0)).face(dir).move(0, 0, -SAKI[s] * OO[s] * (1 - q)).rotX(TAOSU[s]);
                    k.draw(d, OO[s], h.erode(0));
                    return;
                }
                // 手の場所だけを借りて、向きは技の形から決める
                Vec3 m = katati(s, a);
                float hiku = s == 1 ? 0 : -90 * CoreCurve.smooth((a - 3) / 3F) * (s == 2 ? 0 : 1);
                if (!FxAnchor.bone(me, "hand_r").resolve(d.partial(), te)) return;
                if (te.view) d.anchor(te.set(true, te.x, te.y, te.z)).face(new Vec3(m.x, m.y, -m.z)).rotZ(-hiku);
                else {
                    Vec3 g = mae(d.partial());
                    d.at(te.pos()).litFrom(te.pos().add(0, 3, 0)).face(new Vec3(-g.z, 0, g.x).scale(m.x).add(g.scale(m.z)).add(0, m.y, 0).normalize()).rotZ(hiku);
                }
                k.draw(d, OO[s] * 0.92F, h.erode(er));
            });
            n.after(ATE, () -> waza(n, s, f, w));
            n.after(18, () -> n.emit("ink_splash_" + (1 + t % 4)).ramp(SUMI).heat(0.3F).matte().at(me.position().add(0, 1.1, 0).add(f.scale(0.9))).sphere(0.6F).outward().speed(0.04F, 0.14F).drag(0.88F).life(8, 16).size(0.05F, 0.13F).playSpeed().randomStart().rotation(0, 360).burst(14));
        }

        /** 抜いてから a tick 目の、得物の先の向き（右・上・前） */
        private static Vec3 katati(int s, float a) {
            float k = CoreCurve.smooth((a - 2.5F) / 3.5F), z;
            if (s == 1) return new Vec3(0.30 * (1 - k), Mth.lerp(k, -0.9F, 0.02F), Mth.lerp(k, 0.4F, 1)).normalize();
            if (s == 2) {
                z = a < 6 ? Mth.lerp(k, -60, 142) : Mth.lerp(CoreCurve.in(CoreCurve.clamp((a - 6) / 3F)), 142, -34);
                z += a > 9 ? 9 * CoreCurve.smooth((a - 9) / 4F) : 0;
                return new Vec3(0.05, Mth.sin(z * Mth.DEG_TO_RAD), Mth.cos(z * Mth.DEG_TO_RAD)).normalize();
            }
            z = a < 6 ? Mth.lerp(k, 30, -128) : Mth.lerp(CoreCurve.smooth((a - 6) / 5F), -128, 118);
            float u = a < 6 ? Mth.lerp(k, -0.95F, 0.30F) : Mth.lerp(CoreCurve.smooth((a - 6) / 7F), 0.30F, -0.22F);
            return new Vec3(Mth.sin(z * Mth.DEG_TO_RAD), u, Mth.cos(z * Mth.DEG_TO_RAD)).normalize();
        }

        private void waza(FxContext n, int s, Vec3 f, Vec3 w) {
            Vec3 o = me.position().add(0, 1.05, 0);
            FxStyle fude = FxStyle.sprite("setsu_tachi").ramp(SUMI).heat(1.25F).glow(0).bloom(0).lit(0.6F).soft(0.05F).edgeSoft(0.12F), sen = FxStyle.strip().ramp(KIN).heat(1.2F).glow(0.8F).bloom(0.7F).lit(0).soft(0);
            FxScreen.shake(s == 2 ? 0.9F : 0.5F, s == 2 ? 11 : 7, o, 22);
            if (s == 1) { // 槍: 墨の一線が八間を貫く
                n.draw(11, (d, u, a) -> {
                    float k = CoreCurve.out(CoreCurve.clamp((a + 0.8F) / 2.4F)), g = CoreCurve.clamp((a - 4) / 6F);
                    for (int j = 0; j < 3; j++) {
                        FxPath m = new FxPath();
                        float y = j == 0 ? 0 : (j * 2 - 3) * 0.20F;
                        for (int q = 0; q <= 14; q++) {
                            float z = q / 14F;
                            m.add(o.add(f.scale(0.6 + (j == 0 ? 9 : 7) * k * z)).add(0, y * (1 - z), 0).add(w.scale(y * 0.6 * (1 - z))), (j == 0 ? 0.42F : 0.16F) * Mth.sin(Mth.PI * Math.min(1, 0.12F + z * 0.88F)) * (1 - 0.4F * u));
                        }
                        d.ribbon(suji.erode(g).alpha(1), m);
                    }
                    if (a < 6) for (int j = 0; j < 3; j++) d.at(o.add(f.scale((2.4 + 2.4 * j) * k))).face(f).quad(wa.brush(1, 0.3F * j).erode(0.1F + 0.9F * a / 6), 0.5F + 0.5F * a / 6 + 0.12F * j, 0.5F + 0.5F * a / 6 + 0.12F * j);
                });
                n.emit("dust_kick").ramp(TIRI).matte().soft(0.5F).at(me.position().add(0, 0.12, 0)).line(me.position().add(f.scale(7)).add(0, 0.12, 0), 0.2F).dir(f.add(0, 0.2, 0), 30).speed(0.06F, 0.16F).drag(0.87F).life(9, 16).size(0.22F, 0.48F).burst(16);
                return;
            }
            if (s == 2) { // 斧: 地面を割る
                Vec3 g = me.position().add(f.scale(2.4));
                double y = Targets.groundY(c.level, g.x, g.y + 1, g.z, 1, 4);
                Vec3 at = new Vec3(g.x, Double.isNaN(y) ? g.y : y, g.z);
                n.draw(7, (d, u, a) -> d.at(o.add(0, 0.35, 0)).face(f).rotZ(90).slash(fude.erode(u * u), 0.7F, 3.0F, -120, Mth.lerp(CoreCurve.out((a + 1) / 2F), -120, 28)));
                n.draw(12, (d, u, a) -> {
                    d.at(at.add(0, 0.06, 0)).floor(wa.brush(1, 0.2F).erode(0.06F + 0.94F * u), 0.8F + 3.0F * CoreCurve.out(u), 0.8F + 3.0F * CoreCurve.out(u));
                    for (int j = 0; j < 7; j++) { // 墨のひびが走る
                        float an = j * 0.9F - 2.7F + 0.3F * hash(j + seed), l = (1.8F + 1.6F * hash(j * 3 + seed)) * CoreCurve.out(CoreCurve.clamp(a / 3F));
                        FxPath m = new FxPath();
                        Vec3 z = f.yRot(an * 0.8F);
                        for (int q = 0; q <= 6; q++) m.add(at.add(z.scale(l * q / 6F)).add(new Vec3(-z.z, 0, z.x).scale(0.16 * (hash(j * 11 + q) - 0.5) * q / 2F)).add(0, 0.05, 0), 0.13F * (1 - q / 6F) + 0.01F);
                        d.ribbon(suji.erode(CoreCurve.smooth((a - 6) / 6F)), m);
                    }
                });
                BlockState b = FxDebris.below(c.level, at.add(0, 0.3, 0));
                if (b != null) FxDebris.burst(c.level, b, at.add(0, 0.2, 0), new Vec3(0, 1, 0), 0.9F, 0.42F, 26, 0.22F, c.random);
                n.emit("dust_kick").ramp(TIRI).matte().soft(0.5F).at(at.add(0, 0.12, 0)).ring(0.6F, 0.4F).outward().speed(0.12F, 0.30F).drag(0.86F).life(11, 21).size(0.36F, 0.8F).burst(24);
                return;
            }
            // 刀・鎌・薙刀・大太刀: 横一文字の墨の太刀筋。薙刀は一回り
            float soto = s == 0 ? 4.4F : s == 5 ? 6.0F : s == 4 ? 4.8F : 5.4F, kara = s == 4 ? -200 : -96, made = s == 4 ? 190 : 104, roll = s == 0 ? -7 : s == 5 ? 5 : 0;
            int life = s == 5 ? 13 : 10;
            n.draw(life, (d, u, a) -> {
                float run = CoreCurve.out((a + 0.9F) / (s == 4 ? 3.4F : 2.4F)), an = Mth.lerp(run, kara, made), g = CoreCurve.clamp((a - 3) / (life - 3.5F));
                d.at(o).face(f).rotZ(roll).slash(fude.erode(g * g * 0.98F), soto * 0.34F, soto, kara, an);
                if (a < 5) d.at(o).face(f).rotZ(roll).slash(sen.alpha((1 - a / 5) * (1 - a / 5)), soto - 0.09F, soto + 0.07F, Mth.lerp(CoreCurve.clamp(a / 5), kara, made), an);
                if (s == 3 && a > 2) for (int j = 0; j < 7; j++) { // 鎌: 引き寄せる筋
                    FxPath m = new FxPath();
                    Vec3 z = f.yRot((j - 3) * 0.28F);
                    float q0 = 1 - CoreCurve.smooth((a - 2) / 6F);
                    for (int q = 0; q <= 6; q++) m.add(o.add(z.scale(1.2 + 6 * Mth.clamp(q0 + 0.3F * q / 6F, 0, 1))), 0.05F * Mth.sin(Mth.PI * q / 6F) + 0.003F);
                    d.ribbon(suji.erode(g), m);
                }
            });
            n.emit("ink_splash_" + (1 + t % 4)).ramp(SUMI).heat(0.3F).matte().at(o.add(f.scale(soto * 0.7))).sphere(1.3F).dir(w.scale(s == 3 ? 0 : 1).add(f.scale(s == 3 ? -1 : 0.4)), 34).speed(0.10F, 0.32F).gravity(0.015F).drag(0.92F).life(9, 18).size(0.05F, 0.14F).playSpeed().randomStart().rotation(0, 360).burst(14);
            n.emit("dust_kick").ramp(TIRI).matte().soft(0.5F).at(me.position().add(0, 0.12, 0)).ring(1.4F, 0.5F).outward().speed(0.06F, 0.16F).drag(0.86F).life(8, 15).size(0.22F, 0.46F).alpha(0.8F, Curve.BELL).burst(12);
        }
    }
}
