package dev.kiso.ninkai.item.souzou;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.core.CoreRules;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.ninja.NinjaTitle;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/** 昇格の印籠。突き出すたび忍レベルが5上がり、しゃがめば5下がる。押し続ければ続けて動き、離した時に昇格の札が一枚だけ出る */
public final class InrouItem extends SouzouItem {
    private static final int BY = 5, SHOW = 5, SLOW = 14, FAST = 6;
    /** 押し始めた時のレベル */
    private static final Map<UUID, Integer> FROM = new HashMap<>();

    /** 軽く押してすぐ離した分。段が開いた所で一度だけ動く */
    private record Tap(ServerPlayer who, boolean down, long at) {}

    private static final List<Tap> TAPS = new ArrayList<>();

    public InrouItem(Properties p) {
        super(p);
    }

    @Override
    protected boolean holds() {
        return true;
    }

    @Override
    protected void held(ServerPlayer p, ItemStack stack, int t) {
        if (t == 1) {
            FROM.put(p.getUUID(), NinjaData.of(p).level);
            NkAnim.play(p, "inrou_kakageru");
            NkSounds.play(p, "souzou.inrou_dasu", 1F, 1F);
        }
        if (t < SHOW || (t - SHOW) % (t < SHOW + SLOW * 2 ? SLOW : FAST) != 0) return;
        step(p, p.isShiftKeyDown(), t == SHOW);
    }

    private static void step(ServerPlayer p, boolean down, boolean first) {
        int old = NinjaData.of(p).level, now = Mth.clamp(old + (down ? -BY : BY), 1, CoreRules.server().maxLevel());
        if (now == old) {
            if (first) p.displayClientMessage(Component.translatable(down ? "message.ninkai.souzou.level_min" : "message.ninkai.souzou.level_max", old), true);
            return;
        }
        NinjaLogic.stepLevel(p, now);
        boolean title = NinjaTitle.of(old) != NinjaTitle.of(now);
        Fx.on(p, "souzou/inrou").params(down ? -1 : 1, title ? 1 : 0, now).send();
        NkSounds.play(p, down ? "souzou.inrou_sageru" : title ? "souzou.inrou_kakuage" : "souzou.inrou_ageru", 1F, 0.86F + 0.4F * now / CoreRules.server().maxLevel());
        p.displayClientMessage(Component.translatable("message.ninkai.souzou.level", now, Component.translatable("title.ninkai." + NinjaTitle.of(now).id)), true);
    }

    @Override
    protected void released(ServerPlayer p, ItemStack stack, int t) {
        if (t < SHOW) {
            TAPS.add(new Tap(p, p.isShiftKeyDown(), p.level().getGameTime() + SHOW - t));
            p.getCooldowns().addCooldown(this, 12);
            return;
        }
        close(p);
    }

    private static void close(ServerPlayer p) {
        Integer from = FROM.remove(p.getUUID());
        NkAnim.stop(p, "inrou_kakageru");
        if (from != null) NinjaLogic.announceLevel(p, from);
    }

    static void tick() {
        TAPS.removeIf(q -> {
            long late = q.who.level().getGameTime() - q.at;
            if (q.who.hasDisconnected()) return true;
            if (late == 0) step(q.who, q.down, true);
            if (late < 9) return false;
            close(q.who);
            return true;
        });
    }

    static void clear() {
        TAPS.clear();
        FROM.clear();
    }
}
