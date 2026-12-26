// 区域。箱の内外だけを調べ、物理のトリガーは使わない
#pragma once

#include "GameFramework/Actor.h"
#include "TWZone.generated.h"

UENUM(BlueprintType)
enum class ETWZoneKind : uint8
{
	Hub,
	Tower0,
	Tower1,
	Tower2,
	BossArena,
	Water,       // 泳げない深い水。落ちたら最後の足場へ戻す
	OutOfWorld
};

UCLASS()
class TIDEWALL_API ATWZone : public AActor
{
	GENERATED_BODY()

public:
	ATWZone();
	virtual void BeginPlay() override;
	virtual void EndPlay(const EEndPlayReason::Type EndPlayReason) override;

	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall") ETWZoneKind ZoneKind = ETWZoneKind::Hub;
	/** 箱の半分の大きさ (cm, アクターの向きに従う) */
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall") FVector HalfSize = FVector(500.0, 500.0, 300.0);

	bool Contains(const FVector& P) const;
	/** 箱の表面までの距離。中なら 0 */
	double Distance(const FVector& P) const;
};
