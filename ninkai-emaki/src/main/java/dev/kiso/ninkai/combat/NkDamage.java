package dev.kiso.ninkai.combat;

import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.util.NkId;
import java.util.EnumMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** ダメージ種別（{@code data/ninkai/damage_type/*.json}）とダメージ源。 */
public final class NkDamage {
    private static final Map<School, ResourceKey<DamageType>> BY_SCHOOL = new EnumMap<>(School.class);
    /** 刀・クナイなどの連撃 */
    public static final ResourceKey<DamageType> WEAPON = key("weapon");
    public static final ResourceKey<DamageType> BLEED = key("bleed");
    public static final ResourceKey<DamageType> SCORCH = key("scorch");

    static {
        for (School s : School.values()) BY_SCHOOL.put(s, key(s.getSerializedName()));
    }

    private NkDamage() {}

    private static ResourceKey<DamageType> key(String path) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, NkId.of(path));
    }

    public static ResourceKey<DamageType> of(School school) {
        return BY_SCHOOL.get(school);
    }

    public static Source source(Level level, ResourceKey<DamageType> type, @Nullable Entity direct, @Nullable Entity cause, @Nullable Vec3 from) {
        return new Source(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(type), direct, cause, from);
    }

    /** 術名つきの死亡メッセージと、受け・弾きの結果を運ぶダメージ源 */
    public static final class Source extends DamageSource {
        @Nullable final Vec3 from;
        @Nullable public Jutsu jutsu;
        @Nullable public School school;
        @Nullable ItemStack weapon;
        /** 受け（ガード）できない */
        public boolean unblockable;
        /** 受けた側のスタミナ削りの倍率 */
        public float guardDamage = 1F;
        /** 続けて当たる術の1回ぶん。悲鳴を毎回は鳴らさない */
        public boolean quiet;
        Guard.Result guard = Guard.Result.NONE;

        Source(net.minecraft.core.Holder<DamageType> type, @Nullable Entity direct, @Nullable Entity cause, @Nullable Vec3 from) {
            super(type, direct, cause, from);
            this.from = from;
        }

        @Nullable
        @Override
        public Vec3 getSourcePosition() {
            return from != null ? from : super.getSourcePosition();
        }

        @Nullable
        @Override
        public ItemStack getWeaponItem() {
            return weapon != null ? weapon : super.getWeaponItem();
        }

        @Override
        public Component getLocalizedDeathMessage(LivingEntity victim) {
            String key = "death.attack." + getMsgId();
            Entity killer = getEntity() != null ? getEntity() : victim.getKillCredit();
            if (killer == null) return Component.translatable(key, victim.getDisplayName());
            if (jutsu != null) return Component.translatable(key + ".jutsu", victim.getDisplayName(), killer.getDisplayName(), jutsu.fullName());
            return Component.translatable(key + ".player", victim.getDisplayName(), killer.getDisplayName());
        }
    }
}
