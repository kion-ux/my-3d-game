package dev.kiso.ninkai.entity.yasha.kenkai;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Later;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.melee.MeleeHooks;
import dev.kiso.ninkai.combat.melee.MeleeMove;
import dev.kiso.ninkai.combat.melee.MeleeSwing;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/**
 * 大筆「硯海」の決め手「言霊」。溜めている間、穂先に字が浮かび、溜めるほど次の字へ移る（重・滑・止・燃・眠）。
 * 放つと目の前の地にその字を書き、踏んだ敵に、しばらく本当になる。
 */
public final class Kotodama implements MeleeHooks {
    private static final Moji[] JUN = {Moji.OMOI, Moji.SUBERU, Moji.TOMARU, Moji.MOERU, Moji.NEMURU};
    /** 初めの字が浮かぶまで・次の字へ移るまで */
    static final int UKABU = 6, UTSURU = 12;
    static final double HIRO = 2.9, SAKI = 3.8;
    /** 味方の字は、見せる側の足には効かない。id を負にして分ける */
    private static int serial;

    private static final Map<LivingEntity, Moji> NOW = new WeakHashMap<>();

    @Override
    public void onCharge(LivingEntity who, int ticks) {
        if (ticks == 0) NOW.remove(who);
        if (ticks < UKABU || (ticks - UKABU) % UTSURU != 0) return;
        Moji m = JUN[(ticks - UKABU) / UTSURU % JUN.length];
        NOW.put(who, m);
        Fx.on(who, "yasha/ken/hosaki").params(m.ordinal(), UTSURU).range(48).send();
        NkSounds.play(who, "yasha.ken.ten", 0.6F, 0.9F + 0.06F * m.ordinal());
    }

    @Override
    public void onStart(MeleeSwing s) {
        s.data = s.move.kind == MeleeMove.Kind.CHARGED ? NOW.remove(s.who) : null;
        if (s.data == null) NOW.remove(s.who);
    }

    @Override
    public void afterStrike(MeleeSwing s, List<LivingEntity> struck) {
        if (!(s.data instanceof Moji m)) return;
        LivingEntity who = s.who;
        ServerLevel level = s.level;
        Vec3 f = Vec3.directionFromRotation(0, who.getYRot()), p = who.position().add(f.scale(SAKI));
        double y = Targets.groundY(level, p.x, who.getY(), p.z, 2, 4);
        Vec3 at = new Vec3(p.x, Double.isNaN(y) ? who.getY() : y, p.z);
        int id = --serial;
        float base = (float) who.getAttributeValue(Attributes.ATTACK_DAMAGE);
        Fx.at(level, "yasha/ken/ji", at).entity(who).dir(f.scale(-1)).params(id, m.ordinal(), (float) HIRO, 0).range(64).send();
        int life = m == Moji.MOERU ? Moji.MOERU.life : 100;
        Later.repeat(level, Jiba.KAWAKU, i -> {
            if (!who.isAlive() || i > life) {
                Fx.at(level, "yasha/ken/kie", at).params(id, 0).range(64).send();
                return false;
            }
            if (i == 0) NkSounds.play(level, at, "yasha.ken.ji." + m.name().toLowerCase(java.util.Locale.ROOT), 1, 1);
            if (m == Moji.MOERU) {
                if (i < life) return true;
                Fx.at(level, "yasha/ken/moeru", at).params(id, (float) HIRO).range(64).send();
                for (LivingEntity t : Targets.cylinder(who, level, at, HIRO, 3)) Hit.by(who).damage(base * 2.2F).from(at).style(Hit.Style.HEAVY).knockback(0.5).launch(0.5).fire(80).effect(NkEffects.SCORCH, 100).apply(t);
                return false;
            }
            for (LivingEntity t : Targets.cylinder(who, level, at, HIRO, 3)) kiku(who, t, m, i, at, base);
            return true;
        });
    }

    private static void kiku(LivingEntity who, LivingEntity t, Moji m, int i, Vec3 at, float base) {
        switch (m) {
            case OMOI -> {
                if (i % 20 == 0) Hit.by(who).damage(base * 0.45F).from(at).style(Hit.Style.HEAVY).knockback(0).push(new Vec3(0, -0.6, 0)).effect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 30, 3).apply(t);
            }
            case SUBERU -> {
                // 踏んだ向きのまま、縁まで流される
                Vec3 v = t.getDeltaMovement().multiply(1, 0, 1), d = v.lengthSqr() > 0.0009 ? v.normalize() : t.position().subtract(at).multiply(1, 0, 1).normalize();
                t.setDeltaMovement(d.scale(0.34).add(0, t.getDeltaMovement().y, 0));
                t.hurtMarked = true;
                if (i % 24 == 0) t.addEffect(new MobEffectInstance(NkEffects.STAGGER, 22, 0, false, false, true), who);
            }
            case TOMARU -> {
                if (i % 40 == 0) t.addEffect(new MobEffectInstance(NkEffects.BOUND, 44, 0, false, false, true), who);
            }
            case NEMURU -> {
                if (i == 24) t.addEffect(new MobEffectInstance(NkEffects.SLUMBER, 80, 0, false, false, true), who);
            }
            default -> { }
        }
    }
}
