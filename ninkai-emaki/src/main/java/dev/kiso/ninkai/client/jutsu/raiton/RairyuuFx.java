package dev.kiso.ninkai.client.jutsu.raiton;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxSerpent;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Bakuen;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Sky;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.Flood;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuSerpent;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.melee.MeleeStyles;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.raiton.Rairyuu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 雷遁・放電流の見た目。
 * 題: 雲龍図。地を這う電流が束ねられ、墨の体の輪郭と背骨だけが稲妻で引かれた龍になる。体は渦巻く雷雲に見え隠れし、打ち直すたびに一瞬だけ全身が浮かぶ。
 * 流れ: 掌から八方へ電流が走る(0-6) → 地が裂け、龍が尾を掌へ繋いだまま昇る(7-15) → 視線の先へ噛み抜き、舞い上がって返す(手を離すまで)
 *       → 獲物にとぐろを巻いて吼える(19) → 白黒の溜め(4) → 体ごと解けて稲妻の幹が四方の地へ走り去る(8) → 丸に龍の焼き跡、金の地平の空が3秒かけて戻る。
 * 見せ場: とぐろの真ん中で首をもたげた龍と渦雲の1枚と、龍が放射の稲妻に解ける1枚。一人称は、両手の間から伸びた電流が画面の奥の龍へ繋がる1枚。
 */
final class RairyuuFx {
    private static final Vec3 UP = RaiBolt.UP;
    /** 胴の墨: 黒紫 → 藍墨 → 青白 → 白 */
    private static final FxRamp SUMI = FxRamp.stops(0F, 0x040308, 0.22F, 0x0C0A18, 0.36F, 0x1C1838, 0.50F, 0x3E3F86, 0.64F, 0x8A9CF0, 0.78F, 0xDCE8FF, 0.9F, 0xFFFFFF);
    /** 稲妻: 藍の縁 → 青 → 白 */
    private static final FxRamp INA = FxRamp.stops(0F, 0x100C30, 0.22F, 0x2C2E9C, 0.45F, 0x6C7CFF, 0.70F, 0xC4D6FF, 0.88F, 0xFFFFFF);
    /** 雷雲: 墨 → 藤鼠 → 胡粉 */
    private static final FxRamp KUMO = FxRamp.stops(0F, 0x07060C, 0.18F, 0x1A1628, 0.34F, 0x343052, 0.50F, 0x7C7CA8, 0.68F, 0xE4DCD0, 1F, 0xFFFFFF);
    private static final FxRamp YAKE = FxRamp.stops(0F, 0x06050A, 0.5F, 0x120E1C, 0.8F, 0x1E1828, 1F, 0x2A2236);
    private static final FxRamp KIN = FxRamp.stops(0F, 0x5A2C06, 0.4F, 0xE09018, 0.75F, 0xFFD060, 1F, 0xFFF6D8);
    /** 雲龍図の屏風: 墨の天に、古びた金の地平 */
    private static final SkyTone UNRYUU = SkyTone.of(0x120E1E, 0x3A3450, 0xC9B98E).cloud(0.9F, 0x15111F, 0xD8CCA8).swirl(0.75F).glow(0xF0E2B4, 0.35F).land(0xCFC8E0, 0.42F, 0.24F).dim(0.42F);
    private static final Kage SHIRO = Kage.of(0xE8DDC2, 0x0C0A14, 0x4C58E0, 2).flip(1);
    private static final int GLOW = 0x9FB0FF;

    private RairyuuFx() {}

    static void register() {
        FxRegistry.registerEntity("raiton/rairyuu/field", (JutsuZone e) -> new Field(e));
        FxRegistry.registerEntity("raiton/rairyuu/ryuu", (JutsuSerpent e) -> new Ryuu(e));
        FxRegistry.register("raiton/rairyuu/rise", RairyuuFx::rise);
        FxRegistry.register("raiton/rairyuu/touch", RairyuuFx::touch);
        FxRegistry.register("raiton/rairyuu/water", c -> water(c, c.pos, 12));
        FxRegistry.register("raiton/rairyuu/coil", RairyuuFx::coil);
        FxRegistry.register("raiton/rairyuu/burst", RairyuuFx::burst);
    }

    // ------------------------------------------------------------ 共通の筆

    /** 地面の起伏に沿って這う折れ線 */
    private static Vec3[] crawl(FxGround g, Vec3 a, Vec3 b, int n, double amp, int seed) {
        Vec3[] p = RaiBolt.kink(new Vec3(a.x, 0, a.z), new Vec3(b.x, 0, b.z), n, amp, seed);
        for (int i = 0; i <= n; i++) p[i] = new Vec3(p[i].x, g.height(p[i].x, p[i].z) + 0.06 + 0.10 * RaiBolt.hash(seed + i * 3), p[i].z);
        return p;
    }

    private static Vec3 out(Vec3 from, float angle, double r) {
        return from.add(Mth.cos(angle) * r, 0, Mth.sin(angle) * r);
    }

    /** 枝分かれする電流の一筋。幹と小枝を一度だけ決め、少しの間その道を流れ続ける */
    private static final class Suji {
        final Vec3[] trunk;
        final List<Vec3[]> twigs = new ArrayList<>();
        final List<Float> roots = new ArrayList<>();
        final float born, life, width;

        Suji(FxGround g, Vec3 a, float angle, double reach, float width, float born, float life, int seed) {
            this.born = born;
            this.life = life;
            this.width = width;
            int n = Math.max(4, (int) (reach * 1.3));
            trunk = crawl(g, a, out(a, angle, reach), n, 0.55, seed);
            for (int i = 1; i < n; i++) {
                if (RaiBolt.hash(seed + i * 41) < 0.30F) continue;
                float turn = angle + (i % 2 == 0 ? 1 : -1) * (0.45F + 0.55F * RaiBolt.hash(seed + i * 43));
                double len = reach * (0.16 + 0.26 * RaiBolt.hash(seed + i * 47));
                Vec3[] t = crawl(g, trunk[i], out(trunk[i], turn, len), 4, 0.26, seed + i * 53);
                t[0] = trunk[i];
                twigs.add(t);
                roots.add(i / (float) n);
                if (i % 3 == 0) {
                    Vec3[] u = crawl(g, t[2], out(t[2], turn + (i % 2 == 0 ? 0.8F : -0.8F), len * 0.6), 3, 0.18, seed + i * 59);
                    u[0] = t[2];
                    twigs.add(u);
                    roots.add(i / (float) n + 0.1F);
                }
            }
        }

        void draw(FxDraw d, FxStyle ink, FxStyle hot, float now) {
            float a = now - born, u = a / life;
            if (a < 0 || u >= 1) return;
            float head = CoreCurve.clamp(a / 3.2F), cut = CoreCurve.smooth((u - 0.72F) / 0.28F), w = width * (0.85F + 0.25F * Mth.sin(a * 2.7F));
            RaiBolt.line(d, ink, trunk, w, w * 0.22F, cut, head);
            for (int i = 0; i < twigs.size(); i++) {
                float r = roots.get(i), h = CoreCurve.clamp((head - r) * 3);
                if (h > 0 && cut < r + 0.05F) RaiBolt.line(d, ink, twigs.get(i), w * (0.55F - 0.25F * r), 0.006F, 0, h);
            }
            // 掌から外へ送られていく脈
            for (int i = 0; i < 2; i++) {
                float k = Mth.frac(a * 0.16F + i * 0.5F);
                if (k < head) RaiBolt.line(d, hot, trunk, w * 1.25F, w * 0.7F, Math.max(cut, k - 0.14F), Math.min(head, k));
            }
        }
    }

    private static FxStyle kumo(int frame) {
        return FxStyle.sprite("rairyuu_kumo").ramp(KUMO).glow(0).bloom(0.1F).lit(0.45F).soft(0.7F).frame(frame & 3);
    }

    private static void sparks(FxContext c, Vec3 at, int n, float power, float r) {
        c.emit(FxStyle.spark()).ramp(INA).glow(1).heat(1.15F).bloom(0.8F).at(at).sphere(r).outward().speed(0.10F * power, 0.44F * power).lift(0.06F * power).gravity(0.022F).drag(0.93F).bounce(0.4F).life(7, 18).size(0.018F, 0.045F)
            .sizeCurve(Curve.SHRINK).streak(1.6F).burst(n);
    }

    /** 千切れて残る渦雲。染みるように崩れる */
    private static void clouds(FxContext c, Vec3 at, float r, int n, float min, float max, Vec3 way, int life) {
        c.emit(kumo(0)).at(at).sphere(r).speed(0.005F, 0.03F).inherit(way).lift(0.006F).drag(0.92F).life(life, life * 1.6F).size(min, max).sizeCurve(Curve.of(0, 0.45F, 0.25F, 1, 1, 1.12F)).erode(Curve.of(0, 0.1F, 0.35F, 0.05F, 1, 1))
            .rotation(-9, 9).pickFrame().burst(n);
    }

    private static Vec3 hand(Entity who, String bone, float partial, FxPose tmp) {
        return FxAnchor.bone(who, bone).resolve(partial, tmp) ? RaiBolt.world(tmp) : who.getPosition(partial).add(0, 1, 0);
    }

    // ------------------------------------------------------------ 地を這う電流

    private static final class Field extends BodyFx<JutsuZone> {
        private static final int ARMS = 9;
        private final Suji[] now = new Suji[ARMS], old = new Suji[ARMS];
        private final FxStyle ink = RaiBolt.paint(INA), hot = RaiBolt.light(INA), wet = FxStyle.glow().ramp(INA).heat(0.62F).glow(0.45F).bloom(0.4F).soft(0), palm = FxStyle.glow().ramp(INA).glow(0.7F).heat(1F).bloom(0.7F).soft(0.2F);
        private final FxPose tmp = new FxPose();
        private FxGround ground;
        private Vec3 at = Vec3.ZERO;

        Field(JutsuZone e) {
            super(e);
            LoopSound.follow(e, "raiton.rairyuu.loop", 1.3F, () -> !e.ending()).fade(3, 6);
        }

        @Override
        protected void update() {
            Vec3 p = e.position();
            if (ground == null || p.distanceToSqr(at) > 0.5) {
                ground = FxGround.around(c.level, p, Rairyuu.RADIUS + 3);
                at = p;
            }
            if (e.ending()) return;
            boolean fp = e.owner() != null && FxAnchor.firstPerson(e.owner());
            for (int i = 0; i < ARMS; i++) {
                if (age != 0 && (age + i * 4) % 12 != 0) continue;
                int seed = e.seed() + age * 31 + i * 977;
                float a = (i + 0.55F * RaiBolt.swing(seed)) / ARMS * Mth.TWO_PI;
                old[i] = now[i];
                now[i] = new Suji(ground, out(p, a, 0.45), a, Rairyuu.RADIUS * (0.78 + 0.24 * RaiBolt.hash(seed + 5)), 0.10F, age - (age == 0 ? 0.8F : 0), 15 + 3 * RaiBolt.hash(seed + 9), seed);
                Vec3 tip = now[i].trunk[now[i].trunk.length - 1];
                if (i % 3 == 0) {
                    sparks(c, tip, 4, 0.6F, 0.1F);
                    c.emit("dust_kick").ramp(c.dustRamp(tip)).matte().at(tip.add(0, 0.15, 0)).upward(40).speed(0.03F, 0.10F).drag(0.88F).life(8, 16).size(0.2F, 0.4F).burst(1);
                }
            }
            if (age % 4 == 0) c.debris(out(p, c.rand(0, Mth.TWO_PI), c.rand(1.5F, 6)).add(0, 0.2, 0), UP, 0.5F, 0.14F, 2, 0.06F);
            if (age == 3 || age % 10 == 5) water(c, p, 10);
            if (age == 1) {
                FxStyle dust = FxStyle.tile("smoke", "noise").uvA(8, 0.8F).uvB(11, 1).warp(0.3F).ramp(c.dustRamp(p)).matte().alpha(0.6F).edgeSoft(0.4F);
                FxGround g = ground;
                c.draw(12, (d, t, k) -> d.groundRing(dust.erode(0.42F + 0.58F * t), p, 0.8F + 5.8F * CoreCurve.out(t), 1.6F + 6.6F * CoreCurve.out(t), 0.5F * (1 - t) + 0.08F, g));
                if (!fp) FxScreen.shake(0.15F, 5, p, 10);
            }
        }

        @Override
        public void render(FxDraw d, float partial) {
            float t = Math.max(0, age - 1 + partial);
            LivingEntity who = e.owner();
            if (ground == null) return;
            if (!e.ending()) d.decal(wet.alpha(0.30F + 0.08F * Mth.sin(t * 1.9F)), e.at(partial), 5.5F * CoreCurve.out(t / 6F), 0, 1.2F);
            for (int i = 0; i < ARMS; i++) {
                if (old[i] != null) old[i].draw(d, ink, hot, t);
                if (now[i] != null) now[i].draw(d, ink, hot, t);
            }
            if (who == null || e.ending()) return;
            hands(d, who, t, partial);
            d.light(e.at(partial).add(0, 0.8, 0), 9, GLOW, 0.85F + 0.35F * RaiBolt.hash(e.seed() + (int) (t / 2) * 7));
        }

        /** 掌から地へ落ちる電流。刀を持っていれば刀身を伝う */
        private void hands(FxDraw d, LivingEntity who, float t, float partial) {
            boolean fp = FxAnchor.firstPerson(who), blade = who.getMainHandItem().is(MeleeStyles.SWORD_TAG);
            int seed = e.seed() + (int) (t / 2) * 61;
            Vec3 feet = who.getPosition(partial), look = who.getViewVector(partial), flat = look.multiply(1, 0, 1).lengthSqr() < 1.0E-4 ? Vec3.directionFromRotation(0, who.getYRot()) : look.multiply(1, 0, 1).normalize();
            float w = fp ? 0.022F : 0.05F;
            for (int s = 0; s < 2; s++) {
                Vec3 h = hand(who, s == 0 ? "hand_r" : "hand_l", partial, tmp);
                boolean view = tmp.view;
                if (s == 0 && blade) {
                    // 刀身: 握りから切っ先へ巻きつく二筋
                    Vec3 dir = tmp.view ? look.scale(0.8).add(flat.cross(UP).scale(0.55)).add(0, 0.10, 0).normalize() : tmp.forward(), tip = h.add(dir.scale(fp ? 0.6 : 1.05));
                    for (int i = 0; i < 2; i++) RaiBolt.line(d, ink, RaiBolt.kink(h, tip, 7, fp ? 0.05 : 0.10, seed + i * 13), w, w * 0.4F, 0, 1);
                    h = tip;
                }
                Vec3 g0 = feet.add(flat.scale(fp ? 1.5 : 0.75)).add(flat.cross(UP).scale((s == 0 ? 1 : -1) * (fp ? 0.55 : 0.3)));
                Vec3 g = new Vec3(g0.x, ground.height(g0.x, g0.z) + 0.05, g0.z);
                for (int i = 0; i < (fp ? 2 : 3); i++) {
                    Vec3 to = g.add(RaiBolt.swing(seed + i * 5 + s) * 0.35, 0, RaiBolt.swing(seed + i * 7 + s) * 0.35);
                    RaiBolt.line(d, ink, RaiBolt.kink(h, to, 6, fp ? 0.07 : 0.13, seed + i * 19 + s * 101), w * 0.8F, w * 1.3F, 0, 1);
                }
                d.billboard(palm.alpha(view ? 0.45F : 0.8F), h, view ? 0.07F : 0.17F + 0.04F * RaiBolt.hash(seed), 0);
            }
        }
    }

    /** 水面を青白く光らせ、無数の細い稲妻を走らせる。水浸しの領域と、水のブロックの両方 */
    private static void water(FxContext c, Vec3 at, int reach) {
        List<Vec3> pts = new ArrayList<>();
        for (JutsuZone z : Flood.connected(c.level, at, 2)) {
            int n = Mth.clamp((int) (z.radius() * z.radius() * 0.8F), 6, 26);
            FxGround g = FxGround.around(c.level, z.position(), z.radius());
            for (int i = 0; i < n; i++) {
                Vec3 q = out(z.position(), c.rand(0, Mth.TWO_PI), z.radius() * 0.95 * Math.sqrt(c.rand(0, 1)));
                pts.add(new Vec3(q.x, Math.max(z.getY() + 0.12, g.height(q.x, q.z) + 0.12), q.z));
            }
        }
        BlockPos o = BlockPos.containing(at);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 220 && pts.size() < 110; i++) {
            float a = c.rand(0, Mth.TWO_PI), r = reach * Mth.sqrt(c.rand(0, 1));
            for (int dy = 1; dy >= -2; dy--) {
                p.set(o.getX() + Mth.floor(Mth.cos(a) * r), o.getY() + dy, o.getZ() + Mth.floor(Mth.sin(a) * r));
                if (!c.level.getFluidState(p).is(FluidTags.WATER)) continue;
                if (c.level.getBlockState(p.above()).isAir()) pts.add(new Vec3(p.getX() + c.rand(0, 1), p.getY() + 0.94, p.getZ() + c.rand(0, 1)));
                break;
            }
        }
        if (pts.size() < 4) return;
        FxStyle ink = RaiBolt.paint(INA), sheet = FxStyle.glow().ramp(INA).heat(0.8F).glow(0.55F).bloom(0.5F).soft(0);
        int seed = c.random.nextInt(9999);
        // 近い点どうしを結ぶと、水面いっぱいの網になる
        List<int[]> net = new ArrayList<>();
        for (int i = 0; i < pts.size(); i++) {
            int n1 = -1;
            double best = 3.2 * 3.2;
            for (int j = 0; j < i; j++) {
                double q = pts.get(i).distanceToSqr(pts.get(j));
                if (q < best && q > 0.2) {
                    best = q;
                    n1 = j;
                }
            }
            if (n1 >= 0) net.add(new int[] {i, n1});
        }
        c.draw(13, (d, t, age) -> {
            float gone = CoreCurve.smooth((t - 0.5F) / 0.5F);
            for (int i = 0; i < pts.size(); i += 3) d.at(pts.get(i)).move(0, 0.01, 0).floor(sheet.alpha(0.62F * (1 - gone)), 2.9F, 2.9F);
            for (int[] k : net) {
                Vec3 a = pts.get(k[1]), b = pts.get(k[0]);
                float late = (float) Math.sqrt(a.distanceToSqr(at)) * 0.22F, go = CoreCurve.clamp((age - late + 1) / 2F);
                if (go > 0) RaiBolt.line(d, ink, RaiBolt.kink(a, b, 5, 0.24, seed + k[0] * 17 + (int) (age / 2) * 7), 0.095F, 0.05F, gone, go);
            }
            d.light(at.add(0, 1, 0), reach, 0x9CC8FF, 1.4F * (1 - gone));
        });
        for (int i = 0; i < pts.size(); i += 9) c.emit("water_crown_small").ramp(FxRamp.stops(0F, 0x3A5A8C, 0.5F, 0xA8D0F4, 1F, 0xFFFFFF)).glow(0.1F).at(pts.get(i)).upward(14).speed(0.10F, 0.22F).gravity(0.03F).life(8, 13).size(0.25F, 0.5F).burst(1);
    }

    // ------------------------------------------------------------ 龍

    private static final class Ryuu extends BodyFx<JutsuSerpent> {
        private static final int CLING = 11;
        private final FxModel head = new FxModel("jutsu/rairyuu").play("roar", 1.6F), leg = new FxModel("jutsu/rairyuu_ashi").play("drift");
        private final FxStyle face = dress(head.skin(SUMI)), back = dress(FxSerpent.skin("jutsu/rairyuu_se", SUMI)), belly = dress(FxSerpent.skin("jutsu/rairyuu_hara", SUMI)), limb = dress(leg.skin(SUMI)), comb = dress(FxSerpent.skin("jutsu/rairyuu_hire", SUMI)).glow(0.35F);
        private final FxStyle ink = RaiBolt.paint(INA).glow(0.35F), hot = RaiBolt.light(INA), eye = FxStyle.glow().ramp(KIN).glow(1).heat(1.1F).bloom(1F).soft(0), look = FxStyle.strip().ramp(KIN).glow(0.6F).heat(1.1F).bloom(0.9F).soft(0),
            halo = FxStyle.glow().ramp(INA).heat(0.8F).glow(0.5F).bloom(0.5F).soft(0.6F);
        private final FxStyle[] cling = {kumo(0), kumo(1), kumo(2), kumo(3)};
        private final FxSerpent body = new FxSerpent(Rairyuu.LENGTH, Rairyuu.GIRTH).girth(FxSerpent.DRAGON).back(back).belly(belly).fin(new FxSerpent.Fin(comb).height(1.05F).range(0.02F, 0.93F).rake(0.35F).tile(3.2F).flutter(0.05F, 1.4F, 0.3F))
            .head(head, 1.22F, face).attach(leg, 0.22F, 0F, 1.15F, limb).attach(leg, 0.52F, 0F, 0.95F, limb).swim(0.34F, 7F, 0.24F);
        private final FxPose tmp = new FxPose();
        private final Vec3[] eyes = new Vec3[7];
        private int bites, biteAt = -99, phase, endAt = -1;
        private Vec3 core;
        private Sky sky;

        Ryuu(JutsuSerpent e) {
            super(e);
            LoopSound.follow(e, "raiton.rairyuu.voice", 1.4F, () -> !e.ending()).fade(4, 4);
        }

        private static FxStyle dress(FxStyle s) {
            return s.flow("noise", 0.18F).uvB(1.4F, 0.7F).scrollB(0.004F, -0.03F).glow(0.16F).bloom(0.4F).lit(0.35F);
        }

        @Override
        protected void update() {
            int p = Math.round(e.fxParam());
            if (p >= Rairyuu.COILING && phase < p) {
                phase = p;
                head.play(p == Rairyuu.ROARING ? "roar" : "fly", p == Rairyuu.ROARING ? 1.5F : 1.3F);
                if (p == Rairyuu.ROARING) FxScreen.shake(0.35F, 9, e.position(), 26);
            } else if (p > 0 && p < Rairyuu.COILING && p != bites) {
                bites = p;
                biteAt = age;
                head.play("bite", 1.2F);
            } else if (phase == 0 && (age == 12 || age == biteAt + 10)) head.play("fly", 1.3F);
            if (sky == null) sky = Stage.sky(e.position(), 95, UNRYUU, 8, 120, 60).glowAt(e.position().add(c.dir.multiply(46, 0, 46)).add(0, 8, 0));
            if (e.ending()) {
                if (endAt < 0) {
                    endAt = age;
                    sky.end();
                    // 体のあった所に、渦雲だけが残って崩れていく
                    for (int i = 0; i < 5; i++) clouds(c, body.at(i * 3.4F), 0.4F, 1, 0.8F, 1.3F, Vec3.ZERO, 11);
                }
                return;
            }
            System.arraycopy(eyes, 0, eyes, 1, eyes.length - 1);
            Vec3 a = head.at("eye_r"), b = head.at("eye_l");
            eyes[0] = a == null || b == null ? null : a.lerp(b, 0.5);
            Vec3 v = e.velocity();
            if (age > 1 && age % 2 == 0) {
                Vec3 q = body.at(c.rand(0.25F, 0.8F) * body.shown());
                if (q.distanceTo(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) > 6 && clear(q) > 0.9F) clouds(c, q, 0.5F, 1, 0.8F, 1.5F, v.scale(0.05), 11);
            }
            sparks(c, body.at(c.rand(0, body.shown())), 2, 0.7F, 0.6F);
            // 低く飛ぶ時は、地面へ落雷を撒きながら行く
            if (age % 3 == 0) {
                Vec3 q = body.at(c.rand(1, body.shown() * 0.8F));
                double y = Targets.groundY(c.level, q.x, q.y, q.z, 1, 7);
                if (!Double.isNaN(y) && q.y - y > 0.6) strike(q, new Vec3(q.x + c.rand(-1.2F, 1.2F), y + 0.05, q.z + c.rand(-1.2F, 1.2F)));
            }
        }

        private void strike(Vec3 a, Vec3 b) {
            int seed = c.random.nextInt(9999);
            c.draw(5, (d, t, k) -> {
                Vec3[] l = RaiBolt.kink(a, b, 6, 0.35, seed + (int) (k / 2) * 9);
                RaiBolt.line(d, ink, l, 0.09F * (1 - 0.6F * t), 0.05F, CoreCurve.smooth((t - 0.5F) * 2), 1);
                RaiBolt.forks(d, ink, l, 2, 0.9, 0.16, 0.04F, seed);
            });
            c.emit("dust_kick").ramp(c.dustRamp(b)).matte().at(b.add(0, 0.12, 0)).upward(40).speed(0.03F, 0.10F).drag(0.88F).life(8, 15).size(0.2F, 0.4F).burst(1);
        }

        @Override
        public void render(FxDraw d, float partial) {
            float t = Math.max(0, age - 1 + partial), gone = e.ending() ? CoreCurve.clamp(e.fade(partial) * 1.35F) : 0;
            // 打ち直しの拍。3拍に1度は強く光り、墨の全身が浮かぶ
            int beat = (int) (t / 2.5F);
            float in = t / 2.5F - beat;
            boolean big = RaiBolt.hash(e.seed() + beat * 13) > 0.62F;
            float flash = (big ? 1F : 0.35F) * (1 - CoreCurve.smooth(in * 1.3F)), rage = phase >= Rairyuu.COILING ? 0.25F : 0, k = 1.0F + 0.42F * flash + rage;
            face.heat(k);
            limb.heat(k);
            back.heat(0.95F + 0.55F * flash + rage);
            belly.heat(0.95F + 0.4F * flash + rage);
            comb.heat(1.05F + 0.3F * flash);
            body.follow(e, partial).dying(gone).draw(d);
            float shown = body.shown();
            if ((gone < 0.9F || phase >= Rairyuu.COILING && e.fade(partial) < 1) && shown > 1) {
                bones(d, t, beat, in, shown, gone, flash);
                cling(d, t, shown, gone, flash);
            }
            if (gone < 0.6F) {
                gaze(d, partial);
                whiskers(d, t);
            }
            tether(d, t, partial, gone);
            Vec3 h = body.at(1);
            d.light(h, 11, GLOW, (1.1F + 1.5F * flash) * (1 - gone));
            d.light(body.at(shown * 0.5F), 11, GLOW, (0.8F + 1.2F * flash) * (1 - gone));
                    }

        /** 輪郭の両縁・背筋・鱗。どれも数こまごとに折れ方を変えて打ち直す */
        private void bones(FxDraw d, float t, int beat, float in, float shown, float gone, float flash) {
            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            boolean melt = phase >= Rairyuu.COILING && e.ending();
            float k = melt ? CoreCurve.clamp(e.fade(((int) (t * 8) & 7) / 8F)) : 0, wide = CoreCurve.out(k);
            Vec3 knot = melt ? core() : Vec3.ZERO;
            float from = 0.9F, to = shown * (melt ? 1 : 1 - gone) - 0.4F, step = 0.62F;
            int n = (int) ((to - from) / step);
            if (n < 3) return;
            Vec3[] l = new Vec3[n + 1], r = new Vec3[n + 1], s = new Vec3[n + 1];
            int seed = e.seed() + (int) (t / 2) * 71;
            for (int i = 0; i <= n; i++) {
                float q = from + i * step;
                Vec3 p = body.at(q), dir = body.at(Math.max(0, q - 0.3F)).subtract(body.at(q + 0.3F)).normalize(), n1 = dir.cross(cam.subtract(p)).normalize(), up = UP.subtract(dir.scale(dir.y));
                up = up.lengthSqr() < 0.03 ? n1 : up.normalize();
                float rad = body.radiusAt(q), zig = (i % 2 == 0 ? 1 : -1) * 0.10F + 0.10F * RaiBolt.swing(seed + i * 7);
                l[i] = p.add(n1.scale(rad * 1.06 + zig * 0.8));
                r[i] = p.subtract(n1.scale(rad * 1.06 + (0.10F * RaiBolt.swing(seed + i * 11) - zig * 0.6F)));
                s[i] = p.add(up.scale(rad * (1.05 + 0.10 * (i % 2)))).add(n1.scale(zig * 1.4)).add(cam.subtract(p).normalize().scale(rad * 0.35));
            }
            if (melt) for (Vec3[] q : new Vec3[][] {l, r, s}) for (int i = 0; i <= n; i++) {
                Vec3 o = q[i].subtract(knot);
                double grow = 1 + 3.0 * wide * (0.7 + 0.6 * RaiBolt.hash(i * 7 + e.seed()));
                q[i] = knot.add(o.x * grow, Math.max(0.1, o.y * (1 - CoreCurve.in(k)) + 0.7 * Math.sin(Math.PI * k)), o.z * grow).add(0.7 * wide * RaiBolt.swing(seed + i * 23), 0.5 * wide * RaiBolt.swing(seed + i * 29), 0.7 * wide * RaiBolt.swing(seed + i * 31));
            }
            float w = (0.055F + 0.04F * flash) * (melt ? 3.4F * (1 - k * k) : 1);
            RaiBolt.line(d, ink, l, w * 1.25F, w * 0.45F, 0, 1);
            RaiBolt.line(d, ink, r, w * 1.25F, w * 0.45F, 0, 1);
            // 背骨: 頭から尾へ走る太い脈
            float run = Mth.frac(t * 0.11F);
            RaiBolt.line(d, ink, s, w * 1.5F, w * 0.6F, 0, 1);
            RaiBolt.line(d, hot, s, w * 2.6F, w * 1.2F, Math.max(0, run - 0.16F), run);
            RaiBolt.forks(d, ink, l, 4, 1.1, 0.2, w * 0.8F, seed + 3);
            RaiBolt.forks(d, ink, r, 4, 1.1, 0.2, w * 0.8F, seed + 5);
        }

        /** 一人称の術者には、照準のまわりを空ける。0=照準の上 1=離れている */
        private float clear(Vec3 at) {
            LivingEntity who = e.owner();
            if (who == null || phase >= Rairyuu.COILING || !FxAnchor.firstPerson(who)) return 1;
            return CoreCurve.smooth((0.985F - (float) at.subtract(who.getEyePosition()).normalize().dot(who.getLookAngle())) / 0.05F);
        }

        /** とぐろの真ん中の地面 */
        private Vec3 core() {
            if (core == null) {
                Vec3 m = Vec3.ZERO;
                for (int i = 0; i < 8; i++) m = m.add(body.at(i * 1.6F).scale(0.125));
                double y = Targets.groundY(c.level, m.x, m.y, m.z, 1, 9);
                core = new Vec3(m.x, Double.isNaN(y) ? m.y - 2 : y, m.z);
            }
            return core;
        }

        /** 体にまとわりつく渦雲。胴を見え隠れさせ、稲妻の拍で内側から照る */
        private void cling(FxDraw d, float t, float shown, float gone, float flash) {
            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            for (int i = 0; i < CLING; i++) {
                float q = 2.6F + i * 1.62F + 0.5F * RaiBolt.swing(i * 91 + 7), r;
                if (q > shown - 0.6F) break;
                r = body.radiusAt(q);
                float side = i % 2 == 0 ? 1 : -1, sway = 0.12F * Mth.sin(t * 0.13F + i * 2.1F), size = (0.72F + 0.42F * RaiBolt.hash(i * 37 + 3)) * (0.55F + 0.65F * r / Rairyuu.GIRTH);
                Vec3 p = body.at(q), dir = body.at(q - 0.3F).subtract(body.at(q + 0.3F)).normalize(), left = dir.cross(UP);
                left = left.lengthSqr() < 0.02 ? d.right() : left.normalize();
                Vec3 at = p.add(left.scale(side * r * 0.9)).add(0, r * (-0.55 + 0.5 * RaiBolt.hash(i * 53)) + sway, 0);
                float near = CoreCurve.smooth(((float) cam.distanceTo(at) - 3.5F) / 3.5F);
                near *= clear(at);
                if (near < 0.05F) continue;
                size *= 0.35F + 0.65F * near;
                d.billboard(cling[i & 3].heat(1.0F + 0.35F * flash).erode(Math.max(gone, CoreCurve.smooth(1 - (shown - q) / 2F) * 0.6F)), at, size, 6 * Mth.sin(t * 0.09F + i));
            }
        }

        private void gaze(FxDraw d, float partial) {
            for (String n : new String[] {"eye_r", "eye_l"}) {
                Vec3 q = head.at(n);
                if (q != null) d.billboard(eye, q.add(body.heading().scale(0.05)), 0.20F, 0);
            }
            // 金の眼の尾
            Vec3 a = head.at("eye_r"), b = head.at("eye_l");
            if (a == null || b == null) return;
            List<Vec3> way = new ArrayList<>();
            for (int i = eyes.length - 1; i > 0; i--) if (eyes[i] != null) way.add(eyes[i]);
            way.add(a.lerp(b, 0.5));
            if (way.size() > 3) d.ribbon(look, FxPath.spline(way.toArray(new Vec3[0]), 5, u -> 0.075F * u * u + 0.001F));
        }

        /** 長い髭も稲妻。鼻先から後ろへ、うねりながら胴の脇を流れる */
        private void whiskers(FxDraw d, float t) {
            Vec3 h = body.heading(), side = h.cross(UP);
            side = side.lengthSqr() < 0.02 ? d.right() : side.normalize();
            for (int s = 0; s < 2; s++) {
                Vec3 a = head.at(s == 0 ? "nostril_r" : "nostril_l");
                if (a == null) continue;
                int sg = a.subtract(body.at(0)).dot(side) >= 0 ? 1 : -1, seed = e.seed() + s * 31 + (int) (t / 3) * 17;
                Vec3[] p = new Vec3[9];
                for (int i = 0; i < 9; i++) {
                    float u = i / 8F;
                    p[i] = a.add(side.scale(sg * (1.5 * Math.sin(u * 2.4) + 0.12 * RaiBolt.swing(seed + i * 3)))).add(h.scale(0.5 * u - 3.6 * u * u)).add(0, 0.75 * Math.sin(u * 4.4 + t * 0.22 + s) * u + (i % 2 == 0 ? 0.10 : -0.10), 0);
                }
                RaiBolt.line(d, ink, p, 0.085F, 0.012F, 0, 1);
            }
        }

        /** 尾の先と術者の掌を繋ぐ電流。龍を操る手綱 */
        private void tether(FxDraw d, float t, float partial, float gone) {
            LivingEntity who = e.owner();
            if (who == null || gone > 0 || phase >= Rairyuu.COILING) return;
            boolean fp = FxAnchor.firstPerson(who);
            Vec3 a = hand(who, "palms", partial, tmp), b = body.at(body.shown());
            double far = a.distanceTo(b);
            if (far > 40) return;
            int n = Mth.clamp((int) (far * 0.9), 4, 16);
            for (int i = 0; i < 2; i++) {
                int seed = e.seed() + i * 401 + (int) (t / 2) * 53;
                Vec3[] l = RaiBolt.kink(a, b, n, fp ? 0.18 : 0.30, seed);
                for (int j = 1; j < n; j++) l[j] = l[j].add(0, -0.10 * far * Math.sin(Math.PI * j / n), 0);
                RaiBolt.line(d, ink, l, fp ? 0.012F : 0.06F, i == 0 ? fp ? 0.07F : 0.11F : 0.045F, 0, 1);
            }
        }
    }

    // ------------------------------------------------------------ 一度きりの場面

    /** 地が裂けて龍が起き上がる */
    private static void rise(FxContext c) {
        Vec3 at = c.pos;
        FxGround g = c.ground(7);
        FxStyle ink = RaiBolt.paint(INA), dust = FxStyle.tile("smoke", "noise").uvA(8, 0.8F).uvB(11, 1).warp(0.3F).ramp(c.dustRamp(at)).matte().alpha(0.8F).edgeSoft(0.4F),
            crack = FxStyle.sprite("rock_crack_2").ramp(INA).heat(1.3F).glow(0.7F).bloom(0.8F).lit(0), soot = FxStyle.sprite("rock_crack_2").ramp(YAKE).glow(0).bloom(0).lit(0.7F);
        float yaw = c.rand(0, 360);
        c.decal(soot, at, 2.8F, yaw, 160);
        c.draw(34, (d, t, age) -> d.decal(crack.erode(0.10F + 0.9F * CoreCurve.smooth((t - 0.3F) / 0.7F)), at, 2.8F * CoreCurve.back((age + 1) / 3F), yaw, 1.2F));
        c.draw(16, (d, t, age) -> d.groundRing(dust.erode(0.40F + 0.6F * t), at, 0.7F + 4.6F * CoreCurve.out(t), 1.6F + 5.0F * CoreCurve.out(t), 0.55F * (1 - t) + 0.1F, g));
        // 地面から立ち上がる稲妻の束が、龍の道を先に描く
        int seed = c.random.nextInt(9999);
        c.draw(9, (d, t, age) -> {
            for (int i = 0; i < 6; i++) {
                float a = i * 1.047F + 0.5F * RaiBolt.swing(seed + i);
                Vec3 b = out(at, a, 0.9 + 0.8 * RaiBolt.hash(seed + i * 3)).add(0, 2.6 + 2.8 * RaiBolt.hash(seed + i * 5), 0);
                RaiBolt.line(d, ink, RaiBolt.kink(out(at, a, 0.5), b, 7, 0.32, seed + i * 11 + (int) (age / 2) * 7), 0.15F * (1 - t), 0.02F, CoreCurve.smooth((t - 0.45F) / 0.55F), CoreCurve.out((age + 1) / 2.5F));
            }
        });
        c.debris(at.add(0, 0.2, 0), UP, 55, 0.5F, 24, 0.24F);
        clouds(c, at.add(0, 0.7, 0), 1.3F, 4, 0.8F, 1.3F, new Vec3(0, 0.015, 0), 13);
        sparks(c, at.add(0, 0.5, 0), 30, 1.2F, 0.6F);
        c.light(FxAnchor.at(at.add(0, 1.2, 0)), 12, GLOW, 2.4F, 10);
        FxScreen.shake(0.40F, 9, at, 18);
    }

    /** 噛みつき・巻き込み: 体を貫いて抜ける稲妻と、体を這う残り電流 */
    private static void touch(FxContext c) {
        Entity e = c.entity();
        Vec3 f = c.dir.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : c.dir.normalize();
        float s = c.scale;
        FxStyle ink = RaiBolt.paint(INA), hot = RaiBolt.light(INA);
        int seed = c.random.nextInt(9999);
        Vec3 first = e == null ? c.pos : Targets.center(e);
        c.draw(15, (d, t, age) -> {
            Vec3 at = e != null && e.isAlive() ? Targets.center(e) : first;
            int b = seed + (int) (age / 2) * 37;
            if (age < 6) {
                float k = age / 6F;
                for (int i = 0; i < 5; i++) {
                    Vec3 o = f.add(RaiBolt.across(f, 0).scale(RaiBolt.swing(seed + i * 3) * 1.1)).add(RaiBolt.across(f, 1).scale(RaiBolt.swing(seed + i * 5) * 0.9)).normalize();
                    Vec3[] l = RaiBolt.kink(at.subtract(o.scale(0.5 * s)), at.add(o.scale((1.8 + 1.5 * RaiBolt.hash(seed + i * 7)) * s)), 6, 0.24 * s, b + i * 11);
                    RaiBolt.line(d, i == 0 ? hot : ink, l, 0.15F * s * (1 - k), 0.02F, CoreCurve.smooth((k - 0.4F) / 0.6F), CoreCurve.out(k * 4));
                }
            }
            // 痺れ: 体をめぐる輪
            float r = 0.55F * s;
            Vec3[] ring = new Vec3[8];
            for (int i = 0; i < 8; i++) {
                float a = i / 7F * 5.2F + b * 0.7F;
                ring[i] = at.add(Mth.cos(a) * r, (i / 7F - 0.5F) * 1.3 + 0.12 * RaiBolt.swing(b + i), Mth.sin(a) * r);
            }
            RaiBolt.line(d, ink, ring, 0.055F * (1 - t * 0.6F), 0.02F, 0, 1);
        });
        sparks(c, first, (int) (16 * s), s, 0.3F);
        c.light(FxAnchor.at(first), 7, GLOW, 1.8F * s, 6);
        FxScreen.shake(0.20F * s, 5, first, 14);
    }

    /** 手を離した瞬間: 尾が掌を離れ、獲物へ巻きに行く。三人称は低い位置から、とぐろの全景へ1カット */
    private static void coil(FxContext c) {
        Vec3 knot = c.target;
        FxGround g = FxGround.around(c.level, knot, 8);
        FxStyle ink = RaiBolt.paint(INA), ring = FxStyle.tile("smoke", "noise").uvA(6, 0.9F).uvB(9, 1).warp(0.3F).ramp(c.dustRamp(knot)).matte().alpha(0.55F).edgeSoft(0.4F);
        int seed = c.random.nextInt(9999);
        // 四方の地から、とぐろの真ん中へ電流が集まる
        c.draw(Rairyuu.BURST, (d, t, age) -> {
            float k = CoreCurve.smooth((age - 5) / 14F);
            if (age < 5) return;
            d.groundRing(ring.erode(0.52F + 0.12F * Mth.sin(age * 0.6F)), knot, 2.8F, 4.6F, 0.4F * k, g);
            int b = seed + (int) (age / 2) * 29;
            for (int i = 0; i < 9; i++) {
                float a = i * 0.698F + 0.25F * RaiBolt.swing(b + i), run = Mth.frac(age * 0.13F + i * 0.37F);
                Vec3[] l = crawl(g, out(knot, a, 7.0), out(knot, a + 0.35F, 0.5), 9, 0.45, b + i * 41);
                RaiBolt.line(d, ink, l, 0.03F, 0.05F + 0.09F * k, Math.max(0, run - 0.45F), run);
            }
        });
        if (c.mine()) c.after(Rairyuu.COIL, () -> {
            Stage.hush(Rairyuu.HUSH);
            Sakuga.hold(2, 0.05F);
        });
        c.after(Rairyuu.COIL - 9, () -> Bakuen.suu(c, () -> knot.add(0, 1.3, 0), 5, 11, Bakuen.RAI));
        Stage.shine(() -> knot.add(0, 1.6, 0), 24, 0xAEBCFF, 1.5F, Rairyuu.COIL, 5, 8);
        if (!(c.entity() instanceof LivingEntity who)) return;
        CutList cuts = CutList.of(who, JutsuRank.A);
        int side = cuts.side(knot, 4.6, 1.7, 9.5);
        cuts.cut(Rairyuu.BURST + 2).from(cuts.aim(knot, side * 6.4, 2.6, 10.0)).to(cuts.aim(knot, side * 4.0, 1.4, 8.6)).look(CutList.at(knot.add(0, 2.5, 0))).roll(-5, 3).fov(0.02F, -0.05F);
        cuts.cut(16).from(cuts.aim(knot, side * 3.4, 3.4, 12.5)).to(cuts.aim(knot, side * 2.8, 4.6, 14.5)).look(CutList.at(knot.add(0, 1.6, 0))).fov(0.12F, 0.05F).roll(4, 0).wipe(Sakuga.Wipe.KIRI, 5, 0xBFC8FF);
        cuts.out(9);
        cuts.gaze(0, 7, () -> knot.add(0, 2.2, 0), 0.6F).gaze(Rairyuu.BURST, 3, () -> knot.add(0, 1.6, 0), 0.6F, 0, 0.7F).gaze(Rairyuu.BURST + 12, 10, null, 0);
        cuts.play();
    }

    /** 放電: 龍が解け、体だった稲妻が幹と枝になって四方の地へ走り去る */
    private static void burst(FxContext c) {
        Vec3 at = c.pos;
        boolean wet = c.param(0, 0) > 0;
        FxGround g = FxGround.around(c.level, at, 16);
        int seed = c.random.nextInt(9999);
        if (c.mine()) Stage.kage(SHIRO, () -> at.add(0, 1.4, 0));
        Stage.bloom(c, () -> at.add(0, 1.4, 0), 40, 0xC4D0FF, 0.6F, 1, 2, 9);
        FxStyle ink = RaiBolt.paint(INA), hot = RaiBolt.light(INA), wall = FxStyle.tile("smoke", "noise").uvA(12, 0.8F).uvB(16, 1).warp(0.3F).ramp(c.dustRamp(at)).matte().alpha(0.85F).edgeSoft(0.4F);
        // 幹は龍の胴ほど太く、地を割って外へ。先へ行くほど枝が増える
        Suji[] arms = new Suji[11];
        for (int i = 0; i < arms.length; i++) {
            float a = (i + 0.5F * RaiBolt.swing(seed + i * 5)) / arms.length * Mth.TWO_PI;
            arms[i] = new Suji(g, out(at, a, 0.6), a, 10.0 + 4 * RaiBolt.hash(seed + i * 9), 0.60F, -0.6F, 20 + 8 * RaiBolt.hash(seed + i * 15), seed + i * 331);
        }
        c.draw(30, (d, t, age) -> {
            for (Suji s : arms) s.draw(d, ink, hot, age);
        });
        FxStyle lamp = FxStyle.glow().ramp(INA).heat(0.8F).glow(0.6F).bloom(0.6F).soft(0);
        c.draw(16, (d, t, age) -> d.decal(lamp.alpha(0.75F * (1 - CoreCurve.smooth(t))), at, 13F * CoreCurve.out((age + 1) / 4F), 0, 3F));
        // 天へ跳ね返る枝
        c.draw(12, (d, t, age) -> {
            for (int i = 0; i < 11; i++) {
                float a = i * 0.571F + 0.4F * RaiBolt.swing(seed + i);
                Vec3 b = out(at, a, 3.5 + 4 * RaiBolt.hash(seed + i * 3)).add(0, 3 + 8.5 * RaiBolt.hash(seed + i * 7), 0);
                Vec3[] l = RaiBolt.kink(at.add(0, 0.6, 0), b, 8, 0.7, seed + i * 13 + (int) (age / 2) * 5);
                RaiBolt.line(d, ink, l, 0.46F * (1 - t), 0.05F, CoreCurve.smooth((t - 0.35F) / 0.65F), CoreCurve.out((age + 1) / 2.5F));
                RaiBolt.forks(d, ink, l, 3, 1.8, 0.3, 0.10F * (1 - t), seed + i * 19);
            }
        });
        c.draw(18, (d, t, age) -> d.groundRing(wall.erode(0.38F + 0.62F * t), at, 1.5F + 10.5F * CoreCurve.out(t), 3.2F + 11.5F * CoreCurve.out(t), 0.75F * (1 - t) + 0.1F, g));
        // 丸に龍の焼き跡
        float yaw = (float) Mth.atan2(c.dir.x, c.dir.z) * Mth.RAD_TO_DEG;
        FxStyle burn = FxStyle.sprite("rairyuu_mon").ramp(YAKE).glow(0).bloom(0).lit(0.7F).alpha(0.92F), glow = FxStyle.sprite("rairyuu_mon").ramp(INA).heat(1.15F).glow(0.55F).bloom(0.7F).lit(0);
        if (!wet) {
            c.draw(3, 260, (d, t, age) -> d.decal(burn.erode(CoreCurve.smooth((t - 0.7F) / 0.3F)), at, 5.2F, yaw, 2.2F));
            c.draw(3, 70, (d, t, age) -> d.decal(glow.heat(1.0F - 0.5F * t).erode(CoreCurve.smooth((t - 0.25F) / 0.75F)), at, 5.2F, yaw, 2.2F));
        }
        for (int i = 0; i < 8; i++) {
            Vec3 o = out(Vec3.ZERO, i * 0.785F + c.rand(-0.2F, 0.2F), 1);
            clouds(c, at.add(o.scale(4.2)).add(0, 0.8, 0), 0.4F, 1, 1.0F, 1.9F, o.scale(0.42), 15);
        }
        c.debris(at.add(0, 0.4, 0), UP, 60, 0.7F, 34, 0.30F);
        sparks(c, at.add(0, 1, 0), 60, 2.2F, 1.0F);
        c.light(FxAnchor.at(at.add(0, 2, 0)), 22, GLOW, 3.6F, 14);
        FxScreen.shake(0.85F, 14, at, 32);
        water(c, at, 14);
        c.after(5, () -> water(c, at, 14));
        // 余韻: 焼き跡の上を、だんだんまばらに走る残り電流
        for (int i = 0; i < 9; i++) {
            int k = i, when = 24 + i * 5 + i * i / 2;
            c.after(when, () -> {
                float a = c.rand(0, Mth.TWO_PI);
                Suji s = new Suji(g, out(at, a, c.rand(0.8F, 3.4F)), a + c.rand(-1.5F, 1.5F), 2.4 - 0.12 * k, 0.05F, 0, 9, seed + k * 71);
                c.draw(9, (d, t, age) -> s.draw(d, ink, hot, age));
                sparks(c, s.trunk[0].add(0, 0.1, 0), 4, 0.6F, 0.1F);
            });
        }
        c.emit("smoke_trail").ramp(KUMO).heat(0.5F).matte().soft(1F).at(at.add(0, 0.2, 0)).ring(3.2F, 2.5F).upward(12).speed(0.02F, 0.06F).drag(0.96F).life(30, 55).size(0.5F, 1.1F).alpha(0.45F, Curve.BELL).after(10).rate(0.6F, 45);
    }
}
