package dev.kiso.ninkai.item.souzou;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.jutsu.hiden.Hiden;
import dev.kiso.ninkai.jutsu.hiden.HidenStyle;
import dev.kiso.ninkai.core.CoreRules;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.ninja.NinjaStat;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * 大絵巻の儀（サーバー）。0t に絵巻が手を離れ、三つの輪に開く → 太鼓が十五打、系統ごとに名が胸へ飛び込む → {@link #seal} で「皆伝」が空に押される → 巻き戻って手に帰る。
 * 授けるのは印が押された瞬間。飛ばしても、途中で世界を出ても、結果は必ず身に付く。
 */
public final class GreatRite {
    /** 最初の一打と、打つ間隔 */
    public static final float FIRST = 12F, STEP = 2.75F;
    /** 最後の一打から印まで、印から終わりまで */
    private static final int GATHER = 9, REST = 24;
    private static final Map<UUID, GreatRite> RITES = new HashMap<>();

    private final ServerPlayer p;
    @Nullable private final School only;
    private final int beats;
    private int age;
    private boolean done;

    private GreatRite(ServerPlayer p, @Nullable School only) {
        this.p = p;
        this.only = only;
        this.beats = beats(only);
    }

    /** 太鼓の数。すべてなら系統の数、一つの系統だけならその術の数 */
    public static int beats(@Nullable School only) {
        return only == null ? School.OPEN.size() : Math.clamp(NkJutsu.bySchool(only).size(), 4, 15);
    }

    public static float beat(int i) {
        return FIRST + STEP * i;
    }

    /** 印から、巻き戻った絵巻が両手に収まるまで */
    public static final int CATCH = 17;

    /** 印が押される時刻 */
    public static int seal(int beats) {
        return Math.round(beat(beats - 1)) + GATHER;
    }

    public static int end(int beats) {
        return seal(beats) + REST;
    }

    public static boolean busy(Player p) {
        return RITES.containsKey(p.getUUID());
    }

    static void start(ServerPlayer p, @Nullable School only) {
        if (busy(p)) return;
        GreatRite r = new GreatRite(p, only);
        RITES.put(p.getUUID(), r);
        // 押し頂く構えは離すまで続く動きなので、ここで解く。残すと儀のあとも腕が上がったままになる
        NkAnim.stop(p, "banjutsu_kamae");
        NkAnim.play(p, "banjutsu");
        NkSounds.play(p, "souzou.emaki_hiraku", 1.1F, 1F);
        Fx.on(p, "souzou/banjutsu").params(only == null ? -1 : only.ordinal()).range(96).send();
    }

    static void tick() {
        if (!RITES.isEmpty()) for (GreatRite r : List.copyOf(RITES.values())) r.step();
    }

    private void step() {
        if (!p.isAlive() || p.hasDisconnected()) {
            finish();
            RITES.remove(p.getUUID(), this);
            return;
        }
        age++;
        for (int i = 0; i < beats; i++) {
            if (age == Math.round(beat(i))) {
                float k = i / (float) Math.max(1, beats - 1);
                NkSounds.play(p, "souzou.emaki_tsuzumi", 0.85F + 0.25F * k, 0.80F + 0.62F * k);
                if (i % 3 == 0) NkSounds.play(p, "souzou.emaki_ji", 0.55F, 0.9F + 0.35F * k);
            }
        }
        if (age == seal(beats) - GATHER) {
            NkAnim.stop(p, "banjutsu");
            NkAnim.play(p, "banjutsu_osu");
        }
        if (age == seal(beats) - 6) NkSounds.play(p, "souzou.emaki_atsumaru", 1F, 1F);
        if (age == seal(beats)) {
            NkSounds.play(p, "souzou.emaki_kaiden", 1.4F, 1F);
            finish();
        }
        if (age == seal(beats) + 1) NkSounds.play(p, "souzou.emaki_maku", 0.9F, 1F);
        if (age >= end(beats)) RITES.remove(p.getUUID(), this);
    }

    /** X かスニーク: 残りを飛ばして、すぐ授ける */
    static void skip(ServerPlayer p) {
        GreatRite r = RITES.get(p.getUUID());
        if (r == null || r.age < 3) return;
        boolean late = r.done;
        r.finish();
        RITES.remove(p.getUUID(), r);
        NkAnim.stop(p, "banjutsu");
        NkAnim.stop(p, "banjutsu_osu");
        Fx.on(p, "souzou/banjutsu_skip").params(late ? 1 : 0).range(96).send();
        if (!late) NkSounds.play(p, "souzou.emaki_kaiden", 0.9F, 1.12F);
    }

    static void left(ServerPlayer p) {
        GreatRite r = RITES.remove(p.getUUID());
        if (r != null) r.finish();
    }

    static void clear() {
        RITES.clear();
    }

    private void finish() {
        if (done) return;
        done = true;
        int fresh = grant(p, only);
        int all = only == null ? NkJutsu.REGISTRY.size() : NkJutsu.bySchool(only).size();
        Component c = only == null ? Component.translatable("message.ninkai.souzou.all", all, fresh)
            : Component.translatable("message.ninkai.souzou.school", only.displayName().withColor(only.bright), all, fresh);
        p.displayClientMessage(c, true);
    }

    /**
     * 術を極めた形で授ける。{@code only} が null なら、すべての術（秘伝も流派ごと）・能力値の上限・忍レベルの上限まで。
     * 後の版で術が増えても、もう一度使えば増えた分だけが身に付く。
     *
     * @return 新しく覚えた術の数
     */
    static int grant(ServerPlayer p, @Nullable School only) {
        int n = 0;
        for (Jutsu j : NkJutsu.REGISTRY) if (only == null || j.school() == only) n += NinjaLogic.master(p, j) ? 1 : 0;
        if (only == null || only == School.HIDEN) for (HidenStyle s : HidenStyle.values()) Hiden.arm(p, s);
        if (only == null) {
            for (NinjaStat s : NinjaStat.values()) NinjaLogic.setStat(p, s, CoreRules.server().statCap());
            NinjaLogic.setLevel(p, CoreRules.server().maxLevel());
        }
        for (dev.kiso.ninkai.keshin.Keshin k : dev.kiso.ninkai.keshin.Keshin.values()) if (only == null || k.school == only) dev.kiso.ninkai.keshin.KeshinLogic.learn(p, k);
        NinjaData d = NinjaData.of(p);
        NinjaLogic.addChakra(p, d.maxChakra());
        NinjaLogic.addStamina(p, d.maxStamina());
        NinjaLogic.resetCooldowns(p);
        return n;
    }
}
