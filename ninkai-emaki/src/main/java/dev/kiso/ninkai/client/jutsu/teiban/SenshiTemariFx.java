package dev.kiso.ninkai.client.jutsu.teiban;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.ChargeFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.teiban.SenshiTemari;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import static dev.kiso.ninkai.jutsu.pack.teiban.SenshiTemari.*;

/**
 * 題: てん、てん、てん。遊びの毬が、三つ目で岩ほどになる。
 * 流れ: 足もとで毬をつく。地に触れるたび、色糸が四方から巻きついて柄が変わる(菊 → 麻の葉 → 十二の花) → 回し蹴り。ほつれた糸を引きながら跳ねて追う →
 *   当たると千本の糸がほどけ、敵を独楽のように回して巻き上げる。毬は痩せて芯だけになる → 空に大きな菊のかがりが一段ずつ描かれ → 弾けて、糸屑が舞う。
 * 見せ場: 空にかがられる大輪の菊。光らせず、糸の色で見せる。
 */
public final class SenshiTemariFx {
    private static final FxRamp TIRI = FxRamp.stops(0F, 0x4A3C30, 0.4F, 0x8E7A62, 0.75F, 0xD0BC9A, 1F, 0xFFF6E0), KIN = FxRamp.stops(0F, 0x5A3408, 0.4F, 0xC88A24, 0.75F, 0xF8D878, 1F, 0xFFFBE4);
    /** 糸の色。かがりの内側から外側へ */
    private static final int[] IRO = {0xFFF4DC, 0xFFC4C4, 0xF4707C, 0xD0203E, 0x8E1030, 0xF6C448, 0xF6C448, 0xFFF4DC, 0xA6E0D0, 0x3A9AA0, 0x1C5880, 0x2A2C64};
    private static final int[] HOTURE = {0xF6C448, 0xE0304C, 0xFFF4DC, 0x3A9AA0, 0xF4909C, 0x8A62C0, 0xF6A43C, 0x6CA848};

    private SenshiTemariFx() {}

    public static void register() {
        ChargeFx.register("ninpo/senshi_temari", (c, nodes, level) -> {
            if (!(c.entity() instanceof LivingEntity e)) return;
            Tuku t = new Tuku(c, e, level);
            nodes.add(t);
            FxEngine.add(t);
        });
        FxRegistry.register("ninpo/senshi_temari/keru", SenshiTemariFx::keru);
        FxRegistry.register("ninpo/senshi_temari/hazumu", SenshiTemariFx::hazumu);
        FxRegistry.register("ninpo/senshi_temari/hodoku", c -> FxEngine.add(new Hodoku(c)));
        FxRegistry.registerEntity("ninpo/senshi_temari/mari", (JutsuZone e) -> new Korogaru(e));
    }

    // ------------------------------------------------------------ 毬と糸

    /** べた塗りの糸 */
    private static FxStyle ito(int rgb) {
        return FxStyle.tile("noise").uvA(1, 1).calm(1).ramp(FxRamp.GREY).heat(1.6F).tint(rgb).glow(0.04F).bloom(0).lit(0.75F).soft(0).solid(true);
    }

    private static FxStyle[] itos(int[] rgb) {
        FxStyle[] s = new FxStyle[rgb.length];
        for (int i = 0; i < s.length; i++) s[i] = ito(rgb[i]);
        return s;
    }

    private static float hash(int n) {
        float x = Mth.sin(n * 12.9898F) * 43758.547F;
        return x - Mth.floor(x);
    }

    private static final class Tama {
        final FxStyle[] hada = new FxStyle[3];
        final Quaternionf q = new Quaternionf(), qo = new Quaternionf(), im = new Quaternionf();

        Tama() {
            String[] n = {"kiku", "asanoha", "hosi"};
            for (int i = 0; i < 3; i++) hada[i] = FxStyle.texture(NkId.of("textures/fx_mesh/temari/" + n[i] + ".png")).lit(1).glow(0).bloom(0).soft(0).solid(true);
        }

        /** v だけ転がる */
        void korogasu(Vec3 v, float r) {
            qo.set(q);
            double l = v.horizontalDistance();
            if (l > 1.0E-4) q.premul(new Quaternionf().rotationAxis((float) (l / Math.max(0.2F, r)), (float) (v.z / l), 0, (float) (-v.x / l)));
        }

        /** 縦の軸で回る */
        void mawasu(float rad) {
            qo.set(q);
            q.premul(new Quaternionf().rotationY(rad));
        }

        static int gara(float r) {
            return r < 0.40F ? 0 : r < 0.95F ? 1 : 2;
        }

        /** tubure=1 で真円。上へ伸びる分だけ痩せる */
        void kaku(FxDraw d, Vec3 p, float r, float tubure, int gara, float er) {
            if (r < 0.01F) return;
            float yoko = Mth.invSqrt(Math.max(0.2F, tubure));
            d.at(p).litFrom(p.add(1.2, 4, 0.8)).scale(yoko, tubure, yoko);
            d.matrix().rotate(qo.slerp(q, d.partial(), im));
            int seg = r < 0.4F ? 24 : 44;
            d.lathe(hada[gara].erode(er), seg, seg / 2, (u, v, o) -> {
                float an = (v - 0.5F) * Mth.PI;
                o.set(Mth.cos(an) * r, Mth.sin(an) * r, 1, 1);
            });
        }
    }

    /** 毬の表へ巻きつく糸。k=0 で外、1 で巻き終わり */
    private static void makitori(FxDraw d, FxStyle[] s, FxPath m, Vec3 p, float r, float k, int n, int seed) {
        if (k <= 0 || k >= 1) return;
        for (int i = 0; i < n; i++) {
            float h = hash(i * 7 + seed), h2 = hash(i * 13 + seed), a0 = i * 2.39996F + seed, kk = CoreCurve.clamp(k * 1.35F - 0.35F * h);
            if (kk <= 0 || kk >= 1) continue;
            float nx = Mth.sin(h2 * 3) * 0.5F, nz = Mth.cos(h2 * 5) * 0.5F;
            m.clear();
            for (int j = 0; j <= 28; j++) {
                float u = j / 28F, e = Mth.clamp((kk * 1.7F - 0.7F + (1 - u) * 0.7F), 0, 1), a = a0 + (5.5F + 2 * h) * e, l = Mth.lerp(CoreCurve.smooth(e), r * 1.8F + 0.35F + 0.5F * h2, r * 1.015F), y = Mth.lerp(CoreCurve.smooth(e), 1 - h, 0);
                Vec3 v = new Vec3(Mth.cos(a) * l, y + (Mth.cos(a) * nx + Mth.sin(a) * nz) * l, Mth.sin(a) * l);
                if (e > 0.6F) v = v.normalize().scale(l);
                m.add(p.add(v), 0.013F * Mth.sin(Mth.PI * Mth.clamp(u * 0.9F + 0.08F, 0, 1)) + 0.004F);
            }
            d.ribbon(s[i % s.length], m);
        }
    }

    // ------------------------------------------------------------ つく

    private static final class Tuku extends FxNode {
        final FxContext c;
        final LivingEntity me;
        final ChargeFx.Level level;
        final Tama tama = new Tama();
        final FxStyle[] s = itos(HOTURE);
        final FxStyle kage = FxStyle.disc().ramp(FxRamp.stops(0F, 0x0A060C, 1F, 0x140C18)).glow(0).bloom(0).lit(0).soft(0.2F);
        final FxPath m = new FxPath();
        int tuita;

        Tuku(FxContext c, LivingEntity me, ChargeFx.Level level) {
            super(-1);
            this.c = c;
            this.me = me;
            this.level = level;
        }

        @Override
        protected void tick() {
            float t = level.at(1) * TAME;
            tama.mawasu(0.10F + 0.35F * CoreCurve.clamp(1 - Math.abs((t - 1) % 10 - 5) / 4F));
            if (t >= TUKU + MA * tuita && tuita < 3) { // てん
                tuita++;
                NkSounds.play(c.level, me.position().add(0, 0.2, 0), "ninpo.senshi_temari." + (tuita == 1 ? "ten" : tuita == 2 ? "tenn" : "tenten"), 1, 1);
                float r = ookisa(t + 4);
                Vec3 p = basho(me, r, 1).add(0, 0.05, 0);
                c.emit("dust_kick").ramp(TIRI).matte().soft(0.5F).at(p.add(0, 0.08, 0)).ring(0.12F + 0.4F * r, 0.1F).outward().speed(0.04F + 0.05F * r, 0.10F + 0.12F * r).drag(0.86F).life(8, 14).size(0.14F + 0.12F * r, 0.30F + 0.26F * r).burst(6 + (int) (14 * r));
                FxStyle w = FxStyle.brushRing(0.90F, 0.028F).ramp(TIRI).glow(0).bloom(0).lit(0.8F).soft(0.2F).alpha(0.8F);
                float o = 0.4F + 1.2F * r;
                c.draw(7, (d, u, a) -> d.at(p).floor(w.brush(1, 0.2F).erode(0.06F + 0.94F * u), o * (0.4F + 0.8F * CoreCurve.out(u)), o * (0.4F + 0.8F * CoreCurve.out(u))));
                if (tuita == 3) FxScreen.shake(0.28F, 6, p, 14);
            }
        }

        @Override
        protected void render(FxDraw d, float age) {
            float p = d.partial(), t = Math.min(TAME, level.at(p) * TAME), tt = t >= TAME - 0.01F ? 31 : t, r = ookisa(t);
            Vec3 b = basho(me, r, p);
            float h = hazumi(tt), chi = Math.max(0, 1 - h / 0.16F), hayasa = Mth.abs((t % 10) / 10 * 2 - 1), tub = 1 - 0.20F * chi * chi * (t < 29 ? 1 : 0) + 0.07F * Mth.sin(hayasa * Mth.PI) * (t < 26 ? 1 : 0);
            int g = Tama.gara(r), g0 = t < 15 ? 0 : t < 25 ? 0 : 1, g1 = t < 15 ? 0 : t < 25 ? 1 : 2;
            float k = t < 15 ? 1 : CoreCurve.smooth(t < 25 ? (t - 15) / 4F : (t - 25) / 4.5F);
            Vec3 o = b.add(0, h + r * tub, 0);
            d.at(b.add(0, 0.03, 0)).floor(kage.alpha(0.5F * (1 - 0.5F * h)), r * (1.15F - 0.3F * h), r * (1.15F - 0.3F * h));
            if (k < 1) tama.kaku(d, o, r * 0.985F, tub, g0, 0);
            tama.kaku(d, o, r, tub, g1, 1 - k);
            for (int i = 0; i < 3; i++) makitori(d, s, m, o, r, (t - TUKU - MA * i + 1) / 6F, 9 + 9 * i, 11 + i * 31);
        }
    }

    /** 毬の真下 */
    private static Vec3 basho(LivingEntity me, float r, float p) {
        float y = Mth.rotLerp(p, me.yBodyRotO, me.yBodyRot) * Mth.DEG_TO_RAD;
        return me.getPosition(p).add(new Vec3(-Mth.sin(y), 0, Mth.cos(y)).scale(0.55 + r));
    }

    // ------------------------------------------------------------ 蹴る・跳ねる

    private static void keru(FxContext c) {
        if (!(c.entity() instanceof LivingEntity me)) return;
        float r = c.param(0, OOKI), t0 = c.param(1, TAME), h0 = hazumi(t0 >= TAME - 0.1F ? 31 : t0) + r, h1 = Math.max(1.05F, r);
        Tama tama = new Tama();
        FxStyle[] s = itos(HOTURE);
        Vec3 f = c.dir.multiply(1, 0, 1).normalize(), w = new Vec3(-f.z, 0, f.x);
        c.draw(KERI + 1, (d, u, a) -> {
            if (a >= KERI + 0.5F) return;
            float k = CoreCurve.clamp(a / KERI), tame = CoreCurve.clamp((a - KERI + 1) / 1.2F);
            Vec3 b = basho(me, r, d.partial());
            tama.kaku(d, b.add(f.scale(0.16 * r * tame)).add(0, Mth.lerp(CoreCurve.smooth(k), h0, h1) + 0.18F * (1 - r / OOKI) * Mth.sin(k * Mth.PI), 0), r, 1 + 0.16F * tame, Tama.gara(r), 0);
        });
        c.after(KERI, () -> {
            Vec3 p = basho(me, r, 1).add(0, h1, 0), q = p.subtract(f.scale(r));
            float o = 0.7F + 0.9F * r;
            FxScreen.shake(0.25F + 0.45F * r / OOKI, 8, p, 20);
            FxStyle wa = FxStyle.brushRing(0.90F, 0.026F).ramp(TIRI).glow(0.04F).bloom(0).lit(0.6F).soft(0.2F).alpha(0.8F);
            c.draw(7, (d, u, a) -> {
                float k = CoreCurve.out(u);
                for (int i = 0; i < 2; i++) d.at(q.add(f.scale(i * 0.5 * k))).face(f).quad(wa.brush(1, 0.3F * i).erode(0.05F + 0.95F * u), o * (0.5F + (1 - 0.3F * i) * k), o * (0.5F + (1 - 0.3F * i) * k));
            });
            c.draw(5, (d, u, a) -> d.warpRing(q, 2.2F + 2 * r, u, 0.2F, 0.5F * (1 - u)));
            // ほつれた糸が蹴り足の向きへ散る
            hoture(c, q, f.scale(0.8).add(w.scale(-0.5)).add(0, 0.5, 0), 0.30F + 0.2F * r, 10 + (int) (10 * r), 16);
            c.emit("dust_kick").ramp(TIRI).matte().soft(0.5F).at(me.position().add(0, 0.12, 0)).ring(0.5F, 0.3F).outward().speed(0.08F, 0.2F).drag(0.86F).life(9, 16).size(0.24F, 0.5F).burst(14);
        });
    }

    /** 短い糸屑が、muki を芯に散って、ゆれながら落ちる */
    private static void hoture(FxContext c, Vec3 p, Vec3 muki, float v, int n, int life) {
        FxStyle[] s = itos(HOTURE);
        FxPath m = new FxPath();
        int seed = c.random.nextInt(1000);
        c.draw(life, (d, u, a) -> {
            for (int i = 0; i < n; i++) {
                float h1 = hash(i * 5 + seed), h2 = hash(i * 9 + seed), h3 = hash(i * 17 + seed), kie = CoreCurve.smooth((u - 0.6F) / 0.4F);
                Vec3 x = muki.add(h1 * 1.6 - 0.8, h2 * 1.6 - 0.8, h3 * 1.6 - 0.8).normalize();
                float go = v * (0.5F + h2) * (1 - (float) Math.pow(0.86, a)) / 0.14F;
                Vec3 o = p.add(x.scale(go)).add(0, -0.014 * a * a * (0.5 + 0.5 * h1), 0), t = x.cross(new Vec3(h2 - 0.5, 0.7, h1 - 0.5)).normalize(), y = x.cross(t);
                float l = 0.35F + 0.55F * h3, fu = a * 0.35F + h1 * 6;
                m.clear();
                for (int j = 0; j <= 7; j++) {
                    float z = j / 7F - 0.5F;
                    m.add(o.add(t.scale(z * l)).add(y.scale(0.22 * l * Mth.sin(z * 7 + fu))).add(0, 0.12 * l * Mth.cos(z * 5 + fu * 0.7F), 0), (0.016F * Mth.sin(Mth.PI * Mth.clamp(j / 7F * 0.9F + 0.06F, 0, 1)) + 0.003F) * (1 - kie));
                }
                d.ribbon(s[i % s.length], m);
            }
        });
    }

    private static void hazumu(FxContext c) {
        float r = c.param(0, OOKI);
        boolean yuka = c.dir.y > 0.5;
        Vec3 p = c.pos.add(c.dir.scale(0.06));
        FxStyle wa = FxStyle.brushRing(0.90F, 0.028F).ramp(TIRI).glow(0).bloom(0).lit(0.8F).soft(0.2F).alpha(0.8F);
        float o = 0.7F + 1.3F * r;
        c.draw(9, (d, u, a) -> {
            float k = o * (0.4F + 0.9F * CoreCurve.out(u));
            if (yuka) d.at(p).floor(wa.brush(1, 0.2F).erode(0.06F + 0.94F * u), k, k);
            else d.at(p).face(c.dir).quad(wa.brush(1, 0.2F).erode(0.06F + 0.94F * u), k, k);
        });
        c.emit("dust_kick").ramp(TIRI).matte().soft(0.5F).at(p.add(c.dir.scale(0.1))).ring(0.3F + 0.5F * r, 0.2F).outward().speed(0.06F + 0.08F * r, 0.14F + 0.14F * r).drag(0.86F).life(9, 17).size(0.2F + 0.14F * r, 0.4F + 0.3F * r).burst(8 + (int) (12 * r));
        BlockState b = yuka ? FxDebris.below(c.level, c.pos.add(0, 0.3, 0)) : null;
        if (b != null) FxDebris.burst(c.level, b, c.pos.add(0, 0.15, 0), new Vec3(0, 1, 0), 0.8F, 0.18F + 0.12F * r, 3 + (int) (7 * r), 0.10F + 0.06F * r, c.random);
        hoture(c, p.add(c.dir.scale(0.3)), c.dir, 0.12F, 4 + (int) (5 * r), 18);
        if (r > 0.9F) FxScreen.shake(0.35F, 6, p, 22);
    }

    /** 転がり飛ぶ毬 */
    private static final class Korogaru extends BodyFx<JutsuZone> {
        final Tama tama = new Tama();
        final FxStyle[] s = itos(HOTURE);
        final FxStyle kage = FxStyle.disc().ramp(FxRamp.stops(0F, 0x0A060C, 1F, 0x140C18)).glow(0).bloom(0).lit(0).soft(0.2F);
        final List<Vec3> ato = new ArrayList<>();
        final FxPath m = new FxPath();
        float tub = 1.15F, tubO = 1.15F;
        double vy;

        Korogaru(JutsuZone e) {
            super(e);
            vy = e.velocity().y;
        }

        @Override
        protected void update() {
            Vec3 v = e.velocity();
            float r = e.radius() - 0.12F;
            tama.korogasu(v, r);
            tubO = tub;
            tub = vy < -0.05 && v.y > vy + 0.2 ? 0.76F : tub + (1 + 0.10F * (float) Mth.clamp(Math.abs(v.y) * 2, 0, 1) - tub) * 0.45F;
            vy = v.y;
            ato.addFirst(e.position());
            while (ato.size() > 9) ato.removeLast();
        }

        @Override
        public void render(FxDraw d, float partial) {
            float r = e.radius(partial) - 0.12F;
            Vec3 p = e.at(partial);
            tama.kaku(d, p, r, Mth.lerp(partial, tubO, tub), Tama.gara(r), 0);
            // ほつれた糸の尾
            if (ato.size() < 3) return;
            float a = age + partial;
            Vec3 v = e.velocity(), w = new Vec3(-v.z, 0, v.x).normalize();
            for (int i = 0; i < 6; i++) {
                float th = i * Mth.PI / 3 + 0.4F, y = r * 0.8F * Mth.sin(th), x = r * 0.8F * Mth.cos(th);
                m.clear();
                for (int j = 0; j < ato.size(); j++) {
                    float u = j / (ato.size() - 1F);
                    Vec3 z = j == 0 ? p : ato.get(j).lerp(ato.get(j - 1), partial);
                    m.add(z.add(w.scale(x * (1 - 0.4 * u) + 0.16 * u * Mth.sin(a * 0.6F - j * 0.9F + i))).add(0, y * (1 - 0.4 * u) + 0.14 * u * Mth.cos(a * 0.5F - j * 0.8F + i * 2), 0), 0.024F * (1 - u) + 0.003F);
                }
                d.ribbon(s[i], m);
            }
        }
    }

    // ------------------------------------------------------------ ほどける

    private static final class Hodoku extends FxNode {
        final FxContext c;
        final Vec3 at, hajime, f, w;
        final float r, s;
        final Tama tama = new Tama();
        final FxStyle[] ho = itos(HOTURE), ki = itos(IRO);
        final FxStyle maki = FxStyle.texture(NkId.of("textures/fx_mesh/temari/maki.png")).lit(0.9F).glow(0.03F).bloom(0).soft(0), kage = FxStyle.disc().ramp(FxRamp.stops(0F, 0x0A060C, 1F, 0x140C18)).glow(0).bloom(0).lit(0).soft(0.2F);
        final List<LivingEntity> hito = new ArrayList<>();
        final List<Boolean> oo = new ArrayList<>();
        final FxPath m = new FxPath();
        final int seed;
        int t;

        Hodoku(FxContext c) {
            super(-1);
            this.c = c;
            at = c.pos;
            hajime = c.target;
            f = c.dir.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : c.dir;
            w = new Vec3(f.z, 0, -f.x);
            r = c.param(0, OOKI);
            s = r / OOKI;
            seed = c.random.nextInt(1000);
            for (int i = 0; i < c.param(1, 0); i++) {
                int id = Math.round(c.param(2 + i, 0));
                if (!(c.level.getEntity(Math.abs(id)) instanceof LivingEntity e)) {
                    hito.add(null);
                    oo.add(false);
                    continue;
                }
                hito.add(e);
                oo.add(id < 0);
                if (id > 0) Sakasama.mawase(e, new Vec3(0, 1, 0), p -> !alive() ? 0 : koma(t + p));
            }
            FxScreen.shake(0.35F + 0.35F * s, 8, at, 24);
            hoture(c, hajime, new Vec3(0, 0.6, 0), 0.22F + 0.2F * s, 14 + (int) (18 * s), 20);
            if (c.mine() && c.entity() instanceof LivingEntity me && s > 0.3F) CutList.of(me, JutsuRank.A).gaze(3, 14, () -> at.add(0, 2, 0), 0.4F).gaze(KIKU - 3, 24, this::sora, 0.55F).play();
        }

        /** 独楽の回り（度） */
        static float koma(float t) {
            float o = koma0(HAJIKE);
            return t > HAJIKE + 10 ? 0 : t > HAJIKE ? Mth.lerp(CoreCurve.out((t - HAJIKE) / 10F), o, 360F * Mth.ceil(o / 360)) : koma0(t);
        }

        private static float koma0(float t) {
            float a = Math.max(0, t - KARAMU);
            return a < 12 ? 46F * a * a / 24 : 46F * (a - 6);
        }

        /** 菊の芯 */
        private Vec3 sora() {
            return at.add(0, takasa(KIKU, s) + 0.9 + 0.5 * s, 0).subtract(f.scale(0.9 + 0.8 * s));
        }

        @Override
        protected void tick() {
            t++;
            for (LivingEntity e : hito) if (e == Minecraft.getInstance().player && t == KARAMU) FxScreen.vignette(0x3A0C1C, 0.55F, HAJIKE - KARAMU, 8);
            if (t < KIKU && t % 3 == 0) c.emit("dust_kick").ramp(TIRI).matte().soft(0.5F).at(at.add(0, 0.1, 0)).ring(0.5F + 0.9F * s, 0.3F).outward().speed(0.05F, 0.14F).drag(0.88F).life(8, 15).size(0.18F, 0.42F).alpha(0.8F, Curve.BELL).burst(4);
            if (t == HAJIKE) hajikeru();
            if (t > OWARI) {
                for (LivingEntity e : hito) if (e != null) Sakasama.modosu(e);
                kill();
            }
        }

        private void hajikeru() {
            Vec3 o = sora();
            FxScreen.shake(0.5F + 0.5F * s, 12, o, 34);
            float k = 0.4F + 0.6F * s;
            c.draw(7, (d, u, a) -> d.warpRing(o, 7 * k, u, 0.2F, 0.7F * (1 - u)));
            c.emit(FxStyle.spark()).ramp(KIN).glow(0.5F).bloom(0.5F).at(o).sphere(0.6F).outward().speed(0.16F, 0.5F).drag(0.88F).gravity(0.012F).life(12, 26).size(0.03F, 0.06F).burst((int) (34 * k));
            tiru(o, k);
        }

        /** 弾けた糸。はじめは菊の輪のまま広がり、長い糸屑になって舞い落ちる */
        private void tiru(Vec3 o, float k) {
            int n = (int) (110 * k);
            FxPath q = new FxPath();
            c.draw(OWARI - HAJIKE, (d, u, a) -> {
                float kie = CoreCurve.smooth((u - 0.62F) / 0.38F);
                for (int i = 0; i < n; i++) {
                    float h1 = hash(i * 5 + seed), h2 = hash(i * 9 + seed), h3 = hash(i * 17 + seed), an = i * 2.39996F, r0 = 4.0F * k * (0.25F + 0.75F * (float) Math.sqrt(h1));
                    Vec3 x = w.scale(Mth.cos(an)).add(0, Mth.sin(an), 0), z = x.add(f.scale(h2 * 1.4 - 0.7)).normalize();
                    float go = (0.20F + 0.22F * h2) * (1 - (float) Math.pow(0.86, a)) / 0.14F * k;
                    Vec3 p = o.add(x.scale(r0)).add(z.scale(go)).add(0.10 * Mth.sin(a * 0.13F + h1 * 9), -0.0042 * a * a * (0.6 + 0.8 * h3), 0.10 * Mth.cos(a * 0.11F + h2 * 9));
                    Vec3 t = x.yRot(h3 * 3 * u).scale(0.8).add(w.scale((h2 - 0.5) * u * 2)).add(f.scale((h1 - 0.5) * u * 2)).normalize(), y = t.cross(f).normalize();
                    float l = (0.5F + 0.9F * h3) * (0.6F + 0.4F * k), fu = a * 0.22F + h1 * 6;
                    q.clear();
                    for (int j = 0; j <= 7; j++) {
                        float v = j / 7F - 0.5F, yu = 0.30F * u + 0.03F;
                        q.add(p.add(t.scale(v * l)).add(y.scale(yu * l * Mth.sin(v * 6 + fu))).add(f.scale(yu * l * Mth.cos(v * 5 + fu * 0.8F))), (0.026F * Mth.sin(Mth.PI * Mth.clamp(j / 7F * 0.9F + 0.06F, 0, 1)) + 0.004F) * (1 - kie));
                    }
                    d.ribbon(ki[i % ki.length], q);
                }
            });
        }

        @Override
        protected void render(FxDraw d, float age) {
            float a = t + d.partial() - 1, p = d.partial();
            float yase = CoreCurve.clamp((a - 1) / (KIKU - 1)), rr = Mth.lerp((float) Math.pow(yase, 0.8), r, 0.10F + 0.06F * s);
            Vec3 o = hajime.lerp(at.add(0, rr, 0), CoreCurve.smooth(a / 4F));
            // 痩せていく毬。回りながら糸を吐く
            if (a < HAJIKE + 4) {
                tama.qo.rotationY(a * 0.9F);
                tama.q.set(tama.qo);
                tama.kaku(d, o, rr, 1, Tama.gara(r), CoreCurve.smooth((a - HAJIKE) / 4F));
                d.at(at.add(0, 0.03, 0)).floor(kage.alpha(0.5F), rr * 1.2F, rr * 1.2F);
            }
            hashira(d, a, p, o, rr);
            for (int i = 0; i < hito.size(); i++) if (hito.get(i) != null && !hito.get(i).isRemoved()) mayu(d, a, p, hito.get(i));
            kiku(d, a);
        }

        /** 毬から敵へのぼる糸の柱 */
        private void hashira(FxDraw d, float a, float p, Vec3 o, float rr) {
            float deru = CoreCurve.out(a / 5F), kie = CoreCurve.smooth((a - KIKU + 2) / 6F), h = Math.max(1.3F, takasa(a, s) + 0.6F) * deru;
            if (kie >= 1) return;
            int n = 14 + (int) (12 * s);
            for (int i = 0; i < n; i++) {
                float h1 = hash(i * 7 + seed), h2 = hash(i * 13 + seed), a0 = i * 2.39996F, haba = (0.55F + 0.75F * h1) * (0.6F + 0.4F * s), oso = 1.0F + 0.5F * h2;
                Vec3 saki = null;
                if (!hito.isEmpty()) {
                    LivingEntity e = hito.get(i % hito.size());
                    if (e != null) saki = e.getPosition(p).add(0, e.getBbHeight() * (0.15 + 0.7 * h2), 0);
                }
                m.clear();
                for (int j = 0; j <= 18; j++) {
                    float u = j / 18F, an = a0 + u * (5.2F + 2 * h2) - a * 0.62F * oso, q = Mth.lerp(CoreCurve.smooth(u * 2.2F), rr * 0.98F, haba * (1 + 0.25F * Mth.sin(u * 6 + a * 0.4F)));
                    Vec3 v = o.add(Mth.cos(an) * q, (u - 0.02) * h - 0.3 * rr * (1 - u), Mth.sin(an) * q);
                    if (saki != null) v = v.lerp(saki.add(Mth.cos(an) * 0.42, 0, Mth.sin(an) * 0.42), CoreCurve.smooth((u * deru - 0.45F) / 0.5F));
                    m.add(v, (0.026F * (1 - 0.4F * u) + 0.004F) * (1 - kie));
                }
                d.ribbon(ho[i % ho.length], m);
            }
        }

        /** 敵に巻きつく糸の束。足もとから頭へ、回るほど締まる */
        private void mayu(FxDraw d, float a, float p, LivingEntity e) {
            float maku = CoreCurve.clamp((a - KARAMU) / (KIKU - KARAMU - 4)), kie = CoreCurve.smooth((a - HAJIKE) / 5F);
            if (maku <= 0 || kie >= 1) return;
            Vec3 b = e.getPosition(p);
            float bh = e.getBbHeight() * 0.98F, br = e.getBbWidth() * 0.72F + 0.12F, mawari = a * 0.72F, tokeru = 1 + 1.6F * kie, simaru = 1 + 0.45F * (1 - CoreCurve.smooth(maku * 1.6F));
            int maki_ = 4, wari = 14;
            for (int k = 0; k < maki_; k++) {
                float s0 = k / (float) maki_;
                if (s0 >= maku) break;
                d.at(b).litFrom(b.add(1.5, 5, 1)).cloth(maki.erode(kie), wari, 1, (u, v, q) -> {
                    float z = Math.min(maku, s0 + u / maki_), an = z * maki_ * Mth.TWO_PI * 1.04F - mawari, rr = (br * (0.92F + 0.20F * Mth.sin(z * Mth.PI) + 0.03F * Mth.sin(z * 31))) * simaru * tokeru, y = Mth.lerp(z, 0.10F, bh * 0.86F) + (0.5F - v) * bh * 0.25F;
                    q.set(Mth.cos(an) * rr, y, Mth.sin(an) * rr);
                });
            }
        }

        /** 空の大輪。糸を一段ずつ、二組を互い違いに重ねてかがる */
        private void kiku(FxDraw d, float a) {
            float b = a - KIKU, kie = CoreCurve.smooth((a - HAJIKE) / 4F);
            if (b <= 0 || kie >= 1) return;
            float k = (0.4F + 0.6F * s) * (1 + 0.16F * CoreCurve.out((a - HAJIKE + 1) / 4F) - 0.05F * CoreCurve.smooth((a - HAJIKE + 4) / 3F));
            Vec3 o = sora();
            int n = 9, dan = 18;
            float haba = 0.132F * k, uchi = 0.34F * k, sida = 1.45F * k, mawari = 0.010F * b;
            for (int j = 0; j < dan; j++) for (int g = 0; g < 2; g++) {
                float run = CoreCurve.clamp((b - j * 0.42F - g * 0.25F) / 3.2F);
                if (run <= 0) continue;
                int all = n * 2, made = Mth.ceil(run * all);
                m.clear();
                for (int i = 0; i <= made; i++) {
                    float z = Math.min(i, run * all), i0 = Mth.floor(z), fr = z - i0;
                    Vec3 v = kado(o, (int) i0, g, n, uchi, sida, j * haba, mawari).lerp(kado(o, (int) i0 + 1, g, n, uchi, sida, j * haba, mawari), fr);
                    m.add(v.add(f.scale(0.012 * ((j * 2 + g + i / 2 * (g * 2 - 1)) % 5))), haba * 0.54F * (1 - kie));
                }
                d.ribbon(ki[j / 2 % 6 + g * 6], m);
            }
            // 芯の輪と、外を締める金の輪
            for (int g = 0; g < 3; g++) {
                float run = CoreCurve.clamp((b - (g == 2 ? 8 : 0)) / 3F), q = g == 0 ? 0.14F * k : g == 1 ? 0.30F * k : uchi + sida + dan * haba + 0.12F * k;
                if (run <= 0) continue;
                m.clear();
                int z = (int) (48 * run);
                for (int i = 0; i <= z; i++) {
                    float an = i / 48F * Mth.TWO_PI;
                    m.add(o.add(w.scale(Mth.cos(an) * q)).add(0, Mth.sin(an) * q, 0).add(f.scale(0.07)), (g == 2 ? 0.045F : 0.075F) * k * (1 - kie));
                }
                d.ribbon(ki[g == 1 ? 3 : 5], m);
            }
        }

        /** かがり糸の i 番目の角。偶数=内 奇数=外 */
        private Vec3 kado(Vec3 o, int i, int g, int n, float uchi, float sida, float dan, float mawari) {
            float an = (i + g) * Mth.PI / n + mawari, q = uchi + dan + (i % 2 == 0 ? 0 : sida);
            return o.add(w.scale(Mth.cos(an) * q)).add(0, Mth.sin(an) * q, 0);
        }
    }
}
