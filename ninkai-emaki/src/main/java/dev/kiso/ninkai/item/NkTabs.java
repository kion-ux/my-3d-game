package dev.kiso.ninkai.item;

import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.item.scroll.JutsuScrolls;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 創造モードの札。並べたい物を各リストへ登録順に足すだけでよい（空の札は画面に出ない）。
 * 「建材」「生き物」は担当が {@link #tab} で足す。
 */
public final class NkTabs {
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Ninkai.MOD_ID);
    /** 創造専用の秘具。{@code item.souzou.SouzouItems} が並べる */
    public static final List<Supplier<ItemStack>> SOUZOU = new ArrayList<>();
    public static final List<Supplier<ItemStack>> TOOLS = new ArrayList<>();
    public static final List<Supplier<ItemStack>> WEAR = new ArrayList<>();
    public static final List<Supplier<ItemStack>> BOOKS = new ArrayList<>();

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> HIGU = tab("souzou", () -> dev.kiso.ninkai.item.souzou.SouzouItems.EMAKI.toStack(), SOUZOU);
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> NINGU = tab("ningu", () -> NkItems.KUNAI.toStack(), TOOLS);
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> SHOUZOKU = tab("shouzoku", () -> WEAR.isEmpty() ? NkItems.AIZOME.toStack() : WEAR.get(0).get(), WEAR);
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAKIMONO = TABS.register("makimono", () -> CreativeModeTab.builder()
        .title(Component.translatable("itemGroup.ninkai.makimono"))
        .icon(() -> {
            List<Jutsu> all = scrolls();
            return all.isEmpty() ? NkItems.SHINOBI_NO_SHO.toStack() : JutsuScrolls.of(all.stream().max(Comparator.comparing(Jutsu::rank)).get());
        })
        .displayItems((params, out) -> {
            BOOKS.forEach(s -> out.accept(s.get()));
            for (JutsuRank r : JutsuRank.values()) out.accept(JutsuScrolls.torn(r, 1));
            for (Jutsu j : scrolls()) out.accept(JutsuScrolls.of(j));
        }).build());

    /** 秘伝の巻物を見せてよいか。クライアントが、知っている術に合わせて差し替える */
    public static BooleanSupplier secrets = () -> false;

    private NkTabs() {}

    public static DeferredHolder<CreativeModeTab, CreativeModeTab> tab(String id, Supplier<ItemStack> icon, List<Supplier<ItemStack>> content) {
        return TABS.register(id, () -> CreativeModeTab.builder().title(Component.translatable("itemGroup.ninkai." + id)).icon(icon)
            .displayItems((params, out) -> content.forEach(s -> out.accept(s.get()))).build());
    }

    /** 系統ごと・等級順の全術 */
    private static List<Jutsu> scrolls() {
        List<Jutsu> out = new ArrayList<>();
        for (School s : School.values()) {
            if (s.secret() && !secrets.getAsBoolean()) continue;
            List<Jutsu> of = new ArrayList<>(NkJutsu.bySchool(s));
            of.sort(Comparator.comparing(Jutsu::rank));
            out.addAll(of);
        }
        return out;
    }
}
