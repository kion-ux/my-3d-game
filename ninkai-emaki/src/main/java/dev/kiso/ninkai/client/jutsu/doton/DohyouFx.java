package dev.kiso.ninkai.client.jutsu.doton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.pack.doton.Dohyou;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * 題: 奉納の相撲。野原に、土俵と水引幕と四色の房だけがふいに現れる。
 * 流れ: 土が円く盛り上がる(0〜9) → 俵が端から順に「ぽん、ぽん」と跳ねて収まる(8〜18) → 塩が扇に舞う(10) → 幕と房が空から降りる(10〜22) → 四股が三度(24・40・56)、踏むたび俵も房も人も跳ねる → 勝負がつくと軍配が上がり、座布団が舞う → 幕が空へ引き上げられ、土が沈む。
 * 見せ場: 高く上げた足が落ちた瞬間、土俵の上の物がいっせいに宙へ浮く一枚。
 */
final class DohyouFx {
    private static final float R = (float) Dohyou.R, HIGH = (float) Dohyou.HIGH;
    /** 俵を埋めた輪の半径 / 幕の辺の半分 / 幕の下の端の高さ */
    private static final float BALE = 5.95F, MAKU = 5.4F, SAGE = 5.3F;
    private static final FxRamp MURASAKI = FxRamp.stops(0F, 0x1C0B30, 0.3F, 0x3F1D63, 0.6F, 0x6C3D94, 0.85F, 0xA27AC0, 1F, 0xD8C0E4);
    private static final FxRamp SHIRO = FxRamp.stops(0F, 0x8C8676, 0.35F, 0xC9C3B2, 0.7F, 0xEFEADC, 1F, 0xFFFFFF);
    /** 四方の房。東=青、南=赤、西=白、北=黒 */
    private static final FxRamp[] FUSA = {FxRamp.stops(0F, 0x0C2A2C, 0.4F, 0x1F6A5E, 0.75F, 0x4FA48A, 1F, 0xB4DCC4), FxRamp.stops(0F, 0x3A0808, 0.4F, 0x9E1E16, 0.75F, 0xD8502C, 1F, 0xF6B088), SHIRO, FxRamp.stops(0F, 0x050507, 0.4F, 0x17171D, 0.75F, 0x3A3A44, 1F, 0x8A8A96)};
    private static final FxRamp GUNBAI = FxRamp.stops(0F, 0x0A0506, 0.22F, 0x241012, 0.45F, 0x8E1D14, 0.62F, 0xC98B2C, 0.82F, 0xF0C860, 1F, 0xFFF3C4);

    private DohyouFx() {}

    static void register() {
        FxRegistry.registerEntity("doton/dohyou/ba", (JutsuZone e) -> new Ba(e));
        FxRegistry.register("doton/dohyou/shiko", DohyouFx::shiko);
        FxRegistry.register("doton/dohyou/nokoru", DohyouFx::nokoru);
        FxRegistry.register("doton/dohyou/nanori", DohyouFx::nanori);
    }

    private static final class Ba extends BodyFx<JutsuZone> {
        private final Iwakumi mound = Iwakumi.of("dohyou"), tawara = Iwakumi.of("tawara");
        private Vec3 at;
        private FxStyle[] skin;
        private FxStyle maku, heri, line, rope;
        private final FxStyle[] fusa = new FxStyle[4];
        private FxRamp dust;
        private int endAge = -1, upAge = -1;

        Ba(JutsuZone e) {
            super(e);
        }

        private void begin() {
            at = e.position();
            skin = Iwakumi.skins(c, at);
            skin[Iwakumi.TUTI] = RockMesh.skin(Blocks.PACKED_MUD.defaultBlockState(), at).tint(0xE8CDA2);
            skin[Iwakumi.NAWA] = RockMesh.skin(Blocks.HAY_BLOCK.defaultBlockState(), at).tint(0xF2DCA4);
            dust = RockMesh.dust(c, at.add(0, 0.2, 0));
            maku = FxStyle.tile("wind", "noise").uvA(3, 0.35F).uvB(5, 1).calm(0.55F).ramp(MURASAKI).glow(0.02F).bloom(0).lit(0.9F).soft(0);
            heri = FxStyle.tile("noise").uvA(4, 0.2F).calm(0.85F).ramp(SHIRO).bias(0.2F).glow(0).bloom(0).lit(1).soft(0);
            line = FxStyle.tile("noise").uvA(1, 2).calm(0.5F).ramp(SHIRO).bias(0.15F).glow(0).bloom(0).lit(1).edge(0.10F, 0.10F).edgeSoft(0.1F).soft(0);
            rope = FxStyle.tile("tsuna").uvA(7, 1).ramp(SHIRO).glow(0).bloom(0).lit(1).soft(0);
            for (int i = 0; i < 4; i++) fusa[i] = FxStyle.tile("wind").uvA(0.5F, 5).calm(0.25F).ramp(FUSA[i]).glow(0).bloom(0).lit(1).soft(0);
            // 盛り上がる土の縁から、砂煙が外へ低く流れる
            c.emit("dust_kick").ramp(dust).matte().soft(0.5F).at(at.add(0, 0.15, 0)).ring(R + 1, 0.5F).outward().speed(0.10F, 0.26F).drag(0.87F).life(12, 22).size(0.5F, 1.0F).rate(9, 7);
            for (int i = 0; i < 12; i++) {
                float a = i * 30 * Mth.DEG_TO_RAD;
                Vec3 o = new Vec3(Mth.cos(a), 0, Mth.sin(a)), p = at.add(o.scale(R + 0.9)).add(0, 0.2, 0);
                FxDebris.burst(c.level, RockMesh.soil(c, p), p, o.add(0, 1.3, 0).normalize(), 0.5F, 0.34F, 3, 0.3F, c.random);
            }
            FxScreen.shake(0.4F, 10, at, 24);
        }

        @Override
        protected void update() {
            if (age == 0) begin();
            if (e.ending() && endAge < 0) endAge = age;
            if (upAge < 0 && (endAge >= 0 || e.fxParam() > 0)) upAge = age;
            if (age == Dohyou.SALT && e.owner() != null) salt();
            for (int i = 0; i < 20; i++) if (age == Math.round(pop(i)) + 5) {
                Vec3 p = bale(i, 0);
                c.emit("dust_kick").ramp(dust).matte().soft(0.5F).at(p).sphere(0.5F).outward().speed(0.03F, 0.08F).drag(0.86F).life(7, 12).size(0.25F, 0.45F).burst(2);
            }
            if (endAge >= 0 && age - endAge < 12) c.emit("dust_kick").ramp(dust).matte().soft(0.5F).at(at.add(0, 0.2, 0)).ring(R + 0.6F, 0.8F).outward().speed(0.03F, 0.12F).drag(0.88F).life(14, 24).size(0.5F, 1.1F).burst(5);
        }

        /** 塩まき。白い粒が扇に散り、床に白く残る */
        private void salt() {
            Vec3 f = Vec3.directionFromRotation(0, e.owner().yBodyRot), p = e.owner().position().add(0, 1.5, 0).add(f.scale(0.6));
            c.emit("sand_grain").ramp(SHIRO).glow(0.12F).bloom(0).lit(0.8F).at(p).sphere(0.12F).dir(f.add(0, 0.75, 0).normalize(), 26).speed(0.16F, 0.42F).gravity(0.035F).drag(0.97F).stick().life(26, 52).size(0.022F, 0.05F).burst(150);
            c.emit("dust_kick").ramp(SHIRO).matte().alpha(Curve.of(0, 0.5F, 0.4F, 0.4F, 1, 0)).at(p).sphere(0.2F).dir(f.add(0, 0.6, 0).normalize(), 20).speed(0.14F, 0.30F).gravity(0.012F).drag(0.92F).life(10, 18).size(0.18F, 0.42F).burst(10);
        }

        private static float pop(int i) {
            return 8 + 0.5F * ((i * 7) % 20);
        }

        /** 直近の四股から何 tick か。まだなら 99 */
        private static float since(float q) {
            float s = 99;
            for (int t : Dohyou.SHIKO) if (q >= t) s = q - t;
            return s;
        }

        /** 徳俵（四方）は、一つ分だけ外へずれている */
        private Vec3 bale(int i, double y) {
            float a = i * 18 * Mth.DEG_TO_RAD, r = BALE + (i % 5 == 0 ? 0.34F : 0);
            return at.add(Mth.sin(a) * r, HIGH + 0.05 + y, Mth.cos(a) * r);
        }

        @Override
        public void render(FxDraw d, float partial) {
            if (at == null) return;
            float q = Math.max(0, age - 1 + partial), gone = endAge < 0 ? 0 : CoreCurve.clamp((q - endAge) / Dohyou.FADE), beat = since(q);
            float up = CoreCurve.back(q / Dohyou.RISE), down = CoreCurve.in(gone);
            // 土の台。四股のたびに、ずしりと沈んで戻る
            double y = -1.35 * (1 - up) - 1.35 * down - 0.05 * Math.exp(-beat * 0.5) * Math.cos(beat * 1.3);
            d.at(at.add(0, y, 0)).litFrom(at.add(0, 2, 0));
            mound.draw(d, skin);
            for (int i = 0; i < 20; i++) {
                float t = (q - pop(i)) / 5F, hop = beat < 9 ? beat - 0.12F * i % 1.2F : 9, sink = CoreCurve.in(gone * 1.4F - 0.02F * i);
                if (t <= 0 || sink >= 1) continue;
                double h = t < 1 ? 1.5 * 4 * t * (1 - t) - 0.5 * (1 - t) : y;
                if (hop > 0 && hop < 6) h += 0.42 * 4 * (hop / 6) * (1 - hop / 6);
                float spin = t < 1 ? (1 - t) * 130 : hop > 0 && hop < 6 ? 9 * Mth.sin(hop / 6 * Mth.TWO_PI) * (i % 2 * 2 - 1) : 0;
                d.at(bale(i, h - 1.0 * sink)).litFrom(at.add(0, 2, 0)).rotY(i * 18).rotX(spin);
                tawara.draw(d, skin);
            }
            if (q > Dohyou.RISE && gone < 0.5F) {
                float k = CoreCurve.clamp((q - Dohyou.RISE) / 5F);
                for (int s = -1; s <= 1; s += 2) d.at(at.add(0, HIGH + y + 0.055, 0)).rotY(45).move(0, 0, s * 0.85).cloth(line.alpha(0.92F), 8, 1, (u, v, o) -> o.set((u - 0.5F) * 1.7F * k, 0, (v - 0.5F) * 0.17F));
            }
            hangings(d, q, beat);
        }

        // -------------------------------------------------- 水引幕と房

        private void hangings(FxDraw d, float q, float beat) {
            float in = CoreCurve.out((q - 9) / 11F), out = upAge < 0 ? 0 : CoreCurve.in((q - upAge - 2) / 18F);
            if (in <= 0 || out >= 1) return;
            // 空から降りてきて、行き過ぎて揺れる。踏まれると跳ね上がる
            float lift = 9 * (1 - in) + 11 * out + 0.30F * Mth.sin(Math.min(1, beat / 8F) * Mth.PI), show = Math.min(in * 1.6F, 1) * (1 - CoreCurve.clamp(out * 1.5F - 0.5F));
            float ring = 0.9F * (float) Math.exp(-Math.max(0, q - 18) * 0.12F) + (beat < 40 ? 1.1F * (float) Math.exp(-beat * 0.14F) : 0);
            Vec3 top = at.add(0, HIGH + SAGE + lift, 0);
            FxStyle m = maku.alpha(show), w = heri.alpha(show);
            for (int s = 0; s < 4; s++) {
                int n = s;
                Cut f = (u, v, o) -> {
                    // 中ほどを揚巻で絞り上げた、二つの弧
                    float x = (u - 0.5F) * 2, arc = Math.abs(Mth.sin(u * Mth.TWO_PI)), low = 0.55F + 0.62F * (float) Math.pow(arc, 0.7F);
                    float fold = 0.07F * Mth.sin(u * 46 + n) * v, blow = (0.10F * Mth.sin(q * 0.16F + u * 5 + n * 1.7F) + 0.16F * ring * Mth.sin(q * 0.8F + u * 3)) * v;
                    o.set(x * MAKU, 1.15F - low * v, MAKU + fold + blow);
                };
                d.at(top).rotY(s * 90).cloth(m, 40, 4, f::put);
                d.at(top).rotY(s * 90).cloth(w, 40, 1, (u, v, o) -> {
                    f.put(u, 0.86F + 0.14F * v, o);
                    o.z += 0.012F;
                });
                d.at(top).rotY(s * 90).cloth(w, 40, 1, (u, v, o) -> {
                    f.put(u, 0.86F + 0.14F * v, o);
                    o.z -= 0.012F;
                });
            }
            for (int s = 0; s < 4; s++) {
                float a = (45 + 90 * s) * Mth.DEG_TO_RAD;
                Vec3 k = top.add(Mth.sin(a) * MAKU * Mth.SQRT_OF_TWO, 1.15, Mth.cos(a) * MAKU * Mth.SQRT_OF_TWO);
                // 吊り綱は、上へ行くほど空に溶ける
                FxPath p = new FxPath();
                p.add(k, 0.045F);
                p.add(k.add(-Mth.sin(a) * 0.8, 3, -Mth.cos(a) * 0.8), 0.04F);
                p.add(k.add(-Mth.sin(a) * 1.6, 6, -Mth.cos(a) * 1.6), 0.004F);
                d.tube(rope.alpha(0.9F * show), p, 5);
                // 房。根もとの結びから、ふくらんで、裾で開く
                float sx = 6 * ring * Mth.sin(q * 0.42F + s) + 1.6F * Mth.sin(q * 0.09F + s * 2), sz = 5 * ring * Mth.cos(q * 0.38F + s * 1.3F) + 1.4F * Mth.cos(q * 0.08F + s);
                d.at(k.add(0, -0.25, 0)).rotX(180 + sx).rotZ(sz).lathe(fusa[s].alpha(show), 12, 9, (i, j, o) -> {
                    float v = j, r = v < 0.10F ? 0.07F + 1.6F * v : v < 0.16F ? 0.15F : 0.15F + 0.20F * CoreCurve.out((v - 0.16F) / 0.5F) + 0.05F * v;
                    o.set(r * (1 + 0.10F * Mth.sin(i * 40)), 2.35F * v, 1, 0);
                });
            }
        }
    }

    /** 幕の面 */
    private interface Cut {
        void put(float u, float v, FxDraw.Node o);
    }

    // -------------------------------------------------- 四股

    private static void shiko(FxContext c) {
        int k = (int) c.param(0, 0);
        FxRamp dust = RockMesh.dust(c, c.pos.add(0, 0.2, 0));
        Vec3 r = new Vec3(-c.dir.z, 0, c.dir.x), foot = (c.entity() == null ? c.pos : c.entity().position()).add(r.scale((k == 1 ? -1 : 1) * 0.55)).add(0, 0.05, 0);
        // 足もとから、低い土の輪が俵まで走る
        FxGround g = FxGround.around(c.level, c.pos, 9);
        FxStyle veil = FxStyle.tile("wind", "noise").uvA(5, 0.5F).uvB(4, 1).calm(0.5F).ramp(dust).matte().alpha(0.8F).edge(0.05F, 0.45F).edgeSoft(0.25F).soft(0.4F);
        c.draw(9, (d, t, a) -> d.groundRing(veil.erode(0.10F + 0.90F * t), c.pos, 5.6F * CoreCurve.out(t), 0.8F + 5.4F * CoreCurve.out(t), 0.65F * (1 - t) + 0.05F, g));
        c.draw(6, (d, t, a) -> d.warpRing(foot.add(0, 0.4, 0), 5.5F, t, 0.2F, 0.7F * (1 - t)));
        c.decal(FxStyle.sprite("rock_crack_1").ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.85F).frame(11.9F), foot, 1.5F + 0.25F * k, c.rand(0, 360), 90);
        c.emit("dust_kick").ramp(dust).matte().soft(0.5F).at(foot).ring(0.4F, 0.2F).outward().speed(0.12F, 0.30F).drag(0.85F).life(9, 17).size(0.35F, 0.75F).burst(18);
        // 土俵じゅうの砂つぶが、いっせいに浮く
        c.emit("sand_grain").ramp(dust).matte().at(c.pos.add(0, 0.08, 0)).box(4.2F, 0.02F, 4.2F).dir(new Vec3(0, 1, 0), 9).speed(0.16F, 0.36F).gravity(0.05F).life(10, 16).size(0.03F, 0.075F).burst(120);
        FxDebris.burst(c.level, Blocks.PACKED_MUD.defaultBlockState(), foot.add(0, 0.1, 0), new Vec3(0, 1, 0), 0.9F, 0.34F, 9, 0.18F, c.random);
        FxScreen.shake(0.65F + 0.15F * k, 9, c.pos, 26);
        if (k == 2 && c.mine()) FxScreen.radialBlur(0.25F, 5);
    }

    /** 残った。俵に踏ん張った足が、藁くずと土を散らす */
    private static void nokoru(FxContext c) {
        FxRamp dust = RockMesh.dust(c, c.pos.add(0, 0.1, 0));
        Vec3 in = c.dir.scale(-1).add(0, 0.5, 0).normalize();
        c.emit("dust_kick").ramp(dust).matte().soft(0.4F).at(c.pos).sphere(0.35F).dir(in, 40).speed(0.05F, 0.14F).drag(0.86F).life(7, 13).size(0.25F, 0.5F).burst(6);
        FxDebris.burst(c.level, Blocks.HAY_BLOCK.defaultBlockState(), c.pos.add(0, 0.15, 0), in, 0.8F, 0.2F, 6, 0.10F, c.random);
    }

    // -------------------------------------------------- 勝ち名乗り

    /** 軍配が振り下ろされて勝った側を指し、座布団が舞う */
    private static void nanori(FxContext c) {
        FxRamp dust = RockMesh.dust(c, c.pos);
        c.emit("dust_kick").ramp(dust).matte().soft(0.5F).at(c.pos).sphere(0.6F).dir(c.dir.add(0, 0.25, 0), 26).speed(0.2F, 0.5F).drag(0.87F).life(12, 22).size(0.5F, 1.1F).burst(18);
        FxDebris.burst(c.level, Blocks.HAY_BLOCK.defaultBlockState(), c.pos.add(0, 0.2, 0), c.dir.add(0, 0.8, 0).normalize(), 0.8F, 0.4F, 16, 0.14F, c.random);
        FxScreen.shake(0.6F, 9, c.pos, 26);
        Vec3 side = new Vec3(-c.dir.z, 0, c.dir.x), stand = c.pos.subtract(c.dir.scale(R)).add(side.scale(3.1)).add(0, 3.0, 0);
        FxStyle g = FxStyle.sprite("gunbai").ramp(GUNBAI).glow(0.04F).bloom(0).lit(0.9F).soft(0);
        c.draw(46, (d, t, a) -> {
            float in = CoreCurve.back(a / 5F), swing = CoreCurve.back((a - 7) / 5F), out = CoreCurve.in((a - 36) / 10F);
            d.at(stand.add(0, 0.8 * (1 - in) + 1.6 * out, 0)).face(side).rotZ(0);
            // 軍配は柄の手もとを軸に、上から勝った側へ倒れる
            d.rotY(90).rotZ(-10 + 88 * swing).scale(Math.max(0.01F, in));
            for (int s = -1; s <= 1; s += 2) d.push().move(0, 1.35, 0.045 * s).rotY(s > 0 ? 0 : 180).quad(g.erode(out), 1.55F, 1.55F).pop();
        });
        FxStyle[] zabu = {cushion(MURASAKI), cushion(FUSA[1])};
        for (int i = 0; i < 16; i++) {
            float a0 = c.rand(0, 360) * Mth.DEG_TO_RAD, r0 = c.rand(9, 12), hop = c.rand(4.5F, 7.5F), spin = c.rand(-26, 26), tilt = c.rand(-22, 22), len = c.rand(26, 38);
            Vec3 mid = c.pos.subtract(c.dir.scale(R)), from = mid.add(Mth.sin(a0) * r0, -0.5, Mth.cos(a0) * r0), to = mid.add(c.rand(-4, 4), 0.1, c.rand(-4, 4));
            FxStyle z = zabu[i % 2];
            c.draw(6 + i, Math.round(len) + 16, (d, t, a) -> {
                float u = Math.min(1, a / len), fly = 1 - u;
                Vec3 p = from.lerp(to, u).add(0, hop * 4 * u * (1 - u), 0);
                float gone = CoreCurve.clamp((a - len - 4) / 12F);
                d.at(p).rotY(spin * a * (u < 1 ? 1 : len / Math.max(a, 1))).rotX(tilt * Math.min(1, fly * 4)).rotZ(tilt * 0.6F * Math.min(1, fly * 4));
                d.box(z.erode(gone), 0.36F, 0.055F, 0.36F).box(z.erode(gone), 0.28F, 0.085F, 0.28F);
            });
        }
    }

    private static FxStyle cushion(FxRamp r) {
        return FxStyle.tile("noise").uvA(1, 1).calm(0.6F).ramp(r).glow(0).bloom(0).lit(1).soft(0);
    }
}
