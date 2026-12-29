package dev.kiso.ninkai.client.jutsu.teiban;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 術のあいだだけ体を描かない人。鎧も得物も一緒に消える（透明化は鎧が残る）。隠した側が必ず {@link #modosu} で返す */
final class Kakure {
    private static final Set<Entity> IRU = Collections.newSetFromMap(new WeakHashMap<>());
    private static boolean tunagi;

    private Kakure() {}

    static void kakusu(Entity e) {
        if (!tunagi) {
            tunagi = true;
            NeoForge.EVENT_BUS.addListener(RenderLivingEvent.Pre.class, Kakure::kesu);
        }
        IRU.add(e);
    }

    static void modosu(Entity e) {
        IRU.remove(e);
    }

    @SuppressWarnings("rawtypes")
    private static void kesu(RenderLivingEvent.Pre e) {
        if (!IRU.isEmpty() && IRU.contains(e.getEntity())) e.setCanceled(true);
    }
}
