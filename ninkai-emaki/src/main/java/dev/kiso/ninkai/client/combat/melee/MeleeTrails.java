package dev.kiso.ninkai.client.combat.melee;

import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.LivingEntity;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.combat.CombatState;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.player.LocalPlayer;

/**
 * 型の id → 軌跡の描き方。登録の無い型は共通の軌跡になる。
 * <pre>{@code MeleeTrails.register("sumizome/fude", cut -> cut.draw(8, (d, age) -> …));}</pre>
 */
public final class MeleeTrails {
    private static final Map<String, MeleeTrail> ALL = new HashMap<>();
    private static final List<MeleeCut> LIVE = new ArrayList<>();
    private static final Map<net.minecraft.world.item.Item, float[]> BLADES = new HashMap<>();
    private static final Map<java.util.function.Supplier<? extends net.minecraft.world.item.Item>, float[]> LATER = new HashMap<>();
    private static final Map<java.util.function.Supplier<? extends net.minecraft.world.item.Item>, java.util.function.Function<LivingEntity, float[]>> CHANGING = new HashMap<>();
    private static MeleeTrail common = c -> {};

    private MeleeTrails() {}

    public static void register(String style, MeleeTrail trail) {
        ALL.put(style, trail);
    }

    /** 登録の無い型に使う軌跡 */
    public static void common(MeleeTrail trail) {
        common = trail;
    }

    /** 共通の軌跡。自分の絵に重ねたい時に */
    public static MeleeTrail common() {
        return common;
    }

    /** fx "core/melee_swing" の受け口 */
    public static void play(FxContext c) {
        MeleeCut cut = MeleeCut.of(c);
        if (cut == null) return;
        LIVE.removeIf(o -> o.who == cut.who && o.age > o.hit);
        LIVE.add(cut);
        Bosom.touch(cut.who);
        Bosom.drawn(cut.who, cut.style);
        ALL.getOrDefault(cut.style.id, common).play(cut);
    }

    public static void tick() {
        for (MeleeCut c : LIVE) if (!CombatState.stiff(c.who)) c.age++;
        LIVE.removeIf(c -> c.age > c.hit + 24 || c.who.isRemoved());
    }

    public static void clear() {
        LIVE.clear();
    }

    /** 刃が噛み合って止まった。振り抜くはずだった軌跡を残さない */
    public static void stop(@Nullable net.minecraft.world.entity.Entity e) {
        if (e instanceof LivingEntity l) MeleeCut.stop(l);
        LIVE.removeIf(c -> c.who == e);
    }

    /** いま振っている手。無ければ null */
    @Nullable
    public static MeleeCut of(net.minecraft.world.entity.Entity e) {
        for (int i = LIVE.size() - 1; i >= 0; i--) if (LIVE.get(i).who == e) return LIVE.get(i);
        return null;
    }

    /** いま得物を振っているか（溜め・当たり・振り抜きまで。残心は含まない） */
    public static boolean swinging(net.minecraft.world.entity.Entity e) {
        MeleeCut c = of(e);
        return c != null && c.age <= c.hit + 7;
    }

    /** 型の刃より長い・短い品の、刃もとと刃先（握りからの px）。軌跡がその長さで引かれる */
    public static void blade(net.minecraft.world.item.Item item, float from, float to) {
        blade(item, from, to, 0F);
    }

    /** @param share 白い筋の太さ。刃渡りに対する割合（忍者刀 0.1 〜 大太刀・金砕棒 0.3）。0 なら型の重さから決める */
    public static void blade(net.minecraft.world.item.Item item, float from, float to, float share) {
        BLADES.put(item, new float[] {from, to, share});
    }

    /** MOD の組み立て中（品がまだ登録されていない時）から呼べる形。DeferredItem をそのまま渡す */
    public static void blade(java.util.function.Supplier<? extends net.minecraft.world.item.Item> item, float from, float to, float share) {
        LATER.put(item, new float[] {from, to, share});
    }

    /** 一打ごとに得物の変わる品（七つ道具）。振る人から、その時の刃を答える */
    public static void blade(java.util.function.Supplier<? extends net.minecraft.world.item.Item> item, java.util.function.Function<LivingEntity, float[]> of) {
        CHANGING.put(item, of);
    }

    @Nullable
    static float[] blade(LivingEntity who) {
        for (var e : CHANGING.entrySet()) if (who.getMainHandItem().is(e.getKey().get())) return e.getValue().apply(who);
        if (!LATER.isEmpty()) {
            LATER.forEach((k, v) -> BLADES.put(k.get(), v));
            LATER.clear();
        }
        return BLADES.get(who.getMainHandItem().getItem());
    }

    /** pos に刃を届かせたばかりの手。無ければ null（術の斬りなど） */
    @Nullable
    public static MeleeCut slashing(Vec3 pos, @Nullable net.minecraft.world.entity.Entity struck) {
        MeleeCut best = null;
        double near = 5.5 * 5.5;
        for (MeleeCut c : LIVE) {
            if (c.who == struck || !c.style.armed || Math.abs(c.age - c.hit) > 3) continue;
            double d = c.who.position().distanceToSqr(pos);
            if (d < near) {
                near = d;
                best = c;
            }
        }
        return best;
    }

    /** 地に足を据えて打つ間、本人の歩みを抑える割合（1=そのまま） */
    public static float stride(LocalPlayer p) {
        MeleeCut c = of(p);
        if (c == null || !p.onGround() || c.move.kind == dev.kiso.ninkai.combat.melee.MeleeMove.Kind.SPRINT) return 1F;
        return c.age <= c.hit + 2 ? 0.3F : c.age <= c.hit + 5 ? 0.6F : 1F;
    }

    /** 打っている間、相手がもう目の前か。前へ押し続けても体がめり込まず、拳と蹴りの間合いが残る */
    public static boolean crowding(LocalPlayer p) {
        MeleeCut c = of(p);
        if (c == null || !p.onGround() || c.age > c.hit + 8 || c.move.kind == dev.kiso.ninkai.combat.melee.MeleeMove.Kind.SPRINT) return false;
        Vec3 look = p.getLookAngle().multiply(1, 0, 1);
        if (look.lengthSqr() < 1.0E-4) return false;
        look = look.normalize();
        for (LivingEntity o : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(1.6, 0.2, 1.6), o -> o != p && o.isAlive() && o.isPickable())) {
            Vec3 to = o.position().subtract(p.position()).multiply(1, 0, 1);
            double d = to.length();
            if (d < Math.max(1.8, (o.getBbWidth() + p.getBbWidth()) * 0.5 + 0.9) && to.dot(look) > 0.6 * d) return true;
        }
        return false;
    }
}
