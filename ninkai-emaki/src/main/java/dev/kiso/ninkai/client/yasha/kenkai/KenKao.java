package dev.kiso.ninkai.client.yasha.kenkai;

import dev.kiso.ninkai.client.anim.human.Wield;
import dev.kiso.ninkai.client.combat.melee.MeleeTrails;
import dev.kiso.ninkai.client.entity.NpcRenderer.Mood;
import dev.kiso.ninkai.client.model.NkItemRenderer;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.client.yasha.Butai;
import dev.kiso.ninkai.client.yasha.Kao;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.Yasha.Scene;
import dev.kiso.ninkai.entity.yasha.YashaItems;
import dev.kiso.ninkai.entity.yasha.kenkai.KenShibai;
import dev.kiso.ninkai.entity.yasha.kenkai.KenWaza;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;

/** 言霊の硯海の描き方。裸足ですり足、背の丸い老人。筆を投げ上げている間は手が空き、「留守」の間は墨になって消える */
public final class KenKao extends Kao {
    public KenKao(IEventBus modBus) {
        KenButai.register();
        KenAshi.register();
        NkItemRenderer.register(YashaItems.KENKAI, "item/kenkai", (stack, holder, ctx, m) -> {
            m.visible("root", !(holder instanceof Yasha y) || !KenFx.kara(y));
            // 房は目の前を塞ぐので、一人称では出さない
            boolean fp = NkItemRenderer.eye() || ctx.firstPerson();
            m.visible("root_himo1", !fp);
            m.visible("root_himo2", !fp);
            if (ctx.firstPerson() || ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND) Fudesaki.held(holder, m);
        });
        MeleeTrails.blade(YashaItems.KENKAI, 17F, 33F, 0.34F);
        MeleeTrails.register("kenkai", Fudesaki::sweep);
        Wield.register(new Wield(s -> s.is(YashaItems.KENKAI.get())).stance("fude_kamae").run("fude_run").grip(8F).ninja());
    }

    public static void event(@Nullable Entity e, Vec3 pos, String arg) {
        KenFx.event(e, pos, arg);
    }

    @Override
    protected String idle(Yasha y) {
        return "player/ken_tatsu";
    }

    @Override
    protected String guard(Yasha y) {
        return "player/ken_kamae";
    }

    @Override
    protected String walk(Yasha y) {
        return "player/ken_aruku";
    }

    @Override
    protected float stride() {
        return 1.39F;
    }

    /** 眠っている時は、目を閉じる */
    @Nullable
    @Override
    protected Mood mood(Yasha y) {
        return y.move() == KenShibai.NEMURU && y.moveAge() > 14 ? Mood.BLINK : null;
    }

    @Override
    protected void animate(Yasha y, NkModelInstance m, float partial) {
        float t = y.sceneAge() + partial, d = 0;
        if (y.scene() == Scene.FAREWELL) d = (t - 168) / 22F;
        else if (y.scene() == Scene.LEAVE) d = (t - 40) / 24F;
        else if (y.move() == KenWaza.RUSU) {
            // 墨になって消え、墨だまりから立つ
            float a = y.moveAge() + partial;
            d = a < KenWaza.RUSU_DERU ? (a - KenWaza.RUSU_KIE + 4) / 4F : 1 - (a - KenWaza.RUSU_DERU) / 5F;
        } else if (y.move() == KenShibai.ICHI) {
            // 座る前に、間合いを取り直して消える
            float a = y.moveAge() + partial;
            d = a < 24 ? (a - 17) / 6F : 1 - (a - 25) / 6F;
        }
        m.dissolve = Mth.clamp(d, 0, 1);
        m.dissolveSweep = 0.5F;
    }

    @Override
    protected Butai stage(Yasha y) {
        return new KenButai(y);
    }
}
