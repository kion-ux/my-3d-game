package dev.kiso.ninkai.entity.yasha.shino;

import dev.kiso.ninkai.combat.Defense;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.melee.Melee;
import dev.kiso.ninkai.combat.melee.MeleeHooks;
import dev.kiso.ninkai.combat.melee.MeleeMove;
import dev.kiso.ninkai.combat.melee.MeleeSwing;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.combat.Later;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 長刀「雨止み」の決め手。溜めの間に足を止めると、足元の輪が見る間に閉じて鯉口が鳴る（歩けば輪は解ける）。
 * 鳴ってから放てば、雨粒の並ぶ一本の線の上を、離れた相手まで斬る。輪が閉じる間際に正面から打たれれば、受け流してそのまま斬り返す。
 */
public final class Amayami implements MeleeHooks {
    /** 足を止めてから輪が閉じるまで（tick） */
    static final int KAI = 13;
    /** 線の届く長さ */
    static final double LONG = 10;

    private static final class Kamae {
        Vec3 at = Vec3.ZERO;
        int still;
        boolean turned;
    }

    private static final Map<LivingEntity, Kamae> NOW = new WeakHashMap<>();

    @Override
    public void onCharge(LivingEntity who, int ticks) {
        Kamae k = ticks == 0 ? new Kamae() : NOW.computeIfAbsent(who, w -> new Kamae());
        if (ticks == 0) {
            NOW.put(who, k);
            k.at = who.position();
        }
        boolean moved = who.position().subtract(k.at).horizontalDistanceSqr() > 0.0016;
        k.at = who.position();
        if (moved) {
            if (k.still > 0) Fx.on(who, "yasha/shino/wa").params(0).range(48).send();
            k.still = 0;
            return;
        }
        k.still++;
        if (k.still == 1) Fx.on(who, "yasha/shino/wa").params(KAI).range(48).send();
        if (k.still == KAI) NkSounds.play(who, "yasha.shino.koiguchi", 0.9F, 1);
        if (k.still >= KAI - 8 && k.still <= KAI + 2) Defense.add(who, "amayami", 2, (me, source, amount) -> turn(me, k, source, amount));
    }

    /** 間際の受け流し */
    private static float turn(LivingEntity who, Kamae k, DamageSource source, float amount) {
        if (k.turned) return Defense.BLOCK;
        Vec3 from = source.getSourcePosition();
        if (from == null || source.is(DamageTypeTags.BYPASSES_SHIELD)) return amount;
        Vec3 d = new Vec3(from.x - who.getX(), 0, from.z - who.getZ());
        if (d.lengthSqr() > 1.0E-4 && d.normalize().dot(Vec3.directionFromRotation(0, who.getYHeadRot())) < 0.2) return amount;
        ServerLevel level = (ServerLevel) who.level();
        k.turned = true;
        k.still = KAI;
        Fx.at(level, "core/parry", who.getEyePosition().add(who.getLookAngle().scale(0.8)).add(0, -0.25, 0)).dir(who.getLookAngle()).scale(1F).send();
        NkSounds.play(who, "buki.ukenagashi", 1F, 1F);
        Later.run(level, 1, () -> {
            if (who.isAlive()) Melee.release(who, 1F);
        });
        return Defense.BLOCK;
    }

    @Override
    public void onStart(MeleeSwing s) {
        if (s.move.kind != MeleeMove.Kind.CHARGED) return;
        Kamae k = NOW.remove(s.who);
        Fx.on(s.who, "yasha/shino/wa").params(-1).range(48).send();
        if (k == null || k.still < KAI) return;
        s.charge = 1;
        s.data = Boolean.TRUE;
        Fx.on(s.who, "yasha/shino/amayami").pos(s.who.position().add(ahead(s).scale(LONG / 2 + 0.4))).dir(ahead(s)).params(s.hitAt, (float) (LONG / 2)).range(72).send();
        NkSounds.play(s.who, "yasha.shino.tomaru", 0.6F, 1.15F);
    }

    private static Vec3 ahead(MeleeSwing s) {
        Vec3 f = s.focus != null ? s.focus.position().subtract(s.who.position()) : s.aim;
        f = new Vec3(f.x, 0, f.z);
        return f.lengthSqr() < 1.0E-4 ? Vec3.directionFromRotation(0, s.who.getYRot()) : f.normalize();
    }

    @Override
    public void afterStrike(MeleeSwing s, List<LivingEntity> struck) {
        if (s.data != Boolean.TRUE) return;
        Vec3 d = ahead(s);
        Ito line = new Ito(s.who.position().add(d.scale(LONG / 2 + 0.4)), d, 0, LONG / 2);
        // 型の届かない所まで。近い相手は、もう型の一太刀を受けている
        for (LivingEntity t : Targets.sphere(s.who, s.level, line.at(), LONG / 2 + 1.5)) {
            if (struck.contains(t) || Math.abs(t.getY() - s.who.getY()) > 2.5 || !line.crosses(t.position(), t.getBbWidth())) continue;
            Hit.by(s.who).weapon(s.weapon).damage((float) (s.who.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) * 2.4)).from(s.who.position()).dir(d).knockback(0.15).style(Hit.Style.SLASH).apply(t);
        }
    }
}
