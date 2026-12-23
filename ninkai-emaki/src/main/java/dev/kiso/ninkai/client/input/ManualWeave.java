package dev.kiso.ninkai.client.input;

import com.mojang.blaze3d.platform.InputConstants;
import dev.kiso.ninkai.client.core.CastControl;
import dev.kiso.ninkai.jutsu.HandSign;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.ninja.NinjaData;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * 手動結印の状態（クライアントだけ）。HUD はこのクラスを読んで、結んだ印と残りの候補を描く。
 * <pre>
 * if (ManualWeave.active()) {
 *     ManualWeave.entered()     結んだ印
 *     ManualWeave.candidates()  その並びで始まる習得済みの術（近いものから）
 *     ManualWeave.match()       いま離せば発動する術。無ければ null
 *     ManualWeave.wrong()       どの術にも続かない並びになった
 * }
 * </pre>
 */
public final class ManualWeave {
    private static final List<HandSign> ENTERED = new ArrayList<>();
    private static List<Jutsu> candidates = List.of();
    private static boolean active;
    private static boolean wrong;
    private static long startedAt, lastInput, endedAt = -100_000;
    private static List<? extends String> keyNames = List.of();
    private static final int[] CODES = new int[13];
    private static final int[] SCANS = new int[13];

    private ManualWeave() {}

    // ------------------------------------------------------------ HUD が読むもの

    public static boolean active() {
        return active;
    }

    public static List<HandSign> entered() {
        return List.copyOf(ENTERED);
    }

    /** 入力した印の列で始まる習得済みの術。印の少ない順 */
    public static List<Jutsu> candidates() {
        return candidates;
    }

    /** 列が完全に一致した術。無ければ null */
    @Nullable
    public static Jutsu match() {
        for (Jutsu j : candidates) if (j.signs().size() == ENTERED.size()) return j;
        return null;
    }

    public static boolean wrong() {
        return wrong;
    }

    /** 最後に印を結んだ時刻（{@link Util#getMillis()}）。まだなら開始時刻 */
    public static long lastInput() {
        return lastInput;
    }

    public static long startedAt() {
        return startedAt;
    }

    /** 印のキーの表示名。利用者の配列での刻印（AZERTY の Q の位置なら「A」） */
    public static Component keyLabel(HandSign sign) {
        refreshKeys();
        int i = sign.ordinal();
        if (CODES[i] == GLFW.GLFW_KEY_SPACE) return Component.translatable("key.keyboard.space");
        String s = GLFW.glfwGetKeyName(CODES[i], SCANS[i]);
        return Component.literal(s == null ? keyNames.get(i).toUpperCase(Locale.ROOT) : s.toUpperCase(Locale.ROOT));
    }

    // ------------------------------------------------------------ 操作

    static void begin() {
        if (active) return;
        active = true;
        startedAt = lastInput = Util.getMillis();
        restart();
        CastControl.manualBegin();
    }

    private static void restart() {
        ENTERED.clear();
        wrong = false;
        candidates = find();
    }

    static void type(int index) {
        HandSign sign = HandSign.values()[index];
        if (wrong) { // 間違えたら、次の一打から結び直しになる
            CastControl.manualEnd(false);
            restart();
            CastControl.manualBegin();
        }
        ENTERED.add(sign);
        lastInput = Util.getMillis();
        candidates = find();
        wrong = candidates.isEmpty();
        CastControl.manualSign(sign);
    }

    static void end(boolean cast) {
        if (!active) return;
        active = false;
        endedAt = Util.getMillis();
        CastControl.manualEnd(cast && !ENTERED.isEmpty());
        ENTERED.clear();
        candidates = List.of();
        wrong = false;
    }

    private static List<Jutsu> find() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return List.of();
        NinjaData d = NinjaData.of(mc.player);
        List<Jutsu> out = new ArrayList<>();
        for (Jutsu j : NkJutsu.REGISTRY) {
            if (j.signs().size() >= ENTERED.size() && d.knows(j.id()) && j.signs().subList(0, ENTERED.size()).equals(ENTERED)) out.add(j);
        }
        out.sort((a, b) -> Integer.compare(a.signs().size(), b.signs().size()));
        return List.copyOf(out);
    }

    /** 結び終えた直後か。勢いで押された E（持ち物）や Q（瞬身）を捨てるために使う */
    static boolean inGrace(boolean movementKey) {
        long since = Util.getMillis() - endedAt;
        return since < (movementKey ? Math.min(120, MoveClientConfig.WEAVE_GRACE.get()) : MoveClientConfig.WEAVE_GRACE.get());
    }

    // ------------------------------------------------------------ キー

    /** そのキーの印の番号。印のキーでなければ -1。GLFWのキーコードは配列によらず物理的な位置を表す */
    static int signOf(int code, int scancode) {
        refreshKeys();
        for (int i = 0; i < CODES.length; i++) {
            if (code != GLFW.GLFW_KEY_UNKNOWN ? code == CODES[i] : scancode == SCANS[i]) return i;
        }
        return -1;
    }

    private static void refreshKeys() {
        List<? extends String> now = MoveClientConfig.WEAVE_KEYS.get();
        if (now == keyNames) return;
        keyNames = now;
        List<String> def = List.of("q", "w", "e", "r", "a", "s", "d", "f", "z", "x", "c", "v", "space");
        for (int i = 0; i < CODES.length; i++) {
            String n = i < now.size() ? now.get(i).toLowerCase(Locale.ROOT) : def.get(i);
            try {
                CODES[i] = InputConstants.getKey("key.keyboard." + n).getValue();
            } catch (IllegalArgumentException e) {
                CODES[i] = InputConstants.getKey("key.keyboard." + def.get(i)).getValue();
            }
            SCANS[i] = GLFW.glfwGetKeyScancode(CODES[i]);
        }
    }
}
