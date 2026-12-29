package dev.kiso.ninkai.entity.yasha;

import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.core.event.JutsuCastEvent;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import dev.kiso.ninkai.entity.EntityInit;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 七忍夜叉（docs/YASHA.md）の登録 */
public final class YashaInit {
    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, Ninkai.MOD_ID);
    public static final DeferredHolder<EntityType<?>, EntityType<Yasha>> YASHA = TYPES.register("yasha", () -> EntityType.Builder.<Yasha>of(Yasha::new, MobCategory.MISC)
        .sized(0.6F, 1.95F).eyeHeight(1.75F).clientTrackingRange(12).updateInterval(1).noSave().noSummon().fireImmune().build("yasha"));

    private static final java.util.Map<DeferredHolder<EntityType<?>, ? extends EntityType<? extends net.minecraft.world.entity.LivingEntity>>, java.util.function.Supplier<net.minecraft.world.entity.ai.attributes.AttributeSupplier.Builder>> PROPS = new java.util.LinkedHashMap<>();

    private YashaInit() {}

    /** 夜叉が持ち込む大道具（叩ける鐘など）の登録。道具のクラスの静的な欄から呼び、{@link #init} でそのクラスを起こす */
    public static <T extends net.minecraft.world.entity.LivingEntity> DeferredHolder<EntityType<?>, EntityType<T>> prop(String id, java.util.function.Supplier<EntityType<T>> type, java.util.function.Supplier<net.minecraft.world.entity.ai.attributes.AttributeSupplier.Builder> attributes) {
        DeferredHolder<EntityType<?>, EntityType<T>> h = TYPES.register(id, type);
        PROPS.put(h, attributes);
        return h;
    }

    public static void init(IEventBus modBus, ModContainer container) {
        dev.kiso.ninkai.entity.yasha.daishou.Tsurigane.init();
        dev.kiso.ninkai.entity.yasha.kurine.Kugutsu.init();
        dev.kiso.ninkai.entity.yasha.tamao.Tama.init();
        dev.kiso.ninkai.entity.yasha.tamao.Itomaki.init();
        TYPES.register(modBus);
        YashaRecord.TYPES.register(modBus);
        HatashijouItem.TYPES.register(modBus);
        YashaItems.init();
        container.registerConfig(ModConfig.Type.COMMON, YashaConfig.SPEC, "ninkai/yasha-common.toml");
        modBus.addListener(EntityAttributeCreationEvent.class, e -> {
            e.put(YASHA.get(), Yasha.attributes().build());
            PROPS.forEach((h, a) -> e.put(h.get(), a.get().build()));
        });
        modBus.addListener(RegisterPayloadHandlersEvent.class, YashaNet::register);
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(RegisterCommandsEvent.class, YashaCommands::register);
        bus.addListener(LivingIncomingDamageEvent.class, e -> {
            if (!(e.getEntity() instanceof ServerPlayer p) || e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
            Kurai k = Kurai.of(p);
            if (k == null) return;
            if (k.guards(p) || k.who.shibai() != null && k.who.shibai().hides(p)) e.setCanceled(true);
            else if (k.who.sparring() && e.getSource().getEntity() != null && Allies.root(e.getSource().getEntity()) == k.who) e.setAmount(Math.min(e.getAmount(), Math.max(0, p.getHealth() - 1)));
        });
        // 星の記録。戻ってきた者には、決着の付いていない果たし状を返す
        bus.addListener(PlayerEvent.PlayerLoggedInEvent.class, e -> back(e.getEntity()));
        bus.addListener(PlayerEvent.PlayerRespawnEvent.class, e -> back(e.getEntity()));
        bus.addListener(PlayerEvent.PlayerChangedDimensionEvent.class, e -> back(e.getEntity()));
        bus.addListener(EventPriority.LOWEST, LivingDeathEvent.class, e -> {
            Kurai k = e.getEntity() instanceof ServerPlayer p ? Kurai.of(p) : null;
            if (k != null) k.fell(e.getEntity().getUUID());
        });
        bus.addListener(LivingDropsEvent.class, YashaInit::captain);
        // 果たし合いの間、ほかの魔物は近づかない
        bus.addListener(LivingChangeTargetEvent.class, e -> {
            if (e.getEntity() instanceof Enemy && e.getNewAboutToBeSetTarget() instanceof ServerPlayer p && Kurai.of(p) != null) e.setCanceled(true);
        });
        bus.addListener(FinalizeSpawnEvent.class, e -> {
            if (e.getSpawnType() == MobSpawnType.NATURAL && e.getEntity() instanceof Enemy && Kurai.at(e.getEntity().level(), e.getEntity().position(), Kurai.RADIUS + 16) != null) e.setSpawnCancelled(true);
        });
        bus.addListener(LivingHealEvent.class, e -> {
            if (!(e.getEntity() instanceof ServerPlayer p) || e.getAmount() < 1.9F) return;
            Kurai k = Kurai.of(p);
            if (k != null && k.who.scene() == Yasha.Scene.FIGHT) k.who.shibai().healed(p, e.getAmount());
        });
        bus.addListener(dev.kiso.ninkai.combat.HitEvent.Post.class, e -> {
            if (!(e.target instanceof ServerPlayer p) || !(e.hit.attacker instanceof Yasha y) || y.shibai() == null || y.scene() != Yasha.Scene.FIGHT) return;
            y.shibai().answered(p, e.hit, e.result);
        });
        bus.addListener(JutsuCastEvent.Post.class, e -> {
            if (!(e.caster() instanceof ServerPlayer p)) return;
            Kurai k = Kurai.of(p);
            if (k != null && k.who.scene() == Yasha.Scene.FIGHT) k.who.shibai().cast(p, e.jutsu());
        });
    }

    private static void back(Player who) {
        if (!(who instanceof ServerPlayer p)) return;
        YashaNet.stars(p);
        YashaRecord.of(p).giveBack(p);
    }

    /** 敵の頭が、果たし状を懐に入れている。忍レベルが届いた者の、初めの一通は必ず */
    private static void captain(LivingDropsEvent e) {
        EntityType<?> t = e.getEntity().getType();
        if (t != EntityInit.KOKUJOU_KUMIGASHIRA.get() && t != EntityInit.KIKOKU_TAISHOU.get()) return;
        if (!(e.getSource().getEntity() != null && Allies.root(e.getSource().getEntity()) instanceof ServerPlayer p)) return;
        YashaRecord r = YashaRecord.of(p);
        boolean first = !r.called() && Yasha.levelOf(p) >= Hoshi.DONROU.level;
        if (!first && p.getRandom().nextFloat() >= YashaConfig.letter()) return;
        if (first) r.call();
        e.getDrops().add(new ItemEntity(e.getEntity().level(), e.getEntity().getX(), e.getEntity().getY() + 0.4, e.getEntity().getZ(), HatashijouItem.of(HatashijouItem.due(p))));
    }
}
