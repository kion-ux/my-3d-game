package dev.kiso.ninkai.client.jutsu.saton;

import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.model.NkEntityRenderer;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.jutsu.pack.saton.Haniwa;
import dev.kiso.ninkai.util.NkId;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 埴輪の武人。動きは Haniwa の「動作と始まった時刻」から流す。傷つくほど欠け、欠け目から砂が漏れる */
final class HaniwaRenderer extends NkEntityRenderer<Haniwa> {
    /** 一体ぶんの、見る側だけの記憶 */
    private static final class Kioku {
        int ugoki = Integer.MIN_VALUE, moru;
        float ashi;
    }

    private final Map<Haniwa, Kioku> kioku = new WeakHashMap<>();

    HaniwaRenderer(EntityRendererProvider.Context c) {
        super(c, "jutsu/haniwa", 1.35F);
        dissolveOnDeath = false;
    }

    @Override
    protected void setup(Haniwa e, NkModelInstance m) {
        m.animator.locomotion().idle("haniwa/idle").walk("haniwa/walk", 3.4F, 0.06F);
        m.animator.look(new String[] {"head"}, new float[] {1}, 42, 24);
    }

    @Override
    protected void animate(Haniwa e, NkModelInstance m, float partial) {
        Kioku k = kioku.computeIfAbsent(e, x -> new Kioku());
        Haniwa.Waza w = e.waza();
        int t = e.keika();
        if (k.ugoki != e.ugoki()) {
            k.ugoki = e.ugoki();
            // 潜る動きは終わりの姿で止まるので、次の動きの前に解く
            if (w != Haniwa.Waza.MOGURU) m.animator.stop(Haniwa.Waza.MOGURU.clip());
            if (w != Haniwa.Waza.NASHI && t < 12 && e.isAlive()) m.animator.play(w.clip(), w == Haniwa.Waza.OKIRU ? Haniwa.HAYASA : 1);
        }
        boolean yasumi = w == Haniwa.Waza.NASHI && e.isAlive();
        m.animator.lookWeight(yasumi ? 1 : 0);
        boolean nuki = w == Haniwa.Waza.NAGU && t >= 9 && t < 45 && e.isAlive();
        m.visible("ken", nuki).visible("ken_koshi", !nuki);
        int kake = e.isAlive() ? e.kake() : 5;
        for (int i = 1; i <= 5; i++) m.visible("kake_" + i, i > kake);
        // 大きめの頭のほうが、のんびりして見える
        int head = m.bone("head");
        if (head >= 0) m.scale(head, 1.16F, 1.16F, 1.16F);
        if (e.tickCount == k.moru) return;
        k.moru = e.tickCount;
        if (!e.isAlive()) return;
        if (e.tickCount % 20 == 0 && w != Haniwa.Waza.MOGURU && t > 2) play(e, "moru", e.position(), kake);
        float p = m.animator.locomotion().phase();
        if (yasumi && e.getDeltaMovement().horizontalDistance() + e.position().subtract(e.xOld, e.yOld, e.zOld).horizontalDistance() > 0.03) {
            if (crossed(k.ashi, p, 0.06F)) ashi(e, m, "ashi_r");
            if (crossed(k.ashi, p, 0.56F)) ashi(e, m, "ashi_l");
        }
        k.ashi = p;
    }

    private static boolean crossed(float was, float now, float mark) {
        return now >= was ? was < mark && now >= mark : was < mark || now >= mark;
    }

    private static void ashi(Haniwa e, NkModelInstance m, String bone) {
        Vec3 p = m.worldPos(bone);
        play(e, "ashi", p == null ? e.position() : new Vec3(p.x, e.getY(), p.z), 0);
    }

    private static void play(Haniwa e, String part, Vec3 at, float param) {
        FxRegistry.handle(new FxPayload(NkId.of("saton/suna_kyojin/" + part), at, Vec3.directionFromRotation(0, e.yBodyRot), Vec3.ZERO, e.getScale(), -1, e.getId(), -1, e.getRandom().nextInt(), new float[] {param}));
    }

    @Override
    protected float getShadowRadius(Haniwa e) {
        // 砂の中にいる間は影を落とさない
        int t = e.keika();
        float up = e.waza() == Haniwa.Waza.OKIRU ? Mth.clamp((t - Haniwa.HANERU) / 8F, 0, 1) : e.waza() == Haniwa.Waza.MOGURU ? 1 - Mth.clamp((t - 14) / 14F, 0, 1) : 1;
        if (e.deathTime > 0) up *= 1 - Mth.clamp((e.deathTime - 14) / 14F, 0, 1);
        return super.getShadowRadius(e) * up;
    }
}
