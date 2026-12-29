package dev.kiso.ninkai.client.jutsu.doton;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import static dev.kiso.ninkai.jutsu.pack.doton.Shishiodoshi.*;

/**
 * 題: 静かな庭が、敵の足もとにだけできる。
 * 流れ: 苔石と杭が土からせり上がり、青竹が落ちて軸に掛かる(〜9) → 筧の水がちょろちょろと溜まる。紅葉が一枚、音もなく落ちる(9〜36)
 *   → こらえきれずに傾き(36)、水鉢へこぼし(43)、空になって返る(52) → 「コーン」(57)。音の輪が三つ、草をなびかせて走り、触れた者が止まる → 竹は石の上で二度はずみ、庭は土へ帰る(92〜)。
 * 見せ場: 打つ寸前の、何も鳴らない四拍。
 */
final class ShishiodoshiFx {
    private static final FxRamp MIZU = FxRamp.stops(0F, 0x174A66, 0.30F, 0x4E9CB0, 0.60F, 0xB4E0E0, 0.82F, 0xF0FAF6, 1F, 0xFFFFFF);
    private static final FxRamp MOMIJI = FxRamp.stops(0F, 0x4A0E0A, 0.35F, 0x9C2A14, 0.65F, 0xDC5A22, 0.88F, 0xF6A046, 1F, 0xFFE0A0);
    private static final FxRamp KUSA = FxRamp.stops(0F, 0x16260E, 0.4F, 0x3E5E22, 0.75F, 0x86A44A, 1F, 0xD2DE96);
    /** 音の輪: 墨のかすれから生成り */
    private static final FxRamp OTO = FxRamp.stops(0F, 0x5E6A62, 0.4F, 0xA8B4A4, 0.75F, 0xE6ECD8, 1F, 0xFFFFF4);

    private ShishiodoshiFx() {}

    static void register() {
        FxRegistry.registerEntity("doton/shishiodoshi/dai", (JutsuZone e) -> new Dai(e));
        FxRegistry.register("doton/shishiodoshi/kon", ShishiodoshiFx::kon);
        FxRegistry.register("doton/shishiodoshi/tomaru", ShishiodoshiFx::tomaru);
    }

    /** 手描きの肌（tools/fx/doton_hada.py） */
    static FxStyle hada(String name) {
        return FxStyle.texture(NkId.of("textures/fx_mesh/" + name + ".png")).lit(1).glow(0).bloom(0).soft(0).solid(true);
    }

    static FxStyle[] niwa() {
        FxStyle[] s = new FxStyle[10];
        s[Iwakumi.IWA] = hada("isi");
        s[Iwakumi.KUSA] = hada("koke");
        s[Iwakumi.TUTI] = hada("isi");
        s[Iwakumi.MIKI] = hada("take");
        s[Iwakumi.HA] = hada("sida");
        s[Iwakumi.SHU] = hada("kui");
        s[Iwakumi.KURO] = hada("kui");
        s[Iwakumi.NAWA] = hada("nawa");
        s[Iwakumi.KAMI] = hada("take_kuti");
        s[Iwakumi.KUTI] = hada("take_kuti");
        return s;
    }

    private static FxStyle nagare(float u) {
        return FxStyle.tile("nami", "noise").uvA(u, 1).scrollA(-0.10F, 0).uvB(u * 0.7F, 1).scrollB(-0.13F, 0.01F).warp(0.12F).ramp(MIZU).heat(1.15F).glow(0.08F).bloom(0.05F).lit(0.35F).edgeSoft(0.08F).soft(0.04F);
    }

    private static final class Dai extends BodyFx<JutsuZone> {
        private final Iwakumi kumi = Iwakumi.of("shishi");
        private final FxStyle[] skin = niwa();
        private final FxStyle ito = nagare(1.2F), taki = nagare(1.6F), minamo = FxStyle.tile("nami", "noise").uvA(1.2F, 1.2F).scrollA(0.006F, 0.004F).ramp(MIZU).heat(0.72F).glow(0.05F).bloom(0.05F).lit(0.45F).alpha(0.86F).soft(0),
            kira = FxStyle.glow().ramp(MIZU).glow(0.8F).bloom(0.4F).soft(0);
        private Vec3 at, m, w;
        private float s, yaw;
        private FxRamp dust;

        Dai(JutsuZone e) {
            super(e);
        }

        private void begin() {
            at = e.position();
            s = e.fxScale();
            yaw = e.fxParam();
            m = new Vec3(Mth.sin(yaw * Mth.DEG_TO_RAD), 0, Mth.cos(yaw * Mth.DEG_TO_RAD));
            w = new Vec3(m.z, 0, -m.x);
            dust = RockMesh.dust(c, at.add(0, 0.2, 0));
            for (Vec3 p : new Vec3[] {isi(), at.add(m.scale(3.7 * s))}) {
                c.emit("dust_kick").ramp(dust).matte().soft(0.5F).at(p.add(0, 0.1, 0)).ring(1.3F * s, 0.4F).outward().speed(0.05F, 0.16F).drag(0.87F).life(10, 20).size(0.35F, 0.75F).rate(5, 7);
                FxDebris.burst(c.level, RockMesh.soil(c, p), p.add(0, 0.2, 0), new Vec3(0, 1, 0), 0.9F, 0.26F, 9, 0.18F, c.random);
            }
            FxScreen.shake(0.22F, 8, at, 20);
            if (e.owner() instanceof LivingEntity me && c.mine()) {
                CutList l = CutList.of(me, JutsuRank.C);
                l.gaze(2, 8, () -> at.add(0, 1.9 * s, 0), 0.55F).gaze(KATAMUKU, 6, () -> at.add(m.scale(2.6 * s)).add(0, 1.5 * s, 0), 0.6F).gaze(MODORU, 4, () -> isi().add(0, 0.9, 0), 0.8F, 2, 0).gaze(UTU + 16, 12, null, 0);
                l.play();
            }
        }

        /** 打たれる石の真ん中 */
        private Vec3 isi() {
            return at.add(m.scale(-ISI * s));
        }

        /** 竹の中の点（支点から口へ z）の、今の場所 */
        private Vec3 take(float t, double y, double z) {
            float a = katamuki(t) * Mth.DEG_TO_RAD;
            return at.add(0, (TAKA + y * Mth.cos(a) - z * Mth.sin(a)) * s, 0).add(m.scale((z * Mth.cos(a) + y * Mth.sin(a)) * s));
        }

        @Override
        protected void update() {
            if (at == null) begin();
            int t = e.age();
            Vec3 hati = at.add(m.scale(3.7 * s)).add(0, 0.42 * s, 0);
            if (t > DERU && t < KAERU && t % 3 == 0) {
                // 筧の水が落ちる所の、小さなしぶき
                Vec3 p = t < KATAMUKU + 3 || t > UTU + 6 ? take(t, 0.12, 3.45) : hati;
                shibuki(p, 0.035F, 0.05F, 2);
            }
            if (t > DERU && t < MODORU && t % 9 == 4) c.emit("nagi_momiji").ramp(MOMIJI).matte().at(isi().add(c.rand(-3.5F, 3.5F), 4.6 * s, c.rand(-3.5F, 3.5F))).dir(new Vec3(0, -1, 0), 24).speed(0.02F, 0.04F).gravity(0.0022F).turbulence(0.012F, 0.5F).drag(0.98F).life(48, 70).size(0.11F, 0.17F).pickFrame().rotation(0, 360).spin(-5, 5).burst(1);
            if (t >= KOBORU - 1 && t < MODORU + 1) {
                shibuki(hati, 0.13F, 0.11F, 14);
                if (t % 2 == 1) c.emit("water_crown_small").ramp(MIZU).glow(0.1F).bloom(0.05F).lit(0.4F).soft(0.1F).at(hati.add(c.rand(-0.3F, 0.3F), 0.25 * s, c.rand(-0.3F, 0.3F))).life(8, 11).size(0.42F * s, 0.62F * s).playSpeed().burst(1);
                if (t % 2 == 0) c.emit("smoke_steam").ramp(MIZU).matte().soft(0.6F).at(hati).ring(0.5F * s, 0.3F).outward().speed(0.03F, 0.08F).lift(0.004F).drag(0.92F).life(14, 24).size(0.3F * s, 0.55F * s).alpha(0.35F, Curve.BELL).burst(2);
            }
            if (t == KOBORU) {
                FxStyle nure = FxStyle.sprite("ink_blot").ramp(FxRamp.stops(0F, 0x04070A, 1F, 0x16241E)).glow(0).bloom(0).lit(1).alpha(0.5F);
                c.decal(nure, at.add(m.scale(3.7 * s)), 2.6F * s, c.rand(0, 360), 150);
                for (int i = 0; i < 3; i++) {
                    int k = i;
                    FxStyle wa = FxStyle.brushRing(0.86F, 0.07F).ramp(MIZU).glow(0.1F).bloom(0.05F).lit(0.4F).soft(0.1F);
                    c.draw(k * 3, 12, (d, u, a) -> d.at(hati.add(0, 0.03, 0)).floor(wa.brush(1, 0.3F * k).erode(0.1F + 0.9F * u), (0.4F + 1.5F * u) * s, (0.4F + 1.5F * u) * s));
                }
            }
            // 打つ寸前、世界が息を止める
            if (t == UTU - 4 && c.mine()) Stage.hush(4);
            if (t >= KAERU && t < OWARI - 3 && t % 2 == 0) for (Vec3 p : new Vec3[] {isi(), at, at.add(m.scale(3.9 * s))}) c.emit("dust_kick").ramp(dust).matte().soft(0.5F).at(p.add(0, 0.1, 0)).ring(0.9F * s, 0.5F).outward().speed(0.03F, 0.09F).drag(0.88F).life(10, 18).size(0.35F, 0.7F).burst(3);
        }

        private void shibuki(Vec3 p, float v, float size, int n) {
            c.emit(FxStyle.spark()).ramp(MIZU).glow(0.12F).bloom(0.05F).lit(0.3F).at(p).sphere(0.10F * s).dir(new Vec3(0, 1, 0), 52).speed(v * 0.6F, v * 1.5F).gravity(0.016F).drag(0.98F).life(8, 16).size(size * 0.5F, size).streak(0.4F).dieOnHit().burst(n);
        }

        // -------------------------------------------------------- 描く

        @Override
        public void render(FxDraw d, float partial) {
            if (at == null) return;
            float t = e.age(partial), kie = CoreCurve.in(CoreCurve.clamp((t - KAERU) / (OWARI - 2F - KAERU)));
            if (t > OWARI - 1) return;
            Vec3 o = at.add(0, TAKA * s, 0), sun = at.add(w.scale(3)).add(0, 5 * s, 0);
            float yure = kie > 0 ? 0.025F * Mth.sin(t * 5.1F) : t > UTU && t < UTU + 8 ? 0.05F * (float) Math.exp(-(t - UTU) * 0.5F) * Mth.sin(t * 4.7F) : 0;
            // 杭 → 石 → 筧の順に、行き過ぎて落ち着く
            for (int g = 1; g < 4; g++) {
                float up = CoreCurve.back(CoreCurve.clamp((t - (g == 2 ? 0 : g == 1 ? 1 : 2.5F)) / 6F));
                if (up <= 0) continue;
                d.at(o.add(yure, (-3.4 * (1 - up) - (g == 3 ? 5.2 : 3.2) * kie) * s, 0)).litFrom(sun).rotY(yaw).scale(s);
                kumi.draw(d, skin, g, false);
            }
            // 竹は上から落ちて、軸で受け止められる
            float otiru = CoreCurve.clamp((t - 3) / 6F), tamesi = (1 - otiru * otiru) * 3.4F;
            if (t > 3) {
                d.at(o.add(yure, (tamesi - 3.4 * kie) * s, 0)).litFrom(sun).rotY(yaw).rotX(katamuki(t) + 16 * (1 - otiru)).scale(s);
                kumi.draw(d, skin, 0, false);
            }
            if (t > DERU && kie <= 0) mizu(d, t);
        }

        private void mizu(FxDraw d, float t) {
            float deru = CoreCurve.clamp((t - DERU) / 4F), tare = 1 - CoreCurve.clamp((t - KAERU + 8) / 6F);
            Vec3 kuti = at.add(m.scale(3.74 * s)).add(w.scale(0.16 * s)).add(0, (TAKA + 1.50) * s, 0), hati = at.add(m.scale(3.62 * s)).add(0, 0.42 * s, 0);
            boolean uke = katamuki(t) < 13 && katamuki(t) > -14;
            Vec3 saki = uke ? take(t, 0.10, 3.40) : hati;
            if (deru * tare > 0.02F) {
                // 筧から落ちる、よじれた一筋
                FxPath p = new FxPath();
                Vec3 to = kuti.lerp(saki, deru);
                for (int i = 0; i <= 10; i++) {
                    float k = i / 10F;
                    p.add(new Vec3(Mth.lerp(k, kuti.x, to.x), kuti.y + (to.y - kuti.y) * k * k * 0.6 + (to.y - kuti.y) * k * 0.4, Mth.lerp(k, kuti.z, to.z)).add(w.scale(0.018 * Mth.sin(k * 14 - t * 1.4F) * s)), (0.062F - 0.022F * k + 0.012F * Mth.sin(k * 11 - t * 1.9F)) * s * tare);
                }
                d.tube(ito, p, 6);
            }
            // 竹の口に溜まる水。傾きに逆らって、水面だけは平ら
            float tamari = t < KOBORU ? CoreCurve.clamp((t - DERU - 3) / (KATAMUKU - DERU - 3F)) : t < UTU + 8 ? 0 : 0.25F * CoreCurve.clamp((t - UTU - 8) / 24F);
            if (tamari > 0.03F && t < KOBORU) {
                Vec3 a = take(t, -0.32 + 0.30 * tamari, 2.95);
                d.at(a).rotY(yaw).scale(s).cloth(minamo.heat(0.72F + 0.2F * tamari), 6, 8, (u, v, n) -> {
                    float x = u * 2 - 1, z = v * 2 - 1, r = Mth.sqrt(Math.max(0, 1 - z * z * 0.35F));
                    n.set(x * 0.33F * r, 0.012F * Mth.sin(z * 9 - t * 0.7F), z * 0.85F);
                });
                d.billboard(kira.alpha(0.35F + 0.35F * Mth.sin(t * 0.8F) * Mth.sin(t * 0.37F)), a.add(m.scale(0.35 * s)).add(0, 0.05, 0), 0.16F * s, 0);
            }
            // こぼれる: 口いっぱいの帯が弧を描いて水鉢へ
            float ho = CoreCurve.clamp((t - KOBORU + 2) / 4F), o = CoreCurve.clamp((t - KOBORU - 3) / (MODORU - KOBORU - 1F));
            if (ho > 0 && o < 1) {
                Vec3 a = take(t, -0.22, 3.55), b = hati.add(m.scale(0.30 * s));
                float haba = 0.46F * s * (1 - 0.70F * o), saki2 = 1.15F * ho;
                Vec3 g = b.subtract(a);
                d.at(a).cloth(taki.erode(0.55F * o), 8, 14, (u, v, n) -> {
                    float x = u * 2 - 1, k = Mth.lerp(v, o * 0.8F, 1) * Math.min(1, saki2), atu = 0.10F * s * (1 - x * x) * (1 - 0.4F * k), yura = 0.05F * s * Mth.sin(k * 9 - t * 1.7F + x * 2);
                    double y = g.y * k * k, z = g.dot(m) * k + 0.35 * s * 4 * k * (1 - k) * 0.5;
                    Vec3 q = m.scale(z + atu).add(w.scale(x * haba * (1 - 0.25F * k) + yura)).add(0, y, 0);
                    n.set((float) q.x, (float) q.y, (float) q.z);
                    n.heat = 0.85F + 0.35F * Math.abs(x) + 0.25F * k;
                });
            }
        }
    }

    // ------------------------------------------------------------ 音

    /** 「コーン」。乾いた一打のあとを、音の輪が三つ走る */
    private static void kon(FxContext c) {
        float s = c.scale;
        Vec3 at = c.pos, isi = at.add(0, 0.62 * s, 0);
        FxRamp dust = RockMesh.dust(c, at.add(0, 0.2, 0));
        FxGround g = FxGround.around(c.level, at, (int) HIBIKI + 1);
        FxScreen.shake(0.65F, 9, at, 30);
        if (c.mine()) FxScreen.radialBlur(0.22F, 5);
        FxStyle hata = FxStyle.tile("wind", "noise").uvA(11, 0.6F).uvB(7, 1).calm(0.35F).ramp(OTO).glow(0.10F).bloom(0.10F).lit(0.6F).edge(0.10F, 0.42F).edgeSoft(0.22F).soft(0.4F);
        for (int i = 0; i < 3; i++) {
            int k = i;
            c.draw(i * 3, 9, (d, u, a) -> {
                float r = Math.min(HIBIKI, 0.8F + a * HAYASA), w = (1.5F - 0.35F * k) * (0.5F + 0.5F * u);
                d.groundRing(hata.alpha(0.9F - 0.22F * k).erode(0.12F + 0.80F * u * u), at, Math.max(0.2F, r - w), r, (0.62F - 0.14F * k) * (1 - 0.7F * u), g);
            });
        }
        // 打った所に立つ、筆の輪
        for (int i = 0; i < 3; i++) {
            int k = i;
            FxStyle wa = FxStyle.brushRing(0.88F, 0.05F - 0.011F * i).ramp(OTO).heat(0.9F).glow(0.12F).bloom(0.12F).lit(0.4F).soft(0.2F);
            c.draw(i * 2, 9 + i, (d, u, a) -> {
                float r = (0.7F + (1.9F + 0.9F * k) * CoreCurve.out(u)) * s;
                d.billboard(wa.brush(1, 0.13F + 0.31F * k).alpha(0.85F - 0.2F * k).erode(0.05F + 0.95F * u), isi.add(0, 0.25 * s, 0), r, 40 * k);
            });
        }
        c.draw(7, (d, u, a) -> d.warpRing(isi, 7 * s, u, 0.18F, 0.9F * (1 - u)));
        c.light(7, 0xF4F2D8, 0.8F, 5);
        c.decal(FxStyle.sprite("rock_crack_1").ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.85F).frame(11.9F), at, 2.3F * s, c.rand(0, 360), 110);
        c.emit("dust_kick").ramp(dust).matte().soft(0.5F).at(at.add(0, 0.15, 0)).ring(1.0F * s, 0.4F).outward().speed(0.12F, 0.34F).drag(0.86F).life(10, 20).size(0.4F, 0.85F).burst(18);
        for (int i = 0; i < 3; i++) FxDebris.burst(c.level, (i == 0 ? net.minecraft.world.level.block.Blocks.MOSS_BLOCK : net.minecraft.world.level.block.Blocks.ANDESITE).defaultBlockState(), isi, new Vec3(0, 1, 0), 1.0F, 0.34F, 7, 0.12F + 0.05F * i, c.random);
        c.emit("kusa").ramp(KUSA).matte().at(isi).sphere(0.5F * s).dir(new Vec3(0, 1, 0), 62).speed(0.14F, 0.36F).gravity(0.022F).drag(0.95F).life(18, 34).size(0.06F, 0.13F).pickFrame().rotation(0, 360).spin(-16, 16).burst(16);
        // 波が草の葉を巻き上げていく
        for (int i = 1; i <= 6; i++) {
            float r = i * HAYASA;
            c.after(i, () -> c.emit("leaf_" + (1 + c.random.nextInt(4))).ramp(KUSA).matte().at(at.add(0, 0.25, 0)).ring(r, 0.5F).outward().speed(0.06F, 0.16F).lift(0.05F).gravity(0.012F).drag(0.93F).life(14, 26).size(0.08F, 0.15F).playSpeed().randomStart().rotation(0, 360).burst(7));
        }
    }

    /** 波に触れた者。輪が体に巻きついて、ふっと止まる */
    private static void tomaru(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        FxStyle wa = FxStyle.brushRing(0.84F, 0.10F).ramp(OTO).glow(0.25F).bloom(0.2F).lit(0.3F).soft(0.2F);
        float r = e.getBbWidth() * 0.5F + 0.35F;
        for (int i = 0; i < 2; i++) {
            int k = i;
            c.draw(i * 2, 14, (d, u, a) -> {
                float q = r * (1 + 0.9F * (1 - CoreCurve.out(Math.min(1, u * 3))));
                d.at(e.getPosition(d.partial()).add(0, e.getBbHeight() * (0.35 + 0.35 * k), 0)).rotY(140 * k + 20 * (float) Math.exp(-a * 0.5F)).rotX(k == 0 ? 7 : -9).floor(wa.brush(1, 0.4F * k).erode(u < 0.6F ? 0.06F : 0.06F + 0.94F * (u - 0.6F) / 0.4F), q, q);
            });
        }
        c.emit("light_sparkle").ramp(OTO).glow(0.5F).bloom(0.4F).at(e.position().add(0, e.getBbHeight() * 0.9, 0)).sphere(r).speed(0, 0.01F).life(10, 16).size(0.06F, 0.11F).burst(4);
    }
}
