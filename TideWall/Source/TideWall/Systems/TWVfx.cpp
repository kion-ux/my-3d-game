// 火花・煙・水しぶき・弾痕・薬莢。粒子は種類ごとに 1 つのインスタンスメッシュへまとめ、毎フレーム 1 回だけ更新する
#include "Systems/TWVfx.h"

#include "Camera/PlayerCameraManager.h"
#include "CollisionQueryParams.h"
#include "CollisionShape.h"
#include "Components/InstancedStaticMeshComponent.h"
#include "Components/PrimitiveComponent.h"
#include "Components/SceneComponent.h"
#include "Engine/HitResult.h"
#include "Engine/StaticMesh.h"
#include "Engine/World.h"
#include "Kismet/GameplayStatics.h"
#include "Materials/MaterialInterface.h"
#include "Player/TWPawn.h"
#include "Systems/TWAssets.h"
#include "Systems/TWRegistry.h"
#include "Systems/TWSfx.h"
#include "TideWall.h"

namespace
{
	constexpr int32 TWVfx_Kinds = static_cast<int32>(ETWFx::Count);

	struct FTWVfx_Kind
	{
		const TCHAR* Material;
		int32 Capacity;
	};

	/** ETWFx の順 */
	const FTWVfx_Kind TWVfx_Table[TWVfx_Kinds] =
	{
		{ TEXT("M_FxSpark"), 224 },
		{ TEXT("M_FxSmoke"), 48 },
		{ TEXT("M_FxDust"), 64 },
		{ TEXT("M_FxMuzzle"), 12 },
		{ TEXT("M_FxGlow"), 24 },
		{ TEXT("M_FxRing"), 12 },
		{ TEXT("M_FxSplash"), 24 },
		{ TEXT("M_FxTracer"), 48 },
		{ TEXT("M_FxDebris"), 64 }
	};

	constexpr int32 TWVfx_Floats = 6;
	constexpr int32 TWVfx_MaxCases = 40;
	constexpr int32 TWVfx_MaxDecals = 48;
	constexpr float TWVfx_CaseLife = 12.0f;
	constexpr double TWVfx_CaseRadius = 0.6;
	constexpr double TWVfx_Gravity = 980.0;
	/** 見えない角を遠くに置き、部品全体が視野の外と判定されて消えるのを防ぐ */
	constexpr double TWVfx_Corner = 100000.0;

	/** +X を X に向け、+Z をなるべく Up に向けた姿勢 */
	FQuat TWVfx_Basis(const FVector& X, const FVector& Up)
	{
		const FVector Fx = X.GetSafeNormal();
		if (Fx.IsZero())
		{
			return FQuat::Identity;
		}
		FVector Fy = FVector::CrossProduct(Up, Fx);
		if (Fy.SizeSquared() < 1e-6)
		{
			Fy = FVector::CrossProduct(FMath::Abs(Fx.Z) < 0.9 ? FVector::UpVector : FVector::ForwardVector, Fx);
		}
		Fy = Fy.GetSafeNormal();
		return FQuat(FMatrix(Fx, Fy, FVector::CrossProduct(Fx, Fy), FVector::ZeroVector));
	}

	/** +Y を帯の向き Along(単位)に合わせ、その軸の周りで +X を目の方へ向けた姿勢。真後ろから見ても崩れない */
	FQuat TWVfx_Strip(const FVector& Along, const FVector& ToEye)
	{
		FVector Fz = FVector::CrossProduct(ToEye.GetSafeNormal(), Along);
		if (Fz.SizeSquared() < 1e-6)
		{
			Fz = FVector::CrossProduct(FMath::Abs(Along.Z) < 0.9 ? FVector::UpVector : FVector::ForwardVector, Along);
		}
		Fz = Fz.GetSafeNormal();
		return FQuat(FMatrix(FVector::CrossProduct(Along, Fz), Along, Fz, FVector::ZeroVector));
	}

	FLinearColor TWVfx_Tint(ETWSurface Surface)
	{
		switch (Surface)
		{
		case ETWSurface::Plaster:
			return FLinearColor(0.62f, 0.58f, 0.50f, 1.0f);
		case ETWSurface::Wood:
			return FLinearColor(0.23f, 0.14f, 0.07f, 1.0f);
		case ETWSurface::Roof:
			return FLinearColor(0.30f, 0.20f, 0.17f, 1.0f);
		case ETWSurface::Metal:
			return FLinearColor(0.20f, 0.19f, 0.18f, 1.0f);
		case ETWSurface::Water:
			return FLinearColor(0.70f, 0.80f, 0.82f, 1.0f);
		case ETWSurface::Foliage:
			return FLinearColor(0.07f, 0.15f, 0.04f, 1.0f);
		default:
			return FLinearColor(0.38f, 0.36f, 0.33f, 1.0f);
		}
	}

	const FLinearColor TWVfx_SparkColor(1.0f, 0.62f, 0.22f, 1.0f);
}

ATWVfx::ATWVfx()
{
	PrimaryActorTick.bCanEverTick = true;
	PrimaryActorTick.TickGroup = TG_PostUpdateWork;
	RootComponent = CreateDefaultSubobject<USceneComponent>(TEXT("Root"));
	Pools.SetNum(TWVfx_Kinds);
	for (int32 I = 0; I < TWVfx_Kinds; ++I)
	{
		Pools[I].Capacity = TWVfx_Table[I].Capacity;
		Pools[I].Items.Reserve(TWVfx_Table[I].Capacity);
	}
	Cases.Reserve(TWVfx_MaxCases);
	Rng = FTWRandom(77031u);
}

void ATWVfx::BeginPlay()
{
	Super::BeginPlay();
	FxLayers.Reset();
	for (int32 I = 0; I < TWVfx_Kinds; ++I)
	{
		// 破片だけは厚みのある角棒、ほかは板。材質が無い板は灰色の四角になるので出さない
		const bool bBlock = I == static_cast<int32>(ETWFx::Debris) && TWAssets::MeshOrNull(TEXT("SM_Beam")) != nullptr;
		FxLayers.Add(MakeLayer(bBlock ? TEXT("SM_Beam") : TEXT("SM_FxQuad"), TWVfx_Table[I].Material, TWVfx_Table[I].Capacity, TWVfx_Floats, 10 + I));
	}
	for (const TCHAR* const Name : { TEXT("MI_Decal_BulletStone"), TEXT("MI_Decal_BulletWood"), TEXT("MI_Decal_BulletMetal"), TEXT("MI_Decal_Slash"), TEXT("MI_Decal_Scorch") })
	{
		DecalNames.Add(FName(Name));
		DecalNext.Add(0);
		DecalLayers.Add(MakeLayer(TEXT("SM_FxQuad"), Name, TWVfx_MaxDecals, 0, 1));
	}
}

UInstancedStaticMeshComponent* ATWVfx::MakeLayer(const TCHAR* Mesh, const TCHAR* Material, int32 Count, int32 Floats, int32 Priority)
{
	UStaticMesh* const Shape = TWAssets::MeshOrNull(Mesh);
	UMaterialInterface* const Look = Material != nullptr ? TWAssets::Material(Material) : nullptr;
	if (Shape == nullptr || (Material != nullptr && Look == nullptr))
	{
		UE_LOG(LogTideWall, Warning, TEXT("効果を出せません: %s / %s"), Mesh, Material != nullptr ? Material : TEXT("-"));
		return nullptr;
	}
	UInstancedStaticMeshComponent* const Layer = NewObject<UInstancedStaticMeshComponent>(this, NAME_None, RF_Transient);
	Layer->SetMobility(EComponentMobility::Movable);
	Layer->SetupAttachment(GetRootComponent());
	Layer->SetCollisionEnabled(ECollisionEnabled::NoCollision);
	Layer->SetCanEverAffectNavigation(false);
	Layer->SetCastShadow(false);
	Layer->SetTranslucentSortPriority(Priority);
	Layer->SetStaticMesh(Shape);
	if (Look != nullptr)
	{
		Layer->SetMaterial(0, Look);
	}
	if (Floats > 0)
	{
		Layer->SetNumCustomDataFloats(Floats);
	}
	Layer->RegisterComponent();

	// 数は最初に確保し、以後は足し引きしない(描画側の作り直しを避ける)
	TArray<FTransform> Start;
	Start.Init(FTransform(FQuat::Identity, FVector::ZeroVector, FVector::ZeroVector), Count);
	Start.Emplace(FQuat::Identity, FVector(-TWVfx_Corner), FVector(0.001));
	Start.Emplace(FQuat::Identity, FVector(TWVfx_Corner), FVector(0.001));
	Layer->AddInstances(Start, false, true, false);
	return Layer;
}

FVector ATWVfx::Eye() const
{
	if (const UTWRegistry* const Registry = UTWRegistry::Get(this))
	{
		if (const ATWPawn* const Pawn = Registry->Player.Get())
		{
			return Pawn->HeadLocation();
		}
	}
	const APlayerCameraManager* const View = UGameplayStatics::GetPlayerCameraManager(this, 0);
	return View != nullptr ? View->GetCameraLocation() : FVector::ZeroVector;
}

FVector ATWVfx::Scatter(const FVector& Dir, double Spread)
{
	const FVector Random(Rng.Range(-1.0, 1.0), Rng.Range(-1.0, 1.0), Rng.Range(-1.0, 1.0));
	return (Dir.GetSafeNormal() + Random * Spread).GetSafeNormal(1e-8, FVector::UpVector);
}

ATWVfx::FParticle* ATWVfx::Emit(ETWFx Kind)
{
	const int32 Index = static_cast<int32>(Kind);
	if (!Pools.IsValidIndex(Index) || !FxLayers.IsValidIndex(Index) || FxLayers[Index] == nullptr)
	{
		return nullptr;
	}
	FPool& Pool = Pools[Index];
	int32 Slot = INDEX_NONE;
	if (Pool.Items.Num() < Pool.Capacity)
	{
		Slot = Pool.Items.AddDefaulted();
	}
	else
	{
		// 満杯なら、寿命を最も使い切ったものと入れ替える
		float Oldest = -1.0f;
		for (int32 I = 0; I < Pool.Items.Num(); ++I)
		{
			const float Used = Pool.Items[I].Age / FMath::Max(Pool.Items[I].Life, 0.001f);
			if (Used > Oldest)
			{
				Oldest = Used;
				Slot = I;
			}
		}
		if (Slot == INDEX_NONE)
		{
			return nullptr;
		}
		Pool.Items[Slot] = FParticle();
	}
	Pool.Items[Slot].Seed = static_cast<float>(Rng.Unit());
	return &Pool.Items[Slot];
}

// ---------------------------------------------------------------------------------------------------------------------
// 毎フレーム
// ---------------------------------------------------------------------------------------------------------------------

void ATWVfx::Tick(float DeltaSeconds)
{
	Super::Tick(DeltaSeconds);
	const float Dt = FMath::Clamp(DeltaSeconds, 0.0f, 0.1f);
	const FVector View = Eye();
	for (int32 Kind = 0; Kind < Pools.Num(); ++Kind)
	{
		TArray<FParticle>& Items = Pools[Kind].Items;
		for (int32 I = Items.Num() - 1; I >= 0; --I)
		{
			FParticle& P = Items[I];
			P.Age += Dt;
			if (P.Age >= P.Life)
			{
				Items.RemoveAtSwap(I, 1, EAllowShrinking::No);
				continue;
			}
			if (Kind != static_cast<int32>(ETWFx::Tracer))
			{
				P.V *= FMath::Exp(-static_cast<double>(P.Drag) * Dt);
				P.V.Z -= static_cast<double>(P.Gravity) * Dt;
				P.P += P.V * static_cast<double>(Dt);
			}
		}
		DrawPool(Kind, View);
	}
	TickCases(Dt);
}

void ATWVfx::DrawPool(int32 Kind, const FVector& View)
{
	FPool& Pool = Pools[Kind];
	UInstancedStaticMeshComponent* const Layer = FxLayers.IsValidIndex(Kind) ? FxLayers[Kind].Get() : nullptr;
	const int32 Num = Pool.Items.Num();
	const int32 Draw = FMath::Max(Num, Pool.Shown);
	if (Layer == nullptr || Draw == 0)
	{
		return;
	}
	const ETWFx Type = static_cast<ETWFx>(Kind);
	Scratch.Reset();
	for (int32 I = 0; I < Draw; ++I)
	{
		if (I >= Num)
		{
			Scratch.Emplace(FQuat::Identity, View, FVector::ZeroVector);
			continue;
		}
		const FParticle& P = Pool.Items[I];
		const double T = static_cast<double>(P.Age / P.Life);
		const double Size = FMath::Max(0.0, static_cast<double>(P.Size + P.Grow * P.Age));
		const double Roll = static_cast<double>(P.Seed) * 2.0 * UE_DOUBLE_PI + static_cast<double>(P.Spin * P.Age);
		const FVector ToEye = View - P.P;
		double Fade = 1.0 - T;
		FVector Where = P.P;
		FVector Scale(1.0, Size, Size);
		FQuat Turn = FQuat::Identity;

		switch (Type)
		{
		case ETWFx::Spark:
		case ETWFx::Tracer:
		{
			// 帯は板の +Y を進行方向に合わせ、その軸の周りで目の方へ向ける
			FVector Along = P.Axis;
			double Length = 0.0;
			if (P.Length > 0.0f)
			{
				// その場に残る帯。細りながら消える
				const double Thin = Size * (1.0 - 0.6 * T);
				Fade = FMath::Square(1.0 - T);
				if (P.Side.IsZero())
				{
					Turn = TWVfx_Strip(Along, ToEye);
				}
				else
				{
					// 刃の面に寝かせる。板の表が目を向く側を選ぶ
					FVector Fx = FVector::CrossProduct(Along, P.Side).GetSafeNormal(1e-8, FVector::UpVector);
					Fx = FVector::DotProduct(Fx, ToEye) < 0.0 ? -Fx : Fx;
					Turn = FQuat(FMatrix(Fx, Along, FVector::CrossProduct(Fx, Along), FVector::ZeroVector));
				}
				Scale = FVector(1.0, static_cast<double>(P.Length), Thin);
				break;
			}
			if (Type == ETWFx::Spark)
			{
				const double Speed = P.V.Size();
				Along = Speed > 1.0 ? P.V / Speed : P.Axis;
				Length = FMath::Clamp(Speed * static_cast<double>(P.Stretch), Size, 60.0);
				Where = P.P - Along * (Length * 0.5);
			}
			else
			{
				const double Speed = P.V.Size();
				const double Reach = FMath::Max(0.0, Speed * static_cast<double>(P.Life - P.Stretch / FMath::Max(1.0f, static_cast<float>(Speed))));
				const double Head = FMath::Min(Reach, Speed * static_cast<double>(P.Age));
				const double Tail = FMath::Clamp(Speed * static_cast<double>(P.Age) - static_cast<double>(P.Stretch), 0.0, Reach);
				Length = FMath::Max(Head - Tail, 0.0);
				Where = P.P + Along * ((Head + Tail) * 0.5);
				Fade = 1.0;
			}
			Turn = TWVfx_Strip(Along, View - Where);
			Scale = FVector(1.0, Length, Size);
			break;
		}
		case ETWFx::Ring:
			// 踏みつけの輪は外側でも当たる。広がり切る手前まで見えるようにする
			Turn = TWVfx_Basis(P.Axis, FVector::UpVector);
			Fade = 1.0 - T * T;
			break;
		case ETWFx::Splash:
			// 水柱は立てたまま、左右だけ目を追う
			Turn = TWVfx_Basis(FVector(ToEye.X, ToEye.Y, 0.0), FVector::UpVector);
			Fade = FMath::Min(1.0, 2.0 - 2.0 * T);
			break;
		case ETWFx::Debris:
			Turn = FQuat(P.Axis.GetSafeNormal(1e-8, FVector::UpVector), Roll);
			Scale = FVector(Size * 0.014, Size, Size * 0.6) * FMath::Min(1.0, 4.0 - 4.0 * T);
			Fade = 1.0;
			break;
		case ETWFx::Smoke:
		case ETWFx::Dust:
			// 目のすぐ前の煙は画面全体を塗って重く、酔いやすい。近いほど薄くする
			Turn = TWVfx_Basis(ToEye, FVector::UpVector) * FQuat(FVector::ForwardVector, Roll);
			Fade = FMath::Min(1.0, T * 10.0) * FMath::Square(1.0 - T) * FMath::Clamp((ToEye.Size() - 15.0) / 60.0, 0.0, 1.0);
			break;
		default:
			if (P.Axis.IsZero())
			{
				Turn = TWVfx_Basis(ToEye, FVector::UpVector) * FQuat(FVector::ForwardVector, Roll);
			}
			else
			{
				Turn = TWVfx_Strip(P.Axis.GetSafeNormal(1e-8, FVector::ForwardVector), ToEye);
				Scale = FVector(1.0, Size * static_cast<double>(FMath::Max(1.0f, P.Stretch)), Size);
			}
			break;
		}
		Scratch.Emplace(Turn, Where, Scale);
		const float Data[TWVfx_Floats] = { P.Color.R, P.Color.G, P.Color.B, P.Color.A * static_cast<float>(FMath::Clamp(Fade, 0.0, 1.0)), static_cast<float>(T), P.Seed };
		Layer->SetCustomData(I, TArrayView<const float>(Data, TWVfx_Floats), false);
	}
	Layer->BatchUpdateInstancesTransforms(0, Scratch, true, true, true);
	Pool.Shown = Num;
}

// ---------------------------------------------------------------------------------------------------------------------
// 効果の組み合わせ
// ---------------------------------------------------------------------------------------------------------------------

void ATWVfx::Impact(ETWSurface Surface, const FVector& At, const FVector& Normal, const FVector& Dir, UPrimitiveComponent* On)
{
	const FVector N = Normal.GetSafeNormal(1e-8, FVector::UpVector);
	const FVector Reflect = (Dir - N * (2.0 * FVector::DotProduct(Dir, N))).GetSafeNormal(1e-8, N);
	const FVector Out = (N + Reflect * 0.5).GetSafeNormal(1e-8, N);
	const FLinearColor Tint = TWVfx_Tint(Surface);
	int32 Puffs = 0;
	int32 Chips = 0;
	int32 Hot = 0;
	const TCHAR* Mark = nullptr;
	switch (Surface)
	{
	case ETWSurface::Water:
		Splash(At, 45.0f);
		return;
	case ETWSurface::Metal:
		Hot = 9;
		Puffs = 1;
		Mark = TEXT("MI_Decal_BulletMetal");
		Glow(At + N * 1.5, 11.0f, 0.07f, FLinearColor(1.0f, 0.7f, 0.35f, 0.8f));
		break;
	case ETWSurface::Wood:
		Puffs = 1;
		Chips = 5;
		Mark = TEXT("MI_Decal_BulletWood");
		break;
	case ETWSurface::Foliage:
		Chips = 5;
		break;
	case ETWSurface::Plaster:
		Puffs = 3;
		Chips = 3;
		Mark = TEXT("MI_Decal_BulletStone");
		break;
	default:
		Puffs = 2;
		Chips = 4;
		Hot = 3;
		Mark = TEXT("MI_Decal_BulletStone");
		break;
	}
	for (int32 I = 0; I < Puffs; ++I)
	{
		if (FParticle* const P = Emit(ETWFx::Dust))
		{
			P->P = At + N * 2.0;
			P->V = Scatter(Out, 0.35) * Rng.Range(60.0, 170.0);
			P->Drag = 4.0f;
			P->Gravity = 40.0f;
			P->Size = static_cast<float>(Rng.Range(5.0, 9.0));
			P->Grow = static_cast<float>(Rng.Range(28.0, 46.0));
			P->Life = static_cast<float>(Rng.Range(0.45, 0.8));
			P->Color = Tint;
			P->Color.A = 0.55f;
		}
	}
	if (Chips > 0)
	{
		Debris(At, Out, Chips, Tint);
	}
	if (Hot > 0)
	{
		Sparks(At + N, Out, Hot, 520.0f, TWVfx_SparkColor);
	}
	if (Mark != nullptr && On != nullptr)
	{
		Decal(Mark, At, N, static_cast<float>(Rng.Range(6.5, 8.5)), On);
	}
}

void ATWVfx::MuzzleFlash(const FTransform& Muzzle, float Scale)
{
	const FVector At = Muzzle.GetLocation();
	const FVector Forward = Muzzle.GetRotation().GetForwardVector();
	const FLinearColor Fire(1.0f, 0.74f, 0.38f, 1.0f);
	if (FParticle* const P = Emit(ETWFx::Muzzle))
	{
		P->P = At + Forward * (3.0 * static_cast<double>(Scale));
		P->Size = 13.0f * Scale;
		P->Grow = 60.0f * Scale;
		P->Life = 0.045f;
		P->Color = Fire;
	}
	if (FParticle* const P = Emit(ETWFx::Muzzle))
	{
		// 横から見たときの炎の舌
		P->P = At + Forward * (9.0 * static_cast<double>(Scale));
		P->Axis = Forward;
		P->Size = 8.0f * Scale;
		P->Stretch = 2.4f;
		P->Life = 0.045f;
		P->Color = Fire;
	}
	Glow(At + Forward * 4.0, 46.0f * Scale, 0.055f, FLinearColor(1.0f, 0.62f, 0.28f, 0.55f));
	Sparks(At, Forward, 3, 900.0f, TWVfx_SparkColor);
}

void ATWVfx::Tracer(const FVector& From, const FVector& To, const FLinearColor& Color, float Width)
{
	const FVector Path = To - From;
	const double Dist = Path.Size();
	if (!(Dist > 30.0))
	{
		return;
	}
	if (FParticle* const P = Emit(ETWFx::Tracer))
	{
		// 速すぎると 1 フレームで消えて見えない。近い的でも 3 フレームは残す
		const double Length = FMath::Min(700.0, Dist * 0.6);
		const double Speed = FMath::Min(50000.0, (Dist + Length) / 0.04);
		P->P = From;
		P->Axis = Path / Dist;
		P->V = P->Axis * Speed;
		P->Stretch = static_cast<float>(Length);
		P->Life = static_cast<float>((Dist + Length) / Speed);
		P->Size = Width;
		P->Color = Color;
	}
}

void ATWVfx::Sparks(const FVector& At, const FVector& Dir, int32 Count, float Speed, const FLinearColor& Color)
{
	const FVector Main = Dir.GetSafeNormal(1e-8, FVector::UpVector);
	for (int32 I = 0; I < Count; ++I)
	{
		if (FParticle* const P = Emit(ETWFx::Spark))
		{
			P->P = At;
			P->Axis = Main;
			P->V = Scatter(Main, 0.55) * (static_cast<double>(Speed) * Rng.Range(0.45, 1.2));
			P->Gravity = 700.0f;
			P->Drag = 1.4f;
			P->Size = static_cast<float>(Rng.Range(0.35, 0.7));
			P->Stretch = 0.022f;
			P->Life = static_cast<float>(Rng.Range(0.18, 0.5));
			P->Color = Color;
		}
	}
}

void ATWVfx::Trail(const FVector& A0, const FVector& B0, const FVector& A1, const FVector& B1, const FLinearColor& Color, float Life)
{
	// 切先側ほど太く明るい 2 本の帯で、刃が掃いた面を埋める。絵の端は薄れるので、進む向きに少し伸ばして隣とつなぐ
	const FVector Blade = (B1 + B0 - A1 - A0) * 0.5;
	const double Reach = Blade.Size();
	if (!(Reach > 1.0) || A0.ContainsNaN() || B0.ContainsNaN() || A1.ContainsNaN() || B1.ContainsNaN())
	{
		return;
	}
	const double Place[2] = { 0.80, 0.45 };
	const double Width[2] = { 0.62, 0.50 };
	const float Bright[2] = { 1.0f, 0.45f };
	for (int32 I = 0; I < 2; ++I)
	{
		const FVector From = FMath::Lerp(A0, B0, Place[I]);
		const FVector Move = FMath::Lerp(A1, B1, Place[I]) - From;
		const double Dist = Move.Size();
		if (Dist < 2.0 || Dist > 400.0)
		{
			continue;                           // 止まっているか、持ち替えで跳んだ
		}
		if (FParticle* const P = Emit(ETWFx::Spark))
		{
			P->P = From + Move * 0.5;
			P->Axis = Move / Dist;
			P->Side = Blade;
			P->Length = static_cast<float>(Dist * 1.5);
			P->Size = static_cast<float>(Reach * Width[I]);
			P->Life = FMath::Max(Life, 0.03f);
			P->Color = Color;
			P->Color.A = Color.A * Bright[I];
		}
	}
}

void ATWVfx::Beam(const FVector& From, const FVector& To, const FLinearColor& Color, float Width, float Life)
{
	const FVector Path = To - From;
	const double Dist = Path.Size();
	if (!(Dist > 5.0) || From.ContainsNaN() || To.ContainsNaN())
	{
		return;
	}
	if (FParticle* const P = Emit(ETWFx::Tracer))
	{
		P->P = From + Path * 0.5;
		P->Axis = Path / Dist;
		P->Length = static_cast<float>(Dist * 1.1);
		P->Size = Width;
		P->Life = FMath::Max(Life, 0.03f);
		P->Color = Color;
	}
}

void ATWVfx::KillBurst(const FVector& At, const FVector& Dir, float Size, float Power, const FLinearColor& Color)
{
	const FVector Way = Dir.GetSafeNormal(1e-8, FVector::UpVector);
	const FLinearColor Metal(0.16f, 0.2f, 0.2f, 1.0f);
	const int32 Extra = FMath::RoundToInt32(6.0f * FMath::Clamp(Power - 1.0f, 0.0f, 2.0f));
	Sparks(At, Way, 14 + Extra, 1500.0f * Power, TWVfx_SparkColor);
	Debris(At, Way, 7 + Extra / 2, Metal);
	Glow(At, Size * 1.6f, 0.1f, FLinearColor(1.0f, 0.75f, 0.45f, 0.9f));
	// 輪は当たった向きに垂直。抜けた先で開くように見せる
	Ring(At + Way * (0.35 * static_cast<double>(Size)), Way, Size * 1.1f * Power, 0.32f, Color);
}

void ATWVfx::Smoke(const FVector& At, const FVector& Velocity, float Size, float Life, float Opacity, const FLinearColor& Color)
{
	if (FParticle* const P = Emit(ETWFx::Smoke))
	{
		P->P = At;
		P->V = Velocity;
		P->Drag = 1.6f;
		P->Gravity = -25.0f;
		P->Size = Size;
		P->Life = FMath::Max(Life, 0.05f);
		P->Grow = Size * 1.4f / P->Life;
		P->Spin = static_cast<float>(Rng.Range(-0.5, 0.5));
		P->Color = Color;
		P->Color.A = Opacity;
	}
}

void ATWVfx::Glow(const FVector& At, float Size, float Life, const FLinearColor& Color)
{
	if (FParticle* const P = Emit(ETWFx::Glow))
	{
		P->P = At;
		P->Size = Size;
		P->Life = FMath::Max(Life, 0.02f);
		P->Color = Color;
	}
}

void ATWVfx::Ring(const FVector& At, const FVector& Normal, float Radius, float Life, const FLinearColor& Color)
{
	if (FParticle* const P = Emit(ETWFx::Ring))
	{
		const FVector N = Normal.GetSafeNormal(1e-8, FVector::UpVector);
		P->P = At + N * 3.0;
		P->Axis = N;
		P->Life = FMath::Max(Life, 0.05f);
		P->Size = Radius * 0.2f;
		P->Grow = Radius * 1.8f / P->Life;
		P->Color = Color;
	}
}

void ATWVfx::Splash(const FVector& At, float Size)
{
	const FLinearColor Foam = TWVfx_Tint(ETWSurface::Water);
	if (FParticle* const P = Emit(ETWFx::Splash))
	{
		P->P = At + FVector(0.0, 0.0, static_cast<double>(Size) * 0.4);
		P->Size = Size;
		P->Grow = Size * 0.5f;
		P->Life = 0.55f;
		P->Color = Foam;
		P->Color.A = 0.9f;
		P->Seed = 0.0f;         // 材質が種で絵を回すため、上下が逆さまにならないようにする
	}
	Ring(At, FVector::UpVector, Size * 0.9f, 0.7f, FLinearColor(Foam.R, Foam.G, Foam.B, 0.5f));
}

void ATWVfx::Debris(const FVector& At, const FVector& Normal, int32 Count, const FLinearColor& Color)
{
	for (int32 I = 0; I < Count; ++I)
	{
		if (FParticle* const P = Emit(ETWFx::Debris))
		{
			const float Shade = static_cast<float>(Rng.Range(0.75, 1.15));
			P->P = At;
			P->V = Scatter(Normal, 0.6) * Rng.Range(140.0, 380.0);
			P->Gravity = 980.0f;
			P->Drag = 0.4f;
			P->Axis = Scatter(FVector::UpVector, 1.5);
			P->Spin = static_cast<float>(Rng.Range(-18.0, 18.0));
			P->Size = static_cast<float>(Rng.Range(0.7, 1.9));
			P->Life = static_cast<float>(Rng.Range(0.5, 0.9));
			P->Color = FLinearColor(Color.R * Shade, Color.G * Shade, Color.B * Shade, 1.0f);
		}
	}
}

void ATWVfx::Explosion(const FVector& At, float Radius)
{
	const double R = static_cast<double>(Radius);
	Glow(At, Radius * 1.3f, 0.22f, FLinearColor(1.0f, 0.62f, 0.26f, 0.9f));
	for (int32 I = 0; I < 3; ++I)
	{
		if (FParticle* const P = Emit(ETWFx::Muzzle))
		{
			P->P = At + Scatter(FVector::UpVector, 1.0) * (R * 0.08);
			P->Size = Radius * 0.35f;
			P->Grow = Radius * 1.6f;
			P->Life = static_cast<float>(Rng.Range(0.12, 0.2));
			P->Color = FLinearColor(1.0f, 0.6f, 0.24f, 1.0f);
		}
	}
	for (int32 I = 0; I < 8; ++I)
	{
		const FVector Out = Scatter(FVector::UpVector, 1.1);
		const float Grey = static_cast<float>(Rng.Range(0.07, 0.2));
		Smoke(At + Out * (R * 0.12), Out * (R * Rng.Range(0.4, 1.0)), Radius * static_cast<float>(Rng.Range(0.28, 0.45)),
			static_cast<float>(Rng.Range(1.1, 2.0)), 0.7f, FLinearColor(Grey, Grey * 0.95f, Grey * 0.9f, 1.0f));
	}
	Sparks(At, FVector::UpVector, 26, 1100.0f, TWVfx_SparkColor);

	// 地面があれば、土煙の輪と焦げ跡を付ける
	const UWorld* const W = GetWorld();
	FHitResult Hit;
	if (W == nullptr || !W->LineTraceSingleByObjectType(Hit, At + FVector(0.0, 0.0, 20.0), At - FVector(0.0, 0.0, FMath::Min(R * 0.5, 250.0)),
		FCollisionObjectQueryParams(TWChannel::Static), FCollisionQueryParams(SCENE_QUERY_STAT(TWScorch), false)) || Hit.bStartPenetrating)
	{
		return;
	}
	const FVector Ground = Hit.ImpactPoint;
	const FVector Up = Hit.ImpactNormal;
	Ring(Ground, Up, Radius, 0.4f, FLinearColor(0.9f, 0.75f, 0.55f, 0.5f));
	Debris(Ground, Up, 14, TWVfx_Tint(ETWSurface::Stone));
	Decal(TEXT("MI_Decal_Scorch"), Ground, Up, FMath::Min(Radius * 0.7f, 260.0f), Hit.GetComponent());
}

void ATWVfx::Decal(const TCHAR* Material, const FVector& At, const FVector& Normal, float Size, UPrimitiveComponent* On)
{
	// 動く物に貼ると置き去りになるので、動かない建物だけに付ける
	if (Material == nullptr || (On != nullptr && (On->GetCollisionObjectType() != TWChannel::Static || On->Mobility == EComponentMobility::Movable)))
	{
		return;
	}
	const FName Key(Material);
	int32 Index = DecalNames.IndexOfByKey(Key);
	if (Index == INDEX_NONE)
	{
		Index = DecalNames.Add(Key);
		DecalNext.Add(0);
		DecalLayers.Add(MakeLayer(TEXT("SM_FxQuad"), Material, TWVfx_MaxDecals, 0, 1));
	}
	UInstancedStaticMeshComponent* const Layer = DecalLayers.IsValidIndex(Index) ? DecalLayers[Index].Get() : nullptr;
	if (Layer == nullptr)
	{
		return;
	}
	const FVector N = Normal.GetSafeNormal(1e-8, FVector::UpVector);
	const FQuat Turn = TWVfx_Basis(N, FVector::UpVector) * FQuat(FVector::ForwardVector, Rng.Range(0.0, 2.0 * UE_DOUBLE_PI));
	const double Wide = static_cast<double>(Size);
	// 弾痕どうしが同じ高さで重なるとちらつくので、わずかにずらす
	const FVector Where = At + N * (0.4 + 0.004 * static_cast<double>(DecalNext[Index]));
	Layer->UpdateInstanceTransform(DecalNext[Index], FTransform(Turn, Where, FVector(1.0, Wide, Wide)), true, true, true);
	DecalNext[Index] = (DecalNext[Index] + 1) % TWVfx_MaxDecals;
}

// ---------------------------------------------------------------------------------------------------------------------
// 薬莢
// ---------------------------------------------------------------------------------------------------------------------

void ATWVfx::Casing(const TCHAR* Mesh, const FTransform& From, const FVector& Velocity)
{
	if (Mesh == nullptr || *Mesh == 0 || From.ContainsNaN() || Velocity.ContainsNaN())
	{
		return;
	}
	const FName Key(Mesh);
	int32 Index = CaseNames.IndexOfByKey(Key);
	if (Index == INDEX_NONE)
	{
		Index = CaseNames.Add(Key);
		CaseShown.Add(0);
		CaseLayers.Add(MakeLayer(Mesh, nullptr, TWVfx_MaxCases, 0, 0));
	}
	if (!CaseLayers.IsValidIndex(Index) || CaseLayers[Index] == nullptr)
	{
		return;
	}
	if (Cases.Num() >= TWVfx_MaxCases)
	{
		int32 Oldest = 0;
		for (int32 I = 1; I < Cases.Num(); ++I)
		{
			if (Cases[I].Age > Cases[Oldest].Age)
			{
				Oldest = I;
			}
		}
		Cases.RemoveAtSwap(Oldest, 1, EAllowShrinking::No);
	}
	FCase& Case = Cases.AddDefaulted_GetRef();
	Case.P = From.GetLocation();
	Case.From = Case.P;
	Case.Q = From.GetRotation();
	Case.V = Velocity + FVector(Rng.Range(-18.0, 18.0), Rng.Range(-18.0, 18.0), Rng.Range(-12.0, 25.0));
	Case.W = Scatter(Case.Q.GetRightVector(), 0.6) * Rng.Range(14.0, 34.0);
	Case.Mesh = Index;
	bCasesDirty = true;
}

void ATWVfx::Bounce(FCase& Case, const FVector& At, const FVector& Normal, bool bMoving)
{
	const FVector N = Normal.GetSafeNormal(1e-8, FVector::UpVector);
	const double Into = -FVector::DotProduct(Case.V, N);
	Case.P = At + N * 0.2;
	Case.From = Case.P;
	if (Into > 0.0)
	{
		const FVector Slide = Case.V + N * Into;
		Case.V = Slide * 0.55 + N * (Into * Rng.Range(0.28, 0.42));
		Case.W = Scatter(FVector::CrossProduct(N, Slide), 0.8) * FMath::Min(30.0, Slide.Size() * 0.12 + Into * 0.05);
	}
	++Case.Bounces;
	if (Case.Bounces <= 2 && Into > 60.0)
	{
		const UTWRegistry* const Registry = UTWRegistry::Get(this);
		if (UTWSfx* const Audio = Registry != nullptr ? Registry->Sfx() : nullptr)
		{
			// 散弾の空薬莢は紙と樹脂なので音が違う
			const FString Name = CaseNames.IsValidIndex(Case.Mesh) ? CaseNames[Case.Mesh].ToString() : FString();
			const bool bHull = Name.Contains(TEXT("12")) || Name.Contains(TEXT("Hull")) || Name.Contains(TEXT("S12"));
			Audio->Play(bHull ? TEXT("S_Hull") : TEXT("S_Casing"), At, static_cast<float>(FMath::Clamp(Into / 500.0, 0.12, 0.6)), 1.0f, 1200.0f);
		}
	}
	if ((N.Z > 0.5 && Case.V.SizeSquared() < 55.0 * 55.0) || Case.Bounces >= 6)
	{
		// 横倒しで止める
		Case.bRest = true;
		Case.V = FVector::ZeroVector;
		Case.Q = TWVfx_Basis(TWPlanar(Case.Q.GetForwardVector(), N, Case.Q.GetRightVector()), N);
		if (bMoving)
		{
			Case.Age = FMath::Max(Case.Age, TWVfx_CaseLife - 1.0f);  // 動く足場の上では宙に残るので早めに消す
		}
	}
}

void ATWVfx::TickCases(float Dt)
{
	if (Cases.Num() == 0 && !bCasesDirty)
	{
		return;
	}
	const UWorld* const W = GetWorld();
	const double Step = static_cast<double>(Dt);
	FCollisionObjectQueryParams Objects;
	Objects.AddObjectTypesToQuery(TWChannel::Static);
	Objects.AddObjectTypesToQuery(TWChannel::Moving);
	const FCollisionQueryParams Params(SCENE_QUERY_STAT(TWCasing), false);
	const FCollisionShape Ball = FCollisionShape::MakeSphere(static_cast<float>(TWVfx_CaseRadius));
	for (int32 I = Cases.Num() - 1; I >= 0; --I)
	{
		FCase& Case = Cases[I];
		Case.Age += Dt;
		if (Case.Age >= TWVfx_CaseLife)
		{
			Cases.RemoveAtSwap(I, 1, EAllowShrinking::No);
			bCasesDirty = true;
			continue;
		}
		if (Case.bRest)
		{
			continue;
		}
		bCasesDirty = true;
		Case.V.Z -= TWVfx_Gravity * Step;
		Case.P += Case.V * Step;
		const double Spin = Case.W.Size();
		if (Spin > 0.01)
		{
			Case.Q = FQuat(Case.W / Spin, Spin * Step) * Case.Q;
			Case.Q.Normalize();
		}
		Case.bSkip = !Case.bSkip;
		if (Case.bSkip || W == nullptr || FVector::DistSquared(Case.From, Case.P) < 1e-4)
		{
			continue;
		}
		FHitResult Hit;
		if (W->SweepSingleByObjectType(Hit, Case.From, Case.P, FQuat::Identity, Objects, Ball, Params))
		{
			const UPrimitiveComponent* const On = Hit.GetComponent();
			const FVector Normal = Hit.bStartPenetrating ? FVector(Hit.Normal) : FVector(Hit.ImpactNormal);
			const FVector Where = Hit.bStartPenetrating ? Case.From + Normal * static_cast<double>(Hit.PenetrationDepth) : FVector(Hit.Location);
			Bounce(Case, Where, Normal, On != nullptr && On->Mobility == EComponentMobility::Movable);
		}
		else
		{
			Case.From = Case.P;
		}
	}
	if (!bCasesDirty)
	{
		return;
	}
	bCasesDirty = false;
	for (int32 M = 0; M < CaseLayers.Num(); ++M)
	{
		Scratch.Reset();
		for (const FCase& Case : Cases)
		{
			if (Case.Mesh == M)
			{
				Scratch.Emplace(Case.Q, Case.P, FVector::OneVector);
			}
		}
		const int32 Num = Scratch.Num();
		while (Scratch.Num() < CaseShown[M])
		{
			Scratch.Emplace(FQuat::Identity, FVector::ZeroVector, FVector::ZeroVector);
		}
		CaseShown[M] = Num;
		if (CaseLayers[M] != nullptr && Scratch.Num() > 0)
		{
			CaseLayers[M]->BatchUpdateInstancesTransforms(0, Scratch, true, true, true);
		}
	}
}
