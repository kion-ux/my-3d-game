package dev.kiso.ninkai.client.camera;

import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.jutsu.JutsuRank;
import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleUnaryOperator;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 奥義のカット割り。三人称では何枚もの構図をつなぎ、一人称では代わりに視点そのものを術者の動きにする。
 * レシピの中で組み立てて {@link #play} する。術者本人の画面にだけ掛かるので、c.mine() で囲まなくてよい。
 *
 * <pre>
 * CutList cuts = CutList.of(e, JutsuRank.S);
 * cuts.cut(14).from(cuts.me(1.4, 0.5, 3.6)).to(cuts.me(0.9, 0.4, 2.8)).look(cuts.me(0, 1.5, 0)).roll(-5, 0);  // 正面・低い
 * cuts.cut(22).from(cuts.me(-1, 0.6, -5)).look(() -> dragonHead).fov(0.12F, 0.2F);                         // 後ろから見上げる
 * cuts.gaze(4, 12, () -> dragonHead, 0.85F).gaze(30, 6, null, 0);                                          // 一人称: 見上げて、戻す
 * cuts.play();
 * </pre>
 * 長さはサーバーの {@code CutGuard.offer} の tick 以内にする。
 */
public final class CutList {
    /** 場所。描くたびに読まれるので、動く物をそのまま指せる */
    @FunctionalInterface
    public interface Spot extends Supplier<Vec3> {}

    /** 1枚の構図。書かなかった項目は「動かない」 */
    public static final class Cut {
        final int ticks;
        Supplier<Vec3> from, to, look, lookTo;
        float fov, fovTo, roll, rollTo;
        boolean free;
        @Nullable Sakuga.Wipe wipe;
        int wipeTicks, wipeRgb, ink, light;
        @Nullable Sakuga.Look paint;
        DoubleUnaryOperator ease = CutList::out;

        private Cut(int ticks) {
            this.ticks = Math.max(1, ticks);
        }

        /** カメラの始まりの場所 */
        public Cut from(Supplier<Vec3> p) {
            from = p;
            if (to == null) to = p;
            return this;
        }

        /** 終わりの場所 */
        public Cut to(Supplier<Vec3> p) {
            to = p;
            return this;
        }

        /** 見る点 */
        public Cut look(Supplier<Vec3> p) {
            look = p;
            if (lookTo == null) lookTo = p;
            return this;
        }

        public Cut lookTo(Supplier<Vec3> p) {
            lookTo = p;
            return this;
        }

        /** 視野角の変化の割合（-0.2=寄る 0.2=広がる） */
        public Cut fov(float from, float to) {
            fov = from;
            fovTo = to;
            return this;
        }

        /** 画面の傾き（度） */
        public Cut roll(float from, float to) {
            roll = from;
            rollTo = to;
            return this;
        }

        /** 進み方。0..1 → 0..1。既定は「速く入って、ゆっくり流れ続ける」 */
        public Cut ease(DoubleUnaryOperator f) {
            ease = f;
            return this;
        }

        /** このカットへの入り方。前のカットの最後の絵を、斬る・にじませる・破る・刷く・焼く で片づける。5〜8 tick。1枚目には掛からない */
        public Cut wipe(Sakuga.Wipe w, int ticks, int rgb) {
            wipe = w;
            wipeTicks = ticks;
            wipeRgb = rgb;
            return this;
        }

        public Cut wipe(Sakuga.Wipe w, int ticks) {
            return wipe(w, ticks, 0xFFFFFF);
        }

        /** このカットの間、画面の描き方を変える（版画・原画）。ink=墨と影の色 light=光の色 */
        public Cut paint(Sakuga.Look l, int ink, int light) {
            paint = l;
            this.ink = ink;
            this.light = light;
            return this;
        }

        /** 術者のそばを離れて空中に置くカット。壁よけを、術者からではなく見る点から測る */
        public Cut free() {
            free = true;
            return this;
        }
    }

    record Gaze(int at, int ticks, @Nullable Supplier<Vec3> spot, float weight, float roll, float push) {}

    final LivingEntity who;
    final JutsuRank rank;
    final float yaw;
    final List<Cut> cuts = new ArrayList<>();
    final List<Gaze> gazes = new ArrayList<>();
    int out = 9;

    private CutList(LivingEntity who, JutsuRank rank) {
        this.who = who;
        this.rank = rank;
        this.yaw = who.getYRot();
    }

    public static CutList of(LivingEntity who, JutsuRank rank) {
        return new CutList(who, rank);
    }

    /** 術者を中心にした場所。right=右 up=足元からの高さ forward=前。向きは始めた瞬間の物で固定、位置は術者に付いていく */
    public Spot me(double right, double up, double forward) {
        float a = yaw * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(a), fz = Mth.cos(a);
        Vec3 off = new Vec3(fx * forward - fz * right, up, fz * forward + fx * right);
        return () -> who.getPosition(partial()).add(off);
    }

    /** 的を中心にした場所。back=的から術者へ戻る向き、right=術者から的を見た右 */
    public Spot aim(Vec3 at, double right, double up, double back) {
        Vec3 d = who.position().subtract(at).multiply(1, 0, 1);
        Vec3 b = d.lengthSqr() < 0.01 ? Vec3.directionFromRotation(0, yaw).scale(-1) : d.normalize();
        Vec3 p = at.add(b.scale(back)).add(new Vec3(b.z, 0, -b.x).scale(right)).add(0, up, 0);
        return () -> p;
    }

    /** 引きの構図を、的の右(1)と左(-1)のどちらへ置くか。木や壁に遮られにくい方を返す。right up back は {@link #aim} と同じ。also=的のほかに見えていてほしい点 */
    public int side(Vec3 at, double right, double up, double back, Vec3... also) {
        return clear(at, right, up, back, also) + 0.05 >= clear(at, -right, up, back, also) ? 1 : -1;
    }

    private double clear(Vec3 at, double right, double up, double back, Vec3[] also) {
        Vec3 cam = aim(at, right, up, back).get();
        double sum = 0;
        List<Vec3> spots = new ArrayList<>(List.of(also));
        for (double h : new double[]{1.2, up, up + 3}) spots.add(at.add(0, h, 0));
        for (Vec3 to : spots) {
            HitResult r = who.level().clip(new ClipContext(to, cam, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, who));
            sum += r.getType() == HitResult.Type.MISS ? 1 : r.getLocation().distanceTo(to) / cam.distanceTo(to);
        }
        return sum;
    }

    /** ワールドの一点 */
    public static Spot at(Vec3 p) {
        return () -> p;
    }

    /** カットを1枚足す。前のカットからは、ぱっと切り替わる */
    public Cut cut(int ticks) {
        Cut c = new Cut(ticks);
        cuts.add(c);
        return c;
    }

    /** 最後のカットから元の視点へ戻る tick。0 で切り替え */
    public CutList out(int ticks) {
        out = ticks;
        return this;
    }

    /** 一人称: at tick から ticks かけて spot を weight(0..1) だけ見る。spot が null なら元の視線へ戻す */
    public CutList gaze(int at, int ticks, @Nullable Supplier<Vec3> spot, float weight) {
        return gaze(at, ticks, spot, weight, 0, 0);
    }

    /** @param roll 首の傾き（度） @param push 後ろへ押される量（ブロック） */
    public CutList gaze(int at, int ticks, @Nullable Supplier<Vec3> spot, float weight, float roll, float push) {
        gazes.add(new Gaze(at, Math.max(1, ticks), spot, weight, roll, push));
        return this;
    }

    public void play() {
        CameraCinematic.play(this);
    }

    int length() {
        int n = 0;
        for (Cut c : cuts) n += c.ticks;
        return n;
    }

    /** 一人称の視線が動いている長さ。戻す一手は含めない */
    int eyesLength() {
        Gaze g = gazes.getLast();
        return g.spot() == null ? g.at() : g.at() + g.ticks();
    }

    static float partial() {
        return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
    }

    // ---- 進み方

    /** 速く入って、止まらずにゆっくり流れ続ける */
    public static double out(double t) {
        double q = 1 - Math.pow(1 - t, 3);
        return q * 0.86 + t * 0.14;
    }

    public static double inOut(double t) {
        return t * t * (3 - 2 * t);
    }

    public static double linear(double t) {
        return t;
    }

    /** 溜めてから一気に寄る */
    public static double in(double t) {
        return t * t * t;
    }
}
