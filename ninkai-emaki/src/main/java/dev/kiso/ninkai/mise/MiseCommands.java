package dev.kiso.ninkai.mise;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.kiso.ninkai.util.NkId;
import dev.kiso.ninkai.world.data.Building;
import dev.kiso.ninkai.world.gen.Placement;
import dev.kiso.ninkai.world.gen.piece.BuildingPiece;
import java.util.Map;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** /ninkai mise … 店を建てる・商人を呼ぶ・棚を替える（権限2） */
final class MiseCommands {
    /** 通りの並び。東側・西側それぞれ手前から */
    private static final String[] EAST = {"makimonoya", "douguya", "kusuriya", "yatai"}, WEST = {"bukiya", "yorozuya", "gofukuya", "chaya"};

    private MiseCommands() {}

    static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("ninkai").requires(s -> s.hasPermission(2)).then(Commands.literal("mise").requires(s -> s.hasPermission(2))
            .then(Commands.literal("street").executes(MiseCommands::street))
            .then(Commands.literal("build").then(Commands.argument("building", StringArgumentType.word())
                .suggests((c, b) -> SharedSuggestionProvider.suggest(buildings(c.getSource().getLevel()).keySet().stream().map(ResourceLocation::getPath).filter(s -> s.startsWith("homura/")).map(s -> s.substring(7)), b))
                .executes(MiseCommands::build)))
            .then(Commands.literal("keeper").then(Commands.argument("trade", StringArgumentType.word())
                .suggests((c, b) -> SharedSuggestionProvider.suggest(java.util.Arrays.stream(Trade.values()).map(t -> t.id), b))
                .executes(MiseCommands::keeper)))
            .then(Commands.literal("restock").executes(MiseCommands::restock))));
    }

    private static Registry<Building> buildings(ServerLevel level) {
        return level.registryAccess().registryOrThrow(Building.REGISTRY);
    }

    /** 足元を通りの南の端として、北へ店を並べる。地面は均す */
    private static int street(CommandContext<CommandSourceStack> c) {
        ServerLevel level = c.getSource().getLevel();
        BlockPos at = BlockPos.containing(c.getSource().getPosition());
        int ground = at.getY() - 1, half = 3, n = 0;
        for (int side = 0; side < 2; side++) {
            int z = at.getZ() - 3;
            for (String name : side == 0 ? EAST : WEST) {
                ResourceLocation id = NkId.of("homura/" + name);
                Building b = buildings(level).get(id);
                if (b == null) continue;
                Direction front = side == 0 ? Direction.WEST : Direction.EAST;
                int w = b.lot().width(), deep = b.lot().depth(), x = side == 0 ? at.getX() + half : at.getX() - half - deep + 1;
                Placement p = Placement.at(id, b, front, false, x, z - w + 1, ground, Map.of(), "");
                place(level, p);
                z -= w + 1;
                n++;
            }
        }
        int built = n;
        c.getSource().sendSuccess(() -> Component.translatable("commands.ninkai.mise.street", built), true);
        return n;
    }

    private static int build(CommandContext<CommandSourceStack> c) {
        ServerLevel level = c.getSource().getLevel();
        ResourceLocation id = NkId.of("homura/" + StringArgumentType.getString(c, "building"));
        Building b = buildings(level).get(id);
        if (b == null) {
            c.getSource().sendFailure(Component.translatable("commands.ninkai.mise.none"));
            return 0;
        }
        Direction look = Direction.fromYRot(c.getSource().getRotation().y);
        BlockPos at = BlockPos.containing(c.getSource().getPosition()).relative(look, 3 + (b.lot().depth() + 1) / 2);
        place(level, Placement.centered(id, b, look.getOpposite(), false, at.getX(), at.getZ(), at.getY() - 1, Map.of(), ""));
        return 1;
    }

    /** 敷地を均して、村の生成と同じ手順で建てる */
    private static void place(ServerLevel level, Placement p) {
        var r = p.bounds();
        int y = p.oy() + p.b().ground() - 1;
        for (int x = r.x0() - 1; x <= r.x1() + 1; x++) for (int z = r.z0() - 1; z <= r.z1() + 1; z++) {
            for (int k = 1; k < p.b().size().getY() + 2; k++) level.setBlock(new BlockPos(x, y + k, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            for (int k = 0; k < 3; k++) {
                BlockPos q = new BlockPos(x, y - k, z);
                if (level.getBlockState(q).canBeReplaced()) level.setBlock(q, (k == 0 ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        BuildingPiece piece = new BuildingPiece(p, NkId.of("homura"));
        BlockPos o = new BlockPos(p.ox(), p.oy(), p.oz());
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.random, piece.getBoundingBox(), new ChunkPos(o), o);
    }

    private static int keeper(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        BlockPos at = BlockPos.containing(c.getSource().getPosition());
        return Keepers.stand(c.getSource().getLevel(), at, c.getSource().getRotation().y, Trade.of(StringArgumentType.getString(c, "trade")), c.getSource().getLevel().random.nextLong(), "") == null ? 0 : 1;
    }

    private static int restock(CommandContext<CommandSourceStack> c) {
        int n = 0;
        for (var e : c.getSource().getLevel().getAllEntities()) if (e instanceof Shounin s) {
            s.stall.load(new net.minecraft.nbt.CompoundTag());
            n++;
        }
        int k = n;
        c.getSource().sendSuccess(() -> Component.translatable("commands.ninkai.mise.restock", k), true);
        return n;
    }
}
