package dev.kiso.ninkai.client.jutsu.kuchiyose;

import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.model.NkEntityRenderer;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.jutsu.pack.kuchiyose.Gama;
import dev.kiso.ninkai.util.NkId;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 大蝦蟇。動きは Gama の「動作と始まった時刻」から流す。足が着くたびに、浅い水を跳ねさせる */
final class GamaRenderer extends NkEntityRenderer<Gama> {
    /** 一匹ぶんの、見る側だけの記憶 */
    private static final class Kioku {
        int ugoki = Integer.MIN_VALUE;
        float ashi;
    }

    private final Map<Gama, Kioku> kioku = new WeakHashMap<>();

    GamaRenderer(EntityRendererProvider.Context c) {
        super(c, "jutsu/ohgama", 2.6F);
        dissolveOnDeath = false;
    }

    @Override
    protected void setup(Gama e, NkModelInstance m) {
        m.animator.locomotion().idle("ohgama/idle").walk("ohgama/aruku", 2.0F, 0.05F);
        m.animator.look(new String[] {"kao"}, new float[] {1}, 24, 14);
    }

    @Override
    protected void animate(Gama e, NkModelInstance m, float partial) {
        Kioku k = kioku.computeIfAbsent(e, x -> new Kioku());
        Gama.Waza w = e.waza();
        if (k.ugoki != e.ugoki()) {
            k.ugoki = e.ugoki();
            if (w != Gama.Waza.NASHI && e.keika() < 12 && e.isAlive()) m.animator.play(w.clip());
        }
        boolean yasumi = w == Gama.Waza.NASHI && e.isAlive();
        m.animator.lookWeight(yasumi && !e.isVehicle() ? 1 : 0);
        float p = m.animator.locomotion().phase();
        if (yasumi && e.getDeltaMovement().horizontalDistance() + e.position().subtract(e.xOld, e.yOld, e.zOld).horizontalDistance() > 0.03) {
            if (crossed(k.ashi, p, 0.02F)) ashi(e, m, "tekubi_r");
            if (crossed(k.ashi, p, 0.10F)) ashi(e, m, "asi_l");
            if (crossed(k.ashi, p, 0.58F)) ashi(e, m, "asi_r");
        }
        k.ashi = p;
    }

    private static boolean crossed(float was, float now, float mark) {
        return now >= was ? was < mark && now >= mark : was < mark || now >= mark;
    }

    private static void ashi(Gama e, NkModelInstance m, String bone) {
        Vec3 p = m.worldPos(bone), at = p == null ? e.position() : new Vec3(p.x, e.getY(), p.z);
        FxRegistry.handle(new FxPayload(NkId.of("kuchiyose/ohgama/asi"), at, Vec3.directionFromRotation(0, e.yBodyRot), Vec3.ZERO, e.getScale(), -1, e.getId(), -1, e.getRandom().nextInt(), new float[0]));
    }

    @Override
    protected float getShadowRadius(Gama e) {
        // 空にいる間は、影を演出のほうで描く
        int t = e.keika();
        float on = e.waza() == Gama.Waza.KURU ? Mth.clamp((t - Gama.CHAKU + 3) / 3F, 0, 1) : 1;
        if (e.deathTime > 24) on *= 1 - Mth.clamp((e.deathTime - 24) / 6F, 0, 1);
        return super.getShadowRadius(e) * on;
    }
}
