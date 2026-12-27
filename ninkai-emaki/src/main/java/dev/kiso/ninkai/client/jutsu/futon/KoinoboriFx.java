package dev.kiso.ninkai.client.jutsu.futon;

import static dev.kiso.ninkai.jutsu.pack.futon.Koinobori.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxShared;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.gl.FxShader;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 風遁・鯉のぼりの見た目。
 * 題: 端午の空の、染め木綿の大鯉。口は竹の輪、胴は風をはらんで波打つ筒。
 * 流れ: 背中の空で口の輪が開き、布が尾へほどけ出る → くねって泳ぐ → 口を開けて呑む → 敵の形のふくらみが胴を通る → 尾からぽん → 輪を描いて天へ、尾からほつれて風に戻る
 * 見せ場: もがく敵の形が、鱗の柄の下を口から尾へ動いていく
 */
final class KoinoboriFx {
    private static final Map<Integer, Koi> IMA = new HashMap<>();
    /** 腹の中にいる者と、隠し始めと終わりの tick。布の外へ手足がはみ出さないように、その間は姿を描かない */
    private static final Map<Entity, long[]> HARA = new WeakHashMap<>();
    private static final int[] IRO = {0x2A3048, 0xCF2F1E, 0x1F56A0};
    private static final FxRamp MOMEN = FxRamp.stops(0F, 0x8A7E68, 0.35F, 0xC9BC9E, 0.7F, 0xF1E8D2, 1F, 0xFFFDF4);
    private static final KazeGl.Mesh NUNO = new KazeGl.Mesh(false);

    private KoinoboriFx() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(RenderLivingEvent.Pre.class, KoinoboriFx::kakusu);
        FxRegistry.register("futon/koinobori/ageru", KoinoboriFx::ageru);
        FxRegistry.registerEntity("futon/koinobori/koi", (JutsuProjectile e) -> new Koi(e));
        FxRegistry.register("futon/koinobori/nomu", KoinoboriFx::nomu);
        FxRegistry.register("futon/koinobori/pon", KoinoboriFx::pon);
    }

    /** 綱を引く手もとへ、足もとから風が立つ */
    private static void ageru(FxContext c) {
        FxStyle s = Kaze.brush(Kaze.AIR, 1.4F, 1, -0.12F);
        Vec3 r = new Vec3(-c.dir.z, 0, c.dir.x);
        c.draw(16, (d, t, age) -> {
            for (int i = 0; i < 5; i++) {
                // 布を持ち上げる風。細い筆の線が、巻きながら背の高さを越えていく
                float head = CoreCurve.out(t * 1.3F - 0.06F * i), side = (i - 2) * 1.05F, tail = CoreCurve.smooth((t - 0.35F) / 0.65F) * 0.8F;
                if (head <= 0) continue;
                FxPath path = new FxPath();
                for (int k = 0; k <= 22; k++) {
                    float u = Mth.lerp(k / 22F, tail, 1) * head, an = u * 6.5F + i * 2.1F;
                    path.add(c.pos.add(r.scale(side * (1 - 0.35 * u) + (0.30 + 0.35 * u) * Mth.sin(an))).add(c.dir.scale(-2.7 + 1.5 * u * u + 0.45 * Mth.cos(an))).add(0, 0.1 + (2.7 + 0.35 * (i % 3)) * u, 0), 0.065F * Mth.sin(Mth.PI * (0.04F + 0.94F * k / 22F)));
                }
                d.ribbon(s.erode(0.15F + 0.85F * CoreCurve.smooth((t - 0.4F) / 0.6F)), path);
            }
        });
        Kaze.dust(c, c.dustRamp(c.pos), 0.8F).at(c.pos.subtract(c.dir.scale(2.4)).add(0, 0.2, 0)).ring(0.8F, 0.6F).upward(24).speed(0.08F, 0.2F).burst(6);
    }

    private static void nomu(FxContext c) {
        Koi k = c.entity() == null ? null : IMA.get(c.entity().getId());
        if (k == null) return;
        k.nonda(c.param(0, 0));
        if (c.param(0, 0) > 0 && c.targetEntity() != null) HARA.put(c.targetEntity(), new long[]{FxEngine.ticks() + 3, FxEngine.ticks() + NOMU + 2});
    }

    private static void kakusu(RenderLivingEvent.Pre<?, ?> e) {
        long[] t = HARA.isEmpty() ? null : HARA.get(e.getEntity());
        if (t == null) return;
        if (FxEngine.ticks() > t[1]) HARA.remove(e.getEntity());
        else if (FxEngine.ticks() >= t[0]) e.setCanceled(true);
    }

    /** 尾から吐き出す。綿の弾けるような、丸い空気の玉 */
    private static void pon(FxContext c) {
        if (c.targetEntity() != null) HARA.remove(c.targetEntity());
        float s = c.param(0, 1);
        int no = Math.round(c.param(1, 0));
        c.draw(9, (d, t, age) -> d.warpRing(c.pos, 3.4F * s, (0.3F + 1.5F * CoreCurve.out(t)) * s, 0.45F, 0.9F * (1 - t)));
        FxStyle wa = Kaze.ring(MOMEN, 4, 0.12F);
        c.draw(11, (d, t, age) -> Kaze.torus(d.at(c.pos.add(c.dir.scale(1.6 * CoreCurve.out(t)))).standOn(c.dir), wa.erode(0.10F + 0.90F * CoreCurve.smooth((t - 0.2F) / 0.8F)), s * (0.45F + 0.75F * CoreCurve.out(t)), s * 0.26F * (1 - 0.5F * t), 28, 0.22F, age));
        FxRamp iro = FxRamp.stops(0F, FxRamp.mix(IRO[no], 0x0A0A12, 0.55F), 0.45F, IRO[no], 0.8F, FxRamp.mix(IRO[no], 0xFFF4DC, 0.45F), 1F, 0xFFF8E8);
        // 抜けた糸くずと、鱗の形の布きれ
        c.emit("smoke_poof").ramp(MOMEN).lit(0.8F).glow(0.03F).soft(0.4F).at(c.pos).sphere(0.4F * s).dir(c.dir, 70).speed(0.10F, 0.28F).drag(0.84F).life(10, 18).size(0.35F * s, 0.7F * s).erode(Curve.of(0, 0.1F, 0.4F, 0.3F, 1, 1)).rotation(-60, 60).burst(8);
        c.emit("petal_2").ramp(iro).lit(0.9F).at(c.pos).sphere(0.4F).dir(c.dir, 80).speed(0.16F, 0.42F).drag(0.90F).gravity(0.008F).turbulence(0.02F, 0.4F).life(20, 40).size(0.09F, 0.17F).tumble().randomStart().alpha(Curve.HOLD_FADE).burst(14);
    }

    private static final class Koi extends BodyFx<JutsuProjectile> implements KazeGl.Scene {
        private final List<Vec3> ato = new ArrayList<>();
        private final float s = e.fxScale(), size = 1.02F * s, len = NAGASA * s;
        private final int no = Math.round(e.fxParam());
        private final float[] se = new float[64];
        private final FxStyle suji = Kaze.brush(Kaze.AIR, 1.2F, 0.7F, -0.10F).erode(0.25F).alpha(0.8F);
        private int bite = -1000;
        private float body;

        Koi(JutsuProjectile e) {
            super(e);
            IMA.put(e.getId(), this);
            ato.add(e.position());
            if (KazeGl.usable()) KazeGl.add(this);
        }

        void nonda(float tall) {
            bite = age;
            body = tall <= 0 ? 0 : Mth.clamp(tall / 1.9F, 0.7F, 1.4F);
        }

        @Override
        protected void update() {
            ato.add(e.position());
            if (ato.size() > 90) ato.remove(0);
            // 尾の先から、細い風の筋が離れていく
            if (age > 6 && !e.ending() && age % 3 == 0) {
                Vec3 tail = ushiro(ato, e.position(), dir(1), len);
                c.emit("wind_streak").ramp(Kaze.AIR).glow(0.05F).lit(0.4F).at(tail).sphere(0.5F * s).inherit(e.velocity().scale(0.35)).drag(0.92F).life(8, 14).size(0.18F, 0.34F).alpha(0.7F, Curve.HOLD_FADE).streak(1.4F).burst(1);
            }
        }

        private Vec3 dir(float partial) {
            Vec3 v = e.velocity();
            return v.lengthSqr() < 1e-5 ? e.heading(partial) : v.normalize();
        }

        @Override
        public void render(FxDraw d, float partial) {
            // 口もとで割れて、胴に沿って流れる風
            if (age < 5 || e.ending() || ato.size() < 6) return;
            Vec3 head = e.at(partial), f = dir(partial);
            for (int k = 0; k < 2; k++) {
                FxPath path = new FxPath();
                float turn = (age + partial) * 0.10F + k * Mth.PI;
                for (int i = 0; i <= 14; i++) {
                    float u = i / 14F, an = turn + u * 3.4F;
                    Vec3 p = ushiro(ato, head, f, (u * 0.92 - 0.05) * len), side = new Vec3(-f.z, 0, f.x);
                    path.add(p.add(side.scale(Mth.sin(an) * size * (1.15 - 0.5 * u))).add(0, Mth.cos(an) * size * (1.25 - 0.5 * u), 0), 0.10F * s * Mth.sin(Mth.PI * (0.04F + 0.92F * u)));
                }
                d.ribbon(suji, path);
            }
        }

        @Override
        public boolean draw(KazeGl.Frame fr) {
            if (e.isRemoved()) {
                IMA.remove(e.getId(), this);
                return false;
            }
            float partial = fr.partial, t = age + partial;
            FxShader g = KazeGl.shader("futon_koi", "futon_koi");
            if (g == null) return true;
            if (NUNO.n == 0) katachi();
            Vec3 head = e.at(partial), f = dir(partial);
            float grow = CoreCurve.out(t / 11), rin = CoreCurve.back(t / 5);
            // 竿へ戻る: ほつれながら、少しずつ縮む
            float fray = e.ending() ? 1 - e.fade(partial) : 0;
            for (int i = 0; i < 16; i++) {
                Vec3 p = ushiro(ato, head, f, len * i / 15.0 * Math.max(0.08, grow)).subtract(head);
                se[i * 4] = (float) p.x;
                se[i * 4 + 1] = (float) p.y;
                se[i * 4 + 2] = (float) p.z;
                // 口から順に、風をはらむ
                se[i * 4 + 3] = rin * (0.25F + 0.75F * CoreCurve.smooth((t - i * 0.45F) / 5));
            }
            float b = t - bite, at = Mth.clamp(b / NOMU, 0, 1.08F), swell = b < 0 || body <= 0 ? 0 : body * CoreCurve.smooth(b / 2.5F) * (1 - CoreCurve.smooth((b - NOMU + 0.5F) / 1.6F));
            float open = Math.max(b < -900 ? 0 : (float) Math.exp(-Math.pow((b - 0.5F) / 2.4F, 2)), 0.25F * Math.max(0, Mth.sin(t * 0.35F)));
            int l = LevelRenderer.getLightColor(c.level, BlockPos.containing(head.add(0, 0.6, 0)));
            fr.use(g, head);
            KazeGl.array(0, KazeGl.sheet("textures/jutsu/koi/koi.png", 3, 3));
            g.set("Nuno", 0).setArray4("Se", se).set("Fuku", size, at * 0.98F, swell, open).set("Time", (fr.tick % 72000) + partial + no * 13).set("LightOne", (float) (l >> 4 & 15), (float) (l >> 20 & 15)).set("SunDir", 0.42F, 0.80F, 0.43F)
                .set("Kieru", fray, (float) no, (float) FxShared.tileLayer("noise"), 1.01F).set("Iro", (IRO[no] >> 16 & 255) / 255F, (IRO[no] >> 8 & 255) / 255F, (IRO[no] & 255) / 255F);
            NUNO.draw();
            return true;
        }

        /** 布の筒・三枚の鰭・口の輪。三匹で同じ型を使う */
        private static void katachi() {
            int us = 56, vs = 24;
            for (int i = 0; i < us; i++) for (int k = 0; k < vs; k++) for (int q = 0; q < 4; q++) {
                float u = (i + (q == 1 || q == 2 ? 1 : 0)) / (float) us, th = (k + (q >= 2 ? 1 : 0)) * Mth.TWO_PI / vs, v = 1 - Math.abs(th / Mth.PI - 1);
                NUNO.vertex(u, th, 0, 0, 1, 0, u, v, 0, 0);
            }
            float[][] fin = {{0F, .30F, .56F, .85F}, {1.95F, .245F, .36F, .95F}, {-1.95F, .245F, .36F, .95F}, {Mth.PI, .60F, .72F, .55F}};
            for (float[] a : fin) for (int i = 0; i < 12; i++) for (int k = 0; k < 4; k++) for (int q = 0; q < 4; q++) {
                float x = (i + (q == 1 || q == 2 ? 1 : 0)) / 12F, y = (k + (q >= 2 ? 1 : 0)) / 4F, u = Mth.lerp(x, a[1], a[2]);
                NUNO.vertex(u, a[0], 0.001F + a[3] * y * (float) Math.pow(Math.sin(Math.PI * Math.min(1, 0.12 + 0.80 * x)), 0.7), 0, 1, 0, u, 0.3F, 1, y);
            }
            for (int i = 0; i < 28; i++) for (int k = 0; k < 6; k++) for (int q = 0; q < 4; q++) NUNO.vertex(0, (i + (q == 1 || q == 2 ? 1 : 0)) * Mth.TWO_PI / 28, 0, 0, 1, 0, 0, 0, 2, (k + (q >= 2 ? 1 : 0)) * Mth.TWO_PI / 6);
            NUNO.upload(true);
        }
    }
}
