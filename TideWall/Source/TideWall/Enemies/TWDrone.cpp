// 見張り番: 加速で傾く四枚羽根の飛行体。相手より高い所を回り、撃つか体当たりで急降下する
#include "Enemies/TWEnemyKinds.h"

#include "Components/AudioComponent.h"
#include "Engine/World.h"
#include "Player/TWPawn.h"
#include "Systems/TWModel.h"
#include "Systems/TWRegistry.h"
#include "Systems/TWVfx.h"
#include "TideWall.h"

namespace
{
	constexpr double TWDrone_Radius = 42.0;
	constexpr double TWDrone_MaxAccel = 1500.0;
	constexpr double TWDrone_RamDamage = 14.0;
	constexpr double TWDrone_Carry = 0.17;
	constexpr uint32 TWDrone_Kinds = (1u << static_cast<uint32>(ETWNavKind::Air)) | (1u << static_cast<uint32>(ETWNavKind::Perch));
	constexpr uint32 TWDrone_Links = 0xFu;
	const TCHAR* const TWDrone_RotorNames[4] = { TEXT("RotorFL"), TEXT("RotorFR"), TEXT("RotorRL"), TEXT("RotorRR") };
}

ATWDrone::ATWDrone()
{
	EnemyKind = ETWEnemy::Drone;
	Reach = 180.0;
	Push = 0.55;
}

bool ATWDrone::Slide(FVector& InOutAt, double Dt, double Radius, double Bounce)
{
	FVector Left = Velocity * Dt;
	bool bTouched = false;
	for (int32 Try = 0; Try < 3 && Left.SizeSquared() > 1e-4; ++Try)
	{
		FTWHit Hit;
		if (!Query.SweepSphere(InOutAt, InOutAt + Left, Radius, Hit))
		{
			InOutAt += Left;
			break;
		}
		bTouched = true;
		const FVector N = Hit.Normal.GetSafeNormal(1e-4, FVector::UpVector);
		if (Hit.bStartPenetrating)
		{
			InOutAt += N * (FMath::Min(Hit.Depth, 60.0) + 0.5);
		}
		else
		{
			InOutAt = Hit.Location + N * 0.5;
			Left *= 1.0 - Hit.Time;
		}
		Left -= N * FMath::Min(FVector::DotProduct(Left, N), 0.0);
		Velocity -= N * (FMath::Min(FVector::DotProduct(Velocity, N), 0.0) * (1.0 + Bounce));
	}
	return bTouched;
}

void ATWDrone::Probe(double Dt)
{
	Avoid *= FMath::Exp(-1.8 * Dt);
	ProbeT -= Dt;
	if (ProbeT > 0.0)
	{
		return;
	}
	ProbeT = 0.05;
	ProbeTurn = (ProbeTurn + 1) % 4;
	const FVector At = GetActorLocation();
	const FVector Ahead = Velocity.SizeSquared() > 2500.0 ? Velocity.GetSafeNormal() : FRotator(0.0, Yaw, 0.0).Vector();
	FVector Dir = FVector::DownVector;
	double Length = 190.0;
	if (ProbeTurn != 3)
	{
		// 正面と、左右に開いたひげ
		Dir = Ahead.RotateAngleAxis(ProbeTurn == 0 ? 0.0 : (ProbeTurn == 1 ? 32.0 : -32.0), FVector::UpVector);
		Length = FMath::Clamp(Velocity.Size() * 0.75, 200.0, 520.0);
	}
	FTWHit Hit;
	if (Query.LineTrace(At, At + Dir * Length, Hit) && !Hit.bStartPenetrating)
	{
		const double Near = 1.0 - Hit.Time;
		// 真正面の壁は、押し返すだけでは止まってしまう。上へ逃がす
		const double Lift = ProbeTurn == 0 && Hit.Normal.Z > -0.4 ? 0.9 : 0.0;
		Avoid += (Hit.Normal + FVector(0.0, 0.0, Lift)) * (Near * 520.0);
		Avoid = Avoid.GetClampedToMaxSize(Brain.Cfg.Speed);
	}
}

void ATWDrone::TickAlive(double Dt)
{
	if (!bInit)
	{
		bInit = true;
		for (int32 I = 0; I < 4; ++I)
		{
			Rotors[I] = Model->FindPart(TWDrone_RotorNames[I]);
		}
		EyePart = Model->FindPart(TEXT("Eye"));
		Plates[0] = Model->FindPart(TEXT("ShieldL"));
		Plates[1] = Model->FindPart(TEXT("ShieldR"));
		Bob = Rng.Range(0.0, 6.0);
	}
	UpdatePath(Dt, TWDrone_Kinds, TWDrone_Links);
	Probe(Dt);

	const FVector Before = GetActorLocation();
	const FVector OldVelocity = Velocity;
	const bool bStunned = Brain.State == ETWBrain::Stagger;
	ATWPawn* const Target = Player();

	// --- 速度を決める
	if (Intent.bLunge)
	{
		DiveVelocity = Intent.LungeVelocity.GetClampedToMaxSize(3200.0);
		// 速度が乗るまでの遅れの分だけ手前で止まってしまう。少し突き抜けるまで続ける
		DiveLeft = Brain.Cfg.LungeTime + TWDrone_Carry;
		Sound(TEXT("S_Drone_Alert"), Before, 1.0f, 1.35f, 6000.0f);
	}
	if (bStunned || (Brain.State != ETWBrain::Lunge && Brain.State != ETWBrain::Recover))
	{
		DiveLeft = 0.0;
	}
	if (DiveLeft > 0.0)
	{
		DiveLeft -= Dt;
		Velocity += (DiveVelocity - Velocity) * TWExpAlpha(16.0, Dt);
	}
	else
	{
		FVector Wish = FVector::ZeroVector;
		if (bStunned)
		{
			Wish = FVector(0.0, 0.0, -110.0);
		}
		else if (Intent.bMove)
		{
			ETWNavLink Via = ETWNavLink::Walk;
			const FVector To = Steer(Via) - Before;
			// 最後の点では減速し、途中の点は止まらずに抜ける
			const bool bLast = PathAt >= Path.Num() - 1;
			Wish = To.GetSafeNormal() * (bLast ? FMath::Min(Brain.Cfg.Speed, To.Size() * 1.8) : Brain.Cfg.Speed);
		}
		else if (Brain.State == ETWBrain::Lunge && Target != nullptr)
		{
			Wish = (Before - Target->Chest()).GetSafeNormal() * 160.0;      // 急降下の前に身を引く
		}
		Wish += Separation(260.0, 420.0) + Avoid;
		const FVector Change = (Wish.GetClampedToMaxSize(Brain.Cfg.Speed * 1.15) - Velocity) * 2.8;
		Velocity += Change.GetClampedToMaxSize(TWDrone_MaxAccel) * Dt;
	}
	Velocity = Velocity.GetClampedToMaxSize(3400.0);

	// --- 動かす
	FVector Now = Before;
	const bool bTouched = Slide(Now, Dt, TWDrone_Radius, 0.35);
	if (DiveLeft > 0.0 && Target != nullptr)
	{
		const FVector Drift = (Target->Mover().Velocity * RealStep()).GetClampedToMaxSize(120.0);
		if (!Target->IsDead() && !Target->IsKicking() && Target->SegmentHitsBody(Before + Drift, Now, TWDrone_Radius + 6.0))
		{
			const FVector Dir = Velocity.GetSafeNormal(1e-4, FVector::ForwardVector);
			Target->Hurt(TWDrone_RamDamage * DamageScale(), Before);
			Target->Mover().Launch(TWHorizontal(Dir) * 420.0 + FVector(0.0, 0.0, 180.0), false);
			Sound(TEXT("S_Imp_Metal"), Now, 1.0f, 0.8f, 4000.0f);
			DiveLeft = 0.0;
			Velocity = Dir * -260.0 + FVector(0.0, 0.0, 420.0);
		}
		else if (bTouched && OldVelocity.Size() > 700.0)
		{
			// 避けられて壁や床に突っ込んだら、自分がひるむ
			DiveLeft = 0.0;
			Sound(TEXT("S_Imp_Metal"), Now, 1.0f, 0.7f, 5000.0f);
			Stun(1.1);
		}
		else
		{
			CheckDodge(Before, Now, 70.0 + TWDrone_Radius);
		}
	}

	// --- 姿勢。加速した向きへ機体を傾ける
	const FVector Accel = ((Velocity - OldVelocity) / Dt).GetClampedToMaxSize(2500.0);
	Thrust += (Accel - Thrust) * TWExpAlpha(7.0, Dt);
	const bool bAiming = Intent.bCharge && DiveLeft <= 0.0;
	Bank += ((bAiming ? 0.3 : 1.0) - Bank) * TWExpAlpha(6.0, Dt);
	const FVector Look = Intent.LookAt - Now;
	const FVector LookDir = Look.GetSafeNormal(1e-4, FRotator(0.0, Yaw, 0.0).Vector());
	Yaw = TWEnemyMath::ApproachDeg(Yaw, TWEnemyMath::YawOf(LookDir), 260.0 * Dt);
	double Pitch = FMath::Clamp(TWEnemyMath::PitchOf(LookDir), -50.0, 35.0) * (bAiming || DiveLeft > 0.0 ? 1.0 : 0.35);
	FVector Lift = FVector(0.0, 0.0, 980.0) + (TWHorizontal(Thrust) * 0.9 + TWHorizontal(Velocity) * 0.45) * Bank;
	if (bStunned)
	{
		Bob += Dt * 9.0;
		Lift += FVector(FMath::Sin(Bob * 1.7), FMath::Cos(Bob * 1.3), 0.0) * 420.0;
		Pitch = -10.0;
	}
	const FQuat Want = FQuat::FindBetweenNormals(FVector::UpVector, Lift.GetSafeNormal(1e-4, FVector::UpVector)) * FRotator(Pitch, Yaw, 0.0).Quaternion();
	const FQuat Turned = FQuat::Slerp(GetActorQuat(), Want, TWExpAlpha(11.0, Dt)).GetNormalized();
	SetActorLocationAndRotation(Now, Turned);
	Bob += Dt * 2.1;
	Model->SetRelativeLocationAndRotation(FVector(0.0, 0.0, FMath::Sin(Bob) * 4.0), FQuat::Identity, false, nullptr, ETeleportType::None);

	// --- 可動部
	RotorAngle = FMath::Fmod(RotorAngle + Dt * (bStunned ? 900.0 : 1700.0 + Thrust.Size() * 0.4), 360.0);
	for (int32 I = 0; I < 4; ++I)
	{
		Model->SetMotion(Rotors[I], RotorAngle + 41.0 * I);
	}
	AimPart(EyePart, LookDir, 320.0, Dt);
	PlatesOpen += ((bAiming || Brain.State == ETWBrain::Lunge ? 1.0 : 0.0) - PlatesOpen) * TWExpAlpha(8.0, Dt);
	Model->SetMotion(Plates[0], PlatesOpen * 60.0);
	Model->SetMotion(Plates[1], PlatesOpen * 60.0);

	// --- 射撃と音
	const FVector Muzzle = PartPoint(0, TEXT("muzzle"));
	TickCharge(Muzzle, Dt, 34.0f);
	if (Intent.bFire && Def != nullptr)
	{
		FireBolt(Muzzle, AimFrom(Muzzle), Brain.Cfg.BoltSpeed, Def->BoltDamage);
		Velocity -= Intent.FireDir * 70.0;
	}
	if (bNewAlert)
	{
		Sound(TEXT("S_Drone_Alert"), Now, 0.9f, 1.0f, 7000.0f);
	}
	if (IsValid(Loop))
	{
		const double Effort = FMath::Clamp(Velocity.Size() / 900.0, 0.0, 1.6);
		Loop->SetVolumeMultiplier(static_cast<float>(0.45 + 0.35 * Effort));
		Loop->SetPitchMultiplier(static_cast<float>(0.9 + 0.3 * Effort + (bStunned ? -0.25 : 0.0)) * Tempo());
	}
}

void ATWDrone::OnSetDown()
{
	DiveLeft = 0.0;
	Avoid = FVector::ZeroVector;
	Thrust = FVector::ZeroVector;
	Velocity *= 0.4;
}

void ATWDrone::OnKilled(const FTWDamage& Damage)
{
	Super::OnKilled(Damage);
	DiveLeft = 0.0;
	Velocity = Velocity * 0.6 + Damage.Dir * 160.0 + FVector(0.0, 0.0, 120.0);
	Spin = FVector(Rng.Range(-5.0, 5.0), Rng.Range(-5.0, 5.0), Rng.Unit() < 0.5 ? -9.0 : 9.0);
}

void ATWDrone::TickDead(double Dt)
{
	if (!bCrashed)
	{
		Velocity.Z -= 980.0 * Dt;
		Velocity = Velocity.GetClampedToMaxSize(3000.0);
		FVector Now = GetActorLocation();
		const double Speed = Velocity.Size();
		const bool bTouched = Slide(Now, Dt, 26.0, 0.25);
		const FQuat Turned = (FQuat(Spin.GetSafeNormal(1e-4, FVector::UpVector), Spin.Size() * Dt) * GetActorQuat()).GetNormalized();
		SetActorLocationAndRotation(Now, Turned);
		RotorAngle += Dt * 500.0;
		for (const int32 Rotor : Rotors)
		{
			if (!IsLoose(Rotor))
			{
				Model->SetMotion(Rotor, RotorAngle);
			}
		}
		UTWRegistry* const Book = Registry();
		ATWVfx* const Fx = Book != nullptr ? Book->Vfx() : nullptr;
		ProbeT -= Dt;
		if (ProbeT <= 0.0 && Fx != nullptr)
		{
			ProbeT = 0.07;
			Fx->Smoke(Now, FVector(0.0, 0.0, 60.0), 26.0f, 0.9f, 0.5f, FLinearColor(0.08f, 0.08f, 0.09f, 1.0f));
		}
		if (bTouched && (Speed > 350.0 || DeadTime > 0.4))
		{
			bCrashed = true;
			if (Fx != nullptr)
			{
				Fx->Explosion(Now, 170.0f);
				Fx->Debris(Now, FVector::UpVector, 8, FLinearColor(0.14f, 0.2f, 0.19f, 1.0f));
			}
			Sound(TEXT("S_Explosion"), Now, 0.55f, 1.35f, 8000.0f);
			// 飛び散った後に残るのは胴体だけ
			for (const int32 Rotor : Rotors)
			{
				Model->SetPartVisible(Rotor, false);
			}
			Model->SetPartVisible(Plates[0], false);
			Model->SetPartVisible(Plates[1], false);
			Velocity = FVector::ZeroVector;
		}
	}
	else if (!bWreckDown)
	{
		// 壁や軒に当たって砕けた胴体が宙に貼り付かないよう、下に床が来るまで落とす
		FVector Now = GetActorLocation();
		FTWHit Floor;
		bWreckDown = FindFloor(Now, 0.0, 45.0, Floor);
		if (!bWreckDown)
		{
			Velocity.Z = FMath::Max(Velocity.Z - 980.0 * Dt, -2500.0);
			Slide(Now, Dt, 26.0, 0.0);
			SetActorLocation(Now, false, nullptr, ETeleportType::None);
		}
	}
	Super::TickDead(Dt);
}
