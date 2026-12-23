package dev.kiso.ninkai.block;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 当たり判定を水平に回す道具。北向きの形から4方向ぶんを作る（添字は {@link Direction#get2DDataValue()}） */
final class Shapes4 {
    private Shapes4() {}

    static VoxelShape[] of(VoxelShape north) {
        VoxelShape[] r = new VoxelShape[4];
        VoxelShape s = north;
        for (Direction d : new Direction[]{Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}) {
            r[d.get2DDataValue()] = s;
            s = turn(s);
        }
        return r;
    }

    /** 上から見て時計回りに90度 */
    static VoxelShape turn(VoxelShape s) {
        VoxelShape[] out = {Shapes.empty()};
        s.forAllBoxes((x0, y0, z0, x1, y1, z1) -> out[0] = Shapes.or(out[0], Shapes.box(1 - z1, y0, x0, 1 - z0, y1, x1)));
        return out[0].optimize();
    }
}
