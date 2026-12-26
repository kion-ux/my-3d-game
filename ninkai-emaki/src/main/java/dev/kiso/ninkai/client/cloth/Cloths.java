package dev.kiso.ninkai.client.cloth;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.kiso.ninkai.client.model.NkClock;
import dev.kiso.ninkai.client.model.NkDraw;
import dev.kiso.ninkai.client.model.NkRenderTypes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * 布の物理の入口。人型なら誰にでも（プレイヤー・里の人・敵・防具立て）着せられる。
 * <pre>{@code
 * Cloths.provide((e, out) -> { if (wearsSash(e)) out.accept(SASH); });
 * static final ClothOutfit SASH = ClothOutfit.plain("sash", "nk/wear/sash", ClothSheet.strip("hips", 3, 0, 2.6F, 2.4F, 16));
 * }</pre>
 * 描画は {@code NkWearables} と同じ所から呼ばれるので、骨・試着人形・透明化・傷の赤みはそろって効く。
 */
public final class Cloths {
    @FunctionalInterface
    public interface Provider {
        void collect(LivingEntity e, Consumer<ClothOutfit> out);
    }

    private static final List<Provider> PROVIDERS = new CopyOnWriteArrayList<>();
    private static final Map<LivingEntity, Map<ClothOutfit, ClothState>> WORN = new com.google.common.collect.MapMaker().weakKeys().makeMap();
    private static final List<ClothOutfit> OUT = new ArrayList<>();
    private static final Matrix4f DRAW = new Matrix4f(), PLACE = new Matrix4f();

    private Cloths() {}

    public static void provide(Provider p) {
        PROVIDERS.add(p);
    }

    public static void clear() {
        WORN.clear();
    }

    /** 画像の読み直し */
    public static void reload() {
        ClothArt.clear();
    }

    /** いま計算している布。描かれていなければ null */
    @Nullable
    public static ClothState state(LivingEntity e, ClothOutfit o) {
        Map<ClothOutfit, ClothState> m = WORN.get(e);
        return m == null ? null : m.get(o);
    }

    /** {@code NkWearables} から、体を描くたびに呼ばれる。 @param pose 描く所 @param model モデル(px) → pose の空間 */
    public static void render(LivingEntity e, ClothBody.Bones bones, Matrix4f pose, Matrix4f model, MultiBufferSource buffers, int light, int overlay, NkDraw.Visibility vis, float dissolve) {
        if (PROVIDERS.isEmpty() || vis == NkDraw.Visibility.HIDDEN || dissolve > 0.6F) return;
        OUT.clear();
        for (Provider p : PROVIDERS) p.collect(e, OUT::add);
        if (OUT.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = mc.getTimer().getGameTimeDeltaPartialTick(mc.level == null || !mc.level.tickRateManager().isEntityFrozen(e));
        Vec3 feet = e.getPosition(partial);
        long from = System.nanoTime();
        pose.mul(model, DRAW);
        boolean real = NkClock.inWorld();
        float far = real ? (float) Math.sqrt(DRAW.m30() * DRAW.m30() + DRAW.m31() * DRAW.m31() + DRAW.m32() * DRAW.m32()) : 0F;
        if (far > 72F) return;
        Map<ClothOutfit, ClothState> mine = WORN.computeIfAbsent(e, k -> new HashMap<>());
        for (ClothOutfit o : List.copyOf(OUT)) {
            ClothState s = mine.computeIfAbsent(o, ClothState::new);
            if (real) {
                Vec3 at = feet.subtract(NkClock.camera());
                PLACE.set(DRAW).setTranslation(DRAW.m30() - (float) at.x, DRAW.m31() - (float) at.y, DRAW.m32() - (float) at.z);
            } else {
                PLACE.rotationY((180F - Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot)) * Mth.DEG_TO_RAD).scale(0.9375F * e.getScale() / 16F);
            }
            long begin = System.nanoTime();
            s.update(e, feet, NkClock.now(), NkClock.frame(), PLACE, bones, far, real);
            solved += System.nanoTime() - begin;
            draw(e, s, new Matrix4f(DRAW).mul(s.drawn()), buffers, light, overlay, vis, far, real);
        }
        spent += System.nanoTime() - from;
        drawn++;
    }

    /** 重さを測るための、積み上げた時間(ナノ秒)と人数 */
    public static long spent, solved, drawn;

    static void draw(LivingEntity e, ClothState s, Matrix4f m, MultiBufferSource buffers, int light, int overlay, NkDraw.Visibility vis, float far, boolean real) {
        int lod = far < 11F ? 0 : far < 30F ? 1 : 2;
        ClothMesh.eye(real ? m : null);
        ResourceLocation tex = s.outfit.look.texture(e), glow = s.outfit.look.glow(e);
        boolean ghost = vis != NkDraw.Visibility.NORMAL;
        VertexConsumer out = buffers.getBuffer(ghost ? RenderType.entityTranslucentCull(tex) : RenderType.entityCutout(tex));
        int color = ghost ? 0x26FFFFFF : 0xFFFFFFFF;
        for (int i = 0; i < s.meshes.length; i++) {
            ClothMesh q = s.meshes[i];
            q.build(lod);
            q.draw(m, out, color, light, overlay, -1F, 0F);
            if (lod == 0) q.rim(m, out, ClothArt.rim(s.outfit.shape, s.outfit.sheets.get(i)), color, light, overlay, -1F);
        }
        float k = glow == null || ghost ? 0F : Mth.clamp(s.outfit.look.glowing(e, s), 0F, 1F);
        if (k < 0.02F) return;
        VertexConsumer lit = buffers.getBuffer(NkRenderTypes.glow(glow, false));
        int c = (int) (k * 255F) << 24 | 0xFFFFFF;
        float beat = s.outfit.look.pulse() <= 0F ? -1F : (float) (NkClock.now() * 0.05 * s.outfit.look.pulse() % (Math.PI * 200));
        for (int i = 0; i < s.meshes.length; i++) {
            s.meshes[i].draw(m, lit, c, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, beat, 0F);
            if (lod == 0) s.meshes[i].rim(m, lit, ClothArt.rim(s.outfit.shape, s.outfit.sheets.get(i)), c, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, beat);
        }
    }
}
