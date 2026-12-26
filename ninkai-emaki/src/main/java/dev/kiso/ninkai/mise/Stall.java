package dev.kiso.ninkai.mise;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;

/** 店の一日。棚・残り・帳場の銭・客ごとの掛け合い。商人が抱えて一緒に保存される。サーバーのスレッドだけで触る */
public final class Stall {
    /** 客ひとり */
    static final class Customer {
        /** 今日、負けてもらった品 / 掛け合って駄目だった品 */
        final Set<String> cut = new HashSet<>(), missed = new HashSet<>();
        /** これまでに落とした銭の、評判へまだ数えていないぶん */
        int spent;
        /** この時刻までは根に持たれている */
        long grudge;
        /** 今日はもう噂を聞いた */
        boolean heard;

        int tries() {
            return Haggle.TRIES - cut.size() - missed.size();
        }
    }

    private long day = Long.MIN_VALUE;
    private int epoch = -1;
    private List<Offer> offers = List.of();
    private final Map<String, Integer> sold = new HashMap<>();
    private int paid;
    private final Map<UUID, Customer> customers = new HashMap<>();

    /** 日が変わっていれば棚を並べ直す。並べ直したら true */
    boolean refresh(ServerLevel level, Trade trade, long seed) {
        long now = level.getDayTime() / 24000L;
        boolean turn = now != day;
        if (!turn && epoch == ShopData.epoch()) return false;
        if (turn) {
            sold.clear();
            paid = 0;
            customers.values().forEach(c -> {
                c.cut.clear();
                c.missed.clear();
                c.heard = false;
            });
            customers.values().removeIf(c -> c.spent == 0 && c.grudge < level.getGameTime());
        }
        day = now;
        epoch = ShopData.epoch();
        offers = ShopData.of(trade).offers(Mth.getSeed((int) (seed ^ seed >>> 32), trade.ordinal() * 31, (int) now) * 6364136223846793005L ^ seed);
        return true;
    }

    long day() {
        return day;
    }

    List<Offer> offers() {
        return offers;
    }

    Offer find(String key) {
        for (Offer o : offers) if (o.key().equals(key)) return o;
        return null;
    }

    /** 残り。尽きない品は -1 */
    int left(Offer o) {
        return o.stock() < 0 ? -1 : Math.max(0, o.stock() - sold.getOrDefault(o.key(), 0));
    }

    void take(Offer o, int count) {
        if (o.stock() >= 0) sold.merge(o.key(), count, Integer::sum);
    }

    /** 帳場に残る銭。客から買い取るたびに減り、客が払えば増える */
    int cash(Trade t) {
        return Math.max(0, ShopData.of(t).cash - paid);
    }

    void pay(int amount) {
        paid += amount;
    }

    void earn(int amount) {
        paid = Math.max(-1500, paid - amount / 2);
    }

    Customer of(UUID id) {
        return customers.computeIfAbsent(id, k -> new Customer());
    }

    CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putLong("Day", day);
        t.putInt("Paid", paid);
        CompoundTag s = new CompoundTag();
        sold.forEach(s::putInt);
        t.put("Sold", s);
        ListTag l = new ListTag();
        customers.forEach((id, c) -> {
            CompoundTag q = new CompoundTag();
            q.putUUID("Id", id);
            q.putInt("Spent", c.spent);
            q.putLong("Grudge", c.grudge);
            q.putBoolean("Heard", c.heard);
            q.put("Cut", strings(c.cut));
            q.put("Missed", strings(c.missed));
            l.add(q);
        });
        t.put("Customers", l);
        return t;
    }

    void load(CompoundTag t) {
        day = t.getLong("Day");
        paid = t.getInt("Paid");
        epoch = -1; // 棚は種から並べ直す
        sold.clear();
        CompoundTag s = t.getCompound("Sold");
        for (String k : s.getAllKeys()) sold.put(k, s.getInt(k));
        customers.clear();
        for (Tag e : t.getList("Customers", Tag.TAG_COMPOUND)) {
            CompoundTag q = (CompoundTag) e;
            if (!q.hasUUID("Id")) continue;
            Customer c = of(q.getUUID("Id"));
            c.spent = q.getInt("Spent");
            c.grudge = q.getLong("Grudge");
            c.heard = q.getBoolean("Heard");
            for (Tag k : q.getList("Cut", Tag.TAG_STRING)) c.cut.add(k.getAsString());
            for (Tag k : q.getList("Missed", Tag.TAG_STRING)) c.missed.add(k.getAsString());
        }
    }

    private static ListTag strings(Set<String> of) {
        ListTag l = new ListTag();
        of.forEach(s -> l.add(StringTag.valueOf(s)));
        return l;
    }
}
