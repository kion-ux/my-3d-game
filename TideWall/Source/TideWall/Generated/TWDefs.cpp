// 自動生成: Tools/gen_defs.py が SourceAssets/Data の JSON と調整表から書き出す。手で直さず、スクリプトを直して作り直す
#include "Systems/TWModelDef.h"

namespace
{
	void TWDefs_Part(FTWModelDef& M, const TCHAR* Name, const TCHAR* Mesh, int32 Parent, const FVector& Attach, ETWMotion Motion, const FVector& Axis, double Min, double Max)
	{
		FTWPartDef P;
		P.Name = Name;
		P.Mesh = Mesh;
		P.Parent = Parent;
		P.Attach = Attach;
		P.Motion = Motion;
		P.Axis = Axis;
		P.Min = Min;
		P.Max = Max;
		M.Parts.Add(P);
	}

	void TWDefs_Point(FTWModelDef& M, const TCHAR* Name, const FVector& P)
	{
		FTWPointDef Point;
		Point.Name = Name;
		Point.P = P;
		M.Points.Add(Point);
	}

	void TWDefs_Weak(FTWModelDef& M, int32 Part, const FVector& Center, double Radius)
	{
		FTWWeakDef W;
		W.Part = Part;
		W.Center = Center;
		W.Radius = Radius;
		M.Weak.Add(W);
	}

	FTWWeaponDef TWDefs_Weapon_P9()
	{
		FTWWeaponDef D;
		D.Kind = ETWItemKind::Gun;
		FTWModelDef& M = D.Model;
		M.Id = TEXT("P9");
		M.DisplayJa = TEXT("P9 ケストレル");
		TWDefs_Part(M, TEXT("Frame"), TEXT("SM_P9_Frame"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Slide"), TEXT("SM_P9_Slide"), INDEX_NONE, FVector(0.0, 0.0, 6.5), ETWMotion::Translate, FVector(-1.0, 0.0, 0.0), 0.0, 3.9);
		TWDefs_Part(M, TEXT("Barrel"), TEXT("SM_P9_Barrel"), INDEX_NONE, FVector(11.3, 0.0, 6.5), ETWMotion::Rotate, FVector(0.0, -1.0, 0.0), 0.0, 3.0);
		TWDefs_Part(M, TEXT("RecoilRod"), TEXT("SM_P9_RecoilRod"), INDEX_NONE, FVector(6.46, 0.0, 5.34), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Trigger"), TEXT("SM_P9_Trigger"), INDEX_NONE, FVector(5.12, 0.0, 4.53), ETWMotion::Rotate, FVector(0.0, 1.0, 0.0), 0.0, 18.0);
		TWDefs_Part(M, TEXT("SlideStop"), TEXT("SM_P9_SlideStop"), INDEX_NONE, FVector(5.12, 0.0, 4.53), ETWMotion::Rotate, FVector(0.0, 1.0, 0.0), 0.0, 8.5);
		TWDefs_Part(M, TEXT("MagRelease"), TEXT("SM_P9_MagRelease"), INDEX_NONE, FVector(3.74, 0.0, 2.62), ETWMotion::Translate, FVector(0.0, 1.0, 0.0), 0.0, 0.15);
		TWDefs_Part(M, TEXT("Takedown"), TEXT("SM_P9_Takedown"), INDEX_NONE, FVector(8.72, 0.0, 4.47), ETWMotion::Rotate, FVector(0.0, -1.0, 0.0), 0.0, 88.0);
		TWDefs_Part(M, TEXT("TriggerBlade"), TEXT("SM_P9_TriggerBlade"), 4, FVector(0.3, 0.0, -0.29), ETWMotion::Rotate, FVector(0.0, 1.0, 0.0), 0.0, 6.0);
		TWDefs_Point(M, TEXT("muzzle"), FVector(15.4, 0.0, 6.5));
		TWDefs_Point(M, TEXT("muzzle_dir"), FVector(1.0, 0.0, 0.0));
		TWDefs_Point(M, TEXT("eject"), FVector(5.35, 1.15, 6.75));
		TWDefs_Point(M, TEXT("eject_dir"), FVector(-0.18024, 0.80108, 0.57077));
		TWDefs_Point(M, TEXT("sight_rear"), FVector(-2.44, 0.0, 8.12));
		TWDefs_Point(M, TEXT("sight_front"), FVector(13.92, 0.0, 8.12));
		TWDefs_Point(M, TEXT("support"), FVector(3.4, 0.0, -0.4));
		TWDefs_Point(M, TEXT("rack"), FVector(-1.0, 0.0, 6.4));
		TWDefs_Point(M, TEXT("magwell"), FVector(-1.1896, 0.0, -4.8));
		TWDefs_Point(M, TEXT("magwell_dir"), FVector(0.30902, 0.0, 0.95106));
		TWDefs_Point(M, TEXT("chamber"), FVector(5.3345, 0.0, 6.5));
		TWDefs_Point(M, TEXT("trigger"), FVector(5.6, 0.0, 3.6));
		TWDefs_Point(M, TEXT("grip"), FVector(0.0, 0.0, 0.0));
		TWDefs_Point(M, TEXT("rail"), FVector(11.6, 0.0, 3.7));
		TWDefs_Point(M, TEXT("mag_top"), FVector(1.7871, 0.0, 5.5));
		TWDefs_Point(M, TEXT("mag_bottom"), FVector(-1.9596, 0.0, -5.2));
		TWDefs_Point(M, TEXT("follower"), FVector(1.6896, 0.0, 5.2));
		TWDefs_Point(M, TEXT("follower_travel"), FVector(-2.9119, 0.0, -8.96184));
		D.Gun.Action = ETWAction::Striker;
		D.Gun.Capacity = 17;
		D.Gun.Rpm = 480.0;
		D.Gun.CycleTime = 0.065;
		D.Gun.ActionTravel = 3.9;
		D.Gun.LockPos = 3.6;
		D.Gun.Damage = 34.0;
		D.Gun.WeakMul = 2.2;
		D.Gun.Pellets = 1;
		D.Gun.Spread = 0.15;
		D.Gun.FalloffStart = 2500.0;
		D.Gun.FalloffEnd = 7000.0;
		D.Gun.FalloffMin = 0.45;
		D.Gun.Impulse = 220.0;
		D.Gun.KickBack = 1.6;
		D.Gun.KickPitch = 5.5;
		D.Gun.KickYaw = 1.2;
		D.Gun.KickRoll = 1.0;
		D.Gun.TwoHandMul = 0.42;
		D.Gun.Recover = 16.0;
		D.SpareRounds = 119;
		D.FireSound = TEXT("S_P9_Fire");
		D.BackSound = TEXT("S_SlideBack");
		D.ForwardSound = TEXT("S_SlideFwd");
		D.FireVolume = 0.9f;
		D.MuzzleScale = 0.8f;
		D.MagMesh = TEXT("SM_P9_Mag");
		D.RoundMesh = TEXT("SM_Round_9mm");
		D.CaseMesh = TEXT("SM_Case_9mm");
		D.MagSeat = FVector(0.37, 0.0, 0.0);
		D.MagRounds.Add(FVector(1.735, 0.0, 5.46));
		D.MagRounds.Add(FVector(1.431, -0.33, 4.5245));
		D.MagRounds.Add(FVector(1.2201, 0.42, 3.8752));
		D.MagRounds.Add(FVector(1.0539, -0.43, 3.3638));
		D.MagRounds.Add(FVector(0.8932, 0.43, 2.8694));
		D.MagRounds.Add(FVector(0.7326, -0.43, 2.3749));
		D.MagRounds.Add(FVector(0.5719, 0.43, 1.8805));
		D.MagRounds.Add(FVector(0.4113, -0.43, 1.3861));
		D.MagRounds.Add(FVector(0.2506, 0.43, 0.8916));
		D.MagRounds.Add(FVector(0.09, -0.43, 0.3972));
		D.MagRounds.Add(FVector(-0.0707, 0.43, -0.0972));
		D.MagRounds.Add(FVector(-0.2313, -0.43, -0.5917));
		D.MagRounds.Add(FVector(-0.392, 0.43, -1.0861));
		D.MagRounds.Add(FVector(-0.5526, -0.43, -1.5805));
		D.MagRounds.Add(FVector(-0.7133, 0.43, -2.075));
		D.MagRounds.Add(FVector(-0.8739, -0.43, -2.5694));
		D.MagRounds.Add(FVector(-1.0346, 0.43, -3.0638));
		return D;
	}

	FTWWeaponDef TWDefs_Weapon_C57()
	{
		FTWWeaponDef D;
		D.Kind = ETWItemKind::Gun;
		FTWModelDef& M = D.Model;
		M.Id = TEXT("C57");
		M.DisplayJa = TEXT("C57 ブレイカー");
		TWDefs_Part(M, TEXT("Receiver"), TEXT("SM_C57_Receiver"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("BoltCarrier"), TEXT("SM_C57_BoltCarrier"), INDEX_NONE, FVector(16.6, 0.0, 9.7), ETWMotion::Translate, FVector(-1.0, 0.0, 0.0), 0.0, 9.2);
		TWDefs_Part(M, TEXT("ChargingHandle"), TEXT("SM_C57_ChargingHandle"), INDEX_NONE, FVector(-2.9, 0.0, 11.93), ETWMotion::Translate, FVector(-1.0, 0.0, 0.0), 0.0, 8.0);
		TWDefs_Part(M, TEXT("DustCover"), TEXT("SM_C57_DustCover"), INDEX_NONE, FVector(11.85, 1.87, 8.5), ETWMotion::Rotate, FVector(-1.0, 0.0, 0.0), 0.0, 170.0);
		TWDefs_Part(M, TEXT("Trigger"), TEXT("SM_C57_Trigger"), INDEX_NONE, FVector(5.15, 0.0, 6.15), ETWMotion::Rotate, FVector(0.0, 1.0, 0.0), 0.0, 11.0);
		TWDefs_Part(M, TEXT("BoltCatch"), TEXT("SM_C57_BoltCatch"), INDEX_NONE, FVector(8.05, -1.55, 7.26), ETWMotion::Rotate, FVector(-1.0, 0.0, 0.0), 0.0, 5.0);
		TWDefs_Part(M, TEXT("MagRelease"), TEXT("SM_C57_MagRelease"), INDEX_NONE, FVector(8.05, 0.0, 6.22), ETWMotion::Translate, FVector(0.0, -1.0, 0.0), 0.0, 0.25);
		TWDefs_Part(M, TEXT("Selector"), TEXT("SM_C57_Selector"), INDEX_NONE, FVector(1.75, 0.0, 6.35), ETWMotion::Rotate, FVector(0.0, 1.0, 0.0), 0.0, 90.0);
		TWDefs_Part(M, TEXT("Sight"), TEXT("SM_C57_Sight"), INDEX_NONE, FVector(7.55, 0.0, 12.7), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Lens"), TEXT("SM_C57_Lens"), 8, FVector(2.0, 0.0, 3.9), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Point(M, TEXT("muzzle"), FVector(57.4, 0.0, 9.7));
		TWDefs_Point(M, TEXT("muzzle_dir"), FVector(1.0, 0.0, 0.0));
		TWDefs_Point(M, TEXT("eject"), FVector(10.8, 1.75, 9.7));
		TWDefs_Point(M, TEXT("eject_dir"), FVector(-0.22009, 0.88035, 0.42017));
		TWDefs_Point(M, TEXT("sight_rear"), FVector(4.35, 0.0, 16.6));
		TWDefs_Point(M, TEXT("sight_front"), FVector(47.5, 0.0, 16.6));
		TWDefs_Point(M, TEXT("reflex_center"), FVector(9.55, 0.0, 16.6));
		TWDefs_Point(M, TEXT("reflex_normal"), FVector(-1.0, 0.0, 0.0));
		TWDefs_Point(M, TEXT("reflex_half_size"), FVector(1.57, 1.2, 0.0));
		TWDefs_Point(M, TEXT("support"), FVector(37.5, 0.0, 9.45));
		TWDefs_Point(M, TEXT("foregrip"), FVector(25.4, 0.0, 6.0));
		TWDefs_Point(M, TEXT("rack"), FVector(-2.9, 0.0, 11.93));
		TWDefs_Point(M, TEXT("magwell"), FVector(12.74, 0.0, 2.3));
		TWDefs_Point(M, TEXT("magwell_dir"), FVector(0.0, 0.0, 1.0));
		TWDefs_Point(M, TEXT("chamber"), FVector(19.47, 0.0, 9.7));
		TWDefs_Point(M, TEXT("trigger"), FVector(5.6, 0.0, 3.6));
		TWDefs_Point(M, TEXT("grip"), FVector(0.0, 0.0, 0.0));
		TWDefs_Point(M, TEXT("stock"), FVector(-26.6, 0.0, 6.0));
		TWDefs_Point(M, TEXT("sling"), FVector(-3.75, -2.3, 8.4));
		TWDefs_Point(M, TEXT("mag_top"), FVector(-0.3548, 0.0, 11.7));
		TWDefs_Point(M, TEXT("mag_bottom"), FVector(1.5508, 0.0, -5.9214));
		TWDefs_Point(M, TEXT("follower"), FVector(-0.3548, 0.0, 11.13));
		TWDefs_Point(M, TEXT("follower_travel"), FVector(0.0, 0.0, -14.226));
		D.Gun.Action = ETWAction::Gas;
		D.Gun.Capacity = 30;
		D.Gun.bHasAuto = true;
		D.Gun.Rpm = 720.0;
		D.Gun.CycleTime = 0.06;
		D.Gun.ActionTravel = 9.2;
		D.Gun.LockPos = 8.6;
		D.Gun.Damage = 27.0;
		D.Gun.WeakMul = 2.0;
		D.Gun.Pellets = 1;
		D.Gun.Spread = 0.22;
		D.Gun.FalloffStart = 4000.0;
		D.Gun.FalloffEnd = 12000.0;
		D.Gun.FalloffMin = 0.55;
		D.Gun.Impulse = 200.0;
		D.Gun.KickBack = 1.1;
		D.Gun.KickPitch = 1.9;
		D.Gun.KickYaw = 0.7;
		D.Gun.KickRoll = 0.6;
		D.Gun.TwoHandMul = 0.38;
		D.Gun.Recover = 20.0;
		D.SpareRounds = 180;
		D.FireSound = TEXT("S_C57_Fire");
		D.BackSound = TEXT("S_BoltBack");
		D.ForwardSound = TEXT("S_BoltFwd");
		D.FireVolume = 0.95f;
		D.MuzzleScale = 1.0f;
		D.MagMesh = TEXT("SM_C57_Mag");
		D.RoundMesh = TEXT("SM_Round_556");
		D.CaseMesh = TEXT("SM_Case_556");
		D.MagSeat = FVector(13.0948, 0.0, -3.0);
		D.MagRounds.Add(FVector(-0.3548, -0.42, 11.24));
		D.MagRounds.Add(FVector(-0.3548, 0.47, 10.7615));
		D.MagRounds.Add(FVector(-0.3548, -0.47, 10.283));
		D.MagRounds.Add(FVector(-0.3548, 0.47, 9.8045));
		D.MagRounds.Add(FVector(-0.3548, -0.47, 9.326));
		D.MagRounds.Add(FVector(-0.3548, 0.47, 8.8475));
		D.MagRounds.Add(FVector(-0.3548, -0.47, 8.369));
		D.MagRounds.Add(FVector(-0.3548, 0.47, 7.8905));
		D.MagRounds.Add(FVector(-0.3548, -0.47, 7.412));
		D.MagRounds.Add(FVector(-0.3548, 0.47, 6.9335));
		D.MagRounds.Add(FVector(-0.3548, -0.47, 6.455));
		D.MagRounds.Add(FVector(-0.3548, 0.47, 5.9765));
		D.MagRounds.Add(FVector(-0.3548, -0.47, 5.498));
		D.MagRounds.Add(FVector(-0.3548, 0.47, 5.0195));
		D.MagRounds.Add(FVector(-0.3547, -0.47, 4.541));
		D.MagRounds.Add(FVector(-0.3499, 0.47, 4.0625));
		D.MagRounds.Add(FVector(-0.3376, -0.47, 3.584));
		D.MagRounds.Add(FVector(-0.3175, 0.47, 3.1055));
		D.MagRounds.Add(FVector(-0.2898, -0.47, 2.627));
		D.MagRounds.Add(FVector(-0.2544, 0.47, 2.1485));
		D.MagRounds.Add(FVector(-0.2113, -0.47, 1.67));
		D.MagRounds.Add(FVector(-0.1605, 0.47, 1.1915));
		D.MagRounds.Add(FVector(-0.1019, -0.47, 0.713));
		D.MagRounds.Add(FVector(-0.0354, 0.47, 0.2345));
		D.MagRounds.Add(FVector(0.0389, -0.47, -0.244));
		D.MagRounds.Add(FVector(0.1212, 0.47, -0.7225));
		D.MagRounds.Add(FVector(0.2114, -0.47, -1.201));
		D.MagRounds.Add(FVector(0.3098, 0.47, -1.6795));
		D.MagRounds.Add(FVector(0.4163, -0.47, -2.158));
		D.MagRounds.Add(FVector(0.5311, 0.47, -2.6365));
		return D;
	}

	FTWWeaponDef TWDefs_Weapon_S12()
	{
		FTWWeaponDef D;
		D.Kind = ETWItemKind::Gun;
		FTWModelDef& M = D.Model;
		M.Id = TEXT("S12");
		M.DisplayJa = TEXT("S12 ストームゲート");
		TWDefs_Part(M, TEXT("Receiver"), TEXT("SM_S12_Receiver"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Pump"), TEXT("SM_S12_Pump"), INDEX_NONE, FVector(37.5, 0.0, 6.5), ETWMotion::Translate, FVector(-1.0, 0.0, 0.0), 0.0, 8.6);
		TWDefs_Part(M, TEXT("Bolt"), TEXT("SM_S12_Bolt"), INDEX_NONE, FVector(17.6, 0.0, 9.9), ETWMotion::Translate, FVector(-1.0, 0.0, 0.0), 0.0, 8.6);
		TWDefs_Part(M, TEXT("Lifter"), TEXT("SM_S12_Lifter"), INDEX_NONE, FVector(10.75, 0.0, 6.35), ETWMotion::Rotate, FVector(0.0, -1.0, 0.0), 0.0, 18.0);
		TWDefs_Part(M, TEXT("Trigger"), TEXT("SM_S12_Trigger"), INDEX_NONE, FVector(5.5, 0.0, 6.3), ETWMotion::Rotate, FVector(0.0, 1.0, 0.0), 0.0, 12.0);
		TWDefs_Part(M, TEXT("Safety"), TEXT("SM_S12_Safety"), INDEX_NONE, FVector(10.15, 0.0, 4.66), ETWMotion::Translate, FVector(0.0, 1.0, 0.0), 0.0, 0.45);
		TWDefs_Part(M, TEXT("Saddle1"), TEXT("SM_Shell_12g"), INDEX_NONE, FVector(17.75, -3.2, 9.36), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Saddle2"), TEXT("SM_Shell_12g"), INDEX_NONE, FVector(11.55, -3.2, 9.36), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Saddle3"), TEXT("SM_Shell_12g"), INDEX_NONE, FVector(17.75, -3.2, 6.86), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Saddle4"), TEXT("SM_Shell_12g"), INDEX_NONE, FVector(11.55, -3.2, 6.86), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Point(M, TEXT("muzzle"), FVector(64.6, 0.0, 9.9));
		TWDefs_Point(M, TEXT("muzzle_dir"), FVector(1.0, 0.0, 0.0));
		TWDefs_Point(M, TEXT("eject"), FVector(15.0, 1.75, 9.95));
		TWDefs_Point(M, TEXT("eject_dir"), FVector(-0.16035, 0.8619, 0.48106));
		TWDefs_Point(M, TEXT("sight_rear"), FVector(4.65, 0.0, 12.9));
		TWDefs_Point(M, TEXT("sight_front"), FVector(62.62, 0.0, 12.9));
		TWDefs_Point(M, TEXT("support"), FVector(37.5, 0.0, 6.5));
		TWDefs_Point(M, TEXT("rack"), FVector(37.5, 0.0, 6.5));
		TWDefs_Point(M, TEXT("magwell"), FVector(16.6, 0.0, 5.6));
		TWDefs_Point(M, TEXT("magwell_dir"), FVector(0.41906, 0.0, 0.90796));
		TWDefs_Point(M, TEXT("loadport"), FVector(16.6, 0.0, 5.6));
		TWDefs_Point(M, TEXT("loadport_dir"), FVector(0.41906, 0.0, 0.90796));
		TWDefs_Point(M, TEXT("chamber"), FVector(20.45, 0.0, 9.9));
		TWDefs_Point(M, TEXT("trigger"), FVector(5.6, 0.0, 3.6));
		TWDefs_Point(M, TEXT("grip"), FVector(0.0, 0.0, 0.0));
		TWDefs_Point(M, TEXT("butt"), FVector(-27.4, 0.0, 3.0));
		TWDefs_Point(M, TEXT("sling_front"), FVector(56.3, -2.2, 4.8));
		TWDefs_Point(M, TEXT("sling_rear"), FVector(-19.05, 0.0, -3.0));
		D.Gun.Action = ETWAction::Pump;
		D.Gun.Capacity = 6;
		D.Gun.Rpm = 240.0;
		D.Gun.ActionTravel = 8.6;
		D.Gun.LockPos = 8.6;
		D.Gun.Damage = 14.0;
		D.Gun.WeakMul = 1.5;
		D.Gun.Pellets = 9;
		D.Gun.Spread = 2.6;
		D.Gun.FalloffStart = 900.0;
		D.Gun.FalloffEnd = 3200.0;
		D.Gun.FalloffMin = 0.2;
		D.Gun.Range = 9000.0;
		D.Gun.Impulse = 140.0;
		D.Gun.KickBack = 3.4;
		D.Gun.KickPitch = 9.5;
		D.Gun.KickYaw = 1.8;
		D.Gun.KickRoll = 1.6;
		D.Gun.TwoHandMul = 0.5;
		D.Gun.Recover = 11.0;
		D.SpareRounds = 36;
		D.FireSound = TEXT("S_S12_Fire");
		D.BackSound = TEXT("S_PumpBack");
		D.ForwardSound = TEXT("S_PumpFwd");
		D.FireVolume = 1.0f;
		D.MuzzleScale = 1.6f;
		D.MagMesh = TEXT("");
		D.RoundMesh = TEXT("SM_Shell_12g");
		D.CaseMesh = TEXT("SM_Shell_12g_Spent");
		D.MagSeat = FVector(16.6, 0.0, 5.6);
		return D;
	}

	FTWWeaponDef TWDefs_Weapon_R44()
	{
		FTWWeaponDef D;
		D.Kind = ETWItemKind::Gun;
		FTWModelDef& M = D.Model;
		M.Id = TEXT("R44");
		M.DisplayJa = TEXT("R44 アンカー");
		TWDefs_Part(M, TEXT("Frame"), TEXT("SM_R44_Frame"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Crane"), TEXT("SM_R44_Crane"), 0, FVector(9.7, -0.25, 5.06), ETWMotion::Rotate, FVector(1.0, 0.0, 0.0), 0.0, 82.0);
		TWDefs_Part(M, TEXT("Hammer"), TEXT("SM_R44_Hammer"), 0, FVector(1.85, 0.0, 5.95), ETWMotion::Rotate, FVector(0.0, -1.0, 0.0), 0.0, 42.0);
		TWDefs_Part(M, TEXT("Trigger"), TEXT("SM_R44_Trigger"), 0, FVector(4.75, 0.0, 5.08), ETWMotion::Rotate, FVector(0.0, 1.0, 0.0), 0.0, 22.0);
		TWDefs_Part(M, TEXT("Latch"), TEXT("SM_R44_Latch"), 0, FVector(2.0, -0.82, 7.58), ETWMotion::Translate, FVector(1.0, 0.0, 0.0), 0.0, 0.3);
		TWDefs_Part(M, TEXT("Cylinder"), TEXT("SM_R44_Cylinder"), 1, FVector(-5.28, 0.25, 2.68), ETWMotion::Rotate, FVector(1.0, 0.0, 0.0), 0.0, 360.0);
		TWDefs_Part(M, TEXT("Ejector"), TEXT("SM_R44_Ejector"), 5, FVector(0.0, 0.0, 0.0), ETWMotion::Translate, FVector(-1.0, 0.0, 0.0), 0.0, 2.6);
		TWDefs_Point(M, TEXT("muzzle"), FVector(23.76, 0.0, 9.12));
		TWDefs_Point(M, TEXT("eject"), FVector(4.272, -2.869, 5.681));
		TWDefs_Point(M, TEXT("eject_dir"), FVector(-1.0, 0.0, 0.0));
		TWDefs_Point(M, TEXT("sight_rear"), FVector(2.32, 0.0, 11.45));
		TWDefs_Point(M, TEXT("sight_front"), FVector(22.46, 0.0, 11.45));
		TWDefs_Point(M, TEXT("support"), FVector(1.6, -1.0, -1.6));
		TWDefs_Point(M, TEXT("rack"), FVector(-0.45, 0.0, 9.4));
		TWDefs_Point(M, TEXT("magwell"), FVector(4.272, -2.869, 5.681));
		TWDefs_Point(M, TEXT("magwell_dir"), FVector(1.0, 0.0, 0.0));
		TWDefs_Point(M, TEXT("chamber"), FVector(4.272, 0.0, 9.12));
		TWDefs_Point(M, TEXT("chamber0"), FVector(-0.148, 0.0, 1.38));
		TWDefs_Point(M, TEXT("chamber1"), FVector(-0.148, 1.195, 0.69));
		TWDefs_Point(M, TEXT("chamber2"), FVector(-0.148, 1.195, -0.69));
		TWDefs_Point(M, TEXT("chamber3"), FVector(-0.148, 0.0, -1.38));
		TWDefs_Point(M, TEXT("chamber4"), FVector(-0.148, -1.195, -0.69));
		TWDefs_Point(M, TEXT("chamber5"), FVector(-0.148, -1.195, 0.69));
		TWDefs_Point(M, TEXT("chamber_dir"), FVector(1.0, 0.0, 0.0));
		TWDefs_Point(M, TEXT("trigger"), FVector(5.6, 0.0, 3.6));
		TWDefs_Point(M, TEXT("web"), FVector(-2.6, 0.0, 4.2));
		TWDefs_Point(M, TEXT("latch_thumb"), FVector(1.4, -1.42, 7.58));
		TWDefs_Point(M, TEXT("ejector_tip"), FVector(9.53, 0.0, 0.0));
		TWDefs_Point(M, TEXT("lanyard"), FVector(-4.209, 0.0, -6.728));
		TWDefs_Point(M, TEXT("mag_knob"), FVector(-1.58, 0.0, 0.0));
		D.Gun.Action = ETWAction::Revolver;
		D.Gun.Capacity = 6;
		D.Gun.Rpm = 300.0;
		D.Gun.Damage = 110.0;
		D.Gun.WeakMul = 2.5;
		D.Gun.Pellets = 1;
		D.Gun.Spread = 0.1;
		D.Gun.FalloffStart = 3500.0;
		D.Gun.FalloffEnd = 9000.0;
		D.Gun.FalloffMin = 0.55;
		D.Gun.Impulse = 520.0;
		D.Gun.KickBack = 2.4;
		D.Gun.KickPitch = 11.0;
		D.Gun.KickYaw = 1.8;
		D.Gun.KickRoll = 1.8;
		D.Gun.TwoHandMul = 0.5;
		D.Gun.Recover = 11.0;
		D.SpareRounds = 36;
		D.FireSound = TEXT("S_R44_Fire");
		D.BackSound = TEXT("");
		D.ForwardSound = TEXT("");
		D.FireVolume = 1.0f;
		D.MuzzleScale = 1.35f;
		D.MagMesh = TEXT("SM_R44_Loader");
		D.RoundMesh = TEXT("SM_Round_44");
		D.CaseMesh = TEXT("SM_Case_44");
		D.MagSeat = FVector(-0.148, 0.0, 0.0);
		D.MagRounds.Add(FVector(0.0, 0.0, 1.38));
		D.MagRounds.Add(FVector(0.0, 1.195, 0.69));
		D.MagRounds.Add(FVector(0.0, 1.195, -0.69));
		D.MagRounds.Add(FVector(0.0, 0.0, -1.38));
		D.MagRounds.Add(FVector(0.0, -1.195, -0.69));
		D.MagRounds.Add(FVector(0.0, -1.195, 0.69));
		return D;
	}

	FTWWeaponDef TWDefs_Weapon_H5()
	{
		FTWWeaponDef D;
		D.Kind = ETWItemKind::Gun;
		FTWModelDef& M = D.Model;
		M.Id = TEXT("H5");
		M.DisplayJa = TEXT("H5 ハミングバード");
		TWDefs_Part(M, TEXT("Frame"), TEXT("SM_H5_Frame"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Slide"), TEXT("SM_H5_Slide"), INDEX_NONE, FVector(0.0, 0.0, 6.9), ETWMotion::Translate, FVector(-1.0, 0.0, 0.0), 0.0, 3.2);
		TWDefs_Part(M, TEXT("Trigger"), TEXT("SM_H5_Trigger"), INDEX_NONE, FVector(5.12, 0.0, 4.53), ETWMotion::Rotate, FVector(0.0, 1.0, 0.0), 0.0, 14.0);
		TWDefs_Part(M, TEXT("SlideStop"), TEXT("SM_H5_SlideStop"), INDEX_NONE, FVector(5.12, 0.0, 4.53), ETWMotion::Rotate, FVector(0.0, 1.0, 0.0), 0.0, 4.5);
		TWDefs_Part(M, TEXT("MagRelease"), TEXT("SM_H5_MagRelease"), INDEX_NONE, FVector(3.74, 0.0, 2.62), ETWMotion::Translate, FVector(0.0, 1.0, 0.0), 0.0, 0.15);
		TWDefs_Part(M, TEXT("Selector"), TEXT("SM_H5_Selector"), INDEX_NONE, FVector(4.75, 0.0, 5.5), ETWMotion::Translate, FVector(1.0, 0.0, 0.0), 0.0, 1.2);
		TWDefs_Part(M, TEXT("Sight"), TEXT("SM_H5_Sight"), INDEX_NONE, FVector(1.8, 0.0, 7.5), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Glow"), TEXT("SM_H5_Glow"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Lens"), TEXT("SM_H5_Lens"), 6, FVector(1.2, 0.0, 3.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Point(M, TEXT("muzzle"), FVector(22.4, 0.0, 6.9));
		TWDefs_Point(M, TEXT("muzzle_dir"), FVector(1.0, 0.0, 0.0));
		TWDefs_Point(M, TEXT("eject"), FVector(5.8, 1.3, 7.45));
		TWDefs_Point(M, TEXT("eject_dir"), FVector(-0.18024, 0.80108, 0.57077));
		TWDefs_Point(M, TEXT("sight_rear"), FVector(0.0, 0.0, 10.5));
		TWDefs_Point(M, TEXT("sight_front"), FVector(20.0, 0.0, 10.5));
		TWDefs_Point(M, TEXT("reflex_center"), FVector(3.0, 0.0, 10.5));
		TWDefs_Point(M, TEXT("reflex_normal"), FVector(-1.0, 0.0, 0.0));
		TWDefs_Point(M, TEXT("reflex_half_size"), FVector(1.4, 1.1, 0.0));
		TWDefs_Point(M, TEXT("support"), FVector(3.4, 0.0, -0.4));
		TWDefs_Point(M, TEXT("rack"), FVector(-3.3, 0.0, 7.45));
		TWDefs_Point(M, TEXT("magwell"), FVector(-1.3846, 0.0, -5.4));
		TWDefs_Point(M, TEXT("magwell_dir"), FVector(0.30902, 0.0, 0.95106));
		TWDefs_Point(M, TEXT("chamber"), FVector(5.875, 0.0, 6.9));
		TWDefs_Point(M, TEXT("trigger"), FVector(5.6, 0.0, 3.6));
		TWDefs_Point(M, TEXT("grip"), FVector(0.0, 0.0, 0.0));
		TWDefs_Point(M, TEXT("seeker"), FVector(15.93, 0.0, 3.98));
		TWDefs_Point(M, TEXT("seeker_dir"), FVector(1.0, 0.0, 0.0));
		TWDefs_Point(M, TEXT("mag_top"), FVector(1.8196, 0.0, 5.6));
		TWDefs_Point(M, TEXT("mag_bottom"), FVector(-4.0528, 0.0, -11.95));
		D.Gun.Action = ETWAction::Striker;
		D.Gun.Capacity = 40;
		D.Gun.bHasAuto = true;
		D.Gun.Rpm = 1080.0;
		D.Gun.CycleTime = 0.044;
		D.Gun.ActionTravel = 3.2;
		D.Gun.LockPos = 3.0;
		D.Gun.Damage = 13.0;
		D.Gun.WeakMul = 1.8;
		D.Gun.Pellets = 1;
		D.Gun.Spread = 0.55;
		D.Gun.FalloffStart = 3000.0;
		D.Gun.FalloffEnd = 8000.0;
		D.Gun.FalloffMin = 0.5;
		D.Gun.Impulse = 90.0;
		D.Gun.SmartAngle = 5.0;
		D.Gun.SmartRange = 4500.0;
		D.Gun.bCaseless = true;
		D.Gun.KickBack = 0.55;
		D.Gun.KickPitch = 1.05;
		D.Gun.KickYaw = 0.65;
		D.Gun.KickRoll = 0.5;
		D.Gun.TwoHandMul = 0.4;
		D.Gun.Recover = 24.0;
		D.SpareRounds = 240;
		D.FireSound = TEXT("S_H5_Fire");
		D.BackSound = TEXT("S_SlideBack");
		D.ForwardSound = TEXT("S_SlideFwd");
		D.FireVolume = 0.75f;
		D.MuzzleScale = 0.55f;
		D.MagMesh = TEXT("SM_H5_Mag");
		D.RoundMesh = TEXT("SM_Round_47");
		D.CaseMesh = TEXT("");
		D.MagSeat = FVector(0.37, 0.0, 0.0);
		D.MagRounds.Add(FVector(1.6701, -0.42, 5.14));
		D.MagRounds.Add(FVector(1.6701, 0.42, 5.14));
		D.MagRounds.Add(FVector(1.4102, -0.42, 4.34));
		D.MagRounds.Add(FVector(1.4102, 0.42, 4.34));
		D.MagRounds.Add(FVector(1.1502, -0.42, 3.54));
		D.MagRounds.Add(FVector(1.1502, 0.42, 3.54));
		D.MagRounds.Add(FVector(0.8903, -0.42, 2.74));
		D.MagRounds.Add(FVector(0.8903, 0.42, 2.74));
		D.MagRounds.Add(FVector(0.6303, -0.42, 1.94));
		D.MagRounds.Add(FVector(0.6303, 0.42, 1.94));
		D.MagRounds.Add(FVector(0.3704, -0.42, 1.14));
		D.MagRounds.Add(FVector(0.3704, 0.42, 1.14));
		D.MagRounds.Add(FVector(0.1105, -0.42, 0.34));
		D.MagRounds.Add(FVector(0.1105, 0.42, 0.34));
		D.MagRounds.Add(FVector(-0.1495, -0.42, -0.46));
		D.MagRounds.Add(FVector(-0.1495, 0.42, -0.46));
		D.MagRounds.Add(FVector(-0.4094, -0.42, -1.26));
		D.MagRounds.Add(FVector(-0.4094, 0.42, -1.26));
		D.MagRounds.Add(FVector(-0.6693, -0.42, -2.06));
		D.MagRounds.Add(FVector(-0.6693, 0.42, -2.06));
		D.MagRounds.Add(FVector(-0.9293, -0.42, -2.86));
		D.MagRounds.Add(FVector(-0.9293, 0.42, -2.86));
		D.MagRounds.Add(FVector(-1.1892, -0.42, -3.66));
		D.MagRounds.Add(FVector(-1.1892, 0.42, -3.66));
		D.MagRounds.Add(FVector(-1.4491, -0.42, -4.46));
		D.MagRounds.Add(FVector(-1.4491, 0.42, -4.46));
		D.MagRounds.Add(FVector(-1.7091, -0.42, -5.26));
		D.MagRounds.Add(FVector(-1.7091, 0.42, -5.26));
		D.MagRounds.Add(FVector(-1.969, -0.42, -6.06));
		D.MagRounds.Add(FVector(-1.969, 0.42, -6.06));
		D.MagRounds.Add(FVector(-2.229, -0.42, -6.86));
		D.MagRounds.Add(FVector(-2.229, 0.42, -6.86));
		D.MagRounds.Add(FVector(-2.4889, -0.42, -7.66));
		D.MagRounds.Add(FVector(-2.4889, 0.42, -7.66));
		D.MagRounds.Add(FVector(-2.7488, -0.42, -8.46));
		D.MagRounds.Add(FVector(-2.7488, 0.42, -8.46));
		D.MagRounds.Add(FVector(-3.0088, -0.42, -9.26));
		D.MagRounds.Add(FVector(-3.0088, 0.42, -9.26));
		D.MagRounds.Add(FVector(-3.2687, -0.42, -10.06));
		D.MagRounds.Add(FVector(-3.2687, 0.42, -10.06));
		return D;
	}

	FTWWeaponDef TWDefs_Weapon_L8()
	{
		FTWWeaponDef D;
		D.Kind = ETWItemKind::Gun;
		FTWModelDef& M = D.Model;
		M.Id = TEXT("L8");
		M.DisplayJa = TEXT("L8 サンダーヘッド");
		TWDefs_Part(M, TEXT("Receiver"), TEXT("SM_L8_Receiver"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("BoltCarrier"), TEXT("SM_L8_BoltCarrier"), INDEX_NONE, FVector(15.0, 0.0, 9.8), ETWMotion::Translate, FVector(-1.0, 0.0, 0.0), 0.0, 7.0);
		TWDefs_Part(M, TEXT("ChargingHandle"), TEXT("SM_L8_ChargingHandle"), INDEX_NONE, FVector(17.6, 0.0, 13.9), ETWMotion::Translate, FVector(-1.0, 0.0, 0.0), 0.0, 7.0);
		TWDefs_Part(M, TEXT("Trigger"), TEXT("SM_L8_Trigger"), INDEX_NONE, FVector(5.15, 0.0, 6.15), ETWMotion::Rotate, FVector(0.0, 1.0, 0.0), 0.0, 11.0);
		TWDefs_Part(M, TEXT("BoltCatch"), TEXT("SM_L8_BoltCatch"), INDEX_NONE, FVector(7.35, -1.52, 7.55), ETWMotion::Rotate, FVector(-1.0, 0.0, 0.0), 0.0, 9.0);
		TWDefs_Part(M, TEXT("MagRelease"), TEXT("SM_L8_MagRelease"), INDEX_NONE, FVector(7.45, 0.0, 5.72), ETWMotion::Translate, FVector(0.0, -1.0, 0.0), 0.0, 0.22);
		TWDefs_Part(M, TEXT("Sight"), TEXT("SM_L8_Sight"), INDEX_NONE, FVector(5.1, 0.0, 13.5), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Glow"), TEXT("SM_L8_Glow"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Lens"), TEXT("SM_L8_Lens"), 6, FVector(1.2, 0.0, 3.85), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Point(M, TEXT("muzzle"), FVector(61.0, 0.0, 9.8));
		TWDefs_Point(M, TEXT("muzzle_dir"), FVector(1.0, 0.0, 0.0));
		TWDefs_Point(M, TEXT("eject"), FVector(12.3, 2.2, 9.9));
		TWDefs_Point(M, TEXT("eject_dir"), FVector(-0.20007, 0.88031, 0.43015));
		TWDefs_Point(M, TEXT("sight_rear"), FVector(2.0, 0.0, 17.35));
		TWDefs_Point(M, TEXT("sight_front"), FVector(54.0, 0.0, 17.35));
		TWDefs_Point(M, TEXT("reflex_center"), FVector(6.3, 0.0, 17.35));
		TWDefs_Point(M, TEXT("reflex_normal"), FVector(-1.0, 0.0, 0.0));
		TWDefs_Point(M, TEXT("reflex_half_size"), FVector(1.66, 1.24, 0.0));
		TWDefs_Point(M, TEXT("support"), FVector(29.0, 0.0, 6.35));
		TWDefs_Point(M, TEXT("foregrip"), FVector(35.3, 0.0, 5.0));
		TWDefs_Point(M, TEXT("rack"), FVector(17.0, 0.0, 13.9));
		TWDefs_Point(M, TEXT("magwell"), FVector(12.74, 0.0, 2.2));
		TWDefs_Point(M, TEXT("magwell_dir"), FVector(0.0, 0.0, 1.0));
		TWDefs_Point(M, TEXT("chamber"), FVector(17.2, 0.0, 9.8));
		TWDefs_Point(M, TEXT("trigger"), FVector(5.6, 0.0, 3.6));
		TWDefs_Point(M, TEXT("grip"), FVector(0.0, 0.0, 0.0));
		TWDefs_Point(M, TEXT("stock"), FVector(-27.0, 0.0, 7.6));
		TWDefs_Point(M, TEXT("sling"), FVector(-4.3, -2.35, 9.0));
		TWDefs_Point(M, TEXT("coil_first"), FVector(24.0, 0.0, 9.8));
		TWDefs_Point(M, TEXT("coil_last"), FVector(52.2, 0.0, 9.8));
		TWDefs_Point(M, TEXT("mag_top"), FVector(0.0, 0.0, 10.62));
		TWDefs_Point(M, TEXT("mag_bottom"), FVector(0.0, 0.0, -5.0));
		D.Gun.Action = ETWAction::Gas;
		D.Gun.Capacity = 6;
		D.Gun.Rpm = 110.0;
		D.Gun.CycleTime = 0.2;
		D.Gun.ActionTravel = 7.0;
		D.Gun.LockPos = 6.6;
		D.Gun.Damage = 210.0;
		D.Gun.WeakMul = 2.0;
		D.Gun.Pellets = 1;
		D.Gun.Spread = 0.02;
		D.Gun.FalloffStart = 20000.0;
		D.Gun.FalloffEnd = 20001.0;
		D.Gun.FalloffMin = 1.0;
		D.Gun.Impulse = 900.0;
		D.Gun.ChargeTime = 0.38;
		D.Gun.Pierce = 4;
		D.Gun.PierceMul = 0.75;
		D.Gun.KickBack = 5.2;
		D.Gun.KickPitch = 12.5;
		D.Gun.KickYaw = 1.4;
		D.Gun.KickRoll = 2.2;
		D.Gun.TwoHandMul = 0.62;
		D.Gun.Recover = 8.0;
		D.SpareRounds = 36;
		D.FireSound = TEXT("S_L8_Fire");
		D.BackSound = TEXT("S_BoltBack");
		D.ForwardSound = TEXT("S_BoltFwd");
		D.FireVolume = 1.0f;
		D.MuzzleScale = 1.5f;
		D.MagMesh = TEXT("SM_L8_Mag");
		D.RoundMesh = TEXT("SM_L8_Slug");
		D.CaseMesh = TEXT("SM_L8_SlugSpent");
		D.MagSeat = FVector(12.74, 0.0, -2.6);
		D.MagRounds.Add(FVector(-0.35, 0.0, 10.22));
		D.MagRounds.Add(FVector(-0.35, 0.0, 8.96));
		D.MagRounds.Add(FVector(-0.35, 0.0, 7.7));
		D.MagRounds.Add(FVector(-0.35, 0.0, 6.44));
		D.MagRounds.Add(FVector(-0.35, 0.0, 5.18));
		D.MagRounds.Add(FVector(-0.35, 0.0, 3.92));
		return D;
	}

	FTWWeaponDef TWDefs_Weapon_K1()
	{
		FTWWeaponDef D;
		D.Kind = ETWItemKind::Knife;
		FTWModelDef& M = D.Model;
		M.Id = TEXT("K1");
		M.DisplayJa = TEXT("K1 リガー");
		TWDefs_Part(M, TEXT("Body"), TEXT("SM_K1"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Point(M, TEXT("tip"), FVector(6.796, 0.0, 19.135));
		TWDefs_Point(M, TEXT("blade_dir"), FVector(0.309, 0.0, 0.951));
		TWDefs_Point(M, TEXT("edge_dir"), FVector(0.982, 0.0, -0.187));
		TWDefs_Point(M, TEXT("support"), FVector(-0.927, 0.0, -2.853));
		TWDefs_Point(M, TEXT("grip_axis"), FVector(0.309, 0.0, 0.951));
		TWDefs_Point(M, TEXT("lanyard"), FVector(-2.333, 0.0, -7.18));
		TWDefs_Point(M, TEXT("spine_notch"), FVector(1.326, 0.0, 8.611));
		TWDefs_Point(M, TEXT("belt"), FVector(1.545, 0.95, 4.755));
		D.BladeDamage = 95.0;
		D.Edge.Add(FVector(3.406, 0.0, 5.307));
		D.Edge.Add(FVector(3.994, 0.0, 7.114));
		D.Edge.Add(FVector(4.631, 0.0, 9.009));
		D.Edge.Add(FVector(5.287, 0.0, 10.899));
		D.Edge.Add(FVector(6.066, 0.0, 13.169));
		D.Edge.Add(FVector(6.418, 0.0, 14.316));
		D.Edge.Add(FVector(6.641, 0.0, 15.295));
		D.Edge.Add(FVector(6.777, 0.0, 16.198));
		D.Edge.Add(FVector(6.827, 0.0, 17.128));
		D.Edge.Add(FVector(6.846, 0.0, 17.963));
		D.Edge.Add(FVector(6.836, 0.0, 18.597));
		D.Edge.Add(FVector(6.796, 0.0, 19.135));
		return D;
	}

	FTWWeaponDef TWDefs_Weapon_K2()
	{
		FTWWeaponDef D;
		D.Kind = ETWItemKind::Knife;
		FTWModelDef& M = D.Model;
		M.Id = TEXT("K2");
		M.DisplayJa = TEXT("K2 ギャフ");
		TWDefs_Part(M, TEXT("Body"), TEXT("SM_K2"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Point(M, TEXT("tip"), FVector(7.206, 0.0, 8.814));
		TWDefs_Point(M, TEXT("blade_dir"), FVector(0.309, 0.0, 0.951));
		TWDefs_Point(M, TEXT("edge_dir"), FVector(0.602, 0.0, -0.799));
		TWDefs_Point(M, TEXT("support"), FVector(-0.927, 0.0, -2.853));
		TWDefs_Point(M, TEXT("grip_axis"), FVector(0.309, 0.0, 0.951));
		TWDefs_Point(M, TEXT("ring"), FVector(-1.823, 0.0, -6.0));
		TWDefs_Point(M, TEXT("tip_dir"), FVector(0.789, 0.0, -0.614));
		D.BladeDamage = 70.0;
		D.Edge.Add(FVector(2.705, 0.0, 4.378));
		D.Edge.Add(FVector(2.755, 0.0, 4.882));
		D.Edge.Add(FVector(2.834, 0.0, 5.388));
		D.Edge.Add(FVector(2.991, 0.0, 5.939));
		D.Edge.Add(FVector(3.217, 0.0, 6.472));
		D.Edge.Add(FVector(3.526, 0.0, 6.965));
		D.Edge.Add(FVector(3.9, 0.0, 7.407));
		D.Edge.Add(FVector(4.319, 0.0, 7.767));
		D.Edge.Add(FVector(4.777, 0.0, 8.068));
		D.Edge.Add(FVector(5.248, 0.0, 8.307));
		D.Edge.Add(FVector(5.725, 0.0, 8.496));
		D.Edge.Add(FVector(6.137, 0.0, 8.63));
		D.Edge.Add(FVector(6.536, 0.0, 8.727));
		D.Edge.Add(FVector(6.878, 0.0, 8.772));
		D.Edge.Add(FVector(7.213, 0.0, 8.801));
		return D;
	}

	FTWWeaponDef TWDefs_Weapon_T1()
	{
		FTWWeaponDef D;
		D.Kind = ETWItemKind::Knife;
		FTWModelDef& M = D.Model;
		M.Id = TEXT("T1");
		M.DisplayJa = TEXT("T1 ツバメ");
		TWDefs_Part(M, TEXT("Body"), TEXT("SM_T1"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Glow"), TEXT("SM_T1_Glow"), 0, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Point(M, TEXT("tip"), FVector(16.226, 0.0, 61.912));
		TWDefs_Point(M, TEXT("blade_dir"), FVector(0.254, 0.0, 0.967));
		TWDefs_Point(M, TEXT("edge_dir"), FVector(0.967, 0.0, -0.254));
		TWDefs_Point(M, TEXT("support"), FVector(-3.77, 0.0, -11.602));
		TWDefs_Point(M, TEXT("grip_axis"), FVector(0.309, 0.0, 0.951));
		TWDefs_Point(M, TEXT("guard"), FVector(1.514, 0.0, 4.66));
		TWDefs_Point(M, TEXT("pommel"), FVector(-5.995, 0.0, -18.449));
		TWDefs_Point(M, TEXT("blade_root"), FVector(3.493, 0.0, 10.851));
		TWDefs_Point(M, TEXT("edge_mid"), FVector(12.08, 0.0, 36.028));
		TWDefs_Point(M, TEXT("belt"), FVector(5.666, 0.0, 29.701));
		TWDefs_Point(M, TEXT("belt_dir"), FVector(-0.951, 0.0, 0.309));
		D.BladeDamage = 120.0;
		D.Edge.Add(FVector(4.909, 0.0, 10.391));
		D.Edge.Add(FVector(6.254, 0.0, 14.79));
		D.Edge.Add(FVector(7.67, 0.0, 19.587));
		D.Edge.Add(FVector(9.035, 0.0, 24.401));
		D.Edge.Add(FVector(10.348, 0.0, 29.231));
		D.Edge.Add(FVector(11.613, 0.0, 34.077));
		D.Edge.Add(FVector(12.828, 0.0, 38.939));
		D.Edge.Add(FVector(13.987, 0.0, 43.82));
		D.Edge.Add(FVector(15.098, 0.0, 48.716));
		D.Edge.Add(FVector(16.058, 0.0, 53.135));
		D.Edge.Add(FVector(16.295, 0.0, 54.846));
		D.Edge.Add(FVector(16.369, 0.0, 56.293));
		D.Edge.Add(FVector(16.392, 0.0, 57.758));
		D.Edge.Add(FVector(16.373, 0.0, 59.236));
		D.Edge.Add(FVector(16.329, 0.0, 60.512));
		D.Edge.Add(FVector(16.279, 0.0, 61.369));
		D.Edge.Add(FVector(16.236, 0.0, 61.909));
		return D;
	}

	FTWWeaponDef TWDefs_Weapon_G3()
	{
		FTWWeaponDef D;
		D.Kind = ETWItemKind::Grenade;
		FTWModelDef& M = D.Model;
		M.Id = TEXT("G3");
		M.DisplayJa = TEXT("G3 サージ");
		TWDefs_Part(M, TEXT("Body"), TEXT("SM_G3_Body"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Lever"), TEXT("SM_G3_Lever"), 0, FVector(2.545, 0.0, 4.661), ETWMotion::Rotate, FVector(0.0, 1.0, 0.0), 0.0, 95.0);
		TWDefs_Part(M, TEXT("Pin"), TEXT("SM_G3_Pin"), 0, FVector(1.252, 0.0, 4.24), ETWMotion::Translate, FVector(0.0, -1.0, 0.0), 0.0, 2.6);
		TWDefs_Point(M, TEXT("center"), FVector(0.0, 0.0, 0.0));
		TWDefs_Point(M, TEXT("up"), FVector(0.309, 0.0, 0.951));
		TWDefs_Point(M, TEXT("pin_ring"), FVector(0.828, -2.0, 2.938));
		TWDefs_Point(M, TEXT("pin_dir"), FVector(0.0, -1.0, 0.0));
		TWDefs_Point(M, TEXT("vent"), FVector(1.545, 0.0, 4.755));
		TWDefs_Point(M, TEXT("support"), FVector(0.0, 0.0, 0.0));
		D.BlastDamage = 180.0;
		D.BlastRadius = 620.0;
		D.Fuse = 2.6;
		return D;
	}

	FTWWeaponDef TWDefs_Weapon_V4()
	{
		FTWWeaponDef D;
		D.Kind = ETWItemKind::Grenade;
		FTWModelDef& M = D.Model;
		M.Id = TEXT("V4");
		M.DisplayJa = TEXT("V4 ボルテックス");
		TWDefs_Part(M, TEXT("Body"), TEXT("SM_V4_Body"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Lever"), TEXT("SM_V4_Lever"), 0, FVector(2.545, 0.0, 4.661), ETWMotion::Rotate, FVector(0.0, 1.0, 0.0), 0.0, 95.0);
		TWDefs_Part(M, TEXT("Pin"), TEXT("SM_V4_Pin"), 0, FVector(1.252, 0.0, 4.24), ETWMotion::Translate, FVector(0.0, -1.0, 0.0), 0.0, 2.6);
		TWDefs_Part(M, TEXT("Glow"), TEXT("SM_V4_Glow"), 0, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Point(M, TEXT("center"), FVector(-0.077, 0.0, -0.238));
		TWDefs_Point(M, TEXT("up"), FVector(0.309, 0.0, 0.951));
		TWDefs_Point(M, TEXT("pin_ring"), FVector(0.828, -2.0, 2.938));
		TWDefs_Point(M, TEXT("pin_dir"), FVector(0.0, -1.0, 0.0));
		TWDefs_Point(M, TEXT("vent"), FVector(1.545, 0.0, 4.755));
		TWDefs_Point(M, TEXT("support"), FVector(0.0, 0.0, 0.0));
		TWDefs_Point(M, TEXT("spin_axis"), FVector(0.0, 1.0, 0.0));
		D.BlastDamage = 85.0;
		D.BlastRadius = 350.0;
		D.Fuse = 1.1;
		D.PullRadius = 700.0;
		D.PullTime = 1.6;
		return D;
	}

	FTWEnemyDef TWDefs_Enemy_DRONE()
	{
		FTWEnemyDef D;
		FTWModelDef& M = D.Model;
		M.Id = TEXT("DRONE");
		M.DisplayJa = TEXT("見張り番");
		TWDefs_Part(M, TEXT("Body"), TEXT("SM_Drone_Body"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("RotorFL"), TEXT("SM_Drone_Rotor"), 0, FVector(33.5, -33.5, 5.9), ETWMotion::Rotate, FVector(0.0, 0.0, -1.0), 0.0, 360.0);
		TWDefs_Part(M, TEXT("RotorFR"), TEXT("SM_Drone_Rotor"), 0, FVector(33.5, 33.5, 5.9), ETWMotion::Rotate, FVector(0.0, 0.0, 1.0), 0.0, 360.0);
		TWDefs_Part(M, TEXT("RotorRL"), TEXT("SM_Drone_Rotor"), 0, FVector(-33.5, -33.5, 11.9), ETWMotion::Rotate, FVector(0.0, 0.0, 1.0), 0.0, 360.0);
		TWDefs_Part(M, TEXT("RotorRR"), TEXT("SM_Drone_Rotor"), 0, FVector(-33.5, 33.5, 11.9), ETWMotion::Rotate, FVector(0.0, 0.0, -1.0), 0.0, 360.0);
		TWDefs_Part(M, TEXT("Eye"), TEXT("SM_Drone_Eye"), 0, FVector(15.8, 0.0, -3.0), ETWMotion::Rotate, FVector(0.0, 0.0, -1.0), -35.0, 35.0);
		TWDefs_Part(M, TEXT("ShieldL"), TEXT("SM_Drone_Shield_L"), 0, FVector(4.3, -24.6, -8.0), ETWMotion::Rotate, FVector(0.0, 0.0, -1.0), 0.0, 70.0);
		TWDefs_Part(M, TEXT("ShieldR"), TEXT("SM_Drone_Shield_R"), 0, FVector(4.3, 24.6, -8.0), ETWMotion::Rotate, FVector(0.0, 0.0, 1.0), 0.0, 70.0);
		TWDefs_Point(M, TEXT("muzzle"), FVector(36.0, 0.0, -20.5));
		TWDefs_Point(M, TEXT("eye"), FVector(24.1, 0.0, -3.0));
		TWDefs_Point(M, TEXT("core"), FVector(-21.8, 0.0, -2.0));
		TWDefs_Point(M, TEXT("center"), FVector(0.0, 0.0, -3.0));
		TWDefs_Point(M, TEXT("gun_hub"), FVector(15.0, 0.0, -20.5));
		TWDefs_Point(M, TEXT("smoke"), FVector(0.0, 0.0, 27.0));
		TWDefs_Point(M, TEXT("muzzle_local"), FVector(36.0, 0.0, -20.5));
		TWDefs_Point(M, TEXT("eye_local"), FVector(8.3, 0.0, 0.0));
		TWDefs_Point(M, TEXT("core_local"), FVector(-21.8, 0.0, -2.0));
		TWDefs_Point(M, TEXT("center_local"), FVector(0.0, 0.0, -3.0));
		TWDefs_Point(M, TEXT("gun_hub_local"), FVector(15.0, 0.0, -20.5));
		TWDefs_Point(M, TEXT("smoke_local"), FVector(0.0, 0.0, 27.0));
		TWDefs_Weak(M, 0, FVector(-22.0, 0.0, -2.0), 12.5);
		D.Brain.Kind = ETWEnemy::Drone;
		D.Brain.Sight = 7000.0;
		D.Brain.AlertTime = 0.65;
		D.Brain.KeepNear = 700.0;
		D.Brain.KeepFar = 1900.0;
		D.Brain.AimTime = 0.6;
		D.Brain.BurstCount = 2;
		D.Brain.BurstGap = 0.18;
		D.Brain.Cooldown = 1.5;
		D.Brain.LungeRange = 1100.0;
		D.Brain.LungeTime = 0.8;
		D.Brain.BoltSpeed = 3400.0;
		D.Brain.AimError = 2.4;
		D.Brain.Speed = 700.0;
		D.Brain.HoverHeight = 420.0;
		D.Health = 60.0;
		D.BoltDamage = 8.0;
		return D;
	}

	FTWEnemyDef TWDefs_Enemy_SENTINEL()
	{
		FTWEnemyDef D;
		FTWModelDef& M = D.Model;
		M.Id = TEXT("SENTINEL");
		M.DisplayJa = TEXT("歩哨番");
		TWDefs_Part(M, TEXT("Pelvis"), TEXT("SM_Sentinel_Pelvis"), INDEX_NONE, FVector(0.0, 0.0, 118.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Torso"), TEXT("SM_Sentinel_Torso"), 0, FVector(0.0, 0.0, 18.0), ETWMotion::Rotate, FVector(0.0, 0.0, -1.0), -100.0, 100.0);
		TWDefs_Part(M, TEXT("HipL"), TEXT("SM_Sentinel_Hip_L"), 0, FVector(0.0, -36.0, 0.0), ETWMotion::Rotate, FVector(-1.0, 0.0, 0.0), -20.0, 20.0);
		TWDefs_Part(M, TEXT("ThighL"), TEXT("SM_Sentinel_Thigh_L"), 0, FVector(0.0, -36.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("HipR"), TEXT("SM_Sentinel_Hip_R"), 0, FVector(0.0, 36.0, 0.0), ETWMotion::Rotate, FVector(-1.0, 0.0, 0.0), -20.0, 20.0);
		TWDefs_Part(M, TEXT("ThighR"), TEXT("SM_Sentinel_Thigh_R"), 0, FVector(0.0, 36.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Head"), TEXT("SM_Sentinel_Head"), 1, FVector(13.5, 0.0, 73.5), ETWMotion::Rotate, FVector(0.0, 0.0, -1.0), -70.0, 70.0);
		TWDefs_Part(M, TEXT("UpperArmR"), TEXT("SM_Sentinel_UpperArm_R"), 1, FVector(0.0, 65.0, 72.0), ETWMotion::Rotate, FVector(0.0, -1.0, 0.0), -35.0, 70.0);
		TWDefs_Part(M, TEXT("UpperArmL"), TEXT("SM_Sentinel_UpperArm_L"), 1, FVector(0.0, -65.0, 72.0), ETWMotion::Rotate, FVector(0.0, -1.0, 0.0), -35.0, 70.0);
		TWDefs_Part(M, TEXT("ShinL"), TEXT("SM_Sentinel_Shin_L"), 3, FVector(0.0, 0.0, -62.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("ShinR"), TEXT("SM_Sentinel_Shin_R"), 5, FVector(0.0, 0.0, -62.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("ForeArmR"), TEXT("SM_Sentinel_ForeArm_R"), 7, FVector(0.0, 0.0, -48.3), ETWMotion::Rotate, FVector(0.0, -1.0, 0.0), -50.0, 60.0);
		TWDefs_Part(M, TEXT("ForeArmL"), TEXT("SM_Sentinel_ForeArm_L"), 8, FVector(0.0, 0.0, -48.3), ETWMotion::Rotate, FVector(0.0, -1.0, 0.0), -50.0, 60.0);
		TWDefs_Part(M, TEXT("FootL"), TEXT("SM_Sentinel_Foot_L"), 9, FVector(0.0, 0.0, -68.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("FootR"), TEXT("SM_Sentinel_Foot_R"), 10, FVector(0.0, 0.0, -68.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("BarrelR"), TEXT("SM_Sentinel_Barrel"), 11, FVector(51.24, 0.0, 0.0), ETWMotion::Translate, FVector(-1.0, 0.0, 0.0), 0.0, 14.0);
		TWDefs_Part(M, TEXT("Shield"), TEXT("SM_Sentinel_Shield"), 12, FVector(40.32, 11.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Point(M, TEXT("muzzle"), FVector(118.584, 65.0, 159.7));
		TWDefs_Point(M, TEXT("eye"), FVector(26.5, 0.0, 234.5));
		TWDefs_Point(M, TEXT("core"), FVector(-54.5, 0.0, 178.0));
		TWDefs_Point(M, TEXT("center"), FVector(0.0, 0.0, 171.0));
		TWDefs_Point(M, TEXT("smoke"), FVector(-29.0, -9.5, 262.0));
		TWDefs_Point(M, TEXT("shield"), FVector(53.32, -51.0, 154.7));
		TWDefs_Point(M, TEXT("hip_0"), FVector(0.0, -36.0, 118.0));
		TWDefs_Point(M, TEXT("foot_0"), FVector(2.0, -40.0, 16.0));
		TWDefs_Point(M, TEXT("hip_1"), FVector(0.0, 36.0, 118.0));
		TWDefs_Point(M, TEXT("foot_1"), FVector(2.0, 40.0, 16.0));
		TWDefs_Point(M, TEXT("muzzle_local"), FVector(67.344, 0.0, 0.0));
		TWDefs_Point(M, TEXT("eye_local"), FVector(13.0, 0.0, 25.0));
		TWDefs_Point(M, TEXT("core_local"), FVector(-54.5, 0.0, 42.0));
		TWDefs_Point(M, TEXT("center_local"), FVector(0.0, 0.0, 35.0));
		TWDefs_Point(M, TEXT("smoke_local"), FVector(-29.0, -9.5, 126.0));
		TWDefs_Point(M, TEXT("shield_local"), FVector(13.0, 3.0, -5.0));
		TWDefs_Point(M, TEXT("leg_0_len"), FVector(62.0, 68.0, 16.0));
		TWDefs_Point(M, TEXT("leg_0_pole"), FVector(-0.995, -0.0995, 0.0));
		TWDefs_Point(M, TEXT("leg_1_len"), FVector(62.0, 68.0, 16.0));
		TWDefs_Point(M, TEXT("leg_1_pole"), FVector(-0.995, 0.0995, 0.0));
		TWDefs_Weak(M, 1, FVector(-53.5, 0.0, 42.0), 16.0);
		D.Brain.Kind = ETWEnemy::Sentinel;
		D.Brain.Sight = 7500.0;
		D.Brain.AlertTime = 0.8;
		D.Brain.KeepNear = 900.0;
		D.Brain.KeepFar = 2600.0;
		D.Brain.AimTime = 0.8;
		D.Brain.BurstCount = 3;
		D.Brain.BurstGap = 0.16;
		D.Brain.Cooldown = 1.9;
		D.Brain.BoltSpeed = 3400.0;
		D.Brain.AimError = 1.9;
		D.Brain.Speed = 330.0;
		D.Health = 187.0;
		D.BoltDamage = 10.0;
		return D;
	}

	FTWEnemyDef TWDefs_Enemy_CRAWLER()
	{
		FTWEnemyDef D;
		FTWModelDef& M = D.Model;
		M.Id = TEXT("CRAWLER");
		M.DisplayJa = TEXT("這い番");
		TWDefs_Part(M, TEXT("SegMid"), TEXT("SM_Crawler_SegMid"), INDEX_NONE, FVector(0.0, 0.0, 36.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Lid"), TEXT("SM_Crawler_Lid"), 0, FVector(-15.8, 0.0, 13.5), ETWMotion::Rotate, FVector(0.0, -1.0, 0.0), 0.0, 105.0);
		TWDefs_Part(M, TEXT("SegFront"), TEXT("SM_Crawler_SegFront"), 0, FVector(26.2, 0.0, 0.0), ETWMotion::Rotate, FVector(0.0, 0.0, -1.0), -22.0, 22.0);
		TWDefs_Part(M, TEXT("SegRear"), TEXT("SM_Crawler_SegRear"), 0, FVector(-26.2, 0.0, 0.0), ETWMotion::Rotate, FVector(0.0, 0.0, -1.0), -22.0, 22.0);
		TWDefs_Part(M, TEXT("UpperML"), TEXT("SM_Crawler_LegUpper_L"), 0, FVector(0.0, -23.5, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("UpperMR"), TEXT("SM_Crawler_LegUpper_R"), 0, FVector(0.0, 23.5, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Brush"), TEXT("SM_Crawler_Brush"), 2, FVector(42.0, 0.0, -3.0), ETWMotion::Rotate, FVector(-1.0, 0.0, 0.0), 0.0, 360.0);
		TWDefs_Part(M, TEXT("JawL"), TEXT("SM_Crawler_Jaw_L"), 2, FVector(40.5, -21.2, 0.0), ETWMotion::Rotate, FVector(0.0, 0.0, -1.0), -8.0, 48.0);
		TWDefs_Part(M, TEXT("JawR"), TEXT("SM_Crawler_Jaw_R"), 2, FVector(40.5, 21.2, 0.0), ETWMotion::Rotate, FVector(0.0, 0.0, 1.0), -8.0, 48.0);
		TWDefs_Part(M, TEXT("UpperFL"), TEXT("SM_Crawler_LegUpper_L"), 2, FVector(20.0, -24.5, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("UpperFR"), TEXT("SM_Crawler_LegUpper_R"), 2, FVector(20.0, 24.5, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("LowerML"), TEXT("SM_Crawler_LegLower_L"), 4, FVector(0.0, 0.0, -34.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("LowerMR"), TEXT("SM_Crawler_LegLower_R"), 5, FVector(0.0, 0.0, -34.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("UpperRL"), TEXT("SM_Crawler_LegUpper_L"), 3, FVector(-20.0, -23.5, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("UpperRR"), TEXT("SM_Crawler_LegUpper_R"), 3, FVector(-20.0, 23.5, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("LowerFL"), TEXT("SM_Crawler_LegLower_L"), 9, FVector(0.0, 0.0, -34.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("LowerFR"), TEXT("SM_Crawler_LegLower_R"), 10, FVector(0.0, 0.0, -34.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("FootML"), TEXT("SM_Crawler_Foot"), 11, FVector(0.0, 0.0, -50.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("FootMR"), TEXT("SM_Crawler_Foot"), 12, FVector(0.0, 0.0, -50.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("LowerRL"), TEXT("SM_Crawler_LegLower_L"), 13, FVector(0.0, 0.0, -34.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("LowerRR"), TEXT("SM_Crawler_LegLower_R"), 14, FVector(0.0, 0.0, -34.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("FootFL"), TEXT("SM_Crawler_Foot"), 15, FVector(0.0, 0.0, -50.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("FootFR"), TEXT("SM_Crawler_Foot"), 16, FVector(0.0, 0.0, -50.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("FootRL"), TEXT("SM_Crawler_Foot"), 19, FVector(0.0, 0.0, -50.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("FootRR"), TEXT("SM_Crawler_Foot"), 20, FVector(0.0, 0.0, -50.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Point(M, TEXT("muzzle"), FVector(86.0, 0.0, 33.0));
		TWDefs_Point(M, TEXT("eye"), FVector(63.2, 0.0, 51.2));
		TWDefs_Point(M, TEXT("core"), FVector(0.5, 0.0, 50.0));
		TWDefs_Point(M, TEXT("center"), FVector(0.0, 0.0, 36.0));
		TWDefs_Point(M, TEXT("bite"), FVector(90.0, 0.0, 33.0));
		TWDefs_Point(M, TEXT("smoke"), FVector(-46.0, 16.0, 58.0));
		TWDefs_Point(M, TEXT("hip_0"), FVector(46.2, -24.5, 36.0));
		TWDefs_Point(M, TEXT("foot_0"), FVector(64.0, -66.0, 6.0));
		TWDefs_Point(M, TEXT("hip_1"), FVector(46.2, 24.5, 36.0));
		TWDefs_Point(M, TEXT("foot_1"), FVector(64.0, 66.0, 6.0));
		TWDefs_Point(M, TEXT("hip_2"), FVector(0.0, -23.5, 36.0));
		TWDefs_Point(M, TEXT("foot_2"), FVector(1.0, -70.0, 6.0));
		TWDefs_Point(M, TEXT("hip_3"), FVector(0.0, 23.5, 36.0));
		TWDefs_Point(M, TEXT("foot_3"), FVector(1.0, 70.0, 6.0));
		TWDefs_Point(M, TEXT("hip_4"), FVector(-46.2, -23.5, 36.0));
		TWDefs_Point(M, TEXT("foot_4"), FVector(-62.0, -66.0, 6.0));
		TWDefs_Point(M, TEXT("hip_5"), FVector(-46.2, 23.5, 36.0));
		TWDefs_Point(M, TEXT("foot_5"), FVector(-62.0, 66.0, 6.0));
		TWDefs_Point(M, TEXT("muzzle_local"), FVector(59.8, 0.0, -3.0));
		TWDefs_Point(M, TEXT("eye_local"), FVector(37.0, 0.0, 15.2));
		TWDefs_Point(M, TEXT("core_local"), FVector(0.5, 0.0, 14.0));
		TWDefs_Point(M, TEXT("center_local"), FVector(0.0, 0.0, 0.0));
		TWDefs_Point(M, TEXT("bite_local"), FVector(63.8, 0.0, -3.0));
		TWDefs_Point(M, TEXT("smoke_local"), FVector(-19.8, 16.0, 22.0));
		TWDefs_Point(M, TEXT("leg_0_len"), FVector(34.0, 50.0, 6.0));
		TWDefs_Point(M, TEXT("leg_0_pole"), FVector(0.0, -0.1483, 0.9889));
		TWDefs_Point(M, TEXT("leg_1_len"), FVector(34.0, 50.0, 6.0));
		TWDefs_Point(M, TEXT("leg_1_pole"), FVector(0.0, 0.1483, 0.9889));
		TWDefs_Point(M, TEXT("leg_2_len"), FVector(34.0, 50.0, 6.0));
		TWDefs_Point(M, TEXT("leg_2_pole"), FVector(0.0, -0.1483, 0.9889));
		TWDefs_Point(M, TEXT("leg_3_len"), FVector(34.0, 50.0, 6.0));
		TWDefs_Point(M, TEXT("leg_3_pole"), FVector(0.0, 0.1483, 0.9889));
		TWDefs_Point(M, TEXT("leg_4_len"), FVector(34.0, 50.0, 6.0));
		TWDefs_Point(M, TEXT("leg_4_pole"), FVector(0.0, -0.1483, 0.9889));
		TWDefs_Point(M, TEXT("leg_5_len"), FVector(34.0, 50.0, 6.0));
		TWDefs_Point(M, TEXT("leg_5_pole"), FVector(0.0, 0.1483, 0.9889));
		TWDefs_Weak(M, 0, FVector(0.5, 0.0, 13.5), 13.0);
		D.Brain.Kind = ETWEnemy::Crawler;
		D.Brain.Sight = 4800.0;
		D.Brain.AlertTime = 0.5;
		D.Brain.KeepNear = 0.0;
		D.Brain.KeepFar = 500.0;
		D.Brain.AimTime = 0.4;
		D.Brain.Cooldown = 1.2;
		D.Brain.LungeRange = 750.0;
		D.Brain.LungeTime = 0.55;
		D.Brain.Speed = 650.0;
		D.Health = 90.0;
		D.BoltDamage = 0.0;
		return D;
	}

	FTWEnemyDef TWDefs_Enemy_LOCKMASTER()
	{
		FTWEnemyDef D;
		FTWModelDef& M = D.Model;
		M.Id = TEXT("LOCKMASTER");
		M.DisplayJa = TEXT("水門番");
		TWDefs_Part(M, TEXT("Hull"), TEXT("SM_Lockmaster_Hull"), INDEX_NONE, FVector(0.0, 0.0, 1600.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Turret"), TEXT("SM_Lockmaster_Turret"), 0, FVector(160.0, 0.0, 150.0), ETWMotion::Rotate, FVector(0.0, 0.0, -1.0), -125.0, 125.0);
		TWDefs_Part(M, TEXT("ValveL"), TEXT("SM_Lockmaster_Valve_L"), 0, FVector(0.0, -400.0, -60.0), ETWMotion::Rotate, FVector(0.0, 1.0, 0.0), 0.0, 360.0);
		TWDefs_Part(M, TEXT("ValveR"), TEXT("SM_Lockmaster_Valve_R"), 0, FVector(0.0, 400.0, -60.0), ETWMotion::Rotate, FVector(0.0, -1.0, 0.0), 0.0, 360.0);
		TWDefs_Part(M, TEXT("ValveT"), TEXT("SM_Lockmaster_Valve_T"), 0, FVector(-506.718, 0.0, 314.916), ETWMotion::Rotate, FVector(0.64293, 0.0, -0.76592), 0.0, 360.0);
		TWDefs_Part(M, TEXT("ValveCapL"), TEXT("SM_Lockmaster_ValveCap_L"), 0, FVector(0.0, -378.0, 82.0), ETWMotion::Rotate, FVector(-1.0, 0.0, 0.0), 0.0, 98.0);
		TWDefs_Part(M, TEXT("ValveCapR"), TEXT("SM_Lockmaster_ValveCap_R"), 0, FVector(0.0, 378.0, 82.0), ETWMotion::Rotate, FVector(1.0, 0.0, 0.0), 0.0, 98.0);
		TWDefs_Part(M, TEXT("ValveCapT"), TEXT("SM_Lockmaster_ValveCap_T"), 0, FVector(-383.8, 0.0, 389.37), ETWMotion::Rotate, FVector(0.0, 1.0, 0.0), 0.0, 108.0);
		TWDefs_Part(M, TEXT("Fittings"), TEXT("SM_Lockmaster_Fittings"), 0, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("LadderHull"), TEXT("SM_Lockmaster_Ladder_Hull"), 0, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("RailDeck"), TEXT("SM_Lockmaster_Rail_Deck"), 0, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("LegUpperFL"), TEXT("SM_Lockmaster_LegUpper_FL"), 0, FVector(550.0, -310.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("LegUpperFR"), TEXT("SM_Lockmaster_LegUpper_FR"), 0, FVector(550.0, 310.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("LegUpperRL"), TEXT("SM_Lockmaster_LegUpper_RL"), 0, FVector(-550.0, -310.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("LegUpperRR"), TEXT("SM_Lockmaster_LegUpper_RR"), 0, FVector(-550.0, 310.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Jib"), TEXT("SM_Lockmaster_Jib"), 1, FVector(60.0, 0.0, 220.0), ETWMotion::Rotate, FVector(0.0, -1.0, 0.0), -12.0, 25.0);
		TWDefs_Part(M, TEXT("CannonL"), TEXT("SM_Lockmaster_Cannon_L"), 1, FVector(35.0, -178.0, 325.0), ETWMotion::Rotate, FVector(0.0, -1.0, 0.0), -42.0, 30.0);
		TWDefs_Part(M, TEXT("CannonR"), TEXT("SM_Lockmaster_Cannon_R"), 1, FVector(35.0, 178.0, 325.0), ETWMotion::Rotate, FVector(0.0, -1.0, 0.0), -42.0, 30.0);
		TWDefs_Part(M, TEXT("CabGlow"), TEXT("SM_Lockmaster_CabGlow"), 1, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("LadderTurret"), TEXT("SM_Lockmaster_Ladder_Turret"), 1, FVector(-188.0, 0.0, 417.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("RailTurret"), TEXT("SM_Lockmaster_Rail_Turret"), 1, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("LegLowerFL"), TEXT("SM_Lockmaster_LegLower_FL"), 11, FVector(0.0, 0.0, -1100.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("LegLowerFR"), TEXT("SM_Lockmaster_LegLower_FR"), 12, FVector(0.0, 0.0, -1100.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("LegLowerRL"), TEXT("SM_Lockmaster_LegLower_RL"), 13, FVector(0.0, 0.0, -1100.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("LegLowerRR"), TEXT("SM_Lockmaster_LegLower_RR"), 14, FVector(0.0, 0.0, -1100.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Claw"), TEXT("SM_Lockmaster_Claw"), 15, FVector(1800.0, 0.0, -22.0), ETWMotion::Rotate, FVector(0.0, 1.0, 0.0), -12.0, 25.0);
		TWDefs_Part(M, TEXT("FootFL"), TEXT("SM_Lockmaster_Foot"), 21, FVector(0.0, 0.0, -1200.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("FootFR"), TEXT("SM_Lockmaster_Foot"), 22, FVector(0.0, 0.0, -1200.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("FootRL"), TEXT("SM_Lockmaster_Foot"), 23, FVector(0.0, 0.0, -1200.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("FootRR"), TEXT("SM_Lockmaster_Foot"), 24, FVector(0.0, 0.0, -1200.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Point(M, TEXT("center"), FVector(0.0, 0.0, 1630.0));
		TWDefs_Point(M, TEXT("eye"), FVector(355.0, 0.0, 2213.0));
		TWDefs_Point(M, TEXT("cannon_L"), FVector(195.0, -178.0, 2075.0));
		TWDefs_Point(M, TEXT("muzzle_0"), FVector(406.0, -178.0, 2075.0));
		TWDefs_Point(M, TEXT("cannon_R"), FVector(195.0, 178.0, 2075.0));
		TWDefs_Point(M, TEXT("muzzle_1"), FVector(406.0, 178.0, 2075.0));
		TWDefs_Point(M, TEXT("valve_0"), FVector(0.0, -400.0, 1540.0));
		TWDefs_Point(M, TEXT("valve_1"), FVector(0.0, 400.0, 1540.0));
		TWDefs_Point(M, TEXT("valve_2"), FVector(-506.718, 0.0, 1914.916));
		TWDefs_Point(M, TEXT("jib_tip"), FVector(2020.0, 0.0, 1970.0));
		TWDefs_Point(M, TEXT("claw"), FVector(2020.0, 0.0, 1680.0));
		TWDefs_Point(M, TEXT("smoke"), FVector(-315.0, 0.0, 2805.0));
		TWDefs_Point(M, TEXT("whistle"), FVector(-208.0, 0.0, 2075.0));
		TWDefs_Point(M, TEXT("deck_0"), FVector(530.0, 92.0, 1750.0));
		TWDefs_Point(M, TEXT("deck_1"), FVector(390.0, -260.0, 1750.0));
		TWDefs_Point(M, TEXT("deck_2"), FVector(360.0, 240.0, 1750.0));
		TWDefs_Point(M, TEXT("deck_3"), FVector(-120.0, -260.0, 1750.0));
		TWDefs_Point(M, TEXT("deck_4"), FVector(-120.0, 260.0, 1750.0));
		TWDefs_Point(M, TEXT("deck_5"), FVector(-500.0, -220.0, 1750.0));
		TWDefs_Point(M, TEXT("deck_6"), FVector(-500.0, 220.0, 1750.0));
		TWDefs_Point(M, TEXT("deck_7"), FVector(-190.0, -485.0, 1385.0));
		TWDefs_Point(M, TEXT("deck_8"), FVector(190.0, 485.0, 1385.0));
		TWDefs_Point(M, TEXT("deck_9"), FVector(-230.0, 0.0, 2360.0));
		TWDefs_Point(M, TEXT("deck_10"), FVector(25.0, -70.0, 2167.0));
		TWDefs_Point(M, TEXT("hook_0"), FVector(588.0, -45.0, 1545.0));
		TWDefs_Point(M, TEXT("hook_1"), FVector(325.0, -348.0, 1655.0));
		TWDefs_Point(M, TEXT("hook_2"), FVector(325.0, 348.0, 1655.0));
		TWDefs_Point(M, TEXT("hook_3"), FVector(-325.0, -348.0, 1655.0));
		TWDefs_Point(M, TEXT("hook_4"), FVector(-325.0, 348.0, 1655.0));
		TWDefs_Point(M, TEXT("hook_5"), FVector(-588.0, 0.0, 1688.0));
		TWDefs_Point(M, TEXT("hook_6"), FVector(-185.0, 0.0, 2470.0));
		TWDefs_Point(M, TEXT("hook_7"), FVector(-315.0, 0.0, 2720.0));
		TWDefs_Point(M, TEXT("hook_turret_0"), FVector(-46.0, -95.0, 2159.0));
		TWDefs_Point(M, TEXT("hook_turret_1"), FVector(-46.0, 95.0, 2159.0));
		TWDefs_Point(M, TEXT("hook_turret_2"), FVector(180.0, 0.0, 2420.0));
		TWDefs_Point(M, TEXT("hook_jib_0"), FVector(880.0, 0.0, 1892.0));
		TWDefs_Point(M, TEXT("hook_jib_1"), FVector(1340.0, 0.0, 1896.0));
		TWDefs_Point(M, TEXT("hook_jib_2"), FVector(1800.0, 0.0, 1910.0));
		TWDefs_Point(M, TEXT("hook_claw_0"), FVector(2020.0, 0.0, 1776.0));
		TWDefs_Point(M, TEXT("hip_0"), FVector(550.0, -310.0, 1600.0));
		TWDefs_Point(M, TEXT("foot_0"), FVector(1005.0, -765.0, 140.0));
		TWDefs_Point(M, TEXT("hip_1"), FVector(550.0, 310.0, 1600.0));
		TWDefs_Point(M, TEXT("foot_1"), FVector(1005.0, 765.0, 140.0));
		TWDefs_Point(M, TEXT("hip_2"), FVector(-550.0, -310.0, 1600.0));
		TWDefs_Point(M, TEXT("foot_2"), FVector(-1005.0, -765.0, 140.0));
		TWDefs_Point(M, TEXT("hip_3"), FVector(-550.0, 310.0, 1600.0));
		TWDefs_Point(M, TEXT("foot_3"), FVector(-1005.0, 765.0, 140.0));
		TWDefs_Point(M, TEXT("center_local"), FVector(0.0, 0.0, 30.0));
		TWDefs_Point(M, TEXT("eye_local"), FVector(195.0, 0.0, 463.0));
		TWDefs_Point(M, TEXT("cannon_L_local"), FVector(35.0, -178.0, 325.0));
		TWDefs_Point(M, TEXT("muzzle_0_local"), FVector(211.0, 0.0, 0.0));
		TWDefs_Point(M, TEXT("cannon_R_local"), FVector(35.0, 178.0, 325.0));
		TWDefs_Point(M, TEXT("muzzle_1_local"), FVector(211.0, 0.0, 0.0));
		TWDefs_Point(M, TEXT("valve_0_local"), FVector(0.0, 0.0, 0.0));
		TWDefs_Point(M, TEXT("valve_1_local"), FVector(0.0, 0.0, 0.0));
		TWDefs_Point(M, TEXT("valve_2_local"), FVector(0.0, 0.0, 0.0));
		TWDefs_Point(M, TEXT("jib_tip_local"), FVector(1800.0, 0.0, 0.0));
		TWDefs_Point(M, TEXT("claw_local"), FVector(0.0, 0.0, -268.0));
		TWDefs_Point(M, TEXT("smoke_local"), FVector(-315.0, 0.0, 1205.0));
		TWDefs_Point(M, TEXT("whistle_local"), FVector(-208.0, 0.0, 475.0));
		TWDefs_Point(M, TEXT("deck_0_local"), FVector(530.0, 92.0, 150.0));
		TWDefs_Point(M, TEXT("deck_1_local"), FVector(390.0, -260.0, 150.0));
		TWDefs_Point(M, TEXT("deck_2_local"), FVector(360.0, 240.0, 150.0));
		TWDefs_Point(M, TEXT("deck_3_local"), FVector(-120.0, -260.0, 150.0));
		TWDefs_Point(M, TEXT("deck_4_local"), FVector(-120.0, 260.0, 150.0));
		TWDefs_Point(M, TEXT("deck_5_local"), FVector(-500.0, -220.0, 150.0));
		TWDefs_Point(M, TEXT("deck_6_local"), FVector(-500.0, 220.0, 150.0));
		TWDefs_Point(M, TEXT("deck_7_local"), FVector(-190.0, -485.0, -215.0));
		TWDefs_Point(M, TEXT("deck_8_local"), FVector(190.0, 485.0, -215.0));
		TWDefs_Point(M, TEXT("deck_9_local"), FVector(-230.0, 0.0, 760.0));
		TWDefs_Point(M, TEXT("deck_10_local"), FVector(-135.0, -70.0, 417.0));
		TWDefs_Point(M, TEXT("hook_0_local"), FVector(588.0, -45.0, -55.0));
		TWDefs_Point(M, TEXT("hook_1_local"), FVector(325.0, -348.0, 55.0));
		TWDefs_Point(M, TEXT("hook_2_local"), FVector(325.0, 348.0, 55.0));
		TWDefs_Point(M, TEXT("hook_3_local"), FVector(-325.0, -348.0, 55.0));
		TWDefs_Point(M, TEXT("hook_4_local"), FVector(-325.0, 348.0, 55.0));
		TWDefs_Point(M, TEXT("hook_5_local"), FVector(-588.0, 0.0, 88.0));
		TWDefs_Point(M, TEXT("hook_6_local"), FVector(-185.0, 0.0, 870.0));
		TWDefs_Point(M, TEXT("hook_7_local"), FVector(-315.0, 0.0, 1120.0));
		TWDefs_Point(M, TEXT("hook_turret_0_local"), FVector(-206.0, -95.0, 409.0));
		TWDefs_Point(M, TEXT("hook_turret_1_local"), FVector(-206.0, 95.0, 409.0));
		TWDefs_Point(M, TEXT("hook_turret_2_local"), FVector(20.0, 0.0, 670.0));
		TWDefs_Point(M, TEXT("hook_jib_0_local"), FVector(660.0, 0.0, -78.0));
		TWDefs_Point(M, TEXT("hook_jib_1_local"), FVector(1120.0, 0.0, -74.0));
		TWDefs_Point(M, TEXT("hook_jib_2_local"), FVector(1580.0, 0.0, -60.0));
		TWDefs_Point(M, TEXT("hook_claw_0_local"), FVector(0.0, 0.0, -172.0));
		TWDefs_Point(M, TEXT("leg_0_len"), FVector(1100.0, 1200.0, 140.0));
		TWDefs_Point(M, TEXT("leg_0_pole"), FVector(0.6738, -0.6738, 0.3032));
		TWDefs_Point(M, TEXT("leg_1_len"), FVector(1100.0, 1200.0, 140.0));
		TWDefs_Point(M, TEXT("leg_1_pole"), FVector(0.6738, 0.6738, 0.3032));
		TWDefs_Point(M, TEXT("leg_2_len"), FVector(1100.0, 1200.0, 140.0));
		TWDefs_Point(M, TEXT("leg_2_pole"), FVector(-0.6738, -0.6738, 0.3032));
		TWDefs_Point(M, TEXT("leg_3_len"), FVector(1100.0, 1200.0, 140.0));
		TWDefs_Point(M, TEXT("leg_3_pole"), FVector(-0.6738, 0.6738, 0.3032));
		TWDefs_Weak(M, 2, FVector(0.0, 0.0, 0.0), 95.0);
		TWDefs_Weak(M, 3, FVector(0.0, 0.0, 0.0), 95.0);
		TWDefs_Weak(M, 4, FVector(0.0, 0.0, 0.0), 95.0);
		D.Brain.Kind = ETWEnemy::Lockmaster;
		D.Brain.Sight = 20000.0;
		D.Brain.AlertTime = 1.6;
		D.Brain.KeepNear = 1200.0;
		D.Brain.KeepFar = 6000.0;
		D.Brain.AimTime = 1.2;
		D.Brain.BurstCount = 6;
		D.Brain.BurstGap = 0.2;
		D.Brain.Cooldown = 2.4;
		D.Brain.BoltSpeed = 3000.0;
		D.Brain.AimError = 2.0;
		D.Brain.Speed = 260.0;
		D.Health = 4800.0;
		D.BoltDamage = 12.0;
		return D;
	}

	FTWModelDef TWDefs_Model_LG2_R()
	{
		FTWModelDef D;
		FTWModelDef& M = D;
		M.Id = TEXT("LG2_R");
		M.DisplayJa = TEXT("索発射籠手 LG-2");
		TWDefs_Part(M, TEXT("Base"), TEXT("SM_LG2_Base_R"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Drum"), TEXT("SM_LG2_Drum_R"), INDEX_NONE, FVector(-19.4, 3.997, 0.1945), ETWMotion::Rotate, FVector(0.0, 0.99421, -0.1075), 0.0, 360.0);
		TWDefs_Part(M, TEXT("Needle"), TEXT("SM_LG2_Needle_R"), INDEX_NONE, FVector(-11.05, 1.0833, 5.3898), ETWMotion::Rotate, FVector(0.0, 0.3989, 0.917), 0.0, 270.0);
		TWDefs_Part(M, TEXT("Tube"), TEXT("SM_LG2_TubeSlide_R"), INDEX_NONE, FVector(-7.58, 5.1643, 2.432), ETWMotion::Translate, FVector(-1.0, 0.0, 0.0), 0.0, 2.2);
		TWDefs_Part(M, TEXT("Lamp"), TEXT("SM_LG2_Lamp_R"), INDEX_NONE, FVector(-22.45, 3.1104, 4.0753), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Point(M, TEXT("muzzle"), FVector(-7.58, 5.1643, 2.432));
		TWDefs_Point(M, TEXT("muzzle_dir"), FVector(1.0, 0.0, 0.0));
		TWDefs_Point(M, TEXT("cable_out"), FVector(-14.5, 5.1643, 2.432));
		TWDefs_Point(M, TEXT("hook_rest"), FVector(-15.0, 5.1643, 2.432));
		TWDefs_Point(M, TEXT("display"), FVector(-16.6, 1.3524, 6.0392));
		TWDefs_Point(M, TEXT("display_dir"), FVector(0.0, 0.38602, 0.92249));
		TWDefs_Point(M, TEXT("display_up"), FVector(0.0, 0.92249, -0.38602));
		TWDefs_Point(M, TEXT("gauge"), FVector(-11.05, 1.0553, 5.3256));
		TWDefs_Point(M, TEXT("gauge_dir"), FVector(0.0, 0.3989, 0.917));
		TWDefs_Point(M, TEXT("lamp"), FVector(-22.45, 3.471, 4.3444));
		TWDefs_Point(M, TEXT("drum"), FVector(-19.4, 4.9116, 0.0956));
		return D;
	}

	FTWModelDef TWDefs_Model_LG2_L()
	{
		FTWModelDef D;
		FTWModelDef& M = D;
		M.Id = TEXT("LG2_L");
		M.DisplayJa = TEXT("索発射籠手 LG-2");
		TWDefs_Part(M, TEXT("Base"), TEXT("SM_LG2_Base_L"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Drum"), TEXT("SM_LG2_Drum_L"), INDEX_NONE, FVector(-19.4, -3.997, 0.1945), ETWMotion::Rotate, FVector(0.0, 0.99421, 0.1075), 0.0, 360.0);
		TWDefs_Part(M, TEXT("Tube"), TEXT("SM_LG2_TubeSlide_L"), INDEX_NONE, FVector(-7.58, -5.1643, 2.432), ETWMotion::Translate, FVector(-1.0, 0.0, 0.0), 0.0, 2.2);
		TWDefs_Part(M, TEXT("Lamp"), TEXT("SM_LG2_Lamp_L"), INDEX_NONE, FVector(-22.45, -3.1104, 4.0753), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Needle"), TEXT("SM_LG2_Needle_L"), INDEX_NONE, FVector(-11.05, -1.0833, 5.3898), ETWMotion::Rotate, FVector(0.0, -0.3989, 0.917), 0.0, 270.0);
		TWDefs_Point(M, TEXT("muzzle"), FVector(-7.58, -5.1643, 2.432));
		TWDefs_Point(M, TEXT("muzzle_dir"), FVector(1.0, 0.0, 0.0));
		TWDefs_Point(M, TEXT("cable_out"), FVector(-14.5, -5.1643, 2.432));
		TWDefs_Point(M, TEXT("hook_rest"), FVector(-15.0, -5.1643, 2.432));
		TWDefs_Point(M, TEXT("display"), FVector(-16.6, -1.3524, 6.0392));
		TWDefs_Point(M, TEXT("display_dir"), FVector(0.0, -0.38602, 0.92249));
		TWDefs_Point(M, TEXT("display_up"), FVector(0.0, -0.92249, -0.38602));
		TWDefs_Point(M, TEXT("gauge"), FVector(-11.05, -1.0553, 5.3256));
		TWDefs_Point(M, TEXT("gauge_dir"), FVector(0.0, -0.3989, 0.917));
		TWDefs_Point(M, TEXT("lamp"), FVector(-22.45, -3.471, 4.3444));
		TWDefs_Point(M, TEXT("drum"), FVector(-19.4, -4.9116, 0.0956));
		return D;
	}

	FTWModelDef TWDefs_Model_LIFT()
	{
		FTWModelDef D;
		FTWModelDef& M = D;
		M.Id = TEXT("LIFT");
		M.DisplayJa = TEXT("壁の昇降機");
		TWDefs_Part(M, TEXT("Mast"), TEXT("SM_Lift_Mast_5m"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Car"), TEXT("SM_Lift_Car"), INDEX_NONE, FVector(0.0, 0.0, 34.0), ETWMotion::Translate, FVector(0.0, 0.0, 1.0), 0.0, 9200.0);
		TWDefs_Part(M, TEXT("Counter"), TEXT("SM_Lift_Counter"), INDEX_NONE, FVector(0.0, -227.0, 9400.0), ETWMotion::Translate, FVector(0.0, 0.0, -1.0), 0.0, 9200.0);
		TWDefs_Part(M, TEXT("Head"), TEXT("SM_Lift_Head"), INDEX_NONE, FVector(0.0, 0.0, 10000.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Point(M, TEXT("floor"), FVector(0.0, 0.0, 34.0));
		TWDefs_Point(M, TEXT("sheave"), FVector(0.0, -188.5, 10072.0));
		TWDefs_Point(M, TEXT("cable_car"), FVector(0.0, -150.0, 310.0));
		TWDefs_Point(M, TEXT("cable_counter"), FVector(0.0, -227.0, 9500.0));
		TWDefs_Point(M, TEXT("hook"), FVector(0.0, 0.0, 286.0));
		TWDefs_Point(M, TEXT("motor"), FVector(0.0, -95.0, 0.0));
		return D;
	}

	FTWModelDef TWDefs_Model_WHEEL()
	{
		FTWModelDef D;
		FTWModelDef& M = D;
		M.Id = TEXT("WHEEL");
		M.DisplayJa = TEXT("大水車");
		TWDefs_Part(M, TEXT("Frame"), TEXT("SM_Wheel_Frame"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Rim"), TEXT("SM_Wheel_Rim"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::Rotate, FVector(0.0, 1.0, 0.0), 0.0, 360.0);
		TWDefs_Point(M, TEXT("axle"), FVector(0.0, 0.0, 0.0));
		TWDefs_Point(M, TEXT("splash"), FVector(-150.0, 0.0, -540.0));
		TWDefs_Point(M, TEXT("top"), FVector(0.0, 0.0, 600.0));
		return D;
	}

	FTWModelDef TWDefs_Model_GATE()
	{
		FTWModelDef D;
		FTWModelDef& M = D;
		M.Id = TEXT("GATE");
		M.DisplayJa = TEXT("大水門");
		TWDefs_Part(M, TEXT("Frame"), TEXT("SM_Gate_Frame"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Leaf"), TEXT("SM_Gate_Leaf"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::Translate, FVector(0.0, 0.0, 1.0), 0.0, 1400.0);
		TWDefs_Point(M, TEXT("fall"), FVector(580.0, 0.0, -50.0));
		TWDefs_Point(M, TEXT("foam"), FVector(830.0, 0.0, -2408.0));
		TWDefs_Point(M, TEXT("sound"), FVector(500.0, 0.0, 100.0));
		TWDefs_Point(M, TEXT("opening"), FVector(0.0, 0.0, 1000.0));
		return D;
	}

	FTWModelDef TWDefs_Model_SLUICE()
	{
		FTWModelDef D;
		FTWModelDef& M = D;
		M.Id = TEXT("SLUICE");
		M.DisplayJa = TEXT("運河の水門");
		TWDefs_Part(M, TEXT("Frame"), TEXT("SM_Sluice_Frame"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Leaf"), TEXT("SM_Sluice_Leaf"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::Translate, FVector(0.0, 0.0, 1.0), 0.0, 380.0);
		TWDefs_Point(M, TEXT("fall"), FVector(60.0, 0.0, 200.0));
		TWDefs_Point(M, TEXT("foam"), FVector(220.0, 0.0, 205.0));
		TWDefs_Point(M, TEXT("sound"), FVector(60.0, 0.0, 160.0));
		TWDefs_Point(M, TEXT("wheel"), FVector(78.0, 10.0, 777.0));
		TWDefs_Point(M, TEXT("walkway"), FVector(106.0, 0.0, 700.0));
		return D;
	}

	FTWModelDef TWDefs_Model_VENT()
	{
		FTWModelDef D;
		FTWModelDef& M = D;
		M.Id = TEXT("VENT");
		M.DisplayJa = TEXT("蒸気口");
		TWDefs_Part(M, TEXT("Base"), TEXT("SM_Vent_Base"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Point(M, TEXT("nozzle"), FVector(0.0, 0.0, 17.0));
		TWDefs_Point(M, TEXT("launch"), FVector(0.0, 0.0, 16.0));
		return D;
	}

	FTWModelDef TWDefs_Model_TANK()
	{
		FTWModelDef D;
		FTWModelDef& M = D;
		M.Id = TEXT("TANK");
		M.DisplayJa = TEXT("圧力タンク");
		TWDefs_Part(M, TEXT("Tank"), TEXT("SM_Tank"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Point(M, TEXT("center"), FVector(0.0, 0.0, 80.0));
		TWDefs_Point(M, TEXT("valve"), FVector(0.0, 0.0, 160.0));
		TWDefs_Point(M, TEXT("blast"), FVector(0.0, 0.0, 90.0));
		TWDefs_Point(M, TEXT("gauge"), FVector(19.0, 17.0, 161.0));
		return D;
	}

	FTWModelDef TWDefs_Model_CRANE()
	{
		FTWModelDef D;
		FTWModelDef& M = D;
		M.Id = TEXT("CRANE");
		M.DisplayJa = TEXT("踏み車起重機");
		TWDefs_Part(M, TEXT("Base"), TEXT("SM_Crane_Base"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Treadwheel"), TEXT("SM_Crane_Treadwheel"), 0, FVector(0.0, 0.0, 242.0), ETWMotion::Rotate, FVector(0.0, 1.0, 0.0), 0.0, 360.0);
		TWDefs_Part(M, TEXT("Jib"), TEXT("SM_Crane_Jib"), 0, FVector(0.0, 0.0, 600.0), ETWMotion::Rotate, FVector(0.0, 0.0, -1.0), -70.0, 70.0);
		TWDefs_Part(M, TEXT("Hook"), TEXT("SM_Crane_Hook"), 2, FVector(1224.5, 0.0, 330.0), ETWMotion::Rotate, FVector(0.0, 1.0, 0.0), -35.0, 35.0);
		TWDefs_Point(M, TEXT("slew"), FVector(0.0, 0.0, 600.0));
		TWDefs_Point(M, TEXT("tip"), FVector(1224.5, 0.0, 930.0));
		TWDefs_Point(M, TEXT("hook"), FVector(1224.5, 0.0, 518.0));
		TWDefs_Point(M, TEXT("deck"), FVector(600.0, 0.0, 821.3226));
		return D;
	}

	FTWModelDef TWDefs_Model_CONSOLE()
	{
		FTWModelDef D;
		FTWModelDef& M = D;
		M.Id = TEXT("CONSOLE");
		M.DisplayJa = TEXT("制御盤");
		TWDefs_Part(M, TEXT("Base"), TEXT("SM_Console"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Lever"), TEXT("SM_Console_Lever"), 0, FVector(11.5, -46.0, 102.0), ETWMotion::Rotate, FVector(0.0, 1.0, 0.0), 0.0, 100.0);
		TWDefs_Part(M, TEXT("Wheel"), TEXT("SM_Console_Wheel"), 0, FVector(14.0687, 44.0, 108.7117), ETWMotion::Rotate, FVector(-0.39768, 0.0, -0.91752), 0.0, 360.0);
		TWDefs_Point(M, TEXT("lever"), FVector(-16.4606, -46.0, 125.4617));
		TWDefs_Point(M, TEXT("lever_hinge"), FVector(11.5, -46.0, 102.0));
		TWDefs_Point(M, TEXT("wheel"), FVector(14.0687, 44.0, 108.7117));
		TWDefs_Point(M, TEXT("lamp"), FVector(9.0, -2.0, 107.0));
		TWDefs_Point(M, TEXT("lamp_l"), FVector(9.0, 18.0, 107.0));
		TWDefs_Point(M, TEXT("lamp_r"), FVector(9.0, -22.0, 107.0));
		TWDefs_Point(M, TEXT("stand"), FVector(75.0, 0.0, 0.0));
		return D;
	}

	FTWModelDef TWDefs_Model_BELL()
	{
		FTWModelDef D;
		FTWModelDef& M = D;
		M.Id = TEXT("BELL");
		M.DisplayJa = TEXT("警鐘");
		TWDefs_Part(M, TEXT("Frame"), TEXT("SM_Bell_Frame"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Bell"), TEXT("SM_Bell"), 0, FVector(0.0, 0.0, 205.0), ETWMotion::Rotate, FVector(0.0, 1.0, 0.0), -38.0, 38.0);
		TWDefs_Part(M, TEXT("Clapper"), TEXT("SM_Bell_Clapper"), 1, FVector(0.0, 0.0, -42.0), ETWMotion::Rotate, FVector(0.0, 1.0, 0.0), -14.0, 14.0);
		TWDefs_Point(M, TEXT("yoke"), FVector(0.0, 0.0, 205.0));
		TWDefs_Point(M, TEXT("center"), FVector(0.0, 0.0, 115.0));
		TWDefs_Point(M, TEXT("mouth"), FVector(0.0, 0.0, 48.0));
		return D;
	}

	FTWModelDef TWDefs_Model_TARGET()
	{
		FTWModelDef D;
		FTWModelDef& M = D;
		M.Id = TEXT("TARGET");
		M.DisplayJa = TEXT("訓練標的");
		TWDefs_Part(M, TEXT("Stand"), TEXT("SM_Target_Stand"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Plate"), TEXT("SM_Target_Plate"), 0, FVector(0.0, 0.0, 30.0), ETWMotion::Rotate, FVector(0.0, -1.0, 0.0), 0.0, 88.0);
		TWDefs_Point(M, TEXT("center"), FVector(2.0, 0.0, 85.0));
		TWDefs_Point(M, TEXT("bonus"), FVector(2.0, 0.0, 150.5));
		TWDefs_Point(M, TEXT("hinge"), FVector(0.0, 0.0, 30.0));
		return D;
	}

	FTWModelDef TWDefs_Model_TARGET_SWING()
	{
		FTWModelDef D;
		FTWModelDef& M = D;
		M.Id = TEXT("TARGET_SWING");
		M.DisplayJa = TEXT("吊り標的");
		TWDefs_Part(M, TEXT("Gallows"), TEXT("SM_Target_Gallows"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Swing"), TEXT("SM_Target_Swing"), 0, FVector(0.0, 0.0, 202.0), ETWMotion::Rotate, FVector(0.0, 1.0, 0.0), -55.0, 55.0);
		TWDefs_Point(M, TEXT("center"), FVector(2.0, 0.0, 107.0));
		TWDefs_Point(M, TEXT("pivot"), FVector(0.0, 0.0, 202.0));
		return D;
	}

	FTWModelDef TWDefs_Model_ZIP()
	{
		FTWModelDef D;
		FTWModelDef& M = D;
		M.Id = TEXT("ZIP");
		M.DisplayJa = TEXT("索道");
		TWDefs_Part(M, TEXT("Post"), TEXT("SM_Zip_Post"), INDEX_NONE, FVector(0.0, 0.0, 0.0), ETWMotion::None, FVector(1.0, 0.0, 0.0), 0.0, 0.0);
		TWDefs_Part(M, TEXT("Handle"), TEXT("SM_Zip_Handle"), INDEX_NONE, FVector(45.0, 0.0, 282.2), ETWMotion::Translate, FVector(1.0, 0.0, 0.0), 0.0, 100000.0);
		TWDefs_Point(M, TEXT("cable"), FVector(3.0, 0.0, 282.2));
		TWDefs_Point(M, TEXT("grab"), FVector(45.0, 0.0, 246.2));
		TWDefs_Point(M, TEXT("grab_l"), FVector(45.0, -13.0, 246.2));
		TWDefs_Point(M, TEXT("grab_r"), FVector(45.0, 13.0, 246.2));
		return D;
	}
}

const FTWWeaponDef* TWFindWeapon(const FName& Id)
{
	static const FName Name_P9(TEXT("P9"));
	if (Id == Name_P9)
	{
		static const FTWWeaponDef Def_P9 = TWDefs_Weapon_P9();
		return &Def_P9;
	}
	static const FName Name_C57(TEXT("C57"));
	if (Id == Name_C57)
	{
		static const FTWWeaponDef Def_C57 = TWDefs_Weapon_C57();
		return &Def_C57;
	}
	static const FName Name_S12(TEXT("S12"));
	if (Id == Name_S12)
	{
		static const FTWWeaponDef Def_S12 = TWDefs_Weapon_S12();
		return &Def_S12;
	}
	static const FName Name_R44(TEXT("R44"));
	if (Id == Name_R44)
	{
		static const FTWWeaponDef Def_R44 = TWDefs_Weapon_R44();
		return &Def_R44;
	}
	static const FName Name_H5(TEXT("H5"));
	if (Id == Name_H5)
	{
		static const FTWWeaponDef Def_H5 = TWDefs_Weapon_H5();
		return &Def_H5;
	}
	static const FName Name_L8(TEXT("L8"));
	if (Id == Name_L8)
	{
		static const FTWWeaponDef Def_L8 = TWDefs_Weapon_L8();
		return &Def_L8;
	}
	static const FName Name_K1(TEXT("K1"));
	if (Id == Name_K1)
	{
		static const FTWWeaponDef Def_K1 = TWDefs_Weapon_K1();
		return &Def_K1;
	}
	static const FName Name_K2(TEXT("K2"));
	if (Id == Name_K2)
	{
		static const FTWWeaponDef Def_K2 = TWDefs_Weapon_K2();
		return &Def_K2;
	}
	static const FName Name_T1(TEXT("T1"));
	if (Id == Name_T1)
	{
		static const FTWWeaponDef Def_T1 = TWDefs_Weapon_T1();
		return &Def_T1;
	}
	static const FName Name_G3(TEXT("G3"));
	if (Id == Name_G3)
	{
		static const FTWWeaponDef Def_G3 = TWDefs_Weapon_G3();
		return &Def_G3;
	}
	static const FName Name_V4(TEXT("V4"));
	if (Id == Name_V4)
	{
		static const FTWWeaponDef Def_V4 = TWDefs_Weapon_V4();
		return &Def_V4;
	}
	return nullptr;
}

const FTWEnemyDef* TWFindEnemy(ETWEnemy Kind)
{
	switch (Kind)
	{
	case ETWEnemy::Drone:
	{
		static const FTWEnemyDef Def_DRONE = TWDefs_Enemy_DRONE();
		return &Def_DRONE;
	}
	case ETWEnemy::Sentinel:
	{
		static const FTWEnemyDef Def_SENTINEL = TWDefs_Enemy_SENTINEL();
		return &Def_SENTINEL;
	}
	case ETWEnemy::Crawler:
	{
		static const FTWEnemyDef Def_CRAWLER = TWDefs_Enemy_CRAWLER();
		return &Def_CRAWLER;
	}
	case ETWEnemy::Lockmaster:
	{
		static const FTWEnemyDef Def_LOCKMASTER = TWDefs_Enemy_LOCKMASTER();
		return &Def_LOCKMASTER;
	}
	}
	return nullptr;
}

const FTWModelDef* TWFindModel(const FName& Id)
{
	static const FName Name_LG2_R(TEXT("LG2_R"));
	if (Id == Name_LG2_R)
	{
		static const FTWModelDef Def_LG2_R = TWDefs_Model_LG2_R();
		return &Def_LG2_R;
	}
	static const FName Name_LG2_L(TEXT("LG2_L"));
	if (Id == Name_LG2_L)
	{
		static const FTWModelDef Def_LG2_L = TWDefs_Model_LG2_L();
		return &Def_LG2_L;
	}
	static const FName Name_LIFT(TEXT("LIFT"));
	if (Id == Name_LIFT)
	{
		static const FTWModelDef Def_LIFT = TWDefs_Model_LIFT();
		return &Def_LIFT;
	}
	static const FName Name_WHEEL(TEXT("WHEEL"));
	if (Id == Name_WHEEL)
	{
		static const FTWModelDef Def_WHEEL = TWDefs_Model_WHEEL();
		return &Def_WHEEL;
	}
	static const FName Name_GATE(TEXT("GATE"));
	if (Id == Name_GATE)
	{
		static const FTWModelDef Def_GATE = TWDefs_Model_GATE();
		return &Def_GATE;
	}
	static const FName Name_SLUICE(TEXT("SLUICE"));
	if (Id == Name_SLUICE)
	{
		static const FTWModelDef Def_SLUICE = TWDefs_Model_SLUICE();
		return &Def_SLUICE;
	}
	static const FName Name_VENT(TEXT("VENT"));
	if (Id == Name_VENT)
	{
		static const FTWModelDef Def_VENT = TWDefs_Model_VENT();
		return &Def_VENT;
	}
	static const FName Name_TANK(TEXT("TANK"));
	if (Id == Name_TANK)
	{
		static const FTWModelDef Def_TANK = TWDefs_Model_TANK();
		return &Def_TANK;
	}
	static const FName Name_CRANE(TEXT("CRANE"));
	if (Id == Name_CRANE)
	{
		static const FTWModelDef Def_CRANE = TWDefs_Model_CRANE();
		return &Def_CRANE;
	}
	static const FName Name_CONSOLE(TEXT("CONSOLE"));
	if (Id == Name_CONSOLE)
	{
		static const FTWModelDef Def_CONSOLE = TWDefs_Model_CONSOLE();
		return &Def_CONSOLE;
	}
	static const FName Name_BELL(TEXT("BELL"));
	if (Id == Name_BELL)
	{
		static const FTWModelDef Def_BELL = TWDefs_Model_BELL();
		return &Def_BELL;
	}
	static const FName Name_TARGET(TEXT("TARGET"));
	if (Id == Name_TARGET)
	{
		static const FTWModelDef Def_TARGET = TWDefs_Model_TARGET();
		return &Def_TARGET;
	}
	static const FName Name_TARGET_SWING(TEXT("TARGET_SWING"));
	if (Id == Name_TARGET_SWING)
	{
		static const FTWModelDef Def_TARGET_SWING = TWDefs_Model_TARGET_SWING();
		return &Def_TARGET_SWING;
	}
	static const FName Name_ZIP(TEXT("ZIP"));
	if (Id == Name_ZIP)
	{
		static const FTWModelDef Def_ZIP = TWDefs_Model_ZIP();
		return &Def_ZIP;
	}
	return nullptr;
}
