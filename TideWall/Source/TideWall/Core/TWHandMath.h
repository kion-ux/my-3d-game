// 手の演算: 両手構え、投擲速度、斬撃判定、装着の吸い付き
#pragma once

#include "Core/TWCoreTypes.h"

/**
 * 両手構えの姿勢。主手の位置を軸に、武器の「握り→支え」の線を両手を結ぶ線へ合わせる。
 * ロールは主手の上方向から取るので、手首をひねれば銃も傾く。
 */
FQuat TWTwoHandAim(const FVector& MainPos, const FQuat& MainRot, const FVector& OffPos, const FVector& SupportLocal, double MaxDeviationDeg, bool& bOutValid);

/** 直近の手の軌跡から、離した瞬間の速度と回転を推定する */
struct FTWThrowTracker
{
	static constexpr int32 Num = 12;
	FVector P[Num];
	FQuat Q[Num];
	double T[Num];
	int32 Count = 0;
	int32 Head = 0;
	double Clock = 0.0;

	void Reset();
	void Push(double Dt, const FVector& Pos, const FQuat& Rot);
	/** 直近 Window 秒の最小二乗速度。ノイズ 1 標本に引きずられない */
	FVector Velocity(double Window = 0.09) const;
	/** 角速度 (rad/s, ワールド軸) */
	FVector AngularVelocity(double Window = 0.09) const;
};

enum class ETWBladeHit : uint8 { None, Slash, Stab };

/** 刃の速度と向きから斬り・突きを判定し、威力の倍率を返す */
ETWBladeHit TWClassifyBlade(const FVector& TipVelocity, const FVector& BladeDir, const FVector& EdgeDir, double& OutPower);

/** 弾倉を挿入口へ吸い付かせる判定。0..1 の挿入量を返し、1 で装着完了 */
struct FTWMagSeat
{
	double Radius = 7.0;               // 口からこの距離で捕まえる (cm)
	double Angle = 42.0;               // 許す傾き(度)
	double Depth = 7.0;                // 口から奥まで (cm)
	bool bCaptured = false;

	/** Mouth/Dir は挿入口の位置と押し込む向き、MagTop/MagAxis は弾倉の上端と上向き */
	double Update(const FVector& Mouth, const FVector& Dir, const FVector& MagTop, const FVector& MagAxis);
};
