"""人型の敵の仮の姿。装いの部品(people*.py)で本当の姿ができるまで、動きを作るために使う。

    python3 tools/nk/content/kari.py [out.png]
"""
import os
import sys

if __name__ == '__main__':
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..')))

from nk.kit import Kit


def base(i, seed, build='male', skin='hada'):
    return Kit(f'npc/kari_{i}', seed=seed, max_size=512).body(build, skin)


def kokujou(i, seed, build='male', skin='hada', eye='shu', cloth='sumi', trim='nezu', scarf=None, turns=2, guards='kuro', hood=True):
    k = base(i, seed, build, skin).head('yuu', eye=eye).garb(cloth, trim=trim).pants(cloth)
    if hood:
        k.hood(cloth, trim=trim)
    k.arm_guards('sumi', guards, 'nezu').leggings('hotai' if build != 'burly' else 'sumi').tabi('sumi').belt('kuro', tails=1).rope_wrap('kuro', turns=turns, tails=1).pouch(1)
    if scarf:
        k.scarf(scarf, tails=2, seg=5, length=12, ragged_=True)
    return k


def people():
    yield kokujou('kokujou_shitappa', 21)
    yield kokujou('kokujou_jutsushi', 22, 'slim', trim='doou', eye='kohaku', turns=3)
    yield kokujou('kokujou_kage', 23, 'slim', cloth='kuro', trim='fuji', eye='fuji', scarf='fuji')
    yield kokujou('kokujou_gouriki', 24, 'burly', 'hada_koi', turns=3, guards='tetsu')
    k = kokujou('kokujou_kumigashira', 25, hood=False, trim='enji', scarf='enji', guards='tetsu', turns=3).hair('topknot', 'sumi').mask('cloth', 'sumi', accent='enji').cuirass('tetsu', lace='enji', trim='shinchu')
    yield k
    k = base('kikoku_yatou', 26, 'male', 'hada_koi').hair('wild', 'sumi').head('yuu', eye='kuri').garb('kuri', trim='kawa', ragged_hem=True).pants('nezu').belt('enji', tails=2).arm_guards('kawa', 'kawa', 'wara').leggings('hotai').tabi('kawa')
    yield k.mask('cloth', 'enji', accent='kuri')
    k = base('kikoku_kanabou', 27, 'burly', 'hada_koi').hair('bald').head('yuu', eye='kohaku').garb('enji', trim='kuro').hakama('sumi').belt('shu', tails=2).cuirass('tetsu', lace='shu', trim='shinchu').arm_guards('enji', 'tetsu', 'shu').leggings('sumi').tabi('kuro')
    yield k.shoulders('tetsu', 'enji', 'shinchu', n=3, big=True)
    k = base('kikoku_yumi', 28, 'slim').hair('ponytail', 'kuri').head('yuu', eye='koke').garb('koke', trim='kawa').pants('kuri').belt('kawa', tails=1).arm_guards('kawa', 'kawa', 'enji').leggings('hotai').tabi('kawa')
    yield k.straw_hat()
    k = base('kikoku_taishou', 29, 'burly', 'hada_koi').hair('wild', 'kuro').head('yuu', eye='shu').garb('enji', trim='kin').hakama('kuro').belt('kin', tails=2).cuirass('tetsu', lace='shu', trim='kin').arm_guards('enji', 'tetsu', 'kin').leggings('sumi').tabi('kuro')
    yield k.shoulders('tetsu', 'shu', 'kin', n=4, big=True).mask('oni', 'enji')


if __name__ == '__main__':
    ks = list(people())
    if len(sys.argv) > 1:
        from PIL import Image
        from nk.render import Cam, Mesh, render
        im = Image.new('RGB', (len(ks) * 200, 400))
        for i, k in enumerate(ks):
            im.paste(render([(Mesh(k.finish(verbose=False)), {})], Cam(28, 8, 62, (0, 16, 0), 34), (200, 400), 2), (i * 200, 0))
        im.save(sys.argv[1])
    for k in ks:
        k.save()
