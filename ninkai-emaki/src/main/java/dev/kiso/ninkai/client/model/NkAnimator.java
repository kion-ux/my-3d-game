package dev.kiso.ninkai.client.model;

import dev.kiso.ninkai.client.anim.clip.Clip;
import dev.kiso.ninkai.client.anim.clip.ClipLibrary;
import dev.kiso.ninkai.jutsu.HandSign;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 1体ぶんのアニメ再生機。下から順に「移動 → 動作 → 加算 → 首振り → 印を結ぶ手 → 手続き」を重ね、ブレンドは四元数で行う。
 * <pre>{@code
 * m.animator.locomotion().idle("fox/idle").walk("fox/walk", 1.4F, 0.1F);
 * m.animator.play("fox/bite");            // once は終わると自動で抜ける
 * m.animator.play("fox/crouch"); … m.animator.stop("fox/crouch"); // loop / hold
 * }</pre>
 */
public final class NkAnimator {
    /** 再生中の動作1本 */
    static final class Playing {
        final ResourceLocation id;
        Clip clip;
        float time;
        float speed;
        float weight;
        float eventTime = -1F;
        boolean leaving;
        /** 後から来た動作に押し出されている。その動作が触らない骨だけ先に抜ける */
        @Nullable Playing over;

        Playing(ResourceLocation id, Clip clip, float speed) {
            this.id = id;
            this.clip = clip;
            this.speed = speed;
        }
    }

    private final NkModelInstance model;
    private final NkLocomotion locomotion = new NkLocomotion();
    private final List<Playing> actions = new ArrayList<>();
    private final List<Playing> additive = new ArrayList<>();
    private final List<NkProcedural> procedurals = new ArrayList<>();
    private final Vector3f v = new Vector3f();
    private final Quaternionf q = new Quaternionf(), r = new Quaternionf();
    private final Quaternionf[] mixQ;
    private NkHumanoidPose humanoid;

    // 首振り
    private int[] lookBones;
    private float[] lookWeights;
    private float maxYaw = 70F, maxPitch = 50F;
    private float lookYaw, lookPitch;
    private float lookWeight = 1F, lookNow = 1F;
    private boolean lookAuto = true;
    private int boundGeneration = -1;

    NkAnimator(NkModelInstance model) {
        this.model = model;
        this.mixQ = new Quaternionf[] {new Quaternionf(), new Quaternionf()};
    }

    static ResourceLocation clipId(String path) {
        return NkId.of(path);
    }

    // ---------------------------------------------------------------- 操作

    public NkLocomotion locomotion() {
        return locomotion;
    }

    /** 動作を再生する。同じものが再生中なら頭から（loop/hold はそのまま続ける） */
    public boolean play(String clip) {
        return play(resolve(clip), 1F);
    }

    public boolean play(String clip, float speed) {
        return play(resolve(clip), speed);
    }

    public boolean play(ResourceLocation id, float speed) {
        Clip clip = ClipLibrary.get(id);
        if (clip == null) return false;
        List<Playing> list = clip.mask == Clip.Mask.ADD ? additive : actions;
        for (int i = list.size() - 1; i >= 0; i--) {
            Playing p = list.get(i);
            if (!p.id.equals(id) || p.leaving || p.over != null) continue;
            if (clip.loop != Clip.Loop.ONCE) {
                p.speed = speed;
                return true;
            }
        }
        Playing next = new Playing(id, clip, speed);
        if (list == actions) for (Playing p : actions) if (p.over == null) p.over = next;
        if (clip.fadeIn <= 0F) next.weight = 1F;
        list.add(next);
        return true;
    }

    /** loop / hold を終える（抜けのブレンドあり） */
    public void stop(String clip) {
        stop(resolve(clip));
    }

    public void stop(ResourceLocation id) {
        for (Playing p : actions) if (p.id.equals(id)) p.leaving = true;
        for (Playing p : additive) if (p.id.equals(id)) p.leaving = true;
    }

    public void stopAll() {
        for (Playing p : actions) p.leaving = true;
        for (Playing p : additive) p.leaving = true;
    }

    public boolean isPlaying(String clip) {
        ResourceLocation id = resolve(clip);
        for (Playing p : actions) if (p.id.equals(id) && !p.leaving && p.over == null) return true;
        for (Playing p : additive) if (p.id.equals(id) && !p.leaving) return true;
        return false;
    }

    /** 何かの動作（once/hold/loop）を再生中か */
    public boolean busy() {
        for (Playing p : actions) if (!p.leaving && p.over == null) return true;
        return false;
    }

    /** 動作（攻撃・術・受け）が体を決めている強さ 0..1 */
    public float actionWeight() {
        float w = 0F;
        for (Playing p : actions) if (p.over == null && p.clip.mask != Clip.Mask.ARMS) w = Math.max(w, Mth.clamp(p.weight, 0F, 1F));
        return w;
    }

    /** 全身・脚まで支配する動作の強さ 0..1（手続き歩行が引っ込む目安） */
    float fullBody() {
        float w = 0F;
        for (Playing p : actions) if (p.over == null && p.clip.mask == Clip.Mask.FULL) w = Math.max(w, Mth.clamp(p.weight, 0F, 1F));
        return w;
    }

    /** "attack" → モデル専用の "fox/attack"。無ければ人型共通の "player/attack"。"/" を含めばそのまま */
    public ResourceLocation resolve(String clip) {
        ResourceLocation id = NkId.of(clip);
        if (clip.indexOf('/') >= 0) return id;
        NkModel m = model.model();
        ResourceLocation own = id.withPath((m == null ? "" : m.anims) + "/" + id.getPath()), shared = id.withPath("player/" + id.getPath());
        return ClipLibrary.has(own) || !ClipLibrary.has(shared) ? own : shared;
    }

    public NkAnimator add(NkProcedural procedural) {
        procedurals.add(procedural);
        return this;
    }

    /** 首振りに使う骨と配分。既定は neck* に合計0.4、head に0.6。空なら首を振らない */
    public NkAnimator look(String[] bones, float[] weights, float maxYaw, float maxPitch) {
        this.lookAuto = false;
        this.maxYaw = maxYaw;
        this.maxPitch = maxPitch;
        this.lookBones = null;
        this.lookNames = bones.clone();
        this.lookWeights = weights.clone();
        return this;
    }

    private String[] lookNames = {};

    /** 首振りの強さ 0..1（全身の動作中は自動でも弱まる） */
    public void lookWeight(float weight) {
        this.lookWeight = weight;
    }

    /** 人型の手（印・指）を動かす。腕の骨が無いモデルでは null */
    @Nullable
    public NkHumanoidPose humanoid() {
        rebind();
        return humanoid;
    }

    /** 印を結ばせる。null で解く。人型の骨を持つモデルだけ */
    public void sign(@Nullable HandSign sign) {
        NkHumanoidPose h = humanoid();
        if (h != null) h.sign(sign);
    }

    /** 印を、一つあたり ticks の速さで結ばせる。モデルがまだ読めていない最初の一コマでは何もしない */
    public void sign(HandSign sign, float ticks) {
        NkHumanoidPose h = humanoid();
        if (h != null) h.sign(sign, ticks);
    }

    // ---------------------------------------------------------------- 毎フレーム

    private void rebind() {
        NkModel m = model.model();
        if (m == null || boundGeneration == NkModelLibrary.generation() && lookBones != null) return;
        boundGeneration = NkModelLibrary.generation();
        humanoid = NkHumanoidPose.create(m, humanoid);
        if (lookAuto) {
            List<Integer> neck = new ArrayList<>();
            for (NkModel.Bone b : m.bones) if (b.name.equals("neck") || b.name.startsWith("neck_")) neck.add(b.index);
            int head = m.boneIndex("head");
            int n = neck.size() + (head >= 0 ? 1 : 0);
            lookBones = new int[n];
            lookWeights = new float[n];
            for (int i = 0; i < neck.size(); i++) {
                lookBones[i] = neck.get(i);
                lookWeights[i] = (head >= 0 ? 0.4F : 1F) / neck.size();
            }
            if (head >= 0) {
                lookBones[n - 1] = head;
                lookWeights[n - 1] = neck.isEmpty() ? 1F : 0.6F;
            }
        } else {
            lookBones = new int[lookNames.length];
            for (int i = 0; i < lookBones.length; i++) lookBones[i] = m.boneIndex(lookNames[i]);
        }
    }

    /** 再読み込みでクリップの中身が変わった時に差し替える。消えていたら外す */
    void reloaded() {
        for (List<Playing> list : List.of(actions, additive)) {
            list.removeIf(p -> !ClipLibrary.has(p.id));
            for (Playing p : list) p.clip = ClipLibrary.get(p.id);
        }
    }

    /** 時間を進め、通り過ぎたイベントを実行する。描画されていない時も tick ごとに呼ばれる */
    void advance(float dt) {
        locomotion.advance(model.motion, dt);
        advance(actions, dt);
        advance(additive, dt);
        if (humanoid != null) humanoid.advance(dt);
    }

    private void advance(List<Playing> list, float dt) {
        for (int i = list.size() - 1; i >= 0; i--) {
            Playing p = list.get(i);
            float before = p.time;
            p.time += dt * p.speed;
            boolean done = p.clip.finished(p.time);
            if (p.leaving || done) p.weight -= dt / Math.max(p.clip.fadeOut, 0.01F);
            else p.weight = Math.min(1F, p.weight + dt / Math.max(p.clip.fadeIn, 0.01F));
            if (!p.leaving && !p.clip.events.isEmpty()) events(p, before);
            if (p.over != null && !list.contains(p.over)) { // 押し出した側が先に終わったら、自分も静かに抜ける
                p.over = null;
                p.leaving = true;
            }
            if (p.weight <= 0F && (p.leaving || done) || p.over != null && p.over.weight >= 1F) list.remove(i);
        }
    }

    private void events(Playing p, float before) {
        Clip c = p.clip;
        if (c.loop == Clip.Loop.LOOP && c.length > 0F) {
            float from = p.eventTime, to = p.time;
            for (Clip.Event e : c.events) {
                float next = from < 0F ? e.time() : e.time() + (float) Math.floor((from - e.time()) / c.length + 1F) * c.length;
                if (next <= to && next > from) NkClipEvents.fire(e.id(), model); // 1周を超えて飛んだ時も1回だけ
            }
            p.eventTime = to;
        } else {
            for (Clip.Event e : c.events) if (e.time() > p.eventTime && e.time() <= p.time) NkClipEvents.fire(e.id(), model);
            p.eventTime = Math.max(p.eventTime, Math.min(p.time, c.length));
        }
    }

    /** 骨の局所姿勢を model.rot/pos/scl に書き込む */
    boolean human() {
        return humanoid != null;
    }

    /** 人型の体つきを決める */
    void look(dev.kiso.ninkai.client.anim.body.BodyMoves.Look look) {
        if (humanoid() != null) humanoid.look = look;
    }

    /** 並の振りを体のクリップが見せる相手か */
    boolean armed() {
        return humanoid != null && (humanoid.look == dev.kiso.ninkai.client.anim.body.BodyMoves.Look.HEI || humanoid.look == dev.kiso.ninkai.client.anim.body.BodyMoves.Look.SHIKABANE);
    }

    void evaluate(double time, float dt) {
        rebind();
        NkModel m = model.model();
        bindPose(m);
        locomotionPose(m);
        if (humanoid != null) humanoid.move(model, this);
        for (Playing p : actions) apply(m, p);
        for (Playing p : additive) applyAdditive(m, p);
        if (humanoid != null) humanoid.applyClips(model, actions);
        look(m, dt);
        for (NkProcedural p : procedurals) p.apply(model, model.motion, time, dt);
        if (humanoid != null) {
            humanoid.applyHands(model);
            humanoid.body(model, this);
            humanoid.utsusu(model);
        }
    }

    private void bindPose(NkModel m) {
        for (NkModel.Bone b : m.bones) {
            NkModel.euler(b.rx, b.ry, b.rz, model.rot[b.index]);
            model.pos[b.index].zero();
            model.scl[b.index].set(1F);
        }
    }

    private void locomotionPose(NkModel m) {
        float total = 0F;
        for (NkLocomotion.State s : locomotion.states) {
            if (s.weight <= 0F) continue;
            Clip clip = ClipLibrary.has(s.id) ? ClipLibrary.get(s.id) : null;
            if (clip == null) continue;
            total += s.weight;
            float w = s.weight / total;
            float t = locomotion.clipTime(s, clip);
            NkModel.BoundClip bound = m.bind(clip);
            for (int i = 0; i < m.bones.length; i++) mix(m.bones[i], bound.tracks[i], t, w, true);
        }
    }

    private void apply(NkModel m, Playing p) {
        float base = Mth.clamp(p.weight, 0F, 1F);
        base = base * base * (3F - 2F * base);
        if (base <= 0F) return;
        float t = p.clip.localTime(p.time);
        NkModel.BoundClip bound = m.bind(p.clip);
        for (int i = 0; i < m.bones.length; i++) {
            Clip.Bone track = bound.tracks[i];
            if (track == null) continue;
            float w = base;
            for (Playing o = p.over; o != null; o = o.over) {
                if (m.bind(o.clip).tracks[i] == null) w *= 1F - Mth.clamp(o.weight, 0F, 1F); // 上の動作が触らない骨は、上が入るにつれて抜ける
            }
            if (w > 0F) mix(m.bones[i], track, t, w, false);
        }
    }

    /** @param fill トラックが無い骨を束縛姿勢へ寄せるか（移動の土台どうしの混ぜ合わせ用） */
    private void mix(NkModel.Bone b, @Nullable Clip.Bone track, float t, float w, boolean fill) {
        if (track == null && !fill) return;
        int i = b.index;
        if (track != null && track.rot() != null) {
            track.rot().sample(t, v);
            NkModel.euler(b.rx + v.x, b.ry + v.y, b.rz + v.z, q);
            if (w >= 1F) model.rot[i].set(q);
            else model.rot[i].slerp(q, w);
        } else if (fill && w < 1F) {
            model.rot[i].slerp(NkModel.euler(b.rx, b.ry, b.rz, q), w);
        }
        if (track != null && track.pos() != null) {
            track.pos().sample(t, v);
            model.pos[i].lerp(v, w);
        } else if (fill) {
            model.pos[i].mul(1F - w);
        }
        if (track != null && track.scl() != null) {
            track.scl().sample(t, v);
            model.scl[i].lerp(v, w);
        } else if (fill) {
            model.scl[i].lerp(v.set(1F), w);
        }
    }

    private void applyAdditive(NkModel m, Playing p) {
        float w = Mth.clamp(p.weight, 0F, 1F);
        if (w <= 0F) return;
        float t = p.clip.localTime(p.time);
        NkModel.BoundClip bound = m.bind(p.clip);
        for (int i = 0; i < m.bones.length; i++) {
            Clip.Bone track = bound.tracks[i];
            if (track == null) continue;
            if (track.rot() != null) {
                track.rot().sample(t, v);
                model.rot[i].mul(NkModel.euler(v.x * w, v.y * w, v.z * w, q));
            }
            if (track.pos() != null) model.pos[i].add(track.pos().sample(t, v).mul(w));
            if (track.scl() != null) {
                track.scl().sample(t, v);
                model.scl[i].mul(1F + (v.x - 1F) * w, 1F + (v.y - 1F) * w, 1F + (v.z - 1F) * w);
            }
        }
    }

    /** 首の連なりに視線を配る。胴がどう傾いていても頭は狙った向きを保つよう、モデル座標の軸で回す */
    private void look(NkModel m, float dt) {
        float k = 1F - (float) Math.exp(-dt / 1.2F);
        float full = 0F;
        for (Playing p : actions) if (p.clip.mask == Clip.Mask.FULL && p.over == null) full = Math.max(full, Mth.clamp(p.weight, 0F, 1F));
        if (model.motion.death > 0F || model.motion.sleeping) full = 1.6F;
        lookNow += (lookWeight * Math.max(0F, 1F - 0.6F * full) - lookNow) * k;
        lookYaw += (Mth.clamp(model.motion.headYaw, -maxYaw, maxYaw) - lookYaw) * k;
        lookPitch += (Mth.clamp(model.motion.headPitch, -maxPitch, maxPitch) - lookPitch) * k;
        if (lookBones.length == 0 || lookNow < 0.01F) return;
        for (int n = 0; n < lookBones.length; n++) {
            int i = lookBones[n];
            if (i < 0) continue;
            float w = lookWeights[n] * lookNow;
            model.globalRotation(m.bones[i].parent, q); // 親のモデル座標での向き
            r.rotationYXZ(lookYaw * w * Mth.DEG_TO_RAD, lookPitch * w * Mth.DEG_TO_RAD, 0F);
            // q⁻¹ · 視線 · q · 局所
            Quaternionf inv = q.conjugate(mixQ[0]);
            inv.mul(r).mul(q).mul(model.rot[i], model.rot[i]);
        }
    }
}
