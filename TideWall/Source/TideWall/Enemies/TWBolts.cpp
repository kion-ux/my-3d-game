// 敵弾。1 発につき光る芯と短い尾の 2 インスタンスを使い、当たりは線分だけで調べる
#include "Enemies/TWBolts.h"

#include "CollisionQueryParams.h"
#include "Components/InstancedStaticMeshComponent.h"
#include "Components/SceneComponent.h"
#include "Core/TWDirector.h"
#include "Core/TWFocus.h"
#include "Core/TWLimbs.h"
#include "Enemies/TWEnemy.h"
#include "Engine/HitResult.h"
#include "Engine/StaticMesh.h"
#include "Engine/World.h"
#include "EngineUtils.h"
#include "Materials/MaterialInterface.h"
#include "Player/TWPawn.h"
#include "Systems/TWAssets.h"
#include "Systems/TWRegistry.h"
#include "Systems/TWSfx.h"
#include "Systems/TWVfx.h"
#include "Systems/TWWorldQuery.h"
#include "TideWall.h"
#include "Weapons/TWItem.h"

namespace
{
	constexpr int32 TWBolts_Max = 48;
	constexpr double TWBolts_WhizRange = 90.0;
	/** 見えない角を遠くに置き、部品全体が視野の外と判定されて消えるのを防ぐ */
	constexpr double TWBolts_Corner = 100000.0;
	constexpr double TWBolts_ReturnSpeed = 1.6;
	constexpr double TWBolts_ReturnDamage = 45.0;
	constexpr double TWBolts_ReturnCone = 25.0;         // 度
	constexpr double TWBolts_ReturnRange = 6000.0;
	const FLinearColor TWBolts_Color(1.0f, 0.36f, 0.09f, 1.0f);
	const FLinearColor TWBolts_Return(0.12f, 0.95f, 0.85f, 1.0f);
}

ATWBolts::ATWBolts()
{
	PrimaryActorTick.bCanEverTick = true;
	PrimaryActorTick.TickGroup = TG_PostUpdateWork;     // プレイヤーが動き終わってから当てる
	RootComponent = CreateDefaultSubobject<USceneComponent>(TEXT("Root"));
	Bolts.Reserve(TWBolts_Max);
}

ATWBolts* ATWBolts::Get(const UObject* Context)
{
	const UTWRegistry* const Registry = UTWRegistry::Get(Context);
	UWorld* const World = Registry != nullptr ? Registry->GetWorld() : nullptr;
	if (World == nullptr || !World->IsGameWorld() || World->bIsTearingDown)
	{
		return nullptr;
	}
	static TWeakObjectPtr<ATWBolts> Known;
	ATWBolts* Found = Known.Get();
	if (Found != nullptr && Found->GetWorld() == World)
	{
		return Found;
	}
	const TActorIterator<ATWBolts> It(World);
	Found = It ? *It : nullptr;
	if (Found == nullptr)
	{
		FActorSpawnParameters Params;
		Params.SpawnCollisionHandlingOverride = ESpawnActorCollisionHandlingMethod::AlwaysSpawn;
		Found = World->SpawnActor<ATWBolts>(ATWBolts::StaticClass(), FVector::ZeroVector, FRotator::ZeroRotator, Params);
	}
	Known = Found;
	return Found;
}

void ATWBolts::BeginPlay()
{
	Super::BeginPlay();
	if (const UTWRegistry* const Registry = UTWRegistry::Get(this))
	{
		CustomTimeDilation = static_cast<float>(Registry->WorldScale());    // 集中の最中に作られても、初めから遅い
	}
	// 最初の一発で読み込みと部品作りが重ならないよう、戦いの前に作っておく
	UStaticMesh* const Orb = TWAssets::MeshOrNull(TEXT("SM_Orb"));
	UMaterialInterface* const Look = TWAssets::Material(TEXT("M_FxBolt"));
	if (Orb != nullptr)
	{
		Cores = NewObject<UInstancedStaticMeshComponent>(this, NAME_None, RF_Transient);
		Cores->SetMobility(EComponentMobility::Movable);
		Cores->SetupAttachment(GetRootComponent());
		Cores->SetCollisionEnabled(ECollisionEnabled::NoCollision);
		Cores->SetCanEverAffectNavigation(false);
		Cores->SetCastShadow(false);
		Cores->SetStaticMesh(Orb);
		if (Look != nullptr)
		{
			Cores->SetMaterial(0, Look);
		}
		Cores->SetNumCustomDataFloats(3);
		Cores->RegisterComponent();
		// 数は最初に確保し、以後は足し引きしない
		TArray<FTransform> Start;
		Start.Init(FTransform(FQuat::Identity, FVector::ZeroVector, FVector::ZeroVector), TWBolts_Max * 2);
		Start.Emplace(FQuat::Identity, FVector(-TWBolts_Corner), FVector(0.001));
		Start.Emplace(FQuat::Identity, FVector(TWBolts_Corner), FVector(0.001));
		Cores->AddInstances(Start, false, true, false);
		Tints.Init(1, TWBolts_Max);
		for (int32 I = 0; I < TWBolts_Max; ++I)
		{
			Paint(I, false);
		}
	}
}

void ATWBolts::Paint(int32 Slot, bool bReturned)
{
	const uint8 Want = bReturned ? 1 : 0;
	if (Cores == nullptr || !Tints.IsValidIndex(Slot) || Tints[Slot] == Want)
	{
		return;
	}
	Tints[Slot] = Want;
	const FLinearColor& Color = bReturned ? TWBolts_Return : TWBolts_Color;
	for (int32 I = 0; I < 2; ++I)
	{
		// 尾は芯より暗く
		const float Level = I == 0 ? 1.0f : 0.35f;
		const float Data[3] = { Color.R * Level, Color.G * Level, Color.B * Level };
		Cores->SetCustomData(Slot * 2 + I, TArrayView<const float>(Data, 3), true);
	}
}

void ATWBolts::Launch(const FVector& From, const FVector& Velocity, double Damage, double Radius, AActor* Source)
{
	if (From.ContainsNaN() || Velocity.ContainsNaN() || Velocity.SizeSquared() < 1.0)
	{
		return;
	}
	if (Bolts.Num() >= TWBolts_Max)
	{
		Bolts.RemoveAt(0, 1, EAllowShrinking::No);      // 最も古い弾を譲る
	}
	FBolt Bolt;
	Bolt.P = From;
	Bolt.Was = From;
	Bolt.V = Velocity;
	Bolt.Damage = Damage;
	Bolt.Radius = FMath::Clamp(Radius, 1.0, 100.0);
	Bolt.Source = Source;
	Bolts.Add(Bolt);
}

void ATWBolts::Clear()
{
	Bolts.Reset();
}

int32 ATWBolts::Deflect(const FVector& A, const FVector& B, double Radius, const FVector& Aim, AActor* By)
{
	UTWRegistry* const Registry = UTWRegistry::Get(this);
	const FVector Way = Aim.GetSafeNormal(1e-6, FVector::ZeroVector);
	if (Registry == nullptr || Bolts.Num() == 0 || Way.IsZero() || A.ContainsNaN() || B.ContainsNaN())
	{
		return 0;
	}
	ATWPawn* const Player = Registry->Player.Get();
	const UWorld* const World = GetWorld();
	const double Ahead = (World != nullptr ? FMath::Clamp(static_cast<double>(World->GetDeltaSeconds()), 0.0, 0.05) : 0.014) * static_cast<double>(CustomTimeDilation);
	const ATWItem* const Tool = Cast<ATWItem>(By);
	int32 Count = 0;
	FVector Last = FVector::ZeroVector;
	for (FBolt& Bolt : Bolts)
	{
		if (Bolt.bReturned || (By != nullptr && Bolt.Source.Get() == By))
		{
			continue;
		}
		// 弾は刃より後に動く。このフレームで進む先まで見て、体に当たる前に弾く
		FVector OnBlade;
		FVector OnBolt;
		FMath::SegmentDistToSegmentSafe(A, B, Bolt.Was, Bolt.P + Bolt.V * Ahead, OnBlade, OnBolt);
		if (FVector::DistSquared(OnBlade, OnBolt) > FMath::Square(Radius + Bolt.Radius))
		{
			continue;
		}
		ATWEnemy* Best = nullptr;
		double BestTurn = FMath::Cos(FMath::DegreesToRadians(TWBolts_ReturnCone));
		for (const TWeakObjectPtr<ATWEnemy>& One : Registry->Enemies())
		{
			ATWEnemy* const Enemy = One.Get();
			if (Enemy == nullptr || !Enemy->IsAlive())
			{
				continue;
			}
			const FVector To = Enemy->Center() - OnBolt;
			const double Dist = To.Size();
			const double Turn = Dist > 1.0 ? FVector::DotProduct(To, Way) / Dist : -1.0;
			if (Dist < TWBolts_ReturnRange && Turn > BestTurn)
			{
				BestTurn = Turn;
				Best = Enemy;
			}
		}
		const FVector Out = Best != nullptr ? (Best->Center() - OnBolt).GetSafeNormal(1e-4, Way) : Way;
		Bolt.P = OnBolt;
		Bolt.Was = OnBolt;
		Bolt.V = Out * (FMath::Max(Bolt.V.Size(), 800.0) * TWBolts_ReturnSpeed);
		Bolt.Damage = TWBolts_ReturnDamage;
		Bolt.Life = 2.0;
		Bolt.Source = By;
		Bolt.Target = Best;
		Bolt.bReturned = true;
		Bolt.Weapon = Tool != nullptr ? GetTypeHash(Tool->ItemId) : 0;
		Bolt.Style = (Player != nullptr ? Player->StyleNow() : 0u) | static_cast<uint32>(ETWStyle::Deflect);
		Last = OnBolt;
		++Count;
		if (ATWVfx* const Fx = Registry->Vfx())
		{
			Fx->Glow(OnBolt, 60.0f, 0.09f, TWBolts_Return);
			Fx->Sparks(OnBolt, Out, 9, 1100.0f, TWBolts_Return);
			Fx->Ring(OnBolt, Out, 34.0f, 0.18f, TWBolts_Return);
		}
	}
	if (Count > 0)
	{
		if (UTWSfx* const Audio = Registry->Sfx())
		{
			Audio->Play(TEXT("S_Deflect"), Last, 1.0f, 1.0f, 6000.0f);
		}
		if (Player != nullptr)
		{
			Player->NotifyDeflect(Last, Count);
		}
	}
	return Count;
}

void ATWBolts::Pull(const FVector& At, double Radius, double Dt)
{
	if (!(Radius > 1.0) || !(Dt > 0.0) || At.ContainsNaN())
	{
		return;
	}
	UTWRegistry* const Registry = UTWRegistry::Get(this);
	for (int32 I = Bolts.Num() - 1; I >= 0; --I)
	{
		FBolt& Bolt = Bolts[I];
		const FVector To = At - Bolt.P;
		const double Dist = To.Size();
		if (Bolt.bReturned || Dist > Radius)
		{
			continue;
		}
		if (Dist < 45.0)
		{
			ATWVfx* const Fx = Registry != nullptr ? Registry->Vfx() : nullptr;
			if (Fx != nullptr)
			{
				Fx->Glow(Bolt.P, 40.0f, 0.1f, TWBolts_Return);
			}
			Bolts.RemoveAtSwap(I, 1, EAllowShrinking::No);
			continue;
		}
		// 横へ流れる勢いを殺しながら中心へ寄せる。周回して残らない
		const FVector Way = To / Dist;
		Bolt.V = FMath::Lerp(Bolt.V, Way * FMath::Max(Bolt.V.Size(), 1400.0), TWExpAlpha(9.0, Dt));
	}
}

bool ATWBolts::TickReturned(FBolt& Bolt, double Dt)
{
	const UWorld* const World = GetWorld();
	UTWRegistry* const Registry = UTWRegistry::Get(this);
	Bolt.Life -= Dt;
	if (World == nullptr || Registry == nullptr || Bolt.Life <= 0.0)
	{
		return true;
	}
	const ATWEnemy* const Target = Bolt.Target.Get();
	if (Target != nullptr && Target->IsAlive())
	{
		// 動く相手にも、狙ったとおり必ず返る
		Bolt.V = (Target->Center() - Bolt.P).GetSafeNormal(1e-4, Bolt.V.GetSafeNormal()) * Bolt.V.Size();
	}
	const FVector A = Bolt.P;
	const FVector B = A + Bolt.V * Dt;
	if (B.ContainsNaN())
	{
		return true;
	}
	Bolt.Was = A;
	FCollisionObjectQueryParams Objects;
	Objects.AddObjectTypesToQuery(TWChannel::Static);
	Objects.AddObjectTypesToQuery(TWChannel::Moving);
	Objects.AddObjectTypesToQuery(TWChannel::Enemy);
	FCollisionQueryParams Params(FName(TEXT("TWBoltBack")), false, Bolt.Source.Get());
	Params.AddIgnoredActor(Registry->Player.Get());
	FHitResult Hit;
	if (!World->LineTraceSingleByObjectType(Hit, A, B, Objects, Params))
	{
		Bolt.P = B;
		return false;
	}
	FTWDamage Damage;
	Damage.Amount = Bolt.Damage;
	Damage.Impulse = 500.0;
	Damage.Dir = Bolt.V.GetSafeNormal();
	Damage.Style = Bolt.Style;
	Damage.Weapon = Bolt.Weapon;
	if (ATWVfx* const Fx = Registry->Vfx())
	{
		Fx->Glow(Hit.ImpactPoint, 70.0f, 0.1f, TWBolts_Return);
	}
	Registry->DealShot(Hit, Damage);
	return true;
}

void ATWBolts::Tick(float DeltaSeconds)
{
	Super::Tick(DeltaSeconds);
	if (Bolts.Num() == 0 && Shown == 0)
	{
		return;
	}
	const double Dt = FMath::Clamp(static_cast<double>(DeltaSeconds), 0.0, 0.1);
	const UWorld* const World = GetWorld();
	const double Real = World != nullptr ? FMath::Clamp(static_cast<double>(World->GetDeltaSeconds()), 0.0, 0.1) : Dt;
	UTWRegistry* const Registry = UTWRegistry::Get(this);
	if (World == nullptr || Registry == nullptr)
	{
		return;
	}
	ATWPawn* const Player = Registry->Player.Get();
	ATWVfx* const Fx = Registry->Vfx();
	UTWSfx* const Audio = Registry->Sfx();

	FCollisionObjectQueryParams Objects;
	Objects.AddObjectTypesToQuery(TWChannel::Static);
	Objects.AddObjectTypesToQuery(TWChannel::Moving);

	for (int32 I = Bolts.Num() - 1; I >= 0; --I)
	{
		FBolt& Bolt = Bolts[I];
		if (Bolt.bReturned)
		{
			if (TickReturned(Bolt, Real))
			{
				Bolts.RemoveAtSwap(I, 1, EAllowShrinking::No);
			}
			continue;
		}
		Bolt.Life -= Dt;
		const FVector A = Bolt.P;
		Bolt.Was = A;
		FVector B = A + Bolt.V * Dt;
		const FVector Dir = Bolt.V.GetSafeNormal();

		// 壁までで切ってから体に当てる。薄い壁の向こうの相手を撃たない
		FCollisionQueryParams Params(FName(TEXT("TWBolt")), false, Bolt.Source.Get());
		FHitResult Hit;
		const bool bWall = World->LineTraceSingleByObjectType(Hit, A, B, Objects, Params);
		if (bWall)
		{
			B = Hit.ImpactPoint;
		}
		bool bGone = Bolt.Life <= 0.0 || B.ContainsNaN();
		if (Player != nullptr && !Player->IsDead() && !bGone)
		{
			// 相手もこのフレームに動いている。弾の始点を相手から見た位置に直す。相手は集中しても遅くならない
			const FVector Drift = Player->Mover().Velocity * Real;
			const FVector From = A + Drift.GetClampedToMaxSize(120.0);
			if (Player->SegmentHitsBody(From, B, Bolt.Radius))
			{
				const AActor* const Shooter = Bolt.Source.Get();
				Player->Hurt(Bolt.Damage, Shooter != nullptr ? Shooter->GetActorLocation() : A - Dir * 1000.0);
				if (Fx != nullptr)
				{
					Fx->Glow(Player->Chest() - Dir * 45.0, 40.0f, 0.12f, TWBolts_Color);
				}
				if (Audio != nullptr)
				{
					Audio->Play(TEXT("S_Bolt_Hit"), Player->Chest(), 0.9f, 1.0f, 3000.0f);
				}
				bGone = true;
			}
			else if (!Bolt.bGrazed && TWBoltGrazed(A, B, Player->ChestBefore(), Player->HeadBefore(), Player->Chest(), Player->HeadLocation()))
			{
				Bolt.bGrazed = true;
				Player->Graze(B);
			}
			if (!bGone && !Bolt.bWhizzed)
			{
				// 耳元をかすめた音は、最も近づいた後に 1 度だけ
				const FVector Head = Player->HeadLocation();
				const FVector Near = FMath::ClosestPointOnSegment(Head, From, B);
				if (FVector::DistSquared(Near, Head) < FMath::Square(TWBolts_WhizRange) && FVector::DotProduct(Head - B, Dir) <= 0.0)
				{
					Bolt.bWhizzed = true;
					if (Audio != nullptr)
					{
						Audio->Play(TEXT("S_Whiz"), Near, 0.9f, 1.0f, 1200.0f);
					}
				}
			}
		}
		if (bWall && !bGone)
		{
			if (Fx != nullptr)
			{
				Fx->Glow(B + Hit.ImpactNormal * 3.0, 34.0f, 0.12f, TWBolts_Color);
				Fx->Sparks(B + Hit.ImpactNormal, Hit.ImpactNormal, 6, 420.0f, TWBolts_Color);
			}
			if (Audio != nullptr)
			{
				Audio->Play(TEXT("S_Bolt_Hit"), B, 0.55f, 1.0f, 2500.0f);
			}
			bGone = true;
		}
		if (bGone)
		{
			Bolts.RemoveAtSwap(I, 1, EAllowShrinking::No);
			continue;
		}
		Bolt.P = B;
	}

	if (Cores != nullptr)
	{
		const int32 Num = Bolts.Num();
		const int32 Draw = FMath::Min(FMath::Max(Num, Shown), TWBolts_Max);
		Scratch.Reset();
		for (int32 I = 0; I < Draw; ++I)
		{
			if (I >= Num)
			{
				Scratch.Emplace(FQuat::Identity, FVector::ZeroVector, FVector::ZeroVector);
				Scratch.Emplace(FQuat::Identity, FVector::ZeroVector, FVector::ZeroVector);
				continue;
			}
			const FBolt& Bolt = Bolts[I];
			Paint(I, Bolt.bReturned);
			const FVector Dir = Bolt.V.GetSafeNormal();
			const FQuat Turn = TWLookRotation(Dir, FVector::UpVector);
			const double Tail = Bolt.Radius * 7.0;
			Scratch.Emplace(Turn, Bolt.P, FVector(Bolt.Radius * 2.4, Bolt.Radius * 1.3, Bolt.Radius * 1.3));
			Scratch.Emplace(Turn, Bolt.P - Dir * (Tail * 0.5), FVector(Tail, Bolt.Radius * 0.7, Bolt.Radius * 0.7));
		}
		Cores->BatchUpdateInstancesTransforms(0, Scratch, true, true, true);
		Shown = Num;
	}
	else
	{
		Shown = 0;
	}
}
