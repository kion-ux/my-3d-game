// TW_NEEDS: Mover
// 空中ダッシュ・二段跳び・滑走跳び・集中中の重力
#include <cstdio>

#include "Core/TWMover.h"
#include "test_framework.h"
#include "world.h"

namespace
{
	const double Rates[] = { 1.0 / 30.0, 1.0 / 72.0, 1.0 / 120.0 };

	struct FDash
	{
		FTestWorld World;
		FTWMover M;
		FTWMoveInput In;
		double Dt = 1.0 / 72.0;
		double Now = 0.0;
		int32 Dashes = 0, AirJumps = 0, WallRuns = 0, WallJumps = 0, Mantles = 0, SlideJumps = 0, Refills = 0;
		double Pen = 0.0, Top = -1e9;

		FDash() { In.bJumpHeld = true; In.bSprint = true; }
		void Tick(bool bJump = false)
		{
			World.Advance(Dt);
			for (FTWHandInput& Hand : In.Hands)
			{
				Hand.bTracked = true;
				Hand.Pos = Hand.AimOrigin = M.Feet + FVector(25.0, 0.0, 110.0);
			}
			In.bJumpPressed = bJump;
			M.Tick(Dt, In, World);
			In.Hands[0].bHookPressed = In.Hands[1].bHookPressed = false;
			Now += Dt;
			const FTWMoveEvents& E = M.Events;
			Dashes += E.bAirDash; AirJumps += E.bAirJump; WallRuns += E.bWallRunStart; WallJumps += E.bWallJump; Mantles += E.bMantle; SlideJumps += E.bSlideJump; Refills += E.bDashRefill;
			Pen = FMath::Max(Pen, World.Penetration(M.Center(), M.Cfg.CapsuleRadius, M.HalfHeight()));
			Top = FMath::Max(Top, M.Feet.Z);
			TW_CHECK(M.DashLeft >= 0 && M.DashLeft <= M.Cfg.AirDashes && !M.Feet.ContainsNaN() && !M.Velocity.ContainsNaN());
		}
		void Run(double Seconds)
		{
			for (double T = 0.0; T < Seconds - 1e-9; T += Dt) { Tick(); }
		}
		void Stick(double X, double Y) { In.Stick = FVector2D(X, Y); }
		void Drop(const FVector& Feet, const FVector& V)
		{
			M.Teleport(Feet);
			M.Launch(V, true);
		}
	};
}

TW_TEST(Dash_SpeedAndKeep)
{
	double Far[3] = {};
	int32 N = 0;
	for (const double Dt : Rates)
	{
		FDash D;
		D.Dt = Dt;
		D.World.AddGround(-100000.0);
		D.Drop(FVector(0, 0, 5000), FVector(760, 0, 300));
		D.Stick(0, 1);
		D.Tick(true);
		TW_CHECK(D.Dashes == 1 && D.M.IsDashing() && D.M.DashLeft == 1);
		TW_NEAR(D.M.Events.DashDir, FVector::ForwardVector, 1e-9);
		TW_NEAR(D.M.Velocity, FVector(1500, 0, 90), 1e-6);
		double Time = Dt;
		while (D.M.IsDashing())
		{
			TW_NEAR(D.M.Velocity.Z, 90.0, 1e-6);
			D.Tick();
			Time += Dt;
		}
		TW_NEAR(D.M.DashAge, Time, Dt + 1e-6);
		Far[N++] = D.M.Feet.X + D.M.Velocity.X * (0.3 - Time);
		TW_NEAR(Time, 0.16, Dt + 1.0 / 120.0);
		TW_NEAR(D.M.Velocity.X, 760.0 + 0.78 * 740.0, 1e-6);
		// 横へ。前の勢いは捨て、横へ足したぶんの 78 % が残る
		D.Stick(1, 0);
		D.Tick(true);
		TW_NEAR(D.M.Events.DashDir, FVector(0, 1, 0), 1e-9);
		D.Run(0.25);
		TW_NEAR(D.M.Velocity.Y, 1170.0, 1.0);
		TW_NEAR(D.M.Velocity.X, 0.0, 1.0);
		// 使い切ったら何も起きない
		D.Tick(true);
		D.Run(0.2);
		TW_CHECK(D.Dashes == 2 && D.AirJumps == 0 && D.M.DashLeft == 0);
		D.M.RefundDash();
		D.Tick(true);
		TW_CHECK(D.Dashes == 3 && D.Refills == 1);
		for (int32 I = 0; I < 5; ++I) { D.M.RefundDash(); }
		TW_CHECK(D.M.DashLeft == 2);
		// 元から速ければ遅くしない
		D.Drop(FVector(0, 0, 5000), FVector(2400, 0, 0));
		D.Stick(0, 1);
		D.Tick(true);
		D.Run(0.3);
		TW_NEAR(D.M.Velocity.X, 2400.0, 1e-6);
		// 何度つないでも 1500 を超えない
		D.Drop(FVector(0, 0, 5000), FVector::ZeroVector);
		for (int32 I = 0; I < 12; ++I)
		{
			D.M.RefundDash();
			D.Tick(true);
			D.Run(0.25);
		}
		TW_CHECKF(D.M.Velocity.Size2D() <= 1500.0 + 1e-6 && D.M.Velocity.Size2D() > 1450.0, "%f", D.M.Velocity.Size2D());
	}
	std::printf("  ダッシュ: 0.3s の到達 30/72/120fps = %.0f / %.0f / %.0f cm\n", Far[0], Far[1], Far[2]);
	TW_CHECK(FMath::Abs(Far[0] - Far[2]) < 15.0 && FMath::Abs(Far[1] - Far[2]) < 15.0);
}

TW_TEST(Dash_AirJump)
{
	for (const double Dt : Rates)
	{
		FDash D;
		D.Dt = Dt;
		D.World.AddGround();
		D.M.Teleport(FVector(0, 0, 1));
		D.Run(0.2);
		D.Stick(0, 1);
		D.Run(0.4);
		D.Tick(true);
		TW_CHECK(D.M.DashLeft == 2);                        // 地面からは使わない
		D.Run(0.4);
		D.Stick(0, 0);
		const double V = D.M.Velocity.X, Z = D.M.Feet.Z;
		D.Tick(true);
		TW_CHECK(D.AirJumps == 1 && D.M.DashLeft == 1 && D.Dashes == 0);
		TW_NEAR(D.M.Velocity.X, V, 1.0);
		D.Run(1.0);
		TW_NEAR(D.Top, Z + 600.0 * 600.0 / 2160.0, 6.0);
		// 着地の直前に押したジャンプは、地面からのジャンプになる
		while (!(D.M.Velocity.Z < 0.0 && D.M.Feet.Z < 0.06 * -D.M.Velocity.Z) && D.Now < 6.0) { D.Tick(); }
		TW_CHECK(!D.M.IsGrounded());
		D.Tick(true);
		TW_CHECK(D.AirJumps == 1 && D.Dashes == 0);
		int32 Ground = 0;
		for (int32 I = 0; I < 12 && Ground == 0; ++I) { Ground += D.M.Events.bJumped; D.Tick(); }
		TW_CHECK(Ground == 1 && D.AirJumps == 1 && D.M.DashLeft == 2);
	}
	// 0 回にすれば昔のまま
	FDash Old;
	Old.M.Cfg.AirDashes = 0;
	Old.Drop(FVector(0, 0, 2000), FVector(500, 0, 0));
	Old.Tick(true);
	TW_CHECK(Old.Dashes == 0 && Old.AirJumps == 0 && Old.M.DashLeft == 0);
}

TW_TEST(Dash_NeverTunnels)
{
	int32 Total = 0;
	for (const double Dt : Rates)
	{
		FTWRandom Rng(77);
		FDash D;
		D.Dt = Dt;
		D.World.AddGround(-3000.0);
		// 5 cm の壁で囲んだ部屋。天井と床も 5 cm
		D.World.AddBoxMinMax(FVector(600, -600, 0), FVector(605, 600, 900));
		D.World.AddBoxMinMax(FVector(-605, -600, 0), FVector(-600, 600, 900));
		D.World.AddBoxMinMax(FVector(-605, 600, 0), FVector(605, 605, 900));
		D.World.AddBoxMinMax(FVector(-605, -605, 0), FVector(605, -600, 900));
		D.World.AddBoxMinMax(FVector(-605, -605, -5), FVector(605, 605, 0));
		D.World.AddBoxMinMax(FVector(-605, -605, 900), FVector(605, 605, 905));
		D.World.AddBox(FVector(150, 80, 450), FVector(2.5, 300, 450), FQuat(FVector::UpVector, 0.5));
		D.World.AddRamp(FVector(-500, -200, 0), 20.0, 250.0, 500.0, 300.0);
		for (int32 I = 0; I < 700; ++I)
		{
			D.Drop(FVector(Rng.Range(-400, 60), Rng.Range(100, 500), Rng.Range(200, 600)), FVector(Rng.Range(-1500, 1500), Rng.Range(-1500, 1500), Rng.Range(-600, 600)));
			for (int32 K = 0; K < 3; ++K)
			{
				const double A = Rng.Range(0.0, 6.283);
				D.Stick(FMath::Cos(A), FMath::Sin(A));
				D.In.ViewYaw = Rng.Range(-180.0, 180.0);
				D.M.RefundDash();
				D.Tick(true);
				D.Run(0.2);
				const FVector P = D.M.Center();
				TW_CHECKF(FMath::Abs(P.X) < 600.0 && FMath::Abs(P.Y) < 600.0 && P.Z > 0.0 && P.Z < 900.0, "Dt=%f (%f %f %f)", Dt, P.X, P.Y, P.Z);
			}
		}
		Total += D.Dashes;
		TW_CHECKF(D.Pen <= 0.05, "%f", D.Pen);
	}
	std::printf("  5cm の壁の部屋で %d 回ダッシュ\n", Total);
	TW_CHECK(Total > 4000);
}

TW_TEST(Dash_Refills)
{
	const auto Spend = [](FDash& D)
	{
		D.M.DashLeft = 0;                                // この後の Tick で戻れば bDashRefill が立つ
	};
	// 壁走り
	FDash W;
	W.World.AddBoxMinMax(FVector(-500, 60, 0), FVector(8000, 100, 3000));
	W.Drop(FVector(0, 0, 1500), FVector(700, 100, 0));
	Spend(W);
	W.Stick(0.2, 1);
	W.Run(0.4);
	TW_CHECK(W.M.Mode == ETWMove::WallRun && W.M.DashLeft == 2);
	// ダッシュのまま壁を走り出しても、壁の上の速さは 1500 を超えない
	W.Drop(FVector(0, -120, 1500), FVector(700, 100, 0));
	W.Stick(0.45, 1);
	W.Tick(true);
	TW_CHECK(W.Dashes == 1);
	double Fast = 0.0;
	for (int32 I = 0; I < 60; ++I) { W.Tick(); Fast = FMath::Max(Fast, W.M.Mode == ETWMove::WallRun ? W.M.Velocity.Size() : 0.0); }
	TW_CHECKF(Fast > 880.0 && Fast < 1501.0, "%f", Fast);
	// フック。掛かっている間の 1 押し目は放すだけ、2 押し目で一跳び
	FDash H;
	H.World.AddGround();
	H.World.AddBoxMinMax(FVector(3000, -500, 2000), FVector(3400, 500, 3000));
	H.Drop(FVector(0, 0, 1000), FVector(300, 0, 300));
	Spend(H);
	H.In.Hands[1].AimDir = FVector(3000, 0, 1400).GetSafeNormal();
	H.In.Hands[1].bHookPressed = H.In.Hands[1].bHookHeld = true;
	H.In.Hands[1].Reel = 1.0;
	H.Run(0.7);
	TW_CHECK(H.M.IsHooked() && H.M.DashLeft == 2);
	const double Vz = H.M.Velocity.Z;
	H.Stick(0, 1);
	H.Tick(true);
	TW_CHECK(!H.M.IsHooked() && H.Dashes == 0 && H.M.DashLeft == 2 && H.M.Velocity.Z > Vz + 100.0);
	H.Tick(true);
	TW_CHECK(H.Dashes == 1);
	// 滑車
	FDash Z;
	Z.Drop(FVector(0, 0, 1000), FVector::ZeroVector);
	Spend(Z);
	Z.Tick();
	Z.In.Hands[1].bGrip = Z.In.Hands[0].bGrip = true;
	Z.M.StartZip({ FVector(0, 0, 1200), FVector(3000, 0, 900) }, 100.0, 1);
	Z.Tick();
	TW_CHECK(Z.M.Mode == ETWMove::Zip && Z.M.DashLeft == 2 && Z.Refills == 1);
	// はしご
	FDash L;
	L.World.AddBoxMinMax(FVector(40, -30, 0), FVector(50, 30, 2000), FTestMaterial(ETWSurface::Metal, ETWSurfaceFlags::Climb));
	L.Drop(FVector(0, 0, 1000), FVector::ZeroVector);
	Spend(L);
	L.In.Hands[1].bGrip = false;
	L.Tick();
	L.In.Hands[1].bGrip = true;
	for (int32 I = 0; I < 4; ++I)
	{
		L.In.Hands[1].bTracked = true;
		L.In.Hands[1].Pos = L.M.Feet + FVector(38.0, 0.0, 130.0);
		L.In.bJumpPressed = false;
		L.M.Tick(L.Dt, L.In, L.World);
	}
	TW_CHECK(L.M.Mode == ETWMove::Climb && L.M.DashLeft == 2);
	// 蹴り
	FDash K;
	K.Drop(FVector(0, 0, 1000), FVector(1200, 0, -100));
	Spend(K);
	K.M.KickOff();
	TW_NEAR(K.M.Velocity, FVector(660, 0, 620), 1e-6);
	TW_CHECK(K.M.DashLeft == 1);
}

TW_TEST(Dash_NoHeightAlongWalls)
{
	// 1 枚の壁だけで、壁走り・壁ジャンプ・ダッシュ・二段跳びをあらゆる組み合わせで続けても、登り続けられない
	double Best = 0.0, BestDash = 0.0;
	for (int32 Seed = 0; Seed < 60; ++Seed)
	{
		const bool bOnlyDash = Seed < 20;
		FTWRandom Rng(500 + Seed);
		FDash D;
		D.Dt = Rates[Seed % 3];
		D.World.AddBoxMinMax(FVector(-200000, 60, -20000), FVector(200000, 100, 20000));
		D.Drop(FVector(0, 0, 0), FVector(700, 100, 300));
		double Wait = 0.0;
		const double Out = Rng.Range(0.1, 0.9);
		while (D.Now < 45.0)
		{
			const bool bWall = D.M.Mode == ETWMove::WallRun;
			const bool bAway = !bWall && D.M.Velocity.Y < -50.0 && Rng.Unit() < Out;
			const bool bNeutral = !bWall && !bOnlyDash && Rng.Unit() < 0.5;
			D.Stick(bAway ? 0.0 : 0.6, 1.0);
			if (bNeutral && Wait <= D.Dt) { D.Stick(0.0, 0.0); }
			Wait -= D.Dt;
			const bool bPress = Wait <= 0.0 && (bWall || D.M.Velocity.Z < Rng.Range(-300.0, 300.0));
			if (bPress) { Wait = Rng.Range(0.05, 0.5); }
			D.Tick(bPress);
		}
		// 最初の走りと蹴り 270、全力の二段跳び 2 回 334、端数。何十秒続けてもこれより上へは行けない
		TW_CHECKF(D.Top < (bOnlyDash ? 300.0 : 640.0), "種 %d: %f", Seed, D.Top);
		(bOnlyDash ? BestDash : Best) = FMath::Max(bOnlyDash ? BestDash : Best, D.Top);
		TW_CHECK(D.WallRuns > 3 && D.Dashes > 3);
		TW_CHECKF(D.M.Velocity.Size2D() < 1600.0, "%f", D.M.Velocity.Size2D());
	}
	std::printf("  1 枚の壁で 45s: 最高 +%.0fcm (ダッシュだけ +%.0fcm)\n", Best, BestDash);
}

TW_TEST(Dash_Ledges)
{
	// ダッシュで縁へ突っ込む。乗れるのは今までと同じ高さの縁だけ
	int32 Low = 0, High = 0;
	for (const double Dt : Rates)
	{
		for (int32 I = 0; I < 40; ++I)
		{
			const double Up = I < 20 ? 60.0 + 7.0 * I : 330.0 + 10.0 * I;
			FDash D;
			D.Dt = Dt;
			D.M.Cfg.WallClimbTime = 0.0001;                 // 駆け上がりは別の技なので切る
			D.World.AddGround();
			D.World.AddBoxMinMax(FVector(400, -500, 0), FVector(1400, 500, 1000));
			D.Drop(FVector(50, 0, 1000 - Up), FVector(500, 0, 100));
			D.Stick(0, 1);
			D.Tick(true);
			D.Run(1.0);
			(I < 20 ? Low : High) += D.Mantles > 0 ? 1 : 0;
			TW_CHECK(D.Pen <= 0.05);
		}
	}
	TW_CHECKF(Low == 60 && High == 0, "%d %d", Low, High);
	// 立てない急斜面へ突っ込んでも駆け上がらない
	FDash S;
	S.World.AddGround();
	S.World.AddRamp(FVector(300, 0, 0), 0.0, 300.0, 900.0, 1000.0);
	S.M.Teleport(FVector(0, 0, 1));
	S.Run(0.2);
	S.Stick(0, 1);
	S.Tick(true);
	S.Run(0.1);
	S.Tick(true);
	S.Run(1.5);
	TW_CHECK(S.Dashes == 1);
	TW_CHECKF(S.Top < 330.0, "%f", S.Top);
}

TW_TEST(Dash_SlideJump)
{
	for (const double Dt : Rates)
	{
		const auto Leap = [&](double Wait, double Speed)
		{
			FDash D;
			D.Dt = Dt;
			D.World.AddGround();
			D.M.Teleport(FVector(0, 0, 1));
			D.Run(0.2);
			D.M.Velocity = FVector(Speed, 0, 0);
			D.Stick(0, 1);
			D.In.bCrouch = true;
			D.Run(Wait);
			const double Was = D.M.Velocity.X;
			D.Tick(true);
			TW_CHECK(D.M.Events.bJumped && D.SlideJumps == (Wait < 0.36 ? 1 : 0));
			return D.M.Velocity.X / Was;
		};
		TW_NEAR(Leap(0.2, 760.0), 1.12, 0.01);
		TW_NEAR(Leap(0.6, 760.0), 1.0, 0.01);
		TW_NEAR(Leap(0.2, 1800.0), 1.0, 0.01);           // 速すぎるときは足さない
		// 跳んでは滑り込むのを続けても、際限なく速くはならない
		FDash D;
		D.Dt = Dt;
		D.World.AddGround();
		D.M.Teleport(FVector(0, 0, 1));
		D.Stick(0, 1);
		D.In.bCrouch = true;
		D.M.Launch(FVector(760, 0, 0), false);
		double Most = 0.0;
		for (double T = 0.0; T < 40.0; T += Dt)
		{
			D.Tick(D.M.IsGrounded());
			Most = FMath::Max(Most, D.M.Velocity.Size2D());
		}
		TW_CHECKF(Most < D.M.Cfg.SlideBoostMax + 1.0, "%f", Most);
	}
}

TW_TEST(Dash_FocusGravity)
{
	for (const double Dt : Rates)
	{
		FDash D;
		D.Dt = Dt;
		D.M.FocusGravity = 0.45;
		D.Drop(FVector(0, 0, 5000), FVector(300, 0, 200));
		TW_CHECK(D.M.FocusGravity == 0.45);
		D.Run(1.0);
		TW_NEAR(D.M.Velocity.Z, 200.0 - 0.45 * 1080.0 * D.Now, 1.0);
		D.M.FocusGravity = NAN;
		D.Tick();
		D.M.FocusGravity = -5.0;
		D.Run(0.5);
		TW_CHECK(D.M.Velocity.Z < -200.0);
		// 振り子はどの重力でも力学的エネルギーを保つ
		FDash S;
		S.Dt = Dt;
		S.M.FocusGravity = 0.45;
		S.World.AddBox(FVector(0, 0, 3000), FVector(50, 50, 50));
		S.Drop(FVector(-900, 0, 2200), FVector::ZeroVector);
		S.In.Hands[1].AimDir = (FVector(0, 0, 3000) - (S.M.Feet + FVector(25, 0, 110))).GetSafeNormal();
		S.In.Hands[1].bHookPressed = S.In.Hands[1].bHookHeld = true;
		S.In.Hands[1].Reel = 0.0;
		S.Run(0.4);
		TW_REQUIRE(S.M.IsHooked());
		const double Start = 0.5 * S.M.Velocity.SizeSquared() + 486.0 * S.M.Feet.Z;
		S.Run(6.0);
		const double End = 0.5 * S.M.Velocity.SizeSquared() + 486.0 * S.M.Feet.Z;
		TW_CHECKF(End <= Start * 1.001 && End > Start * 0.8, "%f %f", Start, End);
	}
}
