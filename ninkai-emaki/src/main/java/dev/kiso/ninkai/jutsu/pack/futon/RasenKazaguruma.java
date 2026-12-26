package dev.kiso.ninkai.jutsu.pack.futon;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 風遁・千本風車: 一本の紙の風車にひと息。野に千本が芽吹き、夕焼けの空に大風車が開いて敵を木の葉のように巻き上げる。
 * 指で一本を止めると、千本も風も音も止まる。離すと、溜まった風が逆回りに爆ぜる。
 * 時刻はすべて放ってからの tick。見た目（RasenKazagurumaFx）も同じ数字で動く。
 */
public final class RasenKazaguruma extends Jutsu {
    /** 息 / 野に芽吹き始める / 竹が突き出す / 羽根が開き始める(1枚3tick) / 舞い上げ / 指が止める / 離す / 終わり */
    public static final int IBUKI = 10, ME = 22, TATSU = 42, HANE = 49, MAU = 58, TOME = 106, HANATSU = 122, OWARI = 190;
    /** 芽吹きの波の速さ（ブロック/tick） */
    public static final float NAMI = 1.45F;
    /** 敵が回る輪の半径と、地面からの高さ */
    public static final float WA = 6.4F, TAKASA = 8.6F;

    public RasenKazaguruma(Properties p) {
        super(p);
    }

    private static final class Mai {
        final Map<Integer, Float> angle = new HashMap<>();
        final List<LivingEntity> held = new ArrayList<>();
    }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 aim = ctx.aimGround(26), f = ctx.forward();
        Vec3 foot = ctx.groundOr(ctx.caster.position(), 1, 4);
        // 近すぎると、術者まで羽根の下に入る
        Vec3 flat = aim == null ? f.scale(16) : aim.subtract(foot).multiply(1, 0, 1);
        double dist = Mth.clamp(flat.length(), 9, 26);
        if (flat.lengthSqr() > 0.5) f = flat.normalize();
        Vec3 way = f, at = ctx.groundOr(foot.add(f.scale(dist)).add(0, aim == null ? 0 : Mth.clamp(aim.y - foot.y, -8, 8), 0), 6, 14);
        float s = ctx.byCharge(0.75F, 1F);
        CutGuard.offer(ctx, OWARI + 12);
        ctx.fxOn("senbon").pos(foot).dir(way).target(at).scale(s).range(200).send();
        ctx.anim("kaza_ibuki");
        ctx.sound("futon.rasen_kazaguruma.ibuki", 1.2F, 1F);
        ctx.later(TATSU - 4, () -> ctx.anim("kaza_kakage"));
        ctx.later(TOME - 8, () -> ctx.anim("kaza_tome"));
        ctx.later(HANATSU + 29, () -> ctx.anim("kaza_nagori"));

        // 芽吹きの波が足もとを通ると、体が浮く
        Set<Integer> felt = new HashSet<>();
        for (int i = 0; i < 20; i++) {
            float r = 1 + i * NAMI;
            ctx.later(ME + i, () -> {
                for (LivingEntity t : ctx.enemies(foot.add(0, 1, 0), r)) {
                    if (Math.abs(t.getY() - foot.y) > 8 || !felt.add(t.getId())) continue;
                    Hit.of(ctx).share(0.12F).from(foot).knockback(0).launch(0.34).hitstop(0).apply(t);
                }
            });
        }
        // 竹が地を割る。ここから先は、術者が倒れても止まらない（ただし山場は術者の指が決める）
        Vec3 root = at.add(way.scale(10 * s));
        ctx.later(TATSU, () -> {
            Vec3 g = ctx.groundOr(root, 5, 9);
            Terrain.by(ctx).strength(6F).debris(26, 0.75F).crater(g, 2.6, 1.3);
            ctx.soundAt(g, "futon.rasen_kazaguruma.take", 3.4F, 1F);
        });
        Mai mai = ctx.data(Mai.class, Mai::new);
        Vec3 hub = at.add(way.scale(1.5)).add(0, TAKASA * s, 0), right = new Vec3(-way.z, 0, way.x);
        for (int i = MAU; i < HANATSU; i++) {
            int t = i;
            ctx.later(t, () -> dance(ctx, mai, at, hub, right, way, t));
        }
        ctx.later(HANATSU, () -> release(ctx, mai, foot, at, hub, s));
    }

    /** 敵を、大風車の前の傾いた輪へ吸い上げて回す。指が止めたら、宙に縫い留める */
    private static void dance(JutsuContext ctx, Mai mai, Vec3 at, Vec3 hub, Vec3 right, Vec3 f, int t) {
        boolean still = t >= TOME - 1;
        if (!still && t < TOME - 14) for (LivingEntity e : Targets.cylinder(ctx.caster, ctx.level, at.subtract(0, 3, 0), 11.5, 16)) {
            if (mai.angle.containsKey(e.getId())) continue;
            Vec3 d = e.position().subtract(at);
            mai.angle.put(e.getId(), (float) Math.atan2(d.dot(f) + 0.01 * mai.held.size(), d.dot(right)) + mai.held.size() * 0.9F);
            mai.held.add(e);
            if (!Boss.is(e)) NkAnim.play(e, "kirimomi");
        }
        // 輪は術者の側へ起きて見える
        Vec3 up = f.scale(0.72).add(0, 0.70, 0);
        for (LivingEntity e : mai.held) {
            if (!e.isAlive() || e.isRemoved()) continue;
            boolean boss = Boss.is(e);
            e.resetFallDistance();
            if (still) {
                if (!boss) e.setDeltaMovement(0, e.isNoGravity() ? 0 : 0.02, 0);
                if (t == TOME - 1 && !boss) {
                    NkAnim.stop(e, "kirimomi");
                    NkAnim.play(e, "sora_ue");
                }
            } else {
                float a = mai.angle.merge(e.getId(), 0.155F, Float::sum);
                double r = WA * (0.72 + 0.28 * Math.sin(e.getId() * 2.4 + t * 0.05));
                Vec3 want = hub.add(right.scale(Math.cos(a) * r)).add(up.scale(Math.sin(a) * r)).subtract(0, e.getBbHeight() * 0.5, 0), d = want.subtract(e.position());
                double k = boss ? 0.03 : Mth.clamp((t - MAU) / 14.0, 0.15, 1) * 0.34, l = d.length();
                Vec3 v = d.scale(k);
                if (l * k > 1.25) v = d.scale(1.25 / l);
                e.setDeltaMovement(boss ? e.getDeltaMovement().add(v) : v);
                if ((t - MAU) % 9 == 5) Hit.of(ctx).share(0.055F).silent().from(hub).knockback(0).hitstop(0).hitstun(12).apply(e);
            }
            e.hurtMarked = true;
        }
    }

    private static void release(JutsuContext ctx, Mai mai, Vec3 foot, Vec3 at, Vec3 hub, float s) {
        ctx.soundAt(at.add(0, 6, 0), "futon.rasen_kazaguruma.hanatsu", 5F, 1F);
        Set<Integer> hit = new HashSet<>();
        for (LivingEntity e : mai.held) {
            if (!e.isAlive()) continue;
            NkAnim.stop(e, "sora_ue");
            hit.add(e.getId());
            Vec3 d = e.position().subtract(hub).add(0, 0.5, 0);
            Hit.of(ctx).share(0.86F).heavy().slash().from(hub).dir(d.multiply(1, 0, 1).lengthSqr() < 0.1 ? ctx.forward() : d.multiply(1, 0, 1).normalize()).knockback(2.1).launch(0.25).hitstop(0).apply(e);
        }
        // 突風は輪になって野を走る
        ctx.detached(1, 1, 12, i -> {
            double r = 3 + i * 2.2;
            for (LivingEntity e : ctx.enemies(at.add(0, 2, 0), r)) {
                if (!hit.add(e.getId())) continue;
                Hit.of(ctx).share((float) Mth.clamp(0.80 - 0.018 * r, 0.4, 0.8)).heavy().from(at).knockback(1.9).launch(0.62).apply(e);
            }
        });
        // 野に残る風車の形の傷。四本の弧が、逆回りに走る
        for (int k = 0; k < 4; k++) {
            List<Vec3> path = new ArrayList<>();
            for (int i = 0; i < 13; i++) {
                double r = 2.5 + i * 0.95 * s, a = k * Math.PI / 2 - i * 0.115;
                Vec3 g = ctx.ground(at.add(Math.cos(a) * r, 0, Math.sin(a) * r), 4, 6);
                if (g == null) break;
                path.add(g);
            }
            if (path.size() > 3) Terrain.by(ctx).strength(3F).debris(7, 0.8F).spreadSpeed(2.4).noRim().rift(path, 1.5, 1.2);
        }
        Terrain.by(ctx).clearPlants(at, 11);
    }
}
