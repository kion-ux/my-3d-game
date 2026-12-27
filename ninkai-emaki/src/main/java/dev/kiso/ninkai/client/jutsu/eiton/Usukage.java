package dev.kiso.ninkai.client.jutsu.eiton;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 影をなくした者の見え方。体も鎧も持ち物も半ば透け、色が薄れ、足もとの影が落ちない。
 * 本来の描画をもう一度、薄い描画種別へ差し替えて流し直すだけなので、どんな生き物にも効く。
 */
final class Usukage {
    private static final float KOSA = 0.46F;
    private static final Pattern E = Pattern.compile("Optional\\[([a-z0-9_.-]+:[a-z0-9_./-]+)\\]");
    /** 実体 → {始まり, 終わり}（ゲーム時刻） */
    private static final Map<Integer, long[]> USUI = new HashMap<>();
    private static final Map<RenderType, RenderType> KAE = new HashMap<>();
    /** 影を落とさせないために、この1枚だけ見えない印を付けた者 */
    private static final List<LivingEntity> SHIRUSHI = new ArrayList<>();
    private static boolean nagashi;

    private Usukage() {}

    static void init() {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RenderLivingEvent.Pre.class, Usukage::mae);
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, e -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) modosu();
        });
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, e -> modosu());
    }

    static void hajime(LivingEntity e, int naga) {
        long t = e.level().getGameTime();
        USUI.put(e.getId(), new long[] {t, t + naga});
    }

    static void owari(LivingEntity e) {
        long[] t = USUI.get(e.getId());
        if (t != null) t[1] = Math.min(t[1], e.level().getGameTime() + 5);
    }

    private static void modosu() {
        for (LivingEntity e : SHIRUSHI) e.setInvisible(false);
        SHIRUSHI.clear();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void mae(RenderLivingEvent.Pre<?, ?> e) {
        if (nagashi || USUI.isEmpty() || Kage.utsushiteiru()) return;
        LivingEntity x = e.getEntity();
        long[] t = USUI.get(x.getId());
        if (t == null || x.isInvisible()) return;
        float now = x.level().getGameTime() + e.getPartialTick();
        if (now > t[1] || now < t[0] - 2 || !x.isAlive()) {
            USUI.remove(x.getId());
            return;
        }
        float k = CoreCurve.smooth((now - t[0]) / 8) * (1 - CoreCurve.smooth((now - t[1] + 5) / 5));
        MultiBufferSource moto = e.getMultiBufferSource();
        float a = Mth.lerp(k, 1, KOSA + 0.05F * Mth.sin(now * 0.21F));
        nagashi = true;
        try {
            ((LivingEntityRenderer) e.getRenderer()).render(x, Mth.lerp(e.getPartialTick(), x.yRotO, x.getYRot()), e.getPartialTick(), e.getPoseStack(), type -> {
                RenderType u = KAE.computeIfAbsent(type, Usukage::usui);
                return u == type ? moto.getBuffer(type) : new Usu(moto.getBuffer(u), a, k);
            }, e.getPackedLight());
        } finally {
            nagashi = false;
        }
        e.setCanceled(true);
        x.setInvisible(true);
        SHIRUSHI.add(x);
    }

    /** 同じ絵の、透ける描画種別。差し替えられない物はそのまま */
    private static RenderType usui(RenderType t) {
        String s = t.toString();
        if (!s.startsWith("RenderType[entity_") && !s.startsWith("RenderType[armor_cutout") && !s.startsWith("RenderType[item_entity")) return t;
        Matcher m = E.matcher(s);
        return m.find() ? RenderType.entityTranslucent(ResourceLocation.parse(m.group(1))) : t;
    }

    /** 点の色を薄め、わずかに藍へ寄せる */
    private record Usu(VertexConsumer to, float a, float k) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            to.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int al) {
            to.setColor((int) (r * (1 - 0.26F * k)), (int) (g * (1 - 0.18F * k)), b, (int) (al * a));
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            to.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            to.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            to.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            to.setNormal(x, y, z);
            return this;
        }
    }
}
