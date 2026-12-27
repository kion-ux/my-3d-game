package dev.kiso.ninkai.jutsu.pack.futon;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.Mobility;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.combat.Targets;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 風遁・千羽白鷺: 幻の水田から白鷺の群れが立ち、空で一羽の大鳥に集まる。
 * ひと羽ばたきで地を伏せ、ふた羽ばたきで敵を空へ上げ、最後に大鳥ごと通り抜けて千羽に散る。
 * 時刻はすべて発動からの tick。見た目（ShirasagiFx）も同じ数字と {@link #michi} で動く。
 */
public final class Shirasagi extends Jutsu {
    /** 飛び立ち / 集まり始める / 一羽になる / ひと羽ばたき / ふた羽ばたき / 急降下 / 通り抜ける / 終わり */
    public static final int TOBITATSU = 5, YORU = 26, SORO = 40, HITO = 46, FUTA = 58, OCHIRU = 66, NUKE = 74, OWARI = 100;
    /** 羽ばたきの届く半径 / 大鳥の高さ / 翼を広げた長さの半分 */
    public static final float WA = 9F, SORA = 11.5F, TSUBASA = 9F;

    public Shirasagi(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity who = ctx.caster;
        Vec3 from = ctx.groundOr(who.position(), 1, 4);
        LivingEntity foe = ctx.target(30, 22);
        Vec3 aim = foe != null ? foe.position() : ctx.aimGround(16);
        Vec3 to = aim == null ? ctx.forward().scale(12) : aim.subtract(from).multiply(1, 0, 1);
        Vec3 f = to.lengthSqr() < 0.5 ? ctx.forward() : to.normalize();
        // 術者を巻き込まない所まで離す
        Vec3 at = ctx.groundOr(from.add(f.scale(Mth.clamp(to.length(), 7, 30))).add(0, aim == null ? 0 : Mth.clamp(aim.y - from.y, -10, 10), 0), 5, 14);
        HitResult roof = ctx.level.clip(new ClipContext(at.add(0, 1, 0), at.add(0, SORA + 4, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, who));
        float high = roof.getType() == HitResult.Type.MISS ? SORA : (float) Mth.clamp(roof.getLocation().y - at.y - 2, 4, SORA);
        CutGuard.offer(ctx, OWARI);
        Mobility.root(who, NUKE);
        ctx.fxOn("mai").pos(from).dir(f).target(at).params(high).range(180).send();
        ctx.sound("futon.shirasagi.tobitatsu", 2.4F, 1F);
        ctx.later(YORU, () -> ctx.soundAt(at.add(0, high, 0), "futon.shirasagi.yoru", 3F, 1F));

        // 一. 空気の掌が、円く押し伏せる
        ctx.later(HITO, () -> {
            ctx.soundAt(at.add(0, 3, 0), "futon.shirasagi.habataki", 4F, 0.92F);
            Terrain.by(ctx).clearPlants(at, WA);
            for (LivingEntity e : ctx.enemies(at, WA)) {
                if (e.getY() - at.y > high) continue;
                Hit.of(ctx).share(0.26F).from(at.add(0, 6, 0)).dir(new Vec3(0, -1, 0)).knockback(0).launch(0).hitstop(3).hitstun(16).stagger(14).plain().sound("futon.shirasagi.fuseru").apply(e);
                if (!Boss.is(e)) {
                    e.setDeltaMovement(e.getDeltaMovement().multiply(0.1, 0, 0.1).add(0, -0.6, 0));
                    e.hurtMarked = true;
                }
            }
        });
        // 二. 返す羽で、風ごと空へ
        ctx.later(FUTA, () -> {
            ctx.soundAt(at.add(0, 3, 0), "futon.shirasagi.habataki", 4F, 1.1F);
            for (LivingEntity e : ctx.enemies(at, WA + 1)) {
                Vec3 in = at.subtract(e.position()).multiply(1, 0, 1);
                Hit.of(ctx).share(0.24F).from(at.subtract(0, 1, 0)).dir(new Vec3(0, 1, 0)).knockback(0).launch(0.98).hitstop(2).hitstun(26).plain().apply(e);
                if (Boss.is(e)) continue;
                e.setDeltaMovement(e.getDeltaMovement().add(in.scale(0.05)));
                e.hurtMarked = true;
            }
        });
        // 三. 大鳥が降り、体ごと通り抜ける
        Set<Integer> cut = new HashSet<>();
        ctx.later(OCHIRU, () -> ctx.soundAt(at.add(0, high, 0), "futon.shirasagi.kudaru", 4F, 1F));
        for (int i = OCHIRU + 3; i <= NUKE + 4; i++) {
            int t = i;
            ctx.later(i, () -> {
                Vec3 p = michi(from, at, f, high, t), q = michi(from, at, f, high, t + 1), way = q.subtract(p);
                // 後ろへ回り込む間は当たらない。前へ抜ける時だけ
                if (way.dot(f) <= 0.05) return;
                for (LivingEntity e : ctx.enemies(p, 7)) {
                    if (cut.contains(e.getId()) || Targets.horizontalDistance(e.getBoundingBox(), p) > 6 || Math.abs(e.getY() + e.getBbHeight() * 0.5 - p.y) > 4.5) continue;
                    cut.add(e.getId());
                    Hit.of(ctx).share(0.62F).slash().heavy().from(p.subtract(way)).dir(f).knockback(1.6).launch(0.30).hitstop(5).plain().sound("futon.shirasagi.nuke").apply(e);
                    ctx.fxOn(e, "hane").dir(f).send();
                }
            });
        }
    }

    /**
     * 大鳥の芯の通る道。空で羽ばたき（{@link #SORO}〜）、身を反らせて一度浮き、的の胸の高さを抜けて前へ昇る。
     * サーバーの当たりと画面の絵が、同じ式を使う。
     */
    public static Vec3 michi(Vec3 from, Vec3 at, Vec3 f, float high, double t) {
        Vec3 top = at.subtract(f.scale(2.5)).add(0, high, 0);
        if (t <= OCHIRU) {
            // 打ち下ろすたびに、体は少し浮く
            double a = t < HITO ? 0 : t < FUTA ? Math.sin(Math.min(1, (t - HITO) / 9) * Math.PI) : 1.35 * Math.sin(Math.min(1, (t - FUTA) / 8) * Math.PI * 0.62);
            return top.add(f.scale(-0.8 * Math.max(0, a))).add(0, 0.9 * a, 0);
        }
        Vec3 a = michi(from, at, f, high, OCHIRU), b = at.subtract(f.scale(9)).add(0, high * 0.55, 0), c = at.subtract(f.scale(1)).add(0, 1.7, 0), d = at.add(f.scale(17)).add(0, 12, 0);
        double k = (t - OCHIRU) / (NUKE - OCHIRU);
        if (k <= 1) {
            // 後ろへ回り込んでから、低く突っ込む
            double u = k * k * (1.6 - 0.6 * k), v = 1 - u;
            return a.scale(v * v).add(b.scale(2 * u * v)).add(c.scale(u * u));
        }
        double u = Math.min(1, (t - NUKE) / 14.0), v = 1 - u, w = 1 - v * v;
        Vec3 m = at.add(f.scale(8)).add(0, 1.8, 0);
        return c.scale((1 - w) * (1 - w)).add(m.scale(2 * w * (1 - w))).add(d.scale(w * w));
    }
}
