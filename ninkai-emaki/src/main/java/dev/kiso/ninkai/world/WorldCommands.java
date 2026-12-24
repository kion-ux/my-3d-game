package dev.kiso.ninkai.world;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.datafixers.util.Pair;
import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.world.gen.piece.Worldgen;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.Structure;

/** /ninkai site … 集落の確認用(権限2) */
final class WorldCommands {
    private WorldCommands() {}

    static void register(CommandDispatcher<CommandSourceStack> d, CommandBuildContext ctx) {
        d.register(Commands.literal("ninkai").requires(s -> s.hasPermission(2)).then(Commands.literal("site").requires(s -> s.hasPermission(2))
            .then(Commands.literal("here").executes(WorldCommands::here))
            .then(Commands.literal("list").executes(WorldCommands::list))
            .then(Commands.literal("point").then(Commands.argument("name", StringArgumentType.word()).executes(WorldCommands::point)))
            .then(Commands.literal("tp").then(Commands.argument("structure", ResourceLocationArgument.id())
                .suggests((c, b) -> SharedSuggestionProvider.suggestResource(
                    c.getSource().registryAccess().registryOrThrow(Registries.STRUCTURE).keySet().stream().filter(k -> k.getNamespace().equals(Ninkai.MOD_ID)), b))
                .executes(WorldCommands::tp)))));
    }

    private static int here(CommandContext<CommandSourceStack> c) {
        BlockPos p = BlockPos.containing(c.getSource().getPosition());
        var r = Settlements.at(c.getSource().getLevel(), p);
        c.getSource().sendSuccess(() -> r.map(s -> Component.translatable("commands.ninkai.site.here", s.name(), s.type().toString(), s.centre().toShortString(), s.radius()))
            .orElse(Component.translatable("commands.ninkai.site.none")), false);
        return r.isPresent() ? 1 : 0;
    }

    private static int list(CommandContext<CommandSourceStack> c) {
        var all = Settlements.get(c.getSource().getLevel()).all();
        for (SettlementRecord s : all) {
            c.getSource().sendSuccess(() -> Component.translatable("commands.ninkai.site.here", s.name(), s.type().toString(), s.centre().toShortString(), s.radius()), false);
        }
        return all.size();
    }

    /** 今いる集落の主な地点(gate/plaza/hall/建物の役)へ移動 */
    private static int point(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        var src = c.getSource();
        BlockPos at = BlockPos.containing(src.getPosition());
        var r = Settlements.get(src.getLevel()).nearest(at, s -> true);
        BlockPos p = r.map(s -> s.points().get(StringArgumentType.getString(c, "name"))).orElse(null);
        if (p == null) {
            src.sendFailure(Component.translatable("commands.ninkai.site.none"));
            return 0;
        }
        src.getPlayerOrException().teleportTo(src.getLevel(), p.getX() + 0.5, p.getY(), p.getZ() + 0.5, src.getRotation().y, src.getRotation().x);
        return 1;
    }

    /** 一番近い構造物を探し、中心の上へ移動 */
    private static int tp(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        var src = c.getSource();
        ServerLevel level = src.getLevel();
        ResourceLocation id = ResourceLocationArgument.getId(c, "structure");
        Holder<Structure> h = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getHolder(ResourceKey.create(Registries.STRUCTURE, id)).orElse(null);
        if (h == null) {
            src.sendFailure(Component.translatable("commands.ninkai.site.none"));
            return 0;
        }
        long t = System.nanoTime();
        Pair<BlockPos, Holder<Structure>> r = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(h), BlockPos.containing(src.getPosition()), 100, false);
        long ms = (System.nanoTime() - t) / 1_000_000;
        if (r == null) {
            Worldgen.trace("{} は見つからない ({}ms)", id, ms);
            src.sendFailure(Component.translatable("commands.ninkai.site.none"));
            return 0;
        }
        BlockPos p = r.getFirst();
        Worldgen.trace("{} を {} で発見 ({}ms)", id, p.toShortString(), ms);
        int y = level.getChunkSource().getGenerator().getBaseHeight(p.getX(), p.getZ(), net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG, level, level.getChunkSource().randomState());
        src.getPlayerOrException().teleportTo(level, p.getX() + 0.5, y + 4, p.getZ() + 0.5, 0, 0);
        src.sendSuccess(() -> Component.translatable("commands.ninkai.site.found", id.toString(), p.toShortString()), false);
        return 1;
    }
}
