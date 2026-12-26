// 敵弾。見てから避けられる速さの光弾を 1 つのアクターでまとめて動かす
#pragma once

#include "GameFramework/Actor.h"
#include "TWBolts.generated.h"

class ATWEnemy;
class UInstancedStaticMeshComponent;

UCLASS()
class TIDEWALL_API ATWBolts : public AActor
{
	GENERATED_BODY()

public:
	ATWBolts();
	virtual void BeginPlay() override;
	virtual void Tick(float DeltaSeconds) override;

	static ATWBolts* Get(const UObject* Context);
	void Launch(const FVector& From, const FVector& Velocity, double Damage, double Radius, AActor* Source);
	void Clear();

	/**
	 * 刃 A-B から Radius 以内の敵弾を弾き返す。返した弾は 1.6 倍の速さで、Aim(単位ベクトル)から 25 度以内で最も近い向きの敵へ飛び、
	 * 威力 45、技 Deflect で当たる。返した数。By は弾いた人か物で、自分の弾には当たらない
	 */
	int32 Deflect(const FVector& A, const FVector& B, double Radius, const FVector& Aim, AActor* By);
	/** 渦に吸い込む。毎フレーム実時間の Dt で呼ぶ。中心に着いた弾は消える */
	void Pull(const FVector& At, double Radius, double Dt);

private:
	struct FBolt
	{
		FVector P = FVector::ZeroVector;
		FVector V = FVector::ZeroVector;
		double Damage = 8.0;
		double Radius = 9.0;
		double Life = 6.0;
		bool bWhizzed = false;
		TWeakObjectPtr<AActor> Source;
		FVector Was = FVector::ZeroVector;      // 前のフレームの位置
		bool bReturned = false;                 // 弾き返された。敵に当たり、集中しても遅くならない
		bool bGrazed = false;
		uint32 Style = 0;
		uint32 Weapon = 0;
		TWeakObjectPtr<ATWEnemy> Target;        // 返した弾が追う相手
	};

	UPROPERTY() TObjectPtr<UInstancedStaticMeshComponent> Cores;
	TArray<FBolt> Bolts;
	TArray<FTransform> Scratch;                 // 毎フレームの確保を避ける
	int32 Shown = 0;
	TArray<uint8> Tints;                        // 今の色。0=敵の橙 1=返した弾の青緑

	/** 返した弾を進める。消えるなら true */
	bool TickReturned(FBolt& Bolt, double Dt);
	void Paint(int32 Slot, bool bReturned);
};
