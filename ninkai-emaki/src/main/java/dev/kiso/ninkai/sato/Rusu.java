package dev.kiso.ninkai.sato;

import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;

/**
 * 留守。里の者は死なない: 倒れる代わりに煙に消え、しばらくして持ち場へ戻る。
 * 留守の間は考えも動きも止め、当たりも狙いも受けない。
 */
final class Rusu {
    private final Mob me;
    private final Consumer<Boolean> mark;
    private int left;

    /** @param mark 両サイドへ「居ない」を伝える書き込み先 */
    Rusu(Mob me, Consumer<Boolean> mark) {
        this.me = me;
        this.mark = mark;
    }

    boolean gone() {
        return left > 0;
    }

    void leave(ServerLevel level, int ticks, BlockPos home, float yaw) {
        smoke(level, me);
        left = ticks;
        still(true);
        me.getNavigation().stop();
        me.setTarget(null);
        me.setDeltaMovement(0, 0, 0);
        me.clearFire();
        me.removeAllEffects();
        me.setHealth(me.getMaxHealth());
        me.moveTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, yaw, 0F);
        me.yBodyRot = yaw;
        me.setYHeadRot(yaw);
    }

    /** 毎tick。戻った瞬間に true */
    boolean tick(ServerLevel level) {
        if (left <= 0 || --left > 0) return false;
        if (level.getNearestPlayer(me, 3) != null) { // 目の前には湧かない
            left = 40;
            return false;
        }
        still(false);
        return true;
    }

    private void still(boolean on) {
        mark.accept(on);
        me.setNoAi(on);
        me.setInvulnerable(on);
        me.setInvisible(on);
    }

    static void smoke(ServerLevel level, Mob who) {
        NkSounds.play(who, "mise.kemuri", 0.9F, 1F);
        Fx.at(level, "core/smoke_poof", who.position().add(0, 0.9, 0)).scale(1.1F).send();
        level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, who.getX(), who.getY() + 0.8, who.getZ(), 10, 0.28, 0.5, 0.28, 0.012);
    }

    void save(CompoundTag t) {
        if (left > 0) t.putInt("Rusu", left);
    }

    void load(CompoundTag t) {
        left = t.getInt("Rusu");
        if (left > 0) still(true);
    }
}
