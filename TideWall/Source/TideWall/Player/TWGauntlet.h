// 索発射機 LG-2 の見た目: 筒の後退、糸巻きの回転、圧力計、爪と鋼索、照準の印
#pragma once

#include "Components/SceneComponent.h"
#include "Core/TWMover.h"
#include "TWGauntlet.generated.h"

class UAudioComponent;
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
	/** 照準の印。bValid=false で隠す */
	void ShowTarget(bool bValid, const FVector& At, const FVector& Eye, bool bAssisted, bool bInRange);

private:
	UPROPERTY() TObjectPtr<UTWModel> Model;
	UPROPERTY() TObjectPtr<UStaticMeshComponent> HookHead;
	UPROPERTY() TObjectPtr<UStaticMeshComponent> Cable;        // SM_Cable (長さ 1 m, +X) を伸ばす
	UPROPERTY() TObjectPtr<UStaticMeshComponent> Marker;
	UPROPERTY(Transient) TObjectPtr<UAudioComponent> ReelLoop;

	int32 Index = 1;
	double DrumAngle = 0.0;
	double Recoil = 0.0;
	double Pressure = 1.0;
	double Wobble = 0.0;
	double Phase = 0.0;
};
