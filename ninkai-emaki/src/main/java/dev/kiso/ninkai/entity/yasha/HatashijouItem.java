package dev.kiso.ninkai.entity.yasha;

import dev.kiso.ninkai.Ninkai;
import java.util.List;
import java.util.function.IntSupplier;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ByIdMap;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 果たし状。七人に一通ずつあり、紙も封も作り方も違う。夜、空の見える所で開くと燃えて、名指された夜叉が来る。夜叉に会う道は、これだけ。
 * 星の書かれていない古い一通は、手にした者がまだ灯していない一番低い星の名を、自分で浮かべる。
 */
public final class HatashijouItem extends Item {
    static final DeferredRegister.DataComponents TYPES = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Ninkai.MOD_ID);
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Hoshi>> STAR = TYPES.registerComponentType("hoshi",
        b -> b.persistent(Hoshi.CODEC).networkSynchronized(ByteBufCodecs.idMapper(ByIdMap.continuous(Hoshi::ordinal, Hoshi.ALL, ByIdMap.OutOfBoundsStrategy.ZERO), Hoshi::ordinal)));
    /** 見ている人の灯した星（クライアントが差し込む） */
    public static IntSupplier viewer = () -> 0;

    HatashijouItem(Properties p) {
        super(p);
    }

    public static ItemStack of(Hoshi h) {
        ItemStack s = YashaItems.HATASHIJOU.toStack();
        s.set(STAR, h);
        return s;
    }

    @Nullable
    public static Hoshi star(ItemStack s) {
        return s.get(STAR);
    }

    /** その人に届くべき星。まだなら一番低い星、全て灯っていれば誰か一人から再び */
    static Hoshi due(ServerPlayer p) {
        Hoshi h = Yakushas.next(YashaRecord.of(p).lit());
        if (h != null) return h;
        List<Yakusha> l = Yakushas.all();
        return l.get(p.getRandom().nextInt(l.size())).star;
    }

    /** 貪狼の果たし状 */
    @Override
    public Component getName(ItemStack stack) {
        Hoshi h = star(stack);
        return h == null ? super.getName(stack) : Component.translatable("item.ninkai.hatashijou.na", h.title());
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
        if (holder instanceof ServerPlayer p && star(stack) == null) stack.set(STAR, due(p));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack s = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer p)) return InteractionResultHolder.consume(s);
        Hoshi h = star(s);
        if (h == null) stackStar(s, h = due(p));
        String no = refuse(p, h);
        if (no != null) {
            p.displayClientMessage(Component.translatable("item.ninkai.hatashijou." + no), true);
            return InteractionResultHolder.fail(s);
        }
        YashaRecord r = YashaRecord.of(p);
        Kurai k = Kurai.open(p, h, !r.seen(h), r.lit(h));
        if (k == null) {
            p.displayClientMessage(Component.translatable("item.ninkai.hatashijou.semai"), true);
            return InteractionResultHolder.fail(s);
        }
        k.paid(p);
        s.consume(1, p);
        return InteractionResultHolder.sidedSuccess(s, false);
    }

    private static void stackStar(ItemStack s, Hoshi h) {
        s.set(STAR, h);
    }

    /** 開けない訳。開けるなら null */
    @Nullable
    private static String refuse(ServerPlayer p, Hoshi h) {
        if (!Yakushas.ready(h)) return "mada";
        if (!Yakushas.open(h, YashaRecord.of(p).lit())) return "muttsu";
        if (Kurai.of(p) != null || Kurai.at(p.level(), p.position(), Kurai.RADIUS * 2) != null) return "tatakai";
        if (!p.level().dimensionType().natural() || !p.level().canSeeSky(p.blockPosition())) return "sora";
        return YashaConfig.night() && !p.isCreative() && !p.level().isNight() ? "yoru" : null;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> out, TooltipFlag flag) {
        Hoshi h = star(stack);
        if (h == null) {
            out.add(Component.translatable("item.ninkai.hatashijou.mumei").withStyle(ChatFormatting.GRAY));
            return;
        }
        Yakusha y = Yakushas.of(h);
        out.add(Component.translatable("item.ninkai.hatashijou.hoshi", h.title(), y == null ? Component.literal("？") : y.title()).withStyle(ChatFormatting.GOLD));
        out.add(Component.translatable("item.ninkai.hatashijou.meyasu", h.level).withStyle(ChatFormatting.GRAY));
        if ((viewer.getAsInt() & h.bit()) != 0) out.add(Component.translatable("item.ninkai.hatashijou.honki").withStyle(ChatFormatting.RED));
        out.add(Component.translatable("item.ninkai.hatashijou.tsukaikata").withStyle(ChatFormatting.DARK_GRAY));
    }
}
