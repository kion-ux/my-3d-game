package dev.kiso.ninkai.fx;

import dev.kiso.ninkai.util.NkId;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * サーバー → クライアントのエフェクト発火口。描画は一切ここでは行わない（専用サーバーでも安全）。
 *
 * <pre>{@code
 * Fx.at(level, "katon/guren_ohdama/burst", pos).dir(look).scale(2.5F).send();
 * Fx.on(caster, "raiton/raigai/aura").param(0, 200).send();
 * }</pre>
 * クライアント側では {@code client.fx.FxRegistry.register("katon/guren_ohdama/burst", ctx -> ...)} が受け取る。
 */
public final class Fx {
    private final ServerLevel level;
    private final ResourceLocation id;
    private Vec3 pos;
    private Vec3 dir = new Vec3(0, 0, 1);
    private Vec3 target = Vec3.ZERO;
    private float scale = 1F;
    private int color = -1;
    private int entityId = -1;
    private int targetId = -1;
    private float[] params = new float[0];
    private double range = 96;

    private Fx(ServerLevel level, ResourceLocation id, Vec3 pos) {
        this.level = level;
        this.id = id;
        this.pos = pos;
    }

    public static Fx at(ServerLevel level, String id, Vec3 pos) {
        return new Fx(level, NkId.of(id), pos);
    }

    /** エンティティに追従するエフェクト（クライアントは ctx.entity() で実体を得る） */
    public static Fx on(Entity entity, String id) {
        Fx fx = new Fx((ServerLevel) entity.level(), NkId.of(id), entity.position());
        fx.entityId = entity.getId();
        fx.dir = entity.getLookAngle();
        return fx;
    }

    public Fx pos(Vec3 v) { this.pos = v; return this; }
    public Fx dir(Vec3 v) { this.dir = v; return this; }
    public Fx target(Vec3 v) { this.target = v; return this; }
    public Fx target(Entity e) { this.targetId = e.getId(); this.target = e.position().add(0, e.getBbHeight() * 0.5, 0); return this; }
    public Fx entity(Entity e) { this.entityId = e.getId(); return this; }
    public Fx scale(float v) { this.scale = v; return this; }
    public Fx color(int rgb) { this.color = rgb; return this; }
    /** 自由に使える数値引数（持続tick、段階、本数など） */
    public Fx params(float... values) { this.params = values; return this; }
    public Fx range(double blocks) { this.range = blocks; return this; }

    private FxPayload payload() {
        return new FxPayload(id, pos, dir, target, scale, color, entityId, targetId, level.random.nextInt(), params);
    }

    /** 周囲の全プレイヤーへ送る（術者本人を含む） */
    public void send() {
        PacketDistributor.sendToPlayersNear(level, null, pos.x, pos.y, pos.z, range, payload());
    }

    public void sendTo(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, payload());
    }
}
