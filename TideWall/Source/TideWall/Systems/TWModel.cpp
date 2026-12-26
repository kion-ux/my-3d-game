// FTWModelDef から部品メッシュを組み立て、可動部を動かすコンポーネント
#include "Systems/TWModel.h"

#include "Components/StaticMeshComponent.h"
#include "Engine/EngineTypes.h"
#include "Engine/StaticMesh.h"
#include "GameFramework/Actor.h"
#include "Systems/TWAssets.h"
#include "TideWall.h"

namespace
{
	/** 影を落とす部品の大きさ(半径 cm)。小さな部品の影は見えないのに描画だけ重い */
	constexpr double TWModel_ShadowRadius = 15.0;

	void TWModel_SetCollision(UStaticMeshComponent& Part, ETWModelCollision Mode, bool bOn)
	{
		if (Mode == ETWModelCollision::None || !bOn)
		{
			Part.SetCollisionEnabled(ECollisionEnabled::NoCollision);
			return;
		}
		Part.SetCollisionObjectType(Mode == ETWModelCollision::Solid ? TWChannel::Moving : TWChannel::Enemy);
		Part.SetCollisionResponseToAllChannels(ECR_Block);
		Part.SetCollisionEnabled(ECollisionEnabled::QueryOnly);
	}
}

UTWModel::UTWModel()
{
	PrimaryComponentTick.bCanEverTick = false;
}

void UTWModel::Build(const FTWModelDef* InDef, ETWModelCollision InCollision)
{
	for (const TObjectPtr<UStaticMeshComponent>& Old : Parts)
	{
		if (IsValid(Old))
		{
			Old->DestroyComponent(false);
		}
	}
	Parts.Reset();
	Values.Reset();
	Def = nullptr;
	Collision = InCollision;

	AActor* const Holder = GetOwner();
	if (InDef == nullptr || Holder == nullptr)
	{
		return;
	}
	Def = InDef;
	const int32 Num = Def->Parts.Num();
	Parts.Reserve(Num);
	Values.Init(0.0, Num);
	for (int32 I = 0; I < Num; ++I)
	{
		const FTWPartDef& Part = Def->Parts[I];
		UStaticMeshComponent* const Mesh = NewObject<UStaticMeshComponent>(Holder, NAME_None, RF_Transient);
		Parts.Add(Mesh);
		Mesh->SetMobility(EComponentMobility::Movable);
		Mesh->SetGenerateOverlapEvents(false);
		Mesh->SetCanEverAffectNavigation(false);
		TWModel_SetCollision(*Mesh, InCollision, true);

		UStaticMesh* Asset = nullptr;
		if (Part.Mesh != nullptr && *Part.Mesh != 0)
		{
			Asset = TWAssets::MeshOrNull(Part.Mesh);
			if (Asset == nullptr)
			{
				// 足場だけは箱で代用して乗れるようにする。手に持つ物が 1 m の箱になると前が見えない
				UStaticMesh* const Box = TWAssets::Mesh(Part.Mesh);
				Asset = InCollision == ETWModelCollision::Solid ? Box : nullptr;
			}
		}
		if (Asset != nullptr)
		{
			Mesh->SetStaticMesh(Asset);
			Mesh->SetCastShadow(Asset->GetBounds().SphereRadius > TWModel_ShadowRadius);
		}
		else
		{
			Mesh->SetCastShadow(false);
		}
	}

	// 親を先に登録する。表の並びに頼らず、循環していても止まらない
	TArray<bool, TInlineAllocator<64>> Done;
	Done.Init(false, Num);
	for (int32 Pass = 0; Pass <= Num; ++Pass)
	{
		bool bLeft = false;
		for (int32 I = 0; I < Num; ++I)
		{
			if (Done[I])
			{
				continue;
			}
			const int32 Parent = Def->Parts[I].Parent;
			const bool bRoot = !Parts.IsValidIndex(Parent) || Parent == I || Pass == Num;
			if (!bRoot && !Done[Parent])
			{
				bLeft = true;
				continue;
			}
			USceneComponent* const Base = bRoot ? static_cast<USceneComponent*>(this) : static_cast<USceneComponent*>(Parts[Parent].Get());
			Parts[I]->SetupAttachment(Base);
			Parts[I]->SetRelativeLocationAndRotation(Def->Parts[I].Attach, FQuat::Identity, false, nullptr, ETeleportType::None);
			Parts[I]->RegisterComponent();
			Done[I] = true;
		}
		if (!bLeft)
		{
			break;
		}
	}
}

int32 UTWModel::FindPart(const TCHAR* Name) const
{
	return Def != nullptr ? Def->FindPart(Name) : INDEX_NONE;
}

UStaticMeshComponent* UTWModel::PartMesh(int32 Part) const
{
	return Parts.IsValidIndex(Part) ? Parts[Part].Get() : nullptr;
}

int32 UTWModel::PartOf(const UPrimitiveComponent* Component) const
{
	if (Component != nullptr)
	{
		for (int32 I = 0; I < Parts.Num(); ++I)
		{
			if (Parts[I].Get() == Component)
			{
				return I;
			}
		}
	}
	return INDEX_NONE;
}

void UTWModel::SetMotion(int32 Part, double Value)
{
	UStaticMeshComponent* const Mesh = PartMesh(Part);
	if (Mesh == nullptr || Def == nullptr || !Def->Parts.IsValidIndex(Part) || !FMath::IsFinite(Value))
	{
		return;
	}
	const FTWPartDef& P = Def->Parts[Part];
	if (P.Motion == ETWMotion::None)
	{
		return;
	}
	double V = Value;
	if (P.Max > P.Min)
	{
		// 1 周以上回る物(水車・回転翼・弾倉)は止めずに巻き戻す
		if (P.Motion == ETWMotion::Rotate && P.Max - P.Min >= 359.9)
		{
			const double Turn = FMath::Fmod(Value - P.Min, 360.0);
			V = P.Min + (Turn < 0.0 ? Turn + 360.0 : Turn);
		}
		else
		{
			V = FMath::Clamp(Value, P.Min, P.Max);
		}
	}
	else if (P.Motion == ETWMotion::Rotate)
	{
		V = FMath::Fmod(Value, 360.0);
	}
	if (FMath::Abs(V - Values[Part]) < 1e-6)
	{
		return;
	}
	Values[Part] = V;
	const FVector Axis = P.Axis.GetSafeNormal();
	if (P.Motion == ETWMotion::Translate)
	{
		Mesh->SetRelativeLocationAndRotation(P.Attach + Axis * V, FQuat::Identity, false, nullptr, ETeleportType::None);
	}
	else
	{
		Mesh->SetRelativeLocationAndRotation(P.Attach, FQuat(Axis, FMath::DegreesToRadians(V)), false, nullptr, ETeleportType::None);
	}
}

void UTWModel::SetPartRelative(int32 Part, const FTransform& Relative)
{
	UStaticMeshComponent* const Mesh = PartMesh(Part);
	if (Mesh != nullptr && !Relative.ContainsNaN())
	{
		Mesh->SetRelativeTransform(Relative);
	}
}

void UTWModel::SetPartWorld(int32 Part, const FTransform& InWorld)
{
	UStaticMeshComponent* const Mesh = PartMesh(Part);
	if (Mesh != nullptr && !InWorld.ContainsNaN())
	{
		// 大きさは親から受け継いだままにする(敵の Scale を消さない)
		Mesh->SetWorldLocationAndRotation(InWorld.GetLocation(), InWorld.GetRotation(), false, nullptr, ETeleportType::None);
	}
}

FTransform UTWModel::PartWorld(int32 Part) const
{
	const UStaticMeshComponent* const Mesh = PartMesh(Part);
	return Mesh != nullptr ? Mesh->GetComponentTransform() : GetComponentTransform();
}

void UTWModel::SetPartVisible(int32 Part, bool bVisible)
{
	UStaticMeshComponent* const Mesh = PartMesh(Part);
	if (Mesh != nullptr && Mesh->GetVisibleFlag() != bVisible)
	{
		Mesh->SetVisibility(bVisible, false);
		// 見えない盾や外れた装甲に弾が当たらないようにする
		TWModel_SetCollision(*Mesh, Collision, bVisible);
	}
}

FVector UTWModel::Point(const TCHAR* Name, const FVector& Fallback) const
{
	FVector Out = Fallback;
	return Def != nullptr && Def->FindPoint(Name, Out) ? Out : Fallback;
}

bool UTWModel::HasPoint(const TCHAR* Name) const
{
	FVector Out = FVector::ZeroVector;
	return Def != nullptr && Def->FindPoint(Name, Out);
}

FVector UTWModel::PointWorld(const TCHAR* Name) const
{
	return GetComponentTransform().TransformPosition(Point(Name));
}
