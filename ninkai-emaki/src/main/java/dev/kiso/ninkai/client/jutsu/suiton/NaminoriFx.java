package dev.kiso.ninkai.client.jutsu.suiton;

import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.pack.suiton.Naminori;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 波乗り。
 * 題: 浮世絵の大波。爪を立てて巻き込む波頭の背に、忍びが半身で立つ。
 * 流れ: 地面から水がせり上がって持ち上げる(8) → 速さに応じて波頭が前へ伸び、爪が立つ → 両脇に泡、後ろに二筋の航跡 → 解くと波が崩れて前へ流れる(16)
 * 見せ場: 三人称=横から見た一つの大波。一人称=視界の下の縁で砕け続ける波頭と、両脇を飛び去る飛沫
 */
final class NaminoriFx {
    /** 波を横から見た線（前への距離・高さ）。尾 → 背 → 波頭 → かぶさる先端(tip) → 巻いた内側 → 裾 */
    private record Side(float[][] line, float top, float tip) {}

    /** 外から見る波: 高く立って前へかぶさり、下に空洞を抱えた巻き波 */
    private static final Side CURL = new Side(new float[][] {{-3.9F, 0}, {-2.8F, 0.13F}, {-1.7F, 0.42F}, {-0.8F, 0.84F}, {-0.3F, 0.97F}, {0.45F, 1.00F}, {1.0F, 1.16F}, {1.55F, 1.50F}, {2.15F, 1.86F}, {2.80F, 2.02F}, {3.40F, 1.90F}, {3.82F, 1.55F}, {3.92F, 1.12F}, {3.62F, 1.38F}, {3.10F, 1.52F}, {2.50F, 1.32F}, {2.05F, 0.92F}, {1.80F, 0.45F}, {1.95F, -0.03F}}, 8.7F / 18, 12F / 18);
    /** 乗り手の目で見る波: 低く、行く手を隠さない */
    private static final Side LOWER = new Side(new float[][] {{-3.8F, 0}, {-2.7F, 0.16F}, {-1.6F, 0.50F}, {-0.7F, 0.90F}, {-0.3F, 0.99F}, {0.5F, 1.00F}, {1.1F, 1.16F}, {1.7F, 1.38F}, {2.35F, 1.42F}, {2.85F, 1.24F}, {3.0F, 0.98F}, {2.65F, 1.02F}, {2.0F, 1.00F}, {1.6F, 0.72F}, {1.45F, 0.35F}, {1.9F, -0.03F}}, 7.7F / 15, 10F / 15);
    private static final int COLS = 46;
    /** 巻き波の線の上で、裾の先と同じだけ前に出た所 */
    private static final float BASE = 7.5F / 18;

    private NaminoriFx() {}

    static void register() {
        NaminoriRide.init();
        FxRegistry.registerEntity("suiton/naminori/wave", (JutsuZone e) -> new Wave(e));
        FxRegistry.register("suiton/naminori/bump", c -> Mizu.crown(c, c.pos.subtract(c.dir.scale(0.3)), c.dir.add(0, 0.5, 0).normalize(), c.scale, 4, true));
    }

    private record Mark(Vec3 left, Vec3 right, Vec3 side, float power, int born, boolean cut) {}

    private static final class Wave extends BodyFx<JutsuZone> {
        private final FxStyle glass = Mizu.lines(1.5F, 1.35F, 0.034F, 0).calm(0.45F).heat(0.60F).alpha(0.96F).soft(0.12F), stripe = Mizu.lines(1.5F, 1.35F, 0.034F, 0).heat(1.25F).erode(0.60F).alpha(0.95F);
        private final FxStyle wall = Mizu.lines(1.5F, 0.9F, 0.034F, 0).calm(0.40F).heat(0.62F).alpha(0.97F).soft(0.12F), vein = Mizu.lines(1.5F, 0.9F, 0.034F, 0).heat(1.25F).erode(0.58F);
        private final FxStyle crest = Mizu.claws(2, 0.010F).soft(0.02F), crest2 = Mizu.claws(3, -0.014F).heat(0.86F).soft(0.02F), skirt = Mizu.claws(5, 0.05F), wake = Mizu.claws(1, 0).lit(0.4F), wash = Mizu.lines(1.8F, 0.5F, 0.05F, 0).heat(1.5F).lit(0.4F).soft(0.02F), track = Mizu.lines(2.4F, 0.9F, 0, 0).heat(1.5F).lit(0.4F).soft(0.02F);
        private final Deque<Mark> marks = new ArrayDeque<>();
        private Vec3 last, way = new Vec3(0, 0, 1), wayO = way;
        private float speed, speedO, lean, leanO;
        private FxGround ground;

        Wave(JutsuZone e) {
            super(e);
            LoopSound.follow(e, "suiton.naminori.loop", 1.1F, () -> !e.ending()).fade(6, 8).pitch(() -> 0.86F + 0.26F * Math.min(1, speed * 1.4F)).swell(() -> 0.45F + 0.55F * Math.min(1, speed * 2));
        }

        private Entity rider() {
            Entity h = e.host();
            return h != null ? h : e.owner();
        }

        private float yawOf(Entity h) {
            return h instanceof LivingEntity l ? l.yBodyRot : h.getYRot();
        }

        @Override
        protected void update() {
            Entity h = rider();
            Vec3 at = h != null && !e.ending() ? h.position() : e.position();
            if (last == null) {
                last = at;
                float y = h == null ? 0 : yawOf(h) * Mth.DEG_TO_RAD;
                way = wayO = new Vec3(-Mth.sin(y), 0, Mth.cos(y));
                Vec3 g = floor(at);
                Mizu.drops(c, 0.07F).at(g.add(0, 0.2, 0)).ring(1.3F, 0.5F).upward(34).speed(0.14F, 0.36F).burst(30);
                Mizu.ripple(c, g, 3.4F, 0, 22);
                Mizu.ripple(c, g, 2.6F, 6, 20);
            }
            Vec3 step = at.subtract(last);
            last = at;
            double v = step.horizontalDistance();
            boolean jump = v > 3;
            wayO = way;
            speedO = speed;
            leanO = lean;
            speed = Mth.lerp(0.35F, speed, jump ? 0 : (float) v);
            if (!jump && v > 0.03) {
                Vec3 to = new Vec3(step.x / v, 0, step.z / v);
                double turn = way.x * to.z - way.z * to.x;
                lean = Mth.lerp(0.25F, lean, Mth.clamp((float) turn * 1.6F, -0.5F, 0.5F));
                way = way.lerp(to, 0.4).normalize();
            } else {
                lean *= 0.8F;
            }
            ground = FxGround.around(c.level, floor(at).add(0, 0.05, 0), 6);
            Vec3 side = new Vec3(-way.z, 0, way.x), foot = floor(at);
            float k = Mth.clamp(speed / 0.5F, 0, 1.4F), high = (float) (at.y - foot.y);
            boolean low = high < 2.6F;
            // 航跡
            Vec3 tail = at.subtract(way.scale(1.6));
            Vec3 l = put(tail.add(side.scale(1.15))), r = put(tail.subtract(side.scale(1.15)));
            marks.addFirst(new Mark(l, r, side, low && !e.ending() ? k : 0, age, jump));
            while (marks.size() > 34) marks.removeLast();
            if (e.ending() || !low) {
                if (e.ending() && age % 2 == 0) Mizu.drops(c, 0.05F).at(foot.add(0, 0.4, 0)).ring(1.4F, 0.5F).outward().speed(0.05F, 0.16F).lift(0.08F).burst(5);
                return;
            }
            boolean fp = h != null && FxAnchor.firstPerson(h);
            Vec3 lip = at.add(way.scale(fp ? 1.45 * (1.9 + 0.7 * k) : 3.3 * (0.66 + 0.26 * k))).add(0, fp ? 0.45 : 0.80 + 0.25 * k, 0), run = way.scale(speed);
            int n = Math.round(2 + 6 * k);
            Mizu.drops(c, 0.050F).at(FxAnchor.at(lip.add(side.scale(-1.3)))).line(lip.add(side.scale(1.3)), 0.15F).dir(way.scale(0.3).add(0, 1, 0), 38).speed(0.05F, 0.10F + 0.14F * k).inherit(run.scale(0.75)).burst(n);
            for (int s = -1; s <= 1; s += 2) {
                Vec3 q = put(at.add(side.scale(1.5 * s)).add(way.scale(0.9)));
                Mizu.drops(c, 0.045F).at(q.add(0, 0.25, 0)).sphere(0.25F).dir(side.scale(s).add(0, 0.8, 0).subtract(way.scale(0.2)), 28).speed(0.04F + 0.10F * k, 0.08F + 0.22F * k).inherit(run.scale(0.35)).burst(Math.round(1 + 3 * k));
            }
            if (k > 0.4F && age % 2 == 0) Mizu.haze(c, 0.75F).at(put(tail).add(0, 0.35, 0)).sphere(0.7F).dir(way.scale(-1).add(0, 0.4, 0), 30).speed(0.02F, 0.06F).burst(1);
            if (k < 0.2F && age % 10 == 3) Mizu.ripple(c, foot, 3.0F, 0, 20);
            if (fp && speed > 0.45F && age % 4 == 0) FxScreen.radialBlur(Math.min(0.22F, speed * 0.25F), 6);
        }

        private Vec3 floor(Vec3 p) {
            double y = Targets.groundY(c.level, p.x, p.y + 0.1, p.z, 1, 7);
            return new Vec3(p.x, Double.isNaN(y) ? p.y - Naminori.HEIGHT : y, p.z);
        }

        private Vec3 put(Vec3 p) {
            return new Vec3(p.x, ground.height(p.x, p.z) + 0.04, p.z);
        }

        @Override
        public void render(FxDraw d, float partial) {
            if (ground == null) return;
            float a = age + partial, f = e.fade(partial), rise = CoreCurve.back((a + 0.5F) / 8F), fall = CoreCurve.in(f * 1.15F), er = CoreCurve.smooth((f - 0.25F) / 0.75F);
            Entity h = rider();
            Vec3 at = h != null && f <= 0 ? h.getPosition(partial) : e.at(partial), fwd = wayO.lerp(way, partial).normalize(), side = new Vec3(-fwd.z, 0, fwd.x);
            boolean fp = h != null && FxAnchor.firstPerson(h);
            float k = Mth.clamp(Mth.lerp(partial, speedO, speed) / 0.5F, 0, 1.4F), tilt = Mth.lerp(partial, leanO, lean), base = (float) (floorY(at) - at.y);
            // 高く跳んだ時は、波が足元に千切れて付いてくる
            float body = Math.min(-base, 2.3F) * rise * 0.93F, low = -Math.min(-base, 2.3F);
            float reach = (0.66F + 0.26F * k) * (fp ? 1.45F : 1) + 1.1F * fall, curl = fp ? 1.10F * (0.85F + 0.60F * k) : 0.80F + 0.24F * k, long_ = 0.62F + 0.42F * k;
            boolean afloat = -base < 2.6F;
            Side line = fp ? LOWER : CURL;
            FxDraw.Cloth skin = (u, v, o) -> {
                float x = (v - 0.5F) * 2;
                section(o, at, fwd, side, u, x, a, body, low, reach, curl, long_, tilt, fall, afloat, fp);
            };
            d.at(at).cloth(glass.erode(er), COLS, 14, (u, v, o) -> {
                skin.at(u, v, o);
                // 波頭のすぐ下に落ちる濃い影。背が丸くふくらんで見える
                float q = (u - line.top + 0.15F) / 0.065F;
                if (!fp) o.heat *= 1 - 0.46F * (float) Math.exp(-q * q);
            });
            d.at(at).cloth(stripe.erode(0), COLS, 14, (u, v, o) -> {
                skin.at(u, v, o);
                o.y += 0.02F;
                // 波頭の近くは泡で白く、背を流れ落ちるほど細い筋になる
                float near = fp ? 0.68F : Mth.lerp(CoreCurve.smooth(Math.abs(u - line.top + 0.02F) / 0.20F), 0.36F, 0.76F);
                // 筋は途中で切れ、枝分かれして流れる
                if (!fp) near += (0.10F + 0.10F * v * (1 - v)) * Mth.sin(u * 27 + v * 19 - a * 0.10F) * Mth.sin(v * 31 + 1.3F) * CoreCurve.smooth((line.top - u) * 9);
                o.erode = Mth.lerp(er, Mth.clamp(near, 0, 0.92F), 1);
            });
            // 波頭: いちばん高い所に立つ爪(1)と、かぶさった先端から垂れて掴みかかる爪(0)
            for (int i = 1; i >= 0; i--) {
                boolean hang = i == 0;
                float tall = (0.62F + 0.46F * k) * (hang ? 1 : fp ? 0.78F : 1.12F) * (fp ? 0.62F : 1) * rise * (1 - 0.75F * fall);
                d.at(at).cloth((hang ? crest : crest2).uvA(fp ? 5 + i : 3, 0.985F).erode(er), 34, 6, (u, v, o) -> {
                    float x = (u - 0.5F) * 2;
                    section(o, at, fwd, side, hang ? line.tip - (fp ? 0.045F : 0.02F) : line.top, x, a, body, low, reach, curl, long_, tilt, fall, afloat, fp);
                    float w = tall * (1 - 0.35F * x * x) * (0.86F + 0.14F * Mth.sin(u * 23 + a * 0.3F + (hang ? 0 : 2)));
                    float out = hang ? w * (0.75F * v - 0.10F * v * v) : w * (0.10F * v + 0.95F * v * v), up = hang ? w * (0.42F * v - 1.05F * v * v) + 0.04F : w * (1.35F * v - 0.85F * v * v) - 0.05F;
                    o.x += (float) (fwd.x * out + side.x * x * w * 0.25F * v);
                    o.y += up;
                    o.z += (float) (fwd.z * out + side.z * x * w * 0.25F * v);
                    o.heat = 1;
                });
            }
            // 巻き波の切り口。横から見て、かぶさる波頭と下の空洞がはっきり見える
            if (!fp) for (int s = -1; s <= 1; s += 2) {
                int sg = s;
                FxDraw.Node q = new FxDraw.Node();
                FxDraw.Cloth cut = (u, v, o) -> {
                    float up = u * line.tip;
                    section(q, at, fwd, side, up, sg, a, body, low, reach, curl, long_, tilt, fall, afloat, false);
                    float x0 = q.x, y0 = q.y, z0 = q.z;
                    if (u > 0.62F) section(o, at, fwd, side, Mth.lerp((u - 0.62F) / 0.38F, 1, line.tip), sg, a, body, low, reach, curl, long_, tilt, fall, afloat, false);
                    else {
                        section(o, at, fwd, side, u / 0.62F * BASE, sg, a, body, low, reach, curl, long_, tilt, fall, afloat, false);
                        o.y = under(at, o, low, afloat);
                    }
                    o.set(Mth.lerp(v, x0, o.x), Mth.lerp(v, y0, o.y), Mth.lerp(v, z0, o.z));
                    // 薄い波頭は光を透かして明るく、腹は深い藍
                    o.heat = Mth.lerp(CoreCurve.smooth((u - 0.45F) / 0.5F), 0.72F, 1.30F) * (1.12F - 0.45F * v * (1 - 0.6F * u));
                };
                d.at(at).cloth(wall.erode(er), 34, 6, cut);
                d.at(at).cloth(vein.erode(0.58F + 0.42F * er), 34, 6, (u, v, o) -> {
                    cut.at(u, v, o);
                    o.x += (float) side.x * sg * 0.02F;
                    o.z += (float) side.z * sg * 0.02F;
                    o.heat = 1;
                });
            }
            // 裾の縁から、千切れた泡が左右と後ろへ流れ去る
            if (!fp && afloat) for (int s = -1; s <= 1; s += 2) {
                int sg = s;
                d.at(at).cloth(wash, 26, 3, (u, v, o) -> {
                    section(o, at, fwd, side, (BASE - 0.03F) * u, sg, a, body, low, reach, curl, long_, tilt, fall, true, false);
                    float w = (0.35F + 0.75F * k) * rise * (0.5F + 0.5F * Mth.sin(Mth.PI * Mth.clamp(u + 0.1F, 0, 1)));
                    o.x += (float) (side.x * sg * w * v - fwd.x * w * 0.8F * v);
                    o.z += (float) (side.z * sg * w * v - fwd.z * w * 0.8F * v);
                    o.y = under(at, o, low, true) + 0.02F;
                    o.heat = 1;
                    o.erode = Mth.lerp(er, 0.42F + 0.45F * v, 1);
                });
            }
            // 両脇の裾に立つ泡
            for (int s = -1; s <= 1; s += 2) {
                int sg = s;
                d.at(at).cloth(skirt.erode(er), 26, 3, (u, v, o) -> {
                    if (fp) section(o, at, fwd, side, 0.06F + 0.58F * u, sg, a, body, low, reach, curl, long_, tilt, fall, afloat, true);
                    else {
                        section(o, at, fwd, side, 0.02F + (BASE - 0.02F) * u, sg, a, body, low, reach, curl, long_, tilt, fall, afloat, false);
                        o.y = under(at, o, low, afloat);
                        o.heat = 1;
                    }
                    float w = (fp ? 0.22F + 0.26F * k : 0.38F + 0.30F * k) * Mth.sin(Mth.PI * Mth.clamp(0.10F + 0.86F * u, 0, 1)) * rise;
                    o.x += (float) side.x * sg * w * 0.9F * v;
                    o.z += (float) side.z * sg * w * 0.9F * v;
                    o.y += w * (1.0F * v - 0.55F * v * v);
                });
            }
            trail(d, a);
        }

        private double floorY(Vec3 at) {
            return ground.height(at.x, at.z);
        }

        /** その点の真下の地面。高く跳んだ時は波の底 */
        private float under(Vec3 at, FxDraw.Node o, float low, boolean afloat) {
            return (float) (afloat ? Mth.clamp(ground.height(at.x + o.x, at.z + o.z) - at.y, low - 1.2, low + 1.4) : low) + 0.02F;
        }

        /** 波の表面の一点。u=尾→波頭→裾、x=左右 -1..1 */
        private void section(FxDraw.Node o, Vec3 at, Vec3 fwd, Vec3 side, float u, float x, float a, float body, float low, float reach, float curl, float long_, float tilt, float fall, boolean afloat, boolean fp) {
            Side sd = fp ? LOWER : CURL;
            float[][] line = sd.line;
            float q = Mth.clamp(u, 0, 1) * (line.length - 1);
            int i = Math.min(line.length - 2, (int) q);
            float t = q - i, z = Mth.lerp(t, line[i][0], line[i + 1][0]), y = Mth.lerp(t, line[i][1], line[i + 1][1]), front = fp ? 0 : CoreCurve.smooth((z - 0.1F) / 1.5F);
            // 縞は波頭の中ほどから生まれ、背を下るほど左右へ開いて流れ落ちる
            if (!fp) x = Math.signum(x) * (float) Math.pow(Math.abs(x), Mth.lerp(CoreCurve.smooth(u / sd.top), 0.42F, u > sd.top ? Mth.lerp(Mth.clamp((u - sd.top) * 6, 0, 1), 1.45F, 1) : 1.45F));
            float ax = Math.abs(x), wing = ax * ax;
            z = z > 0 ? z * reach : z * long_;
            if (y > 1) y = 1 + (y - 1) * curl;
            // 翼のように両端が後ろへ流れ、低くなる
            z -= wing * (0.75F + 0.25F * reach) * Mth.clamp(u * 1.6F, 0, 1) * (1 - 0.45F * front);
            float wide = (fp ? Mth.lerp(CoreCurve.out(u * 1.7F), 0.06F, 1.65F) : 1.58F + 1.65F * (float) Math.pow(Math.max(0, Mth.sin(Mth.PI * Mth.clamp((u + 0.05F) / 0.45F, 0, 1))), 1.5) - 0.45F * (1 - CoreCurve.out(u * 7))) * (1 + 0.6F * fall) * (fp ? 1.55F : 1), swell = 0.05F * Mth.sin(z * 2.1F - a * 0.45F) + 0.03F * Mth.sin(x * 4 + a * 0.3F);
            float high = body * (1 - 0.88F * fall) * (y * (1 - Mth.lerp(front, 0.97F, 0.16F) * wing * ax) + swell * Math.min(1, y * 2)) + tilt * x * wide * 0.55F * y;
            // 一人称では両端の波頭が左右の下から立ち上がり、行く手を挟む
            if (fp) high += body * 0.42F * wing * Mth.clamp((u - 0.36F) * 7, 0, 1) * (1 - Mth.clamp((u - 0.70F) * 6, 0, 1)) * (1 - fall);
            double wx = fwd.x * z + side.x * x * wide, wz = fwd.z * z + side.z * x * wide;
            double g = afloat ? Mth.clamp(ground.height(at.x + wx, at.z + wz) - at.y, low - 1.2, low + 1.4) : low;
            o.set((float) wx, (float) Mth.lerp(Mth.clamp(y, 0, 1), g, low) + high + 0.02F, (float) wz);
            o.heat = u > sd.tip ? 0.55F : fp ? 0.62F + 0.50F * Mth.clamp(y, 0, 1.2F) : 0.66F + 0.36F * Mth.clamp(y, 0, 1) + 0.55F * Mth.clamp(y - 1, 0, 1);
        }

        /** 二筋の航跡。泡の線が開きながら千切れていく */
        private void trail(FxDraw d, float a) {
            Mark[] m = marks.toArray(new Mark[0]);
            int n = 0;
            while (n < m.length && !m[n].cut) n++;
            if (n < 4) return;
            int len = n;
            d.at(m[0].left).cloth(track, len - 1, 3, (u, v, o) -> {
                int i = Math.min(len - 1, Math.round(u * (len - 1)));
                Mark q = m[i];
                float old = Math.max(0, a - q.born), x = (v - 0.5F) * 2 * (1 + 0.012F * old);
                Vec3 mid = q.left.add(q.right).scale(0.5), half = q.left.subtract(q.right).scale(0.5 * x);
                o.set((float) (mid.x + half.x - m[0].left.x), (float) (mid.y - m[0].left.y) + 0.012F, (float) (mid.z + half.z - m[0].left.z));
                o.erode = Math.max(q.power < 0.08F ? 1 : 0, Mth.clamp(0.50F + old / 46F + 0.25F * Math.abs(x), 0, 1));
            });
            for (int s = -1; s <= 1; s += 2) {
                int sg = s;
                d.at(Vec3.ZERO).at(m[0].left).cloth(wake.uvA(len * 0.10F, 0.985F), len - 1, 2, (u, v, o) -> {
                    int i = Math.min(len - 1, Math.round(u * (len - 1)));
                    Mark q = m[i];
                    float old = Math.max(0, a - q.born), open = 0.02F * old, w = (0.55F + 0.012F * old) * (0.4F + 0.6F * Math.min(1, q.power));
                    Vec3 p = (sg > 0 ? q.left : q.right).subtract(m[0].left).add(q.side.scale(sg * (open + (v - 0.35F) * w)));
                    o.set((float) p.x, (float) p.y + 0.015F + 0.10F * (1 - Math.min(1, old / 10)) * v, (float) p.z);
                    o.erode = Math.max(q.power < 0.08F ? 1 : 0, Mth.clamp((old - 5) / 26F, 0, 1));
                });
            }
        }
    }
}
