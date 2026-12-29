package dev.kiso.ninkai.keshin;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.core.NkAttributes;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.mobility.CameraCue;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 舞納めの大技（サーバー）。絵は client.keshin の側が、同じ時刻と場所で描く */
final class KeshinMai {
    private KeshinMai() {}

    static void tick(ServerLevel level, LivingEntity who, KeshinState s, int t) {
        if (s.finale == null) return;
        switch (s.kind) {
            case MIO -> sakasa(level, who, s, t);
            case CHIHAYA -> odachi(level, who, s, t);
            case TOONARI -> yatsu(level, who, s, t);
            case IWATO -> tojime(level, who, s, t);
            case HOKUSHIN -> hoshikumi(level, who, s, t);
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

    /** 的を中心にした円柱の中の敵 */
    private static List<LivingEntity> around(ServerLevel level, LivingEntity who, Vec3 at, double r, double high) {
        return Targets.cylinder(who, level, at.add(0, -2, 0), r, high);
    }

    /** 澪「逆さ時雨」: 昇る雨が敵を爪先立ちに浮かせ、天の湖がひっくり返って叩き落とす */
    private static void sakasa(ServerLevel level, LivingEntity who, KeshinState s, int t) {
        Vec3 at = s.finale;
        if (t >= 18 && t < KeshinLogic.MAI_HIT - 1 && t % 4 == 0) hit(who, s, 0.04F).knockback(0).push(new Vec3(0, 0.16, 0)).pull(at.add(0, 1.5, 0), 0.12).silent().hitstop(0).hitstun(8).applyAll(around(level, who, at, 8, 11));
        if (t == KeshinLogic.MAI_HIT) {
            List<LivingEntity> l = around(level, who, at, 9.5, 12);
            l.forEach(LivingEntity::clearFire);
            hit(who, s, 1.20F).from(at).heavy().knockback(1.7).push(new Vec3(0, -0.6, 0)).effect(MobEffects.MOVEMENT_SLOWDOWN, 80, 1).hitstop(6).hitstun(24).unblockable().applyAll(l);
            CameraCue.shake(level, at, 1.3F, 48);
        }
    }

    /** 千早「鈴の緒断ち」: 鈴が鳴るたびに緒が一本敵を縫い、最後にすべてが一度に断たれる。拍は絵の Odachi.beat と同じ */
    private static void odachi(ServerLevel level, LivingEntity who, KeshinState s, int t) {
        Vec3 at = s.finale;
        for (int i = 0; i < 12; i++) if (t == 15 + i * 2 - (i > 6 ? (i - 6) / 2 : 0)) {
            hit(who, s, 0.025F).slash().knockback(0).pull(at.add(0, 0.4, 0), 0.14).hitstop(0).hitstun(10).applyAll(around(level, who, at, 7.5, 9));
        }
        if (t == KeshinLogic.MAI_HIT) {
            hit(who, s, 1.20F).from(at).slash().knockback(0.7).launch(1.25).hitstop(6).hitstun(26).unblockable().applyAll(around(level, who, at, 9, 11));
            CameraCue.shake(level, at, 1.2F, 48);
        }
    }

    private static final int[] BEAT = {16, 20, 24, 27, 30, 33, 35, 37};

    /** 遠鳴「遠雷八つ打ち」: 太鼓の拍ごとに雷が一歩ずつ的へ近づき、最後に八つが一度に落ちる */
    private static void yatsu(ServerLevel level, LivingEntity who, KeshinState s, int t) {
        Vec3 at = s.finale;
        for (int i = 0; i < BEAT.length; i++) if (t == BEAT[i]) {
            Vec3 d = at.subtract(who.position()).multiply(1, 0, 1), f = d.lengthSqr() < 0.01 ? Vec3.directionFromRotation(0, who.getYRot()) : d.normalize();
            double back = (7 - i) * 1.35, side = (i % 2 == 0 ? 1 : -1) * (0.7 + back * 0.28);
            Vec3 p = at.add(-f.z * side - f.x * back, 0, f.x * side - f.z * back);
            hit(who, s, 0.09F).from(p).knockback(0).pull(at, 0.12).hitstop(0).hitstun(10).applyAll(around(level, who, p, 3.2, 9));
            hit(who, s, 0).silent().knockback(0).hitstun(8).applyAll(around(level, who, at, 9, 9));
        }
        if (t == KeshinLogic.MAI_HIT) {
            hit(who, s, 1.25F).from(at).heavy().knockback(1.1).launch(0.6).stagger(30).hitstop(7).hitstun(28).unblockable().applyAll(around(level, who, at, 9.5, 12));
            CameraCue.shake(level, at, 1.4F, 56);
        }
    }

    /** 北辰「星汲み」: 柄杓が空の星を汲む間、敵は水に映った星へ足を取られる。傾けて注いだ星の滝が、三つ打つ */
    private static void hoshikumi(ServerLevel level, LivingEntity who, KeshinState s, int t) {
        Vec3 at = s.finale;
        if (t >= 18 && t < KeshinLogic.MAI_HIT - 1 && t % 4 == 0) hit(who, s, 0.03F).knockback(0).pull(at.add(0, 0.3, 0), 0.24).silent().hitstop(0).hitstun(8).applyAll(around(level, who, at, 9, 9));
        for (int i = 0; i < 3; i++) if (t == KeshinLogic.MAI_HIT + i * 9) {
            Hit h = hit(who, s, i == 2 ? 0.75F : 0.32F).from(at.add(0, 6, 0)).heavy().hitstop(i == 2 ? 7 : 3).hitstun(26).unblockable();
            (i == 2 ? h.from(at).knockback(1.2).launch(0.9) : h.knockback(0).push(new Vec3(0, -0.4, 0))).applyAll(around(level, who, at, i == 2 ? 10 : 6.5, 12));
            CameraCue.shake(level, at, i == 2 ? 1.4F : 0.6F, 50);
        }
    }

    /** 磐戸「地の戸閉て」: 敵の足元が開いた戸の口になって引き込み、閉じて挟み、その上から踏む */
    private static void tojime(ServerLevel level, LivingEntity who, KeshinState s, int t) {
        Vec3 at = s.finale;
        if (t >= 14 && t < KeshinLogic.MAI_HIT - 1 && t % 4 == 2) hit(who, s, 0.03F).knockback(0).pull(at, 0.30).silent().hitstop(0).hitstun(8).applyAll(around(level, who, at, 9, 9));
        if (t == KeshinLogic.MAI_HIT) {
            hit(who, s, 0.75F).from(at.add(0, 4, 0)).heavy().knockback(0).push(new Vec3(0, -0.8, 0)).hitstop(7).hitstun(30).unblockable().applyAll(around(level, who, at, 8.5, 9));
            CameraCue.shake(level, at, 1.5F, 56);
        }
        if (t == 56) {
            hit(who, s, 0.60F).from(at).heavy().knockback(1.2).launch(1.0).hitstop(4).hitstun(24).unblockable().applyAll(around(level, who, at, 11, 10));
            CameraCue.shake(level, at, 1.2F, 56);
        }
    }
}
