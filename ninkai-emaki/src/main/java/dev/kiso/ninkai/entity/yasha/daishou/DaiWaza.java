package dev.kiso.ninkai.entity.yasha.daishou;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;

/**
 * 大鐘坊の奥義ひとつ。一戦に一つずつ作られる。
 * 始まりの見せ場（{@link #MIE} tick）は、見ている者の画面をカット割りが預かる。その間は何も当てない。危ない瞬間は必ず、ふだんの視点で来る。
 */
public abstract class DaiWaza {
    final DaiShibai s;
    /** 芸の番号 */
    final int move;

    DaiWaza(DaiShibai s, int move) {
        this.s = s;
        this.move = move;
    }

    abstract void start(ServerPlayer foe);

    abstract void tick(ServerPlayer foe);

    /** 鐘が叩かれた */
    void struck(ServerPlayer p) {}

    /** 打たれた。身のこなしの層が、芸の最中の半分を引いた後に通る */
    float hurt(DamageSource source, float amount) {
        return amount;
    }

    /** 芸が変わっても毎tick。放った音を進める */
    void hibiku() {}

    /** 今が、打ち込んでよい隙か */
    boolean open() {
        return false;
    }
}
