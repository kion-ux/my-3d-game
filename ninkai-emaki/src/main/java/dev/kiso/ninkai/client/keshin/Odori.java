package dev.kiso.ninkai.client.keshin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.keshin.Kata.Ch;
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
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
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
    final Koromo koromo = new Koromo();
    private final Honoo.Mane mane;
    private final Honoo.Ato[] ato = {new Honoo.Ato(), new Honoo.Ato()};
    private final FxStyle hemFire, hemDeep, trail, trailDeep;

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
    private float lastFrame = -1;
    @Nullable private Hirogari show;
    final int seed;

    Odori(LivingEntity who, KeshinState s) {
        super(-1);
        this.who = who;
        kind = s.kind();
        mai = Mai.of(kind);
        seed = who.getId();
        mane = new Honoo.Mane(kind);
        hemFire = Honoo.paint(Honoo.ramp(kind), 7, 1, 0.012F).uvA(7, 1.1F).scrollA(0.006F, 0.050F).uvB(5, 1.6F).scrollB(-0.004F, 0.075F).edge(0, 0.30F);
        hemDeep = Honoo.paint(Honoo.deep(kind), 5, 1, 0.010F).uvA(5, 0.9F).scrollA(-0.005F, 0.036F).uvB(4, 1.3F).scrollB(0.006F, 0.055F).edge(0, 0.34F).glow(0.05F);
        trail = Honoo.paint(Honoo.ramp(kind), 2.2F, 1.2F, -0.05F).edge(0.02F, 0.12F).glow(0.10F).bloom(0.5F);
        trailDeep = Honoo.paint(Honoo.deep(kind), 1.6F, 1, -0.03F).edge(0.02F, 0.10F).glow(0.03F).bloom(0.2F).bias(-0.06F);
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

    private Vec3 target(boolean inside) {
        float x = inside ? 0 : 2.9F, z = inside ? -0.35F : -2.3F;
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
        turnRate = Mth.lerp(0.5F, turnRate, d * (inside ? 0.62F : 0.34F));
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
            double k = inside ? 0.70 : 0.30;
            root = root.add(to.scale(k)).add(rootV.scale(inside ? 0 : 0.16));
            rootV = root.subtract(rootO);
        }

        if (fallAge < 0) act(s, time, speed);
        spring.tick(goal);
        hone.set(after(), yaw);
        if (age % 2 == 0) floor = (float) (ground() - root.y);
        koromo.floor = floor;
        if (show != null) show.tick();
        Vec3 dr = root.subtract(rootO);
        float wind = 1.1F * Mth.sin(time * 0.021F);
        koromo.tick(hone, hone.yaw, (float) dr.x, (float) dr.y, (float) dr.z, 1.6F + wind, 0.9F - wind, time % 24000, fallAge >= 0);
        if (power > 0.3F) DancerFx.living(this, age);
    }

    private final float[] shown = new float[Kata.N];

    /** この tick の終わりの姿 */
    private float[] after() {
        System.arraycopy(spring.b, 0, shown, 0, Kata.N);
        return shown;
    }

    /** 衣が空になって落ちる */
    void fall() {
        fallAge = 0;
        if (show != null) {
            show.stop();
            show = null;
        }
        DancerFx.fall(this);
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
            if (act != Furi.NONE && time - actAt < 6) DancerFx.act(this, act);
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
        float t = time % 24000 + seed * 7;
        // ---- 生きて待つ: 息・重さの移し替え・面のうなずき
        add(Ch.Y, 0.14F * Mth.sin(t * 0.052F));
        add(Ch.SWAY, 3.6F * Mth.sin(t * 0.034F));
        add(Ch.TWIST, 5.0F * Mth.sin(t * 0.027F + 1));
        add(Ch.CR, 0.10F * Mth.sin(t * 0.052F + 2.2F));
        add(Ch.RY, 0.22F * Mth.sin(t * 0.048F + 0.6F));
        add(Ch.LY, 0.20F * Mth.sin(t * 0.044F + 2.4F));
        add(Ch.RX, 0.12F * Mth.sin(t * 0.037F));
        add(Ch.RC, 6 * Mth.sin(t * 0.041F));
        add(Ch.LC, 6 * Mth.sin(t * 0.038F + 1.4F));
        add(Ch.RB, 5 * Mth.sin(t * 0.045F + 0.8F));
        add(Ch.MR, 5 * Mth.sin(t * 0.031F + 0.5F));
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
        if (guard > 0) mai.guard.apply(guardAge + 1, goal, guard);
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
        Nui.Fude c = Nui.fude(buffers, kind, Nui.CLOTH, light);
        c.inner = 0.35F + 0.65F * Math.min(1, power * now.fire);
        koromo.draw(c, now, partial, fine, ox, oy, oz, burn, fromHem);
        props(buffers, light, ox, oy, oz);
        mask(buffers, light, ox, oy, oz, dist, partial);
    }

    private final Matrix4f m = new Matrix4f();
    private final Vector3f v = new Vector3f(), w = new Vector3f();

    private void props(MultiBufferSource buffers, int light, float ox, float oy, float oz) {
        if (propBurn >= 1) return;
        Nui.Fude c = Nui.fude(buffers, kind, Nui.FAN, light);
        c.burn = propBurn;
        c.inner = 0.6F;
        for (int s = 0; s < 2; s++) {
            now.propMatrix(s, m);
            m.setTranslation(m.m30() + ox, m.m31() + oy, m.m32() + oz);
            new Quaternionf(now.prop[s]).conjugate().transform(v.set(0, -1, 0));
            Ougi.draw(c, m, now.open[s], v);
        }
    }

    private void mask(MultiBufferSource buffers, int light, float ox, float oy, float oz, double dist, float partial) {
        boolean placed = show != null && show.mask(partial, rootAt(partial), now, m);
        if (maskBurn >= 1 || fallAge < 0 && (placed ? show.hidesBody() || eyes() && openAge >= 38 : eyes())) return;
        Nui.Fude c = Nui.fude(buffers, kind, Nui.MASK, light);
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
        float dt = lastFrame < 0 ? 0 : Math.max(0, age - lastFrame);
        lastFrame = age;
        float p = power * Math.max(0.3F, now.fire);
        boolean inside = eyes();
        if (p > 0.02F && fallAge < 0) {
            Vec3 at = r.add(0, Math.max(0.12, floor + 0.12), 0);
            koromo.hem(0, v);
            float rad = 2.05F * (1 + 0.8F * Math.max(0, now.flare));
            Honoo.hem(d, hemDeep, at, rad * 0.92F, 2.0F + now.flare, age, p);
            Honoo.hem(d, hemFire, at, rad * 0.74F, 1.5F + now.flare, age + 40, p);
            d.light(r.add(0, 1.2, 0), 9, 0xFF8A34, 0.75F * p);
            d.light(r.add(0, 7.2, 0), 10, 0xFFA04A, 0.55F * p);
            if (!inside) {
                Vector3f up = new Vector3f(0, 1, 0).rotate(now.chest), back = new Vector3f(0, 0, -1).rotate(now.chest), left = new Vector3f(1, 0, 0).rotate(now.chest);
                mane.draw(d, r.add(now.neck.x, now.neck.y - 0.18, now.neck.z), vec(up), vec(back), vec(left), 1.15F, p, dt);
            }
            for (int s = 0; s < 2; s++) cuff(d, r, s, age, p, dt);
        }
        // 扇の跡
        for (int s = 0; s < 2; s++) {
            boolean swinging = phase == Phase.OUT && (act == Furi.NAGI && s == 0 || act == Furi.KAESHI && s == 1 || act == Furi.OTOSHI) && actAge >= act.hit - 4 && actAge <= act.hit + 3;
            if (swinging && propBurn < 0.5F) {
                now.propMatrix(s, m);
                m.transformPosition(0, Ougi.INNER, 0, v);
                m.transformPosition(0, Ougi.LONG + 0.5F, 0, w);
                ato[s].add(r.add(v.x, v.y, v.z), r.add(w.x, w.y, w.z), age, 1);
            }
            ato[s].draw(d, trailDeep, age, 11);
            ato[s].draw(d, trail, age, 8);
        }
        if (show != null) show.render(d, age);
    }

    private final Honoo.Curl[] cuffs = new Honoo.Curl[6];
    private FxStyle cuffDeep, cuffFire;

    /** 袖口からこぼれ、持ち物の柄へ巻きつく舌。手の代わり */
    private void cuff(FxDraw d, Vec3 r, int s, float age, float p, float dt) {
        if (cuffDeep == null) {
            cuffDeep = Honoo.paint(Honoo.deep(kind), 0.9F, 1, 0.05F).edge(0.12F, 0.32F);
            cuffFire = Honoo.paint(Honoo.ramp(kind), 1.0F, 1, 0.07F).edge(0.12F, 0.40F).bias(0.05F);
        }
        now.arm(s, 0.90F, v);
        w.set(now.hand[s]).sub(v).normalize();
        Vec3 dir = vec(w), hand = r.add(now.hand[s].x, now.hand[s].y, now.hand[s].z);
        for (int i = 0; i < 3; i++) {
            int k = s * 3 + i;
            if (cuffs[k] == null) cuffs[k] = new Honoo.Curl(8, k + 11);
            float a = i * 2.1F + age * 0.10F;
            Vec3 root = r.add(v.x, v.y - 0.25 - 0.42 * i, v.z), to = hand.add(Mth.cos(a) * 0.16, 0.25 + 0.16 * Mth.sin(a) - 0.1 * i, Mth.sin(a) * 0.16);
            cuffs[k].advance(root, to.subtract(root).normalize().add(dir.scale(0.4)).normalize(), 1.25F - 0.18F * i, dt);
            cuffs[k].draw(d, cuffDeep.erode(0.12F), 0.30F * p, k);
            cuffs[k].draw(d, cuffFire.erode(0.22F), 0.18F * p, k + 2);
        }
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

    boolean hidesBody() {
        return show != null && show.hidesBody();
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

    int actAge() {
        return actAge;
    }
}
