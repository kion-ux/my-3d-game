// 索発射機 LG-2 の見た目: 筒の後退、糸巻きの回転、圧力計、爪と鋼索、照準の印
#pragma once

#include "Components/SceneComponent.h"
#include "Core/TWMover.h"
#include "TWGauntlet.generated.h"

class UAudioComponent;
class UMaterialInstanceDynamic;
class UStaticMesh;
class UStaticMeshComponent;
class UTWHand;
class UTWModel;

UCLASS()
class TIDEWALL_API UTWGauntlet : public USceneComponent
{
	GENERATED_BODY()

public:
	UTWGauntlet();
	void Init(int32 InSide);

	/** 射出口の位置と向き。FTWHandInput へ渡す */
	FVector MuzzleLocation() const;
	FVector MuzzleDirection() const;
	/** 計器盤の姿勢(手首の表示板を貼る) */
	FTransform DisplayTransform() const;

	void Update(double Dt, const FTWHook& Hook, const FTWMoveEvents& Events, double Reel, UTWHand* Hand);
	/** 照準の印。bValid=false で隠す。bEnemy なら橙(撃てば敵を捕まえる) */
	void ShowTarget(bool bValid, const FVector& At, const FVector& Eye, bool bAssisted, bool bInRange, bool bEnemy = false);

private:
	UPROPERTY(Transient) TObjectPtr<UTWModel> Model;
	UPROPERTY(Transient) TObjectPtr<UStaticMeshComponent> HookHead;
	UPROPERTY(Transient) TObjectPtr<UStaticMeshComponent> Cable;        // SM_Cable (長さ 1 m, +X) を伸ばす
	UPROPERTY(Transient) TObjectPtr<UStaticMeshComponent> Marker;
	UPROPERTY(Transient) TObjectPtr<UMaterialInstanceDynamic> MarkerMaterial;
	UPROPERTY(Transient) TObjectPtr<UStaticMesh> ClosedMesh;
	UPROPERTY(Transient) TObjectPtr<UStaticMesh> OpenMesh;
	UPROPERTY(Transient) TObjectPtr<UAudioComponent> ReelLoop;

	int32 Index = 1;
	int32 DrumPart = INDEX_NONE;
	int32 NeedlePart = INDEX_NONE;
	int32 TubePart = INDEX_NONE;
	double DrumAngle = 0.0;
	double Recoil = 0.0;
	double Pressure = 1.0;
	double Wobble = 0.0;
	double Phase = 0.0;
	double LastLength = 0.0;
	double ReelSpeed = 0.0;                     // 鋼索の出入りの速さ (cm/s, 平滑済み)
	int32 MarkerLook = INDEX_NONE;

	double PartMax(int32 Part, double Fallback) const;
	void UpdateCable(double Dt, const FTWHook& Hook);
};
