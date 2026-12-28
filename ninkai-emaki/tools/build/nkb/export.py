"""設計図 → .nbt と建物情報。Java 側(world/data/Building.java)が読む。

  .nbt   data/ninkai/structure/<名>.nbt        DataVersion 3955(1.21.1)
  情報   data/ninkai/ninkai/building/<名>.json  敷地・正面の戸の位置・足元の納め方・役・綱の端・目印

meta: lot=(x0,z0,x1,z1) 敷地(軒の出を除く。省略時は y<=0 のブロックの範囲) / door=正面の戸の x / foundation=pad|stilt|none / roles=[…] / soft / clear=False(軒下の地形や木を残す)
目印: npc は雛形の中のデータ用ブロックへ(ゲームが読む)。rope は綱の端(無ければ軒先に自動で付く)。ほか(anchor 以外)は情報の points へ名前ごとに並ぶ。
"""
import json
import os

from . import nbt
from .state import AIR, S

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "../../.."))
DATA_VERSION = 3955


def base(name):
    return os.path.join(ROOT, "src/dev/resources/data/ninkai" if name.startswith("dev/") else "src/main/resources/data/ninkai")


def clear_under(c):
    """屋根や庇の下(y=1 から屋根まで)と小屋裏の空きマスを空気にする。木の枝や斜面が軒下・縁へ入り込まない"""
    top = {}
    for (x, y, z), s in c.b.items():
        if s is not AIR:
            top[x, z] = max(y, top.get((x, z), -99))
    for (x, z), t in top.items():
        if t >= 3:
            for y in range(1, t):
                if (x, y, z) not in c.b:
                    c.b[x, y, z] = AIR


def tsuna(c):
    """提灯の綱の結び目。書いていない家には、軒先の両端(軒のすぐ下)に付ける。meta tsuna=False で付けない"""
    lot = c.meta.get("lot")
    if any(k == "rope" for k, *_ in c.marks) or not c.meta.get("tsuna", True) or not lot or not 7 <= lot[2] - lot[0] + 1 <= 19 or lot[3] - lot[1] < 8:
        return
    full = lambda x, y, z: c.b.get((x, y, z), AIR) is not AIR
    for x in (lot[0] + 1, lot[2] - 1):
        for z in (lot[3] + 1, lot[3], lot[3] - 1):                  # 綱は中ほどで1〜2段たるむので、5段より低い軒は使わない
            y = next((y for y in range(6, 12) if full(x, y, z) and not full(x, y - 1, z)), None)
            if y and not full(x, y - 2, z):
                c.mark("rope", x, y - 1, z)
                break


def save(name, c):
    c.finalize()
    if name.count("/") and not name.split("/")[1].startswith(("michi", "ki_", "take")):
        tsuna(c)
    if c.meta.get("clear", not name.startswith("dev/")):
        clear_under(c)
    x0, y0, z0, x1, y1, z1 = c.bounds()
    pal, blocks = {}, []
    npc = {}
    for k, p, d in c.marks:
        if k == "npc":
            npc[p] = "npc;" + ";".join(f"{a}={v}" for a, v in d.items())
            x0, y0, z0, x1, y1, z1 = min(x0, p[0]), min(y0, p[1]), min(z0, p[2]), max(x1, p[0]), max(y1, p[1]), max(z1, p[2])

    def idx(s):
        return pal.setdefault(s, len(pal))
    # 土台から上へ。支えの要る物(灯り・花・絨毯・戸)は最後に置く
    late = lambda s: s.id.endswith(("lantern", "carpet", "candle", "torch", "ladder", "_door")) or s.id.startswith(("potted", "noren", "hoshi_", "nawabashigo", "kuronawa", "mino_kasa", "nougu", "nae", "inaho", "flower_pot", "chouchin", "oochouchin", "tsuridourou", "andon", "teshoku", "shokudai"))
    for p, s in sorted(c.b.items(), key=lambda t: (late(t[1]), t[0][1], t[0][2], t[0][0])):
        if p in npc:
            continue
        e = {"pos": [p[0] - x0, p[1] - y0, p[2] - z0], "state": idx(s)}
        if p in c.be:
            e["nbt"] = c.be[p]
        blocks.append(e)
    sb = S("structure_block", mode="data")
    for p, text in sorted(npc.items()):
        blocks.append({"pos": [p[0] - x0, p[1] - y0, p[2] - z0], "state": idx(sb), "nbt": {"id": "minecraft:structure_block", "mode": "DATA", "metadata": text}})
    size = [x1 - x0 + 1, y1 - y0 + 1, z1 - z0 + 1]
    root = {"DataVersion": DATA_VERSION, "size": size, "entities": [], "blocks": blocks,
            "palette": [{"Name": s.name, "Properties": s.props} if s.props else {"Name": s.name} for s in pal]}
    b = base(name)
    path = os.path.join(b, "structure", name + ".nbt")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    nbt.dump(path, root)

    m = c.meta
    lot = m.get("lot")
    if lot is None:
        low = [p for p, s in c.b.items() if p[1] <= 0 and s is not AIR]
        lot = (min(p[0] for p in low), min(p[2] for p in low), max(p[0] for p in low), max(p[2] for p in low))
    info = {"template": "ninkai:" + name, "size": size, "ground": -y0, "lot": [lot[0] - x0, lot[1] - z0, lot[2] - x0, lot[3] - z0],
            "door": m.get("door", (lot[0] + lot[2]) // 2) - x0, "foundation": m.get("foundation", "pad")}
    if m.get("roles"):
        info["roles"] = list(m["roles"])
    if m.get("soft"):
        info["soft"] = True
    ropes = [[p[0] - x0, p[1] - y0, p[2] - z0] for k, p, _ in c.marks if k == "rope"]
    if ropes:
        info["ropes"] = ropes
    pts = {}
    for k, p, d in c.marks:
        if k not in ("npc", "rope"):
            pts.setdefault(k, []).append({"at": [p[0] - x0, p[1] - y0, p[2] - z0], **d})
    if pts:
        info["points"] = pts
    path = os.path.join(b, "ninkai/building", name + ".json")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(info, f, ensure_ascii=False, indent=1)
        f.write("\n")
    return size, len(blocks)
