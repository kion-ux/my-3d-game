package dev.kiso.ninkai.client.yasha.nana;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.yasha.Butai;
import dev.kiso.ninkai.client.yasha.YashaOugi;
import net.minecraft.world.phys.Vec3;

/** 名無の大技のカット割り。水に映った側から撮る一枚を、どれにも一つ入れる */
final class NanaOugi {
    private static final int YORU = 0x050A20, SHIRO = 0xE8F0FF;

    private NanaOugi() {}

    static void register() {
        YashaOugi.register("nanashi.kagamibashiri", NanaOugi::kagamibashiri);
        YashaOugi.register("nanashi.minamowatari", NanaOugi::minamowatari);
        YashaOugi.register("nanashi.ingaeshi", NanaOugi::ingaeshi);
        YashaOugi.register("nanashi.nanatsukage", NanaOugi::nanatsukage);
        YashaOugi.register("nanashi.noboriboshi", NanaOugi::noboriboshi);
        YashaOugi.register("nanashi.kageutsushi", NanaOugi::kageutsushi);
        YashaOugi.register("nanashi.hoshikeshi", NanaOugi::hoshikeshi);
        YashaOugi.register("nanashi.amamawari", NanaOugi::amamawari);
        YashaOugi.register("nanashi.hoshikumi", NanaOugi::hoshikumi);
        YashaOugi.register("nanashi.nanatsudachi", NanaOugi::nanatsudachi);
    }

    private static void miru(Butai b, CutList l, int n) {
        l.gaze(2, 10, () -> b.at(0, 1.7, 0), 0.8F).gaze(n - 8, 8, null, 0);
    }

    /** 天の北斗の方 */
    private static Vec3 hokuto(Butai b, double tooku) {
        return b.at(0, 1.6, 0).add(Hoshizora.hoshi(2, 1).add(Hoshizora.hoshi(4, 1)).scale(0.5 * tooku));
    }

    /** 鏡走り: 水の中の名無だけが、先に顔を上げる。続いて、水際から二人を */
    private static void kagamibashiri(Butai b, CutList l, int n) {
        miru(b, l, n);
        l.cut(20).from(() -> b.at(0.9, 1.25, 2.9)).to(() -> b.at(0.7, 1.05, 2.6)).look(() -> b.at(0, -1.25, 0.1)).fov(-0.04F, -0.12F).free();
        l.cut(n - 26).from(() -> b.at(-1.0, 0.42, 5.6)).to(() -> b.at(-0.8, 0.40, 5.0)).look(() -> b.at(0, 0.10, 0)).fov(0.0F, -0.06F).wipe(Sakuga.Wipe.SUMI, 6, YORU).free();
        l.out(6);
    }

    /** 水面渡り: 水に触れる切っ先。続いて真上から、沈む足元の輪 */
    private static void minamowatari(Butai b, CutList l, int n) {
        miru(b, l, n);
        l.cut(20).from(() -> b.at(1.7, 0.45, 2.2)).to(() -> b.at(1.4, 0.40, 2.0)).look(() -> b.at(0.25, 0.30, 0.6)).fov(-0.10F, -0.16F).roll(3, 0).free();
        l.cut(n - 26).from(() -> b.at(1.4, 5.6, 2.2)).to(() -> b.at(1.1, 4.6, 1.8)).look(() -> b.at(0, 0, 0)).fov(0.02F, -0.04F).wipe(Sakuga.Wipe.SUMI, 6, YORU).free();
        l.out(6);
    }

    /** 印返し: 白い面の、目の無い目。続いて、肩越しに、これから真似る相手を */
    private static void ingaeshi(Butai b, CutList l, int n) {
        miru(b, l, n);
        l.cut(16).from(() -> b.at(0.35, 1.66, 2.0)).to(() -> b.at(0.25, 1.68, 1.7)).look(() -> b.at(0, 1.64, 0)).fov(-0.16F, -0.22F).free();
        l.cut(n - 22).from(() -> b.at(-1.7, 1.7, -2.6)).to(() -> b.at(-1.4, 1.7, -2.3)).look(() -> b.at(0.3, 1.2, 5)).fov(0.04F, -0.02F).wipe(Sakuga.Wipe.KIRI, 5, SHIRO).free();
        l.out(6);
    }

    /** 七つ影: 立てた刃に割れる面。続いて空から、七人の輪と、一人だけの水鏡 */
    private static void nanatsukage(Butai b, CutList l, int n) {
        miru(b, l, n);
        l.cut(22).from(() -> b.at(0, 1.55, 3.0)).to(() -> b.at(0, 1.58, 2.5)).look(() -> b.at(0, 1.55, 0)).fov(-0.12F, -0.20F).free();
        l.cut(n - 28).from(() -> b.at(4.6, 7.6, -3.4)).to(() -> b.at(5.4, 8.8, -3.8)).look(() -> b.at(0, 0.2, 6.6)).fov(0.10F, 0.18F).wipe(Sakuga.Wipe.SUMI, 6, YORU).free();
        l.out(6);
    }

    /** 昇り星: 水に点を打つ指。続いて高みから、足元に灯る北斗 */
    private static void noboriboshi(Butai b, CutList l, int n) {
        miru(b, l, n);
        l.cut(22).from(() -> b.at(-2.1, 0.42, 2.7)).to(() -> b.at(-1.7, 0.36, 2.3)).look(() -> b.at(-0.05, 0.62, 0.35)).fov(-0.08F, -0.14F).roll(-3, 0).free();
        l.cut(n - 28).from(() -> b.at(1.8, 8.4, -2.4)).to(() -> b.at(2.2, 9.6, -2.8)).look(() -> b.at(0, 0, 5)).fov(0.08F, 0.16F).wipe(Sakuga.Wipe.SUMI, 6, YORU).free();
        l.out(6);
    }

    /** 影写し: 水に置いた掌。引き起こされる、誰かの影 */
    private static void kageutsushi(Butai b, CutList l, int n) {
        miru(b, l, n);
        l.cut(18).from(() -> b.at(1.0, 0.75, 2.6)).to(() -> b.at(0.8, 0.65, 2.3)).look(() -> b.at(0, -0.25, 0.5)).fov(-0.06F, -0.14F).free();
        l.cut(n - 24).from(() -> b.at(-2.3, 0.5, 3.4)).to(() -> b.at(-2.0, 0.6, 3.8)).look(() -> b.at(0, 1.2, 0.8)).fov(0.02F, 0.08F).roll(-3, 0).wipe(Sakuga.Wipe.SUMI, 6, YORU).free();
        l.out(6);
    }

    /** 星消し: 天へ開いた手・指の間の北斗が一つずつ消える・水に映った最後の星・闇 */
    private static void hoshikeshi(Butai b, CutList l, int n) {
        l.gaze(2, 12, () -> b.at(0, 1.8, 0), 0.8F).gaze(20, 12, () -> hokuto(b, 40), 0.85F).gaze(78, 10, () -> b.at(0, 1.2, 0), 0.8F).gaze(n - 8, 8, null, 0);
        l.cut(22).from(() -> b.at(-1.7, 0.6, 2.9)).to(() -> b.at(-1.5, 0.6, 2.6)).look(() -> b.at(-0.15, 2.05, 0)).fov(0.0F, -0.06F).roll(-3, 0).free();
        l.cut(38).from(() -> b.at(-0.15, 0.95, 3.7)).to(() -> b.at(-0.2, 1.0, 3.3)).look(() -> hokuto(b, 40)).fov(-0.02F, 0.03F).ease(CutList::linear).wipe(Sakuga.Wipe.SUMI, 7, YORU).free();
        l.cut(18).from(() -> b.at(0.4, 1.7, 3.6)).to(() -> b.at(0.4, 1.5, 3.4)).look(() -> b.at(0, -1.7, 0)).fov(0.0F, -0.06F).free();
        l.cut(n - 86).from(() -> b.at(0, 1.6, 5.4)).to(() -> b.at(0, 1.6, 6.0)).look(() -> b.at(0, 1.3, 0)).fov(0.02F, 0.06F).free();
        l.out(8);
    }

    /** 天回り: 天と地を指す姿。続いて、回りだす空 */
    private static void amamawari(Butai b, CutList l, int n) {
        miru(b, l, n);
        l.cut(20).from(() -> b.at(1.9, 0.45, 3.1)).to(() -> b.at(1.6, 0.45, 2.8)).look(() -> b.at(0, 1.9, 0)).fov(0.02F, -0.04F).roll(4, 0).free();
        l.cut(n - 26).from(() -> b.at(-0.8, 0.6, 7.6)).to(() -> b.at(-1.2, 0.6, 8.6)).look(() -> b.at(0, 5.2, -4)).fov(0.16F, 0.26F).roll(-2, 2).wipe(Sakuga.Wipe.KIRI, 5, SHIRO).free();
        l.out(6);
    }

    /** 星汲み: 見えない柄を握る手・沖の水へ入る柄杓・星をこぼしながら昇る器・満ちた器と、その下の小さな二人 */
    private static void hoshikumi(Butai b, CutList l, int n) {
        l.gaze(2, 12, () -> b.at(0, 1.8, 0), 0.8F).gaze(34, 12, () -> b.at(7, 1.0, -2.6), 0.8F).gaze(66, 18, () -> b.at(0, 12, -2.6), 0.85F).gaze(n - 10, 10, null, 0);
        l.cut(28).from(() -> b.at(-1.5, 0.9, 3.3)).to(() -> b.at(-1.3, 0.95, 2.9)).look(() -> b.at(0, 1.6, 0)).fov(-0.02F, -0.10F).free();
        l.cut(30).from(() -> b.at(12.0, 1.7, 5.4)).to(() -> b.at(11.0, 1.4, 4.6)).look(() -> b.at(6.6, 1.6, -2.6)).fov(0.04F, 0.0F).wipe(Sakuga.Wipe.SUMI, 7, YORU).free();
        l.cut(36).from(() -> b.at(2.6, 0.5, 9.0)).to(() -> b.at(2.0, 0.5, 10.0)).look(() -> b.at(4.4, 5.0, -2.6)).lookTo(() -> b.at(0, 11.0, -2.6)).fov(0.14F, 0.22F).free();
        l.cut(n - 102).from(() -> b.at(-6.0, 20.5, 6.0)).to(() -> b.at(-5.0, 19.0, 5.2)).look(() -> b.at(0, 13.2, -2.6)).lookTo(() -> b.at(0.6, 9.0, -1.6)).fov(0.10F, 0.16F).wipe(Sakuga.Wipe.KIRI, 5, SHIRO).free();
        l.out(8);
    }

    /** 北斗七つ断ち: 立てた刃と面・鍔から切っ先へ灯る七つ・低く沈んで、待つ */
    private static void nanatsudachi(Butai b, CutList l, int n) {
        l.gaze(2, 12, () -> b.at(0, 1.7, 0), 0.8F).gaze(n - 8, 8, null, 0);
        l.cut(22).from(() -> b.at(0.5, 1.45, 2.9)).to(() -> b.at(0.4, 1.5, 2.5)).look(() -> b.at(0, 1.55, 0)).fov(-0.08F, -0.14F).free();
        l.cut(42).from(() -> b.at(-1.15, 1.45, 1.9)).to(() -> b.at(-0.95, 1.75, 1.7)).look(() -> b.at(0.05, 1.45, 0.65)).lookTo(() -> b.at(0.05, 1.85, 0.65)).fov(-0.18F, -0.24F).ease(CutList::linear).free();
        l.cut(n - 72).from(() -> b.at(-2.6, 0.45, 4.2)).to(() -> b.at(-2.9, 0.45, 4.8)).look(() -> b.at(0, 0.75, 0)).fov(0.02F, 0.10F).roll(-3, 0).wipe(Sakuga.Wipe.SUMI, 6, YORU).free();
        l.out(8);
    }
}
