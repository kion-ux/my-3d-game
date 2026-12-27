package dev.kiso.ninkai.client.yasha;

import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.Yasha.Scene;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 夜叉ひとりの舞台。見えている間、一人につき一つ立ち、配られた場面・段・芸の変わり目を見て、空と雨と音とカットを動かす。
 * 遅れて見え始めた人のために、変わり目の関数には「もう何 tick 経っているか」を渡す。
 */
public abstract class Butai {
    protected static final Vec3 UP = new Vec3(0, 1, 0);
    public final Yasha who;
    protected Scene scene;
    protected int phase, move;
    private long moveAt = Long.MIN_VALUE;
    private boolean closed;

    protected Butai(Yasha who) {
        this.who = who;
    }

    // ---- 舞台が書くもの

    /** 場面が変わった。late=始まってからの tick */
    protected void scene(Scene s, int late) {}

    protected void phase(int n) {}

    /** 芸が始まった（0 は素に戻った） */
    protected void move(int m, int late) {}

    /** 体力の帯を出してよいか */
    protected boolean obi() {
        return scene == Scene.FIGHT || scene == Scene.SHIFT || scene == Scene.BOW;
    }

    protected void tick() {}

    /** 消えた・遠ざかった */
    protected void close() {}

    // ---- 仕組み

    final void step() {
        Scene s = who.scene();
        if (s != scene) {
            scene = s;
            scene(s, (int) Math.max(0, who.sceneAge()));
        }
        if (who.phase() != phase) {
            phase = who.phase();
            phase(phase);
        }
        if (who.moveAt() != moveAt || who.move() != move) {
            moveAt = who.moveAt();
            move = who.move();
            move(move, (int) Math.max(0, who.moveAge()));
        }
        tick();
    }

    protected final boolean alive() {
        return !who.isRemoved();
    }

    final void end() {
        if (!closed) close();
        closed = true;
    }

    // ---- 道具

    /** 自分がこの場の相手か、そのすぐそばにいるか。画面の演出を出してよい */
    protected boolean mine() {
        LocalPlayer p = Minecraft.getInstance().player;
        return p != null && !p.isSpectator() && p.position().distanceToSqr(who.home()) < 40 * 40;
    }

    protected FxContext fx(Vec3 at, Vec3 dir) {
        Entity foe = who.foe();
        return new FxContext(new FxPayload(NkId.of("yasha"), at, dir, at, 1, -1, who.getId(), foe == null ? -1 : foe.getId(), who.getRandom().nextInt(), new float[0]));
    }

    protected static float partial() {
        return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
    }

    protected Vec3 feet() {
        return who.getPosition(partial());
    }

    protected Vec3 forward() {
        return Vec3.directionFromRotation(0, Mth.rotLerp(partial(), who.yBodyRotO, who.yBodyRot));
    }

    /** 夜叉から見た場所。right=夜叉の右 up=足元から fwd=前 */
    protected Vec3 at(double right, double up, double fwd) {
        Vec3 f = forward();
        return feet().add(f.scale(fwd)).add(-f.z * right, up, f.x * right);
    }

    protected void sound(String id, float volume, float pitch) {
        NkSounds.play(who.level(), who.position().add(0, 1.2, 0), id, volume, pitch);
    }
}
