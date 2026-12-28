package dev.kiso.ninkai.client.yasha.tetsu;

import dev.kiso.ninkai.client.anim.human.HumanAnimator;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.BrushTrail;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.entity.yasha.tetsu.Dougu;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 手の中の絵: 得物の先の筆跡・鎖と分銅・張った弦。夜叉にも、七つ道具を持つ人にも一つずつ */
final class Te {
    private final LivingEntity who;
    private final BrushTrail migi = obi(Akari.TSUKI, 6), hidari = obi(Akari.TSUKI, 5);
    private Vec3 was, wasL;
    private float at = -1;
    private Dougu dougu = Dougu.SUDE;
    private boolean tsugi;
    /** 分銅が手を離れている、終わりの時 */
    private long tonde;

    Te(LivingEntity who) {
        this.who = who;
    }

    private static BrushTrail obi(dev.kiso.ninkai.client.fx.FxRamp r, float life) {
        BrushTrail t = new BrushTrail(r, life);
        t.layer(0).heat(0.42F).glow(0.35F).bloom(0.2F).alpha(0.55F);
        t.layer(1).heat(0.85F).glow(0.75F).bloom(0.45F);
        t.layer(2).heat(1.5F).glow(1).bloom(0.8F);
        return t;
    }

    private static void iro(BrushTrail t, dev.kiso.ninkai.client.fx.FxRamp r, float glow) {
        for (int i = 0; i < 3; i++) t.layer(i).ramp(r).glow(glow * (0.4F + 0.3F * i));
    }

    /** 分銅は、しばらく技の側が描く */
    void tobasu(int ticks) {
        tonde = who.level().getGameTime() + ticks;
    }

    void draw(FxDraw d, Dougu k, boolean tsugi, boolean obi) {
        float p = d.partial(), now = d.time(), dt = at < 0 ? 0 : now - at;
        if (k != dougu || tsugi != this.tsugi) {
            migi.lift();
            hidari.lift();
            iro(migi, tsugi ? Akari.NANA[Math.min(6, k.ordinal())] : k == Dougu.SUDE ? Akari.SHIRO : Akari.TSUKI, k == Dougu.SUDE ? 0.55F : 1);
            iro(hidari, Akari.SHIRO, 0.55F);
            dougu = k;
            this.tsugi = tsugi;
            was = null;
        }
        Vec3 o = who.getPosition(p);
        if (obi) {
            Vec3 a = k == Dougu.SUDE ? Emono.hone(who, "hand_r", p) : Emono.saki(who, p), h = Emono.hone(who, "hand_r", p), l = Emono.hone(who, "hand_l", p);
            if (dt > 0.01F && dt < 3 && was != null) {
                float v = (float) (a.subtract(o).distanceTo(was) / dt), vl = (float) (l.subtract(o).distanceTo(wasL) / dt), s = who.getBbHeight() / 1.8F;
                if (k == Dougu.SUDE) hataku(migi, now, a, v, o, s);
                else if (k != Dougu.YUMI && v > 0.62F * s) {
                    // 刃の分だけの幅。柄の方は細く残す
                    Vec3 w = a.subtract(h);
                    float len = (float) w.length(), haba = Math.min(len * 0.42F, k == Dougu.MASAKARI || k == Dougu.KANABOU ? 1.0F * s : 0.62F * s);
                    migi.add(now, a.subtract(w.normalize().scale(haba * 0.9)), w, haba);
                } else migi.lift();
                if (k == Dougu.SUDE) hataku(hidari, now, l, vl, o, s);
                else hidari.lift();
            }
            if (dt != 0 || was == null) {
                was = a.subtract(o);
                wasL = l.subtract(o);
                at = now;
            }
            migi.draw(d);
            hidari.draw(d);
        }
        if (k == Dougu.KUSARI) kusari(d, p, now);
        if (k == Dougu.YUMI) tsuru(d, p, now);
    }

    /** 素手の一打。拳の通った跡に、白い風 */
    private void hataku(BrushTrail t, float now, Vec3 a, float v, Vec3 o, float s) {
        if (v > 0.40F * s) t.add(now, a, UP, 0.24F * s);
        else t.lift();
    }

    private static final Vec3 UP = Akari.UP;

    /** 鎌の尻から左の手へ、手から分銅へ。手の中では、いつも小さく回っている */
    private void kusari(FxDraw d, float p, float now) {
        float s = who.getBbHeight() / 1.8F;
        Vec3 l = Emono.hone(who, "hand_l", p), r = Emono.hone(who, "hand_r", p), ishi = Emono.spot(who, "ishi");
        FxStyle t = Akari.tetsu();
        Akari.kusari(d, ishi == null ? r : ishi, l, 0.55F * s, 0.13F * s, t);
        if (who.level().getGameTime() < tonde) return;
        Vec3 m = omori(p, now, s);
        Akari.kusari(d, l, m, 0.05F * s, 0.13F * s, t);
        d.at(m).face(m.subtract(l).add(0, 1.0E-3, 0));
        Akari.FUNDOU.draw(d, s, Akari.FUNDOU.plain().lit(0.9F).glow(0.05F).solid(true));
        // 回る輪の残像
        if (hayai) d.at(l).face(menN).ring(FxStyle.strip().ramp(Akari.TSUKI).glow(0.5F).bloom(0.2F).edge(0, 0.45F).alpha(0.16F).soft(0), 0.86F * s, 1.0F * s);
    }

    private boolean hayai;
    private Vec3 menN = UP;

    private Vec3 omori(float p, float now, float s) {
        Vec3 l = Emono.hone(who, "hand_l", p), f = Vec3.directionFromRotation(0, Mth.rotLerp(p, who.yBodyRotO, who.yBodyRot)), r = new Vec3(-f.z, 0, f.x);
        HumanAnimator a = HumanAnimator.peek(who);
        float t = a == null ? Float.NaN : Emono.toki(a, "tetsu_kusari_mawasu");
        hayai = false;
        if (!Float.isNaN(t) && t > 3 && t < 22) {
            // 横薙ぎ: 腕の先へ、長く伸びる
            Vec3 k = who.getPosition(p).add(0, 1.35 * s, 0), w = l.subtract(k).multiply(1, 0.3, 1).normalize();
            return l.add(w.scale((0.9 + 2.7 * CoreCurve.clamp((t - 3) / 7F) * CoreCurve.clamp((22 - t) / 6F)) * s));
        }
        boolean ue = a != null && (a.playing("tetsu_jagarami") || a.playing("tetsu_kusari_nage") || a.playing("tetsu_ja_nage"));
        float q = now * (ue ? 1.15F : 0.62F);
        hayai = true;
        menN = ue ? UP : r;
        Vec3 u = ue ? r : f, v = ue ? f : UP;
        return l.add(u.scale(Mth.cos(q) * 0.93 * s)).add(v.scale(Mth.sin(q) * 0.93 * s));
    }

    /** 引いた弦と、番えた矢の先の光 */
    private void tsuru(FxDraw d, float p, float now) {
        float h = Emono.hiku(who);
        if (h <= 0.02F) return;
        Vec3 a = Emono.saki(who, p), b = Emono.spot(who, "shita"), l = Emono.hone(who, "hand_l", p), r = Emono.hone(who, "hand_r", p);
        if (b == null) b = r.scale(2).subtract(a);
        FxStyle s = FxStyle.strip().ramp(Akari.SHIRO).heat(1).glow(0.4F).bloom(0.2F).edge(0, 0.3F).soft(0);
        FxPath q = new FxPath();
        q.add(a, 0.016F).add(l, 0.016F).add(b, 0.016F);
        d.ribbon(s, q);
        Vec3 w = r.subtract(l);
        if (w.lengthSqr() < 0.01) return;
        w = w.normalize();
        float sz = who.getBbHeight() / 1.8F;
        Vec3 saki = r.add(w.scale(0.62 * sz));
        d.beam(FxStyle.strip().ramp(Akari.TSUKI).heat(1.3F).glow(1).bloom(0.7F).edge(0.2F, 0.45F).alpha(0.8F * h).soft(0), l, saki, 0.05F * sz);
        d.billboard(FxStyle.glow().ramp(Akari.TSUKI).glow(1).bloom(0.6F).alpha(0.75F * h).soft(0), saki, (0.16F + 0.20F * h) * sz, now * 9);
        d.billboard(FxStyle.flare().ramp(Akari.TSUKI).glow(1).bloom(0.6F).alpha(0.8F * h * h).soft(0), saki, 0.42F * h * sz, now * 3);
    }

    /** 分銅の、いまの場所 */
    Vec3 fundou(FxContext c) {
        return omori(1, c.level.getGameTime(), who.getBbHeight() / 1.8F);
    }
}
