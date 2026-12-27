package dev.kiso.ninkai.jutsu.pack.teiban;

import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.CastRules;
import dev.kiso.ninkai.jutsu.CastState;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.ninja.NinjaData;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * 瞳術・走馬灯「時戻し」: 大きな灯籠が術者をすっぽり包み、影絵に四秒の自分が逆さに回る。居場所・体力・気が四秒前へ戻る。
 * 敵の飛び道具は投げた者へ帰る。倒れる一撃を受けても、半秒のうちに印を結びはじめれば間に合う。
 */
public final class Soumatou extends Jutsu {
    /** 戸が閉じきる・灯がともる・巻き戻しが始まる・終わる・紙が破れる・影が消えきる */
    public static final int TOZIRU = 13, TOMOSU = 14, MODORU = 18, MODOTTA = 44, YABURU = 48, OWARI = 84;
    /** 覚えている長さと、道の節の間隔と数 */
    public static final int YONBYOU = 80, FUSHI = 5, KAZU = YONBYOU / FUSHI;
    /** 節の印。何をしていたか */
    public static final int HUTUU = 0, UTU = 1, ITAMI = 2;
    /** 瀬戸際の長さ */
    private static final int HANBYOU = 10;

    private static final Map<LivingEntity, Kioku> KIOKU = new WeakHashMap<>();
    private static final Map<UUID, Kiwa> KIWA = new HashMap<>();
    /** 巻き戻しの間は、誰の手も届かない */
    private static final Map<UUID, Long> MODORI = new HashMap<>();
    @Nullable private static Soumatou kono;
    private static boolean shinu;

    private record Toki(Vec3 p, float yaw, float hp, float ki, float iki, int nani, Set<Holder<MobEffect>> warui) {}

    /** 一人ぶんの、ここ四秒 */
    private static final class Kioku {
        final Toki[] t = new Toki[YONBYOU + 1];
        int n;
        ResourceKey<Level> doko;

        void oboeru(LivingEntity e) {
            if (doko != e.level().dimension()) {
                doko = e.level().dimension();
                n = 0;
            }
            Set<Holder<MobEffect>> w = Set.of();
            if (!e.getActiveEffectsMap().isEmpty()) {
                w = new HashSet<>();
                for (Holder<MobEffect> h : e.getActiveEffectsMap().keySet()) if (h.value().getCategory() == MobEffectCategory.HARMFUL) w.add(h);
            }
            NinjaData d = e instanceof ServerPlayer p ? NinjaData.of(p) : null;
            t[n++ % t.length] = new Toki(e.position(), e.getYRot(), e.getHealth(), d == null ? 0 : d.chakra, d == null ? 0 : d.stamina, e.hurtTime > 0 ? ITAMI : e.swinging ? UTU : HUTUU, w);
        }

        int nagasa() {
            return Math.min(n, t.length) - 1;
        }

        /** back tick 前。覚えていなければ一番古い時 */
        Toki mae(int back) {
            return t[Math.floorMod(n - 1 - Mth.clamp(back, 0, nagasa()), t.length)];
        }
    }

    private static final class Kiwa {
        DamageSource moto;
        int nokori = HANBYOU;
    }

    public Soumatou(Properties p) {
        super(p);
        if (kono == null) {
            NeoForge.EVENT_BUS.addListener(EntityTickEvent.Post.class, Soumatou::mainichi);
            NeoForge.EVENT_BUS.addListener(EventPriority.LOW, LivingDeathEvent.class, Soumatou::taoreru);
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, LivingIncomingDamageEvent.class, ev -> {
                Entity e = ev.getEntity();
                if (!shinu && !e.level().isClientSide && !ev.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY) && (KIWA.containsKey(e.getUUID()) || modori(e))) ev.setCanceled(true);
            });
        }
        kono = this;
    }

    private static boolean modori(Entity e) {
        Long t = MODORI.get(e.getUUID());
        if (t == null) return false;
        if (e.level().getGameTime() <= t) return true;
        MODORI.remove(e.getUUID());
        return false;
    }

    /** 巻き戻しの進み 0..1。はじめゆっくり、真ん中は速く、止まる所で行き過ぎない */
    public static float susumi(float t) {
        float k = Mth.clamp((t - MODORU) / (MODOTTA - MODORU), 0, 1);
        return k * k * (3 - 2 * k);
    }

    // ------------------------------------------------------------ 覚える・瀬戸際

    private static void mainichi(EntityTickEvent.Post ev) {
        if (ev.getEntity().level().isClientSide || !(ev.getEntity() instanceof LivingEntity e)) return;
        boolean hito = e instanceof ServerPlayer;
        // 忍びの NPC は、一度この術を使おうとしてから覚えはじめる
        if (!hito && (KIOKU.isEmpty() || !KIOKU.containsKey(e))) return;
        Kiwa k = hito ? KIWA.get(e.getUUID()) : null;
        if (k != null) {
            CastState st = CastState.of(e);
            if (st.busy() && st.jutsu == kono) return;
            if (modori(e)) KIWA.remove(e.getUUID());
            else if (--k.nokori <= 0) {
                KIWA.remove(e.getUUID());
                shinu = true;
                try {
                    e.setHealth(0);
                    e.die(k.moto);
                } finally {
                    shinu = false;
                }
            }
            return;
        }
        if (!e.isAlive() || e.isSpectator()) {
            KIOKU.remove(e);
            return;
        }
        if (!modori(e)) KIOKU.computeIfAbsent(e, q -> new Kioku()).oboeru(e);
    }

    /** 倒れる一撃。この術がいま使えて、戻る昔があれば、半秒だけ踏みとどまる */
    private static void taoreru(LivingDeathEvent ev) {
        if (shinu || kono == null || !(ev.getEntity() instanceof ServerPlayer p) || ev.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        Kioku k = KIOKU.get(p);
        if (KIWA.containsKey(p.getUUID()) || k == null || k.nagasa() < 20 || k.mae(YONBYOU).hp < 2 || !NinjaData.of(p).knows(kono.id()) || CastRules.check(p, kono, false) != null) return;
        ev.setCanceled(true);
        p.setHealth(0.5F);
        Kiwa w = new Kiwa();
        w.moto = ev.getSource();
        KIWA.put(p.getUUID(), w);
        p.displayClientMessage(Component.translatable(kono.langKey() + ".kiwa"), true);
        dev.kiso.ninkai.fx.Fx.at(p.serverLevel(), "doujutsu/soumatou/kiwa", p.position()).entity(p).send();
    }

    // ------------------------------------------------------------ 術

    @Override
    public boolean canCast(JutsuContext ctx) {
        Kioku k = KIOKU.get(ctx.caster);
        if (k == null && !(ctx.caster instanceof ServerPlayer)) KIOKU.put(ctx.caster, new Kioku());
        boolean aru = k != null && k.nagasa() >= 20 && !ctx.caster.isPassenger();
        // NPC は、この四秒で手ひどくやられた時だけ
        if (aru && !(ctx.caster instanceof ServerPlayer)) return k.mae(YONBYOU).hp - ctx.caster.getHealth() > ctx.caster.getMaxHealth() * 0.2F;
        return aru || ctx.fail(Component.translatable(langKey() + ".mukashi"));
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity me = ctx.caster;
        Kioku k = KIOKU.get(me);
        if (k == null || k.nagasa() < 1) return;
        KIWA.remove(me.getUUID());
        // 戻る先がふさがっていたら、入れる所まで手前の時に止める
        int saki = Math.min(YONBYOU, k.nagasa());
        while (saki > 0 && !ctx.level.noCollision(me, me.getDimensions(me.getPose()).makeBoundingBox(k.mae(saki).p).deflate(0.02))) saki--;
        Toki to = k.mae(saki);
        Vec3 o = me.position();
        Vec3[] michi = new Vec3[KAZU + 1];
        michi[0] = o;
        float[] q = new float[KAZU * 4];
        for (int i = 1; i <= KAZU; i++) {
            Toki t = k.mae(Math.round(saki * i / (float) KAZU));
            int nani = t.nani;
            for (int j = 1; j < FUSHI && nani == HUTUU; j++) nani = k.mae(Math.round(saki * i / (float) KAZU) - j).nani;
            michi[i] = t.p;
            q[i * 4 - 4] = (float) (t.p.x - o.x);
            q[i * 4 - 3] = (float) (t.p.y - o.y);
            q[i * 4 - 2] = (float) (t.p.z - o.z);
            q[i * 4 - 1] = Mth.wrapDegrees(t.yaw) + 1000 * nani;
        }
        CutGuard.offer(ctx, OWARI - 6);
        MODORI.put(me.getUUID(), ctx.level.getGameTime() + MODOTTA + 6);
        me.clearFire();
        ctx.sound("doujutsu.soumatou.oriru", 1, 1);
        ctx.fx("mawaru", o).entity(me).params(q).range(96).send();
        ctx.later(TOMOSU, () -> ctx.sound("doujutsu.soumatou.tomoru", 1, 1));
        ctx.later(MODORU - 2, () -> ctx.sound("doujutsu.soumatou.mawaru", 1.2F, 1));
        ctx.later(MODORU, () -> kaesu(ctx, me));
        float hp = me.getHealth();
        ctx.detached(MODORU, 1, MODOTTA - MODORU + 1, i -> {
            if (!me.isAlive()) return;
            float u = susumi(MODORU + i) * KAZU;
            int a = Math.min(KAZU - 1, (int) u);
            Vec3 p = michi[a].lerp(michi[a + 1], u - a);
            // 術で跳んだ所は、道を戻らず一足で帰る
            if (michi[a].distanceToSqr(michi[a + 1]) > 36) p = u - a < 0.5F ? michi[a] : michi[a + 1];
            if (me instanceof ServerPlayer s && p.distanceToSqr(me.position()) > 36) s.connection.teleport(p.x, p.y, p.z, s.getYRot(), s.getXRot());
            else me.setPos(p);
            me.setDeltaMovement(Vec3.ZERO);
            me.resetFallDistance();
            if (to.hp > hp) me.setHealth(Math.max(me.getHealth(), Mth.lerp(susumi(MODORU + i), hp, Math.min(to.hp, me.getMaxHealth()))));
            if (i < MODOTTA - MODORU) return;
            CutGuard.moved(ctx);
            for (MobEffectInstance e : new ArrayList<>(me.getActiveEffects())) {
                if (e.getEffect().value().getCategory() == MobEffectCategory.HARMFUL && !to.warui.contains(e.getEffect())) me.removeEffect(e.getEffect());
            }
            if (me instanceof ServerPlayer s) {
                s.connection.teleport(to.p.x, to.p.y, to.p.z, s.getYRot(), s.getXRot());
                // 気も息も四秒前へ。ただし、この術に使った分は戻らない
                NinjaData d = NinjaData.of(s);
                dev.kiso.ninkai.ninja.NinjaLogic.addChakra(s, Math.max(0, to.ki - chakraCost() - d.chakra));
                dev.kiso.ninkai.ninja.NinjaLogic.addStamina(s, Math.max(0, to.iki - d.stamina));
            }
            KIOKU.remove(me);
        });
        ctx.detached(MODOTTA, 1, 1, i -> ctx.soundAt(to.p, "doujutsu.soumatou.tomaru", 1.2F, 1));
        ctx.detached(YABURU, 1, 1, i -> ctx.soundAt(to.p, "doujutsu.soumatou.yabureru", 1.2F, 1));
    }

    /** 敵の放った物は、投げた者の手へ帰っていく */
    private void kaesu(JutsuContext ctx, LivingEntity me) {
        List<Entity> mono = ctx.level.getEntities(me, new AABB(me.position(), me.position()).inflate(24), e -> e instanceof JutsuProjectile || e instanceof Projectile);
        for (Entity e : mono) {
            Entity nusi = e instanceof JutsuProjectile j ? j.getOwner() : ((Projectile) e).getOwner();
            double haya = e.getDeltaMovement().length();
            if (!(nusi instanceof LivingEntity n) || !ctx.isEnemy(n) || haya < 0.1) continue;
            Vec3 v = n.getEyePosition().add(0, -0.3, 0).subtract(e.position()).normalize().scale(Math.max(0.9, haya)).add(0, 0.04, 0);
            if (e instanceof JutsuProjectile j) j.deflect(me, v);
            else {
                ((Projectile) e).setOwner(me);
                e.setDeltaMovement(v);
                e.hasImpulse = e.hurtMarked = true;
            }
            ctx.fx("kaeru", e.position()).dir(v).send();
        }
    }
}
