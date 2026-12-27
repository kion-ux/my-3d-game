package dev.kiso.ninkai.client.world;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** 朝霧: 明け方（4時半〜7時半）、まわりより低い谷や窪地に、薄い霧が横たわる。画面だけの演出で、見通しや敵の目には関わらない。 */
final class Asagiri {
    private static final Curve FADE = Curve.of(0, 0, 0.3F, 1, 0.65F, 1, 1, 0);
    private static final FxRamp MIST = FxRamp.stops(0F, 0xB9C6D4, 0.5F, 0xDCE4EC, 1F, 0xF6F4F0);
    /** 一度に漂わせる数（1つ約9秒、半秒ごとに足す） */
    private static final int EVERY = 10, TRIES = 7;

    private Asagiri() {}

    /** 霧の濃さ 0..1 */
    private static float dawn(ClientLevel l) {
        int t = (int) (l.getDayTime() % 24000);
        if (t < 12000) t += 24000;
        return Mth.clamp((t - 22500) / 700F, 0, 1) * Mth.clamp((25500 - t) / 900F, 0, 1);
    }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel l = mc.level;
        if (l == null || mc.player == null || mc.isPaused() || mc.player.tickCount % EVERY != 0 || !WorldConfig.MIST.get()) return;
        if (!l.dimensionType().hasSkyLight() || !l.dimensionType().natural()) return;
        float thick = dawn(l);
        if (thick <= 0) return;
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        RandomSource r = l.random;
        for (int i = 0; i < TRIES; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = 14 + 74 * Math.sqrt(r.nextDouble());
            int x = Mth.floor(eye.x + Math.cos(a) * d), z = Mth.floor(eye.z + Math.sin(a) * d);
            int y = height(l, x, z);
            if (y < l.getMinBuildHeight() + 5) continue;
            // まわり8方のうち、いくつが壁か
            int wall = 0;
            for (int k = 0; k < 8; k++) if (height(l, x + (int) (27 * Math.cos(k * 0.7854)), z + (int) (27 * Math.sin(k * 0.7854))) > y + 9) wall++;
            if (wall < 3 || r.nextFloat() > thick * wall / 6F) continue;
            Vec3 at = new Vec3(x + 0.5, y + 2 + r.nextDouble() * 6, z + 0.5);
            new FxContext(new FxPayload(NkId.of("world/asagiri"), at, new Vec3(1, 0, 0), Vec3.ZERO, 1F, -1, -1, -1, r.nextInt(), new float[0]))
                .emit("mist_loop").ramp(MIST).matte().lit(0.6F).soft(3).core().alpha(0.20F + 0.10F * thick, FADE).at(at).dir(new Vec3(1, 0, 0.35), 30).speed(0.012F, 0.03F).drag(1F)
                .life(150, 220).size(8, 14).playSpeed().randomStart().rotation(-20, 20).spin(-0.05F, 0.05F).burst(1);
        }
    }

    private static int height(ClientLevel l, int x, int z) {
        return l.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
    }
}
