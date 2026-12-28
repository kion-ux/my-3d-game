# 建築の道具 nkb

設計図は Python の関数1つ。`tools/build/catalog/<何か>.py` に書くと、点検・一覧絵・書き出しまで `nk.py` が行う。

```bash
python3 tools/build/nk.py list
python3 tools/build/nk.py lint   'homura/*'                    # 点検。0件になるまで直す
python3 tools/build/nk.py sheet  homura/chaya -o DIR           # 正面・角・背面・階ごとの切断・夜・室内  (--only corner,night --size 900x600 --cols 3)
python3 tools/build/nk.py export 'homura/*'                    # .nbt(DataVersion 3955)と建物情報。問題があると止まる(--force で通す)
python3 tools/dev/heavy.sh …                                   # 何十軒も描く時は nice -n 10 tools/dev/heavy.sh python3 tools/build/nk.py …
tools/build/lab.sh 台本 出力先                                 # 専用サーバーで実際の地形に集落を建てて書き出す(tools/build/lab.py で描く)
```
書き出し先: `data/ninkai/structure/<名>.nbt` と `data/ninkai/ninkai/building/<名>.json`（`dev/…` は src/dev へ）。集落の JSON からは `ninkai:<名>` で呼ぶ。見本は `src/dev/…/settlement/dev_homura.json`。

## 座標
x=東、y=上、z=南。**正面は南(+z)**。y=-1 が地面のブロック、y=0 が道や土間に立つ足の高さ。畳や板の間は y=0 に床を置き、y=1 を歩く。
置かないマスは地形が残る。`c.air(...)` は掘り抜く（部屋の中は必ず air にする）。敷地 `meta lot` は軒の出を含めない。

## 1軒を通しで（このまま動く）
```python
from nkb import Canvas, Face, Room, gable, pal, yard
from nkb.catalog import blueprint

@blueprint("homura/koya", roles=["house"])                      # 名前。roles は集落が建物を選ぶ時の札
def koya():
    c = Canvas(seed=1)
    P = pal("homura", walls="tsuchi", roof="yane_kogecha")      # 里の配役表 + この家だけの差し替え
    c.fill(0, -1, 0, 8, -1, 6, P["stone"]); c.fill(1, -1, 1, 3, -1, 5, P["doma"])      # 根石と土間
    c.fill(4, 0, 1, 7, 0, 5, P["itanoma"], axis="x")                                     # 板の間(1段上がる)
    f = Face(c, "south", 0, 8, 6, P)                            # 南の壁: x=0..8, z=6
    f.draw(4, ["wwwwwwwww",                                     # 一番上の段の y=4 から下へ。1文字=1マス
               "|RRR|hhh|",
               "|   |SSS|",
               "|   |SSS|",
               "|   |ooo|"])
    f.door(1, 0, 3, open=(1,))                                  # 幅3の格子戸。中の1枚を開けておく
    for side, a1, at in (("north", 8, 0), ("east", 6, 8), ("west", 6, 0)):
        g = Face(c, side, 0, a1, at, P)
        g.draw(4, ["w" * g.n, "|" + "h" * (g.n - 2) + "|", "|" + "wKw".center(g.n - 2, "w") + "|", "|" + "b" * (g.n - 2) + "|", "|" + "o" * (g.n - 2) + "|"])
    c.air(1, 0, 1, 3, 3, 5); c.air(4, 1, 1, 7, 3, 5)
    c.fill(1, 4, 1, 7, 4, 5, P["ceiling"])
    r = gable((-1, -2, 9, 8), 4, "LLSS", "x").place(c, P["roof"])                         # 軒の出まで含めた四角、軒の y、反り、棟の向き
    r.gable_wall(c, [(x, z) for x in (0, 8) for z in range(7)], 4, P["wall"])
    f.lanterns((1, 3, 5, 7), 3, d=1)                            # 軒の提灯(d=1 は壁の1マス外)
    c.set(3, 0, 3, "ninkai:shikiishi_slab[type=bottom]")        # 上がり框の踏み石
    Room(c, 4, 1, 7, 5, 1, 3, P).irori()                        # 歩く高さ y=1、天井まで3
    Room(c, 1, 1, 3, 5, 0, 4, P).kitchen("north")
    c.npc(2, 0, 3, "villager", "south")
    yard.maki(c, "north", 2, 6, -1, P)                          # 裏の薪
    c.meta.update(lot=(0, 0, 8, 6), door=2, cuts=[4], eyes=[("irori", (6.5, 2.6, 5.4), (4.5, 1, 2))])
    return c
```

## 立面図の文字（Face.draw）
向きは自動で外を向く。大文字は灯りの入った物。空白=触らない、`.`=空ける。

| 文字 | 物 | 文字 | 物 |
|---|---|---|---|
| `\|` `=` | 太柱（縦・横。出隅は縦に通る） | `i` `~` `+` | 細柱（縦・横・手前へ） |
| `w` `h` `v` `p` | 真壁（無地・貫・縦桟）、塗り壁 | `b` `B` `y` `n` `o` | 腰板・下見板・焼杉・なまこ・石 |
| `k K` `r R` `c C` | 格子窓・連子窓・虫籠窓 | `s S` `f F` `d` `a` | 障子・襖2種・格子戸・雨戸 |
| `N` `M` `x` | 暖簾・御簾・欄干 | `-` `_` `#` | 半ブロック下・上・板 |

ほかの部品: `door posts beam lanterns eave(庇) maru(丸窓) degoushi(出格子) kanban(看板) kumimono(斗栱) mon(里の紋 3x3) rect set`。`u`=外から見て左からの番号、`d`=外へ出るマス数。`legend={"X": "ninkai:…"}` で文字を足せる。

- 屋根: `gable`(切妻) `hip`(寄棟) `irimoya`(入母屋) `skirt`(裳階・庇) `merge`。形は `L`=緩い `S`=急 を軒から棟へ並べる。奥行が奇数なら棟は1本。棟瓦と鬼瓦は自動。
- 外まわり `yard`: `hei`(塀) `ishigaki`(勾配つき石垣) `steps engawa tourou ido niwa matsu kasa endai maki kemuridashi hoshimono hakokaidan`。
- 木 `yard.ki(c, x, y, z, "sakura|keyaki|ume", h, r, seed, big)`: 枝先ごとに小さな葉の塊。**大きな箱や一枚板の葉を置かない**。松は `matsu`。出来合いは `homura/ki_*` 7本。
- 広場は1棟として設計する（`catalog/homura_hiroba.py`）。敷石・縁石・溝・紋・井戸・高札場 `kousatsu`・屋台 `yatai`・灯りをまとめて `layout.plaza.center` に入れ、`plaza` の幅と奥行を同じ寸法にする。x の両端は町家の戸口、z の両端の真ん中は大通りなので空けておく。
- 紋の敷石 `ninkai:mon_ishi_<里>`（7×7枚で1つ。`hiroba` の `crest()` で敷く）。
- 道端の小物は `catalog/homura_komono.py`（`homura/ido` 広場の井戸、`homura/michi_*` 辻行灯・灯籠・樽・鉢・俵・薪・水桶）。集落の `scatter` に混ぜる。

## 部屋（Room）
`Room(c, x0, z0, x1, z1, 歩くy, 高さ, P)`。壁の内側の四角を渡すと、戸の位置を読んで通り道を空けたまま、広さに合わせて置く。
`tatami(toko="west") irori kitchen storage(戦利品表) bedroom(人数) shop("gofuku") workshop("kaji"|"hata"|"momo"|"e") shelf counter along put lamp andon loot`。
**壁と戸を先に、部屋を後に。** 戸を後から足したら `room.scan()`。

## 配役表（Pal）
`pal("homura"|"hayate"|"ikazuchi"|"iwao"|"mio"|"nouson", walls="shiro|tsuchi|ainezu|ara", stone="nozura|uchikomi|kirikomi", noren=…, 役=ブロック)`。設計図には役の名（`P["post"]`、`P.s("koushi", lit=True)`、`P.furn("chouchin")`）で書くので、里を替えれば同じ図が別の色になる。
- 家具・灯り・鉢は `palette.py` の `FURN` に1か所。**新しい家具ブロックが入ったら、ここを差し替えて export し直すだけ**。
- 古び: `c.replace("ninkai:shitamiita", [("ninkai:yakisugi", 1), ("ninkai:shitamiita", 5)])` のように割合で混ぜる。集落の `swaps` でも屋根の色が家ごとに変わる。

## 印
| 書き方 | 意味 |
|---|---|
| `c.npc(x, y, z, 役, 向き, shop=…)` | 人が立つ。マスは空気になる |
| `c.loot(x, y, z, "ninkai:chests/machiya", "barrel", 向き)` / `room.loot(表)` | 開けた時に中身が決まる。表は `machiya kura mise banya` |
| `c.mark("rope", x, y, z)` | 提灯の綱を結ぶ所。集落が道をまたいで渡す |
| `c.mark("seat", x, y, z, face="south")` ほか | 里人が何かをする場所。`seat` 腰かける・`ogamu` 拝む・`mizu` 井戸をのぞく・`kaimono` 店先・`asobu` 子どもの遊び場。`face` は居る人の向き。建物情報の `points` → 町を置く時に世界の座標（`Basho`）→ 台帳 `SettlementRecord.basho()`。使う側は `sato/Kurashi` |

地面の扱いは `meta`: `foundation="pad"`(既定。y=0 の床を地面まで伸ばす) / `"stilt"` / `"none"`。書き出す時、軒下(y=1 から屋根まで)と小屋裏の空きマスは空気になる（枝や斜面が入り込まない）。残したい時は `clear=False`。

## 点検（lint）が見る物
浮き・支えの無い提灯や暖簾／塞がった戸／合わない屋根の角／歩いて入れない部屋／明るさ5未満の床／敵が湧く暗がり／壁の中の人。わざとの物は `meta sealed=[(x0,y0,z0,x1,y1,z1)]`（入れなくてよい所）、`deco_doors=True`。

## 夜の明るさ
提灯の絵が光っていても、道が暗ければ夜の里にならない。目安は **道の足元の平均 9 以上、7未満が 15% 以下**（`tools/build/lab.py` の `Site(...).akari("図.png")` が測る）。
- 通り: 集落の `scatter` に `{"buildings": ["ninkai:homura/michi_akari"], "where": "street", "every": 7}`。`every` を付けると通りの左右交互に等間隔で並ぶ（戸口と段差は自動でよける）。`every` の無い物は散らす。
- 丈のある灯り（`tsuji_andon` は3段）は `part` を上まで全部置く。光るのは一番上の段だけ。
- 広場は紋や舞台を囲むように 8〜10 マスおき。
- 道の材料は集落の `materials`（street side lane shoulder yard paving plaza wall stair）で里ごとに替える。見本は `dev_homura.json`。

## 実機で撮る
`/place structure` は里全体のチャンクが読み込まれていないと失敗する。先に `cmd forceload add x0 z0 x1 z1`（256チャンクまで）→ `fast 900` → `cmd place structure ninkai:dev_homura 0 0 0`。座標は同じ種の `lab.sh` の書き出しと一致するので、構図は lab.py で決めてから撮る。

## 組物と看板のブロック
`tools/blocks/kumiki.py`: 太柱3種、斗栱と出桁(黒・朱)、虫籠窓、門扉 `monpi`、里の紋 `mon_*`、袖看板 `kanban_*`(cha gofuku kusuri kaji yado yu yorozu meshi)、反物棚、野点傘、大提灯 `oochouchin`。大きく張り出す物（紋・傘・大提灯）は、まわりのマスを空けておく。
