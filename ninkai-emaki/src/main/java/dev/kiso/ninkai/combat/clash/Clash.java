package dev.kiso.ninkai.combat.clash;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.HitStop;
import dev.kiso.ninkai.combat.melee.Melee;
import dev.kiso.ninkai.combat.melee.WeaponSet;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.sound.NkSounds;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 弾き合いの一瞬: 二人の姿勢・火花・音・止まり・乱れを、ここで一度に起こす（サーバー側） */
public final class Clash {
    /** 体の応え方 */
    public enum Act { DEFLECT, DEFLECT_STRONG, RECOIL, RECOIL_STRONG, BLOCK, COLLAPSE }

    /** 何で弾いたか。火花の色と音が変わる */
    public enum Matter { STEEL, CHI, WOOD }

    /** いま当てている一打（{@link ExchangeBrain} が当てる間だけ入る） */
    @Nullable static Beat striking;
    /** 続けて弾いて火花と音が育つ段の数 */
    public static final int STEPS = 5;

    private Clash() {}

    public static Matter matter(LivingEntity who) {
        if (who instanceof ExchangeBrain.Body b && b.matter() != null) return b.matter();
        return WeaponSet.of(who.getMainHandItem()) == WeaponSet.FISTS ? Matter.CHI : Matter.STEEL;
    }

    /** 攻めがどこへ来るか。分からない相手は、前と違う側 */
    static Quarter incoming(LivingEntity who, @Nullable LivingEntity foe) {
        Midare m = Midare.of(who);
        Quarter q;
        if (striking != null) {
            q = striking.at();
        } else {
            int step = foe == null ? 0 : Melee.step(foe);
            q = switch (step) {
                case 1 -> Quarter.LEFT_UP;
                case 2 -> Quarter.RIGHT_UP;
                case 3 -> Quarter.LEFT_DOWN;
                case 0 -> m.last == null ? Quarter.RIGHT_UP : m.last.flip();
                default -> Quarter.RIGHT_UP;
            };
        }
        // 同じ形を続けない
        if (q == m.last) q = q.flip();
        m.last = q;
        return q;
    }

    /** 姿勢。自前の体を持つ相手には任せ、人型にはクリップを流す */
    static void stance(LivingEntity who, Act act, Quarter q, float speed) {
        if (who instanceof ExchangeBrain.Body b && b.act(act, q)) return;
        boolean armed = WeaponSet.of(who.getMainHandItem()) != WeaponSet.FISTS;
        String clip = switch (act) {
            case DEFLECT -> (armed ? "hajiki_" : "hajiki_te_") + q.key;
            case DEFLECT_STRONG -> armed ? "hajiki_tsuyoi" : "hajiki_te_tsuyoi";
            case RECOIL -> q.side < 0 ? "hajikare_r" : "hajikare_l";
            case RECOIL_STRONG -> "hajikare_tsuyoi";
            case BLOCK -> "uke_tome";
            case COLLAPSE -> "kuzure";
        };
        NkAnim.play(who, clip, speed);
    }

    /**
     * 弾いた。
     *
     * @param who    弾いた側
     * @param foe    打った側。飛び道具なら null
     * @param strong 強い弾き（攻めと受けが入れ替わる）
     */
    static void deflect(ServerLevel level, LivingEntity who, @Nullable LivingEntity foe, Vec3 toFoe, boolean strong) {
        Midare m = Midare.of(who);
        long now = level.getGameTime();
        m.series = now - m.seriesAt > Midare.SERIES_GAP ? 1 : m.series + 1;
        m.seriesAt = now;
        m.waste = 0;
        m.dirty = true;
        Quarter q = incoming(who, foe);
        int tier = Math.min(STEPS, m.series);
        Matter mat = matter(who) == Matter.WOOD || foe != null && matter(foe) == Matter.WOOD ? Matter.WOOD : matter(who);

        stance(who, strong ? Act.DEFLECT_STRONG : Act.DEFLECT, q, 1F);
        // 刃のぶつかる所: 二人の間、受ける側の体の q の側
        double reach = foe == null ? 0.75 : Mth.clamp(Math.sqrt(foe.distanceToSqr(who)) * 0.42, 0.55, 1.3);
        Vec3 right = Vec3Util.right(toFoe);
        double tall = who.getBbHeight() / 1.8;
        Vec3 at = who.position().add(toFoe.scale(reach * Math.max(1, tall * 0.9))).add(right.scale(q.side * 0.26 * tall)).add(0, (q.height > 0 ? 1.45 : 0.98) * tall, 0);
        Vec3 away = toFoe.add(right.scale(q.side * 0.45)).add(0, q.height > 0 ? 0.35 : 0.12, 0).normalize();
        Fx.at(level, strong ? "clash/strong" : "clash/deflect", at).dir(away).entity(who).scale((float) Mth.clamp(tall, 0.8, 1.8))
            .params(tier, q.ordinal(), mat.ordinal(), foe == null ? -1 : foe.getId()).range(56).send();
        sound(level, at, mat, tier, strong);

        int stop = strong ? 3 : tier >= 3 ? 2 : 1;
        if (foe == null) {
            Midare.touch(who);
            HitStop.apply(level, 1, who);
            return;
        }
        HitStop.apply(level, stop, who, foe);
        stance(foe, strong ? Act.RECOIL_STRONG : Act.RECOIL, q, 1F);
        Midare.add(who, 4F, foe);
        Midare.touch(foe);
        if (strong) {
            Midare f = Midare.of(foe);
            f.attackLock = now + 13;
            Melee.cancel(foe);
            nudge(foe, toFoe.scale(0.34));
            nudge(who, toFoe.scale(-0.06));
        } else {
            // 押し合いながら、弾いた側がじりじり前へ出る
            nudge(foe, toFoe.scale(0.13));
            nudge(who, toFoe.scale(0.07));
        }
        // 崩れの姿勢が弾かれた姿勢を上書きするよう、最後に
        Midare.add(foe, strong ? 24F : 18F, who);
    }

    static void sound(ServerLevel level, Vec3 at, Matter mat, int tier, boolean strong) {
        String kind = switch (mat) {
            case STEEL -> "hajiki.hagane_";
            case CHI -> "hajiki.te_";
            case WOOD -> "hajiki.ki_";
        };
        NkSounds.play(level, at, kind + tier, 0.85F + 0.05F * tier, 1F, 0.012F);
        if (strong) NkSounds.play(level, at, mat == Matter.STEEL ? "hajiki.tsuyoi_hagane" : "hajiki.tsuyoi", 1F, 1F, 0.01F);
    }

    static void nudge(LivingEntity e, Vec3 v) {
        if (e instanceof ExchangeBrain.Body b && !b.walks()) return;
        if (!e.onGround()) return;
        Vec3 now = e.getDeltaMovement();
        HitStop.set(e, new Vec3(now.x * 0.4 + v.x, now.y, now.z * 0.4 + v.z));
    }

    /** 受けた（ダメージは一部だけ通る） */
    static void block(ServerLevel level, LivingEntity who, @Nullable LivingEntity foe, Vec3 spot, Vec3 toFoe, float amount, float weight) {
        stance(who, Act.BLOCK, Quarter.RIGHT_UP, 1F);
        Fx.at(level, "clash/block", spot).dir(toFoe).entity(who).params(amount, matter(who).ordinal()).send();
        NkSounds.play(level, spot, matter(who) == Matter.STEEL ? "hajiki.uke_hagane" : "taijutsu.guard", 0.9F, 1F, 0.05F);
        HitStop.apply(level, 1, who);
        nudge(who, toFoe.scale(-0.16));
        if (foe != null) Midare.add(foe, 2F, who);
        Midare.add(who, 14F * weight, foe);
    }

    /** よけ方が合った（足払いを跳んだ・つかみを瞬身で外した） */
    static void evaded(ServerLevel level, LivingEntity foe, LivingEntity who) {
        Vec3Util.chest(foe, (at, look) -> {
            Fx.at(level, "clash/evade", at.subtract(0, 0.3, 0)).dir(look).entity(foe).send();
            NkSounds.play(level, at, "hajiki.hazushi", 1F, 1F);
        });
        stance(foe, Act.RECOIL, Quarter.RIGHT_DOWN, 1F);
        Midare.add(foe, 30F, who);
    }

    /** まともに当たった */
    static void landed(LivingEntity victim, @Nullable LivingEntity foe, float weight) {
        if (victim instanceof net.minecraft.world.entity.player.Player p && !dev.kiso.ninkai.ninja.NinjaStatus.of(p).ninjaMode) return;
        if (!CombatState.rehit(victim, "midare", 2)) return;
        ExchangeBrain b = ExchangeBrain.get(victim);
        if (b != null) b.struck();
        Midare.add(victim, 10F * weight, foe);
    }
}
