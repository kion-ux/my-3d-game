package dev.kiso.ninkai.jutsu.pack.saton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 砂遁・砂滝。
 * 題: 砂時計の、下の部屋に入れられた者。急がない、止まらない砂。
 * 流れ: 空に小さな穴 → 糸のような金の砂が頭に当たる → 糸は太くなり、足、腰、胸と山が育つ → 一拍とぎれる → 残り全部が「どさっ」。首だけ出して四秒。
 * 見せ場: 落ちきる前の一拍。砂が止んで、埋まった者が空を見上げる。
 *
 * 時刻は放ってからの tick。見た目（SunadakiFx）と動き（player/jutsu_sunadaki）も同じ数を読む。
 */
public final class Sunadaki extends Jutsu {
    /** 穴が開く / 糸の先が届く / 足を取る / 太くなる / とぎれる / どさっ / 動けない長さ / 山が崩れる */
    public static final int ANA = 4, TODOKU = 14, TORU = 20, FUTOI = 24, TOGIRE = 44, DOSA = 52, UMARU = 80, KUZURE = 16;
    /** 山の広さ、砂の落ちる速さ（ブロック/tick）、穴の高さ */
    public static final double HIROSA = 4.4, OCHI = 1.35, TAKASA = 12;

    public Sunadaki(Properties p) {
        super(p);
    }

    /** 山の高さの割合 0..1。体の脇の砂が育つ順 */
    public static float yama(float t) {
        if (t < TODOKU) return 0;
        if (t < TOGIRE + 2) return 0.62F * (float) Math.pow((t - TODOKU) / (TOGIRE + 2 - TODOKU), 1.35);
        return t < DOSA ? 0.62F : Math.min(1, 0.62F + 0.38F * (t - DOSA) / 4F);
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity t = ctx.target(22, 14);
        Vec3 at = ctx.groundOr(t != null ? t.position().add(0, 0.3, 0) : ctx.aimGround(20), 1, 12), head = at.add(0, 1, 0);
        var hit = ctx.level.clip(new ClipContext(head, head.add(0, TAKASA, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ctx.caster));
        double high = Math.max(3.2, (hit.getType() == HitResult.Type.MISS ? TAKASA + 1 : hit.getLocation().y - at.y - 0.35));
        (t != null ? ctx.fxOn(t, "taki") : ctx.fx("taki", at)).pos(at).params((float) high, t != null ? 1 : 0, t != null ? t.getBbHeight() : 1.8F).range(96).send();
        Vec3[] soko = {at};
        ctx.every(DOSA + 1, 1, n -> nagareru(ctx, t, soko, at, n));
        ctx.later(DOSA - 3, () -> moru(ctx, soko[0]));
    }

    /** 落ちている間。はじめは体を追い、足を取ってからは動かない */
    private static void nagareru(JutsuContext ctx, LivingEntity t, Vec3[] soko, Vec3 at, int n) {
        if (n < TODOKU) return;
        if (n <= TORU && t != null && t.isAlive() && Math.hypot(t.getX() - at.x, t.getZ() - at.z) < 5) soko[0] = ctx.groundOr(t.position().add(0, 0.3, 0), 1, 12);
        if (n == DOSA) {
            for (LivingEntity e : ctx.enemies(soko[0], 2.6)) {
                if (Math.hypot(e.getX() - soko[0].x, e.getZ() - soko[0].z) > 2.0 + e.getBbWidth() * 0.5) continue;
                Hit.of(ctx).share(0.85F).from(soko[0].add(0, 6, 0)).knockback(0).effect(NkEffects.BOUND, UMARU).apply(e);
            }
        } else if (n == TORU || n > TORU && n < TOGIRE && n % 7 == 0) {
            for (LivingEntity e : ctx.enemies(soko[0], 2.2)) {
                if (Math.hypot(e.getX() - soko[0].x, e.getZ() - soko[0].z) > 1.3 + e.getBbWidth() * 0.5) continue;
                Hit h = Hit.of(ctx).share(0.05F).from(soko[0]).knockback(0).silent().noCombo().effect(MobEffects.MOVEMENT_SLOWDOWN, 30, 2);
                if (n == TORU) h.effect(NkEffects.BOUND, DOSA - TORU + 2);
                h.apply(e);
            }
        }
    }

    /** 山は本当に登れる。まわりの八マスは一段、その外は半段 */
    private static void moru(JutsuContext ctx, Vec3 at) {
        BlockPos o = BlockPos.containing(at.x, at.y - 0.05, at.z);
        List<Terrain.Post> dan = new ArrayList<>(), han = new ArrayList<>();
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                int a = Math.max(Math.abs(x), Math.abs(z)), b = Math.abs(x) + Math.abs(z);
                if (a == 0 || b == 4) continue;
                BlockPos p = o.offset(x, 0, z);
                // 足場の高さが揃っている所だけ
                if (!ctx.level.getBlockState(p).isCollisionShapeFullBlock(ctx.level, p) || !ctx.level.getBlockState(p.above()).canBeReplaced()) continue;
                (a == 1 ? dan : han).add(new Terrain.Post(p, 1, 0));
            }
        }
        int naga = 3 + UMARU + 4;
        if (!dan.isEmpty()) Terrain.by(ctx).lasting(naga).rise(4, 0).debris(0, 0).raise(dan, (level, base, i, n) -> Blocks.SMOOTH_SANDSTONE.defaultBlockState());
        if (!han.isEmpty()) Terrain.by(ctx).lasting(naga).rise(4, 0).debris(0, 0).raise(han, (level, base, i, n) -> Blocks.SMOOTH_SANDSTONE_SLAB.defaultBlockState());
    }
}
