package dev.kiso.ninkai.client.yasha.shino;

import dev.kiso.ninkai.client.combat.melee.MeleeTrails;
import dev.kiso.ninkai.client.entity.NpcRenderer.Mood;
import dev.kiso.ninkai.client.anim.human.Wield;
import dev.kiso.ninkai.client.model.NkItemRenderer;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.client.model.NkWearables;
import dev.kiso.ninkai.client.yasha.Butai;
import dev.kiso.ninkai.client.yasha.Kao;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.Yasha.Scene;
import dev.kiso.ninkai.entity.yasha.YashaItems;
import dev.kiso.ninkai.entity.yasha.shino.ShinoShibai;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** 篠突の姿。抜いた刃は手に、納めた柄は腰に。どちらかは動きの中の shino:nuku / shino:osame が決める */
public final class ShinoKao extends Kao {
    private static final Map<Entity, Boolean> NUKI = new WeakHashMap<>();

    public ShinoKao() {
        ShinoButai.register();
        NkItemRenderer.register(YashaItems.AMAYAMI, "item/amayami", (stack, holder, ctx, m) -> m.visible("root", !(holder instanceof Yasha y) || drawn(y) && ShinoOugi.hidden(y, 0) < 0.5F));
        MeleeTrails.blade(YashaItems.AMAYAMI, 5F, 31F, 0.13F);
        Wield.register(new Wield(s -> s.is(YashaItems.AMAYAMI.get())).stance("sword_kamae").run("sword_run").rest("sword_osame", "sword_run_osame").grip(4.4F).ninja());
    }

    public static void event(@Nullable Entity e, Vec3 pos, String arg) {
        if (e instanceof Yasha) NUKI.put(e, arg.equals("nuku"));
    }

    static boolean drawn(Yasha y) {
        return NUKI.getOrDefault(y, false);
    }

    static void sheathe(Yasha y) {
        NUKI.put(y, false);
    }

    @Override
    protected String idle(Yasha y) {
        return "player/shino_tatsu";
    }

    /** 構えは抜いているかで変わる。抜いていなければ、立っているだけ */
    @Override
    protected String guard(Yasha y) {
        return "player/shino_sei";
    }

    @Override
    protected String walk(Yasha y) {
        return "player/shino_aruku";
    }

    @Override
    protected float stride() {
        return 1.55F;
    }

    @Override
    protected boolean guards(Yasha y) {
        return drawn(y);
    }

    @Override
    protected Mood mood(Yasha y) {
        return y.scene() == Scene.FIGHT && y.phase() < 3 && y.hurtTime == 0 ? Mood.NORMAL : null;
    }

    @Override
    protected void wear(Yasha y, NkWearables.Collector out) {
        if (!drawn(y) && ShinoOugi.hidden(y, 0) < 0.5F) out.add("wear/amayami_tsuka");
    }

    /** 雨脚に紛れている間は、雨に溶ける */
    @Override
    protected void animate(Yasha y, NkModelInstance m, float partial) {
        float d = 0;
        if (y.move() == ShinoShibai.AMAASHI) {
            float t = y.moveAge() + partial, v = ShinoShibai.VEIL;
            d = t < v ? t / v : 1 - (t - v) / v;
        } else if (y.scene() == Scene.FAREWELL) d = (y.sceneAge() + partial - 146) / 34F;
        else if (y.scene() == Scene.LEAVE) d = (y.sceneAge() + partial - 30) / 34F;
        d = Math.max(d, ShinoOugi.hidden(y, partial));
        m.dissolve = Math.min(1, Math.max(0, d));
        m.dissolveSweep = -0.4F;
    }

    @Override
    protected Butai stage(Yasha y) {
        return new ShinoButai(y);
    }
}
