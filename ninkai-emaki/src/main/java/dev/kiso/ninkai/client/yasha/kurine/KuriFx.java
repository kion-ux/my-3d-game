package dev.kiso.ninkai.client.yasha.kurine;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.kurine.Kugutsu;
import dev.kiso.ninkai.entity.yasha.kurine.KuriWaza;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** 繰音と傀儡の、小さな手の絵。六体の打ち、返し、遠間、糸の切れる所と、最後の一糸。{@code 十指} を持った者の糸も、ここで描く */
final class KuriFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** 翁の鈴: 金の輪。狐火: 青 */
    static final FxStyle WA_KIN = KuriButai.WA.copy().ramp(KuriButai.KIN);
    static final FxRamp KITSUNEBI = FxRamp.stops(0F, 0x061A3A, 0.35F, 0x1C6AA8, 0.65F, 0x5CD0E8, 0.88F, 0xD0FFF4, 1F, 0xFFFFFF);
    /** 刃や棍の走った跡 */
    private static final FxStyle SEN = FxStyle.tile("fude", "noise").ramp(FxRamp.stops(0F, 0x2A2430, 0.4F, 0x9A90A8, 0.75F, 0xF0E8F4, 1F, 0xFFFFFF)).glow(0.55F).bloom(0.35F).uvA(2, 1).uvB(5, 1).edge(0.06F, 0.22F).soft(0), AKASEN = SEN.copy().ramp(KuriButai.SHU).glow(0.85F).bloom(0.6F);
    private static final FxStyle MAKU = FxStyle.tile("smoke", "noise").ramp(KuriButai.HOKORI).glow(0).bloom(0).lit(0.8F).uvA(8, 1).uvB(5, 1).edge(0, 0.34F).soft(0);

    private KuriFx() {}

    static void register() {
        FxRegistry.register("yasha/kuri/oroshi", KuriFx::oroshi);
        FxRegistry.register("yasha/kuri/hana", KuriFx::hana);
        FxRegistry.register("yasha/kuri/tobi", KuriFx::tobi);
        FxRegistry.register("yasha/kuri/wa", KuriFx::wa);
        FxRegistry.register("yasha/kuri/oni", KuriFx::oni);
        FxRegistry.register("yasha/kuri/fuse", KuriFx::fuse);
        FxRegistry.register("yasha/kuri/hajike", KuriFx::hajike);
        FxRegistry.register("yasha/kuri/kireru", KuriFx::kireru);
        FxRegistry.register("yasha/kuri/yureru", KuriFx::yureru);
        FxRegistry.register("yasha/kuri/karappo", KuriFx::karappo);
        FxRegistry.register("yasha/kuri/kemuri", KuriFx::kemuri);
        FxRegistry.register("yasha/kuri/tsuri", KuriFx::tsuri);
        FxRegistry.register("yasha/kuri/furiko", KuriFx::furiko);
        FxRegistry.register("yasha/kuri/hari", KuriFx::hari);
        FxRegistry.register("yasha/kuri/ichi", KuriFx::ichi);
        FxRegistry.register("yasha/kuri/ichi_kire", KuriFx::ichiKire);
        FxRegistry.register("yasha/kuri/kakeru", KuriFx::kakeru);
        FxRegistry.register("yasha/kuri/taguru", KuriFx::taguru);
    }

    // ------------------------------------------------------------ 打ち

    /** 宙で開く輪 */
    static void hoop(FxContext c, Vec3 at, FxRamp ramp, float from, float to, int life) {
        FxStyle s = FxStyle.tile("fude", "noise").ramp(ramp).glow(0.7F).bloom(0.5F).uvA(6, 1).uvB(5, 1).edge(0, 0.3F).soft(0);
        c.draw(life, (d, t, a) -> {
            float r = Mth.lerp(CoreCurve.out(t), from, to);
            d.at(at).faceCamera().rotX(90).ring(s.erode(0.1F + 0.9F * t * t).alpha(1 - t * t), r * 0.88F, r);
        });
    }

    /** 床を打った。板が跳ね、木っ端と埃が輪に走る */
    static void uchi(FxContext c, Vec3 at, float k) {
        Hinoki.bata(at, k);
        FxGround g = c.ground(Mth.ceil(3 * k) + 2);
        c.draw(Math.round(12 + 4 * k), (d, t, a) -> d.groundRing(MAKU.erode(0.15F + 0.85F * t).alpha(1 - 0.5F * t), at, Math.max(0.1F, 2.9F * k * CoreCurve.out(t) - 1.1F * k), 0.3F + 2.9F * k * CoreCurve.out(t), 0.7F * k * (1 - 0.5F * t), g));
        c.emit("dust_kick").ramp(KuriButai.HOKORI).matte().at(at.add(0, 0.12, 0)).ring(0.5F * k, 0.4F).outward().lift(0.03F).speed(0.08F, 0.24F * k).drag(0.86F).life(10, 24).size(0.25F, 0.65F * k).alpha(Curve.HOLD_FADE).playSpeed().burst(Math.round(12 * k));
        KuriButai.chiru(c, at, 0.5F * k, k, Math.round(18 * k));
        FxScreen.shake(0.30F * k, 6, at, 18);
    }

    private static void oroshi(FxContext c) {
        Vec3 f = c.dir, at = c.pos;
        // 大太刀が割った線
        c.draw(16, (d, t, a) -> {
            float run = CoreCurve.clamp(a / 2F), gone = CoreCurve.smooth((a - 3) / 12F);
            Vec3 p = at.add(f.scale(-1.4)).add(0, 0.09, 0), q = p.add(f.scale(4.2 * run));
            d.beam(AKASEN.erode(0.05F + 0.95F * gone), p, q, 0.10F * (1 - 0.6F * gone));
        });
        c.draw(8, (d, t, a) -> d.at(at.add(f.scale(-1.9)).add(0, 0.9, 0)).face(f).rotZ(90).slash(SEN.erode(0.05F + 0.95F * t * t), 1.7F, 3.0F, -110 + 60 * t, 20 + 20 * t));
        c.light(6, 0xFFB890, 1.0F, 6);
        uchi(c, at, 1.1F);
    }

    /** 花笠の舞。傘のまわりに三度、朱の輪と花びら */
    private static void hana(FxContext c) {
        Entity k = c.entity();
        if (k == null) return;
        for (int h : new int[] {25, 37, 49}) c.after(h - 4, () -> {
            float turn = c.rand(0, 360);
            c.draw(12, (d, t, a) -> {
                float run = CoreCurve.out(CoreCurve.clamp(a / 6F)), gone = CoreCurve.clamp((a - 5) / 7F);
                Vec3 p = k.getPosition(d.partial()).add(0, 1.05, 0);
                d.at(p).rotY(turn).slash(AKASEN.erode(0.06F + 0.94F * gone), 1.35F, 2.75F, 330 * run - 210, 330 * run);
                d.at(p.add(0, 0.22, 0)).rotY(turn + 40).slash(SEN.erode(0.25F + 0.75F * gone).alpha(0.8F), 1.9F, 2.5F, 330 * run - 130, 330 * run - 10);
            });
            for (int i = 0; i < 2; i++) KuriButai.mau(c, k.position().add(0, 1.1, 0), true).ring(1.5F, 0.6F).tangent().lift(0.03F).speed(0.14F, 0.26F).drag(0.92F).life(26, 56).burst(8);
        });
        c.every(3, n -> {
            if (n < 18 && k.isAlive()) KuriButai.mau(c, k.position().add(0, 1.5, 0), true).ring(0.9F, 0.5F).tangent().speed(0.06F, 0.14F).life(24, 44).burst(2);
        });
    }

    /** 白狐の跳び越え。狐火の尾が弧を引く */
    private static void tobi(FxContext c) {
        Entity k = c.entity();
        if (k == null) return;
        int n = Math.round(c.param(0, 17));
        FxPath michi = new FxPath();
        FxStyle bi = FxStyle.tile("flame", "noise").ramp(KITSUNEBI).glow(1).bloom(0.7F).uvA(1.4F, 1).uvB(2, 1.4F).scrollA(-0.05F, 0).edge(0.04F, 0.30F).soft(0);
        c.draw(n + 12, (d, t, a) -> {
            Vec3 p = k.getPosition(d.partial()).add(0, 0.95, 0);
            if (a < n && (michi.size() == 0 || michi.point(michi.size() - 1).distanceTo(p) > 0.25)) michi.add(p, 0.3F);
            int m = michi.size();
            float gone = CoreCurve.clamp((a - n) / 12F);
            for (int i = 0; i < m; i++) michi.weight(i, 0.10F + 0.34F * i / Math.max(1, m), i / (float) Math.max(1, m - 1));
            d.at(p).ribbon(bi.erode(0.12F + 0.88F * gone), michi);
        });
        c.emit("fire_ember").ramp(KITSUNEBI).glow(1).bloom(0.7F).body(k).upward(40).speed(0.01F, 0.05F).turbulence(0.01F, 0.7F).gravity(-0.002F).drag(0.95F).life(14, 34).size(0.03F, 0.08F).playSpeed().rate(3, n);
        for (int i = 3; i < n; i += 4) c.after(i, () -> c.ghost(k, FxContext.ghostStyle(KITSUNEBI, 0.8F).alpha(0.45F), 9));
        hoop(c, c.pos.add(0, 0.6, 0), KITSUNEBI, 0.2F, 1.8F, 9);
    }

    /** 地を走る輪。翁の鈴は金、赤鬼は朱 */
    private static void wa(FxContext c) {
        float far = c.param(0, 9), run = c.param(1, 0.52F);
        boolean oni = Math.round(c.param(2, 3)) == Kugutsu.ONI;
        hashiruWa(c, c.pos, far, run, 0.8F, oni ? KuriButai.WA : WA_KIN, oni ? 0.5F : 0.3F);
        if (!oni) {
            hoop(c, c.pos.add(0, 1.5, 0), KuriButai.KIN, 0.2F, 1.4F, 10);
            c.emit(FxStyle.spark().ramp(KuriButai.KIN)).glow(1).bloom(0.8F).at(c.pos.add(0, 1.4, 0)).sphere(0.2F).outward().speed(0.06F, 0.18F).drag(0.92F).life(10, 22).size(0.02F, 0.045F).burst(18);
        }
    }

    /** r0 から run ずつ広がる輪。跳べば過ぎる、足首の高さの帯 */
    static void hashiruWa(FxContext c, Vec3 at, float far, float run, float r0, FxStyle s, float high) {
        FxGround g = c.ground(Mth.ceil(far) + 1);
        int life = Math.round((far - r0) / run) + 5;
        c.draw(life, (d, t, a) -> {
            float r = r0 + a * run, gone = CoreCurve.clamp((r - far + 1.6F) / 1.8F), in = Math.min(1, a / 2F);
            d.groundRing(s.erode(0.04F + 0.8F * gone).alpha(in * (1 - gone)), at, Math.max(0, r - 0.30F), r + 0.14F, high, g);
            d.groundRing(s.erode(0.35F + 0.6F * gone).alpha(0.45F * in * (1 - gone)), at, Math.max(0, r - 1.1F), r - 0.2F, 0.06F, g);
            d.groundRing(KuriButai.KAGE.alpha(0.35F * in * (1 - gone)), at, Math.max(0, r - 0.7F), r + 0.4F, 0.05F, g);
        });
        for (int i = 2; i < life - 4; i += 3) {
            int k = i;
            c.after(i, () -> {
                float r = r0 + k * run;
                c.emit(FxStyle.spark().ramp(KuriButai.HOKORI)).matte().at(at.add(0, 0.12, 0)).ring(r, 0.2F).upward(30).speed(0.04F, 0.13F).gravity(0.02F).life(8, 16).size(0.02F, 0.05F).burst(Math.min(24, 4 + Math.round(r * 2)));
            });
        }
    }

    /** 突き破られた床板。しばらくして塞がる */
    static void ana(FxContext c, Vec3 at, float r, int life) {
        FxStyle s = KuriButai.e(384, 288, 64, 64).glow(0).bloom(0).lit(0.7F).soft(0);
        float yaw = c.rand(0, 360);
        c.draw(life, (d, t, a) -> d.at(at.x, Hinoki.top(at) + 0.035, at.z).rotY(yaw).floor(s.erode(CoreCurve.clamp((a - life + 16) / 16F)), r, r));
    }

    private static void oni(FxContext c) {
        uchi(c, c.pos, 1.8F);
        Vec3 f = c.dir, at = c.pos;
        c.draw(9, (d, t, a) -> d.at(at.add(f.scale(-1.5)).add(0, 1.2, 0)).face(f).rotZ(90).slash(AKASEN.erode(0.05F + 0.95F * t * t), 1.6F, 3.4F, -130 + 70 * t, 25 + 15 * t));
        ana(c, at, 1.9F, 80);
        c.light(8, 0xFF7A50, 1.6F, 8);
        FxScreen.shake(0.75F, 9, at, 24);
    }

    // ------------------------------------------------------------ 茶運び

    /** 差し出された茶碗の下で、導火線が走る。足元の輪が、弾ける広さ */
    private static void fuse(FxContext c) {
        Entity k = c.entity();
        int n = Math.round(c.param(0, 26));
        if (k == null) return;
        FxGround g = c.ground(6);
        c.draw(n, (d, t, a) -> {
            if (!k.isAlive()) return;
            Vec3 at = k.getPosition(d.partial());
            float beat = 0.6F + 0.4F * Mth.sin(a * (0.7F + 0.05F * a));
            d.groundRing(KuriButai.WA.erode(0.08F).alpha(0.55F + 0.45F * beat), at, 3.24F, 3.42F, 0.08F, g);
            float r = 3.3F * t;
            d.groundRing(KuriButai.WA.erode(0.30F).alpha(0.7F), at, Math.max(0, r - 0.5F), r, 0.06F, g);
            Vec3 cup = Ito.hone(k, "hand_r", d.partial()).add(Ito.hone(k, "hand_l", d.partial())).scale(0.5).add(0, 0.28, 0);
            d.billboard(FxStyle.flare().ramp(KuriButai.SHU).glow(1).bloom(1).soft(0).alpha(0.6F + 0.4F * beat), cup, 0.25F + 0.45F * t, a * 23);
        });
        c.emit("fire_spark").ramp(KuriButai.KIN).glow(1).bloom(0.8F).at(c.bone("hand_r")).upward(60).speed(0.04F, 0.13F).gravity(0.012F).drag(0.94F).life(6, 14).size(0.015F, 0.035F).streak(1.6F).rate(3.5F, n);
    }

    /** 弾ける。火ではなく、紙吹雪と歯車と煙 */
    private static void hajike(FxContext c) {
        float r = c.param(0, 3.4F);
        Vec3 at = c.pos;
        NkSounds.play(c.level, at, "yasha.kuri.hajikeru", 1.3F, 1);
        uchi(c, at.add(0, -1, 0), 1.3F);
        hoop(c, at, KuriButai.SHU, 0.4F, r * 1.1F, 11);
        hoop(c, at, KuriButai.KIN, 0.2F, r * 0.8F, 14);
        for (int i = 0; i < 6; i++) KuriButai.mau(c, at, i % 2 == 0).sphere(0.3F).outward().lift(0.06F).speed(0.18F, 0.52F).drag(0.90F).burst(14);
        for (int i = 0; i < 2; i++) c.emit(KuriButai.koppa(10 + i * 3)).at(at).sphere(0.2F).outward().speed(0.14F, 0.40F).gravity(0.014F).drag(0.94F).life(24, 50).size(0.05F, 0.11F).tumble().spin(-20, 20).burst(12);
        KuriButai.chiru(c, at.add(0, -0.6, 0), 0.3F, 1.3F, 21);
        c.emit("smoke_billow").ramp(KuriButai.KEMURI).lit(0.6F).glow(0.05F).bloom(0).at(at).sphere(0.5F).outward().speed(0.10F, 0.24F).drag(0.84F).life(16, 34).size(0.5F, 1.1F).alpha(Curve.HOLD_FADE).burst(20);
        // 紙テープ: 十筋、弧を描いて落ちる
        for (int i = 0; i < 10; i++) {
            float yaw = i * 36 + c.rand(-14, 14), far = r * c.rand(0.8F, 1.5F), up = c.rand(1.2F, 2.6F), len = c.rand(0.35F, 0.55F);
            FxRamp ramp = i % 3 == 0 ? KuriButai.SHU : i % 3 == 1 ? KuriButai.KIN : Ito.KINU;
            FxStyle s = FxStyle.tile("noise").ramp(ramp).heat(1.3F).glow(0.35F).bloom(0.1F).lit(0.4F).edge(0.02F, 0.02F).soft(0);
            Vec3 w = new Vec3(0, 0, 1).yRot(yaw * Mth.DEG_TO_RAD);
            FxPath p = new FxPath();
            c.draw(34, (d, t, a) -> {
                p.clear();
                float head = CoreCurve.out(Math.min(1, a / 12F));
                for (int j = 0; j <= 14; j++) {
                    float q = Math.max(0, head - len * j / 14F), fall = 0.0032F * a * a * (1 - j / 28F);
                    p.add(at.x + w.x * far * q, at.y + up * 4 * q * (1 - 0.72F * q) * 0.6F - fall + 0.10F * Mth.sin(j * 1.3F + a * 0.5F), at.z + w.z * far * q, 0.045F, 1 - j / 20F);
                }
                d.at(at).ribbon(s.erode(CoreCurve.clamp((a - 20) / 14F)), p);
            });
        }
        c.light(8, 0xFFB070, 2, 9);
        FxScreen.shake(0.6F, 9, at, 20);
    }

    // ------------------------------------------------------------ 糸が切れる

    /** 傀儡の糸が切れた。五本が撥ね、束は繰音の指へ巻き戻る */
    private static void kireru(FxContext c) {
        if (!(c.entity() instanceof Kugutsu k)) return;
        Yasha y = k.owner();
        Vec3 h = Ito.hone(k, "atama", 1), yubi = y == null ? h.add(0, 8, 0) : Ito.yubi(y, k.kata(), 1), hub = y == null ? h.add(0, 2, 0) : Ito.teita(k, yubi, 1);
        NkSounds.play(c.level, hub, "yasha.kuri.kireru", 1.1F, 1);
        String[] b = {"atama", "hand_r", "hand_l", "seaka", "foot_r"};
        for (int i = 0; i < b.length; i++) {
            Vec3 saki = Ito.hone(k, b[i], 1);
            int n = i;
            c.draw(16, (d, t, a) -> Ito.hanekaeru(d, hub, saki, t, n * 2, Ito.TERU.alpha(1 - t * t), 0.014F));
        }
        for (int i = 0; i < 3; i++) {
            int n = i;
            c.draw(22, (d, t, a) -> {
                Vec3 m = y == null ? yubi : Ito.yubi(y, k.kata(), d.partial());
                Ito.hanekaeru(d, m, hub.add(0.1 * n, 0.1 * n, 0), t, n * 3, (n == 0 ? Ito.TERU : Ito.HOSO).alpha(1 - t * t), 0.012F);
            });
        }
        c.draw(6, (d, t, a) -> d.billboard(FxStyle.flare().ramp(KuriButai.SHU).glow(1).bloom(1).soft(0).alpha(1 - t), hub, 0.9F + 0.5F * t, 45));
        c.emit("fire_spark").ramp(KuriButai.KIN).glow(1).bloom(0.8F).at(hub).sphere(0.1F).outward().speed(0.10F, 0.30F).gravity(0.014F).drag(0.92F).life(8, 18).size(0.02F, 0.045F).streak(1.8F).burst(22);
        c.light(6, 0xFF8A60, 1.1F, 6);
    }

    private static void yureru(FxContext c) {
        if (!(c.entity() instanceof Kugutsu k)) return;
        float n = c.param(0, 1);
        NkSounds.play(c.level, k.position().add(0, 2.4, 0), "yasha.kuri.hajiku", 0.6F, 0.8F + 0.14F * n);
        c.draw(9, (d, t, a) -> {
            Vec3 h = Ito.hone(k, "atama", d.partial()), hub = h.add(0, 1.6, 0);
            for (String b : new String[] {"atama", "hand_r", "hand_l"}) Ito.haru(d, Ito.TERU.alpha(1 - t), hub, Ito.hone(k, b, d.partial()), 0, 0.10 * (1 - t), 0.012F);
        });
        c.emit(KuriButai.koppa(c.random.nextInt(10))).at(k.position().add(0, 1.2, 0)).sphere(0.3F).outward().speed(0.06F, 0.16F).gravity(0.02F).life(14, 26).size(0.05F, 0.11F).tumble().spin(-20, 20).burst(5);
    }

    /** 黒衣の中は空だった。布が崩れ、ほどけた糸が打った者に絡む */
    private static void karappo(FxContext c) {
        Vec3 at = c.pos;
        Entity foe = c.targetEntity();
        NkSounds.play(c.level, at, "yasha.kuri.nuno", 1, 1);
        FxStyle nuno = FxStyle.tile("nuno", "noise").ramp(FxRamp.stops(0F, 0x060508, 0.5F, 0x1C1822, 1F, 0x4A4256)).glow(0.02F).bloom(0).lit(0.6F).uvA(1.2F, 1.2F).uvB(2, 2).soft(0).solid(true);
        float yaw = c.entity() == null ? 0 : -c.entity().getYRot();
        c.draw(30, (d, t, a) -> {
            float sag = CoreCurve.out(Math.min(1, a / 15F)), gone = CoreCurve.clamp((a - 16) / 14F);
            for (int side : new int[] {-1, 1}) d.at(at.add(0, 1.75 * (1 - sag) + 0.10, 0)).rotY(yaw).cloth(nuno.erode(gone), 7, 9, (u, v, q) -> {
                float w = (0.42F + 0.5F * v) * (1 + 0.8F * sag), h = -1.6F * v * (1 - sag);
                q.set((u - 0.5F) * 2 * w, h + 0.10F * Mth.sin(u * 9 + v * 7 + a * 0.3F) * (0.3F + sag), side * (0.16F + 0.30F * v + 0.5F * sag * v + 0.05F * Mth.sin(u * 7 + a * 0.4F)));
            });
        });
        for (int i = 0; i < 2; i++) KuriButai.mau(c, at.add(0, 1, 0), false).sphere(0.4F).outward().speed(0.04F, 0.12F).burst(6);
        if (foe == null) return;
        // 絡む糸: 三つの輪が締まる
        for (int i = 0; i < 4; i++) {
            float tilt = c.rand(-26, 26), h = 0.45F + 0.36F * i, turn = c.rand(0, 360);
            c.draw(2 + i, 24, (d, t, a) -> {
                float r = Mth.lerp(CoreCurve.out(Math.min(1, a / 6F)), 1.7F, 0.42F), gone = CoreCurve.clamp((a - 16) / 8F);
                d.at(foe.getPosition(d.partial()).add(0, h, 0)).rotY(turn + a * 9 * (1 - t)).rotX(tilt).ring(Ito.TERU.copy().edge(0, 0).alpha(1 - gone), r - 0.022F, r + 0.022F);
            });
        }
        FxPath p = new FxPath();
        c.draw(14, (d, t, a) -> {
            p.clear();
            Vec3 z = foe.getPosition(d.partial()).add(0, 1.1, 0), s = at.add(0, 1.1, 0);
            for (int j = 0; j <= 16; j++) {
                double q = j / 16.0 * CoreCurve.clamp(a / 4F);
                p.add(s.lerp(z, q).add(0, 0.25 * Math.sin(q * 11 + a * 0.6) * (1 - q), 0), 0.014F);
            }
            d.at(s).ribbon(Ito.TERU.alpha(1 - t * t), p);
        });
    }

    /** 舞台の煙。ぽん、と開いて紙が舞う */
    static void kemuri(FxContext c) {
        Vec3 at = c.pos.add(0, 0.8, 0);
        NkSounds.play(c.level, at, "yasha.kuri.kemuri", 0.9F, c.rand(0.94F, 1.06F));
        c.emit("smoke_billow").ramp(KuriButai.KEMURI).lit(0.6F).glow(0.10F).bloom(0).at(at).sphere(0.55F).outward().lift(0.012F).speed(0.05F, 0.17F).drag(0.85F).life(16, 34).size(0.5F, 1.15F).alpha(Curve.HOLD_FADE).burst(22);
        c.emit("dust_kick").ramp(KuriButai.KEMURI).matte().at(c.pos.add(0, 0.12, 0)).ring(0.5F, 0.4F).outward().speed(0.10F, 0.22F).drag(0.84F).life(10, 20).size(0.3F, 0.7F).alpha(Curve.HOLD_FADE).playSpeed().burst(10);
        for (int i = 0; i < 2; i++) KuriButai.mau(c, at, false).sphere(0.4F).outward().lift(0.03F).speed(0.05F, 0.18F).burst(5);
    }

    // ------------------------------------------------------------ 返しと遠間

    /** 足元の輪が締まり、上へ引き上げられる */
    private static void tsuri(FxContext c) {
        int tome = Math.round(c.param(0, 9)), hiku = Math.round(c.param(1, 15));
        float wa = c.param(2, 1.5F);
        Entity foe = c.targetEntity();
        Vec3[] at = {c.pos};
        FxGround g = c.ground(10);
        FxPath p = new FxPath();
        FxStyle fuchi = KuriButai.WA.copy();
        c.after(hiku, () -> {
            NkSounds.play(c.level, at[0], "yasha.kuri.hajiku", 1.1F, 0.8F);
            hoop(c, at[0].add(0, 0.3, 0), KuriButai.SHU, 0.5F, 2, 8);
            Hinoki.bata(at[0], 0.8F);
        });
        c.draw(hiku + 16, (d, t, a) -> {
            if (a < tome && foe != null) {
                Vec3 q = foe.getPosition(d.partial());
                at[0] = new Vec3(q.x, g.height(q.x, q.z), q.z);
            }
            boolean set = a >= tome;
            float up = CoreCurve.out(CoreCurve.clamp((a - hiku) / 5F)), gone = CoreCurve.clamp((a - hiku - 6) / 10F), r = a < hiku ? wa * Mth.lerp(CoreCurve.clamp(a / tome), 1.35F, 1) : wa * Mth.lerp(up, 1, 0.22F);
            if (a < hiku) {
                d.groundRing(fuchi.erode(set ? 0.03F : 0.25F).alpha(set ? 1 : 0.75F), at[0], r - 0.10F, r + 0.10F, 0.06F, g);
                if (set) d.groundRing(KuriButai.KAGE.alpha(0.45F), at[0], 0, r, 0.05F, g);
            }
            p.clear();
            double y = g.height(at[0].x, at[0].z) + 0.08 + 3.4 * up;
            for (int i = 0; i <= 28; i++) {
                double u = i * Math.PI * 2 / 28 + a * 0.12;
                p.add(at[0].x + Math.cos(u) * r, y + 0.05 * Math.sin(u * 3 + a), at[0].z + Math.sin(u) * r, 0.028F, 1 - gone);
            }
            d.at(at[0]).ribbon(set ? Ito.TERU : Ito.HOSO, p);
            // 輪から天へ
            Vec3 top = new Vec3(at[0].x, y + 11, at[0].z);
            for (int i = 0; i < 3; i++) {
                double u = i * Math.PI * 2 / 3 + a * 0.12;
                Ito.haru(d, (set ? Ito.TERU : Ito.HOSO).alpha((set ? 0.9F : 0.4F) * (1 - gone)), new Vec3(at[0].x + Math.cos(u) * r, y, at[0].z + Math.sin(u) * r), top, 0, set ? 0.03 : 0.01, 0.010F);
            }
        });
    }

    /** 振り子の通り道を、床の上に先に見せる。軸は天にある */
    private static void furiko(FxContext c) {
        int n = Math.round(c.param(0, 16));
        Vec3 at = c.pos, f = c.dir;
        KuriButai b = KuriButai.of(c);
        if (b != null) {
            b.jiku = at.add(0, Kugutsu.NAGASA + 3.2, 0);
            c.after(n + 1, () -> b.jiku = null);
        }
        FxPath p = new FxPath();
        FxStyle michi = FxStyle.tile("fude", "noise").ramp(KuriButai.SHU).glow(0.7F).bloom(0.4F).uvA(3, 1).uvB(6, 1).edge(0.05F, 0.30F).soft(0);
        c.draw(n, (d, t, a) -> {
            // 床に寝かせた帯
            d.at(at.add(0, 0.10, 0)).face(f).floor(michi.erode(0.35F + 0.5F * t).alpha(0.75F * Math.min(1, a / 2F)), 1.7F, 7);
        });
        c.draw(n, (d, t, a) -> {
            // 風: 体の後ろに、弧の筋
            if (b == null) return;
            for (Kugutsu q : b.za()) if (q.mode() == Kugutsu.FURIKO) {
                Vec3 o = q.getPosition(d.partial()).add(0, 1, 0);
                Vec3 j = at.add(0, Kugutsu.NAGASA + 1, 0);
                double r = o.distanceTo(j), an = Math.atan2(o.subtract(j).dot(f), j.y - o.y);
                for (int s = -1; s <= 1; s++) {
                    p.clear();
                    for (int i = 0; i <= 10; i++) {
                        double w = an - i * 0.075, rr = r + 0.45 * s;
                        p.add(j.x + f.x * Math.sin(w) * rr, j.y - Math.cos(w) * rr, j.z + f.z * Math.sin(w) * rr, 0.10F, 1 - i / 10F);
                    }
                    d.at(o).ribbon(SEN.copy().erode(0.35F).alpha(0.6F), p);
                }
            }
        });
        NkSounds.play(c.level, at.add(0, 3, 0), "yasha.kuri.furiko", 1.1F, 1);
    }

    /** 糸を引いた針。放たれ、刺さり、引き戻される */
    private static void hari(FxContext c) {
        float v = c.param(0, 1.5F), far = c.param(1, 21);
        int back = Math.round(c.param(2, 26)), n = Math.round(c.param(3, 3));
        Vec3 from = c.pos.add(0, 1.15, 0);
        Entity y = c.entity();
        FxGround g = c.ground(24);
        FxStyle hari = FxStyle.strip().ramp(KuriButai.KIN).heat(1.5F).glow(1).bloom(0.7F).soft(0);
        NkSounds.play(c.level, from, "yasha.kuri.hari", 1, 1);
        c.after(back, () -> {
            if (y != null) NkSounds.play(c.level, y.position(), "yasha.kuri.hajiku", 1, 0.9F);
        });
        int life = back + Math.round(far / v);
        for (int i = 0; i < n; i++) {
            Vec3 w = KuriWaza.fan(c.dir, i);
            c.draw(life, (d, t, a) -> {
                boolean kaeri = a > back;
                double run = kaeri ? Math.max(0, far - (a - back) * v) : Math.min(far, a * v);
                double fall = 0.85 * Math.pow(Math.min(1, run / far), 2);
                Vec3 p = from.add(w.scale(run)).add(0, -fall, 0), u = kaeri ? w.scale(-1) : w, m = y == null ? from : Ito.hone(y, "hand_r", d.partial());
                boolean stuck = !kaeri && a * v >= far;
                d.beam(hari, p.subtract(u.scale(0.75)), p.add(u.scale(0.12)), 0.035F);
                Ito.haru(d, Ito.NIJIMI.alpha(stuck ? 0.25F : 0.45F), m, p, 0, stuck ? 0.03 : 0.06, 0.035F);
                Ito.haru(d, Ito.TERU.alpha(stuck ? 0.75F : 1), m, p, stuck ? 0.25 : 0, stuck ? 0.02 : 0.05, 0.012F);
                // 通り道の、細い床の線
                if (stuck) {
                    Vec3 q = c.pos.add(w.scale(far));
                    d.beam(KuriButai.WA.copy().erode(0.30F).alpha(0.5F + 0.3F * Mth.sin(a * 0.9F)), c.pos.add(w).add(0, 0.10, 0), new Vec3(q.x, g.height(q.x, q.z) + 0.10, q.z), 0.10F);
                }
            });
        }
    }

    // ------------------------------------------------------------ 最後の一糸

    /** 小指から手首へ、赤い一本。拍子木が刻むたびに張り詰めて、細く明るくなる */
    private static void ichi(FxContext c) {
        Entity y = c.entity(), foe = c.targetEntity();
        if (y == null || foe == null) return;
        int n = Math.round(c.param(0, 200));
        KuriButai b = KuriButai.of(c);
        NkSounds.play(c.level, y.position().add(0, 1.2, 0), "yasha.kuri.akaito", 1, 1);
        c.draw(n, (d, t, a) -> {
            if (b != null && b.now() != dev.kiso.ninkai.entity.yasha.kurine.KuriShibai.ICHI) return;
            Vec3 m = Ito.hone(y, "hand_l", d.partial()), z = te(foe, d.partial());
            float in = CoreCurve.out(CoreCurve.clamp(a / 14F)), hari = CoreCurve.clamp((a - 20) / (n - 40F)), beat = (float) Math.pow(0.5 + 0.5 * Math.sin(a * (0.30 + 0.35 * hari)), 3);
            Vec3 e = m.lerp(z, in);
            double sag = 0.9 * (1 - hari) * (1 - hari);
            Ito.haru(d, Ito.NIJIMI.alpha(0.50F + 0.40F * beat), m, e, sag, 0.012 + 0.03 * hari, 0.05F + 0.05F * beat);
            Ito.haru(d, Ito.TERU, m, e, sag, 0.012 + 0.03 * hari, 0.017F);
            Ito.nagare(d, Ito.TERU, m, e, sag, (a * 0.03F * (1 + 2 * hari)) % 1.15F, 0.12F, 0.05F);
            if (in >= 1) for (int i = 0; i < 2; i++) d.at(z.add(0, 0.03 * i, 0)).rotX(14).ring(Ito.TERU, 0.085F, 0.12F);
        });
    }

    /** 手首。自分なら、画面の右下から出ているように見せる */
    private static Vec3 te(Entity e, float partial) {
        if (dev.kiso.ninkai.client.fx.FxAnchor.firstPerson(e)) {
            Vec3 v = e.getViewVector(partial), r = new Vec3(-v.z, 0, v.x).normalize();
            return e.getEyePosition(partial).add(v.scale(0.55)).add(r.scale(0.26)).add(0, -0.30, 0);
        }
        return Ito.hone(e, "hand_r", partial);
    }

    private static void ichiKire(FxContext c) {
        Entity y = c.entity(), foe = c.targetEntity();
        if (y == null || foe == null) return;
        boolean ok = c.param(0, 1) > 0.5F;
        KuriButai b = KuriButai.of(c);
        Vec3 m = Ito.hone(y, "hand_l", 1), z = te(foe, 1), naka = m.lerp(z, 0.5);
        if (!ok) {
            // 届いた。糸はまだ繋がっている
            NkSounds.play(c.level, naka, "yasha.kuri.hajiku", 1, 0.7F);
            c.draw(20, (d, t, a) -> Ito.haru(d, Ito.TERU.alpha(1 - t), Ito.hone(y, "hand_l", d.partial()), te(foe, d.partial()), 0.2 * t, 0.2 * (1 - t), 0.02F));
            FxScreen.flash(0xB01420, 0.25F, 7);
            return;
        }
        NkSounds.play(c.level, naka, "yasha.kuri.kire_ichi", 1.3F, 1);
        if (b != null && b.mine()) {
            Sakuga.arm(6);
            Sakuga.hold(4, 0.05F);
            c.after(3, () -> Sakuga.look(Sakuga.Look.HANGA, 0, 4, 6, 0x120408, 0xFFE0D0));
        }
        c.draw(34, (d, t, a) -> {
            Ito.hanekaeru(d, Ito.hone(y, "hand_l", d.partial()), naka, t, 2, Ito.TERU.alpha(1 - t * t), 0.020F);
            Ito.hanekaeru(d, te(foe, d.partial()), naka, t, 5, Ito.TERU.alpha(1 - t * t), 0.020F);
        });
        c.draw(9, (d, t, a) -> d.billboard(FxStyle.flare().ramp(KuriButai.SHU).glow(1).bloom(1).soft(0).alpha(1 - t), naka, 1.6F + 1.4F * t, 30));
        hoop(c, naka, KuriButai.SHU, 0.3F, 4, 16);
        c.emit(FxStyle.spark().ramp(KuriButai.SHU)).glow(1).bloom(0.8F).at(naka).sphere(0.1F).outward().speed(0.06F, 0.34F).gravity(0.004F).drag(0.93F).life(18, 44).size(0.02F, 0.05F).burst(60);
        c.light(9, 0xFF6A50, 2, 12);
        if (b != null) c.after(10, () -> b.tomosu(3));
    }

    // ------------------------------------------------------------ 十指（挑む者の手に渡った後）

    /** 三人までに、指の糸を掛ける */
    private static void kakeru(FxContext c) {
        Entity who = c.entity(), t0 = c.targetEntity();
        if (who == null || t0 == null) return;
        int n = Math.round(c.param(0, 1));
        String hand = n % 2 == 1 ? "hand_r" : "hand_l";
        c.draw(18, (d, t, a) -> {
            Vec3 m = Ito.hone(who, hand, d.partial()), z = t0.getPosition(d.partial()).add(0, t0.getBbHeight() * 0.6, 0), e = m.lerp(z, CoreCurve.out(CoreCurve.clamp(a / 3F)));
            Ito.haru(d, Ito.NIJIMI.alpha(0.6F * (1 - t)), m, e, 0.12, 0.08 * (1 - t), 0.04F);
            Ito.haru(d, Ito.TERU.alpha(1 - 0.7F * t), m, e, 0.12, 0.08 * (1 - t), 0.013F);
            float r = Mth.lerp(CoreCurve.out(CoreCurve.clamp((a - 3) / 5F)), 1.4F, 0.55F * t0.getBbWidth() + 0.15F);
            if (a > 3) d.at(z).rotX(12 * n).rotY(a * 14).ring(Ito.TERU.alpha(1 - 0.5F * t), r - 0.02F, r + 0.02F);
        });
    }

    /** 手繰り寄せる。張った糸が光り、引いた先で弾ける */
    private static void taguru(FxContext c) {
        Entity who = c.entity(), t0 = c.targetEntity();
        if (who == null || t0 == null) return;
        int hit = Math.max(2, Math.round(c.param(0, 8)));
        c.draw(hit + 10, (d, t, a) -> {
            Vec3 z = t0.getPosition(d.partial()).add(0, t0.getBbHeight() * 0.6, 0);
            float gone = CoreCurve.clamp((a - hit - 1) / 8F), hot = CoreCurve.clamp(a / hit);
            for (int i = 0; i < 2; i++) {
                Vec3 m = Ito.hone(who, i == 0 ? "hand_r" : "hand_l", d.partial());
                Ito.haru(d, Ito.NIJIMI.alpha((0.4F + 0.5F * hot) * (1 - gone)), m, z, 0, 0.04, 0.05F + 0.03F * hot);
                Ito.haru(d, Ito.TERU.alpha(1 - gone), m, z, 0, 0.04, 0.016F);
            }
        });
        c.after(hit, () -> {
            Vec3 z = t0.position().add(0, t0.getBbHeight() * 0.6, 0);
            hoop(c, z, KuriButai.SHU, 0.3F, 2.2F, 9);
            c.emit("fire_spark").ramp(KuriButai.SHU).glow(1).bloom(0.8F).at(z).sphere(0.2F).outward().speed(0.12F, 0.36F).gravity(0.012F).drag(0.92F).life(8, 18).size(0.02F, 0.05F).streak(1.8F).burst(26);
            for (int i = 0; i < 5; i++) {
                double u = i * Math.PI * 0.4, w = u + Math.PI * 0.8;
                c.draw(8, (d, t, a) -> {
                    Vec3 r = d.right(), up = d.up(), o = t0.getPosition(d.partial()).add(0, t0.getBbHeight() * 0.6, 0);
                    double k = 0.9 + 0.8 * CoreCurve.out(t);
                    Ito.haru(d, Ito.TERU.alpha(1 - t * t), o.add(r.scale(Math.cos(u) * k)).add(up.scale(Math.sin(u) * k)), o.add(r.scale(Math.cos(w) * k)).add(up.scale(Math.sin(w) * k)), 0, 0, 0.022F);
                });
            }
        });
    }
}
