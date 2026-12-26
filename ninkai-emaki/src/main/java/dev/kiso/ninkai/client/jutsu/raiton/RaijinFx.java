package dev.kiso.ninkai.client.jutsu.raiton;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Bakuen;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Ribbon;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * 天雷神鳴の奥義の場面。放つ → 的の向こうの雲を割って雷神が立つ → 八つの太鼓が灯り、桴へ雷が集まる → 音が消える → 打ち下ろす。
 * 時刻はすべて放ってからの tick。打ち下ろしは {@code TenraiKannari.UCHI}（サーバー）と同じ {@link #UCHI}。
 */
final class RaijinFx {
    /** 桴が的を打つ */
    static final int UCHI = 46;
    static final SkyTone ARASHI = SkyTone.of(0x05060F, 0x161D42, 0x6272B4).cloud(0.95F, 0x0D1026, 0x7E9BF0).swirl(0.8F).glow(0xBFD4FF, 0.62F).streak(0x3A4690, 0.40F).land(0x8FA6E8, 0.62F, 0.30F).dim(0.50F);
    private static final Kage AO = Kage.of(0x2A3FB0, 0x07060F, 0xE6F0FF, 2).flip(1), SHIRO = Kage.of(0xF2F6FF, 0x0A0B18, 0x5A7CFF, 1).then(0x10143A, 0xE8F0FF, 0xFFFFFF, 1);
    /** 体: 雷雲の肌。影は墨、照りは青白い */
    private static final FxRamp HADA = FxRamp.stops(0F, 0x04050D, 0.18F, 0x0D1128, 0.34F, 0x1D2858, 0.48F, 0x34509E, 0.62F, 0x5F8CDC, 0.76F, 0xA6CEFA, 0.90F, 0xEFF8FF, 1F, 0xFFFFFF);
    /** 飾り: 朱漆と金 */
    private static final FxRamp URUSHI = FxRamp.stops(0F, 0x100306, 0.12F, 0x2A070C, 0.26F, 0x8A1618, 0.38F, 0xC8321E, 0.50F, 0xB87420, 0.64F, 0xEDB13A, 0.80F, 0xFFE48E, 0.92F, 0xFFF9DC, 1F, 0xFFFFFF);
    private static final FxRamp KUMO = FxRamp.stops(0F, 0x080914, 0.16F, 0x121630, 0.32F, 0x1D2446, 0.48F, 0x2C3762, 0.66F, 0x5268A6, 0.84F, 0x9CB8F2, 1F, 0xEAF3FF);
    private static final FxRamp RAI = TenraiKannariFx.RAI;
    private static final int BLUE = 0x9CC0FF;

    private RaijinFx() {}

    private static float hash(int n) {
        return Mth.frac(Mth.sin(n * 12.9898F) * 43758.547F);
    }

    /** c.pos=術者 c.target=的の地面 c.scale=落雷の大きさ 0.7..1.35 */
    static void appear(FxContext c) {
        Vec3 at = c.target, f = at.subtract(c.pos).multiply(1, 0, 1);
        f = f.lengthSqr() < 1 ? c.dir.multiply(1, 0, 1).normalize() : f.normalize();
        Vec3 fwd = f, right = new Vec3(-f.z, 0, f.x);
        float size = 6.6F + 1.8F * CoreCurve.clamp((c.scale - 0.7F) / 0.65F);
        // 屋根の下では、天井と奥の壁に収まる大きさで立つ
        double up = room(c, at.add(0, 1.2, 0), new Vec3(0, 1, 0), size * 4.4), deep = room(c, at.add(0, 1.2, 0), f, size * 4.6);
        size = Mth.clamp((float) Math.min(up + 1.2, size * 4.4) / 4.4F, 1.9F, size);
        double off = Mth.clamp(deep - size * 1.4, -size * 0.6, size * 3.3);
        Vec3 base = at.add(f.scale(off)).add(0, size * 1.05, 0), chest = base.add(0, size * 1.75, 0), back = base.add(f.scale(size * 1.8)).add(0, size * 2.9, 0);
        if (c.mine()) {
            Stage.quiet(100);
            Stage.kage(AO, () -> chest);
            c.after(UCHI - 4, () -> Stage.hush(4));
            // 当たる直前の一枚を止め、影絵のあと、明けると画面ごと版画になっている
            c.after(UCHI - 3, () -> Sakuga.hold(3, 0.07F));
            c.after(UCHI + 2, () -> Sakuga.look(Sakuga.Look.HANGA, 1, 11, 8, 0x080720, 0x7C9CFF));
            c.after(UCHI, () -> Stage.kage(SHIRO, () -> at));
        }
        Stage.sky(at, 150, ARASHI, 4, 74, 60).glowAt(chest);
        // 逆光: 雷神の後ろの稲光。体と太鼓の縁が青白く光る
        Stage.shine(() -> back, 90, BLUE, 0.55F, 6, 66, 24);
        Stage.bloom(c, () -> chest, 110, BLUE, 0.35F, 8, 34, 14);
        raijin(c, base, fwd, size);
        clouds(c, base, fwd, size);
        drums(c, base, size, at);
        cage(c, at, c.scale);
        c.after(3, () -> NkSounds.play(c.level, chest, "raiton.tenrai_kannari.raijin", 4F, 0.92F));
        c.after(UCHI - 25, () -> NkSounds.play(c.level, chest, "raiton.tenrai_kannari.tame", 4F, 1F));
        if (c.entity() instanceof LivingEntity e) cuts(e, c, at, chest, right, size);
    }

    /** at から to の向きへ、壁に当たるまでの距離（最大 max）。葉は数えない */
    private static double room(FxContext c, Vec3 at, Vec3 to, double max) {
        HitResult r = c.level.clip(new ClipContext(at, at.add(to.scale(max)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
        return r.getType() == HitResult.Type.MISS || c.level.getBlockState(BlockPos.containing(r.getLocation().add(to.scale(0.1)))).is(BlockTags.LEAVES) ? max : r.getLocation().distanceTo(at);
    }

    // ------------------------------------------------------------ 雷神

    private static void raijin(FxContext c, Vec3 base, Vec3 f, float size) {
        FxModel body = new FxModel("jutsu/raijin"), deco = new FxModel("jutsu/raijin_kazari");
        body.play("raijin/call");
        deco.play("raijin/call");
        FxStyle skin = body.skin(HADA).flow("smoke", 0.30F).uvB(1.4F, 1.4F).scrollB(0.004F, 0.010F).glow(0.02F).bloom(0.30F).lit(0).soft(0);
        FxStyle gold = deco.skin(URUSHI).glow(0.02F).bloom(0.25F).lit(0).soft(0);
        FxStyle arc = FxStyle.strip().ramp(RAI).heat(1.15F).bloom(1.1F).soft(0), orb = FxStyle.sprite("bolt_orb").ramp(RAI).glow(1).bloom(1.3F).soft(0), halo = FxStyle.glow().ramp(RAI).heat(0.9F).bloom(0.9F).soft(0);
        // 肩から流れる天衣。雲の風に大きくなびく
        Ribbon[] ten = {new Ribbon(16, size * 3.4F), new Ribbon(16, size * 3.4F)};
        for (Ribbon r : ten) r.width(Curve.of(0, size * 0.14F, 0.5F, size * 0.26F, 0.85F, size * 0.20F, 1, size * 0.02F)).wind(size * 0.55F, new Vec3(0, 0.35, 0).add(f.scale(0.8))).gravity(3.5).drag(3.4).stiff(0.12);
        FxStyle nuno = FxStyle.tile("flow", "noise").uvA(5, 1).scrollA(-0.010F, 0).uvB(3, 1).calm(0.62F).ramp(FxRamp.stops(0F, 0x16060C, 0.3F, 0x6E1420, 0.55F, 0xC43A28, 0.8F, 0xF0A050, 1F, 0xFFF0C8)).glow(0.04F).bloom(0.15F).lit(0).soft(0).edge(0.02F, 0.06F);
        Vec3 side = new Vec3(-f.z, 0, f.x), roots = base.add(0, size * 1.9, 0);
        c.draw(1, 104, (d, t, age) -> {
            float born = CoreCurve.smooth(age / 8), gone = CoreCurve.smooth((age - 74) / 28), er = Math.max(1 - born, gone);
            // 打つ一拍と、太鼓が鳴るたびに肌が内側から光る
            float hit = age >= UCHI - 1 ? (float) Math.exp(-(age - UCHI + 1) * 0.55F) : 0, charge = CoreCurve.smooth((age - 22) / 22) * (age < UCHI ? 1 : 0), flick = hash((int) (age / 2) + 3) > 0.72F ? 1 : 0;
            float heat = 1 + 0.16F * charge + 0.40F * hit + 0.10F * flick;
            // 溜めの震え
            float tremble = charge * 0.035F * size;
            Vec3 at = base.add(tremble * (hash((int) (age * 3)) - 0.5F), tremble * (hash((int) (age * 3) + 9) - 0.5F), 0);
            body.draw(d.at(at).face(f.scale(-1)), size, skin.heat(heat).erode(er));
            deco.draw(d.at(at).face(f.scale(-1)), size, gold.heat(1 + 0.12F * charge + 0.25F * hit).erode(er));
            Vec3 neck = deco.at("chest"), sr = body.at("arm_r"), sl = body.at("arm_l");
            if (neck != null && sr != null && sl != null && er < 0.95F) {
                nuno.erode(er);
                ten[0].side(new Vec3(0, 1, 0), 160).root(sr.add(0, size * 0.36, 0), side.scale(-0.8).add(0, 0.7, 0).add(f.scale(0.5))).draw(d, nuno);
                ten[1].side(new Vec3(0, 1, 0), -160).root(sl.add(0, size * 0.36, 0), side.scale(0.8).add(0, 0.7, 0).add(f.scale(0.5))).draw(d, nuno);
            }
            // 目の光
            Vec3 head = body.at("head");
            if (head != null && born > 0.8F && gone < 0.4F) d.light(head.subtract(f.scale(size * 0.6)), size * 2.2F, BLUE, 1.2F + 3 * hit);
            // 桴の先に育つ雷。打つ直前に縮む
            Vec3 a = deco.at("tip_r"), b = deco.at("tip_l");
            if (a != null && b != null && age > 22 && age < UCHI + 1) {
                float k = charge * (1 - 0.55F * CoreCurve.smooth((age - UCHI + 6) / 5)), r = size * 0.34F * (0.25F + 0.75F * k);
                int seed = c.raw.seed() + (int) (age / 2);
                for (Vec3 p : new Vec3[]{a, b}) {
                    d.billboard(halo.alpha(0.55F + 0.45F * k), p, r * 3.0F, 0);
                    d.billboard(orb.frame((age * 1.3F) % 16), p, r * 1.25F, age * 11);
                    for (int i = 0; i < 3; i++) d.bolt(arc, p, p.add((hash(seed + i * 7) - 0.5) * r * 5, (hash(seed + i * 7 + 2) - 0.5) * r * 5, (hash(seed + i * 7 + 4) - 0.5) * r * 5), r * 0.10F, 0.24F, 1, seed + i);
                }
                if (k > 0.25F) d.bolt(arc, a, b, size * 0.022F * (0.5F + k), 0.12F, 3, seed + 77);
                d.light(a.lerp(b, 0.5), size * 4, BLUE, 1 + 3 * k);
            }
        });
        // 天の力が桴へ: 二つの先の中ほどへ、まわりの光が吸い込まれる
        c.after(UCHI - 24, () -> Bakuen.suu(c, () -> {
            Vec3 a = deco.at("tip_r"), b = deco.at("tip_l");
            return a == null || b == null ? roots : a.lerp(b, 0.5);
        }, size * 3.0F, 20, Bakuen.RAI));
    }

    /** 太鼓が左右の下から順に灯り、空の稲妻が皮を打つ */
    private static void drums(FxContext c, Vec3 base, float size, Vec3 at) {
        FxStyle arc = FxStyle.strip().ramp(RAI).heat(1.1F).bloom(1.1F).soft(0), wave = FxStyle.ring(0.88F, 0.09F).ramp(RAI).bloom(1).soft(0), halo = FxStyle.glow().ramp(RAI).heat(0.9F).bloom(0.7F).soft(0);
        Vec3 hub = base.add(0, size * 1.9, 0), right = at.subtract(c.pos).multiply(1, 0, 1).normalize();
        Vec3 side = new Vec3(-right.z, 0, right.x);
        for (int i = 0; i < 8; i++) {
            int n = i;
            // 下から左右交互に上へ
            double an = Math.toRadians((i % 2 == 0 ? 1 : -1) * (157.5 - 45 * (i / 2)));
            Vec3 p = hub.add(side.scale(Math.sin(an) * size * 2)).add(0, Math.cos(an) * size * 2, 0);
            c.after(13 + i * 3, () -> {
                NkSounds.play(c.level, p, "raiton.tenrai_kannari.drum", 4F, 0.62F + n * 0.05F);
                FxScreen.shake(0.16F + 0.03F * n, 5, at, 60);
                Vec3 far = p.add(c.rand(-1, 1) * size, size * 2.6, c.rand(-1, 1) * size);
                c.draw(7, (d, t, age) -> {
                    int seed = n * 31 + (int) (age / 2);
                    if (t < 0.3F || t > 0.45F) d.bolt(arc.alpha(1 - t * t), far, p, size * 0.030F, 0.13F, 4, seed);
                    d.billboard(halo.alpha(1 - t), p, size * 1.0F, 0);
                    d.billboard(wave.alpha(1 - t), p, size * (0.45F + 1.1F * CoreCurve.out(t)), 0);
                    d.light(p, size * 2.6F, BLUE, 2.4F * (1 - t));
                });
                c.emit("bolt_spark").ramp(RAI).glow(1).bloom(1).at(p).sphere(size * 0.4F).outward().speed(0.10F, 0.4F).drag(0.92F).life(6, 14).size(0.2F, 0.45F).burst(6);
            });
        }
    }

    /** 腰を包む雷雲。手前の塊が腰の切れ目を隠し、太鼓が鳴るたびに内から光る */
    private static void clouds(FxContext c, Vec3 base, Vec3 f, float size) {
        FxStyle puff = FxStyle.sprite("smoke_poof").ramp(KUMO).glow(0).bloom(0.10F).lit(0).soft(2), mist = FxStyle.sprite("mist_loop").ramp(KUMO).glow(0).bloom(0).lit(0).soft(3), flash = FxStyle.glow().ramp(RAI).heat(0.8F).bloom(0.5F).soft(3);
        int n = 60, seed = c.raw.seed() & 1023;
        c.draw(112, (d, t, age) -> {
            float in = CoreCurve.out(age / 9), gone = CoreCurve.smooth((age - 82) / 30);
            int slot = seed + (int) (age / 3);
            float fa = hash(slot) * Mth.TWO_PI, beat = (1 - age / 3 % 1F) * (age < 60 ? 1 : 0.4F), hit = age >= UCHI ? (float) Math.exp(-(age - UCHI) * 0.12F) : 0;
            d.billboard(flash.alpha(in * (1 - gone) * (0.30F + 0.10F * hit)), base.subtract(0, size * 0.2, 0), size * 3.4F, 0);
            for (int i = 0; i < n; i++) {
                float w = hash(seed + i * 3), q = hash(seed + i * 5 + 1), an = i * 2.39996F + age * 0.006F * (1.4F - q), rad = size * (0.75F + 3.1F * (float) Math.sqrt((i + 0.5F) / n)) * (0.55F + 0.45F * in);
                float y = size * (0.10F + 0.62F * (w - 0.5F) - 0.17F * (rad / size) + (1 - in) * -0.8F - 0.42F * CoreCurve.smooth((age - UCHI + 1) / 5)), big = size * (0.38F + 0.72F * q * q) * (0.55F + 0.45F * in);
                double x = Math.sin(an) * rad, z = Math.cos(an) * rad;
                // 術者の側へは張り出さない。肩越しの視点で体と太鼓が雲に埋まるため
                double over = Math.max(0, -(x * f.x + z * f.z) - size * 1.1);
                x += f.x * over;
                z += f.z * over;
                float near = Mth.cos(an - fa), bright = 0.24F + 0.34F * w + 0.62F * beat * Math.max(0, near) * near + 0.12F * hit * (1.1F - rad / size * 0.2F), er = Math.max(CoreCurve.clamp(1 - age / (3 + 6 * q)), CoreCurve.clamp(gone * 1.6F - 0.6F * q));
                Vec3 p = base.add(x, y, z);
                d.billboard(puff.frame(6.5F + 2.2F * w + 0.8F * Mth.sin(age * 0.06F + i)).heat(bright).erode(er), p, big, w * 70 - 35);
                if (i % 2 == 0) d.billboard(mist.frame((age * 0.5F + w * 32) % 32).heat(bright * 1.2F).alpha(0.6F * (1 - er)), p.add(0, -size * 0.18, 0), big * 1.5F, w * 360 + age * 0.5F);
            }
        });
        // 雲を割って出る瞬間、塊が左右へ弾ける
        c.emit("smoke_billow").ramp(KUMO).glow(0).bloom(0.1F).lit(0).soft(2).at(base.add(0, size * 0.3, 0)).ring(size * 0.8F, 0.6F).outward().speed(size * 0.05F, size * 0.14F).lift(size * 0.02F).drag(0.90F).life(26, 46).size(size * 0.35F, size * 0.6F)
            .sizeCurve(Curve.of(0, 0.4F, 0.3F, 1, 1, 1.4F)).heat(Curve.of(0, 0.95F, 0.3F, 0.5F, 1, 0.28F)).erode(Curve.of(0, 0, 0.5F, 0.05F, 1, 1)).rotation(-60, 60).after(3).burst(16);
    }

    /** 的の地面: 三つ巴の紋が焼きつき、回りながら縮んで締まる。どこへ落ちるかが敵味方の誰にも見える */
    private static void cage(FxContext c, Vec3 at, float s) {
        FxStyle mon = FxStyle.sprite("drum_tomoe").ramp(RAI).glow(0.7F).bloom(0.9F), ring = FxStyle.ring(0.93F, 0.035F).ramp(RAI).glow(1).bloom(1), arc = FxStyle.strip().ramp(RAI).heat(1).bloom(1).soft(0);
        c.draw(4, UCHI - 4, (d, t, age) -> {
            float open = CoreCurve.back(age / 8), tight = CoreCurve.smooth((age - 20) / 20), r = 7.2F * s * open * (1 - 0.30F * tight), heat = 0.45F + 0.85F * tight;
            d.decal(mon.heat(heat).alpha(0.80F * CoreCurve.clamp(age / 3)), at, r, age * 2.2F + tight * age * 3, 3);
            d.decal(ring.heat(0.8F + 0.5F * tight), at, r * 1.18F, 0, 3);
            // 縁から立つ雷の杭。的を囲んで閉じ込める
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4 + age * 0.04 * (1 + 2 * tight);
                Vec3 p = at.add(Math.cos(a) * r * 1.1, 0.1, Math.sin(a) * r * 1.1), q = at.add(Math.cos(a + 0.5) * r * 0.5, s * (2.2 + 1.6 * tight), Math.sin(a + 0.5) * r * 0.5);
                d.bolt(arc.alpha(0.55F + 0.45F * tight), p, q, 0.05F + 0.05F * tight, 0.15F, 1, i * 17 + (int) (age / 2));
            }
            d.light(at.add(0, 1.5, 0), r * 2, BLUE, 1 + 2 * tight);
        });
        c.emit("rock_pebble").ramp(c.dustRamp(at)).matte().at(at).ring(5 * s, 1).upward(6).speed(0.03F, 0.10F).gravity(-0.002F).life(24, 40).size(0.06F, 0.16F).alpha(Curve.HOLD_FADE).playSpeed().randomStart().rate(1.6F, UCHI - 8);
    }

    // ------------------------------------------------------------ カット割り

    private static void cuts(LivingEntity e, FxContext c, Vec3 at, Vec3 chest, Vec3 right, float size) {
        CutList l = CutList.of(e, JutsuRank.S);
        double far = Math.sqrt(e.position().multiply(1, 0, 1).distanceToSqr(at.multiply(1, 0, 1)));
        Vec3 face = chest.add(0, size * 0.8, 0);
        // 一: 正面の低い所から、振り下ろす術者
        l.cut(9).from(l.me(1.5, 0.5, 3.4)).to(l.me(1.1, 0.4, 2.7)).look(l.me(0, 1.5, 0)).roll(-6, -2).fov(-0.05F, -0.12F);
        // 二: 背中越しに見上げる。小さな術者と、雲を割る雷神
        boolean roof = size < 5; // 屋根の下では空中へカメラを出さず、肩越しのまま振り下ろしまで見せる
        l.cut(roof ? UCHI - 4 - 9 : 24).from(l.me(-1.2, 0.6, -3.4)).to(l.me(-1.7, 0.45, -4.4)).look(() -> e.position().add(0, 1.6, 0).lerp(chest, far > 24 ? 0.55 : 0.42)).lookTo(CutList.at(chest.add(0, -size * 0.15, 0))).fov(-0.06F, -0.24F).wipe(Sakuga.Wipe.HIKARI, 6, 0x8FC4FF);
        // 三: 桴を掲げる顔へ寄る
        Vec3 f = new Vec3(right.z, 0, -right.x);
        if (!roof) l.cut(UCHI - 4 - 33).from(CutList.at(face.subtract(f.scale(size * 3.9)).add(right.scale(size * 1.3)).add(0, -size * 1.5, 0))).to(CutList.at(face.subtract(f.scale(size * 2.7)).add(right.scale(size * 0.9)).add(0, -size * 1.2, 0)))
            .look(CutList.at(face.add(0, size * 0.45, 0))).roll(7, 2).fov(-0.02F, -0.10F).ease(CutList::linear).free().wipe(Sakuga.Wipe.KIRI, 6, 0xBFE0FF);
        int lr = l.side(at, size * 3, size * 0.4, size * 2, chest);
        // 四: 横からの引き。打ち下ろしと爆発を一枚で
        l.cut(27).from(l.aim(at, lr * size * 2.6, size * 0.26, size * 1.6)).to(l.aim(at, lr * size * 3.1, size * 0.40, size * 2.1)).look(CutList.at(at.add(f.scale(size * 1.1)).add(0, size * 1.75, 0))).lookTo(CutList.at(at.add(f.scale(size * 0.6)).add(0, size * 1.5, 0))).fov(0.18F, 0.22F).free();
        // 五: 見得を切る術者の肩越しに、立ちのぼる雲と、薄れていく雷神
        l.cut(24).from(l.me(1.8, 0.4, -3.0)).to(l.me(2.4, 0.55, -3.9)).look(() -> e.position().add(0, 1.9, 0).lerp(chest, 0.22)).roll(-4, 0).fov(0.02F, 0.10F).wipe(Sakuga.Wipe.SUMI, 9, 0x4A5CF0);
        // 逆光で術者の縁を立てる。金と青の粒が降る
        c.after(UCHI + 20, () -> {
            Stage.shine(() -> e.position().add(f.scale(5)).add(0, 3.5, 0), 12, BLUE, 0.7F, 5, 26, 24);
            c.emit(FxStyle.glow()).ramp(FxRamp.GOLD).glow(1).bloom(1).at(e.position().add(f.scale(3)).add(0, 4, 0)).box(7, 3, 7).upward(180).speed(0.01F, 0.04F).gravity(0.0012F).turbulence(0.006F, 0.5F).drag(0.98F).life(50, 110).size(0.02F, 0.05F).alpha(Curve.BELL).burst(46);
            c.emit(FxStyle.spark()).ramp(RAI).glow(1).bloom(1).at(e.position().add(f.scale(3)).add(0, 4, 0)).box(7, 3, 7).upward(180).speed(0.02F, 0.06F).gravity(0.002F).drag(0.98F).life(30, 80).size(0.02F, 0.04F).streak(2).alpha(Curve.BELL).burst(26);
        });
        l.out(10);
        // 一人称: 雷神を見上げる → 打ち下ろしを目で追う → 爆風で押される → 戻る
        l.gaze(2, 9, () -> chest, 0.95F, 2, 0).gaze(30, 10, () -> face.add(0, size * 0.3, 0), 0.90F, -2, -0.15F).gaze(43, 4, () -> at.add(0, size * 0.35, 0), 0.85F).gaze(47, 4, () -> at.add(0, size * 0.6, 0), 0.6F, 3, 1.3F).gaze(60, 18, null, 0);
        l.play();
    }
}
