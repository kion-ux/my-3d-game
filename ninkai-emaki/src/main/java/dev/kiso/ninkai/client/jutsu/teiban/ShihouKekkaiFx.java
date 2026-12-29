package dev.kiso.ninkai.client.jutsu.teiban;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxCapture;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.model.NkClock;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import static dev.kiso.ninkai.jutsu.pack.teiban.ShihouKekkai.*;

/**
 * 題: 縄を一本張れば、そこから先は別の国。
 * 流れ: 柏手とともに足もとへ四角い式が角から書かれていく → 四隅の土を割って丹塗りの柱が一本ずつ突き上がる → 注連縄が柱から柱へ投げ渡され、紙垂がひるがえる →
 *   輪が閉じると縄がぴんと張り、天井の鈴が鳴り、縄から麻の葉の壁がさっと降りる → 触れた所から波紋が広がり、葉の模様が灯る → 守り切ると壁の葉がいっせいに外れて外へ散る。
 * 見せ場: 縄が一周して閉じ、四面の壁が同時に降りる所。
 */
public final class ShihouKekkaiFx {
    private static final Map<Integer, Jin> IMA = new HashMap<>();
    private static final FxRamp SUMI = FxRamp.stops(0F, 0x050408, 0.5F, 0x17131C, 1F, 0x4A444E), SHU = FxRamp.stops(0F, 0x5A0A0A, 0.4F, 0xC8301C, 0.75F, 0xFF8A54, 1F, 0xFFE8C4), WASHI = FxRamp.stops(0F, 0x0A080A, 0.45F, 0x6E665C, 0.75F, 0xD8CEB8, 1F, 0xFFFAEC),
        WARA = FxRamp.stops(0F, 0x4A3414, 0.5F, 0xB08C48, 1F, 0xF2DE9E), TIRI = FxRamp.stops(0F, 0x4A3C30, 0.4F, 0x8E7A62, 0.75F, 0xD0BC9A, 1F, 0xFFF6E0), KIN = FxRamp.stops(0F, 0x6A3A08, 0.4F, 0xD89020, 0.75F, 0xFFDC80, 1F, 0xFFFBE8);
    /** 縄の高さ（柱の三巻き）/ 縄の一節の長さ / 落ちてくる縄と柱が消えるまで */
    private static final float NAWA_Y = 4.1F, FUSI = 0.60F;
    private static final int KIERU = 26, HAMON = 12;

    private ShihouKekkaiFx() {}

    public static void register() {
        FxRegistry.register("fuuin/shihou_kekkai/jin", c -> {
            int id = c.entity() == null ? -1 : c.entity().getId();
            Jin j = new Jin(c, id);
            Jin was = IMA.put(id, j);
            if (was != null && was.owatta < 0) was.owaru(true);
            FxEngine.add(j);
        });
        FxRegistry.register("fuuin/shihou_kekkai/ateru", c -> {
            Jin j = c.entity() == null ? null : IMA.get(c.entity().getId());
            if (j != null) j.ateru(c);
        });
        FxRegistry.register("fuuin/shihou_kekkai/hiraku", c -> {
            Jin j = c.entity() == null ? null : IMA.get(c.entity().getId());
            if (j != null) j.owaru(false);
        });
        FxRegistry.register("fuuin/shihou_kekkai/kowareru", c -> {
            Jin j = c.entity() == null ? null : IMA.get(c.entity().getId());
            if (j != null) j.owaru(true);
        });
    }

    private static final class Jin extends FxNode {
        final FxContext c;
        final int nusi;
        final Vec3 at, f, r;
        final float yaw;
        final FxGround tuti;
        final Vec3[] ne = new Vec3[4], soto = new Vec3[4];
        final FxModel hasira = new FxModel("jutsu/kekkai_hasira"), fusi = new FxModel("jutsu/nawa_fusi"), suzu = new FxModel("jutsu/kekkai_suzu");
        final FxCapture hasiraKata = new FxCapture(), fusiKata = new FxCapture(), suzuKata = new FxCapture();
        final FxStyle hs = hasira.plain(), fs = fusi.plain(), ss = suzu.plain(), siki = FxStyle.sprite("sihou_siki").ramp(SUMI).glow(0).bloom(0).lit(1), sikiS = FxStyle.sprite("sihou_siki").ramp(SHU).heat(1.8F).glow(0.7F).bloom(0.5F).lit(0),
            asa = FxStyle.sprite("sihou_asanoha").ramp(SHU).glow(0.42F).bloom(0.30F).lit(0).soft(0.15F), side = FxStyle.sprite("sihou_side").ramp(WASHI).matte(), huda = FxStyle.sprite("sihou_huda").ramp(WASHI).matte(), himo = FxStyle.sprite("hinawa_nawa").ramp(WARA).matte();
        /** 波紋: 当たった所と、その時と、強さ */
        final Vec3[] hp = new Vec3[HAMON];
        final float[] ht = new float[HAMON], hk = new float[HAMON];
        int hn, t, owatta = -1;
        boolean kata, kowareta;
        /** 鈴と紙垂の揺れ */
        float yure, yureV, kaze;

        Jin(FxContext c, int nusi) {
            super(-1);
            this.c = c;
            this.nusi = nusi;
            at = c.pos;
            f = c.dir.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : new Vec3(c.dir.x, 0, c.dir.z).normalize();
            r = new Vec3(-f.z, 0, f.x);
            yaw = (float) (Mth.atan2(-f.x, f.z) * Mth.RAD_TO_DEG);
            tuti = FxGround.around(c.level, at, H * 1.6F);
            soto[0] = f;
            soto[1] = r;
            soto[2] = f.scale(-1);
            soto[3] = r.scale(-1);
            for (int i = 0; i < 4; i++) {
                Vec3 p = at.add(r.scale(i == 0 || i == 3 ? -H : H)).add(f.scale(i < 2 ? H : -H));
                ne[i] = new Vec3(p.x, taira(p.x, p.z), p.z);
            }
        }

        /** 崖や壁に引っぱられすぎないように */
        private double taira(double x, double z) {
            return Mth.clamp(tuti.height(x, z), at.y - 1.6, at.y + 1.6);
        }

        void ateru(FxContext k) {
            hp[hn] = k.pos;
            ht[hn] = t;
            hk[hn] = k.param(0, 1);
            hn = (hn + 1) % HAMON;
            float p = k.param(0, 1);
            yureV += 5 * p;
            kaze = Math.max(kaze, 0.5F * p);
            Vec3 n = k.dir.lengthSqr() < 0.01 ? f : k.dir.normalize(), q = k.pos.add(n.scale(0.06));
            c.emit(FxStyle.spark()).ramp(KIN).glow(0.7F).bloom(0.6F).at(q).sphere(0.12F).dir(n, 65).speed(0.10F, 0.34F).gravity(0.03F).drag(0.91F).life(5, 12).size(0.02F, 0.05F).streak(0.5F).burst(Math.round(5 + 7 * p));
            c.emit("sihou_ha").ramp(SHU).glow(0.4F).bloom(0.3F).at(q).sphere(0.25F).dir(n, 60).speed(0.06F, 0.20F).gravity(0.012F).drag(0.92F).life(10, 20).size(0.10F, 0.24F).tumble().spin(-14, 14).rotation(0, 360).erode(u -> u * u).burst(Math.round(3 + 5 * p));
            FxStyle w = FxStyle.ring(0.86F, 0.06F).ramp(SHU).heat(1.6F).glow(0.6F).bloom(0.5F);
            float oo = 0.5F + 0.9F * p;
            c.draw(9, (d, u, a) -> d.at(q).face(n).quad(w.alpha(1 - u), oo * CoreCurve.out(u) + 0.1F, oo * CoreCurve.out(u) + 0.1F));
            c.draw(6, (d, u, a) -> d.light(q, 5, 0xFF8050, 0.9F * p * (1 - u)));
            if (p > 0.95F) FxScreen.shake(0.3F * p, 5, q, 22);
        }

        void owaru(boolean kowareta) {
            if (owatta >= 0) return;
            owatta = t;
            this.kowareta = kowareta;
            yureV += 9;
        }

        /** 終わりに柱が土へ沈んだ深さ */
        private static float sizumu(float o) {
            float k = CoreCurve.smooth((o - 9) / 13F);
            return o < 0 ? 0 : 6.2F * k * k;
        }

        /** 縄 i の、柱から柱へ u の所 */
        private Vec3 nawa(int i, float u, float a) {
            Vec3 p = ne[i], q = ne[(i + 1) % 4];
            float s = a - TATU - KAN * (i + 1), haru = CoreCurve.back(CoreCurve.clamp((a - KABE) / 4F)), sag = (0.55F - 0.36F * haru) * 4 * u * (1 - u), buru = a < KABE ? 0 : 0.07F * Mth.sin((a - KABE) * 2.6F) * (float) Math.exp(-(a - KABE) / 5) * Mth.sin(u * Mth.PI * 3);
            double x = Mth.lerp(u, p.x, q.x), y = Mth.lerp(u, p.y, q.y) + NAWA_Y - sag + buru, z = Mth.lerp(u, p.z, q.z);
            if (s < NAWA + 3) { // 投げ渡される弧
                float k = Mth.clamp(s / NAWA, 0, 1), yama = Mth.sin(u * Mth.PI) * (1 - CoreCurve.smooth(Math.max(0, s - NAWA + 1.5F) / 4.5F)) * 1.5F;
                y += yama * (0.4F + 0.6F * k);
                Vec3 n = soto[i];
                float neru = 0.35F * Mth.sin(u * 9 - a * 1.3F) * (1 - CoreCurve.clamp((s - 1) / 6F));
                x += n.x * neru;
                z += n.z * neru;
            }
            if (owatta >= 0) { // 真ん中で切れて、それぞれの柱へ垂れる
                float v = CoreCurve.clamp((a - owatta - 1) / 11F), d = Math.min(u, 1 - u);
                Vec3 h = u < 0.5F ? p : q;
                float l = d * 2 * H, an = Mth.HALF_PI * v * v * (1.1F - 0.1F * Mth.cos(v * 9));
                double tx = h.x + (Mth.lerp(u, p.x, q.x) - h.x) * Math.cos(an), tz = h.z + (Mth.lerp(u, p.z, q.z) - h.z) * Math.cos(an), ty = h.y + NAWA_Y - sizumu(a - owatta) - l * Math.sin(an);
                double by = taira(tx, tz) + 0.14;
                x = Mth.lerp(CoreCurve.clamp(v * 4), x, tx);
                y = Math.max(by, Mth.lerp(CoreCurve.clamp(v * 4), y, ty));
                z = Mth.lerp(CoreCurve.clamp(v * 4), z, tz);
            }
            return new Vec3(x, y, z);
        }

        @Override
        protected void tick() {
            t++;
            if (owatta < 0 && t > KABE + MOTU + 10) owaru(true);
            if (owatta >= 0 && t > owatta + KIERU) {
                kill();
                IMA.remove(nusi, this);
                return;
            }
            kaze *= 0.90F;
            yureV = yureV * 0.93F - yure * 0.16F;
            yure += yureV;
            if (t < 14) { // 筆の穂先
                float k = t / 14F * 4 % 1;
                int i = t * 4 / 14 % 4;
                Vec3 p = ne[i].lerp(ne[(i + 1) % 4], k);
                c.emit("ink_splash_" + (1 + t % 4)).ramp(SUMI).matte().at(p.add(0, 0.12, 0)).sphere(0.2F).dir(new Vec3(0, 1, 0), 50).speed(0.08F, 0.2F).gravity(0.03F).drag(0.94F).life(8, 15).size(0.06F, 0.15F).playSpeed().randomStart().rotation(0, 360).burst(5);
            }
            for (int i = 0; i < 4; i++) if (t == TATU + i * KAN + 1) {
                Vec3 p = ne[i];
                BlockState b = FxDebris.below(c.level, p.add(0, 0.3, 0));
                if (b != null) FxDebris.burst(c.level, b, p.add(0, 0.2, 0), new Vec3(0, 1, 0), 0.7F, 0.42F, 14, 0.20F, c.random);
                c.emit("dust_kick").ramp(TIRI).matte().soft(0.5F).at(p.add(0, 0.12, 0)).ring(0.5F, 0.3F).outward().speed(0.07F, 0.20F).lift(0.03F).drag(0.87F).life(11, 20).size(0.34F, 0.72F).alpha(0.9F, Curve.BELL).burst(14);
                FxScreen.shake(0.42F, 6, p, 26);
            }
            if (t == KABE) {
                yureV += 12;
                kaze = 1;
                FxScreen.shake(0.7F, 9, at, 32);
                for (int i = 0; i < 4; i++) c.emit(FxStyle.spark()).ramp(KIN).glow(0.6F).bloom(0.5F).at(nawa(i, 0.02F, t)).line(nawa(i, 0.98F, t), 0.12F).dir(new Vec3(0, -1, 0), 50).speed(0.05F, 0.22F).gravity(0.02F).drag(0.93F).life(8, 18).size(0.02F, 0.045F).streak(0.4F).burst(16);
            }
            if (t == KABE + ORIRU - 1) for (int i = 0; i < 4; i++) c.emit("dust_kick").ramp(TIRI).matte().soft(0.5F).at(ne[i].add(0, 0.1, 0)).line(ne[(i + 1) % 4].add(0, 0.1, 0), 0.15F).dir(soto[i], 30).speed(0.05F, 0.16F).drag(0.87F).life(10, 18).size(0.26F, 0.56F).alpha(0.8F, Curve.BELL).burst(14);
            if (owatta >= 0 && t == owatta + (kowareta ? 1 : 4)) tiru();
            if (owatta >= 0 && t == owatta + 13) for (int i = 0; i < 4; i++) c.emit("dust_kick").ramp(TIRI).matte().soft(0.5F).at(ne[i].add(0, 0.12, 0)).ring(0.5F, 0.3F).outward().speed(0.05F, 0.14F).drag(0.87F).life(10, 18).size(0.3F, 0.6F).alpha(0.8F, Curve.BELL).burst(9);
        }

        /** 壁の葉が外れる */
        private void tiru() {
            FxScreen.shake(kowareta ? 0.6F : 0.95F, 11, at, 34);
            for (int i = 0; i < 4; i++) for (int j = 0; j < 8; j++) for (int k = 0; k < 4; k++) {
                float u = (j + 0.5F) / 8;
                Vec3 p = ne[i].lerp(ne[(i + 1) % 4], u).add(soto[i].scale(kowareta ? 0 : 0.5)).add(0, 0.5 + k * 1.0, 0);
                var e = c.emit("sihou_ha").ramp(SHU).glow(0.5F).bloom(0.35F).at(p).sphere(0.45F).drag(kowareta ? 0.95F : 0.93F).size(0.22F, 0.52F).tumble().spin(-22, 22).rotation(0, 360).erode(k2 -> k2 * k2);
                if (kowareta) e.dir(soto[i].scale(-1).add(0, 0.4, 0), 70).speed(0.03F, 0.16F).gravity(0.035F).life(14, 28).burst(2);
                else e.dir(soto[i].add(0, 0.12, 0), 16).speed(0.34F, 0.92F).gravity(0.008F).life(10, 22).burst(3);
            }
            if (kowareta) return;
            FxStyle w = FxStyle.brushRing(0.90F, 0.03F).ramp(SHU).heat(1.4F).glow(0.5F).bloom(0.4F).soft(0.2F);
            c.draw(12, (d, u, a) -> d.at(at.add(0, 0.12, 0)).floor(w.brush(1, 0.2F).erode(0.15F + 0.85F * u), 1.15F * H + 5.5F * CoreCurve.out(u), 1.15F * H + 5.5F * CoreCurve.out(u)));
            c.draw(9, (d, u, a) -> d.warpRing(at.add(0, 1.6, 0), 2 * H + 8, 0.35F + 0.65F * u, 0.14F, 0.8F * (1 - u)));
        }

        // -------------------------------------------------------- 描く

        @Override
        protected void render(FxDraw d, float age) {
            float p = d.partial(), a = t + p - 1, o = owatta < 0 ? -1 : a - owatta;
            if (!kata) {
                Matrix4f m = new Matrix4f().rotationY(Mth.PI).scale(1 / 16F);
                hasira.body.update(NkClock.now(), at, new Matrix4f(), 0);
                hasiraKata.shape(hasira.body, m);
                fusi.body.update(NkClock.now(), at, new Matrix4f(), 0);
                fusiKata.shape(fusi.body, m);
                suzu.body.update(NkClock.now(), at, new Matrix4f(), 0);
                suzuKata.shape(suzu.body, m);
                kata = true;
            }
            // 地面の式
            float kaku = CoreCurve.clamp(a / 14F), kie = o < 0 ? 0 : CoreCurve.smooth((o - 4) / 16F), aka = a < KABE - 2 ? 0 : o >= 0 ? Math.max(0, 1 - Math.abs(o - 3) / 5) : 0.22F + 0.78F * (float) Math.exp(-(a - KABE) / 9);
            d.decal(siki.erode(Math.max(1 - kaku, kie)), at, H * 1.03F, 180 - yaw, 2.2F);
            if (aka > 0.02F) d.decal(sikiS.erode(Math.max(1 - kaku, kie)).alpha(Math.min(1, aka)), at, H * 1.03F, 180 - yaw, 2.2F);
            // 柱と札
            for (int i = 0; i < 4; i++) {
                float s = a - TATU - i * KAN;
                if (s <= 0) continue;
                float k = CoreCurve.back(CoreCurve.clamp(s / 3.4F)), y = -6.2F * (1 - k) - sizumu(o);
                Vec3 kado = new Vec3(ne[i].x - at.x, 0, ne[i].z - at.z).normalize(), h = ne[i].add(0, y, 0);
                d.push().at(h).litFrom(ne[i].add(0, 2, 0)).face(kado).rotY(22.5F).rotX(1.2F * Mth.sin(i * 2.4F)).rotZ(1.2F * Mth.cos(i * 1.7F));
                d.captured(hs, hasiraKata);
                d.pop();
                float hira = 4 + 9 * kaze * Mth.sin(a * 0.9F + i) + 2 * Mth.sin(a * 0.11F + i * 2);
                d.push().at(h.add(0, 3.05, 0).add(kado.scale(0.325))).litFrom(ne[i].add(0, 2, 0).add(kado)).face(kado).rotX(-Math.abs(hira)).move(0, -0.66, 0.02).quad(huda.frame(i), 0.27F, 0.72F).pop();
            }
            // 注連縄と紙垂
            for (int i = 0; i < 4; i++) {
                float s = a - TATU - KAN * (i + 1);
                if (s <= 0) continue;
                float todoku = Mth.clamp(s / NAWA, 0, 1), er = o < 0 ? 0 : CoreCurve.clamp((o - 14) / 9F);
                fs.erode(er);
                int n = Math.round(2 * H / FUSI);
                d.at(nawa(i, 0.5F, a)).litFrom(nawa(i, 0.5F, a).add(0, 0.3, 0));
                Vec3 mae = nawa(i, 0, a);
                for (int j = 0; j < n; j++) {
                    float u1 = (j + 1F) / n;
                    if (u1 > todoku + 0.5F / n) break;
                    Vec3 q = nawa(i, u1, a), v = q.subtract(mae);
                    float l = (float) v.length();
                    if (l > 0.02F && l < 1.4F) {
                        float huto = 1 + 0.34F * Mth.sin(u1 * Mth.PI); // 真ん中ほど太い
                        d.push().at(mae.lerp(q, 0.5)).face(v.scale(1 / l)).rotZ(j * 120).scale(huto, huto, l / (10 / 16F) * 1.03F);
                        d.captured(fs, fusiKata);
                        d.pop();
                    }
                    mae = q;
                }
                if (er < 1) for (int j = 0; j < 4; j++) {
                    float u = 0.14F + 0.24F * j;
                    if (u < todoku) siderareru(d, i, j, nawa(i, u, a), a, s - NAWA * u, er);
                }
            }
            if (a >= KABE - 1) suzuri(d, a, o);
            if (a >= KABE) {
                for (int i = 0; i < 4; i++) kabe(d, i, a, o);
                if (o < 0) d.light(at.add(0, 2.2, 0), 11, 0xE05838, 0.45F + 0.8F * (float) Math.exp(-(a - KABE) / 6));
            }
        }

        /** 紙垂が一枚 */
        private void siderareru(FxDraw d, int i, int j, Vec3 q, float a, float s, float er) {
            Vec3 n = soto[i], e = ne[(i + 1) % 4].subtract(ne[i]).multiply(1, 0, 1).normalize();
            float hw = 0.27F, nagasa = 1.30F * CoreCurve.back(CoreCurve.clamp(s / 3F)), hure = 0.10F * Mth.sin(a * 0.13F + i * 1.7F + j * 1.1F) + 0.75F * kaze * Mth.sin(a * 0.8F + j * 1.4F + i) + 0.9F * (float) Math.exp(-s / 5) * Mth.sin(s * 0.9F);
            d.at(q).litFrom(q.add(n.scale(0.5)));
            d.cloth(side.erode(er), 1, 8, (u, v, w) -> {
                float g = hure * v + 0.16F * hure * Mth.sin(v * 6 - a * 0.5F), y = -0.10F - nagasa * v * Mth.cos(Math.min(1.2F, Math.abs(g))), x = (u - 0.5F) * 2 * hw, z = 0.17F + nagasa * v * Mth.sin(g) + 0.05F * Mth.sin(v * 12.6F) * v;
                w.set((float) (e.x * x + n.x * z), y, (float) (e.z * x + n.z * z));
                w.heat = 0.92F + 0.5F * g;
            });
        }

        /** 四本の柱の頭から真ん中へ寄せた細縄と、吊られた鈴 */
        private void suzuri(FxDraw d, float a, float o) {
            float k = CoreCurve.back(CoreCurve.clamp((a - KABE + 1) / 4F)), er = o < 0 ? 0 : CoreCurve.clamp((o - 5) / 7F), oti = o < 0 ? 0 : 0.028F * o * o;
            if (er >= 1) return;
            Vec3 ten = at.add(0, TEN - 0.5 + 0.5 * k - oti, 0);
            for (int i = 0; i < 4; i++) {
                Vec3 h = ne[i].add(0, 4.62, 0);
                FxPath m = new FxPath();
                for (int j = 0; j <= 8; j++) {
                    float u = j / 8F;
                    m.add(h.lerp(ten, u).add(0, -0.45 * 4 * u * (1 - u) * (1.6 - 0.6 * k), 0), 0.055F);
                }
                d.tube(himo.erode(er), m, 5);
            }
            float th = yure * 2.2F;
            d.push().at(ten).litFrom(ten.add(0, -0.4, 0)).rotY(yaw).rotX(th).rotZ(th * 0.4F).scale(1.05F);
            d.captured(ss.erode(er), suzuKata);
            d.pop();
        }

        /** 麻の葉の壁と、その上に続く屋根 */
        private void kabe(FxDraw d, int i, float a, float o) {
            Vec3 p = ne[i], q = ne[(i + 1) % 4], n = soto[i], ten = at.add(0, TEN - 0.25, 0);
            float oriru = CoreCurve.clamp((a - KABE) / ORIRU) * 1.38F, moto = 0.51F + 0.05F * Mth.sin(a * 0.09F + i * 1.6F), heru, atui, hukureru = 0;
            if (o >= 0) {
                heru = kowareta ? CoreCurve.clamp((o - 1) / 4F) : CoreCurve.clamp((o - 3.5F) / 6F);
                atui = kowareta ? 1 - 0.6F * CoreCurve.clamp(o / 4F) : Math.min(1, o / 3);
                hukureru = kowareta ? 0 : o < 3.5F ? -0.35F * Mth.sin(o / 3.5F * Mth.PI) : 0.40F * (o - 3.5F) + 0.02F * (o - 3.5F) * (o - 3.5F);
                if (heru >= 1) return;
            } else {
                heru = 0;
                atui = 0;
            }
            float h0 = heru, h1 = atui, fuku = hukureru;
            int hits = 0;
            Vec3[] P = new Vec3[HAMON];
            float[] A = new float[HAMON], K = new float[HAMON];
            for (int k = 0; k < HAMON; k++) if (hp[k] != null && a - ht[k] < 34 && a >= ht[k] && Math.abs(hp[k].subtract(at).dot(n) - H) < 3) {
                P[hits] = hp[k];
                A[hits] = a - ht[k];
                K[hits++] = hk[k];
            }
            int hh = hits;
            asa.alpha(c.mine() ? 1 - 0.40F * CoreCurve.smooth((a - KABE - 14) / 20F) * (1 - h1) : 1); // 中の本人からは、外がよく見えるように薄く
            d.at(at);
            for (int yane = 0; yane < 2; yane++) for (int x = 0; x < 4; x++) for (int y = 0; y < 2; y++) {
                boolean ya = yane == 1;
                int x0 = x, y0 = y;
                d.cloth(asa, ya ? 6 : 8, ya ? 5 : 7, (uu, vv, w) -> {
                    float u = (x0 + uu) / 4F, v = (y0 + vv) / 2F;
                    double wx = Mth.lerp(u, p.x, q.x), wz = Mth.lerp(u, p.z, q.z), ue = Mth.lerp(u, p.y, q.y) + NAWA_Y - 0.19F * 4 * u * (1 - u), wy, er;
                    float susumu;
                    if (ya) {
                        double yama = 0.42 * Mth.sin(v * Mth.PI);
                        wx = Mth.lerp(v * 0.94, wx, ten.x);
                        wz = Mth.lerp(v * 0.94, wz, ten.z);
                        wy = Mth.lerp(v * 0.94, ue, ten.y) + yama;
                        susumu = v;
                    } else {
                        double sita = taira(wx, wz) - 0.05;
                        wy = Mth.lerp(v, ue, sita);
                        susumu = v;
                    }
                    float mae = Mth.clamp((susumu - oriru + 0.38F) / 0.38F, 0, 1), hikari = mae > 0 && mae < 1 ? Mth.sin(mae * Mth.PI) : 0, nami = 0, zure = 0;
                    for (int k = 0; k < hh; k++) {
                        double dx = wx - P[k].x, dy = wy - P[k].y, dz = wz - P[k].z;
                        float D = (float) Math.sqrt(dx * dx + dy * dy + dz * dz), g = D - A[k] * 0.36F, wa = (float) (Math.exp(-g * g * 2.2F) * Math.exp(-A[k] / 11F)), sin = (float) (Math.exp(-D * D * 0.8F) * Math.exp(-A[k] / 8F));
                        nami += K[k] * (0.85F * wa + 0.9F * sin);
                        zure -= K[k] * (0.30F * wa * Mth.cos(g * 2.2F) + 0.22F * sin * Mth.cos(A[k] * 0.9F));
                    }
                    double uti = zure + fuku * (0.75F + 0.25F * Mth.sin(u * Mth.PI) * Mth.sin(v * Mth.PI));
                    er = moto + (ya ? 0.40F * v * v : 0) + mae - 0.42F * Math.min(1, nami) - 0.45F * hikari - (moto - 0.02F) * h1;
                    w.set((float) (wx - at.x + n.x * uti), (float) (wy - at.y + (ya ? -zure * 0.6 + fuku * 0.5 : 0)), (float) (wz - at.z + n.z * uti));
                    w.erode = Mth.clamp((float) er, 0.02F, 1) + h0;
                    w.heat = 0.62F + 0.75F * Math.min(1.2F, nami) + 0.8F * hikari + 0.7F * h1 * (1 - h0);
                });
            }
        }
    }
}
