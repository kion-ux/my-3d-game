# 布の物理（client/cloth）

外套・首巻の端・帯・鉢巻の尾を、体の骨に留めて揺らす。人型なら誰にでも（プレイヤー・里の人・敵・防具立て）着せられる。
点の格子（列2〜5 × 段3〜14）を 1/120 秒ごとに解き、体の箱11個と地面に当て、描く時になめらかにして厚みと裏地を付ける。
止まれば眠り、遠ければ粗くなる（14 / 34 ブロックで切り替え、72 で描かない）。

## 一枚足す

```java
// 帯の端: 腰の右から、幅 2.4px・丈 16px
static final ClothOutfit SASH = ClothOutfit.plain("sash", "nk/wear/sash",
    ClothSheet.strip("hips", 3F, 0F, 2.6F, 2.4F, 16F).uv(0F, 0F, 1F, 1F, 0F, 0F, 1F, 1F));

Cloths.provide((e, out) -> { if (wearsSash(e)) out.accept(SASH); });   // クライアントの初期化で一度だけ
```

- 骨の名前は `Rig.NAMES`（chest / head / hips …）。座標は骨の支点からの px（+X=本人の右、+Y=上、+Z=背）。
- 画像は `assets/ninkai/textures/…png`。1px あたり3画素。**透明にした所がそのまま破れになり**、縁に厚みが立つ。
- 出来合いは `client/cloth/Nuno`。墨の首巻の垂れ二本がこの使い方の見本（画像は `tools/items/nuno.py`）。
- ほかの布の上に重ねる物は `.over(px)` で体から浮かせる（外套 1.1、首巻 1.9）。
- 鉢巻の尾: `strip("head", ±0.8F, 5F, 4.2F, 1.4F, 11F)` を2枚、`phase` を変えて。首巻の端: `strip("chest", 2F, 5.5F, 2.6F, 3F, 20F)`。

## 裁ち方（ClothSheet）

| 呼び方 | 意味 |
|---|---|
| `of(骨, 留める点[][], 段, 丈)` | 肩に何点かで留める一枚布 |
| `strip(骨, x, y, z, 幅, 丈)` | 一本の帯。段の数は丈から決まる |
| `lengths(…)` | 列ごとの丈 |
| `flare(裾幅, 落ち着く幅, 広がり方, 襞の数)` | 裾へ広がる布。本当の幅より縮んだぶんが襞になる。型紙（画像）も扇形に描く |
| `uv(表4つ, 裏4つ)` | 画像の中の範囲 |
| `thick(厚み, 裾の厚み)` `weight(軽さ)` `phase(癖)` `fine(横の細かさ)` | 質感と動き。`weight` は小さいほど重い |

## 動きに手を入れる

- `ClothOutfit(…, Look, Shaper, …)` の `Look` で、画像・縁の光（`ClothArt.glow(明るさの画像, 系統)`）・脈を毎こま変えられる。
- `Shaper` は毎こま呼ばれる。`ClothGrid.goal`（なりたい形）と `pull`（強さ 0..1）を書くと、物理を残したまま形へ寄る。翼に開く外套がこの使い方（`client/item/gaitou/GaitouCloth`）。
- 動きの大きい時に布を大きく見せるには、`Shaper` の中で `len` `wide` `hang` に倍率を掛ける（外套は走りで 1.34、瞬身と急降下で 1.90 近く、翼で 1.50）。どれも毎こま元の値から始まる。
- 長く流した布の波をゆったり見せるには `tempo` を下げる（1 が元の速さ。外套は速い時 0.58）。途中で変えても波は跳ばない。
- `ClothState.speed()` `busy()` は音や筋のきっかけに。`mem` は使う側の覚え書き。
- 一人称の画面の中だけの布は `ViewCloth`（`client/item/gaitou/ViewWing`）。

## 重さの目安

外套1人分（格子2枚 4×7）の計算は `Cloths` の `render` から描く時に1こま1回だけ。60fps なら1こまに2歩。40 ブロックより遠い人は3歩まで。
