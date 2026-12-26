// 弾倉・実包・早込め器。挿入口へ近づくと姿勢がそろい、押し込んだ分だけ銃へ入っていく
#include "Weapons/TWAmmo.h"

#include "Components/StaticMeshComponent.h"
#include "Engine/StaticMesh.h"
#include "Materials/MaterialInstanceDynamic.h"
#include "Player/TWHand.h"
#include "Player/TWPawn.h"
#include "Player/TWRig.h"
#include "Systems/TWAssets.h"
#include "Systems/TWModel.h"
#include "Systems/TWModelDef.h"
#include "Systems/TWSfx.h"
#include "Weapons/TWWeapon.h"

namespace TWAmmoTune
{
	constexpr double BlendTime = 0.07;
	constexpr double SeatAt = 0.9;               // 最後の数 mm は止め金が引き込む
	constexpr double SeatOnRelease = 0.5;        // 半分入っていれば、手を離しても掌底で押したことにする
	// 両手のコントローラーは 10 cm ほどでぶつかる。口の手前から吸い込み始め、奥まで押し切らなくても入り切るようにする
	constexpr double MagLead = 5.0;              // 口のこれだけ手前で差し込みが始まる (cm)
	constexpr double MagStroke = 6.5;            // 手がこれだけ進むと奥まで入る
	constexpr double LoaderLead = 4.0;
	constexpr double LoaderStroke = 4.5;
	constexpr double PalmSlide = 4.5;            // 入るにつれて手は底板へ滑り、掌で押す形になる
	constexpr double InsertTime = 0.12;          // 口の真横から来ても、必ずこの時間は滑り込んで見せる
	constexpr double LeaveSide = 6.0;            // 引き抜く途中で横へこれだけずれたら外れたとみなす (cm)
	constexpr double PushBack = 1.0;             // ここまで押し戻せば、また止め金に掛かる
	constexpr double RoundTime = 0.09;
	constexpr double RoundGap = 0.25;
	constexpr double PouchReach = 25.0;
	constexpr double Lifetime = 20.0;
}

ATWAmmo::ATWAmmo()
{
	LooseLife = TWAmmoTune::Lifetime;
}

UStaticMeshComponent* ATWAmmo::AddShown(const TCHAR* MeshName, const FVector& At)
{
	UStaticMeshComponent* Part = NewObject<UStaticMeshComponent>(this);
	Part->SetMobility(EComponentMobility::Movable);
	Part->SetCollisionEnabled(ECollisionEnabled::NoCollision);
	Part->SetupAttachment(Body);
	Part->RegisterComponent();
	Part->SetStaticMesh(TWAssets::Mesh(MeshName));
	Part->SetCastShadow(false);
	Part->SetRelativeLocation(At, false, nullptr, ETeleportType::None);
	return Part;
}

void ATWAmmo::Setup(FName WeaponId, ETWAmmoKind InKind, int32 InRounds)
{
	ItemId = WeaponId;
	AmmoKind = InKind;
	Count = FMath::Max(InRounds, 0);
	Def = TWFindWeapon(WeaponId);
	if (!Def)
	{
		return;
	}
	const bool bRound = AmmoKind == ETWAmmoKind::Round;
	const TCHAR* Main0 = bRound ? Def->RoundMesh : Def->MagMesh;
	UStaticMesh* Shape = *Main0 ? TWAssets::Mesh(Main0) : nullptr;
	if (UStaticMesh* const Dark = !bRound && Count == 0 ? TWAssets::MeshOrNull(FString::Printf(TEXT("SM_%s_MagEmpty"), *WeaponId.ToString())) : nullptr)
	{
		Shape = Dark;                            // 目盛りの消えた空の弾倉
	}
	SetBody(Shape, true, bRound ? 0.05f : 0.35f);

	if (UMaterialInstanceDynamic* Gauge = bRound ? nullptr : GlowOf(Body))
	{
		// 残量を目盛りで見せる弾倉。手に持っている間は減らない
		Gauge->SetScalarParameterValue(TEXT("Fill"), static_cast<float>(Count) / static_cast<float>(FMath::Max(Def->Gun.Capacity, 1)));
	}

	const UStaticMesh* RoundShape = *Def->RoundMesh ? TWAssets::Mesh(Def->RoundMesh) : nullptr;
	if (RoundShape)
	{
		RoundSize = FMath::Clamp(RoundShape->GetBounds().BoxExtent.X * 2.0, 1.5, 8.0);
	}
	if (*Def->RoundMesh)
	{
		// 弾倉は上の 2 発しか見えない。早込め器は全部見える
		const int32 Wanted = AmmoKind == ETWAmmoKind::Loader ? Def->MagRounds.Num() : (bRound ? 0 : FMath::Min(Def->MagRounds.Num(), 2));
		for (int32 Index = 0; Index < Wanted; ++Index)
		{
			Shown.Add(AddShown(Def->RoundMesh, Def->MagRounds[Index]));
		}
		for (int32 Index = 1; bRound && Index < Count; ++Index)
		{
			Shown.Add(AddShown(Def->RoundMesh, FVector(-0.8 * Index, 0.0, -2.2 * Index)));
		}
	}
	FVector FollowerAt = FVector::ZeroVector;
	if (AmmoKind == ETWAmmoKind::Magazine && Def->Model.FindPoint(TEXT("follower"), FollowerAt))
	{
		const FString Name = FString::Printf(TEXT("SM_%s_Follower"), *WeaponId.ToString());
		if (TWAssets::MeshOrNull(Name))
		{
			Follower = AddShown(*Name, FollowerAt);
		}
	}
	ShowRounds();
}

void ATWAmmo::ShowRounds()
{
	const bool bRound = AmmoKind == ETWAmmoKind::Round;
	for (int32 Index = 0; Index < Shown.Num(); ++Index)
	{
		Shown[Index]->SetVisibility(Index + (bRound ? 1 : 0) < Count, false);
	}
	if (Follower && Def)
	{
		FVector At = FVector::ZeroVector;
		FVector Travel = FVector::ZeroVector;
		Def->Model.FindPoint(TEXT("follower"), At);
		Def->Model.FindPoint(TEXT("follower_travel"), Travel);
		Follower->SetVisibility(Count < 2, false);
		Follower->SetRelativeLocation(At + Travel * (static_cast<double>(Count) / FMath::Max(Def->Gun.Capacity, 1)), false, nullptr, ETeleportType::None);
	}
}

void ATWAmmo::Consume(int32 N)
{
	Count = FMath::Max(Count - N, 0);
	ShowRounds();
	if (Count <= 0)
	{
		Vanish();
	}
}

void ATWAmmo::Refuse()
{
	UTWHand* Hand = Main.Get();
	if (!Hand || Cooldown > 0.0)
	{
		return;
	}
	Cooldown = 0.6;
	Hand->Haptic(0.3f, 0.02f);
	if (UTWSfx* Sound = Sfx())
	{
		Sound->Play(TEXT("S_Dry"), Hand->Palm(), 0.3f, 0.8f, 1000.0f);
	}
}

void ATWAmmo::GiveBack()
{
	UTWRig* Rig = Count > 0 ? FindRig() : nullptr;
	if (Rig)
	{
		Rig->AddReserve(ItemId, Count);
	}
	Count = 0;
}

void ATWAmmo::OnExpired()
{
	GiveBack();                                  // 落とした弾倉の残弾は、消えるときに弾帯へ戻る
	Super::OnExpired();
}

// --- 手から銃へ

ATWWeapon* ATWAmmo::FindGun() const
{
	const UTWHand* Hand = Main.Get();
	const UTWHand* Opposite = Hand ? Hand->Other() : nullptr;
	ATWWeapon* Gun = Opposite ? Cast<ATWWeapon>(Opposite->HeldItem()) : nullptr;
	return Gun && Gun->ItemId == ItemId ? Gun : nullptr;
}

FTransform ATWAmmo::HeldTransform(const UTWHand& Hand) const
{
	const FTransform Free = Super::HeldTransform(Hand);
	if (Blend <= 0.0)
	{
		return Free;
	}
	const double S = Blend * Blend * (3.0 - 2.0 * Blend);
	return FTransform(FQuat::Slerp(Free.GetRotation(), Guided.GetRotation(), S), FMath::Lerp(Free.GetLocation(), Guided.GetLocation(), S));
}

void ATWAmmo::PulledFrom(const ATWWeapon& Gun, const UTWHand& Hand, double Out)
{
	bLeaving = true;
	bClearing = true;
	LeaveOut = Out;
	LeaveFrom = Gun.InGun(Hand.Palm());
	Guided = GetActorTransform();
	GuidedInHand = Guided * Super::HeldTransform(Hand).Inverse();
	Blend = 1.0;
}

bool ATWAmmo::TickLeaving(ATWWeapon& Gun, const FTransform& Free)
{
	FVector At;
	FVector Dir;
	const UTWHand* Hand = Main.Get();
	if (!Hand || !Gun.Mouth(At, Dir))
	{
		bLeaving = false;
		bClearing = false;
		return false;
	}
	if (bLeaving)
	{
		// 掴んだ場所は人によって違う。掴んでからの動きだけを使い、挿入口に沿って滑らせる
		const FVector Way = Gun.PartPoint(TEXT("magwell_dir"), FVector::UpVector).GetSafeNormal(1.0e-8, FVector::UpVector);
		const FVector Moved = Gun.InGun(Hand->Palm()) - LeaveFrom;
		const double Along = FVector::DotProduct(Moved, Way);
		const double Out = LeaveOut - Along;
		if (Out <= TWAmmoTune::PushBack && Gun.Accepts(*this))
		{
			bLeaving = false;
			bClearing = false;
			Seat.bCaptured = true;               // 押し戻した。このまま入る
			SeatAlpha = 1.0;
			Guided = Gun.MagWorld(0.0);
			return true;
		}
		if (Out < Gun.SeatDepth && (Moved - Way * Along).Size() < TWAmmoTune::LeaveSide)
		{
			Guided = Gun.MagWorld(FMath::Max(Out, 0.0));
			return true;
		}
		bLeaving = false;
	}
	// 上端が口の下か横へ離れるまで待つ。中にある間の距離は数えない
	FVector Top = FVector::UpVector * 5.0;
	Def->Model.FindPoint(TEXT("mag_top"), Top);
	const FVector Offset = Free.TransformPosition(Top) - (At - Dir * TWAmmoTune::MagLead);
	const FVector Away = Offset - Dir * FMath::Max(FVector::DotProduct(Offset, Dir), 0.0);
	bClearing = Away.Size() < (Gun.AssistOn() ? 13.0 : 9.0) * 1.15;
	return bClearing;
}

void ATWAmmo::GuideMagazine(ATWWeapon& Gun, const FTransform& Free, double Dt)
{
	if (bLeaving || bClearing)
	{
		SeatAlpha = 0.0;
		if (TickLeaving(Gun, Free))
		{
			return;
		}
	}
	FVector At;
	FVector Dir;
	FVector Top = FVector::UpVector * 5.0;
	FVector Bottom = FVector::UpVector * -5.0;
	Def->Model.FindPoint(TEXT("mag_top"), Top);
	Def->Model.FindPoint(TEXT("mag_bottom"), Bottom);
	const bool bMouth = Gun.Mouth(At, Dir);
	const FVector TopWorld = Free.TransformPosition(Top);
	const bool bAssist = Gun.AssistOn();
	if (bMouth && bAssist && Count > 0 && Gun.Gun().HasMag() && Gun.Gun().MagRounds() == 0 && FVector::Dist(TopWorld, At) < 14.0)
	{
		Gun.DropMagazine(false);                      // 手助け: 空の弾倉が残っていれば先に落とす
	}
	if (!bMouth || !Gun.Accepts(*this))
	{
		if (bMouth && FVector::Dist(TopWorld, At) < 5.0)
		{
			Refuse();
		}
		Seat.bCaptured = false;
		SeatAlpha = 0.0;
		return;
	}
	Seat.Radius = bAssist ? 13.0 : 9.0;
	Seat.Angle = bAssist ? 85.0 : 62.0;
	Seat.Depth = TWAmmoTune::MagStroke;
	const double Limit = SeatAlpha + Dt / TWAmmoTune::InsertTime;
	SeatAlpha = Seat.Update(At - Dir * TWAmmoTune::MagLead, Dir, TopWorld, Free.TransformVectorNoScale(Top - Bottom));
	SeatAlpha = FMath::Min(SeatAlpha, Limit);
	if (Seat.bCaptured)
	{
		Guided = Gun.MagWorld((1.0 - SeatAlpha) * Gun.SeatDepth);
	}
}

void ATWAmmo::GuideLoader(ATWWeapon& Gun, const FTransform& Free, double Dt)
{
	FVector At;
	FVector Dir;
	const bool bAssist = Gun.AssistOn();
	const FVector Nose = Free.TransformPosition(FVector(RoundSize, 0.0, 0.0));
	const bool bMouth = Gun.Mouth(At, Dir);
	if (bMouth && bAssist && FVector::Dist(Nose, At) < 12.0)
	{
		bool bSpent = false;
		for (int32 Index = 0; Index < Def->Gun.Capacity; ++Index)
		{
			bSpent |= Gun.Gun().CylinderAt(Index) == ETWRound::Spent;
		}
		if (bSpent)
		{
			Gun.PullEjector();                   // 手助け: 空薬莢が残っていれば先に捨てる。撃っていない弾だけなら触らない
		}
	}
	if (!bMouth || !Gun.Accepts(*this))
	{
		if (bMouth && FVector::Dist(Nose, At) < 4.0)
		{
			Refuse();
		}
		Seat.bCaptured = false;
		SeatAlpha = 0.0;
		return;
	}
	Seat.Radius = bAssist ? 10.0 : 7.0;
	Seat.Angle = bAssist ? 80.0 : 58.0;
	Seat.Depth = TWAmmoTune::LoaderStroke;
	const double Limit = SeatAlpha + Dt / TWAmmoTune::InsertTime;
	SeatAlpha = Seat.Update(At - Dir * TWAmmoTune::LoaderLead, Dir, Nose, Free.TransformVectorNoScale(FVector::ForwardVector));
	SeatAlpha = FMath::Min(SeatAlpha, Limit);
	if (Seat.bCaptured)
	{
		// 6 発は 60 度ごとに合う。手のひねりに近い角度でそろえる
		const FQuat Drum = Gun.Model->PartWorld(Gun.Id.Cylinder).GetRotation();
		const FVector Up = Drum.UnrotateVector(Free.TransformVectorNoScale(FVector::UpVector));
		const double Step = 2.0 * UE_DOUBLE_PI / FMath::Max(Def->Gun.Capacity, 1);
		const double Roll = FMath::RoundToDouble(FMath::Atan2(-Up.Y, Up.Z) / Step) * Step;
		Guided = FTransform((Drum * FQuat(FVector::ForwardVector, Roll)).GetNormalized(), At - Dir * ((1.0 - SeatAlpha) * RoundSize));
	}
}

void ATWAmmo::GuideRound(ATWWeapon& Gun, const FTransform& Free, double Dt)
{
	const FTransform GunNow = Gun.GetActorTransform();
	const FVector Bore = GunNow.TransformVectorNoScale(FVector::ForwardVector);
	const double Reach = Gun.AssistOn() ? 9.0 : 6.0;
	const FVector Nose = Free.TransformPosition(FVector(RoundSize * 0.7, 0.0, 0.0));
	FVector Best = FVector::ZeroVector;
	double BestD = Reach;
	if (LoadT < 0.0)
	{
		const bool bAligned = FVector::DotProduct(Free.TransformVectorNoScale(FVector::ForwardVector), Bore) > 0.2;
		if (Cooldown > 0.0 || !bAligned || !Gun.Accepts(*this))
		{
			return;
		}
	}
	else
	{
		BestD = 1.0e9;                           // 滑り込み始めたら途中で放さない
	}
	FVector At;
	FVector Dir;
	const auto Consider = [&](const FVector& Where)
	{
		const double D = FVector::Dist(Nose, Where);
		if (D < BestD)
		{
			BestD = D;
			Best = Where;
		}
	};
	if (Def->Gun.Action == ETWAction::Revolver)
	{
		for (int32 Index = 0; Index < Def->Gun.Capacity; ++Index)
		{
			if (Gun.ChamberMouth(Index, At, Dir))
			{
				Consider(At);
			}
		}
	}
	else
	{
		if (Gun.Gun().MagRounds() < Def->Gun.Capacity && Gun.Mouth(At, Dir))
		{
			Consider(At);
		}
		if (Gun.PortMouth(At, Dir))
		{
			Consider(At);
		}
	}
	if (Best.IsNearlyZero())
	{
		LoadT = -1.0;
		return;
	}
	if (LoadT < 0.0)
	{
		LoadT = 0.0;
		if (UTWHand* Hand = Main.Get())
		{
			Hand->Haptic(0.2f, 0.015f);
		}
	}
	LoadT += Dt / TWAmmoTune::RoundTime;
	Guided = FTransform(GunNow.GetRotation(), Best - Bore * (RoundSize * (1.0 - 0.6 * FMath::Min(LoadT, 1.0))));
}

void ATWAmmo::Approach(double Dt)
{
	ATWWeapon* Gun = FindGun();
	ATWWeapon* Before = Near.Get();
	if (Gun != Before)
	{
		// 銃が動いた後の挿入口に合わせるため、銃より後に更新する
		if (Before)
		{
			RemoveTickPrerequisiteActor(Before);
		}
		if (Gun)
		{
			AddTickPrerequisiteActor(Gun);
		}
		Near = Gun;
		Seat.bCaptured = false;
		SeatAlpha = 0.0;
		LoadT = -1.0;
	}
	if (!Gun)
	{
		bLeaving = false;                        // 抜きかけのまま銃が手を離れた。弾倉を宙に残さない
		bClearing = false;
	}
	const UTWHand* Hand = Main.Get();
	const FTransform Free = Hand ? Super::HeldTransform(*Hand) : GetActorTransform();
	const bool bWas = Seat.bCaptured;
	if (Gun && Hand && Def)
	{
		switch (AmmoKind)
		{
		case ETWAmmoKind::Magazine:
			GuideMagazine(*Gun, Free, Dt);
			break;
		case ETWAmmoKind::Loader:
			GuideLoader(*Gun, Free, Dt);
			break;
		case ETWAmmoKind::Round:
			GuideRound(*Gun, Free, Dt);
			break;
		}
	}
	if (Seat.bCaptured && !bWas)
	{
		if (UTWHand* Holding = Main.Get())
		{
			Holding->Haptic(0.3f, 0.02f);
		}
	}
	const bool bGuided = Seat.bCaptured || bLeaving || LoadT >= 0.0;
	if (bGuided)
	{
		GuidedInHand = Guided * Free.Inverse();
	}
	else
	{
		Guided = GuidedInHand * Free;            // 口から外れた後は手と一緒に動かす。走っていても後ろに取り残さない
	}
	Blend = FMath::Clamp(Blend + (bGuided ? Dt : -Dt) / TWAmmoTune::BlendTime, 0.0, 1.0);
}

bool ATWAmmo::SeatNow()
{
	ATWWeapon* Gun = Near.Get();
	if (!Gun)
	{
		return false;
	}
	const bool bDone = AmmoKind == ETWAmmoKind::Magazine ? Gun->SeatMagazine(this) : Gun->SeatRound(this);
	Seat.bCaptured = false;
	SeatAlpha = 0.0;
	LoadT = -1.0;
	Cooldown = TWAmmoTune::RoundGap;
	return bDone;
}

void ATWAmmo::Tick(float DeltaSeconds)
{
	const double Dt = DeltaSeconds;
	Cooldown = FMath::Max(Cooldown - Dt, 0.0);
	if (State == ETWItemState::Held && Main.IsValid())
	{
		Approach(Dt);
	}
	else
	{
		Blend = 0.0;
		Seat.bCaptured = false;
		LoadT = -1.0;
	}
	Super::Tick(DeltaSeconds);
	if (State != ETWItemState::Held)
	{
		return;
	}
	UTWHand* Hand = AmmoKind == ETWAmmoKind::Magazine && Blend > 0.0 ? Main.Get() : nullptr;
	if (Hand)
	{
		const FTransform Slide(FQuat::Identity, FVector(-TWAmmoTune::PalmSlide * Blend * SeatAlpha, 0.0, 0.0));
		Hand->PinVisual(Slide * HeldOffset.Inverse() * GetActorTransform());
	}
	const ATWWeapon* Gun = Near.Get();
	const double Enough = Gun && Gun->AssistOn() ? 0.6 : TWAmmoTune::SeatAt;
	if ((Seat.bCaptured && SeatAlpha >= Enough) || LoadT >= 1.0)
	{
		SeatNow();
	}
}

void ATWAmmo::OnGrabbed(UTWHand& Hand)
{
	if (!Def)
	{
		return;
	}
	Blend = 0.0;
	Seat.bCaptured = false;
	SeatAlpha = 0.0;
	bLeaving = false;
	bClearing = false;
	LoadT = -1.0;
	Cooldown = 0.0;
	if (AmmoKind == ETWAmmoKind::Magazine)
	{
		HeldOffset = ATWWeapon::MagInPalm(*Def, Hand.IsRight());
		Hand.SetPose(ETWHandPose::Mag);
		return;
	}
	// 指先でつまむ (HANDS.json "Pinch")
	const FVector Finger(5.0, Hand.IsRight() ? -2.06 : 2.06, 0.97);
	FVector Hold = FVector::ZeroVector;
	if (AmmoKind == ETWAmmoKind::Loader)
	{
		Def->Model.FindPoint(TEXT("mag_knob"), Hold);
	}
	else if (const UStaticMesh* Shape = Body->GetStaticMesh())
	{
		Hold = Shape->GetBounds().Origin;
	}
	HeldOffset = FTransform(FQuat::Identity, Finger - Hold);
	Hand.SetPose(ETWHandPose::Pinch);
}

void ATWAmmo::OnReleased(UTWHand& Hand)
{
	if ((Seat.bCaptured && SeatAlpha >= TWAmmoTune::SeatOnRelease) || LoadT >= 0.0)
	{
		if (SeatNow() && (State == ETWItemState::Gone || Count <= 0))
		{
			Hand.Haptic(0.6f, 0.04f);
			return;
		}
	}
	const UTWRig* Rig = FindRig();
	if (Rig && FVector::Dist(Rig->SlotWorld(ETWSlot::Ammo).GetLocation(), Hand.Palm()) < TWAmmoTune::PouchReach)
	{
		GiveBack();
		if (UTWSfx* Sound = Sfx())
		{
			Sound->Play(TEXT("S_Holster"), Hand.Palm(), 0.4f, 1.2f, 1200.0f);
		}
		Hand.Haptic(0.3f, 0.025f);
		Vanish();
	}
}
