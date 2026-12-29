package dev.kiso.ninkai.client.keshin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.camera.CameraCinematic;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.keshin.Kata.Ch;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.keshin.Furi;
import dev.kiso.ninkai.keshin.Keshin;
import dev.kiso.ninkai.keshin.KeshinState;
import dev.kiso.ninkai.keshin.KeshinState.Phase;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 化身の踊り手ひとり。まとっている者に付いて舞い、面と衣だけで芝居をする。
 * 1tick に1度、振付 → ばね → 骨組み → 布 の順に進め、描く時は前後の2つの姿の間をつなぐ。
 */
final class Odori extends FxNode {
    /** 面の大きさ（顔の幅の半分 = 0.78 ブロック） */
    static final float MEN = 0.78F;
    /** これより遠い踊り手は、布の割りを粗くする */
    private static final double NEAR = 30, FAR = 56;
    final LivingEntity who;
    final Keshin kind;
    private final Mai mai;
    private final Kata.Spring spring = new Kata.Spring();
    private final float[] goal = new float[Kata.N], pose = new float[Kata.N];
    final Hone hone = new Hone(), now = new Hone();
    final Koromo koromo;
    final Hashira nari;

    // ---- 足元と向き。前の tick と今の tick
    private Vec3 root = Vec3.ZERO, rootO = Vec3.ZERO, rootV = Vec3.ZERO, rootVO = Vec3.ZERO;
    private float yaw, yawO, turnRate;
    private Vec3 wasAt;
    private float floor;

    // ---- いまの芝居
    private Phase phase = Phase.OPEN;
    private Furi act = Furi.NONE;
    private long actAt;
    private float actYaw;
    private int actAge = 99, guardAge, idle, shigusa = -1, shigusaAge;
    private float guard, gazeYaw, gazePitch, gaze;
    /** 顕現の始まりからの tick、舞納めの始まりからの tick、衣が落ち始めてからの tick（まだなら負） */
    int openAge, maiAge = -1, fallAge = -1;
    int openTicks = 104;
    /** 面が割れて離れる量 0..1、面の焼け具合、衣の焼け具合 */
    float split, maskBurn = 1;
    final float[] burn = {1, 1, 1, 1, 1, 1, 1, 1};
    float propBurn = 1, power;
    boolean fromHem;
    @Nullable private Hirogari show;
    final int seed;

    Odori(LivingEntity who, KeshinState s) {
        super(-1);
        this.who = who;
        kind = s.kind();
        mai = Mai.of(kind);
        seed = who.getId();
        nari = Hashira.of(this);
        koromo = new Koromo(kind);
        hone.girth = now.girth = Koromo.cut(kind).wide();
        yaw = yawO = who.getYRot();
        root = rootO = target(mine() && first());
        wasAt = who.position();
        System.arraycopy(mai.stand, 0, goal, 0, Kata.N);
        spring.settle(goal);
        hone.set(goal, yaw);
        koromo.floor = floor = (float) (ground() - root.y);
        koromo.sew(hone, hone.yaw);
        koromo.place(hone, hone.yaw, 0);
        openTicks = Math.max(1, s.openTicks());
        openAge = s.phase() == Phase.OPEN ? (int) (who.level().getGameTime() - s.since()) : 9999;
        if (s.phase() == Phase.OPEN && openAge < openTicks - 6) show = new Hirogari(this, openTicks);
        else {
            java.util.Arrays.fill(burn, 0);
            maskBurn = propBurn = 0;
            power = 1;
            openAge = 9999;
        }
        LoopSound.follow(who, kind == Keshin.HIOUGI ? "keshin.mai_loop" : "keshin." + kind.id + ".mai_loop", 0.55F, () -> alive() && fallAge < 0).fade(30, 24).swell(() -> power * (0.6 + 0.4 * Math.min(1, rootV.length() * 3)));
    }

    boolean mine() {
        return who == Minecraft.getInstance().player;
    }

    static boolean first() {
        return Minecraft.getInstance().options.getCameraType().isFirstPerson();
    }

    /** 自分の目で見ている踊り手か（化身の目から世界を見る） */
    boolean eyes() {
        return mine() && first();
    }

    // ------------------------------------------------------------ 立つ所

    /** 術者の左へ離れて立つ。後ろから見ても、術者と敵をふさがない */
    private static final float SIDE = 3.9F;

    private Vec3 target(boolean inside) {
        float x = inside ? 0 : SIDE, z = inside ? -0.35F : -0.4F;
        float y = yaw * Mth.DEG_TO_RAD;
        return who.position().add(Mth.cos(y) * x - Mth.sin(y) * z, 0, Mth.sin(y) * x + Mth.cos(y) * z);
    }

    private double ground() {
        Vec3 a = root.add(0, 3, 0);
        HitResult h = who.level().clip(new ClipContext(a, a.add(0, -12, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, who));
        return h.getType() == HitResult.Type.MISS ? root.y - 8 : h.getLocation().y;
    }

    // ------------------------------------------------------------ 毎tick

    @Override
    protected void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) return;
        KeshinState s = KeshinState.get(who);
        long time = who.level().getGameTime();
        boolean gone = who.isRemoved() || who.level() != mc.level || s == null || s.phase() == Phase.NONE || s.kind() != kind;
        if (gone && fallAge < 0) fall();
        openAge++;
        if (!gone) follow(s, time);
        if (fallAge >= 0) {
            fallAge++;
            float k = fallAge / 34F;
            for (int i = 0; i < burn.length; i++) burn[i] = Math.max(burn[i], Mth.clamp((fallAge - 5 - i % 3 * 2) / 30F, 0, 1));
            fromHem = false;
            propBurn = Math.max(propBurn, Mth.clamp((fallAge - 2) / 20F, 0, 1));
            power = Math.max(0, power - 0.10F);
            split = Math.min(1, split + 0.030F);
            maskBurn = Math.max(maskBurn, Mth.clamp((fallAge - 26) / 30F, 0, 1));
            if (k > 1.7F) kill();
        }

        // ---- 足元と向き
        boolean inside = eyes();
        float want = act != Furi.NONE && act != Furi.SUSO && actAge < 14 && phase == Phase.OUT ? actYaw : Mth.rotLerp(0.5F, who.yBodyRot, who.getYRot());
        yawO = yaw;
        float d = Mth.wrapDegrees(want - yaw);
        // 夜叉の化身は、本人が水鏡を渡り歩いても慌てない。ゆっくり寄り、ゆっくり向く
        boolean omoi = !(who instanceof Player);
        turnRate = Mth.lerp(0.5F, turnRate, d * (inside ? 0.62F : omoi && act == Furi.NONE ? 0.10F : 0.34F));
        yaw += turnRate;
        rootO = root;
        rootVO = rootV;
        Vec3 t = fallAge >= 0 ? root : target(inside), to = t.subtract(root), speed = who.position().subtract(wasAt);
        wasAt = who.position();
        if (to.lengthSqr() > 40 * 40) {
            root = rootO = t;
            rootV = rootVO = Vec3.ZERO;
        } else {
            // 滑る間は離されず、止まると少し行き過ぎて戻る
            double k = inside ? 0.70 : omoi ? 0.09 : 0.30;
            root = root.add(to.scale(k)).add(rootV.scale(inside ? 0 : 0.16));
            rootV = root.subtract(rootO);
        }

        if (fallAge < 0) act(s, time, speed);
        spring.tick(goal);
        hone.set(after(), yaw);
        if (age % 2 == 0) floor = (float) (ground() - root.y);
        koromo.floor = floor;
        nari.tick();
        if (show != null) show.tick();
        Vec3 dr = root.subtract(rootO);
        float wind = 1.1F * Mth.sin(time * 0.021F);
        koromo.tick(hone, hone.yaw, (float) dr.x, (float) dr.y, (float) dr.z, 1.6F + wind, 0.9F - wind, time % 24000, fallAge >= 0);
        if (power > 0.3F) nari.living(age);
    }

    private final float[] shown = new float[Kata.N];

    /** 盾の道具は、離れて立つ踊り手の前ではなく、術者の前へ寄せる */
    private void cover(float[] c) {
        if (guard <= 0 || eyes()) return;
        float k = guard * (SIDE + c[Ch.X.ordinal()]);
        c[Ch.RX.ordinal()] -= k;
        c[Ch.LX.ordinal()] -= k;
    }

    /** この tick の終わりの姿 */
    private float[] after() {
        System.arraycopy(spring.b, 0, shown, 0, Kata.N);
        cover(shown);
        return shown;
    }

    /** 衣が空になって落ちる */
    void fall() {
        fallAge = 0;
        if (show != null) {
            show.stop();
            show = null;
        }
        nari.fall();
    }

    private void follow(KeshinState s, long time) {
        if (s.phase() != phase) {
            phase = s.phase();
            if (phase == Phase.MAI) maiAge = 0;
            if (phase == Phase.OUT && show != null) {
                show.stop();
                show = null;
            }
        }
        if (phase == Phase.MAI) maiAge = (int) (time - s.since());
        if (phase == Phase.OUT && (s.act() != act || s.actAt() != actAt)) {
            if (act == Furi.SUSO) unwind();
            act = s.act();
            actAt = s.actAt();
            actYaw = s.actYaw();
            if (act != Furi.NONE && time - actAt < 6) nari.act(act);
        }
        actAge = act == Furi.NONE ? 99 : (int) (time - actAt);
    }

    /** ひと回りした角度の数字を戻す */
    private void unwind() {
        int i = Ch.YAW.ordinal();
        if (spring.b[i] > 180) spring.unwind(Ch.YAW, -360);
    }

    private void act(KeshinState s, long time, Vec3 speed) {
        System.arraycopy(mai.stand, 0, goal, 0, Kata.N);
        if (eyes()) mai.look(goal);
        float t = time % 24000 + seed * 7;
        // ---- 生きて待つ: 息・重さの移し替え・面のうなずき
        add(Ch.Y, 0.20F * Mth.sin(t * 0.075F));
        add(Ch.SWAY, 5.0F * Mth.sin(t * 0.047F));
        add(Ch.TWIST, 9.0F * Mth.sin(t * 0.038F + 1));
        add(Ch.CR, 0.14F * Mth.sin(t * 0.075F + 2.2F));
        add(Ch.RY, 0.42F * Mth.sin(t * 0.066F + 0.6F));
        add(Ch.LY, 0.38F * Mth.sin(t * 0.060F + 2.4F));
        add(Ch.RX, 0.12F * Mth.sin(t * 0.037F));
        add(Ch.RC, 11 * Mth.sin(t * 0.058F));
        add(Ch.LC, 11 * Mth.sin(t * 0.053F + 1.4F));
        add(Ch.RB, 5 * Mth.sin(t * 0.045F + 0.8F));
        add(Ch.MR, 9 * Mth.sin(t * 0.043F + 0.5F));
        add(Ch.MP, 3 * Mth.sin(t * 0.043F + 1.9F));
        // ---- 進む勢い
        float y = yaw * Mth.DEG_TO_RAD;
        float ahead = (float) (-Mth.sin(y) * speed.x + Mth.cos(y) * speed.z), left = (float) (Mth.cos(y) * speed.x + Mth.sin(y) * speed.z);
        add(Ch.LEAN, Mth.clamp(ahead * 62, -14, 24));
        add(Ch.SWAY, Mth.clamp(left * 52, -18, 18) - Mth.clamp(turnRate * 0.8F, -12, 12));
        add(Ch.Y, (float) Mth.clamp(speed.y * 1.6, -0.8, 1.2));
        add(Ch.MP, Mth.clamp((float) speed.y * -30, -16, 16));
        // ---- 目当ての者へ、体より先に面を向ける
        look(s, y);
        add(Ch.MY, gazeYaw * gaze);
        add(Ch.MP, gazePitch * gaze);
        add(Ch.TWIST, gazeYaw * gaze * 0.22F);

        // ---- 気まぐれな所作
        boolean quiet = phase == Phase.OUT && actAge > 40 && speed.horizontalDistanceSqr() < 0.004 && guard < 0.05F;
        idle = quiet ? idle + 1 : 0;
        if (shigusa < 0 && idle > 70 && mai.shigusa.length > 0) {
            shigusa = (int) ((time / 7 + seed) % mai.shigusa.length);
            shigusaAge = 0;
        }
        if (shigusa >= 0) {
            Kata k = mai.shigusa[shigusa];
            k.apply(++shigusaAge, goal, quiet ? 1 : 0.4F);
            if (shigusaAge >= k.end || !quiet) {
                shigusa = -1;
                idle = -60;
            }
        }
        // ---- 盾
        guard = Mth.approach(guard, phase == Phase.OUT && CombatState.guarding(who) ? 1 : 0, 0.34F);
        guardAge = guard > 0 ? guardAge + 1 : 0;
        if (guard > 0) (eyes() && mai.eyesGuard != null ? mai.eyesGuard : mai.guard).apply(guardAge + 1, goal, guard);
        // ---- 舞
        Kata k = phase == Phase.OUT ? mai.furi.get(act) : null;
        if (k != null && actAge <= k.end) k.apply(actAge + 1, goal, 1);
        else if (act == Furi.SUSO && actAge > 12) {
            unwind();
            act = Furi.NONE;
        }
        if (phase == Phase.MAI && maiAge >= 0) {
            mai.osame.apply(maiAge + 1, goal, 1);
            if (maiAge >= 66 && fallAge < 0) fall();
        }
        if (show != null) show.pose(goal);
        // 自分の目で見ている時は、体のずれが酔いにならないように控える
        if (eyes()) {
            goal[Ch.X.ordinal()] = 0;
            goal[Ch.Z.ordinal()] *= 0.25F;
            goal[Ch.YAW.ordinal()] *= act == Furi.SUSO ? 1 : 0;
            goal[Ch.LEAN.ordinal()] *= 0.35F;
        }
    }

    private void add(Ch c, float v) {
        goal[c.ordinal()] += v;
    }

    private int seek;
    @Nullable private Entity prey;

    private void look(KeshinState s, float y) {
        if (--seek <= 0 || prey != null && (prey.isRemoved() || !prey.isAlive())) {
            seek = 6;
            prey = s.target() >= 0 && actAge < 30 ? who.level().getEntity(s.target()) : null;
            if (prey == null) {
                double best = 1e9;
                for (LivingEntity e : who.level().getEntitiesOfClass(LivingEntity.class, who.getBoundingBox().inflate(18, 8, 18), e -> e instanceof Enemy && e.isAlive() && !e.isInvisible())) {
                    double v = e.distanceToSqr(who);
                    if (v < best) {
                        best = v;
                        prey = e;
                    }
                }
            }
        }
        float ty, tp;
        if (prey != null) {
            Vec3 v = prey.position().add(0, prey.getBbHeight() * 0.6, 0).subtract(root.add(0, 8.4, 0));
            ty = -Mth.wrapDegrees((float) (Mth.atan2(v.z, v.x) * Mth.RAD_TO_DEG) - 90 - yaw);
            tp = (float) (-Mth.atan2(v.y, v.horizontalDistance()) * Mth.RAD_TO_DEG);
            if (Math.abs(ty) > 125) ty = 0;
        } else {
            // 誰もいなければ、まとう者の見ている方を先に見る
            ty = -Mth.wrapDegrees(who.getYHeadRot() - yaw) * 1.4F;
            tp = who.getXRot() * 0.6F;
        }
        gazeYaw = Mth.lerp(0.5F, gazeYaw, Mth.clamp(ty, -58, 58));
        gazePitch = Mth.lerp(0.5F, gazePitch, Mth.clamp(tp, -26, 34));
        gaze = Mth.approach(gaze, 1, 0.1F);
    }

    // ------------------------------------------------------------ 描く

    /** 今のフレームの足元（世界） */
    Vec3 rootAt(float f) {
        float f2 = f * f, f3 = f2 * f;
        return rootO.scale(2 * f3 - 3 * f2 + 1).add(rootVO.scale(f3 - 2 * f2 + f)).add(root.scale(3 * f2 - 2 * f3)).add(rootV.scale(f3 - f2));
    }

    private void ready(float f) {
        spring.pose(f, pose);
        cover(pose);
        now.set(pose, Mth.rotLerp(f, yawO, yaw));
    }

    Vec3 world(Vector3f p, float f) {
        return rootAt(f).add(p.x, p.y, p.z);
    }

    @Override
    protected void solid(PoseStack ps, MultiBufferSource buffers, FxDraw d, float partial) {
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), r = rootAt(partial), o = r.subtract(cam);
        ready(partial);
        double dist = o.add(0, 5, 0).length();
        if (dist > 160) return;
        int fine = dist < NEAR ? 3 : dist < FAR ? 2 : 1, light = LevelRenderer.getLightColor(who.level(), BlockPos.containing(r.add(0, 4.5, 0)));
        float ox = (float) o.x, oy = (float) o.y, oz = (float) o.z;
        own = mine();
        if (own) {
            // 自分の三人称では、まとう者と狙う先を化身で隠さない
            Vec3 e = who.getEyePosition(partial).subtract(cam);
            Nui.veilX = (float) e.x;
            Nui.veilY = (float) e.y - 0.5F;
            Nui.veilZ = (float) e.z;
            Nui.veil = first() || CameraCinematic.cutting() || fallAge >= 0 ? 0 : 1;
        }
        Nui.Fude c = Nui.fude(buffers, kind, Nui.CLOTH, light);
        c.own = own;
        c.inner = 0.35F + 0.65F * Math.min(1, power * now.fire);
        koromo.blind = eyes();
        koromo.draw(c, now, partial, fine, ox, oy, oz, burn, fromHem);
        props(buffers, light, partial, ox, oy, oz);
        mask(buffers, light, ox, oy, oz, dist, partial);
    }

    private final Matrix4f m = new Matrix4f();

    private boolean own;

    private void props(MultiBufferSource buffers, int light, float partial, float ox, float oy, float oz) {
        if (propBurn >= 1) return;
        Nui.Fude c = Nui.fude(buffers, kind, Nui.FAN, light);
        c.own = own;
        c.burn = propBurn;
        c.inner = 0.6F;
        nari.props(c, partial, ox, oy, oz);
    }

    private void mask(MultiBufferSource buffers, int light, float ox, float oy, float oz, double dist, float partial) {
        boolean placed = show != null && show.mask(partial, rootAt(partial), now, m);
        if (maskBurn >= 1 || fallAge < 0 && (placed ? show.hidesBody() || eyes() && openAge >= 38 : eyes())) return;
        Nui.Fude c = Nui.fude(buffers, kind, Nui.MASK, light);
        c.own = own;
        // 着ける前の面の目は、ただの穴。力が宿ると奥に熾火が灯る
        c.inner = fallAge >= 0 ? Math.max(0, 1 - fallAge / 10F) : show != null && openAge < 42 ? 0 : power;
        c.burn = maskBurn;
        Omote men = Omote.of(kind);
        int step = dist < 22 ? 1 : 2;
        if (!placed) now.maskMatrix(MEN, m);
        m.setTranslation(m.m30() + ox, m.m31() + oy, m.m32() + oz);
        if (split <= 0) {
            men.draw(c, m, step);
            return;
        }
        // 真ん中から割れ、左右へ傾きながら漂っていく
        float k = split * split * (3 - 2 * split), t = Math.max(0, fallAge);
        for (int s = 0; s < 2; s++) {
            float e = s == 0 ? 1 : -1;
            Matrix4f h = new Matrix4f(m).translate(e * (0.06F + 1.7F * k), 0.5F * k - 0.010F * t * k, 0.4F * k).rotateZ(-e * 0.75F * k).rotateY(e * 0.9F * k).rotateX(0.5F * k * (s == 0 ? 1 : -0.6F));
            men.half(c, h, step, s == 0);
        }
    }

    @Override
    protected void render(FxDraw d, float age) {
        float f = d.partial();
        Vec3 r = rootAt(f);
        ready(f);
        nari.render(d, age, r, power * Math.max(0.3F, now.fire), now);
        if (show != null) show.render(d, age);
    }

    static Vec3 vec(Vector3f v) {
        return new Vec3(v.x, v.y, v.z);
    }

    /** 一人称の目が、化身の高さまで上がっている割合 */
    float risen(float partial) {
        return show == null ? 1 : show.risen(openAge + partial);
    }

    /** 一人称の目の、息づかいほどの上下 */
    double sway(float partial) {
        return 0.10 * Mth.sin((age + partial) * 0.052F) - Math.max(0, pose[Ch.CR.ordinal()]) * 0.35 + (pose[Ch.Y.ordinal()] - 0.45) * 0.35;
    }

    /** 面が、いつもの所に浮いて見えているか（顕現の途中・落ちた後・自分の目では偽） */
    boolean masked() {
        return show == null && maskBurn <= 0 && fallAge < 0 && !eyes();
    }

    boolean hidesBody() {
        return show != null && show.hidesBody();
    }

    /** 盾を構えている割合 */
    float guard() {
        return guard;
    }

    float floor() {
        return floor;
    }

    float yaw() {
        return yaw;
    }

    Phase phase() {
        return phase;
    }

    Furi furi() {
        return act;
    }

    /** いま打っている舞。打っていなければ NONE */
    Furi swinging() {
        return phase == Phase.OUT && propBurn < 0.5F ? act : Furi.NONE;
    }

    int actAge() {
        return actAge;
    }
}
