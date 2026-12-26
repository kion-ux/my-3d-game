"""街のテクスチャ配列 (T_City_*) は全段が 2048 でなければならない。1024 で作った組の 2048 の写しを Textures/City に書く。

  python Tools/Textures/gen_city_layers.py        (numpy と Pillow だけで動く。元の組を変えたら実行し直す)
GlassLit2K の ORM は B に「灯りの強さ」を持つ (金属度は 0 なので空いている)。M_City が BC x 暖色 x B で光らせる。
"""
import os

import numpy as np
from PIL import Image

HERE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "SourceAssets", "Textures")
SIZE = 2048
LIGHT = 2.5            # B = 1 のときの倍率 (tw_materials.CITY_LIGHT と同じ値)


def find(name):
    for base, _, names in os.walk(HERE):
        if name + ".jpg" in names and not base.endswith("City"):
            return np.asarray(Image.open(os.path.join(base, name + ".jpg")).convert("RGB"), "f4") / 255.0
    raise FileNotFoundError(name)


def grow(x):
    """継ぎ目が出ないよう、外側に 1 周ぶんの余白を付けて拡大する"""
    pad = 16
    x = np.pad(x, ((pad, pad), (pad, pad), (0, 0)), "wrap")
    side = SIZE // (x.shape[0] - 2 * pad)
    big = [np.asarray(Image.fromarray(x[..., k]).resize((x.shape[1] * side, x.shape[0] * side), Image.BICUBIC)) for k in range(3)]
    return np.stack(big, -1)[pad * side:-pad * side, pad * side:-pad * side]


def save(name, x):
    folder = os.path.join(HERE, "City")
    os.makedirs(folder, exist_ok=True)
    Image.fromarray((np.clip(x, 0, 1) * 255 + 0.5).astype("u1")).save(os.path.join(folder, name + ".jpg"), quality=93, subsampling=0)
    print(name, x.shape, x.mean((0, 1)).round(3))


def normal(x):
    v = grow(x) * 2 - 1
    return v / np.linalg.norm(v, axis=-1, keepdims=True) * 0.5 + 0.5


for name in ("RopeHemp", "LeatherWorn", "GlassWindow"):
    save(f"T_{name}2K_BC", grow(find(f"T_{name}_BC")))
    save(f"T_{name}2K_ORM", grow(find(f"T_{name}_ORM")))
    save(f"T_{name}2K_N", normal(find(f"T_{name}_N")))
color, glow, orm = find("T_GlassLit_BC"), find("T_GlassLit_E"), find("T_GlassWindow_ORM")
flat, warm = color ** 2.2, glow ** 2.2
tone = (flat * warm).sum((0, 1)) / (flat * flat).sum((0, 1))            # 灯りの色 = BC に掛ける最小二乗の色
power = (warm * tone * flat).sum(-1) / np.maximum(((tone * flat) ** 2).sum(-1), 1e-5)
print("tone", tone.round(3), "power p50 p99", np.percentile(power, (50, 99)).round(2), "error",
      np.abs(tone * flat * np.clip(power, 0, LIGHT)[..., None] - warm).mean().round(4), "of", warm.mean().round(4))
save("T_GlassLit2K_BC", grow(color))
save("T_GlassLit2K_ORM", grow(np.dstack([orm[..., 0], orm[..., 1], np.clip(power / LIGHT, 0, 1)])))
save("T_GlassLit2K_N", normal(find("T_GlassWindow_N")))
