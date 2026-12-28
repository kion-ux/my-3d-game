# 人型の敵（黒縄衆・鬼哭党）

実体は `entity/Shinobi` の1クラス。職能の違いは `data/ninkai/ninkai/npc/<id>.json` だけで決まる。強さ・型・術はこの JSON を直に直す。落とし物・名前・卵の絵は `tools/data/npc.py`。

## 野営・砦に立たせる
設計図の目印: `c.npc(x, y, z, "camp_grunt", faction="kikoku", level="8", post="fire")`

| 役 | 黒縄衆 | 鬼哭党 |
|---|---|---|
| `camp_grunt` | 下っ端 | 野盗 |
| `camp_caster` | 術者 | 弓手 |
| `camp_scout` | 影走り | 弓手 |
| `camp_brute` | 剛力 | 金棒 |
| `camp_captain` | 組頭 | 大将 |

- 役の代わりに `kokujou_kage` のような名をそのまま書いてもよい。`faction` を省くと、集落か建物の名に `kikoku` を含むかで決まる。
- `post`: `fire` 火を囲む（火にあたる・串を焼く・話す・刃を研ぐ。隣と違うことを選び、火から3ブロックの輪に散って座る。**火の半径4は平らに空けておく**）・`watch` 見張り（火と反対の外を向き、左右5ブロックを行き来する。あくびの間は目がおろそかになる）・`patrol` 見回り・`sleep` 夜は眠る。省くと時刻で気まぐれに替わる。
- 火は 12 ブロック以内の焚き火（`#minecraft:campfires`）を自分で探して座る。席は火から 2.3 と 4.2。まわりに 1 マス空けておく。
- 高台・屋根・塀・枝が相手より 2〜6 高く、13 ブロック以内にあれば、影走りと弓手が跳び上がって上から攻める。野営には足場を置くと戦いが立体になる。

## コードから
- `EntityInit.byName("kokujou_shitappa")` 種類。`finalizeSpawn` の後で `setShinobiLevel(n)`、`station(場所, post)`、`follow(頭)`。
- 気づき方: 視野（左右およそ70度、明るさとしゃがみで距離が縮む）に入った相手には、その場で `FIGHT`。後ろの足音だけは `notice` がたまり、0.3 で振り向いて確かめに来る。斬られた者は `provoked()` の間、にらみ合わずに打ち返す。仲間へは 1〜8 tick で伝わる。
- `alarm(相手, 仲間へ伝えるか)` 気づかせる。`lose()` 見失わせる。`mood()` `posture()` `notice()` `seed()` は両サイドで読める。
- 体の動きを足す時は `entity/ai/Act` を継いで `act(…)` に渡す（跳躍の計算は `Steps`）。見せ技は `Signatures`、攻めの拍は `entity/Patterns`。
- 囲みの決まり（斬り込む人数・投げと術の間）は `Ring`。設定は `ninkai/npc-common.toml`。

## 確かめ方
```
call dev.kiso.ninkai.dev.entity.NpcDebug#yard                               # 屋根と塀のある試し場
call dev.kiso.ninkai.dev.entity.NpcDebug#spawn kokujou_kage 12 0 20 [me|away] [post]
call dev.kiso.ninkai.dev.entity.NpcDebug#alarm | #act sig|drop|throw|perch|smoke|whistle | #patrol
call dev.kiso.ninkai.dev.entity.NpcDebug#log 20                              # 20tick ごとに様子と与えた傷・受けた傷を記録
```
