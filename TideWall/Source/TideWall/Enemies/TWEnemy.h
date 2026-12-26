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
class UMaterialInstanceDynamic;
class UTWModel;
class UTWRegistry;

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

	// --- 派生クラスのための小道具
	double Reach = 60.0;                        // 経路の点に着いたとみなす距離
	double Push = 0.0;                          // 被弾の Impulse を速度に変える割合
	double GlowBoost = 0.0;                     // 目と炉心の明るさの上乗せ 0..1
	bool bNewAlert = false;                     // このフレームで相手に気付いた
	UTWRegistry* Registry() const;
	void Sound(const TCHAR* Name, const FVector& At, float Volume, float Pitch, float Radius) const;
	/** 視線を調べる起点 */
	virtual FVector EyeAt() const;
	/** 部品に付いた点のワールド位置。"<Name>_local" を Part の座標で読み、無ければ模型空間の点を使う */
	FVector PartPoint(int32 Part, const TCHAR* Name) const;
	/** Self から見た射線を、銃口 From から同じ点を狙う向きに直す */
	FVector AimFrom(const FVector& From) const;
	/** 回転部品をワールドの向き Dir へ、毎秒 Rate 度で向ける。縦軸なら左右、横軸なら上下 */
	void AimPart(int32 Part, const FVector& Dir, double Rate, double Dt);
	/** 上向きの角度・右向きの角度(度)を、部品の軸の向きに合わせて与える */
	void SetPitch(int32 Part, double UpDeg);
	void SetYaw(int32 Part, double RightDeg);
	/** 仲間と重ならないための速度 */
	FVector Separation(double Radius, double Strength) const;
	/** P の足元に床があるか */
	bool FindFloor(const FVector& P, double Above, double Below, FTWHit& Out) const;
	/** 射撃の予告。光と音 */
	void TickCharge(const FVector& At, double Dt, float Size);
	void ResetPath();
	/** 難易度による威力の倍率 */
	double DamageScale() const;

	/** 模型空間の点のワールド位置 */
	FVector PointAt(const TCHAR* Name, const FVector& Fallback) const;

private:
	/** 毎フレーム文字列で探さないための控え。名前は文字列リテラルのアドレスで見分ける */
	struct FSpot
	{
		const TCHAR* Name = nullptr;
		FVector Local = FVector::ZeroVector;
		FVector Whole = FVector::ZeroVector;
		bool bLocal = false;
		bool bWhole = false;
	};
	mutable TArray<FSpot> Spots;
	FSpot SpotOf(const TCHAR* Name) const;

	UPROPERTY(Transient) TArray<TObjectPtr<UMaterialInstanceDynamic>> FlashLook;
	UPROPERTY(Transient) TArray<TObjectPtr<UMaterialInstanceDynamic>> GlowLook;
	TArray<float> GlowBase;
	double ShownFlash = 0.0;
	double ShownGlow = 0.0;
	double SenseT = 0.0;
	double StaggerLock = 0.0;                   // 撃たれ続けて動けなくならないための猶予
	double ChargeT = 0.0;
	double SinceCharge = 1.0;
	double SincePath = 1.0;
	bool bSeen = false;
	bool bPathDue = false;
	bool bWasAlert = false;

	void MakeLooks();
	void ShowLooks();
	void BuildPath(const FVector& Goal, uint32 Kinds, uint32 Links);
	bool IsLostInWorld() const;
};
