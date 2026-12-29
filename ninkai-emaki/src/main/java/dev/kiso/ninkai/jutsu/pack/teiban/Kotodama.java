package dev.kiso.ninkai.jutsu.pack.teiban;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.HitStop;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 封印・言霊「止」: 見えない大筆が、宙に「止」を四画で書く。朱の落款が押された瞬間、半径十四の敵も、飛んで来る物も、落ちる物も、その場で止まる。
 * 止まった世界は墨絵になり、朱だけが残る。三秒のあいだ味方だけが動ける。字が流れ落ちると、止まっていた者から墨が弾ける。
 */
public final class Kotodama extends Jutsu {
    /** 画の書きはじめと書き終わり（tick）。動き cast_word と合わせる */
    public static final float[][] KAKU = {{1.8F, 3.4F}, {4.8F, 6.3F}, {7.8F, 9.4F}, {11.0F, 14.0F}};
    /** 落款が押され、すべてが止まる / 止まっている長さ / 字の中心の高さ、術者からの遠さ、字の半分の大きさ */
    public static final int OSU = 18, TOMARU = 60;
    public static final float TAKASA = 4.0F, SAKI = 6.0F, OO = 3.4F;
    public static final double HANI = 14;

    public Kotodama(Properties p) {
        super(p);
    }

    /** 宙に縫い止めた物 */
    private record Mono(Entity e, Vec3 at, Vec3 v, boolean uita, boolean teki) {}

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity me = ctx.caster;
        Vec3 f = ctx.forward(), nemoto = ctx.groundOr(me.position().add(0, 0.5, 0), 1, 5), at = nemoto.add(f.scale(SAKI)).add(0, TAKASA, 0);
        ctx.fx("kaku", at).entity(me).dir(f).range(96).send();
        for (int i = 0; i < 4; i++) {
            int k = i;
            ctx.later(Math.round(KAKU[i][0]), () -> ctx.soundAt(at, k == 3 ? "fuuin.kotodama_shi.naga" : "fuuin.kotodama_shi.kaku", 1.5F, 1.04F - 0.07F * k));
        }
        ctx.later(OSU - 1, () -> tomeru(ctx, at));
    }

    private static void tomeru(JutsuContext ctx, Vec3 at) {
        Vec3 me = ctx.caster.position().add(0, 1, 0);
        ctx.fx("osu", at).entity(ctx.caster).dir(ctx.forward()).params(TOMARU).range(96).send();
        ctx.soundAt(at, "fuuin.kotodama_shi.osu", 2.0F, 1);
        List<LivingEntity> hito = new ArrayList<>();
        for (LivingEntity e : ctx.enemies(me, HANI)) {
            int n = Boss.is(e) ? 22 : e instanceof Player ? 40 : TOMARU;
            HitStop.apply(ctx.level, n, e);
            e.setDeltaMovement(Vec3.ZERO);
            e.addEffect(new MobEffectInstance(NkEffects.BOUND, n, 0, false, false, true), ctx.caster);
            e.addEffect(new MobEffectInstance(NkEffects.SEALED, n + 20, 0, false, false, true), ctx.caster);
            ctx.fxOn(e, "tomaru").params(n).range(64).send();
            hito.add(e);
        }
        List<Mono> mono = new ArrayList<>();
        Set<Integer> mita = new HashSet<>();
        double w = HANI + 1;
        AABB hako = new AABB(me.x - w, me.y - w, me.z - w, me.x + w, me.y + w, me.z + w);
        ctx.detached(0, 1, TOMARU, i -> {
            // 止まっているあいだに入って来た物も止める
            for (Entity o : ctx.level.getEntities(ctx.caster, hako, o -> o instanceof Projectile || o instanceof JutsuProjectile || o instanceof FallingBlockEntity || o instanceof PrimedTnt)) {
                if (o.isRemoved() || mita.contains(o.getId()) || o.getDeltaMovement().lengthSqr() < 1.0E-4) continue;
                Entity n = o instanceof JutsuProjectile j ? j.owner() : o instanceof Projectile p ? p.getOwner() : null;
                if (n == ctx.caster || n instanceof LivingEntity l && ctx.isAlly(l)) continue;
                mita.add(o.getId());
                mono.add(new Mono(o, o.position(), o.getDeltaMovement(), o.isNoGravity(), n instanceof LivingEntity l && ctx.isEnemy(l)));
                o.setNoGravity(true);
            }
            for (Mono m : mono) {
                if (m.e.isRemoved()) continue;
                m.e.setPos(m.at);
                m.e.setDeltaMovement(Vec3.ZERO);
                m.e.hurtMarked = true;
                if (m.e instanceof PrimedTnt t) t.setFuse(t.getFuse() + 1);
            }
            for (LivingEntity e : hito) if (e.isAlive() && CombatState.stiff(e)) {
                e.setDeltaMovement(Vec3.ZERO);
                e.fallDistance = 0;
            }
            if (i == TOMARU - 1) toku(ctx, at, hito, mono);
        });
    }

    private static void toku(JutsuContext ctx, Vec3 at, List<LivingEntity> hito, List<Mono> mono) {
        ctx.fx("toku", at).entity(ctx.caster).range(96).send();
        ctx.soundAt(at, "fuuin.kotodama_shi.toku", 1.7F, 1);
        for (Mono m : mono) {
            if (m.e.isRemoved()) continue;
            m.e.setNoGravity(m.uita);
            // 敵の弾は勢いを忘れて落ちる。落ちる物はまた落ちる
            if (m.e instanceof JutsuProjectile j) j.finish();
            else m.e.setDeltaMovement(m.teki ? new Vec3(0, -0.05, 0) : m.v);
            m.e.hurtMarked = true;
        }
        for (LivingEntity e : hito) if (e.isAlive() && e.level() == ctx.level) {
            Vec3 out = e.position().subtract(ctx.caster.position()).multiply(1, 0, 1).normalize();
            ctx.fxOn(e, "hajikeru").dir(out).range(64).send();
            Hit.of(ctx).share(1.15F).from(e.position().subtract(out)).dir(out).knockback(0.9).launch(0.38).heavy().hitstop(5).hitstun(14).unblockable().apply(e);
        }
    }
}
