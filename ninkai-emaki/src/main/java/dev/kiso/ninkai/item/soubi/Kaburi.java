package dev.kiso.ninkai.item.soubi;

import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import java.util.function.Supplier;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** 面の枠。頭の防具とは別に、面や笠をひとつ着けられる。中身は周りの人にも配られる（NeoForge の付け札の同期に任せる） */
public final class Kaburi {
    /** カーソルの品と入れ替える */ public static final int SWAP = 0;
    /** 持ち物へ戻す */ public static final int STOW = 1;
    /** 創造モードの画面で置いた・取った */ public static final int CREATIVE = 2;
    /** 着けたまま、面を上げ下げする */ public static final int FLIP = 3;

    private static final DeferredRegister<AttachmentType<?>> TYPES = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Ninkai.MOD_ID);
    /** 死ぬと落とす。keepInventory なら残る */
    private static final Supplier<AttachmentType<ItemStack>> SLOT = TYPES.register("kaburi_slot",
        () -> AttachmentType.builder(() -> ItemStack.EMPTY).serialize(ItemStack.OPTIONAL_CODEC, s -> !s.isEmpty()).sync(ItemStack.OPTIONAL_STREAM_CODEC).copyOnDeath().build());

    /** 本人 → サーバー */
    public record Click(int op, ItemStack stack) implements CustomPacketPayload {
        public static final Type<Click> TYPE = new Type<>(NkId.of("kaburi_click"));
        static final StreamCodec<RegistryFriendlyByteBuf, Click> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Click::op,
            ItemStack.validatedStreamCodec(ItemStack.OPTIONAL_STREAM_CODEC), Click::stack, Click::new);

        @Override
        public Type<Click> type() {
            return TYPE;
        }
    }

    private Kaburi() {}

    static void init(IEventBus modBus) {
        TYPES.register(modBus);
        modBus.addListener(RegisterPayloadHandlersEvent.class, e -> e.registrar("1").playToServer(Click.TYPE, Click.CODEC, (m, c) -> {
            if (c.player() instanceof ServerPlayer p) click(p, m);
        }));
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, LivingDropsEvent.class, Kaburi::drops);
    }

    public static boolean fits(ItemStack s) {
        return s.getItem() instanceof KaburiItem;
    }

    /** 面の枠の中身 */
    public static ItemStack slot(Player p) {
        return p.getData(SLOT);
    }

    /** 着けている面か笠。枠が先、無ければ頭の防具の枠。どちらの側からも、誰に対しても聞ける */
    public static ItemStack worn(LivingEntity e) {
        if (e instanceof Player p) {
            ItemStack s = p.getData(SLOT);
            if (!s.isEmpty()) return s;
        }
        ItemStack h = e.getItemBySlot(EquipmentSlot.HEAD);
        return fits(h) ? h : ItemStack.EMPTY;
    }

    /** その面を着けているか（枠と頭のどちらでも） */
    public static boolean wearing(LivingEntity e, Supplier<? extends net.minecraft.world.item.Item> item) {
        return e instanceof Player p && p.getData(SLOT).is(item.get()) || e.getItemBySlot(EquipmentSlot.HEAD).is(item.get());
    }

    /** 枠へ入れる。空なら外す。前の中身は呼ぶ側が先に受け取っておく */
    public static void wear(ServerPlayer p, ItemStack stack) {
        ItemStack before = p.getData(SLOT);
        p.setData(SLOT, stack);
        ItemStack heard = stack.isEmpty() ? before : stack;
        if (heard.getItem() instanceof KaburiItem k) NkSounds.play(p.level(), p.getEyePosition(), k.sound(), 0.7F, stack.isEmpty() ? 0.88F : 1F, 0.05F);
        KaburiEffects.changed(p);
    }

    /** 本人のクライアントの先読み。サーバーからの同期で必ず正される */
    public static void mirror(Player p, ItemStack stack) {
        if (p.level().isClientSide) p.setData(SLOT, stack);
    }

    private static void click(ServerPlayer p, Click m) {
        if (!p.isAlive() || p.isSpectator()) return;
        p.resetLastActionTime();
        ItemStack in = p.getData(SLOT);
        switch (m.op()) {
            case SWAP -> {
                ItemStack held = p.containerMenu.getCarried();
                if (p.containerMenu != p.inventoryMenu || !held.isEmpty() && (!fits(held) || held.getCount() != 1) || held.isEmpty() && in.isEmpty()) {
                    p.syncData(SLOT);
                    return;
                }
                p.containerMenu.setCarried(in);
                wear(p, held);
                p.containerMenu.broadcastChanges();
            }
            case STOW -> {
                if (in.isEmpty() || !p.getInventory().add(in.copy())) {
                    p.syncData(SLOT);
                    return;
                }
                wear(p, ItemStack.EMPTY);
                p.containerMenu.broadcastChanges();
            }
            case CREATIVE -> {
                if (!p.hasInfiniteMaterials() || !m.stack().isEmpty() && !fits(m.stack())) {
                    p.syncData(SLOT);
                    return;
                }
                wear(p, m.stack().copyWithCount(1));
            }
            case FLIP -> {
                ItemStack s = in.copy(), h = p.getItemBySlot(EquipmentSlot.HEAD);
                if (KaburiItem.flip(s)) p.setData(SLOT, s);
                else if (!KaburiItem.flip(h)) return;
                NkSounds.play(p.level(), p.getEyePosition(), "soubi.men_ageru", 0.6F, 1F, 0.06F);
            }
            default -> { }
        }
    }

    private static void drops(LivingDropsEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.isSpectator() || p.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) return;
        ItemStack s = p.getData(SLOT);
        if (s.isEmpty()) return;
        p.setData(SLOT, ItemStack.EMPTY);
        ItemEntity it = new ItemEntity(p.level(), p.getX(), p.getEyeY() - 0.3, p.getZ(), s);
        it.setPickUpDelay(40);
        e.getDrops().add(it);
    }
}
