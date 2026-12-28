package dev.kiso.ninkai.entity.yasha.tamao;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Later;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.melee.MeleeHooks;
import dev.kiso.ninkai.combat.melee.MeleeMove;
import dev.kiso.ninkai.combat.melee.MeleeSwing;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.mixin.input.ServerFlyingAccess;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/**
 * 手筒「宵花火」。溜めて放つと、向いている方へ火の粉の柱。溜めるほど長く太く、三段目の終わりには「ハネ」が鳴る。
 * 噴いている間、撃った者は逆へ押される。空中で真下へ噴けば、そのまま上がってゆく（押す力は、見せる側がその人の手元でかける）。
 */
public final class Tedutsu implements MeleeHooks {
    /** 溜めの段が上がる時 */
    public static final int[] DAN = {5, 18, 34};
    /** 噴く長さ・ハネの鳴る時（噴きはじめから） */
    public static final int FUKU = 24, HANE = 27;
    /** 段ごとの、柱の長さと太さ・一度の傷・押し返す力 */
    public static final float[] NAGASA = {6.5F, 8.5F, 11}, FUTOSA = {0.7F, 1.0F, 1.5F}, OSU = {0.105F, 0.125F, 0.15F};
    private static final float[] KIZU = {0.30F, 0.38F, 0.48F};

    private static final Map<LivingEntity, Integer> HELD = new WeakHashMap<>();

    @Override
    public void onCharge(LivingEntity who, int ticks) {
        if (ticks == 0) HELD.remove(who);
        for (int i = 0; i < DAN.length; i++) if (ticks == DAN[i]) {
            HELD.put(who, i);
            Fx.on(who, "yasha/tama/tedu_tame").params(i).range(48).send();
            NkSounds.play(who, "yasha.tama.tedu_tame", 0.8F, 0.9F + 0.14F * i);
        }
    }

    @Override
    public void onStart(MeleeSwing s) {
        Integer d = HELD.remove(s.who);
        s.data = s.move.kind == MeleeMove.Kind.CHARGED ? (d == null ? 0 : d) : null;
    }

    @Override
    public void onHit(MeleeSwing s, LivingEntity target, Hit.Result result) {
        if (s.move.isFinisher()) target.igniteForTicks(60);
    }

    @Override
    public void onStrike(MeleeSwing s) {
        if (!(s.data instanceof Integer d)) return;
        LivingEntity who = s.who;
        float base = (float) who.getAttributeValue(Attributes.ATTACK_DAMAGE);
        Fx.on(who, "yasha/tama/tedu").params(d, FUKU).range(72).send();
        Later.repeat(s.level, 0, i -> {
            if (!who.isAlive() || i > HANE) return false;
            who.fallDistance = 0;
            if (who instanceof ServerPlayer p) ((ServerFlyingAccess) p.connection).ninkai$aboveGroundTicks(0);
            Vec3 f = who.getLookAngle(), m = who.getEyePosition().add(0, -0.35, 0);
            if (i < FUKU) {
                if (!(who instanceof ServerPlayer)) who.push(-f.x * 0.05, 0, -f.z * 0.05);
                if (i % 4 == 0) for (LivingEntity t : Targets.capsule(who, s.level, m.add(f.scale(0.8)), m.add(f.scale(NAGASA[d])), FUTOSA[d]))
                    if (Targets.lineOfSight(s.level, m, t)) Hit.by(who).weapon(s.weapon).damage(base * KIZU[d]).dir(f).style(Hit.Style.LIGHT).knockback(0.12).fire(50).every("tedutsu", 4).apply(t);
                return true;
            }
            if (i == HANE && d == 2) {
                // ハネ: 底が抜けて、残りの火薬が足元で鳴る
                Fx.on(who, "yasha/tama/tedu_hane").pos(m.add(f.scale(1.2))).params(3.4F).range(72).send();
                for (LivingEntity t : Targets.sphere(who, s.level, m.add(f.scale(1.2)), 3.4)) Hit.by(who).weapon(s.weapon).damage(base * 1.5F).from(m).style(Hit.Style.HEAVY).knockback(1.0).launch(0.5).fire(80).apply(t);
            }
            return true;
        });
    }

    @Override
    public void afterStrike(MeleeSwing s, List<LivingEntity> struck) {
        if (s.move.isFinisher() && s.data == null) Fx.on(s.who, "yasha/tama/tedu_shime").range(48).send();
    }
}
