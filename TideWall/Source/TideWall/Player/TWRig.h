// 腰と胸の装備。ホルスター、弾倉入れ、弾帯、手榴弾、ナイフの鞘
#pragma once

#include "Components/SceneComponent.h"
#include "Systems/TWTypes.h"
#include "TWRig.generated.h"

class ATWItem;
class ATWPawn;
class UStaticMeshComponent;
class UTWHand;

/** 差し込み口。番号がそのまま ITWGrabbable の点番号になる */
UENUM()
enum class ETWSlot : uint8
{
	HipRight,        // 拳銃・回転式
	BackRight,       // 右肩の後ろ: 小銃
	BackLeft,        // 左肩の後ろ: 散弾銃
	Chest,           // K1
	Belt,            // K2
	HipLeft,         // 予備の拳銃(R44)
	Ammo,            // 左腰の弾倉入れ・弾帯。持っている銃に合う弾が出てくる
	Grenade,
	Count
};

UCLASS()
class TIDEWALL_API UTWRig : public USceneComponent, public ITWGrabbable
{
	GENERATED_BODY()

public:
	UTWRig();

	/** 頭の位置と体の向きから腰の位置を決める(首を振っても急に回らない) */
	void Update(double Dt, const FVector& Head, const FRotator& HeadRot, const FVector& Feet, const FVector& Travel);

	bool Holster(ATWItem* Item, ETWSlot Slot);  // 既に何かあれば false
	ATWItem* ItemIn(ETWSlot Slot) const;
	ATWItem* TakeOut(ETWSlot Slot);
	ETWSlot HomeOf(const ATWItem* Item) const;
	FTransform SlotWorld(ETWSlot Slot) const;

	/** 武器ごとの予備弾数。弾倉は中の弾数で数える */
	int32 Reserve(FName WeaponId) const;
	void AddReserve(FName WeaponId, int32 Rounds);
	void ResetReserves();
	void GiveLoadout();

	virtual bool QueryGrab(const UTWHand& Hand, FTWGrabQuery& Out) const override;
	virtual bool BeginGrab(UTWHand& Hand, int32 Point) override;
	virtual void TickGrab(UTWHand& Hand, int32 Point, float Dt) override;
	virtual void EndGrab(UTWHand& Hand, int32 Point) override;

private:
	UPROPERTY() TObjectPtr<UStaticMeshComponent> BeltMesh;
	UPROPERTY(Transient) TArray<TObjectPtr<ATWItem>> Slots;
	TMap<FName, int32> Reserves;
	double BodyYaw = 0.0;
	bool bPlaced = false;

	ATWPawn* Pawn() const;
};
