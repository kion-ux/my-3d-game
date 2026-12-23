package dev.shirushi.engine.fx;

import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 術のエフェクトへ渡す材料。サーバーから届いた値で組み立てる。 */
public final class FxArgs {
    public FxActor caster;
    /** 発生源（既定は術者の足元）。 */
    public final Vector3d origin = new Vector3d();
    /** 放つ向き（正規化）。 */
    public final Vector3f dir = new Vector3f(0, 0, 1);
    /** 狙った地点。 */
    public final Vector3d target = new Vector3d();
    public final List<FxActor> targets = new ArrayList<>();
    public long seed = 1;
    /** 律（印の出来）による強さ。1が標準、極で1.35前後。 */
    public float power = 1f;
    /** 粒子量の倍率。設定画面の「エフェクト品質」。 */
    public float quality = 1f;
    private final Map<String, Float> extra = new HashMap<>();

    public FxArgs put(String k, float v) { extra.put(k, v); return this; }

    public float get(String k, float def) { return extra.getOrDefault(k, def); }
}
