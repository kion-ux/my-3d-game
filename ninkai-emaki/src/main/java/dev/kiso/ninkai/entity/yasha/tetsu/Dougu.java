package dev.kiso.ninkai.entity.yasha.tetsu;

import dev.kiso.ninkai.combat.clash.Clash;
import dev.kiso.ninkai.entity.yasha.YashaItems;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;

/** 笈の七つ道具。{@link #nushi} は形見の持ち主で、台詞の鍵になる */
public enum Dougu {
    NAGINATA("naginata", "yahei", 5.3, Clash.Matter.STEEL), MASAKARI("masakari", "iwamatsu", 4.8, Clash.Matter.STEEL), YARI("yari", "sayo", 5.8, Clash.Matter.STEEL),
    KUSARI("kusari", "minosuke", 7.0, Clash.Matter.STEEL), SASUMATA("sasumata", "fuji", 5.4, Clash.Matter.STEEL), KANABOU("kanabou", "genshichi", 5.0, Clash.Matter.STEEL),
    YUMI("yumi", "chiyo", 4.4, Clash.Matter.WOOD), SUDE("sude", "", 3.9, Clash.Matter.CHI);

    private static final Dougu[] ALL = values();
    /** 笈に差してある数 */
    public static final int KAZU = 7;

    public final String id, nushi;
    public final double reach;
    public final Clash.Matter matter;

    Dougu(String id, String nushi, double reach, Clash.Matter matter) {
        this.id = id;
        this.nushi = nushi;
        this.reach = reach;
        this.matter = matter;
    }

    public static Dougu at(int i) {
        return ALL[Math.floorMod(i, ALL.length)];
    }

    /** 打ちの動きの名から、使う道具（{@code tetsu_nagi_yoko} なら薙刀）。分からなければ null */
    @javax.annotation.Nullable
    public static Dougu by(String anim) {
        String[] k = {"tetsu_nagi_", "tetsu_ono_", "tetsu_yari_", "tetsu_kusari_", "tetsu_sasu_", "tetsu_bou_", "tetsu_yumi_", "tetsu_te_"};
        for (int i = 0; i < k.length; i++) if (anim.startsWith(k[i])) return ALL[i];
        return null;
    }

    /**
     * 手の中の様子。配られる手持ちの品に刻んで、見せる側へ伝える。
     *
     * @param hibi 罅 0〜3
     * @param ore  先が折れて、手元だけ残っている
     * @param tsugi 月の光で継いだ、影の得物
     * @param nashi 笈から無くなった道具（ビットごと）
     * @param muki 橋の向き（90度ごと）。後から見え始めた人の橋も、同じ向きに架かる
     */
    public record Te(Dougu dougu, int hibi, boolean ore, boolean tsugi, int nashi, int muki) {
        public static final Te KARA = new Te(SUDE, 0, false, false, 0, 0);

        int pack() {
            return dougu.ordinal() | hibi << 3 | (ore ? 1 << 5 : 0) | (tsugi ? 1 << 6 : 0) | nashi << 7 | muki << 14;
        }

        static Te unpack(int v) {
            return new Te(at(v & 7), v >> 3 & 3, (v & 1 << 5) != 0, (v & 1 << 6) != 0, v >> 7 & 127, v >> 14 & 3);
        }

        public ItemStack stack() {
            ItemStack s = YashaItems.NANATSUDOUGU.toStack();
            s.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(pack() + 1));
            return s;
        }

        /** 笈にまだ差してあるか。手にしている物は、差していない */
        public boolean aru(Dougu d) {
            return d != dougu && d != SUDE && (nashi & 1 << d.ordinal()) == 0;
        }
    }

    /** 夜叉が手にしている様子。人の手の「七つ道具」には刻まれていないので null */
    @javax.annotation.Nullable
    public static Te te(ItemStack s) {
        CustomModelData c = s.is(YashaItems.NANATSUDOUGU.get()) ? s.get(DataComponents.CUSTOM_MODEL_DATA) : null;
        return c == null || c.value() < 1 ? null : Te.unpack(c.value() - 1);
    }

    public static Te te(LivingEntity e) {
        Te t = te(e.getMainHandItem());
        return t == null ? Te.KARA : t;
    }
}
