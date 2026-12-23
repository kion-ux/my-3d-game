package dev.kiso.ninkai.combat.net;

import dev.kiso.ninkai.combat.entity.JutsuWave;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 波の足元の地形。前線が進む先の列だけを順に送る */
public record WaveRowsPayload(int entityId, int first, float front, List<JutsuWave.Row> rows) implements CustomPacketPayload {
    public static final Type<WaveRowsPayload> TYPE = new Type<>(NkId.of("combat/wave_rows"));
    public static final StreamCodec<FriendlyByteBuf, WaveRowsPayload> STREAM_CODEC = StreamCodec.of((b, p) -> {
        b.writeVarInt(p.entityId);
        b.writeVarInt(p.first);
        b.writeFloat(p.front);
        b.writeVarInt(p.rows.size());
        for (JutsuWave.Row r : p.rows) {
            b.writeFloat((float) r.x());
            b.writeFloat((float) r.z());
            b.writeFloat(r.yaw());
            b.writeFloat(r.width());
            b.writeVarInt(r.ground().length);
            // 高さは 1/16 ブロック刻みで十分。Short.MIN_VALUE は「地面が無い」
            for (float h : r.ground()) b.writeShort(Float.isNaN(h) ? Short.MIN_VALUE : Math.round(h * 16F));
        }
    }, b -> {
        int id = b.readVarInt(), first = b.readVarInt();
        float front = b.readFloat();
        int n = Math.min(512, b.readVarInt());
        List<JutsuWave.Row> rows = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            float x = b.readFloat(), z = b.readFloat(), yaw = b.readFloat(), width = b.readFloat();
            float[] g = new float[Math.min(256, b.readVarInt())];
            for (int k = 0; k < g.length; k++) {
                short s = b.readShort();
                g[k] = s == Short.MIN_VALUE ? Float.NaN : s / 16F;
            }
            rows.add(new JutsuWave.Row(x, z, yaw, width, g));
        }
        return new WaveRowsPayload(id, first, front, rows);
    });

    @Override
    public Type<WaveRowsPayload> type() {
        return TYPE;
    }
}
