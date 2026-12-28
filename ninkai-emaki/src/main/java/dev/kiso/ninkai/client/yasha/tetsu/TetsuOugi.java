package dev.kiso.ninkai.client.yasha.tetsu;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.yasha.Butai;
import dev.kiso.ninkai.client.yasha.YashaOugi;
import net.minecraft.world.phys.Vec3;

/** 鉄心の大技のカット割り。得物を見せる一枚と、橋の上の場所を見せる一枚。S級の二つだけ、月と七人を撮る */
final class TetsuOugi {
    private static final int AI = 0x0A1230, SHIRO = 0xE8F0FF;

    private TetsuOugi() {}

    static void register() {
        YashaOugi.register("tetsushin.gachirin", TetsuOugi::gachirin);
        YashaOugi.register("tetsushin.hashiwari", TetsuOugi::hashiwari);
        YashaOugi.register("tetsushin.hoshinui", TetsuOugi::hoshinui);
        YashaOugi.register("tetsushin.jagarami", TetsuOugi::jagarami);
        YashaOugi.register("tetsushin.sekidome", TetsuOugi::sekidome);
        YashaOugi.register("tetsushin.hashinari", TetsuOugi::hashinari);
        YashaOugi.register("tetsushin.tsukiotoshi", TetsuOugi::tsukiotoshi);
        YashaOugi.register("tetsushin.shichinin", TetsuOugi::shichinin);
        YashaOugi.register("tetsushin.sengan", TetsuOugi::sengan);
        YashaOugi.register("tetsushin.hashigeta", TetsuOugi::hashigeta);
    }

    private static void miru(Butai b, CutList l, int n) {
        l.gaze(2, 10, () -> b.at(0, 1.8, 0), 0.8F).gaze(n - 8, 8, null, 0);
    }

    /** 月輪薙ぎ: 回る刃を足元から。続いて真上から、輪の広がる橋 */
    private static void gachirin(Butai b, CutList l, int n) {
        miru(b, l, n);
        l.cut(22).from(() -> b.at(-1.9, 0.5, 3.2)).to(() -> b.at(-1.5, 0.6, 2.8)).look(() -> b.at(0, 2.2, 0)).fov(0.02F, -0.06F).roll(-4, 0).free();
        l.cut(n - 28).from(() -> b.at(3.2, 7.4, 4.0)).to(() -> b.at(2.7, 8.6, 3.4)).look(() -> b.at(0, 0.6, 0)).fov(0.08F, 0.16F).wipe(Sakuga.Wipe.KIRI, 5, SHIRO).free();
        l.out(6);
    }

    /** 橋割り: 担いだ鉞の刃。続いて、割られる筋の先から見る */
    private static void hashiwari(Butai b, CutList l, int n) {
        miru(b, l, n);
        l.cut(20).from(() -> b.at(1.8, 2.6, 2.0)).to(() -> b.at(1.5, 2.5, 1.8)).look(() -> b.at(0.4, 2.5, -0.4)).fov(-0.08F, -0.14F).roll(3, 0).free();
        l.cut(n - 26).from(() -> b.at(0.9, 0.35, 9.5)).to(() -> b.at(0.7, 0.35, 8.4)).look(() -> b.at(0, 1.7, 0)).fov(-0.02F, -0.08F).wipe(Sakuga.Wipe.SUMI, 6, AI).free();
        l.out(6);
    }

    /** 星縫い: 穂先に点る光と、その向こうの目 */
    private static void hoshinui(Butai b, CutList l, int n) {
        miru(b, l, n);
        l.cut(24).from(() -> b.at(-0.5, 1.7, 4.8)).to(() -> b.at(-0.4, 1.75, 4.2)).look(() -> b.at(0, 1.9, 0)).fov(-0.16F, -0.24F).free();
        l.cut(n - 30).from(() -> b.at(2.7, 1.3, 1.0)).to(() -> b.at(2.4, 1.3, 1.6)).look(() -> b.at(0, 1.9, 1.2)).fov(0.00F, -0.06F).roll(-4, 0).wipe(Sakuga.Wipe.SUMI, 6, AI).free();
        l.out(6);
    }

    /** 蛇絡み: 頭の上で回る分銅を、下から */
    private static void jagarami(Butai b, CutList l, int n) {
        miru(b, l, n);
        l.cut(22).from(() -> b.at(-1.0, 0.4, 2.6)).to(() -> b.at(-0.8, 0.4, 2.3)).look(() -> b.at(-0.2, 3.0, 0)).fov(0.08F, 0.14F).roll(-5, 3).free();
        l.cut(n - 28).from(() -> b.at(2.4, 1.9, -3.8)).to(() -> b.at(2.0, 2.0, -3.4)).look(() -> b.at(-0.2, 1.5, 5)).fov(0.04F, 0.10F).wipe(Sakuga.Wipe.SUMI, 6, AI).free();
        l.out(6);
    }

    /** 関止め: 刺股を寝かせる手元。続いて、橋の幅いっぱいに伸びる格子 */
    private static void sekidome(Butai b, CutList l, int n) {
        miru(b, l, n);
        l.cut(18).from(() -> b.at(-2.2, 1.6, 1.6)).to(() -> b.at(-1.9, 1.6, 1.9)).look(() -> b.at(0, 1.5, 0.8)).fov(-0.04F, -0.10F).roll(3, 0).free();
        l.cut(n - 24).from(() -> b.at(0.6, 2.4, 9.5)).to(() -> b.at(0.5, 2.8, 11.5)).look(() -> b.at(0, 1.2, 0)).fov(0.10F, 0.18F).wipe(Sakuga.Wipe.SUMI, 6, AI).free();
        l.out(6);
    }

    /** 橋鳴り: 肩の金砕棒を見上げる。続いて、欄干の外から橋を横に */
    private static void hashinari(Butai b, CutList l, int n) {
        miru(b, l, n);
        l.cut(20).from(() -> b.at(1.2, 0.35, 2.5)).to(() -> b.at(1.0, 0.35, 2.2)).look(() -> b.at(0.2, 2.4, 0)).fov(0.04F, -0.02F).roll(4, 0).free();
        l.cut(n - 26).from(() -> b.at(-6.5, 1.3, 1.0)).to(() -> b.at(-7.2, 1.5, 1.2)).look(() -> b.at(0, 1.8, 0)).fov(0.02F, 0.08F).wipe(Sakuga.Wipe.SUMI, 6, AI).free();
        l.out(6);
    }

    /** 月落とし: 柱の上の大きな影・弦を引く目・矢の行く先の月・割れて、こぼれて、闇 */
    private static void tsukiotoshi(Butai b, CutList l, int n) {
        l.gaze(2, 12, () -> b.at(0, 2.2, 0), 0.8F).gaze(66, 6, () -> Tsuki.soko(96), 0.9F).gaze(n - 8, 8, null, 0);
        Vec3 h = b.who.home();
        // 月を背に、欄干の柱の頭
        l.cut(30).from(() -> b.at(-2.4, -2.2, 5.4)).to(() -> b.at(-2.1, -2.3, 6.2)).look(() -> b.at(0, 1.9, 0)).fov(0.04F, 0.12F).roll(3, 0).free();
        // 引き絞る
        l.cut(34).from(() -> b.at(1.4, 2.0, 1.7)).to(() -> b.at(1.1, 2.1, 1.4)).look(() -> b.at(0, 2.15, 0)).fov(-0.12F, -0.20F).free();
        // 背から、月へ
        l.cut(10).from(() -> b.at(0.9, 1.6, -3.0)).to(() -> b.at(0.7, 1.4, -3.6)).look(() -> Tsuki.soko(96)).fov(0.04F, 0.0F).wipe(Sakuga.Wipe.KIRI, 4, SHIRO).free();
        // 橋の上から見上げる、割れた月
        l.cut(n - 82).from(() -> h.add(0, 1.4, 0)).to(() -> h.add(0, 1.0, 0)).look(() -> Tsuki.soko(96)).lookTo(() -> Tsuki.soko(96).add(0, -26, 0)).fov(-0.16F, 0.10F).free();
        l.out(8);
    }

    /** 七人懸かり: 掌を合わせる大男・灯ってゆく七つ・七人の立ち姿・振り向いた鉄心の前に、七人 */
    private static void shichinin(Butai b, CutList l, int n) {
        l.gaze(2, 12, () -> b.at(0, 1.8, 0), 0.8F).gaze(30, 14, () -> Kazari.yasumu(3).add(0, 1.4, 0), 0.7F).gaze(n - 10, 10, null, 0);
        l.cut(22).from(() -> b.at(0.7, 1.7, 2.8)).to(() -> b.at(0.5, 1.75, 2.4)).look(() -> b.at(0, 1.9, 0)).fov(-0.10F, -0.16F).free();
        // 立てられた七つに沿って
        l.cut(44).from(() -> Kazari.yasumu(0).add(Ohashi.jiku().scale(4.4)).add(0, 1.0, 0)).to(() -> Kazari.yasumu(5).add(Ohashi.jiku().scale(5.4)).add(0, 1.2, 0)).look(() -> Kazari.yasumu(2).add(0, 1.5, 0)).lookTo(() -> Kazari.yasumu(4).add(0, 1.5, 0)).fov(0.02F, 0.06F).ease(CutList::linear).wipe(Sakuga.Wipe.SUMI, 7, AI).free();
        // 七人と、空いっぱいの月
        l.cut(28).from(() -> Kazari.yasumu(3).add(Ohashi.jiku().scale(10.5)).add(0, 0.6, 0)).to(() -> Kazari.yasumu(3).add(Ohashi.jiku().scale(12)).add(0, 0.7, 0)).look(() -> Kazari.yasumu(3).add(0, 3.2, 0)).fov(0.10F, 0.16F).free();
        // 七筋が、掌へ
        l.cut(n - 102).from(() -> b.at(-1.4, 1.2, 3.4)).to(() -> b.at(-1.2, 1.1, 3.8)).look(() -> b.at(0, 2.1, 0)).fov(0.02F, 0.10F).roll(3, 0).wipe(Sakuga.Wipe.KIRI, 5, SHIRO).free();
        l.out(8);
    }

    /** 千貫: 引いた拳の、向こうの目 */
    private static void sengan(Butai b, CutList l, int n) {
        miru(b, l, n);
        l.cut(18).from(() -> b.at(1.9, 1.4, -1.4)).to(() -> b.at(1.7, 1.45, -1.1)).look(() -> b.at(0.5, 1.7, -0.2)).fov(-0.06F, -0.14F).roll(-3, 0).free();
        l.cut(n - 24).from(() -> b.at(-0.7, 0.5, 5.2)).to(() -> b.at(-0.5, 0.5, 4.6)).look(() -> b.at(0, 1.9, 0)).fov(0.02F, -0.06F).wipe(Sakuga.Wipe.SUMI, 6, AI).free();
        l.out(6);
    }

    /** 橋桁: 橋に突っ込んだ手・抜けてくる大木・担いだ姿 */
    private static void hashigeta(Butai b, CutList l, int n) {
        miru(b, l, n);
        l.cut(28).from(() -> b.at(1.7, 0.5, 2.9)).to(() -> b.at(1.4, 0.45, 2.6)).look(() -> b.at(0, 0.8, 0.8)).fov(-0.04F, -0.10F).roll(3, 0).free();
        l.cut(n - 34).from(() -> b.at(-7.0, 1.0, 5.5)).to(() -> b.at(-8.4, 1.4, 6.6)).look(() -> b.at(0, 1.6, 1.6)).lookTo(() -> b.at(0, 3.0, 1.8)).fov(0.08F, 0.18F).wipe(Sakuga.Wipe.SUMI, 6, AI).free();
        l.out(6);
    }
}
