"""七忍夜叉。皆に共通の音（果たし状が燃える）"""
from dsp import *
from nksound import sound
from parts import *


@sound('yasha.hataki', ja='果たし状が燃える', en='The letter of challenge burns', vol=.9, dist=16)
def _(k):
    s = 2.2
    catch = bp(noise(.5, 7001, .4), 400, 3000) * env(.5, (0, 0), (.04, 1), (.16, .35), (.5, 0)) * .9
    fire = bp(noise(s, 7002, .6), 180, 1500) * wobble(s, 8, .55, 7003) * env(s, (0, 0), (.2, 1), (1.4, .8), (s, 0)) + grains(s, 46, 7004, 1500, 6200, (.0006, .006)) * env(s, (0, 0), (.2, .8), (1.6, .5), (s, 0)) * .5
    curl = paper(1.2, 7005, 150, 4600) * env(1.2, (0, 0), (.3, .7), (1.2, 0)) * .5
    return reverb(mix(s, (catch, 0, 1), (fire, .03, 1), (curl, .2, .8), (bell(587.3, 1.6, 7006, 1.2), .05, .10)), .9, .16)


@sound('yasha.hoshi', ja='北の空に、星がひとつ灯る', en='A star ignites in the northern sky', vol=1, dist=64)
def _(k):
    s = 4.6
    tone = mix(s, (bell(880, 4.2, 7010, 2.2), .10, .60), (bell(1318.5, 3.6, 7011, 1.6), .16, .34), (bell(1760, 3.0, 7012, 1.1), .24, .20))
    low = thump(1.6, 120, 58, .06, .5, 2) * .9
    air = bp(noise(s, 7013, .2), 2600, 8200) * env(s, (0, 0), (.10, .5), (.5, .12), (2.4, 0), (s, 0)) * .35
    return reverb(tone + mix(s, (low, .08, 1)) + air, 2.6, .36)
