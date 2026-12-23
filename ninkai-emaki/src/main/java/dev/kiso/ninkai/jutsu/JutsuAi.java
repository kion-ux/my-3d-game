package dev.kiso.ninkai.jutsu;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

/**
 * NPC の術選び。間合い（{@code Jutsu.aiMinRange/aiMaxRange}）・クールダウン・見通しを見て、使える術から重み付きで選ぶ。
 *
 * <pre>{@code
 * // 敵忍者のクラスに1個持たせ、customServerAiStep で毎tick呼ぶだけでよい
 * private final JutsuAi.Brain brain = new JutsuAi.Brain(List.of(HIBANA.get(), SUIDAN.get()), 40, 90).options(() -> CastOptions.npc().signTicks(6F));
 * brain.tick(this);
 * }</pre>
 */
public final class JutsuAi {
    private JutsuAi() {}

    /** いま使える術か */
    public static boolean usable(LivingEntity caster, Jutsu j, LivingEntity target) {
        if (j.aiMaxRange() <= 0F || j.castType() == CastType.MODE || CastManager.isToggled(caster, j) || CastManager.cooldownLeft(caster, j) > 0) return false;
        double d = caster.distanceTo(target) - target.getBbWidth() * 0.5;
        return d >= j.aiMinRange() && d <= j.aiMaxRange();
    }

    /** 使える術を1つ選ぶ。無ければ null */
    @Nullable
    public static Jutsu choose(LivingEntity caster, Collection<Jutsu> known, LivingEntity target) {
        if (CastManager.isBusy(caster) || CastRules.checkBody(caster, null) != null || !caster.hasLineOfSight(target)) return null;
        List<Jutsu> usable = new ArrayList<>();
        float total = 0F;
        double d = caster.distanceTo(target);
        for (Jutsu j : known) {
            if (usable(caster, j, target)) {
                usable.add(j);
                total += weight(j, d);
            }
        }
        if (usable.isEmpty()) return null;
        RandomSource r = caster.getRandom();
        float pick = r.nextFloat() * total;
        for (Jutsu j : usable) {
            pick -= weight(j, d);
            if (pick <= 0F) return j;
        }
        return usable.getLast();
    }

    /** 間合いの真ん中に近いほど、また等級が高いほど選びやすい（大技はクールダウンが長いので出し惜しみしない） */
    private static float weight(Jutsu j, double distance) {
        float mid = (j.aiMinRange() + j.aiMaxRange()) * 0.5F, half = Math.max(1F, (j.aiMaxRange() - j.aiMinRange()) * 0.5F);
        float fit = 1F - 0.6F * (float) Math.min(1.0, Math.abs(distance - mid) / half);
        return fit * (1F + 0.35F * j.rank().ordinal());
    }

    /** 一定の間をおいて術を使い続ける小さな頭脳。1体に1個 */
    public static final class Brain {
        private final Collection<Jutsu> known;
        private final int minPause;
        private final int maxPause;
        private java.util.function.Supplier<CastOptions> options = CastOptions::npc;
        private int pause;

        public Brain(Collection<Jutsu> known, int minPauseTicks, int maxPauseTicks) {
            this.known = known;
            this.minPause = minPauseTicks;
            this.maxPause = Math.max(minPauseTicks, maxPauseTicks);
            this.pause = minPauseTicks / 2;
        }

        public Brain options(java.util.function.Supplier<CastOptions> options) {
            this.options = options;
            return this;
        }

        /** 毎tick呼ぶ。このtickに詠唱を始めたら true */
        public boolean tick(Mob self) {
            LivingEntity target = self.getTarget();
            if (CastManager.isBusy(self)) return false;
            if (target == null || !target.isAlive()) {
                if (self.tickCount % 20 == 0) CastManager.allTogglesOff(self);
                return false;
            }
            if (--pause > 0) return false;
            Jutsu j = choose(self, known, target);
            if (j == null) {
                pause = 5;
                return false;
            }
            pause = minPause + self.getRandom().nextInt(maxPause - minPause + 1);
            return CastManager.begin(self, j, options.get());
        }
    }
}
