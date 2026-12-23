# 当たり・弾・領域・地形（サーバー側）

細かい引数は `python3 tools/dev/api.py Hit JutsuProjectile JutsuZone Terrain …` で一覧できる。手本は `jutsu/pack/` の4術。

## どれを使うか

| やりたいこと | 使うもの | 手本 |
|---|---|---|
| 目の前・指定地点に一瞬だけ当てる | `for (t : ctx.enemies(at, r)) Hit.of(ctx)….apply(t)` / `ctx.enemiesInCone` | `Iwayari` |
| 飛んで行って着弾する | `JutsuProjectile` | `GurenOhdama` |
| その場に居続ける・進む範囲（旋風・結界・霧・水牢） | `JutsuZone` | `Senpuujin` |
| 地面を這って押し寄せる（津波・砂波・霜走り・地割れ） | `JutsuWave` | — |
| 長い体が泳ぐ（炎龍・水龍・蛇・百足） | `JutsuSerpent` | — |
| 手や口から伸び続ける（熱線・放水・息） | `JutsuBeam`（CHANNEL の術で） | — |
| 置いておく仕掛け・標（起爆札・飛雷の印） | `JutsuAnchor` | — |
| 時間差・連発 | `ctx.later(t, …)` `ctx.every(n, 間隔, i -> …)` | 全部 |

どの実体も**見た目を持たない**。`make(ctx, "系統/術/部品")` の名前で、クライアントの `FxRegistry.bind` が描く（→ `fx.md`）。

### 水浸し `Flood`（水遁 → 雷遁・氷遁の連携）

水遁の大技は `Flood.soak(ctx, 中心, 半径, 深さ, tick)` で水浸しを残す（水のブロックは置かない。中の者は濡れる。見た目は `suiton/flood`）。
雷遁は当たった点で `Flood.conduct(ctx, 点, 2, 10)` を呼び、返ってきた相手にも `share` を割って当てる。水浸しの範囲を光らせる時は `Flood.connected(level, 点, 2)` の位置と半径を使う。

## 必ず守ること

1. **ダメージは必ず `Hit` を通す。** `hurt()` を直接呼ばない。相性・連携・受け・ひるみ・ヒットストップ・ボスの上限がすべてここで決まる。
2. **威力は等級の基準の割合で書く**: `Hit.of(ctx).share(1F)`。多段は合計が 1〜1.3 になるよう割る（範囲が広い・当てやすいほど低く）。
3. **地形は必ず `Terrain.by(ctx)` を通す。** 直接 `setBlock` しない（保護区・設定・自動で戻る仕組みが効かなくなる）。
4. 多段の範囲は `every(ticks)` を付ける。1体に1回だけなら `every(0)`（既定）か `HashSet<Integer>`（`ctx.data` に置く）。
5. 位置は `ctx.ground(...)` で地面に合わせる。`null`（地面が無い）を必ず扱う。
6. 見た目の瞬間と当たりの瞬間を **2tick以内** にそろえる。予兆のある大技は `delay` で「見えてから当たる」。
7. 術者が動いても向きが変わっては困るものは、最初に `forward()` や位置を取って持っておく。

## 手触りの決まり

| 強さ | ノックバック | 打ち上げ | ヒットストップ | 画面の揺れ |
|---|---|---|---|---|
| 軽い連発（E・D） | 0.2–0.4 | 0–0.15 | 省略（1tick） | なし |
| 普通（C） | 0.6–0.9 | 0.2–0.45 | 2 | 小 |
| 大技（B・A） | 1.2–1.8 | 0.5–0.8 | `heavy()` 4 | 中 |
| 奥義（S） | 2 以上、または叩き伏せる `push(0,-1,0)` | 0.8–1.1 | 5–6 | 大＋一瞬の色かぶせ |

- 吸い込んでから吹き飛ばす、凍らせてから砕く、のように**2段**にすると術の性格が出る。
- 相手が見えなくなるほど飛ばさない。追撃（左クリック）へつなげられる距離に残す。

## よく使う形

```java
// 弾
JutsuProjectile.make(ctx, "suiton/suidan/ball").speed(1.4F).radius(0.5F).life(50)
    .onHitEntity((p, t) -> p.hit().share(0.8F).knockback(0.8).apply(t))
    .onImpact(p -> { ctx.fx("splash", p.position()).scale(1.2F).send(); ctx.soundAt(p.position(), "suiton.splash", 1F, 1F); })
    .shoot();

// 居座る範囲。0.5秒ごとに当てる
JutsuZone.make(ctx, "hyoton/fubuki/storm").cylinder(5, 4).grow(0.2F, 8).life(100).fade(14).every(10)
    .onHit((z, t) -> z.hit().share(0.12F).chill(1).silent().apply(t)).place(ctx.aimGround(16));

// 地形: すり鉢の穴を焼けた面で。破片を飛ばし、残り火をまく。すべて元に戻る
Terrain.by(ctx).lining(Terrain.Palette.SCORCHED).debris(24, 0.7F).crater(at, 4, 2);
Terrain.by(ctx).ignite(at, 5, 0.25F);
```

味方を助ける術は `ctx.allies(at, r)` と `Allies.canHelp`。敵味方の区別は自分で書かない。
