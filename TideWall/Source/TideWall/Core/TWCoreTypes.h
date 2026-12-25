// TIDEWALL コア: エンジンの世界に触れない純粋ロジックの共通型。
// Core/ 以下は CoreMinimal.h だけに依存し、Tools/Tests の軽量シムでそのまま単体テストできる。
#pragma once

#include "CoreMinimal.h"
#include "TWCoreTypes.generated.h"

/** 足音・弾痕・火花の出し分けに使う材質 */
UENUM(BlueprintType)
enum class ETWSurface : uint8
{
	Stone,
	Plaster,
	Wood,
	Roof,
	Metal,
	Water,
	Foliage,
	Count
};

/** 当たった面の性質 */
namespace ETWSurfaceFlags
{
	enum Type : uint8
	{
		None = 0,
		NoHook = 1 << 0,      // フックが刺さらない(ガラス・水)
		NoWallRun = 1 << 1,
		Climb = 1 << 2,       // どこでも掴んで登れる(はしご・蔦・配管)
		Enemy = 1 << 3,
		Hurt = 1 << 4         // 触れると危険(蒸気・放水)
	};
}

struct FTWHit
{
	bool bHit = false;
	bool bStartPenetrating = false;
	double Time = 1.0;                              // 0..1
	FVector Location = FVector::ZeroVector;         // 掃引形状の中心
	FVector Point = FVector::ZeroVector;            // 接触点
	FVector Normal = FVector::UpVector;             // 形状を押し返す向き
	double Depth = 0.0;                             // めり込み量 (bStartPenetrating のとき)
	int32 Body = INDEX_NONE;                        // 動く物体の番号。静的物は INDEX_NONE
	ETWSurface Surface = ETWSurface::Stone;
	uint8 Flags = ETWSurfaceFlags::None;
};

/**
 * 世界への問い合わせ窓口。UE では UWorld の Sweep/LineTrace、テストでは三角形メッシュで実装する。
 * 単位は cm、+Z が上。カプセルは常に直立。
 */
class ITWWorldQuery
{
public:
	virtual ~ITWWorldQuery() = default;

	virtual bool SweepCapsule(const FVector& From, const FVector& To, double Radius, double HalfHeight, FTWHit& Out) const = 0;
	virtual bool SweepSphere(const FVector& From, const FVector& To, double Radius, FTWHit& Out) const = 0;
	virtual bool LineTrace(const FVector& From, const FVector& To, FTWHit& Out) const = 0;

	/** 動く物体 Body に固定された点 P の速度 (cm/s)。静的なら 0 */
	virtual FVector BodyVelocityAt(int32 Body, const FVector& P) const = 0;
	virtual FVector WorldToBody(int32 Body, const FVector& World) const = 0;
	virtual FVector BodyToWorld(int32 Body, const FVector& Local) const = 0;
	/** 壊れたり消えたりして無効になった物体なら false */
	virtual bool IsBodyValid(int32 Body) const = 0;
};

/** フレームレートに依存しない指数補間の係数 */
inline double TWExpAlpha(double Rate, double Dt)
{
	return 1.0 - FMath::Exp(-Rate * Dt);
}

inline FVector TWHorizontal(const FVector& V)
{
	return FVector(V.X, V.Y, 0.0);
}

/** 向き Dir を軸 Axis に垂直な平面へ落として正規化。退化時は Fallback */
inline FVector TWPlanar(const FVector& Dir, const FVector& Axis, const FVector& Fallback)
{
	const FVector P = Dir - Axis * FVector::DotProduct(Dir, Axis);
	const double L = P.Size();
	return L > 1e-4 ? P / L : Fallback;
}

/** 乱数。リプレイとテストのため決定的にする */
struct FTWRandom
{
	uint32 S = 0x9E3779B9u;
	explicit FTWRandom(uint32 Seed = 1) { S = Seed * 747796405u + 2891336453u; }
	uint32 Next()
	{
		S = S * 747796405u + 2891336453u;
		const uint32 W = ((S >> ((S >> 28u) + 4u)) ^ S) * 277803737u;
		return (W >> 22u) ^ W;
	}
	double Unit() { return Next() / 4294967296.0; }                     // 0 以上 1 未満
	double Range(double A, double B) { return A + (B - A) * Unit(); }
	int32 Index(int32 N) { return N > 0 ? static_cast<int32>(Next() % static_cast<uint32>(N)) : 0; }
};
