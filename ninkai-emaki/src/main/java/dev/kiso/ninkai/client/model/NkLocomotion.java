package dev.kiso.ninkai.client.model;

import dev.kiso.ninkai.client.anim.clip.Clip;
import dev.kiso.ninkai.client.anim.clip.ClipLibrary;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * 移動の土台アニメ。速さに応じて待機・歩き・走りを混ぜ、足が滑らないよう「1周期で進む距離」に合わせて再生速度を変える。
 * <pre>{@code
 * animator.locomotion().idle("fox/idle").walk("fox/walk", 1.4F, 0.10F).run("fox/run", 3.6F, 0.28F).when("fox/fall", m -> !m.onGround);
 * }</pre>
 */
public final class NkLocomotion {
    enum Kind { IDLE, GAIT, STATE }

    static final class State {
        final ResourceLocation id;
        final Kind kind;
        /** 1周期で進む距離(ブロック) */
        final float stride;
        /** この歩き方が「ちょうど100%」になる速さ(ブロック/tick) */
        final float speed;
        @Nullable final Predicate<NkMotion> when;
        float weight;
        float time;

        State(ResourceLocation id, Kind kind, float stride, float speed, @Nullable Predicate<NkMotion> when) {
            this.id = id;
            this.kind = kind;
            this.stride = stride;
            this.speed = speed;
            this.when = when;
        }
    }

    final List<State> states = new ArrayList<>();
    /** 状態の切り替えにかける tick */
    private float blend = 4F;
    private float phase;
    private boolean started;

    /** 立ち止まっている時（ループ） */
    public NkLocomotion idle(String clip) {
        return idle(clip, 0F, null);
    }

    /**
     * 立ち姿を何通りか持つ時。先に書いて条件に合ったものが選ばれ、滑らかに移る（例: 狙っている間だけ構える）。条件なし(null)は最後に
     *
     * @param start 輪の途中から始める tick。大勢が同じ息をしないように
     */
    public NkLocomotion idle(String clip, float start, @Nullable Predicate<NkMotion> when) {
        State s = new State(NkAnimator.clipId(clip), Kind.IDLE, 0, 0, when);
        s.time = start;
        states.add(s);
        return this;
    }

    /**
     * 歩き。遅い順に何段でも足せる（{@link #run} も同じもの）
     *
     * @param stride 1周期で進む距離(ブロック)
     * @param speed  この歩き方の基準の速さ(ブロック/tick)。間の速さでは前後の歩き方が混ざる
     */
    public NkLocomotion walk(String clip, float stride, float speed) {
        states.add(new State(NkAnimator.clipId(clip), Kind.GAIT, stride, speed, null));
        return this;
    }

    public NkLocomotion run(String clip, float stride, float speed) {
        return walk(clip, stride, speed);
    }

    /** 条件を満たす間だけ歩き・待機に取って代わる（落下・水泳・座り・飛行など）。先に書いたものが優先 */
    public NkLocomotion when(String clip, Predicate<NkMotion> condition) {
        states.add(new State(NkAnimator.clipId(clip), Kind.STATE, 0, 0, condition));
        return this;
    }

    /** {@link #when} と同じだが、再生速度を移動の速さに合わせる。@param stride 1周期で進む距離(ブロック) */
    public NkLocomotion whenMoving(String clip, float stride, Predicate<NkMotion> condition) {
        states.add(new State(NkAnimator.clipId(clip), Kind.STATE, stride, 0, condition));
        return this;
    }

    public NkLocomotion blend(float ticks) {
        this.blend = Math.max(ticks, 0.01F);
        return this;
    }

    public NkLocomotion clear() {
        states.clear();
        return this;
    }

    public boolean isEmpty() {
        return states.isEmpty();
    }

    /** 歩きの位相 0..1（足音や体の上下を合わせたい時に） */
    public float phase() {
        return phase;
    }

    /** 条件つきの状態（走り・落下など）が占めている割合 */
    float stateWeight() {
        float w = 0F;
        for (State s : states) if (s.kind == Kind.STATE) w += s.weight;
        return Math.min(w, 1F);
    }

    void advance(NkMotion m, float dt) {
        if (states.isEmpty()) return;
        float speed = Math.abs(m.speed) / Math.max(m.scale, 0.05F);
        State active = null;
        for (State s : states) {
            if (s.kind == Kind.STATE && s.when.test(m) && ClipLibrary.has(s.id)) {
                active = s;
                break;
            }
        }
        // 速さを挟む2つの歩き方と、その混ぜ具合
        State low = null, high = null, rest = null;
        for (State s : states) {
            if (s.kind != Kind.IDLE || s.when != null && !s.when.test(m) || s.when != null && !ClipLibrary.has(s.id)) continue;
            rest = s;
            break;
        }
        for (State s : states) {
            if (s.kind != Kind.GAIT || !ClipLibrary.has(s.id)) continue;
            if (s.speed <= speed) low = s;
            else if (high == null) high = s;
        }
        float moving, mix = 0F;
        if (low == null) {
            moving = high == null ? 0F : Mth.clamp(speed / (high.speed * 0.6F), 0F, 1F);
            low = high;
        } else {
            moving = 1F;
            if (high != null) mix = Mth.clamp((speed - low.speed) / (high.speed - low.speed), 0F, 1F);
        }
        float k = started ? 1F - (float) Math.exp(-dt * 2.2F / blend) : 1F;
        started = true;
        float stride = 0F;
        for (State s : states) {
            float target;
            if (active != null) target = s == active ? 1F : 0F;
            else if (s.kind == Kind.IDLE) target = s == rest ? 1F - moving : 0F;
            else if (s.kind == Kind.GAIT) target = moving * (s == low ? (high == low ? 1F : 1F - mix) : s == high ? mix : 0F);
            else target = 0F;
            if (s.weight < 0.002F && target > 0F && s.kind == Kind.STATE) s.time = 0F;
            s.weight += (target - s.weight) * k;
            if (s.weight < 0.001F && target == 0F) s.weight = 0F;
            Clip synced = s.kind == Kind.STATE && s.stride > 0F && ClipLibrary.has(s.id) ? ClipLibrary.get(s.id) : null;
            s.time += synced == null ? dt : dt * speed / s.stride * synced.length;
            if (s.kind == Kind.GAIT) stride += (s == low ? (high == low ? 1F : 1F - mix) : s == high ? mix : 0F) * s.stride;
        }
        if (stride > 0.01F) phase = Mth.frac(phase + m.speed / Math.max(m.scale, 0.05F) * dt / stride);
    }

    float clipTime(State s, Clip clip) {
        return s.kind == Kind.GAIT ? phase * clip.length : clip.localTime(s.time);
    }
}
