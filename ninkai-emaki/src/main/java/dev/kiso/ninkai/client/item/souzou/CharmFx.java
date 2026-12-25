package dev.kiso.ninkai.client.item.souzou;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxGlyph;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.item.ItemBrush;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 印籠・勾玉・指貫を使った時の光 */
final class CharmFx {
    /** 翡翠の灯り */
    static final FxRamp HISUI = FxRamp.stops(0F, 0x06261F, 0.35F, 0x1F7A62, 0.68F, 0x7FE0B8, 1F, 0xF0FFF4);
    private static final String ZODIAC = "子丑寅卯辰巳午未申酉戌亥";
    /** 印籠の段が開いた時刻(ゲームのtick) */
    static final Map<LivingEntity, Long> CLICK = new WeakHashMap<>();

    private CharmFx() {}

    static void register() {
        FxRegistry.register("souzou/inrou", CharmFx::inrou);
        FxRegistry.register("souzou/magatama", CharmFx::magatama);
        FxRegistry.register("souzou/yubinuki", CharmFx::yubinuki);
    }

    private static FxAnchor hand(FxContext c) {
        return c.bone(c.param(1, 0) > 0 ? "hand_l" : "hand_r");
    }

    // ------------------------------------------------------------ 印籠

    private static void inrou(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        boolean up = c.param(0, 1) > 0, title = c.param(1, 0) > 0, fp = FxAnchor.firstPerson(e);
        CLICK.put(e, e.level().getGameTime());
        FxRamp r = up ? ItemBrush.KINTSUGI : ItemBrush.SUMI;
        // 足元から立つ（下がる時は沈む）輪。五段ぶんの細い帯
        FxStyle band = FxStyle.tile("fude", "noise").uvA(3, 1).uvB(5, 1).scrollA(up ? 0.02F : -0.02F, 0).warp(0.25F).ramp(r).glow(up ? 0.5F : 0).bloom(up ? 0.6F : 0).lit(up ? 0 : 0.4F).edge(0, 0.3F).edgeSoft(0.3F).soft(0.2F);
        int n = 5;
        c.draw(18, (d, t, age) -> {
            Vec3 at = e.getPosition(d.partial());
            for (int i = 0; i < n; i++) {
                float k = Mth.clamp((age - i * 1.3F) / 11F, 0, 1);
                if (k <= 0 || k >= 1) continue;
                // 印籠の五段のように、足元から昇って一段ずつ高さを変えて止まる
                float y = (up ? CoreCurve.out(k * 1.5F) * (0.12F + (n - i) * 0.225F) : 1 - CoreCurve.smooth(k)) * (e.getBbHeight() + (up ? 0.1F : 0.5F)), rad = (title ? 0.98F : 0.82F) + (up ? 0.03F : 0.12F) * i;
                d.at(at.add(0, y, 0)).cylinder(band.erode(k * k).alpha(fp ? 0.5F : 0.95F), rad, rad * 1.03F, up ? 0.20F : 0.13F);
            }
            if (up) d.light(at.add(0, 1, 0), 5, 0xFFD070, (title ? 2.6F : 1.5F) * (1 - t));
        });
        if (up) {
            c.emit("fire_ember").ramp(ItemBrush.KINTSUGI).glow(0.85F).bloom(0.7F).ring(0.8F, 0.2F).upward(10).speed(0.06F, 0.16F).drag(0.95F).life(12, 24).size(0.018F, 0.04F).sizeCurve(Curve.SHRINK).burst(title ? 34 : 14);
            Stage.shine(() -> e.position().add(0, 0.2, 0), 5, 0xFFC860, title ? 0.9F : 0.5F, 1, 2, 8);
        } else {
            c.emit("ink_cloud").ramp(ItemBrush.SUMI).matte().ring(0.6F, 0.2F).outward().speed(0.01F, 0.04F).gravity(0.004F).life(12, 22).size(0.08F, 0.18F).alpha(0.6F, Curve.BELL).burst(10);
        }
        // 頭上に「昇」（下がる時は「降」）の一字が立つ
        FxStyle back = FxStyle.ghost(NamePaper.ji(up ? "noboru" : "kudaru")).ramp(ItemBrush.SUMI).glow(0).soft(0).lit(0).bias(0.02F), ji = FxStyle.ghost(NamePaper.ji(up ? "noboru" : "kudaru")).ramp(up ? ItemBrush.KINTSUGI : ItemBrush.SHU).glow(up ? 0.22F : 0.1F).bloom(up ? 0.6F : 0.2F).soft(0).lit(0).bias(0.08F);
        Vec3 fore = Vec3.directionFromRotation(0, e.getYRot());
        c.draw(3, title ? 26 : 20, (d, t, age) -> {
            float in = CoreCurve.back(Math.min(1, age / 4.5F)), out = CoreCurve.in((t - 0.6F) / 0.4F), size = (title ? 0.95F : 0.74F) * in * (fp ? 0.62F : 1);
            Vec3 at = e.getPosition(d.partial()).add(0, (fp ? e.getEyeHeight() + 0.62 : e.getBbHeight() + 1.05) + (up ? 0.35 : -0.30) * CoreCurve.out(t), 0).add(fp ? fore.scale(2.5) : Vec3.ZERO);
            d.billboard(back.erode(out).alpha(0.9F), at, size * 1.10F, 0);
            d.billboard(ji.erode(out).heat((up ? 0.92F : 1.1F) - 0.25F * t), at, size, 0);
        });
        if (!title || !up) return;
        FxStyle rays = FxStyle.spokes(20, 0.2F, 0.9F).ramp(ItemBrush.KINTSUGI).glow(1).bloom(0.6F).soft(0).bias(-0.4F);
        if (!fp) c.draw(14, (d, t, age) -> d.billboard(rays.turn(age * 0.06F).alpha(0.5F * (1 - t)), e.getPosition(d.partial()).add(0, 1.2, 0), 0.9F + 1.5F * CoreCurve.out(t), 0));
    }

    // ------------------------------------------------------------ 勾玉

    private static void magatama(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        boolean on = c.param(0, 0) > 0, fp = FxAnchor.firstPerson(e);
        FxAnchor at = hand(c);
        float k = fp ? 0.30F : 1;
        FxPose p = new FxPose();
        FxStyle halo = FxStyle.glow().ramp(HISUI).bloom(0.6F).soft(0), ring = FxStyle.brushRing(0.82F, 0.06F).ramp(HISUI).glow(0.6F).bloom(0.7F).soft(0);
        c.draw(on ? 6 : 1, 14, (d, t, age) -> {
            if (!at.resolve(d.partial(), p)) return;
            Vec3 v = p.pos().add(d.anchor(p).up().scale((fp ? 0.18 : 0.30)));
            float g = on ? CoreCurve.out(t) : 1 - CoreCurve.smooth(t);
            var o = d.anchor(p);
            o.billboard(halo.alpha(0.6F * (1 - t)), v, (0.35F + 0.35F * g) * k, 0);
            o.billboard(ring.brush(0.55F, 0.45F).erode(on ? t * t : t), v, (0.12F + 0.50F * g) * k, age * 14);
            d.light(e.getPosition(d.partial()).add(0, 1.3, 0), 5, 0x7FE8C0, 1.8F * (1 - t));
        });
        // 気が足元から立ち昇って勾玉へ
        if (on && !fp) c.emit("fire_ember").ramp(HISUI).glow(0.85F).bloom(0.7F).ring(0.9F, 0.3F).upward(20).speed(0.02F, 0.06F).attract(() -> {
            return at.resolve(1, p) ? p.pos() : e.position();
        }, 0.02F, 0.2F).orbit(6).life(12, 20).size(0.02F, 0.04F).rate(4, 7);
        if (on) Stage.shine(() -> e.position().add(0, 1.2, 0), 4, 0x7FE8C0, 0.6F, 5, 3, 10);
    }

    // ------------------------------------------------------------ 指貫

    private static void yubinuki(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        boolean on = c.param(0, 0) > 0, fp = FxAnchor.firstPerson(e);
        FxAnchor at = hand(c);
        float k = fp ? 0.34F : 1;
        FxPose p = new FxPose();
        FxStyle ink = FxStyle.sprite("glyph").ramp(ItemBrush.SUMI).glow(0).soft(0).front(), lit = FxStyle.sprite("glyph").ramp(ItemBrush.KINTSUGI).glow(0.4F).bloom(0.8F).soft(0).front().bias(0.02F);
        // 十二の印が一つずつ灯って輪になり、指貫へ吸い込まれる（消す時は逆に散る）
        c.draw(3, 16, (d, t, age) -> {
            if (!at.resolve(d.partial(), p)) return;
            var o = d.anchor(p);
            Vec3 v = p.pos().add(o.up().scale(fp ? 0.16 : 0.32));
            float shut = on ? CoreCurve.in((age - 8) / 6F) : 0, away = on ? 0 : CoreCurve.out(age / 12F);
            for (int i = 0; i < 12; i++) {
                float a = on ? Mth.clamp((age - i * 0.45F) / 2F, 0, 1) : 1 - t;
                if (a <= 0) continue;
                float ang = (i * 30 - 200 * CoreCurve.out(age / 12F)) * Mth.DEG_TO_RAD, r = (0.66F * (1 - shut) + 0.45F * away + 0.06F) * k, s = 0.165F * k * (1 - 0.6F * shut) * (1 + 0.5F * Math.max(0, 1 - Math.abs(age - i * 0.45F - 1.5F) / 1.5F));
                int f = Math.max(0, FxGlyph.ORDER.indexOf(ZODIAC.charAt(i)));
                Vec3 q = v.add(o.right().scale(Mth.sin(ang) * r)).add(o.up().scale(Mth.cos(ang) * r));
                o.billboard(ink.frame(f).alpha(0.8F).erode(1 - a), q, s * 1.34F, 0);
                o.billboard(lit.frame(f).heat(0.72F + 0.25F * a).erode(1 - a), q, s, 0);
            }
            if (on) d.light(e.getPosition(d.partial()).add(0, 1.3, 0), 4, 0xFFD88A, 1.4F * (1 - t));
        });
    }
}
