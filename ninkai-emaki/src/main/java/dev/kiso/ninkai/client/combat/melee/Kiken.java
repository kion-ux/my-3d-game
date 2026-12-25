package dev.kiso.ninkai.client.combat.melee;

import dev.kiso.ninkai.client.model.BoneSources;
import net.minecraft.world.entity.LivingEntity;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.anim.human.HumanAnimator;
import dev.kiso.ninkai.client.camera.CameraKick;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 気拳の当たりの絵と、地を割る締め（docs/MOTION.md 2-3・2-4）。
 * 不揃いな星形 → 千切れて開く殻と綿の煙 → 折れ線の気の筋 → 薄い霞。形は毎回変わる。
 */
public final class Kiken {
    /** 得意の系統が無い者の気。白に近い青 */
    static final FxRamp PLAIN = FxRamp.stops(0F, 0x1F6096, 0.28F, 0x3C93CE, 0.55F, 0x86D2F4, 0.8F, 0xDDF6FF, 1F, 0xFFFFFF);
    /** 気を纏わない叩きつけの土の色 */
    private static final FxRamp DRY = FxRamp.stops(0F, 0x0B0908, 0.45F, 0x1C1713, 0.75F, 0x5A4C3E, 1F, 0x9A8A74);
    private static final int PLAIN_RGB = 0x9FE6FF;
    /** 割れが残る tick */
    private static final int CRACK_LIFE = 168;

    private static final float[] GROW = {0.66F, 0.76F, 0.92F, 1.08F};

    private Kiken() {}

    public static void register() {
        FxRegistry.register("melee/kiken", Kiken::blow);
        FxRegistry.register("melee/jiware", Kiken::jiware);
        FxRegistry.register("melee/breath", Kiken::breath);
        MeleeTrails.register("gou", LimbTrail::play);
    }

    static FxRamp ramp(FxContext c) {
        return c.color(PLAIN_RGB) == PLAIN_RGB ? PLAIN : c.ramp(PLAIN);
    }

    static float out(float t) {
        float k = 1 - Mth.clamp(t, 0, 1);
        return 1 - k * k * k;
    }

    static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** 残心の息。口の前に白く短く伸びて、ほどける */
    private static void breath(FxContext c) {
        Entity who = c.entity();
        if (who == null) return;
        boolean own = FxAnchor.firstPerson(who);
        Vec3 look = who.getLookAngle(), at = own ? who.getEyePosition().add(look.scale(0.7)).add(0, -0.22, 0) : c.pos;
        c.emit("smoke_poof_small").ramp(FxRamp.SMOKE).matte().at(at).dir(look.add(0, -0.25, 0), 14).speed(0.05F, 0.19F).drag(0.86F).lift(0.002F).life(13, 24).size(0.08F, 0.19F).sizeCurve(Curve.of(0, 0.4F, 1, 1.7F)).rotation(0, 360)
            .alpha(own ? 0.26F : 0.75F, Curve.HOLD_FADE).burst(10);
    }

    // ------------------------------------------------------------ 溜め

    /** 気が拳へ巻き込まれていく。満ちると一度だけ弾けて輪が開く。params = [型, 満ちる tick, 気を纏うか] */
    public static void charge(FxContext c) {
        if (!(c.entity() instanceof LivingEntity who)) return;
        float full = Math.max(6, c.param(1, 26));
        boolean chi = c.param(2, 0) > 0;
        FxRamp ramp = chi ? ramp(c) : LimbTrail.KAZE;
        FxAnchor hand = FxAnchor.bone(who, "hand_r");
        FxPose pose = new FxPose();
        FxPath path = new FxPath();
        FxStyle flow = FxStyle.strip().ramp(ramp).heat(chi ? 0.75F : 0.6F).glow(chi ? 0.5F : 0.1F).bloom(chi ? 0.6F : 0.1F).soft(0);
        FxStyle core = FxStyle.glow().ramp(ramp).heat(1.4F).bloom(1).soft(0);
        int n = 9;
        float[] seed = new float[n * 3];
        for (int i = 0; i < seed.length; i++) seed[i] = c.random.nextFloat();
        float[] end = {-1};
        boolean[] burst = {false};
        if (chi) NkSounds.play(who, "taijutsu.chi_gather", 0.8F, 1);
        FxNode[] me = {null};
        me[0] = c.draw(110, (d, t, age) -> {
            HumanAnimator a = HumanAnimator.peek(who);
            if (end[0] < 0 && age > 5 && (a == null || !a.playing("_hold"))) end[0] = age;
            float fade = end[0] < 0 ? 1 : 1 - (age - end[0]) / 2.5F;
            if (fade <= 0) {
                me[0].kill();
                return;
            }
            if (!hand.resolve(d.partial(), pose)) return;
            float k = Mth.clamp(age / full, 0, 1), size = pose.view ? 0.42F : 1;
            FxPose at = new FxPose().set(pose.view, pose.x, pose.y, pose.z);
            at.rot.identity();
            FxDraw o = d.anchor(at);
            // 筋は速さを増しながら縮む渦。一本ごとに傾きも始まりも違う
            for (int i = 0; i < n; i++) {
                float life = 13 - 5 * k, u = (age / life + seed[i * 3]) % 1F;
                if (age < seed[i * 3] * 8) continue;
                double tilt = (seed[i * 3 + 1] - 0.5) * 2.6, spin = seed[i * 3 + 2] * Math.PI * 2 + (int) (age / life + seed[i * 3]) * 2.4;
                path.clear();
                for (int j = 0; j <= 14; j++) {
                    float q = u * 1.35F - 0.35F * j / 14F;
                    if (q < 0 || q > 1) continue;
                    double r = (1.25 * Math.pow(1 - q, 1.5) + 0.05) * size, th = spin + q * q * 5.5;
                    double x = Math.cos(th) * r, z = Math.sin(th) * r;
                    float w = (chi ? 0.055F : 0.034F) * size * Mth.sin(Mth.PI * (0.04F + 0.92F * j / 14F));
                    path.add(at.x + x, at.y + z * Math.sin(tilt) + 0.25 * r, at.z + z * Math.cos(tilt), w, fade * (chi ? 0.9F : 0.5F) * Math.min(1, q * 5));
                }
                if (path.size() > 1) o.ribbon(flow, path);
            }
            if (chi) d.anchor(at).billboard(core.alpha(fade * k * (0.75F + 0.12F * Mth.sin(age * 2.3F))), (0.18F + 0.42F * k) * size, 0);
            if (k >= 1 && !burst[0]) {
                burst[0] = true;
                Vec3 p = BoneSources.pos(who, "hand_r", d.partial(), 0, 0, 0);
                boolean own = FxAnchor.firstPerson(who);
                if (chi) {
                    if (!own) star(c, ramp, p, 0.62F, 4, 0.85F);
                    for (int i = 0; i < 3; i++) line(c, ramp, p, i > 0, 1.5F, 0.05F, i, 0.8F);
                    NkSounds.play(who, "taijutsu.chi_gather", 0.6F, 1.5F);
                }
                Vec3 feet = who.position().add(0, 0.05, 0);
                c.emit("smoke_poof_small").ramp(c.dustRamp(feet)).matte().at(feet).ring(0.5F, 0.3F).outward().speed(0.05F, 0.13F).drag(0.86F).life(10, 18).size(0.14F, 0.30F).rotation(0, 360).alpha(0.6F, Curve.HOLD_FADE).burst(10);
            }
        });
    }

    // ------------------------------------------------------------ 当たり

    /** params = [型の中の手, 当たったか, 締めか, 溜めの深さ] */
    private static void blow(FxContext c) {
        boolean landed = c.param(1, 1) > 0, last = c.param(2, 0) > 0;
        Entity who = c.entity();
        boolean own = who != null && FxAnchor.firstPerson(who);
        FxRamp ramp = ramp(c);
        // 一・二打目は小さく、重ねるほど大きく、締めで弾ける
        MeleeCut cut = who == null ? null : MeleeTrails.of(who);
        float grow = last ? 1.5F : c.param(3, 0) > 0 || cut == null ? 1F : GROW[Mth.clamp(cut.step - 1, 0, GROW.length - 1)];
        float s = c.scale * grow * (landed ? 1F : 0.72F) * (1 + 0.45F * c.param(3, 0));
        Vec3 at = c.pos;
        if (own) {
            // 星は画面の真ん中から開く。目の前を塞ぎすぎない大きさに
            Vec3 look = who.getLookAngle();
            // 相手の体に埋もれないよう、手前で
            double far = Mth.clamp(at.distanceTo(who.getEyePosition()) * 0.62, 0.9, 1.9);
            at = who.getEyePosition().add(look.scale(far)).add(0, -0.10 * far, 0);
            s *= (float) far * 0.34F;
        }
        final Vec3 p = at;
        final float size = s;
        star(c, ramp, p, 1.34F * s, last ? 6.2F : 4.8F, own ? 0.8F : 1F);
        shell(c, ramp, p, c.dir, 1.18F * s, own ? 0.55F : 0.9F);
        // 綿のような煙が拳の先へ抜ける
        c.emit("smoke_poof_b").ramp(ramp).glow(0.25F).bloom(0.25F).lit(0.2F).at(p).dir(c.dir, 62).speed(0.10F * s, 0.42F * s).drag(0.80F).life(7, 14).size(0.20F * s, 0.50F * s).rotation(0, 360).heat(Curve.of(0, 1.0F, 0.5F, 0.85F, 1, 0.7F))
            .alpha(own ? 0.35F : 0.6F, Curve.HOLD_FADE).erode(Curve.of(0, 0.1F, 0.4F, 0.35F, 1, 1)).burst(landed ? 8 : 5);
        // 気の筋: 拳のまわりを走る物と、地面を這う物
        int n = last ? 3 : landed ? 2 : 1;
        for (int i = 0; i < n; i++) line(c, ramp, p, i % 2 == (c.random.nextBoolean() ? 0 : 1), (last ? 2.6F : 1.9F) * s, 0.085F * s, 1 + i * 0.7F, own ? 0.75F : 1);
        // 残り香
        c.emit("smoke_billow").ramp(ramp).glow(0.1F).bloom(0.1F).lit(0.5F).at(p).sphere(0.45F * s).dir(c.dir.scale(0.6).add(0, 0.5, 0), 40).speed(0.02F, 0.06F).drag(0.94F).gravity(-0.0016F).life(16, 28).size(0.45F * s, 0.85F * s).rotation(0, 360)
            .heat(0.8F).alpha(own ? 0.10F : 0.22F, Curve.of(0, 0, 0.2F, 1, 1, 0)).burst(3);
        // 千切れた気の欠片
        c.emit(FxStyle.spark()).ramp(ramp).glow(0.8F).bloom(0.7F).at(p).dir(c.dir.add(0, 0.2, 0), 66).speed(0.16F, 0.55F).gravity(0.012F).drag(0.88F).life(5, 12).size(0.022F * s, 0.045F * s).sizeCurve(Curve.SHRINK).streak(1.5F).burst(landed ? 14 : 8);
        c.draw(6, (d, t, age) -> d.warpRing(p, 1.9F * size, t * 0.9F, 0.22F, 0.8F * (1 - t)));
        c.light(FxAnchor.at(p), 6.5F * s, ramp.at(0.6F), last ? 3.4F : 2.0F * grow, last ? 8 : 5);
        if (c.mine()) {
            FxScreen.flash(ramp.at(0.55F), last ? 0.16F : 0.06F * grow, 3);
            CameraKick.fov(last ? 0.05F : 0.022F, 5);
        }
        FxScreen.shake((last ? 0.30F : landed ? 0.14F * grow : 0.05F), last ? 7 : 4, p, 12);
    }

    /** 不揃いな星。1.5tick ごとに形が変わり、縁から千切れていく */
    static void star(FxContext c, FxRamp ramp, Vec3 at, float size, float life, float alpha) {
        FxStyle back = FxStyle.tile("noise", "noise").uvA(1.3F, 0.7F).uvB(2.1F, 1.3F).calm(0.8F).ramp(ramp).glow(0.5F).bloom(0.8F).lit(0).soft(0).bias(0.35F);
        FxStyle front = back.copy().heat(1.5F).glow(0.75F).bloom(1.1F).bias(0.5F);
        FxStyle dot = FxStyle.glow().ramp(ramp).heat(1.7F).bloom(1.2F).soft(0).bias(0.55F);
        float[][] spikes = new float[5][];
        for (int i = 0; i < spikes.length; i++) spikes[i] = spikes(c.random);
        c.draw(Mth.ceil(life), (d, t, age) -> {
            float k = age / life;
            if (k >= 1) return;
            int f = Math.min(spikes.length - 1, (int) (age / 1.5F));
            // 1コマ目から大きく、行き過ぎて、痩せる
            float open = age < 0.8F ? 0.72F + 0.42F * out(age / 0.8F) : 1.14F - 0.30F * ease((age - 0.8F) / (life - 0.8F));
            float tear = ease((age - 0.9F) / (life - 0.9F));
            spiky(d, back.alpha(alpha).erode(0.05F + 0.9F * tear), at, size * open, spikes[f], 1.0F, 0.66F);
            spiky(d, front.alpha(alpha).erode(Math.min(1, 1.25F * tear)), at, size * open * 0.70F * (1 - 0.3F * tear), spikes[(f + 2) % spikes.length], 1.15F, 1F);
            d.billboard(dot.alpha(alpha * (1 - tear)), at, size * 0.78F * (1 - 0.5F * tear), 0);
        });
    }

    /** [半径, 角度のずれ] を、先と谷が交互になるように並べる */
    private static float[] spikes(RandomSource r) {
        int n = 9 + r.nextInt(4);
        float[] v = new float[n * 4 + 1];
        v[0] = r.nextFloat() * Mth.TWO_PI;
        for (int i = 0; i < n; i++) {
            // 長い棘は3〜4本だけ。残りは短く
            float len = r.nextInt(3) == 0 ? 1.05F + r.nextFloat() * 0.45F : 0.62F + r.nextFloat() * 0.30F;
            v[1 + i * 4] = len;
            v[2 + i * 4] = (r.nextFloat() - 0.5F) * 0.55F;
            v[3 + i * 4] = 0.46F + r.nextFloat() * 0.17F;
            v[4 + i * 4] = (r.nextFloat() - 0.5F) * 0.35F;
        }
        return v;
    }

    private static void spiky(FxDraw d, FxStyle s, Vec3 at, float size, float[] v, float heat0, float heat1) {
        int n = (v.length - 1) / 2;
        d.at(at).faceCamera().cloth(s, n, 2, (u, w, o) -> {
            int i = Math.round(u * n) % n;
            float a = v[0] + (i + v[2 + i * 2]) * Mth.TWO_PI / n, r = v[1 + i * 2] * size * w * (w < 0.9F ? 0.86F : 1);
            o.set(Mth.cos(a) * r, Mth.sin(a) * r, 0);
            o.heat = Mth.lerp(w, heat0, heat1);
            o.alpha = w > 0.9F && i % 2 == 0 ? 0.45F : 1; // 先は光に溶ける
        });
    }

    /** 殴った向きへ開く、破れた殻 */
    private static void shell(FxContext c, FxRamp ramp, Vec3 at, Vec3 dir, float size, float alpha) {
        FxStyle s = FxStyle.tile("wind", "noise").uvA(3, 0.8F).uvB(4, 1.6F).scrollA(0.02F, 0).calm(0.35F).ramp(ramp).glow(0.4F).bloom(0.4F).lit(0).edge(0, 0.35F).edgeSoft(0.2F).soft(0.1F);
        float twist = c.rand(0, 360), tilt = c.rand(-14, 14);
        c.draw(1, 7, (d, t, age) -> {
            float k = out(t), r = size * (0.42F + 0.78F * k), push = size * (0.10F + 0.55F * k);
            d.at(at.add(dir.scale(push))).face(dir).rotX(90 + tilt).rotY(twist + 8 * age).lathe(s.alpha(alpha * (1 - 0.4F * t)).heat(1.05F - 0.35F * t).erode(0.30F + 0.70F * ease(t)), 28, 3, (u, v, o) -> {
                // 椀の縁。拳の側が狭く、外へ反る
                float wob = 1 + 0.10F * Mth.sin(u * Mth.TWO_PI * 3 + twist) + 0.06F * Mth.sin(u * Mth.TWO_PI * 7);
                o.set(r * wob * (0.62F + 0.38F * (float) Math.sqrt(v)), (v - 1) * r * 0.55F, 1, 0.55F + 0.5F * v);
            });
        });
    }

    // ------------------------------------------------------------ 気の筋

    /**
     * 折れ線の筋。先が走り、尾が追いかけて消える。
     * @param ground 地面を這うか（近くに地面が無ければ宙を走る）
     */
    static void line(FxContext c, FxRamp ramp, Vec3 from, boolean ground, float length, float width, float delay, float alpha) {
        FxGround g = ground ? FxGround.around(c.level, from, length + 1) : null;
        RandomSource r = c.random;
        int n = 5 + r.nextInt(3);
        Vec3[] pts = new Vec3[n + 1];
        float[] w = new float[n + 1];
        double a = r.nextDouble() * Math.PI * 2, lift = 0.35 + r.nextDouble() * 0.5;
        double fy = g == null ? 0 : g.height(from.x, from.z);
        if (g != null && (Double.isNaN(fy) || from.y - fy > 2.6)) g = null;
        Vec3 p = g != null ? new Vec3(from.x, fy + 0.07, from.z) : from;
        for (int i = 0; i <= n; i++) {
            pts[i] = p;
            // 太さはばらばら。先へ行くほど細い
            w[i] = width * (0.55F + r.nextFloat() * 0.75F) * (1 - 0.55F * i / n);
            double step = length / n * (0.6 + r.nextDouble() * 0.9);
            a += (i % 2 == 0 ? 1 : -1) * (0.55 + r.nextDouble() * 1.25);
            if (g != null) {
                p = p.add(Math.cos(a) * step, 0, Math.sin(a) * step);
                double y = g.height(p.x, p.z);
                p = new Vec3(p.x, (Double.isNaN(y) ? p.y : y) + 0.07 + (i % 2) * r.nextDouble() * 0.22, p.z);
            } else p = p.add(Math.cos(a) * step, (i % 2 == 0 ? lift : -lift * 0.7) * step * 1.5, Math.sin(a) * step);
        }
        FxStyle rim = FxStyle.strip().ramp(ramp).heat(0.62F).glow(0.45F).bloom(0.5F).soft(0).bias(0.3F);
        FxStyle core = FxStyle.strip().ramp(ramp).heat(1.35F).glow(0.8F).bloom(0.8F).soft(0).bias(0.35F);
        FxPath path = new FxPath();
        c.draw((int) delay, 11, (d, t, age) -> {
            float head = out(age / 4.2F), tail = ease((age - 2.4F) / 8.2F);
            if (head - tail < 0.02F) return;
            path.clear();
            int seg = 5;
            for (int i = 0; i <= n * seg; i++) {
                float k = i / (float) (n * seg);
                if (k < tail || k > head) continue;
                int j = Math.min(n - 1, i / seg);
                float q = i / (float) seg - j;
                float ends = Math.min(1, Math.min((k - tail) / 0.12F, (head - k) / 0.10F) + 0.08F);
                Vec3 v = pts[j].lerp(pts[j + 1], q);
                path.add(v.x, v.y, v.z, Mth.lerp(q, w[j], w[j + 1]) * ends * (1 - 0.4F * t), alpha);
            }
            if (path.size() < 2) return;
            d.ribbon(rim, path);
            for (int i = 0; i < path.size(); i++) path.weight(i, path.w(i) * 0.5F, alpha);
            d.ribbon(core, path);
        });
    }

    // ------------------------------------------------------------ 地割れ

    /** params = [気を纏うか, 締めの叩きつけか]。scale=割れの長さ */
    private static void jiware(FxContext c) {
        boolean chi = c.param(0, 0) > 0, slam = c.param(1, 1) > 0;
        Entity who = c.entity();
        boolean own = who != null && FxAnchor.firstPerson(who);
        FxRamp ramp = ramp(c), dust = !chi && c.color(-1) != -1 ? c.ramp(FxRamp.SMOKE) : c.dustRamp(c.pos);
        float s = c.scale;
        Vec3 p = c.pos;
        FxGround g = c.ground(s * 2.2F);

        // 黒い溝と、熱の冷めていく縁。内から外へ走り、最後は外から塞がる
        int rim = chi ? c.color(PLAIN_RGB) : 0x4A3E32;
        FxRamp cut = chi ? FxRamp.stops(0F, 0x050407, 0.30F, 0x0B0A10, 0.46F, FxRamp.mix(rim, 0x0A0810, 0.72F), 0.72F, rim, 0.92F, FxRamp.mix(rim, 0xFFFFFF, 0.65F), 1F, 0xFFFFFF) : DRY;
        FxStyle crack = FxStyle.sprite("jiware_" + (1 + c.random.nextInt(2))).ramp(cut).glow(0).bloom(chi ? 0.4F : 0).lit(chi ? 0.35F : 1).soft(0);
        float yaw = c.rand(0, 360), wide = s * (slam ? 1.5F : 1.15F);
        c.draw(CRACK_LIFE, (d, t, age) -> {
            float run = 1 - out(age / 3.2F), heal = ease((age - CRACK_LIFE + 34) / 34F);
            float hot = chi ? 1.15F * (float) Math.exp(-age / 26F) + 0.52F + 0.05F * Mth.sin(age * 0.31F) : 1;
            d.decal(crack.frame(0).heat(hot).glow(chi ? 0.5F * (float) Math.exp(-age / 18F) : 0).erode(Math.max(run, heal)), p.add(0, 0.05, 0), wide, yaw, 1.6F);
        });
        slabs(c, g, s, slam ? 9 : 5);

        // 足元のブロックの欠片と土煙
        c.debris(p.add(0, 0.2, 0), new Vec3(0, 1, 0), slam ? 46 : 38, slam ? 0.42F : 0.28F, slam ? 14 : 7, 0.11F);
        c.emit("smoke_billow").ramp(dust).matte().soft(0.8F).at(p.add(0, 0.15, 0)).ring(s * 0.42F, 0.7F).outward().lift(0.03F).speed(0.10F * s / 3, 0.30F * s / 3).drag(0.86F).life(12, 24).size(0.28F, 0.62F).sizeCurve(Curve.of(0, 0.5F, 0.35F, 1, 1, 1.35F))
            .alpha(own ? 0.25F : 0.42F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.5F, 0.1F, 1, 1)).rotation(-50, 50).burst(slam ? 14 : 8);
        FxStyle skirt = FxStyle.tile("smoke", "noise").uvA(6, 1).uvB(4, 1).calm(0.4F).ramp(chi ? ramp : dust).glow(chi ? 0.3F : 0).bloom(chi ? 0.3F : 0).lit(chi ? 0.2F : 1).edge(0, 0.4F).soft(0.3F);
        c.draw(10, (d, t, age) -> {
            float r = s * (0.35F + 1.05F * out(t));
            d.groundRing(skirt.alpha(0.85F).heat(1.05F - 0.4F * t).erode(0.18F + 0.82F * ease(t)), p, r * 0.72F, r, 0.55F * (1 - t) + 0.05F, g);
        });
        c.draw(7, (d, t, age) -> d.warpRing(p.add(0, 0.4, 0), s * 1.7F, t * 0.9F, 0.2F, 1.2F * (1 - t)));
        FxScreen.shake(slam ? 0.45F : 0.28F, slam ? 10 : 7, p, 18);
        if (!chi) return;

        // 地を中心に開く大きな星と、画面の外まで走る光の刃
        if (slam) {
            star(c, ramp, p.add(0, own ? 0.1 : 0.55, 0), own ? 2.1F : 3.2F, 5.6F, own ? 0.55F : 1F);
            blades(c, ramp, p, own ? 6 : 8, own);
        }
        for (int i = 0; i < (slam ? 4 : 2); i++) line(c, ramp, p.add(0, 0.1, 0), true, s * (slam ? 2.4F : 1.5F), slam ? 0.13F : 0.09F, 1 + i * 1.6F, 1);
        // 残り: 青白い息が柱になって上る
        c.emit("smoke_billow").ramp(ramp).glow(0.15F).bloom(0.15F).lit(0.4F).at(p.add(0, 0.5, 0)).ring(s * 0.4F, 0.6F).upward(16).speed(0.05F, 0.15F).drag(0.95F).life(20, 38).size(0.6F, 1.3F).rotation(0, 360).heat(0.82F)
            .alpha(own ? 0.10F : 0.24F, Curve.of(0, 0, 0.2F, 1, 1, 0)).burst(slam ? 8 : 4);
        c.emit(FxStyle.glow()).ramp(ramp).glow(0.8F).bloom(0.8F).at(p).ring(s * 0.9F, 0.8F).upward(20).speed(0.02F, 0.09F).gravity(-0.002F).drag(0.96F).turbulence(0.006F, 1).life(24, 50).size(0.018F, 0.04F).sizeCurve(Curve.SHRINK).burst(slam ? 22 : 10);
        c.light(FxAnchor.at(p.add(0, 0.8, 0)), s * 3.4F, ramp.at(0.6F), slam ? 4.2F : 2.4F, 14);
        if (c.mine() && slam) {
            FxScreen.flash(ramp.at(0.6F), 0.26F, 4);
            FxScreen.radialBlur(0.3F, 6);
        }
    }

    /** めくれ上がった地面の板。割れが塞がる前に沈む */
    private static void slabs(FxContext c, FxGround g, float s, int n) {
        BlockPos below = BlockPos.containing(c.pos.x, c.pos.y - 0.2, c.pos.z);
        BlockState state = c.level.getBlockState(below);
        if (state.isAir() || !state.getFluidState().isEmpty()) return;
        float turn = c.rand(0, 6.28F);
        for (int i = 0; i < n; i++) {
            float a = turn + (i + c.rand(-0.3F, 0.3F)) * Mth.TWO_PI / n, dist = s * c.rand(0.24F, 0.52F), w = c.rand(0.15F, 0.31F), l = c.rand(0.13F, 0.25F), lean = c.rand(24, 52), roll = c.rand(-18, 18);
            Vec3 at = c.pos.add(Mth.cos(a) * dist, 0, Mth.sin(a) * dist);
            double y = g.height(at.x, at.z);
            if (Double.isNaN(y) || Math.abs(y - c.pos.y) > 1.2) continue;
            FxStyle st = FxStyle.block(state, below).lit(1).glow(0).solid(true);
            Vec3 q = new Vec3(at.x, y, at.z);
            float delay = dist / s * 3;
            c.draw(CRACK_LIFE - 6, (d, t, age) -> {
                float up = out((age - delay) / 1.6F) * (1 - 0.22F * ease((age - delay - 1.6F) / 3F)) - ease((age - CRACK_LIFE + 40) / 26F);
                if (up <= 0) return;
                d.at(q.add(0, w * 0.9 * up - w * 0.62, 0)).litFrom(q.add(0, 0.6, 0)).rotY(-a * Mth.RAD_TO_DEG + 90).rotX(-lean * up).rotZ(roll).box(st, w, 0.075F, l);
            });
        }
    }

    /** 中心から外へ走る、先の広い光の刃 */
    private static void blades(FxContext c, FxRamp ramp, Vec3 p, int n, boolean own) {
        FxStyle s = FxStyle.tile("wind", "noise").uvA(0.7F, 1).uvB(1.5F, 1.6F).calm(0.7F).ramp(ramp).glow(0.7F).bloom(0.6F).lit(0).edge(0.02F, 0.34F).edgeSoft(0.25F).soft(0).bias(0.2F);
        float turn = c.rand(0, 6.28F);
        for (int i = 0; i < n; i++) {
            float a = turn + (i + c.rand(-0.32F, 0.32F)) * Mth.TWO_PI / n, e = (float) Math.toRadians(i % 3 == 0 ? c.rand(58, 82) : c.rand(14, 48));
            Vec3 way = new Vec3(Mth.cos(a) * Mth.cos(e), Mth.sin(e), Mth.sin(a) * Mth.cos(e));
            float len = c.rand(11, 19), w = c.rand(0.16F, 0.40F) * (own ? 0.6F : 1), late = c.rand(0, 0.9F);
            FxPath path = new FxPath();
            c.draw(7, (d, t, age) -> {
                float k = (age - late) / 5.4F;
                if (k <= 0 || k >= 1) return;
                float head = out(k * 2.4F), tail = 0.04F + 0.75F * ease(k * 1.05F - 0.12F);
                path.clear();
                for (int j = 0; j <= 10; j++) {
                    float q = j / 10F, x = Mth.lerp(q, tail, Math.max(tail + 0.02F, head));
                    Vec3 v = p.add(way.scale(x * len)).add(0, 0.15, 0);
                    path.add(v.x, v.y, v.z, w * (0.35F + 2.6F * x) * (1 - 0.6F * k), (own ? 0.55F : 0.85F) * (1 - q * 0.35F));
                }
                d.ribbon(s.heat(1.25F - 0.4F * k).erode(0.05F + 0.85F * ease(k * 1.2F - 0.2F)), path);
            });
        }
    }
}
