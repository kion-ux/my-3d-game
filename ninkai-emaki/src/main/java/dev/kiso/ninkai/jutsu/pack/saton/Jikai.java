package dev.kiso.ninkai.jutsu.pack.saton;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * 砂遁・磁界。
 * 題: 十二支を刻んだ大きな和磁石。術者がその軸に立ち、足もとの針が震える。
 * 流れ: 方位盤が据わり、針が迷って北を探す → 地面の砂鉄が、菊の花のような力の筋に並ぶ → 鉄が頭上の一塊へ吸い寄せられ、棘を立てて育つ → しゃがむと針がひっくり返り、筋が逆立って撥ね返す → 放すと塊を撃ち出し、当たった所に鉄の菊が咲いて砂に崩れる。
 * 見せ場: 三人称は、地面いっぱいの菊の筋が針と一緒に回る所。一人称は、頭上の黒い塊が棘を波打たせながら育つ所。
 */
public final class Jikai extends Jutsu {
    public static final float HAN = 10;
    /** 塊の浮く所: 前へ / 上へ */
    public static final double MAE = 3.2, UE = 2.6;
    /** 塊の重さの上限 */
    public static final int OMOSA = 12;
    /** 放してから撃ち出すまで */
    public static final int HANATSU = 5;

    public Jikai(Properties p) {
        super(p);
    }

    private static final class Ba {
        @Nullable JutsuZone ban;
        float omosa = 1;
        boolean gyaku;
        int oto;
        Vec3 jiku = Vec3.ZERO;
        final List<ItemEntity> tetsu = new ArrayList<>();
    }

    /** 塊の浮く所 */
    public static Vec3 katamari(LivingEntity who, float partial) {
        Vec3 f = Vec3.directionFromRotation(0, who.getViewYRot(partial));
        return who.getPosition(partial).add(f.scale(MAE)).add(0, UE, 0);
    }

    /** 鉄でできた物か */
    static boolean tetsu(ItemStack s) {
        if (s.isEmpty()) return false;
        String n = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
        for (String k : new String[] {"iron", "chain", "anvil", "bucket", "kunai", "shuriken", "katana", "senbon", "tetsu", "compass", "shears", "cauldron", "hopper", "rail"}) if (n.contains(k)) return true;
        return false;
    }

    private static boolean yoroi(LivingEntity e) {
        if (e instanceof IronGolem) return true;
        for (EquipmentSlot s : EquipmentSlot.values()) if (tetsu(e.getItemBySlot(s))) return true;
        return false;
    }

    @Override
    public void channelStart(JutsuContext ctx) {
        Ba b = ctx.data(Ba.class, Ba::new);
        b.jiku = ctx.groundOr(ctx.caster.position(), 1, 3);
        b.ban = JutsuZone.make(ctx, "saton/jikai/ban").cylinder(HAN, 3).param(1).life(maxChannelTicks() + 60).fade(26).place(b.jiku);
        ctx.sound("saton.jikai.suwaru", 1.4F, 1F);
    }

    @Override
    public void channelTick(JutsuContext ctx) {
        Ba b = ctx.data(Ba.class);
        LivingEntity who = ctx.caster;
        if (b == null || b.ban == null || b.ban.isRemoved()) {
            ctx.endChannel();
            return;
        }
        // 軸から大きく離れたら、力が届かない
        if (who.position().distanceTo(b.jiku) > 6) {
            ctx.endChannel();
            return;
        }
        boolean gyaku = who.isShiftKeyDown();
        if (gyaku != b.gyaku) {
            b.gyaku = gyaku;
            ctx.sound("saton.jikai.gyaku", 1.2F, gyaku ? 0.92F : 1.08F);
            if (gyaku) ctx.fx("gyaku", b.jiku.add(0, 0.2, 0)).entity(who).send();
        }
        if (b.oto > 0) b.oto--;
        if (ctx.tick < 8) return;
        Vec3 kata = katamari(who, 1);
        if (!gyaku) b.omosa = Math.min(OMOSA, b.omosa + 0.035F);
        for (Entity e : ctx.level.getEntities(who, who.getBoundingBox().inflate(HAN, 6, HAN), e -> e instanceof ItemEntity || e instanceof Projectile || e instanceof JutsuProjectile)) {
            double l = e.distanceTo(who);
            if (l > HAN + 1) continue;
            if (e instanceof ItemEntity i) {
                if (!tetsu(i.getItem()) || b.tetsu.contains(i)) continue;
                hiku(e, gyaku ? e.position().subtract(who.position()).normalize().scale(0.55) : kata.subtract(e.position()).normalize().scale(0.55), 0.35);
                if (!gyaku && e.position().distanceTo(kata) < 1.3 && b.tetsu.size() < 24) {
                    b.tetsu.add(i);
                    i.setNoGravity(true);
                    i.setPickUpDelay(40);
                    tsuku(ctx, b, kata, 0.6F);
                }
            } else {
                Entity owner = e instanceof Projectile p ? p.getOwner() : ((JutsuProjectile) e).getOwner();
                // 術の弾は鉄ではない。忍具と矢だけを引く
                if (owner == who || owner != null && ctx.isAlly(owner) || e instanceof JutsuProjectile || e.getDeltaMovement().lengthSqr() < 0.01) continue;
                double v = Math.max(0.6, e.getDeltaMovement().length());
                if (gyaku) {
                    if (l < 6.5) {
                        hiku(e, e.position().subtract(who.position().add(0, 1, 0)).normalize().scale(v), 0.8);
                        if (b.oto == 0) {
                            b.oto = 3;
                            ctx.soundAt(e.position(), "saton.jikai.hiku", 1F, 1.3F);
                        }
                    }
                } else {
                    hiku(e, kata.subtract(e.position()).normalize().scale(v), l < 5 ? 0.75 : 0.4);
                    if (e.position().distanceTo(kata) < 1.6) {
                        // 三叉槍は持ち主の持ち物。消さずに、勢いだけ奪って落とす
                        if (e instanceof ThrownTrident) e.setDeltaMovement(0, -0.1, 0);
                        else e.discard();
                        tsuku(ctx, b, kata, 1.2F);
                    }
                }
            }
        }
        b.tetsu.removeIf(i -> !i.isAlive());
        for (ItemEntity i : b.tetsu) {
            i.setPos(kata.x, kata.y - 0.15, kata.z);
            i.setDeltaMovement(Vec3.ZERO);
            i.setPickUpDelay(40);
        }
        for (LivingEntity t : ctx.enemies(who.position(), HAN)) {
            boolean iron = yoroi(t);
            Vec3 d = who.position().subtract(t.position()).multiply(1, 0, 1);
            double l = d.length();
            float omoi = Boss.is(t) ? 0.25F : 1;
            // 鉄を帯びた敵は引きずられ、ほかの敵も、まとわりつく砂鉄に足を取られる
            double pull = (iron ? 0.34 : 0.15) * omoi * (gyaku ? -1.5 : l < 3.2 ? 0 : 1);
            if (l > 0.2 && Math.abs(pull) > 1e-3) hiku(t, d.scale(pull / l).add(0, Math.min(0, t.getDeltaMovement().y), 0), 0.5);
            if (ctx.tick % 12 == 8 + t.getId() % 3) {
                Hit.of(ctx).share(iron ? 0.13F : 0.075F).from(who.position()).knockback(gyaku ? 0.5 : 0).silent().apply(t);
                ctx.fx("tsuku", Targets.center(t)).target(kata).params(gyaku ? 1 : 0, iron ? 1 : 0).entity(t).send();
                if (!gyaku) b.omosa = Math.min(OMOSA, b.omosa + (iron ? 0.8F : 0.4F));
            }
        }
        float p = Math.round(b.omosa * 4) / 4F + (gyaku ? 100 : 0);
        if (p != b.ban.fxParam()) b.ban.setParam(p);
    }

    private static void tsuku(JutsuContext ctx, Ba b, Vec3 kata, float m) {
        b.omosa = Math.min(OMOSA, b.omosa + m);
        ctx.fx("kuttsuku", kata).send();
        if (b.oto == 0) {
            b.oto = 3;
            ctx.soundAt(kata, "saton.jikai.hiku", 1.1F, 1F);
        }
    }

    private static void hiku(Entity e, Vec3 v, double k) {
        e.setDeltaMovement(e.getDeltaMovement().lerp(v, k));
        e.hasImpulse = true;
        e.hurtMarked = true;
        if (e instanceof LivingEntity l) l.resetFallDistance();
    }

    @Override
    public void channelEnd(JutsuContext ctx) {
        Ba b = ctx.data(Ba.class);
        if (b == null || b.ban == null) return;
        b.ban.finish();
        if (ctx.aborted() || ctx.tick < 10) {
            for (ItemEntity i : b.tetsu) i.setNoGravity(false);
            return;
        }
        // 塊を一度引きつけてから撃ち出す
        float k = 0.35F + 0.65F * Mth.clamp((b.omosa - 1) / (OMOSA - 1), 0, 1);
        ctx.anim("jikai_hanatsu");
        ctx.sound("saton.jikai.hanatsu", 1.5F, 1.1F - 0.2F * k);
        ctx.fxOn("hanatsu").params(k).send();
        ctx.detached(HANATSU, 1, 1, n -> {
            if (!ctx.caster.isAlive()) {
                for (ItemEntity i : b.tetsu) i.setNoGravity(false);
                return;
            }
            JutsuProjectile.make(ctx, "saton/jikai/tama").from(katamari(ctx.caster, 1)).speed(1.55F).gravity(0.012F).radius(0.45F + 0.55F * k).range(40).life(40).scale(k)
                .onTick(p -> hakobu(b, p.position(), true))
                .onImpact(p -> {
                    // 宙で当たっても、塊はそのまま地へ叩きつけられて、そこに花が咲く
                    Vec3 yuka = ctx.ground(p.position(), 0.5, 4), at = yuka != null ? yuka : p.position();
                    hakobu(b, at.add(0, 0.6, 0), false);
                    ctx.fx("kiku", at).dir(p.getDeltaMovement().lengthSqr() > 1e-4 ? p.getDeltaMovement().normalize() : ctx.look()).scale(k).range(80).send();
                    ctx.soundAt(at, "saton.jikai.kiku", 1.8F, 1.12F - 0.2F * k);
                    for (LivingEntity t : ctx.enemies(at, 1.8 + 2.4 * k)) Hit.of(ctx).share(0.35F + 0.75F * k).from(at).knockback(0.6 + 0.6 * k).launch(0.32).stagger(18).apply(t);
                }).burstOnExpire().shoot();
        });
    }

    /** くっついた鉄の品は、塊と一緒に飛んで、当たった所に落ちる */
    private static void hakobu(Ba b, Vec3 at, boolean tobu) {
        for (ItemEntity i : b.tetsu) {
            if (!i.isAlive()) continue;
            i.setPos(at.x, at.y, at.z);
            i.setNoGravity(tobu);
            i.setDeltaMovement(tobu ? Vec3.ZERO : new Vec3(i.getRandom().nextGaussian() * 0.12, 0.28, i.getRandom().nextGaussian() * 0.12));
            i.hurtMarked = true;
            i.setPickUpDelay(tobu ? 40 : 10);
        }
    }
}
