// 脚の逆運動学(2 円の交点)と、組ごとに交互に踏み出す歩容
#include "Core/TWLimbs.h"

namespace TWLimbsPrivate
{
	constexpr double MaxLag = 2.2;             // StepDistance に対する、足が遅れてよい限界

	static FVector AnyPerpendicular(const FVector& N)
	{
		return TWPlanar(FMath::Abs(N.Z) < 0.9 ? FVector::UpVector : FVector::ForwardVector, N, FVector::RightVector);
	}

	static double Ease(double T)
	{
		return T * T * (3.0 - 2.0 * T);
	}

	/** 段を上るときは先に高さを稼ぎ、下るときは後から下ろす */
	static double EaseHeight(double T, double Rise)
	{
		return Rise > 0.0 ? 1.0 - FMath::Square(1.0 - T) : FMath::Square(T);
	}

	/** 浮いている足の、足上げを除いた位置 */
	static FVector SwingBase(const FVector& From, const FVector& To, double T, const FVector& Up)
	{
		const FVector Move = To - From;
		const double Rise = FVector::DotProduct(Move, Up);
		return From + (Move - Up * Rise) * Ease(T) + Up * (Rise * EaseHeight(T, Rise));
	}
}

FVector TWSolveKnee(const FVector& Hip, const FVector& Foot, double Upper, double Lower, const FVector& Pole, FVector& OutFoot)
{
	const double U = FMath::Max(Upper, 0.01);
	const double L = FMath::Max(Lower, 0.01);
	const FVector D = Foot - Hip;
	const double Dist = D.Size();
	const FVector Dir = Dist > 1.0e-6 ? D / Dist : FVector::DownVector;
	const double Far = (U + L) * 0.999;
	const double Near = FMath::Min(FMath::Max(FMath::Abs(U - L) * 1.001, (U + L) * 0.001), Far);
	const double Reach = FMath::Clamp(Dist, Near, Far);
	OutFoot = Reach == Dist ? Foot : Hip + Dir * Reach;

	const double Along = (U * U - L * L + Reach * Reach) / (2.0 * Reach);
	const double Out = FMath::Sqrt(FMath::Max(U * U - Along * Along, 0.0));
	return Hip + Dir * Along + TWPlanar(Pole, Dir, TWLimbsPrivate::AnyPerpendicular(Dir)) * Out;
}

FQuat TWLookRotation(const FVector& Dir, const FVector& Up)
{
	const FVector WantUp = Up.GetSafeNormal(UE_SMALL_NUMBER, FVector::UpVector);
	const FVector X = Dir.GetSafeNormal(UE_SMALL_NUMBER, TWLimbsPrivate::AnyPerpendicular(WantUp));
	const FVector Z = TWPlanar(WantUp, X, TWLimbsPrivate::AnyPerpendicular(X));
	const FVector Y = FVector::CrossProduct(Z, X);
	// 列が X,Y,Z の回転行列を四元数にする。最も大きい成分から求めて桁落ちを避ける
	const double Trace = X.X + Y.Y + Z.Z;
	FQuat Q = FQuat::Identity;
	if (Trace > 0.0)
	{
		const double S = 2.0 * FMath::Sqrt(1.0 + Trace);
		Q = FQuat((Y.Z - Z.Y) / S, (Z.X - X.Z) / S, (X.Y - Y.X) / S, 0.25 * S);
	}
	else if (X.X >= Y.Y && X.X >= Z.Z)
	{
		const double S = 2.0 * FMath::Sqrt(FMath::Max(1.0 + X.X - Y.Y - Z.Z, 1.0e-12));
		Q = FQuat(0.25 * S, (Y.X + X.Y) / S, (Z.X + X.Z) / S, (Y.Z - Z.Y) / S);
	}
	else if (Y.Y >= Z.Z)
	{
		const double S = 2.0 * FMath::Sqrt(FMath::Max(1.0 + Y.Y - X.X - Z.Z, 1.0e-12));
		Q = FQuat((Y.X + X.Y) / S, 0.25 * S, (Z.Y + Y.Z) / S, (Z.X - X.Z) / S);
	}
	else
	{
		const double S = 2.0 * FMath::Sqrt(FMath::Max(1.0 + Z.Z - X.X - Y.Y, 1.0e-12));
		Q = FQuat((Z.X + X.Z) / S, (Z.Y + Y.Z) / S, 0.25 * S, (X.Y - Y.X) / S);
	}
	return Q.GetNormalized();
}

void FTWGait::Reset(const FVector& BodyPos, const FQuat& BodyRot)
{
	for (FTWFoot& Foot : Feet)
	{
		Foot.Pos = BodyPos + BodyRot.RotateVector(Foot.Home);
		Foot.From = Foot.Pos;
		Foot.To = Foot.Pos;
		Foot.Normal = BodyRot.GetAxisZ();
		Foot.T = 1.0;
		Foot.bPlanted = true;
	}
	ActiveGroup = 0;
	Planted = 0;
	bFresh = true;
}

bool FTWGait::FindGround(const FTWFoot& Foot, const FVector& Ideal, const FVector& Up, double Drop, const ITWWorldQuery& World, FVector& OutPos, FVector& OutNormal) const
{
	// 胴体の高さから下ろす。急な段の中から始まったら上から、庇や壁の中なら低い所から、やり直す
	const double Above = FMath::Max(-Foot.Home.Z, Drop * 0.5);
	const double Starts[3] = { Above, Above * 1.8, Above * 0.35 };
	FVector Base = Ideal;
	bool bFound = false;
	for (int32 Try = 0; Try < 3; ++Try)
	{
		bool bHere = false;
		FTWHit Hit;
		for (const double Start : Starts)
		{
			if (!World.LineTrace(Base + Up * Start, Base - Up * Drop, Hit))
			{
				break;
			}
			if (!Hit.bStartPenetrating && !Hit.Point.ContainsNaN() && FVector::DotProduct(Hit.Point - Ideal, Up) <= Above + StepHeight)
			{
				bHere = true;
				break;
			}
		}
		if (!bHere)
		{
			break;
		}
		const FVector N = Hit.Normal.GetSafeNormal(UE_SMALL_NUMBER, Up);
		const double Facing = FVector::DotProduct(N, Up);
		if (!bFound || Facing > 0.7)
		{
			OutPos = Hit.Point;
			OutNormal = N;
			bFound = true;
		}
		if (Facing > 0.7)
		{
			break;
		}
		// 段の側面に当たった。奥へずらして踏面を探す。無ければ側面に足を掛ける
		Base = Hit.Point - (N - Up * Facing).GetSafeNormal() * 10.0;
	}
	return bFound;
}

bool FTWGait::IsClearToLift(int32 Group) const
{
	// ぶら下がっている足 (T = 0) は待たない。待つと残りの足が引きずられる
	for (const FTWFoot& Foot : Feet)
	{
		if (Foot.Group != Group && !Foot.bPlanted && Foot.T > 0.0)
		{
			return false;
		}
	}
	return true;
}

void FTWGait::Tick(double Dt, const FVector& BodyPos, const FQuat& BodyRot, const FVector& Velocity, double Drop, const ITWWorldQuery& World)
{
	using namespace TWLimbsPrivate;
	Planted = 0;
	if (!FMath::IsFinite(Dt) || Dt <= 0.0 || BodyPos.ContainsNaN() || BodyRot.ContainsNaN() || BodyRot.SizeSquared() < 1.0e-6)
	{
		return;
	}
	const FQuat Rot = BodyRot.GetNormalized();
	const FVector Up = Rot.GetAxisZ();
	const double Stride = FMath::Max(StepDistance, 1.0);
	const double Limit = Stride * MaxLag;
	const double Reach = FMath::Max(FMath::IsFinite(Drop) ? Drop : 0.0, 1.0);
	const FVector Flat = Velocity.ContainsNaN() ? FVector::ZeroVector : Velocity - Up * FVector::DotProduct(Velocity, Up);
	const double Speed = Flat.Size();
	const FVector Ahead = (Flat * Lead).GetClampedToMaxSize(Stride);
	// 速いほど足を速く運ぶ。そうしないと速い敵の足が置き去りになる
	const double Swing = FMath::Clamp(1.2 * Stride / FMath::Max(Speed, 1.0), FMath::Max(StepTime, 0.02) * 0.3, FMath::Max(StepTime, 0.02));

	const auto HomeOf = [&](const FTWFoot& Foot) { return BodyPos + Rot.RotateVector(Foot.Home); };
	const auto InPlane = [&](const FVector& V) { return V - Up * FVector::DotProduct(V, Up); };
	const auto RiseLimit = [&](const FTWFoot& Foot) { return FMath::Max(-Foot.Home.Z, Reach * 0.5) + StepHeight; };
	const auto IsInReach = [&](const FTWFoot& Foot, const FVector& P)
	{
		const FVector Off = P - HomeOf(Foot);
		const double Rise = FVector::DotProduct(Off, Up);
		return InPlane(Off).Size() <= Limit && Rise <= RiseLimit(Foot) && Rise >= -Reach - StepHeight;
	};
	const auto Lift = [](FTWFoot& Foot)
	{
		Foot.From = Foot.Pos;
		Foot.T = 0.0;
		Foot.bPlanted = false;
	};

	// 生まれた直後・瞬間移動の後は、歩かずにその場へ置く
	for (FTWFoot& Foot : Feet)
	{
		const FVector Home = HomeOf(Foot);
		if (!bFresh && !Foot.Pos.ContainsNaN() && FVector::Dist(Foot.Pos, Home) <= Limit * 3.0 + Reach)
		{
			continue;
		}
		FVector Ground = Home;
		FVector N = Up;
		const bool bGround = FindGround(Foot, Home, Up, Reach, World, Ground, N);
		Foot.Pos = Ground;
		Foot.From = Ground;
		Foot.To = Ground;
		Foot.Normal = N;
		Foot.ToNormal = N;
		Foot.T = bGround ? 1.0 : 0.0;
		Foot.bPlanted = bGround;
	}
	bFresh = false;

	// --- 踏み出す組を決める
	int32 NumGroups = FMath::Max(Groups, 1);
	for (const FTWFoot& Foot : Feet)
	{
		NumGroups = FMath::Max(NumGroups, Foot.Group + 1);   // Groups の設定漏れで引きずる足を作らない
	}
	const auto LagOf = [&](int32 Group)
	{
		double Lag = 0.0;
		for (const FTWFoot& Foot : Feet)
		{
			Lag = Foot.Group == Group && Foot.bPlanted ? FMath::Max(Lag, InPlane(HomeOf(Foot) + Ahead - Foot.Pos).Size()) : Lag;
		}
		return Lag;
	};
	for (int32 K = 0; K < NumGroups; ++K)
	{
		const int32 Group = (FMath::Max(ActiveGroup, 0) % NumGroups + K) % NumGroups;
		if (!IsClearToLift(Group))
		{
			continue;
		}
		const double Lag = LagOf(Group);
		double Trigger = Stride;
		if (Speed < 15.0)
		{
			Trigger = Stride * 0.3;            // 止まったら足を揃える
		}
		else if (NumGroups > 1 && Lag - LagOf((Group + 1) % NumGroups) < Stride * 0.3)
		{
			Trigger = Stride * 0.55;           // 組どうしの歩調が重なっていたら、早めに出てずらす
		}
		if (Lag <= Trigger)
		{
			continue;
		}
		for (FTWFoot& Foot : Feet)
		{
			if (Foot.Group == Group && Foot.bPlanted && InPlane(HomeOf(Foot) + Ahead - Foot.Pos).Size() > FMath::Min(Trigger, Stride * 0.5))
			{
				Lift(Foot);
			}
		}
		ActiveGroup = (Group + 1) % NumGroups;
		break;
	}

	// --- 足を運ぶ
	for (int32 I = 0; I < Feet.Num(); ++I)
	{
		FTWFoot& Foot = Feet[I];
		if (Foot.bPlanted)
		{
			if (IsInReach(Foot, Foot.Pos))
			{
				continue;
			}
			Lift(Foot);                        // 遅れすぎ。順番を待たずに踏み出す
		}
		const FVector Home = HomeOf(Foot);
		// 着地する頃の定位置を踏む。体の動きが変わったときだけ狙い直す
		const FVector Want = Home + Ahead + Flat * (Swing * (1.0 - Foot.T));
		bool bGround = true;
		if (Foot.T <= 0.0 || (Foot.T < 0.7 && InPlane(Want - Foot.To).Size() > Stride * 0.35))
		{
			FVector Ground = Home;
			FVector N = Up;
			bGround = FindGround(Foot, Want, Up, Reach, World, Ground, N) || FindGround(Foot, Home, Up, Reach, World, Ground, N);
			if (bGround && Foot.T > 0.0)
			{
				// 狙いを変えても足先が跳ばないよう、出発点を付け替える
				const FVector Now = SwingBase(Foot.From, Foot.To, Foot.T, Up);
				const double Plane = Ease(Foot.T);
				const double Rise = FVector::DotProduct(Ground - Now, Up);
				Foot.From = Ground + InPlane(Now - Ground) / (1.0 - Plane) - Up * (Rise / (1.0 - EaseHeight(Foot.T, Rise)));
			}
			Foot.To = bGround ? Ground : Foot.To;
			Foot.ToNormal = bGround ? N : Up;
		}
		if (bGround)
		{
			Foot.T = FMath::Min(Foot.T + Dt / Swing, 1.0);
			if (Foot.T >= 1.0 && !IsInReach(Foot, Foot.To))
			{
				// 運ぶ間に体が大きく動いた。今の体の下に置く
				bGround = FindGround(Foot, Home + Ahead, Up, Reach, World, Foot.To, Foot.ToNormal) || FindGround(Foot, Home, Up, Reach, World, Foot.To, Foot.ToNormal);
			}
		}
		if (!bGround)
		{
			// 足場が無い(跳躍中・崖の外)。胴体に付いてぶら下がる
			Foot.Pos += (Home - Foot.Pos) * TWExpAlpha(14.0, Dt);
			Foot.T = 0.0;
			Foot.Normal = Up;
		}
		else if (Foot.T >= 1.0)
		{
			Foot.Pos = Foot.To;
			Foot.From = Foot.To;
			Foot.Normal = Foot.ToNormal;
			Foot.bPlanted = true;
			Planted |= I < 31 ? 1 << I : 0;
			continue;
		}
		else
		{
			Foot.Pos = SwingBase(Foot.From, Foot.To, Foot.T, Up) + Up * (StepHeight * 4.0 * Foot.T * (1.0 - Foot.T));
			Foot.Normal = (Foot.Normal + (Foot.ToNormal - Foot.Normal) * TWExpAlpha(12.0, Dt)).GetSafeNormal(UE_SMALL_NUMBER, Foot.ToNormal);
		}
		// 宙にある足は、胴体から離れすぎないよう引き寄せてよい
		const FVector Off = Foot.Pos - Home;
		Foot.Pos = Home + InPlane(Off).GetClampedToMaxSize(Limit) + Up * FMath::Clamp(FVector::DotProduct(Off, Up), -Reach - StepHeight, RiseLimit(Foot));
		if (!bGround)
		{
			Foot.From = Foot.Pos;
			Foot.To = Foot.Pos;
		}
	}
}

void FTWGait::BodyPose(const FQuat& BodyRot, double& OutZ, FVector& OutUp) const
{
	const FQuat Rot = BodyRot.ContainsNaN() || BodyRot.SizeSquared() < 1.0e-6 ? FQuat::Identity : BodyRot.GetNormalized();
	const FVector Axis = Rot.GetAxisZ();
	OutZ = 0.0;
	OutUp = Axis;
	if (Feet.Num() == 0)
	{
		return;
	}
	// 浮いている足は、踏み切りと着地点の間を補間した「地面」で数える。足の上げ下げで胴体が揺れない
	const auto GroundOf = [&Axis](const FTWFoot& Foot)
	{
		return Foot.bPlanted ? Foot.Pos : TWLimbsPrivate::SwingBase(Foot.From, Foot.To, Foot.T, Axis);
	};
	const double Count = Feet.Num();
	FVector Center = FVector::ZeroVector;
	double Z = 0.0;
	for (const FTWFoot& Foot : Feet)
	{
		const FVector G = GroundOf(Foot);
		Center += G / Count;
		Z += (G.Z - Rot.RotateVector(Foot.Home).Z) / Count;
	}
	OutZ = Z;

	// 胴体座標で z = a x + b y を最小二乗で当てる。足が一直線に並ぶ向きは傾けない
	double XX = 25.0;
	double YY = 25.0;
	double XY = 0.0;
	double XZ = 0.0;
	double YZ = 0.0;
	for (const FTWFoot& Foot : Feet)
	{
		const FVector P = Rot.UnrotateVector(GroundOf(Foot) - Center);
		XX += P.X * P.X;
		YY += P.Y * P.Y;
		XY += P.X * P.Y;
		XZ += P.X * P.Z;
		YZ += P.Y * P.Z;
	}
	const double Det = XX * YY - XY * XY;      // 対角に足した 25 のおかげで常に正
	const double A = FMath::Clamp((XZ * YY - YZ * XY) / Det, -1.5, 1.5);
	const double B = FMath::Clamp((YZ * XX - XZ * XY) / Det, -1.5, 1.5);
	OutUp = Rot.RotateVector(FVector(-A, -B, 1.0)).GetSafeNormal(UE_SMALL_NUMBER, Axis);
}
