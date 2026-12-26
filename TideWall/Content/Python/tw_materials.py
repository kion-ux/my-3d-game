"""マテリアルの構築。計算の大半は 1 つの Custom ノードに書き、配線の数を減らして版の違いに強くする"""
import hashlib
import math
import os
import re

import unreal

import tw_common as tw
import tw_merge
import tw_textures

MEL = tw.MEL
BLEND, MODEL, SAMPLER, OUT, PROP = (unreal.BlendMode, unreal.MaterialShadingModel, unreal.MaterialSamplerType,
                                    unreal.CustomMaterialOutputType, unreal.MaterialProperty)
WIDTH = {1: OUT.CMOT_FLOAT1, 2: OUT.CMOT_FLOAT2, 3: OUT.CMOT_FLOAT3, 4: OUT.CMOT_FLOAT4}
KIND = {"BC": SAMPLER.SAMPLERTYPE_COLOR, "N": SAMPLER.SAMPLERTYPE_NORMAL, "ORM": SAMPLER.SAMPLERTYPE_MASKS,
        "DATA": SAMPLER.SAMPLERTYPE_LINEAR_COLOR}
NEAR_SHADOW = 3500.0           # cm。これより手前の影は実時間の CSM、奥は T_SunDepth。tw_level の太陽と必ず同じ値にする
SHADOW_FADE = 0.10             # CSM が消えていく区間の割合。街の影はその手前で出し切る (両方が半端だと日かげに光の輪が出る)
# Quest は LDR で露出も階調も掛からず、材質の色 x (太陽 / π + 天空光) がそのまま画面に出る。Blender の見本と明るさの分布が合う値
SUN_POWER, SUN_COLOR = 6.0, (255, 230, 198)
SKY_POWER = 1.6                # 天空光の強さ (照り返しの分を含む)。遠くの日かげの明るさ (SkyUp など) もここから決まる
GROUND_GLOW = 0.22             # 地平線より下から来る光 (地平線の色に対する割合)

# ---------------------------------------------------------------- HLSL
# Vis = 日なた 1 / 日かげ 0。太陽から見た街の深さと比べる (2x2 補間)。
# 近くでは CSM が受け持つので、CSM に入らない「10 m より太陽側にある物」の影だけを足す。10 m 先の影の縁は実物でも 9 cm ぼけるので粗さは見えない
SUN_VIS = """
float Vis = 1.0;
{
	float Far = saturate((distance(WP, Cam) - 0.65 * NearShadow) / max(0.25 * NearShadow, 1.0));
	float3 P = WP + VN * SunRange.z - SunOrigin.xyz;
	float2 Q = float2(dot(P, SunRight.xyz), -dot(P, SunUp.xyz)) / (2.0 * SunExtent.xy) + 0.5;
	if (all(abs(Q - 0.5) < 0.499))
	{
		// 深さの範囲より奥 (外輪・海) は頭打ちにする。何も無い所の値 1 を超えると、ずっと日かげになる
		float Z = min((dot(P, SunAxis.xyz) - SunRange.x - SunRange.w) / (SunRange.y - SunRange.x), 0.9999);
		float2 T = Q * SunExtent.zw - 0.5;
		float2 F = T - floor(T);
		int3 I = int3(int2(floor(T)), 0);
		float2 K = float2(65280.0, 255.0) / 65535.0;
		float4 D = float4(dot(SunTex.Load(I).rg, K), dot(SunTex.Load(I + int3(1, 0, 0)).rg, K),
			dot(SunTex.Load(I + int3(0, 1, 0)).rg, K), dot(SunTex.Load(I + int3(1, 1, 0)).rg, K));
		float4 S = min(step(Z.xxxx - 1000.0 / (SunRange.y - SunRange.x), D), lerp(1.0, step(Z.xxxx, D), Far));
		Vis = lerp(lerp(S.x, S.y, F.x), lerp(S.z, S.w, F.x), F.y);
	}
}
"""
NO_SUN = "\nfloat Vis = 1.0;\n"

# 日かげでは色と反射率を 0 にして、直射も照り返しも消し、天空光の拡散と映り込みを発光として足し戻す。
# これで CSM の日かげ (エンジンの天空光) と明るさがそろい、歩いても境目の輪が見えない
LIT_TAIL = """
Rough = saturate(Rg);
Metal = Mt;
Spec = Sp * Vis;
Occ = Ao;
float3 F0 = lerp(float3(0.08, 0.08, 0.08) * Sp, C, Mt);
float NoE = dot(VN, Eye);
float3 R = 2.0 * NoE * VN - Eye;
float3 SkyN = lerp(SkySide.rgb, VN.z >= 0.0 ? SkyUp.rgb : SkyDown.rgb, abs(VN.z));
float3 SkyR = lerp(SkySide.rgb, R.z >= 0.0 ? SkyUp.rgb : SkyDown.rgb, abs(R.z));
float3 Clear = lerp(SkyTop.rgb, SkyLine.rgb, exp2(-6.0 * max(R.z - 0.17, 0.0)));
SkyR = lerp(lerp(SkyDown.rgb * 0.67, Clear, saturate(R.z * 5.0 + 0.5)), SkyR, Rough);
float4 Fit = Rough * float4(-1.0, -0.0275, -0.572, 0.022) + float4(1.0, 0.0425, 1.04, -0.04);
float Bend = min(Fit.x * Fit.x, exp2(-9.28 * saturate(NoE))) * Fit.x + Fit.y;
float3 Gloss = F0 * (Fit.z - 1.04 * Bend) + saturate(50.0 * F0.g) * (Fit.w + 1.04 * Bend);
Emis = E + (C * (1.0 - Mt) * SkyN + SkyR * Gloss) * Ao * (1.0 - Vis);
return C * Vis;
"""
FLASH = "E += Flash * (C * 2.0 + 0.35) * float3(1.0, 0.72, 0.42);\n"

WORLD = """
float3 C = BC * lerp(float3(1.0, 1.0, 1.0), Tint, TintAmount) * lerp(0.90, 1.10, VA);
float Rg = ORM.g + RoughAdd;
float Mt = ORM.b;
float Sp = 0.5;
float Ao = lerp(0.15, 1.0, ORM.r * VC.r);
float3 E = float3(0.0, 0.0, 0.0);
float Grain = 0.5;
if (UseMacro > 0.5)
{
	Grain = NoiseA.r * 0.55 + NoiseB.r * 0.45;
	C *= lerp(0.82, 1.12, Grain);
	Rg += (Grain - 0.5) * 0.12;
}
float Grime = saturate(VC.g * GrimeAmount * (0.55 + 0.9 * Grain));
C *= lerp(1.0, 0.45, Grime);
Rg = lerp(Rg, max(Rg, 0.88), Grime * 0.6);
if (UseMoss > 0.5)
{
	float Low = saturate(VN.z * 1.5 + 0.45);
	float M = saturate((VC.b * MossAmount * 1.7 - 0.55 + (Grain - 0.5) * 1.1 + (Moss.g - 0.18) * 1.2) * 2.5) * Low * step(0.02, VC.b);
	C = lerp(C, Moss, M);
	Rg = lerp(Rg, 0.92, M);
	Mt *= 1.0 - M;
	Ao = lerp(Ao, VC.r, M * 0.5);
}
if (UseWet > 0.5)
{
	float Pool = smoothstep(0.70, 0.92, VN.z) * smoothstep(0.62, 0.38, ORM.r * 0.45 + Grain * 0.55);
	float W = saturate(Pool * Wetness * 2.2 + VC.b * 0.35 * Wetness) * (1.0 - Mt);
	C *= lerp(1.0, 0.70, W);
	Rg = lerp(Rg, 0.12, W);
}
""" + FLASH

# 街のまとめ描き。Slot = (段 + 64 x 種類, 汚れ, 苔, 光), Tone = (色, 濡れ)。計算は WORLD / GLASS / EMISSIVE と同じ
CITY = """
float Kind = floor((Slot.x + 0.5) / 64.0);
float3 Tint = Tone.rgb;
float TintAmount = 1.0;
float GrimeAmount = Slot.y;
float MossAmount = Slot.z;
float RoughAdd = 0.0;
float UseMacro = 1.0;
float UseMoss = step(0.01, Slot.z);
float UseWet = Tone.a;
""" + WORLD + """
if (Kind > 0.5)
{
	C = BC;
	Rg = ORM.g * 0.5 + 0.04;
	Mt = 0.0;
	Sp = 0.6;
	Ao = ORM.r;
	E += BC * Tone.rgb * ORM.b * Slot.w;
}
if (Kind > 1.5)
{
	float3 Lamp = Tone.rgb * Slot.w * Intensity * (1.0 + 0.042 * sin(T * 5.0));
	float Top = max(Lamp.r, max(Lamp.g, Lamp.b));
	Lamp *= min(1.0, (1.5 + 0.15 * max(Top - 1.5, 0.0)) / max(Top, 0.001));
	E += Lamp * lerp(0.65, 1.0, saturate(dot(VN, Eye))) - BC * Tone.rgb * ORM.b * Slot.w;
	C = float3(0.0, 0.0, 0.0);
	Rg = 1.0;
	Sp = 0.0;
}
"""
CITY_UV = """
float Id = floor(Slot.x + 0.5);
float Kind = floor(Id / 64.0);
float2 Q = UV - Eye.xy / max(Eye.z, 0.3) * 0.03 * Deep * step(0.5, Kind);
return float3(Q, Id - 64.0 * Kind);
"""
CITY_LIGHT = 2.5               # Tools/Textures/gen_city_layers.py の LIGHT と同じ値
CITY_LIT_TONE = (1.739, 1.336, 0.469)      # 同じスクリプトが求めた、灯りの色と BC の比

HERO = """
float3 C = BC * WearTint;
float Rg = ORM.g;
float Mt = ORM.b;
float Sp = 0.5;
float Ao = ORM.r;
float3 E = float3(0.0, 0.0, 0.0);
""" + FLASH

GLASS = """
float3 C = BC;
float Rg = ORM.g * 0.5 + 0.04;
float Mt = 0.0;
float Sp = 0.6;
float Ao = ORM.r;
float3 E = Glow * GlowAmount;
"""

# 天空光の映り込みは建物を知らず、谷底の水路が真っ白になる。エンジンの反射は切り、低い向きは街並み、高い向きは空を自分で映す。
# 水面はどれも水平なので、接空間の波をそのまま世界の向きとして使う。海 (高さ 86 m) だけは空が開けている
WATER = """
float3 Wave = normalize(float3(Ripple.xy, max(Ripple.z, 0.2)));
float NV = dot(Wave, Eye);
float Fr = 0.02 + 0.98 * pow(1.0 - saturate(NV), 5.0);
float High = abs(2.0 * NV * Wave.z - Eye.z);
float Open = max(smoothstep(0.30, 0.65, High), step(5000.0, WP.z));
float Foam = saturate(VC.b * 1.35 - 0.55 + FoamA * 0.7) * FoamAmount * step(0.05, VC.b);
float3 C = lerp(Deep, FoamRgb, Foam);
float Rg = 0.55;
float Mt = 0.0;
float Sp = 0.0;
float Ao = 1.0;
float3 E = lerp(SkySide.rgb * 0.2, lerp(SkyTop.rgb, SkyLine.rgb, exp2(-6.0 * max(High - 0.17, 0.0))), Open) * Fr * (1.0 - Foam);
"""

IVY = """
float3 C = BC * lerp(0.80, 1.12, VA);
float Rg = 0.62;
float Mt = 0.0;
float Sp = 0.35;
float Ao = VC.r;
float3 E = float3(0.0, 0.0, 0.0);
"""

DECAL = """
float3 C = BC;
float Rg = 0.85;
float Mt = 0.0;
float Sp = 0.35;
float Ao = 1.0;
float3 E = float3(0.0, 0.0, 0.0);
"""

EMISSIVE = """
float3 E = Color * Intensity * (1.0 + 0.35 * Pulse * sin(T * PulseSpeed));
float M = max(E.r, max(E.g, E.b));
E *= min(1.0, (1.5 + 0.15 * max(M - 1.5, 0.0)) / max(M, 0.001));
E *= lerp(0.65, 1.0, saturate(dot(VN, Eye)));
return E + Flash * float3(1.0, 0.72, 0.42);
"""

# 光る線。UV0.x が Fill までの所だけ灯る(溜め、弾の残り、刃の段)
ARC = EMISSIVE.replace("\nfloat M = max", "\nE *= lerp(0.10, 1.0, saturate((Fill * 1.02 - UV.x) * 60.0));\nfloat M = max")

# 連番コマ。境目で細切れのミップを読まないよう、勾配は元の UV から作る
FLIPBOOK = """
float Frame = min(floor(saturate(Info.y) * GRID * GRID), GRID * GRID - 1.0);
float2 Cell = float2(fmod(Frame, GRID), floor(Frame / GRID));
float4 S = Texture2DSampleGrad(Tex, TexSampler, (Cell + clamp(UV, 0.01, 0.99)) / GRID, ddx(UV) / GRID, ddy(UV) / GRID);
"""
MUZZLE = """
float Pick = min(floor(frac(Info.z * 7.31) * 4.0), 3.0);
float2 Cell = float2(fmod(Pick, 2.0), floor(Pick / 2.0));
float4 S = Texture2DSampleGrad(Tex, TexSampler, (Cell + clamp(UV, 0.01, 0.99)) / 2.0, ddx(UV) / 2.0, ddy(UV) / 2.0);
"""
PLAIN = "float4 S = Texture2DSample(Tex, TexSampler, UV);\n"

# 角度は目の向きで測る。左右の目で同じ所が暗くなり、縁が立体的に浮かない
SHADE = """
float3 D = normalize(-EyeLocal);
float Deg = degrees(acos(clamp(D.x, -1.0, 1.0)));
float Inner = lerp(54.0, 19.0, saturate(Amount));
float Dark = smoothstep(Inner, Inner + 15.0, Deg) * saturate(Amount * 6.0);
Dark = lerp(Dark, 1.0, saturate(Amount - 1.0));
float2 Side = normalize(D.yz + float2(0.0001, 0.0));
float2 From = HurtDir.yz;
float Len = length(From);
float Aim = Len > 0.05 ? saturate(dot(Side, From / Len) * 0.5 + 0.5) : 0.6;
Aim = lerp(Aim, 1.0, saturate(-HurtDir.x) * 0.4);
float Red = saturate(HurtAmount) * smoothstep(14.0, 52.0, Deg) * lerp(0.25, 1.0, Aim * Aim) * (1.0 - saturate(Amount - 1.0));
// 集中: 視野の中央 26 度は触らず、縁だけを青緑に染める
float Calm = saturate(Focus) * 0.32 * smoothstep(26.0, 58.0, Deg) * (1.0 - Red) * (1.0 - saturate(Amount - 1.0));
Opac = saturate(Dark + (Red + Calm) * (1.0 - Dark));
return (float3(0.55, 0.02, 0.015) * Red + float3(0.03, 0.50, 0.46) * Calm / max(Red + Calm, 0.001)) * (1.0 - Dark);
"""

# 無限遠に結ぶ照準。目の位置がずれても点は銃身の向きに留まる
RETICLE = """
float3 D = normalize(-EyeLocal);
float2 Off = D.x > 0.05 ? float2(D.y, -D.z) / D.x : float2(9.0, 9.0);
float2 At = Off / (2.0 * tan(radians(HalfAngle))) + 0.5;
float4 S = Texture2DSampleLevel(Tex, TexSampler, saturate(At), 0.0) * step(max(abs(At.x - 0.5), abs(At.y - 0.5)), 0.499);
Opac = saturate(S.a + 0.05);
return Color * S.a * 1.6 + float3(0.02, 0.05, 0.05);
"""


# ---------------------------------------------------------------- 配線
class Graph:
    """1 つのマテリアル。接続先の名前が違えば、実際の名前を調べて合わせるか、名前つきで失敗させる"""

    def __init__(self, name, **settings):
        self.name = name
        self.mat = tw.make(name, tw.MATERIALS, unreal.Material, unreal.MaterialFactoryNew())
        MEL.delete_all_material_expressions(self.mat)
        values = dict(blend_mode=BLEND.BLEND_OPAQUE, shading_model=MODEL.MSM_DEFAULT_LIT, two_sided=False, fully_rough=False,
                      disable_depth_test=False, tangent_space_normal=True, dithered_lod_transition=False,
                      float_precision_mode=unreal.MaterialFloatPrecisionMode.MFPM_FULL_MATERIAL_EXPRESSION_ONLY)
        values.update(settings)
        tw.props(self.mat, **values)
        # 建物も弾痕も粒子もインスタンスで描く。この印が無いと実機で灰色になる
        MEL.set_base_material_usage(self.mat, unreal.MaterialUsage.MATUSAGE_INSTANCED_STATIC_MESHES)
        self.made = 0
        self.shared = {}

    def node(self, cls, **values):
        x, y = -400 - 260 * (self.made // 12), 160 * (self.made % 12) - 900
        self.made += 1
        expression = MEL.create_material_expression(self.mat, cls, x, y)
        if expression is None:
            raise RuntimeError(f"{self.name}: cannot create {cls.__name__}")
        tw.props(expression, **values)
        return expression

    def once(self, key, cls, **values):
        """同じ入力 (頂点色・時刻など) は 1 つだけ作って使い回す"""
        if key not in self.shared:
            self.shared[key] = self.node(cls, **values)
        return self.shared[key]

    def wire(self, source, target, pin):
        """source は 式 または (式, 出力名)"""
        node, out = source if isinstance(source, tuple) else (source, "")
        if MEL.connect_material_expressions(node, out, target, pin):
            return
        ins = [str(n) for n in MEL.get_material_expression_input_names(target)]
        outs = [str(n) for n in MEL.get_material_expression_output_names(node)]
        same = [n for n in ins if n.lower().replace(" ", "") == pin.lower()] or ([ins[0]] if len(ins) == 1 else [])
        for real in same:
            if MEL.connect_material_expressions(node, out, target, real):
                return
        raise RuntimeError(f"{self.name}: {type(node).__name__}.{out!r}{outs} -> {type(target).__name__}.{pin!r}{ins}")

    def to(self, source, prop):
        node, out = source if isinstance(source, tuple) else (source, "")
        if not MEL.connect_material_property(node, out, prop):
            outs = [str(n) for n in MEL.get_material_expression_output_names(node)]
            raise RuntimeError(f"{self.name}: {type(node).__name__}.{out!r}{outs} -> {prop}")

    # --- 入力
    def uv(self, index=0):
        return self.once(f"uv{index}", unreal.MaterialExpressionTextureCoordinate, coordinate_index=index)

    def scalar(self, name, value):
        return self.once("p" + name, unreal.MaterialExpressionScalarParameter, parameter_name=name, default_value=float(value))

    def vector(self, name, rgb):
        return self.once("p" + name, unreal.MaterialExpressionVectorParameter, parameter_name=name, default_value=tw.color(rgb))

    def flag(self, name, on):
        """静的スイッチ。0/1 の定数になるので、使わない枝はシェーダーから消える"""
        one, zero = (self.once(f"c{v}", unreal.MaterialExpressionConstant, r=float(v)) for v in (1, 0))
        switch = self.once("s" + name, unreal.MaterialExpressionStaticSwitchParameter, parameter_name=name, default_value=on)
        self.wire(one, switch, "True")
        self.wire(zero, switch, "False")
        return switch

    def mpc(self, name):
        key = "m" + name
        if key not in self.shared:
            node = self.shared[key] = self.node(unreal.MaterialExpressionCollectionParameter)
            # 名前から識別子を引くので、コレクションを先に入れる
            tw.sp(node, tw.load(tw.MATERIALS + "/MPC_TideWall"), "collection")
            tw.sp(node, name, "parameter_name")
        return self.shared[key]

    def world(self):
        """倍精度の座標は Custom ノードへ渡せないので float へ落とす"""
        if "wp" not in self.shared:
            self.shared["wp"] = self.node(unreal.MaterialExpressionTruncateLWC)
            self.wire(self.node(unreal.MaterialExpressionWorldPosition), self.shared["wp"], "")
        return self.shared["wp"]

    def camera(self):
        if "cam" not in self.shared:
            self.shared["cam"] = self.node(unreal.MaterialExpressionTruncateLWC)
            self.wire(self.node(unreal.MaterialExpressionCameraPositionWS), self.shared["cam"], "")
        return self.shared["cam"]

    def normal(self):
        return self.once("vn", unreal.MaterialExpressionVertexNormalWS)

    def view(self):
        return self.once("view", unreal.MaterialExpressionCameraVectorWS)

    def view_in(self, space):
        """面から目への向きを、部品 (LOCAL) や接空間 (TANGENT) の座標で"""
        node = self.node(unreal.MaterialExpressionTransform, transform_type=space,
                         transform_source_type=unreal.MaterialVectorCoordTransformSource.TRANSFORMSOURCE_WORLD)
        self.wire(self.view(), node, "")
        return node

    def time(self):
        return self.once("time", unreal.MaterialExpressionTime)

    def vertex(self, channel=""):
        return (self.once("vc", unreal.MaterialExpressionVertexColor), channel)

    def texture(self, name, default, kind, uv=None):
        node = self.node(unreal.MaterialExpressionTextureSampleParameter2D, parameter_name=name, sampler_type=KIND[kind],
                         sampler_source=unreal.SamplerSourceMode.SSM_WRAP_WORLD_GROUP_SETTINGS, texture=pick(default, kind))
        self.wire(uv if uv is not None else self.uv(), node, "UVs")
        return node

    def texture_object(self, name, asset, kind):
        return self.once("t" + name, unreal.MaterialExpressionTextureObjectParameter, parameter_name=name, texture=asset,
                         sampler_type=KIND[kind])

    def custom(self, code, inputs, width=3, extra=None, name="TW"):
        node = self.node(unreal.MaterialExpressionCustom)
        slots = []
        for key in inputs:
            slot = unreal.CustomInput()
            tw.sp(slot, key, "input_name")
            slots.append(slot)
        more = []
        for key, size in (extra or {}).items():
            slot = unreal.CustomOutput()
            tw.props(slot, output_name=key, output_type=WIDTH[size])
            more.append(slot)
        # ピンは inputs と additional_outputs から作られるので、つなぐ前に入れる
        tw.props(node, code=code.strip("\n"), description=name, output_type=WIDTH[width], inputs=slots, additional_outputs=more)
        for key, source in inputs.items():
            self.wire(source, node, key)
        return node

    def lit(self, code, inputs, normal=None, name="Surface"):
        """光を受ける面。code は C Rg Mt Sp Ao E を決める。日かげの計算と出力の接続をここで足す"""
        shared = {"WP": self.world(), "VN": self.normal(), "Cam": self.camera(), "Eye": self.view()}
        for key in ("SkyUp", "SkySide", "SkyDown", "SkyLine", "SkyTop"):
            shared[key] = self.mpc(key)
        depth = tw_textures.get("T_SunDepth")
        if depth is not None:
            shared["SunTex"] = self.texture_object("SunTex", depth, "DATA")
            shared["NearShadow"] = self.mpc("NearShadowDist")
            for key in ("SunRight", "SunUp", "SunAxis", "SunOrigin", "SunExtent", "SunRange"):
                shared[key] = self.mpc(key)
        node = self.custom(code + (SUN_VIS if depth is not None else NO_SUN) + LIT_TAIL, {**inputs, **shared}, 3,
                           {"Rough": 1, "Metal": 1, "Spec": 1, "Occ": 1, "Emis": 3}, name)
        self.to(node, PROP.MP_BASE_COLOR)
        for out, prop in (("Rough", PROP.MP_ROUGHNESS), ("Metal", PROP.MP_METALLIC), ("Spec", PROP.MP_SPECULAR),
                          ("Occ", PROP.MP_AMBIENT_OCCLUSION), ("Emis", PROP.MP_EMISSIVE_COLOR)):
            self.to((node, out), prop)
        if normal is not None:
            self.to(normal, PROP.MP_NORMAL)
        return node

    def finish(self):
        MEL.layout_material_expressions(self.mat)
        errors = MEL.recompile_material(self.mat)
        for line in errors or []:
            tw.report().error(f"{self.name}: {line}")
        tw.save(self.mat)
        tw.report().count("master materials")
        return self.mat


def pick(name, kind):
    """既定のテクスチャ。種類の違うものを入れるとコンパイルに失敗するので、無ければ同じ種類の無地を使う"""
    flat = {"BC": "T_Flat_BC", "N": "T_Flat_N", "ORM": "T_Flat_ORM", "DATA": "T_FX_Noise"}[kind]
    return tw_textures.get(name) or tw_textures.get(flat)


# ---------------------------------------------------------------- 全体の値
SKY_FILE = os.path.join(tw.SOURCE, "Textures", "T_Sky_IBL.hdr")


def hdr_rows(path, step):
    """Radiance HDR を step 行ごとに読む。[(行の位置 0..1, [(r, g, b), ...])]。構築用の Python に numpy は無い"""
    with open(path, "rb") as f:
        raw = f.read()
    head = re.search(rb"-Y (\d+) \+X (\d+)\n", raw)
    high, wide, at = int(head[1]), int(head[2]), head.end()
    rows = []
    for y in range(high):
        if raw[at:at + 2] != b"\2\2":
            raise ValueError("not run-length coded")
        at += 4
        parts = []
        for _ in range(4):
            line = bytearray()
            while len(line) < wide:
                n = raw[at]
                if n > 128:
                    line += raw[at + 1:at + 2] * (n - 128)
                    at += 2
                else:
                    line += raw[at + 1:at + 1 + n]
                    at += 1 + n
            parts.append(line)
        if y % step == step // 2:
            r, g, b, e = (p[step // 2::step] for p in parts)
            rows.append(((y + 0.5) / high, [(i * 2.0 ** (k - 136), j * 2.0 ** (k - 136), m * 2.0 ** (k - 136)) for i, j, m, k in zip(r, g, b, e)]))
    return rows


def sky_light():
    """強さ 1 の天空光。SkyUp / SkySide / SkyDown = その向きの面が受ける明るさ、SkyLine / SkyTop = 映り込む地平線と天頂の色。
    モバイルの天空光は T_Sky_IBL を球面調和 1 次までで近似したものなので、同じ式で求める"""
    sky = tw.sun()
    top, line = sky["zenith"], sky["horizon"]
    low = [GROUND_GLOW * c for c in line]
    try:
        rows = hdr_rows(SKY_FILE, 8)
    except (OSError, ValueError, TypeError, IndexError) as e:
        tw.report().warn(f"T_Sky_IBL.hdr could not be measured ({e}): the shade beyond {NEAR_SHADOW / 100:.0f} m may not match the near one")
        return {"SkyUp": [0.6 * a + 0.27 * b for a, b in zip(top, line)], "SkySide": [0.3 * a + 0.3 * b for a, b in zip(top, line)],
                "SkyDown": [0.33 * c for c in line], "SkyLine": [0.75 * c for c in line], "SkyTop": top}
    flat, tilt, bulge, edge = [0.0] * 3, [0.0] * 3, [0.0] * 3, [[], [], []]
    for v, row in rows:
        z, area = math.cos(math.pi * v), 2.0 * math.pi * math.pi * math.sin(math.pi * v) / len(rows)
        for k in range(3):
            mean = sum(c[k] for c in row) / len(row) if z > 0.0 else low[k]
            flat[k] += mean * area / (4.0 * math.pi)
            tilt[k] += mean * area * z / (2.0 * math.pi)
            bulge[k] += mean * area * (3.0 * z * z - 1.0) * 5.0 / (64.0 * math.pi)
            if 0.0 < z < 0.17:
                edge[k].append(mean)
    side = [f - b for f, b in zip(flat, bulge)]
    return {"SkyUp": [s + t for s, t in zip(side, tilt)], "SkySide": side, "SkyDown": [max(0.0, s - t) for s, t in zip(side, tilt)],
            "SkyLine": [sum(c) / len(c) for c in edge], "SkyTop": top}


def collection():
    """MPC_TideWall。既にある項目は識別子を保ったまま値だけ変える (作り直すと既存の参照が切れる)"""
    vectors = {key: [SKY_POWER * c for c in rgb] for key, rgb in sky_light().items()}
    scalars = {"NearShadowDist": NEAR_SHADOW, "Wetness": 0.35}
    shadow = tw.read_json("Data", "sun_shadow.json")
    if shadow is None:
        tw.report().warn("SourceAssets/Data/sun_shadow.json is missing: no city shadows beyond the CSM distance")
        shadow = {"right": [0, 1, 0], "up": [0, 0, 1], "axis": [1, 0, 0], "origin": [0, 0, 0], "half": [1, 1], "pixels": [1, 1],
                  "depth_min": 0, "depth_max": 1}
    texel = 2.0 * shadow["half"][0] / max(1, shadow["pixels"][0])
    vectors.update(SunRight=shadow["right"], SunUp=shadow["up"], SunAxis=shadow["axis"], SunOrigin=shadow["origin"],
                   SunExtent=[*shadow["half"], *shadow["pixels"]],
                   SunRange=[shadow["depth_min"], shadow["depth_max"], shadow.get("normal_bias", max(8.0, texel)),
                             shadow.get("depth_bias", max(6.0, 0.8 * texel))])
    asset = tw.make("MPC_TideWall", tw.MATERIALS, unreal.MaterialParameterCollection, unreal.MaterialParameterCollectionFactoryNew())
    for prop, cls, table in (("scalar_parameters", unreal.CollectionScalarParameter, scalars),
                             ("vector_parameters", unreal.CollectionVectorParameter, vectors)):
        old = {str(p.get_editor_property("parameter_name")): p for p in asset.get_editor_property(prop)}
        rows = []
        for name, value in table.items():
            row = old.get(name) or cls()
            value = tw.color(value, value[3] if len(value) > 3 else 0.0) if isinstance(value, list) else float(value)
            tw.props(row, parameter_name=name, default_value=value)
            rows.append(row)
        tw.sp(asset, rows, prop)
    tw.save(asset)
    return asset


# ---------------------------------------------------------------- 親マテリアル
def macro_uv(g, metres):
    """壁でも床でも継ぎ目なく流れる座標。3 軸を斜めに 2 軸へ落とす"""
    return g.custom(f"return (WP.xy + WP.z * float2(0.71, 0.43)) / {metres * 100.0:.1f};", {"WP": g.world()}, 2, None, f"Macro{metres}")


def scaled_normal(g, normal):
    return g.custom("return float3(N.xy * Strength, N.z);", {"N": normal, "Strength": g.scalar("NormalStrength", 1.0)}, 3, None, "Normal")


def m_world():
    g = Graph("M_World")
    uv = g.custom("return UV * Scale;", {"UV": g.uv(), "Scale": g.scalar("UVScale", 1.0)}, 2, None, "UV")
    g.lit(WORLD, {
        "BC": (g.texture("BC", "T_StoneAshlar_BC", "BC", uv), "RGB"), "ORM": (g.texture("ORM", "T_StoneAshlar_ORM", "ORM", uv), "RGB"),
        "NoiseA": (g.texture("NoiseA", "T_FX_Noise", "DATA", macro_uv(g, 12)), "RGB"),
        "NoiseB": (g.texture("NoiseB", "T_FX_Noise", "DATA", macro_uv(g, 47)), "RGB"),
        "Moss": (g.texture("Moss", "T_MossGround_BC", "BC", macro_uv(g, 2)), "RGB"),
        "VC": g.vertex(), "VA": g.vertex("A"), "Tint": g.vector("Tint", (1, 1, 1)), "TintAmount": g.scalar("TintAmount", 0),
        "GrimeAmount": g.scalar("GrimeAmount", 0.8), "MossAmount": g.scalar("MossAmount", 1), "RoughAdd": g.scalar("RoughAdd", 0),
        "Wetness": g.mpc("Wetness"), "Flash": g.scalar("Flash", 0),
        "UseMacro": g.flag("UseMacro", True), "UseMoss": g.flag("UseMoss", False), "UseWet": g.flag("UseWet", False),
    }, scaled_normal(g, (g.texture("N", "T_StoneAshlar_N", "N", uv), "RGB")))
    return g.finish()


def city_rows():
    """番号ごとの (Slot, Tone)。値は 1 スロットずつのマテリアル (recipe) と同じものを使う"""
    tints = {k: v for k, v in (tw.read_json("Data", "tints.json") or {}).items() if k.startswith("MI_")}
    rows = []
    for name, layer, kind in tw_merge.table():
        _, numbers, colors, _, switches, _ = recipe(name, tints)
        if kind == 1:
            lit = name == "MI_GlassLit"
            rows.append(((layer + 64, 0, 0, 2.2 * CITY_LIGHT if lit else 0), (*CITY_LIT_TONE, 0)))
        elif kind == 2:
            rows.append(((layer + 128, 0, 0, numbers["Intensity"]), (*colors["Color"], 0)))
        else:
            rows.append(((layer, numbers.get("GrimeAmount", 0.8), numbers.get("MossAmount", 1.0) if switches.get("UseMoss") else 0, 0),
                         (*colors.get("Tint", (1, 1, 1)), 1 if switches.get("UseWet") else 0)))
    return rows


def m_city():
    """街の全部を 1 つのマテリアルで。UV1.x = スロットの番号 (tw_merge)。番号の表は頂点で引き、画素へは値だけ渡す"""
    g = Graph("M_City")
    rows = city_rows()

    def looked_up(name, column):
        table = ",\n\t".join("float4({:.4g}, {:.4g}, {:.4g}, {:.4g})".format(*map(float, row[column])) for row in rows)
        code = f"static const float4 Table[{len(rows)}] = {{\n\t{table}\n}};\nreturn Table[clamp(int(Id.x + 0.5), 0, {len(rows) - 1})];"
        node = g.node(unreal.MaterialExpressionVertexInterpolator)
        g.wire(g.custom(code, {"Id": g.uv(1)}, 4, None, name), node, "VS")
        return (node, "PS")

    slot, tone = looked_up("Slot", 0), looked_up("Tone", 1)
    eye = g.view_in(unreal.MaterialVectorCoordTransform.TRANSFORM_TANGENT)

    def layer(name, deep):
        uv = g.custom(CITY_UV.replace("Deep", str(deep)), {"UV": g.uv(), "Slot": slot, "Eye": eye}, 3, None, "Layer" + name)
        node = g.node(unreal.MaterialExpressionTextureSampleParameter2DArray, parameter_name=name, sampler_type=KIND[name],
                      sampler_source=unreal.SamplerSourceMode.SSM_WRAP_WORLD_GROUP_SETTINGS, texture=tw_textures.get("T_City_" + name))
        g.wire(uv, node, "UVs")
        return (node, "RGB")

    g.lit(CITY, {
        # 灯りの強さ (ORM の B) は、光る窓でだけ絵と同じ分ずらす。ずれたままだと桟が二重に見え、明るさも元の窓と合わない
        "BC": layer("BC", 1.0), "ORM": layer("ORM", "step(0.01, Slot.w)"), "NoiseA": (g.texture("NoiseA", "T_FX_Noise", "DATA", macro_uv(g, 12)), "RGB"),
        "NoiseB": (g.texture("NoiseB", "T_FX_Noise", "DATA", macro_uv(g, 47)), "RGB"),
        "Moss": (g.texture("Moss", "T_MossGround_BC", "BC", macro_uv(g, 2)), "RGB"),
        "VC": g.vertex(), "VA": g.vertex("A"), "Slot": slot, "Tone": tone, "T": g.time(), "Eye": g.view(),
        "Wetness": g.mpc("Wetness"), "Flash": g.scalar("Flash", 0),
        "Intensity": g.scalar("Intensity", 1),               # 灯りの倍率。ボスが倒れると ATWEnemy が 0 にして火を落とす
    }, scaled_normal(g, layer("N", 0.0)))
    return g.finish()


def city():
    """まとめ描きの材質。配列かシェーダーに問題があれば作らず、メッシュは元のスロットのまま取り込む (重いが見た目は同じ)"""
    r = tw.report()
    before = len(r.errors)
    if not tw_merge.ENABLED:
        r.info("slot merging is switched off in tw_merge.py")
    elif tw_textures.city_ready():
        with r.guard("M_City"):
            m_city()
            mi = tw.make(tw_merge.SLOT, tw.MATERIALS, unreal.MaterialInstanceConstant, unreal.MaterialInstanceConstantFactoryNew())
            MEL.set_material_instance_parent(mi, tw.load(tw.MATERIALS + "/M_City"))
            MEL.update_material_instance(mi)
            tw.save(mi)
            r.count("material instances")
        if len(r.errors) == before:
            return
    r.warn("MI_City could not be made: every mesh keeps its own slots and the city needs 4 times more draw calls")
    if tw.EAL.does_asset_exist(f"{tw.MATERIALS}/{tw_merge.SLOT}"):
        tw.EAL.delete_asset(f"{tw.MATERIALS}/{tw_merge.SLOT}")


def m_hero():
    g = Graph("M_Hero")
    g.lit(HERO, {"BC": (g.texture("BC", "T_Flat_BC", "BC"), "RGB"), "ORM": (g.texture("ORM", "T_Flat_ORM", "ORM"), "RGB"),
                 "WearTint": g.vector("WearTint", (1, 1, 1)), "Flash": g.scalar("Flash", 0)},
          scaled_normal(g, (g.texture("N", "T_Flat_N", "N"), "RGB")))
    return g.finish()


def m_glass(name, lit):
    """窓。室内は視線に合わせて 3 cm ずらし、ガラスの奥にあるように見せる"""
    g = Graph(name)
    deep = g.custom("return UV - Eye.xy / max(Eye.z, 0.3) * Depth;",
                    {"UV": g.uv(), "Eye": g.view_in(unreal.MaterialVectorCoordTransform.TRANSFORM_TANGENT), "Depth": g.scalar("Depth", 0.03)},
                    2, None, "Parallax")
    if lit:
        glow = (g.texture("Glow", "T_GlassLit_E", "BC", deep), "RGB")
    else:
        glow = g.node(unreal.MaterialExpressionConstant3Vector, constant=tw.color((0, 0, 0)))
    g.lit(GLASS, {"BC": (g.texture("BC", "T_GlassLit_BC" if lit else "T_GlassWindow_BC", "BC", deep), "RGB"),
                  "ORM": (g.texture("ORM", "T_GlassWindow_ORM", "ORM"), "RGB"), "Glow": glow, "GlowAmount": g.scalar("GlowAmount", 2.2)},
          (g.texture("N", "T_GlassWindow_N", "N"), "RGB"))
    return g.finish()


def m_emissive():
    g = Graph("M_Emissive", shading_model=MODEL.MSM_UNLIT)
    node = g.custom(EMISSIVE, {"Color": g.vector("Color", (1.0, 0.56, 0.22)), "Intensity": g.scalar("Intensity", 1.5),
                               "Pulse": g.scalar("Pulse", 0), "PulseSpeed": g.scalar("PulseSpeed", 3), "Flash": g.scalar("Flash", 0),
                               "T": g.time(), "VN": g.normal(), "Eye": g.view()}, 3, None, "Glow")
    g.to(node, PROP.MP_EMISSIVE_COLOR)
    return g.finish()


def m_arc():
    g = Graph("M_Arc", shading_model=MODEL.MSM_UNLIT)
    node = g.custom(ARC, {"Color": g.vector("Color", (0.10, 0.85, 0.80)), "Intensity": g.scalar("Intensity", 1.8), "Fill": g.scalar("Fill", 1),
                          "Pulse": g.scalar("Pulse", 0), "PulseSpeed": g.scalar("PulseSpeed", 3), "Flash": g.scalar("Flash", 0),
                          "UV": g.uv(), "T": g.time(), "VN": g.normal(), "Eye": g.view()}, 3, None, "Arc")
    g.to(node, PROP.MP_EMISSIVE_COLOR)
    return g.finish()


def m_water():
    """不透明の水。流れの法線を 4 m と 11 m で 2 枚重ねる"""
    g = Graph("M_Water")

    def flow(metres, speed):
        uv = g.custom(f"return WP.xy / {metres * 100.0:.1f} + T * float2({speed[0]}, {speed[1]});", {"WP": g.world(), "T": g.time()}, 2, None, "Flow")
        return (g.texture(f"Flow{metres}", "T_WaterFlow_N", "N", uv), "RGB")

    foam = g.texture("Foam", "T_FX_Foam", "BC", g.custom("return WP.xy / 320.0 + T * float2(0.05, 0.012);", {"WP": g.world(), "T": g.time()}, 2, None, "FoamUV"))
    normal = g.custom("return normalize(float3((A.xy + B.xy) * Strength, A.z * B.z));",
                      {"A": flow(4, (0.045, 0.010)), "B": flow(11, (0.012, -0.007)), "Strength": g.scalar("NormalStrength", 0.55)}, 3, None, "Waves")
    g.lit(WATER, {"Ripple": normal, "VC": g.vertex(), "FoamRgb": (foam, "RGB"), "FoamA": (foam, "A"),
                 "Deep": g.vector("Deep", (0.0044, 0.0232, 0.0232)), "FoamAmount": g.scalar("FoamAmount", 1)}, normal, "Water")
    return g.finish()


def m_waterfall():
    """滝。UV1 は実寸 (4 m で 1 周, 下向き)、頂点色 A は縁と上端のぼかし"""
    g = Graph("M_WaterFall", blend_mode=BLEND.BLEND_TRANSLUCENT, shading_model=MODEL.MSM_UNLIT, two_sided=True)

    def sheet(name, scale, speed):
        uv = g.custom(f"return UV * float2({scale[0]}, {scale[1]}) - float2(0.0, T * {speed});", {"UV": g.uv(1), "T": g.time()}, 2, None, name)
        return g.texture(name, "T_FX_Foam", "BC", uv)

    a, b = sheet("SheetA", (1.0, 0.8), 1.15), sheet("SheetB", (2.3, 1.7), 1.9)
    node = g.custom("float M = saturate(A * 0.75 + B * 0.55);\nOpac = saturate(VA) * saturate(M * 1.25 + 0.12) * Opacity;\n"
                    "return lerp(SkySide.rgb * 0.75, SkySide.rgb * 0.8 + SkyUp.rgb * 0.8, M) * lerp(0.8, 1.15, CA.g);",
                    {"A": (a, "A"), "B": (b, "A"), "CA": (a, "RGB"), "VA": g.vertex("A"), "Opacity": g.scalar("Opacity", 0.9),
                     "SkyUp": g.mpc("SkyUp"), "SkySide": g.mpc("SkySide")}, 3, {"Opac": 1}, "Fall")
    g.to(node, PROP.MP_EMISSIVE_COLOR)
    g.to((node, "Opac"), PROP.MP_OPACITY)
    return g.finish()


def m_ivy():
    g = Graph("M_Ivy", blend_mode=BLEND.BLEND_MASKED, two_sided=True, opacity_mask_clip_value=0.4)
    leaf = g.texture("BC", "T_Ivy_BC", "BC")
    g.lit(IVY, {"BC": (leaf, "RGB"), "VC": g.vertex(), "VA": g.vertex("A")}, (g.texture("N", "T_Ivy_N", "N"), "RGB"), "Leaf")
    g.to((leaf, "A"), PROP.MP_OPACITY_MASK)
    wind = g.custom("float S = T * 1.6 + dot(WP, float3(0.011, 0.013, 0.007));\n"
                    "return float3(sin(S), sin(S * 1.3 + 1.7), sin(S * 0.9) * 0.4) * Wind;",
                    {"WP": g.world(), "T": g.time(), "Wind": g.scalar("Wind", 1.2)}, 3, None, "Wind")
    g.to(wind, PROP.MP_WORLD_POSITION_OFFSET)
    return g.finish()


def m_decal():
    g = Graph("M_Decal", blend_mode=BLEND.BLEND_TRANSLUCENT, translucency_lighting_mode=unreal.TranslucencyLightingMode.TLM_SURFACE_PER_PIXEL_LIGHTING)
    face = g.texture("BC", "T_Decal_BulletStone_BC", "BC")
    g.lit(DECAL, {"BC": (face, "RGB")}, (g.texture("N", "T_Decal_BulletStone_N", "N"), "RGB"), "Decal")
    g.to((face, "A"), PROP.MP_OPACITY)
    return g.finish()


def m_sky():
    g = Graph("M_Sky", shading_model=MODEL.MSM_UNLIT)
    sky = g.texture("BC", "T_Sky_Dome", "BC")
    g.to(g.custom("return S * Exposure;", {"S": (sky, "RGB"), "Exposure": g.scalar("Exposure", 1)}, 3, None, "Sky"), PROP.MP_EMISSIVE_COLOR)
    return g.finish()


def interpolated(g, index):
    """インスタンスごとの値は頂点で読み、補間して画素へ渡す (モバイルでも確実)"""
    node = g.node(unreal.MaterialExpressionVertexInterpolator)
    g.wire(g.node(unreal.MaterialExpressionPerInstanceCustomData3Vector, data_index=index), node, "VS")
    return (node, "PS")


def m_fx(name, texture, sample, result, additive):
    """粒子。Tone = 色、Info = (不透明度, 経過 0..1, 乱数)"""
    g = Graph(name, blend_mode=BLEND.BLEND_ADDITIVE if additive else BLEND.BLEND_TRANSLUCENT, shading_model=MODEL.MSM_UNLIT, two_sided=True)
    node = g.custom(sample + result, {"Tex": g.texture_object("Tex", pick(texture, "BC"), "BC"), "UV": g.uv(),
                                      "Tone": interpolated(g, 0), "Info": interpolated(g, 3)}, 3, {"Opac": 1}, name)
    g.to(node, PROP.MP_EMISSIVE_COLOR)
    g.to((node, "Opac"), PROP.MP_OPACITY)
    return g.finish()


def m_debris():
    g = Graph("M_FxDebris", two_sided=True)
    g.to(interpolated(g, 0), PROP.MP_BASE_COLOR)
    g.to(g.node(unreal.MaterialExpressionConstant, r=0.9), PROP.MP_ROUGHNESS)
    return g.finish()


def m_bolt():
    g = Graph("M_FxBolt", blend_mode=BLEND.BLEND_ADDITIVE, shading_model=MODEL.MSM_UNLIT)
    node = g.custom("float F = saturate(dot(VN, Eye));\nreturn Tone * F * 1.4 + pow(F, 6.0) * 0.9;",
                    {"Tone": interpolated(g, 0), "VN": g.normal(), "Eye": g.view()}, 3, None, "Bolt")
    g.to(node, PROP.MP_EMISSIVE_COLOR)
    return g.finish()


def m_shade():
    """カメラを包む球。視野の縁を暗くし、撃たれた側を赤く、集中の間は縁を青緑にし、暗転も受け持つ"""
    g = Graph("M_Shade", blend_mode=BLEND.BLEND_TRANSLUCENT, shading_model=MODEL.MSM_UNLIT, disable_depth_test=True, use_translucency_vertex_fog=False)
    node = g.custom(SHADE, {"EyeLocal": g.view_in(unreal.MaterialVectorCoordTransform.TRANSFORM_LOCAL), "Amount": g.scalar("Amount", 0),
                            "HurtAmount": g.scalar("HurtAmount", 0), "HurtDir": g.vector("HurtDir", (0, 0, 0)), "Focus": g.scalar("Focus", 0)}, 3, {"Opac": 1}, "Shade")
    g.to(node, PROP.MP_EMISSIVE_COLOR)
    g.to((node, "Opac"), PROP.MP_OPACITY)
    return g.finish()


def m_tinted(name, code, texture=None, **settings):
    """色と濃さだけの薄い表示 (照準線、目印)"""
    g = Graph(name, blend_mode=BLEND.BLEND_TRANSLUCENT, shading_model=MODEL.MSM_UNLIT, use_translucency_vertex_fog=False, **settings)
    pins = {"Color": g.vector("Color", (0.05, 0.47, 0.39)), "Alpha": g.scalar("Alpha", 0.8)}
    if texture:
        pins["Mask"] = (g.texture("BC", texture, "BC"), "A")
    node = g.custom(code, pins, 3, {"Opac": 1}, name)
    g.to(node, PROP.MP_EMISSIVE_COLOR)
    g.to((node, "Opac"), PROP.MP_OPACITY)
    return g.finish()


def m_reflex():
    g = Graph("M_ReflexGlass", blend_mode=BLEND.BLEND_TRANSLUCENT, shading_model=MODEL.MSM_UNLIT, two_sided=True, use_translucency_vertex_fog=False)
    node = g.custom(RETICLE, {"EyeLocal": g.view_in(unreal.MaterialVectorCoordTransform.TRANSFORM_LOCAL),
                              "Tex": g.texture_object("Tex", pick("T_UI_Reticle", "BC"), "BC"), "HalfAngle": g.scalar("HalfAngle", 2.0),
                              "Color": g.vector("Color", (1.0, 0.18, 0.06))}, 3, {"Opac": 1}, "Reticle")
    g.to(node, PROP.MP_EMISSIVE_COLOR)
    g.to((node, "Opac"), PROP.MP_OPACITY)
    return g.finish()


GLOWING = "Opac = Info.x;\nreturn S.rgb * Tone;"               # 加算でも不透明度はエンジンが掛ける。ここでも掛けると 2 乗になる
HAZY = "Opac = S.a * Info.x;\nreturn S.rgb * Tone;"
MASTERS = {
    "M_World": m_world, "M_Hero": m_hero, "M_Glass": lambda: m_glass("M_Glass", False), "M_GlassLit": lambda: m_glass("M_GlassLit", True),
    "M_Emissive": m_emissive, "M_Arc": m_arc, "M_Water": m_water, "M_WaterFall": m_waterfall, "M_Ivy": m_ivy, "M_Decal": m_decal, "M_Sky": m_sky,
    "M_FxSpark": lambda: m_fx("M_FxSpark", "T_FX_Spark", PLAIN, GLOWING, True),
    "M_FxTracer": lambda: m_fx("M_FxTracer", "T_FX_Spark", PLAIN, GLOWING, True),
    "M_FxMuzzle": lambda: m_fx("M_FxMuzzle", "T_FX_Muzzle", MUZZLE, GLOWING, True),
    "M_FxGlow": lambda: m_fx("M_FxGlow", "T_FX_Glow", PLAIN, GLOWING, True),
    "M_FxRing": lambda: m_fx("M_FxRing", "T_FX_Ring", PLAIN, "Opac = S.a * Info.x;\nreturn S.rgb * Tone;", True),
    "M_FxSmoke": lambda: m_fx("M_FxSmoke", "T_FX_Smoke", FLIPBOOK.replace("GRID", "8.0"), HAZY, False),
    "M_FxDust": lambda: m_fx("M_FxDust", "T_FX_Dust", PLAIN, HAZY, False),
    "M_FxSplash": lambda: m_fx("M_FxSplash", "T_FX_Splash", FLIPBOOK.replace("GRID", "4.0"), HAZY, False),
    "M_FxDebris": m_debris, "M_FxBolt": m_bolt, "M_Shade": m_shade, "M_ReflexGlass": m_reflex,
    "M_Laser": lambda: m_tinted("M_Laser", "Opac = Alpha * 0.7;\nreturn Color * 1.3;"),
    "M_Marker": lambda: m_tinted("M_Marker", "Opac = Mask * Alpha;\nreturn Color * 1.3;", "T_UI_Hook", disable_depth_test=True, two_sided=True),
}

# ---------------------------------------------------------------- インスタンス
OUTDOOR = dict(UseMoss=True, UseWet=True)
SETS = {   # 組ごとの風化の強さ。書いていない組は既定値
    "StoneAshlar": dict(OUTDOOR, MossAmount=1.0), "StoneRubble": dict(OUTDOOR, MossAmount=1.1), "StoneTrim": dict(OUTDOOR, MossAmount=0.8),
    "Cobble": dict(OUTDOOR, MossAmount=0.9), "Flagstone": dict(OUTDOOR, MossAmount=0.8), "BrickOld": dict(OUTDOOR, MossAmount=0.8),
    "RoofClay": dict(OUTDOOR, MossAmount=1.0), "RoofSlate": dict(OUTDOOR, MossAmount=0.9), "GravelWet": dict(OUTDOOR, MossAmount=0.6),
    "MossGround": dict(GrimeAmount=0.3), "PlasterLime": dict(GrimeAmount=0.75), "PlasterWorn": dict(GrimeAmount=0.9),
    "IronForged": dict(GrimeAmount=0.4), "BrassAged": dict(GrimeAmount=0.4), "CanvasCloth": dict(GrimeAmount=0.5),
}
GLOWS = {   # 色, 強さ, 脈, 速さ
    "MI_Lantern": ((1.0, 0.56, 0.22), 1.5, 0.12, 5.0), "MI_Lamp": ((1.0, 0.52, 0.14), 1.2, 0, 3.0), "MI_Lume": ((0.30, 1.0, 0.55), 0.9, 0, 3.0),
    "MI_Core_Glow": ((1.0, 0.34, 0.10), 1.6, 0.5, 4.0), "MI_Eye_Glow": ((1.0, 0.60, 0.16), 1.5, 0.15, 6.0),
}
FIXED = {   # 組の名前からは決まらないもの: 親, 数値, 色, テクスチャ, スイッチ
    "MI_Arc_Glow": ("M_Arc", {}, {}, {}, {}),      # H5 / L8 / T1 / V4 の光る線。明るさと Fill は C++ が動かす
    "MI_Water": ("M_Water", {}, {}, {}, {}),
    "MI_Water_Still": ("M_Water", {"FoamAmount": 0.0, "NormalStrength": 0.25}, {}, {}, {}),
    "MI_WaterFall": ("M_WaterFall", {}, {}, {}, {}), "MI_Ivy": ("M_Ivy", {}, {}, {}, {}), "MI_Sky": ("M_Sky", {}, {}, {}, {}),
    "MI_GlassWindow": ("M_Glass", {}, {}, {}, {}), "MI_GlassLit": ("M_GlassLit", {}, {}, {}, {}),
    "MI_GlassOld": ("M_Glass", {"Depth": 0.0}, {}, {"BC": "T_GlassOld_BC", "ORM": "T_GlassOld_ORM", "N": "T_GlassOld_N"}, {}),
    "MI_ReflexGlass": ("M_ReflexGlass", {}, {}, {}, {}),
    "MI_RopeSteel": ("M_World", {"UVScale": 1.0, "GrimeAmount": 0.2}, {"Tint": (0.45, 0.46, 0.48)},
                     {"BC": "T_IronForged_BC", "ORM": "T_IronForged_ORM", "N": "T_IronForged_N"}, {}),
}
DECALS = ("BulletStone", "BulletWood", "BulletMetal", "Slash", "Scorch", "Leak", "Puddle")


def recipe(name, tints):
    """スロット名からインスタンスの中身を決める。(親, 数値, 色, テクスチャ, スイッチ, 確かか)"""
    if name in FIXED:
        return (*FIXED[name], True)
    if name in GLOWS:
        rgb, power, pulse, speed = GLOWS[name]
        return "M_Emissive", {"Intensity": power, "Pulse": pulse, "PulseSpeed": speed}, {"Color": rgb}, {}, {}, True
    if name.startswith("MI_Decal_"):
        base = "T_" + name[3:]
        return "M_Decal", {}, {}, {"BC": base + "_BC", "N": base + "_N"}, {}, tw_textures.get(base + "_BC") is not None
    key = name[3:]
    known = key.rsplit("_", 1)[0] if name in tints else key
    if known in tw_textures.TILING:
        values = dict(SETS.get(known, {}))
        switches = {k: values.pop(k, False) for k in ("UseMoss", "UseWet")}
        colors = {}
        if name in tints:
            colors, values["TintAmount"] = {"Tint": tints[name]}, 1.0
        images = {k: f"T_{known}_{k}" for k in ("BC", "N", "ORM")}
        return "M_World", values, colors, images, switches, tw_textures.get(images["BC"]) is not None
    if tw_textures.get(f"T_{key}_BC") is not None:
        return "M_Hero", {}, {}, {k: f"T_{key}_{k}" for k in ("BC", "N", "ORM")}, {}, True
    if tw_textures.get(f"T_{key}") is not None:
        return "M_Hero", {}, {}, {"BC": f"T_{key}"}, {}, True
    return "M_Hero", {}, {}, {}, {}, False


def instance(name, tints):
    parent, numbers, colors, images, switches, sure = recipe(name, tints)
    mi = tw.make(name, tw.MATERIALS, unreal.MaterialInstanceConstant, unreal.MaterialInstanceConstantFactoryNew())
    MEL.set_material_instance_parent(mi, tw.load(f"{tw.MATERIALS}/{parent}"))
    for key, value in numbers.items():
        MEL.set_material_instance_scalar_parameter_value(mi, key, float(value))
    for key, value in colors.items():
        MEL.set_material_instance_vector_parameter_value(mi, key, tw.color(value))
    for key, value in images.items():
        texture = tw_textures.get(value)
        if texture is None:
            tw.report().warn(f"{name}: texture {value} is missing, using a flat one")
            texture = pick(value, key)
        MEL.set_material_instance_texture_parameter_value(mi, key, texture)
    for key, value in switches.items():
        MEL.set_material_instance_static_switch_parameter_value(mi, key, bool(value), update_material_instance=False)
    MEL.update_material_instance(mi)
    tw.save(mi)
    if not sure:
        tw.report().warn(f"{name}: no matching texture set, a plain grey material is used")
    tw.report().count("material instances")


def slots():
    """目録に出てくるスロット名と、C++ が名前で読むもの"""
    names = set(GLOWS) | set(FIXED) | {"MI_Decal_" + d for d in DECALS}
    for path in tw.files("Data/manifest", ".json"):
        names |= set(tw.read_json("Data", "manifest", os.path.basename(path))["slots"])
    names |= {n for n in (tw.read_json("Data", "tints.json") or {}) if n.startswith("MI_")}
    names.discard("None")
    return sorted(names)


def mark(names):
    """作り方・使うテクスチャの有無・太陽の値が同じなら作り直さない"""
    h = hashlib.sha1()
    with open(os.path.abspath(__file__).replace(".pyc", ".py"), "rb") as f:
        h.update(f.read())
    h.update(repr((names, sorted(tw_textures.sources()), tw_merge.mark(), tw_textures.city_ready())).encode())
    if os.path.isfile(SKY_FILE):
        h.update(tw.signature(SKY_FILE).encode())
    for data in ("sun.json", "sun_shadow.json", "tints.json"):
        h.update(repr(tw.read_json("Data", data)).encode())
    return h.hexdigest()


def build(state, force=False):
    r = tw.report()
    names = slots()
    now = mark(names)
    first = tw.MATERIALS + "/M_World"
    if not force and state.fresh(first, now) and all(tw.EAL.does_asset_exist(f"{tw.MATERIALS}/{n}") for n in (*names, *MASTERS, *([tw_merge.SLOT] if tw_merge.ENABLED else []))):
        r.count("materials kept", len(names) + len(MASTERS))
        return
    before = len(r.errors)
    with r.guard("MPC_TideWall"):
        collection()
    with tw.progress(len(MASTERS) + len(names), "マテリアル") as step:
        for name, builder in MASTERS.items():
            step(name)
            with r.guard(name):
                builder()
        tints = {k: v for k, v in (tw.read_json("Data", "tints.json") or {}).items() if k.startswith("MI_")}
        for name in names:
            step(name)
            with r.guard(name):
                instance(name, tints)
        city()
    if len(r.errors) == before:
        state.done(first, now)
        state.save()
    unreal.SystemLibrary.collect_garbage()


def get(name):
    return tw.load(f"{tw.MATERIALS}/{name}")


def sun_rotation(to_sun):
    """太陽の光が進む向き (roll, pitch, yaw)"""
    x, y, z = (-c for c in to_sun)
    return 0.0, math.degrees(math.asin(z)), math.degrees(math.atan2(y, x))
