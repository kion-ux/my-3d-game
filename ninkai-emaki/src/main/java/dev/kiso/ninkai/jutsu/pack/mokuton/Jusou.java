package dev.kiso.ninkai.jutsu.pack.mokuton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 木遁・樹槍: 両の掌から太い枝が裂けるように伸び、七本の槍になって扇状に貫く。貫いたまま芽吹き、若葉が満ちた所で内側から弾けて砕ける。
 */
public final class Jusou extends Jutsu {
    /** 槍の数 / 貫く tick / 芽吹き / 砕ける */
    public static final int HON = 7, TSUKU = 2, ME = 8, KUDAKU = 16;
    public static final double NAGASA = 9.5;

    public Jusou(Properties p) {
        super(p);
    }

    /** i 本目の向き。中ほどが長く、左右へ扇に、上下へ少し互い違い */
    public static Vec3 way(Vec3 look, int i) {
        Vec3 side = look.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(look);
        double a = Math.toRadians((i - (HON - 1) / 2.0) * 12.5), b = Math.toRadians(i % 2 == 0 ? 2.5 : -3.5);
        return look.scale(Math.cos(a) * Math.cos(b)).add(side.scale(Math.sin(a) * Math.cos(b))).add(up.scale(Math.sin(b))).normalize();
    }

    public static double reach(int i) {
        return NAGASA * (1 - 0.055 * Math.abs(i - (HON - 1) / 2.0));
    }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 from = ctx.hands(), look = ctx.aimFrom(from, 24);
        float[] len = new float[HON];
        Vec3[] tip = new Vec3[HON];
        for (int i = 0; i < HON; i++) {
            Vec3 d = way(look, i);
            // 壁に当たれば、そこへ刺さって止まる
            double r = reach(i);
            for (double s = 1; s < r; s += 0.4) {
                Vec3 p = from.add(d.scale(s));
                BlockPos b = BlockPos.containing(p);
                if (!ctx.level.getBlockState(b).getCollisionShape(ctx.level, b).isEmpty()) {
                    r = s + 0.3;
                    break;
                }
            }
            len[i] = (float) r;
            tip[i] = from.add(d.scale(r));
        }
        ctx.fx("nobiru", from).entity(ctx.caster).dir(look).params(len).range(96).send();
        ctx.sound("mokuton.jusou.nobiru", 1.6F, 1F);
        ctx.later(1, () -> ctx.anim("jusou"));
        List<LivingEntity> pierced = new ArrayList<>();
        ctx.later(TSUKU, () -> {
            Set<Integer> done = new HashSet<>();
            for (int i = 0; i < HON; i++) {
                Vec3 d = way(look, i);
                for (LivingEntity e : Targets.capsule(ctx.caster, ctx.level, from, tip[i], 0.55)) {
                    if (!ctx.isEnemy(e) || !done.add(e.getId())) continue;
                    if (!Hit.of(ctx).share(0.62F).from(from).dir(d).knockback(0.55).slash().hitstop(3).effect(NkEffects.BLEED, 80).apply(e).landed()) continue;
                    // 縫い止められる
                    NkEffects.apply(e, NkEffects.BOUND, KUDAKU - TSUKU + 2, ctx.caster);
                    ctx.fxOn(e, "sasaru").dir(d).range(64).send();
                    pierced.add(e);
                }
            }
            if (!pierced.isEmpty()) ctx.soundAt(pierced.get(0).position(), "mokuton.jusou.tsuranuku", 1.6F, 1F);
        });
        ctx.later(ME, () -> ctx.soundAt(from.add(look.scale(4)), "mokuton.jusou.mebuku", 1.3F, 1F));
        ctx.later(KUDAKU, () -> {
            ctx.soundAt(from.add(look.scale(4)), "mokuton.jusou.kudaku", 1.6F, 1F);
            for (LivingEntity e : pierced) if (e.isAlive() && e.level() == ctx.level) Hit.of(ctx).share(0.42F).from(from).knockback(0.9).launch(0.32).heavy().hitstop(2).apply(e);
        });
    }
}
