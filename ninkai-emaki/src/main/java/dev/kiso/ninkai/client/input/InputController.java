package dev.kiso.ninkai.client.input;

import dev.kiso.ninkai.client.camera.ClientAim;
import dev.kiso.ninkai.client.camera.LockOn;
import dev.kiso.ninkai.client.camera.ShoulderCamera;
import dev.kiso.ninkai.client.combat.CombatControl;
import dev.kiso.ninkai.client.core.CastControl;
import dev.kiso.ninkai.client.input.move.MoveEngine;
import dev.kiso.ninkai.client.input.move.WireEngine;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuMode;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.mixin.input.KeyMappingAccess;
import dev.kiso.ninkai.ninja.NinjaStatus;
import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.client.event.InputEvent;

/** 忍モードの操作を毎tick読み取り、各分野の窓口へ渡す。バニラのキー処理より先に動く。 */
public final class InputController {
    private static boolean wasActive;
    /** 右クリックで何を始めたか。離した時に同じ相手へ知らせる */
    private enum Held { NONE, CAST, MODE, PASS, IGNORED }

    private static Held use = Held.NONE;
    private static boolean modePrimaryHeld;
    private static boolean guarding, specialHeld, charging;
    private static double scroll;
    /** 構えのキーを押している tick と、その間にホイールで選んだか */
    private static int kamaeHeld;
    private static boolean kamaeTurned;

    /** 直前の術のキーが、そのまま押して効く時か（刀を手にしている間、同じキーは構えになる） */
    public static boolean prevKeyFree() {
        LocalPlayer p = Minecraft.getInstance().player;
        return p == null || !NinjaKeys.PREV.getKey().equals(NinjaKeys.KAMAE.getKey()) || !CombatControl.blade(p);
    }

    /** 構えを選んでいる最中か（HUD が並びを開く） */
    public static boolean choosingKamae() {
        return kamaeHeld > 4 || kamaeHeld > 0 && kamaeTurned;
    }
    private static final Map<ResourceLocation, JutsuMode> MODES = new HashMap<>();

    private InputController() {}

    /** 忍モードを切り替える。サーバーの返事を待たずに見た目を切り替え、操作の遅れをなくす */
    public static void setNinjaMode(boolean on) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || NinjaStatus.of(p).ninjaMode == on) return;
        if (!on) releaseAll();
        CastControl.setNinjaMode(on);
        NinjaStatus.of(p).ninjaMode = on;
        KeyRouter.reset();
        ShoulderCamera.ninjaModeChanged(on);
        if (!on) LockOn.clear();
    }

    static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null) {
            wasActive = false;
            use = Held.NONE;
            KeyRouter.reset();
            return;
        }
        ClientAim.send(p);
        while (NinjaKeys.MODE.takePress()) setNinjaMode(!NinjaStatus.of(p).ninjaMode);
        while (NinjaKeys.BOOK.takePress()) InputHooks.openBook();
        JutsuSelection.tick();

        boolean active = NinjaKeyContext.NINJA.isActive();
        if (!active) {
            if (wasActive) {
                releaseAll();
                KeyRouter.reset();
            }
            wasActive = false;
            return;
        }
        wasActive = true;

        tickWeave();
        KeyRouter.tick();
        JutsuMode mode = mode(p);
        tickKeys(p, mode);
        tickUse(mc, p);
        tickAttack(mc);
    }

    private static void tickWeave() {
        boolean toggle = MoveClientConfig.TOGGLE_WEAVE.get();
        while (NinjaKeys.WEAVE.takePress()) {
            if (!ManualWeave.active()) ManualWeave.begin();
            else if (toggle) ManualWeave.end(true);
        }
        if (ManualWeave.active() && !toggle && !NinjaKeys.WEAVE.isDown()) ManualWeave.end(true);
    }

    private static void tickKeys(LocalPlayer p, @Nullable JutsuMode mode) {
        int slots = mode == null ? 0 : mode.slots().size();
        for (School s : School.values()) {
            while (NinjaKeys.school(s).takePress()) {
                if (ManualWeave.active()) continue;
                if (s.ordinal() < 5 && inMode(p)) {
                    if (mode == null || s.ordinal() < slots) CastControl.modeSlot(s.ordinal());
                } else {
                    JutsuSelection.press(s);
                }
            }
        }
        while (NinjaKeys.DASH.takePress()) {
            if (inMode(p) && slots > 1) CastControl.modeSlot((NinjaStatus.of(p).modeSlot + 1) % slots);
            else MoveEngine.requestDash();
        }
        boolean wire = false;
        while (NinjaKeys.WIRE.takePress()) wire = true;
        WireEngine.key(p, wire, NinjaKeys.WIRE.isDown());
        // ---- 刀の構え。直前の術と同じキーなら、刀を手にしている間は構えが先（しゃがめば直前の術）
        boolean blade = CombatControl.blade(p) && !inMode(p), shared = NinjaKeys.PREV.getKey().equals(NinjaKeys.KAMAE.getKey());
        boolean stance = blade && !(shared && p.isShiftKeyDown());
        while (NinjaKeys.PREV.takePress()) if (!shared || !stance) JutsuSelection.swapPrevious();
        while (NinjaKeys.KAMAE.takePress()) {
            if (stance) kamaeHeld = 1;
        }
        if (kamaeHeld > 0) {
            // 軽く押せば次の構え。押したままホイールで選ぶ
            if (!NinjaKeys.KAMAE.isDown() || !blade) {
                if (!kamaeTurned && blade) CombatControl.kamae(p, 1);
                kamaeHeld = 0;
                kamaeTurned = false;
            } else kamaeHeld++;
        }
        while (NinjaKeys.CANCEL.takePress()) CastControl.cancel();
        while (NinjaKeys.VIEW.takePress()) ShoulderCamera.cycle();
        while (NinjaKeys.LOCK.takePress()) LockOn.toggle();
        while (NinjaKeys.LIST.takePress()) InputHooks.openList();
        while (NinjaKeys.KESHIN.takePress()) dev.kiso.ninkai.client.keshin.KeshinControl.key(p);

        // ---- 受け（術装モード中は特殊）
        boolean guard = hold(NinjaKeys.GUARD, MoveClientConfig.TOGGLE_GUARD.get(), guarding || specialHeld);
        if (guard != (guarding || specialHeld)) {
            if (guard && inMode(p)) {
                specialHeld = true;
                CastControl.modeSpecial(true);
            } else if (guard) {
                guarding = true;
                CombatControl.guard(true);
            } else {
                endGuard();
            }
        }
        // ---- チャクラを練る
        charging = hold(NinjaKeys.CHAKRA, MoveClientConfig.TOGGLE_CHAKRA.get(), charging);
        if (!MoveEngine.setCharging(charging) && MoveClientConfig.TOGGLE_CHAKRA.get()) charging = false;
    }

    /** 押している間、または押すたびに切替。1tickより短い一押しでも、必ず1回は「押した」になる */
    private static boolean hold(NinjaKey k, boolean toggle, boolean now) {
        boolean pressed = k.takePress();
        while (k.takePress()) pressed = true;
        if (toggle) return pressed != now;
        return pressed || k.isDown();
    }

    private static void endGuard() {
        if (guarding) CombatControl.guard(false);
        if (specialHeld) CastControl.modeSpecial(false);
        guarding = false;
        specialHeld = false;
    }

    // ------------------------------------------------------------ 右クリック

    private static void tickUse(Minecraft mc, LocalPlayer p) {
        KeyMappingAccess key = (KeyMappingAccess) mc.options.keyUse;
        if (use == Held.PASS && !key.ninkai$raw()) use = Held.NONE;
        if (key.ninkai$clicks() > 0 && !KeyRouter.useCaptured) {
            use = startUse(mc, p);
            KeyRouter.useCaptured = use != Held.PASS;
        }
        if (KeyRouter.useCaptured) {
            key.ninkai$clicks(0);
            if (!key.ninkai$raw()) endUse();
        }
    }

    private static Held startUse(Minecraft mc, LocalPlayer p) {
        if (ManualWeave.active()) return Held.IGNORED;
        if (inMode(p)) {
            CastControl.modeSecondary(true);
            return Held.MODE;
        }
        if (p.isUsingItem() || InputHooks.wantsItem(p)) return Held.PASS;
        if (MoveClientConfig.SNEAK_INTERACT.get() && p.isShiftKeyDown() && p.onGround() && mc.hitResult != null && mc.hitResult.getType() != HitResult.Type.MISS) return Held.PASS;
        Jutsu j = JutsuSelection.selected();
        if (j == null) return Held.PASS; // まだ何も習得していなければ、右クリックはいつも通り
        CastControl.press(j.id());
        return Held.CAST;
    }

    private static void endUse() {
        if (use == Held.CAST) CastControl.release();
        if (use == Held.MODE) CastControl.modeSecondary(false);
        use = Held.NONE;
        KeyRouter.useCaptured = false;
    }

    // ------------------------------------------------------------ 左クリック

    private static void tickAttack(Minecraft mc) {
        KeyMappingAccess key = (KeyMappingAccess) mc.options.keyAttack;
        if (key.ninkai$clicks() > 0) {
            boolean taken = false;
            for (int i = key.ninkai$clicks(); i > 0; i--) taken |= startAttack(mc.player);
            if (taken) key.ninkai$clicks(0);
            KeyRouter.attackCaptured = taken;
        }
        if (!key.ninkai$raw()) {
            KeyRouter.attackCaptured = false;
            if (modePrimaryHeld) {
                modePrimaryHeld = false;
                CastControl.modePrimary(false);
            }
        }
    }

    private static boolean startAttack(LocalPlayer p) {
        if (ManualWeave.active()) return true;
        if (CastControl.followUpReady()) {
            CastControl.followUp();
            return true;
        }
        if (inMode(p)) {
            if (!modePrimaryHeld) CastControl.modePrimary(true);
            modePrimaryHeld = true;
            return true;
        }
        return dev.kiso.ninkai.client.keshin.KeshinControl.attack(p) || CombatControl.attack();
    }

    // ------------------------------------------------------------ ホイール

    static void onScroll(InputEvent.MouseScrollingEvent e) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p != null && kamaeHeld > 0 && NinjaKeyContext.NINJA.isActive()) {
            e.setCanceled(true);
            scroll += e.getScrollDeltaY();
            int turn = (int) scroll;
            if (turn == 0) return;
            scroll -= turn;
            kamaeTurned = true;
            CombatControl.kamae(p, turn > 0 ? -1 : 1);
            return;
        }
        if (p == null || !NinjaKeyContext.NINJA.isActive() || !inMode(p)) {
            scroll = 0;
            return;
        }
        e.setCanceled(true);
        JutsuMode mode = mode(p);
        int slots = mode == null ? 0 : mode.slots().size();
        if (slots < 2) return;
        scroll += e.getScrollDeltaY();
        int step = (int) scroll;
        if (step == 0) return;
        scroll -= step;
        CastControl.modeSlot(Math.floorMod(NinjaStatus.of(p).modeSlot - step, slots));
    }

    // ------------------------------------------------------------ 補助

    private static boolean inMode(LocalPlayer p) {
        return NinjaStatus.of(p).mode != null;
    }

    /** いまの術装モードの定義。無ければ null */
    @Nullable
    public static JutsuMode mode(LocalPlayer p) {
        ResourceLocation id = NinjaStatus.of(p).mode;
        if (id == null) return null;
        if (MODES.isEmpty()) {
            for (Jutsu j : NkJutsu.REGISTRY) {
                JutsuMode m = j.mode();
                if (m != null) MODES.put(m.id(), m);
            }
        }
        return MODES.get(id);
    }

    /** 画面を開いた・死んだ・モードを抜けた時: 押しっぱなし扱いのものを全部離す */
    private static void releaseAll() {
        ManualWeave.end(false);
        endUse();
        kamaeHeld = 0;
        kamaeTurned = false;
        if (modePrimaryHeld) CastControl.modePrimary(false);
        modePrimaryHeld = false;
        endGuard();
        charging = false;
        MoveEngine.setCharging(false);
        KeyRouter.attackCaptured = false;
    }

    static void disconnected() {
        JutsuSelection.flush();
        use = Held.NONE;
        modePrimaryHeld = false;
        guarding = false;
        specialHeld = false;
        charging = false;
        wasActive = false;
        KeyRouter.reset();
        KeyRouter.lostFocus();
        KeyMapping.releaseAll();
    }
}
