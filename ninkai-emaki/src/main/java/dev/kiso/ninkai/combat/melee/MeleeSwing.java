package dev.kiso.ninkai.combat.melee;

import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.School;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** いま振っている1手（サーバー側）。{@link MeleeHooks} に渡る */
public final class MeleeSwing {
    public final ServerLevel level;
    public final LivingEntity who;
    public final MeleeStyle style;
    public final MeleeMove move;
    /** 連撃の何手目か（0始まり） */
    public final int step;
    public final MeleeDir dir;
    public final ItemStack weapon;
    /** 動き出しから当たりまでの tick */
    public int hitAt;
    /** 主目標（いなければ null） */
    @Nullable public LivingEntity focus;
    /** 打つ向き（当たる瞬間に確定する） */
    public Vec3 aim = Vec3.ZERO;
    /** 気を纏った一撃か（素手の気拳）と、その系統（得意が無ければ null） */
    public boolean chi;
    @Nullable public School school;
    /** 溜めの深さ 0..1（溜め技のみ） */
    public float charge;
    public boolean landed;
    /** 型が自由に使える控え */
    @Nullable public Object data;

    MeleeSwing(ServerLevel level, LivingEntity who, MeleeStyle style, MeleeMove move, int step, MeleeDir dir) {
        this.level = level;
        this.who = who;
        this.style = style;
        this.move = move;
        this.step = step;
        this.dir = dir;
        this.weapon = who.getMainHandItem();
    }

    /** 打点（狙いの向きへ ahead ブロック先、胸の高さ） */
    public Vec3 point(double ahead) {
        return who.position().add(0, who.getBbHeight() * 0.68, 0).add(aim.scale(ahead));
    }

    /** 自分に付く演出 */
    public Fx fx(String id) {
        return Fx.on(who, id).dir(aim);
    }
}
