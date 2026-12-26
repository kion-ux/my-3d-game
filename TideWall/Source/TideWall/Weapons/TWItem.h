// 手に持てる物の土台。握る・離す・投げる・腰へ戻る
#pragma once

#include "GameFramework/Actor.h"
#include "Systems/TWTypes.h"
#include "TWItem.generated.h"

class UStaticMesh;
class UStaticMeshComponent;
class UTWHand;
class UTWRig;
class UTWSfx;
class UMaterialInstanceDynamic;
enum class ETWSlot : uint8;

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

	/** 腰や背から抜いてからの秒。拾った物・渡された物は抜いたことにしない */
	double SinceDraw() const { return DrawClock; }
	/** 命中に「どの武器で、抜いて何秒か」を書き込む */
	void Sign(FTWDamage& Damage) const;
	/** 光る線 (スロット MI_Arc_Glow) を 1 つだけの材質にする。無ければ nullptr */
	static UMaterialInstanceDynamic* GlowOf(UStaticMeshComponent* Mesh);
	/** (A, F) の組を (ToA, ToF) へ重ねる回転。F は A とほぼ直角であること */
	static FQuat AlignAxes(const FVector& A, const FVector& F, const FVector& ToA, const FVector& ToF);

	/** 手を離したら腰へ戻る紐が付いている(銃とナイフ) */
	bool bLanyard = false;

	void SetHolstered(UTWRig* Rig);
	/** 物理に任せて落とす */
	virtual void Drop(const FVector& Velocity, const FVector& SpinRad);
	/** 持っている手の今の姿勢へ合わせる。ゲームの停止中は Tick が来ないので、プレイヤーが直接呼ぶ */
	virtual void FollowHand();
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
	/** 落ちたまま LooseLife 秒が過ぎた。既定では消える */
	virtual void OnExpired();

	/** 反対の手へそのまま渡せるか。銃は支え・操作の点が別にあるので渡さない */
	bool bHandOver = true;
	/** 紐で戻り始めるまでの秒数 */
	double ReturnDelay = 1.1;
	/** 0 より大きければ、落ちてからこの秒数で OnExpired */
	double LooseLife = 0.0;

	void SetBody(UStaticMesh* InMesh, bool bShow, float MassKg);
	void StartReturn();
	bool IsReturning() const { return ReturnT >= 0.0; }
	bool TryHolster(const FVector& Palm, const FVector& Spot);
	/** 物理を使わずその場に留める(刺さった刃) */
	void Freeze();
	UTWRig* FindRig() const;
	UTWSfx* Sfx() const;

private:
	bool bOwnFall = false;                      // 当たりを持たないメッシュは自前の弾道で落とす
	bool bFrozen = false;
	FVector FallVelocity = FVector::ZeroVector;
	FVector FallSpin = FVector::ZeroVector;
	int32 Thuds = 0;
	double DrawClock = 1.0e9;
	double ReturnT = -1.0;
	ETWSlot ReturnSlot;
	FTransform ReturnFrom;

	void SetPhysics(bool bOn);
	void TickLoose(double Dt);
	void TickReturn(double Dt);
	bool Fits(ETWSlot Slot) const;
	bool FindFreeSlot(UTWRig& Rig, ETWSlot& Out) const;
};
