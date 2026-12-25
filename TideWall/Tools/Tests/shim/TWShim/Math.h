// FMath と幾何型。左手系・行ベクトル・度の約束は UE に合わせる。既定コンストラクターは NaN を入れ、初期化忘れを表に出す
#pragma once

#include <cmath>

#include "TWShim/String.h"

#define UE_PI (3.1415926535897932f)
#define UE_SMALL_NUMBER (1.e-8f)
#define UE_KINDA_SMALL_NUMBER (1.e-4f)
#define UE_BIG_NUMBER (3.4e+38f)
#define UE_EULERS_NUMBER (2.71828182845904523536f)
#define UE_INV_PI (0.31830988618f)
#define UE_HALF_PI (1.57079632679f)
#define UE_TWO_PI (6.28318530717f)
#define UE_SQRT_2 (1.4142135623730950488016887242097f)
#define UE_DOUBLE_PI (3.141592653589793238462643383279502884197169399)
#define UE_DOUBLE_SMALL_NUMBER (1.e-8)
#define UE_DOUBLE_KINDA_SMALL_NUMBER (1.e-4)
#define UE_DOUBLE_BIG_NUMBER (3.4e+38)
#define UE_DOUBLE_HALF_PI (1.57079632679489661923)
#define UE_DOUBLE_TWO_PI (6.28318530717958647692)
#define UE_DOUBLE_SQRT_2 (1.4142135623730950488016887242097)
#define UE_THRESH_VECTOR_NORMALIZED (0.01f)
#define UE_THRESH_QUAT_NORMALIZED (0.01f)

namespace UE::Math
{
	template<typename T> struct TVector;
	template<typename T> struct TVector2;
	template<typename T> struct TRotator;
	template<typename T> struct TQuat;
	template<typename T> struct TMatrix;
	template<typename T> struct TTransform;
}

using FVector = UE::Math::TVector<double>;
using FVector3f = UE::Math::TVector<float>;
using FVector3d = UE::Math::TVector<double>;
using FVector2D = UE::Math::TVector2<double>;
using FVector2f = UE::Math::TVector2<float>;
using FRotator = UE::Math::TRotator<double>;
using FRotator3f = UE::Math::TRotator<float>;
using FQuat = UE::Math::TQuat<double>;
using FQuat4f = UE::Math::TQuat<float>;
using FMatrix = UE::Math::TMatrix<double>;
using FTransform = UE::Math::TTransform<double>;

namespace EAxis
{
	enum Type { None, X, Y, Z };
}

namespace TWShim
{
	template<typename A, typename B>
	concept CMixedFloat = std::is_floating_point_v<A> && std::is_floating_point_v<B> && !std::is_same_v<A, B>;
	template<typename A, typename B, typename C>
	concept CMixedFloat3 = std::is_floating_point_v<A> && std::is_floating_point_v<B> && std::is_floating_point_v<C> && !(std::is_same_v<A, B> && std::is_same_v<B, C>);
}

// float 版と double 版だけを用意する。整数を渡すと曖昧になり、コンパイルエラーになる
#define TW_SHIM_REAL1(Name, Expr) \
	static float Name(float V) { return static_cast<float>(Expr); } \
	static double Name(double V) { return static_cast<double>(Expr); }
#define TW_SHIM_REAL2(Name, Expr) \
	static float Name(float A, float B) { return static_cast<float>(Expr); } \
	static double Name(double A, double B) { return static_cast<double>(Expr); } \
	template<typename TA, typename TB> requires TWShim::CMixedFloat<TA, TB> \
	static double Name(TA A, TB B) { return Name(static_cast<double>(A), static_cast<double>(B)); }

struct FMath
{
	// --- 大小。引数の型は同じでなければならない(float と double の混在だけは double になる)
	template<typename T> static constexpr T Max(const T A, const T B) { return B < A ? A : B; }
	template<typename T> static constexpr T Min(const T A, const T B) { return A < B ? A : B; }
	template<typename T> static constexpr T Clamp(const T X, const T MinValue, const T MaxValue) { return Max(Min(X, MaxValue), MinValue); }
	template<typename TA, typename TB> requires TWShim::CMixedFloat<TA, TB>
	static constexpr double Max(TA A, TB B) { return Max<double>(A, B); }
	template<typename TA, typename TB> requires TWShim::CMixedFloat<TA, TB>
	static constexpr double Min(TA A, TB B) { return Min<double>(A, B); }
	template<typename TA, typename TB, typename TC> requires TWShim::CMixedFloat3<TA, TB, TC>
	static constexpr double Clamp(TA X, TB A, TC B) { return Clamp<double>(X, A, B); }
	template<typename T> static constexpr T Max3(const T A, const T B, const T C) { return Max(Max(A, B), C); }
	template<typename T> static constexpr T Min3(const T A, const T B, const T C) { return Min(Min(A, B), C); }
	template<typename T> static constexpr T Abs(const T A) { return A < static_cast<T>(0) ? static_cast<T>(-A) : (A == static_cast<T>(0) ? static_cast<T>(0) : A); }
	template<typename T> static constexpr T Sign(const T A) { return A > static_cast<T>(0) ? static_cast<T>(1) : (A < static_cast<T>(0) ? static_cast<T>(-1) : static_cast<T>(0)); }
	template<typename T> static constexpr T Square(const T A) { return A * A; }
	template<typename T> static constexpr T Cube(const T A) { return A * A * A; }
	template<typename T> static constexpr bool IsWithin(const T& V, const T& MinValue, const T& MaxValue) { return V >= MinValue && V < MaxValue; }
	template<typename T> static constexpr bool IsWithinInclusive(const T& V, const T& MinValue, const T& MaxValue) { return V >= MinValue && V <= MaxValue; }

	// --- 初等関数
	TW_SHIM_REAL1(Sin, std::sin(V))
	TW_SHIM_REAL1(Cos, std::cos(V))
	TW_SHIM_REAL1(Tan, std::tan(V))
	TW_SHIM_REAL1(Asin, std::asin(V < -1 ? -1 : (V < 1 ? V : 1)))
	TW_SHIM_REAL1(Acos, std::acos(V < -1 ? -1 : (V < 1 ? V : 1)))
	TW_SHIM_REAL1(Atan, std::atan(V))
	TW_SHIM_REAL1(Sinh, std::sinh(V))
	TW_SHIM_REAL1(Cosh, std::cosh(V))
	TW_SHIM_REAL1(Tanh, std::tanh(V))
	TW_SHIM_REAL1(Exp, std::exp(V))
	TW_SHIM_REAL1(Exp2, std::exp2(V))
	TW_SHIM_REAL1(Loge, std::log(V))
	TW_SHIM_REAL1(Log2, std::log2(V))
	TW_SHIM_REAL1(Sqrt, std::sqrt(V))
	TW_SHIM_REAL1(InvSqrt, 1 / std::sqrt(V))
	TW_SHIM_REAL1(Frac, V - std::floor(V))
	TW_SHIM_REAL1(Fractional, V - std::trunc(V))
	TW_SHIM_REAL2(Atan2, std::atan2(A, B))
	TW_SHIM_REAL2(Pow, std::pow(A, B))
	// 割る数がほぼ 0 のときは 0 を返す
	TW_SHIM_REAL2(Fmod, std::fabs(B) <= 1.e-8f ? 0 : std::fmod(A, B))
	template<typename T> requires std::is_floating_point_v<T>
	static void SinCos(T* ScalarSin, T* ScalarCos, std::type_identity_t<T> Value) { *ScalarSin = Sin(Value); *ScalarCos = Cos(Value); }

	// --- 丸め
	TW_SHIM_REAL1(Floor, std::floor(V))
	static float FloorToFloat(float V) { return std::floor(V); }
	static double FloorToDouble(double V) { return std::floor(V); }
	static float CeilToFloat(float V) { return std::ceil(V); }
	static double CeilToDouble(double V) { return std::ceil(V); }
	static float RoundToFloat(float V) { return std::floor(V + 0.5f); }
	static double RoundToDouble(double V) { return std::floor(V + 0.5); }
	static float TruncToFloat(float V) { return std::trunc(V); }
	static double TruncToDouble(double V) { return std::trunc(V); }
	static int32 FloorToInt32(float V) { return ToInt<int32>(std::floor(V)); }
	static int32 FloorToInt32(double V) { return ToInt<int32>(std::floor(V)); }
	static int64 FloorToInt64(double V) { return ToInt<int64>(std::floor(V)); }
	static int32 FloorToInt(float V) { return FloorToInt32(V); }
	static int64 FloorToInt(double V) { return FloorToInt64(V); }
	static int32 CeilToInt32(float V) { return ToInt<int32>(std::ceil(V)); }
	static int32 CeilToInt32(double V) { return ToInt<int32>(std::ceil(V)); }
	static int64 CeilToInt64(double V) { return ToInt<int64>(std::ceil(V)); }
	static int32 CeilToInt(float V) { return CeilToInt32(V); }
	static int64 CeilToInt(double V) { return CeilToInt64(V); }
	static int32 RoundToInt32(float V) { return FloorToInt32(V + 0.5f); }
	static int32 RoundToInt32(double V) { return FloorToInt32(V + 0.5); }
	static int64 RoundToInt64(double V) { return FloorToInt64(V + 0.5); }
	static int32 RoundToInt(float V) { return RoundToInt32(V); }
	static int64 RoundToInt(double V) { return RoundToInt64(V); }
	static int32 TruncToInt32(float V) { return ToInt<int32>(std::trunc(V)); }
	static int32 TruncToInt32(double V) { return ToInt<int32>(std::trunc(V)); }
	static int64 TruncToInt64(double V) { return ToInt<int64>(std::trunc(V)); }
	static int32 TruncToInt(float V) { return TruncToInt32(V); }
	static int64 TruncToInt(double V) { return TruncToInt64(V); }

	// --- 判定
	static bool IsNearlyZero(float V, float ErrorTolerance = UE_SMALL_NUMBER) { return Abs(V) <= ErrorTolerance; }
	static bool IsNearlyZero(double V, double ErrorTolerance = UE_DOUBLE_SMALL_NUMBER) { return Abs(V) <= ErrorTolerance; }
	static bool IsNearlyEqual(float A, float B, float ErrorTolerance = UE_SMALL_NUMBER) { return Abs(A - B) <= ErrorTolerance; }
	static bool IsNearlyEqual(double A, double B, double ErrorTolerance = UE_DOUBLE_SMALL_NUMBER) { return Abs(A - B) <= ErrorTolerance; }
	static bool IsFinite(float V) { return std::isfinite(V); }
	static bool IsFinite(double V) { return std::isfinite(V); }
	static bool IsNaN(float V) { return std::isnan(V); }
	static bool IsNaN(double V) { return std::isnan(V); }
	template<typename T> static constexpr bool IsPowerOfTwo(T V) { return (V & (V - 1)) == static_cast<T>(0); }
	template<typename T> static constexpr T DivideAndRoundUp(T Dividend, T Divisor) { return (Dividend + Divisor - 1) / Divisor; }
	template<typename T> static constexpr T DivideAndRoundDown(T Dividend, T Divisor) { return Dividend / Divisor; }
	static double GridSnap(double Location, double Grid) { return Grid == 0.0 ? Location : FloorToDouble((Location + 0.5 * Grid) / Grid) * Grid; }

	// --- 角度
	static constexpr float DegreesToRadians(float V) { return V * (UE_PI / 180.f); }
	static constexpr double DegreesToRadians(double V) { return V * (UE_DOUBLE_PI / 180.0); }
	static constexpr float RadiansToDegrees(float V) { return V * (180.f / UE_PI); }
	static constexpr double RadiansToDegrees(double V) { return V * (180.0 / UE_DOUBLE_PI); }
	static float UnwindDegrees(float A) { return Unwind(A, 180.f); }
	static double UnwindDegrees(double A) { return Unwind(A, 180.0); }
	static float UnwindRadians(float A) { return Unwind(A, UE_PI); }
	static double UnwindRadians(double A) { return Unwind(A, UE_DOUBLE_PI); }
	/** A1 から A2 へ、近い側を回る差(度) */
	static double FindDeltaAngleDegrees(double A1, double A2) { return UnwindDegrees(A2 - A1); }
	static float FindDeltaAngleDegrees(float A1, float A2) { return UnwindDegrees(A2 - A1); }
	static double FindDeltaAngleRadians(double A1, double A2) { return UnwindRadians(A2 - A1); }
	static float FindDeltaAngleRadians(float A1, float A2) { return UnwindRadians(A2 - A1); }

	// --- 補間
	/** A と B は同じ型。係数は float でも double でもよい */
	template<typename T, typename U> requires(std::is_floating_point_v<U>)
	static T Lerp(const T& A, const T& B, const U& Alpha);
	template<typename TA, typename TB, typename U> requires TWShim::CMixedFloat<TA, TB>
	static double Lerp(const TA& A, const TB& B, const U& Alpha) { return Lerp<double>(A, B, static_cast<double>(Alpha)); }
	template<typename T> static T BiLerp(const T& P00, const T& P10, const T& P01, const T& P11, float FracX, float FracY) { return Lerp(Lerp(P00, P10, FracX), Lerp(P01, P11, FracX), FracY); }
	template<typename T> static T CubicInterp(const T& P0, const T& T0, const T& P1, const T& T1, float A)
	{
		const float A2 = A * A;
		const float A3 = A2 * A;
		return static_cast<T>(((2 * A3) - (3 * A2) + 1) * P0) + static_cast<T>((A3 - (2 * A2) + A) * T0) + static_cast<T>((A3 - A2) * T1) + static_cast<T>(((-2 * A3) + (3 * A2)) * P1);
	}
	// 補間曲線の係数は UE でも float
	template<typename T> static T InterpEaseIn(const T& A, const T& B, float Alpha, float Exponent) { return Lerp(A, B, Pow(Alpha, Exponent)); }
	template<typename T> static T InterpEaseOut(const T& A, const T& B, float Alpha, float Exponent) { return Lerp(A, B, 1.f - Pow(1.f - Alpha, Exponent)); }
	template<typename T> static T InterpEaseInOut(const T& A, const T& B, float Alpha, float Exponent)
	{
		return Lerp(A, B, Alpha < 0.5f ? InterpEaseIn(0.f, 1.f, Alpha * 2.f, Exponent) * 0.5f : InterpEaseOut(0.f, 1.f, Alpha * 2.f - 1.f, Exponent) * 0.5f + 0.5f);
	}
	template<typename T> static T InterpSinIn(const T& A, const T& B, float Alpha) { return Lerp(A, B, -1.f * Cos(Alpha * UE_HALF_PI) + 1.f); }
	template<typename T> static T InterpSinOut(const T& A, const T& B, float Alpha) { return Lerp(A, B, Sin(Alpha * UE_HALF_PI)); }
	template<typename T> static T InterpSinInOut(const T& A, const T& B, float Alpha)
	{
		return Lerp(A, B, Alpha < 0.5f ? InterpSinIn(0.f, 1.f, Alpha * 2.f) * 0.5f : InterpSinOut(0.f, 1.f, Alpha * 2.f - 1.f) * 0.5f + 0.5f);
	}
	static float SmoothStep(float A, float B, float X) { return SmoothStepT(A, B, X); }
	static double SmoothStep(double A, double B, double X) { return SmoothStepT(A, B, X); }
	template<typename TA, typename TB, typename TC> requires TWShim::CMixedFloat3<TA, TB, TC>
	static double SmoothStep(TA A, TB B, TC X) { return SmoothStepT<double>(A, B, X); }

	/** 差に比例して近づく。InterpSpeed が 0 以下なら一気に移る */
	template<typename T1, typename T2, typename T3, typename T4>
	static auto FInterpTo(T1 Current, T2 Target, T3 DeltaTime, T4 InterpSpeed)
	{
		using R = std::common_type_t<T1, T2, T3, T4>;
		static_assert(std::is_floating_point_v<R>);
		if (static_cast<R>(InterpSpeed) <= 0)
		{
			return static_cast<R>(Target);
		}
		const R Dist = static_cast<R>(Target) - static_cast<R>(Current);
		if (Square(Dist) < static_cast<R>(UE_SMALL_NUMBER))
		{
			return static_cast<R>(Target);
		}
		return static_cast<R>(Current) + Dist * Clamp<R>(static_cast<R>(DeltaTime) * static_cast<R>(InterpSpeed), 0, 1);
	}
	template<typename T1, typename T2, typename T3, typename T4>
	static auto FInterpConstantTo(T1 Current, T2 Target, T3 DeltaTime, T4 InterpSpeed)
	{
		using R = std::common_type_t<T1, T2, T3, T4>;
		static_assert(std::is_floating_point_v<R>);
		const R Dist = static_cast<R>(Target) - static_cast<R>(Current);
		if (Square(Dist) < static_cast<R>(UE_SMALL_NUMBER))
		{
			return static_cast<R>(Target);
		}
		const R Step = static_cast<R>(InterpSpeed) * static_cast<R>(DeltaTime);
		return static_cast<R>(Current) + Clamp<R>(Dist, -Step, Step);
	}
	static FVector VInterpTo(const FVector& Current, const FVector& Target, float DeltaTime, float InterpSpeed);
	static FVector VInterpConstantTo(const FVector& Current, const FVector& Target, float DeltaTime, float InterpSpeed);
	static FVector VInterpNormalRotationTo(const FVector& Current, const FVector& Target, float DeltaTime, float RotationSpeedDegrees);
	static FRotator RInterpTo(const FRotator& Current, const FRotator& Target, float DeltaTime, float InterpSpeed);
	static FQuat QInterpTo(const FQuat& Current, const FQuat& Target, float DeltaTime, float InterpSpeed);

	template<typename T, typename T2>
	static auto GetRangePct(T MinValue, T MaxValue, T2 Value)
	{
		const T Divisor = MaxValue - MinValue;
		if (IsNearlyZero(Divisor))
		{
			return Value >= MaxValue ? static_cast<T>(1) : static_cast<T>(0);
		}
		return static_cast<T>((static_cast<T>(Value) - MinValue) / Divisor);
	}
	static double GetMappedRangeValueClamped(const FVector2D& InputRange, const FVector2D& OutputRange, double Value);
	static double GetMappedRangeValueUnclamped(const FVector2D& InputRange, const FVector2D& OutputRange, double Value);

	static FVector ClosestPointOnSegment(const FVector& Point, const FVector& StartPoint, const FVector& EndPoint);

private:
	template<typename I, typename F>
	static I ToInt(F V)
	{
		// 範囲外の変換は未定義動作なので、試験では必ず止める
		checkf(V >= -std::ldexp(static_cast<F>(1), sizeof(I) * 8 - 1) && V < std::ldexp(static_cast<F>(1), sizeof(I) * 8 - 1), TEXT("整数に収まらない値 %f"), static_cast<double>(V));
		return static_cast<I>(V);
	}
	template<typename F>
	static F Unwind(F A, F Half)
	{
		checkf(std::isfinite(A) && Abs(A) < Half * 100000, TEXT("UnwindDegrees/Radians に異常な値 %f"), static_cast<double>(A));
		while (A > Half)
		{
			A -= Half * 2;
		}
		while (A < -Half)
		{
			A += Half * 2;
		}
		return A;
	}
	template<typename F>
	static F SmoothStepT(F A, F B, F X)
	{
		if (X < A)
		{
			return 0;
		}
		if (X >= B)
		{
			return 1;
		}
		const F Fraction = (X - A) / (B - A);
		return Fraction * Fraction * (static_cast<F>(3) - static_cast<F>(2) * Fraction);
	}
};
#undef TW_SHIM_REAL1
#undef TW_SHIM_REAL2

namespace UE::Math
{
	template<typename T>
	struct TVector2
	{
		using FReal = T;
		T X;
		T Y;

		static const TVector2 ZeroVector;
		static const TVector2 UnitVector;

		constexpr TVector2(TWShim::EConstTag, T InX, T InY) : X(InX), Y(InY) {}
		TVector2() : X(TWShim::Garbage<T>()), Y(TWShim::Garbage<T>()) {}
		TVector2(T InX, T InY) : X(InX), Y(InY) {}
		explicit TVector2(T InF) : X(InF), Y(InF) {}
		explicit TVector2(EForceInit) : X(0), Y(0) {}
		explicit TVector2(const TVector<T>& V) : X(V.X), Y(V.Y) {}

		TVector2 operator+(const TVector2& V) const { return TVector2(X + V.X, Y + V.Y); }
		TVector2 operator-(const TVector2& V) const { return TVector2(X - V.X, Y - V.Y); }
		TVector2 operator*(const TVector2& V) const { return TVector2(X * V.X, Y * V.Y); }
		TVector2 operator/(const TVector2& V) const { return TVector2(X / V.X, Y / V.Y); }
		template<typename F> requires std::is_arithmetic_v<F>
		TVector2 operator*(F Scale) const { return TVector2(static_cast<T>(X * Scale), static_cast<T>(Y * Scale)); }
		template<typename F> requires std::is_arithmetic_v<F>
		TVector2 operator/(F Scale) const { return TVector2(static_cast<T>(X / Scale), static_cast<T>(Y / Scale)); }
		template<typename F> requires std::is_arithmetic_v<F>
		friend TVector2 operator*(F Scale, const TVector2& V) { return V * Scale; }
		TVector2 operator-() const { return TVector2(-X, -Y); }
		TVector2& operator+=(const TVector2& V) { return *this = *this + V; }
		TVector2& operator-=(const TVector2& V) { return *this = *this - V; }
		template<typename F> requires std::is_arithmetic_v<F>
		TVector2& operator*=(F Scale) { return *this = *this * Scale; }
		template<typename F> requires std::is_arithmetic_v<F>
		TVector2& operator/=(F Scale) { return *this = *this / Scale; }
		T operator|(const TVector2& V) const { return X * V.X + Y * V.Y; }
		T operator^(const TVector2& V) const { return X * V.Y - Y * V.X; }
		friend bool operator==(const TVector2& A, const TVector2& B) { return A.X == B.X && A.Y == B.Y; }
		T& operator[](int32 I) { check(I >= 0 && I < 2); return I == 0 ? X : Y; }
		T operator[](int32 I) const { check(I >= 0 && I < 2); return I == 0 ? X : Y; }

		static T DotProduct(const TVector2& A, const TVector2& B) { return A | B; }
		static T CrossProduct(const TVector2& A, const TVector2& B) { return A ^ B; }
		static T DistSquared(const TVector2& A, const TVector2& B) { return (A - B).SizeSquared(); }
		static T Distance(const TVector2& A, const TVector2& B) { return (A - B).Size(); }
		static TVector2 Max(const TVector2& A, const TVector2& B) { return TVector2(FMath::Max(A.X, B.X), FMath::Max(A.Y, B.Y)); }
		static TVector2 Min(const TVector2& A, const TVector2& B) { return TVector2(FMath::Min(A.X, B.X), FMath::Min(A.Y, B.Y)); }

		void Set(T InX, T InY) { X = InX; Y = InY; }
		T Size() const { return FMath::Sqrt(SizeSquared()); }
		T Length() const { return Size(); }
		T SizeSquared() const { return X * X + Y * Y; }
		T SquaredLength() const { return SizeSquared(); }
		T GetMax() const { return FMath::Max(X, Y); }
		T GetMin() const { return FMath::Min(X, Y); }
		T GetAbsMax() const { return FMath::Max(FMath::Abs(X), FMath::Abs(Y)); }
		TVector2 GetAbs() const { return TVector2(FMath::Abs(X), FMath::Abs(Y)); }
		bool Equals(const TVector2& V, T Tolerance = UE_KINDA_SMALL_NUMBER) const { return FMath::Abs(X - V.X) <= Tolerance && FMath::Abs(Y - V.Y) <= Tolerance; }
		bool IsNearlyZero(T Tolerance = UE_KINDA_SMALL_NUMBER) const { return FMath::Abs(X) <= Tolerance && FMath::Abs(Y) <= Tolerance; }
		bool IsZero() const { return X == 0 && Y == 0; }
		bool ContainsNaN() const { return !FMath::IsFinite(X) || !FMath::IsFinite(Y); }
		TVector2 GetSafeNormal(T Tolerance = UE_SMALL_NUMBER) const
		{
			const T S = SizeSquared();
			return S > Tolerance ? *this * FMath::InvSqrt(S) : TVector2(0, 0);
		}
		bool Normalize(T Tolerance = UE_SMALL_NUMBER)
		{
			const T S = SizeSquared();
			if (S > Tolerance)
			{
				*this *= FMath::InvSqrt(S);
				return true;
			}
			X = 0;
			Y = 0;
			return false;
		}
		TVector2 GetRotated(T AngleDeg) const
		{
			const T R = FMath::DegreesToRadians(AngleDeg);
			return TVector2(FMath::Cos(R) * X - FMath::Sin(R) * Y, FMath::Sin(R) * X + FMath::Cos(R) * Y);
		}
		FString ToString() const { return FString::Printf(TEXT("X=%3.3f Y=%3.3f"), X, Y); }
	};
	template<typename T> constinit const TVector2<T> TVector2<T>::ZeroVector(TWShim::Const, 0, 0);
	template<typename T> constinit const TVector2<T> TVector2<T>::UnitVector(TWShim::Const, 1, 1);

	template<typename T>
	struct TVector
	{
		using FReal = T;
		T X;
		T Y;
		T Z;

		static const TVector ZeroVector;
		static const TVector OneVector;
		static const TVector UpVector;
		static const TVector DownVector;
		static const TVector ForwardVector;
		static const TVector BackwardVector;
		static const TVector RightVector;
		static const TVector LeftVector;
		static const TVector XAxisVector;
		static const TVector YAxisVector;
		static const TVector ZAxisVector;
		static TVector Zero() { return ZeroVector; }
		static TVector One() { return OneVector; }
		static TVector UnitX() { return XAxisVector; }
		static TVector UnitY() { return YAxisVector; }
		static TVector UnitZ() { return ZAxisVector; }

		constexpr TVector(TWShim::EConstTag, T InX, T InY, T InZ) : X(InX), Y(InY), Z(InZ) {}
		TVector() : X(TWShim::Garbage<T>()), Y(TWShim::Garbage<T>()), Z(TWShim::Garbage<T>()) {}
		explicit TVector(T InF) : X(InF), Y(InF), Z(InF) {}
		TVector(T InX, T InY, T InZ) : X(InX), Y(InY), Z(InZ) {}
		explicit TVector(const TVector2<T>& V, T InZ) : X(V.X), Y(V.Y), Z(InZ) {}
		explicit TVector(EForceInit) : X(0), Y(0), Z(0) {}
		/** float と double の変換は明示させる */
		template<typename F> requires(!std::is_same_v<F, T>)
		explicit TVector(const TVector<F>& V) : X(static_cast<T>(V.X)), Y(static_cast<T>(V.Y)), Z(static_cast<T>(V.Z)) {}

		// --- 演算子
		TVector operator+(const TVector& V) const { return TVector(X + V.X, Y + V.Y, Z + V.Z); }
		TVector operator-(const TVector& V) const { return TVector(X - V.X, Y - V.Y, Z - V.Z); }
		TVector operator*(const TVector& V) const { return TVector(X * V.X, Y * V.Y, Z * V.Z); }
		TVector operator/(const TVector& V) const { return TVector(X / V.X, Y / V.Y, Z / V.Z); }
		template<typename F> requires std::is_arithmetic_v<F>
		TVector operator*(F Scale) const { return TVector(static_cast<T>(X * Scale), static_cast<T>(Y * Scale), static_cast<T>(Z * Scale)); }
		template<typename F> requires std::is_arithmetic_v<F>
		TVector operator/(F Scale) const { return *this * (static_cast<T>(1) / static_cast<T>(Scale)); }
		template<typename F> requires std::is_arithmetic_v<F>
		friend TVector operator*(F Scale, const TVector& V) { return V * Scale; }
		TVector operator-() const { return TVector(-X, -Y, -Z); }
		TVector operator+=(const TVector& V) { X += V.X; Y += V.Y; Z += V.Z; return *this; }
		TVector operator-=(const TVector& V) { X -= V.X; Y -= V.Y; Z -= V.Z; return *this; }
		TVector operator*=(const TVector& V) { X *= V.X; Y *= V.Y; Z *= V.Z; return *this; }
		TVector operator/=(const TVector& V) { X /= V.X; Y /= V.Y; Z /= V.Z; return *this; }
		template<typename F> requires std::is_arithmetic_v<F>
		TVector operator*=(F Scale) { return *this = *this * Scale; }
		template<typename F> requires std::is_arithmetic_v<F>
		TVector operator/=(F Scale) { return *this = *this / Scale; }
		/** 外積 */
		TVector operator^(const TVector& V) const { return TVector(Y * V.Z - Z * V.Y, Z * V.X - X * V.Z, X * V.Y - Y * V.X); }
		/** 内積 */
		T operator|(const TVector& V) const { return X * V.X + Y * V.Y + Z * V.Z; }
		friend bool operator==(const TVector& A, const TVector& B) { return A.X == B.X && A.Y == B.Y && A.Z == B.Z; }
		T& operator[](int32 I) { check(I >= 0 && I < 3); return I == 0 ? X : (I == 1 ? Y : Z); }
		T operator[](int32 I) const { check(I >= 0 && I < 3); return I == 0 ? X : (I == 1 ? Y : Z); }
		T& Component(int32 I) { return (*this)[I]; }
		T Component(int32 I) const { return (*this)[I]; }

		// --- 2 本のあいだの量
		static TVector CrossProduct(const TVector& A, const TVector& B) { return A ^ B; }
		static T DotProduct(const TVector& A, const TVector& B) { return A | B; }
		TVector Cross(const TVector& V) const { return *this ^ V; }
		T Dot(const TVector& V) const { return *this | V; }
		static T Dist(const TVector& A, const TVector& B) { return (B - A).Size(); }
		static T Distance(const TVector& A, const TVector& B) { return Dist(A, B); }
		static T DistXY(const TVector& A, const TVector& B) { return (B - A).Size2D(); }
		static T Dist2D(const TVector& A, const TVector& B) { return DistXY(A, B); }
		static T DistSquared(const TVector& A, const TVector& B) { return (B - A).SizeSquared(); }
		static T DistSquaredXY(const TVector& A, const TVector& B) { return (B - A).SizeSquared2D(); }
		static T DistSquared2D(const TVector& A, const TVector& B) { return DistSquaredXY(A, B); }
		static T PointPlaneDist(const TVector& Point, const TVector& PlaneBase, const TVector& PlaneNormal) { return (Point - PlaneBase) | PlaneNormal; }
		static TVector PointPlaneProject(const TVector& Point, const TVector& PlaneBase, const TVector& PlaneNorm) { return Point - PointPlaneDist(Point, PlaneBase, PlaneNorm) * PlaneNorm; }
		static TVector VectorPlaneProject(const TVector& V, const TVector& PlaneNormal) { return V - V.ProjectOnToNormal(PlaneNormal); }
		static bool Parallel(const TVector& N1, const TVector& N2, T ParallelCosineThreshold = 0.999845f) { return FMath::Abs(N1 | N2) >= ParallelCosineThreshold; }
		static bool Coincident(const TVector& N1, const TVector& N2, T ParallelCosineThreshold = 0.999845f) { return (N1 | N2) >= ParallelCosineThreshold; }
		static bool Orthogonal(const TVector& N1, const TVector& N2, T OrthogonalCosineThreshold = 0.017455f) { return FMath::Abs(N1 | N2) <= OrthogonalCosineThreshold; }
		static TVector Max(const TVector& A, const TVector& B) { return A.ComponentMax(B); }
		static TVector Min(const TVector& A, const TVector& B) { return A.ComponentMin(B); }
		static TVector RadiansToDegrees(const TVector& V) { return V * (180.0 / UE_DOUBLE_PI); }
		static TVector DegreesToRadians(const TVector& V) { return V * (UE_DOUBLE_PI / 180.0); }
		/** 2 つの向きのあいだを球面上で補間 */
		static TVector SlerpNormals(TVector& NormalA, TVector& NormalB, T Alpha)
		{
			const TQuat<T> Rotation = TQuat<T>::FindBetweenNormals(NormalA, NormalB);
			TVector Axis;
			T Angle;
			Rotation.ToAxisAndAngle(Axis, Angle);
			return NormalA.RotateAngleAxisRad(Angle * Alpha, Axis);
		}

		// --- 大きさ
		void Set(T InX, T InY, T InZ) { X = InX; Y = InY; Z = InZ; }
		T Size() const { return FMath::Sqrt(SizeSquared()); }
		T Length() const { return Size(); }
		T SizeSquared() const { return X * X + Y * Y + Z * Z; }
		T SquaredLength() const { return SizeSquared(); }
		T Size2D() const { return FMath::Sqrt(SizeSquared2D()); }
		T SizeSquared2D() const { return X * X + Y * Y; }
		T GetMax() const { return FMath::Max3(X, Y, Z); }
		T GetMin() const { return FMath::Min3(X, Y, Z); }
		T GetAbsMax() const { return GetAbs().GetMax(); }
		T GetAbsMin() const { return GetAbs().GetMin(); }
		TVector GetAbs() const { return TVector(FMath::Abs(X), FMath::Abs(Y), FMath::Abs(Z)); }
		TVector GetSignVector() const { return TVector(X >= 0 ? 1 : -1, Y >= 0 ? 1 : -1, Z >= 0 ? 1 : -1); }
		TVector ComponentMin(const TVector& V) const { return TVector(FMath::Min(X, V.X), FMath::Min(Y, V.Y), FMath::Min(Z, V.Z)); }
		TVector ComponentMax(const TVector& V) const { return TVector(FMath::Max(X, V.X), FMath::Max(Y, V.Y), FMath::Max(Z, V.Z)); }

		// --- 判定
		bool Equals(const TVector& V, T Tolerance = UE_KINDA_SMALL_NUMBER) const { return FMath::Abs(X - V.X) <= Tolerance && FMath::Abs(Y - V.Y) <= Tolerance && FMath::Abs(Z - V.Z) <= Tolerance; }
		bool IsNearlyZero(T Tolerance = UE_KINDA_SMALL_NUMBER) const { return FMath::Abs(X) <= Tolerance && FMath::Abs(Y) <= Tolerance && FMath::Abs(Z) <= Tolerance; }
		bool IsZero() const { return X == 0 && Y == 0 && Z == 0; }
		bool IsUnit(T LengthSquaredTolerance = UE_KINDA_SMALL_NUMBER) const { return FMath::Abs(1 - SizeSquared()) < LengthSquaredTolerance; }
		bool IsNormalized() const { return FMath::Abs(1 - SizeSquared()) < UE_THRESH_VECTOR_NORMALIZED; }
		bool ContainsNaN() const { return !FMath::IsFinite(X) || !FMath::IsFinite(Y) || !FMath::IsFinite(Z); }

		// --- 正規化。Tolerance は「長さの 2 乗」に対するもの
		bool Normalize(T Tolerance = UE_SMALL_NUMBER)
		{
			const T S = SizeSquared();
			if (S > Tolerance)
			{
				*this *= FMath::InvSqrt(S);
				return true;
			}
			return false;
		}
		TVector GetUnsafeNormal() const { return *this * FMath::InvSqrt(SizeSquared()); }
		TVector GetUnsafeNormal2D() const { return TVector(X, Y, 0) * FMath::InvSqrt(SizeSquared2D()); }
		TVector GetSafeNormal(T Tolerance = UE_SMALL_NUMBER, const TVector& ResultIfZero = ZeroVector) const
		{
			const T S = SizeSquared();
			return S == 1 ? *this : (S < Tolerance ? ResultIfZero : *this * FMath::InvSqrt(S));
		}
		TVector GetSafeNormal2D(T Tolerance = UE_SMALL_NUMBER, const TVector& ResultIfZero = ZeroVector) const
		{
			const T S = SizeSquared2D();
			return S == 1 && Z == 0 ? *this : (S < Tolerance ? ResultIfZero : TVector(X, Y, 0) * FMath::InvSqrt(S));
		}
		void ToDirectionAndLength(TVector& OutDir, T& OutLength) const
		{
			OutLength = Size();
			OutDir = OutLength > UE_SMALL_NUMBER ? *this * (1 / OutLength) : ZeroVector;
		}
		TVector GetClampedToSize(T Min, T Max) const
		{
			T L = Size();
			const TVector Dir = L > UE_SMALL_NUMBER ? *this / L : ZeroVector;
			L = FMath::Clamp(L, Min, Max);
			return L * Dir;
		}
		TVector GetClampedToMaxSize(T MaxSize) const
		{
			if (MaxSize < UE_KINDA_SMALL_NUMBER)
			{
				return ZeroVector;
			}
			const T S = SizeSquared();
			return S > FMath::Square(MaxSize) ? *this * (MaxSize * FMath::InvSqrt(S)) : *this;
		}
		TVector GetClampedToMaxSize2D(T MaxSize) const
		{
			if (MaxSize < UE_KINDA_SMALL_NUMBER)
			{
				return TVector(0, 0, Z);
			}
			const T S = SizeSquared2D();
			const T Scale = S > FMath::Square(MaxSize) ? MaxSize * FMath::InvSqrt(S) : 1;
			return TVector(X * Scale, Y * Scale, Z);
		}

		// --- 投影・回転
		TVector ProjectOnTo(const TVector& A) const { return A * ((*this | A) / (A | A)); }
		TVector ProjectOnToNormal(const TVector& Normal) const { return Normal * (*this | Normal); }
		TVector MirrorByVector(const TVector& MirrorNormal) const { return *this - MirrorNormal * (static_cast<T>(2) * (*this | MirrorNormal)); }
		TVector RotateAngleAxis(T AngleDeg, const TVector& Axis) const { return RotateAngleAxisRad(FMath::DegreesToRadians(AngleDeg), Axis); }
		TVector RotateAngleAxisRad(T AngleRad, const TVector& Axis) const
		{
			const T S = FMath::Sin(AngleRad);
			const T C = FMath::Cos(AngleRad);
			return *this * C + (Axis ^ *this) * S + Axis * ((Axis | *this) * (1 - C));
		}
		T CosineAngle2D(TVector B) const { return TVector(X, Y, 0).GetSafeNormal() | TVector(B.X, B.Y, 0).GetSafeNormal(); }
		T HeadingAngle() const
		{
			const T Angle = FMath::Acos(GetSafeNormal2D().X);
			return Y < 0 ? -Angle : Angle;
		}
		TRotator<T> ToOrientationRotator() const
		{
			return TRotator<T>(FMath::RadiansToDegrees(FMath::Atan2(Z, Size2D())), FMath::RadiansToDegrees(FMath::Atan2(Y, X)), 0);
		}
		TRotator<T> Rotation() const { return ToOrientationRotator(); }
		TQuat<T> ToOrientationQuat() const { return ToOrientationRotator().Quaternion(); }
		void FindBestAxisVectors(TVector& Axis1, TVector& Axis2) const
		{
			const TVector N = GetAbs();
			Axis1 = N.Z > N.X && N.Z > N.Y ? XAxisVector : ZAxisVector;
			Axis1 = (Axis1 - *this * (Axis1 | *this)).GetSafeNormal();
			Axis2 = Axis1 ^ *this;
		}
		FString ToString() const { return FString::Printf(TEXT("X=%3.3f Y=%3.3f Z=%3.3f"), X, Y, Z); }
		friend uint32 GetTypeHash(const TVector& V) { return HashCombine(HashCombine(::GetTypeHash(V.X), ::GetTypeHash(V.Y)), ::GetTypeHash(V.Z)); }
	};
	template<typename T> constinit const TVector<T> TVector<T>::ZeroVector(TWShim::Const, 0, 0, 0);
	template<typename T> constinit const TVector<T> TVector<T>::OneVector(TWShim::Const, 1, 1, 1);
	template<typename T> constinit const TVector<T> TVector<T>::UpVector(TWShim::Const, 0, 0, 1);
	template<typename T> constinit const TVector<T> TVector<T>::DownVector(TWShim::Const, 0, 0, -1);
	template<typename T> constinit const TVector<T> TVector<T>::ForwardVector(TWShim::Const, 1, 0, 0);
	template<typename T> constinit const TVector<T> TVector<T>::BackwardVector(TWShim::Const, -1, 0, 0);
	template<typename T> constinit const TVector<T> TVector<T>::RightVector(TWShim::Const, 0, 1, 0);
	template<typename T> constinit const TVector<T> TVector<T>::LeftVector(TWShim::Const, 0, -1, 0);
	template<typename T> constinit const TVector<T> TVector<T>::XAxisVector(TWShim::Const, 1, 0, 0);
	template<typename T> constinit const TVector<T> TVector<T>::YAxisVector(TWShim::Const, 0, 1, 0);
	template<typename T> constinit const TVector<T> TVector<T>::ZAxisVector(TWShim::Const, 0, 0, 1);

	/** 度。Pitch=上向きが正, Yaw=右回りが正, Roll=前を見て時計回りが正 */
	template<typename T>
	struct TRotator
	{
		using FReal = T;
		T Pitch;
		T Yaw;
		T Roll;

		static const TRotator ZeroRotator;

		constexpr TRotator(TWShim::EConstTag, T P, T Y, T R) : Pitch(P), Yaw(Y), Roll(R) {}
		TRotator() : Pitch(TWShim::Garbage<T>()), Yaw(TWShim::Garbage<T>()), Roll(TWShim::Garbage<T>()) {}
		explicit TRotator(T InF) : Pitch(InF), Yaw(InF), Roll(InF) {}
		TRotator(T InPitch, T InYaw, T InRoll) : Pitch(InPitch), Yaw(InYaw), Roll(InRoll) {}
		explicit TRotator(EForceInit) : Pitch(0), Yaw(0), Roll(0) {}
		explicit TRotator(const TQuat<T>& Quat) { *this = Quat.Rotator(); }

		TRotator operator+(const TRotator& R) const { return TRotator(Pitch + R.Pitch, Yaw + R.Yaw, Roll + R.Roll); }
		TRotator operator-(const TRotator& R) const { return TRotator(Pitch - R.Pitch, Yaw - R.Yaw, Roll - R.Roll); }
		template<typename F> requires std::is_arithmetic_v<F>
		TRotator operator*(F Scale) const { return TRotator(static_cast<T>(Pitch * Scale), static_cast<T>(Yaw * Scale), static_cast<T>(Roll * Scale)); }
		template<typename F> requires std::is_arithmetic_v<F>
		friend TRotator operator*(F Scale, const TRotator& R) { return R * Scale; }
		TRotator operator+=(const TRotator& R) { return *this = *this + R; }
		TRotator operator-=(const TRotator& R) { return *this = *this - R; }
		friend bool operator==(const TRotator& A, const TRotator& B) { return A.Pitch == B.Pitch && A.Yaw == B.Yaw && A.Roll == B.Roll; }

		/** [0, 360) */
		static T ClampAxis(T Angle)
		{
			Angle = FMath::Fmod(Angle, static_cast<T>(360));
			return Angle < 0 ? Angle + 360 : Angle;
		}
		/** (-180, 180] */
		static T NormalizeAxis(T Angle)
		{
			Angle = ClampAxis(Angle);
			return Angle > 180 ? Angle - 360 : Angle;
		}
		static TRotator MakeFromEuler(const TVector<T>& Euler) { return TRotator(Euler.Y, Euler.Z, Euler.X); }

		bool IsNearlyZero(T Tolerance = UE_KINDA_SMALL_NUMBER) const { return Equals(ZeroRotator, Tolerance); }
		bool IsZero() const { return ClampAxis(Pitch) == 0 && ClampAxis(Yaw) == 0 && ClampAxis(Roll) == 0; }
		bool Equals(const TRotator& R, T Tolerance = UE_KINDA_SMALL_NUMBER) const
		{
			return FMath::Abs(NormalizeAxis(Pitch - R.Pitch)) <= Tolerance && FMath::Abs(NormalizeAxis(Yaw - R.Yaw)) <= Tolerance && FMath::Abs(NormalizeAxis(Roll - R.Roll)) <= Tolerance;
		}
		TRotator Add(T DeltaPitch, T DeltaYaw, T DeltaRoll) { Pitch += DeltaPitch; Yaw += DeltaYaw; Roll += DeltaRoll; return *this; }
		TRotator Clamp() const { return TRotator(ClampAxis(Pitch), ClampAxis(Yaw), ClampAxis(Roll)); }
		TRotator GetNormalized() const { return TRotator(NormalizeAxis(Pitch), NormalizeAxis(Yaw), NormalizeAxis(Roll)); }
		void Normalize() { *this = GetNormalized(); }
		TRotator GetInverse() const { return Quaternion().Inverse().Rotator(); }
		bool ContainsNaN() const { return !FMath::IsFinite(Pitch) || !FMath::IsFinite(Yaw) || !FMath::IsFinite(Roll); }
		TVector<T> Euler() const { return TVector<T>(Roll, Pitch, Yaw); }
		TVector<T> Vector() const
		{
			const T P = FMath::DegreesToRadians(Pitch);
			const T Y = FMath::DegreesToRadians(Yaw);
			return TVector<T>(FMath::Cos(P) * FMath::Cos(Y), FMath::Cos(P) * FMath::Sin(Y), FMath::Sin(P));
		}
		/** ロール → ピッチ → ヨーの順に回す */
		TQuat<T> Quaternion() const
		{
			const T P = FMath::DegreesToRadians(Pitch) / 2;
			const T Y = FMath::DegreesToRadians(Yaw) / 2;
			const T R = FMath::DegreesToRadians(Roll) / 2;
			const T SP = FMath::Sin(P), CP = FMath::Cos(P);
			const T SY = FMath::Sin(Y), CY = FMath::Cos(Y);
			const T SR = FMath::Sin(R), CR = FMath::Cos(R);
			return TQuat<T>(CR * SP * SY - SR * CP * CY, -CR * SP * CY - SR * CP * SY, CR * CP * SY - SR * SP * CY, CR * CP * CY + SR * SP * SY);
		}
		TVector<T> RotateVector(const TVector<T>& V) const { return Quaternion().RotateVector(V); }
		TVector<T> UnrotateVector(const TVector<T>& V) const { return Quaternion().UnrotateVector(V); }
		FString ToString() const { return FString::Printf(TEXT("P=%f Y=%f R=%f"), Pitch, Yaw, Roll); }
	};
	template<typename T> constinit const TRotator<T> TRotator<T>::ZeroRotator(TWShim::Const, 0, 0, 0);

	/** A * B は「B で回してから A で回す」 */
	template<typename T>
	struct TQuat
	{
		using FReal = T;
		T X;
		T Y;
		T Z;
		T W;

		static const TQuat Identity;

		constexpr TQuat(TWShim::EConstTag, T InX, T InY, T InZ, T InW) : X(InX), Y(InY), Z(InZ), W(InW) {}
		TQuat() : X(TWShim::Garbage<T>()), Y(TWShim::Garbage<T>()), Z(TWShim::Garbage<T>()), W(TWShim::Garbage<T>()) {}
		TQuat(T InX, T InY, T InZ, T InW) : X(InX), Y(InY), Z(InZ), W(InW) {}
		explicit TQuat(EForceInit InInit) : X(0), Y(0), Z(0), W(InInit == ForceInitToZero ? 0 : 1) {}
		explicit TQuat(const TRotator<T>& R) { *this = R.Quaternion(); }
		explicit TQuat(const TMatrix<T>& M) { *this = M.ToQuat(); }
		/** Axis は正規化済み。角度はラジアン */
		TQuat(TVector<T> Axis, T AngleRad)
		{
			const T S = FMath::Sin(AngleRad / 2);
			X = S * Axis.X;
			Y = S * Axis.Y;
			Z = S * Axis.Z;
			W = FMath::Cos(AngleRad / 2);
		}

		TQuat operator+(const TQuat& Q) const { return TQuat(X + Q.X, Y + Q.Y, Z + Q.Z, W + Q.W); }
		TQuat operator-(const TQuat& Q) const { return TQuat(X - Q.X, Y - Q.Y, Z - Q.Z, W - Q.W); }
		TQuat operator-() const { return TQuat(-X, -Y, -Z, -W); }
		TQuat operator*(const TQuat& Q) const
		{
			return TQuat(
				W * Q.X + X * Q.W + Y * Q.Z - Z * Q.Y,
				W * Q.Y - X * Q.Z + Y * Q.W + Z * Q.X,
				W * Q.Z + X * Q.Y - Y * Q.X + Z * Q.W,
				W * Q.W - X * Q.X - Y * Q.Y - Z * Q.Z);
		}
		TQuat operator*=(const TQuat& Q) { return *this = *this * Q; }
		TVector<T> operator*(const TVector<T>& V) const { return RotateVector(V); }
		template<typename F> requires std::is_arithmetic_v<F>
		TQuat operator*(F Scale) const { return TQuat(static_cast<T>(X * Scale), static_cast<T>(Y * Scale), static_cast<T>(Z * Scale), static_cast<T>(W * Scale)); }
		template<typename F> requires std::is_arithmetic_v<F>
		TQuat operator/(F Scale) const { return *this * (static_cast<T>(1) / static_cast<T>(Scale)); }
		T operator|(const TQuat& Q) const { return X * Q.X + Y * Q.Y + Z * Q.Z + W * Q.W; }
		friend bool operator==(const TQuat& A, const TQuat& B) { return A.X == B.X && A.Y == B.Y && A.Z == B.Z && A.W == B.W; }

		bool Equals(const TQuat& Q, T Tolerance = UE_KINDA_SMALL_NUMBER) const { return Near(*this - Q, Tolerance) || Near(*this + Q, Tolerance); }
		bool IsIdentity(T Tolerance = UE_SMALL_NUMBER) const { return Equals(Identity, Tolerance); }
		T Size() const { return FMath::Sqrt(SizeSquared()); }
		T SizeSquared() const { return *this | *this; }
		bool IsNormalized() const { return FMath::Abs(1 - SizeSquared()) < UE_THRESH_QUAT_NORMALIZED; }
		void Normalize(T Tolerance = UE_SMALL_NUMBER)
		{
			const T S = SizeSquared();
			*this = S >= Tolerance ? *this * FMath::InvSqrt(S) : Identity;
		}
		TQuat GetNormalized(T Tolerance = UE_SMALL_NUMBER) const { TQuat R(*this); R.Normalize(Tolerance); return R; }
		bool ContainsNaN() const { return !FMath::IsFinite(X) || !FMath::IsFinite(Y) || !FMath::IsFinite(Z) || !FMath::IsFinite(W); }
		TQuat Inverse() const { checkSlow(IsNormalized()); return TQuat(-X, -Y, -Z, W); }
		void EnforceShortestArcWith(const TQuat& Other)
		{
			if ((*this | Other) < 0)
			{
				*this = -*this;
			}
		}

		TVector<T> RotateVector(const TVector<T>& V) const
		{
			const TVector<T> Q(X, Y, Z);
			const TVector<T> D = (Q ^ V) * static_cast<T>(2);
			return V + D * W + (Q ^ D);
		}
		TVector<T> UnrotateVector(const TVector<T>& V) const { return TQuat(-X, -Y, -Z, W).RotateVector(V); }
		TVector<T> GetAxisX() const { return RotateVector(TVector<T>(1, 0, 0)); }
		TVector<T> GetAxisY() const { return RotateVector(TVector<T>(0, 1, 0)); }
		TVector<T> GetAxisZ() const { return RotateVector(TVector<T>(0, 0, 1)); }
		TVector<T> GetForwardVector() const { return GetAxisX(); }
		TVector<T> GetRightVector() const { return GetAxisY(); }
		TVector<T> GetUpVector() const { return GetAxisZ(); }
		TVector<T> Vector() const { return GetAxisX(); }

		/** 0..2π */
		T GetAngle() const { return static_cast<T>(2) * FMath::Acos(W); }
		TVector<T> GetRotationAxis() const
		{
			const T S = FMath::Sqrt(FMath::Max(static_cast<T>(1) - W * W, static_cast<T>(0)));
			return S >= static_cast<T>(0.0001) ? TVector<T>(X / S, Y / S, Z / S) : TVector<T>(1, 0, 0);
		}
		void ToAxisAndAngle(TVector<T>& Axis, T& Angle) const { Angle = GetAngle(); Axis = GetRotationAxis(); }
		/** 軸 × 角度(ラジアン)。W < 0 のときは遠回りの表現になるので、差分には EnforceShortestArcWith を先に使う */
		TVector<T> ToRotationVector() const
		{
			checkSlow(IsNormalized());
			const TVector<T> V(X, Y, Z);
			const T L = V.Size();
			return L < static_cast<T>(1.e-8) ? V * static_cast<T>(2) : V * (static_cast<T>(2) * FMath::Atan2(L, W) / L);
		}
		static TQuat MakeFromRotationVector(const TVector<T>& RotationVector)
		{
			const T A = RotationVector.Size();
			return A < static_cast<T>(1.e-8) ? Identity : TQuat(RotationVector / A, A);
		}
		T AngularDistance(const TQuat& Q) const
		{
			const T D = *this | Q;
			return FMath::Acos(static_cast<T>(2) * D * D - static_cast<T>(1));
		}
		/** Swing * Twist == *this。Twist は TwistAxis まわりだけの回転 */
		void ToSwingTwist(const TVector<T>& InTwistAxis, TQuat& OutSwing, TQuat& OutTwist) const
		{
			const TVector<T> P = InTwistAxis * (InTwistAxis | TVector<T>(X, Y, Z));
			OutTwist = TQuat(P.X, P.Y, P.Z, W);
			OutTwist = OutTwist.SizeSquared() == 0 ? Identity : OutTwist.GetNormalized();
			OutSwing = *this * OutTwist.Inverse();
		}
		T GetTwistAngle(const TVector<T>& TwistAxis) const { return FMath::UnwindRadians(static_cast<T>(2) * FMath::Atan2(TwistAxis | TVector<T>(X, Y, Z), W)); }

		static TQuat MakeFromEuler(const TVector<T>& Euler) { return TRotator<T>::MakeFromEuler(Euler).Quaternion(); }
		TVector<T> Euler() const { return Rotator().Euler(); }
		TRotator<T> Rotator() const
		{
			const T Sine = Z * X - W * Y;                    // sin(pitch) / 2
			const T Yaw = FMath::RadiansToDegrees(FMath::Atan2(static_cast<T>(2) * (W * Z + X * Y), static_cast<T>(1) - static_cast<T>(2) * (Y * Y + Z * Z)));
			const T Limit = static_cast<T>(0.4999995);
			if (Sine < -Limit)
			{
				return TRotator<T>(-90, Yaw, TRotator<T>::NormalizeAxis(-Yaw - static_cast<T>(2) * FMath::RadiansToDegrees(FMath::Atan2(X, W))));
			}
			if (Sine > Limit)
			{
				return TRotator<T>(90, Yaw, TRotator<T>::NormalizeAxis(Yaw - static_cast<T>(2) * FMath::RadiansToDegrees(FMath::Atan2(X, W))));
			}
			return TRotator<T>(FMath::RadiansToDegrees(FMath::Asin(static_cast<T>(2) * Sine)), Yaw,
				FMath::RadiansToDegrees(FMath::Atan2(static_cast<T>(-2) * (W * X + Y * Z), static_cast<T>(1) - static_cast<T>(2) * (X * X + Y * Y))));
		}

		/** V1 を V2 へ向ける最短の回転 */
		static TQuat FindBetweenNormals(const TVector<T>& A, const TVector<T>& B) { return FindBetweenHelper(A, B, 1); }
		static TQuat FindBetweenVectors(const TVector<T>& A, const TVector<T>& B) { return FindBetweenHelper(A, B, FMath::Sqrt(A.SizeSquared() * B.SizeSquared())); }
		static TQuat FindBetween(const TVector<T>& A, const TVector<T>& B) { return FindBetweenVectors(A, B); }
		static TQuat FastLerp(const TQuat& A, const TQuat& B, T Alpha) { return (B * Alpha) + (A * ((A | B) >= 0 ? 1 - Alpha : Alpha - 1)); }
		static TQuat Slerp_NotNormalized(const TQuat& A, const TQuat& B, T Slerp)
		{
			const T Raw = A | B;
			const T Cosom = Raw >= 0 ? Raw : -Raw;
			T Scale0 = 1 - Slerp;
			T Scale1 = Slerp;
			if (Cosom < static_cast<T>(0.9999))
			{
				const T Omega = FMath::Acos(Cosom);
				const T InvSin = 1 / FMath::Sin(Omega);
				Scale0 = FMath::Sin(Scale0 * Omega) * InvSin;
				Scale1 = FMath::Sin(Scale1 * Omega) * InvSin;
			}
			return A * Scale0 + B * (Raw >= 0 ? Scale1 : -Scale1);
		}
		static TQuat Slerp(const TQuat& A, const TQuat& B, T Slerp) { return Slerp_NotNormalized(A, B, Slerp).GetNormalized(); }
		FString ToString() const { return FString::Printf(TEXT("X=%.9f Y=%.9f Z=%.9f W=%.9f"), X, Y, Z, W); }

	private:
		static bool Near(const TQuat& Q, T Tol) { return FMath::Abs(Q.X) <= Tol && FMath::Abs(Q.Y) <= Tol && FMath::Abs(Q.Z) <= Tol && FMath::Abs(Q.W) <= Tol; }
		static TQuat FindBetweenHelper(const TVector<T>& A, const TVector<T>& B, T NormAB)
		{
			const T RealPart = NormAB + (A | B);
			if (RealPart >= static_cast<T>(1.e-6) * NormAB)
			{
				const TVector<T> C = A ^ B;
				return TQuat(C.X, C.Y, C.Z, RealPart).GetNormalized();
			}
			// 真逆のときは、A に直交する軸なら何でもよい
			return (FMath::Abs(A.X) > FMath::Abs(A.Y) ? TQuat(-A.Z, 0, A.X, 0) : TQuat(0, -A.Z, A.Y, 0)).GetNormalized();
		}
	};
	template<typename T> constinit const TQuat<T> TQuat<T>::Identity(TWShim::Const, 0, 0, 0, 1);

	/** 行ベクトル方式。0..2 行目が各軸、3 行目が平行移動 */
	template<typename T>
	struct TMatrix
	{
		T M[4][4];

		TMatrix() { SetZero(TWShim::Garbage<T>()); }
		explicit TMatrix(EForceInit) { SetZero(0); }
		TMatrix(const TVector<T>& InX, const TVector<T>& InY, const TVector<T>& InZ, const TVector<T>& InW)
		{
			SetZero(0);
			SetAxes(&InX, &InY, &InZ, &InW);
			M[3][3] = 1;
		}
		void SetAxes(const TVector<T>* Axis0 = nullptr, const TVector<T>* Axis1 = nullptr, const TVector<T>* Axis2 = nullptr, const TVector<T>* Origin = nullptr)
		{
			const TVector<T>* Rows[4] = { Axis0, Axis1, Axis2, Origin };
			for (int32 R = 0; R < 4; ++R)
			{
				for (int32 C = 0; Rows[R] && C < 3; ++C)
				{
					M[R][C] = (*Rows[R])[C];
				}
			}
		}
		TVector<T> GetScaledAxis(EAxis::Type Axis) const { check(Axis != EAxis::None); return Row(static_cast<int32>(Axis) - 1); }
		TVector<T> GetUnitAxis(EAxis::Type Axis) const { return GetScaledAxis(Axis).GetSafeNormal(); }
		TVector<T> GetOrigin() const { return Row(3); }
		TMatrix operator*(const TMatrix& Other) const
		{
			TMatrix R(ForceInit);
			for (int32 I = 0; I < 4; ++I)
			{
				for (int32 J = 0; J < 4; ++J)
				{
					for (int32 K = 0; K < 4; ++K)
					{
						R.M[I][J] += M[I][K] * Other.M[K][J];
					}
				}
			}
			return R;
		}
		TRotator<T> Rotator() const { return ToQuat().Rotator(); }
		TQuat<T> ToQuat() const
		{
			const TVector<T> A = Row(0), B = Row(1), C = Row(2);
			const T Trace = A.X + B.Y + C.Z;
			// 一番大きい成分から求めると桁落ちしない
			TQuat<T> Q;
			if (Trace > 0)
			{
				Q = TQuat<T>(B.Z - C.Y, C.X - A.Z, A.Y - B.X, 1 + Trace);
			}
			else if (A.X >= B.Y && A.X >= C.Z)
			{
				Q = TQuat<T>(1 + A.X - B.Y - C.Z, A.Y + B.X, C.X + A.Z, B.Z - C.Y);
			}
			else if (B.Y >= C.Z)
			{
				Q = TQuat<T>(A.Y + B.X, 1 - A.X + B.Y - C.Z, B.Z + C.Y, C.X - A.Z);
			}
			else
			{
				Q = TQuat<T>(C.X + A.Z, B.Z + C.Y, 1 - A.X - B.Y + C.Z, A.Y - B.X);
			}
			return Q.GetNormalized();
		}

	private:
		TVector<T> Row(int32 I) const { return TVector<T>(M[I][0], M[I][1], M[I][2]); }
		void SetZero(T V)
		{
			for (T(&R)[4] : M)
			{
				for (T& E : R)
				{
					E = V;
				}
			}
		}
	};

	template<typename T>
	struct TRotationMatrix : TMatrix<T>
	{
		TRotationMatrix(const TRotator<T>& Rot) : TMatrix<T>(Make(Rot.Quaternion())) {}

		static TMatrix<T> Make(const TRotator<T>& Rot) { return Make(Rot.Quaternion()); }
		static TMatrix<T> Make(const TQuat<T>& Q) { return TMatrix<T>(Q.GetAxisX(), Q.GetAxisY(), Q.GetAxisZ(), TVector<T>(0, 0, 0)); }
		// 1 軸だけ: 残りは Z を上に近づけて決める
		static TMatrix<T> MakeFromX(const TVector<T>& XAxis)
		{
			const TVector<T> NX = XAxis.GetSafeNormal();
			const TVector<T> NY = (Upish(NX) ^ NX).GetSafeNormal();
			return TMatrix<T>(NX, NY, NX ^ NY, Zero());
		}
		static TMatrix<T> MakeFromY(const TVector<T>& YAxis)
		{
			const TVector<T> NY = YAxis.GetSafeNormal();
			const TVector<T> NZ = (Upish(NY) ^ NY).GetSafeNormal();
			return TMatrix<T>(NY ^ NZ, NY, NZ, Zero());
		}
		static TMatrix<T> MakeFromZ(const TVector<T>& ZAxis)
		{
			const TVector<T> NZ = ZAxis.GetSafeNormal();
			const TVector<T> NX = (Upish(NZ) ^ NZ).GetSafeNormal();
			return TMatrix<T>(NX, NZ ^ NX, NZ, Zero());
		}
		// 2 軸: 先に書いた軸が正確で、後の軸は平面を決めるだけ
		static TMatrix<T> MakeFromXY(const TVector<T>& XAxis, const TVector<T>& YAxis)
		{
			const TVector<T> NX = XAxis.GetSafeNormal();
			const TVector<T> NZ = (NX ^ Hint(NX, YAxis)).GetSafeNormal();
			return TMatrix<T>(NX, NZ ^ NX, NZ, Zero());
		}
		static TMatrix<T> MakeFromXZ(const TVector<T>& XAxis, const TVector<T>& ZAxis)
		{
			const TVector<T> NX = XAxis.GetSafeNormal();
			const TVector<T> NY = (Hint(NX, ZAxis) ^ NX).GetSafeNormal();
			return TMatrix<T>(NX, NY, NX ^ NY, Zero());
		}
		static TMatrix<T> MakeFromYX(const TVector<T>& YAxis, const TVector<T>& XAxis)
		{
			const TVector<T> NY = YAxis.GetSafeNormal();
			const TVector<T> NZ = (Hint(NY, XAxis) ^ NY).GetSafeNormal();
			return TMatrix<T>(NY ^ NZ, NY, NZ, Zero());
		}
		static TMatrix<T> MakeFromYZ(const TVector<T>& YAxis, const TVector<T>& ZAxis)
		{
			const TVector<T> NY = YAxis.GetSafeNormal();
			const TVector<T> NX = (NY ^ Hint(NY, ZAxis)).GetSafeNormal();
			return TMatrix<T>(NX, NY, NX ^ NY, Zero());
		}
		static TMatrix<T> MakeFromZX(const TVector<T>& ZAxis, const TVector<T>& XAxis)
		{
			const TVector<T> NZ = ZAxis.GetSafeNormal();
			const TVector<T> NY = (NZ ^ Hint(NZ, XAxis)).GetSafeNormal();
			return TMatrix<T>(NY ^ NZ, NY, NZ, Zero());
		}
		static TMatrix<T> MakeFromZY(const TVector<T>& ZAxis, const TVector<T>& YAxis)
		{
			const TVector<T> NZ = ZAxis.GetSafeNormal();
			const TVector<T> NX = (Hint(NZ, YAxis) ^ NZ).GetSafeNormal();
			return TMatrix<T>(NX, NZ ^ NX, NZ, Zero());
		}

	private:
		static TVector<T> Zero() { return TVector<T>(0, 0, 0); }
		static TVector<T> Upish(const TVector<T>& N) { return FMath::Abs(N.Z) < 1 - static_cast<T>(UE_KINDA_SMALL_NUMBER) ? TVector<T>(0, 0, 1) : TVector<T>(1, 0, 0); }
		/** 2 本目が 1 本目とほぼ平行なら、代わりの軸を使う */
		static TVector<T> Hint(const TVector<T>& N, const TVector<T>& Second)
		{
			const TVector<T> S = Second.GetSafeNormal();
			return FMath::Abs(FMath::Abs(N | S) - 1) <= static_cast<T>(UE_KINDA_SMALL_NUMBER) ? Upish(N) : S;
		}
	};

	/** 拡縮 → 回転 → 平行移動。A * B は「A を適用してから B」(四元数とは逆順) */
	template<typename T>
	struct TTransform
	{
		static const TTransform Identity;

		constexpr TTransform(TWShim::EConstTag)
			: Rotation(TWShim::Const, 0, 0, 0, 1), Translation(TWShim::Const, 0, 0, 0), Scale3D(TWShim::Const, 1, 1, 1)
		{
		}
		TTransform() : TTransform(TWShim::Const) {}
		explicit TTransform(const TVector<T>& InTranslation) : TTransform(TWShim::Const) { Translation = InTranslation; }
		explicit TTransform(const TQuat<T>& InRotation) : TTransform(TWShim::Const) { Rotation = InRotation; }
		explicit TTransform(const TRotator<T>& InRotation) : TTransform(InRotation.Quaternion()) {}
		TTransform(const TQuat<T>& InRotation, const TVector<T>& InTranslation, const TVector<T>& InScale3D = TVector<T>::OneVector)
			: Rotation(InRotation), Translation(InTranslation), Scale3D(InScale3D)
		{
		}
		TTransform(const TRotator<T>& InRotation, const TVector<T>& InTranslation, const TVector<T>& InScale3D = TVector<T>::OneVector)
			: TTransform(InRotation.Quaternion(), InTranslation, InScale3D)
		{
		}

		const TVector<T>& GetLocation() const { return Translation; }
		const TVector<T>& GetTranslation() const { return Translation; }
		const TQuat<T>& GetRotation() const { return Rotation; }
		const TVector<T>& GetScale3D() const { return Scale3D; }
		TRotator<T> Rotator() const { return Rotation.Rotator(); }
		void SetLocation(const TVector<T>& V) { Translation = V; }
		void SetTranslation(const TVector<T>& V) { Translation = V; }
		void AddToTranslation(const TVector<T>& Delta) { Translation += Delta; }
		void SetRotation(const TQuat<T>& Q) { Rotation = Q; }
		void SetScale3D(const TVector<T>& V) { Scale3D = V; }
		void SetIdentity() { *this = TTransform(); }
		void NormalizeRotation() { Rotation.Normalize(); }
		TVector<T> GetUnitAxis(EAxis::Type Axis) const { return TransformVectorNoScale(AxisOf(Axis)); }
		TVector<T> GetScaledAxis(EAxis::Type Axis) const { return TransformVector(AxisOf(Axis)); }
		bool ContainsNaN() const { return Rotation.ContainsNaN() || Translation.ContainsNaN() || Scale3D.ContainsNaN(); }
		bool Equals(const TTransform& O, T Tolerance = UE_KINDA_SMALL_NUMBER) const { return Rotation.Equals(O.Rotation, Tolerance) && Translation.Equals(O.Translation, Tolerance) && Scale3D.Equals(O.Scale3D, Tolerance); }

		TVector<T> TransformPosition(const TVector<T>& V) const { return Rotation.RotateVector(Scale3D * V) + Translation; }
		TVector<T> TransformPositionNoScale(const TVector<T>& V) const { return Rotation.RotateVector(V) + Translation; }
		TVector<T> InverseTransformPosition(const TVector<T>& V) const { return Rotation.UnrotateVector(V - Translation) * SafeReciprocal(Scale3D); }
		TVector<T> InverseTransformPositionNoScale(const TVector<T>& V) const { return Rotation.UnrotateVector(V - Translation); }
		TVector<T> TransformVector(const TVector<T>& V) const { return Rotation.RotateVector(Scale3D * V); }
		TVector<T> TransformVectorNoScale(const TVector<T>& V) const { return Rotation.RotateVector(V); }
		TVector<T> InverseTransformVector(const TVector<T>& V) const { return Rotation.UnrotateVector(V) * SafeReciprocal(Scale3D); }
		TVector<T> InverseTransformVectorNoScale(const TVector<T>& V) const { return Rotation.UnrotateVector(V); }
		TQuat<T> TransformRotation(const TQuat<T>& Q) const { return Rotation * Q; }
		TQuat<T> InverseTransformRotation(const TQuat<T>& Q) const { return Rotation.Inverse() * Q; }

		TTransform operator*(const TTransform& B) const { return TTransform(B.Rotation * Rotation, B.TransformPosition(Translation), Scale3D * B.Scale3D); }
		TTransform operator*=(const TTransform& B) { return *this = *this * B; }
		TTransform Inverse() const
		{
			const TQuat<T> InvR = Rotation.Inverse();
			const TVector<T> InvS = SafeReciprocal(Scale3D);
			return TTransform(InvR, InvR.RotateVector(InvS * -Translation), InvS);
		}
		/** this * Other^-1 (Other から見た自分) */
		TTransform GetRelativeTransform(const TTransform& Other) const
		{
			return TTransform(Other.Rotation.Inverse() * Rotation, Other.InverseTransformPosition(Translation), Scale3D * SafeReciprocal(Other.Scale3D));
		}
		void Blend(const TTransform& A, const TTransform& B, T Alpha)
		{
			Rotation = TQuat<T>::FastLerp(A.Rotation, B.Rotation, Alpha).GetNormalized();
			Translation = A.Translation + (B.Translation - A.Translation) * Alpha;
			Scale3D = A.Scale3D + (B.Scale3D - A.Scale3D) * Alpha;
		}

	private:
		TQuat<T> Rotation;
		TVector<T> Translation;
		TVector<T> Scale3D;

		static TVector<T> AxisOf(EAxis::Type A) { check(A != EAxis::None); return A == EAxis::X ? TVector<T>(1, 0, 0) : (A == EAxis::Y ? TVector<T>(0, 1, 0) : TVector<T>(0, 0, 1)); }
		static T Reciprocal(T V) { return FMath::Abs(V) <= UE_SMALL_NUMBER ? 0 : 1 / V; }
		static TVector<T> SafeReciprocal(const TVector<T>& S) { return TVector<T>(Reciprocal(S.X), Reciprocal(S.Y), Reciprocal(S.Z)); }
	};
	template<typename T> constinit const TTransform<T> TTransform<T>::Identity(TWShim::Const);
}

using FRotationMatrix = UE::Math::TRotationMatrix<double>;

template<typename T, typename U> requires(std::is_floating_point_v<U>)
T FMath::Lerp(const T& A, const T& B, const U& Alpha)
{
	if constexpr (std::is_same_v<T, FQuat>)
	{
		return FQuat::Slerp(A, B, static_cast<double>(Alpha));
	}
	else if constexpr (std::is_same_v<T, FRotator>)
	{
		return A + (B - A).GetNormalized() * Alpha;
	}
	else
	{
		return static_cast<T>(A + Alpha * (B - A));
	}
}

inline FVector FMath::VInterpTo(const FVector& Current, const FVector& Target, float DeltaTime, float InterpSpeed)
{
	const FVector Dist = Target - Current;
	if (InterpSpeed <= 0.f || Dist.SizeSquared() < UE_KINDA_SMALL_NUMBER)
	{
		return Target;
	}
	return Current + Dist * Clamp<float>(DeltaTime * InterpSpeed, 0.f, 1.f);
}

inline FVector FMath::VInterpConstantTo(const FVector& Current, const FVector& Target, float DeltaTime, float InterpSpeed)
{
	const FVector Delta = Target - Current;
	const double Dist = Delta.Size();
	const double MaxStep = InterpSpeed * DeltaTime;
	if (Dist > MaxStep)
	{
		return MaxStep > 0.0 ? Current + Delta / Dist * MaxStep : Current;
	}
	return Target;
}

inline FVector FMath::VInterpNormalRotationTo(const FVector& Current, const FVector& Target, float DeltaTime, float RotationSpeedDegrees)
{
	FVector Axis;
	double Angle = 0.0;
	FQuat::FindBetweenNormals(Current, Target).ToAxisAndAngle(Axis, Angle);
	const double MaxStep = DegreesToRadians(static_cast<double>(RotationSpeedDegrees)) * DeltaTime;
	return Abs(Angle) > MaxStep ? Current.RotateAngleAxisRad(Sign(Angle) * MaxStep, Axis) : Target;
}

inline FRotator FMath::RInterpTo(const FRotator& Current, const FRotator& Target, float DeltaTime, float InterpSpeed)
{
	const FRotator Delta = (Target - Current).GetNormalized();
	if (DeltaTime == 0.f || Current == Target)
	{
		return Current;
	}
	if (InterpSpeed <= 0.f || Delta.IsNearlyZero())
	{
		return Target;
	}
	return (Current + Delta * Clamp<float>(InterpSpeed * DeltaTime, 0.f, 1.f)).GetNormalized();
}

inline FQuat FMath::QInterpTo(const FQuat& Current, const FQuat& Target, float DeltaTime, float InterpSpeed)
{
	if (InterpSpeed <= 0.f || Current.Equals(Target))
	{
		return Target;
	}
	return FQuat::Slerp(Current, Target, Clamp<float>(InterpSpeed * DeltaTime, 0.f, 1.f));
}

inline double FMath::GetMappedRangeValueClamped(const FVector2D& InputRange, const FVector2D& OutputRange, double Value)
{
	return Lerp(OutputRange.X, OutputRange.Y, Clamp(GetRangePct(InputRange.X, InputRange.Y, Value), 0.0, 1.0));
}

inline double FMath::GetMappedRangeValueUnclamped(const FVector2D& InputRange, const FVector2D& OutputRange, double Value)
{
	return Lerp(OutputRange.X, OutputRange.Y, GetRangePct(InputRange.X, InputRange.Y, Value));
}

inline FVector FMath::ClosestPointOnSegment(const FVector& Point, const FVector& StartPoint, const FVector& EndPoint)
{
	const FVector Segment = EndPoint - StartPoint;
	const double Dot1 = (Point - StartPoint) | Segment;
	const double Dot2 = Segment.SizeSquared();
	return Dot1 <= 0.0 ? StartPoint : (Dot2 <= Dot1 ? EndPoint : StartPoint + Segment * (Dot1 / Dot2));
}
