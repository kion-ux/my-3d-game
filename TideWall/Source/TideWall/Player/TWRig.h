// 腰と胸の装備。ホルスター、弾倉入れ、弾帯、手榴弾、ナイフの鞘
#pragma once

#include "Components/SceneComponent.h"
#include "Systems/TWTypes.h"
#include "TWRig.generated.h"

class ATWItem;
class ATWPawn;
class UStaticMeshComponent;
class UTWHand;
class UTWSave;
struct FTWWeaponDef;

/** 差し込み口。番号がそのまま ITWGrabbable の点番号になる */
UENUM()
enum class ETWSlot : uint8
{
	HipRight,        // H5 か P9
	BackRight,       // 右肩の後ろ: L8 か C57
	BackLeft,        // 左肩の後ろ: 刀 T1 か散弾銃 S12
	Chest,           // K1
	Belt,            // K2
	HipLeft,         // P9 か R44
	Ammo,            // 左腰の弾倉入れ・弾帯。持っている銃に合う弾が出てくる
	Grenade,         // V4 か G3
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
	/** 保存してある組み合わせの武器を腰と背中に揃え、弾を満たす */
	void GiveLoadout();
	/** 組み合わせを替える。外した武器は手元や床からも消え、残弾は銃ごとに残る。停止中に呼んでもよい */
	void ApplyLoadout(const UTWSave& Save);
	/** その場所に支給している武器の ID。弾倉入れは None */
	FName IssuedIn(ETWSlot Slot) const;
	/** その場所の武器の呼び名(字幕用)。例 ハミングバード */
	FText IssuedName(ETWSlot Slot) const;
	/** この種類の武器を差せる場所か */
	static bool Allows(FName Id, ETWSlot Slot);
	/** 支給してある銃の弾か手榴弾が減っている */
	bool NeedsSupply() const;

	virtual bool QueryGrab(const UTWHand& Hand, FTWGrabQuery& Out) const override;
	virtual bool BeginGrab(UTWHand& Hand, int32 Point) override;
	virtual void TickGrab(UTWHand& Hand, int32 Point, float Dt) override;
	virtual void EndGrab(UTWHand& Hand, int32 Point) override;

private:
	UPROPERTY(Transient) TObjectPtr<UStaticMeshComponent> BeltMesh;
	UPROPERTY(Transient) TObjectPtr<UStaticMeshComponent> SheathMesh;
	/** 背負った刀の鞘 */
	UPROPERTY(Transient) TObjectPtr<UStaticMeshComponent> ScabbardMesh;
	UPROPERTY(Transient) TArray<TObjectPtr<ATWItem>> Slots;
	/** 支給した武器。落としたまま再出撃しても数を増やさず、同じ物を腰へ戻す */
	UPROPERTY(Transient) TArray<TObjectPtr<ATWItem>> Issued;
	TMap<FName, int32> Reserves;
	TArray<FName> Kit;                          // 差し込み口ごとの支給品
	double BodyYaw = 0.0;
	double Eye = 165.0;                         // 床から目までの高さ
	bool bPlaced = false;
	FName LastGun;                              // 最後に手にしていた銃。弾倉入れの中身を決める

	ATWPawn* Pawn() const;
	/** 弾倉入れが今出すべき弾の銃。予備が無くても ID は返す */
	FName AmmoFor(const UTWHand& Hand) const;
	bool Fits(const ATWItem* Item, ETWSlot Slot) const;
	/** 保存の組み合わせを Kit へ写す。素材の無い武器はもう一方で代える */
	void ReadKit(const UTWSave* Save);
	/** Kit に無くなった武器を片付ける */
	void Retire();
	/** 足りない武器を作り、落ちている物を差し直す */
	void Issue();
	ATWItem* SpawnItem(FName Id);
	bool GiveAmmo(UTWHand& Hand);
	void RefillGrenade();
};
