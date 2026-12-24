package dev.kiso.ninkai.client.jutsu.raiton;

import dev.kiso.ninkai.client.anim.fp.FirstPerson;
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
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.model.BoneSource;
import dev.kiso.ninkai.client.model.BoneSources;
import dev.kiso.ninkai.client.model.NkModel;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * 雷遁・雷鎧の見た目。
 * 題: 稲妻で威した大鎧。紺の小札を雷の糸が綴り、兜には稲妻に折れた金の鍬形。
 * 流れ: 足もとから風が噴き、脛当・草摺・胴・大袖・籠手・兜の順に四方から飛んできて噛み合う(1〜6) → 鍬形が開く(8) → 青白い炎が背へ流れ、板の間を小さな稲妻が渡り続ける → 脱ぐ時は全部の板が弾け飛んで砕ける
 * 見せ場: 金の鍬形の間を稲妻が渡り、背に六本の雷の棘を負った武者の立ち姿。一人称では両腕の籠手と、視界の上の縁に眉庇
 */
final class RaigaiFx {
    /** 紺の漆 → 縹 → 雷の青白 */
    private static final FxRamp URUSHI = FxRamp.stops(0F, 0x050816, 0.20F, 0x0C1838, 0.38F, 0x1C3A78, 0.55F, 0x4C8ADC, 0.72F, 0xAEE0FF, 0.88F, 0xF4FCFF, 1F, 0xFFFFFF);
    /** 鍬形の金 */
    private static final FxRamp KIN = FxRamp.stops(0F, 0x2A1404, 0.28F, 0x8A4C10, 0.50F, 0xE09A22, 0.70F, 0xFFD860, 0.88F, 0xFFF6C4, 1F, 0xFFFFFF);
    /** 青白い炎。昼でも沈まないよう、縁は藍、胴は水色 */
    private static final FxRamp HONOO = FxRamp.stops(0F, 0x10224E, 0.22F, 0x2A5CB4, 0.45F, 0x6CB4F6, 0.68F, 0xC4ECFF, 0.86F, 0xF6FEFF, 1F, 0xFFFFFF);
    private static final FxRamp BOLT = FxRamp.stops(0F, 0x0C1E4A, 0.25F, 0x2C62CC, 0.48F, 0x7CC4FF, 0.70F, 0xDCF6FF, 0.86F, 0xFFFFFF, 1F, 0xFFFFFF);
    private static final FxRamp BURN = FxRamp.stops(0F, 0x0A0910, 0.5F, 0x15131E, 1F, 0x25222F);

    private RaigaiFx() {}

    static void register() {
        FxRegistry.registerEntity("raiton/raigai/yoroi", (JutsuZone e) -> new Yoroi(e));
        FxRegistry.register("raiton/raigai/chase", RaigaiFx::chase);
        FxRegistry.register("raiton/raigai/retort", RaigaiFx::retort);
    }

    /** 飛んでくる板: 骨の名の頭・閉じる時・来る向き(骨の座標 px)・飛び散る時の回り */
    private record Piece(String bone, float at, float x, float y, float z, float spin) {}

    private static final Piece[] PIECES = {
        new Piece("shin", 1.6F, 14, -4, -22, 160), new Piece("hips", 2.4F, 0, -16, -14, 90), new Piece("torso", 3.0F, 0, 0, 34, 70), new Piece("chest", 3.4F, 0, 8, 34, -60),
        new Piece("arm", 4.3F, 34, 10, 0, 140), new Piece("forearm", 5.0F, 12, -22, -14, -170), new Piece("head", 6.0F, 0, 34, 6, 60)};

    private static Piece piece(String bone) {
        for (Piece p : PIECES) if (bone.startsWith(p.bone)) return p;
        return null;
    }

    private static final class Yoroi extends BodyFx<JutsuZone> {
        private final FxModel yoroi = new FxModel("jutsu/raigai").wind(0.9F), kote = new FxModel("jutsu/raigai_kote").wind(0.4F), kuwa = new FxModel("jutsu/raigai_kuwagata"), sleeve = new FxModel("jutsu/raigai_kote");
        private final FxStyle plate = plate(yoroi), guard = plate(kote), gold = kuwa.skin(KIN).glow(0.10F).bloom(0.35F).lit(0), mine = plate(sleeve).front();
        private final FxStyle flame = FxStyle.tile("flame", "noise").uvA(0.9F, 0.7F).scrollA(0.004F, -0.055F).uvB(1.3F, 0.8F).scrollB(-0.006F, -0.03F).warp(0.12F).calm(0.62F).ramp(HONOO).glow(0.16F).bloom(0.45F).soft(0);
        private final FxStyle rim = FxStyle.tile("flame", "noise").uvA(0.9F, 0.7F).scrollA(0.004F, -0.055F).uvB(1.3F, 0.8F).scrollB(-0.006F, -0.03F).warp(0.12F).calm(0.62F).ramp(HONOO).glow(0.16F).bloom(0.4F).soft(0).front();
        private final FxStyle arc = RaiBolt.paint(BOLT), trim = FxStyle.strip().ramp(KIN).heat(0.75F).glow(0.05F).bloom(0.2F).soft(0).front();
        private final Matrix4f root = new Matrix4f(), bone = new Matrix4f();
        private final FxPose view = new FxPose();
        private Vec3 last, stream = Vec3.ZERO, streamO = Vec3.ZERO;
        private double walked;
        private int step;
        private boolean off;

        Yoroi(JutsuZone e) {
            super(e);
            LoopSound.follow(e, "raiton.raigai.loop", 0.75F, () -> !e.ending()).fade(10, 6);
        }

        private static FxStyle plate(FxModel m) {
            return m.skin(URUSHI).flow("noise", 0.16F).uvB(1.2F, 1.2F).scrollB(0.01F, -0.05F).glow(0.10F).bloom(0.35F).lit(0);
        }

        @Override
        protected void update() {
            Entity w = e.host();
            if (w == null) return;
            Vec3 at = w.position(), v = last == null ? Vec3.ZERO : at.subtract(last);
            if (v.lengthSqr() > 9) v = Vec3.ZERO;
            last = at;
            streamO = stream;
            stream = stream.lerp(v, 0.35);
            boolean fp = FxAnchor.firstPerson(w), fast = v.horizontalDistance() > 0.16;
            if (age == 0) wrap(w, fp);
            if (age == 6) lock(w, fp);
            if (e.ending() && !off) {
                off = true;
                shed(w, fp);
            }
            if (e.ending() || age < 6 || w.isInvisible()) return;
            // 逆巻く風: 小石と塵が足もとから浮き上がる
            if (age % 3 == 0 && w.onGround()) {
                c.emit("rock_chip_" + (1 + c.random.nextInt(4))).ramp(c.dustRamp(at)).matte().at(at.add(0, 0.05, 0)).ring(0.75F, 0.35F).upward(10).speed(0.03F, 0.09F).gravity(-0.0015F).drag(0.96F).turbulence(0.003F, 0.6F).life(14, 26).size(0.022F, 0.05F).tumble().erode(Curve.of(0, 0, 0.7F, 0, 1, 1)).burst(2);
                if (!fast) c.emit("dust_kick").ramp(c.dustRamp(at)).matte().at(at.add(0, 0.08, 0)).ring(0.7F, 0.2F).tangent().speed(0.06F, 0.11F).lift(0.012F).drag(0.93F).life(9, 16).size(0.12F, 0.22F).alpha(0.7F, Curve.FADE).burst(1);
            }
            if (w.onGround()) {
                walked += v.horizontalDistance();
                if (walked > (fast ? 1.35 : 0.95)) {
                    walked = 0;
                    stamp(w, at, v, fast, fp);
                }
            }
            // 速く走る時は、稲妻の残像が置き去りになる
            if (fast && !fp && age % 3 == 0) c.ghost(w, FxContext.ghostStyle(HONOO, 0.25F), 7);
        }

        /** 足もとから噴く風と、寄ってくる稲妻 */
        private void wrap(Entity w, boolean fp) {
            Vec3 at = w.position();
            gust(at, fp ? 0.6F : 1);
            FxGround g = FxGround.around(c.level, at, 4);
            int seed = e.seed();
            c.draw(7, (d, t, k) -> {
                Vec3 o = w.getPosition(d.partial());
                for (int i = 0; i < 8; i++) {
                    float a = i * 0.785F + 0.4F * RaiBolt.swing(seed + i), r = 3.4F;
                    Vec3 p = o.add(Mth.cos(a) * r, 0, Mth.sin(a) * r), q = o.add(Mth.cos(a) * 0.4, 0, Mth.sin(a) * 0.4);
                    Vec3[] l = RaiBolt.kink(p, q, 7, 0.3, seed + i * 31 + (int) (k / 2) * 7);
                    for (int j = 0; j < l.length; j++) l[j] = new Vec3(l[j].x, g.height(l[j].x, l[j].z) + 0.08, l[j].z);
                    RaiBolt.line(d, arc, l, 0.03F, 0.10F, CoreCurve.smooth((t - 0.35F) / 0.65F), CoreCurve.out(t * 2.4F));
                }
            });
        }

        private void gust(Vec3 at, float s) {
            c.emit("smoke_poof").ramp(c.dustRamp(at)).matte().soft(1F).at(at.add(0, 0.12, 0)).ring(0.8F, 0.3F).outward().speed(0.10F, 0.22F).lift(0.03F).drag(0.87F).life(11, 20).size(0.65F * s, 1.15F * s).sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 1.3F)).erode(Curve.of(0, 0.05F, 0.5F, 0.2F, 1, 1)).alpha(0.55F, Curve.HOLD_FADE).rotation(-50, 50).burst(6);
        }

        /** 兜が閉じた瞬間。鎧の継ぎ目から光が漏れて、輪が広がる */
        private void lock(Entity w, boolean fp) {
            Vec3 at = w.position(), mid = at.add(0, 1, 0);
            if (!fp) c.draw(8, (d, t, k) -> d.warpRing(mid, 4.5F, t, 0.20F, 1.0F * (1 - t)));
            c.light(FxAnchor.body(w, 0.6F), 10, 0xA898FF, 2.0F, 10);
            sparks(c, mid, fp ? 10 : 34, 1.2F, 0.5F);
            FxStyle burn = FxStyle.sprite("raijuu_eda").ramp(BURN).glow(0).bloom(0).lit(0.7F).alpha(0.85F), hot = FxStyle.sprite("raijuu_eda").ramp(BOLT).heat(1.3F).glow(0.45F).bloom(0.7F);
            float h = c.rand(0, 360);
            c.draw(60, (d, t, k) -> {
                float open = CoreCurve.back((k + 0.6F) / 3F);
                d.decal(burn.erode(CoreCurve.smooth((t - 0.5F) / 0.5F)), at, 1.9F * open, h, 1);
                if (k < 14) d.decal(hot.erode(CoreCurve.smooth((k - 4) / 10F)), at, 1.9F * open, h, 1);
            });
            gust(at, fp ? 0.5F : 0.9F);
            FxScreen.shake(0.20F, 7, at, 10);
        }

        /** 脱ぐ: 綴っていた雷が一度に解けて、足もとから四方へ走る */
        private void shed(Entity w, boolean fp) {
            Vec3 at = w.position(), mid = at.add(0, 1.1, 0);
            FxGround g = FxGround.around(c.level, at, 4);
            int seed = c.random.nextInt(9999);
            c.draw(10, (d, t, k) -> {
                for (int i = 0; i < 8; i++) {
                    float a = i * 0.785F + 0.35F * RaiBolt.swing(seed + i), r = 2.4F + 1.4F * RaiBolt.hash(seed + i * 3);
                    Vec3[] l = RaiBolt.kink(at, at.add(Mth.cos(a) * r, 0, Mth.sin(a) * r), 7, 0.32, seed + i * 31 + (int) (k / 2) * 7);
                    for (int j = 0; j < l.length; j++) l[j] = new Vec3(l[j].x, g.height(l[j].x, l[j].z) + 0.08, l[j].z);
                    RaiBolt.line(d, arc, l, 0.13F * (1 - 0.6F * t), 0.02F, CoreCurve.smooth((t - 0.35F) / 0.65F), CoreCurve.out(t * 3.5F));
                }
                if (!fp) for (int i = 0; i < 5; i++) RaiBolt.line(d, arc, RaiBolt.kink(mid, mid.add(RaiBolt.swing(seed + i * 5) * 1.7, RaiBolt.swing(seed + i * 9) * 1.3, RaiBolt.swing(seed + i * 13) * 1.7), 6, 0.22, seed + i * 17 + (int) (k / 2) * 5), 0.09F * (1 - t), 0.015F, CoreCurve.smooth((t - 0.3F) / 0.7F), CoreCurve.out(t * 4));
            });
            if (!fp) c.draw(8, (d, t, k) -> d.warpRing(mid, 4F, t, 0.18F, 0.9F * (1 - t)));
            sparks(c, mid, fp ? 14 : 40, 1.4F, 0.5F);
            gust(at, fp ? 0.6F : 1);
            c.light(FxAnchor.body(w, 0.6F), 9, 0xA898FF, 2.0F, 9);
            FxScreen.shake(0.16F, 6, at, 10);
        }

        private void stamp(Entity w, Vec3 at, Vec3 v, boolean fast, boolean fp) {
            Vec3 f = v.multiply(1, 0, 1).normalize(), p = at.add(f.cross(RaiBolt.UP).scale(++step % 2 == 0 ? 0.16 : -0.16));
            float h = c.rand(0, 360), s = fast ? 0.72F : 0.5F;
            c.decal(FxStyle.sprite("raijuu_eda").ramp(BOLT).heat(1.15F).glow(0.4F).bloom(0.6F), p, s, h, 11);
            c.decal(FxStyle.sprite("raijuu_eda").ramp(BURN).glow(0).bloom(0).lit(0.7F).alpha(0.7F), p, s * 0.9F, h, 34);
            if (fast) {
                sparks(c, p.add(0, 0.1, 0), fp ? 2 : 5, 0.8F, 0.1F);
                c.emit("dust_kick").ramp(c.dustRamp(p)).matte().at(p.add(0, 0.12, 0)).dir(f.scale(-1).add(0, 0.5, 0), 30).speed(0.06F, 0.14F).drag(0.88F).life(8, 15).size(0.16F, 0.32F).burst(2);
            }
        }

        // -------------------------------------------------------- 描く

        /** 骨の行列に、飛来と飛散のずれを重ねて模型へ渡す。骨の無い板は畳んで隠す */
        private void bind(FxModel m, BoneSource source, Entity w, float partial, float t, float gone) {
            NkModel model = m.body.model();
            if (model == null) return;
            for (NkModel.Bone b : model.bones) {
                Piece p = piece(b.name);
                boolean known = source.bone(w, b.name, partial, bone);
                if (p == null) {
                    // 体の骨ではない物（揺れる板・棘）は親に付いて動く
                    m.body.external(b.index, known ? bone : null);
                    continue;
                }
                if (!known) bone.scaling(0);
                else fly(p, b.name.endsWith("_l") ? -1 : 1, t, gone, m == kuwa);
                m.body.external(b.index, bone);
            }
        }

        private void fly(Piece p, int side, float t, float gone, boolean crest) {
            float in = crest ? (t - 6.4F) / 2.2F : (t - p.at + 2.4F) / 2.4F;
            if (in <= 0) {
                bone.scale(0.001F);
                return;
            }
            if (crest) {
                // 鍬形は兜から生えるように開く
                float k = CoreCurve.back(in);
                bone.translate(0, 7 * (1 - k), -5 * (1 - k)).scale(Math.max(0.01F, k));
            } else if (in < 1) {
                float far = 1 - CoreCurve.in(in);
                bone.translate(p.x * side * far, p.y * far, p.z * far).rotateY(p.spin * side * far * Mth.DEG_TO_RAD).scale(0.35F + 0.65F * in);
            } else if (in < 1.8F) {
                // 噛み合った反動でわずかに膨らんで締まる
                bone.scale(1 + 0.10F * (1 - (in - 1) / 0.8F));
            }
            if (gone > 0) {
                float o = CoreCurve.out(gone) * 1.5F;
                bone.translate(p.x * side * o, p.y * o - 26 * gone * gone, p.z * o).rotateX(p.spin * gone * 2 * Mth.DEG_TO_RAD).rotateY(p.spin * side * gone * Mth.DEG_TO_RAD);
            }
        }

        @Override
        public void render(FxDraw d, float partial) {
            Entity w = e.host();
            if (w == null || w.isInvisible() || w.isRemoved()) return;
            float t = Math.max(0, age - 1 + partial), gone = e.ending() ? e.fade(partial) : 0;
            Vec3 at = w.getPosition(partial), flow = streamO.lerp(stream, partial);
            if (FxAnchor.firstPerson(w)) first(d, w, t, gone);
            else {
                BoneSource source = BoneSources.find(w);
                if (source != null) body(d, w, source, at, partial, t, gone);
                flames(d, at, flow, t, gone, w.getBbHeight() / 1.8F);
            }
            d.light(at.add(0, 1.1, 0), 6, 0x9A8CFF, (1.0F + 0.35F * Mth.sin(t * 1.9F) * Mth.sin(t * 0.7F)) * (1 - gone) * CoreCurve.clamp(t / 5));
        }

        private void body(FxDraw d, Entity w, BoneSource source, Vec3 at, float partial, float t, float gone) {
            source.root(w, partial, root);
            float er = CoreCurve.smooth((gone - 0.25F) / 0.75F);
            bind(yoroi, source, w, partial, t, gone);
            bind(kote, source, w, partial, t, gone);
            bind(kuwa, source, w, partial, t, gone);
            // 模型は px のまま骨に載せる（FxModel が掛ける向きと縮尺を打ち消す）
            put(d, at);
            yoroi.draw(d, 1, plate.erode(er));
            put(d, at);
            kote.draw(d, 1, guard.erode(er));
            put(d, at);
            kuwa.draw(d, 1, gold.erode(er));
            if (t > 6 && gone < 0.3F) arcs(d, t);
        }

        private void put(FxDraw d, Vec3 at) {
            d.at(at);
            d.matrix().mul(root).scale(16).rotateY(-Mth.PI);
        }

        /** 鍬形の間・背の棘・袖の端を、不規則に渡る小さな稲妻 */
        private void arcs(FxDraw d, float t) {
            int beat = (int) (t / 2), seed = e.seed() + beat * 157;
            Vec3 a = kuwa.at("tip_r"), b = kuwa.at("tip_l");
            if (a != null && b != null && RaiBolt.hash(seed) > 0.25F) {
                Vec3[] l = RaiBolt.kink(a, b, 7, 0.10, seed);
                for (int i = 1; i < l.length - 1; i++) l[i] = l[i].add(0, -0.16 * Mth.sin(Mth.PI * i / (l.length - 1F)), 0);
                RaiBolt.line(d, arc, l, 0.045F, 0.045F, 0, 1);
            }
            String[][] ways = {{"spike0_r", "spike0_l"}, {"spike1_r", "spike2_r"}, {"spike1_l", "spike2_l"}, {"sode_tip_r", "kusa_tip_r"}, {"sode_tip_l", "kusa_tip_l"}, {"kusa_tip_r", "sune_tip_r"}, {"kusa_tip_l", "sune_tip_l"}};
            for (int i = 0; i < ways.length; i++) {
                if (RaiBolt.hash(seed + i * 13 + 5) < 0.60F) continue;
                Vec3 p = yoroi.at(ways[i][0]), q = yoroi.at(ways[i][1]);
                if (p != null && q != null) RaiBolt.line(d, arc, RaiBolt.kink(p, q, 6, 0.11, seed + i * 19), 0.05F, 0.02F, 0, 1);
            }
        }

        /** 背と裾から立つ青白い炎の舌。走ると後ろへ流れる */
        private void flames(FxDraw d, Vec3 at, Vec3 flow, float t, float gone, float s) {
            float up = CoreCurve.back((t - 3) / 5F) * (1 - CoreCurve.smooth(gone * 2.2F));
            if (up <= 0.02F) return;
            double fast = flow.horizontalDistance();
            float lean = Mth.clamp((float) fast * 190, 0, 62), dir = (float) Mth.atan2(-flow.x, -flow.z) * Mth.RAD_TO_DEG;
            float yaw = e.host() instanceof net.minecraft.world.entity.LivingEntity l ? 180 - Mth.rotLerp(d.partial(), l.yBodyRotO, l.yBodyRot) : 0;
            for (int i = 0; i < 11; i++) {
                float h = RaiBolt.hash(i * 37 + 3), clock = t * (0.050F + 0.022F * h) + h * 3, life = clock % 1, a = yaw + (i - 5) * 21 + 9 * Mth.sin(t * 0.13F + i);
                int turn = (int) clock;
                float len = s * (1.05F + 0.75F * RaiBolt.hash(i * 7 + turn)) * up * (0.45F + 0.75F * CoreCurve.out(life * 1.8F)), wide = s * (0.34F + 0.16F * h) * (1 - 0.35F * life);
                d.at(at.add(0, s * (0.05 + 0.75 * RaiBolt.hash(i * 11 + 1 + turn * 3) + 0.45 * life), 0));
                if (lean > 1) d.rotY(dir).rotX(lean).rotY(-dir);
                // 体の外側から立ち上がり、先は揺れて内へ寄る
                d.rotY(a).move(0, 0, 0.40F * s).petal(flame.heat(0.88F).erode(0.12F + 0.88F * CoreCurve.smooth((life - 0.30F) / 0.70F)), len, wide, 66, 26 + 16 * Mth.sin(t * 0.33F + i * 2), 0.35F, 0.55F, 0.45F);
            }
        }

        // -------------------------------------------------------- 一人称

        private void first(FxDraw world, Entity w, float t, float gone) {
            FxDraw d = world.anchor(view.set(true, 0, 0, 0));
            NkModel model = sleeve.body.model();
            if (model != null) {
                boolean any = false;
                for (NkModel.Bone b : model.bones) {
                    Piece p = piece(b.name);
                    boolean ok = p != null && FirstPerson.arm(b.name.endsWith("_l") ? 1 : 0, bone);
                    if (ok) fly(p, b.name.endsWith("_l") ? -1 : 1, t, gone, false);
                    else bone.scaling(0);
                    any |= ok;
                    m(sleeve, b.index);
                }
                if (any) {
                    d.matrix().scale(16).rotateY(-Mth.PI);
                    sleeve.draw(d, 1, mine.erode(CoreCurve.smooth((gone - 0.2F) / 0.8F)));
                }
            }
            brim(world, t, gone);
            // 籠手の外から立つ炎。視界の隅だけに
            float up = CoreCurve.smooth((t - 5) / 4F) * (1 - CoreCurve.smooth(gone * 2.2F));
            if (up > 0.02F) for (int i = 0; i < 6; i++) {
                float h = RaiBolt.hash(i * 23 + 5), life = (t * (0.055F + 0.02F * h) + h * 3) % 1;
                int side = i % 2 == 0 ? 1 : -1;
                world.anchor(view.set(true, side * (0.98F + 0.10F * (i / 2)), -0.78F + 0.12F * life, -1.02F)).rotZ(side * 10).petal(rim.erode(0.14F + 0.86F * CoreCurve.smooth((life - 0.3F) / 0.7F)), (0.26F + 0.16F * h) * up, 0.11F, 90, 14 * Mth.sin(t * 0.3F + i), 0.3F, 0.5F, 0.4F);
            }
            if (t < 6 || gone > 0.3F) return;
            // 視界の縁を、時おり小さな稲妻が這う
            int beat = (int) (t / 2), slot = (int) (t / 11), seed = e.seed() + beat * 71;
            float into = t - slot * 11;
            if (into < 5) {
                int s = RaiBolt.hash(slot * 7 + 2) < 0.5F ? -1 : 1;
                float y = -0.62F + 0.7F * RaiBolt.hash(slot * 13 + 4), k = into / 5;
                Vec3 a = new Vec3(s * 1.26, y, -1), b = new Vec3(s * (1.02 + 0.16 * RaiBolt.hash(slot + 9)), y + 0.42, -1);
                RaiBolt.line(world.anchor(view.set(true, 0, 0, 0)), arc, RaiBolt.kink(a, b, 7, 0.05, seed), 0.022F, 0.008F, CoreCurve.smooth((k - 0.5F) * 2), CoreCurve.out(k * 3));
            }
        }

        private void m(FxModel model, int index) {
            model.body.external(index, bone);
        }

        /** 兜の眉庇。閉じる時に上から落ちてきて、視界の一番上にだけ細く残る */
        private void brim(FxDraw world, float t, float gone) {
            float in = CoreCurve.clamp((t - 3.6F) / 2.4F);
            if (in <= 0 || gone >= 1) return;
            float drop = 0.30F * (1 - CoreCurve.in(in)) + 0.075F * CoreCurve.smooth((t - 16) / 14F) + 0.5F * CoreCurve.in(gone * 1.6F);
            FxDraw d = world.anchor(view.set(true, 0, drop, 0));
            FxStyle iron = FxStyle.tile("noise", "noise").uvA(2.2F, 0.4F).calm(0.93F).ramp(URUSHI).glow(0.04F).bloom(0.2F).soft(0).front();
            d.cloth(iron, 64, 3, (u, v, o) -> {
                float x = (u * 2 - 1) * 1.45F, low = 0.605F - 0.060F * x * x;
                o.set(x, low + v * 0.36F, -1 - 0.02F * v);
                // 眉庇の筋金。八つ目ごとに一本
                o.heat = (Math.round(u * 64) % 8 == 0 ? 0.62F : 0.26F) - 0.10F * v;
            });
            Vec3[] edge = new Vec3[15];
            for (int i = 0; i < edge.length; i++) {
                float x = (i / 14F * 2 - 1) * 1.45F;
                edge[i] = new Vec3(x, drop + 0.603F - 0.060F * x * x, -0.995);
            }
            FxPath path = new FxPath();
            for (Vec3 p : edge) path.add(p, 0.016F);
            world.anchor(view.set(true, 0, 0, 0)).ribbon(trim, path);
            if (RaiBolt.hash((int) (t / 2) * 7 + 1) > 0.72F) RaiBolt.line(world.anchor(view.set(true, 0, 0, 0)), arc, edge, 0.012F, 0.012F, 0, 1);
        }
    }

    private static void sparks(FxContext c, Vec3 at, int n, float power, float r) {
        c.emit(FxStyle.spark()).ramp(BOLT).glow(1).heat(1.1F).bloom(0.8F).at(at).sphere(r).outward().speed(0.10F * power, 0.42F * power).lift(0.05F * power).gravity(0.022F).drag(0.92F).bounce(0.4F).life(6, 16).size(0.016F, 0.04F).sizeCurve(Curve.SHRINK).streak(1.3F).burst(n);
    }

    // ------------------------------------------------------------ 追い打ちと跳ね返し

    /** 打ち込んだ拳や刃の後から、腕を伝って走る一本 */
    private static void chase(FxContext c) {
        Entity from = c.entity(), to = c.targetEntity();
        boolean own = c.param(0, 1) > 0.5F && from != null, fp = own && FxAnchor.firstPerson(from);
        FxAnchor hand = own ? FxAnchor.bone(from, "hand_r") : FxAnchor.at(c.pos);
        FxPose pose = new FxPose();
        FxStyle arc = RaiBolt.paint(BOLT);
        float s = c.scale;
        int seed = c.random.nextInt(9999);
        c.draw(8, (d, t, age) -> {
            Vec3 a = hand.resolve(d.partial(), pose) ? RaiBolt.world(pose) : c.pos, b = to != null && to.isAlive() ? Targets.center(to) : c.target;
            int k = seed + (int) (age / 2) * 23;
            float in = CoreCurve.out((age + 0.7F) / 1.6F), out = CoreCurve.smooth((t - 0.4F) / 0.6F), w = s * (fp ? 0.6F : 1);
            Vec3[] l = RaiBolt.kink(a, b, 7, 0.20 * s, k);
            RaiBolt.line(d, arc, l, 0.05F * w, 0.12F * s, out, in);
            if (age < 1) return;
            // 当たった体の上で弾ける
            for (int i = 0; i < (s > 1.2F ? 6 : 3); i++) RaiBolt.line(d, arc, RaiBolt.kink(b, b.add(RaiBolt.swing(k + i * 5) * s, RaiBolt.swing(k + i * 9) * 0.9 * s, RaiBolt.swing(k + i * 13) * s), 5, 0.16 * s, k + i * 31), 0.08F * s * (1 - t), 0.01F, 0, 1);
        });
        sparks(c, c.target, s > 1.2F ? 18 : 8, 0.9F * s, 0.2F);
        if (s > 1.2F) c.light(FxAnchor.at(c.target), 7, 0x9CD0FF, 2.4F, 6);
    }

    /** 触れた相手へ、鎧の板から幾筋もまとわりつく */
    private static void retort(FxContext c) {
        Entity from = c.entity(), to = c.targetEntity();
        FxStyle arc = RaiBolt.paint(BOLT);
        int seed = c.random.nextInt(9999);
        float s = c.scale;
        c.draw(11, (d, t, age) -> {
            Vec3 a = from == null ? c.pos : Targets.center(from), b = to != null && to.isAlive() ? Targets.center(to) : c.target, f = b.subtract(a), side = f.cross(RaiBolt.UP).normalize();
            if (f.lengthSqr() < 0.01) return;
            a = a.add(f.normalize().scale(0.55));
            for (int i = 0; i < 4; i++) {
                float q = age - i * 0.8F;
                if (q < 0) continue;
                int k = seed + i * 41 + (int) (q / 2) * 17;
                Vec3 m = b.add(side.scale(0.35 * s * (i % 2 == 0 ? 1 : -1))).add(0, (i - 1.5) * 0.42 * s, 0);
                RaiBolt.line(d, arc, RaiBolt.kink(a.add(0, (i - 1.5) * 0.3, 0), m, 6, 0.22, k), 0.08F, 0.03F, CoreCurve.smooth((q - 4) / 4F), CoreCurve.out((q + 0.6F) / 1.5F));
            }
        });
        sparks(c, c.target, 12, 0.9F, 0.3F);
    }
}
