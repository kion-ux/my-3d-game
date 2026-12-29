package dev.kiso.ninkai.keshin;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.Defense;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.WorldLeftovers;
import dev.kiso.ninkai.core.NkAttributes;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.CastState;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.keshin.KeshinState.Phase;
import dev.kiso.ninkai.mobility.CameraCue;
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.ninja.NinjaStat;
import dev.kiso.ninkai.ninja.NinjaStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 化身の決まりごと（サーバー）。気の溜まり、顕現、三段の舞、裾払い、盾、舞納め。プレイヤー以外の実体でもそのまま動く */
public final class KeshinLogic {
    /** 顕現していられる長さ */
    public static final int OUT_TICKS = 600;
    /** 面を着けてから衣がまとまるまで: すべて見る / 短く / すぐ */
    public static final int OPEN_FULL = 104, OPEN_SHORT = 46, OPEN_QUICK = 12;
    /** 舞納め: 大技が決まる tick と、衣が消え切るまで */
    public static final int MAI_HIT = 46, MAI_TICKS = 92;
    private static final int BREATH = 100;
    /** 受けを先に押しておける長さ */
    private static final int WISH = 7;
    private static final Map<ServerLevel, List<LivingEntity>> ACTIVE = WorldLeftovers.track(new WeakHashMap<>());

    private KeshinLogic() {}

    // ------------------------------------------------------------ 化身の気

    /** 気を溜める。まとっている間と、息が切れている間は溜まらない */
    public static void gain(LivingEntity who, float amount) {
        KeshinState s = KeshinState.of(who);
        long now = who.level().getGameTime();
        if (who.level().isClientSide || s.phase != Phase.NONE || now < s.breathUntil || amount <= 0 || !eligible(who, s)) return;
        s.calmFrom = now + (s.full() ? 1200 : 300);
        if (s.full()) return;
        s.ki = Math.min(KeshinState.FULL, s.ki + amount);
        if (s.full()) s.calmFrom = now + 1200;
        sync(who, s, s.full());
    }

    private static boolean eligible(LivingEntity who, KeshinState s) {
        return s.known != 0 || who instanceof Player p && dev.kiso.ninkai.item.keshin.OmoteItem.carried(p);
    }

    public static void set(LivingEntity who, float ki) {
        KeshinState s = KeshinState.of(who);
        s.ki = Mth.clamp(ki, 0, KeshinState.FULL);
        s.calmFrom = who.level().getGameTime() + 1200;
        sync(who, s, true);
    }

    static void sync(LivingEntity who, KeshinState s, boolean now) {
        long t = who.level().getGameTime();
        if (!now && ((int) s.ki == (int) s.sentKi || t - s.sentAt < 3)) return;
        s.sentKi = s.ki;
        s.sentAt = t;
        who.syncData(KeshinState.TYPE);
    }

    /** 闘いから離れると、ゆっくり冷める */
    static void drift(ServerPlayer p) {
        KeshinState s = KeshinState.get(p);
        if (s == null || s.phase != Phase.NONE || s.ki <= 0) return;
        if (p.level().getGameTime() >= s.calmFrom) s.ki = Math.max(0, s.ki - 0.04F);
        sync(p, s, false);
    }

    /** 覚える。初めてなら true */
    public static boolean learn(LivingEntity who, Keshin k) {
        KeshinState s = KeshinState.of(who);
        if (!k.ready() || s.knows(k)) return false;
        s.known |= k.bit();
        sync(who, s, true);
        return true;
    }

    public static void forget(LivingEntity who) {
        KeshinState s = KeshinState.of(who);
        s.known = 0;
        sync(who, s, true);
    }

    // ------------------------------------------------------------ 面を着ける

    /** 選んでいる術の系統 → いちばん多く術を知る系統 → 知っている物のどれか、の順に決める */
    @Nullable
    static Keshin choose(LivingEntity who, @Nullable School wish) {
        KeshinState s = KeshinState.of(who);
        // 白面を着けていれば、いつでも北辰
        if (s.knows(Keshin.HOKUSHIN) && who instanceof Player p && dev.kiso.ninkai.item.keshin.OmoteItem.worn(p, Keshin.HOKUSHIN)) return Keshin.HOKUSHIN;
        Keshin k = wish == null ? null : Keshin.of(wish);
        if (k != null && s.knows(k)) return k;
        if (who instanceof Player p) {
            NinjaData d = NinjaData.of(p);
            int best = -1;
            Keshin most = null;
            for (Keshin q : Keshin.values()) {
                if (!s.knows(q)) continue;
                int n = 0;
                if (q.school != null) for (Jutsu j : NkJutsu.bySchool(q.school)) if (d.knows(j.id())) n++;
                if (n > best) {
                    best = n;
                    most = q;
                }
            }
            return most;
        }
        return k;
    }

    static void ask(ServerPlayer p, @Nullable School wish, int open) {
        KeshinState s = KeshinState.of(p);
        if (s.phase == Phase.OUT) {
            finish(p);
            return;
        }
        if (s.phase != Phase.NONE) return;
        Keshin k = choose(p, wish);
        if (k == null) {
            if (dev.kiso.ninkai.item.keshin.OmoteItem.carried(p)) p.displayClientMessage(Component.translatable("message.ninkai.keshin.use_mask"), true);
            else p.displayClientMessage(Component.translatable("message.ninkai.keshin.unknown"), true);
            return;
        }
        if (!s.full() && !p.isCreative()) {
            p.displayClientMessage(Component.translatable("message.ninkai.keshin.not_yet", (int) s.ki), true);
            dev.kiso.ninkai.sound.NkSounds.play(p, "keshin.mada", 0.7F, 1F);
            return;
        }
        begin(p, k, open);
    }

    private static boolean able(LivingEntity who) {
        return who.isAlive() && !who.isSpectator() && !who.isPassenger() && !who.isSleeping() && !who.isFallFlying() && !CombatState.incapacitated(who)
            && !CastState.of(who).busy() && NinjaStatus.of(who).mode == null;
    }

    public static boolean begin(LivingEntity who, Keshin k, int open) {
        KeshinState s = KeshinState.of(who);
        if (!(who.level() instanceof ServerLevel level) || s.phase != Phase.NONE || !able(who)) return false;
        long now = level.getGameTime();
        s.phase = Phase.OPEN;
        s.show = false;
        s.kind = k;
        s.since = now;
        s.openTicks = Mth.clamp(open, OPEN_QUICK, OPEN_FULL);
        s.until = now + s.openTicks;
        s.act = Furi.NONE;
        s.actAt = now;
        s.actYaw = who.getYRot();
        s.target = -1;
        s.struck = -1;
        s.wishUntil = 0;
        s.ki = KeshinState.FULL;
        List<LivingEntity> l = ACTIVE.computeIfAbsent(level, x -> new ArrayList<>());
        if (!l.contains(who)) l.add(who);
        Defense.add(who, "keshin", s.openTicks + OUT_TICKS + MAI_TICKS + 40, KeshinLogic::shield);
        if (s.openTicks > OPEN_QUICK) NkAnim.play(who, s.openTicks >= OPEN_FULL ? "keshin_tsukeru" : "keshin_tsukeru_hayai");
        sync(who, s, true);
        return true;
    }

    /** 舞納めへ */
    public static void finish(LivingEntity who) {
        KeshinState s = KeshinState.of(who);
        if (!(who.level() instanceof ServerLevel level) || s.phase != Phase.OUT) return;
        long now = level.getGameTime();
        LivingEntity t = Targets.inView(who, 22, 40);
        Vec3 f = flat(who), at = t != null ? t.position() : who.position().add(f.scale(9));
        double dist = at.subtract(who.position()).horizontalDistance();
        if (dist < 7) at = who.position().add((dist < 1 ? f : at.subtract(who.position()).multiply(1, 0, 1).normalize()).scale(7));
        at = new Vec3(at.x, Targets.groundY(level, at.x, who.getY() + 1, at.z, 6, 8), at.z);
        s.phase = Phase.MAI;
        s.since = now;
        s.until = now + MAI_TICKS;
        s.act = Furi.NONE;
        s.target = t == null ? -1 : t.getId();
        Vec3 d = at.subtract(who.position());
        s.actYaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90;
        s.finale = at;
        NkAnim.play(who, "keshin_osame");
        sync(who, s, true);
        Fx.on(who, "keshin/osame").pos(who.position()).dir(d.multiply(1, 0, 1).normalize()).target(at).params(s.kind.ordinal()).range(160).send();
    }

    // ------------------------------------------------------------ 見せるだけの化身

    /** 夜叉の後ろに立つ化身。傷も守りも持たず、時も尽きない。振りは {@link #furi} で一つずつ命じる */
    public static void show(LivingEntity who, Keshin k, int open) {
        if (!(who.level() instanceof ServerLevel level)) return;
        KeshinState s = KeshinState.of(who);
        if (s.phase != Phase.NONE) return;
        long now = level.getGameTime();
        s.phase = Phase.OPEN;
        s.show = true;
        s.kind = k;
        s.since = s.actAt = now;
        s.openTicks = Mth.clamp(open, OPEN_QUICK, OPEN_FULL);
        s.until = now + s.openTicks;
        s.act = Furi.NONE;
        s.actYaw = who.getYRot();
        s.target = -1;
        List<LivingEntity> l = ACTIVE.computeIfAbsent(level, x -> new ArrayList<>());
        if (!l.contains(who)) l.add(who);
        sync(who, s, true);
    }

    /** 見せるだけの化身に、一つ舞わせる */
    public static void furi(LivingEntity who, Furi f, float yaw, @Nullable LivingEntity target) {
        KeshinState s = KeshinState.get(who);
        if (s == null || !s.show || s.phase != Phase.OUT) return;
        s.act = f;
        s.actAt = who.level().getGameTime();
        s.actYaw = yaw;
        s.target = target == null ? -1 : target.getId();
        sync(who, s, true);
    }

    /** 見せるだけの化身に、at へ向けて柄杓を傾けさせる（星汲みの所作。衣は落ちない） */
    public static void mau(LivingEntity who, Vec3 at) {
        furi(who, Furi.SODE, who.getYRot(), null);
    }

    /** 見せるだけの化身を消す。衣はその場へ落ちる */
    public static void hide(LivingEntity who) {
        KeshinState s = KeshinState.get(who);
        if (s != null && s.show && s.phase != Phase.NONE) end(who, false);
    }

    /** すぐに消す。衣はその場へ落ちる */
    public static void end(LivingEntity who, boolean tired) {
        KeshinState s = KeshinState.get(who);
        if (s == null || s.phase == Phase.NONE) return;
        boolean opened = s.phase != Phase.OPEN;
        s.phase = Phase.NONE;
        s.ki = opened ? 0 : s.ki;
        s.act = Furi.NONE;
        Defense.remove(who, "keshin");
        if (tired && who.isAlive()) s.breathUntil = who.level().getGameTime() + BREATH;
        if (!who.isRemoved()) sync(who, s, true);
    }

    // ------------------------------------------------------------ 舞う

    static void strike(LivingEntity who) {
        KeshinState s = KeshinState.of(who);
        if (s.phase != Phase.OUT || CombatState.incapacitated(who)) return;
        long now = who.level().getGameTime();
        if (s.act.combo() && now - s.actAt < s.act.chain || s.act == Furi.SODE && now - s.actAt < s.act.hit) {
            s.wishUntil = now + WISH;
            return;
        }
        Furi f = s.act.combo() && now - s.actAt < s.act.end + 8 ? s.act.next() : Furi.NAGI;
        act(who, s, f);
        s.wishUntil = 0;
    }

    private static void act(LivingEntity who, KeshinState s, Furi f) {
        s.act = f;
        s.actAt = who.level().getGameTime();
        s.actYaw = who.getYRot();
        LivingEntity t = Targets.inView(who, 14, 35);
        s.target = t == null ? -1 : t.getId();
        String clip = switch (f) {
            case NAGI -> "ougi_nagi_r";
            case KAESHI -> "ougi_nagi_l";
            case OTOSHI -> "ougi_oroshi";
            default -> null;
        };
        if (clip != null) NkAnim.play(who, clip);
        sync(who, s, true);
    }

    private static Vec3 flat(LivingEntity who) {
        return Vec3.directionFromRotation(0, who.getYRot());
    }

    /** 術の威力と同じ伸び方をする */
    private static float might(LivingEntity who) {
        float p = (float) NkAttributes.value(who, NkAttributes.JUTSU_POWER, 1);
        return who instanceof Player q ? p * (1 + 0.012F * NinjaData.of(q).stat(NinjaStat.NIN)) : p;
    }

    private static Hit hit(LivingEntity who, KeshinState s, float damage) {
        Hit h = Hit.by(who).school(s.kind.school).damage(damage * might(who)).heavy();
        return switch (s.kind) {
            case HIOUGI -> h.fire(60);
            default -> h;
        };
    }

    /** 薙ぎ: 扇が通るのに合わせて、来た側の者から順に当たる */
    private static void sweep(LivingEntity who, KeshinState s, int t) {
        int step = t - (s.act.hit - 1);
        if (step < 0 || step > 2) return;
        double side = s.act == Furi.NAGI ? 1 : -1, reach = 8.5;
        Vec3 f = Vec3.directionFromRotation(0, s.actYaw), r = new Vec3(-f.z, 0, f.x), me = who.position();
        List<LivingEntity> l = new ArrayList<>();
        for (LivingEntity e : Targets.box(who, who.level(), new AABB(me, me).inflate(reach + 1, 0, reach + 1).expandTowards(0, 7, 0).expandTowards(0, -2.5, 0))) {
            Vec3 d = e.position().subtract(me);
            double x = d.dot(r) * side, z = d.dot(f), dist = Math.hypot(x, z);
            if (dist - e.getBbWidth() / 2 > reach || dist > 1.6 && z < -0.35 * dist) continue;
            double an = Math.toDegrees(Math.atan2(x, z)); // 振り始めの側が正
            if (step == 0 ? an < 28 : step == 1 ? an < -28 : false) continue;
            if (Targets.lineOfSight(who.level(), me.add(0, 2.2, 0), e) || Targets.lineOfSight(who.level(), me.add(0, 0.8, 0), e)) l.add(e);
        }
        hit(who, s, 7).dir(r.scale(-side).scale(0.75).add(f.scale(0.65)).normalize()).knockback(1.1).launch(0.30).hitstop(3).hitstun(12).every("keshin" + s.actAt, 40).applyAll(l);
    }

    private static void slam(LivingEntity who, KeshinState s) {
        Vec3 f = Vec3.directionFromRotation(0, s.actYaw), at = who.position().add(f.scale(5.5));
        at = new Vec3(at.x, Targets.groundY(who.level(), at.x, who.getY() + 1, at.z, 4, 5), at.z);
        List<LivingEntity> l = new ArrayList<>(Targets.cylinder(who, who.level(), at.add(0, -1.5, 0), 4.6, 6.5));
        for (LivingEntity e : Targets.capsule(who, who.level(), at.add(0, 0.8, 0), at.add(f.scale(5)).add(0, 0.8, 0), 1.6)) if (!l.contains(e)) l.add(e);
        hit(who, s, 13).from(at.subtract(f.scale(1.5))).knockback(1.5).launch(0.62).hitstop(5).hitstun(18).applyAll(l);
        if (who.level() instanceof ServerLevel lv) CameraCue.shake(lv, at, 0.8F, 26);
    }

    /** 裾払い: 滑る間、触れた者を外へ弾く */
    private static void hem(LivingEntity who, KeshinState s) {
        hit(who, s, 4).from(who.position()).knockback(1.7).launch(0.34).hitstop(2).every("keshin_suso", 16).applyAll(Targets.cylinder(who, who.level(), who.position().add(0, -1, 0), 3.4, 5));
    }

    /** 持ち物の盾と、受ける傷の軽減 */
    private static float shield(LivingEntity who, DamageSource src, float amount) {
        KeshinState s = KeshinState.of(who);
        if (s.phase == Phase.NONE || src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return amount;
        boolean pvp = src.getEntity() instanceof Player && src.getEntity() != who;
        if (s.phase != Phase.OUT) return pvp ? amount * 0.5F : Defense.BLOCK;
        if (CombatState.guarding(who) && src.getSourcePosition() != null && who.level() instanceof ServerLevel level) {
            Vec3 to = src.getSourcePosition().subtract(who.position()).multiply(1, 0, 1), f = flat(who);
            if (to.lengthSqr() < 0.01 || to.normalize().dot(f) > -0.2) {
                // 防いだ分だけ、舞っていられる時が縮む
                s.until -= Mth.clamp((int) (amount * 1.6F), 3, 34);
                Vec3 at = who.position().add((to.lengthSqr() < 0.01 ? f : to.normalize()).scale(2.6)).add(0, 1.9, 0);
                if (level.getGameTime() - s.actAt > 3 || s.act != Furi.HAJIKI) {
                    s.act = Furi.HAJIKI;
                    s.actAt = level.getGameTime();
                }
                sync(who, s, true);
                Fx.on(who, "keshin/tate").pos(at).dir(to.lengthSqr() < 0.01 ? f : to.normalize()).params(s.kind.ordinal(), Math.min(amount, 20)).range(64).send();
                return Defense.BLOCK;
            }
        }
        return amount * 0.65F;
    }

    static void casted(LivingEntity who, Jutsu j) {
        KeshinState s = KeshinState.get(who);
        if (s != null && s.phase == Phase.OUT) act(who, s, Furi.SODE);
        else gain(who, 3 + 2.2F * j.rank().ordinal());
    }

    // ------------------------------------------------------------ 毎tick

    static void tick(ServerLevel level) {
        List<LivingEntity> l = ACTIVE.get(level);
        if (l == null || l.isEmpty()) return;
        long now = level.getGameTime();
        for (int i = l.size() - 1; i >= 0; i--) {
            LivingEntity who = l.get(i);
            KeshinState s = KeshinState.get(who);
            if (s == null || s.phase == Phase.NONE || who.isRemoved() || who.level() != level || !who.isAlive()) {
                l.remove(i);
                end(who, false);
                continue;
            }
            step(level, who, s, now);
            if (s.phase == Phase.NONE) l.remove(i);
        }
    }

    private static void step(ServerLevel level, LivingEntity who, KeshinState s, long now) {
        if (who instanceof Player p && (!NinjaStatus.of(p).ninjaMode || p.isSpectator())) {
            end(who, false);
            return;
        }
        // 緋扇をまとう者に、火は燃え移らない
        if (s.kind == Keshin.HIOUGI && who.isOnFire()) who.clearFire();
        if (s.show) {
            if (s.phase == Phase.OPEN && now >= s.until) {
                s.phase = Phase.OUT;
                s.since = now;
                sync(who, s, true);
            }
            return;
        }
        int t = (int) (now - s.actAt);
        switch (s.phase) {
            case OPEN -> {
                if (s.openTicks >= OPEN_SHORT && now == s.until - (s.openTicks >= OPEN_FULL ? 18 : 10)) stamp(level, who, s);
                if (now >= s.until) {
                    s.phase = Phase.OUT;
                    s.since = now;
                    s.until = now + OUT_TICKS;
                    sync(who, s, true);
                }
            }
            case OUT -> {
                if (s.act == Furi.NAGI || s.act == Furi.KAESHI) sweep(who, s, t);
                if (s.act == Furi.OTOSHI && t >= s.act.hit && s.struck != s.actAt) {
                    s.struck = s.actAt;
                    slam(who, s);
                }
                boolean dash = NinjaStatus.of(who).move == MoveState.DASH;
                if (dash && !s.dashing && !(s.act.combo() && t < s.act.hit)) act(who, s, Furi.SUSO);
                s.dashing = dash;
                if (dash || s.act == Furi.SUSO && t < 8) hem(who, s);
                if (s.wishUntil > now && (!s.act.combo() && s.act != Furi.SODE || t >= s.act.chain)) strike(who);
                if (now >= s.until) finish(who);
            }
            case MAI -> {
                KeshinMai.tick(level, who, s, (int) (now - s.since));
                if (now >= s.until) end(who, true);
            }
            default -> { }
        }
    }

    /** 顕現の足拍子。まわりの者を押し返す */
    private static void stamp(ServerLevel level, LivingEntity who, KeshinState s) {
        hit(who, s, 6).from(who.position()).knockback(2.0).launch(0.5).applyAll(Targets.cylinder(who, level, who.position().add(0, -1, 0), 8, 5));
        CameraCue.shake(level, who.position(), 0.9F, 32);
    }

    static void left(LivingEntity who) {
        end(who, false);
    }
}
