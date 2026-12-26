// 歩哨番: 二本脚で歩く砲兵。腰から上だけを相手へ向け、構えてから撃つ。左の盾は壊せる
#include "Enemies/TWEnemyKinds.h"

#include "Components/StaticMeshComponent.h"
#include "Engine/World.h"
#include "Player/TWPawn.h"
#include "Systems/TWModel.h"
#include "Systems/TWRegistry.h"
#include "Systems/TWVfx.h"
#include "TideWall.h"

namespace
{
	constexpr uint32 TWSentinel_Kinds = (1u << static_cast<uint32>(ETWNavKind::Street)) | (1u << static_cast<uint32>(ETWNavKind::Roof))
		| (1u << static_cast<uint32>(ETWNavKind::Gallery)) | (1u << static_cast<uint32>(ETWNavKind::Perch));
	constexpr uint32 TWSentinel_Links = (1u << static_cast<uint32>(ETWNavLink::Walk)) | (1u << static_cast<uint32>(ETWNavLink::Jump)) | (1u << static_cast<uint32>(ETWNavLink::Drop));
	constexpr double TWSentinel_Gravity = 980.0;
	constexpr double TWSentinel_Drop = 140.0;            // 足を下ろして地面を探す深さ
	constexpr double TWSentinel_BlastShield = 0.35;      // 盾の側から来た爆風が本体へ届く割合
	const FLinearColor TWSentinel_Dust(0.42f, 0.39f, 0.34f, 1.0f);
}

ATWSentinel::ATWSentinel()
{
	EnemyKind = ETWEnemy::Sentinel;
	Reach = 48.0;
	Push = 0.05;
}

void ATWSentinel::Setup()
{
	bInit = true;
	Pelvis = Model->FindPart(TEXT("Pelvis"));
	Torso = Model->FindPart(TEXT("Torso"));
	HeadPart = Model->FindPart(TEXT("Head"));
	UpperArm[0] = Model->FindPart(TEXT("UpperArmL"));
	UpperArm[1] = Model->FindPart(TEXT("UpperArmR"));
	ForeArm[0] = Model->FindPart(TEXT("ForeArmL"));
	ForeArm[1] = Model->FindPart(TEXT("ForeArmR"));
	HipCover[0] = Model->FindPart(TEXT("HipL"));
	HipCover[1] = Model->FindPart(TEXT("HipR"));
	Barrel = Model->FindPart(TEXT("BarrelR"));
	ShieldPart = Model->FindPart(TEXT("Shield"));
	if (ShieldPart == INDEX_NONE)
	{
		ShieldHp = 0.0;
	}
	Legs.Init(*Model, Def != nullptr ? Def->Scale : 1.0, Gait);
	Gait.StepDistance = 62.0;
	Gait.StepTime = 0.34;
	Gait.StepHeight = 22.0;
	Gait.Lead = 0.18;
	Gait.Reset(GetActorLocation(), GetActorQuat());
	AimYaw = Yaw;
	FloorZ = GetActorLocation().Z;
}

FVector ATWSentinel::EyeAt() const
{
	return HeadPart != INDEX_NONE ? PartPoint(HeadPart, TEXT("eye")) : Super::EyeAt();
}

void ATWSentinel::StartHop(const FVector& To)
{
	const FVector At = GetActorLocation();
	const double Rise = To.Z - At.Z;
	// 着地のときに落ちている軌道にする。上の段へは高く、近い段へは小さく跳ぶ
	double Time = FMath::Clamp(FVector::Dist(At, To) / 850.0, 0.6, 1.3);
	Time = FMath::Max(Time, FMath::Sqrt(2.0 * FMath::Max(Rise, 0.0) / TWSentinel_Gravity) * 1.2 + 0.18);
	const FVector V = TWBallisticVelocity(At, To, Time, TWSentinel_Gravity);
	Velocity = TWHorizontal(V);
	VerticalSpeed = V.Z;
	HopLeft = Time;
	HopTo = To;
	bHop = true;
	Sound(TEXT("S_Jump"), At, 0.8f, 0.6f, 4000.0f);
	UTWRegistry* const Book = Registry();
	if (ATWVfx* const Fx = Book != nullptr ? Book->Vfx() : nullptr)
	{
		Fx->Ring(At, FVector::UpVector, 90.0f, 0.35f, FLinearColor(TWSentinel_Dust.R, TWSentinel_Dust.G, TWSentinel_Dust.B, 0.4f));
	}
}

void ATWSentinel::Land()
{
	const FVector At = GetActorLocation();
	const double Hard = FMath::Clamp(-VerticalSpeed / 900.0, 0.2, 1.0);
	bHop = false;
	VerticalSpeed = 0.0;
	bFloor = true;
	FloorZ = At.Z;
	FloorT = 0.0;
	Squat = FMath::Max(Squat, Hard);
	Velocity *= 0.35;
	Sound(TEXT("S_Land_Hard"), At, static_cast<float>(0.5 + 0.5 * Hard), 0.75f, 5000.0f);
	UTWRegistry* const Book = Registry();
	if (ATWVfx* const Fx = Book != nullptr ? Book->Vfx() : nullptr)
	{
		Fx->Ring(At, FVector::UpVector, static_cast<float>(90.0 + 90.0 * Hard), 0.45f, FLinearColor(TWSentinel_Dust.R, TWSentinel_Dust.G, TWSentinel_Dust.B, 0.5f));
		for (int32 I = 0; I < 3; ++I)
		{
			const FVector Dir = FVector(Rng.Range(-1.0, 1.0), Rng.Range(-1.0, 1.0), 0.0);
			Fx->Smoke(At + Dir * 30.0 + FVector(0.0, 0.0, 12.0), Dir * 110.0, 34.0f, 0.8f, 0.35f, TWSentinel_Dust);
		}
	}
}

void ATWSentinel::Walk(double Dt)
{
	const FVector Before = GetActorLocation();
	FVector Now = Before;
	if (bHop)
	{
		HopLeft -= Dt;
		VerticalSpeed -= TWSentinel_Gravity * Dt;
		Now += FVector(Velocity.X, Velocity.Y, VerticalSpeed) * Dt;
		const bool bLanded = HopLeft <= 0.0;
		SetActorLocation(bLanded ? HopTo : Now, false, nullptr, ETeleportType::None);
		if (bLanded)
		{
			Land();
		}
		return;
	}

	UpdatePath(Dt, TWSentinel_Kinds, TWSentinel_Links);
	const bool bStunned = Brain.State == ETWBrain::Stagger;
	const bool bGo = Intent.bMove && !bStunned && bFloor && Path.IsValidIndex(PathAt);
	const bool bTrust = bGo && Path[PathAt].Node != INDEX_NONE;
	FVector Wish = FVector::ZeroVector;
	if (bGo)
	{
		ETWNavLink Via = ETWNavLink::Walk;
		const FVector To = Steer(Via);
		if (Via == ETWNavLink::Walk)
		{
			const FVector Flat = TWHorizontal(To - Before);
			Wish = Flat.GetSafeNormal() * FMath::Min(Brain.Cfg.Speed, Flat.Size() * 3.0 + 60.0);
		}
		else if (Squat < 0.25)
		{
			StartHop(To);
			return;
		}
		// 着地の沈み込みが戻るまでは縁で待つ。跳ぶ先へ歩くと、跳ぶ前に落ちる
	}
	if (bFloor && !bStunned)
	{
		Wish += TWHorizontal(Separation(170.0, 260.0));
	}
	Velocity = TWHorizontal(Velocity + (Wish - Velocity) * TWExpAlpha(6.0, Dt));

	// 床と行く手は間引いて調べる。経路の上では行く手を信じる
	FloorT -= Dt;
	if (FloorT <= 0.0 || !bFloor)
	{
		FloorT = 0.07;
		FTWHit Hit;
		const double Below = bFloor ? 160.0 : FMath::Max(30.0, -VerticalSpeed * Dt + 10.0);
		if (FindFloor(Now, 80.0, Below, Hit))
		{
			FloorZ = Hit.Point.Z;
			if (!bFloor)
			{
				Now.Z = FloorZ;
				SetActorLocation(Now, false, nullptr, ETeleportType::None);
				Land();
			}
			bFloor = true;
		}
		else if (!bFloor || !Hit.bStartPenetrating)
		{
			bFloor = false;                     // 物の中から調べたときは床が分からない。今の高さを保つ
		}
		if (bFloor && !bTrust && Velocity.SizeSquared() > 100.0)
		{
			const FVector Dir = Velocity.GetSafeNormal();
			const bool bWall = Query.LineTrace(Now + FVector(0.0, 0.0, 90.0), Now + FVector(0.0, 0.0, 90.0) + Dir * 110.0, Hit);
			if (bWall || !FindFloor(Now + Dir * 80.0, 80.0, 90.0, Hit))
			{
				Velocity = FVector::ZeroVector;
				ResetPath();                    // 着いたことにして、頭脳に別の場所を選ばせる
				RepathT = 1.0;
			}
		}
	}
	Now += Velocity * Dt;
	if (bFloor)
	{
		VerticalSpeed = 0.0;
		double FootZ = FloorZ;
		FVector FootUp = FVector::UpVector;
		if (Gait.Feet.Num() > 0)
		{
			Gait.BodyPose(FRotator(0.0, Yaw, 0.0).Quaternion(), FootZ, FootUp);
			FootZ = FMath::Clamp(FootZ, FloorZ - 35.0, FloorZ + 35.0);
		}
		Now.Z += (FootZ - Now.Z) * TWExpAlpha(12.0, Dt);
	}
	else
	{
		VerticalSpeed = FMath::Max(VerticalSpeed - TWSentinel_Gravity * Dt, -2500.0);
		Now.Z += VerticalSpeed * Dt;
	}
	SetActorLocation(Now, false, nullptr, ETeleportType::None);
}

void ATWSentinel::TickAlive(double Dt)
{
	if (!bInit)
	{
		Setup();
	}
	Walk(Dt);

	// --- 腰の向き。上半身が相手を向ける範囲で、進む向きに合わせる
	const FVector Now = GetActorLocation();
	const FVector Look = Intent.LookAt - EyeAt();
	const double LookYaw = Look.Size2D() > 20.0 ? TWEnemyMath::YawOf(Look) : AimYaw;
	double Want = LookYaw;
	if (Velocity.Size2D() > 60.0)
	{
		const double Travel = TWEnemyMath::YawOf(Velocity);
		const double Off = TWEnemyMath::DeltaDeg(LookYaw, Travel);
		Want = FMath::Abs(Off) > 115.0 ? Travel + 180.0 : LookYaw + FMath::Clamp(Off, -80.0, 80.0);     // 後ろへは後ずさりする
	}
	else if (FMath::Abs(TWEnemyMath::DeltaDeg(Yaw, LookYaw)) < 35.0)
	{
		Want = Yaw;                             // 少しの違いなら足を踏み替えない
	}
	if (!bHop)
	{
		Yaw = TWEnemyMath::ApproachDeg(Yaw, Want, 130.0 * Dt);
	}
	SetActorRotation(FRotator(0.0, Yaw, 0.0));

	// --- 狙い。構えている間は旋回が鈍く、速く動けば外せる
	const bool bStunned = Brain.State == ETWBrain::Stagger;
	if (!bStunned)
	{
		const double Rate = Intent.bCharge ? 120.0 : 200.0;
		AimYaw = TWEnemyMath::ApproachDeg(AimYaw, LookYaw, Rate * Dt);
		const FVector Shoulder = UpperArm[1] != INDEX_NONE ? Model->PartWorld(UpperArm[1]).GetLocation() : Center();
		const FVector To = Intent.LookAt - Shoulder;
		const double Goal = Brain.State == ETWBrain::Dormant ? 0.0 : TWEnemyMath::PitchOf(To);
		AimPitch = TWEnemyMath::Approach(AimPitch, FMath::Clamp(Goal, -60.0, 75.0), 110.0 * Dt);
	}
	Raise += ((Intent.bCharge ? 1.0 : (Brain.State == ETWBrain::Dormant || Brain.State == ETWBrain::Patrol ? 0.0 : 0.45)) - Raise) * TWExpAlpha(7.0, Dt);

	Gait.Tick(Dt, Now, GetActorQuat(), TWHorizontal(Velocity), TWSentinel_Drop, Query);
	PoseBody(Dt);

	for (int32 I = 0; I < Gait.Feet.Num(); ++I)
	{
		if ((Gait.Planted & (1 << I)) != 0)
		{
			Sound(TEXT("S_Sentinel_Step"), Gait.Feet[I].Pos, 0.8f, 1.0f, 4500.0f);
		}
	}

	// --- 射撃
	const FVector Muzzle = PartPoint(Barrel, TEXT("muzzle"));
	TickCharge(Muzzle, Dt, 46.0f);
	if (Intent.bFire && Def != nullptr)
	{
		const FVector Bore = Barrel != INDEX_NONE ? Model->PartWorld(Barrel).GetRotation().GetForwardVector() : Intent.FireDir;
		FVector Dir = AimFrom(Muzzle);
		if (FVector::DotProduct(Bore, Dir) < 0.94)
		{
			Dir = (Bore + (Dir - Bore) * 0.4).GetSafeNormal(1e-4, Bore);        // 砲が向いていない所へは撃てない
		}
		FireBolt(Muzzle, Dir, Brain.Cfg.BoltSpeed, Def->BoltDamage);
		ArmKick = 1.0;
	}
	if (bNewAlert)
	{
		Sound(TEXT("S_Sentinel_Alert"), EyeAt(), 1.0f, 1.0f, 8000.0f);
	}
	PuffT -= Dt;
	if (PuffT <= 0.0)
	{
		PuffT = Rng.Range(0.35, 0.6);
		UTWRegistry* const Book = Registry();
		if (ATWVfx* const Fx = Book != nullptr ? Book->Vfx() : nullptr)
		{
			Fx->Smoke(PartPoint(Torso, TEXT("smoke")), FVector(0.0, 0.0, 70.0), 12.0f, 0.9f, Intent.bCharge ? 0.4f : 0.2f, FLinearColor(0.5f, 0.5f, 0.5f, 1.0f));
		}
	}
}

void ATWSentinel::PoseBody(double Dt)
{
	const FQuat Body = GetActorQuat();
	ArmKick = FMath::Max(0.0, ArmKick - Dt * 7.0);
	Squat += ((bHop ? 0.25 : 0.0) - Squat) * TWExpAlpha(5.0, Dt);
	Lean += ((Brain.State == ETWBrain::Stagger ? 1.0 : 0.0) - Lean) * TWExpAlpha(9.0, Dt);

	// 片足が浮いている間は、残した足の側へ腰を寄せる
	FVector Shift = FVector::ZeroVector;
	for (const FTWFoot& Foot : Gait.Feet)
	{
		if (!Foot.bPlanted && !bHop)
		{
			const double Air = FMath::Sin(FMath::Clamp(Foot.T, 0.0, 1.0) * UE_DOUBLE_PI);
			Shift += FVector(0.0, Foot.Home.Y > 0.0 ? -6.0 : 6.0, 3.5) * Air;
		}
	}
	Sway += (Shift - Sway) * TWExpAlpha(14.0, Dt);
	if (Pelvis != INDEX_NONE && Def != nullptr)
	{
		const FVector Local = TWHorizontal(Body.UnrotateVector(Velocity));
		const FRotator Tip(FMath::Clamp(-Local.X * 0.02, -7.0, 7.0) + Lean * 13.0, 0.0, FMath::Clamp(Local.Y * 0.015, -5.0, 5.0) + Sway.Y * 0.25);
		Model->SetPartRelative(Pelvis, FTransform(Tip.Quaternion(), Def->Model.Parts[Pelvis].Attach + FVector(0.0, 0.0, -34.0 * Squat - 6.0 * Lean) + Sway));
	}
	SetYaw(Torso, TWEnemyMath::DeltaDeg(Yaw, AimYaw));
	const FVector Look = Intent.LookAt - EyeAt();
	AimPart(HeadPart, Look, 260.0, Dt);

	// 右腕: 下げた姿勢から砲を水平に起こす。上腕と前腕で角度を分け合う
	const double UpperR = FMath::Lerp(-14.0, AimPitch * 0.4 + 14.0, Raise) + ArmKick * 5.0;
	SetPitch(UpperArm[1], UpperR);
	SetPitch(ForeArm[1], FMath::Lerp(-4.0, AimPitch, Raise) - UpperR);
	Model->SetMotion(Barrel, ArmKick * 14.0);
	// 左腕: 盾を体の前に立てる
	const double UpperL = 8.0 + 14.0 * Raise;
	SetPitch(UpperArm[0], UpperL);
	SetPitch(ForeArm[0], FMath::Clamp(AimPitch * 0.35, -15.0, 25.0) - UpperL + 6.0 * Raise);

	Legs.Pose(*Model, Gait, Body);
	for (int32 I = 0; I < 2 && I < Legs.Legs.Num(); ++I)
	{
		const FTWLeg& Leg = Legs.Legs[I];
		if (HipCover[I] != INDEX_NONE && Leg.Upper != INDEX_NONE && Leg.Lower != INDEX_NONE)
		{
			// 腰の覆いは、ももの左右の開きにだけ付いていく
			const FVector Down = Model->PartWorld(Leg.Base).GetRotation().UnrotateVector(Model->PartWorld(Leg.Lower).GetLocation() - Model->PartWorld(Leg.Upper).GetLocation());
			Model->SetMotion(HipCover[I], FMath::RadiansToDegrees(FMath::Atan2(-Down.Y, FMath::Max(-Down.Z, 1.0))));
		}
	}
}

double ATWSentinel::TakeShot(FTWDamage& Damage, UPrimitiveComponent* Component)
{
	if (IsAlive() && ShieldHp > 0.0 && Damage.Amount > 0.0)
	{
		const bool bOnShield = Component != nullptr && Model->PartOf(Component) == ShieldPart;
		const bool bFrontBlast = Damage.Kind == ETWDamageKind::Blast && FVector::DotProduct(Damage.Dir, FRotator(0.0, AimYaw, 0.0).Vector()) < -0.3;
		if (bOnShield || bFrontBlast)
		{
			ShieldHp -= Damage.Amount;
			if (ShieldHp <= 0.0)
			{
				ShieldHp = 0.0;
				const FVector At = Model->PartWorld(ShieldPart).GetLocation();
				Model->SetPartVisible(ShieldPart, false);
				Stun(0.9);
				Sound(TEXT("S_Enemy_Hit"), At, 1.0f, 0.6f, 6000.0f);
				UTWRegistry* const Book = Registry();
				if (ATWVfx* const Fx = Book != nullptr ? Book->Vfx() : nullptr)
				{
					Fx->Debris(At, Damage.Normal, 14, FLinearColor(0.2f, 0.27f, 0.26f, 1.0f));
					Fx->Sparks(At, Damage.Normal, 16, 700.0f, FLinearColor(1.0f, 0.7f, 0.3f, 1.0f));
				}
			}
			if (bOnShield)
			{
				Flash = FMath::Max(Flash, 0.25);
				return 0.0;
			}
			Damage.Amount *= TWSentinel_BlastShield;
		}
	}
	return Super::TakeShot(Damage, Component);
}

void ATWSentinel::OnKilled(const FTWDamage& Damage)
{
	Super::OnKilled(Damage);
	const FVector Forward = FRotator(0.0, Yaw, 0.0).Vector();
	FallDir = TWHorizontal(Damage.Dir).GetSafeNormal(1e-3, -Forward);
	FallSpeed = 0.35;
	if (!bHop && bFloor)
	{
		VerticalSpeed = 0.0;
	}
}

void ATWSentinel::TickDead(double Dt)
{
	FVector Now = GetActorLocation();
	if (bHop || !bFloor)
	{
		// 跳んでいる途中で壊れたら、まず落ちる
		VerticalSpeed = FMath::Max(VerticalSpeed - TWSentinel_Gravity * Dt, -2500.0);
		const FVector Next = Now + FVector(Velocity.X, Velocity.Y, VerticalSpeed) * Dt;
		FTWHit Hit;
		if (VerticalSpeed < 0.0 && FindFloor(FVector(Next.X, Next.Y, Now.Z), 60.0, Now.Z - Next.Z + 5.0, Hit))
		{
			Now = Hit.Point;
			bHop = false;
			bFloor = true;
		}
		else
		{
			Now = Next;
		}
	}
	// 足元を支点に、棒が倒れるように加速する
	if (Fall < 1.0)
	{
		FallSpeed += (0.25 + FMath::Sin(Fall * UE_DOUBLE_HALF_PI)) * 3.4 * Dt;
		Fall = FMath::Min(1.0, Fall + FallSpeed * Dt);
	}
	else if (!bThud)
	{
		bThud = true;
		const FVector At = Now + FallDir * 130.0;
		Sound(TEXT("S_Land_Hard"), At, 1.0f, 0.55f, 7000.0f);
		UTWRegistry* const Book = Registry();
		if (ATWVfx* const Fx = Book != nullptr ? Book->Vfx() : nullptr)
		{
			Fx->Ring(At, FVector::UpVector, 190.0f, 0.5f, FLinearColor(TWSentinel_Dust.R, TWSentinel_Dust.G, TWSentinel_Dust.B, 0.5f));
			for (int32 I = 0; I < 4; ++I)
			{
				Fx->Smoke(Now + FallDir * (60.0 * I + 40.0) + FVector(0.0, 0.0, 15.0), FVector(Rng.Range(-80.0, 80.0), Rng.Range(-80.0, 80.0), 25.0), 44.0f, 1.1f, 0.4f, TWSentinel_Dust);
			}
		}
	}
	const FVector Axis = FVector::CrossProduct(FVector::UpVector, FallDir).GetSafeNormal(1e-4, FVector::RightVector);
	const FQuat Tip(Axis, FMath::DegreesToRadians(86.0 * Fall));
	SetActorRotation(Tip * FRotator(0.0, Yaw, 0.0).Quaternion());
	SetActorLocation(Now, false, nullptr, ETeleportType::None);
	// 背中や胸の厚みのぶんだけ、寝かせた体を持ち上げる
	Model->SetRelativeLocationAndRotation(GetActorQuat().UnrotateVector(FVector(0.0, 0.0, 46.0 * Fall)), FQuat::Identity, false, nullptr, ETeleportType::None);
	PuffT -= Dt;
	if (PuffT <= 0.0)
	{
		PuffT = 0.16;
		UTWRegistry* const Book = Registry();
		if (ATWVfx* const Fx = Book != nullptr ? Book->Vfx() : nullptr)
		{
			Fx->Smoke(Center(), FVector(0.0, 0.0, 90.0), 30.0f, 1.2f, 0.35f, FLinearColor(0.07f, 0.07f, 0.08f, 1.0f));
		}
	}
	Super::TickDead(Dt);
}
