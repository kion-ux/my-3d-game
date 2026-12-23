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

    float elapsed(double now) {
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
        if (Double.isNaN(stop) && Float.isNaN(phase) && clip.finished(elapsed(now))) stop = start + clip.length / speed;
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
