package dev.kiso.ninkai.jutsu;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;

/** {@link CastManager} が術者ごとに持つサーバー専用の作業状態。外からは触らない。 */
public final class CastSession {
    /** 追撃の受付1件 */
    static final class Follow {
        final CastRun run;
        final Jutsu.FollowUp def;
        int delay;
        int window;

        Follow(CastRun run, Jutsu.FollowUp def, int delay, int window) {
            this.run = run;
            this.def = def;
            this.delay = delay;
            this.window = window;
        }
    }

    /** 結んでいる・溜めている・持続している術 */
    @Nullable CastRun run;
    CastOptions options = CastOptions.npc();
    boolean held;
    /** 印が終わる tick */
    int signTicks;
    /** CHARGE を自動で離す tick */
    int autoRelease;
    /** CHANNEL を自動で終える tick */
    int channelEnd;

    final Map<Jutsu, CastRun> toggles = new LinkedHashMap<>();

    @Nullable CastRun modeRun;
    @Nullable JutsuMode mode;

    final Map<Jutsu, Long> cooldowns = new HashMap<>();
    final List<Follow> follows = new ArrayList<>();
    final List<HandSign> manualSigns = new ArrayList<>();
    long manualStart;

    /** 受信パケットの残り枠（連打・改造クライアント対策）。毎tick回復する */
    int budget = CastManager.PACKET_BURST;

    boolean idle() {
        return run == null && toggles.isEmpty() && mode == null && follows.isEmpty() && manualSigns.isEmpty();
    }
}
