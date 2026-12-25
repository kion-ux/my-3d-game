// FTWMover などのコアから UE の衝突世界を引くための橋渡し
#pragma once

#include "CoreMinimal.h"
#include "Core/TWCoreTypes.h"

class AActor;
class UPrimitiveComponent;
class UWorld;
struct FCollisionShape;
struct FHitResult;

class FTWUEWorldQuery final : public ITWWorldQuery
{
public:
	void Init(UWorld* InWorld);
	void Ignore(const AActor* Actor);
	/** 動く物体の前回/今回の姿勢を更新する。移動処理の前に毎フレーム 1 度呼ぶ */
	void BeginFrame(double Dt);

	virtual bool SweepCapsule(const FVector& From, const FVector& To, double Radius, double HalfHeight, FTWHit& Out) const override;
	virtual bool SweepSphere(const FVector& From, const FVector& To, double Radius, FTWHit& Out) const override;
	virtual bool LineTrace(const FVector& From, const FVector& To, FTWHit& Out) const override;
	virtual FVector BodyVelocityAt(int32 Body, const FVector& P) const override;
	virtual FVector WorldToBody(int32 Body, const FVector& World) const override;
	virtual FVector BodyToWorld(int32 Body, const FVector& Local) const override;
	virtual bool IsBodyValid(int32 Body) const override;

	UPrimitiveComponent* BodyComponent(int32 Body) const;

	/** 当たった面の材質と性質。アクターが ITWSurfaceSource なら聞き、違えば傾きから推定する */
	static void Describe(const FHitResult& Hit, ETWSurface& OutSurface, uint8& OutFlags);

private:
	struct FBody
	{
		TWeakObjectPtr<UPrimitiveComponent> Component;
		FTransform Prev;
		FTransform Now;
		double LastUsed = 0.0;
	};

	TWeakObjectPtr<UWorld> World;
	TArray<TWeakObjectPtr<const AActor>> Ignored;
	mutable TArray<FBody> Bodies;               // 番号は使用中に変わらない
	double Clock = 0.0;
	double LastDt = 1.0 / 72.0;
	mutable FVector LastAt = FVector::ZeroVector;   // 最後に調べた場所。周りの動く物を先に覚えるため
	mutable bool bAsked = false;
	double ScoutLeft = 0.0;

	const FBody* Use(int32 Body) const;
	int32 BodyFor(UPrimitiveComponent* Component) const;
	void Convert(const FHitResult& Hit, FTWHit& Out) const;
	bool Sweep(const FVector& From, const FVector& To, const FCollisionShape& Shape, double Radius, double HalfHeight, FTWHit& Out) const;
	/** 重なりだけを調べ、最も深い相手と押し出す向きを答える */
	bool Overlap(const FVector& At, const FCollisionShape& Shape, double Radius, double HalfHeight, const FHitResult* Known, FTWHit& Out) const;
	void Scout() const;
};
