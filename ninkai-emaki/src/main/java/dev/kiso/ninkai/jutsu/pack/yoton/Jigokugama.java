package dev.kiso.ninkai.jutsu.pack.yoton;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.jutsu.pack.katon.Suzaku;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * 熔遁・地獄釜: 飯を炊くように、敵を煮る。
 * 地が沈み(2)、怒・笑・泣の鬼を鋳込んだ大釜がせり上がり(8)、縁から生えた鬼の手がまわりの者まで掴み込む(24〜)。
 * 木の大蓋を閉じ(56)、がたがたと五度跳ねるまで炊き、噴きこぼれて蓋ごと爆ぜる(84)。落ちた蓋の下も危ない。
 */
public final class Jigokugama extends Jutsu {
    /** 沈み始め / 釜が上がり始め / 上がりきる / 目を開く / 蓋が閉まる / 爆ぜる / 蓋が落ちる / 土へ帰り始め / 終わり */
    public static final int SIZUMU = 2, AGARU = 8, TATU = 17, ME = 18, FUTA = 56, BAKU = 84, OTIRU = 116, KAERU = 130, OWARI = 154;
    /** 蓋が跳ねる時。だんだん間が詰まる */
    public static final int[] GATA = {63, 69, 74, 78, 81};
    /** 模型 16px あたりのブロック、口の内側の半径、鍔の半径、縁の高さ、熔岩の面の高さ（すべて倍率 1 の時） */
    public static final float SIZE = 2.5F, KUTI = 4.2F, TUBA = 5.75F, FUTI = 4.15F, MEN = 2.0F;
    /** 手が伸びて掴むまで / 掴んでから釜へ落とすまで */
    public static final int NOBIRU = 9, HIKU = 10;
    private static final int[] TE = {24, 29, 34, 39, 44};
    private static final double REACH = 11;

    public Jigokugama(Properties p) {
        super(p);
    }

    /** 噴きこぼれ。三つの口から流れ出す熔岩。サーバーと見た目が同じ式で流す */
    public static Nagare kobore(net.minecraft.world.level.Level level, Vec3 at) {
        Nagare f = new Nagare(at.x, at.z, 13, Nagare.on(level));
        f.cooling = 1.5F;
        return f;
    }

    /** 噴きこぼれを 1tick 進める。t は爆ぜてからの tick */
    public static void nagasu(Nagare f, Vec3 at, float yaw, float s, int t) {
        if (t < 20) for (int i = 0; i < 3; i++) for (int k = -1; k <= 1; k++) {
            Vec3 d = YouganKyojin.way(yaw + i * 120 + k * 9), p = at.add(d.scale(6.6 * s));
            f.pour(p.x, at.y + 0.6, p.z, (0.20F - 0.007F * t) * s, d.x * 0.30, d.z * 0.30);
        }
        f.step();
    }

    /** 掴まれた者が釜の口まで運ばれる道。k は 0..1 */
    public static Vec3 hakobu(Vec3 from, Vec3 at, float s, float k) {
        Vec3 to = at.add(0, MEN * s - 0.6, 0);
        double top = Math.max(from.y, at.y + (FUTI + 1.2) * s);
        double y = k < 0.62 ? Mth.lerp(Mth.sin(k / 0.62F * Mth.HALF_PI), from.y, top) : Mth.lerp((k - 0.62F) / 0.38F * (k - 0.62F) / 0.38F, top, to.y);
        double q = k < 0.25 ? 0 : Mth.smoothstep((k - 0.25) / 0.75);
        return new Vec3(Mth.lerp(q, from.x, to.x), y, Mth.lerp(q, from.z, to.z));
    }

    private static final class Kama {
        final Map<LivingEntity, Integer> held = new HashMap<>();
        final Map<LivingEntity, Vec3> from = new HashMap<>();
        final Set<LivingEntity> burnt = new HashSet<>();
        Nagare flow;
        int seat;
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity prey = ctx.target(22, 16);
        Vec3 me = ctx.caster.position(), want = prey != null ? prey.position() : ctx.aimGround(17), d = want.subtract(me).multiply(1, 0, 1), f = d.lengthSqr() < 0.5 ? ctx.forward() : d.normalize();
        float s = (float) Mth.clamp(Suzaku.headroom(ctx.level, ctx.groundOr(want, 2, 8).add(0, 1, 0), 9) / 8, 0.5, 1);
        // 自分まで煮ないだけ離す。近すぎる相手は、鬼の手が運び込む
        if (d.length() < 9 * s) want = me.add(f.scale(9 * s));
        Vec3 at = ctx.groundOr(want.add(0, 1, 0), 3, 9);
        float yaw = (float) Math.toDegrees(Math.atan2(-f.x, -f.z));
        CutGuard.offer(ctx, 104);
        Terrain.by(ctx).lasting(460).clearPlants(at, TUBA * s + 1);
        Terrain.by(ctx).lasting(460).delay(SIZUMU).noRim().debris(12, 0.32F).lining(Terrain.MOLTEN).spreadSpeed(0.55).crater(at, (KUTI + 0.2) * s, 1.7 * s);
        ctx.soundAt(at, "yoton.jigokugama.sizumu", 2.4F, 1F);
        Kama k = new Kama();
        ctx.later(AGARU - 1, () -> ctx.soundAt(at.add(0, 1, 0), "yoton.jigokugama.agaru", 3F, 1F));
        ctx.later(ME, () -> ctx.soundAt(at.add(0, 3, 0), "yoton.jigokugama.me", 2.6F, 1F));
        JutsuZone.make(ctx, "yoton/jigokugama/kama").cylinder(KUTI * s, 5 * s).scale(s).param(Mth.positiveModulo(yaw, 360)).life(OWARI).fade(4).data(k).onTick(z -> niru(ctx, z, k, at, yaw, s)).place(at);
    }

    private static void niru(JutsuContext ctx, JutsuZone z, Kama k, Vec3 at, float yaw, float s) {
        int t = z.age();
        if (t == AGARU + 2) {
            // 土ごと持ち上げられ、口の中へ滑り落ちる
            for (LivingEntity e : ctx.enemies(at.add(0, 0.8, 0), (TUBA + 0.4) * s)) z.hit().share(0.12F).from(at).pull(at, 0.35).launch(0.35).fire(40).heavy().hitstop(3).apply(e);
        }
        for (int i : TE) if (t == i) te(ctx, z, k, at, s);
        hakobu(z, k, at, s);
        if (t > AGARU + 4 && t < BAKU) taku(ctx, z, k, at, s, t);
        if (t == FUTA) {
            ctx.soundAt(at.add(0, FUTI * s, 0), "yoton.jigokugama.futa", 3.4F, 1F);
            for (LivingEntity e : ctx.enemies(at.add(0, FUTI * s * 0.6, 0), KUTI * s + 0.6)) if (in(e, at, s, 0.4)) z.hit().share(0.08F).from(at.add(0, 6, 0)).push(new Vec3(0, -0.5, 0)).heavy().hitstop(4).apply(e);
        }
        if (t == FUTA + 5) ctx.soundAt(at.add(0, FUTI * s, 0), "yoton.jigokugama.fuki", 2.4F, 1F);
        for (int i = 0; i < GATA.length; i++) if (t == GATA[i]) ctx.soundAt(at.add(0, FUTI * s, 0), "yoton.jigokugama.gata", 1.8F + 0.25F * i, 0.94F + 0.05F * i);
        if (t == BAKU) bakuhatu(ctx, z, k, at, yaw, s);
        if (k.flow != null) {
            nagasu(k.flow, at, yaw, s, t - BAKU);
            if (t % 5 == 0) for (LivingEntity e : ctx.enemies(at, 13)) {
                double y = k.flow.surface(e.getX(), e.getZ());
                if (e.getY() < y + 0.25 && e.getY() > y - 1.2 && k.flow.heat[k.flow.cell(e.getX(), e.getZ())] > 0.25F) z.hit().share(0.04F).every("jigokugama_kobore", 10).from(at).knockback(0).fire(60).silent().noCombo().apply(e);
            }
        }
        if (t == KAERU) ctx.soundAt(at, "yoton.jigokugama.kaeru", 2.2F, 1F);
    }

    /** 釜の口の中にいるか */
    private static boolean in(LivingEntity e, Vec3 at, float s, double more) {
        double x = e.getX() - at.x, zz = e.getZ() - at.z, y = e.getY() - at.y;
        return x * x + zz * zz < (KUTI * s + more) * (KUTI * s + more) && y > -3 && y < FUTI * s + 0.4 && !(e instanceof Player p && p.getAbilities().flying);
    }

    /** 煮る。熔岩に浮かべ、縁へ寄る者を真ん中へ戻す */
    private static void taku(JutsuContext ctx, JutsuZone z, Kama k, Vec3 at, float s, int t) {
        boolean shut = t >= FUTA, jump = false;
        for (int i : GATA) jump |= t == i;
        float fill = Mth.clamp((t - AGARU - 4) / 10F, 0, 1);
        for (LivingEntity e : ctx.enemies(at.add(0, 1.5 * s, 0), KUTI * s + 3)) {
            if (k.held.containsKey(e) || !in(e, at, s, 0.5)) continue;
            if (!Boss.is(e)) {
                Vec3 out = e.position().subtract(at).multiply(1, 0, 1);
                double r = out.length(), side = (KUTI - 1.1) * s, y = at.y + Mth.lerp(fill, -1.4F * s, MEN * s - 0.62F * e.getBbHeight()) + 0.16 * Mth.sin(t * 0.33F + e.getId()), up = Mth.clamp((y - e.getY()) * 0.24, -0.22, 0.26);
                if (jump) up += 0.22;
                Vec3 v = r > side ? out.scale(-0.16 * (r - side + 0.4) / r) : new Vec3(-out.z, 0, out.x).scale(0.018);
                if (!(e instanceof Player)) e.setDeltaMovement(v.x, up, v.z);
                else if (t % 2 == 0) e.setDeltaMovement(e.getDeltaMovement().multiply(0.55, 0, 0.55).add(v.x, Math.min(up, shut ? 0.1 : 0.26), v.z));
                e.hurtMarked = true;
                e.resetFallDistance();
            }
            z.hit().share(shut ? 0.045F : 0.035F).every("jigokugama_niru", shut ? 7 : 10).from(at).knockback(0).fire(60).effect(MobEffects.MOVEMENT_SLOWDOWN, 20, 3).silent().noCombo().apply(e);
        }
    }

    /** 縁から手を出す。外にいる者を優先し、いなければ縁を越えて地を叩く */
    private static void te(JutsuContext ctx, JutsuZone z, Kama k, Vec3 at, float s) {
        LivingEntity prey = null;
        for (LivingEntity e : ctx.enemies(at.add(0, 1.5, 0), REACH * s + 1)) {
            if (in(e, at, s, 0.2) || k.held.containsKey(e) || k.burnt.contains(e)) continue;
            if (Targets.lineOfSight(ctx.level, at.add(0, (FUTI + 1) * s, 0), e)) {
                prey = e;
                break;
            }
        }
        float seat = 40 + 137.5F * k.seat++;
        if (prey == null) {
            if (k.seat % 2 == 0) return;
            Vec3 g = ctx.groundOr(at.add(YouganKyojin.way(z.fxParam() + seat).scale(8.4 * s)).add(0, 2, 0), 2, 7);
            ctx.fx("te", at).target(g).scale(s).params(0, 0).range(96).send();
            ctx.soundAt(g, "yoton.jigokugama.te", 1.5F, 0.94F + 0.1F * ctx.random.nextFloat());
            return;
        }
        LivingEntity e = prey;
        k.burnt.add(e);
        boolean boss = Boss.is(e);
        ctx.fx("te", at).target(e).scale(s).params(1, boss ? 0 : 1).range(96).send();
        ctx.soundAt(e.position(), "yoton.jigokugama.te", 1.8F, 0.94F + 0.1F * ctx.random.nextFloat());
        e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, NOBIRU + 2, 1, false, false), ctx.caster);
        ctx.later(NOBIRU, () -> {
            if (!e.isAlive() || e.distanceToSqr(at) > (REACH * s + 5) * (REACH * s + 5)) return;
            z.hit().share(0.10F).from(at).knockback(0).fire(50).heavy().hitstop(3).apply(e);
            ctx.soundAt(e.position(), "yoton.jigokugama.tukamu", 2F, 0.96F + 0.08F * ctx.random.nextFloat());
            if (boss) return;
            k.held.put(e, 0);
            k.from.put(e, e.position());
        });
    }

    private static void hakobu(JutsuZone z, Kama k, Vec3 at, float s) {
        k.held.entrySet().removeIf(h -> {
            LivingEntity e = h.getKey();
            int n = h.getValue() + 1;
            if (n > HIKU || !e.isAlive() || z.age() >= BAKU) return true;
            h.setValue(n);
            Vec3 v = hakobu(k.from.get(e), at, s, n / (float) HIKU).subtract(e.position());
            e.setDeltaMovement(v.length() > 2.2 ? v.normalize().scale(2.2) : v);
            e.hurtMarked = true;
            e.resetFallDistance();
            return false;
        });
    }

    private static void bakuhatu(JutsuContext ctx, JutsuZone z, Kama k, Vec3 at, float yaw, float s) {
        ctx.soundAt(at.add(0, 3, 0), "yoton.jigokugama.bakuha", 4F, 1F);
        // 蓋は、術者から見て斜め奥へ飛ぶ
        Vec3 land = ctx.groundOr(at.add(YouganKyojin.way(yaw + (ctx.random.nextBoolean() ? 118 : -118)).scale(10.5 * s)).add(0, 3, 0), 3, 9);
        ctx.fx("bakuha", at).target(land).scale(s).params(yaw).range(128).send();
        k.held.clear();
        for (LivingEntity e : ctx.enemies(at.add(0, 2 * s, 0), 10 * s)) {
            Vec3 out = e.position().subtract(at).multiply(1, 0, 1);
            double r = out.length();
            boolean in = in(e, at, s, 0.8);
            if (!in && !Targets.lineOfSight(ctx.level, at.add(0, (FUTI + 1) * s, 0), e)) continue;
            Vec3 go = r < 0.5 ? YouganKyojin.way(e.getId() * 77F) : out.scale(1 / r);
            float far = (float) Mth.clamp((r - KUTI * s) / (5.8 * s), 0, 1);
            z.hit().share(in ? 0.60F : 0.36F - 0.16F * far).from(at).dir(go).knockback(in ? 0.9 : 1.3 - 0.5 * far).launch(in ? 1.15 : 0.75 - 0.3 * far).fire(100).heavy().hitstop(in ? 6 : 4).unblockable().apply(e);
        }
        Terrain.by(ctx).lasting(460).spreadSpeed(1.2F).surface(at, 9 * s, Terrain.SCORCHED);
        k.flow = kobore(ctx.level, at);
        ctx.later(OTIRU - BAKU, () -> {
            ctx.soundAt(land, "yoton.jigokugama.futa_otiru", 2.6F, 1F);
            for (LivingEntity e : ctx.enemies(land.add(0, 1, 0), 4 * s)) Hit.of(ctx).share(0.14F).from(land).knockback(0.4).launch(0.3).heavy().hitstop(4).apply(e);
        });
    }
}
