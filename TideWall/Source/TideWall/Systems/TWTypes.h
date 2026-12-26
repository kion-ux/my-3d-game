// UE 層で共有する小さな型とインターフェース
#pragma once

#include "CoreMinimal.h"
#include "UObject/Interface.h"
#include "Core/TWCoreTypes.h"
#include "TWTypes.generated.h"

class AActor;
class UPrimitiveComponent;
class UTWHand;

enum class ETWDamageKind : uint8 { Bullet, Blade, Thrown, Blast, Kick };

/** 1 回の命中 */
struct FTWDamage
{
	double Amount = 0.0;
	double Impulse = 0.0;
	double WeakMul = 2.0;                       // 弱点に当たったときの倍率
	FVector Point = FVector::ZeroVector;
	FVector Dir = FVector::ForwardVector;       // 進行方向
	FVector Normal = FVector::UpVector;
	ETWDamageKind Kind = ETWDamageKind::Bullet;
	uint32 Style = 0;                           // ETWStyle のビット和(撃った瞬間のプレイヤーの動き)
	uint32 Weapon = 0;                          // GetTypeHash(ItemId)。同じ倒し方の繰り返しと持ち替えを数える。0 は武器なし
	double SinceDraw = 1e9;                     // その武器を手にしてからの秒(居合)
	bool bVortex = false;                       // 渦手榴弾の吸引か爆縮
	bool bWeak = false;                         // 受けた側が書き込む
	bool bKilled = false;                       // 受けた側が書き込む
};

UINTERFACE(MinimalAPI)
class UTWShootable : public UInterface
{
	GENERATED_BODY()
};

/** 弾・刃・爆発を受けるもの(敵、的、タンク、鐘、フック金具など) */
class ITWShootable
{
	GENERATED_BODY()

public:
	/** 実際に入った量を返す */
	virtual double TakeShot(FTWDamage& Damage, UPrimitiveComponent* Component) = 0;
};

UINTERFACE(MinimalAPI)
class UTWSurfaceSource : public UInterface
{
	GENERATED_BODY()
};

/** 当たった面の材質と性質を答えるもの。実装しないアクターは石として扱う */
class ITWSurfaceSource
{
	GENERATED_BODY()

public:
	virtual void DescribeSurface(const UPrimitiveComponent* Component, const FVector& Normal, ETWSurface& OutSurface, uint8& OutFlags) const = 0;
};

/** 手で握れる点の候補 */
struct FTWGrabQuery
{
	int32 Point = 0;                            // 相手側で意味を決める番号
	double Score = 1.0e9;                       // cm 相当。小さいほど優先
	FVector At = FVector::ZeroVector;           // 光らせる位置
};

UINTERFACE(MinimalAPI)
class UTWGrabbable : public UInterface
{
	GENERATED_BODY()
};

/**
 * 手で握れるもの(武器、弾倉、レバー、ジップラインの握り、腰のホルスター)。
 * 手は握った瞬間に BeginGrab、握っている間毎フレーム TickGrab、離した瞬間に EndGrab を呼ぶ。
 * どれも UTWHand 側の状態を書き換えてよい(持ち替え・強制的に離させる等)。
 */
class ITWGrabbable
{
	GENERATED_BODY()

public:
	virtual bool QueryGrab(const UTWHand& Hand, FTWGrabQuery& Out) const = 0;
	virtual bool BeginGrab(UTWHand& Hand, int32 Point) = 0;
	virtual void TickGrab(UTWHand& Hand, int32 Point, float Dt) = 0;
	virtual void EndGrab(UTWHand& Hand, int32 Point) = 0;
};
