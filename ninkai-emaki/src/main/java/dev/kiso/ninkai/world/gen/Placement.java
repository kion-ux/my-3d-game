package dev.kiso.ninkai.world.gen;

import dev.kiso.ninkai.world.data.Building;
import dev.kiso.ninkai.world.data.Rect;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 雛形1つの置き方。雛形座標 →(x反転)→ 時計回りに回転 → 平行移動 でワールド座標になる。
 *
 * @param swap ブロックIDの一部の置き換え
 * @param zone 置いた場所の種類(目印・検査用)
 */
public record Placement(ResourceLocation id, Building b, Rotation rot, boolean mirror, int ox, int oy, int oz, Map<String, String> swap, String zone) {

    public int wx(int x, int z) {
        int a = mirror ? -x : x;
        return ox + switch (rot) {
            case NONE -> a;
            case CLOCKWISE_90 -> -z;
            case CLOCKWISE_180 -> -a;
            case COUNTERCLOCKWISE_90 -> z;
        };
    }

    public int wz(int x, int z) {
        int a = mirror ? -x : x;
        return oz + switch (rot) {
            case NONE -> z;
            case CLOCKWISE_90 -> a;
            case CLOCKWISE_180 -> -z;
            case COUNTERCLOCKWISE_90 -> -a;
        };
    }

    public BlockPos pos(BlockPos p) { return new BlockPos(wx(p.getX(), p.getZ()), oy + p.getY(), wz(p.getX(), p.getZ())); }

    public BlockState state(BlockState s) {
        return (mirror ? s.mirror(Mirror.FRONT_BACK) : s).rotate(rot);
    }

    public Direction dir(Direction d) {
        return rot.rotate(mirror && d.getAxis() == Direction.Axis.X ? d.getOpposite() : d);
    }

    public Rect rect(Rect r) { return Rect.of(wx(r.x0(), r.z0()), wz(r.x0(), r.z0()), wx(r.x1(), r.z1()), wz(r.x1(), r.z1())); }

    /** 敷地 */
    public Rect lot() { return rect(b.lot()); }

    /** 軒や枝の張り出しまで含めた範囲 */
    public Rect bounds() { return rect(new Rect(0, 0, b.size().getX() - 1, b.size().getZ() - 1)); }

    /** 床の段(歩く高さ)のワールド座標 */
    public int floor() { return oy + b.ground(); }

    public static Rotation facing(Direction front) {
        return switch (front) {
            case WEST -> Rotation.CLOCKWISE_90;
            case NORTH -> Rotation.CLOCKWISE_180;
            case EAST -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }

    /** 敷地の角が target の角に重なるように置く。front=正面の向く方角、ground=地面の段(その1つ上が床) */
    public static Placement at(ResourceLocation id, Building b, Direction front, boolean mirror, int minX, int minZ, int ground, Map<String, String> swap, String zone) {
        Placement p = new Placement(id, b, facing(front), mirror, 0, ground + 1 - b.ground(), 0, swap, zone);
        Rect r = p.lot();
        return new Placement(id, b, p.rot, mirror, minX - r.x0(), p.oy, minZ - r.z0(), swap, zone);
    }

    /** 敷地の中心を (cx,cz) に合わせる */
    public static Placement centered(ResourceLocation id, Building b, Direction front, boolean mirror, int cx, int cz, int ground, Map<String, String> swap, String zone) {
        boolean turn = front.getAxis() == Direction.Axis.X;
        int w = turn ? b.lot().depth() : b.lot().width(), d = turn ? b.lot().width() : b.lot().depth();
        return at(id, b, front, mirror, cx - w / 2, cz - d / 2, ground, swap, zone);
    }

    public Placement withGround(int ground) { return new Placement(id, b, rot, mirror, ox, ground + 1 - b.ground(), oz, swap, zone); }
}
