package dev.kiso.ninkai.block;

import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 屋根や石垣の斜面。状態と角の付き方はバニラの階段と同じ（facing=上っていく向き、shape=角）。
 * 当たり判定は細かい段にして、斜面を滑らかに歩けるようにする。
 */
public class SlopeBlock extends StairBlock {
    /** 斜面の種類。half の意味が違う: STEEP は使わない（常に bottom）、他は 2 個で 1 段ぶん上る/引っ込む時の前半・後半 */
    public enum Profile {
        /** 45度 */
        STEEP(false),
        /** 緩い屋根。bottom=高さ0→8、top=8→16 */
        LOW(true),
        /** 反りの付いた石垣。1ブロック上がるごとに半ブロック奥へ。bottom=手前半分、top=奥半分 */
        BATTER(true),
        /** 天端の丸い壁。低い側の上の角だけが丸い */
        ROUND(false);

        final boolean halves;

        Profile(boolean halves) { this.halves = halves; }

        /** 手前から n 段目（奥行き n/4〜(n+1)/4）の上面の高さ(px) */
        double height(int n, boolean top) {
            return switch (this) {
                case STEEP -> 4 * (n + 1);
                case LOW -> 2 * (n + 1) + (top ? 8 : 0);
                case ROUND -> n == 0 ? 12 : 16;
                case BATTER -> top ? (n < 2 ? 0 : n == 2 ? 8 : 16) : (n == 0 ? 8 : 16);
            };
        }
    }

    public final Profile profile;
    /** 厚みや断面が同じ物どうしだけ、向き合う横の面を省く */
    private final String body;
    private final VoxelShape[] shapes = new VoxelShape[2 * 5 * 4];
    private final VoxelShape[] occlusion = new VoxelShape[2 * 5 * 4];

    public SlopeBlock(Profile profile, String body, BlockBehaviour.Properties p) {
        super(Blocks.STONE.defaultBlockState(), p);
        this.profile = profile;
        this.body = body;
        for (Half h : Half.values()) {
            for (StairsShape s : StairsShape.values()) {
                for (Direction f : Direction.Plane.HORIZONTAL) {
                    boolean top = h == Half.TOP;
                    shapes[index(f, h, s)] = build(f, s, top, 4);
                    occlusion[index(f, h, s)] = profile == Profile.STEEP ? build(f, s, false, 2) : profile == Profile.LOW ? low(f, s, top) : build(f, s, top, 4);
                }
            }
        }
    }

    private static int index(Direction f, Half h, StairsShape s) { return (h.ordinal() * 5 + s.ordinal()) * 4 + f.get2DDataValue(); }

    /** 角で2つ目に上る向き。真っすぐなら null */
    static Direction side(Direction f, StairsShape s) {
        return switch (s) {
            case STRAIGHT -> null;
            case INNER_LEFT, OUTER_LEFT -> f.getCounterClockWise();
            case INNER_RIGHT, OUTER_RIGHT -> f.getClockWise();
        };
    }

    static boolean inner(StairsShape s) { return s == StairsShape.INNER_LEFT || s == StairsShape.INNER_RIGHT; }

    private VoxelShape build(Direction f, StairsShape s, boolean top, int steps) {
        Direction g = side(f, s);
        VoxelShape out = Shapes.empty();
        int w = 4 / steps;
        for (int i = 0; i < steps; i++) {
            for (int j = 0; j < (g == null ? 1 : steps); j++) {
                int n = g == null ? i : inner(s) ? Math.max(i, j) : Math.min(i, j);
                double y = profile.height(n * w + w - 1, top);
                if (y > 0) {
                    out = Shapes.or(out, cell(f, i * w, (i + 1) * w, g, j * w, (j + 1) * w, y));
                }
            }
        }
        return out.optimize();
    }

    /** 緩い屋根が光と隣の面を塞ぐ形。半端な段だと継ぎ目から光が漏れるので、半ブロック単位にする */
    private static VoxelShape low(Direction f, StairsShape s, boolean top) {
        return top ? box(0, 0, 0, 16, 15.9, 16) : box(0, 0, 0, 16, 8, 16);
    }

    private static VoxelShape cell(Direction f, int a0, int a1, Direction g, int b0, int b1, double y) {
        double[] x = {0, 16, 0, 16};         // x0 x1 z0 z1
        span(x, f, a0, a1);
        if (g != null) {
            span(x, g, b0, b1);
        }
        return box(x[0], 0, x[2], x[1], y, x[3]);
    }

    private static void span(double[] x, Direction d, int a, int b) {
        int k = d.getAxis() == Direction.Axis.X ? 0 : 2;
        boolean pos = d.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        x[k] = pos ? a * 4 : 16 - b * 4;
        x[k + 1] = pos ? b * 4 : 16 - a * 4;
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return shapes[index(s.getValue(FACING), s.getValue(HALF), s.getValue(SHAPE))];
    }

    @Override
    protected VoxelShape getOcclusionShape(BlockState s, BlockGetter l, BlockPos p) {
        return occlusion[index(s.getValue(FACING), s.getValue(HALF), s.getValue(SHAPE))];
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockState s = super.getStateForPlacement(c);
        if (s != null && !profile.halves && s.getValue(HALF) == Half.TOP) {
            // 45度の屋根に上下は無い。角の形を下向きの並びで決め直す
            s = s.setValue(HALF, Half.BOTTOM);
            for (Direction d : Direction.Plane.HORIZONTAL) {
                s = updateShape(s, d, c.getLevel().getBlockState(c.getClickedPos().relative(d)), c.getLevel(), c.getClickedPos(), c.getClickedPos().relative(d));
            }
        }
        return s;
    }

    /** 面 d の断面。null=何も無い、d 自身=面いっぱい、それ以外=その向きへ上る形 */
    static Direction section(BlockState s, Direction d) {
        Direction f = s.getValue(FACING), g = side(f, s.getValue(SHAPE));
        Direction a = d == f ? d : d == f.getOpposite() ? null : f;
        if (g == null) {
            return a;
        }
        Direction b = d == g ? d : d == g.getOpposite() ? null : g;
        if (inner(s.getValue(SHAPE))) {
            return a == d || b == d ? d : a != null ? a : b;
        }
        return a == null || b == null ? null : a == d ? b : a;
    }

    @Override
    protected boolean skipRendering(BlockState s, BlockState other, Direction d) {
        if (d.getAxis().isHorizontal() && other.getBlock() instanceof SlopeBlock o && o.profile == profile && o.body.equals(body)
            && (!profile.halves || s.getValue(HALF) == other.getValue(HALF))) {
            Direction a = section(s, d);
            if (a != null && a != d && Objects.equals(a, section(other, d.getOpposite()))) {
                return true;
            }
        }
        return super.skipRendering(s, other, d);
    }
}
