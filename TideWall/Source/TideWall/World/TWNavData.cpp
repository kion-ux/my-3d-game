// レベルに保存した経路・フック金具・出現位置を、開始時に使える形へ組み立てる
#include "World/TWNavData.h"

#include "CollisionQueryParams.h"
#include "Components/SceneComponent.h"
#include "Core/TWBrain.h"
#include "Enemies/TWEnemy.h"
#include "Engine/HitResult.h"
#include "Engine/World.h"
#include "Systems/TWRegistry.h"
#include "TideWall.h"

namespace
{
	/** 出現表の 1 行の長さ */
	constexpr int32 TWNavData_Row = 4;
	/** これより近くには出さない。目の前に湧くと理不尽に感じる */
	constexpr double TWNavData_TooNear = 1400.0;
	constexpr double TWNavData_Far = 7000.0;

	uint32 TWNavData_KindMask(ETWEnemy Kind)
	{
		const uint32 Ground = (1u << static_cast<uint32>(ETWNavKind::Street)) | (1u << static_cast<uint32>(ETWNavKind::Roof)) | (1u << static_cast<uint32>(ETWNavKind::Gallery));
		return Kind == ETWEnemy::Drone ? 1u << static_cast<uint32>(ETWNavKind::Air) : Ground;
	}
}

ATWNavData::ATWNavData()
{
	PrimaryActorTick.bCanEverTick = false;
	USceneComponent* const Root = CreateDefaultSubobject<USceneComponent>(TEXT("Root"));
	SetRootComponent(Root);
}

void ATWNavData::BeginPlay()
{
	Super::BeginPlay();

	Nav.Reset();
	Nav.Nodes.Reserve(NodePositions.Num());
	for (int32 I = 0; I < NodePositions.Num(); ++I)
	{
		const int32 Kind = NodeKinds.IsValidIndex(I) ? NodeKinds[I] : 0;
		const bool bKnown = Kind >= 0 && Kind <= static_cast<int32>(ETWNavKind::Air);
		Nav.AddNode(NodePositions[I], bKnown ? static_cast<ETWNavKind>(Kind) : ETWNavKind::Street);
	}
	int32 Bad = LinkTriples.Num() % 3;
	for (int32 I = 0; I + 2 < LinkTriples.Num(); I += 3)
	{
		const int32 A = LinkTriples[I];
		const int32 B = LinkTriples[I + 1];
		const int32 Via = LinkTriples[I + 2];
		if (!Nav.Nodes.IsValidIndex(A) || !Nav.Nodes.IsValidIndex(B) || A == B || Via < 0 || Via > static_cast<int32>(ETWNavLink::Drop))
		{
			++Bad;
			continue;
		}
		Nav.AddLink(A, B, static_cast<ETWNavLink>(Via), false);
	}
	Nav.Build(800.0);
	if (Bad > 0 || NodeKinds.Num() != NodePositions.Num())
	{
		UE_LOG(LogTideWall, Warning, TEXT("nav data: %d nodes, %d kinds, %d bad links"), NodePositions.Num(), NodeKinds.Num(), Bad);
	}

	if (UTWRegistry* const Registry = UTWRegistry::Get(this))
	{
		Registry->Nav = this;
		Registry->AddHookPoints(HookPoints);
	}
}

void ATWNavData::EndPlay(const EEndPlayReason::Type EndPlayReason)
{
	UTWRegistry* const Registry = UTWRegistry::Get(this);
	if (Registry != nullptr && Registry->Nav.Get() == this)
	{
		Registry->Nav.Reset();
		Registry->RemoveHookPoints(nullptr);    // 動かない金具はすべてこのアクターのもの
	}
	Super::EndPlay(EndPlayReason);
}

bool ATWNavData::PickSpawn(int32 Stage, int32 Kind, const FVector& Player, const FVector& PlayerDir, uint32 Seed, FVector& Out) const
{
	const UWorld* const W = GetWorld();
	const UTWRegistry* const Registry = UTWRegistry::Get(this);
	const FVector Look = PlayerDir.GetSafeNormal();
	const FVector Eye = Player + FVector(0.0, 0.0, 150.0);
	FTWRandom Rng(Seed);
	double Best = -1.0e9;
	bool bFound = false;

	const auto Consider = [&](const FVector& Place, double Penalty)
	{
		if (Place.ContainsNaN())
		{
			return;
		}
		const FVector To = Place + FVector(0.0, 0.0, 120.0) - Eye;
		const double Dist = To.Size();
		double Score = Rng.Range(0.0, 1.2) - Penalty;
		if (Dist < TWNavData_TooNear)
		{
			Score -= 6.0 * (1.0 - Dist / TWNavData_TooNear) + 3.0;
		}
		if (Dist > TWNavData_Far)
		{
			Score -= FMath::Min((Dist - TWNavData_Far) / 2500.0, 4.0);
		}
		// 視界の外、または物陰から現れるほうが自然に見える
		const bool bInView = Dist > 1.0 && FVector::DotProduct(To / Dist, Look) > 0.55;
		if (bInView)
		{
			bool bCovered = false;
			if (W != nullptr)
			{
				FHitResult Hit;
				const FCollisionQueryParams Params(SCENE_QUERY_STAT(TWSpawnSight), false);
				bCovered = W->LineTraceSingleByObjectType(Hit, Eye, Eye + To, FCollisionObjectQueryParams(TWChannel::Static), Params);
			}
			Score -= bCovered ? 0.0 : 2.0;
		}
		// 同じ所に続けて重ねない
		if (Registry != nullptr)
		{
			for (const TWeakObjectPtr<ATWEnemy>& Entry : Registry->Enemies())
			{
				const ATWEnemy* const Enemy = Entry.Get();
				if (Enemy != nullptr && Enemy->IsAlive() && FVector::DistSquared(Enemy->Center(), Place) < FMath::Square(450.0))
				{
					Score -= 3.0;
				}
			}
		}
		if (Score > Best)
		{
			Best = Score;
			Out = Place;
			bFound = true;
		}
	};

	for (int32 I = 0; I + TWNavData_Row <= SpawnTable.Num(); I += TWNavData_Row)
	{
		const int32 At = SpawnTable[I + 2];
		if (SpawnTable[I] == Stage && SpawnTable[I + 1] == Kind && SpawnPositions.IsValidIndex(At))
		{
			Consider(SpawnPositions[At], 0.0);
		}
	}
	if (bFound || Kind == static_cast<int32>(ETWEnemy::Lockmaster))
	{
		return bFound;
	}

	// 表に無い組み合わせでも波が止まらないよう、目標の近くの節点から選ぶ
	const FVector Middle = Objectives.IsValidIndex(Stage) ? Objectives[Stage] : Player;
	const uint32 Mask = TWNavData_KindMask(static_cast<ETWEnemy>(Kind));
	TArray<int32> Near;
	Nav.Within(Middle, 5000.0, Mask, Near);
	const int32 Skip = FMath::Max(Near.Num() / 24, 1);     // 見通しを調べる数を抑える
	for (int32 I = Rng.Index(Skip); I < Near.Num(); I += Skip)
	{
		if (Nav.Nodes.IsValidIndex(Near[I]))
		{
			Consider(Nav.Nodes[Near[I]].Pos, 0.0);
		}
	}
	if (!bFound && static_cast<ETWEnemy>(Kind) == ETWEnemy::Drone)
	{
		// 飛ぶものは道が無くても困らない
		const double Turn = Rng.Range(0.0, 2.0 * UE_DOUBLE_PI);
		Out = Middle + FVector(FMath::Cos(Turn) * 2500.0, FMath::Sin(Turn) * 2500.0, 1600.0);
		bFound = true;
	}
	return bFound;
}
