package dev.kiso.ninkai.client.yasha.nana;

import dev.kiso.ninkai.client.combat.melee.MeleeCut;
import dev.kiso.ninkai.client.combat.melee.MeleeTrails;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.nana.Mumei;
import dev.kiso.ninkai.entity.yasha.nana.Nana;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 名無の体と水のまわりの絵: 見取る・知らない・面・身替わり・苦無・水切り。人が持つ忍刀「名無し」の太刀筋と、水面渡りも */
final class NanaFx {
    private static final Vec3 UP = Mizu.UP;

    private NanaFx() {}

    static void register() {
        FxRegistry.register("yasha/nana/kieru", NanaFx::kieru);
        FxRegistry.register("yasha/nana/shiranu", NanaFx::shiranu);
        FxRegistry.register("yasha/nana/saki", c -> {
            NanaButai b = NanaButai.of(c);
            if (b != null) b.sakidatsu("nana_" + Nana.UCHI[Mth.clamp(Math.round(c.param(1, 0)), 0, Nana.UCHI.length - 1)], Math.round(c.param(0, 10)), 4);
        });
        FxRegistry.register("yasha/nana/wareru", NanaFx::wareru);
        FxRegistry.register("yasha/nana/kagamini", NanaFx::kagamini);
        FxRegistry.register("yasha/nana/kaesu_rei", NanaFx::kaesuRei);
        FxRegistry.register("yasha/nana/utsuru_uchi", NanaFx::utsuruUchi);
        FxRegistry.register("yasha/nana/suu", NanaFx::suu);
        FxRegistry.register("yasha/nana/men", NanaFx::men);
        FxRegistry.register("yasha/nana/shizumu", NanaFx::shizumu);
        FxRegistry.register("yasha/nana/tokeru", NanaFx::tokeru);
        FxRegistry.register("yasha/nana/deru", NanaFx::deru);
        FxRegistry.register("yasha/nana/kunai", NanaFx::kunai);
        FxRegistry.register("yasha/nana/mizukiri", NanaFx::mizukiri);
        FxRegistry.register("yasha/nana/mumei_hiraku", NanaFx::mumeiHiraku);
        FxRegistry.register("yasha/nana/mumei", NanaFx::mumei);
    }

    // ------------------------------------------------------------ 動きの合図

    /** 動きに付けた合図（{@code nana:…@骨}） */
    static void event(@Nullable Entity e, Vec3 pos, String arg) {
        if (!(e instanceof LivingEntity w)) return;
        FxContext c = Mizu.of(e, e.position(), Vec3.directionFromRotation(0, w.yBodyRot));
        boolean mizu = Suikyou.aru() && pos.distanceToSqr(Suikyou.home) < 1600;
        if (mizu && pos.y - Suikyou.men() > 0.6) return;
        switch (arg) {
            case "hamon" -> {
                if (mizu) {
                    Suikyou.wa(pos, 0.55F);
                    Mizu.shizuku(c, Mizu.men(pos), 0.08F, UP, 40, 0.03F, 0.10F).burst(3);
                } else if (e.onGround()) tsuchi(c, pos, 0.4F);
            }
            case "shibuki" -> {
                if (mizu) Mizu.shibuki(c, pos, 0.55F);
                else if (e.onGround()) tsuchi(c, pos, 0.8F);
            }
            case "otoshi" -> {
                if (mizu) Mizu.shibuki(c, pos, 0.95F);
                else if (e.onGround()) tsuchi(c, pos, 1.1F);
                NanaButai b = NanaButai.of(c);
                if (b != null) b.yure(0.22F, 5, pos);
            }
            default -> { }
        }
    }

    /** 水の無い所では、足元の土。そこに星の粒がまじる */
    private static void tsuchi(FxContext c, Vec3 p, float k) {
        c.emit("dust_kick").ramp(c.dustRamp(p)).matte().at(p.add(0, 0.1, 0)).ring(0.2F * k, 0.3F).outward().lift(0.02F).speed(0.03F, 0.10F * k).drag(0.86F).life(8, 18).size(0.2F * k, 0.45F * k).playSpeed().burst(Math.round(6 * k));
        Mizu.tsubu(c, Mizu.HOSHI, p.add(0, 0.15, 0), 0.15F, 0.02F, 0.08F).burst(Math.round(4 * k));
    }

    // ------------------------------------------------------------ 習い

    /** 習いの字。i は {@code Narai} の番号 */
    static FxStyle ji(int i, float alpha) {
        return FxStyle.texture(Hoshizora.E).window(i * 64 / 512F, 64 / 256F, (i + 1) * 64 / 512F, 128 / 256F).tint(Mizu.rgb(i)).glow(1).bloom(0.55F).lit(0).soft(0).alpha(alpha);
    }

    /** 見取られた。人の体から、その習いの光が抜けて、名無の面へ吸われる */
    private static void kieru(FxContext c) {
        Entity e = c.entity(), to = c.targetEntity();
        int i = Math.round(c.param(0, 0));
        if (e == null || to == null) return;
        FxRamp r = Mizu.narai(i);
        Vec3 o = to.position().add(0, 1.25, 0), h = o.add(0, 1.35, 0);
        boolean yobu = to == net.minecraft.client.Minecraft.getInstance().player;
        c.draw(46, (d, t, a) -> {
            float in = Mizu.out(a / 7), go = Mizu.sm((a - 18) / 16), gone = Mizu.u((a - 30) / 10);
            Vec3 m = Mizu.hone(e, "eyes", d.partial()), at = to.getPosition(d.partial()).add(0, 2.6, 0).lerp(m, go).add(0, 0.9 * Mth.sin(go * Mth.PI), 0);
            float s = (0.62F + 0.35F * (1 - in)) * (1 - 0.82F * go);
            d.billboard(ji(i, in * (1 - gone)).erode(0.02F + 0.35F * go), at, s, 0);
            d.billboard(FxStyle.ring(0.80F, 0.05F).ramp(r).glow(1).bloom(0.6F).alpha(0.8F * in * (1 - gone)).soft(0), at, s * 1.8F, 0);
            d.billboard(Mizu.ten(r, 0.45F * in * (1 - gone)), at, s * 2.3F, 0);
            if (go > 0 && gone < 1) d.beam(Mizu.obi(r, 0.8F * (1 - gone)), to.getPosition(d.partial()).add(0, 2.6, 0).lerp(m, Math.max(0, go - 0.35F)), at, 0.10F);
        });
        // 光が抜けた所から、輪がひとつ
        c.emit(FxStyle.spark().ramp(r)).glow(1).bloom(0.8F).at(o).sphere(0.45F).upward(30).speed(0.03F, 0.12F).drag(0.92F).life(16, 34).size(0.014F, 0.04F).burst(26);
        c.after(32, () -> {
            Vec3 m = Mizu.hone(e, "eyes", 1);
            c.draw(9, (d, t, a) -> d.billboard(Mizu.hoshi(r, 1 - t), m, 1.3F * (1 - 0.5F * t), 0));
        });
        if (yobu) FxScreen.vignette(FxRamp.mix(Mizu.rgb(i), 0x060A1C, 0.55F), 0.42F, 8, 26);
    }

    /** 知らない、と立ち尽くす。まわりの水が、しんと鳴って澄む */
    private static void shiranu(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        int i = Math.round(c.param(0, -1));
        FxRamp r = Mizu.narai(i);
        Vec3 g = Mizu.men(e.position());
        Suikyou.wa(e.position(), 2.4F, 0.48F, 54);
        Suikyou.wa(e.position(), 1.4F, 0.30F, 54);
        c.draw(26, (d, t, a) -> {
            float q = Mizu.out(t);
            Mizu.wa(d, g, 0.6F + 7.5F * q, 0.10F + 0.35F * q, Mizu.ha(r).uvA(8, 1).heat(1.2F).alpha((1 - t) * 0.9F).erode(0.1F + 0.8F * t));
            d.at(g).wave(Mizu.maku(r, 0.35F + 0.6F * t, 0.7F * (1 - t)).uvA(8, 1), 0.6F + 4.5F * q, 0.6F, 1.1F * Mth.sin(t * 2.8F));
        });
        // 頭の上に、解けた北斗
        c.draw(74, (d, t, a) -> {
            Vec3 o = e.getPosition(d.partial()).add(0, 2.75, 0);
            float al = Mizu.u(a / 8) * Mizu.u((74 - a) / 12);
            for (int k = 0; k < 7; k++) {
                float w = (a * 4.4F + k * 360F / 7) * Mth.DEG_TO_RAD, ry = 0.13F * Mth.sin(a * 0.12F + k * 1.7F);
                Vec3 p = o.add(Mth.cos(w) * 0.62, ry, Mth.sin(w) * 0.62);
                d.billboard(Mizu.hoshi(Mizu.narai(k), 0.95F * al), p, 0.24F + 0.05F * Mth.sin(a * 0.3F + k), 0);
            }
        });
        Mizu.tsubu(c, r, e.position().add(0, 1.2, 0), 0.7F, 0.03F, 0.16F).burst(40);
        NanaButai b = NanaButai.of(c);
        if (b != null) b.yure(0.3F, 6, e.position());
        if (c.targetEntity() == net.minecraft.client.Minecraft.getInstance().player) FxScreen.flash(FxRamp.mix(Mizu.rgb(i), 0xFFFFFF, 0.5F), 0.22F, 6);
    }

    // ------------------------------------------------------------ 最後の、鏡

    /** 面に罅が入る */
    private static void wareru(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        Vec3 m = Mizu.hone(e, "eyes", 1), f = Vec3.directionFromRotation(0, e.getYRot());
        c.draw(10, (d, t, a) -> {
            d.billboard(Mizu.hoshi(Mizu.SHIRO, 1 - t), m.add(f.scale(0.1)), 1.7F * (1 - 0.4F * t), 12);
            d.at(m.add(f.scale(0.12))).face(f).rotX(90).ring(Mizu.obi(Mizu.SHIRO, 1 - t), 0.2F + 1.3F * Mizu.out(t), 0.28F + 1.4F * Mizu.out(t));
        });
        c.emit("rock_chip_1").ramp(Mizu.SHIRO).glow(0.2F).lit(0.8F).at(m).sphere(0.12F).dir(f, 70).speed(0.05F, 0.16F).gravity(0.03F).drag(0.97F).tumble().spin(-20, 20).life(16, 30).size(0.02F, 0.06F).burst(14);
        Suikyou.wa(e.position(), 1.8F, 0.34F, 60);
        NanaButai b = NanaButai.of(c);
        if (b != null) b.yure(0.4F, 8, m);
    }

    /** 二人の真ん中に、見えない鏡の縁が立つ */
    private static void kagamini(FxContext c) {
        Vec3 g = Mizu.men(c.pos), f = c.dir;
        Suikyou.wa(c.pos, 1.0F, 0.22F, 70);
        c.draw(60, (d, t, a) -> {
            float h = Mizu.out(a / 16), al = Mizu.u(a / 10) * Mizu.u((60 - a) / 24);
            // 楕円の細い光の縁
            FxPath p = new FxPath();
            Vec3 m = Mizu.migi(f);
            for (int i = 0; i <= 40; i++) {
                float q = i / 40F * Mth.TWO_PI;
                Vec3 v = g.add(m.scale(Mth.sin(q) * 1.05)).add(0, 1.35 * h + Mth.cos(q) * 1.35 * h, 0);
                p.add(v.x, v.y, v.z, 0.035F, 0.4F + 0.6F * Math.abs(Mth.sin(q * 0.5F + a * 0.05F)));
            }
            d.ribbon(Mizu.obi(Mizu.HOSHI, 0.8F * al), p);
            Mizu.kawa(d, g.subtract(m.scale(3.4 * h)), g.add(m.scale(3.4 * h)), 0.05F, Mizu.obi(Mizu.HOSHI, 0.8F * al));
        });
    }

    /** 礼を返す。二つの輪が、真ん中で重なる */
    private static void kaesuRei(FxContext c) {
        Entity e = c.entity(), to = c.targetEntity();
        if (e == null) return;
        Suikyou.wa(e.position(), 1.3F, 0.16F, 70);
        if (to != null) Suikyou.wa(to.position(), 1.3F, 0.16F, 70);
        for (Entity x : new Entity[] {e, to}) {
            if (x == null) continue;
            Vec3 g = Mizu.men(x.position());
            c.draw(44, (d, t, a) -> Mizu.wa(d, g, 0.4F + 2.6F * Mizu.out(t), 0.04F, Mizu.obi(Mizu.HOSHI, 0.8F * (1 - t))));
        }
    }

    /** 打てば、同じ打ちが返る。どちらにも届かない */
    private static void utsuruUchi(FxContext c) {
        Entity e = c.entity(), to = c.targetEntity();
        if (e == null || to == null) return;
        Vec3 a0 = e.position().add(0, 1.3, 0), b0 = to.position().add(0, 1.3, 0), m = a0.lerp(b0, 0.5), f = b0.subtract(a0).normalize(), r = Mizu.migi(f);
        c.draw(12, (d, t, a) -> {
            for (int s = -1; s <= 1; s += 2) Mizu.mikazuki(d, Mizu.ha(Mizu.HOSHI).heat(1.3F).alpha(1 - t).erode(0.05F + 0.9F * t), m.subtract(f.scale(0.9 * s)), f.scale(s), r.scale(s).add(0, 0.4 * s, 0).normalize(), 0.95F, 0.26F, -70, 70);
            d.billboard(Mizu.hoshi(Mizu.HOSHI, 1 - t), m, 1.5F * (1 - 0.4F * t), 0);
            d.at(m).face(f).rotX(90).ring(Mizu.obi(Mizu.HOSHI, 0.8F * (1 - t)), 1.6F * Mizu.out(t), 0.1F + 1.65F * Mizu.out(t));
        });
        Mizu.hibana(c, Mizu.HOSHI, m, UP, 0.8F, 18);
        Suikyou.wa(m, 0.9F);
    }

    /** 見取った術を、水が吸う */
    private static void suu(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        Vec3 o = e.position().add(0, 1.1, 0), g = Mizu.men(e.position());
        FxRamp r = Mizu.narai(4);
        c.draw(16, (d, t, a) -> {
            for (int i = 0; i < 3; i++) {
                float u = Mth.frac(t * 1.2F + i / 3F);
                Mizu.wa(d, g, 2.6F * (1 - u) + 0.2F, 0.05F, Mizu.obi(r, 0.8F * u * (1 - t)));
            }
        });
        c.emit(FxStyle.spark().ramp(r)).glow(1).bloom(0.7F).at(o).sphere(1.1F, 0.4F).inward().speed(0.02F, 0.08F).attract(() -> g, 0.06F, 0.2F).life(10, 20).size(0.016F, 0.04F).streak(1.6F).burst(24);
        Suikyou.wa(e.position(), 0.7F);
    }

    /** 面が、水に落ちて浮かぶ。輪がひとつ、いつまでも広がる */
    private static void men(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        Vec3 f = Vec3.directionFromRotation(0, e.getYRot()), h = Mizu.hone(e, "hand_r", 1), g = Mizu.men(e.position().add(f.scale(0.72)).add(Mizu.migi(f).scale(0.05)));
        int ochi = 11;
        float yaw = (float) (Mth.atan2(f.x, f.z) * Mth.RAD_TO_DEG);
        c.draw(300, (d, t, a) -> {
            float u = Mizu.u(a / ochi), uku = a > ochi ? 0.012F * Mth.sin((a - ochi) * 0.09F) : 0;
            Vec3 p = a < ochi ? h.lerp(g, u).add(0, -0.5 * u * u + 0.5 * u, 0) : g.add(f.scale(0.0015 * (a - ochi))).add(0, 0.05 + uku, 0);
            float al = Mizu.u((300 - a) / 40);
            d.at(p).rotY(yaw + (1 - u) * 40).rotX(-90 * u + 3 * Mth.sin(a * 0.07F)).scale(1 / 16F);
            omote(d, al);
        });
        c.after(ochi, () -> {
            Mizu.shibuki(c, g, 0.5F);
            for (int i = 0; i < 4; i++) c.after(1 + i * 12, () -> Suikyou.wa(g, 0.8F, 0.14F, 80));
        });
        Hikari.oku(300, (q, a, t) -> q.ten(g, 0.5F, 0xDCE4F4, 0.30F * Mizu.u((a - ochi) / 10) * Mizu.u((300 - a) / 40)));
    }

    /** 白い面。局所の XY に、表を +Z へ向けて置く（1=1px） */
    private static void omote(FxDraw d, float al) {
        FxStyle s = FxStyle.tile("noise").ramp(FxRamp.stops(0F, 0x8892AC, 0.5F, 0xD8DEEA, 1F, 0xF6F8FC)).heat(1.1F).glow(0.10F).bloom(0).lit(0.85F).uvA(1, 1).calm(0.85F).alpha(al).soft(0).solid(al > 0.98F);
        d.cloth(s, 6, 8, (u, v, q) -> {
            float x = (u - 0.5F) * 2, y = (v - 0.5F) * 2, w = 1 - 0.34F * Math.max(0, -y) * Math.max(0, -y) - 0.16F * Math.max(0, y) * Math.max(0, y);
            q.set(x * 4.2F * w, y * 4.6F, 1.5F * (1 - x * x * 0.8F) * (1 - 0.35F * y * y));
        });
    }

    /** 水へ沈む。別れ（params 1）では、星になって昇る前触れに、ほどけて溶ける */
    private static void shizumu(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        Vec3 at = e.position(), g = Mizu.men(at);
        boolean wakare = c.param(0, 0) > 0;
        int n = wakare ? 40 : 18;
        c.draw(n, (d, t, a) -> {
            for (int i = 0; i < 3; i++) {
                float u = Mth.frac(t * 2 + i / 3F);
                Mizu.wa(d, g, 0.3F + 1.6F * u, 0.05F, Mizu.obi(Mizu.HOSHI, 0.8F * (1 - u) * Mizu.u((1 - t) * 4)));
            }
            d.at(g).floor(Mizu.ten(Mizu.HOSHI, 0.45F * Mth.sin(t * Mth.PI)), 1.1F, 1.1F);
        });
        for (int i = 0; i < n / 7; i++) c.after(1 + 7 * i, () -> Suikyou.wa(at, 0.7F));
        c.emit(FxStyle.spark().ramp(Mizu.HOSHI)).glow(1).bloom(0.8F).body(e).upward(wakare ? 12 : 60).speed(0.01F, wakare ? 0.09F : 0.05F).gravity(wakare ? -0.0016F : 0.002F).turbulence(0.004F, 0.5F).life(24, 54).size(0.014F, 0.042F).alpha(Curve.BELL).rate(wakare ? 5 : 3, n);
    }

    // ------------------------------------------------------------ 水の身替わり

    /** 体が水になって、崩れ落ちる */
    private static void tokeru(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        Vec3 at = e.position(), g = Mizu.men(at);
        c.ghost(e, FxContext.ghostStyle(Mizu.HOSHI, 0.7F).alpha(0.9F), 9);
        c.draw(16, (d, t, a) -> {
            float h = 1.95F * (1 - t * t), q = Mizu.u((t - 0.25F) / 0.75F);
            for (int i = 0; i < 2; i++) d.at(g).rotY(a * (i == 0 ? 9 : -7) + i * 50).cylinder(Mizu.maku(Mizu.HOSHI, 0.22F + 0.75F * q, 0.9F * (1 - q)).scrollA(0, 0.09F).uvA(3, 1.5F), 0.42F + 0.9F * t * t - 0.08F * i, 0.36F + 0.10F * t - 0.06F * i, h);
        });
        Mizu.shizuku(c, at.add(0, 1.0, 0), 0.45F, UP, 85, 0.02F, 0.12F).burst(46);
        c.after(6, () -> Mizu.shibuki(c, at, 0.9F));
    }

    /** 背の水が盛り上がり、人の形になる */
    private static void deru(FxContext c) {
        int n = Math.max(2, Math.round(c.param(0, 9)));
        Vec3 g = Mizu.men(c.pos);
        // 前触れ: 水の中に、逆さの名無が先に立つ
        Hitokage h = Hitokage.tateru(Hitokage.NANASHI, c.pos, c.targetEntity() == null ? 0 : Hitokage.muki(c.pos, c.targetEntity().position()), false, true).tatsu("nana_kamae").koi(1, 0.34F);
        h.owari(n + 1);
        c.draw(n + 10, (d, t, a) -> {
            float u = Mizu.u(a / n), gone = Mizu.u((a - n) / 10);
            if (gone <= 0) for (int i = 0; i < 2; i++) {
                float q = Mth.frac(u * 1.5F + i * 0.5F);
                Mizu.wa(d, g, 1.5F * (1 - q) + 0.15F, 0.05F, Mizu.obi(Mizu.SHU, 0.9F * q));
            }
            d.at(g).rotY(a * 8).cylinder(Mizu.maku(Mizu.HOSHI, 0.25F + 0.73F * gone, 0.85F * (1 - gone)).uvA(3, 1.4F), 0.55F + 0.35F * gone, 0.18F + 0.45F * gone, 0.15F + 1.9F * u * u * (1 - 0.4F * gone));
        });
        c.after(n, () -> {
            Mizu.shibuki(c, c.pos, 0.85F);
            Mizu.sound(c, c.pos, "deru", 0.9F, 1);
        });
    }

    // ------------------------------------------------------------ 遠間の手

    /** 苦無。水に映った苦無の方が、少し先を飛ぶ */
    private static void kunai(FxContext c) {
        float v = c.param(0, 1.7F), saki = c.param(1, 20);
        Vec3 a0 = c.pos, f = c.dir;
        int n = Mth.ceil(saki / v);
        FxRamp r = Mizu.HOSHI;
        c.draw(n + 4, (d, t, a) -> {
            float q = Math.min(saki, a * v), gone = Mizu.u((a - n) / 4);
            Vec3 p = a0.add(f.scale(q));
            yaiba(d, p, f, a * 30, 1 - gone);
            d.beam(Mizu.obi(r, 0.9F * (1 - gone)).edge(0.45F, 0.42F), p.subtract(f.scale(Math.min(q, 2.6F))), p, 0.06F);
        });
        Hikari.oku(n + 2, (h, a, t) -> {
            float q = Math.min(saki, (a + 2) * v);
            Vec3 p = a0.add(f.scale(q));
            h.suji(p.subtract(f.scale(Math.min(q, 4))), p, 0.12F, 0xD8E6FF, 1);
            h.ten(p, 0.42F, 0xFFFFFF, 1);
        });
        for (int i = 1; i < n; i += 2) {
            Vec3 p = a0.add(f.scale(i * v));
            c.after(i, () -> Suikyou.wa(p, 0.22F));
        }
        Mizu.hibana(c, r, a0, f, 0.5F, 7);
    }

    /** 星の光を研いだ、菱の苦無 */
    private static void yaiba(FxDraw d, Vec3 p, Vec3 f, float mawaru, float k) {
        FxStyle s = FxStyle.tile("noise").ramp(Mizu.HOSHI).heat(1.35F).glow(0.75F).bloom(0.5F).lit(0.3F).calm(0.6F).soft(0).alpha(k);
        d.at(p).face(f).rotZ(mawaru).push().rotX(90).spike(s, 0.055F, 0.40F, 4, 0, 0).pop();
        d.push().rotX(-90).spike(s, 0.055F, 0.14F, 4, 0, 0).pop();
        d.move(0, 0, -0.30).rotX(0).ring(Mizu.obi(Mizu.HOSHI, k), 0.035F, 0.055F);
    }

    /** 水の三日月。跳ねるたびに輪を残し、低く、低く、来る */
    private static void mizukiri(FxContext c) {
        float v = c.param(0, 0.95F), saki = c.param(1, 21), hane = c.param(2, 4.2F);
        Vec3 g = Mizu.men(c.pos), f = c.dir, m = Mizu.migi(f);
        int n = Mth.ceil(saki / v);
        c.draw(n + 6, (d, t, a) -> {
            float q = Math.min(saki, a * v), gone = Mizu.u((a - n) / 6), y = 0.35F + 0.75F * Math.abs(Mth.sin(q / hane * Mth.PI)), in = Mizu.u(a / 3);
            Vec3 o = g.add(f.scale(q)).add(0, y, 0);
            float kata = (Mth.floor(q / hane) % 2 == 0 ? 1 : -1) * 0.18F;
            Vec3 up = m.add(0, kata, 0).normalize();
            Mizu.mikazuki(d, Mizu.maku(Mizu.HOSHI, 0.10F + 0.85F * gone, in * (1 - gone)).uvA(3, 1).glow(0.8F), o.subtract(f.scale(1.1)), f, up, 1.35F, 0.46F, -78, 78);
            Mizu.mikazuki(d, Mizu.obi(Mizu.HOSHI, in * (1 - gone)).heat(1.6F), o.subtract(f.scale(1.1)), f, up, 1.50F, 0.10F, -72, 72);
            // 次に水を打つ所
            float tsugi = (Mth.floor(q / hane) + 1) * hane, u = Mth.frac(q / hane);
            if (tsugi < saki && gone <= 0) Mizu.wa(d, g.add(f.scale(tsugi)), 1.3F * (1.25F - 0.35F * u), 0.05F, Mizu.obi(Mizu.SHU, 0.85F * u));
        });
        Hikari.oku(n + 3, (h, a, t) -> {
            float q = Math.min(saki, a * v), y = 0.35F + 0.75F * Math.abs(Mth.sin(q / hane * Mth.PI));
            Vec3 o = g.add(f.scale(q - 1.1)).add(0, y, 0);
            float yaw = (float) (Mth.atan2(f.z, f.x) * Mth.RAD_TO_DEG);
            h.yumi(o, 1.45F, 0.40F, yaw - 76, yaw + 76, 0xCFE0FF, 1);
        });
        c.every(n, i -> {
            Vec3 p = g.add(f.scale(i * v));
            Mizu.shizuku(c, p.add(0, 0.5, 0), 0.8F, f.add(0, 0.6, 0).normalize(), 40, 0.03F, 0.12F).burst(4);
            if (Mth.floor(i * v / hane) != Mth.floor((i - 1) * v / hane)) {
                Mizu.shibuki(c, p, 0.75F);
                Mizu.sound(c, p, "ashi_ko", 0.8F, 1.2F);
            }
        });
    }

    // ------------------------------------------------------------ 忍刀「名無し」

    /** 人が振る時: いつもの太刀筋に、星の筋と、七つの紐の色が一筋ずつ重なる */
    static void sweep(MeleeCut cut) {
        MeleeTrails.common().play(cut);
        LivingEntity who = cut.who;
        int i = Math.floorMod(cut.step, 7);
        FxRamp r = Mizu.narai(i);
        cut.fx.after(Math.max(1, cut.hit), () -> {
            Vec3 s = Mizu.kissaki(who, 1);
            cut.fx.draw(9, (d, t, a) -> d.billboard(Mizu.hoshi(r, 1 - t), s, 0.7F * (1 - 0.5F * t), 0));
            Mizu.tsubu(cut.fx, r, s, 0.25F, 0.02F, 0.10F).burst(cut.own() ? 7 : 11);
        });
        if (who instanceof Yasha y && Suikyou.aru()) {
            // 太刀の光は、水にも一筋
            cut.fx.after(Math.max(1, cut.hit - 1), () -> {
                Vec3 o = y.position().add(0, 1.2, 0);
                float yaw = y.yBodyRot + 90;
                Hikari.oku(8, (h, a, t) -> h.yumi(o, 1.6F + 0.5F * t, 0.40F, yaw - 80, yaw + 80, 0xD6E4FF, 1 - t));
            });
        }
    }

    /** 溜めきった。足元に、小さな水鏡が開く */
    private static void mumeiHiraku(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        c.draw(26, (d, t, a) -> {
            Vec3 g = e.getPosition(d.partial()).add(0, 0.05, 0);
            float k = Mizu.out(a / 7), al = Mizu.u((26 - a) / 9);
            d.at(g).floor(FxStyle.disc().ramp(Mizu.KURO).glow(0.1F).lit(0).alpha(0.80F * al).soft(0), 0.95F * k, 0.95F * k);
            Mizu.wa(d, g.add(0, 0.01, 0), 0.95F * k, 0.05F, Mizu.obi(Mizu.HOSHI, al));
            for (int i = 0; i < 7; i++) {
                double[] h = Nana.HOKUTO[i];
                Vec3 p = g.add((h[0] + 3.4) * 0.115 * k, 0.02, -(h[1] - 0.45) * 0.115 * k);
                d.at(p).floor(Mizu.hoshi(Mizu.narai(i), al * Mizu.u((a - i) / 3)), 0.20F, 0.20F);
            }
        });
    }

    /** 水面渡り。沈んだ所と出る所を、水の道がつなぎ、星の柱が斬り上がる */
    private static void mumei(FxContext c) {
        int n = Math.round(c.param(0, Mumei.SHIZUMU));
        float r = c.param(1, (float) Mumei.HIRO);
        Vec3 a0 = c.pos.add(0, 0.05, 0), b0 = c.target.add(0, 0.05, 0);
        Entity e = c.entity();
        if (e != null) c.ghost(e, FxContext.ghostStyle(Mizu.HOSHI, 0.7F).alpha(0.9F), 8);
        kobore(c, a0, 0.8F);
        c.draw(n + 6, (d, t, a) -> {
            float go = Mizu.sm(a / n), si = Mizu.sm((a - 3) / (n + 1));
            FxPath p = new FxPath();
            Vec3 m = Mizu.migi(b0.subtract(a0).normalize());
            for (int i = 0; i <= 14; i++) {
                float u = Mth.lerp(i / 14F, si, go);
                Vec3 v = a0.lerp(b0, u).add(m.scale(0.35 * Mth.sin(u * 9)));
                p.add(v.x, v.y + 0.03, v.z, 0.26F * Mth.sin(i / 14F * Mth.PI), 1);
            }
            d.ribbon(Mizu.ha(Mizu.HOSHI).heat(1.2F), p);
            float k = Mizu.out(a / n);
            d.at(b0).floor(FxStyle.disc().ramp(Mizu.KURO).glow(0.1F).lit(0).alpha(0.75F * Mizu.u((n + 6 - a) / 6)).soft(0), r * 0.75F * k, r * 0.75F * k);
            Mizu.wa(d, b0.add(0, 0.01, 0), r * k, 0.06F, Mizu.obi(Mizu.HOSHI, 1 - Mizu.u((a - n) / 6)));
        });
        c.after(n, () -> hashira(c, b0, r, 4.6F, Mizu.HOSHI));
    }

    /** 水の無い所での、小さな水しぶき */
    static void kobore(FxContext c, Vec3 g, float k) {
        c.draw(10, (d, t, a) -> d.at(g).wave(Mizu.maku(Mizu.HOSHI, 0.18F + 0.8F * t * t, 0.9F * (1 - t * t)).uvA(5, 1), (0.3F + 0.8F * Mizu.out(t)) * k, 0.4F * k, 0.9F * k * Mth.sin(t * 2.7F)));
        Mizu.shizuku(c, g, 0.3F * k, UP, 40, 0.10F * k, 0.32F * k).burst(Math.round(14 * k));
    }

    /** 斬り上がる水の柱。芯に太刀の光が一筋 */
    static void hashira(FxContext c, Vec3 g, float r, float h, FxRamp ramp) {
        float from = c.rand(0, 360);
        c.draw(20, (d, t, a) -> {
            float up = Mizu.out(a / 5), gone = Mizu.u((a - 6) / 14);
            for (int i = 0; i < 3; i++) d.at(g).rotY(from + i * 120 + a * (i % 2 == 0 ? 13 : -10)).tornado(Mizu.maku(ramp, 0.22F + 0.12F * i + 0.70F * gone, (0.95F - 0.2F * i) * (1 - gone)).uvA(4, 1.6F).scrollA(0.01F, -0.10F), r * (0.30F + 0.10F * i), r * (0.70F + 0.16F * i) * (1 + 0.3F * gone), h * up * (1 - 0.18F * i), 0.15F, 0.5F);
            // 太刀筋: 足元から、らせんに昇る一筋
            FxPath p = new FxPath();
            float top = Mizu.out(a / 6), low = Mizu.u((a - 4) / 9);
            for (int i = 0; i <= 24; i++) {
                float u = Mth.lerp(i / 24F, low * 0.8F, top), w = (from + u * 320) * Mth.DEG_TO_RAD, q = r * (0.75F - 0.35F * u);
                p.add(g.x + Mth.cos(w) * q, g.y + u * h * 1.05, g.z + Mth.sin(w) * q, 0.36F * Mth.sin(i / 24F * Mth.PI) * (1 - gone), 1);
            }
            d.ribbon(Mizu.ha(ramp).heat(1.4F).alpha(1 - gone), p);
            Mizu.wa(d, g.add(0, 0.03, 0), r * (0.5F + 1.1F * Mizu.out(t)), 0.16F, Mizu.ha(ramp).uvA(7, 1).alpha(1 - t).erode(0.1F + 0.85F * t));
        });
        Mizu.shizuku(c, g.add(0, 0.4, 0), r * 0.5F, UP, 24, 0.24F, 0.62F).burst(46);
        Mizu.tsubu(c, ramp, g.add(0, h * 0.4, 0), r * 0.6F, 0.04F, 0.18F).burst(34);
        c.light(r * 3.4F, 0xBCD2FF, 1.3F, 14);
    }
}
