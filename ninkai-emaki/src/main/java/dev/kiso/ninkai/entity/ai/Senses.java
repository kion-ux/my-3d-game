package dev.kiso.ninkai.entity.ai;

import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.entity.Shinobi;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.item.tool.Balls;
import dev.kiso.ninkai.jutsu.CastState;
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.sound.NkSounds;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * 気配を読む。いきなり襲いかからず、まず怪しみ、確かめ、それから刃を抜く。
 * 見えるかどうかは 距離・向き・明るさ・しゃがみ・煙 で決まり、後ろの相手は足音でだけ分かる。
 */
public final class Senses {
    private static final int STEP = 3;
    private final Shinobi me;
    private float notice;
    @Nullable private LivingEntity focus;
    @Nullable private Vec3 last;
    private int unseen;
    /** 頭を失った。次の大きな傷で退く */
    public boolean shaken;

    public Senses(Shinobi me) {
        this.me = me;
    }

    /** 最後に見た・聞いた所 */
    @Nullable
    public Vec3 last() {
        return last;
    }

    public void sawAt(LivingEntity foe) {
        focus = foe;
        last = foe.position();
        unseen = 0;
        notice = 1F;
    }

    public void heardAt(Vec3 at) {
        last = at;
    }

    public void forget() {
        notice = 0F;
        focus = null;
        last = null;
        unseen = 0;
    }

    /** 相手を見失ってからの tick */
    public int unseen() {
        return unseen;
    }

    /** e が顔の向きの側にいるか。cos は 1=真正面 0=真横 */
    public boolean facing(LivingEntity e, double cos) {
        Vec3 d = e.getEyePosition().subtract(me.getEyePosition());
        return d.lengthSqr() < 0.01 || d.normalize().dot(Vec3.directionFromRotation(0, me.getYHeadRot())) > cos;
    }

    public void tick() {
        if ((me.tickCount + me.getId()) % STEP != 0) return;
        LivingEntity t = me.getTarget();
        if (t != null) {
            chase(t);
            return;
        }
        if (me.mood() == Shinobi.Mood.FLEE) return;
        LivingEntity best = null;
        float gain = 0F;
        double reach = me.profile().temper().sight() + 6;
        for (Player p : me.level().players()) {
            if (p.distanceToSqr(me) > reach * reach || !me.hostile(p) || me.spares(p) || !Allies.canHarm(me, p)) continue;
            float g = gain(p);
            if (g > gain) {
                gain = g;
                best = p;
            }
        }
        if (me.tickCount % 24 < STEP) {
            for (LivingEntity e : me.level().getEntitiesOfClass(LivingEntity.class, me.getBoundingBox().inflate(16, 8, 16), x -> x instanceof Allies.Member && me.hostile(x) && x.isAlive())) {
                float g = gain(e) * 8;
                if (g > gain) {
                    gain = g;
                    best = e;
                }
            }
        }
        if (best != null) {
            focus = best;
            last = best.position();
            // 探している最中は、すぐに気づく
            notice += gain * STEP * (me.mood() == Shinobi.Mood.SEARCH ? 2.2F : 1F);
        } else {
            notice = Math.max(0F, notice - 0.0075F * STEP);
        }
        notice = Mth.clamp(notice, 0F, 1F);
        me.setNotice(notice);
        if (notice >= 1F && focus != null) {
            me.alarm(focus, true);
        } else if (notice > 0.3F && me.mood() == Shinobi.Mood.CALM && focus != null) {
            me.setMood(Shinobi.Mood.WARY);
            Fx.on(me, "people/utagai").send();
            NkSounds.play(me, "people.utagai", 0.6F, 1F);
            me.voice("hm", 0.7F);
        }
    }

    private void chase(LivingEntity t) {
        if (!t.isAlive() || t.level() != me.level() || t.isRemoved() || !me.hostile(t) || t.distanceToSqr(me) > 56 * 56) {
            me.lose();
            if (!t.isAlive()) me.calm();
            return;
        }
        if (sees(t)) {
            last = t.position();
            unseen = 0;
        } else unseen += STEP;
        if (unseen > 100) me.lose();
    }

    /** 今この相手が目に入っているか（向きは問わない。戦いの最中は首を振っている） */
    public boolean sees(LivingEntity e) {
        double d = e.distanceTo(me);
        if (d < 2.2) return true;
        if (e.hasEffect(MobEffects.INVISIBILITY) && d > 5 || NkEffects.has(me, MobEffects.BLINDNESS) && d > 4) return false;
        return me.hasLineOfSight(e) && !Balls.inSmoke(me.level(), e.position().add(0, 1, 0));
    }

    /** 1tick あたり、どれだけ気づくか */
    private float gain(LivingEntity e) {
        double d = e.distanceTo(me);
        float heard = hearing(e, d);
        if (d < 1.4) return Math.max(heard, 0.10F);
        double range = me.profile().temper().sight();
        boolean crouch = e.isCrouching() || e.isVisuallyCrawling() || NinjaStatus.of(e).move == MoveState.SLIDE;
        // 明るさ: 真っ暗なら 4 割の距離でしか見えない。眠っている者は見えない
        float light = 0.4F + 0.6F * Math.min(1F, me.level().getMaxLocalRawBrightness(e.blockPosition()) / 11F);
        range *= light * (crouch ? 0.55 : 1) * (e.hasEffect(MobEffects.INVISIBILITY) ? 0.12 : 1);
        if (me.posture() == Shinobi.Posture.SLEEP) range = 0;
        else if (me.posture() == Shinobi.Posture.WHET || me.posture() == Shinobi.Posture.SIT) range *= 0.75;
        if (d > range || !facing(e, me.mood() == Shinobi.Mood.CALM ? 0.42 : 0.25) || !sees(e)) return heard;
        float near = (float) (1 - d / range), centre = facing(e, 0.82) ? 1F : 0.55F;
        // 真正面で 3 ブロックなら 0.4 秒、遠くの端なら 5 秒
        return Math.max(heard, (0.010F + 0.11F * near * near) * centre * (crouch ? 0.7F : 1F));
    }

    /** 足音・術・戦いの音。後ろからでも届くが、位置が分かるだけでなかなか確信には至らない */
    private float hearing(LivingEntity e, double d) {
        if (d > 16) return 0F;
        double v = e.position().subtract(e.xOld, e.yOld, e.zOld).horizontalDistance(), reach;
        CastState c = CastState.of(e);
        if (c.phase == CastState.Phase.RELEASE || c.phase == CastState.Phase.CHANNEL) reach = 16;
        else if (CombatState.guarding(e)) reach = 5;
        else if (e.isCrouching()) reach = v > 0.02 ? 1.3 : 0;
        else if (v > 0.24) reach = 9;
        else if (v > 0.16) reach = 7;
        else reach = v > 0.03 ? 4.5 : 0;
        if (me.posture() == Shinobi.Posture.SLEEP) reach *= 0.6;
        if (d > reach) return 0F;
        return 0.012F + 0.020F * (float) (1 - d / reach);
    }
}
