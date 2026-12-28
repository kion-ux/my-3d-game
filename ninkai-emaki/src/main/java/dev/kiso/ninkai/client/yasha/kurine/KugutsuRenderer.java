package dev.kiso.ninkai.client.yasha.kurine;

import dev.kiso.ninkai.client.entity.NpcRenderer;
import dev.kiso.ninkai.client.model.NkLocomotion;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.entity.yasha.kurine.Kugutsu;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;

/** 傀儡と、まぎれるための黒衣。糸は {@link Ito} が別に描く。赤い糸（天の手に垂れる一本）には体が無い */
final class KugutsuRenderer extends NpcRenderer<Kugutsu> {
    KugutsuRenderer(EntityRendererProvider.Context c) {
        super(c);
    }

    @Override
    public boolean shouldRender(Kugutsu k, Frustum f, double x, double y, double z) {
        return k.kata() != Kugutsu.AKAITO && k.mode() != Kugutsu.KAKURE && super.shouldRender(k, f, x, y, z);
    }

    private static boolean kuro(Kugutsu k) {
        return k.kata() == Kugutsu.KURO;
    }

    @Override
    protected void idle(Kugutsu k, NkLocomotion loco) {
        // 黒衣は本人と同じ摺り足。糸を見なければ、歩き方では分からない
        loco.whenMoving("player/kuri_aruku", 1.24F, s -> kuro(k) && s.speed > 0.012F);
        loco.whenMoving("player/kugutsu_aruku", 1.7F, s -> !kuro(k) && k.mode() != Kugutsu.FURIKO && k.michi(0) == null && s.speed > 0.02F);
        loco.idle("player/kuri_kamae", 0, s -> kuro(k));
        loco.idle("player/kugutsu_kamae", 0, s -> k.mode() == Kugutsu.WAZA || k.mode() == Kugutsu.FURIKO);
        loco.idle("player/kugutsu_tatsu", k.kata() * 13F, null);
    }

    /** 走りの代わりに、いつも同じ歩み */
    @Override
    protected String runClip(Kugutsu k) {
        return kuro(k) ? "player/kuri_aruku" : "player/kugutsu_aruku";
    }

    /** 面は瞬かない */
    @Override
    protected Mood mood(Kugutsu k, float partial) {
        return Mood.NORMAL;
    }

    @Override
    protected void animate(Kugutsu k, NkModelInstance m, float partial) {
        super.animate(k, m, partial);
        float a = k.age(partial);
        m.dissolve = k.mode() == Kugutsu.NOBORU ? Math.min(1, Math.max(0, (a - 9) / 8F)) : k.mode() == Kugutsu.ORIRU ? Math.max(0, 1 - a / 5F) : 0;
        m.dissolveSweep = -0.4F;
    }

    @Override
    protected boolean shouldShowName(Kugutsu k) {
        return false;
    }

    @Override
    protected double springRange(Kugutsu k) {
        return 40;
    }
}
