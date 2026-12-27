package dev.kiso.ninkai.client.jutsu.yoton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 題: 煮えた水飴。口から引いた熔岩の糸が、伸びて、垂れて、ぷつりと切れる。
 * 流れ: 腹が煮える(0〜4) → ぺっ(4)・ぺっ(11)・どろり(20) → 玉は震えながら重く弧を描き、殻が一枚ずつ剥がれる → べちゃりと潰れて七本指の溜まりになる → 泡が膨れて割れ、縁から黒く冷える。
 * 見せ場: 三つの玉が高さ違いで宙に並び、最後の太い糸だけがまだ口とつながっている1枚。
 */
final class YougandanFx {
    private YougandanFx() {}

    static void register() {
        FxRegistry.register("yoton/yougandan/kuchi", YougandanFx::kuchi);
        FxRegistry.register("yoton/yougandan/haku", YougandanFx::haku);
        FxRegistry.register("yoton/yougandan/chakudan", YougandanFx::chakudan);
        FxRegistry.register("yoton/yougandan/haneru", YougandanFx::haneru);
        FxRegistry.registerEntity("yoton/yougandan/tama", (JutsuProjectile e) -> new Tama(e));
        FxRegistry.registerEntity("yoton/yougandan/damari", (JutsuZone e) -> new Damari(e));
    }

    /** 糸の素材。太さで見せるので縁はほとんど崩さない */
    private static FxStyle ito() {
        return FxStyle.tile("you_nagare", "noise").uvA(0.8F, 1).uvB(1, 1).scrollA(-0.02F, 0).warp(0.08F).calm(0.25F).ramp(Yougan.MITSU).glow(0.35F).bloom(0.7F).lit(0).soft(0).edge(0.02F, 0.08F).edgeSoft(0.04F);
    }

    /** 口の世界の場所。一人称では目の少し下、画面の下寄りに出る */
    private static Vec3 mouth(Entity e, FxAnchor a, FxPose p, float partial) {
        if (FxAnchor.firstPerson(e)) return e.getEyePosition(partial).add(e.getViewVector(partial).scale(0.55)).add(0, -0.34, 0);
        return a.resolve(partial, p) ? p.pos() : e.getEyePosition(partial);
    }

    // ------------------------------------------------------------ 術者の口

    private static void kuchi(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        boolean fp = FxAnchor.firstPerson(e);
        FxAnchor a = c.bone("mouth");
        FxPose p = new FxPose();
        FxStyle s = ito(), glow = FxStyle.glow().ramp(Yougan.HINOKO).heat(0.7F).bloom(0.5F).soft(0);
        FxPath path = new FxPath();
        c.draw(46, (d, t, age) -> {
            if (!e.isAlive()) return;
            Vec3 m = mouth(e, a, p, d.partial());
            // 喉の奥の火。吐くたびに明るくなり、息の間は暗い
            float hot = 0.35F * CoreCurve.smooth(age / 3);
            for (int k : new int[] {4, 11, 20}) hot = Math.max(hot, CoreCurve.clamp(1 - Math.abs(age - k) / 5F));
            hot *= 1 - CoreCurve.smooth((age - 30) / 6);
            if (!fp && hot > 0.02F) d.billboard(glow.alpha(0.55F * hot), m, 0.30F + 0.12F * hot, 0);
            d.light(m, 5, Yougan.GLOW, 1.5F * hot);
            // 吐き終えた口の端から垂れる一本。33 で拭われる
            if (fp || age < 22 || age > 34) return;
            float k = CoreCurve.smooth((age - 22) / 9), len = 0.10F + 0.62F * k * k;
            path.clear();
            for (int i = 0; i <= 6; i++) {
                float u = i / 6F;
                path.add(m.x, m.y - 0.02 - len * u, m.z, 0.022F * (1 - 0.6F * Mth.sin(u * 3.0F)) + (u > 0.8F ? 0.026F : 0), 1);
            }
            d.ribbon(s.heat(1.35F - 0.3F * k), path);
        });
        // 吸う間、足元の塵と火の粉が腹へ寄る
        if (!fp) c.emit(Yougan.spark()).at(FxAnchor.body(e, 0.55F)).ring(1.3F, 0.4F).inward().lift(0.04F).speed(0.14F, 0.22F).life(6, 9).size(0.02F, 0.045F).streak(1.6F).burst(12);
        // 拭ったあとの、煙の混じった長い息
        c.after(36, () -> {
            if (!e.isAlive()) return;
            Vec3 m = mouth(e, a, p, 1), f = e.getViewVector(1);
            c.emit("smoke_steam").ramp(Yougan.KEMURI).matte().soft(0.3F).at(m.add(f.scale(fp ? 0.6 : 0.15))).dir(f.add(0, -0.1, 0), 9).speed(0.05F, 0.14F).drag(0.92F).life(20, 32).size(0.10F, 0.20F).sizeCurve(Curve.of(0, 0.4F, 1, 2.6F)).alpha(fp ? 0.30F : 0.6F, Curve.BELL).rotation(-20, 20).burst(fp ? 4 : 7);
        });
    }

    /** 吐く瞬間: 口から飛沫の扇と、押し出された熱い息 */
    private static void haku(FxContext c) {
        float big = c.scale;
        boolean last = c.param(0, 0) > 1.5F;
        Vec3 m = c.pos, f = c.dir;
        c.emit("lava_blob").ramp(Yougan.MITSU).glow(0.35F).bloom(0.7F).lit(0).at(m.add(f.scale(0.35))).dir(f, last ? 30 : 22).speed(0.22F, 0.55F).gravity(0.055F).life(10, 20).size(0.035F, 0.05F + 0.09F * big).sizeCurve(Curve.SHRINK).playSpeed().randomStart().burst(last ? 13 : 7);
        Yougan.hinoko(c, m.add(f.scale(0.4)), 0.1F, 0.5F, last ? 14 : 7);
        c.emit("smoke_billow").ramp(Yougan.HARA).glow(0.08F).bloom(0.25F).lit(0).soft(0.3F).at(m.add(f.scale(0.5))).dir(f, 24).speed(0.10F, 0.24F).drag(0.88F).life(12, 20).size(0.12F, 0.12F + 0.24F * big).sizeCurve(Curve.of(0, 0.5F, 1, 1.9F)).heat(Curve.of(0, 0.8F, 0.4F, 0.35F, 1, 0.12F)).erode(Curve.of(0, 0, 0.4F, 0.2F, 1, 1)).rotation(-30, 30).burst(last ? 6 : 3);
        if (last) FxScreen.shake(0.22F, 6, m, 8);
    }

    // ------------------------------------------------------------ 玉

    /** 剥がれて落ちる殻 */
    private static final class Kara {
        int plate;
        Vec3 at, was, go;
        float turn, spin;
    }

    /** 震えながら飛ぶ、重く柔らかい玉 */
    private static final class Tama extends BodyFx<JutsuProjectile> {
        private final Yougan.Hori h;
        private final FxStyle skin = Yougan.hada().lit(0.55F).uvA(1, 1), side = Yougan.kuti(), core = Yougan.nagare(2, 1.4F, 0.012F).solid(true).lit(0), ito = ito(), bead = FxStyle.sprite("lava_blob").ramp(Yougan.MITSU).glow(0.35F).bloom(0.7F).lit(0).soft(0);
        private final List<Kara> fallen = new ArrayList<>();
        private final boolean[] gone;
        private final Vec3[] trail = new Vec3[9];
        private final FxAnchor mouth;
        private final FxPose pose = new FxPose();
        private final FxPath path = new FxPath();
        private final float big, z;
        private final boolean last;

        Tama(JutsuProjectile e) {
            super(e);
            h = Yougan.hori("dan_" + (1 + Math.floorMod(e.seed(), 3)));
            gone = new boolean[h.size()];
            big = e.fxScale();
            z = Math.floorMod(e.seed(), 97) * 0.13F;
            last = e.fxParam() > 1.5F;
            mouth = c.bone("mouth");
        }

        @Override
        protected void update() {
            Vec3 now = e.position();
            for (int i = trail.length - 1; i > 0; i--) trail[i] = trail[i - 1];
            trail[0] = now;
            if (age == 0) LoopSound.follow(e, "yoton.yougandan.tobu", last ? 0.9F : 0.6F, () -> e.isAlive()).pitch(() -> last ? 0.8 : 1.05).fade(3, 3);
            // 冷えた殻が、空気に剥がされて一枚ずつ落ちる
            if (age > 5 && age % (last ? 3 : 5) == 0) {
                int k = c.random.nextInt(h.size());
                if (!gone[k] && fallen.size() < 5) {
                    gone[k] = true;
                    Kara q = new Kara();
                    float[] a = h.heart[k];
                    q.plate = k;
                    q.at = q.was = now.add(a[0] * big, a[1] * big, a[2] * big);
                    q.go = e.velocity().scale(0.55).add(a[0] * 0.06, a[1] * 0.06 + 0.04, a[2] * 0.06);
                    q.spin = c.rand(-26, 26);
                    fallen.add(q);
                    Yougan.hinoko(c, q.at, 0.05F, 0.14F, 3);
                }
            }
            for (Kara q : fallen) {
                q.was = q.at;
                q.at = q.at.add(q.go);
                q.go = q.go.scale(0.97).subtract(0, 0.05, 0);
                q.turn += q.spin;
            }
            if (age % 2 == 0) c.emit("lava_blob").ramp(Yougan.MITSU).glow(0.35F).bloom(0.6F).lit(0).at(now.subtract(e.velocity().normalize().scale(big * 0.9))).speed(0, 0.03F).inherit(e.velocity().scale(0.35)).gravity(0.045F).life(14, 26).size(0.03F, 0.04F + 0.07F * big).sizeCurve(Curve.SHRINK).playSpeed().randomStart().dieOnHit().burst(1);
            if (age % 3 == 1) c.emit("smoke_billow").ramp(Yougan.KEMURI).matte().soft(0.4F).at(now).speed(0.005F, 0.02F).lift(0.015F).life(16, 26).size(big * 0.34F, big * 0.55F).sizeCurve(Curve.of(0, 0.5F, 1, 1.7F)).erode(Curve.of(0, 0.15F, 0.4F, 0.35F, 1, 1)).rotation(-30, 30).burst(1);
        }

        @Override
        public void render(FxDraw d, float partial) {
            if (!e.isAlive() && age > 1) return;
            float t = age - 1 + partial;
            Vec3 at = e.at(partial), way = e.heading(partial);
            // 吐かれた勢いで長く伸び、縮んで、ぶるりと震える
            float shiver = (float) Math.exp(-t * 0.16F) * Mth.cos(t * 0.95F), len = 1.10F + 0.75F * shiver + 0.10F * Mth.sin(t * 0.6F + z), fat = 1 / Mth.sqrt(len);
            FxDraw o = d.at(at).litFrom(at).face(way).rotX(90);
            o.push().scale(big * fat, big * len, big * fat);
            o.lathe(core.heat(1.0F), 14, 10, (u, v, n) -> {
                float y = v * 2 - 1, r = Mth.sqrt(Math.max(0, 1 - y * y)), an = u * Mth.TWO_PI;
                // 尾は細く、頭は重い
                r *= y < 0 ? 0.62F + 0.38F * (1 + y) : 1 + 0.10F * Mth.sin(v * Mth.PI);
                r *= 1 + 0.07F * Mth.sin(an * 2 + t * 0.5F + z) + 0.05F * Mth.sin(an * 3 - t * 0.7F + v * 5);
                n.set(r * 0.96F, y * (y < 0 ? 1.35F : 0.97F), 1, 1.12F - 0.22F * y);
            });
            float open = 0.13F + 0.014F * Math.min(t, 24);
            o.rotY(t * 5 + z * 40);
            for (int i = 0; i < h.size(); i++) {
                if (gone[i]) continue;
                float[] a = h.heart[i];
                float k = open * (0.7F + 0.6F * Yougan.hash(i * 7 + 3)) * (1 + 0.3F * Mth.sin(t * 0.5F + i * 2));
                o.push().move(a[0] * k, a[1] * k, a[2] * k).rotX(k * 30 * (Yougan.hash(i * 5) - 0.5F)).rotZ(k * 30 * (Yougan.hash(i * 9) - 0.5F));
                h.draw(o.scale(0.93F), skin.heat(1.0F), side.heat(1.25F), i);
                o.pop();
            }
            o.pop();
            for (Kara q : fallen) {
                Vec3 p = q.was.lerp(q.at, partial);
                float[] a = h.heart[q.plate];
                FxDraw r = d.at(p).litFrom(p).rotX(q.turn + q.spin * partial).rotY(q.turn * 0.7F).scale(big).move(-a[0], -a[1], -a[2]);
                h.draw(r, skin.heat(0.8F), side.heat(1.0F), q.plate);
            }
            for (int i = 0; i < (last ? 4 : 3); i++) o(d, at, way, t, i, partial);
            thread(d, at, way, t, partial);
            d.light(at, 5 + 3 * big, Yougan.GLOW, 1.4F);
        }

        /** 尾の雫。玉の通った跡に遅れて付いてきて、重さで垂れる */
        private void o(FxDraw d, Vec3 at, Vec3 way, float t, int i, float partial) {
            float h1 = Yougan.hash(i * 7 + (int) (z * 10)), h2 = Yougan.hash(i * 11 + 3), an = i * 2.4F + z + t * 0.12F, long0 = Math.min(t * 0.5F, 2.6F + 2.4F * h1), beat = 0.8F + 0.2F * Mth.sin(t * 0.4F + i * 2);
            Vec3 a = Math.abs(way.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0), x = way.cross(a).normalize(), y = x.cross(way);
            Vec3 off = x.scale(Mth.cos(an) * big * 0.45).add(y.scale(Mth.sin(an) * big * 0.45));
            path.clear();
            Vec3 p = at;
            for (int k = 7; k >= 0; k--) {
                float u = k / 7F, q = long0 * beat * u;
                p = back(at, q, partial).add(off.scale(1 - 0.5 * u)).add(0, -0.030 * q * q, 0);
                path.add(p.x, p.y, p.z, big * (0.26F - 0.20F * u + (u > 0.85F ? 0.07F : 0)) * (0.7F + 0.5F * h2), 1);
            }
            d.ribbon(ito.heat(1.35F - 0.25F * h2).erode(0), path);
            Vec3 end = path.point(0);
            d.billboard(bead.frame((t * 0.6F + i * 5) % 24).heat(1.05F), end, big * (0.13F + 0.08F * h1), i * 50);
        }

        /** q tick 前に玉が居た所 */
        private Vec3 back(Vec3 at, float q, float partial) {
            float x = q + 1 - partial;
            if (q <= 0 || trail[0] == null) return at;
            int i = Math.min(trail.length - 2, (int) x);
            Vec3 a = trail[i] == null ? at : trail[i], b = trail[i + 1] == null ? a : trail[i + 1];
            return x < 1 ? at.lerp(trail[0], Math.min(1, q / Math.max(0.01F, partial))) : a.lerp(b, Mth.clamp(x - i, 0, 1));
        }

        /** 口と玉をつなぐ水飴の糸。伸びて垂れ、真ん中でぷつりと切れ、両方へ縮む */
        private void thread(FxDraw d, Vec3 at, Vec3 way, float t, float partial) {
            Entity who = e.owner();
            float cut = last ? 11 : 6.5F;
            if (who == null || t > cut + 5) return;
            Vec3 a = mouth(who, mouth, pose, partial), b = at.subtract(way.scale(big * 0.9));
            boolean fp = FxAnchor.firstPerson(who);
            float k = t / cut, sag = (float) (a.distanceTo(b) * 0.11) * (0.3F + k), w = big * (fp ? 0.11F : 0.19F);
            for (int half = 0; half < 2; half++) {
                float snap = Math.max(0, (t - cut) / 5), from = half == 0 ? 0 : 0.5F + 0.5F * snap, to = half == 0 ? 0.5F * (1 - snap) : 1;
                if (to - from < 0.03F) continue;
                path.clear();
                for (int i = 0; i <= 10; i++) {
                    float u = Mth.lerp(i / 10F, from, to), neck = 1 - Math.abs(u * 2 - 1);
                    Vec3 q = a.lerp(b, u).add(0, -sag * 4 * u * (1 - u) - (snap > 0 ? 0.5 * snap * snap * neck : 0), 0);
                    // 真ん中ほど細い。ところどころに玉が溜まる
                    float thin = w * (1 - 0.80F * CoreCurve.smooth(neck * Math.min(1, k * 1.1F))) * (1 + 0.30F * Mth.sin(u * 31 + z)), tip = snap > 0 && (half == 0 ? i > 8 : i < 2) ? 1.7F : 1;
                    path.add(q.x, q.y, q.z, thin * tip, 1);
                }
                d.ribbon(ito.heat(1.45F - 0.35F * Math.min(1, k)).erode(0), path);
            }
        }
    }

    // ------------------------------------------------------------ 着弾

    private static void chakudan(FxContext c) {
        float big = c.scale;
        Vec3 at = c.pos, f = c.dir;
        FxScreen.shake(0.20F + 0.45F * big, 8, at, 14 + 10 * big);
        Yougan.kanmuri(c, at, 1.0F + 1.5F * big, 1.3F + 1.6F * big, 8 + (int) (6 * big), 22);
        Yougan.hinoko(c, at.add(0, 0.2, 0), 0.3F, 0.55F, 12 + (int) (14 * big));
        // 残っていた殻が割れて飛ぶ
        Yougan.Hori h = Yougan.hori("dan_" + (1 + c.random.nextInt(3)));
        FxStyle skin = Yougan.hada().lit(0.6F).uvA(1, 1), side = Yougan.kuti();
        int n = Math.min(h.size(), 6);
        float[][] q = new float[n][];
        for (int i = 0; i < n; i++) q[i] = new float[] {h.heart[i][0] + (float) f.x * 0.3F, 0.7F + c.rand(0, 1), h.heart[i][2] + (float) f.z * 0.3F, c.rand(0.10F, 0.20F) * (0.7F + big), c.rand(-30, 30), c.rand(0.6F, 1)};
        FxGround ground = c.param(0, 1) > 0.5F ? FxGround.around(c.level, at, 4) : null;
        c.draw(30, (d, t, age) -> {
            for (int i = 0; i < n; i++) {
                float v = q[i][3], g = 0.052F, up = v * q[i][1];
                double x = at.x + q[i][0] * v * age, zz = at.z + q[i][2] * v * age, y = at.y + 0.2 + up * age - g * age * age * 0.5, low = ground == null ? -1e9 : ground.height(x, zz) + 0.06;
                boolean rest = y < low;
                float turn = q[i][4] * Math.min(age, rest ? 2 * up / g : age);
                float s = big * q[i][5] * (1 - CoreCurve.smooth((t - 0.75F) / 0.25F));
                if (s < 0.02F) continue;
                Vec3 p = new Vec3(x, Math.max(y, low), zz);
                float[] a = h.heart[i];
                FxDraw o = d.at(p).litFrom(p.add(0, 0.4, 0)).rotX(turn).rotZ(turn * 0.6F).scale(s).move(-a[0], -a[1], -a[2]);
                h.draw(o, skin.heat(0.95F - 0.35F * t), side.heat(1.25F - 0.8F * t), i);
            }
        });
        if (ground == null) return;
        c.emit("smoke_billow").ramp(Yougan.KEMURI).matte().soft(0.8F).at(at.add(0, 0.25, 0)).ring(0.4F + 0.9F * big, 0.2F).outward().lift(0.03F).speed(0.08F, 0.12F + 0.14F * big).drag(0.88F).life(18, 34).size(0.25F + 0.2F * big, 0.45F + 0.75F * big).sizeCurve(Curve.of(0, 0.35F, 0.35F, 1, 1, 1.5F)).erode(Curve.of(0, 0.1F, 0.35F, 0.3F, 1, 1)).rotation(-40, 40).burst(3 + (int) (4 * big));
        c.debris(at.add(0, 0.2, 0), new Vec3(0, 1, 0), 0.8F, 0.35F + 0.2F * big, 5 + (int) (5 * big), 0.16F + 0.1F * big);
        c.draw(10, (d, t, age) -> d.light(at.add(0, 0.7, 0), 5 + 4 * big, Yougan.GLOW, 2.4F * (1 - t)));
    }

    /** だまりへ重ねて落ちた時の、太い飛沫の柱 */
    private static void haneru(FxContext c) {
        float r = c.scale;
        Vec3 at = c.pos;
        FxStyle s = ito();
        FxScreen.shake(0.5F, 10, at, 24);
        Yougan.kanmuri(c, at, r * 1.25F, 2.6F, 13, 30);
        c.draw(22, (d, t, age) -> {
            Yougan.funsui(d, s, at.add(0, 0.1, 0), new Vec3(0, 1, 0), age + 1, 1 - CoreCurve.smooth((age - 7) / 13), 11, 0.42F + 0.05F * r, r * 0.42F, 17);
            // どぼん、と立つ太い柱。先が三つに割れて落ちる
            float up = CoreCurve.out(age / 4) * (1 - CoreCurve.in(age / 15)), tall = 1.9F * r * up;
            if (tall > 0.05F) d.at(at).lathe(Yougan.nagare(1.6F, 1, 0.06F).lit(0).heat(1.25F - 0.45F * t), 12, 9, (u, v, o) -> {
                float an = u * Mth.TWO_PI, base = r * (0.62F - 0.50F * CoreCurve.out(v * 1.7F)) + r * 0.16F * CoreCurve.smooth((v - 0.62F) / 0.3F) * (v > 0.94F ? 0.4F : 1);
                o.set(base * (1 + 0.16F * Mth.sin(an * 3 + v * 4)), v * tall, 1, 1.25F - 0.35F * v);
            });
            d.light(at.add(0, 1.2, 0), 9, Yougan.GLOW, 2.4F * (1 - t));
        });
        Yougan.hinoko(c, at.add(0, 0.8, 0), r * 0.5F, 0.8F, 34);
        c.emit("smoke_steam").ramp(Yougan.KEMURI).matte().soft(0.6F).at(at.add(0, 0.4, 0)).ring(r * 0.7F, 0.3F).upward(24).speed(0.05F, 0.13F).drag(0.95F).life(24, 40).size(0.4F, 0.8F).sizeCurve(Curve.of(0, 0.5F, 1, 1.8F)).alpha(0.75F, Curve.BELL).burst(8);
    }

    // ------------------------------------------------------------ 熔岩だまり

    /** 七本指に広がった溜まり。泡が膨れて割れ、縁から黒い殻が張る */
    private static final class Damari extends BodyFx<JutsuZone> {
        private final FxStyle skin = FxStyle.tile("you_hada", "noise").uvA(1, 1).uvB(1.3F, 1.3F).warp(0.06F).calm(0).ramp(Yougan.KARA).glow(0.42F).bloom(0.6F).lit(0.5F).soft(0).solid(true), awa = Yougan.nagare(1.2F, 1, 0.004F).lit(0);
        private final float[] arm = new float[7], reach = new float[7];
        private final int[] pop = new int[4];
        private FxGround ground;
        private float hot = 1;

        Damari(JutsuZone e) {
            super(e);
            for (int i = 0; i < arm.length; i++) {
                arm[i] = (i + 0.7F * (Yougan.hash(i * 7 + (e.seed() & 255)) - 0.5F)) / arm.length * Mth.TWO_PI;
                reach[i] = 0.12F + 0.42F * Yougan.hash(i * 13 + (e.seed() & 255));
            }
            java.util.Arrays.fill(pop, -1);
        }

        @Override
        protected void update() {
            if (ground == null) {
                ground = FxGround.around(c.level, e.position(), 4.5F);
                LoopSound.follow(e, "yoton.yougandan.damari", 0.8F, () -> e.isAlive() && !e.ending()).fade(6, 20);
            }
            hot = 1 - CoreCurve.smooth((age - 14) / (float) Math.max(40, e.life() - 26));
            float r = e.radius(1);
            for (int i = 0; i < pop.length; i++) {
                int beat = Math.floorMod(age + i * 13 + (e.seed() & 63), 34);
                if (beat == 0) pop[i] = hot > 0.12F && !e.ending() ? c.random.nextInt(1 << 20) : -1;
                if (beat == 20 && pop[i] >= 0) {
                    Vec3 p = bubble(pop[i], r);
                    Yougan.hinoko(c, p, 0.08F, 0.26F, 4);
                    c.emit("lava_blob").ramp(Yougan.MITSU).glow(0.35F).bloom(0.7F).lit(0).at(p.add(0, 0.12, 0)).upward(48).speed(0.10F, 0.22F).gravity(0.04F).life(9, 17).size(0.03F, 0.09F).sizeCurve(Curve.SHRINK).playSpeed().randomStart().burst(5);
                }
            }
            if (age % 9 == 4) c.emit("smoke_steam").ramp(Yougan.KEMURI).matte().soft(0.5F).at(e.position().add(0, 0.25, 0)).ring(r * 0.6F, 0.3F).upward(12).speed(0.03F, 0.06F).life(24, 40).size(0.22F, 0.42F).sizeCurve(Curve.of(0, 0.5F, 1, 2)).alpha(0.45F, Curve.BELL).burst(1);
            if (e.ending() && age % 4 == 0) Yougan.hai(c, e.position().add(0, 0.3, 0), r * 0.6F, 0.2F, 1);
        }

        private Vec3 bubble(int seed, float r) {
            float an = Yougan.hash(seed) * Mth.TWO_PI, q = r * 0.62F * Mth.sqrt(Yougan.hash(seed + 7));
            double x = e.getX() + Mth.cos(an) * q, zz = e.getZ() + Mth.sin(an) * q;
            return new Vec3(x, ground.height(x, zz) + 0.10, zz);
        }

        @Override
        public void render(FxDraw d, float partial) {
            if (ground == null) return;
            float t = age - 1 + partial, r = e.radius(partial), fade = e.fade(partial), born = t < 3 ? 0.4F + 0.78F * CoreCurve.out(t / 3) : 1 + 0.18F * (float) Math.exp(-(t - 3) * 0.5F) * Mth.cos((t - 3) * 0.9F);
            Vec3 o = e.position();
            float cool = 1 - hot;
            d.at(o).litFrom(o.add(0, 1, 0)).cloth(skin.uvA(r * 0.34F, r * 0.34F).erode(fade), 16, 16, (u, v, q) -> {
                float x = u * 2 - 1, zz = v * 2 - 1, xx = x * Mth.sqrt(1 - zz * zz * 0.5F), z2 = zz * Mth.sqrt(1 - x * x * 0.5F), rr = Mth.sqrt(xx * xx + z2 * z2), a = (float) Mth.atan2(z2, xx);
                // 先の丸い指。根元から先へ、遅れて伸びる
                float lobe = 0.80F;
                for (int i = 0; i < arm.length; i++) {
                    float w = Mth.cos(a - arm[i]);
                    if (w > 0.72F) lobe += reach[i] * CoreCurve.smooth((w - 0.72F) / 0.28F) * CoreCurve.out((t - 1) / 7);
                }
                float R = r * lobe * born;
                double wx = o.x + xx * R, wz = o.z + z2 * R;
                float dome = Mth.sqrt(Math.max(0, 1 - rr * rr * rr)) * (0.10F + 0.05F * r) * (1 - 0.35F * cool) + 0.022F * Mth.sin(rr * 9 - t * 0.16F) * hot;
                q.set(xx * R, (float) (ground.height(wx, wz) - o.y) + 0.015F + dome, z2 * R);
                float rim = CoreCurve.smooth((rr - 0.42F - 0.45F * hot) / 0.35F);
                q.heat = Mth.lerp(rim, 2.35F - 1.45F * cool, 0.74F) * (0.95F + 0.08F * Mth.sin(t * 0.2F + rr * 5));
                q.erode = CoreCurve.smooth((rr - 0.93F) / 0.07F);
            });
            for (int i = 0; i < pop.length; i++) {
                if (pop[i] < 0 || fade > 0) continue;
                float beat = Math.floorMod(age - 1 + i * 13 + (e.seed() & 63), 34) + partial;
                if (beat > 24) continue;
                Vec3 p = bubble(pop[i], r);
                float s = (0.13F + 0.17F * Yougan.hash(pop[i] + 3)) * Math.min(1.3F, 0.6F + 0.35F * r);
                if (beat < 20) {
                    // 膨らみ、張りつめて薄く明るくなる
                    float g = CoreCurve.out(beat / 20) * (1 + 0.05F * Mth.sin(beat * 1.3F));
                    d.at(p.add(0, -0.05, 0)).dome(awa.heat(0.95F + 0.65F * (beat / 20) * hot).erode(0), s * g, s * 1.05F * g);
                } else {
                    // 割れた口の縁が、輪になって倒れる
                    float g = (beat - 20) / 4;
                    d.at(p).cylinder(awa.heat(1.2F).erode(0.75F * g), s, s * (1 + 0.5F * g), s * 0.5F * (1 - g));
                }
            }
            if (fade < 0.5F) d.light(o.add(0, 0.6, 0), 3 + 1.8F * r, Yougan.GLOW, 1.3F * Math.min(1, t / 3) * (0.15F + 0.85F * hot));
        }
    }
}
