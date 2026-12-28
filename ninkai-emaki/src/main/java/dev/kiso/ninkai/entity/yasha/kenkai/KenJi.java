package dev.kiso.ninkai.entity.yasha.kenkai;

import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.entity.yasha.Enmoku;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.mixin.input.ServerFlyingAccess;
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * 地に書かれた字の束。書き、乾かし、効かせ、消す。
 * 字は誰の味方でもない。滑り込みで擦れば消え、水で流れ、硯海自身も踏めば掛かる。
 * 足の運び（重・滑・止・逆）は本人の側（{@code client.yasha.kenkai.KenButai}）が同じ {@link Jiba} を見て効かせ、ここでは傷と眠りだけを見る。
 */
final class KenJi {
    /** 立ち止まって眠りに落ちるまで（歩いていれば倍）・眠っている長さ・逆さに吊られている長さ */
    static final int NEMUKE = 44, NEMURI = 46;
    /** 擦り消すのに要る、滑りながらの tick */
    private static final int KOSURU = 3;
    private static int serial;

    private final KenShibai s;
    private final Yasha self;
    private final List<Jiba> list = new ArrayList<>();
    private final Map<Integer, Integer> rubbed = new HashMap<>();
    private final Map<UUID, Integer> nemuke = new HashMap<>();
    /** 一つ前の足の置き場 */
    private final Map<UUID, Vec3> tachi = new HashMap<>();
    /** 自分の字に掛かった後、しばらくは掛からない */
    private int naori;
    /** 逆さの字から降りてくる者。着くまで落ちた傷を負わせない */
    private final Map<UUID, Integer> ochiru = new HashMap<>();

    KenJi(KenShibai s) {
        this.s = s;
        self = s.body();
    }

    private long now() {
        return s.level().getGameTime();
    }

    int count() {
        return list.size();
    }

    // ------------------------------------------------------------ 書く・消す

    /** at に一字。多すぎれば古い字から乾いて散る。読む者は to の側にいる */
    void write(Moji m, Vec3 at, double r, Vec3 to) {
        int max = 2 + self.phase();
        while (list.size() >= max) erase(list.get(0), 1);
        // 重ねて書かれた字は、下の字が潰れる
        for (Jiba j : List.copyOf(list)) if (j.at().distanceTo(at) < (j.r() + r) * 0.7) erase(j, 1);
        Vec3 w = s.way(at, to), g = s.floor(at);
        float yaw = (float) Math.toDegrees(Math.atan2(-w.x, w.z));
        Jiba j = new Jiba(++serial, m, g, (float) r, yaw, now());
        list.add(j);
        Fx.on(self, "yasha/ken/ji").pos(g).dir(w).params(j.id(), m.ordinal(), (float) r, self.phase() >= 3 ? 1 : 0).range(72).send();
    }

    /** how: 0=乾いて尽きた 1=潰れた 2=擦れた 3=水に流れた 4=効いて使い切った */
    void erase(Jiba j, int how) {
        list.remove(j);
        rubbed.remove(j.id());
        Fx.on(self, "yasha/ken/kie").pos(j.at()).params(j.id(), how).range(72).send();
    }

    void clear() {
        for (Jiba j : List.copyOf(list)) erase(j, 1);
        nemuke.clear();
    }

    /** 水遁が届いた。その向きの字が流れる */
    void wash(ServerPlayer by) {
        Vec3 look = Vec3.directionFromRotation(0, by.getYRot());
        int n = 0;
        for (Jiba j : List.copyOf(list)) {
            Vec3 d = j.at().subtract(by.position()).multiply(1, 0, 1);
            if (d.length() > 14 || d.length() > j.r() + 1 && d.normalize().dot(look) < 0.2) continue;
            erase(j, 3);
            n++;
        }
        if (n > 0) s.say("nagare", 260);
    }

    /** 今その足元で本当になっている字 */
    @Nullable
    Moji at(Vec3 feet) {
        long now = now();
        for (Jiba j : list) if (j.makoto(now) && j.holds(feet)) return j.moji();
        return null;
    }

    boolean nashi(Vec3 feet) {
        long now = now();
        for (Jiba j : list) if (j.moji() == Moji.NASHI && j.makoto(now) && j.holds(feet)) return true;
        return false;
    }

    // ------------------------------------------------------------ 毎tick

    void tick() {
        if (naori > 0) naori--;
        long now = now();
        List<ServerPlayer> foes = s.foes();
        for (Jiba j : List.copyOf(list)) {
            int t = (int) (now - j.born());
            if (t == Jiba.KAWAKU) kawaku(j, foes);
            if (j.moji() == Moji.MOERU && t == Jiba.KAWAKU + Moji.MOERU.life - 1) {
                moeagaru(j, foes);
                continue;
            }
            if (j.over(now)) {
                erase(j, 0);
                continue;
            }
            for (ServerPlayer p : foes) {
                if (!j.holds(p.position())) continue;
                MoveState m = NinjaStatus.of(p).move;
                if ((m == MoveState.SLIDE || m == MoveState.DASH) && s.uki(p) < 0.4 && rubbed.merge(j.id(), m == MoveState.SLIDE ? 1 : 2, Integer::sum) >= KOSURU) {
                    erase(j, 2);
                    s.kesareta();
                    break;
                }
                if (t >= Jiba.KAWAKU) kiku(j, p);
            }
        }
        ochiru.entrySet().removeIf(e -> {
            for (ServerPlayer p : foes) if (p.getUUID().equals(e.getKey())) p.fallDistance = 0;
            e.setValue(e.getValue() - 1);
            return e.getValue() <= 0;
        });
        nemuke.entrySet().removeIf(e -> {
            for (ServerPlayer p : foes) if (p.getUUID().equals(e.getKey()) && at(p.position()) == Moji.NEMURU) return false;
            e.setValue(e.getValue() - 4);
            return e.getValue() <= 0;
        });
    }

    /** 乾いた。重はここで一度押し、眠・逆・滑・止はここから効く */
    private void kawaku(Jiba j, List<ServerPlayer> foes) {
        NkSounds.play(s.level(), j.at(), "yasha.ken.ji." + j.moji().name().toLowerCase(java.util.Locale.ROOT), 1, 1);
        if (j.moji() != Moji.OMOI) return;
        for (ServerPlayer p : foes) if (j.holds(p.position())) s.hit(0.8).from(Enmoku.mae(p)).style(Hit.Style.HEAVY).knockback(0).push(new Vec3(0, -0.5, 0)).apply(p);
    }

    private void kiku(Jiba j, ServerPlayer p) {
        switch (j.moji()) {
            case SAKASA -> {
                ochiru.put(p.getUUID(), 44);
                ((ServerFlyingAccess) p.connection).ninkai$aboveGroundTicks(0); // 宙に吊られていても、飛んでいるとは見なさない
            }
            case OMOI -> p.fallDistance = 0;
            case NEMURU -> {
                if (CombatState.incapacitated(p)) return;
                boolean moves = NinjaStatus.of(p).move != MoveState.NONE;
                // 立ち止まれば早く、歩いていてもゆっくり落ちる
                Vec3 was = tachi.put(p.getUUID(), p.position());
                int k = moves ? 0 : was != null && was.distanceToSqr(p.position()) < 0.002 ? 2 : 1, n = nemuke.merge(p.getUUID(), k, Integer::sum);
                if (k > 0 && (n <= k || n >= NEMUKE && n < NEMUKE + k)) Fx.on(self, "yasha/ken/nemuke").target(p).params((float) n / (NEMUKE * 2)).range(48).send();
                if (n < NEMUKE * 2) return;
                nemuke.remove(p.getUUID());
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(NkEffects.SLUMBER, NEMURI, 0, false, false, true), self);
                erase(j, 4);
                s.nemutta(p);
            }
            default -> { }
        }
    }

    private void moeagaru(Jiba j, List<ServerPlayer> foes) {
        list.remove(j);
        Fx.on(self, "yasha/ken/moeru").pos(j.at()).params(j.id(), j.r()).range(72).send();
        for (ServerPlayer p : foes) if (j.holds(p.position())) s.hit(1.2).from(Enmoku.mae(p)).style(Hit.Style.HEAVY).knockback(0.4).launch(0.45).fire(50).effect(NkEffects.SCORCH, 80).apply(p);
        if (naori <= 0 && s.ukatsu() && touches(j, self.position())) {
            naori = 200;
            s.jibun(Moji.MOERU);
        }
    }

    // ------------------------------------------------------------ 自分の字を踏む

    private static boolean touches(Jiba j, Vec3 feet) {
        Vec3 d = feet.subtract(j.at());
        return d.horizontalDistance() < j.r() * 0.82 && Math.abs(d.y) < 1.5;
    }

    /** 硯海が、乾いた自分の字を踏んでいれば、その字が効く（燃は {@link #moeagaru} で） */
    void fumu() {
        if (naori > 0 || !s.ukatsu()) return;
        long now = now();
        for (Jiba j : List.copyOf(list)) {
            if (j.moji() == Moji.NASHI || j.moji() == Moji.MOERU || !j.makoto(now) || !touches(j, self.position())) continue;
            naori = 200;
            erase(j, 4);
            s.jibun(j.moji());
            return;
        }
    }
}
