package dev.kiso.ninkai.item.book;

import com.mojang.brigadier.arguments.StringArgumentType;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.item.NkComponents;
import dev.kiso.ninkai.item.NkItems;
import dev.kiso.ninkai.item.scroll.JutsuScrolls;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * 感応紙に浮かんだ二つの系統から一つを選ぶ。
 * 今は会話欄の札を押すか、紙をもう一度使って選ぶ。専用の画面を作る時は {@link #asker} を差し替え、
 * 選ばれたら {@link #choose} を呼べばよい（正しい候補かどうかはここで確かめる）。
 */
public final class AffinityChoice {
    @FunctionalInterface
    public interface Asker {
        void ask(ServerPlayer player, List<School> candidates);
    }

    /** 生まれ持つ質として浮かぶ五つ。ほかの系統は修行で得る */
    private static final List<School> NATURAL = List.of(School.KATON, School.SUITON, School.FUTON, School.DOTON, School.RAITON);
    private static final String COMMAND = "kannou";
    private static Asker asker = AffinityChoice::chat;

    private AffinityChoice() {}

    public static void asker(Asker a) {
        asker = a;
    }

    static List<School> candidates(RandomSource random) {
        List<School> pool = new ArrayList<>(NATURAL);
        School a = pool.remove(random.nextInt(pool.size()));
        return List.of(a, pool.get(random.nextInt(pool.size())));
    }

    static void ask(ServerPlayer p, List<School> candidates) {
        asker.ask(p, candidates);
    }

    private static void chat(ServerPlayer p, List<School> candidates) {
        MutableComponent row = Component.empty();
        for (School s : candidates) {
            Component name = Component.translatable("school.ninkai." + s.getSerializedName());
            row.append(Component.translatable("message.ninkai.kannou.choice", name).withStyle(st -> st.withColor(s.bright).withBold(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/" + COMMAND + " " + s.getSerializedName()))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("message.ninkai.kannou.hover", name))))).append("  ");
        }
        p.sendSystemMessage(Component.translatable("message.ninkai.kannou.ask"));
        p.sendSystemMessage(row);
        Component[] name = candidates.stream().map(s -> Component.translatable("school.ninkai." + s.getSerializedName()).withColor(s.bright)).toArray(Component[]::new);
        p.sendSystemMessage(Component.translatable("message.ninkai.kannou.how", Component.keybind("key.use"), name[0], Component.keybind("key.sneak"), name[1])
            .withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    /** 選んだ系統を授ける。候補の浮かんだ紙を持っていなければ何もしない */
    public static boolean choose(ServerPlayer p, School school) {
        if (NinjaData.of(p).affinity != null) return false;
        ItemStack paper = ItemStack.EMPTY;
        for (InteractionHand h : InteractionHand.values()) if (has(p.getItemInHand(h), school)) paper = p.getItemInHand(h);
        if (paper.isEmpty()) for (ItemStack s : p.getInventory().items) if (has(s, school)) paper = s;
        if (paper.isEmpty()) return false;
        paper.shrink(1);
        NinjaLogic.setAffinity(p, school);
        // 最初の術は、その系統のいちばんやさしい一つ。体の技もひとつ
        List<Jutsu> first = JutsuScrolls.pool(List.of(school), JutsuRank.E, JutsuRank.E);
        if (first.isEmpty()) first = JutsuScrolls.pool(List.of(school), JutsuRank.E, JutsuRank.C);
        if (!first.isEmpty()) NinjaLogic.grant(p, first.get(0), true);
        Jutsu renga = NkJutsu.REGISTRY.get(NkId.of("taijutsu/renga"));
        if (renga != null) NinjaLogic.grant(p, renga, true);
        p.displayClientMessage(Component.translatable("message.ninkai.kannou.done", Component.translatable("school.ninkai." + school.getSerializedName()).withColor(school.bright)), false);
        // 次に何をすればよいかを、いまのキー割り当てのまま伝える
        p.displayClientMessage(Component.translatable("message.ninkai.kannou.next", Component.keybind("key.ninkai.mode"), Component.keybind("key.use"),
            Component.keybind("key.attack"), Component.keybind("key.ninkai.dash"), Component.keybind("key.ninkai.book")).withStyle(net.minecraft.ChatFormatting.GRAY), false);
        Fx.on(p, "item/scroll/burn").params(school.ordinal(), 3).send();
        NkSounds.play(p, "item.scroll_burn", 0.8F, 1F);
        NkSounds.play(p, "item.kannou_done", 1F, 1F);
        return true;
    }

    private static boolean has(ItemStack s, School school) {
        List<School> c = s.is(NkItems.KANNOUSHI.get()) ? s.get(NkComponents.CANDIDATES) : null;
        return c != null && c.contains(school);
    }

    public static void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal(COMMAND).then(Commands.argument("school", StringArgumentType.word()).executes(c -> {
            ServerPlayer p = c.getSource().getPlayerOrException();
            String id = StringArgumentType.getString(c, "school");
            for (School s : School.values()) if (s.getSerializedName().equals(id)) return choose(p, s) ? 1 : 0;
            return 0;
        })));
    }
}
