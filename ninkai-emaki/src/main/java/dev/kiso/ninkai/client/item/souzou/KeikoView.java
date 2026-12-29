package dev.kiso.ninkai.client.item.souzou;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.gui.kit.InkFont;
import dev.kiso.ninkai.client.item.ItemBrush;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.model.NkEntityRenderer;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.item.souzou.KeikoDummy;
import dev.kiso.ninkai.item.souzou.KeikoEntities;
import dev.kiso.ninkai.item.souzou.KeikoProp;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.joml.Matrix4f;

/** 稽古場の見た目: 木人・飾り・受けた打撃の数字・現れる時と片づく時の煙 */
final class KeikoView {
    /** 1発ぶんの数字 */
    private static final class Pop {
        final String text;
        final float amount, side;
        final long at;

        Pop(float amount, float side, long at) {
            this.amount = amount;
            this.side = side;
            this.at = at;
            text = number(amount);
        }
    }

    /** 木人ごとの記録 */
    private static final class Tally {
        final List<Pop> pops = new ArrayList<>();
        float total, seconds, tx, tz, vx, vz;
        long last;
    }

    private static final Map<Entity, Tally> TALLIES = new WeakHashMap<>();
    private static final int LIFE = 26, KEEP = 60;

    private KeikoView() {}

    static void init(IEventBus modBus) {
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, e -> {
            e.registerEntityRenderer(KeikoEntities.DUMMY.get(), Dummy::new);
            e.registerEntityRenderer(KeikoEntities.PROP.get(), Prop::new);
        });
        FxRegistry.register("souzou/keiko_kazu", KeikoView::hit);
        FxRegistry.register("souzou/keiko_deru", KeikoView::rise);
        FxRegistry.register("souzou/keiko_kieru", KeikoView::vanish);
    }

    private static String number(float v) {
        return v >= 100 ? Integer.toString(Math.round(v)) : Math.abs(v - Math.round(v)) < 0.05F ? Integer.toString(Math.round(v)) : String.format(Locale.ROOT, "%.1f", v);
    }

    // ------------------------------------------------------------ 効果

    private static void hit(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        Tally t = TALLIES.computeIfAbsent(e, k -> new Tally());
        long now = e.level().getGameTime();
        float d = c.param(0, 0);
        t.pops.add(new Pop(d, c.rand(-0.35F, 0.35F), now));
        if (t.pops.size() > 14) t.pops.removeFirst();
        t.total = c.param(1, d);
        t.seconds = c.param(2, 0);
        t.last = now;
        // 打たれた向きへ、ぐらりと傾いで戻る
        float k = Mth.clamp(4 + d * 0.8F, 5, 22) / (e.getBbHeight() > 3 ? 3 : 1);
        double a = c.random.nextDouble() * Math.PI * 2;
        t.vx += (float) Math.cos(a) * k * 0.35F - k * 0.5F;
        t.vz += (float) Math.sin(a) * k * 0.35F;
        c.emit("rock_chip_2").ramp(ItemBrush.PAPER).matte().heat(0.62F).at(e.position().add(0, e.getBbHeight() * 0.62, 0)).sphere(e.getBbWidth() * 0.45F).outward().speed(0.04F, 0.14F).lift(0.04F).gravity(0.02F).tumble().life(10, 20).size(0.02F, 0.045F).burst(6);
    }

    private static void rise(FxContext c) {
        float w = c.param(0, 0.7F), h = c.param(1, 2);
        FxGround g = c.ground(4);
        FxStyle ring = FxStyle.tile("smoke", "noise").uvA(5, 1).uvB(3, 1).warp(0.4F).ramp(c.dustRamp(c.pos)).matte().edge(0, 0.4F).edgeSoft(0.6F).soft(0.4F);
        c.draw(3, 12, (d, t, age) -> {
            float r = w * (0.7F + 1.6F * CoreCurve.out(t));
            d.groundRing(ring.alpha(0.6F * (1 - t)).erode(0.1F + 0.9F * t), c.pos, r * 0.6F, r, 0.25F * (1 - t) + 0.03F, g);
        });
        c.emit("smoke_poof").ramp(ItemBrush.KEMURI).matte().ring(w * 0.5F, 0.2F).outward().speed(0.02F, 0.07F).lift(0.02F).drag(0.88F).life(10, 18).size(0.14F * w + 0.08F, 0.24F * w + 0.14F).sizeCurve(Curve.POP).alpha(0.7F, Curve.BELL).soft(0.4F).burst((int) (6 + h * 2));
        ItemBrush.scraps(c, 0.025F, 0.05F).ring(w * 0.5F, 0.2F).upward(30).speed(0.04F, 0.12F).burst(3);
    }

    private static void vanish(FxContext c) {
        float w = c.param(0, 0.7F), h = c.param(1, 2);
        // 墨の煙が一度ふくらみ、上へほどける
        c.emit("ink_cloud").ramp(ItemBrush.SUMI).glow(0).lit(0.6F).at(c.pos.add(0, h * 0.5, 0)).box(w * 0.5F, h * 0.5F, w * 0.5F).outward().speed(0.01F, 0.05F).lift(0.02F).drag(0.92F).life(14, 26).size(0.16F + 0.14F * w, 0.30F + 0.22F * w).sizeCurve(Curve.POP).alpha(0.85F, Curve.BELL).erode(Curve.of(0, 0, 0.4F, 0.1F, 1, 1)).soft(0.4F).burst((int) (6 + 4 * w * h));
        c.emit("ink_splash_2").ramp(ItemBrush.SUMI).glow(0).at(c.pos.add(0, h * 0.5, 0)).sphere(w * 0.4F).outward().speed(0.05F, 0.14F).gravity(0.014F).life(10, 18).size(0.05F, 0.10F).pickFrame().burst(5);
    }

    // ------------------------------------------------------------ 現れ方

    /** 1=すっかり立った。地面から跳ね出て、少し行き過ぎてから据わる */
    private static float grown(Entity e, int delay, float partial) {
        return e.tickCount + partial <= delay ? 0 : CoreCurve.back((e.tickCount + partial - delay) / 9F);
    }

    // ------------------------------------------------------------ 木人

    private static final class Dummy extends NkEntityRenderer<KeikoDummy> {
        private static final ResourceLocation[] MODELS = {NkId.of("souzou/keiko_tatsu"), NkId.of("souzou/keiko_aruku"), NkId.of("souzou/keiko_ookii")};
        private final Map<KeikoDummy, float[]> wheels = new WeakHashMap<>();

        Dummy(EntityRendererProvider.Context c) {
            super(c, "souzou/keiko_tatsu", 0.5F);
        }

        @Override
        protected ResourceLocation modelId(KeikoDummy e) {
            return MODELS[e.kind().ordinal()];
        }

        @Override
        protected float getShadowRadius(KeikoDummy e) {
            return grown(e, e.delay(), 0) < 0.5F ? 0 : e.kind() == KeikoDummy.Kind.OOKII ? 1.3F : 0.5F;
        }

        @Override
        protected void setup(KeikoDummy e, NkModelInstance m) {
            m.animator.add((mm, motion, time, dt) -> {
                Tally t = TALLIES.get(e);
                float s = (float) Math.min(dt, 0.05) * 20F;
                if (t != null) {
                    t.vx += (-t.tx * 0.34F - t.vx * 0.20F) * s;
                    t.vz += (-t.tz * 0.34F - t.vz * 0.20F) * s;
                    t.tx += t.vx * s;
                    t.tz += t.vz * s;
                    mm.rotate(mm.bone("mi"), t.tx, 0F, t.tz);
                    mm.rotate(mm.bone("atama"), t.tx * 0.7F, 0F, t.tz * 0.7F);
                }
                if (e.kind() != KeikoDummy.Kind.ARUKU) return;
                float[] w = wheels.computeIfAbsent(e, k -> new float[] {(float) e.getX(), (float) e.getZ(), 0});
                float p = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
                Vec3 at = e.getPosition(p);
                float go = (float) Math.hypot(at.x - w[0], at.z - w[1]);
                w[0] = (float) at.x;
                w[1] = (float) at.z;
                if (go < 2) w[2] = (w[2] - go / 0.15F * Mth.RAD_TO_DEG) % 360F;
                for (String b : new String[] {"wa_lf", "wa_lb", "wa_rf", "wa_rb"}) mm.rotate(mm.bone(b), w[2], 0F, 0F);
                mm.rotate(mm.bone("mi"), 1.6F * Mth.sin(w[2] * 0.05F), 0F, 1.2F * Mth.sin(w[2] * 0.033F));
            });
        }

        @Override
        protected void root(KeikoDummy e, NkModelInstance m, float partial, Matrix4f out) {
            super.root(e, m, partial, out);
            float k = grown(e, e.delay(), partial);
            if (k != 1) out.scale(0.6F + 0.4F * Math.min(1, k), Math.max(0.001F, k), 0.6F + 0.4F * Math.min(1, k));
        }

        @Override
        protected void renderExtra(KeikoDummy e, NkModelInstance m, float partial, PoseStack pose, Matrix4f root, MultiBufferSource buffers, int light) {
            Tally t = TALLIES.get(e);
            if (t == null) return;
            long now = e.level().getGameTime();
            t.pops.removeIf(p -> now - p.at > LIFE);
            if (now - t.last > KEEP) return;
            float top = e.getBbHeight(), big = top > 3 ? 1.7F : 1;
            Font font = Minecraft.getInstance().font;
            for (Pop p : t.pops) {
                float age = now - p.at + partial, k = age / LIFE, in = CoreCurve.back(age / 3.5F);
                float size = Mth.clamp(0.030F + 0.0035F * (float) Math.sqrt(p.amount), 0.030F, 0.066F) * big * in * (1 - 0.35F * CoreCurve.in(k));
                int a = (int) (255 * (1 - CoreCurve.in((k - 0.6F) / 0.4F)));
                int rgb = p.amount >= 30 ? 0xFF6A3C : p.amount >= 12 ? 0xFFC050 : 0xFFF4DC;
                draw(pose, buffers, font, text(p.text, InkFont.FUDE), p.side * big + p.side * k, top + (0.10F + 0.95F * CoreCurve.out(k)) * big, size, a << 24 | rgb, a << 24 | 0x2A0C08);
            }
            float fade = Mth.clamp((KEEP - (now - t.last + partial)) / 10F, 0, 1);
            if (t.pops.isEmpty() && fade <= 0) return;
            MutableComponent sum = Component.translatable("message.ninkai.souzou.keiko_total", number(t.total), number(t.seconds < 0.5F ? t.total : t.total / t.seconds));
            draw(pose, buffers, font, text(sum, InkFont.MIDASHI), 0, top + 0.06F, 0.0155F * big, (int) (235 * fade) << 24 | 0xF1E3C4, (int) (235 * fade) << 24 | 0x1A1210);
        }

        private static Component text(String s, InkFont f) {
            return text(Component.literal(s), f);
        }

        private static Component text(MutableComponent s, InkFont f) {
            return s.withStyle(q -> q.withFont(f.id));
        }

        /** カメラを向く字。墨の縁取り */
        private void draw(PoseStack pose, MultiBufferSource buffers, Font font, Component s, float x, float y, float size, int rgb, int edge) {
            if ((rgb >>> 24) < 8 || size <= 0) return;
            pose.pushPose();
            pose.translate(0, y, 0);
            pose.mulPose(entityRenderDispatcher.cameraOrientation());
            pose.translate(x, 0, 0.05F);
            pose.scale(size, -size, size);
            font.drawInBatch8xOutline(s.getVisualOrderText(), -font.width(s) / 2F, -10F, rgb, edge, pose.last().pose(), buffers, LightTexture.FULL_BRIGHT);
            pose.popPose();
        }
    }

    // ------------------------------------------------------------ 飾り

    private static final class Prop extends NkEntityRenderer<KeikoProp> {
        private static final ResourceLocation[] MODELS = {NkId.of("souzou/keiko_mushiro"), NkId.of("souzou/keiko_andon"), NkId.of("souzou/keiko_hata")};

        Prop(EntityRendererProvider.Context c) {
            super(c, "souzou/keiko_andon", 0F);
        }

        @Override
        protected ResourceLocation modelId(KeikoProp e) {
            return MODELS[e.kind().ordinal()];
        }

        @Override
        protected void setup(KeikoProp e, NkModelInstance m) {
            if (e.kind() != KeikoProp.Kind.HATA) return;
            // 竿が立ってから、幟が上から下へ開く
            m.animator.add((mm, motion, time, dt) -> {
                float t = (e.tickCount + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false) - e.delay() - 5) / 9F;
                if (t < 1) mm.scale(mm.bone("nuno_1"), 1F, Math.max(0.02F, CoreCurve.out(t)), 1F);
            });
        }

        @Override
        protected float bodyYaw(KeikoProp e, float partial) {
            return e.getYRot();
        }

        @Override
        protected void animate(KeikoProp e, NkModelInstance m, float partial) {
            float t = e.tickCount + partial;
            m.glow = e.kind() == KeikoProp.Kind.ANDON ? Mth.clamp((t - e.delay() - 6) / 8F, 0, 1) * (0.88F + 0.07F * Mth.sin(t * 0.31F + e.getId()) + 0.05F * Mth.sin(t * 0.83F)) : 0;
        }

        @Override
        protected void root(KeikoProp e, NkModelInstance m, float partial, Matrix4f out) {
            super.root(e, m, partial, out);
            float k = grown(e, e.delay(), partial);
            if (k == 1) return;
            if (e.kind() == KeikoProp.Kind.MUSHIRO) out.scale(1, Math.min(1, k), Math.max(0.001F, k)); // 手前から奥へ広がる
            else out.scale(Math.min(1, k), Math.max(0.001F, k), Math.min(1, k));
        }

        @Override
        protected int getBlockLightLevel(KeikoProp e, net.minecraft.core.BlockPos pos) {
            return e.kind() == KeikoProp.Kind.ANDON ? Math.max(12, super.getBlockLightLevel(e, pos)) : super.getBlockLightLevel(e, pos);
        }
    }
}
