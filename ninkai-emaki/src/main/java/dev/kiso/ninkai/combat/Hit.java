package dev.kiso.ninkai.combat;

import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.entity.PartEntity;

/**
 * 術・体術・忍具が与える当たりの唯一の入口（サーバー側）。相性・連携・受け・PvP補正・ボス上限・ノックバック・
 * ヒットストップ・当たりの演出までをまとめて行う。1つ作って何体にでも {@link #apply} できる。
 *
 * <pre>{@code
 * Hit.of(ctx).damage(9).knockback(0.8).launch(0.35).fire(60).heavy().apply(target);
 * Hit.by(npc).school(School.RAITON).damage(6).effect(NkEffects.PARALYSIS, 60).applyAll(Targets.sphere(npc, level, pos, 4));
 * }</pre>
 */
public final class Hit {
    /** 当たりの演出の種類 */
    public enum Style { NONE, LIGHT, HEAVY, SLASH }

    /**
     * @param landed  当たったか（受けで防がれた場合は false、削りダメージが通っていれば guard が BLOCKED）
     * @param dealt   実際に減らした体力
     * @param shattered 凍結を砕いたか
     */
    public record Result(boolean landed, float dealt, boolean killed, Guard.Result guard, boolean shattered) {
        public static final Result MISS = new Result(false, 0, false, Guard.Result.NONE, false);
    }

    private record Status(Holder<MobEffect> effect, int ticks, int amplifier) {}

    @Nullable public final LivingEntity attacker;
    @Nullable private Entity direct;
    @Nullable private Vec3 from;
    @Nullable private Jutsu jutsu;
    @Nullable private School school;
    @Nullable private ResourceKey<DamageType> type;
    @Nullable private ItemStack weapon;
    private float power = 1F;
    private float damage;
    private double knockback;
    private double launch;
    @Nullable private Vec3 direction;
    @Nullable private Vec3 push;
    @Nullable private Vec3 pullTo;
    private double pull;
    private int fire;
    private int chill;
    @Nullable private List<Status> statuses;
    private Style style = Style.LIGHT;
    private int hitstop = -1;
    private int hitstun;
    private int color = -1;
    @Nullable private String sound;
    private boolean combo = true;
    private boolean unblockable;
    private boolean plain;
    private float flare;
    private boolean force;
    private float guardDamage = 1F;
    @Nullable private String rehitKey;
    private int rehitTicks;
    @Nullable private BiConsumer<LivingEntity, Result> after;

    private Hit(@Nullable LivingEntity attacker) {
        this.attacker = attacker;
    }

    // ------------------------------------------------------------ 作る

    /** 術から: 系統・術名・威力倍率を引き継ぐ */
    public static Hit of(JutsuContext ctx) {
        Hit h = new Hit(ctx.caster);
        h.jutsu = ctx.jutsu;
        h.school = ctx.jutsu == null ? null : ctx.jutsu.school();
        h.power = ctx.power;
        return h;
    }

    public static Hit by(@Nullable LivingEntity attacker) {
        return new Hit(attacker);
    }

    public Hit school(School s) { this.school = s; return this; }
    /** 術の死亡メッセージと熟練度のために、どの術かを記録する */
    public Hit jutsu(Jutsu j) { this.jutsu = j; this.school = j.school(); return this; }
    public Hit power(float p) { this.power = p; return this; }
    /** 弾や召喚獣など、直接当てた実体 */
    public Hit via(@Nullable Entity e) { this.direct = e; return this; }
    /** 衝撃の中心。ノックバックと受けの向きはここから計算する（省略時は via、次に術者の位置） */
    public Hit from(Vec3 p) { this.from = p; return this; }
    public Hit type(ResourceKey<DamageType> t) { this.type = t; return this; }
    public Hit weapon(ItemStack stack) { this.weapon = stack; return this; }

    /** 威力（倍率・補正前）。0 なら状態異常や押し出しだけ */
    public Hit damage(float amount) { this.damage = amount; return this; }
    /** 術の等級の基準威力の何割か。{@code Hit.of(ctx).share(0.2F)} を5回当てると基準どおりになる */
    public Hit share(float ratio) { this.damage = (jutsu == null ? 6F : jutsu.rank().baseDamage) * ratio; return this; }

    /** 水平に押し飛ばす強さ（0.4=バニラの素手、1=強打、2以上=大技） */
    public Hit knockback(double strength) { this.knockback = strength; return this; }
    /** 押す向きを固定する（省略時は中心から外向き） */
    public Hit dir(Vec3 d) { this.direction = d; return this; }
    /** 上へ打ち上げる速度（0.45=1マス、0.8=約3マス） */
    public Hit launch(double up) { this.launch = up; return this; }
    /** 速度をそのまま加える（下向きに叩き落とす時など） */
    public Hit push(Vec3 velocity) { this.push = velocity; return this; }
    /** 点へ引き寄せる */
    public Hit pull(Vec3 to, double strength) { this.pullTo = to; this.pull = strength; return this; }

    /** 燃やすtick */
    public Hit fire(int ticks) { this.fire = ticks; return this; }
    /** 凍えを重ねる段数 */
    public Hit chill(int stacks) { this.chill = stacks; return this; }
    public Hit effect(Holder<MobEffect> effect, int ticks) { return effect(effect, ticks, 0); }

    public Hit effect(Holder<MobEffect> effect, int ticks, int amplifier) {
        if (statuses == null) statuses = new ArrayList<>(2);
        statuses.add(new Status(effect, ticks, amplifier));
        return this;
    }

    public Hit stagger(int ticks) { return effect(NkEffects.STAGGER, ticks); }

    /** 重い一撃の演出と長めのヒットストップ */
    public Hit heavy() { this.style = Style.HEAVY; return this; }
    public Hit slash() { this.style = Style.SLASH; return this; }
    /** 当たりの演出を出さない（毎tickの持続ダメージなど） */
    public Hit silent() { this.style = Style.NONE; if (hitstop < 0) hitstop = 0; return this; }
    public Hit style(Style s) { this.style = s; return this; }
    /** 省略時は LIGHT 1 / SLASH 2 / HEAVY 4 tick。0で無し */
    public Hit hitstop(int ticks) { this.hitstop = ticks; return this; }
    /** 相手が動けない短い怯み。連打の間に逃がさないために使う */
    public Hit hitstun(int ticks) { this.hitstun = ticks; return this; }
    public Hit color(int rgb) { this.color = rgb; return this; }
    /** 当たりの絵だけを出さない（音・止め・ひるみは残る）。呼ぶ側が自分の絵を出す時に */
    public Hit plain() { this.plain = true; return this; }
    /** 重い当たりの星の大きさ（1=締め）。書けば、芯は 2tick で消えて輪と煙が残る。連撃の途中を小さく見せる時に */
    public Hit flare(double k) { this.flare = (float) k; return this; }
    public Hit sound(String id) { this.sound = id; return this; }

    /** 属性の連携（濡れ×雷など）を起こさない */
    public Hit noCombo() { this.combo = false; return this; }
    /** 受けられない */
    public Hit unblockable() { this.unblockable = true; return this; }
    /** 受けた相手のスタミナをどれだけ削るか（1=普通、2=受け崩し） */
    public Hit guardBreak(float factor) { this.guardDamage = factor; return this; }
    /** 味方・自分にも当てる（自傷や事故用） */
    public Hit force() { this.force = true; return this; }
    /** 同じ key の当たりは、1体につき ticks に1回だけ通す */
    public Hit every(String key, int ticks) { this.rehitKey = key; this.rehitTicks = ticks; return this; }
    /** 1体ごとの結果を受け取る */
    public Hit then(BiConsumer<LivingEntity, Result> callback) { this.after = callback; return this; }

    @Nullable public Jutsu jutsu() { return jutsu; }
    @Nullable public School school() { return school; }
    public Element element() { return Element.of(school); }
    public Style style() { return style; }
    @Nullable public Entity direct() { return direct; }

    // ------------------------------------------------------------ 当てる

    /** @return 当たった数 */
    public int applyAll(Iterable<? extends Entity> targets) {
        int n = 0;
        for (Entity t : targets) if (apply(t).landed) n++;
        return n;
    }

    public Result apply(Entity victim) {
        Entity body = victim instanceof PartEntity<?> part ? part.getParent() : victim;
        if (!(victim.level() instanceof ServerLevel level) || !(body instanceof LivingEntity target)) return Result.MISS;
        if (!force && !Allies.canHarm(attacker, target)) return Result.MISS;
        if (rehitKey != null && !CombatState.rehit(target, rehitKey, rehitTicks)) return Result.MISS;

        Vec3 origin = origin(target);
        Element element = element();
        boolean boss = Boss.is(target);
        boolean player = target instanceof Player;
        boolean wet = NkEffects.isWet(target);
        boolean frozen = target.hasEffect(NkEffects.FROZEN);
        boolean blunt = school == School.TAIJUTSU || school == School.DOTON || style == Style.HEAVY && type == NkDamage.WEAPON;
        boolean shatter = combo && frozen && blunt;

        float amount = damage * power * CombatConfig.damage();
        amount *= element.against(Element.of(target));
        if (combo) {
            if (element == Element.LIGHTNING && wet) amount *= 1.4F;
            if (element == Element.FIRE && wet) amount *= 0.7F;
            if (element == Element.WIND && target.isOnFire()) amount *= 1.2F;
            if (shatter) amount *= 1.6F;
            if (element == Element.FIRE && CombatState.of(target).boundBy == School.MOKUTON && target.hasEffect(NkEffects.BOUND)) amount *= 1.25F;
        }
        if (element == Element.FIRE && (target.fireImmune() || target.hasEffect(MobEffects.FIRE_RESISTANCE))) amount *= 0.5F;
        if (attacker != null && attacker.hasEffect(NkEffects.EXHAUST)) amount *= 0.8F;
        if (player) amount *= attacker instanceof Player ? CombatConfig.pvp() : CombatConfig.mobToPlayer();
        if (boss) amount = Math.min(amount, target.getMaxHealth() * CombatConfig.bossCap());

        HitEvent.Pre pre = new HitEvent.Pre(this, target, amount);
        if (NeoForge.EVENT_BUS.post(pre).isCanceled()) return Result.MISS;
        amount = pre.amount;

        NkDamage.Source source = NkDamage.source(level, type != null ? type : NkDamage.of(school == null ? School.TAIJUTSU : school),
            direct != null ? direct : attacker, attacker, origin);
        source.jutsu = jutsu;
        source.school = school;
        source.weapon = weapon;
        source.unblockable = unblockable;
        source.quiet = style == Style.NONE || rehitTicks > 0 && rehitTicks < 16;
        source.guardDamage = guardDamage;

        float before = target.getHealth() + target.getAbsorptionAmount();
        boolean landed;
        if (damage > 0) {
            // 多部位の相手（竜など）は部位側に当てる
            boolean hurt = victim.hurt(source, amount);
            landed = hurt && source.guard == Guard.Result.NONE;
        } else {
            landed = !target.isInvulnerableTo(source) && Defense.apply(target, source, 0) >= 0 && !Guard.intercept(target, source, 0).stops();
            if (landed && attacker != null) target.setLastHurtByMob(attacker);
        }
        float dealt = Math.max(0, before - target.getHealth() - target.getAbsorptionAmount());
        boolean killed = target.isDeadOrDying();
        Result result = new Result(landed, dealt, killed, source.guard, shatter && landed);

        if (landed) {
            if (attacker != null) attacker.setLastHurtMob(target);
            if (combo) combos(level, target, element, wet, frozen, shatter, dealt);
            if (!killed) statuses(target, wet);
            int stop = hitstop >= 0 ? hitstop : switch (style) {
                case HEAVY -> 4;
                case SLASH -> 2;
                case LIGHT -> 1;
                case NONE -> 0;
            };
            if (stop > 0) HitStop.apply(level, stop, target);
            motion(level, target, origin, boss, stop);
            if (hitstun > 0) CombatState.hitstun(target, hitstun + stop);
            effects(level, target, origin, stop, shatter, dealt);
        }
        if (after != null) after.accept(target, result);
        NeoForge.EVENT_BUS.post(new HitEvent.Post(this, target, result));
        return result;
    }

    private Vec3 origin(LivingEntity target) {
        if (from != null) return from;
        if (direct != null && direct != attacker) return direct.position().subtract(direct.getDeltaMovement());
        return attacker != null ? attacker.position() : target.position();
    }

    private void statuses(LivingEntity target, boolean wet) {
        if (fire > 0 && !(combo && wet)) target.igniteForTicks(Math.max(target.getRemainingFireTicks(), fire));
        if (chill > 0) NkEffects.chill(target, chill, 140, attacker);
        if (statuses != null) {
            for (Status s : statuses) {
                boolean ok = NkEffects.apply(target, s.effect, s.ticks, s.amplifier, attacker);
                if (ok && s.effect == NkEffects.BOUND) CombatState.of(target).boundBy = school;
            }
        }
    }

    /** 属性の連携。設計書 §4 */
    private void combos(ServerLevel level, LivingEntity target, Element element, boolean wet, boolean frozen, boolean shatter, float dealt) {
        Vec3 c = Targets.center(target);
        if (shatter) {
            target.removeEffect(NkEffects.FROZEN);
            Fx.on(target, "core/shatter").pos(c).dir(attacker == null ? new Vec3(0, 1, 0) : c.subtract(attacker.position()).normalize())
                .scale(Math.max(target.getBbWidth(), target.getBbHeight() * 0.6F)).send();
        }
        switch (element) {
            case FIRE -> {
                if (frozen) {
                    target.removeEffect(NkEffects.FROZEN);
                    NkEffects.apply(target, NkEffects.WET, 60, attacker);
                } else if (wet && target.hasEffect(NkEffects.WET)) {
                    target.removeEffect(NkEffects.WET);
                    Fx.on(target, "core/steam").pos(c).scale(target.getBbWidth()).send();
                }
                if (target.hasEffect(NkEffects.BOUND) && CombatState.of(target).boundBy == School.MOKUTON) {
                    target.removeEffect(NkEffects.BOUND);
                    target.igniteForTicks(100);
                }
            }
            case WATER -> {
                if (school == School.SUITON) NkEffects.apply(target, NkEffects.WET, 120, attacker);
                if (target.isOnFire()) target.clearFire();
            }
            case WIND -> {
                if (target.isOnFire()) target.igniteForTicks(Math.min(200, target.getRemainingFireTicks() + 40));
            }
            case LIGHTNING -> {
                if (wet && dealt > 0) conduct(level, target, dealt);
            }
            case EARTH -> {
                // 濡れた体に砂が貼りついて固まる
                if (school == School.SATON && target.hasEffect(NkEffects.WET) && CombatState.rehit(target, "mudset", 100)) {
                    target.removeEffect(NkEffects.WET);
                    NkEffects.apply(target, NkEffects.BOUND, 30, attacker);
                }
            }
            case NONE -> { }
        }
    }

    /** 濡れた相手を伝って周囲の濡れた敵へ走る */
    private void conduct(ServerLevel level, LivingEntity first, float dealt) {
        Vec3 c = Targets.center(first);
        int n = 0;
        for (LivingEntity t : Targets.sphere(attacker, level, c, 5)) {
            if (t == first || !NkEffects.isWet(t) || !CombatState.rehit(t, "conduct", 10)) continue;
            Fx.at(level, "core/conduct", c).target(t).color(School.RAITON.main).params(dealt).send();
            Hit h = new Hit(attacker);
            h.jutsu = jutsu;
            h.school = School.RAITON;
            h.combo = false;
            h.damage = Math.max(1F, dealt * 0.5F / Math.max(0.01F, CombatConfig.damage()));
            h.from = c;
            h.statuses = statuses;
            h.apply(t);
            if (++n >= 4) break;
        }
    }

    // ------------------------------------------------------------ 動き

    private void motion(ServerLevel level, LivingEntity target, Vec3 origin, boolean boss, int stop) {
        if (knockback == 0 && launch == 0 && push == null && pullTo == null) return;
        double resist = target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
        double yield = Math.max(0, 1 - resist) * (boss ? 0.25 : 1);
        Vec3 v = target.getDeltaMovement();
        double x = v.x * 0.3, y = v.y, z = v.z * 0.3;
        if (knockback != 0) {
            Vec3 d = direction != null ? direction : target.position().subtract(origin);
            d = new Vec3(d.x, 0, d.z);
            if (d.lengthSqr() < 1.0E-4) d = attacker != null ? new Vec3(attacker.getLookAngle().x, 0, attacker.getLookAngle().z) : new Vec3(0, 0, 1);
            d = d.normalize();
            // 他MODの防具などが介入できるよう、バニラと同じ通知を通す（向きは「来た方向」）
            var ev = CommonHooks.onLivingKnockBack(target, (float) knockback, -d.x, -d.z);
            if (ev.isCanceled()) yield = 0;
            double k = ev.getStrength() * yield;
            Vec3 e = new Vec3(-ev.getRatioX(), 0, -ev.getRatioZ()).normalize();
            x += e.x * k;
            z += e.z * k;
            if (target.onGround() && launch == 0) y = Math.max(y, Math.min(0.4, 0.12 + k * 0.22));
        }
        if (launch != 0) y = Math.max(y * 0.2, 0) + launch * (0.35 + 0.65 * yield) * (boss ? 0.4 : 1);
        if (push != null) {
            x += push.x * yield;
            y += push.y * yield;
            z += push.z * yield;
        }
        if (pullTo != null) {
            Vec3 d = pullTo.subtract(target.position());
            double len = d.length();
            if (len > 0.3) {
                double k = Math.min(pull, len * 0.5) * yield / len;
                x += d.x * k;
                y += Mth.clamp(d.y * k, -0.3, 0.6);
                z += d.z * k;
            }
        }
        HitStop.launch(level, target, new Vec3(x, y, z), stop);
        dev.kiso.ninkai.combat.effect.Knockdown.launched(level, target, new Vec3(x, y, z), stop);
    }

    // ------------------------------------------------------------ 演出

    private void effects(ServerLevel level, LivingEntity target, Vec3 origin, int stop, boolean shatter, float dealt) {
        Vec3 c = contact(target, origin);
        if (sound != null) NkSounds.play(level, c, sound, 1F, 1F, 0.06F);
        if (style == Style.NONE || plain) return;
        // 多段の術で光が重なって白く潰れないよう、1体につき2tickに1回まで
        long now = level.getGameTime();
        CombatState s = CombatState.of(target);
        if (style == Style.LIGHT && now - s.lastHitFx < 2) return;
        s.lastHitFx = now;
        Vec3 normal = direction != null && style == Style.SLASH ? direction.normalize() : c.subtract(origin);
        normal = normal.lengthSqr() < 1.0E-4 ? new Vec3(0, 1, 0) : normal.normalize();
        String id = switch (style) {
            case HEAVY -> "core/hit_heavy";
            case SLASH -> "core/hit_slash";
            default -> "core/hit_light";
        };
        Fx.at(level, id, c).dir(normal).target(target).color(color != -1 ? color : school == null ? School.TAIJUTSU.bright : school.main)
            .scale(Mth.clamp(target.getBbHeight() * 0.55F, 0.6F, 3F)).params(Mth.clamp(dealt / 12F, 0.1F, 2F), stop, shatter ? 1 : 0, flare).send();
    }

    /** 相手の体の表面で、攻撃の来た側に最も近い点 */
    public static Vec3 contact(LivingEntity target, Vec3 origin) {
        AABB bb = target.getBoundingBox();
        double y = Mth.clamp(origin.y + 1.1, bb.minY + bb.getYsize() * 0.35, bb.minY + bb.getYsize() * 0.85);
        double cx = (bb.minX + bb.maxX) * 0.5, cz = (bb.minZ + bb.maxZ) * 0.5;
        double dx = origin.x - cx, dz = origin.z - cz;
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len < 0.05) return new Vec3(cx, y, cz);
        double r = Math.min(len, bb.getXsize() * 0.5);
        return new Vec3(cx + dx / len * r, y, cz + dz / len * r);
    }
}
