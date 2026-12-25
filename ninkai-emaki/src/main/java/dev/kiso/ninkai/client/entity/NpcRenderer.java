package dev.kiso.ninkai.client.entity;

import dev.kiso.ninkai.client.entity.look.PeopleModels;
import dev.kiso.ninkai.client.model.NkClock;
import dev.kiso.ninkai.client.model.NkHumanoidRenderer;
import dev.kiso.ninkai.client.model.NkLocomotion;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.entity.look.Dressed;
import dev.kiso.ninkai.entity.look.NpcLook;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

/**
 * 見た目を {@link NpcLook} で持つ人の描画。里人から大将まで、これ1つで足りる。立つ・歩く・戦う動きは {@link NkHumanoidRenderer}、
 * まばたき・怒り・痛みの顔、腰の曲がり、背丈、抜いた刀の鞘はここが受け持つ。
 * <pre>{@code
 * e.registerEntityRenderer(NkEntities.SATOBITO.get(), NpcRenderer::new);
 * }</pre>
 * 役ごとの違いは {@link #look}（戦い方の構え）・{@link #mood}（顔）・{@code idleClip} などを上書きする。
 */
public class NpcRenderer<T extends LivingEntity & Dressed> extends NkHumanoidRenderer<T> {
    /** 顔の表情 */
    public enum Mood {
        NORMAL("face_normal"), BLINK("face_blink"), ANGRY("face_angry"), HURT("face_hurt");

        final String bone;

        Mood(String bone) {
            this.bone = bone;
        }
    }

    private static final Mood[] MOODS = Mood.values();

    public NpcRenderer(EntityRendererProvider.Context context) {
        super(context, "people/none");
    }

    @Override
    protected ResourceLocation modelId(T entity) {
        return PeopleModels.model(entity.npcLook());
    }

    /** 今の表情。怒るのは敵を狙っている間（{@link Mob#isAggressive}） */
    protected Mood mood(T entity, float partial) {
        if (entity.hurtTime > 0) return Mood.HURT;
        if (entity.isSleeping() || entity.deathTime > 0) return Mood.BLINK;
        // 3〜6秒に一度、2tick だけ閉じる。ときどき続けて2回
        int beat = 60 + (entity.getId() * 31 & 63), t = Math.floorMod(entity.tickCount + entity.getId() * 17, beat);
        if (t < 2 || t >= 5 && t < 7 && (entity.tickCount / beat + entity.getId()) % 4 == 0) return Mood.BLINK;
        return entity instanceof Mob m && m.isAggressive() ? Mood.ANGRY : Mood.NORMAL;
    }

    /** 身構えているか。この間は {@link #guardClip}、そうでなければ {@link #idleClip} で立つ */
    protected boolean guarding(T entity) {
        return entity instanceof Mob m && m.isAggressive();
    }

    /** 構え */
    protected String guardClip(T entity) {
        ItemStack held = entity.getMainHandItem();
        return held.is(ItemTags.SWORDS) ? "player/idle_ninja_katana" : held.is(ItemTags.AXES) ? "player/idle_ninja_oomono" : "player/idle_ninja";
    }

    /** ふだんの立ち姿。見た目から、人ごとに決まった1つを選ぶ */
    @Override
    protected String idleClip(T entity) {
        return "player/" + rest(entity.npcLook(), entity.getUUID().hashCode() >>> 3);
    }

    private static final String[] LOAD = {"gear/backpack", "gear/basket", "gear/firewood", "gear/furoshiki", "gear/scroll_big", "gear/insect", "gear/sword", "gear/oodachi", "gear/kodachi", "gear/pouch_back", "outer/cape", "outer/mino", "outer/kappa"};

    private static String rest(NpcLook l, int pick) {
        boolean soldier = false, back = false;
        for (String p : l.parts) {
            soldier |= p.startsWith("armor/") || p.startsWith("gear/sword") || p.equals("arm/kote") || p.equals("leg/suneate") || p.startsWith("mask/");
            for (String b : LOAD) back |= p.startsWith(b);
        }
        String[] of = soldier ? new String[] {"idle_ninja_yasumi", "idle_ninja_yasumi", "hito_tatsu", back ? "hito_koshite" : "hito_ushirode"}
            : l.who.child() ? new String[] {"hito_tatsu", "hito_koshite", back ? "hito_tatsu" : "hito_ushirode"}
            : l.who.old() ? new String[] {back ? "hito_tatsu" : "hito_ushirode", "hito_tatsu", "hito_tamoto"}
            : l.who.female() ? new String[] {"hito_tamoto", "hito_tamoto", "hito_tatsu", "hito_koshite"}
            : new String[] {"hito_tatsu", "hito_koshite", "idle_ninja_yasumi", back ? "hito_tatsu" : "hito_ushirode", "hito_tamoto"};
        return of[Math.floorMod(pick, of.length)];
    }

    @Override
    protected void idle(T entity, NkLocomotion loco) {
        float start = Math.floorMod(entity.getUUID().hashCode(), 300);
        for (String c : new String[] {"player/idle_ninja_oomono", "player/idle_ninja_katana", "player/idle_ninja"}) loco.idle(c, start, s -> guarding(entity) && guardClip(entity).equals(c));
        loco.idle(idleClip(entity), start, null);
    }

    @Override
    protected void setup(T entity, NkModelInstance m) {
        super.setup(entity, m);
        float stoop = entity.npcLook().stoop;
        if (stoop <= 0F) return;
        m.animator.add((model, motion, time, dt) -> { // 腰から前へ倒し、顔は起こす
            model.rotate(model.bone("torso"), -stoop * 0.55F, 0F, 0F);
            model.rotate(model.bone("chest"), -stoop * 0.45F, 0F, 0F);
            model.rotate(model.bone("head"), stoop * 0.85F, 0F, 0F);
            model.rotate(model.bone("arm_r"), stoop * 0.7F, 0F, 0F);
            model.rotate(model.bone("arm_l"), stoop * 0.7F, 0F, 0F);
        });
    }

    @Override
    protected void animate(T entity, NkModelInstance m, float partial) {
        Mood now = mood(entity, partial);
        for (Mood o : MOODS) m.visible(o.bone, o == now);
        boolean armed = entity.getMainHandItem().is(ItemTags.SWORDS);
        m.visible("sword_hilt", !armed); // 抜いていれば鞘だけ残る
    }

    /** このフレームと前のフレームに描いた人の数。人混みでは、近くの人だけ布と髪を揺らす */
    private static int frame, crowd, counting;

    @Override
    protected double springRange(T entity) {
        if (frame != NkClock.frame()) {
            frame = NkClock.frame();
            crowd = counting;
            counting = 0;
        }
        counting++;
        return crowd < 16 ? 40 : crowd < 36 ? 24 : 15;
    }

    @Override
    protected void root(T entity, NkModelInstance m, float partial, Matrix4f out) {
        super.root(entity, m, partial, out);
        out.scaleLocal(entity.npcLook().height);
    }

    @Override
    protected float getShadowRadius(T entity) {
        NpcLook l = entity.npcLook();
        return super.getShadowRadius(entity) * Mth.clamp(l.height, 0.5F, 1.6F);
    }
}
