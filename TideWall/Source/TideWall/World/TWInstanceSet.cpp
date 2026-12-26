// 同じメッシュをまとめて描く入れ物。エディターの Python が中身を流し込み、レベルに保存する
#include "World/TWInstanceSet.h"

#include "Components/HierarchicalInstancedStaticMeshComponent.h"
#include "Engine/EngineTypes.h"
#include "Engine/StaticMesh.h"
#include "TideWall.h"

ATWInstanceSet::ATWInstanceSet()
{
	PrimaryActorTick.bCanEverTick = false;
	Instances = CreateDefaultSubobject<UHierarchicalInstancedStaticMeshComponent>(TEXT("Instances"));
	SetRootComponent(Instances);
	Instances->SetMobility(EComponentMobility::Static);
	Instances->SetGenerateOverlapEvents(false);
	Instances->SetCanEverAffectNavigation(false);
	Instances->SetCollisionObjectType(TWChannel::Static);
	Instances->SetCollisionResponseToAllChannels(ECR_Block);
	Instances->SetCollisionEnabled(ECollisionEnabled::QueryAndPhysics);
}

void ATWInstanceSet::SetInstances(UStaticMesh* Mesh, const TArray<FTransform>& Transforms, bool bCollision, bool bCastShadow, float CullDistance)
{
	if (Instances == nullptr)
	{
		return;
	}
	Modify(true);
	Instances->Modify(true);

	Instances->ClearInstances();
	Instances->SetStaticMesh(Mesh);
	Instances->SetCastShadow(bCastShadow);
	Instances->SetCollisionObjectType(TWChannel::Static);
	Instances->SetCollisionResponseToAllChannels(ECR_Block);
	// 落とした銃や薬莢も受け止めるため、物理も有効にする
	Instances->SetCollisionEnabled(bCollision ? ECollisionEnabled::QueryAndPhysics : ECollisionEnabled::NoCollision);
	const int32 End = CullDistance > 0.0f ? FMath::RoundToInt32(CullDistance) : 0;
	Instances->SetCullDistances(End * 9 / 10, End);

	TArray<FTransform> Good;
	Good.Reserve(Transforms.Num());
	for (const FTransform& One : Transforms)
	{
		// 壊れた行列が 1 つでもあると、まとめ全体の描画範囲が壊れて消える
		if (!One.ContainsNaN() && One.GetScale3D().GetAbsMin() > 1.0e-4)
		{
			Good.Add(One);
		}
	}
	if (Good.Num() != Transforms.Num())
	{
		UE_LOG(LogTideWall, Warning, TEXT("%s: %d broken transforms skipped"), *GetName(), Transforms.Num() - Good.Num());
	}
	if (Mesh != nullptr && Good.Num() > 0)
	{
		Instances->AddInstances(Good, false, true, false);
	}
	// 直後にレベルを保存できるよう、木は待って作る
	Instances->BuildTreeIfOutdated(false, true);
	MarkPackageDirty();
}

int32 ATWInstanceSet::NumInstances() const
{
	return Instances != nullptr ? Instances->GetInstanceCount() : 0;
}

void ATWInstanceSet::DescribeSurface(const UPrimitiveComponent* Component, const FVector& Normal, ETWSurface& OutSurface, uint8& OutFlags) const
{
	// 境目は FTWUEWorldQuery::Describe と同じ
	if (Normal.Z > 0.93)
	{
		OutSurface = FloorSurface;
	}
	else if (Normal.Z >= 0.35)
	{
		OutSurface = SlopeSurface;
	}
	else
	{
		OutSurface = WallSurface;
	}
	OutFlags = static_cast<uint8>(SurfaceFlags & 0xFF);
}
