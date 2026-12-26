// 手榴弾 G3 と渦手榴弾 V4。ピンを逆の手で抜き、レバーを離すと数え始める。V4 は浮いて敵と弾を引き寄せ、潰れる
#pragma once

#include "Systems/TWModelDef.h"
#include "Weapons/TWItem.h"
#include "TWGrenade.generated.h"

class UAudioComponent;
class UMaterialInstanceDynamic;
class UTWModel;

UCLASS()
class TIDEWALL_API ATWGrenade : public ATWItem
{
	GENERATED_BODY()

public:
	ATWGrenade();
	virtual void EndPlay(const EEndPlayReason::Type EndPlayReason) override;
	virtual void Tick(float DeltaSeconds) override;
	/** Id は "G3" か "V4" */
	void Setup(FName InId);
	/** 確認用モードで使う */
	void PullPin();
	bool HasPin() const { return bPin; }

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

	// --- 渦 (V4)
	UPROPERTY(Transient) TObjectPtr<UMaterialInstanceDynamic> Glow;
	UPROPERTY(Transient) TObjectPtr<UAudioComponent> Roar;
	double PullLeft = -1.0;                     // 引き寄せの残り。負なら渦ではない
	FVector PullFrom = FVector::ZeroVector;     // 浮き始めた所と、浮いて止まる所
	FVector PullAt = FVector::ZeroVector;
	FVector Was = FVector::ZeroVector;          // 何かに当たって向きが変わったのを、動きから知る
	FVector WasV = FVector::ZeroVector;
	bool bWas = false;
	double Pulse = 0.0;

	bool IsVortex() const { return Def && Def->PullTime > 0.0; }
	void WatchImpact(double Dt);
	void StartPull();
	void TickPull(double Dt);
	void Implode();

	/** 今フレームの姿勢。手は自分の Tick より先に動くので、持たれている間のアクターの姿勢は 1 フレーム古い */
	FTransform PoseNow() const;
	FVector PinPoint() const;
	void Explode();
};
