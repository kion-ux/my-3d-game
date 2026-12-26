package dev.kiso.ninkai.client.item.soubi;

import dev.kiso.ninkai.client.cloth.ClothGrid;
import dev.kiso.ninkai.client.cloth.ClothOutfit;
import dev.kiso.ninkai.client.cloth.ClothSheet;
import dev.kiso.ninkai.client.cloth.ClothState;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.item.soubi.HaoriItem;
import dev.kiso.ninkai.util.NkId;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** 属性の羽織の、腰から下の布と、織り柄の上を流れる光。絵は tools/items/soubi_nuno.py と tools/nk/content/soubi_haori.py */
final class HaoriSuso {
    /** 光の流れのこま数（soubi_monyou.py の FRAMES）と、1こまの長さ(tick) */
    private static final int FRAMES = 12;
    private static final Map<String, HaoriSuso> ALL = new HashMap<>();
    private static final Matrix4f HIPS = new Matrix4f();
    private static final Vector3f V = new Vector3f();
    private static final float[][] OUT = {{0.2F, 1F}, {0.7F, 0.8F}, {1F, 0F}, {0.85F, -0.55F}, {0.45F, -0.8F}};

    final ClothOutfit outfit;
    private final ResourceLocation[] body = new ResourceLocation[FRAMES], hem = new ResourceLocation[FRAMES];
    private final float beat;

    private HaoriSuso(String element) {
        String at = "textures/nk/wear/soubi/haori_" + element;
        for (int i = 0; i < FRAMES; i++) {
            body[i] = NkId.of(at + "_glow_" + i + ".png");
            hem[i] = NkId.of(at + "_suso_glow_" + i + ".png");
        }
        beat = switch (element) {
            case "ikazuchi" -> 1.6F;
            case "iwao" -> 5F;
            case "mio" -> 3.4F;
            default -> 2.6F;
        };
        ResourceLocation cloth = NkId.of(at + "_suso.png");
        outfit = new ClothOutfit("haori_" + element, cloth, new ClothOutfit.Look() {
            @Override
            public ResourceLocation texture(LivingEntity e) {
                return cloth;
            }

            @Override
            public ResourceLocation glow(LivingEntity e) {
                return hem[frame(e)];
            }

            @Override
            public float glowing(LivingEntity e, ClothState s) {
                return light(e);
            }
        }, HaoriSuso::flare, half(1), half(-1)).seam(2).over(2.4F);
    }

    static HaoriSuso of(HaoriItem h) {
        return ALL.computeIfAbsent(h.element, HaoriSuso::new);
    }

    void style(NkModelInstance m) {
        if (!(m.entity() instanceof LivingEntity e)) return;
        m.glowTexture = body[frame(e)];
        m.glow = light(e);
    }

    /** 術を放った後は、光が速く流れる */
    private int frame(LivingEntity e) {
        float t = (e.tickCount + e.getId() * 7) / beat + 9F * SoubiFx.flash(e, SoubiFx.HAORI);
        return Mth.positiveModulo((int) t, FRAMES);
    }

    private static float light(LivingEntity e) {
        return 0.42F + 0.58F * SoubiFx.flash(e, SoubiFx.HAORI);
    }

    private static ClothSheet half(int side) {
        float[][] pins = {{0.05F * side, 0.6F, 3.25F}, {3.8F * side, 0.6F, 3.35F}, {5.3F * side, 0.6F, 1.1F}, {5.3F * side, 0.6F, -1.8F}, {3.5F * side, 0.6F, -3.35F}};
        return ClothSheet.of("hips", pins, 6, 11.4F).lengths(11.6F, 11.5F, 11.2F, 11.2F, 11.6F).flare(4.4F, 3.5F, 1.15F, 1.8F).fine(11)
            .uv(0.5F, 0F, 0.5F + 0.5F * side, 0.5F, 0.5F, 0.5F, 0.5F + 0.5F * side, 1F).thick(0.26F, 0.4F).weight(0.95F).phase(side > 0 ? 0.9F : 3.3F);
    }

    /** 気に煽られて、裾がふわりと開く */
    private static void flare(LivingEntity e, ClothState s, float dt) {
        float k = SoubiFx.flash(e, SoubiFx.HAORI);
        for (int i = 0; i < 2; i++) {
            ClothGrid g = s.grids[i];
            if (k < 0.03F || !s.bone("hips", HIPS)) {
                Arrays.fill(g.pull, 0F);
                continue;
            }
            int side = i == 0 ? 1 : -1;
            for (int r = 1; r < g.rows; r++) for (int c = 0; c < g.cols; c++) {
                float t = r / (float) (g.rows - 1), wave = 1F + 0.22F * Mth.sin(e.tickCount * 0.8F + c * 1.9F + i);
                HIPS.transformPosition(V.set(side * (3.2F + OUT[c][0] * 6F * t * wave), 0.4F - 11F * t + 4F * t * t * wave, 3.2F * Math.signum(OUT[c][1]) + OUT[c][1] * 6.5F * t * wave));
                int at = (r * g.cols + c) * 3;
                g.goal[at] = V.x;
                g.goal[at + 1] = V.y;
                g.goal[at + 2] = V.z;
                g.pull[r * g.cols + c] = 0.09F * k * t;
            }
        }
    }
}
