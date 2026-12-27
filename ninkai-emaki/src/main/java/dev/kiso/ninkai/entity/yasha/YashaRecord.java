package dev.kiso.ninkai.entity.yasha;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.kiso.ninkai.Ninkai;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** 人ごとの、七つ星の記録。死んでも残る。変える時は必ずここの関数を通す（クライアントへも届く） */
public final class YashaRecord {
    static final DeferredRegister<AttachmentType<?>> TYPES = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Ninkai.MOD_ID);
    private static final Codec<YashaRecord> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.INT.optionalFieldOf("lit", 0).forGetter(r -> r.lit), Codec.INT.optionalFieldOf("seen", 0).forGetter(r -> r.seen),
        Codec.INT.optionalFieldOf("lent", 0).forGetter(r -> r.lent), Codec.BOOL.optionalFieldOf("called", false).forGetter(r -> r.called)).apply(i, YashaRecord::new));
    private static final Supplier<AttachmentType<YashaRecord>> TYPE = TYPES.register("yasha", () -> AttachmentType.builder(() -> new YashaRecord(0, 0, 0, false)).serialize(CODEC).copyOnDeath().build());

    /** 灯した星・長い登場を見た星（{@link Hoshi#bit} の和） */
    private int lit, seen;
    /** 燃やしたまま決着の付いていない果たし状。0=無し、それ以外は星の番号+1 */
    private int lent;
    /** 初めの一通をもう受け取ったか */
    private boolean called;

    private YashaRecord(int lit, int seen, int lent, boolean called) {
        this.lit = lit;
        this.seen = seen;
        this.lent = lent;
        this.called = called;
    }

    public static YashaRecord of(ServerPlayer p) {
        return p.getData(TYPE);
    }

    public int lit() {
        return lit;
    }

    public boolean lit(Hoshi h) {
        return (lit & h.bit()) != 0;
    }

    public boolean seen(Hoshi h) {
        return (seen & h.bit()) != 0;
    }

    public boolean called() {
        return called;
    }

    void call() {
        called = true;
    }

    void see(Hoshi h) {
        seen |= h.bit();
    }

    /** 果たし状を燃やした。勝つまでは借りになる */
    void lend(Hoshi h) {
        lent = h.ordinal() + 1;
    }

    void settle() {
        lent = 0;
    }

    /** 借りたままの果たし状を返す。戦いの途中で世界から離れた時にも、次に来た時に手元へ戻る */
    void giveBack(ServerPlayer p) {
        if (lent == 0 || !p.isAlive() || Kurai.of(p) != null) return;
        Hoshi h = Hoshi.at(lent - 1);
        lent = 0;
        p.getInventory().placeItemBackInInventory(HatashijouItem.of(h));
    }

    void light(ServerPlayer p, int stars) {
        lit = stars & Hoshi.FULL;
        YashaNet.stars(p);
    }
}
