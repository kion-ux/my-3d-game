package dev.kiso.ninkai.client.jutsu.hiden.sumi;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxSerpent;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuSerpent;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.hiden.sumi.EnsouBokuryuu;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 円相・墨龍。宙に立つ一筆の大輪、輪に張る墨の膜、そこから昇る朱の鬣の龍 */
public final class EnsouBokuryuuFx {
    /** 龍の胴。濃墨の背から、鱗の際だけ紙の白が覗く */
    private static final FxRamp BOKU = FxRamp.stops(0F, 0x040308, 0.42F, 0x15131B, 0.60F, 0x322E39, 0.78F, 0x86807C, 0.92F, 0xE6DDCC, 1F, 0xFFFBF0);
    private static final FxRamp HARA = FxRamp.stops(0F, 0x1A1720, 0.30F, 0x4A454E, 0.52F, 0x9A938C, 0.75F, 0xDCD2C0, 1F, 0xFFFBF0);
    private static final SkyTone WASHI = SkyTone.of(0x59555C, 0xA29A90, 0xE9DFCB).cloud(0.85F, 0x3E3B44, 0xF3EADA).swirl(0.45F).glow(0xFFF6E2, 0.30F).land(0xCFC6B8, 0.38F, 0.14F).dim(0.10F).haze(0.10F);
    private static final Kage SHIRO = Kage.of(0xEFE6D4, 0x0B090F, 0xC23A24, 2).flip(1);
    private static final int DRAW = EnsouBokuryuu.DRAW, CLOSED = EnsouBokuryuu.CLOSED, THRUST = EnsouBokuryuu.THRUST;
    private static final Map<Entity, Ryuu> LIVE = new WeakHashMap<>();

    /** 円相。左の下から一周。入りは太く溜まり、終わりは掠れて、わずかに閉じない */
    private static final FudeMoji.Shape WA = (t, o) -> {
        float a = -2.60F - 5.95F * t, wob = 1 + 0.035F * Mth.sin(t * 5.3F + 0.6F);
        o[0] = Mth.cos(a) * wob;
        o[1] = Mth.sin(a) * wob;
        o[2] = 0.10F * Mth.sin(t * 6);
        o[3] = 0;
        o[4] = 0;
        o[5] = 1;
        o[6] = FudeMoji.width(new float[] {0, 0.05F, 0.05F, 0.17F, 0.22F, 0.13F, 0.55F, 0.10F, 0.82F, 0.12F, 1, 0.035F}, t);
    };

    private EnsouBokuryuuFx() {}

    public static void register() {
        FxRegistry.register("hiden/ensou_bokuryuu/ring", EnsouBokuryuuFx::ring);
        FxRegistry.register("hiden/ensou_bokuryuu/birth", EnsouBokuryuuFx::birth);
        FxRegistry.register("hiden/ensou_bokuryuu/coil", EnsouBokuryuuFx::coil);
        FxRegistry.register("hiden/ensou_bokuryuu/slam", EnsouBokuryuuFx::slam);
        FxRegistry.registerEntity("hiden/ensou_bokuryuu/ryuu", (JutsuSerpent e) -> new Ryuu(e));
    }

    /** 輪を引く tick a までの進み。頂で速く、閉じ際に息が細る */
    private static float drawn(float a) {
        float u = Mth.clamp((a - DRAW) / (CLOSED - DRAW), 0, 1);
        return 0.5F * (float) Math.pow(u, 1.15) + 0.5F * CoreCurve.smooth(u);
    }

    private static Vec3 rim(Vec3 at, Vec3 r, float t) {
        float[] o = new float[8];
        WA.at(t, o);
        return at.add(r.scale(o[0] * EnsouBokuryuu.RING)).add(0, o[1] * EnsouBokuryuu.RING, 0);
    }

    private static void ring(FxContext c) {
        Vec3 at = c.pos, f = c.dir, r = f.cross(SumiInk.UP);
        int seed = c.random.nextInt(9999);
        float k = EnsouBokuryuu.RING;
        stage(c);
        c.draw(74, (d, t, age) -> {
            float p = drawn(age), gone = CoreCurve.smooth((age - 38) / 34);
            if (p <= 0) return;
            // 突いた瞬間、輪が一度だけ張って震える
            float beat = age > THRUST ? 1 + 0.07F * (float) Math.exp(-(age - THRUST) * 0.35F) * Mth.cos((age - THRUST) * 1.9F) : 1;
            FudeMoji.paint(d, WA, seed, at, r, f, k * beat, p, gone * 0.95F, 52);
            // 輪の内に張る墨の膜。縁から寄せて閉じ、突かれて破れる
            float fill = CoreCurve.smooth((age - CLOSED + 1) / 5F), open = CoreCurve.out((age - THRUST) / 9F);
            if (fill <= 0 || age > THRUST + 34) return;
            float dry = CoreCurve.smooth((age - THRUST - 14) / 20);
            FxStyle film = FxStyle.tile("noise", "flow").ramp(SumiInk.KOI).heat(1.0F).glow(0).bloom(0).lit(0.35F).calm(0.3F).uvA(2.2F, 0.7F).scrollA(0.004F, 0.02F).uvB(1.4F, 0.9F).scrollB(-0.003F, 0.012F).warp(0.35F).edge(0, 0).edgeSoft(0.08F).soft(0).alpha(0.95F);
            d.at(at).cloth(film, 40, 10, (u, v, q) -> {
                float an = u * Mth.TWO_PI, inner = Math.max(1 - fill, open * 0.86F), rr = Mth.lerp(v, inner, 0.97F) * k * beat;
                float ripple = 0.13F * Mth.sin(rr * 5.2F - age * 0.9F + an * 2) * fill + open * (1 - v) * 1.1F * (0.6F + 0.4F * Mth.sin(an * 5 + seed));
                float x = Mth.cos(an) * rr, y = Mth.sin(an) * rr;
                q.set((float) (r.x * x + f.x * ripple), y, (float) (r.z * x + f.z * ripple));
                q.heat = 0.35F + 0.75F * Mth.clamp(Mth.sin(rr * 5.2F - age * 0.9F + an * 2 + 0.9F), 0, 1);
                q.erode = Mth.clamp((1 - v) * 0.45F * (0.4F + open) + dry + 0.55F * open * (1 - v), 0, 1);
            });
        });
        // 引く穂の先から、墨が千切れて散る
        c.every(CLOSED + 1, i -> {
            if (i < DRAW) return;
            Vec3 a = rim(at, r, drawn(i)), b = rim(at, r, drawn(i + 1));
            SumiInk.drops(c, b, 0.14F, b.subtract(a).normalize(), 34, 0.10F, 0.46F, 0.04F, 0.12F, 6);
            if (i % 2 == 0) SumiInk.mist(c, b, 0.2F, Vec3.ZERO, 0.3F, 0.6F, 1, 0.35F);
        });
        // 輪の下縁から垂れる
        c.every(70, i -> {
            if (i < CLOSED || i % 3 != 0) return;
            Vec3 p = at.add(r.scale(c.rand(-1.5F, 1.5F)));
            float x = (float) p.subtract(at).dot(r), y = -Mth.sqrt(Math.max(0, k * k - x * x));
            SumiInk.drops(c, p.add(0, y - 0.1, 0), 0.05F, new Vec3(0, -1, 0), 10, 0, 0.04F, 0.05F, 0.11F, 2);
        });
        SumiInk.stain(c, at.subtract(0, k, 0), 1.8F, 160);
    }

    private static void stage(FxContext c) {
        Vec3 at = c.pos, f = c.dir;
        Stage.sky(at.add(f.scale(8)), 90, WASHI, 10, 92, 34).glowAt(at.add(f.scale(60)).add(0, 26, 0));
        if (!c.mine() || !(c.entity() instanceof LivingEntity e)) return;
        CutList cuts = CutList.of(e, JutsuRank.A);
        Supplier<Vec3> head = () -> {
            Ryuu y = LIVE.get(e);
            return y == null || y.gone() ? at.add(0, 0.6, 0) : y.face();
        };
        // 輪越しに、息を詰めて引く術者。次いで、昇る龍を見上げる
        cuts.cut(THRUST - 1).from(cuts.me(1.7, 1.0, 9.4)).to(cuts.me(0.9, 1.1, 8.6)).look(cuts.me(0, 2.0, 1.5)).lookTo(cuts.me(0, 2.3, 1.5)).fov(-0.04F, -0.10F).roll(-2, 1);
        cuts.cut(19).from(cuts.me(-4.8, 0.7, 7.6)).to(cuts.me(-5.8, 0.9, 7.0)).look(head).fov(0.10F, 0.20F).roll(4, -2);
        cuts.out(9);
        cuts.gaze(DRAW, 6, () -> at, 0.45F, 0, 0).gaze(THRUST + 2, 5, head, 0.42F, 2, 0.3F).gaze(THRUST + 13, 10, null, 0);
        cuts.play();
        c.after(THRUST, () -> Stage.kage(SHIRO, () -> at));
        c.after(THRUST - 3, () -> Stage.hush(3));
    }

    /** 膜を破って、墨が前へ噴く */
    private static void birth(FxContext c) {
        Vec3 at = c.pos, f = c.dir, r = f.cross(SumiInk.UP);
        FxStyle ink = SumiInk.brush(SumiInk.KOI, 0.9F, 0.05F), kami = SumiInk.brush(SumiInk.KAMI, 0.9F, 0.06F).lit(0.7F).alpha(0.55F);
        int seed = c.random.nextInt(999);
        FxScreen.shake(0.5F, 10, at, 30);
        c.draw(15, (d, t, age) -> {
            float k = CoreCurve.out((age + 1) / 4F), gone = CoreCurve.smooth((age - 3) / 11F);
            for (int i = 0; i < 20; i++) {
                float h = Mth.frac(Mth.sin(seed + i * 12.99F) * 437.5F), an = (i + 0.7F * h) * Mth.TWO_PI / 20, rr = EnsouBokuryuu.RING * (0.45F + 0.4F * h);
                Vec3 p = at.add(r.scale(Mth.cos(an) * rr)).add(0, Mth.sin(an) * rr, 0), out = f.scale(0.9 + h).add(r.scale(Mth.cos(an) * 0.9)).add(0, Mth.sin(an) * 0.9, 0);
                float len = (1.4F + 2.2F * h * h) * k;
                for (int j = 0; j < 2; j++) d.at(p).face(out).rotZ(an * Mth.RAD_TO_DEG).petal((j == 0 ? kami : ink).erode(gone), len * (j == 0 ? 0.95F : 1), j == 0 ? 0.36F : 0.27F, 0, -26 - 40 * gone, 0.5F, 0, gone);
            }
        });
        SumiInk.drops(c, at, 1.3F, f.add(0, 0.5, 0), 40, 0.25F, 1.0F, 0.05F, 0.18F, 56);
        SumiInk.mist(c, at.add(f), 1.3F, f.scale(0.16), 0.8F, 1.7F, 10, 0.55F);
        c.debris(at.subtract(0, EnsouBokuryuu.RING, 0), f.add(0, 0.8, 0), 0.9F, 0.34F, 14, 0.09F);
        for (int i = 0; i < 9; i++) SumiInk.stain(c, at.add(f.scale(c.rand(0.5F, 5F))).add(r.scale(c.rand(-2.6F, 2.6F))).subtract(0, EnsouBokuryuu.RING - 0.4, 0), c.rand(0.5F, 1.5F), 180);
    }

    /** 巻かれる獲物の足元から、墨の筋が渦を巻いて昇る */
    private static void coil(FxContext c) {
        int n = (int) c.param(0, 26);
        float high = c.param(1, 6);
        // 獲物を捕えた時だけ、三枚目。地に伏せて、巻き上げと叩きつけを見上げる
        if (c.mine() && c.entity() instanceof LivingEntity e) {
            CutList cuts = CutList.of(e, JutsuRank.A);
            Vec3 at = c.pos;
            int s = cuts.side(at, 7.0, 1.0, 6.4);
            cuts.cut(n + 18).from(cuts.aim(at, 7.0 * s, 1.0, 6.4)).to(cuts.aim(at, 5.4 * s, 1.4, 6.6)).look(CutList.at(at.add(0, high * 0.80, 0))).lookTo(CutList.at(at.add(0, 2.7, 0))).fov(0.08F, 0.12F).roll(-3 * s, 2 * s).free();
            cuts.out(10).play();
        }
        c.draw(n, (d, t, age) -> {
            FxStyle s = SumiInk.brush(SumiInk.USU, 0.9F, 0.12F).uvA(3, 0.8F).scrollA(-0.05F, 0).alpha(0.55F).erode(0.15F + 0.6F * CoreCurve.smooth((t - 0.6F) / 0.4F));
            for (int i = 0; i < 2; i++) {
                float h = high * CoreCurve.smooth(t * 1.3F) + 1, tw = i * 180;
                d.at(c.pos).rotY(tw + age * 24).cloth(s, 30, 3, (u, v, q) -> {
                    float an = u * 9.5F, rr = 2.3F - 0.7F * u;
                    q.set(Mth.cos(an) * rr, u * h + (v - 0.5F) * 0.5F, Mth.sin(an) * rr);
                    q.erode = Math.abs(u * 2 - 1) * 0.6F;
                });
            }
        });
        c.every(n, i -> {
            if (i % 2 == 0) SumiInk.drops(c, c.pos.add(0, high * i / n, 0), 1.6F, SumiInk.UP, 80, 0.10F, 0.35F, 0.05F, 0.13F, 5);
        });
    }

    /** 天から叩きつける。墨の王冠が二重に立ち、辺り一面へ染みが飛ぶ */
    private static void slam(FxContext c) {
        Vec3 at = c.pos;
        int seed = c.random.nextInt(999);
        FxStyle ink = SumiInk.brush(SumiInk.KOI, 0.8F, 0.05F), wash = SumiInk.brush(SumiInk.USU, 0.8F, 0).edge(0, 0).alpha(0.7F), wet = SumiInk.brush(SumiInk.KOI, 1.0F, 0).edge(0, 0), hikari = SumiInk.brush(SumiInk.KAMI, 0.9F, 0).edge(0, 0).lit(0.6F).alpha(0.7F), shu = SumiInk.brush(FudeMoji.SHU, 0.9F, 0.06F);
        FxScreen.shake(1.0F, 16, at, 44);
        if (c.mine()) FxScreen.impact(2, true);
        // 芯から噴き上がる墨の柱。外へ反って砕ける
        c.draw(26, (d, t, age) -> {
            for (int i = 0; i < 34; i++) {
                float h = Mth.frac(Mth.sin(seed + i * 78.23F) * 437.5F), q = Mth.frac(h * 17.3F), late = 1.8F * q;
                float k = CoreCurve.out((age + 1 - late) / 5F), gone = CoreCurve.smooth((age - 6 - 4 * q) / 13F);
                if (k <= 0) continue;
                float len = (2.8F + 4.6F * h) * k, lean = 8 + 34 * q + 22 * gone;
                FxStyle s = (i % 6 == 0 ? shu : i % 4 == 1 ? wash : ink).erode(gone);
                d.at(at.subtract(0, 0.4, 0)).rotY(i * 360F / 34 + 40 * h).move(0, 0, 0.5F + 1.2F * q).rotX(lean).petal(s, len, 0.20F + 0.22F * q, 0, 26 + 40 * gone, 0.5F, 0, gone);
            }
        });
        c.draw(22, (d, t, age) -> {
            float k = CoreCurve.out((age + 1) / 4.5F), gone = CoreCurve.smooth((age - 5) / 15F);
            splash(d, wet, at, 1.0F, k, gone, seed, 0);
            splash(d, hikari, at, 0.955F, k, gone, seed, 0.70F);
            splash(d, wash, at, 0.62F, CoreCurve.out((age + 0.5F) / 6F) * 1.25F, gone, seed + 71, 0);
            SumiInk.crown(d, shu, at, 2.7F, CoreCurve.out((age - 0.5F) / 4F), CoreCurve.smooth((age - 3) / 9F), seed + 19);
            FxStyle wave = SumiInk.brush(SumiInk.KOI, 0.8F, 0.34F).uvA(6, 0.8F).erode(0.34F + 0.66F * CoreCurve.smooth(age / 15F));
            float rr = 1 + 7.5F * CoreCurve.out(age / 15F);
            if (age < 15) d.at(at.add(0, 0.05, 0)).wave(wave, rr, 1.5F, 0.30F * (1 - age / 15F));   // 高く立てると、王冠の下に皿が浮いて見える
        });
        SumiInk.drops(c, at.add(0, 0.4, 0), 0.9F, SumiInk.UP, 62, 0.25F, 1.3F, 0.06F, 0.24F, 140);
        SumiInk.mist(c, at.add(0, 0.8, 0), 2.0F, new Vec3(0, 0.05, 0), 1.0F, 2.3F, 16, 0.6F);
        c.debris(at.add(0, 0.2, 0), SumiInk.UP, 0.9F, 0.55F, 26, 0.12F);
        SumiInk.stain(c, at, 5.4F, 260);
        for (int i = 0; i < 18; i++) {
            float an = c.rand(0, Mth.TWO_PI), rr = c.rand(2.5F, 8F);
            c.after((int) (rr * 0.9F), () -> SumiInk.stain(c, at.add(Mth.cos(an) * rr, 0, Mth.sin(an) * rr), c.rand(0.4F, 1.5F), 220));
        }
    }

    /** 墨の王冠。落ちた所から濡れた壁が立ち、縁が何本もの舌に伸びて外へ倒れ、先から千切れる */
    private static void splash(FxDraw d, FxStyle s, Vec3 at, float size, float k, float gone, int seed, float dry) {
        int n = 15;
        float[] mid = new float[n], tall = new float[n], wide = new float[n];
        for (int i = 0; i < n; i++) {
            float h = Mth.frac(Mth.sin(seed + i * 12.99F) * 437.5F), h2 = Mth.frac(h * 61.7F);
            mid[i] = (i + 0.7F * (h - 0.5F)) / n;
            tall[i] = 0.9F + 3.3F * h * h + (i % 4 == 0 ? 0.9F : 0);
            wide[i] = (0.20F + 0.20F * h2) / n;
        }
        int cols = 14, rows = 120;
        d.at(at.subtract(0, 0.3, 0)).cloth(s.uvA(0.8F, 9).erode(0), cols, rows, (u, v, o) -> {
            float a = v * Mth.TWO_PI, tongue = 0, side = 0;
            for (int i = 0; i < n; i++) {
                float x = v - mid[i];
                x -= Math.round(x);
                // 舌は根が太く、先へ細る
                float w = Math.max(0, 1 - Math.abs(x) / (wide[i] * 1.9F)), t = tall[i] * w * w * (3 - 2 * w);
                if (t > tongue) {
                    tongue = t;
                    side = x;
                }
            }
            float h = (0.9F + tongue) * k * size, lean = u * u * (0.5F + 0.42F * tongue) * (1 + 1.1F * gone);
            float r = (0.8F + 2.2F * k + lean) * size, sag = gone * u * u * h * 0.65F;
            // 先は互いに寄って、尖った滴になる
            a -= side * Mth.TWO_PI * 0.35F * u * u;
            o.set(Mth.cos(a) * r, h * u * (1.25F - 0.25F * u) - sag, Mth.sin(a) * r);
            o.erode = Mth.clamp(dry + gone * 1.2F + u * u * 0.25F * (1 - Math.min(1, tongue)), 0, 1);
            o.heat = 0.65F + 0.55F * u;
        });
    }

    // ------------------------------------------------------------ 龍

    private static final class Ryuu extends BodyFx<JutsuSerpent> {
        private final FxModel head = new FxModel("jutsu/bokuryuu").play("fly").wind(0.6F);
        private final FxModel tail = new FxModel("jutsu/bokuryuu_o").wind(0.6F);
        private final FxModel fore = new FxModel("jutsu/enryuu_ashi").play("drift", 1F), hind = new FxModel("jutsu/enryuu_ashi").play("drift", 0.9F);
        private final FxSerpent body;
        private final float girth;
        private int phase;
        private boolean drawn;
        private Vec3 face;
        private final Vec3 born;
        private final FxStyle brushTip = tail.plain();
        /** 尾が輪から抜けた度合い。抜けきるまでは見せない（術者の目の前を塞がない） */
        private float out;

        Ryuu(JutsuSerpent e) {
            super(e);
            girth = e.radius();
            face = born = e.position();
            FxStyle mane = FxSerpent.skin("jutsu/bokuryuu_tategami", FudeMoji.SHU).heat(1.15F), hair = SumiInk.brush(SumiInk.KOI, 0.9F, 0).edge(0, 0);
            body = new FxSerpent(e.length(), girth).girth(FxSerpent.DRAGON)
                .back(FxSerpent.skin("jutsu/bokuryuu_se", BOKU).heat(1.1F))
                .belly(FxSerpent.skin("jutsu/bokuryuu_hara", HARA).heat(1.1F))
                .fin(new FxSerpent.Fin(mane).height(girth * 1.5F).range(0F, 0.95F).rake(0.9F).flutter(0.18F, 1.6F, 0.24F).tile(girth * 4.2F))
                .fin(new FxSerpent.Fin(mane).angle(24).height(girth * 1.15F).range(0F, 0.55F).rake(1.1F).flutter(0.20F, 1.4F, 0.26F).tile(girth * 3.6F))
                .fin(new FxSerpent.Fin(mane).angle(-24).height(girth * 1.15F).range(0F, 0.55F).rake(1.1F).flutter(0.20F, 1.4F, 0.26F).tile(girth * 3.6F))
                .fin(new FxSerpent.Fin(hair).angle(112).height(girth * 0.6F).range(0.04F, 0.9F).rake(1.6F).flutter(0.26F, 1.8F, 0.30F).tile(girth * 3F).fray(1F))
                .fin(new FxSerpent.Fin(hair).angle(-112).height(girth * 0.6F).range(0.04F, 0.9F).rake(1.6F).flutter(0.26F, 1.8F, 0.30F).tile(girth * 3F).fray(1F))
                .head(head, head.plain())
                .tail(tail, 1F, brushTip)
                .attach(fore, 0.20F, 0F, 1.05F, fore.skin(BOKU))
                .attach(hind, 0.60F, 0F, 1.0F, hind.skin(BOKU))
                .swim(girth * 0.6F, e.length() * 0.42F, 0.16F);
            LIVE.values().removeIf(Ryuu::gone);
            if (e.getOwner() != null) LIVE.put(e.getOwner(), this);
            LoopSound.follow(e, "hiden.ensou.swim", 2.0F, () -> !e.ending()).fade(3, 8);
        }

        boolean gone() {
            return e.isRemoved();
        }

        Vec3 face() {
            return face;
        }

        @Override
        protected void update() {
            int now = (int) e.fxParam();
            if (now != phase) {
                phase = now;
                if (now == EnsouBokuryuu.ROAR) {
                    head.play("roar");
                    c.after(4, this::roar);
                } else if (now == EnsouBokuryuu.COIL || now == EnsouBokuryuu.DIVE) head.play("bite");
                if (now == EnsouBokuryuu.POURING) pour();
                if (now == EnsouBokuryuu.COIL) FxScreen.shake(0.35F, 8, e.position(), 30);
            }
            if (!drawn || phase == EnsouBokuryuu.POURING) return;
            boolean dying = e.ending();
            float len = body.shown();
            Vec3 v = e.velocity();
            // 体から千切れる墨。通った空には薄墨の尾が残る
            for (int i = 0; i < (dying ? 6 : 2); i++) {
                float s = c.rand(0, len);
                SumiInk.drops(c, body.at(s), body.radiusAt(s), v.scale(0.4).add(0, 0.1, 0), 80, 0.03F, dying ? 0.34F : 0.16F, 0.05F, 0.14F, dying ? 8 : 3);
            }
            if (age % 2 == 0) SumiInk.mist(c, body.at(Math.max(0, len - 2)), girth * 0.6F, v.scale(0.06), 0.5F, 1.1F, dying ? 4 : 1, 0.42F);
            if (dying) for (int i = 0; i < 2; i++) SumiInk.stain(c, body.at(c.rand(0, len)), c.rand(0.4F, 1.2F), 160);
            if (age % 7 == 0 && !dying) SumiInk.stain(c, body.at(c.rand(0, len)), c.rand(0.25F, 0.6F), 120);
            if (!dying && age > 4 && age % 4 == 0) FxScreen.shake(0.10F, 5, e.position(), 14);
        }

        /** 流れ込む胴に押されて、口から墨が噴き続ける */
        private void pour() {
            Vec3 at = e.position().add(0, 0.6, 0);
            c.every(11, i -> {
                SumiInk.drops(c, at, 0.8F, SumiInk.UP, 40, 0.35F, 1.15F, 0.06F, 0.20F, 12);
                if (i % 2 == 0) SumiInk.mist(c, at, 1.2F, new Vec3(0, 0.10, 0), 0.8F, 1.6F, 2, 0.5F);
            });
        }

        /** 吼え声が、墨の輪になって口から走る */
        private void roar() {
            FxScreen.shake(0.4F, 10, e.position(), 40);
            c.draw(13, (d, t, age) -> {
                Vec3 m = head.at("mouth");
                if (m == null) return;
                d.warpRing(m, girth * 8, t, 0.16F, 1.2F * (1 - t));
                FxStyle s = SumiInk.brush(SumiInk.USU, 0.9F, 0.10F).uvA(5, 0.8F).alpha(0.7F).erode(0.15F + 0.85F * CoreCurve.smooth(t));
                float r = girth * (0.9F + 3.4F * CoreCurve.out(t));
                d.at(m.add(body.heading().scale(girth * (0.8 + 2.4 * CoreCurve.out(t))))).standOn(body.heading()).lathe(s, 36, 2, (u, v, o) -> o.set(r + girth * 0.7F * v, girth * 0.3F * v, 1, 1));
            });
            Vec3 m = head.at("mouth");
            if (m != null) SumiInk.drops(c, m, 0.4F, body.heading(), 34, 0.25F, 0.8F, 0.05F, 0.15F, 22);
        }

        @Override
        public void render(FxDraw d, float partial) {
            if (out < 1 && drawn && body.shown() > e.length() * 0.98F) out = Math.max(out, Mth.clamp((float) (body.at(e.length() * 0.95F).distanceTo(born) - 2.5) / 2.5F, 0, 1));
            brushTip.erode(1 - out);
            body.follow(e, partial).dying(CoreCurve.smooth(e.fade(partial))).draw(d);
            drawn = true;
            face = e.at(partial);
            if (e.ending()) return;
            // 熾火の目。走れば尾を引く
            for (String s : new String[] {"eye_r", "eye_l"}) {
                Vec3 p = head.at(s);
                if (p == null) continue;
                d.billboard(FxStyle.glow().ramp(FxRamp.stops(0F, 0x5A1206, 0.5F, 0xE8601C, 1F, 0xFFE9A8)).glow(0.7F).bloom(0.35F).alpha(0.55F), p, girth * 0.22F, 0);
            }
        }
    }
}
