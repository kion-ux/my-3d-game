# 商店 (`dev.kiso.ninkai.mise`)

商い `Trade`: `makimono`(巻物屋) `buki`(武器屋) `dougu`(道具屋) `yorozu`(よろず屋) `kusuri`(薬屋) `chaya`(茶屋) `gofuku`(装束屋) `gyoushou`(旅の行商人)。

## 店を置く
- 設計図の印: `c.npc(x, y, z, "shopkeeper", 向き, shop="buki")`。知らない `shop` はよろず屋、`kaji`→武器屋、`meshi`→茶屋。`yado` は商人にならない。
- 命令: `/ninkai mise street`(通りをまるごと) / `build <建物>` / `keeper <商い>` / `restock`。創造の卵は商いごとに1つ。
- 建物: `homura/{makimonoya,bukiya,douguya,yorozuya,kusuriya,yatai}`(役 `shop`)。茶屋と装束屋は前からある `homura/{chaya,gofukuya}`。

## 品を足す
`data/ninkai/mise/<商い>.json`。まだ無い品の行は黙って飛ばすので、先に書いておいてよい。値は文。
```json
{"goods": [{"item": "ninkai:kunai", "n": 8, "price": 32, "stock": 6, "shelf": "tool"}, {"scrolls": {"min": "e", "max": "c"}, "stock": 2}],
 "daily": [{"pick": 1, "rare": true, "chance": 0.5, "from": [ … ]}],
 "buys":  [{"item": "ninkai:youkai_no_akashi", "price": 35}, {"tag": "minecraft:wool", "price": 1}],
 "used": 0.25, "cash": 900, "rumour": 25, "services": ["togi", "naoshi"], "scroll_price": {"e": 30}}
```
- `goods` はいつも並ぶ品、`daily` は毎朝引き直す品(`w` で出やすさ、`rare` は「珍」の札)。`components` も書ける。
- `shelf` は棚の名。言葉は `mise.shelf.<名>`。巻物は書かなければ系統ごとの棚。
- `scrolls` は `NkJutsu.REGISTRY` を読む。術を足せば巻物屋に並ぶ(S級は並べない)。
- `buys` に無くても、店で売っている品は値の `used` 倍で引き取る。

## 銭
`Purse` が、銭の増えた時に財布の音を鳴らす。足し引きは今までどおり `NinjaLogic.addMon / spendMon`。

## 撮る
店の画面を開いてから `call dev.kiso.ninkai.client.mise.MiseClient#demo <語> <数>`(`tab pick buy more page haggle win miss rumour`)。
