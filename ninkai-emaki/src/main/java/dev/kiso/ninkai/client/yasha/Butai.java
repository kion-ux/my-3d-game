package dev.kiso.ninkai.client.yasha;

import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.entity.yasha.Migaru;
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

    /** 見ている者の足を止めるか（捕まっている間など）。腕は動く */
    protected boolean binds() {
        return false;
    }

    /** 体力の帯を出してよいか */
    protected boolean obi() {
        return scene == Scene.FIGHT || scene == Scene.SHIFT || scene == Scene.BOW;
    }

    /** この夜叉の色（主・明・暗）。題字、目元のカットイン、残像の色になる */
    protected Sakuga.Iro iro() {
        return new Sakuga.Iro(0x6A7488, 0xE4ECF4, 0x12141C);
    }

    /** 身のこなしの踏み切りと着地。元は足元のブロックの色の土煙。水の上や雪の上の夜叉は、ここを替える */
    protected void kick(FxContext c, Vec3 at, float k) {
        MigaruFx.tsuchi(this, c, at, k);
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
            if (Migaru.is(move)) MigaruFx.play(this, move, (int) Math.max(0, who.moveAge()));
            move(move, (int) Math.max(0, who.moveAge()));
        }
        tick();
    }

    public final boolean alive() {
        return !who.isRemoved();
    }

    final void end() {
        if (!closed) close();
        closed = true;
    }

    /** 今の芸 */
    public final int now() {
        return move;
    }

    /** 芸が始まって t tick を過ぎたか */
    public final boolean moved(int t) {
        return who.moveAge() >= t;
    }

    // ---- 道具

    /** 自分がこの場の相手か、そのすぐそばにいるか。画面の演出を出してよい */
    public boolean mine() {
        LocalPlayer p = Minecraft.getInstance().player;
        return p != null && !p.isSpectator() && p.position().distanceToSqr(who.home()) < 40 * 40;
    }

    public FxContext fx(Vec3 at, Vec3 dir) {
        Entity foe = who.foe();
        return new FxContext(new FxPayload(NkId.of("yasha"), at, dir, at, 1, -1, who.getId(), foe == null ? -1 : foe.getId(), who.getRandom().nextInt(), new float[0]));
    }

    protected static float partial() {
        return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
    }

    public Vec3 feet() {
        return who.getPosition(partial());
    }

    public Vec3 forward() {
        return Vec3.directionFromRotation(0, Mth.rotLerp(partial(), who.yBodyRotO, who.yBodyRot));
    }

    /** 夜叉から見た場所。right=夜叉の右 up=足元から fwd=前 */
    public Vec3 at(double right, double up, double fwd) {
        Vec3 f = forward();
        return feet().add(f.scale(fwd)).add(-f.z * right, up, f.x * right);
    }

    public void sound(String id, float volume, float pitch) {
        NkSounds.play(who.level(), who.position().add(0, 1.2, 0), id, volume, pitch);
    }

    /** 挑む者の手の中で、果たし状が端から燃えていく */
    protected FxContext burnLetter(net.minecraft.world.entity.player.Player by) {
        Vec3 f = Vec3.directionFromRotation(0, by.getYRot()), at = by.position().add(f.scale(0.9)).add(0, 1.25, 0);
        FxContext c = fx(at, UP);
        FxStyle kami = FxStyle.tile("nuno", "noise").ramp(FxRamp.stops(0F, 0x2A1408, 0.18F, 0xC24A18, 0.30F, 0x8A7A62, 0.6F, 0xD8CDB4, 1F, 0xF4EEDF)).glow(0.10F).uvA(1, 1).uvB(1.4F, 1.8F).edge(0.03F, 0.03F).edgeSoft(0.15F).lit(0.4F).soft(0);
        float yaw = by.getYRot();
        c.draw(28, (d, t, a) -> {
            float rise = 0.55F * CoreCurve.out(t), sway = Mth.sin(a * 0.16F) * 0.10F, gone = CoreCurve.clamp((a - 3) / 22F);
            d.at(at.add(sway, rise, 0)).rotY(180 - yaw + 14 * Mth.sin(a * 0.12F)).rotX(-12 + 16 * t).cloth(kami, 8, 14, (u, v, q) -> {
                q.set((u - 0.5F) * 0.26F, (v - 0.5F) * 0.58F, 0.05F * Mth.sin(v * 5 + a * 0.25F) + 0.04F * u);
                float edge = gone * 1.35F - v * 0.9F + 0.12F * Mth.sin(u * 9 + v * 4);
                q.erode = Mth.clamp(edge * 2.2F, 0, 1);
                q.heat = 1.0F - 0.8F * Mth.clamp(1 - Math.abs(edge - 0.02F) * 7, 0, 1);
            });
        });
        c.emit("fire_ember").ramp(FxRamp.FIRE).glow(0.8F).bloom(0.6F).at(at.add(0, 0.3, 0)).box(0.12F, 0.28F, 0.05F).upward(30).speed(0.01F, 0.05F).turbulence(0.012F, 0.8F).gravity(-0.002F).drag(0.96F).life(16, 40).size(0.012F, 0.03F).playSpeed().rate(2.4F, 23);
        c.light(4, 0xFF9A4A, 0.9F, 26);
        sound("yasha.hataki", 1, 1);
        return c;
    }
}
