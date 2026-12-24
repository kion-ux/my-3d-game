package dev.kiso.ninkai.client.jutsu.taijutsu;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.CombatState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 体術の画材。墨の弧・飛沫・朱の一瞬・空気の輪。光らせず、紙に描いた絵として見せる */
final class Sumi {
    static final Vec3 UP = new Vec3(0, 1, 0);
    static final FxRamp INK = FxRamp.stops(0F, 0x0B0A10, 0.35F, 0x17161D, 0.7F, 0x2C2A35, 0.9F, 0x55505F, 1F, 0x8A8494);
    /** 薄墨。弧の内側のかすれ */
    static final FxRamp USUZUMI = FxRamp.stops(0F, 0x2A2832, 0.4F, 0x5D5964, 0.7F, 0x9A948F, 1F, 0xDDD5C2);
    static final FxRamp SHU = FxRamp.stops(0F, 0x5A0F12, 0.3F, 0xA8261E, 0.6F, 0xD9432E, 0.85F, 0xF2825A, 1F, 0xFFE2BE);
    /** 和紙の白。牙・風 */
    static final FxRamp WASHI = FxRamp.stops(0F, 0x8E7C68, 0.3F, 0xCDBFA4, 0.55F, 0xEDE3CC, 0.8F, 0xFBF6E8, 1F, 0xFFFFFF);

    private Sumi() {}

    static FxStyle brush(FxRamp ramp) {
        return FxStyle.tile("slash", "noise").uvA(1, 1).uvB(2.2F, 0.7F).calm(0.35F).ramp(ramp).heat(1).glow(0).bloom(0).lit(0.25F).edge(0.16F, 0.12F).edgeSoft(0.12F).soft(0);
    }

    /** 牙の肌。模様はほとんど見せず、筆の掠れだけ残す */
    static FxStyle bone(FxRamp ramp) {
        return FxStyle.tile("noise", "slash").uvA(0.8F, 0.5F).uvB(1, 1).calm(0.82F).ramp(ramp).heat(1).glow(0).bloom(0).lit(0.35F).edge(0.02F, 0.10F).edgeSoft(0.10F).soft(0);
    }

    static boolean held(Entity e) {
        return e instanceof LivingEntity l && CombatState.stiff(l);
    }

    /** 筆で一息に引いた三日月。局所の XZ 面。head=筆の先(0..1) gone=尾から乾いて消える量 */
    static void crescent(FxDraw d, FxStyle ink, FxStyle core, float r, float width, float from, float to, float head, float gone) {
        float a0 = Mth.lerp(Math.max(0, gone * 0.85F), from, to), a1 = Mth.lerp(head, from, to);
        if (Math.abs(a1 - a0) < 3) return;
        float w = width * (1 - gone * 0.55F);
        d.slash(ink.erode(gone * 0.8F), r - w, r, a0, a1);
        // 朱の細い芯は先の方だけに乗る
        d.slash(core.erode(Math.min(1, 0.05F + gone * 1.3F)), r - w * 0.34F, r - w * 0.08F, Mth.lerp(0.35F, a0, a1), a1);
    }

    /** 打点の一瞬。1コマ目だけ墨の大きな飛沫、その中に朱、すぐ点になって散る */
    static void flash(FxContext c, Vec3 at, Vec3 dir, float size, boolean heavy) {
        FxStyle ink = FxStyle.sprite("ink_splash_" + (1 + c.random.nextInt(5))).ramp(INK).glow(0).bloom(0).soft(0).bias(0.35F);
        FxStyle shu = FxStyle.sprite("blast_flash").ramp(SHU).glow(0.15F).bloom(0.2F).soft(0).bias(0.5F);
        FxStyle paper = FxStyle.sprite("blast_flash").ramp(WASHI).glow(0.25F).bloom(0.35F).soft(0).bias(0.65F);
        float rot = c.rand(0, 360);
        c.draw(heavy ? 7 : 5, (d, t, age) -> d.billboard(ink.frameAt(Math.min(0.97F, 0.35F + t * 0.6F)).erode(CoreCurve.in((age - 1.5F) / (heavy ? 5.5F : 3.5F))), at, size * (1.05F + 0.25F * CoreCurve.out(t)), rot));
        c.draw(heavy ? 4 : 3, (d, t, age) -> {
            d.billboard(shu.frameAt(0.10F + t * 0.85F), at, size * (0.95F + 0.2F * t), rot + 40);
            if (age < 1.6F) d.billboard(paper.frameAt(0.10F + t * 0.8F), at, size * 0.55F, rot + 15);
        });
        // 墨の粒は打った向きへ抜ける
        c.emit("ink_drip").ramp(INK).matte().lit(0.3F).at(at).sphere(0.12F).dir(dir.add(0, 0.25, 0), heavy ? 46 : 38).speed(0.14F, heavy ? 0.62F : 0.4F).gravity(0.04F).drag(0.93F)
            .life(8, heavy ? 22 : 14).size(size * 0.05F, size * 0.15F).sizeCurve(Curve.SHRINK).rotation(0, 360).streak(0.7F).pickFrame().burst(heavy ? 16 : 7);
    }

    /** 打った向きに直交して開く、押し縮められた空気の輪 */
    static void ring(FxContext c, int delay, Vec3 at, Vec3 dir, float from, float to, float push, int life, float alpha) {
        FxStyle ring = FxStyle.sprite("wind_ring").ramp(WASHI).glow(0.08F).bloom(0.05F).lit(0.35F).soft(0);
        c.draw(delay, life, (d, t, age) -> {
            float k = CoreCurve.out(t), r = from + (to - from) * k;
            d.at(at.add(dir.scale(push * k))).face(dir).quad(ring.frameAt(0.30F + 0.45F * t).alpha(alpha).erode(t * t), r, r);
        });
        c.draw(delay, life, (d, t, age) -> d.warpRing(at.add(dir.scale(push * t)), to * 1.35F, t * 0.9F, 0.2F, 0.75F * alpha * (1 - t)));
    }

    /** 爪先と踵が蹴った土 */
    static void kickDust(FxContext c, Vec3 ground, Vec3 dir, float s, int n) {
        FxRamp dust = c.dustRamp(ground);
        c.emit("smoke_poof_b").ramp(dust).matte().soft(0.4F).at(ground.add(0, 0.12, 0)).ring(0.25F * s, 0.2F).dir(dir.add(0, 0.35, 0), 34).speed(0.06F, 0.22F * s).drag(0.84F).life(12, 24)
            .size(0.20F * s, 0.42F * s).sizeCurve(Curve.of(0, 0.45F, 0.35F, 1, 1, 1.25F)).erode(Curve.of(0, 0, 0.5F, 0.15F, 1, 1)).rotation(-50, 50).burst(n);
        c.emit("rock_pebble").ramp(dust).matte().at(ground.add(0, 0.08, 0)).ring(0.2F, 0.3F).dir(dir.add(0, 0.7, 0), 30).speed(0.1F, 0.26F * s).gravity(0.045F).drag(0.98F).bounce(0.4F)
            .life(12, 24).size(0.025F, 0.06F).playSpeed().randomStart().burst(n);
    }

    /** 牙1本。根元 root から tip へ、bow の向きに反る。墨で縁取った和紙の白 */
    static void fang(FxDraw d, FxPath p, FxStyle ink, FxStyle ivory, FxStyle gum, Vec3 root, Vec3 tip, Vec3 bow, float width, float grown) {
        int n = 12;
        for (int layer = 0; layer < 3; layer++) {
            p.clear();
            float from = layer == 1 ? 0.04F : -0.04F, to = layer == 0 ? 1.06F : layer == 1 ? 0.94F : 0.30F;
            for (int i = 0; i <= n; i++) {
                float u = Mth.lerp(i / (float) n, from, to), g = u * grown;
                double b = Math.sin(Math.PI * Mth.clamp(g, 0, 1)) * 0.9;
                float w = width * (float) Math.pow(Math.max(0, 1 - u * (layer == 0 ? 0.94F : 1.05F)), 0.72);
                Vec3 q = root.lerp(tip, g).add(bow.scale(b));
                p.add(q.x, q.y, q.z, layer == 0 ? w + width * 0.24F : layer == 1 ? w * 0.92F : w * 0.95F, 1);
            }
            d.ribbon(layer == 0 ? ink : layer == 1 ? ivory : gum, p);
        }
    }
}
