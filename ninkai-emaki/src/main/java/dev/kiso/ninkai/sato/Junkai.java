package dev.kiso.ninkai.sato;

import dev.kiso.ninkai.entity.Shinobi;
import dev.kiso.ninkai.entity.ai.Act;
import dev.kiso.ninkai.entity.ai.Acts;
import dev.kiso.ninkai.entity.ai.Steps;
import dev.kiso.ninkai.world.SettlementRecord;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

/**
 * 里の忍の巡回。通りを歩き、辻で立ち止まり、ときに屋根へ跳び上がって町を見渡す。屋根から屋根へ渡り、また降りてくる。
 * 門番は持ち場に立つ（{@link dev.kiso.ninkai.entity.ai.CampGoal} の見張り）。
 */
final class Junkai extends Goal {
    private static final double AYUMI = 0.62;
    private final SatoShinobi me;
    private int wait, tries, roofs;
    private float gaze;
    @Nullable private Vec3 to;

    Junkai(SatoShinobi me) {
        this.me = me;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return me.home() != null && me.yaku() == Yaku.NINJA && me.mood() == Shinobi.Mood.CALM && me.getTarget() == null;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        wait = 20 + me.getRandom().nextInt(60);
        gaze = me.getYRot();
        to = null;
    }

    @Override
    public void stop() {
        me.getNavigation().stop();
        me.setPosture(Shinobi.Posture.STAND);
    }

    @Override
    public void tick() {
        if (me.acting()) return;
        if (to != null) {
            walk();
            return;
        }
        Kurashi.halt(me);
        look();
        if (--wait > 0) return;
        me.setPosture(Shinobi.Posture.STAND);
        RandomSource r = me.getRandom();
        boolean high = high();
        if (high ? roofs < 3 && r.nextInt(5) < 2 : r.nextInt(100) < 34) {
            Vec3 roof = roof();
            if (roof != null) {
                me.act(Acts.leap(me, roof, 1.1, null));
                roofs++;
                rest(true);
                return;
            }
        }
        if (high) {
            Vec3 down = down();
            Act a = down == null ? null : Acts.leap(me, down, 0.9, null);
            if (a != null) me.act(a);
            else me.getNavigation().moveTo(me.home().getX() + 0.5, me.home().getY(), me.home().getZ() + 0.5, AYUMI);
            roofs = 0;
            rest(false);
            wait = 24;
            return;
        }
        to = next();
        tries = 0;
        if (to == null) rest(false);
    }

    private void rest(boolean high) {
        RandomSource r = me.getRandom();
        wait = high ? 150 + r.nextInt(260) : 40 + r.nextInt(110);
        gaze = r.nextFloat() * 360F;
        if (high) me.setPosture(Shinobi.Posture.WATCH);
    }

    private void walk() {
        double dx = to.x - me.getX(), dz = to.z - me.getZ();
        if (dx * dx + dz * dz < 2.2) {
            to = null;
            me.getNavigation().stop();
            rest(false);
            return;
        }
        if (me.getNavigation().isDone() && me.tickCount % 10 == 0 && (++tries > 7 || !me.getNavigation().moveTo(to.x, to.y, to.z, AYUMI))) {
            to = null;
            rest(false);
        }
    }

    /** ゆっくり左右へ目を配る */
    private void look() {
        float yaw = gaze + 70F * Mth.sin(me.tickCount * 0.035F);
        Vec3 v = me.getEyePosition().add(Vec3.directionFromRotation(high() ? 14F : 3F, yaw).scale(9));
        me.getLookControl().setLookAt(v.x, v.y, v.z, 5F, 20F);
        if (Math.abs(Mth.wrapDegrees(yaw - me.yBodyRot)) > 50F) Steps.turn(me, me.position().add(Vec3.directionFromRotation(0, yaw).scale(3)), 3F);
    }

    /** 屋根や塀の上に居るか */
    private boolean high() {
        return me.home() != null && me.getY() - me.home().getY() > 2.4 && Steps.ground(me, me.position().add(0, 0.2, 0), 0, 0.6) != null;
    }

    /** 次に見回る辻。里の主な地点と戸口から */
    @Nullable
    private Vec3 next() {
        SettlementRecord s = me.sato();
        BlockPos h = me.home();
        List<BlockPos> of = new ArrayList<>();
        if (s != null) {
            s.points().values().forEach(of::add);
            s.basho().forEach(b -> {
                if (b.kind().equals("kado")) of.add(b.pos());
            });
        }
        of.removeIf(p -> p.distSqr(h) > 60 * 60 || p.distSqr(me.blockPosition()) < 64);
        RandomSource r = me.getRandom();
        Vec3 at = of.isEmpty() ? Vec3.atBottomCenterOf(h).add(r.nextInt(25) - 12, 0, r.nextInt(25) - 12) : Vec3.atBottomCenterOf(of.get(r.nextInt(of.size()))).add(r.nextInt(5) - 2, 0, r.nextInt(5) - 2);
        return Steps.ground(me, at, 2, 4);
    }

    /** 跳んで届く、空の見える屋根 */
    @Nullable
    private Vec3 roof() {
        RandomSource r = me.getRandom();
        Vec3 best = null;
        double score = 0;
        for (int i = 0; i < 22; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = 3.5 + r.nextDouble() * 6;
            Vec3 at = new Vec3(Mth.floor(me.getX() + Math.cos(a) * d) + 0.5, me.getY() + 8, Mth.floor(me.getZ() + Math.sin(a) * d) + 0.5);
            Vec3 v = Steps.ground(me, at, 0, 9.5);
            if (v == null || !me.level().canSeeSky(BlockPos.containing(v).above())) continue;
            double h = v.y - me.home().getY(), up = v.y - me.getY();
            if (h < 3 || h > 14 || up > 7 || up < -3) continue;
            if (!Steps.clear(me, me.position().add(0, 1.8 + Math.max(0, up), 0), v.add(0, 1.8, 0))) continue;
            if (Steps.arc(me.position(), v, 1.1) == null) continue;
            double w = h + r.nextDouble() * 5;
            if (w > score) {
                score = w;
                best = v;
            }
        }
        return best;
    }

    /** 降りる先。通りの高さで、開けた所 */
    @Nullable
    private Vec3 down() {
        RandomSource r = me.getRandom();
        for (int i = 0; i < 26; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = 3 + r.nextDouble() * 7;
            Vec3 v = Steps.ground(me, me.position().add(Math.cos(a) * d, 1, Math.sin(a) * d), 0, 16);
            if (v == null || v.y > me.getY() - 2 || Math.abs(v.y - me.home().getY()) > 5 || !me.level().canSeeSky(BlockPos.containing(v))) continue;
            if (Steps.arc(me.position(), v, 0.9) != null) return v;
        }
        return null;
    }
}
