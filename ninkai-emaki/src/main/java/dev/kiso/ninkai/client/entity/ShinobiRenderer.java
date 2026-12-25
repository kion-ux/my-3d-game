package dev.kiso.ninkai.client.entity;

import dev.kiso.ninkai.client.anim.body.BodyMoves;
import dev.kiso.ninkai.client.anim.clip.ClipLibrary;
import dev.kiso.ninkai.client.model.NkHumanoidRenderer;
import dev.kiso.ninkai.client.model.NkLocomotion;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.combat.clash.Kimete;
import dev.kiso.ninkai.combat.melee.MeleeStyle;
import dev.kiso.ninkai.combat.melee.MeleeStyles;
import dev.kiso.ninkai.core.NkAttachments;
import dev.kiso.ninkai.entity.Shinobi;
import dev.kiso.ninkai.jutsu.CastState;
import dev.kiso.ninkai.util.NkId;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BowItem;

/** 人型の敵。姿は {@link #model}（同僚の担当）、動きと印・術の構えはここ */
final class ShinobiRenderer extends NkHumanoidRenderer<Shinobi> {
    /** 詠唱の構えの、いま流している物 */
    private static final class Casting {
        CastState.Phase phase = CastState.Phase.NONE;
        int serial = -1;
        @Nullable String clip;
    }

    private final Map<Shinobi, Casting> casts = new WeakHashMap<>();

    ShinobiRenderer(EntityRendererProvider.Context c) {
        super(c, "npc/kari_kokujou");
    }

    /** 誰がどの姿か。装いの部品ができるまでの仮の人 */
    static String model(Shinobi e) {
        return "npc/kari_" + e.typeId().getPath();
    }

    @Override
    protected ResourceLocation modelId(Shinobi e) {
        return NkId.of(model(e));
    }

    private static String family(Shinobi e) {
        MeleeStyle s = MeleeStyles.of(e);
        return s == MeleeStyles.KUNAI ? "tanto" : s == MeleeStyles.HEAVY ? "oomono" : s == MeleeStyles.SPEAR ? "yari" : s.armed ? "sword" : "gou";
    }

    private static boolean fighting(Shinobi e) {
        return e.mood() == Shinobi.Mood.FIGHT || e.mood() == Shinobi.Mood.WARY && e.notice() > 0.6F;
    }

    @Override
    protected void setup(Shinobi e, NkModelInstance m) {
        super.setup(e, m);
        NkLocomotion l = m.animator.locomotion();
        posture(l, e, "teki_suwaru", Shinobi.Posture.SIT);
        posture(l, e, "teki_togu", Shinobi.Posture.WHET);
        posture(l, e, "teki_miharu", Shinobi.Posture.WATCH);
        posture(l, e, "teki_neru", Shinobi.Posture.SLEEP);
        for (String f : new String[] {"tanto", "sword", "oomono", "yari", "gou"}) {
            String clip = "player/" + f + "_kamae";
            if (ClipLibrary.has(NkId.of(clip))) l.when(clip, s -> fighting(e) && s.onGround && Math.abs(s.speed) < 0.035F && Math.abs(s.strafe) < 0.035F && !(e.getMainHandItem().getItem() instanceof BowItem) && family(e).equals(f));
        }
    }

    private static void posture(NkLocomotion l, Shinobi e, String clip, Shinobi.Posture p) {
        if (ClipLibrary.has(NkId.of("player/" + clip))) l.when("player/" + clip, s -> e.posture() == p);
    }

    @Override
    protected void animate(Shinobi e, NkModelInstance m, float partial) {
        CastState st = e.getExistingDataOrNull(NkAttachments.CAST);
        Casting c = casts.computeIfAbsent(e, k -> new Casting());
        CastState.Phase ph = st == null || !e.isAlive() || Kimete.inside(e) ? CastState.Phase.NONE : st.phase;
        int i = ph == CastState.Phase.SIGNS ? st.signIndex() : -1;
        if (i >= 0 && i < st.signs.size()) m.animator.humanoid().sign(st.signs.get(i), st.ticksPerSign);
        else m.animator.sign(null);
        if (ph == c.phase && (st == null || st.serial == c.serial)) return;
        if (ph != CastState.Phase.NONE && ph != CastState.Phase.SIGNS && st.jutsu != null) {
            String pose = st.jutsu.pose();
            boolean hold = ph != CastState.Phase.RELEASE;
            String name = hold && has(pose + "_hold") ? pose + "_hold" : has(pose) ? pose : hold ? "cast_palm_hold" : "cast_palm";
            if (c.clip != null && !c.clip.equals(name)) m.animator.stop(c.clip);
            m.animator.play(name, 1F);
            c.clip = name;
        } else if (c.clip != null && c.phase != CastState.Phase.RELEASE) {
            m.animator.stop(c.clip);
            c.clip = null;
        }
        c.phase = ph;
        c.serial = st == null ? -1 : st.serial;
    }

    private static boolean has(String clip) {
        return ClipLibrary.has(NkId.of("player/" + clip));
    }
}
