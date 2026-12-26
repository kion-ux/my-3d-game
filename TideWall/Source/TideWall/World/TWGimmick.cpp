// 仕掛けの土台: 模型の組み立て、材質の答え方、フック金具、挟み込みの検査
#include "World/TWGimmick.h"

#include "CollisionQueryParams.h"
#include "CollisionShape.h"
#include "Components/AudioComponent.h"
#include "Components/InstancedStaticMeshComponent.h"
#include "Components/SceneComponent.h"
#include "Components/StaticMeshComponent.h"
#include "Engine/EngineTypes.h"
#include "Engine/HitResult.h"
#include "Engine/StaticMesh.h"
#include "Engine/World.h"
#include "Player/TWPawn.h"
#include "Systems/TWAssets.h"
#include "Systems/TWModel.h"
#include "Systems/TWRegistry.h"
#include "Systems/TWSfx.h"
#include "Systems/TWVfx.h"
#include "TideWall.h"

namespace
{
	struct FTWGim_Look
	{
		FName Mesh;
		ETWSurface Wall;
		ETWSurface Floor;
		uint8 Flags;
	};

	/** 鉄以外の部品。SourceAssets/Data/kit/gen_gimmicks.json と同じ内容 */
	const FTWGim_Look* TWGim_FindLook(const FName& Mesh)
	{
		constexpr uint8 Plain = ETWSurfaceFlags::None;
		constexpr uint8 Wet = ETWSurfaceFlags::NoHook | ETWSurfaceFlags::NoWallRun;
		static const FTWGim_Look Table[] =
		{
			{ FName(TEXT("SM_Lift_Car")), ETWSurface::Metal, ETWSurface::Wood, Plain },
			{ FName(TEXT("SM_Lift_Mast_5m")), ETWSurface::Metal, ETWSurface::Metal, ETWSurfaceFlags::Climb },
			{ FName(TEXT("SM_Wheel_Rim")), ETWSurface::Wood, ETWSurface::Wood, Plain },
			{ FName(TEXT("SM_Wheel_Frame")), ETWSurface::Stone, ETWSurface::Stone, Plain },
			{ FName(TEXT("SM_Crane_Base")), ETWSurface::Wood, ETWSurface::Wood, Plain },
			{ FName(TEXT("SM_Crane_Jib")), ETWSurface::Wood, ETWSurface::Wood, Plain },
			{ FName(TEXT("SM_Crane_Treadwheel")), ETWSurface::Wood, ETWSurface::Wood, Plain },
			{ FName(TEXT("SM_Sluice_Frame")), ETWSurface::Wood, ETWSurface::Wood, Plain },
			{ FName(TEXT("SM_Sluice_Leaf")), ETWSurface::Metal, ETWSurface::Wood, Plain },
			{ FName(TEXT("SM_Bell_Frame")), ETWSurface::Wood, ETWSurface::Wood, Plain },
			{ FName(TEXT("SM_Target_Gallows")), ETWSurface::Wood, ETWSurface::Wood, Plain },
			{ FName(TEXT("SM_Zip_Post")), ETWSurface::Wood, ETWSurface::Wood, Plain },
			{ FName(TEXT("SM_AmmoCrate")), ETWSurface::Wood, ETWSurface::Wood, Plain },
			{ FName(TEXT("SM_AmmoCrate_Lid")), ETWSurface::Wood, ETWSurface::Wood, Plain },
			{ FName(TEXT("SM_Fall_A")), ETWSurface::Water, ETWSurface::Water, Wet },
			{ FName(TEXT("SM_Fall_B")), ETWSurface::Water, ETWSurface::Water, Wet },
		};
		for (const FTWGim_Look& Look : Table)
		{
			if (Look.Mesh == Mesh)
			{
				return &Look;
			}
		}
		return nullptr;
	}

	FTWModelDef TWGim_MakeSimple(const TCHAR* Id, const TCHAR* PartName, const TCHAR* Mesh, ETWMotion Motion, const FVector& Axis, double Min, double Max)
	{
		FTWModelDef Def;
		Def.Id = Id;
		FTWPartDef Part;
		Part.Name = PartName;
		Part.Mesh = Mesh;
		Part.Motion = Motion;
		Part.Axis = Axis;
		Part.Min = Min;
		Part.Max = Max;
		Def.Parts.Add(Part);
		return Def;
	}

	/** 定義表に無い仕掛けも、主役の部品 1 つだけで動くようにする。部品名は表と同じ */
	const FTWModelDef* TWGim_Fallback(const FName& Id)
	{
		static const FTWModelDef Table[] =
		{
			TWGim_MakeSimple(TEXT("LIFT"), TEXT("Car"), TEXT("SM_Lift_Car"), ETWMotion::Translate, FVector::UpVector, 0.0, 9200.0),
			TWGim_MakeSimple(TEXT("WHEEL"), TEXT("Rim"), TEXT("SM_Wheel_Rim"), ETWMotion::Rotate, FVector::RightVector, 0.0, 360.0),
			TWGim_MakeSimple(TEXT("GATE"), TEXT("Leaf"), TEXT("SM_Gate_Leaf"), ETWMotion::Translate, FVector::UpVector, 0.0, 1400.0),
			TWGim_MakeSimple(TEXT("SLUICE"), TEXT("Leaf"), TEXT("SM_Sluice_Leaf"), ETWMotion::Translate, FVector::UpVector, 0.0, 380.0),
			TWGim_MakeSimple(TEXT("VENT"), TEXT("Base"), TEXT("SM_Vent_Base"), ETWMotion::None, FVector::UpVector, 0.0, 0.0),
			TWGim_MakeSimple(TEXT("TANK"), TEXT("Tank"), TEXT("SM_Tank"), ETWMotion::None, FVector::UpVector, 0.0, 0.0),
			TWGim_MakeSimple(TEXT("CRANE"), TEXT("Base"), TEXT("SM_Crane_Base"), ETWMotion::None, FVector::UpVector, 0.0, 0.0),
			TWGim_MakeSimple(TEXT("CONSOLE"), TEXT("Base"), TEXT("SM_Console"), ETWMotion::None, FVector::UpVector, 0.0, 0.0),
			TWGim_MakeSimple(TEXT("BELL"), TEXT("Bell"), TEXT("SM_Bell"), ETWMotion::Rotate, FVector::RightVector, -38.0, 38.0),
			TWGim_MakeSimple(TEXT("TARGET"), TEXT("Plate"), TEXT("SM_Target_Plate"), ETWMotion::Rotate, FVector(0.0, -1.0, 0.0), 0.0, 88.0),
			TWGim_MakeSimple(TEXT("TARGET_SWING"), TEXT("Swing"), TEXT("SM_Target_Swing"), ETWMotion::Rotate, FVector::RightVector, -55.0, 55.0),
		};
		for (const FTWModelDef& Def : Table)
		{
			if (Id == FName(Def.Id))
			{
				return &Def;
			}
		}
		return nullptr;
	}

	void TWGim_SetSolid(UStaticMeshComponent& Part, bool bSolid)
	{
		if (!bSolid)
		{
			Part.SetCollisionEnabled(ECollisionEnabled::NoCollision);
			return;
		}
		Part.SetCollisionObjectType(TWChannel::Moving);
		Part.SetCollisionResponseToAllChannels(ECR_Block);
		Part.SetCollisionEnabled(ECollisionEnabled::QueryOnly);
	}
}

ATWGimmick::ATWGimmick()
{
	PrimaryActorTick.bCanEverTick = true;
	PrimaryActorTick.TickGroup = TG_PrePhysics;     // プレイヤー(TG_PostPhysics)が動いた後の足場を見る
	RootScene = CreateDefaultSubobject<USceneComponent>(TEXT("Root"));
	RootScene->SetMobility(EComponentMobility::Movable);
	SetRootComponent(RootScene);
	Model = CreateDefaultSubobject<UTWModel>(TEXT("Model"));
	Model->SetupAttachment(RootScene);
}

void ATWGimmick::BeginPlay()
{
	Super::BeginPlay();
	if (!ModelId.IsNone())
	{
		const FTWModelDef* Def = TWFindModel(ModelId);
		if (Def == nullptr || Def->Parts.Num() == 0)
		{
			Def = TWGim_Fallback(ModelId);
		}
		Model->Build(Def, ETWModelCollision::Solid);
	}
	if (UTWRegistry* const Registry = UTWRegistry::Get(this))
	{
		Registry->AddGimmick(this);
	}
}

void ATWGimmick::EndPlay(const EEndPlayReason::Type EndPlayReason)
{
	if (UTWRegistry* const Registry = UTWRegistry::Get(this))
	{
		Registry->RemoveGimmick(this);
		for (const TWeakObjectPtr<USceneComponent>& Entry : HookBases)
		{
			// 空のまま渡すと、街じゅうの動かない金具まで外れてしまう
			if (const USceneComponent* const Part = Entry.Get())
			{
				Registry->RemoveHookPoints(Part);
			}
		}
	}
	HookBases.Reset();
	Super::EndPlay(EndPlayReason);
}

void ATWGimmick::DescribeSurface(const UPrimitiveComponent* Component, const FVector& Normal, ETWSurface& OutSurface, uint8& OutFlags) const
{
	OutSurface = Surface;
	OutFlags = ETWSurfaceFlags::None;
	const UStaticMeshComponent* const Part = Cast<UStaticMeshComponent>(Component);
	const UStaticMesh* const Shape = Part != nullptr ? Part->GetStaticMesh() : nullptr;
	const FTWGim_Look* const Look = Shape != nullptr ? TWGim_FindLook(Shape->GetFName()) : nullptr;
	if (Look != nullptr)
	{
		OutSurface = Normal.Z > 0.6 ? Look->Floor : Look->Wall;
		OutFlags = Look->Flags;
	}
}

UStaticMeshComponent* ATWGimmick::AddMesh(const TCHAR* MeshName, USceneComponent* Parent, const FTransform& Relative, bool bSolid)
{
	UStaticMesh* const Shape = TWAssets::MeshOrNull(MeshName);
	if (Shape == nullptr || Parent == nullptr)
	{
		return nullptr;
	}
	UStaticMeshComponent* const Part = NewObject<UStaticMeshComponent>(this, NAME_None, RF_Transient);
	Part->SetMobility(EComponentMobility::Movable);
	Part->SetGenerateOverlapEvents(false);
	Part->SetCanEverAffectNavigation(false);
	TWGim_SetSolid(*Part, bSolid);
	Part->SetStaticMesh(Shape);
	Part->SetCastShadow(bSolid);
	Part->SetupAttachment(Parent);
	Part->SetRelativeTransform(Relative);
	Part->RegisterComponent();
	return Part;
}

UInstancedStaticMeshComponent* ATWGimmick::AddRow(const TCHAR* MeshName, const TArray<FTransform>& Relative)
{
	UStaticMesh* const Shape = TWAssets::MeshOrNull(MeshName);
	if (Shape == nullptr || Relative.Num() == 0)
	{
		return nullptr;
	}
	UInstancedStaticMeshComponent* const Row = NewObject<UInstancedStaticMeshComponent>(this, NAME_None, RF_Transient);
	Row->SetMobility(EComponentMobility::Movable);
	Row->SetGenerateOverlapEvents(false);
	Row->SetCanEverAffectNavigation(false);
	TWGim_SetSolid(*Row, true);
	Row->SetStaticMesh(Shape);
	Row->SetupAttachment(RootScene);
	Row->RegisterComponent();
	Row->AddInstances(Relative, false, false, false);
	return Row;
}

void ATWGimmick::AddHook(USceneComponent* Part, const FVector& Local)
{
	UTWRegistry* const Registry = UTWRegistry::Get(this);
	if (Part != nullptr && Registry != nullptr)
	{
		Registry->AddHookPoint(Part, Local);
		HookBases.AddUnique(TWeakObjectPtr<USceneComponent>(Part));
	}
}

void ATWGimmick::AddHookAtPoint(int32 Part, const TCHAR* Point)
{
	if (Model->HasPoint(Point))
	{
		AddHook(Model->PartMesh(Part), Model->PartWorld(Part).InverseTransformPosition(Model->PointWorld(Point)));
	}
}

bool ATWGimmick::WouldCrush(UPrimitiveComponent* Moving, const FVector& Delta) const
{
	const ATWPawn* const Who = Player();
	const UWorld* const W = GetWorld();
	const double Size = Delta.Size();
	if (Moving == nullptr || Who == nullptr || W == nullptr || Who->IsDead() || Size < 1.0e-4)
	{
		return false;
	}
	const FTWMover& Body = Who->Mover();
	const FVector Center = Body.Center();
	if (Moving->Bounds.GetBox().ComputeSquaredDistanceToPoint(Center) > FMath::Square(Body.HalfHeight() + Size + 20.0))
	{
		return false;
	}
	const FVector Dir = Delta / Size;
	const float Radius = static_cast<float>(Body.Cfg.CapsuleRadius);
	const float Half = FMath::Max(static_cast<float>(Body.HalfHeight()), Radius);

	// 部品が Dir へ進むのは、体が部品に対して逆へ進むのと同じ
	FHitResult Push;
	if (!Moving->SweepComponent(Push, Center, Center - Dir * (Size + 1.0), FQuat::Identity, FCollisionShape::MakeCapsule(Radius - 1.0f, Half - 1.0f), false))
	{
		return false;
	}
	if (!Push.bStartPenetrating && FVector::DotProduct(Push.Normal, Dir) < 0.3)
	{
		return false;                               // 横をかすめるだけ
	}
	FCollisionObjectQueryParams Objects;
	Objects.AddObjectTypesToQuery(TWChannel::Static);
	Objects.AddObjectTypesToQuery(TWChannel::Moving);
	// 除くのは動く部品だけ。水門の枠や昇降機の柱頭など、同じ仕掛けの動かない部品との間にも人は挟まる
	FCollisionQueryParams Params(SCENE_QUERY_STAT(TWCrush), false);
	Params.AddIgnoredComponent(Moving);
	FHitResult Stop;
	return W->SweepSingleByObjectType(Stop, Center, Center + Dir * (Size + 5.0), FQuat::Identity, Objects, FCollisionShape::MakeCapsule(Radius - 3.0f, Half - 3.0f), Params)
		&& (Stop.bStartPenetrating || FVector::DotProduct(Stop.Normal, Dir) < -0.3);
}

ATWPawn* ATWGimmick::Player() const
{
	const UTWRegistry* const Registry = UTWRegistry::Get(this);
	return Registry != nullptr ? Registry->Player.Get() : nullptr;
}

double ATWGimmick::PlayerDistance(const FVector& At) const
{
	const ATWPawn* const Who = Player();
	return Who != nullptr ? FVector::Dist(Who->Mover().Center(), At) : 1.0e9;
}

ATWVfx* ATWGimmick::Fx(const FVector& At, double Range) const
{
	UTWRegistry* const Registry = UTWRegistry::Get(this);
	return Registry != nullptr && PlayerDistance(At) < Range ? Registry->Vfx() : nullptr;
}

void ATWGimmick::Sound(const TCHAR* Name, const FVector& At, float Volume, float Radius) const
{
	const UTWRegistry* const Registry = UTWRegistry::Get(this);
	if (UTWSfx* const Sfx = Registry != nullptr ? Registry->Sfx() : nullptr)
	{
		Sfx->Play(Name, At, Volume, 1.0f, Radius);
	}
}

UAudioComponent* ATWGimmick::StartLoop(const TCHAR* Name, USceneComponent* At, float Radius) const
{
	const UTWRegistry* const Registry = UTWRegistry::Get(this);
	UTWSfx* const Sfx = Registry != nullptr ? Registry->Sfx() : nullptr;
	return Sfx != nullptr && At != nullptr ? Sfx->Loop(Name, At, 0.0f, Radius) : nullptr;
}

FQuat ATWGimmick::Basis(const FVector& Forward, const FVector& Up)
{
	const FVector X = Forward.GetSafeNormal(1.0e-6, FVector::ForwardVector);
	// Up がほぼ平行なら、垂直になるどれかの軸で代える
	const FVector Spare = TWPlanar(FMath::Abs(X.Z) < 0.9 ? FVector::UpVector : FVector::ForwardVector, X, FVector::RightVector);
	const FVector Z = TWPlanar(Up, X, Spare);
	return FQuat(FMatrix(X, FVector::CrossProduct(Z, X), Z, FVector::ZeroVector)).GetNormalized();
}

double ATWGimmick::Approach(double Now, double Goal, double Most)
{
	return Now + FMath::Clamp(Goal - Now, -Most, Most);
}
