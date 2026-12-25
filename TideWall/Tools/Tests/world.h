// 試験用の世界。凸の部品・閉じた三角形メッシュ・動く部品に対して、カプセル/球/線を解析的に(刻まずに)掃引する。
//
// 約束
// - 掃引の開始時に 1e-4 cm を超えて重なっていれば bHit=bStartPenetrating=true, Time=0。Normal*Depth だけ動かすと離れる。
//   複数と重なるときは最も深いもの。離れる向きへの掃引でも報告する(UE と同じ)。
// - ちょうど触れている状態から離れる・沿って動く掃引は当たらない。押し込む掃引は Time=0 で当たる。
// - Location は「触れた瞬間」の中心で、引き戻しはしない。隙間は呼ぶ側が取る。
// - 長さ 0 の掃引は重なり判定だけを行う。
// - 線は面の表からだけ当たる。固体の中から始まると bStartPenetrating (Normal は最寄りの外向き)。
#pragma once

#include <memory>
#include <vector>

#include "Core/TWCoreTypes.h"

struct FTestMaterial
{
	ETWSurface Surface = ETWSurface::Stone;
	uint8 Flags = ETWSurfaceFlags::None;

	FTestMaterial(ETWSurface InSurface = ETWSurface::Stone, uint8 InFlags = ETWSurfaceFlags::None) : Surface(InSurface), Flags(InFlags) {}
};

struct FTestPiece;

class FTestWorld : public ITWWorldQuery
{
public:
	FTestWorld();
	virtual ~FTestWorld() override;
	FTestWorld(const FTestWorld&) = delete;
	FTestWorld& operator=(const FTestWorld&) = delete;

	// --- 静的な部品。返り値は部品番号
	int32 AddBox(const FVector& Center, const FVector& HalfExtent, const FQuat& Rotation = FQuat::Identity, FTestMaterial Material = {});
	int32 AddBoxMinMax(const FVector& Min, const FVector& Max, FTestMaterial Material = {});
	/** 上面が Z の広い床 */
	int32 AddGround(double Z = 0.0, double HalfSize = 50000.0, FTestMaterial Material = {});
	/** 点群の凸包 */
	int32 AddConvex(const TArray<FVector>& Points, FTestMaterial Material = {});
	/** XY の凸多角形を Z0..Z1 に立ち上げた柱 */
	int32 AddPrism(const TArray<FVector2D>& Footprint, double Z0, double Z1, FTestMaterial Material = {});
	/** 正 Sides 角柱 */
	int32 AddColumn(const FVector& Base, double Radius, double Height, int32 Sides, FTestMaterial Material = {});
	/** +X へ上る坂。Base は低い側の辺の中央 */
	int32 AddRamp(const FVector& Base, double YawDeg, double Length, double Rise, double Width, FTestMaterial Material = {});
	/** 三角形メッシュ。bClosed なら面の向きは自動で外向きに揃う(全体が一貫していればどちら回りでもよい)。false は厚みのない両面の板 */
	int32 AddMesh(const TArray<FVector>& Vertices, const TArray<int32>& Triangles, FTestMaterial Material = {}, bool bClosed = true);
	/** 部品を消す・戻す(壊れる壁) */
	void SetPieceEnabled(int32 Piece, bool bEnabled);
	void Clear();

	// --- 動く部品。返り値は Body 番号
	int32 AddBody(const FVector& HalfExtent, const FVector& Location, const FQuat& Rotation = FQuat::Identity, FTestMaterial Material = {});
	int32 AddConvexBody(const TArray<FVector>& LocalPoints, const FVector& Location, const FQuat& Rotation = FQuat::Identity, FTestMaterial Material = {});
	/** cm/s と、ワールド軸まわりの rad/s */
	void SetBodyVelocity(int32 Body, const FVector& Velocity, const FVector& AngularVelocity = FVector::ZeroVector);
	/** 時刻 → 姿勢。速度は Advance の差分から求まる */
	void SetBodyPath(int32 Body, TFunction<FTransform(double)> Path);
	/** 瞬間移動。速度は変わらない */
	void SetBodyPose(int32 Body, const FVector& Location, const FQuat& Rotation);
	void DestroyBody(int32 Body);
	const FTransform& BodyPose(int32 Body) const;
	/** 動く部品を Dt 進める。FTWMover::Tick の前に呼ぶ */
	void Advance(double Dt);
	double Time() const { return Now; }

	// --- 検査用
	/** 今その場所で重なっている深さ (cm)。離れていれば 0 */
	double Penetration(const FVector& Center, double Radius, double HalfHeight, FTWHit* Out = nullptr) const;
	/** 表面までの距離。重なっていれば負の深さ */
	double Clearance(const FVector& Center, double Radius, double HalfHeight, double MaxDistance = 200.0) const;
	bool IsInsideSolid(const FVector& P) const;
	int32 NumPieces() const;
	mutable int64 NumQueries = 0;

	// --- ITWWorldQuery
	virtual bool SweepCapsule(const FVector& From, const FVector& To, double Radius, double HalfHeight, FTWHit& Out) const override;
	virtual bool SweepSphere(const FVector& From, const FVector& To, double Radius, FTWHit& Out) const override;
	virtual bool LineTrace(const FVector& From, const FVector& To, FTWHit& Out) const override;
	virtual FVector BodyVelocityAt(int32 Body, const FVector& P) const override;
	virtual FVector WorldToBody(int32 Body, const FVector& World) const override;
	virtual FVector BodyToWorld(int32 Body, const FVector& Local) const override;
	/** INDEX_NONE(静的な世界)は常に有効 */
	virtual bool IsBodyValid(int32 Body) const override;

private:
	struct FBody;
	struct FImpl;
	std::unique_ptr<FImpl> Impl;
	double Now = 0.0;

	bool Sweep(const FVector& From, const FVector& To, double Radius, double SegHalf, FTWHit& Out) const;
	int32 AddPiece(std::unique_ptr<FTestPiece> Piece, FTestMaterial Material);
	void PlaceBody(FBody& Body);
};
