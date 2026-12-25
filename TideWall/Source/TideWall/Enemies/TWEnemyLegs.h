// 機械の脚と可動部の小道具: 模型の定義から脚の部品を見つけ、FTWGait の足先に合わせて曲げる
#pragma once

#include "Core/TWLimbs.h"

class UTWModel;
struct FTWModelDef;

namespace TWEnemyMath
{
	/** A から B への最短の角度差 (-180..180) */
	double DeltaDeg(double A, double B);
	/** Now を Goal へ最大 MaxStep だけ近づける */
	double Approach(double Now, double Goal, double MaxStep);
	double ApproachDeg(double Now, double Goal, double MaxStep);
	double YawOf(const FVector& Dir);
	double PitchOf(const FVector& Dir);
	double Smooth(double T);
	/** 部品の、模型空間での初期位置 */
	FVector RestPosition(const FTWModelDef& Def, int32 Part);
	/** 名前が Prefix で始まる部品を表の順に集める */
	void PartsStarting(const FTWModelDef& Def, const TCHAR* Prefix, TArray<int32>& Out);
}

struct FTWLeg
{
	int32 Base = INDEX_NONE;                    // 付け根を持つ部品
	int32 Upper = INDEX_NONE;
	int32 Lower = INDEX_NONE;
	int32 Foot = INDEX_NONE;
	FVector Attach = FVector::ZeroVector;       // Base の座標で見た付け根
	FVector Pole = FVector::BackwardVector;     // 膝を曲げる向き(胴体座標)
	FQuat UpperRest = FQuat::Identity;          // 「骨の向きと曲げ面」から部品の姿勢への変換
	FQuat LowerRest = FQuat::Identity;
	double UpperLen = 50.0;
	double LowerLen = 50.0;
	double Sole = 0.0;                          // 足首から足裏まで
};

struct FTWLegs
{
	TArray<FTWLeg> Legs;

	/** hip_i / foot_i / leg_i_len / leg_i_pole の点と部品の並びから脚を組み、歩容の足を用意する */
	void Init(const UTWModel& Model, double Scale, FTWGait& Gait);
	void Pose(UTWModel& Model, const FTWGait& Gait, const FQuat& Body) const;
	FVector HipWorld(const UTWModel& Model, int32 Leg) const;
};
