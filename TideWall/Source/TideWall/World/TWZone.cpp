// 区域の登録と内外判定
#include "World/TWZone.h"

#include "Components/SceneComponent.h"
#include "Systems/TWRegistry.h"

ATWZone::ATWZone()
{
	PrimaryActorTick.bCanEverTick = false;
	USceneComponent* const Root = CreateDefaultSubobject<USceneComponent>(TEXT("Root"));
	SetRootComponent(Root);
}

void ATWZone::BeginPlay()
{
	Super::BeginPlay();
	if (UTWRegistry* const Registry = UTWRegistry::Get(this))
	{
		Registry->AddZone(this);
	}
}

void ATWZone::EndPlay(const EEndPlayReason::Type EndPlayReason)
{
	if (UTWRegistry* const Registry = UTWRegistry::Get(this))
	{
		Registry->RemoveZone(this);
	}
	Super::EndPlay(EndPlayReason);
}

bool ATWZone::Contains(const FVector& P) const
{
	const FVector L = GetActorTransform().InverseTransformPosition(P);
	return FMath::Abs(L.X) <= HalfSize.X && FMath::Abs(L.Y) <= HalfSize.Y && FMath::Abs(L.Z) <= HalfSize.Z;
}

double ATWZone::Distance(const FVector& P) const
{
	const FTransform Box = GetActorTransform();
	const FVector L = Box.InverseTransformPosition(P);
	const FVector Near(FMath::Clamp(L.X, -HalfSize.X, HalfSize.X), FMath::Clamp(L.Y, -HalfSize.Y, HalfSize.Y), FMath::Clamp(L.Z, -HalfSize.Z, HalfSize.Z));
	return FVector::Dist(P, Box.TransformPosition(Near));
}
