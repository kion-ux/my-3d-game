package dev.kiso.ninkai.jutsu;

import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.core.CoreConfig;
import dev.kiso.ninkai.core.CoreRules;
import dev.kiso.ninkai.core.NkAttachments;
import dev.kiso.ninkai.core.event.JutsuCastEvent;
import dev.kiso.ninkai.core.event.JutsuStatsEvent;
import dev.kiso.ninkai.net.CastStatePayload;
import dev.kiso.ninkai.net.CoreNet;
import dev.kiso.ninkai.net.FollowUpPayload;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.ninja.NinjaVitals;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 詠唱の進行役（サーバー側）。プレイヤー・NPC・ボス・分身のどれでも同じように術を使える。
 *
 * <pre>{@code
 * CastManager.begin(mob, KatonPack.HIBANA.get());          // NPC: 印 → 発動まで自動
 * CastManager.isBusy(mob); CastManager.cancel(mob);
 * CastManager.toggleOff(player, jutsu); CastManager.exitMode(player);
 * }</pre>
 * 段階: SIGNS → (INSTANT/TOGGLE/MODE: RELEASE) / (CHARGE → RELEASE) / (CHANNEL)。
 * 術のコールバックが例外を投げても、ログを残して必ず元の状態へ戻す。
 */
public final class CastManager {
    static final int PACKET_BURST = 60;
    private static final int PACKET_REFILL = 3;
    /** 最大まで溜めたまま構えていられる時間 */
    private static final int CHARGE_HOLD = 200;
    /** 印の途中でボタンを離していても、持続の術は最低これだけ出る */
    public static final int MIN_CHANNEL = 8;
    /** 手動結印で次の印を待つ上限 */
    private static final int MANUAL_TIMEOUT = 200;
    static final int MAX_MANUAL_SIGNS = 12;
    /** 追撃の受付終了後、通信の遅れのぶんだけ待つ */
    private static final int FOLLOW_GRACE = 6;

    private CastManager() {}

    static CastSession session(LivingEntity who) {
        return who.getData(NkAttachments.SESSION);
    }

    @Nullable
    private static CastSession existing(LivingEntity who) {
        return who.getExistingData(NkAttachments.SESSION).orElse(null);
    }

    // ------------------------------------------------------------ 公開API

    /** 術を始める。始まらなければ false（理由はプレイヤーなら画面に出る） */
    public static boolean begin(LivingEntity caster, Jutsu jutsu) {
        return begin(caster, jutsu, CastOptions.npc());
    }

    public static boolean begin(LivingEntity caster, Jutsu jutsu, CastOptions options) {
        CastFail fail = tryBegin(caster, jutsu, options);
        if (fail != null && caster instanceof ServerPlayer p) CoreNet.toPlayer(p, fail);
        return fail == null;
    }

    /** 印・溜め・持続の最中か（この間は次の術を始められない） */
    public static boolean isBusy(LivingEntity who) {
        return CastState.of(who).busy();
    }

    /** 術のクールダウンの残りtick（NPC も個体ごとに持つ） */
    public static int cooldownLeft(LivingEntity who, Jutsu j) {
        long now = who.level().getGameTime();
        if (who instanceof Player p) return NinjaData.of(p).cooldownLeft(j.id(), now);
        CastSession s = existing(who);
        Long until = s == null ? null : s.cooldowns.get(j);
        return until == null || until <= now ? 0 : (int) (until - now);
    }

    /** 自分の意思での中断。印と溜めは消費なし、持続は正常終了 */
    public static void cancel(LivingEntity who) {
        CastSession s = existing(who);
        CastState st = CastState.of(who);
        if (s == null || !st.busy()) return;
        if (st.phase == CastState.Phase.CHANNEL) endChannel(who, st, s, false);
        else stop(who, st, s, false);
    }

    /** 攻撃や状態異常で印・溜め・持続を崩す。{@link JutsuCastEvent.Interrupt} が取り消されたら何もせず false */
    public static boolean interrupt(LivingEntity who) {
        CastSession s = existing(who);
        CastState st = CastState.of(who);
        if (s == null || !st.busy()) return false;
        if (s.run != null && NeoForge.EVENT_BUS.post(new JutsuCastEvent.Interrupt(who, s.run)).isCanceled()) return false;
        Jutsu j = st.jutsu;
        if (st.phase == CastState.Phase.CHANNEL) endChannel(who, st, s, true);
        else stop(who, st, s, true);
        fail(who, CastFail.of(CastFail.Reason.INTERRUPTED, j));
        return true;
    }

    /** 発動キーを離した（CHARGE を放つ / CHANNEL を終える）。印の途中なら、終わり次第すぐ放つ */
    public static void release(LivingEntity who) {
        CastSession s = existing(who);
        if (s == null) return;
        s.held = false;
        CastState st = CastState.of(who);
        if (st.phase == CastState.Phase.CHARGE) fire(who, st, s);
        else if (st.phase == CastState.Phase.CHANNEL && st.ticks >= MIN_CHANNEL) endChannel(who, st, s, false);
    }

    /** 切替の術を解除する。オンでなければ何もしない */
    public static void toggleOff(LivingEntity who, Jutsu j) {
        CastSession s = existing(who);
        if (s != null) toggleOff(who, s, j, false);
    }

    public static void allTogglesOff(LivingEntity who) {
        CastSession s = existing(who);
        if (s != null) for (Jutsu j : List.copyOf(s.toggles.keySet())) toggleOff(who, s, j, false);
    }

    public static boolean isToggled(LivingEntity who, Jutsu j) {
        return NinjaStatus.of(who).toggled(j.id());
    }

    /** 術装モードを解除する */
    public static void exitMode(ServerPlayer p) {
        CastSession s = existing(p);
        if (s != null) exitMode(p, s, false);
    }

    /** 術装モード中の文脈（威力・{@link JutsuContext#data} など）。モード中でなければ null */
    @Nullable
    public static JutsuContext modeContext(ServerPlayer p) {
        CastSession s = existing(p);
        return s == null || s.modeRun == null ? null : context(p, s.modeRun);
    }

    /** 術装モードの残弾を変える（0..最大に丸め、HUD へ同期） */
    public static void setAmmo(ServerPlayer p, int ammo) {
        CastSession s = existing(p);
        if (s == null || s.mode == null) return;
        NinjaStatus st = NinjaStatus.of(p);
        int v = Mth.clamp(ammo, 0, s.mode.maxAmmo());
        if (st.modeAmmo != v) {
            st.modeAmmo = v;
            NinjaLogic.syncStatus(p);
        }
    }

    /** 残弾があれば1つ使って true */
    public static boolean useAmmo(ServerPlayer p) {
        int n = NinjaStatus.of(p).modeAmmo;
        if (n <= 0) return false;
        setAmmo(p, n - 1);
        return true;
    }

    /** 追撃を出す。受付中のものがあれば最後に開いたものを使って true */
    public static boolean followUp(LivingEntity who) {
        CastSession s = existing(who);
        if (s == null || !who.isAlive() || CastRules.stunned(who)) return false;
        for (int i = s.follows.size() - 1; i >= 0; i--) {
            CastSession.Follow f = s.follows.get(i);
            // 受付開始の直前に届いた入力も拾う（遅延の補正）
            if (f.delay > 2) continue;
            s.follows.remove(i);
            guard(who, f.run, "followUp", ctx -> f.def.action().run(ctx));
            return true;
        }
        return false;
    }

    /** 追撃の受付を閉じる（標的がいなくなった時など） */
    public static void closeFollowUp(LivingEntity who, Jutsu j) {
        CastSession s = existing(who);
        if (s != null && s.follows.removeIf(f -> f.run.jutsu == j) && who instanceof ServerPlayer p) {
            CoreNet.toPlayer(p, new FollowUpPayload(j.id(), "", 0, 0));
        }
    }

    static void openFollowUp(LivingEntity who, CastRun run, int delay, int window) {
        Jutsu.FollowUp def = run.jutsu.followUp();
        if (def == null || !who.isAlive()) return;
        CastSession s = session(who);
        s.follows.removeIf(f -> f.run.jutsu == run.jutsu);
        s.follows.add(new CastSession.Follow(run, def, delay, window));
        if (who instanceof ServerPlayer p) CoreNet.toPlayer(p, new FollowUpPayload(run.jutsu.id(), def.langKey(), delay, window));
    }

    // ------------------------------------------------------------ 開始

    /** 術を始める。成功なら null、失敗なら理由 */
    @Nullable
    public static CastFail tryBegin(LivingEntity who, Jutsu j, CastOptions o) {
        if (!(who.level() instanceof ServerLevel) || !who.isAlive() || who.isSpectator()) return CastFail.condition(j, null);
        CastSession s = session(who);
        CastState st = CastState.of(who);
        // もう一度使うと解除（印も消費も要らない）
        if (s.toggles.containsKey(j)) {
            toggleOff(who, s, j, false);
            return null;
        }
        if (s.mode != null && s.modeRun != null && s.modeRun.jutsu == j && who instanceof ServerPlayer p) {
            exitMode(p, s, false);
            return null;
        }
        if (st.busy()) return CastFail.of(CastFail.Reason.BUSY, j);
        if (j.castType() == CastType.MODE && (!(who instanceof ServerPlayer) || JutsuModes.of(j) == null)) return CastFail.condition(j, null);
        if (!(who instanceof Player) && !o.free && !CoreConfig.NPC_CASTING.get()) return CastFail.condition(j, null);
        CastFail fail = o.free ? CastRules.checkBody(who, j) : who instanceof Player p ? CastRules.check(p, j, o.manual) : CastRules.checkBody(who, j);
        if (fail == null && !(who instanceof Player) && !o.free && cooldownLeft(who, j) > 0) fail = CastFail.cooldown(j, cooldownLeft(who, j));
        if (fail != null) return fail;

        JutsuStatsEvent stats = JutsuMath.compute(who, j, o.manual);
        CastRun run = new CastRun(j, stats.power * o.power, o.manual, JutsuMath.mastery(who, j));
        JutsuCastEvent.Pre pre = NeoForge.EVENT_BUS.post(new JutsuCastEvent.Pre(who, run));
        if (pre.isCanceled()) return pre.reason() != null ? pre.reason() : CastFail.condition(j, null);
        if (!canCast(who, run)) return run.failure != null ? run.failure : CastFail.condition(j, null);

        s.run = run;
        s.options = o;
        s.held = true;
        st.serial = o.serial >= 0 ? o.serial : st.serial + 1;
        st.jutsu = j;
        st.manual = o.manual;
        st.ticksPerSign = o.signTicks > 0F ? o.signTicks : stats.ticksPerSign;
        st.signs = o.instant ? List.of() : j.signs();
        st.enter(CastState.Phase.SIGNS);
        if (o.manual) {
            // 印はもう結び終えている。人の手で可能な速さ（1印2.2tick）より早く着いた分だけ待つ
            int elapsed = (int) (who.level().getGameTime() - s.manualStart) + o.headStart;
            s.signTicks = Math.max(0, Mth.ceil(j.signs().size() * JutsuMath.MIN_SIGN_TICKS) - elapsed);
        } else {
            s.signTicks = st.signTicksTotal();
            // クライアントは押した瞬間から印を結び始めている。往復の遅延ぶん先に進めて、発動の瞬間を手元の動きに合わせる
            st.ticks = Math.min(o.headStart, s.signTicks / 2);
        }
        if (s.signTicks <= 0) afterSigns(who, st, s);
        else broadcast(who);
        return null;
    }

    private static boolean canCast(LivingEntity who, CastRun run) {
        try {
            return run.jutsu.canCast(context(who, run));
        } catch (Exception e) {
            Ninkai.LOG.error("術 {} の canCast で例外", run.jutsu.id(), e);
            return false;
        }
    }

    private static void afterSigns(LivingEntity who, CastState st, CastSession s) {
        CastRun run = s.run;
        CastOptions o = s.options;
        Jutsu j = run.jutsu;
        switch (j.castType()) {
            case CHARGE -> {
                if (!s.held) {
                    fire(who, st, s);
                    return;
                }
                boolean waits = o.fromInput && !o.manual;
                s.autoRelease = waits ? j.maxChargeTicks() + CHARGE_HOLD : Math.round(j.maxChargeTicks() * (o.manual ? 1F : Mth.clamp(o.charge, 0F, 1F)));
                if (s.autoRelease <= 0) {
                    fire(who, st, s);
                    return;
                }
                st.enter(CastState.Phase.CHARGE);
                broadcast(who);
            }
            case CHANNEL -> {
                if (!pay(who, st, s)) return;
                s.channelEnd = o.channelTicks > 0 ? Math.min(o.channelTicks, j.maxChannelTicks()) : j.maxChannelTicks();
                st.enter(CastState.Phase.CHANNEL);
                broadcast(who);
                run.ticks = 0;
                guard(who, run, "channelStart", j::channelStart);
                succeeded(who, run);
            }
            default -> fire(who, st, s);
        }
    }

    /** 発動。チャクラはここで支払う */
    private static void fire(LivingEntity who, CastState st, CastSession s) {
        CastRun run = s.run;
        Jutsu j = run.jutsu;
        run.charge = j.castType() == CastType.CHARGE ? st.charge() : 1F;
        if (!pay(who, st, s)) return;
        s.run = null;
        st.enter(CastState.Phase.RELEASE);
        broadcast(who);
        switch (j.castType()) {
            case TOGGLE -> {
                s.toggles.put(j, run);
                NinjaStatus.of(who).toggles.add(j.id());
                NinjaLogic.syncStatus(who);
                guard(who, run, "toggleOn", j::toggleOn);
                if (run.fizzled) {
                    s.toggles.remove(j, run);
                    NinjaStatus.of(who).toggles.remove(j.id());
                    refund(who, run);
                    return;
                }
            }
            case MODE -> enterMode((ServerPlayer) who, s, run);
            default -> {
                guard(who, run, "execute", j::execute);
                if (run.fizzled) {
                    refund(who, run);
                    return;
                }
                startCooldown(who, run);
            }
        }
        succeeded(who, run);
        Jutsu.FollowUp f = j.followUp();
        if (f != null && s.follows.stream().noneMatch(x -> x.run == run)) openFollowUp(who, run, f.delayTicks(), f.windowTicks());
    }

    private static void succeeded(LivingEntity who, CastRun run) {
        boolean first = who instanceof ServerPlayer p && NinjaLogic.onCast(p, run);
        NeoForge.EVENT_BUS.post(new JutsuCastEvent.Post(who, run, first));
    }

    private static boolean pay(LivingEntity who, CastState st, CastSession s) {
        if (s.options.free || !(who instanceof Player p)) return true;
        CastRun run = s.run;
        float cost = JutsuMath.compute(who, run.jutsu, run.manual).cost;
        CastFail f = CastRules.checkChakra(p, run.jutsu, cost);
        if (f != null) {
            stop(who, st, s, true);
            fail(who, f);
            return false;
        }
        run.paid = Math.min(cost, NinjaData.of(p).chakra);
        NinjaLogic.spendChakra(who, run.paid);
        return true;
    }

    /** 不発: 払い戻して理由を伝える（ctx.fizzle） */
    private static void refund(LivingEntity who, CastRun run) {
        if (who instanceof ServerPlayer p && run.paid > 0F) NinjaLogic.addChakra(p, run.paid);
        fail(who, run.failure != null ? run.failure : CastFail.condition(run.jutsu, null));
    }

    private static void startCooldown(LivingEntity who, CastRun run) {
        int ticks = run.cooldown > 0 ? run.cooldown : Math.round(JutsuMath.compute(who, run.jutsu, run.manual).cooldown);
        if (who instanceof ServerPlayer p) {
            if (!(p.isCreative() && CoreRules.server().creativeNoCooldown())) NinjaLogic.setCooldown(p, run.jutsu.id(), ticks);
        } else {
            session(who).cooldowns.put(run.jutsu, who.level().getGameTime() + ticks);
        }
    }

    // ------------------------------------------------------------ 毎tick

    /** エンティティのtickの直後に呼ばれる */
    public static void tick(LivingEntity who, CastState st) {
        CastSession s = existing(who);
        if (s == null) {
            st.tick();
            return;
        }
        s.budget = Math.min(PACKET_BURST, s.budget + PACKET_REFILL);
        if (s.idle() && !st.active()) return;
        if (!who.isAlive() || who.isSpectator()) {
            cleanup(who, true);
            return;
        }
        if (s.run != null && who instanceof Mob m && m.getTarget() != null) m.getLookControl().setLookAt(m.getTarget(), 40F, 40F);
        if (st.busy() && CastRules.stunned(who)) interrupt(who);
        st.tick();
        switch (st.phase) {
            case SIGNS -> {
                if (s.run == null) {
                    if (st.ticks > MANUAL_TIMEOUT) stop(who, st, s, false);
                } else if (st.ticks >= s.signTicks) {
                    afterSigns(who, st, s);
                }
            }
            case CHARGE -> {
                if (!s.held || st.ticks >= s.autoRelease) fire(who, st, s);
            }
            case CHANNEL -> tickChannel(who, st, s);
            default -> { }
        }
        if (!s.toggles.isEmpty()) tickToggles(who, s);
        if (s.mode != null && who instanceof ServerPlayer p) tickMode(p, s);
        if (!s.follows.isEmpty()) tickFollows(who, s);
    }

    private static void tickChannel(LivingEntity who, CastState st, CastSession s) {
        CastRun run = s.run;
        if (!upkeep(who, run, s.options.free)) {
            endChannel(who, st, s, false);
            fail(who, CastFail.of(CastFail.Reason.DRAINED, run.jutsu));
            return;
        }
        run.ticks = st.ticks;
        guard(who, run, "channelTick", run.jutsu::channelTick);
        // 術の中で自分から終わった/死んだ場合は、ここで段階が変わっている
        if (st.phase != CastState.Phase.CHANNEL || s.run != run) return;
        if (st.ticks >= s.channelEnd || !s.held && st.ticks >= MIN_CHANNEL) endChannel(who, st, s, false);
    }

    private static void tickToggles(LivingEntity who, CastSession s) {
        for (Map.Entry<Jutsu, CastRun> e : new ArrayList<>(s.toggles.entrySet())) {
            CastRun run = e.getValue();
            if (s.toggles.get(e.getKey()) != run) continue;
            if (!upkeep(who, run, false)) {
                toggleOff(who, s, e.getKey(), false);
                fail(who, CastFail.of(CastFail.Reason.DRAINED, e.getKey()));
                continue;
            }
            run.ticks++;
            guard(who, run, "toggleTick", e.getKey()::toggleTick);
        }
    }

    private static void tickMode(ServerPlayer p, CastSession s) {
        CastRun run = s.modeRun;
        if (!upkeep(p, run, false)) {
            exitMode(p, s, false);
            fail(p, CastFail.of(CastFail.Reason.DRAINED, run.jutsu));
            return;
        }
        run.ticks++;
        JutsuMode mode = s.mode;
        guardMode(p, s, "tick", () -> mode.tick(p, NinjaStatus.of(p).modeSlot, run.ticks));
    }

    private static void tickFollows(LivingEntity who, CastSession s) {
        boolean auto = !(who instanceof Player);
        for (CastSession.Follow f : List.copyOf(s.follows)) {
            if (f.delay > 0) f.delay--;
            else if (--f.window < -FOLLOW_GRACE) s.follows.remove(f);
            else if (auto && s.options.followUp && !CastState.of(who).busy() && who.getRandom().nextInt(6) == 0) followUp(who);
        }
    }

    private static boolean upkeep(LivingEntity who, CastRun run, boolean free) {
        if (free || !(who instanceof ServerPlayer p) || p.isCreative()) return true;
        return NinjaLogic.drain(p, JutsuMath.upkeepPerTick(who, run.jutsu));
    }

    // ------------------------------------------------------------ 終了

    private static void stop(LivingEntity who, CastState st, CastSession s, boolean broken) {
        s.run = null;
        s.manualSigns.clear();
        st.clear();
        broadcast(who, broken);
    }

    private static void endChannel(LivingEntity who, CastState st, CastSession s, boolean aborted) {
        CastRun run = s.run;
        s.run = null;
        st.clear();
        broadcast(who, aborted);
        if (run == null) return;
        run.aborted = aborted;
        guard(who, run, "channelEnd", run.jutsu::channelEnd);
        startCooldown(who, run);
        Jutsu.FollowUp f = run.jutsu.followUp();
        if (f != null && !aborted && s.follows.stream().noneMatch(x -> x.run == run)) openFollowUp(who, run, f.delayTicks(), f.windowTicks());
    }

    private static void toggleOff(LivingEntity who, CastSession s, Jutsu j, boolean aborted) {
        CastRun run = s.toggles.remove(j);
        if (run == null) return;
        NinjaStatus.of(who).toggles.remove(j.id());
        NinjaLogic.syncStatus(who);
        run.aborted = aborted;
        guard(who, run, "toggleOff", j::toggleOff);
        startCooldown(who, run);
    }

    private static void enterMode(ServerPlayer p, CastSession s, CastRun run) {
        if (s.mode != null) exitMode(p, s, false);
        JutsuMode mode = JutsuModes.of(run.jutsu);
        s.mode = mode;
        s.modeRun = run;
        NinjaStatus st = NinjaStatus.of(p);
        st.mode = mode.id();
        st.modeSlot = 0;
        st.modeAmmo = mode.maxAmmo();
        NinjaLogic.syncStatus(p);
        guard(p, run, "execute", run.jutsu::execute);
        if (s.modeRun == run && s.mode != null) guardMode(p, s, "enter", () -> mode.enter(p, context(p, run)));
    }

    private static void exitMode(ServerPlayer p, CastSession s, boolean aborted) {
        JutsuMode mode = s.mode;
        CastRun run = s.modeRun;
        if (mode == null) return;
        run.aborted = aborted;
        // exit の中から modeContext を使えるよう、後片付けは呼んだあと。二重に呼ばれないよう mode だけ先に外す
        s.mode = null;
        guard(p, run, "exit", ctx -> mode.exit(p));
        if (s.modeRun == run) s.modeRun = null;
        NinjaStatus st = NinjaStatus.of(p);
        st.mode = null;
        st.modeSlot = 0;
        st.modeAmmo = 0;
        NinjaLogic.syncStatus(p);
        startCooldown(p, run);
    }

    /**
     * 死亡・退出・次元移動・消滅の後片付け。何度呼んでもよい。
     *
     * @param tell 周囲へ状態を配るか（消えるエンティティなら不要）
     */
    public static void cleanup(LivingEntity who, boolean tell) {
        CastSession s = existing(who);
        if (s == null) return;
        CastState st = CastState.of(who);
        if (st.phase == CastState.Phase.CHANNEL) {
            endChannel(who, st, s, true);
        } else if (st.active()) {
            s.run = null;
            st.clear();
            if (tell) broadcast(who);
        }
        s.manualSigns.clear();
        for (Jutsu j : List.copyOf(s.toggles.keySet())) toggleOff(who, s, j, true);
        if (who instanceof ServerPlayer p) exitMode(p, s, true);
        s.follows.clear();
    }

    // ------------------------------------------------------------ 入力（検証済みの経路だけがここへ来る）

    /** 受信してよいか。1tickに3回復・最大60。超えた分は黙って捨てる */
    public static boolean allowPacket(ServerPlayer p) {
        CastSession s = session(p);
        if (s.budget <= 0) return false;
        s.budget--;
        return true;
    }

    public static void inputStart(ServerPlayer p, ResourceLocation id, int serial) {
        Jutsu j = NkJutsu.REGISTRY.get(id);
        if (j == null) return;
        CastFail fail = tryBegin(p, j, CastOptions.input(serial & 0x7FFFFFFF, false, headStart(p)));
        if (fail != null) reject(p, serial, fail);
    }

    /** X: 詠唱 → 術装モード → 切替 の順に、動いているものを1段だけ止める */
    public static void inputCancel(ServerPlayer p) {
        CastSession s = session(p);
        if (CastState.of(p).busy()) cancel(p);
        else if (s.mode != null) exitMode(p, s, false);
        else allTogglesOff(p);
    }

    public static void manualBegin(ServerPlayer p, int serial) {
        CastState st = CastState.of(p);
        CastSession s = session(p);
        CastFail f = st.busy() ? CastFail.of(CastFail.Reason.BUSY, null) : p.isSpectator() || !p.isAlive() ? CastFail.condition(null, null) : CastRules.checkBody(p, null);
        // 封術中でも体術は使えるが、印そのものが結べないので手動結印はできない
        if (f != null) {
            reject(p, serial, f);
            return;
        }
        s.run = null;
        s.manualSigns.clear();
        s.manualStart = p.level().getGameTime();
        st.serial = serial & 0x7FFFFFFF;
        st.jutsu = null;
        st.manual = true;
        st.signs = List.of();
        st.enter(CastState.Phase.SIGNS);
        broadcast(p);
    }

    public static void manualSign(ServerPlayer p, HandSign sign) {
        CastState st = CastState.of(p);
        CastSession s = session(p);
        if (!weaving(st, s) || s.manualSigns.size() >= MAX_MANUAL_SIGNS) return;
        s.manualSigns.add(sign);
        st.signs = List.copyOf(s.manualSigns);
        st.ticks = 0;
        broadcast(p);
    }

    public static void manualEnd(ServerPlayer p, boolean cast) {
        CastState st = CastState.of(p);
        CastSession s = session(p);
        if (!weaving(st, s)) return;
        List<HandSign> signs = List.copyOf(s.manualSigns);
        int serial = st.serial;
        s.manualSigns.clear();
        if (!cast || signs.isEmpty()) {
            stop(p, st, s, false);
            return;
        }
        Jutsu j = SignIndex.find(NinjaData.of(p).learned.keySet(), signs);
        CastFail fail;
        if (j == null) {
            fail = CastFail.of(CastFail.Reason.NO_MATCH, null);
        } else {
            st.clear();
            fail = tryBegin(p, j, CastOptions.input(serial, true, headStart(p)));
        }
        if (fail != null) {
            stop(p, st, s, false);
            fail(p, fail);
        }
    }

    private static boolean weaving(CastState st, CastSession s) {
        return st.phase == CastState.Phase.SIGNS && st.manual && s.run == null;
    }

    public enum ModeButton { PRIMARY, SECONDARY, SPECIAL }

    public static void modeSlot(ServerPlayer p, int slot) {
        CastSession s = session(p);
        NinjaStatus st = NinjaStatus.of(p);
        if (s.mode == null || slot < 0 || slot >= s.mode.slots().size() || slot == st.modeSlot) return;
        int old = st.modeSlot;
        st.modeSlot = slot;
        NinjaLogic.syncStatus(p);
        JutsuMode mode = s.mode;
        guardMode(p, s, "slotChanged", () -> mode.slotChanged(p, old, slot));
    }

    public static void modeButton(ServerPlayer p, ModeButton button, boolean pressed) {
        CastSession s = session(p);
        if (s.mode == null || pressed && CastRules.stunned(p)) return;
        JutsuMode mode = s.mode;
        int slot = NinjaStatus.of(p).modeSlot;
        guardMode(p, s, button.name(), () -> {
            switch (button) {
                case PRIMARY -> mode.primary(p, slot, pressed);
                case SECONDARY -> mode.secondary(p, slot, pressed);
                case SPECIAL -> mode.special(p, slot, pressed);
            }
        });
    }

    /** 往復遅延(tick)。最大4（200ms）まで補正する */
    private static int headStart(ServerPlayer p) {
        return p.connection == null ? 0 : Mth.clamp(Math.round(p.connection.latency() / 50F), 0, 4);
    }

    /** クライアントが先に始めた予測を取り消させる */
    private static void reject(ServerPlayer p, int serial, CastFail fail) {
        CoreNet.toPlayer(p, new CastStatePayload(p.getId(), serial, CastState.Phase.NONE, null, List.of(), 5F, false, 0, false));
        fail(p, fail);
    }

    // ------------------------------------------------------------ 補助

    static JutsuContext context(LivingEntity who, CastRun run) {
        return new JutsuContext((ServerLevel) who.level(), who, run);
    }

    private static void fail(LivingEntity who, CastFail fail) {
        if (who instanceof ServerPlayer p) CoreNet.toPlayer(p, fail);
    }

    /** 術のコードを呼ぶ唯一の入口。例外はサーバーを落とさず、ログに術のIDを残す */
    private static void guard(LivingEntity who, CastRun run, String where, Consumer<JutsuContext> body) {
        if (!(who.level() instanceof ServerLevel)) return;
        try {
            body.accept(context(who, run));
        } catch (Exception e) {
            Ninkai.LOG.error("術 {} の {} で例外", run.jutsu.id(), where, e);
        }
    }

    private static void guardMode(ServerPlayer p, CastSession s, String where, Runnable body) {
        try {
            body.run();
        } catch (Exception e) {
            Ninkai.LOG.error("術装モード {} の {} で例外。モードを解除します", s.modeRun == null ? "?" : s.modeRun.jutsu.id(), where, e);
            exitMode(p, s, true);
        }
    }

    public static void broadcast(LivingEntity who) {
        broadcast(who, false);
    }

    private static void broadcast(LivingEntity who, boolean broken) {
        CoreNet.toTrackingAndSelf(who, CastStatePayload.of(who, broken));
    }

    /** 維持消費の合計（毎tick）。HUD やNPCの判断用 */
    public static float upkeepPerTick(Player p) {
        return NinjaVitals.upkeepPerTick(p);
    }
}
