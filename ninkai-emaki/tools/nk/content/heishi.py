"""体の動きの見本に使う敵。得物を持つ並の兵で、髪・面の紐・袖鎧・草摺・帯・首巻きが遅れて揺れる。

    python3 tools/nk/content/heishi.py          # nk_models/sample/nobushi.json を書き出す
    python3 tools/nk/content/heishi.py out.png  # 見るだけ
"""
import os
import sys

if __name__ == '__main__':
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..')))

from nk.kit import Kit


def nobushi():
    """野武士: 乱れ髪を束ね、黒鉄の胴と大袖、破れた首巻き"""
    k = Kit('sample/nobushi', seed=11, max_size=512)
    k.body('male', 'hada').hair('ponytail', 'sumi', bangs='side').head('yuu', eye='shu').garb('nezu', trim='sumi').hakama('sumi')
    k.cuirass('tetsu', lace='enji', trim='shinchu').shoulders('tetsu', 'enji', 'shinchu', n=3, big=True)
    k.arm_guards('sumi', 'tetsu', 'enji').leggings('hotai').tabi('sumi').mask('cloth', 'sumi', accent='enji')
    k.scarf('enji', tails=2, seg=5, length=12, ragged_=True).belt('nezu', tails=2)
    return k


if __name__ == '__main__':
    k = nobushi()
    if len(sys.argv) > 1:
        from PIL import Image
        from nk.render import Cam, Mesh, render
        me = Mesh(k.finish(verbose=False))
        im = Image.new('RGB', (1200, 460))
        for i, y in enumerate((25, 90, 180, 330)):
            im.paste(render([(me, {})], Cam(y, 8, 62, (0, 16, 0), 34), (300, 460), 2), (i * 300, 0))
        im.save(sys.argv[1])
    else:
        k.save()
