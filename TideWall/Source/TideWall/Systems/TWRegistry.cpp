// レベル内の登場物の名簿と、命中・爆発・物音を配るまとめ役
#include "Systems/TWRegistry.h"

#include "CollisionQueryParams.h"
#include "Components/PrimitiveComponent.h"
#include "Components/SceneComponent.h"
#include "Enemies/TWBolts.h"
#include "Enemies/TWEnemy.h"
#include "Engine/Engine.h"
#include "Engine/World.h"
#include "GameFramework/Actor.h"
#include "Player/TWPawn.h"
#include "Systems/TWGameMode.h"
#include "Systems/TWSfx.h"
#include "Systems/TWVfx.h"
#include "Systems/TWWorldQuery.h"
#include "TideWall.h"
#include "World/TWGimmick.h"
#include "World/TWNavData.h"
#include "World/TWZone.h"

namespace
{
	template<typename T>
	void TWReg_Add(TArray<TWeakObjectPtr<T>>& List, T* Item)
	{
		if (Item != nullptr)
		{
			List.RemoveAllSwap([](const TWeakObjectPtr<T>& One) { return !One.IsValid(); });
			List.AddUnique(TWeakObjectPtr<T>(Item));
		}
	}

	template<typename T>
	void TWReg_Remove(TArray<TWeakObjectPtr<T>>& List, const T* Item)
	{
		List.RemoveAllSwap([Item](const TWeakObjectPtr<T>& One) { return !One.IsValid() || One.Get() == Item; });
	}

	/** 爆心と相手の間に建物があるか。相手自身と爆発した物は遮らない */
	bool TWReg_Blocked(const UWorld& InWorld, const FVector& At, const FVector& To, const AActor* Target, const AActor* Source)
	{
		FCollisionObjectQueryParams Objects;
		Objects.AddObjectTypesToQuery(TWChannel::Static);
		Objects.AddObjectTypesToQuery(TWChannel::Moving);
		FCollisionQueryParams Params(SCENE_QUERY_STAT(TWBlast), false);
		if (Target != nullptr)
		{
			Params.AddIgnoredActor(Target);
		}
		if (Source != nullptr)
		{
			Params.AddIgnoredActor(Source);
		}
		FHitResult Hit;
		// 床の上の爆発が床自身に遮られないよう、少し浮かせて相手へ寄せた所から調べる
		const FVector From = At + FVector(0.0, 0.0, 8.0) + (To - At).GetSafeNormal() * 4.0;
		return InWorld.LineTraceSingleByObjectType(Hit, From, To, Objects, Params) && !Hit.bStartPenetrating;
	}
}

UTWRegistry* UTWRegistry::Get(const UObject* Context)
{
	const UWorld* const W = GEngine != nullptr && Context != nullptr ? GEngine->GetWorldFromContextObject(Context, EGetWorldErrorMode::ReturnNull) : nullptr;
	return W != nullptr ? W->GetSubsystem<UTWRegistry>() : nullptr;
}

// ---------------------------------------------------------------------------------------------------------------------
// 登録
// ---------------------------------------------------------------------------------------------------------------------

void UTWRegistry::AddGrabbable(AActor* Actor)
{
	TWReg_Add(GrabList, Actor);
}

void UTWRegistry::RemoveGrabbable(AActor* Actor)
{
	TWReg_Remove(GrabList, Actor);
}

void UTWRegistry::AddEnemy(ATWEnemy* Enemy)
{
	TWReg_Add(EnemyList, Enemy);
	if (Enemy != nullptr)
	{
		Enemy->ApplyPace();                     // 集中の最中に現れても、初めから遅い
	}
}

void UTWRegistry::RemoveEnemy(ATWEnemy* Enemy)
{
	TWReg_Remove(EnemyList, Enemy);
}

void UTWRegistry::AddGimmick(ATWGimmick* Gimmick)
{
	TWReg_Add(GimmickList, Gimmick);
}

void UTWRegistry::RemoveGimmick(ATWGimmick* Gimmick)
{
	TWReg_Remove(GimmickList, Gimmick);
}

void UTWRegistry::AddZone(ATWZone* Zone)
{
	TWReg_Add(ZoneList, Zone);
}

void UTWRegistry::RemoveZone(ATWZone* Zone)
{
	TWReg_Remove(ZoneList, Zone);
}

void UTWRegistry::AddHookPoint(USceneComponent* Base, const FVector& Local)
{
	if (Base != nullptr)
	{
		FTWHookAnchor Anchor;
		Anchor.Base = Base;
		Anchor.At = Local;
		Anchor.bFixed = false;
		Anchors.Add(Anchor);
	}
}

void UTWRegistry::AddHookPoints(const TArray<FVector>& WorldPoints)
{
	Anchors.Reserve(Anchors.Num() + WorldPoints.Num());
	for (const FVector& Point : WorldPoints)
	{
		FTWHookAnchor Anchor;
		Anchor.At = Point;
		Anchors.Add(Anchor);
	}
}

void UTWRegistry::RemoveHookPoints(const USceneComponent* Base)
{
	// nullptr なら動かない金具をすべて外す(ATWNavData が片付けるとき)
	Anchors.RemoveAllSwap([Base](const FTWHookAnchor& One)
	{
		return One.bFixed ? Base == nullptr : !One.Base.IsValid() || One.Base.Get() == Base;
	});
}

void UTWRegistry::GatherHookPoints(const FVector& Near, double Radius, TArray<FVector>& Out) const
{
	Out.Reset();
	const double Limit = Radius * Radius;
	for (const FTWHookAnchor& Anchor : Anchors)
	{
		FVector At = Anchor.At;
		if (!Anchor.bFixed)
		{
			const USceneComponent* const Base = Anchor.Base.Get();
			if (Base == nullptr || !Base->IsRegistered())
			{
				continue;
			}
			At = Base->GetComponentTransform().TransformPosition(Anchor.At);
		}
		if (FVector::DistSquared(At, Near) <= Limit)
		{
			Out.Add(At);
		}
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 参照
// ---------------------------------------------------------------------------------------------------------------------

ATWGameMode* UTWRegistry::GameMode() const
{
	const UWorld* const W = GetWorld();
	return W != nullptr ? Cast<ATWGameMode>(W->GetAuthGameMode()) : nullptr;
}

ATWVfx* UTWRegistry::Vfx()
{
	if (IsValid(VfxActor))
	{
		return VfxActor.Get();
	}
	UWorld* const W = GetWorld();
	if (W == nullptr || !W->IsGameWorld() || W->bIsTearingDown)
	{
		return nullptr;
	}
	FActorSpawnParameters Params;
	Params.SpawnCollisionHandlingOverride = ESpawnActorCollisionHandlingMethod::AlwaysSpawn;
	VfxActor = W->SpawnActor<ATWVfx>(ATWVfx::StaticClass(), FVector::ZeroVector, FRotator::ZeroRotator, Params);
	if (IsValid(VfxActor))
	{
		VfxActor->CustomTimeDilation = static_cast<float>(Pace);
	}
	return VfxActor.Get();
}

UTWSfx* UTWRegistry::Sfx() const
{
	const UWorld* const W = GetWorld();
	return W != nullptr ? W->GetSubsystem<UTWSfx>() : nullptr;
}

// ---------------------------------------------------------------------------------------------------------------------
// 命中・爆発・物音
// ---------------------------------------------------------------------------------------------------------------------

double UTWRegistry::DealShot(const FHitResult& Hit, FTWDamage& Damage)
{
	AActor* const Actor = Hit.GetActor();
	UPrimitiveComponent* const Component = Hit.GetComponent();
	Damage.Point = Hit.ImpactPoint;
	Damage.Normal = Hit.ImpactNormal;
	if (Damage.Normal.IsNearlyZero())
	{
		Damage.Normal = -Damage.Dir;
	}
	// 当てた相手は TakeShot の中で消えることがある。材質は先に聞いておく
	ETWSurface Surface = ETWSurface::Stone;
	uint8 Flags = ETWSurfaceFlags::None;
	FTWUEWorldQuery::Describe(Hit, Surface, Flags);
	const FVector Point = Damage.Point;
	const FVector Normal = Damage.Normal;

	ITWShootable* Target = Cast<ITWShootable>(Actor);
	if (Target == nullptr)
	{
		Target = Cast<ITWShootable>(Component);
	}
	const double Dealt = Target != nullptr ? Target->TakeShot(Damage, Component) : 0.0;

	if (Damage.Kind == ETWDamageKind::Blast)
	{
		return Dealt;
	}
	const bool bEnemy = (Flags & ETWSurfaceFlags::Enemy) != 0;
	const bool bAlive = IsValid(Component);
	if (ATWVfx* const Fx = Vfx())
	{
		if (Damage.Kind == ETWDamageKind::Bullet)
		{
			Fx->Impact(Surface, Point, Normal, Damage.Dir, bAlive ? Component : nullptr);
		}
		else
		{
			// 刃は火花と切り傷だけ。弾痕は付けない
			if (Surface == ETWSurface::Metal || Surface == ETWSurface::Stone || Surface == ETWSurface::Roof)
			{
				Fx->Sparks(Point, Normal - Damage.Dir * 0.4, 5, 320.0f, FLinearColor(1.0f, 0.72f, 0.35f, 1.0f));
			}
			if (bAlive && !bEnemy && Component->GetCollisionObjectType() == TWChannel::Static)
			{
				Fx->Decal(TEXT("MI_Decal_Slash"), Point, Normal, 16.0f, Component);
			}
		}
	}
	if (UTWSfx* const Audio = Sfx())
	{
		if (!bEnemy)
		{
			Audio->Play(UTWSfx::ImpactName(Surface), Point, 0.75f, 1.0f, 3500.0f);
		}
		else if (!Damage.bWeak)
		{
			// 弱点の音 S_Enemy_Weak は受けた側が鳴らす。装甲で止まったら金属音だけにして違いを聞かせる
			Audio->Play(Dealt > 0.0 ? TEXT("S_Enemy_Hit") : TEXT("S_Imp_Metal"), Point, 0.85f, 1.0f, 5000.0f);
		}
	}
	return Dealt;
}

void UTWRegistry::Blast(const FVector& At, double Radius, double Amount, uint32 Style, AActor* Source, double PlayerScale, uint32 Weapon, bool bVortex)
{
	const UWorld* const W = GetWorld();
	if (W == nullptr || !(Radius > 1.0) || At.ContainsNaN())
	{
		return;
	}
	if (ATWVfx* const Fx = Vfx())
	{
		Fx->Explosion(At, static_cast<float>(Radius));
	}
	if (UTWSfx* const Audio = Sfx())
	{
		Audio->Play(TEXT("S_Explosion"), At, 1.0f, 1.0f, 22000.0f);
	}

	const auto Falloff = [&](const FVector& To, const AActor* Target)
	{
		const double Near = FMath::Clamp(1.0 - FVector::Dist(At, To) / Radius, 0.0, 1.0);
		return Near > 0.0 && TWReg_Blocked(*W, At, To, Target, Source) ? Near * 0.5 : Near;
	};
	const auto Make = [&](const FVector& Point, double Scale)
	{
		FTWDamage Damage;
		Damage.Amount = Amount * Scale;
		Damage.Impulse = 900.0 * Scale;
		Damage.WeakMul = 1.0;
		Damage.Point = Point;
		Damage.Dir = (Point - At).GetSafeNormal(1e-4, FVector::UpVector);
		Damage.Normal = -Damage.Dir;
		Damage.Kind = ETWDamageKind::Blast;
		Damage.Style = Style;
		Damage.Weapon = Weapon;
		Damage.bVortex = bVortex;
		return Damage;
	};

	// 倒れた敵や誘爆したタンクが名簿を書き換えるので、写しを回す
	const TArray<TWeakObjectPtr<ATWEnemy>> EnemyCopy = EnemyList;
	for (const TWeakObjectPtr<ATWEnemy>& One : EnemyCopy)
	{
		ATWEnemy* const Enemy = One.Get();
		if (Enemy == nullptr || Enemy == Source || !Enemy->IsAlive())
		{
			continue;
		}
		FVector Point = Enemy->Center();
		if (Enemy->Kind() == ETWEnemy::Lockmaster)
		{
			// 見上げるほど大きいので、中心ではなく体の一番近い所で測る
			const FBox Box = Enemy->GetComponentsBoundingBox(false, false);
			Point = Box.IsValid != 0 ? Box.GetClosestPointTo(At) : Point;
		}
		const double Scale = Falloff(Point, Enemy);
		if (Scale > 0.0)
		{
			FTWDamage Damage = Make(Point, Scale);
			Enemy->TakeShot(Damage, nullptr);
		}
	}
	const TArray<TWeakObjectPtr<ATWGimmick>> GimmickCopy = GimmickList;
	for (const TWeakObjectPtr<ATWGimmick>& One : GimmickCopy)
	{
		ATWGimmick* const Gimmick = One.Get();
		ITWShootable* const Target = Gimmick != nullptr && Gimmick != Source ? Cast<ITWShootable>(Gimmick) : nullptr;
		if (Target == nullptr)
		{
			continue;
		}
		const FBox Box = Gimmick->GetComponentsBoundingBox(false, false);
		const FVector Point = Box.IsValid != 0 ? Box.GetClosestPointTo(At) : Gimmick->GetActorLocation();
		const double Scale = Falloff(Point, Gimmick);
		if (Scale > 0.0)
		{
			FTWDamage Damage = Make(Point, Scale);
			Target->TakeShot(Damage, nullptr);
		}
	}

	ATWPawn* const Pawn = Player.Get();
	if (Pawn != nullptr && !Pawn->IsDead())
	{
		const FVector Chest = Pawn->Chest();
		const double Scale = Falloff(Chest, Pawn);
		if (Scale > 0.0)
		{
			// 足元の爆発で跳べるように、向きを少し上へ寄せる
			const FVector Away = (Chest - At).GetSafeNormal() + FVector(0.0, 0.0, 0.35);
			Pawn->Mover().Launch(Away.GetSafeNormal() * (900.0 * Scale), false);
			Pawn->Shake(static_cast<float>(Scale));
			if (PlayerScale > 0.0)
			{
				Pawn->Hurt(Amount * PlayerScale * Scale, At);
			}
		}
	}
	Noise(At, 6000.0);
}

void UTWRegistry::SetWorldScale(double Scale)
{
	const double Next = FMath::IsFinite(Scale) ? FMath::Clamp(Scale, 0.05, 1.0) : 1.0;
	if (FMath::Abs(Next - Pace) < 1e-4)
	{
		return;
	}
	Pace = Next;
	for (const TWeakObjectPtr<ATWEnemy>& One : EnemyList)
	{
		if (ATWEnemy* const Enemy = One.Get())
		{
			Enemy->ApplyPace();
		}
	}
	if (ATWBolts* const Bolts = ATWBolts::Get(this))
	{
		Bolts->CustomTimeDilation = static_cast<float>(Pace);
	}
	if (IsValid(VfxActor))
	{
		VfxActor->CustomTimeDilation = static_cast<float>(Pace);
	}
}

void UTWRegistry::HitStop(ATWEnemy* Enemy, double Seconds)
{
	if (IsValid(Enemy))
	{
		Enemy->HoldStill(Seconds);
	}
}

void UTWRegistry::Noise(const FVector& At, double Radius)
{
	const double Limit = Radius * Radius;
	for (const TWeakObjectPtr<ATWEnemy>& One : EnemyList)
	{
		ATWEnemy* const Enemy = One.Get();
		if (Enemy != nullptr && Enemy->IsAlive() && FVector::DistSquared(Enemy->Center(), At) <= Limit)
		{
			Enemy->Hear(At);
		}
	}
}
