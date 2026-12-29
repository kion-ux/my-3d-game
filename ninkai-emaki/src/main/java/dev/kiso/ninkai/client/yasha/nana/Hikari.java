package dev.kiso.ninkai.client.yasha.nana;

import com.mojang.blaze3d.vertex.BufferBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 水に映る光。技の光のうち、水の中にも見せたい物をここへ置く。逆さの紙にだけ描かれ、足音の輪で一緒に砕ける */
final class Hikari implements Suikyou.Tatsu {
    /** b=描く先 me=見ている目（カメラ基準。水の中では水の下） a=経った tick t=0..1 */
    interface E {
        void kaku(Fude f, float a, float t);
    }

    private record Hi(E e, int life, int[] age) {}

    private static final Hikari ORE = new Hikari();
    private final List<Hi> all = new ArrayList<>();

    private Hikari() {}

    /** life の間、水の中に光を置く */
    static void oku(int life, E e) {
        ORE.all.add(new Hi(e, life, new int[] {0}));
        Suikyou.tatsu(ORE);
    }

    static void clear() {
        ORE.all.clear();
    }

    @Override
    public boolean tick() {
        all.removeIf(h -> ++h.age[0] > h.life);
        return !all.isEmpty();
    }

    @Override
    public void kaku(Vec3 cam, float pt, boolean sakasa) {
        if (!sakasa) return;
        BufferBuilder b = Suikyou.hikari();
        Fude f = new Fude(b, cam, new Vec3(0, 2 * (Suikyou.men() - cam.y), 0));
        for (Hi h : all) {
            float a = h.age[0] + pt;
            if (a <= h.life) h.e.kaku(f, a, a / h.life);
        }
        Suikyou.owari(b);
    }

    /** 光を置く筆 */
    record Fude(BufferBuilder b, Vec3 cam, Vec3 me) {
        /** 点。目の方を向く */
        void ten(Vec3 at, float size, int rgb, float a) {
            ita(at, size, 64, 0, 64, rgb, a);
        }

        /** 大きな星 */
        void hoshi(Vec3 at, float size, int rgb, float a) {
            ita(at, size, 256, 128, 128, rgb, a);
        }

        private void ita(Vec3 at, float size, int x, int y, int l, int rgb, float a) {
            if (a < 0.01F) return;
            Vec3 p = at.subtract(cam), f = p.subtract(me).normalize(), r = f.cross(new Vec3(0, 1, 0)).normalize().scale(size), u = r.cross(f).normalize().scale(size);
            int c = Hoshizora.rgba(rgb, a);
            Hoshizora.v(b, p.subtract(r).add(u), x + 0.5F, y + 0.5F, c);
            Hoshizora.v(b, p.add(r).add(u), x + l - 0.5F, y + 0.5F, c);
            Hoshizora.v(b, p.add(r).subtract(u), x + l - 0.5F, y + l - 0.5F, c);
            Hoshizora.v(b, p.subtract(r).subtract(u), x + 0.5F, y + l - 0.5F, c);
        }

        /** p から q への筋。q の側が頭 */
        void suji(Vec3 p0, Vec3 q0, float w, int rgb, float a) {
            if (a < 0.01F) return;
            Vec3 p = p0.subtract(cam), q = q0.subtract(cam), f = q.subtract(p), n = f.cross(p.add(q).scale(0.5).subtract(me)).normalize().scale(w);
            int c = Hoshizora.rgba(rgb, a);
            Hoshizora.v(b, p.add(n), 129, 1, c);
            Hoshizora.v(b, q.add(n), 255, 1, c);
            Hoshizora.v(b, q.subtract(n), 255, 31, c);
            Hoshizora.v(b, p.subtract(n), 129, 31, c);
        }

        /** 水と平らな弧。from から to（度）まで */
        void yumi(Vec3 o, float r, float w, float from, float to, int rgb, float a) {
            if (a < 0.01F) return;
            int n = Math.max(4, Math.round(Math.abs(to - from) / 9));
            Vec3 c0 = o.subtract(cam);
            for (int i = 0; i < n; i++) {
                float u = i / (float) n, v = (i + 1) / (float) n, a0 = Mth.lerp(u, from, to) * Mth.DEG_TO_RAD, a1 = Mth.lerp(v, from, to) * Mth.DEG_TO_RAD, k0 = Mth.sin(u * Mth.PI), k1 = Mth.sin(v * Mth.PI);
                int c = Hoshizora.rgba(rgb, a * Math.max(k0, k1));
                Hoshizora.v(b, c0.add(Mth.cos(a0) * r, 0, Mth.sin(a0) * r), 180, 33, c);
                Hoshizora.v(b, c0.add(Mth.cos(a1) * r, 0, Mth.sin(a1) * r), 200, 33, c);
                Hoshizora.v(b, c0.add(Mth.cos(a1) * (r - w * k1), 0, Mth.sin(a1) * (r - w * k1)), 200, 63, c);
                Hoshizora.v(b, c0.add(Mth.cos(a0) * (r - w * k0), 0, Mth.sin(a0) * (r - w * k0)), 180, 63, c);
            }
        }
    }
}
