// ナイフと刀の斬り・突き・投げ・弾き。刃の通り道を掃引して、速い振りでもすり抜けさせない
#include "Weapons/TWBlade.h"

#include "CollisionQueryParams.h"
#include "CollisionShape.h"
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
#include "Systems/TWAssets.h"
#include "Systems/TWModel.h"
#include "Systems/TWRegistry.h"
#include "Systems/TWSfx.h"
#include "Systems/TWVfx.h"
#include "TideWall.h"

namespace TWBladeTune
{
	constexpr double SameTarget = 0.24;          // 同じ相手に続けて入る間隔 (s)
	constexpr double WallGap = 0.35;
	constexpr double ThrowFrom = 350.0;
	constexpr double ThrowGain = 2.1;            // 腕だけの投げは実際より遅く出るので補う
	constexpr double ThrowMin = 1200.0;
	constexpr double ThrowMax = 2800.0;
	constexpr double TurnLength = 420.0;         // 1 回転で進む距離
	constexpr double AssistDeg = 6.0;
	constexpr double AssistRange = 4000.0;
	constexpr double StuckTime = 4.0;
	constexpr double MaxFlight = 2.6;

	constexpr double HitHold = 0.07;             // 斬り倒した敵を止めて見せる秒
	constexpr double ParryMove = 150.0;          // これより速く動く刃は、広い範囲の弾を弾く (cm/s)
	constexpr double ParryKnife = 20.0;
	constexpr double ParrySword = 35.0;
	constexpr double ParryStill = 12.0;          // 構えているだけでも、刃に当たった弾は返る

	constexpr double SwordLength = 35.0;         // 切先がこれより遠ければ刀として扱う
	constexpr double GripReach = 13.0;
	constexpr double TwoHandPower = 1.2;
	constexpr double TwoHandPull = 0.7;          // 両手を結ぶ線へどれだけ倣うか。柄は短く、そのままでは手の震えが拡大する
	constexpr int32 MaxStored = 3;

	constexpr double WaveSpeed = 2600.0;
	constexpr double WaveReach = 1400.0;
	constexpr double WaveHalf = 80.0;            // 半幅
	constexpr double WaveDamage = 60.0;
	constexpr double WaveSeek = 14.0;            // 度
	constexpr int32 WaveLanes = 5;

	constexpr double FlatSwing = 0.24;           // 確認用モードの一振りの秒数
	const FLinearColor EdgeColor(0.12f, 0.95f, 0.85f, 0.85f);
	const FLinearColor SteelColor(0.75f, 0.85f, 0.9f, 0.35f);
}

namespace
{
	/** 当たって反応する相手か。アクターかコンポーネントのどちらかが実装している */
	bool TWBlade_IsTarget(const FHitResult& Hit)
	{
		return Cast<ITWShootable>(Hit.GetActor()) != nullptr || Cast<ITWShootable>(Hit.GetComponent()) != nullptr;
	}
}

ATWBlade::ATWBlade()
{
	Model = CreateDefaultSubobject<UTWModel>(TEXT("Model"));
	Model->SetupAttachment(Body);
	bLanyard = true;
}

void ATWBlade::Setup(FName Id)
{
	ItemId = Id;
	Def = TWFindWeapon(Id);
	if (!Def)
	{
		UE_LOG(LogTideWall, Warning, TEXT("刃物 %s の定義がありません"), *Id.ToString());
		return;
	}
	Model->Build(&Def->Model, ETWModelCollision::None);
	Length = DefPoint(TEXT("tip"), FVector(4.0, 0.0, 14.0)).Size();
	bSword = Length > TWBladeTune::SwordLength;
	const int32 Line = Model->FindPart(TEXT("Glow"));
	Glow = Line != INDEX_NONE ? GlowOf(Model->PartMesh(Line)) : nullptr;
	TickLook(0.0);
	const bool bMesh = Def->Model.Parts.Num() > 0 && *Def->Model.Parts[0].Mesh;
	SetBody(bMesh ? TWAssets::Mesh(Def->Model.Parts[0].Mesh) : nullptr, false, 0.4f);
}

FVector ATWBlade::DefPoint(const TCHAR* Name, const FVector& Fallback) const
{
	FVector Out = Fallback;
	return Def && Def->Model.FindPoint(Name, Out) ? Out : Fallback;
}

uint32 ATWBlade::PlayerStyle() const
{
	const UTWRegistry* Registry = UTWRegistry::Get(this);
	const ATWPawn* Player = Registry ? Registry->Player.Get() : nullptr;
	return Player ? Player->StyleNow() : 0u;
}

void ATWBlade::Tick(float DeltaSeconds)
{
	const double Dt = DeltaSeconds;
	for (FCut& Cut : Cuts)
	{
		Cut.Left -= Dt;
	}
	Cuts.RemoveAll([](const FCut& Cut) { return Cut.Left <= 0.0; });
	WallCooldown = FMath::Max(WallCooldown - Dt, 0.0);
	if (Def)
	{
		UpdateAim(Dt);
	}
	Super::Tick(DeltaSeconds);
	if (!Def || State == ETWItemState::Gone)
	{
		return;
	}
	PinOff();
	TickWaves(Dt);
	TickLook(Dt);
	if (State == ETWItemState::Held)
	{
		Sweep(Dt);
	}
	else if (State == ETWItemState::Flying && bThrown && !IsReturning())
	{
		Fly(Dt);
	}
}

void ATWBlade::OnGrabbed(UTWHand& Hand)
{
	Hand.SetPose(ETWHandPose::Fist);
	PrevEdge.Reset();
	Tip.Reset();
	bThrown = false;
	bSwinging = false;
	ReturnDelay = 1.1;
	Full.Reset();
	SwingT = -1.0;
	AimAlpha = 0.0;
	UTWSfx* Sound = bSword ? Sfx() : nullptr;
	if (Sound && SinceDraw() <= 0.0)
	{
		Sound->Play(TEXT("S_T1_Draw"), Hand.Palm(), 0.8f, 1.0f, 2500.0f);
		Hand.Haptic(0.7f, 0.09f);
	}
}

void ATWBlade::EndPlay(const EEndPlayReason::Type EndPlayReason)
{
	if (IsValid(Hum))
	{
		Hum->Stop();
	}
	Super::EndPlay(EndPlayReason);
}

// --- 両手持ちと構え

bool ATWBlade::QueryGrab(const UTWHand& Hand, FTWGrabQuery& Out) const
{
	const UTWHand* Holder = State == ETWItemState::Held ? Main.Get() : nullptr;
	if (!bSword || !Holder || Holder == &Hand)
	{
		return Super::QueryGrab(Hand, Out);
	}
	// 刀はもう一方の手で柄の下側を持てる。主の手を離せば、そのまま持ち替えになる
	const FVector At = HeldTransform(*Holder).TransformPosition(DefPoint(TEXT("support"), FVector(-3.4, 0.0, -10.5)));
	const double D = FVector::Dist(Hand.Palm(), At);
	if (Off.IsValid() || D > TWBladeTune::GripReach)
	{
		return false;
	}
	Out.Point = 1;
	Out.Score = D;
	Out.At = At;
	return true;
}

bool ATWBlade::BeginGrab(UTWHand& Hand, int32 Point)
{
	if (Point != 1)
	{
		return Super::BeginGrab(Hand, Point);
	}
	if (!bSword || State != ETWItemState::Held || Off.IsValid() || Main.Get() == &Hand)
	{
		return false;
	}
	Off = &Hand;
	Hand.SetPose(ETWHandPose::Fist);
	Hand.Haptic(0.35f, 0.03f);
	return true;
}

void ATWBlade::TickGrab(UTWHand& Hand, int32 Point, float Dt)
{
	if (Point != 1)
	{
		Super::TickGrab(Hand, Point, Dt);
	}
}

void ATWBlade::EndGrab(UTWHand& Hand, int32 Point)
{
	if (Off.Get() == &Hand)
	{
		Off.Reset();
		Hand.SetPose(ETWHandPose::Free);
		return;
	}
	UTWHand* Next = Main.Get() == &Hand ? Off.Get() : nullptr;
	Off.Reset();
	if (Next)
	{
		// 残った手がそのまま主の手になる
		Next->Forget();
		if (Next->Grab(this, 0))
		{
			return;
		}
	}
	Super::EndGrab(Hand, Point);
}

void ATWBlade::UpdateAim(double Dt)
{
	const UTWHand* Hand = State == ETWItemState::Held ? Main.Get() : nullptr;
	const UTWHand* Second = Hand ? Off.Get() : nullptr;
	bool bValid = false;
	if (Second)
	{
		const FQuat Own = Hand->GetComponentQuat();
		const FQuat Aim = TWTwoHandAim(Hand->Palm(), Own, Second->Palm(), DefPoint(TEXT("support"), FVector(-3.4, 0.0, -10.5)), 80.0, bValid);
		if (bValid)
		{
			AimOffset = FQuat::Slerp(FQuat::Identity, (Own.Inverse() * Aim).GetNormalized(), TWBladeTune::TwoHandPull).GetNormalized();
		}
	}
	AimAlpha = FMath::Clamp(AimAlpha + (bValid ? Dt : -Dt) / 0.1, 0.0, 1.0);

	// 確認用モードには振る腕が無い。左クリックで左右交互に薙ぐ
	const ATWPawn* Pawn = Hand ? Hand->Pawn() : nullptr;
	if (SwingT >= 0.0)
	{
		SwingT = Hand ? SwingT + Dt / TWBladeTune::FlatSwing : -1.0;
		if (SwingT > 1.0)
		{
			SwingT = -1.0;
			PrevEdge.Reset();
			Tip.Reset();
			Full.Reset();
		}
	}
	else if (Pawn && Pawn->IsFlat() && !Pawn->IsDead() && Hand->Buttons().TriggerButton.bPressed)
	{
		SwingT = 0.0;
		SwingSide = -SwingSide;
		PrevEdge.Reset();                        // 構えから振り始めの位置へ飛ぶ分は斬らない
		Tip.Reset();
		Full.Reset();
	}
}

FTransform ATWBlade::HeldTransform(const UTWHand& Hand) const
{
	const FTransform Free = Super::HeldTransform(Hand);
	if (SwingT >= 0.0)
	{
		// 目の前を水平に近い弧で掃く。刃は常に進む向き
		const FQuat View = Hand.GetComponentQuat();
		const double S = SwingT * SwingT * (3.0 - 2.0 * SwingT);
		const FQuat Tilt(FVector::ForwardVector, FMath::DegreesToRadians(24.0 * SwingSide));
		const FQuat Turn(FVector::UpVector, FMath::DegreesToRadians((80.0 - 160.0 * S) * SwingSide));
		const FVector Out = View.RotateVector((Tilt * Turn).RotateVector(FVector::ForwardVector));
		const FVector Way = View.RotateVector((Tilt * Turn).RotateVector(FVector(0.0, -SwingSide, 0.0)));
		const FVector Blade = DefPoint(TEXT("blade_dir"), FVector::UpVector).GetSafeNormal(1.0e-8, FVector::UpVector);
		const FVector Edge = TWPlanar(DefPoint(TEXT("edge_dir"), FVector::ForwardVector), Blade, FVector::RightVector);
		const FVector Pivot = Free.GetLocation() + View.RotateVector(FVector(-32.0, -10.0, 4.0));
		return FTransform(AlignAxes(Blade, Edge, Out, Way), Pivot + Out * 42.0);
	}
	if (AimAlpha <= 0.0)
	{
		return Free;
	}
	const double S = AimAlpha * AimAlpha * (3.0 - 2.0 * AimAlpha);
	return FTransform(Free.GetRotation() * FQuat::Slerp(FQuat::Identity, AimOffset, S), Free.GetLocation());
}

void ATWBlade::PinOff()
{
	UTWHand* Hand = State == ETWItemState::Held ? Off.Get() : nullptr;
	if (Hand)
	{
		Hand->PinVisual(FTransform(FQuat::Identity, DefPoint(TEXT("support"), FVector(-3.4, 0.0, -10.5))) * GetActorTransform());
	}
}

void ATWBlade::FollowHand()
{
	if (Def)
	{
		UpdateAim(0.0);
	}
	Super::FollowHand();
	PinOff();
}

// --- 刃の光と波

void ATWBlade::Store(int32 Count)
{
	if (!bSword || Count <= 0)
	{
		return;
	}
	Stored = FMath::Min(Stored + Count, TWBladeTune::MaxStored);
	Shine = 1.0;
}

void ATWBlade::TickLook(double Dt)
{
	if (!bSword)
	{
		return;
	}
	Shine = FMath::Max(Shine - Dt / 0.4, 0.0);
	const auto Send = [this](const TCHAR* Name, float& Last, double Want)
	{
		const float Value = static_cast<float>(Want);
		if (Glow && FMath::Abs(Value - Last) > 0.01f)
		{
			Last = Value;
			Glow->SetScalarParameterValue(Name, Value);
		}
	};
	// 刃文の光は 3 節。溜まった数だけ根元から灯る。空でも抜いていれば薄く光る
	Send(TEXT("Fill"), GlowFill, static_cast<double>(Stored) / TWBladeTune::MaxStored);
	Send(TEXT("Intensity"), GlowPower, (State == ETWItemState::Holstered ? 0.8 : 1.6) + 0.35 * Stored + 2.6 * Shine);

	const bool bOut = State == ETWItemState::Held || State == ETWItemState::Flying;
	if (bOut && !Hum)
	{
		if (UTWSfx* Sound = Dt > 0.0 ? Sfx() : nullptr)
		{
			Hum = Sound->Loop(TEXT("S_T1_Hum_Loop"), Body, 0.2f, 900.0f);
		}
	}
	else if (Hum && bOut != Hum->IsPlaying())
	{
		UTWSfx* Sound = Sfx();
		if (bOut && Sound)
		{
			Sound->Replay(*Hum);
		}
		else
		{
			Hum->Stop();
		}
	}
	if (Hum && bOut)
	{
		Hum->SetVolumeMultiplier(static_cast<float>(0.16 + 0.07 * Stored + 0.3 * Shine));
	}
}

/** 刃に触れそうな敵弾を、見ている方の敵へ返す */
void ATWBlade::Parry(const FVector& Root, const FVector& TipNow, double Speed, UTWHand& Hand)
{
	ATWBolts* Bolts = ATWBolts::Get(this);
	const ATWPawn* Pawn = Hand.Pawn();
	if (!Bolts || !Pawn || Pawn->IsDead())
	{
		return;
	}
	const double Radius = Speed > TWBladeTune::ParryMove ? (bSword ? TWBladeTune::ParrySword : TWBladeTune::ParryKnife) : TWBladeTune::ParryStill;
	// 速い振りは 1 フレームで大きく動く。間を埋めて調べ、弾とすれ違わせない
	const int32 Steps = FMath::Clamp(FMath::CeilToInt32(FVector::Dist(TipWas, TipNow) / (1.6 * Radius)), 1, 4);
	const FVector View = Pawn->HeadRotation().Vector();
	int32 Count = 0;
	for (int32 I = 1; I <= Steps; ++I)
	{
		const double S = static_cast<double>(I) / Steps;
		Count += Bolts->Deflect(FMath::Lerp(RootWas, Root, S), FMath::Lerp(TipWas, TipNow, S), Radius, View, this);
	}
	if (Count > 0)
	{
		Store(Count);
		Full.Touch();
		Hand.Haptic(1.0f, 0.06f);
		if (UTWHand* Second = Off.Get())
		{
			Second->Haptic(0.9f, 0.06f);
		}
	}
}

/** 溜めた光を 1 つ使い、振り抜いた面に広がる三日月を飛ばす */
void ATWBlade::Release(const FVector& Root, const ATWPawn& Pawn)
{
	FWave* Free = nullptr;
	for (FWave& One : Waves)
	{
		Free = One.Left <= 0.0 ? &One : Free;
	}
	const UTWRegistry* Registry = UTWRegistry::Get(this);
	if (!Free || !Registry)
	{
		return;
	}
	--Stored;
	Shine = 1.0;
	// 振りの真ん中で刃が指した向き。見ている方と近ければ視線に寄せ、近くに敵がいればそちらへ
	const FVector View = Pawn.HeadRotation().Vector();
	FVector Dir = Full.Forward;
	if (FVector::DotProduct(Dir, View) > 0.6)
	{
		Dir = FMath::Lerp(Dir, View, 0.65).GetSafeNormal(1.0e-8, View);
	}
	double Best = FMath::Cos(FMath::DegreesToRadians(TWBladeTune::WaveSeek));
	const FVector Straight = Dir;
	for (const TWeakObjectPtr<ATWEnemy>& Entry : Registry->Enemies())
	{
		const ATWEnemy* Enemy = Entry.Get();
		const FVector To = Enemy ? Enemy->Center() - Root : FVector::ZeroVector;
		const double D = To.Size();
		if (Enemy && Enemy->IsAlive() && D > 30.0 && D < TWBladeTune::WaveReach && FVector::DotProduct(To / D, Straight) > Best)
		{
			Best = FVector::DotProduct(To / D, Straight);
			Dir = To / D;
		}
	}
	*Free = FWave();
	Free->Dir = Dir;
	Free->Side = FVector::CrossProduct(Full.Axis, Dir).GetSafeNormal(1.0e-8, FVector::RightVector);
	Free->P = Root + Dir * 20.0;
	Free->Left = TWBladeTune::WaveReach;
	Free->Style = Pawn.StyleNow() | static_cast<uint32>(ETWStyle::Blade);
	Free->SinceDraw = SinceDraw();
	if (UTWSfx* Sound = Sfx())
	{
		Sound->Play(TEXT("S_T1_Wave"), Root, 1.0f, 1.0f, 6000.0f);
	}
	if (UTWHand* Hand = Main.Get())
	{
		Hand->Haptic(0.9f, 0.1f);
	}
}

void ATWBlade::TickWaves(double Dt)
{
	UWorld* World = GetWorld();
	UTWRegistry* Registry = UTWRegistry::Get(this);
	if (!World || !Registry || !(Dt > 0.0))
	{
		return;
	}
	ATWVfx* Vfx = Registry->Vfx();
	for (FWave& Wave : Waves)
	{
		if (Wave.Left <= 0.0)
		{
			continue;
		}
		FCollisionObjectQueryParams Objects;
		Objects.AddObjectTypesToQuery(TWChannel::Static);
		Objects.AddObjectTypesToQuery(TWChannel::Moving);
		Objects.AddObjectTypesToQuery(TWChannel::Enemy);
		FCollisionQueryParams Params(FName(TEXT("TWWave")), false, this);
		Params.AddIgnoredActor(Registry->Player.Get());
		for (int32 I = 0; I < Wave.Num; ++I)
		{
			Params.AddIgnoredActor(Wave.Hit[I].Get());       // 同じ相手は 1 度だけ。体は抜けていく
		}
		const double Step = FMath::Min(TWBladeTune::WaveSpeed * Dt, Wave.Left);
		const double Half = TWBladeTune::WaveHalf * FMath::Clamp(0.4 + Wave.Gone / 350.0, 0.0, 1.0);
		const int32 Middle = TWBladeTune::WaveLanes / 2;
		for (int32 Lane = 0; Lane < TWBladeTune::WaveLanes; ++Lane)
		{
			if ((Wave.Shut & (1u << Lane)) != 0)
			{
				continue;
			}
			const FVector From = Wave.P + Wave.Side * (Half * 0.85 * (Lane - Middle) / Middle);
			// 1 フレームで重なった 2 体を抜けるよう、当たった相手を外して続きを調べる
			for (int32 Try = 0; Try < 3; ++Try)
			{
				FHitResult Hit;
				if (!World->SweepSingleByObjectType(Hit, From, From + Wave.Dir * Step, FQuat::Identity, Objects, FCollisionShape::MakeSphere(14.0f), Params))
				{
					break;
				}
				FTWDamage Damage;
				Damage.Point = Hit.ImpactPoint;
				Damage.Dir = Wave.Dir;
				Damage.Normal = Hit.ImpactNormal;
				Damage.Kind = ETWDamageKind::Blade;
				AActor* Struck = Hit.GetActor();
				if (!Struck || !TWBlade_IsTarget(Hit))
				{
					Wave.Shut |= 1u << Lane;
					if (Lane == Middle)
					{
						Registry->DealShot(Hit, Damage);        // 壁には斬り跡だけ
					}
					break;
				}
				Params.AddIgnoredActor(Struck);
				if (Wave.Num < FWave::MaxHit)
				{
					Wave.Hit[Wave.Num++] = Struck;
				}
				Damage.Amount = TWBladeTune::WaveDamage;
				Damage.Impulse = 420.0;
				Damage.WeakMul = 1.6;
				Damage.Style = Wave.Style;
				Sign(Damage);
				Damage.SinceDraw = Wave.SinceDraw;
				Registry->DealShot(Hit, Damage);
				if (Damage.bKilled)
				{
					Store(1);
					Registry->HitStop(Cast<ATWEnemy>(Struck), TWBladeTune::HitHold);
				}
			}
		}
		const FVector Was = Wave.P;
		Wave.P += Wave.Dir * Step;
		Wave.Gone += Step;
		Wave.Left -= Step;
		int32 Closed = 0;
		for (int32 Lane = 0; Lane < TWBladeTune::WaveLanes; ++Lane)
		{
			Closed += (Wave.Shut >> Lane) & 1u;
		}
		if ((Wave.Shut & (1u << Middle)) != 0 || Closed >= 3)
		{
			Wave.Left = 0.0;
		}
		if (Vfx)
		{
			// 三日月: 中ほどが先に立ち、両端は遅れて細る
			const float Fade = static_cast<float>(FMath::Clamp(Wave.Left / 300.0, 0.25, 1.0));
			const FLinearColor Color = TWBladeTune::EdgeColor.CopyWithNewOpacity(Fade);
			constexpr int32 Cuts6 = 6;
			FVector LastTail;
			FVector LastEdge;
			for (int32 I = 0; I <= Cuts6; ++I)
			{
				const double U = 2.0 * I / Cuts6 - 1.0;
				const FVector Edge = Wave.P + Wave.Side * (Half * U) - Wave.Dir * (42.0 * U * U);
				const FVector Tail = Edge - Wave.Dir * (6.0 + 34.0 * (1.0 - U * U));
				if (I > 0)
				{
					Vfx->Trail(LastTail, LastEdge, Tail, Edge, Color, 0.05f);
				}
				LastTail = Tail;
				LastEdge = Edge;
			}
			if (Wave.Left <= 0.0)
			{
				Vfx->Ring(Wave.P, Wave.Dir, 60.0f, 0.22f, TWBladeTune::EdgeColor);
				Vfx->Sparks(Was, -Wave.Dir, 8, 700.0f, TWBladeTune::EdgeColor);
			}
		}
	}
}

/** 前フレームからの刃の通り道に触れた物を斬る */
void ATWBlade::Sweep(double Dt)
{
	UWorld* World = GetWorld();
	UTWRegistry* Registry = UTWRegistry::Get(this);
	UTWHand* Hand = Main.Get();
	if (!World || !Registry || !Hand)
	{
		return;
	}
	if (Hand->IsMotionCut())
	{
		PrevEdge.Reset();                        // 1 段回った・瞬間移動した分は振りに数えない
		Tip.Reset();
		Full.Reset();
	}
	const FTransform Now = GetActorTransform();
	const FVector TipLocal = DefPoint(TEXT("tip"), FVector(4.0, 0.0, 14.0));
	const FVector BladeDir = Now.TransformVectorNoScale(DefPoint(TEXT("blade_dir"), FVector::UpVector));
	const FVector EdgeDir = Now.TransformVectorNoScale(DefPoint(TEXT("edge_dir"), FVector::ForwardVector));
	Tip.Push(Dt, Now.TransformPosition(TipLocal), Now.GetRotation());

	const int32 Num = Def->Edge.Num() + 1;       // 最後の 1 点は切っ先
	const bool bFirst = PrevEdge.Num() != Num;
	if (bFirst)
	{
		PrevEdge.SetNum(Num);
	}
	const ATWPawn* Pawn = Hand->Pawn();
	const FVector Carry = Pawn ? Pawn->Mover().Velocity : FVector::ZeroVector;
	const FVector Velocity = Tip.Velocity(0.06);
	const FVector Swing = Tip.Count >= 2 ? Velocity - Carry : FVector::ZeroVector;     // 走りながら抜いた瞬間を振りと間違えない
	const double Speed = Swing.Size();
	const FVector Root = Now.TransformPosition(Def->Edge.Num() > 0 ? Def->Edge[0] : TipLocal * 0.3);
	const FVector TipNow = Now.TransformPosition(TipLocal);
	if (bFirst)
	{
		RootWas = Root;
		TipWas = TipNow;
	}
	Parry(Root, TipNow, Speed, *Hand);
	if (ATWVfx* Vfx = Speed > 520.0 ? Registry->Vfx() : nullptr)
	{
		Vfx->Trail(RootWas, TipWas, Root, TipNow, bSword ? TWBladeTune::EdgeColor : TWBladeTune::SteelColor, bSword ? 0.16f : 0.09f);
	}
	if (Speed > 460.0 && !bSwinging)
	{
		bSwinging = true;
		if (UTWSfx* Sound = Sfx())
		{
			Sound->Play(bSword ? TEXT("S_T1_Swing") : TEXT("S_Knife_Swing"), Now.GetLocation(), static_cast<float>(FMath::Clamp(Speed / 1400.0, 0.25, 0.7)), 1.0f, 1500.0f);
		}
	}
	else if (Speed < 220.0)
	{
		bSwinging = false;
	}

	FCollisionObjectQueryParams Objects;
	Objects.AddObjectTypesToQuery(TWChannel::Static);
	Objects.AddObjectTypesToQuery(TWChannel::Moving);
	Objects.AddObjectTypesToQuery(TWChannel::Enemy);
	FCollisionQueryParams Params(FName(TEXT("TWBlade")), false, this);
	if (Pawn)
	{
		Params.AddIgnoredActor(Pawn);
	}
	const bool bLive = !bFirst && Pawn && !Pawn->IsDead() && FMath::Max(Speed, Velocity.Size()) > 215.0;
	bool bWall = false;
	FHitResult Wall;
	bool bDone = false;
	for (int32 Index = 0; Index < Num; ++Index)
	{
		const FVector At = Now.TransformPosition(Def->Edge.IsValidIndex(Index) ? Def->Edge[Index] : TipLocal);
		const FVector From = PrevEdge[Index];
		PrevEdge[Index] = At;
		FHitResult Hit;
		if (!bLive || bDone || !World->SweepSingleByObjectType(Hit, From, At, FQuat::Identity, Objects, FCollisionShape::MakeSphere(2.0f), Params))
		{
			continue;
		}
		AActor* Struck = Hit.GetActor();
		if (!TWBlade_IsTarget(Hit))
		{
			if (!bWall)
			{
				bWall = true;
				Wall = Hit;
			}
			continue;
		}
		if (Cuts.ContainsByPredicate([Struck](const FCut& Cut) { return Cut.Who.Get() == Struck; }))
		{
			continue;
		}
		// 体ごと飛び込んだ速さも刃に乗る
		double Power = 0.0;
		const ETWBladeHit Kind = TWClassifyBlade(Velocity, BladeDir, EdgeDir, Power);
		if (Kind == ETWBladeHit::None)
		{
			continue;
		}
		FTWDamage Damage;
		Damage.Amount = Def->BladeDamage * FMath::Max(Power, 0.5) * (IsTwoHanded() ? TWBladeTune::TwoHandPower : 1.0);
		Damage.Impulse = 180.0;
		Damage.WeakMul = 2.0;
		Damage.Point = Hit.ImpactPoint;
		Damage.Dir = Velocity.GetSafeNormal(1.0e-8, BladeDir);
		Damage.Normal = Hit.ImpactNormal;
		Damage.Kind = ETWDamageKind::Blade;
		Damage.Style = Pawn->StyleNow() | static_cast<uint32>(ETWStyle::Blade);
		Sign(Damage);
		Registry->DealShot(Hit, Damage);
		Full.Touch();
		if (Damage.bKilled)
		{
			Store(1);
			Registry->HitStop(Cast<ATWEnemy>(Struck), TWBladeTune::HitHold);
		}
		FCut Fresh;
		Fresh.Who = Struck;
		Fresh.Left = TWBladeTune::SameTarget;
		Cuts.Add(Fresh);
		bDone = true;
		Hand->Haptic(Damage.bKilled ? 1.0f : 0.85f, Kind == ETWBladeHit::Stab ? 0.09f : 0.06f);
		if (UTWHand* Second = Off.Get())
		{
			Second->Haptic(Damage.bKilled ? 1.0f : 0.8f, 0.06f);
		}
		if (UTWSfx* Sound = Sfx())
		{
			Sound->Play(bSword ? TEXT("S_T1_Hit") : TEXT("S_Knife_Hit"), Damage.Point, 0.9f, Kind == ETWBladeHit::Stab ? 0.85f : 1.05f, 3000.0f);
		}
	}

	if (bWall && !bDone && WallCooldown <= 0.0)
	{
		double Power = 0.0;
		if (TWClassifyBlade(Swing, BladeDir, EdgeDir, Power) != ETWBladeHit::None)
		{
			WallCooldown = TWBladeTune::WallGap;
			FTWDamage Scratch;
			Scratch.Point = Wall.ImpactPoint;
			Scratch.Dir = Swing.GetSafeNormal(1.0e-8, BladeDir);
			Scratch.Normal = Wall.ImpactNormal;
			Scratch.Kind = ETWDamageKind::Blade;
			Registry->DealShot(Wall, Scratch);
			Hand->Haptic(0.45f, 0.03f);
			Full.Touch();
		}
	}
	RootWas = Root;
	TipWas = TipNow;
	// 何にも触れずに振り抜いた。溜まった光が波になって飛ぶ
	if (bSword && Full.Update(Dt, Root, TipNow, Carry) && Stored > 0 && Pawn && !Pawn->IsDead())
	{
		Release(Root, *Pawn);
	}
}

// --- 投げ

void ATWBlade::OnReleased(UTWHand& Hand)
{
	const FVector Velocity = Hand.HandVelocity();
	const ATWPawn* Pawn = Hand.Pawn();
	const FVector Carry = Pawn ? Pawn->Mover().Velocity : FVector::ZeroVector;
	if (Def && (Velocity - Carry).Size() > TWBladeTune::ThrowFrom)
	{
		Launch((Velocity - Carry) * TWBladeTune::ThrowGain + Carry);
	}
}

void ATWBlade::Launch(const FVector& Velocity)
{
	const UTWRegistry* Registry = UTWRegistry::Get(this);
	const FVector From = GetActorLocation();
	FVector Dir = Velocity.GetSafeNormal(1.0e-8, FVector::ForwardVector);
	const double Speed = FMath::Clamp(Velocity.Size(), TWBladeTune::ThrowMin, TWBladeTune::ThrowMax);

	// 一番近い向きの敵へ少しだけ寄せる
	double Best = FMath::Cos(FMath::DegreesToRadians(TWBladeTune::AssistDeg));
	double Distance = 0.0;
	const FVector Thrown = Dir;
	Seek.Reset();
	if (Registry)
	{
		for (const TWeakObjectPtr<ATWEnemy>& Entry : Registry->Enemies())
		{
			ATWEnemy* Enemy = Entry.Get();
			if (!Enemy || !Enemy->IsAlive())
			{
				continue;
			}
			const FVector To = Enemy->Center() - From;
			const double D = To.Size();
			if (D > 50.0 && D < TWBladeTune::AssistRange && FVector::DotProduct(To / D, Thrown) > Best)
			{
				Best = FVector::DotProduct(To / D, Thrown);
				Dir = To / D;
				Distance = D;
				Seek = Enemy;
			}
		}
	}
	if (UWorld* World = Distance <= 0.0 ? GetWorld() : nullptr)
	{
		FCollisionObjectQueryParams Objects;
		Objects.AddObjectTypesToQuery(TWChannel::Static);
		Objects.AddObjectTypesToQuery(TWChannel::Moving);
		Objects.AddObjectTypesToQuery(TWChannel::Enemy);
		const FCollisionQueryParams Params(FName(TEXT("TWBladeAim")), false, this);
		FHitResult Hit;
		Distance = World->LineTraceSingleByObjectType(Hit, From, From + Dir * 6000.0, Objects, Params) ? FVector::Dist(From, Hit.ImpactPoint) : 2100.0;
	}

	Flight = Dir * Speed;
	FlightAxis = FVector::CrossProduct(FVector::UpVector, Dir).GetSafeNormal(1.0e-8, FVector::RightVector);
	const FVector BladeDir = DefPoint(TEXT("blade_dir"), FVector::UpVector).GetSafeNormal(1.0e-8, FVector::UpVector);
	const FVector EdgeDir = TWPlanar(DefPoint(TEXT("edge_dir"), FVector::ForwardVector), BladeDir, FVector::RightVector);
	const FVector Below = TWPlanar(-FVector::UpVector, Dir, FVector::ForwardVector);
	FlightPose = AlignAxes(BladeDir, EdgeDir, Dir, Below);
	// 着弾でちょうど切っ先が前に来る回転量から始める
	SpinLeft = FMath::Max(FMath::RoundToDouble(Distance / TWBladeTune::TurnLength), Distance > 160.0 ? 1.0 : 0.0) * 360.0;
	FlightTime = 0.0;
	ThrowStyle = PlayerStyle();
	bThrown = true;
	State = ETWItemState::Flying;
	if (UTWSfx* Sound = Sfx())
	{
		Sound->Play(bSword ? TEXT("S_T1_Swing") : TEXT("S_Knife_Swing"), From, 0.8f, 0.85f, 2500.0f);
	}
}

void ATWBlade::Fly(double Dt)
{
	UWorld* World = GetWorld();
	UTWRegistry* Registry = UTWRegistry::Get(this);
	if (!World || !Registry)
	{
		return;
	}
	FlightTime += Dt;
	const double Speed = Flight.Size();
	const ATWEnemy* Target = Cast<ATWEnemy>(Seek.Get());
	if (Target && Target->IsAlive())
	{
		// 動く相手には毎秒 25 度まで曲がる
		const FVector Want = (Target->Center() - GetActorLocation()).GetSafeNormal(1.0e-8, Flight / Speed);
		const FVector Dir = Flight / Speed;
		const double Apart = FMath::Acos(FMath::Clamp(FVector::DotProduct(Dir, Want), -1.0, 1.0));
		const double Turn = Apart > 1.0e-4 ? FMath::Min(FMath::DegreesToRadians(25.0) * Dt / Apart, 1.0) : 1.0;
		Flight = FMath::Lerp(Dir, Want, Turn).GetSafeNormal(1.0e-8, Dir) * Speed;
	}
	else if (FlightTime > 0.35)
	{
		Flight.Z -= 620.0 * Dt;
	}
	const FVector From = GetActorLocation();
	const FVector To = From + Flight * Dt;
	const FVector Dir = Flight.GetSafeNormal(1.0e-8, FVector::ForwardVector);

	FCollisionObjectQueryParams Objects;
	Objects.AddObjectTypesToQuery(TWChannel::Static);
	Objects.AddObjectTypesToQuery(TWChannel::Moving);
	Objects.AddObjectTypesToQuery(TWChannel::Enemy);
	const FCollisionQueryParams Params(FName(TEXT("TWBladeFly")), false, this);
	FHitResult Hit;
	// 刀は長い。切先が前を向くころには、そのぶん先まで調べる
	const double Lead = bSword ? 6.0 + 0.8 * Length * FMath::Max(FMath::Cos(FMath::DegreesToRadians(SpinLeft)), 0.0) : 6.0;
	if (World->SweepSingleByObjectType(Hit, From, To + Dir * Lead, FQuat::Identity, Objects, FCollisionShape::MakeSphere(4.0f), Params))
	{
		Land(Hit);
		return;
	}

	SpinLeft = FMath::Max(SpinLeft - 360.0 * (Flight.Size() * Dt) / TWBladeTune::TurnLength, 0.0);
	// 軸 (上 x 前) の正回転は切っ先を下へ倒す。前へ転がる向きに回す
	const FQuat Spin(FlightAxis, FMath::DegreesToRadians(-SpinLeft));
	const FQuat Want = (Spin * FlightPose).GetNormalized();
	const FQuat Rot = FlightTime < 0.08 ? FQuat::Slerp(GetActorQuat(), Want, FMath::Clamp(FlightTime / 0.08, 0.0, 1.0)) : Want;
	SetActorLocationAndRotation(To, Rot, false, nullptr, ETeleportType::None);
	if (FlightTime > TWBladeTune::MaxFlight)
	{
		bThrown = false;
		StartReturn();
	}
}

void ATWBlade::Land(const FHitResult& Hit)
{
	UTWRegistry* Registry = UTWRegistry::Get(this);
	const FVector Dir = Flight.GetSafeNormal(1.0e-8, FVector::ForwardVector);
	const FVector Normal = Hit.ImpactNormal;
	bThrown = false;

	FTWDamage Damage;
	Damage.Amount = Def->BladeDamage * 1.3;
	Damage.Impulse = 260.0;
	Damage.WeakMul = 2.4;
	Damage.Point = Hit.ImpactPoint;
	Damage.Dir = Dir;
	Damage.Normal = Normal;
	Damage.Kind = ETWDamageKind::Thrown;
	Damage.Style = ThrowStyle | static_cast<uint32>(ETWStyle::Thrown);
	Sign(Damage);
	if (Registry)
	{
		Registry->DealShot(Hit, Damage);
		if (Damage.bKilled)
		{
			Store(1);
			Registry->HitStop(Cast<ATWEnemy>(Hit.GetActor()), TWBladeTune::HitHold);
		}
	}
	if (TWBlade_IsTarget(Hit))
	{
		if (UTWSfx* Sound = Sfx())
		{
			Sound->Play(bSword ? TEXT("S_T1_Hit") : TEXT("S_Knife_Hit"), Damage.Point, 1.0f, 0.9f, 4000.0f);
		}
		StartReturn();
		if (!IsReturning())
		{
			Drop(FVector::ZeroVector, FVector::ZeroVector);
		}
		return;
	}
	if (FVector::DotProduct(Dir, Normal) > -0.3)
	{
		// 浅い角度では刺さらずに弾かれる
		Drop((Dir - Normal * (2.0 * FVector::DotProduct(Dir, Normal))) * 380.0, FlightAxis * 14.0);
		return;
	}
	const FQuat Rot = FQuat::FindBetweenNormals(FlightPose.RotateVector(DefPoint(TEXT("blade_dir"), FVector::UpVector).GetSafeNormal(1.0e-8, FVector::UpVector)), Dir) * FlightPose;
	const FVector TipLocal = DefPoint(TEXT("tip"), FVector(4.0, 0.0, 14.0));
	Freeze();
	SetActorLocationAndRotation(Damage.Point + Dir * 2.5 - Rot.RotateVector(TipLocal), Rot, false, nullptr, ETeleportType::None);
	UPrimitiveComponent* Base = Hit.GetComponent();
	if (Base && Base->Mobility == EComponentMobility::Movable)
	{
		AttachToComponent(Base, FAttachmentTransformRules::KeepWorldTransform, NAME_None);
	}
	ReturnDelay = TWBladeTune::StuckTime;
	if (UTWSfx* Sound = Sfx())
	{
		Sound->Play(TEXT("S_Knife_Stick"), Damage.Point, 0.9f, 1.0f, 3000.0f);
	}
}
