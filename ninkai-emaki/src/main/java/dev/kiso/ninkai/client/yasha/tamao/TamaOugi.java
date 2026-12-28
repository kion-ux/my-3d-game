package dev.kiso.ninkai.client.yasha.tamao;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.yasha.Butai;
import dev.kiso.ninkai.client.yasha.YashaOugi;
import dev.kiso.ninkai.entity.yasha.tamao.Sora;
import dev.kiso.ninkai.entity.yasha.tamao.TamaoWaza;
import net.minecraft.world.phys.Vec3;

/** 玉緒の大技のカット割り */
final class TamaOugi {
    private static final int KON = 0x0A0E2C, KIN = 0xFFD070;

    private TamaOugi() {}

    static void register() {
        YashaOugi.register("tamao.midare", TamaOugi::midare);
        YashaOugi.register("tamao.taki", TamaOugi::taki);
        YashaOugi.register("tamao.shaku", TamaOugi::shaku);
        YashaOugi.register("tamao.nobori", TamaOugi::nobori);
        YashaOugi.register("tamao.sakasa", TamaOugi::sakasa);
    }

    /** 乱れ筒: 宙の太鼓を打つばちさばき。拍ごとに寄る */
    private static void midare(Butai b, CutList l, int n) {
        l.gaze(2, 10, () -> b.at(0, 1.4, 0), 0.8F).gaze(n - 8, 8, null, 0);
        l.cut(16).from(() -> b.at(-1.4, 1.5, 2.9)).to(() -> b.at(-1.1, 1.6, 2.4)).look(() -> b.at(0, 1.6, 0)).fov(-0.02F, -0.10F).roll(-3, 0).free();
        l.cut(10).from(() -> b.at(1.8, 0.9, 1.9)).to(() -> b.at(1.6, 1.0, 1.7)).look(() -> b.at(0.2, 1.6, 0.2)).fov(-0.10F, -0.16F).roll(5, 2).free();
        l.cut(n - 32).from(() -> b.at(0.8, 2.6, -4.4)).to(() -> b.at(0.6, 3.0, -5.4)).look(() -> b.at(0, -2.5, 5)).lookTo(() -> b.at(0, -4, 7)).fov(0.18F, 0.26F).wipe(Sakuga.Wipe.SUMI, 6, KON).free();
        l.out(6);
    }

    /** 滝仕掛け: 縄を手繰る横顔、続いて場の果てに張られていく縄 */
    private static void taki(Butai b, CutList l, int n) {
        l.gaze(2, 10, () -> b.at(0, 1.4, 0), 0.8F).gaze(n - 8, 8, null, 0);
        l.cut(20).from(() -> b.at(-2.3, 1.5, 0.9)).to(() -> b.at(-1.9, 1.6, 1.1)).look(() -> b.at(0, 1.5, 0.2)).fov(-0.02F, -0.10F).roll(3, 0).free();
        l.cut(n - 26).from(l.me(1.6, 1.4, -4.0)).to(l.me(1.2, 2.2, -5.2)).look(() -> b.who.home().add(0, 1.6, 0)).fov(0.14F, 0.24F).wipe(Sakuga.Wipe.SUMI, 6, KON).free();
        l.out(6);
    }

    /** 尺玉返し: 抱えるほどの玉を、頭の上まで差し上げる */
    private static void shaku(Butai b, CutList l, int n) {
        l.gaze(2, 10, () -> b.at(0, 1.8, 0), 0.8F).gaze(n - 8, 8, null, 0);
        l.cut(18).from(() -> b.at(1.5, 0.7, 2.6)).to(() -> b.at(1.2, 0.8, 2.2)).look(() -> b.at(0, 1.0, 0.4)).fov(-0.04F, -0.10F).roll(2, 0).free();
        l.cut(n - 24).from(() -> b.at(-1.6, -1.2, 4.2)).to(() -> b.at(-1.2, -1.4, 5.0)).look(() -> b.at(0, 1.8, 0)).lookTo(() -> b.at(0, 2.6, 0)).fov(0.10F, 0.22F).roll(-4, 0).free();
        l.out(6);
    }

    /** 昇り灯籠: 闇の中で両手を上げる。足元から、灯がいっせいに浮いてくる */
    private static void nobori(Butai b, CutList l, int n) {
        Vec3 h = b.who.home();
        l.gaze(2, 10, () -> b.at(0, 1.4, 0), 0.8F).gaze(n - 8, 8, null, 0);
        l.cut(30).from(() -> b.at(-1.0, 1.6, 2.6)).to(() -> b.at(-0.7, 1.65, 2.1)).look(() -> b.at(0, 1.6, 0)).fov(-0.06F, -0.16F).free();
        l.cut(34).from(() -> h.add(4.6, 0.35, 5.2)).to(() -> h.add(3.6, 0.55, 4.6)).look(() -> h.add(0, 1.0, 0)).lookTo(() -> h.add(0, 3.6, 0)).fov(0.10F, 0.20F).wipe(Sakuga.Wipe.SUMI, 8, KON).free();
        l.cut(n - 74).from(() -> h.add(1.6, 0.6, 2.4)).to(() -> h.add(1.2, 1.4, 2.0)).look(() -> h.add(0, 9, 0)).lookTo(() -> h.add(0, Sora.TEN, 0)).fov(0.24F, 0.34F).roll(-3, 2).free();
        l.out(10);
    }

    /** 逆さ花火: 手を差し出し、くるりと裏返る。次に目を開けると、花火は足の下 */
    private static void sakasa(Butai b, CutList l, int n) {
        int a = TamaoWaza.SAKA_AGARU;
        Vec3 o = b.who.home();
        l.gaze(2, 10, () -> b.at(0, 1.4, 0), 0.8F).gaze(n - 8, 8, null, 0);
        l.cut(28).from(() -> b.at(0.5, 1.3, 3.2)).to(() -> b.at(0.4, 1.35, 2.5)).look(() -> b.at(0, 1.4, 0)).fov(-0.04F, -0.12F).free();
        l.cut(a - 28).from(() -> b.at(-1.8, 0.3, 4.4)).to(() -> b.at(-1.6, 0.1, 5.2)).look(() -> b.at(0, 1.2, 0)).lookTo(() -> b.at(0, 3.2, 0)).fov(0.10F, 0.30F).roll(-6, 30).free();
        // 雲の上。自分の背の向こう、はるか下に花が開く
        l.cut(n - a - 10).from(() -> o.add(1.4, Sora.TAKASA + 4.2, -2.6)).to(() -> o.add(0.9, Sora.TAKASA + 3.4, -1.9)).look(() -> o.add(0, Sora.TAKASA - 6, 3)).lookTo(() -> o.add(0, Sora.TAKASA - 12, 2)).fov(0.26F, 0.36F).roll(12, 0).wipe(Sakuga.Wipe.SUMI, 7, KIN).free();
        l.out(10);
    }
}
