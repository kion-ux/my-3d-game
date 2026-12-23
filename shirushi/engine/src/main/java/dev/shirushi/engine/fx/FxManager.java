package dev.shirushi.engine.fx;

import dev.shirushi.engine.math.MathX;
import org.joml.Matrix4f;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;

/** 生きているエフェクトの一覧を進めて描く。 */
public final class FxManager implements FxHost {
    private static final float STEP = 1f / 60f;
    private final FxPipeline pipeline;
    private final ScreenFx screen = new ScreenFx();
    private final List<Fx> live = new ArrayList<>();
    private final List<Fx> incoming = new ArrayList<>();
    private final Vector3d camera = new Vector3d();
    private FxWorld world;
    private float time;

    public FxManager(FxAssets assets) { pipeline = new FxPipeline(assets); }

    public FxPipeline pipeline() { return pipeline; }

    public void setWorld(FxWorld w) { world = w; }

    public void setCamera(Vector3d p) { camera.set(p); }

    @Override public FxWorld world() { return world; }

    @Override public ScreenFx screen() { return screen; }

    @Override public void spawn(Fx fx) { incoming.add(fx); }

    @Override public double cameraDistance(Vector3d p) { return camera.distance(p); }

    public List<Fx> live() { return live; }

    /** 実時間 dt[秒] だけ進める。処理落ち時は細かく刻んで追いつく（最大0.25秒）。 */
    public void update(float dt) {
        dt = MathX.clamp(dt, 0, 0.25f);
        time += dt;
        screen.update(dt);
        int n = Math.max(1, (int) Math.ceil(dt / (STEP * 1.5f)));
        float h = dt / n;
        for (int k = 0; k < n; k++) {
            admit();
            for (int i = 0; i < live.size(); i++) {
                Fx f = live.get(i);
                f.step(h);
            }
            live.removeIf(f -> { if (f.finished()) { f.dispose(); return true; } return false; });
        }
        admit();
    }

    private void admit() {
        while (!incoming.isEmpty()) {
            List<Fx> in = new ArrayList<>(incoming);
            incoming.clear();
            for (Fx f : in) { live.add(f); f.attach(this); }
        }
    }

    public void render(FxPipeline.Target main, Matrix4f view, Matrix4f proj, Vector3d cam, boolean handPhase, boolean applyScreen) {
        pipeline.render(main, view, proj, cam, time, world, live, screen, handPhase, applyScreen);
    }

    public void clear() { live.forEach(Fx::dispose); live.clear(); incoming.clear(); screen.reset(); }
}
