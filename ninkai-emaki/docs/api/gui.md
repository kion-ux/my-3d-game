# 画面（忍術絵巻・忍の書・感応紙）

`client/gui/` にある。部品（筆・印章・キーの札・音）は `client/gui/kit/`、下敷きの大きな絵は `textures/gui/screen/`（`tools/ui/screens.py` が描く）。

| 画面 | 開き方 | クラス |
|---|---|---|
| 忍術絵巻 | 忍モードで `key.ninkai.list`（Tab） | `JutsuScrollScreen` + `JutsuSheet`（右の札） |
| 忍の書 | `key.ninkai.book`（H）、忍の書を使う | `BookScreen` |
| 感応紙 | 感応紙が二つの系統に応えた時 | `AffinityScreen`（サーバーとのやりとりは `net/AffinityNet`） |

## 術を足した人がすること

何もしなくてよい。登録された術は絵巻に自動で並ぶ。言語ファイルの名前・`.yomi`・説明、`pose()`、`signs()`、等級、消費がそのまま札になる。
右の札の人形は `signs()` の印を順に結び、`pose()` のクリップを演じる。姿勢が無い術は最後の印のあと立ち姿になる。

## 文章の書き方（`gui.json`）

- `{key.ninkai.guard}` … いま割り当てられているキーの札になる。キーの名を文に直接書かない。
- `*強調*` … 朱の字。`・` で始めると箇条書き。
- 手引きの項目は `Guide.TOPICS`。`gui.ninkai.guide.<項目>.1` `.2` … を順に読み、`.h2` があればその前に小見出しが付く。挿絵は `textures/gui/screen/guide/<項目>.png`（640×320、`tools/ui/screens_guide.py`）。

## 新しい画面を作る

`NkScreen` を継いで `paint(Ink)` に描く。

- 座標は仮想の画面 `vw`×`vh`。GUIスケールが小さくても読める大きさになる。おおよそ 320×240 から 1100×620 まで崩れないように組む。
- 押せる場所は描く時に `zone(名前, x, y, w, h, 左, 右)` で届け出る。戻り値がかざし具合 0..1。切り抜き `clip`/`unclip` の外は押せない。
- 文は `Flow.wrap(ink, 文, 幅)`、頁に分かれる読み物は `Doc`、大きな絵は `Art`。
- 数や持ち物を変える操作は必ずサーバーへ送り、サーバー側で確かめ直す（`AffinityNet.Choose` が手本）。

## 試す

台本で `call dev.kiso.ninkai.dev.gui.GuiDebug#drag x y x2 y2`（つまんで運ぶ）、`#key コード 修飾`、`#lang en_us`、`call dev.kiso.ninkai.dev.hud.HudDebug#scale 3`。
