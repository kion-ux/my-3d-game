// プレイヤー本体の実装。1 フレームの流れは Tick に、座標変換は Player/TWTracking.h にまとめてある
#include "Player/TWPawn.h"

#include "Camera/CameraComponent.h"
#include "Components/AudioComponent.h"
#include "Components/StaticMeshComponent.h"
#include "Core/TWDirector.h"
#include "Enemies/TWEnemy.h"
#include "Engine/StaticMesh.h"
#include "Engine/World.h"
#include "GameFramework/PlayerController.h"
#include "HAL/IConsoleManager.h"
#include "HeadMountedDisplayFunctionLibrary.h"
#include "HeadMountedDisplayTypes.h"
#include "Kismet/GameplayStatics.h"
#include "Materials/MaterialInstanceDynamic.h"
#include "Misc/CommandLine.h"
#include "Misc/CoreDelegates.h"
#include "Misc/Parse.h"
#include "MotionControllerComponent.h"
#include "Player/TWGauntlet.h"
#include "Player/TWHand.h"
#include "Player/TWRig.h"
#include "Player/TWTracking.h"
#include "Systems/TWAssets.h"
#include "Systems/TWGameMode.h"
#include "Systems/TWRegistry.h"
#include "Systems/TWSave.h"
#include "Systems/TWSfx.h"
#include "Systems/TWVfx.h"
#include "TideWall.h"
#include "UI/TWPanel.h"
#include "Weapons/TWItem.h"
#include "Weapons/TWWeapon.h"
#include "World/TWZone.h"

namespace
{
	/** grip pose の原点(握った棒の中心)から掌の基準点まで。右手の掌の座標 (cm) */
	const FVector TWPawn_PalmOffset(0.0, 0.0, 0.0);
	/** aim pose に足す銃の角度。設定の GunPitch はここからの差 */
	constexpr double TWPawn_GunPitch = 0.0;

	constexpr double TWPawn_JumpSide = 1.2;     // 横より縦がこの倍だけ強ければジャンプ・しゃがみ
	constexpr double TWPawn_FadeTime = 0.15;
	constexpr double TWPawn_HookPointRange = 6000.0;
	const FVector TWPawn_FlatHand[2] = { FVector(40.0, -22.0, -24.0), FVector(44.0, 18.0, -20.0) };
	constexpr double TWPawn_DodgeSpeed = 700.0;         // これより速いか、ダッシュ中なら「避けた」とみなす
	constexpr double TWPawn_PreyAngle = 4.5;            // 度。壁を狙った射出を横取りしないよう、輪金具の補助より狭い
	constexpr double TWPawn_PullTime = 0.45;
	constexpr double TWPawn_HangTime = 0.8;
	constexpr double TWPawn_HangReach = 110.0;
	constexpr double TWPawn_FlingHand = 260.0;          // 体に対する手の速さ。これより速く振って放すと投げる
	constexpr double TWPawn_TowSpeed = 2200.0;
	constexpr double TWPawn_KickSpeed = 650.0;
	constexpr double TWPawn_KickMargin = 45.0;
	constexpr double TWPawn_KickDamage = 90.0;
	const FLinearColor TWPawn_Wind(0.55f, 0.95f, 0.92f, 0.5f);
	/** 数字キー 1..5 に対応する差し込み口 */
	constexpr ETWSlot TWPawn_FlatSlots[6] = { ETWSlot::HipRight, ETWSlot::BackRight, ETWSlot::BackLeft, ETWSlot::HipLeft, ETWSlot::Chest, ETWSlot::Grenade };     // 6 は投げる物。ホイールでは回らない
}

ATWPawn::ATWPawn()
{
	PrimaryActorTick.bCanEverTick = true;
	PrimaryActorTick.bTickEvenWhenPaused = true;
	PrimaryActorTick.TickGroup = TG_PostPhysics;                // 動く足場が動き終えてから
	AutoPossessPlayer = EAutoReceiveInput::Player0;
	bUseControllerRotationPitch = false;
	bUseControllerRotationYaw = false;
	bUseControllerRotationRoll = false;

	Origin = CreateDefaultSubobject<USceneComponent>(TEXT("Origin"));
	SetRootComponent(Origin);

	Camera = CreateDefaultSubobject<UCameraComponent>(TEXT("Camera"));
	Camera->SetupAttachment(Origin);
	Camera->bLockToHmd = true;
	Camera->bUsePawnControlRotation = false;

	static const TCHAR* const GripNames[2] = { TEXT("LeftGrip"), TEXT("RightGrip") };
	static const TCHAR* const AimNames[2] = { TEXT("LeftAim"), TEXT("RightAim") };
	for (int32 Side = 0; Side < 2; ++Side)
	{
		GripPose[Side] = CreateDefaultSubobject<UMotionControllerComponent>(GripNames[Side]);
		GripPose[Side]->SetupAttachment(Origin);
		GripPose[Side]->SetTrackingMotionSource(FName(GripNames[Side]));
		AimPose[Side] = CreateDefaultSubobject<UMotionControllerComponent>(AimNames[Side]);
		AimPose[Side]->SetupAttachment(Origin);
		AimPose[Side]->SetTrackingMotionSource(FName(AimNames[Side]));
		GripPose[Side]->SetTickableWhenPaused(true);
		AimPose[Side]->SetTickableWhenPaused(true);
	}

	LeftHand = CreateDefaultSubobject<UTWHand>(TEXT("LeftHand"));
	LeftHand->SetupAttachment(Origin);
	RightHand = CreateDefaultSubobject<UTWHand>(TEXT("RightHand"));
	RightHand->SetupAttachment(Origin);
	LeftGauntlet = CreateDefaultSubobject<UTWGauntlet>(TEXT("LeftGauntlet"));
	LeftGauntlet->SetupAttachment(LeftHand);
	RightGauntlet = CreateDefaultSubobject<UTWGauntlet>(TEXT("RightGauntlet"));
	RightGauntlet->SetupAttachment(RightHand);
	BodyRig = CreateDefaultSubobject<UTWRig>(TEXT("BodyRig"));
	BodyRig->SetupAttachment(Origin);

	// カメラの子にしておくと、描画直前の頭の補正にも付いてくる
	Shade = CreateDefaultSubobject<UStaticMeshComponent>(TEXT("Shade"));
	Shade->SetupAttachment(Camera);
	Shade->SetCollisionEnabled(ECollisionEnabled::NoCollision);
	Shade->SetCastShadow(false);
	Shade->SetTranslucentSortPriority(1000);

	Laser = CreateDefaultSubobject<UStaticMeshComponent>(TEXT("Laser"));
	Laser->SetupAttachment(Origin);
	Laser->SetCollisionEnabled(ECollisionEnabled::NoCollision);
	Laser->SetCastShadow(false);
	Laser->SetTranslucentSortPriority(1150);    // 半透明なので、暗幕 (1000) とメニュー盤 (1100) より後に描かないと塗り潰される
	Laser->SetVisibility(false);

	Wrist = CreateDefaultSubobject<UTWWristPanel>(TEXT("Wrist"));
	Caption = CreateDefaultSubobject<UTWCaptionPanel>(TEXT("Caption"));
	Trick = CreateDefaultSubobject<UTWTrickPanel>(TEXT("Trick"));
	Menu = CreateDefaultSubobject<UTWMenuPanel>(TEXT("Menu"));
	USceneComponent* const Floating[] = { Wrist, Caption, Trick, Menu, Laser };
	for (USceneComponent* Part : Floating)
	{
		// 位置はワールドで決める。体が回っても一緒に振り回されない
		if (Part != Laser)
		{
			Part->SetupAttachment(Origin);
		}
		Part->SetUsingAbsoluteLocation(true);
		Part->SetUsingAbsoluteRotation(true);
		Part->SetUsingAbsoluteScale(true);
		Part->SetTickableWhenPaused(true);
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 開始と終了

void ATWPawn::BeginPlay()
{
	Super::BeginPlay();

	Save = UTWSave::Load();
	Move.Cfg = MoveConfig;
	Query.Init(GetWorld());
	Query.Ignore(this);
	UTWRegistry* Registry = UTWRegistry::Get(this);
	if (Registry != nullptr)
	{
		Registry->Player = this;
	}
	for (int32 Side = 0; Side < 2; ++Side)
	{
		AddTickPrerequisiteComponent(GripPose[Side]);
		AddTickPrerequisiteComponent(AimPose[Side]);
		Hand(Side)->Init(Side);
		Gauntlet(Side)->Init(Side);
	}

	// PlayerStart からの位置は足ではなくカプセルの中心かもしれないので、足元を探して合わせる
	const FVector Start = GetActorLocation();
	FTWHit Ground;
	const bool bGround = Query.SweepSphere(Start + FVector(0.0, 0.0, 60.0), Start - FVector(0.0, 0.0, 400.0), 20.0, Ground);
	const FVector StandAt = bGround && !Ground.bStartPenetrating ? FVector(Start.X, Start.Y, Ground.Location.Z - 20.0 + 1.0) : Start;
	Yaw = GetActorRotation().Yaw;

	const bool bForceFlat = FParse::Param(FCommandLine::Get(), TEXT("twflat"));
#if PLATFORM_ANDROID
	bAutoFlat = false;                          // 起動直後は HMD がまだ無効と返ることがある
#else
	bAutoFlat = !bForceFlat && !UHeadMountedDisplayFunctionLibrary::IsHeadMountedDisplayEnabled();
#endif
	SetFlat(bForceFlat || bAutoFlat);
	Respawn(StandAt, static_cast<float>(Yaw));

	if (UStaticMesh* Sphere = TWAssets::MeshOrNull(TEXT("SM_ShadeSphere")))
	{
		Shade->SetStaticMesh(Sphere);
		if (UMaterialInterface* Look = TWAssets::Material(TEXT("M_Shade")))
		{
			ShadeMaterial = UMaterialInstanceDynamic::Create(Look, this);
			Shade->SetMaterial(0, ShadeMaterial);
		}
	}
	Shade->SetVisibility(false);
	Laser->SetStaticMesh(TWAssets::MeshOrNull(TEXT("SM_Beam")));
	if (UMaterialInterface* Look = TWAssets::Material(TEXT("M_Laser")))
	{
		Laser->SetMaterial(0, Look);
	}
	Wrist->Open(FIntPoint(512, 256), 7.0f);
	Caption->Open(FIntPoint(1024, 256), 60.0f);
	Trick->Open(FIntPoint(640, 224), 40.0f);
	Menu->Open(FIntPoint(1280, 800), 120.0f);

	if (UTWSfx* Sfx = Registry != nullptr ? Registry->Sfx() : nullptr)
	{
		WindLoop = Sfx->Loop(TEXT("S_Wind_Loop"), Camera, 0.0f, 1000.0f);
		SlideLoop = Sfx->Loop(TEXT("S_Slide_Loop"), Origin, 0.0f, 1500.0f);
		HeartLoop = Sfx->Loop(TEXT("S_Heart_Loop"), Camera, 0.0f, 1000.0f);
		FocusLoop = Sfx->Loop(TEXT("S_Focus_Loop"), Camera, 0.0f, 1000.0f);
	}

	HeadsetOff = FCoreDelegates::VRHeadsetRemovedFromHead.AddUObject(this, &ATWPawn::OnHeadsetOff);
	HeadsetBackground = FCoreDelegates::ApplicationWillEnterBackgroundDelegate.AddUObject(this, &ATWPawn::OnHeadsetOff);
	HeadsetRecenter = FCoreDelegates::VRHeadsetRecenter.AddUObject(this, &ATWPawn::OnHeadsetRecenter);

	Zone.Init(Save != nullptr && Save->Difficulty <= 0);
	ApplySettings();
	BodyRig->Update(0.0, HeadLocation(), HeadRotation(), Move.Feet, FVector::ZeroVector);
	BodyRig->GiveLoadout();
}

void ATWPawn::EndPlay(const EEndPlayReason::Type EndPlayReason)
{
	FCoreDelegates::VRHeadsetRemovedFromHead.Remove(HeadsetOff);
	FCoreDelegates::ApplicationWillEnterBackgroundDelegate.Remove(HeadsetBackground);
	FCoreDelegates::VRHeadsetRecenter.Remove(HeadsetRecenter);
	LeftHand->StopHaptics();
	RightHand->StopHaptics();
	// 描画の変数はゲームではなくプロセスのもの。戻さないと、次のプレイが下げた値を基準にしてさらに下げる
	IConsoleVariable* const Scale = IConsoleManager::Get().FindConsoleVariable(TEXT("xr.SecondaryScreenPercentage.HMDRenderTarget"));
	if (Scale != nullptr && ScreenBase > 1.0f)
	{
		Scale->Set(ScreenBase, ECVF_SetByCode, NAME_None);
	}
	IConsoleVariable* const Foveation = IConsoleManager::Get().FindConsoleVariable(TEXT("xr.OpenXRFBFoveationLevel"));
	if (Foveation != nullptr && FoveationBase >= 0)
	{
		Foveation->Set(FoveationBase, ECVF_SetByCode, NAME_None);
	}
	UTWRegistry* Registry = UTWRegistry::Get(this);
	if (Registry != nullptr && Registry->Player.Get() == this)
	{
		Registry->SetWorldScale(1.0);
		Registry->Player.Reset();
	}
	Super::EndPlay(EndPlayReason);
}

void ATWPawn::EnsureInput()
{
	// 操作権は BeginPlay より後に渡されることがあるので、得られるまで待つ
	APlayerController* Pc = Cast<APlayerController>(GetController());
	if (bInputReady || Pc == nullptr || Pc->GetLocalPlayer() == nullptr)
	{
		return;
	}
	bInputReady = true;
	InputReader = NewObject<UTWInput>(this);
	InputReader->Setup(Pc);
	Pc->SetInputMode(FInputModeGameOnly());
	Pc->SetShowMouseCursor(false);
}

void ATWPawn::SetFlat(bool bInFlat)
{
	bFlat = bInFlat;
	Camera->bLockToHmd = !bFlat;
	bHaveHead = false;
	if (!bFlat)
	{
		UHeadMountedDisplayFunctionLibrary::SetTrackingOrigin(EHMDTrackingOrigin::LocalFloor);
		// 途中で HMD に切り替わっても、今見ている向きを引き継ぐ
		HeadLocal = FVector(0.0, 0.0, 165.0);
		HeadLocalRot = FQuat::Identity;
		FaceYaw = Yaw;
		bFacePending = true;
	}
	UE_LOG(LogTideWall, Log, TEXT("Player mode: %s"), bFlat ? TEXT("flat (keyboard and mouse)") : TEXT("VR"));
}

void ATWPawn::OnHeadsetOff()
{
	// どのスレッドから、いつ呼ばれても困らないように印だけ付ける
	bWantPause = true;
}

void ATWPawn::OnHeadsetRecenter()
{
	RecenterLeft = 45;
}

// ---------------------------------------------------------------------------------------------------------------------
// 1 フレーム

void ATWPawn::Tick(float DeltaSeconds)
{
	Super::Tick(DeltaSeconds);
	const double Dt = FMath::Clamp(static_cast<double>(DeltaSeconds), 0.0005, 0.1);

	EnsureInput();
	if (bAutoFlat && UHeadMountedDisplayFunctionLibrary::IsHeadMountedDisplayEnabled())
	{
		bAutoFlat = false;
		SetFlat(false);
	}
	if (InputReader != nullptr)
	{
		InputReader->Read(Dt, bFlat, Input);
	}

	if (bWantPause)
	{
		bWantPause = false;
		if (!bPaused && !bDead && !Menu->IsShown())
		{
			OpenPause();
		}
	}
	if (!bFlat && DiagnoseLeft > 0.0)
	{
		DiagnoseLeft -= Dt;
		if (DiagnoseLeft <= 0.0)
		{
			// 空なら、コントローラーの割り当てが OpenXR に渡っていない
			FString Profile;
			const bool bKnown = UHeadMountedDisplayFunctionLibrary::GetCurrentInteractionProfile(EControllerHand::Right, Profile);
			UE_LOG(LogTideWall, Log, TEXT("Interaction profile: %s"), bKnown && !Profile.IsEmpty() ? *Profile : TEXT("none"));
		}
	}

	if (bPaused)
	{
		// 止まっている間も頭と手は動く。歩いたぶんは溜めておき、再開したときにまとめて体へ渡す
		ReadHead();
		if (bFlat)
		{
			// 頁は画面の中央で指す。見回せないとボタンに届かない
			TickTurn(Dt);
			PlaceOrigin();
		}
		GatherHands();
		PoseHands(0.0);
		for (int32 Side = 0; Side < 2; ++Side)
		{
			if (ATWItem* Item = Hand(Side)->HeldItem())
			{
				Item->FollowHand();             // 武器は止まっているので、宙に残らないよう手に付ける
			}
		}
		TickComfort(Dt);
		TickPanels(Dt);
		LeftHand->TickHaptics(Dt);              // 停止画面のボタンの手応え。いつもは UpdateGrab が送る
		RightHand->TickHaptics(Dt);
		return;
	}

	Query.BeginFrame(Dt);
	ChestWas = Chest();
	HeadWas = HeadLocation();
	ReadHead();
	TickTurn(Dt);
	GatherHands();
	PoseHands(0.0);
	TickMove(Dt);
	TickSafety(Dt);
	TickAim();
	for (int32 Side = 0; Side < 2; ++Side)
	{
		Gauntlet(Side)->Update(Dt, ShownHook(Side), Move.Events, HookReel[Side], Hand(Side));
	}
	BodyRig->Update(Dt, HeadLocation(), HeadRotation(), Move.Feet, Move.Velocity);
	TickFeedback(Dt);
	TickComfort(Dt);
	TickPanels(Dt);
}

FVector ATWPawn::HeadLocation() const
{
	return TWTracking::ToWorld(OriginAt, Yaw, HeadLocal);
}

FRotator ATWPawn::HeadRotation() const
{
	return (TWTracking::YawQuat(Yaw) * HeadLocalRot).Rotator();
}

FVector ATWPawn::Chest() const
{
	const double Lift = Save != nullptr && Save->bSeated && !bFlat ? static_cast<double>(Save->SeatedOffset) : 0.0;
	return Move.Feet + FVector(0.0, 0.0, FMath::Min(0.72 * (HeadLocal.Z + Lift), 2.0 * Move.HalfHeight() - 12.0));
}

int32 ATWPawn::MoveSide() const
{
	return Save != nullptr && Save->bLeftHanded ? 1 : 0;
}

// ---------------------------------------------------------------------------------------------------------------------
// 姿勢

void ATWPawn::ReadHead()
{
	RoomStep = FVector::ZeroVector;
	FVector Now = FVector(0.0, 0.0, FlatEye);
	FQuat Rot = FRotator(FlatPitch, 0.0, 0.0).Quaternion();
	if (!bFlat)
	{
		FRotator DeviceRot = FRotator::ZeroRotator;
		FVector DevicePos = FVector::ZeroVector;
		UHeadMountedDisplayFunctionLibrary::GetOrientationAndPosition(DeviceRot, DevicePos);
		if (DevicePos.IsZero())
		{
			return;                             // まだ追跡できていない、または途切れた。最後の姿勢を保つ
		}
		Now = DevicePos;
		Rot = DeviceRot.Quaternion();
	}
	if (RecenterLeft > 0 && bHaveHead)
	{
		// 知らせは姿勢が変わる少し前に届く。飛びが見えたら、見えている世界の向きが変わらないよう逆に回す
		--RecenterLeft;
		const double Spin = TWTracking::Wrap(TWTracking::Heading(Rot, 0.0) - TWTracking::Heading(HeadLocalRot, 0.0));
		if (FMath::Abs(Spin) > 8.0 || TWHorizontal(Now - HeadLocal).SizeSquared() > 15.0 * 15.0)
		{
			RecenterLeft = 0;
			Yaw = TWTracking::Wrap(Yaw - Spin);
			bHaveHead = false;
		}
	}
	if (bFacePending)
	{
		bFacePending = false;
		Yaw = TWTracking::Wrap(FaceYaw - TWTracking::Heading(Rot, 0.0));
		bHaveHead = false;
	}

	HeadLocal = Now;
	HeadLocalRot = Rot;
	// 停止中に見失った・置き直されたときは、体ではなく原点の側を合わせる
	constexpr double MaxJump = 60.0;
	if (!bHaveHead || (!bPaused && TWHorizontal(Now - LastHeadLocal).SizeSquared() > MaxJump * MaxJump))
	{
		bHaveHead = true;
		LastHeadLocal = Now;
		PlaceOrigin();
		for (int32 Side = 0; Side < 2; ++Side)
		{
			bPalmTracked[Side] = false;
		}
	}
	if (!bPaused)
	{
		RoomStep = TWTracking::RoomDelta(Yaw, LastHeadLocal, Now);
		LastHeadLocal = Now;
	}
}

void ATWPawn::TickTurn(double Dt)
{
	bSnapped = false;
	double Turn = 0.0;
	if (bFlat)
	{
		Turn = Input.Flat.Look.X;
		FlatPitch = FMath::Clamp(FlatPitch + Input.Flat.Look.Y, -86.0, 86.0);
		HeadLocalRot = FRotator(FlatPitch, 0.0, 0.0).Quaternion();
	}
	else
	{
		const FVector2D Stick = Input.Hand[1 - MoveSide()].Stick;
		const float Step = Save != nullptr ? Save->SnapAngle : 45.0f;
		if (Step > 0.5f)
		{
			const int32 Way = TWTracking::Flick(Stick.X, Stick.Y, TurnLatch);
			Turn = static_cast<double>(Way) * static_cast<double>(Step);
			bSnapped = Way != 0;
			if (bSnapped)
			{
				PulseShade = FMath::Max(PulseShade, 0.35);
			}
		}
		else if (FMath::Abs(Stick.X) > FMath::Abs(Stick.Y))
		{
			const double Speed = Save != nullptr ? static_cast<double>(Save->SmoothTurnSpeed) : 130.0;
			Turn = TWTracking::DeadZone(FVector2D(Stick.X, 0.0), 0.25, 0.95).X * Speed * Dt;
			PulseShade = FMath::Max(PulseShade, 0.5 * FMath::Abs(Turn) / FMath::Max(1e-6, Speed * Dt));
		}
	}
	if (Turn != 0.0)
	{
		const double NewYaw = TWTracking::Wrap(Yaw + Turn);
		OriginAt = TWTracking::OriginAfterTurn(OriginAt, Yaw, NewYaw, HeadLocal);
		Yaw = NewYaw;
		SetActorLocationAndRotation(OriginAt, TWTracking::YawQuat(Yaw));
	}
}

void ATWPawn::GatherHands()
{
	if (bFlat)
	{
		GatherFlatHands();
		return;
	}
	const double Pitch = TWPawn_GunPitch + (Save != nullptr ? static_cast<double>(Save->GunPitch) : 0.0);
	for (int32 Side = 0; Side < 2; ++Side)
	{
		const UMotionControllerComponent* GripAt = GripPose[Side];
		const UMotionControllerComponent* AimAt = AimPose[Side];
		const bool bNow = GripAt->IsTracked();
		if (bNow)
		{
			// 部品の相対姿勢がそのまま追跡空間の姿勢。親の移動や回転は自分で掛ける
			// grip pose は軸の向きが違うので、aim だけ途切れたときも代わりには使わない
			if (AimAt->IsTracked())
			{
				AimLocal[Side] = AimAt->GetRelativeRotation().Quaternion();
			}
			PalmLocal[Side] = TWTracking::Palm(GripAt->GetRelativeLocation(), AimLocal[Side], Pitch, TWPawn_PalmOffset, Side == 1);
		}
		bPalmTracked[Side] = bNow;
	}
}

void ATWPawn::GatherFlatHands()
{
	// 画面の中心が指す点へ、両手の銃口と射出口を向ける
	const FVector Eye = HeadLocation();
	const FQuat View = TWTracking::YawQuat(Yaw) * HeadLocalRot;
	const FVector Dir = View.RotateVector(FVector::ForwardVector);
	FVector Target = Eye + Dir * 9000.0;
	FTWHit Hit;
	if (Query.LineTrace(Eye + Dir * 60.0, Target, Hit) && !Hit.bStartPenetrating)
	{
		Target = Hit.Point;
	}
	if (FVector::DistSquared(Target, Eye) < 150.0 * 150.0)
	{
		Target = Eye + Dir * 150.0;
	}

	if (!bPaused && !bDead)
	{
		if (Input.Flat.Slot != INDEX_NONE)
		{
			TakeSlot(Input.Flat.Slot);
		}
		else if (Input.Flat.Next.bPressed)
		{
			const ATWItem* Now = RightHand->HeldItem();
			int32 From = -1;
			for (int32 I = 0; I < 5; ++I)
			{
				if (Now != nullptr && BodyRig->HomeOf(Now) == TWPawn_FlatSlots[I])
				{
					From = I;
				}
			}
			for (int32 I = 1; I <= 5; ++I)
			{
				const int32 Next = (From + I) % 5;
				if (BodyRig->ItemIn(TWPawn_FlatSlots[Next]) != nullptr)
				{
					TakeSlot(Next);
					break;
				}
			}
		}
		if (Input.Flat.Reload.bPressed)
		{
			if (ATWWeapon* Gun = Cast<ATWWeapon>(RightHand->HeldItem()))
			{
				Gun->AutoReload();
			}
		}
		if (Input.Flat.Use.bPressed)
		{
			// 左手を、見ている物まで伸ばす
			FTWHit Reach;
			bFlatReach = Query.SweepSphere(Eye, Eye + Dir * 260.0, 6.0, Reach) && !Reach.bStartPenetrating;
			FlatReach = TWTracking::ToLocal(OriginAt, Yaw, bFlatReach ? Reach.Location : Eye + Dir * 90.0);
			bFlatReach = true;
		}
		if (!Input.Flat.Use.bDown)
		{
			bFlatReach = false;
		}
	}

	for (int32 Side = 0; Side < 2; ++Side)
	{
		FVector At = Eye + View.RotateVector(TWPawn_FlatHand[Side]);
		if (Side == 0 && bFlatReach)
		{
			// 掴んだ後は視線と一緒に動かす(レバーを引ける)
			const double Arm = FVector::Dist(FlatReach, HeadLocal);
			At = Eye + Dir * Arm;
		}
		const FQuat Rot = TWTracking::Facing(Target - At, View.RotateVector(FVector::UpVector));
		PalmLocal[Side] = FTransform(TWTracking::YawQuat(Yaw).Inverse() * Rot, TWTracking::ToLocal(OriginAt, Yaw, At));
		bPalmTracked[Side] = true;
	}

	// キーボードの状態を、コントローラーと同じ形へ詰め直す
	const double Dt = GetWorld()->GetDeltaSeconds();
	FTWHandButtons& L = Input.Hand[0];
	FTWHandButtons& R = Input.Hand[1];
	L.Trigger = 0.0f;
	R.Trigger = Input.Flat.Fire.bDown && UsesTrigger(1) ? 1.0f : 0.0f;
	R.TriggerButton.Update(Input.Flat.Fire.bDown, Dt);
	L.Upper.Update(Input.Flat.HookLeft.bDown, Dt);
	R.Upper.Update(Input.Flat.HookRight.bDown, Dt);
	L.GripButton.Update(Input.Flat.Use.bDown, Dt);
	R.GripButton.Update(!RightHand->IsEmpty(), Dt);
	L.Grip = L.GripButton.bDown ? 1.0f : 0.15f;
	R.Grip = R.GripButton.bDown ? 1.0f : 0.15f;
}

void ATWPawn::TakeSlot(int32 Slot)
{
	if (Slot < 0 || Slot >= UE_ARRAY_COUNT(TWPawn_FlatSlots))
	{
		return;
	}
	const ETWSlot Wanted = TWPawn_FlatSlots[Slot];
	ATWItem* Now = RightHand->HeldItem();
	const bool bSame = Now != nullptr && BodyRig->HomeOf(Now) == Wanted;
	if (Now != nullptr)
	{
		RightHand->Release();
		if (IsValid(Now) && Now->ItemState() != ETWItemState::Holstered)
		{
			BodyRig->Holster(Now, BodyRig->HomeOf(Now));
		}
	}
	if (bSame)
	{
		return;                                 // 同じ番号をもう一度押したらしまう
	}
	if (ATWItem* Item = BodyRig->TakeOut(Wanted))
	{
		if (!RightHand->Grab(Item, 0))
		{
			BodyRig->Holster(Item, Wanted);
		}
	}
}

void ATWPawn::PoseHands(double Dt)
{
	if (Dt > 0.0)
	{
		LeftHand->SetMotionCut(bSnapped || bPoseCut);
		RightHand->SetMotionCut(bSnapped || bPoseCut);
		bPoseCut = false;
	}
	for (int32 Side = 0; Side < 2; ++Side)
	{
		Hand(Side)->UpdatePose(TWTracking::ToWorld(OriginAt, Yaw, PalmLocal[Side]), bPalmTracked[Side], Dt);
	}
}

void ATWPawn::PlaceOrigin()
{
	const double Seat = Save != nullptr && Save->bSeated && !bFlat ? static_cast<double>(Save->SeatedOffset) : 0.0;
	OriginAt = TWTracking::OriginFor(Move.Feet, Yaw, HeadLocal, Seat - EyeLower);
	SetActorLocationAndRotation(OriginAt, TWTracking::YawQuat(Yaw));
	if (bFlat)
	{
		Camera->SetRelativeLocationAndRotation(HeadLocal, HeadLocalRot, false, nullptr, ETeleportType::None);
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 移動

bool ATWPawn::UsesTrigger(int32 Side) const
{
	// 銃は撃つ、手榴弾はピンを抜く。他の物でも、持ったまま引き金に触れて射出されると危ない。刀の柄や先台に添えた手も同じ
	return !Hand(Side)->IsEmpty();
}

void ATWPawn::ReadHooks(FTWMoveInput& In)
{
	const double Back = bFlat ? Input.Flat.Move.Y : Input.Hand[MoveSide()].Stick.Y;
	for (int32 Side = 0; Side < 2; ++Side)
	{
		const FTWHandButtons& B = Input.Hand[Side];
		// 引き金は、何も持っておらずメニューも指していないときだけ射出になる
		const bool bTriggerFree = !bFlat && !UsesTrigger(Side) && !(bLaserOnMenu && LaserHand == Side);
		FTWHandInput& Out = In.Hands[Side];
		if (HookBy[Side] == 1 && !B.TriggerButton.bDown)
		{
			HookBy[Side] = 0;
		}
		if (HookBy[Side] == 2 && !B.Upper.bDown)
		{
			HookBy[Side] = 0;
		}
		// 押した瞬間だけを見る。引き金を引いたまま銃を離しても誤射しない
		if (B.Upper.bPressed)
		{
			HookBy[Side] = 2;
			Out.bHookPressed = true;
		}
		else if (bTriggerFree && B.TriggerButton.bPressed)
		{
			HookBy[Side] = 1;
			Out.bHookPressed = true;
		}
		Out.bHookHeld = HookBy[Side] != 0;
		Out.Reel = 0.0;
		if (HookBy[Side] == 2)
		{
			Out.Reel = Back < -0.4 ? 0.0 : 1.0;
		}
		else if (HookBy[Side] == 1)
		{
			Out.Reel = TWTracking::ReelOf(B.Trigger);
		}
		HookReel[Side] = Out.Reel;
	}
}

void ATWPawn::TickMove(double Dt)
{
	const int32 Walk = MoveSide();
	const FQuat Frame = TWTracking::YawQuat(Yaw);
	const double HeadYaw = TWTracking::Heading(Frame * HeadLocalRot, Yaw);
	const double Seat = Save != nullptr && Save->bSeated && !bFlat ? static_cast<double>(Save->SeatedOffset) : 0.0;
	const bool bControl = !bDead && RescueLeft < 0.0;

	FTWMoveInput In;
	In.EyeHeight = HeadLocal.Z + Seat;
	In.RoomDelta = RoomStep;
	In.ViewYaw = HeadYaw;

	if (!bFlat)
	{
		// ジャンプとしゃがみは回転用スティックの上下
		const FVector2D Stick = Input.Hand[1 - Walk].Stick;
		const bool bUp = Input.Jump.bDown ? Stick.Y > 0.35 : Stick.Y > 0.6 && Stick.Y > TWPawn_JumpSide * FMath::Abs(Stick.X);
		Input.Jump.Update(bUp, Dt);
		Input.bCrouch = Input.bCrouch ? Stick.Y < -0.35 : Stick.Y < -0.6 && -Stick.Y > TWPawn_JumpSide * FMath::Abs(Stick.X);
		if (Save != nullptr && Save->bHandOriented && bPalmTracked[Walk])
		{
			In.ViewYaw = TWTracking::Heading(Frame * PalmLocal[Walk].GetRotation(), HeadYaw);
		}
	}

	if (bControl)
	{
		In.Stick = bFlat ? Input.Flat.Move : TWTracking::DeadZone(Input.Hand[Walk].Stick, 0.15, 0.92);
		In.bJumpPressed = Input.Jump.bPressed;
		In.bJumpHeld = Input.Jump.bDown;
		In.bCrouch = Input.bCrouch;
		// 押し込みは切り替え式、前いっぱいに倒し続けると自動で走る
		if (Input.Hand[Walk].StickClick.bPressed && !bFlat)
		{
			bSprintOn = !bSprintOn;
		}
		FullStick = In.Stick.Y > 0.9 ? FullStick + Dt : 0.0;
		if (In.Stick.Size() < 0.3 || In.Stick.Y < 0.1)
		{
			bSprintOn = false;
		}
		In.bSprint = bFlat ? Input.bSprint : bSprintOn || FullStick > 0.6;
		ReadHooks(In);
	}
	else
	{
		HookBy[0] = 0;
		HookBy[1] = 0;
		HookReel[0] = 0.0;
		HookReel[1] = 0.0;
	}

	TickZone(Dt, bControl);
	TakeHooks(In, bControl);

	for (int32 Side = 0; Side < 2; ++Side)
	{
		const UTWHand* H = Hand(Side);
		FTWHandInput& Out = In.Hands[Side];
		FVector Ignored;
		Out.Pos = H->Palm();
		Out.AimOrigin = Gauntlet(Side)->MuzzleLocation();
		Out.AimDir = Gauntlet(Side)->MuzzleDirection();
		Out.bGrip = bControl && Input.Hand[Side].GripButton.bDown;
		// 手の届く所に物があれば、縁より物を優先する。掴んでいる縁は手放さない
		Out.bCanClimb = !bFlat && H->IsEmpty() && (Move.bHandHold[Side] || !H->HoverPoint(Ignored));
		// 1 段回った瞬間の手の飛びを「腕を引いた」と数えさせない
		Out.bTracked = H->IsTracked() && (!bSnapped || Move.bHandHold[Side]);
	}

	if (const UTWRegistry* Registry = UTWRegistry::Get(this))
	{
		Registry->GatherHookPoints(HeadLocation(), TWPawn_HookPointRange, Move.HookPoints);
	}
	const bool bStood = Move.IsGrounded();
	const FVector FeetWas = Move.Feet;
	const FVector NormalWas = Move.GroundNormal;
	const FVector Ride = bStood && Move.GroundBody != INDEX_NONE ? Query.BodyVelocityAt(Move.GroundBody, FeetWas) * Dt : FVector::ZeroVector;
	Move.Tick(Dt, In, Query);

	// 目を下げる速さ。フックで引かれている間は、腕を引いたと誤判定されない速さに抑える
	const double WantLower = TWTracking::EyeDrop(In.EyeHeight, Move.HalfHeight());
	const double MaxStep = (Move.IsHooked() ? 150.0 : 480.0) * Dt;
	if (bStood && Move.IsGrounded() && !Move.IsHooked())
	{
		// 段差では足元が 1 フレームで跳ぶ。頭はその場に残し、下の追従で滑らかに追い付かせる。目はカプセルの上端 (+12 cm) を越えない
		const double Jump = TWTracking::StepJump(Move.Feet - FeetWas - Ride, NormalWas, Move.GroundNormal);
		EyeLower = FMath::Clamp(EyeLower + Jump, FMath::Min(EyeLower, WantLower - 12.0), FMath::Max(EyeLower, WantLower + 30.0));
	}
	EyeLower += FMath::Clamp((WantLower - EyeLower) * TWExpAlpha(16.0, Dt), -MaxStep, MaxStep);
	PlaceOrigin();
	PoseHands(Dt);
	TickCatch(Dt);
	TickKick(Dt);

	for (int32 Side = 0; Side < 2; ++Side)
	{
		UTWHand* H = Hand(Side);
		H->SetClimbing(Move.bHandHold[Side]);
		FTWHandButtons Buttons = Input.Hand[Side];
		// 頁を閉じた引き金が、そのまま銃の発射にならないよう、離すまで伏せる
		bMenuTrigger[Side] = (bLaserOnMenu && Side == LaserHand) || (bMenuTrigger[Side] && Buttons.TriggerButton.bDown);
		if (bDead || bMenuTrigger[Side])
		{
			Buttons.Trigger = 0.0f;             // メニューを押す引き金で発砲しない
			Buttons.TriggerButton = FTWButton();
		}
		H->UpdateGrab(Buttons, Dt);
		if (Move.bHandHold[Side])
		{
			H->PinVisual(FTransform(H->GetComponentQuat(), Move.HoldPoint[Side]));
		}
	}

	// 左手が空なら下ボタン長押しで正面と高さを合わせ直す
	const FTWButton& Low = Input.Hand[0].Lower;
	if (Low.bPressed)
	{
		bRecenterDone = false;
	}
	if (Low.bDown && Low.Held > 0.8 && !bRecenterDone && LeftHand->IsEmpty())
	{
		bRecenterDone = true;
		Recenter();
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 集中と間一髪

void ATWPawn::TickZone(double Dt, bool bControl)
{
	UTWRegistry* const Registry = UTWRegistry::Get(this);
	UTWSfx* const Sfx = Registry != nullptr ? Registry->Sfx() : nullptr;
	ATWGameMode* const Mode = Registry != nullptr ? Registry->GameMode() : nullptr;
	GrazeLock = FMath::Max(0.0, GrazeLock - Dt);
	if (!bControl)
	{
		if (Zone.bOn)
		{
			Zone.Cancel();
		}
	}
	else if (bFlat ? Input.Flat.Focus.bPressed : Input.Hand[1 - MoveSide()].StickClick.bPressed)
	{
		Done |= Zone.Toggle() ? ETWLesson::Focus : 0;               // 間一髪で勝手に始まったぶんは、覚えたことにしない
	}
	if (Mode != nullptr && Mode->Director().Phase == ETWPhase::Hub && !Zone.bOn && Zone.Meter < 50.0)
	{
		Zone.Gain(FMath::Min(12.0 * Dt, 50.0 - Zone.Meter));    // 出撃前は何度でも試せる
	}
	Zone.Tick(Dt);
	Move.FocusGravity = Zone.Gravity();
	if (Registry != nullptr)
	{
		Registry->SetWorldScale(Zone.Scale);
	}
	if (Sfx != nullptr)
	{
		Sfx->Duck(Zone.Alpha());
		if (Zone.Events.bStarted)
		{
			Sfx->Play2D(TEXT("S_Focus_In"), 0.8f);
		}
		if (Zone.Events.bEnded)
		{
			Sfx->Play2D(TEXT("S_Focus_Out"), 0.7f);
		}
		if (Zone.Events.bDenied)
		{
			Sfx->Play2D(TEXT("S_UI_Fail"), 0.5f);
		}
	}
	if (FocusLoop != nullptr)
	{
		FocusLoop->SetVolumeMultiplier(static_cast<float>(0.55 * Zone.Alpha()));
	}
	if (Zone.Events.bStarted)
	{
		Thump(0.5f, 0.09f);
	}
	if (Zone.Events.bDenied)
	{
		Hand(1 - MoveSide())->Haptic(0.25f, 0.05f);
	}
	if (Mode != nullptr && (Zone.Events.bStarted || Zone.Events.bEnded))
	{
		Mode->NotifyFocus();
	}
}

void ATWPawn::Graze(const FVector& At)
{
	const bool bQuick = Move.IsDashing() || Move.Velocity.SizeSquared() > TWPawn_DodgeSpeed * TWPawn_DodgeSpeed;
	if (!bQuick || bDead || bPaused || RescueLeft >= 0.0 || GrazeLock > 0.0)
	{
		return;
	}
	GrazeLock = 0.5;
	Zone.Gain(8.0);
	if (Save == nullptr || Save->bAutoFocus)
	{
		Zone.TriggerDodge();
	}
	const UTWRegistry* const Registry = UTWRegistry::Get(this);
	if (UTWSfx* const Sfx = Registry != nullptr ? Registry->Sfx() : nullptr)
	{
		Sfx->Play2D(TEXT("S_Dodge"), 0.8f);
	}
	if (ATWGameMode* const Mode = Registry != nullptr ? Registry->GameMode() : nullptr)
	{
		Mode->AddFlow(0.12);
	}
	// かすめた側の手だけに伝える
	const FVector Right = TWTracking::YawQuat(HeadRotation().Yaw).RotateVector(FVector::RightVector);
	Hand(FVector::DotProduct(At - Chest(), Right) > 0.0 ? 1 : 0)->Haptic(0.8f, 0.08f, 0.8f);
}

void ATWPawn::NotifyDeflect(const FVector& /*At*/, int32 Count)
{
	Zone.Gain(6.0 * FMath::Clamp(Count, 1, 3));
	Move.RefundDash();
	Thump(0.6f, 0.05f);
	const UTWRegistry* const Registry = UTWRegistry::Get(this);
	if (ATWGameMode* const Mode = Registry != nullptr ? Registry->GameMode() : nullptr)
	{
		Mode->AddFlow(0.1);
	}
}

void ATWPawn::Reward(const FTWScoreEvent& Score)
{
	if (bDead)
	{
		return;
	}
	Heal(Score.Heal);
	Zone.Gain(Score.Focus);
	Move.RefundDash();
}

void ATWPawn::Thump(float Strength, float Seconds)
{
	const float Amount = FMath::Clamp(Strength, 0.0f, 1.0f);
	LeftHand->Haptic(Amount, Seconds, 0.3f);
	RightHand->Haptic(Amount, Seconds, 0.3f);
}

// ---------------------------------------------------------------------------------------------------------------------
// 敵へのフックと蹴り

ATWEnemy* ATWPawn::FindPrey(const FVector& From, const FVector& Dir) const
{
	const UTWRegistry* const Registry = UTWRegistry::Get(this);
	if (Registry == nullptr)
	{
		return nullptr;
	}
	ATWEnemy* Best = nullptr;
	double BestTurn = FMath::DegreesToRadians(TWPawn_PreyAngle);
	for (const TWeakObjectPtr<ATWEnemy>& One : Registry->Enemies())
	{
		ATWEnemy* const Enemy = One.Get();
		if (Enemy == nullptr || !Enemy->IsAlive() || Enemy->Kind() == ETWEnemy::Lockmaster || Enemy->IsCarried())
		{
			continue;                           // 閘門の主は、体を足場として普通に射抜ける
		}
		const FVector To = Enemy->Center() - From;
		const double Along = FVector::DotProduct(To, Dir);
		if (Along < 160.0 || Along > Move.Cfg.HookRange)
		{
			continue;
		}
		// 近い敵は体の太さぶん、広く狙える
		const double Miss = FMath::Max(0.0, FVector::Dist(To, Dir * Along) - 40.0);
		const double Turn = FMath::Atan2(Miss, Along);
		if (Turn < BestTurn)
		{
			BestTurn = Turn;
			Best = Enemy;
		}
	}
	if (Best != nullptr)
	{
		FTWHit Wall;
		const FVector At = Best->Center();
		if (Query.LineTrace(From, At, Wall) && FVector::DistSquared(Wall.Location, At) > 45.0 * 45.0)
		{
			return nullptr;
		}
	}
	return Best;
}

void ATWPawn::TakeHooks(FTWMoveInput& In, bool bControl)
{
	const UTWRegistry* const Registry = UTWRegistry::Get(this);
	for (int32 Side = 0; Side < 2; ++Side)
	{
		FCatch& C = Catch[Side];
		FTWHandInput& Out = In.Hands[Side];
		const bool bBusy = C.State != ECatch::None && C.State != ECatch::Back;
		if (!bControl)
		{
			if (bBusy)
			{
				DropCatch(Side, true);
			}
			continue;
		}
		if (bBusy)
		{
			const bool bJump = C.State == ECatch::Tow && In.bJumpPressed;
			In.bJumpPressed = In.bJumpPressed && !bJump;        // 壁のフックと同じ。跳ぶ操作の 1 回目は放すだけ
			if (Out.bHookHeld && !bJump)
			{
				Out.bHookPressed = false;
				Out.bHookHeld = false;
				continue;
			}
			ATWEnemy* const Enemy = C.Enemy.Get();
			if (Enemy != nullptr && (C.State == ECatch::Hang || C.State == ECatch::Pull))
			{
				// 腕を振って放せば投げ付ける。机の上では見ている方へ
				const FVector Swing = Hand(Side)->HandVelocity() - Move.Velocity;
				const double Speed = Swing.Size();
				if (bFlat && C.State == ECatch::Hang)
				{
					Enemy->Fling(HeadRotation().Vector() * 1500.0, StyleNow());
				}
				else if (!bFlat && !bSnapped && Speed > TWPawn_FlingHand)
				{
					const FVector Way = Swing / Speed;
					Enemy->Fling(Way * FMath::Clamp(Speed * 3.2, 900.0, 2200.0) + Move.Velocity * 0.5, StyleNow());
				}
				if (Enemy->IsCarried() && Registry != nullptr && Registry->Sfx() != nullptr)
				{
					Registry->Sfx()->Play(TEXT("S_Yank"), Enemy->Center(), 0.9f, 1.15f, 3000.0f);
				}
			}
			DropCatch(Side, true);
			continue;
		}
		if (Out.bHookPressed)
		{
			C.State = ECatch::None;
			ATWEnemy* const Enemy = Prey[Side].Get();
			if (Enemy != nullptr && Enemy->IsAlive() && !Enemy->IsCarried() && Move.Hooks[Side].State == ETWHookState::Idle)
			{
				C.Enemy = Enemy;
				C.State = ECatch::Fly;
				C.T = 0.0;
				C.Tip = Gauntlet(Side)->MuzzleLocation();
				C.Dir = (Enemy->Center() - C.Tip).GetSafeNormal(1e-4, Gauntlet(Side)->MuzzleDirection());
				C.bFired = true;
				Out.bHookPressed = false;
				Out.bHookHeld = false;
			}
		}
	}
}

void ATWPawn::DropCatch(int32 Side, bool bBack)
{
	FCatch& C = Catch[Side];
	C.bLetGo = bBack && C.State != ECatch::None && C.State != ECatch::Back;
	C.State = bBack ? ECatch::Back : ECatch::None;
	C.Enemy.Reset();
	C.T = 0.0;
}

FTWHook ATWPawn::ShownHook(int32 Side) const
{
	const FCatch& C = Catch[Side];
	if (C.State == ECatch::None || Move.Hooks[Side].State != ETWHookState::Idle)
	{
		return Move.Hooks[Side];
	}
	FTWHook Hook;
	Hook.State = C.State == ECatch::Fly ? ETWHookState::Flying : (C.State == ECatch::Back ? ETWHookState::Returning : ETWHookState::Attached);
	Hook.Tip = C.Tip;
	Hook.Dir = C.Dir;
	Hook.Normal = -C.Dir;
	Hook.Surface = ETWSurface::Metal;
	Hook.Tension = C.State == ECatch::Pull || C.State == ECatch::Tow ? 0.8 : 0.0;
	return Hook;
}

void ATWPawn::TickCatch(double Dt)
{
	UTWRegistry* const Registry = UTWRegistry::Get(this);
	for (int32 Side = 0; Side < 2; ++Side)
	{
		FCatch& C = Catch[Side];
		C.bBit = false;
		const FVector Muzzle = Gauntlet(Side)->MuzzleLocation();
		if (C.State == ECatch::Back)
		{
			const FVector Left = Muzzle - C.Tip;
			const double Step = 14000.0 * Dt;
			C.Tip = Left.SizeSquared() <= Step * Step ? Muzzle : C.Tip + Left.GetSafeNormal() * Step;
			C.State = C.Tip.Equals(Muzzle, 1.0) ? ECatch::None : ECatch::Back;
		}
		else if (C.State != ECatch::None)
		{
			ATWEnemy* const Enemy = C.Enemy.Get();
			if (Enemy == nullptr || !Enemy->IsAlive() || !Hand(Side)->IsTracked())
			{
				DropCatch(Side, true);
			}
			else
			{
				const FVector At = Enemy->Center();
				const FVector To = At - (C.State == ECatch::Fly ? C.Tip : Muzzle);
				const double Dist = To.Size();
				C.Dir = To.GetSafeNormal(1e-4, C.Dir);
				C.T += Dt;
				if (C.State == ECatch::Fly)
				{
					const double Step = Move.Cfg.HookSpeed * Dt;
					C.Tip = Dist <= Step + 25.0 ? At : C.Tip + C.Dir * Step;
					if (Dist <= Step + 25.0)
					{
						C.bBit = true;
						C.T = 0.0;
						const double Far = FVector::Dist(At, Muzzle);
						C.State = Enemy->IsLight() ? ECatch::Pull : ECatch::Tow;
						C.Speed = FMath::Max(Far / TWPawn_PullTime, 800.0);
						Enemy->Stun(Enemy->IsLight() ? 0.6 : 0.8);
						if (Registry != nullptr)
						{
							Registry->HitStop(Enemy, 0.04);
						}
						if (C.State == ECatch::Tow)
						{
							Move.Launch(C.Dir * 500.0 + FVector(0.0, 0.0, Move.IsGrounded() ? 260.0 : 0.0), false);
						}
					}
				}
				else if (C.State == ECatch::Tow)
				{
					// 相手へ真っ直ぐ引かれる。横へ流れる勢いは殺し、着いたところで蹴りになる
					const FVector Way = (At - Chest()).GetSafeNormal(1e-4, C.Dir);
					const double Along = FVector::DotProduct(Move.Velocity, Way);
					const double Gain = FMath::Clamp(TWPawn_TowSpeed - Along, 0.0, Move.Cfg.ReelAccel * Dt);
					const FVector Side0 = Move.Velocity - Way * Along;
					const double Lift = Move.Cfg.Gravity * (1.0 - Move.Cfg.ReelGravity) * Zone.Gravity() * Dt;
					Move.Launch(Way * Gain - Side0 * TWExpAlpha(5.0, Dt) + FVector(0.0, 0.0, Lift), false);
					C.Tip = At;
					if (C.T > 3.0 || (C.T > 0.6 && Along < 120.0))
					{
						DropCatch(Side, true);              // 角に掛かって進めない
					}
				}
				else
				{
					const FVector Want = Muzzle + Gauntlet(Side)->MuzzleDirection() * TWPawn_HangReach;
					// 手元に来てからは体の動きに遅れず付いてくる
					Enemy->PullTo(Want, C.State == ECatch::Pull ? C.Speed + FMath::Max(0.0, Move.Velocity.Size()) : 2600.0, Dt);
					C.Tip = Enemy->Center();
					if (C.State == ECatch::Pull && (FVector::DistSquared(C.Tip, Want) < 35.0 * 35.0 || C.T > 1.2))
					{
						C.State = ECatch::Hang;
						C.T = 0.0;
						Hand(Side)->Haptic(0.5f, 0.05f);
					}
					else if (C.State == ECatch::Hang && C.T > TWPawn_HangTime)
					{
						DropCatch(Side, true);
					}
				}
			}
		}
		// 音・手応え・鋼索は壁のフックと同じ合図で動かす
		Move.Events.bHookFired[Side] |= C.bFired;
		Move.Events.bHookAttached[Side] |= C.bBit;
		Move.Events.bHookReleased[Side] |= C.bLetGo;
		C.bFired = false;
		C.bLetGo = false;
	}
}

void ATWPawn::TickKick(double Dt)
{
	KickGrace = FMath::Max(0.0, KickGrace - Dt);
	const bool bLoose = Move.IsAirborne() || Move.Mode == ETWMove::Slide;
	if (bDead || RescueLeft >= 0.0 || KickGrace > 0.0 || !bLoose || Move.Mode == ETWMove::Zip || Move.Velocity.SizeSquared() < TWPawn_KickSpeed * TWPawn_KickSpeed)
	{
		return;
	}
	UTWRegistry* const Registry = UTWRegistry::Get(this);
	if (Registry == nullptr)
	{
		return;
	}
	const double R = Move.Cfg.CapsuleRadius;
	const FVector Low = Move.Feet + FVector(0.0, 0.0, R);
	const FVector High = Move.Feet + FVector(0.0, 0.0, FMath::Max(R + 1.0, 2.0 * Move.HalfHeight() - R));
	for (const TWeakObjectPtr<ATWEnemy>& One : Registry->Enemies())
	{
		ATWEnemy* const Enemy = One.Get();
		// 捕まえて手元に吊った敵は、引き寄せた勢いで蹴らない
		if (Enemy == nullptr || !Enemy->IsAlive() || Enemy->Kind() == ETWEnemy::Lockmaster || Enemy->IsCarried())
		{
			continue;
		}
		FVector A;
		FVector B;
		double Thick = 0.0;
		Enemy->BodyLine(A, B, Thick);
		FVector OnMe;
		FVector OnFoe;
		FMath::SegmentDistToSegmentSafe(Low, High, A, B, OnMe, OnFoe);
		const FVector Gap = OnFoe - OnMe;
		if (Gap.SizeSquared() > FMath::Square(R + Thick + TWPawn_KickMargin))
		{
			continue;
		}
		const FVector Way = Gap.GetSafeNormal(1.0, (Enemy->Center() - Move.Center()).GetSafeNormal(1e-4, HeadRotation().Vector()));
		const FVector Closing = Move.Velocity - Enemy->RealVelocity();
		if (FVector::DotProduct(Closing, Way) < TWPawn_KickSpeed)
		{
			continue;
		}

		FTWDamage Damage;
		Damage.Amount = TWPawn_KickDamage;
		Damage.Impulse = 900.0;
		Damage.WeakMul = 1.0;
		Damage.Dir = Closing.GetSafeNormal(1e-4, Way);
		Damage.Normal = -Damage.Dir;
		Damage.Point = OnFoe - Way * FMath::Min(Thick, Gap.Size());
		Damage.Kind = ETWDamageKind::Kick;
		Damage.Style = StyleNow() | static_cast<uint32>(ETWStyle::Kick);     // 引き寄せられていた勢いも数えるので、放す前に見る
		KickGrace = 0.35;
		Done |= ETWLesson::Kick;
		for (int32 Side = 0; Side < 2; ++Side)
		{
			if (Catch[Side].State == ECatch::Tow)
			{
				DropCatch(Side, true);
			}
		}
		Move.KickOff();
		Enemy->TakeShot(Damage, nullptr);
		Enemy->Stun(0.9);
		Registry->HitStop(Enemy, 0.07);
		Thump(1.0f, 0.1f);
		if (UTWSfx* const Sfx = Registry->Sfx())
		{
			Sfx->Play(TEXT("S_Kick"), Damage.Point, 1.0f, 1.0f, 6000.0f);
		}
		if (ATWVfx* const Vfx = Registry->Vfx())
		{
			Vfx->Ring(Damage.Point, Damage.Dir, 95.0f, 0.24f, FLinearColor(0.6f, 0.95f, 0.9f, 0.9f));
			Vfx->Sparks(Damage.Point, Damage.Dir, 14, 1300.0f, FLinearColor(1.0f, 0.72f, 0.4f, 1.0f));
		}
		if (ATWGameMode* const Mode = Registry->GameMode())
		{
			Mode->AddFlow(0.1);
		}
		break;
	}
}

void ATWPawn::Streaks(int32 Count, const FVector& Dir)
{
	UTWRegistry* const Registry = UTWRegistry::Get(this);
	ATWVfx* const Vfx = Registry != nullptr ? Registry->Vfx() : nullptr;
	const FVector Way = Dir.GetSafeNormal(1e-4, FVector::ForwardVector);
	FVector Side;
	FVector Up;
	Way.FindBestAxisVectors(Up, Side);
	const FVector From = HeadLocation() - FVector(0.0, 0.0, 22.0);
	for (int32 I = 0; Vfx != nullptr && I < Count; ++I)
	{
		// 手の外側を流れる。視線の中央から 15 度より内へは入れない
		StreakTurn = (StreakTurn + 1) % 1024;
		const double Turn = 2.399963 * StreakTurn;
		const double Out = 72.0 + 13.0 * (StreakTurn % 4);
		const FVector At = From + (Side * FMath::Cos(Turn) + Up * FMath::Sin(Turn)) * Out + Way * (20.0 + 17.0 * (StreakTurn % 5));
		Vfx->Beam(At, At + Way * 150.0, TWPawn_Wind, 1.1f, 0.16f + 0.02f * static_cast<float>(StreakTurn % 4));
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 照準の印

void ATWPawn::TickAim()
{
	const UTWRegistry* Registry = UTWRegistry::Get(this);
	const FVector Eye = HeadLocation();
	AimTurn = 1 - AimTurn;
	for (int32 Side = 0; Side < 2; ++Side)
	{
		FAim& A = Aim[Side];
		const bool bIdle = Move.Hooks[Side].State == ETWHookState::Idle && !bDead && Hand(Side)->IsTracked() && Registry != nullptr;
		if (!bIdle || (Catch[Side].State != ECatch::None && Catch[Side].State != ECatch::Back))
		{
			A.bValid = false;
			Prey[Side].Reset();
		}
		else if (Side == AimTurn)
		{
			Prey[Side] = FindPrey(Gauntlet(Side)->MuzzleLocation(), Gauntlet(Side)->MuzzleDirection());
			A.bValid = !Prey[Side].IsValid() && Move.FindHookTarget(Gauntlet(Side)->MuzzleLocation(), Gauntlet(Side)->MuzzleDirection(), Query, A.At, A.bAssisted);
		}
		if (const ATWEnemy* const Enemy = Prey[Side].Get())
		{
			// 体の中心ではなく、こちらを向いた表面に出す
			const FVector At = Enemy->Center();
			Gauntlet(Side)->ShowTarget(true, At + (Eye - At).GetSafeNormal() * 45.0, Eye, true, true, true);
			continue;
		}
		Gauntlet(Side)->ShowTarget(A.bValid, A.At, Eye, A.bAssisted, FVector::Dist(A.At, Eye) < Move.Cfg.HookRange + 200.0);
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 安全な足場と救助

void ATWPawn::TickSafety(double Dt)
{
	if (RescueLeft >= 0.0)
	{
		RescueLeft -= Dt;
		if (RescueLeft < 0.0)
		{
			Move.Teleport(SafeFeet);
			bPoseCut = true;
			EyeLower = 0.0;
			PlaceOrigin();
			PoseHands(0.0);
			ChestWas = Chest();
			HeadWas = HeadLocation();
			Hp = FMath::Max(1.0, Hp - 10.0);
			SinceHurt = 0.0;
			RescueLeft = -1.0;
		}
		return;
	}

	// 広い静止した床に立っていた場所だけを覚える。採用は 1 回遅らせ、落ちる直前の縁を避ける
	const bool bSolid = Move.Mode == ETWMove::Ground && Move.GroundBody == INDEX_NONE && Move.GroundNormal.Z > 0.85;
	SafeT = bSolid ? SafeT + Dt : 0.0;
	if (SafeT > 0.5)
	{
		SafeT = 0.0;
		bool bWide = true;
		for (int32 I = 0; I < 4 && bWide; ++I)
		{
			const FVector Out = TWTracking::YawQuat(90.0 * I).RotateVector(FVector(100.0, 0.0, 0.0));
			FTWHit Hit;
			bWide = Query.LineTrace(Move.Feet + Out + FVector(0.0, 0.0, 60.0), Move.Feet + Out - FVector(0.0, 0.0, 60.0), Hit);
		}
		if (bWide)
		{
			SafeFeet = SafeNext;
			SafeNext = Move.Feet;
		}
	}

	if (bDead)
	{
		return;                                 // 倒れたまま水に浸かっても、しぶきを上げ続けない
	}
	bool bLost = Move.Velocity.Z < -2400.0 && Move.AirTime > 9.0;
	if (UTWRegistry* Registry = UTWRegistry::Get(this))
	{
		for (const TWeakObjectPtr<ATWZone>& Entry : Registry->Zones())
		{
			const ATWZone* Area = Entry.Get();
			if (Area == nullptr || (Area->ZoneKind != ETWZoneKind::Water && Area->ZoneKind != ETWZoneKind::OutOfWorld) || !Area->Contains(Move.Feet + FVector(0.0, 0.0, 40.0)))
			{
				continue;
			}
			bLost = true;
			if (Area->ZoneKind == ETWZoneKind::Water)
			{
				if (ATWVfx* Vfx = Registry->Vfx())
				{
					Vfx->Splash(Move.Feet + FVector(0.0, 0.0, 40.0), 180.0f);
				}
				if (UTWSfx* Sfx = Registry->Sfx())
				{
					Sfx->Play(TEXT("S_Imp_Water"), Move.Feet, 1.0f, 0.7f, 5000.0f);
				}
			}
			break;
		}
	}
	if (bLost)
	{
		Rescue();
	}
}

void ATWPawn::Rescue()
{
	if (RescueLeft < 0.0 && !bDead)
	{
		RescueLeft = TWPawn_FadeTime;
		Move.ReleaseHook(0);
		Move.ReleaseHook(1);
	}
}

void ATWPawn::Respawn(const FVector& Feet, float InYaw)
{
	Move.Teleport(Feet);
	bPoseCut = true;
	SafeFeet = Feet;
	SafeNext = Feet;
	SafeT = 0.0;
	EyeLower = 0.0;
	Hp = 100.0;
	SinceHurt = 100.0;
	bDead = false;
	RescueLeft = -1.0;
	Fade = 1.0;
	HurtGlow = 0.0;
	// 今どちらを向いて立っていても、見える向きが InYaw になるように追跡空間を回す
	Yaw = TWTracking::Wrap(static_cast<double>(InYaw) - (bFlat ? 0.0 : TWTracking::Heading(HeadLocalRot, 0.0)));
	FaceYaw = InYaw;
	bFacePending = !bHaveHead;
	LastHeadLocal = HeadLocal;
	PlaceOrigin();
	PoseHands(0.0);
	ChestWas = Chest();
	HeadWas = HeadLocation();
	Zone.Cancel();
	KickGrace = 0.0;
	for (int32 Side = 0; Side < 2; ++Side)
	{
		DropCatch(Side, false);
	}
}

void ATWPawn::Recenter()
{
	if (Save != nullptr && Save->bSeated && !bFlat)
	{
		// 座った目の高さを、立ったときの 165 cm に合わせる
		Save->SeatedOffset = static_cast<float>(FMath::Clamp(165.0 - HeadLocal.Z, 0.0, 90.0));
		Save->Store();
	}
	LastHeadLocal = HeadLocal;                  // 停止中に歩いたぶんは今ここで捨てる。残すと再開した瞬間に視界が飛ぶ
	PlaceOrigin();
	PoseHands(0.0);
	LeftHand->Haptic(0.4f, 0.08f);
	RightHand->Haptic(0.4f, 0.08f);
}

// ---------------------------------------------------------------------------------------------------------------------
// 体力

void ATWPawn::Hurt(double Amount, const FVector& From)
{
	if (bDead || bPaused || Amount <= 0.0 || RescueLeft >= 0.0)
	{
		return;
	}
	Hp -= Amount;
	SinceHurt = 0.0;
	const FVector Toward = From - HeadLocation();
	HurtDir = Toward.IsNearlyZero() ? FVector::ZeroVector : Toward.GetSafeNormal();
	HurtGlow = FMath::Clamp(FMath::Max(HurtGlow, 0.35 + Amount / 40.0), 0.0, 1.0);
	const float Kick = static_cast<float>(FMath::Clamp(0.4 + Amount / 50.0, 0.4, 1.0));
	LeftHand->Haptic(Kick, 0.14f, 0.35f);
	RightHand->Haptic(Kick, 0.14f, 0.35f);

	UTWRegistry* Registry = UTWRegistry::Get(this);
	if (UTWSfx* Sfx = Registry != nullptr ? Registry->Sfx() : nullptr)
	{
		Sfx->Play2D(TEXT("S_Hurt"), 0.9f);
	}
	ATWGameMode* Mode = Registry != nullptr ? Registry->GameMode() : nullptr;
	if (Mode != nullptr)
	{
		Mode->NotifyHurt();
	}
	if (Hp <= 0.0)
	{
		Hp = 0.0;
		bDead = true;
		Move.ReleaseHook(0);
		Move.ReleaseHook(1);
		Move.StopZip(false);
		if (Mode != nullptr)
		{
			Mode->NotifyPlayerDead();
		}
	}
}

void ATWPawn::Heal(double Amount)
{
	if (!bDead)
	{
		Hp = FMath::Clamp(Hp + Amount, 0.0, 100.0);
	}
}

bool ATWPawn::SegmentHitsBody(const FVector& A, const FVector& B, double Radius) const
{
	const double R = Move.Cfg.CapsuleRadius;
	const FVector Low = Move.Feet + FVector(0.0, 0.0, R);
	const FVector High = Move.Feet + FVector(0.0, 0.0, FMath::Max(R + 1.0, 2.0 * Move.HalfHeight() - R));
	FVector OnShot;
	FVector OnBody;
	FMath::SegmentDistToSegmentSafe(A, B, Low, High, OnShot, OnBody);
	return FVector::DistSquared(OnShot, OnBody) <= FMath::Square(R + Radius);
}

uint32 ATWPawn::StyleNow() const
{
	uint32 Style = ETWStyle::None;
	if (Move.IsAirborne())
	{
		Style |= ETWStyle::Air;
	}
	if (Move.Mode == ETWMove::WallRun || Move.Mode == ETWMove::WallClimb)
	{
		Style |= ETWStyle::WallRun;
	}
	if (Move.IsHooked() || IsTowed())
	{
		Style |= ETWStyle::Hooked;
	}
	if (Move.Mode == ETWMove::Zip)
	{
		Style |= ETWStyle::Zip;
	}
	if (Move.Mode == ETWMove::Slide)
	{
		Style |= ETWStyle::Slide;
	}
	if (Move.Velocity.SizeSquared() > 1000.0 * 1000.0)
	{
		Style |= ETWStyle::Fast;
	}
	if (Move.DashAge <= 0.6)
	{
		Style |= ETWStyle::Dash;
	}
	if (Zone.bOn)
	{
		Style |= ETWStyle::Focus;
	}
	return Style;
}

// ---------------------------------------------------------------------------------------------------------------------
// 設定・停止

void ATWPawn::ApplySettings()
{
	if (Save == nullptr)
	{
		return;
	}
	const UTWRegistry* Registry = UTWRegistry::Get(this);
	if (UTWSfx* Sfx = Registry != nullptr ? Registry->Sfx() : nullptr)
	{
		Sfx->SetVolumes(Save->Volume, Save->MusicVolume);
	}
	// 画質を下げるときは解像度と周辺視野の細かさだけを落とす。基準は設定ファイルの値で、無い変数は飛ばす
	if (IConsoleVariable* Scale = IConsoleManager::Get().FindConsoleVariable(TEXT("xr.SecondaryScreenPercentage.HMDRenderTarget")))
	{
		ScreenBase = ScreenBase < 0.0f ? Scale->GetFloat() : ScreenBase;
		if (ScreenBase > 1.0f)
		{
			Scale->Set(Save->bHighQuality ? ScreenBase : 0.82f * ScreenBase, ECVF_SetByCode, NAME_None);
		}
	}
	if (IConsoleVariable* Foveation = IConsoleManager::Get().FindConsoleVariable(TEXT("xr.OpenXRFBFoveationLevel")))
	{
		FoveationBase = FoveationBase < 0 ? Foveation->GetInt() : FoveationBase;
		Foveation->Set(Save->bHighQuality ? FoveationBase : 3, ECVF_SetByCode, NAME_None);
	}
	if (!bPaused)
	{
		PlaceOrigin();                          // 座りの高さが変わったかもしれない
	}
	else
	{
		// 停止中は歩いたぶんを溜めているので、足元へは引き戻さず高さだけ合わせる
		const double Seat = Save->bSeated && !bFlat ? static_cast<double>(Save->SeatedOffset) : 0.0;
		OriginAt.Z = TWTracking::OriginFor(Move.Feet, Yaw, HeadLocal, Seat - EyeLower).Z;
		SetActorLocation(OriginAt, false, nullptr, ETeleportType::None);
	}
}

void ATWPawn::StopFeel()
{
	LeftHand->StopHaptics();
	RightHand->StopHaptics();
	UAudioComponent* const Loops[] = { WindLoop, SlideLoop, HeartLoop, FocusLoop };
	for (UAudioComponent* Loop : Loops)
	{
		if (Loop != nullptr)
		{
			Loop->SetVolumeMultiplier(0.0f);
		}
	}
}

void ATWPawn::SetPaused(bool bInPaused)
{
	if (bPaused != bInPaused)
	{
		bPaused = bInPaused;
		bPoseCut = true;                        // 止まっている間に動かした手を、再開した瞬間の振りにしない
		StopFeel();
	}
	UGameplayStatics::SetGamePaused(this, bInPaused);
}

void ATWPawn::OpenPause()
{
	const UTWRegistry* Registry = UTWRegistry::Get(this);
	if (ATWGameMode* Mode = Registry != nullptr ? Registry->GameMode() : nullptr)
	{
		Mode->SetPausedByMenu(true);
	}
	SetPaused(true);
	Menu->Show(UTWMenuPanel::EPage::Pause, HeadLocation(), HeadRotation());
}

void ATWPawn::Shake(float Strength)
{
	const float Amount = FMath::Clamp(Strength, 0.0f, 1.0f);
	LeftHand->Haptic(Amount, 0.12f + 0.2f * Amount, 0.25f);
	RightHand->Haptic(Amount, 0.12f + 0.2f * Amount, 0.25f);
	PulseShade = FMath::Max(PulseShade, 0.6 * static_cast<double>(Amount));
}

// ---------------------------------------------------------------------------------------------------------------------
// 音と触覚

void ATWPawn::TickFeedback(double Dt)
{
	const FTWMoveEvents& E = Move.Events;
	UTWRegistry* Registry = UTWRegistry::Get(this);
	UTWSfx* Sfx = Registry != nullptr ? Registry->Sfx() : nullptr;
	ATWVfx* Vfx = Registry != nullptr ? Registry->Vfx() : nullptr;
	ATWGameMode* Mode = Registry != nullptr ? Registry->GameMode() : nullptr;
	const double Speed = Move.Velocity.Size();
	const double Flat = Move.Velocity.Size2D();
	const bool bWall = Move.Mode == ETWMove::WallRun || Move.Mode == ETWMove::WallClimb;

	// 壁に近い側の手だけを震わせ、どちらに壁があるかを伝える
	const FVector Right = TWTracking::YawQuat(HeadRotation().Yaw).RotateVector(FVector::RightVector);
	UTWHand* WallHand = FVector::DotProduct(Move.WallNormal, Right) < 0.0 ? RightHand : LeftHand;

	if (Sfx != nullptr)
	{
		if (E.Footsteps > 0)
		{
			const ETWSurface On = bWall ? ETWSurface::Stone : Move.GroundSurface;
			const float Loud = static_cast<float>(FMath::Clamp(0.28 + Flat / 1500.0, 0.28, 0.85));
			Sfx->Play(UTWSfx::StepName(On), Move.Feet, Loud, 1.0f, 2500.0f);
		}
		if (E.bLanded && E.LandSpeed > 180.0)
		{
			const bool bHard = E.LandSpeed > 950.0;
			Sfx->Play(bHard ? TEXT("S_Land_Hard") : TEXT("S_Land_Soft"), Move.Feet, static_cast<float>(FMath::Clamp(E.LandSpeed / 1100.0, 0.25, 1.0)), 1.0f, 2500.0f);
		}
		if (E.bJumped)
		{
			Sfx->Play(TEXT("S_Jump"), Move.Feet, 0.5f, 1.0f, 2000.0f);
		}
		if (E.bWallRunStart)
		{
			Sfx->Play(TEXT("S_WallRun"), Move.Feet, 0.7f, 1.0f, 2500.0f);
		}
		if (E.bMantle)
		{
			Sfx->Play(TEXT("S_Mantle"), Chest(), 0.7f, 1.0f, 2000.0f);
		}
	}
	if (E.bAirDash)
	{
		Done |= ETWLesson::Dash;
		Thump(0.65f, 0.08f);
		PulseShade = FMath::Max(PulseShade, 0.7);
		Streaks(8, E.DashDir);
		if (Sfx != nullptr)
		{
			Sfx->Play2D(TEXT("S_Dash"), 0.75f);
		}
	}
	else if (Move.IsDashing())
	{
		Streaks(2, Move.Velocity);
	}
	if (E.bAirJump)
	{
		Done |= ETWLesson::Dash;
		Thump(0.45f, 0.06f);
		if (Sfx != nullptr)
		{
			Sfx->Play(TEXT("S_AirJump"), Move.Feet, 0.75f, 1.0f, 3000.0f);
		}
		if (Vfx != nullptr)
		{
			Vfx->Ring(Move.Feet, FVector::UpVector, 75.0f, 0.28f, FLinearColor(0.55f, 0.95f, 0.92f, 0.7f));
		}
	}
	if (E.bSlideJump)
	{
		Thump(0.4f, 0.05f);
		Streaks(4, Move.Velocity);
		if (Sfx != nullptr)
		{
			Sfx->Play2D(TEXT("S_Dash"), 0.4f, 1.25f);
		}
	}
	if (E.bDashRefill)
	{
		Hand(1 - MoveSide())->Haptic(0.2f, 0.03f, 0.9f);
	}
	if (E.bLanded && E.LandSpeed > 500.0)
	{
		const float Thud = static_cast<float>(FMath::Clamp(E.LandSpeed / 1600.0, 0.2, 0.9));
		LeftHand->Haptic(Thud, 0.05f, 0.2f);
		RightHand->Haptic(Thud, 0.05f, 0.2f);
		if (Vfx != nullptr && E.LandSpeed > 800.0)
		{
			Vfx->Smoke(Move.Feet + FVector(0.0, 0.0, 6.0), FVector(0.0, 0.0, 40.0), 60.0f, 0.7f, 0.25f, FLinearColor(0.55f, 0.52f, 0.46f));
		}
	}
	if (bWall && E.Footsteps > 0)
	{
		WallHand->Haptic(0.3f, 0.03f);
	}
	if (E.bWallJump)
	{
		WallHand->Haptic(0.6f, 0.06f);
	}
	if (E.bMantle)
	{
		LeftHand->Haptic(0.35f, 0.05f);
		RightHand->Haptic(0.35f, 0.05f);
	}

	for (int32 Side = 0; Side < 2; ++Side)
	{
		UTWHand* H = Hand(Side);
		const FTWHook Hook = ShownHook(Side);
		const FVector Muzzle = Gauntlet(Side)->MuzzleLocation();
		if (E.bGrabbed[Side])
		{
			H->Haptic(0.45f, 0.04f);
			if (Sfx != nullptr)
			{
				Sfx->Play(TEXT("S_Grab"), H->Palm(), 0.7f, 1.0f, 1500.0f);
			}
		}
		if (E.bHookFired[Side])
		{
			H->Haptic(0.75f, 0.06f);
			if (Sfx != nullptr)
			{
				Sfx->Play(TEXT("S_Hook_Fire"), Muzzle, 0.85f, 1.0f, 4000.0f);
			}
			if (Vfx != nullptr)
			{
				Vfx->Smoke(Muzzle, Hook.Dir * 160.0, 9.0f, 0.35f, 0.3f, FLinearColor(0.8f, 0.82f, 0.85f));
			}
		}
		if (E.bHookAttached[Side])
		{
			H->Haptic(0.6f, 0.05f);
			if (Sfx != nullptr)
			{
				// 遠くに刺さった音も、手応えとして聞こえる大きさで鳴らす
				Sfx->Play(UTWSfx::HookName(Hook.Surface), Hook.Tip, 1.0f, 1.0f, 8000.0f);
			}
			if (Vfx != nullptr)
			{
				Vfx->Impact(Hook.Surface, Hook.Tip, Hook.Normal, Hook.Dir, nullptr);
			}
		}
		if (E.bHookMissed[Side])
		{
			H->Haptic(0.2f, 0.03f);
			if (Sfx != nullptr)
			{
				Sfx->Play(TEXT("S_Hook_Miss"), Muzzle, 0.6f, 1.0f, 2500.0f);
			}
		}
		if (E.bHookReleased[Side])
		{
			H->Haptic(0.3f, 0.03f);
			if (Sfx != nullptr)
			{
				Sfx->Play(TEXT("S_Hook_Release"), Muzzle, 0.6f, 1.0f, 2500.0f);
			}
		}
		if (E.bYank[Side])
		{
			H->Haptic(0.9f, 0.09f);
			if (Sfx != nullptr)
			{
				Sfx->Play(TEXT("S_Yank"), Muzzle, 0.9f, 1.0f, 3000.0f);
			}
		}
		if (Hook.State == ETWHookState::Attached && Hook.Tension > 0.25)
		{
			// 張力が続く間の細かい振動
			H->Haptic(static_cast<float>(0.05 + 0.2 * Hook.Tension), 0.03f, 0.8f);
		}
	}

	if (WindLoop != nullptr)
	{
		const double Wind = FMath::Clamp((Speed - 600.0) / 1600.0, 0.0, 1.0);
		WindLoop->SetVolumeMultiplier(static_cast<float>(0.9 * Wind));
		WindLoop->SetPitchMultiplier(static_cast<float>(0.8 + 0.5 * Wind));
	}
	if (SlideLoop != nullptr)
	{
		SlideLoop->SetVolumeMultiplier(Move.Mode == ETWMove::Slide ? static_cast<float>(FMath::Clamp(Flat / 900.0, 0.0, 0.9)) : 0.0f);
	}

	if (Mode != nullptr)
	{
		Mode->NotifyMotion(Speed, E.bLanded);
	}
	if (Mode != nullptr && !bDead)
	{
		double Flow = 0.0;
		Flow += E.bAirDash || E.bSlideJump ? 0.05 : 0.0;
		Flow += E.bWallJump ? 0.08 : 0.0;
		Flow += Move.IsHooked() && Speed > 1200.0 ? 0.05 * Dt : 0.0;
		Flow += Move.Mode == ETWMove::WallRun ? 0.06 * Dt : 0.0;
		Flow += E.bSlideStart ? 0.05 : 0.0;
		if (Flow > 0.0)
		{
			Mode->AddFlow(Flow);
		}
	}

	SinceHurt += Dt;
	if (!bDead && SinceHurt > 4.5)
	{
		Hp = FMath::Min(100.0, Hp + 14.0 * Dt);
	}
	if (HeartLoop != nullptr)
	{
		HeartLoop->SetVolumeMultiplier(!bDead && Hp < 30.0 ? static_cast<float>(0.4 + 0.5 * (1.0 - Hp / 30.0)) : 0.0f);
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 快適さ

void ATWPawn::TickComfort(double Dt)
{
	const double Strength = Save != nullptr ? static_cast<double>(Save->Vignette) : 0.45;
	// 立ち止まっている足場が動いても暗くしない。自分の速さだけで決める
	const double Speed = bPaused ? 0.0 : Move.Velocity.Size();
	const double Fast = FMath::Clamp((Speed - 700.0) / 1500.0, 0.0, 1.0);
	const double Want = bFlat ? 0.0 : FMath::Clamp(FMath::Max(0.85 * Fast, PulseShade) * Strength, 0.0, 0.95);
	ShadeNow += (Want - ShadeNow) * TWExpAlpha(Want > ShadeNow ? 14.0 : 4.0, Dt);
	PulseShade = FMath::Max(0.0, PulseShade - 2.5 * Dt);
	HurtGlow = FMath::Max(0.0, HurtGlow - 1.4 * Dt);

	const bool bDark = RescueLeft >= 0.0;
	Fade = FMath::Clamp(Fade + (bDark ? Dt : -Dt) / TWPawn_FadeTime, 0.0, 1.0);

	// 1 を超えると全面が黒くなる(M_Shade の決まり)
	double Amount = ShadeNow;
	if (bDead)
	{
		Amount = FMath::Max(Amount, 0.8);
	}
	if (Fade > 0.0)
	{
		Amount = FMath::Max(Amount, 2.0 * Fade);
	}
	const double LowHp = !bDead && Hp < 30.0 ? 0.35 * (1.0 - Hp / 30.0) : 0.0;
	const double Red = bDead ? 0.6 : FMath::Max(HurtGlow, LowHp);
	const double Calm = bPaused ? 0.0 : Zone.Alpha();
	const bool bShow = Amount > 0.01 || Red > 0.01 || Calm > 0.01;
	Shade->SetVisibility(bShow);
	if (bShow && ShadeMaterial != nullptr)
	{
		// 球はカメラに付いているので、撃たれた方向も頭の座標へ直す
		const FVector Local = (TWTracking::YawQuat(Yaw) * HeadLocalRot).UnrotateVector(HurtDir);
		ShadeMaterial->SetScalarParameterValue(TEXT("Amount"), static_cast<float>(Amount));
		ShadeMaterial->SetScalarParameterValue(TEXT("HurtAmount"), static_cast<float>(Red));
		ShadeMaterial->SetScalarParameterValue(TEXT("Focus"), static_cast<float>(Calm));   // 縁だけを青緑に
		ShadeMaterial->SetVectorParameterValue(TEXT("HurtDir"), FLinearColor(static_cast<float>(Local.X), static_cast<float>(Local.Y), static_cast<float>(Local.Z), 0.0f));
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 表示板

void ATWPawn::TickPanels(double Dt)
{
	const UTWRegistry* Registry = UTWRegistry::Get(this);
	ATWGameMode* Mode = Registry != nullptr ? Registry->GameMode() : nullptr;
	const FVector Eye = HeadLocation();

	if (Input.Menu.bPressed)
	{
		if (!Menu->IsShown() && !bDead)
		{
			OpenPause();
		}
		else if (Menu->IsShown() && bPaused)
		{
			Menu->Hide();
			if (Mode != nullptr)
			{
				Mode->SetPausedByMenu(false);
			}
			SetPaused(false);
		}
	}

	// 手首の計器は見えているときだけ描く
	const FTransform Plate = LeftGauntlet->DisplayTransform();
	Wrist->SetWorldLocationAndRotation(Plate.GetLocation(), Plate.GetRotation(), false, nullptr, ETeleportType::None);
	const FVector ToEye = Eye - Plate.GetLocation();
	const bool bSeen = LeftHand->IsTracked() && FVector::DotProduct(ToEye.GetSafeNormal(), Plate.GetRotation().RotateVector(FVector::ForwardVector)) > 0.15;
	Wrist->SetVisibility(bSeen);
	if (bSeen)
	{
		Wrist->Refresh(Dt, *this, Mode);
	}
	Caption->Refresh(Dt, *this, Mode);
	Trick->Refresh(Dt, *this, Mode);
	Menu->Refresh(Dt, *this, Mode);

	bLaserOnMenu = false;
	if (Menu->IsShown())
	{
		// 最後に引き金を引いた手からレーザーを出す
		for (int32 Side = 0; Side < 2 && !bFlat; ++Side)
		{
			if (Input.Hand[Side].TriggerButton.bPressed && Side != LaserHand)
			{
				LaserHand = Side;
				Input.Hand[Side].TriggerButton.bPressed = false;        // 持ち替えの 1 回目は押したことにしない
			}
		}
		const UTWHand* H = Hand(LaserHand);
		const FVector Dir = bFlat ? HeadRotation().Vector() : H->GetForwardVector();
		const FVector From = bFlat ? Eye : H->Palm() + Dir * 6.0;
		const bool bClick = bFlat ? Input.Flat.Fire.bPressed : Input.Hand[LaserHand].TriggerButton.bPressed;
		FVector Hit = From + Dir * 400.0;
		const FVector Miss = Hit;
		Menu->Point(From, Dir, bClick, Dt, *this, Mode, Hit);
		bLaserOnMenu = !Hit.Equals(Miss, 0.01);
		const double Length = FVector::Dist(From, Hit);
		Laser->SetVisibility(!bFlat && Menu->IsShown());
		Laser->SetWorldLocationAndRotation(From, TWTracking::Facing(Dir, FVector::UpVector), false, nullptr, ETeleportType::None);
		Laser->SetWorldScale3D(FVector(FMath::Max(Length, 1.0) / 100.0, 0.25, 0.25));
	}
	else
	{
		Laser->SetVisibility(false);
	}
}
