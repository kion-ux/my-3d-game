package dev.kiso.ninkai.combat.entity;

import dev.kiso.ninkai.combat.HitStop;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.net.WaveRowsPayload;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.JutsuContext;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.ToDoubleFunction;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 地形に沿って走る波（津波・砂津波・熔岩流・霜走り・地割れ）。進む道を1ブロックごとの「列」に分け、列ごとに横並びの
 * 地面の高さを測る。坂を上り、段差を流れ落ち、高い壁では砕ける。
 *
 * <pre>{@code
 * JutsuWave.make(ctx, "saton/sunatsunami/wave").width(17, 0.25F).height(7).speed(0.8F).length(48).thickness(9)
 *     .carry(0.9F).sweepPlants().onHit((w, t) -> w.hit().damage(9).heavy().apply(t)).start(pos, look);
 * }</pre>
 *
 * クライアントの描画: 前線は {@link #front}、列の数は {@link #rowCount}、面の高さは {@link #surface}。
 * {@code (進んだ距離 d, 横位置 u=-1..1)} の格子で面を張れば、そのまま地形に沿った波になる。
 */
public final class JutsuWave extends JutsuEntity {
    /**
     * 道の1列（1ブロックごと）。ground は左端から右端まで等間隔で、地面が無い・壁で塞がれた所は NaN。
     * @param yaw 進行方向（度）
     */
    public record Row(double x, double z, float yaw, float width, float[] ground) {
        public Vec3 forward() { return Vec3.directionFromRotation(0, yaw); }
        public Vec3 right() { return new Vec3(-Mth.cos(yaw * Mth.DEG_TO_RAD), 0, -Mth.sin(yaw * Mth.DEG_TO_RAD)); }
        /** @param u -1=左端 1=右端 */
        public Vec3 at(double u) { return new Vec3(x, 0, z).add(right().scale(u * width * 0.5)); }

        /** 横位置 u の地面。両隣が NaN なら NaN、片側だけなら有る方 */
        public float ground(double u) {
            double k = Mth.clamp((u + 1) * 0.5, 0, 1) * (ground.length - 1);
            int i = Math.min(ground.length - 1, (int) k), j = Math.min(ground.length - 1, i + 1);
            float a = ground[i], b = ground[j];
            if (Float.isNaN(a)) return b;
            return Float.isNaN(b) ? a : Mth.lerp((float) (k - i), a, b);
        }

        public float openRatio() {
            int n = 0;
            for (float g : ground) if (!Float.isNaN(g)) n++;
            return n / (float) ground.length;
        }
    }

    private static final EntityDataAccessor<Float> HEIGHT = SynchedEntityData.defineId(JutsuWave.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> SPEED = SynchedEntityData.defineId(JutsuWave.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> THICKNESS = SynchedEntityData.defineId(JutsuWave.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> LENGTH = SynchedEntityData.defineId(JutsuWave.class, EntityDataSerializers.FLOAT);
    private static final int LOOKAHEAD = 8;

    private Builder spec;
    private final List<Row> rows = new ArrayList<>();
    private float heading;
    private boolean roadEnds;
    private int sweptRows;
    private double front, frontO;
    private double drift;
    private final Int2LongOpenHashMap lastHit = new Int2LongOpenHashMap();

    JutsuWave(EntityType<?> type, Level level) {
        super(type, level);
    }

    public static Builder make(JutsuContext ctx, String kind) {
        return new Builder(ctx, ctx.caster, kind);
    }

    public static Builder make(LivingEntity owner, String kind) {
        return new Builder(null, owner, kind);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(HEIGHT, 3F);
        b.define(SPEED, 0.6F);
        b.define(THICKNESS, 6F);
        b.define(LENGTH, 24F);
    }

    // ------------------------------------------------------------ 形（両サイド）

    /** 波頭の最大の高さ */
    public float height() { return entityData.get(HEIGHT); }
    public float speed() { return entityData.get(SPEED); }
    /** 前線から尾までの厚み */
    public float thickness() { return entityData.get(THICKNESS); }
    public float length() { return entityData.get(LENGTH); }
    public int rowCount() { return rows.size(); }
    public Row row(int i) { return rows.get(Mth.clamp(i, 0, rows.size() - 1)); }

    /** 前線が進んだ距離 */
    public double front(float partial) { return Mth.lerp(partial, frontO, front); }

    /** 進行距離 d、横位置 u(-1..1) の地面の点。y が NaN なら地面が無い */
    public Vec3 ground(double d, double u) {
        if (rows.isEmpty()) return position();
        int i = Mth.clamp(Mth.floor(d), 0, rows.size() - 1), j = Math.min(rows.size() - 1, i + 1);
        double k = Mth.clamp(d - i, 0, 1);
        Row a = rows.get(i), b = rows.get(j);
        Vec3 p = a.at(u).lerp(b.at(u), k);
        float ya = a.ground(u), yb = b.ground(u);
        return new Vec3(p.x, Float.isNaN(ya) ? yb : Float.isNaN(yb) ? ya : Mth.lerp(k, ya, yb), p.z);
    }

    /**
     * 波の高さ（地面から）。前線で急に立ち上がり、後ろへなだらかに下がる。両端は低く、生まれ際と消え際はなだらか。
     */
    public float crest(double d, double u, float partial) {
        double behind = front(partial) - d;
        float thick = thickness();
        if (behind < 0 || behind > thick) return 0;
        double k = behind / thick;
        double rise = Mth.clamp(k / 0.16, 0, 1);
        rise = rise * rise * (3 - 2 * rise);
        double tail = 1 - Mth.clamp((k - 0.16) / 0.84, 0, 1);
        double side = 1 - Math.pow(Math.abs(u), 4) * 0.75;
        double born = Math.min(1, front(partial) / Math.max(1.5, thick * 0.5));
        // 道の終わりでは波が崩れて沈む
        double end = Mth.clamp((length() - front(partial)) / Math.max(1, thick * 0.6) + 0.15, 0, 1);
        return (float) (height() * rise * Math.pow(tail, 0.75) * side * born * end * (1 - fade(partial)));
    }

    /** 面の点（地面＋波の高さ） */
    public Vec3 surface(double d, double u, float partial) {
        return ground(d, u).add(0, crest(d, u, partial), 0);
    }

    // ------------------------------------------------------------ サーバー

    /** 道が壁で塞がれて終わるか */
    public boolean blocked() { return roadEnds; }
    /** 前線の真ん中 */
    public Vec3 frontCenter() { return surface(front, 0, 1); }

    @Override
    protected void serverTick() {
        if (spec == null) {
            discard();
            return;
        }
        extend();
        if (rows.isEmpty()) {
            discard();
            return;
        }
        frontO = front;
        front = Math.min(rows.size() - 1, front + speed());
        Vec3 c = ground(front, 0);
        // 実体の位置を前線へ置く（追跡範囲と音の中心のため）
        setPos(c.x, Double.isNaN(c.y) ? getY() : c.y, c.z);
        sweep();
        if (spec.onTick != null) spec.onTick.accept(this);
        if (isRemoved() || ending()) return;
        catchTargets();
        if (front >= rows.size() - 1.01 && (roadEnds || rows.size() >= length())) {
            if (spec.onEnd != null) spec.onEnd.accept(this);
            if (!isRemoved()) finish();
        }
    }

    private void extend() {
        int want = (int) Math.min(length(), Math.ceil(front + speed()) + LOOKAHEAD);
        int first = rows.size();
        while (rows.size() < want && !roadEnds) {
            Row r = next();
            // 半分以上塞がれたら波はそこで砕ける
            if (r == null || r.openRatio() < 0.3F) roadEnds = true;
            else rows.add(r);
        }
        if (rows.size() > first) {
            PacketDistributor.sendToPlayersTrackingEntity(this, new WaveRowsPayload(getId(), first, (float) front, List.copyOf(rows.subList(first, rows.size()))));
        }
    }

    @Nullable
    private Row next() {
        int i = rows.size();
        Row last = i == 0 ? null : rows.get(i - 1);
        if (spec.steer != null && i > 0) heading = Mth.approachDegrees(heading, (float) spec.steer.applyAsDouble(this), spec.turn);
        Vec3 fwd = Vec3.directionFromRotation(0, heading);
        double x = last == null ? getX() : last.x + fwd.x, z = last == null ? getZ() : last.z + fwd.z;
        float width = spec.width + i * spec.spread * 2;
        float[] g = new float[spec.columns];
        Row row = new Row(x, z, heading, width, g);
        boolean any = false;
        for (int k = 0; k < g.length; k++) {
            double u = g.length == 1 ? 0 : k * 2.0 / (g.length - 1) - 1;
            Vec3 p = row.at(u);
            double base = last == null ? getY() : last.ground(u);
            if (Double.isNaN(base)) base = nearestGround(last, k);
            if (Double.isNaN(base)) base = getY();
            g[k] = (float) Targets.groundY(level(), p.x, base + 0.1, p.z, spec.climb, 12);
            any |= !Float.isNaN(g[k]);
        }
        return any ? row : null;
    }

    private static double nearestGround(Row r, int k) {
        for (int d = 1; d < r.ground.length; d++) {
            if (k - d >= 0 && !Float.isNaN(r.ground[k - d])) return r.ground[k - d];
            if (k + d < r.ground.length && !Float.isNaN(r.ground[k + d])) return r.ground[k + d];
        }
        return Double.NaN;
    }

    private void sweep() {
        for (int upto = Mth.floor(front); sweptRows <= upto && sweptRows < rows.size(); sweptRows++) {
            Row r = rows.get(sweptRows);
            if (spec.plants) {
                Vec3 push = r.forward().scale(speed() * 0.8).add(0, 0.35, 0);
                List<BlockPos> list = new ArrayList<>();
                for (int k = 0; k < r.ground.length; k++) {
                    if (Float.isNaN(r.ground[k])) continue;
                    Vec3 p = r.at(k * 2.0 / Math.max(1, r.ground.length - 1) - 1);
                    for (int h = 0; h < Math.min(4, Math.ceil(height())); h++) list.add(BlockPos.containing(p.x, r.ground[k] + 0.05 + h, p.z));
                }
                Terrain.sweepLight(serverLevel(), getOwner(), list, push);
            }
            if (spec.onRow != null) spec.onRow.accept(this, r);
        }
    }

    private void catchTargets() {
        int hi = Mth.clamp(Mth.ceil(front) + 1, 0, rows.size() - 1), lo = Mth.clamp(Mth.floor(front - thickness() * spec.body), 0, hi);
        AABB box = null;
        for (int i = lo; i <= hi; i += Math.max(1, Math.min(3, hi - lo))) {
            Row r = rows.get(i);
            for (int s = -1; s <= 1; s++) {
                Vec3 p = r.at(s);
                float g = r.ground(s);
                double y = Float.isNaN(g) ? getY() : g;
                AABB a = new AABB(p.x, y - 2, p.z, p.x, y + height() + 1, p.z);
                box = box == null ? a : box.minmax(a);
            }
        }
        if (box == null) return;
        long now = level().getGameTime();
        for (LivingEntity t : Targets.box(getOwner(), level(), box.inflate(1.2))) {
            // 相手の足元が道のどこにあるか: 最も近い列に射影する
            int best = -1;
            double bestD = 1.6 + t.getBbWidth() * 0.5;
            for (int i = lo; i <= hi; i++) {
                Row r = rows.get(i);
                double along = Math.abs((t.getX() - r.x) * r.forward().x + (t.getZ() - r.z) * r.forward().z);
                if (along < bestD) {
                    bestD = along;
                    best = i;
                }
            }
            if (best < 0) continue;
            Row r = rows.get(best);
            Vec3 right = r.right();
            double u = ((t.getX() - r.x) * right.x + (t.getZ() - r.z) * right.z) / Math.max(0.5, r.width * 0.5);
            if (Math.abs(u) > 1 + t.getBbWidth() / Math.max(1, r.width)) continue;
            u = Mth.clamp(u, -1, 1);
            float g = r.ground(u);
            if (Float.isNaN(g)) continue;
            double top = g + Math.max(crest(best, u, 1), best >= front - 1 ? height() * 0.5 : 0);
            if (t.getY() > top + 0.3 || t.getY() + t.getBbHeight() < g - 1) continue;

            if (spec.carry > 0) {
                // 波に乗せて運ぶ。水面の少し下まで持ち上げる
                Vec3 f = r.forward().scale(speed() * spec.carry * carryRatio(t));
                double lift = Mth.clamp((top - t.getBbHeight() * 0.6 - t.getY()) * 0.25, -0.1, 0.45);
                HitStop.set(t, new Vec3(f.x, Math.max(t.getDeltaMovement().y * 0.5, lift), f.z));
                t.fallDistance = 0;
            }
            if (lastHit.getOrDefault(t.getId(), 0L) > now || spec.onHit == null) continue;
            lastHit.put(t.getId(), spec.interval <= 0 ? Long.MAX_VALUE : now + spec.interval);
            spec.onHit.accept(this, t);
            if (isRemoved()) return;
        }
    }

    private static double carryRatio(LivingEntity t) {
        double r = 1 - t.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE);
        return dev.kiso.ninkai.combat.Boss.is(t) ? Math.min(0.2, r) : r;
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        if (!rows.isEmpty()) PacketDistributor.sendToPlayer(player, new WaveRowsPayload(getId(), 0, (float) front, List.copyOf(rows)));
    }

    // ------------------------------------------------------------ クライアント

    /** 通信から呼ばれる */
    public void receive(WaveRowsPayload p) {
        for (int i = 0; i < p.rows().size(); i++) {
            int at = p.first() + i;
            if (at < rows.size()) rows.set(at, p.rows().get(i));
            else if (at == rows.size()) rows.add(p.rows().get(i));
        }
        if (age <= 1 || Math.abs(p.front() - front) > 4) front = frontO = p.front();
        else drift = p.front() - front;
    }

    @Override
    protected void clientTick() {
        frontO = front;
        if (ending() || rows.isEmpty()) return;
        // 1tick程度の遅れは無視し、大きなずれだけをゆっくり詰める
        double fix = Math.abs(drift) > speed() * 1.5 ? drift * 0.15 : 0;
        drift -= fix;
        front = Math.min(rows.size() - 1, front + speed() + fix);
        Vec3 c = ground(front, 0);
        if (!Double.isNaN(c.y)) setPos(c);
    }

    public static final class Builder extends JutsuEntity.Builder<Builder, JutsuWave> {
        private float width = 7, spread, height = 3, speed = 0.6F, length = 24, thickness = 6, carry, body = 0.6F, turn = 4;
        private int columns, climb = 3, interval;
        private boolean plants;
        @Nullable private ToDoubleFunction<JutsuWave> steer;
        @Nullable private Consumer<JutsuWave> onTick, onEnd;
        @Nullable private BiConsumer<JutsuWave, Row> onRow;
        @Nullable private BiConsumer<JutsuWave, LivingEntity> onHit;

        Builder(@Nullable JutsuContext ctx, LivingEntity owner, String kind) {
            super(ctx, owner, kind);
            this.life = 400;
            this.fade = 20;
        }

        /** 幅。spreadPerBlock は1ブロック進むごとに左右へ広がる量 */
        public Builder width(float blocks, float spreadPerBlock) { this.width = blocks; this.spread = spreadPerBlock; return this; }
        public Builder width(float blocks) { return width(blocks, 0); }
        public Builder height(float blocks) { this.height = blocks; return this; }
        public Builder speed(float perTick) { this.speed = perTick; return this; }
        /** 進む距離 */
        public Builder length(float blocks) { this.length = blocks; return this; }
        /** 前線から尾までの厚み */
        public Builder thickness(float blocks) { this.thickness = blocks; return this; }
        /** 登れる段差（ブロック）。大津波なら 6 以上 */
        public Builder climb(int blocks) { this.climb = blocks; return this; }
        /** 触れた相手を波の速さの何割で運ぶか */
        public Builder carry(float ratio) { this.carry = ratio; return this; }
        /** 前線から厚みの何割までを当たり判定にするか（既定0.6） */
        public Builder body(float ratio) { this.body = ratio; return this; }
        /** 1体につき何tickごとに当てるか。0（既定）なら1回きり */
        public Builder every(int ticks) { this.interval = ticks; return this; }
        /** 草花・葉などの軽いブロックを巻き上げて運ぶ（地形設定に従い、あとで戻る） */
        public Builder sweepPlants() { this.plants = true; return this; }
        /** 進む向き（yaw）を毎列で決める。degreesPerBlock までしか曲がらない */
        public Builder steer(float degreesPerBlock, ToDoubleFunction<JutsuWave> yaw) { this.turn = degreesPerBlock; this.steer = yaw; return this; }
        public Builder onTick(Consumer<JutsuWave> f) { this.onTick = f; return this; }
        /** 前線が新しい列に着くたび（地面を泥や雪に変える時に使う） */
        public Builder onRow(BiConsumer<JutsuWave, Row> f) { this.onRow = f; return this; }
        public Builder onHit(BiConsumer<JutsuWave, LivingEntity> f) { this.onHit = f; return this; }
        public Builder onEnd(Consumer<JutsuWave> f) { this.onEnd = f; return this; }

        /** pos の足元から direction（水平成分だけ使う）へ走らせる */
        public JutsuWave start(Vec3 pos, Vec3 direction) {
            JutsuWave w = place(new JutsuWave(JutsuEntities.WAVE.get(), level), pos);
            w.spec = this;
            w.heading = (float) (Mth.atan2(-direction.x, direction.z) * Mth.RAD_TO_DEG);
            if (columns == 0) columns = Mth.clamp(Math.round(width + spread * length), 1, 48) + 1;
            w.entityData.set(HEIGHT, height);
            w.entityData.set(SPEED, speed);
            w.entityData.set(THICKNESS, thickness);
            w.entityData.set(LENGTH, length);
            level.addFreshEntity(w);
            return w;
        }
    }
}
