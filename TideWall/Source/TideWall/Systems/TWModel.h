// FTWModelDef から部品メッシュを組み立て、可動部を動かすコンポーネント
#pragma once

#include "Components/PrimitiveComponent.h"
#include "Components/SceneComponent.h"
#include "Systems/TWModelDef.h"
#include "TWModel.generated.h"

class UStaticMeshComponent;

UENUM()
enum class ETWModelCollision : uint8
{
	None,        // 手に持つ物・飾り
	Solid,       // 乗れる・フックできる動く足場 (WorldDynamic)
	Target       // 弾だけが当たる敵の部品 (Pawn)
};

UCLASS()
class TIDEWALL_API UTWModel : public USceneComponent
{
	GENERATED_BODY()

public:
	UTWModel();

	/** 実行時に部品を生成する。Def は静的テーブルを指すこと */
	void Build(const FTWModelDef* InDef, ETWModelCollision InCollision);
	bool IsBuilt() const { return Def != nullptr; }

	int32 FindPart(const TCHAR* Name) const;
	int32 NumParts() const { return Parts.Num(); }
	UStaticMeshComponent* PartMesh(int32 Part) const;
	/** 衝突したコンポーネントから部品番号を引く */
	int32 PartOf(const UPrimitiveComponent* Component) const;

	/** 定義された動き(cm または度)で姿勢を決める。範囲外は丸める */
	void SetMotion(int32 Part, double Value);
	double Motion(int32 Part) const { return Values.IsValidIndex(Part) ? Values[Part] : 0.0; }
	/** 親からの相対姿勢を直接与える(IK など)。位置は Attach を含まない絶対値 */
	void SetPartRelative(int32 Part, const FTransform& Relative);
	void SetPartWorld(int32 Part, const FTransform& World);
	FTransform PartWorld(int32 Part) const;
	/** その部品だけを隠す(子には及ばない)。隠した部品は当たり判定も消える */
	void SetPartVisible(int32 Part, bool bVisible);

	/** 模型空間の点。無ければ Fallback */
	FVector Point(const TCHAR* Name, const FVector& Fallback = FVector::ZeroVector) const;
	bool HasPoint(const TCHAR* Name) const;
	FVector PointWorld(const TCHAR* Name) const;

	const FTWModelDef* Definition() const { return Def; }

private:
	UPROPERTY(Transient)
	TArray<TObjectPtr<UStaticMeshComponent>> Parts;

	TArray<double> Values;
	const FTWModelDef* Def = nullptr;
	ETWModelCollision Collision = ETWModelCollision::None;
};
