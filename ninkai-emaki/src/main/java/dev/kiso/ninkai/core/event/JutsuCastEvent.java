package dev.kiso.ninkai.core.event;

import dev.kiso.ninkai.jutsu.CastFail;
import dev.kiso.ninkai.jutsu.CastRun;
import dev.kiso.ninkai.jutsu.Jutsu;
import javax.annotation.Nullable;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

/** 術の発動（サーバー側、{@code NeoForge.EVENT_BUS}）。術者はプレイヤーとは限らない。 */
public abstract class JutsuCastEvent extends Event {
    private final LivingEntity caster;
    private final Jutsu jutsu;
    private final CastRun run;

    protected JutsuCastEvent(LivingEntity caster, CastRun run) {
        this.caster = caster;
        this.jutsu = run.jutsu;
        this.run = run;
    }

    public LivingEntity caster() { return caster; }
    public Jutsu jutsu() { return jutsu; }
    /** 威力・熟練度・手動結印かどうかなど、この1回の詠唱の記録 */
    public CastRun run() { return run; }

    /** 詠唱を始める直前。取り消すと始まらない。{@link #fail} で理由を付けると術者の画面に出る */
    public static final class Pre extends JutsuCastEvent implements ICancellableEvent {
        @Nullable private CastFail reason;

        public Pre(LivingEntity caster, CastRun run) {
            super(caster, run);
        }

        public void fail(CastFail reason) {
            this.reason = reason;
            setCanceled(true);
        }

        @Nullable public CastFail reason() { return reason; }
    }

    /** 術が発動した直後（INSTANT/CHARGE は execute の後、CHANNEL は開始時、TOGGLE はオン、MODE は突入時）。チャクラは支払い済み */
    public static final class Post extends JutsuCastEvent {
        private final boolean firstUse;

        public Post(LivingEntity caster, CastRun run, boolean firstUse) {
            super(caster, run);
            this.firstUse = firstUse;
        }

        /** プレイヤーがこの術を生まれて初めて使った */
        public boolean firstUse() { return firstUse; }
    }

    /** 印・溜めが攻撃などで崩される直前。取り消すと崩れない（剛体など） */
    public static final class Interrupt extends JutsuCastEvent implements ICancellableEvent {
        public Interrupt(LivingEntity caster, CastRun run) {
            super(caster, run);
        }
    }
}
