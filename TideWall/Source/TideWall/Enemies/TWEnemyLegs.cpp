// 脚の部品さがしと逆運動学の当てはめ。部品の名前には頼らず、付け根の位置と親子の並びで見分ける
#include "Enemies/TWEnemyLegs.h"

#include "Systems/TWModel.h"
#include "Systems/TWModelDef.h"

double TWEnemyMath::DeltaDeg(double A, double B)
{
	double D = FMath::Fmod(B - A, 360.0);
	if (D > 180.0)
	{
		D -= 360.0;
	}
	else if (D < -180.0)
	{
		D += 360.0;
	}
	return D;
}

double TWEnemyMath::Approach(double Now, double Goal, double MaxStep)
{
	return Now + FMath::Clamp(Goal - Now, -MaxStep, MaxStep);
}

double TWEnemyMath::ApproachDeg(double Now, double Goal, double MaxStep)
{
	const double Next = Now + FMath::Clamp(DeltaDeg(Now, Goal), -MaxStep, MaxStep);
	return DeltaDeg(0.0, Next);
}

double TWEnemyMath::YawOf(const FVector& Dir)
{
	return FMath::RadiansToDegrees(FMath::Atan2(Dir.Y, Dir.X));
}

double TWEnemyMath::PitchOf(const FVector& Dir)
{
	return FMath::RadiansToDegrees(FMath::Atan2(Dir.Z, Dir.Size2D()));
}

double TWEnemyMath::Smooth(double T)
{
	const double C = FMath::Clamp(T, 0.0, 1.0);
	return C * C * (3.0 - 2.0 * C);
}

FVector TWEnemyMath::RestPosition(const FTWModelDef& Def, int32 Part)
{
	FVector P = FVector::ZeroVector;
	int32 At = Part;
	for (int32 Guard = 0; Def.Parts.IsValidIndex(At) && Guard < 32; ++Guard)
	{
		P += Def.Parts[At].Attach;
		At = Def.Parts[At].Parent;
	}
	return P;
}

void TWEnemyMath::PartsStarting(const FTWModelDef& Def, const TCHAR* Prefix, TArray<int32>& Out)
{
	Out.Reset();
	for (int32 I = 0; I < Def.Parts.Num(); ++I)
	{
		if (FString(Def.Parts[I].Name).StartsWith(Prefix))
		{
			Out.Add(I);
		}
	}
}

namespace
{
	/** 子を持つ子を優先する。飾りの子が先に並んでいても足まで辿れる */
	int32 TWLegs_Child(const FTWModelDef& Def, int32 Part)
	{
		int32 Any = INDEX_NONE;
		for (int32 I = 0; I < Def.Parts.Num(); ++I)
		{
			if (Def.Parts[I].Parent != Part || I == Part)
			{
				continue;
			}
			Any = Any == INDEX_NONE ? I : Any;
			for (const FTWPartDef& Other : Def.Parts)
			{
				if (Other.Parent == I)
				{
					return I;
				}
			}
		}
		return Any;
	}
}

void FTWLegs::Init(const UTWModel& Model, double Scale, FTWGait& Gait)
{
	Legs.Reset();
	Gait.Feet.Reset();
	const FTWModelDef* const Def = Model.Definition();
	if (Def == nullptr)
	{
		return;
	}
	for (int32 I = 0; I < 12; ++I)
	{
		FVector Hip = FVector::ZeroVector;
		FVector FootAt = FVector::ZeroVector;
		if (!Def->FindPoint(*FString::Printf(TEXT("hip_%d"), I), Hip) || !Def->FindPoint(*FString::Printf(TEXT("foot_%d"), I), FootAt))
		{
			break;
		}
		FTWLeg Leg;
		// 付け根に重なる部品のうち、すね・足と続くものが脚。腰の覆いは子を持たない
		double Best = 12.0;
		for (int32 P = 0; P < Def->Parts.Num(); ++P)
		{
			const double Off = FVector::Dist(TWEnemyMath::RestPosition(*Def, P), Hip);
			const int32 Shin = Off < Best ? TWLegs_Child(*Def, P) : INDEX_NONE;
			if (Shin != INDEX_NONE && Def->Parts[P].Parent != INDEX_NONE && Def->Parts[Shin].Attach.Size() > 1.0)
			{
				Best = Off;
				Leg.Upper = P;
				Leg.Lower = Shin;
			}
		}
		FVector UpperDown = FVector::DownVector;
		FVector LowerDown = FVector::DownVector;
		Leg.Sole = FMath::Max(FootAt.Z, 0.0);
		if (Leg.Upper != INDEX_NONE)
		{
			Leg.Base = Def->Parts[Leg.Upper].Parent;
			Leg.Attach = Def->Parts[Leg.Upper].Attach;
			Leg.UpperLen = Def->Parts[Leg.Lower].Attach.Size();
			UpperDown = Def->Parts[Leg.Lower].Attach.GetSafeNormal(1e-4, FVector::DownVector);
			Leg.Foot = TWLegs_Child(*Def, Leg.Lower);
			if (Leg.Foot != INDEX_NONE && Def->Parts[Leg.Foot].Attach.Size() > 1.0)
			{
				Leg.LowerLen = Def->Parts[Leg.Foot].Attach.Size();
				LowerDown = Def->Parts[Leg.Foot].Attach.GetSafeNormal(1e-4, FVector::DownVector);
			}
		}
		else
		{
			Leg.Attach = Hip;
		}
		FVector Len = FVector::ZeroVector;
		if (Def->FindPoint(*FString::Printf(TEXT("leg_%d_len"), I), Len) && Len.X > 1.0 && Len.Y > 1.0)
		{
			Leg.UpperLen = Len.X;
			Leg.LowerLen = Len.Y;
			Leg.Sole = Len.Z;
		}
		FVector Bend = FVector::ZeroVector;
		if (Def->FindPoint(*FString::Printf(TEXT("leg_%d_pole"), I), Bend) || Def->FindPoint(*FString::Printf(TEXT("pole_%d"), I), Bend))
		{
			Leg.Pole = Bend.GetSafeNormal(1e-4, FVector::BackwardVector);
		}
		const FVector Side = FVector::CrossProduct(UpperDown, Leg.Pole).GetSafeNormal(1e-4, FVector::RightVector);
		Leg.UpperRest = TWLookRotation(UpperDown, Side).Inverse();
		Leg.LowerRest = TWLookRotation(LowerDown, Side).Inverse();
		Leg.UpperLen *= Scale;
		Leg.LowerLen *= Scale;
		Leg.Sole *= Scale;
		Legs.Add(Leg);

		FTWFoot Step;
		Step.Home = FVector(FootAt.X, FootAt.Y, 0.0) * Scale;
		Gait.Feet.Add(Step);
	}
	// 前から何列目かと左右で、斜め向かいの脚を同じ組にする(二脚なら交互、六脚なら三点支持)
	for (FTWFoot& One : Gait.Feet)
	{
		const bool bRight = One.Home.Y > 0.0;
		int32 Row = 0;
		for (const FTWFoot& Other : Gait.Feet)
		{
			Row += (Other.Home.Y > 0.0) == bRight && Other.Home.X > One.Home.X + 1.0 ? 1 : 0;
		}
		One.Group = (Row + (bRight ? 1 : 0)) % 2;
	}
	Gait.Groups = 2;
}

FVector FTWLegs::HipWorld(const UTWModel& Model, int32 Leg) const
{
	return Legs.IsValidIndex(Leg) ? Model.PartWorld(Legs[Leg].Base).TransformPosition(Legs[Leg].Attach) : Model.GetComponentLocation();
}

void FTWLegs::Pose(UTWModel& Model, const FTWGait& Gait, const FQuat& Body) const
{
	const int32 Num = FMath::Min(Legs.Num(), Gait.Feet.Num());
	for (int32 I = 0; I < Num; ++I)
	{
		const FTWLeg& Leg = Legs[I];
		if (Leg.Upper == INDEX_NONE)
		{
			continue;
		}
		const FTWFoot& Step = Gait.Feet[I];
		const FVector Hip = HipWorld(Model, I);
		const FVector Bend = Body.RotateVector(Leg.Pole);
		FVector Ankle = FVector::ZeroVector;
		const FVector Knee = TWSolveKnee(Hip, Step.Pos + Step.Normal * Leg.Sole, Leg.UpperLen, Leg.LowerLen, Bend, Ankle);
		const FVector Side = FVector::CrossProduct(Ankle - Hip, Bend).GetSafeNormal(1e-4, Body.GetRightVector());
		Model.SetPartWorld(Leg.Upper, FTransform(TWLookRotation(Knee - Hip, Side) * Leg.UpperRest, Hip));
		Model.SetPartWorld(Leg.Lower, FTransform(TWLookRotation(Ankle - Knee, Side) * Leg.LowerRest, Knee));
		if (Leg.Foot != INDEX_NONE)
		{
			const FVector Forward = TWPlanar(Body.GetForwardVector(), Step.Normal, Body.GetForwardVector());
			Model.SetPartWorld(Leg.Foot, FTransform(TWLookRotation(Forward, Step.Normal), Ankle));
		}
	}
}
