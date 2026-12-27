package dev.kiso.ninkai.jutsu.pack.katon;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.entity.JutsuEntity;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 火遁・吊り提灯: 照準の先の宙に、見えない軒へ掛けるように赤い提灯を一つ吊る。六つまで。灯りとして残り、下を通った敵には一つだけ落ちる。
 * しゃがんで使うと指で糸を切り、吊った提灯が近い順に落ちる。落ちる提灯は、近くの敵の方へ振れてから離れる。割れた火の油は輪に広がって燃える。
 */
public final class TsuriChouchin extends Jutsu {
    public static final int MOST = 6, LIFE = 500, OPEN = 12;
    /** 見た目へ渡す段: 番号 + 10×(0=吊る 1=揺れて切れかけ 2=落ちる) */
    public static final int YURE = 10, OCHI = 20;
    private static final double REACH = 24, HIGH = 4.4;
    private static final ResourceLocation KIND = NkId.of("katon/tsuri_chouchin/akari");
    /** 続けて浴びた油は軽くなる */
    private static final Map<LivingEntity, Long> NURE = new WeakHashMap<>();

    public TsuriChouchin(Properties p) {
        super(p);
    }

    private static final class Akari {
        final int no;
        int wait = -1;
        boolean fall;
        Vec3 drift = Vec3.ZERO;
        double down;

        Akari(int no) {
            this.no = no;
        }
    }

    @Override
    public void execute(JutsuContext ctx) {
        List<JutsuZone> mine = mine(ctx.caster);
        if (ctx.sneaking() && !mine.isEmpty()) {
            kiru(ctx, mine);
            return;
        }
        if (mine.size() >= MOST) mine.stream().max(Comparator.comparingInt(JutsuEntity::age)).ifPresent(z -> yurasu(z, 2));
        int no = 0;
        for (boolean used = true; used && no < MOST - 1; no += used ? 1 : 0) {
            int k = no;
            used = mine.stream().anyMatch(z -> z.data instanceof Akari a && a.no == k);
        }
        Vec3 at = place(ctx, mine);
        ctx.sound("katon.tsuri_chouchin.tomosu", 0.9F, 1F);
        ctx.fxOn("tobasu").target(at).range(64).send();
        int n = no;
        ctx.later(4, () -> {
            ctx.soundAt(at, "katon.tsuri_chouchin.tsuru", 1.3F, 0.96F + 0.02F * n);
            JutsuZone.make(ctx, "katon/tsuri_chouchin/akari").sphere(0.6F).life(LIFE).fade(14).param(n).data(new Akari(n)).onTick(z -> tick(ctx, z)).place(at);
        });
    }

    /** 術者が吊っている、まだ落ちていない提灯 */
    private static List<JutsuZone> mine(LivingEntity who) {
        List<JutsuZone> out = new ArrayList<>();
        for (JutsuEntity e : JutsuEntity.all(who.level())) {
            if (e instanceof JutsuZone z && z.isAlive() && !z.ending() && z.owner() == who && KIND.equals(z.fxKind()) && z.data instanceof Akari a && !a.fall) out.add(z);
        }
        out.sort(Comparator.comparingDouble(z -> z.distanceToSqr(who)));
        return out;
    }

    /** 吊る場所。天井が低ければその下に。先の提灯と重なるなら、輪を描くように隣へずらす */
    private static Vec3 place(JutsuContext ctx, List<JutsuZone> mine) {
        LivingEntity t = ctx.target(REACH);
        Vec3 g = t != null ? ctx.groundOr(t.position(), 1, 6) : ctx.aimGround(REACH), best = null;
        for (int i = 0; i < 14; i++) {
            double a = i * 2.39996 + 0.6, r = i == 0 ? 0 : 1.7 + 0.18 * i;
            Vec3 p = ctx.groundOr(g.add(Math.cos(a) * r, 1, Math.sin(a) * r), 2, 4);
            HitResult h = ctx.level.clip(new ClipContext(p.add(0, 0.4, 0), p.add(0, HIGH + 0.9 + 0.35 * (i % 3), 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ctx.caster));
            Vec3 at = h.getLocation().subtract(0, 0.9, 0);
            if (best == null) best = at;
            if (at.y - p.y < 1.6) continue;
            if (mine.stream().allMatch(z -> z.position().subtract(at).horizontalDistanceSqr() > 2.4)) return at;
        }
        return best;
    }

    private static void kiru(JutsuContext ctx, List<JutsuZone> mine) {
        ctx.anim("jutsu_tsuri_chouchin_kiru");
        ctx.later(5, () -> {
            ctx.sound("katon.tsuri_chouchin.kiru", 1.4F, 1F);
            int i = 0;
            for (JutsuZone z : mine) {
                if (!z.isAlive() || z.ending()) continue;
                ctx.fxOn("ito").target(z.position().add(0, 0.6, 0)).params(i).range(64).send();
                yurasu(z, 2 + 3 * i++);
            }
        });
    }

    private static void yurasu(JutsuZone z, int wait) {
        if (!(z.data instanceof Akari a) || a.fall || a.wait >= 0) return;
        a.wait = wait;
        z.setParam(a.no + YURE);
    }

    private static void tick(JutsuContext ctx, JutsuZone z) {
        Akari a = (Akari) z.data;
        if (a.fall) {
            a.down = Math.min(1.1, a.down + 0.085);
            z.setVelocity(new Vec3(a.drift.x, -a.down, a.drift.z));
            Vec3 g = ctx.ground(z.position(), 0.6, 1.4 + a.down);
            boolean hit = ctx.enemies(z.position(), 0.75).stream().anyMatch(LivingEntity::isAlive);
            if (hit || g != null && z.position().y - g.y < 0.5 + a.down * 0.5 || z.position().y < ctx.level.getMinBuildHeight()) wareru(ctx, z, g);
            return;
        }
        if (a.wait > 0) a.wait--;
        else if (a.wait == 0) {
            // 糸が切れる。振れた先の敵へ
            a.fall = true;
            z.setParam(a.no + OCHI);
            z.setLife(z.age() + 60);
            LivingEntity e = ctx.enemies(z.position().add(0, -3, 0), 6).stream().filter(t -> t.position().subtract(z.position()).horizontalDistance() < 4.5 && t.getY() < z.getY()).min(Comparator.comparingDouble(t -> t.position().subtract(z.position()).horizontalDistanceSqr())).orElse(null);
            if (e != null) {
                double fall = Math.max(4, Math.sqrt(2 * Math.max(0.5, z.getY() - e.getY() - 1) / 0.085));
                Vec3 d = e.position().add(e.getDeltaMovement().multiply(fall, 0, fall)).subtract(z.position()).multiply(1, 0, 1).scale(1 / fall);
                a.drift = d.length() > 0.5 ? d.normalize().scale(0.5) : d;
            }
            ctx.soundAt(z.position(), "katon.tsuri_chouchin.ochiru", 1.2F, 1F);
        } else if (z.age() > OPEN + 4 && (z.age() + a.no) % 4 == 0) {
            // 真下へ来た敵に、いちばん近い一つだけが落ちる
            boolean busy = false;
            for (JutsuEntity o : JutsuEntity.all(z.level())) busy |= o != z && o instanceof JutsuZone n && n.owner() == z.owner() && n.data instanceof Akari b && b.wait >= 0 && n.distanceToSqr(z) < 81;
            if (busy) return;
            for (LivingEntity e : ctx.enemies(z.position().add(0, -2.6, 0), 4)) {
                if (e.getY() < z.getY() - 0.8 && e.position().subtract(z.position()).horizontalDistanceSqr() < 2.1 * 2.1) {
                    yurasu(z, 5);
                    return;
                }
            }
        }
    }

    private static void wareru(JutsuContext ctx, JutsuZone z, Vec3 g) {
        Vec3 at = g != null ? g : ctx.groundOr(z.position(), 0.5, 3);
        ctx.fx("wareru", at).params((float) (z.getY() - at.y)).range(96).send();
        ctx.soundAt(at, "katon.tsuri_chouchin.wareru", 1.9F, 1F);
        long now = ctx.level.getGameTime();
        for (LivingEntity e : ctx.enemies(at.add(0, 0.8, 0), 2.6)) {
            boolean wet = now - NURE.getOrDefault(e, -100L) < 24;
            NURE.put(e, now);
            Hit.of(ctx).share(wet ? 0.34F : 0.66F).from(at).knockback(0.35).launch(0.26).fire(80).plain().apply(e);
        }
        JutsuZone.make(ctx, "katon/tsuri_chouchin/abura").cylinder(2.7F, 1.3F).grow(0.25F, 7).every(12).life(54).fade(12).followGround()
            .onHit((o, e) -> Hit.of(ctx).share(0.06F).from(o.position()).knockback(0).silent().fire(40).hitstop(0).noCombo().every("abura", 10).apply(e)).place(at);
        Terrain.by(ctx).surface(at, 1.8, Terrain.SCORCHED);
        Terrain.by(ctx).ignite(at, 1.8, 0.12F);
        z.finish();
    }
}
