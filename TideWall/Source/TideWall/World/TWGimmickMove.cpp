// 乗り物になる仕掛け: 昇降機、水車、水門、起重機、索道
#include "World/TWGimmick.h"

#include "CollisionQueryParams.h"
#include "Components/AudioComponent.h"
#include "Components/InstancedStaticMeshComponent.h"
#include "Components/SceneComponent.h"
#include "Components/StaticMeshComponent.h"
#include "Engine/EngineTypes.h"
#include "Engine/HitResult.h"
#include "Engine/World.h"
#include "Player/TWHand.h"
#include "Player/TWPawn.h"
#include "Systems/TWAssets.h"
#include "Systems/TWModel.h"
#include "Systems/TWRegistry.h"
#include "Systems/TWSfx.h"
#include "Systems/TWVfx.h"
#include "TideWall.h"

namespace
{
	/** 柱 1 本の長さ */
	constexpr double TWGmv_Mast = 500.0;
	/** 昇降機の床から上梁の上までに要る余裕 */
	constexpr double TWGmv_CarTop = 320.0;
	constexpr double TWGmv_LiftAccel = 260.0;
	constexpr double TWGmv_LiftBrake = 200.0;
	constexpr double TWGmv_LiftJerk = 420.0;
	/** 乗ってから動き出すまで */
	constexpr double TWGmv_Board = 1.0;
	/** 索から足元まで。FTWMover の TWMvZipDrop と同じ */
	constexpr double TWGmv_ZipDrop = 195.0;
	constexpr double TWGmv_ZipReach = 30.0;
	/** 終端の手前では掴ませない。掴んだ瞬間に終わってしまう */
	constexpr double TWGmv_ZipTail = 250.0;

	double TWGmv_Step(float DeltaSeconds)
	{
		return FMath::Clamp(static_cast<double>(DeltaSeconds), 0.0, 0.1);
	}

	void TWGmv_Volume(UAudioComponent* Loop, double Volume, double Pitch)
	{
		if (!IsValid(Loop))
		{
			return;
		}
		if (Volume <= 0.0)
		{
			// 続きの音は聞こえなくても同時発音数を 1 つ使う。黙っている仕掛けの分は返しておく
			if (Loop->IsPlaying())
			{
				Loop->Stop();
			}
			return;
		}
		Loop->SetVolumeMultiplier(static_cast<float>(FMath::Min(Volume, 2.0)));
		Loop->SetPitchMultiplier(static_cast<float>(FMath::Clamp(Pitch, 0.3, 2.5)));
		if (!Loop->IsPlaying())
		{
			const UTWRegistry* const Registry = UTWRegistry::Get(Loop);
			if (const UTWSfx* const Sfx = Registry != nullptr ? Registry->Sfx() : nullptr)
			{
				Sfx->Replay(*Loop);
			}
		}
	}

	/** 長さ 1 m のメッシュを A から B へ張る(親の座標) */
	void TWGmv_Stretch(UStaticMeshComponent* Rope, const FVector& A, const FVector& B, double Width)
	{
		const FVector D = B - A;
		const double L = D.Size();
		if (Rope != nullptr && L > 1.0)
		{
			Rope->SetRelativeTransform(FTransform(FQuat::FindBetweenNormals(FVector::ForwardVector, D / L), A, FVector(L / 100.0, Width, Width)));
		}
	}

	void TWGmv_Buzz(const ATWPawn& Who, float Amplitude, float Seconds)
	{
		for (int32 Side = 0; Side < 2; ++Side)
		{
			if (UTWHand* const Hand = Who.Hand(Side))
			{
				Hand->Haptic(Amplitude, Seconds, 0.3f);
			}
		}
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 昇降機
// ---------------------------------------------------------------------------------------------------------------------

ATWLift::ATWLift()
{
	ModelId = TEXT("LIFT");
}

void ATWLift::BeginPlay()
{
	Super::BeginPlay();
	CarPart = Model->FindPart(TEXT("Car"));
	CounterPart = Model->FindPart(TEXT("Counter"));
	const FTWModelDef* const Def = Model->Definition();
	double Reach = 9200.0;
	if (Def != nullptr && Def->Parts.IsValidIndex(CarPart))
	{
		Rest = Def->Parts[CarPart].Attach.Z;
		Reach = Def->Parts[CarPart].Max;
	}

	Floors.Reset();
	for (const float Stop : Stops)
	{
		Floors.Add(FMath::Clamp(static_cast<double>(Stop), Rest, Rest + Reach));
	}
	if (Floors.Num() == 0)
	{
		UE_LOG(LogTideWall, Warning, TEXT("%s: no stops, the lift stays at the bottom"), *GetName());
		Floors.Add(Rest);
	}
	Floors.Sort();
	Target = 0;
	Height = Floors[0];

	// 柱は停止階の高さに合わせて継ぎ足す。1 本 1 部品にすると描画が重いので、まとめて置く
	const int32 Count = FMath::Clamp(FMath::CeilToInt32((Floors.Last() + TWGmv_CarTop) / TWGmv_Mast), 1, 40);
	// 定義表の滑車とおもりは柱 20 本の塔の高さで書かれている。実際に立てた高さへ合わせる
	const int32 HeadPart = Model->FindPart(TEXT("Head"));
	const bool bHead = Def != nullptr && Def->Parts.IsValidIndex(HeadPart);
	Tower = bHead ? Count * TWGmv_Mast - Def->Parts[HeadPart].Attach.Z : 0.0;
	if (Def != nullptr && Def->Parts.IsValidIndex(CounterPart))
	{
		// 最上階で、おもりが定義表どおりの一番低い所(地面のすぐ上)に来る
		const FTWPartDef& Counter = Def->Parts[CounterPart];
		CounterHigh = Counter.Attach.Z - Counter.Max + (Floors.Last() - Rest);
	}
	TArray<FTransform> Rows;
	for (int32 I = 0; I < Count; ++I)
	{
		Rows.Add(FTransform(FVector(0.0, 0.0, I * TWGmv_Mast)));
	}
	Masts = AddRow(TEXT("SM_Lift_Mast_5m"), Rows);
	if (Masts != nullptr)
	{
		Model->SetPartVisible(Model->FindPart(TEXT("Mast")), false);
	}
	// 壁つなぎ。乗り降りする階の高さと、腕の先に壁が無い所(壁が遠い、配置データが別に留めている)には置かない
	const UWorld* const W = GetWorld();
	const FTransform Frame = GetActorTransform();
	const FCollisionQueryParams Params(SCENE_QUERY_STAT(TWLiftTie), false, this);
	const auto HoldsWall = [&](double Z)
	{
		FHitResult Hit;
		return W != nullptr
			&& W->LineTraceSingleByObjectType(Hit, Frame.TransformPosition(FVector(-60.0, 186.0, Z - 5.0)), Frame.TransformPosition(FVector(-400.0, 186.0, Z - 5.0)), FCollisionObjectQueryParams(TWChannel::Static), Params)
			&& !Hit.bStartPenetrating && Frame.InverseTransformPosition(Hit.ImpactPoint).X < -300.0;
	};
	Rows.Reset();
	for (int32 I = 2; I < Count; I += 2)
	{
		const double Z = I * TWGmv_Mast;
		const bool bClear = !Floors.ContainsByPredicate([Z](double Floor) { return Z > Floor - 150.0 && Z < Floor + 330.0; });
		if (bClear && HoldsWall(Z))
		{
			Rows.Add(FTransform(FVector(0.0, 0.0, Z)));
		}
	}
	AddRow(TEXT("SM_Lift_Tie"), Rows);

	if (bHead)
	{
		Model->SetPartRelative(HeadPart, FTransform(Def->Parts[HeadPart].Attach + FVector(0.0, 0.0, Tower)));
		AddHook(Model->PartMesh(HeadPart), FVector(0.0, 0.0, 50.0));
	}
	Ropes.Reset();
	if (Model->HasPoint(TEXT("sheave")))
	{
		for (int32 I = 0; I < 2; ++I)
		{
			Ropes.Add(AddMesh(TEXT("SM_Cable"), RootScene, FTransform::Identity, false));
		}
	}
	UStaticMeshComponent* const Car = Model->PartMesh(CarPart);
	AddHook(Car, FVector(0.0, 0.0, 252.0));
	Loop = StartLoop(TEXT("S_Lift_Loop"), Car, 4500.0f);
	Place();
}

void ATWLift::Place()
{
	const double V = FMath::Max(Height - Rest, 0.0);
	Model->SetMotion(CarPart, V);
	const FTWModelDef* const Def = Model->Definition();
	if (Def != nullptr && Def->Parts.IsValidIndex(CounterPart))
	{
		const FVector& Attach = Def->Parts[CounterPart].Attach;
		Model->SetPartRelative(CounterPart, FTransform(FVector(Attach.X, Attach.Y, CounterHigh - V)));
	}
	if (Ropes.Num() == 2)
	{
		const double Top = Model->Point(TEXT("sheave")).Z + Tower;
		const FVector A = Model->Point(TEXT("cable_car")) + FVector(0.0, 0.0, V);
		const double Eye = Def != nullptr && Def->Parts.IsValidIndex(CounterPart) ? CounterHigh - Def->Parts[CounterPart].Attach.Z : 0.0;
		const FVector B = Model->Point(TEXT("cable_counter")) + FVector(0.0, 0.0, Eye - V);
		TWGmv_Stretch(Ropes[0], A, FVector(A.X, A.Y, Top), 2.0);
		TWGmv_Stretch(Ropes[1], B, FVector(B.X, B.Y, Top), 2.0);
	}
}

bool ATWLift::IsRiding(const ATWPawn& Who) const
{
	const FVector L = GetActorTransform().InverseTransformPosition(Who.Mover().Feet);
	return FMath::Abs(L.X) < 165.0 && FMath::Abs(L.Y) < 175.0 && L.Z > Height - 20.0 && L.Z < Height + 240.0;
}

int32 ATWLift::CalledFrom(const ATWPawn& Who) const
{
	if (!Who.Mover().IsGrounded())
	{
		return INDEX_NONE;
	}
	const FVector L = GetActorTransform().InverseTransformPosition(Who.Mover().Feet);
	int32 Best = INDEX_NONE;
	double Gap = 170.0;
	if (FMath::Square(L.X) + FMath::Square(L.Y) < FMath::Square(750.0))
	{
		for (int32 I = 0; I < Floors.Num(); ++I)
		{
			if (FMath::Abs(L.Z - Floors[I]) < Gap)
			{
				Gap = FMath::Abs(L.Z - Floors[I]);
				Best = I;
			}
		}
	}
	return Best;
}

void ATWLift::Tick(float DeltaSeconds)
{
	Super::Tick(DeltaSeconds);
	const double Dt = TWGmv_Step(DeltaSeconds);
	if (Dt <= 0.0 || !Floors.IsValidIndex(Target))
	{
		return;
	}
	const ATWPawn* const Who = Player();
	const bool bRider = Who != nullptr && IsRiding(*Who);
	const double TopSpeed = FMath::Clamp(static_cast<double>(Speed), 50.0, 900.0);

	if (!bRunning)
	{
		if (bRider)
		{
			WaitLeft -= Dt;
			if (WaitLeft <= 0.0 && Floors.Num() > 1)
			{
				if (!Floors.IsValidIndex(Target + Step))
				{
					Step = -Step;
				}
				Target += Step;
				bRunning = true;
			}
		}
		else
		{
			WaitLeft = TWGmv_Board;
			const int32 Call = Who != nullptr ? CalledFrom(*Who) : INDEX_NONE;
			if (Call != INDEX_NONE && Call != Target)
			{
				// 上へ呼ばれたら次は下り、下へ呼ばれたら次は上り
				Step = Call > Target ? -1 : 1;
				Target = Call;
				bRunning = true;
			}
		}
		if (bRunning)
		{
			Thrust = 0.0;
			Velocity = 0.0;
			Sound(TEXT("S_Lever"), Model->PartWorld(CarPart).GetLocation(), 0.5f, 2500.0f);
			if (bRider)
			{
				TWGmv_Buzz(*Who, 0.2f, 0.12f);
			}
		}
	}

	if (bRunning)
	{
		const double Remain = Floors[Target] - Height;
		const double Dist = FMath::Abs(Remain);
		const double Dir = Remain < 0.0 ? -1.0 : 1.0;
		// 止まり際は残りの距離で速さを決める。最後は指数的に寄せ、階段状の揺れを出さない
		const double Want = FMath::Min3(TopSpeed, FMath::Sqrt(2.0 * TWGmv_LiftBrake * Dist), Dist * 3.0 + 4.0);
		const double Along = Velocity * Dir;
		if (Along < 0.0)
		{
			Velocity = Approach(Velocity, 0.0, TWGmv_LiftAccel * Dt);
			Thrust = 0.0;
		}
		else if (Along < Want)
		{
			Thrust = FMath::Min(Thrust + TWGmv_LiftJerk * Dt, TWGmv_LiftAccel);
			Velocity = Dir * FMath::Min(Along + Thrust * Dt, Want);
		}
		else
		{
			Velocity = Dir * Want;
			Thrust = 0.0;
		}
		double Move = Velocity * Dt;
		const bool bArrive = Velocity * Dir >= 0.0 && (FMath::Abs(Move) >= Dist || Dist < 0.05);
		if (bArrive)
		{
			Move = Remain;
		}
		const FVector Up = GetActorTransform().GetUnitAxis(EAxis::Z);
		if (WouldCrush(Model->PartMesh(CarPart), Up * Move) || WouldCrush(Model->PartMesh(CounterPart), Up * -Move))
		{
			// 人を挟んだら、どくまで待つ
			Velocity = 0.0;
			Thrust = 0.0;
		}
		else
		{
			Height += Move;
			Place();
			if (bArrive)
			{
				Height = Floors[Target];
				Velocity = 0.0;
				bRunning = false;
				WaitLeft = bRider ? FMath::Max(static_cast<double>(Wait), 0.5) : TWGmv_Board;
				Sound(TEXT("S_Lift_Stop"), Model->PartWorld(CarPart).GetLocation(), 0.8f, 4000.0f);
				if (bRider)
				{
					TWGmv_Buzz(*Who, 0.25f, 0.1f);
				}
			}
		}
	}
	const double Fast = FMath::Abs(Velocity) / TopSpeed;
	TWGmv_Volume(Loop, bRunning ? 0.25 + 0.55 * Fast : 0.0, 0.8 + 0.25 * Fast);
}

void ATWLift::Signal(FName What, double Value)
{
	static const FName Reset(TEXT("Reset"));
	static const FName Call(TEXT("Call"));
	if (What == Reset || What == Call)
	{
		const int32 To = What == Call ? FMath::Clamp(FMath::RoundToInt32(Value), 0, FMath::Max(Floors.Num() - 1, 0)) : 0;
		if (Floors.IsValidIndex(To) && To != Target)
		{
			Step = To > Target ? -1 : 1;
			Target = To;
			bRunning = true;
		}
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 水車
// ---------------------------------------------------------------------------------------------------------------------

ATWWheel::ATWWheel()
{
	ModelId = TEXT("WHEEL");
	Surface = ETWSurface::Wood;
}

void ATWWheel::BeginPlay()
{
	Super::BeginPlay();
	RimPart = Model->FindPart(TEXT("Rim"));
	UStaticMeshComponent* const Rim = Model->PartMesh(RimPart);
	if (Rim != nullptr)
	{
		for (int32 I = 0; I < 16; ++I)
		{
			const double A = I * UE_DOUBLE_PI / 8.0;
			AddHook(Rim, FVector(FMath::Cos(A) * 595.0, 0.0, FMath::Sin(A) * 595.0));
		}
	}
	Loop = StartLoop(TEXT("S_Wheel_Loop"), RootScene, 5000.0f);
}

void ATWWheel::Tick(float DeltaSeconds)
{
	Super::Tick(DeltaSeconds);
	const double Dt = TWGmv_Step(DeltaSeconds);
	Rate = Approach(Rate, RateGoal, 0.35 * Dt);     // 重い輪はゆっくり速さを変える
	const double Turn = static_cast<double>(DegreesPerSecond) * Rate;
	Angle = FMath::Fmod(Angle + Turn * Dt, 360.0);
	Model->SetMotion(RimPart, Angle);
	const double Fast = FMath::Clamp(FMath::Abs(Turn) / 9.0, 0.0, 2.0);
	TWGmv_Volume(Loop, 0.7 * FMath::Min(Fast, 1.2), 0.7 + 0.3 * Fast);

	SplashT -= Dt * Fast;
	if (SplashT <= 0.0)
	{
		SplashT = 0.55;
		const FVector At = Model->PointWorld(TEXT("splash"));
		if (ATWVfx* const Vfx = Model->HasPoint(TEXT("splash")) ? Fx(At, 5000.0) : nullptr)
		{
			Vfx->Splash(At, 90.0f);
		}
	}
}

void ATWWheel::Signal(FName What, double Value)
{
	static const FName Reset(TEXT("Reset"));
	static const FName Power(TEXT("Power"));
	static const FName SpeedName(TEXT("Speed"));
	if (What == Reset)
	{
		RateGoal = 1.0;
	}
	else if (What == Power || What == SpeedName)
	{
		RateGoal = FMath::Clamp(Value, -3.0, 3.0);
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 水門
// ---------------------------------------------------------------------------------------------------------------------

ATWGate::ATWGate()
{
	Fall = CreateDefaultSubobject<UStaticMeshComponent>(TEXT("Fall"));
	Foam = CreateDefaultSubobject<UStaticMeshComponent>(TEXT("Foam"));
	for (UStaticMeshComponent* const Water : { Fall.Get(), Foam.Get() })
	{
		Water->SetupAttachment(RootScene);
		Water->SetMobility(EComponentMobility::Movable);
		Water->SetCollisionEnabled(ECollisionEnabled::NoCollision);
		Water->SetGenerateOverlapEvents(false);
		Water->SetCanEverAffectNavigation(false);
		Water->SetCastShadow(false);
		Water->SetVisibility(false);
	}
}

void ATWGate::BeginPlay()
{
	ModelId = bGreat ? FName(TEXT("GATE")) : FName(TEXT("SLUICE"));
	Super::BeginPlay();
	LeafPart = Model->FindPart(TEXT("Leaf"));

	Fall->SetStaticMesh(TWAssets::MeshOrNull(bGreat ? TEXT("SM_Fall_A") : TEXT("SM_Fall_B")));
	Fall->SetRelativeLocation(Model->Point(TEXT("fall"), bGreat ? FVector(580.0, 0.0, -50.0) : FVector(60.0, 0.0, 200.0)));
	Foam->SetStaticMesh(TWAssets::MeshOrNull(TEXT("SM_Splash_Ring")));
	Foam->SetRelativeLocation(Model->Point(TEXT("foam"), bGreat ? FVector(830.0, 0.0, -2408.0) : FVector(220.0, 0.0, 205.0)));

	UStaticMeshComponent* const Frame = Model->PartMesh(Model->FindPart(TEXT("Frame")));
	if (Frame != nullptr)
	{
		const double Width = bGreat ? 300.0 : 240.0;
		for (int32 I = -1; I <= 1; ++I)
		{
			AddHook(Frame, bGreat ? FVector(90.0, I * Width, 2000.0) : FVector(37.0, I * Width, 825.0));
		}
	}
	FallLoop = StartLoop(TEXT("S_Fall_Loop"), Foam, bGreat ? 11000.0f : 3500.0f);
	MoveLoop = StartLoop(TEXT("S_Gate_Loop"), Model->PartMesh(LeafPart), bGreat ? 9000.0f : 3500.0f);
	TWGmv_Volume(MoveLoop, 0.0, 1.0);
	Open = Goal = FMath::Clamp(static_cast<double>(StartOpen), 0.0, 1.0);
	Place();
}

double ATWGate::Travel() const
{
	const FTWModelDef* const Def = Model->Definition();
	const double Most = Def != nullptr && Def->Parts.IsValidIndex(LeafPart) ? Def->Parts[LeafPart].Max : 0.0;
	return FMath::Clamp(static_cast<double>(OpenHeight), 1.0, FMath::Max(Most, 1.0));
}

void ATWGate::Place()
{
	Model->SetMotion(LeafPart, Travel() * Open);
	const bool bFlow = Open > 0.015;
	Fall->SetVisibility(bFlow);
	Foam->SetVisibility(bFlow);
	if (bFlow)
	{
		// 隙間が狭いほど水の幕は薄く細くなる。落差は変わらない
		const double Flow = FMath::Sqrt(Open);
		Fall->SetRelativeScale3D(FVector(0.55 + 0.45 * Flow, 0.5 + 0.5 * Flow, 1.0));
		const double Ring = (bGreat ? 1.0 : 0.3) * (0.55 + 0.45 * Flow);
		Foam->SetRelativeScale3D(FVector(Ring, Ring, 0.5 + 0.5 * Flow));
	}
	TWGmv_Volume(FallLoop, bFlow ? 0.35 + 0.65 * FMath::Sqrt(Open) : 0.0, 0.92 + 0.12 * Open);
}

void ATWGate::Tick(float DeltaSeconds)
{
	Super::Tick(DeltaSeconds);
	const double Dt = TWGmv_Step(DeltaSeconds);
	const double Full = Travel();
	const double Left = (Goal - Open) * Full;
	if (FMath::Abs(Left) > 0.1)
	{
		const double Fast = FMath::Min(bGreat ? 190.0 : 90.0, FMath::Abs(Left) * 1.6 + 6.0);
		const double Move = FMath::Clamp(Left, -Fast * Dt, Fast * Dt);
		if (!bRunning)
		{
			bRunning = true;
			Sound(TEXT("S_Lever"), Model->PointWorld(TEXT("sound")), 0.9f, 6000.0f);
		}
		if (!WouldCrush(Model->PartMesh(LeafPart), GetActorTransform().GetUnitAxis(EAxis::Z) * Move))
		{
			Open += Move / Full;
			Place();
		}
		TWGmv_Volume(MoveLoop, 0.3 + 0.7 * Fast / 190.0, 0.85 + 0.15 * Fast / 190.0);
	}
	else if (bRunning)
	{
		bRunning = false;
		Open = Goal;
		Place();
		TWGmv_Volume(MoveLoop, 0.0, 1.0);
		const FVector Sill = Model->PartWorld(LeafPart).GetLocation();
		Sound(TEXT("S_Lift_Stop"), Sill, 1.0f, bGreat ? 12000.0f : 4000.0f);
		ATWPawn* const Who = Player();
		if (bGreat && Who != nullptr && PlayerDistance(Sill) < 4500.0)
		{
			Who->Shake(0.35f);
		}
		if (ATWVfx* const Vfx = Fx(Sill))
		{
			Vfx->Smoke(Sill, FVector(0.0, 0.0, 60.0), bGreat ? 320.0f : 120.0f, 2.2f, 0.35f, FLinearColor(0.75f, 0.8f, 0.82f));
		}
	}

	MistT -= Dt;
	if (MistT <= 0.0 && Open > 0.03)
	{
		MistT = 0.45;
		const FVector At = Foam->GetComponentLocation();
		if (ATWVfx* const Vfx = Fx(At, 7000.0))
		{
			const float Size = static_cast<float>((bGreat ? 420.0 : 130.0) * (0.4 + 0.6 * Open));
			Vfx->Splash(At, Size * 0.5f);
			Vfx->Smoke(At + FVector(0.0, 0.0, 60.0), GetActorForwardVector() * 90.0 + FVector(0.0, 0.0, 70.0), Size, 2.6f, 0.16f, FLinearColor(0.85f, 0.9f, 0.92f));
		}
	}
}

void ATWGate::Signal(FName What, double Value)
{
	static const FName OpenName(TEXT("Open"));
	static const FName CloseName(TEXT("Close"));
	static const FName Reset(TEXT("Reset"));
	if (What == OpenName)
	{
		Goal = Value > 0.0 ? FMath::Min(Value, 1.0) : 1.0;     // 値を省いたら全開
	}
	else if (What == CloseName)
	{
		Goal = 0.0;
	}
	else if (What == Reset)
	{
		Goal = FMath::Clamp(static_cast<double>(StartOpen), 0.0, 1.0);
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 起重機
// ---------------------------------------------------------------------------------------------------------------------

ATWCrane::ATWCrane()
{
	ModelId = TEXT("CRANE");
	Surface = ETWSurface::Wood;
}

void ATWCrane::BeginPlay()
{
	Super::BeginPlay();
	JibPart = Model->FindPart(TEXT("Jib"));
	HookPart = Model->FindPart(TEXT("Hook"));
	TreadPart = Model->FindPart(TEXT("Treadwheel"));
	AddHookAtPoint(HookPart, TEXT("hook"));
	UStaticMeshComponent* const Jib = Model->PartMesh(JibPart);
	AddHook(Jib, FVector(1155.0, 0.0, 315.0));
	AddHook(Jib, FVector(820.0, 0.0, 232.0));
	AddHook(Jib, FVector(380.0, 0.0, 86.0));
	UStaticMeshComponent* const Tower = Model->PartMesh(Model->FindPart(TEXT("Base")));
	for (int32 I = 0; I < 4; ++I)
	{
		AddHook(Tower, FVector((I & 1) != 0 ? 205.0 : -205.0, (I & 2) != 0 ? 195.0 : -195.0, 575.0));
	}
	// 同じ街の起重機が揃って振れないよう、置き場所で位相をずらす
	const FVector Here = GetActorLocation();
	Phase = FMath::Fmod(FMath::Abs(Here.X * 0.0013 + Here.Y * 0.0021), 2.0 * UE_DOUBLE_PI);
	bOutward = FMath::Cos(Phase) > 0.0;
}

void ATWCrane::Tick(float DeltaSeconds)
{
	Super::Tick(DeltaSeconds);
	const double Dt = TWGmv_Step(DeltaSeconds);
	Boost = FMath::Max(Boost - 0.22 * Dt, 0.0);
	const double Turn = 2.0 * UE_DOUBLE_PI / FMath::Max(static_cast<double>(Period), 4.0) * (1.0 + Boost);
	const double Before = FMath::Sin(Phase);
	Phase = FMath::Fmod(Phase + Turn * Dt, 2.0 * UE_DOUBLE_PI);
	const double Now = FMath::Sin(Phase);

	Model->SetMotion(JibPart, static_cast<double>(SwingDegrees) * Now);
	// 腕が動いたぶんだけ踏み車が回る
	WheelTurn = FMath::Fmod(WheelTurn + (Now - Before) * static_cast<double>(SwingDegrees) * 7.0, 360.0);
	Model->SetMotion(TreadPart, WheelTurn);
	Sway += Dt;
	Model->SetMotion(HookPart, FMath::Sin(Sway * 1.7) * (2.0 + 6.0 * Boost));

	const bool bNow = FMath::Cos(Phase) > 0.0;
	if (bNow != bOutward)
	{
		bOutward = bNow;
		Sound(TEXT("S_Rope_Creak"), Model->PartWorld(JibPart).GetLocation(), 0.8f, 4500.0f);
	}
}

double ATWCrane::TakeShot(FTWDamage& Damage, UPrimitiveComponent* Component)
{
	// 土台を撃っても回らない。腕か鉤を撃つと勢いがつく
	const int32 Part = Model->PartOf(Component);
	if (Component == nullptr || Part == JibPart || Part == HookPart)
	{
		if (Boost < 0.05)
		{
			Sound(TEXT("S_Rope_Creak"), Model->PartWorld(JibPart).GetLocation(), 1.0f, 5000.0f);
		}
		Boost = FMath::Min(Boost + FMath::Clamp(Damage.Amount / 60.0, 0.2, 0.6), 1.2);
	}
	return 0.0;
}

// ---------------------------------------------------------------------------------------------------------------------
// 索道
// ---------------------------------------------------------------------------------------------------------------------

ATWZipline::ATWZipline()
{
	// 部品は折れ線に合わせて置くので、模型の定義は使わない
	Surface = ETWSurface::Wood;
}

void ATWZipline::BeginPlay()
{
	Super::BeginPlay();
	Length = 0.0;
	const FTransform& Frame = RootScene->GetComponentTransform();
	const TCHAR* const Line = TWAssets::MeshOrNull(TEXT("SM_Cable")) != nullptr ? TEXT("SM_Cable") : TEXT("SM_Beam");
	for (int32 I = 1; I < Points.Num(); ++I)
	{
		Length += FVector::Dist(Points[I - 1], Points[I]);
		UStaticMeshComponent* const Cable = AddMesh(Line, RootScene, FTransform::Identity, false);
		if (Cable != nullptr)
		{
			TWGmv_Stretch(Cable, Frame.InverseTransformPosition(Points[I - 1]), Frame.InverseTransformPosition(Points[I]), 2.2);
			Cables.Add(Cable);
		}
	}
	if (Points.Num() < 2 || Length < 100.0)
	{
		UE_LOG(LogTideWall, Warning, TEXT("%s: a zip line needs two points"), *GetName());
		Length = 0.0;
		return;
	}
	PlacePost(Points[0], Points[1]);
	bPostAtEnd = PlacePost(Points.Last(), Points[Points.Num() - 2]);
	Handle = AddMesh(TEXT("SM_Zip_Handle"), RootScene, FTransform::Identity, false);
	HandleDist = FMath::Min(60.0, Length * 0.5);
	PlaceHandle();
	Loop = StartLoop(TEXT("S_Zip_Loop"), Handle != nullptr ? Handle.Get() : RootScene.Get(), 3500.0f);
	if (UTWRegistry* const Registry = UTWRegistry::Get(this))
	{
		Registry->AddGrabbable(this);
	}
}

void ATWZipline::EndPlay(const EEndPlayReason::Type EndPlayReason)
{
	if (UTWRegistry* const Registry = UTWRegistry::Get(this))
	{
		Registry->RemoveGrabbable(this);
	}
	Super::EndPlay(EndPlayReason);
}

bool ATWZipline::PlacePost(const FVector& End, const FVector& Toward)
{
	// 地面が支柱の高さだけ下にあるときだけ立てる。壁や屋根に留めた端には要らない
	FVector Cable(3.0, 0.0, 282.2);
	if (const FTWModelDef* const Def = TWFindModel(TEXT("ZIP")))
	{
		Def->FindPoint(TEXT("cable"), Cable);
	}
	const UWorld* const W = GetWorld();
	const FVector Flat = TWPlanar(Toward - End, FVector::UpVector, FVector::ForwardVector);
	const FQuat Turn = FQuat::FindBetweenNormals(FVector::ForwardVector, Flat);
	const FVector Foot = End - Turn.RotateVector(Cable);
	FHitResult Hit;
	const FCollisionQueryParams Params(SCENE_QUERY_STAT(TWZipPost), false, this);
	if (W == nullptr || !W->LineTraceSingleByObjectType(Hit, Foot + FVector(0.0, 0.0, Cable.Z), Foot - FVector(0.0, 0.0, 60.0), FCollisionObjectQueryParams(TWChannel::Static), Params)
		|| Hit.bStartPenetrating || FMath::Abs(Hit.ImpactPoint.Z - Foot.Z) > 50.0)
	{
		return false;
	}
	UStaticMeshComponent* const Post = AddMesh(TEXT("SM_Zip_Post"), RootScene, FTransform::Identity, true);
	if (Post != nullptr)
	{
		Post->SetWorldLocationAndRotation(Foot, Turn, false, nullptr, ETeleportType::None);
		AddHook(Post, FVector(0.0, 0.0, 260.0));
	}
	return Post != nullptr;
}

FVector ATWZipline::At(double Distance) const
{
	double Left = FMath::Max(Distance, 0.0);
	for (int32 I = 1; I < Points.Num(); ++I)
	{
		const double L = FVector::Dist(Points[I - 1], Points[I]);
		if (Left <= L && L > 1.0e-3)
		{
			return FMath::Lerp(Points[I - 1], Points[I], Left / L);
		}
		Left -= L;
	}
	return Points.Num() > 0 ? Points.Last() : GetActorLocation();
}

double ATWZipline::Closest(const FVector& P, FVector& Out) const
{
	double Best = 1.0e30;
	double Found = 0.0;
	double Before = 0.0;
	Out = GetActorLocation();
	for (int32 I = 1; I < Points.Num(); ++I)
	{
		const FVector D = Points[I] - Points[I - 1];
		const double L = D.Size();
		if (L < 1.0e-3)
		{
			continue;
		}
		const double T = FMath::Clamp(FVector::DotProduct(P - Points[I - 1], D) / (L * L), 0.0, 1.0);
		const FVector Near = Points[I - 1] + D * T;
		const double Gap = FVector::DistSquared(P, Near);
		if (Gap < Best)
		{
			Best = Gap;
			Found = Before + T * L;
			Out = Near;
		}
		Before += L;
	}
	return Found;
}

FQuat ATWZipline::Along(double Distance) const
{
	const FVector Dir = (At(FMath::Min(Distance + 20.0, Length)) - At(FMath::Min(Distance, Length - 20.0))).GetSafeNormal(1.0e-6, FVector::ForwardVector);
	return Basis(Dir, FVector::UpVector);
}

FVector ATWZipline::GripAt(int32 Side) const
{
	return At(HandleDist) + Along(HandleDist).RotateVector(FVector(0.0, Side == 0 ? -13.0 : 13.0, -36.0));
}

void ATWZipline::PlaceHandle()
{
	if (Handle != nullptr)
	{
		Handle->SetWorldLocationAndRotation(At(HandleDist), Along(HandleDist), false, nullptr, ETeleportType::None);
	}
}

void ATWZipline::Tick(float DeltaSeconds)
{
	Super::Tick(DeltaSeconds);
	const double Dt = TWGmv_Step(DeltaSeconds);
	const UTWHand* const Hand = Rider.Get();
	const ATWPawn* const Who = Hand != nullptr ? Hand->Pawn() : nullptr;
	if (Who != nullptr && Who->Mover().Mode == ETWMove::Zip && Hand->HeldObject() == this)
	{
		const double Fast = FMath::Clamp(Who->Mover().Velocity.Size() / 1900.0, 0.0, 1.0);
		TWGmv_Volume(Loop, 0.35 + 0.65 * Fast, 0.75 + 0.55 * Fast);
		return;
	}
	Rider.Reset();
	TWGmv_Volume(Loop, 0.0, 1.0);
	const double Home = FMath::Min(60.0, Length * 0.5);
	if (HandleDist != Home && Length > 0.0)
	{
		// 誰も使っていない滑車は、次の人のために始点へ戻る
		ReturnDelay -= Dt;
		if (ReturnDelay <= 0.0)
		{
			HandleDist = Approach(HandleDist, Home, 1400.0 * Dt);
			PlaceHandle();
		}
	}
}

bool ATWZipline::QueryGrab(const UTWHand& Hand, FTWGrabQuery& Out) const
{
	if (Length <= 0.0)
	{
		return false;
	}
	const FVector Palm = Hand.Palm();
	const UTWHand* const First = Rider.Get();
	if (First != nullptr && First != &Hand && First->HeldObject() == this)
	{
		// 滑走中に、もう片方の手を添える
		Out.Point = 1;
		Out.At = GripAt(Hand.Side());
		Out.Score = FVector::Dist(Palm, Out.At);
		return Out.Score < TWGmv_ZipReach + 10.0;
	}
	FVector OnLine = FVector::ZeroVector;
	const double Dist = Closest(Palm, OnLine);
	const double ToLine = FVector::Dist(Palm, OnLine);
	const FVector Grip = GripAt(Hand.Side());
	const double ToGrip = FVector::Dist(Palm, Grip);
	Out.Point = 0;
	if (ToGrip <= TWGmv_ZipReach && HandleDist < Length - TWGmv_ZipTail)
	{
		Out.At = Grip;
		Out.Score = ToGrip;
		return true;
	}
	Out.At = OnLine;
	Out.Score = ToLine;
	return ToLine <= TWGmv_ZipReach && Dist < Length - TWGmv_ZipTail;
}

bool ATWZipline::BeginGrab(UTWHand& Hand, int32 Point)
{
	ATWPawn* const Who = Hand.Pawn();
	if (Who == nullptr || Length <= 0.0)
	{
		return false;
	}
	if (Point == 1)
	{
		return Who->Mover().Mode == ETWMove::Zip;
	}
	FVector OnLine = FVector::ZeroVector;
	const double Dist = Closest(Hand.Palm(), OnLine);
	Who->Mover().StartZip(Points, Dist, Hand.Side(), bPostAtEnd);
	if (Who->Mover().Mode != ETWMove::Zip)
	{
		return false;
	}
	Rider = &Hand;
	HandleDist = Dist;
	PlaceHandle();
	Hand.Haptic(0.7f, 0.08f, 0.5f);
	Sound(TEXT("S_Hook_Metal"), OnLine, 0.8f, 2500.0f);
	return true;
}

void ATWZipline::TickGrab(UTWHand& Hand, int32 Point, float Dt)
{
	const ATWPawn* const Who = Hand.Pawn();
	if (Who == nullptr || Who->Mover().Mode != ETWMove::Zip)
	{
		if (Rider.IsValid() && Rider.Get() != &Hand)
		{
			return;                                 // 主の手が離しただけなら、直後の EndGrab がこちらへ引き継ぐ
		}
		// 終点に着いた、飛び降りた、何かにぶつかった
		if (Rider.Get() == &Hand)
		{
			Rider.Reset();
			ReturnDelay = 1.2;
		}
		Hand.Forget();
		return;
	}
	if (Rider.Get() == &Hand)
	{
		FVector OnLine = FVector::ZeroVector;
		HandleDist = Closest(Who->Mover().Feet + FVector(0.0, 0.0, TWGmv_ZipDrop), OnLine);
		PlaceHandle();
		Hand.Haptic(static_cast<float>(FMath::Clamp(Who->Mover().Velocity.Size() / 1900.0, 0.1, 1.0)) * 0.22f, 0.03f, 0.8f);
	}
	// 横棒を上から握る形。掌の +X は上、+Z(親指)は内側を向く
	const FQuat Turn = Along(HandleDist);
	const FVector Up = Turn.GetUpVector();
	const FVector Inward = Turn.GetRightVector() * (Hand.Side() == 0 ? 1.0 : -1.0);
	Hand.SetPose(ETWHandPose::Fist);
	Hand.PinVisual(FTransform(Basis(Up, Inward), GripAt(Hand.Side())));
}

void ATWZipline::EndGrab(UTWHand& Hand, int32 Point)
{
	if (Rider.Get() != &Hand)
	{
		return;
	}
	Rider.Reset();
	ReturnDelay = 1.2;
	ATWPawn* const Who = Hand.Pawn();
	if (Who == nullptr)
	{
		return;
	}
	UTWHand* const Second = Hand.Other();
	if (Second != nullptr && Second->HeldObject() == this && HandleDist < Length - TWGmv_ZipTail)
	{
		// 添えていた手へ持ち替えて滑り続ける。勢いは Velocity から引き継がれる
		Who->Mover().StartZip(Points, HandleDist, Second->Side(), bPostAtEnd);
		if (Who->Mover().Mode == ETWMove::Zip)
		{
			Rider = Second;
			return;
		}
	}
	Who->Mover().StopZip(true);
}
