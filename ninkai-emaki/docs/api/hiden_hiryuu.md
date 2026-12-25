# 緋龍流の道具箱（緋龍槍・火の輪・緋の龍）

秘伝・緋龍流の術と、緋と金の火・龍の絵を使いたい時のための早見。

## 緋龍槍の動き
- 型は `hiryuu`（`jutsu/hiden/hiryuu/YariStyle`）。連撃 `hiryuu_1`（袈裟回し）`hiryuu_2`（逆袈裟）`hiryuu_3` `hiryuu_4`（二段突き）`hiryuu_5`（石突払い）`hiryuu_6`（頭上の大回し・締め。火が付く）、走り込み `hiryuu_dash`、見得 `hiryuu_draw` `hiryuu_rest`
- 印は `hiryuu_in`（体の右で槍を回す）。術の構えは `tools/nk/content/clips_hiryuu.py` に足す。`yari(名前, 長さ, tame=3)` は溜めだけを 3 tick 伸ばす。足の場所を変えると、動く距離に応じて足が自動で浮く
- 吹き流しは模型の揺れ骨 `nagare_{0..2}_{0..10}`。手・地面・背中・画面のどこでも揺れる
- 手を離れる術: `HiryuusouFx.leave(実体, 何tick後から, 何tick後まで)` の間は手の槍を描かない。宙の槍は `HiryuusouFx.spear(d, new FxModel("item/hiryuusou"), 場所, 穂先の向き, 大きさ, 灼け)`。大きさ 0.9375 で手に持った時と同じ
- 槍の場所は `HiryuusouFx.spot(実体, "tip" | "kubi" | "ishi")`（穂先・首・石突）

## 緋と金の画材 `client/jutsu/hiden/hiryuu`
| | |
|---|---|
| `HiryuusouFx.HI` | 龍の色階段。濃淡が色を選ぶ（0.05 墨 / 0.12〜0.40 緋 / 0.50〜0.76 金 / 0.84〜 白金）。龍の模型と皮の専用 |
| `HiryuusouFx.HONO` `KIN` | 炎（緋 → 橙 → 白金）と金の色階段。炎の帯・火の粉に |
| `HiryuusouFx.hi(tick)` `kin(tick)` | 緋の太い筆跡と、金の細い筆跡 |
| `HirinFx.ring(c, 場所, 半径, tick, 高さ, 遅れ)` | 地形に沿って外へ走る炎の輪 |
| `HirinFx.spin(c, tick, 太さ)` | 頭上で回る槍の筆の輪 |
| `HirinFx.smolder(c, 場所, 半径, 遅れ, tick)` | 焼け跡の縁で低く燃え続ける輪 |
| `new RyuuFx(長さ, 太さ)` | 緋の龍。`.body` は `FxSerpent`、`.head` は頭の模型（clip `hiryuu/oyogu` `hiryuu/tama`＝28.4 tick 目に放つ）。`.heat(0.6, 0.3)` で逆光の影、`1.4` で灼ける |

## 奥義の場面 `TenshouFx`
時刻は `HiryuuTenshou` の定数ひとつを、サーバー・絵・カットが読む。寸法は `Ba`（術者から見た右・上・前）で書き、屋根の下では全部が一緒に縮む。
途中で 1.5 ブロック以上歩くと、舞がほどけて槍が手に戻る（龍と爆発は続く）。

空は三枚（`HI_SORA` 夕空 → `TEN` 龍の後ろの白金の天 → `KUREN` 珠を練る深い紅）を順に重ね、光の点を龍の真後ろへ動かして逆光にする。
爆発の余韻は `Bakuen.saku(…, false)`（煙の柱なし）＋ 左右へ千切れる筋 `tears` ＋ 低い炎の輪 ＋ 降る鱗の火の粉。

## 登龍門
緋龍槍を手に、落ちる水の中を足を着かずに 16 ブロック登ると `Hiden.teach`（`jutsu/hiden/hiryuu/Touryuumon`）。

## 作り直し
- 龍: `python3 tools/nk/content/fx_hiryuu.py`（下見 `--view 出力先 [--quick]`） / 槍: `python3 tools/items/build.py model hiryuusou` と `python3 tools/items/hiden_models.py`（背に負う模型）
- 動き: `python3 tools/nk/build_clips.py hiryuu`（下見 `tools/dev/pose_preview.py 出力.png hiryuu_1:0,5,9`）
