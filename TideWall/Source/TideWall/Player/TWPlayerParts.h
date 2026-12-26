// 手・発射機・腰回りの見た目を実行時に足すための小さな道具
#pragma once

#include "Components/SceneComponent.h"
#include "Components/StaticMeshComponent.h"
#include "GameFramework/Actor.h"

/** 当たり判定も影も持たない飾りの部品。Mesh が空なら見えないだけで動く */
inline UStaticMeshComponent* TWAddPart(USceneComponent* Parent, UStaticMesh* Mesh, bool bAbsolute)
{
	AActor* Holder = Parent != nullptr ? Parent->GetOwner() : nullptr;
	if (Holder == nullptr)
	{
		return nullptr;
	}
	UStaticMeshComponent* Part = NewObject<UStaticMeshComponent>(Holder);
	Part->SetMobility(EComponentMobility::Movable);
	Part->SetupAttachment(Parent);
	Part->SetCollisionEnabled(ECollisionEnabled::NoCollision);
	Part->SetGenerateOverlapEvents(false);
	Part->SetCastShadow(false);
	if (bAbsolute)
	{
		Part->SetUsingAbsoluteLocation(true);
		Part->SetUsingAbsoluteRotation(true);
		Part->SetUsingAbsoluteScale(true);
	}
	if (Mesh != nullptr)
	{
		Part->SetStaticMesh(Mesh);
	}
	Part->RegisterComponent();
	return Part;
}
