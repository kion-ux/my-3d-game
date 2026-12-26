// 使う・撃つ仕掛け: 蒸気口、圧力タンク、制御盤、鐘、的、弾薬箱
#include "World/TWGimmick.h"

#include "Components/PointLightComponent.h"
#include "Components/SceneComponent.h"
#include "Components/StaticMeshComponent.h"
#include "Core/TWDirector.h"
#include "Enemies/TWEnemy.h"
#include "Engine/EngineTypes.h"
#include "Engine/StaticMesh.h"
#include "Materials/MaterialInstanceDynamic.h"
#include "Player/TWHand.h"
#include "Player/TWPawn.h"
#include "Player/TWRig.h"
#include "Systems/TWAssets.h"
#include "Systems/TWGameMode.h"
#include "Systems/TWModel.h"
#include "Systems/TWRegistry.h"
#include "Systems/TWVfx.h"
#include "TideWall.h"

namespace
{
	constexpr double TWGus_VentRadius = 80.0;
	constexpr double TWGus_VentWait = 1.2;
	constexpr double TWGus_TankHp = 60.0;
	constexpr double TWGus_TankBlast = 170.0;
	constexpr double TWGus_TankRadius = 700.0;
	constexpr double TWGus_TankReturn = 45.0;
	constexpr double TWGus_LeverReach = 16.0;
	/** 手がこれだけ離れたら、レバーから滑って外れる */
	constexpr double TWGus_LeverSlip = 42.0;
	constexpr double TWGus_LeverDone = 0.97;
	constexpr double TWGus_BellRadius = 2500.0;
	constexpr double TWGus_BellStun = 3.0;
	constexpr double TWGus_BellWait = 12.0;
	constexpr double TWGus_TargetDown = 88.0;
	constexpr double TWGus_CrateReach = 190.0;
	constexpr double TWGus_CrateWait = 30.0;
	constexpr double TWGus_CrateHeal = 40.0;

	const FLinearColor TWGus_Steam(0.88f, 0.92f, 0.94f);
	const FLinearColor TWGus_Teal(0.05f, 0.47f, 0.39f);
	const FLinearColor TWGus_Brass(1.0f, 0.42f, 0.06f);
	const FLinearColor TWGus_Warn(0.8f, 0.09f, 0.03f);

	double TWGus_Step(float DeltaSeconds)
	{
		return FMath::Clamp(static_cast<double>(DeltaSeconds), 0.0, 0.1);
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 蒸気口
// ---------------------------------------------------------------------------------------------------------------------

ATWVent::ATWVent()
{
	ModelId = TEXT("VENT");
}

void ATWVent::Tick(float DeltaSeconds)
{
	Super::Tick(DeltaSeconds);
	const double Dt = TWGus_Step(DeltaSeconds);
	const FVector Mouth = GetActorTransform().TransformPosition(Model->Point(TEXT("launch"), FVector(0.0, 0.0, 16.0)));
	const double Before = Charge;
	Charge = FMath::Min(Charge + Dt / TWGus_VentWait, 1.0);

	PuffT -= Dt;
	if (PuffT <= 0.0)
	{
		// 溜まるほど湯気が濃くなり、次に使えるときが目で分かる
		PuffT = Charge >= 1.0 ? 0.35 : 0.7;
		if (ATWVfx* const Vfx = Fx(Mouth, 6000.0))
		{
			const float Thick = static_cast<float>(0.10 + 0.16 * Charge);
			Vfx->Smoke(Mouth, LaunchVelocity.GetSafeNormal() * (120.0 + 160.0 * Charge), 55.0f, 1.3f, Thick, TWGus_Steam);
		}
	}
	if (Before < 1.0 && Charge >= 1.0)
	{
		Sound(TEXT("S_Steam"), Mouth, 0.12f, 1500.0f);
	}

	ATWPawn* const Who = Player();
	if (Charge < 1.0 || Who == nullptr || Who->IsDead())
	{
		return;
	}
	const FTWMover& Body = Who->Mover();
	const FVector Off = Body.Feet - Mouth;
	// 縁を掴んでいる・乗り越えている最中に引きはがさない
	if (TWHorizontal(Off).SizeSquared() > FMath::Square(TWGus_VentRadius) || Off.Z < -35.0 || Off.Z > 70.0
		|| Body.Mode == ETWMove::Climb || Body.Mode == ETWMove::Mantle)
	{
		return;
	}
	Charge = 0.0;
	Who->Mover().Launch(LaunchVelocity, true);
	Who->Shake(0.55f);
	Sound(TEXT("S_Steam"), Mouth, 1.0f, 6000.0f);
	if (UTWRegistry* const Registry = UTWRegistry::Get(this))
	{
		Registry->Noise(Mouth, 1800.0);
	}
	if (ATWVfx* const Vfx = Fx(Mouth))
	{
		const FVector Up = LaunchVelocity.GetSafeNormal(1.0e-6, FVector::UpVector);
		for (int32 I = 0; I < 6; ++I)
		{
			Vfx->Smoke(Mouth + Up * (I * 35.0), Up * (900.0 - I * 90.0), 90.0f + 14.0f * static_cast<float>(I), 1.1f, 0.42f, TWGus_Steam);
		}
		Vfx->Ring(Mouth, Up, 170.0f, 0.35f, FLinearColor(0.8f, 0.9f, 0.95f, 0.5f));
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 圧力タンク
// ---------------------------------------------------------------------------------------------------------------------

ATWTank::ATWTank()
{
	ModelId = TEXT("TANK");
}

double ATWTank::TakeShot(FTWDamage& Damage, UPrimitiveComponent* Component)
{
	if (bBroken || Fuse >= 0.0 || Damage.Amount <= 0.0)
	{
		return 0.0;
	}
	const double Dealt = FMath::Min(Damage.Amount, Hp);
	Hp -= Damage.Amount;
	Style = Damage.Style;
	if (Hp <= 0.0)
	{
		// 別の爆発に巻かれたときは一拍おき、連鎖が見えるようにする
		Fuse = Damage.Kind == ETWDamageKind::Blast ? 0.18 : 0.04;
		Damage.bKilled = true;
		return Dealt;
	}
	if (Component != nullptr)
	{
		const FTransform Frame = GetActorTransform();
		LeakAt = Frame.InverseTransformPosition(Damage.Point);
		LeakDir = Frame.InverseTransformVectorNoScale(Damage.Normal).GetSafeNormal(1.0e-6, FVector::UpVector);
		LeakT = 4.0;
		Sound(TEXT("S_Steam"), Damage.Point, 0.4f, 2500.0f);
	}
	return Dealt;
}

void ATWTank::Tick(float DeltaSeconds)
{
	Super::Tick(DeltaSeconds);
	const double Dt = TWGus_Step(DeltaSeconds);
	if (Fuse >= 0.0)
	{
		Fuse -= Dt;
		if (Fuse < 0.0)
		{
			Explode();
		}
		return;
	}
	if (bBroken)
	{
		Return -= Dt;
		// 目の前や足元には現れない
		if (Return <= 0.0 && PlayerDistance(GetActorLocation()) > 600.0)
		{
			Restore(false);
		}
		return;
	}
	if (LeakT > 0.0)
	{
		const double Before = LeakT;
		LeakT -= Dt;
		// 0.12 秒ごとに 1 筋
		if (FMath::FloorToInt32(Before / 0.12) != FMath::FloorToInt32(LeakT / 0.12))
		{
			const FTransform Frame = GetActorTransform();
			const FVector At = Frame.TransformPosition(LeakAt);
			if (ATWVfx* const Vfx = Fx(At, 4000.0))
			{
				Vfx->Smoke(At, Frame.TransformVectorNoScale(LeakDir) * 260.0, 22.0f, 0.5f, 0.35f, TWGus_Steam);
			}
		}
	}
}

void ATWTank::Explode()
{
	Fuse = -1.0;
	bBroken = true;                                 // 先に立てておく。自分の爆風が自分へ戻ってくる
	Hp = 0.0;
	LeakT = 0.0;
	Return = TWGus_TankReturn;
	Model->SetPartVisible(0, false);
	if (Wreck == nullptr)
	{
		Wreck = AddMesh(TEXT("SM_Tank_Broken"), RootScene, FTransform::Identity, false);
	}
	if (Wreck != nullptr)
	{
		Wreck->SetVisibility(true);
	}
	if (UTWRegistry* const Registry = UTWRegistry::Get(this))
	{
		const FVector At = GetActorTransform().TransformPosition(Model->Point(TEXT("blast"), FVector(0.0, 0.0, 90.0)));
		Registry->Blast(At, TWGus_TankRadius, TWGus_TankBlast, Style | static_cast<uint32>(ETWStyle::Blast), this, 0.25);
	}
}

void ATWTank::Restore(bool bQuiet)
{
	bBroken = false;
	Fuse = -1.0;
	Hp = TWGus_TankHp;
	LeakT = 0.0;
	Style = 0;
	Model->SetPartVisible(0, true);
	if (Wreck != nullptr)
	{
		Wreck->SetVisibility(false);
	}
	if (!bQuiet)
	{
		const FVector At = GetActorLocation() + FVector(0.0, 0.0, 80.0);
		if (ATWVfx* const Vfx = Fx(At, 5000.0))
		{
			Vfx->Smoke(At, FVector(0.0, 0.0, 80.0), 160.0f, 1.2f, 0.4f, TWGus_Steam);
		}
	}
}

void ATWTank::Signal(FName What, double Value)
{
	static const FName Reset(TEXT("Reset"));
	if (What == Reset)
	{
		Restore(true);
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 制御盤
// ---------------------------------------------------------------------------------------------------------------------

ATWConsole::ATWConsole()
{
	ModelId = TEXT("CONSOLE");
	Lamp = CreateDefaultSubobject<UPointLightComponent>(TEXT("Lamp"));
	Lamp->SetupAttachment(RootScene);
	Lamp->SetMobility(EComponentMobility::Movable);
	Lamp->SetCastShadows(false);
	Lamp->SetAttenuationRadius(260.0f);
	Lamp->SetIntensity(0.0f);
}

void ATWConsole::BeginPlay()
{
	Super::BeginPlay();
	LeverPart = Model->FindPart(TEXT("Lever"));
	WheelPart = Model->FindPart(TEXT("Wheel"));
	// 灯の少し手前に置く。盤の中に置くと何も照らさない
	Lamp->SetRelativeLocation(Model->Point(TEXT("lamp"), FVector(9.0, 0.0, 107.0)) + FVector(22.0, 0.0, 26.0));
	UStaticMeshComponent* const Desk = Model->PartMesh(0);
	const int32 Slot = Desk != nullptr ? Desk->GetMaterialIndex(TEXT("MI_Lamp")) : INDEX_NONE;
	if (Slot != INDEX_NONE)
	{
		LampGlow = Desk->CreateDynamicMaterialInstance(Slot, nullptr, NAME_None);
	}
	bPower = bPower || Stage == 3;                  // 工房の開始レバーは初めから生きている
	if (UTWRegistry* const Registry = UTWRegistry::Get(this))
	{
		Registry->AddGrabbable(this);
	}
}

void ATWConsole::EndPlay(const EEndPlayReason::Type EndPlayReason)
{
	if (UTWRegistry* const Registry = UTWRegistry::Get(this))
	{
		Registry->RemoveGrabbable(this);
	}
	Super::EndPlay(EndPlayReason);
}

double ATWConsole::LeverMax() const
{
	const FTWModelDef* const Def = Model->Definition();
	return Def != nullptr && Def->Parts.IsValidIndex(LeverPart) ? FMath::Max(Def->Parts[LeverPart].Max, 10.0) : 100.0;
}

FVector ATWConsole::GripWorld() const
{
	const FVector HingeAt = Model->Point(TEXT("lever_hinge"), FVector(11.5, -46.0, 102.0));
	const FVector Rest = Model->Point(TEXT("lever"), FVector(-16.46, -46.0, 125.46)) - HingeAt;
	const FQuat Turn(FVector::RightVector, FMath::DegreesToRadians(Lever * LeverMax()));
	return Model->GetComponentTransform().TransformPosition(HingeAt + Turn.RotateVector(Rest));
}

double ATWConsole::HandAngle(const UTWHand& Hand) const
{
	const FVector HingeAt = Model->Point(TEXT("lever_hinge"), FVector(11.5, -46.0, 102.0));
	const FVector Rest = Model->Point(TEXT("lever"), FVector(-16.46, -46.0, 125.46)) - HingeAt;
	const FVector P = Model->GetComponentTransform().InverseTransformPosition(Hand.Palm()) - HingeAt;
	// Y 軸まわりの正の回転は、真上から +X(操作者)側へ倒れる向き
	return FMath::UnwindDegrees(FMath::RadiansToDegrees(FMath::Atan2(P.X, P.Z) - FMath::Atan2(Rest.X, Rest.Z)));
}

bool ATWConsole::QueryGrab(const UTWHand& Hand, FTWGrabQuery& Out) const
{
	if (bThrown || LeverPart == INDEX_NONE || (Holder.IsValid() && Holder.Get() != &Hand))
	{
		return false;
	}
	Out.Point = 0;
	Out.At = GripWorld();
	Out.Score = FVector::Dist(Hand.Palm(), Out.At);
	return Out.Score <= TWGus_LeverReach;
}

bool ATWConsole::BeginGrab(UTWHand& Hand, int32 Point)
{
	if (bThrown || (Holder.IsValid() && Holder.Get() != &Hand))
	{
		return false;
	}
	Holder = &Hand;
	bRefused = false;
	// 掴んだ瞬間にレバーが手へ飛びつかないよう、ずれを覚えておく
	GrabOffset = HandAngle(Hand) - Lever * LeverMax();
	Notch = FMath::FloorToInt32(Lever * 12.0);
	Hand.Haptic(0.35f, 0.03f, 0.6f);
	Sound(TEXT("S_Grab"), GripWorld(), 0.6f, 1200.0f);
	return true;
}

void ATWConsole::TickGrab(UTWHand& Hand, int32 Point, float Dt)
{
	if (FVector::Dist(Hand.Palm(), GripWorld()) > TWGus_LeverSlip)
	{
		Hand.Haptic(0.4f, 0.04f, 0.4f);
		Hand.Release();
		return;
	}
	const double Step = FMath::Clamp(static_cast<double>(Dt), 0.0, 0.1);
	if (!bThrown)
	{
		GrabOffset = Approach(GrabOffset, 0.0, 40.0 * Step);
		const double Pull = FMath::Clamp((HandAngle(Hand) - GrabOffset) / LeverMax(), 0.0, 1.0);
		const bool bFree = bPower && bArmed;
		const double Want = bFree || Pull < Lever ? Pull : FMath::Min(Pull, 0.06);
		Lever = Approach(Lever, Want, 3.2 * Step);     // 重いレバー。手より少し遅れて動く

		if (!bFree && !bRefused && Pull > 0.25)
		{
			bRefused = true;
			Hand.Haptic(0.6f, 0.06f, 0.3f);
			Sound(TEXT("S_UI_Fail"), GripWorld(), 0.7f, 1200.0f);
			const UTWRegistry* const Registry = UTWRegistry::Get(this);
			ATWGameMode* const Mode = !bPower && Registry != nullptr ? Registry->GameMode() : nullptr;
			if (Mode != nullptr)
			{
				Mode->Say(NSLOCTEXT("TideWall", "LeverDead", "圧力が来ていない。先に周りの番機を止めろ。"), FLinearColor(0.85f, 0.4f, 0.053f), 2.5);
			}
		}
		const int32 Tooth = FMath::FloorToInt32(Lever * 12.0);
		if (Tooth != Notch)
		{
			Notch = Tooth;
			Hand.Haptic(0.28f + 0.3f * static_cast<float>(Lever), 0.018f, 0.7f);
			Sound(TEXT("S_Selector"), GripWorld(), 0.3f, 900.0f);
		}
	}

	// 親指を柄の先へ、銃口の向きを盤の奥へ向けた握り
	const FVector Grip = GripWorld();
	const FTransform& Frame = Model->GetComponentTransform();
	const FVector Stick = (Grip - Frame.TransformPosition(Model->Point(TEXT("lever_hinge"), FVector(11.5, -46.0, 102.0)))).GetSafeNormal(1.0e-6, FVector::UpVector);
	const FVector Ahead = TWPlanar(-Frame.GetUnitAxis(EAxis::X), Stick, -Frame.GetUnitAxis(EAxis::Z));
	Hand.SetPose(ETWHandPose::Fist);
	Hand.PinVisual(FTransform(Basis(Ahead, Stick), Grip));

	if (!bThrown && bPower && bArmed && Lever >= TWGus_LeverDone)
	{
		Throw(Hand);
	}
}

void ATWConsole::EndGrab(UTWHand& Hand, int32 Point)
{
	if (Holder.Get() == &Hand)
	{
		Holder.Reset();
	}
}

void ATWConsole::Throw(UTWHand& Hand)
{
	bThrown = true;
	bArmed = false;
	Lever = 1.0;
	Model->SetMotion(LeverPart, LeverMax());
	Hand.Haptic(1.0f, 0.14f, 0.35f);
	const FVector At = GripWorld();
	Sound(TEXT("S_Lever"), At, 1.0f, 5000.0f);
	if (ATWVfx* const Vfx = Fx(At))
	{
		Vfx->Sparks(At, FVector::UpVector, 10, 260.0f, TWGus_Brass);
		Vfx->Glow(Lamp->GetComponentLocation(), 90.0f, 0.4f, FLinearColor(0.2f, 1.0f, 0.8f, 0.6f));
	}
	const UTWRegistry* const Registry = UTWRegistry::Get(this);
	if (ATWGameMode* const Mode = Registry != nullptr ? Registry->GameMode() : nullptr)
	{
		Mode->NotifyLever(Stage);                   // この中で Signal が返ってくることがある。以後は状態に触れない
	}
}

void ATWConsole::Signal(FName What, double Value)
{
	static const FName Power(TEXT("Power"));
	static const FName ProgressName(TEXT("Progress"));
	static const FName Reset(TEXT("Reset"));
	if (What == Power)
	{
		const bool bOn = Value > 0.5;
		if (bOn && !bPower)
		{
			Sound(TEXT("S_UI_Confirm"), Lamp->GetComponentLocation(), 0.8f, 4000.0f);
		}
		bPower = bOn;
		if (bOn)
		{
			bThrown = false;                        // 戻ったレバーをもう一度引ける
		}
	}
	else if (What == ProgressName)
	{
		Progress = FMath::Clamp(Value, 0.0, 1.0);
	}
	else if (What == Reset)
	{
		bThrown = false;
		bPower = Stage == 3;                        // 進行側もここで「電源なし」に戻り、以後は変化だけを知らせてくる
		Progress = 0.0;
	}
}

void ATWConsole::Tick(float DeltaSeconds)
{
	Super::Tick(DeltaSeconds);
	const double Dt = TWGus_Step(DeltaSeconds);
	if (!Holder.IsValid())
	{
		// 途中で離したレバーは、ばねで戻る
		Lever = Approach(Lever, bThrown ? 1.0 : 0.0, (bThrown ? 4.0 : 1.8) * Dt);
	}
	else if (Holder->HeldObject() != this)
	{
		Holder.Reset();
	}
	if (Lever < 0.3)
	{
		bArmed = true;
	}
	Model->SetMotion(LeverPart, Lever * LeverMax());

	ProgressShown = Approach(ProgressShown, bThrown ? FMath::Max(Progress, 0.25) : Progress, 0.35 * Dt);
	Model->SetMotion(WheelPart, FMath::Min(ProgressShown * 330.0, 359.0));
	TickLamp(Dt);
}

void ATWConsole::TickLamp(double Dt)
{
	Clock = FMath::Fmod(Clock + Dt, 1000.0);
	FLinearColor Tint = TWGus_Warn;
	double Bright = 0.35 + 0.15 * FMath::Sin(Clock * 2.0);
	if (bThrown)
	{
		// 復旧中は進み具合で明るくなる
		Tint = TWGus_Teal;
		Bright = 0.6 + 0.6 * ProgressShown;
	}
	else if (bPower)
	{
		Tint = TWGus_Brass;
		Bright = 0.75 + 0.45 * FMath::Sin(Clock * 6.0);
	}
	const bool bNear = PlayerDistance(GetActorLocation()) < 4000.0;
	if (Lamp->GetVisibleFlag() != bNear)
	{
		Lamp->SetVisibility(bNear);                 // Quest では点光源の数がそのまま重さになる
	}
	if (!bNear)
	{
		return;
	}
	Lamp->SetLightColor(Tint, false);
	Lamp->SetIntensity(static_cast<float>(900.0 * Bright));
	if (LampGlow != nullptr)
	{
		LampGlow->SetVectorParameterValue(TEXT("Color"), Tint);
		LampGlow->SetScalarParameterValue(TEXT("Intensity"), static_cast<float>(5.0 * Bright));
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 鐘
// ---------------------------------------------------------------------------------------------------------------------

ATWBell::ATWBell()
{
	ModelId = TEXT("BELL");
}

double ATWBell::TakeShot(FTWDamage& Damage, UPrimitiveComponent* Component)
{
	const int32 BellPart = Model->FindPart(TEXT("Bell"));
	const int32 Part = Model->PartOf(Component);
	if (Component != nullptr && Part != BellPart && Part != Model->FindPart(TEXT("Clapper")))
	{
		return 0.0;                                 // 木の枠に当たっても鳴らない
	}
	const FTransform Frame = GetActorTransform();
	const double Side = Frame.InverseTransformVectorNoScale(Damage.Dir).X;
	Speed = FMath::Clamp(Speed + (Side < 0.0 ? 1.0 : -1.0) * FMath::Clamp(Damage.Amount, 20.0, 120.0), -170.0, 170.0);

	const FVector At = Frame.TransformPosition(Model->Point(TEXT("center"), FVector(0.0, 0.0, 115.0)));
	const bool bFull = Rest <= 0.0;
	if (bFull || Quiet <= 0.0)
	{
		Quiet = 0.25;
		Sound(TEXT("S_Bell"), At, bFull ? 1.0f : 0.35f, bFull ? 14000.0f : 5000.0f);
	}
	if (!bFull)
	{
		return 0.0;
	}
	Rest = TWGus_BellWait;
	if (ATWVfx* const Vfx = Fx(At, 12000.0))
	{
		Vfx->Ring(At, FVector::UpVector, 600.0f, 0.6f, FLinearColor(1.0f, 0.62f, 0.2f, 0.7f));
		Vfx->Ring(At, FVector::UpVector, static_cast<float>(TWGus_BellRadius), 1.1f, FLinearColor(1.0f, 0.62f, 0.2f, 0.35f));
	}
	if (const UTWRegistry* const Registry = UTWRegistry::Get(this))
	{
		for (const TWeakObjectPtr<ATWEnemy>& Entry : Registry->Enemies())
		{
			ATWEnemy* const Enemy = Entry.Get();
			if (Enemy != nullptr && Enemy->IsAlive() && FVector::DistSquared(Enemy->Center(), At) < FMath::Square(TWGus_BellRadius))
			{
				Enemy->Stun(TWGus_BellStun);
			}
		}
	}
	return 0.0;
}

void ATWBell::Tick(float DeltaSeconds)
{
	Super::Tick(DeltaSeconds);
	const double Dt = TWGus_Step(DeltaSeconds);
	Rest = FMath::Max(Rest - Dt, 0.0);
	Quiet = FMath::Max(Quiet - Dt, 0.0);
	if (FMath::Abs(Angle) + FMath::Abs(Speed) + FMath::Abs(Clapper) + FMath::Abs(ClapperSpeed) < 0.05)
	{
		return;
	}
	// 重い鐘と軽い舌、2 つの振り子。舌は鐘の動きに引かれて遅れる(度と秒)
	const double Pull = -11.0 * Angle - 0.55 * Speed;
	Speed += Pull * Dt;
	Angle = FMath::Clamp(Angle + Speed * Dt, -38.0, 38.0);
	ClapperSpeed += (-26.0 * Clapper - 1.1 * ClapperSpeed - 0.6 * Pull) * Dt;
	Clapper += ClapperSpeed * Dt;
	if (FMath::Abs(Clapper) > 14.0)
	{
		Clapper = FMath::Clamp(Clapper, -14.0, 14.0);
		if (FMath::Abs(ClapperSpeed) > 25.0 && Quiet <= 0.0)
		{
			Quiet = 0.6;
			Sound(TEXT("S_Bell"), GetActorLocation() + FVector(0.0, 0.0, 115.0), static_cast<float>(FMath::Clamp(FMath::Abs(ClapperSpeed) / 200.0, 0.08, 0.4)), 7000.0f);
		}
		ClapperSpeed *= -0.35;
	}
	Model->SetMotion(Model->FindPart(TEXT("Bell")), Angle);
	Model->SetMotion(Model->FindPart(TEXT("Clapper")), Clapper);
}

// ---------------------------------------------------------------------------------------------------------------------
// 的
// ---------------------------------------------------------------------------------------------------------------------

ATWTarget::ATWTarget()
{
	Surface = ETWSurface::Metal;
}

void ATWTarget::BeginPlay()
{
	ModelId = bSwing ? FName(TEXT("TARGET_SWING")) : FName(TEXT("TARGET"));
	Super::BeginPlay();
	PlatePart = Model->FindPart(bSwing ? TEXT("Swing") : TEXT("Plate"));
	Base = GetActorLocation();
}

double ATWTarget::TakeShot(FTWDamage& Damage, UPrimitiveComponent* Component)
{
	const int32 Part = Model->PartOf(Component);
	if ((Component != nullptr && Part != PlatePart) || (!bSwing && (DownLeft > 0.0 || Tilt > 45.0)))
	{
		return 0.0;
	}
	const FVector Local = Model->PartWorld(PlatePart).InverseTransformPosition(Damage.Point);
	const FVector Hot = Model->Point(TEXT("bonus")) - Model->Point(TEXT("hinge"));
	Damage.bWeak = Component != nullptr && !bSwing && Model->HasPoint(TEXT("bonus")) && FMath::Square(Local.Y - Hot.Y) + FMath::Square(Local.Z - Hot.Z) < FMath::Square(13.0);
	const double Side = GetActorTransform().InverseTransformVectorNoScale(Damage.Dir).X;
	if (bSwing)
	{
		Speed = FMath::Clamp(Speed + (Side < 0.0 ? 1.0 : -1.0) * FMath::Clamp(Damage.Amount * 2.2, 40.0, 220.0), -260.0, 260.0);
	}
	else
	{
		Speed = 260.0 + FMath::Min(Damage.Amount * 2.0, 200.0);
		DownLeft = 3.0;
	}
	Sound(TEXT("S_Target"), Damage.Point, 1.0f, 5000.0f);
	if (Damage.bWeak)
	{
		Sound(TEXT("S_Enemy_Weak"), Damage.Point, 0.7f, 4000.0f);
		if (ATWVfx* const Vfx = Fx(Damage.Point))
		{
			Vfx->Ring(Damage.Point, Damage.Normal, 45.0f, 0.3f, FLinearColor(1.0f, 0.62f, 0.2f, 0.9f));
		}
	}
	return Damage.Amount;
}

void ATWTarget::Tick(float DeltaSeconds)
{
	Super::Tick(DeltaSeconds);
	const double Dt = TWGus_Step(DeltaSeconds);
	if (bSwing)
	{
		if (FMath::Abs(Tilt) + FMath::Abs(Speed) > 0.05)
		{
			Speed += (-9.5 * Tilt - 0.9 * Speed) * Dt;
			Tilt = FMath::Clamp(Tilt + Speed * Dt, -55.0, 55.0);
			Model->SetMotion(PlatePart, Tilt);
		}
	}
	else if (DownLeft > 0.0)
	{
		// 倒れきったら小さく跳ね返ってから止まる
		if (Tilt < TWGus_TargetDown || Speed < 0.0)
		{
			Speed += 900.0 * Dt * FMath::Sin(FMath::DegreesToRadians(FMath::Max(Tilt, 5.0)));
			Tilt += Speed * Dt;
			if (Tilt >= TWGus_TargetDown)
			{
				Tilt = TWGus_TargetDown;
				Speed = Speed > 90.0 ? -0.25 * Speed : 0.0;
			}
			Model->SetMotion(PlatePart, Tilt);
		}
		DownLeft -= Dt;
		if (DownLeft <= 0.0)
		{
			Speed = 0.0;
			Sound(TEXT("S_Selector"), GetActorLocation(), 0.6f, 2500.0f);
		}
	}
	else if (Tilt > 0.0)
	{
		Tilt = FMath::Max(Tilt - FMath::Min(170.0, Tilt * 6.0 + 25.0) * Dt, 0.0);
		Model->SetMotion(PlatePart, Tilt);
	}

	if (!Travel.IsNearlyZero())
	{
		// 倒れている間は止まる。起きたら続きから動く
		if (bSwing || DownLeft <= 0.0)
		{
			Clock = FMath::Fmod(Clock + Dt, FMath::Max(static_cast<double>(Period), 1.0));
		}
		const double Along = 0.5 - 0.5 * FMath::Cos(2.0 * UE_DOUBLE_PI * Clock / FMath::Max(static_cast<double>(Period), 1.0));
		SetActorLocation(Base + Travel * Along, false, nullptr, ETeleportType::None);
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 弾薬箱
// ---------------------------------------------------------------------------------------------------------------------

ATWAmmoCrate::ATWAmmoCrate()
{
	Surface = ETWSurface::Wood;
	Box = CreateDefaultSubobject<UStaticMeshComponent>(TEXT("Box"));
	Lid = CreateDefaultSubobject<UStaticMeshComponent>(TEXT("Lid"));
	for (UStaticMeshComponent* const Part : { Box.Get(), Lid.Get() })
	{
		Part->SetupAttachment(RootScene);
		Part->SetMobility(EComponentMobility::Movable);
		Part->SetGenerateOverlapEvents(false);
		Part->SetCanEverAffectNavigation(false);
		Part->SetCollisionObjectType(TWChannel::Moving);
		Part->SetCollisionResponseToAllChannels(ECR_Block);
		Part->SetCollisionEnabled(ECollisionEnabled::QueryOnly);
	}
	Lid->SetCollisionEnabled(ECollisionEnabled::NoCollision);     // 開いたふたに引っ掛からない
}

void ATWAmmoCrate::BeginPlay()
{
	Super::BeginPlay();
	UStaticMesh* const BoxShape = TWAssets::Mesh(TEXT("SM_AmmoCrate"));
	Box->SetStaticMesh(BoxShape);
	UStaticMesh* const LidShape = TWAssets::MeshOrNull(TEXT("SM_AmmoCrate_Lid"));
	Lid->SetStaticMesh(LidShape);
	if (BoxShape != nullptr)
	{
		// 蝶番は箱の奥(-X)の上の縁
		const FBox Shape = BoxShape->GetBoundingBox();
		Hinge = FVector(Shape.Min.X, 0.0, Shape.Max.Z);
	}
	// ふたの原点が蝶番にあれば、形は原点の高さ付近に収まっている
	bLidAtHinge = LidShape != nullptr && LidShape->GetBoundingBox().Min.Z < Hinge.Z * 0.5;
	PlaceLid();
}

void ATWAmmoCrate::PlaceLid()
{
	const double Ease = Open * Open * (3.0 - 2.0 * Open);
	const FQuat Turn(FVector::RightVector, FMath::DegreesToRadians(-105.0 * Ease));
	const FVector Origin = bLidAtHinge ? FVector::ZeroVector : Hinge;
	Lid->SetRelativeLocationAndRotation(Hinge - Turn.RotateVector(Origin), Turn, false, nullptr, ETeleportType::None);
}

bool ATWAmmoCrate::Needs(const ATWPawn& Who) const
{
	if (Who.Health() < 99.0)
	{
		return true;
	}
	const UTWRig* const Rig = Who.Rig();
	if (Rig == nullptr)
	{
		return false;
	}
	static const FName Guns[] = { FName(TEXT("P9")), FName(TEXT("C57")), FName(TEXT("S12")), FName(TEXT("R44")) };
	for (const FName& Id : Guns)
	{
		const FTWWeaponDef* const Def = TWFindWeapon(Id);
		if (Def != nullptr && Rig->Reserve(Id) < Def->SpareRounds)
		{
			return true;
		}
	}
	return Rig->ItemIn(ETWSlot::Grenade) == nullptr;
}

void ATWAmmoCrate::Tick(float DeltaSeconds)
{
	Super::Tick(DeltaSeconds);
	const double Dt = TWGus_Step(DeltaSeconds);
	Rest = FMath::Max(Rest - Dt, 0.0);
	Linger = FMath::Max(Linger - Dt, 0.0);

	ATWPawn* const Who = Player();
	const FVector Here = GetActorLocation();
	const bool bNear = Who != nullptr && !Who->IsDead() && FVector::DistSquared(Who->Mover().Feet, Here) < FMath::Square(TWGus_CrateReach);
	const bool bWant = Linger > 0.0 || (bNear && Rest <= 0.0);
	const double Before = Open;
	Open = Approach(Open, bWant ? 1.0 : 0.0, (bWant ? 3.2 : 1.6) * Dt);
	if (Open != Before)
	{
		if (Before <= 0.0)
		{
			Sound(TEXT("S_Grab"), Here, 0.8f, 1800.0f);
		}
		else if (Open <= 0.0)
		{
			Sound(TEXT("S_Holster"), Here, 0.8f, 1800.0f);
		}
		PlaceLid();
	}
	if (!bNear || Rest > 0.0 || Open < 0.9 || !Needs(*Who))
	{
		return;
	}
	// 足りないものがあるときだけ使う。満タンで通りかかっても無駄にならない
	Rest = TWGus_CrateWait;
	Linger = 1.6;
	Who->Heal(TWGus_CrateHeal);
	if (UTWRig* const Rig = Who->Rig())
	{
		Rig->ResetReserves();
	}
	for (int32 Side = 0; Side < 2; ++Side)
	{
		if (UTWHand* const Hand = Who->Hand(Side))
		{
			Hand->Haptic(0.35f, 0.08f, 0.6f);
		}
	}
	Sound(TEXT("S_MagIn"), Here, 0.9f, 2500.0f);
	Sound(TEXT("S_Heal"), Here, 0.7f, 2500.0f);
	if (ATWVfx* const Vfx = Fx(Here))
	{
		Vfx->Glow(Here + Hinge, 80.0f, 0.5f, FLinearColor(0.2f, 1.0f, 0.8f, 0.45f));
	}
}
