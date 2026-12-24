package dev.kiso.ninkai.client.fx.stage;

import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.world.phys.Vec3;

/** 塗り替えた空の取っ手。{@link Stage#sky} が返す */
public final class Sky extends Env {
    final Vec3 center;
    final float reach;
    final SkyTone tone;
    @Nullable Supplier<Vec3> glow;
    /** 全体の強さ 0..1。溜めに合わせて外から動かしてよい */
    public float power = 1;

    Sky(Vec3 center, float reach, SkyTone tone, int in, int hold, int out) {
        super(in, hold, out);
        this.center = center;
        this.reach = reach;
        this.tone = tone;
    }

    /** 光と筋の集まる点（ワールド座標）。指定しなければ真上 */
    public Sky glowAt(Vec3 p) {
        return glowAt(() -> p);
    }

    public Sky glowAt(Supplier<Vec3> p) {
        glow = p;
        return this;
    }

    float weight(Vec3 cam, float partial) {
        double d = cam.distanceTo(center) / reach;
        float near = (float) Math.min(1, Math.max(0, (1 - d) / 0.35));
        return level(partial) * power * near;
    }
}
