package dev.kiso.ninkai.jutsu.pack.mokuton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuSerpent;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.CastManager;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * 木遁・樹獅子青嵐: 笛と太鼓。術者の背で地が割れ、朱塗りの獅子頭が若葉の幕を引いて躍り出る。
 * 術者の頭を軽く噛んで厄を落とし、左右へ大きく振れながら敵へ舞い込み、歯を三度鳴らして災い（敵の強化）ごと噛み砕く。
 * 高く伸び上がって見得を切り、青葉の嵐になって散る。
 */
public final class JujishiAoarashi extends Jutsu {
    /** 発動からの tick: 地が割れる / 厄除けのひと噛み / 三度の噛みつき / 見得 / 散る */
    public static final int DERU = 10, YAKU = 21, KAMI1 = 35, KAMI2 = 45, KAMI3 = 55, MIE = 68, CHIRU = 79;
    /** 獅子頭の大きさ（模型 16px を何ブロックにするか）と、首から口までの隔たり、走る時の首の高さ */
    public static final float SIZE = 2.1F;
    public static final double KUCHI = 3.9, TAKASA = 3.5;
    /** 幕の胴の長さ */
    public static final float NAGASA = 19;

    public JujishiAoarashi(Properties p) {
        super(p);
    }

    /** 一回の舞いの覚え書き */
    private static final class Mai {
        Vec3 way = Vec3.ZERO, from = Vec3.ZERO, v0 = Vec3.ZERO, to = Vec3.ZERO, v1 = Vec3.ZERO, focus = Vec3.ZERO;
        int start, end;
        double sway;
        @Nullable LivingEntity prey;
        final Set<Integer> bitten = new HashSet<>(), blessed = new HashSet<>();
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity prey = ctx.target(28, 24);
        Vec3 me = ctx.caster.position(), want = prey != null ? prey.position() : ctx.aimGround(20), flat = want.subtract(me).multiply(1, 0, 1);
        Mai m = ctx.data(Mai.class, Mai::new);
        m.way = flat.lengthSqr() < 1 ? ctx.forward() : flat.normalize();
        m.focus = ctx.groundOr(me.add(m.way.scale(Mth.clamp(flat.length(), 7, 22))).add(0, 1, 0), 4, 10);
        m.prey = prey;
        // 術者の背から。壁を背にしていたら、すぐ足もとから
        Vec3 back = me.subtract(m.way.scale(5.2)), hole = Targets.clear(ctx.level, me.add(0, 1.2, 0), back.add(0, 1.2, 0), ctx.caster) ? ctx.groundOr(back.add(0, 1, 0), 3, 5) : me.subtract(m.way.scale(1.5));
        CutGuard.offer(ctx, CHIRU + 14);
        // 囃子と舞いは、目元の帯が開ける頃に始まる
        ctx.later(DERU - 5, () -> ctx.sound("mokuton.jujishi_aoarashi.hayashi", 2.4F, 1F));
        ctx.fx("wareru", hole).entity(ctx.caster).dir(m.way).target(m.focus).range(128).send();
        ctx.later(DERU - 2, () -> {
            if (ctx.caster.isAlive() && !CastManager.isBusy(ctx.caster) && !ctx.caster.swinging) ctx.anim("shishimai");
        });
        ctx.later(DERU, () -> {
            ctx.soundAt(hole, "mokuton.jujishi_aoarashi.deru", 2.6F, 1F);
            Terrain.by(ctx).lasting(180).noRim().debris(16, 0.5F).crater(hole, 1.9, 0.9);
            for (LivingEntity e : ctx.enemies(hole, 3.2)) Hit.of(ctx).share(0.12F).from(hole).knockback(0.8).launch(0.5).apply(e);
            m.from = hole.add(0, -4.6, 0);
            m.v0 = new Vec3(0, 34, 0).subtract(m.way.scale(7));
            // 口が術者の頭をくわえる所へ、上から降りてくる
            m.to = me.subtract(m.way.scale(KUCHI - 0.8)).add(0, 4.15, 0);
            m.v1 = m.way.scale(11).add(0, -5.4, 0);
            m.start = 0;
            m.end = YAKU - DERU;
            JutsuSerpent.make(ctx, "mokuton/jujishi_aoarashi/shishi").length(NAGASA).radius(2.2F).headOnly().scale(SIZE).life(CHIRU - DERU + 1).fade(7).onTick(s -> mau(ctx, m, s)).start(m.from, new Vec3(0, 1, 0));
        });
        ctx.later(CHIRU, () -> chiru(ctx, m));
    }

    // ------------------------------------------------------------ 道

    /** このtickの進み。区間ごとに、始まりと終わりの向きを決めた曲線。相手が動けば終わりの点もついて行く */
    private static void mau(JutsuContext ctx, Mai m, JutsuSerpent s) {
        if (!ctx.caster.isAlive() || ctx.caster.isRemoved() || ctx.caster.level() != s.level()) {
            s.finish();
            return;
        }
        int t = s.age() + DERU;
        switch (t) {
            case YAKU -> yakuyoke(ctx, m, s);
            case YAKU + 2 -> next(ctx, m, s, KAMI1, 3.4);
            case KAMI1 -> kamu(ctx, m, s, 0);
            case KAMI1 + 1 -> next(ctx, m, s, KAMI2, -4.2);
            case KAMI2 -> kamu(ctx, m, s, 1);
            case KAMI2 + 1 -> next(ctx, m, s, KAMI3, 4.0);
            case KAMI3 -> kamu(ctx, m, s, 2);
            case KAMI3 + 1 -> nobiru(ctx, m, s);
            case MIE - 2 -> ctx.soundAt(s.position(), "mokuton.jujishi_aoarashi.mie", 3.2F, 1F);
            default -> { }
        }
        if (t > YAKU + 2 && t < KAMI3) bless(ctx, m, s);
        if (m.prey != null && m.prey.isAlive() && t < KAMI3 && m.end > 0 && t > YAKU + 2) m.to = mouthOver(ctx, m.prey.position(), m.v1.multiply(1, 0, 1).normalize());
        int now = s.age(), n = m.end - m.start;
        double u = Mth.clamp((now + 1 - m.start) / (double) n, 0, 1);
        if (now >= m.end) {
            // 着いたあとの、わずかな沈み
            s.drive(now < m.end + 2 && t < MIE ? m.v1.scale(0.25 / n) : Vec3.ZERO.add(0, 0.012 * Math.sin(now * 0.6), 0));
            return;
        }
        Vec3 p = hermite(m.from, m.v0, m.to, m.v1, u);
        if (m.sway != 0) {
            Vec3 d = m.to.subtract(m.from).multiply(1, 0, 1), side = d.lengthSqr() < 1.0E-4 ? ctx.right() : new Vec3(-d.z, 0, d.x).normalize();
            double w = Math.sin(Math.PI * u);
            p = p.add(side.scale(m.sway * w * w)).add(0, 0.9 * Math.sin(Math.PI * 2 * u) * Math.sin(Math.PI * u), 0);
            double g = Targets.groundY(ctx.level, p.x, p.y, p.z, 5, 8);
            if (!Double.isNaN(g) && p.y < g + TAKASA - 0.8) p = new Vec3(p.x, Mth.lerp(0.6, p.y, g + TAKASA - 0.8), p.z);
        }
        Vec3 v = p.subtract(s.position());
        s.drive(v.length() > 3.4 ? v.normalize().scale(3.4) : v);
    }

    private static Vec3 hermite(Vec3 a, Vec3 va, Vec3 b, Vec3 vb, double u) {
        double u2 = u * u, u3 = u2 * u;
        return a.scale(2 * u3 - 3 * u2 + 1).add(va.scale(u3 - 2 * u2 + u)).add(b.scale(3 * u2 - 2 * u3)).add(vb.scale(u3 - u2));
    }

    /** 相手の上半身が口に入る、首の付け根の場所 */
    private static Vec3 mouthOver(JutsuContext ctx, Vec3 feet, Vec3 dir) {
        return feet.subtract(dir.scale(KUCHI - 0.4)).add(0, TAKASA, 0);
    }

    /** 次のひと噛みへの区間。まだ噛んでいない相手を先に、いなければ同じ相手を何度でも */
    private static void next(JutsuContext ctx, Mai m, JutsuSerpent s, int at, double sway) {
        Vec3 here = s.position(), go = s.velocity().multiply(1, 0, 1);
        if (at == KAMI1 || go.lengthSqr() < 0.01) go = m.way;
        go = go.normalize();
        if (at != KAMI1 || m.prey == null || !m.prey.isAlive()) {
            LivingEntity best = null;
            double top = Double.MAX_VALUE;
            for (LivingEntity e : ctx.enemies(m.focus, 13)) {
                double q = e.position().distanceTo(here.add(go.scale(5))) + (m.bitten.contains(e.getId()) ? 9 : 0);
                if (q < top) {
                    top = q;
                    best = e;
                }
            }
            m.prey = best;
        }
        int now = s.age(), n = at - DERU - now;
        Vec3 goal = m.prey != null ? m.prey.position() : ctx.groundOr(m.focus.add(m.way.scale((at - KAMI2) * 0.5)).add(new Vec3(-m.way.z, 0, m.way.x).scale(sway)).add(0, 1, 0), 4, 8);
        Vec3 dir = goal.subtract(here).multiply(1, 0, 1);
        dir = dir.lengthSqr() < 1 ? go : dir.normalize();
        m.from = here;
        m.v0 = at == KAMI1 ? m.way.scale(12).add(0, 16, 0) : go.scale(1.4 * n);
        m.to = mouthOver(ctx, goal, dir);
        m.v1 = dir.scale(1.5 * n).add(0, -0.35 * n, 0);
        m.sway = sway;
        m.start = now;
        m.end = at - DERU;
        s.setPrey(m.prey);
    }

    /** 最後の噛みつきから、弧を描いて高く伸び上がり、振り返って止まる */
    private static void nobiru(JutsuContext ctx, Mai m, JutsuSerpent s) {
        Vec3 go = s.velocity().multiply(1, 0, 1);
        go = go.lengthSqr() < 0.01 ? m.way : go.normalize();
        // 顔は術者の側へ振り返る
        Vec3 home = ctx.caster.position().subtract(s.position()).multiply(1, 0, 1), face = home.lengthSqr() < 1 ? m.way.scale(-1) : home.normalize();
        m.focus = ctx.groundOr(s.position().add(go.scale(KUCHI)), 1, 9);
        m.from = s.position();
        m.v0 = go.scale(17).add(0, 5, 0);
        Vec3 top = m.focus.subtract(face.scale(2.2)).add(0, 9.4, 0);
        m.to = Targets.clear(ctx.level, m.focus.add(0, 1.5, 0), top.add(0, 1.5, 0), ctx.caster) ? top : m.focus.subtract(face.scale(2.2)).add(0, 4.6, 0);
        m.v1 = face.scale(11).add(0, -4, 0);
        m.sway = 0;
        m.start = s.age();
        m.end = MIE - DERU;
        m.prey = null;
    }

    // ------------------------------------------------------------ 噛む

    private static Vec3 mouth(JutsuSerpent s) {
        Vec3 v = s.velocity().multiply(1, 0, 1);
        return s.position().add(v.lengthSqr() < 1.0E-4 ? Vec3.ZERO : v.normalize().scale(KUCHI)).subtract(0, 1.6, 0);
    }

    /** 災い（強化）を噛み砕く */
    private static void kamu(JutsuContext ctx, Mai m, JutsuSerpent s, int n) {
        Vec3 at = m.prey != null && m.prey.isAlive() && m.prey.position().distanceTo(mouth(s)) < 5 ? m.prey.position().add(0, 1, 0) : mouth(s), dir = s.velocity().multiply(1, 0, 1).normalize();
        int eaten = 0;
        for (LivingEntity e : ctx.enemies(at, 3.4)) {
            m.bitten.add(e.getId());
            Hit.of(ctx).share(0.33F).via(s).from(at.subtract(dir)).dir(dir).knockback(n == 2 ? 0.5 : 0.75).launch(n == 2 ? 0.62 : 0.42).heavy().hitstop(n == 2 ? 4 : 2).stagger(12).apply(e);
            for (MobEffectInstance i : List.copyOf(e.getActiveEffects())) {
                if (i.getEffect().value().getCategory() == MobEffectCategory.BENEFICIAL && e.removeEffect(i.getEffect())) eaten++;
            }
        }
        // 食べた災いは、術者の力になる
        if (eaten > 0) ctx.caster.heal(Math.min(6, 2 * eaten));
        ctx.fx("kamu", at).entity(ctx.caster).dir(dir).params(n, eaten).range(128).send();
        ctx.soundAt(at, "mokuton.jujishi_aoarashi.kamu", 3F, 0.94F + 0.06F * n);
    }

    /** 厄除け: 術者とそばの味方の頭を軽く噛む。悪い効果が落ちる */
    private static void yakuyoke(JutsuContext ctx, Mai m, JutsuSerpent s) {
        for (LivingEntity a : ctx.allies(ctx.caster.position(), 4.5)) cleanse(ctx, m, a);
        cleanse(ctx, m, ctx.caster);
        ctx.sound("mokuton.jujishi_aoarashi.yaku", 1.6F, 1F);
    }

    private static void bless(JutsuContext ctx, Mai m, JutsuSerpent s) {
        for (LivingEntity a : ctx.allies(mouth(s), 3.6)) if (!m.blessed.contains(a.getId())) {
            cleanse(ctx, m, a);
            ctx.soundAt(a.position(), "mokuton.jujishi_aoarashi.yaku", 1.2F, 1.1F);
        }
    }

    private static void cleanse(JutsuContext ctx, Mai m, LivingEntity a) {
        if (!m.blessed.add(a.getId())) return;
        int n = 0;
        for (MobEffectInstance i : new ArrayList<>(a.getActiveEffects())) if (i.getEffect().value().getCategory() == MobEffectCategory.HARMFUL && a.removeEffect(i.getEffect())) n++;
        a.clearFire();
        a.heal(2 + Math.min(6, 2 * n));
        ctx.fxOn(a, "yaku").params(n).range(96).send();
    }

    /** 青葉の嵐になって散る */
    private static void chiru(JutsuContext ctx, Mai m) {
        Vec3 at = m.focus;
        ctx.fx("chiru", at).dir(m.way).range(160).send();
        ctx.soundAt(at.add(0, 4, 0), "mokuton.jujishi_aoarashi.chiru", 3.4F, 1F);
        for (LivingEntity e : ctx.enemies(at.add(0, 1, 0), 8)) Hit.of(ctx).share(0.10F).from(at).knockback(1.3).launch(0.45).slash().hitstop(2).apply(e);
        Terrain.by(ctx).lasting(300).spreadSpeed(0.9).cover(at, 6, (b, r) -> r.nextInt(5) != 0 ? null : r.nextInt(4) == 0 ? Blocks.FERN.defaultBlockState() : Blocks.SHORT_GRASS.defaultBlockState());
        Terrain.by(ctx).lasting(300).spreadSpeed(0.9).surface(at, 5, (b, r) -> b.is(BlockTags.DIRT) && r.nextInt(3) == 0 ? Blocks.MOSS_BLOCK.defaultBlockState() : null);
    }
}
