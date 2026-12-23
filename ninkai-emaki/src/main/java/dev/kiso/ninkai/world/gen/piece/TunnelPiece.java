package dev.kiso.ninkai.world.gen.piece;

import dev.kiso.ninkai.world.WorldInit;
import dev.kiso.ninkai.world.data.States;
import dev.kiso.ninkai.world.data.Underground;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/** 地下の通路、または螺旋階段の坑。y は「床のブロックの段」 */
public final class TunnelPiece extends StructurePiece {
    private static final int TUNNEL = 0, SHAFT = 1, MOUTH = 2;
    private final ResourceLocation id;
    private final int kind, x0, z0, x1, z1, y0, y1, width, height, light;
    private final boolean rough;

    private TunnelPiece(ResourceLocation id, int kind, int x0, int z0, int x1, int z1, int y0, int y1, int width, int height, boolean rough, int light) {
        super(WorldInit.TUNNEL_PIECE.get(), 0, box(kind, x0, z0, x1, z1, y0, y1, width, height));
        this.id = id;
        this.kind = kind;
        this.x0 = x0;
        this.z0 = z0;
        this.x1 = x1;
        this.z1 = z1;
        this.y0 = y0;
        this.y1 = y1;
        this.width = width;
        this.height = height;
        this.rough = rough;
        this.light = light;
    }

    private static BoundingBox box(int kind, int x0, int z0, int x1, int z1, int y0, int y1, int w, int h) {
        int m = kind == TUNNEL ? w / 2 + 3 : 0;
        return new BoundingBox(Math.min(x0, x1) - m, Math.min(y0, y1) - 2, Math.min(z0, z1) - m, Math.max(x0, x1) + m, Math.max(y0, y1) + (kind == TUNNEL ? h + 3 : 1), Math.max(z0, z1) + m);
    }

    public static TunnelPiece tunnel(ResourceLocation id, int x0, int z0, int x1, int z1, int y0, int y1, Underground.Tunnel t) {
        return new TunnelPiece(id, TUNNEL, x0, z0, x1, z1, y0, y1, t.width(), t.height(), t.rough(), t.light());
    }

    /** 坑: bottom=下の床の段、top=地上の床の段 */
    public static TunnelPiece shaft(ResourceLocation id, int x, int z, int bottom, int top) {
        return new TunnelPiece(id, SHAFT, x - 3, z - 3, x + 3, z + 3, bottom, top, 5, 0, false, 0);
    }

    public boolean isShaft() { return kind == SHAFT; }

    /** 入口の建物を置いた後で、床に穴を開け直すための部分 */
    public TunnelPiece mouth() { return new TunnelPiece(id, MOUTH, x0, z0, x1, z1, y1 - 3, y1, 5, 0, false, 0); }

    public TunnelPiece(StructurePieceSerializationContext ctx, CompoundTag t) {
        super(WorldInit.TUNNEL_PIECE.get(), t);
        int[] a = t.getIntArray("a");
        id = ResourceLocation.parse(t.getString("s"));
        kind = a[0];
        x0 = a[1];
        z0 = a[2];
        x1 = a[3];
        z1 = a[4];
        y0 = a[5];
        y1 = a[6];
        width = a[7];
        height = a[8];
        rough = a[9] == 1;
        light = a[10];
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag t) {
        t.putString("s", id.toString());
        t.putIntArray("a", new int[] {kind, x0, z0, x1, z1, y0, y1, width, height, rough ? 1 : 0, light});
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager sm, ChunkGenerator gen, RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos pivot) {
        Underground def = level.registryAccess().registryOrThrow(Underground.REGISTRY).get(id);
        Map<String, States> m = def == null ? Map.of() : def.materials();
        if (kind == TUNNEL) {
            carve(level, box, mat(m, "tunnel_wall"), mat(m, "tunnel_floor"), mat(m, "tunnel_light"), mat(m, "stair"));
        } else {
            shaft(level, box, mat(m, "tunnel_wall"), mat(m, "tunnel_floor"), mat(m, "stair"), mat(m, "tunnel_light"));
        }
    }

    private static States mat(Map<String, States> m, String k) { return m.getOrDefault(k, DefaultMaterials.get(k)); }

    private void carve(WorldGenLevel level, BoundingBox box, States wall, States floor, States lamp, States stair) {
        boolean ax = x0 != x1;
        int len = Math.abs(ax ? x1 - x0 : z1 - z0), dir = Integer.signum(ax ? x1 - x0 : z1 - z0);
        Direction d = ax ? (dir > 0 ? Direction.EAST : Direction.WEST) : dir > 0 ? Direction.SOUTH : Direction.NORTH;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int half = width / 2;
        for (int s = 0; s <= len; s++) {
            int y = level(s, len), next = level(Math.min(len, s + 1), len);
            for (int t = -half - 1; t <= half + 1; t++) {
                int x = ax ? x0 + dir * s : x0 + t, z = ax ? z0 + t : z0 + dir * s;
                if (x < box.minX() || x > box.maxX() || z < box.minZ() || z > box.maxZ()) {
                    continue;
                }
                double wob = rough ? Worldgen.noise(x * 0.35, z * 0.35, 21) * 2 : 0;
                int top = y + height + (int) wob;
                for (int yy = y; yy <= top + 1; yy++) {
                    boolean shell = Math.abs(t) > half || yy == y || yy == top + 1 || yy == top && Math.abs(t) == half;
                    p.set(x, yy, z);
                    if (!shell) {
                        Worldgen.set(level, p, Blocks.AIR.defaultBlockState());
                    } else if (s > 2 && s < len - 2) {
                        BlockState now = level.getBlockState(p);
                        boolean open = now.isAir() || !now.getFluidState().isEmpty();
                        if (yy == y && Math.abs(t) <= half) {
                            Worldgen.set(level, p, Worldgen.mix(floor, x, yy, z));
                        } else if (!rough || open) {
                            Worldgen.set(level, p, Worldgen.mix(wall, x, yy, z));
                        }
                    }
                }
                if (next != y && Math.abs(t) <= half) {
                    // 段差は低い側に、登る向きの階段
                    BlockState st = stair.first();
                    if (next > y) {
                        Worldgen.set(level, p.set(x, y + 1, z), st.trySetValue(BlockStateProperties.HORIZONTAL_FACING, d));
                    }
                }
                if (s > 0 && level(s - 1, len) > y && Math.abs(t) <= half) {
                    Worldgen.set(level, p.set(x, y + 1, z), stair.first().trySetValue(BlockStateProperties.HORIZONTAL_FACING, d.getOpposite()));
                }
                if (light > 0 && t == 0 && s % light == light / 2 && s > 2 && s < len - 2) {
                    int hy = top - (height > 3 ? 0 : 0);
                    p.set(x, hy, z);
                    if (level.isEmptyBlock(p)) {
                        BlockState l = lamp.first();
                        if (level.getBlockState(p.above()).isAir()) {
                            Worldgen.set(level, p.above(), Worldgen.mix(wall, x, hy + 1, z));
                        }
                        Worldgen.set(level, p, l.hasProperty(LanternBlock.HANGING) ? l.setValue(LanternBlock.HANGING, true) : l);
                    }
                }
            }
        }
    }

    private int level(int s, int len) { return Math.round(y0 + (y1 - y0) * Math.clamp((s - 3) / (float) Math.max(1, len - 6), 0F, 1F)); }

    private void shaft(WorldGenLevel level, BoundingBox box, States wall, States floor, States stair, States lamp) {
        int cx = (x0 + x1) / 2, cz = (z0 + z1) / 2;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int y = kind == MOUTH ? y1 : y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    if (!box.isInside(p.set(x, y, z))) {
                        continue;
                    }
                    int r = Math.max(Math.abs(x - cx), Math.abs(z - cz));
                    if (r == 3) {
                        if (kind == SHAFT) {
                            Worldgen.set(level, p, Worldgen.mix(wall, x, y, z));
                        }
                    } else if (y == y0 && kind == SHAFT) {
                        Worldgen.set(level, p, Worldgen.mix(floor, x, y, z));
                    } else if (r <= 1 && kind == SHAFT) {
                        Worldgen.set(level, p, Worldgen.mix(wall, x, y, z));      // 中央の太い柱
                    } else if (r == 2) {
                        Worldgen.set(level, p, Blocks.AIR.defaultBlockState());
                    }
                }
            }
        }
        // 外周16マスの螺旋。角は踊り場
        int[][] ring = new int[16][];
        int n = 0;
        for (int i = -2; i < 2; i++) ring[n++] = new int[] {i, -2, 0};
        for (int i = -2; i < 2; i++) ring[n++] = new int[] {2, i, 1};
        for (int i = 2; i > -2; i--) ring[n++] = new int[] {i, 2, 2};
        for (int i = 2; i > -2; i--) ring[n++] = new int[] {-2, i, 3};
        Direction[] go = {Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.NORTH};
        int y = y1;
        for (int i = 1; y > y0; i++) {
            int[] c = ring[i & 15];
            boolean corner = (i & 3) == 0;
            p.set(cx + c[0], y, cz + c[1]);
            if (corner) {
                if (box.isInside(p) && (kind == SHAFT || y == y1)) {
                    Worldgen.set(level, p.set(cx + c[0], y - 1 + 1, cz + c[1]), Blocks.AIR.defaultBlockState());
                    Worldgen.set(level, p.set(cx + c[0], y, cz + c[1]).move(0, -1, 0), Worldgen.mix(floor, p.getX(), y, p.getZ()));
                    if (kind == SHAFT && (i & 7) == 0) {
                        Worldgen.set(level, p.set(cx + Integer.signum(c[0]), y + 1, cz + Integer.signum(c[1])), Blocks.SHROOMLIGHT.defaultBlockState());
                    }
                }
                continue;
            }
            if (box.isInside(p) && (kind == SHAFT || y >= y1 - 1)) {
                Worldgen.set(level, p, stair.first().trySetValue(BlockStateProperties.HORIZONTAL_FACING, go[c[2]].getOpposite()));
                BlockPos below = p.below();
                if (kind == SHAFT && y - 1 > y0) {
                    Worldgen.set(level, below, Worldgen.mix(wall, below.getX(), below.getY(), below.getZ()));
                }
            }
            y--;
        }
    }
}
