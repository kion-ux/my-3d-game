// ナイフの斬り・突き・投げ。刃の通り道を掃引して、速い振りでもすり抜けさせない
#include "Weapons/TWBlade.h"

#include "CollisionQueryParams.h"
#include "CollisionShape.h"
#include "Components/StaticMeshComponent.h"
#include "Core/TWMover.h"
#include "Enemies/TWEnemy.h"
#include "Engine/HitResult.h"
#include "Engine/World.h"
#include "Player/TWHand.h"
#include "Player/TWPawn.h"
#include "Systems/TWAssets.h"
#include "Systems/TWModel.h"
#include "Systems/TWRegistry.h"
#include "Systems/TWSfx.h"
#include "TideWall.h"

namespace TWBladeTune
{
	constexpr double SameTarget = 0.24;          // 同じ相手に続けて入る間隔 (s)
	constexpr double WallGap = 0.35;
	constexpr double ThrowFrom = 350.0;
	constexpr double ThrowGain = 2.1;            // 腕だけの投げは実際より遅く出るので補う
	constexpr double ThrowMin = 1200.0;
	constexpr double ThrowMax = 2800.0;
	constexpr double TurnLength = 420.0;         // 1 回転で進む距離
	constexpr double AssistDeg = 6.0;
	constexpr double AssistRange = 4000.0;
	constexpr double StuckTime = 4.0;
	constexpr double MaxFlight = 2.6;
}

namespace
{
	/** 当たって反応する相手か。アクターかコンポーネントのどちらかが実装している */
	bool TWBlade_IsTarget(const FHitResult& Hit)
	{
		return Cast<ITWShootable>(Hit.GetActor()) != nullptr || Cast<ITWShootable>(Hit.GetComponent()) != nullptr;
	}
}

ATWBlade::ATWBlade()
{
	Model = CreateDefaultSubobject<UTWModel>(TEXT("Model"));
	Model->SetupAttachment(Body);
	bLanyard = true;
}

void ATWBlade::Setup(FName Id)
{
	ItemId = Id;
	Def = TWFindWeapon(Id);
	if (!Def)
	{
		UE_LOG(LogTideWall, Warning, TEXT("刃物 %s の定義がありません"), *Id.ToString());
		return;
	}
	Model->Build(&Def->Model, ETWModelCollision::None);
	const bool bMesh = Def->Model.Parts.Num() > 0 && *Def->Model.Parts[0].Mesh;
	SetBody(bMesh ? TWAssets::Mesh(Def->Model.Parts[0].Mesh) : nullptr, false, 0.4f);
}

FVector ATWBlade::DefPoint(const TCHAR* Name, const FVector& Fallback) const
{
	FVector Out = Fallback;
	return Def && Def->Model.FindPoint(Name, Out) ? Out : Fallback;
}

uint32 ATWBlade::PlayerStyle() const
{
	const UTWRegistry* Registry = UTWRegistry::Get(this);
	const ATWPawn* Player = Registry ? Registry->Player.Get() : nullptr;
	return Player ? Player->StyleNow() : 0u;
}

void ATWBlade::Tick(float DeltaSeconds)
{
	const double Dt = DeltaSeconds;
	for (FCut& Cut : Cuts)
	{
		Cut.Left -= Dt;
	}
	Cuts.RemoveAll([](const FCut& Cut) { return Cut.Left <= 0.0; });
	WallCooldown = FMath::Max(WallCooldown - Dt, 0.0);
	Super::Tick(DeltaSeconds);
	if (!Def)
	{
		return;
	}
	if (State == ETWItemState::Held)
	{
		Sweep(Dt);
	}
	else if (State == ETWItemState::Flying && bThrown && !IsReturning())
	{
		Fly(Dt);
	}
}

void ATWBlade::OnGrabbed(UTWHand& Hand)
{
	Hand.SetPose(ETWHandPose::Fist);
	PrevEdge.Reset();
	Tip.Reset();
	bThrown = false;
	bSwinging = false;
	ReturnDelay = 1.1;
}

/** 前フレームからの刃の通り道に触れた物を斬る */
void ATWBlade::Sweep(double Dt)
{
	UWorld* World = GetWorld();
	UTWRegistry* Registry = UTWRegistry::Get(this);
	UTWHand* Hand = Main.Get();
	if (!World || !Registry || !Hand)
	{
		return;
	}
	if (Hand->IsMotionCut())
	{
		PrevEdge.Reset();                        // 1 段回った・瞬間移動した分は振りに数えない
		Tip.Reset();
	}
	const FTransform Now = GetActorTransform();
	const FVector TipLocal = DefPoint(TEXT("tip"), FVector(4.0, 0.0, 14.0));
	const FVector BladeDir = Now.TransformVectorNoScale(DefPoint(TEXT("blade_dir"), FVector::UpVector));
	const FVector EdgeDir = Now.TransformVectorNoScale(DefPoint(TEXT("edge_dir"), FVector::ForwardVector));
	Tip.Push(Dt, Now.TransformPosition(TipLocal), Now.GetRotation());

	const int32 Num = Def->Edge.Num() + 1;       // 最後の 1 点は切っ先
	const bool bFirst = PrevEdge.Num() != Num;
	if (bFirst)
	{
		PrevEdge.SetNum(Num);
	}
	const ATWPawn* Pawn = Hand->Pawn();
	const FVector Carry = Pawn ? Pawn->Mover().Velocity : FVector::ZeroVector;
	const FVector Velocity = Tip.Velocity(0.06);
	const FVector Swing = Tip.Count >= 2 ? Velocity - Carry : FVector::ZeroVector;     // 走りながら抜いた瞬間を振りと間違えない
	const double Speed = Swing.Size();
	if (Speed > 460.0 && !bSwinging)
	{
		bSwinging = true;
		if (UTWSfx* Sound = Sfx())
		{
			Sound->Play(TEXT("S_Knife_Swing"), Now.GetLocation(), static_cast<float>(FMath::Clamp(Speed / 1400.0, 0.25, 0.7)), 1.0f, 1500.0f);
		}
	}
	else if (Speed < 220.0)
	{
		bSwinging = false;
	}

	FCollisionObjectQueryParams Objects;
	Objects.AddObjectTypesToQuery(TWChannel::Static);
	Objects.AddObjectTypesToQuery(TWChannel::Moving);
	Objects.AddObjectTypesToQuery(TWChannel::Enemy);
	FCollisionQueryParams Params(FName(TEXT("TWBlade")), false, this);
	if (Pawn)
	{
		Params.AddIgnoredActor(Pawn);
	}
	const bool bLive = !bFirst && Pawn && !Pawn->IsDead() && FMath::Max(Speed, Velocity.Size()) > 215.0;
	bool bWall = false;
	FHitResult Wall;
	bool bDone = false;
	for (int32 Index = 0; Index < Num; ++Index)
	{
		const FVector At = Now.TransformPosition(Def->Edge.IsValidIndex(Index) ? Def->Edge[Index] : TipLocal);
		const FVector From = PrevEdge[Index];
		PrevEdge[Index] = At;
		FHitResult Hit;
		if (!bLive || bDone || !World->SweepSingleByObjectType(Hit, From, At, FQuat::Identity, Objects, FCollisionShape::MakeSphere(2.0f), Params))
		{
			continue;
		}
		AActor* Struck = Hit.GetActor();
		if (!TWBlade_IsTarget(Hit))
		{
			if (!bWall)
			{
				bWall = true;
				Wall = Hit;
			}
			continue;
		}
		if (Cuts.ContainsByPredicate([Struck](const FCut& Cut) { return Cut.Who.Get() == Struck; }))
		{
			continue;
		}
		// 体ごと飛び込んだ速さも刃に乗る
		double Power = 0.0;
		const ETWBladeHit Kind = TWClassifyBlade(Velocity, BladeDir, EdgeDir, Power);
		if (Kind == ETWBladeHit::None)
		{
			continue;
		}
		FTWDamage Damage;
		Damage.Amount = Def->BladeDamage * FMath::Max(Power, 0.5);
		Damage.Impulse = 180.0;
		Damage.WeakMul = 2.0;
		Damage.Point = Hit.ImpactPoint;
		Damage.Dir = Velocity.GetSafeNormal(1.0e-8, BladeDir);
		Damage.Normal = Hit.ImpactNormal;
		Damage.Kind = ETWDamageKind::Blade;
		Damage.Style = Pawn->StyleNow();
		Registry->DealShot(Hit, Damage);
		FCut Fresh;
		Fresh.Who = Struck;
		Fresh.Left = TWBladeTune::SameTarget;
		Cuts.Add(Fresh);
		bDone = true;
		Hand->Haptic(Damage.bKilled ? 1.0f : 0.85f, Kind == ETWBladeHit::Stab ? 0.09f : 0.06f);
		if (UTWSfx* Sound = Sfx())
		{
			Sound->Play(TEXT("S_Knife_Hit"), Damage.Point, 0.9f, Kind == ETWBladeHit::Stab ? 0.85f : 1.05f, 3000.0f);
		}
	}

	if (bWall && !bDone && WallCooldown <= 0.0)
	{
		double Power = 0.0;
		if (TWClassifyBlade(Swing, BladeDir, EdgeDir, Power) != ETWBladeHit::None)
		{
			WallCooldown = TWBladeTune::WallGap;
			FTWDamage Scratch;
			Scratch.Point = Wall.ImpactPoint;
			Scratch.Dir = Swing.GetSafeNormal(1.0e-8, BladeDir);
			Scratch.Normal = Wall.ImpactNormal;
			Scratch.Kind = ETWDamageKind::Blade;
			Registry->DealShot(Wall, Scratch);
			Hand->Haptic(0.45f, 0.03f);
		}
	}
}

// --- 投げ

void ATWBlade::OnReleased(UTWHand& Hand)
{
	const FVector Velocity = Hand.HandVelocity();
	const ATWPawn* Pawn = Hand.Pawn();
	const FVector Carry = Pawn ? Pawn->Mover().Velocity : FVector::ZeroVector;
	if (Def && (Velocity - Carry).Size() > TWBladeTune::ThrowFrom)
	{
		Launch((Velocity - Carry) * TWBladeTune::ThrowGain + Carry);
	}
}

void ATWBlade::Launch(const FVector& Velocity)
{
	const UTWRegistry* Registry = UTWRegistry::Get(this);
	const FVector From = GetActorLocation();
	FVector Dir = Velocity.GetSafeNormal(1.0e-8, FVector::ForwardVector);
	const double Speed = FMath::Clamp(Velocity.Size(), TWBladeTune::ThrowMin, TWBladeTune::ThrowMax);

	// 一番近い向きの敵へ少しだけ寄せる
	double Best = FMath::Cos(FMath::DegreesToRadians(TWBladeTune::AssistDeg));
	double Distance = 0.0;
	const FVector Thrown = Dir;
	Seek.Reset();
	if (Registry)
	{
		for (const TWeakObjectPtr<ATWEnemy>& Entry : Registry->Enemies())
		{
			ATWEnemy* Enemy = Entry.Get();
			if (!Enemy || !Enemy->IsAlive())
			{
				continue;
			}
			const FVector To = Enemy->Center() - From;
			const double D = To.Size();
			if (D > 50.0 && D < TWBladeTune::AssistRange && FVector::DotProduct(To / D, Thrown) > Best)
			{
				Best = FVector::DotProduct(To / D, Thrown);
				Dir = To / D;
				Distance = D;
				Seek = Enemy;
			}
		}
	}
	if (UWorld* World = Distance <= 0.0 ? GetWorld() : nullptr)
	{
		FCollisionObjectQueryParams Objects;
		Objects.AddObjectTypesToQuery(TWChannel::Static);
		Objects.AddObjectTypesToQuery(TWChannel::Moving);
		Objects.AddObjectTypesToQuery(TWChannel::Enemy);
		const FCollisionQueryParams Params(FName(TEXT("TWBladeAim")), false, this);
		FHitResult Hit;
		Distance = World->LineTraceSingleByObjectType(Hit, From, From + Dir * 6000.0, Objects, Params) ? FVector::Dist(From, Hit.ImpactPoint) : 2100.0;
	}

	Flight = Dir * Speed;
	FlightAxis = FVector::CrossProduct(FVector::UpVector, Dir).GetSafeNormal(1.0e-8, FVector::RightVector);
	const FVector BladeDir = DefPoint(TEXT("blade_dir"), FVector::UpVector).GetSafeNormal(1.0e-8, FVector::UpVector);
	const FVector EdgeDir = TWPlanar(DefPoint(TEXT("edge_dir"), FVector::ForwardVector), BladeDir, FVector::RightVector);
	const FVector Below = TWPlanar(-FVector::UpVector, Dir, FVector::ForwardVector);
	FlightPose = AlignAxes(BladeDir, EdgeDir, Dir, Below);
	// 着弾でちょうど切っ先が前に来る回転量から始める
	SpinLeft = FMath::Max(FMath::RoundToDouble(Distance / TWBladeTune::TurnLength), Distance > 160.0 ? 1.0 : 0.0) * 360.0;
	FlightTime = 0.0;
	ThrowStyle = PlayerStyle();
	bThrown = true;
	State = ETWItemState::Flying;
	if (UTWSfx* Sound = Sfx())
	{
		Sound->Play(TEXT("S_Knife_Swing"), From, 0.8f, 0.85f, 2500.0f);
	}
}

void ATWBlade::Fly(double Dt)
{
	UWorld* World = GetWorld();
	UTWRegistry* Registry = UTWRegistry::Get(this);
	if (!World || !Registry)
	{
		return;
	}
	FlightTime += Dt;
	const double Speed = Flight.Size();
	const ATWEnemy* Target = Cast<ATWEnemy>(Seek.Get());
	if (Target && Target->IsAlive())
	{
		// 動く相手には毎秒 25 度まで曲がる
		const FVector Want = (Target->Center() - GetActorLocation()).GetSafeNormal(1.0e-8, Flight / Speed);
		const FVector Dir = Flight / Speed;
		const double Off = FMath::Acos(FMath::Clamp(FVector::DotProduct(Dir, Want), -1.0, 1.0));
		const double Turn = Off > 1.0e-4 ? FMath::Min(FMath::DegreesToRadians(25.0) * Dt / Off, 1.0) : 1.0;
		Flight = FMath::Lerp(Dir, Want, Turn).GetSafeNormal(1.0e-8, Dir) * Speed;
	}
	else if (FlightTime > 0.35)
	{
		Flight.Z -= 620.0 * Dt;
	}
	const FVector From = GetActorLocation();
	const FVector To = From + Flight * Dt;
	const FVector Dir = Flight.GetSafeNormal(1.0e-8, FVector::ForwardVector);

	FCollisionObjectQueryParams Objects;
	Objects.AddObjectTypesToQuery(TWChannel::Static);
	Objects.AddObjectTypesToQuery(TWChannel::Moving);
	Objects.AddObjectTypesToQuery(TWChannel::Enemy);
	const FCollisionQueryParams Params(FName(TEXT("TWBladeFly")), false, this);
	FHitResult Hit;
	if (World->SweepSingleByObjectType(Hit, From, To + Dir * 6.0, FQuat::Identity, Objects, FCollisionShape::MakeSphere(4.0f), Params))
	{
		Land(Hit);
		return;
	}

	SpinLeft = FMath::Max(SpinLeft - 360.0 * (Flight.Size() * Dt) / TWBladeTune::TurnLength, 0.0);
	// 軸 (上 x 前) の正回転は切っ先を下へ倒す。前へ転がる向きに回す
	const FQuat Spin(FlightAxis, FMath::DegreesToRadians(-SpinLeft));
	const FQuat Want = (Spin * FlightPose).GetNormalized();
	const FQuat Rot = FlightTime < 0.08 ? FQuat::Slerp(GetActorQuat(), Want, FMath::Clamp(FlightTime / 0.08, 0.0, 1.0)) : Want;
	SetActorLocationAndRotation(To, Rot, false, nullptr, ETeleportType::None);
	if (FlightTime > TWBladeTune::MaxFlight)
	{
		bThrown = false;
		StartReturn();
	}
}

void ATWBlade::Land(const FHitResult& Hit)
{
	UTWRegistry* Registry = UTWRegistry::Get(this);
	const FVector Dir = Flight.GetSafeNormal(1.0e-8, FVector::ForwardVector);
	const FVector Normal = Hit.ImpactNormal;
	bThrown = false;

	FTWDamage Damage;
	Damage.Amount = Def->BladeDamage * 1.3;
	Damage.Impulse = 260.0;
	Damage.WeakMul = 2.4;
	Damage.Point = Hit.ImpactPoint;
	Damage.Dir = Dir;
	Damage.Normal = Normal;
	Damage.Kind = ETWDamageKind::Thrown;
	Damage.Style = ThrowStyle;
	if (Registry)
	{
		Registry->DealShot(Hit, Damage);
	}
	if (TWBlade_IsTarget(Hit))
	{
		if (UTWSfx* Sound = Sfx())
		{
			Sound->Play(TEXT("S_Knife_Hit"), Damage.Point, 1.0f, 0.9f, 4000.0f);
		}
		StartReturn();
		if (!IsReturning())
		{
			Drop(FVector::ZeroVector, FVector::ZeroVector);
		}
		return;
	}
	if (FVector::DotProduct(Dir, Normal) > -0.3)
	{
		// 浅い角度では刺さらずに弾かれる
		Drop((Dir - Normal * (2.0 * FVector::DotProduct(Dir, Normal))) * 380.0, FlightAxis * 14.0);
		return;
	}
	const FQuat Rot = FQuat::FindBetweenNormals(FlightPose.RotateVector(DefPoint(TEXT("blade_dir"), FVector::UpVector).GetSafeNormal(1.0e-8, FVector::UpVector)), Dir) * FlightPose;
	const FVector TipLocal = DefPoint(TEXT("tip"), FVector(4.0, 0.0, 14.0));
	Freeze();
	SetActorLocationAndRotation(Damage.Point + Dir * 2.5 - Rot.RotateVector(TipLocal), Rot, false, nullptr, ETeleportType::None);
	UPrimitiveComponent* Base = Hit.GetComponent();
	if (Base && Base->Mobility == EComponentMobility::Movable)
	{
		AttachToComponent(Base, FAttachmentTransformRules::KeepWorldTransform, NAME_None);
	}
	ReturnDelay = TWBladeTune::StuckTime;
	if (UTWSfx* Sound = Sfx())
	{
		Sound->Play(TEXT("S_Knife_Stick"), Damage.Point, 0.9f, 1.0f, 3000.0f);
	}
}
