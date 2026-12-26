// 水門番: 運河に立つ四本脚の歩行起重機。船体は足場、脚は手で登れる。順に開く三つの弁を壊すと膝をつき、最後は沈む
#include "Enemies/TWEnemyKinds.h"

#include "CollisionQueryParams.h"
#include "Components/AudioComponent.h"
#include "Components/StaticMeshComponent.h"
#include "Core/TWDirector.h"
#include "Engine/HitResult.h"
#include "Engine/World.h"
#include "Player/TWPawn.h"
#include "Systems/TWGameMode.h"
#include "Systems/TWModel.h"
#include "Systems/TWRegistry.h"
#include "Systems/TWVfx.h"
#include "TideWall.h"

namespace
{
	constexpr double TWBoss_FallbackHull = 1600.0;       // 模型が無いときの船体の高さ
	constexpr double TWBoss_KneelTime = 6.0;
	constexpr double TWBoss_KneelDrop = 720.0;
	constexpr double TWBoss_KneelEase = 2.2;             // 上に人が乗っている。急に下げない
	constexpr double TWBoss_OpenTime = 9.0;
	constexpr double TWBoss_ShutTime = 2.2;
	constexpr double TWBoss_SwingTime = 2.6;
	constexpr double TWBoss_SteamTime = 2.2;
	constexpr double TWBoss_StompRadius = 2600.0;
	constexpr double TWBoss_StompTime = 1.35;
	constexpr double TWBoss_RingFront = 0.905;           // T_FX_Ring の輪の先端。板の半分を 1 とした半径
	constexpr double TWBoss_SinkTime = 8.0;
	constexpr double TWBoss_WaterZ = -500.0;
	constexpr double TWBoss_SteamReach = 750.0;
	constexpr double TWBoss_ArmRadius = 55.0;
	constexpr double TWBoss_ArmHeight = 165.0;           // 立った人の頭の高さ。しゃがめば頭上を抜ける
	constexpr double TWBoss_ArmDown = -12.0;             // これより下げると腕木が船体に刺さる
	constexpr double TWBoss_ArmUp = 25.0;
	const FLinearColor TWBoss_Steam(0.82f, 0.84f, 0.85f, 1.0f);
	const FLinearColor TWBoss_Dust(0.42f, 0.39f, 0.34f, 1.0f);
	const FLinearColor TWBoss_ValveGlow(1.0f, 0.55f, 0.15f, 1.0f);

	enum : int32 { TWBoss_Salvo, TWBoss_Sweep, TWBoss_Vent, TWBoss_Stomp };

	int32 TWBoss_First(const FTWModelDef& Table, const TCHAR* Prefix)
	{
		TArray<int32> Found;
		TWEnemyMath::PartsStarting(Table, Prefix, Found);
		return Found.Num() > 0 ? Found[0] : INDEX_NONE;
	}
}

ATWLockmaster::ATWLockmaster()
{
	EnemyKind = ETWEnemy::Lockmaster;
	for (FVector& At : ValveAt)
	{
		At = FVector::ZeroVector;
	}
	for (FVector& At : Stops)
	{
		At = FVector::ZeroVector;
	}
}

void ATWLockmaster::BeginPlay()
{
	Super::BeginPlay();
	const FVector Home = GetActorLocation();
	GroundZ = Home.Z;
	for (double& One : ValveHp)
	{
		One = MaxHp / 3.0;
	}

	if (Def != nullptr && Def->Model.Parts.Num() > 0)
	{
		const FTWModelDef& Table = Def->Model;
		Hull = TWBoss_First(Table, TEXT("Hull"));
		Hull = Hull != INDEX_NONE ? Hull : 0;
		Turret = TWBoss_First(Table, TEXT("Turret"));
		Jib = TWBoss_First(Table, TEXT("Jib"));
		Claw = TWBoss_First(Table, TEXT("Claw"));
		TWEnemyMath::PartsStarting(Table, TEXT("Cannon"), Cannons);
		for (int32 I = 0; I < Cannons.Num(); ++I)
		{
			FVector Tip(260.0, 0.0, 0.0);
			if (!Table.FindPoint(*FString::Printf(TEXT("muzzle_%d_local"), I), Tip))
			{
				Table.FindPoint(TEXT("muzzle_local"), Tip);
			}
			CannonTips.Add(Tip);
		}
		TArray<int32> Caps;
		TArray<int32> Wheels;
		TWEnemyMath::PartsStarting(Table, TEXT("ValveCap"), Caps);
		TWEnemyMath::PartsStarting(Table, TEXT("Valve"), Wheels);
		Wheels.RemoveAll([&Caps](int32 Part) { return Caps.Contains(Part); });

		// 弱点の球が弁の順。無ければ弁の部品そのものを使う。蓋は弁に一番近いものを組にする
		for (int32 I = 0; I < 3; ++I)
		{
			if (Table.Weak.IsValidIndex(I) && Table.Parts.IsValidIndex(Table.Weak[I].Part))
			{
				ValvePart[I] = Table.Weak[I].Part;
				ValveAt[I] = Table.Weak[I].Center;
				ValveSize[I] = FMath::Max(Table.Weak[I].Radius, 30.0) * Def->Scale;
			}
			else if (Wheels.IsValidIndex(I))
			{
				ValvePart[I] = Wheels[I];
			}
			if (ValvePart[I] == INDEX_NONE)
			{
				continue;
			}
			const FVector Rest = TWEnemyMath::RestPosition(Table, ValvePart[I]) + ValveAt[I];
			int32 Best = INDEX_NONE;
			double Near = 500.0;
			for (int32 K = 0; K < Caps.Num(); ++K)
			{
				const double Off = FVector::Dist(TWEnemyMath::RestPosition(Table, Caps[K]), Rest);
				if (Off < Near)
				{
					Near = Off;
					Best = K;
				}
			}
			if (Best != INDEX_NONE)
			{
				CapPart[I] = Caps[Best];
				Caps.RemoveAt(Best, 1, EAllowShrinking::No);
			}
		}

		// 脚とはしごは、どこでも手で掴める
		PartFlags.Init(static_cast<uint8>(ETWSurfaceFlags::None), Table.Parts.Num());
		for (int32 I = 0; I < Table.Parts.Num(); ++I)
		{
			const FString Name(Table.Parts[I].Name);
			if (Name.Contains(TEXT("Ladder")) || Name.Contains(TEXT("Rail")) || Name.Contains(TEXT("Leg")) || Name.StartsWith(TEXT("Upper")) || Name.StartsWith(TEXT("Lower")))
			{
				PartFlags[I] = static_cast<uint8>(ETWSurfaceFlags::Climb);
			}
			if (Name.StartsWith(TEXT("Valve")))
			{
				PartFlags[I] = static_cast<uint8>(ETWSurfaceFlags::Enemy | ETWSurfaceFlags::NoWallRun);
			}
		}

		// フック金具。名前で付いている部品を見分ける (hook_jib_0 など)。それ以外は船体
		if (UTWRegistry* const Book = Registry())
		{
			for (const FTWPointDef& One : Table.Points)
			{
				const FString Name(One.Name);
				if ((!Name.StartsWith(TEXT("hook")) && !Name.StartsWith(TEXT("ring"))) || Name.EndsWith(TEXT("_local")))
				{
					continue;
				}
				int32 Part = Hull;
				Part = Name.Contains(TEXT("jib")) && Jib != INDEX_NONE ? Jib : Part;
				Part = Name.Contains(TEXT("claw")) && Claw != INDEX_NONE ? Claw : Part;
				Part = Name.Contains(TEXT("turret")) && Turret != INDEX_NONE ? Turret : Part;
				Book->AddHookPoint(Model->PartMesh(Part), One.P - TWEnemyMath::RestPosition(Table, Part));
			}
		}
	}

	// 運河 (X 方向) に沿った 4 つの立ち位置。船体が建物に当たるなら手前で止める
	const FVector Offsets[4] = { FVector(850.0, 220.0, 0.0), FVector(-300.0, -260.0, 0.0), FVector(-850.0, 220.0, 0.0), FVector(300.0, -260.0, 0.0) };
	const FVector High(0.0, 0.0, TWBoss_FallbackHull + 200.0);
	for (int32 I = 0; I < 4; ++I)
	{
		FTWHit Hit;
		const bool bBlocked = Query.SweepSphere(Home + High, Home + High + Offsets[I], 520.0, Hit);
		Stops[I] = Home + Offsets[I] * (bBlocked ? FMath::Max(Hit.Time - 0.15, 0.0) : 1.0);
	}
}

void ATWLockmaster::EndPlay(const EEndPlayReason::Type EndPlayReason)
{
	if (UTWRegistry* const Book = Registry())
	{
		for (const int32 Part : { Hull, Jib, Claw, Turret })
		{
			if (const UStaticMeshComponent* const Base = Model->PartMesh(Part))
			{
				Book->RemoveHookPoints(Base);
			}
		}
	}
	Super::EndPlay(EndPlayReason);
}

// ---------------------------------------------------------------------------------------------------------------------
// 位置を答える
// ---------------------------------------------------------------------------------------------------------------------

FVector ATWLockmaster::Center() const
{
	return Hull != INDEX_NONE ? PartPoint(Hull, TEXT("center")) : GetActorLocation() + FVector(0.0, 0.0, TWBoss_FallbackHull);
}

FVector ATWLockmaster::EyeAt() const
{
	const int32 Part = Turret != INDEX_NONE ? Turret : Hull;
	return Part != INDEX_NONE ? PartPoint(Part, TEXT("eye")) : Center();
}

FVector ATWLockmaster::ValveWorld(int32 Valve) const
{
	return Valve >= 0 && Valve < 3 && ValvePart[Valve] != INDEX_NONE ? Model->PartWorld(ValvePart[Valve]).TransformPosition(ValveAt[Valve]) : Center();
}

int32 ATWLockmaster::ValvesLeft() const
{
	int32 Left = 0;
	for (const double One : ValveHp)
	{
		Left += One > 0.0 ? 1 : 0;
	}
	return Left;
}

FVector ATWLockmaster::CannonMuzzle(int32 Index) const
{
	if (!Cannons.IsValidIndex(Index))
	{
		return Center() + FRotator(0.0, Yaw, 0.0).RotateVector(FVector(650.0, Index % 2 == 0 ? -300.0 : 300.0, 0.0));
	}
	return Model->PartWorld(Cannons[Index]).TransformPosition(CannonTips.IsValidIndex(Index) ? CannonTips[Index] : FVector(260.0, 0.0, 0.0));
}

bool ATWLockmaster::CannonFaces(int32 Index, const FVector& Dir) const
{
	const int32 Mount = Cannons.IsValidIndex(Index) && Def != nullptr ? Def->Model.Parts[Cannons[Index]].Parent : Hull;
	const FVector Ahead = Mount != INDEX_NONE ? Model->PartWorld(Mount).GetRotation().GetForwardVector() : FRotator(0.0, Yaw, 0.0).Vector();
	if (FVector::DotProduct(TWHorizontal(Ahead).GetSafeNormal(1e-4, FVector::ForwardVector), Dir) <= (IsPlayerAboard() ? 0.35 : -0.35))
	{
		return false;
	}
	// 弾は撃った本人の体を素通りする。舷側の足場や船体の真下にいる人へは、船体が遮るなら撃たない
	UPrimitiveComponent* const Body = Model->PartMesh(Hull);
	const FVector Muzzle = CannonMuzzle(Index);
	const double Span = FVector::Dist(Muzzle, Sense.Target) - 60.0;
	FHitResult Hit;
	return Body == nullptr || Span <= 1.0 || !Body->LineTraceComponent(Hit, Muzzle, Muzzle + Dir * Span, FCollisionQueryParams(FName(TEXT("TWCannon")), false));
}

bool ATWLockmaster::IsPlayerAboard() const
{
	const ATWPawn* const Target = Player();
	if (Target == nullptr || Hull == INDEX_NONE)
	{
		return false;
	}
	const FVector Local = Model->PartWorld(Hull).InverseTransformPosition(Target->Mover().Feet);
	return FMath::Abs(Local.X) < 900.0 && FMath::Abs(Local.Y) < 700.0 && Local.Z > -250.0 && Local.Z < 1500.0;
}

void ATWLockmaster::DescribeSurface(const UPrimitiveComponent* Component, const FVector& Normal, ETWSurface& OutSurface, uint8& OutFlags) const
{
	// 船体に「敵」の印を付けると、掴む・よじ登るができなくなる。弁だけに付ける
	OutSurface = ETWSurface::Metal;
	const int32 Part = Model->PartOf(Component);
	OutFlags = PartFlags.IsValidIndex(Part) ? PartFlags[Part] : static_cast<uint8>(ETWSurfaceFlags::None);
}

// ---------------------------------------------------------------------------------------------------------------------
// 弁
// ---------------------------------------------------------------------------------------------------------------------

int32 ATWLockmaster::ValveHitBy(const FTWDamage& Damage, UPrimitiveComponent* Component) const
{
	const int32 Part = Model->PartOf(Component);
	int32 Best = INDEX_NONE;
	double Near = 1.0e9;
	for (int32 I = 0; I < 3; ++I)
	{
		if (ValvePart[I] == INDEX_NONE || ValveHp[I] <= 0.0)
		{
			continue;
		}
		if (Part != INDEX_NONE && Part == CapPart[I])
		{
			return INDEX_NONE;                  // 蓋が受けた
		}
		const FVector At = ValveWorld(I);
		const FVector Closest = FMath::ClosestPointOnSegment(At, Damage.Point - Damage.Dir * 10.0, Damage.Point + Damage.Dir * ValveSize[I]);
		const double Off = Damage.Kind == ETWDamageKind::Blast ? FVector::Dist(At, Damage.Point) - 260.0 : FVector::Dist(At, Closest);
		const bool bOnWheel = Part == ValvePart[I] && ValvePart[I] != Hull;
		if ((bOnWheel || Off <= ValveSize[I] * 1.1) && Off < Near)
		{
			Near = Off;
			Best = I;
		}
	}
	return Best;
}

bool ATWLockmaster::IsWeakHit(const FTWDamage& Damage, UPrimitiveComponent* Component) const
{
	const int32 Valve = ValveHitBy(Damage, Component);
	return Valve != INDEX_NONE && CapOpen[Valve] > 0.5;
}

double ATWLockmaster::TakeShot(FTWDamage& Damage, UPrimitiveComponent* Component)
{
	if (!IsAlive() || !(Damage.Amount > 0.0))
	{
		return 0.0;
	}
	const int32 Valve = ValveHitBy(Damage, Component);
	if (Valve == INDEX_NONE || CapOpen[Valve] <= 0.5)
	{
		return 0.0;                             // 装甲。火花と金属音だけ
	}
	Damage.bWeak = true;
	// 弁は的として大きい。拳銃の弱点倍率をそのまま掛けると早く終わりすぎる
	const double Raw = Damage.Amount * FMath::Clamp(Damage.WeakMul, 1.0, 1.6);
	const double Dealt = FMath::Min(Raw, ValveHp[Valve]);
	ValveHp[Valve] -= Dealt;
	Flash = 1.0;
	Sound(TEXT("S_Enemy_Weak"), Damage.Point, 1.0f, 0.75f, 9000.0f);
	Hp = FMath::Max(ValveHp[0], 0.0) + FMath::Max(ValveHp[1], 0.0) + FMath::Max(ValveHp[2], 0.0);
	if (ValveHp[Valve] <= 0.01)
	{
		BreakValve(Valve, Damage);
	}
	return Dealt;
}

void ATWLockmaster::BreakValve(int32 Valve, FTWDamage& Damage)
{
	ValveHp[Valve] = 0.0;
	const int32 Left = ValvesLeft();
	const FVector At = ValveWorld(Valve);
	if (ValvePart[Valve] != Hull)
	{
		Model->SetPartVisible(ValvePart[Valve], false);
	}
	UTWRegistry* const Book = Registry();
	if (ATWVfx* const Fx = Book != nullptr ? Book->Vfx() : nullptr)
	{
		Fx->Explosion(At, 380.0f);
		Fx->Debris(At, Damage.Normal, 18, FLinearColor(0.45f, 0.3f, 0.12f, 1.0f));
		for (int32 I = 0; I < 5; ++I)
		{
			Fx->Smoke(At, FVector(Rng.Range(-300.0, 300.0), Rng.Range(-300.0, 300.0), Rng.Range(150.0, 420.0)), 90.0f, 1.6f, 0.55f, TWBoss_Steam);
		}
	}
	Sound(TEXT("S_Boss_Steam"), At, 1.0f, 1.0f, 16000.0f);
	Sound(TEXT("S_Explosion"), At, 0.9f, 0.8f, 16000.0f);
	StopAttacks();
	OpenValve = INDEX_NONE;
	OpenT = 1.2;
	if (ATWPawn* const Target = Player())
	{
		Target->Shake(0.8f);
	}
	if (ATWGameMode* const Mode = Book != nullptr ? Book->GameMode() : nullptr)
	{
		Mode->NotifyValve(Left);
	}
	if (Left <= 0)
	{
		Hp = 0.0;
		Damage.bKilled = true;
		OnKilled(Damage);
		return;
	}
	KneelLeft = TWBoss_KneelTime;
	Brain.Stagger(TWBoss_KneelTime);
}

void ATWLockmaster::TickValves(double Dt)
{
	OpenT -= Dt;
	if (OpenValve != INDEX_NONE && ValveHp[OpenValve] <= 0.0)
	{
		OpenValve = INDEX_NONE;
	}
	// 膝をついている間は、開いた弁を閉じない。登ってきた人へのごほうび
	if (OpenValve != INDEX_NONE && OpenT <= 0.0 && KneelLeft <= 0.0)
	{
		OpenValve = INDEX_NONE;
		OpenT = TWBoss_ShutTime;
	}
	else if (OpenValve == INDEX_NONE && OpenT <= 0.0 && Brain.State != ETWBrain::Dormant)
	{
		for (int32 K = 0; K < 3; ++K)
		{
			Turn = (Turn + 1) % 3;
			if (ValveHp[Turn] > 0.0)
			{
				OpenValve = Turn;
				OpenT = TWBoss_OpenTime;
				Sound(TEXT("S_Boss_Steam"), ValveWorld(Turn), 0.8f, 1.25f, 12000.0f);
				break;
			}
		}
	}

	GlowT -= Dt;
	LeakT -= Dt;
	const bool bGlow = GlowT <= 0.0;
	const bool bLeak = LeakT <= 0.0;
	GlowT = bGlow ? 0.12 : GlowT;
	LeakT = bLeak ? 0.2 : LeakT;
	UTWRegistry* const Book = Registry();
	ATWVfx* const Fx = Book != nullptr ? Book->Vfx() : nullptr;
	for (int32 I = 0; I < 3; ++I)
	{
		const bool bBroken = ValveHp[I] <= 0.0;
		CapOpen[I] = TWEnemyMath::Approach(CapOpen[I], bBroken || I == OpenValve ? 1.0 : 0.0, Dt * (bBroken ? 3.0 : 1.1));
		if (CapPart[I] != INDEX_NONE && Def != nullptr)
		{
			const FTWPartDef& Cap = Def->Model.Parts[CapPart[I]];
			// 閉じた姿が 0。可動範囲の遠い端まで開く
			const double Wide = FMath::Abs(Cap.Max) >= FMath::Abs(Cap.Min) ? Cap.Max : Cap.Min;
			Model->SetMotion(CapPart[I], Wide * TWEnemyMath::Smooth(CapOpen[I]));
		}
		if (Fx == nullptr)
		{
			continue;
		}
		if (!bBroken && CapOpen[I] > 0.5 && bGlow)
		{
			Fx->Glow(ValveWorld(I), static_cast<float>(ValveSize[I] * 1.8), 0.2f, FLinearColor(TWBoss_ValveGlow.R, TWBoss_ValveGlow.G, TWBoss_ValveGlow.B, 0.45f));
		}
		if (bBroken && bLeak)
		{
			Fx->Smoke(ValveWorld(I), FVector(Rng.Range(-70.0, 70.0), Rng.Range(-70.0, 70.0), 260.0), 55.0f, 1.3f, 0.4f, TWBoss_Steam);
		}
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 歩く
// ---------------------------------------------------------------------------------------------------------------------

void ATWLockmaster::Walk(double Dt)
{
	const FVector Now = GetActorLocation();
	const bool bHeld = KneelLeft > 0.0 || Kneel > 0.05 || SteamT > 0.0 || StompT > 0.0 || SwingT >= 0.0 || Attack == TWBoss_Stomp || Brain.State == ETWBrain::Dormant || Brain.State == ETWBrain::Alert;
	FVector Wish = FVector::ZeroVector;
	if (!bHeld)
	{
		const FVector To = TWHorizontal(Stops[StopAt] - Now);
		if (To.Size() < 60.0)
		{
			RestT -= Dt;
			if (RestT <= 0.0)
			{
				RestT = Rng.Range(4.0, 8.0);
				StopAt = (StopAt + 1) % 4;
			}
		}
		else
		{
			Wish = To.GetSafeNormal() * FMath::Min(Brain.Cfg.Speed, To.Size() * 0.8);
		}
	}
	Velocity += (Wish - Velocity) * TWExpAlpha(1.4, Dt);
	Velocity.Z = 0.0;

	// 大きく外れたときだけ向き直る。乗っている人を振り回さない
	const ATWPawn* const Target = Player();
	if (Target != nullptr && !bHeld && !IsPlayerAboard())
	{
		const double Off = TWEnemyMath::DeltaDeg(Yaw, TWEnemyMath::YawOf(Target->Chest() - Now));
		if (FMath::Abs(Off) > 30.0)
		{
			Yaw += FMath::Clamp(Off, -6.0 * Dt, 6.0 * Dt);
		}
	}
	const FQuat Body = FRotator(0.0, Yaw, 0.0).Quaternion();
	if (Gait.Feet.Num() > 0)
	{
		double Z = GroundZ;
		FVector Slant = FVector::UpVector;
		Gait.BodyPose(Body, Z, Slant);
		GroundZ += (FMath::Clamp(Z, Stops[0].Z - 900.0, Stops[0].Z + 500.0) - GroundZ) * TWExpAlpha(2.0, Dt);
		Tilt = (Tilt + (FVector(Slant.X * 0.25, Slant.Y * 0.25, 1.0).GetSafeNormal() - Tilt) * TWExpAlpha(1.5, Dt)).GetSafeNormal(1e-4, FVector::UpVector);
	}
	FVector Next = Now + Velocity * Dt;
	Next.Z = GroundZ;
	SetActorLocationAndRotation(Next, Body);
}

FVector ATWLockmaster::SteamAt(const FTWFoot& Foot)
{
	// 足は水の底にある。湯気は水面から上がる
	return FVector(Foot.Pos.X, Foot.Pos.Y, FMath::Max(Foot.Pos.Z, TWBoss_WaterZ) + 60.0);
}

void ATWLockmaster::FootSteps()
{
	UTWRegistry* const Book = Registry();
	ATWVfx* const Fx = Book != nullptr ? Book->Vfx() : nullptr;
	ATWPawn* const Target = Player();
	for (int32 I = 0; I < Gait.Feet.Num(); ++I)
	{
		if ((Gait.Planted & (1 << I)) == 0)
		{
			continue;
		}
		const FVector At = Gait.Feet[I].Pos;
		Sound(TEXT("S_Boss_Step"), At, 1.0f, 1.0f, 20000.0f);
		if (Fx != nullptr)
		{
			if (At.Z < TWBoss_WaterZ)
			{
				Fx->Splash(FVector(At.X, At.Y, TWBoss_WaterZ), 520.0f);
			}
			else
			{
				Fx->Ring(At, FVector::UpVector, 330.0f, 0.7f, FLinearColor(TWBoss_Dust.R, TWBoss_Dust.G, TWBoss_Dust.B, 0.5f));
			}
		}
		if (Target == nullptr || Target->IsDead())
		{
			continue;
		}
		const FVector Off = Target->Mover().Feet - At;
		if (Off.Size() < 3000.0)
		{
			Target->Shake(static_cast<float>(0.45 * (1.0 - Off.Size() / 3000.0)));
		}
		if (Off.Size2D() < 230.0 && FMath::Abs(Off.Z) < 220.0)
		{
			Shove(TWHorizontal(Off).GetSafeNormal(1e-3, FVector::ForwardVector) * 700.0 + FVector(0.0, 0.0, 380.0), 20.0, At);
		}
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 攻撃。頭脳の「狙う」が予告、「連射」に入った瞬間が実行
// ---------------------------------------------------------------------------------------------------------------------

void ATWLockmaster::Shove(const FVector& V, double Amount, const FVector& From)
{
	ATWPawn* const Target = Player();
	if (Target != nullptr && !Target->IsDead())
	{
		for (int32 I = 0; I < 2; ++I)
		{
			Target->Mover().ReleaseHook(I);
		}
		Target->Mover().Launch(V, true);
		Target->Hurt(Amount * DamageScale(), From);
	}
}

int32 ATWLockmaster::SwingPart() const
{
	// 縦軸で回る方を使う。腕木が上下にしか動かない模型では、砲塔ごと回る
	for (const int32 Part : { Jib, Turret })
	{
		if (Def != nullptr && Def->Model.Parts.IsValidIndex(Part) && Def->Model.Parts[Part].Motion == ETWMotion::Rotate && FMath::Abs(Def->Model.Parts[Part].Axis.Z) > 0.7)
		{
			return Part;
		}
	}
	return INDEX_NONE;
}

bool ATWLockmaster::JibReaches(const FVector& Feet) const
{
	const int32 Arm = SwingPart();
	if (Arm == INDEX_NONE || Jib == INDEX_NONE)
	{
		return false;
	}
	const FVector Root = Model->PartWorld(Jib).GetLocation();
	const FVector Tip = Claw != INDEX_NONE ? Model->PartWorld(Claw).GetLocation() : Model->PartWorld(Jib).TransformPosition(FVector(1800.0, 0.0, 0.0));
	const double Length = FVector::Dist(Root, Tip);
	const double Flat = FMath::Max(FVector::DistXY(Feet, Model->PartWorld(Arm).GetLocation()) - FVector::DistXY(Root, Model->PartWorld(Arm).GetLocation()), 60.0);
	if (Flat > Length + 100.0)
	{
		return false;
	}
	// 頭の高さへ、腕木の上げ下げの範囲で届くか
	const double Rise = Feet.Z + TWBoss_ArmHeight - Root.Z;
	double Can = 0.0;
	const FTWPartDef& Boom = Def->Model.Parts[Jib];
	if (Jib != Arm && Boom.Motion == ETWMotion::Rotate && FMath::Abs(Boom.Axis.Y) > 0.7)
	{
		const double Up = Boom.Axis.Y > 0.0 ? -1.0 : 1.0;
		const double Low = FMath::Max(FMath::Min(Boom.Min * Up, Boom.Max * Up), TWBoss_ArmDown);
		const double High = FMath::Min(FMath::Max(Boom.Min * Up, Boom.Max * Up), TWBoss_ArmUp);
		Can = Flat * FMath::Tan(FMath::DegreesToRadians(FMath::Clamp(FMath::RadiansToDegrees(FMath::Atan2(Rise, Flat)), FMath::Min(Low, High), High)));
	}
	return FMath::Abs(Rise - Can) < 50.0;
}

void ATWLockmaster::SetJibSolid(bool bSolid)
{
	// 振り回す間は足場でなくす。速すぎる物体は人を壁へ押し込む
	bJibSolid = bSolid;
	for (const int32 Part : { Jib, Claw })
	{
		if (UStaticMeshComponent* const Arm = Model->PartMesh(Part))
		{
			Arm->SetCollisionEnabled(bSolid ? ECollisionEnabled::QueryOnly : ECollisionEnabled::NoCollision);
		}
	}
}

void ATWLockmaster::StopAttacks()
{
	if (!bJibSolid)
	{
		SetJibSolid(true);
	}
	SwingT = -1.0;
	SteamT = 0.0;
	StompT = 0.0;
	Attack = TWBoss_Salvo;
}

void ATWLockmaster::PickAttack()
{
	Attack = TWBoss_Salvo;
	const ATWPawn* const Target = Player();
	if (Target == nullptr)
	{
		return;
	}
	// 運河の底に立つので、通りの人でも足より 7 m 高い。高さは船体から下へ測る
	const FVector Feet = Target->Mover().Feet;
	const bool bAboard = IsPlayerAboard();
	const bool bLow = !bAboard && Feet.Z < Center().Z - 400.0;
	double Near = 1.0e9;
	for (const FTWFoot& Foot : Gait.Feet)
	{
		Near = FMath::Min(Near, FVector::DistXY(Foot.Pos, Feet));
	}
	// 同じ技を続けない。届かない技は選ばない
	++Beat;
	if (Beat % 2 == 1 && JibReaches(Feet))
	{
		Attack = TWBoss_Sweep;
	}
	else if (Beat % 2 == 1 && bLow && Near < TWBoss_SteamReach + 150.0)
	{
		Attack = TWBoss_Vent;
	}
	else if (Beat % 3 == 0 && bLow && Near < TWBoss_StompRadius * 0.9)
	{
		Attack = TWBoss_Stomp;
	}

	switch (Attack)
	{
	case TWBoss_Sweep:
	{
		Sound(TEXT("S_Boss_Horn"), Center(), 0.9f, 1.3f, 22000.0f);
		const FTWPartDef& Arm = Def->Model.Parts[SwingPart()];
		const double Cur = Model->Motion(SwingPart());
		if (Arm.Max - Arm.Min >= 359.9)
		{
			// 予告では振る向きと逆へ引く
			SwingSign = Rng.Unit() < 0.5 ? 1.0 : -1.0;
			SwingFrom = Cur - SwingSign * 16.0;
		}
		else
		{
			// 端のある軸では、近い端まで引いて遠い端へ振り切る
			SwingSign = Cur - Arm.Min < Arm.Max - Cur ? 1.0 : -1.0;
			SwingFrom = SwingSign > 0.0 ? Arm.Min : Arm.Max;
		}
		break;
	}
	case TWBoss_Vent:
		Sound(TEXT("S_Steam"), GetActorLocation(), 1.0f, 0.7f, 9000.0f);
		break;
	case TWBoss_Stomp:
		Sound(TEXT("S_Boss_Horn"), Center(), 0.7f, 0.8f, 22000.0f);
		break;
	default:
		break;
	}
}

void ATWLockmaster::StartAttack()
{
	switch (Attack)
	{
	case TWBoss_Sweep:
	{
		const FTWPartDef& Arm = Def->Model.Parts[SwingPart()];
		SwingT = 0.0;
		bSwingHit = false;
		SwingFrom = Model->Motion(SwingPart());
		SwingTo = Arm.Max - Arm.Min >= 359.9 ? SwingFrom + SwingSign * 330.0 : (SwingSign > 0.0 ? Arm.Max : Arm.Min);
		SetJibSolid(false);
		Sound(TEXT("S_Boss_Steam"), Center(), 0.8f, 0.7f, 16000.0f);
		break;
	}
	case TWBoss_Vent:
		SteamT = TWBoss_SteamTime;
		SteamTick = 0.0;
		Sound(TEXT("S_Boss_Steam"), GetActorLocation(), 1.0f, 1.0f, 16000.0f);
		break;
	case TWBoss_Stomp:
	{
		StompT = TWBoss_StompTime;
		bStompHit = false;
		StompAt = GetActorLocation();
		const ATWPawn* const Target = Player();
		const FVector Near = Target != nullptr ? Target->Mover().Feet : StompAt;
		double Best = 1.0e12;
		for (const FTWFoot& Foot : Gait.Feet)
		{
			const double Off = FVector::DistSquared(Foot.Pos, Near);
			if (Off < Best)
			{
				Best = Off;
				StompAt = Foot.Pos;
			}
		}
		if (StompAt.Z < TWBoss_WaterZ)
		{
			StompAt.Z = TWBoss_WaterZ;
		}
		// 衝撃は岸を伝わる。輪は相手の立つ高さに描き、当たりも同じ高さで見る
		if (Target != nullptr && !IsPlayerAboard() && Near.Z > StompAt.Z - 300.0 && Near.Z < StompAt.Z + 800.0)
		{
			StompAt.Z = Near.Z;
		}
		Sound(TEXT("S_Boss_Step"), StompAt, 1.0f, 0.7f, 24000.0f);
		Sound(TEXT("S_Explosion"), StompAt, 0.6f, 0.6f, 16000.0f);
		UTWRegistry* const Book = Registry();
		if (ATWVfx* const Fx = Book != nullptr ? Book->Vfx() : nullptr)
		{
			Fx->Ring(StompAt + FVector(0.0, 0.0, 12.0), FVector::UpVector, static_cast<float>(TWBoss_StompRadius / TWBoss_RingFront), static_cast<float>(TWBoss_StompTime), FLinearColor(1.0f, 0.62f, 0.3f, 0.9f));
			for (int32 I = 0; I < 8; ++I)
			{
				const FVector Dir = FVector(FMath::Cos(I * UE_DOUBLE_PI / 4.0), FMath::Sin(I * UE_DOUBLE_PI / 4.0), 0.0);
				Fx->Smoke(StompAt + Dir * 170.0 + FVector(0.0, 0.0, 40.0), Dir * 700.0, 90.0f, 1.2f, 0.45f, TWBoss_Dust);
			}
		}
		if (ATWPawn* const Pawn = Player())
		{
			Pawn->Shake(0.7f);
		}
		break;
	}
	default:
		break;
	}
}

void ATWLockmaster::TickAttacks(double Dt)
{
	const ETWBrain Now = Brain.State;
	if (Now != LastState)
	{
		if (Now == ETWBrain::Alert)
		{
			Sound(TEXT("S_Boss_Horn"), Center(), 1.0f, 1.0f, 30000.0f);
		}
		if (Now == ETWBrain::Aim)
		{
			PickAttack();
		}
		if (Now == ETWBrain::Burst)
		{
			StartAttack();
		}
		LastState = Now;
	}
	const bool bTell = Now == ETWBrain::Aim;
	// 予告の引きは毎秒 110 度で、振りの平均より速い。引く間も当たりを消す
	const bool bWhip = SwingT >= 0.0 || (bTell && Attack == TWBoss_Sweep);
	if (bWhip == bJibSolid)
	{
		SetJibSolid(!bWhip);
	}
	ATWPawn* const Target = Player();
	const bool bPrey = Target != nullptr && !Target->IsDead();
	UTWRegistry* const Book = Registry();
	ATWVfx* const Fx = Book != nullptr ? Book->Vfx() : nullptr;

	// --- 砲。撃たない間もゆっくり相手を追う
	const FVector Look = Intent.LookAt - Center();
	if (SwingT < 0.0 && !(bTell && Attack == TWBoss_Sweep) && KneelLeft <= 0.0 && Now != ETWBrain::Dormant)
	{
		AimPart(Turret, Look, 40.0, Dt);
	}
	for (int32 I = 0; I < Cannons.Num(); ++I)
	{
		AimPart(Cannons[I], Intent.LookAt - Model->PartWorld(Cannons[I]).GetLocation(), 55.0, Dt);
	}
	if (Attack == TWBoss_Salvo && Now != ETWBrain::Stagger)
	{
		TickCharge(CannonMuzzle(CannonAt), Dt, 150.0f);
		const FVector Muzzle = CannonMuzzle(CannonAt);
		// 甲板に乗った人を、自分の船体ごしには撃たない
		if (Intent.bFire && Def != nullptr && CannonFaces(CannonAt, AimFrom(Muzzle)))
		{
			FireBolt(Muzzle, AimFrom(Muzzle), Brain.Cfg.BoltSpeed, Def->BoltDamage);
			CannonAt = (CannonAt + 1) % FMath::Max(Cannons.Num(), 2);
		}
	}
	else
	{
		GlowBoost = TWEnemyMath::Approach(GlowBoost, 0.0, Dt * 3.0);
	}

	// --- 腕木の横なぎ
	if (bTell && Attack == TWBoss_Sweep && SwingPart() != INDEX_NONE)
	{
		const FTWPartDef& Arm = Def->Model.Parts[SwingPart()];
		const double Cur = Model->Motion(SwingPart());
		Model->SetMotion(SwingPart(), Arm.Max - Arm.Min >= 359.9 ? TWEnemyMath::ApproachDeg(Cur, SwingFrom, 30.0 * Dt) : TWEnemyMath::Approach(Cur, SwingFrom, 110.0 * Dt));
	}
	// 予告のうちに腕木を相手の頭の高さへ合わせる。振り始めたら変えない。しゃがめば避けられる
	if (Jib != INDEX_NONE && Jib != SwingPart())
	{
		if (bTell && Attack == TWBoss_Sweep && bPrey)
		{
			const FVector Root = Model->PartWorld(Jib).GetLocation();
			const FVector Feet = Target->Mover().Feet;
			const double Flat = FMath::Max(FVector::DistXY(Feet, Model->PartWorld(SwingPart()).GetLocation()) - FVector::DistXY(Root, Model->PartWorld(SwingPart()).GetLocation()), 60.0);
			const FVector Along = Model->PartWorld(SwingPart()).GetRotation().GetForwardVector();
			AimPart(Jib, TWHorizontal(Along).GetSafeNormal(1e-4, FVector::ForwardVector) * Flat + FVector(0.0, 0.0, FMath::Clamp(Feet.Z + TWBoss_ArmHeight - Root.Z, Flat * FMath::Tan(FMath::DegreesToRadians(TWBoss_ArmDown)), Flat * FMath::Tan(FMath::DegreesToRadians(TWBoss_ArmUp)))), 60.0, Dt);
		}
		else if (SwingT < 0.0 && Def != nullptr && Def->Model.Parts[Jib].Motion == ETWMotion::Rotate)
		{
			Model->SetMotion(Jib, TWEnemyMath::Approach(Model->Motion(Jib), FMath::Clamp(0.0, Def->Model.Parts[Jib].Min, Def->Model.Parts[Jib].Max), 14.0 * Dt));
		}
	}
	if (SwingT >= 0.0)
	{
		SwingT += Dt / TWBoss_SwingTime;
		const int32 Arm = SwingPart();
		Model->SetMotion(Arm, FMath::Lerp(SwingFrom, SwingTo, TWEnemyMath::Smooth(SwingT)));
		if (bPrey && !bSwingHit && SwingT < 0.95)
		{
			const FVector Pivot = Model->PartWorld(Jib != INDEX_NONE ? Jib : Arm).GetLocation();
			const FVector Tip = Claw != INDEX_NONE ? Model->PartWorld(Claw).GetLocation() : Model->PartWorld(Jib).TransformPosition(FVector(1800.0, 0.0, 0.0));
			if (Target->SegmentHitsBody(Pivot, Tip, TWBoss_ArmRadius) || Target->SegmentHitsBody(Tip, Tip - FVector(0.0, 0.0, 200.0), 110.0))
			{
				bSwingHit = true;
				const double Way = SwingSign * (Def != nullptr && Def->Model.Parts[Arm].Axis.Z < 0.0 ? -1.0 : 1.0);
				const FVector Out = TWHorizontal(Target->Chest() - Pivot).GetSafeNormal(1e-3, FVector::ForwardVector);
				const FVector Side = FVector::CrossProduct(FVector::UpVector, Out) * Way;
				Shove(Side * 1050.0 + Out * 260.0 + FVector(0.0, 0.0, 420.0), 22.0, Pivot);
			}
			else if (Target->SegmentHitsBody(Pivot, Tip, TWBoss_ArmRadius + 90.0))
			{
				Target->Graze(Tip);             // 速く動いてかわしたときだけ「間一髪」になる
			}
		}
		if (SwingT >= 1.0)
		{
			SwingT = -1.0;
			SetJibSolid(true);
			Attack = TWBoss_Salvo;
		}
	}

	// --- 足元の蒸気
	if ((bTell && Attack == TWBoss_Vent) || SteamT > 0.0)
	{
		SteamT -= bTell ? 0.0 : Dt;
		SteamTick -= Dt;
		if (SteamTick <= 0.0)
		{
			SteamTick = bTell ? 0.22 : 0.09;
			for (const FTWFoot& Foot : Gait.Feet)
			{
				if (Fx != nullptr)
				{
					const FVector Dir(Rng.Range(-1.0, 1.0), Rng.Range(-1.0, 1.0), Rng.Range(0.1, 0.7));
					Fx->Smoke(SteamAt(Foot) + Dir * (bTell ? 80.0 : 260.0), Dir * (bTell ? 120.0 : 620.0), bTell ? 40.0f : 130.0f, bTell ? 0.7f : 1.1f, bTell ? 0.3f : 0.5f, TWBoss_Steam);
				}
			}
		}
		ScaldT = FMath::Max(0.0, ScaldT - Dt);
		if (!bTell && bPrey && ScaldT <= 0.0)
		{
			for (const FTWFoot& Foot : Gait.Feet)
			{
				const FVector Off = Target->Mover().Feet - SteamAt(Foot);
				if (Off.Size2D() < TWBoss_SteamReach && Off.Z > -260.0 && Off.Z < 620.0)
				{
					// 押し出すだけで、フックは外さない。逃げ道を残す
					ScaldT = 0.4;
					Target->Mover().Launch(TWHorizontal(Off).GetSafeNormal(1e-3, FVector::ForwardVector) * 420.0 + FVector(0.0, 0.0, 160.0), false);
					Target->Hurt(8.0 * DamageScale(), Foot.Pos);
					break;
				}
			}
		}
		if (SteamT <= 0.0 && !bTell)
		{
			SteamT = 0.0;
			Attack = TWBoss_Salvo;
		}
	}

	// --- 踏みつけの輪。跳べば避けられる
	if (StompT > 0.0)
	{
		StompT -= Dt;
		const double Radius = TWBoss_StompRadius * (0.1 + 0.9 * (1.0 - StompT / TWBoss_StompTime));
		if (bPrey && !bStompHit && Target->Mover().IsGrounded() && !IsPlayerAboard())
		{
			const FVector Off = Target->Mover().Feet - StompAt;
			if (FMath::Abs(Off.Size2D() - Radius) < 110.0 && FMath::Abs(Off.Z) < 180.0)
			{
				bStompHit = true;
				Shove(TWHorizontal(Off).GetSafeNormal(1e-3, FVector::ForwardVector) * 320.0 + FVector(0.0, 0.0, 560.0), 16.0, StompAt);
			}
		}
		if (StompT <= 0.0)
		{
			StompT = 0.0;
			Attack = TWBoss_Salvo;
		}
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 姿勢
// ---------------------------------------------------------------------------------------------------------------------

void ATWLockmaster::PoseBody(double Dt)
{
	if (KneelLeft > 0.0)
	{
		KneelLeft -= Dt;
	}
	Kneel = TWEnemyMath::Approach(Kneel, KneelLeft > 0.0 ? 1.0 : 0.0, Dt / TWBoss_KneelEase);
	// 踏みつけ: 伸び上がって予告し、落とす
	double Stance = 0.0;
	if (Attack == TWBoss_Stomp)
	{
		Stance = Brain.State == ETWBrain::Aim ? -170.0 * TWEnemyMath::Smooth(Intent.Charge01) : 210.0 * FMath::Clamp(StompT / TWBoss_StompTime, 0.0, 1.0);
	}
	const double Goal = TWBoss_KneelDrop * TWEnemyMath::Smooth(Kneel) + Stance;
	// 沈む速さには上限を付ける。甲板の人が置いていかれない
	Drop = TWEnemyMath::Approach(Drop, Goal, (IsPlayerAboard() ? 500.0 : 900.0) * Dt);
	if (Hull != INDEX_NONE && Def != nullptr)
	{
		const FQuat Slant = FQuat::FindBetweenNormals(FVector::UpVector, GetActorQuat().UnrotateVector(Tilt).GetSafeNormal(1e-4, FVector::UpVector));
		Model->SetPartRelative(Hull, FTransform(Slant, Def->Model.Parts[Hull].Attach - FVector(0.0, 0.0, Drop)));
	}
	Legs.Pose(*Model, Gait, GetActorQuat());
}

void ATWLockmaster::TickAlive(double Dt)
{
	if (!bInit)
	{
		bInit = true;
		Legs.Init(*Model, Def != nullptr ? Def->Scale : 1.0, Gait);
		Gait.StepDistance = 340.0;
		Gait.StepTime = 1.15;
		Gait.StepHeight = 150.0;
		Gait.Lead = 0.5;
		Gait.Reset(GetActorLocation(), GetActorQuat());
	}
	TickValves(Dt);
	Walk(Dt);
	Gait.Tick(Dt, GetActorLocation(), GetActorQuat(), Velocity, 1000.0, Query);
	PoseBody(Dt);
	TickAttacks(Dt);
	FootSteps();
	if (IsValid(Loop))
	{
		const double Pace = FMath::Clamp(Velocity.Size() / 260.0, 0.0, 1.0);
		Loop->SetVolumeMultiplier(static_cast<float>(0.35 + 0.5 * Pace));
		Loop->SetPitchMultiplier(static_cast<float>(0.55 + 0.15 * Pace) * Tempo());
	}
}

void ATWLockmaster::OnKilled(const FTWDamage& Damage)
{
	StopAttacks();
	KneelLeft = 0.0;
	SinkT = 0.0;
	Velocity = FVector::ZeroVector;
	Super::OnKilled(Damage);
	Sound(TEXT("S_Boss_Death"), Center(), 1.0f, 1.0f, 40000.0f);
}

void ATWLockmaster::TickDead(double Dt)
{
	// 残骸は進行役が片付けるまで残す(基底の時間切れは使わない)
	DeadTime += Dt;
	if (SinkT > 1.3)
	{
		return;
	}
	SinkT += Dt / TWBoss_SinkTime;
	const double S = TWEnemyMath::Smooth(SinkT);
	const double Depth = Hull != INDEX_NONE && Def != nullptr ? FMath::Max(Def->Model.Parts[Hull].Attach.Z - 260.0, 300.0) : 1200.0;
	Drop = FMath::Max(Drop, Depth * S);
	if (Hull != INDEX_NONE && Def != nullptr)
	{
		const double Shudder = SinkT < 1.0 ? FMath::Sin(DeadTime * 31.0) * 3.0 * (1.0 - SinkT) : 0.0;
		Model->SetPartRelative(Hull, FTransform(FRotator(-7.0 * S, 0.0, 11.0 * S).Quaternion(), Def->Model.Parts[Hull].Attach - FVector(0.0, 0.0, Drop + Shudder)));
	}
	Legs.Pose(*Model, Gait, GetActorQuat());

	BlastT -= Dt;
	if (BlastT > 0.7)
	{
		BlastT = 0.2;
	}
	if (BlastT > 0.0 || SinkT >= 1.0 || Hull == INDEX_NONE)
	{
		return;
	}
	BlastT = Rng.Range(0.35, 0.65);
	++Blasts;
	const FVector At = Model->PartWorld(Hull).TransformPosition(FVector(Rng.Range(-550.0, 550.0), Rng.Range(-380.0, 380.0), Rng.Range(-150.0, 450.0)));
	Sound(TEXT("S_Explosion"), At, 0.8f, static_cast<float>(Rng.Range(0.65, 1.0)), 18000.0f);
	UTWRegistry* const Book = Registry();
	if (ATWVfx* const Fx = Book != nullptr ? Book->Vfx() : nullptr)
	{
		// 見せるだけの爆発。勝った人を巻き込まない
		Fx->Explosion(At, static_cast<float>(Rng.Range(220.0, 420.0)));
		Fx->Smoke(At, FVector(0.0, 0.0, 300.0), 150.0f, 2.2f, 0.5f, FLinearColor(0.09f, 0.09f, 0.1f, 1.0f));
		if (Blasts % 2 == 0)
		{
			const FVector Side = GetActorLocation() + FRotator(0.0, Rng.Range(0.0, 360.0), 0.0).RotateVector(FVector(Rng.Range(300.0, 800.0), 0.0, 0.0));
			Fx->Splash(FVector(Side.X, Side.Y, TWBoss_WaterZ), 480.0f);
		}
	}
}
