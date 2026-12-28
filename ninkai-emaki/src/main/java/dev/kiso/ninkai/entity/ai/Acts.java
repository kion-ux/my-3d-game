package dev.kiso.ninkai.entity.ai;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Later;
import dev.kiso.ninkai.combat.NkDamage;
import dev.kiso.ninkai.combat.clash.Beat;
import dev.kiso.ninkai.combat.clash.Clash;
import dev.kiso.ninkai.combat.clash.ExchangeBrain;
import dev.kiso.ninkai.combat.clash.Pattern;
import dev.kiso.ninkai.combat.clash.Quarter;
import dev.kiso.ninkai.combat.melee.MeleeStyle;
import dev.kiso.ninkai.combat.melee.MeleeStyles;
import dev.kiso.ninkai.entity.Shinobi;
import dev.kiso.ninkai.entity.ShinobiProfile;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.item.tool.Balls;
import dev.kiso.ninkai.item.tool.BallItem;
import dev.kiso.ninkai.item.tool.ThrowingItem;
import dev.kiso.ninkai.jutsu.CastManager;
import dev.kiso.ninkai.jutsu.CastState;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** どの忍も持つ身のこなし */
public final class Acts {
    private Acts() {}

    // ------------------------------------------------------------ 瞬発

    /** 地を蹴って滑る。向きは体から見て 前f 後b 左l 右r を選ぶ */
    static final class Dash extends Act {
        private static final double[] CURVE = {1.0, 0.95, 0.75, 0.5, 0.3};
        private final Vec3 dir;
        private final double speed;
        @Nullable private final LivingEntity watch;

        Dash(Shinobi me, Vec3 dir, double distance, @Nullable LivingEntity watch) {
            super(me);
            this.dir = Steps.flat(dir);
            this.speed = distance / 3.5;
            this.watch = watch;
        }

        @Override
        protected boolean tick() {
            if (t == 0) {
                if (watch != null) Steps.face(me, watch.getEyePosition());
                double yaw = me.getYRot() * Mth.DEG_TO_RAD, f = -Math.sin(yaw) * dir.x + Math.cos(yaw) * dir.z, r = Math.cos(yaw) * dir.x + Math.sin(yaw) * dir.z;
                NkAnim.play(me, Math.abs(f) >= Math.abs(r) ? f > 0 ? "dash_f" : "dash_b" : r > 0 ? "dash_l" : "dash_r");
                Fx.on(me, "move/dash").pos(me.position()).dir(dir).send();
                NkSounds.play(me, "move.dash", 0.7F, 1F);
                me.getNavigation().stop();
            }
            if (t >= CURVE.length) return false;
            // 崖の先へは出ない
            Vec3 next = me.position().add(dir.scale(speed * CURVE[t] + 0.5));
            if (me.onGround() && Steps.ground(me, next, 1.2, 4) == null && Steps.clear(me, next.add(0, 1, 0), next.add(0, -4, 0))) return false;
            me.setDeltaMovement(dir.x * speed * CURVE[t], me.getDeltaMovement().y, dir.z * speed * CURVE[t]);
            me.hasImpulse = true;
            if (watch != null) Steps.face(me, watch.getEyePosition());
            return true;
        }
    }

    public static Act dash(Shinobi me, Vec3 dir, double distance, @Nullable LivingEntity watch) {
        return new Dash(me, dir, distance, watch);
    }

    public static Act backstep(Shinobi me, LivingEntity foe) {
        return new Dash(me, Steps.to(foe, me).yRot((me.getRandom().nextFloat() - 0.5F) * 0.8F), 3.4 + me.getRandom().nextFloat(), foe);
    }

    // ------------------------------------------------------------ 跳ぶ

    /** 放物線で to へ。壁があれば一つ蹴って行く */
    static class Leap extends Act {
        protected Vec3 to;
        private final double apex;
        @Nullable protected final LivingEntity watch;
        @Nullable private Vec3 wall;
        protected int land = -1;
        private int stage, wait;

        Leap(Shinobi me, Vec3 to, double apex, @Nullable LivingEntity watch, boolean kick) {
            super(me);
            this.to = to;
            this.apex = apex;
            this.watch = watch;
            if (kick) wall = Steps.kickWall(me, to);
        }

        @Override
        protected boolean tick() {
            if (t == 0) {
                Steps.face(me, wall != null ? wall : to);
                me.getNavigation().stop();
                NkAnim.play(me, "leap_charge", 2.2F);
            }
            if (t < 4) return true;
            if (t == 4) {
                Steps.Jump j = Steps.arc(me.position(), wall != null ? wall : to, wall != null ? 0.3 : apex);
                if (j == null && wall != null) {
                    wall = null;
                    j = Steps.arc(me.position(), to, apex);
                }
                if (j == null) return false;
                NkAnim.stop(me, "leap_charge");
                go(j, wall == null && me.getRandom().nextInt(3) == 0);
                wait = j.ticks();
                stage = wall != null ? 0 : 1;
                return true;
            }
            wait--;
            if (stage == 0) {
                if (wait <= 0 || me.horizontalCollision || me.position().distanceToSqr(wall) < 0.5) {
                    Steps.Jump j = Steps.arc(me.position(), to, Math.max(0.8, apex * 0.7));
                    if (j == null) return false;
                    Vec3 out = Steps.flat(to.subtract(me.position()));
                    NkAnim.play(me, Steps.side(out).dot(Steps.flat(wall.subtract(me.position().subtract(me.getDeltaMovement())))) > 0 ? "tri_r" : "tri_l");
                    Fx.on(me, "move/wall_jump").pos(me.position().add(0, 0.6, 0)).dir(out).send();
                    NkSounds.play(me, "move.wall_jump", 0.8F, 1F);
                    Steps.face(me, to);
                    go(j, false);
                    wait = j.ticks();
                    stage = 1;
                }
                return true;
            }
            if (watch != null) Steps.face(me, watch.getEyePosition());
            flying(wait);
            if (me.onGround() && land < 0) {
                land = t;
                me.setDeltaMovement(me.getDeltaMovement().multiply(0.3, 1, 0.3));
                landed();
            }
            return land < 0 ? wait > -30 : t - land < rest();
        }

        private void go(Steps.Jump j, boolean flip) {
            Steps.jump(me, j);
            NkAnim.play(me, flip ? "air_jump" : "leap");
            Fx.on(me, "move/step_dust").pos(me.position()).dir(Steps.flat(j.velocity())).scale(1.6F).send();
            NkSounds.play(me, "move.vault", 0.7F, 1F);
            if (me.getRandom().nextInt(3) == 0) me.voice("effort", 0.55F);
        }

        /** 宙にいる間。left=着くまでの見込み */
        protected void flying(int left) {}

        protected void landed() {}

        protected int rest() {
            return 4;
        }

        @Override
        public void stop(boolean cut) {
            NkAnim.stop(me, "leap_charge");
            // 素手の落とし打ちは、落ちきるまで続く構え。ここで解かないと固まったままになる
            NkAnim.stop(me, "tai_tentsui");
        }
    }

    public static Act leap(Shinobi me, Vec3 to, double apex, @Nullable LivingEntity watch) {
        return new Leap(me, to, apex, watch, to.y - me.getY() > 2.2);
    }

    /** 頭上から斬り落とす。振りの輪が縮みきった瞬間に当たるので、弾ける */
    static final class DropStrike extends Leap {
        private final LivingEntity foe;
        private int ring;
        private boolean struck;

        DropStrike(Shinobi me, LivingEntity foe, Vec3 to) {
            super(me, to, Math.max(1.5, foe.getY() + 2.2 - Math.max(me.getY(), to.y)), foe, false);
            this.foe = foe;
        }

        private String clip() {
            MeleeStyle s = MeleeStyles.of(me);
            return s == MeleeStyles.KUNAI ? "tanto_slam" : s == MeleeStyles.HEAVY ? "oomono_slam" : s.armed ? "sword_slam" : "tai_tentsui";
        }

        @Override
        protected void flying(int left) {
            if (ring == 0 && left <= 13) {
                ring = 1;
                float natural = dev.kiso.ninkai.combat.melee.AnimTiming.hit(clip(), 5F);
                NkAnim.play(me, clip(), Mth.clamp(natural / Math.max(3, left), 0.45F, 1.8F));
                Fx.on(me, "clash/swing").dir(Steps.to(me, foe)).params(Math.max(3, left), Quarter.LEFT_UP.ordinal(), Beat.Kind.NORMAL.ordinal(), 1, Clash.matter(me).ordinal()).target(foe).range(56).send();
                me.voice("effort", 0.9F);
            }
            // 落ちる間に、少しだけ相手へ寄せる
            if (left > 2 && left < 12) {
                Vec3 d = foe.position().add(Steps.to(foe, me).scale(1.4)).subtract(me.position());
                me.setDeltaMovement(me.getDeltaMovement().add(Mth.clamp(d.x * 0.02, -0.04, 0.04), 0, Mth.clamp(d.z * 0.02, -0.04, 0.04)));
            }
        }

        @Override
        protected void landed() {
            Fx.on(me, "move/land").pos(me.position()).scale(1.2F).send();
            NkSounds.play(me, "move.land_hard", 0.8F, 1.1F);
            if (struck || foe.distanceToSqr(me) > 3.2 * 3.2 || !Allies.canHarm(me, foe)) return;
            struck = true;
            blow(me, 1.0F, 0.6).apply(foe);
        }

        @Override
        protected int rest() {
            return 12;
        }
    }

    @Nullable
    public static Act dropStrike(Shinobi me, LivingEntity foe) {
        Vec3 to = Steps.ground(me, foe.position().add(Steps.to(foe, me).scale(1.5)), 1.5, 3);
        return to == null ? null : new DropStrike(me, foe, to);
    }

    /** 頭の上を宙返りで越え、背中へ一太刀。着地してから振るので、振り向けば間に合う */
    static final class Vault extends Leap {
        private static final int WIND = 8;
        private final LivingEntity foe;

        Vault(Shinobi me, LivingEntity foe, Vec3 to) {
            super(me, to, Math.max(1.9, foe.getBbHeight() + 1.0), foe, false);
            this.foe = foe;
        }

        @Override
        protected void flying(int left) {
            if (t == 6) NkAnim.play(me, "air_jump");
        }

        @Override
        protected void landed() {
            Fx.on(me, "move/land").pos(me.position()).scale(0.7F).send();
            Steps.face(me, foe.getEyePosition());
            float natural = dev.kiso.ninkai.combat.melee.AnimTiming.hit("uchi_nagi", 5F);
            NkAnim.play(me, "uchi_nagi", Mth.clamp(natural / WIND, 0.45F, 1.8F));
            Fx.on(me, "clash/swing").dir(Steps.to(me, foe)).params(WIND, Quarter.LEFT_DOWN.ordinal(), Beat.Kind.NORMAL.ordinal(), 0, Clash.matter(me).ordinal()).target(foe).range(56).send();
        }

        @Override
        protected boolean tick() {
            boolean on = super.tick();
            if (land >= 0 && t - land == WIND && foe.distanceToSqr(me) < 3.4 * 3.4 && Allies.canHarm(me, foe)) blow(me, 0.85F, 0.4).apply(foe);
            return on;
        }

        @Override
        protected int rest() {
            return WIND + 4;
        }
    }

    @Nullable
    public static Act vault(Shinobi me, LivingEntity foe) {
        Vec3 to = Steps.ground(me, foe.position().add(Steps.to(me, foe).scale(1.9)), 1.2, 2);
        return to == null || !Steps.clear(me, me.position().add(0, 2.6, 0), to.add(0, 2.6, 0)) ? null : new Vault(me, foe, to);
    }

    /** 得物でも素手でも、いまの手に合った一撃 */
    static Hit blow(Shinobi me, float power, double knock) {
        boolean armed = MeleeStyles.of(me).armed;
        Hit h = me.strike(power).style(armed ? Hit.Style.SLASH : Hit.Style.HEAVY).knockback(knock).sound(armed ? "taijutsu.hit_blade" : "taijutsu.hit_heavy");
        if (armed) h.type(NkDamage.WEAPON).weapon(me.getMainHandItem()).color(0xF4F7FF);
        else h.school(dev.kiso.ninkai.jutsu.School.TAIJUTSU);
        return h;
    }

    // ------------------------------------------------------------ 投げる

    /** 忍具を抜いて投げる。抜く間は手が光るだけで無防備 */
    static final class Throw extends Act {
        private final LivingEntity foe;
        private final ItemStack tool;
        private final int n, wind;
        private boolean out;

        Throw(Shinobi me, LivingEntity foe, ItemStack tool, int n, int wind) {
            super(me);
            this.foe = foe;
            this.tool = tool;
            this.n = n;
            this.wind = wind;
        }

        @Override
        protected boolean tick() {
            if (t == 0) {
                me.setItemSlot(EquipmentSlot.MAINHAND, tool.copy());
                NkAnim.play(me, "throw_ready");
                Steps.still(me);
            }
            if (t <= wind) Steps.face(me, lead());
            if (t == wind) {
                NkAnim.stop(me, "throw_ready");
                NkAnim.play(me, tool.is(dev.kiso.ninkai.item.NkItems.SHURIKEN.get()) || n > 1 ? "throw_shuriken" : "throw_kunai");
            }
            if (t == wind + 3) {
                out = true;
                Steps.face(me, lead());
                if (tool.getItem() instanceof ThrowingItem item) item.volley(level(), me, InteractionHand.MAIN_HAND, n, false);
                else if (tool.getItem() instanceof BallItem) Balls.smoke(level(), me, foe.position());
            }
            if (t == wind + 5) me.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            return t < wind + 9;
        }

        /** 走る相手の少し先。腕が低いほど外す */
        private Vec3 lead() {
            double time = Math.min(14, foe.distanceTo(me) / 1.8);
            Vec3 v = foe.position().subtract(foe.xOld, foe.yOld, foe.zOld);
            float miss = 0.9F - 0.7F * me.skill();
            Vec3 at = foe.position().add(0, foe.getBbHeight() * 0.62, 0).add(v.multiply(time * 0.75, 0, time * 0.75));
            int k = me.getId() * 31 + me.tickCount / 40;
            return at.add(Math.sin(k) * miss, Math.cos(k * 1.7) * miss * 0.3, Math.sin(k * 2.3) * miss);
        }

        @Override
        public void stop(boolean cut) {
            NkAnim.stop(me, "throw_ready");
            if (!out && cut) me.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            me.drawWeapon();
        }
    }

    /** 職能の忍具から一つ選んで投げる。無ければ null */
    @Nullable
    public static Act throwTool(Shinobi me, LivingEntity foe) {
        List<ShinobiProfile.Tool> can = new ArrayList<>();
        int sum = 0;
        for (ShinobiProfile.Tool x : me.profile().arms().tools()) {
            Item it = BuiltInRegistries.ITEM.get(x.item());
            if (me.shinobiLevel() < x.level() || !(it instanceof ThrowingItem)) continue;
            can.add(x);
            sum += x.weight();
        }
        if (sum <= 0) return null;
        int r = me.getRandom().nextInt(sum);
        for (ShinobiProfile.Tool x : can) {
            if ((r -= x.weight()) >= 0) continue;
            int n = x.fan().pick(me.getRandom());
            return new Throw(me, foe, new ItemStack(BuiltInRegistries.ITEM.get(x.item())), n, Math.round((n > 1 ? 13 : 9) - 3 * me.skill()));
        }
        return null;
    }

    /** 弓を引いて射る。引き絞る音と、放つ前の一瞬の静止がある */
    static final class Shoot extends Act {
        private final LivingEntity foe;
        private final int wind;

        Shoot(Shinobi me, LivingEntity foe) {
            super(me);
            this.foe = foe;
            wind = Math.round(24 - 7 * me.skill());
        }

        @Override
        protected boolean tick() {
            if (t == 0) {
                Steps.still(me);
                me.startUsingItem(InteractionHand.MAIN_HAND);
                NkSounds.play(me, "people.yumi_hiku", 0.8F, 1F);
            }
            if (t < wind) {
                Steps.face(me, foe.getEyePosition());
                // 寄られたら射るのをやめる
                return foe.distanceToSqr(me) > 9 || t > wind - 6;
            }
            if (t == wind) {
                Steps.face(me, foe.getEyePosition());
                loose(me, foe, 1F, 0F);
            }
            return t < wind + 8;
        }

        @Override
        public void stop(boolean cut) {
            me.stopUsingItem();
        }
    }

    static boolean archer(Shinobi me) {
        return me.getMainHandItem().getItem() instanceof BowItem;
    }

    static void loose(Shinobi me, LivingEntity foe, float power, float spread) {
        me.stopUsingItem();
        ItemStack bow = me.getMainHandItem();
        AbstractArrow a = net.minecraft.world.entity.projectile.ProjectileUtil.getMobArrow(me, new ItemStack(Items.ARROW), power, bow.is(Items.BOW) ? bow : new ItemStack(Items.BOW));
        Vec3 from = me.getEyePosition().subtract(0, 0.12, 0), v = foe.position().subtract(foe.xOld, foe.yOld, foe.zOld);
        double time = from.distanceTo(foe.position()) / 2.1;
        Vec3 aim = foe.position().add(0, foe.getBbHeight() * 0.6, 0).add(v.multiply(time * 0.7, 0, time * 0.7)).subtract(from);
        double flat = aim.horizontalDistance();
        a.setPos(from);
        a.shoot(aim.x, aim.y + flat * 0.075, aim.z, 2.2F, spread + 3.2F - 2.4F * me.skill());
        a.setBaseDamage(me.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) * 0.30);
        a.pickup = AbstractArrow.Pickup.DISALLOWED;
        me.level().addFreshEntity(a);
        NkSounds.play(me, "people.yumi_hanatsu", 0.9F, 1F);
    }

    // ------------------------------------------------------------ 高みから

    /** 屋根や枝へ跳び上がり、上から投げ、頃合いを見て斬り落ちる */
    static final class Perch extends Act {
        private final LivingEntity foe;
        private final Vec3 at;
        @Nullable private Act part;
        private int volleys, wait = 10;
        private boolean up;

        Perch(Shinobi me, LivingEntity foe, Vec3 at) {
            super(me);
            this.foe = foe;
            this.at = at;
            volleys = 1 + me.getRandom().nextInt(2);
            part = new Leap(me, at, 1.1, null, true);
        }

        @Override
        protected boolean tick() {
            if (part != null) {
                if (part.step()) return true;
                part.stop(false);
                part = null;
                if (!up) {
                    up = true;
                    if (me.position().distanceToSqr(at) > 9) return false;
                }
                return volleys >= 0;
            }
            Steps.still(me);
            me.getLookControl().setLookAt(foe, 40F, 40F);
            Steps.face(me, foe.getEyePosition());
            if (--wait > 0) return true;
            double d = foe.distanceTo(me);
            if (volleys-- > 0 && d > 4 && me.hasLineOfSight(foe) && Ring.of(foe).mayThrow()) {
                part = archer(me) ? new Shoot(me, foe) : throwTool(me, foe);
                if (part != null) Ring.of(foe).threw();
                wait = 16 + me.getRandom().nextInt(16);
                return part != null;
            }
            volleys = -1;
            if (d < 10 && !archer(me) && me.hasLineOfSight(foe)) part = dropStrike(me, foe);
            return part != null;
        }

        @Override
        public void stop(boolean cut) {
            if (part != null) part.stop(cut);
        }
    }

    @Nullable
    public static Act perch(Shinobi me, LivingEntity foe) {
        Vec3 at = Steps.perch(me, foe);
        return at == null ? null : new Perch(me, foe, at);
    }

    // ------------------------------------------------------------ 退く

    /** 煙玉を足元へ叩きつけ、白い煙の中から遠くへ跳ぶ */
    static final class Smoke extends Act {
        private final LivingEntity foe;
        @Nullable private Act part;

        Smoke(Shinobi me, LivingEntity foe) {
            super(me);
            this.foe = foe;
        }

        @Override
        protected boolean tick() {
            if (part != null) {
                if (part.step()) return true;
                part.stop(false);
                return false;
            }
            if (t == 0) {
                Steps.still(me);
                Steps.face(me, foe.getEyePosition());
                NkAnim.play(me, "slam_ball");
                me.voice("effort", 0.8F);
            }
            if (t == 5) {
                Balls.smoke(level(), me, me.position(), 2.7F, 64);
                me.setFled();
            }
            if (t == 9) {
                Vec3 away = Steps.to(foe, me);
                for (float turn : new float[] {0, 0.6F, -0.6F, 1.2F, -1.2F}) {
                    Vec3 to = Steps.ground(me, me.position().add(away.yRot(turn).scale(9)), 5, 8);
                    if (to != null && Steps.arc(me.position(), to, 2) != null) {
                        part = new Leap(me, to, 2, null, false);
                        break;
                    }
                }
                me.setMood(Shinobi.Mood.FLEE);
                if (part == null) return false;
            }
            return t < 12;
        }
    }

    public static Act smoke(Shinobi me, LivingEntity foe) {
        return new Smoke(me, foe);
    }

    /** 指笛で遠くの仲間を呼ぶ */
    static final class Whistle extends Act {
        private final LivingEntity foe;

        Whistle(Shinobi me, LivingEntity foe) {
            super(me);
            this.foe = foe;
        }

        @Override
        protected boolean tick() {
            if (t == 0) {
                Steps.still(me);
                NkAnim.play(me, "teki_yubibue");
                me.setCried();
            }
            if (t == 9) {
                NkSounds.play(me, "people.yubibue", 1.6F, 1F);
                Fx.on(me, "people/yubibue").range(48).send();
                me.tell(level(), foe, 36);
            }
            return t < 22;
        }
    }

    public static Act whistle(Shinobi me, LivingEntity foe) {
        return new Whistle(me, foe);
    }

    /** 仲間の最期に、思わず一歩さがる */
    public static Act flinch(Shinobi me, LivingEntity foe) {
        return new Act(me) {
            @Override
            protected boolean tick() {
                if (t == 0) {
                    Steps.face(me, foe.getEyePosition());
                    NkAnim.play(me, "teki_hirumu");
                }
                if (t < 6) me.setDeltaMovement(Steps.to(foe, me).scale(0.14).add(0, me.getDeltaMovement().y, 0));
                return t < 16;
            }
        };
    }

    /** 向かい合って構え、息を計る。間 */
    static Act stare(Shinobi me, LivingEntity foe, int ticks) {
        return new Act(me) {
            @Override
            protected boolean tick() {
                Steps.sidle(me, foe, me.position(), 0F);
                double d = foe.distanceTo(me);
                return t < ticks && d > 3.6 && d < 13 && !CastState.of(foe).active();
            }

            @Override
            public boolean open() {
                return true;
            }
        };
    }

    /** 決まった攻めの型を、間合いの中で今すぐ打たせる */
    static void open(Shinobi me, LivingEntity foe, @Nullable Pattern p) {
        ExchangeBrain b = ExchangeBrain.of(me, me.rank());
        b.tick(foe);
        if (p != null) b.begin(p, 0);
    }
}
