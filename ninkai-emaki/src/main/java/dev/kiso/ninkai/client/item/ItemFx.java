package dev.kiso.ninkai.client.item;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.jutsu.JutsuRank;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** 感応紙・継ぎ合わせ・兵糧丸・薬の見た目の効果。巻物を読む儀は {@link ScrollFx} */
final class ItemFx {
    private static final FxRamp HERB = FxRamp.stops(0F, 0x13301A, 0.35F, 0x3B7A3E, 0.65F, 0x8EC46A, 0.9F, 0xE4F4B8, 1F, 0xFFFFF0);
    private static final FxRamp CLOTH = FxRamp.stops(0F, 0x5E5646, 0.35F, 0xA99D82, 0.7F, 0xE2D9C2, 1F, 0xFBF7EA);
    private static final FxRamp SALT = FxRamp.stops(0F, 0x4A5A2A, 0.35F, 0x93A84C, 0.7F, 0xE0E8A0, 1F, 0xFFFFF0);

    private ItemFx() {}

    static void register() {
        ScrollFx.register();
        FxRegistry.register("item/kannou", ItemFx::kannou);
        FxRegistry.register("item/scroll/join", ItemFx::join);
        FxRegistry.register("item/ki_up", ItemFx::kiUp);
        FxRegistry.register("item/heal", ItemFx::heal);
    }

    /** 足元の地面。空中なら足の高さ */
    static Vec3 foot(FxContext c, Entity e) {
        Vec3 at = e.position();
        double g = Targets.groundY(c.level, at.x, at.y + 0.2, at.z, 0, 3);
        return new Vec3(at.x, Double.isNaN(g) ? at.y : g, at.z);
    }

    private static FxAnchor spot(AbstractClientPlayer p, float u, float y, float z) {
        return (partial, o) -> {
            OpenScroll.Spot s = OpenScroll.spot(p, partial, u, y, z);
            if (s == null) return false;
            o.set(s.view(), s.pos().x, s.pos().y, s.pos().z);
            return true;
        };
    }

    // ------------------------------------------------------------ 感応紙

    /** 両の手から細い気が紙へ染み込み、水面のような波紋が広がる。紙が息をするように三度脈打つ */
    private static void kannou(FxContext c) {
        if (!(c.entity() instanceof AbstractClientPlayer who)) return;
        boolean fp = FxAnchor.firstPerson(who);
        FxStyle thread = FxStyle.strip().ramp(ItemBrush.KI).heat(0.9F).glow(0.5F).bloom(0.6F).soft(0).front(), under = FxStyle.strip().ramp(ItemBrush.KI).heat(0.2F).glow(0).bloom(0).soft(0).front();
        FxStyle ripple = FxStyle.sprite("water_ripple").ramp(ItemBrush.KI).heat(0.75F).glow(0.25F).bloom(0.3F).soft(0).front().bias(0.02F), soak = FxStyle.sprite("ink_blot").ramp(ItemBrush.KI).glow(0.15F).bloom(0.3F).soft(0).front().bias(0.01F);
        FxStyle halo = FxStyle.glow().ramp(ItemBrush.KI).heat(0.7F).bloom(0.4F).soft(0).front();
        FxPose p = new FxPose(), a = new FxPose(), b = new FxPose();
        FxPath path = new FxPath(), wide = new FxPath();
        FxAnchor mid = spot(who, 0, 1.0F, 0.5F), out = spot(who, 0, 1.0F, 8F), left = spot(who, -1.05F, -1.5F, 0.6F), right = spot(who, 1.05F, -1.5F, 0.6F);
        float k = fp ? 0.055F : 0.062F;
        float[] gone = {0};
        c.draw(48, (d, t, age) -> {
            if (!OpenScroll.reading(who) && age > 3) gone[0] += 0.15F;
            if (gone[0] >= 1 || !mid.resolve(d.partial(), p) || !out.resolve(d.partial(), a)) return;
            Vec3 at = p.pos(), n = a.pos().subtract(at);
            float in = Math.min(1, age / 8F), beat = Mth.frac(age / 13F), pulse = (1 - beat) * (1 - beat);
            FxDraw o = d.anchor(p.set(p.view, at.x, at.y, at.z).look(n.x, n.y, n.z));
            float grow = 0.35F + 0.65F * CoreCurve.smooth(age / 38F);
            o.quad(soak.frameAt(0.3F + 0.65F * grow).heat(0.55F + 0.25F * pulse).alpha(0.45F * in).erode(gone[0]), k * 3.6F * grow, k * 3.6F * grow);
            o.quad(ripple.frameAt(beat).erode(Math.max(gone[0], 0.02F)), k * 3.9F, k * 3.9F);
            o.billboard(halo.alpha(0.35F * in * (0.5F + 0.5F * pulse) * (1 - gone[0])), at, k * 4.2F, 0);
            for (int side = 0; side < 2; side++) {
                if (!(side == 0 ? left : right).resolve(d.partial(), b)) continue;
                Vec3 h = b.pos();
                for (int j = 0; j < 2; j++) {
                    path.clear();
                    wide.clear();
                    float head = Math.min(1, age / 7F);
                    for (int i = 0; i <= 12; i++) {
                        float q = i / 12F * head, sway = (float) Math.sin(q * Math.PI) * k * 0.9F * Mth.sin(q * 6 - age * 0.55F + j * 3.1F + side);
                        Vec3 v = h.lerp(at, q);
                        float w = k * 0.085F * (0.55F + 0.45F * Mth.sin(q * 9 - age * 1.1F)) * (1 - gone[0]);
                        path.add(v.x, v.y + sway, v.z + n.z * 0.02, w, 1);
                        wide.add(v.x, v.y + sway, v.z + n.z * 0.02, w * 2.4F, 0.7F);
                    }
                    o.ribbon(under, wide);
                    o.ribbon(thread, path);
                }
            }
        });
        float q = fp ? 0.4F : 1;
        for (FxAnchor h : new FxAnchor[] {left, right}) {
            c.emit("chakra_mote").ramp(ItemBrush.KI).glow(0.6F).bloom(0.5F).at(h).sphere(0.07F * q).upward(60).speed(0.004F * q, 0.018F * q).life(12, 22).size(0.022F * q + 0.004F, 0.04F * q + 0.004F).sizeCurve(Curve.BELL).rate(0.35F, 36);
        }
    }

    // ------------------------------------------------------------ 継ぎ合わせ

    /** 金継ぎ。切れ端の継ぎ目に金が走り、筆の円がひとつ閉じて、巻物が元の姿になる */
    private static void join(FxContext c) {
        if (!(c.entity() instanceof AbstractClientPlayer who)) return;
        boolean fp = FxAnchor.firstPerson(who);
        int rank = Mth.clamp((int) c.param(0, 0), 0, JutsuRank.values().length - 1);
        FxAnchor mid = c.bone("palms");
        FxPose p = new FxPose();
        float k = fp ? 0.36F : 1F;
        FxStyle seam = FxStyle.strip().ramp(ItemBrush.KINTSUGI).heat(1.0F).glow(0.55F).bloom(0.9F).soft(0).front(), dark = FxStyle.strip().ramp(ItemBrush.KINTSUGI).heat(0.12F).glow(0).bloom(0).soft(0).front();
        FxStyle circle = FxStyle.brushRing(0.84F, 0.10F).ramp(ItemBrush.KINTSUGI).heat(0.8F).glow(0.35F).bloom(0.6F).soft(0).front(), ink = FxStyle.brushRing(0.84F, 0.13F).ramp(ItemBrush.SUMI).glow(0).bloom(0).soft(0).front();
        FxStyle halo = FxStyle.glow().ramp(ItemBrush.KINTSUGI).heat(0.8F).bloom(0.6F).soft(0).front();
        int seed = c.random.nextInt(9999);
        c.draw(22, (d, t, age) -> {
            if (!mid.resolve(d.partial(), p)) return;
            Vec3 at = p.pos().add(0, fp ? 0.17 : 0.03, fp ? 0.10 : 0);
            FxDraw o = d.anchor(p);
            Vec3 r = o.right(), u = o.up();
            float gone = CoreCurve.smooth((age - 11) / 11F), run = CoreCurve.out(age / 5F);
            // 三片の継ぎ目に走る金
            for (int i = -1; i <= 1; i += 2) {
                Vec3 a = at.add(r.scale(i * 0.10 * k)).add(u.scale(0.24 * k)), b = at.add(r.scale(i * 0.07 * k)).add(u.scale((0.24 - 0.48 * run) * k));
                o.bolt(dark, a, b, 0.036F * k * (1 - gone), 0.30F, 0, seed + i);
                o.bolt(seam, a, b, 0.017F * k * (1 - gone), 0.30F, 1, seed + i);
            }
            float size = (0.26F + 0.10F * CoreCurve.out(age / 12F)) * k;
            o.billboard(ink.brush(CoreCurve.smooth(age / 7F), 0.7F).alpha(0.85F).erode(gone), at, size * 1.02F, 0);
            o.billboard(circle.brush(CoreCurve.smooth(age / 7F), 0.7F).erode(gone), at, size, 0);
            o.billboard(halo.alpha(0.45F * (float) Math.sin(Math.PI * Math.min(1, age / 11F))), at, size * 1.4F, 0);
            o.light(at, fp ? 2 : 4, 0xFFC862, 1.2F * (1 - t));
        });
        ItemBrush.scraps(c, 0.022F * k + 0.004F, 0.045F * k + 0.004F).at(mid).sphere(0.18F * k).outward().speed(0.02F * k, 0.07F * k).lift(0.03F * k).gravity(fp ? 0.002F : 0.008F).burst(9);
        c.emit("light_sparkle").ramp(ItemBrush.KINTSUGI).glow(0.8F).bloom(0.7F).at(mid).sphere(0.2F * k).upward(40).speed(0.008F * k, 0.035F * k).gravity(-0.0006F).life(14, 28).size(0.022F * k + 0.004F, 0.05F * k + 0.004F).sizeCurve(Curve.BELL).after(3).burst(6 + rank * 2);
    }

    // ------------------------------------------------------------ 兵糧丸

    /** 腹の底(丹田)から気が満ちる。足元に円相が走り、三筋の気が体に巻きついて昇る */
    private static void kiUp(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        Vec3 foot = foot(c, e);
        FxStyle enso = FxStyle.brushRing(0.86F, 0.12F).ramp(ItemBrush.KI).heat(0.72F).glow(0.3F).bloom(0.5F), ink = FxStyle.brushRing(0.86F, 0.15F).ramp(ItemBrush.SUMI).glow(0).bloom(0);
        FxStyle band = FxStyle.tile("flow", "noise").uvA(1.6F, 1).scrollA(-0.05F, 0).warp(0.3F).calm(0.55F).ramp(ItemBrush.KI).glow(0.3F).bloom(0.6F).edge(0.12F, 0.12F).edgeSoft(0.1F);
        FxStyle glow = FxStyle.glow().ramp(ItemBrush.KI).heat(0.7F).bloom(0.5F).soft(0);
        boolean fp = FxAnchor.firstPerson(e);
        if (fp) atHands(c, ItemBrush.KI);
        c.draw(34, (d, t, age) -> {
            float gone = CoreCurve.smooth((age - 20) / 14F), h = e.getBbHeight();
            d.decal(ink.brush(CoreCurve.out(age / 9F), 0.6F).alpha(0.7F).erode(gone), foot, 1.25F, 0, 1.2F);
            d.decal(enso.brush(CoreCurve.out(age / 9F), 0.6F).erode(gone), foot, 1.22F, 0, 1.2F);
            Vec3 at = e.getPosition(d.partial());
            for (int i = 0; i < 3; i++) {
                int q = i;
                float head = 1.4F * CoreCurve.out((age - q * 2) / 13F), tail = CoreCurve.smooth((age - 9 - q * 2) / 15F);
                d.at(at).rotY(q * 120 + age * 8).cloth(band.heat(1.25F), 24, 2, (u, v, o) -> {
                    float a = u * 4.6F, r = 0.62F - 0.20F * u + 0.04F * Mth.sin(u * 9 + age * 0.5F), w = 0.15F * (float) Math.sin(Math.PI * (0.06 + 0.94 * u));
                    o.set(Mth.sin(a) * r, 0.10F + (fp ? 0.75F : h + 0.25F) * u + (v - 0.5F) * 2 * w, Mth.cos(a) * r);
                    o.heat = 0.45F + 0.55F * u;
                    o.erode = Mth.clamp(Math.max((u - head) * 6 + 0.15F, (tail - u) * 5 + 0.1F), 0, 1);
                });
            }
            if (!fp) {
                float pulse = (float) Math.sin(Math.PI * Math.min(1, age / 16F));
                d.billboard(glow.alpha(0.5F * pulse), at.add(0, h * 0.52, 0), 0.34F + 0.18F * pulse, 0);
            }
            d.light(at.add(0, 1, 0), 4.5F, 0x7FD0CC, 1.1F * (1 - t));
        });
        c.emit("chakra_mote").ramp(ItemBrush.KI).glow(0.6F).bloom(0.5F).at(foot.add(0, 0.1, 0)).ring(0.85F, 0.4F).upward(10).speed(0.04F, 0.10F).gravity(-0.001F).life(16, 30).size(0.03F, 0.06F).sizeCurve(Curve.BELL).rate(1.2F, 14);
        c.emit("dust_kick").ramp(c.dustRamp(foot)).matte().soft(0.4F).at(foot.add(0, 0.1, 0)).ring(0.5F, 0.2F).outward().speed(0.05F, 0.10F).drag(0.88F).life(12, 20).size(0.14F, 0.24F).alpha(0.6F, Curve.PUFF).burst(7);
    }

    /** 一人称: 体に巻く気は目に入らないので、手元から粒を立ち昇らせる */
    private static void atHands(FxContext c, FxRamp ramp) {
        c.emit("chakra_mote").ramp(ramp).glow(0.5F).bloom(0.5F).at(c.bone("palms")).sphere(0.14F).upward(40).speed(0.006F, 0.022F).life(14, 26).size(0.016F, 0.032F).sizeCurve(Curve.BELL).rate(1.4F, 18);
    }

    // ------------------------------------------------------------ 薬

    private static void heal(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        switch ((int) c.param(0, 0)) {
            case 1 -> smelling(c, e);
            case 2 -> bandage(c, e);
            default -> salve(c, e);
        }
    }

    /** 塗り薬: 薬草の葉が体をひと巡りして、傷へ染みる */
    private static void salve(FxContext c, Entity e) {
        float h = e.getBbHeight(), w = e.getBbWidth();
        Vec3 foot = foot(c, e);
        boolean fp = FxAnchor.firstPerson(e);
        if (fp) atHands(c, HERB);
        FxStyle ring = FxStyle.sprite("water_ripple").ramp(HERB).heat(0.7F).glow(0.15F).bloom(0.3F);
        FxStyle band = FxStyle.tile("flow", "noise").uvA(1.3F, 1).scrollA(-0.03F, 0).warp(0.3F).calm(0.6F).ramp(HERB).heat(1.35F).glow(0.22F).bloom(0.5F).edge(0.16F, 0.12F).edgeSoft(0.1F);
        c.draw(30, (d, t, age) -> {
            for (int i = 0; i < 2; i++) d.decal(ring.frameAt(Mth.clamp((age - i * 7) / 22F, 0, 1)), foot, 0.9F + 0.2F * i, 0, 1.2F);
            float head = 1.3F * CoreCurve.out(age / 14F), tail = CoreCurve.smooth((age - 10) / 18F);
            d.at(e.getPosition(d.partial())).rotY(age * 7).cloth(band, 24, 2, (u, v, o) -> {
                float a = -u * 6.6F, r = w * 0.85F + 0.12F * Mth.sin(u * 3.1F);
                o.set(Mth.sin(a) * r, 0.12F + (fp ? 0.7F : h * 0.9F) * u + (v - 0.5F) * 0.36F * (float) Math.sin(Math.PI * (0.05 + 0.95 * u)), Mth.cos(a) * r);
                o.heat = 0.45F + 0.5F * u;
                o.erode = Mth.clamp(Math.max((u - head) * 6 + 0.12F, (tail - u) * 5 + 0.08F), 0, 1);
            });
        });
        for (String leaf : new String[] {"leaf_1", "leaf_3"}) c.emit(leaf).ramp(HERB).matte().at(foot.add(0, h * 0.25, 0)).ring(w, 0.2F).tangent().speed(0.04F, 0.08F).lift(0.045F).orbit(9).drag(0.96F).gravity(0.0005F).tumble().life(22, 36).size(0.045F, 0.075F).erode(Curve.of(0, 0, 0.7F, 0, 1, 1)).burst(5);
        c.emit("mizu_hikari").ramp(HERB).glow(0.7F).bloom(0.5F).body(e).upward(20).speed(0.008F, 0.03F).life(14, 26).size(0.03F, 0.055F).sizeCurve(Curve.BELL).after(8).burst(10);
    }

    /** 気付け薬: 鼻を突く湯気が顔の前で弾け、身に付いた悪いものが黒い滴になって落ちる */
    private static void smelling(FxContext c, Entity e) {
        boolean fp = FxAnchor.firstPerson(e);
        float h = e.getBbHeight();
        FxAnchor nose = fp ? ItemBrush.view(new Vec3(0.05, -0.20, -0.62)) : c.bone("mouth");
        float k = fp ? 0.45F : 1F;
        FxStyle star = FxStyle.sprite("hit_light").ramp(SALT).glow(0.35F).bloom(0.5F).soft(0).front();
        FxPose p = new FxPose();
        c.draw(9, (d, t, age) -> {
            if (nose.resolve(d.partial(), p)) d.anchor(p).billboard(star.frameAt(t), p.pos().add(p.view ? Vec3.ZERO : p.forward().scale(0.18)), 0.42F * k, 20);
        });
        c.emit("smoke_steam").ramp(SALT).matte().at(nose).sphere(0.05F * k).upward(28).speed(0.03F * k, 0.07F * k).drag(0.92F).life(16, 28).size(0.10F * k, 0.19F * k).sizeCurve(Curve.of(0, 0.4F, 1, 1.6F)).alpha(0.65F, Curve.PUFF).burst(7);
        c.emit("ink_drip").ramp(ItemBrush.SUMI).matte().body(e).outward().speed(0.04F, 0.10F).lift(0.04F).gravity(0.018F).life(18, 28).size(0.035F, 0.07F).slide().burst(14);
        c.emit("light_sparkle").ramp(SALT).glow(0.8F).bloom(0.5F).body(e).upward(30).speed(0.01F, 0.04F).life(14, 26).size(0.035F, 0.07F).sizeCurve(Curve.BELL).after(5).burst(8);
        if (!fp) c.draw(12, (d, t, age) -> d.at(e.getPosition(d.partial()).add(0, h * 0.55, 0)).wave(FxStyle.tile("wind", "noise").uvA(3, 1).ramp(SALT).glow(0.1F).edge(0, 0.3F).calm(0.5F).erode(0.25F + 0.75F * t), 0.4F + 0.9F * CoreCurve.out(t), 0.16F, 0.12F));
    }

    /** 包帯: 白い布が下から巻き上がり、きゅっと締まる */
    private static void bandage(FxContext c, Entity e) {
        float h = e.getBbHeight(), w = e.getBbWidth();
        FxStyle cloth = FxStyle.tile("noise").uvA(6, 0.7F).calm(0.75F).ramp(CLOTH).matte().edge(0.02F, 0.03F).edgeSoft(0.03F);
        c.draw(30, (d, t, age) -> {
            float head = 1.12F * CoreCurve.out(age / 13F), tight = CoreCurve.back((age - 11) / 5F), gone = CoreCurve.smooth((age - 19) / 11F);
            d.at(e.getPosition(d.partial())).rotY(age < 13 ? age * 14 : 182).cloth(cloth.erode(gone), 60, 2, (u, v, o) -> {
                float a = u * Mth.TWO_PI * 3.6F, loose = Math.max(0, 1 - (head - u) * 5) * 0.22F, r = w * (0.86F - 0.14F * Mth.clamp(tight, 0, 1.2F)) + loose;
                float y = h * (0.22F + 0.56F * u) + 0.03F * Mth.sin(a * 0.7F);
                o.set(Mth.sin(a) * r, y + (v - 0.5F) * 0.17F + loose * 0.5F, Mth.cos(a) * r);
                o.heat = 0.70F + 0.20F * Mth.sin(a + 0.8F) - (v < 0.1F ? 0.25F : 0);
                o.erode = u > head ? 1 : 0;
            });
        });
        c.after(12, () -> {
            c.emit("smoke_poof_small").ramp(CLOTH).matte().soft(0.3F).at(e.position().add(0, h * 0.5, 0)).ring(w * 0.8F, 0.2F).outward().speed(0.03F, 0.07F).drag(0.88F).life(10, 18).size(0.07F, 0.13F).alpha(0.6F, Curve.PUFF).burst(8);
            c.emit("mizu_hikari").ramp(CLOTH).glow(0.6F).bloom(0.4F).body(e).upward(20).speed(0.008F, 0.03F).life(12, 22).size(0.025F, 0.05F).sizeCurve(Curve.BELL).burst(7);
        });
    }
}
