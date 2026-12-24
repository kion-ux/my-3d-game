package dev.kiso.ninkai.client.fx.stage;

import java.util.function.Supplier;
import net.minecraft.world.phys.Vec3;

/** 体を染める光・光の溢れの取っ手 */
public final class Glow extends Env {
    final Supplier<Vec3> at;
    final float reach;
    final int rgb;
    /** 強さ。毎フレーム変えてよい */
    public float power;
    /** 光の届かない側をどれだけ沈めるか 0..1（逆光を強く見せる） */
    float shade = 0.35F;

    Glow(Supplier<Vec3> at, float reach, int rgb, float power, int in, int hold, int out) {
        super(in, hold, out);
        this.at = at;
        this.reach = reach;
        this.rgb = rgb;
        this.power = power;
    }

    public Glow shade(float v) {
        shade = v;
        return this;
    }
}
