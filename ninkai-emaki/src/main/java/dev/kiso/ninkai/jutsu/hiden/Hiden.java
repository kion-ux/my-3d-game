package dev.kiso.ninkai.jutsu.hiden;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaLogic;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 秘伝の授け方。流祖の影・イベント・コマンドはすべて {@link #teach} を通す。
 * 秘伝を一つも知らない間は、巻物画面・HUD・創造タブ・手引きのどこにも秘伝の系統は出ない。
 */
public final class Hiden {
    private Hiden() {}

    /** 秘伝の術を一つでも知っているか。両サイドで使える */
    public static boolean knows(@Nullable NinjaData d) {
        if (d == null) return false;
        for (Jutsu j : NkJutsu.bySchool(School.HIDEN)) if (d.knows(j.id())) return true;
        return false;
    }

    /** 流派の術を登録順で */
    public static List<Jutsu> of(HidenStyle style) {
        return NkJutsu.bySchool(School.HIDEN).stream().filter(j -> j.style() == style).toList();
    }

    /**
     * 流派を授ける: 術のすべてと、手元に無ければ得物をひとつ。
     *
     * @param from 授けた者（流祖の影）。コマンドなら null
     * @return 新しく覚えた術の数
     */
    public static int teach(ServerPlayer p, HidenStyle style, @Nullable Entity from) {
        int n = 0;
        for (Jutsu j : of(style)) if (NinjaLogic.grant(p, j, n == 0)) n++;
        arm(p, style);
        if (n > 0) {
            p.displayClientMessage(Component.translatable("message.ninkai.hiden.taught", style.displayName().withColor(style.main)), false);
            NeoForge.EVENT_BUS.post(new Taught(p, style, from));
        }
        return n;
    }

    /** 流派の得物が手元に無ければ、ひとつ渡す */
    public static void arm(ServerPlayer p, HidenStyle style) {
        Item weapon = style.item();
        if (weapon == null || p.getInventory().hasAnyMatching(style::is)) return;
        ItemStack s = new ItemStack(weapon);
        if (!p.addItem(s)) p.drop(s, false);
    }

    /** 流派を授かった（サーバー）。称号・進捗・音楽はここにつなぐ */
    public static final class Taught extends Event {
        public final ServerPlayer player;
        public final HidenStyle style;
        @Nullable public final Entity from;

        Taught(ServerPlayer player, HidenStyle style, @Nullable Entity from) {
            this.player = player;
            this.style = style;
            this.from = from;
        }
    }
}
