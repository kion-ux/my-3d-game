package dev.kiso.ninkai.client.yasha.nana;

import dev.kiso.ninkai.client.jutsu.CoreCurve;
import java.util.function.IntConsumer;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 写し身。体の無い人の姿を、水の上か、水の中（逆さ）に立てる。
 * 名無の先に動く影も、七つ影も、影を貸す六人の夜叉も、みなこれ。
 */
final class Hitokage implements Suikyou.Tatsu {
    /** 名無の姿。0〜5 は北斗の順の夜叉 */
    static final int NANASHI = -1;

    final int who;
    final Utsushie.Karada body;
    Vec3 at, atO;
    float yaw, yawO, koi, koiO;
    private float koiTo = 1, hayasa = 0.10F;
    /** 色を掛ける。白ならそのまま */
    int iro = 0xFFFFFF;
    /** 水の上に見えるか・水の中に見えるか */
    boolean ue, shita;
    /** 光って見えるか（0 で、その場の明るさ） */
    float akari;
    int age;
    private int owari = -1;
    @Nullable private IntConsumer ugoki;

    private Hitokage(int who, Vec3 at, float yaw, boolean ue, boolean shita) {
        this.who = who;
        this.at = atO = at;
        this.yaw = yawO = yaw;
        this.ue = ue;
        this.shita = shita;
        body = new Utsushie.Karada(who);
    }

    static Hitokage tateru(int who, Vec3 at, float yaw, boolean ue, boolean shita) {
        Hitokage h = new Hitokage(who, at, yaw, ue, shita);
        Suikyou.tatsu(h);
        return h;
    }

    /** 立ち姿 */
    Hitokage tatsu(String clip) {
        body.tatsu("player/" + clip);
        return this;
    }

    /** 一度の動き */
    Hitokage odoru(String clip, float speed) {
        body.odoru("player/" + clip, speed);
        return this;
    }

    Hitokage iro(int rgb, float akari) {
        iro = rgb;
        this.akari = akari;
        return this;
    }

    /** 濃さの行き先と、一 tick に変わる量 */
    Hitokage koi(float to, float hayasa) {
        koiTo = to;
        this.hayasa = hayasa;
        return this;
    }

    /** はじめから濃く */
    Hitokage ima(float k) {
        koi = koiO = koiTo = k;
        return this;
    }

    /** 毎 tick、何 tick 目かを渡して動かす */
    Hitokage ugoki(IntConsumer f) {
        ugoki = f;
        return this;
    }

    void oku(Vec3 p, float y) {
        at = p;
        yaw = y;
    }

    void oku(Vec3 p) {
        at = p;
    }

    /** ticks 目から消えてゆく */
    Hitokage owari(int ticks) {
        owari = ticks;
        return this;
    }

    void kieru(int ticks) {
        owari = age;
        hayasa = 1F / Math.max(1, ticks);
    }

    @Override
    public boolean tick() {
        atO = at;
        yawO = yaw;
        koiO = koi;
        if (ugoki != null) ugoki.accept(age);
        age++;
        boolean kie = owari >= 0 && age > owari;
        if (kie) koiTo = 0;
        koi += Mth.clamp(koiTo - koi, -hayasa, hayasa);
        return !kie || koi > 0.004F || koiO > 0.004F;
    }

    @Override
    public void kaku(Vec3 cam, float pt, boolean sakasa) {
        if (!(sakasa ? shita : ue)) return;
        float k = Mth.lerp(pt, koiO, koi);
        if (k > 0.015F) body.kaku(this, cam, pt, CoreCurve.clamp(k), sakasa);
    }

    /** p から q を向く角 */
    static float muki(Vec3 p, Vec3 q) {
        return (float) (Mth.atan2(-(q.x - p.x), q.z - p.z) * Mth.RAD_TO_DEG);
    }

    static float muki(Vec3 dir) {
        return (float) (Mth.atan2(-dir.x, dir.z) * Mth.RAD_TO_DEG);
    }
}
