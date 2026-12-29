package dev.kiso.ninkai.client.jutsu.taijutsu;

import static dev.kiso.ninkai.client.jutsu.taijutsu.Sumi.INK;
import static dev.kiso.ninkai.client.jutsu.taijutsu.Sumi.SHU;
import static dev.kiso.ninkai.client.jutsu.taijutsu.Sumi.SHUZUMI;
import static dev.kiso.ninkai.client.jutsu.taijutsu.Sumi.UP;
import static dev.kiso.ninkai.client.jutsu.taijutsu.Sumi.USUZUMI;
import static dev.kiso.ninkai.client.jutsu.taijutsu.Sumi.WASHI;
import static dev.kiso.ninkai.jutsu.pack.taijutsu.Tentsui.HIROSA;
import static dev.kiso.ninkai.jutsu.pack.taijutsu.Tentsui.KABUSARU;
import static dev.kiso.ninkai.jutsu.pack.taijutsu.Tentsui.KIERU;
import static dev.kiso.ninkai.jutsu.pack.taijutsu.Tentsui.OTIRU;
import static dev.kiso.ninkai.jutsu.pack.taijutsu.Tentsui.OWARI;
import static dev.kiso.ninkai.jutsu.pack.taijutsu.Tentsui.TODOKU;
import static dev.kiso.ninkai.jutsu.pack.taijutsu.Tentsui.UE;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.util.NkId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 体術・天墜の見た目。
 * 題: 空は一枚の絹。踵に引っかけて、天ごと蹴り落とす。
 * 流れ: 沈む(0〜5) → 墨の柱を曳いて跳ぶ(5〜20) → 頂で踵が空に触れ、波紋といっしょに夜空の絹が現れる(20〜24) → 絹が踵に引かれて漏斗になって落ちてくる → 着弾、地の板がめくれる(0) → 遅れて空の縁がかぶさる(9) → 地面が夜空になって静まり、縁から消える(30〜46)。
 * 見せ場: 落ちてくる一人の後ろに、月も星も雲も引きずられて細く絞られていく1枚。
 */
public final class TentsuiFx {
    private static final Map<Integer, Sora> IMA = new HashMap<>();

    private TentsuiFx() {}

    public static void register() {
        FxRegistry.register("taijutsu/tentsui/kagamu", TentsuiFx::kagamu);
        FxRegistry.register("taijutsu/tentsui/tobu", TentsuiFx::tobu);
        FxRegistry.register("taijutsu/tentsui/hikkakeru", c -> {
            if (c.entity() == null) return;
            Sora s = new Sora(c, c.entity());
            IMA.put(c.entity().getId(), s);
            FxEngine.add(s);
        });
        FxRegistry.register("taijutsu/tentsui/tuku", TentsuiFx::tuku);
    }

    // ------------------------------------------------------------ 跳ぶ

    private static void kagamu(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        FxStyle o = Sumi.brush(SHUZUMI).soft(0.15F);
        c.draw(8, (d, t, age) -> {
            Vec3 p = e.getPosition(d.partial());
            float in = CoreCurve.smooth(age / 5F), gone = CoreCurve.in((age - 4) / 4F);
            for (int i = 0; i < 4; i++) {
                d.at(p.x, p.y + 0.05, p.z).rotY(-(i * 90 + age * age * 6));
                Sumi.crescent(d, o, 2.4F - 1.5F * in, 0.45F, -100, 0, Math.min(1, age / 2F), gone);
            }
        });
        c.emit("smoke_poof_b").ramp(c.dustRamp(e.position())).matte().soft(0.4F).at(e.position().add(0, 0.12, 0)).ring(1.9F, 0.3F).inward().speed(0.16F, 0.30F).orbit(12).drag(0.95F).life(7, 11).size(0.16F, 0.32F).rotation(-50, 50).burst(12);
    }

    private static void tobu(FxContext c) {
        Entity e = c.entity();
        Vec3 o = c.pos;
        FxRamp dust = c.dustRamp(o);
        boolean own = e != null && FxAnchor.firstPerson(e);
        Sumi.ring(c, 0, o.add(0, 0.3, 0), UP, 0.4F, 3.0F, 1.0F, 10, 0.9F);
        Sumi.ring(c, 2, o.add(0, 2.2, 0), UP, 0.3F, 2.1F, 2.4F, 10, 0.8F);
        Sumi.ring(c, 4, o.add(0, 5.0, 0), UP, 0.3F, 1.6F, 3.0F, 10, 0.7F);
        FxGround g = c.ground(7);
        FxStyle nami = FxStyle.tile("smoke", "noise").uvA(12, 1).uvB(7, 1).scrollA(0, -0.02F).ramp(dust).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.5F);
        c.draw(16, (d, t, age) -> {
            float k = 0.6F + 3.4F * CoreCurve.out(t);
            d.groundRing(nami.erode(0.08F + 0.92F * t).alpha(0.95F), o, k * 0.64F, k, 1.0F * (1 - t) + 0.06F, g);
        });
        FxStyle ware = FxStyle.sprite("rock_crack_2").ramp(INK).glow(0).bloom(0).lit(1).alpha(0.95F);
        float yaw = c.rand(0, 360);
        c.draw(120, (d, t, age) -> d.decal(ware.frameAt(Math.min(0.99F, age / 3F)).erode(CoreCurve.smooth((t - 0.75F) / 0.25F)), o, 2.6F, yaw, 1.8F));
        c.debris(o.add(0, 0.2, 0), UP, 0.6F, 0.45F, 12, 0.18F);
        c.emit("smoke_billow").ramp(dust).matte().soft(0.8F).at(o.add(0, 0.2, 0)).ring(0.8F, 0.5F).upward(40).speed(0.10F, 0.34F).drag(0.86F).life(20, 36).size(0.45F, 0.95F).sizeCurve(Curve.of(0, 0.4F, 0.35F, 1, 1, 1.3F)).erode(Curve.of(0, 0, 0.45F, 0.15F, 1, 1))
            .rotation(-50, 50).burst(10);
        FxScreen.shake(0.6F, 9, o, 18);
        if (e == null) return;
        // 墨の柱: 体のうしろに太い一筆、まわりに細い筆が巻く
        FxStyle fude = Sumi.brush(SHUZUMI), usu = Sumi.brush(USUZUMI);
        c.draw(24, (d, t, age) -> {
            Vec3 p = e.getPosition(d.partial()).add(0, own ? -0.6 : 0.3, 0);
            float gone = CoreCurve.smooth((age - 6) / 17F);
            Vec3 ne = o.lerp(p, 0.75F * CoreCurve.smooth((age - 4) / 16F));
            if (p.distanceToSqr(ne) < 0.4) return;
            Sumi.stroke(d, fude.erode(gone), 12, false, u -> ne.lerp(p, u), u -> 0.46F * (float) Math.pow(u, 0.7) * (u > 0.94F ? (1 - u) / 0.06F : 1), u -> (1 - u) * 0.7F);
            for (int i = 0; i < 4; i++) {
                float a0 = i * Mth.HALF_PI + age * 0.18F;
                Sumi.stroke(d, usu.erode(gone), 18, false, u -> ne.lerp(p, u).add(Mth.cos(a0 + u * 7) * 0.62F * (1 - 0.4F * u), 0, Mth.sin(a0 + u * 7) * 0.62F * (1 - 0.4F * u)), u -> 0.085F * Mth.sin(Mth.PI * Mth.clamp(u, 0.02F, 0.98F)), u -> (1 - u) * 0.6F);
            }
        });
    }

    // ------------------------------------------------------------ 空

    private static final class Sora extends FxNode {
        /** 円の布の目の細かさ */
        private static final int KOMA = 48;
        final FxContext c;
        final Entity me;
        final Vec3 ten;
        final boolean own;
        final FxStyle s = FxStyle.texture(NkId.of("textures/fx_mesh/ten/sora.png")).lit(0.45F).glow(0.22F).bloom(0.05F).soft(0).solid(true), kaze = Sumi.brush(SHUZUMI), siro = Sumi.brush(WASHI).alpha(0.8F);
        /** 着弾の時。まだなら -1 */
        float tuita = -1;
        Vec3 asi;
        Vec3 jimen;
        FxGround g;
        List<LivingEntity> shita = List.of();
        /** 着いた瞬間の、縁の高さ */
        float fuchi, hosoku;

        Sora(FxContext c, Entity me) {
            super(-1);
            this.c = c;
            this.me = me;
            own = FxAnchor.firstPerson(me);
            ten = me.position().add(0, UE + (me.getBbHeight() * 0.5), 0);
            asi = ten;
            // 踵が触れた所から波紋
            for (int i = 0; i < 3; i++) Sumi.ring(c, i * 2, ten.add(0, -0.15, 0), UP, 0.3F, 3.2F + 1.3F * i, 0, 12, 0.9F - 0.2F * i);
            c.emit("water_droplet").ramp(FxRamp.stops(0F, 0x7A5410, 0.5F, 0xF0C860, 1F, 0xFFFBE4)).at(ten).sphere(0.4F).dir(new Vec3(0, -1, 0), 80).speed(0.05F, 0.30F).gravity(0.02F).drag(0.95F).life(16, 34).size(0.03F, 0.09F).glow(0.5F).sizeCurve(Curve.SHRINK).burst(26);
        }

        void tuku(Vec3 at, FxGround g) {
            fuchi = (float) (takasa(1, hikari(1)) - at.y);
            hosoku = haba(1);
            jimen = at;
            this.g = g;
            shita = c.level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(HIROSA, 3, HIROSA), e -> e != me && e.isAlive());
            tuita = age;
        }

        /** 踵がどれだけ空を引き下げたか（ブロック） */
        private float hikari(float p) {
            return tuita >= 0 ? (float) (ten.y - jimen.y) : (float) Math.max(0, ten.y - asi(p).y);
        }

        private Vec3 asi(float p) {
            return me.getPosition(p).add(0, 0.1, 0);
        }

        /** 縁の高さ。引かれるほど、遅れてゆっくり下がる */
        private double takasa(float p, float hiku) {
            return ten.y - 0.34 * Math.max(0, hiku - 2.5);
        }

        /** 絞られて縁が寄る */
        private float haba(float p) {
            float h = hikari(p);
            return HIROSA * 1.3F * (1 - 0.34F * CoreCurve.smooth((h - 3) / 14F));
        }

        @Override
        protected void tick() {
            if (me.isRemoved() && tuita < 0 || age > 120) kill();
            if (tuita >= 0) {
                float t = age - tuita;
                if (t == KABUSARU) { // 縁が地をたたく
                    FxRamp dust = c.dustRamp(jimen);
                    c.with(jimen, UP, 1).emit("smoke_poof_b").ramp(dust).matte().soft(0.4F).at(jimen.add(0, 0.2, 0)).ring(HIROSA, 0.4F).outward().upward(24).speed(0.06F, 0.20F).drag(0.86F).life(14, 26).size(0.30F, 0.66F)
                        .sizeCurve(Curve.of(0, 0.45F, 0.35F, 1, 1, 1.25F)).erode(Curve.of(0, 0, 0.5F, 0.15F, 1, 1)).rotation(-50, 50).burst(34);
                    FxScreen.shake(0.5F, 8, jimen, 20);
                }
                if (t > KABUSARU && t < OWARI - 6 && c.random.nextInt(2) == 0) // 星が立ちのぼる
                    c.with(jimen, UP, 1).emit("water_droplet").ramp(FxRamp.stops(0F, 0xB08A3A, 0.5F, 0xFFE9A8, 1F, 0xFFFFF4)).at(jimen.add(0, 0.2, 0)).ring(HIROSA * c.rand(0.1F, 0.9F), 0.6F).upward(8).speed(0.02F, 0.06F).drag(0.98F).life(18, 34).size(0.02F, 0.06F).glow(0.8F).sizeCurve(Curve.SHRINK).burst(3);
                if (t >= OWARI) {
                    IMA.remove(me.getId(), this);
                    kill();
                }
                return;
            }
            // 降りる体の先に、押しつぶされた空気と熱
            Vec3 now = me.position(), v = now.subtract(asi);
            asi = now;
            if (age > OTIRU - TODOKU && v.length() > 0.7) {
                Vec3 f = v.normalize();
                if (age % 2 == 0) Sumi.ring(c, 0, now, f, 0.3F, 1.7F, -0.4F, 8, 0.8F);
                c.with(now, f, 1).emit("water_droplet").ramp(SHU).at(now).sphere(0.25F).dir(f.scale(-1), 30).speed(0.1F, 0.4F).drag(0.9F).streak(2.2F).life(6, 13).size(0.03F, 0.09F).glow(0.5F).sizeCurve(Curve.SHRINK).burst(7);
            }
        }

        @Override
        protected void render(FxDraw d, float age) {
            float p = d.partial();
            if (tuita < 0) {
                maku(d, age, p);
                saki(d, age, p);
            } else sizumu(d, age - tuita);
        }

        /** 引かれて漏斗になった空 */
        private void maku(FxDraw d, float age, float p) {
            Vec3 k = asi(p);
            float hiku = hikari(p), hiraki = CoreCurve.out(age / 7F), r = haba(p) * hiraki, yure = (float) takasa(p, hiku);
            double y0 = yure - ten.y, dx = k.x - ten.x, dz = k.z - ten.z, sita = k.y + (own ? -1.0 : 0.15) - ten.y;
            float hida = CoreCurve.smooth(hiku / 9F), nami = 0.30F * (1 - CoreCurve.smooth((age - 6) / 8F));
            boolean toku = hiku > UE + 0.4F;
            d.at(ten).cloth(s.erode(Math.max(0, 1 - hiraki * 1.15F)), KOMA, KOMA, (u, v, o) -> {
                float x = 2 * u - 1, z = 2 * v - 1, X = x * Mth.sqrt(1 - z * z * 0.5F), Z = z * Mth.sqrt(1 - x * x * 0.5F), q = Math.min(1, Mth.sqrt(X * X + Z * Z)), a = (float) Mth.atan2(Z, X);
                // 真ん中ほど急に落ちる。縁はほとんど動かない
                float g = 1 - (float) (Math.log(1 + 26 * q) / 3.2958F), y;
                y = toku ? (float) Mth.lerp(g, y0, sita) : (float) (y0 - g * Math.max(0, hiku - UE));
                float f = hida * Mth.sin(a * 13 + 2.6F * q) * (0.35F + 0.65F * Mth.sin(a * 5 + 1)) * q * (1.25F - q) * 0.55F;
                float rr = r * q * (1 + 0.12F * f) * (toku ? 1 - 0.35F * g : 1);
                y += f * 1.6F * (1 - g) + nami * Mth.sin(q * 15 - age * 1.5F) * (1 - 0.6F * q) + 0.22F * q * q * Mth.sin(a * 4 + age * 0.35F) * hiraki;
                float c0 = q < 1.0E-4F ? 0 : X / q, s0 = q < 1.0E-4F ? 0 : Z / q;
                o.set((float) (dx * g) + c0 * rr, y, (float) (dz * g) + s0 * rr);
            });
        }

        /** 蹴り足の先: 押しのけられた空気の鏃と、朱に灼けた踵 */
        private void saki(FxDraw d, float age, float p) {
            float t = age - (OTIRU - TODOKU);
            if (t < 0) return;
            Vec3 now = me.getPosition(p), v = me.position().subtract(me.xo, me.yo, me.zo);
            if (v.lengthSqr() < 0.3) return;
            Vec3 f = v.normalize(), y = Math.abs(f.y) > 0.98 ? new Vec3(1, 0, 0) : UP.cross(f).normalize(), x = f.cross(y);
            float k = CoreCurve.out(t / 4F);
            Vec3 at = now.add(f.scale(own ? 0.9 : 0.35));
            for (int i = 0; i < 9; i++) {
                float a = i * Mth.TWO_PI / 9 + age * 0.35F, hh = (i % 3) * 0.12F;
                Vec3 e = x.scale(Mth.cos(a)).add(y.scale(Mth.sin(a)));
                Sumi.stroke(d, (i % 3 == 2 ? siro : kaze).erode(1 - k), 8, false, u -> at.add(f.scale(0.3 - u * u * (2.2 + 4 * hh))).add(e.scale((0.10 + 0.95 * Math.sqrt(u)) * (1 + hh))), u -> 0.17F * k * (1 - u * 0.7F), u -> u * u * 0.8F);
            }
            FxStyle hi = FxStyle.sprite("blast_flash").ramp(SHU).glow(0.35F).bloom(0.35F).soft(0).bias(0.5F);
            d.billboard(hi.frameAt(0.30F + 0.10F * Mth.sin(age * 2.4F)), at, (own ? 0.4F : 0.75F) * k, age * 40);
            d.light(at, 6, 0xFF7038, 0.7F * k);
        }

        /** 落ちて、かぶさって、地面の夜空になる */
        private void sizumu(FxDraw d, float t) {
            float kie = CoreCurve.smooth((t - KIERU) / (OWARI - KIERU));
            double jy = jimen.y;
            float dx0 = (float) (jimen.x - ten.x), dz0 = (float) (jimen.z - ten.z);
            // 漏斗 → 朝顔 → 皿 → 平ら。縁は t=KABUSARU で地をたたき、いちど浮いて落ち着く
            float mazu = CoreCurve.smooth(t / 3.2F), oti = CoreCurve.clamp(t / KABUSARU), fuchiY = fuchi * (1 - oti * oti * (0.55F + 0.45F * oti)), hiro = CoreCurve.smooth(t / KABUSARU), yori = CoreCurve.smooth(t / 5F);
            float ato = Math.max(0, t - KABUSARU), hazumi = 0.7F * Mth.sin(Mth.clamp(ato / 6F, 0, 1) * Mth.PI) * (1 - ato / 12F), nokori = 1 - CoreCurve.smooth((t - 2) / (KABUSARU + 1F));
            d.at(ten.x, jy, ten.z).cloth(s, KOMA, KOMA, (u, v, o) -> {
                float x = 2 * u - 1, z = 2 * v - 1, X = x * Mth.sqrt(1 - z * z * 0.5F), Z = z * Mth.sqrt(1 - x * x * 0.5F), q = Math.min(1, Mth.sqrt(X * X + Z * Z)), a = (float) Mth.atan2(Z, X);
                float g0 = 1 - (float) (Math.log(1 + 26 * q) / 3.2958F), c0 = q < 1.0E-4F ? 0 : X / q, s0 = q < 1.0E-4F ? 0 : Z / q;
                float rr = Mth.lerp(hiro, hosoku * q * (1 - 0.35F * g0 * (1 - mazu)), HIROSA * q), sx = Mth.lerp(yori, dx0 * g0, dx0), sz = Mth.lerp(yori, dz0 * g0, dz0), px = sx + c0 * rr, pz = sz + s0 * rr;
                float hida = nokori * Mth.sin(a * 13 + 2.6F * q) * (0.35F + 0.65F * Mth.sin(a * 5 + 1)) * q * (1.25F - q) * 0.9F;
                float hamon = 0.09F * Mth.sin(q * 20 - t * 0.55F) * (1 - CoreCurve.smooth((t - 12) / 20F)) * CoreCurve.smooth(ato / 4F);
                float ji = (float) (g.height(ten.x + px, ten.z + pz) - jy) + 0.07F + kobu(q * HIROSA, a) * CoreCurve.smooth(t / 5F) + hito(ten.x + px, ten.z + pz) * CoreCurve.smooth((t - 4) / 5F);
                float ue = fuchiY * Mth.lerp(mazu, 1 - g0, (float) Math.pow(q, 1.9)) + hida + hazumi * q * q;
                o.set(px, ji + Math.max(0, ue) + Math.max(-0.04F, hamon), pz);
                o.erode = CoreCurve.clamp(kie * 1.9F - 0.9F * (1 - q));
            });
        }

        /** 下敷きになった者の形に、布がふくらむ */
        private float hito(double x, double z) {
            float y = 0;
            for (Entity e : shita) {
                double ex = e.getX() - x, ez = e.getZ() - z, l = (ex * ex + ez * ez) / (1.15 + e.getBbWidth() * 0.5);
                if (l < 4) y = Math.max(y, Math.min(1.1F, 0.42F + 0.16F * e.getBbHeight()) * (float) Math.exp(-l * l * 0.9));
            }
            return y;
        }
    }

    /** めくれた地の板に、布がかかる分のふくらみ */
    private static float kobu(float r, float a) {
        float k = 1 - CoreCurve.clamp((Math.abs(r - 3.75F) - 0.55F) / 1.35F);
        return 1.45F * CoreCurve.smooth(k) * (0.88F + 0.12F * Mth.sin(a * 13));
    }

    // ------------------------------------------------------------ 着弾

    private static void tuku(FxContext c) {
        Vec3 o = c.pos;
        FxGround g = c.ground(13);
        Sora sora = c.entity() == null ? null : IMA.get(c.entity().getId());
        if (sora != null && sora.alive()) sora.tuku(o, g);
        boolean own = c.entity() != null && FxAnchor.firstPerson(c.entity());
        FxRamp dust = c.dustRamp(o);
        Sumi.flash(c, o.add(0, 0.7, 0), UP, own ? 0.9F : 1.7F, true);
        for (int i = 0; i < 3; i++) Sumi.ring(c, i * 2, o.add(0, 0.4 + 0.3 * i, 0), UP, 0.4F, 5.4F - 1.1F * i, 0.6F + 0.8F * i, 13, 0.95F - 0.2F * i);
        // 同心円の衝撃波を三つ
        FxStyle nami = FxStyle.tile("smoke", "noise").uvA(12, 1).uvB(7, 1).scrollA(0, -0.02F).ramp(dust).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.5F);
        for (int i = 0; i < 3; i++) {
            float saki = 9.5F - 2.2F * i, take = 1.7F - 0.45F * i;
            c.draw(i * 3, 20, (d, t, age) -> {
                float k = 0.8F + saki * CoreCurve.out(t);
                d.groundRing(nami.erode(0.08F + 0.92F * t).alpha(0.95F), o, k * 0.74F, k, take * (1 - t) + 0.06F, g);
            });
        }
        FxStyle w1 = ware(2), w2 = ware(3), w3 = ware(1);
        float yaw = c.rand(0, 360);
        c.draw(170, (d, t, age) -> {
            float gone = CoreCurve.smooth((t - 0.75F) / 0.25F), k = Math.min(1, 0.55F + age / 3F);
            d.decal(w1.frameAt(Math.min(0.99F, age / 3F)).erode(gone), o, 6.2F * k, yaw, 3.4F);
            d.decal(w2.frameAt(Math.min(0.99F, age / 4F)).erode(gone), o, 4.4F * k, yaw + 70, 3.4F);
            d.decal(w3.frameAt(Math.min(0.99F, age / 5F)).erode(gone), o, 3.0F * k, yaw + 160, 3.4F);
        });
        // めくれ上がる地の板
        FxModel ita = new FxModel("jutsu/iwaita");
        FxStyle tuti = ita.skin(dust).lit(1).glow(0).bloom(0).soft(0).heat(1.0F);
        int n = 13;
        float[] a = new float[n], r = new float[n], s = new float[n], nome = new float[n];
        for (int i = 0; i < n; i++) {
            a[i] = (i + c.rand(-0.25F, 0.25F)) * Mth.TWO_PI / n;
            r[i] = 3.0F + c.rand(-0.35F, 0.5F);
            s[i] = c.rand(0.66F, 0.98F);
            nome[i] = c.rand(26, 50);
        }
        c.draw(88, (d, t, age) -> {
            float sizu = CoreCurve.smooth((age - 72) / 16F);
            for (int i = 0; i < n; i++) {
                float deru = CoreCurve.back((age - 0.4F * (i % 3)) / 3.4F);
                if (deru <= 0) continue;
                double x = o.x + Mth.cos(a[i]) * r[i], z = o.z + Mth.sin(a[i]) * r[i];
                d.at(x, g.height(x, z) - 0.25 - 1.7 * sizu - 1.0 * (1 - Math.min(1, deru)), z).rotY(90 - a[i] * Mth.RAD_TO_DEG).rotX(nome[i] * deru);
                ita.draw(d, s[i], tuti);
            }
        });
        c.debris(o.add(0, 0.3, 0), UP, 1.1F, 0.62F, 34, 0.24F);
        c.emit("rock_pebble").ramp(dust).matte().at(o.add(0, 0.2, 0)).ring(1.6F, 0.6F).upward(40).speed(0.25F, 0.75F).gravity(0.045F).drag(0.98F).bounce(0.4F).life(22, 44).size(0.05F, 0.14F).playSpeed().randomStart().burst(30);
        c.emit("smoke_billow").ramp(dust).matte().soft(0.8F).at(o.add(0, 0.3, 0)).ring(2.6F, 0.6F).outward().upward(38).speed(0.12F, 0.44F).drag(0.86F).life(20, 36).size(0.55F, 1.1F).sizeCurve(Curve.of(0, 0.4F, 0.35F, 1, 1, 1.3F)).erode(Curve.of(0, 0, 0.45F, 0.15F, 1, 1))
            .rotation(-50, 50).burst(16);
        c.draw(9, (d, t, age) -> d.warpRing(o.add(0, 0.7, 0), 9, t, 0.2F, 1.2F * (1 - t)));
        FxScreen.shake(1.1F, 16, o, 30);
        if (FxScreen.near(o, 16) > 0.45F) FxScreen.impact(1, false);
    }

    private static FxStyle ware(int n) {
        return FxStyle.sprite("rock_crack_" + n).ramp(INK).glow(0).bloom(0).lit(1).alpha(0.94F);
    }
}
