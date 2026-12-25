// 手に持てる物の土台。握る・離す・投げる・腰へ戻る
#pragma once

#include "GameFramework/Actor.h"
#include "Systems/TWTypes.h"
#include "TWItem.generated.h"

class UStaticMeshComponent;
class UTWHand;
class UTWRig;

UENUM()
enum class ETWItemState : uint8
{
	Loose,       // 地面に落ちている(物理)
	Held,
	Holstered,
	Flying,      // 投げた・自前の弾道計算中
	Gone
};

UCLASS(Abstract)
class TIDEWALL_API ATWItem : public AActor, public ITWGrabbable
{
	GENERATED_BODY()

public:
	ATWItem();
	virtual void BeginPlay() override;
	virtual void EndPlay(const EEndPlayReason::Type EndPlayReason) override;
	virtual void Tick(float DeltaSeconds) override;

	/** 武器表の ID。弾倉なら対応する銃の ID */
	FName ItemId;
	ETWItemState ItemState() const { return State; }
	/** 主の握りをしている手 */
	UTWHand* MainHand() const { return Main.Get(); }

	/** 手を離したら腰へ戻る紐が付いている(銃とナイフ) */
	bool bLanyard = false;

	void SetHolstered(UTWRig* Rig);
	/** 物理に任せて落とす */
	virtual void Drop(const FVector& Velocity, const FVector& SpinRad);
	/** 表示・当たり判定を消して寿命を終える */
	void Vanish();

	// ITWGrabbable: 点 0 = 主の握り
	virtual bool QueryGrab(const UTWHand& Hand, FTWGrabQuery& Out) const override;
	virtual bool BeginGrab(UTWHand& Hand, int32 Point) override;
	virtual void TickGrab(UTWHand& Hand, int32 Point, float Dt) override;
	virtual void EndGrab(UTWHand& Hand, int32 Point) override;

protected:
	/** 物理で転がるときの当たり。見た目は派生側が子として付ける */
	UPROPERTY() TObjectPtr<UStaticMeshComponent> Body;

	TWeakObjectPtr<UTWHand> Main;
	TWeakObjectPtr<UTWRig> Home;
	ETWItemState State = ETWItemState::Loose;
	double LooseTime = 0.0;
	/** 掌の姿勢から見た自分の姿勢。銃とナイフは恒等 */
	FTransform HeldOffset = FTransform::Identity;
	double GrabRadius = 14.0;

	/** 握られている間の自分の姿勢。両手構えや反動は派生側が上書きする */
	virtual FTransform HeldTransform(const UTWHand& Hand) const;
	virtual void OnGrabbed(UTWHand& Hand) {}
	virtual void OnReleased(UTWHand& Hand) {}
};
