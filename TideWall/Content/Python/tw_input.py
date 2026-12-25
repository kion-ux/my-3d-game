"""Enhanced Input のアセット。OpenXR はセッション開始時に登録済みのコンテキストの操作だけを読むので、使う全キーをここに入れる"""
import unreal

import tw_common as tw

KINDS = unreal.InputActionValueType
# 名前と並びは Source/TideWall/Player/TWInput.cpp の TWInput_Rows と同じ (tw_check が照合する)
ROWS = (
    ("IA_L_Trigger", "OculusTouch_Left_Trigger_Axis", KINDS.AXIS1D), ("IA_L_Grip", "OculusTouch_Left_Grip_Axis", KINDS.AXIS1D),
    ("IA_L_Stick", "OculusTouch_Left_Thumbstick_2D", KINDS.AXIS2D), ("IA_L_X", "OculusTouch_Left_X_Click", KINDS.BOOLEAN),
    ("IA_L_Y", "OculusTouch_Left_Y_Click", KINDS.BOOLEAN), ("IA_L_StickClick", "OculusTouch_Left_Thumbstick_Click", KINDS.BOOLEAN),
    ("IA_L_Menu", "OculusTouch_Left_Menu_Click", KINDS.BOOLEAN),
    ("IA_R_Trigger", "OculusTouch_Right_Trigger_Axis", KINDS.AXIS1D), ("IA_R_Grip", "OculusTouch_Right_Grip_Axis", KINDS.AXIS1D),
    ("IA_R_Stick", "OculusTouch_Right_Thumbstick_2D", KINDS.AXIS2D), ("IA_R_A", "OculusTouch_Right_A_Click", KINDS.BOOLEAN),
    ("IA_R_B", "OculusTouch_Right_B_Click", KINDS.BOOLEAN), ("IA_R_StickClick", "OculusTouch_Right_Thumbstick_Click", KINDS.BOOLEAN),
    ("IA_L_XTouch", "OculusTouch_Left_X_Touch", KINDS.BOOLEAN), ("IA_L_YTouch", "OculusTouch_Left_Y_Touch", KINDS.BOOLEAN),
    ("IA_L_TriggerTouch", "OculusTouch_Left_Trigger_Touch", KINDS.BOOLEAN), ("IA_L_StickTouch", "OculusTouch_Left_Thumbstick_Touch", KINDS.BOOLEAN),
    ("IA_R_ATouch", "OculusTouch_Right_A_Touch", KINDS.BOOLEAN), ("IA_R_BTouch", "OculusTouch_Right_B_Touch", KINDS.BOOLEAN),
    ("IA_R_TriggerTouch", "OculusTouch_Right_Trigger_Touch", KINDS.BOOLEAN),
    ("IA_R_StickTouch", "OculusTouch_Right_Thumbstick_Touch", KINDS.BOOLEAN),
)


def build():
    context = tw.make("IMC_TideWall", tw.INPUT, unreal.InputMappingContext, unreal.InputMappingContext_Factory())
    context.unmap_all()
    for name, key_name, kind in ROWS:
        action = tw.make(name, tw.INPUT, unreal.InputAction, unreal.InputAction_Factory())
        # 説明が重なると OpenXR の登録が失敗するので、必ず名前と同じにする
        tw.props(action, value_type=kind, trigger_when_paused=True, action_description=unreal.Text(name))
        tw.save(action)
        key = unreal.Key()
        tw.sp(key, key_name, "key_name")
        context.map_key(action, key)
        tw.report().count("input actions")
    tw.save(context)
