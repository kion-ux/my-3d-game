package dev.kiso.ninkai.combat;

import dev.kiso.ninkai.combat.effect.NkEffects;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.annotation.Nullable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.entity.PartEntity;

/**
 * 敵味方の判定。弾・召喚獣・飼い犬・分身は持ち主まで遡って比べる。
 * 分身や口寄せ獣は {@link OwnableEntity} か {@link TraceableEntity} を実装していれば、登録なしで味方になる。
 */
public final class Allies {
    /** 勢力を持つNPC・モブが実装する。同じ文字列なら味方 */
    public interface Member {
        @Nullable
        String faction();
    }

    /** 追加の規則。判断しないなら null。どれか1つでも FALSE なら敵とみなす */
    @FunctionalInterface
    public interface Rule {
        @Nullable
        Boolean allied(Entity rootA, Entity rootB);
    }

    private static final List<Rule> RULES = new CopyOnWriteArrayList<>();

    private Allies() {}

    public static void rule(Rule rule) {
        RULES.add(rule);
    }

    /** 持ち主をたどった根本の実体（弾→術者、召喚獣→主人、多部位→本体） */
    public static Entity root(Entity entity) {
        Entity e = entity;
        for (int i = 0; i < 6; i++) {
            Entity up = null;
            if (e instanceof PartEntity<?> p) up = p.getParent();
            else if (e instanceof OwnableEntity o) up = o.getOwner();
            else if (e instanceof TraceableEntity t) up = t.getOwner();
            if (up == null || up == e) return e;
            e = up;
        }
        return e;
    }

    public static boolean isAlly(@Nullable Entity a, @Nullable Entity b) {
        if (a == null || b == null) return false;
        if (a == b) return true;
        Entity ra = root(a), rb = root(b);
        if (ra == rb) return true;
        boolean ally = ra.isAlliedTo(rb);
        if (!ally && ra instanceof Member ma && rb instanceof Member mb) {
            String fa = ma.faction();
            ally = fa != null && fa.equals(mb.faction());
        }
        for (Rule rule : RULES) {
            Boolean r = rule.allied(ra, rb);
            if (Boolean.FALSE.equals(r)) return false;
            if (Boolean.TRUE.equals(r)) ally = true;
        }
        return ally;
    }

    /** 術や体術で傷つけてよい相手か。範囲攻撃・照準補助・追尾はすべてこれで絞る */
    public static boolean canHarm(@Nullable Entity attacker, Entity target) {
        if (!(target instanceof LivingEntity) && !(target instanceof PartEntity<?>)) return false;
        if (target == attacker || !target.isAlive() || target.isSpectator() || target.isInvulnerable() || target instanceof ArmorStand || target instanceof dev.kiso.ninkai.sato.Jumin j && j.away()) return false;
        if (target instanceof Player p && p.getAbilities().invulnerable) return false;
        if (attacker == null) return true;
        Entity ra = root(attacker), rt = root(target);
        if (ra == rt) return false;
        if (ra instanceof Player pa && rt instanceof Player pt) {
            if (pa.getServer() != null && !pa.getServer().isPvpAllowed()) return false;
            if (!pa.canHarmPlayer(pt)) return false;
        }
        // 幻惑された者には敵味方の区別がつかない
        if (attacker instanceof LivingEntity l && NkEffects.has(l, NkEffects.CONFUSION)) return true;
        return CombatConfig.friendlyFire() || !isAlly(ra, target) && !isAlly(ra, rt) && !(ra instanceof Player && isBystander(ra, target));
    }

    /** 巻き添えにしたくない相手: 里の者、村人と行商人、人に飼われた獣、人の作ったゴーレム。向こうから襲ってくる間は別 */
    private static boolean isBystander(Entity player, Entity target) {
        if (target instanceof net.minecraft.world.entity.Mob m && m.getTarget() == player) return false;
        return target instanceof net.minecraft.world.entity.npc.AbstractVillager || target instanceof dev.kiso.ninkai.sato.Jumin || target instanceof dev.kiso.ninkai.mise.Shounin
            || target instanceof net.minecraft.world.entity.TamableAnimal t && t.isTame() && (t.getOwner() == null || t.getOwner() instanceof Player)
            || target instanceof net.minecraft.world.entity.animal.horse.AbstractHorse h && h.isTamed()
            || target instanceof net.minecraft.world.entity.animal.IronGolem g && g.isPlayerCreated();
    }

    /** 癒し・加護の対象にしてよいか（自分を含む） */
    public static boolean canHelp(Entity helper, Entity target) {
        return target instanceof LivingEntity l && l.isAlive() && !target.isSpectator() && !(target instanceof ArmorStand) && isAlly(helper, target);
    }
}
