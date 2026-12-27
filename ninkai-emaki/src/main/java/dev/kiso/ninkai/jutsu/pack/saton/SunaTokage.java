package dev.kiso.ninkai.jutsu.pack.saton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.Mobility;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 砂遁・砂蜥蜴。
 * 題: 尾を切って逃げる。人の形を惜しまない、逃げ足のうまさ。
 * 流れ: 体が崩れる → 低い蜥蜴になって地も壁もかまわず走る → 砂が立って人に戻る。切った尾は跳ね続け、寄ってきた者の足を砂の輪で締める。
 * 見せ場: 置いていかれた尾の、必死な跳ねぶり。
 *
 * 時刻は放ってからの tick。見た目（SunaTokageFx）と動き（player/jutsu_suna_tokage）も同じ数を読む。
 */
public final class SunaTokage extends Jutsu {
    /** 崩れて走り出す / 走る長さ / 人に戻る / 尾が砂に戻る */
    public static final int HASHIRU = 3, NAGASA = 10, MODORU = HASHIRU + NAGASA, SHIPPO = 74, WA = 34;
    public static final double HAYASA = 0.8;

    public SunaTokage(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity me = ctx.caster;
        Vec3 at = ctx.groundOr(me.position().add(0, 0.2, 0), 1, 3), f = muki(ctx);
        List<Vec3> michi = michi(ctx.level, me, f);
        ctx.fxOn("hashiru").pos(at).dir(f).range(64).send();
        Mobility.root(me, HASHIRU);
        Mobility.iframes(me, MODORU + 2);
        // 同じ速さが続く間は一度に頼む（本人のクライアントが動かす）。獣や忍びは毎 tick 押す
        for (int i = 0; i < michi.size(); ) {
            int n = 1;
            while (ctx.player() != null && i + n < michi.size() && michi.get(i + n).equals(michi.get(i))) n++;
            Vec3 v = michi.get(i);
            int len = n;
            boolean last = i + n >= michi.size();
            ctx.later(HASHIRU + i, () -> Mobility.rush(me, v, len, last ? 0.15F : 1));
            i += n;
        }
        ctx.later(HASHIRU, () -> nigeru(ctx, at));
        Set<Integer> done = new HashSet<>();
        ctx.fx("shippo", at.add(f.scale(-0.35))).dir(f).range(64).send();
        ctx.detached(HASHIRU + 2, 2, (SHIPPO - HASHIRU) / 2 - 2, t -> shippo(ctx, at, t, done));
    }

    /** 忍びは敵から離れる向きへ。人が使う時は見ている方へ、しゃがめば後ろへ */
    private static Vec3 muki(JutsuContext ctx) {
        LivingEntity t = ctx.player() == null ? ctx.target(16) : null;
        if (t != null) {
            Vec3 d = ctx.caster.position().subtract(t.position()).multiply(1, 0, 1);
            if (d.lengthSqr() > 0.01) return d.normalize();
        }
        return ctx.sneaking() ? ctx.forward().scale(-1) : ctx.forward();
    }

    /** 走る道の、1 tick ごとの速さ。段は乗り越え、壁は登り、低い所へは這い下りる */
    private static List<Vec3> michi(ServerLevel level, LivingEntity me, Vec3 f) {
        List<Vec3> out = new ArrayList<>();
        AABB box = me.getBoundingBox().deflate(0.05);
        Vec3 go = f.scale(HAYASA);
        for (int i = 0; i < NAGASA; i++) {
            Vec3 v;
            if (level.noCollision(me, box.move(go))) {
                v = go;
                for (double y = 0.7; y >= 0.2; y -= 0.25) {
                    if (!level.noCollision(me, box.move(go.add(0, -y, 0)))) continue;
                    v = go.add(0, -y, 0);
                    break;
                }
                // 平らな地面では、下へ押しつけない
                if (v.y > -0.3) v = go;
            } else v = level.noCollision(me, box.move(0, HAYASA, 0)) ? new Vec3(0, HAYASA, 0).add(f.scale(0.02)) : Vec3.ZERO;
            out.add(v);
            box = box.move(v);
        }
        // 壁の途中で時が切れたら、もう一息で上へ出る
        for (int i = 0; i < 6 && out.get(out.size() - 1).y > 0.5; i++) {
            boolean open = level.noCollision(me, box.move(go));
            Vec3 v = open ? go : new Vec3(0, HAYASA, 0);
            if (!open && !level.noCollision(me, box.move(v))) break;
            out.add(v);
            box = box.move(v);
        }
        return out;
    }

    /** 追っていた者の目は、跳ねる尾へ移る */
    private static void nigeru(JutsuContext ctx, Vec3 at) {
        for (LivingEntity e : ctx.enemies(at, 14)) {
            if (e instanceof Mob m && m.getTarget() == ctx.caster && m.getMaxHealth() < 100) {
                m.setTarget(null);
                m.getNavigation().moveTo(at.x, at.y, at.z, 1.2);
            }
        }
    }

    private static void shippo(JutsuContext ctx, Vec3 at, int t, Set<Integer> done) {
        for (LivingEntity e : ctx.enemies(at, 12)) {
            double d = Math.max(0, Math.hypot(e.getX() - at.x, e.getZ() - at.z) - e.getBbWidth() * 0.5);
            if (d < 1.15 && Math.abs(e.getY() - at.y) < 1.6) {
                if (!done.add(e.getId())) continue;
                Hit.of(ctx).share(done.size() == 1 ? 1.0F : 0.6F).from(at).knockback(0).effect(NkEffects.BOUND, WA).apply(e);
                ctx.fxOn(e, "wa").send();
            } else if (t < 24 && t % 4 == 0 && e instanceof Mob m && m.getTarget() == null && m.getMaxHealth() < 100 && !done.contains(e.getId())) {
                m.getNavigation().moveTo(at.x, at.y, at.z, 1.2);
                m.getLookControl().setLookAt(at.x, at.y + 0.3, at.z);
            }
        }
    }
}
