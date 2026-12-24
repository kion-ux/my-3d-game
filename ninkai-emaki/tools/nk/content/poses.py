"""動きの土台になる立ち姿。人型の全クリップで使い回す（辞書を key() に渡して重ねる）。"""

# 半身の構え。左足前、右手は腰の忍具へ、左手は前で間合いを取る
STANCE = dict(hips=(0, -16, 0), hips_pos=(0, -1.35, .2), torso=(-4, -6, 0), chest=(-6, -9, 0), head=(9, 30, 0),
              arm_r=(-16, 0, 15), forearm_r=(52, 0, 0), hand_r=(0, 0, 0), arm_l=(30, 0, -13), forearm_l=(58, 0, 0), hand_l=(0, 0, 0),
              foot_r=(3.0, 0, 3.6, 0, 30), foot_l=(-2.6, 0, -3.4, 0, 4), knee_r=12, knee_l=8, arm_r_pos=(0, 0, 0), arm_l_pos=(0, 0, 0))
# まっすぐ立つ
STAND = dict(hips=(0, 0, 0), hips_pos=(0, 0, 0), torso=(0, 0, 0), chest=(0, 0, 0), head=(0, 0, 0), arm_r=(0, 0, 4), forearm_r=(8, 0, 0), arm_l=(0, 0, -4), forearm_l=(8, 0, 0),
             hand_r=(0, 0, 0), hand_l=(0, 0, 0), foot_r=(2.1, 0, 0, 0, 6), foot_l=(-2.1, 0, 0, 0, 6), knee_r=4, knee_l=4, arm_r_pos=(0, 0, 0), arm_l_pos=(0, 0, 0))
# 空中で脚を畳んだ形（脚は角度で書く）
AIR = dict(hips=(0, 0, 0), hips_pos=(0, 0, 0), torso=(-8, 0, 0), chest=(-6, 0, 0), head=(10, 0, 0), arm_r=(-20, 0, 30), forearm_r=(45, 0, 0), arm_l=(-20, 0, -30), forearm_l=(45, 0, 0),
           hand_r=(0, 0, 0), hand_l=(0, 0, 0), leg_r=(48, 0, 4), shin_r=(-85, 0, 0), leg_l=(18, 0, -4), shin_l=(-62, 0, 0), arm_r_pos=(0, 0, 0), arm_l_pos=(0, 0, 0))

# 一人称の手の定位置（手首, 肘, ひねり）。視点座標 px。*FP_R の形で view() のキーへ入れる
FP_R = ((5.6, -5.6, -11.5), (9.5, -12, -3.5), 40)
FP_L = ((-6.0, -5.2, -12.5), (-9.5, -12, -4), 40)
FP_OFF_R = ((9, -13, -7), (12, -20, -1), 40)      # 画面の外
FP_OFF_L = ((-9, -13, -7), (-12, -20, -1), 40)

# 戦いの構え（第2版。docs/MOTION.md 1-2）。膝を曲げ、拳は頬の高さ、半身。打撃の出だしと残心はこれへ流れ込む
# 顔は look（モデル座標）で書く。先に key(…, KAMAE) した後のクリップでは head ではなく look を使うこと
KAMAE = dict(hips=(-5, -26, 0), hips_pos=(0, -2.7, .4), torso=(-7, -5, 0), chest=(-9, -6, 0), look=(-1, 2, 0),
             arm_r=(50, 0, 13), forearm_r=(108, 0, 0), hand_r=(0, 0, 0), arm_l=(66, 0, -9), forearm_l=(88, 0, 0), hand_l=(0, 0, 0),
             foot_r=(3.2, 0, 4.6, 0, 42), foot_l=(-2.4, 0, -4.4, 0, 8), knee_r=10, knee_l=6, arm_r_pos=(0, 0, 0), arm_l_pos=(0, 0, 0))
# 刀: 八相。柄は右の頬、刃は天を指して少し後ろへ
KAMAE_KATANA = dict(KAMAE, hips=(-5, -30, 0), torso=(-6, -7, 0), chest=(-7, -10, 0), arm_r=(56, 0, 16), forearm_r=(98, 0, 0), hand_r=(-46, 0, 6), arm_l=(64, 0, 26), forearm_l=(62, 0, 0), foot_r=(3.4, 0, 5.2, 0, 46), foot_l=(-2.4, 0, -4.8, 0, 6))
# 短い刃: 右前。刃を頬の前へ突き出し、左手は顎の横で受ける
KAMAE_TANTOU = dict(KAMAE, hips=(-8, 24, 0), hips_pos=(0, -3.4, .2), torso=(-9, 5, 0), chest=(-10, 6, 0), look=(-1, -2, 0), arm_r=(70, 0, 8), forearm_r=(58, 0, 0), hand_r=(-88, 0, 0), arm_l=(46, 0, -15), forearm_l=(112, 0, 0),
                    foot_r=(2.6, 0, -4.8, 0, 8), foot_l=(-3.2, 0, 4.8, 0, 42), knee_r=6, knee_l=10)
# 大物: 右肩へ担ぎ、低く広く踏む
KAMAE_OOMONO = dict(KAMAE, hips=(-4, -20, 0), hips_pos=(0, -3.7, .6), torso=(-8, -6, 0), chest=(-8, -6, 2), arm_r=(66, 0, 12), forearm_r=(100, 0, 0), hand_r=(-10, 0, 0), arm_l=(70, 0, 30), forearm_l=(50, 0, 0),
                    foot_r=(4.6, 0, 4.4, 0, 44), foot_l=(-4.0, 0, -4.4, 0, 16), knee_r=14, knee_l=10)
