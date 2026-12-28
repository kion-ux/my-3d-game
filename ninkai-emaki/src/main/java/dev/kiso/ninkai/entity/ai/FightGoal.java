package dev.kiso.ninkai.entity.ai;

import dev.kiso.ninkai.combat.Guard;
import dev.kiso.ninkai.combat.clash.ExchangeBrain;
import dev.kiso.ninkai.combat.clash.Midare;
import dev.kiso.ninkai.combat.melee.Melee;
import dev.kiso.ninkai.entity.Shinobi;
import dev.kiso.ninkai.entity.ShinobiProfile;
import dev.kiso.ninkai.entity.ShinobiProfile.Role;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.CastManager;
import dev.kiso.ninkai.jutsu.CastOptions;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuAi;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

/**
 * 忍の戦い。{@link Ring} から番をもらった者だけが斬り込み、残りは輪を描いて隙をうかがい、投げ、印を結び、術者を守る。
 * 打ち合いそのものは {@link ExchangeBrain}、跳ぶ・投げるは {@link Acts}、職能の見せ場は {@link Signatures}。
 */
public final class FightGoal extends Goal {
    private final Shinobi me;
    private final RandomSource r;
    private int castCd, throwCd, sigCd, leapCd, dashCd, perchCd, slipCd, guard, bouts, drift = 1, turn, flee, stuck;
    /** snap: かわした直後。次の一打を待たずに返す */
    private boolean opened, wasCasting, attacking, swung, snap;
    private Vec3 stuckAt = Vec3.ZERO;

    public FightGoal(Shinobi me) {
        this.me = me;
        r = me.getRandom();
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return me.getTarget() != null && me.getTarget().isAlive() && !me.held();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        if (!opened) {
            castCd = r.nextInt(24);
            throwCd = r.nextInt(12);
            sigCd = 40 + r.nextInt(70);
            perchCd = 40 + r.nextInt(100);
            leapCd = r.nextInt(16);
        }
    }

    @Override
    public void stop() {
        rest();
        Steps.still(me);
        lowerGuard();
        if (me.getTarget() == null) opened = false;
    }

    private void rest() {
        ExchangeBrain b = ExchangeBrain.get(me);
        if (b != null && b.awake()) b.leave();
        attacking = false;
    }

    @Override
    public void tick() {
        LivingEntity foe = me.getTarget();
        if (foe == null) return;
        Ring ring = Ring.of(foe);
        ring.attend(me);
        castCd--;
        throwCd--;
        sigCd--;
        leapCd--;
        dashCd--;
        perchCd--;
        slipCd--;
        if (guard > 0 && --guard == 0) lowerGuard();
        if (me.acting()) {
            if (!me.act().open()) rest();
            return;
        }
        if (me.startled()) {
            Steps.sidle(me, foe, me.position(), 0F);
            return;
        }
        if (CastManager.isBusy(me)) {
            rest();
            Steps.still(me);
            me.getNavigation().stop();
            Steps.face(me, foe.getEyePosition());
            wasCasting = true;
            return;
        }
        double d = foe.distanceTo(me);
        if (wasCasting) {
            // 撃った場所に留まらない
            wasCasting = false;
            if (d > 4 && r.nextFloat() < 0.7F) {
                me.act(Acts.dash(me, Steps.side(Steps.to(me, foe)).scale(r.nextBoolean() ? 1 : -1), 3.4, foe));
                return;
            }
        }
        if (me.mood() == Shinobi.Mood.FLEE) {
            flee(foe, d);
            return;
        }
        if (morale(foe, ring, d)) return;
        if (me.senses.unseen() > 6) {
            hunt(foe, d);
            return;
        }
        if (!opened) {
            opened = true;
            if (open(foe, ring, d)) return;
        }
        boolean alone = ring.size() <= 1;
        Role role = me.profile().role();
        boolean wants = Ring.front(me) || alone && role == Role.CASTER && castCd > 40 || d < 2.8 && alone;
        if (wants && ring.press(me)) press(foe, ring, d);
        else circle(foe, ring, d);
    }

    // ------------------------------------------------------------ 初手と退き際

    /** 初手。にらみ合わず、見つけた瞬間から攻めに入る。頭の名乗りも、動きながら */
    private boolean open(LivingEntity foe, Ring ring, double d) {
        Role role = me.profile().role();
        if (role == Role.CAPTAIN && me.introduce()) {
            Fx.on(me, "people/nanori").target(foe).params(0).range(40).send();
            me.voice("hm", 1F);
        }
        if (me.provoked() && d < 4.4) {
            // 斬られた: その場で打ち返す
            ring.seize(me);
            snap = true;
            press(foe, ring, d);
            return true;
        }
        if (role == Role.CASTER || role == Role.CAPTAIN && r.nextBoolean()) {
            castCd = 0;
            if (weave(foe, ring, d)) return true;
        }
        throwCd = Math.min(throwCd, 0);
        if (d > 6 && throwing(foe, ring, d)) return true;
        if (!Ring.front(me) || !me.onGround() || !ring.press(me)) return false;
        if (d > 5 && d < 11 && Math.abs(foe.getY() - me.getY()) < 3 && role != Role.BRUTE && r.nextFloat() < 0.6F) {
            Act a = Acts.dropStrike(me, foe);
            if (a != null) {
                leapCd = 60 + r.nextInt(50);
                me.act(a);
                return true;
            }
        }
        if (d > 3.6 && d < 9) {
            dashCd = 24 + r.nextInt(24);
            snap = true;
            me.act(Acts.dash(me, Steps.to(me, foe), Math.min(5.5, d - 1.9), foe));
            return true;
        }
        return false;
    }

    /** 斬りかかられた瞬間に、体ごとかわして裏を取る。腕の立つ者ほど何度でも */
    private boolean slip(LivingEntity foe, double d) {
        boolean now = Melee.busy(foe), fresh = now && !swung;
        swung = now;
        if (!fresh || slipCd > 0 || d > 3.9 || !me.onGround() || r.nextFloat() > me.profile().temper().dodge() * (0.55F + 0.4F * me.skill())) return false;
        slipCd = Math.round(100 - 45 * me.skill()) + r.nextInt(30);
        lowerGuard();
        rest();
        snap = true;
        dev.kiso.ninkai.mobility.Mobility.iframes(me, 7);
        Act over = me.skill() > 0.25F && r.nextFloat() < 0.4F ? Acts.vault(me, foe) : null;
        me.act(over != null ? over : r.nextFloat() < 0.25F ? Acts.backstep(me, foe) : Acts.dash(me, Steps.side(Steps.to(me, foe)).scale(r.nextBoolean() ? 1 : -1).add(Steps.to(me, foe).scale(0.75)), 2.9, foe));
        return true;
    }

    private boolean morale(LivingEntity foe, Ring ring, double d) {
        if (me.tickCount % 10 != 0) return false;
        ShinobiProfile.Temper temper = me.profile().temper();
        float left = me.getHealth() / me.getMaxHealth();
        boolean boss = me.profile().role() == Role.CAPTAIN;
        if (ring.maySmoke() && !me.fled() && !me.furious() && left < (me.senses.shaken ? 0.55F : 0.32F) && r.nextFloat() < temper.smoke() * 0.35F) {
            rest();
            ring.yield(me, 200);
            ring.smoked();
            flee = 110 + r.nextInt(60);
            me.act(Acts.smoke(me, foe));
            return true;
        }
        if (!me.cried() && d > 5 && (left < 0.6F || ring.size() == 1 || boss) && r.nextFloat() < 0.12F && me.comrades(36).stream().anyMatch(s -> s.getTarget() == null)) {
            rest();
            me.act(Acts.whistle(me, foe));
            return true;
        }
        return false;
    }

    /** 退く。息を整え、仲間のいる方へ。追いつかれれば振り向いて戦う */
    private void flee(LivingEntity foe, double d) {
        rest();
        if (--flee <= 0 || d < 3 && flee < 60) {
            me.setMood(Shinobi.Mood.FIGHT);
            return;
        }
        if (flee % 20 == 0) me.heal(me.getMaxHealth() * 0.03F);
        if (me.getNavigation().isDone() || flee % 25 == 0) {
            Vec3 away = Steps.to(foe, me);
            Vec3 goal = null;
            for (Shinobi s : me.comrades(40)) if (s.getTarget() == null && s.distanceToSqr(foe) > d * d) goal = s.position();
            if (goal == null) {
                for (int i = 0; i < 5 && goal == null; i++) goal = Steps.ground(me, me.position().add(away.yRot((r.nextFloat() - 0.5F) * (0.6F + i * 0.5F)).scale(12)), 6, 8);
            }
            if (goal != null) me.getNavigation().moveTo(goal.x, goal.y, goal.z, 1.4);
        }
        if (d > 24 && flee < 40) me.lose();
    }

    // ------------------------------------------------------------ 追う

    private void hunt(LivingEntity foe, double d) {
        rest();
        Vec3 at = me.senses.last();
        if (at == null) return;
        if (climb(foe, d)) return;
        if (me.getNavigation().isDone() || me.tickCount % 12 == 0) {
            if (me.position().distanceToSqr(at) > 4) me.getNavigation().moveTo(at.x, at.y, at.z, 1.2);
            else me.setYRot(me.getYRot() + 14);
        }
        crowdStuck(foe, d);
    }

    /** 高い所や穴の向こうの相手へ、跳んで届くなら跳ぶ */
    private boolean climb(LivingEntity foe, double d) {
        if (leapCd > 0 || !me.onGround() || !foe.onGround() || d > 15) return false;
        double up = foe.getY() - me.getY();
        if (Math.abs(up) < 1.9 && !(stuck > 1)) return false;
        for (int i = 0; i < 6; i++) {
            Vec3 at = Steps.ground(me, foe.position().add(Steps.to(foe, me).yRot((r.nextFloat() - 0.5F) * 2.4F).scale(1.6 + r.nextDouble() * 2)), 1.5, 2);
            if (at == null) continue;
            Act leap = up > 6.8 ? null : Acts.leap(me, at, 1.2, foe);
            if (leap == null) continue;
            leapCd = 50 + r.nextInt(40);
            stuck = 0;
            me.act(leap);
            return true;
        }
        leapCd = 15;
        return false;
    }

    private void crowdStuck(LivingEntity foe, double d) {
        if (me.tickCount % 20 != 0) return;
        if (me.position().distanceToSqr(stuckAt) < 0.5 && d > 4) stuck++;
        else stuck = 0;
        stuckAt = me.position();
        if (stuck < 2 || !me.onGround()) return;
        Vec3 dir = Steps.to(me, foe);
        for (int i = 0; i < 8; i++) {
            Vec3 at = Steps.ground(me, me.position().add(dir.yRot((r.nextFloat() - 0.5F) * 1.8F).scale(3.5 + r.nextDouble() * 4)), 5, 6);
            if (at == null || Steps.arc(me.position(), at, 1.4) == null) continue;
            stuck = 0;
            me.act(Acts.leap(me, at, 1.4, null));
            return;
        }
    }

    // ------------------------------------------------------------ 斬り込む

    private void press(LivingEntity foe, Ring ring, double d) {
        ExchangeBrain b = ExchangeBrain.of(me, me.rank());
        boolean open = Midare.broken(foe);
        if (b.phase() == ExchangeBrain.Phase.WATCH && slip(foe, d)) return;
        if (d < 3.6 || b.awake() && d < 5.4) {
            lowerGuard();
            me.getNavigation().stop();
            if (!snap && b.phase() == ExchangeBrain.Phase.WATCH && ring.struckAt(me)) b.hold(5);
            b.tick(foe);
            if (snap) {
                snap = false;
                b.rush(3);
            }
            me.getLookControl().setLookAt(foe, 30F, 30F);
            if (b.phase() == ExchangeBrain.Phase.ATTACK) attacking = true;
            if (b.phase() != ExchangeBrain.Phase.WATCH) {
                me.getMoveControl().strafe(0F, 0F);
                return;
            }
            if (attacking) {
                attacking = false;
                bouts++;
                if (disengage(foe, ring, b)) return;
            }
            if (--turn <= 0) {
                turn = 26 + r.nextInt(34);
                drift = -drift;
            }
            if (!open && signature(foe, ring)) return;
            me.getMoveControl().strafe((float) Mth.clamp((d - 2.4) * 0.8, -0.5, 0.7), 0.24F * drift);
            return;
        }
        rest();
        if (weave(foe, ring, d) || !open && signature(foe, ring) || climb(foe, d)) return;
        if (me.profile().role() != Role.CASTER && d > 5 && d < 10.5 && leapCd <= 0 && me.onGround() && Math.abs(foe.getY() - me.getY()) < 3 && !ring.struckAt(me) && !ring.down()) {
            leapCd = 50 + r.nextInt(60);
            if (r.nextFloat() < 0.65F) {
                Act a = Acts.dropStrike(me, foe);
                if (a != null) {
                    me.act(a);
                    return;
                }
            }
        }
        if (d > 4 && d < 8.5 && dashCd <= 0 && me.onGround() && me.hasLineOfSight(foe)) {
            dashCd = 22 + r.nextInt(30);
            // まっすぐではなく、相手の脇へ抜ける線で
            me.act(Acts.dash(me, Steps.to(me, foe).yRot((r.nextBoolean() ? 1 : -1) * 0.32F), Math.min(5, d - 2.2), foe));
            return;
        }
        if (d > 8 && throwing(foe, ring, d)) return;
        if (me.tickCount % 6 == 0 || me.getNavigation().isDone()) me.getNavigation().moveTo(foe, d > 6 ? 1.5 : 1.25);
        me.getLookControl().setLookAt(foe, 30F, 30F);
        crowdStuck(foe, d);
    }

    /** ひとしきり打ったら、番を譲って息を継ぐ。いつまでも張り付かない */
    private boolean disengage(LivingEntity foe, Ring ring, ExchangeBrain b) {
        int most = switch (me.profile().role()) {
            case CAPTAIN -> 5;
            case BRUTE -> 4;
            case GRUNT -> 3;
            default -> 2;
        };
        boolean relief = ring.relief(me);
        if (bouts < most && !(relief && ring.pressedFor(me) > 160)) return false;
        bouts = 0;
        if (!relief && r.nextFloat() < 0.4F) return false;
        b.leave();
        ring.yield(me, relief ? 44 + r.nextInt(36) : 14 + r.nextInt(14));
        if (sigCd <= 40 && me.profile().signature().equals("makibishi") && r.nextFloat() < 0.6F) {
            Act a = Signatures.make(me, foe);
            if (a != null) {
                sigCd = 260 + r.nextInt(160);
                me.act(a);
                return true;
            }
        }
        me.act(Acts.backstep(me, foe));
        return true;
    }

    // ------------------------------------------------------------ 囲む

    private double radius(Role role) {
        return switch (role) {
            case CASTER -> 10;
            case ARCHER -> 13;
            case SHADOW -> 6.6;
            default -> 5.4;
        };
    }

    private void circle(LivingEntity foe, Ring ring, double d) {
        Role role = me.profile().role();
        if (d < 3.4) {
            crowded(foe, ring, d);
            return;
        }
        rest();
        if (me.tickCount % 5 == 0) {
            if (weave(foe, ring, d) || signature(foe, ring) || climb(foe, d)) return;
            if (perchCd <= 0 && d < 16 && me.onGround() && (role == Role.SHADOW || role == Role.ARCHER || role == Role.GRUNT && r.nextInt(3) == 0)) {
                perchCd = 160 + r.nextInt(160);
                Act a = Acts.perch(me, foe);
                if (a != null) {
                    me.act(a);
                    return;
                }
            }
            if (throwing(foe, ring, d)) return;
            if (d < radius(role) - 4.5 && dashCd <= 0) {
                dashCd = 60 + r.nextInt(40);
                me.act(Acts.backstep(me, foe));
                return;
            }
        }
        // 術を練る味方がいれば、相手との間に立つ
        Shinobi weaver = Ring.front(me) ? ring.weaver(me) : null;
        double want = radius(role);
        Vec3 goal;
        if (weaver != null && weaver.distanceToSqr(foe) > 16) {
            goal = foe.position().add(Steps.to(foe, weaver).scale(3.6));
        } else {
            float gap = ring.spacing(me);
            if (--turn <= 0) {
                turn = 40 + r.nextInt(50);
                if (Math.abs(gap) > 60) drift = r.nextBoolean() ? 1 : -1;
            }
            if (Math.abs(gap) < 50) drift = gap > 0 ? 1 : -1;
            Vec3 out = Steps.to(foe, me);
            double a = Math.atan2(out.z, out.x) + Math.toRadians(drift * 16);
            goal = foe.position().add(Math.cos(a) * want, 0, Math.sin(a) * want);
            if (Steps.ground(me, new Vec3(goal.x, me.getY(), goal.z), 1.6, 2.5) == null) {
                drift = -drift;
                turn = 40;
                goal = me.position();
            }
        }
        if (d > want + 3.5) {
            if (me.tickCount % 8 == 0 || me.getNavigation().isDone()) me.getNavigation().moveTo(foe, d > want + 7 ? 1.38 : 1.1);
            me.getLookControl().setLookAt(foe, 30F, 30F);
            crowdStuck(foe, d);
        } else Steps.sidle(me, foe, goal, 1F);
    }

    /** 囲んでいる所へ踏み込まれた: 受ける・跳び退く・弾く */
    private void crowded(LivingEntity foe, Ring ring, double d) {
        ShinobiProfile.Temper temper = me.profile().temper();
        ExchangeBrain b = ExchangeBrain.of(me, me.rank());
        if (slip(foe, d)) return;
        boolean swung = Melee.busy(foe);
        if (guard <= 0 && dashCd <= 0 && (swung || d < 2.4) && r.nextFloat() < temper.dodge() * 0.5F) {
            dashCd = 40 + r.nextInt(30);
            b.leave();
            Act sig = me.profile().signature().equals("kasumi") && sigCd <= 0 ? Signatures.make(me, foe) : null;
            if (sig != null) sigCd = 170 + r.nextInt(80);
            me.act(sig != null ? sig : Acts.backstep(me, foe));
            return;
        }
        if (guard <= 0 && swung && r.nextFloat() < temper.guard() * 0.3F) {
            guard = 14 + r.nextInt(10);
            Guard.set(me, true);
        }
        b.hold(8);
        b.tick(foe);
        Steps.sidle(me, foe, foe.position().add(Steps.to(foe, me).yRot(drift * 0.3F).scale(4.6)), 1F);
    }

    private void lowerGuard() {
        guard = 0;
        if (dev.kiso.ninkai.combat.CombatState.guarding(me)) Guard.set(me, false);
    }

    // ------------------------------------------------------------ 術・忍具・見せ技

    private boolean weave(LivingEntity foe, Ring ring, double d) {
        if (castCd > 0 || !ring.mayCast() || !me.onGround()) return false;
        List<ShinobiProfile.Technique> can = new ArrayList<>();
        int sum = 0;
        float mercy = ring.mercy();
        for (ShinobiProfile.Technique x : me.techniques()) {
            Jutsu j = x.jutsu();
            if (j == null || CastManager.cooldownLeft(me, j) > 0) continue;
            if (x.range().isPresent() ? d < x.range().get().min() || d > x.range().get().max() || CastManager.isToggled(me, j) : !JutsuAi.usable(me, j, foe)) continue;
            // 駆け出しには大きな術を使わない
            if (j.rank().ordinal() > (mercy > 0.55F ? dev.kiso.ninkai.jutsu.JutsuRank.D : mercy > 0.1F ? dev.kiso.ninkai.jutsu.JutsuRank.C : dev.kiso.ninkai.jutsu.JutsuRank.S).ordinal()) continue;
            // 押し合いの距離で長い印は結ばない
            if (d < 4.5 && j.signs().size() > 1) continue;
            can.add(x);
            sum += x.weight();
        }
        if (sum == 0) {
            castCd = 10;
            return false;
        }
        Jutsu j = pick(can, sum);
        if (j == null || !me.hasLineOfSight(foe) || blocked(foe)) return false;
        ShinobiProfile.Arts arts = me.profile().arts();
        float skill = me.skill();
        Steps.face(me, foe.getEyePosition());
        rest();
        if (!CastManager.begin(me, j, CastOptions.npc().signTicks(Mth.lerp(skill, arts.sign().max(), arts.sign().min()) + 3 * mercy).power(0.75F + 0.45F * skill).charge(0.5F + 0.5F * skill).channelTicks(40))) {
            castCd = 20;
            return false;
        }
        castCd = Math.round(arts.pause().pick(r) * (1 + 0.8F * mercy));
        ring.cast();
        return true;
    }

    @Nullable
    private Jutsu pick(List<ShinobiProfile.Technique> can, int sum) {
        int n = r.nextInt(sum);
        for (ShinobiProfile.Technique x : can) if ((n -= x.weight()) < 0) return x.jutsu();
        return null;
    }

    /** 味方が射線に入っているか */
    private boolean blocked(LivingEntity foe) {
        Vec3 a = me.getEyePosition(), b = foe.getEyePosition();
        for (Shinobi s : me.comrades(foe.distanceTo(me))) if (s.getBoundingBox().inflate(0.35).clip(a, b).isPresent()) return true;
        return false;
    }

    private boolean throwing(LivingEntity foe, Ring ring, double d) {
        if (throwCd > 0 || d < 4.2 || d > 26 || !ring.mayThrow() || !me.hasLineOfSight(foe) || blocked(foe)) return false;
        Act a = Acts.archer(me) ? new Acts.Shoot(me, foe) : Acts.throwTool(me, foe);
        if (a == null) {
            throwCd = 400;
            return false;
        }
        throwCd = me.profile().arms().throwPause().pick(r);
        ring.threw();
        me.act(a);
        return true;
    }

    private boolean signature(LivingEntity foe, Ring ring) {
        if (sigCd > 0 || !ring.maySignature() || !me.onGround() || ring.struckAt(me) || me.profile().signature().equals("makibishi") || me.profile().signature().equals("kasumi")) return false;
        if (me.tickCount % 5 != 0 || r.nextInt(4) != 0) return false;
        Act a = Signatures.make(me, foe);
        if (a == null) return false;
        sigCd = 130 + r.nextInt(120);
        ring.signature();
        rest();
        me.act(a);
        return true;
    }
}
