# 墨染流の道具箱（大筆・墨・虎）

秘伝・墨染流の術と、墨の絵を使いたい時のための早見。

## 大筆の動き
- 型は `sumizome/fude`（`jutsu/hiden/sumi/FudeStyle`）。連撃 `fude_1/2/3`・走り込み `fude_dash`・見得 `fude_draw/fude_rest`。墨を 3（止めは 8）使い、墨があれば止めで目を塞ぐ
- 術の印は `fude_in`（大筆を一回し）。術の構えは `tools/nk/content/clips_fude.py` に足す（`fude_tora` が手本）。`"hit"` は**穂が届いた 1 tick 後**に置く（止めの絵が、届いた形で止まる）
- 一人称は `c.eye([...])`。筆は画面の縁を通し、真ん中の的を隠さない
- 流派の術（`Jutsu.props(...).style(HidenStyle.SUMIZOME)`）では、構えが明けるまで得物を持ったまま見せる
- 墨の量: `OofudeItem.ink(stack)` / 使う `OofudeItem.spend(caster, 量)` → 足りた割合 0..1

## 墨の画材 `client/jutsu/hiden/sumi/SumiInk`
| | |
|---|---|
| `KOI` `USU` `KAMI` | 濃墨・薄墨・紙の白の色階段。光らせない（glow・bloom は 0） |
| `brush(ramp, heat, side)` | 毛の筋が通った筆の面。帯・花弁・布に |
| `trail(wet, life)` | 大筆が空に残す筆跡（縁に紙の白が残り、夜でも沈まない） |
| `drops` `mist` `stain` `crown` `paw` | 飛沫・霧・地の染み・王冠・肉球の跡 |

穂先の場所は `OofudeFx.tip(entity)`、首は `OofudeFx.spot(entity, "kubi")`。一人称でも世界の位置が返る。

## 墨の虎
- 模型 `jutsu/sumi_tora`（紙の地＋縞）と `jutsu/sumi_tora_sen`（**線だけ**。骨と動きは同じ）。`FxModel#plain()` で描く
- 動き `sumi_tora/{matsu,tobidasu,run,leap,kamu}`。線だけの方では `play("sumi_tora/run")` と全部書く
- 描かれていく順: `suji0..3`（背すじ）→ `shima<0..6><a|b>_…`（縞）→ `o1..5`（尾）→ `paw_*`（爪）。骨を順に見せる
- `plain()` の `erode` は**黒い所から先に**欠ける。墨から先に見せたい時は、線だけの模型を先に出し、紙の地をあとから満たす
- 作り直し: `python3 tools/nk/content/fx_sumi.py`（下見 `--view 出力先 [--quick] [--sen]`）
