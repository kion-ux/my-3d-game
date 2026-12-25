package dev.kiso.ninkai.client.core;

import dev.kiso.ninkai.client.camera.ShoulderCamera;
import dev.kiso.ninkai.jutsu.CastFail;
import dev.kiso.ninkai.jutsu.CastRules;
import dev.kiso.ninkai.jutsu.CastManager;
import dev.kiso.ninkai.jutsu.CastState;
import dev.kiso.ninkai.jutsu.CastType;
import dev.kiso.ninkai.jutsu.HandSign;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuMath;
import dev.kiso.ninkai.jutsu.JutsuMode;
import dev.kiso.ninkai.jutsu.JutsuModes;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.SignIndex;
import dev.kiso.ninkai.net.CastInputPayload;
import dev.kiso.ninkai.net.CastInputPayload.Action;
import dev.kiso.ninkai.net.CastStartPayload;
import dev.kiso.ninkai.net.CastStatePayload;
import dev.kiso.ninkai.net.StatusPayload;
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaStat;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.ninja.NinjaVitals;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 入力 → サーバーへの操作窓口（クライアント専用）。入力担当と HUD はこのメソッドだけを呼ぶ。
 *
 * <p>押した瞬間に本人の {@link CastState} を先に動かし（予測）、サーバーの返事が来たら番号(serial)で突き合わせる。
 * 一致していれば自分の経過tickを保ち、食い違えばサーバーに従う。だから遅延200msでも手はすぐ動き、巻き戻って見えることもない。
 */
public final class CastControl {
    /** 印の途中に押された次の術を覚えておく長さ */
    private static final int QUEUE_TICKS = 8;
    /** 予測を始めてから、これだけ返事が無ければ諦めて戻す */
    private static final int ACK_TIMEOUT = 60;

    private static final int MAX_SIGNS = 12;

    private static int serial;
    /** 発動キーを押しているか（最後の press 以降に release が来ていない） */
    private static boolean held;
    /** 持続の術でキーを離した。最短の長さに達したら、サーバーの返事を待たずに体を戻す */
    private static boolean letGo;
    /** 予測で始めて、まだサーバーの返事が無い */
    private static boolean predicted;
    private static int predictedTicks;
    @Nullable private static ResourceLocation queued;
    private static int queuedFor;
    private static boolean queuedRelease;
    /** 送ったばかりのスロット選択。古い同期で一瞬戻されるのを防ぐ */
    private static int pendingSlot = -1;
    private static int pendingSlotFor;

    private CastControl() {}

    @Nullable
    private static LocalPlayer player() {
        LocalPlayer p = Minecraft.getInstance().player;
        return p == null || Minecraft.getInstance().getConnection() == null ? null : p;
    }

    private static void send(Action action, int arg) {
        PacketDistributor.sendToServer(new CastInputPayload(action, arg));
    }

    // ------------------------------------------------------------ 忍モード

    public static void setNinjaMode(boolean on) {
        LocalPlayer p = player();
        if (p == null) return;
        NinjaStatus.of(p).ninjaMode = on;
        send(Action.NINJA_MODE, on ? 1 : 0);
    }

    // ------------------------------------------------------------ 詠唱

    /** 発動キー押下: 術の詠唱を始める（印は自動で結ばれる） */
    public static void press(ResourceLocation jutsu) {
        LocalPlayer p = player();
        Jutsu j = NkJutsu.REGISTRY.get(jutsu);
        if (p == null || j == null || !p.isAlive() || p.isSpectator()) return;
        held = true;
        CastState st = CastState.of(p);
        if (st.busy()) {
            // 手動で結んだ溜め・持続の術は、発動キーを「押して離す」ことで好きな時に放てる
            if (st.manual && st.phase != CastState.Phase.SIGNS) return;
            queued = jutsu;
            queuedFor = QUEUE_TICKS;
            queuedRelease = false;
            return;
        }
        NinjaStatus status = NinjaStatus.of(p);
        JutsuMode mode = JutsuModes.byId(status.mode);
        boolean turnOff = status.toggled(jutsu) || mode != null && mode == JutsuModes.of(j);
        if (turnOff) {
            PacketDistributor.sendToServer(new CastStartPayload(jutsu, serial));
            return;
        }
        CastFail fail = CastRules.check(p, j, false);
        if (fail != null) {
            CastFeedback.fail(fail);
            return;
        }
        serial = Math.max(serial, st.serial) + 1;
        st.serial = serial;
        st.jutsu = j;
        st.manual = false;
        st.signs = j.signs();
        st.ticksPerSign = JutsuMath.compute(p, j, false).ticksPerSign;
        st.phase = CastState.Phase.SIGNS;
        st.ticks = 0;
        predicted = true;
        predictedTicks = 0;
        letGo = false;
        PacketDistributor.sendToServer(new CastStartPayload(jutsu, serial));
        if (j.signs().isEmpty()) endSigns(st);
        watch(p, st, false);
    }

    /** 発動キーを離した（CHARGE の発射 / CHANNEL の終了） */
    public static void release() {
        LocalPlayer p = player();
        if (p == null || !held) return;
        held = false;
        if (queued != null) {
            queuedRelease = true;
            return;
        }
        CastState st = CastState.of(p);
        if (!st.busy()) return;
        send(Action.RELEASE, 0);
        if (st.phase == CastState.Phase.CHARGE) {
            st.phase = CastState.Phase.RELEASE;
            st.ticks = 0;
        }
        letGo = st.jutsu != null && st.jutsu.castType() == CastType.CHANNEL;
        endLetGo(st);
        watch(p, st, false);
    }

    private static void endLetGo(CastState st) {
        if (!st.busy()) letGo = false;
        if (!letGo || st.phase != CastState.Phase.CHANNEL || st.ticks < CastManager.MIN_CHANNEL) return;
        st.clear();
        letGo = false;
    }

    /** 詠唱・持続・術装モードの中断 */
    public static void cancel() {
        LocalPlayer p = player();
        if (p == null) return;
        queued = null;
        send(Action.CANCEL, 0);
        CastState st = CastState.of(p);
        if (st.busy()) {
            st.clear();
            predicted = false;
            watch(p, st, false);
        }
    }

    // ------------------------------------------------------------ 手動結印

    /** 手動結印: 開始 → 1つずつ結ぶ → 終了（cast=true なら一致した術を発動） */
    public static void manualBegin() {
        LocalPlayer p = player();
        if (p == null || !p.isAlive() || p.isSpectator()) return;
        CastState st = CastState.of(p);
        if (st.busy()) return;
        CastFail body = CastRules.checkBody(p, null);
        if (body != null) {
            CastFeedback.fail(body);
            return;
        }
        queued = null;
        serial = Math.max(serial, st.serial) + 1;
        st.serial = serial;
        st.jutsu = null;
        st.manual = true;
        st.signs = new ArrayList<>();
        st.phase = CastState.Phase.SIGNS;
        st.ticks = 0;
        predicted = true;
        predictedTicks = 0;
        send(Action.MANUAL_BEGIN, serial);
        watch(p, st, false);
    }

    public static void manualSign(HandSign sign) {
        LocalPlayer p = player();
        if (p == null || !manualActive() || CastState.of(p).signs.size() >= MAX_SIGNS) return;
        CastState st = CastState.of(p);
        List<HandSign> next = new ArrayList<>(st.signs);
        next.add(sign);
        st.signs = next;
        st.ticks = 0;
        send(Action.MANUAL_SIGN, sign.ordinal());
        watch(p, st, false);
    }

    public static void manualEnd(boolean cast) {
        LocalPlayer p = player();
        if (p == null || !manualActive()) return;
        CastState st = CastState.of(p);
        CastFail fail = null;
        boolean go = cast && !st.signs.isEmpty();
        if (go) {
            Jutsu j = SignIndex.find(NinjaData.of(p).learned.keySet(), st.signs);
            fail = j == null ? CastFail.of(CastFail.Reason.NO_MATCH, null) : CastRules.check(p, j, true);
            if (fail == null) st.jutsu = j;
        }
        if (fail != null) CastFeedback.fail(fail);
        go &= fail == null;
        send(Action.MANUAL_END, go ? 1 : 0);
        predicted = go;
        predictedTicks = 0;
        if (!go) st.clear();
        watch(p, st, false);
    }

    /** 手動結印の入力中か（術が決まって発動を待つ間は false） */
    public static boolean manualActive() {
        LocalPlayer p = player();
        if (p == null) return false;
        CastState st = CastState.of(p);
        return st.phase == CastState.Phase.SIGNS && st.manual && st.jutsu == null;
    }

    /** 手動結印のいまの列から続く、習得済みの術（候補の表示用。短い順） */
    public static List<Jutsu> manualCandidates() {
        LocalPlayer p = player();
        return p == null || !manualActive() ? List.of() : SignIndex.candidates(NinjaData.of(p).learned.keySet(), CastState.of(p).signs);
    }

    // ------------------------------------------------------------ 追撃

    /** 追撃（派生技）の受付中か。HUD の「左クリックで◯◯」表示にも使う */
    public static boolean followUpReady() {
        return CastFeedback.followReady();
    }

    /** 受付中の追撃技の言語キー。受付中でなければ null */
    @Nullable
    public static String followUpKey() {
        return CastFeedback.followKey();
    }

    public static void followUp() {
        if (player() != null && CastFeedback.useFollow()) send(Action.FOLLOW_UP, 0);
    }

    // ------------------------------------------------------------ 術装モード

    /** 術装モード中の操作 */
    public static void modeSlot(int slot) {
        LocalPlayer p = player();
        if (p == null) return;
        NinjaStatus st = NinjaStatus.of(p);
        JutsuMode mode = JutsuModes.byId(st.mode);
        if (mode == null || slot < 0 || slot >= mode.slots().size() || slot == st.modeSlot) return;
        st.modeSlot = slot;
        pendingSlot = slot;
        pendingSlotFor = 10;
        send(Action.MODE_SLOT, slot);
    }

    public static void modePrimary(boolean pressed) {
        mode(Action.MODE_PRIMARY, pressed);
    }

    public static void modeSecondary(boolean pressed) {
        mode(Action.MODE_SECONDARY, pressed);
    }

    public static void modeSpecial(boolean pressed) {
        mode(Action.MODE_SPECIAL, pressed);
    }

    private static void mode(Action action, boolean pressed) {
        LocalPlayer p = player();
        if (p != null && NinjaStatus.of(p).mode != null) send(action, pressed ? 1 : 0);
    }

    // ------------------------------------------------------------ 能力値

    /** 修練点を振る（忍の書の画面から）。結果は同期で戻ってくる */
    public static void allocate(NinjaStat stat, int amount) {
        LocalPlayer p = player();
        if (p != null && amount > 0 && amount <= NinjaData.of(p).points) send(Action.ALLOCATE, stat.ordinal() | amount << 8);
    }

    // ------------------------------------------------------------ 毎tick

    static void tick() {
        LocalPlayer p = player();
        if (p == null || Minecraft.getInstance().isPaused()) return;
        CastFeedback.tick();
        NinjaVitals.clientTick(p);
        if (pendingSlotFor > 0 && --pendingSlotFor == 0) pendingSlot = -1;

        CastState st = CastState.of(p);
        st.tick();
        if (predicted && ++predictedTicks > ACK_TIMEOUT && st.jutsu != null) {
            st.clear();
            predicted = false;
        }
        if (st.phase == CastState.Phase.SIGNS && st.jutsu != null && !st.manual && st.ticks >= st.signTicksTotal()) endSigns(st);
        endLetGo(st);
        watch(p, st, false);

        if (queued != null) {
            if (!st.busy()) {
                ResourceLocation id = queued;
                boolean released = queuedRelease;
                queued = null;
                press(id);
                if (released) release();
            } else if (--queuedFor <= 0) {
                queued = null;
            }
        }
    }

    /** 印が終わった瞬間を先読みする。発動そのもの（INSTANT 等）はサーバーの合図を待つが、体術は印が無いので待たずに体を動かす */
    private static void endSigns(CastState st) {
        CastType type = st.jutsu.castType();
        CastState.Phase next;
        if (type == CastType.CHARGE && held) next = CastState.Phase.CHARGE;
        else if (type == CastType.CHANNEL && held) next = CastState.Phase.CHANNEL;
        else if (st.signs.isEmpty() && type != CastType.CHANNEL) next = CastState.Phase.RELEASE;
        else return;
        st.phase = next;
        st.ticks = 0;
    }

    static void reset() {
        held = false;
        letGo = false;
        predicted = false;
        queued = null;
        pendingSlot = -1;
        pendingSlotFor = 0;
        ClientNet.forget();
        CastFeedback.clearFollows();
    }

    /** 詠唱中は歩きを85%に（忍者走りは続けられる）。属性で遅くすると視野角が揺れるので入力側で抑える */
    static void slowWhileCasting(MovementInputUpdateEvent e) {
        if (!(e.getEntity() instanceof LocalPlayer p) || !CastState.of(p).busy()) return;
        MoveState move = NinjaStatus.of(p).move;
        if (move != MoveState.NONE && move != MoveState.CHAKRA_CHARGE && move != MoveState.LEAP_CHARGE) return;
        e.getInput().leftImpulse *= 0.85F;
        e.getInput().forwardImpulse *= 0.85F;
    }

    // ------------------------------------------------------------ サーバーの返事

    static void reconcile(LocalPlayer p, CastStatePayload s) {
        CastState st = CastState.of(p);
        if (s.serial() < st.serial && predicted && st.busy()) return; // 一つ前の詠唱についての遅れた知らせ
        boolean same = s.serial() == st.serial;
        if (same && s.phase() != CastState.Phase.NONE) {
            // 手動結印は自分の入力が常に先を行く。確定の知らせ(jutsu あり)だけを見る
            if (st.manual && s.phase() == CastState.Phase.SIGNS && st.phase == CastState.Phase.SIGNS) {
                if (s.jutsu() != null) predicted = false;
                return;
            }
            predicted = false;
            int ahead = s.phase().compareTo(st.phase);
            if (ahead < 0 && st.phase != CastState.Phase.NONE) return;
            if (ahead == 0) {
                st.ticksPerSign = s.ticksPerSign();
                if (Math.abs(st.ticks - s.ticks()) > 8) st.ticks = s.ticks();
                confirm(st, s);
                return;
            }
            // 予測では終わった（離した）持続が、まだ続いていると言われた: 離した知らせが届けば止まるので戻さない
            if (st.phase == CastState.Phase.NONE && s.phase() != CastState.Phase.RELEASE && !held) return;
        }
        predicted = false;
        CastState.Phase before = st.phase;
        ClientNet.apply(st, s);
        if (s.phase() == CastState.Phase.NONE && before != CastState.Phase.NONE && queued != null && s.broken()) queued = null;
        serial = Math.max(serial, s.serial());
        confirm(st, s);
        watch(p, st, s.broken());
    }

    /** サーバーが認めた発動だけを「出した術」として記録する */
    private static void confirm(CastState st, CastStatePayload s) {
        if (st.jutsu != null && s.phase() == CastState.Phase.RELEASE
            || st.jutsu != null && s.phase() == CastState.Phase.CHANNEL) CastFeedback.cast(st.jutsu, st.manual, null);
    }

    static void reconcile(LocalPlayer p, StatusPayload s) {
        NinjaStatus st = NinjaStatus.of(p);
        // 移動状態は本人のクライアントが正本。サーバー経由で返ってくる古い値で上書きしない
        MoveState mine = st.move;
        boolean was = st.ninjaMode;
        ClientNet.apply(st, s);
        st.move = mine;
        if (was != st.ninjaMode) ShoulderCamera.ninjaModeChanged(st.ninjaMode); // 入り直しや復活では、サーバーの側から切り替わる
        if (pendingSlot >= 0 && st.mode != null) st.modeSlot = pendingSlot;
        if (st.mode == null) pendingSlot = -1;
    }

    private static void watch(LocalPlayer p, CastState st, boolean broken) {
        ClientNet.notifyWatchers(p, st, broken);
    }

    /** デバッグ表示用 */
    public static String debug() {
        return "serial=" + serial + " held=" + held + " predicted=" + predicted + " queued=" + queued;
    }
}
