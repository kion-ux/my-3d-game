package dev.kiso.ninkai.client.core;

import dev.kiso.ninkai.core.NkAttachments;
import dev.kiso.ninkai.jutsu.CastState;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.net.CastStatePayload;
import dev.kiso.ninkai.net.CooldownPayload;
import dev.kiso.ninkai.net.FollowUpPayload;
import dev.kiso.ninkai.net.MasteryPayload;
import dev.kiso.ninkai.net.NinjaSyncPayload;
import dev.kiso.ninkai.net.ProgressPayload;
import dev.kiso.ninkai.net.StatusPayload;
import dev.kiso.ninkai.net.VitalsPayload;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.ninja.NinjaVitals;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;

/** コアの受信処理（クライアントのメインスレッド）。 */
public final class ClientNet {
    /** 見張り役に知らせ済みの段階。エンティティが消えれば一緒に消える */
    private record Seen(int serial, CastState.Phase phase, int sign, Jutsu jutsu) {}

    private static final Seen NOTHING = new Seen(-1, CastState.Phase.NONE, -1, null);
    private static final Map<LivingEntity, Seen> SEEN = new WeakHashMap<>();

    private ClientNet() {}

    private static LocalPlayer me() {
        return Minecraft.getInstance().player;
    }

    public static void ninja(NinjaSyncPayload p) {
        LocalPlayer me = me();
        if (me == null) return;
        NinjaData.of(me).copyFrom(p.data());
        NinjaVitals.reconcile(me, p.data().chakra, p.data().stamina, p.chakraDelay(), p.staminaDelay());
    }

    public static void vitals(VitalsPayload p) {
        if (me() != null) NinjaVitals.reconcile(me(), p.chakra(), p.stamina(), p.chakraDelay(), p.staminaDelay());
    }

    public static void progress(ProgressPayload p) {
        if (me() == null) return;
        NinjaData d = NinjaData.of(me());
        d.level = p.level();
        d.exp = p.exp();
        d.points = p.points();
        d.mon = p.mon();
    }

    public static void cooldown(CooldownPayload p) {
        if (me() == null) return;
        NinjaData d = NinjaData.of(me());
        if (p.ticks() <= 0) {
            d.cooldownUntil.remove(p.jutsu());
            d.cooldownTotal.remove(p.jutsu());
        } else {
            d.cooldownUntil.put(p.jutsu(), me().level().getGameTime() + p.ticks());
            d.cooldownTotal.put(p.jutsu(), p.ticks());
        }
    }

    public static void mastery(MasteryPayload p) {
        if (me() != null) NinjaData.of(me()).learned.put(p.jutsu(), p.mastery());
    }

    public static void followUp(FollowUpPayload p) {
        Jutsu j = NkJutsu.REGISTRY.get(p.jutsu());
        if (j != null) CastFeedback.follow(j, p.langKey(), p.delay(), p.window());
    }

    public static void cast(CastStatePayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getEntity(p.entityId()) instanceof LivingEntity who)) return;
        if (who == mc.player) {
            CastControl.reconcile(mc.player, p);
            return;
        }
        CastState st = CastState.of(who);
        apply(st, p);
        notifyWatchers(who, st, p.broken());
    }

    public static void status(StatusPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.level.getEntity(p.entityId()) == null) return;
        if (p.entityId() == mc.player.getId()) CastControl.reconcile(mc.player, p);
        else apply(NinjaStatus.of(mc.level.getEntity(p.entityId())), p);
    }

    static void apply(CastState st, CastStatePayload p) {
        st.serial = p.serial();
        st.phase = p.phase();
        st.jutsu = p.jutsu() == null ? null : NkJutsu.REGISTRY.get(p.jutsu());
        st.signs = p.signs();
        st.ticksPerSign = p.ticksPerSign();
        st.manual = p.manual();
        st.ticks = p.ticks();
    }

    static void apply(NinjaStatus st, StatusPayload p) {
        st.ninjaMode = p.ninjaMode();
        st.move = p.move();
        st.toggles.clear();
        st.toggles.addAll(p.toggles());
        st.mode = p.mode();
        st.modeSlot = p.modeSlot();
        st.modeAmmo = p.modeAmmo();
        st.back = p.back();
        st.backInk = p.backInk();
        st.carry = p.carry();
        st.cloak = p.cloak();
    }

    // ------------------------------------------------------------ CastWatch への通知

    /** 他人の分（毎tick）。印の番号は時間で進むので、ここで変わり目を拾う */
    static void tickOther(LivingEntity who) {
        CastState st = who.getExistingDataOrNull(NkAttachments.CAST);
        if (st == null || !st.active() && !SEEN.containsKey(who)) return;
        st.tick();
        notifyWatchers(who, st, false);
    }

    static void notifyWatchers(LivingEntity who, CastState st, boolean broken) {
        Seen old = SEEN.getOrDefault(who, NOTHING);
        int sign = st.signIndex();
        if (old.serial == st.serial && old.phase == st.phase && old.sign == sign) return;
        if (st.active()) SEEN.put(who, new Seen(st.serial, st.phase, sign, st.jutsu));
        else SEEN.remove(who);
        if (CastWatch.ALL.isEmpty()) return;
        boolean fresh = old.serial != st.serial;
        if (fresh && old.phase != CastState.Phase.NONE && st.phase == CastState.Phase.NONE || old.phase != st.phase || fresh && st.active()) {
            for (CastWatch w : CastWatch.ALL) w.phase(who, st, fresh ? CastState.Phase.NONE : old.phase, st.phase, st.jutsu != null ? st.jutsu : old.jutsu, broken);
        }
        if (sign >= 0 && (fresh || old.sign != sign)) {
            for (CastWatch w : CastWatch.ALL) w.sign(who, st, st.signs.get(sign), sign);
        }
    }

    static void forget() {
        SEEN.clear();
    }
}
