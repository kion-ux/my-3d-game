package dev.kiso.ninkai.item.tool;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Later;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.core.Direction;
import net.minecraft.core.Position;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 投げる忍具。軽く押せば1つ、長く押して離せば扇に数本 */
public class ThrowingItem extends ToolItem implements ProjectileItem {
    /** 扇の構えになるまでの長押し */
    public static final int HOLD = 9;
    private static final int RELEASE = 3;

    private final ThrownTool.Kind kind;
    private final int fan, cooldown;

    public ThrowingItem(Properties p, ThrownTool.Kind kind, int fan, int cooldown) {
        super(p);
        this.kind = kind;
        this.fan = fan;
        this.cooldown = cooldown;
    }

    public ThrownTool.Kind kind() {
        return kind;
    }

    /** 長押しで一度に投げる本数 */
    public int fan() {
        return fan;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override
    public void onUseTick(Level level, LivingEntity who, ItemStack stack, int left) {
        int held = getUseDuration(stack, who) - left;
        if (level.isClientSide) return;
        if (held == 4) NkAnim.play(who, "throw_ready");
        if (held == HOLD && fan > 1 && stack.getCount() > 1) NkSounds.play(who, "item.fan_ready", 0.6F, 1F);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity who, int left) {
        int held = getUseDuration(stack, who) - left;
        InteractionHand hand = who.getUsedItemHand();
        ToolHooks.thrown(who, hand, RELEASE + 1);
        if (!(level instanceof ServerLevel server)) return;
        boolean free = who.hasInfiniteMaterials();
        int n = held >= HOLD ? free ? fan : Math.min(fan, stack.getCount()) : 1;
        NkAnim.stop(who, "throw_ready");
        NkAnim.play(who, kind == ThrownTool.Kind.SHURIKEN || n > 1 ? "throw_shuriken" : "throw_kunai");
        stack.consume(n, who);
        if (who instanceof Player p) {
            p.getCooldowns().addCooldown(this, n > 1 ? cooldown * 3 : cooldown);
            p.awardStat(Stats.ITEM_USED.get(this));
        }
        Later.run(server, RELEASE, () -> {
            if (who.isAlive()) volley(server, who, hand, n, !free);
            else if (!free) who.spawnAtLocation(new ItemStack(this, n));
        });
    }

    /** n 本を投げる。敵の忍もここを使う */
    public void volley(ServerLevel level, LivingEntity who, InteractionHand hand, int n, boolean retrievable) {
        Vec3 from = Throwing.from(who, hand), to = Targets.aimPoint(who, 48);
        Vec3 dir = to.distanceToSqr(from) < 1.4 ? who.getLookAngle() : Throwing.aim(from, to, kind.speed, kind.gravity);
        double step = kind == ThrownTool.Kind.SENBON ? 2.2 : 6.5;
        for (int i = 0; i < n; i++) {
            double k = i - (n - 1) / 2.0;
            // 中央の1本は必ず照準へ。外側ほどわずかに低く、遅れて届く
            Vec3 d = n == 1 ? dir : Throwing.turn(dir, k * step, kind == ThrownTool.Kind.SENBON ? (i % 2) * 1.4 - 0.7 : -Math.abs(k) * 0.35);
            level.addFreshEntity(new ThrownTool(who, kind, from, d.scale(kind.speed * (1 - Math.abs(k) * 0.015)), retrievable));
        }
        NkSounds.play(level, from, kind == ThrownTool.Kind.SENBON ? "item.needle_throw" : kind == ThrownTool.Kind.SHURIKEN ? "item.shuriken_throw" : "item.kunai_throw",
            n > 1 ? 1F : 0.85F, n > 1 ? 0.92F : 1F, 0.08F);
    }

    @Override
    public Projectile asProjectile(Level level, Position pos, ItemStack stack, Direction direction) {
        ThrownTool t = new ThrownTool(ToolEntities.THROWN.get(), level);
        t.load(kind, new Vec3(pos.x(), pos.y(), pos.z()));
        t.pickup = kind == ThrownTool.Kind.BAKUFU_KUNAI ? AbstractArrow.Pickup.DISALLOWED : AbstractArrow.Pickup.ALLOWED;
        return t;
    }
}
