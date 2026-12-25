package dev.kiso.ninkai.client.anim.human;

import dev.kiso.ninkai.client.anim.clip.Clip;
import dev.kiso.ninkai.client.anim.clip.ClipLibrary;
import dev.kiso.ninkai.client.anim.rig.Pose;
import dev.kiso.ninkai.client.anim.rig.Rig;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 両手で扱う得物の持ち方。登録した物を利き手に持っている間は、忍モードの外でもこの構えになり、もう片方の手は柄を握って離さない。
 * <pre>{@code
 * Wield.register(new Wield(HidenStyle.SUMIZOME::is).stance("fude_kamae").run("fude_run").grip(8F).seal("fude_in"));
 * }</pre>
 * もう片方の手は骨 {@code item_l}（利き手が左なら {@code item_r}）の <b>scl の x</b> で離せる: 1=柄を握る、0=クリップに書いた腕のまま。
 * 一人称では {@code fp.r.item} が、拳に対する得物の傾き。左手は自動で柄に付く。
 */
public final class Wield {
    private static final List<Wield> ALL = new ArrayList<>();

    private final Predicate<ItemStack> match;
    String stance = "idle_ninja", run = "ninja_run";
    /** 印の代わりに得物で切る動き（ループ）。null=手で結ぶ */
    @Nullable String seal;
    /** 滑り込みの動き（ループ）。null=素手と同じ */
    @Nullable String slide;
    /** 利き手の握りから、もう片方の握りまで（px, +=石突き側） */
    float grip = 8F;

    public Wield(Predicate<ItemStack> match) {
        this.match = match;
    }

    public Wield stance(String clip) {
        stance = clip;
        return this;
    }

    public Wield run(String clip) {
        run = clip;
        return this;
    }

    public Wield seal(String clip) {
        seal = clip;
        return this;
    }

    public Wield slide(String clip) {
        slide = clip;
        return this;
    }

    public Wield grip(float px) {
        grip = px;
        return this;
    }

    public static void register(Wield w) {
        ALL.add(w);
    }

    @Nullable
    public static Wield of(LivingEntity who) {
        ItemStack s = who.getMainHandItem();
        if (s.isEmpty()) return null;
        for (Wield w : ALL) if (w.match.test(s)) return w;
        return null;
    }

    @Nullable
    static Clip clip(@Nullable String name) {
        return name == null ? null : ClipLibrary.get(NkId.of("player/" + name));
    }

    // ------------------------------------------------------------ もう片方の手

    private static final Vector3f G = new Vector3f(), D = new Vector3f(), T = new Vector3f();
    private static final Quaternionf Q = new Quaternionf(), R = new Quaternionf();

    /**
     * 解き終えた姿勢から、柄の上の点へもう片方の腕を伸ばす目標を作る。このあともう一度 solve する。
     *
     * @param lead 得物を持つ手 0=右 1=左
     */
    void reach(Pose p, int lead, float w) {
        int hand = lead == 0 ? Rig.HAND_R : Rig.HAND_L, fore = hand - 1, other = 1 - lead, shoulder = lead == 0 ? Rig.ARM_L : Rig.ARM_R;
        float side = other == 0 ? 1F : -1F;
        // 握り = 拳の中心。得物の軸は拳の向きだけで決まる（PlayerPoser#toHand と同じ）
        p.wrot[fore].transform(G.set(0F, -1.8F, 0F)).add(p.wpos[hand]);
        p.wrot[hand].transform(T.set(0F, 0F, grip)).add(G);
        // 前腕は、肩の外側の下にある肘から柄へ向かう
        p.wrot[Rig.CHEST].transform(D.set(side * 2.6F, -5.5F, 1.4F)).add(p.wpos[shoulder]);
        D.sub(T).normalize();
        Quaternionf inv = p.wrot[Rig.CHEST].conjugate(Q);
        inv.transform(D);
        T.sub(p.wpos[Rig.CHEST]);
        inv.transform(T).sub(0F, Pose.ANCHOR_Y - 18F, Pose.ANCHOR_Z);
        along(D, R);
        // 腕の先の面が柄を少し越えるまで（握り込む）
        T.fma(Rig.HAND - 1.1F, D);
        float before = p.ikWeight[other];
        p.ikPos[other].lerp(T, before < 0.001F ? 1F : w);
        p.ikRot[other].slerp(R, before < 0.001F ? 1F : w);
        p.ikAim[other] = before + (1F - before) * w;
        p.ikWeight[other] = before + (1F - before) * w;
    }

    /** 一人称。利き手の腕と得物の傾きから、もう片方の腕を置く */
    void reach(FpFrame f, int lead, float w) {
        int o = 1 - lead;
        float side = o == 0 ? 1F : -1F;
        f.rot[lead].transform(G.set(0F, -1.8F, 0F)).add(f.pos[lead]);
        f.rot[lead].mul(f.item[lead], Q).transform(T.set(0F, 0F, grip)).add(G);
        D.set(side * 12.5F, -17F, -4.5F).sub(T).normalize();
        along(D, R);
        T.fma(Rig.HAND - 1.1F, D);
        f.pos[o].lerp(T, w);
        f.rot[o].slerp(R, w);
        f.busy[o] += (1F - f.busy[o]) * w;
    }

    /** +Y が d（手→肘）を向き、甲が上になる向き */
    private static void along(Vector3f d, Quaternionf out) {
        Vector3f z = new Vector3f(1F, 0F, 0F).cross(d);
        if (z.lengthSquared() < 1.0e-4F) z.set(0F, 0F, 1F);
        z.normalize();
        out.setFromNormalized(new Matrix3f(new Vector3f(d).cross(z), d, z));
    }
}
