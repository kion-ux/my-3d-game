"""見本: 色階段を当てて、夜・明るい地面・草の3背景に重ねた一覧を作る"""
import numpy as np
from PIL import Image, ImageDraw

from . import noise

# (位置, 0xRRGGBB, 不透明度) 暗→基調→明→芯。docs/api/fxart.md の推奨色階段もこの名前で書く
RAMPS = {
    "fire": ["3A0A08", "A81E0C", "FF5A1E", "FFB03A", "FFF3C0"],
    "blackfire": ["050308", "120A18", "2A1440", "7A2A8A", "FFB8E8"],
    "onibi": ["10204A", "2458B0", "4FA8FF", "B8F0FF", "FFFFFF"],
    "blast": [(0, "1C171C"), (.12, "3A3034"), (.22, "6A5A56"), (.32, "9A8878"), (.42, "C83A12"), (.58, "FF6A1E"),
              (.8, "FFC04A"), (1, "FFFBE0")],
    "smoke": ["6E6A74", "A19CA6", "C9C5CB", "E9E6E8", "FFFFFF"],
    "dark_smoke": ["17141B", "2C2830", "4A444C", "756C70", "A89C98"],
    "ash": ["2B2628", "4E4744", "7C726A", "A89C90", "D8CEC0"],
    "dust": ["5E4630", "8F6E4A", "BC9868", "DDC092", "F4E3BE"],
    "sand": ["5C4A2C", "A07E46", "DDB765", "F2D994", "FFF3D0"],
    "water": ["0E3A78", "1F6CC0", "3AA0F0", "9FE4FF", "FFFFFF"],
    "lightning": ["2A2378", "5560E0", "7C8CFF", "C8D8FF", "FFFFFF"],
    "wind": ["14584F", "36A890", "5FE0C0", "B8FFE8", "FFFFFF"],
    "earth": ["2E1E14", "54331A", "8A5E34", "C08E58", "E8C898"],
    "ice": ["245A86", "4AA0D0", "7FD8F5", "CFF6FF", "FFFFFF"],
    "lava": ["1A0A08", "6A1408", "E8480E", "FFA81E", "FFF6A0"],
    "wood": ["2C4A17", "4E8028", "7BC043", "BCE878", "F2FFC8"],
    "petal": ["9A3A5E", "D8708E", "F4A8BC", "FFD8E2", "FFFFFF"],
    "maple": ["5A140E", "A82A14", "E0561E", "F89A3A", "FFE098"],
    "shadow": ["07050E", "1B1030", "4A2E7A", "8A5CC8", "E8D0FF"],
    "ink": ["08070A", "1C1A22", "3A3742", "6B6672", "A8A4AC"],
    "chakra": ["0E3A78", "2C80D8", "5CC0FF", "C0F0FF", "FFFFFF"],
    "gold": ["7A3A12", "C27A20", "F2B840", "FFE896", "FFFFFF"],
    "seal": ["3A0A0C", "8A1A18", "D8433B", "FF9A70", "FFF0D8"],
    "light": ["806040", "D0A860", "FFE0A0", "FFF6DC", "FFFFFF"],
    "steel": ["2A3040", "6A7890", "B0C0D8", "E4F0FF", "FFFFFF"],
    "eye": ["200818", "7A1A58", "D04A9A", "FFA8D8", "FFFFFF"],
    "paper": ["6E6048", "B8A98A", "E9DEC4", "F8F2E2", "FFFFFF"],
    "grey": ["000000", "404040", "808080", "C0C0C0", "FFFFFF"],
}


def lut(name):
    r = RAMPS[name]
    pos = [p for p, _ in r] if isinstance(r[0], tuple) else np.linspace(0, 1, len(r))
    r = [h for _, h in r] if isinstance(r[0], tuple) else r
    c = np.array([[int(h[i:i + 2], 16) for i in (0, 2, 4)] for h in r], np.float32) / 255
    x = np.linspace(0, 1, 256)
    return np.stack([np.interp(x, pos, c[:, k]) for k in range(3)], -1)


def shade(fr, ramp, mode="ramp", erode=0.0):
    """(…,4) → 乗算済み色と背景の残り率"""
    if mode == "color":
        return fr[..., :3], 1 - fr[..., 3]
    col = lut(ramp)[(np.clip(fr[..., 0], 0, 1) * 255).astype(int)]
    a = fr[..., 3] * (fr[..., 2] >= erode)
    return col * a[..., None], 1 - a * (1 - fr[..., 1])


def backdrop(kind, h, w):
    y, x = np.mgrid[0:h, 0:w] // 4
    n = noise.fbm(x / 3.0, y / 3.0, 0, octaves=2, seed=5)
    c = {"dark": ([14, 16, 26], 5), "light": ([206, 214, 222], 10), "grass": ([98, 142, 66], 22),
         "mid": ([120, 118, 112], 10)}[kind]
    return np.clip(np.array(c[0], np.float32) + n[..., None] * c[1], 0, 255) / 255


def paint(fr, ramp, mode, bg, zoom=2, erode=0.0):
    c, k = shade(fr, ramp, mode, erode)
    c = c.repeat(zoom, 0).repeat(zoom, 1)
    k = k.repeat(zoom, 0).repeat(zoom, 1)
    return np.clip(backdrop(bg, *k.shape) * k[..., None] + c, 0, 1)


def strip(fr, s, bg="dark", zoom=2, cols=8, pick=None, erode=0.0, ramp=None):
    """コマを並べた一覧"""
    idx = range(len(fr)) if pick is None else pick
    cells = [paint(fr[i], ramp or s.ramp, s.mode, bg, zoom, erode) for i in idx]
    h, w, _ = cells[0].shape
    rows = -(-len(cells) // cols)
    out = np.zeros((rows * (h + 2), cols * (w + 2), 3), np.float32) + 0.35
    for i, c in enumerate(cells):
        y, x = divmod(i, cols)
        out[y * (h + 2):y * (h + 2) + h, x * (w + 2):x * (w + 2) + w] = c
    return out


def save(img, path):
    Image.fromarray((np.clip(img, 0, 1) * 255).astype(np.uint8)).save(path)


def label(img, text):
    im = Image.fromarray((np.clip(img, 0, 1) * 255).astype(np.uint8))
    top = Image.new("RGB", (im.width, im.height + 14), (24, 22, 28))
    top.paste(im, (0, 14))
    ImageDraw.Draw(top).text((3, 1), text, fill=(240, 226, 190))
    return np.asarray(top, np.float32) / 255


def vstack(imgs):
    w = max(i.shape[1] for i in imgs)
    return np.concatenate([np.pad(i, ((0, 6), (0, w - i.shape[1]), (0, 0)), constant_values=0.1) for i in imgs])
