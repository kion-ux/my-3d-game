package dev.kiso.ninkai.mobility.wire;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** サーバーが1人ごとに持つ、鉤糸の作業データ */
public final class WireHold {
    static final class Line {
        boolean on;
        WireKind kind = WireKind.BLOCK;
        Vec3 at = Vec3.ZERO;
        BlockPos block = BlockPos.ZERO;
        int entity = -1;
        int age;
        /** 糸引きで引き寄せている（false=自分が飛び込む） */
        boolean yank;
    }

    final Line[] lines = {new Line(), new Line()};
    /** 地に足がつくまでに打った空杭の数 */
    int pegs;
    long shotAt = Long.MIN_VALUE / 2, releasedAt = Long.MIN_VALUE / 2;
    /** 糸から飛び出して、まだどこにも降りていない。この間の落下では傷つかない */
    boolean flight;
    int landed, tooFast;
    Vec3 last = Vec3.ZERO;
    /** 前の tick の実時刻 */
    long nano;

    public boolean any() {
        return lines[0].on || lines[1].on;
    }
}
