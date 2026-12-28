package dev.kiso.ninkai.client.yasha.tamao;

import dev.kiso.ninkai.client.anim.human.Wield;
import dev.kiso.ninkai.client.combat.melee.MeleeTrails;
import dev.kiso.ninkai.client.entity.NpcRenderer.Mood;
import dev.kiso.ninkai.client.hud.NinkaiHud;
import dev.kiso.ninkai.client.model.NkItemRenderer;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.client.yasha.Butai;
import dev.kiso.ninkai.client.yasha.Kao;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.Yasha.Scene;
import dev.kiso.ninkai.entity.yasha.YashaItems;
import dev.kiso.ninkai.entity.yasha.tamao.Itomaki;
import dev.kiso.ninkai.entity.yasha.tamao.Sora;
import dev.kiso.ninkai.entity.yasha.tamao.Tama;
import dev.kiso.ninkai.entity.yasha.tamao.TamaoShibai;
import dev.kiso.ninkai.entity.yasha.tamao.TamaoWaza;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** 宵花火の玉緒の描き方。いつも凧の上で風に乗り、よく笑う。玉と糸巻きは {@link TamaFx} と {@link Tako} が舞台の側で描く */
public final class TamaKao extends Kao {
    public TamaKao(IEventBus modBus) {
        TamaButai.register();
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, e -> {
            e.registerEntityRenderer(Tama.TYPE.get(), NoopRenderer::new);
            e.registerEntityRenderer(Itomaki.TYPE.get(), NoopRenderer::new);
        });
        NinkaiHud.unlabelled(e -> e instanceof Tama || e instanceof Itomaki);
        NkItemRenderer.register(YashaItems.YOIHANABI, "item/yoihanabi", (stack, holder, ctx, m) -> {
            m.visible("root", !(holder instanceof Yasha y) || !kieta(y));
            // 火縄の玉は目の前を塞ぐので、一人称では出さない
            m.visible("root_hinawa1", !(NkItemRenderer.eye() || ctx.firstPerson()));
            if (ctx.firstPerson() || ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND) Tsutsuguchi.held(holder, m);
        });
        MeleeTrails.blade(YashaItems.YOIHANABI, 16F, 29F, 0.36F);
        MeleeTrails.register("yoihanabi", Tsutsuguchi::sweep);
        Wield.register(new Wield(s -> s.is(YashaItems.YOIHANABI.get())).stance("oomono_kamae").run("oomono_run").grip(6.6F).ninja());
    }

    public static void event(@Nullable Entity e, Vec3 pos, String arg) {
        TamaFx.event(e, pos, arg);
    }

    /** 線香花火の玉が落ちて、暗くなって、もういない */
    static boolean kieta(Yasha y) {
        return y.scene() == Scene.FAREWELL && y.sceneAge() > Sora.SENKOU_OWARI + 3 || y.scene() == Scene.FIGHT && y.move() == TamaoWaza.KEMURI && y.moveAge() >= TamaoWaza.KEMU_KIE && y.moveAge() < TamaoWaza.KEMU_DERU;
    }

    @Override
    protected String idle(Yasha y) {
        return "player/tamao_tatsu";
    }

    @Override
    protected String guard(Yasha y) {
        return "player/tamao_kamae";
    }

    @Override
    protected String walk(Yasha y) {
        return "player/tamao_susumu";
    }

    @Override
    protected float stride() {
        return 5.0F;
    }

    /** 目を瞑ると笑った目になる。よく笑い、負けん気の時だけ口を結ぶ */
    @Nullable
    @Override
    protected Mood mood(Yasha y) {
        long t = y.sceneAge();
        if (y.scene() == Scene.FAREWELL) return t > Sora.SENKOU_CHIRU + 12 ? Mood.BLINK : null;
        if (y.scene() == Scene.BOW) return t > 24 && t < 46 ? Mood.BLINK : null;
        return switch (y.move()) {
            case TamaoShibai.WARAU -> Mood.BLINK;
            case TamaoWaza.BAKU -> y.moveAge() > 22 ? Mood.BLINK : null;
            case TamaoWaza.SAKASA -> y.moveAge() > 14 && y.moveAge() < 46 ? Mood.BLINK : null;
            case TamaoShibai.OCHIRU -> y.moveAge() < 84 ? Mood.HURT : Mood.ANGRY;
            case TamaoShibai.HARIKAE, TamaoWaza.SHAKU, TamaoWaza.TEZUTSU -> Mood.ANGRY;
            default -> null;
        };
    }

    @Override
    protected void animate(Yasha y, NkModelInstance m, float partial) {
        if (kieta(y)) m.dissolve = 1;
    }

    @Override
    protected Butai stage(Yasha y) {
        return new TamaButai(y);
    }
}
