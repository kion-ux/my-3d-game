package dev.kiso.ninkai.entity.ai;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.entity.Shinobi;
import dev.kiso.ninkai.entity.Shinobi.Mood;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.EnumSet;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

/** 怪しい気配を確かめる・見失った相手を探す。見つからなければ元の暮らしへ戻る */
public final class SearchGoal extends Goal {
    private final Shinobi me;
    private int time, look, legs;
    private float gaze;
    private Vec3 goal;

    public SearchGoal(Shinobi me) {
        this.me = me;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return me.getTarget() == null && (me.mood() == Mood.WARY || me.mood() == Mood.SEARCH || me.mood() == Mood.FIGHT || me.mood() == Mood.FLEE);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        if (me.mood() != Mood.WARY) me.setMood(Mood.SEARCH);
        time = 0;
        // 怪しんだだけなら、まずその場で耳を澄ます
        look = me.mood() == Mood.WARY ? 34 : 4;
        legs = me.mood() == Mood.WARY ? 1 : 4;
        goal = me.senses.last();
        gaze = me.getYRot();
        me.getNavigation().stop();
        Steps.still(me);
        if (me.mood() == Mood.WARY) NkAnim.play(me, "teki_ayashimu");
    }

    @Override
    public void tick() {
        time++;
        Vec3 seen = me.senses.last();
        if (look > 0) {
            look--;
            if (seen != null && time < 34) {
                // 目が先、体があとから向く
                me.getLookControl().setLookAt(seen.x, seen.y + 1.4, seen.z, 12F, 20F);
                if (time > 7) Steps.turn(me, seen, 5F);
                if (time == 8) NkSounds.play(me, "people.kinu", 0.5F, 0.9F);
                gaze = me.getYRot();
            }
            else {
                // 左右をゆっくり見回す
                float yaw = gaze + 65F * (float) Math.sin(time * 0.075);
                Vec3 v = me.getEyePosition().add(Vec3.directionFromRotation(4, yaw).scale(6));
                me.getLookControl().setLookAt(v.x, v.y, v.z, 7F, 20F);
            }
            if (look == 0) {
                if (legs-- <= 0) {
                    me.calm();
                    return;
                }
                walk(seen);
            }
            return;
        }
        if (me.getNavigation().isDone() || goal != null && me.position().distanceToSqr(goal) < 3 || time > 900) {
            me.getNavigation().stop();
            gaze = me.getYRot();
            look = 40 + me.getRandom().nextInt(30);
        }
    }

    private void walk(Vec3 seen) {
        Vec3 base = seen != null ? seen : me.position();
        goal = base;
        if (legs < 3 && me.mood() == Mood.SEARCH) {
            for (int i = 0; i < 6; i++) {
                Vec3 v = Steps.ground(me, base.add((me.getRandom().nextDouble() - 0.5) * 14, 0, (me.getRandom().nextDouble() - 0.5) * 14), 4, 6);
                if (v != null) {
                    goal = v;
                    break;
                }
            }
        }
        if (!me.getNavigation().moveTo(goal.x, goal.y, goal.z, me.mood() == Mood.WARY ? 0.62 : 0.95)) look = 30;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void stop() {
        me.getNavigation().stop();
    }
}
