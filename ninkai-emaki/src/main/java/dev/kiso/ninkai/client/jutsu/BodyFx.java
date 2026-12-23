package dev.kiso.ninkai.client.jutsu;

import dev.kiso.ninkai.client.fx.EntityFx;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.combat.entity.JutsuEntity;
import dev.kiso.ninkai.fx.FxPayload;
import net.minecraft.world.phys.Vec3;

/** 術の実体（弾・領域・竜など）に付く演出の土台。粒子や跡は {@link #c} から出し、形は render で描く。 */
public abstract class BodyFx<T extends JutsuEntity> implements EntityFx.Instance {
    protected final T e;
    protected final FxContext c;
    protected int age;

    protected BodyFx(T e) {
        this.e = e;
        this.c = new FxContext(new FxPayload(e.fxKind(), e.position(), e.getDeltaMovement(), Vec3.ZERO, e.fxScale(), e.fxColor(), e.owner() == null ? -1 : e.owner().getId(), -1, e.seed(),
            new float[] {e.fxParam()}));
    }

    @Override
    public final void tick() {
        update();
        age++;
    }

    /** 毎tick。最初の呼び出しで age=0 */
    protected void update() {}
}
