package dev.kiso.ninkai.combat.clash;

import dev.kiso.ninkai.combat.WorldLeftovers;
import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.Guard;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.melee.Melee;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.attachment.AttachmentSyncHandler;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * 構えの乱れ（0〜100）。攻めを弾かれる・受け続けると増え、1.5 秒打ち合わなければ減る。満ちると「構え崩れ」で 1.6 秒動けない。
 * 計算はサーバーだけが行い、見えている人へ同期する。描画側は {@link #get} で読むだけでよい。
 */
public final class Midare {
    static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Ninkai.MOD_ID);
    public static final float FULL = 100F;
    /** 打ち合いが止んでから減り始めるまで */
    public static final int CALM_AFTER = 30;
    /** 構え崩れで動けない長さ */
    public static final int BROKEN_TICKS = 32;
    /** 続けて弾いたと数える間 */
    static final int SERIES_GAP = 45;

    private static final AttachmentSyncHandler<Midare> SYNC = new AttachmentSyncHandler<>() {
        @Override
        public void write(RegistryFriendlyByteBuf buf, Midare s, boolean initial) {
            buf.writeByte(Mth.ceil(s.value));
            buf.writeVarLong(Math.max(0, s.brokenUntil));
            buf.writeVarLong(Math.max(0, s.warnUntil));
            buf.writeByte(s.warn);
            buf.writeByte(Math.min(100, s.series));
            buf.writeBoolean(s.engaged);
        }

        @Override
        public Midare read(IAttachmentHolder holder, RegistryFriendlyByteBuf buf, @Nullable Midare old) {
            Midare s = old != null ? old : new Midare();
            s.value = buf.readByte();
            s.brokenUntil = buf.readVarLong();
            s.warnUntil = buf.readVarLong();
            s.warn = buf.readByte();
            s.series = buf.readByte();
            s.engaged = buf.readBoolean();
            return s;
        }
    };
    public static final Supplier<AttachmentType<Midare>> TYPE = ATTACHMENTS.register("midare", () -> AttachmentType.builder(Midare::new).sync(SYNC).build());
    private static final Map<ServerLevel, List<LivingEntity>> ACTIVE = WorldLeftovers.track(new WeakHashMap<>());

    // ---- 同期される
    float value;
    long brokenUntil, warnUntil;
    /** 受けられない攻めの種類 {@link Beat.Kind} の番号。0=なし */
    byte warn;
    /** 続けて弾いた数 */
    int series;
    /** 打ち合いの構えに入っている（クライアントは構えの姿勢を取らせる） */
    boolean engaged;

    // ---- サーバーのみ
    long calmFrom, seriesAt = -1000, attackLock, syncAt;
    @Nullable Quarter last;
    /** 弾きの受付を狭める回数（空振りの連打） */
    int waste;
    long wasteAt;
    /** 続けて斬り結んだ数と、その相手（{@link Kiri}） */
    int kiri, kiriWith = -1;
    long kiriAt = -1000, tsubaBar;
    boolean dirty;

    public static Midare of(Entity e) {
        return e.getData(TYPE);
    }

    @Nullable
    public static Midare get(Entity e) {
        return e.getExistingDataOrNull(TYPE);
    }

    // ------------------------------------------------------------ 読む（両サイド）

    /** 0..1 */
    public static float ratio(Entity e) {
        Midare m = get(e);
        return m == null ? 0F : m.value / FULL;
    }

    /** 構えが崩れて、決め手を入れられる状態か */
    public static boolean broken(Entity e) {
        Midare m = get(e);
        return m != null && m.brokenUntil > e.level().getGameTime();
    }

    public static boolean engaged(Entity e) {
        Midare m = get(e);
        return m != null && m.engaged;
    }

    /** いま迫っている、受けられない攻めの種類。無ければ NORMAL */
    public static Beat.Kind warning(Entity e) {
        Midare m = get(e);
        return m == null || m.warnUntil <= e.level().getGameTime() ? Beat.Kind.NORMAL : Beat.Kind.by(m.warn);
    }

    /** 弾きの受付を狭める記録を消す */
    public void calm() {
        waste = 0;
        wasteAt = -100;
    }

    public int series() {
        return series;
    }

    public long brokenUntil() {
        return brokenUntil;
    }

    /** 強く弾かれて、今は攻めに出られないか */
    public static boolean attackLocked(LivingEntity e) {
        Midare m = get(e);
        return m != null && m.attackLock > e.level().getGameTime();
    }

    // ------------------------------------------------------------ 書く（サーバー）

    /** 乱れを持つ相手か。家畜や防具立てには付けない */
    public static boolean fighter(LivingEntity e) {
        if (e instanceof Player p) return !p.isCreative() && !p.isSpectator() || NinjaStatus.of(p).ninjaMode;
        return e instanceof ExchangeBrain.Body || e instanceof Mob && e.getAttribute(Attributes.ATTACK_DAMAGE) != null || Boss.is(e);
    }

    /** 大きな相手ほど乱れにくい */
    private static float gain(LivingEntity e) {
        if (e instanceof Player) return 1F;
        float k = e.getMaxHealth() <= 40F ? 1F : Math.max(0.35F, Mth.sqrt(40F / e.getMaxHealth()));
        return Boss.is(e) ? Math.min(k, 0.5F) : k;
    }

    /** 乱れを増やす。満ちたら構え崩れになり true を返す */
    public static boolean add(LivingEntity who, float amount, @Nullable LivingEntity by) {
        if (!(who.level() instanceof ServerLevel level) || !who.isAlive() || !fighter(who)) return false;
        Midare m = of(who);
        long now = level.getGameTime();
        if (m.brokenUntil > now) return false;
        m.calmFrom = now + CALM_AFTER;
        m.value = Math.min(FULL, m.value + amount * gain(who) * dev.kiso.ninkai.core.BodyTraits.midareGain(who));
        m.dirty = true;
        watch(level, who);
        if (m.value >= FULL) {
            collapse(level, who, m, by);
            return true;
        }
        return false;
    }

    /** 打ち合いが続いている印。減り始めるのを遅らせる */
    static void touch(LivingEntity who) {
        if (who.level() instanceof ServerLevel level) {
            of(who).calmFrom = level.getGameTime() + CALM_AFTER;
            watch(level, who);
        }
    }

    static void engage(LivingEntity who, boolean on) {
        if (!(who.level() instanceof ServerLevel level)) return;
        Midare m = of(who);
        if (m.engaged == on) return;
        m.engaged = on;
        m.dirty = true;
        watch(level, who);
    }

    public static void warn(LivingEntity who, Beat.Kind kind, int ticks) {
        if (!(who.level() instanceof ServerLevel level)) return;
        Midare m = of(who);
        m.warn = (byte) kind.ordinal();
        m.warnUntil = level.getGameTime() + ticks;
        m.dirty = true;
        watch(level, who);
    }

    /** 乱れを静める（決め手の後・木人の仕切り直し） */
    public static void clear(LivingEntity who) {
        Midare m = get(who);
        if (m == null) return;
        m.value = 0F;
        m.brokenUntil = 0;
        m.dirty = true;
        if (who.level() instanceof ServerLevel level) watch(level, who);
    }

    private static void collapse(ServerLevel level, LivingEntity who, Midare m, @Nullable LivingEntity by) {
        m.brokenUntil = level.getGameTime() + BROKEN_TICKS;
        m.series = 0;
        Guard.set(who, false);
        Melee.cancel(who);
        NkEffects.apply(who, NkEffects.STAGGER, BROKEN_TICKS, by);
        ExchangeBrain brain = ExchangeBrain.get(who);
        if (brain != null) brain.broken();
        Clash.stance(who, Clash.Act.COLLAPSE, Quarter.RIGHT_UP, 1F);
        Vec3Util.chest(who, (at, look) -> {
            Fx.at(level, "clash/kuzure", at).dir(by == null ? look : at.subtract(by.getEyePosition()).multiply(1, 0, 1).normalize()).entity(who).scale(Mth.clamp(who.getBbHeight() / 1.8F, 0.7F, 2.5F)).params(BROKEN_TICKS).send();
            NkSounds.play(level, at, "hajiki.kuzure", 1F, 1F);
        });
        sync(who, m, level.getGameTime());
    }

    private static void watch(ServerLevel level, LivingEntity who) {
        List<LivingEntity> l = ACTIVE.computeIfAbsent(level, k -> new ArrayList<>());
        if (!l.contains(who)) l.add(who);
    }

    private static void sync(LivingEntity who, Midare m, long now) {
        m.dirty = false;
        m.syncAt = now;
        who.syncData(TYPE);
    }

    static void tick(ServerLevel level) {
        List<LivingEntity> l = ACTIVE.get(level);
        if (l == null || l.isEmpty()) return;
        long now = level.getGameTime();
        for (int i = l.size() - 1; i >= 0; i--) {
            LivingEntity who = l.get(i);
            Midare m = get(who);
            if (m == null || who.isRemoved() || who.level() != level || !who.isAlive()) {
                l.remove(i);
                // 次元を移った者は、移った先で続きを見る
                if (m != null && !who.isRemoved() && who.isAlive() && who.level() instanceof ServerLevel to && to != level) watch(to, who);
                continue;
            }
            if (m.series > 0 && now - m.seriesAt > SERIES_GAP) {
                m.series = 0;
                m.dirty = true;
            }
            if (m.brokenUntil > 0) {
                if (now >= m.brokenUntil) {
                    m.brokenUntil = 0;
                    m.value = 0F;
                    m.dirty = true;
                }
            } else if (m.value > 0F && now >= m.calmFrom) {
                float life = who.getHealth() / Math.max(1F, who.getMaxHealth());
                float perSecond = (9F + 15F * life) * (CombatState.guarding(who) ? 1.7F : 1F);
                m.value = Math.max(0F, m.value - perSecond / 20F);
                m.dirty = true;
            }
            // 減っていく間は 3tick に1度で足りる（画面の側で滑らかにつなぐ）
            if (m.dirty && (m.brokenUntil > 0 || m.value <= 0F || now < m.calmFrom || now - m.syncAt >= 3)) sync(who, m, now);
            if (!m.dirty && m.value <= 0F && m.series == 0 && !m.engaged && m.warnUntil <= now) l.remove(i);
        }
    }
}
