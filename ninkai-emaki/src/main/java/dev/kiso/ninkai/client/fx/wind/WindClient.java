package dev.kiso.ninkai.client.fx.wind;

import dev.kiso.ninkai.client.fx.FxEngine;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 鉤糸と風の演出の入り口 */
public final class WindClient {
    /** 糸を描く部品が最後に動いてからの tick。世界が変わると部品は捨てられるので、止まったら足し直す */
    private static int quiet = 100;

    private WindClient() {}

    public static void init(IEventBus modBus) {
        WireMark.register(modBus);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> tick(Minecraft.getInstance()));
    }

    static void beat() {
        quiet = 0;
    }

    private static void tick(Minecraft mc) {
        Wires.tick(mc);
        if (mc.level == null) {
            quiet = 100;
            return;
        }
        if (!mc.isPaused() && mc.level.tickRateManager().runsNormally() && ++quiet > 3) {
            quiet = 0;
            FxEngine.add(new WireFx());
        }
        WindLines.tick();
        WindSound.tick(mc);
        WindStreaks.tick(mc);
        WireMark.tick(mc);
    }

    /** 自分が降り立った: 風と速さの線をその場で断ち切る */
    public static void landed(Entity p, Vec3 motion) {
        WindLines.cut();
        WindSound.cut();
    }
}
