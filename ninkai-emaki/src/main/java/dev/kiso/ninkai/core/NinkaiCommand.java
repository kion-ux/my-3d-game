package dev.kiso.ninkai.core;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.jutsu.CastFail;
import dev.kiso.ninkai.jutsu.CastManager;
import dev.kiso.ninkai.jutsu.CastOptions;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.hiden.Hiden;
import dev.kiso.ninkai.jutsu.hiden.HidenStyle;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.ninja.NinjaStat;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/** {@code /ninkai}（権限2）。撮影台本・サーバー管理・配布マップの仕掛けから使う。対象を省くと自分。 */
final class NinkaiCommand {
    private static final DynamicCommandExceptionType UNKNOWN_JUTSU = new DynamicCommandExceptionType(id -> Component.translatable("commands.ninkai.unknown_jutsu", id));
    private static final SimpleCommandExceptionType NOT_LIVING = new SimpleCommandExceptionType(Component.translatable("commands.ninkai.not_living"));
    private static final DynamicCommandExceptionType CAST_FAILED = new DynamicCommandExceptionType(m -> Component.translatable("commands.ninkai.cast_failed", m));

    /** ninkai: は省いて候補に出す（ほとんどの利用者は自作の名前空間しか使わない） */
    private static final SuggestionProvider<CommandSourceStack> JUTSU_IDS =
        (c, b) -> SharedSuggestionProvider.suggest(NkJutsu.REGISTRY.stream().map(j -> shortId(j.id())), b);
    private static final SuggestionProvider<CommandSourceStack> LEARN_TARGETS = (c, b) -> SharedSuggestionProvider.suggest(
        Stream.concat(Stream.concat(Stream.of("all"), Arrays.stream(School.values()).map(School::getSerializedName)), NkJutsu.REGISTRY.stream().map(j -> shortId(j.id()))), b);

    private NinkaiCommand() {}

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("ninkai").requires(s -> s.hasPermission(2))
            .then(Commands.literal("learn").then(target(Commands.argument("what", ResourceLocationArgument.id()).suggests(LEARN_TARGETS), NinkaiCommand::learn)))
            .then(Commands.literal("forget").then(target(Commands.argument("what", ResourceLocationArgument.id()).suggests(LEARN_TARGETS), NinkaiCommand::forget)))
            .then(Commands.literal("level").then(target(Commands.argument("level", IntegerArgumentType.integer(1, 100)), (c, p) -> {
                NinjaLogic.setLevel(p, IntegerArgumentType.getInteger(c, "level"));
                return ok(c, "level", p.getDisplayName(), NinjaData.of(p).level);
            })))
            .then(Commands.literal("exp").then(target(Commands.argument("amount", IntegerArgumentType.integer(1)), (c, p) -> {
                NinjaLogic.addExp(p, IntegerArgumentType.getInteger(c, "amount"));
                return ok(c, "exp", p.getDisplayName(), NinjaData.of(p).level, NinjaData.of(p).exp);
            })))
            .then(stat())
            .then(Commands.literal("mastery").then(jutsu().then(target(Commands.argument("value", IntegerArgumentType.integer(0, 1000)), (c, p) -> {
                Jutsu j = getJutsu(c);
                NinjaLogic.grant(p, j, false);
                NinjaLogic.setMastery(p, j.id(), IntegerArgumentType.getInteger(c, "value"));
                return ok(c, "mastery", p.getDisplayName(), j.fullName(), NinjaData.of(p).mastery(j.id()));
            }))))
            .then(Commands.literal("chakra").then(target(Commands.argument("amount", FloatArgumentType.floatArg(0F)), (c, p) -> {
                NinjaLogic.addChakra(p, FloatArgumentType.getFloat(c, "amount") - NinjaData.of(p).chakra);
                return ok(c, "chakra", p.getDisplayName(), Math.round(NinjaData.of(p).chakra));
            })))
            .then(Commands.literal("cooldown").then(target(Commands.literal("reset"), (c, p) -> {
                NinjaLogic.resetCooldowns(p);
                return ok(c, "cooldown", p.getDisplayName());
            })))
            .then(affinity())
            .then(Commands.literal("cast").then(jutsu()
                .executes(c -> cast(c, c.getSource().getPlayerOrException(), 1F))
                .then(Commands.argument("charge", FloatArgumentType.floatArg(0F, 1F))
                    .executes(c -> cast(c, c.getSource().getPlayerOrException(), FloatArgumentType.getFloat(c, "charge"))))))
            .then(Commands.literal("npc-cast").then(Commands.argument("entity", EntityArgument.entity()).then(jutsu()
                .executes(c -> cast(c, living(c), 1F))
                .then(Commands.argument("charge", FloatArgumentType.floatArg(0F, 1F))
                    .executes(c -> cast(c, living(c), FloatArgumentType.getFloat(c, "charge")))))))
            .then(Commands.literal("interrupt").then(Commands.argument("entity", EntityArgument.entity()).executes(c -> {
                LivingEntity e = living(c);
                return CastManager.interrupt(e) ? ok(c, "interrupt", e.getDisplayName()) : 0;
            })))
            .then(Commands.literal("mode")
                .then(target(Commands.literal("exit"), (c, p) -> {
                    CastManager.exitMode(p);
                    return ok(c, "mode_exit", p.getDisplayName());
                }))
                .then(target(Commands.literal("ninja_on"), (c, p) -> ninja(c, p, true)))
                .then(target(Commands.literal("ninja_off"), (c, p) -> ninja(c, p, false))))
            .then(Commands.literal("toggles").then(target(Commands.literal("off"), (c, p) -> {
                CastManager.allTogglesOff(p);
                return ok(c, "toggles_off", p.getDisplayName());
            })))
            .then(Commands.literal("money").then(target(Commands.argument("amount", IntegerArgumentType.integer(0)), (c, p) -> {
                NinjaLogic.addMon(p, IntegerArgumentType.getInteger(c, "amount") - NinjaData.of(p).mon);
                return ok(c, "money", p.getDisplayName(), NinjaData.of(p).mon);
            })))
            .then(Commands.literal("reputation").then(Commands.argument("faction", StringArgumentType.word())
                .then(target(Commands.argument("value", IntegerArgumentType.integer(-1000, 1000)), (c, p) -> {
                    String f = StringArgumentType.getString(c, "faction");
                    return ok(c, "reputation", p.getDisplayName(), f, NinjaLogic.setReputation(p, f, IntegerArgumentType.getInteger(c, "value")));
                }))))
            .then(hiden())
            .then(target(Commands.literal("info"), NinkaiCommand::info)));
    }

    // ------------------------------------------------------------ 引数の部品

    @FunctionalInterface
    private interface PlayerAction {
        int run(CommandContext<CommandSourceStack> c, ServerPlayer p) throws CommandSyntaxException;
    }

    /** 末尾に [プレイヤー...] を付けられるようにする。省略時は自分 */
    private static <T extends com.mojang.brigadier.builder.ArgumentBuilder<CommandSourceStack, T>> T target(T node, PlayerAction action) {
        return node.executes(c -> action.run(c, c.getSource().getPlayerOrException()))
            .then(Commands.argument("players", EntityArgument.players()).executes(c -> {
                int n = 0;
                for (ServerPlayer p : EntityArgument.getPlayers(c, "players")) n += action.run(c, p);
                return n;
            }));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, ResourceLocation> jutsu() {
        return Commands.argument("jutsu", ResourceLocationArgument.id()).suggests(JUTSU_IDS);
    }

    private static Jutsu getJutsu(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ResourceLocation id = ResourceLocationArgument.getId(c, "jutsu");
        Jutsu j = lookup(id);
        if (j == null) throw UNKNOWN_JUTSU.create(id.toString());
        return j;
    }

    /** 名前空間を省くと minecraft: になるので ninkai: と読み替える */
    private static Jutsu lookup(ResourceLocation id) {
        Jutsu j = NkJutsu.REGISTRY.get(id);
        return j == null && id.getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE) ? NkJutsu.REGISTRY.get(NkId.of(id.getPath())) : j;
    }

    private static String shortId(ResourceLocation id) {
        return id.getNamespace().equals(Ninkai.MOD_ID) ? id.getPath() : id.toString();
    }

    private static LivingEntity living(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        Entity e = EntityArgument.getEntity(c, "entity");
        if (e instanceof LivingEntity l) return l;
        throw NOT_LIVING.create();
    }

    private static int ok(CommandContext<CommandSourceStack> c, String key, Object... args) {
        c.getSource().sendSuccess(() -> Component.translatable("commands.ninkai." + key, args), true);
        return 1;
    }

    // ------------------------------------------------------------ 本体

    /** 術ID / 系統名 / all を術の一覧へ */
    private static List<Jutsu> resolve(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ResourceLocation id = ResourceLocationArgument.getId(c, "what");
        if (id.getPath().equals("all")) return NkJutsu.REGISTRY.stream().filter(j -> !j.school().secret()).toList(); // 秘伝は learn hiden か hiden <流派>
        for (School s : School.values()) {
            if (s.getSerializedName().equals(id.getPath())) return NkJutsu.bySchool(s);
        }
        Jutsu j = lookup(id);
        if (j == null) throw UNKNOWN_JUTSU.create(id.toString());
        return List.of(j);
    }

    private static int learn(CommandContext<CommandSourceStack> c, ServerPlayer p) throws CommandSyntaxException {
        List<Jutsu> list = resolve(c);
        int n = 0;
        // まとめて覚える時は画面が知らせで埋まるので黙らせる
        for (Jutsu j : list) n += NinjaLogic.grant(p, j, list.size() == 1) ? 1 : 0;
        ok(c, "learn", p.getDisplayName(), n);
        return n;
    }

    private static int forget(CommandContext<CommandSourceStack> c, ServerPlayer p) throws CommandSyntaxException {
        List<Jutsu> list = resolve(c);
        int n = 0;
        for (Jutsu j : list) n += NinjaLogic.forget(p, j.id()) ? 1 : 0;
        ok(c, "forget", p.getDisplayName(), n);
        return n;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> stat() {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("stat");
        for (NinjaStat s : NinjaStat.values()) {
            root.then(Commands.literal(s.id).then(target(Commands.argument("value", IntegerArgumentType.integer(0)), (c, p) -> {
                NinjaLogic.setStat(p, s, IntegerArgumentType.getInteger(c, "value"));
                return ok(c, "stat", p.getDisplayName(), Component.translatable("stat.ninkai." + s.id), NinjaData.of(p).stat(s));
            })));
        }
        return root.then(target(Commands.literal("reset"), (c, p) -> {
            NinjaLogic.resetStats(p);
            return ok(c, "stat_reset", p.getDisplayName(), NinjaData.of(p).points);
        }));
    }

    /** 秘伝の流派を、流祖の影に授かったのと同じ手順で授ける */
    private static LiteralArgumentBuilder<CommandSourceStack> hiden() {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("hiden");
        for (HidenStyle s : HidenStyle.values()) {
            root.then(target(Commands.literal(s.id), (c, p) -> {
                Hiden.teach(p, s, null);
                return ok(c, "hiden", p.getDisplayName(), s.displayName());
            }));
        }
        return root;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> affinity() {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("affinity");
        for (School s : School.OPEN) {
            root.then(target(Commands.literal(s.getSerializedName()), (c, p) -> {
                NinjaLogic.setAffinity(p, s);
                return ok(c, "affinity", p.getDisplayName(), s.displayName());
            }));
        }
        return root.then(target(Commands.literal("none"), (c, p) -> {
            NinjaLogic.setAffinity(p, null);
            return ok(c, "affinity_none", p.getDisplayName());
        }));
    }

    private static int cast(CommandContext<CommandSourceStack> c, LivingEntity who, float charge) throws CommandSyntaxException {
        Jutsu j = getJutsu(c);
        CastFail fail = CastManager.tryBegin(who, j, CastOptions.free().charge(charge));
        if (fail != null) throw CAST_FAILED.create(fail.message());
        return ok(c, "cast", who.getDisplayName(), j.fullName());
    }

    private static int ninja(CommandContext<CommandSourceStack> c, ServerPlayer p, boolean on) {
        NinjaLogic.setNinjaMode(p, on);
        return ok(c, on ? "ninja_on" : "ninja_off", p.getDisplayName());
    }

    private static int info(CommandContext<CommandSourceStack> c, ServerPlayer p) {
        NinjaData d = NinjaData.of(p);
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("commands.ninkai.info.head", p.getDisplayName(), d.title().displayName(), d.level, d.exp, NinjaLogic.expToNext(d.level)));
        lines.add(Component.translatable("commands.ninkai.info.vitals", Math.round(d.chakra), Math.round(d.maxChakra()), Math.round(d.stamina), Math.round(d.maxStamina())));
        MutableComponent stats = Component.empty();
        for (NinjaStat s : NinjaStat.values()) stats.append(s.kanji + d.stat(s) + " ");
        lines.add(Component.translatable("commands.ninkai.info.stats", stats, d.points));
        lines.add(Component.translatable("commands.ninkai.info.misc", d.learned.size(), d.mon, d.affinity == null ? "-" : d.affinity.displayName()));
        d.reputation.forEach((k, v) -> lines.add(Component.literal("  " + k + ": " + v)));
        for (Component line : lines) c.getSource().sendSuccess(() -> line, false);
        return d.level;
    }
}
