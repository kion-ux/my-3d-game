// 手の演算の実装: 両手構え、投擲の最小二乗、斬り・突きの判定、弾倉の吸い付き
#include "Core/TWHandMath.h"

namespace TWHandDetail
{
	constexpr double MinSpan = 3.0;              // 両手がこれより近いと向きが定まらない (cm)
	constexpr double OldestWeight = 0.35;        // 離す瞬間に近い標本ほど重く見る
	constexpr double OutlierRatio = 8.0;
	constexpr double ReleaseScale = 1.4;

	struct FLine
	{
		FVector Slope = FVector::ZeroVector;
		double Error = 0.0;                      // 重みつき残差平方和 / 自由度
	};

	/** 重みつき直線当てはめの傾き。Skip 番の標本は使わない */
	inline FLine FitLine(const double* T, const FVector* V, int32 Count, int32 Skip)
	{
		FLine Out;
		const double Span = FMath::Max(T[Count - 1] - T[0], 1e-9);
		double Sum = 0.0;
		double MeanT = 0.0;
		FVector MeanV = FVector::ZeroVector;
		int32 Used = 0;
		for (int32 Index = 0; Index < Count; ++Index)
		{
			if (Index != Skip)
			{
				const double W = OldestWeight + (1.0 - OldestWeight) * (T[Index] - T[0]) / Span;
				Sum += W;
				MeanT += T[Index] * W;
				MeanV += V[Index] * W;
				++Used;
			}
		}
		if (Used < 2)
		{
			return Out;
		}
		MeanT /= Sum;
		MeanV /= Sum;
		double Variance = 0.0;
		FVector Cross = FVector::ZeroVector;
		for (int32 Index = 0; Index < Count; ++Index)
		{
			if (Index != Skip)
			{
				const double W = OldestWeight + (1.0 - OldestWeight) * (T[Index] - T[0]) / Span;
				const double D = T[Index] - MeanT;
				Variance += W * D * D;
				Cross += (V[Index] - MeanV) * (W * D);
			}
		}
		if (Variance < 1e-12)
		{
			return Out;
		}
		Out.Slope = Cross / Variance;
		for (int32 Index = 0; Index < Count; ++Index)
		{
			if (Index != Skip)
			{
				const double W = OldestWeight + (1.0 - OldestWeight) * (T[Index] - T[0]) / Span;
				Out.Error += W * (V[Index] - MeanV - Out.Slope * (T[Index] - MeanT)).SizeSquared();
			}
		}
		Out.Error /= FMath::Max(Used - 2, 1);
		return Out;
	}

	/** 1 標本だけ外すと誤差が激減するなら、それは追跡の飛びとみなして捨てる。Floor は当然ある誤差(分散) */
	inline FVector RobustSlope(const double* T, const FVector* V, int32 Count, double Floor)
	{
		if (Count < 2)
		{
			return FVector::ZeroVector;
		}
		const FLine All = FitLine(T, V, Count, INDEX_NONE);
		if (Count < 4)
		{
			return All.Slope;
		}
		FLine Best = All;
		for (int32 Skip = 0; Skip < Count; ++Skip)
		{
			const FLine Without = FitLine(T, V, Count, Skip);
			if (Without.Error < Best.Error)
			{
				Best = Without;
			}
		}
		return All.Error > OutlierRatio * (Best.Error + Floor) ? Best.Slope : All.Slope;
	}

	/** 角度の大きさを持つ回転軸(ラジアン、近い方の回り) */
	inline FVector RotationVector(const FQuat& Q)
	{
		const double Sign = Q.W < 0.0 ? -1.0 : 1.0;
		const FVector V(Q.X * Sign, Q.Y * Sign, Q.Z * Sign);
		const double S = V.Size();
		return S > 1e-9 ? V * (2.0 * FMath::Atan2(S, Q.W * Sign) / S) : V * 2.0;
	}

	inline double CosDeg(double Degrees)
	{
		return FMath::Cos(FMath::DegreesToRadians(Degrees));
	}
}

FQuat TWTwoHandAim(const FVector& MainPos, const FQuat& MainRot, const FVector& OffPos, const FVector& SupportLocal, double MaxDeviationDeg, bool& bOutValid)
{
	bOutValid = false;
	const FVector Line = OffPos - MainPos;
	const double LineSize = Line.Size();
	const double SupportSize = SupportLocal.Size();
	if (!(LineSize >= TWHandDetail::MinSpan) || !(SupportSize >= TWHandDetail::MinSpan))
	{
		return MainRot;
	}
	const FQuat Main = MainRot.GetNormalized();
	const FVector Along = Line / LineSize;
	const FVector Own = Main.RotateVector(SupportLocal / SupportSize);
	if (FVector::DotProduct(Along, Own) < -0.99)
	{
		return MainRot;                          // 真後ろでは回す向きが決まらない
	}

	// 握り→支えの線を両手の線へ重ね、残る自由度(線まわりのねじれ)で上方向を主手に合わせる
	const FQuat Swing = FQuat::FindBetweenNormals(Own, Along) * Main;
	const FVector Up = TWPlanar(Swing.RotateVector(FVector::UpVector), Along, FVector::ZeroVector);
	const FVector WantUp = TWPlanar(Main.RotateVector(FVector::UpVector), Along, FVector::ZeroVector);
	const double Twist = FMath::Atan2(FVector::DotProduct(Along, FVector::CrossProduct(Up, WantUp)), FVector::DotProduct(Up, WantUp));
	const FQuat Aim = (FQuat(Along, Twist) * Swing).GetNormalized();

	const double Facing = FVector::DotProduct(Aim.RotateVector(FVector::ForwardVector), Main.RotateVector(FVector::ForwardVector));
	if (!(Facing >= TWHandDetail::CosDeg(FMath::Clamp(MaxDeviationDeg, 0.0, 180.0))))
	{
		return MainRot;
	}
	bOutValid = true;
	return Aim;
}

// --- 投擲

void FTWThrowTracker::Reset()
{
	Count = 0;
	Head = 0;
	Clock = 0.0;
}

void FTWThrowTracker::Push(double Dt, const FVector& Pos, const FQuat& Rot)
{
	if (Pos.ContainsNaN() || Rot.ContainsNaN())
	{
		return;
	}
	if (Dt > 0.0)
	{
		Clock += Dt;
	}
	else if (Count > 0)
	{
		Head = (Head + Num - 1) % Num;           // 時間が進んでいなければ最後の標本を置き換える
		--Count;
	}
	P[Head] = Pos;
	Q[Head] = Rot.GetNormalized();
	T[Head] = Clock;
	Head = (Head + 1) % Num;
	Count = FMath::Min(Count + 1, Num);
}

FVector FTWThrowTracker::Velocity(double Window) const
{
	double Time[Num];
	FVector Value[Num];
	int32 Used = 0;
	for (int32 Index = 0; Index < Count; ++Index)
	{
		const int32 At = (Head + Num - Count + Index) % Num;
		if (T[At] >= Clock - Window - 1e-6)
		{
			Time[Used] = T[At] - Clock;
			Value[Used] = P[At];
			++Used;
		}
	}
	return TWHandDetail::RobustSlope(Time, Value, Used, 0.02);
}

FVector FTWThrowTracker::AngularVelocity(double Window) const
{
	double Time[Num];
	FVector Value[Num];
	int32 Used = 0;
	int32 Last = 0;
	for (int32 Index = 0; Index < Count; ++Index)
	{
		const int32 At = (Head + Num - Count + Index) % Num;
		if (T[At] >= Clock - Window - 1e-6)
		{
			// 隣り合う標本の差を積み上げる。1 回転を超えても途切れない
			Time[Used] = T[At] - Clock;
			Value[Used] = Used > 0 ? Value[Used - 1] + TWHandDetail::RotationVector(Q[At] * Q[Last].Inverse()) : FVector::ZeroVector;
			Last = At;
			++Used;
		}
	}
	return TWHandDetail::RobustSlope(Time, Value, Used, 0.0004);
}

// --- 刃

ETWBladeHit TWClassifyBlade(const FVector& TipVelocity, const FVector& BladeDir, const FVector& EdgeDir, double& OutPower)
{
	OutPower = 0.0;
	const double Speed = TipVelocity.Size();
	if (!(Speed >= 220.0))
	{
		return ETWBladeHit::None;
	}
	const FVector Travel = TipVelocity / Speed;
	const double Along = FVector::DotProduct(Travel, BladeDir.GetSafeNormal());
	if (Along >= TWHandDetail::CosDeg(32.0))
	{
		OutPower = FMath::Clamp(Speed / 380.0, 0.0, 2.0);
		return ETWBladeHit::Stab;
	}
	const double Edge = FVector::DotProduct(Travel, EdgeDir.GetSafeNormal());
	if (Speed >= 260.0 && FMath::Abs(Along) <= TWHandDetail::CosDeg(45.0) && Edge >= TWHandDetail::CosDeg(65.0))
	{
		OutPower = FMath::Clamp(Speed / 500.0, 0.0, 2.0);
		return ETWBladeHit::Slash;
	}
	return ETWBladeHit::None;
}

// --- 弾倉の装着

double FTWMagSeat::Update(const FVector& Mouth, const FVector& Dir, const FVector& MagTop, const FVector& MagAxis)
{
	const FVector Axis = Dir.GetSafeNormal();
	const FVector Offset = MagTop - Mouth;
	const double Along = FVector::DotProduct(Offset, Axis);
	if (!bCaptured)
	{
		const double Facing = FVector::DotProduct(MagAxis.GetSafeNormal(), Axis);
		bCaptured = Offset.Size() <= Radius && Facing >= TWHandDetail::CosDeg(Angle);
	}
	else
	{
		// 奥へ押し込み過ぎた分は離脱に数えない。横へ外れるか、手前へ引き抜いたときだけ放す
		const FVector Away = Offset - Axis * FMath::Max(Along, 0.0);
		bCaptured = Away.Size() <= Radius * TWHandDetail::ReleaseScale;
	}
	return bCaptured ? FMath::Clamp(Along / FMath::Max(Depth, 0.1), 0.0, 1.0) : 0.0;
}
