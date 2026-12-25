// 同じメッシュをまとめて描く入れ物。建物・城壁・小物はすべてこれで置く(エディターの Python から作る)
#pragma once

#include "GameFramework/Actor.h"
#include "Systems/TWTypes.h"
#include "TWInstanceSet.generated.h"

class UHierarchicalInstancedStaticMeshComponent;
class UStaticMesh;

UCLASS()
class TIDEWALL_API ATWInstanceSet : public AActor, public ITWSurfaceSource
{
	GENERATED_BODY()

public:
	ATWInstanceSet();

	/** 壁面(ほぼ垂直)・上面・勾配面(屋根)の材質 */
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall") ETWSurface WallSurface = ETWSurface::Stone;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall") ETWSurface FloorSurface = ETWSurface::Stone;
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall") ETWSurface SlopeSurface = ETWSurface::Roof;
	/** ETWSurfaceFlags のビット和 */
	UPROPERTY(EditAnywhere, BlueprintReadWrite, Category = "TideWall") int32 SurfaceFlags = 0;

	/** Python から呼ぶ。以前のインスタンスは捨てる */
	UFUNCTION(BlueprintCallable, Category = "TideWall")
	void SetInstances(UStaticMesh* Mesh, const TArray<FTransform>& Transforms, bool bCollision, bool bCastShadow, float CullDistance);

	UFUNCTION(BlueprintPure, Category = "TideWall")
	int32 NumInstances() const;

	virtual void DescribeSurface(const UPrimitiveComponent* Component, const FVector& Normal, ETWSurface& OutSurface, uint8& OutFlags) const override;

private:
	UPROPERTY(VisibleAnywhere, Category = "TideWall") TObjectPtr<UHierarchicalInstancedStaticMeshComponent> Instances;
};
