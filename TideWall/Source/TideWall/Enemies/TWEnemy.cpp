// 敵の土台。知覚・経路・被弾・死亡を受け持ち、体の動かし方は各種の敵に任せる
#include "Enemies/TWEnemy.h"

#include "Components/AudioComponent.h"
#include "Components/SceneComponent.h"
#include "Components/StaticMeshComponent.h"
#include "Core/TWDirector.h"
#include "Core/TWFocus.h"
#include "Enemies/TWBolts.h"
#include "Enemies/TWEnemyLegs.h"
#include "Engine/World.h"
#include "Materials/MaterialInstanceDynamic.h"
#include "Materials/MaterialInterface.h"
#include "Materials/MaterialParameters.h"
#include "Player/TWPawn.h"
#include "Systems/TWGameMode.h"
#include "Systems/TWModel.h"
#include "Systems/TWRegistry.h"
#include "Systems/TWSfx.h"
#include "Systems/TWVfx.h"
#include "TideWall.h"
#include "World/TWNavData.h"
#include "World/TWZone.h"

namespace
{
	constexpr double TWEnemy_SensePeriod = 0.1;
	constexpr double TWEnemy_WreckTime = 6.0;
	constexpr double TWEnemy_StaggerShare = 0.22;       // 最大体力のこの割合を超える一撃でひるむ
	constexpr double TWEnemy_StaggerTime = 0.55;
	constexpr double TWEnemy_StaggerGuard = 1.6;
	constexpr double TWEnemy_BoltRadius = 9.0;
	constexpr double TWEnemy_StopPace = 0.03;           // 手応えで止めている間の速さ
	constexpr double TWEnemy_HoldTime = 0.1;            // PullTo が途切れてから放れるまで
	constexpr double TWEnemy_FlungDamage = 40.0;
	constexpr double TWEnemy_FlungGravity = 620.0;
	constexpr double TWEnemy_ChunkLife = 1.1;
	constexpr int32 TWEnemy_MaxChunks = 6;
	const FLinearColor TWEnemy_Hot(1.0f, 0.42f, 0.12f, 1.0f);

	const TCHAR* TWEnemy_LoopName(ETWEnemy Kind)
	{
		switch (Kind)
		{
		case ETWEnemy::Drone:
			return TEXT("S_Drone_Loop");
		case ETWEnemy::Crawler:
			return TEXT("S_Crawler_Loop");
		case ETWEnemy::Lockmaster:
			return TEXT("S_Wheel_Loop");
		default:
			return nullptr;
		}
	}
}

ATWEnemy::ATWEnemy()
{
	PrimaryActorTick.bCanEverTick = true;
	PrimaryActorTick.TickGroup = TG_PrePhysics;
	RootScene = CreateDefaultSubobject<USceneComponent>(TEXT("Root"));
	SetRootComponent(RootScene);
	RootScene->SetMobility(EComponentMobility::Movable);
	Model = CreateDefaultSubobject<UTWModel>(TEXT("Model"));
	Model->SetupAttachment(RootScene);
}

void ATWEnemy::BeginPlay()
{
	Super::BeginPlay();
	const FVector At = GetActorLocation();
	Rng = FTWRandom(static_cast<uint32>(GetUniqueID()) * 2654435761u + static_cast<uint32>(FMath::Abs(static_cast<int32>(At.X + At.Y * 7.0))));
	SenseT = Rng.Range(0.0, TWEnemy_SensePeriod);       // 全員が同じフレームに視線を調べないよう散らす
	Yaw = GetActorRotation().Yaw;
	SetActorRotation(FRotator(0.0, Yaw, 0.0));

	Def = TWFindEnemy(EnemyKind);
	if (Def != nullptr)
	{
		MaxHp = FMath::Max(Def->Health, 1.0);
		Brain.Init(Def->Brain, Rng.Next());
		Model->SetRelativeScale3D(FVector(FMath::Clamp(Def->Scale, 0.05, 20.0)));
		Model->Build(&Def->Model, EnemyKind == ETWEnemy::Lockmaster ? ETWModelCollision::Solid : ETWModelCollision::Target);
		MakeLooks();
	}
	else
	{
		UE_LOG(LogTideWall, Warning, TEXT("敵の定義がありません: %d"), static_cast<int32>(EnemyKind));
		FTWBrainConfig Fallback;
		Fallback.Kind = EnemyKind;
		Brain.Init(Fallback, Rng.Next());
	}
	Hp = MaxHp;

	Query.Init(GetWorld());
	Query.Ignore(this);
	if (UTWRegistry* const Book = Registry())
	{
		Book->AddEnemy(this);
		const TCHAR* const LoopName = TWEnemy_LoopName(EnemyKind);
		UTWSfx* const Audio = Book->Sfx();
		if (LoopName != nullptr && Audio != nullptr)
		{
			Loop = Audio->Loop(LoopName, RootScene, 0.0f, EnemyKind == ETWEnemy::Lockmaster ? 9000.0f : 3500.0f);
		}
	}
}

void ATWEnemy::EndPlay(const EEndPlayReason::Type EndPlayReason)
{
	if (IsValid(Loop))
	{
		Loop->Stop();
	}
	if (UTWRegistry* const Book = Registry())
	{
		Book->RemoveEnemy(this);
	}
	Super::EndPlay(EndPlayReason);
}

UTWRegistry* ATWEnemy::Registry() const
{
	return UTWRegistry::Get(this);
}

ATWPawn* ATWEnemy::Player() const
{
	const UTWRegistry* const Book = Registry();
	return Book != nullptr ? Book->Player.Get() : nullptr;
}

void ATWEnemy::Sound(const TCHAR* Name, const FVector& At, float Volume, float Pitch, float Radius) const
{
	const UTWRegistry* const Book = Registry();
	if (UTWSfx* const Audio = Book != nullptr ? Book->Sfx() : nullptr)
	{
		Audio->Play(Name, At, Volume, Pitch * Tempo(), Radius);
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 見た目
// ---------------------------------------------------------------------------------------------------------------------

void ATWEnemy::MakeLooks()
{
	FlashLook.Reset();
	GlowLook.Reset();
	GlowBase.Reset();
	// 同じ材質は 1 つの動的インスタンスを使い回し、描画の切り替えを増やさない
	TMap<UMaterialInterface*, UMaterialInstanceDynamic*> Made;
	for (int32 I = 0; I < Model->NumParts(); ++I)
	{
		UStaticMeshComponent* const Part = Model->PartMesh(I);
		const int32 Slots = Part != nullptr && Part->GetStaticMesh() != nullptr ? Part->GetNumMaterials() : 0;
		for (int32 Slot = 0; Slot < Slots; ++Slot)
		{
			UMaterialInterface* const Source = Part->GetMaterial(Slot);
			if (Source == nullptr)
			{
				continue;
			}
			if (UMaterialInstanceDynamic* const* const Known = Made.Find(Source))
			{
				if (*Known != nullptr)
				{
					Part->SetMaterial(Slot, *Known);
				}
				continue;
			}
			float Value = 0.0f;
			const bool bFlash = Source->GetScalarParameterValue(FHashedMaterialParameterInfo(FName(TEXT("Flash")), EMaterialParameterAssociation::GlobalParameter, INDEX_NONE), Value, false);
			float Bright = 0.0f;
			const bool bGlow = Source->GetScalarParameterValue(FHashedMaterialParameterInfo(FName(TEXT("Intensity")), EMaterialParameterAssociation::GlobalParameter, INDEX_NONE), Bright, false);
			UMaterialInstanceDynamic* Look = nullptr;
			if (bFlash || bGlow)
			{
				Look = UMaterialInstanceDynamic::Create(Source, this, NAME_None);
			}
			Made.Add(Source, Look);
			if (Look == nullptr)
			{
				continue;
			}
			Part->SetMaterial(Slot, Look);
			if (bFlash)
			{
				FlashLook.Add(Look);
			}
			if (bGlow)
			{
				GlowLook.Add(Look);
				GlowBase.Add(Bright);
			}
		}
	}
}

void ATWEnemy::ShowLooks()
{
	if (FMath::Abs(Flash - ShownFlash) > 0.01)
	{
		ShownFlash = Flash;
		for (const TObjectPtr<UMaterialInstanceDynamic>& Look : FlashLook)
		{
			if (IsValid(Look))
			{
				Look->SetScalarParameterValue(FName(TEXT("Flash")), static_cast<float>(Flash));
			}
		}
	}
	// 死ぬと火が落ちる
	// 集中している間は、暗がりの敵もひと目で分かるように明るくする
	const UTWRegistry* const Book = Registry();
	const double Calm = Book != nullptr ? 1.0 - Book->WorldScale() : 0.0;
	const double Level = IsAlive() ? 1.0 + GlowBoost * 2.0 + Flash + 1.6 * Calm : 0.0;
	if (FMath::Abs(Level - ShownGlow) > 0.03)
	{
		ShownGlow = Level;
		for (int32 I = 0; I < GlowLook.Num(); ++I)
		{
			if (IsValid(GlowLook[I]))
			{
				GlowLook[I]->SetScalarParameterValue(FName(TEXT("Intensity")), GlowBase[I] * static_cast<float>(Level));
			}
		}
	}
}

ATWEnemy::FSpot ATWEnemy::SpotOf(const TCHAR* Name) const
{
	for (const FSpot& One : Spots)
	{
		if (One.Name == Name)
		{
			return One;
		}
	}
	FSpot Made;
	Made.Name = Name;
	const FTWModelDef* const Table = Model->Definition();
	if (Table != nullptr)
	{
		Made.bWhole = Table->FindPoint(Name, Made.Whole);
		Made.bLocal = Table->FindPoint(*(FString(Name) + TEXT("_local")), Made.Local);
		Spots.Add(Made);
	}
	return Made;
}

FVector ATWEnemy::PointAt(const TCHAR* Name, const FVector& Fallback) const
{
	const FSpot Spot = SpotOf(Name);
	return Model->GetComponentTransform().TransformPosition(Spot.bWhole ? Spot.Whole : Fallback);
}

FVector ATWEnemy::Center() const
{
	return PointAt(TEXT("center"), FVector(0.0, 0.0, EnemyKind == ETWEnemy::Drone ? 0.0 : 60.0));
}

FVector ATWEnemy::EyeAt() const
{
	return PointAt(TEXT("eye"), FVector(0.0, 0.0, EnemyKind == ETWEnemy::Drone ? 0.0 : 60.0));
}

FVector ATWEnemy::PartPoint(int32 Part, const TCHAR* Name) const
{
	const FSpot Spot = SpotOf(Name);
	const FTWModelDef* const Table = Model->Definition();
	if (Table == nullptr || !Table->Parts.IsValidIndex(Part))
	{
		return Model->GetComponentTransform().TransformPosition(Spot.bWhole ? Spot.Whole : FVector(0.0, 0.0, EnemyKind == ETWEnemy::Drone ? 0.0 : 60.0));
	}
	// 点が無ければ部品の原点。模型空間の点しか無くても、部品と一緒に動かす
	const FVector Local = Spot.bLocal ? Spot.Local : (Spot.bWhole ? Spot.Whole - TWEnemyMath::RestPosition(*Table, Part) : FVector::ZeroVector);
	return Model->PartWorld(Part).TransformPosition(Local);
}

void ATWEnemy::SetPitch(int32 Part, double UpDeg)
{
	if (Def != nullptr && Def->Model.Parts.IsValidIndex(Part))
	{
		// 鼻先を上げるのは -Y 軸まわりの正の回転
		Model->SetMotion(Part, Def->Model.Parts[Part].Axis.Y > 0.0 ? -UpDeg : UpDeg);
	}
}

void ATWEnemy::SetYaw(int32 Part, double RightDeg)
{
	if (Def != nullptr && Def->Model.Parts.IsValidIndex(Part))
	{
		Model->SetMotion(Part, Def->Model.Parts[Part].Axis.Z < 0.0 ? -RightDeg : RightDeg);
	}
}

void ATWEnemy::AimPart(int32 Part, const FVector& Dir, double Rate, double Dt)
{
	if (Def == nullptr || !Def->Model.Parts.IsValidIndex(Part) || Def->Model.Parts[Part].Motion != ETWMotion::Rotate)
	{
		return;
	}
	const FTWPartDef& P = Def->Model.Parts[Part];
	const FQuat Base = P.Parent != INDEX_NONE ? Model->PartWorld(P.Parent).GetRotation() : Model->GetComponentQuat();
	const FVector Local = Base.UnrotateVector(Dir);
	const bool bTurn = FMath::Abs(P.Axis.Z) > FMath::Abs(P.Axis.Y);
	const double Sign = bTurn ? (P.Axis.Z < 0.0 ? -1.0 : 1.0) : (P.Axis.Y > 0.0 ? -1.0 : 1.0);
	const double Want = (bTurn ? TWEnemyMath::YawOf(Local) : TWEnemyMath::PitchOf(Local)) * Sign;
	const double Now = Model->Motion(Part);
	const bool bAround = P.Max - P.Min >= 359.9;
	Model->SetMotion(Part, bAround ? TWEnemyMath::ApproachDeg(Now, Want, Rate * Dt) : TWEnemyMath::Approach(Now, FMath::Clamp(Want, P.Min, P.Max), Rate * Dt));
}

void ATWEnemy::TickCharge(const FVector& At, double Dt, float Size)
{
	GlowBoost = Intent.bCharge ? Intent.Charge01 : TWEnemyMath::Approach(GlowBoost, 0.0, Dt * 4.0);
	SinceCharge += Dt;
	if (!Intent.bCharge)
	{
		return;
	}
	if (SinceCharge > 0.3)
	{
		Sound(TEXT("S_Charge"), At, 0.9f, EnemyKind == ETWEnemy::Lockmaster ? 0.6f : 1.0f, 6000.0f);
	}
	SinceCharge = 0.0;
	ChargeT -= Dt;
	if (ChargeT <= 0.0)
	{
		ChargeT = 0.05;
		UTWRegistry* const Book = Registry();
		if (ATWVfx* const Fx = Book != nullptr ? Book->Vfx() : nullptr)
		{
			const float Grow = static_cast<float>(0.25 + 0.75 * Intent.Charge01);
			Fx->Glow(At, Size * Grow, 0.1f, FLinearColor(TWEnemy_Hot.R, TWEnemy_Hot.G, TWEnemy_Hot.B, 0.7f * Grow));
		}
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 毎フレーム
// ---------------------------------------------------------------------------------------------------------------------

void ATWEnemy::Tick(float DeltaSeconds)
{
	Super::Tick(DeltaSeconds);
	const double Dt = FMath::Clamp(static_cast<double>(DeltaSeconds), 0.0, 0.1);
	if (Dt <= 0.0)
	{
		return;
	}
	const double Real = RealStep();
	StopLeft = FMath::Max(0.0, StopLeft - Real);
	SlowLeft = FMath::Max(0.0, SlowLeft - Real);
	HeldLeft = FMath::Max(0.0, HeldLeft - Real);
	ApplyPace();                                // 効くのは次のフレームから。このフレームの Dt はもう決まっている
	Flash = FMath::Max(0.0, Flash - Dt * 6.0);
	StaggerLock = FMath::Max(0.0, StaggerLock - Dt);
	Query.BeginFrame(Dt);
	if (!IsAlive())
	{
		ShowLooks();
		TickDead(Dt);
		return;
	}
	UpdateSense(Dt);
	if (!IsAlive())
	{
		return;                                 // 水に落ちて壊れた
	}
	Brain.Tick(Dt, Sense, Intent);
	const bool bAlert = Brain.State == ETWBrain::Alert;
	bNewAlert = bAlert && !bWasAlert;
	bWasAlert = bAlert;
	const bool bCarried = IsCarried();
	if (bCarried)
	{
		TickCarried(Dt);
	}
	else
	{
		if (bWasCarried)
		{
			Model->SetRelativeLocationAndRotation(FVector::ZeroVector, FQuat::Identity, false, nullptr, ETeleportType::None);
			ResetPath();
			OnSetDown();
		}
		TickAlive(Dt);
	}
	bWasCarried = bCarried;
	ShowLooks();
}

// ---------------------------------------------------------------------------------------------------------------------
// 時間の速さ・引き寄せ・投げ
// ---------------------------------------------------------------------------------------------------------------------

double ATWEnemy::RealStep() const
{
	const UWorld* const World = GetWorld();
	return World != nullptr ? FMath::Clamp(static_cast<double>(World->GetDeltaSeconds()), 0.0, 0.1) : 0.0;
}

float ATWEnemy::Tempo() const
{
	const UTWRegistry* const Book = Registry();
	return Book != nullptr ? static_cast<float>(FMath::Lerp(0.55, 1.0, Book->WorldScale())) : 1.0f;
}

void ATWEnemy::ApplyPace()
{
	const UTWRegistry* const Book = Registry();
	const double World = Book != nullptr ? Book->WorldScale() : 1.0;
	CustomTimeDilation = static_cast<float>(StopLeft > 0.0 ? TWEnemy_StopPace : World * (SlowLeft > 0.0 ? SlowScale : 1.0));
}

void ATWEnemy::HoldStill(double Seconds)
{
	StopLeft = FMath::Max(StopLeft, FMath::Clamp(Seconds, 0.0, 0.5));
	ApplyPace();
}

void ATWEnemy::Slow(double Scale, double Seconds)
{
	SlowScale = SlowLeft > 0.0 ? FMath::Min(SlowScale, FMath::Clamp(Scale, 0.05, 1.0)) : FMath::Clamp(Scale, 0.05, 1.0);
	SlowLeft = FMath::Max(SlowLeft, FMath::Clamp(Seconds, 0.0, 30.0));
	ApplyPace();
}

void ATWEnemy::PullTo(const FVector& At, double Speed, double Dt)
{
	if (!IsAlive() || !IsLight() || !(Dt > 0.0) || !(Speed > 0.0) || At.ContainsNaN())
	{
		return;
	}
	const FVector Now = Center();
	FVector Left = (At - Now).GetClampedToMaxSize(Speed * Dt);
	FVector Moved = FVector::ZeroVector;
	for (int32 Try = 0; Try < 2 && Left.SizeSquared() > 1e-4; ++Try)
	{
		FTWHit Hit;
		if (!Query.SweepSphere(Now + Moved, Now + Moved + Left, 22.0, Hit))
		{
			Moved += Left;
			break;
		}
		const FVector N = Hit.Normal.GetSafeNormal(1e-4, FVector::UpVector);
		if (Hit.bStartPenetrating)
		{
			Moved += N * (FMath::Min(Hit.Depth, 40.0) + 0.5);
		}
		else
		{
			Moved = Hit.Location + N * 0.5 - Now;
			Left *= 1.0 - Hit.Time;
		}
		Left -= N * FMath::Min(FVector::DotProduct(Left, N), 0.0);  // 角に掛かっても、壁に沿って滑ってくる
	}
	SetActorLocation(GetActorLocation() + Moved, false, nullptr, ETeleportType::None);
	Velocity = (Moved / Dt).GetClampedToMaxSize(1200.0);
	HeldLeft = TWEnemy_HoldTime;
	FlungLeft = 0.0;
	Brain.Stagger(0.35);
}

void ATWEnemy::Fling(const FVector& V, uint32 Style)
{
	if (!IsAlive() || !IsLight() || V.ContainsNaN())
	{
		return;
	}
	HeldLeft = 0.0;
	FlungLeft = 1.3;
	// 投げた相手はフックの技。投げナイフや撃ち方の技名が付かないよう、紛らわしい印は外す
	FlungStyle = (Style & ~static_cast<uint32>(ETWStyle::Slide | ETWStyle::Zip)) | static_cast<uint32>(ETWStyle::Hooked);
	Velocity = V.GetClampedToMaxSize(3000.0);
	Brain.Stagger(0.8);
}

void ATWEnemy::BodyLine(FVector& OutLow, FVector& OutHigh, double& OutRadius) const
{
	const FVector Mid = Center();
	OutLow = Mid;
	OutHigh = Mid;
	OutRadius = 34.0;
	if (!IsLight())
	{
		const FVector Foot = GetActorLocation();
		OutLow = FVector(Mid.X, Mid.Y, Foot.Z + 40.0);
		OutHigh = FVector(Mid.X, Mid.Y, FMath::Max(Foot.Z + 41.0, 2.0 * Mid.Z - Foot.Z - 20.0));
		OutRadius = 38.0;
	}
}

void ATWEnemy::TickCarried(double Dt)
{
	// 暴れて震える。向きの変化だけなので、当たり判定の位置は変わらない
	const double Real = RealStep();
	Shiver += 34.0 * Real;
	Model->SetRelativeRotation(FRotator(7.0 * FMath::Sin(Shiver), 0.0, 9.0 * FMath::Sin(Shiver * 1.37)));
	GlowBoost = TWEnemyMath::Approach(GlowBoost, 0.35 + 0.35 * FMath::Sin(Shiver * 0.6), Dt * 8.0);
	if (IsValid(Loop))
	{
		Loop->SetPitchMultiplier(1.45f * Tempo());
	}
	if (FlungLeft <= 0.0)
	{
		return;
	}
	FlungLeft -= Dt;
	Velocity.Z -= TWEnemy_FlungGravity * Dt;
	const FVector A = Center();
	FVector B = A + Velocity * Dt;
	FTWHit Wall;
	const bool bWall = Query.SweepSphere(A, B, 24.0, Wall);
	B = bWall && !Wall.bStartPenetrating ? Wall.Location : B;

	ATWEnemy* Struck = nullptr;
	const UTWRegistry* const Book = Registry();
	for (int32 I = 0; Book != nullptr && I < Book->Enemies().Num() && Struck == nullptr; ++I)
	{
		ATWEnemy* const Other = Book->Enemies()[I].Get();
		if (Other == nullptr || Other == this || !Other->IsAlive() || Other->EnemyKind == ETWEnemy::Lockmaster)
		{
			continue;
		}
		FVector Low;
		FVector High;
		double Radius = 0.0;
		Other->BodyLine(Low, High, Radius);
		FVector OnPath;
		FVector OnBody;
		FMath::SegmentDistToSegmentSafe(A, B, Low, High, OnPath, OnBody);
		if (FVector::DistSquared(OnPath, OnBody) < FMath::Square(Radius + 42.0))
		{
			Struck = Other;
			B = OnPath;
		}
	}
	SetActorLocation(GetActorLocation() + (B - A), false, nullptr, ETeleportType::None);
	if (!bWall && Struck == nullptr)
	{
		return;
	}
	FlungLeft = 0.0;
	FTWDamage Crash;
	Crash.Amount = TWEnemy_FlungDamage;
	Crash.Impulse = 500.0;
	Crash.WeakMul = 1.0;
	Crash.Point = B;
	Crash.Dir = Velocity.GetSafeNormal(1e-4, FVector::ForwardVector);
	Crash.Normal = -Crash.Dir;
	Crash.Kind = ETWDamageKind::Thrown;
	Crash.Style = FlungStyle;
	Sound(TEXT("S_Imp_Metal"), B, 1.0f, 0.7f, 6000.0f);
	Velocity = Crash.Dir * -160.0 + FVector(0.0, 0.0, 140.0);
	if (Struck != nullptr)
	{
		FTWDamage Same = Crash;
		Struck->TakeShot(Same, nullptr);
		Struck->Stun(0.7);
	}
	TakeShot(Crash, nullptr);
}

void ATWEnemy::CheckDodge(const FVector& Was, const FVector& Now, double Radius) const
{
	ATWPawn* const Target = Player();
	if (Target != nullptr && !Target->IsDead() && TWBoltGrazed(Was, Now, Target->ChestBefore(), Target->HeadBefore(), Target->Chest(), Target->HeadLocation(), Radius))
	{
		Target->Graze(Now);
	}
}

void ATWEnemy::UpdateSense(double Dt)
{
	Sense.Self = Center();
	Sense.SelfVelocity = Velocity;
	Sense.Forward = FRotator(0.0, Yaw, 0.0).Vector();
	Sense.bToken = bHasToken;
	Sense.Health01 = Health01();
	Sense.bPathDone = !Path.IsValidIndex(PathAt);
	Sense.bTargetVisible = false;

	SenseT -= Dt;
	const bool bLook = SenseT <= 0.0;
	if (bLook)
	{
		SenseT = TWEnemy_SensePeriod;
		if (IsLostInWorld())
		{
			// 落ちた敵が残ると波が終わらない。環境による撃破として数える
			FTWDamage Fate;
			Fate.Style = ETWStyle::Blast;
			Fate.Point = Center();
			Fate.Kind = ETWDamageKind::Blast;
			Fate.bKilled = true;
			Hp = 0.0;
			OnKilled(Fate);
			return;
		}
	}
	const ATWPawn* const Target = Player();
	if (Target == nullptr || Target->IsDead())
	{
		bSeen = false;
		return;
	}
	Sense.Target = Target->Chest();
	Sense.TargetVelocity = Target->Mover().Velocity;
	Sense.bTargetAirborne = Target->Mover().IsAirborne();
	if (bLook)
	{
		const FVector Eye = EyeAt();
		const FVector To = Sense.Target - Eye;
		const double Dist = To.Size();
		bSeen = Dist < Brain.Cfg.Sight * 1.3;
		if (bSeen && EnemyKind != ETWEnemy::Lockmaster && (Brain.State == ETWBrain::Dormant || Brain.State == ETWBrain::Patrol))
		{
			// 気付いていない間は背中に目が無い
			bSeen = Dist < 700.0 || FVector::DotProduct(To, Sense.Forward) > -0.15 * Dist;
		}
		if (bSeen)
		{
			FTWHit Hit;
			bSeen = !Query.LineTrace(Eye, Sense.Target, Hit) || !Query.LineTrace(Eye, Target->HeadLocation(), Hit);
		}
	}
	Sense.bTargetVisible = bSeen;
}

bool ATWEnemy::IsLostInWorld() const
{
	const FVector At = GetActorLocation();
	if (At.ContainsNaN() || At.Z < -4000.0)
	{
		return true;
	}
	if (EnemyKind == ETWEnemy::Lockmaster || EnemyKind == ETWEnemy::Drone)
	{
		return false;                           // 水門番は運河に立つ。飛行型は水面で跳ね返る
	}
	if (const UTWRegistry* const Book = Registry())
	{
		for (const TWeakObjectPtr<ATWZone>& One : Book->Zones())
		{
			const ATWZone* const Zone = One.Get();
			if (Zone != nullptr && (Zone->ZoneKind == ETWZoneKind::Water || Zone->ZoneKind == ETWZoneKind::OutOfWorld) && Zone->Contains(At + FVector(0.0, 0.0, 30.0)))
			{
				return true;
			}
		}
	}
	return false;
}

FVector ATWEnemy::Separation(double Radius, double Strength) const
{
	FVector Out = FVector::ZeroVector;
	const UTWRegistry* const Book = Registry();
	if (Book == nullptr)
	{
		return Out;
	}
	const FVector Me = Center();
	for (const TWeakObjectPtr<ATWEnemy>& One : Book->Enemies())
	{
		const ATWEnemy* const Other = One.Get();
		if (Other == nullptr || Other == this || !Other->IsAlive() || Other->EnemyKind == ETWEnemy::Lockmaster)
		{
			continue;
		}
		const FVector Away = Me - Other->Center();
		const double Dist = Away.Size();
		if (Dist < Radius)
		{
			// 完全に重なったら番号で左右に分ける
			const FVector Dir = Dist > 1.0 ? Away / Dist : FVector(GetUniqueID() > Other->GetUniqueID() ? 1.0 : -1.0, 0.0, 0.0);
			Out += Dir * (Strength * (1.0 - Dist / Radius));
		}
	}
	return Out;
}

// ---------------------------------------------------------------------------------------------------------------------
// 経路
// ---------------------------------------------------------------------------------------------------------------------

void ATWEnemy::ResetPath()
{
	Path.Reset();
	PathAt = 0;
	RepathT = 0.0;
}

bool ATWEnemy::FindFloor(const FVector& P, double Above, double Below, FTWHit& Out) const
{
	return Query.LineTrace(P + FVector(0.0, 0.0, Above), P - FVector(0.0, 0.0, Below), Out) && !Out.bStartPenetrating && Out.Normal.Z > 0.3;
}

void ATWEnemy::UpdatePath(double Dt, uint32 Kinds, uint32 Links)
{
	RepathT -= Dt;
	SincePath += Dt;
	if (!Intent.bMove)
	{
		ResetPath();
		return;
	}
	const FVector At = GetActorLocation();
	while (Path.IsValidIndex(PathAt))
	{
		const FVector& To = Path[PathAt].Pos;
		const bool bThere = EnemyKind == ETWEnemy::Drone ? FVector::Dist(At, To) < Reach : FVector::DistXY(At, To) < Reach && FMath::Abs(At.Z - To.Z) < 150.0;
		if (!bThere)
		{
			break;
		}
		++PathAt;
	}
	bPathDue = bPathDue || Intent.bRepath || RepathT <= 0.0;
	if (bPathDue && SincePath >= 0.25)
	{
		bPathDue = false;
		SincePath = 0.0;
		RepathT = 3.0;
		BuildPath(Intent.MoveTo, Kinds, Links);
	}
}

void ATWEnemy::BuildPath(const FVector& Goal, uint32 Kinds, uint32 Links)
{
	Path.Reset();
	PathAt = 0;
	const FVector At = GetActorLocation();
	FTWPathPoint End;
	End.Pos = Goal;
	FTWHit Hit;
	const bool bAir = EnemyKind == ETWEnemy::Drone;
	if (bAir)
	{
		if (!Query.LineTrace(At, Goal, Hit))
		{
			Path.Add(End);
			return;
		}
	}
	else
	{
		// 行き先は相手の胸や宙のことがある。その下の床へ直す
		if (FindFloor(Goal, 20.0, 450.0, Hit))
		{
			End.Pos = Hit.Point;
		}
		const FVector Knee(0.0, 0.0, 55.0);
		if (FVector::Dist(At, End.Pos) < 600.0 && FMath::Abs(At.Z - End.Pos.Z) < 60.0 && !Query.LineTrace(At + Knee, End.Pos + Knee, Hit)
			&& FindFloor((At + End.Pos) * 0.5, 60.0, 90.0, Hit))
		{
			Path.Add(End);
			return;
		}
	}

	const UTWRegistry* const Book = Registry();
	const ATWNavData* const Nav = Book != nullptr ? Book->Nav.Get() : nullptr;
	if (Nav != nullptr && Nav->Graph().Nodes.Num() > 0)
	{
		const FTWNavGraph& Graph = Nav->Graph();
		const int32 From = Graph.Nearest(At, Kinds, 3000.0);
		const int32 To = Graph.Nearest(End.Pos, Kinds, 5000.0);
		if (From != INDEX_NONE && To != INDEX_NONE && Graph.FindPath(From, To, Kinds, Links, Path, 1500) && Path.Num() > 0)
		{
			if (Path.Num() > 1 && Path[1].Via == ETWNavLink::Walk)
			{
				// もう最初の区間に入っているなら、始点まで戻らない
				const FVector Leg = Path[1].Pos - Path[0].Pos;
				const double Along = FVector::DotProduct(At - Path[0].Pos, Leg) / FMath::Max(Leg.SizeSquared(), 1.0);
				const FVector Near = Path[0].Pos + Leg * FMath::Clamp(Along, 0.0, 1.0);
				PathAt = Along > 0.0 && FVector::Dist(Near, At) < 160.0 ? 1 : 0;
			}
			const FVector Last = Path.Last().Pos;
			if (bAir)
			{
				if (!Query.LineTrace(Last, Goal, Hit))
				{
					Path.Add(End);
				}
			}
			else if (FVector::DistXY(Last, End.Pos) < 700.0 && FMath::Abs(Last.Z - End.Pos.Z) < 60.0 && FindFloor((Last + End.Pos) * 0.5, 60.0, 90.0, Hit)
				&& !Query.LineTrace(Last + FVector(0.0, 0.0, 55.0), End.Pos + FVector(0.0, 0.0, 55.0), Hit))
			{
				Path.Add(End);
			}
			return;
		}
	}
	Path.Reset();
	Path.Add(End);                              // 経路が無ければ真っ直ぐ。崖と壁は各種の敵が避ける
}

FVector ATWEnemy::Steer(ETWNavLink& OutVia) const
{
	if (Path.IsValidIndex(PathAt))
	{
		OutVia = Path[PathAt].Via;
		return Path[PathAt].Pos;
	}
	OutVia = ETWNavLink::Walk;
	return Intent.bMove ? Intent.MoveTo : GetActorLocation();
}

// ---------------------------------------------------------------------------------------------------------------------
// 攻撃
// ---------------------------------------------------------------------------------------------------------------------

double ATWEnemy::DamageScale() const
{
	// 波の数や攻撃許可と同じく、任務の始めに決まった難易度を使う。設定の途中変更で弾だけ変わらない
	const UTWRegistry* const Book = Registry();
	const ATWGameMode* const Mode = Book != nullptr ? Book->GameMode() : nullptr;
	const int32 Level = Mode != nullptr ? Mode->Director().Level() : 1;
	return Level <= 0 ? 0.6 : (Level == 1 ? 1.0 : 1.4);
}

FVector ATWEnemy::AimFrom(const FVector& From) const
{
	const double Dist = FMath::Max(FVector::Dist(Sense.Self, Sense.Target), 200.0);
	return (Sense.Self + Intent.FireDir * Dist - From).GetSafeNormal(1e-4, Intent.FireDir);
}

void ATWEnemy::FireBolt(const FVector& From, const FVector& Dir, double Speed, double Damage)
{
	if (ATWBolts* const Bolts = ATWBolts::Get(this))
	{
		const bool bBig = EnemyKind == ETWEnemy::Lockmaster;
		Bolts->Launch(From, Dir.GetSafeNormal(1e-4, Sense.Forward) * Speed, Damage * DamageScale(), bBig ? TWEnemy_BoltRadius * 2.2 : TWEnemy_BoltRadius, this);
		Sound(TEXT("S_Bolt_Fire"), From, 1.0f, bBig ? 0.7f : 1.0f, bBig ? 14000.0f : 8000.0f);
		UTWRegistry* const Book = Registry();
		if (ATWVfx* const Fx = Book != nullptr ? Book->Vfx() : nullptr)
		{
			Fx->Glow(From, bBig ? 170.0f : 60.0f, 0.08f, TWEnemy_Hot);
		}
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 被弾
// ---------------------------------------------------------------------------------------------------------------------

void ATWEnemy::Stun(double Seconds)
{
	if (IsAlive())
	{
		Brain.Stagger(Seconds);
		StaggerLock = FMath::Max(StaggerLock, TWEnemy_StaggerGuard);
	}
}

bool ATWEnemy::IsWeakHit(const FTWDamage& Damage, UPrimitiveComponent* Component) const
{
	if (Def == nullptr || Damage.Kind == ETWDamageKind::Blast)
	{
		return false;
	}
	const int32 Part = Model->PartOf(Component);
	for (const FTWWeakDef& Weak : Def->Model.Weak)
	{
		if (Weak.Part != Part)
		{
			continue;                           // 蓋や盾で止まった
		}
		const FVector At = Model->PartWorld(Weak.Part).TransformPosition(Weak.Center);
		const double Size = Weak.Radius * Def->Scale;
		// 当たり判定の殻は見た目より少し大きいことがある。弾の進む先まで含めて測る
		const FVector Near = FMath::ClosestPointOnSegment(At, Damage.Point - Damage.Dir * 4.0, Damage.Point + Damage.Dir * Size);
		if (FVector::DistSquared(Near, At) <= FMath::Square(Size + 2.0))
		{
			return true;
		}
	}
	return false;
}

double ATWEnemy::TakeShot(FTWDamage& Damage, UPrimitiveComponent* Component)
{
	if (!IsAlive() || !(Damage.Amount > 0.0))
	{
		return 0.0;
	}
	Damage.bWeak = IsWeakHit(Damage, Component);
	const double Raw = Damage.Amount * (Damage.bWeak ? FMath::Max(Damage.WeakMul, 1.0) : 1.0);
	const double Dealt = FMath::Min(Raw, Hp);
	Hp -= Raw;
	Flash = 1.0;
	Velocity += Damage.Dir.GetSafeNormal() * (FMath::Min(Damage.Impulse, 900.0) * Push);
	if (Damage.bWeak)
	{
		Sound(TEXT("S_Enemy_Weak"), Damage.Point, 1.0f, 1.0f, 6000.0f);
	}
	if (Hp <= 0.0)
	{
		Hp = 0.0;
		Damage.bKilled = true;
		OnKilled(Damage);
		return Dealt;
	}
	if (const ATWPawn* const Target = Player())
	{
		Brain.Hear(Target->Chest());            // 撃たれた方向で居場所が知れる
	}
	if (Raw > MaxHp * TWEnemy_StaggerShare && StaggerLock <= 0.0)
	{
		Stun(TWEnemy_StaggerTime);
	}
	return Dealt;
}

void ATWEnemy::DescribeSurface(const UPrimitiveComponent* Component, const FVector& Normal, ETWSurface& OutSurface, uint8& OutFlags) const
{
	OutSurface = ETWSurface::Metal;
	OutFlags = ETWSurfaceFlags::Enemy | ETWSurfaceFlags::NoWallRun;
}

void ATWEnemy::OnKilled(const FTWDamage& Damage)
{
	Brain.Kill();
	Intent = FTWIntent();
	bHasToken = false;
	DeadTime = 0.0;
	ResetPath();
	if (IsValid(Loop))
	{
		Loop->Stop();
	}
	const FVector At = Center();
	HeldLeft = 0.0;
	FlungLeft = 0.0;
	if (EnemyKind != ETWEnemy::Lockmaster)
	{
		// 残骸に弾が吸われないようにする
		for (int32 I = 0; I < Model->NumParts(); ++I)
		{
			if (UStaticMeshComponent* const Part = Model->PartMesh(I))
			{
				Part->SetCollisionEnabled(ECollisionEnabled::NoCollision);
			}
		}
		Sound(TEXT("S_Enemy_Death"), At, 1.0f, 1.0f, 9000.0f);
	}
	if (UTWRegistry* const Book = Registry())
	{
		if (ATWVfx* const Fx = Book->Vfx())
		{
			Fx->Explosion(At, EnemyKind == ETWEnemy::Lockmaster ? 500.0f : 120.0f);
			if (EnemyKind != ETWEnemy::Lockmaster)
			{
				// 段位が高いほど派手に散る
				const ATWGameMode* const Mode = Book->GameMode();
				const int32 Rank = Mode != nullptr ? Mode->Director().Rank() : 0;
				const FLinearColor Rim = Rank >= 3 ? FLinearColor(0.12f, 0.95f, 0.85f, 0.9f) : FLinearColor(1.0f, 0.62f, 0.28f, 0.8f);
				Fx->KillBurst(At, Damage.Dir, EnemyKind == ETWEnemy::Sentinel ? 150.0f : 105.0f, 1.0f + 0.14f * static_cast<float>(Rank), Rim);
			}
		}
		if (EnemyKind != ETWEnemy::Lockmaster)
		{
			Scatter(Damage);
		}
		if (Damage.Kind == ETWDamageKind::Blade && EnemyKind != ETWEnemy::Lockmaster)
		{
			// 斬り伏せた一瞬だけ、相手を止めて手応えを伝える
			Book->HitStop(this, 0.07);
			if (ATWPawn* const Target = Player())
			{
				Target->Thump(1.0f);
			}
		}
		if (ATWGameMode* const Mode = Book->GameMode())
		{
			FTWDamage Told = Damage;
			Told.Style |= Damage.bWeak ? static_cast<uint32>(ETWStyle::Weak) : 0u;
			Told.Style |= Damage.Kind == ETWDamageKind::Kick ? static_cast<uint32>(ETWStyle::Kick) : 0u;
			Mode->NotifyKill(this, Told, At);
		}
	}
}

bool ATWEnemy::IsLoose(int32 Part) const
{
	for (const FChunk& One : Chunks)
	{
		if (One.Part == Part)
		{
			return true;
		}
	}
	return false;
}

void ATWEnemy::Scatter(const FTWDamage& Damage)
{
	Chunks.Reset();
	ChunkAge = 0.0;
	if (Def == nullptr)
	{
		return;
	}
	// 子を持たない末端の部品だけを外す。今ある部品を動かすので、描画の回数は増えない
	const TArray<FTWPartDef>& Parts = Def->Model.Parts;
	const FVector Way = Damage.Dir.GetSafeNormal(1e-4, FVector::UpVector);
	const FVector Mid = Center();
	const int32 First = Parts.Num() > 0 ? Rng.Index(Parts.Num()) : 0;
	for (int32 N = 0; N < Parts.Num() && Chunks.Num() < TWEnemy_MaxChunks; ++N)
	{
		const int32 I = (First + N) % Parts.Num();
		bool bLeaf = Parts[I].Parent != INDEX_NONE;
		for (int32 J = 0; J < Parts.Num() && bLeaf; ++J)
		{
			bLeaf = Parts[J].Parent != I;
		}
		const UStaticMeshComponent* const Mesh = Model->PartMesh(I);
		if (!bLeaf || Mesh == nullptr || !Mesh->GetVisibleFlag())
		{
			continue;
		}
		FChunk& One = Chunks.AddDefaulted_GetRef();
		One.Part = I;
		One.At = Model->PartWorld(I);
		const FVector Out = (Mesh->Bounds.Origin - Mid).GetSafeNormal(1e-4, FVector::UpVector);
		One.V = Velocity * 0.4 + Way * Rng.Range(420.0, 900.0) + Out * Rng.Range(160.0, 380.0) + FVector(0.0, 0.0, Rng.Range(80.0, 300.0));
		One.Spin = FVector(Rng.Range(-14.0, 14.0), Rng.Range(-14.0, 14.0), Rng.Range(-14.0, 14.0));
	}
}

void ATWEnemy::TickChunks(double Dt)
{
	if (Chunks.Num() == 0)
	{
		return;
	}
	ChunkAge += Dt;
	const bool bOver = ChunkAge > TWEnemy_ChunkLife;
	for (FChunk& One : Chunks)
	{
		if (bOver)
		{
			Model->SetPartVisible(One.Part, false);
			continue;
		}
		One.V.Z -= 980.0 * Dt;
		const double Turn = One.Spin.Size();
		One.At.SetLocation(One.At.GetLocation() + One.V * Dt);
		One.At.SetRotation((FQuat(One.Spin.GetSafeNormal(1e-4, FVector::UpVector), Turn * Dt) * One.At.GetRotation()).GetNormalized());
		Model->SetPartWorld(One.Part, One.At);
	}
	if (bOver)
	{
		Chunks.Reset();
	}
}

void ATWEnemy::TickDead(double Dt)
{
	TickChunks(Dt);
	DeadTime += Dt;
	if (DeadTime > TWEnemy_WreckTime || GetActorLocation().Z < -6000.0)
	{
		Destroy();
	}
}
