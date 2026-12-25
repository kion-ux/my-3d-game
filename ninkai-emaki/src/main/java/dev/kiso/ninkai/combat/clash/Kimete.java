package dev.kiso.ninkai.combat.clash;

import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.Defense;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Later;
import dev.kiso.ninkai.combat.NkDamage;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.WorldLeftovers;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.melee.MeleeStyle;
import dev.kiso.ninkai.combat.melee.MeleeStyles;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.ninja.Aim;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 決め手: 構えの崩れた相手へ踏み込み、二人の動きがひと続きになった止めを入れる（サーバー側）。
 *
 * <p>得物・背後か・空からか・相手の背丈で {@link KimePair} を選び、{@link KimeteScene} の道筋に二人を乗せる。
 * 攻め手は終わりまで傷を受けず、受け手も傷が通る瞬間まではほかの誰にも倒されない。
 */
public final class Kimete {
    /** 動きを合わせられる、人の体つきの実体。0.8〜2.45 ブロックの物だけに効く */
    public static final TagKey<EntityType<?>> HUMANOID = TagKey.create(Registries.ENTITY_TYPE, NkId.of("kimete_humanoid"));
    private static final double RANGE = 5.5, FALL_RANGE = 7;
    private static final Map<LivingEntity, Run> RUNNING = WorldLeftovers.track(new WeakHashMap<>());
    private static final Map<LivingEntity, Integer> VARIANT = new WeakHashMap<>();

    private Kimete() {}

    /** 進んでいる一組 */
    private static final class Run {
        final LivingEntity who, foe;
        final KimeteScene scene;
        final boolean armed, body;
        final long until;
        boolean dealt, over;

        Run(LivingEntity who, LivingEntity foe, KimeteScene scene, boolean armed) {
            this.who = who;
            this.foe = foe;
            this.scene = scene;
            this.armed = armed;
            body = foe instanceof ExchangeBrain.Body b && !b.walks();
            until = who.level().getGameTime() + scene.pair.length + 4;
        }
    }

    /** 決め手の動きの最中か（攻め手） */
    public static boolean running(LivingEntity who) {
        Run r = RUNNING.get(who);
        return r != null && !r.over && r.until > who.level().getGameTime() && r.who == who;
    }

    /** 決め手の中にいるか（攻め手でも受け手でも） */
    public static boolean inside(LivingEntity e) {
        Run r = RUNNING.get(e);
        return r != null && !r.over && r.until > e.level().getGameTime();
    }

    /** 攻撃ボタン。崩れた相手が目の前にいれば決め手に入り true */
    public static boolean begin(LivingEntity who) {
        if (!(who.level() instanceof ServerLevel level)) return false;
        if (inside(who)) return true;
        if (who.isPassenger() || Midare.broken(who) || CombatState.incapacitated(who)) return false;
        LivingEntity foe = find(who);
        if (foe == null) return false;
        String id = choose(who, foe);
        KimePair pair = KimePair.get(id);
        if (pair == null) return false;
        start(level, who, foe, pair);
        return true;
    }

    @Nullable
    private static LivingEntity find(LivingEntity who) {
        LivingEntity best = null;
        boolean falling = !who.onGround();
        for (LivingEntity t : Targets.cone(who, who.getEyePosition(), Aim.direction(who, 24), falling ? FALL_RANGE : RANGE, 60)) {
            double dy = who.getY() - t.getY();
            if (!Midare.broken(t) || inside(t) || t.isPassenger() || !Allies.canHarm(who, t) || dy < -1.3 || dy > (falling ? 5.5 : 1.6)) continue;
            if (best == null || t.distanceToSqr(who) < best.distanceToSqr(who)) best = t;
        }
        return best;
    }

    // ------------------------------------------------------------ どの一組にするか

    /** 人の体つきで、二人ひと組の動きに乗れるか */
    public static boolean humanoid(LivingEntity e) {
        if (e instanceof ExchangeBrain.Body) return false;
        return (e instanceof Player || e.getType().is(HUMANOID)) && e.getBbHeight() >= 0.8F && e.getBbHeight() <= 2.45F;
    }

    private static String choose(LivingEntity who, LivingEntity foe) {
        MeleeStyle style = MeleeStyles.of(who).family;
        boolean armed = style.armed;
        if (!humanoid(foe)) return armed ? "tobi" : "tobigeri";
        if (!who.onGround() && who.getY() - foe.getY() > 0.9) return armed ? "amaotoshi" : "kakato";
        Vec3 to = Vec3Util.flat(foe.position().subtract(who.position()), who.getLookAngle());
        int n = VARIANT.merge(who, 1, Integer::sum) & 1;
        // 背の低い相手には、足元と地面を使う物だけ
        if (foe.getBbHeight() < 1.4F) return !armed ? "seoi" : n == 0 ? "nagitate" : "futokoro";
        if (Vec3.directionFromRotation(0, foe.yBodyRot).dot(to) > 0.45) return armed ? "kage" : "uranage";
        if (!armed) return n == 0 ? "souda" : "seoi";
        if (style == MeleeStyles.KUNAI) return n == 0 ? "futokoro" : "kakeagari";
        if (style == MeleeStyles.HEAVY) return n == 0 ? "nagitate" : "oomawashi";
        return n == 0 ? "nuki" : "tsuki";
    }

    // ------------------------------------------------------------ 進める

    /** 選んだ一組で始める（撮影と稽古からも呼ぶ） */
    public static void start(ServerLevel level, LivingEntity who, LivingEntity foe, KimePair pair) {
        Vec3 to = Vec3Util.flat(foe.position().subtract(who.position()), who.getLookAngle());
        float yaw = (float) (Mth.atan2(-to.x, to.z) * Mth.RAD_TO_DEG);
        Vec3 origin = foe.position(), from = who.position();
        KimeteScene scene = new KimeteScene(pair, who, foe, origin, yaw, from);
        Run run = new Run(who, foe, scene, MeleeStyles.of(who).armed);
        RUNNING.put(who, run);
        RUNNING.put(foe, run);
        int len = pair.length;
        Defense.add(who, "kimete", len + 4, (w, src, amount) -> Defense.BLOCK);
        Defense.add(foe, "kimete", pair.deal + 1, (w, src, amount) -> run.dealt ? amount : Defense.BLOCK);
        Midare m = Midare.of(foe);
        m.brokenUntil = level.getGameTime() + pair.deal + 6;
        m.dirty = true;
        NkEffects.apply(foe, NkEffects.STAGGER, len, who);
        KimetePayload p = new KimetePayload(who.getId(), foe.getId(), pair.id, origin, yaw, from);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(who, p);
        if (foe instanceof ServerPlayer other) PacketDistributor.sendToPlayer(other, p);
        if (!pair.victim) Clash.stance(foe, Clash.Act.COLLAPSE, Quarter.RIGHT_UP, 1F);
        NkSounds.play(who, "hajiki.fumikomi", 1F, 1F);
        Later.repeat(level, 0, i -> tick(level, run, i + 1));
    }

    private static boolean tick(ServerLevel level, Run r, int t) {
        KimePair pair = r.scene.pair;
        boolean whoGone = r.who.isRemoved() || !r.who.isAlive() || r.who.level() != level;
        // 傷が通った後は、倒れた相手が消えても攻め手は最後まで動く
        boolean foeGone = !r.dealt && (r.foe.isRemoved() || r.foe.level() != level);
        if (whoGone || foeGone || t > pair.length) {
            // 途中で切れた時も、入った決め手の傷は消えない（回線を切って逃げられない）
            if (whoGone && !foeGone && t > pair.hit) deal(level, r);
            finish(level, r, whoGone || foeGone);
            return false;
        }
        if (!(r.who instanceof Player)) place(r.who, r.scene.who(t), r.scene.whoYaw(t));
        if (!(r.foe instanceof Player) && !r.body && !r.foe.isRemoved()) place(r.foe, r.scene.foe(t), Mth.approachDegrees(r.foe.yBodyRot, r.scene.foeYaw(t), 50F));
        r.who.resetFallDistance();
        r.foe.resetFallDistance();
        if (t == pair.kage) kage(level, r, t, 0);
        if (t == pair.kageNear) kage(level, r, t, 1);
        if (r.dealt && !(r.foe instanceof Player) && !Boss.is(r.foe) && !(r.foe instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon)) melt(level, r);
        for (KimePair.Mark m : pair.marks) if (Math.round(m.at()) == t) mark(level, r, m);
        if (t == pair.deal) deal(level, r);
        return true;
    }

    private static void kage(ServerLevel level, Run r, int t, int near) {
        Fx.at(level, "clash/kage", r.scene.chest(t)).dir(r.scene.forward()).entity(r.who).target(r.foe).params(near).range(48).send();
    }

    /** 倒れた相手は、白い煙ではなく墨になって散る */
    private static void melt(ServerLevel level, Run r) {
        if (r.foe.deathTime == 9) Fx.on(r.foe, "clash/kime_chiru").range(48).send();
        if (r.foe.deathTime >= 18 && !r.foe.isRemoved()) r.foe.remove(net.minecraft.world.entity.Entity.RemovalReason.KILLED);
    }

    private static void place(LivingEntity e, Vec3 at, float yaw) {
        e.setPos(at);
        e.setDeltaMovement(Vec3.ZERO);
        e.hasImpulse = true;
        e.setYRot(yaw);
        e.yBodyRot = yaw;
        e.setYHeadRot(yaw);
        if (e instanceof Mob m) m.getNavigation().stop();
    }

    private static void mark(ServerLevel level, Run r, KimePair.Mark m) {
        Vec3 at = r.scene.world(m.pos());
        boolean big = m.power() >= 1F;
        float tall = (float) Mth.clamp(r.foe.getBbHeight() / 1.8, 0.7, 2.4);
        if (!r.scene.pair.victim && big) at = new Vec3(at.x, r.foe.getY() + r.foe.getBbHeight() * 0.55, at.z);
        Fx.at(level, "clash/kime_" + m.kind(), at).dir(r.scene.forward()).entity(r.who).target(r.foe).scale(big ? tall : 1F).params(m.power(), m.lean(), big ? r.scene.pair.slow : 0, r.armed ? 1 : 0).range(56).send();
        // 人でない相手は、踏み込みの重さがそのまま地へ抜ける
        if (!r.scene.pair.victim && big) Fx.at(level, "clash/kime_ji", r.foe.position()).dir(r.scene.forward()).entity(r.who).target(r.foe).scale(Mth.clamp(r.foe.getBbWidth() / 1.2F, 0.7F, 1.6F)).params(0.8F).range(56).send();
        switch (m.kind()) {
            case "ha", "tsuki" -> NkSounds.play(level, at, big ? "hajiki.kimete_ha" : "taijutsu.hit_blade", big ? 1F : 0.8F, 1F);
            case "te" -> NkSounds.play(level, at, big ? "hajiki.kimete_te" : "taijutsu.hit_heavy", big ? 1F : 0.85F, 1F);
            case "ji" -> NkSounds.play(level, at, m.power() > 0.7F ? "taijutsu.ground_slam" : "hajiki.taoreru", big ? 1F : 0.9F, 1F);
            default -> NkSounds.play(level, at, "hajiki.ashi", 0.8F, 1F);
        }
        if (big && m.kind().equals("ji")) NkSounds.play(level, at, "hajiki.kimete_te", 0.9F, 0.9F);
    }

    private static void deal(ServerLevel level, Run r) {
        if (r.dealt || r.foe.isRemoved() || !r.foe.isAlive()) return;
        r.dealt = true;
        Defense.remove(r.foe, "kimete");
        LivingEntity who = r.who, foe = r.foe;
        if (foe instanceof ExchangeBrain.Body b) b.finished(who);
        // 頭の段を持つボスは、傷ではなく段をひとつ失う
        if (foe instanceof Boss.Phased p && p.breakPhase(who)) return;
        boolean boss = Boss.is(foe);
        float amount = foe instanceof Player ? 14F : boss || foe.getMaxHealth() > 60F ? foe.getMaxHealth() * 0.4F : foe.getMaxHealth() * 4F;
        // ボスは1発の上限があるので、同じ一撃を三つに分けて通す
        for (int i = 0; i < (boss ? 3 : 1); i++) {
            Hit h = Hit.by(who).damage(amount).from(who.position()).dir(r.scene.forward()).unblockable().force().style(Hit.Style.NONE).knockback(0).launch(0).hitstop(0);
            if (r.armed) h.type(NkDamage.WEAPON).weapon(who.getMainHandItem());
            else h.school(School.TAIJUTSU);
            h.apply(foe);
        }
    }

    private static void finish(ServerLevel level, Run r, boolean cut) {
        r.over = true;
        RUNNING.remove(r.who, r);
        RUNNING.remove(r.foe, r);
        Defense.remove(r.foe, "kimete");
        if (cut) {
            Defense.remove(r.who, "kimete");
            KimetePayload stop = new KimetePayload(r.who.getId(), r.foe.getId(), "", Vec3.ZERO, 0, Vec3.ZERO);
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(r.who.isRemoved() ? r.foe : r.who, stop);
            if (r.foe instanceof ServerPlayer p && !p.hasDisconnected()) PacketDistributor.sendToPlayer(p, stop);
        }
        Midare.clear(r.foe);
        Midare.clear(r.who);
        r.foe.resetFallDistance();
        r.who.resetFallDistance();
        if (r.foe.isAlive() && !cut) {
            // 命が残った相手は、倒れた所から起き上がる
            if (r.scene.pair.victim) dev.kiso.ninkai.anim.NkAnim.play(r.foe, r.scene.pair.prone() ? "okiagari_fuse" : "okiagari_ao");
            CombatState.hitstun(r.foe, r.foe instanceof Player ? 14 : 18);
            // 起き上がりざまを続けて崩されない
            Midare.of(r.foe).attackLock = level.getGameTime() + 16;
            Defense.add(r.foe, "okiagari", 14, (w, src, amount) -> Defense.BLOCK);
        }
        if (r.who instanceof ServerPlayer p) p.causeFoodExhaustion(0.4F);
    }
}
