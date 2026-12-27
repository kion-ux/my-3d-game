package dev.kiso.ninkai.world.chikei;

import java.util.Random;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** 地層。固い層はせり出し、もろい層は引っ込む。崖の段と、縞の色の両方をここから決める。 */
final class Strata {
    static final int N = 512;
    /** 高さごとのせり出し（ブロック）と、岩の種類 */
    final float[] out = new float[N];
    final byte[] kind = new byte[N];

    Strata(int seed) {
        Random r = new Random(seed * 31L + 7);
        int y = 0;
        boolean hard = false;
        while (y < N) {
            int th = hard ? 3 + r.nextInt(5) : 2 + r.nextInt(4);
            float o = hard ? 0.7F + r.nextFloat() * 1.5F : -1.4F + r.nextFloat() * 0.9F;
            byte b = (byte) (hard ? r.nextInt(3) : 3 + r.nextInt(3));
            for (int i = 0; i < th && y < N; i++, y++) {
                out[y] = o;
                kind[y] = b;
            }
            hard = !hard;
        }
    }

    /** 縞の色。粒は散らして、線が機械的に見えないようにする */
    BlockState rock(double y, int grain, boolean sandy) {
        int k = kind[Nami.floor(y + ((grain & 7) == 0 ? 1 : 0)) + 128 & N - 1], g = grain >>> 8 & 15;
        if (sandy) return (k < 2 ? Blocks.SMOOTH_SANDSTONE : k == 3 ? Blocks.STONE : Blocks.SANDSTONE).defaultBlockState();
        return (switch (k) {
            case 0, 1 -> g == 0 ? Blocks.COBBLESTONE : Blocks.STONE;
            case 2 -> g < 2 ? Blocks.STONE : Blocks.ANDESITE;
            case 3 -> g < 2 ? Blocks.COBBLESTONE : Blocks.TUFF;
            case 4 -> g < 3 ? Blocks.STONE : Blocks.ANDESITE;
            default -> g < 2 ? Blocks.ANDESITE : Blocks.TUFF;
        }).defaultBlockState();
    }

    float out(double y) {
        return out[Nami.floor(y) + 128 & N - 1];
    }
}
