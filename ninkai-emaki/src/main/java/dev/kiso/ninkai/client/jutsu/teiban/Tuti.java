package dev.kiso.ninkai.client.jutsu.teiban;

import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxRamp;
import net.minecraft.world.phys.Vec3;

/**
 * 土埃の色。FxRamp の表は256段までで、使い切った後に作った色は先頭（白い煙）に化ける。
 * 足もとの色が作れなかった時は、前もって取ってある土の色で代用する。
 */
final class Tuti {
    private static final FxRamp TUTI = FxRamp.stops(0F, 0x3E2C1E, 0.35F, 0x765A40, 0.7F, 0xA88A68, 1F, 0xD8C4A0);

    private Tuti() {}

    static FxRamp iro(FxContext c, Vec3 at) {
        FxRamp r = c.dustRamp(at);
        return r == FxRamp.SMOKE ? TUTI : r;
    }
}
