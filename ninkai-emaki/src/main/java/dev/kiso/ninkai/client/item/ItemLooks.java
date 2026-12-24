package dev.kiso.ninkai.client.item;

import dev.kiso.ninkai.client.model.NkItemRenderer;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.item.NkComponents;
import dev.kiso.ninkai.item.NkItems;
import dev.kiso.ninkai.item.food.NinjaFoodItem;
import dev.kiso.ninkai.item.scroll.JutsuScrolls;
import dev.kiso.ninkai.item.tool.GrappleHook;
import dev.kiso.ninkai.item.tool.WindmillItem;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.School;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredItem;

/** 手に持つ・置く・飾る時の立体。食べ物は一口ごとに減り、巻物は等級と系統で姿を変える */
final class ItemLooks {
    /** 大風車の羽の開き(度)。骨はクリップの後に動かすので、値だけ先に置いておく */
    private static final Map<NkModelInstance, float[]> OPEN = new WeakHashMap<>();

    private ItemLooks() {}

    static void register() {
        for (DeferredItem<?> s : List.of(NkItems.KUNAI, NkItems.SHURIKEN, NkItems.SENBON, NkItems.BAKUFU, NkItems.BAKUFU_KUNAI, NkItems.KEMURIDAMA, NkItems.HIKARIDAMA, NkItems.MAKIBISHI, NkItems.KOUSEN,
            NkItems.MIGAWARI_FUDA, NkItems.HAKUSHI_MAKIMONO, NkItems.SHINOBI_NO_SHO, NkItems.NINMUSHO, NkItems.SATO_NO_CHIZU, NkItems.MON, NkItems.ZENISASHI, NkItems.SAKURAMOCHI, NkItems.NURIGUSURI,
            NkItems.KITSUKEGUSURI, NkItems.HOUTAI, NkItems.FUDE, NkItems.KIKOU, NkItems.TAMAHAGANE, NkItems.KOHAKU, NkItems.YOUKAI_NO_AKASHI, NkItems.SUMI, NkItems.KINZUMI)) {
            NkItemRenderer.register(s, "item/" + s.getId().getPath());
        }
        NkItemRenderer.register(NkItems.OOFUUSHA, "item/oofuusha", ItemLooks::wheel);
        NkItemRenderer.register(NkItems.KAGINAWA, "item/kaginawa", (stack, holder, ctx, m) -> m.visible("hook", holder == null || !inHand(ctx) || GrappleHook.of(holder) == null));
        NkItemRenderer.register(NkItems.JUTSU_MAKIMONO, "item/jutsu_makimono", ItemLooks::scroll);
        NkItemRenderer.register(NkItems.YABURE_MAKIMONO, "item/yabure_makimono", (stack, holder, ctx, m) -> m.visible("root", !between(stack, holder, ctx)));
        NkItemRenderer.register(NkItems.KANNOUSHI, "item/kannoushi", (stack, holder, ctx, m) -> {
            ink(stack, m);
            m.visible("root", !between(stack, holder, ctx));
        });
        food(NkItems.ONIGIRI, "a", "b", "c");
        food(NkItems.MANJUU, "a", "b");
        food(NkItems.SENBEI, "a", "b");
        skewer(NkItems.DANGO);
        skewer(NkItems.ODEN);
        for (DeferredItem<?> s : List.of(NkItems.SOBA, NkItems.MATCHA)) {
            NkItemRenderer.register(s, "item/" + s.getId().getPath(), (stack, holder, ctx, m) -> m.visible("full", !using(stack, holder) || progress(holder) < 0.78F));
        }
        for (DeferredItem<?> s : List.of(NkItems.AMAZAKE, NkItems.HYOUROUGAN)) NkItemRenderer.register(s, "item/" + s.getId().getPath());
    }

    private static boolean inHand(ItemDisplayContext ctx) {
        return ctx.firstPerson() || ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
    }

    private static boolean using(ItemStack stack, @Nullable LivingEntity holder) {
        return holder != null && holder.isUsingItem() && holder.getUseItem() == stack;
    }

    /** 両手の間に描いている間(OpenScroll)は、片手の分を隠す */
    private static boolean between(ItemStack stack, @Nullable LivingEntity holder, ItemDisplayContext ctx) {
        return inHand(ctx) && using(stack, holder) && OpenScroll.reading(holder);
    }

    private static float progress(LivingEntity holder) {
        ItemStack s = holder.getUseItem();
        return (holder.getTicksUsingItem() + partial()) / Math.max(1, s.getUseDuration(holder));
    }

    private static float partial() {
        return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
    }

    /** 一口ごとに次の形へ替わる物。最後の形は食べ終えるまで残る */
    private static void food(DeferredItem<NinjaFoodItem> item, String... stages) {
        NkItemRenderer.register(item, "item/" + item.getId().getPath(), (stack, holder, ctx, m) -> {
            int n = using(stack, holder) ? Math.min(stages.length - 1, item.get().bitten(holder)) : 0;
            for (int i = 0; i < stages.length; i++) m.visible(stages[i], i == n);
        });
    }

    /** 串の先から一つずつ消える */
    private static void skewer(DeferredItem<NinjaFoodItem> item) {
        NkItemRenderer.register(item, "item/" + item.getId().getPath(), (stack, holder, ctx, m) -> {
            int n = using(stack, holder) ? item.get().bitten(holder) : 0;
            for (int i = 1; i <= 3; i++) m.visible("ball_" + i, i > n);
        });
    }

    /** 畳んでいれば羽は重なり、構えれば十字に開く */
    private static void wheel(ItemStack stack, @Nullable LivingEntity holder, ItemDisplayContext ctx, NkModelInstance m) {
        float[] deg = OPEN.computeIfAbsent(m, k -> {
            float[] v = new float[2];
            k.animator.add((mm, motion, time, dt) -> {
                for (int i = 1; i <= 4; i++) mm.rotate(mm.bone("blade_" + i), 0F, v[0] * (i - 1), 0F);
                mm.rotate(mm.bone("root"), 0F, v[1], 0F);
            });
            return v;
        });
        boolean wide = ctx == ItemDisplayContext.FIXED || HeldView.showing(holder, stack);
        float k = wide ? 1F : using(stack, holder) ? WindmillItem.open(holder.getTicksUsingItem() + partial()) : 0F;
        // 一人称で畳んで持つ時は、重ねた刃を視界の右下に立てる
        deg[1] = ctx.firstPerson() ? -66F * (1F - k) : 0F;
        // 開き切る手前で少し行き過ぎてから止まる
        deg[0] = 6F + 84F * k + (k > 0F && k < 1F ? 14F * Mth.sin(k * Mth.PI) * k : 0F);
    }

    private static void scroll(ItemStack stack, @Nullable LivingEntity holder, ItemDisplayContext ctx, NkModelInstance m) {
        Jutsu j = JutsuScrolls.jutsu(stack);
        JutsuRank rank = j == null ? JutsuRank.E : j.rank();
        for (JutsuRank r : JutsuRank.values()) m.visible("rank_" + r.name().toLowerCase(Locale.ROOT), r == rank);
        for (School s : School.values()) m.visible("crest_" + s.getSerializedName(), j != null && s == j.school());
        if (j != null) m.tint("school", j.school().main).tint("glow", j.school().bright);
        m.visible("root", !between(stack, holder, ctx));
    }

    static void ink(ItemStack stack, NkModelInstance m) {
        List<School> c = stack.get(NkComponents.CANDIDATES);
        boolean wet = c != null && c.size() >= 2;
        m.visible("ink_a", wet).visible("ink_b", wet);
        if (wet) m.tint("a", c.get(0).main).tint("b", c.get(1).main);
    }
}
