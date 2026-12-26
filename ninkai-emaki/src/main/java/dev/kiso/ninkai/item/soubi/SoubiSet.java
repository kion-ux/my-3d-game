package dev.kiso.ninkai.item.soubi;

import javax.annotation.Nullable;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;

/** 防具の一式。四つ揃えて着ると、動き方がひとつ変わる（{@link SoubiEffects}） */
public enum SoubiSet {
    /** 忍装束: 足音が消え、気付かれにくく、息が続く */
    SHINOBI,
    /** 鎖帷子装束: 弾きの受付が延びる */
    KUSARI,
    /** 黒鉄の胴丸: 構えが崩れにくく、押されない */
    KUROGANE,
    /** 上忍の陣羽織: 術のチャクラが軽くなる */
    JOUNIN;

    public final String id = name().toLowerCase(java.util.Locale.ROOT);
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    /** 着ている数 0..4 */
    public int worn(LivingEntity e) {
        int n = 0;
        for (EquipmentSlot s : SLOTS) if (e.getItemBySlot(s).getItem() instanceof SoubiItem i && i.set == this) n++;
        return n;
    }

    public boolean full(LivingEntity e) {
        return e.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof SoubiItem i && i.set == this && worn(e) == 4;
    }

    /** 揃っている一式。無ければ null */
    @Nullable
    public static SoubiSet of(LivingEntity e) {
        return e.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof SoubiItem i && i.set.worn(e) == 4 ? i.set : null;
    }
}
