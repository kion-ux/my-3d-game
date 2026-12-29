package dev.kiso.ninkai.client.jutsu.teiban;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxCapture;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.model.NkClock;
import dev.kiso.ninkai.jutsu.JutsuRank;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import static dev.kiso.ninkai.jutsu.pack.teiban.Bakusajin.*;

/**
 * 題: 一字書けば、鉄が目を覚ます。
 * 流れ: 外の輪が一筆で走り、八つの点を結ぶ星、輪に沿った三十二字、真ん中に大きく「縛」(〜9) → 点が墨の穴になり、八本の鎖が鎌首をもたげて躍り出る(10〜15) →
 *   一瞬止まって、敵めがけて一斉に落ち、体に巻きつく(19) → ぐっ、ぐっ、と二度引かれて真ん中へ束ねられる(23・31)。鎖は張りつめ、引くたび字が朱に灼ける →
 *   締め上げれば天へ吊って叩き落とす。終わりは鎖も字も墨に戻ってほどける。
 * 見せ場: 鎌首をもたげた八本が、いっせいに落ちる所。
 */
public final class BakusajinFx {
    private static final Map<Integer, Jin> IMA = new HashMap<>();
    private static final FxRamp SUMI = FxRamp.stops(0F, 0x050408, 0.5F, 0x17131C, 1F, 0x4A444E), SHU = FxRamp.stops(0F, 0x4A0806, 0.4F, 0xB8281A, 0.75F, 0xFF7A48, 1F, 0xFFE0B8),
        TIRI = FxRamp.stops(0F, 0x4A3C30, 0.4F, 0x8E7A62, 0.75F, 0xD0BC9A, 1F, 0xFFF6E0), HI = FxRamp.stops(0F, 0x5A1C06, 0.4F, 0xE07018, 0.75F, 0xFFD070, 1F, 0xFFFBE8);
    /** 輪の大きさ（16px が何ブロックか）と、輪と輪の間 */
    private static final float OO = 0.62F, MA = 0.41F;
    private static final int HON = 8;

    private BakusajinFx() {}

    public static void register() {
        FxRegistry.register("fuuin/bakusajin/jin", c -> {
            int id = c.entity() == null ? -1 : c.entity().getId();
            Jin was = IMA.get(id);
            if (was != null) was.toku();
            Jin j = new Jin(c, id);
            IMA.put(id, j);
            FxEngine.add(j);
        });
        FxRegistry.register("fuuin/bakusajin/karamu", c -> {
            Jin j = c.entity() == null ? null : IMA.get(c.entity().getId());
            if (j != null) j.karamu(c);
        });
        FxRegistry.register("fuuin/bakusajin/simeru", c -> {
            Jin j = c.entity() == null ? null : IMA.get(c.entity().getId());
            if (j != null) j.simeta = j.t;
        });
        FxRegistry.register("fuuin/bakusajin/toku", c -> {
            Jin j = c.entity() == null ? null : IMA.get(c.entity().getId());
            if (j != null) j.toku();
        });
    }

    private static float hash(int n) {
        float x = Mth.sin(n * 12.9898F) * 43758.547F;
        return x - Mth.floor(x);
    }

    private static final class Jin extends FxNode {
        final FxContext c;
        final int nusi;
        final Vec3 at, f;
        final float yaw;
        final FxModel wa = new FxModel("jutsu/kusari_wa"), kasira = new FxModel("jutsu/kusari_kasira");
        final FxCapture waKata = new FxCapture(), kasiraKata = new FxCapture();
        final FxStyle tetu = wa.plain(), sk = kasira.plain(), soto = ji("baku_soto"), uti = ji("baku_uti"), naka = ji("baku_ji"), sotoS = shu("baku_soto"), utiS = shu("baku_uti"), nakaS = shu("baku_ji"),
            ana = FxStyle.sprite("ink_blot").ramp(SUMI).heat(0.6F).glow(0).bloom(0).lit(1).frameAt(0.99F);
        final List<LivingEntity> hito = new ArrayList<>();
        final List<Boolean> oo = new ArrayList<>();
        /** 鎖の道（根元から先へ）と、その長さ */
        final double[][] michi = new double[32][3];
        final double[] nagasa = new double[32];
        int kazu;
        boolean kata, maita;
        int t, simeta = -1, toketa = -1;
        /** 引いた時の灼け */
        float yake;

        Jin(FxContext c, int nusi) {
            super(-1);
            this.c = c;
            this.nusi = nusi;
            at = c.pos;
            f = c.dir.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : c.dir;
            yaw = (float) (Mth.atan2(-f.x, f.z) * Mth.RAD_TO_DEG);
            if (c.mine() && c.entity() instanceof LivingEntity me) CutList.of(me, JutsuRank.B).gaze(DERU, KARAMU - DERU + 2, () -> at.add(0, 2.4, 0), 0.5F).gaze(HIKU - 1, 10, () -> at.add(0, 1.0, 0), 0.45F, 0, 1).play();
        }

        private static FxStyle ji(String n) {
            return FxStyle.sprite(n).ramp(SUMI).glow(0).bloom(0).lit(1);
        }

        private static FxStyle shu(String n) {
            return FxStyle.sprite(n).ramp(SHU).heat(1.9F).glow(0.7F).bloom(0.5F).lit(0);
        }

        void karamu(FxContext k) {
            maita = true;
            for (int i = 0; i < k.param(0, 0); i++) {
                int id = Math.round(k.param(1 + i, 0));
                hito.add(c.level.getEntity(Math.abs(id)) instanceof LivingEntity e ? e : null);
                oo.add(id < 0);
            }
            FxScreen.shake(0.6F, 8, at, 28);
        }

        void toku() {
            if (toketa < 0) toketa = t;
        }

        /** i 本目の鎖の穴 */
        Vec3 ne(int i) {
            float a = (22.5F + 45 * i) * Mth.DEG_TO_RAD;
            return at.add(Mth.cos(a) * ANA, 0.02, Mth.sin(a) * ANA);
        }

        @Override
        protected void tick() {
            t++;
            yake *= 0.84F;
            if (toketa < 0 && t > TOKERU + 12) toku();
            if (toketa >= 0 && t > toketa + 26) {
                kill();
                IMA.remove(nusi, this);
                return;
            }
            if (t < KAKU) { // 筆の穂先から墨が跳ねる
                float a = (-90 + 360 * t / (KAKU * 0.6F)) * Mth.DEG_TO_RAD;
                c.emit("ink_splash_" + (1 + t % 4)).ramp(SUMI).matte().at(at.add(Mth.cos(a) * HAN * 0.95, 0.15, Mth.sin(a) * HAN * 0.95)).sphere(0.25F).dir(new Vec3(-Mth.sin(a), 0.8, Mth.cos(a)), 40).speed(0.08F, 0.22F).gravity(0.03F).drag(0.94F).life(8, 15).size(0.06F, 0.16F).playSpeed().randomStart().rotation(0, 360).burst(6);
            }
            if (t == KAKU) {
                yake = 0.8F;
                FxScreen.shake(0.35F, 6, at, 24);
                c.emit("dust_kick").ramp(TIRI).matte().soft(0.5F).at(at.add(0, 0.12, 0)).ring(HAN * 0.95F, 0.3F).outward().speed(0.05F, 0.14F).drag(0.87F).life(9, 16).size(0.24F, 0.5F).alpha(0.8F, Curve.BELL).burst(26);
            }
            for (int i = 0; i < HON; i++) if (t == DERU + i / 3) {
                Vec3 p = ne(i);
                c.emit("ink_splash_" + (1 + i % 4)).ramp(SUMI).matte().at(p.add(0, 0.2, 0)).ring(0.3F, 0.15F).dir(new Vec3(0, 1, 0), 30).speed(0.12F, 0.34F).gravity(0.035F).drag(0.95F).life(11, 20).size(0.08F, 0.22F).playSpeed().randomStart().rotation(0, 360).burst(10);
                BlockState b = FxDebris.below(c.level, p.add(0, 0.3, 0));
                if (b != null) FxDebris.burst(c.level, b, p.add(0, 0.1, 0), new Vec3(0, 1, 0), 0.6F, 0.30F, 6, 0.12F, c.random);
                if (i % 3 == 0) FxScreen.shake(0.35F, 5, at, 26);
            }
            if (t == HIKU || t == HIKU2) {
                yake = 1;
                FxScreen.shake(t == HIKU ? 0.6F : 0.75F, 8, at, 28);
                for (int i = 0; i < HON; i++) hibana(ne(i).add(0, 0.25, 0), 4);
                for (LivingEntity e : hito) if (e != null && !e.isRemoved()) {
                    hibana(e.position().add(0, e.getBbHeight() * 0.55, 0), 9);
                    c.emit("dust_kick").ramp(TIRI).matte().soft(0.5F).at(e.position().add(0, 0.12, 0)).ring(0.3F, 0.2F).outward().speed(0.06F, 0.16F).drag(0.87F).life(9, 16).size(0.22F, 0.46F).burst(8);
                }
            }
            if (maita && toketa < 0 && simeta < 0 && t > HIKU2 && (t - HIKU2) % 22 == 0) yake = Math.max(yake, 0.55F);
            int s = simeta < 0 ? -1 : t - simeta;
            if (s == 2) {
                yake = 1;
                FxScreen.shake(0.6F, 7, at, 28);
            }
            if (s == OTOSU) otosu();
            if (toketa >= 0 && t == toketa + 1) for (int i = 0; i < HON; i++) { // 鎖が墨にほどける
                Vec3 p = ne(i), q = saki(i, 1);
                c.emit("ink_splash_" + (1 + i % 4)).ramp(SUMI).matte().at(p.add(0, 0.3, 0)).line(q, 0.12F).outward().speed(0.02F, 0.08F).gravity(0.02F).drag(0.94F).life(10, 22).size(0.06F, 0.17F).playSpeed().randomStart().rotation(0, 360).burst(14);
            }
        }

        private void hibana(Vec3 p, int n) {
            c.emit(FxStyle.spark()).ramp(HI).glow(0.7F).bloom(0.6F).at(p).sphere(0.25F).outward().speed(0.10F, 0.30F).gravity(0.03F).drag(0.92F).life(5, 12).size(0.02F, 0.045F).streak(0.5F).burst(n);
        }

        private void otosu() {
            FxScreen.shake(1.0F, 13, at, 34);
            yake = 1;
            BlockState b = FxDebris.below(c.level, at.add(0, 0.3, 0));
            if (b != null) FxDebris.burst(c.level, b, at.add(0, 0.2, 0), new Vec3(0, 1, 0), 1.0F, 0.42F, 28, 0.24F, c.random);
            c.emit("dust_kick").ramp(TIRI).matte().soft(0.5F).at(at.add(0, 0.12, 0)).ring(0.8F, 0.5F).outward().speed(0.14F, 0.32F).drag(0.87F).life(12, 22).size(0.4F, 0.85F).burst(28);
            FxStyle r = FxStyle.brushRing(0.90F, 0.03F).ramp(SUMI).glow(0).bloom(0).lit(0.8F).soft(0.2F);
            c.draw(10, (d, u, a) -> d.at(at.add(0, 0.09, 0)).floor(r.brush(1, 0.2F).erode(0.05F + 0.95F * u), 1 + 4.6F * CoreCurve.out(u), 1 + 4.6F * CoreCurve.out(u)));
            c.draw(7, (d, u, a) -> d.warpRing(at.add(0, 0.7, 0), 7, u, 0.2F, 0.7F * (1 - u)));
        }

        // -------------------------------------------------------- 描く

        @Override
        protected void render(FxDraw d, float age) {
            float p = d.partial(), a = t + p - 1, kie = toketa < 0 ? 0 : CoreCurve.smooth((a - toketa - 3) / 20F);
            siki(d, a, kie);
            if (a < DERU || toketa >= 0 && a > toketa + 6) return;
            if (!kata) { // 輪の形は一度だけ採る
                Matrix4f m = new Matrix4f().rotationY(Mth.PI).scale(1 / 16F);
                wa.body.update(NkClock.now(), at, new Matrix4f(), 0);
                waKata.shape(wa.body, m);
                kasira.body.update(NkClock.now(), at, new Matrix4f(), 0);
                kasiraKata.shape(kasira.body, m);
                kata = true;
            }
            float er = toketa < 0 ? 0 : CoreCurve.clamp((a - toketa) / 6F);
            tetu.erode(er);
            sk.erode(er);
            for (int i = 0; i < HON; i++) kusari(d, i, a, p);
        }

        /** 地面の式 */
        private void siki(FxDraw d, float a, float kie) {
            float k0 = CoreCurve.clamp((a - 0.2F) / 6.6F), k1 = CoreCurve.clamp((a - 1.8F) / 5.8F), k2 = CoreCurve.clamp((a - 5.2F) / 3.8F), mawari = 0.55F * Math.max(0, a - KAKU), y = Math.max(yake - 0.05F, 0);
            float e0 = Math.max(1 - k0, kie), e1 = Math.max(1 - k1, kie), e2 = Math.max(1 - k2, kie);
            if (e0 < 1) d.decal(soto.erode(e0), at, HAN * 1.05F, mawari, 1.2F);
            if (e1 < 1) d.decal(uti.erode(e1), at, ANA / 0.93F, 0, 1.2F);
            if (e2 < 1) d.decal(naka.erode(e2), at, 2.05F, 180 - yaw, 1.2F);
            if (y > 0.02F && kie < 0.5F) {
                d.decal(sotoS.erode(e0).alpha(y), at, HAN * 1.05F, mawari, 1.2F);
                d.decal(utiS.erode(e1).alpha(y), at, ANA / 0.93F, 0, 1.2F);
                d.decal(nakaS.erode(e2).alpha(y), at, 2.05F, 180 - yaw, 1.2F);
                d.light(at.add(0, 0.6, 0), 7, 0xE05030, 0.8F * y);
            }
            if (a > DERU - 1) for (int i = 0; i < HON; i++) { // 穴
                float q = CoreCurve.back(CoreCurve.clamp((a - DERU + 1 - i / 3) / 3F));
                d.decal(ana.erode(kie), ne(i), 0.62F * q, 40 * i, 0.8F);
            }
        }

        private Vec3 mato(int i, float p) {
            if (hito.isEmpty()) return at.add(0, 0.25, 0);
            LivingEntity e = hito.get(i % hito.size());
            if (e == null || e.isRemoved()) return at.add(0, 0.2, 0);
            int g = i / hito.size();
            return e.getPosition(p).add(0, e.getBbHeight() * (g % 3 == 0 ? 0.62 : g % 3 == 1 ? 0.40 : 0.80), 0);
        }

        /** 鎌首をもたげた時の先 */
        private Vec3 ue(int i, float a) {
            float k = CoreCurve.out((a - DERU - i / 3) / 5.5F), h1 = hash(i * 3 + 1), an = (22.5F + 45 * i) * Mth.DEG_TO_RAD;
            Vec3 so = new Vec3(Mth.cos(an), 0, Mth.sin(an)), yo = new Vec3(-so.z, 0, so.x);
            return ne(i).add(0, (4.2 + 1.5 * h1) * k, 0).add(so.scale(0.9 * k * (1 - 0.5 * k))).add(yo.scale(0.55 * k * Mth.sin(a * 0.42F + i * 1.7F)));
        }

        /** 先の今の場所 */
        private Vec3 saki(int i, float p) {
            float a = t + p - 1, v = CoreCurve.clamp((a - KARAMU + 3.2F - 0.12F * i) / 3.2F);
            return v <= 0 ? ue(i, a) : ue(i, KARAMU - 3).lerp(mato(i, p), v * v);
        }

        private void ten(double x, double y, double z) {
            if (kazu >= michi.length) return;
            michi[kazu][0] = x;
            michi[kazu][1] = Math.max(y, at.y - 0.6);
            michi[kazu][2] = z;
            nagasa[kazu] = kazu == 0 ? 0 : nagasa[kazu - 1] + Math.sqrt(Mth.square(x - michi[kazu - 1][0]) + Mth.square(michi[kazu][1] - michi[kazu - 1][1]) + Mth.square(z - michi[kazu - 1][2]));
            kazu++;
        }

        private void kusari(FxDraw d, int i, float a, float p) {
            float u = a - DERU - i / 3;
            if (u <= 0) return;
            Vec3 o = ne(i).add(0, -0.45, 0), s = saki(i, p);
            float v = CoreCurve.clamp((a - KARAMU + 3.2F - 0.12F * i) / 3.2F), haru = v < 1 ? 0 : Math.max(CoreCurve.smooth((a - HIKU + 1) / 2F) * 0.80F, CoreCurve.smooth((a - HIKU2 + 1) / 2F)), furue = yake * (v >= 1 ? 0.09F : 0.02F);
            // 根元から先への弧
            Vec3 ue = ue(i, Math.min(a, KARAMU - 3)), m = v <= 0 ? o.add(0, (s.y - o.y) * 0.75, 0) : ue.add(0, 1.2 * (1 - v), 0).lerp(o.lerp(s, 0.5).add(0, 1.05 * (1 - haru) + 0.05, 0), v);
            Vec3 yo = new Vec3(-(s.z - o.z), 0, s.x - o.x).normalize();
            kazu = 0;
            int n = 14;
            for (int j = 0; j <= n; j++) {
                float k = j / (float) n, w = Mth.sin(k * Mth.PI) * (furue * Mth.sin(a * 3.9F + k * 11 + i) + (v <= 0 ? 0.30F * Mth.sin(k * 7 - a * 0.7F + i * 2) : 0));
                double q0 = (1 - k) * (1 - k), q1 = 2 * k * (1 - k), q2 = k * k;
                ten(o.x * q0 + m.x * q1 + s.x * q2 + yo.x * w, o.y * q0 + m.y * q1 + s.y * q2 + w * 0.6, o.z * q0 + m.z * q1 + s.z * q2 + yo.z * w);
            }
            // 体への巻きつき
            LivingEntity e = hito.isEmpty() ? null : hito.get(i % hito.size());
            boolean maku = v >= 1 && maita && e != null && !e.isRemoved();
            if (maku) {
                float sime = CoreCurve.back(CoreCurve.clamp((a - KARAMU) / 3F)), r = (e.getBbWidth() * 0.60F + 0.17F) * (1.5F - 0.5F * sime) * (1 - 0.06F * yake), kaisi = (float) Mth.atan2(o.z - s.z, o.x - s.x), muki = i % 2 == 0 ? 1 : -1, all = 1.35F * sime;
                Vec3 z = e.getPosition(p);
                float h = (float) (s.y - z.y);
                for (int j = 0; j <= 13; j++) {
                    float k = j / 13F, an = kaisi + muki * k * all * Mth.TWO_PI;
                    ten(z.x + Mth.cos(an) * r, z.y + h + (0.16F * muki - 0.30F * k) * 1.0F, z.z + Mth.sin(an) * r);
                }
            }
            // 先から根元へ、輪を並べる。先が進むほど、穴から新しい輪が出てくる
            double all = nagasa[kazu - 1], now = all - 0.30;
            d.at(s).litFrom(s.add(0, 1.2, 0));
            int k = kazu - 2;
            Vec3 head = tenOf(kazu - 1), mae = tenOf(kazu - 2);
            d.push().at(head).face(maku ? head.subtract(mae).normalize().add(0, -0.7, 0).normalize() : head.subtract(mae).normalize()).scale(0.72F);
            d.captured(sk, kasiraKata);
            d.pop();
            for (int j = 0; now > 0 && j < 44; j++, now -= MA) {
                while (k > 0 && nagasa[k] > now) k--;
                double w = (now - nagasa[k]) / Math.max(1.0E-5, nagasa[k + 1] - nagasa[k]);
                double[] x = michi[k], y = michi[k + 1];
                Vec3 q = new Vec3(Mth.lerp(w, x[0], y[0]), Mth.lerp(w, x[1], y[1]), Mth.lerp(w, x[2], y[2]));
                if (q.y < at.y - 0.35) continue;
                d.push().at(q).face(new Vec3(y[0] - x[0], y[1] - x[1], y[2] - x[2])).rotZ(j % 2 * 90 + 18).scale(OO);
                d.captured(tetu, waKata);
                d.pop();
            }
        }

        private Vec3 tenOf(int i) {
            return new Vec3(michi[i][0], michi[i][1], michi[i][2]);
        }
    }
}
