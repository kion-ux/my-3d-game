package dev.kiso.ninkai.jutsu.pack.teiban;

import com.mojang.datafixers.util.Pair;
import dev.kiso.ninkai.net.CoreNet;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * 変化で借りている姿。背丈・当たり・目の高さは、両サイドでこの姿の物になる。
 * 保存はしない。入り直せば元の姿に戻っている。
 */
public final class Sugata {
    public enum Shurui { IKIMONO, BLOCK, KAMA }

    /**
     * @param type 生き物の種類（IKIMONO の時だけ） @param data 毛色・衣など、その一匹の見た目 @param gear 着けている物
     * @param block 置き物の姿（BLOCK の時だけ） @param w 幅 @param h 高さ @param eye 目の高さ
     */
    public record Katachi(Shurui shurui, @Nullable EntityType<?> type, List<SynchedEntityData.DataValue<?>> data, List<Pair<EquipmentSlot, ItemStack>> gear, BlockState block, float w, float h, float eye) {
        static final StreamCodec<RegistryFriendlyByteBuf, Katachi> CODEC = StreamCodec.of((b, k) -> k.write(b), Katachi::read);

        static Katachi ikimono(LivingEntity e) {
            var data = e.getEntityData().getNonDefaultValues();
            List<Pair<EquipmentSlot, ItemStack>> gear = new ArrayList<>();
            for (EquipmentSlot s : EquipmentSlot.values()) if (!e.getItemBySlot(s).isEmpty()) gear.add(Pair.of(s, e.getItemBySlot(s).copy()));
            EntityDimensions d = e.getDimensions(e.getPose());
            return new Katachi(Shurui.IKIMONO, e.getType(), data == null ? List.of() : data, gear, Blocks.AIR.defaultBlockState(), d.width(), d.height(), d.eyeHeight());
        }

        static Katachi block(BlockState s, float w, float h) {
            return new Katachi(Shurui.BLOCK, null, List.of(), List.of(), s, w, h, h * 0.82F);
        }

        static Katachi kama() {
            return new Katachi(Shurui.KAMA, null, List.of(), List.of(), Blocks.AIR.defaultBlockState(), 0.80F, 0.82F, 0.66F);
        }

        private void write(RegistryFriendlyByteBuf b) {
            b.writeEnum(shurui);
            b.writeFloat(w).writeFloat(h).writeFloat(eye);
            if (shurui == Shurui.BLOCK) b.writeVarInt(Block.getId(block));
            if (shurui != Shurui.IKIMONO) return;
            ByteBufCodecs.registry(Registries.ENTITY_TYPE).encode(b, type);
            for (SynchedEntityData.DataValue<?> v : data) v.write(b);
            b.writeByte(255);
            b.writeVarInt(gear.size());
            for (var g : gear) {
                b.writeEnum(g.getFirst());
                ItemStack.OPTIONAL_STREAM_CODEC.encode(b, g.getSecond());
            }
        }

        private static Katachi read(RegistryFriendlyByteBuf b) {
            Shurui s = b.readEnum(Shurui.class);
            float w = b.readFloat(), h = b.readFloat(), eye = b.readFloat();
            BlockState block = s == Shurui.BLOCK ? Block.stateById(b.readVarInt()) : Blocks.AIR.defaultBlockState();
            if (s != Shurui.IKIMONO) return new Katachi(s, null, List.of(), List.of(), block, w, h, eye);
            EntityType<?> type = ByteBufCodecs.registry(Registries.ENTITY_TYPE).decode(b);
            List<SynchedEntityData.DataValue<?>> data = new ArrayList<>();
            for (int i = b.readUnsignedByte(); i != 255; i = b.readUnsignedByte()) data.add(SynchedEntityData.DataValue.read(b, i));
            List<Pair<EquipmentSlot, ItemStack>> gear = new ArrayList<>();
            for (int n = b.readVarInt(); n > 0; n--) gear.add(Pair.of(b.readEnum(EquipmentSlot.class), ItemStack.OPTIONAL_STREAM_CODEC.decode(b)));
            return new Katachi(s, type, data, gear, block, w, h, eye);
        }
    }

    /** @param ima いま変わった所か（後から近づいた人には煙を見せない） */
    public record Shirase(int id, @Nullable Katachi katachi, boolean ima) implements CustomPacketPayload {
        public static final Type<Shirase> TYPE = new Type<>(NkId.of("henge_sugata"));
        static final StreamCodec<RegistryFriendlyByteBuf, Shirase> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.id);
            b.writeBoolean(p.ima);
            b.writeBoolean(p.katachi != null);
            if (p.katachi != null) Katachi.CODEC.encode(b, p.katachi);
        }, b -> {
            int id = b.readVarInt();
            boolean ima = b.readBoolean();
            return new Shirase(id, b.readBoolean() ? Katachi.CODEC.decode(b) : null, ima);
        });

        @Override
        public Type<Shirase> type() {
            return TYPE;
        }
    }

    private static final Supplier<AttachmentType<Sugata>> FUDA = Teiban.FUDA.register("henge_sugata", () -> AttachmentType.builder(Sugata::new).build());

    @Nullable private Katachi katachi;

    private Sugata() {}

    static void init(IEventBus bus) {
        bus.addListener(RegisterPayloadHandlersEvent.class, e -> e.registrar("1").playToClient(Shirase.TYPE, Shirase.CODEC, (p, c) -> c.enqueueWork(() -> dev.kiso.ninkai.client.jutsu.teiban.HengeFx.shirase(p))));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, EntityEvent.Size.class, e -> {
            Katachi k = of(e.getEntity());
            if (k != null) e.setNewSize(EntityDimensions.scalable(k.w, k.h).withEyeHeight(k.eye));
        });
        NeoForge.EVENT_BUS.addListener(PlayerEvent.StartTracking.class, e -> {
            Katachi k = of(e.getTarget());
            if (k != null && e.getEntity() instanceof ServerPlayer p) CoreNet.toPlayer(p, new Shirase(e.getTarget().getId(), k, false));
        });
    }

    /** いまの姿。化けていなければ null（両サイド） */
    @Nullable
    public static Katachi of(Entity e) {
        return e.hasData(FUDA) ? e.getData(FUDA).katachi : null;
    }

    /** 姿を替える。サーバーで呼べば、見えている全員に届く */
    public static void set(Entity e, @Nullable Katachi k) {
        if (k == null) e.removeData(FUDA);
        else e.getData(FUDA).katachi = k;
        e.refreshDimensions();
        if (!e.level().isClientSide) CoreNet.toTrackingAndSelf(e, new Shirase(e.getId(), k, true));
    }
}
