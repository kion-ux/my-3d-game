// 敵の判断・任務進行・経路・脚の試験
// TW_NEEDS: Brain Director Nav Limbs
#include "Core/TWBrain.h"
#include "Core/TWDirector.h"
#include "Core/TWLimbs.h"
#include "Core/TWNav.h"
#include "test_framework.h"
#include "world.h"

namespace
{
	constexpr double Frame = 1.0 / 72.0;

	FTWBrainConfig ConfigOf(ETWEnemy Kind)
	{
		FTWBrainConfig C;
		C.Kind = Kind;
		if (Kind == ETWEnemy::Drone)
		{
			C.KeepNear = 700.0;
			C.KeepFar = 1900.0;
			C.BurstCount = 2;
			C.Speed = 700.0;
		}
		else if (Kind == ETWEnemy::Crawler)
		{
			C.Speed = 650.0;
		}
		else if (Kind == ETWEnemy::Lockmaster)
		{
			C.BurstCount = 6;
			C.Cooldown = 3.0;
			C.Speed = 0.0;
		}
		return C;
	}

	enum class EMotion { Stand, Run, Fly };

	struct FPlayerSim
	{
		EMotion Motion = EMotion::Stand;
		double T = 0.0;
		FVector At(double Time) const
		{
			switch (Motion)
			{
			case EMotion::Run:                      // 500 cm/s でジグザグに走る
			{
				const double Leg = FMath::Fmod(Time, 4.0);
				const double Side = Leg < 2.0 ? Leg : 4.0 - Leg;
				return FVector(FMath::Sin(Time * 0.35) * 500.0, (Side - 1.0) * 450.0, 130.0);
			}
			case EMotion::Fly:                      // 1400 cm/s 前後の振り子を、向きを変えながら
			{
				const double A = Time * 1.9;
				return FVector(FMath::Cos(A) * 750.0, FMath::Sin(A * 0.87 + 0.4) * 750.0, 650.0 + FMath::Sin(A * 1.7) * 280.0);
			}
			default:
				return FVector(0.0, 0.0, 130.0);
			}
		}
		FVector VelocityAt(double Time) const { return (At(Time + 0.002) - At(Time - 0.002)) / 0.004; }
	};

	/** 胸の点から足元と頭までを芯とする体。半径込みで当たったか */
	bool HitsBody(const FVector& A, const FVector& B, const FVector& Chest, double Radius)
	{
		for (int32 I = 0; I <= 8; ++I)
		{
			const FVector P = FMath::Lerp(A, B, I / 8.0);
			const FVector C(Chest.X, Chest.Y, FMath::Clamp(P.Z, Chest.Z - 100.0, Chest.Z + 25.0));
			if (FVector::Dist(P, C) <= Radius)
			{
				return true;
			}
		}
		return false;
	}

	struct FDuel
	{
		int32 Shots = 0;
		int32 Hits = 0;
		int32 Lunges = 0;
		int32 Bites = 0;
		double Rate() const { return Shots + Lunges > 0 ? static_cast<double>(Hits + Bites) / (Shots + Lunges) : 0.0; }
	};

	FDuel RunDuel(ETWEnemy Kind, EMotion Motion, double Seconds)
	{
		struct FBolt
		{
			FVector P;
			FVector V;
			double Life;
		};
		FDuel R;
		const FTWBrainConfig Cfg = ConfigOf(Kind);
		for (uint32 Seed = 1; Seed <= 6; ++Seed)
		{
			FTWBrain Brain;
			Brain.Init(Cfg, Seed);
			FPlayerSim Player;
			Player.Motion = Motion;
			TArray<FBolt> Bolts;
			FVector Self = FVector(1500.0, 300.0, Kind == ETWEnemy::Drone ? 700.0 : 100.0).RotateAngleAxis(Seed * 60.0, FVector::UpVector);
			FVector Vel = FVector::ZeroVector;
			double Leap = 0.0;
			bool bBit = false;
			FTWIntent Intent;
			for (double T = Seed * 0.7; T < Seconds; T += Frame)
			{
				const FVector Chest = Player.At(T);
				FTWSense S;
				S.Self = Self;
				S.SelfVelocity = Vel;
				S.Forward = TWHorizontal(Chest - Self).GetSafeNormal(UE_SMALL_NUMBER, FVector::ForwardVector);
				S.Target = Chest;
				S.TargetVelocity = Player.VelocityAt(T);
				S.bTargetVisible = true;
				S.bTargetAirborne = Motion == EMotion::Fly;
				S.bPathDone = FVector::DistXY(Self, Intent.MoveTo) < 50.0;
				S.bToken = Intent.bWantToken;
				Brain.Tick(Frame, S, Intent);
				if (Intent.bFire)
				{
					Bolts.Add(FBolt{ Self, Intent.FireDir * Cfg.BoltSpeed, 2.0 });
					++R.Shots;
				}
				if (Intent.bLunge)
				{
					Vel = Intent.LungeVelocity;
					Leap = Cfg.LungeTime;
					bBit = false;
					++R.Lunges;
				}
				const FVector Old = Self;
				if (Leap > 0.0)
				{
					Leap -= Frame;
					Self += Vel * Frame;
					Vel.Z -= Kind == ETWEnemy::Drone ? 0.0 : FTWBrain::LungeGravity * Frame;
					if (!bBit && HitsBody(Old, Self, Chest, 75.0))
					{
						bBit = true;
						++R.Bites;
					}
				}
				else
				{
					Vel = Intent.bMove ? (Intent.MoveTo - Self).GetSafeNormal() * Cfg.Speed : FVector::ZeroVector;
					Self += Vel * Frame;
					Self.Z = Kind == ETWEnemy::Drone ? Self.Z : 100.0;
				}
				for (int32 I = Bolts.Num() - 1; I >= 0; --I)
				{
					FBolt& B = Bolts[I];
					const FVector Next = B.P + B.V * Frame;
					// 相手も動くので、相手から見た相対の線分で調べる
					const bool bHit = HitsBody(B.P, Next - (Player.At(T + Frame) - Chest), Chest, 36.0);
					R.Hits += bHit ? 1 : 0;
					B.P = Next;
					B.Life -= Frame;
					if (bHit || B.Life <= 0.0)
					{
						Bolts.RemoveAtSwap(I, 1, EAllowShrinking::No);
					}
				}
			}
		}
		return R;
	}

	FTWSense Facing(double Dist)
	{
		FTWSense S;
		S.Self = FVector(Dist, 0.0, 100.0);
		S.Forward = FVector(-1.0, 0.0, 0.0);
		S.Target = FVector(0.0, 0.0, 130.0);
		S.bTargetVisible = true;
		return S;
	}
}

// ---------------------------------------------------------------- 判断

TW_TEST(Mind_Brain_DuelsFavourSpeed)
{
	const ETWEnemy Kinds[] = { ETWEnemy::Drone, ETWEnemy::Sentinel, ETWEnemy::Crawler, ETWEnemy::Lockmaster };
	const char* Names[] = { "Drone", "Sentinel", "Crawler", "Lockmaster" };
	for (int32 K = 0; K < 4; ++K)
	{
		const FDuel Stand = RunDuel(Kinds[K], EMotion::Stand, 90.0);
		const FDuel Run = RunDuel(Kinds[K], EMotion::Run, 90.0);
		const FDuel Fly = RunDuel(Kinds[K], EMotion::Fly, 90.0);
		printf("    %-10s 静止 %.2f (%d発 %d跳) 走行 %.2f (%d発 %d跳) 飛行 %.2f (%d発 %d跳)\n", Names[K], Stand.Rate(), Stand.Shots, Stand.Lunges, Run.Rate(), Run.Shots, Run.Lunges, Fly.Rate(), Fly.Shots, Fly.Lunges);
		TW_CHECKF(Stand.Shots + Stand.Lunges >= 60, "%s が攻めない", Names[K]);
		TW_CHECKF(Stand.Rate() >= 0.3, "%s 静止 %.3f", Names[K], Stand.Rate());
		TW_CHECKF(Run.Rate() < Stand.Rate(), "%s 走行 %.3f", Names[K], Run.Rate());
		TW_CHECKF(Fly.Rate() <= Stand.Rate() * 0.5, "%s 飛行 %.3f", Names[K], Fly.Rate());
		TW_CHECK(Kinds[K] != ETWEnemy::Crawler || (Stand.Shots == 0 && Stand.Lunges > 0));
		TW_CHECK(Kinds[K] != ETWEnemy::Drone || (Stand.Shots > 0 && Stand.Lunges > 0));
		TW_CHECK(K == 0 || K == 2 || Stand.Lunges == 0);
	}
}

TW_TEST(Mind_Brain_TimingAndBurst)
{
	FTWBrain B;
	B.Init(ConfigOf(ETWEnemy::Sentinel), 3);
	FTWSense S = Facing(1500.0);
	S.bToken = true;
	FTWIntent I;
	double AlertStart = -1.0;
	double AimStart = -1.0;
	TArray<double> Shots;
	ETWBrain Last = B.State;
	for (double T = 0.0; T < 6.0; T += Frame)
	{
		B.Tick(Frame, S, I);
		if (B.State != Last)
		{
			AlertStart = B.State == ETWBrain::Alert ? T : AlertStart;
			if (Last == ETWBrain::Alert)
			{
				TW_NEAR(T - AlertStart, 0.7, 0.03);
			}
			AimStart = B.State == ETWBrain::Aim ? T : AimStart;
			if (Last == ETWBrain::Aim && B.State == ETWBrain::Burst)
			{
				TW_NEAR(T - AimStart, 0.65, 0.03);
			}
			if (Last == ETWBrain::Burst)
			{
				TW_CHECKF(Shots.Num() == 3, "%d 発", Shots.Num());
				TW_NEAR(Shots[1] - Shots[0], 0.16, Frame * 1.01);
				TW_NEAR(Shots[2] - Shots[1], 0.16, Frame * 1.01);
				Shots.Reset();
			}
			Last = B.State;
		}
		if (I.bFire)
		{
			Shots.Add(T);
			TW_CHECK(B.State == ETWBrain::Burst);
			TW_NEAR(I.FireDir.Size(), 1.0, 1e-9);
		}
	}
	TW_CHECK(AimStart > 0.0);
}

TW_TEST(Mind_Brain_TokensLostAndStagger)
{
	// 許可が無ければ歩哨番は狙わない
	FTWBrain B;
	B.Init(ConfigOf(ETWEnemy::Sentinel), 5);
	FTWSense S = Facing(1500.0);
	FTWIntent I;
	bool bAsked = false;
	for (int32 K = 0; K < 1000; ++K)
	{
		B.Tick(Frame, S, I);
		bAsked |= I.bWantToken;
		TW_REQUIRE(B.State != ETWBrain::Aim && B.State != ETWBrain::Burst && !I.bFire);
	}
	TW_CHECK(bAsked);
	// 見失って 4 秒を過ぎたら、最後に見た場所へ行ってから見回り
	S.bTargetVisible = false;
	S.Target = FVector(9000.0, 9000.0, 130.0);
	double Lost = 0.0;
	while (B.State != ETWBrain::Patrol && Lost < 30.0)
	{
		B.Tick(Frame, S, I);
		Lost += Frame;
		if (I.bMove)
		{
			S.Self += TWHorizontal(I.MoveTo - S.Self).GetSafeNormal() * (420.0 * Frame);
			S.bPathDone = false;
		}
	}
	TW_CHECKF(Lost > 4.0 && Lost < 8.0, "%.2f 秒", Lost);
	TW_CHECKF(FVector::DistXY(S.Self, B.LastSeen()) < 260.0, "%.0f", FVector::DistXY(S.Self, B.LastSeen()));
	TW_NEAR(B.LastSeen(), FVector(0.0, 0.0, 130.0), 1e-9);
	// 物音で向かう
	B.Hear(FVector(-3000.0, 0.0, 0.0));
	TW_CHECK(B.State == ETWBrain::Alert);
	for (int32 K = 0; K < 90; ++K)
	{
		B.Tick(Frame, S, I);
	}
	TW_CHECK(B.State == ETWBrain::Advance);
	TW_NEAR(I.MoveTo, FVector(-3000.0, 0.0, 0.0), 1e-6);
	// ひるみは長い方が残る。その間は撃たない
	S.bTargetVisible = true;
	S.bToken = true;
	B.Stagger(1.0);
	B.Stagger(0.2);
	double Down = 0.0;
	while (B.State == ETWBrain::Stagger && Down < 5.0)
	{
		B.Tick(Frame, S, I);
		Down += Frame;
		TW_CHECK(!I.bFire && !I.bLunge && !I.bMove);
	}
	TW_NEAR(Down, 1.0, 0.03);
	B.Kill();
	B.Wake();
	B.Hear(FVector::ZeroVector);
	B.Stagger(1.0);
	B.Tick(Frame, S, I);
	TW_CHECK(B.State == ETWBrain::Dead && !I.bMove && !I.bFire && !I.bWantToken);
}

TW_TEST(Mind_Brain_WakeAndLunge)
{
	// 起こされた這い番は、見えなくても相手の方へ向かい、近づけば飛ぶ
	FTWBrain B;
	B.Init(ConfigOf(ETWEnemy::Crawler), 9);
	FTWSense S = Facing(3000.0);
	S.bTargetVisible = false;
	FTWIntent I;
	B.Tick(Frame, S, I);
	TW_CHECK(B.State == ETWBrain::Dormant);
	B.Wake();
	TW_CHECK(B.State == ETWBrain::Alert);
	int32 Lunges = 0;
	double First = 0.0;
	for (double T = 0.0; T < 12.0 && Lunges == 0; T += Frame)
	{
		S.bTargetVisible = T > 2.0;
		B.Tick(Frame, S, I);
		if (I.bMove)
		{
			S.Self += TWHorizontal(I.MoveTo - S.Self).GetSafeNormal() * (650.0 * Frame);
			S.bPathDone = false;
		}
		if (I.bLunge)
		{
			++Lunges;
			First = T;
			const FVector Land = S.Self + I.LungeVelocity * 0.55 - FVector(0.0, 0.0, 0.5 * FTWBrain::LungeGravity * 0.55 * 0.55);
			TW_NEAR(Land, S.Target, 1.0);
		}
	}
	TW_CHECK(Lunges == 1 && First > 2.0);
	const FVector V = TWBallisticVelocity(FVector(0.0, 0.0, 0.0), FVector(600.0, 100.0, 200.0), 0.8, 980.0);
	TW_NEAR(V * 0.8 - FVector(0.0, 0.0, 0.5 * 980.0 * 0.64), FVector(600.0, 100.0, 200.0), 1e-9);
}

TW_TEST(Mind_Brain_KeepsItsPlace)
{
	// 歩哨番は間合いを保って撃つたびに動き、見張り番は頭上を回る
	for (const ETWEnemy Kind : { ETWEnemy::Sentinel, ETWEnemy::Drone })
	{
		FTWBrain B;
		B.Init(ConfigOf(Kind), 21);
		FTWSense S = Facing(4500.0);
		FTWIntent I;
		FVector LastShotFrom = S.Self;
		int32 Bursts = 0;
		double Turned = 0.0;
		for (double T = 0.0; T < 60.0; T += Frame)
		{
			const ETWBrain Was = B.State;
			S.bToken = I.bWantToken;
			B.Tick(Frame, S, I);
			if (I.bMove)
			{
				const FVector To = I.MoveTo - S.Self;
				const FVector Old = S.Self - S.Target;
				S.Self += (Kind == ETWEnemy::Drone ? To : TWHorizontal(To)).GetSafeNormal() * (B.Cfg.Speed * Frame);
				Turned += FMath::Abs(FMath::FindDeltaAngleDegrees(Old.ToOrientationRotator().Yaw, (S.Self - S.Target).ToOrientationRotator().Yaw));
			}
			S.bPathDone = FVector::DistXY(S.Self, I.MoveTo) < 30.0;
			if (T > 12.0)
			{
				const double D = FVector::DistXY(S.Self, S.Target);
				TW_CHECKF(D > B.Cfg.KeepNear * 0.7 && D < B.Cfg.KeepFar * 1.1, "距離 %.0f", D);
				TW_CHECK(Kind != ETWEnemy::Drone || FMath::Abs(S.Self.Z - S.Target.Z - B.Cfg.HoverHeight) < 60.0);
			}
			if (B.State == ETWBrain::Burst && Was == ETWBrain::Aim)
			{
				TW_CHECKF(Bursts == 0 || Kind == ETWEnemy::Drone || FVector::Dist(LastShotFrom, S.Self) > 150.0, "撃った後に動かない %.0f", FVector::Dist(LastShotFrom, S.Self));
				LastShotFrom = S.Self;
				++Bursts;
			}
		}
		TW_CHECKF(Bursts >= 8 && Turned > 180.0, "%d 回 %.0f 度", Bursts, Turned);
	}
}

TW_TEST(Mind_Brain_CrawlerClimbsToRoof)
{
	// 相手が真上の屋根にいても「着いた」と思い込まず、登る経路を求め続ける
	FTWBrain B;
	B.Init(ConfigOf(ETWEnemy::Crawler), 4);
	FTWSense S = Facing(60.0);
	S.Target.Z = 900.0;
	S.bPathDone = false;
	S.bToken = true;
	FTWIntent I;
	for (double T = 0.0; T < 5.0; T += Frame)
	{
		B.Tick(Frame, S, I);
		TW_CHECK(T < 0.8 || (I.bMove && !I.bLunge));
	}
}

// ---------------------------------------------------------------- 任務

namespace
{
	/** 出た敵を順に倒していく。1 波ごとの出現数と間隔も調べる */
	struct FMissionSim
	{
		FTWDirector D;
		FTWRandom R{ 77 };
		TArray<FTWSpawnRequest> Spawns;
		TArray<ETWEnemy> Live;
		int32 Spawned = 0;
		int32 MaxAlive = 0;
		double Clock = 0.0;
		double LastSpawn = -10.0;
		double KillT = 0.0;

		void Step(double Dt)
		{
			Clock += Dt;
			D.Tick(Dt, true, Spawns);
			TW_CHECK(Spawns.Num() <= 1);
			for (const FTWSpawnRequest& Q : Spawns)
			{
				TW_CHECKF(Clock - LastSpawn >= 0.3 - 1e-9, "間隔 %.3f", Clock - LastSpawn);
				TW_CHECK(Q.Stage == D.Stage && D.Phase == ETWPhase::Tower);
				LastSpawn = Clock;
				Live.Add(Q.Kind);
				++Spawned;
			}
			MaxAlive = FMath::Max(MaxAlive, Live.Num());
			TW_CHECKF(D.Alive == Live.Num(), "%d != %d", D.Alive, Live.Num());
			KillT -= Dt;
			if (Live.Num() > 0 && KillT <= 0.0)
			{
				KillT = R.Range(0.3, 2.5);
				D.AddKill(Live[0], R.Unit() < 0.5 ? ETWStyle::Weak | ETWStyle::Air : ETWStyle::None);
				Live.RemoveAt(0);
			}
		}
		/** 塔 1 つを終える。DieAt 秒ごとに 1 度死ぬ */
		bool PlayTower(int32 Tower, int32 DeathsLeft)
		{
			D.EnterTower(Tower);
			TW_CHECK(D.Phase == ETWPhase::Tower && D.Stage == Tower);
			double Until = 8.0;
			for (double T = 0.0; T < 400.0; T += Frame)
			{
				Step(Frame);
				if (DeathsLeft > 0 && (Until -= Frame) <= 0.0)
				{
					const int32 WaveThen = D.Wave;
					const int32 ScoreThen = D.Score;
					D.PlayerDied();
					TW_CHECK(D.Phase == ETWPhase::Failed);
					D.Tick(Frame, true, Spawns);
					TW_CHECK(Spawns.Num() == 0);
					Clock += Frame;
					Live.Reset();
					D.Retry();
					TW_CHECK(D.Phase == ETWPhase::Tower && D.Stage == Tower && D.Wave == WaveThen && D.Score == ScoreThen && D.Alive == 0);
					--DeathsLeft;
					Until = 12.0;
				}
				if (D.CanThrowLever())
				{
					TW_CHECK(D.Wave == 2);
					TW_NEAR(D.Console01, 1.0, 1e-9);
					D.ThrowLever((Tower + 1) % 3);          // 違う塔のレバーでは進まない
					TW_CHECK(D.Phase == ETWPhase::Tower);
					D.ThrowLever(Tower);
					return D.bTowerSecured[Tower];
				}
				D.ThrowLever(Tower);
			}
			return false;
		}
	};
}

TW_TEST(Mind_Director_FullMission)
{
	for (int32 Difficulty = 0; Difficulty < 3; ++Difficulty)
	{
		FMissionSim M;
		M.D.Init(11, Difficulty);
		M.D.EnterTower(0);
		TW_CHECK(M.D.Phase == ETWPhase::Hub);          // 任務を始めるまでは入れない
		M.D.AddKill(ETWEnemy::Drone, 0);
		M.D.StartMission();
		TW_CHECK(M.D.IsStarted() && M.D.Phase == ETWPhase::Hub && M.D.Score == 0);
		M.D.EnterTower(1);
		TW_CHECK(M.D.Phase == ETWPhase::Hub);          // 順番は飛ばせない
		for (int32 Tower = 0; Tower < 3; ++Tower)
		{
			TW_REQUIRE(M.PlayTower(Tower, 0));
			TW_CHECK(M.D.Phase == (Tower < 2 ? ETWPhase::Travel : ETWPhase::Boss));
			TW_CHECK(M.D.Stage == FMath::Min(Tower + 1, 2));
			M.Step(Frame);
		}
		TW_CHECK(M.D.AttackTokens() == 1);
		M.D.AddKill(ETWEnemy::Lockmaster, 0);
		M.D.BossDefeated();
		TW_CHECK(M.D.Phase == ETWPhase::Victory && M.D.Deaths == 0);
		TW_CHECK(M.D.Kills == M.Spawned + 1);
		TW_CHECKF(M.MaxAlive <= 6, "%d", M.MaxAlive);
		const double T = M.D.Time;
		M.Step(Frame);
		TW_CHECK(M.D.Time == T && T > 60.0);
		printf("    難度 %d: 敵 %d 同時 %d 時間 %.0f 秒 得点 %d 評価 %d\n", Difficulty, M.Spawned, M.MaxAlive, T, M.D.Score, M.D.FinalRank());
		TW_CHECK(Difficulty != 1 || M.Spawned == 100);
	}
}

TW_TEST(Mind_Director_DeathsAndRetries)
{
	FMissionSim M;
	M.D.Init(5, 1);
	M.D.StartMission();
	M.D.PlayerDied();                                  // 塔へ向かう途中で落ちる
	M.D.PlayerDied();
	TW_CHECK(M.D.Deaths == 1);
	M.D.Retry();
	TW_CHECK(M.D.Phase == ETWPhase::Hub && M.D.IsStarted());
	for (int32 Tower = 0; Tower < 3; ++Tower)
	{
		TW_REQUIRE(M.PlayTower(Tower, 2));
		M.D.PlayerDied();
		M.D.Retry();
		TW_CHECK(M.D.Phase == (Tower < 2 ? ETWPhase::Travel : ETWPhase::Boss));
	}
	TW_CHECK(M.D.Deaths == 10);
	M.D.PlayerDied();
	TW_CHECK(!M.D.IsBossDown());
	M.D.BossDefeated();                                // 相討ち
	TW_CHECK(M.D.Phase == ETWPhase::Failed && M.D.IsBossDown() && M.D.Level() == 1);
	M.D.Retry();
	TW_CHECK(M.D.Phase == ETWPhase::Victory);
	M.D.PlayerDied();
	TW_CHECK(M.D.Phase == ETWPhase::Victory && M.D.Deaths == 11);
	TW_CHECK(M.D.FinalRank() <= 3);
}

TW_TEST(Mind_Director_ScoreExamples)
{
	FTWDirector D;
	D.Init(1, 1);
	D.StartMission();
	const auto Points = [&](double Meter, ETWEnemy Kind, uint32 Style)
	{
		D.StyleMeter = Meter;
		return D.AddKill(Kind, Style).Points;
	};
	TW_CHECK(Points(0.0, ETWEnemy::Drone, 0) == 100);
	TW_CHECK(Points(0.0, ETWEnemy::Sentinel, ETWStyle::Weak | ETWStyle::Air) == 225);
	TW_CHECK(Points(1.0, ETWEnemy::Drone, 0) == 120);
	TW_CHECK(Points(2.99, ETWEnemy::Crawler, ETWStyle::Blade) == 225);
	TW_CHECK(Points(3.0, ETWEnemy::Sentinel, ETWStyle::WallRun) == 356);
	TW_CHECK(Points(4.0, ETWEnemy::Crawler, ETWStyle::Hooked | ETWStyle::Thrown | ETWStyle::Fast) == 504);
	TW_CHECK(Points(5.0, ETWEnemy::Crawler, ETWStyle::Air | ETWStyle::Thrown) == 720);
	TW_CHECK(Points(6.0, ETWEnemy::Lockmaster, 0) == 15000);
	TW_CHECK(Points(0.0, ETWEnemy::Drone, 0xFFFF8000u) == 100);       // 知らないビットは数えない

	TArray<FTWSpawnRequest> Spawns;
	D.Init(1, 1);
	D.AddFlow(2.5);
	TW_CHECK(D.Rank() == 2);
	for (int32 I = 0; I < 720; ++I)                    // 3 秒は減らず、その後 0.12/s
	{
		D.Tick(5.0 / 720.0, false, Spawns);
	}
	TW_NEAR(D.StyleMeter, 2.5 - 0.24, 1e-6);
	D.OnDamaged();
	TW_NEAR(D.StyleMeter, 2.5 - 0.24 - 1.2, 1e-6);
	D.OnDamaged();
	TW_CHECK(D.StyleMeter == 0.0);

	// 評価は得点に比例し、時間と死で下がる
	D.Time = 800.0;
	D.Score = 16740;
	TW_CHECK(D.FinalRank() == 1);
	D.Score = 61000;
	TW_CHECK(D.FinalRank() == 5);
	D.Score = 59000;
	TW_CHECK(D.FinalRank() == 4);
	D.Score = 43000;
	TW_CHECK(D.FinalRank() == 4);
	D.Deaths = 1;
	TW_CHECK(D.FinalRank() == 3);
	D.Deaths = 6;
	D.Time = 3000.0;
	TW_CHECK(D.FinalRank() == 0);
}

// ---------------------------------------------------------------- 経路

TW_TEST(Mind_Nav_AStarMatchesDijkstra)
{
	FTWRandom R(4242);
	const double Factor[4] = { 1.0, 1.4, 2.2, 1.1 };
	int32 Found = 0;
	for (int32 Case = 0; Case < 60; ++Case)
	{
		FTWNavGraph G;
		const int32 N = 20 + R.Index(180);
		for (int32 I = 0; I < N; ++I)
		{
			G.AddNode(FVector(R.Range(-5000.0, 5000.0), R.Range(-4000.0, 6000.0), R.Range(0.0, 900.0)), static_cast<ETWNavKind>(R.Index(5)));
		}
		for (int32 I = 0; I < N * 3; ++I)
		{
			G.AddLink(R.Index(N), R.Index(N), static_cast<ETWNavLink>(R.Index(4)), R.Unit() < 0.6);
		}
		G.Build(300.0 + R.Unit() * 1500.0);
		for (int32 Q = 0; Q < 12; ++Q)
		{
			const uint32 Kinds = Q % 3 == 0 ? 31u : R.Next() & 31u;
			const uint32 Links = Q % 4 == 0 ? 15u : R.Next() & 15u;
			const int32 Start = R.Index(N);
			const int32 Goal = R.Index(N);
			// 総当たりの Dijkstra
			TArray<double> Dist;
			TArray<bool> Done;
			Dist.Init(1e300, N);
			Done.Init(false, N);
			Dist[Start] = 0.0;
			for (int32 K = 0; K < N; ++K)
			{
				int32 At = INDEX_NONE;
				for (int32 I = 0; I < N; ++I)
				{
					At = !Done[I] && Dist[I] < 1e299 && (At == INDEX_NONE || Dist[I] < Dist[At]) ? I : At;
				}
				if (At == INDEX_NONE)
				{
					break;
				}
				Done[At] = true;
				for (int32 L = 0; L < G.Nodes[At].To.Num(); ++L)
				{
					const int32 To = G.Nodes[At].To[L];
					const uint8 Via = G.Nodes[At].Via[L];
					if ((Links >> Via & 1u) != 0u && (Kinds >> static_cast<uint32>(G.Nodes[To].Kind) & 1u) != 0u)
					{
						Dist[To] = FMath::Min(Dist[To], Dist[At] + FVector::Dist(G.Nodes[At].Pos, G.Nodes[To].Pos) * Factor[Via]);
					}
				}
			}
			TArray<FTWPathPoint> Path;
			const bool bOk = G.FindPath(Start, Goal, Kinds, Links, Path);
			TW_CHECKF(bOk == (Dist[Goal] < 1e299), "組 %d", Case);
			if (!bOk)
			{
				TW_CHECK(Path.Num() == 0);
				continue;
			}
			++Found;
			TW_REQUIRE(Path.Num() > 0 && Path[0].Node == Start && Path.Last().Node == Goal);
			double Cost = 0.0;
			for (int32 I = 1; I < Path.Num(); ++I)
			{
				const FTWNavNode& From = G.Nodes[Path[I - 1].Node];
				bool bLinked = false;
				for (int32 L = 0; L < From.To.Num(); ++L)
				{
					bLinked |= From.To[L] == Path[I].Node && From.Via[L] == static_cast<uint8>(Path[I].Via);
				}
				TW_CHECK(bLinked && (Links >> static_cast<uint32>(Path[I].Via) & 1u) != 0u && (Kinds >> static_cast<uint32>(G.Nodes[Path[I].Node].Kind) & 1u) != 0u);
				Cost += FVector::Dist(From.Pos, Path[I].Pos) * Factor[static_cast<int32>(Path[I].Via)];
			}
			TW_NEAR(Cost, Dist[Goal], 1e-6);
			const int64 Before = TWShim::HeapAllocs();
			TArray<FTWPathPoint>& Same = Path;
			G.FindPath(Start, Goal, Kinds, Links, Same);
			TW_CHECKF(TWShim::HeapAllocs() == Before, "二度目の探索で確保した");
		}
		for (int32 Q = 0; Q < 20; ++Q)
		{
			const FVector P(R.Range(-9000.0, 9000.0), R.Range(-9000.0, 9000.0), R.Range(-500.0, 1500.0));
			const uint32 Kinds = R.Next() & 31u;
			const double Radius = Q == 0 ? 1e12 : R.Range(0.0, 6000.0);
			int32 Best = INDEX_NONE;
			TArray<int32> Want;
			for (int32 I = 0; I < N; ++I)
			{
				const double D = FVector::Dist(P, G.Nodes[I].Pos);
				if ((Kinds >> static_cast<uint32>(G.Nodes[I].Kind) & 1u) != 0u && D <= Radius)
				{
					Want.Add(I);
					Best = Best == INDEX_NONE || D < FVector::Dist(P, G.Nodes[Best].Pos) ? I : Best;
				}
			}
			TArray<int32> Got;
			G.Within(P, Radius, Kinds, Got);
			TW_CHECK(Got == Want);
			TW_CHECK(G.Nearest(P, Kinds, Radius) == Best);
		}
	}
	TW_CHECKF(Found > 150, "見つかった経路 %d", Found);
}

TW_TEST(Mind_Nav_CityScaleTime)
{
	// 60x60 の街。端から端までと、よくある 40 m の経路
	FTWRandom R(5);
	FTWNavGraph G;
	for (int32 I = 0; I < 3600; ++I)
	{
		G.AddNode(FVector((I % 60) * 300.0 + R.Range(-80.0, 80.0), (I / 60) * 300.0 + R.Range(-80.0, 80.0), R.Unit() < 0.4 ? 700.0 : 0.0), ETWNavKind::Street);
	}
	for (int32 I = 0; I < 3600; ++I)
	{
		const int32 Next[2] = { I % 60 < 59 ? I + 1 : INDEX_NONE, I / 60 < 59 ? I + 60 : INDEX_NONE };
		for (const int32 J : Next)
		{
			if (J != INDEX_NONE)
			{
				const bool bStep = FMath::Abs(G.Nodes[I].Pos.Z - G.Nodes[J].Pos.Z) > 100.0;
				G.AddLink(I, J, bStep ? ETWNavLink::Climb : ETWNavLink::Walk, true);
			}
		}
	}
	G.Build();
	TArray<FTWPathPoint> Path;
	double T0 = TWTest::Seconds();
	TW_CHECK(G.FindPath(0, 3599, 31u, 15u, Path, 10000) && Path.Num() >= 119);
	const double Long = TWTest::Seconds() - T0;
	T0 = TWTest::Seconds();
	for (int32 I = 0; I < 200; ++I)
	{
		TW_CHECK(G.FindPath(60 * 30 + 20 + I % 10, 60 * 38 + 28, 31u, 15u, Path));
	}
	printf("    端から端 %.2f ms, 40 m %.3f ms\n", Long * 1000.0, (TWTest::Seconds() - T0) * 5.0);
}

TW_TEST(Mind_Nav_Edges)
{
	FTWNavGraph G;
	TArray<FTWPathPoint> Path;
	TArray<int32> Near;
	G.Build();
	TW_CHECK(G.Nearest(FVector::ZeroVector, 31u, 1e9) == INDEX_NONE && !G.FindPath(0, 0, 31u, 15u, Path));
	const int32 A = G.AddNode(FVector(0.0, 0.0, 0.0), ETWNavKind::Street);
	const int32 B = G.AddNode(FVector(1000.0, 0.0, 0.0), ETWNavKind::Roof);
	const int32 C = G.AddNode(FVector(500.0, 0.0, 400.0), ETWNavKind::Roof);
	G.AddLink(A, B, ETWNavLink::Climb, true);
	G.AddLink(A, C, ETWNavLink::Jump, true);
	G.AddLink(C, B, ETWNavLink::Drop, false);
	G.AddLink(A, B, ETWNavLink::Climb, true);              // 重複
	G.AddLink(A, 7, ETWNavLink::Walk, true);
	G.AddLink(A, A, ETWNavLink::Walk, true);
	TW_CHECK(G.Nodes[A].To.Num() == 2);
	TW_CHECK(G.Nearest(FVector(900.0, 0.0, 0.0), 31u, 500.0) == B);     // Build 前でも引ける
	G.Build();
	TW_CHECK(G.Nearest(FVector(900.0, 0.0, 0.0), 1u << static_cast<uint32>(ETWNavKind::Street), 500.0) == INDEX_NONE);
	TW_CHECK(G.FindPath(A, B, 31u, 15u, Path) && Path.Num() == 3 && Path[1].Node == C && Path[1].Via == ETWNavLink::Jump && Path[2].Via == ETWNavLink::Drop);
	TW_CHECK(G.FindPath(A, B, 31u, 1u << static_cast<uint32>(ETWNavLink::Climb), Path) && Path.Num() == 2);
	TW_CHECK(!G.FindPath(A, B, 31u, 1u, Path) && Path.Num() == 0);
	TW_CHECK(G.FindPath(B, B, 0u, 0u, Path) && Path.Num() == 1);
	TW_CHECK(!G.FindPath(A, B, 31u, 15u, Path, 1));
	G.Within(FVector::ZeroVector, 700.0, 31u, Near);
	TW_CHECK(Near.Num() == 2 && Near[0] == A && Near[1] == C);
}

// ---------------------------------------------------------------- 脚

TW_TEST(Mind_Limbs_Knee)
{
	FTWRandom R(8);
	for (int32 I = 0; I < 4000; ++I)
	{
		const double U = R.Range(10.0, 300.0);
		const double L = R.Range(10.0, 300.0);
		const FVector Hip(R.Range(-500.0, 500.0), R.Range(-500.0, 500.0), R.Range(0.0, 500.0));
		const FVector Dir = FVector(R.Range(-1.0, 1.0), R.Range(-1.0, 1.0), R.Range(-1.0, 1.0)).GetSafeNormal(1e-8, FVector::DownVector);
		const double Dist = R.Range(0.0, (U + L) * 1.4);
		const FVector Foot = Hip + Dir * Dist;
		const FVector Pole = FVector(R.Range(-1.0, 1.0), R.Range(-1.0, 1.0), R.Range(-1.0, 1.0));
		FVector Out;
		const FVector Knee = TWSolveKnee(Hip, Foot, U, L, Pole, Out);
		TW_NEAR(FVector::Dist(Hip, Knee), U, 1e-6);
		TW_NEAR(FVector::Dist(Out, Knee), L, 1e-6);
		TW_CHECK(FVector::DotProduct(Knee - Hip, TWPlanar(Pole, Dir, FVector::ZeroVector)) >= -1e-6);
		if (Dist < (U + L) * 0.998 && Dist > FMath::Abs(U - L) * 1.002 + (U + L) * 0.001)
		{
			TW_CHECK(Out == Foot);
		}
		if (Dist > U + L)
		{
			TW_NEAR(FVector::Dist(Hip, Out), (U + L) * 0.999, 1e-6);
			TW_NEAR((Out - Hip).GetSafeNormal(), Dir, 1e-9);
		}
	}
	FVector Out;
	TW_CHECK(!TWSolveKnee(FVector::ZeroVector, FVector::ZeroVector, 50.0, 50.0, FVector::ZeroVector, Out).ContainsNaN() && !Out.ContainsNaN());
}

TW_TEST(Mind_Limbs_LookRotation)
{
	FTWRandom R(18);
	for (int32 I = 0; I < 4000; ++I)
	{
		const FVector Dir = FVector(R.Range(-1.0, 1.0), R.Range(-1.0, 1.0), R.Range(-1.0, 1.0)).GetSafeNormal(1e-8, FVector::DownVector);
		const FVector Up = I % 9 == 0 ? Dir * (I % 2 == 0 ? 1.0 : -1.0) : FVector(R.Range(-1.0, 1.0), R.Range(-1.0, 1.0), R.Range(-1.0, 1.0));
		const FQuat Q = TWLookRotation(Dir * R.Range(0.1, 500.0), Up);
		TW_CHECK(Q.IsNormalized());
		TW_NEAR(Q.GetAxisX(), Dir, 1e-6);
		TW_CHECK(FVector::DotProduct(Q.GetAxisZ(), Up) >= -1e-6);
		TW_CHECK(FMath::Abs(FVector::DotProduct(Q.GetAxisY(), Up)) < 1e-6 * FMath::Max(Up.Size(), 1.0) || I % 9 == 0);
	}
	TW_NEAR(TWLookRotation(FVector::ForwardVector, FVector::UpVector), FQuat::Identity, 1e-9);
	TW_NEAR(TWLookRotation(FVector::RightVector, FVector::UpVector), FRotator(0.0, 90.0, 0.0).Quaternion(), 1e-9);
	TW_CHECK(!TWLookRotation(FVector::ZeroVector, FVector::ZeroVector).ContainsNaN());
}

namespace
{
	FTWGait MakeGait(int32 Legs)
	{
		FTWGait G;
		for (int32 I = 0; I < Legs; ++I)
		{
			FTWFoot F;
			const int32 Row = I / 2;
			const double Side = I % 2 == 0 ? -1.0 : 1.0;
			const double Along = Legs <= 2 ? 0.0 : 90.0 - 180.0 * Row / (Legs / 2 - 1);
			F.Home = FVector(Along, Side * (Legs <= 2 ? 25.0 : 60.0), -70.0);
			F.Group = (Row + I) % 2;
			G.Feet.Add(F);
		}
		return G;
	}
}

TW_TEST(Mind_Limbs_GaitOnStairs)
{
	FTestWorld W;
	W.AddGround(0.0);
	for (int32 I = 0; I < 14; ++I)                          // 蹴上げ 18、踏面 32
	{
		W.AddBoxMinMax(FVector(600.0 + I * 32.0, -400.0, -10.0), FVector(3000.0 - I * 32.0, 400.0, 18.0 * (I + 1)));
	}
	for (const int32 Legs : { 2, 4, 6 })
	{
		for (const double Speed : { 120.0, 420.0, 900.0 })
		{
			FTWGait G = MakeGait(Legs);
			FVector Body(0.0, 0.0, 70.0);
			G.Reset(Body, FQuat::Identity);
			TArray<FTWFoot> Old = G.Feet;
			int32 Steps = 0;
			int32 Early = 0;
			double WorstLag = 0.0;
			double WorstZ = 0.0;
			double Tilt = 0.0;
			double Jump = 0.0;
			FQuat Rot = FQuat::Identity;
			int64 Allocs = 0;
			for (double T = 0.0; Body.X < 3600.0; T += Frame)
			{
				const FVector V(Speed, 0.0, 0.0);
				Body += V * Frame;
				Allocs = T < 0.5 ? TWShim::HeapAllocs() : Allocs;
				G.Tick(Frame, Body, Rot, V, 120.0, W);
				double Z = 0.0;
				FVector Up;
				G.BodyPose(Rot, Z, Up);
				Tilt = FMath::Max(Tilt, FMath::RadiansToDegrees(FMath::Acos(Up.Z)));
				for (int32 I = 0; I < Legs; ++I)
				{
					const FTWFoot& F = G.Feet[I];
					if (T > 0.0 && Old[I].bPlanted && F.bPlanted)
					{
						TW_CHECKF(F.Pos == Old[I].Pos, "接地した足 %d が滑った", I);
					}
					if (F.bPlanted)
					{
						FTWHit H;
						TW_CHECK(W.LineTrace(F.Pos + FVector(0.0, 0.0, 5.0), F.Pos - FVector(0.0, 0.0, 5.0), H));
						TW_NEAR(H.Point.Z, F.Pos.Z, 1e-3);
					}
					TW_CHECK(((G.Planted >> I) & 1) == (!Old[I].bPlanted && F.bPlanted ? 1 : 0) || T == 0.0);
					Steps += (G.Planted >> I) & 1;
					if (T > 0.0 && Old[I].bPlanted && !F.bPlanted)
					{
						for (int32 J = 0; J < Legs; ++J)
						{
							Early += Old[J].Group != F.Group && !Old[J].bPlanted && Old[J].T > 0.0 ? 1 : 0;
						}
					}
					const FVector Off = Rot.UnrotateVector(F.Pos - Body) - F.Home;
					WorstLag = FMath::Max(WorstLag, Off.Size2D());
					WorstZ = FMath::Max(WorstZ, FMath::Abs(Off.Z));
					Jump = FMath::Max(Jump, FVector::Dist(F.Pos, Old[I].Pos));
				}
				Old = G.Feet;
				// 本番と同じく、胴体は足に合わせて上下し、多脚は傾く
				Body.Z += (Z - Body.Z) * TWExpAlpha(12.0, Frame);
				if (Legs > 2)
				{
					const FVector To = Rot.GetAxisZ() + (Up - Rot.GetAxisZ()) * TWExpAlpha(10.0, Frame);
					Rot = TWLookRotation(FVector::ForwardVector - To * To.X, To);
				}
			}
			printf("    %d 脚 %.0f cm/s: 歩数 %d 遅れ %.0f 上下 %.0f 傾き %.0f 順番外 %d 跳び %.0f\n", Legs, Speed, Steps, WorstLag, WorstZ, Tilt, Early, Jump);
			TW_CHECKF(WorstLag <= 121.0 + 1e-6, "%.1f", WorstLag);
			TW_CHECKF(Steps >= Legs * 18, "%d", Steps);
			TW_CHECKF(Speed > 200.0 || Jump < 25.0, "%.1f", Jump);
			TW_CHECKF(Early == 0, "%d", Early);
			TW_CHECK(Tilt < 50.0);
			// Old への代入は同じ大きさなので確保しない
			TW_CHECKF(TWShim::HeapAllocs() == Allocs, "歩行中に確保した");
			// 止まれば足が揃い、そのまま動かない
			for (int32 K = 0; K < 200; ++K)
			{
				G.Tick(Frame, Body, FQuat::Identity, FVector::ZeroVector, 120.0, W);
			}
			for (const FTWFoot& F : G.Feet)
			{
				TW_CHECK(F.bPlanted && (F.Pos - (Body + F.Home)).Size2D() <= 55.0 * 0.5 + 0.1);
			}
		}
	}
}
