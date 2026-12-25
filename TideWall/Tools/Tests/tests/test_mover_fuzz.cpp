// TW_NEEDS: Mover
// 移動の乱数試験。でたらめな街・入力・処理落ちを大量に与え、壊れない約束だけを確かめる。
//   TW_FUZZ=倍率 で回数を増やせる。TW_SEED=番号 でその 1 本だけを詳しく再現する(City と Crushers)
#include <cstdio>
#include <cstdlib>

#include "Core/TWMover.h"
#include "test_framework.h"
#include "world.h"

namespace
{
	int FuzzScale()
	{
		const char* const E = std::getenv("TW_FUZZ");
		return E != nullptr ? FMath::Max(1, std::atoi(E)) : 1;
	}
	int OnlySeed()
	{
		const char* const E = std::getenv("TW_SEED");
		return E != nullptr ? std::atoi(E) : -1;
	}

	FVector RandomUnit(FTWRandom& Rng)
	{
		for (;;)
		{
			const FVector V(Rng.Range(-1, 1), Rng.Range(-1, 1), Rng.Range(-1, 1));
			const double L = V.Size();
			if (L > 0.1 && L < 1.0)
			{
				return V / L;
			}
		}
	}

	ETWSurface RandomSurface(FTWRandom& Rng)
	{
		return static_cast<ETWSurface>(Rng.Index(static_cast<int32>(ETWSurface::Count)));
	}

	/** 箱・坂・薄い壁・段・柱・傾いた箱を散らした街 */
	void BuildCity(FTestWorld& W, FTWRandom& Rng, bool bBodies)
	{
		W.AddGround();
		constexpr double S = 1800.0;
		// 外周。薄い壁なので、すり抜ければ外へ出る
		W.AddBoxMinMax(FVector(S, -S, 0), FVector(S + 5, S, 6000));
		W.AddBoxMinMax(FVector(-S - 5, -S, 0), FVector(-S, S, 6000));
		W.AddBoxMinMax(FVector(-S, S, 0), FVector(S, S + 5, 6000));
		W.AddBoxMinMax(FVector(-S, -S - 5, 0), FVector(S, -S, 6000));
		W.AddBoxMinMax(FVector(-S, -S, 6000), FVector(S, S, 6005));
		const int32 Count = 18 + Rng.Index(30);
		for (int32 I = 0; I < Count; ++I)
		{
			const FVector P(Rng.Range(-S, S), Rng.Range(-S, S), 0.0);
			const uint8 Flags = Rng.Index(6) == 0 ? static_cast<uint8>(1u << Rng.Index(3)) : static_cast<uint8>(0);
			const FTestMaterial Mat(RandomSurface(Rng), Flags);
			const double Yaw = Rng.Index(2) == 0 ? 90.0 * Rng.Index(4) : Rng.Range(0, 360);
			switch (Rng.Index(9))
			{
			case 0:
			case 1: // 建物
			{
				const double H = Rng.Range(20, 1400) * 0.5;
				W.AddBox(P + FVector(0, 0, H), FVector(Rng.Range(40, 400), Rng.Range(40, 400), H), FRotator(0, Yaw, 0).Quaternion(), Mat);
				break;
			}
			case 2: // 薄い壁
			{
				const double H = Rng.Range(30, 900) * 0.5;
				W.AddBox(P + FVector(0, 0, H + Rng.Range(0, 200) * Rng.Index(2)), FVector(Rng.Range(80, 400), 2.5, H), FRotator(0, Yaw, 0).Quaternion(), Mat);
				break;
			}
			case 3: // 坂
				W.AddRamp(P, Yaw, Rng.Range(100, 900), Rng.Range(20, 900), Rng.Range(60, 500), Mat);
				break;
			case 4: // 階段
			{
				const double Tread = Rng.Range(18, 45), Riser = Rng.Range(8, 44);
				const FQuat Q = FRotator(0, Yaw, 0).Quaternion();
				const int32 N = 3 + Rng.Index(9);
				for (int32 K = 0; K < N; ++K)
				{
					const double L = Tread * (N - K);
					W.AddBox(P + Q.RotateVector(FVector(Tread * K + L * 0.5, 0, 0)) + FVector(0, 0, Riser * (K + 0.5)), FVector(L * 0.5, 90, Riser * 0.5), Q, Mat);
				}
				break;
			}
			case 5: // 浮いた床・梁
				W.AddBox(P + FVector(0, 0, Rng.Range(60, 900)), FVector(Rng.Range(10, 300), Rng.Range(10, 300), Rng.Range(2.5, 40)), FRotator(0, Yaw, 0).Quaternion(), Mat);
				break;
			case 6: // 傾いた箱
				W.AddBox(P + FVector(0, 0, Rng.Range(0, 400)), FVector(Rng.Range(20, 250), Rng.Range(20, 250), Rng.Range(5, 200)), FRotator(Rng.Range(-60, 60), Yaw, Rng.Range(-60, 60)).Quaternion(), Mat);
				break;
			case 7: // 丸柱
				W.AddColumn(P, Rng.Range(8, 250), Rng.Range(30, 1200), 5 + Rng.Index(14), Mat);
				break;
			default: // 屋根
			{
				const double Rise = Rng.Range(100, 600);
				const double Half = Rise / FMath::Tan(FMath::DegreesToRadians(Rng.Range(25, 60)));
				const double Z = Rng.Range(0, 500), Len = Rng.Range(100, 500);
				const FQuat Q = FRotator(0, Yaw, 0).Quaternion();
				TArray<FVector> Pts;
				for (const double Y : { -Len, Len })
				{
					Pts.Add(P + FVector(0, 0, Z) + Q.RotateVector(FVector(-Half, Y, 0)));
					Pts.Add(P + FVector(0, 0, Z) + Q.RotateVector(FVector(Half, Y, 0)));
					Pts.Add(P + FVector(0, 0, Z) + Q.RotateVector(FVector(0, Y, Rise)));
				}
				W.AddConvex(Pts, FTestMaterial(ETWSurface::Roof));
				break;
			}
			}
		}
		if (bBodies)
		{
			for (int32 I = 0; I < 3; ++I)
			{
				// 人を挟み潰さないよう、床や壁から離して動かす
				const FVector C(Rng.Range(-900, 900), Rng.Range(-900, 900), Rng.Range(500, 1500));
				const FVector A = RandomUnit(Rng) * Rng.Range(20, 250);
				const double Rate = Rng.Range(0.3, 1.5), Spin = Rng.Range(-60, 60);
				const int32 B = W.AddBody(FVector(Rng.Range(20, 200), Rng.Range(20, 200), Rng.Range(10, 80)), C, FQuat::Identity, FTestMaterial(RandomSurface(Rng)));
				W.SetBodyPath(B, [=](double T) { return FTransform(FRotator(0, Spin * T, 0).Quaternion(), C + A * FMath::Sin(T * Rate)); });
			}
		}
	}

	struct FFuzzStats
	{
		int64 Ticks = 0;
		int ModeCount[8] = {};
		int Mantles = 0, Hooks = 0, WallRuns = 0, Climbs = 0, Stuck = 0, Zips = 0, Slides = 0, Grabs = 0;
		double WorstPen = 0.0;
		double TopSpeed = 0.0;
		double LongestStall = 0.0;
		int64 Queries = 0;
	};

	/** 1 本分。壊れたら種と時刻を報告する */
	void RunSeed(int Seed, FFuzzStats& Stats, bool bVerbose)
	{
		FTWRandom Rng(static_cast<uint32>(Seed) * 7919u + 17u);
		FTestWorld W;
		const bool bBodies = Seed % 3 == 0;
		BuildCity(W, Rng, bBodies);
		FTWMover M;
		// 空いた場所から始める
		for (int32 I = 0; I < 200; ++I)
		{
			M.Teleport(FVector(Rng.Range(-1600, 1600), Rng.Range(-1600, 1600), Rng.Range(1, 1500)));
			if (W.Clearance(M.Center(), 26.0, M.HalfHeight()) > 5.0)
			{
				break;
			}
		}
		if (W.Penetration(M.Center(), 26.0, M.HalfHeight()) > 0.0)
		{
			return;
		}
		for (int32 I = 0; I < 4; ++I)
		{
			M.HookPoints.Add(FVector(Rng.Range(-1700, 1700), Rng.Range(-1700, 1700), Rng.Range(200, 2500)));
		}
		FTWMoveInput In;
		FVector HandRel[2] = { FVector(30, -20, 110), FVector(30, 20, 110) };
		FVector HandGoal[2] = { HandRel[0], HandRel[1] };
		// 0,1=走り回る 2=手で登る 3=フック 4=全部を乱打
		const int Style = Rng.Index(5);
		const int JumpOdds = Style == 4 ? 25 : (Style == 3 ? 90 : 160);
		double Now = 0.0, NextChange = 0.0, SafeTime = 0.0;
		int32 Sprinting = 0;
		ETWMove PrevMode = M.Mode;
		for (int32 T = 0; T < 900; ++T)
		{
			// --- 入力
			if (Now >= NextChange)
			{
				NextChange = Now + Rng.Range(0.05, 1.6);
				In.ViewYaw = Rng.Range(-180, 180);
				const double Tilt = Rng.Index(5) == 0 ? 0.0 : (Rng.Index(3) == 0 ? Rng.Unit() : 1.0);
				const double Angle = Rng.Range(0, 2 * UE_DOUBLE_PI);
				In.Stick = Rng.Index(3) == 0 ? FVector2D(FMath::Cos(Angle), FMath::Sin(Angle)) * Tilt : FVector2D(0.0, Tilt);
				Sprinting = Rng.Index(3);
				In.bCrouch = Rng.Index(5) == 0;
				In.bJumpHeld = Rng.Index(3) != 0;
				In.EyeHeight = Rng.Index(6) == 0 ? Rng.Range(60, 200) : 165.0;
				In.RoomDelta = Rng.Index(5) == 0 ? FVector(Rng.Range(-4, 4), Rng.Range(-4, 4), 0) : FVector::ZeroVector;
				for (int32 H = 0; H < 2; ++H)
				{
					HandGoal[H] = FVector(Rng.Range(-60, 60), Rng.Range(-60, 60), Rng.Range(20, 210));
					if (Style == 2)
					{
						// 進む向きの前へ手を出す
						HandGoal[H] = FRotator(0, In.ViewYaw, 0).Quaternion().RotateVector(FVector(Rng.Range(25, 60), H == 0 ? -20 : 20, Rng.Range(60, 200)));
					}
					In.Hands[H].bGrip = Style == 2 ? Rng.Index(4) != 0 : (Style == 4 && Rng.Index(3) == 0);
					In.Hands[H].bCanClimb = Rng.Index(4) != 0;
					In.Hands[H].bTracked = Rng.Index(20) != 0;
					In.Hands[H].Reel = Rng.Index(2) == 0 ? 1.0 : (Rng.Index(2) == 0 ? 0.0 : Rng.Unit());
					const bool bHeld = Style >= 3 && Rng.Index(3) != 0;
					In.Hands[H].bHookPressed = bHeld && !In.Hands[H].bHookHeld;
					In.Hands[H].bHookHeld = bHeld;
					FVector D = RandomUnit(Rng);
					D.Z = FMath::Abs(D.Z);
					In.Hands[H].AimDir = D;
				}
				if (Rng.Index(40) == 0)
				{
					M.Launch(RandomUnit(Rng) * Rng.Range(100, 4000), Rng.Index(2) == 0);
				}
				if (Rng.Index(50) == 0)
				{
					M.StartZip({ M.Feet + FVector(0, 0, 200), M.Feet + FVector(Rng.Range(-900, 900), Rng.Range(-900, 900), Rng.Range(-100, 300)), M.Feet + FVector(Rng.Range(-1500, 1500), Rng.Range(-1500, 1500), 100) }, Rng.Range(0, 200), Rng.Index(3));
					Stats.Zips += M.Mode == ETWMove::Zip;
				}
			}
			In.bSprint = Sprinting != 0;
			In.bJumpPressed = Rng.Index(JumpOdds) == 0;
			double Dt = Rng.Index(3) == 0 ? 1.0 / 90.0 : 1.0 / 72.0;
			if (Rng.Index(60) == 0)
			{
				Dt = Rng.Range(0.02, bBodies ? 0.1 : 0.4);
			}
			for (int32 H = 0; H < 2; ++H)
			{
				HandRel[H] += (HandGoal[H] - HandRel[H]) * FMath::Min(1.0, Dt * 6.0);
				In.Hands[H].Pos = M.Feet + HandRel[H];
				In.Hands[H].AimOrigin = In.Hands[H].Pos + In.Hands[H].AimDir * 8.0;
			}

			// --- 進める
			const FVector Before = M.Center();
			const double HalfBefore = M.HalfHeight();
			W.Advance(FMath::Min(Dt, 0.1));
			const int64 Q0 = W.NumQueries;
			M.Tick(Dt, In, W);
			Stats.Queries += W.NumQueries - Q0;
			In.Hands[0].bHookPressed = In.Hands[1].bHookPressed = false;
			Now += Dt;
			++Stats.Ticks;
			++Stats.ModeCount[static_cast<int>(M.Mode)];
			Stats.Mantles += M.Events.bMantle;
			Stats.WallRuns += M.Events.bWallRunStart;
			Stats.Slides += M.Events.bSlideStart;
			Stats.Grabs += M.Events.bGrabbed[0] + M.Events.bGrabbed[1];
			Stats.Hooks += M.Events.bHookAttached[0] + M.Events.bHookAttached[1];
			Stats.Climbs += M.Mode == ETWMove::WallClimb && PrevMode != ETWMove::WallClimb;
			Stats.TopSpeed = FMath::Max(Stats.TopSpeed, M.Velocity.Size());

			// --- 約束
			const int Mode = static_cast<int>(M.Mode);
			TW_REQUIRE(!M.Feet.ContainsNaN() && !M.Velocity.ContainsNaN());
			FTWHit Deep;
			const double Pen = W.Penetration(M.Center(), M.Cfg.CapsuleRadius, M.HalfHeight(), &Deep);
			Stats.WorstPen = FMath::Max(Stats.WorstPen, Pen);
			if (bVerbose)
			{
				std::printf("%4d t=%.3f dt=%.3f m=%d feet=(%.1f %.1f %.1f) v=(%.0f %.0f %.0f) half=%.1f pen=%.3f n=(%.2f %.2f %.2f) stick=(%.2f %.2f) yaw=%.0f c=%d\n", T, Now, Dt, Mode, M.Feet.X, M.Feet.Y, M.Feet.Z, M.Velocity.X, M.Velocity.Y, M.Velocity.Z, M.HalfHeight(), Pen, Deep.Normal.X, Deep.Normal.Y, Deep.Normal.Z, In.Stick.X, In.Stick.Y, In.ViewYaw, In.bCrouch);
			}
			TW_CHECKF(Pen <= 1.0, "seed=%d tick=%d mode=%d めり込み %.2f 深い面 body=%d", Seed, T, Mode, Pen, Deep.Body);
			TW_CHECKF(M.Velocity.Size() <= M.Cfg.MaxSpeed + 1e-6, "seed=%d tick=%d %f", Seed, T, M.Velocity.Size());
			TW_CHECKF(!W.IsInsideSolid(M.Center()), "seed=%d tick=%d mode=%d 中心が中にある", Seed, T, Mode);
			// 移動量は速度の上限で縛られる(段差・足場・手の分だけ余裕をみる)
			const double Step = FVector::Dist(Before, M.Center());
			TW_CHECKF(Step <= M.Cfg.MaxSpeed * FMath::Min(Dt, 0.1) + 140.0 + FMath::Abs(HalfBefore - M.HalfHeight()), "seed=%d tick=%d mode=%d 飛び %.1f", Seed, T, Mode, Step);
			TW_CHECKF(FMath::Abs(M.Feet.X) < 1800 && FMath::Abs(M.Feet.Y) < 1800 && M.Feet.Z > -1 && M.Feet.Z < 6000, "seed=%d tick=%d mode=%d すり抜け (%.0f %.0f %.0f)", Seed, T, Mode, M.Feet.X, M.Feet.Y, M.Feet.Z);
			if (PrevMode == ETWMove::Mantle && M.Mode != ETWMove::Mantle)
			{
				TW_CHECKF(Pen < 0.1 || bBodies, "seed=%d tick=%d 乗り越えの終点がめり込む %.2f", Seed, T, Pen);
			}
			PrevMode = M.Mode;

			// --- 立ち往生: 倒した向きが 1 m 空いているのに 1 秒以上ほとんど進めない
			const FVector Fwd = FRotator(0, In.ViewYaw, 0).Quaternion().RotateVector(FVector(In.Stick.Y, In.Stick.X, 0));
			const double Horizontal = FVector::DistXY(Before, M.Center()) / FMath::Min(Dt, 0.1);
			bool bShouldMove = Fwd.Size() > 0.6 && Horizontal < 25.0 && !M.IsHooked() && (M.IsGrounded() || M.Mode == ETWMove::Air) && In.RoomDelta.IsZero();
			if (bShouldMove)
			{
				FTWHit Ahead;
				const FVector C = M.Center() + FVector(0, 0, 3.0);
				bShouldMove = !W.SweepCapsule(C, C + Fwd.GetSafeNormal() * 100.0, 26.0, M.HalfHeight(), Ahead);
			}
			SafeTime = bShouldMove ? SafeTime + Dt : 0.0;
			Stats.LongestStall = FMath::Max(Stats.LongestStall, SafeTime);
			if (SafeTime > 1.0)
			{
				++Stats.Stuck;
				TW_CHECKF(false, "seed=%d tick=%d mode=%d 立ち往生 (%.0f %.0f %.0f)", Seed, T, Mode, M.Feet.X, M.Feet.Y, M.Feet.Z);
				SafeTime = -1e9;
			}
		}
	}
}

TW_TEST(MoverFuzz_City)
{
	FFuzzStats Stats;
	if (OnlySeed() >= 0)
	{
		RunSeed(OnlySeed(), Stats, true);
		return;
	}
	const int Count = 150 * FuzzScale();
	for (int Seed = 0; Seed < Count; ++Seed)
	{
		RunSeed(Seed, Stats, false);
	}
	std::printf("  %d 本 %lld フレーム: 地上 %d 空中 %d 滑り %d 壁 %d 駆上 %d 手 %d 乗越 %d 滑車 %d\n", Count, static_cast<long long>(Stats.Ticks), Stats.ModeCount[0], Stats.ModeCount[1], Stats.ModeCount[2], Stats.ModeCount[3], Stats.ModeCount[4], Stats.ModeCount[5], Stats.ModeCount[6], Stats.ModeCount[7]);
	std::printf("  壁走り %d 駆け上がり %d 乗り越え %d フック %d 掴み %d 滑り %d 滑車 %d / 最大めり込み %.3fcm 最高 %.0fcm/s 問い合わせ %.1f/フレーム 最長の足踏み %.2fs\n", Stats.WallRuns, Stats.Climbs, Stats.Mantles, Stats.Hooks, Stats.Grabs, Stats.Slides, Stats.Zips, Stats.WorstPen, Stats.TopSpeed, double(Stats.Queries) / double(FMath::Max<int64>(1, Stats.Ticks)), Stats.LongestStall);
	TW_CHECK(Stats.WallRuns > 50 && Stats.Mantles > 40 && Stats.Hooks > 50 && Stats.Climbs > 20 && Stats.Grabs > 4 && Stats.ModeCount[0] > Stats.Ticks / 4);
}

TW_TEST(MoverFuzz_ThinWallTunnel)
{
	// 5 cm の壁へ最高速で、あらゆる角度・位置・フレーム時間でぶつける
	FTWRandom Rng(99);
	const int Count = 1500 * FuzzScale();
	int Through = 0;
	double WorstPen = 0.0;
	for (int I = 0; I < Count; ++I)
	{
		FTestWorld W;
		const FQuat Q = FRotator(Rng.Range(-40, 40), Rng.Range(-180, 180), Rng.Range(-40, 40)).Quaternion();
		const FVector N = Q.GetAxisX();
		W.AddBox(FVector::ZeroVector, FVector(2.5, 5000, 5000), Q);
		FTWMover M;
		const FVector Start = N * Rng.Range(80, 260) + Q.GetAxisY() * Rng.Range(-400, 400) + Q.GetAxisZ() * Rng.Range(-400, 400);
		M.Teleport(Start - FVector(0, 0, 85));
		if (W.Clearance(M.Center(), 26, M.HalfHeight()) < 1.0)
		{
			continue;
		}
		FVector D = (RandomUnit(Rng) - N * 1.2).GetSafeNormal();
		if ((D | N) > 0)
		{
			D = -D;
		}
		M.Launch(D * 9999.0, true);
		FTWMoveInput In;
		In.Stick = FVector2D(0, 1);
		In.ViewYaw = FMath::RadiansToDegrees(FMath::Atan2(D.Y, D.X));
		const double Dt = Rng.Range(1.0 / 120.0, 0.12);
		for (int T = 0; T < 12; ++T)
		{
			M.Tick(Dt, In, W);
			WorstPen = FMath::Max(WorstPen, W.Penetration(M.Center(), 26, M.HalfHeight()));
		}
		if ((M.Center() | N) < 0.0)
		{
			++Through;
		}
	}
	std::printf("  5cm の壁に 3200cm/s で %d 回: 貫通 %d, 最大めり込み %.4fcm\n", Count, Through, WorstPen);
	TW_CHECK(Through == 0 && WorstPen < 0.1);
}

TW_TEST(MoverFuzz_Crushers)
{
	// 速い物体が床・壁・人を構わず押し潰す。潰されている間はめり込みを許すが、外へは出さず、空いたら必ず直る
	const int Count = 60 * FuzzScale();
	double Worst = 0.0;
	int Squeezed = 0;
	int Escaped = 0;
	for (int Seed = 0; Seed < Count; ++Seed)
	{
		if (OnlySeed() >= 0 && OnlySeed() != Seed)
		{
			continue;
		}
		FTWRandom Rng(static_cast<uint32>(Seed) + 4242u);
		FTestWorld W;
		W.AddGround();
		constexpr double S = 400.0;
		W.AddBoxMinMax(FVector(S, -S, 0), FVector(S + 5, S, 6000));
		W.AddBoxMinMax(FVector(-S - 5, -S, 0), FVector(-S, S, 6000));
		W.AddBoxMinMax(FVector(-S, S, 0), FVector(S, S + 5, 6000));
		W.AddBoxMinMax(FVector(-S, -S - 5, 0), FVector(S, -S, 6000));
		int32 Bodies[4];
		for (int32& B : Bodies)
		{
			const FVector C(Rng.Range(-S, S), Rng.Range(-S, S), Rng.Range(0, 500));
			// 仕掛けの速さは 500cm/s まで。これより速い物が「自分も薄い壁へ突き抜けながら」人の中心まで呑むと、
			// 壁は物体の中に隠れて問い合わせでは見えないため、反対側へ押し出されることがある(窓口の限界)
			const double Reach = Rng.Range(50, 400);
			const FVector A = RandomUnit(Rng) * Reach;
			const double Rate = FMath::Min(Rng.Range(0.5, 3.0), 500.0 / Reach), Spin = Rng.Range(-90, 90);
			B = W.AddBody(FVector(Rng.Range(20, 200), Rng.Range(20, 200), Rng.Range(10, 200)), C, FQuat::Identity);
			W.SetBodyPath(B, [=](double T) { return FTransform(FRotator(Spin * T * 0.3, Spin * T, 0).Quaternion(), C + A * FMath::Sin(T * Rate)); });
		}
		FTWMover M;
		M.Teleport(FVector(0, 0, 700));
		FTWMoveInput In;
		In.Stick = FVector2D(0, 1);
		for (int32 T = 0; T < 500; ++T)
		{
			if (T % 40 == 0)
			{
				In.ViewYaw = Rng.Range(-180, 180);
				In.bJumpPressed = true;
			}
			const double Dt = Rng.Index(20) == 0 ? 0.1 : 1.0 / 72.0;
			W.Advance(Dt);
			M.Tick(Dt, In, W);
			In.bJumpPressed = false;
			TW_REQUIRE(!M.Feet.ContainsNaN() && !M.Velocity.ContainsNaN());
			if (!(FMath::Abs(M.Feet.X) < S && FMath::Abs(M.Feet.Y) < S && M.Feet.Z > -90))
			{
				++Escaped;
				std::printf("  seed=%d tick=%d 外へ押し出された (%.0f %.0f %.0f)\n", Seed, T, M.Feet.X, M.Feet.Y, M.Feet.Z);
				break;
			}
			FTWHit Deep;
			const double Pen = W.Penetration(M.Center(), 26, M.HalfHeight(), &Deep);
			if (OnlySeed() == Seed)
			{
				std::printf("%3d dt=%.3f m=%d feet=(%.1f %.1f %.1f) v=(%.0f %.0f %.0f) half=%.1f pen=%.2f body=%d n=(%.2f %.2f %.2f)\n", T, Dt, static_cast<int>(M.Mode), M.Feet.X, M.Feet.Y, M.Feet.Z, M.Velocity.X, M.Velocity.Y, M.Velocity.Z, M.HalfHeight(), Pen, Deep.Body, Deep.Normal.X, Deep.Normal.Y, Deep.Normal.Z);
			}
			Worst = FMath::Max(Worst, Pen);
			Squeezed += Pen > 1.0;
		}
		for (const int32 B : Bodies)
		{
			W.DestroyBody(B);
		}
		for (int32 T = 0; T < 40; ++T)
		{
			W.Advance(1.0 / 72.0);
			M.Tick(1.0 / 72.0, In, W);
		}
		TW_CHECKF(W.Penetration(M.Center(), 26, M.HalfHeight()) < 0.05, "seed=%d 潰された後に直らない", Seed);
	}
	std::printf("  押し潰し %d 本: 1cm 超のフレーム %d / %d, 最大 %.1fcm, 壁の外へ %d 本\n", Count, Squeezed, Count * 500, Worst, Escaped);
	// 既知の限界: 中心まで呑まれると壁が見えない。実測は 2400 本中 3 本(既定の 60 本では 0 本)
	TW_CHECK(Escaped <= Count / 500);
	TW_CHECK(OnlySeed() >= 0 || Squeezed < Count * 500 / 50);
}

TW_TEST(MoverFuzz_SameWall)
{
	// 1 枚の壁だけで跳び続けたときに、どれだけ登れてしまうか(数値の報告用)
	FTestWorld W;
	W.AddGround();
	W.AddBoxMinMax(FVector(-50000, 60, 0), FVector(50000, 100, 20000));
	FTWMover M;
	M.Teleport(FVector(0, 0, 200));
	M.Launch(FVector(700, 50, 300), true);
	FTWMoveInput In;
	In.bJumpHeld = true;
	In.Stick = FVector2D(0.7, 0.7);
	double Run = 0.0;
	double Top = 0.0;
	int Jumps = 0;
	for (int32 T = 0; T < 720; ++T)
	{
		Run = M.Mode == ETWMove::WallRun ? Run + 1.0 / 72.0 : 0.0;
		In.bJumpPressed = Run > 0.1;
		M.Tick(1.0 / 72.0, In, W);
		Jumps += M.Events.bWallJump;
		Top = FMath::Max(Top, M.Feet.Z);
	}
	std::printf("  同じ壁だけで 10s: 壁ジャンプ %d 回, 高さ 200 → %.0fcm\n", Jumps, M.Feet.Z);
	TW_CHECK(!M.Feet.ContainsNaN());
	TW_CHECKF(Top < 200.0 + 520.0, "top=%.0f", Top);                 // 最初の蹴りで届く高さより上へは登れない
	TW_CHECKF(M.Feet.X > 3500.0, "x=%.0f", M.Feet.X);                // 壁沿いに走り続けることはできる
}
