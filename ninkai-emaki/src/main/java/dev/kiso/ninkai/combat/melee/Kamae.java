package dev.kiso.ninkai.combat.melee;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.sound.NkSounds;
import javax.annotation.Nullable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * 刀の構え。構えごとに立ち姿・連撃・溜め・受け・返しが替わる（中身は {@link MeleeStyle.Form}）。
 * NPCにも使える: {@code Kamae.set(npc, Kamae.JOUDAN)}。いまの構えは {@link CombatState#kamae}（両サイド）。
 */
public enum Kamae {
    /** 正眼。隙が無く、突きが伸びる */
    CHUUDAN("chuudan", null, "guard_ken_c"),
    /** 火のように重い。受けを割る。遅い */
    JOUDAN("joudan", "ken_jou_kamae", "guard_ken_j"),
    /** 刃を後ろに隠す。返しが長く待て、下から斬り上げる */
    WAKI("waki", "ken_waki_kamae", "guard_ken_w"),
    /** 鞘に納めて待つ。最初の一太刀が最も速い */
    IAI("iai", null, "guard_ken_i");

    private static final Kamae[] ALL = values();
    /** 通信・文言に使う名 */
    public final String id;
    /** 立ち姿のクリップ。null=型の持ち方のまま */
    @Nullable public final String stand;
    public final String guard;

    Kamae(String id, @Nullable String stand, String guard) {
        this.id = id;
        this.stand = stand;
        this.guard = guard;
    }

    public static Kamae of(int i) {
        return i < 0 || i >= ALL.length ? CHUUDAN : ALL[i];
    }

    /** いまの得物でこの構えが取れるか */
    public boolean fits(MeleeStyle style) {
        return style.form(this) != null;
    }

    /** step だけ先の、いまの得物で取れる構え */
    public Kamae next(MeleeStyle style, int step) {
        Kamae k = this;
        for (int i = 0; i < ALL.length; i++) {
            k = ALL[Math.floorMod(k.ordinal() + step, ALL.length)];
            if (k.fits(style)) return k;
        }
        return CHUUDAN;
    }

    /** いま効いている構え。得物が替わって取れない構えになっていれば中段。納めて間を置いた中段は、居合腰と同じ */
    public static Kamae now(LivingEntity who, MeleeStyle style) {
        Kamae k = CombatState.kamae(who);
        if (!k.fits(style)) k = CHUUDAN;
        return k == CHUUDAN && IAI.fits(style) && MeleeWatch.sheathed(who, style) ? IAI : k;
    }

    /** 構えを替える（サーバー）。取れない構えなら何もしない */
    public static boolean set(LivingEntity who, Kamae k) {
        MeleeStyle style = MeleeStyles.of(who);
        if (!k.fits(style) || CombatState.incapacitated(who) || !who.isAlive() || who instanceof Player p && !NinjaStatus.of(p).ninjaMode) return false;
        Kamae old = CombatState.kamae(who);
        boolean in = MeleeWatch.sheathed(who, style);
        if (old == k && (k == IAI) == in) return false;
        CombatState.setKamae(who, k);
        boolean free = !Melee.busy(who) && !CombatState.guarding(who);
        if (k == IAI) {
            MeleeWatch.sheathe(who, style);
            if (free && !in && style.sheath != null) NkAnim.play(who, style.sheath);
            else NkSounds.play(who, "hajiki.kamae", 0.4F, 0.9F);
        } else {
            MeleeWatch.drawn(who, style);
            if (free && in) NkAnim.play(who, "ken_nuku");
            else NkSounds.play(who, "hajiki.kamae", 0.45F, 1F);
        }
        return true;
    }
}
