package dev.kiso.ninkai.item.scroll;

import dev.kiso.ninkai.item.NkComponents;
import dev.kiso.ninkai.item.NkItems;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

/**
 * 忍術の巻物を作る・読む・くじ引きする窓口。宝箱・店・師匠・敵の落とし物はここを使う。
 * <pre>{@code
 * JutsuScrolls.of(jutsu)                                                       // その術の巻物
 * JutsuScrolls.random(random, List.of(School.KATON), JutsuRank.E, JutsuRank.C, 0)  // 火遁のE〜Cから1本
 * JutsuScrolls.random(random, null, JutsuRank.E, JutsuRank.S, level)           // 全系統から、忍レベルに見合う等級を中心に
 * }</pre>
 */
public final class JutsuScrolls {
    /** 等級の出やすさ。上の等級ほど珍しい */
    private static final float[] WEIGHT = {10F, 8F, 5F, 2.6F, 0.9F, 0.2F};

    private JutsuScrolls() {}

    public static ItemStack of(Jutsu jutsu) {
        return of(jutsu.id());
    }

    public static ItemStack of(ResourceLocation id) {
        ItemStack s = new ItemStack(NkItems.JUTSU_MAKIMONO.get());
        s.set(NkComponents.JUTSU, id);
        return s;
    }

    public static ItemStack torn(JutsuRank rank, int count) {
        ItemStack s = new ItemStack(NkItems.YABURE_MAKIMONO.get(), count);
        s.set(NkComponents.RANK, rank);
        return s;
    }

    /** 巻物に記された術。白紙・この世界に無い術なら null */
    @Nullable
    public static Jutsu jutsu(ItemStack stack) {
        ResourceLocation id = stack.get(NkComponents.JUTSU);
        return id == null ? null : NkJutsu.REGISTRY.get(id);
    }

    public static JutsuRank rank(ItemStack stack) {
        return stack.getOrDefault(NkComponents.RANK, JutsuRank.E);
    }

    /** 条件に合う術をすべて返す。schools が null か空なら秘伝を除く全系統。秘伝は名指しした時だけ */
    public static List<Jutsu> pool(@Nullable Collection<School> schools, JutsuRank min, JutsuRank max) {
        List<Jutsu> out = new ArrayList<>();
        for (Jutsu j : NkJutsu.REGISTRY) {
            if (schools == null || schools.isEmpty() ? j.school().secret() : !schools.contains(j.school())) continue;
            if (j.rank().ordinal() >= min.ordinal() && j.rank().ordinal() <= max.ordinal()) out.add(j);
        }
        return out;
    }

    /**
     * 術をひとつ引く。
     *
     * @param level 0より大きければ、その忍レベルで読める等級とひとつ上を厚く、それより上をごく稀にする
     */
    @Nullable
    public static Jutsu pick(RandomSource random, @Nullable Collection<School> schools, JutsuRank min, JutsuRank max, int level) {
        List<Jutsu> pool = pool(schools, min, max);
        // その系統の術がまだ世に無い時は、ほかの系統から。宝箱を空振りにしない
        if (pool.isEmpty()) pool = pool(null, min, max);
        for (int r = min.ordinal() - 1; r >= 0 && pool.isEmpty(); r--) pool = pool(null, JutsuRank.values()[r], max);
        float total = 0F;
        for (Jutsu j : pool) total += weight(j.rank(), level);
        float r = random.nextFloat() * total;
        for (Jutsu j : pool) {
            r -= weight(j.rank(), level);
            if (r <= 0F) return j;
        }
        return pool.isEmpty() ? null : pool.get(pool.size() - 1);
    }

    private static float weight(JutsuRank rank, int level) {
        float w = WEIGHT[rank.ordinal()];
        if (level <= 0) return w;
        int reach = 0;
        for (JutsuRank r : JutsuRank.values()) if (level >= r.level) reach = r.ordinal();
        int over = rank.ordinal() - reach;
        return over <= 0 ? w * (1F + rank.ordinal() * 0.5F) : over == 1 ? w * 0.6F : w * 0.08F;
    }

    /** 巻物を1本引く。該当する術がひとつも無ければ白紙の巻物 */
    public static ItemStack random(RandomSource random, @Nullable Collection<School> schools, JutsuRank min, JutsuRank max, int level) {
        Jutsu j = pick(random, schools, min, max, level);
        return j == null ? new ItemStack(NkItems.HAKUSHI_MAKIMONO.get()) : of(j);
    }
}
