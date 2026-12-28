package dev.kiso.ninkai.combat;

import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.util.NkId;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import java.util.List;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.attachment.AttachmentSyncHandler;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * 1体ごとの戦闘状態。状態異常の有無・凍えの段階・受けの構えは周囲のクライアントへ同期されるので、
 * 描画側は {@link #get} で読むだけでよい（例: {@code CombatState.has(entity, NkEffects.FROZEN)}）。
 * 何も起きていない実体には作られない。
 */
public final class CombatState {
    static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Ninkai.MOD_ID);

    private static final AttachmentSyncHandler<CombatState> SYNC = new AttachmentSyncHandler<>() {
        @Override
        public void write(RegistryFriendlyByteBuf buf, CombatState s, boolean initial) {
            buf.writeVarInt(s.effects);
            buf.writeByte(s.chill);
            buf.writeBoolean(s.guarding);
            buf.writeByte(s.chi);
            buf.writeByte(s.kamae);
        }

        @Override
        public CombatState read(IAttachmentHolder holder, RegistryFriendlyByteBuf buf, @Nullable CombatState old) {
            CombatState s = old != null ? old : new CombatState();
            s.effects = buf.readVarInt();
            s.chill = buf.readByte();
            s.guarding = buf.readBoolean();
            s.chi = buf.readByte();
            s.kamae = buf.readByte();
            return s;
        }
    };
    public static final Supplier<AttachmentType<CombatState>> TYPE =
        ATTACHMENTS.register("combat_state", () -> AttachmentType.builder(CombatState::new).sync(SYNC).build());

    // ---- 同期される
    /** {@link NkEffects#bit} の論理和 */
    int effects;
    /** 凍えの段階 0..4 */
    int chill;
    /** 受けの構え中（この間 "guard" アニメ） */
    boolean guarding;
    /** 拳に灯る気。0=なし 1=無系統 2+=School の番号+2 */
    byte chi;
    /** 刀の構え（{@link dev.kiso.ninkai.combat.melee.Kamae} の番号） */
    byte kamae;

    // ---- 両サイド（クライアントは演出用パケットで受け取る）
    /** この時刻まで動きが止まる（ヒットストップ） */
    public long hitstopUntil;
    /** この時刻まで仰け反って動けない（軽い怯み） */
    public long hitstunUntil;

    // ---- クライアントのみ
    /** 止まっている間の姿勢の時計。止まっていなければ NaN */
    public float frozenBob = Float.NaN;
    /** 凍結した時の tickCount（氷の育ち具合） */
    public int frozenSince = -1;

    // ---- サーバーのみ
    /** ヒットストップが明けた瞬間に与える速度 */
    @Nullable Vec3 pendingVelocity;
    @Nullable Object2LongOpenHashMap<String> rehit;
    @Nullable List<Defense.Entry> defenses;
    public final float[] ccCount = new float[3];
    public final long[] ccLast = new long[3];
    public final long[] ccSince = new long[3];
    int guardSince, guardReleased = -100;
    /** 弾きの受付の長さ（{@link #guardSince} から） */
    int guardWindow;
    /** 動作が終わりしだい構える */
    boolean guardWish;
    /** 押したまま斬ったので、また構え直す所 */
    boolean guardAgain;
    /** いま流している受けの姿 */
    String guardClip = "guard";
    long lastHitFx;
    /** この時刻までに打てば、受けた直後の返しになる */
    public long riposteUntil;
    /** 何の術で拘束されているか（木遁の蔓は火で燃え落ちる） */
    @Nullable dev.kiso.ninkai.jutsu.School boundBy;
    /** 恐慌・幻惑の相手（ID） */
    public int mindSource = -1;

    /** 無ければ作る（サーバー側で状態を書き込む時だけ使う） */
    public static CombatState of(Entity e) {
        return e.getData(TYPE);
    }

    /** 無ければ null。読むだけならこちら */
    @Nullable
    public static CombatState get(Entity e) {
        return e.getExistingDataOrNull(TYPE);
    }

    /** 状態異常が付いているか。クライアントでも他人・モブに対して使える */
    public static boolean has(Entity e, Holder<MobEffect> effect) {
        CombatState s = get(e);
        return s != null && (s.effects & NkEffects.bit(effect)) != 0;
    }

    /** 凍えの段階 0..4（両サイド） */
    public static int chill(Entity e) {
        CombatState s = get(e);
        return s == null ? 0 : s.chill;
    }

    /** 受けの構え中か（両サイド） */
    public static boolean guarding(Entity e) {
        CombatState s = get(e);
        return s != null && s.guarding;
    }

    /** 拳に灯る気（両サイド）。0=なし 1=無系統 2+=School の番号+2 */
    public static int chi(Entity e) {
        CombatState s = get(e);
        return s == null ? 0 : s.chi;
    }

    /** 拳の気を灯す・消す。NPCにも使える */
    public static void setChi(Entity e, int chi) {
        CombatState s = chi == 0 ? get(e) : of(e);
        if (s == null || s.chi == chi) return;
        s.chi = (byte) chi;
        sync(e);
    }

    /** 刀の構え（両サイド）。選んだことが無ければ中段 */
    public static dev.kiso.ninkai.combat.melee.Kamae kamae(Entity e) {
        CombatState s = get(e);
        return dev.kiso.ninkai.combat.melee.Kamae.of(s == null ? 0 : s.kamae);
    }

    /** 構えの記録だけを替える。動きや音まで含めるなら {@code Kamae.set} */
    public static void setKamae(Entity e, dev.kiso.ninkai.combat.melee.Kamae k) {
        CombatState s = of(e);
        if (s.kamae == k.ordinal()) return;
        s.kamae = (byte) k.ordinal();
        sync(e);
    }

    public int effectBits() {
        return effects;
    }

    /** 自分の意思で動けない状態か（凍結・拘束・眠り・崩し・怯み・ヒットストップ） */
    public static boolean immobile(LivingEntity e) {
        CombatState s = get(e);
        if (s == null) return false;
        if ((s.effects & NkEffects.HOLD_BITS) != 0) return true;
        long now = e.level().getGameTime();
        return s.hitstopUntil > now || s.hitstunUntil > now;
    }

    /** 姿勢ごと固まっているか（凍結・ヒットストップ）。描画側がアニメの時計を止める判定に使う（両サイド） */
    public static boolean stiff(LivingEntity e) {
        CombatState s = get(e);
        return s != null && ((s.effects & NkEffects.FROZEN_BIT) != 0 || s.hitstopUntil > e.level().getGameTime());
    }

    /** 攻撃・道具・術が使えない状態か。拘束(bound)中は動けないだけで手は使える */
    public static boolean incapacitated(LivingEntity e) {
        CombatState s = get(e);
        return s != null && ((s.effects & NkEffects.DISABLE_BITS) != 0 || s.hitstunUntil > e.level().getGameTime());
    }

    /** 術による状態異常の変化を反映して周囲へ配信する */
    public static void setEffect(LivingEntity e, Holder<MobEffect> effect, int amplifier) {
        int bit = NkEffects.bit(effect);
        if (bit == 0) return;
        CombatState s = amplifier < 0 ? get(e) : of(e);
        if (s == null) return;
        int bits = amplifier < 0 ? s.effects & ~bit : s.effects | bit;
        int chill = effect.is(NkEffects.CHILL.getKey()) ? amplifier + 1 : s.chill;
        if (bits != s.effects || chill != s.chill) {
            s.effects = bits;
            s.chill = chill;
            sync(e);
        }
    }

    static void sync(Entity e) {
        if (!e.level().isClientSide) e.syncData(TYPE);
    }

    /** 同じ key の当たりを ticks の間まとめる。当ててよいなら true（持続する範囲攻撃の間引き用） */
    public static boolean rehit(Entity target, String key, int ticks) {
        CombatState s = of(target);
        if (s.rehit == null) s.rehit = new Object2LongOpenHashMap<>();
        long now = target.level().getGameTime();
        if (s.rehit.getOrDefault(key, Long.MIN_VALUE) > now) return false;
        if (s.rehit.size() > 24) s.rehit.object2LongEntrySet().removeIf(en -> en.getLongValue() <= now);
        s.rehit.put(key, now + ticks);
        return true;
    }

    /** 軽い怯み。アイコンは出ない。プレイヤーは最大4tick、ボスには効かない */
    /** 状態異常で身動きが取れないか（のけぞりは数えない） */
    public static boolean disabled(LivingEntity e) {
        CombatState s = get(e);
        return s != null && (s.effects & NkEffects.DISABLE_BITS) != 0;
    }

    /** のけぞりから立て直す */
    public static void recover(LivingEntity e) {
        CombatState s = get(e);
        if (s != null) s.hitstunUntil = 0;
    }

    public static void hitstun(LivingEntity e, int ticks) {
        if (Boss.is(e)) return;
        if (e instanceof net.minecraft.world.entity.player.Player) ticks = Math.min(ticks, 4);
        CombatState s = of(e);
        s.hitstunUntil = Math.max(s.hitstunUntil, e.level().getGameTime() + ticks);
    }
}
