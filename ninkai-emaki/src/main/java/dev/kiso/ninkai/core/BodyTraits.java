package dev.kiso.ninkai.core;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 着ている物が、体の働きをわずかに変えるための窓口（サーバー側）。属性({@link NkAttributes})で表せない物だけを置く。
 * 登録は起動時に一度。値はそのつど尋ねられるので、装備を替えればすぐに変わる。
 */
public final class BodyTraits {
    @FunctionalInterface
    public interface Trait {
        /** 倍率なら 1、足し算なら 0 が「何もしない」 */
        float of(LivingEntity who);
    }

    @FunctionalInterface
    public interface Deflected {
        void on(LivingEntity who, Vec3 spot);
    }

    private static final List<Trait> STAMINA = new CopyOnWriteArrayList<>(), MIDARE = new CopyOnWriteArrayList<>(), PARRY = new CopyOnWriteArrayList<>();
    private static final List<Deflected> DEFLECTED = new CopyOnWriteArrayList<>();

    private BodyTraits() {}

    /** スタミナの減り方の倍率 */
    public static void stamina(Trait t) {
        STAMINA.add(t);
    }

    /** 乱れの溜まり方の倍率 */
    public static void midare(Trait t) {
        MIDARE.add(t);
    }

    /** 弾きの受付に足す tick */
    public static void parry(Trait t) {
        PARRY.add(t);
    }

    /** 弾きが決まった時に呼ばれる */
    public static void onDeflect(Deflected d) {
        DEFLECTED.add(d);
    }

    public static float staminaCost(LivingEntity who) {
        return product(STAMINA, who);
    }

    public static float midareGain(LivingEntity who) {
        return product(MIDARE, who);
    }

    public static int parryWindow(LivingEntity who) {
        float v = 0F;
        for (Trait t : PARRY) v += t.of(who);
        return Math.round(v);
    }

    public static void deflected(LivingEntity who, Vec3 spot) {
        for (Deflected d : DEFLECTED) d.on(who, spot);
    }

    private static float product(List<Trait> l, LivingEntity who) {
        float v = 1F;
        for (Trait t : l) v *= t.of(who);
        return v;
    }
}
