package dev.kiso.ninkai.client.yasha.daishou;

import dev.kiso.ninkai.client.combat.melee.MeleeTrails;
import dev.kiso.ninkai.client.anim.human.Wield;
import dev.kiso.ninkai.client.hud.NinkaiHud;
import dev.kiso.ninkai.client.model.NkItemRenderer;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.client.model.NkWearables;
import dev.kiso.ninkai.client.yasha.Butai;
import dev.kiso.ninkai.client.yasha.Kao;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.Yasha.Scene;
import dev.kiso.ninkai.entity.yasha.YashaItems;
import dev.kiso.ninkai.entity.yasha.daishou.DaiShibai;
import dev.kiso.ninkai.entity.yasha.daishou.Tsurigane;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** 大鐘坊の姿。槌は手か背に、鐘は背か、{@link Tsurigane} として場に */
public final class DaiKao extends Kao {
    /** 手が空いているか（鐘を扱う・笑う・踏む間） */
    private static final Map<Entity, Boolean> KARA = new WeakHashMap<>();

    public DaiKao(IEventBus modBus) {
        DaiButai.register();
        Ishidatami.init();
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, e -> e.registerEntityRenderer(Tsurigane.TYPE.get(), TsuriganeRenderer::new));
        NinkaiHud.unlabelled(e -> e instanceof Tsurigane);
        NkItemRenderer.register(YashaItems.HYAKUHACHI, "item/hyakuhachi", (stack, holder, ctx, m) -> m.visible("root", !(holder instanceof Yasha y) || !empty(y)));
        MeleeTrails.blade(YashaItems.HYAKUHACHI, 15F, 25F, 0.34F);
        Wield.register(new Wield(s -> s.is(YashaItems.HYAKUHACHI.get())).stance("oomono_kamae").run("oomono_run").grip(7F).ninja());
    }

    public static void event(@Nullable Entity e, Vec3 pos, String arg) {
        if (e instanceof Yasha) KARA.put(e, arg.equals("kara"));
    }

    static boolean empty(Yasha y) {
        return KARA.getOrDefault(y, false);
    }

    @Override
    protected String idle(Yasha y) {
        return "player/dai_tatsu";
    }

    @Override
    protected String guard(Yasha y) {
        return "player/dai_kamae";
    }

    @Override
    protected String walk(Yasha y) {
        return "player/dai_aruku";
    }

    @Override
    protected float stride() {
        return 2.28F;
    }

    @Override
    protected void wear(Yasha y, NkWearables.Collector out) {
        Tsurigane t = Tsurigane.of(y);
        if (t != null && t.worn()) out.add("wear/tsurigane_seoi");
        if (empty(y)) out.add("wear/hyakuhachi_osame");
    }

    @Override
    protected void animate(Yasha y, NkModelInstance m, float partial) {
        float t = y.sceneAge() + partial, d = 0;
        // 落ちてきた鐘の中にいる間は、まだ見えない
        if (y.scene() == Scene.ARRIVAL && t < (y.fullArrival() ? DaiShibai.AGE : 26) + 1) d = 1;
        else if (y.scene() == Scene.FAREWELL) d = (t - 172) / 36F;
        else if (y.scene() == Scene.LEAVE) d = (t - 34) / 30F;
        m.dissolve = Math.min(1, Math.max(0, d));
        m.dissolveSweep = 0.5F;
    }

    @Override
    protected Butai stage(Yasha y) {
        KARA.remove(y);
        return new DaiButai(y);
    }
}
