package dev.kiso.ninkai.jutsu.pack.futon;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.Mobility;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 風遁・凪・一太刀: 世界の風が止まる。止まった雨の中を歩き、すれ違いざまに見えない太刀を一度だけ抜く。
 * 何も起きない。……雲がずれ、草が同じ高さで落ち、一拍おいて風が帰ってきた時、すべての斬り口が開く。
 * 斬られたかどうかは抜いた瞬間（{@link #HITOTACHI}）に決まる。その時、膝より高く跳んでいた者だけは斬れていない。
 * 時刻はすべて放ってからの tick。見た目（NagiFx）も同じ数字で動く。
 */
public final class Nagi extends Jutsu {
    /** 歩き出す / 間合いへ入る / 抜く / 鍔鳴り / 雲がずれ始める / 草が落ちる / 風が帰る / 終わり */
    public static final int ARUKU = 14, MAAI = 28, HITOTACHI = 36, TSUBA = 50, ZURE = 58, KUSA = 82, HIRAKU = 91, OWARI = 134;
    /** 届く半径と、地面から斬り口までの高さ */
    public static final float HABA = 25F, TAKA = 1F;
    /** 歩みの速さ（ブロック/tick）。動きのクリップと同じ 2.2px */
    private static final double AYUMI = 0.1375;

    public Nagi(Properties p) {
        super(p);
    }

    /** 一度の凪で止めた物と、斬った者 */
    private static final class Tome {
        final Map<Projectile, Boolean> ya = new HashMap<>();
        final List<LivingEntity> kireta = new ArrayList<>();
        final Set<Integer> seen = new HashSet<>();
        Vec3 to = Vec3.ZERO;
    }

    /** 斬られる木。kiri=斬り口のすぐ上の幹、ue=倒れる部分のすべてのブロック */
    public record Ki(BlockPos kiri, List<BlockPos> ue) {}

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity who = ctx.caster;
        Vec3 from = ctx.groundOr(who.position(), 1, 4);
        LivingEntity foe = ctx.target(18, 26);
        Vec3 to = foe == null ? ctx.forward() : foe.position().subtract(from).multiply(1, 0, 1);
        Vec3 f = to.lengthSqr() < 0.04 ? ctx.forward() : to.normalize();
        boolean ki = Terrain.by(ctx).strength(6F).canDestroy();
        Tome tome = ctx.data(Tome.class, Tome::new);
        tome.to = f;
        CutGuard.offer(ctx, OWARI);
        ctx.fxOn("call").pos(from).dir(f).target(foe == null ? from.add(f.scale(7)) : foe.position()).params(ki ? 1 : 0, foe == null ? -1 : foe.getId()).range(220).send();
        Mobility.root(who, TSUBA + 6);
        float yaw = (float) (Mth.atan2(-f.x, f.z) * Mth.RAD_TO_DEG);

        // 凪。敵は鈍り、矢は宙で止まる
        for (int i = 0; i < HIRAKU; i++) {
            int t = i;
            ctx.later(i, () -> shizuka(ctx, tome, t));
        }
        ctx.later(ARUKU, () -> Mobility.rush(who, f.scale(AYUMI), MAAI - ARUKU, 0.4F));
        for (int s : new int[]{18, 24, 30}) ctx.later(s, () -> ctx.sound("futon.nagi.ashi", 0.7F, 1F));
        // 間合いへ。遠い相手には、瞬きの間に近づいている
        ctx.later(MAAI, () -> {
            CutGuard.offer(ctx, OWARI - MAAI); // 踏み込みは4ブロックを越える。守りを一度手放し、着いた先で画面側（NagiFx）が結び直す
            if (foe != null && foe.isAlive()) {
                double gap = foe.position().subtract(who.position()).dot(f), near = 2.9 + foe.getBbWidth() * 0.5;
                if (gap > near + 0.8) step(ctx, foe.position().subtract(f.scale(near)), yaw);
            }
            Mobility.rush(who, f.scale(AYUMI), HITOTACHI - 2 - MAAI, 0.2F);
        });
        // すれ違う
        ctx.later(HITOTACHI, () -> {
            CutGuard.offer(ctx, OWARI - HITOTACHI);
            boolean met = foe != null && foe.isAlive() && foe.distanceToSqr(who) < 64;
            Vec3 past = met ? foe.position().add(f.scale(2.7 + foe.getBbWidth() * 0.5)) : who.position().add(f.scale(4.8));
            if (!step(ctx, past, yaw) && !step(ctx, past.subtract(f.scale(1.2)), yaw)) step(ctx, who.position().add(f.scale(1.5)), yaw);
            kiru(ctx, tome);
        });
        ctx.later(KUSA, () -> ochiru(ctx, from, ki));
        ctx.later(HIRAKU, () -> hiraku(ctx, tome));
    }

    /** 足場のある所へ移る */
    private static boolean step(JutsuContext ctx, Vec3 at, float yaw) {
        Vec3 g = ctx.ground(at.add(0, 0.5, 0), 2.2, 3.5);
        return g != null && Mobility.blink(ctx.caster, g, yaw, Mth.clamp(ctx.caster.getXRot(), -10, 6), 0);
    }

    private static void shizuka(JutsuContext ctx, Tome tome, int t) {
        Vec3 c = ctx.caster.position();
        if (t % 8 == 0) for (LivingEntity e : ctx.enemies(c, HABA + 3)) {
            if (Boss.is(e)) e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 12, 1, false, false, false), ctx.caster);
            else e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 12, 4, false, false, false), ctx.caster);
        }
        for (Projectile p : ctx.level.getEntitiesOfClass(Projectile.class, new AABB(c, c).inflate(HABA, 14, HABA), p -> !p.onGround() && (p.getOwner() == null || ctx.isEnemy(p.getOwner())))) {
            tome.ya.putIfAbsent(p, p.isNoGravity());
            p.setNoGravity(true);
            // 向きだけは残す（矢が下を向かない）
            Vec3 v = p.getDeltaMovement();
            p.setDeltaMovement(v.lengthSqr() < 1e-6 ? v : v.normalize().scale(0.002));
            p.hurtMarked = true;
        }
    }

    /** 抜いた瞬間に、斬り口の高さに体があった者を覚える。まだ誰も気づかない */
    private static void kiru(JutsuContext ctx, Tome tome) {
        ctx.sound("futon.nagi.hitotachi", 1.4F, 1F);
        Vec3 eye = ctx.center();
        for (LivingEntity e : ctx.enemies(ctx.caster.position(), HABA)) {
            Vec3 g = ctx.ground(e.position().add(0, 0.3, 0), 0.4, 6);
            // 跳んでいた者の下を、刃は抜けている
            if (g != null && e.getY() - g.y > TAKA + 0.2) continue;
            if (e.distanceToSqr(ctx.caster) > 49 && !Targets.lineOfSight(ctx.level, eye, e)) continue;
            tome.kireta.add(e);
        }
    }

    /** 草も木も、同じ高さで落ちる */
    private static void ochiru(JutsuContext ctx, Vec3 from, boolean ki) {
        Terrain.by(ctx).clearPlants(from, HABA);
        if (!ki) return;
        List<Terrain.Dab> dabs = new ArrayList<>();
        for (Ki k : kigi(ctx.level, from)) for (BlockPos p : k.ue) dabs.add(new Terrain.Dab(p, null, 0));
        if (!dabs.isEmpty()) Terrain.by(ctx).strength(6F).debris(0, 0).spreadSpeed(64).paint(from, dabs);
    }

    private static void hiraku(JutsuContext ctx, Tome tome) {
        Vec3 c = ctx.caster.position(), f = tome.to;
        ctx.sound("futon.nagi.kaeru", 4F, 1F);
        for (Map.Entry<Projectile, Boolean> y : tome.ya.entrySet()) {
            Projectile p = y.getKey();
            if (p.isRemoved()) continue;
            p.setNoGravity(y.getValue());
            p.setDeltaMovement(f.scale(0.2).add(0, 0.05, 0));
            p.hurtMarked = true;
        }
        for (LivingEntity e : tome.kireta) {
            if (!e.isAlive() || e.level() != ctx.level) continue;
            double d = Targets.horizontalDistance(e.getBoundingBox(), c);
            ctx.fxOn(e, "kizu").dir(f).send();
            // 風は術者の背から来る。斬られた者は、その風に押されて前へ飛ぶ
            Hit.of(ctx).share(ctx.byCharge(0.72F, 1F) * (float) Mth.clamp(1.24 - 0.018 * d, 0.8, 1.2)).slash().heavy().from(e.position().subtract(f)).dir(f).knockback(1.5).launch(0.55).hitstop(5).unblockable().plain().sound("futon.nagi.hiraku").apply(e);
        }
    }

    /**
     * 斬り口より高い木。サーバーと画面の両方が、同じ世界から同じ答えを出す（近い順に 16 本まで）。
     * 幹の根元のブロックは切り株として残る。
     */
    public static List<Ki> kigi(Level level, Vec3 from) {
        List<BlockPos> roots = new ArrayList<>();
        BlockPos c = BlockPos.containing(from);
        int r = (int) HABA;
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-r, -5, -r), c.offset(r, 6, r))) {
            if (p.distToCenterSqr(from.x, p.getY() + 0.5, from.z) > HABA * HABA || !level.getBlockState(p).is(BlockTags.LOGS)) continue;
            BlockState low = level.getBlockState(p.below());
            if (low.is(BlockTags.DIRT) && level.getBlockState(p.above()).is(BlockTags.LOGS)) roots.add(p.above().immutable());
        }
        roots.sort(Comparator.comparingDouble((BlockPos p) -> p.distSqr(c)).thenComparingInt(BlockPos::getX).thenComparingInt(BlockPos::getZ));
        List<Ki> out = new ArrayList<>();
        Set<BlockPos> used = new HashSet<>();
        for (BlockPos root : roots) {
            if (out.size() >= 16 || used.contains(root)) continue;
            List<BlockPos> ue = new ArrayList<>();
            ArrayDeque<BlockPos> q = new ArrayDeque<>();
            q.add(root);
            used.add(root);
            while (!q.isEmpty() && ue.size() < 320) {
                BlockPos p = q.poll();
                ue.add(p);
                boolean log = level.getBlockState(p).is(BlockTags.LOGS);
                for (BlockPos n : BlockPos.betweenClosed(p.offset(-1, -1, -1), p.offset(1, 1, 1))) {
                    if (n.getY() < root.getY() || used.contains(n) || Math.abs(n.getX() - root.getX()) > 5 || Math.abs(n.getZ() - root.getZ()) > 5) continue;
                    BlockState s = level.getBlockState(n);
                    boolean leaf = s.is(BlockTags.LEAVES);
                    if (!leaf && !(log && s.is(BlockTags.LOGS))) continue;
                    // 葉どうしは面で繋がる所だけをたどる（隣の木へ移らないように）
                    if (leaf && !log && n.distManhattan(p) > 1) continue;
                    BlockPos k = n.immutable();
                    used.add(k);
                    q.add(k);
                }
            }
            out.add(new Ki(root, ue));
        }
        return out;
    }

    /** 相手が見えなくなっても、画面側で同じ相手を引けるように */
    @Nullable
    public static LivingEntity foe(Level level, int id) {
        Entity e = id < 0 ? null : level.getEntity(id);
        return e instanceof LivingEntity l ? l : null;
    }
}
