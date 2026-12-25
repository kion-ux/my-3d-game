// 敵の判断・任務進行・歩容の乱数試験: 異常な入力でも NaN・禁じた遷移・進行不能を出さない
// TW_NEEDS: Brain Director Nav Limbs
#include "Core/TWBrain.h"
#include "Core/TWDirector.h"
#include "Core/TWLimbs.h"
#include "Core/TWNav.h"
#include "test_framework.h"
#include "world.h"

namespace
{
	bool Allowed(ETWEnemy Kind, ETWBrain A, ETWBrain B)
	{
		using E = ETWBrain;
		if (A == B)
		{
			return true;
		}
		const bool bBoss = Kind == ETWEnemy::Lockmaster;
		const bool bCrawler = Kind == ETWEnemy::Crawler;
		const bool bDrone = Kind == ETWEnemy::Drone;
		switch (A)
		{
		case E::Dormant: return B == E::Alert;
		case E::Patrol: return B == E::Alert;
		case E::Alert: return B == E::Patrol || (bBoss ? B == E::Aim : B == E::Advance) || (!bCrawler && B == E::Strafe);
		case E::Advance: return !bBoss && (B == E::Strafe || B == E::Patrol || (bCrawler ? B == E::Lunge : B == E::Aim));
		case E::Strafe: return !bBoss && (B == E::Advance || (!bCrawler && B == E::Aim) || ((bCrawler || bDrone) && B == E::Lunge));
		case E::Aim: return !bCrawler && (B == E::Burst || (!bBoss && B == E::Strafe));
		case E::Burst: return !bCrawler && B == E::Recover;
		case E::Lunge: return (bCrawler || bDrone) && (B == E::Recover || B == E::Advance);
		case E::Recover: return bBoss ? B == E::Aim : B == E::Advance || (!bCrawler && B == E::Strafe);
		case E::Stagger: return bBoss ? B == E::Aim || B == E::Patrol : B == E::Advance || B == E::Patrol || (!bCrawler && B == E::Strafe);
		case E::Dead: return false;
		}
		return false;
	}

	double Wild(FTWRandom& R)
	{
		switch (R.Index(7))
		{
		case 0: return NAN;
		case 1: return INFINITY;
		case 2: return -1e300;
		case 3: return 0.0;
		default: return R.Range(-1e5, 1e5);
		}
	}

	FVector RandomVec(FTWRandom& R, double Size)
	{
		return FVector(R.Range(-Size, Size), R.Range(-Size, Size), R.Range(-Size, Size));
	}
}

TW_TEST(MindFuzz_Brain)
{
	FTWRandom R(20251);
	int32 Fired = 0;
	int32 Lunged = 0;
	for (int32 Case = 0; Case < 400; ++Case)
	{
		FTWBrainConfig C;
		C.Kind = static_cast<ETWEnemy>(Case % 4);
		const bool bWild = Case % 3 == 0;
		if (Case % 10 == 9)
		{
			C.Sight = Wild(R);
			C.AlertTime = Wild(R);
			C.KeepNear = Wild(R);
			C.KeepFar = Wild(R);
			C.AimTime = Wild(R);
			C.BurstCount = R.Index(5) - 1;
			C.BurstGap = Wild(R);
			C.Cooldown = Wild(R);
			C.LungeRange = Wild(R);
			C.LungeTime = Wild(R);
			C.BoltSpeed = Wild(R);
			C.AimError = Wild(R);
			C.HoverHeight = Wild(R);
		}
		FTWBrain B;
		B.Init(C, R.Next());
		FTWSense S;
		S.Self = RandomVec(R, 3000.0);
		S.Target = Case % 8 < 4 ? S.Self + RandomVec(R, 500.0) : RandomVec(R, 3000.0);
		FTWIntent I;
		int32 BurstShots = 0;
		int32 LungesHere = 0;
		for (int32 K = 0; K < 1500; ++K)
		{
			const double Dt = R.Unit() < 0.02 ? (bWild ? Wild(R) : 0.5) : R.Range(0.0, 0.03);
			S.TargetVelocity = R.Unit() < 0.02 ? RandomVec(R, R.Unit() < 0.3 ? 9000.0 : 1500.0) : S.TargetVelocity;
			// 飛びかかる種類には、ときどき追いつかせる
			S.Target += S.TargetVelocity * (Case % 2 == 0 && K % 400 < 200 ? 0.001 : 0.01);
			S.Target = S.Target.GetClampedToMaxSize(5000.0);
			S.bTargetVisible = R.Unit() < 0.01 ? !S.bTargetVisible : S.bTargetVisible;
			S.bTargetAirborne = R.Unit() < 0.3;
			S.bToken = I.bWantToken ? R.Unit() < 0.98 : R.Unit() < 0.2;
			S.bPathDone = R.Unit() < 0.3;
			S.Self += I.bMove ? (I.MoveTo - S.Self).GetSafeNormal() * 10.0 : FVector::ZeroVector;
			FTWSense Given = S;
			if (bWild && R.Unit() < 0.05)
			{
				Given.Self.X = Wild(R);
				Given.Target.Z = Wild(R);
				Given.TargetVelocity.Y = Wild(R);
				Given.Forward = FVector(Wild(R), Wild(R), Wild(R));
			}
			else if (R.Unit() < 0.01)
			{
				Given.Self = Given.Target;                   // 重なった位置
				Given.Forward = FVector::ZeroVector;
			}
			switch (R.Index(700))
			{
			case 0: B.Stagger(bWild ? Wild(R) : R.Range(0.0, 2.0)); break;
			case 1: B.Hear(bWild ? FVector(Wild(R)) : RandomVec(R, 4000.0)); break;
			case 2: B.Wake(); break;
			case 3:
				if (K > 1000)
				{
					B.Kill();
				}
				break;
			default: break;
			}
			const ETWBrain Was = B.State;
			B.Tick(Dt, Given, I);
			TW_CHECKF(Allowed(C.Kind, Was, B.State), "種 %d: %d -> %d", static_cast<int>(C.Kind), static_cast<int>(Was), static_cast<int>(B.State));
			TW_REQUIRE(!I.MoveTo.ContainsNaN() && !I.LookAt.ContainsNaN() && !I.FireDir.ContainsNaN() && !I.LungeVelocity.ContainsNaN() && FMath::IsFinite(I.Charge01));
			TW_CHECK(I.Charge01 >= 0.0 && I.Charge01 <= 1.0);
			TW_CHECK(FMath::Abs(I.FireDir.Size() - 1.0) < 1e-6);
			if (I.bFire)
			{
				TW_CHECK(Was == ETWBrain::Burst && B.State == ETWBrain::Burst);
				++BurstShots;
				++Fired;
			}
			if (I.bLunge)
			{
				TW_CHECK(Was == ETWBrain::Lunge && B.State == ETWBrain::Lunge);
				++LungesHere;
				++Lunged;
			}
			if (Was == ETWBrain::Stagger || Was == ETWBrain::Dormant || Was == ETWBrain::Dead)
			{
				TW_CHECK(!I.bFire && !I.bLunge && !I.bCharge && !I.bMove);
			}
			if (B.State == ETWBrain::Recover && Was == ETWBrain::Burst)
			{
				TW_CHECKF(BurstShots == B.Cfg.BurstCount, "%d != %d", BurstShots, B.Cfg.BurstCount);
			}
			if (B.State == ETWBrain::Recover && Was == ETWBrain::Lunge)
			{
				TW_CHECKF(LungesHere == 1, "%d", LungesHere);
			}
			BurstShots = B.State == ETWBrain::Burst ? BurstShots : 0;
			LungesHere = B.State == ETWBrain::Lunge ? LungesHere : 0;
		}
	}
	TW_CHECKF(Fired > 500 && Lunged > 100, "発射 %d 飛びかかり %d", Fired, Lunged);
}

TW_TEST(MindFuzz_DirectorAlwaysCompletable)
{
	FTWRandom R(909);
	for (int32 Case = 0; Case < 300; ++Case)
	{
		FTWDirector D;
		D.Init(R.Next(), R.Index(5) - 1);
		TArray<FTWSpawnRequest> Spawns;
		int32 Live = 0;
		double Since = 10.0;
		const auto Watch = [&]()
		{
			TW_CHECK(D.StyleMeter >= 0.0 && D.StyleMeter <= 5.0 && D.Alive >= 0 && D.Alive <= 6 && D.Stage >= 0 && D.Stage <= 2 && D.Wave >= 0 && D.Wave <= 2);
			TW_CHECK(D.Rank() >= 0 && D.Rank() <= 4 && D.FinalRank() >= 0 && D.FinalRank() <= 4 && D.Console01 >= 0.0 && D.Console01 <= 1.0 && D.Score >= 0);
		};
		const auto Step = [&](double Dt, bool bZone)
		{
			const ETWPhase Was = D.Phase;
			D.Tick(Dt, bZone, Spawns);
			TW_CHECK(D.Phase == Was);                         // 時間だけでは段階は変わらない
			Since += FMath::IsFinite(Dt) && Dt > 0.0 ? Dt : 0.0;
			TW_CHECK(Spawns.Num() <= 1 && (Spawns.Num() == 0 || (Since >= 0.35 - 1e-9 && bZone && Was == ETWPhase::Tower)));
			if (Spawns.Num() > 0)
			{
				Since = 0.0;
				++Live;
			}
			Watch();
		};
		for (int32 K = 0; K < 1500; ++K)
		{
			const ETWPhase Was = D.Phase;
			switch (R.Index(24))
			{
			case 0: D.StartMission(); break;
			case 1: D.EnterTower(R.Index(6) - 1); break;
			case 2: D.ThrowLever(R.Index(6) - 1); break;
			case 3: D.BossDefeated(); break;
			case 4:
				if (R.Unit() < 0.3)
				{
					D.PlayerDied();
				}
				break;
			case 5:
				D.Retry();
				Live = Was == ETWPhase::Failed ? 0 : Live;
				break;
			case 6: D.AddFlow(Wild(R)); break;
			case 7: D.OnDamaged(); break;
			case 8:
			case 9:
			case 10:
				if (Live > 0)
				{
					--Live;
					D.AddKill(static_cast<ETWEnemy>(R.Index(3)), R.Next());
				}
				break;
			case 11: D.AddKill(ETWEnemy::Lockmaster, 0); break;
			default: Step(R.Unit() < 0.03 ? Wild(R) * 1e-4 : R.Range(0.0, 0.4), R.Unit() < 0.8); break;
			}
			Watch();
			const ETWPhase P = D.Phase;
			TW_CHECK(P == Was || P == ETWPhase::Failed || Was == ETWPhase::Failed || (P == ETWPhase::Tower && (Was == ETWPhase::Hub || Was == ETWPhase::Travel))
				|| (Was == ETWPhase::Tower && (P == ETWPhase::Travel || P == ETWPhase::Boss)) || (Was == ETWPhase::Boss && P == ETWPhase::Victory));
		}
		// どんな途中からでも、普通に遊べば勝てる
		for (int32 K = 0; K < 20000 && D.Phase != ETWPhase::Victory; ++K)
		{
			switch (D.Phase)
			{
			case ETWPhase::Hub:
				D.StartMission();
				D.EnterTower(D.Stage);
				break;
			case ETWPhase::Travel: D.EnterTower(D.Stage); break;
			case ETWPhase::Boss: D.BossDefeated(); break;
			case ETWPhase::Failed:
				D.Retry();
				Live = 0;
				break;
			default:
				if (Live > 0)
				{
					--Live;
					D.AddKill(ETWEnemy::Drone, 0);
				}
				D.ThrowLever(D.Stage);
				break;
			}
			if (D.Phase != ETWPhase::Victory)
			{
				Step(0.05, true);
			}
		}
		TW_CHECK(D.Phase == ETWPhase::Victory && D.bTowerSecured[0] && D.bTowerSecured[1] && D.bTowerSecured[2]);
	}
}

TW_TEST(MindFuzz_GaitBounded)
{
	FTWRandom R(31);
	for (int32 Case = 0; Case < 60; ++Case)
	{
		FTestWorld W;
		if (Case % 5 != 4)
		{
			W.AddGround(0.0);
		}
		for (int32 I = 0; I < 25; ++I)
		{
			const FVector P(R.Range(-1200.0, 1200.0), R.Range(-1200.0, 1200.0), R.Range(-20.0, 90.0));
			W.AddBox(P, FVector(R.Range(20.0, 250.0), R.Range(20.0, 250.0), R.Range(5.0, 60.0)), FRotator(R.Range(-20.0, 20.0), R.Range(0.0, 360.0), R.Range(-20.0, 20.0)).Quaternion());
		}
		FTWGait G;
		const int32 Legs = 2 + 2 * R.Index(4);
		G.Groups = 1 + R.Index(3);
		for (int32 I = 0; I < Legs; ++I)
		{
			FTWFoot F;
			F.Home = FVector(R.Range(-120.0, 120.0), R.Range(-120.0, 120.0), R.Range(-90.0, 0.0));
			F.Group = I % G.Groups;
			G.Feet.Add(F);
		}
		FVector Body(0.0, 0.0, 120.0);
		FVector V = FVector::ZeroVector;
		FRotator Turn = FRotator::ZeroRotator;
		if (Case % 2 == 0)
		{
			G.Reset(Body, FQuat::Identity);
		}
		const double Drop = 160.0;
		for (int32 K = 0; K < 1200; ++K)
		{
			const double Dt = R.Unit() < 0.02 ? 0.2 : R.Range(0.004, 0.03);
			V = R.Unit() < 0.02 ? RandomVec(R, R.Unit() < 0.2 ? 2500.0 : 700.0) : V;
			V.Z = Body.Z > 260.0 ? -300.0 : (Body.Z < 60.0 ? 300.0 : V.Z);
			Body += V * Dt;
			Body.X = FMath::Clamp(Body.X, -1500.0, 1500.0);
			Body.Y = FMath::Clamp(Body.Y, -1500.0, 1500.0);
			Body = R.Unit() < 0.004 ? FVector(R.Range(-1200.0, 1200.0), R.Range(-1200.0, 1200.0), 150.0) : Body;
			Turn += FRotator(R.Range(-1.0, 1.0), R.Range(-6.0, 6.0), R.Range(-1.0, 1.0));
			Turn.Pitch = FMath::Clamp(Turn.Pitch, -40.0, 40.0);
			Turn.Roll = FMath::Clamp(Turn.Roll, -40.0, 40.0);
			const FQuat Q = Turn.Quaternion();
			if (R.Unit() < 0.01)
			{
				G.Tick(Wild(R) * 0.0 + NAN, Body, Q, V, Drop, W);
				G.Tick(0.01, FVector(NAN, 0.0, 0.0), Q, V, Drop, W);
			}
			G.Tick(Dt, Body, Q, R.Unit() < 0.01 ? FVector(NAN) : V, Drop, W);
			for (const FTWFoot& F : G.Feet)
			{
				const FVector Off = F.Pos - (Body + Q.RotateVector(F.Home));
				const double Rise = FVector::DotProduct(Off, Q.GetAxisZ());
				TW_REQUIRE(!F.Pos.ContainsNaN() && !F.Normal.ContainsNaN() && F.Normal.IsNormalized());
				TW_CHECKF((Off - Q.GetAxisZ() * Rise).Size() <= 121.0 + 1e-6, "横 %.1f", (Off - Q.GetAxisZ() * Rise).Size());
				TW_CHECKF(Rise <= 120.0 && Rise >= -Drop - 24.0 - 1e-6, "縦 %.1f", Rise);
				TW_CHECK(F.T >= 0.0 && F.T <= 1.0 && F.bPlanted == (F.T >= 1.0));
			}
			double Z = 0.0;
			FVector Up;
			G.BodyPose(Q, Z, Up);
			TW_CHECK(FMath::IsFinite(Z) && Up.IsNormalized() && FVector::DotProduct(Up, Q.GetAxisZ()) > 0.3);
		}
	}
	FTWGait None;
	double Z = 0.0;
	FVector Up;
	FTestWorld Empty;
	None.Tick(0.01, FVector::ZeroVector, FQuat::Identity, FVector::ZeroVector, 50.0, Empty);
	None.BodyPose(FQuat::Identity, Z, Up);
	TW_NEAR(Up, FVector::UpVector, 1e-9);
}
