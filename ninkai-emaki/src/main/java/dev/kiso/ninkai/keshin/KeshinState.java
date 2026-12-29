package dev.kiso.ninkai.keshin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.kiso.ninkai.Ninkai;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.attachment.AttachmentSyncHandler;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** 化身の状態。サーバーが決め、見えている人みんなへ配る。時刻はすべて世界の時計（gameTime） */
public final class KeshinState {
    static final DeferredRegister<AttachmentType<?>> TYPES = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Ninkai.MOD_ID);
    public static final float FULL = 100F;

    public enum Phase {
        NONE,
        /** 面を着け、衣が集まる */
        OPEN,
        /** 顕現 */
        OUT,
        /** 舞納め */
        MAI
    }

    private static final AttachmentSyncHandler<KeshinState> SYNC = new AttachmentSyncHandler<>() {
        @Override
        public void write(RegistryFriendlyByteBuf buf, KeshinState s, boolean initial) {
            buf.writeByte((int) s.ki);
            buf.writeVarInt(s.known);
            buf.writeVarLong(Math.max(0, s.breathUntil));
            buf.writeByte(s.phase.ordinal());
            if (s.phase == Phase.NONE) return;
            buf.writeByte(s.kind.ordinal());
            buf.writeVarLong(s.since);
            buf.writeVarLong(s.until);
            buf.writeVarInt(s.openTicks);
            buf.writeByte(s.act.ordinal());
            buf.writeVarLong(Math.max(0, s.actAt));
            buf.writeFloat(s.actYaw);
            buf.writeVarInt(s.target + 1);
        }

        @Override
        public KeshinState read(IAttachmentHolder holder, RegistryFriendlyByteBuf buf, @Nullable KeshinState old) {
            KeshinState s = old != null ? old : new KeshinState();
            s.ki = buf.readByte();
            s.known = buf.readVarInt();
            s.breathUntil = buf.readVarLong();
            s.phase = Phase.values()[buf.readByte()];
            if (s.phase == Phase.NONE) return s;
            s.kind = Keshin.at(buf.readByte());
            s.since = buf.readVarLong();
            s.until = buf.readVarLong();
            s.openTicks = buf.readVarInt();
            s.act = Furi.at(buf.readByte());
            s.actAt = buf.readVarLong();
            s.actYaw = buf.readFloat();
            s.target = buf.readVarInt() - 1;
            return s;
        }
    };

    private static final Codec<KeshinState> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.INT.optionalFieldOf("known", 0).forGetter(s -> s.known),
        Codec.FLOAT.optionalFieldOf("ki", 0F).forGetter(s -> s.ki)).apply(i, KeshinState::new));

    public static final Supplier<AttachmentType<KeshinState>> TYPE = TYPES.register("keshin",
        () -> AttachmentType.builder(() -> new KeshinState()).serialize(CODEC, s -> s.known != 0 || s.ki > 0).copyOnDeath().sync(SYNC).build());

    // ---- 配られる
    float ki;
    int known;
    /** 舞納めのあと、息が切れている */
    long breathUntil;
    Phase phase = Phase.NONE;
    Keshin kind = Keshin.HIOUGI;
    long since, until;
    int openTicks;
    Furi act = Furi.NONE;
    long actAt;
    float actYaw;
    int target = -1;

    // ---- サーバーだけ
    /** 見せるだけの化身（{@link KeshinLogic#show}）。傷も時の尽きも無い */
    boolean show;
    long calmFrom, wishUntil, sentAt;
    /** 当たりを出し終えた振りの始まり。1回の振りで1度だけ当てる */
    long struck = -1;
    float sentKi;
    boolean dashing;
    /** 舞納めの大技が決まる場所 */
    @Nullable net.minecraft.world.phys.Vec3 finale;

    KeshinState() {}

    private KeshinState(int known, float ki) {
        this.known = known;
        this.ki = ki;
    }

    public static KeshinState of(Entity e) {
        return e.getData(TYPE);
    }

    @Nullable
    public static KeshinState get(Entity e) {
        return e.getExistingDataOrNull(TYPE);
    }

    // ------------------------------------------------------------ 読む（両サイド）

    /** 化身をまとっているか（着けている間と舞納めも含む） */
    public static boolean worn(@Nullable Entity e) {
        KeshinState s = e == null ? null : get(e);
        return s != null && s.phase != Phase.NONE;
    }

    /** 化身を思うままに動かせる間か */
    public static boolean out(@Nullable Entity e) {
        KeshinState s = e == null ? null : get(e);
        return s != null && s.phase == Phase.OUT;
    }

    /** 舞納めのあと、肩で息をしている間か */
    public static boolean breathless(Entity e) {
        KeshinState s = get(e);
        return s != null && s.phase == Phase.NONE && e.level().getGameTime() < s.breathUntil;
    }

    public Phase phase() {
        return phase;
    }

    public Keshin kind() {
        return kind;
    }

    public long since() {
        return since;
    }

    public long until() {
        return until;
    }

    public int openTicks() {
        return openTicks;
    }

    public Furi act() {
        return act;
    }

    public long actAt() {
        return actAt;
    }

    public float actYaw() {
        return actYaw;
    }

    public int target() {
        return target;
    }

    /** 0..1 */
    public float ki() {
        return ki / FULL;
    }

    public boolean full() {
        return ki >= FULL;
    }

    public boolean knows(Keshin k) {
        return (known & k.bit()) != 0;
    }

    public boolean knowsAny() {
        return known != 0;
    }

    public long breathUntil() {
        return breathUntil;
    }
}
