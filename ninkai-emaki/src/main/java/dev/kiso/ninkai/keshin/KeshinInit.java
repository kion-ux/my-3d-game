package dev.kiso.ninkai.keshin;

import com.mojang.brigadier.arguments.StringArgumentType;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.Guard;
import dev.kiso.ninkai.combat.HitEvent;
import dev.kiso.ninkai.core.event.JutsuCastEvent;
import dev.kiso.ninkai.core.event.JutsuStatsEvent;
import dev.kiso.ninkai.item.keshin.OmoteItems;
import java.util.Arrays;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** 化身（docs/KESHIN.md）の登録 */
public final class KeshinInit {
    private KeshinInit() {}

    public static void init(IEventBus modBus, ModContainer container) {
        KeshinState.TYPES.register(modBus);
        OmoteItems.init(modBus);
        modBus.addListener(RegisterPayloadHandlersEvent.class, KeshinNet::register);
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(LevelTickEvent.Post.class, e -> {
            if (e.getLevel() instanceof ServerLevel l) KeshinLogic.tick(l);
        });
        bus.addListener(PlayerTickEvent.Post.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p) KeshinLogic.drift(p);
        });
        bus.addListener(HitEvent.Post.class, e -> {
            LivingEntity by = e.hit.attacker;
            if (by != null && by != e.target && e.result.landed()) KeshinLogic.gain(by, Math.min(7F, 1.3F + 0.22F * e.result.dealt()));
            if (e.result.guard() == Guard.Result.PARRIED) KeshinLogic.gain(e.target, 7F);
        });
        bus.addListener(LivingDamageEvent.Post.class, e -> {
            if (e.getSource().getEntity() != null && e.getSource().getEntity() != e.getEntity() && !e.getEntity().level().isClientSide) KeshinLogic.gain(e.getEntity(), Math.min(4F, 0.7F * e.getNewDamage()));
        });
        bus.addListener(JutsuCastEvent.Post.class, e -> KeshinLogic.casted(e.caster(), e.jutsu()));
        // 顕現の間: 術の消費は半分、化身と同じ系統の術は印が要らない（北辰なら、どの系統も）
        bus.addListener(EventPriority.LOW, JutsuStatsEvent.class, e -> {
            KeshinState s = KeshinState.get(e.caster);
            if (s == null || s.phase != KeshinState.Phase.OUT) return;
            e.cost *= 0.5F;
            e.upkeep *= 0.5F;
            if (s.kind == Keshin.HOKUSHIN || e.jutsu.school() == s.kind.school) e.signless = true;
        });
        bus.addListener(LivingHealEvent.class, e -> {
            if (KeshinState.worn(e.getEntity())) e.setCanceled(true);
        });
        bus.addListener(PlayerEvent.PlayerLoggedOutEvent.class, e -> KeshinLogic.left(e.getEntity()));
        bus.addListener(PlayerEvent.PlayerChangedDimensionEvent.class, e -> KeshinLogic.left(e.getEntity()));
        bus.addListener(RegisterCommandsEvent.class, KeshinInit::commands);
    }

    /** /ninkai keshin full | learn | forget | start 名 | end （権限2） */
    private static void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("ninkai").then(Commands.literal("keshin").requires(s -> s.hasPermission(2))
            .then(Commands.literal("full").executes(c -> run(c.getSource(), p -> KeshinLogic.set(p, 100))))
            .then(Commands.literal("ki").then(Commands.argument("value", com.mojang.brigadier.arguments.FloatArgumentType.floatArg(0, 100))
                .executes(c -> run(c.getSource(), p -> KeshinLogic.set(p, com.mojang.brigadier.arguments.FloatArgumentType.getFloat(c, "value"))))))
            .then(Commands.literal("learn").executes(c -> run(c.getSource(), p -> {
                for (Keshin k : Keshin.values()) KeshinLogic.learn(p, k);
            })))
            .then(Commands.literal("forget").executes(c -> run(c.getSource(), KeshinLogic::forget)))
            .then(Commands.literal("end").executes(c -> run(c.getSource(), KeshinLogic::finish)))
            .then(Commands.literal("start").then(Commands.argument("name", StringArgumentType.word())
                .suggests((c, b) -> SharedSuggestionProvider.suggest(Arrays.stream(Keshin.values()).map(k -> k.id), b))
                .executes(c -> run(c.getSource(), p -> {
                    Keshin k = Keshin.byId(StringArgumentType.getString(c, "name"));
                    if (k != null) KeshinLogic.begin(p, k, KeshinLogic.OPEN_FULL);
                }))))));
    }

    private static int run(CommandSourceStack s, java.util.function.Consumer<ServerPlayer> body) {
        if (!(s.getEntity() instanceof ServerPlayer p)) return 0;
        body.accept(p);
        return 1;
    }
}
