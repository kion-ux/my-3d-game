package dev.kiso.ninkai.client.jutsu.taijutsu;

import static dev.kiso.ninkai.client.jutsu.taijutsu.Sumi.INK;
import static dev.kiso.ninkai.client.jutsu.taijutsu.Sumi.SHU;
import static dev.kiso.ninkai.client.jutsu.taijutsu.Sumi.SHUZUMI;
import static dev.kiso.ninkai.client.jutsu.taijutsu.Sumi.UP;
import static dev.kiso.ninkai.client.jutsu.taijutsu.Sumi.USUZUMI;
import static dev.kiso.ninkai.client.jutsu.taijutsu.Sumi.WASHI;
import static dev.kiso.ninkai.jutsu.pack.taijutsu.Tetsuzan.ATARU;
import static dev.kiso.ninkai.jutsu.pack.taijutsu.Tetsuzan.FUMU;
import static dev.kiso.ninkai.jutsu.pack.taijutsu.Tetsuzan.NAMI;
import static dev.kiso.ninkai.jutsu.pack.taijutsu.Tetsuzan.OKURE;
import static dev.kiso.ninkai.jutsu.pack.taijutsu.Tetsuzan.OUGI;
import static dev.kiso.ninkai.jutsu.pack.taijutsu.Tetsuzan.TAME;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.ChargeFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.pack.taijutsu.Tetsuzan;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 体術・鉄山の見た目。
 * 題: 山を背負う。水墨の鉄の山が、三度の地鳴りで背からせり上がる。放つと山ごとのめって、肩といっしょにぶつかる。
 * 流れ: 溜め、地が三度割れて山が立ち、小石が浮く(0〜24) → 踏み鳴らし(2) → 激突、山がのしかかって止まる(3〜8) → 前へ墨の山並みが列になって走る → 山は墨に崩れて流れる(9〜24)。
 * 見せ場: 肩から当たった一瞬、背の山の頂が術者の頭ごしに前へ覆いかぶさる1枚。一人称では、足もとから扇に生えて走る山並み。
 */
public final class TetsuzanFx {
    /** 山の高さ（ブロック）/ 立つ所（背の後ろへ）/ 地の下に隠れる深さ */
    private static final float OO = 0.94F, USIRO = 3.05F, FUKASA = 6.9F;
    /** 三度のせり上がり */
    private static final int[] SERI = {2, 9, 16};

    private TetsuzanFx() {}

    public static void register() {
        ChargeFx.register("taijutsu/tetsuzan", (c, nodes, level) -> {
            if (!(c.entity() instanceof LivingEntity e)) return;
            Seou s = new Seou(c, e, level);
            nodes.add(s);
            FxEngine.add(s);
        });
        FxRegistry.register("taijutsu/tetsuzan/fumikomu", TetsuzanFx::fumikomu);
        FxRegistry.register("taijutsu/tetsuzan/butukaru", TetsuzanFx::butukaru);
        FxRegistry.register("taijutsu/tetsuzan/tobu", TetsuzanFx::tobu);
        FxRegistry.register("taijutsu/tetsuzan/kabe", TetsuzanFx::kabe);
    }

    private static float yaw(Vec3 d) {
        return (float) (Mth.atan2(d.x, d.z) * Mth.RAD_TO_DEG);
    }

    private static float hash(int n) {
        float x = Mth.sin(n * 12.9898F) * 43758.547F;
        return x - Mth.floor(x);
    }

    /** せり上がりの高さ 0..1。溜めの t tick 目 */
    private static float seri(float t) {
        float h = 0;
        for (int i = 0; i < 3; i++) h += (i == 0 ? 0.30F : i == 1 ? 0.30F : 0.40F) * CoreCurve.out((t - SERI[i]) / 4.5F);
        return h;
    }

    /** 覗いている目が山の中やすぐ前にある時は、墨の気配だけ残して透ける */
    private static float jama(Vec3 at) {
        Vec3 c = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double l = c.subtract(at).multiply(1, 0, 1).length();
        return 0.88F * CoreCurve.smooth((float) ((6.4 - l) / 2.6));
    }

    private static FxStyle hada(FxModel m) {
        return m.plain().lit(1).glow(0).bloom(0).soft(0);
    }

    /** 崩れるほど岩の照りが沈み、墨の色だけになる */
    private static FxStyle sumiiro(FxStyle s, float kie) {
        return s.tint(FxRamp.mix(0xFFFFFF, 0x24222C, Math.min(1, kie * 1.8F)));
    }

    // ------------------------------------------------------------ 背負う

    private static final class Seou extends FxNode {
        final FxContext c;
        final LivingEntity me;
        final ChargeFx.Level level;
        final FxModel yama = new FxModel("jutsu/tetuzan"), isi = new FxModel("jutsu/tubute");
        final FxStyle hada = hada(yama), si = hada(isi), o = Sumi.brush(SHUZUMI).soft(0.15F);
        final FxStyle[] ware = {ware(1), ware(2), ware(3)};
        final float muki, k0;
        int seri;

        Seou(FxContext c, LivingEntity me, ChargeFx.Level level) {
            super(-1);
            this.c = c;
            this.me = me;
            this.level = level;
            muki = c.rand(0, 360);
            k0 = c.rand(0, 100);
        }

        @Override
        protected void tick() {
            float t = level.at(1) * TAME;
            if (seri < 3 && t >= SERI[seri]) { // 地鳴り
                seri++;
                Vec3 g = me.position(), u = usiro(me, 1, USIRO);
                FxRamp dust = c.dustRamp(g);
                c.emit("smoke_billow").ramp(dust).matte().soft(0.8F).at(u.add(0, 0.15, 0)).ring(2.3F + 0.5F * seri, 0.4F).outward().speed(0.03F, 0.10F).upward(50).drag(0.88F).life(18, 32).size(0.40F, 0.85F)
                    .sizeCurve(Curve.of(0, 0.4F, 0.35F, 1, 1, 1.3F)).erode(Curve.of(0, 0, 0.45F, 0.15F, 1, 1)).rotation(-50, 50).burst(9);
                c.debris(u.add(0, 0.2, 0), UP, 1.0F, 0.20F + 0.05F * seri, 7, 0.14F);
                Sumi.kickDust(c, g, UP, 0.7F + 0.2F * seri, 5);
                NkSounds.play(c.level, u, "taijutsu.tetsuzan.tame", 0.8F + 0.2F * seri, 1.24F - 0.12F * seri);
                FxScreen.shake(0.14F + 0.10F * seri, 7, g, 14);
            }
            if (c.random.nextInt(3) == 0) // 山肌から墨が垂れる
                c.with(usiro(me, 1, USIRO).add(c.rand(-1.8F, 1.8F), seri(t) * c.rand(1.5F, 5.5F), c.rand(-1.4F, 1.4F)), UP, 1).emit("water_droplet").ramp(INK).matte().lit(0.3F).sphere(0.3F).speed(0, 0.02F).gravity(0.02F).drag(0.96F).life(12, 22).size(0.05F, 0.13F)
                    .sizeCurve(Curve.SHRINK).streak(0.6F).pickFrame().burst(2);
        }

        @Override
        protected void render(FxDraw d, float age) {
            float p = d.partial(), t = level.at(p) * TAME, h = seri(t), w = Tetsuzan.omosa(t / TAME);
            Vec3 g = me.getPosition(p), u = usiro(me, p, USIRO);
            float y = muki(me, p), furue = 0.018F * Math.max(0, 1 - Math.abs(((t - 2) % 7) - 1.5F) / 2.5F) * (t < 23 ? 1 : 0.4F);
            // 足もとの罅。せり上がるたびに一つ
            for (int i = 0; i < 3; i++) {
                float a = t - SERI[i];
                if (a <= 0) continue;
                d.decal(ware[i].frameAt(Math.min(0.99F, a / 4F)).erode(0), g, 1.0F + 0.42F * i, muki + 97 * i, 1.4F);
            }
            // 山
            if (h > 0.01F) {
                float er = Math.max(jama(u), 0.32F * (1 - h));
                d.at(u.add(Mth.sin(age * 5.1F) * furue, (h - 1) * FUKASA * OO, Mth.cos(age * 4.3F) * furue)).litFrom(g.add(0, 3, 0)).rotY(y + 180);
                yama.draw(d, OO, hada.erode(er));
            }
            // 重みで浮く小石
            for (int i = 0; i < 26; i++) {
                float h1 = hash(i * 7 + (int) k0), h2 = hash(i * 13 + 5), h3 = hash(i * 29 + 3), a = i * 2.39996F + h1, r = 0.75F + 1.5F * h2, up = CoreCurve.smooth((t - 4 - 12 * h3) / 9F);
                if (up <= 0) continue;
                float s = 0.30F + 0.75F * h1 * h1 * h1;
                d.at(g.add(Mth.cos(a) * r, up * (0.35F + 1.0F * h3 * w) + 0.03F * Mth.sin(age * 0.5F + i * 2) - 0.06F, Mth.sin(a) * r)).rotY(h1 * 360 + age * (2 - 4 * h2)).rotX(h2 * 360 + age * 3 * h3);
                isi.draw(d, s, si.erode(0));
            }
            // 足へ巻き込まれる墨の尾
            float ma = (t % 7) / 7F;
            for (int i = 0; i < 3; i++) {
                d.at(g.x, g.y + 0.06, g.z).rotY(-(i * 120 + age * 9));
                Sumi.crescent(d, o, 1.9F - 0.9F * ma, 0.34F, -115, 0, Math.min(1, ma * 3), CoreCurve.in((ma - 0.35F) / 0.65F));
            }
        }
    }

    private static FxStyle ware(int n) {
        return FxStyle.sprite("rock_crack_" + n).ramp(INK).glow(0).bloom(0).lit(1).alpha(0.94F);
    }

    private static float muki(LivingEntity e, float p) {
        return -Mth.rotLerp(p, e.yBodyRotO, e.yBodyRot);
    }

    private static Vec3 usiro(LivingEntity e, float p, float l) {
        float y = muki(e, p) * Mth.DEG_TO_RAD;
        return e.getPosition(p).subtract(Mth.sin(y) * l, 0, Mth.cos(y) * l);
    }

    // ------------------------------------------------------------ ぶつかる

    /** 放った瞬間から崩れきるまで、山は体についていく。params=[重さ] */
    private static void fumikomu(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        float w = c.param(0, 1), h = seri((w - 0.45F) / 0.55F * TAME), y = yaw(c.dir);
        FxModel yama = new FxModel("jutsu/tetuzan");
        FxStyle hada = hada(yama);
        Vec3 f = c.dir;
        Vec3[] tomari = {null};
        int[] tokei = {0};
        c.every(30, i -> { if (tokei[0] < ATARU || !Sumi.held(e)) tokei[0]++; });
        c.draw(34, (d, u, age) -> {
            float a = tokei[0] == 0 ? age : Math.min(tokei[0] - (Sumi.held(e) && tokei[0] >= ATARU ? 0 : 1) + d.partial(), age);
            float mae = CoreCurve.in(a / ATARU), sorekara = CoreCurve.out((a - ATARU) / 4F), kie = CoreCurve.smooth((a - ATARU - 4) / 13F);
            if (kie >= 1) return;
            Vec3 g = e.getPosition(d.partial());
            if (a >= ATARU + 1 && tomari[0] == null) tomari[0] = g;
            if (tomari[0] != null) g = tomari[0];
            // 当たる時、頂が頭ごしに前へのめる
            Vec3 at = g.add(f.scale(-USIRO + 0.55F * mae + 0.40F * sorekara));
            float nome = 15 * mae + 6 * sorekara - 4 * kie, oo = OO * (0.72F + 0.28F * w) * (1 + 0.05F * mae);
            d.at(at.add(0, (h - 1) * FUKASA * OO - 1.2F * kie, 0)).litFrom(g.add(0, 3, 0)).rotY(y + 180).rotX(-nome);
            yama.draw(d, oo, sumiiro(hada, kie).erode(Math.max(jama(at), 0.02F + 0.98F * kie)));
        });
        // 踏み込みの筆。低く、まっすぐ
        FxStyle fude = Sumi.brush(SHUZUMI), usu = Sumi.brush(USUZUMI);
        Vec3 o = c.pos, s = new Vec3(-f.z, 0, f.x);
        c.draw(9, (d, t, age) -> {
            Vec3 g = e.getPosition(d.partial());
            double l = Math.max(0.2, g.subtract(o).dot(f));
            float gone = CoreCurve.smooth((age - 3) / 6F);
            for (int i = 0; i < 5; i++) {
                int k = i;
                Vec3 q = o.add(s.scale((i - 2) * 0.24)).add(0, 0.35 + 0.32 * ((i * 2) % 5), 0);
                Sumi.stroke(d, (i % 2 == 0 ? fude : usu).erode(gone), 7, false, u -> q.add(f.scale(Mth.lerp(gone * 0.7F, 0F, 1F) * 0 + Mth.lerp(u, gone * l * 0.8, l - 0.1))), u -> (0.10F + 0.05F * (k % 3)) * Mth.sin(Mth.PI * Mth.clamp(u * 0.85F + 0.1F, 0, 1)), u -> (1 - u) * 0.6F);
            }
        });
        // 踏み鳴らし
        c.after(FUMU, () -> {
            Vec3 g = e.position();
            Sumi.kickDust(c, g, f.scale(-0.5), 1.3F * w, 9);
            Sumi.ring(c, 0, g.add(0, 0.08, 0), UP, 0.3F, 1.9F * w, 0.1F, 7, 0.8F);
            FxScreen.shake(0.3F * w, 5, g, 14);
        });
    }

    /** 激突。pos=足もと target=当たった所 params=[重さ, 当たったか] */
    private static void butukaru(FxContext c) {
        float w = c.param(0, 1), y = yaw(c.dir);
        boolean hit = c.param(1, 1) > 0.5F, own = c.entity() != null && FxAnchor.firstPerson(c.entity());
        Vec3 o = c.pos, at = c.target, f = c.dir;
        FxRamp dust = c.dustRamp(o);
        if (hit) Sumi.flash(c, at, f, 1.55F * w * (own ? 0.6F : 1), true);
        for (int i = 0; i < 3; i++) Sumi.ring(c, i * 2, at.add(f.scale(0.4 * i)), f, 0.5F, (3.1F - 0.55F * i) * w, 1.0F + 1.3F * i, 11, 0.95F - 0.2F * i);
        // 前へ抜ける空気の筆
        FxStyle fude = Sumi.brush(WASHI).alpha(0.9F), sumi = Sumi.brush(SHUZUMI);
        Vec3 s = new Vec3(-f.z, 0, f.x);
        float ph = c.rand(0, 6);
        c.draw(11, (d, t, age) -> {
            float saki = CoreCurve.out(age / 6F), gone = CoreCurve.smooth((age - 2) / 9F);
            for (int i = 0; i < 12; i++) {
                float a = i * Mth.TWO_PI / 12 + ph, r0 = 0.45F + 0.25F * hash(i * 5), hiro = 0.30F + 0.20F * hash(i * 9);
                Vec3 e = s.scale(Mth.cos(a)).add(0, Mth.sin(a), 0);
                float l = (3.4F + 3.2F * hash(i * 3)) * w;
                Sumi.stroke(d, (i % 3 == 0 ? sumi : fude).erode(gone), 6, false, u -> at.add(e.scale(r0 + hiro * l * u * saki)).add(f.scale(l * Mth.lerp(u, gone * 0.7F, 1) * saki)), u -> 0.11F * w * Mth.sin(Mth.PI * Mth.clamp(u * 0.9F + 0.06F, 0, 1)), u -> (1 - u) * 0.5F);
            }
        });
        // 地: 大きな罅と墨の飛沫
        FxStyle w1 = ware(2), w2 = ware(3), hane = FxStyle.sprite("ink_splash_4").ramp(INK).glow(0).bloom(0).lit(1).alpha(0.86F);
        float r = c.rand(0, 360);
        c.draw(150, (d, t, age) -> {
            float gone = CoreCurve.smooth((t - 0.75F) / 0.25F), k = Math.min(1, 0.55F + age / 3F) * w;
            d.decal(hane.frameAt(Math.min(0.97F, age / 4F)).erode(Math.min(1, t * 1.5F)), o.add(f.scale(0.8)), 2.5F * k, r + 30, 1.8F);
            d.decal(w1.frameAt(Math.min(0.99F, age / 3F)).erode(gone), o, 3.5F * k, r, 2F);
            d.decal(w2.frameAt(Math.min(0.99F, age / 5F)).erode(gone), o.add(f.scale(1.6)), 2.6F * k, r + 90, 2F);
        });
        FxGround g = c.ground(13);
        FxStyle nami = FxStyle.tile("smoke", "noise").uvA(12, 1).uvB(7, 1).scrollA(0, -0.02F).ramp(dust).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.5F);
        c.draw(18, (d, t, age) -> {
            float k = (0.8F + 5.0F * CoreCurve.out(t)) * w;
            d.groundRing(nami.erode(0.08F + 0.92F * t).alpha(0.95F), o, k * 0.66F, k, 1.1F * (1 - t) + 0.06F, g);
        });
        c.emit("smoke_billow").ramp(dust).matte().soft(0.8F).at(o.add(0, 0.3, 0)).ring(1.2F * w, 0.5F).upward(46).speed(0.12F, 0.46F).drag(0.86F).life(20, 36).size(0.45F * w, 0.92F * w).sizeCurve(Curve.of(0, 0.4F, 0.35F, 1, 1, 1.3F))
            .erode(Curve.of(0, 0, 0.45F, 0.15F, 1, 1)).rotation(-50, 50).burst(13);
        c.debris(o.add(f.scale(0.8)).add(0, 0.2, 0), UP.add(f.scale(0.8)), 0.9F, 0.42F, (int) (16 * w), 0.2F);
        c.draw(8, (d, t, age) -> d.warpRing(at, 6.5F * w, t, 0.22F, 1.1F * (1 - t)));
        FxEngine.add(new Yamanami(c, o, f, w, g));
        // 背の山が墨に還って流れる
        Vec3 u = o.subtract(f.scale(1.4));
        c.every(17, i -> {
            if (i < 5) return;
            c.with(u.add(c.rand(-2.4F, 2.4F), c.rand(0.4F, 5.6F) * w * (1 - (i - 5) / 16F), c.rand(-1.8F, 1.8F)), f, 1).emit("water_droplet").ramp(INK).matte().lit(0.3F).sphere(0.5F).dir(f.scale(0.4).add(0, -0.2, 0), 60).speed(0.02F, 0.12F).gravity(0.022F).drag(0.95F)
                .turbulence(0.02F, 0.6F).life(14, 28).size(0.07F, 0.22F).sizeCurve(Curve.SHRINK).rotation(0, 360).streak(0.5F).pickFrame().burst(own ? 2 : 6);
        });
        FxScreen.shake(1.0F * w, 14, o, 24);
        if (FxScreen.near(o, 12) > 0.5F) FxScreen.impact(1, false);
    }

    /** 扇に走る墨の山並み。近いほど高く濃く、先へ行くほど低い */
    private static final class Yamanami extends FxNode {
        private record Mine(Vec3 at, float t0, float size, float yaw, float nome) {}

        final FxContext c;
        final FxModel m = new FxModel("jutsu/tetuzan_ko");
        final FxStyle hada = hada(m);
        final List<Mine> mine = new ArrayList<>();
        final float w;
        int detaru;

        Yamanami(FxContext c, Vec3 o, Vec3 f, float w, FxGround g) {
            super(40);
            this.c = c;
            this.w = w;
            Vec3 s = new Vec3(-f.z, 0, f.x);
            boolean own = c.entity() != null && FxAnchor.firstPerson(c.entity());
            for (int i = 0; i < NAMI; i++) {
                int n = 2 + i;
                float hikuku = own && i < 3 ? 0.45F + 0.18F * i : 1; // 自分の目の前を塞がない
                float r = Tetsuzan.tousa(i, w);
                for (int j = 0; j < n; j++) {
                    float a = (n == 1 ? 0 : (j / (n - 1F) * 2 - 1) * OUGI + c.rand(-4, 4)) * Mth.DEG_TO_RAD, l = r + c.rand(-0.35F, 0.35F);
                    Vec3 d = f.scale(Mth.cos(a)).add(s.scale(Mth.sin(a))), p = o.add(d.scale(l));
                    float naka = 1 - Math.abs(a) / (OUGI * Mth.DEG_TO_RAD + 0.01F);
                    mine.add(new Mine(new Vec3(p.x, g.height(p.x, p.z), p.z), 0.6F + i * OKURE + c.rand(0, 0.6F), (1.16F - 0.13F * i) * (0.74F + 0.30F * naka) * c.rand(0.85F, 1.12F) * w * hikuku, TetsuzanFx.yaw(d) + c.rand(-16, 16), c.rand(14, 27)));
                }
            }
        }

        @Override
        protected void tick() {
            while (detaru < mine.size() && age >= mine.get(detaru).t0) {
                Mine q = mine.get(detaru++);
                FxContext k = c.with(q.at, UP, 1);
                k.emit("water_droplet").ramp(INK).matte().lit(0.3F).at(q.at.add(0, 0.3, 0)).sphere(0.3F).upward(38).speed(0.10F, 0.34F).gravity(0.035F).drag(0.95F).life(10, 22).size(0.05F, 0.16F).sizeCurve(Curve.SHRINK).streak(0.6F).pickFrame().burst(6);
                Sumi.kickDust(k, q.at, UP, 0.9F * w, 3);
                if (detaru % 3 == 0) k.debris(q.at.add(0, 0.2, 0), UP, 0.7F, 0.30F, 4, 0.15F);
            }
        }

        @Override
        protected void render(FxDraw d, float age) {
            for (Mine q : mine) {
                float a = age - q.t0;
                if (a <= 0 || a > 24) continue;
                float deru = CoreCurve.back(a / 2.6F), kie = CoreCurve.smooth((a - 7) / 13F);
                d.at(q.at.add(0, (deru - 1) * 2.3F * q.size - 0.5F * kie, 0)).rotY(q.yaw + 180).rotX(-q.nome * Math.min(1, a / 3F));
                m.draw(d, q.size, sumiiro(hada, kie).erode(kie));
            }
        }
    }

    // ------------------------------------------------------------ 砲弾

    /** 飛ばされた体の尾。params=[重さ] */
    private static void tobu(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        float w = c.param(0, 1), hh = e.getBbHeight() * 0.5F;
        Deque<Vec3> ato = new ArrayDeque<>();
        FxStyle o = Sumi.brush(SHUZUMI), usu = Sumi.brush(USUZUMI);
        int[] ma = {0};
        boolean[] owari = {false};
        c.every(26, i -> {
            Vec3 p = e.position().add(0, hh, 0), q = ato.peekLast();
            if (Sumi.held(e) && ato.size() > 0) return;
            ato.addLast(p);
            if (ato.size() > 9 || owari[0] && ato.size() > 1) ato.removeFirst();
            double v = q == null ? 0 : p.distanceTo(q);
            if (i > 6 && v < 0.35) owari[0] = true;
            if (owari[0] || v < 0.6) return;
            Vec3 f = p.subtract(q).normalize();
            if (++ma[0] % 2 == 1) Sumi.ring(c, 0, p, f, 0.3F, 1.35F * w, -0.3F, 8, 0.8F);
            c.with(p, f, 1).emit("water_droplet").ramp(INK).matte().lit(0.3F).sphere(0.35F).dir(f, 40).speed(0.05F, 0.25F).gravity(0.03F).drag(0.93F).life(8, 18).size(0.05F, 0.14F).sizeCurve(Curve.SHRINK).streak(0.7F).pickFrame().burst(4);
        });
        c.draw(32, (d, t, age) -> {
            if (ato.size() < 2) return;
            Vec3[] p = ato.toArray(new Vec3[0]);
            Vec3 ima = e.getPosition(d.partial()).add(0, hh, 0);
            float gone = CoreCurve.smooth((age - 14) / 15F);
            for (int k = 0; k < 3; k++) {
                int kk = k;
                Sumi.stroke(d, (k == 0 ? o : usu).erode(gone), 16, false, u -> {
                    float x = u * (p.length - 1);
                    int i = Math.min(p.length - 2, (int) x);
                    Vec3 a = p[i], b = i == p.length - 2 ? ima : p[i + 1], v = a.lerp(b, x - i);
                    float r = kk == 0 ? 0 : 0.42F * (1 - 0.5F * u), g = kk * Mth.PI + u * 9 - age * 0.5F;
                    return kk == 0 ? v : v.add(Mth.cos(g) * r, Mth.sin(g) * r, Mth.cos(g + 1.5F) * r);
                }, u -> (kk == 0 ? 0.50F : 0.12F) * w * (float) Math.pow(u, 0.8) * (u > 0.93F ? (1 - u) / 0.07F : 1), u -> (1 - u) * 0.75F);
            }
        });
    }

    /** 壁。dir=飛ぶ向き params=[重さ, 破れたか] */
    private static void kabe(FxContext c) {
        float w = c.param(0, 1);
        boolean yabu = c.param(1, 1) > 0.5F;
        Vec3 p = c.pos, f = c.dir;
        FxRamp dust = c.dustRamp(p.add(f.scale(0.4)).add(0, 0.3, 0));
        Sumi.flash(c, p.subtract(f.scale(0.2)), f, 1.0F * w, true);
        Sumi.ring(c, 0, p, f, 0.4F, 2.2F * w, yabu ? 1.5F : -0.5F, 10, 0.9F);
        for (int q = -1; q <= 1; q += 2) {
            if (q > 0 && !yabu) break;
            c.emit("smoke_billow").ramp(dust).matte().soft(0.8F).at(p.add(f.scale(0.6 * q))).sphere(0.5F).dir(f.scale(q), 44).speed(0.10F, 0.42F).drag(0.85F).life(20, 40).size(0.45F * w, 1.0F * w).sizeCurve(Curve.of(0, 0.4F, 0.35F, 1, 1, 1.3F))
                .erode(Curve.of(0, 0, 0.45F, 0.15F, 1, 1)).rotation(-50, 50).burst(9);
        }
        c.emit("rock_pebble").ramp(dust).matte().at(p).sphere(0.5F).dir(yabu ? f : f.scale(-1), 40).speed(0.2F, 0.7F).gravity(0.045F).drag(0.98F).bounce(0.4F).life(18, 38).size(0.05F, 0.13F).playSpeed().randomStart().burst(20);
        FxStyle shu = FxStyle.sprite("blast_flash").ramp(SHU).glow(0.15F).bloom(0.2F).soft(0).bias(0.5F);
        c.draw(3, (d, t, age) -> d.billboard(shu.frameAt(0.1F + 0.8F * t), p, 1.2F * w, 20));
        FxScreen.shake(0.5F * w, 8, p, 16);
    }
}
