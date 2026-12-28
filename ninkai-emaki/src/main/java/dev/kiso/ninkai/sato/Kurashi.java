package dev.kiso.ninkai.sato;

import dev.kiso.ninkai.entity.ai.Steps;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.world.SettlementRecord;
import dev.kiso.ninkai.world.data.Basho;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.phys.Vec3;

/**
 * 里の一日。朝から夕までは役の仕事と、散歩・縁台・立ち話・お参り・鬼ごっこ。日が落ちれば家へ帰って眠る。
 * 場所は里の台帳（{@link SettlementRecord#basho}）から選ぶので、町並みが違えば暮らしの道筋も変わる。
 */
final class Kurashi extends Goal {
    private enum Koto { IE, SANPO, SUWARU, OGAMU, NOZOKU, HANASHI, HAKU, TAGAYASU, ASOBU, KEIKO, OSHIE }

    private static final double AYUMI = 0.62, KAKEASHI = 1.02;
    /** 稽古の一拍 */
    private static final int BEAT = 24;

    private final Satobito me;
    private Koto koto = Koto.IE;
    /** この用事の残り / 着いてからの tick / 道を引き直した数 / 何か所目か */
    private int time, still, tries, leg;
    @Nullable private Vec3 spot;
    private float yaw;
    @Nullable private Satobito mate;
    /** 話し手から始めた側・鬼 */
    private boolean lead;
    private int topic;
    /** 鬼ごっこの真ん中 */
    @Nullable private Vec3 ba;
    private boolean asleep, lonely;
    /** 次に、見る人が居るかを確かめる時 */
    private int look;

    Kurashi(Satobito me) {
        this.me = me;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        // 見る人が居ない間は休む。里には何十人も居るので、これが里の重さのほとんどを決める
        if (me.tickCount >= look) {
            look = me.tickCount + 40;
            lonely = me.level().getNearestPlayer(me, 60) == null;
        }
        return !lonely && !me.scared() && me.home() != null && !me.away();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        still = 0;
        tries = 0;
        if (me.night()) lost(); // 休んでいる間に夜になっていたら、もう家に居る
    }

    @Override
    public void stop() {
        me.getNavigation().stop();
        me.shigusa(Shigusa.NASHI);
        still = 0;
    }

    /** 足を止める。畳や縁台の上でも、一歩も動かない */
    static void halt(Mob who) {
        who.getMoveControl().setWantedPosition(who.getX(), who.getY(), who.getZ(), 0);
        who.setZza(0F);
        who.setXxa(0F);
    }

    private RandomSource r() {
        return me.getRandom();
    }

    // ------------------------------------------------------------ 次に何をするか

    private void choose() {
        Koto before = koto;
        part();
        me.shigusa(Shigusa.NASHI);
        still = tries = leg = 0;
        spot = null;
        int n = r().nextInt(100);
        boolean night = asleep = me.night(), rain = me.level().isRaining();
        time = 500 + r().nextInt(700);
        koto = switch (me.yaku()) {
            case OKAMI, UKETSUKE, SATOOSA -> Koto.IE;
            case SHISHOU -> night ? Koto.IE : Koto.OSHIE;
            case DESHI -> night ? Koto.IE : n < 78 ? Koto.KEIKO : Koto.SANPO;
            case HYAKUSHOU -> night ? Koto.IE : rain ? Koto.IE : n < 70 ? Koto.TAGAYASU : n < 82 ? Koto.HANASHI : n < 90 ? Koto.SUWARU : Koto.IE;
            case SOUJI -> night || rain ? Koto.IE : n < 62 ? Koto.HAKU : n < 78 ? Koto.HANASHI : n < 88 ? Koto.SUWARU : Koto.OGAMU;
            default -> night ? Koto.IE
                : me.child() ? n < 66 ? Koto.ASOBU : n < 88 ? Koto.SANPO : Koto.SUWARU
                : rain ? n < 70 ? Koto.IE : Koto.SANPO
                : n < 34 ? Koto.SANPO : n < 56 ? Koto.HANASHI : n < 72 ? Koto.SUWARU : n < 80 ? Koto.OGAMU : n < 90 ? Koto.NOZOKU : Koto.IE;
        };
        if (koto == before && koto == Koto.IE && !night) time /= 2;
        boolean ok = switch (koto) {
            case SANPO -> place(false, "kado", "mizu", "kaimono") || wander(10);
            case NOZOKU -> place(true, "kaimono", "kado", "mizu");
            case SUWARU -> place(true, "seat");
            case OGAMU -> place(true, "ogamu");
            case HANASHI -> ask();
            case HAKU -> wander(5);
            case TAGAYASU -> field();
            case ASOBU -> play();
            case KEIKO -> {
                home();
                time = 1600 + r().nextInt(1600);
                yield true;
            }
            case OSHIE -> teach();
            case IE -> {
                home();
                if (night) time = 100000;
                yield true;
            }
        };
        if (!ok) {
            koto = Koto.IE;
            home();
            time = 160 + r().nextInt(200);
        }
    }

    private void home() {
        spot = Vec3.atBottomCenterOf(me.home());
        yaw = me.homeYaw();
    }

    /** 決まった種類の場所を1つ選ぶ。free なら先客の居ない所だけ */
    private boolean place(boolean free, String... kinds) {
        SettlementRecord s = me.sato();
        if (s == null) return false;
        List<Basho> of = new ArrayList<>();
        BlockPos h = me.home();
        for (Basho b : s.basho()) {
            double d = b.pos().distSqr(h);
            if (d > 46 * 46 || b.pos().distSqr(me.blockPosition()) < 16) continue;
            for (String k : kinds) if (b.kind().equals(k)) of.add(b);
        }
        for (int i = 0; i < 5 && !of.isEmpty(); i++) {
            Basho b = of.remove(r().nextInt(of.size()));
            Vec3 at = Vec3.atBottomCenterOf(b.pos());
            if (free && !me.level().getEntitiesOfClass(Satobito.class, net.minecraft.world.phys.AABB.ofSize(at, 1.4, 2, 1.4), x -> x != me).isEmpty()) continue;
            if (!free) { // 戸口の真ん前をふさがない
                Vec3 v = Steps.ground(me, at.add(r().nextDouble() * 5 - 2.5, 0, r().nextDouble() * 5 - 2.5), 1.5, 2.5);
                if (v != null) at = v;
            }
            spot = at;
            yaw = b.face().toYRot();
            return true;
        }
        return false;
    }

    private boolean wander(int reach) {
        Vec3 h = Vec3.atBottomCenterOf(me.home());
        for (int i = 0; i < 8; i++) {
            Vec3 v = Steps.ground(me, h.add(r().nextInt(reach * 2 + 1) - reach, 0, r().nextInt(reach * 2 + 1) - reach), 2, 3);
            if (v == null || Math.abs(v.y - h.y) > 2.2) continue;
            spot = v;
            yaw = r().nextFloat() * 360F;
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------ 毎tick

    @Override
    public void tick() {
        if (--time <= 0 || spot == null && koto != Koto.HANASHI && koto != Koto.ASOBU || asleep != me.night() && !me.yaku().stays() && still > 40 + me.getId() % 200) choose();
        switch (koto) {
            case IE -> ie();
            case SANPO -> sanpo();
            case NOZOKU, OGAMU -> visit();
            case SUWARU -> sit();
            case HANASHI -> talk();
            case HAKU -> sweep();
            case TAGAYASU -> till();
            case ASOBU -> romp();
            case KEIKO -> train();
            case OSHIE -> watchOver();
        }
    }

    /** spot へ歩く。着いていれば true */
    private boolean walk(double speed, double near) {
        if (spot == null) return false;
        double dx = spot.x - me.getX(), dz = spot.z - me.getZ();
        if (dx * dx + dz * dz < near * near && Math.abs(spot.y - me.getY()) < 1.7) {
            if (still == 0) me.getNavigation().stop();
            still++;
            halt(me);
            return true;
        }
        still = 0;
        if (me.getNavigation().isDone()) {
            if (dx * dx + dz * dz < 2.6 && Math.abs(spot.y - me.getY()) < 1.2) {
                me.getMoveControl().setWantedPosition(spot.x, spot.y, spot.z, speed); // 最後の一歩
                if (++tries > 60) lost();
            } else if ((me.tickCount + me.getId()) % 12 == 0 && (++tries > 7 || !me.getNavigation().moveTo(spot.x, spot.y, spot.z, speed))) lost();
        }
        return false;
    }

    /** 行き着けない。用を変える。夜に家へ帰れない時は、誰も見ていなければ家に居たことにする */
    private void lost() {
        tries = 0;
        if (koto != Koto.IE) {
            time = 0;
            return;
        }
        BlockPos h = me.home();
        if (me.level().getNearestPlayer(me, 28) == null && me.level().getNearestPlayer(h.getX(), h.getY(), h.getZ(), 28, false) == null) me.moveTo(h.getX() + 0.5, h.getY(), h.getZ() + 0.5, me.homeYaw(), 0F);
        else time = Math.min(time, 200);
    }

    /** 顔を上げて、話しかけた人を見る。居なければ false */
    private boolean guest() {
        Player p = me.guest();
        if (p == null) return false;
        me.getLookControl().setLookAt(p, 20F, 30F);
        return true;
    }

    /** ときどきの独りしぐさ */
    private void fidget(int every) {
        if (still % 20 != 0 || r().nextInt(Math.max(1, every / 20)) != 0) return;
        me.gesture(me.child() ? "sato_hane" : r().nextInt(3) == 0 ? "sato_nobi" : "teki_akubi");
    }

    private void ie() {
        if (!walk(AYUMI, 0.45)) return;
        me.face(yaw, 6F);
        switch (me.yaku()) {
            case SATOOSA -> me.shigusa(Shigusa.SEIZA);
            case UKETSUKE -> me.shigusa(Shigusa.KAKU);
            default -> {
                if (me.night() && !me.yaku().stays()) {
                    if (still > 50) me.shigusa(Shigusa.NEMURU);
                    if (still % 130 == 60 && r().nextInt(3) == 0) NkSounds.play(me, "people.yase.sleep", 0.25F, me.child() ? 1.3F : 1F);
                } else fidget(700);
            }
        }
        guest();
    }

    /** 歩いては立ち止まり、あたりを眺める */
    private void sanpo() {
        if (!walk(me.child() ? 0.9 : AYUMI, 1.3)) return;
        float look = yaw + 60F * Mth.sin(still * 0.05F);
        Vec3 v = me.getEyePosition().add(Vec3.directionFromRotation(2F, look).scale(8));
        me.getLookControl().setLookAt(v.x, v.y, v.z, 6F, 20F);
        if (still < 60) me.face(yaw, 5F);
        fidget(300);
        if (still < 90 + me.getId() % 120) return;
        if (++leg > 2) time = 0;
        else if (place(false, "kado", "mizu", "kaimono")) {
            still = tries = 0;
            time = Math.max(time, 400);
        } else time = 0;
    }

    /** 店先をのぞく・井戸をのぞく・社に手を合わせる */
    private void visit() {
        if (!walk(AYUMI, 0.6)) return;
        me.face(yaw, 7F);
        if (still == 16) me.gesture(koto == Koto.OGAMU ? "sato_ogamu" : "sato_unazuku");
        if (koto == Koto.NOZOKU && still % 90 == 60) me.gesture(r().nextBoolean() ? "mise_toru" : "sato_unazuku");
        if (still > (koto == Koto.OGAMU ? 180 : 240)) time = 0;
    }

    /** 縁台に腰かける。席は1ブロック高いので、前まで来たら腰を下ろす */
    private void sit() {
        if (me.shigusa().seated) {
            still++;
            me.getNavigation().stop();
            halt(me);
            me.face(yaw, 12F);
            if (!guest() && still % 300 > 220) neighbour();
            return;
        }
        Vec3 seat = spot;
        Vec3 front = seat.add(Vec3.directionFromRotation(0, yaw).scale(1.1));
        Vec3 g = Steps.ground(me, front, 0.6, 2.2);
        spot = g == null ? front : g;
        boolean there = walk(AYUMI, 0.9);
        spot = seat;
        if (!there || still < 6) return;
        BlockPos at = BlockPos.containing(seat);
        var shape = me.level().getBlockState(at).getCollisionShape(me.level(), at);
        double top = shape.isEmpty() ? at.getY() : at.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
        me.setPos(seat.x, top, seat.z);
        me.shigusa(me.npcLook().who.old() || !me.child() && r().nextInt(3) == 0 ? Shigusa.AGURA : Shigusa.KOSHIKAKE);
        NkSounds.play(me, "people.kinu", 0.4F, 1F);
        still = 0;
        time = 900 + r().nextInt(900);
    }

    /** 隣の人の顔を見る */
    private void neighbour() {
        Satobito n = me.level().getNearestEntity(Satobito.class, net.minecraft.world.entity.ai.targeting.TargetingConditions.forNonCombat().range(4), me, me.getX(), me.getEyeY(), me.getZ(), me.getBoundingBox().inflate(4, 2, 4));
        if (n != null && !n.away()) me.getLookControl().setLookAt(n, 8F, 20F);
    }

    // ------------------------------------------------------------ 立ち話

    private boolean ask() {
        for (Satobito o : me.level().getEntitiesOfClass(Satobito.class, me.getBoundingBox().inflate(16, 4, 16), x -> x != me && !x.away() && x.child() == me.child())) {
            if (!o.kurashi.free() || !Steps.clear(me, me.getEyePosition(), o.getEyePosition())) continue;
            o.kurashi.invited(me);
            mate = o;
            lead = true;
            topic = r().nextInt(10000);
            time = 900;
            return true;
        }
        return false;
    }

    /** 声を掛けてよいか */
    private boolean free() {
        return mate == null && !me.scared() && me.guest() == null && !me.night() && !me.yaku().stays() && (koto == Koto.IE || koto == Koto.SANPO || koto == Koto.HAKU || koto == Koto.NOZOKU);
    }

    private void invited(Satobito by) {
        koto = Koto.HANASHI;
        mate = by;
        lead = false;
        spot = null;
        still = 0;
        time = 900;
        me.getNavigation().stop();
        me.shigusa(Shigusa.NASHI);
    }

    /** 話を切り上げる。相手も放す */
    private void part() {
        Satobito m = mate;
        mate = null;
        if (m == null || m.kurashi == null || m.kurashi.mate != me) return;
        m.kurashi.mate = null;
        m.kurashi.time = Math.min(m.kurashi.time, 20);
    }

    private void talk() {
        if (mate == null || mate.away() || mate.scared() || mate.kurashi.mate != me) {
            time = 0;
            return;
        }
        me.getLookControl().setLookAt(mate, 14F, 30F);
        double d = me.distanceToSqr(mate);
        if (d > 2.3 * 2.3) {
            still = 0;
            me.shigusa(Shigusa.NASHI);
            if (lead && me.tickCount % 10 == 0 && !me.getNavigation().moveTo(mate, AYUMI) && ++tries > 6) time = 0;
            return;
        }
        me.getNavigation().stop();
        halt(me);
        me.face(mate.position(), 8F);
        still++;
        if (!lead) return;
        // 掛け合い: 話す → 返す → まとめる
        int t = still % 300;
        boolean heard = t % 92 == 12 && me.level().hasNearbyAlivePlayer(me.getX(), me.getY(), me.getZ(), 18);
        if (t == 12 || t == 196) turn(me, mate);
        if (t == 104) turn(mate, me);
        if (heard && t == 12) me.say(me.child() ? "ko_hanasu" : "hanasu", topic);
        if (heard && t == 104) mate.say(me.child() ? "ko_kaesu" : "kaesu", topic);
        if (heard && t == 196) me.say(me.child() ? "ko_matome" : "matome", topic);
        if (t == 285) {
            topic++;
            if (still > 560 || r().nextBoolean()) {
                me.gesture(me.child() ? "sato_te_furu" : "sato_unazuku");
                mate.gesture(r().nextBoolean() ? "sato_te_furu" : "mise_ojigi");
                me.shigusa(Shigusa.NASHI);
                mate.shigusa(Shigusa.NASHI);
                mate.kurashi.time = 30 + r().nextInt(40);
                time = 24;
                lead = false;
            }
        }
    }

    private static void turn(Satobito speaker, Satobito listener) {
        speaker.shigusa(Shigusa.HANASU);
        listener.shigusa(Shigusa.KIKU);
    }

    // ------------------------------------------------------------ 仕事

    private void sweep() {
        if (!walk(AYUMI, 0.6)) return;
        me.shigusa(Shigusa.HAKU);
        me.face(yaw, 4F);
        int t = still % 260;
        if (t < 190 && t % 38 == 8) {
            NkSounds.play(me, "people.suna", 0.22F, 1.15F);
            Vec3 f = me.position().add(Vec3.directionFromRotation(0, me.yBodyRot).scale(0.9));
            BlockPos under = me.blockPosition().below();
            ((ServerLevel) me.level()).sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, me.level().getBlockState(under)), f.x, f.y + 0.06, f.z, 4, 0.3, 0.02, 0.3, 0.02);
        }
        if (still > 262) {
            me.shigusa(Shigusa.NASHI);
            still = tries = 0;
            if (!wander(5)) time = 0;
        }
    }

    /** 家のまわりの畑を探す */
    private boolean field() {
        BlockPos h = me.home();
        for (int i = 0; i < 40; i++) {
            BlockPos p = h.offset(r().nextInt(17) - 8, -1 - r().nextInt(2), r().nextInt(17) - 8);
            if (!(me.level().getBlockState(p).getBlock() instanceof FarmBlock)) continue;
            // 畝の脇に立って、そちらへ向く
            for (int k = 0; k < 4; k++) {
                net.minecraft.core.Direction d = net.minecraft.core.Direction.from2DDataValue(k + i);
                Vec3 v = Steps.ground(me, Vec3.atBottomCenterOf(p.relative(d)).add(0, 1.0, 0), 0.6, 0.8);
                if (v == null) continue;
                spot = v;
                yaw = d.getOpposite().toYRot();
                return true;
            }
        }
        return wander(4);
    }

    private void till() {
        if (!walk(AYUMI, 0.6)) return;
        me.shigusa(Shigusa.TAGAYASU);
        me.face(yaw, 5F);
        int t = still % 264;
        if (t < 192 && t % 48 == 26) {
            Vec3 f = me.position().add(Vec3.directionFromRotation(0, me.yBodyRot).scale(1.15));
            BlockPos under = BlockPos.containing(f.x, f.y - 0.3, f.z);
            me.level().playSound(null, f.x, f.y, f.z, SoundEvents.HOE_TILL, SoundSource.NEUTRAL, 0.35F, 0.85F + r().nextFloat() * 0.2F);
            ((ServerLevel) me.level()).sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, me.level().getBlockState(under)), f.x, f.y + 0.1, f.z, 7, 0.16, 0.05, 0.16, 0.06);
        }
        if (still > 526) {
            me.shigusa(Shigusa.NASHI);
            still = tries = 0;
            if (!field()) time = 0;
        }
    }

    // ------------------------------------------------------------ 遊び（鬼ごっこ）

    private boolean play() {
        time = 900 + r().nextInt(700);
        ba = place(false, "asobu") ? spot : Vec3.atBottomCenterOf(me.home());
        for (Satobito o : me.level().getEntitiesOfClass(Satobito.class, me.getBoundingBox().inflate(24, 6, 24), x -> x != me && x.child() && !x.away() && !x.scared() && x.yaku() != Yaku.DESHI)) {
            if (o.kurashi.mate != null || o.kurashi.koto != Koto.ASOBU && !o.kurashi.free()) continue;
            o.kurashi.invited(me);
            o.kurashi.koto = Koto.ASOBU;
            o.kurashi.time = time;
            o.kurashi.ba = ba;
            mate = o;
            lead = true;
            break;
        }
        return true;
    }

    private void romp() {
        if (still > 0) { // 捕まえた・捕まったあとの一息
            still--;
            halt(me);
            if (mate != null) me.getLookControl().setLookAt(mate, 30F, 30F);
            return;
        }
        if (mate == null || mate.away() || mate.kurashi.mate != me || mate.kurashi.koto != Koto.ASOBU) {
            mate = null;
            // ひとりなら、走っては跳ねる
            if (me.getNavigation().isDone() && me.tickCount % 8 == 0) {
                if (r().nextInt(4) == 0) {
                    me.gesture("sato_hane");
                    still = 34;
                } else if (wander(9)) me.getNavigation().moveTo(spot.x, spot.y, spot.z, KAKEASHI);
            }
            return;
        }
        if (ba.distanceToSqr(me.position()) > 20 * 20) { // まず遊び場へ駆けていく
            if (me.tickCount % 10 == 0 && !me.getNavigation().moveTo(ba.x, ba.y, ba.z, KAKEASHI)) time = 0;
            return;
        }
        double d = me.distanceToSqr(mate);
        if (lead) {
            if (me.tickCount % 7 == 0) me.getNavigation().moveTo(mate, KAKEASHI * 1.06);
            if (d > 1.5 * 1.5) return;
            lead = false;
            mate.kurashi.lead = true;
            mate.kurashi.still = 46; // 十数える間
            me.getNavigation().stop();
            mate.getNavigation().stop();
            still = 12;
            me.gesture("sato_hane");
            mate.say(r().nextBoolean() ? "ko_tsukamaru" : "ko_oni");
            return;
        }
        if (me.getNavigation().isDone() || d < 9 && me.tickCount % 12 == 0) {
            Vec3 v = DefaultRandomPos.getPosAway(me, 10, 4, mate.position());
            // 遊び場から離れすぎない
            if (v == null || v.distanceToSqr(ba) > 16 * 16) v = Steps.ground(me, ba.add(r().nextInt(17) - 8, 0, r().nextInt(17) - 8), 2, 3);
            if (v != null) me.getNavigation().moveTo(v.x, v.y, v.z, KAKEASHI);
        }
    }

    // ------------------------------------------------------------ 稽古

    /** 弟子は、みな同じ拍で突き、蹴る。拍は世界の時刻から取るので、離れていても揃う */
    private void train() {
        if (!walk(0.8, 0.5)) return;
        me.face(yaw, 8F);
        long g = me.level().getGameTime();
        int beat = (int) (g / BEAT % 20), t = (int) (g % BEAT);
        if (beat >= 16) { // 休め
            me.shigusa(Shigusa.NASHI);
            guest();
            if (beat == 16 && t == 8 + me.getId() % 9) me.gesture("sato_rei");
            return;
        }
        me.shigusa(Shigusa.SHIKO);
        Vec3 f = me.getEyePosition().add(Vec3.directionFromRotation(0, yaw).scale(6));
        me.getLookControl().setLookAt(f.x, f.y, f.z, 20F, 20F);
        if (t == 0) me.gesture(beat % 8 >= 6 ? "sato_keri" : beat % 2 == 0 ? "sato_tsuki_r" : "sato_tsuki_l");
        if (t == 5 && (me.getId() + beat) % 3 == 0) NkSounds.play(me, "people.yase.effort", 0.3F, me.child() ? 1.35F : 1.1F);
    }

    /** 師匠は弟子の間を回り、腕を組んで見て、手本を見せる */
    private boolean teach() {
        time = 1400;
        List<Satobito> of = me.level().getEntitiesOfClass(Satobito.class, me.getBoundingBox().inflate(16, 4, 16), x -> x.yaku() == Yaku.DESHI && !x.away());
        if (of.isEmpty() || r().nextInt(3) == 0) {
            home();
            return true;
        }
        Satobito d = of.get(r().nextInt(of.size()));
        Vec3 v = Steps.ground(me, d.position().add(Vec3.directionFromRotation(0, d.yBodyRot + (r().nextBoolean() ? 38F : -38F)).scale(2.3)), 1.2, 1.6);
        if (v == null) {
            home();
            return true;
        }
        spot = v;
        yaw = (float) (Mth.atan2(-(d.getX() - v.x), d.getZ() - v.z) * Mth.RAD_TO_DEG);
        return true;
    }

    private void watchOver() {
        if (!walk(AYUMI, 0.6)) return;
        me.face(yaw, 6F);
        if (guest()) return;
        me.shigusa(Shigusa.UDEGUMI);
        int until = 260 + me.getId() % 100;
        if (still == 150) {
            me.shigusa(Shigusa.NASHI);
            me.gesture(r().nextInt(3) == 0 ? "sato_unazuku" : "sato_mitori");
            if (me.level().hasNearbyAlivePlayer(me.getX(), me.getY(), me.getZ(), 18)) me.say("oshie");
        }
        if (still > until) {
            me.shigusa(Shigusa.NASHI);
            still = tries = 0;
            teach();
        }
    }
}
