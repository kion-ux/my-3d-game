package dev.kiso.ninkai.dev.combat;

import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.Element;
import dev.kiso.ninkai.combat.Guard;
import dev.kiso.ninkai.combat.Hands;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Later;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuBeam;
import dev.kiso.ninkai.combat.entity.JutsuEntity;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.entity.JutsuSerpent;
import dev.kiso.ninkai.combat.entity.JutsuWave;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.melee.Melee;
import dev.kiso.ninkai.combat.terrain.TempBlocks;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.ninja.NinjaLogic;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** 戦闘の検証用。台本から {@code call dev.kiso.ninkai.dev.combat.CombatDev#メソッド 引数} で呼ぶ。 */
public final class CombatDev {
    private static Map<BlockPos, BlockState> before = new HashMap<>();
    private static final Map<Integer, Float> HP = new HashMap<>();

    private CombatDev() {}

    private static void log(String format, Object... args) {
        dev.kiso.ninkai.Ninkai.LOG.info("[NKDEV] " + format, args);
    }

    private static void run(Consumer<ServerPlayer> f) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(() -> f.accept(server.getPlayerList().getPlayers().get(0)));
    }

    private static List<LivingEntity> mobs(ServerPlayer p) {
        List<LivingEntity> l = new ArrayList<>(p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(40), e -> e != p));
        l.sort((a, b) -> Double.compare(a.distanceToSqr(p), b.distanceToSqr(p)));
        return l;
    }

    private static float f(String[] a, int i, double d) {
        return a.length > i ? Float.parseFloat(a[i]) : (float) d;
    }

    private static String v(Vec3 p) {
        return String.format("(%.2f %.2f %.2f)", p.x, p.y, p.z);
    }

    public static void ninja() {
        DevViz.on();
        run(p -> NinjaLogic.setNinjaMode(p, true));
    }

    /** いまの照準へ弾を撃ち、当たった所と照準のずれを記録する */
    public static void orb(String[] a) {
        run(p -> {
            Vec3 aim = Targets.aimPoint(p, 48);
            JutsuProjectile.make(p, "dev/orb").speed(f(a, 0, 1.6)).radius(0.3F).color(0xFF7A1A).hand(Hands.RIGHT)
                .onHitEntity((o, t) -> o.hit().school(School.KATON).damage(4).knockback(0.4).apply(t))
                .onImpact(o -> log("orb impact {} aim {} miss={}", v(o.position()), v(aim), String.format("%.3f", o.position().distanceTo(aim))))
                .onExpire(o -> log("orb expired {} aim {}", v(o.position()), v(aim))).shoot();
        });
    }

    public static void wave(String[] a) {
        run(p -> {
            Vec3 look = Vec3.directionFromRotation(0, p.getYRot());
            JutsuWave.make(p, "dev/wave").width(f(a, 0, 9), 0.12F).height(f(a, 1, 4)).speed(0.7F).length(f(a, 2, 30)).thickness(8).climb((int) f(a, 3, 3)).carry(0.9F).sweepPlants()
                .color(0x3AA0F0).onHit((w, t) -> w.hit().school(School.SUITON).damage(5).effect(NkEffects.WET, 200).apply(t))
                .onEnd(w -> log("wave end front={} blocked={} rows={}", String.format("%.1f", w.front(1)), w.blocked(), w.rowCount()))
                .start(p.position().add(look.scale(3)), look);
        });
    }

    public static void serpent() {
        run(p -> JutsuSerpent.make(p, "dev/serpent").length(14).radius(0.7F).speed(0.8F).turn(9).sway(0.5F, 0.35F).color(0x38C0FF).life(100).fade(20)
            .waypoints(p.position().add(p.getLookAngle().scale(5)).add(0, 7, 0)).chase(null)
            .onHit((s, t) -> s.hit().school(School.SUITON).damage(5).heavy().knockback(0.7).apply(t)).start(Hands.MOUTH.of(p), new Vec3(0, 1, 0).add(p.getLookAngle())));
    }

    public static void beam() {
        run(p -> JutsuBeam.make(p, "dev/beam").hand(Hands.BOTH).length(30).radius(0.5F).turn(3).every(4).life(60).fade(8).color(0x7C8CFF)
            .onHit((b, t) -> b.hit().school(School.RAITON).damage(2).effect(NkEffects.PARALYSIS, 60).apply(t)).start());
    }

    public static void zone(String[] a) {
        run(p -> JutsuZone.make(p, "dev/zone").cylinder(f(a, 0, 5), 3).grow(1, 10).every(10).life(80).fade(10).color(0x5FE0C0)
            .onHit((z, t) -> z.hit().school(School.FUTON).damage(2).pull(z.position(), 0.35).apply(t)).place(Targets.aimPoint(p, 30)));
    }

    // ------------------------------------------------------------ 地形

    private static void eachBlock(ServerPlayer p, java.util.function.BiConsumer<BlockPos, BlockState> f) {
        BlockPos c = p.blockPosition();
        for (BlockPos b : BlockPos.betweenClosed(c.offset(-32, -14, -32), c.offset(32, 20, 32))) f.accept(b, p.level().getBlockState(b));
    }

    public static void snapshot() {
        run(p -> {
            before = new HashMap<>();
            eachBlock(p, (b, s) -> before.put(b.immutable(), s));
            log("snapshot {} blocks", before.size());
        });
    }

    /** snapshot との違いを数える */
    public static void compare() {
        run(p -> {
            int diff = 0;
            StringBuilder first = new StringBuilder();
            for (var e : before.entrySet()) {
                BlockState now = p.level().getBlockState(e.getKey());
                if (now != e.getValue() && diff++ < 6) first.append(e.getKey().toShortString()).append(' ').append(e.getValue()).append(" -> ").append(now).append("; ");
            }
            int items = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(50)).size();
            int falling = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.item.FallingBlockEntity.class, p.getBoundingBox().inflate(50)).size();
            log("compare diff={} pending={} items={} falling={} {}", diff, TempBlocks.count(p.serverLevel()), items, falling, first);
        });
    }

    public static void restore() {
        run(p -> TempBlocks.restoreNow(p.serverLevel(), null));
    }

    public static void terrain(String[] a) {
        run(p -> {
            Vec3 at = Targets.aimPoint(p, 48), look = p.getLookAngle();
            Terrain t = Terrain.by(p.serverLevel(), p).lasting((int) f(a, 1, 1200)).then(n -> log("terrain {} edits={}", a[0], n));
            switch (a[0]) {
                case "crater" -> t.crater(at, f(a, 2, 5), f(a, 3, 3));
                case "scorch" -> t.lining(Terrain.SCORCHED).crater(at, f(a, 2, 5), f(a, 3, 3));
                case "blast" -> t.blast(at, f(a, 2, 4));
                case "cone" -> t.cone(p.getEyePosition(), look, f(a, 2, 14), f(a, 3, 22));
                case "cut" -> t.cut(at, look.cross(new Vec3(0, 1, 0)).add(0, 0.25, 0), f(a, 2, 8), 1);
                case "trench" -> t.trench(p.position().add(look.scale(3)), at, f(a, 2, 3), f(a, 3, 5));
                case "wall" -> t.wall(at, look, (int) f(a, 2, 9), (int) f(a, 3, 5), 1, Terrain::ground);
                case "pillar" -> t.pillar(at, f(a, 2, 1.6), (int) f(a, 3, 9), 0.9, Terrain::ground);
                case "spikes" -> t.spikes(at, f(a, 2, 6), 26, (int) f(a, 3, 5), Terrain::ground);
                case "snow" -> t.surface(at, f(a, 2, 7), Terrain.SNOW);
                case "mud" -> t.surface(at, f(a, 2, 7), Terrain.MUD);
                case "fire" -> t.ignite(at, f(a, 2, 5), 0.4F);
                default -> log("? {}", a[0]);
            }
        });
    }

    // ------------------------------------------------------------ 状態異常・体術

    /** effect 名前 tick : 近くの全モブへ */
    public static void effect(String[] a) {
        run(p -> {
            for (LivingEntity e : mobs(p)) {
                if (a[0].equals("chill")) NkEffects.chill(e, (int) f(a, 1, 1), 200, p);
                else for (var h : NkEffects.all()) if (h.getId().getPath().equals(a[0])) NkEffects.apply(e, h, (int) f(a, 1, 200), p);
            }
        });
    }

    /** 自分にかける */
    public static void self(String[] a) {
        run(p -> {
            if (a[0].equals("chill")) NkEffects.chill(p, (int) f(a, 1, 1), 200, null);
            else for (var h : NkEffects.all()) if (h.getId().getPath().equals(a[0])) NkEffects.apply(p, h, (int) f(a, 1, 200), null);
        });
    }

    public static void hp(String[] a) {
        run(p -> {
            StringBuilder s = new StringBuilder();
            for (LivingEntity e : mobs(p)) {
                float was = HP.getOrDefault(e.getId(), e.getMaxHealth());
                HP.put(e.getId(), e.getHealth());
                CombatState c = CombatState.get(e);
                s.append(String.format("%s hp=%.1f(-%.1f) at %s bits=%s | ", e.getType().toShortString(), e.getHealth(), was - e.getHealth(), v(e.position()), c == null ? "-" : Integer.toBinaryString(c.effectBits())));
            }
            log("{} player hp={} at {} {}", a.length > 0 ? a[0] : "hp", p.getHealth(), v(p.position()), s);
        });
    }

    /** 全モブの体力を戻し、AIの有無を変えて向きをこちらへ */
    public static void face() {
        run(p -> {
            for (LivingEntity e : mobs(p)) if (e instanceof Mob m) {
                m.lookAt(EntityAnchorArgument.Anchor.EYES, p.getEyePosition());
                m.setYBodyRot(m.getYRot());
            }
        });
    }

    /** press 回数 間隔 [sneak] : サーバー側で攻撃ボタンを連打する */
    public static void press(String[] a) {
        run(p -> Later.times(p.serverLevel(), 0, (int) f(a, 1, 4), (int) f(a, 0, 1), i -> Melee.press(p, a.length > 2 && a[2].equals("sneak"))));
    }

    /** 最寄りのモブに殴らせる（受け・弾きの確認） */
    public static void mobAttack() {
        run(p -> {
            float hp = p.getHealth();
            LivingEntity e = mobs(p).get(0);
            boolean parry = Guard.parrying(p);
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().mobAttack(e), 6);
            CombatState s = CombatState.get(e);
            log("mobAttack guarding={} parry={} hp {} -> {} foeBits={}", CombatState.guarding(p), parry, hp, p.getHealth(), s == null ? 0 : s.effectBits());
        });
    }

    public static void combos() {
        run(p -> {
            for (LivingEntity e : mobs(p)) {
                log("{} element={} wet={} frozen={}", e.getType().toShortString(), Element.of(e), NkEffects.isWet(e), e.hasEffect(NkEffects.FROZEN));
            }
            LivingEntity e = mobs(p).get(0);
            for (School s : new School[] {School.KATON, School.RAITON, School.SUITON, School.RAITON, School.KATON, School.HYOTON}) {
                e.setHealth(e.getMaxHealth());
                Hit.Result r = Hit.by(p).school(s).damage(5).effect(s == School.SUITON ? NkEffects.WET : NkEffects.EXHAUST, 100).apply(e);
                log("hit {} -> {}", s, r);
            }
            NkEffects.apply(e, NkEffects.FROZEN, 100, p);
            e.setHealth(e.getMaxHealth());
            log("frozen + taijutsu -> {}", Hit.by(p).school(School.TAIJUTSU).damage(5).apply(e));
            // バニラの無敵時間に食われず、多段がすべて入るか
            float hp = e.getHealth();
            for (int i = 0; i < 5; i++) Hit.by(p).school(School.FUTON).damage(1).apply(e);
            log("5x1 multi-hit total {}", hp - e.getHealth());
        });
    }

    /** サーバー処理時間。ticks の間の平均と最大 */
    public static void perf(String[] a) {
        run(p -> {
            ServerLevel l = p.serverLevel();
            long[] sum = {0, 0, 0};
            Later.repeat(l, 0, i -> {
                long t = l.getServer().getTickTimesNanos()[(l.getServer().getTickCount() + 99) % 100];
                sum[0] += t;
                sum[1] = Math.max(sum[1], t);
                sum[2]++;
                if (i < f(a, 1, 60)) return true;
                log("perf {} avg={}ms max={}ms entities={} jutsu={} temp={}", a[0], sum[0] / sum[2] / 10000 / 100.0, sum[1] / 10000 / 100.0,
                    mobs(p).size(), JutsuEntity.all(l).size(), TempBlocks.count(l));
                return false;
            });
        });
    }

    /** 保存して入り直す（台本の world は消してしまうため）。復元が残っているかを見る */
    public static void save() {
        run(p -> {
            p.getServer().saveEverything(false, true, true);
            log("saved pending={}", TempBlocks.count(p.serverLevel()));
        });
    }

    /** 付近のチャンクを一度捨てて読み直させる: 遠くへ飛ばす */
    public static void far(String[] a) {
        run(p -> p.teleportTo(p.getX() + f(a, 0, 1000), p.getY(), p.getZ()));
    }

    public static void heal() {
        run(p -> {
            p.setHealth(p.getMaxHealth());
            NinjaLogic.addStamina(p, 1000);
            for (LivingEntity e : mobs(p)) e.setHealth(e.getMaxHealth());
        });
    }
}
