// 索発射機 LG-2 の動き。計算はすべて FTWHook の状態から作り、移動には影響しない
#include "Player/TWGauntlet.h"

#include "Components/AudioComponent.h"
#include "Components/StaticMeshComponent.h"
#include "Engine/StaticMesh.h"
#include "Materials/MaterialInstanceDynamic.h"
#include "Player/TWHand.h"
#include "Player/TWPawn.h"
#include "Player/TWPlayerParts.h"
#include "Player/TWTracking.h"
#include "Systems/TWAssets.h"
#include "Systems/TWModel.h"
#include "Systems/TWModelDef.h"
#include "Systems/TWRegistry.h"
#include "Systems/TWSfx.h"

namespace
{
	constexpr double TWGauntlet_DrumRadius = 2.4;               // cm (LG2.json の deg_per_cm 23.87)
	// 鉤のメッシュは後端の環が原点で、先端が +X の 13 cm 先にある
	constexpr double TWGauntlet_HookLength = 13.0;
	constexpr double TWGauntlet_HookBite = 3.0;                 // 刺さった爪が面へ食い込む深さ
	constexpr double TWGauntlet_MarkerDeg = 1.6;

	// 模型の点が無いときの位置(掌の座標, 右手)。前腕の外側に沿う
	const FVector TWGauntlet_Muzzle(4.0, 5.5, 1.0);
	const FVector TWGauntlet_Display(-13.0, 6.0, 0.0);

	FLinearColor TWGauntlet_Color(uint8 R, uint8 G, uint8 B)
	{
		return FLinearColor(FColor(R, G, B, 255));
	}
}

UTWGauntlet::UTWGauntlet()
{
	PrimaryComponentTick.bCanEverTick = false;
}

void UTWGauntlet::Init(int32 InSide)
{
	Index = InSide;
	if (Model != nullptr || GetOwner() == nullptr)
	{
		return;
	}
	Model = NewObject<UTWModel>(GetOwner());
	Model->SetupAttachment(this);
	Model->RegisterComponent();
	if (const FTWModelDef* Def = TWFindModel(Index == 1 ? FName(TEXT("LG2_R")) : FName(TEXT("LG2_L"))))
	{
		Model->Build(Def, ETWModelCollision::None);
		DrumPart = Model->FindPart(TEXT("Drum"));
		NeedlePart = Model->FindPart(TEXT("Needle"));
		TubePart = Model->FindPart(TEXT("Tube"));
	}

	ClosedMesh = TWAssets::MeshOrNull(TEXT("SM_Hook_Closed"));
	OpenMesh = TWAssets::MeshOrNull(TEXT("SM_Hook_Open"));
	HookHead = TWAddPart(this, ClosedMesh, true);
	Cable = TWAddPart(this, TWAssets::MeshOrNull(TEXT("SM_Cable")), true);
	if (Cable != nullptr)
	{
		Cable->SetVisibility(false);
	}
	Marker = TWAddPart(this, TWAssets::MeshOrNull(TEXT("SM_FxQuad")), true);
	if (Marker != nullptr)
	{
		Marker->SetVisibility(false);
		if (UMaterialInterface* Look = TWAssets::Material(TEXT("M_Marker")))
		{
			MarkerMaterial = UMaterialInstanceDynamic::Create(Look, this);
			Marker->SetMaterial(0, MarkerMaterial);
		}
		// 他の半透明より手前に描く
		Marker->SetTranslucentSortPriority(20);
	}
	const UTWRegistry* Registry = UTWRegistry::Get(this);
	if (UTWSfx* Sfx = Registry != nullptr ? Registry->Sfx() : nullptr)
	{
		ReelLoop = Sfx->Loop(TEXT("S_Reel_Loop"), this, 0.0f, 1500.0f);
	}
}

FVector UTWGauntlet::MuzzleLocation() const
{
	const FVector Side(TWGauntlet_Muzzle.X, Index == 1 ? TWGauntlet_Muzzle.Y : -TWGauntlet_Muzzle.Y, TWGauntlet_Muzzle.Z);
	return GetComponentTransform().TransformPosition(Model != nullptr ? Model->Point(TEXT("muzzle"), Side) : Side);
}

FVector UTWGauntlet::MuzzleDirection() const
{
	// 先台を支えて前腕が寝ていても、狙うのは常にコントローラーの指す方向
	const AActor* Holder = GetOwner();
	const ATWPawn* Body = Cast<ATWPawn>(Holder);
	const UTWHand* Hand = Body != nullptr ? Body->Hand(Index) : nullptr;
	return Hand != nullptr ? Hand->GetForwardVector() : GetForwardVector();
}

FTransform UTWGauntlet::DisplayTransform() const
{
	// 腕時計と同じ読み方: 文字は肘から手へ進み、面は手の甲の側、上は小指側を向く
	const double M = Index == 1 ? 1.0 : -1.0;
	const FVector Fallback(TWGauntlet_Display.X, TWGauntlet_Display.Y * M, TWGauntlet_Display.Z);
	const FVector At = Model != nullptr ? Model->Point(TEXT("display"), Fallback) : Fallback;
	FVector Normal = FVector(0.0, M, 0.0);
	FVector Up = FVector(0.0, 0.0, Index == 1 ? 1.0 : -1.0);
	if (Model != nullptr && Model->HasPoint(TEXT("display_dir")))
	{
		Normal = Model->Point(TEXT("display_dir"), Normal);
	}
	if (Model != nullptr && Model->HasPoint(TEXT("display_up")))
	{
		Up = Model->Point(TEXT("display_up"), Up);
	}
	const FTransform& World = GetComponentTransform();
	return FTransform(World.GetRotation() * TWTracking::Facing(Normal, Up), World.TransformPosition(At));
}

double UTWGauntlet::PartMax(int32 Part, double Fallback) const
{
	const FTWModelDef* Def = Model != nullptr ? Model->Definition() : nullptr;
	return Def != nullptr && Def->Parts.IsValidIndex(Part) && Def->Parts[Part].Max > 0.0 ? Def->Parts[Part].Max : Fallback;
}

void UTWGauntlet::Update(double Dt, const FTWHook& Hook, const FTWMoveEvents& Events, double Reel, UTWHand* Hand)
{
	if (Hand != nullptr && Hand->Forearm() != nullptr && GetAttachParent() != Hand->Forearm())
	{
		AttachToComponent(Hand->Forearm(), FAttachmentTransformRules::SnapToTargetNotIncludingScale);
	}
	if (Model == nullptr)
	{
		return;
	}
	const bool bOut = Hook.State != ETWHookState::Idle;
	if (Events.bHookFired[Index])
	{
		Recoil = 1.0;
		Pressure = FMath::Max(0.0, Pressure - 0.22);
		LastLength = 0.0;
	}
	if (Events.bHookAttached[Index])
	{
		Wobble = 1.0;
	}
	if (Events.bYank[Index])
	{
		Wobble = FMath::Max(Wobble, 0.7);
	}

	// 糸巻き。刺さっている間は実際の長さの変化、飛んでいる間は繰り出す速さで回す
	const double Length = bOut ? FVector::Dist(MuzzleLocation(), Hook.Tip) : 0.0;
	const double Rate = bOut || LastLength > 1.0 ? FMath::Clamp((Length - LastLength) / Dt, -12000.0, 12000.0) : 0.0;
	LastLength = Length;
	ReelSpeed += (Rate - ReelSpeed) * TWExpAlpha(20.0, Dt);
	DrumAngle = FMath::Fmod(DrumAngle + FMath::RadiansToDegrees(ReelSpeed * Dt / TWGauntlet_DrumRadius), 360.0);
	if (DrumAngle < 0.0)
	{
		DrumAngle += 360.0;
	}

	const bool bPulling = Hook.State == ETWHookState::Attached && Reel > 0.05;
	Pressure = FMath::Clamp(Pressure + (bPulling ? -0.16 * Reel : 0.38) * Dt, 0.06, 1.0);
	Recoil *= 1.0 - TWExpAlpha(11.0, Dt);
	Wobble *= 1.0 - TWExpAlpha(3.5, Dt);
	Phase = FMath::Fmod(Phase + Dt * 95.0, 2.0 * PI);

	if (DrumPart != INDEX_NONE)
	{
		Model->SetMotion(DrumPart, DrumAngle);
	}
	if (NeedlePart != INDEX_NONE)
	{
		const double Shiver = bPulling ? 0.02 * FMath::Sin(Phase) : 0.0;
		Model->SetMotion(NeedlePart, FMath::Clamp(Pressure + Shiver, 0.0, 1.0) * PartMax(NeedlePart, 240.0));
	}
	if (TubePart != INDEX_NONE)
	{
		Model->SetMotion(TubePart, Recoil * PartMax(TubePart, 2.0));
	}
	UpdateCable(Dt, Hook);

	if (ReelLoop != nullptr)
	{
		const double Speed = FMath::Abs(ReelSpeed);
		const double Loud = bOut ? FMath::Clamp((Speed - 60.0) / 1600.0, 0.0, 1.0) : 0.0;
		ReelLoop->SetVolumeMultiplier(static_cast<float>(0.65 * Loud));
		ReelLoop->SetPitchMultiplier(static_cast<float>(0.75 + 0.65 * FMath::Clamp(Speed / 2600.0, 0.0, 1.0)));
	}
}

void UTWGauntlet::UpdateCable(double /*Dt*/, const FTWHook& Hook)
{
	const FVector From = MuzzleLocation();
	const bool bOut = Hook.State != ETWHookState::Idle;
	const FVector Line = Hook.Tip - From;
	const double Length = Line.Size();

	// 鉤の後端。撃つ前は筒の中に収まり、先だけが覗く
	FVector Tail = GetComponentTransform().TransformPosition(Model->Point(TEXT("hook_rest"), GetComponentTransform().InverseTransformPosition(From)));
	FVector Forward = GetForwardVector();
	if (bOut)
	{
		Forward = Hook.Dir;
		if (Hook.State == ETWHookState::Attached)
		{
			Forward = Hook.Dir - Hook.Normal * 0.8;
		}
		else if (Hook.State == ETWHookState::Returning && Length > 4.0)
		{
			Forward = Line;
		}
		Forward = Forward.GetSafeNormal(1.0e-8, GetForwardVector());
		Tail = Hook.Tip - Forward * (TWGauntlet_HookLength - (Hook.State == ETWHookState::Attached ? TWGauntlet_HookBite : 0.0));
	}
	// 撃った直後は後端がまだ筒の中にある
	const bool bRope = bOut && FVector::DotProduct(Tail - From, Line) > 2.0 * Length;
	if (Cable != nullptr)
	{
		Cable->SetVisibility(bRope);
		if (bRope)
		{
			// 張った瞬間の震え。端だけを揺らすと遠くほど目立たず、弦のように見える
			const FVector Across = GetUpVector() * (0.5 * Wobble * FMath::Sin(Phase));
			const FVector Start = From + Across;
			const FVector Dir = (Tail - Start).GetSafeNormal();
			Cable->SetWorldLocationAndRotation(Start, TWTracking::Facing(Dir, FVector::UpVector), false, nullptr, ETeleportType::None);
			Cable->SetWorldScale3D(FVector((Tail - Start).Size() / 100.0, 1.0, 1.0));
		}
	}
	if (HookHead != nullptr)
	{
		// SetStaticMesh は同じメッシュなら何もしない
		HookHead->SetStaticMesh(bOut && OpenMesh != nullptr ? OpenMesh.Get() : ClosedMesh.Get());
		HookHead->SetWorldLocationAndRotation(Tail, TWTracking::Facing(Forward, bOut ? FVector::UpVector : GetUpVector()), false, nullptr, ETeleportType::None);
	}
}

void UTWGauntlet::ShowTarget(bool bValid, const FVector& At, const FVector& Eye, bool bAssisted, bool bInRange, bool bEnemy)
{
	if (Marker == nullptr)
	{
		return;
	}
	const FVector ToEye = Eye - At;
	const double Distance = ToEye.Size();
	const bool bShow = bValid && bInRange && Distance > 60.0;
	Marker->SetVisibility(bShow);
	if (!bShow)
	{
		return;
	}
	const FVector Face = ToEye / Distance;
	// 面にめり込まないよう視線の側へ寄せ、見かけの大きさを一定にする
	const double Lift = FMath::Min(12.0, Distance * 0.02);
	const double Size = 2.0 * FMath::Tan(FMath::DegreesToRadians(TWGauntlet_MarkerDeg * 0.5)) * (Distance - Lift);
	Marker->SetWorldLocationAndRotation(At + Face * Lift, TWTracking::Facing(Face, FVector::UpVector), false, nullptr, ETeleportType::None);
	Marker->SetWorldScale3D(FVector(Size));
	const int32 Look = bEnemy ? 2 : (bAssisted ? 1 : 0);
	if (Look != MarkerLook && MarkerMaterial != nullptr)
	{
		MarkerLook = Look;
		MarkerMaterial->SetVectorParameterValue(TEXT("Color"), bEnemy ? TWGauntlet_Color(0xFF, 0x6A, 0x1E) : (bAssisted ? TWGauntlet_Color(0xD9, 0xA4, 0x41) : TWGauntlet_Color(0x3F, 0xB6, 0xA8)));
		MarkerMaterial->SetScalarParameterValue(TEXT("Alpha"), Look != 0 ? 1.0f : 0.8f);
	}
}
