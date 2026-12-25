package dev.kiso.ninkai.item.souzou;

import dev.kiso.ninkai.fx.Fx;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 稽古場の並べ方と片づけ。置くのは実体だけで、世界のブロックは変えない。持ち主ひとりにつき一面 */
public final class Keikoba {
    public enum Plan {
        /** ひととおり: 弓なりに五体、歩く二体、奥に大木人 */
        DOUJOU("doujou"),
        /** 縦一列: 貫く術に */
        ICHIRETSU("ichiretsu"),
        /** 群れ: 広がる術に */
        MURE("mure"),
        /** 大木人ただ一体 */
        OOMONO("oomono");

        public final String id;

        Plan(String id) {
            this.id = id;
        }
    }

    private static final class Ground {
        Plan plan;
        final List<Entity> things = new ArrayList<>();
    }

    private static final Map<UUID, Ground> GROUNDS = new HashMap<>();

    private Keikoba() {}

    /** 次の並びを敷く。前の物は煙になって消える */
    static Plan lay(ServerPlayer p) {
        Ground g = GROUNDS.computeIfAbsent(p.getUUID(), k -> new Ground());
        boolean there = g.things.stream().anyMatch(e -> !e.isRemoved());
        Plan plan = g.plan == null || !there ? g.plan == null ? Plan.DOUJOU : g.plan : Plan.values()[(g.plan.ordinal() + 1) % Plan.values().length];
        wipe(g, false);
        g.plan = plan;
        Frame f = new Frame(p, g.things);
        switch (plan) {
            case DOUJOU -> {
                for (int i = -2; i <= 2; i++) f.dummy(KeikoDummy.Kind.TATSU, i * 2.7, 8.2 - Math.abs(i) * 0.75, 2 + Math.abs(i) * 2);
                f.walker(-4.6, 12.4, 4.4, 6);
                f.walker(4.6, 14.2, -4.4, 8);
                f.dummy(KeikoDummy.Kind.OOKII, 0, 18.5, 11);
                for (int i = -1; i <= 1; i++) f.prop(KeikoProp.Kind.MUSHIRO, i * 2.7, 6.1 - Math.abs(i) * 0.7, i * 7, 3);
                for (int s = -1; s <= 1; s += 2) {
                    f.prop(KeikoProp.Kind.ANDON, s * 7.6, 5.4, 0, 4);
                    f.prop(KeikoProp.Kind.ANDON, s * 7.0, 15.6, 0, 9);
                    f.prop(KeikoProp.Kind.HATA, s * 9.0, 11.0, 0, 7);
                }
            }
            case ICHIRETSU -> {
                for (int i = 0; i < 7; i++) f.dummy(KeikoDummy.Kind.TATSU, 0, 5.5 + i * 2.6, 2 + i);
                for (int i = 0; i < 4; i++) for (int s = -1; s <= 1; s += 2) f.prop(KeikoProp.Kind.ANDON, s * 2.6, 5.5 + i * 5.2, 0, 2 + i * 2);
                f.prop(KeikoProp.Kind.MUSHIRO, 0, 3.4, 0, 1);
            }
            case MURE -> {
                f.dummy(KeikoDummy.Kind.TATSU, 0, 10, 2);
                for (int i = 0; i < 6; i++) f.dummy(KeikoDummy.Kind.TATSU, 2.0 * Math.sin(i * Math.PI / 3), 10 + 2.0 * Math.cos(i * Math.PI / 3), 3 + i % 3);
                for (int i = 0; i < 8; i++) f.dummy(KeikoDummy.Kind.TATSU, 4.1 * Math.sin((i + 0.5) * Math.PI / 4), 10 + 4.1 * Math.cos((i + 0.5) * Math.PI / 4), 6 + i % 4);
                for (int i = 0; i < 4; i++) f.prop(KeikoProp.Kind.ANDON, 6.6 * Math.sin((i + 0.5) * Math.PI / 2), 10 + 6.6 * Math.cos((i + 0.5) * Math.PI / 2), 0, 8);
                f.prop(KeikoProp.Kind.MUSHIRO, 0, 3.4, 0, 1);
            }
            case OOMONO -> {
                f.dummy(KeikoDummy.Kind.OOKII, 0, 11, 3);
                for (int s = -1; s <= 1; s += 2) {
                    f.prop(KeikoProp.Kind.HATA, s * 4.4, 12.6, 0, 5);
                    f.prop(KeikoProp.Kind.ANDON, s * 3.6, 8.0, 0, 4);
                }
                f.prop(KeikoProp.Kind.MUSHIRO, 0, 3.4, 0, 1);
            }
        }
        return plan;
    }

    /** 片づける。@return 片づける物があったか */
    static boolean clear(ServerPlayer p, boolean forget) {
        Ground g = GROUNDS.get(p.getUUID());
        if (g == null) return false;
        boolean had = wipe(g, true);
        if (forget) GROUNDS.remove(p.getUUID());
        return had;
    }

    static void left(ServerPlayer p) {
        clear(p, true);
    }

    static void reset() {
        GROUNDS.clear();
    }

    private static boolean wipe(Ground g, boolean loud) {
        boolean had = false;
        for (Entity e : g.things) {
            if (e.isRemoved()) continue;
            had = true;
            if (e.level() instanceof ServerLevel l) Fx.at(l, "souzou/keiko_kieru", e.position()).params(e.getBbWidth(), e.getBbHeight(), loud ? 1 : 0).range(64).send();
            e.discard();
        }
        g.things.clear();
        return had;
    }

    /** 使った者の足元と向きを基準に置く */
    private static final class Frame {
        final ServerPlayer p;
        final ServerLevel level;
        final Vec3 at, fore, right;
        final List<Entity> out;

        Frame(ServerPlayer p, List<Entity> out) {
            this.p = p;
            this.out = out;
            level = p.serverLevel();
            at = p.position();
            fore = Vec3.directionFromRotation(0, p.getYRot());
            right = new Vec3(-fore.z, 0, fore.x);
        }

        /** その場所の地面。段差が大きすぎる・水や溶岩の上・埋まる所は null */
        private Vec3 ground(double side, double ahead, float tall) {
            Vec3 v = at.add(fore.scale(ahead)).add(right.scale(side));
            BlockPos.MutableBlockPos b = BlockPos.containing(v.x, at.y + 5, v.z).mutable();
            if (!level.isLoaded(b)) return null;
            boolean open = false;
            for (int i = 0; i < 13; i++, b.move(0, -1, 0)) {
                VoxelShape s = level.getBlockState(b).getCollisionShape(level, b);
                if (s.isEmpty()) {
                    if (!level.getFluidState(b).isEmpty()) return null;
                    open = true;
                    continue;
                }
                if (!open) continue;
                Vec3 q = new Vec3(v.x, b.getY() + s.max(net.minecraft.core.Direction.Axis.Y), v.z);
                for (int k = 1; k < tall; k++) if (!level.getBlockState(BlockPos.containing(q.x, q.y + k, q.z)).getCollisionShape(level, BlockPos.containing(q.x, q.y + k, q.z)).isEmpty()) return null;
                return q;
            }
            return null;
        }

        private float facing(Vec3 q) {
            return (float) (Mth.atan2(at.z - q.z, at.x - q.x) * Mth.RAD_TO_DEG) - 90F;
        }

        void dummy(KeikoDummy.Kind kind, double side, double ahead, int delay) {
            Vec3 q = ground(side, ahead, kind == KeikoDummy.Kind.OOKII ? 5 : 2);
            if (q == null) return;
            KeikoDummy d = new KeikoDummy(KeikoEntities.DUMMY.get(), level);
            d.place(p, kind, q, facing(q), delay);
            add(d);
        }

        void walker(double side, double ahead, double to, int delay) {
            Vec3 q = ground(side, ahead, 2), g = ground(to, ahead, 2);
            if (q == null) return;
            KeikoDummy d = new KeikoDummy(KeikoEntities.DUMMY.get(), level);
            d.place(p, KeikoDummy.Kind.ARUKU, q, facing(q), delay);
            if (g != null) d.walk(q, g);
            add(d);
        }

        void prop(KeikoProp.Kind kind, double side, double ahead, float turn, int delay) {
            Vec3 q = ground(side, ahead, 1);
            if (q == null) return;
            KeikoProp k = new KeikoProp(KeikoEntities.PROP.get(), level);
            k.place(kind, q, p.getYRot() + 180 + turn, delay);
            add(k);
        }

        private void add(Entity e) {
            level.addFreshEntity(e);
            out.add(e);
        }
    }
}
