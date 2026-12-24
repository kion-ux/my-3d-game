package dev.kiso.ninkai.client.fx.wind;

import dev.kiso.ninkai.client.camera.FlightCamera;
import dev.kiso.ninkai.client.input.MoveClientConfig;
import dev.kiso.ninkai.client.sound.LoopSound;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

/** 耳元を過ぎる風。速さで高さと大きさが変わる */
final class WindSound {
    @Nullable private static LoopSound loop;
    private static float level;
    private static int cut;

    private WindSound() {}

    static void cut() {
        cut = 8;
    }

    static void tick(Minecraft mc) {
        float want = mc.player == null || cut > 0 ? 0F : Mth.clamp((float) (FlightCamera.rush() - 9F) / 24F, 0F, 1F) * MoveClientConfig.WIND.get().floatValue();
        if (cut > 0) cut--;
        level += (want - level) * (want > level ? 0.22F : cut > 0 ? 0.7F : 0.3F);
        if (level < 0.012F && want <= 0F) {
            level = 0F;
            loop = null;
        } else if (loop == null && mc.player != null && want > 0.01F) {
            LoopSound[] me = new LoopSound[1];
            me[0] = loop = LoopSound.follow(mc.player, "move.wind_loop", 0.9F, () -> loop == me[0]).pitch(() -> 0.72 + 0.62 * level).swell(() -> 0.12 + 0.88 * level * level * (3 - 2 * level)).fade(4, 5);
        }
    }
}
