package dev.kiso.ninkai.entity.yasha.nana;

import dev.kiso.ninkai.entity.yasha.YashaItems;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.phys.Vec3;

/** 名無の様子と、水の上の場所の決まりごと。両側で同じ物を見る */
public final class Nana {
    /** 水の広さ（中心から岸まで）と、足場にしてよい広さ */
    public static final double MIZU = 24, BA = 19;
    /** 北斗の形。升の真ん中を 0 とした、右と前（一つの升の幅が約 4） */
    public static final double[][] HOKUTO = {{1.75, 2.08}, {2.25, -0.75}, {-1.58, -1.75}, {-2.42, 0.42}, {-5.58, 1.08}, {-8.25, 1.92}, {-11.25, 0.08}};
    /** 名無の足元に映る、七つの習いの星。場の中心からの右と前 */
    public static final double HABA = 0.78;

    /** 打ち合いの動き。映った姿へ、番号で知らせる */
    public static final String[] UCHI = {"kesa", "gyaku", "mawari", "hiji", "ashi", "otoshi", "tsuki", "age", "keri", "tsukami"};

    private Nana() {}

    /** {@code nana_kesa} → 0 */
    static int uchi(String anim) {
        for (int i = 0; i < UCHI.length; i++) if (anim.equals("nana_" + UCHI[i])) return i;
        return 0;
    }

    /** 升を c に置いた、i 番目の星の場所。mae は柄杓の口の向く方 */
    public static Vec3 hoshi(Vec3 c, Vec3 mae, double k, int i) {
        double x = HOKUTO[i][0] * k, z = HOKUTO[i][1] * k;
        return c.add(-mae.z * x + mae.x * z, 0, mae.x * x + mae.z * z);
    }

    /** p が升の中にあるか（縁から fuchi だけ内） */
    public static boolean masu(Vec3 p, Vec3 c, Vec3 mae, double k, double fuchi) {
        Vec3 d = p.subtract(c);
        double x = (-mae.z * d.x + mae.x * d.z) / k, z = (mae.x * d.x + mae.z * d.z) / k;
        for (int i = 0; i < 4; i++) {
            double[] a = HOKUTO[i], b = HOKUTO[(i + 1) % 4];
            double ex = b[0] - a[0], ez = b[1] - a[1], l = Math.hypot(ex, ez);
            if ((ex * (z - a[1]) - ez * (x - a[0])) / l * -1 < fuchi / k) return false;
        }
        return true;
    }

    /** 点 p から線分 ab までの、水の上の隔たり */
    public static double hedatari(Vec3 p, Vec3 a, Vec3 b) {
        double dx = b.x - a.x, dz = b.z - a.z, l = dx * dx + dz * dz, u = l < 1e-6 ? 0 : Math.max(0, Math.min(1, ((p.x - a.x) * dx + (p.z - a.z) * dz) / l));
        return Math.hypot(p.x - a.x - dx * u, p.z - a.z - dz * u);
    }

    /** 右手の方 */
    public static Vec3 migi(Vec3 f) {
        return new Vec3(-f.z, 0, f.x);
    }

    /**
     * 配られる手持ちの刀に刻む様子。
     *
     * @param hoshi  七つの習いの星（{@code Narai.Mitori#pack}）
     * @param nuki   刀を抜いているか
     * @param wareme 面の罅 0〜3。3 なら面は落ちている
     */
    public record Sugata(int hoshi, boolean nuki, int wareme) {
        public static final Sugata HAJIME = new Sugata(0, false, 0);

        /** 0=灯る 1・2=翳る 3=消えた */
        public int hoshi(int i) {
            return hoshi >> i * 2 & 3;
        }

        public ItemStack stack() {
            ItemStack s = YashaItems.NANASHI.toStack();
            s.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData((hoshi | (nuki ? 1 << 14 : 0) | wareme << 15) + 1));
            return s;
        }
    }

    /** 名無の様子。人の手の刀には刻まれていないので null */
    @javax.annotation.Nullable
    public static Sugata sugata(ItemStack s) {
        CustomModelData c = s.is(YashaItems.NANASHI.get()) ? s.get(DataComponents.CUSTOM_MODEL_DATA) : null;
        if (c == null || c.value() < 1) return null;
        int v = c.value() - 1;
        return new Sugata(v & 0x3FFF, (v & 1 << 14) != 0, v >> 15 & 3);
    }

    public static Sugata sugata(LivingEntity e) {
        Sugata s = sugata(e.getMainHandItem());
        return s == null ? Sugata.HAJIME : s;
    }
}
