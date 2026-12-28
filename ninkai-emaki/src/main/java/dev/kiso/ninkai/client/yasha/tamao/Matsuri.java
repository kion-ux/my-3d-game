package dev.kiso.ninkai.client.yasha.tamao;

import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.entity.yasha.tamao.TamaoShibai;
import javax.annotation.Nullable;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 祭りの夜の飾り。屋台と幟が場をぐるりと囲み、四隅の櫓に提灯の綱が渡る。遠くの空では、花火が上がりつづける */
final class Matsuri {
    private static final FxRamp TOU = FxRamp.stops(0F, 0x5A1406, 0.30F, 0xC4501A, 0.62F, 0xFFA544, 0.85F, 0xFFDC96, 1F, 0xFFF8E4), TOU_AKA = FxRamp.stops(0F, 0x3A0408, 0.35F, 0xB01C1C, 0.65F, 0xFF5A3A, 0.88F, 0xFFB48A, 1F, 0xFFF0E0),
        TSUNA = FxRamp.stops(0F, 0x1A1210, 0.5F, 0x6A5440, 1F, 0xC8AE88);
    private static final double YATAI_R = 18.4, YAGURA_R = 15.5;

    private final TamaButai b;
    private final FxModel[] yatai = {new FxModel("yasha/yatai_a"), new FxModel("yasha/yatai_b")};
    private final FxModel nobori = new FxModel("yasha/nobori").wind(0.9F);
    private final Vec3[] mise = new Vec3[8], hata = new Vec3[12], sumi = new Vec3[4];
    private final float[] miseYaw = new float[8], hataYaw = new float[12];
    @Nullable private FxNode node, tooi;
    /** 灯の入り具合 0..1。順に灯り、順に消える */
    private float hi, hiTo;
    private float hayasa = 0.02F;
    private int hiraku;

    Matsuri(TamaButai b) {
        this.b = b;
    }

    /** 地の高さ */
    static Vec3 chi(TamaButai b, Vec3 p) {
        double y = Targets.groundY(b.who.level(), p.x, b.who.home().y + 1, p.z, 6, 10);
        return new Vec3(p.x, Double.isNaN(y) ? b.who.home().y : y, p.z);
    }

    void tateru(float now) {
        if (node != null && node.alive()) return;
        Vec3 h = b.who.home();
        for (int i = 0; i < 8; i++) {
            double a = Math.toRadians(90 * (i / 2) + (i % 2 == 0 ? -17 : 17));
            mise[i] = chi(b, h.add(Math.sin(a) * YATAI_R, 0, Math.cos(a) * YATAI_R));
            miseYaw[i] = (float) Math.toDegrees(a) + 180;
        }
        for (int i = 0; i < 12; i++) {
            double a = Math.toRadians(90 * (i / 3) + new int[] {-30, 0, 30}[i % 3]);
            hata[i] = chi(b, h.add(Math.sin(a) * (YATAI_R + (i % 3 == 1 ? 1.2 : 0)), 0, Math.cos(a) * (YATAI_R + (i % 3 == 1 ? 1.2 : 0))));
            hataYaw[i] = (float) Math.toDegrees(a) + 180 + 25 * (Hi.hash(i) - 0.5F);
        }
        for (int i = 0; i < 4; i++) {
            double a = Math.PI / 4 + i * Math.PI / 2;
            sumi[i] = chi(b, h.add(Math.cos(a) * YAGURA_R, 0, Math.sin(a) * YAGURA_R)).add(0, TamaoShibai.YAGURA - 1.2, 0);
        }
        hi = hiTo = now;
        node = b.fx(h, Hi.UP).draw(-1, (d, t, a) -> draw(d, a));
    }

    void tomosu(float to, int ticks) {
        hiTo = to;
        hayasa = 1F / Math.max(1, ticks);
    }

    void tatamu() {
        if (node != null) node.kill();
        if (tooi != null) tooi.kill();
        node = tooi = null;
    }

    void tick() {
        hi = Mth.approach(hi, hiTo, hayasa);
    }

    private static boolean mieru(Vec3 p, double r) {
        Camera c = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 v = p.subtract(c.getPosition());
        return v.length() < r * 2 || v.x * c.getLookVector().x() + v.y * c.getLookVector().y() + v.z * c.getLookVector().z() > -r;
    }

    private void draw(FxDraw d, float a) {
        for (int i = 0; i < 8; i++) {
            float on = CoreCurve.clamp(hi * 8 - i), deru = CoreCurve.back(CoreCurve.clamp(on * 1.4F));
            if (on <= 0 || !mieru(mise[i], 4)) continue;
            FxModel m = yatai[i % 2];
            d.at(mise[i]).litFrom(mise[i].add(0, 1.6, 0)).rotY(miseYaw[i]).scale(1, Math.max(0.02F, deru), 1);
            float yure = 0.9F + 0.1F * Hi.hash((int) (a * 0.5F) + i * 31);
            m.draw(d, 1.0F, m.plain().lit(0.45F).glow(0.10F + 0.26F * on * yure).solid(true));
            Vec3 f = Vec3.directionFromRotation(0, -miseYaw[i]), h = mise[i].add(f.scale(1.3)).add(0, 2.4, 0);
            d.billboard(FxStyle.glow().ramp(TOU).heat(0.9F).glow(0.8F).bloom(0.6F).alpha(0.32F * on * yure).soft(1), h, 1.9F, 0);
            if (i % 2 == 0) d.light(h, 8.5F, 0xFFB060, 1.1F * on * yure);
        }
        for (int i = 0; i < 12; i++) {
            float on = CoreCurve.clamp(hi * 12 - i);
            if (on <= 0 || !mieru(hata[i], 4)) continue;
            d.at(hata[i]).litFrom(hata[i].add(0, 2, 0)).rotY(hataYaw[i]).scale(1, Math.max(0.02F, CoreCurve.back(on)), 1);
            nobori.draw(d, 0.82F, nobori.plain().lit(0.55F).glow(0.12F * on).solid(true));
        }
        for (int i = 0; i < 4; i++) tsuna(d, sumi[i], sumi[(i + 1) % 4], i, a);
        // 提灯の明かりが、場の真ん中まで届く
        if (hi > 0) d.light(b.who.home().add(0, 6.5, 0), 26, 0xFFC890, 1.1F * hi);
    }

    /** 櫓から櫓へ、提灯の綱 */
    private void tsuna(FxDraw d, Vec3 p, Vec3 q, int k, float a) {
        float all = CoreCurve.clamp(hi * 4 - k);
        if (all <= 0) return;
        FxPath s = new FxPath();
        Vec3 r = new Vec3(q.z - p.z, 0, p.x - q.x).normalize();
        int n = 13;
        for (int j = 0; j <= n * 2; j++) {
            float u = j / (n * 2F);
            s.add(p.lerp(q, u).add(0, -2.6 * 4 * u * (1 - u), 0).add(r.scale(0.22 * Mth.sin(a * 0.05F + k) * 4 * u * (1 - u))), 0.030F);
        }
        d.ribbon(FxStyle.strip().ramp(TSUNA).glow(0.05F).lit(0.6F).edge(0, 0.15F).solid(true).soft(0), s);
        for (int j = 0; j < n; j++) {
            float on = CoreCurve.clamp(all * n - j);
            Vec3 o = s.point(j * 2 + 1);
            if (!mieru(o, 1)) continue;
            chouchin(d, o, 0.27F, on, a + j * 7 + k * 31, (j + k) % 3 == 0 ? TOU_AKA : TOU);
        }
    }

    /** 提灯ひとつ。紙の蛇腹が、中の灯で透ける */
    static void chouchin(FxDraw d, Vec3 top, float r, float on, float a, FxRamp iro) {
        float yure = 9 * Mth.sin(a * 0.06F), ten = on * (0.88F + 0.12F * Hi.hash((int) (a * 0.7F)));
        FxStyle kami = FxStyle.tile("nuno", "noise").ramp(iro).heat(0.42F + 0.52F * ten).glow(0.25F + 0.65F * ten).bloom(0.55F * ten).lit(0.4F * (1 - ten)).uvA(3, 7).uvB(1, 2).solid(true).edge(0, 0).soft(0), waku = FxStyle.tile("noise").ramp(FxRamp.INK).glow(0).lit(0.5F).solid(true).edge(0, 0).soft(0);
        d.at(top).rotX(yure * 0.6F).rotZ(yure).move(0, -r * 1.35, 0);
        d.lathe(kami, 10, 9, (u, v, q) -> {
            float x = v * 2 - 1;
            q.set(r * (0.42F + 0.62F * Mth.sqrt(Math.max(0, 1 - x * x))) * (1 - 0.05F * Mth.cos(v * 9 * Mth.TWO_PI)), -x * r * 1.05F, 1, 1.15F - 0.30F * Math.abs(x));
        });
        for (int g = -1; g <= 1; g += 2) d.push().move(0, g * r * 1.06 - (g > 0 ? 0 : 0.10 * r), 0).cylinder(waku, r * 0.46F, r * 0.46F, r * 0.18F).pop();
        d.billboard(FxStyle.glow().ramp(iro).heat(0.9F).glow(0.9F).bloom(0.6F).alpha(0.30F * ten).soft(0), top.add(0, -r * 1.4, 0), r * 3.2F, 0);
    }

    // ------------------------------------------------------------ 遠花火

    /** 遠くの空に、段に合わせた花火を上げつづける */
    void tooihanabi() {
        if (tooi != null && tooi.alive()) return;
        FxContext c = b.fx(b.who.home(), Hi.UP);
        int[] next = {20};
        tooi = c.every(1, n -> {
            if (!b.mine() || !b.hanabi() || --next[0] > 0) return;
            int p = b.dan();
            next[0] = p >= 3 ? c.random.nextInt(16) + 18 : p == 2 ? c.random.nextInt(20) + 26 : c.random.nextInt(60) + 110;
            int m = p == 1 ? 1 : c.random.nextInt(7) == 0 ? 3 : 1 + c.random.nextInt(2);
            for (int i = 0; i < m; i++) c.after(1 + i * 5, () -> hitotsu(c, p));
        });
    }

    /** 遠くに一発。四つに三つは、見ている方の空に */
    private void hitotsu(FxContext c, int p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        float yaw = c.random.nextInt(4) == 0 ? c.rand(0, 360) : mc.gameRenderer.getMainCamera().getYRot() + c.rand(-52, 52);
        double far = p == 1 ? c.rand(92, 118) : c.rand(58, 104);
        Vec3 g = b.who.home().add(Vec3.directionFromRotation(0, yaw).scale(far)), o = g.add(0, far * c.rand(0.36F, 0.62F), 0);
        float r = p == 1 ? c.rand(8, 11) : c.rand(13, 22);
        Hi.Hana[] all = p >= 3 ? new Hi.Hana[] {Hi.Hana.KAMURO, Hi.Hana.KAMURO, Hi.Hana.YANAGI, Hi.Hana.KIKU, Hi.Hana.SENRIN, Hi.Hana.YASHI} : p == 2 ? Hi.Hana.values() : new Hi.Hana[] {Hi.Hana.KIKU, Hi.Hana.BOTAN};
        Hi.Hana h = all[c.random.nextInt(all.length)];
        // 続けて同じ花にはしない
        if (h.ordinal() == hiraku) h = all[c.random.nextInt(all.length)];
        hiraku = h.ordinal();
        FxRamp a = h == Hi.Hana.KAMURO || h == Hi.Hana.YANAGI || h == Hi.Hana.YASHI ? Hi.KIN : Hi.NANAIRO[c.random.nextInt(6)], q = h == Hi.Hana.SAKURA ? Hi.KIN : Hi.NANAIRO[c.random.nextInt(7)];
        if (h == Hi.Hana.SAKURA) a = Hi.MOMO;
        if (h == Hi.Hana.NIKKORI) a = Hi.KIN;
        ageru(c, g, o, h, r, a, q, 1);
    }

    /** 地から上げて咲かせる。音は、離れた分だけ遅れて届く */
    static void ageru(FxContext c, Vec3 g, Vec3 o, Hi.Hana h, float r, FxRamp a, FxRamp q, float loud) {
        int up = 16 + (int) (g.distanceTo(o) * 0.22);
        int seed = c.random.nextInt(9999);
        Hi.noboru(c, g, o, up, Math.max(0.8F, r / 14F), Hi.KIN);
        Hi.sound(c, g, "noboru", 0.35F * loud, c.rand(0.9F, 1.15F));
        c.after(up, () -> {
            Hi.sora(c, o, h, r, a, q, seed);
            Minecraft mc = Minecraft.getInstance();
            double d = mc.player == null ? 0 : mc.player.position().distanceTo(o);
            c.after(1 + (int) Math.min(9, d / 17), () -> Hi.sound(c, mc.player == null ? o : mc.player.position().lerp(o, Math.min(1, 24 / Math.max(24, d))), r > 24 ? "don_oo" : "don", Mth.clamp(r / 20F, 0.5F, 1.4F) * loud, c.rand(0.86F, 1.12F)));
        });
    }
}
