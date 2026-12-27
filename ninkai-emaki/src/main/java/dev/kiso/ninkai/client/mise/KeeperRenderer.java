package dev.kiso.ninkai.client.mise;

import dev.kiso.ninkai.client.entity.NpcRenderer;
import dev.kiso.ninkai.client.model.NkLocomotion;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.mise.Shounin;
import dev.kiso.ninkai.mise.Trade;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;

/** 商人。ふだんは商いの手仕事、客が来れば手を止めて向き直る。店の画面では勘定台に手をつく（{@link Stage} の写し身） */
final class KeeperRenderer extends NpcRenderer<Shounin> {
    /** 手に何も持たずにする仕草 */
    private static final String[] BARE = {"mise_ojigi", "mise_kubifuri", "mise_warau", "mise_maitta", "mise_uketoru", "mise_shonbori", "mise_nigeru", "mise_mimiuchi", "mise_susumeru", "mise_toru"};

    KeeperRenderer(EntityRendererProvider.Context c) {
        super(c);
    }

    private static boolean puppet(Shounin e) {
        return Stage.puppet() == e;
    }

    /** 盆や杖は、客を迎える間も手放さない */
    private static boolean carries(Trade t) {
        return t == Trade.CHAYA || t == Trade.GYOUSHOU;
    }

    @Override
    protected String idleClip(Shounin e) {
        return "player/mise_shigoto_" + e.trade().id;
    }

    @Override
    protected void idle(Shounin e, NkLocomotion loco) {
        float start = Math.floorMod(e.getUUID().hashCode(), 200);
        loco.idle("player/mise_daiba", start, s -> puppet(e));
        loco.idle("player/mise_tatsu", start, s -> e.mind() != Shounin.WORK && !carries(e.trade()));
        loco.idle(idleClip(e), start, null);
    }

    @Override
    protected void setup(Shounin e, NkModelInstance m) {
        super.setup(e, m);
        float[] show = {puppet(e) ? 0F : 1F};
        m.animator.add((model, motion, time, dt) -> {
            boolean hold = !puppet(e) && (e.mind() == Shounin.WORK || carries(e.trade())) && e.walkAnimation.speed() < 0.25F;
            if (hold) for (String b : BARE) if (model.animator.isPlaying(b)) {
                hold = false;
                break;
            }
            show[0] = Mth.clamp(show[0] + (hold ? 1F : -1F) * dt / 4F, 0F, 1F);
            float k = Math.max(0.001F, show[0] * show[0] * (3F - 2F * show[0]));
            for (String b : new String[] {"te_r", "te_l"}) {
                int i = model.bone(b);
                if (i >= 0) model.scale(i, k, k, k);
            }
            int w = model.bone("kazaguruma");
            if (w >= 0) model.rotate(w, 0F, 0F, (float) (time * 9.0 % 360.0));
        });
    }

    @Override
    protected Mood mood(Shounin e, float partial) {
        NkModelInstance m = instance(e);
        if (m.animator.isPlaying("mise_nigeru")) return Mood.HURT;
        if (m.animator.isPlaying("mise_warau") || m.animator.isPlaying("mise_ojigi") || m.animator.isPlaying("mise_shonbori")) return Mood.BLINK;
        return super.mood(e, partial);
    }

    /** 本を読む・刃を見る人の腰は、手の置き方のほうで曲げてある */
    @Override
    public boolean shouldRender(Shounin e, Frustum f, double x, double y, double z) {
        return !e.away() && super.shouldRender(e, f, x, y, z);
    }

    @Override
    protected boolean shouldShowName(Shounin e) {
        return false;
    }
}
