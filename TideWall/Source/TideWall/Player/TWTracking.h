// 追跡空間とワールドの変換、スティックと引き金の読み替え。エンジンに触れない計算だけを置き、軽量シムで試験する
#pragma once

#include "Core/TWCoreTypes.h"

/**
 * 追跡空間 = HMD ランタイムが返す床基準の座標 (cm, +X 前, +Y 右, +Z 上)。
 * ワールドへは「原点 Origin へ移し、鉛直軸まわりに Yaw 度回す」だけで写る。傾きや拡大は決して入れない。
 */
namespace TWTracking
{
	inline FQuat YawQuat(double YawDeg)
	{
		return FQuat(FVector::UpVector, FMath::DegreesToRadians(YawDeg));
	}

	inline FVector ToWorld(const FVector& Origin, double YawDeg, const FVector& Local)
	{
		return Origin + YawQuat(YawDeg).RotateVector(Local);
	}

	inline FVector ToLocal(const FVector& Origin, double YawDeg, const FVector& World)
	{
		return YawQuat(YawDeg).UnrotateVector(World - Origin);
	}

	inline FTransform ToWorld(const FVector& Origin, double YawDeg, const FTransform& Local)
	{
		return FTransform(YawQuat(YawDeg) * Local.GetRotation(), ToWorld(Origin, YawDeg, Local.GetLocation()));
	}

	/** 頭が足の真上に来る原点。Lift は座ってプレイするときのかさ上げ、しゃがみ中は負になる */
	inline FVector OriginFor(const FVector& Feet, double YawDeg, const FVector& HeadLocal, double Lift)
	{
		const FVector Head = YawQuat(YawDeg).RotateVector(HeadLocal);
		return FVector(Feet.X - Head.X, Feet.Y - Head.Y, Feet.Z + Lift);
	}

	/** 頭の位置を動かさずに向きだけ変えたあとの原点 */
	inline FVector OriginAfterTurn(const FVector& Origin, double OldYaw, double NewYaw, const FVector& HeadLocal)
	{
		return ToWorld(Origin, OldYaw, HeadLocal) - YawQuat(NewYaw).RotateVector(HeadLocal);
	}

	/** 現実に歩いたぶん(ワールド, 水平) */
	inline FVector RoomDelta(double YawDeg, const FVector& LastLocal, const FVector& NowLocal)
	{
		return YawQuat(YawDeg).RotateVector(TWHorizontal(NowLocal - LastLocal));
	}

	/** 角度を -180..180 に収める */
	inline double Wrap(double Deg)
	{
		const double Turns = FMath::FloorToDouble((Deg + 180.0) / 360.0);
		return Deg - Turns * 360.0;
	}

	/** 水平の向き(度)。真下や真上を見ているときは頭頂の向きから求め、首の角度で跳ばないようにする */
	inline double Heading(const FQuat& Q, double Fallback)
	{
		const FVector F = Q.RotateVector(FVector::ForwardVector);
		const FVector U = Q.RotateVector(FVector::UpVector);
		// 下を向くほど頭頂が前を指し、上を向くほど後ろを指す
		const FVector H = TWHorizontal(F) - TWHorizontal(U) * F.Z;
		return H.SizeSquared() > 1e-4 ? FMath::RadiansToDegrees(FMath::Atan2(H.Y, H.X)) : Fallback;
	}

	/**
	 * 掌の姿勢。位置は grip pose(握った棒の中心)、向きは aim pose(+X が指す方向)から取る。
	 * PitchDeg は正で銃口が上がる。Offset は掌の座標で、Y は手の甲の側を正とし左右で反転する。
	 */
	inline FTransform Palm(const FVector& GripPos, const FQuat& AimRot, double PitchDeg, const FVector& Offset, bool bRight)
	{
		// 左手系で +Y 軸まわりの正回転は鼻が下がるので符号を返す
		const FQuat Q = (AimRot * FQuat(FVector::RightVector, FMath::DegreesToRadians(-PitchDeg))).GetNormalized();
		return FTransform(Q, GripPos + Q.RotateVector(FVector(Offset.X, bRight ? Offset.Y : -Offset.Y, Offset.Z)));
	}

	/** 目の高さから決まる本来のカプセルより低くなっているぶん(しゃがみ・滑り込み・低い天井)、目を下げる量 */
	inline double EyeDrop(double EyeHeight, double HalfHeight)
	{
		const double Full = FMath::Clamp((EyeHeight + 12.0) * 0.5, 45.0, 95.0);
		return FMath::Max(0.0, 2.0 * (Full - HalfHeight));
	}

	/**
	 * 足元の高さの変化のうち、坂では説明できない段差のぶん。Went は足場に対する移動、法線は動く前と後。
	 * 2 つの勾配の間に収まる変化は坂や棟を越えただけなので 0 になる
	 */
	inline double StepJump(const FVector& Went, const FVector& NormalBefore, const FVector& NormalAfter)
	{
		const auto Slope = [&Went](const FVector& N) { return N.Z > 0.2 ? -(Went.X * N.X + Went.Y * N.Y) / N.Z : 0.0; };
		const double A = Slope(NormalBefore);
		const double B = Slope(NormalAfter);
		return Went.Z - FMath::Clamp(Went.Z, FMath::Min(A, B), FMath::Max(A, B));
	}

	/** 円形の遊び。Inner 以下は 0、Outer 以上は 1 */
	inline FVector2D DeadZone(const FVector2D& V, double Inner, double Outer)
	{
		const double L = V.Size();
		if (L <= Inner)
		{
			return FVector2D::ZeroVector;
		}
		return V * (FMath::Min(1.0, (L - Inner) / (Outer - Inner)) / L);
	}

	/** 引き金 0.6..1 を巻き取り 0..1 に。0.6 未満は握ったまま振り子になる */
	inline double ReelOf(double Trigger)
	{
		return FMath::Clamp((Trigger - 0.6) / 0.35, 0.0, 1.0);
	}

	/** 1 回の倒しで 1 度だけ -1 / +1 を返す。Latch が 0 に戻るまで次は出ない */
	inline int32 Flick(double Value, double Other, double& Latch)
	{
		if (Latch != 0.0)
		{
			if (FMath::Abs(Value) < 0.35)
			{
				Latch = 0.0;
			}
			return 0;
		}
		if (FMath::Abs(Value) > 0.65 && FMath::Abs(Value) > FMath::Abs(Other))
		{
			Latch = Value > 0.0 ? 1.0 : -1.0;
			return Value > 0.0 ? 1 : -1;
		}
		return 0;
	}

	/** X が Forward、Z ができるだけ Up を向く回転 */
	inline FQuat Facing(const FVector& Forward, const FVector& Up)
	{
		const FVector F = Forward.GetSafeNormal();
		const FVector Side = TWPlanar(FVector::CrossProduct(Up, F), F, FVector::RightVector);
		const FVector Top = FVector::CrossProduct(F, Side);
		// 回転行列の列 (F, Side, Top) から直接求める
		const double Trace = F.X + Side.Y + Top.Z;
		if (Trace > 0.0)
		{
			const double S = FMath::Sqrt(Trace + 1.0) * 2.0;
			return FQuat((Side.Z - Top.Y) / S, (Top.X - F.Z) / S, (F.Y - Side.X) / S, 0.25 * S).GetNormalized();
		}
		if (F.X > Side.Y && F.X > Top.Z)
		{
			const double S = FMath::Sqrt(1.0 + F.X - Side.Y - Top.Z) * 2.0;
			return FQuat(0.25 * S, (Side.X + F.Y) / S, (Top.X + F.Z) / S, (Side.Z - Top.Y) / S).GetNormalized();
		}
		if (Side.Y > Top.Z)
		{
			const double S = FMath::Sqrt(1.0 + Side.Y - F.X - Top.Z) * 2.0;
			return FQuat((Side.X + F.Y) / S, 0.25 * S, (Top.Y + Side.Z) / S, (Top.X - F.Z) / S).GetNormalized();
		}
		const double S = FMath::Sqrt(1.0 + Top.Z - F.X - Side.Y) * 2.0;
		return FQuat((Top.X + F.Z) / S, (Top.Y + Side.Z) / S, 0.25 * S, (F.Y - Side.X) / S).GetNormalized();
	}

	/** 腰の向き。頭が DeadDeg 以上ずれたぶんは必ず追い、それ以内は Rate でゆっくり寄る */
	inline double FollowYaw(double BodyYaw, double WantYaw, double DeadDeg, double Rate, double Dt)
	{
		const double Off = Wrap(WantYaw - BodyYaw);
		const double Over = FMath::Clamp(Off, -DeadDeg, DeadDeg);
		return Wrap(BodyYaw + (Off - Over) * TWExpAlpha(18.0, Dt) + Over * TWExpAlpha(Rate, Dt));
	}
}
