package dev.kiso.ninkai.client.fx;

import dev.kiso.ninkai.util.NkId;
import dev.kiso.ninkai.fx.FxPayload;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 燃えている者の炎。バニラの板絵の代わりに、体の表面から舌が立ち、上で細くちぎれ、火の粉が抜ける。 */
public final class BodyFire {
    private static final FxRamp FLAME = FxRamp.stops(0F, 0x2A0508, 0.20F, 0x8A150E, 0.42F, 0xE2400F, 0.64F, 0xFF8A22, 0.84F, 0xFFCF60, 1F, 0xFFFAE0);
    private static final int MOST = 14;
    private static final FxRamp SOOT = FxRamp.stops(0F, 0x0B090B, 0.5F, 0x262124, 0.85F, 0x453C3E, 1F, 0x6A5C58);
    private static final double FAR = 48;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Map<Integer, FxContext> LIT = new HashMap<>();

    private BodyFire() {}

    static void init() {
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> tick(Minecraft.getInstance()));
        // 一人称で画面の下半分を覆う板絵も出さない。代わりに縁が赤く灯る
        NeoForge.EVENT_BUS.addListener(RenderBlockScreenEffectEvent.class, e -> {
            if (e.getOverlayType() == RenderBlockScreenEffectEvent.OverlayType.FIRE) e.setCanceled(true);
        });
    }

    private static void tick(Minecraft mc) {
        if (mc.level == null || mc.isPaused()) {
            if (mc.level == null) LIT.clear();
            return;
        }
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        List<Entity> all = new ArrayList<>();
        for (Entity e : mc.level.entitiesForRendering()) if (e.displayFireAnimation() && !e.isInvisible() && e.distanceToSqr(cam) < FAR * FAR) all.add(e);
        LIT.keySet().removeIf(id -> all.stream().noneMatch(e -> e.getId() == id));
        if (all.size() > MOST) all.sort(Comparator.comparingDouble(e -> e.distanceToSqr(cam)));
        for (int i = 0; i < Math.min(MOST, all.size()); i++) {
            Entity e = all.get(i);
            FxContext c = LIT.computeIfAbsent(e.getId(), id -> new FxContext(new FxPayload(NkId.of("body_fire"), e.position(), UP, e.position(), 1, -1, id, -1, id * 31, new float[0])));
            burn(c, e, mc);
        }
    }

    private static void burn(FxContext c, Entity e, Minecraft mc) {
        boolean me = e == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
        // 三人称でカメラと術者の間に入った者の炎は、画面を塞ぐので立てない
        if (e != mc.getCameraEntity() && !mc.options.getCameraType().isFirstPerson() && e.position().add(0, e.getBbHeight() / 2, 0).distanceToSqr(mc.gameRenderer.getMainCamera().getPosition()) < 3.4 * 3.4) return;
        if (me && e.tickCount % 6 == 0) FxScreen.vignette(0xE2400F, 0.32F, 4, 8);
        float w = Mth.clamp(e.getBbWidth(), 0.4F, 4), h = Mth.clamp(e.getBbHeight(), 0.4F, 6), s = Mth.clamp((w + h) * 0.42F, 0.4F, 2.2F);
        Vec3 v = e.getDeltaMovement(), at = e.position();
        int n = me ? 1 : 2 + (int) (s * 1.3F + c.random.nextFloat());
        for (int i = 0; i < n; i++) {
            float a = c.rand(0, Mth.TWO_PI), y = c.random.nextFloat();
            // 下は体に沿って広く、上は肩と頭から細く
            double r = w * 0.5 * (1.05 - 0.35 * y);
            Vec3 o = new Vec3(Mth.sin(a), 0, Mth.cos(a));
            float big = s * (0.56F - 0.16F * y) * (me ? 0.7F : 1);
            c.emit(c.random.nextInt(3) == 0 ? "fire_tongue_b" : "fire_tongue").ramp(FLAME).glow(0.18F).bloom(0.4F).at(at.add(o.x * r, h * (me ? 0.35 * y : 0.06 + 0.82 * y), o.z * r)).dir(o.scale(0.25).add(UP).normalize(), 12).speed(0.03F, 0.08F).inherit(v.scale(0.55)).lift(0.010F).drag(0.92F).life(8, 15).size(big * 0.75F, big * 1.25F)
                .sizeCurve(Curve.of(0, 0.45F, 0.3F, 1, 1, 0.45F)).erode(Curve.of(0, 0, 0.5F, 0.08F, 1, 0.9F)).rotation(-14, 14).burst(1);
        }
        if (c.random.nextFloat() < 0.5F * s) c.emit("fire_ember").ramp(FLAME).glow(0.8F).bloom(0.7F).at(at.add(0, h * 0.7, 0)).sphere(w * 0.5F).upward(30).speed(0.05F, 0.14F).inherit(v.scale(0.4)).turbulence(0.012F, 0.7F).gravity(-0.004F).drag(0.96F).life(14, 30).size(0.03F, 0.07F).playSpeed().burst(1);
        if (!me && e.tickCount % 5 == 0) c.emit("smoke_trail").ramp(SOOT).matte().at(at.add(0, h * 1.15, 0)).sphere(w * 0.3F).upward(14).speed(0.04F, 0.08F).drag(0.96F).life(18, 30).size(s * 0.30F, s * 0.55F).sizeCurve(Curve.of(0, 0.5F, 1, 1.5F)).erode(Curve.of(0, 0.1F, 0.4F, 0.35F, 1, 1)).alpha(0.55F, Curve.of(0, 0, 0.25F, 1, 1, 0.4F)).burst(1);
        if (e.tickCount % 3 == 0) c.light(3.2F * s, 0xFF8A30, 0.55F, 5);
    }
}
