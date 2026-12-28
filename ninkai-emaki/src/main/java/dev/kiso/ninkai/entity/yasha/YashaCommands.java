package dev.kiso.ninkai.entity.yasha;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import java.util.Arrays;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** /ninkai yasha come 星 [quick|honki] | phase 1..4 | light 星|all | forget | clear （権限2） */
final class YashaCommands {
    private YashaCommands() {}

    static void register(RegisterCommandsEvent e) {
        var star = Commands.argument("star", StringArgumentType.word()).suggests((c, b) -> SharedSuggestionProvider.suggest(Arrays.stream(Hoshi.ALL).map(Hoshi::getSerializedName), b));
        e.getDispatcher().register(Commands.literal("ninkai").then(Commands.literal("yasha").requires(s -> s.hasPermission(2))
            .then(Commands.literal("light").then(Commands.literal("all").executes(c -> light(c, Hoshi.FULL)))
                .then(Commands.argument("star", StringArgumentType.word()).suggests((c, b) -> SharedSuggestionProvider.suggest(Arrays.stream(Hoshi.ALL).map(Hoshi::getSerializedName), b)).executes(c -> {
                    Hoshi h = Hoshi.of(StringArgumentType.getString(c, "star"));
                    return h == null || !(c.getSource().getEntity() instanceof ServerPlayer p) ? 0 : light(c, YashaRecord.of(p).lit() | h.bit());
                })))
            .then(Commands.literal("forget").executes(c -> light(c, 0)))
            .then(Commands.literal("clear").executes(c -> {
                int n = 0;
                for (Kurai k : Kurai.all()) {
                    k.dismiss();
                    n++;
                }
                return n;
            }))));
        // 夜叉に会う道は果たし状だけ。呼び出し・段飛ばし・合図は、作っている時にしか無い
        if (!net.neoforged.fml.loading.FMLEnvironment.production) e.getDispatcher().register(Commands.literal("ninkai").then(Commands.literal("yasha").requires(s -> s.hasPermission(2))
            .then(Commands.literal("come").then(star.executes(c -> come(c, true, false))
                .then(Commands.literal("quick").executes(c -> come(c, false, false)))
                .then(Commands.literal("honki").executes(c -> come(c, false, true)))))
            .then(Commands.literal("phase").then(Commands.argument("n", IntegerArgumentType.integer(1, 4)).executes(c -> {
                Kurai k = c.getSource().getEntity() instanceof ServerPlayer p ? Kurai.of(p) : null;
                if (k == null) return 0;
                k.jump(IntegerArgumentType.getInteger(c, "n"), c.getSource().getPlayer());
                return 1;
            })))
            .then(Commands.literal("cue").then(Commands.argument("n", IntegerArgumentType.integer(0, 99)).executes(c -> {
                Kurai k = c.getSource().getEntity() instanceof ServerPlayer p ? Kurai.of(p) : null;
                if (k == null || k.who.scene() != Yasha.Scene.FIGHT) return 0;
                k.who.shibai().cue(IntegerArgumentType.getInteger(c, "n"));
                return 1;
            })))));
    }

    private static int light(CommandContext<CommandSourceStack> c, int stars) {
        if (!(c.getSource().getEntity() instanceof ServerPlayer p)) return 0;
        YashaRecord.of(p).light(p, stars);
        return 1;
    }

    private static int come(CommandContext<CommandSourceStack> c, boolean full, boolean serious) {
        Hoshi h = Hoshi.of(StringArgumentType.getString(c, "star"));
        if (h == null || !(c.getSource().getEntity() instanceof ServerPlayer p)) return 0;
        Kurai old = Kurai.of(p);
        if (old != null) old.dismiss();
        return Kurai.open(p, h, full, serious) == null ? 0 : 1;
    }
}
