package dev.kiso.ninkai.client.yasha.tetsu;

import dev.kiso.ninkai.client.combat.melee.MeleeTrails;
import dev.kiso.ninkai.client.anim.human.Wield;
import dev.kiso.ninkai.client.item.buki.BukiClient;
import dev.kiso.ninkai.client.model.NkItemRenderer;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.client.yasha.Butai;
import dev.kiso.ninkai.client.yasha.Kao;
import dev.kiso.ninkai.client.entity.NpcRenderer.Mood;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.Yasha.Scene;
import dev.kiso.ninkai.entity.yasha.YashaItems;
import dev.kiso.ninkai.entity.yasha.tetsu.Dougu;
import dev.kiso.ninkai.entity.yasha.tetsu.TetsuShibai;
import dev.kiso.ninkai.entity.yasha.tetsu.TetsuWaza;
import javax.annotation.Nullable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;

/** 笈の鉄心の描き方。急がず、瞬きも少ない。手の道具と背の笈は、配られた手の様子（{@link Dougu.Te}）の通りに見える */
public final class TetsuKao extends Kao {
    public TetsuKao(IEventBus modBus) {
        TetsuButai.register();
        NkItemRenderer.register(YashaItems.NANATSUDOUGU, "item/nanatsudougu", Emono::kata, Emono::sugata);
        MeleeTrails.blade(YashaItems.NANATSUDOUGU, Emono::ha);
        MeleeTrails.register("nanatsudougu", TetsuFx::sweep);
        BukiClient.obiru("nanatsudougu", Emono::seoi);
        Wield.register(new Wield(s -> s.is(YashaItems.NANATSUDOUGU.get())).stance("yari_kamae").run("yari_run").grip(6.6F).ninja());
    }

    public static void event(@Nullable Entity e, Vec3 pos, String arg) {
        TetsuFx.event(e, pos, arg);
    }

    @Override
    protected String idle(Yasha y) {
        return y.scene() == Scene.ARRIVAL ? "player/tetsu_suwaru" : "player/tetsu_tatsu";
    }

    @Override
    protected String guard(Yasha y) {
        if (y.move() == TetsuShibai.TATSU) return "player/tetsu_tatsu";
        return "player/tetsu_kamae" + switch (Dougu.te(y).dougu()) {
            case NAGINATA, YARI, SASUMATA -> "";
            case MASAKARI, KANABOU -> "_omo";
            case KUSARI -> "_kusari";
            case YUMI -> "_yumi";
            case SUDE -> "_te";
        };
    }

    @Override
    protected String walk(Yasha y) {
        return "player/tetsu_aruku";
    }

    @Override
    protected float stride() {
        return 3.4F;
    }

    /** いつも伏し目。名を呼ぶ時だけ目を上げ、最後の最後に一度だけ笑う */
    @Nullable
    @Override
    protected Mood mood(Yasha y) {
        long t = y.sceneAge();
        if (y.scene() == Scene.ARRIVAL) return t < (y.fullArrival() ? 146 : 18) ? Mood.BLINK : null;
        if (y.scene() == Scene.BOW) return t > 10 && t < 36 ? Mood.BLINK : null;
        if (y.scene() == Scene.FAREWELL) return t > 20 && t < 30 || t > 96 && t < 112 ? Mood.BLINK : null;
        long m = y.moveAge();
        return switch (y.move()) {
            case TetsuShibai.ORERU -> m > TetsuShibai.ORE_TATERU && m < TetsuShibai.ORE_REI + 26 ? Mood.BLINK : null;
            case TetsuShibai.KUZURE -> m < 50 ? Mood.HURT : null;
            case TetsuWaza.SENGAN, TetsuWaza.KETA, TetsuWaza.HASHIWARI, TetsuWaza.HASHINARI -> Mood.ANGRY;
            case TetsuWaza.SHICHININ -> m > 6 && m < 62 ? Mood.BLINK : null;
            default -> null;
        };
    }

    @Override
    protected void animate(Yasha y, NkModelInstance m, float partial) {
        Dougu.Te t = Dougu.te(y);
        for (int i = 0; i < Dougu.KAZU; i++) m.visible("oi_" + i, t.aru(Dougu.at(i)));
        // 三の段で、笈ごと下ろす
        m.visible("oi", !oroshita(y));
    }

    private static boolean oroshita(Yasha y) {
        if (y.phase() < 3) return y.scene() == Scene.FAREWELL;
        return y.scene() != Scene.SHIFT || y.sceneAge() > 34;
    }

    @Override
    protected Butai stage(Yasha y) {
        return new TetsuButai(y);
    }
}
