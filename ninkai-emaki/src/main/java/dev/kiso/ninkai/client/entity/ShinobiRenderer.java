package dev.kiso.ninkai.client.entity;

import dev.kiso.ninkai.client.anim.clip.ClipLibrary;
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
import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.gui.kit.InkFont;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BowItem;

/** 人型の敵。姿と顔は {@link NpcRenderer}、動きと印・術の構え・術名の札はここ */
final class ShinobiRenderer extends NpcRenderer<Shinobi> {
    /** 詠唱の構えの、いま流している物 */
    private static final class Casting {
        CastState.Phase phase = CastState.Phase.NONE;
        int serial = -1;
        @Nullable String clip;
    }

    private final Map<Shinobi, Casting> casts = new WeakHashMap<>();

    ShinobiRenderer(EntityRendererProvider.Context c) {
        super(c);
    }

    /** 術名の札。印を結び始めたら、頭上に筆で現れる。何が来るかを、放たれる前に読める */
    @Override
    public void render(Shinobi e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        super.render(e, yaw, partial, pose, buffers, light);
        CastState st = e.getExistingDataOrNull(NkAttachments.CAST);
        if (st == null || st.jutsu == null || !st.active() || !e.isAlive() || e.isInvisible() || e.distanceToSqr(entityRenderDispatcher.camera.getPosition()) > 40 * 40) return;
        float far = Mth.clamp((float) Math.sqrt(e.distanceToSqr(entityRenderDispatcher.camera.getPosition())) / 8F, 0.55F, 3F), s = 0.02F * far;
        Component name = st.jutsu.fullName().withStyle(Style.EMPTY.withFont(InkFont.MIDASHI.id));
        pose.pushPose();
        // 印の一字は頭の真上に出るので、札はその上
        pose.translate(0, e.getBbHeight() + 0.95 + 0.16 * far, 0);
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        pose.scale(s, -s, s);
        int rgb = st.jutsu.school().main;
        int ink = 0xFF000000 | FxRamp.mix(rgb, 0xFFF6E2, 0.55F);
        getFont().drawInBatch8xOutline(name.getVisualOrderText(), -getFont().width(name) / 2F, 0, ink, 0xFF14100F, pose.last().pose(), buffers, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    /** 煙に消えて留守の間は描かない */
    @Override
    public boolean shouldRender(Shinobi e, net.minecraft.client.renderer.culling.Frustum f, double x, double y, double z) {
        return !(e instanceof dev.kiso.ninkai.sato.Jumin j && j.away()) && super.shouldRender(e, f, x, y, z);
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
        posture(l, e, "teki_yaku", Shinobi.Posture.GRILL);
        posture(l, e, "teki_ikou", Shinobi.Posture.TALK);
        posture(l, e, "teki_kikimimi", Shinobi.Posture.LISTEN);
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
        super.animate(e, m, partial);
        CastState st = e.getExistingDataOrNull(NkAttachments.CAST);
        Casting c = casts.computeIfAbsent(e, k -> new Casting());
        CastState.Phase ph = st == null || !e.isAlive() || Kimete.inside(e) ? CastState.Phase.NONE : st.phase;
        int i = ph == CastState.Phase.SIGNS ? st.signIndex() : -1;
        if (i >= 0 && i < st.signs.size()) m.animator.sign(st.signs.get(i), st.ticksPerSign);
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
