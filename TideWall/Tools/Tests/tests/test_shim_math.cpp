// シムの数学が UE の約束(左手系・度・回転の符号と順序)どおりかを、既知の値と独立な式で確かめる
#include "Core/TWCoreTypes.h"
#include "test_framework.h"

namespace
{
	template<typename A, typename B>
	concept CCanMax = requires(A X, B Y) { FMath::Max(X, Y); };
	template<typename A, typename B, typename C>
	concept CCanClamp = requires(A X, B Y, C Z) { FMath::Clamp(X, Y, Z); };
	template<typename T>
	concept CCanSqrt = requires(T X) { FMath::Sqrt(X); };
	template<typename To, typename From>
	concept CImplicit = std::is_convertible_v<From, To>;

	// 引数の型が違えば UE と同じくコンパイルできない(float と double の混在だけは許される)
	static_assert(!CCanMax<int32, double> && !CCanMax<int32, uint32> && !CCanMax<int32, int64> && CCanMax<float, double> && CCanMax<int32, int32>);
	static_assert(!CCanClamp<double, int32, int32> && !CCanClamp<int32, int32, double> && CCanClamp<double, float, float>);
	static_assert(!CCanSqrt<int32> && CCanSqrt<double>);
	static_assert(std::is_same_v<decltype(FMath::Max(1.f, 2.0)), double> && std::is_same_v<decltype(FMath::FloorToInt(1.0)), int64> && std::is_same_v<decltype(FMath::FloorToInt(1.f)), int32>);
	// 紛らわしい暗黙変換は無い
	static_assert(!CImplicit<FVector, double> && !CImplicit<FVector, FVector2D> && !CImplicit<FQuat, FRotator> && !CImplicit<FRotator, FQuat> && !CImplicit<FTransform, FVector>);

	FVector RandomDir(FTWRandom& Rng)
	{
		for (;;)
		{
			const FVector V(Rng.Range(-1.0, 1.0), Rng.Range(-1.0, 1.0), Rng.Range(-1.0, 1.0));
			if (V.SizeSquared() > 0.01 && V.SizeSquared() < 1.0)
			{
				return V.GetSafeNormal();
			}
		}
	}
	FQuat RandomQuat(FTWRandom& Rng)
	{
		return FQuat(RandomDir(Rng), Rng.Range(-3.1, 3.1));
	}
}

TW_TEST(Shim_ScalarMath)
{
	TW_CHECK(FMath::Clamp(5, 0, 3) == 3 && FMath::Clamp(-1.0, 0.0, 1.0) == 0.0);
	TW_CHECK(FMath::Sign(-2.0) == -1.0 && FMath::Sign(0.0) == 0.0 && FMath::Abs(-3) == 3 && FMath::Square(-3) == 9);
	// 0.5 は切り上げ(負でも +∞ 側)
	TW_CHECK(FMath::RoundToInt(2.5) == 3 && FMath::RoundToInt(-2.5) == -2 && FMath::RoundToInt(-2.51) == -3);
	TW_CHECK(FMath::FloorToInt32(-0.1) == -1 && FMath::CeilToInt32(0.1) == 1 && FMath::TruncToInt32(-1.9) == -1);
	TW_NEAR(FMath::Fmod(-7.5, 2.0), -1.5, 0.0);
	TW_NEAR(FMath::Fmod(3.0, 0.0), 0.0, 0.0);
	TW_NEAR(FMath::Frac(-0.25), 0.75, 0.0);
	TW_NEAR(FMath::Acos(1.0000001), 0.0, 0.0);
	TW_NEAR(FMath::Asin(-2.0), -UE_DOUBLE_HALF_PI, 1e-15);
	TW_NEAR(FMath::DegreesToRadians(180.0), UE_DOUBLE_PI, 1e-15);
	TW_NEAR(FMath::Pow(2.0, 0.5), UE_DOUBLE_SQRT_2, 1e-15);
	TW_CHECK(FMath::IsNearlyZero(1e-9) && !FMath::IsNearlyZero(1e-7) && FMath::IsNearlyEqual(1.0, 1.05, 0.1));
	TW_CHECK(FMath::IsFinite(1.0) && !FMath::IsFinite(FMath::Loge(0.0)) && FMath::IsNaN(FMath::Sqrt(-1.0)));
	TW_NEAR(FMath::UnwindDegrees(540.0), 180.0, 0.0);
	TW_NEAR(FMath::UnwindDegrees(-190.0), 170.0, 0.0);
	TW_NEAR(FMath::UnwindDegrees(-180.0), -180.0, 0.0);
	TW_NEAR(FMath::FindDeltaAngleDegrees(170.0, -170.0), 20.0, 1e-12);
	TW_NEAR(FMath::FindDeltaAngleDegrees(-170.0, 170.0), -20.0, 1e-12);
	TW_TRIPS(FMath::UnwindDegrees(FMath::Loge(0.0)));
	TW_TRIPS(FMath::FloorToInt32(1e12));
}

TW_TEST(Shim_Interpolation)
{
	TW_NEAR(FMath::Lerp(2.0, 4.0, 0.25), 2.5, 0.0);
	TW_NEAR(FMath::Lerp(FVector(0.0, 0.0, 0.0), FVector(2.0, 4.0, 6.0), 0.5), FVector(1.0, 2.0, 3.0), 1e-12);
	TW_NEAR(FMath::Lerp(FRotator(0.0, 170.0, 0.0), FRotator(0.0, -170.0, 0.0), 0.5).Yaw, 180.0, 1e-9);
	TW_NEAR(FMath::SmoothStep(0.0, 1.0, 0.25), 0.15625, 1e-15);
	TW_NEAR(FMath::SmoothStep(1.0, 3.0, 5.0), 1.0, 0.0);
	TW_NEAR(FMath::InterpEaseInOut(0.0, 1.0, 0.25f, 2.f), 0.125, 1e-7);
	TW_NEAR(FMath::InterpEaseInOut(0.0, 1.0, 0.75f, 2.f), 0.875, 1e-7);
	TW_NEAR(FMath::InterpEaseOut(0.0, 10.0, 0.5f, 2.f), 7.5, 1e-6);
	TW_NEAR(FMath::FInterpTo(0.0, 100.0, 0.1, 5.0), 50.0, 1e-9);
	TW_NEAR(FMath::FInterpTo(0.0, 100.0, 1.0, 5.0), 100.0, 0.0);
	TW_NEAR(FMath::FInterpTo(0.0, 100.0, 0.1, 0.0), 100.0, 0.0);
	TW_NEAR(FMath::FInterpConstantTo(0.0, -100.0, 0.1, 50.0), -5.0, 1e-9);
	TW_NEAR(FMath::VInterpTo(FVector::ZeroVector, FVector(10.0, 0.0, 0.0), 0.5f, 1.f), FVector(5.0, 0.0, 0.0), 1e-9);
	TW_NEAR(FMath::VInterpConstantTo(FVector::ZeroVector, FVector(0.0, 10.0, 0.0), 0.5f, 4.f), FVector(0.0, 2.0, 0.0), 1e-9);
	TW_NEAR(FMath::RInterpTo(FRotator(0.0, 170.0, 0.0), FRotator(0.0, -170.0, 0.0), 0.5f, 1.f), FRotator(0.0, 180.0, 0.0), 1e-9);
	TW_NEAR(FMath::GetMappedRangeValueClamped(FVector2D(0.0, 10.0), FVector2D(1.0, 2.0), 25.0), 2.0, 0.0);
	TW_NEAR(FMath::GetMappedRangeValueUnclamped(FVector2D(0.0, 10.0), FVector2D(1.0, 2.0), 25.0), 3.5, 1e-12);
}

TW_TEST(Shim_Vector)
{
	const FVector X = FVector::ForwardVector;
	const FVector Y = FVector::RightVector;
	const FVector Z = FVector::UpVector;
	TW_NEAR(FVector::CrossProduct(X, Y), Z, 0.0);
	TW_NEAR(Y ^ Z, X, 0.0);
	TW_NEAR(FVector::DotProduct(FVector(1.0, 2.0, 3.0), FVector(4.0, 5.0, 6.0)), 32.0, 0.0);
	TW_NEAR(FVector(3.0, 4.0, 12.0).Size(), 13.0, 1e-12);
	TW_NEAR(FVector(3.0, 4.0, 12.0).Size2D(), 5.0, 1e-12);
	TW_NEAR(FVector(3.0, 4.0, 12.0).GetSafeNormal2D(), FVector(0.6, 0.8, 0.0), 1e-12);
	// 許容値は長さの 2 乗に効く: 長さ 9e-5 は 0 とみなされ、1.1e-4 は正規化される
	TW_NEAR(FVector(9e-5, 0.0, 0.0).GetSafeNormal(), FVector::ZeroVector, 0.0);
	TW_NEAR(FVector(1.1e-4, 0.0, 0.0).GetSafeNormal(), X, 1e-12);
	TW_NEAR(FVector::ZeroVector.GetSafeNormal(UE_SMALL_NUMBER, Z), Z, 0.0);
	TW_NEAR(X.RotateAngleAxis(90.0, Z), Y, 1e-12);
	TW_NEAR(FVector(1.0, 2.0, 3.0).ProjectOnTo(FVector(0.0, 0.0, 5.0)), FVector(0.0, 0.0, 3.0), 1e-12);
	TW_NEAR(FVector::VectorPlaneProject(FVector(1.0, 2.0, 3.0), Z), FVector(1.0, 2.0, 0.0), 1e-12);
	TW_NEAR(FVector(30.0, 40.0, 7.0).GetClampedToMaxSize2D(10.0), FVector(6.0, 8.0, 7.0), 1e-12);
	TW_NEAR(FVector(0.0, 0.0, 9.0).GetClampedToMaxSize(4.0), FVector(0.0, 0.0, 4.0), 1e-12);
	TW_NEAR(FVector(1.0, 1.0, UE_DOUBLE_SQRT_2).Rotation(), FRotator(45.0, 45.0, 0.0), 1e-9);
	TW_NEAR(FVector(1.0, -1.0, 0.0).MirrorByVector(Y), FVector(1.0, 1.0, 0.0), 1e-12);
	TW_NEAR(FVector2D(1.0, 0.0).GetRotated(90.0), FVector2D(0.0, 1.0), 1e-12);
	TW_CHECK(FVector(1.0, 2.0, 3.0).ToString() == TEXT("X=1.000 Y=2.000 Z=3.000"));
	TW_CHECK(FVector().ContainsNaN() && FVector2D().ContainsNaN() && FQuat().ContainsNaN() && FRotator().ContainsNaN());
	TW_CHECK(!FTransform().ContainsNaN());
}

TW_TEST(Shim_RotatorConventions)
{
	TW_NEAR(FRotator(0.0, 90.0, 0.0).Vector(), FVector(0.0, 1.0, 0.0), 1e-12);        // ヨーは右回り(+X → +Y)
	TW_NEAR(FRotator(90.0, 0.0, 0.0).Vector(), FVector(0.0, 0.0, 1.0), 1e-12);        // ピッチは上向き
	TW_NEAR(FRotator(90.0, 0.0, 0.0).RotateVector(FVector::UpVector), FVector(-1.0, 0.0, 0.0), 1e-12);
	TW_NEAR(FRotator(0.0, 0.0, 90.0).RotateVector(FVector::RightVector), FVector(0.0, 0.0, -1.0), 1e-12);   // ロールは右が下がる
	TW_NEAR(FRotator(0.0, 0.0, 90.0).RotateVector(FVector::UpVector), FVector(0.0, 1.0, 0.0), 1e-12);
	TW_NEAR(FRotator(0.0, 90.0, 0.0).Quaternion(), FQuat(0.0, 0.0, UE_DOUBLE_SQRT_2 / 2.0, UE_DOUBLE_SQRT_2 / 2.0), 1e-12);
	TW_NEAR(FRotator::NormalizeAxis(-180.0), 180.0, 0.0);
	TW_NEAR(FRotator::NormalizeAxis(270.0), -90.0, 0.0);
	TW_NEAR(FRotator::ClampAxis(-90.0), 270.0, 0.0);
	FTWRandom Rng(11);
	for (int32 I = 0; I < 2000; ++I)
	{
		const FRotator R(Rng.Range(-89.0, 89.0), Rng.Range(-180.0, 180.0), Rng.Range(-179.0, 179.0));
		const double SP = FMath::Sin(FMath::DegreesToRadians(R.Pitch));
		const double CP = FMath::Cos(FMath::DegreesToRadians(R.Pitch));
		const double SY = FMath::Sin(FMath::DegreesToRadians(R.Yaw));
		const double CY = FMath::Cos(FMath::DegreesToRadians(R.Yaw));
		const double SR = FMath::Sin(FMath::DegreesToRadians(R.Roll));
		const double CR = FMath::Cos(FMath::DegreesToRadians(R.Roll));
		// 行列で書いた定義(四元数の式とは独立)
		const FQuat Q = R.Quaternion();
		TW_NEAR(Q.GetAxisX(), FVector(CP * CY, CP * SY, SP), 1e-12);
		TW_NEAR(Q.GetAxisY(), FVector(SR * SP * CY - CR * SY, SR * SP * SY + CR * CY, -SR * CP), 1e-12);
		TW_NEAR(Q.GetAxisZ(), FVector(-(CR * SP * CY + SR * SY), CY * SR - CR * SP * SY, CR * CP), 1e-12);
		TW_NEAR(Q.Rotator(), R, 1e-9);
		TW_NEAR(FRotationMatrix(R).ToQuat(), Q, 1e-12);
		TW_NEAR(R.Vector(), Q.GetForwardVector(), 1e-12);
	}
	for (const double Pitch : { 90.0, -90.0 })
	{
		// 真上・真下でも、同じ向きを表す角度へ戻る
		const FQuat Q = FRotator(Pitch, 40.0, 25.0).Quaternion();
		TW_NEAR(Q.Rotator().Quaternion(), Q, 1e-3);
	}
}

TW_TEST(Shim_Quaternion)
{
	FTWRandom Rng(12);
	const FQuat Yaw = FRotator(0.0, 90.0, 0.0).Quaternion();
	const FQuat Pitch = FRotator(90.0, 0.0, 0.0).Quaternion();
	// A * B は B が先
	TW_NEAR((Yaw * Pitch).RotateVector(FVector::ForwardVector), FVector(0.0, 0.0, 1.0), 1e-12);
	TW_NEAR((Pitch * Yaw).RotateVector(FVector::ForwardVector), FVector(0.0, 1.0, 0.0), 1e-12);
	TW_NEAR(FQuat::FindBetweenNormals(FVector::ForwardVector, FVector::BackwardVector).RotateVector(FVector::ForwardVector), FVector::BackwardVector, 1e-12);
	for (int32 I = 0; I < 1000; ++I)
	{
		const FQuat A = RandomQuat(Rng);
		const FQuat B = RandomQuat(Rng);
		const FVector V = RandomDir(Rng) * Rng.Range(0.1, 100.0);
		TW_NEAR((A * B) * V, A * (B * V), 1e-10);
		TW_NEAR(A.UnrotateVector(A.RotateVector(V)), V, 1e-10);
		TW_NEAR(A.Inverse() * V, A.UnrotateVector(V), 1e-10);
		const FVector U = RandomDir(Rng);
		const FVector W = RandomDir(Rng);
		TW_NEAR(FQuat::FindBetweenNormals(U, W).RotateVector(U), W, 1e-7);
		TW_NEAR(FQuat::FindBetweenVectors(U * 3.0, W * 9.0).RotateVector(U), W, 1e-7);
		FVector Axis;
		double Angle = 0.0;
		A.ToAxisAndAngle(Axis, Angle);
		TW_NEAR(FQuat(Axis, Angle), A, 1e-9);
		TW_NEAR(V.RotateAngleAxisRad(Angle, Axis), A * V, 1e-9);
		TW_NEAR(FQuat::MakeFromRotationVector(A.ToRotationVector()), A, 1e-9);
		// 補間は短い側を一定の角速度で進む
		const double T = Rng.Unit();
		const FQuat S = FQuat::Slerp(A, B, T);
		TW_CHECK(S.IsNormalized());
		TW_NEAR(A.AngularDistance(S), A.AngularDistance(B) * T, 2e-3);
		FQuat Swing;
		FQuat Twist;
		A.ToSwingTwist(FVector::UpVector, Swing, Twist);
		TW_NEAR(Swing * Twist, A, 1e-9);
		TW_NEAR(Twist.GetAxisZ(), FVector::UpVector, 1e-9);
	}
}

TW_TEST(Shim_RotationMatrixMakeFrom)
{
	FTWRandom Rng(13);
	TW_NEAR(FRotationMatrix::MakeFromX(FVector::ForwardVector).ToQuat(), FQuat::Identity, 1e-12);
	TW_NEAR(FRotationMatrix::MakeFromX(FVector(0.0, 5.0, 0.0)).Rotator(), FRotator(0.0, 90.0, 0.0), 1e-9);
	for (int32 I = 0; I < 1000; ++I)
	{
		const FVector P = RandomDir(Rng);
		const FVector S = RandomDir(Rng);
		const FMatrix All[8] = { FRotationMatrix::MakeFromX(P), FRotationMatrix::MakeFromXZ(P, S), FRotationMatrix::MakeFromXY(P, S), FRotationMatrix::MakeFromYX(P, S),
			FRotationMatrix::MakeFromYZ(P, S), FRotationMatrix::MakeFromZX(P, S), FRotationMatrix::MakeFromZY(P, S), FRotationMatrix::MakeFromZ(P) };
		const EAxis::Type Exact[8] = { EAxis::X, EAxis::X, EAxis::X, EAxis::Y, EAxis::Y, EAxis::Z, EAxis::Z, EAxis::Z };
		const EAxis::Type Loose[8] = { EAxis::Z, EAxis::Z, EAxis::Y, EAxis::X, EAxis::Z, EAxis::X, EAxis::Y, EAxis::None };
		for (int32 K = 0; K < 8; ++K)
		{
			const FVector X = All[K].GetUnitAxis(EAxis::X);
			const FVector Y = All[K].GetUnitAxis(EAxis::Y);
			const FVector Z = All[K].GetUnitAxis(EAxis::Z);
			TW_NEAR(X ^ Y, Z, 1e-9);                                                  // 直交し、裏返らない
			TW_NEAR(All[K].GetUnitAxis(Exact[K]), P, 1e-9);
			if (Loose[K] != EAxis::None)
			{
				TW_CHECK((All[K].GetUnitAxis(Loose[K]) | (K == 0 ? FVector::UpVector : S)) > 0.0);
			}
			TW_NEAR(All[K].ToQuat().GetAxisX(), X, 1e-9);
			TW_NEAR(All[K].ToQuat().GetAxisZ(), Z, 1e-9);
		}
		TW_NEAR(FRotationMatrix::MakeFromX(P).Rotator(), P.Rotation(), 1e-6);         // ロール 0 の LookAt と一致
		TW_NEAR(FRotationMatrix::MakeFromXZ(P, P).GetUnitAxis(EAxis::X), P, 1e-9);    // 平行でも壊れない
	}
}

TW_TEST(Shim_Transform)
{
	FTWRandom Rng(14);
	const FTransform A(FRotator(0.0, 90.0, 0.0), FVector(100.0, 0.0, 0.0), FVector(2.0, 2.0, 2.0));
	TW_NEAR(A.TransformPosition(FVector(1.0, 0.0, 0.0)), FVector(100.0, 2.0, 0.0), 1e-12);
	TW_NEAR(A.TransformVectorNoScale(FVector(1.0, 0.0, 0.0)), FVector(0.0, 1.0, 0.0), 1e-12);
	TW_NEAR(FTransform::Identity.TransformPosition(FVector(1.0, 2.0, 3.0)), FVector(1.0, 2.0, 3.0), 0.0);
	for (int32 I = 0; I < 500; ++I)
	{
		const double S = Rng.Range(0.5, 2.0);
		const FTransform P(RandomQuat(Rng), RandomDir(Rng) * 50.0, FVector(S, S, S));
		const FTransform Q(RandomQuat(Rng), RandomDir(Rng) * 50.0);
		const FVector V = RandomDir(Rng) * 10.0;
		// A * B は A が先(子 * 親)
		TW_NEAR((P * Q).TransformPosition(V), Q.TransformPosition(P.TransformPosition(V)), 1e-9);
		TW_NEAR(P.InverseTransformPosition(P.TransformPosition(V)), V, 1e-9);
		TW_NEAR(P.Inverse().TransformPosition(P.TransformPosition(V)), V, 1e-9);
		TW_CHECK((P.GetRelativeTransform(Q) * Q).Equals(P, 1e-8));
		TW_NEAR(P.InverseTransformVector(P.TransformVector(V)), V, 1e-9);
	}
}
