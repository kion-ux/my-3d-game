// 銃の実体。FTWGun の状態を部品へ映し、両手の操作を機構の入力に変える
#include "Weapons/TWWeapon.h"

#include "CollisionQueryParams.h"
#include "Components/AudioComponent.h"
#include "Components/PointLightComponent.h"
#include "Components/StaticMeshComponent.h"
#include "Core/TWDirector.h"
#include "Core/TWMover.h"
#include "Enemies/TWEnemy.h"
#include "Engine/HitResult.h"
#include "Engine/Scene.h"
#include "Engine/StaticMesh.h"
#include "Engine/World.h"
#include "Materials/MaterialInstanceDynamic.h"
#include "Player/TWHand.h"
#include "Player/TWPawn.h"
#include "Player/TWRig.h"
#include "Systems/TWAssets.h"
#include "Systems/TWModel.h"
#include "Systems/TWRegistry.h"
#include "Systems/TWSave.h"
#include "Systems/TWSfx.h"
#include "Systems/TWVfx.h"
#include "TideWall.h"
#include "Weapons/TWAmmo.h"

namespace TWWeaponTune
{
	constexpr double LongPress = 0.35;
	constexpr double ActionReach = 10.5;         // コントローラー同士がぶつかる手前で届くように、少し広い
	constexpr double SupportReach = 11.0;
	constexpr double MagReach = 9.0;
	constexpr double CylinderReach = 10.0;
	constexpr double MagFree = 3.0;              // ここまで引けば弾倉が抜ける (cm)
	constexpr double StrokeGain = 1.12;          // 手の移動を少し大きく伝え、短い腕の動きでも引き切れる
	constexpr double EjectorTravel = 2.0;
	constexpr double CloseTravel = 2.2;
	constexpr double CraneTime = 0.12;
	constexpr double FlickRate = 9.0;            // rad/s
	constexpr double RackTime = 0.36;
	constexpr double FlashTime = 0.045;
	constexpr double Magnet = 0.6;               // 度
	constexpr double MagnetRange = 4000.0;
	constexpr int32 MaxPierce = 6;
	constexpr double LockStep = 0.07;            // 曲がる弾の的を探し直す間隔 (s)
	constexpr double HitHold = 0.07;             // コイル銃が当たった敵を止めて見せる秒
	constexpr double HandleOver = 5.0;           // ハンドルがこれより前なら、銃の上から掴む形 (cm)
	const FLinearColor ArcColor(0.12f, 1.0f, 0.90f, 1.0f);

	const FLinearColor TracerColor(1.0f, 0.72f, 0.36f, 1.0f);
	const FLinearColor SmokeColor(0.62f, 0.62f, 0.60f, 1.0f);
}

ATWWeapon::ATWWeapon()
{
	Model = CreateDefaultSubobject<UTWModel>(TEXT("Model"));
	Model->SetupAttachment(Body);
	Flash = CreateDefaultSubobject<UPointLightComponent>(TEXT("Flash"));
	Flash->SetupAttachment(Body);
	Flash->SetMobility(EComponentMobility::Movable);
	Flash->SetCastShadows(false);
	Flash->SetIntensityUnits(ELightUnits::Unitless);
	Flash->SetAttenuationRadius(420.0f);
	Flash->SetLightColor(FLinearColor(1.0f, 0.68f, 0.38f), true);
	Flash->SetVisibility(false, false);
	bLanyard = true;
	bHandOver = false;
}

// --- 準備

int32 ATWWeapon::PartIndex(const TCHAR* Name) const
{
	return Model ? Model->FindPart(Name) : INDEX_NONE;
}

double ATWWeapon::PartMax(int32 Part) const
{
	return Def && Def->Model.Parts.IsValidIndex(Part) ? Def->Model.Parts[Part].Max : 0.0;
}

void ATWWeapon::SetPart(int32 Part, double Value)
{
	if (Part != INDEX_NONE && FMath::Abs(Model->Motion(Part) - Value) > 1.0e-4)
	{
		Model->SetMotion(Part, Value);
	}
}

UStaticMeshComponent* ATWWeapon::MakeShown(USceneComponent* Parent, const TCHAR* MeshName)
{
	UStaticMeshComponent* Shown = NewObject<UStaticMeshComponent>(this);
	Shown->SetMobility(EComponentMobility::Movable);
	Shown->SetCollisionEnabled(ECollisionEnabled::NoCollision);
	Shown->SetupAttachment(Parent ? Parent : Body.Get());
	Shown->RegisterComponent();
	if (MeshName && *MeshName)
	{
		Shown->SetStaticMesh(TWAssets::Mesh(MeshName));
	}
	Shown->SetCastShadow(false);
	Shown->SetVisibility(false, false);
	return Shown;
}

FVector ATWWeapon::PartPoint(const TCHAR* Name, const FVector& Fallback) const
{
	return Model ? Model->Point(Name, Fallback) : Fallback;
}

void ATWWeapon::Setup(FName InId, bool bLoaded)
{
	ItemId = InId;
	Def = TWFindWeapon(InId);
	if (!Def)
	{
		UE_LOG(LogTideWall, Warning, TEXT("武器 %s の定義がありません"), *InId.ToString());
		return;
	}
	Rng = FTWRandom(GetUniqueID() + 77u);
	Mech.Init(Def->Gun, bLoaded);
	if (Def->Gun.bHasAuto)
	{
		Mech.CycleSelector();                    // 小銃は全自動から始める
		Mech.Events.Clear();
	}
	Model->Build(&Def->Model, ETWModelCollision::None);

	Id.Slide = PartIndex(TEXT("Slide"));
	Id.Carrier = PartIndex(TEXT("BoltCarrier"));
	Id.Bolt = PartIndex(TEXT("Bolt"));
	Id.Handle = PartIndex(TEXT("ChargingHandle"));
	Id.Pump = PartIndex(TEXT("Pump"));
	Id.Barrel = PartIndex(TEXT("Barrel"));
	Id.Trigger = PartIndex(TEXT("Trigger"));
	Id.TriggerBlade = PartIndex(TEXT("TriggerBlade"));
	Id.Stop = PartIndex(TEXT("SlideStop"));
	if (Id.Stop == INDEX_NONE)
	{
		Id.Stop = PartIndex(TEXT("BoltCatch"));
	}
	Id.Release = PartIndex(TEXT("MagRelease"));
	Id.Dust = PartIndex(TEXT("DustCover"));
	Id.Selector = PartIndex(TEXT("Selector"));
	Id.Hammer = PartIndex(TEXT("Hammer"));
	Id.Crane = PartIndex(TEXT("Crane"));
	Id.Cylinder = PartIndex(TEXT("Cylinder"));
	Id.Ejector = PartIndex(TEXT("Ejector"));
	Id.Latch = PartIndex(TEXT("Latch"));
	Id.Lifter = PartIndex(TEXT("Lifter"));

	const bool bPump = Def->Gun.Action == ETWAction::Pump;
	bLong = Def->Gun.Action == ETWAction::Gas || bPump;
	bArc = Def->Gun.SmartAngle > 0.0 || Def->Gun.ChargeTime > 0.0;
	bRackOver = Id.Handle == INDEX_NONE || PartPoint(TEXT("rack"), FVector::ZeroVector).X > TWWeaponTune::HandleOver;
	const int32 GlowPart = PartIndex(TEXT("Glow"));
	Glow = GlowPart != INDEX_NONE ? GlowOf(Model->PartMesh(GlowPart)) : nullptr;
	if (bArc)
	{
		Flash->SetLightColor(FLinearColor(0.30f, 0.95f, 1.0f), true);
	}

	// 物理の当たりは一番大きな固定部品のメッシュを借りる
	const TCHAR* Biggest = TEXT("");
	double Size = -1.0;
	for (const FTWPartDef& Part : Def->Model.Parts)
	{
		UStaticMesh* Candidate = Part.Motion == ETWMotion::None && Part.Attach.IsNearlyZero(0.01) && *Part.Mesh ? TWAssets::MeshOrNull(Part.Mesh) : nullptr;
		if (Candidate && Candidate->GetBounds().SphereRadius > Size)
		{
			Size = Candidate->GetBounds().SphereRadius;
			Biggest = Part.Mesh;
		}
	}
	SetBody(*Biggest ? TWAssets::Mesh(Biggest) : nullptr, false, bLong ? 3.2f : 1.0f);

	const FVector Mouth0 = PartPoint(TEXT("magwell"), Def->MagSeat);
	const FVector Dir0 = PartPoint(TEXT("magwell_dir"), FVector::UpVector).GetSafeNormal(1.0e-8, FVector::UpVector);
	const FVector Top0 = Def->MagSeat + PartPoint(TEXT("mag_top"), FVector::UpVector * 5.0);
	SeatDepth = FMath::Clamp(FVector::DotProduct(Top0 - Mouth0, Dir0), 4.0, 14.0);

	if (*Def->MagMesh && !bPump && Def->Gun.Action != ETWAction::Revolver)
	{
		SeatedMag = MakeShown(Body, Def->MagMesh);
		Gauge = GlowOf(SeatedMag);
		EmptyMag = TWAssets::MeshOrNull(FString::Printf(TEXT("SM_%s_MagEmpty"), *InId.ToString()));
		for (int32 Index = 0; Index < FMath::Min(Def->MagRounds.Num(), 2); ++Index)
		{
			UStaticMeshComponent* Round = MakeShown(SeatedMag, Def->RoundMesh);
			Round->SetRelativeLocation(Def->MagRounds[Index], false, nullptr, ETeleportType::None);
			SeatedRounds.Add(Round);
		}
		const FString FollowerName = FString::Printf(TEXT("SM_%s_Follower"), *InId.ToString());
		if (UStaticMesh* FollowerMesh = Model->HasPoint(TEXT("follower")) ? TWAssets::MeshOrNull(FollowerName) : nullptr)
		{
			Follower = MakeShown(SeatedMag, nullptr);
			Follower->SetStaticMesh(FollowerMesh);
		}
	}
	if (Def->Gun.Action == ETWAction::Revolver)
	{
		USceneComponent* Drum = Id.Cylinder != INDEX_NONE ? Model->PartMesh(Id.Cylinder) : nullptr;
		for (int32 Index = 0; Index < Def->Gun.Capacity; ++Index)
		{
			UStaticMeshComponent* Round = MakeShown(Drum, nullptr);
			Round->SetRelativeLocation(PartPoint(*FString::Printf(TEXT("chamber%d"), Index), FVector::ZeroVector), false, nullptr, ETeleportType::None);
			CylinderRounds.Add(Round);
		}
	}
	else
	{
		ChamberRound = MakeShown(Body, nullptr);
		ChamberRound->SetRelativeLocation(PartPoint(TEXT("chamber"), FVector::ZeroVector), false, nullptr, ETeleportType::None);
	}
	Flash->SetRelativeLocation(PartPoint(TEXT("muzzle"), FVector::ForwardVector * 20.0) + FVector(6.0, 0.0, 2.0), false, nullptr, ETeleportType::None);
	Animate(0.0);
	ShowRounds();
}

// --- 姿勢

FTransform ATWWeapon::AimFrame() const
{
	const UTWHand* Hand = Main.Get();
	if (!Hand)
	{
		return GetActorTransform();
	}
	FQuat Rot = Hand->GetComponentQuat();
	if (AimAlpha > 0.0)
	{
		const double S = AimAlpha * AimAlpha * (3.0 - 2.0 * AimAlpha);
		Rot = Rot * FQuat::Slerp(FQuat::Identity, AimOffset, S);
	}
	return FTransform(Rot, Hand->Palm());
}

FVector ATWWeapon::InGun(const FVector& World) const
{
	return AimFrame().InverseTransformPosition(World);
}

FTransform ATWWeapon::HeldTransform(const UTWHand& /*Hand*/) const
{
	const FQuat Kick = FRotator(Recoil.Rot.Y, Recoil.Rot.Z, Recoil.Rot.X).Quaternion();
	return FTransform(Kick, Recoil.Pos) * AimFrame();
}

FTransform ATWWeapon::MuzzleWorld() const
{
	return FTransform(FQuat::Identity, PartPoint(TEXT("muzzle"), FVector::ForwardVector * 20.0)) * GetActorTransform();
}

void ATWWeapon::UpdateAim(double Dt)
{
	bool bWant = false;
	const UTWHand* MainHandNow = Main.Get();
	const UTWHand* OffHand = Off.Get();
	if (MainHandNow && OffHand && bLong && OffPoint == ETWGunPoint::Support && OffStart.X > 10.0)
	{
		// 掴んだ位置をそのまま支点にする。先台を引けば支点も一緒に下がる
		FVector SupportLocal = OffStart;
		SupportLocal.X = FMath::Max(SupportLocal.X - (Def->Gun.Action == ETWAction::Pump ? Mech.ActionPos() - OffStartPos : 0.0), 8.0);
		bool bValid = false;
		const FQuat MainRot = MainHandNow->GetComponentQuat();
		const FQuat Aim = TWTwoHandAim(MainHandNow->Palm(), MainRot, OffHand->Palm(), SupportLocal, 60.0, bValid);
		if (bValid)
		{
			AimOffset = (MainRot.Inverse() * Aim).GetNormalized();
			bWant = true;
		}
	}
	AimAlpha = FMath::Clamp(AimAlpha + (bWant ? Dt : -Dt) / 0.09, 0.0, 1.0);
}

FTransform ATWWeapon::MagWorld(double Out) const
{
	const FVector Dir = PartPoint(TEXT("magwell_dir"), FVector::UpVector).GetSafeNormal(1.0e-8, FVector::UpVector);
	return FTransform(FQuat::Identity, Def->MagSeat - Dir * Out) * GetActorTransform();
}

FTransform ATWWeapon::MagInPalm(const FTWWeaponDef& InDef, bool bRight)
{
	// 手の形 "Mag": 底板の中心・送り口の向き・弾頭側 (HANDS.json)
	const double Side = bRight ? 1.0 : -1.0;
	const FVector Base(-2.96, -2.96 * Side, 0.9);
	FVector Top = FVector::UpVector * 5.0;
	FVector Bottom = FVector::UpVector * -5.0;
	InDef.Model.FindPoint(TEXT("mag_top"), Top);
	InDef.Model.FindPoint(TEXT("mag_bottom"), Bottom);
	const FVector Along = (Top - Bottom).GetSafeNormal(1.0e-8, FVector::UpVector);
	const FVector Front = TWPlanar(FVector::ForwardVector, Along, FVector::RightVector);
	const FQuat Rot = AlignAxes(Along, Front, FVector::ForwardVector, FVector(0.0, Side, 0.0));
	return FTransform(Rot, Base - Rot.RotateVector(Bottom));
}

// --- 毎フレーム

void ATWWeapon::Tick(float DeltaSeconds)
{
	const double Dt = DeltaSeconds;
	if (Def)
	{
		Recoil.Tick(Dt, Def->Gun.Recover);
		UpdateAim(Dt);
	}
	Super::Tick(DeltaSeconds);
	if (!Def || State == ETWItemState::Gone)
	{
		return;
	}

	TriggerNow = 0.0;
	if (const UTWHand* Hand = State == ETWItemState::Held ? Main.Get() : nullptr)
	{
		const ATWPawn* Pawn = Hand->Pawn();
		if (Pawn && !Pawn->IsDead())
		{
			const double Pull = Hand->Buttons().Trigger;
			HandleLower(Dt);                     // 弾倉を抜くと溜めが止まるので、引き金より先
			bNeedRelease = bNeedRelease && Pull > 0.3;
			TriggerNow = bNeedRelease ? 0.0 : Pull;
		}
	}

	Mech.Tick(Dt, TriggerNow);
	if (Def->Gun.Action == ETWAction::Revolver)
	{
		TickRevolver(Dt);
	}
	TickAuto(Dt);
	TickRack(Dt);
	TickLock(Dt);
	TickCharge(Dt);
	if (Mech.Events.Shots > 0)
	{
		Fire(Mech.Events.Shots);
		if (UTWHand* Hand = Main.Get())
		{
			// 跳ね上がりを閃光と同じフレームに見せる
			const FTransform Kicked = HeldTransform(*Hand);
			SetActorTransform(Kicked, false, nullptr, ETeleportType::None);
			Hand->PinVisual(Kicked);
		}
	}
	PushEvents();

	IdleT = State == ETWItemState::Holstered ? IdleT + Dt : 0.0;
	if (IdleT < 0.6)
	{
		Animate(Dt);
		ShowRounds();
		TickGlow(Dt);
	}
	PinOff();

	if (FlashLeft > 0.0)
	{
		FlashLeft -= Dt;
		if (FlashLeft <= 0.0)
		{
			Flash->SetVisibility(false, false);
		}
	}
}

void ATWWeapon::FollowHand()
{
	if (Def)
	{
		UpdateAim(0.0);
	}
	Super::FollowHand();
	PinOff();
}

void ATWWeapon::Buzz(float Amplitude, float Seconds, bool bBoth)
{
	if (UTWHand* Hand = Main.Get())
	{
		Hand->Haptic(Amplitude, Seconds);
	}
	if (UTWHand* Hand = bBoth ? Off.Get() : nullptr)
	{
		Hand->Haptic(Amplitude, Seconds);
	}
}

bool ATWWeapon::AssistOn() const
{
	const UTWHand* Hand = Main.Get();
	const ATWPawn* Pawn = Hand ? Hand->Pawn() : nullptr;
	const UTWSave* Save = Pawn ? Pawn->Settings() : nullptr;
	return Save && Save->ReloadAssist > 0;
}

// --- 手元の操作

void ATWWeapon::HandleLower(double /*Dt*/)
{
	const FTWButton& Lower = Main->Buttons().Lower;
	if (Lower.bPressed)
	{
		bLowerDone = false;
		LowerHeld = 0.0;
	}
	if (Lower.bDown)
	{
		LowerHeld = Lower.Held;
		if (!bLowerDone && LowerHeld >= TWWeaponTune::LongPress)
		{
			bLowerDone = true;
			PressLower(true);
		}
	}
	else if (Lower.bReleased && !bLowerDone)
	{
		bLowerDone = true;
		PressLower(false);
	}
}

void ATWWeapon::PressLower(bool bLongPress)
{
	if (!Def || AutoT >= 0.0)
	{
		return;
	}
	if (Def->Gun.Action == ETWAction::Revolver)
	{
		if (bLongPress)
		{
			Mech.CockHammer();
		}
		else if (Mech.IsCylinderOpen())
		{
			Mech.CloseCylinder();
		}
		else
		{
			Mech.OpenCylinder();
		}
		return;
	}
	if (Def->Gun.Action == ETWAction::Pump)
	{
		return;
	}
	if (bLongPress && (Def->Gun.bHasAuto || Def->Gun.bHasSafe))
	{
		Mech.CycleSelector();
		return;
	}
	// 空の弾倉が挿さったままの遊底は閉じない。閉じても薬室は空で、次の弾倉のあとに余計な一手が増えるだけ
	if (!bLongPress && Mech.IsLocked() && Mech.HasMag() && Mech.MagRounds() > 0)
	{
		Mech.ReleaseLock();
		Buzz(0.5f, 0.03f, false);
	}
	else if (Mech.HasMag())
	{
		DropMagazine(false);
	}
	else
	{
		Buzz(0.15f, 0.02f, false);
	}
}

ATWAmmo* ATWWeapon::SpawnMagazine(int32 InRounds, const FTransform& At)
{
	UWorld* World = GetWorld();
	if (!World)
	{
		return nullptr;
	}
	FActorSpawnParameters Params;
	Params.SpawnCollisionHandlingOverride = ESpawnActorCollisionHandlingMethod::AlwaysSpawn;
	ATWAmmo* Ammo = World->SpawnActor<ATWAmmo>(ATWAmmo::StaticClass(), At.GetLocation(), At.GetRotation().Rotator(), Params);
	if (Ammo)
	{
		Ammo->Setup(ItemId, ETWAmmoKind::Magazine, InRounds);
	}
	return Ammo;
}

void ATWWeapon::DropMagazine(bool bPocket)
{
	const FTransform At = MagWorld(0.0);
	int32 Left = 0;
	if (!Mech.RemoveMag(Left))
	{
		return;
	}
	MagLeft();
	if (bPocket)
	{
		AddReserveToRig(Left);
		Left = 0;
	}
	if (UTWHand* Hand = Off.Get(); Hand && OffPoint == ETWGunPoint::Mag)
	{
		Hand->Release();
	}
	const FVector Dir = PartPoint(TEXT("magwell_dir"), FVector::UpVector);
	const FVector Carry = Main.IsValid() ? Main->HandVelocity() : FVector::ZeroVector;
	if (ATWAmmo* Ammo = SpawnMagazine(Left, At))
	{
		// 弾倉口に沿って滑り出てから落ちる
		Ammo->Drop(Carry - At.TransformVectorNoScale(Dir) * 110.0, At.TransformVectorNoScale(FVector::RightVector) * Rng.Range(-2.0, 2.0));
	}
	else
	{
		AddReserveToRig(Left);
	}
	Buzz(0.35f, 0.03f, false);
}

void ATWWeapon::MagLeft()
{
	ReleaseClock = 0.16;
	// 引き金を戻すまで溜め直さない。薬室に残った 1 発は、引き直せば残りの電力で撃てる
	bNeedRelease |= Mech.IsCharging();
}

void ATWWeapon::AddReserveToRig(int32 InRounds)
{
	UTWRig* Rig = InRounds > 0 ? FindRig() : nullptr;
	if (Rig)
	{
		Rig->AddReserve(ItemId, InRounds);
	}
}

// --- 装填

bool ATWWeapon::Mouth(FVector& OutAt, FVector& OutDir) const
{
	if (!Def)
	{
		return false;
	}
	if (Def->Gun.Action == ETWAction::Revolver)
	{
		if (!Mech.IsCylinderOpen() || CraneOpen < 0.7 || Id.Cylinder == INDEX_NONE)
		{
			return false;
		}
		const FTransform Drum = Model->PartWorld(Id.Cylinder);
		OutAt = Drum.TransformPosition(Def->MagSeat);
		OutDir = Drum.TransformVectorNoScale(FVector::ForwardVector);
		return true;
	}
	const FTransform Now = GetActorTransform();
	OutAt = Now.TransformPosition(PartPoint(TEXT("magwell"), Def->MagSeat));
	OutDir = Now.TransformVectorNoScale(PartPoint(TEXT("magwell_dir"), FVector::UpVector)).GetSafeNormal(1.0e-8, FVector::UpVector);
	return true;
}

bool ATWWeapon::PortOpen() const
{
	// 機構が受け付けるときだけ吸い寄せる。引き切っていない口へ誘うと、弾が入っては弾かれるのを繰り返す
	return Def && Def->Gun.Action == ETWAction::Pump && Mech.CanLoadChamber();
}

bool ATWWeapon::PortMouth(FVector& OutAt, FVector& OutDir) const
{
	if (!PortOpen())
	{
		return false;
	}
	const FTransform Now = GetActorTransform();
	OutAt = Now.TransformPosition(PartPoint(TEXT("eject"), PartPoint(TEXT("chamber"), FVector::ZeroVector)));
	OutDir = -Now.TransformVectorNoScale(PartPoint(TEXT("eject_dir"), FVector::RightVector)).GetSafeNormal(1.0e-8, FVector::RightVector);
	return true;
}

bool ATWWeapon::ChamberMouth(int32 Slot, FVector& OutAt, FVector& OutDir) const
{
	if (!Mouth(OutAt, OutDir) || Mech.CylinderAt(Slot) != ETWRound::None)
	{
		return false;
	}
	const FTransform Drum = Model->PartWorld(Id.Cylinder);
	OutAt = Drum.TransformPosition(PartPoint(*FString::Printf(TEXT("chamber%d"), Slot), Def->MagSeat));
	return true;
}

bool ATWWeapon::Accepts(const ATWAmmo& Ammo) const
{
	if (!Def || Ammo.ItemId != ItemId || State != ETWItemState::Held || Ammo.Rounds() < 0 || AutoT >= 0.0)
	{
		return false;
	}
	if (Ammo.Kind() == ETWAmmoKind::Magazine)
	{
		return Mech.CanInsertMag();
	}
	if (Ammo.Rounds() <= 0)
	{
		return false;
	}
	if (Def->Gun.Action == ETWAction::Pump)
	{
		return Mech.MagRounds() < Def->Gun.Capacity || PortOpen();
	}
	if (Def->Gun.Action == ETWAction::Revolver && Mech.IsCylinderOpen())
	{
		for (int32 Index = 0; Index < Def->Gun.Capacity; ++Index)
		{
			if (Mech.CylinderAt(Index) == ETWRound::None)
			{
				return true;
			}
		}
	}
	return false;
}

bool ATWWeapon::SeatMagazine(ATWAmmo* Mag)
{
	if (!Mag || !Accepts(*Mag) || !Mech.InsertMag(Mag->Rounds()))
	{
		return false;
	}
	UTWHand* Hand = Mag->MainHand();
	Mag->Vanish();
	if (Hand)
	{
		Hand->Haptic(0.8f, 0.05f);
	}
	Buzz(0.8f, 0.05f, false);
	if (AssistOn() && Mech.MagRounds() > 0 && Mech.Chamber() != ETWRound::Live)
	{
		if (!Mech.ReleaseLock())
		{
			StartRack();
		}
	}
	return true;
}

bool ATWWeapon::SeatRound(ATWAmmo* Round)
{
	if (!Round || !Accepts(*Round))
	{
		return false;
	}
	UTWHand* Hand = Round->MainHand();
	int32 Used = 0;
	if (Def->Gun.Action == ETWAction::Pump)
	{
		FVector PortAt;
		FVector PortDir;
		FVector TubeAt;
		FVector TubeDir;
		const FVector Here = Round->GetActorLocation();
		const bool bPort = PortMouth(PortAt, PortDir);
		const bool bNearPort = bPort && Mouth(TubeAt, TubeDir) && FVector::DistSquared(Here, PortAt) < FVector::DistSquared(Here, TubeAt);
		if (bNearPort || (bPort && Mech.MagRounds() >= Def->Gun.Capacity))
		{
			Used = Mech.LoadChamber() ? 1 : 0;
		}
		else
		{
			Used = Mech.LoadTube() ? 1 : 0;
		}
	}
	else if (Round->Kind() == ETWAmmoKind::Loader)
	{
		while (Used < Round->Rounds() && Mech.LoadCylinder(INDEX_NONE))
		{
			++Used;
		}
	}
	else
	{
		int32 Best = INDEX_NONE;
		double BestD = 1.0e12;
		for (int32 Index = 0; Index < Def->Gun.Capacity; ++Index)
		{
			FVector At;
			FVector Dir;
			if (ChamberMouth(Index, At, Dir))
			{
				const double D = FVector::DistSquared(At, Round->GetActorLocation());
				if (D < BestD)
				{
					Best = Index;
					BestD = D;
				}
			}
		}
		Used = Best != INDEX_NONE && Mech.LoadCylinder(Best) ? 1 : 0;
	}
	if (Used <= 0)
	{
		return false;
	}
	const bool bLoader = Round->Kind() == ETWAmmoKind::Loader;
	Round->Consume(Used);
	if (Hand)
	{
		Hand->Haptic(bLoader ? 0.7f : 0.5f, 0.035f);
	}
	Buzz(bLoader ? 0.6f : 0.3f, 0.03f, false);
	if (bLoader && AssistOn())
	{
		Mech.CloseCylinder();
	}
	return true;
}

// --- 握り

bool ATWWeapon::QueryGrab(const UTWHand& Hand, FTWGrabQuery& Out) const
{
	if (State != ETWItemState::Held || !Def || Main.Get() == &Hand)
	{
		return State != ETWItemState::Held && Super::QueryGrab(Hand, Out);
	}
	if (Off.IsValid() || AutoT >= 0.0)
	{
		return false;
	}
	bool bFound = false;
	const FTransform Now = GetActorTransform();
	const FVector Local = InGun(Hand.Palm());
	const auto Offer = [&](int32 Point, const FVector& At, double Reach, double Bias)
	{
		const double D = FVector::Dist(Local, At);
		if (D <= Reach && D + Bias < Out.Score)
		{
			Out.Point = Point;
			Out.Score = D + Bias;
			Out.At = Now.TransformPosition(At);
			bFound = true;
		}
	};
	Out.Score = 1.0e9;

	const bool bPump = Def->Gun.Action == ETWAction::Pump;
	const bool bRevolver = Def->Gun.Action == ETWAction::Revolver;
	const FVector Support = PartPoint(TEXT("support"), FVector(4.0, 0.0, 0.0));
	if (bLong)
	{
		// ハンドガードは長い。線分のどこを掴んでもよい
		const double Half = bPump ? 6.0 : 9.0;
		const double Shift = bPump ? -Mech.ActionPos() : 0.0;
		const FVector At(FMath::Clamp(Local.X, Support.X + Shift - Half, Support.X + Shift + Half), Support.Y, Support.Z);
		Offer(ETWGunPoint::Support, At, TWWeaponTune::SupportReach, 0.0);
	}
	else if (!Mech.IsCylinderOpen())
	{
		Offer(ETWGunPoint::Support, Support, TWWeaponTune::SupportReach, 1.0);
	}
	if (!bPump && !bRevolver)
	{
		// 小銃のハンドルは遊底が下がっていても前にある
		const FVector Rack = PartPoint(TEXT("rack"), FVector(-1.0, 0.0, 6.0)) - FVector(Id.Handle == INDEX_NONE ? Mech.ActionPos() : 0.0, 0.0, 0.0);
		Offer(ETWGunPoint::Action, Rack, TWWeaponTune::ActionReach, -1.0);
		if (Mech.HasMag())
		{
			const FVector Bottom = Def->MagSeat + PartPoint(TEXT("mag_bottom"), FVector::UpVector * -5.0);
			Offer(ETWGunPoint::Mag, Bottom, TWWeaponTune::MagReach, bLong ? 0.0 : 3.0);
		}
	}
	if (bRevolver && Mech.IsCylinderOpen() && Id.Cylinder != INDEX_NONE)
	{
		const FVector Drum = Now.InverseTransformPosition(Model->PartWorld(Id.Cylinder).GetLocation());
		Offer(ETWGunPoint::Cylinder, Drum + FVector(3.0, 0.0, 0.0), TWWeaponTune::CylinderReach, -3.0);
	}
	return bFound;
}

bool ATWWeapon::BeginGrab(UTWHand& Hand, int32 Point)
{
	if (Point == ETWGunPoint::Grip)
	{
		if (State == ETWItemState::Held && Main.IsValid() && Main.Get() != &Hand)
		{
			return false;
		}
		if (!Super::BeginGrab(Hand, 0))
		{
			return false;
		}
		bNeedRelease = Hand.Buttons().Trigger > 0.3f;
		bLowerDone = true;                       // 抜く前から押していたボタンは数えない
		AimAlpha = 0.0;
		Recoil = FTWRecoil();
		return true;
	}
	if (State != ETWItemState::Held || !Def || Off.IsValid() || Main.Get() == &Hand || AutoT >= 0.0)
	{
		return false;
	}
	if (Point == ETWGunPoint::Mag && !Mech.HasMag())
	{
		return false;
	}
	Off = &Hand;
	OffPoint = Point;
	OffStart = InGun(Hand.Palm());
	OffStartPos = Mech.ActionPos();
	OffRawX = OffStart.X;
	OffHoldX = OffStart.X + (Def->Gun.Action == ETWAction::Pump ? OffStartPos : 0.0);
	MagPull = 0.0;
	EjectPush = 0.0;
	bEjectDone = false;
	const bool bPumpHand = Def->Gun.Action == ETWAction::Pump && Point == ETWGunPoint::Support;
	if (bPumpHand || Point == ETWGunPoint::Action)
	{
		RackT = -1.0;
		Mech.GrabAction(true);
	}
	Hand.SetPose(Point == ETWGunPoint::Mag ? ETWHandPose::Mag : (Point == ETWGunPoint::Action && !bRackOver ? ETWHandPose::Pinch : ETWHandPose::Fore));
	Hand.Haptic(0.3f, 0.025f);
	if (UTWSfx* Sound = Sfx())
	{
		Sound->Play(TEXT("S_Grab"), Hand.Palm(), 0.35f, 1.1f, 1200.0f);
	}
	return true;
}

void ATWWeapon::TickGrab(UTWHand& Hand, int32 Point, float Dt)
{
	if (Off.Get() != &Hand || !Def)
	{
		Super::TickGrab(Hand, Point, Dt);
		return;
	}
	const FVector Local = InGun(Hand.Palm());
	const FVector Moved = Local - OffStart;
	const bool bPump = Def->Gun.Action == ETWAction::Pump;

	if (Point == ETWGunPoint::Action || (bPump && Point == ETWGunPoint::Support))
	{
		const double Travel = Def->Gun.ActionTravel;
		const double HandTravel = Id.Handle != INDEX_NONE ? FMath::Max(PartMax(Id.Handle), 1.0) : Travel;
		const double Gain = Travel / HandTravel * TWWeaponTune::StrokeGain;
		double Want = OffStartPos - Moved.X * Gain;
		// 行程の端を越えて動いた分は忘れ、折り返した瞬間から動くようにする
		if (Want < 0.0 || Want > Travel)
		{
			const double Clamped = FMath::Clamp(Want, 0.0, Travel);
			OffStart.X += (Clamped - Want) / Gain;
			Want = Clamped;
		}
		Mech.PullAction(Want);
		HandlePull = Id.Handle != INDEX_NONE ? FMath::Clamp(OffRawX - Local.X, 0.0, PartMax(Id.Handle)) : 0.0;
	}
	else if (Point == ETWGunPoint::Mag)
	{
		const FVector Dir = PartPoint(TEXT("magwell_dir"), FVector::UpVector).GetSafeNormal(1.0e-8, FVector::UpVector);
		MagPull = FMath::Max(-FVector::DotProduct(Moved, Dir), 0.0);
		if (MagPull > TWWeaponTune::MagFree)
		{
			const FTransform At = MagWorld(MagPull);
			const double Pulled = MagPull;
			int32 Left = 0;
			Off.Reset();
			MagPull = 0.0;
			Hand.SetPose(ETWHandPose::Free);
			Hand.Forget();
			if (Mech.RemoveMag(Left))
			{
				MagLeft();
				ATWAmmo* Ammo = SpawnMagazine(Left, At);
				if (!Ammo)
				{
					AddReserveToRig(Left);
				}
				else if (Hand.Grab(Ammo, 0))
				{
					Ammo->PulledFrom(*this, Hand, Pulled);
				}
				else
				{
					Ammo->Drop(Hand.HandVelocity(), FVector::ZeroVector);
				}
				Hand.Haptic(0.5f, 0.035f);
			}
		}
	}
	else if (Point == ETWGunPoint::Cylinder && Mech.IsCylinderOpen())
	{
		// 後ろへ押せば押し出し棒、枠の方へ押せば閉じる
		EjectPush = FMath::Clamp(-Moved.X / TWWeaponTune::EjectorTravel, 0.0, 1.0);
		if (EjectPush >= 1.0 && !bEjectDone)
		{
			bEjectDone = true;
			PullEjector();
		}
		else if (EjectPush < 0.3)
		{
			bEjectDone = false;
		}
		const FVector Drum = GetActorTransform().InverseTransformPosition(Model->PartWorld(Id.Cylinder).GetLocation());
		const FVector Home0 = Def->Model.Parts.IsValidIndex(Id.Crane) ? FVector(0.0, 0.0, PartPoint(TEXT("muzzle"), FVector::ZeroVector).Z) : FVector::ZeroVector;
		const FVector Toward = TWPlanar(Home0 - Drum, FVector::ForwardVector, FVector::RightVector);
		if (CraneOpen >= 1.0 && EjectPush < 0.5 && FVector::DotProduct(Moved, Toward) > TWWeaponTune::CloseTravel)
		{
			Mech.CloseCylinder();
			Hand.Haptic(0.6f, 0.04f);
			Hand.Release();
		}
	}
}

void ATWWeapon::EndGrab(UTWHand& Hand, int32 Point)
{
	if (Off.Get() == &Hand)
	{
		Off.Reset();
		if (RackT < 0.0)
		{
			Mech.GrabAction(false);
		}
		MagPull = 0.0;
		EjectPush = 0.0;
		Hand.SetPose(ETWHandPose::Free);
		return;
	}
	if (Main.Get() == &Hand)
	{
		if (UTWHand* Support = Off.Get())
		{
			Support->Release();
			Off.Reset();
		}
		// 途中の自動操作は最後まで済ませる(弾を失わせない)
		Mech.GrabAction(false);
		RackT = -1.0;
	}
	Super::EndGrab(Hand, Point);
}

// --- 自動の操作(手助け・確認用モード)

void ATWWeapon::StartRack()
{
	const bool bBusy = Off.IsValid() && (OffPoint == ETWGunPoint::Action || (OffPoint == ETWGunPoint::Support && Def->Gun.Action == ETWAction::Pump));
	if (RackT < 0.0 && !bBusy && Def->Gun.Action != ETWAction::Revolver)
	{
		RackT = 0.0;
	}
}

void ATWWeapon::TickRack(double Dt)
{
	if (RackT < 0.0)
	{
		return;
	}
	const bool bTurn = RackT < 0.5;
	RackT += Dt / TWWeaponTune::RackTime;
	const double Travel = Def->Gun.ActionTravel;
	Mech.GrabAction(true);
	if (RackT < 0.5)
	{
		const double Pull = FMath::Min(RackT / 0.42, 1.0) * Travel;
		Mech.PullAction(FMath::Max(Pull, Mech.ActionPos()));
		HandlePull = Id.Handle != INDEX_NONE ? Pull / Travel * PartMax(Id.Handle) : 0.0;
		return;
	}
	if (bTurn)
	{
		Mech.PullAction(Travel);                 // フレームが飛んでも引き切る。折り返しの 1 回だけ。閉じた後にも引くと、込めた弾を捨ててしまう
	}
	if (Def->Gun.Action != ETWAction::Pump)
	{
		RackT = -1.0;
		Mech.GrabAction(false);
		return;
	}
	Mech.PullAction(FMath::Clamp(1.0 - (RackT - 0.5) / 0.45, 0.0, 1.0) * Travel);
	if (RackT >= 1.0)
	{
		Mech.PullAction(0.0);
		RackT = -1.0;
		Mech.GrabAction(false);
	}
}

void ATWWeapon::AutoReload()
{
	const UTWRig* Rig = FindRig();
	if (!Def || !Rig || AutoT >= 0.0 || State != ETWItemState::Held)
	{
		return;
	}
	const bool bFull = Def->Gun.Action == ETWAction::Striker || Def->Gun.Action == ETWAction::Gas
		? Mech.HasMag() && Mech.MagRounds() >= Def->Gun.Capacity
		: Mech.TotalRounds() >= Def->Gun.Capacity;
	if (Rig->Reserve(ItemId) <= 0 || bFull)
	{
		// 途中で持ち替えると、弾はあるのに薬室が空か、弾倉が開いたままになる。足りない一手だけを済ませる
		if (Def->Gun.Action == ETWAction::Revolver)
		{
			Mech.CloseCylinder();
		}
		else if (Mech.Chamber() != ETWRound::Live && Mech.MagRounds() > 0 && !Mech.ReleaseLock())
		{
			StartRack();
		}
		return;
	}
	AutoT = 0.0;
	AutoStep = 0;
}

void ATWWeapon::TickAuto(double Dt)
{
	const ATWPawn* Pawn = Main.IsValid() ? Main->Pawn() : nullptr;
	const bool bPumpDue = Mech.Chamber() == ETWRound::Spent || (Mech.Chamber() == ETWRound::None && (Mech.MagRounds() > 0 || Mech.ActionPos() > 0.0));
	if (Def->Gun.Action == ETWAction::Pump && AutoT < 0.0 && RackT < 0.0 && Pawn && Pawn->IsFlat() && bPumpDue)
	{
		StartRack();                             // 確認用モードには先台を引く手が無い。持ち替えで止まった続きもここで済む
	}
	if (AutoT < 0.0)
	{
		return;
	}
	UTWRig* Rig = FindRig();
	if (!Rig || State != ETWItemState::Held)
	{
		AutoT = -1.0;
		return;
	}
	AutoT += Dt;
	const auto Take = [&](int32 Want)
	{
		const int32 N = FMath::Clamp(Want, 0, Rig->Reserve(ItemId));
		if (N > 0)
		{
			Rig->AddReserve(ItemId, -N);
		}
		return N;
	};

	if (Def->Gun.Action == ETWAction::Pump)
	{
		if (AutoT >= 0.35 + 0.24 * AutoStep)
		{
			++AutoStep;
			if (Mech.MagRounds() >= Def->Gun.Capacity || Take(1) == 0)
			{
				AutoT = -1.0;
				if (Mech.Chamber() != ETWRound::Live)
				{
					StartRack();
				}
			}
			else
			{
				Mech.LoadTube();
			}
		}
		return;
	}
	if (Def->Gun.Action == ETWAction::Revolver)
	{
		if (AutoStep == 0)
		{
			AutoStep = 1;
			Mech.OpenCylinder();
		}
		else if (AutoStep == 1 && AutoT >= 0.4)
		{
			AutoStep = 2;
			PullEjector();
		}
		else if (AutoStep == 2 && AutoT >= 1.05)
		{
			AutoStep = 3;
			for (int32 N = Take(Def->Gun.Capacity); N > 0 && Mech.LoadCylinder(INDEX_NONE); --N)
			{
			}
		}
		else if (AutoStep == 3 && AutoT >= 1.45)
		{
			AutoT = -1.0;
			Mech.CloseCylinder();
		}
		return;
	}
	if (AutoStep == 0)
	{
		AutoStep = 1;
		DropMagazine(true);
	}
	else if (AutoStep == 1 && AutoT >= 0.85)
	{
		AutoStep = 2;
		Mech.InsertMag(Take(Def->Gun.Capacity));
		Buzz(0.8f, 0.05f, false);
	}
	else if (AutoStep == 2 && AutoT >= 1.2)
	{
		AutoStep = 3;
		if (Mech.Chamber() != ETWRound::Live && !Mech.ReleaseLock())
		{
			StartRack();
		}
	}
	else if (AutoStep == 3 && AutoT >= 1.6)
	{
		AutoT = -1.0;
	}
}

// --- 回転弾倉

bool ATWWeapon::PullEjector()
{
	int32 Live = 0;
	const int32 Total = Mech.EjectCylinder(Live);
	if (Total > 0)
	{
		Buzz(0.45f, 0.04f, true);
	}
	return Total > 0;
}

void ATWWeapon::TickRevolver(double Dt)
{
	const bool bOpen = Mech.IsCylinderOpen();
	const double Before = CraneOpen;
	CraneOpen = FMath::Clamp(CraneOpen + (bOpen ? Dt : -Dt) / TWWeaponTune::CraneTime, 0.0, 1.0);
	FlickClock = bOpen ? FlickClock + Dt : 0.0;
	if (!Off.IsValid())
	{
		EjectPush = FMath::Max(EjectPush - Dt / 0.12, 0.0);
	}
	const UTWHand* Hand = Main.Get();
	if (!bOpen || !Hand || AutoT >= 0.0 || Before < 1.0)
	{
		TipClock = 0.0;
		return;
	}
	bool bSpent = false;
	bool bAny = false;
	for (int32 Index = 0; Index < Def->Gun.Capacity; ++Index)
	{
		bSpent |= Mech.CylinderAt(Index) == ETWRound::Spent;
		bAny |= Mech.CylinderAt(Index) != ETWRound::None;
	}

	const FQuat Rot = GetActorQuat();
	const FVector Bore = Rot.RotateVector(FVector::ForwardVector);
	const FVector Spin = Hand->Tracker().AngularVelocity();
	const bool bUp = Bore.Z > 0.82;              // 銃口が 55 度より上
	TipClock = bUp ? TipClock + Dt : 0.0;
	if (bUp && bAny)
	{
		// 銃口を上げて振る。空薬莢だけなら傾けて待つだけでも滑り落ちる
		const ATWPawn* const Runner = Hand->Pawn();
		const FVector Shake = Hand->HandVelocity() - (Runner != nullptr ? Runner->Mover().Velocity : FVector::ZeroVector);
		const bool bShake = Shake.Size() > 70.0 && TipClock > 0.1;       // 走っているだけでは振ったことにしない
		if ((bShake && bSpent) || (bSpent && TipClock > 0.45))
		{
			EjectPush = 1.0;
			PullEjector();
			TipClock = 0.0;
		}
		return;                                  // 上向きの振りで閉じさせない
	}

	// 空いた手の掌で棒を叩く / 弾倉を枠へ押し戻す。握らなくてもよい
	const UTWHand* Free = Hand->Other();
	if (Free && Free->IsEmpty() && Free->IsTracked() && FlickClock > 0.3)
	{
		const FTransform Drum = Model->PartWorld(Id.Cylinder);
		const FVector Relative = Rot.UnrotateVector(Free->HandVelocity() - Hand->HandVelocity());
		const FVector Tip = Drum.TransformPosition(PartPoint(TEXT("ejector_tip"), FVector::ForwardVector * 9.0));
		if (bSpent && Relative.X < -55.0 && FVector::Dist(Free->Palm(), Tip) < 6.0)
		{
			EjectPush = 1.0;
			PullEjector();
			return;
		}
		if (!bSpent && Relative.Y > 45.0 && FMath::Abs(Relative.X) < Relative.Y && FVector::Dist(Free->Palm(), Drum.GetLocation()) < 8.5)
		{
			Mech.CloseCylinder();
			return;
		}
	}
	if (FlickClock > 0.35 && FMath::Abs(FVector::DotProduct(Spin, Bore)) > TWWeaponTune::FlickRate)
	{
		Mech.CloseCylinder();
	}
}

// --- 発射

FVector ATWWeapon::Magnetise(const FVector& From, const FVector& Dir) const
{
	const UTWRegistry* Registry = UTWRegistry::Get(this);
	if (!Registry)
	{
		return Dir;
	}
	double Best = FMath::Cos(FMath::DegreesToRadians(TWWeaponTune::Magnet));
	FVector Out = Dir;
	const auto Consider = [&](const FVector& At)
	{
		const FVector To = At - From;
		const double D = To.Size();
		if (D > 100.0 && D < TWWeaponTune::MagnetRange && FVector::DotProduct(To / D, Dir) > Best)
		{
			Best = FVector::DotProduct(To / D, Dir);
			Out = To / D;
		}
	};
	for (const TWeakObjectPtr<ATWEnemy>& Entry : Registry->Enemies())
	{
		const ATWEnemy* Enemy = Entry.Get();
		if (!Enemy || !Enemy->IsAlive() || FVector::DotProduct(Enemy->Center() - From, Dir) < 0.0)
		{
			continue;
		}
		const UTWModel* Shape = Enemy->FindComponentByClass<UTWModel>();
		const FTWModelDef* Parts = Shape ? Shape->Definition() : nullptr;
		if (Parts)
		{
			for (const FTWWeakDef& Weak : Parts->Weak)
			{
				if (Weak.Part != INDEX_NONE)
				{
					Consider(Shape->PartWorld(Weak.Part).TransformPosition(Weak.Center));
				}
			}
		}
	}
	return Out;
}

int32 ATWWeapon::PickSmart(const FVector& From, const FVector& Bore, FVector& OutDir)
{
	OutDir = Bore;
	const UTWRegistry* Registry = UTWRegistry::Get(this);
	const UWorld* World = GetWorld();
	const FTWGunConfig& Cfg = Def->Gun;
	if (!Registry || !World || Cfg.SmartAngle <= 0.0)
	{
		return 0;
	}
	Marks.Reset();
	const double RangeSq = FMath::Square(Cfg.SmartRange + 300.0);
	for (const TWeakObjectPtr<ATWEnemy>& Entry : Registry->Enemies())
	{
		const ATWEnemy* Enemy = Entry.Get();
		const FVector To = Enemy ? Enemy->Center() - From : FVector::ZeroVector;
		if (!Enemy || !Enemy->IsAlive() || To.SizeSquared() > RangeSq)
		{
			continue;
		}
		if (Enemy->Kind() != ETWEnemy::Lockmaster)
		{
			if (FVector::DotProduct(To, Bore) > 0.0)
			{
				FTWSmartTarget& Mark = Marks.AddDefaulted_GetRef();
				Mark.Pos = Enemy->Center();
				Mark.Radius = Enemy->IsLight() ? 26.0 : 34.0;
				Mark.Id = static_cast<int32>(Enemy->GetUniqueID());
			}
			continue;
		}
		// 水門番は胴に曲げても意味が無い。弁だけを追う
		const UTWModel* Shape = Enemy->FindComponentByClass<UTWModel>();
		const FTWModelDef* Parts = Shape ? Shape->Definition() : nullptr;
		for (int32 Index = 0; Parts && Index < Parts->Weak.Num(); ++Index)
		{
			const FTWWeakDef& Weak = Parts->Weak[Index];
			if (Weak.Part != INDEX_NONE)
			{
				FTWSmartTarget& Mark = Marks.AddDefaulted_GetRef();
				Mark.Pos = Shape->PartWorld(Weak.Part).TransformPosition(Weak.Center);
				Mark.Radius = Weak.Radius;
				Mark.Id = -1 - Index;
			}
		}
	}
	if (Marks.Num() == 0)
	{
		return 0;
	}
	FCollisionObjectQueryParams Solid;
	Solid.AddObjectTypesToQuery(TWChannel::Static);
	Solid.AddObjectTypesToQuery(TWChannel::Moving);
	FCollisionQueryParams Params(FName(TEXT("TWSmart")), false, this);
	Params.AddIgnoredActor(Registry->Player.Get());
	const int32 Best = TWSmartAim(From, Bore, Marks, Cfg.SmartAngle, Cfg.SmartRange, LockId, [&](int32 Index)
	{
		return !World->LineTraceTestByObjectType(From, Marks[Index].Pos, Solid, Params);
	}, OutDir);
	return Marks.IsValidIndex(Best) ? Marks[Best].Id : 0;
}

bool ATWWeapon::IsHot() const
{
	const bool bCycling = Mech.ActionPos() > 0.0 && !Mech.IsLocked() && !Mech.IsActionGrabbed() && Mech.MagRounds() > 0;
	return Mech.Chamber() == ETWRound::Live || Mech.Events.Shots > 0 || FlashLeft > 0.0 || bCycling;
}

/** 曲がる弾の捕捉。捕まえた瞬間を音と手応えと光で知らせる */
void ATWWeapon::TickLock(double Dt)
{
	if (Def->Gun.SmartAngle <= 0.0)
	{
		return;
	}
	LockQuiet = FMath::Max(LockQuiet - Dt, 0.0);
	if (State != ETWItemState::Held || !IsHot())
	{
		LockId = 0;
		return;
	}
	LockClock -= Dt;
	if (LockClock > 0.0)
	{
		return;
	}
	LockClock = TWWeaponTune::LockStep;
	const FTransform Muzzle = MuzzleWorld();
	FVector Dir;
	const int32 Found = PickSmart(Muzzle.GetLocation(), Muzzle.GetRotation().RotateVector(FVector::ForwardVector), Dir);
	if (Found != 0 && Found != LockId && LockQuiet <= 0.0)
	{
		LockQuiet = 0.3;
		Buzz(0.18f, 0.015f, false);
		if (UTWSfx* Sound = Sfx())
		{
			Sound->Play(TEXT("S_H5_Lock"), Muzzle.GetLocation(), 0.4f, 1.0f, 1200.0f);
		}
	}
	LockId = Found;
}

/** コイルの溜め。唸りと手の震えが満ちていき、満ちた瞬間に撃つ */
void ATWWeapon::TickCharge(double Dt)
{
	if (Def->Gun.ChargeTime <= 0.0)
	{
		return;
	}
	UTWSfx* Sound = Sfx();
	if (Mech.Events.bChargeStart)
	{
		if (!Whine && Sound)
		{
			Whine = Sound->Loop(TEXT("S_L8_Charge"), Body, 0.85f, 3000.0f);
		}
		else if (Whine && Sound)
		{
			Sound->Replay(*Whine);
		}
	}
	const double Full = Mech.Charge01();
	if (Full > 0.0)
	{
		Buzz(static_cast<float>(0.12 + 0.55 * Full * Full), 0.03f, true);
	}
	else if (Whine && Whine->IsPlaying())
	{
		Whine->Stop();
		if (Mech.Events.bChargeCancel && Sound)
		{
			Sound->Play(TEXT("S_Dry"), GetActorLocation(), 0.35f, 0.7f, 1200.0f);
		}
	}
	GlowKick = FMath::Max(GlowKick - Dt / 0.35, 0.0);
}

/** 光る線: L8 は溜めた所まで灯り、H5 は捕捉で明るくなる。弾が無ければ消えかける */
void ATWWeapon::TickGlow(double /*Dt*/)
{
	const auto Send = [](UMaterialInstanceDynamic* Mid, const TCHAR* Name, float& Last, double Want)
	{
		const float Value = static_cast<float>(Want);
		if (Mid && FMath::Abs(Value - Last) > 0.008f)
		{
			Last = Value;
			Mid->SetScalarParameterValue(Name, Value);
		}
	};
	const bool bReady = IsHot();
	if (Glow)
	{
		double Fill = 1.0;
		double Power = bReady ? 1.5 : 0.35;
		if (Def->Gun.ChargeTime > 0.0)
		{
			const double Full = Mech.Charge01();
			Fill = GlowKick > 0.0 ? 1.0 : FMath::Max(Full, bReady ? 0.16 : 0.0);
			Power = 1.4 + 2.2 * Full + 3.0 * GlowKick;
		}
		else if (LockId != 0)
		{
			Power = 3.0;
		}
		Send(Glow, TEXT("Fill"), GlowFill, Fill);
		Send(Glow, TEXT("Intensity"), GlowPower, Power);
	}
	Send(Gauge, TEXT("Fill"), GaugeFill, static_cast<double>(Mech.MagRounds()) / FMath::Max(Def->Gun.Capacity, 1));
}

void ATWWeapon::EndPlay(const EEndPlayReason::Type EndPlayReason)
{
	if (IsValid(Whine))
	{
		Whine->Stop();
	}
	Super::EndPlay(EndPlayReason);
}

void ATWWeapon::Trace(const FVector& From, const FVector& Bore, const FVector& Dir, uint32 Style, bool bShow, bool bBent)
{
	UWorld* World = GetWorld();
	UTWRegistry* Registry = UTWRegistry::Get(this);
	const FTWGunConfig& Cfg = Def->Gun;
	FCollisionObjectQueryParams Objects;
	Objects.AddObjectTypesToQuery(TWChannel::Static);
	Objects.AddObjectTypesToQuery(TWChannel::Moving);
	Objects.AddObjectTypesToQuery(TWChannel::Enemy);
	Objects.AddObjectTypesToQuery(TWChannel::Loose);
	FCollisionQueryParams Params(FName(TEXT("TWShot")), false, this);
	if (Main.IsValid())
	{
		Params.AddIgnoredActor(Main->Pawn());
	}

	const FVector Start = From - Bore * 5.0;             // 銃口が敵に触れていても当たる
	const FVector Far = Start + Dir * Cfg.Range;
	FVector End = Far;
	const int32 Limit = FMath::Clamp(Cfg.Pierce, 1, TWWeaponTune::MaxPierce);
	FHitResult Hits[TWWeaponTune::MaxPierce];
	int32 Num = 0;
	int32 Bodies = 0;
	while (Num < Limit && World->LineTraceSingleByObjectType(Hits[Num], Start, Far, Objects, Params))
	{
		const FHitResult& Hit = Hits[Num++];
		AActor* Struck = Hit.GetActor();
		const ATWEnemy* Enemy = Cast<ATWEnemy>(Struck);
		const bool bSoft = Struck && (Cast<ITWShootable>(Struck) != nullptr || Cast<ITWShootable>(Hit.GetComponent()) != nullptr);
		Bodies += Enemy && Enemy->IsAlive() ? 1 : 0;
		if (Num >= Limit || !bSoft || (Enemy && Enemy->Kind() == ETWEnemy::Lockmaster))
		{
			End = Hit.ImpactPoint;                       // 壁と水門番の胴は抜けない
			break;
		}
		Params.AddIgnoredActor(Struck);
	}

	// 何体抜いたかは全部当ててみないと分からない。数えた後で、全員に「貫き」を付ける
	const uint32 Flow = Style | (Bodies > 1 ? static_cast<uint32>(ETWStyle::Pierce) : 0u);
	ATWVfx* Vfx = Registry->Vfx();
	double Share = 1.0;
	for (int32 Index = 0; Index < Num; ++Index)
	{
		const FHitResult& Hit = Hits[Index];
		FTWDamage Damage;
		Damage.Amount = TWDamageAt(Cfg, FVector::Dist(Start, Hit.ImpactPoint)) * Share;
		Damage.Impulse = Cfg.Impulse;
		Damage.WeakMul = Cfg.WeakMul;
		Damage.Point = Hit.ImpactPoint;
		Damage.Dir = Dir;
		Damage.Normal = Hit.ImpactNormal;
		Damage.Kind = ETWDamageKind::Bullet;
		Damage.Style = Flow;
		Sign(Damage);
		Share *= Cfg.PierceMul;
		Registry->DealShot(Hit, Damage);
		UPrimitiveComponent* Struck = Hit.GetComponent();
		if (Struck && Struck->IsSimulatingPhysics(NAME_None))
		{
			Struck->AddImpulseAtLocation(Dir * Cfg.Impulse, Hit.ImpactPoint, NAME_None);
		}
		if (Limit > 1)
		{
			if (ATWEnemy* Enemy = Cast<ATWEnemy>(Hit.GetActor()))
			{
				Registry->HitStop(Enemy, TWWeaponTune::HitHold);
			}
			if (Vfx)
			{
				Vfx->Ring(Hit.ImpactPoint - Dir * 4.0, Dir, 46.0f, 0.3f, TWWeaponTune::ArcColor);
			}
		}
	}
	if (!Vfx || !bShow)
	{
		return;
	}
	if (Limit > 1)
	{
		// コイル銃: 残る太い光の筋と、芯の細い筋
		Vfx->Beam(From, End, TWWeaponTune::ArcColor, 9.0f, 0.30f);
		Vfx->Beam(From, End, FLinearColor(0.75f, 1.0f, 1.0f, 1.0f), 2.6f, 0.12f);
		Vfx->Ring(From + Bore * 10.0, Bore, 34.0f, 0.22f, TWWeaponTune::ArcColor);
	}
	else if (bBent)
	{
		// 曲がる弾: 銃身の向きに出てから折れる 2 本で曲線に見せる
		const FVector Turn = From + Bore * FMath::Min(FVector::Dist(From, End) * 0.35, 700.0);
		Vfx->Tracer(From + Bore * 30.0, Turn, TWWeaponTune::ArcColor, 0.8f);
		Vfx->Tracer(Turn, End, TWWeaponTune::ArcColor, 0.8f);
	}
	else
	{
		Vfx->Tracer(From + Dir * 40.0, End, bArc ? TWWeaponTune::ArcColor : TWWeaponTune::TracerColor, Cfg.Pellets > 1 ? 0.6f : 0.9f);
	}
}

void ATWWeapon::Fire(int32 Count)
{
	UWorld* World = GetWorld();
	UTWRegistry* Registry = UTWRegistry::Get(this);
	if (!World || !Registry)
	{
		return;
	}
	const FTWGunConfig& Cfg = Def->Gun;
	const FTransform Muzzle = MuzzleWorld();
	const FVector From = Muzzle.GetLocation();
	const FVector Bore = Muzzle.GetRotation().RotateVector(FVector::ForwardVector);
	ATWPawn* Pawn = Main.IsValid() ? Main->Pawn() : nullptr;
	const uint32 Style = Pawn ? Pawn->StyleNow() : 0u;
	const FVector Carry = Pawn ? Pawn->Mover().Velocity : FVector::ZeroVector;
	ATWVfx* Vfx = Registry->Vfx();

	for (int32 Shot = 0; Shot < Count; ++Shot)
	{
		FVector Aim = Bore;
		const bool bLocked = Cfg.SmartAngle > 0.0 && PickSmart(From, Bore, Aim) != 0;
		const bool bBent = bLocked && FVector::DotProduct(Aim, Bore) < 0.99995;
		Aim = Magnetise(From, Aim);
		for (int32 Pellet = 0; Pellet < Cfg.Pellets; ++Pellet)
		{
			Trace(From, Bore, TWSpreadDir(Aim, bBent ? 0.4 * Cfg.Spread : Cfg.Spread, Rng), Style, (Pellet % 3) == 0, bBent);
		}
		Recoil.Kick(Cfg, Off.IsValid() && OffPoint == ETWGunPoint::Support, Rng);
	}

	if (Vfx && Cfg.ChargeTime > 0.0)
	{
		// 火薬を使わない。青緑の閃きと、散る電気だけ
		Vfx->Glow(From + Bore * 6.0, 70.0f, 0.09f, TWWeaponTune::ArcColor);
		Vfx->Sparks(From + Bore * 4.0, Bore, 12, 900.0f, TWWeaponTune::ArcColor);
	}
	else if (Vfx)
	{
		Vfx->MuzzleFlash(Muzzle, Def->MuzzleScale);
		Vfx->Smoke(From + Bore * 4.0, Bore * 90.0 + Carry * 0.6 + FVector(0.0, 0.0, 18.0), 5.0f * Def->MuzzleScale, 0.55f, 0.22f, TWWeaponTune::SmokeColor);
	}
	Flash->SetIntensity(5200.0f * Def->MuzzleScale);
	Flash->SetVisibility(true, false);
	FlashLeft = TWWeaponTune::FlashTime;
	GlowKick = 1.0;

	if (UTWSfx* Sound = Sfx())
	{
		if (*Def->FireSound)
		{
			Sound->Play(Def->FireSound, From, Def->FireVolume, 1.0f, 12000.0f);
		}
		Sound->Play(TEXT("S_Tail_City"), From, 0.16f * Def->FireVolume, 1.0f, 12000.0f);
	}
	switch (Cfg.Action)
	{
	case ETWAction::Striker:
		Buzz(Cfg.bHasAuto ? 0.42f : 0.6f, Cfg.bHasAuto ? 0.035f : 0.06f, true);
		break;
	case ETWAction::Gas:
		Buzz(Cfg.ChargeTime > 0.0 ? 1.0f : 0.5f, Cfg.ChargeTime > 0.0 ? 0.14f : 0.04f, true);
		break;
	case ETWAction::Pump:
		Buzz(1.0f, 0.11f, true);
		break;
	case ETWAction::Revolver:
		Buzz(0.95f, 0.09f, true);
		break;
	}
	Registry->Noise(From, 4000.0);
}

void ATWWeapon::EjectCase(bool bLive, int32 Index)
{
	UTWRegistry* Registry = UTWRegistry::Get(this);
	ATWVfx* Vfx = Registry ? Registry->Vfx() : nullptr;
	const TCHAR* CaseName = bLive ? Def->RoundMesh : Def->CaseMesh;
	if (!Vfx || !*CaseName)
	{
		return;
	}
	const ATWPawn* Pawn = Main.IsValid() ? Main->Pawn() : nullptr;
	const FVector Carry = Pawn ? Pawn->Mover().Velocity : FVector::ZeroVector;
	const FTransform Now = GetActorTransform();
	if (Def->Gun.Action == ETWAction::Revolver && Id.Cylinder != INDEX_NONE)
	{
		const FTransform Drum = Model->PartWorld(Id.Cylinder);
		const FVector Seat = PartPoint(*FString::Printf(TEXT("chamber%d"), Index % Def->Gun.Capacity), Def->MagSeat);
		const FTransform From(Drum.GetRotation(), Drum.TransformPosition(Seat - FVector(1.6, 0.0, 0.0)));
		const FVector Out = Drum.TransformVectorNoScale(FVector(-Rng.Range(90.0, 150.0), Rng.Range(-18.0, 18.0), Rng.Range(-18.0, 18.0)));
		Vfx->Casing(CaseName, From, Out + Carry);
		return;
	}
	const FVector Local = PartPoint(TEXT("eject"), PartPoint(TEXT("chamber"), FVector::ZeroVector));
	const FVector Dir = PartPoint(TEXT("eject_dir"), FVector(-0.2, 0.8, 0.55)).GetSafeNormal(1.0e-8, FVector::RightVector);
	const FVector Out = Now.TransformVectorNoScale(Dir * (220.0 * Rng.Range(0.8, 1.2)) + FVector(Rng.Range(-25.0, 25.0), 0.0, 120.0 * Rng.Range(0.7, 1.2)));
	Vfx->Casing(CaseName, FTransform(Now.GetRotation(), Now.TransformPosition(Local)), Out + Carry);
}

/** 機構の出来事を音・触覚・薬莢に変える */
void ATWWeapon::PushEvents()
{
	const FTWGunEvents Ev = Mech.Events;
	Mech.Events.Clear();
	const bool bRevolver = Def->Gun.Action == ETWAction::Revolver;
	const bool bCell = Def->Gun.ChargeTime > 0.0;        // L8 の弾倉は蓄電器を兼ねる
	for (int32 Index = 0; Index < Ev.EjectSpent; ++Index)
	{
		EjectCase(false, Index);
	}
	for (int32 Index = 0; Index < Ev.EjectLive; ++Index)
	{
		EjectCase(true, Ev.EjectSpent + Index);
	}
	AddReserveToRig(Ev.EjectLive);               // 捨てた実包は拾ったことにして弾帯へ戻す

	const auto Click = [&](const TCHAR* Name, float Volume, float Amplitude, float Seconds, bool bBoth)
	{
		UTWSfx* Sound = *Name ? Sfx() : nullptr;
		if (Sound)
		{
			Sound->Play(Name, GetActorLocation(), Volume, 1.0f, 2500.0f);
		}
		if (Amplitude > 0.0f)
		{
			Buzz(Amplitude, Seconds, bBoth);
		}
	};
	if (Ev.bDry)
	{
		Click(TEXT("S_Dry"), 0.7f, 0.25f, 0.015f, false);
	}
	if (Ev.bMagOut)
	{
		Click(bCell ? TEXT("S_CellOut") : TEXT("S_MagOut"), 0.7f, 0.3f, 0.03f, false);
	}
	if (Ev.bMagIn)
	{
		Click(bCell ? TEXT("S_CellIn") : TEXT("S_MagIn"), 0.85f, 0.0f, 0.0f, false);
	}
	if (Ev.bShellIn)
	{
		Click(bRevolver ? TEXT("S_RoundIn") : TEXT("S_ShellIn"), 0.8f, 0.0f, 0.0f, false);
	}
	if (Ev.bActionBack)
	{
		Click(Def->BackSound, 0.8f, 0.55f, 0.03f, true);
	}
	if (Ev.bActionClosed)
	{
		Click(Def->ForwardSound, 0.85f, 0.65f, 0.035f, true);
	}
	if (Ev.bLockedBack)
	{
		Click(Def->BackSound, 0.4f, 0.4f, 0.03f, false);   // 弾切れは手応えで分かる
	}
	if (Ev.bSelector)
	{
		Click(TEXT("S_Selector"), 0.7f, 0.35f, 0.02f, false);
	}
	if (Ev.bHammer)
	{
		Click(TEXT("S_Hammer"), 0.7f, 0.35f, 0.02f, false);
	}
	if (Ev.bCylinderOpen)
	{
		Click(TEXT("S_CylOpen"), 0.8f, 0.4f, 0.03f, false);
	}
	if (Ev.bCylinderClose)
	{
		Click(TEXT("S_CylClose"), 0.9f, 0.6f, 0.04f, true);
	}
	if (bRevolver && Ev.EjectSpent + Ev.EjectLive > 0)
	{
		Click(TEXT("S_Eject"), 0.8f, 0.0f, 0.0f, false);
	}
	if (Ev.bTriggerReset && Main.IsValid())
	{
		Main->Haptic(0.12f, 0.01f);
	}
}

// --- 見た目

void ATWWeapon::Animate(double Dt)
{
	const double Pos = Mech.ActionPos();
	const double Alpha = Mech.ActionAlpha();
	bCycled |= Alpha > 0.1;

	SetPart(Id.Slide, Alpha * PartMax(Id.Slide));
	SetPart(Id.Carrier, Alpha * PartMax(Id.Carrier));
	SetPart(Id.Pump, Alpha * PartMax(Id.Pump));
	if (Id.Bolt != INDEX_NONE)
	{
		// 回る閉鎖子は引き始めの 15 % で解ける
		const bool bTurns = Def->Model.Parts[Id.Bolt].Motion == ETWMotion::Rotate;
		SetPart(Id.Bolt, (bTurns ? FMath::Clamp(Alpha / 0.15, 0.0, 1.0) : Alpha) * PartMax(Id.Bolt));
	}
	if (!(Off.IsValid() && OffPoint == ETWGunPoint::Action) && RackT < 0.0)
	{
		HandlePull = FMath::Max(HandlePull - 160.0 * Dt, 0.0);
	}
	SetPart(Id.Handle, HandlePull);
	SetPart(Id.Barrel, FMath::Clamp((Pos - 0.3) / 0.6, 0.0, 1.0) * PartMax(Id.Barrel));

	const double Finger = FMath::Clamp(TriggerNow / 0.8, 0.0, 1.0);
	SetPart(Id.Trigger, Finger * PartMax(Id.Trigger));
	SetPart(Id.TriggerBlade, FMath::Clamp(TriggerNow / 0.2, 0.0, 1.0) * PartMax(Id.TriggerBlade));
	SetPart(Id.Stop, Mech.IsLocked() ? PartMax(Id.Stop) : 0.0);
	SetPart(Id.Dust, bCycled ? PartMax(Id.Dust) : 0.0);
	SetPart(Id.Lifter, FMath::Clamp((Alpha - 0.6) / 0.35, 0.0, 1.0) * PartMax(Id.Lifter));
	ReleaseClock = FMath::Max(ReleaseClock - Dt, 0.0);
	SetPart(Id.Release, ReleaseClock > 0.0 ? PartMax(Id.Release) : 0.0);
	if (Id.Selector != INDEX_NONE)
	{
		const FTWPartDef& Lever = Def->Model.Parts[Id.Selector];
		const double S = Mech.Selector() == ETWSelector::Auto ? 1.0 : (Mech.Selector() == ETWSelector::Semi ? 0.5 : 0.0);
		SetPart(Id.Selector, FMath::Lerp(Lever.Min, Lever.Max, S));
	}

	SetPart(Id.Hammer, Mech.Hammer() * PartMax(Id.Hammer));
	SetPart(Id.Crane, CraneOpen * PartMax(Id.Crane));
	SetPart(Id.Cylinder, FMath::Fmod(Mech.CylinderAngle(), 360.0));
	SetPart(Id.Ejector, EjectPush * PartMax(Id.Ejector));
	SetPart(Id.Latch, Mech.IsCylinderOpen() && CraneOpen < 1.0 ? PartMax(Id.Latch) : 0.0);
}

void ATWWeapon::ShowRounds()
{
	const bool bPort = Mech.ActionAlpha() > 0.12;
	uint32 Key = (Mech.HasMag() ? 1u : 0u) | (bPort ? 2u : 0u) | (static_cast<uint32>(Mech.Chamber()) << 2) | (static_cast<uint32>(FMath::Clamp(Mech.MagRounds(), 0, 3)) << 4);
	for (int32 Index = 0; Index < CylinderRounds.Num(); ++Index)
	{
		Key |= static_cast<uint32>(Mech.CylinderAt(Index)) << (6 + 2 * Index);
	}
	if (Key == RoundKey && ShownPull == MagPull)
	{
		return;
	}
	RoundKey = Key;
	ShownPull = MagPull;

	const auto Show = [](UStaticMeshComponent* Shown, bool bShow)
	{
		if (Shown && Shown->IsVisible() != bShow)
		{
			Shown->SetVisibility(bShow, false);
		}
	};
	if (SeatedMag)
	{
		const bool bIn = Mech.HasMag();
		Show(SeatedMag, bIn);
		if (bIn)
		{
			const FVector Dir = PartPoint(TEXT("magwell_dir"), FVector::UpVector).GetSafeNormal(1.0e-8, FVector::UpVector);
			const FVector At = Def->MagSeat - Dir * MagPull;
			if (EmptyMag)
			{
				// 空になったら目盛りの無い方へ。描画も 1 回減る
				UStaticMesh* const Want = Mech.MagRounds() > 0 ? TWAssets::Mesh(Def->MagMesh) : EmptyMag.Get();
				if (SeatedMag->GetStaticMesh() != Want)
				{
					SeatedMag->SetStaticMesh(Want);
					if (Gauge && Want != EmptyMag)
					{
						SeatedMag->SetMaterialByName(TEXT("MI_Arc_Glow"), Gauge);
					}
				}
			}
			if (!SeatedMag->GetRelativeLocation().Equals(At, 1.0e-3))
			{
				SeatedMag->SetRelativeLocation(At, false, nullptr, ETeleportType::None);
			}
		}
		for (int32 Index = 0; Index < SeatedRounds.Num(); ++Index)
		{
			Show(SeatedRounds[Index], bIn && Index < Mech.MagRounds());
		}
		if (Follower)
		{
			const bool bLow = bIn && Mech.MagRounds() < 2;
			Show(Follower, bLow);
			if (bLow)
			{
				const double Down = static_cast<double>(Mech.MagRounds()) / FMath::Max(Def->Gun.Capacity, 1);
				Follower->SetRelativeLocation(PartPoint(TEXT("follower"), FVector::ZeroVector) + PartPoint(TEXT("follower_travel"), FVector::ZeroVector) * Down, false, nullptr, ETeleportType::None);
			}
		}
	}
	const auto Dress = [&](UStaticMeshComponent* Shown, ETWRound Kind, bool bVisible)
	{
		const TCHAR* Name = Kind == ETWRound::Live ? Def->RoundMesh : Def->CaseMesh;
		if (Shown && bVisible && Kind != ETWRound::None && *Name)
		{
			UStaticMesh* Want = TWAssets::Mesh(Name);
			if (Shown->GetStaticMesh() != Want)
			{
				Shown->SetStaticMesh(Want);
			}
			Show(Shown, true);
			return;
		}
		Show(Shown, false);
	};
	if (ChamberRound)
	{
		Dress(ChamberRound, Mech.Chamber(), bPort);
	}
	for (int32 Index = 0; Index < CylinderRounds.Num(); ++Index)
	{
		Dress(CylinderRounds[Index], Mech.CylinderAt(Index), true);
	}
}

/** 添えた手を部品へ貼り付ける */
void ATWWeapon::PinOff()
{
	UTWHand* Hand = Off.Get();
	if (!Hand || !Def || State != ETWItemState::Held)
	{
		return;
	}
	const FTransform Now = GetActorTransform();
	const double Side = Hand->IsRight() ? 1.0 : -1.0;
	const FVector Support = PartPoint(TEXT("support"), FVector(4.0, 0.0, 0.0));
	FTransform Local = FTransform::Identity;
	switch (OffPoint)
	{
	case ETWGunPoint::Support:
		if (bLong)
		{
			const bool bPump = Def->Gun.Action == ETWAction::Pump;
			const double Half = bPump ? 4.0 : 8.0;
			const double Shift = bPump ? Mech.ActionPos() : 0.0;
			Local.SetLocation(FVector(FMath::Clamp(OffHoldX, Support.X - Half, Support.X + Half) - Shift, Support.Y, Support.Z));
		}
		else
		{
			// 拳銃は握把を包む: 掌を横へ倒し、軸を握把に沿わせる
			const FQuat Roll(FVector::ForwardVector, UE_DOUBLE_HALF_PI * Side);
			const FQuat Pitch = FRotator(72.0, 0.0, 0.0).Quaternion();
			Local = FTransform(Pitch * Roll, Support + FVector(-1.0, Side * 1.2, 0.0));
		}
		break;

	case ETWGunPoint::Action:
		if (!bRackOver)
		{
			const FVector Rack = PartPoint(TEXT("rack"), FVector::ZeroVector);
			Local.SetLocation(Rack - FVector(HandlePull + 5.0, -2.06 * Side, 0.97));
		}
		else
		{
			// 上からかぶせて掴む
			const FVector Rack = PartPoint(TEXT("rack"), FVector::ZeroVector);
			Local = FTransform(FQuat(FVector::ForwardVector, FMath::DegreesToRadians(100.0) * Side), Rack - FVector(Id.Handle != INDEX_NONE ? HandlePull : Mech.ActionPos(), 0.0, 0.0));
		}
		break;

	case ETWGunPoint::Mag:
		Hand->PinVisual(MagInPalm(*Def, Hand->IsRight()).Inverse() * MagWorld(MagPull));
		return;

	case ETWGunPoint::Cylinder:
		if (Id.Cylinder != INDEX_NONE)
		{
			const FVector Drum = Model->PartWorld(Id.Cylinder).GetLocation();
			const FVector Slip = Now.TransformVectorNoScale(FVector(4.0 - EjectPush * TWWeaponTune::EjectorTravel, 0.0, 0.0));
			const FQuat Turn(FVector::ForwardVector, FMath::DegreesToRadians(60.0) * Side);
			Hand->PinVisual(FTransform(Now.GetRotation() * Turn, Drum + Slip));
		}
		return;

	default:
		return;
	}
	Hand->PinVisual(Local * Now);
}
