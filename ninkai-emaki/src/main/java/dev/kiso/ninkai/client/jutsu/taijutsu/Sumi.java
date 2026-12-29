package dev.kiso.ninkai.client.jutsu.taijutsu;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.CombatState;
import net.minecraft.client.Minecraft;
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

    /** 墨の弧。熱い所（穂先の縁）だけ朱がのぞく */
    static final FxRamp SHUZUMI = FxRamp.stops(0F, 0x0B0A10, 0.40F, 0x1A1921, 0.56F, 0x35171A, 0.66F, 0xA2241C, 0.82F, 0xE2553A, 1F, 0xFFD6AC);
    /** 縁は墨、中は骨の白 */
    static final FxRamp KIBA = FxRamp.stops(0F, 0x0B0A10, 0.24F, 0x17161D, 0.30F, 0x6E5F50, 0.42F, 0xC4B698, 0.62F, 0xF3EAD6, 1F, 0xFFFDF6);
    /** 縁は墨、中は朱。歯茎・目 */
    static final FxRamp HAGUKI = FxRamp.stops(0F, 0x0B0A10, 0.24F, 0x17161D, 0.30F, 0x5A1012, 0.48F, 0xAE281E, 0.72F, 0xDF5238, 1F, 0xFFB98C);

    /** 筆の跡。毛の筋に沿って掠れる */
    static FxStyle brush(FxRamp ramp) {
        return FxStyle.tile("fude").uvA(0.9F, 0.55F).calm(0.45F).ramp(ramp).heat(1.6F).glow(0).bloom(0).lit(0.25F).edge(0.06F, 0.02F).edgeSoft(0.06F).soft(0);
    }

    /** 模様をほとんど見せない塗り（牙・歯茎） */
    static FxStyle paint(FxRamp ramp) {
        return FxStyle.tile("fude").uvA(0.5F, 0.4F).calm(0.86F).ramp(ramp).heat(1.6F).glow(0).bloom(0).lit(0.30F).edgeSoft(0.06F).soft(0);
    }

    interface Line {
        Vec3 at(float u);
    }

    interface Num {
        float at(float u);
    }

    /** 帯の断面 {位置 -1..1, 熱}。外の2列が墨の縁になる */
    private static final float[] RIM = {-1, -0.70F, -0.62F, 0, 0.62F, 0.70F, 1}, RIM_HEAT = {0.10F, 0.24F, 0.52F, 1.0F, 0.80F, 0.24F, 0.10F};
    private static final float[] FLAT = {-1, -0.4F, 0.3F, 0.72F, 1}, FLAT_HEAT = {0.30F, 0.34F, 0.42F, 0.78F, 0.62F};

    /** カメラへ向いた、太さの変わる一筆。rim=墨の縁取りあり */
    static void stroke(FxDraw d, FxStyle s, int n, boolean rim, Line line, Num width, Num erode) {
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), o = line.at(0.5F);
        float[] at = rim ? RIM : FLAT, heat = rim ? RIM_HEAT : FLAT_HEAT;
        Vec3[] p = new Vec3[n + 1], q = new Vec3[n + 1];
        for (int i = 0; i <= n; i++) p[i] = line.at(i / (float) n);
        for (int i = 0; i <= n; i++) {
            Vec3 t = p[Math.min(n, i + 1)].subtract(p[Math.max(0, i - 1)]);
            q[i] = t.cross(cam.subtract(p[i])).normalize().scale(width.at(i / (float) n));
        }
        d.at(o).cloth(s, n, at.length - 1, (u, v, c) -> {
            int i = Math.round(u * n), j = Math.round(v * (at.length - 1));
            Vec3 x = p[i].subtract(o).add(q[i].scale(at[j]));
            c.set((float) x.x, (float) x.y, (float) x.z);
            c.heat = heat[j];
            c.erode = erode == null ? 0 : erode.at(u);
        });
    }

    static boolean held(Entity e) {
        return e instanceof LivingEntity l && CombatState.stiff(l);
    }

    /** 筆で一息に引いた三日月。局所の XZ 面、角度 0=正面 正=右。head=筆の先(0..1) gone=尾から乾いて消える量 */
    static void crescent(FxDraw d, FxStyle ink, float r, float width, float from, float to, float head, float gone) {
        float a0 = Mth.lerp(Math.max(0, gone * 0.6F), from, to), a1 = Mth.lerp(head, from, to);
        if (Math.abs(a1 - a0) < 4) return;
        float w = width * (1 - gone * 0.35F);
        int n = Math.max(8, (int) (Math.abs(a1 - a0) / 8));
        d.cloth(ink.erode(gone * 0.55F), n, 4, (u, v, o) -> {
            float a = Mth.lerp(u, a0, a1) * Mth.DEG_TO_RAD, body = (float) Math.pow(Math.sin(Math.PI * Math.min(1, u * 0.80F + 0.04F)), 0.7), x = FLAT[Math.round(v * 4)] * 0.5F + 0.5F;
            float rr = r - w * body * (1 - x);
            // 横から見ても線にならないよう、内へ向かって反らせる
            o.set(-Mth.sin(a) * rr, (1 - x) * w * body * 0.85F, Mth.cos(a) * rr);
            o.heat = FLAT_HEAT[Math.round(v * 4)] * (0.55F + 0.6F * u);
            // 尾と内側は掠れて紙が見える
            o.erode = Mth.clamp((1 - u) * (1 - u) * 0.60F + (1 - x) * 0.24F * (1 - 0.6F * u) - 0.10F + gone * (1 - u) * 0.6F, 0, 1);
        });
    }

    /** 打点の星。骨の白に墨の縁の筆を、長さも向きも不揃いに八方へ跳ねさせる */
    static void star(FxContext c, Vec3 at, float size, float life) {
        FxStyle ivory = paint(KIBA).glow(0.18F).bloom(0.2F).bias(0.6F);
        int n = 9 + c.random.nextInt(3);
        float[] turn = new float[n], len = new float[n];
        float base = c.rand(0, 6.28F);
        for (int i = 0; i < n; i++) {
            turn[i] = base + (i + c.rand(-0.32F, 0.32F)) * 6.28F / n;
            len[i] = i % 3 == 0 ? c.rand(1.0F, 1.4F) : c.rand(0.5F, 0.8F);
        }
        c.draw(Mth.ceil(life), (d, t, age) -> {
            float k = age / life;
            if (k >= 1) return;
            var cam = Minecraft.getInstance().gameRenderer.getMainCamera();
            Vec3 left = new Vec3(cam.getLeftVector()), up = new Vec3(cam.getUpVector());
            // 1コマ目から開ききり、根元から痩せて先だけが飛ぶ
            // 目の前で開く時は小さく。相手の姿を隠さない
            float open = (0.8F + 0.35F * CoreCurve.out(age / 1.2F)) * Math.min(1, 0.30F * (float) cam.getPosition().distanceTo(at) / size), tail = 0.75F * CoreCurve.smooth((age - 0.8F) / (life - 0.8F));
            ivory.erode(CoreCurve.in(k) * 0.7F);
            for (int i = 0; i < n; i++) {
                Vec3 dir = left.scale(Mth.cos(turn[i])).add(up.scale(Mth.sin(turn[i])));
                float l = size * len[i] * open, w = size * 0.17F * (1 - 0.6F * tail);
                stroke(d, ivory, 6, true, u -> at.add(dir.scale(l * Mth.lerp(u, tail, 1))), u -> w * (float) Math.pow(Math.max(0, 1 - u * 0.97F), 0.8), null);
            }
        });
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
        star(c, at, size * (heavy ? 1.25F : 0.95F), heavy ? 4.5F : 3.2F);
        // 墨の粒は打った向きへ抜ける
        c.emit("water_droplet").ramp(INK).matte().lit(0.3F).at(at).sphere(0.12F).dir(dir.add(0, 0.25, 0), heavy ? 46 : 38).speed(0.14F, heavy ? 0.62F : 0.4F).gravity(0.04F).drag(0.93F)
            .life(8, heavy ? 22 : 14).size(size * 0.05F, size * 0.15F).sizeCurve(Curve.SHRINK).rotation(0, 360).streak(0.7F).pickFrame().burst(heavy ? 16 : 7);
    }

    /** 打った向きに直交して開く、押し縮められた空気の輪 */
    static void ring(FxContext c, int delay, Vec3 at, Vec3 dir, float from, float to, float push, int life, float alpha) {
        FxStyle ring = FxStyle.sprite("wind_ring").ramp(WASHI).glow(0.08F).bloom(0.05F).lit(0.35F).soft(0);
        c.draw(delay, life, (d, t, age) -> {
            float k = CoreCurve.out(t), r = from + (to - from) * k;
            d.at(at.add(dir.scale(push * k))).face(dir).quad(ring.frameAt(0.30F + 0.45F * t).alpha(alpha).erode(t * t), r, r);
        });
        c.draw(delay, 3, (d, t, age) -> d.warpRing(at.add(dir.scale(push * t * 0.5)), to * 1.2F, 0.25F + t * 0.6F, 0.18F, 0.13F * alpha * (1 - t)));
    }

    /** 爪先と踵が蹴った土 */
    static void kickDust(FxContext c, Vec3 ground, Vec3 dir, float s, int n) {
        FxRamp dust = c.dustRamp(ground);
        c.emit("smoke_poof_b").ramp(dust).matte().soft(0.4F).at(ground.add(0, 0.12, 0)).ring(0.25F * s, 0.2F).dir(dir.add(0, 0.35, 0), 34).speed(0.06F, 0.22F * s).drag(0.84F).life(12, 24)
            .size(0.20F * s, 0.42F * s).sizeCurve(Curve.of(0, 0.45F, 0.35F, 1, 1, 1.25F)).erode(Curve.of(0, 0, 0.5F, 0.15F, 1, 1)).rotation(-50, 50).burst(n);
        c.emit("rock_pebble").ramp(dust).matte().at(ground.add(0, 0.08, 0)).ring(0.2F, 0.3F).dir(dir.add(0, 0.7, 0), 30).speed(0.1F, 0.26F * s).gravity(0.045F).drag(0.98F).bounce(0.4F)
            .life(12, 24).size(0.025F, 0.06F).playSpeed().randomStart().burst(n);
    }

    /** 牙1本。根元 root から tip へ、bow の向きに反る。墨で縁取った骨の白に、根元だけ朱の歯茎 */
    static void fang(FxDraw d, FxStyle ivory, FxStyle gum, Vec3 root, Vec3 tip, Vec3 bow, float width) {
        Line l = u -> root.lerp(tip, u).add(bow.scale(Math.sin(Math.PI * Mth.clamp(u, 0, 1)) * 0.9));
        stroke(d, ivory, 10, true, l, u -> width * (float) Math.pow(Math.max(0, 1 - u * 0.985F), 0.62) * Math.min(1, 0.35F + u * 9), null);
        if (gum != null) stroke(d, gum, 4, true, u -> l.at(-0.06F + u * 0.30F), u -> width * (1.16F - 0.16F * u) * (float) Math.sqrt(Math.min(1, 0.03F + u * 3.2F)), u -> Mth.clamp((u - 0.45F) * 1.5F, 0, 0.8F));
    }
}
