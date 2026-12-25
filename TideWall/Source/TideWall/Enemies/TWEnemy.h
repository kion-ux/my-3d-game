// 敵の土台。判断は FTWBrain、体は UTWModel の部品、移動は経路グラフと自前の物理
#pragma once

#include "Core/TWBrain.h"
#include "Core/TWLimbs.h"
#include "Core/TWNav.h"
#include "GameFramework/Actor.h"
#include "Systems/TWModelDef.h"
#include "Systems/TWTypes.h"
#include "Systems/TWWorldQuery.h"
#include "TWEnemy.generated.h"

class ATWPawn;
class UAudioComponent;
class UTWModel;

UCLASS(Abstract)
class TIDEWALL_API ATWEnemy : public AActor, public ITWShootable, public ITWSurfaceSource
{
	GENERATED_BODY()

public:
	ATWEnemy();
	virtual void BeginPlay() override;
	virtual void EndPlay(const EEndPlayReason::Type EndPlayReason) override;
	virtual void Tick(float DeltaSeconds) override;

	ETWEnemy Kind() const { return EnemyKind; }
	bool IsAlive() const { return Hp > 0.0; }
	double Health01() const { return MaxHp > 0.0 ? Hp / MaxHp : 0.0; }
	/** 狙うときの中心 */
	virtual FVector Center() const;
	void Wake() { Brain.Wake(); }
	void Hear(const FVector& Where) { Brain.Hear(Where); }
	/** 鐘・爆風などでひるませる */
	void Stun(double Seconds);
	/** 攻撃許可。ATWGameMode が配る */
	bool bHasToken = false;
	bool WantsToken() const { return Intent.bWantToken; }

	virtual double TakeShot(FTWDamage& Damage, UPrimitiveComponent* Component) override;
	virtual void DescribeSurface(const UPrimitiveComponent* Component, const FVector& Normal, ETWSurface& OutSurface, uint8& OutFlags) const override;

protected:
	UPROPERTY() TObjectPtr<USceneComponent> RootScene;
	UPROPERTY() TObjectPtr<UTWModel> Model;
	UPROPERTY(Transient) TObjectPtr<UAudioComponent> Loop;

	ETWEnemy EnemyKind = ETWEnemy::Drone;
	const FTWEnemyDef* Def = nullptr;
	FTWBrain Brain;
	FTWIntent Intent;
	FTWSense Sense;
	FTWUEWorldQuery Query;
	FTWRandom Rng;
	FVector Velocity = FVector::ZeroVector;
	double Yaw = 0.0;
	double Hp = 100.0;
	double MaxHp = 100.0;
	double DeadTime = 0.0;
	double Flash = 0.0;                         // 被弾の光り 0..1

	TArray<FTWPathPoint> Path;
	int32 PathAt = 0;
	double RepathT = 0.0;

	/** 視線・耳・経路の状態を Sense に詰める */
	void UpdateSense(double Dt);
	/** Intent.MoveTo への経路を引く。Kinds / Links は FTWNavGraph のマスク */
	void UpdatePath(double Dt, uint32 Kinds, uint32 Links);
	/** 今向かう点。経路が無ければ MoveTo */
	FVector Steer(ETWNavLink& OutVia) const;
	void FireBolt(const FVector& From, const FVector& Dir, double Speed, double Damage);

	virtual void TickAlive(double Dt) {}
	virtual void TickDead(double Dt);
	virtual void OnKilled(const FTWDamage& Damage);
	/** 弱点か。既定では Def->Model.Weak の球に当たったか */
	virtual bool IsWeakHit(const FTWDamage& Damage, UPrimitiveComponent* Component) const;
	ATWPawn* Player() const;
};
