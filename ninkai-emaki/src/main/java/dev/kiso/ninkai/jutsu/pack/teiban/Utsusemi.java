package dev.kiso.ninkai.jutsu.pack.teiban;

import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.Defense;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.Mobility;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 忍法・空蝉。
 * 題: 斬ったのは、抜け殻だった。
 * 一秒だけ構える。そのあいだに誰かの攻撃を受けると、体は飴色の抜け殻になって割れ、中から上着を着た丸太が落ちる。
 * 術者は敵の背後（狭ければ頭上）に居る。敵は一拍、丸太の顔を見つめたまま動けない。
 * 被弾の直後に瞬身でも同じ変わり身ができる（{@link Mobility#substitute}）。この術は、先に構えておくぶん無傷で済む。
 */
public final class Utsusemi extends Jutsu {
    /** 構えの長さ・相手が呆ける長さ */
    public static final int KAMAE = 20, AKKE = 14;

    public Utsusemi(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity me = ctx.caster;
        ctx.fxOn("kamae").entity(me).params(KAMAE).range(48).send();
        ctx.sound("ninpo.utsusemi.kamae", 0.9F, 1);
        Defense.add(me, "utsusemi", KAMAE, (who, src, amount) -> {
            // 人の手による一撃だけ。火や落下では抜けない
            if (src.getEntity() == null || src.getEntity() == who || !(src.getEntity() instanceof LivingEntity teki)) return amount;
            Vec3 moto = who.position();
            if (CombatState.incapacitated(who) || !Mobility.substitute(who, teki)) return amount;
            ctx.fx("semi", moto).entity(who).target(teki).params(1).range(64).send();
            ctx.soundAt(moto.add(0, 1, 0), "ninpo.utsusemi.nugu", 1.2F, 1);
            if (ctx.isEnemy(teki)) NkEffects.apply(teki, NkEffects.STAGGER, AKKE, who);
            return Defense.EVADE;
        });
    }
}
