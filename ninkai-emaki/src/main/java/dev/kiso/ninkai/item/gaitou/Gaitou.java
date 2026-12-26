package dev.kiso.ninkai.item.gaitou;

import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.item.NkItems;
import dev.kiso.ninkai.item.NkTabs;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.GameRules;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * 背の枠と、そこに入る宵闇の外套（docs/MOTION.md 3-4）。防具の胴とは別の枠なので、鎧の上から羽織れる。
 * 品そのものは本人にだけ送り、周りの人へは見た目（染めと縁の光の色）だけを {@link NinjaStatus#cloak} に詰めて配る。
 */
public final class Gaitou {
    private static final DeferredRegister<AttachmentType<?>> TYPES = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Ninkai.MOD_ID);
    /** 背の枠。死ぬと落とす。keepInventory なら残る */
    static final Supplier<AttachmentType<ItemStack>> SLOT = TYPES.register("back_slot",
        () -> AttachmentType.builder(() -> ItemStack.EMPTY).serialize(ItemStack.OPTIONAL_CODEC, s -> !s.isEmpty()).copyOnDeath().build());

    public static final DeferredItem<GaitouItem> ITEM = NkItems.ITEMS.registerItem("yoiyami_no_gaitou", GaitouItem::new,
        new Item.Properties().stacksTo(1).rarity(Rarity.RARE));

    /** 外套のほかに、背の枠へ入る物の印（属性の羽織など）。見た目と働きはその物の側が持つ */
    public interface BackWear {}

    private Gaitou() {}

    /** 背の枠へ入れられるか */
    public static boolean fits(ItemStack s) {
        return s.is(ITEM.get()) || s.getItem() instanceof BackWear;
    }

    public static void init(IEventBus modBus) {
        TYPES.register(modBus);
        modBus.addListener(GaitouNet::register);
        for (GaitouColor c : GaitouColor.values()) NkTabs.WEAR.add(() -> ITEM.get().dyed(c));
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, Gaitou::tick);
        // 墓や回収の MOD が拾えるよう、早めに足す
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, LivingDropsEvent.class, Gaitou::drops);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, e -> send(e.getEntity()));
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerRespawnEvent.class, e -> send(e.getEntity()));
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerChangedDimensionEvent.class, e -> send(e.getEntity()));
    }

    // ------------------------------------------------------------ 読む

    /** 背の枠の中身。サーバーと、本人のクライアントだけが正しい値を持つ */
    public static ItemStack stack(Player p) {
        return p.getData(SLOT);
    }

    /** 外套を羽織っているか。誰に対しても、どちらの側からも聞ける */
    public static boolean worn(Entity e) {
        return e instanceof Player p && (p.level().isClientSide ? NinjaStatus.of(p).cloak != 0 : p.getData(SLOT).is(ITEM.get()));
    }

    public static GaitouColor color(Entity e) {
        return GaitouColor.at((NinjaStatus.of(e).cloak & 15) - 1);
    }

    /** 縁の光の系統。得意が無ければ null */
    @Nullable
    public static School glow(Entity e) {
        int i = (NinjaStatus.of(e).cloak >> 4) - 1;
        return i < 0 || i >= School.values().length ? null : School.values()[i];
    }

    // ------------------------------------------------------------ 書く（サーバー）

    /** 背の枠へ入れる。空なら脱ぐ。前の中身は呼ぶ側が先に受け取っておく */
    public static void wear(ServerPlayer p, ItemStack stack) {
        boolean had = !p.getData(SLOT).isEmpty();
        p.setData(SLOT, stack);
        if (had || !stack.isEmpty()) NkSounds.play(p.level(), p.position().add(0, 1.2, 0), stack.isEmpty() ? "item.gaitou_off" : "item.gaitou_wear", 0.8F, 1F, 0.05F);
        publish(p);
        send(p);
    }

    /** 本人のクライアントの先読み。サーバーから届く {@link GaitouNet.Own} で必ず正される */
    public static void mirror(Player p, ItemStack stack) {
        if (p.level().isClientSide) p.setData(SLOT, stack);
    }

    private static void send(Player who) {
        if (!(who instanceof ServerPlayer p)) return;
        publish(p);
        GaitouNet.own(p, p.getData(SLOT));
    }

    private static int look(ServerPlayer p) {
        ItemStack s = p.getData(SLOT);
        if (!s.is(ITEM.get()) || p.isSpectator()) return 0;
        School a = NinjaData.of(p).affinity;
        return 1 + GaitouItem.color(s).ordinal() | (a == null ? 0 : a.ordinal() + 1) << 4;
    }

    private static void publish(ServerPlayer p) {
        NinjaStatus st = NinjaStatus.of(p);
        int now = look(p);
        if (st.cloak == now) return;
        st.cloak = now;
        NinjaLogic.syncStatus(p);
    }

    private static void tick(PlayerTickEvent.Post e) {
        if (e.getEntity() instanceof ServerPlayer p && (p.tickCount + p.getId()) % 10 == 0) publish(p); // 得意系統や観戦の変化を拾う
    }

    private static void drops(LivingDropsEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.isSpectator() || p.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) return;
        ItemStack s = p.getData(SLOT);
        if (s.isEmpty()) return;
        p.setData(SLOT, ItemStack.EMPTY);
        ItemEntity it = new ItemEntity(p.level(), p.getX(), p.getEyeY() - 0.3, p.getZ(), s);
        it.setPickUpDelay(40);
        e.getDrops().add(it);
        publish(p);
    }
}
