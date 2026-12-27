package dev.kiso.ninkai.client.jutsu.raiton;

import static dev.kiso.ninkai.jutsu.pack.raiton.Tengen.*;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.Sky;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * 天元・雷の一局。
 * 題: 天の碁打ち。戦場は榧の盤、稲妻は盤の線に沿って直角にだけ折れる。
 * 流れ: 指を一本立てると十九路が走る(13) → 扇で指すたび雲の上から大石が落ちる(八手) → 囲んだ目が雷の柱で満ちる(88) → 静けさ。天の手が降りる(92〜) → 天元(137) → 盤の端まで光の柱が四角く走る → 石は碁笥へ、一礼。
 * 見せ場の1枚: 三人称は、小さな術者の肩越しに、月明かりの雲から降りた白磁の手と黒い大石。一人称は、盤の向こうへ振り下ろされるその手。
 */
final class TengenFx {
    /** 榧の盤: 飴色から蜜色 */
    private static final FxRamp KAYA = FxRamp.stops(0F, 0x24130A, 0.18F, 0x5A3518, 0.40F, 0x9A6428, 0.58F, 0xC68E3E, 0.76F, 0xE6BE6C, 1F, 0xFFF0C4);
    /** 稲妻: 藍の縁、青白い胴、白い芯 */
    static final FxRamp INA = FxRamp.stops(0F, 0x0A0F3A, 0.20F, 0x1E2C96, 0.42F, 0x4C74F0, 0.62F, 0x92C2FF, 0.82F, 0xE2F3FF, 1F, 0xFFFFFF);
    private static final FxRamp KUMO = FxRamp.stops(0F, 0x0A0C1E, 0.20F, 0x191E40, 0.40F, 0x333B6C, 0.60F, 0x6F6E9A, 0.78F, 0xC9A98C, 0.92F, 0xF6E2B4, 1F, 0xFFFAEA);
    private static final FxRamp SUMI = FxRamp.stops(0F, 0x05060C, 1F, 0x0C0E1C);
    private static final FxRamp YAKE = FxRamp.stops(0F, 0x0B0908, 0.35F, 0x1C130E, 0.55F, 0x53230F, 0.75F, 0xD86A24, 1F, 0xFFD890);
    private static final SkyTone YORU = SkyTone.of(0x03040F, 0x11173C, 0x565488).stars(1).cloud(0.62F, 0x0C0F28, 0xF0CE94).swirl(0.55F).glow(0xFFE6B4, 0.55F).land(0xCFC8EC, 0.50F, 0.34F).dim(0.42F);
    /** 白と黒。碁石の二色だけの影絵 */
    private static final Kage SHIROKURO = Kage.of(0xF6F1E4, 0x07080F, 0xFFFFFF, 1).then(0x07080F, 0xF6F1E4, 0xC8DCFF, 1);
    private static final int BLUE = 0xA8CCFF, TSUKI = 0xFFE4B4;
    /** 打つ瞬間の、天の手の石の置き場（手首から見た px。x 横 y 上 z 前）。fx_raiton_plus.ten_no_te_clips の 45 tick */
    private static final Vec3 ISHI = new Vec3(5.6, -21.1, 60.8);

    private TengenFx() {}

    static void register() {
        FxRegistry.register("raiton/tengen/kyoku", c -> new Kyoku(c).hajime());
    }

    private static float clamp(float v) {
        return CoreCurve.clamp(v);
    }

    private static float hash(int n) {
        return RaiBolt.hash(n);
    }

    /** 一局 */
    private static final class Kyoku {
        final FxContext c;
        final Vec3 at, f, r;
        final float yaw;
        final FxGround ground;
        final LivingEntity who;
        final Vec3[] hoshi = new Vec3[TE.length];
        /** 打ち手が倒れた tick。負なら続いている */
        float yaburu = -1;
        final int seed;

        Kyoku(FxContext c) {
            this.c = c;
            at = c.target;
            Vec3 d = c.dir.multiply(1, 0, 1);
            f = d.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : d.normalize();
            r = new Vec3(-f.z, 0, f.x);
            yaw = (float) Math.toDegrees(Math.atan2(f.x, f.z));
            ground = FxGround.around(c.level, at, 28);
            who = c.entity() instanceof LivingEntity e ? e : null;
            seed = c.raw.seed() & 0xFFFF;
            for (int i = 0; i < TE.length; i++) hoshi[i] = ten(TE[i][0], TE[i][1]);
        }

        /** 盤の上の点（路の数）。高さは地面 */
        Vec3 ten(double x, double y) {
            Vec3 p = me(at, f, x, y);
            return new Vec3(p.x, ground.height(p.x, p.z), p.z);
        }

        /** 途中で術者が倒れた時に崩れる割合 */
        float gone(float age) {
            return yaburu < 0 ? 0 : clamp((age - yaburu) / 16);
        }

        boolean tuzuku() {
            return yaburu < 0;
        }

        void hajime() {
            Vec3 ue = at.add(r.scale(16)).add(f.scale(20)).add(0, 34, 0);
            Sky sky = Stage.sky(at, 160, YORU, 7, REI + 8, 64).glowAt(ue);
            Stage.shine(() -> ue, 110, TSUKI, 0.62F, 8, REI, 40);
            c.every(AMA + 34, i -> {
                if (yaburu < 0 && who != null && !who.isAlive()) {
                    yaburu = i;
                    sky.end();
                }
            });
            aizu();
            ban();
            for (int i = 0; i < TE.length; i++) te(i);
            kakoi();
            goke();
            if (who != null) new Sensu(c).draw();
            Vec3 mid = at.add(0, 1.2, 0);
            c.after(AMA - 2, () -> {
                if (tuzuku()) ten_no_te();
            });
            c.after(UCHI, () -> {
                if (tuzuku()) tengen();
            });
            if (who != null) cuts(mid);
            if (c.mine()) {
                Stage.quiet(REI + 50);
                c.after(UCHI - 4, () -> run(() -> Stage.hush(4)));
                c.after(UCHI - 3, () -> run(() -> Sakuga.hold(3, 0.06F)));
                c.after(UCHI, () -> run(() -> Stage.kage(SHIROKURO, () -> mid)));
                c.after(UCHI + 3, () -> run(() -> Sakuga.look(Sakuga.Look.HANGA, 1, 4, 6, 0x0B0C1E, 0xF0C878)));
            }
        }

        private void run(Runnable x) {
            if (tuzuku()) x.run();
        }

        /** 立てた指の先に、星がひとつ灯る */
        private void aizu() {
            FxAnchor yubi = c.bone("hand_r");
            FxPose q = new FxPose();
            FxStyle hoshi = FxStyle.flare().ramp(INA).heat(1.2F).glow(1).bloom(1).front(), halo = FxStyle.glow().ramp(INA).heat(0.8F).glow(1).bloom(0.6F).front();
            c.draw(2, 18, (d, t, age) -> {
                if (!yubi.resolve(d.partial(), q)) return;
                float k = CoreCurve.out(age / 3) * (1 - CoreCurve.smooth((age - 8) / 10)), z = q.view ? 0.35F : 1;
                FxDraw o = d.anchor(q).move(0, 0, q.view ? 0.10 : 0.16);
                o.billboard(halo.alpha(k), 0.8F * z * k, 0);
                o.billboard(hoshi.alpha(k), (0.5F + 0.12F * Mth.sin(age * 1.7F)) * z * k, age * 3);
                if (!q.view) d.light(q.pos(), 6, BLUE, 1.6F * k);
            });
        }

        // ------------------------------------------------------------ 盤

        private void ban() {
            FxStyle kaya = FxStyle.sprite("tengen_kaya").ramp(KAYA).glow(0).bloom(0).lit(0.30F), sen = FxStyle.sprite("tengen_ban").ramp(INA).glow(0.80F).bloom(0.8F);
            float size = 20.4F;
            c.draw(UCHI + 46, (d, t, age) -> {
                float run = clamp((age - 1.5F) / (BAN - 1)), gone = gone(age), pulse = 0, go = clamp((age - UCHI - 4) / 30);
                for (int k : TOKI) if (age >= k) pulse += (float) Math.exp(-(age - k) * 0.35F);
                float hari = age > AMA ? CoreCurve.smooth((age - AMA) / 36) * (age < UCHI ? 1 : 0) : 0, uchi = age >= UCHI ? (float) Math.exp(-(age - UCHI) * 0.06F) : 0;
                d.decal(kaya.heat(0.86F + 0.05F * pulse + 0.18F * uchi).erode(Math.max(Math.max(1 - run, gone), CoreCurve.smooth(go))), at, size, yaw, 9);
                float er = Math.max(Math.max(1 - run * 1.02F, gone), clamp((age - UCHI - 14) / 30));
                d.decal(sen.heat(0.80F + 0.6F * pulse + 1.2F * uchi + 0.12F * hari * Mth.sin(age * 0.5F)).alpha(0.92F).erode(er), at, size, yaw, 9);
                if (run > 0 && gone < 0.5F && age < UCHI + 20) d.light(at.add(0, 2.5, 0), 20, TSUKI, 0.5F + 0.6F * Math.min(1, pulse));
            });
            // 走る線の先頭: 奥へ伸びる十九本の火花
            FxStyle saki = RaiBolt.light(INA);
            c.draw(BAN + 4, (d, t, age) -> {
                for (int i = -HASHI; i <= HASHI; i++) {
                    float k = clamp((age - 1.5F) / (BAN - 1)), y = (k - 0.06F - 0.10F * Math.abs(i) / 9F) / 0.50F;
                    if (y < 0 || y > 1.02F) continue;
                    double b = -HASHI + 18 * y, a = Math.max(-HASHI, b - 2.6);
                    d.beam(saki, ten(i, a).add(0, 0.12, 0), ten(i, Math.min(HASHI, b)).add(0, 0.16, 0), 0.13F);
                }
            });
            // 足元から巻き上がる塵と、盤の金箔
            c.emit("dust_kick").ramp(c.dustRamp(c.pos)).matte().at(c.pos.add(0, 0.1, 0)).ring(0.9F, 0.3F).outward().speed(0.10F, 0.24F).drag(0.86F).life(12, 20).size(0.22F, 0.42F).after(3).burst(10);
            c.emit("kinpaku").ramp(FxRamp.GOLD).glow(0.35F).bloom(0.3F).at(at.add(0, 0.3, 0)).box(17, 0.2F, 17).upward(40).speed(0.02F, 0.10F).gravity(-0.0012F).turbulence(0.006F, 0.4F).drag(0.97F).life(50, 90).size(0.05F, 0.11F).tumble().pickFrame().alpha(Curve.HOLD_FADE).after(5).burst(60);
        }

        // ------------------------------------------------------------ 一手

        private void te(int n) {
            Vec3 p = hoshi[n];
            int toki = TOKI[n], modoru = REI + 8 + n * 3;
            boolean kuro = n % 2 == 0;
            FxModel ishi = new FxModel(kuro ? "jutsu/ishi_kuro" : "jutsu/ishi_shiro");
            FxStyle hada = ishi.plain().lit(0.25F).glow(0).bloom(0.10F).soft(0), kage = FxStyle.disc().ramp(SUMI).glow(0).bloom(0).lit(0);
            FxStyle o = RaiBolt.light(INA).edge(0.45F, 0), halo = FxStyle.glow().ramp(INA).heat(0.9F).bloom(0.7F).soft(0);
            float muki = hash(seed + n * 7) * 360;
            Vec3 saki = wan(n % 2 == 0);
            c.draw(modoru + 12, (d, t, age) -> {
                float gone = gone(age);
                if (age < toki - 12 || gone >= 1 || yaburu >= 0 && yaburu < toki) return;
                float yoi = clamp((age - toki + 12) / 11);
                if (age < toki) d.decal(kage.alpha(0.62F * yoi), p, 2.6F - 1.1F * yoi, 0, 3);
                if (age < toki - 4) return;
                float u = age - toki;
                double y = u < 0 ? -u * 11 : 0;
                float kata = u < 0 ? 0 : 7 * (float) (Math.exp(-u * 0.34F) * Math.cos(u * 1.9F)), kie = clamp((age - modoru) / 9), s = 1;
                Vec3 q = p.add(0, 0.42 + y, 0);
                if (kie > 0) {
                    // 碁笥へ: 小さくなりながら弧を描いて戻る
                    float k = CoreCurve.in(kie) * 0.4F + 0.6F * kie;
                    q = q.lerp(saki, k).add(0, 5.5 * Math.sin(Math.PI * k), 0);
                    s = Mth.lerp(CoreCurve.out(kie), 1, 0.05F);
                    d.beam(o, q.add(p.subtract(q).normalize().scale(1.6)), q, 0.05F);
                    d.billboard(halo.alpha(0.6F), q, 0.35F, 0);
                    if (kie >= 1) return;
                }
                if (u < 0) {
                    d.beam(o, q.add(0, 26, 0), q, 1.5F);
                    d.billboard(halo.alpha(0.8F), q, 3.2F, 0);
                }
                d.at(q).litFrom(p.add(0, 1.5, 0)).rotY(muki).rotX(kata);
                ishi.draw(d, s, hada.erode(gone).heat(1));
                if (u >= 0 && kie <= 0) d.decal(kage.alpha(0.5F * (1 - gone)), p, 1.75F, 0, 2);
            });
            c.after(toki, () -> {
                if (tuzuku()) uchi(p, n);
            });
        }

        /** 石が盤を打つ。雲からの一筋、縦横へ走る直角の稲妻、跳ねる塵 */
        private void uchi(Vec3 p, int n) {
            FxStyle nuri = RaiBolt.paint(INA), hikari = RaiBolt.light(INA), wa = FxStyle.ring(0.90F, 0.07F).ramp(INA).glow(1).bloom(1), shida = FxStyle.sprite("tengen_shida").ramp(INA).glow(0.9F).bloom(1), halo = FxStyle.glow().ramp(INA).heat(1.0F).bloom(0.8F).soft(0.5F);
            int s0 = seed + n * 101;
            float turn = yaw + 90 * (n % 4);
            c.draw(12, (d, t, age) -> {
                int s = s0 + (int) (age / 2) * 13;
                if (age < 7) {
                    float k = 1 - age / 7;
                    Vec3 top = p.add(RaiBolt.swing(s0) * 7, 46, RaiBolt.swing(s0 + 3) * 7);
                    Vec3[] b = RaiBolt.kink(top, p.add(0, 0.9, 0), 13, 1.7, s);
                    RaiBolt.line(d, nuri, b, 0.34F + 0.5F * k, 0.30F + 0.6F * k, 0, 1);
                    RaiBolt.line(d, hikari, b, 0.10F + 0.16F * k, 0.10F + 0.2F * k, 0, 1);
                    RaiBolt.forks(d, hikari, b, 5, 7, 0.9, 0.12F * k + 0.03F, s + 5);
                }
                d.billboard(halo.alpha(1 - t), p.add(0, 1, 0), 4.6F * (1 - 0.5F * t), 0);
                d.decal(wa.alpha(1 - t), p, 1.4F + 4.2F * CoreCurve.out(t), 0, 3);
                d.light(p.add(0, 1.5, 0), 11, BLUE, 2.2F * (1 - t));
            });
            c.draw(26, (d, t, age) -> d.decal(shida.heat(1.25F - 0.6F * t).erode(Math.max(1 - clamp(age / 5), CoreCurve.smooth((age - 9) / 17))), p, 6.6F, turn, 3));
            // 盤の線を伝う稲妻。交わりでだけ直角に折れる
            for (int k = 0; k < 6; k++) {
                Vec3[] m = michi(TE[n][0], TE[n][1], k % 4, s0 + k * 29);
                float okure = k * 0.4F;
                c.draw(15, (d, t, age) -> {
                    float h = clamp((age - okure) / 6), b = clamp((age - okure - 5) / 8);
                    RaiBolt.line(d, nuri, m, 0.17F, 0.10F, b, h);
                    RaiBolt.line(d, hikari, m, 0.07F, 0.05F, b, h);
                });
            }
            c.emit("dust_ring").ramp(c.dustRamp(p)).matte().flat().at(p.add(0, 0.15, 0)).speed(0, 0).life(12, 12).size(3.0F).sizeCurve(Curve.of(0, 0.4F, 0.3F, 1, 1, 1.4F)).erode(Curve.of(0, 0, 0.5F, 0.15F, 1, 1)).burst(1);
            c.emit("smoke_billow").ramp(c.dustRamp(p)).matte().soft(1).at(p.add(0, 0.2, 0)).ring(1.5F, 0.3F).outward().speed(0.16F, 0.34F).lift(0.04F).drag(0.84F).life(16, 28).size(0.55F, 1.0F).sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 1.3F)).erode(Curve.of(0, 0, 0.5F, 0.1F, 1, 1)).rotation(-50, 50).burst(11);
            c.emit("kinpaku").ramp(FxRamp.GOLD).glow(0.4F).bloom(0.3F).at(p.add(0, 0.4, 0)).ring(1.4F, 0.3F).upward(50).speed(0.18F, 0.45F).gravity(0.02F).drag(0.92F).life(20, 44).size(0.06F, 0.13F).tumble().pickFrame().alpha(Curve.HOLD_FADE).burst(12);
            c.emit("bolt_spark").ramp(INA).glow(1).bloom(1).at(p.add(0, 0.6, 0)).ring(1.4F, 0.3F).upward(70).speed(0.15F, 0.5F).gravity(0.02F).drag(0.92F).life(6, 14).size(0.2F, 0.4F).burst(8);
            FxScreen.shake(n < 4 ? 0.42F : 0.34F, 7, p, 40);
        }

        /** 盤の線の上だけを通る道。二、三路進んでは直角に折れる */
        private Vec3[] michi(int x, int y, int dir, int s) {
            List<Vec3> q = new ArrayList<>();
            q.add(ten(x, y).add(0, 0.2, 0));
            int a = dir;
            for (int i = 0; i < 5; i++) {
                int n = 1 + (int) (hash(s + i * 3) * 2.6F);
                for (int j = 0; j < n; j++) {
                    int nx = x + (a == 0 ? 1 : a == 2 ? -1 : 0), ny = y + (a == 1 ? 1 : a == 3 ? -1 : 0);
                    if (Math.abs(nx) > HASHI || Math.abs(ny) > HASHI) break;
                    x = nx;
                    y = ny;
                    q.add(ten(x, y).add(0, 0.2, 0));
                }
                a = i % 2 == 0 ? (dir + (hash(s + i * 5 + 1) < 0.5F ? 1 : 3)) % 4 : dir;
            }
            return q.toArray(new Vec3[0]);
        }

        // ------------------------------------------------------------ 囲み

        /** 四隅が揃うと外の枠が、四方が揃うと内の囲みが閉じ、目のひとつずつが雷の柱で満ちる */
        private void kakoi() {
            // 囲みの中の線分（重なりなし）
            List<double[]> seg = new ArrayList<>();
            for (int i = -3; i <= 3; i++) for (int j = -3; j <= 3; j++) {
                if (Math.abs(i + 0.5) + Math.abs(j) <= 3 && i < 3) seg.add(new double[] {i, j, i + 1, j});
                if (Math.abs(i) + Math.abs(j + 0.5) <= 3 && j < 3) seg.add(new double[] {i, j, i, j + 1});
            }
            FxStyle hashira = FxStyle.tile("crack", "noise").uvA(1.0F, 0.40F).scrollA(0, 0.09F).uvB(1.2F, 0.6F).scrollB(0, 0.13F).ramp(INA).heat(1.35F).glow(0.40F).bloom(0.7F).edge(0.02F, 0.30F).edgeSoft(0.2F).soft(0.3F);
            FxStyle fuchi = RaiBolt.light(INA), waku = FxStyle.tile("flow", "noise").uvA(3, 0.7F).scrollA(0.06F, 0.03F).uvB(4, 0.8F).scrollB(-0.04F, 0.05F).calm(0.4F).ramp(INA).glow(0.45F).bloom(0.7F).edge(0, 0.42F).edgeSoft(0.2F);
            c.draw(UCHI + 6, (d, t, age) -> {
                float gone = Math.max(gone(age), clamp((age - UCHI) / 5));
                if (age >= TOKI[3] && age < UCHI) {
                    // 外の枠: 四隅の星を結ぶ低い光の土手
                    float k = clamp((age - TOKI[3]) / 5), h = 0.7F + 2.8F * (float) Math.exp(-(age - TOKI[3]) * 0.20F), er = Math.max(gone, 0.30F * clamp((age - KAKOMI) / 10));
                    waku.heat(1.0F).erode(er);
                    dote(d, waku, 6, k, h, 0.25F);
                }
                if (age >= KAKOMI && age < UCHI + 5) {
                    float u = age - KAKOMI, sei = CoreCurve.smooth((age - UCHI + 14) / 12);
                    for (int i = 0; i < seg.size(); i++) {
                        double[] g = seg.get(i);
                        float w = hash(seed + i * 17), far = (float) Math.hypot(g[0] + g[2], g[1] + g[3]) * 0.5F, b = u - (6 - far) * 0.5F;
                        if (b < 0) continue;
                        // 満ちる時は六ブロック吹き上がり、あとは膝の高さで息をする
                        float h = 6.6F * (float) (Math.exp(-b * 0.16F)) * CoreCurve.out(b / 2.5F) + (0.7F + 0.5F * w) * (0.8F + 0.2F * Mth.sin(age * 0.4F + i)) + 1.6F * sei * w;
                        Vec3 a = ten(g[0], g[1]), z = ten(g[2], g[3]);
                        kabe(d, hashira.heat(1.15F + 0.5F * (float) Math.exp(-b * 0.2F)).erode(gone), a, z, h);
                    }
                    // 囲みの縁は段々に折れる稲妻
                    int s = seed + (int) (age / 3);
                    for (int q = 0; q < 4; q++) {
                        int sx = q < 2 ? 1 : -1, sy = q % 2 == 0 ? 1 : -1;
                        for (int i = 0; i < 3; i++) {
                            Vec3 a = ten(sx * i, sy * (3 - i)), b = ten(sx * (i + 1), sy * (3 - i)), e = ten(sx * (i + 1), sy * (2 - i));
                            float y = 0.25F + 0.5F * hash(s + q * 7 + i);
                            d.beam(fuchi.alpha((1 - gone) * (0.6F + 0.4F * hash(s + q * 3 + i * 5))), a.add(0, y, 0), b.add(0, y, 0), 0.10F);
                            d.beam(fuchi, b.add(0, y, 0), e.add(0, y, 0), 0.10F);
                        }
                    }
                    d.light(at.add(0, 2, 0), 13, BLUE, (1 - gone) * (0.6F + 1.2F * (float) Math.exp(-u * 0.2F)));
                }
            });
            c.after(KAKOMI, () -> {
                if (!tuzuku()) return;
                FxScreen.shake(0.6F, 12, at, 40);
                c.emit("bolt_spark").ramp(INA).glow(1).bloom(1).at(at.add(0, 0.5, 0)).box(5, 0.3F, 5).upward(20).speed(0.25F, 0.8F).drag(0.92F).life(8, 18).size(0.2F, 0.45F).burst(26);
            });
        }

        /** 一枚の雷の壁。根元が熱く、先は千切れる */
        private void kabe(FxDraw d, FxStyle s, Vec3 a, Vec3 b, float h) {
            d.at(a).cloth(s, 1, 4, (u, v, o) -> {
                o.set((float) ((b.x - a.x) * u), (float) ((b.y - a.y) * u) + v * h, (float) ((b.z - a.z) * u));
                o.heat = 1.25F - 0.85F * v;
                o.erode = 0.55F * v * v;
            });
        }

        /** 真ん中から等しい距離の、四角い土手。k は各辺が角から伸びる割合 */
        private void dote(FxDraw d, FxStyle s, double half, float k, float h, float temae) {
            for (int q = 0; q < 4; q++) {
                int m = q;
                d.at(at).cloth(s, 18, 3, (u, v, o) -> {
                    double w = (u * 2 - 1) * half, x, y;
                    // 角から中ほどへ伸びる
                    double e = Math.signum(w) * (half - (half - Math.abs(w)) * k);
                    x = m == 0 ? e : m == 1 ? half : m == 2 ? -e : -half;
                    y = m == 0 ? half : m == 1 ? -e : m == 2 ? -half : e;
                    Vec3 p = ten(x, y);
                    o.set((float) (p.x - at.x), (float) (p.y - at.y) + v * h * (m == 2 ? temae : 1), (float) (p.z - at.z));
                    o.heat = 1.2F - 0.8F * v;
                    o.erode = 0.5F * v * v;
                });
            }
        }

        // ------------------------------------------------------------ 天の手

        private Vec3 ishiNoBasho = Vec3.ZERO;

        private void ten_no_te() {
            double up = ue(at.add(0, 2, 0), 44);
            float size = 4.7F * Mth.clamp((float) up / 30, 0.42F, 1), k = size / 16;
            // 腕は右の奥の空から。指先の向き g
            Vec3 g = r.scale(-0.86).add(f.scale(-0.50)).normalize(), side = new Vec3(g.z, 0, -g.x);
            Vec3 base = at.add(0, 3.3 * k, 0).subtract(side.scale(ISHI.x * k)).subtract(g.scale(ISHI.z * k)).subtract(0, ISHI.y * k, 0);
            FxModel te = new FxModel("jutsu/ten_no_te").wind(0.55F).play("ten_no_te/utsu"), ishi = new FxModel("jutsu/ishi_kuro");
            FxStyle hada = te.plain().lit(0.10F).glow(0).bloom(0.16F).soft(0), kuro = ishi.plain().lit(0.10F).glow(0).bloom(0.12F).soft(0);
            FxStyle halo = FxStyle.glow().ramp(INA).heat(0.8F).bloom(0.7F).soft(0), ito = RaiBolt.light(INA), kage = FxStyle.disc().ramp(SUMI).glow(0).bloom(0).lit(0);
            ishiNoBasho = base.add(0, 6 * size, 0);
            int zure = 2, u0 = UCHI - AMA + zure;
            float oo = 8.6F * k / 1.5F;
            c.draw(118, (d, t, age) -> {
                float clip = age - zure, born = clamp(age / 5), kieru = CoreCurve.smooth((age - 98) / 18);
                te.body.visible("ishi", clip < 45);
                te.draw(d.at(base).face(g), size, hada.erode(Math.max(1 - born, kieru)));
                Vec3 p = te.at("ishi_o");
                if (p != null) ishiNoBasho = p;
                if (clip < 45) {
                    float tame = CoreCurve.smooth((clip - 14) / 26);
                    d.decal(kage.alpha(0.30F + 0.35F * tame), at, 5.6F - 2.6F * tame, 0, 4);
                    if (p != null && clip > 10) {
                        d.billboard(halo.alpha(0.30F + 0.30F * tame), p, size * (0.9F + 0.3F * tame), 0);
                        int s = seed + (int) (age / 3) * 7;
                        // 石に集まる雷。直角に折れて石の縁を這う
                        for (int i = 0; i < 5; i++) {
                            if (hash(s + i) > 0.45F + 0.55F * tame) continue;
                            double a = hash(s + i * 3) * Mth.TWO_PI, q = size * (0.62 + 0.8 * hash(s + i * 5));
                            Vec3 z = p.add(Math.cos(a) * q, RaiBolt.swing(s + i * 7) * size * 0.7, Math.sin(a) * q);
                            RaiBolt.line(d, ito, new Vec3[] {z, new Vec3(z.x, p.y, z.z), new Vec3(p.x, p.y, z.z), p}, 0.12F, 0.30F, 0, 1);
                        }
                        d.light(p, 16, BLUE, 0.8F + 2.2F * tame);
                    }
                    // 振り下ろす筋
                    if (clip > 42.2F && p != null) for (int i = 0; i < 9; i++) {
                        Vec3 q = p.add(side.scale(RaiBolt.swing(i * 5) * size * 1.7)).add(g.scale(RaiBolt.swing(i * 7 + 2) * size * 1.2));
                        d.beam(ito.alpha(0.5F), q.add(0, 9 + 6 * hash(i), 0), q.add(0, 1.5, 0), 0.12F);
                    }
                } else if (clip < u0 + 60) {
                    // 天元に残った大石
                    float u = clip - 45, ku = clamp((u - 27) / 14);
                    d.at(at.add(0, 3.3 * k - 0.35 * clamp(u / 2), 0)).rotX(4 * (float) (Math.exp(-u * 0.25F) * Math.cos(u * 1.6F)));
                    ishi.draw(d, oo, kuro.erode(CoreCurve.smooth(ku)));
                }
            });
            kumo(base.add(g.scale(-size * 5.2)).add(0, size * 5.6, 0), size, g);
            // 袖の風が盤をなでる
            c.emit("wind_streak").ramp(KUMO).heat(1.1F).glow(0.2F).at(at.add(0, 3, 0)).box(12, 3, 12).dir(g, 12).speed(0.35F, 0.7F).drag(0.95F).life(12, 22).size(0.6F, 1.3F).alpha(0.7F, Curve.FADE).after(8).rate(1.6F, 14);
        }

        /** 空へ、天井までの高さ */
        private double ue(Vec3 p, double max) {
            HitResult h = c.level.clip(new ClipContext(p, p.add(0, max, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
            return h.getType() == HitResult.Type.MISS || c.level.getBlockState(BlockPos.containing(h.getLocation().add(0, 0.1, 0))).is(net.minecraft.tags.BlockTags.LEAVES) ? max : h.getLocation().y - p.y;
        }

        /** 袖の根元を隠す雲の輪。月明かりが奥から縁を金に染める */
        private void kumo(Vec3 p, float size, Vec3 g) {
            FxStyle puff = FxStyle.sprite("smoke_poof").ramp(KUMO).glow(0).bloom(0.10F).lit(0).soft(2), usu = FxStyle.sprite("mist_loop").ramp(KUMO).glow(0).bloom(0).lit(0).soft(3), ura = FxStyle.glow().ramp(FxRamp.GOLD).heat(0.55F).bloom(0.4F).soft(0);
            int n = 46;
            c.draw(122, (d, t, age) -> {
                float in = CoreCurve.out(age / 12), gone = CoreCurve.smooth((age - 92) / 28);
                d.billboard(ura.alpha(0.34F * in * (1 - gone)), p.add(0, size, 0), size * 4.2F, 0);
                for (int i = 0; i < n; i++) {
                    float w = hash(seed + i * 3), q = hash(seed + i * 5 + 1), an = i * 2.39996F + age * 0.010F * (1.3F - q), rad = size * (0.9F + 2.9F * (float) Math.sqrt((i + 0.5F) / n)) * (0.4F + 0.6F * in);
                    float big = size * (0.50F + 0.75F * q * q) * (0.5F + 0.5F * in), er = Math.max(clamp(1 - age / (3 + 7 * q)), clamp(gone * 1.7F - 0.7F * q));
                    Vec3 z = p.add(Math.sin(an) * rad, size * (0.5F * w - 0.10F * rad / size), Math.cos(an) * rad);
                    // 月の側ほど明るい
                    float hi = (float) (Math.sin(an) * r.x + Math.cos(an) * r.z), heat = 0.34F + 0.26F * w + 0.34F * Math.max(0, 0.6F - Math.abs(hi - 0.2F)) + (rad < size * 2 ? 0.22F : 0);
                    d.billboard(puff.frame(6.5F + 2 * w + 0.8F * Mth.sin(age * 0.05F + i)).heat(heat).erode(er), z, big, w * 70 - 35);
                    if (i % 3 == 0) d.billboard(usu.frame((age * 0.5F + w * 32) % 32).heat(heat * 1.1F).alpha(0.5F * (1 - er)), z.add(0, -size * 0.2, 0), big * 1.6F, w * 360);
                }
            });
        }

        // ------------------------------------------------------------ 天元

        private void tengen() {
            FxStyle shin = RaiBolt.light(INA).edge(0.40F, 0), nuri = RaiBolt.paint(INA).edge(0.35F, 0);
            // 361 の交わりから、真ん中から四角く順に立つ光の柱
            c.draw(44, (d, t, age) -> {
                for (int i = -HASHI; i <= HASHI; i++) for (int j = -HASHI; j <= HASHI; j++) {
                    int k = Math.max(Math.abs(i), Math.abs(j));
                    float w = hash(seed + i * 41 + j * 977), u = age - 0.5F - k * 1.05F - w * 1.4F, L = 11 + 8 * w;
                    if (u < 0 || u > L || k == 0) continue;
                    float q = u / L, h = (5.5F + 8.5F * w + 5 * (1 - k / 9F)) * CoreCurve.out(u / 3), ne = h * CoreCurve.smooth((q - 0.35F) / 0.65F);
                    Vec3 p = ten(i, j);
                    float z = (1 - q) * (0.6F + 0.8F * w);
                    d.beam(nuri.alpha(0.9F), p.add(0, ne, 0), p.add(0, h, 0), 0.42F * z);
                    d.beam(shin, p.add(0, ne, 0), p.add(0, h * 0.96F, 0), 0.17F * z);
                }
            });
            // 四角い衝撃の壁が盤の端まで
            FxStyle nami = FxStyle.tile("flow", "noise").uvA(5, 0.8F).scrollA(0, -0.05F).uvB(7, 1).scrollB(0.02F, -0.08F).calm(0.35F).ramp(INA).glow(0.35F).bloom(0.7F).edge(0, 0.40F).edgeSoft(0.15F);
            for (int q = 0; q < 2; q++) {
                int o = q * 4;
                c.draw(o, 18, (d, t, age) -> dote(d, nami.heat(1.6F - 0.9F * t).erode(CoreCurve.smooth((t - 0.45F) / 0.55F)), 0.8 + 9.6 * CoreCurve.out(t), 1, (4.6F - o * 0.5F) * (1 - 0.7F * t), 1));
            }
            // 真ん中: 盤を割る直角のひびと、白い芯
            FxStyle shida = FxStyle.sprite("tengen_shida").ramp(INA).glow(0.9F).bloom(1.1F), wa = FxStyle.ring(0.88F, 0.09F).ramp(INA).glow(1).bloom(1), halo = FxStyle.glow().ramp(INA).heat(1.1F).bloom(0.9F).soft(0.5F);
            c.draw(46, (d, t, age) -> {
                d.decal(shida.heat(1.5F - 0.9F * t).erode(Math.max(1 - clamp(age / 6), CoreCurve.smooth((age - 16) / 30))), at, 19, yaw, 6);
                if (age < 14) {
                    d.billboard(halo.alpha(1 - age / 14), at.add(0, 1.2, 0), 12 * (1 - age / 22), 0);
                    d.decal(wa.alpha(1 - age / 14), at, 3 + 17 * CoreCurve.out(age / 14), 0, 5);
                }
                d.light(at.add(0, 4, 0), 30, BLUE, 5 * (1 - t) * (1 - t));
            });
            c.decal(FxStyle.sprite("tengen_yake").ramp(YAKE).glow(0).lit(1), at, 20.4F, yaw, 900);
            FxStyle netsu = FxStyle.sprite("tengen_yake").ramp(YAKE).heat(2).glow(0.6F).bloom(0.5F);
            c.draw(4, 70, (d, t, age) -> d.decal(netsu.heat(2.2F * (1 - t)).alpha(1 - t).erode(t), at, 20.4F, yaw, 9));
            c.debris(at.add(0, 0.5, 0), new Vec3(0, 1, 0), 60, 0.9F, 26, 0.36F);
            c.emit("smoke_billow").ramp(c.dustRamp(at)).matte().soft(1.5F).at(at.add(0, 0.4, 0)).ring(4.0F, 0.8F).outward().speed(0.35F, 0.8F).lift(0.05F).drag(0.88F).life(30, 54).size(1.6F, 3.0F).sizeCurve(Curve.of(0, 0.35F, 0.4F, 1, 1, 1.35F)).erode(Curve.of(0, 0, 0.45F, 0.1F, 1, 1)).rotation(-60, 60).burst(20);
            // 金箔の盤が千々に舞う
            c.emit("kinpaku").ramp(FxRamp.GOLD).glow(0.45F).bloom(0.4F).at(at.add(0, 0.6, 0)).box(17, 0.6F, 17).upward(24).speed(0.20F, 0.62F).gravity(0.010F).turbulence(0.010F, 0.4F).drag(0.955F).life(60, 120).size(0.09F, 0.22F).tumble().pickFrame().alpha(Curve.HOLD_FADE).after(5).burst(150);
            FxScreen.shake(1.0F, 22, at, 70);
            if (FxScreen.near(at, 60) > 0) FxScreen.radialBlur(0.5F * FxScreen.near(at, 60), 10);
        }

        // ------------------------------------------------------------ 碁笥

        private Vec3 wan(boolean kuro) {
            Vec3 p = c.pos.add(f.scale(1.15)).add(r.scale(kuro ? 0.95 : -0.95));
            return new Vec3(p.x, ground.height(p.x, p.z), p.z).add(0, 0.55, 0);
        }

        /** 術者の膝の前に、黒と白の碁笥 */
        private void goke() {
            FxModel k = new FxModel("jutsu/goke_kuro"), s = new FxModel("jutsu/goke_shiro");
            FxStyle a = k.plain().lit(0.5F).glow(0).bloom(0).soft(0), b = s.plain().lit(0.5F).glow(0).bloom(0).soft(0), halo = FxStyle.glow().ramp(FxRamp.GOLD).heat(0.8F).bloom(0.4F).soft(0.4F);
            c.draw(REI + 58, (d, t, age) -> {
                float er = Math.max(Math.max(1 - clamp((age - REI + 6) / 6), CoreCurve.smooth((age - REI - 44) / 12)), gone(age));
                if (er >= 1) return;
                for (int i = 0; i < 2; i++) {
                    Vec3 p = wan(i == 0).subtract(0, 0.55, 0);
                    // 石が戻るたび、こつんと揺れる
                    float yure = 0;
                    for (int n = i; n < TE.length; n += 2) {
                        float u = age - (REI + 17 + n * 3);
                        if (u > 0) yure += (float) (Math.exp(-u * 0.5F) * Math.sin(u * 2.4F)) * 5;
                    }
                    d.at(p).litFrom(p.add(0, 0.8, 0)).face(f.scale(-1)).rotZ(yure);
                    (i == 0 ? k : s).draw(d, 0.82F, (i == 0 ? a : b).erode(er));
                    if (age < REI + 8) d.billboard(halo.alpha(0.6F * (1 - clamp((age - REI + 4) / 12))), p.add(0, 0.3, 0), 0.9F, 0);
                }
            });
        }

        // ------------------------------------------------------------ カット割り

        private void cuts(Vec3 mid) {
            CutList l = CutList.of(who, JutsuRank.S);
            CutList.Spot me = () -> who.position();
            Vec3 h0 = hoshi[0];
            // 一: 指一本。足元から線が走り出す
            l.cut(9).from(l.me(1.5, 0.30, 3.3)).to(l.me(1.0, 0.25, 2.6)).look(l.me(0, 1.6, 0)).roll(-6, -2).fov(-0.04F, -0.12F);
            // 二: 俯瞰。野が盤になる
            l.cut(16).from(CutList.at(at.add(f.scale(-16)).add(0, 19, 0))).to(CutList.at(at.add(f.scale(-9)).add(0, 34, 0))).look(CutList.at(at.add(f.scale(-7)))).lookTo(CutList.at(at)).roll(-12, 6).fov(0.10F, 0.16F).free().wipe(Sakuga.Wipe.HIKARI, 5, 0xFFE6B0);
            // 三: 肩越し。扇が開き、指した星へ最初の大石
            l.cut(17).from(l.me(-1.7, 1.0, -2.3)).to(l.me(-2.2, 0.75, -3.3)).look(() -> me.get().add(0, 1.7, 0).lerp(h0, 0.36)).lookTo(() -> me.get().add(0, 2.2, 0).lerp(h0, 0.50)).roll(3, 0).fov(-0.02F, 0.06F).wipe(Sakuga.Wipe.KIRI, 6, 0xE8F2FF);
            // 四: 盤の奥から振り返る。術者の左右へ、白と黒が落ちる
            l.cut(16).from(CutList.at(at.add(f.scale(8)).add(0, 2.2, 0))).to(CutList.at(at.add(f.scale(5.5)).add(0, 3.4, 0))).look(() -> me.get().add(0, 2.6, 0)).roll(-3, 2).fov(0.08F, 0.02F).free();
            // 五: 斜め上。四隅が結ばれる
            int lr = l.side(at, 19, 13, 9, at.add(0, 2, 0));
            l.cut(11).from(l.aim(at, lr * 21, 14, 10)).to(l.aim(at, lr * 17, 12, 12)).look(CutList.at(at)).roll(lr * 5, 0).fov(0.08F, 0.02F).free();
            // 六: 囲まれる者の目の高さで回る
            l.cut(21).from(CutList.at(at.add(f.scale(-4.4)).add(r.scale(3.4 * -lr)).add(0, 1.5, 0))).to(CutList.at(at.add(f.scale(-6.0)).add(r.scale(4.6 * lr)).add(0, 3.6, 0))).look(CutList.at(at.add(0, 1.3, 0))).lookTo(CutList.at(at.add(0, 2.0, 0))).roll(lr * -6, lr * 4).fov(0.14F, 0.22F).ease(CutList::linear).free().wipe(Sakuga.Wipe.YABURE, 7, 0xF4ECD8);
            // 七: 静けさ。小さな背と、雲から降りる手
            l.cut(18).from(l.me(1.7, 0.9, -2.6)).to(l.me(2.6, 0.45, -4.4)).look(() -> me.get().add(0, 2.2, 0).lerp(ishiNoBasho.equals(Vec3.ZERO) ? at.add(0, 18, 0) : ishiNoBasho.add(0, 3, 0), 0.66)).roll(4, 0).fov(0.12F, 0.24F).wipe(Sakuga.Wipe.SUMI, 8, 0x141A40);
            // 八: 指先と大石。直角の稲妻が石へ集まる
            l.cut(16).from(() -> at.add(f.scale(-8.5)).add(r.scale(-5)).add(0, 3.0, 0)).to(() -> at.add(f.scale(-4.5)).add(r.scale(-5.5)).add(0, 1.6, 0)).look(() -> ishiNoBasho.add(r.scale(1.2)).add(0, 0.6, 0)).roll(-10, -2).fov(0.04F, -0.18F).free();
            // 九: 真上から。振りかぶった石の裏側に、盤と小さな敵
            l.cut(9).from(() -> ishiNoBasho.add(f.scale(-5.5)).add(r.scale(-3)).add(0, 8.5, 0)).to(() -> ishiNoBasho.add(f.scale(-4.5)).add(r.scale(-2.5)).add(0, 9.5, 0)).look(() -> ishiNoBasho.lerp(at, 0.30)).roll(10, 2).fov(0.12F, 0.20F).ease(CutList::linear).free().wipe(Sakuga.Wipe.KIRI, 5, 0xBFE0FF);
            // 十: 術者の背の上から。打つ。光の柱が、盤の端のこちらまで押し寄せる
            int ls = -l.side(at, -11, 8.5, 24, at.add(0, 5, 0), at.add(f.scale(-8)));
            l.cut(REI - UCHI + 5).from(l.aim(at, -ls * 8, 5.5, 19)).to(l.aim(at, -ls * 11, 9.5, 24)).look(CutList.at(at.add(0, 6.5, 0))).lookTo(CutList.at(at.add(0, 4.5, 0))).fov(0.10F, 0.20F).free();
            // 十一: 一礼を横から。石が碁笥へ帰る
            l.cut(44).from(l.me(1.9, 1.5, 3.0)).to(l.me(2.6, 2.3, 4.0)).look(l.me(-0.15, 0.55, 0.5)).roll(-4, 0).fov(-0.04F, 0.04F).wipe(Sakuga.Wipe.HARAI, 9, 0xD9A84C);
            l.out(12);
            l.gaze(2, 8, () -> at, 0.55F).gaze(22, 8, null, 0).gaze(TOKI[0] - 4, 4, () -> h0.add(0, 4, 0), 0.42F, 2, 0).gaze(TOKI[1] - 4, 5, () -> hoshi[1].add(f.scale(6)).add(0, 3, 0), 0.40F, -2, 0).gaze(TOKI[2] - 3, 5, () -> hoshi[2].add(f.scale(6)).add(0, 3, 0), 0.38F, 2, 0).gaze(TOKI[4] - 4, 6, () -> mid, 0.7F)
                .gaze(AMA + 2, 14, () -> ishiNoBasho, 0.72F, -2, 0).gaze(UCHI - 3, 4, () -> at.add(0, 1.5, 0), 0.85F).gaze(UCHI + 1, 4, () -> at.add(0, 7, 0), 0.55F, 3, 1.1F).gaze(REI, 14, () -> me.get().add(f.scale(3)).add(0, 0.2, 0), 0.55F).gaze(REI + 38, 14, null, 0);
            l.play();
        }
    }

    // ------------------------------------------------------------ 扇

    /** 術者の手の扇。抜くと半ばまで、すぐに「パッ」と開く */
    private static final class Sensu {
        final FxContext c;
        final FxStyle kami = FxStyle.texture(NkId.of("textures/jutsu/tengen_sensu.png")).lit(0.35F).glow(0).bloom(0.05F).soft(0).solid(true).front();
        final FxAnchor hand;
        final FxPose p = new FxPose();

        Sensu(FxContext c) {
            this.c = c;
            hand = c.bone("hand_r");
        }

        void draw() {
            c.draw(24, REI + 46 - 24, (d, t, age) -> {
                float a = age + 24, open = a < 28 ? 0.06F : CoreCurve.back((a - 28) / 2.4F) * (1 - 0.94F * CoreCurve.smooth((a - REI - 3) / 3));
                float er = Math.max(1 - clamp((a - 24) / 2), clamp((a - REI - 34) / 8));
                if (er >= 1 || !hand.resolve(d.partial(), p)) return;
                FxDraw o = d.anchor(p);
                boolean fp = p.view;
                float L = fp ? 0.40F : 0.78F, half = 66 * open + 2;
                int n = 28;
                (fp ? o : o.rotX(48)).move(0, 0, fp ? 0.02 : 0.04).cloth(kami.erode(er), n, 4, (u, v, q) -> {
                    double an = Math.toRadians((u * 2 - 1) * half), rad = L * (0.10 + 0.90 * v);
                    float fold = (Math.round(u * n) % 2 == 0 ? 1 : -1) * 0.022F * v * (L / 0.78F) * (1.6F - 0.6F * open);
                    q.set((float) (Math.sin(an) * rad), fold, (float) (Math.cos(an) * rad));
                });
            });
        }
    }
}
