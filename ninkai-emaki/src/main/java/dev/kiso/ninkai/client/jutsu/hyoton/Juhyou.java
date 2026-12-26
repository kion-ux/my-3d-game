package dev.kiso.ninkai.client.jutsu.hyoton;

import dev.kiso.ninkai.client.fx.FxContext;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 樹氷。まわりに本当にある葉のブロックを調べ、霜の輪が届いた順に一枚ずつ白く凍らせる。絵だけで、葉そのものは変えない */
final class Juhyou {
    /** 葉1つ: 中心と、凍る時刻、面の始まりと終わり */
    record Ha(Vec3 at, float when, int from, int to) {}

    final Kata kata = new Kata();
    final List<Ha> ha = new ArrayList<>();
    final Vec3 origin;

    Juhyou(FxContext c, Vec3 at, double radius, float start, double speed, int max) {
        origin = at;
        List<BlockPos> found = new ArrayList<>();
        BlockPos o = BlockPos.containing(at);
        int r = (int) radius;
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-r, -3, -r), o.offset(r, 17, r))) {
            double dx = p.getX() + 0.5 - at.x, dz = p.getZ() + 0.5 - at.z;
            if (dx * dx + dz * dz > radius * radius || !c.level.getBlockState(p).is(BlockTags.LEAVES)) continue;
            boolean open = false;
            for (Direction d : Direction.values()) open |= c.level.getBlockState(p.relative(d)).isAir();
            if (open) found.add(p.immutable());
        }
        // 多すぎる森では間引く
        float keep = Math.min(1, max / (float) Math.max(1, found.size()));
        for (BlockPos p : found) {
            int id = p.hashCode();
            if (Koori.hash(id) > keep) continue;
            float x = (float) (p.getX() + 0.5 - at.x), y = (float) (p.getY() + 0.5 - at.y), z = (float) (p.getZ() + 0.5 - at.z), h = 0.53F;
            int from = kata.n;
            for (Direction d : Direction.values()) {
                if (d == Direction.DOWN && Koori.hash(id + 3) < 0.7F || !c.level.getBlockState(p.relative(d)).isAir()) continue;
                float u = 384 + 32 * (int) (Koori.hash(id + d.ordinal() * 7) * 4), w = 192 + 32 * (int) (Koori.hash(id + d.ordinal() * 13) * 4);
                kata.cell(u, w, 32, 32, 512).paint(1, d == Direction.UP ? 1.02F : d.getAxis() == Direction.Axis.X ? 0.70F : 0.82F, d == Direction.UP ? 1 : 0.86F);
                float nx = d.getStepX(), ny = d.getStepY(), nz = d.getStepZ(), up = d == Direction.UP ? 0.62F : h;
                if (d == Direction.UP) kata.quad(x - h, y + up, z + h, x + h, y + up, z + h, x + h, y + up, z - h, x - h, y + up, z - h);
                else if (d == Direction.DOWN) kata.quad(x - h, y - h, z - h, x + h, y - h, z - h, x + h, y - h, z + h, x - h, y - h, z + h);
                else kata.quad(x + nx * h - nz * h, y - h, z + nz * h + nx * h, x + nx * h + nz * h, y - h, z + nz * h - nx * h, x + nx * h + nz * h, y + 0.58F, z + nz * h - nx * h, x + nx * h - nz * h, y + 0.58F, z + nz * h + nx * h);
            }
            if (kata.n > from) ha.add(new Ha(at.add(x, y, z), start + (float) (Math.sqrt(x * x + z * z) / speed) + 5 + 9 * Koori.hash(id + 11), from, kata.n));
        }
    }

    /** age tick の凍り具合を面へ書き込む。gone=最後に欠けて消える進み 0..1 */
    void freeze(float age, float gone) {
        for (Ha h : ha) {
            float e = Math.max(1 - Mth.clamp((age - h.when) / 4F, 0, 1), gone);
            for (int i = h.from; i < h.to; i += 9) kata.v[i + 8] = e;
        }
    }
}
