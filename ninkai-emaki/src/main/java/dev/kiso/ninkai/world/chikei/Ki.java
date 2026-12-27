package dev.kiso.ninkai.world.chikei;

import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** 大杉と松。枝は葉だけでなく丸太を通し、糸がしっかり掛かるようにする。 */
final class Ki {
    private static final BlockState LOG = Blocks.SPRUCE_LOG.defaultBlockState(), WOOD = Blocks.SPRUCE_WOOD.defaultBlockState(), LEAF = Blocks.SPRUCE_LEAVES.defaultBlockState();
    private final WorldGenLevel l;
    private final RandomSource r;
    private final BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();

    Ki(WorldGenLevel l, RandomSource r) {
        this.l = l;
        this.r = r;
    }

    // ------------------------------------------------------------ 大杉

    /** 高さ 24〜38 の大杉。base は地面のすぐ上 */
    boolean oosugi(BlockPos base, int high, boolean sacred) {
        int x = base.getX(), y = base.getY(), z = base.getZ(), w = high > 31 || sacred ? 3 : 2;
        if (!soil(x, y - 1, z)) return false;
        int lo = w == 3 ? -1 : 0;
        // 根: 斜面でも浮かないよう、地面まで下ろす
        for (int i = lo; i < lo + w; i++) {
            for (int j = lo; j < lo + w; j++) {
                boolean corner = w == 3 && i != 0 && j != 0;
                for (int k = -1; k > -7 && (k > -3 || !firm(x + i, y + k, z + j)); k--) log(x + i, y + k, z + j, LOG);
                int top = high - 3 - (corner ? high * 2 / 5 : i != 0 || j != 0 ? high / 5 : 0);
                for (int k = 0; k < top; k++) log(x + i, y + k, z + j, LOG);
            }
        }
        double cx = w == 3 ? 0 : 0.5;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            for (int s = lo; s < lo + w; s++) {
                if (sacred || r.nextInt(5) < 2) continue;
                int o = d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? lo + w : lo - 1, i = d.getAxis() == Direction.Axis.X ? o : s, j = d.getAxis() == Direction.Axis.X ? s : o;
                int up = r.nextInt(3);
                for (int k = up; k > -7 && (k >= 0 || !firm(x + i, y + k, z + j)); k--) log(x + i, y + k, z + j, WOOD);
                if (r.nextInt(3) == 0) put(x + i, y + up + 1, z + j, Blocks.MOSS_CARPET.defaultBlockState());
            }
        }
        // 糸を掛ける太い枝
        double turn = r.nextDouble() * 6.28;
        for (int h : new int[] {10, 16, 22}) {
            if (h > high - 7) break;
            int n = 2 + r.nextInt(2);
            for (int q = 0; q < n; q++) branch(x + cx, y + h + r.nextInt(3) - 1, z + cx, turn + q * 6.28 / n + r.nextDouble() * 0.7, 5 + r.nextInt(3) - (h > 20 ? 1 : 0), true);
            turn += 1.1;
        }
        // 枯れ枝
        for (int q = 0; q < 3; q++) branch(x + cx, y + 6 + r.nextInt(8), z + cx, r.nextDouble() * 6.28, 3 + r.nextInt(2), false);
        // 梢: 三段ごとに傘を重ねる
        int crown = (int) (high * 0.52);
        for (int k = crown; k <= high; k++) {
            double t = high - k, rad = Math.min(5.3, 0.9 + t * 0.27);
            rad -= switch ((high - k) % 3) {
                case 0 -> 1.6;
                case 1 -> 0.7;
                default -> 0;
            } * Math.min(1, t / 6);
            if (k < crown + 3) rad *= 0.55 + 0.15 * (k - crown);
            int e = (int) Math.ceil(rad) + 1;
            for (int i = -e; i <= e; i++) {
                for (int j = -e; j <= e; j++) {
                    double dx = i - cx, dz = j - cx, far = Math.sqrt(dx * dx + dz * dz);
                    if (far > rad + 0.4 || far > rad - 0.7 && r.nextInt(4) == 0) continue;
                    leaf(x + i, y + k, z + j, (int) (Math.abs(dx) + Math.abs(dz)));
                }
            }
        }
        if (sacred) shimenawa(x, y + 3, z);
        for (int q = 0; q < 14; q++) {
            int i = r.nextInt(9) - 4, j = r.nextInt(9) - 4;
            ground(x + i, y, z + j, at -> put(at.getX(), at.getY(), at.getZ(), (r.nextInt(3) == 0 ? Blocks.FERN : Blocks.MOSS_CARPET).defaultBlockState()));
        }
        return true;
    }

    private void branch(double x, int y, double z, double a, int len, boolean green) {
        double dx = Math.cos(a), dz = Math.sin(a);
        BlockState s = LOG.setValue(RotatedPillarBlock.AXIS, Math.abs(dx) > Math.abs(dz) ? Direction.Axis.X : Direction.Axis.Z);
        int bx = 0, by = y, bz = 0;
        for (int i = 1; i <= len; i++) {
            bx = (int) Math.floor(x + dx * i + 0.5);
            bz = (int) Math.floor(z + dz * i + 0.5);
            by = y + (i > len / 2 ? 1 : 0);
            log(bx, by, bz, s);
        }
        if (green) pad(bx, by, bz, 2.4 + r.nextDouble() * 0.8, 1);
    }

    /** 平たい葉のかたまり */
    private void pad(int x, int y, int z, double rad, int thick) {
        int e = (int) Math.ceil(rad);
        for (int k = -1; k <= thick; k++) {
            double q = k == 0 ? rad : rad - 0.9;
            for (int i = -e; i <= e; i++) {
                for (int j = -e; j <= e; j++) {
                    double far = Math.sqrt(i * i + j * j);
                    if (far > q + 0.3 || k == -1 && (far < 1 || r.nextInt(2) == 0) || far > q - 0.6 && r.nextInt(4) == 0) continue;
                    leaf(x + i, y + k, z + j, Math.abs(i) + Math.abs(j) + Math.abs(k));
                }
            }
        }
    }

    /** 御神木の注連縄 */
    private void shimenawa(int x, int y, int z) {
        Block b = BuiltInRegistries.BLOCK.get(dev.kiso.ninkai.util.NkId.of("shimenawa_dai"));
        for (Direction d : Direction.Plane.HORIZONTAL) {
            for (int s = -1; s <= 1; s++) {
                BlockPos at = new BlockPos(x, y, z).relative(d, 2).relative(d.getClockWise(), s);
                BlockState st = b.defaultBlockState();
                if (!st.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return;
                st = st.setValue(BlockStateProperties.HORIZONTAL_FACING, d);
                if (l.getBlockState(at).canBeReplaced() && l.ensureCanWrite(at)) l.setBlock(at, Block.updateFromNeighbourShapes(st, l, at), 2);
            }
        }
        for (Direction d : Direction.Plane.HORIZONTAL) {
            for (int s = -1; s <= 1; s++) {
                BlockPos at = new BlockPos(x, y, z).relative(d, 2).relative(d.getClockWise(), s);
                if (l.getBlockState(at).is(b)) l.setBlock(at, Block.updateFromNeighbourShapes(l.getBlockState(at), l, at), 2);
            }
        }
    }

    /** 山肌に立つ細い杉。高さ 9〜17 */
    boolean sugi(BlockPos base) {
        int x = base.getX(), y = base.getY(), z = base.getZ();
        if (!soil(x, y - 1, z) || !l.getBlockState(p.set(x, y, z)).canBeReplaced() || !l.getFluidState(p).isEmpty()) return false;
        int high = 11 + r.nextInt(12), crown = 2 + r.nextInt(2 + high / 6);
        for (int k = 0; k < high - 1; k++) log(x, y + k, z, LOG);
        for (int k = crown; k <= high; k++) {
            double t = (high - k) / (double) (high - crown), rad = 0.4 + 2.5 * Math.pow(t, 0.8) - ((high - k) % 2 == 1 ? 0 : 0.9 * Math.min(1, t * 3));
            if (k == crown) rad -= 0.8;
            int e = (int) Math.ceil(rad);
            for (int i = -e; i <= e; i++) {
                for (int j = -e; j <= e; j++) {
                    double far = Math.sqrt(i * i + j * j);
                    if (far > rad + 0.25 || far > 1.8 && r.nextInt(5) == 0) continue;
                    leaf(x + i, y + k, z + j, Math.abs(i) + Math.abs(j));
                }
            }
        }
        return true;
    }

    // ------------------------------------------------------------ 松

    /** 岩に立つ、曲がった松 */
    boolean matsu(BlockPos base) {
        int x = base.getX(), y = base.getY(), z = base.getZ();
        if (!firm(x, y - 1, z) || !l.getBlockState(p.set(x, y, z)).canBeReplaced() || !l.getBlockState(p.set(x, y, z)).getFluidState().isEmpty()) return false;
        int high = 4 + r.nextInt(4);
        double a = r.nextDouble() * 6.28, fx = x, fz = z, lean = 0.25 + r.nextDouble() * 0.35;
        int px = x, pz = z;
        for (int k = 0; k <= high; k++) {
            if (k == high / 2) a += 1.6 + r.nextDouble(); // くの字に曲がる
            if (k > 0) {
                fx += Math.cos(a) * lean;
                fz += Math.sin(a) * lean;
            }
            int nx = (int) Math.round(fx), nz = (int) Math.round(fz);
            if (nx != px && nz != pz) log(nx, y + k, pz, WOOD);
            log(nx, y + k, nz, LOG);
            px = nx;
            pz = nz;
            if (k >= 2 && k < high && r.nextInt(2) == 0) {
                double b = a + (r.nextBoolean() ? 1.4 : -1.4) + r.nextDouble() * 0.6;
                int ex = (int) Math.round(fx + Math.cos(b) * 2.2), ez = (int) Math.round(fz + Math.sin(b) * 2.2);
                log((px + ex) / 2, y + k, (pz + ez) / 2, WOOD);
                log(ex, y + k, ez, WOOD);
                pad(ex, y + k + 1, ez, 1.7, 0);
            }
        }
        pad(px, y + high + 1, pz, 2.6, 1);
        return true;
    }

    // ------------------------------------------------------------ 置く

    private void ground(int x, int y, int z, Consumer<BlockPos> f) {
        for (int k = 3; k >= -4; k--) {
            if (l.getBlockState(p.set(x, y + k, z)).isAir() && soil(x, y + k - 1, z)) {
                f.accept(new BlockPos(x, y + k, z));
                return;
            }
        }
    }

    boolean soil(int x, int y, int z) {
        BlockState s = l.getBlockState(p.set(x, y, z));
        return s.is(BlockTags.DIRT) || s.is(BlockTags.SNOW) || s.is(Blocks.GRAVEL);
    }

    private boolean firm(int x, int y, int z) {
        BlockState s = l.getBlockState(p.set(x, y, z));
        return s.is(BlockTags.DIRT) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(Blocks.GRAVEL) || s.is(Blocks.COBBLESTONE);
    }

    private void log(int x, int y, int z, BlockState s) {
        BlockState o = l.getBlockState(p.set(x, y, z));
        if ((o.canBeReplaced() || o.is(BlockTags.LEAVES) || o.is(BlockTags.LOGS) || o.is(BlockTags.DIRT) || o.is(BlockTags.FLOWERS) || o.is(BlockTags.SAPLINGS) || o.is(Blocks.MOSS_CARPET)) && l.ensureCanWrite(p)) l.setBlock(p, s, 2 | 16);
    }

    private void leaf(int x, int y, int z, int far) {
        if (far > 6) return;
        BlockState o = l.getBlockState(p.set(x, y, z));
        if (o.is(BlockTags.LEAVES) ? o.getValue(LeavesBlock.DISTANCE) > Math.max(1, far) : o.isAir()) {
            if (l.ensureCanWrite(p)) l.setBlock(p, LEAF.setValue(LeavesBlock.DISTANCE, Math.max(1, far)), 2 | 16);
        }
    }

    private void put(int x, int y, int z, BlockState s) {
        if (l.getBlockState(p.set(x, y, z)).isAir() && s.canSurvive(l, p) && l.ensureCanWrite(p)) l.setBlock(p, s, 2 | 16);
    }

    /** 岩から垂れる蔦。pos は空気のマス */
    void vine(BlockPos at, Direction wall, int len) {
        BlockPos.MutableBlockPos q = at.mutable();
        for (int i = 0; i < len; i++, q.move(Direction.DOWN)) {
            if (!l.getBlockState(q).isAir() || !l.ensureCanWrite(q)) return;
            if (i == 0 && !VineBlock.isAcceptableNeighbour(l, q.relative(wall), wall)) return;
            l.setBlock(q, Blocks.VINE.defaultBlockState().setValue(VineBlock.getPropertyForFace(wall), true), 2 | 16);
        }
    }
}
