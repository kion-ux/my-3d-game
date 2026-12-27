package dev.kiso.ninkai.client.jutsu.mokuton;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.Sky;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.ChargeFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.mokuton.Daijukai;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Vector3f;

/**
 * 題: 四季図屏風。一粒の種が千年の桜になり、一年が八秒で過ぎる。主役は、春夏秋冬を生き通す四十余ブロックの大桜。
 * 流れ: 握った手から種が落ち、音が消える(0〜14) → 芽がひとつ、根が走る(〜26) → 春: 幹が天へ裂け伸び、日と月が駆け、ひと息で満開(48) → 夏(66): 深い緑、木漏れ日、根が敵を抱き上げる(78) → 秋(106): 風が一陣、森を火のように染め、葉が刃の嵐になる → 冬(146): 最後の一葉、雪、無音 → 根の冬芽が閉じる(176) → 土へ還り、芽がひとつ残る。
 * 見せ場: 満開の瞬間、木漏れ日の柱、森を渡る紅の波、白い空に墨の枝だけの冬。
 */
final class DaijukaiFx {
    private static final int OCHI = Daijukai.OCHI, HARU = Daijukai.HARU, HANA = Daijukai.HANA, NATSU = Daijukai.NATSU, NE = Daijukai.NE, AKI = Daijukai.AKI, CHIRU = Daijukai.CHIRU, FUYU = Daijukai.FUYU, UCHI = Daijukai.UCHI, KAERU = Daijukai.KAERU, OWARI = Daijukai.OWARI;

    // 空: 明け方 / 花曇りの春 / 盛夏 / 茜の秋 / 雪空の冬 / 駆けぬける夜
    private static final SkyTone YOAKE = SkyTone.of(0x141C3C, 0x3A4A7C, 0xE8A888).cloud(0.35F, 0x2A3560, 0xF0B89A).stars(0.35F).glow(0xFFC79A, 0.5F).land(0x8C9CD0, 0.55F, 0.22F).dim(0.42F).haze(0.2F);
    private static final SkyTone HARU_SORA = SkyTone.of(0x3F80C8, 0x8CBCE6, 0xF4CBD6).cloud(0.38F, 0xB9A6C6, 0xFCEFF2).glow(0xFFEBD0, 0.30F).land(0xFFE8EA, 0.40F, 0.20F).haze(0.06F);
    private static final SkyTone NATSU_SORA = SkyTone.of(0x0E4FA8, 0x3C92E0, 0xBDE8FA).cloud(0.40F, 0x8DB6D8, 0xFFFFFF).glow(0xFFFBE0, 0.6F).land(0xD8F2C8, 0.40F, 0.20F).dim(0.10F);
    private static final SkyTone AKI_SORA = SkyTone.of(0x2C1838, 0xA83A20, 0xFFB04A).cloud(0.55F, 0x5A2030, 0xFFC36A).streak(0xE0571E, 0.35F).glow(0xFFD27A, 0.8F).land(0xFFB070, 0.62F, 0.26F).dim(0.16F).haze(0.15F);
    private static final SkyTone FUYU_SORA = SkyTone.of(0xB4BCC8, 0xDCE1E7, 0xF6F7F8).cloud(0.55F, 0xC2C9D3, 0xF8FAFB).glow(0xFFFFFF, 0.25F).land(0xDCE6F6, 0.70F, 0.30F).dim(0.06F).haze(0.55F);
    private static final SkyTone YORU = SkyTone.of(0x060A20, 0x131D48, 0x34487E).cloud(0.30F, 0x0C1434, 0x5C76BC).stars(0.9F).glow(0xC8D8FF, 0.5F).land(0x6C86D0, 0.70F, 0.22F).dim(0.52F);

    private static final Kage TOJI = Kage.of(0xF4F6F8, 0x0B0D12, 0xAEBBD0, 2).then(0x0B0D12, 0xF4F6F8, 0xFFFFFF, 1);

    // 森の光: 日 / 天 / 地 / 靄 / 影 / 樹皮3段
    private static final Mori.Iro I_YOAKE = Mori.Iro.of(0xFFC69A, 0.55F, 0x5E6E9E, 0x2C3048, 0x4A5480, 0.006F, 0x767CA0, 0x17100F, 0x4C372C, 0x957A5E).cover(0.5F, 0, 0.10F);
    private static final Mori.Iro I_HARU = Mori.Iro.of(0xFFF0D6, 0.95F, 0xA8B8DC, 0x86707A, 0xD8CCE0, 0.0042F, 0x7C86AC, 0x1A1110, 0x5A4036, 0xB09178).cover(0.55F, 0, 0.20F);
    private static final Mori.Iro I_NATSU = Mori.Iro.of(0xFFF6CE, 1.35F, 0x9CC8B4, 0x5E7E48, 0x7CBC9C, 0.0060F, 0x8CB8A6, 0x100D0A, 0x4A3626, 0x9C7C56).cover(1F, 0, 1.0F);
    private static final Mori.Iro I_AKI = Mori.Iro.of(0xFFB060, 1.30F, 0xAE7C8C, 0x8E4A2C, 0xD8773C, 0.0065F, 0xA0727C, 0x140C0C, 0x54362A, 0xB4845A).cover(0.35F, 0, 0.75F);
    private static final Mori.Iro I_FUYU = Mori.Iro.of(0xE8EEFA, 0.35F, 0xB4BECC, 0xA8AEBA, 0xE4E8EE, 0.0070F, 0xB2BACA, 0x050508, 0x151418, 0x3E3B40).cover(0, 1F, 0.0F);
    private static final Mori.Iro I_YORU = Mori.Iro.of(0x9CB4F0, 0.42F, 0x2C3A68, 0x141A34, 0x18214A, 0.007F, 0x6A74A0, 0x0C0B10, 0x2C2A38, 0x5E5E78).cover(0.5F, 0, 0.12F);

    static final FxRamp SAKURA = FxRamp.stops(0F, 0x8E3458, 0.22F, 0xD0708F, 0.45F, 0xF4AEC2, 0.72F, 0xFFDDE6, 1F, 0xFFFAFA);
    static final FxRamp AOBA = FxRamp.stops(0F, 0x0C2412, 0.25F, 0x1F5426, 0.5F, 0x3F8A30, 0.75F, 0x8FC44A, 1F, 0xE6F6A8);
    static final FxRamp MOMIJI = FxRamp.stops(0F, 0x3E060C, 0.22F, 0x8E1410, 0.45F, 0xD63A16, 0.7F, 0xF98A2C, 1F, 0xFFE28A);
    static final FxRamp TSUCHI = FxRamp.stops(0F, 0x22160E, 0.25F, 0x4A3322, 0.5F, 0x755639, 0.75F, 0x9C7B54, 1F, 0xCDB28A);
    static final FxRamp YUKI = FxRamp.stops(0F, 0x8A96B0, 0.3F, 0xBCC6D8, 0.6F, 0xE4EAF2, 1F, 0xFFFFFF);
    private static final FxRamp HI = FxRamp.stops(0F, 0xD88A3A, 0.4F, 0xFFD88A, 0.75F, 0xFFF4D0, 1F, 0xFFFFFF), TSUKI = FxRamp.stops(0F, 0x7C90C4, 0.4F, 0xBFD0F2, 0.75F, 0xEAF2FF, 1F, 0xFFFFFF);

    /** いま生きている森。根の檻が季節の光を借りる */
    static final List<Shiki> LIVE = new ArrayList<>();

    private DaijukaiFx() {}

    static void register() {
        FxRegistry.registerEntity("mokuton/daijukai/mori", (JutsuZone e) -> new Shiki(e));
        FxRegistry.register("mokuton/daijukai/ne", DaijukaiFx::cage);
        FxRegistry.register("mokuton/daijukai/yaiba", DaijukaiFx::blades);
        FxRegistry.register("mokuton/daijukai/tojiru", DaijukaiFx::snap);
        ChargeFx.register("mokuton/daijukai", DaijukaiFx::charge);
    }

    static float hash(int i) {
        return Te.hash(i);
    }

    private static float ramp(float t, float a, float b) {
        return CoreCurve.smooth((t - a) / (b - a));
    }

    // ------------------------------------------------------------ 時の流れ

    /** 日の角度(度)。0=右の地平から昇る 90=真上 180=左へ沈む。一日ごとに 360 進む */
    private static final float[][] HIGURE = {{0, -14}, {OCHI, -8}, {HARU, 36}, {HANA, 720 + 116}, {NATSU - 5, 720 + 128}, {NATSU - 1, 1080 + 74}, {AKI - 7, 1080 + 90}, {AKI - 3, 1440 + 148}, {FUYU - 3, 1440 + 160}, {FUYU, 1800 + 66}, {OWARI, 1800 + 84}};

    static float day(float t) {
        for (int i = 1; i < HIGURE.length; i++) if (t <= HIGURE[i][0]) {
            float k = (t - HIGURE[i - 1][0]) / (HIGURE[i][0] - HIGURE[i - 1][0]);
            float gap = HIGURE[i][1] - HIGURE[i - 1][1];
            return HIGURE[i - 1][1] + gap * (gap > 200 ? k * k * (3 - 2 * k) : k);
        }
        return HIGURE[HIGURE.length - 1][1];
    }

    /** 季節の重み。春の前(明け方) 春 夏 秋 冬 */
    private static void iro(Mori.Iro o, float t) {
        o.set(I_YOAKE).mix(I_HARU, ramp(t, HARU - 2, HARU + 8)).mix(I_NATSU, ramp(t, NATSU - 4, NATSU + 1)).mix(I_AKI, ramp(t, AKI - 5, AKI + 1)).mix(I_FUYU, ramp(t, FUYU - 3, FUYU + 1));
        float s = Mth.sin(day(t) * Mth.DEG_TO_RAD);
        o.mix(I_YORU, t > OCHI ? CoreCurve.smooth(-s * 3.5F + 0.3F) : 0);
        // 沈みぎわは光が落ちる
        o.sun(0.35F + 0.65F * CoreCurve.smooth(Math.abs(s) * 4));
    }

    // ------------------------------------------------------------ 溜め

    /** 四季の葉が一枚ずつ、足もとをゆっくり巡り、合わせた掌へ寄ってくる */
    private static void charge(FxContext c, List<FxNode> nodes, ChargeFx.Level level) {
        if (!(c.entity() instanceof LivingEntity who)) return;
        FxRamp[] iro = {SAKURA, AOBA, MOMIJI, YUKI};
        String[] kind = {"petal_1", "leaf_1", "leaf_3", "ice_snowflake"};
        FxStyle[] st = new FxStyle[4];
        for (int i = 0; i < 4; i++) st[i] = FxStyle.sprite(kind[i]).ramp(iro[i]).glow(0).bloom(0.1F).lit(0.4F).soft(0);
        FxStyle ring = FxStyle.tile("flow", "noise").uvA(9, 1).scrollA(0.004F, 0).uvB(5, 1).calm(0.5F).ramp(TSUCHI).matte().edge(0, 0.42F).edgeSoft(0.4F), light = FxStyle.glow().ramp(FxRamp.stops(0F, 0x1E4A18, 0.5F, 0x9AD450, 1F, 0xFDFFE0)).glow(1).bloom(0.8F);
        nodes.add(c.draw(-1, (d, t, age) -> {
            float k = CoreCurve.smooth(level.at(d.partial()));
            Vec3 at = who.getPosition(d.partial());
            for (int i = 0; i < 44; i++) {
                float h = hash(i * 3), q = hash(i * 7 + 1), an = i * Mth.TWO_PI / 44 + age * (0.030F + 0.05F * k) * (0.8F + 0.4F * h), in = CoreCurve.clamp((k * 1.5F - q * 0.7F)), r = (2.6F + 0.9F * h) * (1 - 0.55F * in), y = 0.15F + 1.5F * in * h + 0.12F * Mth.sin(age * 0.12F + i);
                int s = i & 3;
                float show = CoreCurve.clamp(age / 8 - q);
                d.billboard(st[s].frame((age * (0.35F + 0.3F * h) + i * 3) % 16).erode(1 - show), at.add(Math.cos(an) * r, y, Math.sin(an) * r), (0.13F + 0.09F * q) * (s == 0 ? 0.85F : 1.15F), h * 360);
            }
            d.billboard(light.alpha(0.25F + 0.75F * k), Te.bone(who, "palms", d.partial()), 0.10F + 0.16F * k + 0.02F * Mth.sin(age * 0.6F), 0);
            d.light(at.add(0, 1.3, 0), 5, 0xBEE88A, 0.3F + 0.9F * k);
        }));
    }

    // ------------------------------------------------------------ 森

    /** 木1本の植え場所。x=術者から見た右 z=術者から離れる向き */
    private record Ueru(float x, float z, float tall, float hue) {}

    private static final Ueru[] KIGI = {
        new Ueru(-9.5F, 4.5F, 21, 0.2F), new Ueru(10.5F, 3.0F, 23, 0.8F), new Ueru(-14.5F, -3.5F, 19, 0.6F), new Ueru(14.0F, -5.5F, 21, 0.1F), new Ueru(-7.5F, 14.5F, 22, 0.9F), new Ueru(10.0F, 14.5F, 24, 0.3F),
        new Ueru(-17.0F, 9.5F, 24, 0.4F), new Ueru(18.0F, 8.5F, 22, 0.7F), new Ueru(-9.0F, -14.5F, 17, 0.15F), new Ueru(9.5F, -16.0F, 18, 0.85F), new Ueru(-20.5F, 1.0F, 18, 0.75F), new Ueru(21.0F, -0.5F, 19, 0.25F),
        new Ueru(-3.0F, 22.0F, 22, 0.5F), new Ueru(4.5F, -22.5F, 16, 0.4F), new Ueru(-14.0F, 18.0F, 20, 0.1F), new Ueru(17.0F, 17.5F, 20, 0.95F)};
    /** 大桜の植え場所（中心から奥へ） */
    private static final float NUSHI_X = -1.5F, NUSHI_Z = 9.0F;
    /** 木の番号: 走る根 / 冬芽の大根 / 大桜 / ほかの木 */
    private static final int HASHIRI = 0, FUYUME = 1, NUSHI = 2, HOKA = 3;

    static final class Shiki extends BodyFx<JutsuZone> {
        Mori mori;
        private Vec3 mid, fwd, side, me, tane;
        private FxGround land;
        private double room;
        private float full;
        private final float[] late = new float[Mori.MAX], tall = new float[Mori.MAX];
        private boolean over;
        private float overAt;
        private FxStyle hi, tsuki, kasa, seed, water, beam;

        Shiki(JutsuZone e) {
            super(e);
            LIVE.add(this);
        }

        private void begin() {
            mid = e.position();
            fwd = Daijukai.fwd(e.fxParam());
            side = new Vec3(-fwd.z, 0, fwd.x);
            double gap = Daijukai.gap(e.fxParam());
            LivingEntity who = e.owner();
            me = who == null ? mid.subtract(fwd.scale(gap)) : who.position();
            land = FxGround.around(c.level, mid, 27);
            Vec3 t0 = me.add(fwd.scale(0.75)).add(side.scale(0.28));
            tane = new Vec3(t0.x, ground(t0), t0.z);
            // 天井の下では、天井に収まる森になる
            HitResult up = c.level.clip(new ClipContext(mid.add(0, 1.5, 0), mid.add(0, 48, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
            room = up.getType() == HitResult.Type.MISS ? 48 : up.getLocation().y - mid.y;
            full = (float) Mth.clamp(room / 44, 0.22, 1);
            plant();
            skies();
            styles();
            if (who != null) cuts(who);
            scenery(who);
        }

        private double ground(Vec3 p) {
            double y = land.height(p.x, p.z);
            return Double.isNaN(y) || Math.abs(y - mid.y) > 9 ? mid.y : y;
        }

        /** 森の座標（右, 奥）→ 世界の地面 */
        private Vec3 spot(double x, double z) {
            Vec3 p = mid.add(side.scale(x)).add(fwd.scale(z));
            return new Vec3(p.x, ground(p), p.z);
        }

        private void plant() {
            mori = new Mori(mid, (float) Daijukai.R);
            mori.shadows = true;
            mori.tall = 44 * full;
            mori.windDir = side;
            int seedNo = e.seed();
            List<Vec3> at = new ArrayList<>();
            List<Float> big = new ArrayList<>();
            Vec3 nushi = spot(NUSHI_X, NUSHI_Z);
            mori.base[HASHIRI] = tane;
            mori.base[FUYUME] = spot(0, 0);
            mori.base[NUSHI] = nushi;
            tall[NUSHI] = full * 1.14F;
            mori.hue[NUSHI] = 0.28F;
            late[NUSHI] = 0;
            int n = HOKA;
            for (int i = 0; i < KIGI.length; i++) {
                Ueru u = KIGI[i];
                Vec3 p = spot(u.x + (hash(seedNo % 997 + i * 5) - 0.5F) * 1.6F, u.z + (hash(seedNo % 991 + i * 9) - 0.5F) * 1.6F);
                // 術者のそば、岩や家の中には生やさない
                if (p.distanceTo(me) < 5 || Math.abs(land.height(p.x, p.z) - mid.y) > 7) continue;
                mori.base[n] = p;
                mori.hue[n] = u.hue;
                tall[n] = u.tall / 18F * Math.max(0.35F, full);
                late[n] = (float) (p.distanceTo(me) * 0.24 + 4 * hash(i * 13 + 2)) - 2;
                n++;
            }
            int trees = n;
            Vec3[] base = mori.base.clone();
            FxGround g = land;
            Vec3 s = side, f = fwd;
            double my = mid.y;
            mori.plant(trees, () -> {
                Ki k = new Ki(seedNo * 31L + 7);
                // 走る根: 種から、それぞれの木の根元へ
                Ki.Shape thin = new Ki.Shape();
                thin.flare = 0;
                for (int i = NUSHI; i < trees; i++) for (int m = 0; m < (i == NUSHI ? 4 : 1); m++) k.vine(HASHIRI, thin, run(k, base[HASHIRI], base[i], g, my, m), null, j -> 0.07F + 0.20F * CoreCurve.smooth(j / 9F) * (1 - 0.6F * j / 26F), 6, 0, 1);
                fuyume(k, thin, base[FUYUME], g, my);
                float sx = (float) s.x, sz = (float) s.z, fx = (float) f.x, fz = (float) f.z;
                k.seed(4).tree(NUSHI, KiGata.nushi(), (x, z) -> dy(g, base[NUSHI], x * sx + z * fx, x * sz + z * fz, my));
                k.turn(sx, sz, fx, fz);
                k.seed(seedNo * 13L + 3);
                Ki.Shape small = KiGata.wakagi();
                for (int i = HOKA; i < trees; i++) {
                    Vec3 b = base[i];
                    k.tree(i, small, (x, z) -> dy(g, b, x, z, my));
                }
                return k;
            });
        }

        private static float dy(FxGround g, Vec3 b, float x, float z, double my) {
            double y = g.height(b.x + x, b.z + z);
            return Double.isNaN(y) || Math.abs(y - my) > 9 ? 0 : (float) (y - b.y);
        }

        /** 地の下を走る根の道筋。背を少しだけ地上に出し、うねりながら進む */
        private static Vector3f[] run(Ki k, Vec3 from, Vec3 to, FxGround g, double my, int m) {
            int n = 26;
            Vector3f[] p = new Vector3f[n + 1];
            Vec3 d = to.subtract(from);
            double len = d.horizontalDistance(), a = k.rnd.nextDouble() * 6.28, w = 0.05 + 0.05 * k.rnd.nextDouble(), q = (m - 1.5) * 0.09 * (m > 0 ? 1 : 0);
            Vec3 s = new Vec3(-d.z / len, 0, d.x / len);
            for (int i = 0; i <= n; i++) {
                double t = i / (double) n, off = Math.sin(t * Math.PI) * (Math.sin(t * 9 + a) * w + q) * len + Math.sin(t * 23 + a) * 0.18;
                Vec3 v = d.scale(t).add(s.scale(off));
                p[i] = new Vector3f((float) v.x, dy(g, from, (float) v.x, (float) v.z, my) + (i == 0 ? -0.05F : 0.03F + 0.10F * (float) Math.sin(t * 31 + a)), (float) v.z);
            }
            return p;
        }

        /** 冬芽: 敵を囲む大根。夏は潮の花のように開き、冬に固く閉じる */
        private static void fuyume(Ki k, Ki.Shape thin, Vec3 b, FxGround g, double my) {
            int many = 9, n = 15;
            float[][] open = {{6.6F, -1.2F}, {6.9F, 0.8F}, {7.8F, 2.4F}, {9.2F, 3.5F}, {10.8F, 3.7F}, {11.9F, 4.3F}, {11.6F, 5.4F}}, shut = {{6.4F, -1.2F}, {6.5F, 1.2F}, {5.9F, 3.4F}, {4.6F, 5.2F}, {2.9F, 6.6F}, {1.3F, 7.6F}, {0.25F, 9.0F}};
            for (int i = 0; i < many; i++) {
                float a = i * Mth.TWO_PI / many + (float) k.rnd.nextDouble() * 0.25F, fat = 0.50F + 0.30F * (float) k.rnd.nextDouble(), far = 0.9F + 0.2F * (float) k.rnd.nextDouble(), ph = (float) k.rnd.nextDouble() * 6;
                Vector3f[] p = new Vector3f[n + 1], q = new Vector3f[n + 1];
                for (int j = 0; j <= n; j++) {
                    float t = j / (float) n * (open.length - 1);
                    int s = Math.min(open.length - 2, (int) t);
                    float f = t - s, r0 = Ki.lerp(open[s][0], open[s + 1][0], f) * far, y0 = Ki.lerp(open[s][1], open[s + 1][1], f), r1 = Ki.lerp(shut[s][0], shut[s + 1][0], f), y1 = Ki.lerp(shut[s][1], shut[s + 1][1], f);
                    float u = j / (float) n, w = 0.10F * Mth.sin(u * 7 + ph), tw = 0.95F * u * u;
                    float x0 = Mth.cos(a + w) * r0, z0 = Mth.sin(a + w) * r0, x1 = Mth.cos(a + w * 0.6F + tw) * r1, z1 = Mth.sin(a + w * 0.6F + tw) * r1;
                    float g0 = dy(g, b, Mth.cos(a) * 6.6F, Mth.sin(a) * 6.6F, my);
                    p[j] = new Vector3f(x0, y0 + g0, z0);
                    q[j] = new Vector3f(x1, y1 + g0 * (1 - u), z1);
                }
                k.vine(FUYUME, thin, p, q, j -> fat * (float) Math.pow(1 - j / (float) n * 0.985F, 0.72), 9, 0, 0.9F);
            }
        }

        // -------------------------------------------------------- 毎tick・毎フレーム

        /** 途中で終わる時（術者が倒れたなど） */
        private void close() {
            if (over) return;
            over = true;
            overAt = age;
        }

        /** 日の通り道の頂点。春と秋は低く（木が逆光になる）、夏は高い */
        private Vec3 arc(float t) {
            float up = Ki.lerp(Ki.lerp(Ki.lerp(0.60F, 0.88F, ramp(t, NATSU - 5, NATSU - 1)), 0.62F, ramp(t, AKI - 7, AKI - 3)), 0.86F, ramp(t, FUYU - 3, FUYU));
            // 満開の一枚だけは、日を背から受けて花を白く輝かせる
            float way = Ki.lerp(1, -1, ramp(t, HANA - 2, HANA - 0.5F) * (1 - ramp(t, NATSU - 5, NATSU - 3)));
            return new Vec3(0, up, 0).add(fwd.scale(Math.sqrt(1 - up * up) * way));
        }

        float time(float partial) {
            return age + partial;
        }

        private void pose(float t) {
            Mori m = mori;
            m.time = t;
            iro(m.iro, t);
            float a = day(t) * Mth.DEG_TO_RAD, up = Mth.sin(a), flip = up < 0 ? -1 : 1;
            // 日は右から昇り、奥へ傾いた弧を描いて左へ沈む。森は逆光になる
            Vec3 arc = arc(t);
            Vec3 l = side.scale(Mth.cos(a) * flip).add(arc.scale(up * flip)).normalize();
            m.sun = l.y < 0.12 ? new Vec3(l.x, 0.12, l.z).normalize() : l;
            float back = ramp(t, KAERU, KAERU + 26);
            if (over) back = Math.max(back, CoreCurve.clamp((t - overAt) / 18));
            m.veil = Math.min(ramp(t, HARU + 2, HARU + 12), 1 - ramp(t, KAERU + 4, KAERU + 22)) * (over ? 1 - CoreCurve.clamp((t - overAt) / 14) : 1) * Ki.lerp(1, 0.55F, ramp(t, FUYU, FUYU + 8));

            m.grow[HASHIRI] = 1.12F * CoreCurve.clamp((t - OCHI - 3) / 12);
            m.crumble[HASHIRI] = ramp(t, HARU + 18, HARU + 40);
            m.grow[FUYUME] = 1.15F * CoreCurve.out((t - NE + 3) / 15);
            // 秋のあいだは息をするだけ。冬、じわりと閉じ、最後の一瞬で噛み合う
            float shut = 0.10F * Mth.sin(t * 0.09F) * ramp(t, NE + 8, NE + 20) + 0.46F * ramp(t, FUYU + 4, UCHI - 3), hit = t - UCHI + 1.5F;
            if (hit > 0) shut = Ki.lerp(shut, 1 + 0.10F * (float) Math.exp(-hit * 0.4F) * Mth.sin(hit * 2.3F), CoreCurve.out(hit / 1.8F));
            m.morph[FUYUME] = shut;
            m.size[FUYUME] = Math.max(0.7F, full);
            m.crumble[FUYUME] = Math.max(ramp(t, KAERU - 2, KAERU + 22), over ? back : 0);
            for (int i = NUSHI; i < m.trees; i++) {
                float d = late[i], s = i == NUSHI ? HARU - 1 : HARU + d;
                // 春: 三度の息で伸びる。夏: 太って天井になる
                float g = i == NUSHI ? 0.36F * ramp(t, s, s + 5) + 0.36F * ramp(t, s + 5, s + 12) + 0.42F * ramp(t, s + 11, s + 21) : 0.40F * ramp(t, s, s + 5) + 0.36F * ramp(t, s + 5, s + 11) + 0.38F * ramp(t, s + 10, s + 18);
                m.grow[i] = g;
                float young = i == NUSHI ? 0.80F : 0.78F, sum = ramp(t, NATSU - 4, NATSU + 12);
                m.size[i] = tall[i] * (Ki.lerp(Ki.lerp(young * 0.70F, young, CoreCurve.clamp(g)), 1, sum)) * (1 + 0.012F * Mth.sin(t * 0.8F + i) * (1 - ramp(t, NATSU + 12, NATSU + 20)));
                m.thick[i] = Ki.lerp(0.70F, 1, sum) * Ki.lerp(1, 0.94F, ramp(t, FUYU, FUYU + 10));
                m.crumble[i] = over ? Math.max(back, m.crumble[i]) : CoreCurve.clamp((t - KAERU - 7 * hash(i * 3)) / (17 + 8 * hash(i * 7)));
            }
            // 葉
            m.open = 0.10F * ramp(t, HARU + 14, HANA - 2) + 0.90F * CoreCurve.clamp((t - HANA) / 7);
            m.leafA = t < AKI ? MoriGl.SAKURA : MoriGl.AOBA;
            m.leafB = t < AKI ? MoriGl.AOBA : MoriGl.MOMIJI;
            m.turn = t < AKI ? CoreCurve.clamp((t - NATSU + 6) / 7) : CoreCurve.clamp((t - AKI) / 12);
            m.sweep = t < AKI ? 0.25F : 1;
            m.shed = t < AKI ? -1 : CHIRU;
            m.shedSpan = 17;
            m.settle = t < AKI ? -1 : FUYU - 17;
            m.bury = ramp(t, FUYU + 16, UCHI - 4);
            float gust = ramp(t, AKI - 2, AKI + 5) * (1 - ramp(t, FUYU - 8, FUYU));
            m.wind = 0.22F + 0.35F * ramp(t, HANA - 1, HANA + 2) * (1 - ramp(t, HANA + 2, HANA + 16)) + 1.05F * gust;
            if (t > FUYU) m.wind *= 1 - 0.85F * ramp(t, FUYU, FUYU + 6);
            // 閉じた時、枝が一度だけ震える
            if (t > UCHI) m.wind += 0.9F * (float) Math.exp(-(t - UCHI) * 0.22F);
        }

        @Override
        protected void update() {
            if (age == 0) begin();
            if (e.ending() && age < OWARI - 24) close();
            pose(time(0));
        }

        @Override
        public void render(FxDraw d, float partial) {
            if (mori == null) return;
            float t = time(partial);
            pose(t);
            heaven(d, t);
            if (t < HARU + 12) seed(d, t);
            if (t > KAERU + 8 && !over) Te.sprout(d, tane, CoreCurve.back((t - KAERU - 16) / 10), t, 0.50F, 1 - ramp(t, OWARI - 10, OWARI));
        }

        @Override
        public void end() {
            over = true;
            LIVE.remove(this);
            if (mori != null) mori.kill();
        }

        private void styles() {
            hi = FxStyle.disc().ramp(HI).glow(0.35F).bloom(0.9F).soft(0);
            tsuki = FxStyle.sprite("tsuki").frame(7).ramp(TSUKI).glow(0.2F).bloom(0.6F).soft(0);
            kasa = FxStyle.glow().ramp(HI).glow(1).bloom(0.4F).soft(0);
            beam = FxStyle.tile("wind", "noise").uvA(2, 1).calm(0.6F).glow(0.8F).bloom(0.3F).soft(0).edge(0.30F, 0.35F).edgeSoft(0.6F);
            seed = FxStyle.tile("noise").uvA(1, 1).calm(0.5F).ramp(FxRamp.stops(0F, 0x2A1408, 0.3F, 0x6B3A16, 0.6F, 0xB87432, 0.85F, 0xEFC27A, 1F, 0xFFF3D0)).glow(0.1F).bloom(0.35F).lit(0.4F).soft(0).solid(true);
            water = FxStyle.brushRing(0.86F, 0.10F).ramp(FxRamp.stops(0F, 0x44602E, 0.4F, 0x9CC46A, 0.8F, 0xE6F6C0, 1F, 0xFFFFFF)).glow(0.35F).bloom(0.4F);
        }

        private void skies() {
            Vec3 top = mid.add(0, 20, 0);
            java.util.function.Supplier<Vec3> sun = () -> Te.cam().add(mori.sun.scale(120));
            Sky[] all = {Stage.sky(top, 130, YOAKE, 5, HARU - 2, 14), null, null, null, null, null};
            c.after(HARU - 4, () -> all[1] = Stage.sky(top, 130, HARU_SORA, 8, NATSU - HARU - 9, 6).glowAt(sun));
            c.after(NATSU - 5, () -> all[2] = Stage.sky(top, 130, NATSU_SORA, 4, AKI - NATSU - 3, 5).glowAt(sun));
            c.after(AKI - 6, () -> all[3] = Stage.sky(top, 130, AKI_SORA, 5, FUYU - AKI - 1, 4).glowAt(sun));
            c.after(FUYU - 4, () -> all[4] = Stage.sky(top, 130, FUYU_SORA, 4, KAERU - FUYU + 8, 40));
            // 夜は、日が沈むたびに駆けぬける
            c.after(OCHI, () -> {
                Sky y = all[5] = Stage.sky(top, 130, YORU, 2, FUYU + 10 - OCHI, 4).glowAt(sun);
                y.power = 0;
                c.every(FUYU + 12 - OCHI, i -> y.power = over ? 0 : 5F * CoreCurve.smooth(-Mth.sin(day(age) * Mth.DEG_TO_RAD) * 3 + 0.3F));
            });
            c.every(OWARI, i -> {
                if (over) for (Sky s : all) if (s != null) s.end();
            });
        }

        /** 空を駆ける日と月。後ろに光の帯を引く */
        private void heaven(FxDraw d, float t) {
            float show = ramp(t, OCHI - 6, OCHI + 6) * (1 - ramp(t, FUYU - 4, FUYU + 2));
            if (show <= 0.01F || room < 40) return;
            Vec3 cam = Te.cam(), arc = arc(t);
            float speed = Math.min(60, day(t + 0.5F) - day(t - 0.5F));
            for (int k = 0; k < 2; k++) {
                float a = (day(t) + k * 180) * Mth.DEG_TO_RAD, up = Mth.sin(a);
                if (up < -0.12F) continue;
                Vec3 dir = side.scale(Mth.cos(a)).add(arc.scale(up)).normalize(), p = cam.add(dir.scale(118));
                float f = show * CoreCurve.clamp((up + 0.10F) * 6);
                FxRamp r = k == 0 ? HI : TSUKI;
                // 速い間は、通った道が筋になって残る
                if (speed > 6) {
                    FxPath way = new FxPath();
                    for (int i = 0; i <= 14; i++) {
                        float b = a - i * 0.045F * speed / 14 * 1.6F;
                        Vec3 q = side.scale(Mth.cos(b)).add(arc.scale(Mth.sin(b))).normalize();
                        way.add(cam.x + q.x * 119, cam.y + q.y * 119, cam.z + q.z * 119, (k == 0 ? 6.5F : 4.2F) * (1 - i / 15F), 1 - i / 14F);
                    }
                    d.ribbon(beam.ramp(r).alpha(0.55F * f), way);
                }
                d.billboard(kasa.ramp(r).alpha((k == 0 ? 0.55F : 0.35F) * f), p, k == 0 ? 34 : 20, 0);
                if (k == 0) d.billboard(hi.alpha(f), p, 6.4F, 0);
                else d.billboard(tsuki.alpha(f), p, 5.6F, 18);
            }
        }

        // -------------------------------------------------------- 情景の粒

        private void scenery(LivingEntity who) {
            Vec3 nushi = mori.base[NUSHI], crown = nushi.add(0, 25 * full, 0);
            // 芽が土を割り、根が四方へ走る
            c.after(OCHI + 1, () -> c.emit("rock_pebble").ramp(c.dustRamp(tane.add(0, 0.5, 0))).matte().at(tane.add(0, 0.05, 0)).ring(0.08F, 0.05F).upward(40).speed(0.04F, 0.09F).gravity(0.012F).bounce(0.3F).life(14, 26).size(0.02F, 0.05F).burst(12));
            c.every(OCHI + 16, i -> {
                float k = (i - OCHI - 3) / 12F;
                if (k <= 0 || k > 1.05F) return;
                for (int n = NUSHI; n < mori.trees; n += 1 + i % 2) {
                    Vec3 p = tane.lerp(mori.base[n], Math.min(1, k));
                    p = new Vec3(p.x, ground(p) + 0.08, p.z);
                    c.emit("rock_pebble").ramp(c.dustRamp(p.add(0, 0.5, 0))).matte().at(p).ring(0.25F, 0.2F).upward(36).speed(0.08F, 0.20F).gravity(0.03F).bounce(0.25F).life(12, 22).size(0.05F, 0.11F).burst(3);
                    if (n % 3 == i % 3) c.emit("smoke_poof_small").ramp(c.dustRamp(p.add(0, 0.5, 0))).matte().soft(0.4F).at(p).upward(60).speed(0.02F, 0.07F).drag(0.9F).life(10, 20).size(0.25F, 0.5F).burst(1);
                }
            });
            // 幹が地を破る
            for (int n = NUSHI; n < mori.trees; n++) {
                Vec3 b = mori.base[n];
                float big = n == NUSHI ? 3.2F : 1.3F;
                int at = Math.max(1, (int) (HARU + (n == NUSHI ? 0 : late[n])));
                c.after(at, () -> {
                    Te.burst(c, b, big, big > 2 ? 22 : 5);
                    if (big > 2) FxScreen.shake(1.1F, 16, b, 50);
                });
            }
            FxScreen.shake(0.25F, HARU, mid, 30);
            // 春: 満開のひと息。花びらが風下へ流れる
            c.after(HANA + 2, () -> {
                Te.leaves(c, "petal_1", SAKURA).at(crown).sphere(12 * full, 0.6F).outward().speed(0.10F, 0.34F).life(60, 120).size(0.14F, 0.26F).inherit(side.scale(0.10)).burst(150);
                FxScreen.shake(0.35F, 8, mid, 40);
            });
            c.every(NATSU + 4, i -> {
                if (i < HANA) return;
                Te.leaves(c, "petal_1", SAKURA).at(mid.add(side.scale(-9)).add(0, 11 * full, 0)).box(16, 8 * full, 16).dir(side.add(0, -0.3, 0), 24).speed(0.06F, 0.16F).life(40, 80).size(0.10F, 0.20F).burst(12);
            });
            // 夏: 光の中を舞う綿毛と、ひと筋の若葉
            c.every(AKI - 2, i -> {
                if (i < NATSU + 2) return;
                if (i % 2 == 0) c.emit(FxStyle.glow()).ramp(FxRamp.stops(0F, 0x4A7A1E, 0.5F, 0xE6F08A, 1F, 0xFFFFF0)).glow(1).bloom(0.6F).at(mid.add(0, 4, 0)).box(16, 5, 16).upward(180).speed(0.01F, 0.03F).turbulence(0.006F, 0.5F).drag(0.98F).life(40, 80).size(0.025F, 0.055F).alpha(Curve.BELL).burst(5);
                if (i % 3 == 0) Te.leaves(c, "leaf_1", AOBA).at(mid.add(0, 14 * full, 0)).box(16, 3, 16).upward(180).speed(0.01F, 0.05F).life(50, 90).size(0.10F, 0.17F).burst(1);
            });
            // 根が地を割る
            c.after(NE - 1, () -> {
                for (int i = 0; i < 9; i++) Te.burst(c, spot(Math.sin(i * 0.698) * 6.6, Math.cos(i * 0.698) * 6.6), 1.7F, 7);
                FxScreen.shake(0.9F, 22, mid, 44);
            });
            // 秋: 一陣の風。刷毛目のような筋と、画面を横切る葉
            FxStyle gust = FxStyle.tile("wind", "smoke").uvA(3, 1).scrollA(-0.06F, 0).uvB(2, 1).calm(0.6F).ramp(FxRamp.stops(0F, 0x6A2418, 0.4F, 0xD87A3A, 0.75F, 0xFFD69A, 1F, 0xFFF8E4)).glow(0.15F).bloom(0.1F).soft(1).edge(0.32F, 0.42F).edgeSoft(0.6F);
            for (int i = 0; i < 14; i++) {
                float h = hash(i * 7 + 1), q = hash(i * 3 + 5), v = 1.5F + 0.9F * hash(i * 11);
                int at = AKI - 2 + (int) (i * 2.1F);
                c.draw(at, 24, (d, t, age) -> {
                    FxPath p = new FxPath();
                    double z = (q - 0.5) * 30, y = 1.6 + h * 20 * full, head = -26 + age * v * 1.6;
                    for (int n = 0; n <= 18; n++) {
                        double x = head - n * 0.95 * v;
                        Vec3 w = mid.add(side.scale(x)).add(fwd.scale(z + 1.6 * Math.sin(x * 0.16 + h * 6)));
                        p.add(w.x, mid.y + y + 0.9 * Math.sin(x * 0.21 + q * 9), w.z, 0.42F * (float) Math.sin(Math.PI * n / 18.0), (float) Math.sin(Math.PI * n / 18.0));
                    }
                    d.ribbon(gust.alpha(0.55F * (1 - t)).erode(t * 0.8F), p);
                });
            }
            c.every(FUYU, i -> {
                if (i < AKI) return;
                Te.leaves(c, "leaf_3", MOMIJI).at(mid.add(side.scale(-8)).add(0, 7 * full, 0)).box(12, 6 * full, 17).dir(side.add(0, -0.12, 0), 20).speed(0.25F, 0.55F).turbulence(0.03F, 0.3F).life(24, 44).size(0.14F, 0.28F).burst(i < AKI + 8 ? 10 : 5);
            });
            // 冬: 音もなく、雪
            c.every(KAERU + 30, i -> {
                if (i < FUYU - 2) return;
                int n = i < UCHI ? 16 : 7;
                c.emit("ice_snowflake").ramp(YUKI).glow(0.12F).bloom(0.1F).lit(0.2F).soft(0).at(mid.add(0, 12 * Math.max(0.5F, full), 0)).box(22, 7, 22).upward(180).speed(0.04F, 0.09F).turbulence(0.005F, 0.3F).drag(0.995F).playSpeed().randomStart().life(70, 130).size(0.05F, 0.13F).alpha(Curve.of(0, 0, 0.1F, 1, 0.9F, 1, 1, 0)).burst(n);
                c.emit(FxStyle.disc()).ramp(YUKI).glow(0.1F).bloom(0).lit(0.2F).at(mid.add(0, 10 * Math.max(0.5F, full), 0)).box(22, 8, 22).upward(180).speed(0.05F, 0.11F).turbulence(0.004F, 0.3F).drag(0.995F).life(60, 110).size(0.025F, 0.06F).alpha(Curve.of(0, 0, 0.1F, 1, 0.9F, 1, 1, 0)).burst(n);
            });
            // 土へ還る: 幹が崩れ、土と枯れ葉が降る
            c.after(KAERU, () -> FxScreen.shake(0.45F, 34, mid, 44));
            c.every(KAERU + 40, i -> {
                if (i < KAERU || i % 2 != 0) return;
                for (int n = NUSHI; n < mori.trees; n++) {
                    if (n != NUSHI && (n + i / 2) % 4 != 0) continue;
                    Vec3 b = mori.base[n];
                    float tl = mori.size[n] * (n == NUSHI ? 24 : 12);
                    // 崩れの波は梢から根もとへ下りる
                    float down = CoreCurve.clamp(1 - (i - KAERU) / 26F), y = tl * (0.12F + 0.88F * down);
                    c.emit("smoke_poof_small").ramp(Te.DUST).matte().soft(0.5F).at(b.add(0, y, 0)).box(1 + tl * 0.42F * down, 1.6F, 1 + tl * 0.42F * down).upward(180).speed(0.05F, 0.14F).gravity(0.006F).drag(0.94F).life(12, 24).size(0.22F, 0.5F).rotation(-40, 40).burst(n == NUSHI ? 16 : 5);
                    c.emit("rock_pebble").ramp(TSUCHI).matte().at(b.add(0, y, 0)).box(1 + tl * 0.42F * down, 1.6F, 1 + tl * 0.42F * down).upward(180).speed(0.04F, 0.16F).gravity(0.03F).bounce(0.2F).life(20, 36).size(0.03F, 0.09F).burst(n == NUSHI ? 26 : 8);
                }
            });
            // 森の力が、芽へ還る
            c.every(KAERU + 34, i -> {
                if (i < KAERU + 6 || i % 2 != 0) return;
                c.emit(FxStyle.glow()).ramp(FxRamp.stops(0F, 0x2A5A1C, 0.5F, 0xB4E86A, 1F, 0xFFFFE8)).glow(1).bloom(0.8F).at(tane.add(0, 0.9, 0)).sphere(2.6F, 0.6F).inward().speed(0.02F, 0.05F).attract(() -> tane.add(0, 0.25, 0), 0.006F, 0.12F).orbit(5).drag(0.96F).life(20, 34).size(0.03F, 0.06F).alpha(Curve.BELL).burst(3);
            });
        }

        // -------------------------------------------------------- カット割り

        private CutList.Spot see(double x, double y, double z) {
            Vec3 p = spot(x, z);
            return CutList.at(p.add(0, y, 0));
        }

        private void cuts(LivingEntity who) {
            float h = full;
            double z0 = -Daijukai.gap(e.fxParam());
            Vec3 hero = mori.base[NUSHI];
            CutList l = CutList.of(who, JutsuRank.S);
            // 一: 握った手から、種がひと粒
            l.cut(OCHI + 1).from(CutList.at(tane.add(fwd.scale(1.75)).add(side.scale(1.15)).add(0, 0.75, 0))).to(CutList.at(tane.add(fwd.scale(1.30)).add(side.scale(0.85)).add(0, 0.42, 0))).look(CutList.at(tane.add(0, 1.05, 0))).lookTo(CutList.at(tane.add(0, 0.18, 0))).fov(-0.10F, -0.22F).ease(CutList::inOut).free();
            // 二: 芽の横を、根が地平へ走る
            l.cut(HARU + 2 - OCHI - 1).from(CutList.at(tane.add(side.scale(0.75)).add(fwd.scale(-1.15)).add(0, 0.42, 0))).to(CutList.at(tane.add(side.scale(0.95)).add(fwd.scale(0.1)).add(0, 0.70, 0))).look(CutList.at(tane.add(fwd.scale(0.9)).add(0, 0.30, 0))).lookTo(CutList.at(hero.add(0, 2.6, 0))).fov(0, 0.12F).ease(CutList::in).free();
            // 三: 春。幹が天へ裂け伸び、日と月が駆ける
            l.cut(HANA - HARU - 3).from(see(5.5, 0.9, -3.5)).to(see(8.0, 2.2, -10.5)).look(CutList.at(hero.add(0, 4, 0))).lookTo(CutList.at(hero.add(0, 15 * h, 0))).fov(0.16F, 0.30F).roll(-5, 0).ease(CutList::linear).free().wipe(Sakuga.Wipe.HARAI, 7, 0xFFC2D2);
            // 四: 満開。術者の肩ごしに、根もとから梢まで見上げながら退く
            l.cut(NATSU - 2 - HANA).from(see(3.0, 0.9, Math.max(z0 + 5.5, -8))).to(see(-0.6, 4.6, z0 - 7.5)).look(CutList.at(hero.add(0, 6 * h, 0))).lookTo(CutList.at(hero.add(0, 15 * h, 0))).fov(0.34F, 0.24F).roll(6, -1).ease(CutList::out).free();
            // 五: 夏。根もとから、緑の天井を見上げて回る
            l.cut(NE + 1 - NATSU + 3).from(see(4.4, 0.8, 3.4)).to(see(1.4, 1.2, -1.6)).look(CutList.at(hero.add(0, 24 * h, 0))).lookTo(CutList.at(hero.add(0, 8 * h, 0))).fov(0.26F, 0.14F).roll(16, -3).ease(CutList::inOut).free().wipe(Sakuga.Wipe.HIKARI, 5, 0xE6FFB4);
            // 六: 足もとから巻きつく根。続けて、逆光の中へ抱き上げられる
            l.cut(9).from(see(-2.7, 1.15, -2.3)).to(see(-2.3, 1.05, -2.9)).look(see(0.1, 0.8, 0.1)).lookTo(see(0.1, 1.9, 0.2)).fov(0.02F, 0.08F).roll(-7, -4).ease(CutList::out).free();
            l.cut(AKI - 4 - NE - 10).from(see(3.6, 1.9, -4.6)).to(see(2.2, 2.3, -6.8)).look(see(0.0, 2.6, 0.6)).lookTo(see(0.0, 4.6, 1.2)).fov(0.10F, 0.20F).roll(4, -1).ease(CutList::linear).free();
            // 七: 秋。紅の波が森を渡るのを、横へ飛びながら見る
            l.cut(CHIRU + 1 - AKI + 4).from(see(-26, 17 * h + 2, -16)).to(see(-7, 21 * h + 2, -29)).look(see(-3, 12 * h, 6)).lookTo(see(1, 13 * h, 6)).fov(0.14F, 0.22F).roll(-6, 3).ease(CutList::inOut).free().wipe(Sakuga.Wipe.KIRI, 6, 0xE0481A);
            // 八: 葉の嵐の内側
            l.cut(FUYU - 3 - CHIRU - 1).from(see(4.6, 1.2, -2.0)).to(see(-1.8, 1.9, -5.0)).look(see(-0.4, 3.6, 0.8)).lookTo(see(0, 4.2, 1.6)).fov(0.18F, 0.24F).roll(5, -5).ease(CutList::linear).free();
            // 九: 冬。白い空に、墨の枝
            l.cut(UCHI - 15 - FUYU + 3).from(see(2.5, 2.2, z0 - 8.5)).to(see(1.5, 2.0, z0 - 6.5)).look(CutList.at(hero.add(0, 13 * h, 0))).fov(0.18F, 0.14F).ease(CutList::linear).free().wipe(Sakuga.Wipe.YABURE, 8, 0xF4F6F9);
            // 十: 真上から。白い雪の上で、墨の花が閉じていく
            l.cut(13).from(see(2.2, 13.5, -3.2)).to(see(0.8, 9.8, -1.4)).look(see(0, 1.0, 0.2)).fov(0.10F, -0.02F).roll(-14, 10).ease(CutList::in).free();
            // 噛み合う瞬間は、低い所から
            l.cut(KAERU + 2 - UCHI + 2).from(see(5.5, 1.3, -12.0)).to(see(4.4, 1.0, -11.0)).look(see(0, 4.6, 0)).lookTo(see(0, 5.4, 0)).fov(0.02F, -0.04F).ease(CutList::inOut).free();
            // 十一: 森が、上から土へ還っていく
            l.cut(15).from(see(-9, 5.5, z0 - 9)).to(see(-7, 4.0, z0 - 7)).look(CutList.at(hero.add(0, 13 * h, 0))).lookTo(CutList.at(hero.add(0, 7 * h, 0))).fov(0.16F, 0.12F).ease(CutList::linear).free();
            // 十二: 足もとに、芽がひとつ
            l.cut(21).from(CutList.at(tane.add(side.scale(0.95)).add(fwd.scale(2.3)).add(0, 0.75, 0))).to(CutList.at(tane.add(side.scale(0.55)).add(fwd.scale(1.55)).add(0, 0.34, 0))).look(CutList.at(tane.add(fwd.scale(-0.4)).add(0, 1.05, 0))).lookTo(CutList.at(tane.add(0, 0.52, 0))).fov(0.02F, -0.10F).ease(CutList::inOut).free().wipe(Sakuga.Wipe.SUMI, 8, 0x9CC46A);
            l.out(10);
            // 一人称: 手もとの種 → 走る根の先 → 花の天井 → 夏の梢 → 抱かれた敵 → 燃える森 → 閉じる根 → 足もとの芽
            l.gaze(3, 7, () -> tane.add(0, 0.1, 0), 0.9F).gaze(HARU - 4, 8, () -> hero.add(0, 3, 0), 0.85F, 2, 0).gaze(HARU + 12, 14, () -> hero.add(0, 15 * h, 0), 0.8F, -2, 0).gaze(NATSU, 7, () -> hero.add(0, 19 * h, 0), 0.85F).gaze(NE - 2, 7, () -> mid.add(0, 2.4, 0), 0.9F, 0, -0.2F)
                .gaze(AKI - 1, 7, () -> hero.add(0, 13 * h, 0), 0.8F, -3, 0).gaze(CHIRU + 4, 8, () -> mid.add(0, 3, 0), 0.8F).gaze(FUYU, 10, () -> hero.add(0, 11 * h, 0), 0.75F).gaze(UCHI - 10, 8, () -> mid.add(0, 4.2, 0), 0.92F, 0, -0.3F).gaze(KAERU + 12, 12, () -> tane.add(fwd.scale(0.5)).add(0, 0.2, 0), 0.8F).gaze(KAERU + 32, 10, null, 0);
            l.play();
            if (!c.mine()) return;
            Stage.quiet(KAERU);
            c.after(OCHI - 4, () -> Stage.hush(8));
            c.after(UCHI - 9, () -> Stage.hush(8));
            c.after(UCHI - 4, () -> Sakuga.hold(4, 0.05F));
            c.after(UCHI, () -> Stage.kage(TOJI, () -> mid.add(0, 4, 0)));
            c.after(UCHI + 4, () -> Sakuga.look(Sakuga.Look.HANGA, 1, 10, 8, 0x10131A, 0xF4F7FA));
            c.after(HANA, () -> FxScreen.flash(0xFFE6EE, 0.25F, 5));
        }

        // -------------------------------------------------------- 種と芽

        private void seed(FxDraw d, float t) {
            LivingEntity who = e.owner();
            Vec3 hand = who == null ? tane.add(0, 1.2, 0) : Te.bone(who, "hand_r", d.partial());
            float fall = CoreCurve.clamp((t - 5) / (OCHI - 5F));
            if (t < OCHI + 1) {
                Vec3 p = fall <= 0 ? hand : new Vec3(tane.x, Mth.lerp(fall * fall, Math.max(hand.y - 0.08, tane.y + 0.7), tane.y + 0.05), tane.z).lerp(hand, Math.max(0, 1 - fall * 6));
                d.push().at(p).rotX(t * 17).rotZ(t * 11).scale(0.060F, 0.088F, 0.060F).sphere(seed, 1).pop();
                d.billboard(kasa.ramp(HI).alpha(0.16F), p, 0.34F, 0);
                d.light(p, 2.4F, 0xFFD890, 0.9F);
            }
            // 落ちた所から、水琴窟のように静かな輪が三つ
            for (int i = 0; i < 3; i++) {
                float w = (t - OCHI - i * 3.2F) / 15;
                if (w > 0 && w < 1) d.decal(water.brush(1, 0).alpha(1 - w * w).erode(w * w), tane, 0.4F + 3.4F * CoreCurve.out(w) * (1 + i * 0.35F), i * 70, 1.5F);
            }
            if (t > OCHI + 1) Te.sprout(d, tane, CoreCurve.back((t - OCHI - 1) / 6), t, 0.42F, 1 - ramp(t, HARU + 4, HARU + 12));
        }
    }

    // ------------------------------------------------------------ 根の檻

    /** 敵ひとりを抱く根。足もとから螺旋に巻き、体ごと持ち上げる */
    private static void cage(FxContext c) {
        if (!(c.entity() instanceof LivingEntity foe)) return;
        Vec3 at = c.target;
        Shiki mori = null;
        for (Shiki s : LIVE) if (s.mori != null && s.mid.distanceToSqr(at) < 26 * 26) mori = s;
        if (mori == null) return;
        Shiki home = mori;
        float wide = foe.getBbWidth() * 0.62F + 0.16F, high = foe.getBbHeight();
        long no = foe.getId() * 71L + 5;
        Mori m = new Mori(at, 6);
        m.base[0] = at;
        m.under = home.mori;
        m.plant(1, () -> {
            Ki k = new Ki(no);
            Ki.Shape thin = new Ki.Shape();
            thin.flare = 0;
            int many = 5, n = 24;
            for (int i = 0; i < many; i++) {
                float a = i * Mth.TWO_PI / many + (float) k.rnd.nextDouble() * 0.6F, fat = 0.15F + 0.08F * (float) k.rnd.nextDouble(), turns = (i % 2 == 0 ? 1 : -1) * (2.6F + 1.4F * (float) k.rnd.nextDouble()), tip = 0.62F + 0.36F * (float) k.rnd.nextDouble();
                Vector3f[] low = new Vector3f[n + 1], up = new Vector3f[n + 1];
                for (int j = 0; j <= n; j++) {
                    float u = j / (float) n, stalk = CoreCurve.clamp(u / 0.5F), wrap = CoreCurve.clamp((u - 0.5F) / 0.5F), an = a + wrap * turns + stalk * 0.9F * (i % 2 == 0 ? 1 : -1);
                    float r = Ki.lerp(1.35F, 0.24F, CoreCurve.smooth(stalk * 1.4F)) + (wide - 0.24F) * CoreCurve.smooth(wrap * 5), far = Ki.lerp(1.7F, wide, CoreCurve.smooth(stalk));
                    float y = wrap * high * tip;
                    low[j] = new Vector3f(Mth.cos(an) * far, -0.15F + 0.15F * stalk + 0.22F * Mth.sin(stalk * Mth.PI) + y, Mth.sin(an) * far);
                    up[j] = new Vector3f(Mth.cos(an) * r, -0.35F + (float) (Daijukai.LIFT + 0.30) * stalk + y, Mth.sin(an) * r);
                }
                k.vine(0, thin, low, up, j -> fat * (float) Math.pow(1 - j / (float) n * 0.96F, 0.55), 7, 0, 0.85F);
            }
            return k;
        });
        Te.burst(c, at, 1.2F, 7);
        FxStyle crack = FxStyle.sprite("rock_crack_2").frameAt(0.95F).ramp(FxRamp.stops(0F, 0x0C0806, 0.5F, 0x2A1C12, 1F, 0x5A4430)).matte();
        c.decal(crack, at, 1.9F, hash(foe.getId()) * 360, 120);
        c.draw(UCHI - NE + 60, (d, t, age) -> {
            m.iro.set(home.mori.iro);
            m.sun = home.mori.sun;
            m.time = age;
            m.grow[0] = 1.1F * CoreCurve.out(age / 9);
            Vec3 now = foe.isAlive() ? foe.getPosition(d.partial()) : at.add(0, Daijukai.LIFT, 0);
            float held = age < UCHI - NE + 3 ? 1 : 0;
            if (held > 0) {
                m.base[0] = new Vec3(Mth.lerp(0.7, at.x, now.x), at.y, Mth.lerp(0.7, at.z, now.z));
                m.morph[0] = CoreCurve.clamp((float) ((now.y - at.y) / Daijukai.LIFT));
            }
            // 冬、血の気を吸って太る。最後に一度、強く締まる
            float squeeze = age - (UCHI - NE);
            m.thick[0] = 1 + 0.35F * CoreCurve.smooth((age - (FUYU - NE)) / 24) + (squeeze > 0 ? 0.35F * (float) Math.exp(-squeeze * 0.3F) : 0);
            m.crumble[0] = home.over ? Math.max(m.crumble[0], CoreCurve.clamp((home.time(d.partial()) - home.overAt) / 14)) : CoreCurve.smooth((age - (KAERU - NE)) / 18);
        });
        c.after(UCHI - NE + 60, m::kill);
        // 吸われた力が、根を伝って下りていく
        FxStyle life = FxStyle.glow().ramp(FxRamp.stops(0F, 0x1C4A20, 0.5F, 0x8EDC6A, 1F, 0xF4FFE0)).glow(1).bloom(0.7F);
        c.every(UCHI - NE, i -> {
            if (i > 12 && i % 5 == 0 && foe.isAlive()) c.emit(life).at(foe.position().add(0, high * 0.6, 0)).ring(wide, 0.1F).upward(170).speed(0.03F, 0.06F).attract(() -> at, 0.004F, 0.3F).orbit(6).drag(0.97F).life(18, 30).size(0.03F, 0.07F).alpha(Curve.BELL).burst(2);
        });
    }

    // ------------------------------------------------------------ 秋の刃

    /** 紅葉が一列に連なって、斜めに走り抜ける */
    private static void blades(FxContext c) {
        if (!(c.entity() instanceof LivingEntity foe)) return;
        int n = (int) c.param(0, 0);
        Vec3 mid = foe.position().add(0, foe.getBbHeight() * 0.55, 0), dir = c.dir.multiply(1, 0, 1).normalize();
        float tilt = (n % 2 == 0 ? 1 : -1) * (24 + 14 * hash(n * 3 + foe.getId())), r = 1.5F + foe.getBbWidth();
        FxStyle cut = FxStyle.tile("slash", "noise").uvA(1, 1).calm(0.55F).ramp(FxRamp.stops(0F, 0x5A0A08, 0.3F, 0xC4260E, 0.6F, 0xF98A2C, 0.85F, 0xFFE08A, 1F, 0xFFFDF0)).glow(0.30F).bloom(0.35F).edge(0.10F, 0.35F).edgeSoft(0.4F);
        c.draw(7, (d, t, age) -> {
            float k = CoreCurve.out(age / 2.6F), gone = CoreCurve.clamp((age - 2) / 5);
            d.at(mid).face(dir).rotZ(tilt).rotX(6);
            d.slash(cut.alpha(1).erode(gone), r * 0.72F, r * 1.08F, -100, -100 + 200 * k);
        });
        Vec3 side = new Vec3(-dir.z, 0, dir.x);
        c.emit("leaf_3").ramp(MOMIJI).glow(0.05F).bloom(0.1F).lit(0.45F).soft(0).at(mid).sphere(0.4F).dir(side.add(0, 0.25, 0), 46).speed(0.18F, 0.42F).drag(0.88F).gravity(0.006F).turbulence(0.02F, 0.5F).playSpeed().randomStart().life(16, 34).size(0.12F, 0.22F).burst(9);
        c.emit(FxStyle.spark()).ramp(FxRamp.stops(0F, 0x8E1E08, 0.5F, 0xFF9A3C, 1F, 0xFFF6D8)).glow(1).bloom(0.6F).at(mid).dir(side, 26).speed(0.3F, 0.6F).drag(0.8F).streak(2.2F).life(4, 8).size(0.03F, 0.05F).burst(6);
    }

    // ------------------------------------------------------------ 冬の一打

    /** 根が噛み合う。音のない雪が、一度だけ跳ね上がる */
    private static void snap(FxContext c) {
        Vec3 at = c.pos;
        FxScreen.shake(1.5F, 12, at, 60);
        FxStyle ring = FxStyle.tile("smoke", "noise").uvA(10, 1).uvB(6, 2).calm(0.7F).ramp(YUKI).matte().edge(0, 0.45F).edgeSoft(0.5F);
        FxGround g = c.ground(24);
        c.draw(16, (d, t, age) -> {
            float k = CoreCurve.out(age / 14);
            d.groundRing(ring.erode(CoreCurve.clamp((age - 3) / 13)), at.add(0, 0.1, 0), 5 + 13 * k, 7.5F + 15 * k, 1.9F * (1 - 0.6F * k), g);
        });
        c.emit("smoke_billow").ramp(YUKI).matte().soft(0.8F).at(at.add(0, 0.3, 0)).ring(6.2F, 0.5F).outward().speed(0.12F, 0.34F).lift(0.05F).drag(0.88F).life(24, 44).size(0.9F, 2.0F).rotation(-40, 40).burst(26);
        c.emit("ice_snowflake").ramp(YUKI).glow(0.1F).bloom(0.2F).lit(0.3F).soft(0).at(at.add(0, 1, 0)).ring(5, 2).upward(50).speed(0.12F, 0.42F).gravity(0.008F).drag(0.93F).turbulence(0.012F, 0.4F).playSpeed().randomStart().life(30, 70).size(0.06F, 0.16F).burst(70);
        for (int i = 0; i < 9; i++) {
            Vec3 p = at.add(Math.cos(i * 0.698) * 6.4, 0, Math.sin(i * 0.698) * 6.4);
            c.debris(p.add(0, 0.4, 0), new Vec3(0, 1, 0), 38, 0.42F, 4, 0.24F);
        }
        c.light(14, 0xE8F0FF, 1.2F, 8);
    }
}
