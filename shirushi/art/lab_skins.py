"""lab用の仮スキン（64x64）。術者と標的。陰影つきで部位の動きが読めるようにする。"""
import numpy as np
from PIL import Image
from kit.color import rgb
from kit.paths import out


def skin(path, cloth, cloth2, trim, face, hair, band, eye):
    a = np.zeros((64, 64, 4), np.uint8)
    rnd = np.random.default_rng(3)

    def box(u, v, w, h, d, paint):
        for name, (x, y, ww, hh) in dict(right=(u, v + d, d, h), front=(u + d, v + d, w, h), left=(u + d + w, v + d, d, h),
                                         back=(u + d + w + d, v + d, w, h), top=(u + d, v, w, d), bottom=(u + d + w, v, w, d)).items():
            for j in range(hh):
                for i in range(ww):
                    c = paint(name, i, j, ww, hh)
                    if c is None:
                        continue
                    k = 1 - 0.16 * j / max(1, hh) + rnd.uniform(-.03, .03)
                    if name in ('right', 'left'):
                        k *= 0.94
                    if i in (0, ww - 1):
                        k *= 0.95
                    a[y + j, x + i] = [*np.clip(rgb(c) * k * 255, 0, 255).astype(int), 255]

    def head(n, i, j, w, h):
        if n == 'front':
            if j in (3, 4) and 1 <= i <= 6:
                if j == 4 and i in (1, 2, 5, 6):
                    return '#F6F2EA' if i in (1, 6) else eye
                return face
            return hair if j < 2 else band if j == 2 else cloth2
        if n in ('right', 'left', 'back'):
            return hair if j < 2 else band if j == 2 else cloth2
        return hair

    def body(n, i, j, w, h):
        if n == 'front':
            if j < 5 and abs(i - 3.5) < 1.2 - j * 0.2 + 0.4:
                return face if j < 2 else trim
            if i - j * 0.9 in (0, 1) and j < 7:
                return trim
        if j in (8, 9):
            return band
        return cloth if j < 9 else cloth2

    def arm(n, i, j, w, h):
        if n == 'bottom' or j >= 9:
            return face
        if j in (7, 8):
            return trim if j == 7 else cloth2
        return cloth if j < 5 else cloth2

    def leg(n, i, j, w, h):
        if n == 'bottom':
            return '#2A2420'
        if j >= 10:
            return '#2A2420'
        if j >= 6:
            return trim if j % 2 == 0 else cloth2
        return cloth

    box(0, 0, 8, 8, 8, head)
    box(16, 16, 8, 12, 4, body)
    box(40, 16, 4, 12, 4, arm)
    box(32, 48, 4, 12, 4, arm)
    box(0, 16, 4, 12, 4, leg)
    box(16, 48, 4, 12, 4, leg)
    Image.fromarray(a, 'RGBA').save(out(path))


skin('textures/entity/lab_ninja.png', '#2E3550', '#1F2438', '#C9BFA8', '#E8B58C', '#2A2230', '#C8402C', '#3A2A22')
skin('textures/entity/lab_foe.png', '#6A2C2C', '#3E1D22', '#B9A27E', '#D9A880', '#4A3A30', '#3A3A44', '#7A1A1A')
