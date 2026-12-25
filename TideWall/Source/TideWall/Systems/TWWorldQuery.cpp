// FTWMover などのコアから UE の衝突世界を引くための橋渡し
#include "Systems/TWWorldQuery.h"

#include "CollisionQueryParams.h"
#include "CollisionShape.h"
#include "Components/PrimitiveComponent.h"
#include "Engine/EngineTypes.h"
#include "Engine/HitResult.h"
#include "Engine/OverlapResult.h"
#include "Engine/World.h"
#include "GameFramework/Actor.h"
#include "Systems/TWTypes.h"
#include "TideWall.h"

namespace
{
	/** コアは番号を持ち続けるので、使われなくなってからこの時間は番号を使い回さない */
	constexpr double TWWq_KeepSeconds = 10.0;
	/** これ未満のめり込みは「触れているだけ」 */
	constexpr double TWWq_Touch = 1e-3;
	/** これより速い動きは瞬間移動とみなし、乗っている人を飛ばさない */
	constexpr double TWWq_MaxBodySpeed = 12000.0;
	constexpr double TWWq_ScoutPeriod = 0.1;
	constexpr float TWWq_ScoutRadius = 700.0f;

	/** 体を遮る物だけを、簡易な当たり形状で調べる条件。敵の部品 (Pawn) と落ちた物 (PhysicsBody) は体の障害にしない */
	struct FTWWq_Filter
	{
		FCollisionObjectQueryParams Objects;
		FCollisionQueryParams Params;

		FTWWq_Filter(const TArray<TWeakObjectPtr<const AActor>>& Ignored, bool bMovingOnly)
			: Params(SCENE_QUERY_STAT(TWWorldQuery), false)
		{
			if (!bMovingOnly)
			{
				Objects.AddObjectTypesToQuery(TWChannel::Static);
			}
			Objects.AddObjectTypesToQuery(TWChannel::Moving);
			Params.bTraceComplex = false;
			Params.bFindInitialOverlaps = true;
			Params.bReturnPhysicalMaterial = false;
			Params.AddIgnoredActors(Ignored);
		}
	};

	/** 正しい単位ベクトルならそれを、壊れていれば代わりを返す */
	FVector TWWq_Unit(const FVector& V, const FVector& Fallback)
	{
		const double L = V.Size();
		return FMath::IsFinite(L) && L > 0.5 ? V / L : Fallback;
	}

	/** 大きさは無視する。隠すために潰された部品でも座標変換が壊れない */
	FTransform TWWq_Pose(const UPrimitiveComponent& Component)
	{
		const FTransform& T = Component.GetComponentTransform();
		return FTransform(T.GetRotation(), T.GetLocation(), FVector::OneVector);
	}

	/** 直立カプセル(球は HalfHeight == Radius)が Normal の向きに Depth 押し戻されるときの、相手の面の点 */
	FVector TWWq_Contact(const FVector& Center, const FVector& Normal, double Depth, double Radius, double HalfHeight)
	{
		const double Shaft = FMath::Max(0.0, HalfHeight - Radius);
		const double Side = FMath::Clamp(-Normal.Z * 8.0, -1.0, 1.0);
		return Center + FVector(0.0, 0.0, Shaft * Side) - Normal * (Radius - Depth);
	}

	void TWWq_Describe(const AActor* Actor, const UPrimitiveComponent* Component, const FVector& Normal, ETWSurface& OutSurface, uint8& OutFlags)
	{
		OutSurface = ETWSurface::Stone;
		OutFlags = ETWSurfaceFlags::None;
		const ITWSurfaceSource* Source = Cast<ITWSurfaceSource>(Actor);
		if (Source == nullptr)
		{
			Source = Cast<ITWSurfaceSource>(Component);
		}
		if (Source != nullptr)
		{
			Source->DescribeSurface(Component, Normal, OutSurface, OutFlags);
			return;
		}
		const double Slope = FMath::Abs(Normal.Z);
		if (Slope >= 0.35 && Slope <= 0.93)
		{
			OutSurface = ETWSurface::Roof;
		}
	}
}

// ---------------------------------------------------------------------------------------------------------------------
// 準備と動く物体の追跡
// ---------------------------------------------------------------------------------------------------------------------

void FTWUEWorldQuery::Init(UWorld* InWorld)
{
	World = InWorld;
	Ignored.Reset();
	Bodies.Reset();
	Clock = 0.0;
	ScoutLeft = 0.0;
	bAsked = false;
}

void FTWUEWorldQuery::Ignore(const AActor* Actor)
{
	if (Actor != nullptr)
	{
		Ignored.AddUnique(TWeakObjectPtr<const AActor>(Actor));
	}
}

void FTWUEWorldQuery::BeginFrame(double Dt)
{
	if (!(Dt > 1e-6))
	{
		return;
	}
	Clock += Dt;
	LastDt = Dt;
	for (FBody& Body : Bodies)
	{
		Body.Prev = Body.Now;
		if (const UPrimitiveComponent* const Component = Body.Component.Get())
		{
			Body.Now = TWWq_Pose(*Component);
		}
	}
	ScoutLeft -= Dt;
	if (ScoutLeft <= 0.0)
	{
		ScoutLeft = TWWq_ScoutPeriod;
		Scout();
	}
}

void FTWUEWorldQuery::Scout() const
{
	// 触れてから覚えると最初のフレームの速度が 0 になる。近くの動く物は触れる前に覚えておく
	const UWorld* const W = World.Get();
	if (W == nullptr || !bAsked)
	{
		return;
	}
	TArray<FOverlapResult> Found;
	const FTWWq_Filter Filter(Ignored, true);
	W->OverlapMultiByObjectType(Found, LastAt, FQuat::Identity, Filter.Objects, FCollisionShape::MakeSphere(TWWq_ScoutRadius), Filter.Params);
	for (const FOverlapResult& Result : Found)
	{
		BodyFor(Result.GetComponent());
	}
}

int32 FTWUEWorldQuery::BodyFor(UPrimitiveComponent* Component) const
{
	if (Component == nullptr || Component->Mobility != EComponentMobility::Movable)
	{
		return INDEX_NONE;
	}
	int32 Free = INDEX_NONE;
	for (int32 I = 0; I < Bodies.Num(); ++I)
	{
		FBody& Body = Bodies[I];
		if (Body.Component.Get() == Component)
		{
			Body.LastUsed = Clock;
			return I;
		}
		if (Free == INDEX_NONE && Clock - Body.LastUsed > TWWq_KeepSeconds)
		{
			Free = I;
		}
	}
	if (Free == INDEX_NONE)
	{
		Free = Bodies.AddDefaulted();
	}
	FBody& Body = Bodies[Free];
	Body.Component = Component;
	Body.Now = TWWq_Pose(*Component);
	Body.Prev = Body.Now;
	Body.LastUsed = Clock;
	return Free;
}

const FTWUEWorldQuery::FBody* FTWUEWorldQuery::Use(int32 Body) const
{
	if (!Bodies.IsValidIndex(Body))
	{
		return nullptr;
	}
	Bodies[Body].LastUsed = Clock;
	return &Bodies[Body];
}

FVector FTWUEWorldQuery::BodyVelocityAt(int32 Body, const FVector& P) const
{
	const FBody* const B = Use(Body);
	if (B == nullptr || !B->Component.IsValid())
	{
		return FVector::ZeroVector;
	}
	const FVector Before = B->Prev.TransformPosition(B->Now.InverseTransformPosition(P));
	const FVector Velocity = (P - Before) / LastDt;
	return Velocity.ContainsNaN() || Velocity.SizeSquared() > FMath::Square(TWWq_MaxBodySpeed) ? FVector::ZeroVector : Velocity;
}

FVector FTWUEWorldQuery::WorldToBody(int32 Body, const FVector& At) const
{
	const FBody* const B = Use(Body);
	return B != nullptr ? B->Now.InverseTransformPosition(At) : At;
}

FVector FTWUEWorldQuery::BodyToWorld(int32 Body, const FVector& Local) const
{
	const FBody* const B = Use(Body);
	return B != nullptr ? B->Now.TransformPosition(Local) : Local;
}

bool FTWUEWorldQuery::IsBodyValid(int32 Body) const
{
	if (Body == INDEX_NONE)
	{
		return true;
	}
	// 壊れたタンクのように「見えず当たらず」になった物からは、フックも手も外れる
	const FBody* const B = Use(Body);
	const UPrimitiveComponent* const Component = B != nullptr ? B->Component.Get() : nullptr;
	return Component != nullptr && Component->IsRegistered() && Component->IsQueryCollisionEnabled();
}

UPrimitiveComponent* FTWUEWorldQuery::BodyComponent(int32 Body) const
{
	return Bodies.IsValidIndex(Body) ? Bodies[Body].Component.Get() : nullptr;
}

void FTWUEWorldQuery::Describe(const FHitResult& Hit, ETWSurface& OutSurface, uint8& OutFlags)
{
	TWWq_Describe(Hit.GetActor(), Hit.GetComponent(), TWWq_Unit(Hit.ImpactNormal, TWWq_Unit(Hit.Normal, FVector::UpVector)), OutSurface, OutFlags);
}

// ---------------------------------------------------------------------------------------------------------------------
// 掃引
// ---------------------------------------------------------------------------------------------------------------------

void FTWUEWorldQuery::Convert(const FHitResult& Hit, FTWHit& Out) const
{
	Out.bHit = true;
	Out.bStartPenetrating = false;
	Out.Time = FMath::Clamp(static_cast<double>(Hit.Time), 0.0, 1.0);
	Out.Point = Hit.ImpactPoint;
	Out.Depth = 0.0;
	Out.Body = BodyFor(Hit.GetComponent());
	Describe(Hit, Out.Surface, Out.Flags);
}

bool FTWUEWorldQuery::Overlap(const FVector& At, const FCollisionShape& Shape, double Radius, double HalfHeight, const FHitResult* Known, FTWHit& Out) const
{
	const UWorld* const W = World.Get();
	const FTWWq_Filter Filter(Ignored, false);

	UPrimitiveComponent* Deepest = nullptr;
	const AActor* DeepestActor = nullptr;
	FVector Normal = FVector::ZeroVector;
	double Depth = 0.0;
	const auto Consider = [&](UPrimitiveComponent* Component, const AActor* Actor, const FVector& Direction, double Distance)
	{
		const FVector N = TWWq_Unit(Direction, FVector::ZeroVector);
		if (!N.IsZero() && FMath::IsFinite(Distance) && Distance > Depth)
		{
			Deepest = Component;
			DeepestActor = Actor;
			Normal = N;
			Depth = Distance;
		}
	};
	if (Known != nullptr)
	{
		Consider(Known->GetComponent(), Known->GetActor(), Known->Normal, static_cast<double>(Known->PenetrationDepth));
	}

	// 戻り値は「妨げる相手がいたか」で、物体型の問い合わせでは当てにならない。中身の数で判断する
	TArray<FOverlapResult> Found;
	W->OverlapMultiByObjectType(Found, At, FQuat::Identity, Filter.Objects, Shape, Filter.Params);
	bool bUnknown = false;
	TArray<const UPrimitiveComponent*, TInlineAllocator<16>> Seen;
	for (const FOverlapResult& Result : Found)
	{
		UPrimitiveComponent* const Component = Result.GetComponent();
		if (Component == nullptr || Seen.Contains(Component))
		{
			continue;
		}
		Seen.Add(Component);
		FMTDResult Push;
		if (Component->ComputePenetration(Push, Shape, At, FQuat::Identity))
		{
			Consider(Component, Component->GetOwner(), Push.Direction, static_cast<double>(Push.Distance));
		}
		else
		{
			bUnknown = true;
		}
	}
	if (bUnknown && Known == nullptr)
	{
		// インスタンスメッシュは個々の体を部品に答えさせられない。ごく短い掃引なら押し出し量が付いてくる
		FHitResult Hit;
		if (W->SweepSingleByObjectType(Hit, At, At + FVector(0.0, 0.0, 0.25), FQuat::Identity, Filter.Objects, Shape, Filter.Params) && Hit.bStartPenetrating)
		{
			Consider(Hit.GetComponent(), Hit.GetActor(), Hit.Normal, static_cast<double>(Hit.PenetrationDepth));
		}
	}
	if (Depth <= TWWq_Touch)
	{
		// 深さが分からない。少し縮めても重なるなら本当に埋まっている
		constexpr double Shrink = 0.4;
		if (!bUnknown || Found.Num() == 0 || Radius < Shrink * 2.0)
		{
			return false;
		}
		const float R = static_cast<float>(Radius - Shrink);
		const FCollisionShape Small = HalfHeight > Radius ? FCollisionShape::MakeCapsule(R, static_cast<float>(HalfHeight - Shrink)) : FCollisionShape::MakeSphere(R);
		TArray<FOverlapResult> Still;
		W->OverlapMultiByObjectType(Still, At, FQuat::Identity, Filter.Objects, Small, Filter.Params);
		if (Still.Num() == 0 || Still[0].GetComponent() == nullptr)
		{
			return false;
		}
		Deepest = Still[0].GetComponent();
		DeepestActor = Deepest->GetOwner();
		Normal = TWWq_Unit(Known != nullptr ? FVector(Known->Normal) : FVector::ZeroVector, FVector::UpVector);
		Depth = Shrink;
	}
	Out.bHit = true;
	Out.bStartPenetrating = true;
	Out.Time = 0.0;
	Out.Location = At;
	Out.Point = TWWq_Contact(At, Normal, Depth, Radius, HalfHeight);
	Out.Normal = Normal;
	Out.Depth = Depth;
	Out.Body = BodyFor(Deepest);
	TWWq_Describe(DeepestActor, Deepest, Normal, Out.Surface, Out.Flags);
	return true;
}

bool FTWUEWorldQuery::Sweep(const FVector& From, const FVector& To, const FCollisionShape& Shape, double Radius, double HalfHeight, FTWHit& Out) const
{
	Out = FTWHit();
	const UWorld* const W = World.Get();
	if (W == nullptr || From.ContainsNaN() || To.ContainsNaN() || !(Radius > 0.0))
	{
		return false;
	}
	LastAt = From;
	bAsked = true;
	const FVector Delta = To - From;
	const double Length = Delta.Size();
	if (Length < 1e-3)
	{
		// 長さ 0 の掃引はエンジンでは結果が保証されない
		return Overlap(From, Shape, Radius, HalfHeight, nullptr, Out);
	}
	const FVector Dir = Delta / Length;
	const FTWWq_Filter Filter(Ignored, false);
	FVector Shift = FVector::ZeroVector;
	for (int32 Try = 0; Try < 2; ++Try)
	{
		FHitResult Hit;
		if (!W->SweepSingleByObjectType(Hit, From + Shift, To + Shift, FQuat::Identity, Filter.Objects, Shape, Filter.Params))
		{
			return false;
		}
		FVector Normal = TWWq_Unit(Hit.Normal, TWWq_Unit(Hit.ImpactNormal, -Dir));
		const bool bAtStart = Hit.bStartPenetrating || Hit.Time * Length < 0.01;
		if (!bAtStart && FVector::DotProduct(Normal, Dir) >= 0.0)
		{
			// 進んで当たったのに押し返さない向きは数値の乱れ
			const FVector Face = TWWq_Unit(Hit.ImpactNormal, -Dir);
			Normal = FVector::DotProduct(Face, Dir) < 0.0 ? Face : -Dir;
		}
		if (Hit.bStartPenetrating && Overlap(From + Shift, Shape, Radius, HalfHeight, &Hit, Out))
		{
			return true;
		}
		if (bAtStart && Try == 0 && FVector::DotProduct(Normal, Dir) >= 0.0)
		{
			// 触れているだけの面から離れる・沿う動きは止めない。ほんの少し浮かせて先を調べる
			Shift = Normal * 0.05;
			continue;
		}
		Convert(Hit, Out);
		Out.Normal = Normal;
		if (Hit.bStartPenetrating)
		{
			Out.Time = 0.0;
			Out.Point = TWWq_Contact(From, Normal, 0.0, Radius, HalfHeight);
		}
		Out.Location = From + Delta * Out.Time;
		return true;
	}
	return false;
}

bool FTWUEWorldQuery::SweepCapsule(const FVector& From, const FVector& To, double Radius, double HalfHeight, FTWHit& Out) const
{
	const double Half = FMath::Max(HalfHeight, Radius);
	return Sweep(From, To, FCollisionShape::MakeCapsule(static_cast<float>(Radius), static_cast<float>(Half)), Radius, Half, Out);
}

bool FTWUEWorldQuery::SweepSphere(const FVector& From, const FVector& To, double Radius, FTWHit& Out) const
{
	return Sweep(From, To, FCollisionShape::MakeSphere(static_cast<float>(Radius)), Radius, Radius, Out);
}

bool FTWUEWorldQuery::LineTrace(const FVector& From, const FVector& To, FTWHit& Out) const
{
	Out = FTWHit();
	const UWorld* const W = World.Get();
	if (W == nullptr || From.ContainsNaN() || To.ContainsNaN())
	{
		return false;
	}
	const FVector Delta = To - From;
	const double Length = Delta.Size();
	const FTWWq_Filter Filter(Ignored, false);
	FHitResult Hit;
	if (Length < 1e-3 || !W->LineTraceSingleByObjectType(Hit, From, To, Filter.Objects, Filter.Params))
	{
		return false;
	}
	Convert(Hit, Out);
	Out.bStartPenetrating = Hit.bStartPenetrating || Hit.Time * Length < 1e-4;
	Out.Normal = TWWq_Unit(Hit.ImpactNormal, TWWq_Unit(Hit.Normal, -Delta / Length));
	if (Out.bStartPenetrating)
	{
		Out.Time = 0.0;
		Out.Point = From;
	}
	Out.Location = From + Delta * Out.Time;
	return true;
}
