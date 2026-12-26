// 手榴弾 G3: ピン → レバー → 導火の順に進む。ピンを抜かずに放した物は腰へ戻る
#include "Weapons/TWGrenade.h"

#include "Components/StaticMeshComponent.h"
#include "Player/TWHand.h"
#include "Player/TWPawn.h"
#include "Systems/TWAssets.h"
#include "Systems/TWModel.h"
#include "Systems/TWRegistry.h"
#include "Systems/TWSfx.h"
#include "Systems/TWVfx.h"
#include "TideWall.h"

namespace TWGrenadeTune
{
	constexpr double PinReach = 8.0;
	constexpr double PinFree = 4.0;              // ここまで引けば抜ける (cm)
	constexpr double ThrowGain = 1.55;
	constexpr double LeverSpeed = 700.0;         // 度/s
	const FLinearColor HissColor(0.80f, 0.86f, 0.88f, 1.0f);
}

ATWGrenade::ATWGrenade()
{
	Model = CreateDefaultSubobject<UTWModel>(TEXT("Model"));
	Model->SetupAttachment(Body);
	bLanyard = true;                             // ピンが付いている間だけ
}

void ATWGrenade::Setup()
{
	ItemId = FName(TEXT("G3"));
	Def = TWFindWeapon(ItemId);
	if (!Def)
	{
		UE_LOG(LogTideWall, Warning, TEXT("手榴弾 G3 の定義がありません"));
		return;
	}
	Fuse = Def->Fuse;
	Model->Build(&Def->Model, ETWModelCollision::None);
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
		Registry->Blast(At, Def->BlastRadius, Def->BlastDamage, ThrowStyle, this, 0.25);
	}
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
	Drop((Hand.HandVelocity() - Carry) * TWGrenadeTune::ThrowGain + Carry, Hand.Tracker().AngularVelocity());
}

void ATWGrenade::OnExpired()
{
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
		return Super::BeginGrab(Hand, Point);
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
