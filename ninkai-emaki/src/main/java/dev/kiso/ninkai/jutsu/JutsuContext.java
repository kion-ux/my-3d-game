package dev.kiso.ninkai.jutsu;

import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.ninja.Aim;
import dev.kiso.ninkai.ninja.Mastery;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 術1回分の発動文脈（サーバー側）。術者はプレイヤーとは限らない（NPC・ボス・分身も同じ術を使う）。
 * コールバックのたびに新しく作られるが、{@link #run} と {@link #data} は同じ詠唱の間ずっと共有される。
 *
 * <pre>{@code
 * Vec3 from = ctx.mouth(), dir = ctx.aimFrom(from, 24);
 * ctx.sound("katon.breath", 1F, 1F);
 * ctx.every(10, 3, i -> spawnFlame(i));            // 3tickおきに10回
 * ctx.later(20, () -> explode(ctx.damage(0.5F)));  // 1秒後
 * }</pre>
 */
public class JutsuContext {
    public final ServerLevel level;
    public final LivingEntity caster;
    public final Jutsu jutsu;
    /** 威力倍率。能力値・適性・熟練度・装備・手動結印ボーナスを織り込み済み（標準=1.0） */
    public final float power;
    /** CHARGE の溜め率 0..1（他の方式では1） */
    public final float charge;
    /** CHANNEL / TOGGLE の経過tick */
    public final int tick;
    public final RandomSource random;
    /** この詠唱の記録（手動結印か、中断されたか など） */
    public final CastRun run;

    public JutsuContext(ServerLevel level, LivingEntity caster, Jutsu jutsu, float power, float charge, int tick) {
        this(level, caster, new CastRun(jutsu, power, false, JutsuMath.mastery(caster, jutsu)), charge, tick);
        run.charge = charge;
        run.ticks = tick;
    }

    JutsuContext(ServerLevel level, LivingEntity caster, CastRun run) {
        this(level, caster, run, run.charge, run.ticks);
    }

    private JutsuContext(ServerLevel level, LivingEntity caster, CastRun run, float charge, int tick) {
        this.level = level;
        this.caster = caster;
        this.jutsu = run.jutsu;
        this.power = run.power;
        this.charge = charge;
        this.tick = tick;
        this.random = caster.getRandom();
        this.run = run;
    }

    // ------------------------------------------------------------ 術者

    /** 術者がプレイヤーなら本人、違えば null */
    @Nullable
    public ServerPlayer player() {
        return caster instanceof ServerPlayer p ? p : null;
    }

    /** しゃがみながら使った（「Shift+発動」の別の使い方がある術用） */
    public boolean sneaking() {
        return caster.isShiftKeyDown();
    }

    /** 熟練度の段階 */
    public Mastery mastery() {
        return run.mastery;
    }

    /** 皆伝か（見た目を一段豪華にする） */
    public boolean mastered() {
        return run.mastery == Mastery.KAIDEN;
    }

    /** 死亡・気絶・離脱で終わった。channelEnd / toggleOff / exit で「締めの一撃」を出すかどうかの判断に使う */
    public boolean aborted() {
        return run.aborted;
    }

    /** この詠唱だけの状態。術のフィールドは全術者で共有されるので使わないこと */
    public <T> T data(Class<T> type, Supplier<T> create) {
        return run.data(type, create);
    }

    @Nullable
    public <T> T data(Class<T> type) {
        return run.data(type);
    }

    // ------------------------------------------------------------ 威力

    /** 基準ダメージ = 等級の基準 × 威力倍率。多段の術は合計がこれの±25%に入るよう {@link #damage(float)} で割る */
    public float damage() {
        return jutsu.rank().baseDamage * power;
    }

    /** 基準ダメージの一部。例: 5連撃なら {@code damage(0.2F)} */
    public float damage(float share) {
        return damage() * share;
    }

    /** 溜め率で min..max を補間（溜め0で min、最大で max） */
    public float byCharge(float min, float max) {
        return Mth.lerp(charge, min, max);
    }

    // ------------------------------------------------------------ 位置と向き

    public Vec3 eye() {
        return caster.getEyePosition();
    }

    public Vec3 look() {
        return caster.getLookAngle();
    }

    /** 水平にした視線（真上・真下を向いていても体の正面になる） */
    public Vec3 forward() {
        return Vec3.directionFromRotation(0F, caster.getYRot());
    }

    /** 術者から見て右 */
    public Vec3 right() {
        Vec3 f = forward();
        return new Vec3(-f.z, 0, f.x);
    }

    /** 体の中心 */
    public Vec3 center() {
        return caster.position().add(0, caster.getBbHeight() * 0.5, 0);
    }

    /** 口元（息吹の術の起点） */
    public Vec3 mouth() {
        double s = scale();
        return eye().add(look().scale(0.35 * s)).add(0, -0.14 * s, 0);
    }

    public Vec3 rightHand() {
        return hand(true);
    }

    public Vec3 leftHand() {
        return hand(false);
    }

    /** 両手を前へ突き出した時の掌の間 */
    public Vec3 hands() {
        return rightHand().add(leftHand()).scale(0.5);
    }

    /** 前へ伸ばした手のおおよその位置。サーバーは骨格を持たないので体格から求める（弾の出どころには十分な精度） */
    public Vec3 hand(boolean right) {
        double s = scale();
        Vec3 look = look();
        // 肩(高さ1.38)から視線方向へ腕の長さだけ。下を向けば手も下がる
        Vec3 shoulder = caster.position().add(0, (caster.isCrouching() ? 1.12 : 1.38) * s, 0).add(right().scale((right ? 0.3 : -0.3) * s));
        return shoulder.add(look.scale(0.62 * s));
    }

    private double scale() {
        // 人型の目の高さ1.62を1とする体格。大入道のような大きなNPCでも手の高さが合う
        return caster instanceof Player ? caster.getScale() : Mth.clamp(caster.getEyeHeight(net.minecraft.world.entity.Pose.STANDING) / 1.62, 0.3, 8.0);
    }

    // ------------------------------------------------------------ 照準

    /** 照準点。プレイヤーはカメラの視線が当たる所、NPCは標的の体の中心 */
    public Vec3 aim(double maxRange) {
        LivingEntity t = mobTarget();
        if (t != null) {
            Vec3 c = t.position().add(0, t.getBbHeight() * 0.55, 0);
            Vec3 d = c.subtract(eye());
            return d.length() <= maxRange ? c : eye().add(d.normalize().scale(maxRange));
        }
        return Aim.point(caster, maxRange);
    }

    /** 目から照準点への向き */
    public Vec3 aimDir(double maxRange) {
        return aimFrom(eye(), maxRange);
    }

    /** ある場所（手・口など）から照準点への向き。弾は必ずこれで撃つと、手から出て照準へ収束する */
    public Vec3 aimFrom(Vec3 from, double maxRange) {
        Vec3 point = aim(maxRange);
        // 目の前の壁や敵を狙った時は、手から見て後ろ向きになり得る。その時は視線そのものを使う
        Vec3 d = point.subtract(from);
        return d.lengthSqr() < 1.0 || d.dot(look()) <= 0 ? mobTarget() != null && d.lengthSqr() > 1.0E-4 ? d.normalize() : look() : d.normalize();
    }

    /**
     * 狙っている相手。ロックオン → 視線が直接当たる相手 → 視線から12度以内で最も近い角度の相手、の順に探す。NPCは自分の標的。
     * 壁の向こうは選ばない。いなければ null
     */
    @Nullable
    public LivingEntity target(double maxRange) {
        return target(maxRange, 12F);
    }

    @Nullable
    public LivingEntity target(double maxRange, float degrees) {
        LivingEntity mob = mobTarget();
        if (mob != null) return mob.distanceTo(caster) <= maxRange + mob.getBbWidth() ? mob : null;
        int locked = Aim.lockedTarget(caster);
        if (locked >= 0 && level.getEntity(locked) instanceof LivingEntity l && l.distanceTo(caster) <= maxRange && isEnemy(l)) return l;
        Vec3 eye = eye(), dir = Aim.direction(caster, maxRange);
        LivingEntity best = null;
        double bestScore = Math.cos(Math.toRadians(degrees));
        for (LivingEntity e : enemies(eye.add(dir.scale(maxRange * 0.5)), maxRange * 0.5 + 2)) {
            AABB box = e.getBoundingBox().inflate(0.2);
            Vec3 to = box.getCenter().subtract(eye);
            double len = to.length();
            if (len > maxRange + e.getBbWidth()) continue;
            boolean direct = box.contains(eye) || box.clip(eye, eye.add(dir.scale(maxRange))).isPresent();
            // 直接当たっている相手は必ず角度だけの相手に勝ち、その中では近い方
            double score = direct ? 3.0 - len / maxRange : to.dot(dir) / Math.max(1.0E-4, len);
            if (score > bestScore && caster.hasLineOfSight(e)) {
                bestScore = score;
                best = e;
            }
        }
        return best;
    }

    @Nullable
    private LivingEntity mobTarget() {
        return caster instanceof Mob m && m.getTarget() != null && m.getTarget().isAlive() ? m.getTarget() : null;
    }

    /** 照準点の真下の地面。空を狙っていても、そこから下へ探して必ず地面の上を返す */
    public Vec3 aimGround(double maxRange) {
        Vec3 p = aim(maxRange);
        // 壁に当たった時は壁の中を探さないよう、少し手前へ戻す
        Vec3 back = p.subtract(look().scale(0.2));
        return groundOr(back, 1.0, 24.0);
    }

    // ------------------------------------------------------------ 地形

    /** {@code pos} の上 up から下 down までで最初に当たる地面の表面。無ければ null。水面で止めたい時は {@link #surface} */
    @Nullable
    public Vec3 ground(Vec3 pos, double up, double down) {
        return clipDown(pos, up, down, ClipContext.Fluid.NONE);
    }

    /** 地面が無ければ元の位置をそのまま返す */
    public Vec3 groundOr(Vec3 pos, double up, double down) {
        Vec3 g = ground(pos, up, down);
        return g == null ? pos : g;
    }

    /** 地面または水面 */
    @Nullable
    public Vec3 surface(Vec3 pos, double up, double down) {
        return clipDown(pos, up, down, ClipContext.Fluid.ANY);
    }

    @Nullable
    private Vec3 clipDown(Vec3 pos, double up, double down, ClipContext.Fluid fluid) {
        // 起点がブロックの中だと即座に当たるので、空いた所まで持ち上げてから下ろす
        double top = up;
        while (top > 0 && inside(pos.add(0, top, 0))) top -= 1;
        BlockHitResult hit = level.clip(new ClipContext(pos.add(0, top, 0), pos.add(0, -down, 0), ClipContext.Block.COLLIDER, fluid, caster));
        return hit.getType() == HitResult.Type.MISS || hit.isInside() ? null : hit.getLocation();
    }

    private boolean inside(Vec3 p) {
        net.minecraft.core.BlockPos bp = net.minecraft.core.BlockPos.containing(p);
        return level.getBlockState(bp).isSuffocating(level, bp);
    }

    // ------------------------------------------------------------ 敵味方

    /** 攻撃してよい相手か。自分・仲間・召喚主・無敵の観戦者・防具立てを除く。NPCはプレイヤーと自分の標的だけを敵とみなす */
    public boolean isEnemy(Entity e) {
        if (!(e instanceof LivingEntity l) || !l.isAlive() || l == caster || l instanceof ArmorStand || l.isSpectator() || isAlly(l) || !Allies.canHarm(caster, l)) return false; // 打っても当たらない村人や飼い獣は、狙わず巻き込まない
        if (l instanceof Player p) {
            return !p.isCreative() && !(caster instanceof Player me && !me.canHarmPlayer(p));
        }
        return !(caster instanceof Mob m) || caster instanceof OwnableEntity o && o.getOwner() instanceof Player
            || l == m.getTarget() || l instanceof Mob lm && lm.getTarget() == caster || l instanceof OwnableEntity lo && lo.getOwner() instanceof Player;
    }

    public boolean isAlly(Entity e) {
        if (e == caster || caster.isAlliedTo(e)) return true;
        LivingEntity mine = caster instanceof OwnableEntity o ? o.getOwner() : null;
        LivingEntity theirs = e instanceof OwnableEntity o ? o.getOwner() : null;
        return e == mine || theirs == caster || mine != null && mine == theirs;
    }

    /** 半径内の敵（近い順） */
    public List<LivingEntity> enemies(Vec3 center, double radius) {
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(center, radius * 2, radius * 2, radius * 2))) {
            if (e.getBoundingBox().distanceToSqr(center) <= radius * radius && isEnemy(e)) out.add(e);
        }
        out.sort(Comparator.comparingDouble(e -> e.distanceToSqr(center)));
        return out;
    }

    /** 円錐の中の敵（近い順）。{@code degrees} は中心線からの角度。壁の向こうの相手は入らない */
    public List<LivingEntity> enemiesInCone(Vec3 origin, Vec3 dir, double range, float degrees) {
        double cos = Math.cos(Math.toRadians(degrees));
        List<LivingEntity> out = enemies(origin, range);
        out.removeIf(e -> {
            Vec3 to = e.getBoundingBox().getCenter().subtract(origin);
            double len = to.length();
            // 密着した相手は角度に関係なく当てる。大きな相手は体の幅のぶん甘く見る
            return len > e.getBbWidth() * 0.5 + 0.8 && to.dot(dir) / len < cos - e.getBbWidth() * 0.25 / len || !open(origin, e);
        });
        return out;
    }

    /** 起点から相手の胴か目まで、壁に遮られずに届くか。起点が壁や床に少し埋まっていても数えない */
    private boolean open(Vec3 origin, LivingEntity e) {
        for (Vec3 at : new Vec3[] {e.getBoundingBox().getCenter(), e.getEyePosition()}) {
            BlockHitResult hit = level.clip(new ClipContext(at, origin, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
            if (hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceToSqr(origin) < 1) return true;
        }
        return false;
    }

    /** 半径内の仲間（自分を含む） */
    public List<LivingEntity> allies(Vec3 center, double radius) {
        List<LivingEntity> out = level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(center, radius * 2, radius * 2, radius * 2),
            e -> e.isAlive() && isAlly(e) && e.getBoundingBox().distanceToSqr(center) <= radius * radius);
        // バニラのチームを組んでいない友人も癒やせるよう、PvPが無効ならプレイヤー同士は味方とみなす
        if (caster instanceof ServerPlayer sp && !sp.server.isPvpAllowed()) {
            for (Player p : level.players()) {
                if (p != caster && p.isAlive() && !p.isSpectator() && p.distanceToSqr(center) <= radius * radius && !out.contains(p)) out.add(p);
            }
        }
        return out;
    }

    // ------------------------------------------------------------ 予約

    /** {@code ticks} 後に1回。術者が死ぬ・次元を移る・ワールドが閉じると自動で取り消される */
    public JutsuTasks.Task later(int ticks, Runnable body) {
        return JutsuTasks.schedule(level, caster, ticks, 1, 1, i -> body.run());
    }

    /** これから {@code ticks} tickの間、毎tick。引数は 0 からの経過tick */
    public JutsuTasks.Task every(int ticks, IntConsumer body) {
        return JutsuTasks.schedule(level, caster, 0, 1, ticks, body);
    }

    /** {@code interval} tickおきに {@code count} 回（1回目はこのtickの終わり）。引数は 0 からの回数 */
    public JutsuTasks.Task every(int count, int interval, IntConsumer body) {
        return JutsuTasks.schedule(level, caster, 0, interval, count, body);
    }

    /** 術者が倒れても止まらない予約（置いた結界、地形の復元など） */
    public JutsuTasks.Task detached(int delay, int interval, int count, IntConsumer body) {
        return JutsuTasks.schedule(level, null, delay, interval, count, body);
    }

    // ------------------------------------------------------------ 演出

    public void sound(String id, float volume, float pitch) {
        NkSounds.play(caster, id, volume, pitch);
    }

    public void soundAt(Vec3 pos, String id, float volume, float pitch) {
        NkSounds.play(level, pos, id, volume, pitch);
    }

    /** その術の名前空間のFX。{@code ctx.fx("burst", pos)} → {@code "<系統>/<術名>/burst"} */
    public Fx fx(String part, Vec3 pos) {
        return Fx.at(level, fxId(part), pos).dir(look()).scale(1F);
    }

    /** 術者に追従するFX */
    public Fx fxOn(String part) {
        return Fx.on(caster, fxId(part));
    }

    /** 別のエンティティに追従するFX */
    public Fx fxOn(Entity e, String part) {
        return Fx.on(e, fxId(part));
    }

    private String fxId(String part) {
        return part.indexOf(':') >= 0 || part.startsWith("core/") ? part : jutsu.id().getPath() + "/" + part;
    }

    /** 術者のアニメ（人型は "cast_palm" のように略せる） */
    public void anim(String name) {
        NkAnim.play(caster, name);
    }

    // ------------------------------------------------------------ 流れの制御

    /** canCast の中で呼ぶ: 発動できない理由を伝えて false を返す。{@code return ctx.fail(Component.translatable("..."))} */
    public boolean fail(Component reason) {
        run.failure = CastFail.condition(jutsu, reason);
        return false;
    }

    /** execute / toggleOn の中で呼ぶ: 不発。チャクラを払い戻し、クールダウンを始めず、理由を出す（標的がいなかった時など） */
    public void fizzle(@Nullable Component reason) {
        run.fizzled = true;
        run.failure = CastFail.condition(jutsu, reason);
    }

    /** 今回だけクールダウンを変える（補正後のtick） */
    public void cooldown(int ticks) {
        run.cooldown = Math.max(1, ticks);
    }

    /** 追撃の受付を好きな時に開く（既定の delay/window では合わない時）。execute の中で呼ぶと自動の受付は開かない */
    public void openFollowUp(int delay, int window) {
        CastManager.openFollowUp(caster, run, delay, window);
    }

    /** 追撃の受付を閉じる */
    public void closeFollowUp() {
        CastManager.closeFollowUp(caster, jutsu);
    }

    /** 自分から持続を終える */
    public void endChannel() {
        if (CastState.of(caster).jutsu == jutsu) CastManager.cancel(caster);
    }

    /** 自分から切替を解除する（着地した、砂が尽きた など） */
    public void endToggle() {
        CastManager.toggleOff(caster, jutsu);
    }
}
