package dev.kiso.ninkai.combat;

import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

/** {@link Hit} が1体に当たる前後に NeoForge.EVENT_BUS へ流れる。バニラの攻撃では発火しない。 */
public abstract class HitEvent extends Event {
    public final Hit hit;
    public final LivingEntity target;

    protected HitEvent(Hit hit, LivingEntity target) {
        this.hit = hit;
        this.target = target;
    }

    /** 当たる直前。取り消すと「外れ」になり、ノックバックも状態異常も起きない */
    public static final class Pre extends HitEvent implements ICancellableEvent {
        public float amount;

        public Pre(Hit hit, LivingEntity target, float amount) {
            super(hit, target);
            this.amount = amount;
        }
    }

    /** 当たった直後（受けられた場合も含む） */
    public static final class Post extends HitEvent {
        public final Hit.Result result;

        public Post(Hit hit, LivingEntity target, Hit.Result result) {
            super(hit, target);
            this.result = result;
        }
    }
}
