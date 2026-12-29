package dev.kiso.ninkai.client.fx;

import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.jutsu.School;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * レシピに渡される発火情報と、演出を組み立てる道具一式。
 *
 * <pre>{@code
 * FxRegistry.register("katon/xxx/burst", c -> {
 *     FxStyle boom = FxStyle.sprite("fire_burst").ramp(FxRamp.FIRE);
 *     c.draw(12, (d, t, age) -> d.billboard(boom.frameAt(t), c.pos, 2F * c.scale, 0));
 *     c.emit("spark").ramp(FxRamp.SPARK).speed(0.2F, 0.6F).gravity(0.04F).bounce(0.4F).streak(1).size(0.05F).burst(30);
 *     c.light(6, 0xFF8030, 2.5F, 14);
 *     c.after(2, () -> FxScreen.shake(0.4F, 8, c.pos, 24));
 * });
 * }</pre>
 */
public class FxContext {
    public final FxPayload raw;
    public final ClientLevel level;
    public final Vec3 pos;
    public final Vec3 dir;
    public final Vec3 target;
    public final float scale;
    public final RandomSource random;
    @Nullable private FxGround ground;

    public FxContext(FxPayload p) {
        this.raw = p;
        this.level = Minecraft.getInstance().level;
        this.pos = p.pos();
        this.dir = p.dir().lengthSqr() < 1e-8 ? new Vec3(0, 0, 1) : p.dir().normalize();
        this.target = p.target();
        this.scale = p.scale();
        this.random = RandomSource.create(p.seed());
    }

    /** 同じ発火情報のまま場所と向きだけ替える（レシピから別のレシピを呼ぶ時） */
    public FxContext with(Vec3 pos, Vec3 dir, float scale) {
        return new FxContext(new FxPayload(raw.id(), pos, dir, target, scale, raw.color(), raw.entityId(), raw.targetId(), random.nextInt(), raw.params()));
    }

    // ------------------------------------------------------------ 発火情報

    @Nullable
    public Entity entity() {
        return raw.entityId() < 0 ? null : level.getEntity(raw.entityId());
    }

    @Nullable
    public Entity targetEntity() {
        return raw.targetId() < 0 ? null : level.getEntity(raw.targetId());
    }

    public float param(int i, float fallback) {
        return i < raw.params().length ? raw.params()[i] : fallback;
    }

    /** 送信側が color を指定していなければ fallback */
    public int color(int fallback) {
        return raw.color() == -1 ? fallback : raw.color();
    }

    /** 発火側が選んだ色の階段。系統色ならその系統の階段、色の指定が無ければ fallback */
    public FxRamp ramp(FxRamp fallback) {
        int c = raw.color();
        if (c == -1) return fallback;
        for (School s : School.values()) {
            if (s.main == c || s.bright == c) return FxRamp.aura(s);
        }
        return FxRamp.of(FxRamp.mix(c, 0x100814, 0.65F), c, FxRamp.mix(c, 0xFFFFFF, 0.6F));
    }

    /** params[i] に入った系統番号（ordinal）。範囲外は fallback */
    public School school(int i, School fallback) {
        int o = Math.round(param(i, -1));
        School[] all = School.values();
        return o < 0 || o >= all.length ? fallback : all[o];
    }

    /** 発火主が自分（一人称の人）か。画面演出を本人だけに出す時に */
    public boolean mine() {
        return raw.entityId() >= 0 && Minecraft.getInstance().player != null && Minecraft.getInstance().player.getId() == raw.entityId();
    }

    /** 発火主の骨。発火主がいなければ pos に固定 */
    public FxAnchor bone(String name) {
        Entity e = entity();
        return e == null ? FxAnchor.at(pos, dir) : FxAnchor.bone(e, name);
    }

    /** 乱数 min..max */
    public float rand(float min, float max) {
        return min + (max - min) * random.nextFloat();
    }

    // ------------------------------------------------------------ 時間

    @FunctionalInterface
    public interface Painter {
        /** @param t 0..1 の進み @param age 小数つきの経過tick */
        void paint(FxDraw d, float t, float age);
    }

    private static final class Paint extends FxNode {
        private final Painter painter;

        Paint(int life, Painter p) {
            super(life);
            painter = p;
        }

        @Override
        protected void render(FxDraw d, float age) {
            painter.paint(d, life > 0 ? age / life : 0, age);
        }
    }

    /** life tick の間、毎フレーム描く。負なら kill まで */
    public FxNode draw(int life, Painter p) {
        return FxEngine.add(new Paint(life, p));
    }

    /** delay tick 後から描き始める */
    public FxNode draw(int delay, int life, Painter p) {
        FxNode n = new Paint(life, p);
        n.delay = delay;
        return FxEngine.add(n);
    }

    /** ticks 後に一度だけ */
    public FxNode after(int ticks, Runnable r) {
        FxNode n = new FxNode(1) {
            @Override
            protected void tick() {
                r.run();
            }
        };
        n.delay = Math.max(0, ticks - 1);
        return FxEngine.add(n);
    }

    /** ticks の間、毎tick呼ぶ。引数は 0 からの経過tick */
    public FxNode every(int ticks, java.util.function.IntConsumer r) {
        return FxEngine.add(new FxNode(ticks) {
            @Override
            protected void tick() {
                r.accept(age);
            }
        });
    }

    // ------------------------------------------------------------ 部品

    /** 画像の粒。発火位置から */
    public FxEmitter emit(String sprite) {
        return emit(FxStyle.sprite(sprite));
    }

    public FxEmitter emit(FxStyle style) {
        return new FxEmitter(style.copy(), FxAnchor.at(pos), dir, random);
    }

    /** 残る跡（ひび・焦げ・墨・霜）。現れてから life tick で端から欠けて消える */
    public FxNode decal(FxStyle style, Vec3 at, float size, float yaw, int life) {
        return decal(style, at, new Vec3(0, 1, 0), size, yaw, life);
    }

    public FxNode decal(FxStyle style, Vec3 at, Vec3 normal, float size, float yaw, int life) {
        FxStyle s = style.copy();
        float base = style.erode;
        return draw(life, (d, t, age) -> {
            s.erode(base + (1 - base) * Mth.clamp((t - 0.65F) / 0.35F, 0, 1));
            float grow = Math.min(1F, 0.55F + age / 4F);
            d.decal(s, at, normal, size * grow, size * grow, yaw, Math.max(1.2F, size * 0.5F));
        });
    }

    /** 立ち上がってすぐ消える灯り */
    public FxNode light(float radius, int rgb, float power, int life) {
        return light(FxAnchor.at(pos), radius, rgb, power, life);
    }

    public FxNode light(FxAnchor a, float radius, int rgb, float power, int life) {
        FxPose p = new FxPose();
        return draw(life, (d, t, age) -> {
            if (!a.resolve(d.partial(), p)) return;
            float k = Math.min(1, 0.6F + age * 0.4F) * (1 - t) * (1 - t * 0.4F);
            d.anchor(p).light(p.pos(), radius * (p.view ? 0.35F : 1F) * (0.75F + 0.25F * Math.min(1, age / 3F)), rgb, power * k);
        });
    }

    /** 足元のブロックの破片。power 0.3=小 0.8=大爆発 */
    public void debris(Vec3 from, Vec3 dir, float spread, float power, int count, float size) {
        if (mizu.test(from)) {
            // 舞台が水の時は、土くれでなく飛沫
            emit("water_droplet").ramp(MIZU).at(from).ring(0.3F + size, 0.2F).dir(dir, 40 + 30 * Math.min(1, spread)).speed(power * 0.35F, power).gravity(0.05F).drag(0.97F).streak(1.6F).life(10, 24).size(0.05F, 0.10F + size * 0.3F).burst(Math.min(90, count + count / 2));
            return;
        }
        FxDebris.burst(level, from, dir, spread, power, count, size, random);
    }

    /** 実体の今の姿を固めた残像。life tick で欠けて消える */
    @Nullable
    public FxNode ghost(Entity e, FxStyle style, int life) {
        FxCapture c = FxCapture.entity(e, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
        if (c.isEmpty()) return null;
        Vec3 at = e.getPosition(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
        FxStyle s = style.copy();
        s.texture = c.texture;
        float a0 = s.alpha;
        return draw(life, (d, t, age) -> d.at(at).captured(s.erode(t * 0.95F).alpha(a0 * (1 - t * t)), c));
    }

    /** {@link #ghost} で使う皮の指定（実体から自動で決まるので null でよい） */
    public static FxStyle ghostStyle(FxRamp ramp, float glow) {
        return FxStyle.ghost(ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png")).ramp(ramp).glow(glow).fresnel(0.35F, 0.3F);
    }

    /** 発火位置のまわりの地面の高さ（最初の1回だけ測る） */
    public FxGround ground(float radius) {
        if (ground == null) ground = FxGround.around(level, pos, radius);
        return ground;
    }

    private static final FxRamp EARTH = FxRamp.stops(0F, 0x4A3524, 0.35F, 0x7D6147, 0.7F, 0xAC9070, 1F, 0xD6C2A0);
    private static final FxRamp MIZU = FxRamp.stops(0F, 0x14244C, 0.5F, 0x6F93C8, 1F, 0xEAF2FF);
    /** 足元が、舞台の水かどうか（名無の水鏡）。土埃と土くれが、飛沫に替わる */
    public static java.util.function.Predicate<Vec3> mizu = at -> false;

    /** 足元のブロックの色から作った塵の色階段 */
    public FxRamp dustRamp(Vec3 at) {
        if (mizu.test(at)) return MIZU;
        BlockState s = FxDebris.below(level, at);
        if (s == null) return FxRamp.from(0xB8A98A);
        BlockPos p = BlockPos.containing(at.x, at.y - 0.3, at.z);
        // 地図色のままでは草地が緑の煙になる。土の仲間は土埃の色そのもの
        if (s.is(net.minecraft.tags.BlockTags.DIRT)) return EARTH;
        int c = s.getMapColor(level, p).col;
        return FxRamp.from(FxRamp.mix(c == 0 ? 0xB8A98A : c, 0xC9B28C, 0.35F));
    }

    /** 実体を追う目標（{@link FxEmitter#attract} 用） */
    public static Supplier<Vec3> follow(Entity e, float height) {
        return () -> e.position().add(0, e.getBbHeight() * height, 0);
    }
}
