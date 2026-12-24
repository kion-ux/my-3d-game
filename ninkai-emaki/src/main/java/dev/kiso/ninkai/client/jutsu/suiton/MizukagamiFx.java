package dev.kiso.ninkai.client.jutsu.suiton;

import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxCapture;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.pack.suiton.Mizukagami;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 水鏡。
 * 題: 八花鏡と水月。花びらのように八つに波打つ水の縁が、夜の水面をひとつ抱え、昼でもそこに月が映る。
 * 流れ: 足元から二筋の水が左右へ駆け上がり頂で合わさる(7) → 縁から中心へ水面が張り、月が浮かぶ(12) → 静まり返る(〜120) → 映し返すたび波紋で月が千々に砕け、また満ちる → 縁がほどけ、面が幕のように落ちる(18)
 * 見せ場: 三人称=立つ月の鏡と、そこへ映る敵の影が一歩踏み出して殴る瞬間。一人称=縁の花びらに囲まれて、敵が透けて見える
 */
final class MizukagamiFx {
    private static final float R = Mizukagami.RADIUS;
    private static final int COLS = 64;
    /** 夜の水面 */
    private static final FxRamp YORU = FxRamp.stops(0F, 0x040A1C, 0.30F, 0x0A1C40, 0.55F, 0x15396C, 0.78F, 0x3C7FAE, 1F, 0x9ED4DC);
    /** 術者の目から透かして見る面。向こうが見えるように淡く */
    private static final FxRamp SUKASHI = FxRamp.stops(0F, 0x1A3A66, 0.30F, 0x5E93B4, 0.62F, 0xC4E2EA, 1F, 0xF0FBFA);
    /** 水に映る月 */
    private static final FxRamp TSUKI = FxRamp.stops(0F, 0x3A6A94, 0.35F, 0x9FC6CF, 0.62F, 0xEFE9C8, 0.85F, 0xFFF9E4, 1F, 0xFFFFFF);
    /** 映った姿 */
    private static final FxRamp UTSUSHI = FxRamp.stops(0F, 0x071634, 0.28F, 0x143F78, 0.55F, 0x3E8CBC, 0.80F, 0xA9DEE4, 1F, 0xF6FFFA);
    /** いま立っている鏡 */
    private static final List<Mirror> LIVE = new ArrayList<>();

    private MizukagamiFx() {}

    static void register() {
        FxRegistry.registerEntity("suiton/mizukagami/mirror", (JutsuZone e) -> new Mirror(e));
        FxRegistry.register("suiton/mizukagami/shine", MizukagamiFx::shine);
        FxRegistry.register("suiton/mizukagami/clone", MizukagamiFx::clone);
    }

    private record Ring(float x, float y, float born, float power) {}

    private static final class Mirror extends BodyFx<JutsuZone> {
        private final Vec3 n, side;
        private final FxStyle deep = FxStyle.tile("nami", "noise").uvA(0.5F, 0.35F).scrollA(0.002F, 0.001F).uvB(0.8F, 0.6F).scrollB(-0.003F, 0.002F).calm(0.82F).ramp(YORU).glow(0).bloom(0).refract().lit(0.25F).soft(0.05F), clear = deep.copy().ramp(SUKASHI).alpha(0.16F);
        private final FxStyle moon = FxStyle.tile("noise").uvA(0.35F, 0.35F).calm(0.90F).ramp(TSUKI).glow(0.22F).bloom(0.30F).lit(0).soft(0).bias(0.05F), cloud = FxStyle.sprite("suyari").ramp(YORU).heat(0.70F).glow(0).bloom(0).lit(0.2F).soft(0).bias(0.10F).edge(0.35F, 0.1F).edgeSoft(0.5F);
        private final FxStyle rope = Mizu.lines(3, 0.55F, 0.038F, 0.008F).heat(0.95F).soft(0.05F), petals = Mizu.claws(5, 0.008F), back = Mizu.claws(5, -0.011F).heat(0.80F), inner = Mizu.claws(9, 0.014F).heat(0.92F), wave = Mizu.claws(5, 0.01F).bias(0.08F);
        private final FxStyle shaft = Mizu.lines(1.4F, 0.6F, -0.09F, 0).heat(1.15F).edge(0.1F, 0.1F);
        private final List<Ring> rings = new ArrayList<>();
        private final Vec3 home;
        private float stir = 1, stirO = 1;

        Mirror(JutsuZone e) {
            super(e);
            float yaw = e.fxParam() * Mth.DEG_TO_RAD;
            n = new Vec3(Mth.sin(yaw), 0, Mth.cos(yaw));
            side = new Vec3(n.z, 0, -n.x);
            LIVE.removeIf(m -> !m.near(m.home, 1));
            home = e.position();
            LIVE.add(this);
            LoopSound.follow(e, "suiton.mizukagami.loop", 0.9F, () -> !e.ending()).fade(12, 8);
        }

        boolean near(Vec3 p, double r) {
            return !e.isRemoved() && e.position().distanceTo(p) < r;
        }

        void ring(Vec3 at, float power) {
            Vec3 o = at.subtract(e.position());
            rings.add(new Ring((float) o.dot(side), (float) o.y, age, power));
            stir = Math.min(2.2F, stir + 0.9F * power);
        }

        private Vec3 foot() {
            Vec3 at = e.position();
            double y = Targets.groundY(c.level, at.x, at.y, at.z, 0, 5);
            return new Vec3(at.x, Double.isNaN(y) ? at.y - R : y, at.z);
        }

        @Override
        protected void update() {
            Vec3 at = e.position(), foot = foot();
            stirO = stir;
            stir *= age < 12 ? 0.90F : 0.93F;
            rings.removeIf(r -> age - r.born > 26);
            if (age == 0) {
                for (int s = -1; s <= 1; s += 2) Mizu.drops(c, 0.055F).at(foot.add(side.scale(0.8 * s)).add(0, 0.15, 0)).sphere(0.25F).dir(side.scale(0.7 * s).add(0, 1, 0), 24).speed(0.18F, 0.42F).burst(16);
                Mizu.haze(c, 0.8F).at(foot.add(0, 0.3, 0)).ring(1.0F, 0.4F).outward().speed(0.04F, 0.10F).burst(5);
                Mizu.ripple(c, foot, 4.0F, 0, 24);
                Mizu.ripple(c, foot, 3.0F, 8, 22);
                Mizu.wet(c, foot, Mizu.UP, 1.9F, 220);
            }
            if (age < 7) {
                // 駆け上がる二筋の先から飛沫が散る
                float g = grow(age + 0.5F) * Mth.PI;
                for (int s = -1; s <= 1; s += 2) Mizu.drops(c, 0.045F).at(at.add(side.scale(Mth.sin(g) * R * s)).add(0, -Mth.cos(g) * R, 0)).sphere(0.12F).dir(side.scale(Mth.cos(g) * s).add(0, Mth.sin(g), 0), 30).speed(0.10F, 0.30F).burst(7);
            }
            if (age == 7) {
                Mizu.drops(c, 0.05F).at(at.add(0, R, 0)).sphere(0.2F).upward(48).speed(0.14F, 0.36F).burst(20);
                rings.add(new Ring(0, 0, age, 1.2F));
            }
            if (e.ending()) {
                float f = e.fade(0);
                if (f < 0.7F) for (int i = 0; i < 6; i++) {
                    float x = c.rand(-1, 1), h = Mth.sqrt(1 - x * x) * (1 - 1.6F * f);
                    Mizu.drops(c, 0.055F).at(at.add(side.scale(x * R)).add(0, h * R, 0)).sphere(0.1F).dir(new Vec3(0, -1, 0), 24).speed(0.05F, 0.22F).burst(2);
                }
                if (age % 3 == 0) Mizu.haze(c, 0.8F).at(foot.add(side.scale(c.rand(-1.4F, 1.4F))).add(0, 0.3, 0)).sphere(0.3F).outward().speed(0.03F, 0.09F).burst(2);
                return;
            }
            if (age % 4 == 1) {
                // 縁の下から滴る
                float x = c.rand(-0.8F, 0.8F);
                Mizu.beads(c, 0.05F).at(at.add(side.scale(x * R)).add(0, -Mth.sqrt(1 - x * x) * R - 0.1, 0)).speed(0, 0.02F).burst(1);
            }
            if (age % 16 == 9) Mizu.ripple(c, foot.add(side.scale(c.rand(-0.6F, 0.6F))), 2.6F, 0, 24);
        }

        private static float grow(float a) {
            return CoreCurve.out(a / 8F);
        }

        /** 花びらの張り出し。八つに波打つ */
        private static float lobe(float th, float a) {
            return Math.abs(Mth.cos(4 * th)) * (1 + 0.10F * Mth.sin(a * 0.11F + th * 3));
        }

        private void put(FxDraw.Node o, float x, float y, float z) {
            o.set((float) (side.x * x + n.x * z), y, (float) (side.z * x + n.z * z));
        }

        @Override
        public void render(FxDraw d, float partial) {
            float a = age + partial, f = e.fade(partial), grow = grow(a), fill = CoreCurve.smooth((a - 4) / 7F), fall = CoreCurve.in(f * 1.25F), er = CoreCurve.smooth((f - 0.10F) / 0.80F), stirred = Mth.lerp(partial, stirO, stir);
            Vec3 at = e.at(partial), eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            LivingEntity who = e.owner();
            boolean fp = who != null && FxAnchor.firstPerson(who);
            float face = eye.subtract(at).dot(n) >= 0 ? 1 : -1, bob = 0.03F * Mth.sin(a * 0.07F);
            Vec3 mid = at.add(0, bob, 0);
            float low = -R - 0.12F - bob;
            // 静かな水面。縁は明るく、奥は夜の藍。外から見るほど濃い
            if (fill > 0) {
                d.at(mid).cloth((fp ? clear : deep.alpha(0.88F)).erode(er), 40, 9, (u, v, o) -> {
                    float th = u * Mth.TWO_PI, r = R * (1 - (1 - v) * fill) * 1.0F, x = Mth.cos(th) * r, y = Mth.sin(th) * r, h = ripple(x, y, a);
                    y -= fall * (0.9F + 0.5F * Mth.sin(x * 5 + 1)) * (y + R) * 0.9F;
                    put(o, x * (1 + 0.15F * fall), Math.max(low, y), h * 0.10F);
                    o.heat = 0.45F + 1.05F * v * v * v + 1.1F * h + 0.10F * Mth.sin(y * 2.2F + a * 0.05F);
                });
            }
            float full = CoreCurve.smooth((a - 9) / 9F) * (1 - CoreCurve.smooth(f * 2.2F));
            if (full > 0.01F) {
                // 水月: 横の筋ごとに揺れ、乱されると細くちぎれる
                float mr = 0.74F, broken = Mth.clamp(stirred * 0.5F, 0, 1);
                d.at(mid.add(0, 0.52, 0)).cloth(moon.alpha(fp ? 0.20F : 1).erode(1 - full), 14, 40, (u, v, o) -> {
                    float y = (v - 0.5F) * 2, w = Mth.sqrt(Math.max(0, 1 - y * y)), band = Mth.sin(y * 17 - a * 0.42F), wob = (0.018F + 0.34F * broken) * Mth.sin(y * 11 + a * 0.55F) * (0.4F + 0.6F * Math.abs(y));
                    put(o, ((u - 0.5F) * 2 * w * (1 - 0.30F * broken * (0.5F + 0.5F * band)) + wob) * mr, y * mr * (1 + 0.25F * broken), face * 0.05F);
                    o.heat = 1.22F - 0.22F * (0.5F - y * 0.5F) - 0.20F * broken * (0.5F + 0.5F * band);
                    o.erode = broken * Mth.clamp(0.75F * band + 0.15F, 0, 1);
                });
                if (!fp) for (int i = 0; i < 2; i++) {
                    float dx = (i == 0 ? -0.25F : 0.30F) + 0.10F * Mth.sin(a * 0.02F + i * 2), y0 = i == 0 ? 0.26F : 0.86F, w = i == 0 ? 1.05F : 0.80F;
                    d.at(mid).cloth(cloud.frame(i).alpha(0.62F).erode(1 - full), 10, 2, (u, v, o) -> put(o, dx + (u - 0.5F) * 2 * w, y0 + (0.5F - v) * 0.44F + 0.02F * Mth.sin(u * 6 + a * 0.1F), face * 0.08F));
                }
                if (!fp) reflect(d, mid, eye, face, partial, a, full);
            }
            // 波紋
            for (Ring q : rings) {
                float t = (a - q.born) / 24F;
                if (t < 0 || t >= 1) continue;
                float r = 0.15F + 2.6F * CoreCurve.out(t), w = (0.16F + 0.20F * q.power) * (1 - 0.6F * t);
                d.at(mid).cloth(wave.uvA(Math.max(3, Math.round(r * 5)), 0.985F).erode(CoreCurve.smooth((t - 0.1F) / 0.9F)), 44, 2, (u, v, o) -> {
                    float th = u * Mth.TWO_PI, x = q.x + Mth.cos(th) * (r + v * w), y = q.y + Mth.sin(th) * (r + v * w), len = Mth.sqrt(x * x + y * y);
                    if (len > R) {
                        x *= R / len;
                        y *= R / len;
                    }
                    put(o, x, y, face * (0.10F + 0.10F * v * (1 - t)));
                });
            }
            // 縁: 捻れて巡る水の縄と、表裏で逆に巡る花びらの波頭
            float reach = grow * 0.5F;
            for (int k = 0; k < 2; k++) {
                float sg = k == 0 ? 1 : -1;
                d.at(mid).cloth(rope.erode(er), COLS, 6, (u, v, o) -> {
                    float up = u * reach * 2 - reach, th = -Mth.HALF_PI + up * Mth.TWO_PI, tw = v * Mth.PI * sg, r = 0.17F + 0.035F * Mth.sin(th * 5 + a * 0.3F) + 0.05F * lobe(th, a), q = R + r * Mth.cos(tw);
                    rim(o, th, q, r * Mth.sin(tw), low, fall);
                    o.heat = 0.70F + 0.45F * Mth.sin(tw * sg) * 0.5F + 0.25F * lobe(th, a);
                });
            }
            for (int k = 2; k >= 0; k--) {
                int kk = k;
                float tall = (k == 2 ? 0.34F : k == 1 ? 0.62F : 0.74F) * CoreCurve.back((a - 1) / 9F) * (1 - 0.7F * fall), lean = k == 0 ? 0.52F : k == 1 ? -0.52F : 0;
                if (tall <= 0) continue;
                d.at(mid).cloth((k == 0 ? petals : k == 1 ? back : inner).erode(er), COLS, 5, (u, v, o) -> {
                    float th = -Mth.HALF_PI + (u * 2 - 1) * reach * Mth.TWO_PI, w = tall * (0.42F + 0.75F * lobe(th + (kk == 1 ? 0.39F : 0), a));
                    float out = kk == 2 ? R - 0.05F - w * v : R + 0.05F + w * (1.15F * v - 0.30F * v * v);
                    rim(o, th, out, lean * w * v * v * 1.6F + (kk == 2 ? face * 0.10F : 0), low, fall);
                    o.heat = 1;
                });
            }
            // 足元で縁を支える二筋の湧き水
            for (int s = -1; s <= 1; s += 2) {
                int sg = s;
                d.at(mid).cloth(shaft.erode(er), 12, 4, (u, v, o) -> {
                    float y = Mth.lerp(u, low + 0.02F, -R * 0.62F), w = 0.16F + 0.30F * (1 - u) * (1 - u), x = sg * (0.55F + 0.95F * u * u);
                    put(o, x * Math.min(1, grow * 2) + (v - 0.5F) * 2 * w, y, 0.10F * Mth.sin(v * Mth.PI) * face);
                });
            }
            if (!fp && full > 0.3F) d.light(mid.add(n.scale(0.6 * face)), 5, 0x9CC4D8, 0.35F * full);
        }

        /** 縁の一点。崩れる時は上から落ちて裾へ溜まる */
        private void rim(FxDraw.Node o, float th, float r, float z, float low, float fall) {
            float x = Mth.cos(th) * r, y = Mth.sin(th) * r;
            y -= fall * (y + R) * (0.85F + 0.35F * Mth.sin(th * 3));
            put(o, x * (1 + 0.22F * fall), Math.max(low + 0.03F, y), z);
        }

        private float ripple(float x, float y, float a) {
            float h = 0.03F * Mth.sin(x * 2.3F + a * 0.05F) * Mth.sin(y * 1.9F - a * 0.04F);
            for (Ring q : rings) {
                float t = a - q.born, r = Mth.sqrt((x - q.x) * (x - q.x) + (y - q.y) * (y - q.y)), front = t * 0.16F;
                if (t >= 0 && t < 26) h += q.power * 0.22F * Mth.sin((r - front) * 9) * (float) Math.exp(-Math.abs(r - front) * 2.2F) * (1 - t / 26F);
            }
            return h;
        }

        /** 鏡に映る敵の姿。面にぴたりと貼りつき、近づくほど濃くなる */
        private void reflect(FxDraw d, Vec3 mid, Vec3 eye, float face, float partial, float a, float full) {
            LivingEntity who = e.owner();
            int left = 3;
            float turn = (float) Math.toDegrees(Math.atan2(n.x, n.z));
            for (LivingEntity t : c.level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(mid, 18, 6, 18))) {
                if (t == who || who != null && Allies.isAlly(who, t) || t.isInvisible() || t.getBbHeight() > 3.4F) continue;
                Vec3 off = t.getPosition(partial).subtract(mid);
                float depth = (float) off.dot(n) * face, x = (float) off.dot(side);
                if (depth < 0.2F || depth > 9 || Math.abs(x) > 1.2F + depth * 0.7F) continue;
                if (left-- <= 0) break;
                float far = Mth.clamp(depth / 9, 0, 1), k = Mth.lerp(far, 1.0F, 0.50F) * Math.min(1, 1.9F / t.getBbHeight()), sx = Mth.clamp(x * Mth.lerp(far, 1, 0.45F), -1.0F, 1.0F), sy = Mth.lerp(far, -1.72F, -1.05F);
                FxCapture cap = FxCapture.entity(t, partial);
                if (cap.isEmpty()) continue;
                float shake = 0.05F * Math.min(1, stir) * Mth.sin(a * 0.9F);
                d.at(mid.add(side.scale(sx + shake)).add(n.scale(0.12 * face)).add(0, sy, 0)).face(n).scale(k, k, -0.03F).rotY(-turn).captured(FxStyle.ghost(cap.texture).ramp(UTSUSHI).heat(0.95F).glow(0).bloom(0).lit(0.2F).soft(0).bias(0.12F).alpha(full * Mth.lerp(far, 0.92F, 0.50F)), cap);
            }
        }
    }

    /** 映し返す: 面に当たった所から波紋が走り、弾の来た向きへ飛沫の花が開く */
    private static void shine(FxContext c) {
        for (Mirror m : LIVE) if (m.near(c.pos, R + 1)) m.ring(c.pos, c.scale);
        float s = 0.55F + 0.35F * c.scale;
        for (int k = -1; k <= 1; k += 2) {
            Vec3 way = c.dir.scale(k);
            Mizu.drops(c, 0.05F).at(c.pos.add(way.scale(0.15))).sphere(0.12F).dir(way, 42).speed(0.16F, 0.44F * s + 0.1F).burst(k > 0 ? 18 : 6);
        }
        FxStyle claw = Mizu.claws(6, 0.02F), star = FxStyle.flare().ramp(Mizu.SHIZUKU).glow(0.8F).bloom(0.5F);
        c.draw(11, (d, t, age) -> {
            float r = s * (0.25F + 0.85F * CoreCurve.out((age + 1) / 6F));
            d.at(c.pos).standOn(c.dir).lathe(claw.erode(CoreCurve.smooth((t - 0.2F) / 0.8F)), 36, 4, (u, v, o) -> o.set(r * (0.45F + 0.60F * v), s * (0.75F * v - 0.35F * v * v) * (1 - 0.5F * t), 1, 1));
            if (age < 4) d.billboard(star, c.pos.add(c.dir.scale(0.2)), s * (1.1F - 0.25F * age), 20 + age * 12);
        });
        c.light(5, 0xBFE8F0, 1.1F * c.scale, 7);
        FxScreen.shake(0.10F * c.scale, 5, c.pos, 12);
    }

    /** 映った己の姿が歩み出て、肩から打ち込み、水に戻る */
    private static void clone(FxContext c) {
        if (!(c.entity() instanceof LivingEntity t)) return;
        for (Mirror m : LIVE) if (m.near(c.pos, R + 2)) m.ring(new Vec3(c.pos.x, c.pos.y + t.getBbHeight() * 0.55, c.pos.z), 1.5F);
        FxCapture cap = FxCapture.entity(t, 1);
        if (cap.isEmpty()) return;
        float strike = c.param(0, 5), h = t.getBbHeight(), turn = (float) Math.toDegrees(Math.atan2(c.dir.x, c.dir.z)) + t.yBodyRot;
        double gap = Math.max(0.2, c.target.subtract(c.pos).horizontalDistance() - 0.55 - t.getBbWidth() * 0.4);
        Vec3 side = new Vec3(c.dir.z, 0, -c.dir.x), end = c.pos.add(c.dir.scale(gap));
        FxStyle body = FxStyle.ghost(cap.texture).ramp(UTSUSHI).heat(1.15F).glow(0.03F).bloom(0.05F).lit(0.2F).soft(0).alpha(0.94F), shell = FxStyle.ghost(cap.texture).ramp(Mizu.SHIZUKU).glow(0.10F).bloom(0.1F).fresnel(1, 0.35F).soft(0).bias(0.05F);
        FxStyle fist = Mizu.claws(3, 0.06F).edge(0.16F, 0), edge = Mizu.lines(1.6F, 0.6F, -0.08F, 0).heat(1.5F).edge(0.2F, 0.15F), sheet = Mizu.lines(1.6F, 0.8F, -0.06F, 0).heat(1.0F).edge(0.06F, 0.12F);
        c.draw(22, (d, tt, age) -> {
            float go = age < strike - 1.5F ? 0.42F * CoreCurve.out(age / (strike - 1.5F)) : Mth.lerp(CoreCurve.out((age - strike + 1.5F) / 2F), 0.42F, 1), melt = CoreCurve.in((age - strike - 3) / 9F), er = CoreCurve.smooth((age - strike - 4) / 10F);
            float lean = Mth.lerp(CoreCurve.smooth(go * 1.6F - 0.6F), -9, 24) * (1 - melt), thick = 0.05F + 0.95F * Math.min(1, age / 3F);
            Vec3 at = c.pos.lerp(end, go);
            for (int k = 0; k < 2; k++) {
                float fat = k == 0 ? 1 : 1.05F;
                d.at(at).face(c.dir).rotX(lean).scale(fat * (1 + 0.7F * melt), fat * (1 - 0.88F * melt), fat * thick * (1 + 0.7F * melt)).rotY(turn - (float) Math.toDegrees(Math.atan2(c.dir.x, c.dir.z))).captured((k == 0 ? body : shell).erode(er), cap);
            }
            // 鏡と背中をつなぐ水の尾
            if (age < strike + 5) d.at(c.pos).cloth(sheet.erode(0.54F + 0.46F * CoreCurve.smooth((age - strike) / 6F)), 10, 6, (u, v, o) -> {
                float q = u * go, y = h * (0.5F + (v - 0.5F) * (0.95F - 0.45F * u)), w = (float) gap * q;
                o.set((float) (c.dir.x * w), y * (1 - 0.12F * Mth.sin(u * Mth.PI)), (float) (c.dir.z * w));
                float x = 0.22F * Mth.sin(v * 7 + age * 0.6F) * Mth.sin(u * Mth.PI);
                o.x += (float) side.x * x;
                o.z += (float) side.z * x;
            });
            // 打ち込みの弧
            if (age >= strike - 1 && age < strike + 8) {
                float q = age - strike + 1, open = CoreCurve.out(q / 3F), wear = CoreCurve.smooth((q - 2.5F) / 6F);
                for (int i = 0; i < 2; i++) {
                    int k = i;
                    d.at(at.add(0, h * 0.62F, 0)).face(c.dir).rotZ(-28).cloth((i == 0 ? fist : edge).erode(wear), 22, 3, (u, v, o) -> {
                        float an = (u - 0.75F) * 2.7F * open + 0.3F, r = 1.05F + (k == 0 ? 0.62F : 0.26F) * v * Mth.sin(Mth.PI * Mth.clamp(u, 0.02F, 0.98F));
                        o.set(Mth.sin(an) * r, k == 0 ? 0.03F : 0, Mth.cos(an) * r);
                    });
                }
            }
        });
        Mizu.drops(c, 0.045F).at(c.pos.add(0, h * 0.5, 0)).sphere(0.4F).dir(c.dir, 36).speed(0.10F, 0.28F).burst(12);
        c.after((int) strike, () -> {
            Vec3 at = end.add(c.dir.scale(0.6)).add(0, h * 0.6, 0);
            Mizu.crown(c, at, c.dir.add(0, 0.35, 0).normalize(), 0.8F, 4, true);
            FxScreen.shake(0.16F, 6, at, 12);
        });
        c.after((int) strike + 9, () -> {
            double y = Targets.groundY(c.level, end.x, end.y + 0.5, end.z, 1, 3);
            Vec3 g = new Vec3(end.x, Double.isNaN(y) ? end.y : y, end.z);
            Mizu.ripple(c, g, 2.4F, 0, 22);
            Mizu.wet(c, g, Mizu.UP, 0.9F, 160);
            Mizu.drops(c, 0.045F).at(g.add(0, 0.3, 0)).ring(0.4F, 0.3F).upward(50).speed(0.06F, 0.20F).burst(14);
        });
    }
}
