// 手榴弾 G3 / V4: ピン → レバー → 導火の順に進む。ピンを抜かずに放した物は腰へ戻る
#include "Weapons/TWGrenade.h"

#include "CollisionQueryParams.h"
#include "Components/AudioComponent.h"
#include "Components/StaticMeshComponent.h"
#include "Core/TWDirector.h"
#include "Core/TWMover.h"
#include "Enemies/TWBolts.h"
#include "Enemies/TWEnemy.h"
#include "Engine/HitResult.h"
#include "Engine/World.h"
#include "Materials/MaterialInstanceDynamic.h"
#include "Player/TWHand.h"
#include "Player/TWPawn.h"
#include "Player/TWRig.h"
#include "Systems/TWAssets.h"
#include "Systems/TWModel.h"
#include "Systems/TWRegistry.h"
#include "Systems/TWSfx.h"
#include "Systems/TWVfx.h"
#include "TideWall.h"
#include "World/TWGimmick.h"

namespace TWGrenadeTune
{
	constexpr double PinReach = 8.0;
	constexpr double PinFree = 4.0;              // ここまで引けば抜ける (cm)
	constexpr double ThrowGain = 1.55;
	constexpr double LeverSpeed = 700.0;         // 度/s
	const FLinearColor HissColor(0.80f, 0.86f, 0.88f, 1.0f);

	constexpr double ImpactFuse = 0.25;          // 何かに当たったら、これだけで渦になる
	constexpr double Hover = 120.0;
	constexpr double RiseTime = 0.22;
	constexpr double PullSpeed = 950.0;
	constexpr double HeavySlow = 0.4;
	const FLinearColor VortexColor(0.12f, 0.95f, 0.85f, 1.0f);
}

ATWGrenade::ATWGrenade()
{
	Model = CreateDefaultSubobject<UTWModel>(TEXT("Model"));
	Model->SetupAttachment(Body);
	bLanyard = true;                             // ピンが付いている間だけ
}

void ATWGrenade::Setup(FName InId)
{
	ItemId = InId;
	Def = TWFindWeapon(ItemId);
	if (!Def)
	{
		UE_LOG(LogTideWall, Warning, TEXT("手榴弾 %s の定義がありません"), *InId.ToString());
		return;
	}
	Fuse = Def->Fuse;
	Model->Build(&Def->Model, ETWModelCollision::None);
	const int32 Core = Model->FindPart(TEXT("Glow"));
	Glow = Core != INDEX_NONE ? GlowOf(Model->PartMesh(Core)) : nullptr;
	if (Glow)
	{
		Glow->SetScalarParameterValue(TEXT("Intensity"), 0.7f);
	}
	const bool bMesh = Def->Model.Parts.Num() > 0 && *Def->Model.Parts[0].Mesh;
	SetBody(bMesh ? TWAssets::Mesh(Def->Model.Parts[0].Mesh) : nullptr, false, 0.45f);
}

FTransform ATWGrenade::PoseNow() const
{
	const UTWHand* Hand = State == ETWItemState::Held ? Main.Get() : nullptr;
	return Hand ? HeldTransform(*Hand) : GetActorTransform();
}

FVector ATWGrenade::PinPoint() const
{
	return PoseNow().TransformPosition(Model->Point(TEXT("pin_ring"), FVector(-0.9, 2.0, 2.9)));
}

void ATWGrenade::PullPin()
{
	if (!bPin || State == ETWItemState::Gone)
	{
		return;
	}
	bPin = false;
	bLanyard = false;
	if (!PinHand.IsValid())
	{
		Model->SetPartVisible(Model->FindPart(TEXT("Pin")), false);
	}
	if (UTWSfx* Sound = Sfx())
	{
		Sound->Play(TEXT("S_Grenade_Pin"), GetActorLocation(), 0.9f, 1.0f, 2000.0f);
		if (IsVortex())
		{
			Sound->Play(TEXT("S_V4_Arm"), GetActorLocation(), 0.8f, 1.0f, 2500.0f);
		}
	}
	if (Glow)
	{
		Glow->SetScalarParameterValue(TEXT("Intensity"), 2.2f);
	}
	if (UTWHand* Hand = Main.Get())
	{
		Hand->Haptic(0.6f, 0.05f);
	}
}

void ATWGrenade::Tick(float DeltaSeconds)
{
	const double Dt = DeltaSeconds;
	Super::Tick(DeltaSeconds);
	if (!Def || State == ETWItemState::Gone)
	{
		return;
	}
	const int32 Pin = Model->FindPart(TEXT("Pin"));
	const int32 Lever = Model->FindPart(TEXT("Lever"));

	if (UTWHand* Hand = State == ETWItemState::Held ? Main.Get() : nullptr)
	{
		if (bPin && Hand->Buttons().TriggerButton.bPressed)
		{
			PullPin();                           // 片手しか空いていないときの近道: 親指で弾く
		}
		else if (!bPin && Hand->Buttons().TriggerButton.bPressed && Hand->Pawn() && Hand->Pawn()->IsFlat())
		{
			Hand->Release();                     // 確認用モードには投げる腕が無い。もう一度のクリックで投げる
		}
	}
	if (UTWHand* Puller = PinHand.Get())
	{
		// 抜けたピンは引いた手に付いて行く
		const FVector At = Puller->Palm() + Puller->GetComponentQuat().RotateVector(FVector(5.0, Puller->IsRight() ? -2.06 : 2.06, 0.97));
		if (bPin)
		{
			Model->SetMotion(Pin, PinPull);
			const FTransform Palm(Puller->GetComponentQuat(), Puller->Palm());
			Puller->PinVisual(FTransform(Palm.GetRotation(), Palm.GetLocation() + PinPoint() + (GetActorTransform().TransformVectorNoScale(Model->Point(TEXT("pin_dir"), FVector::RightVector)) * PinPull) - At));
		}
		else if (Pin != INDEX_NONE)
		{
			Model->SetPartWorld(Pin, FTransform(GetActorQuat(), At));
		}
	}
	if (PullLeft >= 0.0)
	{
		TickPull(Dt);
		return;
	}
	if (bPin || (State == ETWItemState::Held && bLever))
	{
		return;                                  // 握っている間はレバーが押さえられ、導火しない。飛んだ後に拾っても止まらない
	}

	if (bLever)
	{
		LeverAngle += TWGrenadeTune::LeverSpeed * Dt;
		const double Free = Def->Model.Parts.IsValidIndex(Lever) ? Def->Model.Parts[Lever].Max : 90.0;
		Model->SetMotion(Lever, FMath::Min(LeverAngle, Free));
		if (LeverAngle >= Free)
		{
			bLever = false;
			if (Def->Model.Parts.IsValidIndex(Lever))
			{
				Model->SetPartVisible(Lever, false);
				UTWRegistry* Registry = UTWRegistry::Get(this);
				if (ATWVfx* Vfx = Registry ? Registry->Vfx() : nullptr)
				{
					const FVector Up = GetActorTransform().TransformVectorNoScale(Model->Point(TEXT("up"), FVector::UpVector));
					Vfx->Casing(Def->Model.Parts[Lever].Mesh, Model->PartWorld(Lever), GetVelocity() + Up * 240.0);
				}
			}
		}
	}
	Fuse -= Dt;
	if (IsVortex())
	{
		WatchImpact(Dt);
		if (Fuse <= 0.0)
		{
			StartPull();
		}
		return;
	}
	Hiss -= Dt;
	if (Hiss <= 0.0)
	{
		Hiss = 0.09;
		UTWRegistry* Registry = UTWRegistry::Get(this);
		if (ATWVfx* Vfx = Registry ? Registry->Vfx() : nullptr)
		{
			Vfx->Smoke(GetActorTransform().TransformPosition(Model->Point(TEXT("vent"), FVector(1.5, 0.0, 4.8))), FVector(0.0, 0.0, 60.0), 3.0f, 0.5f, 0.35f, TWGrenadeTune::HissColor);
		}
	}
	if (Fuse <= 0.0)
	{
		Explode();
	}
}

void ATWGrenade::Explode()
{
	UTWRegistry* Registry = UTWRegistry::Get(this);
	const FVector At = GetActorLocation() + FVector(0.0, 0.0, 6.0);
	Vanish();                                    // 自分の当たりで爆風を遮らないよう先に消す
	if (Registry)
	{
		Registry->Blast(At, Def->BlastRadius, Def->BlastDamage, ThrowStyle | static_cast<uint32>(ETWStyle::Blast), this, 0.25, GetTypeHash(ItemId));
	}
}

// --- 渦

void ATWGrenade::EndPlay(const EEndPlayReason::Type EndPlayReason)
{
	if (IsValid(Roar))
	{
		Roar->Stop();
	}
	Super::EndPlay(EndPlayReason);
}

/** 重力では説明できない速度の変化 = 何かに当たった */
void ATWGrenade::WatchImpact(double Dt)
{
	const FVector Here = GetActorLocation();
	const FVector V = Dt > 1.0e-4 ? (Here - Was) / Dt : WasV;
	if (State != ETWItemState::Loose)
	{
		bWas = false;
		return;
	}
	if (bWas && LooseTime > 0.05 && !WasV.IsZero() && (V - WasV).Size() > 260.0 + 2.0 * 980.0 * Dt)
	{
		Fuse = FMath::Min(Fuse, TWGrenadeTune::ImpactFuse);
	}
	WasV = bWas ? V : FVector::ZeroVector;       // 最初の 1 フレームは速度がまだ分からない
	Was = Here;
	bWas = true;
}

void ATWGrenade::StartPull()
{
	if (UTWHand* Hand = Main.Get())
	{
		Hand->Release();                         // 握ったままでは渦にならない
	}
	Freeze();
	PullLeft = Def->PullTime;
	PullFrom = GetActorLocation();
	PullAt = PullFrom;
	if (const UWorld* World = GetWorld())
	{
		// 床から 1.2 m。天井が低ければその手前まで
		FCollisionObjectQueryParams Solid;
		Solid.AddObjectTypesToQuery(TWChannel::Static);
		Solid.AddObjectTypesToQuery(TWChannel::Moving);
		const FCollisionQueryParams Params(FName(TEXT("TWVortex")), false, this);
		FHitResult Hit;
		if (World->LineTraceSingleByObjectType(Hit, PullFrom + FVector(0.0, 0.0, 4.0), PullFrom - FVector(0.0, 0.0, TWGrenadeTune::Hover), Solid, Params))
		{
			PullAt.Z = Hit.ImpactPoint.Z + TWGrenadeTune::Hover;
		}
		if (World->LineTraceSingleByObjectType(Hit, PullFrom + FVector(0.0, 0.0, 2.0), PullAt + FVector(0.0, 0.0, 14.0), Solid, Params))
		{
			PullAt.Z = FMath::Max(Hit.ImpactPoint.Z - 14.0, PullFrom.Z);
		}
	}
	if (UTWSfx* Sound = Sfx())
	{
		Roar = Sound->Loop(TEXT("S_V4_Pull_Loop"), Body, 1.0f, 6000.0f);
	}
}

void ATWGrenade::TickPull(double Dt)
{
	UTWRegistry* Registry = UTWRegistry::Get(this);
	PullLeft -= Dt;
	const double Age = Def->PullTime - PullLeft;
	const double S = FMath::Clamp(Age / TWGrenadeTune::RiseTime, 0.0, 1.0);
	const double Spin = FMath::DegreesToRadians(1080.0 * Age * (0.4 + 0.6 * Age / Def->PullTime));
	SetActorLocationAndRotation(FMath::Lerp(PullFrom, PullAt, S * (2.0 - S)), FQuat(FVector::UpVector, FMath::Fmod(Spin, 2.0 * UE_DOUBLE_PI)), false, nullptr, ETeleportType::None);
	if (Glow)
	{
		Glow->SetScalarParameterValue(TEXT("Intensity"), static_cast<float>(2.5 + 4.0 * Age / Def->PullTime));
	}
	const FVector At = GetActorLocation();
	if (Registry)
	{
		for (const TWeakObjectPtr<ATWEnemy>& Entry : Registry->Enemies())
		{
			ATWEnemy* Enemy = Entry.Get();
			if (!Enemy || !Enemy->IsAlive() || Enemy->Kind() == ETWEnemy::Lockmaster || FVector::DistSquared(Enemy->Center(), At) > FMath::Square(Def->PullRadius))
			{
				continue;
			}
			if (Enemy->IsLight())
			{
				Enemy->PullTo(At, TWGrenadeTune::PullSpeed, Dt);
			}
			else
			{
				Enemy->Slow(TWGrenadeTune::HeavySlow, 0.2);
			}
		}
	}
	if (ATWBolts* Bolts = ATWBolts::Get(this))
	{
		Bolts->Pull(At, Def->PullRadius, Dt);
	}

	Pulse -= Dt;
	ATWVfx* Vfx = Registry && Pulse <= 0.0 ? Registry->Vfx() : nullptr;
	if (Vfx)
	{
		// 外の粒が中心へ走り、傾いた輪が脈打つ
		Pulse = 0.07;
		const double Turn = 7.3 * Age;
		const FVector Tilt = FVector(0.45 * FMath::Cos(2.1 * Turn), 0.45 * FMath::Sin(2.1 * Turn), 1.0).GetSafeNormal(1.0e-8, FVector::UpVector);
		Vfx->Ring(At, Tilt, static_cast<float>(60.0 + 90.0 * Age / Def->PullTime), 0.2f, TWGrenadeTune::VortexColor);
		Vfx->Glow(At, 46.0f, 0.1f, TWGrenadeTune::VortexColor);
		for (int32 I = 0; I < 3; ++I)
		{
			const double A = Turn + 2.0 * UE_DOUBLE_PI * I / 3.0;
			const FVector Out(FMath::Cos(A), FMath::Sin(A), 0.35 * FMath::Sin(1.7 * A));
			Vfx->Sparks(At + Out * 260.0, -Out + FVector(-Out.Y, Out.X, 0.0) * 0.35, 1, 1100.0f, TWGrenadeTune::VortexColor);
		}
	}
	if (PullLeft <= 0.0)
	{
		Implode();
	}
}

/** 潰れる。投げた本人は傷つかない。倒した相手には渦の印を付ける */
void ATWGrenade::Implode()
{
	PullLeft = 0.0;
	UTWRegistry* Registry = UTWRegistry::Get(this);
	const FVector At = GetActorLocation();
	if (IsValid(Roar))
	{
		Roar->Stop();
	}
	Vanish();
	if (!Registry)
	{
		return;
	}
	const UWorld* const World = GetWorld();
	const auto Crush = [&](const FVector& Point)
	{
		FCollisionObjectQueryParams Solid;
		Solid.AddObjectTypesToQuery(TWChannel::Static);
		const FCollisionQueryParams Params(FName(TEXT("TWImplode")), false, this);
		const bool bBehind = World && World->LineTraceTestByObjectType(At, Point - (Point - At).GetSafeNormal() * 5.0, Solid, Params);
		FTWDamage Damage;
		Damage.Amount = Def->BlastDamage * (bBehind ? 0.5 : 1.0);     // 壁の裏には半分しか届かない。爆風と同じ
		Damage.Impulse = 300.0;
		Damage.WeakMul = 1.0;
		Damage.Point = Point;
		Damage.Dir = (Point - At).GetSafeNormal(1.0e-4, FVector::UpVector);
		Damage.Normal = -Damage.Dir;
		Damage.Kind = ETWDamageKind::Blast;
		Damage.Style = ThrowStyle | static_cast<uint32>(ETWStyle::Blast);
		Sign(Damage);
		Damage.bVortex = true;
		return Damage;
	};
	const double RadiusSq = FMath::Square(Def->BlastRadius);
	const TArray<TWeakObjectPtr<ATWEnemy>> Enemies = Registry->Enemies();      // 倒れた敵が名簿を書き換えるので写しを回す
	for (const TWeakObjectPtr<ATWEnemy>& Entry : Enemies)
	{
		ATWEnemy* Enemy = Entry.Get();
		if (!Enemy || !Enemy->IsAlive())
		{
			continue;
		}
		const FBox Box = Enemy->Kind() == ETWEnemy::Lockmaster ? Enemy->GetComponentsBoundingBox(false, false) : FBox(ForceInit);
		const FVector Point = Box.IsValid != 0 ? Box.GetClosestPointTo(At) : Enemy->Center();
		if (FVector::DistSquared(Point, At) < RadiusSq)
		{
			FTWDamage Damage = Crush(Point);
			Enemy->TakeShot(Damage, nullptr);
		}
	}
	const TArray<TWeakObjectPtr<ATWGimmick>> Gimmicks = Registry->Gimmicks();  // タンクや的も潰す
	for (const TWeakObjectPtr<ATWGimmick>& Entry : Gimmicks)
	{
		ATWGimmick* Gimmick = Entry.Get();
		ITWShootable* Target = Gimmick ? Cast<ITWShootable>(Gimmick) : nullptr;
		const FBox Box = Target ? Gimmick->GetComponentsBoundingBox(false, false) : FBox(ForceInit);
		if (Target && Box.IsValid != 0 && FVector::DistSquared(Box.GetClosestPointTo(At), At) < RadiusSq)
		{
			FTWDamage Damage = Crush(Box.GetClosestPointTo(At));
			Target->TakeShot(Damage, nullptr);
		}
	}
	if (ATWVfx* Vfx = Registry->Vfx())
	{
		Vfx->Glow(At, 240.0f, 0.16f, TWGrenadeTune::VortexColor);
		Vfx->Ring(At, FVector::UpVector, static_cast<float>(Def->BlastRadius), 0.4f, TWGrenadeTune::VortexColor);
		Vfx->Ring(At, FVector::ForwardVector, 170.0f, 0.28f, TWGrenadeTune::VortexColor);
		Vfx->Sparks(At, FVector::UpVector, 26, 1500.0f, TWGrenadeTune::VortexColor);
	}
	if (UTWSfx* Sound = Sfx())
	{
		Sound->Play(TEXT("S_V4_Implode"), At, 1.0f, 1.0f, 16000.0f);
	}
	Registry->Noise(At, 3000.0);
}

void ATWGrenade::OnReleased(UTWHand& Hand)
{
	if (UTWHand* Puller = PinHand.Get())
	{
		if (bPin)
		{
			Puller->Release();
		}
	}
	if (bPin)
	{
		return;                                  // 腰へ戻すか、足元に落ちて紐で戻る
	}
	const ATWPawn* Pawn = Hand.Pawn();
	ThrowStyle = Pawn ? Pawn->StyleNow() : 0u;
	const FVector Carry = Pawn ? Pawn->Mover().Velocity : FVector::ZeroVector;
	bWas = false;
	if (Pawn && Pawn->IsFlat())
	{
		Drop(Hand.GetComponentQuat().RotateVector(FVector(1500.0, 0.0, 330.0)) + Carry, FVector(0.0, 6.0, 0.0));     // 確認用モード: 見ている方へ山なりに
		return;
	}
	Drop((Hand.HandVelocity() - Carry) * TWGrenadeTune::ThrowGain + Carry, Hand.Tracker().AngularVelocity());
}

void ATWGrenade::OnExpired()
{
	if (!bPin && IsVortex())
	{
		Vanish();
		return;
	}
	if (!bPin)
	{
		Explode();                               // 世界の外へ落ちても数え終わったことにする
		return;
	}
	Super::OnExpired();
}

// --- ピン

bool ATWGrenade::QueryGrab(const UTWHand& Hand, FTWGrabQuery& Out) const
{
	if (PullLeft >= 0.0)
	{
		return false;                            // 渦はもう掴めない
	}
	if (State == ETWItemState::Held && Main.Get() != &Hand && Def)
	{
		if (!bPin || PinHand.IsValid())
		{
			return false;                        // 抜いた後の持ち替えはレバーを放すことになる
		}
		const FVector At = PinPoint();
		const double D = FVector::Dist(Hand.Palm(), At);
		if (D > TWGrenadeTune::PinReach + 3.0)
		{
			return false;
		}
		Out.Point = 1;
		Out.Score = D;
		Out.At = At;
		return true;
	}
	return Super::QueryGrab(Hand, Out);
}

bool ATWGrenade::BeginGrab(UTWHand& Hand, int32 Point)
{
	if (Point != 1)
	{
		if (!Super::BeginGrab(Hand, Point))
		{
			return false;
		}
		UTWRig* const Rig = SinceDraw() <= 0.0 ? FindRig() : nullptr;
		if (Rig)
		{
			Rig->AddReserve(ItemId, 0);          // 袋から取り出した。残りがあれば次の 1 個が出てくる
		}
		return true;
	}
	if (!bPin || PinHand.IsValid() || State != ETWItemState::Held || Main.Get() == &Hand)
	{
		return false;
	}
	PinHand = &Hand;
	PinStart = PoseNow().InverseTransformPosition(Hand.Palm());
	PinPull = 0.0;
	Hand.SetPose(ETWHandPose::Pinch);
	Hand.Haptic(0.25f, 0.02f);
	return true;
}

void ATWGrenade::TickGrab(UTWHand& Hand, int32 Point, float Dt)
{
	if (Point != 1)
	{
		Super::TickGrab(Hand, Point, Dt);
		return;
	}
	if (PinHand.Get() == &Hand && bPin)
	{
		PinPull = FVector::Dist(PoseNow().InverseTransformPosition(Hand.Palm()), PinStart);
		if (PinPull >= TWGrenadeTune::PinFree)
		{
			PullPin();
			Hand.Haptic(0.7f, 0.04f);
		}
	}
}

void ATWGrenade::EndGrab(UTWHand& Hand, int32 Point)
{
	if (PinHand.Get() == &Hand)
	{
		PinHand.Reset();
		PinPull = 0.0;
		Hand.SetPose(ETWHandPose::Free);
		const int32 Pin = Model->FindPart(TEXT("Pin"));
		if (bPin)
		{
			Model->SetMotion(Pin, 0.0);
		}
		else
		{
			Model->SetPartVisible(Pin, false);   // 抜いたピンは捨てる
		}
		return;
	}
	Super::EndGrab(Hand, Point);
}
