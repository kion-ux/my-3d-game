package dev.kiso.ninkai.client.entity.look;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.client.entity.NpcRenderer;
import dev.kiso.ninkai.client.model.NkWearables;
import dev.kiso.ninkai.entity.look.LookSample;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.entity.HumanoidArm;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 台本の {@code call} から使う確かめの道具。見本の人（{@link LookSample}）だけが対象 */
public final class LookDebug {
    private static long nanos;
    private static int drawn, frames;
    private static String[] worn = {};
    @Nullable private static NpcRenderer.Mood forced;

    private LookDebug() {}

    /** 見本の人。描くのに掛かった時間を数える */
    static final class SampleRenderer extends NpcRenderer<LookSample> {
        SampleRenderer(EntityRendererProvider.Context c) {
            super(c);
        }

        @Override
        protected Mood mood(LookSample entity, float partial) {
            return forced != null ? forced : super.mood(entity, partial);
        }

        @Override
        public void render(LookSample entity, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            long t = System.nanoTime();
            super.render(entity, yaw, partial, pose, buffers, light);
            nanos += System.nanoTime() - t;
            drawn++;
        }
    }

    static void init() {
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, e -> frames++);
        NkWearables.provide((e, out) -> {
            if (worn.length > 0 && e == Minecraft.getInstance().player) out.add(PeopleModels.wear(PeopleModels.garment(PeopleModels.slim(e)).part(worn).make()));
        });
    }

    /** 数え始める */
    public static void start() {
        nanos = 0;
        drawn = frames = 0;
    }

    /** ここまでの結果を記録に書く */
    public static void bench() {
        if (jdk.jfr.FlightRecorder.isInitialized()) try (var r = jdk.jfr.FlightRecorder.getFlightRecorder().takeSnapshot()) { r.dump(java.nio.file.Path.of("/tmp/claude-0/s/128759034667/scratchpad/work/p-npc/prof.jfr")); } catch (Exception x) { x.printStackTrace(); } // TEMP
        LogUtils.getLogger().info("[NKLOOK] {}人/こま 1こま {}ms 1人 {}us / 組み立て {}人 1人 {}ms / 覚えている姿 {}", frames == 0 ? 0 : drawn / frames, f(nanos / 1e6 / Math.max(1, frames)),
            f(nanos / 1e3 / Math.max(1, drawn)), PeopleModels.built, f(PeopleModels.buildNanos / 1e6 / Math.max(1, PeopleModels.built)), PeopleModels.count());
    }

    /** 全員の顔を決める（normal blink angry hurt / off） */
    public static void mood(String... a) {
        forced = a[0].equals("off") ? null : NpcRenderer.Mood.valueOf(a[0].toUpperCase(Locale.ROOT));
    }

    /** 自分に部品を着せる（{@code top/shinobi obi/cloth}。引数なしで脱ぐ）。防具の道筋の確かめ */
    public static void wear(String... parts) {
        worn = parts;
    }

    /** 利き手を left / right に変える */
    public static void hand(String... a) {
        Minecraft.getInstance().options.mainHand().set(HumanoidArm.valueOf(a[0].toUpperCase(Locale.ROOT)));
    }

    private static String f(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }
}
