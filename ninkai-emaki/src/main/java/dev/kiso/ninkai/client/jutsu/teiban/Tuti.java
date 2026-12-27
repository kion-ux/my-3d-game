package dev.kiso.ninkai.client.jutsu.teiban;

import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxRamp;
import net.minecraft.world.phys.Vec3;

/**
 * 土埃の色。FxRamp の表は256段までで、使い切った後に作った色は先頭（白い煙）に化ける。
 * そこで土の色だけは起動の時に取っておき、足もとの色が作れなかった時に代わりに使う。
 */
final class Tuti {
    /** FxContext の土の色と同じ並び（同じ並びは一段を分け合うので、あちらの土も白くならない） */
    private static final FxRamp TUTI = FxRamp.stops(0F, 0x4A3524, 0.35F, 0x7D6147, 0.7F, 0xAC9070, 1F, 0xD6C2A0);

    private Tuti() {}

    /** 術の登録と一緒に呼んで、表が埋まる前に段を取る */
    static void oku() {}

    static FxRamp iro(FxContext c, Vec3 at) {
        FxRamp r = c.dustRamp(at);
        return r == FxRamp.SMOKE ? TUTI : r;
    }
}
