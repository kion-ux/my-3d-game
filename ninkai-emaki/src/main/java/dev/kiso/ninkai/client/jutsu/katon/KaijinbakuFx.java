package dev.kiso.ninkai.client.jutsu.katon;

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
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.Hands;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 火遁・灰燼爆の見た目。
 * 題: 囲炉裏の「埋み火」。灰をかぶって眠る炭が、火打ちのひと鳴りで目を覚まし、灰の山ごと爆ぜる。
 * 流れ: 口から灰の塊が転がり出て低く広がる → 雲の割れ目が赤く息づき、火の粒が明滅 → カチッ → 手前から奥へ割れ目が赤熱し赤い筋が走る → 塊が順に橙の火の玉へ膨れ上がる → 黒く冷えて崩れ、灰が雪のように降る。
 * 見せ場: 半分がもう炎、半分がまだ赤く割れた灰、の1枚。
 */
final class KaijinbakuFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** 灰: 濃い鼠 → 鼠 → 桜鼠 → 灰白。少し温かい */
    static final FxRamp ASH = FxRamp.stops(0F, 0x413A3A, 0.16F, 0x565050, 0.36F, 0x756D69, 0.60F, 0x958C85, 0.82F, 0xB0A79E, 1F, 0xCDC4B8);
    /** 埋み火: 塊の割れ目（影の色）だけが赤熱し、面は焦げた灰のまま */
    private static final FxRamp EMBER = FxRamp.stops(0F, 0xFFD070, 0.09F, 0xFF8A26, 0.19F, 0xDE380E, 0.29F, 0x6E1A12, 0.38F, 0x5E5350, 0.60F, 0x958C85, 0.82F, 0xB0A79E, 1F, 0xCDC4B8);
    /** 爆炎: 割れ目は焦げ茶、面は朱から山吹 */
    private static final FxRamp BLAZE = FxRamp.stops(0F, 0x0F090A, 0.13F, 0x2A1A19, 0.26F, 0x4B302B, 0.38F, 0x99260F, 0.54F, 0xF0561A, 0.72F, 0xFF9A2E, 0.88F, 0xFFD872, 1F, 0xFFF7D6);
    private static final int LOBES = 40, FUSE = 8;

    private KaijinbakuFx() {}

    static void register() {
        FxRegistry.registerEntity("katon/kaijinbaku/cloud", (JutsuZone e) -> new Cloud(e));
        FxRegistry.register("katon/kaijinbaku/flint", KaijinbakuFx::flint);
        FxRegistry.register("katon/kaijinbaku/blast", KaijinbakuFx::blast);
    }

    private static final class Lobe {
        Vec3 home;
        float size, seed, born, tone, front;
        double depth;
        Vec3 now = Vec3.ZERO;
    }

    private static final class Cloud extends BodyFx<JutsuZone> {
        private final Lobe[] lobes = new Lobe[LOBES];
        private final Lobe[] order;
        private final FxStyle ash = FxStyle.sprite("smoke_loop").ramp(ASH).matte().lit(0.85F).soft(0.7F);
        private final FxStyle ember = FxStyle.sprite("smoke_loop").ramp(EMBER).glow(0.35F).bloom(0.6F).soft(0.7F).bias(0.03F);
        private final FxStyle blaze = FxStyle.sprite("smoke_loop").ramp(BLAZE).glow(0.22F).bloom(0.45F).soft(0.5F).bias(0.05F);
        private final FxStyle vein = FxStyle.strip().ramp(Homura.SPARKS).heat(0.85F).bloom(0.9F).soft(0).bias(1.1F);
        private final FxStyle run = Homura.fire(BLAZE, 0.6F, 2.4F, 0.12F).heat(1.45F).edge(0.25F, 0.10F).glow(0.5F).bloom(0.8F).bias(0.9F).soft(0), spark = FxStyle.flare().ramp(Homura.SPARKS).heat(1.05F).bloom(0.9F).bias(1).soft(0);
        private final FxPath path = new FxPath();
        private final Vec3 mouth, fwd;
        private final float r;
        private int lit = -1;
        private boolean quiet;

        Cloud(JutsuZone e) {
            super(e);
            LivingEntity o = e.owner();
            Vec3 c0 = e.position();
            r = 4.6F;
            boolean fp = o != null && FxAnchor.firstPerson(o);
            Vec3 m = o == null ? c0.add(0, 1.2, 0) : Hands.MOUTH.of(o);
            Vec3 f = new Vec3(c0.x - m.x, 0, c0.z - m.z);
            fwd = f.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : f.normalize();
            mouth = fp ? m.add(fwd.scale(0.7)).add(0, -0.55, 0) : m.add(fwd.scale(0.15));
            FxGround g = FxGround.around(e.level(), c0, r + 1);
            Random q = new Random(e.seed());
            for (int i = 0; i < LOBES; i++) {
                Lobe l = lobes[i] = new Lobe();
                float k = (i + 0.5F) / LOBES, rr = r * 0.94F * (float) Math.sqrt(k), an = i * 2.39996F + q.nextFloat() * 0.5F;
                double x = c0.x + Mth.cos(an) * rr, z = c0.z + Mth.sin(an) * rr;
                // 外ほど低く小さい。奥行きのある饅頭形に
                float dome = 1 - k * k;
                // 大きな塊3つ、中くらい13、残りは裂け目を埋める小さな塊。粒をそろえると石の山に見える
                boolean big = i < 3;
                if (big) {
                    float s0 = i * 2.1F + q.nextFloat() * 0.7F;
                    x = c0.x + Mth.cos(s0) * r * 0.42F;
                    z = c0.z + Mth.sin(s0) * r * 0.42F;
                }
                l.size = big ? 2.15F + 0.45F * q.nextFloat() : i < 16 ? 1.15F + 0.45F * q.nextFloat() : 0.50F + 0.42F * q.nextFloat();
                double gy = g.height(x, z);
                l.home = new Vec3(x, big ? gy + 0.85 + 0.35 * i : gy + l.size * 0.42 + dome * (0.10 + 1.15 * q.nextFloat()), z);
                l.seed = q.nextFloat() * 40;
                l.tone = 0.80F + 0.13F * (float) (l.home.y - gy) + 0.12F * q.nextFloat();
                l.front = (float) ((x - c0.x) * fwd.x + (z - c0.z) * fwd.z);
                l.born = 1.2F * q.nextFloat() + (r + l.front) * 0.45F;
            }
            order = lobes.clone();
            LoopSound.follow(e, "katon.kaijinbaku.loop", 0.9F, () -> !quiet && !e.ending()).fade(8, 6);
        }

        /** 手前から奥へ進む爆発の時刻（着火から） */
        private float burst(Lobe l) {
            return FUSE + (l.front + 2.7F) * 1.25F + l.seed % 3 - 1;
        }

        @Override
        protected void update() {
            if (lit < 0 && e.fxParam() > 0.5F) {
                lit = age;
                quiet = true;
            }
            if (age < 9) {
                // 口から転がり出る灰の帯
                c.emit("smoke_billow").ramp(ASH).matte().lit(0.85F).soft(0.4F).at(mouth).dir(fwd.add(0, -0.10, 0).normalize(), 10).speed(0.35F, 0.62F).drag(0.90F).gravity(0.006F).slide().life(16, 26)
                    .size(0.30F, 0.50F).sizeCurve(Curve.of(0, 0.35F, 0.4F, 1, 1, 1.5F)).erode(Curve.of(0, 0, 0.4F, 0.1F, 1, 1)).spin(-4, 4).burst(2);
                c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.7F).at(mouth).dir(fwd, 16).speed(0.4F, 0.8F).drag(0.92F).gravity(0.02F).life(8, 18).size(0.025F, 0.045F).sizeCurve(Curve.SHRINK).streak(1).burst(3);
            }
            if (lit >= 0 && age - lit < 5) {
                // 走る火の先頭からこぼれる火の粉
                for (int k = -1; k <= 1; k++) c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.9F).bias(0.5F).at(over(k * 2.1F, (age - lit + 0.5F) / 4.5F)).upward(70).speed(0.12F, 0.34F).gravity(0.02F).drag(0.93F).life(8, 18).size(0.03F, 0.055F).sizeCurve(Curve.SHRINK).streak(1.2F).burst(5);
            }
            if (e.ending() || lit >= 0 || age < 8) return;
            // 輪郭の外へ流れる灰のベールと、舞い落ちる灰片
            if (age % 2 == 0) {
                Lobe l = lobes[3 + c.random.nextInt(LOBES - 3)];
                Vec3 out = l.home.subtract(e.position()).multiply(1, 0, 1).normalize();
                c.emit("mist_loop").ramp(ASH).matte().lit(0.8F).heat(0.95F).soft(1.2F).at(l.home.add(out.scale(0.4)).add(0, 0.1 + 0.5 * c.random.nextFloat(), 0)).dir(out.add(0, 0.12, 0), 24).speed(0.025F, 0.06F).drag(0.97F).life(30, 48).size(1.1F, 1.9F).sizeCurve(Curve.of(0, 0.6F, 1, 1.35F)).alpha(0.42F, Curve.PUFF).playSpeed().randomStart().spin(-1, 1).burst(1);
            }
            Vec3 above = e.position().add(c.rand(-5.4F, 5.4F), c.rand(2.4F, 3.6F), c.rand(-5.4F, 5.4F));
            c.emit(FxStyle.disc()).ramp(ASH).matte().heat(0.35F + 0.6F * c.random.nextFloat()).at(above).sphere(0.6F).dir(new Vec3(0, -1, 0), 40).speed(0.012F, 0.035F).turbulence(0.007F, 0.4F).drag(0.985F).gravity(0.0007F).stick().life(50, 90).size(0.022F, 0.050F).alpha(Curve.HOLD_FADE).burst(2);
            // 微かな火の粒が雲の面で明滅する
            for (int i = 0; i < 2; i++) {
                Lobe l = lobes[c.random.nextInt(LOBES)];
                c.emit(FxStyle.glow()).ramp(Homura.SPARKS).glow(1).heat(0.62F).bloom(0.9F).bias(0.9F).at(l.now).sphere(l.size * 0.75F, 0.3F).upward(50).speed(0.004F, 0.02F).turbulence(0.004F, 0.6F).life(10, 26).size(0.035F, 0.075F)
                    .alpha(Curve.of(0, 0, 0.2F, 1, 0.45F, 0.25F, 0.7F, 1, 1, 0)).burst(1);
            }
            // 縁からこぼれる薄い灰
            if (age % 3 == 0) {
                Lobe l = lobes[LOBES - 1 - c.random.nextInt(14)];
                Vec3 out = l.home.subtract(e.position()).multiply(1, 0, 1).normalize();
                c.emit("smoke_billow").ramp(ASH).matte().lit(0.85F).soft(0.5F).at(l.home.add(0, -0.2, 0)).dir(out, 20).speed(0.03F, 0.06F).drag(0.96F).life(26, 40).size(0.45F, 0.7F).sizeCurve(Curve.of(0, 0.4F, 1, 1.3F)).erode(Curve.of(0, 0.15F, 1, 1)).alpha(0.85F, Curve.HOLD_FADE).spin(-2, 2).burst(1);
            }
        }

        /** 雲の背をたどる道。lane=横のずれ、v=手前から奥へ 0..1 */
        private Vec3 over(float lane, float v) {
            float z = Mth.lerp(v, -r, r), h = 1 - Math.min(1, (z * z + lane * lane) / (r * r * 1.15F));
            return e.position().add(fwd.scale(z)).add(-fwd.z * lane, 0.35 + 2.45 * Math.sqrt(Math.max(0, h)), fwd.x * lane);
        }

        @Override
        public void render(FxDraw d, float partial) {
            float t = age - 1 + partial, end = e.fade(partial), k = lit < 0 ? -1 : t - lit + 1;
            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            for (Lobe l : lobes) {
                float g = CoreCurve.out((t - l.born) / 11F);
                Vec3 a = mouth.lerp(l.home, g).add(0, -0.5 * Mth.sin(g * Mth.PI) * 0.6, 0);
                float w = t * 0.05F + l.seed;
                l.now = a.add(Mth.sin(w) * 0.10, Mth.sin(w * 1.3F + 1) * 0.08 + (1 - g) * 0.1, Mth.cos(w * 0.8F) * 0.10);
                l.depth = l.now.distanceToSqr(cam);
            }
            java.util.Arrays.sort(order, (a, b) -> Double.compare(b.depth, a.depth));
            for (Lobe l : order) {
                float g = Mth.clamp((t - l.born) / 11F, 0, 1);
                if (g <= 0) continue;
                float s = l.size * (0.22F + 0.78F * CoreCurve.back(g)) * (1 + 0.035F * Mth.sin(t * 0.11F + l.seed)), rot = l.seed * 57 + t * (l.seed % 2 < 1 ? 0.5F : -0.5F) + (1 - g) * 160;
                float frame = Mth.frac(t / 46F + l.seed * 0.37F);
                float up = 0, out = end, boom = k < 0 ? -1 : k - burst(l);
                if (boom >= 0) {
                    // 膨れ上がって火の玉になり、黒く冷えながら昇って崩れる
                    float pop = boom < 2.2F ? 1 + 0.75F * CoreCurve.out(boom / 2.2F) : 1.75F - 0.20F * CoreCurve.smooth((boom - 2.2F) / 5) + 0.012F * boom;
                    float heat = boom < 2 ? 1.36F : 1.36F * (float) Math.exp(-(boom - 2) * 0.095F), gone = CoreCurve.smooth((boom - 6 - l.seed % 5) / 20F);
                    if (gone >= 0.99F) continue;
                    d.billboard(blaze.frameAt(frame).heat(Math.max(0.27F, heat)).glow(0.22F * Math.min(1, heat)).bloom(0.32F * Math.min(1, heat)).erode(gone).alpha(1), l.now.add(0, 0.045 * boom + 0.0012 * boom * boom, 0), s * pop, rot + boom * 2);
                    continue;
                }
                float wave = k < 0 ? 0 : CoreCurve.smooth((k - (l.front + r) * 0.55F) / 4F);
                d.billboard(ash.frameAt(frame).heat(l.tone).erode(out).alpha(1), l.now.add(0, up, 0), s, rot);
                float breath = 0.55F * (float) Math.pow(Math.max(0, Mth.sin(t * 0.085F + l.seed * 3)), 3) * g;
                float glow = Math.max(breath, wave);
                if (glow > 0.03F && out < 0.6F) d.billboard(ember.frameAt(frame).heat(l.tone * (1 - 0.42F * wave)).glow(0.25F + 0.35F * wave).erode(out).alpha(glow * (1 - out)), l.now, s * (1 + 0.04F * wave), rot);
            }
            if (k >= 0 && k < 8) {
                // 前触れ: 端から端へ3tで火が走り抜ける
                float head = Math.min(1, k / 3.6F), rear = CoreCurve.clamp((k - 2.2F) / 5F);
                for (int j = -1; j <= 1; j++) {
                    path.clear();
                    for (int i = 0; i <= 14; i++) {
                        float v = Mth.lerp(i / 14F, rear, head);
                        Vec3 p = over(j * 2.1F + 0.35F * Mth.sin(v * 9 + j * 2), v);
                        path.add(p.x, p.y, p.z, 0.20F * (0.25F + 0.75F * i / 14F) * (1 - rear), 1);
                    }
                    d.ribbon(run, path);
                    if (head < 1) d.billboard(spark, path.point(14), 0.55F, k * 40);
                }
            }
            if (k >= 0 && k < 17) {
                // 雲の中を赤い筋が駆け抜ける
                int beat = (int) (k * 0.7F);
                float front = k * 0.95F - r;
                for (int i = 0; i < LOBES; i++) {
                    Lobe a = lobes[i], b = lobes[(i * 7 + 5 + beat) % LOBES];
                    if (Math.abs(a.front - front) > 1.6F || b.front < a.front - 0.5F || a.home.distanceToSqr(b.home) > 11 || k > burst(a)) continue;
                    d.bolt(vein.heat(0.80F + 0.3F * Mth.frac(k * 0.7F + i * 0.3F)), a.now.add(0, a.size * 0.35, 0), b.now.add(0, b.size * 0.35, 0), 0.055F, 0.24F, 1, e.seed() + i * 31 + beat);
                }
                d.light(e.position().add(fwd.scale(front * 0.7)).add(0, 1, 0), 8, 0xFF3A18, 2.2F);
            } else if (lit < 0) {
                d.light(e.position().add(0, 0.8, 0), 6, 0xC83A20, 0.55F * (1 - end) * CoreCurve.smooth(t / 14F) * (0.8F + 0.2F * Mth.sin(t * 0.085F)));
            }
        }
    }

    // ------------------------------------------------------------ 歯を鳴らして飛ばす火花

    private static void flint(FxContext c) {
        boolean fp = c.entity() != null && FxAnchor.firstPerson(c.entity());
        Vec3 from = c.pos.add(c.dir.scale(fp ? 0.45 : 0.1)).add(0, fp ? -0.22 : 0, 0), to = c.target;
        FxStyle line = FxStyle.strip().ramp(Homura.SPARKS).heat(1).bloom(0.8F).soft(0).bias(0.02F), under = FxStyle.strip().ramp(Homura.SPARKS).heat(0.42F).glow(0.12F).bloom(0.25F).soft(0);
        FxStyle flash = FxStyle.flare().ramp(Homura.SPARKS).heat(1.2F).bloom(1).soft(0);
        int seed = c.random.nextInt(1000);
        c.draw(7, (d, t, age) -> {
            Homura.needles(d, under, line, from, null, 0, 0, 9, fp ? 0.34F : 0.55F, fp ? 0.008F : 0.018F, age / 7F, seed);
            if (age < 2.5F) d.billboard(flash.alpha(1 - age / 2.5F), from, (fp ? 0.30F : 0.65F) * (1 + age * 0.2F), 20);
            d.light(from, 5, 0xFFB060, 2.4F * (1 - t));
        });
        // 尾を引く一粒が雲へ飛び込む
        FxStyle head = FxStyle.glow().ramp(Homura.SPARKS).heat(1.2F).bloom(1).soft(0).bias(0.6F);
        c.draw(7, (d, t, age) -> {
            float h = Math.min(1, age / 3.2F), q = CoreCurve.clamp((age - 2.2F) / 4F);
            FxPath p = new FxPath();
            for (int i = 0; i <= 10; i++) {
                float v = Mth.lerp(i / 10F, q, h);
                Vec3 a = from.lerp(to, v);
                p.add(a.x, a.y + Mth.sin(v * Mth.PI) * 0.35, a.z, 0.06F * i / 10F * (1 - q), 1);
            }
            d.ribbon(line, p);
            if (h < 1) d.billboard(head, p.point(10), 0.22F, 0);
        });
        c.after(3, () -> {
            c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.9F).bias(0.6F).at(to).sphere(0.2F).speed(0.2F, 0.5F).drag(0.9F).life(8, 16).size(0.03F, 0.06F).sizeCurve(Curve.SHRINK).streak(1.2F).burst(14);
        });
    }

    // ------------------------------------------------------------ 爆発の一つ

    private static void blast(FxContext c) {
        float s = c.scale;
        boolean core = c.param(0, 0) > 0.5F;
        Vec3 g = c.pos, mid = g.add(0, 0.8 * s, 0);
        // 塗りの爆炎の胴。噴き上がりのふくらみが塊ごとに違う
        FxStyle body = FxStyle.sprite("blast_round").ramp(BLAZE).glow(0.25F).bloom(0.5F).soft(0.5F).bias(0.3F);
        int n = core ? 6 : 3;
        for (int i = 0; i < n; i++) {
            float a = i * 2.4F + c.rand(0, 1), rr = i == 0 ? 0 : s * c.rand(0.6F, 1.1F), z = c.rand(0, 360), sz = s * (i == 0 ? 1.9F : c.rand(1.0F, 1.5F));
            Vec3 at = mid.add(Mth.cos(a) * rr, c.rand(-0.2F, 0.7F) * s, Mth.sin(a) * rr);
            FxStyle b = body.copy();
            c.draw(i, 15, (d, t, age) -> d.billboard(b.frameAt(0.10F + 0.85F * (float) Math.pow(t, 0.8)).heat(1.12F - 0.70F * t), at.add(0, 0.05 * age, 0), sz * (0.55F + 0.55F * CoreCurve.out(age / 3)), z));
        }
        // 焼けた炭が黒煙の尾を引いて飛び出す
        FxStyle tail = FxStyle.tile("smoke", "noise").uvA(1, 1.4F).uvB(1, 1.1F).warp(0.3F).ramp(FxRamp.stops(0F, 0x140C0C, 0.45F, 0x3A2C2A, 0.8F, 0x6E5A52, 1F, 0x9A867A)).matte().edge(0.42F, 0.30F).edgeSoft(0.25F).erode(0.22F).soft(0.2F);
        c.emit("rock_chip_1").ramp(EMBER).glow(0.4F).bloom(0.5F).at(mid).sphere(0.3F).upward(68).speed(0.34F * s, 0.72F * s).gravity(0.045F).drag(0.975F).bounce(0.25F).life(24, 42).size(0.07F, 0.13F).tumble().spin(-20, 20).trail(tail, 0.22F, 7).burst(core ? 11 : 3);
        c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.9F).at(mid).sphere(0.3F).upward(80).speed(0.3F, 0.9F * s).gravity(0.03F).drag(0.95F).life(12, 26).size(0.03F, 0.06F).sizeCurve(Curve.SHRINK).streak(1.3F).burst(core ? 26 : 9);
        // 低く走る灰の輪
        FxGround ground = c.ground(5 * s);
        FxStyle ring = FxStyle.tile("smoke", "noise").uvA(8, 1).uvB(6, 1).scrollA(0, -0.02F).ramp(ASH).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.4F);
        c.draw(16, (d, t, age) -> {
            float k = s * (1.0F + 3.0F * CoreCurve.out(t));
            d.groundRing(ring.erode(0.10F + 0.90F * t).alpha(0.9F), g, k * 0.68F, k * 1.05F, 0.75F * s * (1 - t) + 0.05F, ground);
        });
        c.draw(9, (d, t, age) -> {
            d.light(mid, 6 + 4 * s, 0xFF7A2C, 3.2F * (1 - t) * (1 - t));
            if (core) d.warpRing(mid, 8, t, 0.22F, 1.3F * (1 - t));
        });
        c.decal(FxStyle.glow().ramp(Homura.SOOT).glow(0).bloom(0).lit(0.7F).alpha(0.42F), g, 2.2F * s, 0, 260);
        c.debris(g.add(0, 0.2, 0), UP, 0.9F, 0.34F * s, core ? 16 : 5, 0.17F);
        FxScreen.shake(core ? 0.75F : 0.22F, core ? 16 : 6, g, core ? 28 : 14);
        if (!core) return;
        FxScreen.flash(0xFF9A50, 0.16F * FxScreen.near(g, 26), 4);
        // 冷えた黒煙がひとかたまり立ち、灰が雪のように降る
        c.emit("smoke_billow").ramp(FxRamp.stops(0F, 0x0E0A0B, 0.35F, 0x2B2322, 0.62F, 0x574A46, 0.85F, 0x8A4A30, 1F, 0xFF9A48)).glow(0.05F).bloom(0.1F).lit(0.8F).soft(0.8F).at(mid.add(0, 0.8, 0)).sphere(1.1F).upward(24).speed(0.07F, 0.16F).drag(0.95F).gravity(-0.002F)
            .life(38, 62).size(0.85F, 1.35F).sizeCurve(Curve.of(0, 0.4F, 0.3F, 0.9F, 1, 1.35F)).heat(Curve.of(0, 1.3F, 0.2F, 0.85F, 1, 0.65F)).erode(Curve.of(0, 0.05F, 0.5F, 0.12F, 1, 1)).spin(-1.5F, 1.5F).after(5).burst(7);
        c.emit(FxStyle.disc()).ramp(ASH).matte().heat(0.75F).at(g.add(0, 4.2, 0)).box(4.6F, 1.0F, 4.6F).dir(new Vec3(0, -1, 0), 30).speed(0.02F, 0.05F).turbulence(0.006F, 0.35F).drag(0.98F).gravity(0.0008F).stick().life(70, 120).size(0.025F, 0.055F).alpha(Curve.HOLD_FADE).after(16).rate(2.2F, 26);
    }
}
