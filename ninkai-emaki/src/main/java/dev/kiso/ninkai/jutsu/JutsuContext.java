package dev.kiso.ninkai.jutsu;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 術1回分の発動文脈（サーバー側）。術者はプレイヤーとは限らない（NPC・ボス・分身も同じ術を使う）。
 * 便利メソッドはコア担当が追加していく。フィールドの意味は変えないこと。
 */
public class JutsuContext {
    public final ServerLevel level;
    public final LivingEntity caster;
    public final Jutsu jutsu;
    /** 威力倍率。能力値・適性・熟練度・装備・手動結印ボーナスを織り込み済み（標準=1.0） */
    public final float power;
    /** CHARGE の溜め率 0..1（他の方式では1） */
    public final float charge;
    /** CHANNEL / TOGGLE の経過tick */
    public final int tick;
    public final RandomSource random;

    public JutsuContext(ServerLevel level, LivingEntity caster, Jutsu jutsu, float power, float charge, int tick) {
        this.level = level;
        this.caster = caster;
        this.jutsu = jutsu;
        this.power = power;
        this.charge = charge;
        this.tick = tick;
        this.random = caster.getRandom();
    }

    public Vec3 eye() {
        return caster.getEyePosition();
    }

    public Vec3 look() {
        return caster.getLookAngle();
    }
}
