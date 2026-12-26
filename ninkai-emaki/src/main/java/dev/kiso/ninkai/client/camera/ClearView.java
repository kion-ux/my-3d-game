package dev.kiso.ninkai.client.camera;

import dev.kiso.ninkai.client.anim.human.AnimWorld;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.common.NeoForge;

/** カメラのすぐ前に立って画面を塞ぐ者を描かない。三人称の普段の視点と、術の場面の両方で働く。 */
final class ClearView {
    /** 目の前とみなす距離 */
    private static final double NEAR = 1.9, SIDE = 0.25;

    private ClearView() {}

    static void init() {
        NeoForge.EVENT_BUS.addListener(RenderLivingEvent.Pre.class, e -> {
            if (blocks(e.getEntity(), e.getPartialTick())) e.setCanceled(true);
        });
    }

    static boolean blocks(LivingEntity x, float partial) {
        Minecraft mc = Minecraft.getInstance();
        Entity me = mc.getCameraEntity();
        if (me == null || x == me || x == me.getVehicle() || mc.options.getCameraType().isFirstPerson() || !AnimWorld.inWorld() || x.getBbHeight() > 4) return false;
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        if (x.distanceToSqr(cam) > 36) return false;
        AABB box = x.getBoundingBox().move(x.getPosition(partial).subtract(x.position())).inflate(SIDE);
        if (box.contains(cam)) return true;
        Vec3 look = new Vec3(mc.gameRenderer.getMainCamera().getLookVector());
        return box.clip(cam, cam.add(look.scale(NEAR))).isPresent() || box.getCenter().distanceTo(cam) < 1.3;
    }
}
