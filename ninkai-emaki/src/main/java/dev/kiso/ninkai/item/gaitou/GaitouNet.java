package dev.kiso.ninkai.item.gaitou;

import dev.kiso.ninkai.net.CoreNet;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** 背の枠の通信 */
public final class GaitouNet {
    /** カーソルの品と入れ替える */ public static final int SWAP = 0;
    /** 持ち物へ戻す */ public static final int STOW = 1;
    /** 創造モードの画面で置いた・取った（創造モードではカーソルの品をサーバーが知らない） */ public static final int CREATIVE = 2;

    /** サーバー → 本人: 背の枠の中身 */
    public record Own(ItemStack stack) implements CustomPacketPayload {
        public static final Type<Own> TYPE = new Type<>(NkId.of("back_slot"));
        static final StreamCodec<RegistryFriendlyByteBuf, Own> CODEC = ItemStack.OPTIONAL_STREAM_CODEC.map(Own::new, Own::stack);

        @Override
        public Type<Own> type() {
            return TYPE;
        }
    }

    /** 本人 → サーバー: 持ち物の画面で背の枠を押した */
    public record Click(int op, ItemStack stack) implements CustomPacketPayload {
        public static final Type<Click> TYPE = new Type<>(NkId.of("back_slot_click"));
        static final StreamCodec<RegistryFriendlyByteBuf, Click> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Click::op,
            ItemStack.validatedStreamCodec(ItemStack.OPTIONAL_STREAM_CODEC), Click::stack, Click::new);

        @Override
        public Type<Click> type() {
            return TYPE;
        }
    }

    private GaitouNet() {}

    static void register(RegisterPayloadHandlersEvent e) {
        PayloadRegistrar r = e.registrar("1");
        r.playToClient(Own.TYPE, Own.CODEC, (m, c) -> c.player().setData(Gaitou.SLOT, m.stack()));
        r.playToServer(Click.TYPE, Click.CODEC, (m, c) -> {
            if (c.player() instanceof ServerPlayer p) click(p, m);
        });
    }

    static void own(ServerPlayer p, ItemStack s) {
        CoreNet.toPlayer(p, new Own(s.copy()));
    }

    private static void click(ServerPlayer p, Click m) {
        if (!p.isAlive() || p.isSpectator()) return;
        p.resetLastActionTime();
        ItemStack in = Gaitou.stack(p);
        switch (m.op()) {
            case SWAP -> {
                if (p.containerMenu != p.inventoryMenu) return;
                ItemStack held = p.containerMenu.getCarried();
                if (!held.isEmpty() && (!held.is(Gaitou.ITEM.get()) || held.getCount() != 1) || held.isEmpty() && in.isEmpty()) {
                    own(p, in);
                    return;
                }
                p.containerMenu.setCarried(in);
                Gaitou.wear(p, held);
                p.containerMenu.broadcastChanges();
            }
            case STOW -> {
                if (in.isEmpty()) return;
                ItemStack out = in.copy();
                if (!p.getInventory().add(out)) {
                    own(p, in);
                    return;
                }
                Gaitou.wear(p, ItemStack.EMPTY);
                p.containerMenu.broadcastChanges();
            }
            case CREATIVE -> {
                if (!p.hasInfiniteMaterials() || !m.stack().isEmpty() && !m.stack().is(Gaitou.ITEM.get())) {
                    own(p, in);
                    return;
                }
                Gaitou.wear(p, m.stack().copyWithCount(1));
            }
            default -> { }
        }
    }
}
