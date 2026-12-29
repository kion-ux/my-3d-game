package dev.kiso.ninkai.jutsu.pack.teiban;

import dev.kiso.ninkai.combat.WorldLeftovers;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.jutsu.School;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.phys.Vec3;

/**
 * 封印・巻物納め。
 * 題: 飛んで来た術を、絵にして巻き取る。ひらけば、そっくり返る。
 * 一度目: 空の巻物を横一文字にひらく(5)。二秒のあいだ、前から来る術の弾と飛び道具は紙へ吸われ、墨と彩りの一枚絵になる（八つまで）。くるくると巻いて紐を結び、腰へ。
 * 二度目: 巻物を空へ放る。ひとりでにひらき、絵が一枚ずつ紙から起き上がって、元の勢いで敵へ向かう。
 * 三本まで腰にさげておける。さげたまま次の空の巻物をひらくには、しゃがんで使う。
 */
public final class MakimonoOsame extends Jutsu {
    /** ひらききる / 受けていられる長さ / 巻き終わる（閉じ始めから） */
    public static final int HIRAKU = 5, UKERU = 44, MAKU = 12;
    /** 放ってからひらくまで / 一枚目が起きる / 次の絵まで */
    public static final int NAGE = 9, OKIRU = 15, AIDA = 3;
    /** 紙の幅の半分・高さの半分・体からの遠さ・目の高さからの下がり */
    public static final float HABA = 1.70F, TAKE = 0.50F, MAE = 0.95F, SAGE = 0.62F;
    public static final int MAISUU = 8, HON = 3;
    /** 空でひらく高さ */
    public static final double SORA = 3.1;

    /** 納めた一枚。絵の種類と、元の勢いと、もう一度出す方法 */
    private record Ichimai(int e, double haya, @Nullable JutsuProjectile jutsu, @Nullable CompoundTag mono) {}

    private static final class Kosi {
        final List<List<Ichimai>> maki = new ArrayList<>();
        @Nullable JutsuZone sirusi;
    }

    private static final Map<LivingEntity, Kosi> KOSI = WorldLeftovers.track(new WeakHashMap<>());

    public MakimonoOsame(Properties p) {
        super(p);
    }

    /** 紙の真ん中 */
    public static Vec3 kami(Vec3 eye, Vec3 look) {
        return eye.add(look.scale(MAE)).add(0, -SAGE, 0);
    }

    @Override
    public void execute(JutsuContext ctx) {
        Kosi k = KOSI.computeIfAbsent(ctx.caster, x -> new Kosi());
        if (!k.maki.isEmpty() && (!ctx.caster.isShiftKeyDown() || k.maki.size() >= HON)) hanatu(ctx, k);
        else hirogeru(ctx, k);
    }

    // ------------------------------------------------------------ 納める

    private static Vec3 muki(LivingEntity me) {
        // 上下には少しだけ傾く
        Vec3 l = me.getLookAngle();
        return new Vec3(l.x, l.y * 0.45, l.z).normalize();
    }

    private static void hirogeru(JutsuContext ctx, Kosi k) {
        LivingEntity me = ctx.caster;
        List<Ichimai> l = new ArrayList<>();
        ctx.anim("jutsu_makimono");
        JutsuZone z = JutsuZone.make(ctx, "fuuin/makimonoosame/kami").box(HABA, TAKE).life(HIRAKU + UKERU + MAKU).fade(4).attach(me).place();
        ctx.sound("fuuin.makimono.hiraku", 1.1F, 1);
        boolean[] owari = {false};
        ctx.detached(2, 1, HIRAKU + UKERU - 2, i -> {
            if (owari[0] || !me.isAlive() || me.level() != ctx.level) return;
            int t = i + 2;
            if (t >= 3 && l.size() < MAISUU) suu(ctx, z, l);
            if (l.size() < MAISUU && t < HIRAKU + UKERU - 1) return;
            // 埋まったか、時が来たら巻く
            owari[0] = true;
            z.setParam(1);
            ctx.anim("jutsu_makimono_maku");
            ctx.sound("fuuin.makimono.maku", 1, 1);
            ctx.detached(MAKU, 1, 1, q -> {
                z.discard();
                if (l.isEmpty() || !me.isAlive()) return;
                k.maki.add(l);
                sirusi(ctx, k);
                ctx.sound("fuuin.makimono.musubu", 0.9F, 1);
            });
        });
    }

    private static void suu(JutsuContext ctx, JutsuZone z, List<Ichimai> l) {
        LivingEntity me = ctx.caster;
        Vec3 f = muki(me), c = kami(me.getEyePosition(), f), s = new Vec3(-f.z, 0, f.x).normalize();
        for (Entity o : ctx.level.getEntities(me, me.getBoundingBox().inflate(6), o -> o instanceof Projectile || o instanceof JutsuProjectile)) {
            if (l.size() >= MAISUU) return;
            Vec3 v = o.getDeltaMovement();
            if (v.lengthSqr() < 0.004 || v.dot(f) > 0) continue;
            double haba = 0;
            if (o instanceof JutsuProjectile j) {
                if (j.owner() == me || j.owner() != null && !ctx.isEnemy(j.owner())) continue;
                haba = Math.min(1.2, j.radius());
            } else if (o instanceof FishingHook || o instanceof ThrownEnderpearl || ((Projectile) o).getOwner() == me || ((Projectile) o).getOwner() instanceof LivingEntity w && !ctx.isEnemy(w)) continue;
            Vec3 d = o.position().add(0, o.getBbHeight() * 0.5, 0).subtract(c);
            double saki = d.dot(f), tugi = saki + v.dot(f);
            // この tick か次の tick に、紙の面へ届くか
            if (saki < -0.9 || tugi + v.dot(f) > 0.35 + haba) continue;
            Vec3 at = d.add(v.scale(Mth.clamp(saki / Math.max(0.01, saki - tugi), 0, 2)));
            double x = at.dot(s), y = at.y;
            if (Math.abs(x) > HABA + 0.5 + haba || y < -TAKE - 0.8 - haba || y > TAKE + 1.1 + haba) continue;
            int e = e(o);
            CompoundTag t = null;
            if (!(o instanceof JutsuProjectile)) {
                t = new CompoundTag();
                if (!o.saveAsPassenger(t)) continue;
            }
            l.add(new Ichimai(e, v.length(), o instanceof JutsuProjectile j ? j : null, t));
            ctx.fx("osameru", o.position().add(0, o.getBbHeight() * 0.5, 0)).entity(z).params(e, (float) Mth.clamp(x / HABA, -0.8, 0.8), (float) Mth.clamp(y / TAKE, -0.35, 0.35), l.size() - 1).scale(o instanceof JutsuProjectile j ? j.fxScale() : 1).range(80).send();
            ctx.soundAt(c, "fuuin.makimono.osameru", 1.1F, 0.94F + 0.03F * l.size());
            o.discard();
        }
    }

    /** どの絵になるか。0 火 1 岩 2 水 3 雷 4 風 5 氷 6 砂 7 木 8 熔岩 9 矢 10 手裏剣 11 渦 */
    private static int e(Entity o) {
        if (o instanceof JutsuProjectile j) {
            School s = j.school();
            if (s == null) return 10;
            return switch (s) {
                case KATON -> 0;
                case DOTON -> 1;
                case SUITON -> 2;
                case RAITON -> 3;
                case FUTON -> 4;
                case HYOTON -> 5;
                case SATON -> 6;
                case MOKUTON -> 7;
                case YOTON -> 8;
                default -> 11;
            };
        }
        if (o instanceof AbstractArrow) return EntityType.getKey(o.getType()).getNamespace().equals("minecraft") ? 9 : 10;
        String n = EntityType.getKey(o.getType()).getPath();
        return n.contains("fireball") || n.contains("skull") ? 0 : n.contains("wind") ? 4 : n.contains("snow") ? 5 : n.contains("shuriken") || n.contains("kunai") ? 10 : 11;
    }

    /** 腰の巻物の数を、皆に見えるようにする */
    private static void sirusi(JutsuContext ctx, Kosi k) {
        if (k.sirusi != null && !k.sirusi.isRemoved()) {
            if (k.maki.isEmpty()) k.sirusi.discard();
            else k.sirusi.setParam(k.maki.size());
        } else if (!k.maki.isEmpty()) k.sirusi = JutsuZone.make(ctx, "fuuin/makimonoosame/kosi").sphere(0.4F).life(20 * 60 * 30).attach(ctx.caster).param(k.maki.size()).place();
    }

    // ------------------------------------------------------------ 返す

    private static void hanatu(JutsuContext ctx, Kosi k) {
        LivingEntity me = ctx.caster;
        List<Ichimai> l = k.maki.removeFirst();
        sirusi(ctx, k);
        Vec3 f = ctx.forward().multiply(1, 0, 1).normalize(), s = new Vec3(-f.z, 0, f.x);
        double h = SORA;
        while (h > 1.9 && !ctx.level.noCollision(new net.minecraft.world.phys.AABB(me.position(), me.position()).inflate(0.5, 0, 0.5).move(0, h, 0).expandTowards(0, 0.5, 0))) h -= 0.3;
        Vec3 at = me.position().add(f.scale(0.5)).add(0, h, 0);
        float[] v = new float[1 + l.size()];
        v[0] = l.size();
        for (int i = 0; i < l.size(); i++) v[1 + i] = l.get(i).e;
        ctx.anim("jutsu_makimono_nage");
        ctx.fx("hanatu", me.position()).entity(me).target(at).dir(f).params(v).range(96).send();
        ctx.sound("fuuin.makimono.nage", 1.1F, 1);
        for (int i = 0; i < l.size(); i++) {
            Ichimai m = l.get(i);
            Vec3 kara = at.add(s.scale(okiba(i, l.size()) * HABA)).add(f.scale(0.35));
            ctx.detached(OKIRU + i * AIDA, 1, 1, q -> {
                if (!me.isAlive() || me.level() != ctx.level) return;
                LivingEntity e = ctx.target(36, 40);
                Vec3 to = e != null ? e.position().add(0, e.getBbHeight() * 0.55, 0) : me.getEyePosition().add(me.getLookAngle().scale(24)), d = to.subtract(kara).normalize();
                double haya = Mth.clamp(m.haya, 0.7, 3.2);
                ctx.soundAt(kara, "fuuin.makimono.okiru", 1.1F, 0.96F + 0.08F * ctx.random.nextFloat());
                if (m.jutsu != null) m.jutsu.utusu(me, kara, d.scale(haya));
                else if (m.mono != null) mono(ctx, m.mono, kara, d, haya, to);
            });
        }
    }

    /** 絵の並ぶ場所。紙の左から右へ -0.8..0.8 */
    public static float okiba(int i, int n) {
        return n == 1 ? 0 : -0.80F + 1.60F * i / (n - 1);
    }

    private static void mono(JutsuContext ctx, CompoundTag t, Vec3 at, Vec3 d, double haya, Vec3 to) {
        CompoundTag c = t.copy();
        c.remove("UUID");
        c.remove("Owner");
        Entity e = EntityType.loadEntityRecursive(c, ctx.level, x -> {
            x.moveTo(at.x, at.y, at.z, 0, 0);
            return x;
        });
        if (!(e instanceof Projectile p)) return;
        p.setOwner(ctx.caster);
        // 落ちる物は、遠いほど少し上へ
        double agari = p instanceof AbstractArrow && !p.isNoGravity() ? 0.012 * at.distanceTo(to) / Math.max(1, haya) : 0;
        p.shoot(d.x, d.y + agari, d.z, (float) haya, 0.4F);
        if (p instanceof AbstractArrow a) a.pickup = AbstractArrow.Pickup.DISALLOWED;
        ctx.level.addFreshEntity(p);
    }
}
