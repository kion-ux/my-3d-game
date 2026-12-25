package dev.kiso.ninkai.entity.ai;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.entity.Shinobi;
import dev.kiso.ninkai.entity.Shinobi.Posture;
import dev.kiso.ninkai.item.NkItems;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.EnumSet;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * 野営の暮らし: 火にあたる・串を焼く・話す・刃を研ぐ、縄張りを回る、見張りに立つ、眠る。
 * 火を囲む者は席を離し、隣と違うことをする。物音がすれば手を止めて耳を澄ます（{@link Senses} が怪しむ手前の合図）。
 */
public final class CampGoal extends Goal {
    /** 火のまわりの席 */
    public record Seat(Vec3 at, Posture doing) {}

    private enum Task {
        FIRE(Posture.SIT), GRILL(Posture.GRILL), TALK(Posture.TALK), WHET(Posture.WHET), SLEEP(Posture.SLEEP), WATCH(Posture.WATCH), ROUND(Posture.STAND);

        final Posture posture;

        Task(Posture p) {
            posture = p;
        }

        boolean byFire() {
            return ordinal() <= WHET.ordinal();
        }
    }

    private final Shinobi me;
    private Task task = Task.ROUND;
    private int time, still, leg, hush, beat;
    private float gaze;
    @Nullable private Vec3 spot, watch;
    @Nullable private BlockPos fire;
    private int searched = -1000;

    public CampGoal(Shinobi me) {
        this.me = me;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return me.home() != null && me.mood() == Shinobi.Mood.CALM && me.getTarget() == null;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        time = 0;
        hush = 0;
    }

    @Override
    public void stop() {
        me.getNavigation().stop();
        rise();
    }

    private void rise() {
        spot = null;
        me.seat = null;
        me.setPosture(Posture.STAND);
        me.drawWeapon();
    }

    private void choose() {
        RandomSource r = me.getRandom();
        rise();
        leg = 0;
        still = 0;
        time = 500 + r.nextInt(900);
        boolean night = me.level().isNight();
        task = switch (me.post()) {
            case "fire" -> pastime();
            case "watch" -> Task.WATCH;
            case "patrol" -> Task.ROUND;
            case "sleep" -> night ? Task.SLEEP : pastime();
            default -> {
                int n = r.nextInt(100);
                yield n < (night ? 60 : 45) ? pastime() : n < 85 ? Task.ROUND : Task.WATCH;
            }
        };
        if (task.byFire()) {
            fire();
            if (fire == null) {
                if (task == Task.WHET) spot = Vec3.atBottomCenterOf(me.home());
                else task = Task.ROUND;
            } else {
                spot = seat();
                if (spot == null) task = Task.ROUND;
                else me.seat = new Seat(spot, task.posture);
            }
        }
        if (task == Task.WATCH || task == Task.SLEEP) spot = Vec3.atBottomCenterOf(me.home());
        if (task == Task.WATCH) {
            watch = outward();
            beat = 0;
        }
    }

    /** 火のそばの過ごし方。もう誰かがしていることは避ける */
    private Task pastime() {
        List<Shinobi> others = me.comrades(10);
        Task best = Task.FIRE;
        double most = -1;
        for (Task t : new Task[] {Task.FIRE, Task.GRILL, Task.TALK, Task.WHET}) {
            if (t == Task.WHET && me.weapon().isEmpty()) continue;
            double w = 0.25 + me.getRandom().nextDouble();
            boolean company = false;
            for (Shinobi s : others) {
                if (s.seat == null) continue;
                company = true;
                if (s.seat.doing() == t.posture) w *= 0.12;
            }
            if (t == Task.TALK && !company) continue;
            if (w > most) {
                most = w;
                best = t;
            }
        }
        return best;
    }

    /** 焚き火の輪で、ほかの者からいちばん離れた席。肩が触れるほど詰まっているなら座らない */
    @Nullable
    private Vec3 seat() {
        Vec3 c = Vec3.atBottomCenterOf(fire), best = null;
        List<Shinobi> others = me.comrades(12);
        double from = me.getRandom().nextDouble() * Math.PI * 2, most = 0;
        for (int i = 0; i < 22; i++) {
            double a = from + i * Math.PI * 2 / 11, radius = i < 11 ? 3.05 : 2.5;
            Vec3 v = Steps.ground(me, c.add(Math.cos(a) * radius, 0, Math.sin(a) * radius), 1.6, 2);
            if (v == null || Math.abs(v.y - c.y) > 1.2 || !Steps.clear(me, v.add(0, 1.1, 0), c.add(0, 1.1, 0))) continue;
            double gap = 5;
            for (Shinobi s : others) gap = Math.min(gap, (s.seat != null ? s.seat.at() : s.position()).distanceTo(v));
            // 広く空いた所を好むが、いつも真向かいとは限らない
            double w = gap < 2.2 ? 0 : gap + me.getRandom().nextDouble() * 0.9 - (i < 11 ? 0 : 1.5);
            if (w > most) {
                most = w;
                best = v;
            }
        }
        return best;
    }

    private void fire() {
        if (me.tickCount - searched < 600 && fire != null && me.level().getBlockState(fire).is(BlockTags.CAMPFIRES)) return;
        searched = me.tickCount;
        fire = BlockPos.findClosestMatch(me.home(), 12, 4, p -> me.level().hasChunkAt(p) && me.level().getBlockState(p).is(BlockTags.CAMPFIRES)).orElse(null);
    }

    /** 見張る向き。火に背を向け、火が無ければ据えられた時の向き */
    private Vec3 outward() {
        if (watch != null) return watch;
        fire();
        Vec3 h = Vec3.atBottomCenterOf(me.home());
        return h.add((fire != null ? Steps.flat(h.subtract(Vec3.atBottomCenterOf(fire))) : Steps.flat(me.getLookAngle())).scale(12));
    }

    @Override
    public void tick() {
        if (hush()) return;
        if (--time <= 0) choose();
        if (task == Task.ROUND) round();
        else settle();
    }

    /** 気配を感じて手を止める。座った者は背を伸ばして耳を澄まし、立つ者は足を止めて体ごと向く。何も無ければ、息をついて元へ戻る */
    private boolean hush() {
        Vec3 at = me.senses.last();
        if (at != null && me.notice() >= 0.10F && !me.dull() && task != Task.SLEEP) {
            if (hush == 0) {
                NkSounds.play(me, "people.kinu", 0.55F, 1F);
                if (me.posture().seated()) me.setPosture(Posture.LISTEN);
            }
            hush = 30;
        } else if (hush == 0) return false;
        else if (--hush == 0) {
            me.voice("breath", 0.45F);
            if (me.posture() == Posture.LISTEN) me.setPosture(task.posture);
            return false;
        }
        me.getNavigation().stop();
        Steps.still(me);
        if (at != null) {
            me.getLookControl().setLookAt(at.x, at.y + 1.4, at.z, 5F, 20F);
            if (!me.posture().seated()) Steps.turn(me, at, 2.5F);
        }
        return true;
    }

    private void settle() {
        if (spot == null) {
            time = 0;
            return;
        }
        if (me.posture() == Posture.STAND) {
            if (me.position().distanceToSqr(spot) > (task.byFire() ? 0.2 : 0.55)) {
                if (me.getNavigation().isDone() && !me.getNavigation().moveTo(spot.x, spot.y, spot.z, 0.6) || ++still > 400) time = 0;
                if (me.position().distanceToSqr(spot) < 2.2) me.getMoveControl().setWantedPosition(spot.x, spot.y, spot.z, 0.5);
                return;
            }
            me.getNavigation().stop();
            Steps.still(me);
            if (task == Task.GRILL) me.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(NkItems.DANGO.get()));
            else if (task != Task.WHET && task != Task.WATCH) me.sheathe();
            me.setPosture(task.posture);
            still = 0;
            gaze = 0;
            return;
        }
        still++;
        me.getNavigation().stop();
        Steps.still(me);
        if (task == Task.WATCH) {
            watch();
            return;
        }
        RandomSource r = me.getRandom();
        Vec3 f = fire != null ? Vec3.atCenterOf(fire) : me.position().add(me.getLookAngle());
        if (fire != null && still % 100 == 0 && !me.level().getBlockState(fire).is(BlockTags.CAMPFIRES)) {
            time = 0;
            return;
        }
        // 火へ真っすぐではなく、少し斜に座る
        float slant = task == Task.WHET ? 34F : task == Task.TALK ? -24F : 0F;
        Vec3 d = f.subtract(me.position()).yRot(slant * net.minecraft.util.Mth.DEG_TO_RAD);
        Steps.turn(me, me.position().add(d), 8F);
        if (task == Task.SLEEP) {
            if (still % 90 == 40) me.voice("sleep", 0.4F);
            return;
        }
        // 話す者がいれば、時おりそちらへ顔を向ける
        Shinobi near = still % 160 > (task == Task.TALK ? 40 : 110) ? me.comrades(7).stream().filter(s -> s.seat != null && (task == Task.TALK || s.posture() == Posture.TALK)).findFirst().orElse(null) : null;
        if (near != null) me.getLookControl().setLookAt(near, 5F, 20F);
        else me.getLookControl().setLookAt(f.x, f.y - (task == Task.WHET ? 0.6 : 0), f.z, 5F, 20F);
        switch (task) {
            case WHET -> {
                if (still % 26 == 8) NkSounds.play(me, "people.togi", 0.55F, still / 26 % 2 == 0 ? 1F : 1.08F);
            }
            case GRILL -> {
                if (still % 40 == 20 && fire != null) ((ServerLevel) me.level()).sendParticles(ParticleTypes.SMOKE, (me.getX() + f.x * 2) / 3, me.getY() + 0.9, (me.getZ() + f.z * 2) / 3, 1, 0.05, 0.05, 0.05, 0.002);
                if (still % 110 == 60) NkSounds.play(me, "people.kinu", 0.3F, 1.1F);
            }
            case TALK -> {
                if (still % 300 == 190) me.voice("warai", 0.5F);
                else if (still % 300 == 44) me.voice("hm", 0.4F);
            }
            default -> {
                if (r.nextInt(420) == 0) me.voice(r.nextInt(3) == 0 ? "hm" : "breath", 0.5F);
            }
        }
    }

    /** 見張り: 向きを決めて眺め、手をかざし、あくびをし、二つの立ち所を行き来する */
    private void watch() {
        if (watch == null) return;
        RandomSource r = me.getRandom();
        if (still % 62 == 1) {
            float old = gaze;
            for (int i = 0; i < 4 && Math.abs(gaze - old) < 25; i++) gaze = (r.nextFloat() - 0.5F) * 150F;
            int n = r.nextInt(me.level().isNight() ? 5 : 9);
            if (still > 60 && n == 0) me.yawn();
            else if (n >= 3) NkAnim.play(me, "teki_kazasu");
        }
        Vec3 out = Steps.flat(watch.subtract(me.position())).yRot(-gaze * net.minecraft.util.Mth.DEG_TO_RAD), eye = me.getEyePosition();
        if (!me.dull()) {
            me.getLookControl().setLookAt(eye.x + out.x * 8, eye.y - 0.3, eye.z + out.z * 8, 5F, 20F);
            // 目が先に行き、体はあとから追う
            if (still % 62 > 10) Steps.turn(me, me.position().add(Steps.flat(watch.subtract(me.position())).yRot(-gaze * 0.7F * net.minecraft.util.Mth.DEG_TO_RAD)), 2.4F);
        }
        if (still > 190 && !me.dull()) {
            // 持ち場の端から端へ
            Vec3 h = Vec3.atBottomCenterOf(me.home()), side = Steps.side(Steps.flat(watch.subtract(h)));
            still = 0;
            beat++;
            if (beat % 2 == 0) spot = h;
            else {
                Vec3 v = null;
                for (double w = 5; w >= 3 && v == null; w -= 1) {
                    for (int s : new int[] {1, -1}) {
                        v = Steps.ground(me, h.add(side.scale(w * s)), 1, 1.2);
                        if (v != null && Steps.clear(me, h.add(0, 0.6, 0), v.add(0, 0.6, 0))) break;
                        v = null;
                    }
                }
                if (v == null) return;
                spot = v;
            }
            me.setPosture(Posture.STAND);
        }
    }

    /** 家のまわりを、角ごとに立ち止まりながら回る */
    private void round() {
        if (still > 0) {
            if (--still > 0) {
                float yaw = me.yBodyRot + 55F * (float) Math.sin(still * 0.07);
                Vec3 v = me.getEyePosition().add(Vec3.directionFromRotation(3, yaw).scale(8));
                me.getLookControl().setLookAt(v.x, v.y, v.z, 6F, 20F);
                return;
            }
        }
        if (!me.getNavigation().isDone()) return;
        leg++;
        double a = me.getId() * 1.7 + leg * 0.95, rad = 8 + me.getRandom().nextInt(7);
        Vec3 h = Vec3.atBottomCenterOf(me.home());
        Vec3 v = Steps.ground(me, h.add(Math.cos(a) * rad, 0, Math.sin(a) * rad), 5, 7);
        if (v == null || !me.getNavigation().moveTo(v.x, v.y, v.z, 0.6)) return;
        if (leg > 1) still = 30 + me.getRandom().nextInt(50);
    }
}
