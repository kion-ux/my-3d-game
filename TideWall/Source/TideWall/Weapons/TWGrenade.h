// 圧力手榴弾 G3。ピンを逆の手で抜き、レバーを離すと数え始める
#pragma once

#include "Systems/TWModelDef.h"
#include "Weapons/TWItem.h"
#include "TWGrenade.generated.h"

class UTWModel;

UCLASS()
class TIDEWALL_API ATWGrenade : public ATWItem
{
	GENERATED_BODY()

public:
	ATWGrenade();
	virtual void Tick(float DeltaSeconds) override;
	void Setup();
	/** 確認用モードで使う */
	void PullPin();

	// 点 1 = ピン
	virtual bool QueryGrab(const UTWHand& Hand, FTWGrabQuery& Out) const override;
	virtual bool BeginGrab(UTWHand& Hand, int32 Point) override;
	virtual void TickGrab(UTWHand& Hand, int32 Point, float Dt) override;
	virtual void EndGrab(UTWHand& Hand, int32 Point) override;

protected:
	virtual void OnExpired() override;
	virtual void OnReleased(UTWHand& Hand) override;

private:
	UPROPERTY() TObjectPtr<UTWModel> Model;
	const FTWWeaponDef* Def = nullptr;
	bool bPin = true;
	bool bLever = true;
	double Fuse = 0.0;
	double LeverAngle = 0.0;
	uint32 ThrowStyle = 0;

	TWeakObjectPtr<UTWHand> PinHand;
	FVector PinStart = FVector::ZeroVector;
	double PinPull = 0.0;
	double Hiss = 0.0;

	FVector PinPoint() const;
	void Explode();
};
