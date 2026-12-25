package dev.kiso.ninkai.client.combat.melee;

import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.melee.MeleeMove;
import dev.kiso.ninkai.combat.melee.MeleeStyle;
import dev.kiso.ninkai.combat.melee.MeleeStyles;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** いま振られている1手（クライアント側）。止め(ヒットストップ)の間は時計も止まる */
public final class MeleeCut {
    @FunctionalInterface
    public interface Painter {
        /** @param age 動き出しからの tick（端数つき。当たりは {@link #hit}） */
        void render(FxDraw d, float age);
    }

    public final FxContext fx;
    public final LivingEntity who;
    public final MeleeStyle style;
    public final MeleeMove move;
    /** 当たるまでの tick */
    public final int hit;
    /** 連撃の何手目か（1始まり） */
    public final int step;
    /** 気を纏うか・溜めの深さ・クリップの再生の速さ */
    public final boolean chi;
    public final float charge, speed;
    /** 軌跡の色（気を纏えば系統の色） */
    public final int color;
    int age;
    /** 途中で止められた（斬り結び・決め手への踏み込み）者。それまでに振り始めた軌跡は、そこで消える */
    private static final java.util.Map<LivingEntity, Integer> STOPPED = new java.util.WeakHashMap<>();
    private static int count;
    private final int serial = ++count;

    static void stop(LivingEntity e) {
        STOPPED.put(e, count);
    }

    private MeleeCut(FxContext c, LivingEntity who, MeleeStyle style) {
        fx = c;
        this.who = who;
        this.style = style;
        hit = Math.max(1, (int) c.param(0, 3));
        step = Math.max(1, (int) c.param(2, 1));
        move = style.move((int) c.param(4, 0));
        chi = c.param(5, 0) > 0;
        charge = c.param(6, 0);
        speed = Math.max(0.1F, c.param(7, 1));
        color = chi ? c.color(style.color) : style.color;
    }

    @Nullable
    static MeleeCut of(FxContext c) {
        MeleeStyle s = MeleeStyles.byNet((int) c.param(1, 0));
        return c.entity() instanceof LivingEntity e ? new MeleeCut(c, e, s == null ? MeleeStyles.GOU : s) : null;
    }

    /** 端数つきの経過 tick */
    public float age(float partial) {
        return age + (CombatState.stiff(who) ? 0F : partial);
    }

    /** 振っているのが自分で、一人称か */
    public boolean own() {
        Minecraft mc = Minecraft.getInstance();
        return who == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
    }

    /** 体の中心（胸の高さ） */
    public Vec3 chest(float partial) {
        return who.getPosition(partial).add(0, who.getBbHeight() * 0.68, 0);
    }

    /** 当たりの after tick 後まで、毎フレーム描く */
    public FxNode draw(int after, Painter p) {
        // 止めの分だけ長めに生かしておき、終わりは age で決める
        return fx.draw(hit + after + 8, (d, t, a) -> {
            float now = age(d.partial());
            if (serial > STOPPED.getOrDefault(who, 0) && now <= hit + after) p.render(d, now);
        });
    }
}
