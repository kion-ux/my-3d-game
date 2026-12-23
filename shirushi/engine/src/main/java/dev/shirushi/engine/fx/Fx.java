package dev.shirushi.engine.fx;

import dev.shirushi.engine.math.Rand;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * エフェクト一つ。時間は秒。座標は origin からの相対で持つ（世界の果てでも精度が落ちない）。
 * update は可変刻み、render は描画のみ（状態を進めない）。
 */
public abstract class Fx {
    /** 世界座標の原点。動く術は update で動かしてよい。 */
    public final Vector3d origin = new Vector3d();
    public float age;
    /** この秒数で自動的に消える。粒子の尾まで含めて決める。 */
    public float life = 1f;
    protected final FxArgs args;
    protected final Rand rnd;
    protected FxHost host;
    private record Cue(float t, Runnable run) {}
    private final List<Cue> cues = new ArrayList<>();
    private int nextCue;
    private boolean cuesSorted;
    private boolean killed;

    protected Fx(FxArgs args) {
        this.args = args;
        this.rnd = new Rand(args.seed);
        origin.set(args.origin);
    }

    /** FxManager が登録時に一度呼ぶ。音や最初の粒子、時刻表(at)はここで仕込む。 */
    protected void start() {}

    protected abstract void update(float dt);

    /** 本体の描画。Blend.PREMUL 前提のHDRバッファへ描く。 */
    protected abstract void render(FxContext c);

    /** 屈折の歪みを描く。hasDistortion() が true の間だけ呼ばれる。 */
    protected void renderDistortion(FxContext c) {}

    protected boolean hasDistortion() { return false; }

    protected void lights(LightList l) {}

    /** サーバーから届く途中の出来事（命中・反射・解除など）。 */
    public void event(String name, Vector3d at, float value) {}

    /** true なら一人称の手と同じ層（手を描いた後）に描く。 */
    public boolean handLayer() { return false; }

    /** 後ろから順に描くための距離補正。大きいほど奥とみなす。 */
    protected float sortBias() { return 0f; }

    /** 時刻 t[秒] に一度だけ実行する。start() の中で使う。 */
    protected final void at(float t, Runnable run) { cues.add(new Cue(t, run)); cuesSorted = false; }

    final void attach(FxHost host) { this.host = host; start(); }

    final void step(float dt) {
        if (!cuesSorted) {
            cues.subList(nextCue, cues.size()).sort(Comparator.comparingDouble(Cue::t));
            cuesSorted = true;
        }
        age += dt;
        while (nextCue < cues.size() && cues.get(nextCue).t <= age) {
            Runnable r = cues.get(nextCue++).run;
            r.run();
            if (!cuesSorted) { cues.subList(nextCue, cues.size()).sort(Comparator.comparingDouble(Cue::t)); cuesSorted = true; }
        }
        update(dt);
    }

    public final void kill() { killed = true; }

    public boolean finished() { return killed || age >= life; }

    /** 区間 a..b の進み具合 0..1。 */
    protected final float ph(float a, float b) { return dev.shirushi.engine.math.MathX.phase(age, a, b); }

    protected final FxWorld world() { return host.world(); }

    protected final ScreenFx screen() { return host.screen(); }

    /** カメラからの距離で弱まる揺れ。 */
    protected final void shake(float amount, float range) { screen().shakeAt(amount, host.cameraDistance(origin), range); }

    protected final void sound(String id, float volume, float pitch) { world().sound(id, origin.x, origin.y, origin.z, volume, pitch); }

    protected void dispose() {}
}
