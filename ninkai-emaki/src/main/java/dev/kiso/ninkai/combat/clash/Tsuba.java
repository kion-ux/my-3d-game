package dev.kiso.ninkai.combat.clash;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.HitStop;
import dev.kiso.ninkai.combat.Later;
import dev.kiso.ninkai.combat.WorldLeftovers;
import dev.kiso.ninkai.combat.melee.Melee;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * 鍔迫り合い: 二合目の斬り結びで二人とも引かなければ、刃を噛み合わせて押し合う（サーバー側）。
 * 朱の円相が刃の交わる所へ三度すぼまり、すぼまりきった拍で攻撃を押した方が押し勝つ。必ず 36 tick で終わり、その後 10 秒は起きない。
 *
 * <p>拍の判定はサーバーで行い、押した合図が届くまでの遅れは、サーバーが測った往復の分だけ差し引く。一拍に数えるのは最初の一押しだけで、連打は効かない。
 */
public final class Tsuba {
    /** 拍（tick）。クリップ {@code tsuba} の体を入れる所と同じ */
    public static final int[] BEATS = {14, 24, 32};
    private static final int END = 36, BAR = 200;
    private static final double GAP = 2.25;
    private static final Map<LivingEntity, Lock> LOCKS = WorldLeftovers.track(new WeakHashMap<>());
    private static final Map<LivingEntity, Long> PRESSED = new WeakHashMap<>();

    private static final class Lock {
        final LivingEntity a, b;
        final long start;
        final int[] score = new int[2];
        final int[] done = {-1, -1};
        final float[] health;
        boolean over;

        Lock(LivingEntity a, LivingEntity b, long start) {
            this.a = a;
            this.b = b;
            this.start = start;
            health = new float[]{a.getHealth(), b.getHealth()};
        }
    }

    private Tsuba() {}

    public static boolean locked(LivingEntity e) {
        Lock l = LOCKS.get(e);
        return l != null && !l.over && e.level().getGameTime() - l.start <= END + 2;
    }

    /** 競り合いが始まってからの tick。競り合っていなければ -1 */
    public static int clock(LivingEntity e) {
        return locked(e) ? (int) (e.level().getGameTime() - LOCKS.get(e).start) : -1;
    }

    /** 攻撃ボタン。競り合いの中なら拍として受け取り true */
    public static boolean press(LivingEntity who) {
        long now = who.level().getGameTime();
        PRESSED.put(who, now);
        if (!locked(who)) return false;
        Lock l = LOCKS.get(who);
        int side = l.a == who ? 0 : 1;
        float t = now - l.start - Kiri.latency(who);
        int beat = -1;
        for (int i = 0; i < BEATS.length; i++) if (i > l.done[side] && t > BEATS[i] - 7) beat = i;
        if (beat < 0 || t > BEATS[beat] + 5) return true;
        l.done[side] = beat;
        float off = Math.abs(t - BEATS[beat]);
        score(l, side, off <= 2F ? 2 : off <= 4F ? 1 : 0);
        return true;
    }

    private static void score(Lock l, int side, int grade) {
        l.score[side] += grade;
        LivingEntity who = side == 0 ? l.a : l.b, foe = side == 0 ? l.b : l.a;
        if (!(who.level() instanceof ServerLevel level)) return;
        Vec3 at = Kiri.spot(l.a, l.b);
        Vec3 to = Vec3Util.flat(foe.position().subtract(who.position()), who.getLookAngle());
        Fx.at(level, "clash/tsuba_oshi", at).dir(to).entity(who).target(foe).params(grade, Clash.matter(who).ordinal()).range(40).send();
        NkSounds.play(level, at, grade == 2 ? Clash.matter(who) == Clash.Matter.STEEL ? "hajiki.hagane_4" : "hajiki.te_4" : grade == 1 ? "hajiki.uke_hagane" : "hajiki.ashi", grade == 2 ? 0.9F : 0.55F, 1F, 0.02F);
    }

    /** 引かずに打ち続けているか。人は斬り結んだ後に押したか、打ち合いの頭は度胸しだい */
    static boolean wants(LivingEntity e, long since) {
        if (e instanceof Player) {
            Long p = PRESSED.get(e);
            return p != null && p > since || Melee.holding(e);
        }
        ExchangeBrain b = ExchangeBrain.get(e);
        return b != null && !(e instanceof ExchangeBrain.Body) && b.rank() != Rank.GENIN && e.getRandom().nextFloat() < 0.75F;
    }

    /** 競り合いに入る。続けては起きない */
    public static boolean begin(ServerLevel level, LivingEntity a, LivingEntity b) {
        long now = level.getGameTime();
        Midare x = Midare.of(a), y = Midare.of(b);
        if (x.tsubaBar > now || y.tsubaBar > now || !Kiri.standing(a) || !Kiri.standing(b) || a.isPassenger() || b.isPassenger() || Math.abs(a.getY() - b.getY()) > 0.6) return false;
        x.tsubaBar = y.tsubaBar = now + BAR;
        x.attackLock = y.attackLock = now + END + 2;
        Lock l = new Lock(a, b, now);
        LOCKS.put(a, l);
        LOCKS.put(b, l);
        NkAnim.play(a, "tsuba");
        NkAnim.play(b, "tsuba");
        Fx.at(level, "clash/tsuba", Kiri.spot(a, b)).dir(Vec3Util.flat(b.position().subtract(a.position()), a.getLookAngle())).entity(a).target(b).params(Clash.matter(a).ordinal()).range(48).send();
        NkSounds.play(level, Kiri.spot(a, b), Clash.matter(a) == Clash.Matter.STEEL ? "hajiki.tsubazeri" : "hajiki.ashi", 1F, 1F);
        for (LivingEntity e : new LivingEntity[]{a, b}) {
            ExchangeBrain brain = ExchangeBrain.get(e);
            if (brain != null) brain.crossed(END + 12);
        }
        Later.repeat(level, 0, i -> tick(level, l, i + 1));
        return true;
    }

    private static boolean tick(ServerLevel level, Lock l, int t) {
        if (l.over) return false;
        LivingEntity a = l.a, b = l.b;
        boolean gone = !a.isAlive() || !b.isAlive() || a.isRemoved() || b.isRemoved() || a.level() != level || b.level() != level;
        // 誰かに傷つけられた・抜け出した時は、勝ち負けなしで解ける
        if (gone || a.getHealth() < l.health[0] - 0.01F || b.getHealth() < l.health[1] - 0.01F || a.distanceToSqr(b) > 11 || Kimete.inside(a) || Kimete.inside(b)) {
            release(l);
            if (!gone) {
                NkAnim.stop(a, "tsuba");
                NkAnim.stop(b, "tsuba");
                Fx.on(a, "clash/tsuba_toke").target(b).range(64).send();
            }
            return false;
        }
        Vec3 mid = a.position().add(b.position()).scale(0.5), to = Vec3Util.flat(b.position().subtract(a.position()), a.getLookAngle());
        hold(a, mid.add(to.scale(-GAP / 2)), to);
        hold(b, mid.add(to.scale(GAP / 2)), to.scale(-1));
        for (int i = 0; i < BEATS.length; i++) {
            if (t != BEATS[i]) continue;
            for (int s = 0; s < 2; s++) {
                LivingEntity e = s == 0 ? a : b;
                if (e instanceof Player) continue;
                ExchangeBrain brain = ExchangeBrain.get(e);
                float skill = brain == null ? 0.4F : brain.rank().deflect(), roll = e.getRandom().nextFloat();
                l.done[s] = i;
                score(l, s, roll < skill * 0.8F ? 2 : roll < 0.4F + skill * 0.6F ? 1 : 0);
            }
        }
        if (t < END) return true;
        int d = l.score[0] - l.score[1];
        release(l);
        if (d == 0) {
            NkAnim.play(a, "kiri_tsuyoi");
            NkAnim.play(b, "kiri_tsuyoi");
            Fx.at(level, "clash/kiri", Kiri.spot(a, b)).dir(to).entity(a).target(b).params(3, Clash.matter(a).ordinal(), 2).range(64).send();
            NkSounds.play(level, mid.add(0, 1.2, 0), Clash.matter(a) == Clash.Matter.STEEL ? "hajiki.kirimusubi" : "hajiki.kirimusubi_te", 1F, 0.9F);
            Kiri.part(level, a, b, true);
        } else if (d > 0) win(level, a, b, to);
        else win(level, b, a, to.scale(-1));
        return false;
    }

    private static void release(Lock l) {
        l.over = true;
        LOCKS.remove(l.a, l);
        LOCKS.remove(l.b, l);
        long now = l.a.level().getGameTime();
        Midare.of(l.a).attackLock = Midare.of(l.b).attackLock = now + 2;
    }

    private static void hold(LivingEntity e, Vec3 at, Vec3 look) {
        Vec3 d = at.subtract(e.position());
        HitStop.set(e, new Vec3(Mth.clamp(d.x * 0.5, -0.3, 0.3), Math.min(0, e.getDeltaMovement().y), Mth.clamp(d.z * 0.5, -0.3, 0.3)));
        if (e instanceof Player) return;
        float yaw = (float) (Mth.atan2(-look.x, look.z) * Mth.RAD_TO_DEG);
        e.setYRot(yaw);
        e.yBodyRot = yaw;
        e.setYHeadRot(yaw);
    }

    private static void win(ServerLevel level, LivingEntity who, LivingEntity foe, Vec3 to) {
        long now = level.getGameTime();
        NkAnim.play(who, "tsuba_kachi");
        Clash.stance(foe, Clash.Act.RECOIL_STRONG, Quarter.LEFT_UP, 1F);
        Vec3 at = Kiri.spot(who, foe);
        Fx.at(level, "clash/tsuba_kachi", at).dir(to).entity(who).target(foe).params(Clash.matter(who).ordinal()).range(56).send();
        NkSounds.play(level, at, Clash.matter(who) == Clash.Matter.STEEL ? "hajiki.tsuyoi_hagane" : "hajiki.tsuyoi", 1F, 1F);
        HitStop.apply(level, 3, who, foe);
        Midare.of(foe).attackLock = now + 26;
        Midare.of(who).attackLock = now + 7;
        ExchangeBrain b = ExchangeBrain.get(foe);
        if (b != null) b.parried(true);
        Later.run(level, 3, () -> Kiri.slide(level, foe, to, true));
        Midare.add(foe, foe instanceof Player ? 35F : 45F, who);
    }
}
