package dev.kiso.ninkai.client.item.soubi;

import dev.kiso.ninkai.client.cloth.ClothGrid;
import dev.kiso.ninkai.client.cloth.ClothOutfit;
import dev.kiso.ninkai.client.cloth.ClothSheet;
import dev.kiso.ninkai.client.cloth.ClothState;
import dev.kiso.ninkai.util.NkId;
import java.util.Arrays;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** 陣羽織の裾。背の真ん中で割れた左右二枚が、腰から前の襟先までを包む。術を放つと、下から煽られて大きく開く。絵は tools/items/soubi_nuno.py */
final class JinbaoriSuso {
    private static final ResourceLocation TEXTURE = NkId.of("textures/nk/wear/soubi/jinbaori_suso.png"), GLOW = NkId.of("textures/nk/wear/soubi/jinbaori_suso_glow.png");
    static final ClothOutfit OUTFIT = new ClothOutfit("jinbaori_suso", TEXTURE, new ClothOutfit.Look() {
        @Override
        public ResourceLocation texture(LivingEntity e) {
            return TEXTURE;
        }

        @Override
        public ResourceLocation glow(LivingEntity e) {
            return SoubiFx.flash(e, SoubiFx.JINBAORI) > 0.02F ? GLOW : null;
        }

        @Override
        public float glowing(LivingEntity e, ClothState s) {
            return SoubiFx.flash(e, SoubiFx.JINBAORI);
        }
    }, JinbaoriSuso::flare, half(1), half(-1)).over(2.1F);

    private static final Matrix4f HIPS = new Matrix4f();
    private static final Vector3f V = new Vector3f();
    /** 列ごとの、開く向き（腰から見て。x は外へ） */
    private static final float[][] OUT = {{0.25F, 1F}, {0.8F, 0.75F}, {1F, 0F}, {0.85F, -0.55F}, {0.5F, -0.8F}};

    private JinbaoriSuso() {}

    private static ClothSheet half(int side) {
        float[][] pins = {{0.05F * side, 0.5F, 3.0F}, {3.6F * side, 0.5F, 3.1F}, {5.05F * side, 0.5F, 1.0F}, {5.05F * side, 0.5F, -1.7F}, {3.4F * side, 0.5F, -3.1F}};
        return ClothSheet.of("hips", pins, 5, 10.2F).lengths(10.6F, 10.4F, 9.9F, 9.6F, 9.9F).flare(4.0F, 3.3F, 1.1F, 1.6F).fine(11)
            .uv(0.5F, 0F, 0.5F + 0.5F * side, 0.5F, 0.5F, 0.5F, 0.5F + 0.5F * side, 1F).thick(0.26F, 0.44F).weight(0.8F).phase(side > 0 ? 0.4F : 2.6F);
    }

    /** 気に煽られる: 裾ほど強く外と上へ引く */
    private static void flare(LivingEntity e, ClothState s, float dt) {
        float k = SoubiFx.flash(e, SoubiFx.JINBAORI);
        for (int i = 0; i < 2; i++) {
            ClothGrid g = s.grids[i];
            if (k < 0.03F || !s.bone("hips", HIPS)) {
                Arrays.fill(g.pull, 0F);
                continue;
            }
            int side = i == 0 ? 1 : -1;
            for (int r = 1; r < g.rows; r++) for (int c = 0; c < g.cols; c++) {
                float t = r / (float) (g.rows - 1), wave = 1F + 0.25F * (float) Math.sin(e.tickCount * 0.9F + c * 1.7F + i);
                HIPS.transformPosition(V.set(side * (3F + OUT[c][0] * 6.5F * t * wave), 0.4F - 10F * t + 4.6F * t * t * wave, 3F * Math.signum(OUT[c][1]) + OUT[c][1] * 7F * t * wave));
                int at = (r * g.cols + c) * 3;
                g.goal[at] = V.x;
                g.goal[at + 1] = V.y;
                g.goal[at + 2] = V.z;
                g.pull[r * g.cols + c] = 0.10F * k * t;
            }
        }
    }
}
