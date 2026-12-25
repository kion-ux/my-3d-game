// 経路グラフとフック金具・出現位置の一覧。Python が layout.json から流し込み、レベルに保存される
#pragma once

#include "Core/TWNav.h"
#include "GameFramework/Actor.h"
#include "TWNavData.generated.h"

UCLASS()
class TIDEWALL_API ATWNavData : public AActor
{
	GENERATED_BODY()

public:
	ATWNavData();
	virtual void BeginPlay() override;
	virtual void EndPlay(const EEndPlayReason::Type EndPlayReason) override;

	/** 節点。Kinds は ETWNavKind、同じ長さ */
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall") TArray<FVector> NodePositions;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall") TArray<int32> NodeKinds;
	/** 連結。3 個ずつ (始点, 終点, ETWNavLink)。逆向きは別に書く */
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall") TArray<int32> LinkTriples;
	/** 動かないフック金具(ワールド座標) */
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall") TArray<FVector> HookPoints;
	/** 敵の出現候補。4 個ずつ (段階 0..2 と 3=ボス, 種別 ETWEnemy, 位置番号 SpawnPositions, 予備 0) */
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall") TArray<int32> SpawnTable;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall") TArray<FVector> SpawnPositions;
	/** 復帰地点(足元)。0=工房 1..3=各塔 4=ボス。向きは度 */
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall") TArray<FVector> RespawnPositions;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall") TArray<float> RespawnYaws;
	/** 案内の目標点。0..2=各塔の制御盤 3=ボス広場 */
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall") TArray<FVector> Objectives;

	const FTWNavGraph& Graph() const { return Nav; }
	/** 段階と種別に合う出現位置を選ぶ。プレイヤーから近すぎず見えにくい所を優先 */
	bool PickSpawn(int32 Stage, int32 Kind, const FVector& Player, const FVector& PlayerDir, uint32 Seed, FVector& Out) const;

private:
	FTWNavGraph Nav;
};
