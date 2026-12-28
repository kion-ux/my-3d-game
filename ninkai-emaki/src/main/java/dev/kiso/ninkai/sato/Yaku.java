package dev.kiso.ninkai.sato;

import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;

/** 里での役。設計図の {@code c.npc(…, role)} と、装い {@code npc_look/<look>.json}、台詞 {@code sato.say.<id>.…} を結ぶ */
public enum Yaku {
    SATOBITO("satobito", "satobito"),
    /** 竹箒で掃く人。里人の目印の一部がこれになる */
    SOUJI("souji", "souji"),
    HYAKUSHOU("hyakushou", "hyakushou"),
    /** 宿の女将。番頭のこともある */
    OKAMI("okami", "okami"),
    UKETSUKE("ninmu_uke", "ninmu_uke"),
    SATOOSA("satoosa", "satoosa"),
    SHISHOU("shishou", "shishou"),
    DESHI("deshi", "deshi"),
    MONBAN("monban", "monban"),
    NINJA("sato_no_shinobi", "sato_no_shinobi");

    private static final Yaku[] ALL = values();
    public final String id, look;

    Yaku(String id, String look) {
        this.id = id;
        this.look = look;
    }

    public Component label() {
        return Component.translatable("sato.yaku." + id);
    }

    /** 札に出す役の名。山里の村の長は「庄屋」 */
    public Component label(String village) {
        return this == SATOOSA && village.equals("yamazato") ? Component.translatable("sato.yaku.shouya") : label();
    }

    /** 刃を取って里を守る者 */
    public boolean guards() {
        return this == MONBAN || this == NINJA;
    }

    /** 持ち場を離れない者 */
    public boolean stays() {
        return this == OKAMI || this == UKETSUKE || this == SATOOSA;
    }

    /** 斬りかかられても騒がない。煙に消えて、離れた所で小言を言う */
    public boolean master() {
        return this == SATOOSA || this == SHISHOU;
    }

    static Yaku at(int i) {
        return ALL[Math.floorMod(i, ALL.length)];
    }

    /** 設計図の役の名から。店の人や敵など、里人の担当でないなら null */
    @Nullable
    static Yaku of(String role) {
        for (Yaku y : ALL) if (y.id.equals(role)) return y;
        return switch (role) {
            case "villager", "weaver", "cook", "momo" -> SATOBITO;
            case "guard" -> MONBAN;
            default -> null;
        };
    }
}
