"""体術だけの動き。型「剛」（clips_gou）の作り方を借り、技の中でしか出ない手を足す。"""
from .clips_gou import AIRLAG, FLOAT, fp, swing


def tai_kuu_hiza():
    """昇竜脚の空中三打目。相手の頭を引き寄せるように両手を下ろし、右膝を真上へ突き上げる。終わりは脚を天へ上げるかかと落とし(tai_drop)へ流れる。"""
    W = {**FLOAT, **dict(hips=(-30, -26, 0), hips_pos=(0, -1.0, 1.0), torso=(-18, -8, 0), chest=(-16, -10, 0), look=(4, 0, 0), aim_r=(-.05, .70, -.80), aim_l=(.05, .66, -.86), forearm_r=(26, 0, 0), forearm_l=(26, 0, 0), elbow_r=(20,), elbow_l=(20,),
                         leg_r=(-52, 0, 6), shin_r=(-74, 0, 0), leg_l=(26, 0, -6), shin_l=(-54, 0, 0))}
    H = {**FLOAT, **dict(hips=(20, 22, 0), hips_pos=(0, 4.2, -2.6), torso=(6, 8, 0), chest=(-10, 10, 0), look=(-6, 0, 0), aim_r=(.30, -.92, .30), aim_l=(-.30, -.92, .26), forearm_r=(34, 0, 0), forearm_l=(34, 0, 0), elbow_r=(10,), elbow_l=(10,),
                         leg_r=(132, 0, 2), shin_r=(-136, 0, 0), ankle_r=(-40, 0, 0), leg_l=(-26, 0, -4), shin_l=(-16, 0, 0), ankle_l=(-46, 0, 0))}
    c = swing('tai_kuu_hiza', W, H, limb='leg_r', E=FLOAT, S={**FLOAT, 'hips': (-10, 6, 0), 'torso': (-8, 0, 0)}, air=True, lag=AIRLAG, L=16, hold=2.6, osc=.6)
    return fp(c, 6, c.length, r=('kagi_w', 'chuudan', 'hiraki'), l=('kagi_w', 'chuudan', 'hiraki'), cam=(3.6, 0, -1.4), sink=-1.6)


def clips():
    out = {}
    for f in (tai_kuu_hiza,):
        c = f()
        c.ev([3.2, 'sound:taijutsu.cloth'])
        out[c.path] = c
    return out
