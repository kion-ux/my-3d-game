package dev.kiso.ninkai.client.anim.human;

import dev.kiso.ninkai.client.anim.clip.Clip;
import java.util.function.Consumer;

/** 再生中のクリップ1本 */
public final class Playing {
    public final Clip clip;
    final boolean mirror;
    final float speed;
    double start;
    /** 抜け始めた時刻。NaN=まだ */
    double stop = Double.NaN;
    /** 移動距離などで外から進める場合の位相(tick)。NaN=時間で進む */
    float phase = Float.NaN, phaseO;
    /** 追加で掛ける効き（止まっている度合いなど） */
    float gain = 1F, gainO = 1F, partial;
    /** 途中で止められた（最後まで再生し終えたのとは違う） */
    private boolean cancelled;
    private float fired = -1.0e-3F;

    Playing(Clip clip, boolean mirror, float speed, double now) {
        this.clip = clip;
        this.mirror = mirror;
        this.speed = Math.max(0.01F, speed);
        this.start = now;
    }

    /** 止め(ヒットストップ)で時計が止まる区間 */
    private double haltFrom = Double.NaN, haltTo;

    /** now から ticks の間、ほとんど動かずに待つ。その分だけ続きは後へずれる */
    void halt(double now, float ticks) {
        if (stopping()) return;
        if (!Double.isNaN(haltFrom)) {
            if (now < haltTo) {
                haltTo = Math.max(haltTo, now + ticks);
                return;
            }
            start += (haltTo - haltFrom) * (1 - CREEP);
        }
        // 当たりの寸前で止まる時は、当たりの姿まで届かせてから止める（拳や足が相手に触れた形で時が止まる）
        for (Clip.Event e : clip.events) {
            if (!e.id().equals("hit")) continue;
            float left = e.time() - elapsed(now);
            if (left > 0 && left < SNAP * speed) start -= left / speed;
        }
        haltFrom = now;
        haltTo = now + ticks;
    }

    /** 当たりの姿まで飛ばしてよい時間(tick)。通信の揺れの分 */
    private static final float SNAP = 1.6F;

    /** 止めの間もわずかに食い込む */
    private static final double CREEP = 0.06;

    float elapsed(double now) {
        if (!Double.isNaN(haltFrom) && now > haltFrom) now -= (Math.min(now, haltTo) - haltFrom) * (1 - CREEP);
        return Float.isNaN(phase) ? Math.max(0F, (float) (now - start)) * speed : phaseO + (phase - phaseO) * partial;
    }

    public float time(double now) {
        return clip.localTime(elapsed(now));
    }

    void stop(double now) {
        cancelled = true;
        if (Double.isNaN(stop)) stop = now;
    }

    boolean stopping() {
        return !Double.isNaN(stop);
    }

    public float weight(double now) {
        if (Double.isNaN(stop) && Float.isNaN(phase) && clip.finished(elapsed(now))) stop = start + clip.length / speed + (Double.isNaN(haltFrom) ? 0 : (haltTo - haltFrom) * (1 - CREEP));
        float in = clip.fadeIn <= 0F ? 1F : SignLayer.smooth((float) (now - start) / clip.fadeIn);
        float out = Double.isNaN(stop) ? 1F : clip.fadeOut <= 0F ? 0F : SignLayer.smooth(1F - (float) (now - stop) / clip.fadeOut);
        return in * out * (gainO + (gain - gainO) * partial);
    }

    boolean dead(double now) {
        weight(now);
        return !Double.isNaN(stop) && now - stop >= clip.fadeOut;
    }

    /** 前回から今までに通り過ぎたイベントを1度ずつ渡す */
    void events(double now, Consumer<String> out) {
        if (clip.events.isEmpty() || cancelled) return;
        float t = elapsed(now), len = clip.length;
        for (Clip.Event e : clip.events) {
            if (clip.loop == Clip.Loop.LOOP && len > 0F) {
                // 直前の区間に e が何周目かで入ったか
                if (Math.floor((t - e.time()) / len) > Math.floor((fired - e.time()) / len) && t >= e.time()) out.accept(e.id());
            } else if (fired < e.time() && e.time() <= t) out.accept(e.id());
        }
        fired = t;
    }
}
