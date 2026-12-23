"""腕を流れるチャクラの模様 textures/nk/chakra.png（64x64、上下左右がつながる）。スキンと同じUVで腕に重ね、足し算で光らせる。
縦（v）が腕の軸。先へ向かって流れる筋と、所々の明るい粒。"""
import os
import numpy as np
from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), '../../../src/main/resources/assets/ninkai/textures/nk/chakra.png')
N = 64


def wave(rng, waves, kx, ky):
    """N で一周する滑らかな雑音"""
    y, x = np.mgrid[0:N, 0:N] / N * 2 * np.pi
    a = np.zeros((N, N))
    for _ in range(waves):
        a += np.sin(x * rng.integers(-kx, kx + 1) + y * rng.integers(1, ky + 1) + rng.uniform(0, 2 * np.pi)) * rng.uniform(.4, 1)
    return a / np.abs(a).max()


def main():
    rng = np.random.default_rng(7)
    y, x = np.mgrid[0:N, 0:N]
    bend = wave(rng, 6, 2, 3) * 2.2
    # 4px おきの筋。揺れながら流れる
    line = np.abs(((x + bend) / 4 + .5) % 1 - .5) * 2
    line = np.clip(1 - line * 1.6, 0, 1) ** 1.5
    pulse = np.clip(wave(rng, 7, 5, 6) * .9 + .45, 0, 1)
    a = .20 + .80 * line * pulse
    seed = rng.random((N, N))
    a = np.where(seed > .985, 1, a)
    a = np.round(a * 6) / 6
    Image.fromarray((np.clip(a, 0, 1) * 255).astype(np.uint8)).convert('RGB').save(OUT, optimize=True)


if __name__ == '__main__':
    main()
