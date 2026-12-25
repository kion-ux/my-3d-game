// 脚の逆運動学と歩容。骨格アニメーションを使わず、機械の脚を地形に合わせて動かす
#pragma once

#include "Core/TWCoreTypes.h"

/** 2 関節 IK。届かないときは伸ばし切った姿勢にする。返り値は膝の位置。Pole は膝を曲げる「向き」(位置ではない) */
FVector TWSolveKnee(const FVector& Hip, const FVector& Foot, double Upper, double Lower, const FVector& Pole, FVector& OutFoot);

/** Dir を +X、Up を +Z 側に向ける回転 */
FQuat TWLookRotation(const FVector& Dir, const FVector& Up);

struct FTWFoot
{
	FVector Home = FVector::ZeroVector;     // 胴体座標での定位置
	int32 Group = 0;                        // 同時に浮く組
	FVector Pos = FVector::ZeroVector;      // ワールド
	FVector From = FVector::ZeroVector;
	FVector To = FVector::ZeroVector;
	FVector Normal = FVector::UpVector;
	FVector ToNormal = FVector::UpVector;
	double T = 1.0;                         // 1 = 接地。浮いていて 0 なら足場が無くぶら下がっている
	bool bPlanted = true;
};

struct FTWGait
{
	TArray<FTWFoot> Feet;
	double StepDistance = 55.0;
	double StepTime = 0.22;
	double StepHeight = 24.0;
	double Lead = 0.16;                     // 速度の先読み(秒)
	int32 Groups = 2;
	int32 ActiveGroup = 0;
	int32 Planted = 0;                      // このフレームで接地した足のビット。足音と砂埃に使う

	void Reset(const FVector& BodyPos, const FQuat& BodyRot);
	void Tick(double Dt, const FVector& BodyPos, const FQuat& BodyRot, const FVector& Velocity, double Drop, const ITWWorldQuery& World);
	/** 接地点から求めた胴体の高さ(各足が Home の高さになる BodyPos.Z)と傾き */
	void BodyPose(const FQuat& BodyRot, double& OutZ, FVector& OutUp) const;

private:
	bool bFresh = true;                     // Reset 直後。次の Tick で足を地面に置く

	bool FindGround(const FTWFoot& Foot, const FVector& Ideal, const FVector& Up, double Drop, const ITWWorldQuery& World, FVector& OutPos, FVector& OutNormal) const;
	bool IsClearToLift(int32 Group) const;
};
