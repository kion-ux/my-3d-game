package dev.kiso.ninkai.jutsu.pack.doton;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuEntity;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.CastManager;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.jutsu.JutsuMode;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * 土遁・浮岩群: 足もとの大地から六つの大岩を抉り出し、身の周りに巡らせる術装。岩はその土地の物で、通った下の地面に砂紋を掻く。
 * 飛岩=まっすぐ撃ち抜く、落岩=山なりに頭上へ落とす。右クリックで岩を噛み合わせて石垣にし、正面の攻撃を受ける（受けすぎると岩が割れる）。F で残り全部を撃ち放つ。
 * 巡る岩に触れた敵は弾き飛ばされる。岩を使い切ると術は解ける。
 */
public final class Fugangun extends Jutsu {
    public static final int STONES = 6;
    /** fxParam: 下6桁が残っている岩、その上が石垣の印 */
    public static final int WALL = 1 << STONES;
    /** 岩の半径 */
    public static final float SIZE = 0.62F;
    /** 岩ひとつが割れるまでに石垣が受ける傷 */
    private static final float TOUGH = 11;
    private static final List<JutsuZone> RINGS = new ArrayList<>();

    public Fugangun(Properties p) {
        super(p);
        NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, Fugangun::block);
    }

    private static final class Iwa {
        @Nullable JutsuZone ring;
        int mask = WALL - 1, now, ready = 12, serial, slot;
        boolean wall, held, over;
        float worn;

        void tell() {
            if (ring != null) ring.setParam(mask | (wall ? WALL : 0));
        }

        int left() {
            return Integer.bitCount(mask);
        }
    }

    // ------------------------------------------------------------ 岩の居場所（サーバーと見た目で同じ式）

    /** i 番の岩が巡っている所。輪は前が低く後ろが高く傾いていて、術者の視界と正面を塞がない */
    public static Vec3 seat(int i, float t, Vec3 feet, float yaw) {
        double a = Math.toRadians(i * 60 + t * 6.2), r = i % 2 == 0 ? 2.05 : 2.75;
        double x = Math.sin(a) * r, z = Math.cos(a) * r, y = Math.toRadians(yaw);
        double front = (x * -Math.sin(y) + z * Math.cos(y)) / r;
        return feet.add(x, 1.45 - 0.88 * front + 0.16 * Math.sin(t * 0.13 + i * 1.9) + (i % 2 == 0 ? 0 : 0.28), z);
    }

    /** 石垣になった時の、k 番目の石の場所。下段から積む */
    public static Vec3 stack(int k, int n, Vec3 feet, float yaw) {
        int low = (n + 1) / 2;
        boolean up = k >= low;
        int row = up ? n - low : low, col = up ? k - low : k;
        double side = (col - (row - 1) * 0.5) * 1.02 + (up && row == low ? 0.16 : 0), y = Math.toRadians(yaw);
        Vec3 f = new Vec3(-Math.sin(y), 0, Math.cos(y)), s = new Vec3(-f.z, 0, f.x);
        return feet.add(f.scale(1.85 - side * side * 0.16)).add(s.scale(side)).add(0, up ? 1.30 : 0.42, 0);
    }

    /** 残っている岩の中で i 番は何番目か */
    public static int order(int mask, int i) {
        return Integer.bitCount(mask & ((1 << i) - 1));
    }

    // ------------------------------------------------------------ 出す

    @Override
    public void execute(JutsuContext ctx) {
        Iwa o = ctx.data(Iwa.class, Iwa::new);
        RINGS.removeIf(JutsuEntity::isRemoved);
        o.ring = JutsuZone.make(ctx, "doton/fugangun/iwa").cylinder(1, 2).life(1_000_000).fade(24).attach(ctx.caster).place();
        o.tell();
        RINGS.add(o.ring);
        ctx.sound("doton.fugangun.nuku", 1.5F, 1F);
        Vec3 feet = ctx.caster.position();
        float yaw = ctx.caster.getYRot();
        // 岩の分だけ地面が抉れる
        for (int i = 0; i < STONES; i++) {
            int k = i;
            ctx.later(1 + i, () -> {
                Vec3 s = seat(k, 1 + k, feet, yaw), g = ctx.groundOr(new Vec3(s.x, feet.y + 0.5, s.z), 1, 3);
                if (Math.abs(g.y - feet.y) < 2.5) Terrain.by(ctx).noRim().lasting(160).debris(2, 0.2F).crater(g, 1.0, 1.1);
                for (LivingEntity t : ctx.enemies(g, 1.5)) Hit.of(ctx).share(0.14F).from(feet).knockback(0.8).launch(0.45).every("fugangun.rise", 20).apply(t);
            });
        }
    }

    @Override
    public JutsuMode mode() { return new Mode(); }

    private static final class Mode extends JutsuMode {
        @Override public ResourceLocation id() { return NkId.of("fugangun"); }

        @Override public List<Slot> slots() { return List.of(slot(1), slot(2)); }

        @Override public int maxAmmo() { return STONES; }

        private static Slot slot(int n) {
            return new Slot("mode.ninkai.fugangun.slot" + n, NkId.of("textures/jutsu/mode/fugangun_" + n + ".png"));
        }

        @Nullable
        private static Iwa of(ServerPlayer p) {
            JutsuContext ctx = CastManager.modeContext(p);
            return ctx == null ? null : ctx.data(Iwa.class);
        }

        @Override
        public void tick(ServerPlayer p, int slot, int ticks) {
            JutsuContext ctx = CastManager.modeContext(p);
            Iwa o = of(p);
            if (ctx == null || o == null) return;
            o.now = ticks;
            if (o.ring != null && o.ring.isRemoved()) o.ring = null;
            if (o.left() == 0) {
                // 撃ち終えた姿勢を見せてから解く
                if (!o.over) {
                    o.over = true;
                    o.ready = ticks + 14;
                } else if (ticks >= o.ready) CastManager.exitMode(p);
                return;
            }
            if (o.wall) shield(ctx, o);
            else if (ticks % 2 == 0 && ticks > 8) brush(ctx, o);
            if (o.held && !o.wall && ticks >= o.ready) press(ctx, o, slot);
        }

        @Override
        public void slotChanged(ServerPlayer p, int from, int to) {
            Iwa o = of(p);
            JutsuContext ctx = CastManager.modeContext(p);
            if (o == null || ctx == null) return;
            o.slot = to;
            o.held = false;
            ctx.sound("doton.fugangun.ukeru", 0.4F, 1.25F);
        }

        @Override
        public void primary(ServerPlayer p, int slot, boolean pressed) {
            JutsuContext ctx = CastManager.modeContext(p);
            Iwa o = of(p);
            if (ctx == null || o == null) return;
            o.held = pressed;
            if (pressed && !o.wall && o.now >= o.ready) press(ctx, o, slot);
        }

        @Override
        public void secondary(ServerPlayer p, int slot, boolean pressed) {
            JutsuContext ctx = CastManager.modeContext(p);
            Iwa o = of(p);
            if (ctx == null || o == null || o.ring == null || o.wall == pressed || pressed && (o.left() == 0 || o.now < 8)) return;
            o.wall = pressed;
            o.tell();
            if (pressed) {
                ctx.anim("cast_double_palm");
                ctx.sound("doton.fugangun.ishigaki", 1F, 1F);
            } else o.ready = o.now + 4;
        }

        /** F: 残り全部を撃ち放つ */
        @Override
        public void special(ServerPlayer p, int slot, boolean pressed) {
            JutsuContext ctx = CastManager.modeContext(p);
            Iwa o = of(p);
            if (!pressed || ctx == null || o == null || o.ring == null || o.left() == 0 || o.now < 10) return;
            o.wall = false;
            o.held = false;
            int n = o.left();
            o.ready = o.now + 4 + n * 2;
            o.tell();
            ctx.anim("cast_double_palm");
            ctx.sound("doton.fugangun.haku", 1.4F, 1F);
            LivingEntity prey = ctx.target(48, 14);
            for (int k = 0; k < n; k++) ctx.later(2 + k * 2, () -> fly(ctx, o, prey, true));
        }

        @Override
        public void exit(ServerPlayer p) {
            JutsuContext ctx = CastManager.modeContext(p);
            Iwa o = of(p);
            if (o == null || o.ring == null) return;
            o.held = false;
            o.wall = false;
            o.tell();
            o.ring.finish();
            if (ctx != null && o.left() > 0) ctx.sound("doton.fugangun.ataru", 0.7F, 0.85F);
        }
    }

    private static void press(JutsuContext ctx, Iwa o, int slot) {
        if (o.ring == null || o.left() == 0 || o.over) return;
        o.ready = o.now + (slot == 0 ? 7 : 11);
        ctx.anim(slot == 1 ? "cast_throw_side" : o.serial % 2 == 0 ? "cast_palm" : "cast_throw_side");
        LivingEntity prey = ctx.target(48, 9);
        ctx.later(slot == 0 ? 2 : 3, () -> {
            if (slot == 0) fly(ctx, o, prey, false);
            else lob(ctx, o);
        });
    }

    /** 次に撃つ岩: いちばん狙いに近い所を巡っている物。番号を返して輪から外す */
    private static int take(JutsuContext ctx, Iwa o) {
        int best = -1;
        double most = -9;
        Vec3 look = ctx.look();
        for (int i = 0; i < STONES; i++) {
            if ((o.mask & 1 << i) == 0) continue;
            double d = seat(i, o.ring.age(), ctx.caster.position(), ctx.caster.getYRot()).subtract(ctx.eye()).normalize().dot(look);
            if (d > most) {
                most = d;
                best = i;
            }
        }
        if (best >= 0) {
            o.mask &= ~(1 << best);
            o.serial++;
            o.tell();
            if (ctx.caster instanceof ServerPlayer p) CastManager.setAmmo(p, o.left());
        }
        return best;
    }

    private static void fly(JutsuContext ctx, Iwa o, @Nullable LivingEntity prey, boolean all) {
        if (o.ring == null) return;
        Vec3 feet = ctx.caster.position();
        int i = take(ctx, o);
        if (i < 0) return;
        Vec3 from = clearOf(ctx, seat(i, o.ring.age(), feet, ctx.caster.getYRot()));
        var b = JutsuProjectile.make(ctx, "doton/fugangun/tobi").from(from).speed(all ? 1.75F : 1.9F).gravity(0.012F).radius(0.55F).scale(1).param(i).life(60).fade(1)
            .target(prey != null && prey.isAlive() ? prey : null).homing(all ? 5 : 3, 6).onImpact(p -> strike(ctx, p, i, all ? 0.21F : 0.23F, 1.7));
        if (prey == null) b.aim(Targets.aimPoint(ctx.caster, 48));
        else b.aim(Targets.center(prey));
        if (all) b.spread(2.5F);
        b.shoot();
        ctx.soundAt(from, "doton.fugangun.utsu", all ? 0.8F : 1.2F, 0.95F + 0.03F * i);
    }

    private static void lob(JutsuContext ctx, Iwa o) {
        if (o.ring == null) return;
        int i = take(ctx, o);
        if (i < 0) return;
        Vec3 from = clearOf(ctx, seat(i, o.ring.age(), ctx.caster.position(), ctx.caster.getYRot())), at = ctx.aimGround(34);
        LivingEntity prey = ctx.target(34, 9);
        if (prey != null) at = prey.position().add(prey.getDeltaMovement().multiply(10, 0, 10));
        // 高く上げて真上から落とす
        double d = Math.sqrt(from.subtract(at).horizontalDistanceSqr()), g = 0.11, top = Math.max(from.y, at.y) + 4.5 + d * 0.14;
        double up = Math.sqrt(2 * g * (top - from.y)), time = up / g + Math.sqrt(2 * (top - at.y) / g);
        Vec3 v = at.subtract(from).multiply(1 / time, 0, 1 / time).add(0, up, 0);
        ctx.fx("nerai", at).params((float) time).range(64).send();
        JutsuProjectile.make(ctx, "doton/fugangun/tobi").from(from).direction(v).speed((float) v.length()).gravity((float) g).radius(0.6F).scale(1.25F).param(i).life(90).fade(1)
            .onImpact(p -> strike(ctx, p, i, 0.27F, 2.8)).shoot();
        ctx.soundAt(from, "doton.fugangun.utsu", 1.2F, 0.8F);
    }

    /** 壁の中を巡っている岩は、目の前から出す */
    private static Vec3 clearOf(JutsuContext ctx, Vec3 from) {
        return Targets.clear(ctx.level, ctx.eye(), from, ctx.caster) ? from : ctx.eye().add(ctx.look().scale(0.9));
    }

    /** 着弾: 岩が砕け散り、破片が周りを巻き込む */
    private static void strike(JutsuContext ctx, JutsuProjectile p, int i, float share, double r) {
        Vec3 at = p.position(), v = p.getDeltaMovement(), d = v.lengthSqr() > 1.0e-4 ? v.normalize() : ctx.look();
        ctx.fx("ataru", at).dir(d).scale(p.fxScale()).params(i, (float) r).range(80).send();
        ctx.soundAt(at, "doton.fugangun.ataru", 1.3F, 0.94F + 0.02F * i);
        boolean lob = r > 2;
        for (LivingEntity t : ctx.enemies(at, r)) {
            boolean core = t.getBoundingBox().inflate(0.75).contains(at) || Targets.center(t).distanceToSqr(at) < 1.6;
            Hit h = Hit.of(ctx).via(p).share(core ? share : share * 0.6F).heavy().from(lob ? at : at.subtract(d.scale(2))).knockback(lob ? 0.55 : 1.0).launch(lob ? 0.5 : 0.22).hitstop(core ? 3 : 1);
            h.apply(t);
        }
        Vec3 g = ctx.groundOr(at.add(0, 0.6, 0), 0.5, 1.6);
        if (at.y - g.y < 1.4) Terrain.by(ctx).lasting(200).debris(lob ? 7 : 3, 0.35F).crater(g, lob ? 1.9 : 1.2, lob ? 1.4 : 0.9);
    }

    /** 巡る岩に触れた敵を弾く */
    private static void brush(JutsuContext ctx, Iwa o) {
        if (o.ring == null) return;
        List<LivingEntity> near = ctx.enemies(ctx.caster.position().add(0, 1, 0), 4.2);
        if (near.isEmpty()) return;
        for (int i = 0; i < STONES; i++) {
            if ((o.mask & 1 << i) == 0) continue;
            Vec3 at = seat(i, o.ring.age(), ctx.caster.position(), ctx.caster.getYRot());
            for (LivingEntity t : near) {
                if (!t.getBoundingBox().inflate(0.5).contains(at)) continue;
                if (Hit.of(ctx).share(0.07F).from(ctx.caster.position()).knockback(0.9).launch(0.2).every("fugangun.brush", 16).apply(t).landed()) {
                    ctx.fx("fureru", at).dir(at.subtract(ctx.caster.position())).range(48).send();
                    ctx.soundAt(at, "doton.fugangun.ukeru", 1F, 0.9F);
                }
            }
        }
    }

    // ------------------------------------------------------------ 石垣

    /** 飛んで来る物を石垣で止める */
    private static void shield(JutsuContext ctx, Iwa o) {
        Vec3 look = ctx.look().multiply(1, 0, 1).normalize(), c = ctx.caster.position().add(look.scale(1.85)).add(0, 0.95, 0);
        for (Entity e : ctx.level.getEntities(ctx.caster, ctx.caster.getBoundingBox().inflate(4.5), e -> e instanceof Projectile || e instanceof JutsuProjectile)) {
            Vec3 v = e.getDeltaMovement();
            if (v.lengthSqr() < 0.02 || v.dot(look) > 0) continue;
            if (e instanceof JutsuProjectile j ? j.owner() == ctx.caster || j.owner() == null || !ctx.isEnemy(j.owner()) || j.radius() > 1.2F : ((Projectile) e).getOwner() == ctx.caster) continue;
            // この tick のうちに石垣の面を越えるか
            double now = e.position().subtract(c).dot(look), next = now + v.dot(look);
            Vec3 at = e.position().add(v.scale(Mth.clamp(now / Math.max(0.01, now - next), 0, 1)));
            if (now < -0.6 || next > 0.7 || at.subtract(c).multiply(1, 0, 1).length() > 1.9 || at.y < c.y - 1.6 || at.y > c.y + 1.3) continue;
            if (e instanceof JutsuProjectile j) j.detonate();
            else e.discard();
            wear(ctx, o, at, 4);
        }
    }

    private static void wear(JutsuContext ctx, Iwa o, Vec3 at, float hurt) {
        o.worn += hurt;
        boolean gone = o.worn >= TOUGH && o.left() > 0;
        int i = -1;
        if (gone) {
            o.worn = 0;
            i = 31 - Integer.numberOfLeadingZeros(o.mask);
            at = stack(o.left() - 1, o.left(), ctx.caster.position(), ctx.caster.getYRot());
            o.mask &= ~(1 << i);
            if (o.left() == 0) o.wall = false;
            o.tell();
            if (ctx.caster instanceof ServerPlayer p) CastManager.setAmmo(p, o.left());
        }
        ctx.fx(gone ? "ataru" : "fureru", at).dir(gone ? ctx.forward().scale(0.4).add(0, 0.6, 0) : ctx.forward()).params(Math.max(i, 0), 0).range(64).send();
        ctx.soundAt(at, gone ? "doton.fugangun.ataru" : "doton.fugangun.ukeru", 1F, 1F);
    }

    /** 石垣の正面で受けた傷を減らす */
    private static void block(LivingIncomingDamageEvent e) {
        LivingEntity v = e.getEntity();
        Vec3 from = e.getSource().getSourcePosition();
        if (RINGS.isEmpty() || v.level().isClientSide || from == null) return;
        for (JutsuZone z : RINGS) {
            if (z.isRemoved() || z.ending() || z.owner() != v || ((int) z.fxParam() & WALL) == 0 || z.ctx == null) continue;
            Iwa o = z.ctx.data(Iwa.class);
            Vec3 to = from.subtract(v.position()).multiply(1, 0, 1).normalize(), f = Vec3.directionFromRotation(0, v.getYRot());
            if (o == null || to.dot(f) < 0.3) return;
            float full = e.getAmount();
            e.setAmount(full * 0.22F);
            wear(z.ctx, o, v.position().add(to.scale(1.9)).add(0, 1, 0), full);
            return;
        }
    }
}
