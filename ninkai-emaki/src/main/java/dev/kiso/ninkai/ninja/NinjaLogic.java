package dev.kiso.ninkai.ninja;

import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.core.CoreConfig;
import dev.kiso.ninkai.core.CoreRules;
import dev.kiso.ninkai.core.event.JutsuLearnedEvent;
import dev.kiso.ninkai.core.event.NinjaExpEvent;
import dev.kiso.ninkai.core.event.NinjaLevelUpEvent;
import dev.kiso.ninkai.jutsu.CastRun;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.net.CooldownPayload;
import dev.kiso.ninkai.net.CoreNet;
import dev.kiso.ninkai.net.MasteryPayload;
import dev.kiso.ninkai.net.NinjaSyncPayload;
import dev.kiso.ninkai.net.NoticePayload;
import dev.kiso.ninkai.net.ProgressPayload;
import dev.kiso.ninkai.net.StatusPayload;
import dev.kiso.ninkai.net.VitalsPayload;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 忍データを変更する唯一の入口（サーバー側）。他分野は {@link NinjaData} のフィールドを直接書き換えず、必ずここを通す。
 * 変更は印を付けておき、そのtickの終わりに1回だけまとめて送る（1tickに何度呼んでもよい）。
 */
public final class NinjaLogic {
    /** 「体」1ごとに増える最大体力 */
    private static final double HEALTH_PER_TAI = 0.4;
    private static final ResourceLocation TAI_HEALTH = ResourceLocation.fromNamespaceAndPath(Ninkai.MOD_ID, "tai_health");
    /** 状態が変わったエンティティ。tickの終わりに配る */
    private static final Set<Entity> STATUS_DIRTY = new LinkedHashSet<>();

    private NinjaLogic() {}

    // ------------------------------------------------------------ チャクラとスタミナ

    /** 足りなければ何もせず false。プレイヤー以外（NPC等）は常に true */
    public static boolean spendChakra(LivingEntity who, float amount) {
        if (!(who instanceof Player p) || p.isCreative() || amount <= 0F) return true;
        NinjaData d = NinjaData.of(p);
        if (d.chakra < amount) return false;
        d.chakra -= amount;
        d.chakraDelay = NinjaVitals.CHAKRA_DELAY;
        d.dirty |= NinjaData.DIRTY_VITALS;
        return true;
    }

    public static boolean spendStamina(LivingEntity who, float amount) {
        if (!(who instanceof Player p) || p.isCreative() || amount <= 0F) return true;
        amount *= dev.kiso.ninkai.core.BodyTraits.staminaCost(who);
        NinjaData d = NinjaData.of(p);
        if (d.stamina < amount) return false;
        d.stamina -= amount;
        d.staminaDelay = NinjaVitals.STAMINA_DELAY;
        d.dirty |= NinjaData.DIRTY_VITALS;
        return true;
    }

    /** 維持消費。クライアントも同じ量を予測で引くので、毎tickの同期はしない。尽きたら false */
    public static boolean drain(ServerPlayer p, float amount) {
        if (amount <= 0F) return true;
        NinjaData d = NinjaData.of(p);
        if (d.chakra < amount) return false;
        d.chakra -= amount;
        return true;
    }

    /** チャクラを増減する（兵糧丸、吸収の術など）。0..最大に丸める */
    public static void addChakra(Player p, float amount) {
        NinjaData d = NinjaData.of(p);
        d.chakra = Mth.clamp(d.chakra + amount, 0F, d.maxChakra());
        d.dirty |= NinjaData.DIRTY_VITALS;
    }

    public static void addStamina(Player p, float amount) {
        NinjaData d = NinjaData.of(p);
        d.stamina = Mth.clamp(d.stamina + amount, 0F, d.maxStamina());
        d.dirty |= NinjaData.DIRTY_VITALS;
    }

    // ------------------------------------------------------------ レベルと能力値

    /** {@code level} から次のレベルに必要な経験値。1→2 は40、50→51 は約1900、99→100 は約6400 */
    public static int expToNext(int level) {
        return Math.round(30F + 10F * level + 0.55F * level * level);
    }

    public static void addExp(ServerPlayer player, int amount) {
        if (amount <= 0) return;
        NinjaExpEvent e = new NinjaExpEvent(player, Math.round(amount * CoreConfig.EXP.get().floatValue()));
        if (NeoForge.EVENT_BUS.post(e).isCanceled() || e.amount <= 0) return;
        NinjaData d = NinjaData.of(player);
        int max = CoreRules.server().maxLevel(), old = d.level;
        if (d.level >= max) return;
        d.exp = (int) Math.min(Integer.MAX_VALUE, (long) d.exp + e.amount);
        while (d.level < max && d.exp >= expToNext(d.level)) {
            d.exp -= expToNext(d.level);
            d.level++;
            d.points += CoreConfig.POINTS_PER_LEVEL.get();
        }
        if (d.level >= max) d.exp = 0;
        d.dirty |= NinjaData.DIRTY_PROGRESS;
        if (d.level > old) leveledUp(player, d, old);
    }

    private static void leveledUp(ServerPlayer player, NinjaData d, int old) {
        // 節目の気持ちよさ: 上がった瞬間に気が満ちる
        d.chakra = d.maxChakra();
        d.stamina = d.maxStamina();
        d.dirty |= NinjaData.DIRTY_VITALS;
        CoreNet.toPlayer(player, new NoticePayload(NoticePayload.Kind.LEVEL_UP, "", old, d.level));
        if (NinjaTitle.of(old) != NinjaTitle.of(d.level)) {
            CoreNet.toPlayer(player, new NoticePayload(NoticePayload.Kind.TITLE, NinjaTitle.of(d.level).id, old, d.level));
        }
        NeoForge.EVENT_BUS.post(new NinjaLevelUpEvent(player, old, d.level));
    }

    /** レベルを直接決める（コマンド用）。修練点は「そのレベルまでに得る点 - 振った点」に揃える */
    public static void setLevel(ServerPlayer player, int level) {
        NinjaData d = NinjaData.of(player);
        int old = d.level;
        place(d, level);
        if (d.level > old) leveledUp(player, d, old);
    }

    private static void place(NinjaData d, int level) {
        d.level = Mth.clamp(level, 1, CoreRules.server().maxLevel());
        d.exp = 0;
        int spent = 0;
        for (int s : d.stats) spent += s;
        d.points = Math.max(0, (d.level - 1) * CoreConfig.POINTS_PER_LEVEL.get() - spent);
        d.dirty |= NinjaData.DIRTY_ALL;
    }

    /** 知らせを出さずにレベルだけを決める（創造の印籠が続けて動かす時）。上がれば気は満ちる */
    public static void stepLevel(ServerPlayer player, int level) {
        NinjaData d = NinjaData.of(player);
        int old = d.level;
        place(d, level);
        if (d.level <= old) return;
        d.chakra = d.maxChakra();
        d.stamina = d.maxStamina();
        NeoForge.EVENT_BUS.post(new NinjaLevelUpEvent(player, old, d.level));
    }

    /** {@link #stepLevel} で動かした分を、一枚の知らせにまとめて出す。下がっていれば出さない */
    public static void announceLevel(ServerPlayer player, int from) {
        int now = NinjaData.of(player).level;
        if (now <= from) return;
        CoreNet.toPlayer(player, new NoticePayload(NoticePayload.Kind.LEVEL_UP, "", from, now));
        if (NinjaTitle.of(from) != NinjaTitle.of(now)) CoreNet.toPlayer(player, new NoticePayload(NoticePayload.Kind.TITLE, NinjaTitle.of(now).id, from, now));
    }

    /** 修練点を能力値へ振る。点か上限が足りなければ false */
    public static boolean allocate(ServerPlayer player, NinjaStat stat, int amount) {
        NinjaData d = NinjaData.of(player);
        int now = d.stat(stat);
        if (amount <= 0 || amount > d.points || now + amount > CoreRules.server().statCap()) return false;
        d.points -= amount;
        setStat(player, stat, now + amount);
        return true;
    }

    /** 能力値を直接決める（コマンド・道具用） */
    public static void setStat(ServerPlayer player, NinjaStat stat, int value) {
        NinjaData d = NinjaData.of(player);
        d.stats[stat.ordinal()] = Mth.clamp(value, 0, CoreRules.server().statCap());
        applyHealth(player);
        d.dirty |= NinjaData.DIRTY_ALL;
    }

    /** 振った点をすべて戻す（忘却の巻物など） */
    public static void resetStats(ServerPlayer player) {
        NinjaData d = NinjaData.of(player);
        for (int i = 0; i < d.stats.length; i++) {
            d.points += d.stats[i];
            d.stats[i] = 0;
        }
        applyHealth(player);
        d.dirty |= NinjaData.DIRTY_ALL;
    }

    /** 「体」による最大体力。保存される補正にして、再ログイン時に現在体力が削られるのを防ぐ */
    public static void applyHealth(ServerPlayer player) {
        AttributeInstance a = player.getAttribute(Attributes.MAX_HEALTH);
        if (a == null) return;
        double bonus = NinjaData.of(player).stat(NinjaStat.TAI) * HEALTH_PER_TAI;
        if (bonus > 0) a.addOrReplacePermanentModifier(new AttributeModifier(TAI_HEALTH, bonus, AttributeModifier.Operation.ADD_VALUE));
        else a.removeModifier(TAI_HEALTH);
        if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
    }

    public static void setAffinity(ServerPlayer player, @Nullable School school) {
        if (school != null && school.secret()) return; // 秘伝は生まれ持つ質ではない
        NinjaData d = NinjaData.of(player);
        d.affinity = school;
        d.dirty |= NinjaData.DIRTY_ALL;
    }

    // ------------------------------------------------------------ 習得と熟練

    public enum LearnResult { LEARNED, ALREADY, LEVEL_TOO_LOW }

    /** 術を習得する。レベル不足なら LEVEL_TOO_LOW。重複は ALREADY（呼び出し側で {@link #addMastery} などに変える） */
    public static LearnResult learn(ServerPlayer player, Jutsu jutsu) {
        NinjaData d = NinjaData.of(player);
        if (d.knows(jutsu.id())) return LearnResult.ALREADY;
        if (CoreRules.server().levelRequired() && d.level < jutsu.rank().level) return LearnResult.LEVEL_TOO_LOW;
        grant(player, jutsu, true);
        return LearnResult.LEARNED;
    }

    /** 条件なしで習得させる（コマンド・初期習得）。既に知っていれば何もしない */
    public static boolean grant(ServerPlayer player, Jutsu jutsu, boolean notice) {
        NinjaData d = NinjaData.of(player);
        if (d.learned.putIfAbsent(jutsu.id(), 0) != null) return false;
        d.dirty |= NinjaData.DIRTY_ALL;
        if (notice) CoreNet.toPlayer(player, new NoticePayload(NoticePayload.Kind.LEARNED, jutsu.id().toString(), 0, 0));
        NeoForge.EVENT_BUS.post(new JutsuLearnedEvent(player, jutsu));
        return true;
    }

    /** 条件なしで習得させ、熟練も皆伝にする。知らせは出さない（創造の大絵巻）。@return 新しく覚えたか */
    public static boolean master(ServerPlayer player, Jutsu jutsu) {
        NinjaData d = NinjaData.of(player);
        Integer old = d.learned.put(jutsu.id(), Mastery.MAX);
        d.dirty |= NinjaData.DIRTY_ALL;
        if (old == null) NeoForge.EVENT_BUS.post(new JutsuLearnedEvent(player, jutsu));
        return old == null;
    }

    /** 忍としての歩みをすべて白紙に還す: 術・熟練・レベル・能力値・気質・評判・持ち金・「初めて」の記録（創造の刷毛） */
    public static void restart(ServerPlayer player) {
        NinjaData d = NinjaData.of(player), fresh = new NinjaData();
        d.level = fresh.level;
        d.exp = fresh.exp;
        d.points = fresh.points;
        java.util.Arrays.fill(d.stats, 0);
        d.learned.clear();
        d.cooldownUntil.clear();
        d.cooldownTotal.clear();
        d.reputation.clear();
        d.mon = fresh.mon;
        d.affinity = null;
        d.firsts.clear();
        d.chakra = d.maxChakra();
        d.stamina = d.maxStamina();
        d.dirty |= NinjaData.DIRTY_ALL;
        applyHealth(player);
    }

    public static boolean forget(ServerPlayer player, ResourceLocation jutsu) {
        NinjaData d = NinjaData.of(player);
        if (d.learned.remove(jutsu) == null) return false;
        d.cooldownUntil.remove(jutsu);
        d.cooldownTotal.remove(jutsu);
        d.dirty |= NinjaData.DIRTY_ALL;
        return true;
    }

    public static void addMastery(ServerPlayer player, ResourceLocation jutsu, int amount) {
        NinjaData d = NinjaData.of(player);
        if (d.knows(jutsu)) setMastery(player, jutsu, d.mastery(jutsu) + amount);
    }

    public static void setMastery(ServerPlayer player, ResourceLocation jutsu, int value) {
        NinjaData d = NinjaData.of(player);
        if (!d.knows(jutsu)) return;
        int old = d.mastery(jutsu), v = Mth.clamp(value, 0, Mastery.MAX);
        if (v == old) return;
        d.learned.put(jutsu, v);
        CoreNet.toPlayer(player, new MasteryPayload(jutsu, v));
        if (Mastery.of(v).ordinal() > Mastery.of(old).ordinal()) {
            CoreNet.toPlayer(player, new NoticePayload(NoticePayload.Kind.MASTERY, jutsu.toString(), Mastery.of(v).ordinal(), v));
        }
    }

    /** 等級ごとの、1回の発動で伸びる熟練度。大技ほど使う機会が少ないので多い */
    private static final int[] MASTERY_GAIN = {4, 5, 7, 9, 12, 18};

    /**
     * 発動が成功した時の成長。{@code CastManager} だけが呼ぶ。
     *
     * @return この術を初めて使ったか
     */
    public static boolean onCast(ServerPlayer player, CastRun run) {
        Jutsu j = run.jutsu;
        if (!NinjaData.of(player).knows(j.id())) return false;
        // 敵のいない所での空撃ちは少ししか伸びない（連打での作業を無意味にする）
        boolean fighting = player.tickCount - player.getLastHurtMobTimestamp() < 160 && player.getLastHurtMob() != null
            || player.tickCount - player.getLastHurtByMobTimestamp() < 160 && player.getLastHurtByMob() != null;
        float gain = MASTERY_GAIN[j.rank().ordinal()] * (fighting ? 1F : 0.34F) * (run.manual ? 1.5F : 1F) * CoreConfig.MASTERY.get().floatValue();
        int whole = (int) gain + (player.getRandom().nextFloat() < gain - (int) gain ? 1 : 0);
        if (whole > 0) addMastery(player, j.id(), whole);
        if (run.manual && fighting) addExp(player, 2 + j.rank().ordinal() * 2);
        boolean first = firstTime(player, "jutsu/" + j.id(), 15 * (j.rank().ordinal() + 1));
        if (first) CoreNet.toPlayer(player, new NoticePayload(NoticePayload.Kind.FIRST_USE, j.id().toString(), 15 * (j.rank().ordinal() + 1), 0));
        return first;
    }

    /**
     * 「生まれて初めて」の記録。初めてなら経験値を与えて true。
     *
     * @param key 種類/ID の形。例 {@code "enemy/minecraft:zombie"} {@code "place/ninkai:homura"} {@code "quest/…"}
     */
    public static boolean firstTime(ServerPlayer player, String key, int exp) {
        if (!NinjaData.of(player).firsts.add(key)) return false;
        addExp(player, exp);
        return true;
    }

    // ------------------------------------------------------------ クールダウン

    public static void setCooldown(ServerPlayer player, ResourceLocation jutsu, int ticks) {
        NinjaData d = NinjaData.of(player);
        long until = player.level().getGameTime() + ticks;
        if (ticks <= 0) {
            d.cooldownUntil.remove(jutsu);
            d.cooldownTotal.remove(jutsu);
        } else {
            d.cooldownUntil.put(jutsu, until);
            d.cooldownTotal.put(jutsu, ticks);
        }
        CoreNet.toPlayer(player, new CooldownPayload(jutsu, Math.max(0, ticks)));
    }

    public static void resetCooldowns(ServerPlayer player) {
        NinjaData d = NinjaData.of(player);
        d.cooldownUntil.clear();
        d.cooldownTotal.clear();
        d.dirty |= NinjaData.DIRTY_ALL;
    }

    // ------------------------------------------------------------ 評判と金

    /** 勢力の評判を増減（-1000..1000）。変化後の値を返す */
    public static int addReputation(ServerPlayer player, String faction, int delta) {
        return setReputation(player, faction, NinjaData.of(player).reputation.getOrDefault(faction, 0) + delta);
    }

    public static int setReputation(ServerPlayer player, String faction, int value) {
        NinjaData d = NinjaData.of(player);
        int old = d.reputation.getOrDefault(faction, 0), v = Mth.clamp(value, -1000, 1000);
        if (v != old) {
            d.reputation.put(faction, v);
            d.dirty |= NinjaData.DIRTY_ALL;
            CoreNet.toPlayer(player, new NoticePayload(NoticePayload.Kind.REPUTATION, faction, v - old, v));
        }
        return v;
    }

    /** 所持金を増やす */
    public static void addMon(ServerPlayer player, int amount) {
        NinjaData d = NinjaData.of(player);
        d.mon = (int) Mth.clamp((long) d.mon + amount, 0L, 999_999_999L);
        d.dirty |= NinjaData.DIRTY_PROGRESS;
    }

    /** 足りなければ何もせず false */
    public static boolean spendMon(ServerPlayer player, int amount) {
        if (amount < 0 || NinjaData.of(player).mon < amount) return false;
        addMon(player, -amount);
        return true;
    }

    // ------------------------------------------------------------ 忍モード

    /** 忍モードのまま世界を出たことを覚えておく印。入り直しても R を押し直させない */
    private static final String MODE_KEPT = "ninkai_mode";

    public static void keepMode(net.minecraft.world.entity.player.Player player, boolean on) {
        player.getPersistentData().putBoolean(MODE_KEPT, on);
    }

    /** 世界へ入り直した時に、出た時の忍モードへ戻す */
    public static void restoreMode(ServerPlayer player) {
        if (player.getPersistentData().getBoolean(MODE_KEPT)) setNinjaMode(player, true);
    }

    public static void setNinjaMode(ServerPlayer player, boolean on) {
        NinjaStatus st = NinjaStatus.of(player);
        if (st.ninjaMode == on) return;
        st.ninjaMode = on;
        keepMode(player, on);
        syncStatus(player);
        // 専用操作が効かなくなるので、術装だけは畳む（切替の術は続く）
        if (!on) dev.kiso.ninkai.jutsu.CastManager.exitMode(player);
    }

    // ------------------------------------------------------------ 同期

    /** {@link NinjaData} 全体を本人へ同期（tickの終わりに1回） */
    public static void sync(ServerPlayer player) {
        NinjaData.of(player).dirty |= NinjaData.DIRTY_ALL;
    }

    /** {@link NinjaStatus} を周囲（本人を含む）へ同期。フィールドを変えたら呼ぶ。同じtickの変更は1回にまとまる */
    public static void syncStatus(Entity entity) {
        if (!entity.level().isClientSide) STATUS_DIRTY.add(entity);
    }

    /** プレイヤー1人の毎tickの処理（サーバー） */
    public static void tick(ServerPlayer p) {
        NinjaData d = NinjaData.of(p);
        NinjaVitals.tick(p, d);
        // 満タンで何も使っていなければ送らない。動いている間だけ1秒に1回、予測のずれを直す
        if ((d.chakra < d.maxChakra() || d.stamina < d.maxStamina()) && (p.tickCount + p.getId()) % 20 == 0) d.dirty |= NinjaData.DIRTY_VITALS;
    }

    /** 待たずにいま送る。クライアントの本人が作り直された直後（ログイン・復活・次元移動）用。地形の生成でtickが長引いてもHUDが空にならない */
    public static void syncNow(ServerPlayer p) {
        NinjaData.of(p).dirty |= NinjaData.DIRTY_ALL;
        flush(p);
        STATUS_DIRTY.remove(p);
        CoreNet.toTrackingAndSelf(p, StatusPayload.of(p));
    }

    private static void flush(ServerPlayer p) {
        NinjaData d = NinjaData.of(p);
        if (d.dirty == 0) return;
        if ((d.dirty & NinjaData.DIRTY_ALL) != 0) {
            CoreNet.toPlayer(p, new NinjaSyncPayload(d, d.chakraDelay, d.staminaDelay));
        } else {
            if ((d.dirty & NinjaData.DIRTY_VITALS) != 0) CoreNet.toPlayer(p, new VitalsPayload(d.chakra, d.stamina, d.chakraDelay, d.staminaDelay));
            if ((d.dirty & NinjaData.DIRTY_PROGRESS) != 0) CoreNet.toPlayer(p, new ProgressPayload(d.level, d.exp, d.points, d.mon));
        }
        d.dirty = 0;
    }

    /** サーバーtickの終わりにまとめて送る */
    public static void flush(List<ServerPlayer> players) {
        players.forEach(NinjaLogic::flush);
        if (STATUS_DIRTY.isEmpty()) return;
        List<Entity> changed = List.copyOf(STATUS_DIRTY);
        STATUS_DIRTY.clear();
        for (Entity e : changed) {
            if (!e.isRemoved()) CoreNet.toTrackingAndSelf(e, StatusPayload.of(e));
        }
    }

    public static void clearPending() {
        STATUS_DIRTY.clear();
    }
}
