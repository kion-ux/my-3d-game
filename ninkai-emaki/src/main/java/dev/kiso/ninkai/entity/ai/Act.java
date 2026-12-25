package dev.kiso.ninkai.entity.ai;

import dev.kiso.ninkai.entity.Shinobi;
import net.minecraft.server.level.ServerLevel;

/** 始めたら終わりまで通す一続きの動き（跳ぶ・投げる・煙で退く・見せ技）。1回ごとに作る */
public abstract class Act {
    protected final Shinobi me;
    /** 始まってからの tick。最初の {@link #tick} では 0 */
    protected int t;

    protected Act(Shinobi me) {
        this.me = me;
    }

    protected ServerLevel level() {
        return (ServerLevel) me.level();
    }

    public final boolean step() {
        boolean more = tick();
        t++;
        return more;
    }

    /** false で終わり */
    protected abstract boolean tick();

    /** @param cut 途中で断たれたか */
    public void stop(boolean cut) {}

    /** のけぞりや崩しで断たれるか */
    public boolean breakable() {
        return true;
    }

    /** 動きの間も、弾き・受けをしてよいか */
    public boolean open() {
        return false;
    }
}
