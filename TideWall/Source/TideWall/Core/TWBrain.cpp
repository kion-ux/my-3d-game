// 敵の判断: 状態遷移、偏差射撃、飛びかかりの計算
#include "Core/TWBrain.h"

namespace TWBrainPrivate
{
	constexpr double LostLimit = 4.0;
	constexpr double MaxCoord = 1.0e7;
	constexpr double LungeLeadMax = 210.0;     // 飛びかかりの先読みの上限。速く動けば必ず外れる

	static double SafeNumber(double V, double Fallback, double Lo, double Hi)
	{
		return FMath::IsFinite(V) ? FMath::Clamp(V, Lo, Hi) : Fallback;
	}

	static bool IsSane(const FVector& V)
	{
		return !V.ContainsNaN() && V.GetAbsMax() <= MaxCoord;
	}

	static double WindUp(ETWEnemy Kind)
	{
		return Kind == ETWEnemy::Drone ? 0.40 : 0.24;
	}
}

FVector TWBallisticVelocity(const FVector& From, const FVector& To, double Time, double G)
{
	const double T = FMath::IsFinite(Time) ? FMath::Max(Time, 0.01) : 0.01;
	return (To - From) / T + FVector(0.0, 0.0, 0.5 * G * T);
}

void FTWBrain::Init(const FTWBrainConfig& InCfg, uint32 Seed)
{
	using namespace TWBrainPrivate;
	const FTWBrainConfig D;
	Cfg = InCfg;
	Cfg.Sight = SafeNumber(Cfg.Sight, D.Sight, 0.0, 1.0e6);
	Cfg.AlertTime = SafeNumber(Cfg.AlertTime, D.AlertTime, 0.0, 60.0);
	Cfg.KeepNear = SafeNumber(Cfg.KeepNear, D.KeepNear, 0.0, 1.0e5);
	Cfg.KeepFar = SafeNumber(Cfg.KeepFar, D.KeepFar, Cfg.KeepNear, 1.0e5);
	Cfg.KeepFar = FMath::Max(Cfg.KeepFar, Cfg.KeepNear);
	Cfg.AimTime = SafeNumber(Cfg.AimTime, D.AimTime, 0.0, 60.0);
	Cfg.BurstCount = FMath::Clamp(Cfg.BurstCount, 1, 100);
	Cfg.BurstGap = SafeNumber(Cfg.BurstGap, D.BurstGap, 0.0, 10.0);
	Cfg.Cooldown = SafeNumber(Cfg.Cooldown, D.Cooldown, 0.0, 60.0);
	Cfg.LungeRange = SafeNumber(Cfg.LungeRange, D.LungeRange, 0.0, 1.0e4);
	Cfg.LungeTime = SafeNumber(Cfg.LungeTime, D.LungeTime, 0.1, 5.0);
	Cfg.BoltSpeed = SafeNumber(Cfg.BoltSpeed, D.BoltSpeed, 100.0, 1.0e5);
	Cfg.AimError = SafeNumber(Cfg.AimError, D.AimError, 0.0, 45.0);
	Cfg.Speed = SafeNumber(Cfg.Speed, D.Speed, 0.0, 1.0e4);
	Cfg.HoverHeight = SafeNumber(Cfg.HoverHeight, D.HoverHeight, -1.0e4, 1.0e4);

	Rng = FTWRandom(Seed);
	State = ETWBrain::Dormant;
	StateTime = 0.0;
	Seen = FVector::ZeroVector;
	bKnows = false;
	LostTime = 0.0;
	BurstLeft = 0;
	BurstT = 0.0;
	Cool = 0.0;
	StaggerTime = 0.0;
	OrbitSign = Rng.Unit() < 0.5 ? -1.0 : 1.0;
	OrbitT = Rng.Range(2.0, 4.5);
	Goal = FVector::ZeroVector;
	GoalT = 0.0;
	GoalAge = 0.0;
	bArrived = false;
	bWakePending = false;
	bLunged = false;
	LungeT = 0.0;
	RecoverTime = 0.0;
	Home = FVector::ZeroVector;
	LastSelf = FVector::ZeroVector;
	bHasSelf = false;
}

void FTWBrain::Enter(ETWBrain S)
{
	State = S;
	StateTime = 0.0;
	GoalT = 0.0;
	bArrived = false;
	switch (S)
	{
	case ETWBrain::Burst:
		BurstLeft = Cfg.BurstCount;
		BurstT = 0.0;
		break;
	case ETWBrain::Lunge:
		bLunged = false;
		LungeT = 0.0;
		break;
	default:
		break;
	}
}

void FTWBrain::Wake()
{
	if (State == ETWBrain::Dormant)
	{
		bWakePending = true;
		Enter(ETWBrain::Alert);
	}
}

void FTWBrain::Stagger(double Seconds)
{
	if (State == ETWBrain::Dead || !FMath::IsFinite(Seconds) || Seconds <= 0.0)
	{
		return;
	}
	// 重ねて受けたときは、残りの長い方にする
	const double Left = State == ETWBrain::Stagger ? StaggerTime - StateTime : 0.0;
	if (State == ETWBrain::Dormant || State == ETWBrain::Patrol)
	{
		bWakePending = true;                   // 撃たれれば相手の居場所が分かる
	}
	StaggerTime = FMath::Max(Left, FMath::Min(Seconds, 30.0));
	Enter(ETWBrain::Stagger);
}

void FTWBrain::Kill()
{
	if (State != ETWBrain::Dead)
	{
		Enter(ETWBrain::Dead);
	}
}

void FTWBrain::Hear(const FVector& Where)
{
	if (State == ETWBrain::Dead || !TWBrainPrivate::IsSane(Where))
	{
		return;
	}
	// 見えている間は目の方を信じる
	if (bKnows && LostTime < 0.5 && State != ETWBrain::Patrol)
	{
		return;
	}
	Seen = Where;
	bKnows = true;
	bWakePending = false;
	if (State == ETWBrain::Dormant || State == ETWBrain::Patrol)
	{
		LostTime = 0.0;
		Enter(ETWBrain::Alert);
	}
	else if (State == ETWBrain::Advance)
	{
		LostTime = 0.0;
		StateTime = 0.0;
		GoalT = 0.0;                           // 新しい場所へ向かい直す
		bArrived = false;
	}
}

FVector FTWBrain::LeadAim(const FTWSense& S)
{
	const bool bLive = S.bTargetVisible;
	const FVector D = (bLive ? S.Target : Seen) - S.Self;
	const FVector V = bLive ? S.TargetVelocity : FVector::ZeroVector;
	const double Dist = D.Size();
	if (Dist < 1.0)
	{
		return S.Forward;
	}
	// |D + V t| = BoltSpeed * t の正の解
	const double A = V.SizeSquared() - FMath::Square(Cfg.BoltSpeed);
	const double B = FVector::DotProduct(D, V);
	double T = Dist / Cfg.BoltSpeed;
	if (A < -1.0)
	{
		T = (-B - FMath::Sqrt(FMath::Max(B * B - A * Dist * Dist, 0.0))) / A;
	}
	const FVector Aim = (D + V * FMath::Clamp(T, 0.0, 2.5)).GetSafeNormal(UE_SMALL_NUMBER, D / Dist);

	// 横切る角速度と速さで狂う。まっすぐ突っ込んでくる相手にも甘くする
	const double Cross = (V - D * (B / (Dist * Dist))).Size();
	const double Angular = FMath::RadiansToDegrees(Cross / FMath::Max(Dist, 200.0));
	const double Over = FMath::Max(V.Size() - 600.0, 0.0);
	const double Error = FMath::Min(Cfg.AimError * (1.0 + Angular / 22.0 + Over / 800.0), 25.0);

	const double Radius = FMath::Tan(FMath::DegreesToRadians(Error)) * FMath::Sqrt(Rng.Unit());
	const double Angle = Rng.Range(0.0, 2.0 * UE_DOUBLE_PI);
	const FVector Side = TWPlanar(FVector::UpVector, Aim, TWPlanar(FVector::ForwardVector, Aim, FVector::RightVector));
	const FVector Other = FVector::CrossProduct(Aim, Side);
	return (Aim + Side * (Radius * FMath::Cos(Angle)) + Other * (Radius * FMath::Sin(Angle))).GetSafeNormal(UE_SMALL_NUMBER, Aim);
}

FVector FTWBrain::PickGoal(const FTWSense& S)
{
	const bool bFly = Cfg.Kind == ETWEnemy::Drone;
	const FVector Lift(0.0, 0.0, bFly ? Cfg.HoverHeight : 0.0);
	if (State == ETWBrain::Patrol)
	{
		const double Angle = Rng.Range(0.0, 2.0 * UE_DOUBLE_PI);
		const double R = Rng.Range(400.0, 1500.0);
		// 一度も相手を知らない飛行型は、出現した高さのまま回る
		return (bKnows ? Seen + Lift : Home) + FVector(FMath::Cos(Angle) * R, FMath::Sin(Angle) * R, 0.0);
	}

	const FVector Out = TWHorizontal(S.Self - Seen).GetSafeNormal(UE_SMALL_NUMBER, TWHorizontal(-S.Forward).GetSafeNormal(UE_SMALL_NUMBER, FVector::ForwardVector));
	const double Now = TWHorizontal(S.Self - Seen).Size();
	double Turn = 0.0;
	double R = 0.0;
	if (bFly)
	{
		if (OrbitT <= 0.0)
		{
			OrbitT = Rng.Range(2.2, 4.8);
			OrbitSign = Rng.Unit() < 0.65 ? -OrbitSign : OrbitSign;
		}
		Turn = 38.0;
		R = FMath::Lerp(Cfg.KeepNear, Cfg.KeepFar, 0.35);
	}
	else if (Cfg.Kind == ETWEnemy::Crawler)
	{
		Turn = 35.0;
		R = Cfg.LungeRange * 0.8;
	}
	else
	{
		OrbitSign = Rng.Unit() < 0.35 ? -OrbitSign : OrbitSign;
		Turn = Rng.Range(18.0, 42.0);
		R = FMath::Clamp(Now + Rng.Range(-350.0, 350.0), Cfg.KeepNear, FMath::Max(Cfg.KeepNear, Cfg.KeepFar * 0.9));
	}
	return Seen + Lift + Out.RotateAngleAxis(Turn * OrbitSign, FVector::UpVector) * R;
}

void FTWBrain::SetGoal(const FVector& P, double Hold, FTWIntent& Out)
{
	Goal = P;
	GoalT = Hold;
	GoalAge = 0.0;
	bArrived = false;
	Out.bRepath = true;
}

void FTWBrain::MoveToGoal(const FTWSense& S, double Near, FTWIntent& Out)
{
	// 地上型は水平の近さで見る。ただし屋根の上の相手の真下は「着いた」ではない
	const bool bLevel = Cfg.Kind != ETWEnemy::Drone && FMath::Abs(S.Self.Z - Goal.Z) < 250.0;
	const double Left = bLevel ? FVector::DistXY(S.Self, Goal) : FVector::Dist(S.Self, Goal);
	// 経路は選び直した直後にはまだ無いので、bPathDone は少し待ってから信じる
	if (Left <= Near || (S.bPathDone && GoalAge > 0.6))
	{
		bArrived = true;
	}
	Out.MoveTo = Goal;
	Out.bMove = !bArrived;
}

ETWBrain FTWBrain::Engage(const FTWSense& S, bool bSees) const
{
	switch (Cfg.Kind)
	{
	case ETWEnemy::Lockmaster:
		return ETWBrain::Aim;
	case ETWEnemy::Crawler:
		return ETWBrain::Advance;
	default:
		return bSees && FVector::Dist(S.Self, S.Target) <= Cfg.KeepFar ? ETWBrain::Strafe : ETWBrain::Advance;
	}
}

void FTWBrain::Recover(double Seconds)
{
	RecoverTime = Seconds;
	Enter(ETWBrain::Recover);
}

bool FTWBrain::CanLunge(const FTWSense& S) const
{
	const FVector D = S.Target - S.Self;
	if (Cfg.Kind == ETWEnemy::Drone)
	{
		return D.Size() <= Cfg.LungeRange * 1.6;
	}
	const double Reach = S.bTargetAirborne ? 300.0 : 450.0;
	return D.Size() <= Cfg.LungeRange && D.Z <= Reach;
}

FVector FTWBrain::LungeVelocityTo(const FTWSense& S)
{
	const FVector Velocity = S.bTargetVisible ? S.TargetVelocity : FVector::ZeroVector;
	// 先読みは甘い時と鋭い時がある。走る相手にはときどき、フックで飛ぶ相手にはまず当たらない
	const FVector To = Seen + (Velocity * (Cfg.LungeTime * Rng.Range(0.3, 1.0))).GetClampedToMaxSize(TWBrainPrivate::LungeLeadMax);
	// 予告の間に離れた相手を、どこまでも追って飛ばない
	const FVector Hop = (To - S.Self).GetClampedToMaxSize(Cfg.LungeRange * (Cfg.Kind == ETWEnemy::Drone ? 2.0 : 1.4));
	return TWBallisticVelocity(S.Self, S.Self + Hop, Cfg.LungeTime, Cfg.Kind == ETWEnemy::Drone ? 0.0 : LungeGravity);
}

void FTWBrain::Tick(double Dt, const FTWSense& InSense, FTWIntent& Out)
{
	using namespace TWBrainPrivate;
	Out = FTWIntent();

	FTWSense S = InSense;
	S.Self = IsSane(S.Self) ? S.Self : LastSelf;
	S.TargetVelocity = IsSane(S.TargetVelocity) ? S.TargetVelocity : FVector::ZeroVector;
	S.Forward = IsSane(S.Forward) ? S.Forward.GetSafeNormal(UE_SMALL_NUMBER, FVector::ForwardVector) : FVector::ForwardVector;
	const bool bTargetSane = IsSane(S.Target);
	if (!bTargetSane)
	{
		S.Target = bKnows ? Seen : S.Self;
		S.bTargetVisible = false;
	}
	LastSelf = S.Self;
	if (!bHasSelf)
	{
		Home = S.Self;
		bHasSelf = true;
	}
	Out.LookAt = S.Self + S.Forward * 1000.0;
	Out.MoveTo = S.Self;
	Out.FireDir = S.Forward;
	if (State == ETWBrain::Dead)
	{
		return;
	}

	const double Step = FMath::IsFinite(Dt) ? FMath::Clamp(Dt, 0.0, 0.25) : 0.0;
	const double Dist = FVector::Dist(S.Self, S.Target);
	const bool bIdle = State == ETWBrain::Dormant || State == ETWBrain::Patrol;
	const bool bSees = S.bTargetVisible && Dist <= Cfg.Sight * (bIdle ? 1.0 : 1.25);
	S.bTargetVisible = bSees;
	if (bSees)
	{
		Seen = S.Target;
		bKnows = true;
		bWakePending = false;
		LostTime = 0.0;
	}
	else
	{
		// 起こされた敵と、起きている水門番は、見えなくても一度は相手の居場所を知る
		const bool bTold = bWakePending || (!bKnows && !bIdle && Cfg.Kind == ETWEnemy::Lockmaster);
		if (bTold && bTargetSane)
		{
			Seen = S.Target;
			bKnows = true;
			bWakePending = false;
			LostTime = 0.0;
		}
		LostTime += Step;
	}
	if (bKnows && !bIdle)
	{
		Out.LookAt = Seen;
	}
	if (Step <= 0.0)
	{
		return;                                // 止まった時間では撃たない・進まない
	}
	StateTime += Step;
	GoalT -= Step;
	GoalAge += Step;
	OrbitT -= Step;
	Cool = FMath::Max(Cool - Step, 0.0);

	const bool bFly = Cfg.Kind == ETWEnemy::Drone;
	switch (State)
	{
	case ETWBrain::Dormant:
		if (bSees)
		{
			Enter(ETWBrain::Alert);
		}
		break;

	case ETWBrain::Patrol:
	{
		if (bSees)
		{
			Enter(ETWBrain::Alert);
			break;
		}
		if (GoalT <= 0.0)
		{
			SetGoal(PickGoal(S), 9.0, Out);
		}
		const bool bWasThere = bArrived;
		MoveToGoal(S, 150.0, Out);
		if (bArrived && !bWasThere)
		{
			GoalT = Rng.Range(1.0, 2.5);
		}
		Out.LookAt = Out.bMove ? Goal : Out.LookAt;
		break;
	}

	case ETWBrain::Alert:
		if (StateTime >= Cfg.AlertTime)
		{
			Enter(bKnows ? Engage(S, bSees) : ETWBrain::Patrol);
		}
		break;

	case ETWBrain::Advance:
	{
		if (!bSees)
		{
			// 最後に見た場所へ行き、いなければ見回りに戻る
			if (GoalT <= 0.0)
			{
				SetGoal(Seen + FVector(0.0, 0.0, bFly ? Cfg.HoverHeight : 0.0), 5.0, Out);
			}
			MoveToGoal(S, 250.0, Out);
			if (LostTime > LostLimit && (bArrived || StateTime > 14.0))
			{
				Enter(ETWBrain::Patrol);
				Out.bMove = false;
			}
			break;
		}
		if (Cfg.Kind == ETWEnemy::Crawler)
		{
			if (Cool <= 0.0 && CanLunge(S))
			{
				Out.bWantToken = true;
				Enter(S.bToken ? ETWBrain::Lunge : ETWBrain::Strafe);
				break;
			}
			// 相手がほとんど動いていなければ、経路は引き直さない
			if ((GoalT <= 0.0 && (GoalAge > 3.0 || FVector::Dist(Goal, Seen) > 100.0)) || (bArrived && GoalAge > 0.5))
			{
				SetGoal(Seen, 0.4, Out);
			}
			MoveToGoal(S, 120.0, Out);
			break;
		}
		if (Dist <= Cfg.KeepFar)
		{
			Enter(ETWBrain::Strafe);
			break;
		}
		if (GoalT <= 0.0)
		{
			SetGoal(PickGoal(S), bFly ? 0.5 : 1.5, Out);
		}
		MoveToGoal(S, 120.0, Out);
		// 近づけない場所にいるなら、遠くからでも撃つ
		if (StateTime > 3.0 && Cool <= 0.0)
		{
			Out.bWantToken = true;
			if (S.bToken)
			{
				Enter(ETWBrain::Aim);
			}
		}
		break;
	}

	case ETWBrain::Strafe:
	{
		if (Cfg.Kind == ETWEnemy::Crawler)
		{
			// 許可待ちの間は間合いで回り込む。待ちくたびれたら飛ぶ
			if (!bSees || !CanLunge(S))
			{
				if (!bSees || StateTime > 0.5)
				{
					Enter(ETWBrain::Advance);
					break;
				}
			}
			else
			{
				Out.bWantToken = true;
				if (S.bToken || StateTime > 2.0)
				{
					Enter(ETWBrain::Lunge);
					break;
				}
			}
			if (GoalT <= 0.0)
			{
				SetGoal(PickGoal(S), 0.7, Out);
			}
			MoveToGoal(S, 80.0, Out);
			break;
		}
		if ((!bSees && LostTime > 1.0) || (bSees && Dist > Cfg.KeepFar * 1.25))
		{
			Enter(ETWBrain::Advance);
			break;
		}
		if (Cool <= 0.0 && bSees)
		{
			Out.bWantToken = true;
			if (S.bToken)
			{
				Enter(bFly && CanLunge(S) && Rng.Unit() < (S.bTargetAirborne ? 0.15 : 0.35) ? ETWBrain::Lunge : ETWBrain::Aim);
				break;
			}
		}
		if (bFly)
		{
			if (GoalT <= 0.0)
			{
				SetGoal(PickGoal(S), 0.4, Out);
			}
		}
		else
		{
			const double Off = FVector::DistXY(Goal, Seen);
			const bool bBad = Off < Cfg.KeepNear * 0.7 || Off > Cfg.KeepFar * 1.1;
			if (StateTime <= Step || (GoalT <= 0.0 && (bBad || GoalAge > 6.0)))
			{
				SetGoal(PickGoal(S), 1.0, Out);
			}
		}
		MoveToGoal(S, bFly ? 60.0 : 90.0, Out);
		break;
	}

	case ETWBrain::Aim:
	{
		const bool bBoss = Cfg.Kind == ETWEnemy::Lockmaster;
		if (!bBoss && (!S.bToken || LostTime > 0.35))
		{
			Cool = FMath::Max(Cool, 0.3);
			Enter(ETWBrain::Strafe);
			break;
		}
		Out.bWantToken = !bBoss;
		Out.bCharge = true;
		Out.Charge01 = Cfg.AimTime > 0.0 ? FMath::Min(StateTime / Cfg.AimTime, 1.0) : 1.0;
		if (bFly)
		{
			if (GoalT <= 0.0)
			{
				SetGoal(PickGoal(S), 0.4, Out);
			}
			MoveToGoal(S, 60.0, Out);
		}
		if (StateTime >= Cfg.AimTime)
		{
			Enter(ETWBrain::Burst);
		}
		break;
	}

	case ETWBrain::Burst:
		Out.bWantToken = Cfg.Kind != ETWEnemy::Lockmaster;
		Out.bCharge = true;
		Out.Charge01 = 1.0;
		// 入った最初のフレームで 1 発目。間隔はそこから数える
		if (StateTime > Step)
		{
			BurstT -= Step;
		}
		if (BurstT <= 0.0)
		{
			if (BurstLeft > 0)
			{
				--BurstLeft;
				BurstT = FMath::Max(BurstT + Cfg.BurstGap, 0.0);
				Out.bFire = true;
				Out.FireDir = LeadAim(S);
			}
			else
			{
				const bool bBoss = Cfg.Kind == ETWEnemy::Lockmaster;
				Cool = Cfg.Cooldown * (bBoss ? 1.0 : Rng.Range(0.85, 1.2));
				Recover(bBoss ? Cfg.Cooldown : FMath::Min(Cfg.Cooldown * 0.35, 0.5));
			}
		}
		break;

	case ETWBrain::Lunge:
	{
		Out.bWantToken = true;
		if (!bLunged)
		{
			const double Wind = WindUp(Cfg.Kind);
			if (bSees && Dist > Cfg.LungeRange * (bFly ? 2.2 : 1.6))
			{
				Cool = FMath::Max(Cool, 0.3);
				Enter(ETWBrain::Advance);
				break;
			}
			Out.bCharge = true;
			Out.Charge01 = FMath::Min(StateTime / Wind, 1.0);
			if (StateTime >= Wind)
			{
				bLunged = true;
				Out.bLunge = true;
				Out.LungeVelocity = LungeVelocityTo(S);
			}
			break;
		}
		LungeT += Step;
		if (LungeT >= Cfg.LungeTime)
		{
			Cool = Cfg.Cooldown * Rng.Range(0.9, 1.15);
			Recover(bFly ? FMath::Min(Cfg.Cooldown, 0.8) : Cfg.Cooldown);
		}
		break;
	}

	case ETWBrain::Recover:
		if (bFly)
		{
			if (GoalT <= 0.0)
			{
				SetGoal(PickGoal(S), 0.4, Out);
			}
			MoveToGoal(S, 60.0, Out);
		}
		if (StateTime >= RecoverTime)
		{
			if (Cfg.Kind == ETWEnemy::Crawler)
			{
				Cool = 0.0;
			}
			Enter(Engage(S, bSees));
		}
		break;

	case ETWBrain::Stagger:
		if (StateTime >= StaggerTime)
		{
			Cool = FMath::Max(Cool, 0.4);
			Enter(bKnows ? Engage(S, bSees) : ETWBrain::Patrol);
		}
		break;

	case ETWBrain::Dead:
		break;
	}
}
