package dev.kiso.ninkai.keshin;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.core.NkAttributes;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.mobility.CameraCue;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 舞納めの大技（サーバー）。絵は client.keshin の側が、同じ時刻と場所で描く */
final class KeshinMai {
    private KeshinMai() {}

    static void tick(ServerLevel level, LivingEntity who, KeshinState s, int t) {
        if (s.finale == null) return;
        switch (s.kind) {
            default -> byoubu(level, who, s, t);
        }
    }

    private static Hit hit(LivingEntity who, KeshinState s, float share) {
        float p = (float) NkAttributes.value(who, NkAttributes.JUTSU_POWER, 1);
        if (who instanceof net.minecraft.world.entity.player.Player q) p *= 1 + 0.012F * dev.kiso.ninkai.ninja.NinjaData.of(q).stat(dev.kiso.ninkai.ninja.NinjaStat.NIN);
        return Hit.by(who).school(s.kind.school).damage(JutsuRank.S.baseDamage * share * p);
    }

    /** 緋扇「焔屏風」: 炎の屏風が敵の後ろへ立ち、六枚が折れ畳まれて挟み込む */
    private static void byoubu(ServerLevel level, LivingEntity who, KeshinState s, int t) {
        Vec3 at = s.finale;
        List<LivingEntity> l = t >= 18 && t <= KeshinLogic.MAI_HIT ? Targets.cylinder(who, level, at.add(0, -2, 0), 9, 10) : List.of();
        if (t >= 18 && t < KeshinLogic.MAI_HIT - 1 && t % 4 == 0) hit(who, s, 0.05F).knockback(0).pull(at.add(0, 0.5, 0), 0.22).fire(40).silent().hitstop(0).hitstun(8).applyAll(l);
        if (t == KeshinLogic.MAI_HIT) {
            hit(who, s, 1.15F).from(at).heavy().knockback(1.4).launch(0.85).fire(120).hitstop(6).hitstun(24).unblockable().applyAll(l);
            CameraCue.shake(level, at, 1.3F, 48);
        }
    }
}
