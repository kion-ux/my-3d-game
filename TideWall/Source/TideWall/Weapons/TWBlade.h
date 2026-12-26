// ナイフ。振れば斬れ、突けば刺さり、投げると回転を整えて刃から当たる
#pragma once

#include "Core/TWHandMath.h"
#include "Systems/TWModelDef.h"
#include "Weapons/TWItem.h"
#include "TWBlade.generated.h"

class UTWModel;
struct FHitResult;

UCLASS()
class TIDEWALL_API ATWBlade : public ATWItem
{
	GENERATED_BODY()

public:
	ATWBlade();
	virtual void Tick(float DeltaSeconds) override;
	void Setup(FName Id);

protected:
	virtual void OnGrabbed(UTWHand& Hand) override;
	virtual void OnReleased(UTWHand& Hand) override;

private:
	UPROPERTY() TObjectPtr<UTWModel> Model;
	const FTWWeaponDef* Def = nullptr;
	TArray<FVector> PrevEdge;                   // 前フレームの刃の位置(ワールド)
	FTWThrowTracker Tip;
	/** 斬ったばかりの相手と、次に入るまでの残り時間。2 体に触れていても交互に入らない */
	struct FCut
	{
		TWeakObjectPtr<AActor> Who;
		double Left = 0.0;
	};
	TArray<FCut> Cuts;
	FVector Flight = FVector::ZeroVector;
	FVector FlightAxis = FVector::RightVector;
	double FlightTime = 0.0;
	uint32 ThrowStyle = 0;

	bool bThrown = false;
	bool bSwinging = false;                     // 風切り音を 1 振り 1 回にする
	double WallCooldown = 0.0;
	double SpinLeft = 0.0;                      // 着弾で 0 になる残りの回転(度)
	TWeakObjectPtr<AActor> Seek;                // 投げた瞬間に狙っていた敵
	FQuat FlightPose = FQuat::Identity;         // 刃先が進行方向を向く姿勢

	FVector DefPoint(const TCHAR* Name, const FVector& Fallback) const;
	uint32 PlayerStyle() const;
	void Launch(const FVector& Velocity);
	void Land(const FHitResult& Hit);
	void Sweep(double Dt);
	void Fly(double Dt);
};
