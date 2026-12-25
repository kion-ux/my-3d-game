package dev.kiso.ninkai.client.item.gaitou;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.anim.rig.Rig;
import dev.kiso.ninkai.client.anim.fp.FirstPerson;
import dev.kiso.ninkai.client.cloth.ClothSheet;
import dev.kiso.ninkai.client.cloth.ViewCloth;
import dev.kiso.ninkai.client.model.NkClock;
import dev.kiso.ninkai.item.gaitou.Gaitou;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** 滑空中、画面の左右の端で風をはらむ翼の内側（裏地）。腕に縁を持たせ、上へふくらませる */
final class ViewWing {
    private static final int COLS = 4, ROWS = 5;
    private static final float SPAN = 6.2F, RISE = 11.5F;
    private static final ViewCloth[] CLOTH = {sheet(1), sheet(-1)};
    private static final float[] MEM = new float[12];
    private static final double[] AT = {Double.NaN, Double.NaN};
    private static final Matrix4f VIEW = new Matrix4f(), ARM = new Matrix4f();
    private static final Vector3f P = new Vector3f(), ALONG = new Vector3f(), UP = new Vector3f();

    private ViewWing() {}

    private static ViewCloth sheet(int side) {
        float[][] pins = new float[COLS][];
        for (int c = 0; c < COLS; c++) pins[c] = new float[] {side * SPAN * c, 0, 0};
        float a = 0.5F + side * 0.5F * 0.50F, b = 0.5F + side * 0.5F * 0.02F;
        return new ViewCloth(ClothSheet.of("view", pins, ROWS, RISE).uv(a, 0.25F, b, 0.5F, a, 0.75F, b, 1F).thick(0.22F, 0.36F).fine(9).phase(side > 0 ? 0F : 1.7F).weight(0.55F));
    }

    static void init() {
        FirstPerson.LAYERS.add(ViewWing::draw);
    }

    private static void draw(LocalPlayer p, int hand, PoseStack pose, MultiBufferSource buffers, int light, float partial) {
        if (!Gaitou.worn(p) || !FirstPerson.arm(hand, ARM)) return;
        double now = NkClock.now();
        float dt = Double.isNaN(AT[hand]) ? 9F : (float) (now - AT[hand]) / 20F;
        AT[hand] = now;
        if (dt < 0F || dt > 0.6F) {
            CLOTH[hand].reset();
            if (hand == 0) MEM[GaitouCloth.OPEN] = MEM[GaitouCloth.OPEN_V] = 0F;
            dt = 0.001F;
        }
        if (hand == 0) GaitouCloth.feel(p, MEM, Math.max(dt, 0.0001F));
        float open = MEM[GaitouCloth.OPEN];
        if (open < 0.03F) {
            CLOTH[hand].reset();
            return;
        }
        int side = hand == 0 ? 1 : -1;
        // 今の描き先は「手首の骨」。視点の座標へ戻す
        ARM.translate(0F, -Rig.LOWER, 0F).invert();
        pose.last().pose().mul(ARM, VIEW).scale(1F / 16F);
        FirstPerson.arm(hand, ARM);
        ARM.transformDirection(ALONG.set(0F, 1F, 0F)).normalize();
        float in = MEM[GaitouCloth.BANK] * side, flare = MEM[GaitouCloth.FLARE];
        // 曲がる内側の翼は起き、外側は寝る
        UP.set(side * (0.34F - 0.20F * in), 0.90F + 0.10F * in, 0.18F + 0.16F * flare).normalize();
        ViewCloth q = CLOTH[hand];
        for (int c = 0; c < COLS; c++) {
            at(P, c);
            q.pin(c, P);
            for (int r = 1; r < ROWS; r++) {
                float s = r / (float) (ROWS - 1), up = RISE * s * Math.min(1.1F, open) * (c == 0 ? 0.80F : 1F);
                at(P, c).add(UP.x * up, UP.y * up, UP.z * up).add(side * 1.6F * Mth.sin(Mth.PI * s) * open, 0F, (c == 0 ? 2.6F : 0F) * s);
                q.goal(c, r, P, 0.09F - 0.045F * s);
            }
        }
        Vec3 v = p.getDeltaMovement();
        float speed = (float) Math.min(30, v.length() * 20);
        q.step(dt, side * 0.8F, 2.2F + 3F * Math.max(0F, flare), 3F + speed * 0.42F);
        q.draw(VIEW, buffers, GaitouCloth.texture(p), GaitouCloth.glow(p), 0.75F + speed / 80F, (float) (now * 0.12 % (Math.PI * 200)), light);
    }

    /** 腕に沿った留め所。腕の先から肘の外へ */
    private static Vector3f at(Vector3f out, int c) {
        ARM.transformPosition(out.set(0F, -Rig.LOWER - 2.2F + SPAN * c, 0F)).mul(16F);
        return out.add(0F, 2.1F, 0F);
    }
}
