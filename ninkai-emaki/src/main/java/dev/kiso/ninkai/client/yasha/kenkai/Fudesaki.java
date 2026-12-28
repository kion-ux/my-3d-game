package dev.kiso.ninkai.client.yasha.kenkai;

import dev.kiso.ninkai.client.combat.melee.MeleeCut;
import dev.kiso.ninkai.client.fx.stage.BrushTrail;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.entity.yasha.YashaItems;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 大筆「硯海」の穂先の場所と、振った跡の墨の帯 */
final class Fudesaki {
    /** いま手にしている大筆の模型 */
    private static final Map<LivingEntity, NkModelInstance> HELD = new WeakHashMap<>();

    private Fudesaki() {}

    static void held(@Nullable LivingEntity holder, NkModelInstance m) {
        if (holder != null) HELD.put(holder, m);
    }

    /** 穂先（tip）か首（kubi）の場所。描かれていなければ null */
    @Nullable
    static Vec3 spot(@Nullable Entity e, String locator, float partial) {
        NkModelInstance m = e instanceof LivingEntity l && l.getMainHandItem().is(YashaItems.KENKAI.get()) ? HELD.get(l) : null;
        return m == null || m.model() == null ? null : m.worldPos(locator);
    }

    /** 穂先。分からなければ、胸の前 */
    static Vec3 tip(Entity e, float partial) {
        Vec3 p = spot(e, "tip", partial);
        return p != null ? p : e.getPosition(partial).add(Vec3.directionFromRotation(0, e.getYRot()).scale(1.5)).add(0, 1.0, 0);
    }

    /** 今の紙の墨で引く帯 */
    static BrushTrail obi(float life) {
        BrushTrail t = new BrushTrail(Ji.ima(), life);
        some(t);
        return t;
    }

    static void some(BrushTrail t) {
        float g = Ji.teri();
        t.layer(0).ramp(Kami.kami() == Kami.SHIRO ? Ji.KAMI : Ji.ima()).heat(0.5F).bloom(0.2F * g).glow(0.4F * g).lit(0.6F * (1 - g)).alpha(0.40F);
        t.layer(1).ramp(Ji.ima()).heat(0.8F).bloom(0.5F * g).glow(0.7F * g);
        t.layer(2).ramp(Ji.ima()).heat(0.55F + 0.5F * g).bloom(0.6F * g).glow(0.9F * g);
    }

    /** 持ち主の振り。穂先の道が、そのまま墨の帯になる */
    static void sweep(MeleeCut cut) {
        BrushTrail band = obi(8);
        boolean own = cut.own();
        Vec3[] last = {null};
        int[] n = {0};
        cut.draw(14, (d, age) -> {
            Vec3 tip = spot(cut.who, "tip", d.partial()), neck = spot(cut.who, "kubi", d.partial());
            if (tip != null && neck != null && age > cut.hit - 3.4F && age < cut.hit + 1.6F) {
                Vec3 hair = tip.subtract(neck);
                if (!own) band.add(d.time(), neck.lerp(tip, 0.62), hair, (float) hair.length() * 0.46F);
                if (n[0] < 6 && (last[0] == null || last[0].distanceToSqr(tip) > 0.6)) {
                    if (last[0] != null) Sumi.tsubu(cut.fx, tip, 0.12F, tip.subtract(last[0]).normalize().add(0, 0.12, 0), 34, 0.08F, 0.34F, own ? 0.02F : 0.04F, own ? 0.05F : 0.11F).burst(4);
                    last[0] = tip;
                    n[0]++;
                }
            } else band.lift();
            band.draw(d);
        });
    }
}
