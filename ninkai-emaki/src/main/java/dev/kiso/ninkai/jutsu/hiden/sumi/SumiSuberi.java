package dev.kiso.ninkai.jutsu.hiden.sumi;

import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.item.hiden.OofudeItem;
import dev.kiso.ninkai.jutsu.hiden.HidenStyle;
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaStatus;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** 墨すべり。墨を含んだ大筆で滑り込むと、長く滑って地に一本の線が残る。線の上では仲間が速く、敵は墨に足を取られる */
public final class SumiSuberi {
    /** 線の残る tick（見た目もこれに合わせる） */
    public static final int LIFE = 160;
    public static final double WIDTH = 1.0;
    private static final double STEP = 0.9;
    private static final int MAX = 240;

    private record Dot(Vec3 pos, UUID owner, long until) {}

    private static final Map<ResourceKey<Level>, ArrayDeque<Dot>> LINES = new HashMap<>();
    private static final Map<UUID, Vec3> LAST = new HashMap<>();

    private SumiSuberi() {}

    public static void init(IEventBus bus) {
        bus.addListener(PlayerTickEvent.Post.class, SumiSuberi::draw);
        bus.addListener(LevelTickEvent.Post.class, SumiSuberi::tread);
        bus.addListener(ServerStoppedEvent.class, e -> {
            LINES.clear();
            LAST.clear();
        });
    }

    /** 墨を引いて滑れるか（両サイド） */
    public static boolean inked(LivingEntity e) {
        return HidenStyle.SUMIZOME.is(e.getMainHandItem()) && OofudeItem.ink(e.getMainHandItem()) > 0;
    }

    private static void draw(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        if (NinjaStatus.of(p).move != MoveState.SLIDE || !p.onGround() || !inked(p)) {
            LAST.remove(p.getUUID());
            return;
        }
        Vec3 at = p.position(), last = LAST.get(p.getUUID());
        if (last != null && last.distanceToSqr(at) < STEP * STEP) return;
        LAST.put(p.getUUID(), at);
        ArrayDeque<Dot> q = LINES.computeIfAbsent(p.level().dimension(), k -> new ArrayDeque<>());
        if (q.size() >= MAX) q.pollFirst();
        q.addLast(new Dot(at, p.getUUID(), p.level().getGameTime() + LIFE));
        if (last != null) OofudeItem.spend(p, 1);
    }

    private static void tread(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level) || level.getGameTime() % 5 != 0) return;
        ArrayDeque<Dot> q = LINES.get(level.dimension());
        if (q == null || q.isEmpty()) return;
        long now = level.getGameTime();
        q.removeIf(d -> d.until <= now);
        for (Dot d : q) {
            Player owner = level.getPlayerByUUID(d.owner);
            if (owner == null) continue;
            for (LivingEntity t : level.getEntitiesOfClass(LivingEntity.class, new AABB(d.pos, d.pos).inflate(WIDTH, 0.6, WIDTH), LivingEntity::isAlive)) {
                if (!t.onGround()) continue;
                if (t == owner || Allies.canHelp(owner, t)) t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30, 1, true, false, true), owner);
                else if (Allies.canHarm(owner, t)) {
                    t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 25, 2, true, false, true), owner);
                    if (!t.hasEffect(NkEffects.SUMIZOMI)) SumiShimi.soak(owner, t, 80);
                }
            }
        }
    }
}
