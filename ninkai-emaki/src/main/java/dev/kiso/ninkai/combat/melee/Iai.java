package dev.kiso.ninkai.combat.melee;

import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 居合腰の溜め。息の輪が閉じ、閉じきった所で鯉口が鳴る。鳴ったその時に離せば「澄んだ」一太刀になる（{@link #CLEAR}）。
 * 逃しても息は {@link #BREATH} tick ごとに巡る。放つ形は三つ: その場の一文字・前へ抜ける・跳んだ相手への昇り。
 */
public final class Iai {
    /** 初めの一息と、二息めからの長さ */
    public static final int FIRST = 24, BREATH = 20;
    /** 鯉口の音の前後で許すずれ。遅れは通信の分だけ甘い */
    private static final int EARLY = 2, LATE = 4;
    /** {@link MeleeSwing#data} に入る印: 澄んだ一太刀 */
    static final Object CLEAR = new Object();

    private Iai() {}

    static void breathe(LivingEntity who) {
        // params = [初めの一息, 次からの一息]
        Fx.on(who, "melee/iai_iki").dir(who.getLookAngle()).params(FIRST, BREATH).range(40).send();
    }

    /** 溜めに入ってからの tick が、鯉口の鳴る時と合っているか */
    static boolean clear(int held) {
        if (held < FIRST - EARLY) return false;
        int off = (held - FIRST + EARLY) % BREATH;
        return off <= EARLY + LATE;
    }

    /** どの居合か。上の相手（または見上げている）→昇り、前へ踏み出している・遠い→抜け、ほかは一文字 */
    static MeleeMove pick(LivingEntity who, MeleeStyle style, MeleeMove standing, MeleeDir dir) {
        MeleeStyle.Form f = style.form(Kamae.IAI);
        List<MeleeMove> more = f == null ? List.of() : f.extra();
        if (more.size() < 2) return standing;
        LivingEntity foe = Targets.inView(who, more.get(0).track, 45);
        double up = foe == null ? -who.getXRot() / 40.0 : (foe.getY() - who.getY() - 0.7) / 0.6;
        if (up >= 1 && (foe == null || foe.distanceToSqr(who) < 64)) return more.get(1);
        double gap = foe == null ? 0 : Math.sqrt(foe.distanceToSqr(who));
        boolean ahead = dir == MeleeDir.FORWARD;
        if (who instanceof ServerPlayer p && !ahead) {
            Vec3 v = p.getKnownMovement(), look = Vec3.directionFromRotation(0, p.getYRot());
            ahead = v.x * look.x + v.z * look.z > 0.07;
        }
        return ahead && who.onGround() || gap > 6.4 ? more.get(0) : standing;
    }

    static void release(@Nullable MeleeSwing s, boolean clear) {
        if (s == null || !clear) return;
        s.data = CLEAR;
        // 世界が息を止め、白い線が一本だけ走る。params = [当たるまで, 形(0=一文字 1=抜け 2=昇り)]
        int kind = s.move.anim.endsWith("nuke") ? 1 : s.move.anim.endsWith("nobori") ? 2 : 0;
        Fx.on(s.who, "melee/iai_kiwami").dir(s.aim).params(s.hitAt, kind).range(80).send();
        NkSounds.play(s.who, "sword.kiwami", 1F, 1F);
    }
}
