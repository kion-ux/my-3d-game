package dev.kiso.ninkai.jutsu.pack.eiton;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.HitEvent;
import dev.kiso.ninkai.combat.WorldLeftovers;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * 影遁・常闇 岩戸隠れ。
 * 題: 眠る日輪を彫った二枚の岩戸が空で閉じ、世界から光が消える。明ける時、ひと筋の朝日が地を薙ぐ。
 * 流れ: 柏手 → 空の左右から岩戸が寄る → 日輪の顔が合わさり、光が一本の線になって消える → 十秒の闇（術者にだけ敵の息が灯に見える） → 一番鶏 → 戸が細く開き、朝日の帯が闇を横切る。
 * 見せ場: 二つに割れた日輪の顔が合わさる瞬間と、地形も敵もなぞって走る光の帯。
 */
public final class Tokoyami extends Jutsu {
    /** 戸が動き出す / 合わさる / 闇が満ちる / 鶏が鳴く / 戸が細く開く / 帯が走り始める / 走り終わる / 終わり */
    public static final int UGOKU = 8, TOJIRU = 40, YAMI = 48, TORI = 234, AKERU = 248, OBI = 260, OBI_OWARI = 284, OWARI = 312;
    /** 闇の半径 */
    public static final float HANKEI = 12;
    private static final String MUON = "ninkai.tokoyami_muon";
    private static final float FUIUCHI = 1.5F;

    /** 闇の中にいる術者と、その闇 */
    private record Yami(Vec3 center, long until) {}

    private static final Map<LivingEntity, Yami> NAKA = WorldLeftovers.track(new WeakHashMap<>());
    /** 最後に斬られた時刻。続けて斬っても不意打ちにはならない */
    private static final Map<LivingEntity, Long> KIZUKI = WorldLeftovers.track(new WeakHashMap<>());

    public Tokoyami(Properties p) {
        super(p);
        NeoForge.EVENT_BUS.addListener(Tokoyami::fuiuchi);
        // 闇の途中で世界を出た者の足音を戻す
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, e -> oto(e.getEntity(), false));
    }

    /** 帯の位置（術者の正面から右へ、ブロック） */
    public static double obi(double t) {
        double q = Mth.clamp((t - OBI) / (OBI_OWARI - OBI), 0, 1);
        return -17 + 34 * (q * 0.55 + q * q * (3 - 2 * q) * 0.45);
    }

    private static void fuiuchi(HitEvent.Pre e) {
        LivingEntity who = e.hit.attacker;
        Yami y = who == null ? null : NAKA.get(who);
        if (y == null || e.amount <= 0 || !(who.level() instanceof ServerLevel level) || e.hit.jutsu() instanceof Tokoyami) return;
        long now = level.getGameTime();
        if (now > y.until || who.position().distanceTo(y.center) > HANKEI + 2 || e.target.position().distanceTo(y.center) > HANKEI + 2) return;
        Long last = KIZUKI.put(e.target, now);
        if (last != null && now - last < 40) return;
        e.amount *= FUIUCHI;
        Vec3 at = e.target.position().add(0, e.target.getBbHeight() * 0.6, 0);
        Fx.at(level, "eiton/tokoyami/fuiuchi", at).dir(e.target.position().subtract(who.position()).multiply(1, 0, 1).normalize()).scale(Mth.clamp(e.target.getBbHeight() / 1.9F, 0.7F, 2.5F)).send();
        NkSounds.play(level, at, "eiton.tokoyami.fuiuchi", 1.2F, 1F, 0.04F);
    }

    /** 足音を消す。印を付けておき、必ず戻せるようにする */
    private static void oto(LivingEntity who, boolean kesu) {
        if (!(who instanceof Player p)) return;
        if (kesu && !p.isSilent()) {
            p.setSilent(true);
            p.getPersistentData().putBoolean(MUON, true);
        } else if (!kesu && p.getPersistentData().contains(MUON)) {
            p.setSilent(false);
            p.getPersistentData().remove(MUON);
        }
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity who = ctx.caster;
        Vec3 at = ctx.groundOr(who.position(), 0.6, 6), f = ctx.forward().multiply(1, 0, 1).normalize(), r = new Vec3(-f.z, 0, f.x);
        // 闇は、術者と敵の両方を包む所に下りる
        LivingEntity foe = ctx.target(24, 30);
        double saki = foe == null ? 5 : Mth.clamp(foe.position().subtract(at).dot(f) * 0.6, 0, 9);
        Vec3 mato = ctx.groundOr(at.add(f.scale(saki)).add(0, 1, 0), 2, 8);
        CutGuard.offer(ctx, YAMI + 8);
        ctx.fx("iwato", at).entity(who).dir(f).target(mato).range(160).send();
        ctx.later(2, () -> ctx.sound("eiton.tokoyami.kashiwade", 1.6F, 1F));
        ctx.later(YAMI, () -> {
            NAKA.put(who, new Yami(mato, ctx.level.getGameTime() + AKERU - YAMI));
            oto(who, true);
            ctx.every((AKERU - YAMI) / 4, 4, i -> yami(ctx, mato)).onEnd(() -> {
                NAKA.remove(who);
                oto(who, false);
            });
        });
        ctx.later(AKERU - 2, () -> CutGuard.offer(ctx, 38));
        Set<Integer> done = new HashSet<>();
        ctx.later(OBI, () -> ctx.every(OBI_OWARI - OBI + 1, 1, i -> {
            double x0 = obi(OBI + i - 1), x1 = obi(OBI + i);
            for (LivingEntity t : ctx.enemies(mato, HANKEI + 4)) {
                double lat = t.position().subtract(mato).dot(r), w = 1.0 + t.getBbWidth() * 0.5;
                if (lat < x0 - w || lat > x1 + w || !done.add(t.getId())) continue;
                Hit.of(ctx).share(0.95F).dir(r).knockback(0.7).launch(0.42).heavy().unblockable().effect(NkEffects.STAGGER, 44).apply(t);
                t.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80, 0, false, false), who);
                ctx.fxOn(t, "yakeru").dir(r).send();
                ctx.soundAt(t.position(), "eiton.tokoyami.yakeru", 1.6F, 1F);
            }
        }));
    }

    /** 闇の中の敵は、何も見えず、相手を見失う */
    private static void yami(JutsuContext ctx, Vec3 at) {
        LivingEntity who = ctx.caster;
        for (LivingEntity t : ctx.enemies(at.add(0, 1, 0), HANKEI + 0.5)) {
            t.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 30, 0, false, false), who);
            if (t instanceof Mob m && !Boss.is(m)) miushinau(m);
        }
        // 外から闇の中は見えない
        if (who.position().distanceTo(at) < HANKEI) {
            for (Mob m : ctx.level.getEntitiesOfClass(Mob.class, who.getBoundingBox().inflate(32), m -> m.getTarget() == who && !Boss.is(m))) miushinau(m);
        }
    }

    private static void miushinau(Mob m) {
        m.setTarget(null);
        m.getNavigation().stop();
        m.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
    }
}
