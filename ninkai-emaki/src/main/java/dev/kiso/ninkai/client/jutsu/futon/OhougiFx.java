package dev.kiso.ninkai.client.jutsu.futon;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.futon.Ohougi;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 風遁・大扇 三日月紋の見た目。
 * 題: 扇が起こす風は、扇の折り目の形のまま飛ぶ。藍から月白へ冷える風の面に山折り谷折りが走り、切箔が舞い、月が満ちる。
 * 流れ: 巻物が弧を描いて開く(3) → 印を打つと煙が噴き(9)、閉じた大扇が立つ → 一折りずつ弾けて開く(14) → 肩に担ぐ
 * 薙風=折り目のある扇形が地を舐めて走る / 裂嵐=折り目を捻じった螺旋が横倒しに掘り進み、円い扇となって弾ける / 颪=地に落ちた月が満ちるあいだに天の大扇が開き、満月と同時に叩き落とされる
 * 見せ場: 三人称=身の丈を超える朱と金の扇と、それを丸ごと写した風。一人称=画面を横切る地紙と、遠ざかる折り目の波
 */
final class OhougiFx {
    /** 月夜の風: 藍墨 → 銀鼠 → 月白 → 金の淡み。水に見えないよう、青は谷の底だけに残す */
    private static final FxRamp TSUKI = FxRamp.stops(0F, 0x262C48, 0.17F, 0x4E5872, 0.34F, 0x929AA4, 0.52F, 0xCCCCC0, 0.72F, 0xF2ECD6, 0.88F, 0xFFF6D6, 1F, 0xFFFFFF);
    private static final FxRamp MOON = FxRamp.stops(0F, 0x6C7FA4, 0.40F, 0xB4C2D0, 0.65F, 0xE4E6DC, 0.85F, 0xFBF7E6, 1F, 0xFFFFFF);
    private static final FxRamp WASHI = FxRamp.stops(0F, 0x4A3A34, 0.35F, 0xA8957A, 0.62F, 0xE0D3B6, 0.85F, 0xF8F1DE, 1F, 0xFFFDF4);
    private static final FxRamp HAKU = FxRamp.stops(0F, 0x7A4E1A, 0.40F, 0xC8963E, 0.70F, 0xF4CF74, 1F, 0xFFF6CE);
    private static final FxRamp KEMURI = FxRamp.stops(0F, 0x6A7084, 0.35F, 0xA9B0BC, 0.65F, 0xDEE0DE, 1F, 0xFFFFFF);

    /** 巻雲が渦を巻く、月の出の空。朱の扇が映える藍と、地平の淡い金 */
    private static final SkyTone MAKIGUMO = SkyTone.of(0x131C44, 0x3E5A94, 0xEBCF9C).cloud(0.34F, 0x33426E, 0xFFF0CC).swirl(0.95F).streak(0xF6ECD4, 0.85F).glow(0xFFEFC4, 0.40F).land(0xC2CCEC, 0.34F, 0.22F).dim(0.16F);
    /** 影絵。扇の地紙と同じ朱の一色に、黒い扇と人 */
    private static final Kage SHU = Kage.of(0xC4301F, 0x140A12, 0xFFF1CE, 2).flip(1);

    private OhougiFx() {}

    static void register() {
        FxRegistry.registerEntity("futon/ohougi/fan", (JutsuZone e) -> new Fan(e));
        FxRegistry.registerEntity("futon/ohougi/ren", (JutsuProjectile e) -> new Ren(e));
        FxRegistry.register("futon/ohougi/scroll", OhougiFx::scroll);
        FxRegistry.register("futon/ohougi/nagi", OhougiFx::nagi);
        FxRegistry.register("futon/ohougi/thrust", OhougiFx::thrust);
        FxRegistry.register("futon/ohougi/burst", OhougiFx::burst);
        FxRegistry.register("futon/ohougi/leap", OhougiFx::leap);
        FxRegistry.register("futon/ohougi/oroshi", OhougiFx::oroshi);
        FxRegistry.register("futon/ohougi/aori", OhougiFx::aori);
        FxRegistry.register("futon/ohougi/guard", OhougiFx::guard);
    }

    // ------------------------------------------------------------ 風でできた扇

    static FxStyle kaze(float along) {
        return FxStyle.tile("fude", "noise").uvA(along, 1).scrollA(0, -0.05F).uvB(along * 0.7F, 1).scrollB(0.004F, -0.08F).calm(0.24F).ramp(TSUKI).glow(0.05F).bloom(0.08F).lit(0.25F).edge(0.03F, 0.12F).edgeSoft(0.10F).soft(0.2F);
    }

    /**
     * 折り目のある風の扇。局所の原点が要、+Y が真ん中、±Z が折りの山谷。
     * @param fold 折りの深さ(半径に対する割合)  draw 0..1 で端から開く（負なら逆の端から）
     */
    static FxDraw sen(FxDraw d, FxStyle s, float r0, float r1, float spread, int pleats, float fold, float draw, float burn) {
        float half = spread / 2 * Mth.DEG_TO_RAD;
        boolean round = spread >= 359, back = draw < 0;
        float shown = Math.abs(draw);
        return d.cloth(s, pleats * 2, 5, (u, v, o) -> {
            float a = (u * 2 - 1) * half, m = Math.round(u * pleats * 2) % 2 == 0 ? 1 : -1, r = Mth.lerp(v, r0, r1) * (1 + 0.018F * m * v), z = m * fold * r * (0.35F + 0.65F * v), from = back ? 1 - u : u;
            o.set(Mth.sin(a) * r, Mth.cos(a) * r, z);
            // 山は月白、谷は藍。外の縁だけが冴える
            o.heat = 0.62F + 0.30F * m + 0.55F * v * v * v;
            float side = round ? 0 : 1 - Mth.clamp((1 - Math.abs(u * 2 - 1)) * 5, 0, 1);
            o.erode = Mth.clamp(burn + 0.42F * (1 - v) * (1 - v) + 0.30F * side + (from > shown ? 1 : 0), 0, 1);
        });
    }

    private static FxStyle moon(float phase, float alpha) {
        return FxStyle.sprite("tsuki").frame(Mth.clamp((int) (phase * 7.99F), 0, 7)).ramp(MOON).glow(0.30F).bloom(0.18F).alpha(alpha).soft(0.1F);
    }

    /** 扇の紋を風の面に浮かべる。局所座標は sen と同じ */
    private static void crest(FxDraw d, float r, float deg, float size, float phase, float burn, float lift) {
        float a = deg * Mth.DEG_TO_RAD;
        for (int k = -1; k <= 1; k += 2) d.push().move(Mth.sin(a) * r, Mth.cos(a) * r, k * lift).rotZ(-deg).quad(moon(phase, 1).erode(burn), size, size).pop();
    }

    private static Quaternionf look(Vec3 up, Vec3 face) {
        Vector3f u = new Vector3f((float) up.x, (float) up.y, (float) up.z).normalize(), f = new Vector3f((float) face.x, (float) face.y, (float) face.z);
        f.sub(new Vector3f(u).mul(f.dot(u))).normalize();
        return new Quaternionf().setFromNormalized(new Matrix3f(new Vector3f(u).cross(f), u, f));
    }

    private static FxDraw at(FxDraw d, Vec3 p, Vec3 up, Vec3 face) {
        d.at(p).matrix().rotate(look(up, face));
        return d;
    }

    private static Vec3 side(Vec3 dir) {
        return Math.abs(dir.y) > 0.97 ? new Vec3(1, 0, 0) : dir.cross(Kaze.UP).normalize();
    }

    /** 剥がれて舞う金の切箔 */
    private static void haku(FxContext c, Vec3 at, Vec3 dir, float spread, float power, int n) {
        c.emit("kaishi").ramp(HAKU).glow(0.12F).bloom(0.1F).at(at).sphere(0.5F).dir(dir, spread).speed(power * 0.4F, power).drag(0.93F).turbulence(0.012F, 0.6F).gravity(0.004F).life(18, 36).size(0.028F, 0.055F).tumble().alpha(1F, Curve.HOLD_FADE).burst(n);
    }

    // ------------------------------------------------------------ 口寄せ

    private static void scroll(FxContext c) {
        Entity h = c.entity();
        Vec3 f = c.dir.multiply(1, 0, 1).normalize(), r = side(f), at = c.pos;
        FxStyle paper = FxStyle.tile("nuno").uvA(3, 1).calm(0.05F).ramp(WASHI).matte().lit(0.7F).solid(true).soft(0), ink = FxStyle.tile("fude", "noise").uvA(9, 1).uvB(5, 1).calm(0.5F).ramp(FxRamp.stops(0F, 0x15101A, 1F, 0x3A2A30)).matte().edge(0.02F, 0.2F);
        boolean fp = h != null && FxAnchor.firstPerson(h);
        c.after(5, () -> Stage.sky(at, 70, MAKIGUMO, 7, 22, 50).glowAt(at.add(f.scale(40)).add(0, 34, 0)));
        c.after(9, () -> Stage.shine(() -> at.add(f.scale(5)).add(0, 4.5, 0), 14, 0xFFE6B4, 1.1F, 3, 16, 14));
        if (h instanceof LivingEntity e) {
            // 一: 巻物が走る手元と顔。 二: 足もとから煽って、開き切る朱の扇が空の半分を占める
            CutList l = CutList.of(e, JutsuRank.A);
            l.cut(11).from(l.me(-1.2, 1.15, 2.5)).to(l.me(-0.9, 1.25, 2.0)).look(l.me(0, 1.35, 0.2)).roll(4, 1);
            l.cut(20).from(l.me(-0.5, 0.22, -2.7)).to(l.me(-0.8, 0.16, -3.2)).look(l.me(0.55, 1.95, 0)).roll(-7, -3).fov(0, 0.06F);
            l.out(8).play();
        }
        // 引き抜いた巻物が体の前を巻いて宙に帯を描き、印を打つと煙に呑まれる
        c.draw(3, 12, (d, t, age) -> {
            Vec3 o = h == null ? at : h.getPosition(d.partial());
            float draw = CoreCurve.out(age / 4F), gone = CoreCurve.smooth((age - 7) / 5F);
            for (int k = 0; k < 2; k++) {
                float w = k == 0 ? 0.17F : 0.10F, off = k * 0.006F;
                d.at(o).cloth((k == 0 ? paper : ink).erode(gone), 40, 2, (u, v, n) -> {
                    float a = -2.0F + 4.4F * u, rad = (fp ? 1.15F : 0.86F) + 0.28F * u + off, y = 1.18F + 0.34F * Mth.sin(u * 4.2F - 0.6F) + 0.05F * Mth.sin(u * 14 - age * 0.9F) + (v - 0.5F) * 2 * w, sx = Mth.sin(a) * rad, sz = Mth.cos(a) * rad;
                    n.set((float) (r.x * sx + f.x * sz), y - (fp ? 0.35F : 0), (float) (r.z * sx + f.z * sz));
                    n.heat = 0.75F + 0.25F * Mth.cos(a - 0.5F);
                    n.erode = u > draw ? 1 : 0;
                });
            }
        });
        c.after(9, () -> {
            Vec3 o = h == null ? at : h.position(), p = o.add(r.scale(0.55)).add(0, 1.2, 0);
            c.emit("smoke_billow").ramp(KEMURI).matte().soft(0.4F).at(p).sphere(0.45F).outward().speed(0.10F, 0.24F).drag(0.84F).life(12, 20).size(0.45F, 0.80F).sizeCurve(Curve.of(0, 0.35F, 0.25F, 1, 1, 1.5F)).erode(Curve.of(0, 0, 0.35F, 0.2F, 1, 1)).rotation(-80, 80).burst(fp ? 6 : 11);
            Kaze.dust(c, c.dustRamp(o), 0.8F).at(o.add(0, 0.15, 0)).ring(0.7F, 0.2F).outward().speed(0.12F, 0.22F).burst(10);
            haku(c, p, Kaze.UP, 80, 0.32F, 22);
            c.light(6, 0xDDE6F0, 0.8F, 10);
            FxScreen.shake(0.14F, 5, o, 10);
        });
        // 開き切ると同時に、背後へ三日月が昇る
        if (!fp) c.draw(12, 24, (d, t, age) -> {
            Vec3 o = h == null ? at : h.getPosition(d.partial());
            float up = CoreCurve.back(age / 7F), size = 2.0F * CoreCurve.out(age / 6F);
            Vec3 p = o.add(f.scale(1.3)).add(0, 1.0 + 1.9 * up, 0);
            at(d, p, Kaze.UP, f).quad(moon(0.12F, 0.9F).erode(CoreCurve.smooth((t - 0.45F) / 0.55F)), size, size);
        });
    }

    /** 手にした大扇 */
    private static final class Fan extends BodyFx<JutsuZone> {
        private final OugiFan fan = new OugiFan();
        private final FxPose pose = new FxPose();
        private final Quaternionf from = new Quaternionf(), now = new Quaternionf(), yaw = new Quaternionf();
        private int serial = -1, action, slot, since;
        private boolean first = true;

        Fan(JutsuZone e) {
            super(e);
        }

        private LivingEntity bearer() {
            return e.host() instanceof LivingEntity l ? l : e.owner();
        }

        @Override
        protected void update() {
            int code = (int) e.fxParam(), n = code / 100;
            slot = Mth.clamp(code / 10 % 10, 0, 2);
            if (n != serial) {
                serial = n;
                if (!first) from.set(now);
                action = Mth.clamp(code % 10, 0, Ohougi.AORI);
                since = age;
            }
            // 初めの一度は見得を切って開き切る。担いでいる間は、風を孕んでゆっくり息をする
            boolean mie = age < 17 && action == Ohougi.HOLD;
            fan.tick(e.ending() || age < 4 ? 0 : mie ? OugiFan.N + 1.5F : OugiFan.want(action, slot, age - since) + (action == Ohougi.HOLD ? 0.55F * Mth.sin(age * 0.17F) : 0));
            LivingEntity h = bearer();
            if (h == null || e.ending() || age < 5) return;
            if (action == Ohougi.HOLD && age % 14 == 0 && !FxAnchor.firstPerson(h)) {
                haku(c, h.position().add(0, 2.1, 0).subtract(h.getLookAngle().multiply(0.6, 0, 0.6)), Kaze.UP, 70, 0.16F, 2);
                c.emit("wind_streak").ramp(TSUKI).heat(1.2F).at(h.position().add(0, 1.9, 0)).sphere(0.9F).dir(h.getLookAngle().multiply(1, 0, 1), 14).speed(0.10F, 0.2F).life(8, 13).size(0.25F, 0.5F).alpha(0.6F, Curve.FADE).burst(1);
            }
            if (action != Ohougi.HOLD && action != Ohougi.TATE && age - since > 1 && age - since < 6 && !FxAnchor.firstPerson(h)) haku(c, h.position().add(0, 1.3, 0), h.getLookAngle(), 60, 0.4F, 2);
        }

        @Override
        public void render(FxDraw d, float partial) {
            LivingEntity h = bearer();
            if (h == null || h.isInvisible()) return;
            if (!FxAnchor.bone(h, "hand_r").resolve(partial, pose)) return;
            float a = age + partial, t = a - since, gone = e.ending() ? e.fade(partial) : 0, born = CoreCurve.back(a / 4F) * (1 - CoreCurve.smooth(gone));
            if (born < 0.02F) return;
            if (first) {
                OugiFan.aim(0, 9, pose.view, from, now);
                from.set(now);
                first = false;
            }
            OugiFan.aim(action, t, pose.view, from, now);
            float speed = h.walkAnimation.speed(partial), sway = (0.5F + speed) * 1.6F;
            Vec3 p = pose.pos();
            FxDraw v = d.anchor(pose);
            if (pose.view) {
                // 視点座標は 右+X 上+Y 奥-Z。体の座標(左+X 前+Z)から半回転
                v.at(p).matrix().rotateY(Mth.PI).rotate(now);
                v.rotX(sway * Mth.sin(a * 0.12F));
                fan.draw(v, 0.30F * born, partial, 1.2F);
                return;
            }
            float body = Mth.rotLerp(partial, h.yBodyRotO, h.yBodyRot);
            if (action != Ohougi.HOLD) body = Mth.rotLerp(CoreCurve.smooth(t / 2), body, h.getViewYRot(partial));
            v.at(p).matrix().rotate(yaw.rotationY(-body * Mth.DEG_TO_RAD)).rotate(now);
            v.rotX(sway * Mth.sin(a * 0.12F)).rotZ(sway * 0.8F * Mth.sin(a * 0.09F + 1));
            fan.draw(v, born, partial, 1.4F + 2.5F * speed);
        }
    }

    // ------------------------------------------------------------ 薙風

    private static void nagi(FxContext c) {
        Vec3 dir = c.dir.normalize(), r = side(dir), up = r.cross(dir), at = c.pos;
        float hand = c.param(0, 1), reach = c.param(1, Ohougi.NAGI_REACH), spread = Ohougi.NAGI_WIDE * 2;
        boolean fp = c.mine() && c.entity() != null && FxAnchor.firstPerson(c.entity());
        FxGround g = c.ground(17);
        FxStyle wind = kaze(5), rim = Kaze.brush(TSUKI, 5, 0.6F, 0.02F).edge(0.02F, 0.10F).heat(1.5F).glow(0.12F);
        float fly = reach / Ohougi.NAGI_SPEED, tilt = -7 * hand;
        c.draw(Math.round(fly) + 9, (d, t, age) -> {
            float front = Math.min(reach, 1.4F + Ohougi.NAGI_SPEED * age) + 0.5F * CoreCurve.out((age - fly) / 6), thick = Math.min(front * 0.62F, 3.7F), gone = CoreCurve.smooth((age - fly + 1.5F) / 8F), draw = hand * Math.max(0.02F, CoreCurve.out((age + 0.6F) / 2.6F)), fold = 0.030F + 0.008F * Mth.sin(age * 0.9F);
            at(d, at, dir, up).rotY(tilt);
            sen(d, wind.erode(0), Math.max(0.3F, front - thick), front, spread, 13, fold, draw, 0.06F + 0.94F * gone);
            // 冴えた刃先
            sen(d, rim.erode(0), front - 0.30F, front + 0.10F, spread + 2, 13, fold, draw, 0.95F * gone);
            // 後ろへ剥がれる薄い一枚
            sen(d, wind.erode(0), Math.max(0.3F, front - thick * 1.7F), Math.max(0.4F, front - thick * 0.85F), spread * 0.86F, 11, fold * 1.5F, draw, 0.42F + 0.58F * gone);
            if (age > 1) crest(d, front - thick * 0.45F, 0, 0.46F + 0.05F * front, 0.10F, gone, 0.30F + 0.04F * front);
        });
        c.every(Math.round(fly), i -> {
            float front = 1.8F + Ohougi.NAGI_SPEED * i;
            for (int k = 0; k < 3; k++) {
                float a = c.rand(-Ohougi.NAGI_WIDE, Ohougi.NAGI_WIDE) * Mth.DEG_TO_RAD;
                Vec3 out = dir.scale(Mth.cos(a)).add(r.scale(Mth.sin(a))), p = at.add(out.scale(front));
                double y = g.height(p.x, p.z);
                if (Math.abs(p.y - y) > 2.4) continue;
                Vec3 q = new Vec3(p.x, y + 0.2, p.z), flat = out.multiply(1, 0, 1).add(0, 0.25, 0);
                Kaze.dust(c, c.dustRamp(q), 0.8F).alpha(0.55F, Curve.HOLD_FADE).at(q).dir(flat, 14).speed(0.25F, 0.5F).burst(1);
                c.emit("leaf_" + (1 + i % 4)).ramp(Kaze.leafy(c, q)).matte().at(q).dir(flat, 24).speed(0.3F, 0.65F).drag(0.95F).gravity(0.012F).life(14, 28).size(0.05F, 0.09F).tumble().randomStart().burst(2);
            }
            haku(c, at.add(dir.scale(front - 1)).add(r.scale(c.rand(-0.5F, 0.5F) * front)), dir, 30, 0.5F, 2);
        });
        if (reach < Ohougi.NAGI_REACH - 0.5F) c.after(Math.round(fly), () -> shatter(c, at.add(dir.scale(reach - 0.5)), dir.scale(-1), 1));
        c.draw(6, (d, t, age) -> d.warpRing(at.add(dir.scale(1 + 7 * t)), 2.6F + 3 * t, t, 0.22F, 0.7F * (1 - t)));
        FxScreen.shake(0.16F, 5, at, 9);
        if (fp) FxScreen.speedLines(0.12F, 6, 0xE6EEF2);
    }

    /** 折り目の風が砕けた欠片と箔 */
    private static void shatter(FxContext c, Vec3 at, Vec3 dir, float size) {
        c.emit("wind_streak").ramp(TSUKI).heat(1.4F).glow(0.1F).at(at).sphere(0.5F * size).dir(dir, 70).speed(0.25F, 0.6F).drag(0.88F).life(7, 13).size(0.3F * size, 0.7F * size).alpha(0.9F, Curve.FADE).burst(8);
        c.emit("smoke_billow").ramp(KEMURI).matte().soft(0.4F).at(at).sphere(0.4F * size).dir(dir, 80).speed(0.06F, 0.16F).drag(0.86F).life(12, 20).size(0.4F * size, 0.7F * size).erode(Curve.of(0, 0.2F, 1, 1)).rotation(-60, 60).burst(5);
        haku(c, at, dir, 70, 0.35F, 10);
    }

    // ------------------------------------------------------------ 裂嵐

    private static void thrust(FxContext c) {
        Vec3 dir = c.dir.normalize(), at = c.pos;
        FxStyle wind = kaze(6);
        c.draw(11, (d, t, age) -> {
            float k = CoreCurve.out((age + 0.5F) / 5F);
            at(d, at.add(dir.scale(0.3 + 0.8 * k)), side(dir).cross(dir), dir).rotZ(age * 14);
            sen(d, wind.erode(0), 0.5F * k, 2.1F * k, 360, 16, 0.07F, 1, 0.15F + 0.85F * CoreCurve.smooth(t));
        });
        c.draw(8, (d, t, age) -> d.warpRing(at.add(dir.scale(2 * t)), 2.8F, t, 0.24F, 1.0F * (1 - t)));
        FxScreen.shake(0.26F, 7, at, 12);
        if (c.mine() && c.entity() != null && FxAnchor.firstPerson(c.entity())) FxScreen.radialBlur(0.16F, 7);
    }

    /** 横倒しの竜巻。五枚の折り目のある帯を捻じった錐で、口は手前へ広がり、先は細く尖る */
    private static final class Ren extends BodyFx<JutsuProjectile> {
        private static final float LONG = 6.2F;
        private final FxStyle band = kaze(7).scrollA(-0.06F, 0).scrollB(-0.09F, 0.01F).heat(1.05F), core = Kaze.brush(TSUKI, 4, 1.6F, 0).scrollA(0.03F, -0.16F).scrollB(-0.02F, -0.2F).calm(0.3F).edge(0, 0.2F).edgeSoft(0.14F).heat(0.72F), edge = Kaze.brush(TSUKI, 6, 0.5F, -0.12F).edge(0.02F, 0.2F).heat(1.6F).glow(0.14F);
        private Vec3 dir = new Vec3(0, 0, 1);
        private FxGround ground;

        Ren(JutsuProjectile e) {
            super(e);
            LoopSound.follow(e, "futon.ohougi.ren_loop", 1.6F, () -> !e.ending()).fade(2, 8);
        }

        @Override
        protected void update() {
            Vec3 v = e.getDeltaMovement();
            if (v.lengthSqr() > 1.0E-4) dir = v.normalize();
            if (ground == null) ground = c.ground(20);
            if (e.ending()) return;
            Vec3 at = e.position();
            for (int k = 0; k < 2; k++) {
                Vec3 p = at.subtract(dir.scale(c.rand(0, 4)));
                double y = ground.height(p.x, p.z);
                if (p.y - y > 2.6 || p.y - y < -1.5) continue;
                Vec3 q = new Vec3(p.x, y + 0.15, p.z), out = side(dir).scale(c.random.nextBoolean() ? 1 : -1).add(0, 0.6, 0).subtract(dir.scale(0.4));
                Kaze.dust(c, c.dustRamp(q), 0.95F).alpha(0.7F, Curve.HOLD_FADE).at(q).dir(out, 20).speed(0.2F, 0.42F).burst(2);
                c.emit("leaf_" + (1 + age % 4)).ramp(Kaze.leafy(c, q)).matte().at(q).dir(out, 30).speed(0.25F, 0.5F).drag(0.95F).gravity(0.02F).life(14, 26).size(0.06F, 0.10F).tumble().randomStart().burst(3);
                if (age % 2 == 0) c.debris(q, out, 26, 0.34F, 2, 0.16F);
            }
            haku(c, at.subtract(dir.scale(2)), dir.scale(-0.4).add(0, 0.4, 0), 70, 0.4F, 2);
            if (age % 4 == 0) FxScreen.shake(0.14F, 6, at, 11);
        }

        private static float wide(float s) {
            return 0.10F + 1.78F * (float) Math.pow(s, 0.82);
        }

        @Override
        public void render(FxDraw d, float partial) {
            float a = age + partial, gone = CoreCurve.smooth(e.fade(partial)), grow = CoreCurve.out(a / 6F), len = LONG * grow * (1 + 0.25F * gone), open = 1 + 1.3F * gone;
            Vec3 at = e.getPosition(partial).add(dir.scale(0.5));
            at(d, at, dir.scale(-1), side(dir));
            d.rotY(-a * 34);
            // 中の薄暗い芯。帯と逆へ流れる
            d.lathe(core.erode(0.30F + 0.7F * gone), 24, 9, (u, v, o) -> o.set(wide(v) * 0.62F * open * (1 + 0.10F * Mth.sin(u * 4 * Mth.TWO_PI + v * 9)), v * len, 1, 0.5F + 0.5F * v));
            for (int i = 0; i < 5; i++) {
                float base = i * Mth.TWO_PI / 5;
                for (int k = 0; k < 2; k++) {
                    boolean thin = k == 1;
                    d.cloth((thin ? edge : band).erode(gone), 44, thin ? 1 : 3, (u, v, o) -> {
                        // u=先→口。帯は先ほど細く巻き、口で大きくほどける
                        float s = thin ? u : Mth.clamp(u + (v - 0.5F) * 0.02F, 0, 1), an = base + 5.6F * (float) Math.pow(s, 0.72) + (thin ? 0.98F : v) * (0.92F - 0.18F * s) + (thin ? (v - 0.5F) * 0.10F : 0), m = Math.round(u * 44) % 2 == 0 ? 1 : -1, w = wide(s) * open * (1 + (thin ? 0.055F : 0.055F * m) + 0.16F * v);
                        o.set(Mth.sin(an) * w, s * len, Mth.cos(an) * w);
                        o.heat = thin ? 1 : 0.58F + 0.26F * m + 0.36F * v * v;
                        o.erode = Mth.clamp(0.55F * s * s * s + 0.30F * (1 - v) * (thin ? 0 : 1), 0, 1);
                    });
                }
            }
            // 口に乗って回る三つの月
            for (int i = 0; i < 3; i++) {
                float an = i * Mth.TWO_PI / 3 + 0.4F, s = 0.62F, w = wide(s) * open * 1.22F;
                d.push().move(Mth.sin(an) * w, s * len, Mth.cos(an) * w).rotY(an * Mth.RAD_TO_DEG).quad(moon(0.10F + 0.4F * i, 1).erode(gone), 0.42F, 0.42F).pop();
            }
        }
    }

    private static void burst(FxContext c) {
        Vec3 dir = c.dir.normalize(), at = c.pos, up = side(dir).cross(dir);
        FxStyle wind = kaze(9);
        // 円い大扇がばっと開いて弾ける
        c.draw(20, (d, t, age) -> {
            float k = CoreCurve.back((age + 0.8F) / 5F), burn = CoreCurve.smooth((age - 7) / 12F);
            for (int i = 0; i < 2; i++) {
                at(d, at.add(dir.scale(0.35 * i)), up, dir).rotZ(i * 9 + age * (i == 0 ? 3 : -4));
                sen(d, wind.erode(0), (0.55F + 0.5F * i) * k, (3.3F - 0.9F * i) * k * (1 + 0.12F * t), 360, 22 - 6 * i, 0.065F, 1, 0.05F + 0.95F * burn);
            }
            at(d, at, up, dir);
            crest(d, 0, 0, 0.85F * k, 1, burn, 0.55F);
        });
        c.draw(9, (d, t, age) -> d.warpRing(at, 4.4F, t, 0.22F, 1.2F * (1 - t)));
        shatter(c, at, dir, 1.7F);
        haku(c, at, dir, 90, 0.7F, 26);
        Vec3 g = new Vec3(at.x, c.ground(4).height(at.x, at.z), at.z);
        if (Math.abs(g.y - at.y) < 3) Kaze.dust(c, c.dustRamp(g), 1.3F).at(g.add(0, 0.3, 0)).ring(1.2F, 0.5F).outward().speed(0.18F, 0.4F).burst(14);
        c.light(8, 0xD6E4F4, 1.1F, 12);
        FxScreen.shake(0.34F, 8, at, 14);
    }

    // ------------------------------------------------------------ 颪

    private static void leap(FxContext c) {
        Vec3 at = c.pos;
        Kaze.parted(c, at, 1.9F, 30);
        Kaze.dust(c, c.dustRamp(at), 1).at(at.add(0, 0.2, 0)).ring(0.5F, 0.2F).outward().speed(0.2F, 0.36F).burst(12);
        FxScreen.shake(0.12F, 4, at, 8);
    }

    private static void oroshi(FxContext c) {
        int hit = Ohougi.TELEGRAPH;
        Vec3 at = c.pos, f = c.dir.multiply(1, 0, 1).normalize(), r = side(f);
        FxGround g = c.ground(16);
        float R = Ohougi.OROSHI_R;
        Stage.sky(at, 95, MAKIGUMO, 6, hit + 20, 60).glowAt(at.add(f.scale(12)).add(0, 46, 0));
        if (c.entity() instanceof LivingEntity e) {
            Stage.shine(() -> e.position().subtract(f.scale(4)).add(0, 4.5, 0), 13, 0xFFE6B4, 1.3F, 3, hit, 8);
            CutList l = CutList.of(e, JutsuRank.A);
            int lr = l.side(at, 2.4, 1.4, -7.5);
            // 一: 宙で弓なりに反る術者を足もとから煽る。背に渦巻く空、画面の半分が扇
            l.cut(10).from(l.me(1.5, 0.35, 2.5)).to(l.me(1.0, -0.35, 2.3)).look(l.me(0.1, 2.0, -0.2)).roll(-9, -3);
            // 二: 振り。正面へ寄り、扇の面が画面を横切る
            l.cut(3).from(l.me(0.3, 0.9, 3.1)).to(l.me(0.2, 0.7, 2.7)).look(l.me(0, 1.9, 0)).roll(6, 11).fov(0.05F, 0.12F);
            // 三: 相手の背中越し。天の大扇が倒れ込み、扇の波が地を滑って迫る
            l.cut(20).from(l.aim(at, lr * 1.5, 1.0, -5.2)).to(l.aim(at, lr * 3.4, 3.0, -10.5)).look(CutList.at(at.add(0, 2.9, 0))).lookTo(CutList.at(at.add(0, 0.9, 0))).fov(0.10F, 0).roll(4, 0).free();
            l.gaze(1, 8, () -> at.add(0, 5.5, 0), 0.55F).gaze(hit - 3, 4, () -> at.add(0, 0.5, 0), 0.85F, 0, 0.1F).gaze(hit + 8, 12, null, 0);
            l.out(9).play();
        }
        c.after(hit - 2, () -> { if (c.mine()) Stage.kage(SHU, () -> at.add(0, 3, 0)); });
        FxStyle wind = kaze(8), rim = Kaze.brush(TSUKI, 7, 0.6F, 0.02F).edge(0.02F, 0.10F).heat(1.6F).glow(0.14F);
        // 地に落ちる月影。満ち切った時に落ちてくる
        c.draw(hit + 2, (d, t, age) -> {
            float q = CoreCurve.clamp(age / hit), size = R * CoreCurve.back((age + 1) / 4F);
            d.decal(moon(q, 0.85F).glow(0.15F).erode(0.6F * CoreCurve.clamp(age - hit)), at.add(0, 0.05, 0), size, (float) (Mth.atan2(f.x, f.z) * Mth.RAD_TO_DEG), 2.5F);
        });
        // 天の大扇。手前の低みを要に立ち上がり、開き切って、蠅叩きのように真上から倒れ込む
        // 一人称では頭の後ろの高みを要にして、的を隠さず頭越しに倒れてくる
        boolean fp = c.mine() && c.entity() != null && FxAnchor.firstPerson(c.entity());
        Vec3 hinge = fp ? at.subtract(f.scale(10.5)).add(0, 5.5, 0) : at.subtract(f.scale(7.2)).add(0, 1.1, 0);
        float big = fp ? 14.5F : 11.5F, down = fp ? -24 : -3;
        FxStyle bone = Kaze.brush(TSUKI, 1, 0.5F, 0).edge(0, 0.10F).heat(0.34F).glow(0);
        c.draw(hit + 9, (d, t, age) -> {
            float wide = 152 * CoreCurve.back((age + 0.4F) / 6F), lift = age < hit - 2.2F ? Mth.lerp(CoreCurve.out(age / (hit - 2.2F)), 58, 112) : Mth.lerp(CoreCurve.in((age - hit + 2.2F) / 3.0F), 112, down), a = lift * Mth.DEG_TO_RAD, burn = CoreCurve.smooth((age - hit - 0.8F) / 4.5F), rise = CoreCurve.out((age + 1) / 5F);
            Vec3 up = f.scale(Mth.cos(a)).add(0, Mth.sin(a), 0), face = f.scale(Mth.sin(a)).add(0, -Mth.cos(a), 0);
            float len = big * (0.55F + 0.45F * rise);
            at(d, hinge, up, face);
            sen(d, wind.erode(0), len * 0.34F, len, wide, 14, 0.030F, 1, 0.10F + 0.35F * (1 - rise) + 0.9F * burn);
            sen(d, rim.erode(0), len * 0.965F, len * 1.015F, wide, 14, 0.030F, 1, burn);
            // 骨
            for (int i = 0; i <= 14; i++) {
                float deg = (i / 14F - 0.5F) * wide;
                d.push().rotZ(-deg).cloth(bone.erode(0.05F + 0.95F * burn), 1, 8, (u, v, o) -> {
                    o.set((u - 0.5F) * len * 0.018F * (1 + v), v * len * 0.40F, 0);
                    o.erode = 0.5F * (1 - v);
                }).pop();
            }
            for (int i = -1; i <= 1; i++) crest(d, len * 0.70F, i * wide * 0.33F, len * 0.115F, i < 0 ? 0.27F : i == 0 ? 0.55F : 1, burn, len * 0.05F);
        });
        c.after(hit, () -> land(c, at, f, r, g, R));
        c.after(hit - 3, () -> {
            for (int i = 0; i < 14; i++) c.emit("wind_streak").ramp(TSUKI).heat(1.3F).at(at.add(c.rand(-R, R) * 0.8, 9 + c.rand(0, 3), c.rand(-R, R) * 0.8)).dir(new Vec3(0, -1, 0), 3).speed(1.6F, 2.4F).drag(0.98F).life(4, 6).size(0.5F, 1.1F).alpha(0.9F, Curve.FADE).burst(1);
        });
    }

    private static void land(FxContext c, Vec3 at, Vec3 f, Vec3 r, FxGround g, float R) {
        FxRamp soil = c.dustRamp(at);
        FxStyle roll = Kaze.ring(soil, 9, -0.12F).lit(0.6F).glow(0).bloom(0), cold = Kaze.ring(KEMURI, 9, -0.10F);
        hashiri(c, at, f, g);
        // 巻き上がる土煙の輪と、その内側を転がる冷気
        c.draw(24, (d, t, age) -> {
            float k = CoreCurve.out(t);
            Kaze.torus(d.at(at.add(0, 0.5 + 0.7 * k, 0)), roll.erode(0.20F + 0.80F * CoreCurve.smooth((t - 0.20F) / 0.65F)), R * (0.65F + 0.45F * k), 0.35F + 0.40F * k, 48, 0.20F, age);
            Kaze.torus(d.at(at.add(0, 0.35 + 0.3 * k, 0)), cold.erode(0.30F + 0.70F * CoreCurve.smooth(t)), R * (0.40F + 0.45F * k), 0.30F + 0.35F * k, 40, 0.18F, age + 20);
        });
        Kaze.dust(c, soil, 1.3F).at(at.add(0, 0.4, 0)).ring(R * 0.6F, 0.6F).outward().speed(0.18F, 0.36F).burst(14);
        c.emit("smoke_billow").ramp(KEMURI).matte().soft(0.6F).at(at.add(0, 0.3, 0)).ring(R * 0.5F, 0.8F).outward().speed(0.08F, 0.18F).upward(8).drag(0.90F).life(30, 54).size(0.7F, 1.3F).sizeCurve(Curve.of(0, 0.4F, 0.3F, 1, 1, 1.4F)).erode(Curve.of(0, 0.15F, 0.4F, 0.35F, 1, 1)).alpha(0.7F, Curve.HOLD_FADE).rotation(-60, 60).burst(16);
        c.debris(at.add(0, 0.3, 0), Kaze.UP, 60, 0.62F, 26, 0.24F);
        haku(c, at.add(0, 1.2, 0), Kaze.UP, 85, 0.85F, 40);
        for (int i = 0; i < 24; i++) {
            float a = i * Mth.TWO_PI / 24;
            Vec3 o = new Vec3(Mth.sin(a), 0.16, Mth.cos(a));
            c.emit("wind_streak").ramp(TSUKI).heat(1.4F).glow(0.1F).at(at.add(o.scale(R * 0.8))).dir(o, 8).speed(0.7F, 1.1F).drag(0.88F).life(8, 12).size(0.5F, 1.0F).alpha(0.9F, Curve.FADE).burst(1);
        }
        c.draw(10, (d, t, age) -> d.warpRing(at.add(0, 0.8, 0), R * 2.1F, t, 0.20F, 1.7F * (1 - t)));
        c.light(R * 2.6F, 0xD8E6F6, 1.5F, 14);
        if (!c.mine()) FxScreen.impact(2, false);
        FxScreen.shake(0.75F, 13, at, 20);
        if (c.mine()) FxScreen.radialBlur(0.16F, 8);
    }

    /** 叩きつけた扇が、形のまま地を滑って前へ走る。骨は要へ集まり、先の縁は波頭になって起き上がる */
    private static void hashiri(FxContext c, Vec3 at, Vec3 f, FxGround g) {
        Vec3 r = side(f), piv = at.subtract(f.scale(Ohougi.RUN_BACK));
        float last = (Ohougi.RUN_REACH - Ohougi.RUN_FROM) / Ohougi.RUN_SPEED, half = Ohougi.RUN_WIDE * Mth.DEG_TO_RAD;
        FxStyle wind = kaze(7), rim = Kaze.brush(TSUKI, 7, 0.6F, 0.02F).edge(0.02F, 0.10F).heat(1.55F).glow(0.16F), kin = Kaze.brush(HAKU, 7, 0.5F, 0.02F).edge(0.02F, 0.14F).heat(1.1F).glow(0.06F), bone = Kaze.brush(TSUKI, 1, 0.5F, 0).edge(0.04F, 0.10F).heat(0.34F).glow(0);
        int pl = 14;
        c.draw(Math.round(last) + 10, (d, t, age) -> {
            float front = Math.min(Ohougi.RUN_REACH, Ohougi.RUN_FROM + Ohougi.RUN_SPEED * (age + 0.4F)) + 1.0F * CoreCurve.out((age - last) / 6), back = front * 0.26F, burn = CoreCurve.smooth((age - last + 1) / 9F), tall = 2.7F * CoreCurve.back((age + 0.6F) / 3.5F) * (1 - 0.55F * CoreCurve.smooth((age - last) / 7F));
            for (int k = 0; k < 3; k++) {
                float v0 = k == 0 ? 0 : k == 1 ? 0.965F : 0.86F, v1 = k == 0 ? 1 : k == 1 ? 1.03F : 0.90F, off = k == 0 ? 0 : 0.05F;
                d.at(piv).cloth((k == 0 ? wind : k == 1 ? rim : kin).erode(0), pl * 2, k == 0 ? 11 : 2, (u, vv, o) -> {
                    float v = Mth.lerp(vv, v0, v1), a = (u * 2 - 1) * half, m = Math.round(u * pl * 2) % 2 == 0 ? 1 : -1, w = CoreCurve.smooth((v - 0.52F) / 0.44F), q = Mth.lerp(v, back, front) * (1 + 0.02F * m * v) - 0.55F * tall * 0.30F * Mth.sin(w * Mth.PI) + off, x = Mth.sin(a) * q, z = Mth.cos(a) * q;
                    double px = piv.x + r.x * x + f.x * z, pz = piv.z + r.z * x + f.z * z;
                    float side = 1 - Mth.clamp((1 - Math.abs(u * 2 - 1)) * 5, 0, 1), y = (float) Mth.clamp(g.height(px, pz) - piv.y, -4, 4) + 0.10F + (0.5F + 0.5F * m) * 0.30F * (0.3F + v) + tall * w * (1 - 0.45F * side) + off;
                    o.set((float) (px - piv.x), y, (float) (pz - piv.z));
                    // 山は月白、谷は藍。起き上がる面の中ほどを沈めて、縁だけを冴えさせる
                    o.heat = 0.60F + 0.30F * m - 0.16F * Mth.sin(w * Mth.PI) + 0.50F * w * w * w;
                    o.erode = Mth.clamp(burn * (1.15F - 0.15F * v) + 0.40F * (1 - v) * (1 - v) + 0.34F * side, 0, 1);
                });
            }
            for (int i = 0; i <= pl; i++) {
                float a = (i / (float) pl * 2 - 1) * half * 0.98F, sa = Mth.sin(a), ca = Mth.cos(a);
                d.at(piv).cloth(bone.erode(0.05F + 0.95F * burn), 1, 8, (u, v, o) -> {
                    float q = Mth.lerp(v, 0.4F + 0.05F * front, front * 0.60F), s = (u - 0.5F) * (0.10F + 0.016F * front), x = sa * q + ca * s, z = ca * q - sa * s;
                    double px = piv.x + r.x * x + f.x * z, pz = piv.z + r.z * x + f.z * z;
                    o.set((float) (px - piv.x), (float) Mth.clamp(g.height(px, pz) - piv.y, -4, 4) + 0.34F, (float) (pz - piv.z));
                    o.erode = 0.35F * (1 - v);
                });
            }
            // 波頭に乗る三つの月
            for (int i = -1; i <= 1; i++) {
                float a = i * half * 0.62F, q = front - 0.55F;
                Vec3 out = f.scale(Mth.cos(a)).add(r.scale(Mth.sin(a))), p = piv.add(out.scale(q));
                float size = 0.30F * tall;
                for (int k = -1; k <= 1; k += 2) at(d, new Vec3(p.x, g.height(p.x, p.z) + tall * 0.62F, p.z).add(out.scale(k * 0.45)), Kaze.UP, out).quad(moon(i < 0 ? 0.27F : i == 0 ? 0.99F : 0.55F, 1).erode(burn), size, size);
            }
        });
        c.every(Math.round(last) + 1, i -> {
            float front = Ohougi.RUN_FROM + Ohougi.RUN_SPEED * i;
            for (int k = 0; k < 4; k++) {
                float a = c.rand(-half, half);
                Vec3 out = f.scale(Mth.cos(a)).add(r.scale(Mth.sin(a))), p = piv.add(out.scale(front - 0.4));
                Vec3 q = new Vec3(p.x, g.height(p.x, p.z) + 0.25, p.z);
                Kaze.dust(c, c.dustRamp(q), 1.2F).alpha(0.7F, Curve.HOLD_FADE).at(q).dir(out.add(0, 0.35, 0), 16).speed(0.35F, 0.7F).burst(1);
                c.emit("leaf_" + (1 + i % 4)).ramp(Kaze.leafy(c, q)).matte().at(q).dir(out.add(0, 0.7, 0), 24).speed(0.4F, 0.9F).drag(0.95F).gravity(0.014F).life(20, 38).size(0.06F, 0.11F).tumble().randomStart().burst(3);
                if (k == 0) c.debris(q, out.add(0, 0.6, 0), 0.5F, 0.45F, 2, 0.17F);
            }
            haku(c, piv.add(f.scale(front - 1)).add(r.scale(c.rand(-0.6F, 0.6F) * front)).add(0, 1.6, 0), f, 40, 0.6F, 4);
            if (i % 2 == 0) FxScreen.shake(0.30F, 5, piv.add(f.scale(front)), 14);
        });
        Kaze.nabiki(c, piv, f, Ohougi.RUN_WIDE, 1.6F, Ohougi.RUN_REACH, Ohougi.RUN_SPEED, Ohougi.RUN_FROM, 74);
    }

    // ------------------------------------------------------------ 煽り・盾

    private static void aori(FxContext c) {
        Vec3 at = c.pos;
        FxStyle wind = kaze(10);
        FxGround g = c.ground(5);
        c.draw(15, (d, t, age) -> {
            float k = CoreCurve.out((age + 0.6F) / 7F), burn = CoreCurve.smooth((age - 4) / 11F);
            d.at(at).cloth(wind.erode(0), 44, 4, (u, v, o) -> {
                // 円い扇の縁が起き上がり、体を押し上げる器になる
                float a = u * Mth.TWO_PI, m = Math.round(u * 44) % 2 == 0 ? 1 : -1, q = (0.7F + 2.6F * v) * k * (1 + 0.03F * m);
                o.set(Mth.sin(a) * q, 0.12F + 1.7F * v * v * k + 0.10F * m * v, Mth.cos(a) * q);
                o.heat = 0.62F + 0.28F * m + 0.45F * v * v;
                o.erode = Mth.clamp(burn + 0.35F * (1 - v), 0, 1);
            });
        });
        Kaze.parted(c, at, 3.2F, 36);
        Kaze.dust(c, c.dustRamp(at), 1.1F).at(at.add(0, 0.3, 0)).ring(1, 0.3F).outward().speed(0.22F, 0.42F).burst(16);
        c.emit("wind_streak").ramp(TSUKI).heat(1.3F).at(at.add(0, 0.8, 0)).ring(0.8F, 0.4F).dir(Kaze.UP, 12).speed(0.6F, 1.2F).drag(0.92F).life(8, 13).size(0.4F, 0.9F).alpha(0.9F, Curve.FADE).burst(12);
        haku(c, at.add(0, 0.8, 0), Kaze.UP, 40, 0.8F, 14);
        c.draw(8, (d, t, age) -> d.warpRing(at.add(0, 1 + 3 * t, 0), 3, t, 0.24F, 1.0F * (1 - t)));
        FxScreen.shake(0.22F, 6, at, 10);
    }

    private static void guard(FxContext c) {
        Vec3 dir = c.dir.normalize(), at = c.pos;
        FxStyle wind = kaze(6);
        c.draw(11, (d, t, age) -> {
            float k = CoreCurve.back((age + 0.8F) / 3.5F) * c.scale;
            at(d, at, side(dir).cross(dir), dir).rotZ(age * 5);
            sen(d, wind.erode(0), 0.30F * k, 1.25F * k, 360, 14, 0.07F, 1, 0.05F + 0.95F * CoreCurve.smooth((age - 3) / 8F));
        });
        haku(c, at, dir, 60, 0.4F, 8);
        FxScreen.shake(0.10F, 4, at, 6);
    }
}
