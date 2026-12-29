package dev.kiso.ninkai.client.jutsu.teiban;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.anim.human.AnimWorld;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Quaternionf;

/** 体の芯で、人を逆さに（軸が縦なら独楽のように）回して描く。回されているのが自分なら、画面も一緒に回る（「歪みの効果」の設定を下げている人には回さない） */
final class Sakasama {
    interface Kaku {
        /** 度 */
        float at(float partial);
    }

    private record Mawari(Kaku k, Vec3 jiku) {}

    private static final Map<Integer, Mawari> IMA = new HashMap<>();

    private Sakasama() {}

    static void init() {
        NeoForge.EVENT_BUS.addListener(RenderLivingEvent.Pre.class, Sakasama::mawasu);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeCameraAngles.class, e -> {
            LocalPlayer p = Minecraft.getInstance().player;
            Mawari m = p == null ? null : IMA.get(p.getId());
            if (m == null || m.jiku.y != 0 || Minecraft.getInstance().options.screenEffectScale().get() < 0.5) return;
            e.setRoll(e.getRoll() + m.k.at((float) e.getPartialTick()));
        });
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, e -> IMA.clear());
    }

    /** jiku を軸に、毎フレーム k 度まわす。終わったら {@link #modosu} */
    static void mawase(LivingEntity e, Vec3 jiku, Kaku k) {
        IMA.put(e.getId(), new Mawari(k, jiku));
    }

    static void modosu(LivingEntity e) {
        IMA.remove(e.getId());
    }

    private static void mawasu(RenderLivingEvent.Pre<?, ?> ev) {
        if (IMA.isEmpty() || !AnimWorld.inWorld()) return;
        LivingEntity e = ev.getEntity();
        Mawari m = IMA.get(e.getId());
        float a = m == null ? 0 : m.k.at(ev.getPartialTick());
        if (a == 0) return;
        PoseStack ps = ev.getPoseStack();
        double h = e.getBbHeight() * 0.5;
        ps.translate(0, h, 0);
        ps.mulPose(new Quaternionf().rotationAxis(a * Mth.DEG_TO_RAD, (float) m.jiku.x, (float) m.jiku.y, (float) m.jiku.z));
        ps.translate(0, -h, 0);
    }
}
