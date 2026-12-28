package dev.kiso.ninkai.client.yasha.kurine;

import dev.kiso.ninkai.client.anim.human.Wield;
import dev.kiso.ninkai.client.combat.melee.MeleeTrails;
import dev.kiso.ninkai.client.entity.NpcRenderer.Mood;
import dev.kiso.ninkai.client.hud.NinkaiHud;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.client.yasha.Butai;
import dev.kiso.ninkai.client.yasha.Kao;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.Yasha.Scene;
import dev.kiso.ninkai.entity.yasha.YashaItems;
import dev.kiso.ninkai.entity.yasha.kurine.Kugutsu;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** 繰音の姿。黒衣で立ち、早替わりの間だけ傀儡と同じ立ち方をする */
public final class KuriKao extends Kao {
    public KuriKao(IEventBus modBus) {
        KuriButai.register();
        Hinoki.init();
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, e -> e.registerEntityRenderer(Kugutsu.TYPE.get(), KugutsuRenderer::new));
        NinkaiHud.unlabelled(e -> e instanceof Kugutsu);
        MeleeTrails.blade(YashaItems.JUSSHI, 2F, 7F, 0.30F);
        Wield.register(new Wield(s -> s.is(YashaItems.JUSSHI.get())).stance("kagi_kamae").run("kagi_run").grip(0F).ninja());
    }

    /** 早替わりで傀儡の装いをしているか */
    private static boolean masked(Yasha y) {
        for (String p : y.npcLook().parts) if (p.equals("gear/kugutsu_tsugite")) return true;
        return false;
    }

    @Override
    protected String idle(Yasha y) {
        return "player/kuri_tatsu";
    }

    @Override
    protected String guard(Yasha y) {
        return "player/kuri_kamae";
    }

    @Override
    protected boolean guards(Yasha y) {
        return y.scene() == Scene.FIGHT && !masked(y);
    }

    @Override
    protected String walk(Yasha y) {
        return "player/kuri_aruku";
    }

    @Override
    protected float stride() {
        return 1.24F;
    }

    /** 笑いも怒りも、見せない */
    @Override
    protected Mood mood(Yasha y) {
        return y.scene() == Scene.FIGHT && y.hurtTime == 0 ? Mood.NORMAL : null;
    }

    @Override
    protected void animate(Yasha y, NkModelInstance m, float partial) {
        float t = y.sceneAge() + partial, d = 0;
        // 定式幕の向こうへ退がって消える
        if (y.scene() == Scene.FAREWELL) d = (t - 190) / 26F;
        else if (y.scene() == Scene.LEAVE) d = (t - 34) / 26F;
        m.dissolve = Math.min(1, Math.max(0, d));
        m.dissolveSweep = 0.4F;
    }

    @Override
    protected Butai stage(Yasha y) {
        return new KuriButai(y);
    }
}
