package dev.shirushi.engine.rig;

import dev.shirushi.engine.math.MathX;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * 動きの重ね合わせ。層は番号の小さい順に重なる（0=移動, 1=全身の技, 2=上半身だけ, 3=上乗せ…）。
 * 同じ層で新しい動きを始めると、前の動きから滑らかに移る。
 */
public final class Animator {
    private static final class Play {
        Clip clip; float time, speed, weight, fadeIn, fadeOut; boolean out;
    }

    private static final class Layer {
        final List<Play> plays = new ArrayList<>(); float[] mask; boolean additive;
    }

    private final Skeleton sk;
    private final Layer[] layers;
    private final Pose scratch;
    private final boolean[] touched;
    /** 動きの途中の合図（"slash" など）。 */
    public Consumer<String> onEvent;

    public Animator(Skeleton sk, int layerCount) {
        this.sk = sk;
        layers = new Layer[layerCount];
        for (int i = 0; i < layerCount; i++) layers[i] = new Layer();
        scratch = new Pose(sk);
        touched = new boolean[sk.size()];
    }

    public void mask(int layer, float[] mask) { layers[layer].mask = mask; }

    public void additive(int layer) { layers[layer].additive = true; }

    /** 再生する。すでに同じ動きが前面にあり restart=false なら続ける。 */
    public void play(int layer, Clip clip, float fade, float speed, boolean restart) {
        Layer l = layers[layer];
        if (!l.plays.isEmpty()) {
            Play top = l.plays.get(l.plays.size() - 1);
            if (top.clip == clip && !top.out && !restart) { top.speed = speed; return; }
            for (Play p : l.plays) if (!p.out) { p.out = true; p.fadeOut = Math.max(0.0001f, fade); }
        }
        Play p = new Play();
        p.clip = clip; p.speed = speed; p.fadeIn = fade; p.weight = fade <= 0 ? 1 : 0;
        l.plays.add(p);
    }

    public void stop(int layer, float fade) {
        for (Play p : layers[layer].plays) if (!p.out) { p.out = true; p.fadeOut = Math.max(0.0001f, fade); }
    }

    public Clip current(int layer) {
        List<Play> ps = layers[layer].plays;
        return ps.isEmpty() || ps.get(ps.size() - 1).out ? null : ps.get(ps.size() - 1).clip;
    }

    public float time(int layer) {
        List<Play> ps = layers[layer].plays;
        return ps.isEmpty() ? 0 : ps.get(ps.size() - 1).time;
    }

    /** その層の動きが全身にどれだけ効いているか 0..1。 */
    public float weight(int layer) {
        float w = 0;
        for (Play p : layers[layer].plays) w = Math.max(w, p.weight);
        return w;
    }

    public void update(float dt) {
        for (Layer l : layers) {
            for (Play p : l.plays) {
                float before = p.time;
                p.time += dt * p.speed;
                if (onEvent != null && !p.out) fire(p, before);
                if (!p.out && p.clip.ended(p.time)) { p.out = true; p.fadeOut = Math.max(p.fadeIn, 0.12f); }
                if (p.out) p.weight -= dt / p.fadeOut;
                else if (p.weight < 1) p.weight = Math.min(1, p.weight + dt / Math.max(1e-4f, p.fadeIn));
            }
            l.plays.removeIf(p -> p.weight <= 0 && p.out);
        }
    }

    private void fire(Play p, float before) {
        float a = p.clip.wrap(before), b = p.clip.wrap(p.time);
        for (Clip.Event e : p.clip.events) {
            boolean hit = b >= a ? (e.time() >= a && e.time() < b) || (before == 0 && e.time() == 0) : (e.time() >= a || e.time() < b);
            if (hit) onEvent.accept(e.name());
        }
    }

    /** 休めの姿勢から全層を重ねて out に入れる。 */
    public void evaluate(Pose out) {
        for (Layer l : layers) {
            for (Play p : l.plays) {
                float w = MathX.smooth(p.weight);
                if (w <= 0) continue;
                scratch.reset();
                java.util.Arrays.fill(touched, false);
                p.clip.sample(p.time, scratch, touched);
                if (l.additive) out.add(scratch, w, l.mask);
                else {
                    float[] m = new float[sk.size()];
                    for (int i = 0; i < m.length; i++) m[i] = touched[i] ? (l.mask == null ? 1 : l.mask[i]) : 0;
                    out.blend(scratch, w, m);
                }
            }
        }
    }
}
