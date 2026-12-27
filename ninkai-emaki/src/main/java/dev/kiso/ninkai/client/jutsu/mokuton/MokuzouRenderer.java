package dev.kiso.ninkai.client.jutsu.mokuton;

import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.model.NkEntityRenderer;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.jutsu.pack.mokuton.Mokujin;
import dev.kiso.ninkai.jutsu.pack.mokuton.Mokuzou;
import dev.kiso.ninkai.util.NkId;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 鉈彫りの木像。動きは Mokuzou の「動作と始まった時刻」から流す。傷つくほど厚みが落ちて細くなり、倒れると頭に双葉が出る（mokuzou/death） */
final class MokuzouRenderer extends NkEntityRenderer<Mokuzou> {
    /** 一体ぶんの、見る側だけの記憶 */
    private static final class Kioku {
        int ugoki = Integer.MIN_VALUE, moru;
        float ashi, yase;
        boolean ne;
    }

    private static final String[] USUKU = {"torso", "hips", "arm_r", "arm_l"};
    private final Map<Mokuzou, Kioku> kioku = new WeakHashMap<>();

    MokuzouRenderer(EntityRendererProvider.Context c) {
        super(c, "jutsu/mokuzou", 0.7F);
        dissolveOnDeath = false;
        modelScale = 0.5F;
    }

    @Override
    protected void setup(Mokuzou e, NkModelInstance m) {
        m.animator.locomotion().idle("mokuzou/idle").walk("mokuzou/walk", 1.5F, 0.05F);
        m.animator.look(new String[] {"head"}, new float[] {1}, 46, 24);
    }

    @Override
    protected void animate(Mokuzou e, NkModelInstance m, float partial) {
        Kioku k = kioku.computeIfAbsent(e, x -> new Kioku());
        Mokuzou.Waza w = e.waza();
        int t = e.keika();
        boolean alive = e.isAlive(), birth = w == Mokuzou.Waza.OKIRU && alive;
        if (k.ugoki != e.ugoki()) {
            k.ugoki = e.ugoki();
            if (w != Mokuzou.Waza.NASHI && t < 10 && alive) m.animator.play(w.clip());
        }
        if (!alive && !k.ne) {
            k.ne = true;
            m.animator.play("mokuzou/death");
        }
        m.animator.lookWeight(w == Mokuzou.Waza.NASHI && alive ? 1 : 0);
        // 丸太の殻は、割れて倒れて土に沈むまで
        m.visible("kawa_1", birth && t < Mokujin.KATSU1 + 25).visible("kawa_2", birth && t < Mokujin.KATSU2 + 25).visible("kawa_3", birth && t < Mokujin.KATSU3 + 25);
        int n = alive ? e.kezure() : 4;
        for (int i = 1; i <= 4; i++) m.visible("soto_" + i, i > n);
        m.visible("futaba", !alive);
        k.yase = Mth.lerp(0.08F, k.yase, n);
        float thin = 1 - 0.055F * k.yase;
        for (String b : USUKU) {
            int i = m.bone(b);
            // 胴の子の腕には、胴の細さがもう掛かっている
            float s = b.startsWith("arm") ? 1 - 0.02F * k.yase : b.equals("hips") ? thin : 1;
            if (i >= 0 && s < 1) m.scale(i, s, 1, s);
        }
        if (e.tickCount == k.moru) return;
        k.moru = e.tickCount;
        float p = m.animator.locomotion().phase();
        if (w == Mokuzou.Waza.NASHI && alive && e.position().subtract(e.xOld, e.yOld, e.zOld).horizontalDistance() > 0.03) {
            if (crossed(k.ashi, p, 0.06F)) ashi(e, m, "leg_r");
            if (crossed(k.ashi, p, 0.56F)) ashi(e, m, "leg_l");
        }
        k.ashi = p;
    }

    private static boolean crossed(float was, float now, float mark) {
        return now >= was ? was < mark && now >= mark : was < mark || now >= mark;
    }

    private static void ashi(Mokuzou e, NkModelInstance m, String bone) {
        Vec3 p = m.worldPos(bone), at = p == null ? e.position() : new Vec3(p.x, e.getY(), p.z);
        FxRegistry.handle(new FxPayload(NkId.of("mokuton/mokujin/ashi"), at, Vec3.directionFromRotation(0, e.yBodyRot), Vec3.ZERO, 1, -1, e.getId(), -1, e.getRandom().nextInt(), new float[] {0}));
    }

    @Override
    protected float getShadowRadius(Mokuzou e) {
        float up = e.waza() == Mokuzou.Waza.OKIRU && e.isAlive() ? Mth.clamp((e.keika() - 2) / 6F, 0, 1) : 1;
        if (e.nemuri() > 0) up *= 1 - Mth.clamp((e.nemuri() - 62) / 18F, 0, 1);
        return super.getShadowRadius(e) * up;
    }
}
