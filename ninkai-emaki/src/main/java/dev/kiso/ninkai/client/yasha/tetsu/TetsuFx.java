package dev.kiso.ninkai.client.yasha.tetsu;

import dev.kiso.ninkai.client.combat.melee.MeleeCut;
import dev.kiso.ninkai.client.combat.melee.MeleeTrails;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.tetsu.Dougu;
import dev.kiso.ninkai.entity.yasha.tetsu.Nanatsu;
import dev.kiso.ninkai.entity.yasha.tetsu.TetsuShibai;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.util.NkId;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 鉄心の得物と体の絵: 罅・折れ・持ち替え・立てる・投げる・跳ぶ。人が持つ「七つ道具」も */
final class TetsuFx {
    private static final Vec3 UP = Akari.UP;
    private static final Map<LivingEntity, Te> TE = new WeakHashMap<>();

    private TetsuFx() {}

    static void register() {
        FxRegistry.register("yasha/tetsu/kakeru", TetsuFx::kakeru);
        FxRegistry.register("yasha/tetsu/oreru", TetsuFx::oreru);
        FxRegistry.register("yasha/tetsu/kaeru", TetsuFx::kaeru);
        FxRegistry.register("yasha/tetsu/kusari", TetsuFx::kusari);
        FxRegistry.register("yasha/tetsu/itawari", TetsuFx::itawari);
        FxRegistry.register("yasha/tetsu/tateru", TetsuFx::tateru);
        FxRegistry.register("yasha/tetsu/michi", TetsuFx::michi);
        FxRegistry.register("yasha/tetsu/utsu", TetsuFx::utsu);
        FxRegistry.register("yasha/tetsu/yasumeru", TetsuFx::yasumeru);
        FxRegistry.register("yasha/tetsu/orosu", TetsuFx::orosu);
        FxRegistry.register("yasha/tetsu/kotae", TetsuFx::kotae);
        FxRegistry.register("yasha/tetsu/nageta", TetsuFx::nageta);
        FxRegistry.register("yasha/tetsu/nageuchi", TetsuFx::nageuchi);
        FxRegistry.register("yasha/tetsu/hajikareta", TetsuFx::hajikareta);
        FxRegistry.register("yasha/tetsu/fumikiri", TetsuFx::fumikiri);
        FxRegistry.register("yasha/tetsu/kage", TetsuFx::kage);
        FxRegistry.register("yasha/tetsu/chakuchi", TetsuFx::chakuchi);
        FxRegistry.register("yasha/tetsu/nana_tame", TetsuFx::nanaTame);
        FxRegistry.register("yasha/tetsu/nana_ya", TetsuFx::nanaYa);
        FxRegistry.register("yasha/tetsu/nana_shime", TetsuFx::nanaShime);
    }

    static FxContext of(Entity e, Vec3 at, Vec3 dir) {
        return new FxContext(new FxPayload(NkId.of("yasha"), at, dir, at, 1, -1, e.getId(), -1, e.getRandom().nextInt(), new float[0]));
    }

    static Te te(LivingEntity e) {
        return TE.computeIfAbsent(e, Te::new);
    }

    /** 舞台が毎フレーム呼ぶ */
    static void te(TetsuButai b, FxDraw d) {
        Dougu.Te t = b.te();
        if (b.scene() == Yasha.Scene.ARRIVAL || b.who.isInvisible()) return;
        te(b.who).draw(d, t.dougu(), t.tsugi(), !t.ore());
    }

    static void tick(TetsuButai b) {
        Dougu.Te t = b.te();
        long now = b.who.level().getGameTime();
        // 罅の入った得物は、動くたびに月の光をこぼす。継いだ得物は、もっと
        if (t.dougu() != Dougu.SUDE && (t.tsugi() || t.hibi() > 0 && now % (5 - t.hibi()) == 0) && b.mine()) {
            Vec3 a = Emono.saki(b.who, 1), h = Emono.hone(b.who, "hand_r", 1), p = h.lerp(a, b.who.getRandom().nextFloat());
            Akari.tsubu(b.fx(p, UP), t.tsugi() ? Akari.NANA[t.dougu().ordinal()] : Akari.TSUKI, p, 0.06F, 0.005F, 0.03F).gravity(0.004F).burst(t.tsugi() ? 3 : 1);
        }
    }

    static void owaru() {
        TE.clear();
    }

    // ------------------------------------------------------------ 橋の上の輪

    /** 橋板の少し上の点 */
    static Vec3 yuka(Vec3 p) {
        return new Vec3(p.x, (Ohashi.standing() ? Ohashi.men(p) : p.y) + 0.03, p.z);
    }

    /** 寝かせた輪 */
    static void wa(FxDraw d, Vec3 at, float r, float w, FxStyle s) {
        d.at(at).ring(s, Math.max(0, r - w), r + w);
    }

    static FxStyle men(FxRamp r, float alpha) {
        return FxStyle.tile("noise").ramp(r).glow(0.6F).bloom(0.1F).alpha(alpha).uvA(4, 1).edge(0, 0.06F).soft(0);
    }

    /** 衝撃: 板の上を走る輪・埃・木っ端・板の波 */
    static void shougeki(FxContext c, Vec3 at, float r, float k) {
        Vec3 g = yuka(at);
        Ohashi.nami(g, k);
        c.draw(9 + Math.round(3 * k), (d, t, a) -> {
            float q = CoreCurve.out(t);
            wa(d, g.add(0, 0.04, 0), r * (0.2F + 0.8F * q), 0.34F * (1 - 0.6F * t) * r * 0.4F, Akari.ha(Akari.TSUKI).uvA(6, 1).heat(1.1F - 0.5F * t).alpha(1 - t).erode(0.15F + 0.75F * t));
            d.at(g).wave(FxStyle.tile("smoke", "noise").ramp(Akari.HOKORI).glow(0.1F).lit(0.7F).uvA(5, 1).uvB(3, 1).edge(0, 0.4F).erode(0.25F + 0.7F * t).alpha(0.8F * (1 - t)).soft(0.3F), r * (0.25F + 0.8F * q), 0.5F, 0.9F * k * Mth.sin(t * 2.6F));
        });
        Akari.hokori(c, g, r * 0.3F, 0.08F, 0.16F + 0.12F * k, 0.6F + 0.5F * k).burst(Math.round(10 + 10 * k));
        Akari.koppa(c, g.add(0, 0.1, 0), r * 0.2F, UP, 0.7F + 0.5F * k, Math.round(12 * k));
    }

    // ------------------------------------------------------------ 動きの合図

    /** 動きに付けた合図（{@code tetsu:…}） */
    static void event(@Nullable Entity e, Vec3 pos, String arg) {
        if (!(e instanceof LivingEntity w)) return;
        FxContext c = of(e, e.position(), Vec3.directionFromRotation(0, w.yBodyRot));
        switch (arg) {
            case "fumu_r", "fumu_l" -> {
                if (!e.onGround()) return;
                Vec3 p = Emono.hone(e, arg.equals("fumu_r") ? "foot_r" : "foot_l", 1);
                if (Ohashi.standing()) TetsuButai.fumu(c, p, 0.55F);
                else c.emit("dust_kick").ramp(c.dustRamp(p)).matte().at(p.add(0, 0.1, 0)).ring(0.2F, 0.3F).outward().lift(0.02F).speed(0.03F, 0.10F).drag(0.86F).life(8, 18).size(0.2F, 0.4F).playSpeed().burst(6);
                if (e instanceof Yasha y && dev.kiso.ninkai.client.yasha.YashaClient.stage(y) instanceof TetsuButai b) b.yure(0.10F, 5, p);
            }
            case "hanatsu" -> {
                Vec3 h = Emono.hone(e, "hand_r", 1), l = Emono.hone(e, "hand_l", 1), f = h.subtract(l).lengthSqr() < 0.01 ? c.dir : h.subtract(l).normalize();
                float s = w.getBbHeight() / 1.8F;
                // 弦が鳴って、弓の前の空気が輪になる
                c.draw(7, (d, t, a) -> {
                    d.at(h.add(f.scale(0.5 * s + 1.4 * t))).face(f).rotX(90).ring(Akari.obi(Akari.TSUKI, 1 - t), (0.25F + 0.9F * CoreCurve.out(t)) * s * 0.8F, (0.25F + 0.9F * CoreCurve.out(t)) * s);
                    d.billboard(FxStyle.flare().ramp(Akari.TSUKI).glow(1).bloom(1).alpha(1 - t).soft(0), h.add(f.scale(0.6 * s)), 0.9F * s * (1 - 0.4F * t), 20);
                });
                c.emit(FxStyle.spark().ramp(Akari.TSUKI)).glow(1).bloom(0.8F).at(h.add(f.scale(0.4))).sphere(0.1F).dir(f, 26).speed(0.15F, 0.6F).drag(0.88F).life(6, 14).size(0.012F, 0.03F).streak(3).burst(18);
                c.light(FxAnchor.at(h.add(f)), 7, 0xC8DAFF, 1.4F, 6);
            }
            default -> { }
        }
    }

    // ------------------------------------------------------------ 罅と折れ

    private static Dougu dougu(FxContext c, int i) {
        return Dougu.at(Math.round(c.param(i, 0)));
    }

    /** 正しい答えの分だけ、得物が割れる。白い罅が柄を走る */
    private static void kakeru(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        int dan = Math.round(c.param(1, 0)), n = Math.round(c.param(2, 1));
        float k = 0.6F + 0.2F * dan + 0.12F * n;
        int seed = c.random.nextInt(99);
        Vec3 at0 = Emono.naka(e, 1);
        c.draw(9, (d, t, a) -> {
            Vec3 at = Emono.naka(e, d.partial()), h = Emono.hone(e, "hand_r", d.partial()), w = at.subtract(h);
            if (w.lengthSqr() < 0.01) w = UP;
            w = w.normalize();
            float q = CoreCurve.clamp(a / 2F), gone = CoreCurve.clamp((a - 3) / 6F);
            FxStyle s = FxStyle.strip().ramp(Akari.TSUKI).heat(1.5F).glow(1).bloom(1).edge(0.15F, 0.4F).alpha(1 - gone).soft(0);
            for (int i = 0; i < 3 + dan; i++) d.bolt(s, at.subtract(w.scale(0.7 * q * k)), at.add(w.scale(0.8 * q * k)), 0.05F * k * (1 - gone), 0.16F, 2, seed + i * 7);
            d.billboard(FxStyle.sprite("hari_hibi").ramp(Akari.TSUKI).heat(1.3F).glow(1).bloom(0.8F).alpha(1 - gone).soft(0), at, 0.75F * k * (0.7F + 0.3F * q), seed * 13);
            d.billboard(FxStyle.glow().ramp(Akari.TSUKI).glow(1).bloom(0.6F).alpha(0.7F * (1 - t)).soft(0), at, 1.0F * k, 0);
        });
        Akari.hibana(c, at0, UP, 0.7F + 0.3F * n, 10 + 6 * n);
        Akari.koppa(c, at0, 0.15F, UP, 0.7F, 5 + 4 * n);
        Akari.tsubu(c, Akari.TSUKI, at0, 0.2F, 0.02F, 0.08F).burst(8 + 5 * dan);
        c.light(FxAnchor.at(at0), 6, 0xC8DAFF, 1.0F + 0.4F * n, 7);
        if (c.mine() || TetsuButai.of(c) != null && TetsuButai.of(c).mine()) FxScreen.shake(0.12F + 0.08F * n, 5, at0, 20);
    }

    /** 立てる所の脇。折れた先は、まずここへ飛んで刺さる */
    static Vec3 waki(Vec3 at, float yaw) {
        Vec3 f = Vec3.directionFromRotation(0, yaw);
        return at.add(f.scale(0.35)).add(-f.z * 0.62, 0, f.x * 0.62);
    }

    private static void oreru(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        TetsuButai b = TetsuButai.of(c);
        Dougu k = dougu(c, 0);
        if (b != null) b.kazari.oreta(k);
        Vec3 at = Emono.naka(e, 1), f = Vec3.directionFromRotation(0, e.yBodyRot), to = yuka(waki(e.position().add(f.scale(1.5)), e.yBodyRot));
        FxRamp r = Akari.NANA[Math.min(6, k.ordinal())];
        // 折れる一瞬
        c.draw(12, (d, t, a) -> {
            float q = CoreCurve.out(CoreCurve.clamp(a / 5F)), gone = CoreCurve.clamp((a - 2) / 10F);
            d.billboard(FxStyle.spokes(11, 0.1F, 0.7F).ramp(Akari.TSUKI).heat(1.4F).glow(1).bloom(1).turn(0.2F).alpha(1 - gone).soft(0), at, 2.6F * q, 0);
            d.billboard(FxStyle.glow().ramp(r).heat(1.3F).glow(1).bloom(0.9F).alpha(1 - gone).soft(0), at, 2.0F, 0);
            d.billboard(FxStyle.sprite("hari_hibi").ramp(Akari.TSUKI).heat(1.5F).glow(1).bloom(1).alpha(1 - gone).soft(0), at, 1.5F * q, 40);
            d.warpRing(at, 3.4F * q, 0.8F, 0.2F, 0.7F * (1 - t));
        });
        Akari.koppa(c, at, 0.2F, UP, 1.3F, 34);
        Akari.hibana(c, at, UP, 1.2F, 40);
        Akari.tsubu(c, r, at, 0.3F, 0.04F, 0.16F).burst(36);
        c.light(FxAnchor.at(at), 10, 0xD0E0FF, 2.2F, 12);
        // 先の方が、回りながら飛んで、橋に刺さる
        int fly = 17;
        c.draw(TetsuShibai.ORE_TATERU + 1, (d, t, a) -> {
            float u = CoreCurve.clamp(a / fly), q = a - fly, yure = q > 0 && q < 14 ? 9 * Mth.sin(q * 1.6F) * (1 - q / 14) : 0;
            Vec3 p = at.lerp(to, u).add(0, 7.5 * u * (1 - u), 0);
            d.at(p).rotY(-e.yBodyRot + 20);
            sakiTatsu(d, k, u < 1 ? 900 * (1 - u) : yure);
        });
        c.after(fly, () -> {
            Akari.sound(c, to, "sasaru", 1, 1);
            shougeki(c, to, 1.0F, 0.5F);
        });
        if (b != null && b.mine()) {
            FxScreen.shake(0.5F, 9, at, 26);
            FxScreen.impact(2, false);
            FxScreen.chroma(0.5F, 8);
        }
    }

    /** 折れた先だけを、逆さに突き立てる。原点が橋の面 */
    static void sakiTatsu(FxDraw d, Dougu k, float spin) {
        FxModel m = Akari.DOUGU[Math.min(6, k.ordinal())];
        for (int i = 1; i <= 3; i++) m.body.visible("hibi" + i, false);
        m.body.springsEnabled = false;
        m.body.visible("te", false).visible("saki", true).visible("ore", false).visible("te_ya", false);
        // 刃の先が下。橋板に少し食い込む
        d.move(0, TAKE[Math.min(6, k.ordinal())] / 16 * Kazari.OOKISA - 0.42, 0).rotX(90 + 11 + spin).rotY(8);
        m.draw(d, Kazari.OOKISA, m.plain().lit(0.9F).glow(0.05F).solid(true));
        m.body.visible("te", true);
    }

    /** 握りから刃の先まで（px） */
    private static final float[] TAKE = {42, 23, 41, 15, 38, 33, 27};

    // ------------------------------------------------------------ 持ち替え

    /** 笈から抜く。抜いた道具の色の光が、背から手へ走る */
    private static void kaeru(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        int to = Math.round(c.param(1, 0));
        FxRamp r = to < 7 ? Akari.NANA[to] : Akari.SHIRO;
        c.draw(16, (d, t, a) -> {
            Vec3 h = Emono.hone(e, "hand_r", d.partial()), s = Emono.saki(e, d.partial());
            float in = CoreCurve.clamp((a - 5) / 3F), gone = CoreCurve.clamp((a - 9) / 7F);
            if (in <= 0 || gone >= 1) return;
            d.beam(FxStyle.strip().ramp(r).heat(1.3F).glow(1).bloom(0.8F).edge(0.2F, 0.45F).alpha(0.8F * (1 - gone)).soft(0), h, h.lerp(s, in * 1.08), 0.20F * (1 - gone));
            d.billboard(FxStyle.flare().ramp(r).heat(1.3F).glow(1).bloom(0.8F).alpha(1 - gone).soft(0), h.lerp(s, in * 1.02), 0.7F * (1 - 0.5F * gone), 15);
        });
        c.after(7, () -> Akari.tsubu(c, r, Emono.hone(e, "hand_r", 1), 0.3F, 0.02F, 0.09F).burst(14));
    }

    /** 鎖の一投（掴みの一打） */
    private static void kusari(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        int hit = Math.max(2, Math.round(c.param(0, 15)));
        Entity t = c.targetEntity();
        Vec3 f = Vec3.directionFromRotation(0, e.yBodyRot);
        te(e).tobasu(hit + 12);
        Vec3[] to = {t == null ? e.position().add(f.scale(6)).add(0, 1.1, 0) : null};
        c.draw(hit + 12, (d, u, a) -> {
            float p = d.partial(), s = e.getBbHeight() / 1.8F;
            Vec3 h = Emono.hone(e, "hand_l", p), m;
            if (a < hit - 4) {
                // 頭の上で、唸りを上げて回る
                Vec3 k = h.add(0, 0.25 * s, 0);
                float q = a * 1.25F;
                m = k.add(Mth.cos(q) * 1.35 * s, 0.12 * Mth.sin(q * 2), Mth.sin(q) * 1.35 * s);
                d.at(k).ring(FxStyle.strip().ramp(Akari.TSUKI).glow(0.7F).bloom(0.3F).edge(0, 0.45F).alpha(0.30F).soft(0), 1.22F * s, 1.42F * s);
            } else {
                if (t != null && a < hit + 1) to[0] = t.getPosition(p).add(0, t.getBbHeight() * 0.6, 0);
                float go = CoreCurve.clamp((a - hit + 4) / 4F), back = CoreCurve.smooth(CoreCurve.clamp((a - hit - 3) / 9F));
                Vec3 g = to[0] == null ? h : to[0];
                m = h.lerp(g, go * (1 - back)).add(0, -0.9 * back * (1 - back) * 4 * 0.4, 0);
            }
            Akari.kusari(d, h, m, a < hit - 4 ? 0.04F : 0.25F * CoreCurve.clamp((a - hit - 2) / 5F), 0.13F * s, Akari.tetsu());
            d.at(m).face(m.subtract(h).add(0, 1.0E-3, 0));
            Akari.FUNDOU.draw(d, s, Akari.FUNDOU.plain().lit(0.9F).glow(0.05F).solid(true));
            if (a > hit - 4 && a < hit + 1) d.beam(Akari.obi(Akari.TSUKI, 0.6F), h.lerp(m, 0.4), m, 0.16F * s);
        });
        c.after(hit, () -> {
            if (to[0] != null) Akari.hibana(c, to[0], UP, 0.8F, 14);
        });
    }

    // ------------------------------------------------------------ 橋板

    /** 大振りが空を切って、橋に食い込む。1=鉞（抜けない） 0=金砕棒 */
    private static void itawari(FxContext c) {
        boolean ono = c.param(0, 0) > 0;
        Vec3 g = yuka(c.pos);
        shougeki(c, g, ono ? 2.4F : 3.2F, 1.0F);
        Ohashi.waru(g, ono ? 0.8F : 1.6F, 0.85F, 130);
        Akari.koppa(c, g, 0.4F, UP, 1.5F, 34);
        // 割れ目から、川の月明かりが漏れる
        c.draw(26, (d, t, a) -> d.at(g).cylinder(FxStyle.tile("smoke", "noise").ramp(Akari.TSUKI).glow(0.8F).bloom(0.3F).uvA(2, 1).uvB(1, 1).scrollA(0.004F, 0).edge(0, 0.48F).alpha(0.30F * Mth.sin(t * Mth.PI)).soft(0.4F), ono ? 0.4F : 0.9F, ono ? 0.7F : 1.4F, 2.4F));
        TetsuButai b = TetsuButai.of(c);
        if (b != null) b.yure(0.45F, 8, g);
    }

    private static void tateru(FxContext c) {
        TetsuButai b = TetsuButai.of(c);
        if (b == null) return;
        int i = Math.round(c.param(0, 0));
        if (i >= Dougu.KAZU) return;
        b.kazari.tateru(i, c.pos, c.param(1, 0));
        // 折れた柄から、持ち主の色がひとすじ昇る
        Vec3 g = yuka(c.pos);
        c.draw(60, (d, t, a) -> d.beam(FxStyle.strip().ramp(Akari.NANA[i]).glow(0.9F).bloom(0.4F).edge(0.45F, 0.45F).alpha(0.55F * Mth.sin(t * Mth.PI)).soft(0), g.add(0, 0.4, 0), g.add(0, 2.4 + 2.2 * t, 0), 0.10F));
        c.emit(FxStyle.spark().ramp(Akari.NANA[i])).glow(1).bloom(0.6F).at(g.add(0, 0.8, 0)).ring(0.25F, 0.5F).upward(14).speed(0.012F, 0.05F).turbulence(0.004F, 0.4F).life(40, 80).size(0.014F, 0.034F).alpha(Curve.BELL).rate(0.8F, 40);
    }

    private static void yasumeru(FxContext c) {
        TetsuButai b = TetsuButai.of(c);
        if (b != null) b.kazari.yasumeru(Math.round(c.param(0, 0)));
    }

    /** 笈を下ろす。橋の真ん中まで、板が沈む */
    private static void orosu(FxContext c) {
        TetsuButai b = TetsuButai.of(c);
        if (b == null) return;
        b.kazari.orosu(c.pos, c.param(0, 0));
        Vec3 g = yuka(c.pos);
        shougeki(c, g, 4.2F, 1.5F);
        Ohashi.wa(g, 1.0F, 0.9F, 7, 0.45F);
        b.yure(0.6F, 12, g);
    }

    // ------------------------------------------------------------ 最後

    /** 道は、鉄心の横に。月の光が、渡る方へ延びる */
    private static void michi(FxContext c) {
        TetsuButai b = TetsuButai.of(c);
        if (b == null) return;
        b.michi(c.dir);
        Vec3 w = c.dir, r = new Vec3(-w.z, 0, w.x), g = yuka(c.pos);
        FxStyle s = FxStyle.tile("noise").ramp(Akari.TSUKI).glow(0.9F).bloom(0.25F).uvA(6, 1).uvB(4, 1).scrollA(-0.012F, 0).calm(0.4F).edge(0.10F, 0.40F).soft(0);
        FxNode[] me = {null};
        me[0] = c.draw(-1, (d, t, a) -> {
            if (!b.alive() || b.now() != TetsuShibai.TATSU) {
                me[0].kill();
                return;
            }
            float in = CoreCurve.clamp((a - 20) / 50F), iki = 0.55F + 0.12F * Mth.sin(a * 0.05F);
            for (int q = -1; q <= 1; q += 2) {
                Vec3 o = g.add(r.scale(q * 3.6));
                d.at(o.add(w.scale(-8 + 11 * in))).face(w).floor(s.alpha(iki * in), 1.0F, 11 * in + 0.01F);
                // 流れていく矢羽。渡る方を指す
                for (int i = 0; i < 6; i++) {
                    float h = Mth.frac(a * 0.012F + i / 6F);
                    Vec3 p = o.add(w.scale(-7 + 20 * h)).add(0, 0.03, 0);
                    float al = Mth.sin(h * Mth.PI) * in * 0.8F;
                    FxPath y = new FxPath();
                    y.add(p.subtract(w.scale(0.5)).add(r.scale(0.55)).x, p.y, p.subtract(w.scale(0.5)).add(r.scale(0.55)).z, 0.05F, al).add(p.x, p.y, p.z, 0.08F, al).add(p.subtract(w.scale(0.5)).subtract(r.scale(0.55)).x, p.y, p.subtract(w.scale(0.5)).subtract(r.scale(0.55)).z, 0.05F, al);
                    d.ribbon(Akari.obi(Akari.TSUKI, 1), y);
                }
            }
        });
    }

    /** 打っても、鉄の鐘のように鳴るだけ */
    private static void utsu(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        Vec3 at = e.position().add(0, e.getBbHeight() * 0.62, 0);
        c.draw(16, (d, t, a) -> {
            for (int i = 0; i < 3; i++) {
                float u = CoreCurve.clamp(t * 1.4F - 0.14F * i);
                if (u > 0 && u < 1) d.billboard(FxStyle.ring(0.9F, 0.05F).ramp(Akari.TSUKI).glow(0.9F).bloom(0.3F).alpha(0.5F * (1 - u)).soft(0), at, 0.6F + 3.4F * CoreCurve.out(u), 0);
            }
        });
        Akari.hibana(c, at, UP, 0.5F, 8);
    }

    // ------------------------------------------------------------ 応え

    /** 正しく応えた。足元で、月の輪がひとつ鳴る */
    private static void kotae(FxContext c) {
        Entity e = c.targetEntity();
        if (e == null) return;
        c.draw(14, (d, t, a) -> {
            Vec3 g = yuka(e.getPosition(d.partial()));
            wa(d, g.add(0, 0.03, 0), 0.5F + 1.1F * CoreCurve.out(t), 0.05F, Akari.obi(Akari.TSUKI, 0.95F * (1 - t)));
            wa(d, g.add(0, 0.03, 0), 0.4F + 0.7F * CoreCurve.out(t), 0.03F, Akari.obi(Akari.TSUKI, 0.7F * (1 - t)));
        });
        Vec3 at = e.position().add(0, 0.2, 0);
        c.emit(FxStyle.spark().ramp(Akari.TSUKI)).glow(1).bloom(0.8F).at(at).ring(0.6F, 0.2F).upward(12).speed(0.05F, 0.14F).drag(0.92F).life(10, 20).size(0.016F, 0.036F).streak(2).burst(14);
        Akari.sound(c, at, "kotae", 0.7F, 1);
    }

    private static void nageta(FxContext c) {
        Entity e = c.targetEntity();
        if (e == null) return;
        c.every(12, n -> {
            Vec3 p = e.position().add(0, 0.8, 0);
            Akari.hokori(c, p.add(0, -0.4, 0), 0.2F, 0.01F, 0.04F, 0.6F).burst(2);
            c.emit(FxStyle.strip()).ramp(Akari.SHIRO).glow(0.4F).at(p).sphere(0.5F).dir(e.getDeltaMovement().scale(-1).add(0, 0.01, 0), 10).speed(0.05F, 0.2F).life(5, 9).size(0.012F, 0.022F).streak(9).alpha(0.6F, Curve.BELL).burst(4);
        });
    }

    // ------------------------------------------------------------ 投げ得物

    /** 縄の付いた得物が飛び、橋に刺さり、縄に引かれて戻る。弾かれれば、その場から手元へ */
    private static void nageuchi(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        Dougu k = dougu(c, 0);
        if (k == Dougu.SUDE) return;
        TetsuButai b = TetsuButai.of(c);
        int tobu = Math.round(c.param(1, 8)), hiku = Math.round(c.param(2, 26)), modoru = Math.round(c.param(3, 9)), i = k.ordinal();
        Vec3 from = c.pos, to = yuka(c.target), w = to.subtract(from).normalize();
        // 狙い
        c.draw(tobu, (d, t, a) -> wa(d, to.add(0, 0.02, 0), 1.25F * (1.25F - 0.25F * t), 0.06F, Akari.obi(Akari.SHU, 0.9F)));
        int[] ji = {hiku};
        boolean[] haji = {false};
        HAJIKI.put(e, () -> {
            if (haji[0]) return;
            haji[0] = true;
            ji[0] = -1;
        });
        float[] kaeshi = {0};
        c.draw(hiku + modoru + 1, (d, t, a) -> {
            float p = d.partial(), h = 20 / 16F * Kazari.OOKISA;
            Vec3 te = Emono.hone(e, "hand_l", p), at, muki;
            if (haji[0] && kaeshi[0] == 0) kaeshi[0] = a;
            float r0 = haji[0] ? kaeshi[0] : hiku;
            if (a < tobu) {
                float u = a / tobu;
                at = from.lerp(to.add(0, 0.9, 0), u).add(0, 1.1 * 4 * u * (1 - u) * 0.5, 0);
                muki = w.add(0, 0.35 - 0.7 * u, 0);
                d.at(at).face(muki);
                d.push();
                d.beam(Akari.obi(Akari.TSUKI, 0.8F), at.subtract(w.scale(2.6)), at.add(w.scale(1.6)), 0.24F);
                d.pop();
                d.at(at).face(muki).rotZ(a * 50);
            } else if (a < r0) {
                float q = a - tobu, yure = q < 14 ? 8 * Mth.sin(q * 1.6F) * (1 - q / 14) : 0;
                // 引く前に、縄が張る
                float haru = CoreCurve.clamp((a - r0 + 9) / 9F);
                at = to.add(0, 1.15, 0).subtract(w.scale(0.75));
                muki = new Vec3(w.x, -1.15, w.z);
                d.at(at).face(muki).rotX(yure - 14 * haru * Mth.sin(a * 2.4F) * 0.3F);
            } else {
                float u = CoreCurve.clamp((a - r0) / modoru), q = u * u;
                at = to.add(0, 1.15, 0).lerp(Emono.hone(e, "hand_r", p), q).add(0, (haji[0] ? 3.2 : 0.6) * 4 * u * (1 - u) * 0.6, 0);
                d.at(at).face(w.scale(haji[0] ? 1 : -1)).rotX(haji[0] ? a * 58 : 0).rotY(haji[0] ? 0 : a * 70);
            }
            Akari.dougu(d, i, Kazari.OOKISA, true, false);
            // 縄
            float dari = a < r0 - 8 ? 0.9F : a < r0 ? 0.9F * (r0 - a) / 8 : 0.15F;
            FxPath n = new FxPath();
            for (int j = 0; j <= 18; j++) {
                float u = j / 18F;
                n.add(te.lerp(at, u).add(0, -dari * 4 * u * (1 - u), 0), 0.035F);
            }
            d.tube(FxStyle.tile("tsuna").ramp(Akari.KI).glow(0).lit(0.9F).uvA((float) te.distanceTo(at) * 1.4F, 1).soft(0).solid(true), n, 5);
        });
        c.after(tobu, () -> {
            shougeki(c, to, 1.8F, 0.8F);
            Akari.koppa(c, to, 0.2F, w.scale(-1).add(0, 1, 0), 1.0F, 18);
            if (b != null) b.yure(0.25F, 6, to);
        });
    }

    private static final Map<LivingEntity, Runnable> HAJIKI = new WeakHashMap<>();

    private static void hajikareta(FxContext c) {
        if (c.entity() instanceof LivingEntity e && HAJIKI.containsKey(e)) HAJIKI.remove(e).run();
        Akari.hibana(c, c.pos, UP, 1.3F, 36);
        c.draw(6, (d, t, a) -> d.billboard(FxStyle.flare().ramp(Akari.TSUKI).heat(1.4F).glow(1).bloom(1).alpha(1 - t).soft(0), c.pos, 1.7F, 30));
        c.light(FxAnchor.at(c.pos), 7, 0xD8E4FF, 1.8F, 6);
    }

    // ------------------------------------------------------------ 跳ぶ

    private static void fumikiri(FxContext c) {
        Vec3 g = yuka(c.pos);
        shougeki(c, g, 2.2F, 1.0F);
        Entity e = c.entity();
        if (e != null) c.every(8, n -> c.emit(FxStyle.strip()).ramp(Akari.SHIRO).glow(0.4F).at(e.position().add(0, 0.6, 0)).sphere(0.8F).dir(new Vec3(0, -1, 0), 8).speed(0.10F, 0.35F).life(6, 11).size(0.014F, 0.028F).streak(10).alpha(0.6F, Curve.BELL).burst(5));
        TetsuButai b = TetsuButai.of(c);
        if (b != null) b.yure(0.22F, 6, g);
    }

    /** 落ちてくる影。輪が縮みきった時に落ちる */
    private static void kage(FxContext c) {
        int n = Math.round(c.param(0, 12));
        float r = c.param(1, 4);
        Vec3 g = yuka(c.pos);
        c.draw(n, (d, t, a) -> {
            d.at(g).discFlat(FxStyle.tile("noise").ramp(Akari.KURO).glow(0).lit(0).alpha(0.62F * CoreCurve.clamp(t * 2)).edge(0, 0.35F).uvA(2, 1).soft(0), r * (0.35F + 0.45F * t));
            wa(d, g.add(0, 0.02, 0), r, 0.07F, Akari.obi(Akari.SHU, 0.95F));
            wa(d, g.add(0, 0.02, 0), r * (1.7F - 0.7F * t), 0.05F, Akari.obi(Akari.TSUKI, 0.8F * t));
        });
    }

    private static void chakuchi(FxContext c) {
        float r = c.param(0, 3);
        Vec3 g = yuka(c.pos);
        shougeki(c, g, r, r > 3 ? 1.7F : 0.9F);
        if (r > 3) {
            Ohashi.waru(g, 1.7F, 0.6F, 120);
            Ohashi.wa(g, 0.6F, 1.0F, r + 1.5F, 0.7F);
            Akari.koppa(c, g, 0.8F, UP, 1.6F, 40);
        }
        TetsuButai b = TetsuButai.of(c);
        if (b != null) b.yure(r > 3 ? 0.75F : 0.3F, 10, g);
    }

    // ------------------------------------------------------------ 人の「七つ道具」

    /** 溜めの段が上がる。矢の先の光が、一回り大きくなる */
    private static void nanaTame(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        int n = Math.round(c.param(0, 0));
        c.draw(9, (d, t, a) -> {
            Vec3 h = Emono.hone(e, "hand_r", d.partial());
            d.billboard(FxStyle.ring(0.86F, 0.06F).ramp(Akari.TSUKI).glow(1).bloom(0.7F).alpha(1 - t).soft(0), h, (1.1F + 0.3F * n) * (1 - 0.8F * CoreCurve.out(t)), 0);
            d.billboard(FxStyle.flare().ramp(Akari.TSUKI).heat(1.3F).glow(1).bloom(0.8F).alpha(1 - t).soft(0), h, 0.35F + 0.18F * n, 45 * n + a * 6);
        });
        c.emit(FxStyle.spark().ramp(Akari.TSUKI)).glow(1).bloom(0.7F).at(FxAnchor.bone(e, "hand_r")).sphere(1.2F, 0.8F).inward().speed(0.08F, 0.14F).life(7, 11).size(0.012F, 0.026F).streak(2).burst(10 + 8 * n);
    }

    /** 千代の一矢。月の光を引いて、まっすぐ */
    private static void nanaYa(FxContext c) {
        int n = Math.round(c.param(0, 0));
        float far = c.param(1, 40), k = 0.55F + 0.35F * n;
        boolean kabe = c.param(2, 0) > 0;
        Vec3 a0 = c.pos, f = c.dir.normalize();
        float v = (float) Nanatsu.HAYASA;
        int fly = Math.max(1, Mth.ceil(far / v));
        ya(c, a0, f, far, v, k, n == 2 ? Akari.NANA[6] : Akari.TSUKI);
        if (n >= 1) c.every(fly, i -> {
            Vec3 p = a0.add(f.scale(Math.min(far, i * v)));
            c.draw(8, (d, t, a) -> d.at(p).face(f).rotX(90).ring(Akari.obi(Akari.TSUKI, 0.7F * (1 - t)), k * (0.3F + 1.1F * CoreCurve.out(t)), k * (0.45F + 1.2F * CoreCurve.out(t))));
        });
        if (!kabe) return;
        Vec3 at = a0.add(f.scale(far));
        c.after(fly, () -> {
            Akari.hibana(c, at, f.scale(-1), 1, 16 + 10 * n);
            c.draw(6, (d, t, a) -> d.billboard(FxStyle.flare().ramp(Akari.TSUKI).heat(1.3F).glow(1).bloom(1).alpha(1 - t).soft(0), at, 1.0F + 0.6F * n, 20));
        });
        c.draw(fly, 80, (d, t, a) -> {
            float yure = a < 12 ? 6 * Mth.sin(a * 1.9F) * (1 - a / 12) : 0;
            d.at(at.subtract(f.scale(0.35))).face(f).rotX(yure);
            Akari.YA.draw(d, 0.9F + 0.2F * n, Akari.YA.plain().lit(0.9F).glow(0.05F).alpha(CoreCurve.clamp((1 - t) * 6)).solid(true));
        });
    }

    /** 飛ぶ矢: 模型と、光の芯と、風の渦 */
    static void ya(FxContext c, Vec3 a0, Vec3 f, float far, float v, float k, FxRamp r) {
        int fly = Math.max(1, Mth.ceil(far / v));
        c.draw(fly + 6, (d, t, a) -> {
            float run = Math.min(far, a * v), tail = CoreCurve.clamp((a - fly) / 6F), from = Mth.lerp(tail, Math.max(0, run - 13), far);
            Vec3 h = a0.add(f.scale(run)), b = a0.add(f.scale(from));
            if (h.distanceToSqr(b) > 0.05) {
                d.beam(FxStyle.strip().ramp(r).heat(0.8F).glow(0.9F).bloom(0.5F).edge(0.35F, 0.45F).alpha(0.7F * (1 - tail)).soft(0), b, h, 0.30F * k);
                d.beam(FxStyle.strip().ramp(r).heat(1.6F).glow(1).bloom(1).edge(0.30F, 0.40F).alpha(1 - tail).soft(0), b, h, 0.09F * k);
                FxPath p = new FxPath();
                for (int i = 0; i <= 26; i++) {
                    float u = i / 26F, q = u * 14 - a * 0.9F;
                    Vec3 o = b.lerp(h, u), x = new Vec3(-f.z, 0, f.x), y = x.cross(f);
                    p.add(o.x + (x.x * Mth.cos(q) + y.x * Mth.sin(q)) * 0.34 * k * (1 - u), o.y + (x.y * Mth.cos(q) + y.y * Mth.sin(q)) * 0.34 * k * (1 - u), o.z + (x.z * Mth.cos(q) + y.z * Mth.sin(q)) * 0.34 * k * (1 - u), 0.03F * k, 0.8F * u * (1 - tail));
                }
                d.ribbon(Akari.obi(r, 1), p);
            }
            if (a > fly) return;
            d.at(h).face(f).rotZ(a * 40);
            Akari.YA.draw(d, 0.9F * k + 0.35F, Akari.YA.plain().lit(0.8F).glow(0.25F).solid(true));
            d.billboard(FxStyle.glow().ramp(r).heat(1.3F).glow(1).bloom(0.8F).alpha(0.9F).soft(0), h.add(f.scale(0.4)), 0.42F * k, 0);
        });
        c.every(fly, i -> c.emit(FxStyle.spark().ramp(r)).glow(1).bloom(0.7F).at(a0.add(f.scale(Math.min(far, i * v)))).line(f.scale(-v), 0.10F).dir(f, 40).speed(0.02F, 0.10F).drag(0.9F).life(8, 20).size(0.010F, 0.028F).streak(1.6F).burst(8));
    }

    /** 金砕棒の締め */
    private static void nanaShime(FxContext c) {
        Vec3 g = c.pos;
        c.draw(10, (d, t, a) -> wa(d, g.add(0, 0.06, 0), 0.5F + 2.0F * CoreCurve.out(t), 0.24F * (1 - t), Akari.ha(Akari.TSUKI).uvA(6, 1).alpha(1 - t).erode(0.1F + 0.8F * t)));
        c.emit("dust_kick").ramp(c.dustRamp(g)).matte().at(g.add(0, 0.1, 0)).ring(0.4F, 0.4F).outward().lift(0.04F).speed(0.08F, 0.22F).drag(0.87F).life(10, 22).size(0.35F, 0.8F).playSpeed().burst(14);
        Akari.hibana(c, g.add(0, 0.2, 0), UP, 0.9F, 20);
        FxScreen.shake(0.25F, 6, g, 14);
    }

    /** 一打ごと: 抜いた道具の色の光・得物ごとの跡 */
    static void sweep(MeleeCut cut) {
        LivingEntity who = cut.who;
        Dougu k = Nanatsu.by(cut.move.anim);
        MeleeTrails.common().play(cut);
        if (k == null || k == Dougu.YUMI) return;
        int i = k.ordinal();
        FxRamp r = Akari.NANA[i];
        boolean own = cut.own();
        // 笈から手へ、名残の光
        cut.draw(5, (d, age) -> {
            Vec3 h = Emono.hone(who, "hand_r", d.partial());
            float u = CoreCurve.clamp(age / 5F);
            d.billboard(FxStyle.glow().ramp(r).glow(1).bloom(0.6F).alpha(0.55F * (1 - u)).soft(0), h, 0.5F * (1 - 0.5F * u), 0);
        });
        if (k == Dougu.KUSARI) kusariFuru(cut);
        if (k == Dougu.YARI) cut.fx.after(Math.max(1, cut.hit), () -> {
            Vec3 s = Emono.saki(who, 1), f = who.getLookAngle();
            cut.fx.draw(6, (d, t, a) -> d.beam(FxStyle.strip().ramp(r).heat(1.4F).glow(1).bloom(0.8F).edge(0.3F, 0.45F).alpha(1 - t).soft(0), s.subtract(f.scale(0.6)), s.add(f.scale(1.1 + 1.2 * CoreCurve.out(t))), 0.13F * (1 - t)));
        });
        if (k == Dougu.SASUMATA) cut.fx.after(Math.max(1, cut.hit), () -> {
            Vec3 s = Emono.saki(who, 1), f = who.getLookAngle();
            cut.fx.draw(7, (d, t, a) -> d.at(s.add(f.scale(0.9 * t))).face(f).rotX(90).ring(Akari.obi(r, 0.8F * (1 - t)), 0.4F + 0.5F * t, 0.55F + 0.6F * t));
        });
        if (!own && (k == Dougu.MASAKARI || k == Dougu.KANABOU)) cut.fx.after(Math.max(1, cut.hit), () -> Akari.tsubu(cut.fx, r, Emono.saki(who, 1), 0.2F, 0.03F, 0.12F).burst(10));
    }

    /** 鎖の一打: 分銅が前へ走って、弧を描いて戻る */
    private static void kusariFuru(MeleeCut cut) {
        LivingEntity who = cut.who;
        te(who).tobasu(40);
        cut.draw(cut.hit + 12, (d, age) -> {
            float p = d.partial(), u = CoreCurve.clamp((age - cut.hit + 4) / 4F), back = CoreCurve.smooth(CoreCurve.clamp((age - cut.hit - 1) / 9F)), k = u * (1 - back);
            Vec3 h = Emono.hone(who, "hand_l", p), f = Vec3.directionFromRotation(0, who.getViewYRot(p)), r = new Vec3(-f.z, 0, f.x);
            double a = (-1.2 + 2.0 * u) * (1 - 0.6 * back);
            Vec3 m = h.add(f.scale(Math.cos(a) * (0.5 + 3.4 * k))).add(r.scale(Math.sin(a) * (0.5 + 3.0 * k))).add(0, -0.1 + 0.25 * k, 0);
            Akari.kusari(d, h, m, 0.22F * back, 0.10F, Akari.tetsu());
            d.at(m).face(m.subtract(h).add(0, 1.0E-3, 0));
            Akari.FUNDOU.draw(d, 0.8F, Akari.FUNDOU.plain().lit(0.9F).glow(0.05F).solid(true));
            Vec3 ishi = Emono.spot(who, "ishi");
            if (ishi != null) Akari.kusari(d, ishi, h, 0.22F, 0.10F, Akari.tetsu());
        });
    }
}
