"""美術ツール: 32px テクスチャの描画、ブロックのモデル/状態 JSON の生成、町並みの下見描画。

    color   色（nk.paint の階調を共有）        tex     継ぎ目の出ない画布
    mat     木・漆喰・石・瓦・紙・畳…の素材      wagara  和柄
    model   モデル JSON の組み立て（箱 / 自由な面） pack    リソースの読み込みと焼き込み
    scene   ブロックの並びを実機と同じ見た目で描く  gen     blockstate / loot / recipe / tag / lang の書き出し

使い方は各ファイルの先頭と docs/api/blocks.md。
"""
