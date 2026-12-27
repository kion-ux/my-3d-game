package dev.kiso.ninkai.client.jutsu.katon;

import static dev.kiso.ninkai.jutsu.pack.katon.Mandoue.*;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.Sky;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.ChargeFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.jutsu.CastState;
import dev.kiso.ninkai.jutsu.JutsuRank;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 題: 静けさ。手燭の一灯から、地を埋める千の和蝋燭へ。息ひとつで闇になり、芯を離れた火が金の針に変わる。
 * 流れ: 指の火で手燭をともす → 灯が灯を呼んで波のように広がる(溜め) → 炎がそろって敵へお辞儀 → ふっ(5)、真っ暗、煙の筋だけ → 針が宙に並ぶ(8-14) → 止め絵 → 四方から縫う(17-28) → 糸が張る → 端から燃える(38-43) → 手燭の最後の灯をつまんで消す(58)。
 */
final class MandoueFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final SkyTone YAMI = SkyTone.of(0x030409, 0x080A18, 0x1C1B34).cloud(0.22F, 0x05060C, 0x20223E).stars(0.45F).glow(0xFF9A40, 0.10F).land(0x5E6298, 0.58F, 0.13F).dim(0.74F);
    /** 灯: 芯のまわりは暗い朱、腹は金、中は白 */
    private static final FxRamp HI = FxRamp.stops(0F, 0x3A0E06, 0.30F, 0xB8420E, 0.52F, 0xFF9A28, 0.72F, 0xFFCF62, 0.90F, 0xFFF2BC, 1F, 0xFFFFF6);
    private static final FxRamp ROU = FxRamp.stops(0F, 0x140A08, 0.10F, 0x3A2014, 0.34F, 0x9A6E46, 0.60F, 0xE2C08C, 0.82F, 0xFFEBC4, 1F, 0xFFFBEA);
    private static final FxRamp KIN = FxRamp.stops(0F, 0x4A2206, 0.35F, 0xC8811E, 0.62F, 0xFFC850, 0.84F, 0xFFEFB0, 1F, 0xFFFFFF);
    private static final FxRamp KEMURI = FxRamp.stops(0F, 0x1A1C30, 0.5F, 0x6A6E90, 1F, 0xC4C8E0);
    /** 絵の中の芯の高さ（背の違う4本） */
    private static final float[] SHIN = {36F / 40, 27F / 40, 20F / 40, 32F / 40};
    private static final Map<Integer, Nohara> LIVE = new HashMap<>();

    private MandoueFx() {}

    static void register() {
        ChargeFx.register("katon/mandoue", MandoueFx::tomosu);
        FxRegistry.register("katon/mandoue/fuki", MandoueFx::fuki);
        FxRegistry.register("katon/mandoue/nuu", MandoueFx::nuu);
    }

    private static float hash(int n) {
        return Hanabi.hash(n);
    }

    // ------------------------------------------------------------ 灯の野

    /** 術者のまわりの千の灯。溜めで広がり、息で消え、針になる */
    private static final class Nohara {
        final LivingEntity who;
        final FxContext c;
        final Vec3 o, first;
        final int n;
        final float[] x, y, z, r, tall, lit;
        final byte[] kind;
        final FxModel stand = new FxModel("jutsu/shokudai"), hand = new FxModel("jutsu/teshoku");
        final FxStyle standSkin, handSkin;
        final Sky sky;
        Vec3 to;
        float now = 1.2F, bow;
        /** 吹いた時刻(age)。負ならまだ */
        float blown = -1;
        int age, serial;
        boolean over;

        Nohara(FxContext c, LivingEntity who, Vec3 o) {
            this.c = c;
            this.who = who;
            this.o = o;
            serial = CastState.of(who).serial;
            left = FxAnchor.bone(who, "hand_l");
            index = FxAnchor.bone(who, "hand_r");
            n = 1500;
            x = new float[n];
            y = new float[n];
            z = new float[n];
            r = new float[n];
            tall = new float[n];
            lit = new float[n];
            kind = new byte[n];
            FxGround g = FxGround.around(c.level, o, FAR + 1);
            int seed = who.getId() * 17;
            for (int i = 0; i < n; i++) {
                float q = FAR * Mth.sqrt((i + 6F) / (n + 6F)), a = i * 2.39996F + (hash(seed + i) - 0.5F) * 0.9F / Math.max(1, q * 0.35F);
                q += (hash(seed + i * 3 + 1) - 0.5F) * 0.55F;
                x[i] = (float) o.x + Mth.cos(a) * q;
                z[i] = (float) o.z + Mth.sin(a) * q;
                y[i] = (float) g.height(x[i], z[i]) - 0.02F;
                r[i] = q;
                float h = hash(seed + i * 7 + 5);
                // 百本に一本は背の高い燭台。残りは背がまちまち
                kind[i] = (byte) (i % 97 == 30 ? 4 : i * 7 % 4);
                tall[i] = 0.24F + 0.17F * h * h + 0.05F * hash(seed + i * 11);
                lit[i] = Math.abs(y[i] - o.y) > 5 || q < 1.1F ? -2 : -1;
            }
            Vec3 f = Vec3.directionFromRotation(0, who.getYRot()), e = o.add(f.scale(0.95)).add(-f.z * -0.42, 0, f.x * -0.42);
            first = new Vec3(e.x, g.height(e.x, e.z), e.z);
            to = o.add(f.scale(8));
            standSkin = stand.plain().lit(0.8F);
            handSkin = hand.plain().lit(0.75F);
            standSkin.solid(true);
            handSkin.solid(true);
            sky = Stage.sky(o, 70, YAMI, 3, -1, 26);
            sky.power = 0;
        }

        float wick(int i) {
            return kind[i] == 4 ? 1.62F : SHIN[kind[i]] * tall[i] * 2;
        }

        /** 吹き消される時刻。術者から外へ走る */
        float out(int i) {
            return blown < 0 ? 1E9F : blown + r[i] * 0.20F;
        }

        void start() {
            LIVE.put(who.getId(), this);
            LoopSound.follow(who, "katon.mandoue.yura", 0.8F, () -> blown < 0 && !over).fade(14, 2);
            FxNode paint = c.draw(-1, (d, t, a) -> {
                if (!over) render(d, a);
            });
            FxNode[] clock = new FxNode[1];
            clock[0] = c.every(-1, t -> {
                tick(t);
                if (!over) return;
                paint.kill();
                clock[0].kill();
            });
        }

        /** 放った時からの時刻 */
        float since(float a) {
            return blown < 0 ? -100 : a - blown + FUKI;
        }

        void tick(int t) {
            age = t;
            CastState st = CastState.of(who);
            boolean charging = st.phase == CastState.Phase.CHARGE && st.serial == serial;
            float level = charging ? st.charge() : 0, u = since(age);
            if (blown < 0) {
                // 灯は、手燭が地に置かれてから広がる
                float want = age < 8 ? 0 : Math.min(reach(level), 1.2F + (age - 8) * 1.1F);
                now = Math.max(now, now + (want - now) * 0.5F);
                bow += ((charging ? level * level : 0) - bow) * 0.2F;
                sky.power = Math.max(sky.power, Math.min(0.80F, age * 0.03F) * (0.55F + 0.45F * level));
                if (!charging && ++idle > 5 || !who.isAlive() || who.isRemoved()) {
                    quiet = true;
                    blown = age;
                }
            } else sky.power += ((quiet ? 0 : 1) - sky.power) * 0.5F;
            for (int i = 0; i < n; i++) if (lit[i] == -1 && r[i] <= now && blown < 0) lit[i] = age + hash(i * 3) * 1.6F;
            int end = quiet ? FUKI + 22 : KESU + 14;
            if (u >= (quiet ? FUKI : KESU + 1) && !ended) {
                ended = true;
                sky.end();
            }
            if (u >= end || age > 420) {
                over = true;
                LIVE.remove(who.getId(), this);
            }
        }

        private int idle;
        private boolean quiet, ended;

        /** 放つ。灯の輪は、溜めの分だけ一気に開ききる */
        void blow(float reach, Vec3 spot) {
            blown = age + FUKI;
            to = spot;
            if (reach > now) for (int i = 0; i < n; i++) if (lit[i] == -1 && r[i] <= reach) lit[i] = age - 1 + r[i] / reach * 2.5F;
            now = Math.max(now, reach);
        }

        Vec3 wickAt(int i) {
            return new Vec3(x[i], y[i] + wick(i), z[i]);
        }

        // ---- 針

        static boolean needle(int i) {
            return i % 3 == 1;
        }

        static float shoot(int i) {
            return HARI + 9 * hash(i * 13 + 2);
        }

        /** 宙に浮いた針の場所。芯を離れて昇り、敵を囲んで止まる */
        Vec3 hover(int i, float u) {
            float k = CoreCurve.out(CoreCurve.clamp((u - FUKI - r[i] * 0.20F - 1.5F) / 7.5F)), h = hash(i * 5 + 3);
            return new Vec3(x[i], y[i] + wick(i) + k * (0.7F + 2.3F * h * h) + 0.04 * Mth.sin(u * 0.5F + i), z[i]);
        }

        void render(FxDraw d, float a) {
            Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
            Vec3 eye = cam.getPosition(), look = Vec3.directionFromRotation(0, cam.getYRot()), face = look.scale(-1), right = new Vec3(-look.z, 0, look.x);
            float u = since(a), fade = CoreCurve.smooth((u - (quiet ? FUKI + 6 : KESU + 2)) / 11F);
            float inhale = u < -50 ? 0 : CoreCurve.smooth(u / (FUKI - 1F));
            for (int i = 0; i < n; i++) {
                if (lit[i] < 0 || a < lit[i]) continue;
                float b = a - lit[i], grow = CoreCurve.back(b / 3.5F), off = a - out(i);
                boolean fire = off < 0;
                double px = x[i], py = y[i] - (1 - grow) * tall[i] * 1.6F - 0.5F * fade, pz = z[i];
                float w = wick(i);
                if (kind[i] == 4) {
                    d.at(new Vec3(px, py, pz)).litFrom(new Vec3(px, py + 1, pz)).face(face);
                    stand.draw(d, 1, standSkin.erode(fade));
                } else d.at(new Vec3(px, py + tall[i], pz)).face(face).quad(body.frame(kind[i]).heat(fire ? 1.04F : 0.62F).lit(fire ? 0.25F : 0.9F).erode(fade), tall[i] * 0.35F, tall[i]);
                Vec3 q = new Vec3(px + (kind[i] == 4 ? 0.01 : 0), py + w, pz);
                float ox = (float) (x[i] - o.x) / r[i], oz = (float) (z[i] - o.z) / r[i], outward = (float) (ox * right.x + oz * right.z);
                if (off < 1.8F) {
                    float pop = CoreCurve.back((b - 1.5F) / 3), gone = fire ? 0 : off / 1.8F;
                    if (pop <= 0) continue;
                    double tx = to.x - x[i], tz = to.z - z[i], tl = Math.max(0.5, Math.sqrt(tx * tx + tz * tz));
                    float lean = (float) ((tx * right.x + tz * right.z) / tl) * 44 * bow + 5 * Mth.sin(a * 0.33F + i * 1.9F);
                    if (inhale > 0) lean = Mth.lerp(inhale, lean, -outward * 48);
                    if (!fire) lean = outward * 84;
                    float hh = (kind[i] == 4 ? 0.19F : 0.105F + 0.05F * hash(i * 17)) * pop * (1 + 0.07F * Mth.sin(a * 0.9F + i * 2.7F)) * (1 + 1.6F * gone);
                    d.at(q).face(face).rotZ(-lean).move(0, hh * 0.86F, 0).quad(flame.frame((a * 0.6F + i * 1.3F) % 8).heat(1.22F).alpha(1 - gone), hh * 0.6F, hh);
                    if (i % 2 == 0 && fire) d.billboard(halo.heat(0.72F).alpha(0.30F * pop), q.add(0, 0.08, 0), 0.40F, 0);
                } else {
                    // 焦げた芯の赤と、まっすぐ立つ煙
                    float k = off - 1.8F;
                    if (k < 17) d.billboard(ember.alpha(1 - k / 17), q, 0.07F, 0);
                    if (i % 4 == 0 && k < 34) {
                        PATH.clear();
                        float len = (0.35F + 1.15F * hash(i * 3 + 2)) * CoreCurve.out(k / 14), al = 0.55F * (1 - CoreCurve.smooth((k - 12) / 22F));
                        for (int j = 0; j <= 6; j++) {
                            float v = j / 6F;
                            PATH.add(q.x + 0.10 * v * Mth.sin(v * 7 - a * 0.22F + i), q.y + len * v + k * 0.012, q.z + 0.10 * v * Mth.cos(v * 6 - a * 0.19F + i * 2), 0.012F + 0.045F * v, al * (1 - v * 0.8F));
                        }
                        d.ribbon(smoke, PATH);
                    }
                }
            }
            hari(d, u, eye);
            tebi(d, a, u, face, right, fade);
            // 灯の野の明るさ。吹けば内から消える
            for (int j = 0; j < 11; j++) {
                float rr = j == 0 ? 0 : now * (j % 2 == 0 ? 0.80F : 0.45F), an = j * 1.257F;
                float on = (u < -50 ? 1 : a - blown > rr * 0.20F ? 0 : 1) * CoreCurve.clamp((a - 8 - rr) / 6F);
                if (on > 0) d.light(o.add(Mth.cos(an) * rr, 0.9, Mth.sin(an) * rr), 5.5F + now * 0.14F, 0xFFA348, on * (1.15F + 0.12F * Mth.sin(a * 0.7F + j * 2)));
            }
        }

        private void hari(FxDraw d, float u, Vec3 eye) {
            if (u < FUKI || u > HARI + 10) return;
            for (int i = 0; i < n; i++) {
                if (!needle(i) || lit[i] < 0 || u >= shoot(i)) continue;
                float e = FUKI + r[i] * 0.20F + 1.2F, k = u - e;
                if (k < 0) continue;
                float turn = CoreCurve.smooth((k - 2.5F) / 6), glint = (float) Math.exp(-Math.pow((u - HARI + 3.2F - r[i] * 0.05F) / 0.9F, 2));
                Vec3 p = hover(i, u), v = UP.lerp(to.add(0, 1.1, 0).subtract(p).normalize(), turn).normalize();
                float len = (0.50F + 0.30F * hash(i * 19)) * CoreCurve.out(k / 5);
                hari(d, p, v, len, eye, 1.0F + 0.12F * turn + 0.8F * glint, 1);
                // 闇に浮く針の一本ずつが、小さな灯にも見える
                d.billboard(halo.heat(0.85F).alpha(0.42F * CoreCurve.clamp(k / 3)), p.add(v.scale(len * 0.4)), 0.24F, 0);
                if (glint > 0.3F && i % 9 == 1) d.billboard(star.alpha(glint), p.add(v.scale(0.2)), 0.34F * glint, 20);
            }
        }

        /** 針一本。元が細く、腹が太く、先が尖る */
        void hari(FxDraw d, Vec3 p, Vec3 v, float len, Vec3 eye, float heat, float alpha) {
            float w = Mth.clamp((float) p.distanceTo(eye) * 0.0034F, 0.024F, 0.085F);
            PATH.clear();
            PATH.add(p.x - v.x * len, p.y - v.y * len, p.z - v.z * len, w * 0.25F, alpha * 0.5F).add(p.x, p.y, p.z, w, alpha).add(p.x + v.x * len, p.y + v.y * len, p.z + v.z * len, w * 0.2F, alpha);
            d.ribbon(gold.heat(heat), PATH);
        }

        /** 手燭: 左手で灯し、足元に置く。最後まで残る一灯 */
        private void tebi(FxDraw d, float a, float u, Vec3 face, Vec3 right, float fade) {
            Vec3 f = Vec3.directionFromRotation(0, who.getPreciseBodyRotation(d.partial()));
            Vec3 wick;
            if (a < 16 && blown < 0) {
                if (!left.resolve(d.partial(), POSE)) return;
                FxDraw h = d.anchor(POSE);
                boolean fp = POSE.view;
                Vec3 g = fp ? new Vec3(0, 0, -1) : f, at = POSE.pos();
                float sz = fp ? 0.52F : 0.85F, on = CoreCurve.back((a - 5) / 2.5F);
                h.at(at).face(g);
                hand.draw(h, sz, handSkin.erode(1 - CoreCurve.clamp(a / 2.5F)));
                wick = at.add(g.scale(7.5 / 16 * sz)).add(0, 7.4 / 16 * sz, 0);
                if (on > 0) tomo(h, wick, fp ? new Vec3(0, 0, 1) : face, sz * 0.24F * on, 4 * Mth.sin(a * 0.4F), a);
                if (a < 9 && index.resolve(d.partial(), POSE2)) {
                    FxDraw q = d.anchor(POSE2);
                    float k = CoreCurve.back(a / 2F) * (1 - CoreCurve.smooth((a - 6) / 2.5F));
                    if (k > 0) tomo(q, POSE2.pos().add(POSE2.forward().scale(fp ? 0.05 : 0.1)), fp ? new Vec3(0, 0, 1) : face, (fp ? 0.09F : 0.15F) * k, 0, a);
                }
                return;
            }
            float sz = 0.85F, drop = CoreCurve.clamp((a - 16) / 1.5F);
            Vec3 dir = first.subtract(o).multiply(1, 0, 1).normalize(), base = first.add(0, 1.3 / 16 * sz - 0.35 * fade + 0.18 * (1 - drop), 0);
            d.at(base.subtract(dir.scale(7.5 / 16 * sz))).litFrom(first.add(0, 0.6, 0)).face(dir);
            hand.draw(d, sz, handSkin.erode(fade));
            wick = base.add(0, 7.4 / 16 * sz, 0);
            float out = (float) ((first.x - o.x) * right.x + (first.z - o.z) * right.z);
            if (!quiet && u < KESU) {
                // 息には伏すが、消えない
                float fall = u < FUKI - 1 ? 0 : (float) Math.exp(-(u - FUKI + 1) * 0.16F);
                tomo(d, wick, face, sz * 0.24F * (1 - 0.35F * fall), 5 * Mth.sin(a * 0.35F) + 75 * out * fall, a);
                d.light(wick.add(0, 0.3, 0), 5.5F, 0xFFA850, 1.3F + 0.1F * Mth.sin(a * 0.8F));
            } else {
                float k = quiet ? u - FUKI : u - KESU;
                if (k < 14) d.billboard(ember.alpha(1 - k / 14), wick, 0.12F, 0);
                PATH.clear();
                for (int j = 0; j <= 8; j++) {
                    float v = j / 8F;
                    PATH.add(wick.x + 0.14 * v * Mth.sin(v * 7 - a * 0.25F), wick.y + 1.5 * v * CoreCurve.out(k / 8), wick.z + 0.14 * v * Mth.cos(v * 6 - a * 0.2F), 0.02F + 0.07F * v, (1 - CoreCurve.smooth(k / 13)) * (1 - v * 0.8F) * 0.8F);
                }
                d.ribbon(smoke, PATH);
            }
        }

        private void tomo(FxDraw d, Vec3 at, Vec3 face, float hh, float lean, float a) {
            d.at(at).face(face).rotZ(-lean).move(0, hh * 0.86F, 0).quad(big.frame(a * 0.55F % 8).heat(1.25F), hh * 0.6F, hh);
            d.billboard(halo2.heat(0.75F).alpha(0.55F), at.add(0, hh * 0.7, 0), hh * 3.2F, 0);
        }

        private final FxAnchor left, index;
        private final FxStyle body = FxStyle.sprite("rousoku").ramp(ROU).glow(0).bloom(0.15F).soft(0).solid(true), flame = FxStyle.sprite("rousoku_hi").ramp(HI).glow(0.55F).bloom(0.9F).lit(0).soft(0), big = flame.copy().front(), halo = FxStyle.glow().ramp(HI).glow(1).bloom(0.4F).soft(0), halo2 = halo.copy().front(),
            ember = FxStyle.glow().ramp(Homura.SPARKS).heat(0.62F).glow(1).bloom(0.8F).soft(0), smoke = FxStyle.strip().ramp(KEMURI).heat(0.8F).glow(0.25F).bloom(0.1F).lit(0.2F).soft(0), gold = FxStyle.strip().ramp(KIN).glow(0.8F).bloom(0.9F).soft(0), star = FxStyle.flare().ramp(KIN).heat(1.5F).glow(1).bloom(1).soft(0);
        private static final FxPath PATH = new FxPath();
        private static final FxPose POSE = new FxPose(), POSE2 = new FxPose();

    }

    private static void tomosu(FxContext c, List<FxNode> nodes, ChargeFx.Level level) {
        if (c.entity() instanceof LivingEntity who) new Nohara(c, who, who.position()).start();
    }

    // ------------------------------------------------------------ ひと息

    private static void fuki(FxContext c) {
        if (!(c.entity() instanceof LivingEntity who)) return;
        Nohara w = LIVE.get(who.getId());
        if (w == null || w.blown >= 0) {
            w = new Nohara(c, who, c.pos);
            w.age = 0;
            w.start();
        }
        Nohara g = w;
        Vec3 spot = c.target, f = c.dir;
        g.blow(c.param(0, NEAR), spot);
        // 息: 口から扇に広がる白い風。灯を順に寝かせていく
        FxAnchor mouth = c.bone("mouth");
        FxStyle breath = FxStyle.tile("wind", "noise").uvA(3, 1).uvB(2, 1).scrollA(-0.10F, 0).warp(0.3F).calm(0.5F).ramp(KEMURI).heat(1.05F).glow(0.25F).bloom(0.2F).edge(0.10F, 0.30F).edgeSoft(0.4F).soft(0.4F);
        c.draw(FUKI - 1, 11, (d, t, age) -> {
            FxPose p = new FxPose();
            if (!mouth.resolve(d.partial(), p)) return;
            Vec3 m = p.view ? Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().add(0, -0.18, 0).add(f.scale(0.3)) : p.pos();
            FxPath q = new FxPath();
            for (int j = -2; j <= 2; j++) {
                q.clear();
                Vec3 v = f.yRot(j * 0.30F);
                float len = 7.5F * CoreCurve.out(age / 7);
                for (int k = 0; k <= 9; k++) {
                    float s = k / 9F;
                    q.add(m.x + v.x * len * s, Mth.lerp(CoreCurve.out(s), m.y, g.o.y + 0.5) + 0.06 * Mth.sin(s * 9 - age + j), m.z + v.z * len * s, 0.05F + 0.55F * s, (1 - s * 0.7F));
                }
                d.ribbon(breath.alpha(0.75F).erode(0.15F + 0.85F * CoreCurve.smooth((t - 0.2F) / 0.8F)), q);
            }
        });
        CutList l = CutList.of(who, JutsuRank.A);
        int s = l.side(spot, 5.5, 8.5, 8, spot.add(0, 1, 0)), s2 = l.side(spot, 3.0, 0.6, -3.4);
        // 一: 灯の中から仰ぐ、息を吹く顔
        l.cut(13).from(l.me(0.85, 0.30, 3.3)).to(l.me(0.45, 0.24, 2.7)).look(l.me(-0.05, 1.25, 0)).fov(0.05F, 0).roll(4, 0);
        // 二: 闇の野を見下ろす。赤い芯の星空から針が起き、一点へ集まる
        l.cut(15).from(l.aim(spot, s * 5.4, 6.8, 8.6)).to(l.aim(spot, s * 4.2, 5.0, 6.6)).look(CutList.at(spot.add(0, 0.8, 0))).fov(0.12F, 0.20F).roll(s * 7, 0);
        // 三: 縫われた敵ごしに、糸の先の術者
        l.cut(24).from(l.aim(spot, s2 * 2.9, 0.75, -3.2)).to(l.aim(spot, s2 * 3.5, 0.95, -4.1)).look(CutList.at(spot.add(0, 1.25, 0))).fov(0.04F, 0.14F).roll(-5, 3).wipe(Sakuga.Wipe.HARAI, 6, 0xD8962C);
        l.out(8);
        l.gaze(0, 4, () -> g.o.add(f.scale(5)).add(0, 0.4, 0), 0.55F).gaze(FUKI + 5, 6, () -> spot.add(0, 2.0, 0), 0.62F).gaze(HARI, 3, () -> spot.add(0, 1.0, 0), 0.75F, 0, 1.2F).gaze(NUI, 5, () -> spot.add(0, 1.0, 0), 0.8F, 2, 1.3F).gaze(MOE, 3, () -> spot.add(0, 1.3, 0), 0.7F, -2, 0).gaze(MOE + 8, 8, () -> g.first, 0.35F).gaze(KESU + 4, 10, null, 0);
        l.play();
        if (!c.mine()) return;
        Stage.quiet(MOE + 6);
        c.after(FUKI + 2, () -> Stage.hush(5));
        c.after(HARI - 3, () -> Sakuga.hold(2, 0.05F));
    }

    // ------------------------------------------------------------ 縫う・燃える

    private static void nuu(FxContext c) {
        if (!(c.entity() instanceof LivingEntity who)) return;
        Nohara g = LIVE.get(who.getId());
        if (g == null) return;
        Entity prey = c.targetEntity();
        int k = (int) c.param(0, 0), all = (int) c.param(1, 1), from = HARI - 1;
        Vec3 spot = c.pos;
        float wide = prey == null ? 0.5F : prey.getBbWidth(), high = prey == null ? 0.4F : prey.getBbHeight();
        FxStyle ito = FxStyle.strip().ramp(KIN).glow(0.85F).bloom(0.7F).soft(0), star = FxStyle.flare().ramp(KIN).heat(1.5F).glow(1).bloom(1).soft(0), dot = FxStyle.glow().ramp(HI).heat(1.2F).glow(1).bloom(1).soft(0);
        FxPath path = new FxPath();
        int[] ids = java.util.stream.IntStream.range(0, g.n).filter(i -> Nohara.needle(i) && g.lit[i] >= 0 && i / 3 % all == k).toArray();
        c.draw(MOE - from + 1, (d, t, age) -> {
            float u = age + from;
            Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), foot = prey == null || !prey.isAlive() ? spot : prey.getPosition(d.partial());
            float burn = CoreCurve.clamp((u - MOE + 7) / 7F), pull = CoreCurve.smooth((u - NUI + 3) / 4), shiver = pull * (1 - burn) * 0.02F;
            for (int n = 0; n < ids.length; n++) {
                int i = ids[n];
                float s = u - Nohara.shoot(i);
                if (s < 0) continue;
                Vec3 a = g.hover(i, Nohara.shoot(i)), b = foot.add((hash(i * 23) - 0.5F) * wide * 0.7F, high * (0.12F + 0.78F * hash(i * 29)), (hash(i * 31) - 0.5F) * wide * 0.7F);
                float go = CoreCurve.clamp(s / 2.2F);
                Vec3 v = b.subtract(a);
                double dist = v.length();
                v = v.scale(1 / Math.max(0.01, dist));
                boolean keep = n % 7 == 0;
                if (go < 1) g.hari(d, a.lerp(b, go), v, 0.75F, eye, 1.5F, 1);
                else if (s < 4) d.billboard(star.alpha(1 - (s - 2.2F) / 1.8F), b.subtract(v.scale(wide * 0.4)), 0.42F * (1 - (s - 2.2F) / 2.4F), i * 40);
                float w = Mth.clamp((float) Math.min(b.distanceTo(eye), a.distanceTo(eye) + 3) * 0.0012F, 0.007F, 0.03F);
                if (!keep) {
                    if (s > 5) continue;
                    // 一瞬だけ残る光の筋
                    path.clear();
                    Vec3 h = a.lerp(b, go), z = a.lerp(b, CoreCurve.clamp((s - 1.2F) / 3.4F));
                    path.add(z, w * 0.3F).add(h, w * 1.5F);
                    d.ribbon(ito.heat(1.1F).alpha(1 - CoreCurve.clamp((s - 2) / 3)), path);
                    continue;
                }
                // 縫い糸: 体を抜けて向こうの地へ留まる。張りつめ、端から燃える
                Vec3 e = b.add(v.multiply(1, 0, 1).scale(1.2 + 1.4 * hash(i * 37)));
                e = new Vec3(e.x, foot.y + 0.02, e.z);
                float thru = CoreCurve.clamp((s - 2.2F) / 1.5F);
                path.clear();
                for (int j = 0; j <= 10; j++) {
                    float q = j / 10F * go;
                    if (q < burn * 0.96F) continue;
                    double sag = 0.55 * (1 - pull) * Math.sin(Math.PI * q) * CoreCurve.clamp((s - 1) / 4) - shiver * Math.sin(q * 26 + u * 5 + i);
                    Vec3 p = a.lerp(b, q);
                    path.add(p.x, p.y - sag, p.z, w, 1);
                }
                if (path.size() > 1) d.ribbon(ito.heat(0.85F + 0.35F * pull + 0.8F * burn).alpha(1), path);
                if (thru > 0) {
                    path.clear();
                    path.add(b, w).add(b.lerp(e, thru), w);
                    d.ribbon(ito, path);
                    if (thru >= 1) d.billboard(dot.alpha(0.8F), e.add(0, 0.04, 0), 0.10F, 0);
                }
                if (burn > 0 && burn < 1) {
                    Vec3 p = a.lerp(b, burn);
                    d.billboard(dot.alpha(1), p, 0.20F + 0.10F * hash((int) (u * 2) + i), 0);
                    if (n % 14 == 0) d.light(p, 3.5F, 0xFFA040, 1.0F);
                }
            }
            // 縫い目が灯る体
            float glow = CoreCurve.clamp((u - HARI - 2) / 10) * (0.7F + 0.6F * burn);
            d.light(foot.add(0, high * 0.6, 0), 4.5F + 3 * burn, 0xFFB450, 1.5F * glow);
        });
        c.every(NUI - from, t -> {
            if (t > 1 && prey != null) c.emit(FxStyle.spark()).ramp(KIN).glow(1).bloom(1).at(prey.position().add(0, high * 0.55, 0)).sphere(wide * 0.6F).outward().speed(0.10F, 0.28F).gravity(0.02F).drag(0.92F).life(5, 11).size(0.015F, 0.035F).streak(1.4F).burst(3);
        });
        c.after(MOE - from, () -> moeru(c, prey == null ? spot : prey.position(), Math.max(1.6F, high), k == 0));
        if (k == 0 && c.mine()) c.after(NUI - from, () -> FxScreen.shake(0.22F, 5, spot, 40));
    }

    /** 糸を伝った火が体に着く。縫い目から花のように噴く */
    private static void moeru(FxContext c, Vec3 at, float high, boolean lead) {
        FxStyle fire = Homura.fire(HI, 3, 1.3F, 0.09F).glow(0.25F).bloom(0.7F), core = FxStyle.glow().ramp(HI).heat(1.5F).glow(1).bloom(1.1F).soft(0), ring = FxStyle.brushRing(0.92F, 0.04F).ramp(KIN).glow(0.75F).bloom(0.7F).soft(0), ray = FxStyle.spokes(17, 0.10F, 0.9F).ramp(KIN).heat(1.2F).glow(1).bloom(0.8F).soft(0);
        float yaw = c.rand(0, 360);
        Vec3 mid = at.add(0, high * 0.5, 0);
        c.draw(17, (d, t, age) -> {
            float k = CoreCurve.out(age / 4), burn = CoreCurve.smooth((age - 4) / 12F);
            d.at(at.add(0, 0.1, 0)).rotY(yaw);
            d.petals(fire.heat(1.45F - 0.7F * t), 9, 0.7F, high * 1.25F * k, 1.5F, 58, 24, 0.5F, 0.5F, burn);
            d.petals(fire.heat(1.7F - 0.7F * t), 6, 0.3F, high * 1.75F * k, 1.4F, 84, -10, 0.4F, 0.6F, burn);
            if (age < 6) {
                d.billboard(core.alpha(1 - age / 6), mid, 2.3F * (0.6F + 0.4F * k), 0);
                d.billboard(ray.turn(age * 0.04F).alpha(1 - age / 6), mid, 4.4F * k, 0);
            }
            if (age < 9) d.billboard(ring.brush(1, 0.3F).heat(1.1F).erode(0.05F + 0.95F * age / 9), mid, 0.8F + 3.6F * CoreCurve.out(age / 9), 0);
            d.light(mid, 12, 0xFFA040, 3.4F * (1 - t) * (1 - t));
        });
        c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(1).at(mid).sphere(0.5F).outward().speed(0.16F, 0.55F).lift(0.08F).gravity(0.02F).drag(0.93F).bounce(0.35F).life(12, 34).size(0.02F, 0.06F).streak(1.4F).burst(44);
        c.emit("fire_ember").ramp(HI).glow(0.7F).bloom(0.6F).at(mid).sphere(0.8F).upward(40).speed(0.04F, 0.14F).lift(0.03F).drag(0.96F).turbulence(0.012F, 0.6F).life(20, 44).size(0.05F, 0.12F).burst(14);
        c.decal(FxStyle.sprite("ink_blot").ramp(Homura.SOOT).glow(0).bloom(0).lit(0.5F).frame(8), at, 2.0F, yaw, 200);
        FxScreen.shake(0.42F, 9, at, 32);
        if (!lead) return;
        Stage.shine(() -> mid, 34, 0xFFA848, 0.9F, 1, 2, 12);
    }
}
