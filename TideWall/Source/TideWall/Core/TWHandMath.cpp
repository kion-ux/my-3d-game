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

// --- 動く線分どうし

namespace TWHandDetail
{
	constexpr double MinTimeStep = 1.0 / 256.0;

	/** 2 本の線分の最も近い点 */
	inline double SegmentGap(const FVector& P0, const FVector& P1, const FVector& Q0, const FVector& Q1, FVector& OutP, FVector& OutQ)
	{
		const FVector U = P1 - P0;
		const FVector V = Q1 - Q0;
		const FVector W = P0 - Q0;
		const double A = U.SizeSquared();
		const double B = V.SizeSquared();
		const double C = FVector::DotProduct(U, V);
		const double Pu = FVector::DotProduct(U, W);
		const double Pv = FVector::DotProduct(V, W);
		double S = 0.0;
		double T = 0.0;
		if (A > 1e-12 && B > 1e-12)
		{
			const double Den = A * B - C * C;
			S = Den > 1e-9 * A * B ? FMath::Clamp((C * Pv - Pu * B) / Den, 0.0, 1.0) : 0.0;
			T = (C * S + Pv) / B;
			if (T < 0.0 || T > 1.0)
			{
				T = FMath::Clamp(T, 0.0, 1.0);
				S = FMath::Clamp((C * T - Pu) / A, 0.0, 1.0);
			}
		}
		else if (A > 1e-12)
		{
			S = FMath::Clamp(-Pu / A, 0.0, 1.0);
		}
		else if (B > 1e-12)
		{
			T = FMath::Clamp(Pv / B, 0.0, 1.0);
		}
		OutP = P0 + U * S;
		OutQ = Q0 + V * T;
		return FVector::Dist(OutP, OutQ);
	}

	/** 1 フレームのあいだに、2 本の間隔が縮み得る最大の量 */
	inline double MostChange(const FVector& A0, const FVector& A1, const FVector& B0, const FVector& B1)
	{
		return FMath::Sqrt(FMath::Max(FMath::Max((A0 - B0).SizeSquared(), (A0 - B1).SizeSquared()), FMath::Max((A1 - B0).SizeSquared(), (A1 - B1).SizeSquared())));
	}
}

FTWApproach TWClosestApproach(const FVector& A0, const FVector& A1, const FVector& A2, const FVector& A3, const FVector& B0, const FVector& B1, const FVector& B2, const FVector& B3)
{
	// 間隔の変わる速さには上限があるので、今の最小を下回り得ない時間は飛ばしてよい
	FTWApproach Best;
	const double Most = TWHandDetail::MostChange(A2 - A0, A3 - A1, B2 - B0, B3 - B1);
	for (double T = 0.0;;)
	{
		FVector P;
		FVector Q;
		const double D = TWHandDetail::SegmentGap(FMath::Lerp(A0, A2, T), FMath::Lerp(A1, A3, T), FMath::Lerp(B0, B2, T), FMath::Lerp(B1, B3, T), P, Q);
		if (D < Best.Dist)
		{
			Best.Dist = D;
			Best.T = T;
			Best.OnA = P;
			Best.OnB = Q;
		}
		if (T >= 1.0 || Most < 1e-6 || Best.Dist < 1e-6 || !FMath::IsFinite(D + Most))
		{
			return Best;
		}
		T = FMath::Min(T + FMath::Max((D - Best.Dist + 0.5) / Most, TWHandDetail::MinTimeStep), 1.0);
	}
}

bool TWBladeMeetsBolt(const FVector& BaseWas, const FVector& TipWas, const FVector& Base, const FVector& Tip, const FVector& TailWas, const FVector& HeadWas, const FVector& Tail, const FVector& Head, double Radius, FTWApproach& Out)
{
	const double Most = TWHandDetail::MostChange(Base - BaseWas, Tip - TipWas, Tail - TailWas, Head - HeadWas);
	for (double T = 0.0;;)
	{
		Out.T = T;
		Out.Dist = TWHandDetail::SegmentGap(FMath::Lerp(BaseWas, Base, T), FMath::Lerp(TipWas, Tip, T), FMath::Lerp(TailWas, Tail, T), FMath::Lerp(HeadWas, Head, T), Out.OnA, Out.OnB);
		if (Out.Dist <= Radius)
		{
			return true;
		}
		if (T >= 1.0 || !FMath::IsFinite(Out.Dist + Most) || Out.Dist - Most * (1.0 - T) > Radius)
		{
			return false;
		}
		T = FMath::Min(T + FMath::Max((Out.Dist - Radius) / Most, TWHandDetail::MinTimeStep), 1.0);
	}
}

// --- 大振り

void FTWFullSwing::Reset()
{
	bHave = false;
	bSpent = false;
	SlowTime = 0.0;
	Angle = 0.0;
	SumAxis = FVector::ZeroVector;
	SumDir = FVector::ZeroVector;
}

bool FTWFullSwing::Update(double Dt, const FVector& Base, const FVector& Tip, const FVector& BodyVel)
{
	const FVector Dir = (Tip - Base).GetSafeNormal();
	if (!(Dt > 0.0) || Dir.IsZero() || Tip.ContainsNaN() || BodyVel.ContainsNaN())
	{
		return false;
	}
	const FVector TipWas = PrevTip;
	const FVector DirWas = PrevDir;
	PrevTip = Tip;
	PrevDir = Dir;
	if (!bHave)
	{
		bHave = true;
		return false;
	}
	const double Speed = ((Tip - TipWas) / Dt - BodyVel).Size();
	if (Speed > 6000.0)
	{
		Reset();                                 // 追跡が飛んだ
		return false;
	}
	if (Speed < MinSpeed)
	{
		// 振りの途中のわずかな緩みは見逃す
		SlowTime += Dt;
		if (Speed < 0.5 * MinSpeed || SlowTime > 0.05)
		{
			Reset();
			bHave = true;
		}
		return false;
	}
	const FVector Turn = FVector::CrossProduct(DirWas, Dir);
	if (FVector::DotProduct(Turn, SumAxis) < 0.0)
	{
		Reset();                                 // 切り返した。ここから次の振り
		bHave = true;
	}
	const double Degrees = FMath::RadiansToDegrees(FMath::Atan2(Turn.Size(), FVector::DotProduct(DirWas, Dir)));
	SlowTime = 0.0;
	Angle += Degrees;
	SumAxis += Turn;
	SumDir += (DirWas + Dir) * Degrees;
	if (bSpent || Angle < MinAngle)
	{
		return false;
	}
	bSpent = true;
	Axis = SumAxis.GetSafeNormal(1e-8, FVector::UpVector);
	Forward = SumDir.GetSafeNormal(1e-8, Dir);
	return true;
}
