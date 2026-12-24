package dev.kiso.ninkai.client.jutsu.raiton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxCapture;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 雷遁・電光石火の見た目。
 * 題: 火打石の火と、稲妻文様の折れ線。山吹色の太い折れ帯が敵と敵の間に残り、角ごとに朱の火花が散る。
 * 流れ: 低く構えて足もとが爆ぜる 3tick → 体が光の筋になって 2tick ずつ折れ進む → 滑って止まる → 6tick の静けさ → 斬り痕が一斉に開いて帯が砕ける。
 * 見せ場: 静けさの間に宙へ残った折れ線と残像、そして全員に同時に開く稲妻形の斬り痕。一人称では景色が流れ、振り返った目の前で弾ける。
 */
final class DenkouFx {
    /** 山吹の稲妻: 焦げ茶 → 柿 → 山吹 → 練色 */
    private static final FxRamp YAMABUKI = FxRamp.stops(0F, 0x3A1C00, 0.18F, 0xB45400, 0.40F, 0xFFA800, 0.66F, 0xFFD42A, 0.86F, 0xFFF9BE, 1F, 0xFFFFFF);
    /** 帯の縁取り */
    private static final FxRamp FUCHI = FxRamp.stops(0F, 0x3A1400, 0.5F, 0x6E2C00, 1F, 0xA84E00);
    /** 石火: 臙脂 → 朱 → 橙 → 白茶 */
    private static final FxRamp SHU = FxRamp.stops(0F, 0x3A0500, 0.25F, 0xC22A06, 0.5F, 0xFF6A1E, 0.75F, 0xFFC27A, 1F, 0xFFFBF0);
    /** 稲妻になっている間、体を描かない者 → 期限のゲーム時刻 */
    private static final Map<Integer, Long> GONE = new HashMap<>();
    /** 術者ごとの、まだ砕けていない帯 */
    private static final Map<Integer, List<float[]>> BANDS = new HashMap<>();
    private static boolean capturing;

    private DenkouFx() {}

    static void register() {
        FxRegistry.register("raiton/denkou/ready", DenkouFx::ready);
        FxRegistry.register("raiton/denkou/leg", DenkouFx::leg);
        FxRegistry.register("raiton/denkou/land", DenkouFx::land);
        FxRegistry.register("raiton/denkou/open", DenkouFx::open);
        FxRegistry.register("raiton/denkou/snap", DenkouFx::snap);
        NeoForge.EVENT_BUS.addListener(RenderLivingEvent.Pre.class, DenkouFx::veil);
    }

    private static void veil(RenderLivingEvent.Pre<?, ?> e) {
        if (GONE.isEmpty() || capturing) return;
        Long until = GONE.get(e.getEntity().getId());
        if (until == null) return;
        long now = e.getEntity().level().getGameTime();
        if (now > until || until - now > 20) GONE.remove(e.getEntity().getId());
        else e.setCanceled(true);
    }

    // ------------------------------------------------------------ 構え

    private static void ready(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        Vec3 o = e.position().add(0, 0.1, 0);
        FxStyle zig = RaiBolt.paint(YAMABUKI).heat(1.5F).bias(0.1F);
        int seed = c.raw.seed();
        // 足もとから背後へ跳ねる、短く角ばった稲妻
        c.draw(5, (d, t, age) -> {
            int beat = (int) age;
            for (int i = 0; i < 6; i++) {
                double a = i * 1.05 + RaiBolt.swing(seed + i + beat * 7) * 0.4;
                Vec3 q = o.add(Math.cos(a) * (0.7 + t * 0.7), 0.05 + 0.35 * RaiBolt.hash(seed + i * 3 + beat), Math.sin(a) * (0.7 + t * 0.7));
                RaiBolt.line(d, zig, RaiBolt.kink(o.lerp(q, 0.25), q, 3, 0.16, seed + i * 11 + beat), 0.09F * (1 - t * 0.5F), 0.02F, 0, 1);
            }
            d.light(o.add(0, 0.5, 0), 6, 0xFFB43C, 1.2F);
        });
        if (!FxAnchor.firstPerson(e)) c.ghost(e, FxContext.ghostStyle(YAMABUKI, 0.35F).heat(1.4F).fresnel(0.7F, 0.4F), 5);
        c.emit(FxStyle.spark()).ramp(SHU).glow(1).bloom(1).at(o).ring(0.4F, 0.5F).outward().speed(0.10F, 0.28F).lift(0.06F).gravity(0.03F).drag(0.92F).bounce(0.4F).life(6, 13).size(0.02F, 0.045F).sizeCurve(Curve.SHRINK).streak(1.4F).burst(16);
    }

    // ------------------------------------------------------------ 折れ帯

    /** 帯の塗り: 焦げ茶の縁取り、山吹の面、白い芯。ぼかさず、染め抜いた文様のように縁を立てる */
    private static final class Ink {
        final FxStyle rim, face, core;

        Ink(float bias) {
            rim = flat(FUCHI).bias(bias);
            face = flat(YAMABUKI).heat(0.86F).glow(0.16F).bloom(0.6F).bias(bias + 0.04F);
            core = RaiBolt.light(YAMABUKI).heat(1.2F).bloom(0.8F).bias(bias + 0.08F);
        }

        private static FxStyle flat(FxRamp ramp) {
            return FxStyle.tile("flow", "noise").uvA(1, 1).calm(0.92F).ramp(ramp).heat(1).glow(0).bloom(0).soft(0);
        }

        /** @param from,to 描く範囲 0..1 @param er 欠け具合 @param hot 芯の明るさ */
        void draw(FxDraw d, Vec3[] p, float w, float from, float to, float er, float hot) {
            band(d, rim.erode(er), p, w * 1.5F, w * 0.15F, from, to);
            band(d, face.erode(er), p, w, 0, from, to);
            if (hot > 0.02F) hot(d, p, w, from, to, er, hot);
        }

        /** 白く灼けた芯だけを描く */
        void hot(FxDraw d, Vec3[] p, float w, float from, float to, float er, float hot) {
            band(d, core.erode(er).alpha(hot), p, w * 0.42F, 0, from, to);
        }
    }

    /**
     * 楔の節を連ねた帯。節の入りは針のように細く、角の手前で最も太り、角で鋭く折り返す。
     * @param w 最大の幅 @param over 節の両端を余分に伸ばす長さ
     */
    private static void band(FxDraw d, FxStyle s, Vec3[] p, float w, float over, float from, float to) {
        int n = p.length - 1;
        for (int i = 0; i < n; i++) {
            float a = i / (float) n, b = (i + 1) / (float) n;
            if (b <= from || a >= to) continue;
            float u0 = Mth.clamp((from - a) * n, 0, 1), u1 = Mth.clamp((to - a) * n, 0, 1);
            Vec3 v = p[i + 1].subtract(p[i]), dir = v.normalize(), back = dir.scale(-w * 0.5 - over), on = dir.scale(w * 0.9 + over);
            // 全体の両端は針先、途中は角ごとに棘を残して折れる
            float in = i == 0 ? 0.10F : 0.62F, out = i == n - 1 ? 0.10F : 1;
            // 目の前を横切る帯は細くして、振り返った時の視界を塞がない
            float far = (float) p[i].lerp(p[i + 1], 0.5).distanceTo(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()), near = Mth.clamp((far - 0.8F) / 5.5F, 0.06F, 1);
            float wide = w;
            w *= near;
            FxPath path = new FxPath();
            if (u0 <= 0) path.add(p[i].add(back), 0.01F);
            path.add(p[i].add(v.scale(u0)), w * Mth.lerp(u0, in, out));
            if (i == 0 || i == n - 1) path.add(p[i].add(v.scale(Mth.lerp(0.5F, u0, u1))), w * 0.80F);
            path.add(p[i].add(v.scale(u1)), w * Mth.lerp(u1, in, out));
            if (u1 >= 1) path.add(p[i + 1].add(on), 0.01F);
            d.ribbon(s, path);
            w = wide;
        }
    }

    /** 稲妻文様の道筋: 大きく角ばった2段の折れ */
    private static Vec3[] fold(Vec3 a, Vec3 b, int seed) {
        Vec3 v = b.subtract(a), e = RaiBolt.across(v.lengthSqr() < 1.0E-4 ? RaiBolt.UP : v.normalize(), 0);
        double len = v.length(), amp = Mth.clamp(len * 0.15, 0.40, 0.95), s = RaiBolt.hash(seed) > 0.5F ? 1 : -1;
        int folds = len > 5 ? 7 : 5;
        Vec3[] p = new Vec3[folds + 1];
        p[0] = a;
        p[folds] = b;
        // 進んでは少し戻る、文様どおりの鋭い折り返し。横からも上からも折れて見えるように斜めへ振る
        for (int i = 1; i < folds; i++) {
            double t = (i + (i % 2 == 1 ? 0.55 : -0.55)) / folds, k = (i % 2 == 1 ? 1 : -1) * amp * (0.85 + 0.3 * RaiBolt.hash(seed + i));
            p[i] = a.add(v.scale(t)).add(0, k * 0.85, 0).add(e.scale(s * k * 0.55));
        }
        return p;
    }

    /** 1区間。pos=発った足もと target=着いた足もと params=[何番目] */
    private static void leg(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        boolean fp = FxAnchor.firstPerson(e);
        int seed = c.raw.seed(), n = Math.round(c.param(0, 0));
        long now = c.level.getGameTime();
        GONE.put(e.getId(), now + 3);
        Vec3 up = new Vec3(0, e.getBbHeight() * 0.55, 0), a = c.pos.add(up), b = c.target.add(up);
        // 残像: 発った所に駆け出しの姿を焼き付ける
        capturing = true;
        FxCapture body = null;
        try {
            body = FxCapture.entity(e, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
        } finally {
            capturing = false;
        }
        float[] cut = {-1};
        if (n == 0) BANDS.remove(e.getId());
        BANDS.computeIfAbsent(e.getId(), k -> new ArrayList<>()).add(cut);
        if (body != null && !body.isEmpty() && !(fp && n == 0)) {
            FxCapture shape = body;
            FxStyle s = FxStyle.ghost(body.texture).ramp(YAMABUKI).glow(0.10F).heat(0.95F).bloom(0.3F).fresnel(0.5F, 0.55F);
            c.draw(24, (d, t, age) -> {
                float er = cut[0] < 0 ? 0.12F + 0.35F * t : 1;
                if (er < 1) d.at(c.pos).captured(s.erode(er).alpha(0.95F - 0.4F * t), shape);
            });
        }
        Vec3[] p = fold(a, b, seed);
        Ink ink = new Ink(0);
        FxStyle wide = RaiBolt.paint(YAMABUKI).heat(1.4F), core = RaiBolt.light(YAMABUKI).heat(1.1F);
        // 術者そのものである光の筋（真っすぐ、ごく短い）
        c.draw(3, (d, t, age) -> {
            float h = CoreCurve.out((age + 0.7F) / 1.8F), tail = Math.max(0, (age - 0.8F) / 2.2F);
            d.beam(core, a.lerp(b, tail), a.lerp(b, h), 0.22F * (1 - t * 0.6F));
            d.light(a.lerp(b, h), 7, 0xFFC04A, 1.1F * (1 - t));
        });
        // 折れ帯は宙に残り、斬り痕が開く時に一斉に砕ける
        c.draw(30, (d, t, age) -> {
            float grow = Math.min(1, (age + 0.8F) / 1.8F), calm = CoreCurve.smooth((age - 2) / 5);
            float gone = cut[0] < 0 ? 0 : Mth.clamp((age - cut[0]) / 6F, 0, 1);
            if (cut[0] >= 0 && gone >= 1) return;
            float late = CoreCurve.smooth((age - 22) / 8), er = Math.max(late, gone * gone), flick = 0.9F + 0.1F * Mth.sin(age * 3 + n);
            float w = (0.25F - 0.11F * calm) * flick * (1 + 0.5F * (cut[0] >= 0 ? 1 - gone : 0));
            // 留まっている間も、2tick ごとに角がぴくりと跳ねる
            int beat = (int) (age / 2);
            Vec3[] q = new Vec3[p.length];
            for (int i = 0; i < p.length; i++) q[i] = p[i].add(RaiBolt.swing(seed + i * 3 + beat * 41) * 0.07, RaiBolt.swing(seed + i * 5 + beat * 41) * 0.09, RaiBolt.swing(seed + i * 7 + beat * 41) * 0.07);
            if (cut[0] >= 0) {
                for (int i = 0; i < p.length; i++) q[i] = p[i].add(RaiBolt.swing(seed + i * 3) * gone * 0.7, RaiBolt.swing(seed + i * 5) * gone * 0.7, RaiBolt.swing(seed + i * 7) * gone * 0.7);
            }
            ink.draw(d, q, w, 0, grow, er, age < 3 || cut[0] >= 0 ? 1 : 0.75F + 0.25F * Mth.sin(age * 2.3F + n));
            // 白い電流が道筋どおりに何度も駆け抜ける
            if (gone <= 0 && age >= 2) {
                float run = (age * 0.17F + n * 0.25F) % 1.35F;
                ink.hot(d, q, w * 1.9F, Math.max(0, run - 0.30F), Math.min(1, run), er, 1);
            }
            // 帯の縁を走る細かな火
            if (gone <= 0) for (int i = 0; i < 5; i++) {
                if (RaiBolt.hash(seed + i + beat * 7) < 0.35F) continue;
                int k = 1 + (int) (RaiBolt.hash(seed + i * 5 + beat) * (p.length - 1));
                Vec3 o = p[Math.min(k, p.length - 1)];
                RaiBolt.line(d, wide, RaiBolt.kink(o, o.add(RaiBolt.swing(seed + i + beat) * 0.5, RaiBolt.swing(seed + i * 3 + beat) * 0.5, RaiBolt.swing(seed + i * 9 + beat) * 0.5), 4, 0.12, i + beat), 0.055F, 0.006F, 0, 1);
            }
        });
        // 角ごとの石火
        for (int i = 1; i < p.length; i++) {
            c.emit(FxStyle.spark()).ramp(SHU).glow(1).bloom(1).at(p[i]).sphere(0.08F).dir(p[i].subtract(p[i - 1]).normalize(), 42).speed(0.16F, 0.50F).gravity(0.03F).drag(0.93F).bounce(0.4F).life(9, 20).size(0.022F, 0.050F).sizeCurve(Curve.SHRINK).streak(1.4F).core().burst(9);
        }
        FxStyle star = FxStyle.flare().ramp(YAMABUKI).heat(1.3F).bloom(1).soft(0);
        c.draw(1, 4, (d, t, age) -> d.billboard(star, b, 1.3F * (1 - t), 20 + n * 30));
        // 蹴り足の土煙
        Vec3 back = c.pos.subtract(c.target).multiply(1, 0, 1).normalize();
        c.emit("dust_kick").ramp(c.dustRamp(c.pos)).matte().at(c.pos.add(0, 0.08, 0)).ring(0.3F, 0.4F).dir(back.add(0, 0.25, 0), 40).speed(0.10F, 0.26F).drag(0.86F).life(12, 20).size(0.3F, 0.55F).burst(6);
        if (c.mine()) {
            FxScreen.radialBlur(0.5F, 4);
            FxScreen.speedLines(0.8F, 4, 0xFFE9A8);
            FxScreen.chroma(0.35F, 4);
        }
    }

    // ------------------------------------------------------------ 着地

    private static void land(FxContext c) {
        Entity e = c.entity();
        if (e != null) GONE.remove(e.getId());
        Vec3 o = c.pos, back = c.dir.scale(-1);
        FxStyle star = FxStyle.flare().ramp(YAMABUKI).heat(1.2F).bloom(1).soft(0), ring = FxStyle.ring(0.84F, 0.10F).ramp(SHU).bloom(0.7F).soft(0.2F);
        c.draw(5, (d, t, age) -> d.billboard(star, o.add(0, 0.9, 0), 1.5F * (1 - t), 0));
        c.draw(7, (d, t, age) -> d.at(o.add(0, 0.12, 0)).face(RaiBolt.UP).quad(ring.a(0.84F, 0.12F * (1 - t)).alpha(1 - t), 0.4F + 1.3F * CoreCurve.out(t), 0.4F + 1.3F * CoreCurve.out(t)));
        // 滑る足の先から土と火花が流れる
        c.every(7, n -> {
            Vec3 q = e == null ? o : e.position();
            c.emit("smoke_poof_small").ramp(c.dustRamp(o)).matte().soft(0.4F).at(q.add(0, 0.1, 0)).ring(0.3F, 0.4F).dir(c.dir.add(0, 0.4, 0), 40).speed(0.05F, 0.14F).drag(0.86F).life(12, 20).size(0.22F, 0.42F).rotation(-40, 40).burst(2);
            c.emit(FxStyle.spark()).ramp(SHU).glow(1).bloom(1).at(q.add(0, 0.05, 0)).ring(0.25F, 0.3F).dir(c.dir.add(0, 0.5, 0), 35).speed(0.10F, 0.30F).gravity(0.03F).drag(0.94F).bounce(0.4F).life(7, 15).size(0.02F, 0.04F).sizeCurve(Curve.SHRINK).streak(1.4F).burst(4);
        });
        if (e != null && !FxAnchor.firstPerson(e)) c.ghost(e, FxContext.ghostStyle(YAMABUKI, 0.4F).heat(1.5F).fresnel(0.8F, 0.4F), 6);
        // 手に残る火花（一人称でも見える）
        FxAnchor hand = c.bone("hand_r");
        FxPose p = new FxPose();
        FxStyle zig = RaiBolt.paint(YAMABUKI).heat(1.5F).front();
        c.draw(9, (d, t, age) -> {
            if (!hand.resolve(d.partial(), p)) return;
            FxDraw h = d.anchor(p);
            float u = p.view ? 0.32F : 1;
            for (int i = 0; i < 4; i++) {
                int q = i * 17 + (int) age * 5;
                RaiBolt.line(h, zig, RaiBolt.kink(p.pos(), p.pos().add(RaiBolt.swing(q) * 0.5 * u, RaiBolt.swing(q + 1) * 0.5 * u, RaiBolt.swing(q + 2) * 0.5 * u), 3, 0.10 * u, q), 0.05F * u * (1 - t), 0.005F, 0, 1);
            }
        });
    }

    // ------------------------------------------------------------ 斬り痕が開く

    /** 術者側の合図: 残っていた帯をすべて砕く */
    private static void snap(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        List<float[]> bands = BANDS.remove(e.getId());
        if (bands != null) for (int i = 0; i < bands.size(); i++) {
            // 帯ごとに生まれが 2tick ずつ違う。その齢で砕け始める
            bands.get(i)[0] = 6 + (bands.size() - i) * 2;
        }
        if (c.mine()) {
            FxScreen.shake(0.45F, 9);
            FxScreen.flash(0xFFE7A6, 0.14F, 4);
            FxScreen.chroma(0.4F, 5);
        }
    }

    /** 相手の体に開く稲妻形の斬り痕 */
    private static void open(FxContext c) {
        Entity t = c.targetEntity();
        // 目の前で開く痕は画面を塞がない大きさに
        float s = c.scale * Mth.clamp((float) Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(c.pos) / 7F, 0.32F, 1);
        int seed = c.raw.seed();
        Vec3 off = t == null ? Vec3.ZERO : c.pos.subtract(t.position());
        float flip = RaiBolt.hash(seed) > 0.5F ? 1 : -1, lean = RaiBolt.swing(seed + 1) * 0.25F;
        Ink ink = new Ink(0.6F);
        FxStyle star = FxStyle.flare().ramp(YAMABUKI).heat(1.4F).bloom(1).soft(0).bias(0.7F), cross = RaiBolt.paint(SHU).heat(1.4F).bias(0.5F);
        // 右上から左下へ、鋭く折り返す3画
        float[][] shape = {{0.85F, 1.45F}, {-0.60F, -0.12F}, {0.60F, 0.22F}, {-0.80F, -1.40F}};
        c.draw(15, (d, u, age) -> {
            Vec3 o = t == null || t.isRemoved() ? c.pos : t.getPosition(d.partial()).add(off);
            // 体の手前の面に開く
            Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(o);
            if (t != null) o = o.add(eye.normalize().scale(Math.min(t.getBbWidth() * 0.95, eye.length() * 0.4)));
            float g = Math.min(1, (age + 0.5F) / 1.6F), pop = 1 + 0.25F * (float) Math.exp(-age * 0.7F), gone = CoreCurve.smooth((age - 6) / 8.5F), split = CoreCurve.out((age - 4) / 9) * 0.35F;
            Vec3[] p = new Vec3[4];
            for (int i = 0; i < 4; i++) {
                float x = (shape[i][0] * flip + lean * shape[i][1]) * s * pop, y = shape[i][1] * s * pop;
                p[i] = o.add(d.right().scale(x)).add(d.up().scale(y)).add(d.right().scale((i < 2 ? 1 : -1) * split * flip));
            }
            float w = 0.34F * s * (1 - 0.6F * CoreCurve.smooth((age - 2) / 9));
            ink.draw(d, p, w, 0, g, gone, 1 - age / 7);
            if (age < 4) {
                d.billboard(star, o, 2.3F * s * (1 - age / 4), 0);
                d.billboard(star, o, 1.5F * s * (1 - age / 4), 45);
            }
            // 斜めに抜ける石火の筋
            for (int i = 0; i < 7; i++) {
                float an = i * 0.9F + RaiBolt.hash(seed + i) * 0.6F, r0 = s * (0.5F + 1.2F * CoreCurve.out(u)), r1 = r0 + s * (0.55F + 0.6F * RaiBolt.hash(seed + i * 3)) * (1 - u);
                Vec3 q = d.right().scale(Mth.cos(an)).add(d.up().scale(Mth.sin(an)));
                d.beam(cross, o.add(q.scale(r0)), o.add(q.scale(r1)), 0.07F * s * (1 - u));
            }
            d.light(o, 8, 0xFFC04A, 1.2F * (1 - u));
        });
        c.emit(FxStyle.spark()).ramp(SHU).glow(1).bloom(1.1F).at(c.pos).sphere(0.3F).outward().speed(0.20F, 0.65F).lift(0.06F).gravity(0.032F).drag(0.94F).bounce(0.45F).life(12, 28).size(0.026F, 0.060F).sizeCurve(Curve.SHRINK).streak(1.4F).core().burst(30);
        if (t == null) return;
        c.ghost(t, FxContext.ghostStyle(YAMABUKI, 0.4F).heat(1.4F).fresnel(0.8F, 0.35F), 6);
        Vec3 foot = t.position().add(0, 0.08, 0);
        FxRamp dust = c.dustRamp(t.position());
        c.emit("smoke_poof").ramp(dust).matte().soft(0.6F).at(foot).ring(0.5F, 0.4F).outward().speed(0.09F, 0.20F).lift(0.02F).drag(0.86F).life(14, 24).size(0.35F, 0.65F).alpha(0.75F, Curve.HOLD_FADE).rotation(-40, 40).burst(6);
        c.draw(5, (d, u, age) -> d.warpRing(c.pos, 2.2F * s, 0.2F + 0.7F * u, 0.2F, 0.5F * (1 - u)));
        FxScreen.shake(0.25F, 6, c.pos, 14);
    }
}
