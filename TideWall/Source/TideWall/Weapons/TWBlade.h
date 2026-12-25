// ナイフ。振れば斬れ、突けば刺さり、投げると回転を整えて刃から当たる
#pragma once

#include "Core/TWHandMath.h"
#include "Systems/TWModelDef.h"
#include "Weapons/TWItem.h"
#include "TWBlade.generated.h"

class UTWModel;

UCLASS()
class TIDEWALL_API ATWBlade : public ATWItem
{
	GENERATED_BODY()

public:
	ATWBlade();
	virtual void Tick(float DeltaSeconds) override;
	void Setup(FName Id);

protected:
	virtual void OnReleased(UTWHand& Hand) override;

private:
	UPROPERTY() TObjectPtr<UTWModel> Model;
	const FTWWeaponDef* Def = nullptr;
	TArray<FVector> PrevEdge;                   // 前フレームの刃の位置(ワールド)
	FTWThrowTracker Tip;
	TWeakObjectPtr<AActor> LastHit;
	double HitCooldown = 0.0;
	FVector Flight = FVector::ZeroVector;
	FVector FlightAxis = FVector::RightVector;
	double FlightTime = 0.0;
	uint32 ThrowStyle = 0;
	bool bStuck = false;

	void Sweep(double Dt);
	void Fly(double Dt);
};
