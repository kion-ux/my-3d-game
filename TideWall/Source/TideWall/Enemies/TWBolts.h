// 敵弾。見てから避けられる速さの光弾を 1 つのアクターでまとめて動かす
#pragma once

#include "GameFramework/Actor.h"
#include "TWBolts.generated.h"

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
	};

	UPROPERTY() TObjectPtr<UInstancedStaticMeshComponent> Cores;
	TArray<FBolt> Bolts;
	TArray<FTransform> Scratch;                 // 毎フレームの確保を避ける
	int32 Shown = 0;
};
