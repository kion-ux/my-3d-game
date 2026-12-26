package dev.kiso.ninkai.client.jutsu.katon;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.BrushTrail;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Sky;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.katon.Suzaku;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 火遁・朱雀天翔の見た目。
 * 題: 四神図の朱雀。日輪を背に翼を張る、南の空の神鳥。
 * 流れ: 術者の背で身を縮めた鳥が翼をはじき開く(8) → 術者の前へ躍り出て、大きく輪を描きながら翼長25ブロックへ育つ → 術者の頭上を渡る(27) → 獲物の向こうの空で向き直り、日輪を背に翼を張る(38) → 日輪が胸へ吸い込まれ、翼を畳んで落ちる(43→48) → 影絵2こま、十字に走る炎の翼と火柱、その中から朱雀がもう一度立って羽になって散る → 羽が降り、術者を癒やす。
 * 見せ場: 日輪を背に、画面いっぱいに翼を張ってこちらを見下ろす1枚。
 */
final class SuzakuFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** 朱雀の朱: 赤紫の影 → 緋 → 朱 → 山吹 → 金 */
    static final FxRamp SHU = FxRamp.stops(0F, 0x1A0210, 0.15F, 0x560818, 0.32F, 0xA8101E, 0.49F, 0xE4321A, 0.64F, 0xFF6626, 0.80F, 0xFFB43C, 0.92F, 0xFFE58C, 1F, 0xFFFCEC);
    private static final FxRamp HONOO = FxRamp.stops(0F, 0x24040E, 0.20F, 0x84101A, 0.40F, 0xE0341A, 0.60F, 0xFF7A26, 0.80F, 0xFFC650, 1F, 0xFFF8DA);
    private static final FxRamp KIN = FxRamp.stops(0F, 0x8A2A0A, 0.35F, 0xE07A1A, 0.65F, 0xFFC040, 0.88F, 0xFFE99A, 1F, 0xFFFDF0);
    /** 南天の夜明け: 葡萄色の天頂から朱、山吹の地平。日輪から金の筋が走る */
    private static final SkyTone NANTEN = SkyTone.of(0x4A1236, 0xC2402E, 0xFFC878).cloud(0.45F, 0x7A2038, 0xFFD890).streak(0xFFD27A, 0.55F).glow(0xFFE0A0, 0.75F).land(0xFFC48A, 0.42F, 0.24F).dim(0.20F);
    private static final Kage HI = Kage.of(0xF2A21E, 0x2A0610, 0xFFF6D8, 2).then(0x2A0610, 0xF04A1E, 0xFFE9A8, 1);
    private static final FxStyle CHAR = FxStyle.glow().ramp(Homura.SOOT).glow(0).bloom(0).lit(0.7F).alpha(0.8F);

    private SuzakuFx() {}

    static void register() {
        FxRegistry.registerEntity("katon/suzaku/bird", (JutsuZone e) -> new Bird(e));
        FxRegistry.register("katon/suzaku/fall", SuzakuFx::fall);
        FxRegistry.register("katon/suzaku/mercy", SuzakuFx::mercy);
    }

    private static FxStyle plumage(FxModel m) {
        return m.skin(SHU).flow("flame", 0.38F).uvB(1.1F, 0.8F).scrollB(0.008F, 0.045F).heat(0.96F).glow(0.28F).bloom(0.35F);
    }

    /** 翼の後ろへ靡く炎の羽。肩から翼の先まで、1枚ずつ遅れて揺れる */
    private static void fringe(FxDraw d, FxModel m, FxStyle s, Vec3 back, float size, float t, float gone, float hot) {
        Vec3 chest = m.at("chest");
        if (chest == null) return;
        for (int k = 0; k < 2; k++) {
            Vec3 tip = m.at(k == 0 ? "tip_r" : "tip_l"), wrist = m.at(k == 0 ? "wrist_r" : "wrist_l");
            if (tip == null || wrist == null) continue;
            for (int i = 0; i < 13; i++) {
                float q = i / 12F;
                Vec3 at = q < 0.45F ? chest.lerp(wrist, 0.25 + 0.75 * q / 0.45) : wrist.lerp(tip, (q - 0.45) / 0.55);
                float l = size * (1.35F + 0.75F * Mth.sin(Mth.PI * q) + 0.35F * Mth.sin(t * 0.55F + i * 1.9F));
                Vec3 out = tip.subtract(chest).normalize(), b = back.add(out.scale(0.45 * q)).add(0, 0.08 * Mth.sin(t * 0.4F - i * 0.7F), 0).normalize();
                d.at(at.add(b.scale(size * 0.7))).face(b).rotZ(k == 0 ? 10 : -10).petal(s.heat(hot), l, size * 0.34F, 4, 14 + 16 * Mth.sin(t * 0.47F - i * 0.8F), 0.35F, 0.45F, gone);
            }
        }
    }

    // ------------------------------------------------------------ 飛ぶ朱雀

    private static final class Bird extends BodyFx<JutsuZone> {
        private static final String[] TAILS = {"tail_1", "tail_2", "tail_3", "tail_4", "tail_5"};
        private final FxModel bird = new FxModel("jutsu/suzaku").play("unfold", 1.75F).wind(0.5F);
        private final FxStyle skin = plumage(bird), plume = Homura.fire(HONOO, 1.1F, 0.6F, 0.06F).calm(0.62F).glow(0.12F).bloom(0.4F).edge(0.05F, 0), streamer = FxStyle.tile("flame", "noise").uvA(1.6F, 0.9F).scrollA(-0.05F, 0.004F).uvB(2.3F, 1.3F).scrollB(-0.08F, -0.006F).warp(0.40F).calm(0.45F).ramp(HONOO).glow(0.18F).bloom(0.45F).edge(0.04F, 0.24F).edgeSoft(0.12F),
            shadow = FxStyle.glow().ramp(Homura.SOOT).glow(0).bloom(0).lit(0), quill = FxStyle.tile("flame", "noise").uvA(1.2F, 0.5F).scrollA(-0.07F, 0).uvB(2, 1).scrollB(-0.1F, 0).calm(0.6F).ramp(KIN).glow(0.35F).bloom(0.5F).edge(0.02F, 0.40F).edgeSoft(0.1F), eye = FxStyle.glow().ramp(KIN).heat(1.1F).glow(1).bloom(0.8F).soft(0),
            sun = FxStyle.tile("flame", "noise").uvA(5, 1.2F).scrollA(0.01F, 0.02F).uvB(7, 2).scrollB(-0.012F, 0.03F).warp(0.35F).calm(0.86F).ramp(KIN).glow(0.42F).bloom(0.7F).edgeSoft(0.05F), ray = Homura.fire(KIN, 1.2F, 0.6F, 0.05F).calm(0.7F).glow(0.12F).bloom(0.35F).edge(0.05F, 0), rim = FxStyle.brushRing(0.92F, 0.030F).ramp(SHU).heat(0.80F).glow(0.2F).bloom(0.4F).soft(0), corona = FxStyle.glow().ramp(KIN).heat(0.95F).glow(0.7F).bloom(0.5F).soft(0);
        /** 尾羽が引く五本の炎の帯。太い帯に細い金の芯を重ねる */
        private final Vec3[] trail = new Vec3[72], line = new Vec3[16];
        private final float[] dist = new float[72];
        private final BrushTrail[] sweep = {new BrushTrail(KIN, 7), new BrushTrail(KIN, 7)};
        private final float[] when = {0, 8, 11.5F, 15, 18.5F, 22.5F, Suzaku.PASS, 32, Suzaku.APEX, Suzaku.DIVE};
        private final Vec3[] keys = new Vec3[when.length];
        private Vec3 o, f, r, facing, at = Vec3.ZERO, was;
        private float room = 1, bank, size = 0.3F, drawn;
        private int endAge = -1;
        private Sky sky;

        Bird(JutsuZone e) {
            super(e);
            LoopSound.follow(e, "katon.suzaku.loop", 1.6F, () -> age < Suzaku.DIVE && !e.ending()).fade(6, 4);
        }

        /** 日輪の場所。獲物の向こうの空 */
        private Vec3 sun() {
            return e.position().add(f.scale(9)).add(0, 2 + 13 * room, 0);
        }

        /** 七つの場面のうち、開く・主役。三人称は「背で翼が開く正面」→「頭上を渡る」「獲物の空で翼を張る」の3枚、一人称は見上げてから獲物へ戻る */
        private void stage() {
            sky = Stage.sky(o, 110, NANTEN, 9, Suzaku.HIT + 12, 60).glowAt(this::sun);
            Vec3 back = o.add(f.scale(-2.2)).add(0, 1.7, 0);
            Stage.shine(() -> back, 14, 0xFFB458, 1.1F, 3, 9, 8);
            if (!(e.owner() instanceof LivingEntity who)) return;
            CutList cuts = CutList.of(who, JutsuRank.A);
            cuts.cut(12).from(cuts.me(1.5, 0.45, 7.6)).to(cuts.me(0.7, 0.35, 6.2)).look(cuts.me(0, 2.3, 0)).roll(5, 0).fov(0.05F, 0.02F);
            cuts.cut(16).from(cuts.me(12.5, 0.8, -2.5)).to(cuts.me(13.5, 1.2, 2.5)).look(() -> at.lerp(o.add(0, 1.4, 0), 0.38)).fov(0.22F, 0.30F).roll(-3, 3).wipe(Sakuga.Wipe.HARAI, 6, 0xF2701E);
            cuts.cut(Suzaku.HIT - 28).from(cuts.me(2.6, 0.5, -4.2)).to(cuts.me(1.5, 0.5, -3.2)).look(() -> at.lerp(e.position().add(0, 2, 0), 0.22)).fov(0.26F, 0.04F).roll(3, 0);
            cuts.out(6);
            // 一人称: 前へ躍り出た鳥を目で追う → 影が足元をすべり、頭上を抜けるのを見上げる → 日輪の前で翼を張る姿 → 獲物へ
            cuts.gaze(8, 5, () -> at, 0.62F).gaze(17, 7, cuts.me(0, 9.5, 7.5), 0.70F).gaze(29, 6, () -> at, 0.46F).gaze(Suzaku.DIVE - 1, 4, null, 0).gaze(Suzaku.HIT, 3, null, 0, -1.5F, 0.9F).gaze(Suzaku.HIT + 7, 10, null, 0);
            cuts.play();
        }

        private void begin() {
            LivingEntity who = e.owner();
            Vec3 z = e.position();
            if (who != null) o = who.position();
            else o = z.add(c.dir.scale(-14));
            Vec3 h = z.subtract(o).multiply(1, 0, 1);
            f = h.lengthSqr() < 0.6 ? who == null ? new Vec3(1, 0, 0) : Vec3.directionFromRotation(0, who.getYRot()) : h.normalize();
            r = new Vec3(-f.z, 0, f.x);
            facing = f;
            room = Mth.clamp(e.fxParam() / 22F, 0.22F, 1);
            stage();
            // 背の後ろで火の粉が巻き上がる
            Vec3 b = o.add(f.scale(-0.7)).add(0, 1.2, 0);
            c.emit("feather").ramp(SHU).glow(0.25F).bloom(0.4F).at(b).sphere(1.6F, 0.5F).inward().speed(0.10F, 0.2F).orbit(UP, 14).life(8, 13).size(0.14F, 0.30F).playSpeed().randomStart().spin(-10, 10).rate(3, 6);
            c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.8F).at(b).sphere(1.9F, 0.4F).inward().speed(0.10F, 0.2F).orbit(UP, 12).life(8, 12).size(0.02F, 0.045F).streak(1.2F).rate(6, 7);
        }

        private Vec3 rel(double fwd, double side, double up) {
            return o.add(f.scale(fwd)).add(r.scale(side)).add(0, up, 0);
        }

        private Vec3 where(float t, float partial) {
            Vec3 z = e.at(partial);
            float w = 0.45F + 0.55F * room;
            keys[0] = rel(-0.55, 0, 1.25);
            keys[1] = rel(-1.0, 0, 1.6 + 1.7 * w);
            keys[2] = rel(4.4 * w, 4.6 * w, 1.6 + 3.8 * room);
            keys[3] = rel(11.5 * w, 0.6 * w, 1.6 + 7.4 * room);
            keys[4] = rel(5.0 * w, -9.0 * w, 1.6 + 9.6 * room);
            keys[5] = rel(-7.6 * w, -4.4 * w, 1.6 + 9.6 * room);
            keys[6] = rel(0.4, 0, 1.6 + 6.6 * room);
            keys[7] = z.lerp(o, 0.12).add(0, 1.6 + 8.0 * room, 0);
            keys[8] = z.add(f.scale(6.6 * w)).add(0, 1.4 + 9.6 * room, 0);
            keys[9] = z.add(f.scale(6.0 * w)).add(0, 1.4 + 11.0 * room, 0);
            if (t >= Suzaku.DIVE) return keys[9].lerp(z.add(0, 0.6, 0), Math.pow(CoreCurve.clamp((t - Suzaku.DIVE) / (Suzaku.HIT - Suzaku.DIVE)), 1.7));
            int i = 0;
            while (i < when.length - 2 && t >= when[i + 1]) i++;
            float l = when[i + 1] - when[i], k = CoreCurve.clamp((t - when[i]) / l), k2 = k * k, k3 = k2 * k;
            return keys[i].scale(2 * k3 - 3 * k2 + 1).add(slope(i).scale((k3 - 2 * k2 + k) * l)).add(keys[i + 1].scale(3 * k2 - 2 * k3)).add(slope(i + 1).scale((k3 - k2) * l));
        }

        private Vec3 slope(int i) {
            if (i == 0 || i >= 8) return new Vec3(0, 0.25 * room, 0);
            return keys[i + 1].subtract(keys[i - 1]).scale(1 / (when[i + 1] - when[i - 1]));
        }

        @Override
        protected void update() {
            if (o == null) begin();
            if (e.ending() && endAge < 0) endAge = age;
            if (age >= Suzaku.HIT) return;
            if (age == 9) bird.play("flap", 1.7F);
            if (age == Suzaku.PASS - 6) bird.play("soar", 1.2F);
            if (age == Suzaku.APEX - 5) bird.play("tenkai");
            if (age == Suzaku.DIVE) bird.play("dive");
            if (age == 5) burstOut();
            if (bird.at("chest") == null) return;
            if (age == Suzaku.APEX - 3) {
                // 日輪が背に昇り、翼の縁が金に燃える
                Stage.shine(this::sun, 60, 0xFFD27A, 1.2F, 4, Suzaku.DIVE - Suzaku.APEX, 4).shade(0.08F);
                Stage.bloom(c, () -> at, 50, 0xFFD890, 0.45F, 4, 3, 4);
            }
            if (age == Suzaku.HIT - 4 && c.mine()) Stage.hush(4);
            if (age == Suzaku.HIT - 2 && c.mine()) Sakuga.hold(2, 0.05F);
            boolean gather = age >= Suzaku.DIVE - 5;
            // 翼と尾から羽がこぼれ、落ちながら燃え尽きる
            Vec3 a = bird.at(age % 2 == 0 ? "tip_r" : "tip_l"), b = bird.at("chest");
            if (!gather) c.emit("feather").ramp(SHU).glow(0.2F).bloom(0.4F).at(a.lerp(b, c.rand(0, 0.9F))).sphere(0.4F * size).speed(0.02F, 0.08F).gravity(0.007F).drag(0.95F).turbulence(0.012F, 0.5F).life(26, 50).size(0.10F + 0.07F * size, 0.16F + 0.13F * size).sizeCurve(Curve.of(0, 0.7F, 0.15F, 1, 0.7F, 0.9F, 1, 0))
                .heat(Curve.of(0, 1.2F, 0.5F, 0.85F, 1, 0.3F)).playSpeed().randomStart().spin(-7, 7).burst(age > 9 ? 2 : 1);
            c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.8F).at(bird.at(TAILS[age % 5])).sphere(0.5F * size).speed(0.02F, 0.12F).gravity(0.008F).drag(0.95F).turbulence(0.02F, 0.6F).life(14, 34).size(0.02F, 0.055F).sizeCurve(Curve.SHRINK).streak(0.9F).burst(4);
            if (Math.abs(age - Suzaku.PASS) <= 3) {
                // 頭上を渡る翼の風が地をなでる
                double y = Targets.groundY(c.level, at.x, at.y, at.z, 0, 14);
                if (!Double.isNaN(y)) c.emit("dust_kick").ramp(c.dustRamp(new Vec3(at.x, y, at.z))).matte().at(new Vec3(at.x, y + 0.1, at.z)).ring(3.5F, 1F).outward().speed(0.10F, 0.24F).lift(0.03F).drag(0.88F).life(12, 22).size(0.4F, 0.8F).alpha(0.6F, Curve.HOLD_FADE).burst(6);
            }
            if (age == Suzaku.PASS) FxScreen.shake(0.35F, 8, at, 22);
            if (age == Suzaku.DIVE - 5) {
                // 溜め: 羽も火の粉も胸の一点へ吸い込まれる
                java.util.function.Supplier<Vec3> heart = () -> at;
                c.emit("feather").ramp(KIN).glow(0.3F).bloom(0.5F).at(at).sphere(9F, 0.4F).inward().speed(0.1F, 0.2F).attract(heart, 0.16F, 0.8F).life(6, 9).size(0.25F, 0.5F).playSpeed().randomStart().spin(-10, 10).rate(6, 4);
                c.emit(FxStyle.spark()).ramp(KIN).glow(1).bloom(0.8F).at(at).sphere(9F, 0.4F).inward().speed(0.1F, 0.25F).attract(heart, 0.2F, 0.8F).life(6, 9).size(0.05F, 0.10F).streak(1.6F).core().rate(12, 4);
            }
            if (age == Suzaku.DIVE + 1 && c.mine()) FxScreen.speedLines(0.5F, 5, 0xFFE0B0);
        }

        /** 背で翼がはじけ開く */
        private void burstOut() {
            Vec3 b = at;
            FxStyle ring = FxStyle.ring(0.86F, 0.10F).ramp(HONOO).heat(1.0F).bloom(0.6F).soft(0);
            c.draw(9, (d, t, age) -> {
                float k = 0.8F + 3.6F * CoreCurve.out(t);
                d.at(b).face(f).quad(ring.erode(0.1F + 0.9F * t), k, k);
                d.light(b, 10, 0xFF7030, 2.6F * (1 - t));
            });
            c.emit("feather").ramp(SHU).glow(0.25F).bloom(0.4F).at(b).sphere(0.5F).outward().speed(0.2F, 0.5F).drag(0.86F).gravity(0.006F).turbulence(0.010F, 0.5F).life(26, 50).size(0.16F, 0.36F).heat(Curve.of(0, 1.2F, 0.5F, 0.8F, 1, 0.3F)).sizeCurve(Curve.of(0, 0.6F, 0.15F, 1, 0.7F, 0.9F, 1, 0)).playSpeed().randomStart().spin(-9, 9).burst(18);
            c.emit("smoke_poof").ramp(c.dustRamp(o)).matte().soft(0.4F).at(o.add(0, 0.15, 0)).ring(0.9F, 0.3F).outward().speed(0.14F, 0.28F).drag(0.87F).life(14, 26).size(0.45F, 1.0F).alpha(Curve.of(0, 0.5F, 1, 0.4F)).sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 1.4F)).erode(Curve.of(0, 0.10F, 0.4F, 0.35F, 1, 1)).burst(6);
            FxScreen.shake(0.3F, 7, b, 14);
        }

        @Override
        public void render(FxDraw d, float partial) {
            if (o == null) return;
            float now = age - 1 + partial;
            if (now >= Suzaku.HIT + 1.5F || now < 0) return;
            now = Math.min(now, Suzaku.HIT);
            Vec3 next = where(now + 0.5F, partial), prev = where(Math.max(0, now - 0.5F), partial), v = next.subtract(prev);
            at = where(now, partial);
            float full = 3.1F * (float) Math.pow(room, 0.75);
            size = now < 9 ? Mth.lerp(CoreCurve.back((now - 1) / 7F), 0.35F, 1.35F) : Mth.lerp(CoreCurve.smooth((now - 9) / 13F), 1.35F, full);
            boolean hover = now >= Suzaku.APEX - 4 && now < Suzaku.DIVE;
            Vec3 want = now < 9 ? f : hover ? f.scale(-1).add(0, -0.10, 0) : now >= Suzaku.DIVE ? e.at(partial).subtract(keys[9]) : v;
            float step = was == null ? 1 : 1 - (float) Math.pow(0.30, Mth.clamp(now - drawn, 0, 3)), dt = Math.max(0.05F, now - drawn);
            drawn = now;
            was = at;
            if (want.lengthSqr() > 1e-5) {
                want = want.normalize();
                // 真後ろへ向き直る時は横を通って回る
                if (facing.dot(want) < -0.6) want = want.add(r.scale(1.2)).normalize();
                Vec3 turn = facing.lerp(want, step).normalize();
                float side = (float) turn.cross(facing).y;
                bank = Mth.lerp(1 - (float) Math.pow(0.55, Math.min(dt, 3)), bank, Mth.clamp(side / dt * (hover ? 0 : 420), -62, 62));
                facing = turn;
            }
            float gone = endAge < 0 ? 0 : CoreCurve.clamp((now - endAge + 1) / 9F), dive = CoreCurve.clamp((now - Suzaku.DIVE) / 4F), hot = 0.96F + 0.5F * dive + 0.35F * (1 - CoreCurve.smooth(now / 12F));
            sunDisc(d, now);
            bird.draw(d.at(at).face(facing).rotZ(bank), size, skin.heat(hot).erode(gone));
            Vec3 back = facing.scale(-1);
            fringe(d, bird, plume, hover ? UP.scale(-0.8).add(back.scale(0.5)).normalize() : back, size, d.time(), gone, 1.0F + 0.25F * dive);
            // 五本の尾羽が引く炎の帯
            if (now >= 6) {
                trace(now, partial);
                for (int k = 0; k < 5; k++) {
                    Vec3 p = bird.at(TAILS[k]);
                    if (p != null) train(d, p, k, d.time(), back, gone, CoreCurve.smooth((now - 6) / 5F));
                }
            }
            shade(d, now, gone);
            // 頭上を渡る時と急降下で、翼の先が空に金の筆跡を引く
            for (int k = 0; k < 2; k++) {
                Vec3 p = bird.at(k == 0 ? "tip_r" : "tip_l");
                if (p != null && (now > Suzaku.PASS - 5 && now < Suzaku.APEX - 4 || now >= Suzaku.DIVE)) sweep[k].add(d.time(), p, facing.cross(p.subtract(at)).normalize(), 0.16F * size);
                else sweep[k].lift();
                sweep[k].draw(d);
            }
            Vec3 m = bird.at("mouth");
            if (m != null) d.billboard(eye.alpha(0.5F * (1 - gone)), m, 0.14F * size, 0);
            d.light(at, 8 + 6 * size, 0xFF6A2A, (1.6F + 1.2F * dive) * (1 - gone));
            double y = Targets.groundY(c.level, at.x, at.y, at.z, 0, 14);
            if (!Double.isNaN(y)) d.light(new Vec3(at.x, y + 1.5, at.z), 11, 0xFF7A38, 1.3F * (1 - gone));
            if (dive > 0) d.warpHeat(at.subtract(facing.scale(2.5F * size)), 1.6F * size, 0.4F);
        }

        /** 飛んできた道筋を、今から遡って控える */
        private void trace(float now, float partial) {
            trail[0] = at;
            dist[0] = 0;
            for (int i = 1; i < trail.length; i++) {
                trail[i] = where(Math.max(0, now - i * 0.5F), partial);
                dist[i] = dist[i - 1] + (float) trail[i].distanceTo(trail[i - 1]);
            }
        }

        private Vec3 back(float s) {
            for (int i = 1; i < trail.length; i++) if (dist[i] >= s) return trail[i - 1].lerp(trail[i], (s - dist[i - 1]) / Math.max(1e-3F, dist[i] - dist[i - 1]));
            return trail[trail.length - 1].add(facing.scale(-(s - dist[trail.length - 1])));
        }

        /** 尾羽の炎の帯。飛んだ道筋をなめらかに追い、先ほど細く、薄く、波打つ。地面には触れない */
        private void train(FxDraw d, Vec3 root, int k, float t, Vec3 back, float gone, float grow) {
            float L = (3.7F - 0.45F * Math.abs(k - 2)) * size * grow, low = (float) Math.min(o.y, e.position().y) + 0.9F + 0.25F * k;
            int n = line.length;
            for (int i = 0; i < n; i++) {
                float u = i / (n - 1F), s = L * u, w = size * u;
                Vec3 p = back(s), way = back(s + 0.6F).subtract(p), across = way.cross(UP);
                across = across.lengthSqr() < 1e-4 ? r : across.normalize();
                double sway = w * (0.30 * Mth.sin(t * 0.34F - u * 5.2F + k * 1.7F) + 0.24 * (k - 2)), lift = w * (0.22 * Mth.cos(t * 0.29F - u * 4.6F + k * 2.3F) - 0.10);
                Vec3 q = p.add(root.subtract(at).scale(1 - u * u * (3 - 2 * u) * 0.75)).add(across.scale(sway)).add(0, lift, 0);
                line[i] = new Vec3(q.x, Math.max(q.y, low), q.z);
            }
            line[0] = root;
            d.at(root);
            strand(d, streamer.erode(0.04F + 0.96F * gone), root, 0.34F * size, t, k);
            strand(d, quill.erode(0.06F + 0.94F * gone), root, 0.085F * size, t, k);
        }

        private void strand(FxDraw d, FxStyle s, Vec3 root, float wide, float t, int k) {
            int n = line.length;
            d.at(root).cloth(s, 40, 4, (u, v, q) -> {
                float x = u * (n - 1);
                int i = Math.min(n - 2, (int) x);
                float g = x - i, g2 = g * g, g3 = g2 * g, a = v * 2 - 1;
                Vec3 p0 = line[Math.max(0, i - 1)], p1 = line[i], p2 = line[i + 1], p3 = line[Math.min(n - 1, i + 2)];
                Vec3 p = p1.scale(2).add(p2.subtract(p0).scale(g)).add(p0.scale(2).subtract(p1.scale(5)).add(p2.scale(4)).subtract(p3).scale(g2)).add(p1.scale(3).subtract(p0).subtract(p2.scale(3)).add(p3).scale(g3)).scale(0.5);
                Vec3 way = p2.subtract(p0.equals(p1) ? p1 : p0).lerp(p3.subtract(p1), g).normalize(), side = way.cross(UP);
                side = side.lengthSqr() < 1e-4 ? r : side.normalize();
                Vec3 up = side.cross(way);
                float an = 0.6F * Mth.sin(t * 0.21F - u * 3.4F + k * 1.3F) + 0.5F, h = wide * (0.35F + 0.65F * Mth.sin(Mth.PI * (float) Math.pow(u, 0.55))) * (1 - 0.55F * u);
                Vec3 z = side.scale(Mth.cos(an) * a * h).add(up.scale((Mth.sin(an) * a + 0.30F * (1 - a * a)) * h));
                q.set((float) (p.x - root.x + z.x), (float) (p.y - root.y + z.y), (float) (p.z - root.z + z.z));
                q.heat = 1.18F - 0.66F * u + 0.12F * Mth.sin(u * 15 - t * 0.35F + a * 1.5F);
                q.erode = 0.55F * CoreCurve.smooth((u - 0.45F) / 0.55F);
            });
        }

        /** 地をすべる鳥の影。頭上を過ぎたことが、見上げていなくても分かる */
        private void shade(FxDraw d, float now, float gone) {
            float k = CoreCurve.smooth((now - 11) / 5F) * (1 - gone) * (1 - 0.5F * CoreCurve.smooth((now - Suzaku.DIVE) / 4F));
            double y = Targets.groundY(c.level, at.x, at.y, at.z, 0, 18);
            if (k <= 0.02F || Double.isNaN(y)) return;
            Vec3 g = new Vec3(at.x, y + 0.05, at.z), way = facing.multiply(1, 0, 1);
            if (way.lengthSqr() < 1e-3) way = f;
            way = way.normalize();
            Vec3 wing = new Vec3(-way.z, 0, way.x);
            float yaw = (float) Math.toDegrees(Math.atan2(way.x, way.z));
            d.decal(shadow.alpha(0.55F * k), g.subtract(way.scale(0.5 * size)), new Vec3(0, 1, 0), 0.55F * size, 2.0F * size, yaw, 3);
            for (int i = -1; i <= 1; i += 2) d.decal(shadow.alpha(0.42F * k), g.add(wing.scale(1.6 * i * size)), new Vec3(0, 1, 0), 1.9F * size, 0.75F * size, yaw, 3);
        }

        /** 翼を張る朱雀の背に昇る日輪。撃つ直前に胸へ吸い込まれる */
        private void sunDisc(FxDraw d, float now) {
            float in = CoreCurve.back((now - (Suzaku.APEX - 3)) / 4F), out = CoreCurve.in((now - (Suzaku.DIVE - 3)) / 3F), k = in * (1 - out);
            if (now < Suzaku.APEX - 3 || k <= 0.02F) return;
            float R = 2.15F * size * k;
            Vec3 p = at.add(f.scale(1.3F * size * (1 - out))).add(0, 0.5F * size, 0);
            d.billboard(corona.alpha(0.85F * Math.min(1, k)), p.add(f.scale(0.2 * R)), R * 2.3F, 0);
            d.at(p).face(f.scale(-1)).rotZ(now * 2.2F);
            for (int i = 0; i < 32; i++) {
                float l = i % 4 == 0 ? 1.15F : i % 2 == 0 ? 0.62F : 0.34F;
                d.push().rotZ(i * 11.25F).move(0, R * 1.14F, 0).rotX(-90).petal(ray.heat(1.12F - 0.10F * (i % 2)), R * l, R * (i % 4 == 0 ? 0.085F : 0.05F), 0, 0, 0.1F, 0.55F, 0.02F).pop();
            }
            d.at(p).face(f.scale(-1)).rotX(90).lathe(sun.heat(1.12F), 48, 6, (u, v, q) -> q.set(R * v, 0.10F * R * (1 - v * v), 1, 1.30F - 0.46F * (float) Math.pow(v, 5)));
            d.at(p.subtract(f.scale(0.12F * R))).face(f.scale(-1)).quad(rim, R * 1.13F, R * 1.13F);
        }
    }

    // ------------------------------------------------------------ 落ちる: 十字に走る炎の翼

    private static void fall(FxContext c) {
        float hs = Math.max(0.35F, c.scale), z = c.rand(0, 360);
        Vec3 o = c.pos, f = c.dir.multiply(1, 0, 1).normalize(), r = new Vec3(-f.z, 0, f.x), mid = o.add(0, 2.4, 0);
        Vec3[] ways = {r, r.scale(-1), f, f.scale(-1)};
        float[] arm = {Suzaku.ARM, Suzaku.ARM, Suzaku.ARM, c.param(0, Suzaku.ARM)};
        FxGround g = c.ground(Suzaku.ARM + 3);
        FxStyle flash = FxStyle.sprite("blast_flash").ramp(KIN).glow(0.9F).bloom(1.1F).soft(0).bias(0.8F), glare = FxStyle.glow().ramp(KIN).heat(1.0F).bloom(0.6F).soft(0);
        c.draw(6, (d, t, age) -> {
            d.billboard(glare.alpha((1 - t) * 0.9F), mid, 7F + 3F * t, 0);
            d.billboard(flash.frameAt(t), mid, 7.5F + 3F * CoreCurve.out(t), 14);
        });
        // 四方へ走る炎の尾根と、その上に1枚ずつ立つ羽
        FxStyle ridge = FxStyle.tile("flame", "noise").uvA(3, 1.1F).scrollA(0.01F, 0.07F).uvB(5, 1.7F).scrollB(-0.012F, 0.11F).warp(0.45F).calm(0.45F).ramp(HONOO).glow(0.12F).bloom(0.4F).edgeSoft(0.12F), quill = Homura.fire(HONOO, 1.2F, 0.6F, 0.05F).calm(0.62F).glow(0.10F).bloom(0.4F).edge(0.05F, 0);
        c.draw(34, (d, t, age) -> {
            float run = CoreCurve.out(age / Suzaku.RUN), gone = CoreCurve.smooth((t - 0.38F) / 0.62F);
            for (int k = 0; k < 4; k++) {
                if (arm[k] < 1.5F) continue;
                Vec3 w = ways[k], s = new Vec3(-w.z, 0, w.x);
                float len = arm[k] * run, tall = (k < 2 ? 4.4F : 3.2F) * (0.5F + 0.5F * hs) * (1 - 0.45F * t);
                int no = k;
                d.at(o).cloth(ridge.heat(1.2F - 0.45F * t), 9, 22, (u, v, n) -> {
                    float x = v * len, a = u * 2 - 1, crest = tall * (float) Math.pow(Math.max(0, 1 - v), 0.55) * (0.78F + 0.30F * Mth.sin(v * 17 - age * 0.8F + no) + 0.16F * Mth.sin(v * 31 + age * 1.3F)) + 0.35F * (1 - v), wide = 1.15F * (1 - 0.55F * v) + 0.15F, up = 1 - (float) Math.pow(Math.abs(a), 1.5);
                    double px = w.x * x + s.x * a * wide, pz = w.z * x + s.z * a * wide;
                    n.set((float) px, (float) (g.height(o.x + px, o.z + pz) - o.y) - 0.1F + crest * up, (float) pz);
                    n.heat = 1.35F - 0.80F * up;
                    n.erode = Mth.clamp(gone * 1.2F + 0.42F * up * up * up + 0.3F * CoreCurve.smooth((v - 0.8F) / 0.2F), 0, 1);
                });
                for (int i = 0; i < 9; i++) {
                    float q = (i + 0.6F) / 9.5F, born = CoreCurve.back((age - q * Suzaku.RUN) / 4F);
                    if (age <= q * Suzaku.RUN) continue;
                    if (q * Suzaku.ARM > arm[k]) break;
                    Vec3 p = o.add(w.scale(q * Suzaku.ARM));
                    float l = (k < 2 ? 5.4F : 3.6F) * (0.5F + 0.5F * hs) * (1 - 0.62F * q) * born;
                    // 翼の羽: 先へ行くほど外へ寝る
                    d.at(new Vec3(p.x, g.height(p.x, p.z) + 0.1, p.z)).face(w).petal(quill.heat(1.12F - 0.40F * t), l, l * 0.30F, 74 - 36 * q + 3 * Mth.sin(age * 0.5F + i), -18 - 34 * t, 0.35F, 0.55F, CoreCurve.smooth((t - 0.30F - 0.10F * (1 - q)) / 0.55F));
                }
            }
        });
        // 火柱
        FxStyle column = Homura.fire(HONOO, 4, 2.4F, -0.09F).calm(0.45F).glow(0.15F), core = Homura.fire(KIN, 3, 1.8F, -0.12F).calm(0.4F).glow(0.35F).bloom(0.6F), curl = Homura.fire(HONOO, 1.2F, 0.6F, 0.05F).calm(0.6F).edge(0.05F, 0);
        c.draw(1, 22, (d, t, age) -> {
            float rise = 17F * hs * CoreCurve.out(age / 5F), gone = CoreCurve.smooth((t - 0.22F) / 0.70F);
            Homura.body(d.at(o), column.heat(1.15F - 0.4F * t).erode(0.12F + 0.88F * gone), 20, 16, 1.9F * (1 - 0.25F * t), rise, age, z, 1.4F, 1.3F, 0.5F, 0.5F);
            Homura.body(d.at(o), core.heat(1.15F - 0.5F * t).erode(0.16F + 0.86F * gone), 14, 12, 1.0F, rise * 0.72F, age * 1.3F, z + 2, -1.6F, 1.3F, 0.7F, 0.6F);
            Homura.curls(d.at(o).rotY(age * 7), curl.heat(1.1F - 0.4F * t), 12, 2.3F, rise, age, 0.04F, 3.0F * hs, gone);
        });
        // 火柱の中から朱雀がもう一度立ち、羽になって崩れる
        FxModel bird = new FxModel("jutsu/suzaku").play("spread");
        FxStyle skin = plumage(bird), plume = Homura.fire(HONOO, 1.1F, 0.6F, 0.06F).calm(0.62F).glow(0.12F).bloom(0.4F).edge(0.05F, 0);
        c.draw(2, 44, (d, t, age) -> {
            float k = CoreCurve.back(age / 6F), gone = CoreCurve.smooth((t - 0.50F) / 0.50F), s = 3.3F * hs * (0.35F + 0.65F * k);
            Vec3 p = o.add(0, (1.5F + 4.6F * CoreCurve.out(age / 9F) + 1.6F * t) * hs + 0.6F, 0);
            bird.draw(d.at(p).face(f.scale(-1)), s, skin.heat(1.55F - 0.65F * CoreCurve.smooth(age / 10F)).erode(gone));
            fringe(d, bird, plume, new Vec3(0, -1, 0).add(f.scale(0.4)).normalize(), s, age, Math.min(1, gone * 1.3F), 1.05F);
        });
        // 白 → 金 → 橙 → 赤 → 黒煙
        FxRamp blast = FxRamp.stops(0F, 0x120709, 0.24F, 0x3C0A12, 0.44F, 0xB01A18, 0.62F, 0xF4581E, 0.82F, 0xFFC24E, 1F, 0xFFF9DE);
        c.emit("blast_round").ramp(blast).glow(0.15F).bloom(0.35F).lit(0.35F).soft(1F).at(o.add(0, 0.8, 0)).ring(1.8F, 0.6F).outward().speed(0.24F, 0.52F).lift(0.05F).drag(0.84F).gravity(-0.004F).life(8, 13).size(1.4F, 3.0F).sizeCurve(Curve.of(0, 0.4F, 0.22F, 1, 1, 1.25F)).erode(Curve.of(0, 0, 0.35F, 0.15F, 0.75F, 1, 1, 1)).rotation(-70, 70).after(1).burst(5);
        FxStyle dust = FxStyle.tile("smoke", "noise").uvA(18, 1).uvB(13, 1).scrollA(0, -0.02F).ramp(FxRamp.stops(0F, 0x1A0E0C, 0.4F, 0x4A2E22, 0.75F, 0x8A5C3E, 1F, 0xB98A5C)).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.5F), ring = Homura.fire(HONOO, 22, 0.8F, 0.05F).edge(0, 0.45F).glow(0.25F).bloom(0.5F);
        for (int k = 0; k < 2; k++) {
            float big = k == 0 ? 12F : 8F;
            c.draw(k * 5, 18, (d, t, age) -> {
                float R = 1.5F + big * CoreCurve.out(t);
                d.groundRing(dust.heat(0.80F).erode(0.34F + 0.66F * t).alpha(0.5F), o, R * 0.72F, R * 1.05F, 1.3F * (1 - t) + 0.15F, g);
                if (t < 0.85F) d.groundRing(ring.heat(0.86F - 0.3F * t).erode(0.10F + 1.05F * t), o, R * 0.86F, R, 1.4F * (1 - t), g);
            });
        }
        // 十字の焼け跡
        c.decal(CHAR, o, 5.6F, 0, 460);
        c.decal(FxStyle.tile("crack", "noise").uvA(2F, 2F).ramp(HONOO).heat(0.95F).glow(0.9F).bloom(0.8F).erode(0.08F), o, 5.2F, z, 140);
        for (int k = 0; k < 4; k++) for (int i = 1; i <= 5 && 1.5 + i * 1.8 <= arm[k]; i++) {
            Vec3 p = o.add(ways[k].scale(1.5 + i * 1.8));
            Vec3 q = new Vec3(p.x, g.height(p.x, p.z) + 0.05, p.z);
            c.decal(CHAR, q, 1.9F - 0.18F * i, 0, 460);
            c.decal(FxStyle.tile("crack", "noise").uvA(1F, 1F).ramp(HONOO).heat(0.9F).glow(0.8F).bloom(0.6F).erode(0.10F), q, 1.7F - 0.15F * i, z + i * 47 + k * 90, 80);
        }
        // 破片は術者の側を避けて、向こうへ扇に飛ぶ
        c.debris(o.add(0, 0.4, 0), new Vec3(f.x * 0.35, 1, f.z * 0.35), 0.75F, 0.62F, 40, 0.34F);
        FxStyle crack = FxStyle.sprite("rock_crack_2").ramp(Homura.SOOT).glow(0).bloom(0).lit(1).alpha(0.8F);
        c.draw(150, (d, t, age) -> d.decal(crack.frameAt(Math.min(0.99F, age / 5F)).erode(CoreCurve.smooth((t - 0.7F) / 0.3F)), o, 5.2F, z, 1.5F));
        // 羽の雨
        c.emit("feather").ramp(SHU).glow(0.25F).bloom(0.45F).at(mid.add(0, 2, 0)).sphere(2.5F).upward(75).speed(0.4F, 1.1F).drag(0.88F).gravity(0.009F).turbulence(0.012F, 0.4F).life(60, 120).size(0.26F, 0.62F).sizeCurve(Curve.of(0, 0.6F, 0.1F, 1, 0.75F, 0.9F, 1, 0)).heat(Curve.of(0, 1.3F, 0.4F, 0.9F, 0.8F, 0.6F, 1, 0.25F)).erode(Curve.of(0, 0, 0.7F, 0.05F, 1, 0.9F)).playSpeed().randomStart().spin(-6, 6).core().after(3).burst(54);
        c.emit("feather").ramp(SHU).glow(0.25F).bloom(0.45F).at(mid.add(0, 7 * hs, 0)).box(9 * hs, 2, 3).speed(0.02F, 0.10F).drag(0.95F).gravity(0.008F).turbulence(0.012F, 0.4F).life(60, 110).size(0.22F, 0.5F).sizeCurve(Curve.of(0, 0.2F, 0.1F, 1, 0.75F, 0.9F, 1, 0)).heat(Curve.of(0, 1.2F, 0.5F, 0.8F, 1, 0.25F)).playSpeed().randomStart().spin(-6, 6).after(20).rate(3, 12);
        c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(1.0F).at(mid).sphere(1.5F).upward(80).speed(0.5F, 1.4F).gravity(0.030F).drag(0.965F).bounce(0.35F).life(24, 56).size(0.04F, 0.10F).sizeCurve(Curve.of(0, 1, 0.7F, 0.8F, 1, 0)).streak(1.1F).core().burst(50);
        c.draw(11, (d, t, age) -> d.warpRing(mid, 16, t, 0.2F, 1.5F * (1 - t)));
        c.draw(64, (d, t, age) -> d.light(mid.add(0, 2, 0), 30, 0xFF6E30, (age < 4 ? 4F : 3.2F * (1 - t) * (1 - t)) * (0.9F + 0.1F * Mth.sin(age * 2.3F))));
        float near = FxScreen.near(o, 48);
        if (c.mine()) Stage.kage(HI, () -> mid);
        Stage.sky(o, 120, NANTEN, 1, 26, 60).glowAt(o.add(0, 9 * hs, 0));
        Stage.shine(() -> mid.add(0, 3, 0), 44, 0xFFB050, 1.2F, 1, 5, 24).shade(0.10F);
        Stage.bloom(c, () -> mid, 60, 0xFFD090, 0.7F, 1, 4, 14);
        FxScreen.flash(0xFFC080, 0.35F * near, 7);
        FxScreen.shake(0.95F, 22, o, 60);
        if (near > 0.4F) FxScreen.chroma(0.5F * near, 9);
    }

    // ------------------------------------------------------------ 燃え残りの羽

    private static void mercy(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        boolean fp = FxAnchor.firstPerson(e);
        FxAnchor body = FxAnchor.body(e, 0);
        dev.kiso.ninkai.client.fx.FxPose pose = new dev.kiso.ninkai.client.fx.FxPose();
        FxStyle quill = FxStyle.sprite("feather").ramp(KIN).glow(0.25F).bloom(0.6F).soft(0), halo = FxStyle.glow().ramp(KIN).heat(0.7F).glow(0.6F).bloom(0.3F).soft(0.5F);
        c.draw(64, (d, t, age) -> {
            if (!body.resolve(d.partial(), pose)) return;
            Vec3 b = pose.pos();
            for (int i = 0; i < 10; i++) {
                float k = (age - i * 4.4F) / 22F;
                if (k <= 0 || k >= 1) continue;
                // ゆっくり回りながら降り、体に触れて光になる
                float a = i * 2.4F + k * 4.4F, R = (fp ? 1.5F : 1.15F) * (1 - 0.62F * k * k), y = 3.0F - 2.0F * k;
                Vec3 p = b.add(Mth.cos(a) * R, y, Mth.sin(a) * R);
                d.billboard(quill.frame((age * 0.7F + i * 3) % 16).heat(0.9F + 0.5F * k).erode(CoreCurve.smooth((k - 0.8F) / 0.2F)), p, 0.27F, 40 * Mth.sin(age * 0.18F + i));
                if (k > 0.72F) d.billboard(halo.alpha(0.6F * Mth.sin(Mth.PI * (k - 0.72F) / 0.28F)), p, 0.34F, 0);
            }
            if (!fp) d.light(b.add(0, 1.2, 0), 5, 0xFFC060, 1.1F * Mth.sin(Mth.PI * t));
        });
        c.emit(FxStyle.glow()).ramp(KIN).glow(1).bloom(0.7F).at(body).local().ring(0.7F, 0.5F).upward(10).speed(0.02F, 0.05F).drag(0.98F).life(20, 36).size(0.02F, 0.045F).alpha(Curve.BELL).rate(fp ? 0.5F : 1.2F, 54);
    }
}
