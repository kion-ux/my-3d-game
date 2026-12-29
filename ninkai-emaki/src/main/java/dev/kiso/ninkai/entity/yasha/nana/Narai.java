package dev.kiso.ninkai.entity.yasha.nana;

import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.entity.yasha.Hoshi;
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaStatus;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;

/** 七つの習い。人が危ない時に、つい使う応え方。北斗の星が一つずつ受け持つ */
public enum Narai {
    /** 弾く・跳ぶ・瞬歩・滑り込み・術・受ける・押す（打ち込む） */
    HAJIKU("hajiku", 0.21F), TOBU("tobu", 0.26F), SHUNPO("shunpo", 0.25F), SUBERU("suberu", 0.30F), JUTSU("jutsu", 0.34F), UKERU("ukeru", 0.22F), OSU("osu", 0.075F);

    static final Narai[] ALL = values();
    public static final int KAZU = 7;
    public final String id;
    /** 一度使った時の、星の翳り */
    final float omosa;

    Narai(String id, float omosa) {
        this.id = id;
        this.omosa = omosa;
    }

    public static Narai at(int i) {
        return ALL[Math.floorMod(i, KAZU)];
    }

    /** 受け持つ星 */
    public Hoshi hoshi() {
        return Hoshi.at(ordinal());
    }

    /** 見取り。どの習いを、どれだけ見られたか */
    static final class Mitori {
        private static final int KIERU = 360;
        private final float[] kage = new float[KAZU];
        private final int[] kieta = new int[KAZU];

        /** 使った。@return 今、見取られたか */
        boolean tsukau(Narai n, float k) {
            if (kieta[n.ordinal()] > 0) return false;
            for (int i = 0; i < KAZU; i++) if (i != n.ordinal()) kage[i] = Math.max(0, kage[i] - n.omosa * k * 0.30F);
            return (kage[n.ordinal()] += n.omosa * k) >= 1;
        }

        void kesu(Narai n) {
            kage[n.ordinal()] = 1;
            kieta[n.ordinal()] = KIERU;
        }

        void okosu(Narai n) {
            kage[n.ordinal()] = kieta[n.ordinal()] = 0;
        }

        void okosu() {
            for (Narai n : ALL) okosu(n);
        }

        /** その応えは、もう知られている */
        boolean shiru(Narai n) {
            return kieta[n.ordinal()] > 0;
        }

        int kazu() {
            int n = 0;
            for (int t : kieta) if (t > 0) n++;
            return n;
        }

        /** いちばん長く消えている星。無ければ null */
        @Nullable
        Narai furui() {
            Narai o = null;
            for (Narai n : ALL) if (shiru(n) && (o == null || kieta[n.ordinal()] < kieta[o.ordinal()])) o = n;
            return o;
        }

        void tick() {
            for (int i = 0; i < KAZU; i++) {
                if (kieta[i] > 0 && --kieta[i] == 0) kage[i] = 0;
                else if (kieta[i] == 0) kage[i] = Math.max(0, kage[i] - 0.0006F);
            }
        }

        /** 0=灯る 1・2=翳る 3=消えた。二ビットずつ */
        int pack() {
            int v = 0;
            for (int i = 0; i < KAZU; i++) v |= (kieta[i] > 0 ? 3 : Mth.clamp((int) (kage[i] * 3), 0, 2)) << i * 2;
            return v;
        }
    }

    /** 人ごとの、このところの身のこなし。当たりの瞬間に「何で応えたか」を尋ねる */
    static final class Kokoroe {
        private static final int NONE = -1000;
        private final Map<ServerPlayer, int[]> at = new WeakHashMap<>();
        private int now;

        private int[] of(ServerPlayer p) {
            return at.computeIfAbsent(p, q -> {
                int[] a = new int[KAZU];
                java.util.Arrays.fill(a, NONE);
                return a;
            });
        }

        void miru(ServerPlayer p, double uki) {
            int[] a = of(p);
            MoveState m = NinjaStatus.of(p).move;
            if (m == MoveState.DASH) a[SHUNPO.ordinal()] = now;
            if (m == MoveState.SLIDE) a[SUBERU.ordinal()] = now;
            if (uki > 0.35) a[TOBU.ordinal()] = now;
            if (CombatState.guarding(p)) a[UKERU.ordinal()] = now;
        }

        void susumu() {
            now++;
        }

        void kizamu(ServerPlayer p, Narai n) {
            of(p)[n.ordinal()] = now;
        }

        /** その応えから、何 tick 経ったか */
        int kara(ServerPlayer p, Narai n) {
            return now - of(p)[n.ordinal()];
        }

        /** 当たるはずだった今、何で応えていたか。ただ離れていただけなら null */
        @Nullable
        Narai kotae(ServerPlayer p) {
            if (kara(p, HAJIKU) <= 2) return HAJIKU;
            if (kara(p, JUTSU) <= 5) return JUTSU;
            if (kara(p, SHUNPO) <= 6) return SHUNPO;
            if (kara(p, SUBERU) <= 3) return SUBERU;
            if (kara(p, TOBU) <= 1) return TOBU;
            if (kara(p, UKERU) <= 1) return UKERU;
            return null;
        }
    }
}
