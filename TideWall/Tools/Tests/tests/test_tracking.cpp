// 追跡空間の変換 (Player/TWTracking.h) の試験
// TW_NEEDS: Mover
#include "Core/TWMover.h"
#include "Player/TWTracking.h"
#include "test_framework.h"
#include "world.h"

namespace
{
	FQuat Euler(double Pitch, double Yaw, double Roll) { return FRotator(Pitch, Yaw, Roll).Quaternion(); }
}

TW_TEST(Tracking_WorldAndBack)
{
	const FVector O(100.0, -40.0, 7.0);
	// 左手系: Yaw +90 で前 (+X) は右 (+Y) を向く
	TW_NEAR(TWTracking::ToWorld(O, 90.0, FVector(10.0, 0.0, 160.0)), FVector(100.0, -30.0, 167.0), 1e-9);
	TW_NEAR(TWTracking::ToWorld(O, 90.0, FVector(0.0, 10.0, 0.0)), FVector(90.0, -40.0, 7.0), 1e-9);
	for (double Yaw = -400.0; Yaw < 400.0; Yaw += 37.0)
	{
		const FVector L(31.0, -12.0, 150.0);
		TW_NEAR(TWTracking::ToLocal(O, Yaw, TWTracking::ToWorld(O, Yaw, L)), L, 1e-9);
		TW_NEAR(TWTracking::YawQuat(Yaw).RotateVector(L), FRotator(0.0, Yaw, 0.0).RotateVector(L), 1e-9);
		const FTransform T(Euler(20.0, 30.0, -15.0), L);
		const FTransform W = T * FTransform(FRotator(0.0, Yaw, 0.0).Quaternion(), O);
		const FTransform Mine = TWTracking::ToWorld(O, Yaw, T);
		TW_NEAR(Mine.GetLocation(), W.GetLocation(), 1e-9);
		TW_NEAR(Mine.GetRotation().RotateVector(FVector(1.0, 2.0, 3.0)), W.GetRotation().RotateVector(FVector(1.0, 2.0, 3.0)), 1e-9);
	}
}

TW_TEST(Tracking_HeadStaysAboveFeet)
{
	const FVector Feet(500.0, 300.0, 1200.0);
	const FVector Head(42.0, -77.0, 163.0);
	for (double Yaw = -180.0; Yaw <= 180.0; Yaw += 30.0)
	{
		const FVector O = TWTracking::OriginFor(Feet, Yaw, Head, 20.0);
		TW_NEAR(TWTracking::ToWorld(O, Yaw, Head), Feet + FVector(0.0, 0.0, 183.0), 1e-9);
		// 回っても頭は動かない
		const FVector O2 = TWTracking::OriginAfterTurn(O, Yaw, Yaw + 45.0, Head);
		TW_NEAR(TWTracking::ToWorld(O2, Yaw + 45.0, Head), Feet + FVector(0.0, 0.0, 183.0), 1e-9);
		TW_NEAR(O2, TWTracking::OriginFor(Feet, Yaw + 45.0, Head, 20.0), 1e-9);
	}
}

/** 部屋の中を歩く → 移動へ渡す → 原点を置き直す、を ATWPawn と同じ順に回す */
TW_TEST(Tracking_RoomScaleLoopIsConsistent)
{
	double Yaw = 65.0;
	FVector Feet(0.0, 0.0, 0.0);
	FVector Last(10.0, 20.0, 160.0);
	FVector O = TWTracking::OriginFor(Feet, Yaw, Last, 0.0);
	const FVector Hand(45.0, 30.0, 110.0);
	for (int32 I = 1; I <= 200; ++I)
	{
		const FVector Now(10.0 + I * 0.5, 20.0 - I * 0.2, 160.0);
		const FVector HeadBefore = TWTracking::ToWorld(O, Yaw, Now);
		const FVector Delta = TWTracking::RoomDelta(Yaw, Last, Now);
		// 渡す量は「頭が足から離れたぶん」に等しい
		TW_NEAR(Delta, TWHorizontal(HeadBefore - Feet), 1e-9);
		if (I % 25 == 0)
		{
			O = TWTracking::OriginAfterTurn(O, Yaw, Yaw + 45.0, Now);
			Yaw += 45.0;
		}
		// 壁が無ければ、手はワールドで止まって見える
		const FVector HandBefore = TWTracking::ToWorld(O, Yaw, Hand);
		Feet += Delta;
		O = TWTracking::OriginFor(Feet, Yaw, Now, 0.0);
		TW_NEAR(TWTracking::ToWorld(O, Yaw, Hand), HandBefore, 1e-7);
		Last = Now;
	}
}

/** 本物の FTWMover でも、歩いて壁に当たると頭は壁の手前で止まり、離れれば素直に戻る */
TW_TEST(Tracking_RoomScaleAgainstWall)
{
	FTestWorld World;
	World.AddBox(FVector(0.0, 0.0, -50.0), FVector(1000.0, 1000.0, 50.0));
	World.AddBox(FVector(150.0, 0.0, 200.0), FVector(50.0, 1000.0, 200.0));      // 手前の面は X=100
	FTWMover Move;
	Move.Teleport(FVector(0.0, 0.0, 0.5));
	const double Yaw = 90.0;
	const double Dt = 1.0 / 72.0;
	FVector Last(0.0, 0.0, 165.0);
	FVector O = TWTracking::OriginFor(Move.Feet, Yaw, Last, 0.0);
	auto Walk = [&](const FVector& Now)
	{
		FTWMoveInput In;
		In.EyeHeight = Now.Z;
		In.RoomDelta = TWTracking::RoomDelta(Yaw, Last, Now);
		Move.Tick(Dt, In, World);
		O = TWTracking::OriginFor(Move.Feet, Yaw, Now, 0.0);
		Last = Now;
	};
	for (int32 I = 0; I < 40; ++I) { Walk(Last); }
	// Yaw=90 なので、追跡空間で左 (-Y) へ歩くとワールドの +X へ進む
	for (int32 I = 0; I < 144; ++I) { Walk(Last + FVector(0.0, -1.0, 0.0)); }
	const double Stop = TWTracking::ToWorld(O, Yaw, Last).X;
	TW_CHECKF(Stop > 60.0 && Stop < 75.0, "X=%f", Stop);
	for (int32 I = 0; I < 30; ++I) { Walk(Last + FVector(0.0, 1.0, 0.0)); }
	TW_NEAR(TWTracking::ToWorld(O, Yaw, Last).X, Stop - 30.0, 0.5);
}

TW_TEST(Tracking_Heading)
{
	for (double Yaw = -170.0; Yaw < 180.0; Yaw += 20.0)
	{
		for (double Pitch = -89.0; Pitch <= 89.0; Pitch += 8.9)
		{
			TW_NEAR(TWTracking::Wrap(TWTracking::Heading(Euler(Pitch, Yaw, 0.0), 0.0) - Yaw), 0.0, 1e-6);
		}
		// 真下・真上、さらに越えても前後が入れ替わらない
		TW_NEAR(TWTracking::Wrap(TWTracking::Heading(TWTracking::YawQuat(Yaw) * FQuat(FVector::RightVector, FMath::DegreesToRadians(100.0)), 0.0) - Yaw), 0.0, 1e-6);
		TW_NEAR(TWTracking::Wrap(TWTracking::Heading(TWTracking::YawQuat(Yaw) * FQuat(FVector::RightVector, FMath::DegreesToRadians(-100.0)), 0.0) - Yaw), 0.0, 1e-6);
	}
}

TW_TEST(Tracking_Palm)
{
	const FVector P(20.0, 15.0, 110.0);
	const FQuat Aim = Euler(10.0, 35.0, 0.0);
	const FTransform T = TWTracking::Palm(P, Aim, 0.0, FVector::ZeroVector, true);
	TW_NEAR(T.GetLocation(), P, 1e-9);
	TW_NEAR(T.GetRotation().RotateVector(FVector::ForwardVector), Euler(10.0, 35.0, 0.0).RotateVector(FVector::ForwardVector), 1e-9);
	// 正のピッチで銃口が上がり、横へは振れない
	const FTransform Up = TWTracking::Palm(P, Aim, 12.0, FVector::ZeroVector, true);
	TW_NEAR(Up.GetRotation().RotateVector(FVector::ForwardVector), Euler(22.0, 35.0, 0.0).RotateVector(FVector::ForwardVector), 1e-9);
	TW_NEAR(Up.GetRotation().RotateVector(FVector::RightVector), Aim.RotateVector(FVector::RightVector), 1e-9);
	// 左右で鏡像
	const FVector Off(1.0, 2.0, 3.0);
	TW_NEAR(TWTracking::Palm(P, FQuat::Identity, 0.0, Off, true).GetLocation() - P, FVector(1.0, 2.0, 3.0), 1e-9);
	TW_NEAR(TWTracking::Palm(P, FQuat::Identity, 0.0, Off, false).GetLocation() - P, FVector(1.0, -2.0, 3.0), 1e-9);
}

TW_TEST(Tracking_Facing)
{
	FTWRandom R(5);
	for (int32 I = 0; I < 2000; ++I)
	{
		const FVector F = FVector(R.Range(-1.0, 1.0), R.Range(-1.0, 1.0), R.Range(-1.0, 1.0)).GetSafeNormal();
		const FVector U = FVector(R.Range(-1.0, 1.0), R.Range(-1.0, 1.0), R.Range(-1.0, 1.0)).GetSafeNormal();
		if (F.IsZero() || FVector::CrossProduct(F, U).Size() < 0.01) { continue; }
		const FQuat Q = TWTracking::Facing(F, U);
		TW_NEAR(Q.RotateVector(FVector::ForwardVector), F, 1e-6);
		TW_NEAR(FVector::DotProduct(Q.RotateVector(FVector::RightVector), U), 0.0, 1e-6);
		TW_CHECK(FVector::DotProduct(Q.RotateVector(FVector::UpVector), U) > 0.0);
	}
	// 真上を向いても壊れない
	TW_NEAR(TWTracking::Facing(FVector::UpVector, FVector::UpVector).RotateVector(FVector::ForwardVector), FVector::UpVector, 1e-6);
}

TW_TEST(Tracking_StickAndTrigger)
{
	TW_NEAR(TWTracking::DeadZone(FVector2D(0.1, 0.05), 0.15, 0.9).Size(), 0.0, 1e-12);
	TW_NEAR(TWTracking::DeadZone(FVector2D(0.0, 0.95), 0.15, 0.9).Y, 1.0, 1e-9);
	TW_NEAR(TWTracking::DeadZone(FVector2D(0.6, -0.8), 0.15, 0.9).X, 0.6, 1e-9);
	TW_NEAR(TWTracking::ReelOf(0.5), 0.0, 1e-12);
	TW_NEAR(TWTracking::ReelOf(1.0), 1.0, 1e-12);
	double Latch = 0.0;
	TW_CHECK(TWTracking::Flick(0.9, 0.1, Latch) == 1);
	TW_CHECK(TWTracking::Flick(0.9, 0.1, Latch) == 0);
	TW_CHECK(TWTracking::Flick(0.4, 0.1, Latch) == 0);
	TW_CHECK(TWTracking::Flick(0.7, 0.1, Latch) == 0);
	TW_CHECK(TWTracking::Flick(0.1, 0.1, Latch) == 0);
	TW_CHECK(TWTracking::Flick(-0.9, 0.95, Latch) == 0);      // 上へ倒した(ジャンプ)ときは回らない
	TW_CHECK(TWTracking::Flick(-0.9, 0.1, Latch) == -1);
}

TW_TEST(Tracking_EyeDropAndBody)
{
	TW_NEAR(TWTracking::EyeDrop(165.0, 88.5), 0.0, 1e-9);
	TW_NEAR(TWTracking::EyeDrop(200.0, 95.0), 0.0, 1e-9);      // 背の高い人のカプセルは頭打ちでも、目は下げない
	TW_NEAR(TWTracking::EyeDrop(165.0, 47.0), 83.0, 1e-9);
	TW_NEAR(TWTracking::EyeDrop(82.0, 47.0), 0.0, 1e-9);       // 本当にしゃがんでいるときは下げない
	double Body = 170.0;
	for (int32 I = 0; I < 200; ++I) { Body = TWTracking::FollowYaw(Body, -100.0, 40.0, 0.0, 1.0 / 72.0); }
	TW_NEAR(TWTracking::Wrap(-100.0 - Body), 40.0, 0.05);      // 近い側を回り、40 度手前で止まる
	TW_NEAR(TWTracking::Wrap(540.0), -180.0, 1e-9);
	TW_NEAR(TWTracking::Wrap(-190.0), 170.0, 1e-9);
}

/** 腰の差し込み口の向き (TWRig.cpp の表) が、意図した方を向いているか */
TW_TEST(Tracking_HolsterDirections)
{
	const FVector Blade = FVector(0.309, 0.0, 0.951);          // 握りの軸に沿って親指側 = 刃の向き
	TW_CHECK(FRotator(-80.0, 0.0, 0.0).RotateVector(FVector::ForwardVector).Z < -0.95);     // 銃口は下
	TW_CHECK(FRotator(-80.0, 0.0, 0.0).RotateVector(FVector::UpVector).X > 0.95);           // 照準器は前、握りは後ろ
	TW_CHECK(FRotator(0.0, -90.0, 180.0).RotateVector(Blade).Z < -0.9);                     // 胸のナイフは刃が下
	TW_CHECK(FRotator(0.0, 180.0, 90.0).RotateVector(Blade).Y < -0.9);                      // 腰の後ろのナイフは刃が左、柄が右
}
