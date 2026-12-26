package dev.kiso.ninkai.mise;

import dev.kiso.ninkai.item.NkItems;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.mise.MiseNet.Ask;
import dev.kiso.ninkai.mise.MiseNet.Done;
import dev.kiso.ninkai.mise.MiseNet.Rate;
import dev.kiso.ninkai.mise.MiseNet.Slot;
import dev.kiso.ninkai.mise.MiseNet.State;
import dev.kiso.ninkai.mise.MiseNet.What;
import dev.kiso.ninkai.mise.MiseNet.Why;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** 帳場。売り買いのすべてをサーバーで確かめる。頼みは一つずつ順に片づくので、二度押しも、二人が最後の一つを取り合うのも、先に届いた方だけが通る */
public final class Counter {
    /** 話せる距離(ブロック) */
    public static final double REACH = 7.0;
    private static final int MOST = 64;

    private static final class Visit {
        final Shounin keeper;
        boolean bought, browsed;
        @Nullable String game;
        int seed, asked;
        long began, window;

        Visit(Shounin keeper) {
            this.keeper = keeper;
        }
    }

    private static final Map<UUID, Visit> VISITS = new HashMap<>();

    private Counter() {}

    // ------------------------------------------------------------ 出入り

    static void open(ServerPlayer p, Shounin keeper) {
        close(p, false);
        Purse.sweep(p);
        keeper.stall.refresh(p.serverLevel(), keeper.trade(), keeper.stallSeed());
        VISITS.put(p.getUUID(), new Visit(keeper));
        ShopData d = ShopData.of(keeper.trade());
        MiseNet.send(p, new MiseNet.Open(keeper.getId(), keeper.trade(), keeper.yagou(), d.togi, d.naoshi, d.rumour, keeper.stall.offers(), state(p, keeper)));
    }

    /** @param say 手ぶらで帰る客を見送るか */
    static void close(ServerPlayer p, boolean say) {
        Visit v = VISITS.remove(p.getUUID());
        if (v != null && say && v.keeper.isAlive() && !v.keeper.away()) v.keeper.farewell(p, v.bought);
    }

    /** 店の側から切り上げる */
    static void shut(Shounin keeper) {
        VISITS.entrySet().removeIf(e -> {
            if (e.getValue().keeper != keeper) return false;
            if (keeper.level().getPlayerByUUID(e.getKey()) instanceof ServerPlayer p) MiseNet.send(p, new Done(What.CLOSED, Why.NONE, "", 0, 0, Component.empty()));
            return true;
        });
    }

    static boolean busy(Shounin keeper) {
        for (Visit v : VISITS.values()) if (v.keeper == keeper) return true;
        return false;
    }

    static void clear() {
        VISITS.clear();
    }

    static void left(ServerPlayer p) {
        VISITS.remove(p.getUUID());
    }

    /** 立ち去った客、消えた店を片づける */
    static void tick(ServerPlayer p) {
        Visit v = VISITS.get(p.getUUID());
        if (v == null || p.tickCount % 5 != 0) return;
        if (!near(p, v.keeper)) {
            close(p, true);
            MiseNet.send(p, new Done(What.CLOSED, Why.NONE, "", 0, 0, Component.empty()));
        } else if (v.keeper.stall.refresh(p.serverLevel(), v.keeper.trade(), v.keeper.stallSeed())) {
            for (Visit o : List.copyOf(VISITS.values())) if (o.keeper == v.keeper) reopen(o); // 夜が明けて棚が替わった
        }
    }

    private static void reopen(Visit v) {
        VISITS.entrySet().stream().filter(e -> e.getValue() == v).map(Map.Entry::getKey).findFirst().ifPresent(id -> {
            if (v.keeper.level().getPlayerByUUID(id) instanceof ServerPlayer p) open(p, v.keeper);
        });
    }

    private static boolean near(ServerPlayer p, Shounin k) {
        return p.isAlive() && !p.isSpectator() && k.isAlive() && !k.away() && k.level() == p.level() && k.distanceToSqr(p) < REACH * REACH;
    }

    // ------------------------------------------------------------ 値

    /** 客ごとの値打ちの事情 */
    private static List<Rate> rates(ServerPlayer p, Shounin k) {
        List<Rate> out = new ArrayList<>();
        NinjaData d = NinjaData.of(p);
        int rep = k.village().isEmpty() ? 0 : d.reputation.getOrDefault(k.village(), 0);
        if (rep >= 900) out.add(new Rate(0.82F, "eiyuu"));
        else if (rep >= 600) out.add(new Rate(0.88F, "hokori"));
        else if (rep >= 300) out.add(new Rate(0.93F, "nakama"));
        else if (rep >= 100) out.add(new Rate(0.97F, "kaonajimi"));
        else if (rep <= -200) out.add(new Rate(1.25F, "yosomono"));
        if (d.level >= 50) out.add(new Rate(0.95F, "jounin"));
        if (k.stall.of(p.getUUID()).grudge > p.level().getGameTime()) out.add(new Rate(1.3F, "urami"));
        return out;
    }

    private static float rate(ServerPlayer p, Shounin k) {
        float f = 1F;
        for (Rate r : rates(p, k)) f *= r.factor();
        return f;
    }

    /** 一口の値。画面と同じ丸め方 */
    public static int price(int base, float rate, boolean cut) {
        return Math.max(1, Math.round(base * rate * (cut ? 1F - Haggle.CUT : 1F)));
    }

    private static State state(ServerPlayer p, Shounin k) {
        List<Offer> of = k.stall.offers();
        Stall.Customer c = k.stall.of(p.getUUID());
        int[] left = new int[of.size()];
        byte[] cut = new byte[of.size()];
        for (int i = 0; i < left.length; i++) {
            Offer o = of.get(i);
            left[i] = k.stall.left(o);
            cut[i] = (byte) (c.cut.contains(o.key()) ? 1 : c.missed.contains(o.key()) ? 2 : 0);
        }
        ShopData d = ShopData.of(k.trade());
        List<Slot> bag = new ArrayList<>();
        Inventory inv = p.getInventory();
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty()) continue;
            int sell = d.buyPrice(s), togi = d.togi ? Togi.price(s) : 0, naoshi = d.naoshi ? Togi.repair(s) : 0;
            if (sell > 0 || togi > 0 || naoshi > 0) bag.add(new Slot(i, sell, togi, naoshi));
        }
        return new State(k.getId(), left, cut, c.tries(), k.stall.cash(k.trade()), c.heard, rates(p, k), bag);
    }

    /** その店を見ている全員へ、今の棚を */
    private static void show(Shounin k) {
        VISITS.forEach((id, v) -> {
            if (v.keeper == k && k.level().getPlayerByUUID(id) instanceof ServerPlayer p) MiseNet.send(p, state(p, k));
        });
    }

    // ------------------------------------------------------------ 頼み

    static void ask(ServerPlayer p, Ask a) {
        Visit v = VISITS.get(p.getUUID());
        if (v == null || v.keeper.getId() != a.entity()) return;
        long now = p.level().getGameTime();
        if (now - v.window >= 20) {
            v.window = now;
            v.asked = 0;
        }
        if (++v.asked > 40) return; // 1秒に40を超える頼みは人の手ではない
        if (a.act() == MiseNet.Act.CLOSE) {
            close(p, true);
            return;
        }
        if (!near(p, v.keeper)) {
            close(p, false);
            MiseNet.send(p, new Done(What.CLOSED, Why.NONE, "", 0, 0, Component.empty()));
            return;
        }
        switch (a.act()) {
            case BUY -> buy(p, v, a);
            case SELL -> sell(p, v, a);
            case TOGI, NAOSHI -> service(p, v, a);
            case HAGGLE -> haggle(p, v, a);
            case PRESS -> press(p, v, a);
            case RUMOUR -> rumour(p, v);
            default -> { }
        }
    }

    private static void refuse(ServerPlayer p, Visit v, What what, Why why, String key, @Nullable Say say) {
        MiseNet.send(p, new Done(what, why, key, 0, 0, Component.empty()));
        if (say != null) v.keeper.say(say);
        if (why == Why.CHANGED || why == Why.GONE) MiseNet.send(p, state(p, v.keeper));
    }

    private static void buy(ServerPlayer p, Visit v, Ask a) {
        Shounin k = v.keeper;
        Offer o = k.stall.find(a.key());
        int n = Mth.clamp(a.a(), 1, MOST), left = o == null ? 0 : k.stall.left(o);
        if (o == null || left == 0) {
            refuse(p, v, What.BUY, Why.GONE, a.key(), Say.GONE);
            return;
        }
        if (left > 0) n = Math.min(n, left);
        long total = (long) price(o.price(), rate(p, k), k.stall.of(p.getUUID()).cut.contains(o.key())) * n;
        if (total != a.expect() || n != a.a()) {
            refuse(p, v, What.BUY, Why.CHANGED, a.key(), null);
            return;
        }
        if (NinjaData.of(p).mon < total) {
            refuse(p, v, What.BUY, Why.SHORT, a.key(), Say.SHORT);
            k.gesture("mise_kubifuri");
            return;
        }
        if (room(p.getInventory(), o.stack()) < o.stack().getCount() * n) {
            refuse(p, v, What.BUY, Why.FULL, a.key(), Say.FULL);
            return;
        }
        if (!NinjaLogic.spendMon(p, (int) total)) return;
        k.stall.take(o, n);
        k.stall.earn((int) total);
        for (int rest = o.stack().getCount() * n; rest > 0; ) {
            ItemStack give = o.stack().copyWithCount(Math.min(rest, o.stack().getMaxStackSize()));
            rest -= give.getCount();
            p.getInventory().add(give);
        }
        v.bought = true;
        patron(p, k, (int) total);
        MiseNet.send(p, new Done(What.BUY, Why.OK, o.key(), n, (int) total, Component.empty()));
        k.say(o.rare() ? Say.RARE : Say.BUY);
        k.gesture("mise_ojigi");
        NkSounds.play(k, "mise.zeni_nageru", 0.6F, 1F);
        show(k);
    }

    /** 入るだけの数。山の途中まで積める所と空きますを数える */
    private static int room(Inventory inv, ItemStack s) {
        int n = 0;
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            ItemStack at = inv.getItem(i);
            if (at.isEmpty()) n += s.getMaxStackSize();
            else if (ItemStack.isSameItemSameComponents(at, s)) n += Math.max(0, at.getMaxStackSize() - at.getCount());
        }
        return n;
    }

    /** 贔屓。500文ごとに、その里での評判が上がる */
    private static void patron(ServerPlayer p, Shounin k, int amount) {
        if (k.village().isEmpty()) return;
        Stall.Customer c = k.stall.of(p.getUUID());
        c.spent += amount;
        int step = c.spent / 500;
        if (step > 0) {
            c.spent %= 500;
            NinjaLogic.addReputation(p, k.village(), Math.min(10, step * 4));
        }
    }

    private static void sell(ServerPlayer p, Visit v, Ask a) {
        Shounin k = v.keeper;
        if (a.a() < 0 || a.a() >= Inventory.INVENTORY_SIZE) return;
        ItemStack s = p.getInventory().getItem(a.a());
        int each = ShopData.of(k.trade()).buyPrice(s), n = Mth.clamp(a.b(), 1, Math.max(1, s.getCount()));
        if (each <= 0 || each * n != a.expect()) {
            refuse(p, v, What.SELL, Why.CHANGED, "", null);
            return;
        }
        int cash = k.stall.cash(k.trade());
        if (cash < each) {
            refuse(p, v, What.SELL, Why.BROKE, "", Say.BROKE);
            return;
        }
        n = Math.min(n, cash / each);
        s.shrink(n);
        p.getInventory().setChanged();
        k.stall.pay(each * n);
        NinjaLogic.addMon(p, each * n);
        v.bought = true;
        MiseNet.send(p, new Done(What.SELL, Why.OK, "", n, each * n, Component.empty()));
        k.say(Say.SELL);
        k.gesture("mise_uketoru");
        show(k);
    }

    private static void service(ServerPlayer p, Visit v, Ask a) {
        Shounin k = v.keeper;
        boolean sharpen = a.act() == MiseNet.Act.TOGI;
        What what = sharpen ? What.TOGI : What.NAOSHI;
        ShopData d = ShopData.of(k.trade());
        if (a.a() < 0 || a.a() >= Inventory.INVENTORY_SIZE || !(sharpen ? d.togi : d.naoshi)) return;
        ItemStack s = p.getInventory().getItem(a.a());
        int price = sharpen ? Togi.price(s) : Togi.repair(s);
        if (price <= 0 || price != a.expect()) {
            refuse(p, v, what, Why.CHANGED, "", null);
            return;
        }
        if (!NinjaLogic.spendMon(p, price)) {
            refuse(p, v, what, Why.SHORT, "", Say.SHORT);
            k.gesture("mise_kubifuri");
            return;
        }
        if (sharpen) Togi.sharpen(s);
        else s.setDamageValue(0);
        p.getInventory().setChanged();
        v.bought = true;
        k.stall.earn(price);
        patron(p, k, price);
        MiseNet.send(p, new Done(what, Why.OK, "", 1, price, Component.empty()));
        k.say(Say.TOGI);
        k.gesture("mise_shigoto_buki_once");
        NkSounds.play(k, sharpen ? "mise.togu" : "mise.tsuchi", 0.9F, 1F);
        show(k);
    }

    // ------------------------------------------------------------ 値切り

    private static void haggle(ServerPlayer p, Visit v, Ask a) {
        Offer o = v.keeper.stall.find(a.key());
        Stall.Customer c = v.keeper.stall.of(p.getUUID());
        if (o == null || c.tries() <= 0 || c.cut.contains(o.key()) || c.missed.contains(o.key()) || v.keeper.stall.left(o) == 0) {
            refuse(p, v, What.HAGGLE, Why.CHANGED, a.key(), null);
            return;
        }
        v.game = o.key();
        v.seed = p.getRandom().nextInt(100000);
        v.began = System.nanoTime();
        MiseNet.send(p, new MiseNet.Game(v.seed, Haggle.hard(o.price()), o.key()));
    }

    private static void press(ServerPlayer p, Visit v, Ask a) {
        if (v.game == null) return;
        String key = v.game;
        v.game = null;
        Offer o = v.keeper.stall.find(key);
        if (o == null) return;
        Stall.Customer c = v.keeper.stall.of(p.getUUID());
        // 弾いた時刻は客の画面のもの。サーバーで測った間より長いことは無く、行き来の遅れより短いことも無い
        long real = (System.nanoTime() - v.began) / 1_000_000L;
        boolean fair = a.a() <= real + 150L && a.a() >= real - 2500L;
        if (fair && Haggle.hit(v.seed, a.a(), Haggle.hard(o.price()))) {
            c.cut.add(key);
            MiseNet.send(p, new Done(What.HAGGLE, Why.OK, key, 0, 0, Component.empty()));
            v.keeper.say(Say.WIN);
            v.keeper.gesture("mise_maitta");
        } else {
            c.missed.add(key);
            MiseNet.send(p, new Done(What.HAGGLE, Why.MISS, key, 0, 0, Component.empty()));
            v.keeper.say(Say.MISS);
            v.keeper.gesture("mise_warau");
        }
        MiseNet.send(p, state(p, v.keeper));
    }

    private static void rumour(ServerPlayer p, Visit v) {
        Shounin k = v.keeper;
        int price = ShopData.of(k.trade()).rumour;
        Stall.Customer c = k.stall.of(p.getUUID());
        if (price <= 0 || c.heard) return;
        if (NinjaData.of(p).mon < price) {
            refuse(p, v, What.RUMOUR, Why.SHORT, "", Say.SHORT);
            return;
        }
        Component told = Rumours.tell(p.serverLevel(), k.blockPosition(), k.stallSeed() ^ k.stall.day());
        NinjaLogic.spendMon(p, price);
        c.heard = true;
        v.bought = true;
        MiseNet.send(p, new Done(What.RUMOUR, Why.OK, "", 1, price, told));
        p.sendSystemMessage(Component.translatable("mise.rumour.chat", k.getDisplayName(), told));
        k.say(Say.RUMOUR);
        k.gesture("mise_mimiuchi");
        show(k);
    }

    /** 銭そのものは引き取らない */
    static boolean coin(ItemStack s) {
        return s.is(NkItems.MON.get()) || s.is(NkItems.ZENISASHI.get());
    }
}
