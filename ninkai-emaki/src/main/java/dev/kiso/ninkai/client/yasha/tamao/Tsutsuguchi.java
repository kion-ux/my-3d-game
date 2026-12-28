package dev.kiso.ninkai.client.yasha.tamao;

import dev.kiso.ninkai.client.combat.melee.MeleeCut;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.stage.BrushTrail;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.entity.yasha.YashaItems;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 手筒「宵花火」の口の場所と、振った跡の火の粉 */
final class Tsutsuguchi {
    /** いま手にしている手筒の模型 */
    private static final Map<LivingEntity, NkModelInstance> HELD = new WeakHashMap<>();

    private Tsutsuguchi() {}

    static void held(@Nullable LivingEntity holder, NkModelInstance m) {
        if (holder != null) HELD.put(holder, m);
    }

    @Nullable
    static Vec3 spot(@Nullable Entity e, String locator) {
        NkModelInstance m = e instanceof LivingEntity l && l.getMainHandItem().is(YashaItems.YOIHANABI.get()) ? HELD.get(l) : null;
        return m == null || m.model() == null ? null : m.worldPos(locator);
    }

    /** 骨の場所。描かれていなければ胸の前 */
    static Vec3 hone(Entity e, String bone, float partial) {
        FxPose p = new FxPose();
        return FxAnchor.bone(e, bone).resolve(partial, p) && !p.view ? p.pos() : e.getPosition(partial).add(0, e.getBbHeight() * 0.7, 0);
    }

    /** 口。分からなければ、向いている方の胸の前 */
    static Vec3 kuchi(Entity e, float partial) {
        Vec3 p = spot(e, "kuchi");
        return p != null ? p : e.getEyePosition(partial).add(e.getViewVector(partial).scale(0.9)).add(0, -0.35, 0);
    }

    /** 筒の向き */
    static Vec3 muki(Entity e, float partial) {
        Vec3 p = spot(e, "kuchi"), q = spot(e, "tip");
        return p != null && q != null && p.distanceToSqr(q) > 1.0E-6 ? q.subtract(p).normalize() : e.getViewVector(partial);
    }

    static boolean ichininshou(Entity e) {
        Minecraft mc = Minecraft.getInstance();
        return e == mc.player && mc.options.getCameraType().isFirstPerson();
    }

    static BrushTrail obi(float life) {
        BrushTrail t = new BrushTrail(Hi.KIN, life);
        t.layer(0).ramp(Hi.BENI).heat(0.6F).glow(0.7F).bloom(0.5F).alpha(0.4F);
        t.layer(1).ramp(Hi.KIN).heat(0.9F).glow(1).bloom(0.8F);
        t.layer(2).ramp(Hi.KIN).heat(1.4F).glow(1).bloom(1);
        return t;
    }

    /** 持ち主の振り。口から火の粉がこぼれて、弧に残る */
    static void sweep(MeleeCut cut) {
        BrushTrail band = obi(6);
        boolean own = cut.own();
        Vec3[] last = {null};
        int[] n = {0};
        cut.draw(12, (d, age) -> {
            Vec3 tip = spot(cut.who, "kuchi");
            if (tip != null && age > cut.hit - 3.4F && age < cut.hit + 1.6F) {
                if (!own) band.add(d.time(), tip, muki(cut.who, d.partial()), 0.34F);
                if (n[0] < 9 && (last[0] == null || last[0].distanceToSqr(tip) > 0.35)) {
                    if (last[0] != null) Hi.ko(cut.fx, Hi.KIN, tip, tip.subtract(last[0]).normalize().add(0, 0.15, 0), 30, 0.05F, 0.24F).burst(own ? 3 : 6);
                    last[0] = tip;
                    n[0]++;
                }
            } else band.lift();
            band.draw(d);
        });
        if (cut.move.isFinisher()) cut.fx.after(Math.max(1, cut.hit), () -> {
            Vec3 at = kuchi(cut.who, 1);
            Hi.ko(cut.fx, Hi.KIN, at, Hi.UP, 80, 0.08F, 0.36F).burst(34);
            cut.fx.draw(8, (d, t, a) -> d.billboard(Hi.sen(Hi.KIN).frameAt(Mth.clamp(t, 0, 0.99F)), at, 1.3F, 30));
            cut.fx.light(FxAnchor.at(at), 6, 0xFFB050, 1.6F, 8);
        });
    }
}
