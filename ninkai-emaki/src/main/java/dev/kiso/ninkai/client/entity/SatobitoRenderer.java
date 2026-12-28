package dev.kiso.ninkai.client.entity;

import dev.kiso.ninkai.client.anim.body.BodyMoves;
import dev.kiso.ninkai.client.anim.clip.ClipLibrary;
import dev.kiso.ninkai.client.model.NkLocomotion;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.sato.Satobito;
import dev.kiso.ninkai.sato.Shigusa;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;

/** 里人。暮らしの仕草（{@link Shigusa}）を輪で流し、手道具は使う間だけ見せる */
final class SatobitoRenderer extends NpcRenderer<Satobito> {
    SatobitoRenderer(EntityRendererProvider.Context c) {
        super(c);
    }

    /** 忍の身ごなしではなく、町の人の歩き */
    @Override
    protected BodyMoves.Look look(Satobito e) {
        return BodyMoves.Look.HITO;
    }

    @Override
    protected void setup(Satobito e, NkModelInstance m) {
        super.setup(e, m);
        NkLocomotion l = m.animator.locomotion();
        for (Shigusa s : Shigusa.values()) {
            if (s.clip != null && ClipLibrary.has(NkId.of("player/" + s.clip))) l.when("player/" + s.clip, q -> e.shigusa() == s && (s.seated || Math.abs(q.speed) < 0.03F));
        }
        float[] show = {0F};
        m.animator.add((model, motion, time, dt) -> { // 箒・鍬・帳面は、手に取る時に伸び出る
            show[0] = Mth.clamp(show[0] + (e.shigusa().tool ? 1F : -1F) * dt / 5F, 0F, 1F);
            float k = Math.max(0.001F, show[0] * show[0] * (3F - 2F * show[0]));
            for (String b : new String[] {"te_r", "te_l"}) {
                int i = model.bone(b);
                if (i >= 0) model.scale(i, k, k, k);
            }
        });
    }

    @Override
    protected Mood mood(Satobito e, float partial) {
        if (e.shigusa() == Shigusa.NEMURU) return Mood.BLINK;
        NkModelInstance m = instance(e);
        if (m.animator.isPlaying("mise_nigeru")) return Mood.HURT;
        if (m.animator.isPlaying("mise_warau") || m.animator.isPlaying("sato_ogamu") || m.animator.isPlaying("mise_ojigi")) return Mood.BLINK;
        return super.mood(e, partial);
    }

    @Override
    public boolean shouldRender(Satobito e, Frustum f, double x, double y, double z) {
        return !e.away() && super.shouldRender(e, f, x, y, z);
    }

    @Override
    protected boolean shouldShowName(Satobito e) {
        return false;
    }
}
