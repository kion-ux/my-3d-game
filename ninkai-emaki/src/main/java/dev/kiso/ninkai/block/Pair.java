package dev.kiso.ninkai.block;

import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;

/** 2つ並べて1本になる棟の、相方のいる向き */
public enum Pair implements StringRepresentable {
    NONE(null), NORTH(Direction.NORTH), SOUTH(Direction.SOUTH), WEST(Direction.WEST), EAST(Direction.EAST);

    @Nullable
    public final Direction dir;

    Pair(@Nullable Direction dir) { this.dir = dir; }

    public static Pair of(@Nullable Direction d) {
        for (Pair p : values()) {
            if (p.dir == d) {
                return p;
            }
        }
        return NONE;
    }

    public Pair turn(Rotation r) { return dir == null ? this : of(r.rotate(dir)); }

    public Pair flip(Mirror m) { return dir == null ? this : of(m.mirror(dir)); }

    @Override
    public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
}
