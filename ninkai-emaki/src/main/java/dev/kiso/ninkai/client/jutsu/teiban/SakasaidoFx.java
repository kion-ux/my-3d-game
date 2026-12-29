package dev.kiso.ninkai.client.jutsu.teiban;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.jutsu.suiton.Mizu;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import static dev.kiso.ninkai.jutsu.pack.teiban.Sakasaido.*;

/**
 * 題: 見上げると、井戸の底がある。
 * 流れ: 空に墨の一点がにじみ、奥から石の段が回りながら組み上がる(〜13)。水面は天井に張りつき、知らない月が揺れている →
 *   滑車が鳴って釣瓶が落ち、敵の胴へ綱が二巻き → 手繰る音に合わせて、ゆらゆらと汲み上げ、水へ「とぷん」。滴は上へ落ちる。呑むたび縁の石に刻みが増える →
 *   放すと水面が大きくふくらみ、月ごと崩れて、水の柱が地を打つ → 井戸は段ごとに闇へ戻り、月だけが一拍残って消える。
 * 見せ場: 真下から見上げた、月の映る水面。
 */
public final class SakasaidoFx {
    private static final Map<Integer, Kuti> IMA = new HashMap<>();
    /** 夜の井戸の水。底は闇、縁だけ月の色 */
    private static final FxRamp YORU = FxRamp.stops(0F, 0x02040A, 0.26F, 0x081226, 0.48F, 0x16304E, 0.66F, 0x4A7492, 0.82F, 0xB8CCC8, 1F, 0xFFF8DC),
        WARA = FxRamp.stops(0F, 0x3A2C14, 0.4F, 0x8E7038, 0.75F, 0xD0B478, 1F, 0xFFF2CC), SUMI = FxRamp.stops(0F, 0x04040A, 0.5F, 0x0C0E1A, 1F, 0x262A3C), TUKI = FxRamp.stops(0F, 0x5A6A7A, 0.5F, 0xC8D0C4, 1F, 0xFFF9E2),
        TIRI = FxRamp.stops(0F, 0x4A3C30, 0.4F, 0x8E7A62, 0.75F, 0xD0BC9A, 1F, 0xFFF6E0);
    /** 井戸の大きさ（模型の倍率）と、水面の半径 */
    private static final float OI = 2.0F, MR = 2.12F;

    private SakasaidoFx() {}

    public static void register() {
        FxRegistry.registerEntity("doujutsu/sakasaido/ido", (JutsuZone e) -> new Kuti(e));
        FxRegistry.registerEntity("doujutsu/sakasaido/tama", (JutsuProjectile e) -> new Tama(e));
        FxRegistry.register("doujutsu/sakasaido/tsurube", c -> {
            Kuti k = c.entity() == null ? null : IMA.get(c.entity().getId());
            if (k != null && c.targetEntity() instanceof LivingEntity e) k.turu.add(new Tsurube(e, c.param(0, 0) > 0, k.turu.size()));
        });
        FxRegistry.register("doujutsu/sakasaido/nomu", c -> {
            Kuti k = c.entity() == null ? null : IMA.get(c.entity().getId());
            if (k != null) k.nomu(c, c.param(0, 0) > 0);
        });
        FxRegistry.register("doujutsu/sakasaido/afure", SakasaidoFx::afure);
    }

    private static float hash(int n) {
        float x = Mth.sin(n * 12.9898F) * 43758.547F;
        return x - Mth.floor(x);
    }

    private static FxStyle hasira(float u, float v, float sv) {
        return FxStyle.tile("nami", "noise").uvA(u, v).scrollA(0.004F, sv).uvB(u * 0.6F + 0.5F, v * 0.5F + 0.5F).scrollB(-0.006F, sv * 1.3F).warp(0.10F).ramp(YORU).glow(0.03F).bloom(0).lit(0.35F).edgeSoft(0.05F).soft(0.15F);
    }

    private static final class Tsurube {
        final LivingEntity e;
        final boolean oo;
        final int no;
        final Vec3 moto;
        int t;
        boolean owari;

        Tsurube(LivingEntity e, boolean oo, int no) {
            this.e = e;
            this.oo = oo;
            this.no = no;
            moto = e.position();
        }
    }

    // ------------------------------------------------------------ 井戸

    private static final class Kuti extends BodyFx<JutsuZone> {
        final FxModel ido = new FxModel("jutsu/sakasaido").play("sakasaido/aku"), oke = new FxModel("jutsu/turube");
        final FxStyle si = ido.plain(), so = oke.plain(), minamo = FxStyle.texture(NkId.of("textures/fx_mesh/ido/minamo.png")).lit(0.35F).glow(0.10F).bloom(0.05F).soft(0),
            nawa = FxStyle.tile("tsuna").uvA(14, 1).ramp(WARA).glow(0).bloom(0).lit(1).soft(0), fuchi = hasira(6, 0.6F, 0).ramp(YORU).heat(1.2F), kizu = FxStyle.tile("noise").uvA(1, 1).calm(1).ramp(FxRamp.GREY).heat(1.6F).tint(0xF2E6B8).glow(0.35F).bloom(0.2F).lit(0.2F).soft(0).solid(true),
            tama = hasira(5, 0.8F, 0.01F).solid(true);
        final List<Tsurube> turu = new ArrayList<>();
        final List<float[]> namimon = new ArrayList<>();
        final FxPath m = new FxPath();
        final int nusi;
        final Vec3 at;
        int kazu;

        Kuti(JutsuZone e) {
            super(e);
            nusi = e.owner() == null ? -1 : e.owner().getId();
            at = e.position();
            IMA.put(nusi, this);
            if (e.owner() instanceof LivingEntity me && me == Minecraft.getInstance().player) CutList.of(me, JutsuRank.A).gaze(2, KUMU + 6, () -> kuti(1), 0.55F).play();
        }

        Vec3 kuti(float p) {
            return e.at(p).add(0, e.height(p), 0);
        }

        /** 放してからの時計。押している間は負 */
        float hanasi(float p) {
            float f = e.fade(p);
            return f <= 0 ? -1 : f * TOJI;
        }

        void hamon(float x, float z, float tuyo) {
            namimon.add(new float[] {x, z, age, tuyo});
            if (namimon.size() > 7) namimon.removeFirst();
        }

        void nomu(FxContext n, boolean hito) {
            Vec3 k = kuti(1).add(0, MINAMO, 0);
            float x = hito ? 0 : c.rand(-1, 1), z = hito ? 0 : c.rand(-1, 1);
            hamon(x, z, hito ? 1 : 0.5F);
            if (hito) hamon(0.3F, 0.2F, 0.6F);
            if (n.targetEntity() != null) for (Tsurube t : turu) if (t.e == n.targetEntity()) t.owari = true;
            // 滴は、天井の水へ「落ちる」
            c.emit(FxStyle.spark()).ramp(YORU).heat(1.1F).glow(0.10F).bloom(0.05F).lit(0.3F).at(k.add(x, -0.1, z)).ring(hito ? 0.8F : 0.3F, 0.2F).dir(new Vec3(0, -1, 0), 46).speed(0.10F, hito ? 0.34F : 0.2F).gravity(-0.040F).drag(0.98F).life(9, 17).size(0.03F, 0.09F).streak(0.4F).burst(hito ? 26 : 9);
            if (hito) FxScreen.shake(0.25F, 6, k, 20);
        }

        @Override
        protected void update() {
            Vec3 k = kuti(1);
            float h = hanasi(1);
            if (h < 0 && age < KUMU) { // 墨のにじみと、奥へ吸われる闇
                c.emit("ink_cloud").ramp(SUMI).matte().soft(0.4F).at(k.add(0, 1.2, 0)).ring(0.6F + 0.16F * age, 0.4F).outward().speed(0.02F, 0.07F).drag(0.9F).life(12, 22).size(0.6F, 1.2F).alpha(0.8F, Curve.BELL).burst(3);
                if (age == 9 || age == 11 || age == 4 || age == 6) FxScreen.shake(0.14F, 3, k, 18);
            }
            // 奥の端は、いつも闇にほどけている
            if (age > 4 && age % 2 == 0 && h < TOJI - 14) c.emit("ink_cloud").ramp(SUMI).matte().soft(0.4F).at(k.add(0, 3.1, 0)).ring(2.2F, 0.5F).outward().lift(0.01F).speed(0.01F, 0.05F).drag(0.92F).life(14, 26).size(0.7F, 1.4F).alpha(0.75F, Curve.BELL).burst(2);
            if (h < 0 && age > KUMU && age % 5 == 0) { // 地面から小石と滴が、上へ落ちる
                c.emit("rock_pebble").ramp(TIRI).matte().at(at.add(0, 0.1, 0)).ring(2.0F, 1.8F).dir(new Vec3(0, 1, 0), 5).speed(0.04F, 0.12F).gravity(-0.02F).life(22, 34).size(0.03F, 0.08F).playSpeed().randomStart().rotation(0, 360).burst(3);
                if (age % 15 == 0) hamon(c.rand(-1.2F, 1.2F), c.rand(-1.2F, 1.2F), 0.22F);
            }
            for (Tsurube t : turu) {
                t.t++;
                if (t.t == KUDARU) {
                    Vec3 q = t.e.position().add(0, t.e.getBbHeight() * 0.5, 0);
                    c.emit("item_scrap").ramp(WARA).matte().at(q).sphere(0.3F).outward().speed(0.05F, 0.14F).gravity(0.02F).drag(0.92F).life(9, 17).size(0.03F, 0.06F).playSpeed().randomStart().rotation(0, 360).burst(8);
                    FxScreen.shake(0.2F, 4, q, 14);
                }
            }
            turu.removeIf(t -> t.owari && t.t > 200 || t.e.isRemoved() || h > 4 || t.oo && t.t > KUDARU + AGERU + 8);
            int n = Math.round(e.fxParam());
            if (n > kazu) { // 石に刻みが走る
                for (int i = kazu; i < n; i++) c.emit(FxStyle.spark()).ramp(TUKI).glow(0.5F).bloom(0.4F).at(kizami(i, k)).sphere(0.05F).outward().speed(0.03F, 0.10F).gravity(0.012F).drag(0.92F).life(7, 13).size(0.02F, 0.04F).burst(7);
                kazu = n;
            }
            if (h >= 0) IMA.remove(nusi, this);
        }

        /** 縁の石の外側の、i 番目の刻みの場所 */
        private static Vec3 kizami(int i, Vec3 k) {
            float a = 0.5F + i / 5 * 0.52F + (i % 5 == 4 ? 0.12F : (i % 5) * 0.08F);
            return k.add(Mth.cos(a) * 2.80, 0.40, Mth.sin(a) * 2.80);
        }

        @Override
        public void render(FxDraw d, float p) {
            float a = age + p, h = hanasi(p), aku = CoreCurve.back(CoreCurve.clamp((a - 3) / 9F)), simaru = h < 0 ? 0 : CoreCurve.smooth((h - 17) / (TOJI - 22)), kie = h < 0 ? 0 : CoreCurve.clamp((h - 16) / 14F);
            Vec3 k = kuti(p);
            // 闇の穴: 石より先に、まぶたのように開く
            float me = CoreCurve.out(CoreCurve.clamp(a / 6F)) * (1 - simaru);
            if (me > 0.02F) water(d, k, a, h, me, aku * (1 - simaru));
            if (kie < 1) {
                d.at(k).litFrom(k.add(1.5, 7, 2)).rotY(24 + 60 * simaru).rotX(180).scale(1 - 0.55F * simaru, 1 + 0.5F * simaru, 1 - 0.55F * simaru);
                ido.draw(d, OI, si.erode(kie));
            }
            // 刻み。正の字のように、四本に一本を斜めに掛ける
            for (int i = 0; i < Math.min(kazu, 30) && kie < 0.5F; i++) {
                Vec3 q = kizami(i, k), n = q.subtract(k).multiply(1, 0, 1).normalize();
                boolean yoko = i % 5 == 4;
                d.at(q.add(n.scale(0.03))).face(n).rotZ(yoko ? 68 : 6).cloth(kizu.erode(kie * 2), 1, 1, (u, v, o) -> o.set((u - 0.5F) * 0.05F, (v - 0.5F) * (yoko ? 0.95F : 0.40F), 0));
            }
            for (Tsurube t : turu) if (!t.owari) tsuru(d, k, t, t.t + p, p);
        }

        /** 水面。月と波紋。ふくらんで、あふれる */
        private void water(FxDraw d, Vec3 k, float a, float h, float me, float hiroi) {
            float fukura = h < 0 ? 0 : 1.1F * CoreCurve.smooth(h / AFURE) * (1 - CoreCurve.smooth((h - 15) / 6F)), r = MR * (0.35F + 0.65F * hiroi), y0 = MINAMO;
            float yami = h < 0 ? 0 : CoreCurve.clamp((h - 24) / 10F);
            if (yami >= 1) return;
            float[][] w = namimon.toArray(new float[0][]);
            d.at(k).litFrom(k.add(0, -3, 0)).cloth(minamo.erode(yami).heat(1), 26, 26, (u, v, o) -> {
                float x = (u * 2 - 1) * r, z = (v * 2 - 1) * r * me, y = 0, gx = 0, gz = 0;
                for (float[] n : w) {
                    float dx = x - n[0], dz = z - n[1], l = Mth.sqrt(dx * dx + dz * dz) + 1.0E-3F, t = a - n[2], q = l - t * 0.13F;
                    float amp = n[3] * (float) Math.exp(-t * 0.07F) * (float) Math.exp(-q * q * 5);
                    y += 0.13F * amp * Mth.cos(q * 11);
                    float g = amp * Mth.sin(q * 11) * 0.14F / l;
                    gx += dx * g;
                    gz += dz * g;
                }
                float yura = 0.012F * Mth.sin(z * 9 + a * 0.22F) + 0.008F * Mth.sin(z * 17 - a * 0.31F), rr = (x * x + z * z) / (MR * MR);
                o.set(x + gx + yura, y0 + y - fukura * Math.max(0, 1 - rr), z + gz);
                o.heat = 1 + 2.0F * Math.abs(y);
            });
            // 縁の濡れた光
            if (hiroi > 0.9F && yami < 0.3F) d.at(k.add(0, y0 - 0.02, 0)).lathe(fuchi.scrollA(0.003F, 0).alpha(0.8F), 40, 1, (u, v, o) -> o.set(r * (0.965F + 0.035F * v), 0.02F * Mth.sin(u * 40 + a * 0.3F), 1, 1));
        }

        /** 釣瓶と綱 */
        private void tsuru(FxDraw d, Vec3 k, Tsurube t, float a, float p) {
            if (a <= 0) return;
            float an = t.no * 2.4F + 0.7F, oti = CoreCurve.clamp(a / KUDARU), kk = oti * oti;
            Vec3 ue = k.add(Mth.cos(an) * 0.55, MINAMO, Mth.sin(an) * 0.55), dou = t.e.getPosition(p).add(0, t.e.getBbHeight() * 0.55, 0);
            boolean maita = a >= KUDARU;
            float hiku = CoreCurve.clamp((a - KUDARU) / 5F), yure = (1 - hiku) * 0.35F + 0.05F, kieru = t.oo ? CoreCurve.smooth((a - KUDARU - AGERU) / 7F) : 0;
            Vec3 saki = maita ? dou : ue.lerp(dou.add(0, 0.4, 0), kk);
            m.clear();
            Vec3 dir = saki.subtract(ue), w = new Vec3(Mth.cos(an + 1.57F), 0, Mth.sin(an + 1.57F));
            for (int i = 0; i <= 16; i++) {
                float u = i / 16F, b = Mth.sin(u * Mth.PI) * yure * Mth.sin(a * 1.1F - u * 5 + t.no);
                m.add(ue.add(dir.scale(u)).add(w.scale(b)), 0.055F);
            }
            d.tube(nawa.uvA((float) Math.max(1, dir.length() * 3.2), 1).erode(kieru), m, 7);
            float bw = t.e.getBbWidth() * 0.62F + 0.05F;
            if (maita && !t.e.isRemoved()) { // 胴に二巻き。引かれるほど締まる
                float sime = 1 + 0.5F * (1 - CoreCurve.back(CoreCurve.clamp((a - KUDARU) / 3F)));
                m.clear();
                for (int i = 0; i <= 34; i++) {
                    float u = i / 34F, q = u * 2.3F * Mth.TWO_PI + an;
                    m.add(dou.add(Mth.cos(q) * bw * sime, -0.16 + 0.32 * u, Mth.sin(q) * bw * sime), 0.055F);
                }
                d.tube(nawa.uvA(14, 1).erode(kieru), m, 6);
            }
            // 桶: 落ちる時は綱の先、捕まえたあとは腰の横でぶらぶら
            Vec3 b = maita ? dou.add(w.scale(bw + 0.10)).add(0, -0.10, 0) : saki;
            float fure = maita ? 34 * Mth.sin(a * 0.55F) * (float) Math.exp(-(a - KUDARU) * 0.05F) : 12 * Mth.sin(a * 1.4F);
            d.at(b).litFrom(b.add(1, 4, 1)).face(w).rotX(fure).rotY(a * 6);
            oke.draw(d, 1.0F, so.erode(kieru));
            if (maita) for (int i = 0; i < 1 && (age + t.no) % 3 == 0 && p < 0.35F; i++) c.emit(FxStyle.spark()).ramp(YORU).heat(1.1F).glow(0.08F).bloom(0).lit(0.3F).at(b).sphere(0.15F).dir(new Vec3(0, 1, 0), 30).speed(0.02F, 0.08F).gravity(-0.03F).life(10, 16).size(0.02F, 0.05F).streak(0.3F).burst(1);
        }
    }

    // ------------------------------------------------------------ あふれる

    private static void afure(FxContext c) {
        Vec3 at = c.pos, k = c.target;
        float n = c.param(0, 0), futo = 1.45F + 0.05F * Math.min(8, n), H = (float) (k.y + MINAMO - at.y);
        FxStyle sin = hasira(4, H * 0.12F, 0.10F).solid(true).heat(0.66F), soto = hasira(8, H * 0.15F, 0.15F).heat(0.92F), awa = FxStyle.tile("tsume").uvA(7, 0.985F).scrollA(0.012F, 0).ramp(YORU).heat(1.2F).glow(0.04F).bloom(0.04F).lit(0.3F).edgeSoft(0.03F).soft(0.06F);
        FxPath m = new FxPath();
        FxStyle suji = FxStyle.tile("nami").uvA(3, 1).scrollA(-0.10F, 0).ramp(YORU).heat(1.45F).glow(0.05F).bloom(0.03F).lit(0.3F).edgeSoft(0.05F);
        c.draw(AFURE, 22, (d, u, a) -> {
            float oti = CoreCurve.clamp((a + 0.4F) / 3F), saki = H * oti * oti, hoso = CoreCurve.smooth((a - 12) / 9F), er = CoreCurve.smooth((a - 13) / 9F), ne = CoreCurve.smooth((a - 10) / 11F);
            // 上から切れていく
            float ue = H * ne * 0.85F;
            for (int j = 0; j < 2; j++) {
                float q = j == 0 ? 0.80F : 1.0F;
                d.at(k.add(0, MINAMO, 0)).litFrom(at.add(2, 9, 2)).lathe((j == 0 ? sin : soto).erode(j == 0 ? er : 0.10F + 0.90F * er), 34, 14, (x, v, o) -> {
                    float y = Mth.lerp(v, ue, saki), f = y / H, r = futo * q * (1.18F - 0.34F * Mth.sin(Math.min(1, f * 1.1F) * Mth.PI * 0.8F) + (saki >= H - 0.1F ? 0.85F * (float) Math.pow(f, 9) : -0.45F * (float) Math.pow(v, 6))) * (1 - 0.72F * hoso);
                    r *= 1 + 0.045F * Mth.sin(x * Mth.TWO_PI * 5 + y * 1.6F - a * 1.9F) + 0.03F * Mth.sin(x * Mth.TWO_PI * 3 - y * 2.3F + a);
                    o.set(r, -y, 1, 0.75F + 0.35F * f);
                });
            }
            for (int i = 0; i < 9; i++) { // 柱に巻きつく早い筋
                m.clear();
                float a0 = i * 0.698F;
                for (int j = 0; j <= 12; j++) {
                    float v = j / 12F, y = Mth.lerp(v, ue, saki), an = a0 + y * 0.42F - a * 0.35F, r = futo * (1.06F + 0.08F * Mth.sin(y * 2 + i)) * (1 - 0.72F * hoso);
                    m.add(at.add(Mth.cos(an) * r, H - y, Mth.sin(an) * r), 0.13F * Mth.sin(Mth.PI * Mth.clamp(v * 0.94F + 0.04F, 0, 1)));
                }
                d.ribbon(suji.erode(er), m);
            }
            if (oti < 1) d.at(at.add(0, H - saki, 0)).lathe(awa, 30, 4, (x, v, o) -> o.set(futo * (0.35F + 0.75F * v), 0.5F * v * v, 1, 1));
        });
        c.after(AFURE + 3, () -> {
            FxScreen.shake(1.15F, 15, at, 40);
            Mizu.crown(c, at.add(0, 0.05, 0), new Vec3(0, 1, 0), 3.0F, 9, false);
            Mizu.ripple(c, at.add(0, 0.05, 0), 12, 2, 24);
            Mizu.drops(c, 0.13F).ramp(YORU).at(at.add(0, 0.5, 0)).ring(1.4F, 0.6F).outward().lift(0.24F).speed(0.18F, 0.46F).burst(56);
            Mizu.haze(c, 1.9F).at(at.add(0, 0.6, 0)).ring(1.8F, 0.8F).outward().speed(0.06F, 0.16F).burst(12);
            BlockState b = FxDebris.below(c.level, at.add(0, 0.3, 0));
            if (b != null) FxDebris.burst(c.level, b, at.add(0, 0.2, 0), new Vec3(0, 1, 0), 1.0F, 0.42F, 24, 0.22F, c.random);
            c.draw(8, (d, u, a) -> d.warpRing(at.add(0, 0.8, 0), 9, u, 0.18F, 0.8F * (1 - u)));
            // 月のかけらが、水たまりに一拍だけ映って流れる
            FxStyle t = FxStyle.texture(NkId.of("textures/fx_mesh/ido/minamo.png")).lit(0.2F).glow(0.10F).bloom(0.05F).soft(0.05F);
            c.draw(4, 30, (d, u, a) -> {
                float r = 2.4F * CoreCurve.out(a / 6F), er = CoreCurve.smooth((u - 0.45F) / 0.55F);
                d.at(at.add(0, 0.05, 0)).cloth(t.erode(er).alpha(0.92F), 16, 16, (x, y, o) -> o.set((x * 2 - 1) * r + 0.10F * (1 - u) * Mth.sin(y * 24 + a * 0.6F), 0.02F * Mth.sin(x * 14 + a * 0.5F), (y * 2 - 1) * r));
            });
        });
    }

    /** 水をまとって撃ち返される物 */
    private static final class Tama extends BodyFx<JutsuProjectile> {
        final FxStyle s = hasira(3, 1, 0.03F).solid(true).heat(1.2F), o = FxStyle.tile("nami").uvA(2, 1).scrollA(-0.12F, 0).ramp(YORU).heat(1.4F).glow(0.05F).bloom(0.02F).lit(0.3F).edgeSoft(0.05F);
        final FxPath m = new FxPath();

        Tama(JutsuProjectile e) {
            super(e);
        }

        @Override
        protected void update() {
            Mizu.drops(c, 0.05F).ramp(YORU).at(e.position()).sphere(0.12F).outward().speed(0.02F, 0.07F).burst(2);
        }

        @Override
        public void render(FxDraw d, float p) {
            Vec3 q = e.at(p), v = e.velocity();
            m.clear();
            for (int i = 0; i <= 6; i++) m.add(q.subtract(v.scale(i * 0.32)), 0.20F * (1 - i / 6F) + 0.004F);
            d.ribbon(o, m);
            d.at(q).litFrom(q.add(0, 3, 0)).face(v.normalize()).scale(1, 1, 1.7F).sphere(s, 0.18F);
        }
    }
}
