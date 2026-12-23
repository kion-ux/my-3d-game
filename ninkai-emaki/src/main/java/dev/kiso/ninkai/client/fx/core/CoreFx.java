package dev.kiso.ninkai.client.fx.core;

import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.world.phys.Vec3;

/** どの術でも使う共通の演出（{@code core/*}）。引数の約束は docs/api/fx.md にまとめてある。 */
public final class CoreFx {
    /** 続く演出（溜めの玉など）。同じ人の同じ演出は1つだけにし、再送で延長、0tick で終わらせる */
    private static final Map<String, List<FxNode>> HELD = new HashMap<>();

    private CoreFx() {}

    public static void register() {
        HitFx.register();
        MoveFx.register();
        CastFx.register();
        WorldFx.register();
    }

    /** 前の分を片付けて新しい分を覚える */
    static void hold(FxContext c, String key, List<FxNode> nodes) {
        release(c, key);
        for (Iterator<List<FxNode>> it = HELD.values().iterator(); it.hasNext();) {
            if (it.next().stream().noneMatch(FxNode::alive)) it.remove();
        }
        HELD.put(c.raw.entityId() + key, nodes);
    }

    static boolean held(FxContext c, String key) {
        List<FxNode> l = HELD.get(c.raw.entityId() + key);
        return l != null && l.stream().anyMatch(FxNode::alive);
    }

    static void release(FxContext c, String key) {
        List<FxNode> old = HELD.remove(c.raw.entityId() + key);
        if (old != null) old.forEach(FxNode::kill);
    }

    /** 画像を板で置く時の決まり文句: t で1周 */
    static FxStyle play(FxStyle s, float t) {
        return s.frameAt(t);
    }

    static FxStyle puff(FxRamp ramp) {
        return FxStyle.sprite("smoke_poof_b").ramp(ramp).matte().soft(0.5F);
    }

    static float smooth(float t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    static float out(float t) {
        t = 1 - Math.max(0, Math.min(1, t));
        return 1 - t * t * t;
    }

    static Vec3 up(Vec3 v, double y) {
        return v.add(0, y, 0);
    }

    /** d に直交する向き */
    static Vec3 side(Vec3 d) {
        Vec3 s = d.cross(new Vec3(0, 1, 0));
        return s.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : s.normalize();
    }
}
