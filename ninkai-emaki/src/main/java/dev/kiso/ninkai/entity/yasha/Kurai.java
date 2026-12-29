package dev.kiso.ninkai.entity.yasha;

import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.WorldLeftovers;
import dev.kiso.ninkai.combat.clash.ExchangeBrain;
import dev.kiso.ninkai.combat.clash.Midare;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import dev.kiso.ninkai.ninja.NinjaLogic;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * 果たし合いの場。果たし状が燃えてから夜叉が去るまでを進め、誰が加わっているか・段・勝ち負けを受け持つ。
 * 夜叉ひとりひとりの事は何も知らない（それは {@link Shibai}）。
 */
public final class Kurai {
    /** 場の広さ。ここを出れば、相手は去る */
    public static final double RADIUS = 48;
    /** 燃える果たし状と、そのあとのひと呼吸の静けさ */
    public static final int BURN = 48;
    /** 開いた時にこの近さにいた者は、初めから加わる */
    private static final double JOIN = 16;
    private static final Map<UUID, Kurai> ALL = WorldLeftovers.track(new HashMap<>());

    public final ServerLevel level;
    public final Vec3 center;
    public final Yasha who;
    public final Yakusha role;
    private final Set<UUID> members = new HashSet<>(), skips = new HashSet<>(), lost = new HashSet<>(), fallen = new HashSet<>();
    private final Map<UUID, int[]> crouch = new HashMap<>();
    private int away, shiftTo, eff, clock;
    private long shield;
    private boolean over, won;
    /** 果たし状を燃やした者。命令で呼んだ時は null */
    @Nullable private UUID owner;

    private Kurai(ServerLevel level, Yakusha role, Vec3 center) {
        this.level = level;
        this.role = role;
        this.center = center;
        who = new Yasha(YashaInit.YASHA.get(), level);
    }

    // ------------------------------------------------------------ 開く

    /** @param full 長い登場 @param serious 本気 */
    @Nullable
    public static Kurai open(ServerPlayer p, Hoshi star, boolean full, boolean serious) {
        Yakusha role = Yakushas.of(star);
        if (role == null || !(p.level() instanceof ServerLevel level)) return null;
        Vec3 at = place(p, role.distance());
        if (at == null) return null;
        Kurai k = new Kurai(level, role, at.add(p.position()).scale(0.5));
        for (ServerPlayer q : level.players()) if (q.isAlive() && !q.isSpectator() && q.distanceToSqr(p) < JOIN * JOIN) k.members.add(q.getUUID());
        k.members.add(p.getUUID());
        k.eff = star.level;
        for (ServerPlayer q : k.present()) k.eff = Math.max(k.eff, Yasha.levelOf(q));
        Yasha y = k.who;
        y.moveTo(at.x, at.y, at.z, yaw(at, p.position()), 0);
        y.yBodyRot = y.yHeadRot = y.getYRot();
        y.cast(role, k);
        y.flags(full, serious, level.getDifficulty() == Difficulty.PEACEFUL);
        y.scene(Yasha.Scene.BURN);
        y.setFoe(p);
        k.scale(true);
        if (!level.addFreshEntity(y)) return null;
        ALL.put(y.getUUID(), k);
        return k;
    }

    /** この一戦は、この人の果たし状で始まった */
    void paid(ServerPlayer p) {
        owner = p.getUUID();
        YashaRecord.of(p).lend(role.star);
    }

    private static float yaw(Vec3 from, Vec3 to) {
        return (float) (Mth.atan2(-(to.x - from.x), to.z - from.z) * Mth.RAD_TO_DEG);
    }

    /** 相手が立てる場所。まず目の前、だめなら回り込みながら探す */
    @Nullable
    static Vec3 place(ServerPlayer p, double far) {
        ServerLevel l = (ServerLevel) p.level();
        for (double d : new double[] {far, far * 0.8, far * 0.62}) for (int i = 0; i < 12; i++) {
            float a = (p.getYRot() + (i % 2 == 0 ? 1 : -1) * ((i + 1) / 2) * 30F) * Mth.DEG_TO_RAD;
            BlockPos at = BlockPos.containing(p.getX() - Mth.sin(a) * d, p.getY(), p.getZ() + Mth.cos(a) * d);
            if (!l.isLoaded(at)) continue;
            int y = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ());
            if (Math.abs(y - p.getY()) > 3.5) continue;
            BlockPos foot = new BlockPos(at.getX(), y, at.getZ());
            BlockState under = l.getBlockState(foot.below());
            if (!under.getFluidState().isEmpty() || !l.getBlockState(foot).getCollisionShape(l, foot).isEmpty() || !l.canSeeSky(foot.above(3))) continue;
            return new Vec3(at.getX() + 0.5, y, at.getZ() + 0.5);
        }
        return null;
    }

    // ------------------------------------------------------------ 誰がいるか

    @Nullable
    public static Kurai of(ServerPlayer p) {
        for (Kurai k : ALL.values()) if (!k.over && k.members.contains(p.getUUID())) return k;
        return null;
    }

    /** そこを含む場 */
    @Nullable
    public static Kurai at(Level level, Vec3 pos, double radius) {
        for (Kurai k : ALL.values()) if (!k.over && k.level == level && k.center.distanceToSqr(pos) < radius * radius) return k;
        return null;
    }

    static List<Kurai> all() {
        return new ArrayList<>(ALL.values());
    }

    /** 加わっていて、いま場にいる人 */
    public List<ServerPlayer> present() {
        List<ServerPlayer> l = new ArrayList<>();
        for (UUID id : members) {
            if (!lost.contains(id) && level.getPlayerByUUID(id) instanceof ServerPlayer p && p.isAlive() && !p.isSpectator() && p.position().distanceToSqr(center) < RADIUS * RADIUS) l.add(p);
        }
        return l;
    }

    /** 加わっていなくても、見える所にいる人 */
    public List<ServerPlayer> near(double r) {
        List<ServerPlayer> l = new ArrayList<>();
        for (ServerPlayer p : level.players()) if (p.position().distanceToSqr(center) < r * r) l.add(p);
        return l;
    }

    public int level() {
        return eff;
    }

    /** 今の段で、これより下へは減らない */
    float floor() {
        return who.getMaxHealth() * (3 - Math.min(3, who.phase())) / 3F;
    }

    /** 人数と忍レベルに合わせる。途中で人が増えたら、減り具合を保って背伸びする */
    private void scale(boolean fresh) {
        int n = Math.max(1, members.size() - lost.size());
        float up = eff - role.star.level, h = role.health() * (1 + 0.035F * up) * (1 + 0.7F * (n - 1)) * (who.serious() ? 1.25F : 1F) * YashaConfig.health();
        float hard = switch (level.getDifficulty()) {
            case EASY -> 0.75F;
            case HARD -> 1.25F;
            default -> 1F;
        };
        float ratio = fresh ? 1 : who.getHealth() / who.getMaxHealth();
        who.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(role.attack() * (1 + 0.015F * up) * hard * (who.serious() ? 1.15F : 1F) * YashaConfig.damage());
        // 器は 1024 まで。溢れた分は、傷の通りにくさになる
        who.tough = Math.max(1, h / 1024);
        who.getAttribute(Attributes.MAX_HEALTH).setBaseValue(Math.min(1024, h));
        who.setHealth(who.getMaxHealth() * ratio);
    }

    // ------------------------------------------------------------ 進む

    void tick() {
        if (over) return;
        int t = clock++;
        Shibai s = who.shibai();
        List<ServerPlayer> here = present();
        ServerPlayer foe = pick(here);
        who.setFoe(foe);
        s.age++;
        switch (who.scene()) {
            case BURN -> {
                if (t == BURN - 10) s.setting();
                if (here.isEmpty()) dismiss();
                else if (t >= BURN) {
                    for (ServerPlayer p : here) YashaRecord.of(p).see(role.star);
                    to(Yasha.Scene.ARRIVAL);
                }
            }
            case ARRIVAL -> {
                s.arriving(t);
                if (here.isEmpty()) leave(null);
                else if (t >= role.arrivalTicks(who.fullArrival()) || t > 6 && here.stream().allMatch(p -> skips.contains(p.getUUID()))) to(Yasha.Scene.BOW);
            }
            case BOW -> {
                s.bowing(t);
                if (!gone(here) && t >= role.bowTicks()) fight(false);
            }
            case FIGHT -> {
                if (sparring(here) || gone(here)) return;
                habits(here);
                if (!s.migaru.tick(foe)) s.tick(foe);
            }
            case SHIFT -> {
                s.shifting(shiftTo, t);
                if (t >= role.shiftTicks(shiftTo)) {
                    to(Yasha.Scene.FIGHT);
                    who.setMove(0, 0);
                    s.phase(shiftTo);
                }
            }
            case FAREWELL -> {
                s.farewell(t);
                if (t == role.farewellTicks() - 40) reward();
                if (t >= role.farewellTicks()) close();
            }
            case LEAVE -> {
                s.leaving(t);
                if (t >= role.leaveTicks()) close();
            }
        }
        if (who.getY() < center.y - 14) who.teleportTo(center.x, center.y, center.z);
    }

    /** 次の tick が、その場面の 0 */
    private void to(Yasha.Scene s) {
        clock = 0;
        who.scene(s);
        who.shibai().age = 0;
    }

    /** いちばん近い者。いま見ている者を少しひいきする */
    @Nullable
    private ServerPlayer pick(List<ServerPlayer> here) {
        ServerPlayer best = null;
        double near = 1e9;
        for (ServerPlayer p : here) {
            double d = p.distanceTo(who) - (p == who.getTarget() ? 5 : 0);
            if (d < near) {
                near = d;
                best = p;
            }
        }
        return best;
    }

    /** 倒れた。すぐに起き上がっても、この一戦では負けたまま */
    void fell(UUID id) {
        if (members.contains(id)) fallen.add(id);
    }

    /** 誰もいなくなったか。倒されたのなら、その場で勝ち名乗り */
    private boolean gone(List<ServerPlayer> here) {
        for (UUID id : members) {
            if (lost.contains(id) || !(level.getServer().getPlayerList().getPlayer(id) instanceof ServerPlayer p) || p.isAlive() && !fallen.remove(id)) continue;
            lost.add(id);
            who.shibai().felled(p);
        }
        if (!here.isEmpty()) {
            away = 0;
            return false;
        }
        if (lost.size() >= members.size()) leave("win");
        else if (++away > 40) leave("alone");
        return true;
    }

    /** 平和な世界では命まで取らない。半分の心臓まで追い込まれたら、そこまで */
    private boolean sparring(List<ServerPlayer> here) {
        if (!who.sparring()) return false;
        for (ServerPlayer p : here) if (p.getHealth() <= 1.01F && lost.add(p.getUUID())) who.shibai().felled(p);
        if (lost.size() < members.size()) return false;
        leave("win");
        return true;
    }

    /** しゃがみを二度重ねれば煽り */
    private void habits(List<ServerPlayer> here) {
        for (ServerPlayer p : here) {
            int[] c = crouch.computeIfAbsent(p.getUUID(), k -> new int[] {0, -100});
            boolean now = p.isShiftKeyDown();
            if (now && c[0] == 0) {
                if (who.tickCount - c[1] < 12) {
                    who.shibai().taunted(p);
                    c[1] = -100;
                } else c[1] = who.tickCount;
            }
            c[0] = now ? 1 : 0;
        }
    }

    // ------------------------------------------------------------ 変わり目

    /** この人の刃を受けるか。加わっていない者は、打てば加わる。礼の間の一太刀は、始まりの合図になる */
    boolean struckBy(ServerPlayer by) {
        if (lost.contains(by.getUUID()) || by.position().distanceToSqr(center) > RADIUS * RADIUS) return false;
        if (members.add(by.getUUID())) scale(false);
        if (who.scene() == Yasha.Scene.BOW) {
            fight(true);
            return false;
        }
        return true;
    }

    private void fight(boolean struck) {
        to(Yasha.Scene.FIGHT);
        who.setMove(0, 0);
        who.shibai().begin(struck);
    }

    void wounded(LivingEntity by) {
        if (who.scene() == Yasha.Scene.FIGHT && who.getHealth() <= Math.max(1, floor()) + 0.01F) end(by);
    }

    /** 決め手。段の体力の半分を奪う。段が終わるのは、底まで減った時だけ */
    boolean broken(LivingEntity by) {
        if (who.scene() != Yasha.Scene.FIGHT) return false;
        who.setHealth(Math.max(floor(), who.getHealth() - who.getMaxHealth() / 6));
        if (who.getHealth() <= Math.max(1, floor()) + 0.01F) end(by);
        else who.shibai().finished(by);
        return true;
    }

    /** カットが目を奪っている間、加わっている者は傷つかない */
    void shield(int ticks) {
        shield = Math.max(shield, level.getGameTime() + ticks);
    }

    /** 段の体力が尽きた */
    private void end(LivingEntity by) {
        calm();
        if (who.phase() >= 3) {
            if (who.shibai().yields(by)) won(by);
            return;
        }
        shiftTo = who.phase() + 1;
        who.phase(shiftTo);
        who.setMove(0, 0);
        to(Yasha.Scene.SHIFT);
    }

    private void calm() {
        ExchangeBrain b = ExchangeBrain.get(who);
        if (b != null) b.leave();
        Midare.clear(who);
        CombatState.recover(who);
        who.getNavigation().stop();
        who.shibai().migaru.land();
        shield = 0;
    }

    void won(LivingEntity by) {
        if (who.scene() != Yasha.Scene.FIGHT) return;
        won = true;
        calm();
        who.setMove(0, 0);
        to(Yasha.Scene.FAREWELL);
    }

    /** 星が灯り、褒美が渡る。初めてなら得物、二度目からは証と巻物。稽古（平和な世界）では、星も品も無い */
    private void reward() {
        if (who.sparring()) return;
        for (ServerPlayer p : present()) {
            YashaRecord r = YashaRecord.of(p);
            boolean first = !r.lit(role.star);
            List<ItemStack> gifts = new ArrayList<>();
            if (first) {
                r.light(p, r.lit() | role.star.bit());
                gifts.addAll(role.okurimono());
            }
            LootParams q = new LootParams.Builder(level).withParameter(LootContextParams.THIS_ENTITY, who).withParameter(LootContextParams.ORIGIN, who.position()).withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().playerAttack(p))
                .withOptionalParameter(LootContextParams.LAST_DAMAGE_PLAYER, p).withLuck(who.serious() ? 2 : p.getLuck()).create(LootContextParamSets.ENTITY);
            if (!first) gifts.addAll(level.getServer().reloadableRegistries().getLootTable(role.loot()).getRandomItems(q));
            for (ItemStack i : gifts) p.getInventory().placeItemBackInInventory(i);
            NinjaLogic.addExp(p, role.star.level * (first ? 60 : who.serious() ? 34 : 20));
            YashaNet.won(p, role.star, first);
        }
    }

    /** 相手が去る */
    void leave(@Nullable String line) {
        if (who.scene() == Yasha.Scene.LEAVE || over) return;
        calm();
        who.setMove(0, 0);
        if (line != null) who.say(line);
        to(Yasha.Scene.LEAVE);
    }

    /** 消えて、場を畳む */
    private void close() {
        over = true;
        ALL.remove(who.getUUID());
        who.discard();
        if (owner != null && level.getServer().getPlayerList().getPlayer(owner) instanceof ServerPlayer p) {
            YashaRecord r = YashaRecord.of(p);
            // 勝てば果たし状は灰のまま。それ以外は手元に戻る（倒れている者には、起き上がった時に）
            if (won && !who.sparring()) r.settle();
            else r.giveBack(p);
        }
    }

    /** 見せ場なしで今すぐ終える（命令・世界が閉じる時） */
    public void dismiss() {
        if (!over) close();
    }

    void skip(ServerPlayer p) {
        if (members.contains(p.getUUID()) && who.scene() == Yasha.Scene.ARRIVAL) skips.add(p.getUUID());
    }

    /** 加わっている者を、よそ者から守る場面か */
    boolean guards(ServerPlayer p) {
        return members.contains(p.getUUID()) && (level.getGameTime() < shield || who.scene() == Yasha.Scene.ARRIVAL || who.scene() == Yasha.Scene.SHIFT || who.scene() == Yasha.Scene.FAREWELL);
    }

    /** 稽古・撮影用: その段まで飛ばす。4 なら負けを認めさせる */
    void jump(int n, ServerPlayer by) {
        if (who.scene() == Yasha.Scene.BURN || who.scene() == Yasha.Scene.ARRIVAL) to(Yasha.Scene.BOW);
        if (who.scene() == Yasha.Scene.BOW) fight(true);
        if (n > 3) {
            who.phase(3);
            won(by);
        } else if (n > 1) {
            who.phase(n - 1);
            who.setHealth(floor());
            end(by);
        }
    }
}
