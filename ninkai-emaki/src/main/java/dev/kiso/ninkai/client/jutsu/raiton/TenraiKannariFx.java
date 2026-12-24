package dev.kiso.ninkai.client.jutsu.raiton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Bakuen;
import dev.kiso.ninkai.client.fx.stage.Glow;
import dev.kiso.ninkai.client.fx.stage.Sky;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.ChargeFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** 雷遁・天雷神鳴の見た目。背に雷神の連太鼓が灯り、放つと太鼓は空へ昇って雷神の背へ渡る。奥義の場面は {@link RaijinFx} */
final class TenraiKannariFx {
    private static final int BLUE = 0x8FC4FF;
    /** 暗雲。稲光で内側から照らされた時だけ青白くなる */
    private static final FxRamp CLOUD = FxRamp.stops(0F, 0x0E1022, 0.16F, 0x1A1E38, 0.32F, 0x272D4C, 0.48F, 0x363E64, 0.66F, 0x5A6699, 0.84F, 0x9CB2EA, 1F, 0xE6F0FF);
    /** 雷の色: 藍紫 → 青 → 白 */
    static final FxRamp RAI = FxRamp.stops(0F, 0x0B0A2A, 0.2F, 0x2A2390, 0.42F, 0x4A5CF0, 0.62F, 0x6FB4FF, 0.82F, 0xCDEBFF, 1F, 0xFFFFFF);
    /** 太鼓の胴: 漆の濃藍 */
    private static final FxRamp LACQUER = FxRamp.stops(0F, 0x080814, 0.5F, 0x1B1C46, 0.8F, 0x3A3F92, 1F, 0x8C9CF0);
    private static final int DRUMS = 8;

    private TenraiKannariFx() {}

    static void register() {
        ChargeFx.register("raiton/tenrai_kannari", TenraiKannariFx::gather);
        FxRegistry.register("raiton/tenrai_kannari/call", TenraiKannariFx::call);
        FxRegistry.register("raiton/tenrai_kannari/pin", TenraiKannariFx::pin);
        FxRegistry.register("raiton/tenrai_kannari/strike", TenraiKannariFx::strike);
    }

    private static FxStyle bolt() {
        return FxStyle.strip().ramp(RAI).heat(1.15F).bloom(1.1F).soft(0);
    }

    // ------------------------------------------------------------ 雷神の連太鼓

    /** 術者の背（一人称では視界の縁）に輪をなす8つの太鼓。lit=灯った数、beat=打たれた瞬間の強さ */
    private static final class Drums {
        private final FxStyle body = FxStyle.tile("flow", "noise").uvA(3, 0.5F).calm(0.72F).ramp(LACQUER).glow(0).bloom(0).lit(0.35F).soft(0);
        private final FxStyle band = FxStyle.tile("flow", "noise").uvA(3, 0.3F).calm(0.7F).ramp(FxRamp.GOLD).heat(0.9F).glow(0).bloom(0.1F).lit(0.35F).soft(0);
        private final FxStyle skin = FxStyle.sprite("drum_tomoe").ramp(RAI).soft(0), halo = FxStyle.glow().ramp(RAI).heat(0.85F).bloom(0.6F).soft(0);
        private final FxStyle wave = FxStyle.ring(0.86F, 0.12F).ramp(RAI).bloom(1).soft(0), hoop = FxStyle.strip().ramp(RAI).heat(0.7F).bloom(0.5F).soft(0).alpha(0.8F), arc = bolt();
        private final Vec3[] at = new Vec3[DRUMS];
        /** 輪ごと運ぶ量（放った後、空へ昇っていく） */
        Vec3 drift = Vec3.ZERO;

        void draw(FxDraw d, Entity e, boolean fp, float age, float lit, float beat, float show) {
            if (e == null || show <= 0.01F) return;
            float partial = d.partial(), turn = fp ? 0 : age * 0.8F;
            Vec3 look, right, up, mid;
            float rx, ry, size;
            if (fp) {
                Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
                look = new Vec3(cam.getLookVector());
                up = new Vec3(cam.getUpVector());
                right = new Vec3(cam.getLeftVector()).scale(-1);
                mid = cam.getPosition().add(look.scale(3.0)).add(up.scale(-0.30));
                rx = 2.75F;
                ry = 1.85F;
                size = 0.29F;
            } else {
                float yaw = Mth.rotLerp(partial, e.yRotO, e.getYRot()) * Mth.DEG_TO_RAD;
                look = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
                up = new Vec3(0, 1, 0);
                right = new Vec3(-look.z, 0, look.x);
                mid = e.getPosition(partial).add(0, 1.55, 0).subtract(look.scale(0.62));
                rx = ry = 1.55F;
                size = 0.33F;
            }
            for (int i = 0; i < DRUMS; i++) {
                // 一人称は上半分の弧に並べて、手元と的をふさがない
                float an = (fp ? -98 + i * 28 : i * 45 + turn) * Mth.DEG_TO_RAD, open = 0.55F + 0.45F * show;
                at[i] = mid.add(right.scale(Mth.sin(an) * rx * open)).add(up.scale(Mth.cos(an) * ry * open));
            }
            for (int i = 0; i < DRUMS; i++) at[i] = at[i].add(drift);
            Vec3 face = fp ? look.scale(-1) : look;
            for (int i = 0; i < DRUMS; i++) {
                float on = CoreCurve.clamp(lit - i), hit = on > 0 ? (float) Math.exp(-Math.max(0, lit - i - 0.2F) * 3.2F) * Math.min(1, on * 5) : 0;
                float flash = Math.max(hit, beat), s = size * show * (1 + 0.16F * flash);
                Vec3 p = at[i];
                if (on > 0) d.billboard(halo.alpha((0.30F + 0.6F * flash) * on), p, s * 2.6F, 0);
                d.at(p).standOn(face).rotY(i * 40).move(0, -s * 0.42F, 0);
                d.lathe(body, 18, 5, (u, v, o) -> o.set(s * (0.90F + 0.16F * Mth.sin(v * Mth.PI)), s * 0.84F * v, 1, 0.75F + 0.5F * on));
                d.cylinder(band, s * 0.99F, s * 0.99F, s * 0.10F).move(0, s * 0.74F, 0).cylinder(band, s * 0.99F, s * 0.99F, s * 0.10F);
                skin.heat(0.55F + 0.75F * on + 0.9F * flash).glow(0.05F + 0.35F * on).bloom(0.1F + 0.7F * on);
                // 皮は両面。三つ巴がゆっくり回る
                for (int side = -1; side <= 1; side += 2) {
                    Vec3 q = p.add(face.scale(side * s * 0.44F));
                    d.at(q).face(face.scale(side)).rotZ(side * age * (1.2F + 2 * on) + i * 30).quad(skin, s * 1.86F, s * 1.86F);
                    if (flash > 0.05F) d.at(q).face(face.scale(side)).quad(wave.alpha(flash), s * (2.2F + 3.2F * (1 - flash)), s * (2.2F + 3.2F * (1 - flash)));
                }
                if (on > 0.5F && (i + 1 < DRUMS || !fp && lit >= DRUMS)) {
                    if (lit > i + 1 || i + 1 == DRUMS) d.bolt(arc.alpha(0.9F), p, at[(i + 1) % DRUMS], size * 0.10F, 0.16F, 1, (int) (age / 2) * 13 + i);
                }
            }
            if (!fp) d.at(mid).standOn(face).ring(hoop, rx * (0.55F + 0.45F * show) - 0.02F, rx * (0.55F + 0.45F * show) + 0.02F);
        }
    }

    /** 渦を巻く雷雲。積乱雲の塊が3本の腕をなして目のまわりを回り、稲光のそばの塊だけが内側から光る */
    private static final class Vortex {
        private static final int ARMS = 4, STEPS = 14, PUFFS = ARMS * STEPS;
        private final FxStyle deck = FxStyle.tile("smoke", "noise").uvA(4, 1).scrollA(0.0015F, 0).uvB(3, 0.8F).scrollB(0.0025F, 0).calm(0.72F).ramp(CLOUD).glow(0).bloom(0).lit(0).soft(3).edge(0, 0.42F).edgeSoft(0.36F);
        private final FxStyle puff = FxStyle.sprite("smoke_poof").ramp(CLOUD).glow(0).bloom(0.10F).lit(0).soft(2);
        private final FxStyle mist = FxStyle.sprite("mist_loop").ramp(CLOUD).glow(0).bloom(0).lit(0).soft(3);
        private final FxStyle inside = FxStyle.glow().ramp(RAI).heat(0.8F).bloom(0.5F).soft(3), arc = bolt();

        void draw(FxDraw d, Vec3 at, float size, float age, float k, float lit, int seed) {
            if (k <= 0.01F) return;
            // 奥の暗い天蓋。塊の隙間を埋める
            d.at(at.add(0, size * 0.10, 0)).lathe(deck.erode(1 - 0.80F * k).heat(0.34F + 0.5F * lit), 36, 6, (u, v, o) -> {
                o.set(size * (0.16F + 0.98F * v), size * 0.10F * v * (1 + 0.3F * Mth.sin(u * 4 * Mth.TWO_PI + age * 0.03F)), 1, 1);
                o.du = v * 0.5F;
            });
            d.billboard(inside.alpha(k * (0.18F + 0.82F * Math.min(1, lit))), at.add(0, size * 0.06, 0), size * 0.50F, 0);
            // 稲光の居場所。数tickごとに飛び移る
            int slot = seed + (int) (age / 4F) * 31;
            float beat = 1 - age / 4F % 1F, fa = hash(slot) * Mth.TWO_PI, fr = size * (0.30F + 0.45F * hash(slot + 7));
            double fx = Math.sin(fa) * fr, fz = Math.cos(fa) * fr;
            // 外の高い塊から、目のそばで垂れ下がる塊へ。下から見て手前になる順
            for (int j = STEPS - 1; j >= 0; j--) {
                for (int arm = 0; arm < ARMS; arm++) {
                    int n = j * ARMS + arm;
                    float q = (j + 0.5F) / STEPS, w = hash(seed + n * 3 + 1), born = CoreCurve.clamp(k * 1.9F - q * 0.9F);
                    if (born <= 0.02F) continue;
                    float an = arm * Mth.TWO_PI / ARMS + q * 4.4F + w * 0.35F + age * (0.050F - 0.030F * q), rad = size * (0.17F + 0.86F * (float) Math.pow(q, 0.85)) * (0.90F + 0.24F * hash(seed + n * 5 + 2));
                    double x = Math.sin(an) * rad, z = Math.cos(an) * rad, y = size * (-0.13F + 0.17F * q + 0.05F * (w - 0.5F));
                    float spot = (float) Math.exp(-((x - fx) * (x - fx) + (z - fz) * (z - fz)) / (size * size * 0.045)) * beat;
                    float bright = 0.36F + 0.10F * w + 0.70F * lit * (1.15F - 0.45F * q) + 0.75F * spot * k, big = size * (0.205F + 0.150F * q) * (0.85F + 0.35F * w) * (0.6F + 0.4F * born);
                    puff.frame(6.5F + 2.2F * w + 0.8F * Mth.sin(age * 0.06F + n)).heat(bright).erode(1 - born);
                    d.billboard(puff, at.add(x, y, z), big, w * 70 - 35);
                    // 塊と塊のあいだを霧でつなぎ、岩のような硬さを消す
                    if (n % 2 == 0) d.billboard(mist.frame((age * 0.5F + w * 32) % 32).heat(bright * 1.25F).alpha(0.75F * born), at.add(x * 0.96, y - size * 0.03, z * 0.96), big * 1.45F, w * 360 + age * 0.6F);
                }
            }
            // 雲の腹を走る稲妻
            if (k > 0.5F && beat > 0.35F) {
                Vec3 p = at.add(fx * 0.5, -size * 0.17, fz * 0.5), q = at.add(Math.sin(fa + 0.9) * size * 0.74, -size * 0.10, Math.cos(fa + 0.9) * size * 0.74);
                d.bolt(arc.alpha(beat), p, q, size * 0.012F, 0.16F, 4, slot);
                if (hash(slot + 3) > 0.4F) d.bolt(arc, p, at.add(Math.sin(fa - 1.1) * size * 0.60, -size * 0.12, Math.cos(fa - 1.1) * size * 0.60), size * 0.009F, 0.18F, 3, slot + 5);
            }
        }
    }

    private static float hash(int n) {
        return Mth.frac(Mth.sin(n * 12.9898F) * 43758.547F);
    }

    // ------------------------------------------------------------ 溜め: 雲を呼び、掌へ雷を落とし続ける

    private static void gather(FxContext c, List<FxNode> nodes, ChargeFx.Level level) {
        Entity e = c.entity();
        boolean fp = FxAnchor.firstPerson(e), mine = c.mine();
        FxAnchor palms = c.bone("palms");
        FxPose p = new FxPose();
        Vec3 sky = c.pos.add(0, 17, 0);
        // 空は溜めるほど嵐になる。溜めが終われば自分で戻る（放てば RaijinFx の空へ引き継ぐ）
        Sky storm = Stage.sky(c.pos, 140, RaijinFx.ARASHI, 14, 4, 24).glowAt(sky);
        Glow lamp = Stage.shine(() -> palms.resolve(1, p) ? p.pos().add(0, 0.3, 0) : c.pos.add(0, 2.4, 0), 14, BLUE, 0.6F, 8, 4, 10);
        nodes.add(c.every(6000, i -> {
            storm.power = 0.35F + 0.55F * level.at(1);
            storm.hold(4);
            lamp.power = 0.5F + 0.9F * level.at(1);
            lamp.hold(4);
        }));
        Vortex vortex = new Vortex();
        nodes.add(c.draw(-1, (d, t, age) -> vortex.draw(d, sky, 15F, age, CoreCurve.smooth(age / 16F), hash(Mth.floor(age / 3F)) > 0.72F ? 1 : 0.12F, c.raw.seed())));
        // 連太鼓: 溜めるごとに1つずつ灯る。灯るたびに稲妻が走る
        Drums drums = new Drums();
        nodes.add(c.draw(-1, (d, t, age) -> drums.draw(d, e, fp, age, level.at(d.partial()) * DRUMS, 0, CoreCurve.back(age / 9F))));
        int[] lit = {0};
        nodes.add(c.every(600, i -> {
            int n = (int) (level.at(1) * DRUMS);
            if (n <= lit[0]) return;
            lit[0] = n;
            NkSounds.play(c.level, c.pos.add(0, 1.5, 0), "raiton.tenrai_kannari.drum", 0.9F, 0.86F + n * 0.045F);
            FxScreen.shake(0.10F + 0.025F * n, 6, c.pos, 14);
            if (mine) FxScreen.flash(0xBFD4FF, 0.05F + n * 0.012F, 4);
        }));
        // 掌の間に育つ雷の玉
        FxStyle orb = FxStyle.sprite("bolt_orb").ramp(RAI).glow(1).bloom(1.2F).soft(0).front().bias(0.05F);
        FxStyle halo = FxStyle.glow().ramp(RAI).heat(0.8F).bloom(0.7F).soft(0).front();
        FxStyle arc = bolt();
        float u = fp ? 0.34F : 1F;
        nodes.add(c.draw(-1, (d, t, age) -> {
            if (!palms.resolve(d.partial(), p)) return;
            FxDraw o = d.anchor(p);
            float k = level.at(d.partial()), s = u * (0.16F + 0.30F * k);
            Vec3 at = p.pos().add(0, u * 0.2, 0);
            o.billboard(halo.alpha(0.6F + 0.4F * k), at, s * 3.4F, 0);
            o.billboard(orb.frame((age * 1.2F) % 16), at, s * 1.25F, age * 9);
            for (int i = 0; i < 4; i++) {
                float a = (Mth.floor(age / 2F) * 2.4F + i * 1.57F), b = i * 2.1F + Mth.floor(age / 2F);
                Vec3 q = at.add(Mth.cos(a) * s * 1.9, Mth.sin(b) * s * 1.5, Mth.sin(a) * s * 1.9);
                o.bolt(arc, at, q, s * 0.09F, 0.24F, 1, (int) (age / 2) * 7 + i);
            }
            o.light(at, fp ? 2.6F : 11F, BLUE, 1.2F + 3F * k);
        }));
        // 雲から掌へ。溜まるほど太く、間隔が詰まる
        for (int i = 0; i < 12; i++) {
            int n = i;
            nodes.add(c.after(6 + Math.round(i * 8.5F - i * i * 0.28F), () -> {
                if (!palms.resolve(1, p)) return;
                Vec3 hand = e == null ? c.pos.add(0, 2.4, 0) : e.position().add(0, e.getBbHeight() + 0.55, 0);
                float w = 0.05F + n * 0.013F;
                double ang = c.rand(0, 6.28F), rr = c.rand(0.5F, 4.5F);
                Vec3 from = sky.add(Math.cos(ang) * rr, 0, Math.sin(ang) * rr);
                nodes.add(c.draw(6, (d, t, age) -> {
                    if (t > 0.35F && t < 0.5F) return;
                    d.bolt(bolt().alpha(1 - t * t), from, hand, w, 0.10F, 4, (int) (age / 2) + n * 13 + c.raw.seed());
                    d.light(from, 18, BLUE, 3 * (1 - t));
                }));
                nodes.add(c.emit("bolt_spark").ramp(RAI).glow(1).bloom(1).at(hand).sphere(0.2F).outward().speed(0.10F, 0.3F).gravity(0.02F).drag(0.92F).life(6, 13).size(0.08F, 0.18F).burst(7));
                FxScreen.shake(0.14F + n * 0.02F, 6, hand, 12);
                if (mine) FxScreen.flash(0xCFE4FF, 0.10F + n * 0.01F, 4);
            }));
        }
        // 足元を這う放電と、浮き上がる小石
        nodes.add(c.emit("bolt_crawl").ramp(RAI).glow(1).bloom(0.8F).at(c.pos.add(0, 0.06, 0)).ring(1.2F, 0.8F).flat().speed(0.01F, 0.05F).life(5, 9).size(0.5F, 1.0F).rotation(0, 360).randomStart().rate(0.5F, 600));
        nodes.add(c.emit("rock_pebble").ramp(c.dustRamp(c.pos)).matte().at(c.pos).ring(1.7F, 0.9F).upward(6).speed(0.02F, 0.06F).gravity(-0.0015F).life(26, 44).size(0.04F, 0.09F).alpha(Curve.HOLD_FADE).playSpeed().randomStart()
            .rate(0.8F, 600));
        if (mine) nodes.add(c.every(600, i -> {
            if (i % 5 == 0) FxScreen.mode(FxScreen.Grade.STORM, 10, 8, 14);
        }));
    }

    /** 掌を振り下ろす: 太鼓が一斉に鳴り、輪が空へ昇って雷神の背へ渡る。params[0]=灯っていた割合 */
    private static void call(FxContext c) {
        Entity e = c.entity();
        boolean fp = FxAnchor.firstPerson(e);
        Drums drums = new Drums();
        float n = Math.max(1, c.param(0, 1) * DRUMS);
        Vec3 up = c.target.subtract(c.pos).scale(0.5).add(0, 26, 0);
        c.draw(16, (d, t, age) -> {
            drums.drift = up.scale(CoreCurve.in((age - 3) / 13F));
            drums.draw(d, e, fp, age + 60, n, (float) Math.exp(-age * 0.42F), 1 - 0.7F * CoreCurve.in((t - 0.3F) / 0.7F));
        });
        NkSounds.play(c.level, c.pos.add(0, 1.5, 0), "raiton.tenrai_kannari.drum", 1.3F, 0.72F);
        c.emit("bolt_spark").ramp(RAI).glow(1).bloom(1).at(c.pos.add(0, 1.5, 0).subtract(c.dir.scale(0.6))).ring(1.5F, 0.3F).outward().speed(0.1F, 0.35F).drag(0.9F).life(7, 14).size(0.10F, 0.22F).burst(fp ? 0 : 16);
        if (c.mine()) FxScreen.radialBlur(0.35F, 7);
        RaijinFx.appear(c);
    }

    // ------------------------------------------------------------ 落雷

    /** 縛り雷: 放ってすぐ的へ落ちる細い一筋。痺れさせて、神鳴りを待たせる */
    private static void pin(FxContext c) {
        float s = c.scale;
        Vec3 at = c.pos, sky = at.add(c.rand(-6, 6), 44, c.rand(-6, 6)), mid = at.add(0, 1, 0);
        FxStyle core = bolt().heat(1.25F).bloom(1.4F), side = bolt();
        c.draw(9, (d, t, age) -> {
            float beat = age < 3 ? 1 : age < 4 ? 0.3F : 1 - (age - 4) / 5F;
            int seed = c.raw.seed() + (int) (age / 2);
            d.bolt(core.alpha(beat), sky, at, 0.26F * s * beat + 0.03F, 0.08F, 7, seed);
            d.bolt(side.alpha(beat), sky.add(2, 0, 2), at, 0.09F * s, 0.16F, 4, seed + 41);
            d.light(mid, 18 * s, BLUE, 4 * beat);
        });
        FxStyle flash = FxStyle.sprite("blast_flash").ramp(RAI).heat(1.3F).glow(1).bloom(1.2F).soft(0).bias(0.8F);
        c.draw(6, (d, t, age) -> d.billboard(flash.frameAt(t), mid, 2.6F * s, 12));
        c.emit(FxStyle.spark()).ramp(RAI).glow(1).bloom(1.1F).at(mid).sphere(0.4F).upward(70).speed(0.25F, 0.7F).gravity(0.03F).drag(0.95F).bounce(0.4F).life(10, 22).size(0.03F, 0.07F).sizeCurve(Curve.SHRINK).streak(1.3F).core().burst(26);
        c.emit("dust_kick").ramp(c.dustRamp(at)).matte().at(at.add(0, 0.2, 0)).ring(1.2F * s, 0.5F).outward().speed(0.10F, 0.26F).lift(0.04F).drag(0.88F).life(12, 22).size(0.4F, 0.8F).burst(10);
        FxScreen.shake(0.45F, 9, at, 34);
    }

    private static void strike(FxContext c) {
        float s = c.scale;
        Vec3 at = c.pos, sky = at.add(c.rand(-5, 5), 46, c.rand(-5, 5)), mid = at.add(0, 1.2, 0);
        FxGround g = c.ground(9 * s);
        FxStyle trunk = bolt().heat(1.35F).bloom(1.7F), side = bolt();
        // 幹: 3回瞬いて細く消える
        c.draw(15, (d, t, age) -> {
            float beat = age < 5 ? 1 : age < 6.5F ? 0.25F : age < 10 ? 0.85F : 0.85F * (1 - (age - 10) / 5F);
            int seed = c.raw.seed() + (int) (age / 2.5F);
            d.bolt(trunk.alpha(Math.min(1, beat * 1.2F)), sky, at, 0.62F * s * beat + 0.05F, 0.07F, 9, seed);
            d.bolt(side.alpha(beat), sky.add(3, 0, -2), at, 0.17F * s * beat + 0.02F, 0.14F, 6, seed + 41);
            d.bolt(side, sky.add(-4, 0, 3), at, 0.13F * s * beat + 0.02F, 0.17F, 6, seed + 83);
            d.light(mid, 30 * s, BLUE, 7F * beat);
            d.light(sky, 40, BLUE, 4F * beat);
        });
        // 柱を貫いて広がる衝撃の輪
        FxStyle halo = FxStyle.tile("flow", "noise").uvA(6, 0.5F).scrollA(0.02F, 0).uvB(4, 1).calm(0.4F).ramp(RAI).heat(1.3F).glow(0.8F).bloom(0.9F).edge(0, 0.5F).soft(0);
        for (int i = 0; i < 4; i++) {
            int q = i;
            c.draw(i, 13, (d, t, age) -> {
                float k = s * (0.8F + (4.6F - q * 0.7F) * CoreCurve.out(t));
                d.at(at.add(0, s * (2.2 + q * 3.4), 0)).rotX(6 * (q % 2 == 0 ? 1 : -1)).cylinder(halo.erode(0.10F + 0.90F * t * t), k, k * 1.12F, s * (0.9F - 0.6F * t));
            });
        }
        // 光の柱
        FxStyle pillar = FxStyle.tile("flow", "noise").uvA(3, 1).scrollA(0, -0.2F).uvB(2, 1).scrollB(0.03F, -0.12F).ramp(RAI).heat(1.9F).bloom(1.2F).edge(0, 0.6F);
        c.draw(11, (d, t, age) -> d.at(at).rotY(age * 30).cylinder(pillar.erode(CoreCurve.smooth(t)), 1.9F * s * (1 - t * 0.5F), 1.2F * s * (1 - t), 40));
        // 白 → 空色 → 藍 → 墨の雲
        Bakuen.saku(c, at, 7.4F * s, Bakuen.RAI);
        // 地を這って広がる雷。3回、だんだん遠くへ
        for (int wave = 0; wave < 3; wave++) {
            int w = wave;
            c.after(1 + wave * 7, () -> {
                int arms = 8 + w * 2;
                float len = s * (4.2F + w * 2.1F), off = c.rand(0, 6.28F);
                c.draw(9, (d, t, age) -> {
                    float grow = CoreCurve.out(age / 3.5F);
                    int seed = c.raw.seed() + w * 101 + (int) (age / 2);
                    for (int i = 0; i < arms; i++) {
                        double a = off + i * Math.PI * 2 / arms + Mth.sin(i * 7.3F) * 0.25;
                        Vec3 prev = lay(g, at, a, 0.4);
                        for (int k = 1; k <= 3; k++) {
                            Vec3 next = lay(g, at, a + Mth.sin(i * 3.1F + k * 2.2F + w) * 0.16, 0.4 + (len - 0.4) * grow * k / 3.0);
                            d.bolt(side.alpha(1 - t * t), prev, next, 0.10F * s * (1.25F - k * 0.28F), 0.16F, k == 3 ? 2 : 1, seed + i * 17 + k * 5);
                            prev = next;
                        }
                    }
                    d.light(mid, 16 * s, BLUE, 2.6F * (1 - t));
                });
                c.emit("bolt_crawl").ramp(RAI).glow(1).bloom(0.9F).at(at.add(0, 0.12, 0)).ring(len * 0.7F, 0.6F).flat().stick().speed(0.04F, 0.1F).life(6, 12).size(0.7F, 1.5F).rotation(0, 360).randomStart()
                    .burst(8);
            });
        }
        c.debris(at.add(0, 0.4, 0), UP, 0.8F, 0.85F, Math.round(34 * s), 0.42F);
        // 焼け焦げと、赤く残るひび
        c.decal(FxStyle.glow().ramp(FxRamp.INK).glow(0).bloom(0).lit(0.8F).alpha(0.9F), at, 7.0F * s, 0, 500);
        // 焼きついた三つ巴。青く燃えてから墨になる
        c.decal(FxStyle.sprite("drum_tomoe").ramp(FxRamp.INK).glow(0).bloom(0).lit(0.9F).heat(0.4F), at, 5.6F * s, 20, 460);
        c.decal(FxStyle.sprite("drum_tomoe").ramp(RAI).heat(1.1F).glow(1).bloom(1), at, 5.6F * s, 20, 70);
        c.decal(FxStyle.sprite("rock_crack_3").ramp(FxRamp.INK).glow(0).bloom(0).lit(1).frame(11.9F), at, 8.0F * s, c.rand(0, 360), 500);
        c.decal(FxStyle.tile("crack", "noise").uvA(2.2F, 2.2F).uvB(1.5F, 1.5F).ramp(RAI).heat(1.5F).glow(1).bloom(1), at, 7.4F * s, c.rand(0, 360), 60);
    }

    private static final Vec3 UP = new Vec3(0, 1, 0);

    /** 中心から角度 a、距離 r の地面すれすれの点 */
    private static Vec3 lay(FxGround g, Vec3 at, double a, double r) {
        double x = at.x + Math.cos(a) * r, z = at.z + Math.sin(a) * r;
        return new Vec3(x, g.height(x, z) + 0.14, z);
    }
}
