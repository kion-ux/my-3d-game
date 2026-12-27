package dev.kiso.ninkai.client.jutsu.eiton;

import static dev.kiso.ninkai.jutsu.pack.eiton.Tokoyami.*;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 常闇・岩戸隠れの舞台。時刻はすべて放ってからの tick で、{@code Tokoyami}（サーバー）と同じ数。 */
final class TokoyamiFx {
    /** 戸の向こうの日の光 / 光の消えた世界 / 明けの空 */
    private static final SkyTone HI = SkyTone.of(0x4A3A58, 0xB8705A, 0xFFC878).cloud(0.66F, 0x4A2E40, 0xFFD890).swirl(0.20F).glow(0xFFE0A0, 0.80F).streak(0xFFD080, 0.35F).land(0xFFD8A0, 0.40F, 0.16F).dim(0.22F);
    private static final SkyTone KURA = SkyTone.of(0x010103, 0x020207, 0x05050D).cloud(0.22F, 0x010103, 0x070711).glow(0x000000, 0F).land(0x3A4470, 0.92F, 0.05F).dim(0.88F);
    private static final SkyTone AKE = SkyTone.of(0x1C2048, 0x8A5A78, 0xFFB870).cloud(0.62F, 0x2A2046, 0xFFC890).swirl(0.10F).glow(0xFFE6B0, 0.80F).streak(0xFFD890, 0.45F).land(0x8A78B0, 0.75F, 0.05F).dim(0.78F);
    /** 帯が過ぎたあとの、明るい朝 */
    private static final SkyTone ASA = SkyTone.of(0x6A88C0, 0xE8B49A, 0xFFE0A0).cloud(0.50F, 0xA87888, 0xFFE8C0).glow(0xFFF0C8, 0.60F).streak(0xFFE8B0, 0.35F).land(0xFFE4C0, 0.30F, 0.20F);
    private static final FxRamp ASAHI = FxRamp.stops(0F, 0xB04A1C, 0.35F, 0xF08A30, 0.65F, 0xFFC860, 0.85F, 0xFFEBB0, 1F, 0xFFFBEA), IKI = FxRamp.stops(0F, 0x5A2410, 0.4F, 0xD06A24, 0.75F, 0xFFB450, 1F, 0xFFF0C0);
    private static final FxRamp YAMI_IRO = FxRamp.stops(0F, 0x010103, 0.5F, 0x04040B, 0.8F, 0x0C0D22, 1F, 0x20244C);
    private static final int KIN = 0xFFC468;
    /** 岩戸までの距離、模型の大きさ、日輪の顔の高さ（px） */
    private static final double TOOI = 66;
    private static final float OOKISA = 14, KAO = 36, HABA = 46;

    private TokoyamiFx() {}

    static void register() {
        FxRegistry.register("eiton/tokoyami/iwato", TokoyamiFx::iwato);
        FxRegistry.register("eiton/tokoyami/fuiuchi", TokoyamiFx::fuiuchi);
        FxRegistry.register("eiton/tokoyami/yakeru", TokoyamiFx::yakeru);
    }

    /** 地に落ちる光の帯。haba=半分の幅（投影は絵の縦横比を掛けるので、ここで割り戻す） */
    private static void suji(FxDraw d, FxStyle s, Vec3 p, double haba, float naga, float yaw) {
        d.decal(s, p, new Vec3(0, 1, 0), (float) haba * 8, naga, yaw, 9);
    }

    /** 戸と戸の隙間（ブロック） */
    private static double sukima(Ayakashi n) {
        Vec3 a = n.at("to_r"), b = n.at("to_l");
        return a == null || b == null ? 0 : Math.max(0, a.distanceTo(b) - HABA / 16 * OOKISA);
    }

    private static boolean ikiteru(FxContext c) {
        return c.entity() != null && c.entity().isAlive() && !c.entity().isRemoved();
    }

    private static void iwato(FxContext c) {
        Vec3 f = c.dir.multiply(1, 0, 1).normalize(), r = new Vec3(-f.z, 0, f.x), at = c.pos, d0 = at.add(f.scale(TOOI)).add(0, 3, 0), hi = d0.add(0, KAO / 16 * OOKISA, 0);
        float yaw = (float) (Mth.atan2(f.x, f.z) * Mth.RAD_TO_DEG);
        Ayakashi n = new Ayakashi("jutsu/iwato").play("iwato/tojiru", 0.0001F);
        n.tsuki = f.add(0, 0.4, 0);
        n.fuchi = KIN;
        FxGround g = c.ground(26);
        // 闇の真ん中。術者と敵の両方を包む
        Vec3 mato = c.target;
        c.after(UGOKU, () -> n.play("iwato/tojiru"));
        FxStyle obi = FxStyle.sprite("asahi_obi").ramp(ASAHI).glow(0.30F).bloom(0.45F);
        // 閉じる: 寄ってくる戸、痩せていく光
        c.draw(UGOKU - 2, TOJIRU + 22 - UGOKU, (d, t, age) -> {
            float now = age + UGOKU - 2, kuro = CoreCurve.smooth((now - TOJIRU - 2) / 10);
            to(d, n, d0, f, hi, 1 - 0.985F * kuro, now < TOJIRU + 0.5F ? 1 : 0);
            // 地に落ちる光の道。戸の隙間の幅だけ残り、最後は術者の顔に一筋
            double w = Math.max(Math.min(1.5, sukima(n) * 0.022), 0.055) * (1 - CoreCurve.smooth((now - TOJIRU - 13) / 6));
            float in = CoreCurve.smooth(age / 8), hoso = now < TOJIRU ? 0 : 1 - CoreCurve.smooth((now - TOJIRU - 1) / 13);
            // 閉じきった合わせ目から、なお漏れる最後の一筋。糸になって切れる
            if (hoso > 0.02F) d.beam(FxStyle.strip().ramp(ASAHI).heat(1.15F).soft(0).glow(1).bloom(1).bias(8), d0.subtract(f.scale(6)).add(0, 2, 0), d0.subtract(f.scale(6)).add(0, 64, 0), 1.1F * hoso);
            if (w > 0.01) {
                suji(d, obi.alpha(0.55F * in + 0.45F * CoreCurve.smooth((now - 28) / 12)), at.add(f.scale(16)).add(0, 1, 0), w, 34, yaw);
                d.light(at.add(f.scale(1.6)).add(0, 1.7, 0), 4.5F, KIN, (0.7F + 0.8F * CoreCurve.smooth((now - 28) / 14)) * (1 - CoreCurve.smooth((now - TOJIRU - 13) / 6)) * in);
            }
        });
        // 擦れ合う石のくず
        c.after(TOJIRU, () -> {
            for (int i = 0; i < 9; i++) {
                Vec3 p = d0.add(f.scale(-8)).add(0, 6 + i * 6.5, 0);
                c.emit("dust_ring_side").ramp(FxRamp.stops(0F, 0x1C1A20, 0.5F, 0x5A5550, 0.8F, 0x9A9080, 1F, 0xE0CFA8)).glow(0).lit(0).at(p).sphere(3F, 1).dir(f.scale(-1).add(0, -0.7, 0), 40).speed(0.10F, 0.34F).gravity(0.012F).drag(0.96F).life(16, 34).size(4F, 9F).alpha(Curve.HOLD_FADE).playSpeed().burst(4);
            }
            FxScreen.shake(1.0F, 20, at, 60);
            FxScreen.shake(0.35F, 34, at, 60);
        });
        // 足元の砂が、戸の重さで跳ねる
        for (int t0 : new int[] {UGOKU + 1, UGOKU + 14, UGOKU + 25, TOJIRU}) {
            c.after(t0, () -> c.emit("dust_kick").ramp(c.dustRamp(at)).matte().at(at).ring(7F, 0.9F).upward(20).speed(0.05F, 0.16F).drag(0.9F).life(10, 20).size(0.5F, 1.3F).alpha(Curve.HOLD_FADE).playSpeed().burst(t0 == TOJIRU ? 26 : 9));
        }
        for (int t0 = UGOKU; t0 < TOJIRU; t0 += 5) c.after(t0, () -> FxScreen.shake(0.16F, 6, at, 60));
        yami(c, mato, g);
        ake(c, n, d0, hi, at, mato, f, r, yaw);
        Stage.sky(at.add(f.scale(20)), 200, HI, 7, 26, 12).glowAt(hi);
        c.after(TOJIRU + 1, () -> Stage.sky(at, 110, KURA, 13, OBI_OWARI - TOJIRU - 20, 14));
        c.after(UGOKU, () -> NkSounds.play(c.level, at.add(f.scale(9)).add(0, 6, 0), "eiton.tokoyami.iwato", 4F, 1F));
        c.after(TOJIRU, () -> NkSounds.play(c.level, at.add(f.scale(9)).add(0, 6, 0), "eiton.tokoyami.tojiru", 5F, 1F));
        if (c.mine()) {
            Stage.quiet(YAMI + 4);
            c.after(TOJIRU - 4, () -> Stage.hush(4));
            c.after(TOJIRU, () -> Sakuga.hold(3, 0.05F));
        }
        if (c.entity() instanceof LivingEntity e) tojiruCuts(e, at, f, r, d0, hi);
    }

    /** 岩戸と、その向こうの日。me=明るさ hikari=日の強さ */
    private static void to(FxDraw d, Ayakashi n, Vec3 d0, Vec3 f, Vec3 hi, float me, float hikari) {
        double w = sukima(n);
        if (hikari > 0.01F && w > 0.05) {
            Vec3 ura = d0.add(f.scale(9));
            float big = (float) Math.min(1, w / 40);
            d.at(hi.add(f.scale(12))).face(f.scale(-1)).quad(FxStyle.glow().ramp(ASAHI).heat(1.0F).soft(0).glow(0.5F).bloom(0.5F).alpha(0.55F * hikari * big), (float) Math.min(58, 20 + w * 0.7), 52);
            if (w < 34) {
                d.beam(FxStyle.strip().ramp(ASAHI).heat(1.1F).soft(0).bloom(0.9F).alpha(hikari * (1 - big * 0.6F)), ura.add(0, 3, 0), ura.add(0, 66, 0), (float) w * 1.7F + 0.5F);
            }
        }
        n.me = me;
        n.sen = 0.7F;
        n.draw(d.at(d0).face(f.scale(-1)), OOKISA);
    }

    // ------------------------------------------------------------ 闇

    /** 半径十二の墨。縁は低く燃える影、中には敵の息づかいの灯だけ */
    private static void yami(FxContext c, Vec3 at, FxGround g) {
        FxRamp sumi = FxRamp.stops(0F, 0x010103, 0.45F, 0x05050C, 0.8F, 0x12132A, 1F, 0x2C3158);
        // 墨の天蓋。戸が閉じると裾から這い上がって頭上で塞がり、朝日で裂ける
        FxStyle ten = FxStyle.tile("smoke", "noise").uvA(3, 1.2F).scrollA(0.0016F, 0.0024F).uvB(5, 2).scrollB(-0.002F, 0.001F).warp(0.4F).calm(0.45F).ramp(YAMI_IRO).glow(0).bloom(0).lit(0).soft(0);
        FxStyle cho = FxStyle.sprite("ink_blot").ramp(FxRamp.stops(0F, 0x010103, 0.6F, 0x030309, 1F, 0x070814)).glow(0).bloom(0).lit(0).soft(0);
        c.draw(YAMI - 6, OBI + 8 - YAMI + 6, (d, t, age) -> {
            float now = age + YAMI - 6, up = CoreCurve.smooth(age / 9), tear = CoreCurve.smooth((now - AKERU + 2) / 16);
            if (!ikiteru(c)) tear = 1;
            if (tear >= 1 || up <= 0.02F) return;
            d.at(at.add(0, -1.5, 0)).rotY(now * 0.05F).dome(ten.erode(Math.max(1 - up, tear)), HANKEI + 1.5F, (HANKEI + 1) * Math.max(0.1F, up));
            // 天頂: 筋の集まる所を、いちばん濃い墨だまりで塞ぐ
            if (up > 0.6F) d.at(at.add(0, -1.5 + (HANKEI + 1) * up - 0.9, 0)).rotY(-now * 0.09F).rotX(90).quad(cho.erode(Math.max(1 - up, tear)), 8.5F, 8.5F);
        });
        // 縁の影の炎。輪になって低く燃え続ける
        c.after(YAMI - 4, () -> c.every(AKERU - YAMI, i -> {
            if (i % 3 != 0 || !ikiteru(c)) return;
            for (int k = 0; k < 6; k++) {
                double a = c.random.nextDouble() * Math.PI * 2, x = at.x + Math.cos(a) * HANKEI, z = at.z + Math.sin(a) * HANKEI;
                c.emit("shadow_flame").ramp(sumi).glow(0).lit(0).at(new Vec3(x, g.height(x, z), z)).upward(8).speed(0.01F, 0.05F).life(20, 38).size(1.2F, 3.0F).erode(Curve.of(0, 0.05F, 0.6F, 0.2F, 1, 1)).playSpeed().burst(1);
            }
        }));
        if (!c.mine()) return;
        List<LivingEntity> teki = new ArrayList<>();
        c.every(OBI + 1, i -> {
            if (i % 5 != 0) return;
            if (i < YAMI - 5 || i >= OBI || !ikiteru(c)) {
                teki.clear();
                return;
            }
            teki.clear();
            teki.addAll(c.level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(HANKEI + 3, 8, HANKEI + 3), e -> e != c.entity() && e.isAlive() && !e.isInvisible()));
            teki.sort(Comparator.comparingDouble(e -> e.distanceToSqr(c.entity())));
        });
        // 息: 吐くたびに口元で灯がともり、ふっと前へ流れて消える
        FxStyle tomo = FxStyle.glow().ramp(IKI).bloom(0.6F).soft(0.1F), hitodama = FxStyle.sprite("shadow_wisp").ramp(IKI).glow(0.25F).bloom(0.5F);
        c.draw(YAMI - 2, OBI - YAMI, (d, t, age) -> {
            float in = CoreCurve.smooth(age / 14) * (1 - CoreCurve.smooth((age + YAMI - 2 - AKERU) / 10));
            int k = 0;
            for (LivingEntity e : teki) {
                if (e.isRemoved() || !e.isAlive()) continue;
                float ph = Mth.frac((age + e.getId() * 17) / 38F), iki = ph < 0.18F ? CoreCurve.smooth(ph / 0.18F) : (1 - CoreCurve.smooth((ph - 0.18F) / 0.62F));
                Vec3 look = Vec3.directionFromRotation(0, e.getViewYRot(d.partial())), kuchi = e.getPosition(d.partial()).add(0, e.getEyeHeight() * 0.93, 0).add(look.scale(e.getBbWidth() * 0.5 + 0.12));
                float s = Mth.clamp(e.getBbHeight() / 1.8F, 0.6F, 2.4F);
                d.billboard(tomo.heat(1.0F).alpha(in * (0.55F + 0.45F * iki)), kuchi, s * (0.42F + 0.62F * iki), 0);
                if (ph < 0.8F) d.billboard(hitodama.frameAt(ph / 0.8F).erode(CoreCurve.smooth((ph - 0.35F) / 0.45F)).alpha(in), kuchi.add(look.scale(0.55 * ph)).add(0, 0.30 * ph * ph + 0.05, 0), s * (0.42F + 0.50F * ph), 0);
                if (k++ < 4) d.light(kuchi.add(look.scale(0.4)), 5.5F * s, 0xFFA850, in * (1.2F + 3.0F * iki));
            }
        });
        boolean[] on = {true};
        c.after(AKERU - 4, () -> on[0] = false);
        c.after(YAMI - 2, () -> {
            if (c.entity() != null) LoopSound.follow(c.entity(), "eiton.tokoyami.yami", 1.0F, () -> on[0] && ikiteru(c)).fade(10, 16);
        });
    }

    // ------------------------------------------------------------ 夜明け

    private static void ake(FxContext c, Ayakashi n, Vec3 d0, Vec3 hi, Vec3 cast, Vec3 at, Vec3 f, Vec3 r, float yaw) {
        c.after(TORI, () -> {
            if (ikiteru(c)) NkSounds.play(c.level, at.add(f.scale(10)).add(0, 6, 0), "eiton.tokoyami.tori", 5F, 1F);
        });
        c.after(AKERU - 8, () -> {
            if (!ikiteru(c)) return;
            n.play("iwato/hiraku", 0.0001F);
            Stage.sky(at.add(f.scale(20)), 200, AKE, 12, OBI_OWARI - AKERU - 6, 14).glowAt(hi);
            c.after(OBI_OWARI - AKERU + 2, () -> Stage.sky(at.add(f.scale(20)), 200, ASA, 10, 6, 34).glowAt(hi));
            Stage.shine(() -> hi, 140, KIN, 0.8F, 14, 28, 18);
        });
        c.after(AKERU, () -> {
            if (!ikiteru(c)) return;
            n.play("iwato/hiraku");
            FxScreen.shake(0.45F, 14, at, 60);
            NkSounds.play(c.level, at.add(f.scale(9)).add(0, 5, 0), "eiton.tokoyami.hiraku", 5F, 1F);
            if (c.mine()) Stage.quiet(34);
            if (c.entity() instanceof LivingEntity e) akeCuts(e, cast, at, f, r, d0, hi);
        });
        c.after(OBI - 2, () -> {
            if (ikiteru(c)) NkSounds.play(c.level, at.add(0, 2, 0), "eiton.tokoyami.obi", 4F, 1F);
        });
        FxStyle obi = FxStyle.sprite("asahi_obi").ramp(ASAHI).glow(0.35F).bloom(0.6F);
        FxStyle maku = FxStyle.tile("noise", "smoke").uvA(1.2F, 0.5F).scrollA(0.004F, 0.002F).uvB(2, 0.4F).scrollB(-0.003F, 0.003F).calm(0.7F).ramp(ASAHI).heat(0.95F).glow(1).bloom(0.4F).edge(0.12F, 0.06F).soft(0.6F);
        FxStyle tori = FxStyle.sprite("tori_kage").ramp(FxRamp.stops(0F, 0x04030A, 0.3F, 0x0C0912, 0.7F, 0xF0A040, 1F, 0xFFF0C0)).glow(0).lit(0).soft(0);
        c.draw(AKERU - 6, OWARI - AKERU + 6, (d, t, age) -> {
            if (!ikiteru(c)) return;
            float now = age + AKERU - 6, me = 0.10F + 0.62F * CoreCurve.smooth((now - AKERU - 4) / 26), out = CoreCurve.smooth((now - OWARI + 14) / 14);
            n.kake = CoreCurve.smooth((now - OWARI + 20) / 18);
            if (now < OWARI - 2) to(d, n, d0, f, hi, me, 1 - out);
            // 戸の上に一番鶏
            float naku = now < AKERU + 26 ? 1.01F : 0.01F, nobi = 1 + 0.05F * Mth.sin(now * 0.7F);
            double yoko = -Math.max(0, now - AKERU - 40) * 1.2 - sukima(n) * 0.5;
            if (now < AKERU + 44) d.at(d0.add(f.scale(-9)).add(0, 78 / 16F * OOKISA + 7.6, 0).add(r.scale(yoko - 9))).face(f.scale(-1)).quad(tori.frame(naku), 8.4F, 8.4F * nobi);
            // 帯: 地と生き物をなぞって走る。空の側には薄い幕
            float q = CoreCurve.smooth((now - AKERU - 2) / 8), end = CoreCurve.smooth((now - OBI_OWARI) / 8);
            if (q <= 0 || end >= 1) return;
            double x = obi(now), w = 0.10 + 1.25 * CoreCurve.smooth((now - OBI + 3) / 4) + 5 * end;
            suji(d, obi.alpha(q * (1 - end)), at.add(f.scale(8)).add(r.scale(x)).add(0, 1, 0), w, 34, yaw);
            Vec3 ten = hi.subtract(at);
            d.at(at).cloth(maku.alpha(0.20F * q * (1 - end)), 10, 10, (u, v, nd) -> {
                double s = -16 + 62 * u, k = v * 0.55;
                Vec3 p = f.scale(s).add(r.scale(x)).add(0, 0.1, 0).lerp(ten, k);
                nd.set((float) p.x, (float) p.y, (float) p.z);
            });
            for (int i = 0; i < 3; i++) d.light(at.add(f.scale(-5 + i * 6)).add(r.scale(x)).add(0, 1.6, 0), 6.5F, KIN, 2.2F * q * (1 - end));
        });
        // 帯の縁で舞う塵と、照らされて跳ねる草
        c.every(OBI_OWARI + 1, i -> {
            if (i < OBI || !ikiteru(c)) return;
            Vec3 p = at.add(r.scale(obi(i)));
            for (int k = 0; k < 3; k++) {
                Vec3 q = p.add(f.scale(-13 + 27 * c.random.nextDouble())).add(0, 0.2, 0);
                c.emit("dust_kick").ramp(FxRamp.stops(0F, 0x6A3A20, 0.4F, 0xD08A48, 0.75F, 0xFFD890, 1F, 0xFFF6D8)).heat(0.7F).glow(0.05F).lit(0.3F).at(q).dir(r.add(0, 0.8, 0), 30).speed(0.06F, 0.18F).drag(0.92F).life(8, 15).size(0.18F, 0.48F).alpha(Curve.HOLD_FADE).playSpeed().burst(1);
                c.emit(FxStyle.spark()).ramp(ASAHI).glow(1).bloom(0.8F).at(q).dir(r.add(0, 1.2, 0), 40).speed(0.04F, 0.14F).gravity(-0.002F).drag(0.95F).life(16, 34).size(0.025F, 0.06F).sizeCurve(Curve.SHRINK).burst(2);
            }
        });
    }

    /** 帯に触れた敵: 影が後ろへ焼き付き、金の縁が弾ける */
    private static void yakeru(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        Vec3 p = e.position(), r = c.dir;
        float yaw = (float) (Mth.atan2(r.x, r.z) * Mth.RAD_TO_DEG), h = e.getBbHeight();
        c.ghost(e, FxContext.ghostStyle(ASAHI, 0.9F).heat(1.2F), 7);
        FxStyle ato = FxStyle.sprite("ink_stroke_3").ramp(FxRamp.stops(0F, 0x040308, 0.6F, 0x0C0912, 1F, 0x241A2A)).glow(0);
        c.draw(46, (d, t, age) -> d.decal(ato.erode(CoreCurve.smooth((age - 26) / 20)), p.add(r.scale(h * 1.1)), new Vec3(0, 1, 0), 0.42F + e.getBbWidth() * 0.4F, h * 1.5F * CoreCurve.back(age / 4), yaw, 1.4F));
        c.emit("blast_flash").ramp(ASAHI).glow(0.8F).bloom(0.8F).at(p.add(0, h * 0.6, 0)).speed(0, 0).life(5, 5).size(h * 1.5F).playSpeed().burst(1);
        c.emit(FxStyle.spark()).ramp(ASAHI).glow(1).bloom(1).at(p.add(0, h * 0.6, 0)).dir(r.add(0, 0.4, 0), 50).speed(0.2F, 0.6F).gravity(0.02F).drag(0.93F).life(8, 18).size(0.03F, 0.08F).sizeCurve(Curve.SHRINK).streak(1.6F).burst(26);
        FxScreen.shake(0.35F, 6, p, 30);
    }

    /** 闇からの不意打ち: 灯がふっと吹き消える */
    private static void fuiuchi(FxContext c) {
        float s = c.scale;
        c.emit("ink_splash_3").ramp(FxRamp.stops(0F, 0x05040A, 0.5F, 0x16152C, 0.8F, 0x484E88, 1F, 0xC4CCF4)).glow(0.1F).lit(0).at(c.pos).dir(c.dir.add(0, 0.2, 0), 30).speed(0.15F, 0.4F).drag(0.9F).life(8, 14).size(0.5F * s, 1.3F * s).playSpeed().burst(7);
        c.emit(FxStyle.spark()).ramp(IKI).glow(1).bloom(1).at(c.pos).dir(c.dir, 55).speed(0.12F, 0.4F).gravity(0.01F).drag(0.92F).life(8, 16).size(0.03F, 0.07F).sizeCurve(Curve.SHRINK).streak(1.4F).burst(18);
    }

    // ------------------------------------------------------------ カット割り

    private static void tojiruCuts(LivingEntity e, Vec3 at, Vec3 f, Vec3 r, Vec3 d0, Vec3 hi) {
        CutList k = CutList.of(e, JutsuRank.A);
        // 一: 柏手
        k.cut(9).from(k.me(1.5, 1.25, 2.3)).to(k.me(1.15, 1.35, 1.7)).look(k.me(0, 1.30, 0.45)).roll(-6, 2).fov(0.0F, -0.12F);
        // 二: 術者の背に伏せて。左右の空から岩が寄る
        k.cut(17).from(k.me(-1.6, 0.55, -3.0)).to(k.me(-0.9, 0.85, -4.6)).look(k.me(0, 3.2, 8)).lookTo(CutList.at(d0.add(0, 25, 0))).roll(5, 0).fov(0.10F, 0.18F).wipe(Sakuga.Wipe.HARAI, 6, 0xC8BFA8);
        // 三: 空の上で、割れていた日輪の顔が合わさる
        k.cut(19).from(CutList.at(hi.subtract(f.scale(54)).add(r.scale(7)).add(0, -9, 0))).to(CutList.at(hi.subtract(f.scale(40)).add(r.scale(1)).add(0, -3, 0))).look(CutList.at(hi.add(0, 1, 0))).roll(-4, 1).fov(0.04F, -0.08F).free().wipe(Sakuga.Wipe.KIRI, 5, KIN);
        // 四: 術者の背から。地を渡る最後の一筋が糸になり、裾から這い上がる墨に呑まれる
        k.cut(14).from(k.me(1.5, 0.55, -3.4)).to(k.me(0.8, 0.45, -5.0)).look(CutList.at(d0.add(0, 30, 0))).lookTo(CutList.at(d0.add(0, 24, 0))).roll(-3, 0).fov(0.16F, 0.10F).ease(CutList::out).free();
        k.out(6);
        k.gaze(2, 6, CutList.at(d0.add(0, 16, 0)), 0.9F).gaze(UGOKU + 14, 10, CutList.at(hi), 0.9F, 3, 0).gaze(TOJIRU, 5, CutList.at(hi), 1F, -2, 0.4F).gaze(YAMI, 8, null, 0);
        k.play();
    }

    private static void akeCuts(LivingEntity e, Vec3 cast, Vec3 at, Vec3 f, Vec3 r, Vec3 d0, Vec3 hi) {
        CutList k = CutList.of(e, JutsuRank.A);
        // 五: 闇の底から。戸が一寸ずつ開き、上で鶏が鳴く
        k.cut(13).from(CutList.at(cast.subtract(f.scale(5)).subtract(r.scale(2)).add(0, 0.9, 0))).to(CutList.at(cast.subtract(f.scale(3.4)).subtract(r.scale(1.2)).add(0, 1.2, 0))).look(CutList.at(d0.add(0, 44, 0))).lookTo(CutList.at(d0.add(0, 34, 0))).roll(-3, 0).fov(0.12F, 0.04F).free();
        // 六: 闇の側から待ち受ける。光の刃が草と敵をなぞりながら、こちらへ迫って来て、画面を白く過ぎる
        k.cut(25).from(CutList.at(at.add(r.scale(12)).subtract(f.scale(4)).add(0, 2.6, 0))).to(CutList.at(at.add(r.scale(9.5)).subtract(f.scale(3)).add(0, 1.7, 0))).look(CutList.at(at.subtract(r.scale(9)).add(f.scale(4.5)).add(0, 0.8, 0))).lookTo(CutList.at(at.subtract(r.scale(2)).add(f.scale(3.5)).add(0, 1.3, 0))).roll(5, -2).fov(0.10F, 0.04F).ease(CutList::linear).free().wipe(Sakuga.Wipe.HARAI, 6, 0xFFD890);
        k.out(9);
        k.gaze(1, 7, CutList.at(d0.add(0, 30, 0)), 0.85F).gaze(OBI - AKERU, 8, CutList.at(at.add(f.scale(4)).subtract(r.scale(4)).add(0, 1, 0)), 0.75F, -3, 0).gaze(OBI - AKERU + 12, 10, CutList.at(at.add(f.scale(4)).add(r.scale(4)).add(0, 1, 0)), 0.7F, 3, 0).gaze(42, 8, null, 0);
        k.play();
    }
}
