package dev.kiso.ninkai.client.model;

import dev.kiso.ninkai.client.anim.body.BodyMoves;
import dev.kiso.ninkai.client.anim.clip.ClipLibrary;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

/**
 * 人型NPC用の土台。FORMATS §2 の骨名を守ったモデルなら、これを継ぐだけで立つ・歩く・走る・座る・泳ぐ・首を振る・武器を持つ・印を結ぶ が動く。
 * プレイヤーと同じ {@code nk_anims/player/*.json} がそのまま使え、無い動きは {@link NkGait} の手続きで補う。
 * <pre>{@code
 * public final class NinjaRenderer extends NkHumanoidRenderer<NinjaNpc> {
 *     public NinjaRenderer(EntityRendererProvider.Context c) { super(c, "npc/kokujo_a"); }
 *     protected void animate(NinjaNpc e, NkModelInstance m, float partial) {
 *         m.tint("cloth", e.clothColor());
 *         m.animator.sign(e.currentSign());   // null で解く
 *     }
 * }
 * }</pre>
 */
public class NkHumanoidRenderer<T extends LivingEntity> extends NkEntityRenderer<T> {
    public NkHumanoidRenderer(EntityRendererProvider.Context context, String model) {
        super(context, model, 0.5F);
        this.modelScale = 0.9375F; // バニラの人型と同じ背丈
    }

    /** 走りに使うクリップ。勢力ごとに走り方を変えたい時に上書きする */
    protected String runClip(T entity) {
        return "player/ninja_run";
    }

    /** 立ち姿 */
    protected String idleClip(T entity) {
        return "player/idle_ninja";
    }

    /** 体つき。得物を振る並の兵なら HEI、屍なら SHIKABANE（振り・振りかぶり・立ち姿まで付く）。忍は SHINOBI */
    protected BodyMoves.Look look(T entity) {
        return BodyMoves.Look.SHINOBI;
    }

    /** 立ち姿の並べ方。相手を狙う間だけ構えるなど、何通りも持たせたい時に上書きする */
    protected void idle(T entity, NkLocomotion loco) {
        String idle = idleClip(entity);
        if (ClipLibrary.has(NkId.of(idle))) loco.idle(idle);
    }

    @Override
    protected void setup(T entity, NkModelInstance m) {
        m.animator.look(look(entity));
        String run = runClip(entity);
        NkLocomotion loco = m.animator.locomotion();
        idle(entity, loco);
        // 走りの基準は 0.3ブロック/tick。それより速い/遅い分は再生速度で吸収する
        if (ClipLibrary.has(NkId.of(run))) {
            loco.whenMoving(run, ClipLibrary.get(NkId.of(run)).length * 0.3F, s -> !(run.equals("player/ninja_run") && NkHumanoidPose.moving(m)) && !s.sitting && !s.inWater && s.onGround && Mth.abs(s.speed) > 0.2F * s.scale);
        }
        m.animator.add(new NkGait(!loco.isEmpty()));
    }
}
