package dev.kiso.ninkai.client.input;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import org.lwjgl.glfw.GLFW;

/**
 * キー入力の交通整理。忍モードのキーが有効な間だけ、同じキーのバニラ/他MODの動作を止める。
 * 忍モードの外では何も変えない（{@link #active()} が false の間は全メソッドが素通し）。
 *
 * <p>二重に守っている: (1) 押された瞬間に忍のキーだけへ配る、(2) それでも立ってしまった相手の
 * 「押下中」「クリック回数」を読み取り時に伏せる。開発用の直接操作や、独自にキーを読むMODへの備え。
 */
public final class KeyRouter {
    /** 印として使われたキー。物理的に離されるまで、ほかの意味を持たせない */
    private static final Map<InputConstants.Key, Integer> SWALLOWED = new HashMap<>();
    private static final Set<InputConstants.Key> PHYSICAL = new HashSet<>();
    private static boolean repeating;
    /** 右/左クリックを忍の操作が受け取っている間 true。離されるまでバニラへ渡さない */
    static boolean useCaptured, attackCaptured;

    private KeyRouter() {}

    static boolean active() {
        return NinjaKeyContext.NINJA.isActive();
    }

    // ------------------------------------------------------------ Mixin から

    /** 生のキーイベント。true を返したら、このイベントは印として消費された */
    public static boolean rawKey(int code, int scancode, int action) {
        InputConstants.Key key = InputConstants.getKey(code, scancode);
        repeating = action == GLFW.GLFW_REPEAT;
        if (action == GLFW.GLFW_RELEASE) {
            PHYSICAL.remove(key);
            SWALLOWED.remove(key);
            return false;
        }
        if (action == GLFW.GLFW_PRESS) PHYSICAL.add(key);
        if (!active()) return false;
        if (repeating) return SWALLOWED.containsKey(key);
        int sign = ManualWeave.signOf(code, scancode);
        if (sign < 0) return false;
        if (ManualWeave.active()) {
            SWALLOWED.put(key, 0);
            ManualWeave.type(sign);
            return true;
        }
        if (ManualWeave.inGrace(isMovement(key))) {
            SWALLOWED.put(key, 0);
            return true;
        }
        return false;
    }

    /** 生のイベントの処理が終わった */
    public static void rawKeyDone() {
        repeating = false;
    }

    /** {@code KeyMapping.click}。true ならバニラ側は数えない */
    public static boolean click(InputConstants.Key key) {
        boolean ours = false;
        boolean mode = active();
        for (NinjaKey k : NinjaKeys.all()) {
            if (k.accepts(key) && k.usable()) {
                if (!repeating) k.press();
                ours |= mode;
            }
        }
        return ours && !isMovement(key);
    }

    /** {@code KeyMapping.set}。true ならバニラ側は変えない */
    public static boolean set(InputConstants.Key key, boolean down) {
        boolean ours = false;
        boolean mode = active();
        for (NinjaKey k : NinjaKeys.all()) {
            if (!k.getKey().equals(key)) continue;
            if (!down) {
                k.setDown(false); // 修飾キーや場面が変わっていても、離したことは必ず伝える
            } else if (k.accepts(key) && k.usable()) {
                k.setDown(true);
                ours |= mode;
            }
        }
        return down && ours && !isMovement(key);
    }

    /** 忍モード中、このキー割り当てを「押されていない」ことにするか */
    public static boolean masks(KeyMapping km) {
        if (km instanceof NinjaKey) return false;
        Options o = Minecraft.getInstance().options;
        if (o == null || !active()) return false;
        if (km == o.keyUse) return useCaptured;
        if (km == o.keyAttack) return attackCaptured;
        InputConstants.Key key = km.getKey();
        if (SWALLOWED.containsKey(key)) return true;
        if (isMovement(o, km)) return false;
        for (NinjaKey k : NinjaKeys.all()) {
            if (k.getKey().equals(key) && k.accepts(key)) return true;
        }
        return false;
    }

    // ------------------------------------------------------------ InputController から

    /** 印に使ったまま押し続けている移動キーは、少し待ってから歩きに戻す（術の直後に急に走り出さないため） */
    static void tick() {
        if (SWALLOWED.isEmpty() || ManualWeave.active()) return;
        for (Iterator<Map.Entry<InputConstants.Key, Integer>> it = SWALLOWED.entrySet().iterator(); it.hasNext();) {
            Map.Entry<InputConstants.Key, Integer> e = it.next();
            if (!PHYSICAL.contains(e.getKey())) {
                it.remove();
            } else if (isMovement(e.getKey()) && e.setValue(e.getValue() + 1) >= 6) {
                it.remove();
                KeyMapping.set(e.getKey(), true);
            }
        }
    }

    static void reset() {
        useCaptured = false;
        attackCaptured = false;
        for (NinjaKey k : NinjaKeys.all()) k.forget();
    }

    /** ウィンドウが裏へ回った時など、離したイベントが届かない場面の後始末 */
    static void lostFocus() {
        PHYSICAL.clear();
        SWALLOWED.clear();
    }

    private static boolean isMovement(InputConstants.Key key) {
        Options o = Minecraft.getInstance().options;
        for (KeyMapping k : new KeyMapping[] {o.keyUp, o.keyDown, o.keyLeft, o.keyRight, o.keyJump, o.keyShift, o.keySprint}) {
            if (k.getKey().equals(key)) return true;
        }
        return false;
    }

    private static boolean isMovement(Options o, KeyMapping k) {
        return k == o.keyUp || k == o.keyDown || k == o.keyLeft || k == o.keyRight || k == o.keyJump || k == o.keyShift || k == o.keySprint;
    }
}
