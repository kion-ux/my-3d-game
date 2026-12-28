package dev.kiso.ninkai.client.yasha.kenkai;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.entity.yasha.kenkai.KenShibai;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 最後の一行。白い紙だけになった世界で、硯海の脇に一幅の紙が下がり、五つの字が上から書かれていく。
 * 字のとおりに動けば朱の丸、違えば墨のしっぺ。五つ目の「斬」に丸が付くと、一行に花丸が咲く。
 */
final class KenGyou {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final float TAKE = 0.78F;

    /** いま下がっている一幅 */
    @Nullable private static Ippuku now;

    private static final class Ippuku {
        final Entity who;
        final Vec3 at, to;
        final int n;
        /** 書かれた字と、丸の付き方（0=まだ 1=丸 -1=違い） */
        final char[] ji;
        final int[] maru;
        final long[] kaki, shu;
        long owari = -1;

        Ippuku(Entity who, Vec3 at, Vec3 to, int n) {
            this.who = who;
            this.at = at;
            this.to = to;
            this.n = n;
            ji = new char[n];
            maru = new int[n];
            kaki = new long[n];
            shu = new long[n];
        }

        /** i 番目の字の、紙の上の場所 */
        Vec3 za(int i) {
            return at.add(0, TAKE * (n * 0.5 - 0.5 - i), 0).add(to.scale(0.03));
        }
    }

    private KenGyou() {}

    static void register() {
        FxRegistry.register("yasha/ken/gyou", KenGyou::gyou);
        FxRegistry.register("yasha/ken/gyou_ji", KenGyou::ji);
        FxRegistry.register("yasha/ken/shu", KenGyou::shu);
    }

    static void owaru() {
        if (now != null && now.owari < 0) now.owari = now.who.level().getGameTime();
        now = null;
    }

    /** 台紙の 1024x1024 から、一片 */
    static FxStyle e(int x, int y, int w, int h) {
        return FxStyle.texture(NkId.of("textures/yasha/suiboku.png")).window(x / 1024F, y / 1024F, (x + w) / 1024F, (y + h) / 1024F);
    }

    /** 一幅の紙が、上からほどけて下がる */
    private static void gyou(FxContext c) {
        Entity who = c.entity(), foe = c.targetEntity();
        if (who == null) return;
        owaru();
        int n = Math.max(1, Math.round(c.param(0, 5)));
        Vec3 to = foe == null ? c.dir : foe.position().subtract(who.position()).multiply(1, 0, 1).normalize(), r = new Vec3(to.z, 0, -to.x);
        Ippuku k = new Ippuku(who, who.position().add(r.scale(2.55)).add(to.scale(0.2)).add(0, 0.55 + TAKE * n * 0.5, 0), to, n);
        now = k;
        NkSounds.play(c.level, k.at, "yasha.ken.mekuru", 1, 1.1F);
        float h = TAKE * n * 0.5F + 0.32F, w = 0.60F;
        c.draw(-1, (d, t, a) -> {
            float owaru = k.owari < 0 ? 0 : CoreCurve.clamp((c.level.getGameTime() + d.partial() - k.owari - 30) / 30F);
            if (owaru >= 1 || !who.isAlive() && who.isRemoved()) return;
            float in = CoreCurve.out(CoreCurve.clamp(a / 14F));
            FxStyle kami = e(1, 1, 126, 126).glow(0.12F).bloom(0).lit(0.55F).solid(true).soft(0).erode(owaru), heri = FxStyle.tile("nuno").ramp(FxRamp.stops(0F, 0x10182C, 0.6F, 0x24365C, 1F, 0x5A6C94)).glow(0).lit(0.6F).solid(true).soft(0).edge(0, 0).uvA(1, 6).erode(owaru);
            hiku(d, k, kami, w, h, in, 0);
            hiku(d, k, heri, w + 0.13F, h + 0.24F, in, -0.012F);
            // 軸
            for (int i = 0; i < 2; i++) {
                double y = i == 0 ? h + 0.24 : h + 0.24 - 2 * (h + 0.24) * in;
                d.beam(FxStyle.tile("noise").ramp(FxRamp.stops(0F, 0x1A0E08, 1F, 0x6A4426)).glow(0).lit(0.7F).edge(0, 0.2F).soft(0).erode(owaru), k.at.add(r.scale(-w - 0.24)).add(0, y, 0), k.at.add(r.scale(w + 0.24)).add(0, y, 0), 0.055F);
            }
            for (int i = 0; i < n; i++) {
                if (k.ji[i] == 0) continue;
                float b = c.level.getGameTime() + d.partial() - k.kaki[i];
                Vec3 p = k.za(i);
                Ji.tate(d, p, to, 0.33F, Ji.sumi(k.ji[i]).erode(Math.max(Ji.kaki((b - 4) / 10F), owaru)));
                if (k.maru[i] == 0) continue;
                float s = c.level.getGameTime() + d.partial() - k.shu[i];
                if (k.maru[i] > 0) maru(d, p.add(to.scale(0.02)), to, 0.40F, CoreCurve.clamp(s / 7F), owaru, 0.05F);
                else batsu(d, p.add(to.scale(0.02)), to, 0.26F, CoreCurve.clamp(s / 6F), owaru);
            }
        });
    }

    /** 上から in だけほどけた紙 */
    private static void hiku(FxDraw d, Ippuku k, FxStyle s, float w, float h, float in, float oku) {
        Vec3 r = new Vec3(k.to.z, 0, -k.to.x);
        d.at(k.at).cloth(s, 2, 14, (u, v, c) -> {
            float x = (u * 2 - 1) * w, y = h - 2 * h * in * v, yure = 0.03F * v * Mth.sin(d.time() * 0.07F + v * 3) + oku;
            c.set((float) (r.x * x + k.to.x * yure), y, (float) (r.z * x + k.to.z * yure));
        });
    }

    /** 朱の丸。一筆で */
    private static void maru(FxDraw d, Vec3 at, Vec3 to, float r, float p, float gone, float w) {
        if (p <= 0 || gone >= 1) return;
        d.at(at).face(to).rotX(90).rotY(30).slash(Sumi.obi(Ji.SHU, 0.5F).uvA(2.4F, 1).erode(0.02F + 0.98F * gone), r - w, r + w, 0, 352 * p);
    }

    private static void batsu(FxDraw d, Vec3 at, Vec3 to, float h, float p, float gone) {
        Vec3 r = new Vec3(to.z, 0, -to.x);
        FxStyle s = Sumi.obi(Ji.USU, 0).erode(0.05F + 0.95F * gone);
        float q = CoreCurve.clamp(p * 2), z = CoreCurve.clamp(p * 2 - 1);
        d.beam(s, at.add(r.scale(-h)).add(0, h, 0), at.add(r.scale(-h + 2 * h * q)).add(0, h - 2 * h * q, 0), 0.05F);
        if (z > 0) d.beam(s, at.add(r.scale(h)).add(0, h, 0), at.add(r.scale(h - 2 * h * z)).add(0, h - 2 * h * z, 0), 0.05F);
    }

    /** 一字。大きく宙に書かれ、効いている間は輪が減っていく */
    private static void ji(FxContext c) {
        Ippuku k = now;
        int w = Math.round(c.param(0, 0)), line = Math.round(c.param(1, 0)), kaku = Math.round(c.param(2, 14)), wait = Math.round(c.param(3, 40));
        if (k == null || line >= k.n) return;
        char ji = KenShibai.GYOU.charAt(Mth.clamp(w, 0, 4));
        k.ji[line] = ji;
        k.maru[line] = 0;
        k.kaki[line] = c.level.getGameTime();
        boolean kire = w == KenShibai.KIRE;
        Vec3 to = k.to, at = k.who.position().add(to.scale(1.4)).add(0, 3.35, 0);
        float h = kire ? 1.75F : 1.35F;
        long id = k.kaki[line];
        NkSounds.play(c.level, at, kire ? "yasha.ken.tateru" : "yasha.ken.kaku", 1.1F, kire ? 0.8F : 0.9F + 0.05F * line);
        c.draw(kaku + wait + 14, (d, t, a) -> {
            boolean sumi = k.maru[line] != 0 && k.kaki[line] == id;
            float b = sumi ? c.level.getGameTime() + d.partial() - k.shu[line] : Math.max(0, a - kaku - wait), gone = CoreCurve.clamp((b - (sumi ? 9 : 0)) / 9F), e = Math.max(Ji.kaki(a / (kaku - 2F)), gone), big = 1 + 0.12F * gone;
            Ji.tate(d, at.add(to.scale(-0.05)), to, h * 1.07F * big, Ji.sumi(ji).ramp(Ji.USU).alpha(0.4F).erode(e));
            Ji.tate(d, at, to, h * big, (kire ? Ji.hikaru(ji, Ji.SHU).glow(0.4F).bloom(0.25F) : Ji.sumi(ji)).erode(e));
            if (a > kaku && !sumi) {
                // 減っていく墨の輪
                float left = 1 - CoreCurve.clamp((a - kaku) / wait);
                d.at(at).face(to).rotX(90).slash(Sumi.obi(kire ? Ji.SHU : Ji.KOI, kire ? 0.6F : 0).uvA(4, 1).erode(0.03F), h * 1.36F, h * 1.46F, 0, 358 * left);
            }
            if (sumi && k.maru[line] > 0) maru(d, at.add(to.scale(0.06)), to, h * 1.25F, CoreCurve.clamp(b / 5F), gone, 0.12F);
            if (sumi && k.maru[line] < 0) batsu(d, at.add(to.scale(0.06)), to, h * 0.8F, CoreCurve.clamp(b / 5F), gone);
        });
        c.after(kaku, () -> NkSounds.play(c.level, at, "yasha.ken.ten", 0.8F, kire ? 0.7F : 1));
    }

    /** 朱が入る */
    private static void shu(FxContext c) {
        Ippuku k = now;
        int ok = Math.round(c.param(0, 1)), line = Math.round(c.param(1, 0)), w = Math.round(c.param(2, 0));
        if (k == null || line >= k.n) return;
        k.maru[line] = ok > 0 ? 1 : -1;
        k.shu[line] = c.level.getGameTime();
        Vec3 at = k.who.position().add(k.to.scale(1.4)).add(0, 3.35, 0);
        if (ok > 0) {
            NkSounds.play(c.level, at, "yasha.ken.maru", 1.2F, 0.94F + 0.05F * line);
            c.emit("water_droplet").ramp(Ji.SHU).glow(0.7F).bloom(0.4F).at(at).ring(1.4F, 0.2F).outward().speed(0.04F, 0.16F).gravity(0.02F).life(10, 22).size(0.05F, 0.11F).pickFrame().streak(0.7F).dieOnHit().burst(18);
            if (w == KenShibai.KIRE) hanamaru(c, k);
        } else {
            NkSounds.play(c.level, at, "yasha.ken.shippe", 1.2F, 1);
            Entity foe = c.targetEntity();
            if (foe == null) return;
            // 墨のしっぺ。額へ、筆の軸が飛んでくる
            Vec3 a0 = k.who.position().add(0, 1.4, 0);
            c.draw(10, (d, t, a) -> {
                Vec3 z = foe.getPosition(d.partial()).add(0, foe.getBbHeight() * 0.88, 0);
                float p = CoreCurve.out(CoreCurve.clamp(a / 4F));
                Fude.Kata q = Fude.suji(Vec3.ZERO, z.subtract(a0), 0.5, UP, 0, 0.02F, 0.6F, 0.12F, 1, 0.05F);
                Fude.hiku(d, a0, q, 4, true, p, CoreCurve.clamp((a - 4) / 6F), Ji.KOI, 0, 16);
            });
            c.after(4, () -> {
                Sumi.tsubu(c, foe.position().add(0, foe.getBbHeight() * 0.88, 0), 0.12F, k.to, 70, 0.06F, 0.22F, 0.04F, 0.10F).burst(20);
                if (c.targetEntity() == net.minecraft.client.Minecraft.getInstance().player) FxScreen.ink(0.55F, 10, 24);
            });
        }
    }

    /** 斬に丸。一行まるごとに、花丸が咲く */
    private static void hanamaru(FxContext c, Ippuku k) {
        k.owari = c.level.getGameTime() + 90;
        now = null;
        Vec3 to = k.to, r = new Vec3(to.z, 0, -to.x), at = k.who.position().add(to.scale(0.9)).add(0, 3.1, 0);
        NkSounds.play(c.level, at, "yasha.ken.hanamaru", 1.4F, 1);
        FxScreen.flash(0xFFF0E0, 0.22F, 8);
        List<Vec3> v = new ArrayList<>();
        // 渦の真ん中から外へ、そのまま花びらの縁へつながる一筆
        int n = 150;
        for (int i = 0; i <= n; i++) {
            float u = i / (float) n, an, q;
            if (u < 0.42F) {
                float s = u / 0.42F;
                an = s * 900;
                q = 0.16F + 1.02F * s;
            } else {
                float s = (u - 0.42F) / 0.58F;
                an = 900 + s * 372;
                q = 1.18F + 0.10F * Math.min(1, s * 12) + 0.52F * Math.abs(Mth.sin(s * 372 / 360F * 5 * Mth.PI));
            }
            float g = (90 - an) * Mth.DEG_TO_RAD;
            v.add(r.scale(Mth.cos(g) * q).add(0, Mth.sin(g) * q, 0));
        }
        Fude.Kata q = (t, w) -> {
            float f = t * n;
            int i = Math.min(n - 1, (int) f);
            Vec3 p = v.get(i).lerp(v.get(i + 1), f - i);
            w[0] = (float) p.x;
            w[1] = (float) p.y;
            w[2] = (float) p.z;
            w[3] = (float) to.x;
            w[4] = 0;
            w[5] = (float) to.z;
            w[6] = 0.075F + 0.02F * Mth.sin(t * 40);
        };
        c.draw(130, (d, t, a) -> Fude.hiku(d, at, q, 3, false, CoreCurve.smooth(a / 26F), CoreCurve.clamp((a - 96) / 30F), Ji.SHU, 0.5F, 130));
        c.every(1, i -> {
            if (i >= 26) return;
            Vec3 p = Fude.at(at, q, CoreCurve.smooth(i / 26F));
            c.emit("water_droplet").ramp(Ji.SHU).glow(0.8F).bloom(0.4F).at(p).sphere(0.05F).dir(to, 80).speed(0.03F, 0.12F).gravity(0.02F).life(10, 20).size(0.03F, 0.08F).pickFrame().streak(0.6F).dieOnHit().burst(3);
        });
    }

    /** 座って筆を取るまでの目配り（舞台から） */
    static void me(KenButai b, CutList l) {
        l.gaze(10, 18, () -> b.at(0, 1.4, 0), 0.6F).gaze(64, 14, null, 0);
    }
}
