// 手に取る・落とす・腰へ戻る、すべての持ち物に共通の動き
#include "Weapons/TWItem.h"

#include "CollisionQueryParams.h"
#include "CollisionShape.h"
#include "Components/StaticMeshComponent.h"
#include "Engine/HitResult.h"
#include "Engine/StaticMesh.h"
#include "Engine/World.h"
#include "Materials/MaterialInstanceDynamic.h"
#include "PhysicsEngine/BodySetup.h"
#include "Player/TWHand.h"
#include "Player/TWPawn.h"
#include "Player/TWRig.h"
#include "Systems/TWRegistry.h"
#include "Systems/TWSfx.h"
#include "TideWall.h"

namespace TWItemTune
{
	constexpr double HomeReach = 22.0;           // 自分の鞘へ入る距離 (cm)
	constexpr double OtherReach = 18.0;
	constexpr double GroundReach = 12.0;         // 床の物は少し遠くても拾える
	constexpr double ReturnTime = 0.25;
	constexpr double Gravity = 980.0;
	constexpr double MaxDrop = 2500.0;           // 追跡の飛びで弾丸のように飛ばさない (cm/s)
	constexpr double WorldFloor = -30000.0;
}

ATWItem::ATWItem()
	: ReturnSlot(ETWSlot::Count)
{
	PrimaryActorTick.bCanEverTick = true;
	PrimaryActorTick.TickGroup = TG_PostPhysics;

	Body = CreateDefaultSubobject<UStaticMeshComponent>(TEXT("Body"));
	SetRootComponent(Body);
	Body->SetMobility(EComponentMobility::Movable);
	Body->SetCollisionEnabled(ECollisionEnabled::NoCollision);
	Body->SetCollisionObjectType(TWChannel::Loose);
	Body->SetCollisionResponseToAllChannels(ECR_Ignore);
	Body->SetCollisionResponseToChannel(TWChannel::Static, ECR_Block);
	Body->SetCollisionResponseToChannel(TWChannel::Moving, ECR_Block);
	Body->SetGenerateOverlapEvents(false);
	Body->SetCanEverAffectNavigation(false);
}

void ATWItem::BeginPlay()
{
	Super::BeginPlay();
	if (UTWRegistry* Registry = UTWRegistry::Get(this))
	{
		Registry->AddGrabbable(this);
		if (ATWPawn* Player = Registry->Player.Get())
		{
			AddTickPrerequisiteActor(Player);    // 手の姿勢が決まってから付いて行く
		}
	}
}

void ATWItem::EndPlay(const EEndPlayReason::Type EndPlayReason)
{
	if (UTWHand* Hand = Main.Get())
	{
		Hand->Forget();
		Main.Reset();
	}
	if (UTWRegistry* Registry = UTWRegistry::Get(this))
	{
		Registry->RemoveGrabbable(this);
	}
	Super::EndPlay(EndPlayReason);
}

UTWSfx* ATWItem::Sfx() const
{
	const UTWRegistry* Registry = UTWRegistry::Get(this);
	return Registry ? Registry->Sfx() : nullptr;
}

UTWRig* ATWItem::FindRig() const
{
	if (UTWRig* Rig = Home.Get())
	{
		return Rig;
	}
	const UTWRegistry* Registry = UTWRegistry::Get(this);
	const ATWPawn* Player = Registry ? Registry->Player.Get() : nullptr;
	return Player ? Player->Rig() : nullptr;
}

void ATWItem::Sign(FTWDamage& Damage) const
{
	Damage.Weapon = GetTypeHash(ItemId);
	Damage.SinceDraw = DrawClock;
}

UMaterialInstanceDynamic* ATWItem::GlowOf(UStaticMeshComponent* Mesh)
{
	const int32 Slot = Mesh && Mesh->GetStaticMesh() ? Mesh->GetMaterialIndex(TEXT("MI_Arc_Glow")) : INDEX_NONE;
	return Slot != INDEX_NONE ? Mesh->CreateDynamicMaterialInstance(Slot, nullptr, NAME_None) : nullptr;
}

FQuat ATWItem::AlignAxes(const FVector& A, const FVector& F, const FVector& ToA, const FVector& ToF)
{
	const FQuat Swing = FQuat::FindBetweenNormals(A, ToA);
	const FVector Now = TWPlanar(Swing.RotateVector(F), ToA, FVector::ZeroVector);
	const FVector Want = TWPlanar(ToF, ToA, FVector::ZeroVector);
	const double Twist = FMath::Atan2(FVector::DotProduct(ToA, FVector::CrossProduct(Now, Want)), FVector::DotProduct(Now, Want));
	return (FQuat(ToA, Twist) * Swing).GetNormalized();
}

// --- 物理

void ATWItem::SetBody(UStaticMesh* InMesh, bool bShow, float MassKg)
{
	Body->SetStaticMesh(InMesh);
	Body->SetVisibility(bShow, false);
	Body->SetMassOverrideInKg(NAME_None, MassKg, true);
	const UBodySetup* Setup = InMesh ? InMesh->GetBodySetup() : nullptr;
	bOwnFall = !Setup || Setup->AggGeom.GetElementCount() <= 0;
}

void ATWItem::SetPhysics(bool bOn)
{
	const bool bBody = bOn && !bOwnFall;
	if (!bBody)
	{
		Body->SetSimulatePhysics(false);
	}
	Body->SetCollisionEnabled(bBody ? ECollisionEnabled::QueryAndPhysics : ECollisionEnabled::NoCollision);
	if (bBody)
	{
		Body->SetSimulatePhysics(true);
		Body->SetUseCCD(true, NAME_None);
	}
}

void ATWItem::Freeze()
{
	SetPhysics(false);
	State = ETWItemState::Loose;
	LooseTime = 0.0;
	bFrozen = true;
}

void ATWItem::Drop(const FVector& Velocity, const FVector& SpinRad)
{
	if (State == ETWItemState::Gone)
	{
		return;
	}
	State = ETWItemState::Loose;
	LooseTime = 0.0;
	ReturnT = -1.0;
	Thuds = 0;
	bFrozen = false;
	FallVelocity = Velocity.ContainsNaN() ? FVector::ZeroVector : Velocity.GetClampedToMaxSize(TWItemTune::MaxDrop);
	FallSpin = SpinRad.ContainsNaN() ? FVector::ZeroVector : SpinRad.GetClampedToMaxSize(25.0);
	SetPhysics(true);
	if (!bOwnFall)
	{
		Body->SetPhysicsLinearVelocity(FallVelocity, false, NAME_None);
		Body->SetPhysicsAngularVelocityInRadians(FallSpin, false, NAME_None);
	}
}

void ATWItem::Vanish()
{
	if (State == ETWItemState::Gone)
	{
		return;
	}
	State = ETWItemState::Gone;
	if (UTWHand* Hand = Main.Get())
	{
		Main.Reset();
		Hand->SetPose(ETWHandPose::Free);
		Hand->Forget();
	}
	SetPhysics(false);
	SetActorHiddenInGame(true);
	SetLifeSpan(0.1f);                           // 手や銃がこのフレームの間は触れてもよいように、少し遅れて消す
}

void ATWItem::OnExpired()
{
	Vanish();
}

void ATWItem::TickLoose(double Dt)
{
	LooseTime += Dt;
	if (!bFrozen)
	{
		const double Before = FallVelocity.Z;
		if (bOwnFall)
		{
			UWorld* World = GetWorld();
			const FVector From = GetActorLocation();
			if (World && FallVelocity.SizeSquared() + FMath::Abs(Dt) > 0.0 && Thuds < 6)
			{
				FallVelocity.Z -= TWItemTune::Gravity * Dt;
				FCollisionObjectQueryParams Objects;
				Objects.AddObjectTypesToQuery(TWChannel::Static);
				Objects.AddObjectTypesToQuery(TWChannel::Moving);
				const FCollisionQueryParams Params(FName(TEXT("TWItemFall")), false, this);
				FVector To = From + FallVelocity * Dt;
				FHitResult Hit;
				if (World->SweepSingleByObjectType(Hit, From, To, FQuat::Identity, Objects, FCollisionShape::MakeSphere(2.0f), Params))
				{
					const FVector Normal = Hit.ImpactNormal;
					const FVector Stop = Hit.Location;
					To = Stop + Normal * 0.2;
					const double Into = FVector::DotProduct(FallVelocity, Normal);
					FallVelocity = (FallVelocity - Normal * Into) * 0.55 - Normal * (FMath::Min(Into, 0.0) * 0.3);
					FallSpin *= 0.4;
					// 6 回目で寝かせる
					Thuds = Normal.Z > 0.7 && FallVelocity.Size() < 45.0 ? 6 : Thuds;
				}
				const double Turn = FallSpin.Size() * Dt;
				const FQuat Rot = Turn > 1e-6 ? FQuat(FallSpin.GetSafeNormal(), Turn) * GetActorQuat() : GetActorQuat();
				SetActorLocationAndRotation(To, Rot.GetNormalized(), false, nullptr, ETeleportType::None);
			}
		}
		else
		{
			FallVelocity = Body->GetPhysicsLinearVelocity(NAME_None);
		}
		// 落下が急に止まった = 当たった
		if (Thuds < 3 && Before < -120.0 && FallVelocity.Z > Before * 0.5)
		{
			++Thuds;
			if (UTWSfx* Sound = Sfx())
			{
				Sound->Play(UTWSfx::ImpactName(ETWSurface::Metal), GetActorLocation(), static_cast<float>(FMath::Clamp(-Before / 1400.0, 0.08, 0.4)), 0.8f, 2500.0f);
			}
		}
	}

	const bool bLost = GetActorLocation().Z < TWItemTune::WorldFloor;
	if (bLanyard && (LooseTime > ReturnDelay || bLost))
	{
		StartReturn();
	}
	else if ((LooseLife > 0.0 && LooseTime > LooseLife) || (bLost && !bLanyard))
	{
		OnExpired();
	}
}

// --- 腰の差し込み口

bool ATWItem::Fits(ETWSlot Slot) const
{
	return UTWRig::Allows(ItemId, Slot);
}

bool ATWItem::FindFreeSlot(UTWRig& Rig, ETWSlot& Out) const
{
	const ETWSlot Own = Rig.HomeOf(this);
	// 手榴弾の袋には何個でも戻せる
	if (Own == ETWSlot::Grenade || (Own != ETWSlot::Count && !Rig.ItemIn(Own)))
	{
		Out = Own;
		return true;
	}
	for (int32 Index = 0; Index < static_cast<int32>(ETWSlot::Count); ++Index)
	{
		const ETWSlot Slot = static_cast<ETWSlot>(Index);
		if (Fits(Slot) && !Rig.ItemIn(Slot))
		{
			Out = Slot;
			return true;
		}
	}
	return false;
}

bool ATWItem::TryHolster(const FVector& Palm, const FVector& Spot)
{
	UTWRig* Rig = FindRig();
	if (!Rig)
	{
		return false;
	}
	const ETWSlot Own = Rig->HomeOf(this);
	ETWSlot Best = ETWSlot::Count;
	double BestScore = 1.0e9;
	for (int32 Index = 0; Index < static_cast<int32>(ETWSlot::Count); ++Index)
	{
		const ETWSlot Slot = static_cast<ETWSlot>(Index);
		if ((Slot != Own && !Fits(Slot)) || (Slot != ETWSlot::Grenade && Rig->ItemIn(Slot)))
		{
			continue;
		}
		const FVector At = Rig->SlotWorld(Slot).GetLocation();
		// 長物は掌でも銃の握りでも届けばよい
		const double D = FMath::Min(FVector::Dist(At, Palm), FVector::Dist(At, Spot));
		const double Score = Slot == Own ? D - 8.0 : D;
		if (D < (Slot == Own ? TWItemTune::HomeReach : TWItemTune::OtherReach) && Score < BestScore)
		{
			Best = Slot;
			BestScore = Score;
		}
	}
	if (Best == ETWSlot::Count || !Rig->Holster(this, Best))
	{
		return false;
	}
	if (State != ETWItemState::Holstered)
	{
		SetHolstered(Rig);                       // 袋にまとめられて消えた物には何もしない
	}
	if (UTWSfx* Sound = Sfx())
	{
		Sound->Play(TEXT("S_Holster"), GetActorLocation(), 0.6f, 1.0f, 1500.0f);
	}
	return true;
}

void ATWItem::SetHolstered(UTWRig* Rig)
{
	if (State == ETWItemState::Gone)
	{
		return;
	}
	if (UTWHand* Hand = Main.Get())
	{
		Main.Reset();
		Hand->SetPose(ETWHandPose::Free);
		Hand->Forget();
	}
	SetPhysics(false);
	Home = Rig;
	State = ETWItemState::Holstered;
	ReturnT = -1.0;
	bFrozen = false;
	SetActorHiddenInGame(false);
}

void ATWItem::StartReturn()
{
	UTWRig* Rig = FindRig();
	ETWSlot Slot = ETWSlot::Count;
	if (!Rig || !FindFreeSlot(*Rig, Slot))
	{
		LooseTime = 0.0;                         // 空きができるまで足元に置いておく
		return;
	}
	DetachFromActor(FDetachmentTransformRules::KeepWorldTransform);
	SetPhysics(false);
	State = ETWItemState::Flying;
	bFrozen = false;
	ReturnSlot = Slot;
	ReturnFrom = GetActorTransform();
	ReturnT = 0.0;
}

void ATWItem::TickReturn(double Dt)
{
	UTWRig* Rig = FindRig();
	if (!Rig)
	{
		Drop(FVector::ZeroVector, FVector::ZeroVector);
		return;
	}
	ReturnT += Dt / TWItemTune::ReturnTime;
	const FTransform To = Rig->SlotWorld(ReturnSlot);
	if (ReturnT < 1.0)
	{
		const double S = ReturnT * ReturnT * (3.0 - 2.0 * ReturnT);
		const FVector At = FMath::Lerp(ReturnFrom.GetLocation(), To.GetLocation(), S);
		SetActorLocationAndRotation(At, FQuat::Slerp(ReturnFrom.GetRotation(), To.GetRotation(), S), false, nullptr, ETeleportType::None);
		return;
	}
	ReturnT = -1.0;
	ETWSlot Slot = ReturnSlot;
	if (!FindFreeSlot(*Rig, Slot) || !Rig->Holster(this, Slot))
	{
		Drop(FVector::ZeroVector, FVector::ZeroVector);
		return;
	}
	if (State != ETWItemState::Holstered)
	{
		SetHolstered(Rig);                       // 袋にまとめられて消えた物には何もしない
	}
	if (UTWSfx* Sound = Sfx())
	{
		Sound->Play(TEXT("S_Holster"), GetActorLocation(), 0.45f, 1.1f, 1500.0f);
	}
}

// --- 毎フレーム

void ATWItem::Tick(float DeltaSeconds)
{
	Super::Tick(DeltaSeconds);
	const double Dt = DeltaSeconds;
	DrawClock += Dt;
	switch (State)
	{
	case ETWItemState::Held:
		if (Main.IsValid())
		{
			ATWItem::FollowHand();
		}
		else
		{
			Drop(FVector::ZeroVector, FVector::ZeroVector);
		}
		break;

	case ETWItemState::Holstered:
		if (UTWRig* Rig = Home.Get())
		{
			for (int32 Index = 0; Index < static_cast<int32>(ETWSlot::Count); ++Index)
			{
				const ETWSlot Slot = static_cast<ETWSlot>(Index);
				if (Rig->ItemIn(Slot) == this)
				{
					SetActorTransform(Rig->SlotWorld(Slot), false, nullptr, ETeleportType::None);
					break;
				}
			}
		}
		break;

	case ETWItemState::Loose:
		TickLoose(Dt);
		break;

	case ETWItemState::Flying:
		if (ReturnT >= 0.0)
		{
			TickReturn(Dt);
		}
		break;

	case ETWItemState::Gone:
		break;
	}
}

void ATWItem::FollowHand()
{
	UTWHand* Hand = State == ETWItemState::Held ? Main.Get() : nullptr;
	if (Hand)
	{
		const FTransform Now = HeldTransform(*Hand);
		SetActorTransform(Now, false, nullptr, ETeleportType::None);
		Hand->PinVisual(HeldOffset.Inverse() * Now);
	}
}

FTransform ATWItem::HeldTransform(const UTWHand& Hand) const
{
	return HeldOffset * FTransform(Hand.GetComponentQuat(), Hand.Palm());
}

// --- 握り

bool ATWItem::QueryGrab(const UTWHand& Hand, FTWGrabQuery& Out) const
{
	const bool bInHand = State == ETWItemState::Held;
	if (!(State == ETWItemState::Loose || (bInHand && bHandOver && Main.Get() != &Hand)))
	{
		return false;                            // 腰にある間は UTWRig が差し込み口として答える
	}
	// 手は自分の Tick より先に動く。持たれている物のアクターの位置は 1 フレーム前なので、持ち手から求める
	const UTWHand* Holder = bInHand ? Main.Get() : nullptr;
	const FVector At = Holder ? HeldTransform(*Holder).GetLocation() : GetActorLocation();
	const double D = FVector::Dist(Hand.Palm(), At);
	if (D > GrabRadius + (bInHand ? 0.0 : TWItemTune::GroundReach))
	{
		return false;
	}
	Out.Point = 0;
	Out.Score = bInHand ? D + 4.0 : D;
	Out.At = At;
	return true;
}

bool ATWItem::BeginGrab(UTWHand& Hand, int32 Point)
{
	if (Point != 0 || State == ETWItemState::Gone)
	{
		return false;
	}
	UTWHand* Before = Main.Get();
	if (Before && Before != &Hand)
	{
		Main.Reset();
		Before->SetPose(ETWHandPose::Free);
		Before->Forget();
	}
	const bool bDrawn = State == ETWItemState::Holstered;
	DrawClock = bDrawn ? 0.0 : (Before ? DrawClock : 1.0e9);
	if (UTWRig* Rig = bDrawn ? Home.Get() : nullptr)
	{
		for (int32 Index = 0; Index < static_cast<int32>(ETWSlot::Count); ++Index)
		{
			if (Rig->ItemIn(static_cast<ETWSlot>(Index)) == this)
			{
				Rig->TakeOut(static_cast<ETWSlot>(Index));
			}
		}
	}
	DetachFromActor(FDetachmentTransformRules::KeepWorldTransform);
	SetPhysics(false);
	State = ETWItemState::Held;
	ReturnT = -1.0;
	LooseTime = 0.0;
	bFrozen = false;
	Main = &Hand;
	Hand.SetPose(ETWHandPose::Grip);
	Hand.Haptic(bDrawn ? 0.45f : 0.3f, 0.03f);
	if (UTWSfx* Sound = Sfx())
	{
		Sound->Play(bDrawn ? TEXT("S_Draw") : TEXT("S_Grab"), Hand.Palm(), 0.55f, 1.0f, 1500.0f);
	}
	OnGrabbed(Hand);
	return true;
}

void ATWItem::TickGrab(UTWHand& /*Hand*/, int32 /*Point*/, float /*Dt*/)
{
	// 姿勢は Tick (プレイヤーの後) で決める
}

void ATWItem::EndGrab(UTWHand& Hand, int32 /*Point*/)
{
	if (Main.Get() != &Hand)
	{
		return;
	}
	const FVector Spot = HeldTransform(Hand).GetLocation();     // アクターの位置は 1 フレーム前。速く動くと腰から 30 cm ずれる
	Main.Reset();
	Hand.SetPose(ETWHandPose::Free);
	OnReleased(Hand);
	if (State != ETWItemState::Held)
	{
		return;                                  // 派生側が投げた・装填した・消した
	}
	if (TryHolster(Hand.Palm(), Spot))
	{
		Hand.Haptic(0.4f, 0.03f);
		return;
	}
	Drop(Hand.HandVelocity(), Hand.Tracker().AngularVelocity());
}
