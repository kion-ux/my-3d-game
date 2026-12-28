package dev.kiso.ninkai.sato;

import dev.kiso.ninkai.entity.Shinobi;
import dev.kiso.ninkai.ninja.NinjaLogic;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * 里の掟。里の者に手を上げると、一度目は叱られるだけ。三度重ねると門番と里の忍が取り押さえに来る。
 * 追われるのは 90 秒で、倒されるか、手を出さずにいれば許される。評判はそのたびに下がる。
 */
public final class Okite {
    private static final int FORGET = 20 * 60, CHASE = 20 * 90, LIMIT = 3;

    private record Key(UUID who, String village) {}

    private static final class Tsumi {
        int count;
        long last, until;
    }

    private static final Map<Key, Tsumi> ALL = new HashMap<>();

    private Okite() {}

    /** 里の者 victim が p に打たれた。何度目かを返す */
    static int strike(ServerLevel level, ServerPlayer p, LivingEntity victim, String village) {
        long now = level.getGameTime();
        Tsumi t = ALL.computeIfAbsent(new Key(p.getUUID(), village), k -> new Tsumi());
        if (now - t.last < 12) return t.count; // 一続きの打ち込みは一度と数える
        if (now - t.last > FORGET) t.count = 0;
        t.last = now;
        t.count++;
        if (!village.isEmpty()) NinjaLogic.addReputation(p, village, t.count >= LIMIT ? -20 : -5);
        if (t.count >= LIMIT) {
            t.until = now + CHASE;
            if (!p.isCreative()) for (SatoShinobi s : level.getEntitiesOfClass(SatoShinobi.class, victim.getBoundingBox().inflate(28, 12, 28), x -> !x.away() && x.village().equals(village) && x.getTarget() == null)) s.alarm(p, false);
        }
        return t.count;
    }

    /** いま、この里で追われているか */
    public static boolean wanted(Player p, String village) {
        Tsumi t = ALL.get(new Key(p.getUUID(), village));
        return t != null && t.until > p.level().getGameTime();
    }

    /** 取り押さえた。それで済ませる */
    static void settle(Player p, String village) {
        ALL.remove(new Key(p.getUUID(), village));
    }

    static void clear() {
        ALL.clear();
    }

    /** 近くで刃を抜いている敵か。里人が逃げる相手 */
    static boolean menace(LivingEntity e) {
        return e instanceof Shinobi s && !(e instanceof Jumin) ? s.isAlive()
            : e instanceof net.minecraft.world.entity.monster.Enemy && !(e instanceof Jumin) && !(e instanceof net.minecraft.world.entity.NeutralMob n && !n.isAngry()) && e.isAlive();
    }
}
