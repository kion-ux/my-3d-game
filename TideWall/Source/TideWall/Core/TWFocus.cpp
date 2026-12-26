// 集中: ゲージの出入り、間一髪の無料ぶん、敵の世界の速さの移り変わり
#include "Core/TWFocus.h"
#include "Core/TWHandMath.h"

void FTWFocus::Init(bool bEasy)
{
	*this = FTWFocus();
	Drain = bEasy ? 16.0 : 22.0;
	Meter = 50.0;
}

void FTWFocus::Begin()
{
	bOn = true;
	bStopAsked = false;
	OnTime = 0.0;
	Pending.bStarted = true;
}

void FTWFocus::End()
{
	bOn = false;
	bManual = false;
	bStopAsked = false;
	FreeLeft = 0.0;
	Pending.bEnded = true;
}

void FTWFocus::Cancel()
{
	if (bOn)
	{
		End();
	}
	Phase = 0.0;
	Blend = 0.0;
	Scale = 1.0;
}

void FTWFocus::Gain(double Amount)
{
	if (FMath::IsFinite(Amount))
	{
		Meter = FMath::Clamp(Meter + Amount, 0.0, 100.0);
	}
}

bool FTWFocus::Toggle()
{
	if (bOn && bManual)
	{
		if (bStopAsked)
		{
			return false;
		}
		if (OnTime < MinTime)
		{
			bStopAsked = true;                       // 短すぎる明滅は酔うので、少しだけ待って切る
		}
		else
		{
			End();
		}
		return true;
	}
	if (!CanStart())
	{
		Pending.bDenied = true;
		return false;
	}
	bManual = true;
	if (!bOn)
	{
		Begin();
	}
	return true;
}

bool FTWFocus::TriggerDodge()
{
	if (Cooldown > 0.0)
	{
		return false;
	}
	Cooldown = DodgeCooldown;
	FreeLeft = DodgeTime;
	Pending.bDodge = true;
	if (!bOn)
	{
		bManual = false;
		Begin();
	}
	return true;
}

void FTWFocus::Tick(double Dt)
{
	const double Time = FMath::IsFinite(Dt) ? FMath::Clamp(Dt, 0.0, 0.1) : 0.0;
	Cooldown = FMath::Max(Cooldown - Time, 0.0);
	if (bOn)
	{
		OnTime += Time;
		const double Free = FMath::Min(FreeLeft, Time);
		FreeLeft -= Free;
		if (bManual)
		{
			Meter = FMath::Max(Meter - Drain * (Time - Free), 0.0);
			if (OnTime >= MinTime && (bStopAsked || (Meter <= 0.0 && FreeLeft <= 0.0)))
			{
				End();
			}
		}
		else if (FreeLeft <= 0.0)
		{
			End();
		}
	}
	Phase = FMath::Clamp(Phase + (bOn ? Time / TimeIn : -Time / TimeOut), 0.0, 1.0);
	Blend = Phase * Phase * (3.0 - 2.0 * Phase);
	Scale = 1.0 + (SlowScale - 1.0) * Blend;
	Events = Pending;
	Pending = FTWFocusEvents();
}

bool TWBoltGrazed(const FVector& BoltWas, const FVector& Bolt, const FVector& LowWas, const FVector& HighWas, const FVector& Low, const FVector& High, double Radius)
{
	// 近づいて始まり、遠ざかって終わるフレームは、1 発につき 1 度しかない
	const auto Gap = [&](double T)
	{
		const FVector P = FMath::Lerp(BoltWas, Bolt, T);
		const FVector A = FMath::Lerp(LowWas, Low, T);
		const FVector B = FMath::Lerp(HighWas, High, T);
		const FVector U = B - A;
		const double Length = U.SizeSquared();
		return FVector::Dist(P, A + U * (Length > 1e-9 ? FMath::Clamp(FVector::DotProduct(P - A, U) / Length, 0.0, 1.0) : 0.0));
	};
	constexpr double E = 1e-4;
	if (!(Gap(E) < Gap(0.0)) || !(Gap(1.0 + E) >= Gap(1.0)))
	{
		return false;
	}
	return TWClosestApproach(BoltWas, BoltWas, Bolt, Bolt, LowWas, HighWas, Low, High).Dist <= Radius;
}
