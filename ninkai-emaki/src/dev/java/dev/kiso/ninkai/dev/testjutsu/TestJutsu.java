package dev.kiso.ninkai.dev.testjutsu;

import static dev.kiso.ninkai.jutsu.HandSign.I;
import static dev.kiso.ninkai.jutsu.HandSign.INU;
import static dev.kiso.ninkai.jutsu.HandSign.MI;
import static dev.kiso.ninkai.jutsu.HandSign.NE;
import static dev.kiso.ninkai.jutsu.HandSign.TORA;
import static dev.kiso.ninkai.jutsu.HandSign.TORI;
import static dev.kiso.ninkai.jutsu.HandSign.UMA;
import static dev.kiso.ninkai.jutsu.HandSign.USHI;

import dev.kiso.ninkai.jutsu.CastManager;
import dev.kiso.ninkai.jutsu.HandSign;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.jutsu.JutsuMode;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import java.util.List;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 詠唱の仕組みを試すための術（開発ハーネスだけに入る。製品の jar には含まれない）。
 * 方式ごとに1つ、バニラの粒子で「何が起きたか」が一目で分かる。覚える: {@code /ninkai learn ninkai_dev:test/instant} または {@code learn all}
 */
public final class TestJutsu {
    private static final DeferredRegister<Jutsu> REG = DeferredRegister.create(NkJutsu.REGISTRY_KEY, "ninkai_dev");

    public static final DeferredHolder<Jutsu, Jutsu> INSTANT = REG.register("test/instant", () -> new Instant(props(School.KATON, JutsuRank.D, TORA, TORA).chakra(12).cooldown(30).pose("cast_palm").ai(0, 16)));
    public static final DeferredHolder<Jutsu, Jutsu> CHARGE = REG.register("test/charge", () -> new Charge(props(School.RAITON, JutsuRank.C, USHI, USHI, TORA).chakra(30).cooldown(60).charge(40).pose("cast_orb").ai(3, 18)));
    public static final DeferredHolder<Jutsu, Jutsu> CHANNEL = REG.register("test/channel", () -> new Channel(props(School.SUITON, JutsuRank.C, MI, MI, TORA).chakra(12).cooldown(60).channel(80, 18F).pose("cast_breath_big").ai(0, 9)));
    public static final DeferredHolder<Jutsu, Jutsu> TOGGLE = REG.register("test/toggle", () -> new Toggle(props(School.FUTON, JutsuRank.D, TORI, TORI).chakra(10).cooldown(40).toggle(8F).pose("cast_aura").ai(0, 10)));
    public static final DeferredHolder<Jutsu, Jutsu> MODE = REG.register("test/mode", () -> new ModeJutsu(props(School.NINPO, JutsuRank.B, HandSign.GASSHO, HandSign.GASSHO).chakra(20).cooldown(80).mode(3F).pose("cast_scroll")));
    public static final DeferredHolder<Jutsu, Jutsu> FOLLOW = REG.register("test/follow", () -> new Follow(props(School.DOTON, JutsuRank.C, I, INU, I).chakra(20).cooldown(60).pose("cast_ground").ai(2, 14)));
    /** 印なし（体術の経路） */
    public static final DeferredHolder<Jutsu, Jutsu> SIGNLESS = REG.register("test/signless", () -> new Instant(props(School.TAIJUTSU, JutsuRank.D).chakra(8).cooldown(20).pose("tai_renga").ai(0, 4)));
    /** 標的がいないと不発になる（払い戻しの確認） */
    public static final DeferredHolder<Jutsu, Jutsu> FIZZLE = REG.register("test/fizzle", () -> new Fizzle(props(School.EITON, JutsuRank.D, NE, NE).chakra(25).cooldown(60)));
    /** わざと例外を投げる（後片付けの確認） */
    public static final DeferredHolder<Jutsu, Jutsu> BROKEN = REG.register("test/broken", () -> new Broken(props(School.EITON, JutsuRank.D, NE, UMA, NE).chakra(5).cooldown(20).channel(60, 0F)));

    private TestJutsu() {}

    public static void init(IEventBus modBus) {
        REG.register(modBus);
    }

    private static Jutsu.Properties props(School school, JutsuRank rank, HandSign... signs) {
        return Jutsu.props(school, rank, signs);
    }

    static void line(ServerLevel level, ParticleOptions p, Vec3 from, Vec3 to) {
        int n = (int) Math.max(2, from.distanceTo(to) * 3);
        for (int i = 0; i <= n; i++) {
            Vec3 v = from.lerp(to, i / (double) n);
            level.sendParticles(p, v.x, v.y, v.z, 1, 0, 0, 0, 0);
        }
    }

    static void ring(ServerLevel level, ParticleOptions p, Vec3 c, double r) {
        for (int i = 0; i < 40; i++) {
            double a = i / 40.0 * Math.PI * 2;
            level.sendParticles(p, c.x + Math.cos(a) * r, c.y + 0.1, c.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
        }
    }

    static void hurt(JutsuContext ctx, LivingEntity e, float amount) {
        e.hurt(ctx.level.damageSources().indirectMagic(ctx.caster, ctx.caster), amount);
    }

    private abstract static class Base extends Jutsu {
        private final String icon;

        Base(Properties p, String icon) {
            super(p);
            this.icon = icon;
        }

        @Override
        public ResourceLocation icon() {
            return ResourceLocation.withDefaultNamespace("textures/item/" + icon + ".png");
        }
    }

    /** 右手から照準点へ炎の線。狙った敵に基準ダメージ */
    private static final class Instant extends Base {
        Instant(Properties p) { super(p, "blaze_powder"); }

        @Override
        public void execute(JutsuContext ctx) {
            Vec3 hand = ctx.rightHand(), at = ctx.aim(16);
            line(ctx.level, ParticleTypes.FLAME, hand, at);
            ctx.level.sendParticles(ParticleTypes.LAVA, at.x, at.y, at.z, 12, 0.2, 0.2, 0.2, 0);
            LivingEntity t = ctx.target(16);
            if (t != null) hurt(ctx, t, ctx.damage());
        }
    }

    /** 溜めたぶんだけ大きな輪が照準の地面に広がる */
    private static final class Charge extends Base {
        Charge(Properties p) { super(p, "nether_star"); }

        @Override
        public void execute(JutsuContext ctx) {
            Vec3 at = ctx.aimGround(24);
            line(ctx.level, ParticleTypes.ELECTRIC_SPARK, ctx.hands(), at);
            double r = ctx.byCharge(1F, 5F);
            ctx.every(4, 2, i -> ring(ctx.level, ParticleTypes.SOUL_FIRE_FLAME, at, r * (i + 1) / 4));
            for (LivingEntity e : ctx.enemies(at, r)) hurt(ctx, e, ctx.damage() * ctx.byCharge(0.4F, 1F));
        }
    }

    /** 口元から水しぶきの円錐 */
    private static final class Channel extends Base {
        Channel(Properties p) { super(p, "water_bucket"); }

        @Override
        public void channelTick(JutsuContext ctx) {
            Vec3 m = ctx.mouth(), d = ctx.aimFrom(m, 12);
            for (int i = 0; i < 12; i++) {
                ctx.level.sendParticles(ParticleTypes.SPLASH, m.x + d.x * i * 0.7, m.y + d.y * i * 0.7, m.z + d.z * i * 0.7, 3, i * 0.06, i * 0.06, i * 0.06, 0);
            }
            if (ctx.tick % 10 == 0) for (LivingEntity e : ctx.enemiesInCone(m, d, 9, 25F)) hurt(ctx, e, ctx.damage(0.15F));
        }

        @Override
        public void channelEnd(JutsuContext ctx) {
            if (!ctx.aborted()) ring(ctx.level, ParticleTypes.CLOUD, ctx.caster.position(), 2);
        }
    }

    /** オンの間、足元に雲の輪 */
    private static final class Toggle extends Base {
        Toggle(Properties p) { super(p, "feather"); }

        @Override
        public void toggleOn(JutsuContext ctx) { ring(ctx.level, ParticleTypes.HAPPY_VILLAGER, ctx.caster.position(), 1.5); }

        @Override
        public void toggleTick(JutsuContext ctx) {
            if (ctx.tick % 5 == 0) ring(ctx.level, ParticleTypes.CLOUD, ctx.caster.position(), 1);
        }

        @Override
        public void toggleOff(JutsuContext ctx) { ring(ctx.level, ParticleTypes.SMOKE, ctx.caster.position(), 1.5); }
    }

    /** 足元に輪 → 追撃で上へ噴き上がる柱 */
    private static final class Follow extends Base {
        Follow(Properties p) { super(p, "clay_ball"); }

        private static final class Spot { Vec3 at; }

        @Override
        public void execute(JutsuContext ctx) {
            Spot s = ctx.data(Spot.class, Spot::new);
            s.at = ctx.aimGround(14);
            ring(ctx.level, ParticleTypes.CRIT, s.at, 2);
        }

        @Override
        public FollowUp followUp() {
            return new FollowUp("jutsu.ninkai_dev.test.follow.follow", 10, 60, ctx -> {
                Vec3 at = ctx.data(Spot.class).at;
                ctx.every(12, i -> ctx.level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + i * 0.5, at.z, 1, 0, 0, 0, 0));
                for (LivingEntity e : ctx.enemies(at, 2.5)) hurt(ctx, e, ctx.damage());
            });
        }
    }

    private static final class Fizzle extends Base {
        Fizzle(Properties p) { super(p, "ender_pearl"); }

        @Override
        public void execute(JutsuContext ctx) {
            LivingEntity t = ctx.target(16);
            if (t == null) ctx.fizzle(Component.translatable("jutsu.ninkai_dev.test.fizzle.none"));
            else hurt(ctx, t, ctx.damage());
        }
    }

    private static final class Broken extends Base {
        Broken(Properties p) { super(p, "barrier"); }

        @Override
        public void channelTick(JutsuContext ctx) {
            if (ctx.tick == 5) throw new IllegalStateException("開発用: わざと投げた例外");
        }
    }

    /** 術装: 3スロット・弾6。左=撃つ(弾-1) 右=盾の輪 F=弾を込め直す */
    private static final class ModeJutsu extends Base {
        ModeJutsu(Properties p) { super(p, "crossbow_standby"); }

        @Override
        public JutsuMode mode() { return new Mode(); }

        private static final class Mode extends JutsuMode {
            private static final ParticleOptions[] SHOT = {ParticleTypes.FLAME, ParticleTypes.SOUL_FIRE_FLAME, ParticleTypes.CHERRY_LEAVES};

            @Override public ResourceLocation id() { return ResourceLocation.fromNamespaceAndPath("ninkai_dev", "test_mode"); }

            @Override
            public List<Slot> slots() {
                return List.of(slot(1, "flint_and_steel"), slot(2, "soul_lantern"), slot(3, "pink_dye"));
            }

            private static Slot slot(int n, String icon) {
                return new Slot("mode.ninkai_dev.test.slot" + n, ResourceLocation.withDefaultNamespace("textures/item/" + icon + ".png"));
            }

            @Override public int maxAmmo() { return 6; }

            @Override public void enter(ServerPlayer p, JutsuContext ctx) { ring(ctx.level, ParticleTypes.END_ROD, p.position(), 1.5); }

            @Override
            public void tick(ServerPlayer p, int slot, int ticks) {
                if (ticks % 10 == 0) ring(p.serverLevel(), SHOT[slot], p.position(), 0.8);
            }

            @Override public void slotChanged(ServerPlayer p, int from, int to) { ring(p.serverLevel(), SHOT[to], p.position(), 1.2); }

            @Override
            public void primary(ServerPlayer p, int slot, boolean pressed) {
                JutsuContext ctx = CastManager.modeContext(p);
                if (!pressed || ctx == null || !CastManager.useAmmo(p)) return;
                line(ctx.level, SHOT[slot], ctx.rightHand(), ctx.aim(20));
                LivingEntity t = ctx.target(20);
                if (t != null) hurt(ctx, t, ctx.damage(0.3F));
            }

            @Override
            public void secondary(ServerPlayer p, int slot, boolean pressed) {
                if (pressed) ring(p.serverLevel(), ParticleTypes.ENCHANTED_HIT, p.position().add(0, 1, 0), 1.2);
            }

            @Override public void special(ServerPlayer p, int slot, boolean pressed) { if (pressed) CastManager.setAmmo(p, maxAmmo()); }

            @Override public void exit(ServerPlayer p) { ring(p.serverLevel(), ParticleTypes.LARGE_SMOKE, p.position(), 1.5); }
        }
    }
}
