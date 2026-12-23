package dev.kiso.ninkai.client.block;

import dev.kiso.ninkai.block.RidgeBlock;
import dev.kiso.ninkai.block.SlopeBlock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.RenderTypeGroup;
import net.neoforged.neoforge.client.model.IDynamicBakedModel;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;

/**
 * {@link MeshModel} を焼いた物。隣が詰まったブロックの時だけ出る面を持てる。
 * 屋根の下の三角の隙間は、下の壁と同じ絵(skin)で塞ぐ。壁の種類ごとに妻壁の部品を用意しなくてよい。
 */
final class MeshBakedModel implements IDynamicBakedModel {
    /** 向きごとの隣のブロック。塞ぐ相手にならない所は null */
    private static final ModelProperty<BlockState[]> AROUND = new ModelProperty<>();
    private static final Direction[] LOOK = {Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};

    private record Cond(MeshModel.Face face, @Nullable BakedQuad quad, Direction when) {}

    private final Map<Direction, List<BakedQuad>> culled = MeshModel.sides();
    private final List<BakedQuad> free = new ArrayList<>();
    private final List<Cond> cond = new ArrayList<>();
    private final Map<BlockState, Map<Direction, TextureAtlasSprite>> skins = new ConcurrentHashMap<>();
    private final boolean ao, blockLight, gui3d;
    private final ItemTransforms transforms;
    private final ItemOverrides overrides;
    private final TextureAtlasSprite particle;
    @Nullable
    private final RenderTypeGroup types;

    MeshBakedModel(IGeometryBakingContext ctx, TextureAtlasSprite particle, ItemOverrides overrides) {
        ao = ctx.useAmbientOcclusion();
        blockLight = ctx.useBlockLight();
        gui3d = ctx.isGui3d();
        transforms = ctx.getTransforms();
        this.overrides = overrides;
        this.particle = particle;
        types = ctx.getRenderTypeHint() == null ? null : ctx.getRenderType(ctx.getRenderTypeHint());
    }

    void add(MeshModel.Face f, @Nullable TextureAtlasSprite sprite, @Nullable Direction when) {
        BakedQuad q = sprite == null ? null : quad(f, sprite);
        if (when != null) {
            cond.add(new Cond(f, q, when));
        } else if (f.cull() != null) {
            culled.get(f.cull()).add(q);
        } else {
            free.add(q);
        }
    }

    MeshBakedModel freeze() {
        culled.replaceAll((d, l) -> List.copyOf(l));
        return this;
    }

    private static BakedQuad quad(MeshModel.Face f, TextureAtlasSprite s) {
        int[] a = new int[32];
        float k = s.uvShrinkRatio(), mu = 0, mv = 0;
        for (int v = 0; v < 4; v++) {
            mu += f.uv()[v * 2] / 4;
            mv += f.uv()[v * 2 + 1] / 4;
        }
        int light = f.glow() << 4 | f.glow() << 20;
        for (int v = 0; v < 4; v++) {
            int o = v * 8;
            a[o] = Float.floatToRawIntBits(f.pos()[v * 3]);
            a[o + 1] = Float.floatToRawIntBits(f.pos()[v * 3 + 1]);
            a[o + 2] = Float.floatToRawIntBits(f.pos()[v * 3 + 2]);
            a[o + 3] = f.color()[v];
            a[o + 4] = Float.floatToRawIntBits(s.getU(Mth.lerp(k, f.uv()[v * 2], mu)));
            a[o + 5] = Float.floatToRawIntBits(s.getV(Mth.lerp(k, f.uv()[v * 2 + 1], mv)));
            a[o + 6] = light;
            a[o + 7] = f.normal()[v];
        }
        return new BakedQuad(a, -1, f.dir(), s, false, f.ao());
    }

    // ---- 隣を見る面
    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        if (cond.isEmpty()) {
            return data;
        }
        BlockState[] around = new BlockState[6];
        for (Direction d : LOOK) {
            BlockPos q = pos.relative(d);
            BlockState o = level.getBlockState(q);
            if (o.canOcclude() && !(o.getBlock() instanceof SlopeBlock) && !(o.getBlock() instanceof RidgeBlock)
                && Block.isFaceFull(o.getOcclusionShape(level, q), d.getOpposite())) {
                around[d.ordinal()] = o;
            }
        }
        return data.derive().with(AROUND, around).build();
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand, ModelData data, @Nullable RenderType type) {
        List<BakedQuad> base = side == null ? free : culled.get(side);
        BlockState[] around = cond.isEmpty() ? null : data.get(AROUND);
        if (around == null) {
            return base;
        }
        List<BakedQuad> out = null;
        for (Cond c : cond) {
            BlockState o = around[c.when.ordinal()];
            if (o != null && c.face.cull() == side) {
                if (out == null) {
                    out = new ArrayList<>(base);
                }
                out.add(c.quad != null ? c.quad : quad(c.face, skin(o, c.face.dir())));
            }
        }
        return out == null ? base : out;
    }

    /** 隣のブロックの、その向きの面の絵 */
    private TextureAtlasSprite skin(BlockState s, Direction d) {
        return skins.computeIfAbsent(s, k -> new ConcurrentHashMap<>()).computeIfAbsent(d, k -> {
            BakedModel m = Minecraft.getInstance().getBlockRenderer().getBlockModel(s);
            RandomSource r = RandomSource.create(42L);
            List<BakedQuad> q = m.getQuads(s, d, r, ModelData.EMPTY, null);
            return q.isEmpty() ? m.getParticleIcon(ModelData.EMPTY) : q.getFirst().getSprite();
        });
    }

    // ---- 決まりごと
    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState s, RandomSource r, ModelData d) {
        return types == null ? IDynamicBakedModel.super.getRenderTypes(s, r, d) : ChunkRenderTypeSet.of(types.block());
    }

    @Override
    public List<RenderType> getRenderTypes(ItemStack stack, boolean fabulous) {
        return types == null ? IDynamicBakedModel.super.getRenderTypes(stack, fabulous) : List.of(fabulous ? types.entityFabulous() : types.entity());
    }

    @Override
    public boolean useAmbientOcclusion() { return ao; }

    @Override
    public boolean isGui3d() { return gui3d; }

    @Override
    public boolean usesBlockLight() { return blockLight; }

    @Override
    public boolean isCustomRenderer() { return false; }

    @Override
    public TextureAtlasSprite getParticleIcon() { return particle; }

    @Override
    public ItemTransforms getTransforms() { return transforms; }

    @Override
    public ItemOverrides getOverrides() { return overrides; }
}
