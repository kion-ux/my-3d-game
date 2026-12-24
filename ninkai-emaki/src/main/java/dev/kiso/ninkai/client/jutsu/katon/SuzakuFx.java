package dev.kiso.ninkai.client.jutsu.katon;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.pack.katon.Suzaku;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 火遁・朱雀天翔の見た目。
 * 題: 四神図の朱雀。日輪を背に翼を張る、南の空の神鳥。
 * 流れ: 術者の背で身を縮めた鳥が翼をはじき開く(8) → らせんに昇りながら翼長25ブロックへ育つ → 術者の頭上を渡る(27) → 獲物の向こうの空で向き直り、日輪を背に翼を張る(38) → 日輪が胸へ吸い込まれ、翼を畳んで落ちる(43→48) → 影絵2こま、十字に走る炎の翼と火柱、その中から朱雀がもう一度立って羽になって散る → 羽が降り、術者を癒やす。
 * 見せ場: 日輪を背に、画面いっぱいに翼を張ってこちらを見下ろす1枚。
 */
final class SuzakuFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** 朱雀の朱: 赤紫の影 → 緋 → 朱 → 山吹 → 金 */
    static final FxRamp SHU = FxRamp.stops(0F, 0x1A0210, 0.15F, 0x560818, 0.32F, 0xA8101E, 0.49F, 0xE4321A, 0.64F, 0xFF6626, 0.80F, 0xFFB43C, 0.92F, 0xFFE58C, 1F, 0xFFFCEC);
    private static final FxRamp HONOO = FxRamp.stops(0F, 0x24040E, 0.20F, 0x84101A, 0.40F, 0xE0341A, 0.60F, 0xFF7A26, 0.80F, 0xFFC650, 1F, 0xFFF8DA);
    private static final FxRamp KIN = FxRamp.stops(0F, 0x8A2A0A, 0.35F, 0xE07A1A, 0.65F, 0xFFC040, 0.88F, 0xFFE99A, 1F, 0xFFFDF0);
    private static final FxRamp SMOKE = FxRamp.stops(0F, 0x0C0608, 0.32F, 0x26171B, 0.56F, 0x503836, 0.72F, 0x86594C, 0.84F, 0xCC6032, 1F, 0xFFB866);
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
        private static final int KEEP = 11;
        private static final String[] TAILS = {"tail_1", "tail_2", "tail_3", "tail_4", "tail_5"};
        private final FxModel bird = new FxModel("jutsu/suzaku").play("unfold", 1.75F).wind(0.5F);
        private final FxStyle skin = plumage(bird), plume = Homura.fire(HONOO, 1.1F, 0.6F, 0.06F).calm(0.62F).glow(0.12F).bloom(0.4F).edge(0.05F, 0), streamer = Homura.fire(HONOO, 1.4F, 1F, -0.10F).calm(0.3F).glow(0.25F).bloom(0.5F).edge(0.06F, 0.30F),
            wisp = FxStyle.strip().ramp(KIN).heat(0.9F).glow(0.8F).bloom(0.5F).soft(0), eye = FxStyle.glow().ramp(KIN).heat(1.1F).glow(1).bloom(0.8F).soft(0),
            sun = FxStyle.tile("flame", "noise").uvA(5, 1.2F).scrollA(0.01F, 0.02F).uvB(7, 2).scrollB(-0.012F, 0.03F).warp(0.35F).calm(0.82F).ramp(KIN).glow(0.10F).bloom(0.35F).edgeSoft(0.05F), ray = Homura.fire(KIN, 1.2F, 0.6F, 0.05F).calm(0.7F).glow(0.12F).bloom(0.35F).edge(0.05F, 0), rim = FxStyle.brushRing(0.90F, 0.07F).ramp(SHU).heat(0.8F).glow(0).bloom(0.2F).soft(0);
        private final Vec3[][] tail = new Vec3[7][KEEP];
        private final FxPath path = new FxPath();
        private final float[] when = {0, 8, 11.5F, 15, 18.5F, 22.5F, Suzaku.PASS, 32, Suzaku.APEX, Suzaku.DIVE};
        private final Vec3[] keys = new Vec3[when.length];
        private Vec3 o, f, r, facing, at = Vec3.ZERO, was;
        private float room = 1, bank, size = 0.3F;
        private int count, endAge = -1;

        Bird(JutsuZone e) {
            super(e);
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
            keys[2] = rel(0.6 * w, 4.0 * w, 1.6 + 4.6 * room);
            keys[3] = rel(4.6 * w, -0.6 * w, 1.6 + 7.6 * room);
            keys[4] = rel(0, -6.2 * w, 1.6 + 10.4 * room);
            keys[5] = rel(-8.6 * w, -1.5 * w, 1.6 + 10.0 * room);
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
            if (age == Suzaku.APEX - 5) bird.play("spread");
            if (age == Suzaku.DIVE) bird.play("dive");
            if (age == 5) burstOut();
            for (int k = 0; k < 7; k++) {
                Vec3 p = bird.at(k < 5 ? TAILS[k] : k == 5 ? "tip_r" : "tip_l");
                if (p == null) return;
                System.arraycopy(tail[k], 0, tail[k], 1, KEEP - 1);
                tail[k][0] = p;
            }
            count = Math.min(KEEP, count + 1);
            boolean gather = age >= Suzaku.DIVE - 5;
            // 翼と尾から羽がこぼれ、落ちながら燃え尽きる
            Vec3 a = bird.at(age % 2 == 0 ? "tip_r" : "tip_l"), b = bird.at("chest");
            if (!gather) c.emit("feather").ramp(SHU).glow(0.2F).bloom(0.4F).at(a.lerp(b, c.rand(0, 0.9F))).sphere(0.4F * size).speed(0.02F, 0.08F).gravity(0.007F).drag(0.95F).turbulence(0.012F, 0.5F).life(26, 50).size(0.10F + 0.07F * size, 0.16F + 0.13F * size).sizeCurve(Curve.of(0, 0.7F, 0.15F, 1, 0.7F, 0.9F, 1, 0))
                .heat(Curve.of(0, 1.2F, 0.5F, 0.85F, 1, 0.3F)).playSpeed().randomStart().spin(-7, 7).burst(age > 9 ? 2 : 1);
            c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.8F).at(tail[age % 5][0]).sphere(0.5F * size).speed(0.02F, 0.12F).gravity(0.008F).drag(0.95F).turbulence(0.02F, 0.6F).life(14, 34).size(0.02F, 0.055F).sizeCurve(Curve.SHRINK).streak(0.9F).burst(4);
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
            if (now >= Suzaku.HIT || now < 0) return;
            Vec3 next = where(now + 0.5F, partial), prev = where(Math.max(0, now - 0.5F), partial), v = next.subtract(prev);
            at = where(now, partial);
            float full = 3.1F * (float) Math.pow(room, 0.75);
            size = now < 9 ? Mth.lerp(CoreCurve.back((now - 1) / 8F), 0.30F, 1.0F) : Mth.lerp(CoreCurve.smooth((now - 9) / 13F), 1.0F, full);
            boolean hover = now >= Suzaku.APEX - 4 && now < Suzaku.DIVE;
            Vec3 want = now < 9 ? f : hover ? f.scale(-1).add(0, -0.10, 0) : now >= Suzaku.DIVE ? e.at(partial).subtract(keys[9]) : v;
            float step = was == null ? 1 : 0.35F;
            was = at;
            if (want.lengthSqr() > 1e-5) {
                want = want.normalize();
                // 真後ろへ向き直る時は横を通って回る
                if (facing.dot(want) < -0.6) want = want.add(r.scale(1.2)).normalize();
                Vec3 turn = facing.lerp(want, step).normalize();
                float side = (float) turn.cross(facing).y;
                bank = Mth.lerp(0.2F, bank, Mth.clamp(side * (hover ? 0 : 420), -62, 62));
                facing = turn;
            }
            float gone = endAge < 0 ? 0 : CoreCurve.clamp((now - endAge + 1) / 9F), dive = CoreCurve.clamp((now - Suzaku.DIVE) / 4F), hot = 0.96F + 0.5F * dive + 0.35F * (1 - CoreCurve.smooth(now / 12F));
            sunDisc(d, now);
            bird.draw(d.at(at).face(facing).rotZ(bank), size, skin.heat(hot).erode(gone));
            Vec3 back = facing.scale(-1);
            fringe(d, bird, plume, hover ? UP.scale(-0.8).add(back.scale(0.5)).normalize() : back, size, d.time(), gone, 1.0F + 0.25F * dive);
            // 五本の尾羽が引く炎の帯と、翼の先の金の筋
            for (int k = 0; k < 7; k++) {
                Vec3 p = bird.at(k < 5 ? TAILS[k] : k == 5 ? "tip_r" : "tip_l");
                if (p != null) ribbon(d, k < 5 ? streamer.erode(gone) : wisp.alpha(1 - gone), tail[k], p, (k < 5 ? 0.34F : 0.07F) * size, d.time() + k * 2.3F, k < 5 ? 0.30F * size : 0);
            }
            Vec3 m = bird.at("mouth");
            if (m != null) d.billboard(eye.alpha(0.5F * (1 - gone)), m, 0.14F * size, 0);
            d.light(at, 8 + 6 * size, 0xFF6A2A, (1.6F + 1.2F * dive) * (1 - gone));
            double y = Targets.groundY(c.level, at.x, at.y, at.z, 0, 14);
            if (!Double.isNaN(y)) d.light(new Vec3(at.x, y + 1.5, at.z), 11, 0xFF7A38, 1.3F * (1 - gone));
            if (dive > 0) d.warpHeat(at.subtract(facing.scale(2.5F * size)), 1.6F * size, 0.4F);
        }

        /** 翼を張る朱雀の背に昇る日輪。撃つ直前に胸へ吸い込まれる */
        private void sunDisc(FxDraw d, float now) {
            float in = CoreCurve.back((now - (Suzaku.APEX - 3)) / 4F), out = CoreCurve.in((now - (Suzaku.DIVE - 3)) / 3F), k = in * (1 - out);
            if (now < Suzaku.APEX - 3 || k <= 0.02F) return;
            float R = 1.75F * size * k;
            Vec3 p = at.add(f.scale(1.3F * size * (1 - out))).add(0, 0.5F * size, 0);
            d.at(p).face(f.scale(-1)).rotZ(now * 2.2F);
            for (int i = 0; i < 16; i++) d.push().rotZ(i * 22.5F).move(0, R * 0.96F, 0).rotX(-90).petal(ray.heat((i & 1) == 0 ? 0.95F : 0.75F), R * ((i & 1) == 0 ? 0.62F : 0.38F), R * 0.26F, 0, 0, 0.2F, 0.3F, 0.02F).pop();
            d.at(p).face(f.scale(-1)).rotX(90).lathe(sun.heat(0.86F), 40, 5, (u, v, q) -> q.set(R * v, 0.10F * R * (1 - v * v), 1, 1.12F - 0.42F * v));
            d.at(p.subtract(f.scale(0.12F * R))).face(f.scale(-1)).quad(rim, R * 1.13F, R * 1.13F);
        }

        private void ribbon(FxDraw d, FxStyle s, Vec3[] h, Vec3 now, float w, float t, float sway) {
            path.clear();
            for (int i = count - 1; i >= 1; i--) {
                float k = i / (float) (KEEP - 1), z = sway * k * 2.2F;
                path.add(h[i].x + Mth.sin(t * 0.5F + i * 0.9F) * z, h[i].y - 0.02 * i + Mth.cos(t * 0.4F + i * 0.8F) * z, h[i].z + Mth.sin(t * 0.45F + i * 1.1F) * z, w * (float) Math.pow(1 - k, 0.9) * Math.min(1, 0.55F + i * 0.25F), 1 - 0.8F * k * k);
            }
            path.add(now.x, now.y, now.z, w * 0.4F, 1);
            if (path.size() > 1) d.ribbon(s, path);
        }
    }

    // ------------------------------------------------------------ 落ちる: 十字に走る炎の翼

    private static void fall(FxContext c) {
        float hs = Math.max(0.35F, c.scale), z = c.rand(0, 360);
        Vec3 o = c.pos, f = c.dir.multiply(1, 0, 1).normalize(), r = new Vec3(-f.z, 0, f.x), mid = o.add(0, 2.4, 0);
        Vec3[] ways = {r, r.scale(-1), f, f.scale(-1)};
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
                Vec3 w = ways[k], s = new Vec3(-w.z, 0, w.x);
                float len = Suzaku.ARM * run, tall = (k < 2 ? 4.4F : 3.2F) * (0.5F + 0.5F * hs) * (1 - 0.45F * t);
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
                    Vec3 p = o.add(w.scale(q * Suzaku.ARM));
                    float l = (k < 2 ? 5.4F : 3.6F) * (0.5F + 0.5F * hs) * (1 - 0.62F * q) * born;
                    // 翼の羽: 先へ行くほど外へ寝る
                    d.at(new Vec3(p.x, g.height(p.x, p.z) + 0.1, p.z)).face(w).petal(quill.heat(1.12F - 0.40F * t), l, l * 0.30F, 74 - 36 * q + 3 * Mth.sin(age * 0.5F + i), -18 - 34 * t, 0.35F, 0.55F, CoreCurve.smooth((t - 0.30F - 0.10F * (1 - q)) / 0.55F));
                }
            }
        });
        // 火柱
        FxStyle column = Homura.fire(HONOO, 4, 2.4F, -0.09F).calm(0.45F).glow(0.15F), core = Homura.fire(KIN, 3, 1.8F, -0.12F).calm(0.4F).glow(0.35F).bloom(0.6F), curl = Homura.fire(HONOO, 1.2F, 0.6F, 0.05F).calm(0.6F).edge(0.05F, 0);
        c.draw(1, 36, (d, t, age) -> {
            float rise = 17F * hs * CoreCurve.out(age / 7F), gone = CoreCurve.smooth((t - 0.36F) / 0.64F);
            Homura.body(d.at(o), column.heat(1.15F - 0.4F * t).erode(0.12F + 0.88F * gone), 20, 16, 2.3F * (1 + 0.3F * t), rise, age, z, 1.4F, 1.3F, 0.5F, 0.5F);
            Homura.body(d.at(o), core.heat(1.15F - 0.5F * t).erode(0.16F + 0.86F * gone), 14, 12, 1.25F, rise * 0.72F, age * 1.3F, z + 2, -1.6F, 1.3F, 0.7F, 0.6F);
            Homura.curls(d.at(o).rotY(age * 7), curl.heat(1.1F - 0.4F * t), 12, 2.3F, rise, age, 0.04F, 3.0F * hs, gone);
        });
        // 火柱の中から朱雀がもう一度立ち、羽になって崩れる
        FxModel bird = new FxModel("jutsu/suzaku").play("spread");
        FxStyle skin = plumage(bird), plume = Homura.fire(HONOO, 1.1F, 0.6F, 0.06F).calm(0.62F).glow(0.12F).bloom(0.4F).edge(0.05F, 0);
        c.draw(2, 34, (d, t, age) -> {
            float k = CoreCurve.back(age / 6F), gone = CoreCurve.smooth((t - 0.45F) / 0.55F), s = 3.0F * hs * (0.35F + 0.65F * k);
            Vec3 p = o.add(0, (1.5F + 4.6F * CoreCurve.out(age / 9F) + 1.6F * t) * hs + 0.6F, 0);
            bird.draw(d.at(p).face(f.scale(-1)), s, skin.heat(1.55F - 0.65F * CoreCurve.smooth(age / 10F)).erode(gone));
            fringe(d, bird, plume, new Vec3(0, -1, 0).add(f.scale(0.4)).normalize(), s, age, Math.min(1, gone * 1.3F), 1.05F);
        });
        // 白 → 金 → 橙 → 赤 → 黒煙
        FxRamp blast = FxRamp.stops(0F, 0x120709, 0.24F, 0x3C0A12, 0.44F, 0xB01A18, 0.62F, 0xF4581E, 0.82F, 0xFFC24E, 1F, 0xFFF9DE);
        c.emit("blast_round").ramp(blast).glow(0.15F).bloom(0.35F).lit(0.35F).soft(1F).at(o.add(0, 0.8, 0)).ring(1.8F, 0.6F).outward().speed(0.24F, 0.52F).lift(0.05F).drag(0.84F).gravity(-0.004F).life(16, 30).size(1.1F, 2.4F).sizeCurve(Curve.of(0, 0.4F, 0.22F, 1, 1, 1.25F)).rotation(-70, 70).after(1).burst(8);
        Curve cool = Curve.of(0, 1.35F, 0.16F, 0.95F, 0.36F, 0.70F, 1, 0.55F), tear = Curve.of(0, 0.05F, 0.5F, 0.12F, 1, 1), puff = Curve.of(0, 0.4F, 0.25F, 0.9F, 1, 1.45F);
        for (int i = 0; i < 3; i++) c.emit("smoke_billow").ramp(SMOKE).glow(0.04F).bloom(0.1F).lit(0.8F).soft(1).at(o.add(0, (3 + i * 4.0) * hs, 0)).sphere(1.4F).upward(30).speed(0.07F, 0.18F).drag(0.94F).gravity(-0.003F).turbulence(0.004F, 0.3F).life(54, 92).size(1.4F, 3.0F).sizeCurve(puff).heat(cool).erode(tear).alpha(0.85F, Curve.HOLD_FADE).rotation(-40, 40).after(16 + i * 3).burst(2);
        FxStyle dust = FxStyle.tile("smoke", "noise").uvA(18, 1).uvB(13, 1).scrollA(0, -0.02F).ramp(c.dustRamp(o)).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.5F), ring = Homura.fire(HONOO, 22, 0.8F, 0.05F).edge(0, 0.45F).glow(0.25F).bloom(0.5F);
        for (int k = 0; k < 2; k++) {
            float big = k == 0 ? 12F : 8F;
            c.draw(k * 5, 18, (d, t, age) -> {
                float R = 1.5F + big * CoreCurve.out(t);
                d.groundRing(dust.erode(0.22F + 0.78F * t).alpha(0.8F), o, R * 0.72F, R * 1.05F, 1.3F * (1 - t) + 0.15F, g);
                if (t < 0.85F) d.groundRing(ring.heat(1.2F - 0.4F * t).erode(0.10F + 1.05F * t), o, R * 0.86F, R, 1.4F * (1 - t), g);
            });
        }
        // 十字の焼け跡
        c.decal(CHAR, o, 5.6F, 0, 460);
        c.decal(FxStyle.tile("crack", "noise").uvA(2F, 2F).ramp(HONOO).heat(0.95F).glow(0.9F).bloom(0.8F).erode(0.08F), o, 5.2F, z, 140);
        for (Vec3 w : ways) for (int i = 1; i <= 5; i++) {
            Vec3 p = o.add(w.scale(1.5 + i * 1.8));
            Vec3 q = new Vec3(p.x, g.height(p.x, p.z) + 0.05, p.z);
            c.decal(CHAR, q, 1.9F - 0.18F * i, 0, 460);
            c.decal(FxStyle.glow().ramp(HONOO).heat(0.75F).glow(0.3F).bloom(0.4F).alpha(0.8F), q, 1.5F - 0.15F * i, 0, 70);
        }
        c.debris(o.add(0, 0.4, 0), UP, 60, 0.8F, 36, 0.38F);
        // 羽の雨
        c.emit("feather").ramp(SHU).glow(0.25F).bloom(0.45F).at(mid.add(0, 2, 0)).sphere(2.5F).upward(75).speed(0.4F, 1.1F).drag(0.88F).gravity(0.009F).turbulence(0.012F, 0.4F).life(60, 120).size(0.26F, 0.62F).sizeCurve(Curve.of(0, 0.6F, 0.1F, 1, 0.75F, 0.9F, 1, 0)).heat(Curve.of(0, 1.3F, 0.4F, 0.9F, 0.8F, 0.6F, 1, 0.25F)).erode(Curve.of(0, 0, 0.7F, 0.05F, 1, 0.9F)).playSpeed().randomStart().spin(-6, 6).core().after(3).burst(54);
        c.emit("feather").ramp(SHU).glow(0.25F).bloom(0.45F).at(mid.add(0, 7 * hs, 0)).box(9 * hs, 2, 3).speed(0.02F, 0.10F).drag(0.95F).gravity(0.008F).turbulence(0.012F, 0.4F).life(60, 110).size(0.22F, 0.5F).sizeCurve(Curve.of(0, 0.2F, 0.1F, 1, 0.75F, 0.9F, 1, 0)).heat(Curve.of(0, 1.2F, 0.5F, 0.8F, 1, 0.25F)).playSpeed().randomStart().spin(-6, 6).after(20).rate(3, 12);
        c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(1.0F).at(mid).sphere(1.5F).upward(80).speed(0.5F, 1.4F).gravity(0.030F).drag(0.965F).bounce(0.35F).life(24, 56).size(0.04F, 0.10F).sizeCurve(Curve.of(0, 1, 0.7F, 0.8F, 1, 0)).streak(1.1F).core().burst(50);
        c.draw(11, (d, t, age) -> d.warpRing(mid, 16, t, 0.2F, 1.5F * (1 - t)));
        c.draw(64, (d, t, age) -> d.light(mid.add(0, 2, 0), 30, 0xFF6E30, (age < 4 ? 4F : 3.2F * (1 - t) * (1 - t)) * (0.9F + 0.1F * Mth.sin(age * 2.3F))));
        float near = FxScreen.near(o, 48);
        if (near > 0.15F) {
            FxScreen.impact(2, false);
            FxScreen.mode(FxScreen.Grade.SUNSET, 2, 18, 50).power = 0.55F * near;
        }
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
