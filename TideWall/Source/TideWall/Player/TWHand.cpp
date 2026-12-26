// 片手の実装: 握る相手の選択と受け渡し、手の形、触覚
#include "Player/TWHand.h"

#include "Components/StaticMeshComponent.h"
#include "Core/TWMover.h"
#include "Engine/StaticMesh.h"
#include "GameFramework/PlayerController.h"
#include "Player/TWPawn.h"
#include "Player/TWPlayerParts.h"
#include "Player/TWRig.h"
#include "Systems/TWAssets.h"
#include "Systems/TWRegistry.h"
#include "Systems/TWSave.h"
#include "TideWall.h"
#include "Weapons/TWItem.h"

namespace
{
	/** Shapes の添字 */
	enum ETWHandShape : int32
	{
		TWHs_Curl = 0,                          // 0..4
		TWHs_Grip = 5,                          // T0..T2
		TWHs_Fore = 8,
		TWHs_Mag,
		TWHs_Pinch,
		TWHs_Climb,
		TWHs_Count
	};

	const TCHAR* const TWHand_ShapeNames[TWHs_Count] = {
		TEXT("Curl0"), TEXT("Curl1"), TEXT("Curl2"), TEXT("Curl3"), TEXT("Curl4"),
		TEXT("Grip_T0"), TEXT("Grip_T1"), TEXT("Grip_T2"),
		TEXT("Fore"), TEXT("Mag"), TEXT("Pinch"), TEXT("Climb")
	};

	/**
	 * 形ごとの前腕の姿勢 (SourceAssets/Data/HANDS.json の forearm_loc_R / forearm_quat_R)。
	 * 先台を下から支える形だけ前腕の向きが変わる。左手は Y について鏡像
	 */
	FTransform TWHand_Forearm(int32 Shape, bool bRight)
	{
		if (Shape != TWHs_Fore)
		{
			return FTransform::Identity;
		}
		const double M = bRight ? 1.0 : -1.0;
		return FTransform(FQuat(-0.717695 * M, 0.006404, -0.304854 * M, 0.626048).GetNormalized(), FVector(0.8205, 1.5643 * M, -1.4985));
	}

	constexpr double TWHand_GrabWindow = 0.14;  // 握り込みが少し早くても、この間に届けば掴む
}

UTWHand::UTWHand()
{
	PrimaryComponentTick.bCanEverTick = false;
}

void UTWHand::Init(int32 InSide)
{
	Index = InSide;
	Track.Reset();
	if (Visual != nullptr)
	{
		return;
	}
	Shapes.Reset();
	for (const TCHAR* Name : TWHand_ShapeNames)
	{
		Shapes.Add(TWAssets::MeshOrNull(FString::Printf(TEXT("SM_Hand_%s_%s"), IsRight() ? TEXT("R") : TEXT("L"), Name)));
	}
	if (Shapes[TWHs_Curl] == nullptr)
	{
		UE_LOG(LogTideWall, Warning, TEXT("SM_Hand_%s_* meshes are missing, the hand stays invisible"), IsRight() ? TEXT("R") : TEXT("L"));
	}
	Visual = TWAddPart(this, nullptr, false);
	if (Visual != nullptr)
	{
		ForearmRoot = NewObject<USceneComponent>(GetOwner());
		ForearmRoot->SetMobility(EComponentMobility::Movable);
		ForearmRoot->SetupAttachment(Visual);
		ForearmRoot->RegisterComponent();
		ShowShape(TWHs_Curl);
	}
}

ATWPawn* UTWHand::Pawn() const
{
	return Cast<ATWPawn>(GetOwner());
}

UTWHand* UTWHand::Other() const
{
	const ATWPawn* Body = Pawn();
	return Body != nullptr ? Body->Hand(1 - Index) : nullptr;
}

ATWItem* UTWHand::HeldItem() const
{
	return HeldIndex == 0 ? Cast<ATWItem>(Held.Get()) : nullptr;
}

void UTWHand::UpdatePose(const FTransform& PalmWorld, bool bInTracked, double Dt)
{
	bTracked = bInTracked;
	SetWorldLocationAndRotation(PalmWorld.GetLocation(), PalmWorld.GetRotation(), false, nullptr, ETeleportType::None);
	// 1 フレームに 2 度呼ばれる。移動が済んだ後の姿勢だけを軌跡に残す
	if (Dt > 0.0)
	{
		if (bTracked)
		{
			Track.Push(Dt, PalmWorld.GetLocation(), PalmWorld.GetRotation());
		}
		else
		{
			Track.Reset();
		}
	}
}

void UTWHand::SetMotionCut(bool bInCut)
{
	bMotionCut = bInCut;
	if (bInCut)
	{
		Track.Reset();
	}
}

FVector UTWHand::HandVelocity() const
{
	if (Track.Count >= 2)
	{
		return Track.Velocity();
	}
	// 見失った直後など。0 を返すと、走りながら放した物が体から見て後ろへ飛ぶ
	const ATWPawn* Body = Pawn();
	return Body != nullptr ? Body->Mover().Velocity : FVector::ZeroVector;
}

// ---------------------------------------------------------------------------------------------------------------------
// 握る・離す

bool UTWHand::Grab(UObject* Target, int32 Point)
{
	ITWGrabbable* Thing = Cast<ITWGrabbable>(Target);
	if (Thing == nullptr)
	{
		return false;
	}
	if (Held.IsValid())
	{
		// ホルスターは BeginGrab の中で中身を渡してくる。そのときは「離した」ことにしない
		if (bBeginning)
		{
			Forget();
		}
		else
		{
			Release();
		}
	}
	Held = Target;
	HeldIndex = Point;
	Pose = ETWHandPose::Grip;
	Hover.Reset();
	bWantGrab = false;

	const bool bOuter = !bBeginning;
	bBeginning = true;
	const bool bTaken = Thing->BeginGrab(*this, Point);
	if (bOuter)
	{
		bBeginning = false;
	}
	if (Held.Get() == Target && !bTaken)
	{
		Forget();
	}
	return Held.IsValid();
}

void UTWHand::Release()
{
	UObject* Was = Held.Get();
	const int32 Point = HeldIndex;
	// 先に手を空ける。EndGrab の中で別の物を持たされてもよい
	Forget();
	if (ITWGrabbable* Thing = Cast<ITWGrabbable>(Was))
	{
		Thing->EndGrab(*this, Point);
	}
}

void UTWHand::Forget()
{
	Held.Reset();
	HeldIndex = 0;
	Pose = ETWHandPose::Free;
	bPinned = false;
	bWantGrab = false;
}

bool UTWHand::FindBest(TWeakObjectPtr<UObject>& OutTarget, FTWGrabQuery& OutQuery) const
{
	OutTarget.Reset();
	OutQuery = FTWGrabQuery();
	double Best = 1.0e8;
	const auto Try = [&](UObject* Candidate)
	{
		const ITWGrabbable* Thing = Cast<ITWGrabbable>(Candidate);
		FTWGrabQuery Query;
		if (Thing == nullptr || !Thing->QueryGrab(*this, Query))
		{
			return;
		}
		// 近い 2 つの間で候補がちらつかないよう、前の候補を少しだけ優先する
		const bool bSame = Hover.Get() == Candidate && HoverQuery.Point == Query.Point;
		const double Score = Query.Score - (bSame ? 2.0 : 0.0);
		if (Score < Best)
		{
			Best = Score;
			OutTarget = Candidate;
			OutQuery = Query;
		}
	};

	if (const UTWRegistry* Registry = UTWRegistry::Get(this))
	{
		for (const TWeakObjectPtr<AActor>& Entry : Registry->Grabbables())
		{
			if (AActor* Actor = Entry.Get())
			{
				Try(Actor);
			}
		}
	}
	const ATWPawn* Body = Pawn();
	if (Body != nullptr)
	{
		Try(Body->Rig());
	}
	return OutTarget.IsValid();
}

void UTWHand::UpdateGrab(const FTWHandButtons& InButtons, double Dt)
{
	Btn = InButtons;
	if (!Held.IsValid() && (HeldIndex != 0 || Pose != ETWHandPose::Free))
	{
		Forget();                               // 持っていた物が消えた
	}

	if (Btn.GripButton.bPressed)
	{
		bWantGrab = true;
	}
	else if (!Btn.GripButton.bDown || Btn.GripButton.Held > TWHand_GrabWindow)
	{
		bWantGrab = false;
	}

	if (Held.IsValid())
	{
		if (!Btn.GripButton.bDown)
		{
			Release();
		}
		else if (ITWGrabbable* Thing = Cast<ITWGrabbable>(Held.Get()))
		{
			Thing->TickGrab(*this, HeldIndex, static_cast<float>(Dt));
		}
	}
	else if (bClimbing || !bTracked)
	{
		Hover.Reset();
		bWantGrab = false;
	}
	else
	{
		TWeakObjectPtr<UObject> Target;
		FTWGrabQuery Query;
		if (FindBest(Target, Query))
		{
			const bool bNew = Hover.Get() != Target.Get() || HoverQuery.Point != Query.Point;
			Hover = Target;
			HoverQuery = Query;
			if (bWantGrab)
			{
				if (Grab(Target.Get(), Query.Point))
				{
					Haptic(0.35f, 0.035f);
				}
				bWantGrab = false;
			}
			else if (bNew)
			{
				Haptic(0.15f, 0.02f);
			}
		}
		else
		{
			Hover.Reset();
		}
	}

	UpdateVisual(Dt);
	TickHaptics(Dt);
}

bool UTWHand::HoverPoint(FVector& Out) const
{
	if (Held.IsValid() || !Hover.IsValid())
	{
		return false;
	}
	Out = HoverQuery.At;
	return true;
}

// ---------------------------------------------------------------------------------------------------------------------
// 見た目

void UTWHand::PinVisual(const FTransform& World)
{
	bPinned = true;
	if (Visual != nullptr)
	{
		Visual->SetWorldLocationAndRotation(World.GetLocation(), World.GetRotation(), false, nullptr, ETeleportType::None);
	}
}

void UTWHand::ShowShape(int32 Shape)
{
	if (Shape == ShownShape || Visual == nullptr || !Shapes.IsValidIndex(Shape))
	{
		return;
	}
	ShownShape = Shape;
	// 一部の形だけ無いときは、開いた手で代用する
	UStaticMesh* Mesh = Shapes[Shape];
	Visual->SetStaticMesh(Mesh != nullptr ? Mesh : Shapes[TWHs_Curl].Get());
	const FTransform Arm = TWHand_Forearm(Shape, IsRight());
	ForearmRoot->SetRelativeLocationAndRotation(Arm.GetLocation(), Arm.GetRotation(), false, nullptr, ETeleportType::None);
}

void UTWHand::UpdateVisual(double Dt)
{
	if (Visual == nullptr)
	{
		return;
	}
	// 貼り付けは相手が毎フレーム更新する。前のフレームに呼ばれていなければ追跡位置へ戻す
	if (!bPinned)
	{
		Visual->SetRelativeLocationAndRotation(FVector::ZeroVector, FQuat::Identity, false, nullptr, ETeleportType::None);
	}
	bPinned = false;

	const double Wish = FMath::Max(static_cast<double>(Btn.Grip), 0.55 * static_cast<double>(Btn.Trigger));
	Curl += (Wish - Curl) * TWExpAlpha(24.0, Dt);

	int32 Shape = TWHs_Curl;
	if (bClimbing)
	{
		Shape = TWHs_Climb;
	}
	else
	{
		switch (Pose)
		{
		case ETWHandPose::Grip:
		{
			// 境目で行き来しないよう、戻る側に幅を持たせる
			const int32 Was = ShownShape - TWHs_Grip;
			const float Half = Was == 2 ? 0.44f : 0.54f;
			const float Touch = Was >= 1 && Was <= 2 ? 0.015f : 0.05f;
			Shape = TWHs_Grip + (Btn.Trigger > Half ? 2 : (Btn.Trigger > Touch ? 1 : 0));
			break;
		}
		case ETWHandPose::Fist:		// 刃物の柄やレバー。引き金に関係なく人差し指まで巻き付ける
			Shape = TWHs_Grip + 2;
			break;
		case ETWHandPose::Fore:
			Shape = TWHs_Fore;
			break;
		case ETWHandPose::Mag:
			Shape = TWHs_Mag;
			break;
		case ETWHandPose::Pinch:
			Shape = TWHs_Pinch;
			break;
		case ETWHandPose::Climb:
			Shape = TWHs_Climb;
			break;
		case ETWHandPose::Free:
		{
			const double Step = Curl * 4.0;
			const bool bKeep = ShownShape >= TWHs_Curl && ShownShape < TWHs_Grip && FMath::Abs(Step - (ShownShape - TWHs_Curl)) < 0.62;
			Shape = bKeep ? ShownShape : TWHs_Curl + FMath::Clamp(FMath::RoundToInt32(Step), 0, 4);
			break;
		}
		}
	}
	ShowShape(Shape);
	// 何も持たずに見失った手を、宙に置き去りにしない
	Visual->SetVisibility(bTracked || Held.IsValid());
}

// ---------------------------------------------------------------------------------------------------------------------
// 触覚

void UTWHand::Haptic(float Amplitude, float Seconds, float Frequency)
{
	if (HapticLeft <= 0.0 || Amplitude > HapticAmp + 0.01f)
	{
		HapticAmp = Amplitude;
		HapticFreq = Frequency;
		HapticLeft = Seconds;
	}
	else if (Amplitude > HapticAmp - 0.05f)
	{
		HapticLeft = FMath::Max(HapticLeft, static_cast<double>(Seconds));
	}
}

void UTWHand::SendHaptics(float Amplitude, float Frequency)
{
	const ATWPawn* Body = Pawn();
	APlayerController* Pc = Body != nullptr && !Body->IsFlat() ? Cast<APlayerController>(Body->GetController()) : nullptr;
	if (Pc != nullptr)
	{
		Pc->SetHapticsByValue(Frequency, Amplitude, IsRight() ? EControllerHand::Right : EControllerHand::Left);
	}
	HapticSent = Amplitude;
	HapticAge = 0.0;
}

void UTWHand::TickHaptics(double Dt)
{
	const ATWPawn* Body = Pawn();
	const UTWSave* Save = Body != nullptr ? Body->Settings() : nullptr;
	const float Scale = Save != nullptr ? Save->Haptics : 1.0f;
	const float Want = HapticLeft > 0.0 ? FMath::Clamp(HapticAmp * Scale, 0.0f, 1.0f) : 0.0f;
	HapticLeft -= Dt;
	HapticAge += Dt;
	// 値は次に送るまで残る。変わったときだけ送り、長く続くものは切れる前に送り直す
	const bool bChanged = FMath::Abs(Want - HapticSent) > 0.02f || (Want <= 0.0f && HapticSent > 0.0f);
	if (bChanged || (Want > 0.0f && HapticAge > 1.0))
	{
		SendHaptics(Want, Want > 0.0f ? HapticFreq : 0.0f);
	}
}

void UTWHand::StopHaptics()
{
	HapticLeft = 0.0;
	HapticAmp = 0.0f;
	SendHaptics(0.0f, 0.0f);
}
