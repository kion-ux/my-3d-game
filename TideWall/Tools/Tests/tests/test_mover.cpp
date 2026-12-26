// TW_NEEDS: Mover
// 移動の場面試験。手触りの数値を測って表示し、仕様の範囲に収まることを確かめる
#include <cstdio>

#include "Core/TWMover.h"
#include "test_framework.h"
#include "world.h"

namespace
{
	const char* ModeName(ETWMove M)
	{
		static const char* const Names[] = { "Ground", "Air", "Slide", "WallRun", "WallClimb", "Climb", "Mantle", "Zip" };
		return Names[static_cast<int>(M)];
	}

	/** 呼び出し側(ポーン)の代わり。手は体に対する位置で持ち、毎フレーム世界へ直して渡す */
	struct FRig
	{
		FTestWorld World;
		FTWMover M;
		FTWMoveInput In;
		FVector HandRel[2] = { FVector(25, -22, 110), FVector(25, 22, 110) };
		double Dt = 1.0 / 72.0;
		double Now = 0.0;
		bool bJump = false;
		// 集計
		int Jumps = 0, Lands = 0, WallRuns = 0, WallJumps = 0, Mantles = 0, Slides = 0, Steps = 0, ZipEnds = 0, Attached = 0, Missed = 0, Yanks = 0, Released = 0, Grabs = 0;
		double MaxLand = 0.0, WorstPen = 0.0, MaxSpeed = 0.0;
		int AirFrames = 0;

		FRig() { In.bJumpHeld = true; }
		void Start(const FVector& Feet, double Yaw = 0.0)
		{
			M.Teleport(Feet);
			In.ViewYaw = Yaw;
			Run(0.2);
			AirFrames = 0;
		}
		void Tick()
		{
			World.Advance(Dt);
			for (int H = 0; H < 2; ++H)
			{
				In.Hands[H].bTracked = true;
				In.Hands[H].Pos = M.Feet + HandRel[H];
				In.Hands[H].AimOrigin = In.Hands[H].Pos;
			}
			In.bJumpPressed = bJump;
			bJump = false;
			M.Tick(Dt, In, World);
			In.bJumpPressed = false;
			In.Hands[0].bHookPressed = In.Hands[1].bHookPressed = false;
			Now += Dt;
			const FTWMoveEvents& E = M.Events;
			Jumps += E.bJumped; Lands += E.bLanded; WallRuns += E.bWallRunStart; WallJumps += E.bWallJump; Mantles += E.bMantle; Slides += E.bSlideStart; Steps += E.Footsteps; ZipEnds += E.bZipEnd;
			for (int H = 0; H < 2; ++H)
			{
				Attached += E.bHookAttached[H]; Missed += E.bHookMissed[H]; Yanks += E.bYank[H]; Released += E.bHookReleased[H]; Grabs += E.bGrabbed[H];
			}
			MaxLand = FMath::Max(MaxLand, E.LandSpeed);
			MaxSpeed = FMath::Max(MaxSpeed, M.Velocity.Size());
			AirFrames += !M.IsGrounded();
			WorstPen = FMath::Max(WorstPen, World.Penetration(M.Center(), M.Cfg.CapsuleRadius, M.HalfHeight()));
			TW_CHECK(!M.Feet.ContainsNaN() && !M.Velocity.ContainsNaN());
		}
		template<typename F>
		bool RunUntil(double Seconds, F&& Done)
		{
			const double End = Now + Seconds;
			while (Now < End - 1e-9)
			{
				Tick();
				if (Done())
				{
					return true;
				}
			}
			return false;
		}
		void Run(double Seconds) { RunUntil(Seconds, []() { return false; }); }
		void Stick(double X, double Y, bool bSprint = true) { In.Stick = FVector2D(X, Y); In.bSprint = bSprint; }
		void Aim(int H, const FVector& At)
		{
			In.Hands[H].AimDir = (At - (M.Feet + HandRel[H])).GetSafeNormal();
		}
		void Hook(int H, const FVector& At, double Reel)
		{
			Aim(H, At);
			In.Hands[H].bHookPressed = true;
			In.Hands[H].bHookHeld = true;
			In.Hands[H].Reel = Reel;
		}
		void CheckPen(double Limit = 0.05) { TW_CHECKF(WorstPen <= Limit, "%f", WorstPen); }
	};
	const FTestMaterial Roof(ETWSurface::Roof);
	const FTestMaterial Ladder(ETWSurface::Metal, ETWSurfaceFlags::Climb);
}

TW_TEST(Mover_RunAndStop)
{
	FRig R;
	R.World.AddGround();
	R.Start(FVector(0, 0, 5));
	TW_CHECK(R.M.Mode == ETWMove::Ground);
	TW_NEAR(R.M.Feet.Z, 0.5, 0.05);
	R.Stick(0, 1, false);
	R.Run(0.5);
	TW_NEAR(R.M.Velocity.X, 480.0, 1.0);
	R.Stick(0, 1);
	double T0 = R.Now;
	R.RunUntil(1.0, [&]() { return R.M.Velocity.X > 755.0; });
	const double Up = R.Now - T0;
	const FVector P = R.M.Feet;
	const int S0 = R.Steps;
	R.Run(2.0);
	const double Gait = (R.M.Feet.X - P.X) / (R.Steps - S0);
	R.Stick(0, 0);
	const double X = R.M.Feet.X;
	R.RunUntil(1.0, [&]() { return R.M.Velocity.Size() < 1.0; });
	std::printf("  走り: 早駆けまで %.3fs, 停止距離 %.1fcm, 歩幅 %.0fcm, 問い合わせ/フレーム %.1f\n", Up, R.M.Feet.X - X, Gait, double(R.World.NumQueries) / (R.Now / R.Dt));
	TW_CHECK(R.M.Feet.X - X < 120.0);
	TW_CHECK(Gait > 125 && Gait < 145);
	// 速すぎる勢いはゆっくり抜ける
	R.Stick(0, 1);
	R.M.Launch(FVector(1500, 0, 0), false);
	R.Run(0.5);
	TW_NEAR(R.M.Velocity.X, 1500.0 - 260.0, 15.0);
	R.CheckPen();
	TW_CHECK(R.AirFrames < 5);
}

TW_TEST(Mover_Stairs)
{
	FRig R;
	R.World.AddGround();
	for (int I = 0; I < 12; ++I)
	{
		R.World.AddBoxMinMax(FVector(300 + 28 * I, -200, 0), FVector(300 + 28 * 12 + 400, 200, 18 * (I + 1)));
	}
	for (int I = 0; I < 12; ++I)
	{
		R.World.AddBoxMinMax(FVector(1036, -200, 0), FVector(1036 + 28 * (I + 1), 200, 18 * (12 - I)));
	}
	R.Start(FVector(0, 0, 1));
	R.Stick(0, 1);
	R.Run(0.4);
	R.AirFrames = 0;
	double T0 = R.Now;
	TW_CHECK(R.RunUntil(3.0, [&]() { return R.M.Feet.X > 660; }));
	const double Up = R.Now - T0;
	TW_NEAR(R.M.Feet.Z, 216.5, 0.1);
	const int AirUp = R.AirFrames;
	TW_CHECK(R.RunUntil(3.0, [&]() { return R.M.Feet.X > 1420; }));
	std::printf("  階段: 上り %.2fs(空中 %d), 下り後 z=%.2f 空中 %d フレーム, 速さ %.0f\n", Up, AirUp, R.M.Feet.Z, R.AirFrames - AirUp, R.M.Velocity.Size());
	TW_CHECKF(R.AirFrames == 0, "%d", R.AirFrames);
	TW_NEAR(R.M.Feet.Z, 0.5, 0.1);
	TW_CHECK(R.M.Velocity.Size() > 700);
	// ごくゆっくりでも 40 cm の段に上れる。46 cm 以上は歩いては上れない
	R.World.AddBoxMinMax(FVector(3000, -200, 0), FVector(3400, 200, 40));
	R.Start(FVector(2950, 0, 1));
	R.Stick(0, 0.3, false);
	TW_CHECK(R.RunUntil(3.0, [&]() { return R.M.Feet.Z > 40; }));
	TW_CHECK(R.M.Mode == ETWMove::Ground && R.Mantles == 0);
	R.CheckPen();
}

TW_TEST(Mover_TileRoof)
{
	// 52 度の瓦屋根。棟は Y 方向
	FRig R;
	R.World.AddGround(-1000);
	const double Run = 500.0, Rise = Run * FMath::Tan(FMath::DegreesToRadians(52.0));
	R.World.AddMesh({ FVector(0, -800, 0), FVector(0, 800, 0), FVector(Run, -800, Rise), FVector(Run, 800, Rise), FVector(2 * Run, -800, 0), FVector(2 * Run, 800, 0) },
		{ 0, 2, 1, 1, 2, 3, 2, 4, 3, 3, 4, 5, 0, 4, 2, 1, 3, 5, 0, 1, 4, 1, 5, 4 }, Roof);
	R.Start(FVector(250, 0, Rise * 0.5 + 40));
	TW_CHECKF(R.M.Mode == ETWMove::Ground, "%s", ModeName(R.M.Mode));
	const FVector P = R.M.Feet;
	R.Run(1.0);
	const double Creep = FVector::Dist(P, R.M.Feet);
	TW_NEAR(Creep, 70.0, 5.0);
	TW_CHECK(R.M.Feet.Z < P.Z);
	R.Stick(0, 1);
	R.AirFrames = 0;
	R.Run(0.4);
	const double Speed = R.M.Velocity.Size();
	double MaxZ = 0.0;
	TW_CHECK(R.RunUntil(3.0, [&]() { MaxZ = FMath::Max(MaxZ, R.M.Feet.Z); return R.M.Feet.X > 800; }));
	std::printf("  瓦屋根: じり落ち %.0fcm/s, 登り %.0fcm/s, 棟越えの最高点 %+.1fcm, 空中 %d フレーム\n", Creep, Speed, MaxZ - Rise, R.AirFrames);
	TW_NEAR(Speed, 760 * 0.88, 3.0);
	TW_CHECK(R.AirFrames == 0);
	TW_CHECK(MaxZ < Rise + 2.0);
	// 棟に沿っても走れる
	R.M.Teleport(FVector(Run, -700, Rise + 3));
	R.In.ViewYaw = 90;
	R.AirFrames = 0;
	R.Run(1.2);
	TW_CHECKF(R.M.Feet.Y > 0 && R.M.Feet.Z > Rise - 60 && R.AirFrames < 4, "y=%.0f z=%.0f air=%d", R.M.Feet.Y, R.M.Feet.Z - Rise, R.AirFrames);
	R.CheckPen();
	// 同じ勾配でも石なら立てない
	FRig S;
	S.World.AddRamp(FVector(0, 0, 0), 0, 500, 640, 800);
	S.M.Teleport(FVector(300, 0, 420));
	S.Stick(0, 1);
	S.Run(1.0);
	TW_CHECK(S.M.Mode == ETWMove::Air && S.M.Feet.Z < 380);
	S.CheckPen();
}

TW_TEST(Mover_Jump)
{
	FRig R;
	R.World.AddGround();
	R.Start(FVector(0, 0, 1));
	double Top = 0.0;
	R.bJump = true;
	double T0 = R.Now;
	R.RunUntil(3.0, [&]() { Top = FMath::Max(Top, R.M.Feet.Z); return R.Lands > 0; });
	const double Time = R.Now - T0;
	TW_NEAR(Top, 0.5 + 560.0 * 560.0 / 2160.0, 2.0);
	// 早離し
	R.In.bJumpHeld = false;
	double Low = 0.0;
	R.Lands = 0;
	R.bJump = true;
	R.RunUntil(3.0, [&]() { Low = FMath::Max(Low, R.M.Feet.Z); return R.Lands > 0; });
	R.In.bJumpHeld = true;
	// 助走つき
	R.Stick(0, 1);
	R.Run(1.0);
	const double X = R.M.Feet.X;
	R.Lands = 0;
	R.bJump = true;
	R.RunUntil(3.0, [&]() { return R.Lands > 0; });
	std::printf("  跳躍: 高さ %.1fcm (早離し %.1f), 滞空 %.2fs, 助走幅跳び %.0fcm, 着地 %.0fcm/s\n", Top, Low, Time, R.M.Feet.X - X, R.M.Events.LandSpeed);
	TW_NEAR(R.M.Feet.X - X, 760.0 * 1120.0 / 1080.0, 20.0);
	TW_CHECK(Low > 80 && Low < Top * 0.72);
	TW_NEAR(TWHorizontal(R.M.Velocity).Size(), 760.0, 1.0);
	// 崖を離れて 0.12 秒後でも跳べ、0.2 秒後は跳べない。着地の 0.12 秒前に押したジャンプも出る
	for (const double Late : { 0.12, 0.20 })
	{
		FRig C;
		C.World.AddBoxMinMax(FVector(-1000, -200, -100), FVector(0, 200, 0));
		C.World.AddGround(-600);
		C.Start(FVector(-400, 0, 1));
		C.Stick(0, 1);
		TW_REQUIRE(C.RunUntil(2.0, [&]() { return !C.M.IsGrounded(); }));
		C.Run(Late - C.Dt);
		C.bJump = true;
		C.Run(0.05);
		TW_CHECKF((C.Jumps == 1) == (Late < 0.14), "late=%.2f jumps=%d", Late, C.Jumps);
		if (Late < 0.14)
		{
			TW_CHECK(C.M.Velocity.Z > 450);
		}
		// 先行入力
		C.Stick(0, 0);
		C.Jumps = 0;
		TW_REQUIRE(C.RunUntil(3.0, [&]() { return C.M.Velocity.Z < -200 && C.M.Feet.Z + 600 < -C.M.Velocity.Z * (Late < 0.14 ? 0.11 : 0.19); }));
		C.bJump = true;
		C.Run(0.25);
		TW_CHECKF((C.Jumps == 1) == (Late < 0.14), "early=%.2f jumps=%d", Late, C.Jumps);
	}
}

TW_TEST(Mover_AirSteer)
{
	FRig R;
	R.World.AddGround(-100000);
	R.M.Teleport(FVector(0, 0, 0));
	R.M.Launch(FVector(1400, 0, 0), true);
	R.Stick(0, -1);
	R.Run(0.5);
	TW_NEAR(R.M.Velocity.X, 1400.0, 0.5);
	R.Stick(1, 0);
	R.Run(0.5);
	std::printf("  空中: 1400cm/s から横に 0.5s 倒して vy=%.0f 速さ %.0f\n", R.M.Velocity.Y, TWHorizontal(R.M.Velocity).Size());
	TW_CHECK(R.M.Velocity.Y > 500);
	TW_NEAR(TWHorizontal(R.M.Velocity).Size(), 1400.0, 1.0);
	R.Run(3.0);
	TW_NEAR(R.M.Velocity.Z, -2600.0, 1.0);
	R.M.Teleport(FVector(0, 0, 0));
	R.Stick(0, 1);
	R.Run(1.0);
	TW_NEAR(R.M.Velocity.X, 620.0, 1.0);
}

TW_TEST(Mover_LandingKeepsFlow)
{
	for (const double Height : { 300.0, 900.0 })
	{
		FRig R;
		R.World.AddGround();
		R.M.Teleport(FVector(0, 0, Height));
		R.M.Launch(FVector(1200, 0, 0), true);
		R.Stick(0, 1);
		TW_REQUIRE(R.RunUntil(3.0, [&]() { return R.Lands > 0; }));
		std::printf("  着地 %.0fcm/s: 水平 1200 → %.0f\n", R.MaxLand, R.M.Velocity.Size2D());
		TW_NEAR(R.M.Velocity.Size2D(), Height < 500 ? 1200.0 : 840.0, 12.0);
	}
}

TW_TEST(Mover_Slide)
{
	FRig R;
	R.World.AddGround();
	R.Start(FVector(0, 0, 1));
	R.Stick(0, 1);
	R.Run(0.6);
	R.In.bCrouch = true;
	double X = R.M.Feet.X, T0 = R.Now;
	R.Tick();
	TW_CHECK(R.M.Mode == ETWMove::Slide && R.Slides == 1);
	const double Peak = R.M.Velocity.Size();
	R.RunUntil(6.0, [&]() { return R.M.Mode != ETWMove::Slide; });
	std::printf("  滑り: 初速 %.0f, 平地 %.0fcm / %.2fs", Peak, R.M.Feet.X - X, R.Now - T0);
	TW_NEAR(Peak, 760 + 170, 8.0);
	TW_CHECK(R.M.Velocity.Size() < 260 && R.Slides == 1);
	R.CheckPen();
	// 20 度の下り坂では加速し続け、端から飛び出して着地後も滑る
	FRig D;
	D.World.AddGround(-400);
	D.World.AddRamp(FVector(2000, 0, 0), 180, 2000, 2000 * FMath::Tan(FMath::DegreesToRadians(20.0)), 600);
	D.Start(FVector(20, 0, 730));
	D.Stick(0, 1);
	D.Run(0.4);
	D.In.bCrouch = true;
	bool bAirOff = false;
	D.RunUntil(4.0, [&]() { return D.M.Feet.X > 1900; });
	const double Fast = D.M.Velocity.Size();
	TW_CHECK(D.M.Mode == ETWMove::Slide);
	D.RunUntil(2.0, [&]() { bAirOff |= D.M.Mode == ETWMove::Air; return bAirOff && D.M.Mode == ETWMove::Slide; });
	std::printf(", 下り坂 %.0fcm/s, 崖の先で%s\n", Fast, ModeName(D.M.Mode));
	TW_CHECK(Fast > 1000 && bAirOff && D.M.Mode == ETWMove::Slide);
	D.CheckPen();
	// 110 cm の隙間をくぐり、中でしゃがみを放しても立ち上がらない。跳んで抜けると速さは残る
	FRig T;
	T.World.AddGround();
	T.World.AddBoxMinMax(FVector(600, -200, 110), FVector(1000, 200, 300));
	T.Start(FVector(0, 0, 1));
	T.Stick(0, 1);
	T.Run(0.7);
	T.In.bCrouch = true;
	T.RunUntil(2.0, [&]() { return T.M.Feet.X > 700; });
	T.In.bCrouch = false;
	T.Run(0.1);
	TW_CHECK(T.M.Mode == ETWMove::Slide && T.M.HalfHeight() < 55);
	TW_CHECK(T.RunUntil(2.0, [&]() { return T.M.Feet.X > 1080; }));
	T.Run(0.3);
	TW_CHECK(T.M.Mode == ETWMove::Ground && T.M.HalfHeight() > 80);
	T.CheckPen();
}

TW_TEST(Mover_WallRunStraight)
{
	FRig R;
	R.World.AddGround();
	R.World.AddBoxMinMax(FVector(-500, 60, 0), FVector(6000, 100, 1500));
	// 地面からの助走で始めた場合
	R.Start(FVector(-400, 0, 1));
	R.Stick(0.2, 1);
	R.Run(0.4);
	R.bJump = true;
	TW_REQUIRE(R.RunUntil(1.5, [&]() { return R.M.Mode == ETWMove::WallRun; }));
	const double Low = R.Now, LowX = R.M.Feet.X, LowZ = R.M.Feet.Z;
	double LowTop = 0.0;
	R.RunUntil(4.0, [&]() { LowTop = FMath::Max(LowTop, R.M.Feet.Z); return R.M.Mode != ETWMove::WallRun; });
	std::printf("  地面から跳んで壁走り: %.2fs で %.0fcm, 高さ %.0f → %.0f\n", R.Now - Low, R.M.Feet.X - LowX, LowZ, LowTop);
	TW_CHECK(R.Now - Low > 1.3 && R.M.Feet.X - LowX > 1100);
	R.M.Teleport(FVector(-300, 25, 500));
	R.M.Launch(FVector(760, 30, 0), true);
	R.WallRuns = R.Steps = 0;
	TW_REQUIRE(R.RunUntil(1.5, [&]() { return R.M.Mode == ETWMove::WallRun; }));
	const FVector P = R.M.Feet;
	const double T0 = R.Now;
	double Top = P.Z, WorstGap = 0.0;
	R.RunUntil(4.0, [&]()
	{
		Top = FMath::Max(Top, R.M.Feet.Z);
		if (R.Now - T0 > 0.3 && R.M.Mode == ETWMove::WallRun)
		{
			WorstGap = FMath::Max(WorstGap, FMath::Abs(60.0 - R.M.Feet.Y - 26.0 - 6.0));
		}
		return R.M.Mode != ETWMove::WallRun;
	});
	std::printf("  壁走り: %.2fs で %.0fcm, 頂点 %+.0fcm, 終点 %+.0fcm, 隙間の誤差 %.2fcm, 足音 %d\n", R.Now - T0, R.M.Feet.X - P.X, Top - P.Z, R.M.Feet.Z - P.Z, WorstGap, R.Steps);
	TW_NEAR(R.Now - T0, 2.1, 0.05);
	TW_CHECK(R.M.Feet.X - P.X > 1700);
	TW_CHECK(WorstGap < 1.0);
	TW_NEAR(R.M.WallNormal, FVector(0, -1, 0), 1e-6);
	// 離れた直後に同じ壁へは戻れない
	const int Before = R.WallRuns;
	R.Run(0.3);
	TW_CHECK(R.WallRuns == Before);
	R.CheckPen();
	// 後ろへ倒すと離れる
	FRig B;
	B.World.AddBoxMinMax(FVector(-500, 60, 0), FVector(6000, 100, 1500));
	B.M.Teleport(FVector(0, 20, 600));
	B.M.Launch(FVector(700, 50, 0), true);
	B.Run(0.3);
	TW_REQUIRE(B.M.Mode == ETWMove::WallRun);
	B.Stick(0, -1);
	B.Run(0.05);
	TW_CHECK(B.M.Mode == ETWMove::Air);
	// 走らせない印のついた面
	FRig N;
	N.World.AddBoxMinMax(FVector(-500, 60, 0), FVector(6000, 100, 1500), FTestMaterial(ETWSurface::Stone, ETWSurfaceFlags::NoWallRun));
	N.M.Teleport(FVector(0, 20, 600));
	N.M.Launch(FVector(700, 50, 0), true);
	N.Run(0.3);
	TW_CHECK(N.WallRuns == 0);
}

TW_TEST(Mover_WallRunBeamsAndWindows)
{
	FRig R;
	// 1.6 m ごとに 8 cm 出た柱、柱の間に幅 90 cm 奥行 30 cm の窓。腰と胸の高さに横桟
	for (int I = 0; I < 22; ++I)
	{
		const double X = 160.0 * I;
		R.World.AddBoxMinMax(FVector(X - 10, 52, 0), FVector(X + 10, 60, 1500));
		R.World.AddBoxMinMax(FVector(X - 35, 60, 0), FVector(X + 35, 90, 1500));
		R.World.AddBoxMinMax(FVector(X + 35, 60, 0), FVector(X + 125, 90, 450));
		R.World.AddBoxMinMax(FVector(X + 35, 60, 650), FVector(X + 125, 90, 1500));
	}
	R.World.AddBoxMinMax(FVector(-35, 90, 0), FVector(3600, 120, 1500));
	R.World.AddBoxMinMax(FVector(-35, 54, 540), FVector(3600, 60, 552));
	R.M.Teleport(FVector(40, 15, 420));
	R.M.Launch(FVector(760, 60, 0), true);
	R.Stick(0.1, 1);
	TW_REQUIRE(R.RunUntil(0.3, [&]() { return R.M.Mode == ETWMove::WallRun; }));
	const double X = R.M.Feet.X, T0 = R.Now;
	double Slowest = 1e9, MaxTurn = 0.0;
	R.RunUntil(3.0, [&]()
	{
		if (R.M.Mode == ETWMove::WallRun)
		{
			Slowest = FMath::Min(Slowest, R.M.Velocity.Size2D());
			MaxTurn = FMath::Max(MaxTurn, FMath::Abs(FMath::RadiansToDegrees(FMath::Atan2(R.M.Velocity.Y, R.M.Velocity.X))));
		}
		return R.M.Mode != ETWMove::WallRun;
	});
	std::printf("  柱と窓の壁走り: %.2fs, %.0fcm, 最低 %.0fcm/s, 向きのずれ最大 %.1f度\n", R.Now - T0, R.M.Feet.X - X, Slowest, MaxTurn);
	TW_CHECKF(R.Now - T0 > 2.0, "%.2f で落ちた x=%.0f", R.Now - T0, R.M.Feet.X);
	TW_CHECK(R.M.Feet.X - X > 1600);
	R.CheckPen();
}

TW_TEST(Mover_WallRunCurve)
{
	for (const bool bInside : { false, true })
	{
		FRig R;
		// 半径 12 m の丸壁。外周と内周
		if (!bInside)
		{
			R.World.AddColumn(FVector(0, 1200, 0), 1200, 1500, 40);
		}
		else
		{
			for (int I = 0; I < 40; ++I)
			{
				const double A = FMath::DegreesToRadians(9.0 * I);
				R.World.AddBox(FVector(FMath::Sin(A) * 1220, -FMath::Cos(A) * 1220, 750), FVector(110, 20, 750), FRotator(0, 9.0 * I, 0).Quaternion());
			}
		}
		R.M.Teleport(bInside ? FVector(0, -1150, 600) : FVector(0, -40, 600));
		R.M.Launch(FVector(800, bInside ? -40 : 40, 0), true);
		TW_REQUIRE(R.RunUntil(0.4, [&]() { return R.M.Mode == ETWMove::WallRun; }));
		const double T0 = R.Now;
		double Dist = 0.0;
		FVector Prev = R.M.Feet;
		R.RunUntil(3.0, [&]() { Dist += FVector::DistXY(Prev, R.M.Feet); Prev = R.M.Feet; return R.M.Mode != ETWMove::WallRun; });
		std::printf("  丸壁(%s): %.2fs, %.0fcm, 向き %.0f度\n", bInside ? "内" : "外", R.Now - T0, Dist, FMath::RadiansToDegrees(FMath::Atan2(R.M.Velocity.Y, R.M.Velocity.X)));
		TW_CHECK(R.Now - T0 > 2.0 && Dist > 1600);
		R.CheckPen();
	}
	// 90 度の外角では回り込まずに飛び出し、直後の壁ジャンプはまだ効く
	FRig C;
	C.World.AddBoxMinMax(FVector(-1000, 40, 0), FVector(600, 800, 1500));
	C.M.Teleport(FVector(0, 0, 600));
	C.M.Launch(FVector(800, 30, 0), true);
	TW_REQUIRE(C.RunUntil(0.4, [&]() { return C.M.Mode == ETWMove::WallRun; }));
	TW_REQUIRE(C.RunUntil(2.0, [&]() { return C.M.Mode == ETWMove::Air; }));
	TW_CHECKF(FMath::Abs(C.M.Velocity.Y) < 120.0, "%.0f", C.M.Velocity.Y);
	C.bJump = true;
	C.Tick();
	TW_CHECK(C.WallJumps == 1 && C.M.Velocity.Y < -300);
}

TW_TEST(Mover_WallJumpAlley)
{
	FRig R;
	R.World.AddGround();
	R.World.AddBoxMinMax(FVector(-1000, 200, 0), FVector(20000, 240, 3000));
	R.World.AddBoxMinMax(FVector(-1000, -240, 0), FVector(20000, -200, 3000));
	R.Start(FVector(-500, 100, 1));
	R.Stick(0.35, 1);
	R.Run(0.3);
	R.bJump = true;
	double Contact = -1.0;
	const double T0 = R.Now;
	double Heights[8] = {};
	int Count = 0;
	R.RunUntil(8.0, [&]()
	{
		if (R.M.Mode == ETWMove::WallRun)
		{
			if (Contact < 0.0)
			{
				Contact = R.Now;
				Heights[FMath::Min(Count, 7)] = R.M.Feet.Z;
			}
			if (R.Now - Contact > 0.12)
			{
				R.bJump = true;
				R.Stick(R.M.WallNormal.Y * 0.4, 1);
				Contact = -1.0;
				++Count;
			}
		}
		return Count >= 6;
	});
	R.Tick();
	std::printf("  路地 4m の三角跳び: %d 回 / %.1fs, 高さ %.0f → %.0f → %.0f → %.0f, 速さ %.0f\n", R.WallJumps, R.Now - T0, Heights[0], Heights[1], Heights[2], Heights[5], R.M.Velocity.Size2D());
	TW_CHECK(R.WallJumps >= 6);
	TW_CHECK(Heights[5] > Heights[0] + 200);
	R.CheckPen();
	// 触れる直前に押したジャンプは走り出しを消さず、0.08 秒後に出る
	FRig B;
	B.World.AddBoxMinMax(FVector(-500, 60, 0), FVector(6000, 100, 1500));
	B.M.Teleport(FVector(0, -100, 600));
	B.M.Launch(FVector(700, 200, 0), true);
	TW_REQUIRE(B.RunUntil(1.0, [&]() { return 60 - B.M.Feet.Y - 26 < 55; }));
	B.bJump = true;
	TW_REQUIRE(B.RunUntil(0.3, [&]() { return B.M.Mode == ETWMove::WallRun; }));
	const double T1 = B.Now;
	TW_CHECK(B.WallJumps == 0);
	TW_REQUIRE(B.RunUntil(0.3, [&]() { return B.WallJumps > 0; }));
	TW_CHECKF(B.Now - T1 > 0.055 && B.Now - T1 < 0.12, "%.3f", B.Now - T1);
	TW_NEAR(B.M.Velocity.Y, -470.0, 30.0);
}

TW_TEST(Mover_WallClimbAndMantle)
{
	for (const double Height : { 100.0, 200.0, 320.0, 400.0, 480.0 })
	{
		FRig R;
		R.World.AddGround();
		R.World.AddBoxMinMax(FVector(500, -300, 0), FVector(1200, 300, Height));
		R.Start(FVector(100, 0, 1));
		R.Stick(0, 1, Height > 100);
		TW_REQUIRE(R.RunUntil(2.0, [&]() { return R.M.Feet.X > (Height > 250 ? 440 : 400) || R.Mantles > 0; }));
		if (Height > 250)
		{
			R.bJump = true;
		}
		double T0 = R.Now, Best = 0.0;
		const bool bUp = R.RunUntil(2.5, [&]() { Best = FMath::Max(Best, R.M.Feet.Z); return R.M.Feet.Z > Height && R.M.IsGrounded(); });
		std::printf("  高さ %.0fcm: %s %.2fs (最高 %.0f, 出口 %.0fcm/s)\n", Height, bUp ? "登頂" : "失敗", R.Now - T0, Best, R.M.Velocity.Size());
		TW_CHECKF(bUp == (Height < 450), "%.0f", Height);
		TW_CHECK(R.Mantles == (bUp ? 1 : 0));
		R.CheckPen();
	}
}

TW_TEST(Mover_Vault)
{
	FRig R;
	R.World.AddGround();
	R.World.AddBoxMinMax(FVector(800, -300, 0), FVector(825, 300, 90));
	R.Start(FVector(0, 0, 1));
	R.Stick(0, 1);
	R.Run(0.6);
	double Slowest = 1e9, T0 = 0.0, T1 = 0.0;
	TW_CHECK(R.RunUntil(2.0, [&]()
	{
		if (R.M.Feet.X > 650 && T0 == 0.0) { T0 = R.Now; }
		if (R.M.Mode != ETWMove::Mantle) { Slowest = FMath::Min(Slowest, R.M.Velocity.Size2D()); }
		return R.M.Feet.X > 1100;
	}));
	T1 = R.Now;
	std::printf("  柵 90cm の飛び越し: 450cm を %.2fs (平地なら %.2f), 前後の最低 %.0fcm/s\n", T1 - T0, 450.0 / 760.0, Slowest);
	TW_CHECK(R.Mantles == 1 && Slowest > 755 && T1 - T0 < 0.75);
	R.CheckPen();
	// 天井が低くて体が入らない所へは登らない
	FRig L;
	L.World.AddGround();
	L.World.AddBoxMinMax(FVector(500, -300, 0), FVector(900, 300, 120));
	L.World.AddBoxMinMax(FVector(500, -300, 240), FVector(900, 300, 400));
	L.Start(FVector(300, 0, 1));
	L.Stick(0, 1);
	L.Run(1.5);
	TW_CHECK(L.Mantles == 0 && L.M.Mode == ETWMove::Ground);
	L.CheckPen();
	// 窓(下端 100、高さ 190)には入れる
	FRig W;
	W.World.AddGround();
	W.World.AddBoxMinMax(FVector(500, -300, 0), FVector(530, 300, 100));
	W.World.AddBoxMinMax(FVector(500, -300, 290), FVector(530, 300, 600));
	W.World.AddBoxMinMax(FVector(500, -300, 0), FVector(530, -50, 600));
	W.World.AddBoxMinMax(FVector(500, 50, 0), FVector(530, 300, 600));
	W.Start(FVector(200, 0, 1));
	W.Stick(0, 1, false);
	TW_CHECK(W.RunUntil(2.0, [&]() { return W.M.Feet.X > 600 && W.M.IsGrounded(); }));
	TW_CHECK(W.Mantles == 1);
	W.CheckPen();
}

TW_TEST(Mover_HookSwing)
{
	for (const double Fps : { 20.0, 72.0, 120.0 })
	{
		FRig R;
		R.Dt = 1.0 / Fps;
		R.World.AddBoxMinMax(FVector(-100, -100, 3000), FVector(100, 100, 3100));
		R.M.Teleport(FVector(-900, 0, 2000));
		R.Hook(1, FVector(0, 0, 2999), 0.0);
		TW_REQUIRE(R.RunUntil(0.5, [&]() { return R.Attached > 0; }));
		// 綱が張ってからの力学的エネルギー
		R.RunUntil(2.0, [&]() { return R.M.Hooks[1].State == ETWHookState::Attached && FVector::Dist(R.M.Hooks[1].Tip, R.M.Feet + FVector(0, 0, 0.72 * 165)) > R.M.Hooks[1].Length - 1.0; });
		R.Run(0.1);
		const auto Energy = [&]() { return 0.5 * R.M.Velocity.SizeSquared() + 1080.0 * R.M.Feet.Z; };
		const double E0 = Energy();
		double Gain = 0.0, MaxStretch = 0.0, Low = 1e9;
		const double T0 = R.Now;
		R.RunUntil(8.0, [&]()
		{
			Gain = FMath::Max(Gain, Energy() - E0);
			MaxStretch = FMath::Max(MaxStretch, FVector::Dist(R.M.Hooks[1].Tip, R.M.Feet + FVector(0, 0, 0.72 * 165)) - R.M.Hooks[1].Length);
			Low = FMath::Min(Low, R.M.Feet.Z);
			return false;
		});
		const double Scale = E0 - 1080.0 * Low;
		std::printf("  振り子 %3.0ffps: %.0fs で最大増加 %+.3f%%, 残り %.1f%%, 伸び %.2fcm, 綱 %.0fcm\n", Fps, R.Now - T0, Gain / Scale * 100, (Energy() - 1080.0 * Low) / Scale * 100, MaxStretch, R.M.Hooks[1].Length);
		TW_CHECK(Gain < Scale * 0.002);
		TW_CHECK((Energy() - 1080.0 * Low) / Scale > 0.6);
		TW_CHECK(MaxStretch < 1.0);
		// 放すと少し浮く
		R.RunUntil(3.0, [&]() { return R.M.Velocity.Size() > 760; });
		const double Vz = R.M.Velocity.Z;
		R.In.Hands[1].bHookHeld = false;
		R.Tick();
		TW_CHECK(R.Released == 1 && !R.M.IsHooked());
		TW_CHECK(FVector(R.M.Velocity.X, R.M.Velocity.Y, Vz).Size() > 740);
		TW_NEAR(R.M.Velocity.Z, Vz + 160.0 - 1080.0 * R.Dt, 5.0);
	}
}

TW_TEST(Mover_HookReelToLedge)
{
	FRig R;
	R.World.AddGround();
	R.World.AddBoxMinMax(FVector(2000, -500, 0), FVector(3000, 500, 1200));
	R.Start(FVector(0, 0, 1));
	R.Hook(1, FVector(2001, 0, 1190), 1.0);
	const double T0 = R.Now;
	TW_REQUIRE(R.RunUntil(0.5, [&]() { return R.Attached > 0; }));
	const double Hit = R.Now - T0;
	R.Stick(0, 1);
	const bool bUp = R.RunUntil(4.0, [&]() { return R.M.Feet.Z > 1200 && R.M.IsGrounded(); });
	std::printf("  巻き取り 23m: 着弾 %.2fs, 屋上まで %.2fs, 最高速 %.0f, 乗り越え %d\n", Hit, R.Now - T0, R.MaxSpeed, R.Mantles);
	TW_CHECKF(bUp, "%s (%.0f %.0f %.0f)", ModeName(R.M.Mode), R.M.Feet.X, R.M.Feet.Y, R.M.Feet.Z);
	TW_CHECK(R.Mantles == 1 && !R.M.IsHooked());
	TW_CHECK(R.MaxSpeed <= 2600);
	R.CheckPen();
	// スティックを倒さなければ根元で静かにぶら下がり、ジャンプで前へ跳び出す
	FRig H;
	H.World.AddBoxMinMax(FVector(-300, -300, 1500), FVector(300, 300, 1600));
	H.M.Teleport(FVector(-600, 100, 500));
	H.Hook(0, FVector(0, 0, 1499), 1.0);
	H.Run(3.0);
	const double Hang = FVector::Dist(H.M.Hooks[0].Tip, H.M.Feet + FVector(0, 0, 0.72 * 165));
	std::printf("  ぶら下がり: 根元まで %.0fcm, 揺れ %.1fcm/s, 手応え %.2f\n", Hang, H.M.Velocity.Size(), H.M.Hooks[0].Tension);
	TW_CHECK(H.M.Velocity.Size() < 12 && Hang > 100 && Hang < 215);
	H.In.ViewYaw = 90;
	H.bJump = true;
	H.Tick();
	TW_CHECK(!H.M.IsHooked() && H.M.Velocity.Z > 500 && H.M.Velocity.Y > 400);
	H.CheckPen();
	// 届かない・刺さらない
	FRig N;
	N.World.AddGround(-20000);
	N.World.AddBoxMinMax(FVector(500, -300, -1000), FVector(520, 300, 1000), FTestMaterial(ETWSurface::Metal, ETWSurfaceFlags::NoHook));
	N.M.Teleport(FVector(0, 0, 0));
	N.Hook(0, FVector(500, 0, 110), 1.0);
	N.Run(0.1);
	TW_CHECK(N.Missed == 1 && N.Attached == 0 && N.M.Hooks[0].State == ETWHookState::Returning);
	N.Run(0.2);
	TW_CHECK(N.M.Hooks[0].State == ETWHookState::Idle);
	N.Hook(1, FVector(-9000, 0, 110), 1.0);
	N.Run(0.4);
	TW_CHECK(N.Missed == 1);
	N.Run(0.2);
	TW_CHECK(N.Missed == 2);
}

TW_TEST(Mover_HookTwo)
{
	FRig R;
	R.World.AddGround();
	R.World.AddBoxMinMax(FVector(1500, 600, 0), FVector(1600, 800, 2000));
	R.World.AddBoxMinMax(FVector(1500, -800, 0), FVector(1600, -600, 2000));
	R.Start(FVector(0, 0, 1));
	R.Hook(0, FVector(1501, -700, 1500), 1.0);
	R.Hook(1, FVector(1501, 700, 1500), 1.0);
	R.Run(0.75);
	std::printf("  2 本: 0.75s で (%.0f %.0f %.0f) 速さ %.0f 刺さり %d\n", R.M.Feet.X, R.M.Feet.Y, R.M.Feet.Z, R.M.Velocity.Size(), R.Attached);
	TW_CHECK(R.Attached == 2 && FMath::Abs(R.M.Feet.Y) < 5.0 && R.M.Feet.Z > 200 && R.M.Velocity.X > 800);
	// 腕を引くと一瞬だけ加速する。0.7 秒は続けて効かない
	FRig Y;
	Y.World.AddBoxMinMax(FVector(3000, -300, 0), FVector(3100, 300, 3000));
	Y.M.Teleport(FVector(0, 0, 1500));
	Y.Hook(1, FVector(3000, 0, 1610), 0.0);
	TW_REQUIRE(Y.RunUntil(0.5, [&]() { return Y.Attached > 0; }));
	const double V0 = Y.M.Velocity.X;
	for (int I = 0; I < 12; ++I)
	{
		Y.HandRel[1].X -= 300.0 * Y.Dt;
		Y.Tick();
	}
	std::printf("  腕を引く: %+.0fcm/s, 回数 %d\n", Y.M.Velocity.X - V0, Y.Yanks);
	TW_CHECK(Y.Yanks == 1 && Y.M.Velocity.X - V0 > 480);
	R.CheckPen();
}

TW_TEST(Mover_HookMovingBodies)
{
	// 昇降機に刺して吊られる
	FRig R;
	R.World.AddGround();
	const int32 Lift = R.World.AddBody(FVector(100, 100, 20), FVector(0, 0, 900));
	R.Start(FVector(0, 0, 1));
	R.Hook(1, FVector(0, 0, 880), 0.0);
	TW_REQUIRE(R.RunUntil(0.5, [&]() { return R.Attached > 0; }));
	R.World.SetBodyVelocity(Lift, FVector(0, 0, 250));
	R.Run(3.0);
	const double Rope = FVector::Dist(R.M.Hooks[1].Tip, R.M.Feet + FVector(0, 0, 0.72 * 165));
	std::printf("  昇降機に吊られる: 3s で z=%.0f, vz=%.0f, 綱 %.1f/%.1f\n", R.M.Feet.Z, R.M.Velocity.Z, Rope, R.M.Hooks[1].Length);
	TW_CHECK(R.M.Feet.Z > 600 && R.M.Velocity.Z > 200 && R.M.Velocity.Z < 300);
	TW_CHECK(Rope < R.M.Hooks[1].Length + 6.0);
	TW_NEAR(R.M.Hooks[1].Tip.Z, R.World.BodyPose(Lift).GetLocation().Z - 20.0, 0.1);
	// 壊れたら外れる
	R.World.DestroyBody(Lift);
	R.Tick();
	TW_CHECK(!R.M.IsHooked() && R.Released == 1 && R.M.Mode == ETWMove::Air);
	R.CheckPen();
	// 水車の縁に刺して回される。巻き取りでも振り回されて壊れない
	FRig W;
	W.World.AddGround();
	const int32 Wheel = W.World.AddBody(FVector(400, 40, 400), FVector(0, 0, 900));
	W.World.SetBodyVelocity(Wheel, FVector::ZeroVector, FVector(0, 0.8, 0));
	W.M.Teleport(FVector(-600, 0, 700));
	W.Hook(0, FVector(-390, 0, 900), 0.0);
	TW_REQUIRE(W.RunUntil(0.5, [&]() { return W.Attached > 0; }));
	W.Run(4.0);
	const double Fast = W.MaxSpeed;
	W.In.Hands[0].Reel = 1.0;
	W.Run(4.0);
	std::printf("  水車: 吊られて最高 %.0fcm/s, 巻いて最高 %.0f, めり込み %.3f, %s\n", Fast, W.MaxSpeed, W.WorstPen, ModeName(W.M.Mode));
	TW_CHECK(Fast < 1800 && W.MaxSpeed < 2700);
	W.CheckPen(1.0);
}

TW_TEST(Mover_FindHookTarget)
{
	FTestWorld World;
	World.AddBoxMinMax(FVector(2000, -100, 0), FVector(2020, 100, 1000));
	FTWMover M;
	FVector P;
	bool bAssist = false;
	const FVector O(0, 0, 500);
	TW_CHECK(M.FindHookTarget(O, FVector(1, 0, 0), World, P, bAssist) && !bAssist);
	TW_NEAR(P, FVector(2000, 0, 500), 1e-6);
	// 縁を 40 cm 外しても刺さる。200 cm 外したら刺さらない
	TW_CHECK(M.FindHookTarget(O, FVector(2000, 140, 0), World, P, bAssist) && bAssist);
	TW_NEAR(P.Y, 100.0, 1.0);
	TW_CHECK(!M.FindHookTarget(O, FVector(2000, 300, 0), World, P, bAssist));
	// 輪金具は 5 度ずれても優先。遮られていれば選ばない
	M.HookPoints.Add(FVector(1000, 87, 500));
	TW_CHECK(M.FindHookTarget(O, FVector(1, 0, 0), World, P, bAssist) && bAssist);
	TW_NEAR(P, FVector(1000, 87, 500), 1e-6);
	World.AddBoxMinMax(FVector(500, 20, 0), FVector(510, 200, 1000), FTestMaterial(ETWSurface::Metal, ETWSurfaceFlags::NoHook));
	TW_CHECK(M.FindHookTarget(O, FVector(1, 0, 0), World, P, bAssist) && !bAssist);
	TW_CHECK(!M.FindHookTarget(O, FVector(1, 0.1, 0), World, P, bAssist));
	TW_CHECK(!M.FindHookTarget(O, FVector::ZeroVector, World, P, bAssist));
	// 当たり判定の無い輪金具にも実際に刺さる
	FRig R;
	R.World.AddGround(-5000);
	R.M.Teleport(FVector(0, 0, 0));
	R.M.HookPoints.Add(FVector(1500, 0, 900));
	R.Hook(1, FVector(1500, 40, 930), 1.0);
	R.Run(0.3);
	TW_CHECK(R.Attached == 1);
	TW_NEAR(R.M.Hooks[1].Tip, FVector(1500, 0, 900), 1e-6);
}

TW_TEST(Mover_Zip)
{
	FRig R;
	R.World.AddGround();
	const TArray<FVector> Line = { FVector(0, 0, 1500), FVector(1500, 0, 1200), FVector(3000, 500, 700) };
	R.M.Teleport(FVector(0, 30, 1500 - 190));
	R.In.Hands[1].bGrip = true;
	R.In.Hands[1].bCanClimb = false;
	R.M.StartZip(Line, 0.0, 1);
	const double T0 = R.Now;
	R.Run(0.5);
	TW_CHECK(R.M.Mode == ETWMove::Zip);
	TW_NEAR(R.M.Feet.Y, 0.0, 1.0);
	TW_NEAR(R.M.Feet.Z, 1500 - R.M.Feet.X * 0.2 - 195, 2.0);
	double Top = 0.0;
	TW_CHECK(R.RunUntil(8.0, [&]() { Top = FMath::Max(Top, R.M.Velocity.Size()); return R.ZipEnds > 0; }));
	std::printf("  滑車: %.2fs で 31m, 最高 %.0fcm/s, 離脱 %.0fcm/s\n", R.Now - T0, Top, R.M.Velocity.Size());
	TW_NEAR(R.M.Velocity.Size(), Top * 0.8, 25.0);
	TW_CHECK(R.M.Mode == ETWMove::Air);
	// 途中で跳ぶ / 放す
	for (const bool bJumpOff : { true, false })
	{
		R.M.Teleport(FVector(0, 0, 1305));
		R.In.Hands[1].bGrip = true;
		R.M.StartZip(Line, 300.0, 1);
		R.Run(0.4);
		const FVector V = R.M.Velocity;
		R.ZipEnds = 0;
		R.bJump = bJumpOff;
		R.In.Hands[1].bGrip = bJumpOff;
		R.Tick();
		TW_CHECK(R.ZipEnds == 1 && R.M.Mode == ETWMove::Air);
		TW_NEAR(R.M.Velocity, V + FVector(0, 0, bJumpOff ? 336 : 0), 25.0);
	}
	// 途中の壁で止まる
	R.World.AddBoxMinMax(FVector(900, -200, 0), FVector(950, 200, 1300));
	R.M.Teleport(FVector(0, 0, 1305));
	R.In.Hands[1].bGrip = true;
	R.M.StartZip(Line, 0.0, 1);
	TW_CHECK(R.RunUntil(3.0, [&]() { return R.M.Mode != ETWMove::Zip; }));
	TW_CHECK(R.M.Feet.X < 875);
	R.CheckPen();
}

// 街の索道はどれも終点の真下に柱が立つ。勢いのまま柱へ当てない
TW_TEST(Mover_ZipEndPost)
{
	const TArray<FVector> Lines[] = {
		{ FVector(-3670, 6770, 1882), FVector(-2040, 1460, 282) },
		{ FVector(2922, -3800, 3400 + 282), FVector(13845, -1420, 1200 + 282) } };
	for (const TArray<FVector>& Line : Lines)
	{
		for (const bool bPost : { false, true })
		{
			FRig R;
			const FVector End = Line.Last();
			const FVector Flat = TWHorizontal(End - Line[0]).GetSafeNormal();
			const FVector At = End + Flat * 3.0;
			R.World.AddGround(End.Z - 282.0);
			R.World.AddBoxMinMax(At + FVector(-18, -18, -282), At + FVector(18, 18, 4));
			R.In.Hands[1].bCanClimb = false;
			R.M.Teleport(Line[0] - FVector(0, 0, 195));
			R.In.Hands[1].bGrip = true;
			R.M.StartZip(Line, 60.0, 1, bPost);
			double Top = 0.0, Jolt = 0.0, Exit = 0.0;
			FVector Was = R.M.Velocity;
			R.Tick();
			Was = R.M.Velocity;
			const bool bDone = R.RunUntil(20.0, [&]()
			{
				Top = FMath::Max(Top, R.M.Velocity.Size());
				Jolt = FMath::Max(Jolt, Was.Size() - R.M.Velocity.Size());
				Was = R.M.Velocity;
				Exit = Was.Size();
				return R.ZipEnds > 0;
			});
			TW_CHECK(bDone);
			const double Gap = FVector::DotProduct(At - R.M.Feet, Flat);
			// 放した後、柱に触れて止まるまでの一番大きな速度の落ち
			double After = 0.0;
			R.RunUntil(1.5, [&]()
			{
				After = FMath::Max(After, TWHorizontal(Was).Size() - TWHorizontal(R.M.Velocity).Size());
				Was = R.M.Velocity;
				return false;
			});
			std::printf("  柱 %s: 最高 %.0f, 1 フレームの減速 %.0f, 離脱 %.0f cm/s で柱まで %.0f cm, その後 %.0f\n", bPost ? "手前で緩める" : "そのまま", Top, Jolt, Exit, Gap, After);
			TW_CHECK(Top > 1200.0);
			if (bPost)
			{
				TW_CHECK(Jolt < 100.0 && After < 320.0 && Exit < 400.0 && Gap > 100.0);
				TW_CHECK(R.M.IsGrounded());
			}
			R.CheckPen();
		}
	}
}

TW_TEST(Mover_LadderClimb)
{
	FRig R;
	R.World.AddGround();
	R.World.AddBoxMinMax(FVector(60, -300, 0), FVector(400, 300, 600));
	R.World.AddBoxMinMax(FVector(52, -25, 0), FVector(60, 25, 600), Ladder);
	R.Start(FVector(20, 0, 1));
	const double T0 = R.Now;
	// 交互に掴んで引き下ろす。1 回 50 cm
	const double High = 190.0, Low = 125.0;
	int Hand = 0;
	int Pulls = 0;
	R.HandRel[0] = FVector(32, -10, High);
	R.HandRel[1] = FVector(32, 10, High);
	while (R.Mantles == 0 && Pulls < 14)
	{
		R.HandRel[Hand].Z = High;
		R.In.Hands[Hand].bGrip = true;
		R.Tick();
		TW_REQUIRE(R.M.bHandHold[Hand]);
		R.In.Hands[1 - Hand].bGrip = false;
		R.RunUntil(0.4, [&]() { R.HandRel[Hand].Z -= 180.0 * R.Dt; return R.HandRel[Hand].Z <= Low || R.Mantles > 0; });
		Hand = 1 - Hand;
		++Pulls;
		if (R.M.Feet.Z > 430)
		{
			break;
		}
	}
	std::printf("  はしご: %d 回で %.0fcm / %.1fs", Pulls, R.M.Feet.Z, R.Now - T0);
	TW_CHECK(R.M.Feet.Z > 430 && R.M.Mode == ETWMove::Climb);
	// 放して振り上げた勢いが残る
	R.In.Hands[0].bGrip = R.In.Hands[1].bGrip = false;
	R.Tick();
	TW_CHECK(R.M.Mode == ETWMove::Air && R.M.Velocity.Z > 80 && R.M.Velocity.Z < 400);
	R.CheckPen();

	// 縁に掴まり、胸の下まで引いて乗り上げる
	FRig L;
	L.World.AddGround();
	L.World.AddBoxMinMax(FVector(60, -300, 0), FVector(800, 300, 500));
	L.M.Teleport(FVector(30, 0, 320));
	L.HandRel[0] = FVector(28, -20, 175);
	L.HandRel[1] = FVector(28, 20, 175);
	L.In.Hands[0].bGrip = L.In.Hands[1].bGrip = true;
	L.Tick();
	TW_REQUIRE(L.M.Mode == ETWMove::Climb && L.Grabs == 2);
	L.Run(0.5);
	TW_NEAR(L.M.Velocity, FVector::ZeroVector, 1.0);
	const double T1 = L.Now;
	TW_CHECK(L.RunUntil(1.5, [&]() { L.HandRel[0].Z -= 200 * L.Dt; L.HandRel[1].Z -= 200 * L.Dt; return L.M.Feet.Z > 500 && L.M.IsGrounded(); }));
	std::printf(", 縁の引き上げ %.2fs\n", L.Now - T1);
	TW_CHECK(L.Mantles == 1);
	L.CheckPen();
	// 平らな床や、縁の無い壁の途中は掴めない
	FRig N;
	N.World.AddGround();
	N.World.AddBoxMinMax(FVector(60, -300, 0), FVector(800, 300, 500));
	N.Start(FVector(20, 0, 1));
	N.HandRel[0] = FVector(20, 0, 5);
	N.HandRel[1] = FVector(36, 0, 150);
	N.In.Hands[0].bGrip = N.In.Hands[1].bGrip = true;
	N.Run(0.2);
	TW_CHECK(N.Grabs == 0);
	// 動く足場の縁
	FRig B;
	B.World.AddGround();
	const int32 Lift = B.World.AddBody(FVector(100, 100, 20), FVector(150, 0, 500));
	B.M.Teleport(FVector(15, 0, 340));
	B.HandRel[0] = FVector(28, 0, 172);
	B.In.Hands[0].bGrip = true;
	B.Tick();
	TW_REQUIRE(B.M.bHandHold[0]);
	B.World.SetBodyVelocity(Lift, FVector(0, 150, 100));
	B.Run(1.0);
	TW_NEAR(B.M.Feet, FVector(15, 150, 440), 4.0);
	B.In.Hands[0].bGrip = false;
	B.Tick();
	TW_NEAR(B.M.Velocity.Y, 150.0, 5.0);
	B.CheckPen(0.3);
}

TW_TEST(Mover_RoomScale)
{
	FRig R;
	R.World.AddGround();
	R.World.AddBoxMinMax(FVector(100, -300, 0), FVector(200, 300, 300));
	R.Start(FVector(0, 0, 1));
	R.In.RoomDelta = FVector(2, 1, 0);
	R.Run(1.5);
	TW_NEAR(R.M.Feet.X, 100 - 26.5, 0.6);
	TW_NEAR(R.M.Feet.Y, 108.0, 2.0);
	TW_CHECK(R.M.Velocity.Size() < 1.0 && R.M.Mode == ETWMove::Ground);
	// 台の端から歩いて落ちる
	R.World.AddBoxMinMax(FVector(-600, -300, 0), FVector(-300, 300, 200));
	R.Start(FVector(-450, 0, 201));
	R.In.RoomDelta = FVector(2, 0, 0);
	R.Run(2.0);
	TW_CHECK(R.M.Feet.X > -300 && R.M.Feet.Z < 1);
	R.CheckPen();
}

TW_TEST(Mover_LowCeiling)
{
	FRig R;
	R.World.AddGround();
	R.World.AddBoxMinMax(FVector(300, -300, 130), FVector(900, 300, 400));
	R.Start(FVector(0, 0, 1));
	R.Stick(0, 1);
	R.Run(1.2);
	TW_NEAR(R.M.Feet.X, 300 - 26.5, 0.6);
	// 実際にかがむと通れ、中で立っても天井までしか伸びない
	R.In.EyeHeight = 100;
	TW_CHECK(R.RunUntil(3.0, [&]() { return R.M.Feet.X > 600; }));
	R.Stick(0, 0);
	R.In.EyeHeight = 175;
	R.Run(0.6);
	TW_CHECKF(R.M.HalfHeight() > 64 && R.M.HalfHeight() <= 65, "%.2f", R.M.HalfHeight());
	// 中で跳んでも頭を打つだけ
	R.bJump = true;
	R.Run(0.5);
	TW_CHECK(R.M.Mode == ETWMove::Ground);
	R.Stick(0, 1);
	R.Run(1.0);
	TW_NEAR(R.M.HalfHeight(), 93.5, 0.01);
	R.CheckPen();
}

TW_TEST(Mover_MovingPlatform)
{
	FRig R;
	const int32 Lift = R.World.AddBody(FVector(150, 150, 20), FVector(0, 0, -20));
	R.World.AddGround(-3000);
	R.Start(FVector(50, 0, 1));
	R.World.SetBodyVelocity(Lift, FVector(200, 0, 300), FVector(0, 0, 0.7));
	R.AirFrames = 0;
	R.Run(2.0);
	const FVector Local = R.World.WorldToBody(Lift, R.M.Feet);
	TW_NEAR(Local, FVector(50, 0, 20.5), 1.0);
	TW_CHECKF(R.AirFrames == 0, "%d", R.AirFrames);
	R.bJump = true;
	R.Tick();
	std::printf("  昇降床: 相対ずれ %.2fcm, 跳ぶと vz=%.0f vx=%.0f\n", (Local - FVector(50, 0, 20.5)).Size(), R.M.Velocity.Z, R.M.Velocity.X);
	TW_CHECK(R.M.Velocity.Z > 820);
	R.CheckPen(0.3);
	// 急に下がる床でも浮かない
	FRig D;
	const int32 Down = D.World.AddBody(FVector(150, 150, 20), FVector(0, 0, -20));
	D.Start(FVector(0, 0, 1));
	D.World.SetBodyVelocity(Down, FVector(0, 0, -400));
	D.AirFrames = 0;
	D.Run(1.0);
	TW_CHECK(D.AirFrames == 0);
	// 壁に押される
	FRig P;
	P.World.AddGround();
	const int32 Wall = P.World.AddBody(FVector(20, 200, 200), FVector(-100, 0, 201));
	P.Start(FVector(0, 0, 1));
	P.World.SetBodyVelocity(Wall, FVector(300, 0, 0));
	P.Run(1.0);
	TW_CHECK(P.M.Feet.X > 240);
	P.CheckPen(1.0);
	// 足場が消える
	D.World.DestroyBody(Down);
	D.Tick();
	TW_CHECK(D.M.Mode == ETWMove::Air);
}

TW_TEST(Mover_FrameRate)
{
	struct FResult { FVector End; double Dist; };
	const auto Course = [](double Fps, int Kind)
	{
		FRig R;
		R.Dt = 1.0 / Fps;
		R.World.AddGround();
		double Path = 0.0;
		FVector Prev = FVector::ZeroVector;
		const auto Track = [&](double T) { R.RunUntil(T, [&]() { Path += FVector::Dist(R.M.Feet, Prev); Prev = R.M.Feet; return false; }); };
		if (Kind == 0)
		{
			// 走る → 跳ぶ → 滑る
			R.Start(FVector(0, 0, 1));
			Prev = R.M.Feet;
			R.Stick(0, 1);
			Track(0.5);
			R.bJump = true;
			Track(1.3);
			R.In.bCrouch = true;
			Track(1.0);
		}
		else if (Kind == 1)
		{
			// 壁走り → 壁ジャンプ
			R.World.AddBoxMinMax(FVector(-500, 60, 0), FVector(6000, 100, 1500));
			R.M.Teleport(FVector(0, 20, 600));
			R.M.Launch(FVector(700, 50, 0), true);
			Prev = R.M.Feet;
			Track(1.2);
			R.bJump = true;
			Track(0.5);
		}
		else
		{
			// フックで巻き取り → 放して飛ぶ
			R.World.AddBoxMinMax(FVector(2500, -500, 0), FVector(3000, 500, 1500));
			R.Start(FVector(0, 0, 1));
			Prev = R.M.Feet;
			R.Hook(0, FVector(2501, 0, 1400), 1.0);
			Track(0.9);
			R.In.Hands[0].bHookHeld = false;
			Track(0.4);
		}
		TW_CHECK(R.WorstPen < 0.05);
		return FResult{ R.M.Feet, Path };
	};
	static const char* const Names[] = { "走る跳ぶ滑る", "壁走り", "フック" };
	for (int K = 0; K < 3; ++K)
	{
		const FResult Slow = Course(20, K);
		const FResult Mid = Course(72, K);
		const FResult Fast = Course(120, K);
		const double Diff = FVector::Dist(Slow.End, Fast.End) / Fast.Dist;
		std::printf("  20fps と 120fps の差 (%s): %.2f%%, 72fps %.2f%% / %.0fcm\n", Names[K], Diff * 100, FVector::Dist(Mid.End, Fast.End) / Fast.Dist * 100, Fast.Dist);
		TW_CHECKF(Diff < 0.05, "%.3f", Diff);
	}
}

TW_TEST(Mover_GrooveAndEaves)
{
	// 立てない急斜面どうしの谷に落ちても、必ず跳んで抜け出せる
	FRig R;
	R.World.AddRamp(FVector(0, 0, 0), 0, 400, 700, 2000);
	R.World.AddRamp(FVector(0, 0, 0), 180, 400, 700, 2000);
	R.M.Teleport(FVector(20, 0, 300));
	R.Run(2.0);
	const double Rest = R.M.Velocity.Size();
	const double Z = R.M.Feet.Z;
	double Top = Z;
	R.bJump = true;
	R.RunUntil(1.0, [&]() { Top = FMath::Max(Top, R.M.Feet.Z); return false; });
	std::printf("  60 度の谷: 静止 %.0fcm/s, 跳ぶと %+.0fcm\n", Rest, Top - Z);
	TW_CHECK(R.Jumps == 1 && Top - Z > 60);
	R.CheckPen();
	// 張り出した庇の下からは、庇を突き抜けて上がらない
	FRig E;
	E.World.AddGround();
	E.World.AddBoxMinMax(FVector(300, -300, 0), FVector(900, 300, 205));
	E.World.AddBoxMinMax(FVector(200, -300, 190), FVector(900, 300, 205));
	E.Start(FVector(235, 0, 1));
	E.Stick(0, 1);
	E.Run(1.0);
	TW_CHECKF(E.Mantles == 0 && E.M.Mode == ETWMove::Ground, "%d", E.Mantles);
	// 庇の外から跳べば届く
	E.Stick(0, 0);
	E.Start(FVector(60, 0, 1));
	E.Stick(0, 1);
	E.Run(0.08);
	E.bJump = true;
	TW_CHECK(E.RunUntil(1.5, [&]() { return E.M.Feet.Z > 205 && E.M.IsGrounded(); }));
	E.CheckPen();
}

TW_TEST(Mover_BadInputAndAllocs)
{
	FRig R;
	R.World.AddGround();
	R.World.AddBoxMinMax(FVector(300, -300, 0), FVector(400, 300, 300));
	R.M.HookPoints.Add(FVector(300, 0, 280));
	R.Start(FVector(0, 0, 1));
	const double Bad = FMath::Sqrt(-1.0);
	FTWMoveInput I = R.In;
	I.Stick = FVector2D(Bad, 1.0);
	I.ViewYaw = Bad;
	I.EyeHeight = 1.0 / 0.0;
	I.RoomDelta = FVector(Bad, 0, 0);
	I.Hands[0].bTracked = true;
	I.Hands[0].Pos = FVector(Bad, 0, 0);
	I.Hands[0].bHookPressed = I.Hands[0].bHookHeld = true;
	I.Hands[1].Reel = Bad;
	for (const double D : { 0.01, 0.0, -1.0, Bad, 5.0 })
	{
		R.M.Tick(D, I, R.World);
		TW_CHECK(!R.M.Feet.ContainsNaN() && !R.M.Velocity.ContainsNaN());
	}
	TW_NEAR(R.M.Feet, FVector(0, 0, 0.5), 0.01);
	R.M.Launch(FVector(Bad, 0, 0), true);
	R.M.StartZip({ FVector(0, 0, 0) }, 0.0, 0);
	TW_CHECK(R.M.Mode == ETWMove::Ground);
	R.M.ReleaseHook(7);
	// 定常状態で配列を確保しない
	const auto Before = TWShim::HeapAllocs();
	R.Stick(0.3, 1);
	R.Hook(0, FVector(300, 0, 280), 1.0);
	R.Run(1.0);
	R.bJump = true;
	R.Run(1.0);
	TW_CHECK(TWShim::HeapAllocs() == Before);
	R.M.Teleport(FVector(1, 2, 3));
	TW_CHECK(R.M.HookPoints.Num() == 1 && !R.M.IsHooked() && R.M.Mode == ETWMove::Air && R.M.Velocity.IsZero());
}
