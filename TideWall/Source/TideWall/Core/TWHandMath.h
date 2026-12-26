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

/** 1 フレームのあいだに 2 本の動く線分が最も近づいた様子 */
struct FTWApproach
{
	double Dist = 1e9;                      // 最も近い距離 (cm)
	double T = 0.0;                         // その時刻 0..1
	FVector OnA = FVector::ZeroVector;      // 線分 A の上の点
	FVector OnB = FVector::ZeroVector;
};
/** 線分 A (A0-A1 → A2-A3) と B (B0-B1 → B2-B3) の、フレーム中の最接近。端点は直線的に動くとみなす。誤差 0.5 cm */
FTWApproach TWClosestApproach(const FVector& A0, const FVector& A1, const FVector& A2, const FVector& A3, const FVector& B0, const FVector& B1, const FVector& B2, const FVector& B3);
/**
 * 刃(根元-切先、前と今)が弾(後端-先端、前と今)に Radius 以内まで寄ったか。寄った最初の瞬間を返す。
 * 低いフレームレートでも、刃と弾がすれ違って抜けることはない
 */
bool TWBladeMeetsBolt(const FVector& BaseWas, const FVector& TipWas, const FVector& Base, const FVector& Tip, const FVector& TailWas, const FVector& HeadWas, const FVector& Tail, const FVector& Head, double Radius, FTWApproach& Out);

/** 刃の大振り。切先が速いまま MinAngle を超えて回ったら 1 回だけ成立する(刃の波を放つ) */
struct FTWFullSwing
{
	double MinSpeed = 900.0;                // 切先の速さ (cm/s, 体に対して)
	double MinAngle = 60.0;                 // 度
	// --- 成立した振りの結果
	FVector Forward = FVector::ForwardVector;   // 振りの真ん中で刃が指していた向き。波はこちらへ飛ぶ
	FVector Axis = FVector::UpVector;           // 振りの面の法線。波の弧はこれに垂直な面で広がる
	double Angle = 0.0;                     // いま積んでいる角度(度)

	void Reset();
	/** 毎フレーム。BodyVel は体の移動速度(ダッシュで切先が速く見えるぶんを除く)。成立したフレームだけ true */
	bool Update(double Dt, const FVector& Base, const FVector& Tip, const FVector& BodyVel);
	/** 何かに当たった・弾いた。この振りはもう波にならない */
	void Touch() { bSpent = true; }

private:
	bool bHave = false;
	bool bSpent = false;
	double SlowTime = 0.0;
	FVector PrevTip = FVector::ZeroVector;
	FVector PrevDir = FVector::ForwardVector;
	FVector SumAxis = FVector::ZeroVector;
	FVector SumDir = FVector::ZeroVector;
};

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
