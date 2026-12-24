package dev.kiso.ninkai.client.fx.stage;

import net.minecraft.util.Mth;

/** 入り・保ち・戻りの強さ。毎tick進め、描く時になめらかに読む */
class Env {
    private final int in, out;
    private int hold, age;
    private float now, last;
    private boolean leaving;

    Env(int in, int hold, int out) {
        this.in = Math.max(1, in);
        this.hold = hold;
        this.out = Math.max(1, out);
    }

    /** 今から戻り始める（hold を負にして始めた物は、必ずこれで終える） */
    public void end() {
        leaving = true;
    }

    /** 戻り始めを今から ticks 後にする */
    public void hold(int ticks) {
        hold = Math.max(0, age - in) + ticks;
    }

    boolean tick() {
        last = now;
        age++;
        if (hold >= 0 && age > in + hold) leaving = true;
        now = Mth.clamp(now + (leaving ? -1F / out : 1F / in), 0, 1);
        return leaving && now <= 0 && last <= 0;
    }

    float level(float partial) {
        float l = Mth.lerp(partial, last, now);
        return l * l * (3 - 2 * l);
    }

    float age(float partial) {
        return age + partial;
    }
}
