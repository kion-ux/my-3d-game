package dev.kiso.ninkai.combat.melee;

import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

/**
 * 得物ごとの型。連撃・空中・走り込み・打ち上げ・叩き落とし・溜め・締め・見得と、その間を1つにまとめた物。
 * {@link #of} で組み立てて {@link MeleeStyles#register} で登録すれば、どのパッケージからでも足せる。書き方は docs/api/combat.md。
 */
public final class MeleeStyle {
    /**
     * 打撃の間（tick）。docs/MOTION.md 2-1
     * @param first    構えから打った時の、入力から当たりまで
     * @param interval 連撃の、当たりから当たりまで（止めを含む）
     * @param finish   締めの手の、当たりから当たりまで
     * @param zanshin  締めの後の残心
     */
    public record Timing(int first, int interval, int finish, int zanshin) {
        public static final Timing FIST = new Timing(5, 10, 12, 20), SWORD = new Timing(5, 9, 12, 18), SHORT = new Timing(3, 6, 8, 12), SPEAR = new Timing(6, 10, 13, 20), HEAVY = new Timing(8, 13, 16, 24);
    }

    /**
     * 構えごとの中身。null の所は型の物を使う。
     * @param chain   地上の連撃（移動の向きで枝は変わらない）
     * @param charged 溜め
     * @param riposte 受けた直後の返し
     * @param grace   返しを受け付ける長さ(tick)
     * @param extra   ほかに使う手（居合の抜け・昇りなど）
     */
    public record Form(@Nullable List<MeleeMove> chain, @Nullable MeleeMove charged, @Nullable MeleeMove riposte, int grace, @Nullable Timing timing, List<MeleeMove> extra) {
        public static Form of(@Nullable MeleeMove charged, @Nullable MeleeMove riposte, int grace, @Nullable Timing timing, MeleeMove... chain) {
            return new Form(chain.length == 0 ? null : List.of(chain), charged, riposte, grace, timing, List.of());
        }

        public Form with(MeleeMove... more) {
            return new Form(chain, charged, riposte, grace, timing, List.of(more));
        }

        public Form charged(MeleeMove m) {
            return new Form(chain, m, riposte, grace, timing, extra);
        }

        List<MeleeMove> moves() {
            List<MeleeMove> l = new ArrayList<>();
            if (chain != null) l.addAll(chain);
            if (charged != null) l.add(charged);
            if (riposte != null) l.add(riposte);
            l.addAll(extra);
            return l;
        }
    }

    /** 当たってから次の手へ流れ始めるまで（止めを除く） */
    public static final int FLOW = 2;
    /** 残心・打ち終わりを、動きや術で抜けられるようになるまで */
    public static final int RELEASE = 6;

    public final String id;
    public final int net;
    final Map<MeleeDir, List<MeleeMove>> ground = new EnumMap<>(MeleeDir.class);
    final List<MeleeMove> air = new ArrayList<>();
    @Nullable MeleeMove sprint, launcher, slam, charged, opener;
    public final Timing timing;
    final Map<Kamae, Form> forms = new EnumMap<>(Kamae.class);
    final MeleeHooks hooks;
    final int priority;
    final Predicate<ItemStack> match;
    /** 刃や得物そのもので打つ（攻撃力・付与・耐久が効く）。false なら拳足 */
    public final boolean armed;
    /** 左クリックを常に攻撃として扱う（採掘に使わない物） */
    public final boolean always;
    final String whoosh, sound;
    /** 軌跡を描く骨と範囲。{@link MeleeMove#edge} と同じ書き方 */
    public final String edge;
    /** 軌跡の色（0xRRGGBB） */
    public final int color;
    /** 叩きつけの土煙の色。-1 は足元の土の色 */
    public final int dust;
    /** 抜いた時・戦い終えた時の見得のクリップ。null=なし */
    @Nullable final String draw, rest;
    /** 納刀のクリップ。null=納めない型 */
    @Nullable public final String sheath;
    /** もとにした型。決め手の選び方や構えの系統はこれで見分ける（{@link Builder#like}。自前の型なら自分自身） */
    public final MeleeStyle family;
    private final List<MeleeMove> all = new ArrayList<>();

    private MeleeStyle(Builder b) {
        id = b.id;
        net = b.net >= 0 ? b.net : 16 + (NkId.of(b.id).hashCode() & 0x3FFFFF);
        family = b.family == null ? this : b.family;
        ground.putAll(b.ground);
        air.addAll(b.air);
        sprint = b.sprint;
        launcher = b.launcher;
        slam = b.slam;
        charged = b.charged;
        opener = b.opener;
        sheath = b.sheath;
        forms.putAll(b.forms);
        timing = b.timing;
        hooks = b.hooks;
        priority = b.priority;
        match = b.match;
        armed = b.armed;
        always = b.always;
        whoosh = b.whoosh;
        sound = b.sound;
        edge = b.edge;
        color = b.color;
        dust = b.dust;
        draw = b.draw;
        rest = b.rest;
        for (MeleeDir d : MeleeDir.values()) if (ground.containsKey(d)) all.addAll(ground.get(d));
        all.addAll(air);
        for (MeleeMove m : new MeleeMove[] {sprint, launcher, slam, charged, opener}) if (m != null) all.add(m);
        for (Form f : forms.values()) for (MeleeMove m : f.moves()) if (!all.contains(m)) all.add(m);
        if (!ground.containsKey(MeleeDir.STAND)) throw new IllegalStateException("型 " + id + " に地上の連撃(STAND)がない");
    }

    List<MeleeMove> chain(MeleeDir d) {
        List<MeleeMove> l = ground.get(d);
        return l == null ? ground.get(MeleeDir.STAND) : l;
    }

    /** この型で取れる構えの中身。取れなければ null */
    @Nullable
    public Form form(Kamae k) {
        return forms.get(k);
    }

    /** 通信と描画で使う手の番号 */
    int indexOf(MeleeMove m) {
        return all.indexOf(m);
    }

    /** 番号から手を引く（範囲外は最初の手） */
    public MeleeMove move(int i) {
        return all.get(i < 0 || i >= all.size() ? 0 : i);
    }

    /** 手に取った時の見得のクリップ */
    @Nullable
    public String draw() {
        return draw;
    }

    public List<MeleeMove> moves() {
        return all;
    }

    public boolean matches(ItemStack stack) {
        return match.test(stack);
    }

    /** @param id "sumizome/fude" のような一意の名前 */
    public static Builder of(String id) {
        return new Builder(id);
    }

    public static final class Builder {
        private final String id;
        private int net = -1;
        private final Map<MeleeDir, List<MeleeMove>> ground = new EnumMap<>(MeleeDir.class);
        private List<MeleeMove> air = List.of();
        private MeleeMove sprint, launcher, slam, charged, opener;
        private String sheath;
        private final Map<Kamae, Form> forms = new EnumMap<>(Kamae.class);
        private MeleeStyle family;
        private Timing timing = Timing.SWORD;
        private MeleeHooks hooks = MeleeHooks.NONE;
        private int priority = 10;
        private Predicate<ItemStack> match = s -> false;
        private boolean armed = true, always = true;
        private String whoosh = "taijutsu.whoosh_blade", sound = "taijutsu.hit_blade", edge = "item_r:3,20", draw, rest;
        private int color = 0xDCEBFF, dust = -1;

        private Builder(String id) {
            this.id = id;
        }

        /** 組み込みの4つだけが使う、決まった通信番号 */
        Builder net(int n) { net = n; return this; }

        /** 組み込みの型をそっくり借りる。このあと書いた手・間・音・色だけが差し替わる */
        public Builder like(MeleeStyle s) {
            family = s.family;
            ground.putAll(s.ground);
            air = s.air;
            sprint = s.sprint;
            launcher = s.launcher;
            slam = s.slam;
            charged = s.charged;
            opener = s.opener;
            sheath = s.sheath;
            forms.putAll(s.forms);
            timing = s.timing;
            hooks = s.hooks;
            whoosh = s.whoosh;
            sound = s.sound;
            edge = s.edge;
            draw = s.draw;
            rest = s.rest;
            color = s.color;
            return this;
        }

        /** 決め手の選び方だけを組み込みの型に合わせる */
        public Builder family(MeleeStyle s) { family = s.family; return this; }
        /** 納刀と抜き打ちをしない（{@link #like} で借りた物を外す） */
        public Builder bareBlade() { opener = null; sheath = null; forms.remove(Kamae.IAI); return this; }
        /** 構えの中身（刀の型だけ）。中段を書けば、その型は構えを替えられるようになる */
        public Builder form(Kamae k, Form f) { forms.put(k, f); return this; }

        /** 地上の連撃。最後は {@link MeleeMove#finish} にする */
        public Builder ground(MeleeMove... chain) { ground.put(MeleeDir.STAND, List.of(chain)); return this; }
        /** 前へ / 後ろへ動きながら打った時の枝。何手目かは枝を移っても続く */
        public Builder ground(MeleeDir d, MeleeMove... chain) { ground.put(d, List.of(chain)); return this; }
        /** 空中の連撃。続きは {@link #slam} が締める */
        public Builder air(MeleeMove... chain) { air = List.of(chain); return this; }
        public Builder slam(MeleeMove m) { slam = m; return this; }
        public Builder sprint(MeleeMove m) { sprint = m; return this; }
        /** しゃがみ攻撃 */
        public Builder launcher(MeleeMove m) { launcher = m; return this; }
        /** 長押し攻撃 */
        public Builder charged(MeleeMove m) { charged = m; return this; }
        /** 抜き打ち: 得物を納めて間を置いた後の、地上の一打目。clip=納める時の見得（しばらく打たなければ流す） */
        public Builder iai(MeleeMove m, String clip) { opener = m; sheath = clip; return this; }
        public Builder timing(Timing t) { timing = t; return this; }
        public Builder timing(int first, int interval, int finish, int zanshin) { timing = new Timing(first, interval, finish, zanshin); return this; }
        public Builder hooks(MeleeHooks h) { hooks = h; return this; }
        /** 大きいほど先に選ばれる。組み込みの型は 0、既定は 10 */
        public Builder priority(int p) { priority = p; return this; }
        public Builder item(ItemLike... items) {
            // 登録が済む前に書かれることがあるので、比べる時に引く
            return when(s -> {
                for (ItemLike i : items) if (s.is(i.asItem())) return true;
                return false;
            });
        }
        public Builder tag(TagKey<Item> tag) { return when(s -> s.is(tag)); }
        public Builder when(Predicate<ItemStack> p) {
            Predicate<ItemStack> old = match;
            match = s -> old.test(s) || !s.isEmpty() && p.test(s);
            return this;
        }
        /** 素手・当てはまる型の無い物 */
        Builder bare() { match = s -> true; priority = -100; return this; }
        /** 拳足で打つ型（手の物は打撃に使わない） */
        public Builder unarmed() { armed = false; whoosh = null; sound = null; edge = "hand_r"; return this; }
        /** 道具でもある物。敵が近い時だけ攻撃になる */
        public Builder tool() { always = false; return this; }
        public Builder whoosh(String s) { whoosh = s; return this; }
        public Builder sound(String s) { sound = s; return this; }
        public Builder edge(String s) { edge = s; return this; }
        public Builder color(int rgb) { color = rgb; return this; }
        /** 叩きつけた時に上がる煙の色（墨なら薄墨）。決めなければ足元の土の色 */
        public Builder dust(int rgb) { dust = rgb; return this; }
        /** 見得: 手に取った時 / 戦い終えた時に流すクリップ */
        public Builder flourish(@Nullable String draw, @Nullable String rest) { this.draw = draw; this.rest = rest; return this; }

        public MeleeStyle build() { return new MeleeStyle(this); }
    }
}
