package dev.kiso.ninkai.client.jutsu.hyoton;

import dev.kiso.ninkai.client.fx.FxContext;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;

/** 静寂。まわりの音だけを遠ざけ、画面の上で鳴る音（自分の鼓動・拍子木）は残す。術者本人だけに */
final class Shijima {
    private static float now = 1;

    private Shijima() {}

    /** from tick から to tick まで、周りの音を k 倍まで沈める */
    static void fall(FxContext c, int from, int to, float k, java.util.function.BooleanSupplier stop) {
        c.after(from, () -> c.every(to - from + 12, i -> {
            boolean over = i >= to - from || stop.getAsBoolean();
            set(over ? Math.min(1, now + 0.25F) : Math.max(k, now - 0.06F));
        }));
    }

    private static void set(float v) {
        if (v == now && v == 1) return;
        now = v;
        Minecraft mc = Minecraft.getInstance();
        for (SoundSource s : SoundSource.values()) if (s != SoundSource.MASTER) mc.getSoundManager().updateSourceVolume(s, mc.options.getSoundSourceVolume(s) * v);
    }
}
